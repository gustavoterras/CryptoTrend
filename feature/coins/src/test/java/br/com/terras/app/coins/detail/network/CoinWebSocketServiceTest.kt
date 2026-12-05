package br.com.terras.app.coins.detail.network

import br.com.terras.app.coinbase.products.CoinbaseProductsService
import br.com.terras.app.coingecko.price.CoinGeckoSimplePriceService
import br.com.terras.app.coingecko.price.SimpleCoinPrice
import br.com.terras.app.database.cache.CachedListSnapshot
import br.com.terras.app.database.cache.ListCacheStore
import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert
import org.junit.Test

private class InMemoryFxCacheStore(
    var nowMillis: Long = 1_000_000L
) : ListCacheStore {
    override val json: Json = Json { ignoreUnknownKeys = true; isLenient = true; encodeDefaults = true }
    val snapshots = linkedMapOf<String, CachedListSnapshot>()
    override fun currentTimeMillis(): Long = nowMillis
    override suspend fun getSnapshot(cacheKey: String): CachedListSnapshot? = snapshots[cacheKey]
    override suspend fun putSnapshot(
        cacheKey: String,
        category: String,
        currency: String,
        payloadJson: String,
        fetchedAtMillis: Long,
        priceUpdatedAtMillis: Long
    ) {
        snapshots[cacheKey] = CachedListSnapshot(cacheKey, category, currency, payloadJson, fetchedAtMillis, priceUpdatedAtMillis)
    }
    override suspend fun updatePricesOnly(cacheKey: String, updatedPayloadJson: String, priceUpdatedAtMillis: Long) = Unit
    override suspend fun invalidateByPrefix(keyPrefix: String) = Unit
    override suspend fun invalidateOtherPages(category: String, currency: String, keepKey: String) = Unit
    override suspend fun <T> singleFlight(key: String, block: suspend () -> T): T = block()
}

class CoinWebSocketServiceTest {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val simplePriceService: CoinGeckoSimplePriceService = mockk(relaxed = true)
    private val productsService: CoinbaseProductsService = mockk(relaxed = true)
    private val cacheStore = InMemoryFxCacheStore()

    private val service = CoinWebSocketServiceImpl(
        wsClient = HttpClient(CIO),
        simplePriceService = simplePriceService,
        json = json,
        productsService = productsService,
        cacheStore = cacheStore
    )

    @Test
    fun `buildCoinbaseSubscribeFrame formats ticker subscription for product`() {
        val frame = CoinWebSocketServiceImpl.buildCoinbaseSubscribeFrame("BTC-USD")
        val obj = json.parseToJsonElement(frame).jsonObject
        Assert.assertEquals("subscribe", obj["type"]?.jsonPrimitive?.content)
        Assert.assertEquals("BTC-USD", obj["product_ids"]?.jsonArray?.first()?.jsonPrimitive?.content)
        Assert.assertEquals("ticker", obj["channels"]?.jsonArray?.first()?.jsonPrimitive?.content)
    }

    @Test
    fun `parseCoinbaseFrame parses ticker updates applies FX conversion and rejects unsupported products`() {
        val tickerJson = """{"type":"ticker","product_id":"BTC-USD","price":"90000.00","open_24h":"85000.00","time":"2026-11-26T10:00:00Z"}"""
        val outcome = service.parseCoinbaseFrame(tickerJson, "bitcoin", "brl", fxRate = 5.5)
        Assert.assertTrue(outcome is WebSocketFrameOutcome.PriceUpdate)
        val tick = (outcome as WebSocketFrameOutcome.PriceUpdate).tick
        Assert.assertEquals("bitcoin", tick.coinId)
        Assert.assertEquals("brl", tick.vsCurrency)
        Assert.assertEquals(495000.0, tick.price, 0.01)
        Assert.assertEquals(((90000.0 - 85000.0) / 85000.0) * 100.0, tick.change24h!!, 0.001)
        Assert.assertEquals(LivePriceSource.WEBSOCKET, tick.source)

        val errorJson = """{"type":"error","message":"Failed to subscribe","reason":"XYZ-USD is not a valid product"}"""
        Assert.assertTrue(
            service.parseCoinbaseFrame(errorJson, "xyz", "usd", fxRate = 1.0) is WebSocketFrameOutcome.Rejected
        )
    }

    @Test
    fun `parseCoinbaseFrame ignores non-ticker or invalid price frames`() {
        val subscriptionAck = """{"type":"subscriptions","channels":[{"name":"ticker","product_ids":["BTC-USD"]}]}"""
        Assert.assertEquals(
            WebSocketFrameOutcome.Ignored,
            service.parseCoinbaseFrame(subscriptionAck, "bitcoin", "usd", fxRate = 1.0)
        )

        val zeroPriceCoinbase = """{"type":"ticker","product_id":"BTC-USD","price":"0.0"}"""
        Assert.assertEquals(
            WebSocketFrameOutcome.Ignored,
            service.parseCoinbaseFrame(zeroPriceCoinbase, "bitcoin", "usd", fxRate = 1.0)
        )
    }

    @Test
    fun `observeLivePrice completes without REST polling when Coinbase USD pair is unavailable`() = runBlocking {
        coEvery { productsService.isUsdPairAvailable("OBSCURE") } returns false

        val ticks = service.observeLivePrice("obscure-coin", "OBSCURE", "brl").toList()

        Assert.assertTrue(ticks.isEmpty())
        coVerify(exactly = 0) { simplePriceService.getSimplePrices(any(), any()) }
    }

    @Test
    fun `resolveUsdToQuoteRate caches FX rate in Room for 30 minutes and falls back to stale on error`() = runBlocking {
        coEvery {
            simplePriceService.getSimplePrices(listOf("tether"), "brl")
        } returns mapOf("tether" to SimpleCoinPrice(price = 5.45, change24h = 0.0, lastUpdatedAtSeconds = 1000L))

        val first = service.resolveUsdToQuoteRate("brl")
        Assert.assertEquals(5.45, first!!, 0.0001)

        // Within 30 min TTL -> cache hit, no network call
        cacheStore.nowMillis += 10 * 60_000L
        val second = service.resolveUsdToQuoteRate("brl")
        Assert.assertEquals(5.45, second!!, 0.0001)
        coVerify(exactly = 1) { simplePriceService.getSimplePrices(listOf("tether"), "brl") }

        // After 30 min TTL, if CoinGecko fails -> falls back to stale cached rate
        cacheStore.nowMillis += CoinWebSocketServiceImpl.FX_CACHE_TTL_MS + 1_000L
        coEvery { simplePriceService.getSimplePrices(listOf("tether"), "brl") } throws RuntimeException("429")
        val fallback = service.resolveUsdToQuoteRate("brl")
        Assert.assertEquals(5.45, fallback!!, 0.0001)
    }
}
