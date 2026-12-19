package br.com.terras.app.coins.detail.network

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CoinbaseMarketTradesServiceTest {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    @Test
    fun `buildSubscribeFrame targets Advanced Trade market_trades channel`() {
        val frame = CoinbaseMarketTradesServiceImpl.buildSubscribeFrame("BTC-USD")
        val obj = json.parseToJsonElement(frame).jsonObject
        assertEquals("subscribe", obj["type"]?.jsonPrimitive?.content)
        assertEquals("market_trades", obj["channel"]?.jsonPrimitive?.content)
        assertEquals("BTC-USD", obj["product_ids"]?.jsonArray?.first()?.jsonPrimitive?.content)
    }

    @Test
    fun `whaleThresholdUsdForSymbol uses 25k for BTC and ETH and 5k for altcoins`() {
        assertEquals(25_000.0, MarketTradeFlowAggregator.whaleThresholdUsdForSymbol("BTC"), 0.01)
        assertEquals(25_000.0, MarketTradeFlowAggregator.whaleThresholdUsdForSymbol("eth"), 0.01)
        assertEquals(5_000.0, MarketTradeFlowAggregator.whaleThresholdUsdForSymbol("SOL"), 0.01)
        assertEquals(5_000.0, MarketTradeFlowAggregator.whaleThresholdUsdForSymbol("DOGE"), 0.01)
    }

    @Test
    fun `processRawFrame parses market_trades calculates CVD pressure and classifies Whale Prints`() = runBlocking {
        val service = CoinbaseMarketTradesServiceImpl(
            wsClient = HttpClient(OkHttp),
            json = json
        )
        var fakeNow = 1_780_000_100_000L
        val aggregator = MarketTradeFlowAggregator(
            coinSymbol = "BTC",
            nowProvider = { fakeNow }
        )
        val mutex = Mutex()

        val frame = """
            {
              "channel": "market_trades",
              "timestamp": "2026-05-28T16:01:40Z",
              "sequence_num": 10,
              "events": [
                {
                  "type": "update",
                  "trades": [
                    {
                      "trade_id": "t-1",
                      "product_id": "BTC-USD",
                      "price": "60000.00",
                      "size": "0.5",
                      "side": "BUY",
                      "time": "2026-05-28T16:01:38Z"
                    },
                    {
                      "trade_id": "t-2",
                      "product_id": "BTC-USD",
                      "price": "60000.00",
                      "size": "0.1",
                      "side": "SELL",
                      "time": "2026-05-28T16:01:39Z"
                    },
                    {
                      "trade_id": "t-wrong-pair",
                      "product_id": "ETH-USD",
                      "price": "3000.00",
                      "size": "10.0",
                      "side": "SELL",
                      "time": "2026-05-28T16:01:39Z"
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        // Align fakeNow close to 2026-05-28T16:01:40Z so trades fall within the 10-minute CVD window
        fakeNow = java.time.Instant.parse("2026-05-28T16:01:40Z").toEpochMilli()

        val outcome = service.processRawFrame(
            rawText = frame,
            productId = "BTC-USD",
            aggregator = aggregator,
            mutex = mutex
        )
        assertTrue(outcome is MarketTradesFrameOutcome.TradesIngested)
        assertEquals(2, (outcome as MarketTradesFrameOutcome.TradesIngested).count)

        val snap = aggregator.buildSnapshot(isConnected = true)
        // Buy = 60000 * 0.5 = $30,000 (whale >= $25k), Sell = 60000 * 0.1 = $6,000 (not whale)
        assertEquals(30_000.0, snap.buyVolumeUsd, 0.01)
        assertEquals(6_000.0, snap.sellVolumeUsd, 0.01)
        assertEquals(24_000.0, snap.cvdUsd, 0.01)
        assertEquals(30_000f / 36_000f, snap.buyPressureRatio, 0.001f)
        assertEquals(1, snap.whaleBuyCount)
        assertEquals(0, snap.whaleSellCount)
        assertEquals(2, snap.recentTrades.size)
        // Newest trade first (t-2 at 16:01:39)
        assertEquals("t-2", snap.recentTrades[0].tradeId)
        assertFalse(snap.recentTrades[0].isWhalePrint)
        assertEquals("t-1", snap.recentTrades[1].tradeId)
        assertTrue(snap.recentTrades[1].isWhalePrint)
        assertEquals(30_000.0, snap.recentTrades[1].notionalUsd, 0.01)

        // Duplicate trade_id is ignored
        val dupOutcome = service.processRawFrame(
            rawText = frame,
            productId = "BTC-USD",
            aggregator = aggregator,
            mutex = mutex
        )
        assertEquals(0, (dupOutcome as MarketTradesFrameOutcome.TradesIngested).count)

        // Advancing clock past 10-minute window prunes CVD metrics cleanly
        fakeNow += MarketTradeFlowAggregator.DEFAULT_CVD_WINDOW_MS + 5_000L
        val prunedSnap = aggregator.buildSnapshot(isConnected = true)
        assertEquals(0.0, prunedSnap.buyVolumeUsd, 0.01)
        assertEquals(0.0, prunedSnap.sellVolumeUsd, 0.01)
        assertEquals(0.0, prunedSnap.cvdUsd, 0.01)
        assertEquals(0.5f, prunedSnap.buyPressureRatio, 0.001f)
        assertEquals(0, prunedSnap.whaleBuyCount)
    }

    @Test
    fun `MarketTradeFlowAggregator enforces bounded ring buffer cap`() {
        val baseTime = 1_780_000_000_000L
        val aggregator = MarketTradeFlowAggregator(
            coinSymbol = "SOL",
            maxRecentTrades = 150,
            nowProvider = { baseTime + 200_000L }
        )

        val trades = (1..200).map { i ->
            ParsedRawTrade(
                tradeId = "sol-$i",
                productId = "SOL-USD",
                priceUsd = 150.0,
                size = 40.0, // $6,000 >= $5,000 altcoin whale threshold
                isBuy = i % 2 == 0,
                timestampMillis = baseTime + i * 1_000L
            )
        }

        val ingested = aggregator.ingestTrades(trades)
        assertEquals(200, ingested)

        val snap = aggregator.buildSnapshot(isConnected = true)
        assertEquals(150, snap.recentTrades.size)
        assertEquals("sol-200", snap.recentTrades.first().tradeId)
        assertTrue(snap.recentTrades.first().isWhalePrint)
        assertEquals(100, snap.whaleBuyCount)
        assertEquals(100, snap.whaleSellCount)
    }

    @Test
    fun `aggregator tracks whale vs retail divergence cvdTimeline tradesPerMinute and activeSweep`() {
        var fakeNow = 1_780_000_000_000L
        val aggregator = MarketTradeFlowAggregator(
            coinSymbol = "BTC", // >= $25,000 is whale
            nowProvider = { fakeNow }
        )

        // T-90s: retail sells $6,000 (not counted in last-minute pace)
        aggregator.ingestTrades(
            listOf(
                ParsedRawTrade("old-retail", "BTC-USD", 60_000.0, 0.1, isBuy = false, timestampMillis = fakeNow)
            )
        )

        // T-10s..T-0s: 3 consecutive whale buys within 1s each ($30k * 3 = $90k) -> active BUY sweep
        fakeNow += 90_000L
        aggregator.ingestTrades(
            listOf(
                ParsedRawTrade("w-1", "BTC-USD", 60_000.0, 0.5, isBuy = true, timestampMillis = fakeNow - 2_000L),
                ParsedRawTrade("w-2", "BTC-USD", 60_000.0, 0.5, isBuy = true, timestampMillis = fakeNow - 1_000L),
                ParsedRawTrade("w-3", "BTC-USD", 60_000.0, 0.5, isBuy = true, timestampMillis = fakeNow)
            )
        )

        val snap = aggregator.buildSnapshot(isConnected = true)
        assertEquals(90_000.0, snap.whaleCvdUsd, 0.01)
        assertEquals(-6_000.0, snap.retailCvdUsd, 0.01)
        assertEquals(84_000.0, snap.cvdUsd, 0.01)
        assertEquals(3, snap.tradesPerMinute)
        assertTrue(snap.cvdTimeline.isNotEmpty())
        assertEquals(snap.cvdUsd, snap.cvdTimeline.last().cumulativeCvdUsd, 0.01)
        assertTrue(snap.activeSweep != null)
        assertTrue(snap.activeSweep!!.isBuy)
        assertEquals(3, snap.activeSweep!!.tradeCount)
        assertEquals(90_000.0, snap.activeSweep!!.totalNotionalUsd, 0.01)

        // A single opposing SELL breaks the sweep streak
        fakeNow += 500L
        aggregator.ingestTrades(
            listOf(ParsedRawTrade("r-sell", "BTC-USD", 60_000.0, 0.05, isBuy = false, timestampMillis = fakeNow))
        )
        val afterBreak = aggregator.buildSnapshot(isConnected = true)
        assertEquals(null, afterBreak.activeSweep)
        assertEquals(90_000.0, afterBreak.whaleCvdUsd, 0.01)
        assertEquals(-9_000.0, afterBreak.retailCvdUsd, 0.01)
    }

    @Test
    fun `aggregator remains accurate when device clock is skewed months ahead of Coinbase UTC`() = runBlocking {
        val service = CoinbaseMarketTradesServiceImpl(
            wsClient = HttpClient(OkHttp),
            json = json
        )
        // Simulate cloud emulator clock drifted 6+ months ahead of real UTC
        var skewedDeviceNow = java.time.Instant.parse("2026-12-19T18:00:00Z").toEpochMilli()
        val aggregator = MarketTradeFlowAggregator(
            coinSymbol = "BTC",
            nowProvider = { skewedDeviceNow }
        )
        val mutex = Mutex()

        val frame = """
            {
              "channel": "market_trades",
              "timestamp": "2026-05-28T16:01:40Z",
              "sequence_num": 12,
              "events": [
                {
                  "type": "update",
                  "trades": [
                    {
                      "trade_id": "skew-1",
                      "product_id": "BTC-USD",
                      "price": "70000.00",
                      "size": "0.5",
                      "side": "BUY",
                      "time": "2026-05-28T16:01:35Z"
                    },
                    {
                      "trade_id": "skew-2",
                      "product_id": "BTC-USD",
                      "price": "70000.00",
                      "size": "0.1",
                      "side": "SELL",
                      "time": "2026-05-28T16:01:39Z"
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val outcome = service.processRawFrame(
            rawText = frame,
            productId = "BTC-USD",
            aggregator = aggregator,
            mutex = mutex
        )
        assertTrue(outcome is MarketTradesFrameOutcome.TradesIngested)

        val snap = aggregator.buildSnapshot(isConnected = true)
        assertEquals(2, snap.totalTradesInWindow)
        assertEquals(35_000.0, snap.buyVolumeUsd, 0.01)
        assertEquals(7_000.0, snap.sellVolumeUsd, 0.01)
        assertEquals(28_000.0, snap.cvdUsd, 0.01)
        assertEquals(2, snap.tradesPerMinute)
        assertTrue(snap.cvdTimeline.isNotEmpty())

        // Advancing skewed local clock past the 10-minute CVD window still expires trades cleanly
        skewedDeviceNow += MarketTradeFlowAggregator.DEFAULT_CVD_WINDOW_MS + 5_000L
        val prunedSnap = aggregator.buildSnapshot(isConnected = true)
        assertEquals(0, prunedSnap.totalTradesInWindow)
        assertEquals(0.0, prunedSnap.cvdUsd, 0.01)
    }

    @Test
    fun `REST trade parsers handle Advanced Trade taker side and Exchange inverted maker side`() {
        val service = CoinbaseMarketTradesServiceImpl(
            wsClient = HttpClient(OkHttp),
            json = json
        )
        val fallbackTs = java.time.Instant.parse("2026-05-28T16:02:00Z").toEpochMilli()

        val advBody = """
            {
              "trades": [
                {
                  "trade_id": "adv-101",
                  "product_id": "BTC-USD",
                  "price": "68000.00",
                  "size": "0.5",
                  "time": "2026-05-28T16:01:55Z",
                  "side": "BUY"
                },
                {
                  "trade_id": "adv-102",
                  "product_id": "BTC-USD",
                  "price": "68010.00",
                  "size": "0.2",
                  "time": "2026-05-28T16:01:58Z",
                  "side": "SELL"
                }
              ]
            }
        """.trimIndent()
        val advTrades = service.parseAdvancedTradeRestTickerJson(advBody, "BTC-USD", fallbackTs)
        assertEquals(2, advTrades.size)
        assertTrue(advTrades[0].isBuy)
        assertFalse(advTrades[1].isBuy)

        // Coinbase Exchange /products/{id}/trades reports maker side: "sell" means taker bought
        val exchBody = """
            [
              {
                "trade_id": 9001,
                "price": "68000.00",
                "size": "0.25",
                "side": "sell",
                "time": "2026-05-28T16:01:50Z"
              },
              {
                "trade_id": 9002,
                "price": "67990.00",
                "size": "0.10",
                "side": "buy",
                "time": "2026-05-28T16:01:52Z"
              }
            ]
        """.trimIndent()
        val exchTrades = service.parseExchangeRestTradesJson(exchBody, "BTC-USD", fallbackTs)
        assertEquals(2, exchTrades.size)
        assertEquals("9001", exchTrades[0].tradeId)
        assertTrue(exchTrades[0].isBuy)
        assertEquals("9002", exchTrades[1].tradeId)
        assertFalse(exchTrades[1].isBuy)

        // Ingest newer WS trades first, then older REST seed -> order remains newest-first
        val agg = MarketTradeFlowAggregator(coinSymbol = "BTC", nowProvider = { fallbackTs })
        agg.ingestTrades(advTrades)
        agg.ingestTrades(exchTrades)
        val snap = agg.buildSnapshot(isConnected = true)
        assertEquals(4, snap.totalTradesInWindow)
        assertEquals("adv-102", snap.recentTrades.first().tradeId)
        assertEquals("9001", snap.recentTrades.last().tradeId)
    }

    @Test
    fun `error classification distinguishes heartbeats permanent product errors and transient errors`() {
        assertTrue(CoinbaseMarketTradesServiceImpl.isHeartbeatsError("Failed to subscribe to heartbeats"))
        assertFalse(CoinbaseMarketTradesServiceImpl.isHeartbeatsError("rate limit exceeded"))

        assertTrue(CoinbaseMarketTradesServiceImpl.isPermanentProductError("invalid product_id FOO-USD"))
        assertTrue(CoinbaseMarketTradesServiceImpl.isPermanentProductError("Product not found"))
        assertFalse(CoinbaseMarketTradesServiceImpl.isPermanentProductError("internal server error"))
        assertFalse(CoinbaseMarketTradesServiceImpl.isPermanentProductError("rate limit exceeded"))
    }
}
