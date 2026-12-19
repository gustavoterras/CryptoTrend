package br.com.terras.app.coins.detail.network

import br.com.terras.app.coins.detail.domain.model.OrderBookMultiplier
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class CoinbaseOrderBookServiceTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `buildSubscribeFrame targets Advanced Trade level2 channel for pair`() {
        val frame = CoinbaseOrderBookServiceImpl.buildSubscribeFrame("BTC-USD")
        val obj = json.parseToJsonElement(frame).jsonObject
        assertEquals("subscribe", obj["type"]?.jsonPrimitive?.content)
        assertEquals("level2", obj["channel"]?.jsonPrimitive?.content)
        assertEquals("BTC-USD", obj["product_ids"]?.jsonArray?.first()?.jsonPrimitive?.content)
    }

    @Test
    fun `OrderBookAggregator sorts bids descending asks ascending and computes depth and spread`() {
        val aggregator = OrderBookAggregator(pairSymbol = "BTC-USD", maxLevels = 8)

        val bids = buildJsonArray {
            add(jsonStringTuple("65000.00", "1.0"))
            add(jsonStringTuple("65010.00", "2.0"))
            add(jsonStringTuple("64990.00", "3.0"))
        }
        val asks = buildJsonArray {
            add(jsonStringTuple("65020.00", "1.5"))
            add(jsonStringTuple("65015.00", "0.5"))
            add(jsonStringTuple("65030.00", "2.0"))
        }

        aggregator.applySnapshot(bids, asks)
        val snapshot = aggregator.buildSnapshot(isLive = true)
        assertNotNull(snapshot)
        snapshot!!

        assertEquals("BTC-USD", snapshot.pairSymbol)
        // Best bid first (highest price)
        assertEquals(65010.0, snapshot.bids.first().price, 0.0001)
        assertEquals(64990.0, snapshot.bids.last().price, 0.0001)
        // Best ask first (lowest price)
        assertEquals(65015.0, snapshot.asks.first().price, 0.0001)
        assertEquals(65030.0, snapshot.asks.last().price, 0.0001)

        // Cumulative total on bids = 2 + 1 + 3 = 6.0; asks = 0.5 + 1.5 + 2.0 = 4.0 -> maxCumulative = 6.0
        assertEquals(2.0, snapshot.bids[0].cumulativeTotal, 0.0001)
        assertEquals(6.0, snapshot.bids[2].cumulativeTotal, 0.0001)
        assertEquals(1.0f, snapshot.bids[2].depthPercentage, 0.001f)
        assertEquals(4.0f / 6.0f, snapshot.asks[2].depthPercentage, 0.001f)

        // Spread = 65015 - 65010 = 5.0
        assertEquals(5.0, snapshot.spreadAbsolute, 0.0001)
        assertEquals("$5.00", snapshot.spreadAbsoluteFormatted)
        assertEquals("0.01%", snapshot.spreadPercentageFormatted)
    }

    @Test
    fun `OrderBookAggregator applyChanges updates inserts and removes zero-size levels`() {
        val aggregator = OrderBookAggregator(pairSymbol = "ETH-USD", maxLevels = 8)
        aggregator.applySnapshot(
            rawBids = buildJsonArray {
                add(jsonStringTuple("3000.00", "2.0"))
                add(jsonStringTuple("2995.00", "1.0"))
            },
            rawAsks = buildJsonArray {
                add(jsonStringTuple("3005.00", "1.5"))
                add(jsonStringTuple("3010.00", "3.0"))
            }
        )

        val changed = aggregator.applyChanges(
            buildJsonArray {
                add(jsonStringTuple("buy", "3000.00", "0")) // Remove best bid
                add(jsonStringTuple("buy", "2998.00", "4.0")) // Insert new best bid
                add(jsonStringTuple("sell", "3005.00", "2.5")) // Update best ask size
            }
        )
        assertTrue(changed)

        val snapshot = aggregator.buildSnapshot()!!
        assertEquals(2, snapshot.bids.size)
        assertEquals(2998.0, snapshot.bids.first().price, 0.0001)
        assertEquals(4.0, snapshot.bids.first().size, 0.0001)
        assertEquals(2.5, snapshot.asks.first().size, 0.0001)
        assertEquals(7.0, snapshot.spreadAbsolute, 0.0001)
    }

    @Test
    fun `OrderBookAggregator caps levels at maxLevels`() {
        val aggregator = OrderBookAggregator(pairSymbol = "SOL-USD", maxLevels = 8)
        val manyBids = buildJsonArray {
            for (i in 1..15) {
                add(jsonStringTuple("${100 + i}.00", "1.0"))
            }
        }
        val manyAsks = buildJsonArray {
            for (i in 1..15) {
                add(jsonStringTuple("${120 + i}.00", "1.0"))
            }
        }
        aggregator.applySnapshot(manyBids, manyAsks)
        val snapshot = aggregator.buildSnapshot()!!
        assertEquals(8, snapshot.bids.size)
        assertEquals(8, snapshot.asks.size)
        assertEquals(115.0, snapshot.bids.first().price, 0.0001)
        assertEquals(121.0, snapshot.asks.first().price, 0.0001)
    }

    @Test
    fun `processRawFrame handles Advanced Trade l2_data snapshot delta removal error and wrong product_id`() = runBlocking {
        val service = CoinbaseOrderBookServiceImpl(
            wsClient = HttpClient(OkHttp),
            json = json
        )
        val aggregator = OrderBookAggregator("BTC-USD")
        val mutex = Mutex()

        val snapshotFrame = """
            {
              "channel": "l2_data",
              "timestamp": "2026-11-26T10:00:00Z",
              "sequence_num": 0,
              "events": [
                {
                  "type": "snapshot",
                  "product_id": "BTC-USD",
                  "updates": [
                    {"side": "bid", "price_level": "50000", "new_quantity": "1"},
                    {"side": "offer", "price_level": "50010", "new_quantity": "2"}
                  ]
                }
              ]
            }
        """.trimIndent()
        val snapshotOutcome = service.processRawFrame(
            rawText = snapshotFrame,
            productId = "BTC-USD",
            aggregator = aggregator,
            mutex = mutex
        )
        assertTrue(snapshotOutcome is OrderBookFrameOutcome.SnapshotApplied)

        val wrongProductFrame = """
            {
              "channel": "l2_data",
              "sequence_num": 1,
              "events": [
                {
                  "type": "update",
                  "product_id": "ETH-USD",
                  "updates": [{"side": "bid", "price_level": "3000", "new_quantity": "1"}]
                }
              ]
            }
        """.trimIndent()
        val wrongProductOutcome = service.processRawFrame(
            rawText = wrongProductFrame,
            productId = "BTC-USD",
            aggregator = aggregator,
            mutex = mutex
        )
        assertTrue(wrongProductOutcome is OrderBookFrameOutcome.Ignored)

        val validDeltaFrame = """
            {
              "channel": "l2_data",
              "sequence_num": 2,
              "events": [
                {
                  "type": "update",
                  "product_id": "BTC-USD",
                  "updates": [
                    {"side": "bid", "price_level": "50005", "new_quantity": "1.5"},
                    {"side": "bid", "price_level": "50000", "new_quantity": "0"}
                  ]
                }
              ]
            }
        """.trimIndent()
        val validDeltaOutcome = service.processRawFrame(
            rawText = validDeltaFrame,
            productId = "BTC-USD",
            aggregator = aggregator,
            mutex = mutex
        )
        assertTrue(validDeltaOutcome is OrderBookFrameOutcome.DeltaApplied)

        val snapAfterDelta = aggregator.buildSnapshot()!!
        assertEquals(1, snapAfterDelta.bids.size)
        assertEquals(50005.0, snapAfterDelta.bids.first().price, 0.0001)
        assertEquals(1.5, snapAfterDelta.bids.first().size, 0.0001)

        val noopDeltaFrame = """
            {
              "channel": "l2_data",
              "sequence_num": 3,
              "events": [
                {
                  "type": "update",
                  "product_id": "BTC-USD",
                  "updates": [{"side": "bid", "price_level": "50005", "new_quantity": "1.5"}]
                }
              ]
            }
        """.trimIndent()
        val noopDeltaOutcome = service.processRawFrame(
            rawText = noopDeltaFrame,
            productId = "BTC-USD",
            aggregator = aggregator,
            mutex = mutex
        )
        assertFalse(noopDeltaOutcome is OrderBookFrameOutcome.DeltaApplied)

        val errorOutcome = service.processRawFrame(
            rawText = """{"type":"error","message":"FOO-USD is not a valid product"}""",
            productId = "FOO-USD",
            aggregator = aggregator,
            mutex = mutex
        )
        assertTrue(errorOutcome is OrderBookFrameOutcome.Rejected)
    }

    @Test
    fun `OrderBookAggregator groups bids floor and asks ceiling by multiplier factor`() {
        val aggregator = OrderBookAggregator(pairSymbol = "BTC-USD", maxLevels = 8)
        aggregator.applySnapshot(
            rawBids = buildJsonArray {
                add(jsonStringTuple("65009.90", "1.0"))
                add(jsonStringTuple("65001.20", "2.5"))
                add(jsonStringTuple("64998.00", "4.0"))
            },
            rawAsks = buildJsonArray {
                add(jsonStringTuple("65010.10", "1.5"))
                add(jsonStringTuple("65019.90", "0.5"))
                add(jsonStringTuple("65021.00", "3.0"))
            }
        )

        // For BTC (~65k), baseTick=0.01 -> X1000 = $10.00 step
        val grouped = aggregator.buildSnapshot(multiplier = OrderBookMultiplier.X1000)!!
        assertEquals(OrderBookMultiplier.X1000, grouped.selectedMultiplier)
        assertEquals("$10", grouped.selectedStepFormatted)

        // Bids 65009.90 and 65001.20 floor into 65000.0 (sum = 3.5); 64998.00 floors into 64990.0 (4.0)
        assertEquals(2, grouped.bids.size)
        assertEquals(65000.0, grouped.bids[0].price, 0.0001)
        assertEquals(3.5, grouped.bids[0].size, 0.0001)
        assertEquals("$65,000", grouped.bids[0].priceFormatted)
        assertEquals(64990.0, grouped.bids[1].price, 0.0001)
        assertEquals(4.0, grouped.bids[1].size, 0.0001)

        // Asks 65010.10 and 65019.90 ceil into 65020.0 (sum = 2.0); 65021.00 ceils into 65030.0 (3.0)
        assertEquals(2, grouped.asks.size)
        assertEquals(65020.0, grouped.asks[0].price, 0.0001)
        assertEquals(2.0, grouped.asks[0].size, 0.0001)
        assertEquals("$65,020", grouped.asks[0].priceFormatted)
        assertEquals(65030.0, grouped.asks[1].price, 0.0001)
        assertEquals(3.0, grouped.asks[1].size, 0.0001)

        // Market spread stays computed from raw top of book (65010.10 - 65009.90 = 0.20)
        assertEquals(0.20, grouped.spreadAbsolute, 0.0001)
        assertEquals("$0.20", grouped.spreadAbsoluteFormatted)
    }

    @Test
    fun `OrderBookAggregator stays in canonical USD and applies l2update deltas accurately`() {
        val aggregator = OrderBookAggregator(pairSymbol = "BTC-USD", maxLevels = 8)
        aggregator.applySnapshot(
            rawBids = buildJsonArray {
                add(jsonStringTuple("60000.00", "2.0"))
                add(jsonStringTuple("59990.00", "1.0"))
            },
            rawAsks = buildJsonArray {
                add(jsonStringTuple("60010.00", "1.5"))
                add(jsonStringTuple("60020.00", "3.0"))
            }
        )

        val usdSnapshot = aggregator.buildSnapshot(
            multiplier = OrderBookMultiplier.D100,
            isLive = true
        )!!

        assertEquals("BTC-USD", usdSnapshot.pairSymbol)
        assertEquals("usd", usdSnapshot.vsCurrency)
        assertEquals(OrderBookMultiplier.D100, usdSnapshot.selectedMultiplier)
        assertEquals(60_000.0, usdSnapshot.bids.first().price, 0.0001)
        assertEquals(10.0, usdSnapshot.spreadAbsolute, 0.0001)
        assertTrue(usdSnapshot.selectedStepFormatted.contains("$"))
        assertTrue(usdSnapshot.bids.first().priceFormatted.contains("$"))
        assertTrue(usdSnapshot.spreadAbsoluteFormatted.contains("$"))

        // Subsequent Coinbase USD delta removes the raw 60000.00 USD level accurately
        val changed = aggregator.applyChanges(
            buildJsonArray {
                add(jsonStringTuple("buy", "60000.00", "0"))
            }
        )
        assertTrue(changed)

        val updatedUsd = aggregator.buildSnapshot(
            multiplier = OrderBookMultiplier.D100,
            isLive = true
        )!!
        // Best bid is now 59990.0 -> floored to D100 bucket = 59900.0
        assertEquals(59_900.0, updatedUsd.bids.first().price, 0.0001)
    }

    @Test
    fun `StreamingL2FrameParser supports CDP px and qty keys and reversed JSON key order`() = runBlocking {
        val aggregator = OrderBookAggregator("BTC-USD")
        val mutex = Mutex()

        val cdpSnapshot = """
            {
              "events": [
                {
                  "updates": [
                    {"side": "bid", "px": "68450.50", "qty": "1.25", "event_time": "2026-06-15T01:52:23Z"},
                    {"side": "offer", "px": "68451.00", "qty": "0.45", "event_time": "2026-06-15T01:52:23Z"}
                  ],
                  "type": "snapshot",
                  "product_id": "BTC-USD"
                }
              ],
              "sequence_num": 1,
              "channel": "l2_data"
            }
        """.trimIndent()

        val parsedSnap = StreamingL2FrameParser.parseAndApply(
            rawText = cdpSnapshot,
            productId = "BTC-USD",
            aggregator = aggregator,
            mutex = mutex
        )
        assertNotNull(parsedSnap)
        assertEquals("l2_data", parsedSnap!!.channel)
        assertEquals(1L, parsedSnap.sequenceNum)
        assertTrue(parsedSnap.outcome is OrderBookFrameOutcome.SnapshotApplied)

        val snap = aggregator.buildSnapshot()!!
        assertEquals(68450.0, snap.bids.first().price, 0.0001)
        assertEquals(1.25, snap.bids.first().size, 0.0001)
        assertEquals(68451.0, snap.asks.first().price, 0.0001)
        assertEquals(0.45, snap.asks.first().size, 0.0001)
        // Raw top-of-book spread verifies exact unrounded px parsing: 68451.00 - 68450.50 = 0.50
        assertEquals(0.50, snap.spreadAbsolute, 0.0001)

        val cdpUpdate = """
            {
              "channel": "l2_data",
              "sequence_num": 2,
              "events": [
                {
                  "type": "update",
                  "product_id": "BTC-USD",
                  "updates": [
                    {"side": "bid", "px": "68450.50", "qty": "0"},
                    {"side": "bid", "px": "68450.75", "qty": "2.10"}
                  ]
                }
              ]
            }
        """.trimIndent()

        val parsedUpdate = StreamingL2FrameParser.parseAndApply(
            rawText = cdpUpdate,
            productId = "BTC-USD",
            aggregator = aggregator,
            mutex = mutex
        )
        assertNotNull(parsedUpdate)
        assertEquals(2L, parsedUpdate!!.sequenceNum)
        assertTrue(parsedUpdate.outcome is OrderBookFrameOutcome.DeltaApplied)

        val afterUpdate = aggregator.buildSnapshot()!!
        assertEquals(1, afterUpdate.bids.size)
        assertEquals(2.10, afterUpdate.bids.first().size, 0.0001)
        // Raw top-of-book spread after update: 68451.00 - 68450.75 = 0.25
        assertEquals(0.25, afterUpdate.spreadAbsolute, 0.0001)
    }

    @Test
    fun `connection-wide sequence tracking stays continuous across subscriptions heartbeats and l2_data`() = runBlocking {
        val aggregator = OrderBookAggregator("BTC-USD")
        val mutex = Mutex()
        var lastSeq: Long? = null
        var hasSocketSnapshot = false

        val frames = listOf(
            """{"channel":"subscriptions","sequence_num":0,"events":[{"subscriptions":{"level2":["BTC-USD"]}}]}""",
            """{"channel":"l2_data","sequence_num":1,"events":[{"type":"snapshot","product_id":"BTC-USD","updates":[{"side":"bid","price_level":"70000","new_quantity":"1.0"},{"side":"offer","price_level":"70001","new_quantity":"1.0"}]}]}""",
            """{"channel":"subscriptions","sequence_num":2,"events":[{"subscriptions":{"level2":["BTC-USD"],"heartbeats":["heartbeats"]}}]}""",
            """{"channel":"heartbeats","sequence_num":3,"events":[{"current_time":"2026-06-15T01:52:24Z","heartbeat_counter":"1"}]}""",
            """{"channel":"l2_data","sequence_num":4,"events":[{"type":"update","product_id":"BTC-USD","updates":[{"side":"bid","price_level":"70000.50","new_quantity":"2.0"}]}]}"""
        )

        for (frame in frames) {
            val parsed = StreamingL2FrameParser.parseAndApply(frame, "BTC-USD", aggregator, mutex)!!
            val isSnap = parsed.outcome is OrderBookFrameOutcome.SnapshotApplied
            val check = CoinbaseOrderBookServiceImpl.evaluateConnectionSequence(
                prevSeq = lastSeq,
                nextSeq = parsed.sequenceNum,
                hasSocketSnapshot = hasSocketSnapshot,
                isSnapshotApplied = isSnap
            )
            assertFalse("Expected no sequence gap at seq=${parsed.sequenceNum}", check.isGap)
            lastSeq = check.nextLastSeq
            if (isSnap) hasSocketSnapshot = true
        }
        assertEquals(4L, lastSeq)
        assertTrue(hasSocketSnapshot)

        // True dropped frame (seq 5 missing, seq 6 arrives) must trigger gap after snapshot
        val gapCheck = CoinbaseOrderBookServiceImpl.evaluateConnectionSequence(
            prevSeq = lastSeq,
            nextSeq = 6L,
            hasSocketSnapshot = true,
            isSnapshotApplied = false
        )
        assertTrue(gapCheck.isGap)

        // Gap before first snapshot is received must NOT discard the incoming snapshot
        val preSnapshotCheck = CoinbaseOrderBookServiceImpl.evaluateConnectionSequence(
            prevSeq = 0L,
            nextSeq = 5L,
            hasSocketSnapshot = false,
            isSnapshotApplied = true
        )
        assertFalse(preSnapshotCheck.isGap)
        assertEquals(5L, preSnapshotCheck.nextLastSeq)
    }

    @Test
    fun `StreamingL2FrameParser handles large 10000-level snapshot cleanly`() = runBlocking {
        val aggregator = OrderBookAggregator("BTC-USD")
        val mutex = Mutex()
        val sb = StringBuilder(600_000)
        sb.append("""{"channel":"l2_data","sequence_num":1,"events":[{"type":"snapshot","product_id":"BTC-USD","updates":[""")
        for (i in 0 until 5_000) {
            if (i > 0) sb.append(',')
            sb.append("""{"side":"bid","price_level":"${65000.0 - i * 0.5}","new_quantity":"1.25"}""")
            sb.append(',')
            sb.append("""{"side":"offer","price_level":"${65001.0 + i * 0.5}","new_quantity":"0.75"}""")
        }
        sb.append("]}]}")

        val parsed = StreamingL2FrameParser.parseAndApply(
            rawText = sb.toString(),
            productId = "BTC-USD",
            aggregator = aggregator,
            mutex = mutex
        )
        assertNotNull(parsed)
        assertTrue(parsed!!.outcome is OrderBookFrameOutcome.SnapshotApplied)
        val snapshot = aggregator.buildSnapshot(multiplier = OrderBookMultiplier.X1)!!
        assertEquals(65000.0, snapshot.bids.first().price, 0.0001)
        assertEquals(65001.0, snapshot.asks.first().price, 0.0001)
    }

    @Test
    fun `error classification distinguishes permanent product errors heartbeats errors and transient errors`() {
        assertTrue(CoinbaseOrderBookServiceImpl.isPermanentProductError("FOO-USD is not a valid product"))
        assertTrue(CoinbaseOrderBookServiceImpl.isPermanentProductError("Invalid product id"))
        assertTrue(CoinbaseOrderBookServiceImpl.isPermanentProductError("Product not found"))
        assertFalse(CoinbaseOrderBookServiceImpl.isPermanentProductError("Too many requests"))
        assertFalse(CoinbaseOrderBookServiceImpl.isPermanentProductError("slow consumer"))

        assertTrue(CoinbaseOrderBookServiceImpl.isHeartbeatsError("Failed to subscribe to heartbeats channel"))
        assertFalse(CoinbaseOrderBookServiceImpl.isHeartbeatsError("Too many requests"))
    }

    private fun jsonStringTuple(vararg values: String): JsonArray = buildJsonArray {
        values.forEach { add(JsonPrimitive(it)) }
    }
}
