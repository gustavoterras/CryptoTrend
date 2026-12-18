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
            fxRate = 5.0,
            mutex = mutex
        )
        assertTrue(outcome is MarketTradesFrameOutcome.TradesIngested)
        assertEquals(2, (outcome as MarketTradesFrameOutcome.TradesIngested).count)

        val snap = aggregator.buildSnapshot(isConnected = true, fxRate = 5.0, vsCurrency = "brl")
        // Buy = 60000 * 0.5 = $30,000 (whale >= $25k), Sell = 60000 * 0.1 = $6,000 (not whale)
        assertEquals(30_000.0, snap.buyVolumeUsd, 0.01)
        assertEquals(6_000.0, snap.sellVolumeUsd, 0.01)
        assertEquals(24_000.0, snap.cvdUsd, 0.01)
        assertEquals(120_000.0, snap.cvdLocal, 0.01)
        assertEquals(30_000f / 36_000f, snap.buyPressureRatio, 0.001f)
        assertEquals(1, snap.whaleBuyCount)
        assertEquals(0, snap.whaleSellCount)
        assertEquals(2, snap.recentTrades.size)
        // Newest trade first (t-2 at 16:01:39)
        assertEquals("t-2", snap.recentTrades[0].tradeId)
        assertFalse(snap.recentTrades[0].isWhalePrint)
        assertEquals("t-1", snap.recentTrades[1].tradeId)
        assertTrue(snap.recentTrades[1].isWhalePrint)
        assertEquals(150_000.0, snap.recentTrades[1].notionalLocal, 0.01)

        // Duplicate trade_id is ignored
        val dupOutcome = service.processRawFrame(
            rawText = frame,
            productId = "BTC-USD",
            aggregator = aggregator,
            fxRate = 5.0,
            mutex = mutex
        )
        assertEquals(0, (dupOutcome as MarketTradesFrameOutcome.TradesIngested).count)

        // Advancing clock past 10-minute window prunes CVD metrics cleanly
        fakeNow += MarketTradeFlowAggregator.DEFAULT_CVD_WINDOW_MS + 5_000L
        val prunedSnap = aggregator.buildSnapshot(isConnected = true, fxRate = 5.0, vsCurrency = "brl")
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

        val ingested = aggregator.ingestTrades(trades, fxRate = 1.0)
        assertEquals(200, ingested)

        val snap = aggregator.buildSnapshot(isConnected = true, fxRate = 1.0, vsCurrency = "usd")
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
            ),
            fxRate = 1.0
        )

        // T-10s..T-0s: 3 consecutive whale buys within 1s each ($30k * 3 = $90k) -> active BUY sweep
        fakeNow += 90_000L
        aggregator.ingestTrades(
            listOf(
                ParsedRawTrade("w-1", "BTC-USD", 60_000.0, 0.5, isBuy = true, timestampMillis = fakeNow - 2_000L),
                ParsedRawTrade("w-2", "BTC-USD", 60_000.0, 0.5, isBuy = true, timestampMillis = fakeNow - 1_000L),
                ParsedRawTrade("w-3", "BTC-USD", 60_000.0, 0.5, isBuy = true, timestampMillis = fakeNow)
            ),
            fxRate = 1.0
        )

        val snap = aggregator.buildSnapshot(isConnected = true, fxRate = 1.0, vsCurrency = "usd")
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
            listOf(ParsedRawTrade("r-sell", "BTC-USD", 60_000.0, 0.05, isBuy = false, timestampMillis = fakeNow)),
            fxRate = 1.0
        )
        val afterBreak = aggregator.buildSnapshot(isConnected = true, fxRate = 1.0, vsCurrency = "usd")
        assertEquals(null, afterBreak.activeSweep)
        assertEquals(90_000.0, afterBreak.whaleCvdUsd, 0.01)
        assertEquals(-9_000.0, afterBreak.retailCvdUsd, 0.01)
    }
}
