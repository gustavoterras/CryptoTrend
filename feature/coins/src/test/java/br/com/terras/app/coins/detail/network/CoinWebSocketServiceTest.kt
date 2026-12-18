package br.com.terras.app.coins.detail.network

import br.com.terras.app.coinbase.products.CoinbaseProductsService
import br.com.terras.app.coinbase.ws.AdvancedTradeWsProtocol
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert
import org.junit.Test

class CoinWebSocketServiceTest {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val productsService: CoinbaseProductsService = mockk(relaxed = true)

    private val service = CoinWebSocketServiceImpl(
        wsClient = HttpClient(OkHttp),
        json = json,
        productsService = productsService
    )

    @Test
    fun `buildCoinbaseSubscribeFrame formats Advanced Trade ticker subscription for product`() {
        val frame = CoinWebSocketServiceImpl.buildCoinbaseSubscribeFrame("BTC-USD")
        val obj = json.parseToJsonElement(frame).jsonObject
        Assert.assertEquals("subscribe", obj["type"]?.jsonPrimitive?.content)
        Assert.assertEquals("BTC-USD", obj["product_ids"]?.jsonArray?.first()?.jsonPrimitive?.content)
        Assert.assertEquals("ticker", obj["channel"]?.jsonPrimitive?.content)
    }

    @Test
    fun `buildCandlesSubscribeFrame and heartbeats frame follow Advanced Trade schema`() {
        val candlesFrame = CoinWebSocketServiceImpl.buildCandlesSubscribeFrame("BTC-USD")
        val candlesObj = json.parseToJsonElement(candlesFrame).jsonObject
        Assert.assertEquals("subscribe", candlesObj["type"]?.jsonPrimitive?.content)
        Assert.assertEquals("candles", candlesObj["channel"]?.jsonPrimitive?.content)
        Assert.assertEquals("BTC-USD", candlesObj["product_ids"]?.jsonArray?.first()?.jsonPrimitive?.content)

        val heartbeatsFrame = AdvancedTradeWsProtocol.buildHeartbeatsSubscribeFrame()
        val hbObj = json.parseToJsonElement(heartbeatsFrame).jsonObject
        Assert.assertEquals("subscribe", hbObj["type"]?.jsonPrimitive?.content)
        Assert.assertEquals("heartbeats", hbObj["channel"]?.jsonPrimitive?.content)
    }

    @Test
    fun `parseCoinbaseFrame parses Advanced Trade ticker updates in canonical USD and rejects errors`() {
        val tickerJson = """
            {
              "channel": "ticker",
              "timestamp": "2026-11-26T10:00:00Z",
              "sequence_num": 1,
              "events": [
                {
                  "type": "update",
                  "tickers": [
                    {
                      "type": "ticker",
                      "product_id": "BTC-USD",
                      "price": "90000.00",
                      "price_percent_chg_24_h": "5.882",
                      "high_24_h": "91000.00",
                      "low_24_h": "84500.00",
                      "volume_24_h": "12345.67"
                    }
                  ]
                }
              ]
            }
        """.trimIndent()
        val outcome = service.parseCoinbaseFrame(tickerJson, "bitcoin")
        Assert.assertTrue(outcome is WebSocketFrameOutcome.PriceUpdate)
        val tick = (outcome as WebSocketFrameOutcome.PriceUpdate).tick
        Assert.assertEquals("bitcoin", tick.coinId)
        Assert.assertEquals("usd", tick.vsCurrency)
        Assert.assertEquals(90000.0, tick.price, 0.01)
        Assert.assertEquals(5.882, tick.change24h!!, 0.001)
        Assert.assertEquals(91000.0, tick.high24h!!, 0.01)
        Assert.assertEquals(84500.0, tick.low24h!!, 0.01)
        Assert.assertEquals(12345.67, tick.volume24h!!, 0.01)
        Assert.assertEquals(LivePriceSource.WEBSOCKET, tick.source)

        val errorJson = """{"type":"error","message":"XYZ-USD is not a valid product"}"""
        Assert.assertTrue(
            service.parseCoinbaseFrame(errorJson, "xyz") is WebSocketFrameOutcome.Rejected
        )
    }

    @Test
    fun `parseCoinbaseFrame ignores non-ticker or invalid price frames`() {
        val subscriptionAck = """
            {
              "channel": "subscriptions",
              "timestamp": "2026-11-26T10:00:00Z",
              "sequence_num": 0,
              "events": [{"subscriptions": {"ticker": ["BTC-USD"]}}]
            }
        """.trimIndent()
        Assert.assertEquals(
            WebSocketFrameOutcome.Ignored,
            service.parseCoinbaseFrame(subscriptionAck, "bitcoin")
        )

        val zeroPriceCoinbase = """
            {
              "channel": "ticker",
              "events": [{"type": "update", "tickers": [{"product_id": "BTC-USD", "price": "0.0"}]}]
            }
        """.trimIndent()
        Assert.assertEquals(
            WebSocketFrameOutcome.Ignored,
            service.parseCoinbaseFrame(zeroPriceCoinbase, "bitcoin")
        )
    }

    @Test
    fun `parseCandlesFrame parses Advanced Trade 5m candles in canonical USD and sorts chronologically`() {
        val candlesJson = """
            {
              "channel": "candles",
              "timestamp": "2026-11-26T10:05:01Z",
              "sequence_num": 12,
              "events": [
                {
                  "type": "update",
                  "candles": [
                    {
                      "start": "1764151500",
                      "high": "90500.00",
                      "low": "89800.00",
                      "open": "90000.00",
                      "close": "90400.00",
                      "volume": "42.5",
                      "product_id": "BTC-USD"
                    },
                    {
                      "start": "1764151200",
                      "high": "90100.00",
                      "low": "89500.00",
                      "open": "89600.00",
                      "close": "90000.00",
                      "volume": "38.0",
                      "product_id": "BTC-USD"
                    },
                    {
                      "start": "1764151500",
                      "high": "3200.00",
                      "low": "3150.00",
                      "open": "3160.00",
                      "close": "3190.00",
                      "volume": "100.0",
                      "product_id": "ETH-USD"
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val outcome = service.parseCandlesFrame(
            rawText = candlesJson,
            coinId = "bitcoin",
            expectedProductId = "BTC-USD"
        )
        Assert.assertTrue(outcome is CandleFrameOutcome.CandleUpdates)
        val candles = (outcome as CandleFrameOutcome.CandleUpdates).candles
        Assert.assertEquals(2, candles.size)
        // Sorted chronologically (older start first)
        Assert.assertEquals(1764151200_000L, candles[0].startTimestampMillis)
        Assert.assertEquals(1764151500_000L, candles[1].startTimestampMillis)
        Assert.assertEquals(90000.0, candles[1].open, 0.01)
        Assert.assertEquals(90500.0, candles[1].high, 0.01)
        Assert.assertEquals(89800.0, candles[1].low, 0.01)
        Assert.assertEquals(90400.0, candles[1].close, 0.01)
        Assert.assertEquals(42.5, candles[1].volume, 0.01)
    }

    @Test
    fun `observeLivePrice completes without REST polling when Coinbase USD pair is unavailable`() = runBlocking {
        coEvery { productsService.isUsdPairAvailable("OBSCURE") } returns false

        val ticks = service.observeLivePrice("obscure-coin", "OBSCURE").toList()

        Assert.assertTrue(ticks.isEmpty())
    }

    @Test
    fun `parseMarketStreamFrame handles subscriptions ack, ticker, candles, heartbeats, and errors`() {
        val ackJson = """
            {
              "channel": "subscriptions",
              "timestamp": "2026-11-26T10:00:00Z",
              "sequence_num": 0,
              "events": [{"subscriptions": {"ticker": ["BTC-USD"], "candles": ["BTC-USD"]}}]
            }
        """.trimIndent()
        Assert.assertEquals(
            MarketStreamFrameOutcome.Subscribed,
            service.parseMarketStreamFrame(ackJson, "bitcoin", expectedProductId = "BTC-USD")
        )

        val tickerJson = """
            {
              "channel": "ticker",
              "timestamp": "2026-11-26T10:00:01Z",
              "sequence_num": 1,
              "events": [{"type": "update", "tickers": [{"product_id": "BTC-USD", "price": "91000.00"}]}]
            }
        """.trimIndent()
        val priceOutcome = service.parseMarketStreamFrame(
            rawText = tickerJson,
            coinId = "bitcoin",
            expectedProductId = "BTC-USD"
        )
        Assert.assertTrue(priceOutcome is MarketStreamFrameOutcome.PriceUpdate)
        Assert.assertEquals(91000.0, (priceOutcome as MarketStreamFrameOutcome.PriceUpdate).tick.price, 0.01)

        val candlesJson = """
            {
              "channel": "candles",
              "timestamp": "2026-11-26T10:05:00Z",
              "sequence_num": 2,
              "events": [{"type": "snapshot", "candles": [{"start": "1764151500", "open": "90000", "high": "91200", "low": "89900", "close": "91000", "volume": "10", "product_id": "BTC-USD"}]}]
            }
        """.trimIndent()
        val candleOutcome = service.parseMarketStreamFrame(
            rawText = candlesJson,
            coinId = "bitcoin",
            expectedProductId = "BTC-USD"
        )
        Assert.assertTrue(candleOutcome is MarketStreamFrameOutcome.CandleUpdates)
        Assert.assertEquals(1, (candleOutcome as MarketStreamFrameOutcome.CandleUpdates).candles.size)

        val heartbeatJson = """
            {"channel": "heartbeats", "timestamp": "2026-11-26T10:05:01Z", "sequence_num": 3, "events": [{"current_time": "2026-11-26T10:05:01Z", "heartbeat_counter": "1"}]}
        """.trimIndent()
        Assert.assertEquals(
            MarketStreamFrameOutcome.Ignored,
            service.parseMarketStreamFrame(heartbeatJson, "bitcoin", expectedProductId = "BTC-USD")
        )

        val errorJson = """{"type": "error", "message": "subscription failed"}"""
        Assert.assertTrue(
            service.parseMarketStreamFrame(errorJson, "bitcoin", expectedProductId = "BTC-USD") is MarketStreamFrameOutcome.Rejected
        )
    }
}
