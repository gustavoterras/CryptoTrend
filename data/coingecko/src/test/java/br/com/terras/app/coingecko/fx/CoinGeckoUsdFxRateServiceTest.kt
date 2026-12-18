package br.com.terras.app.coingecko.fx

import br.com.terras.app.coingecko.price.CoinGeckoSimplePriceService
import br.com.terras.app.coingecko.price.SimpleCoinPrice
import br.com.terras.app.database.cache.CachedListSnapshot
import br.com.terras.app.database.cache.ListCacheStore
import br.com.terras.app.network.resilience.InMemoryNetworkCircuitBreaker
import br.com.terras.app.network.resilience.NoOpNetworkCircuitBreaker
import io.ktor.client.HttpClient
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert
import org.junit.Test
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread

private class InMemoryUsdFxCacheStore(
    var nowMillis: Long = 1_000_000L
) : ListCacheStore {
    override val json: Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
    }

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
        snapshots[cacheKey] = CachedListSnapshot(
            cacheKey = cacheKey,
            category = category,
            currency = currency,
            payloadJson = payloadJson,
            fetchedAtMillis = fetchedAtMillis,
            priceUpdatedAtMillis = priceUpdatedAtMillis
        )
    }

    override suspend fun updatePricesOnly(
        cacheKey: String,
        updatedPayloadJson: String,
        priceUpdatedAtMillis: Long
    ) = Unit

    override suspend fun invalidateByPrefix(keyPrefix: String) = Unit

    override suspend fun invalidateOtherPages(
        category: String,
        currency: String,
        keepKey: String
    ) = Unit

    override suspend fun <T> singleFlight(key: String, block: suspend () -> T): T = block()
}

class CoinGeckoUsdFxRateServiceTest {

    private val simplePriceService: CoinGeckoSimplePriceService = mockk()
    private val cacheStore = InMemoryUsdFxCacheStore()
    private val service = CoinGeckoUsdFxRateService(
        simplePriceService = simplePriceService,
        cacheStore = cacheStore,
        circuitBreaker = NoOpNetworkCircuitBreaker
    )

    @Test
    fun `resolveUsdToQuoteRate returns 1_0 for usd without calling network`() = runBlocking {
        val rate = service.resolveUsdToQuoteRate("usd")
        val cachedRate = service.getCachedUsdToQuoteRate("USD")

        Assert.assertEquals(1.0, rate!!, 0.0001)
        Assert.assertEquals(1.0, cachedRate!!, 0.0001)
        coVerify(exactly = 0) { simplePriceService.getSimplePrices(any(), any()) }
    }

    @Test
    fun `resolveUsdToQuoteRate caches rate for 30 minutes and falls back to stale on failure`() = runBlocking {
        coEvery {
            simplePriceService.getSimplePrices(listOf("tether"), "brl")
        } returns mapOf("tether" to SimpleCoinPrice(price = 5.42, change24h = 0.0, lastUpdatedAtSeconds = 1000L))

        val first = service.resolveUsdToQuoteRate("brl")
        Assert.assertEquals(5.42, first!!, 0.0001)
        Assert.assertEquals(5.42, service.getCachedUsdToQuoteRate("brl")!!, 0.0001)

        cacheStore.nowMillis += 10 * 60_000L
        val second = service.resolveUsdToQuoteRate("brl")
        Assert.assertEquals(5.42, second!!, 0.0001)
        coVerify(exactly = 1) { simplePriceService.getSimplePrices(listOf("tether"), "brl") }

        cacheStore.nowMillis += CoinGeckoUsdFxRateService.FX_CACHE_TTL_MS + 1_000L
        coEvery { simplePriceService.getSimplePrices(listOf("tether"), "brl") } throws RuntimeException("429")
        val staleFallback = service.resolveUsdToQuoteRate("brl")
        Assert.assertEquals(5.42, staleFallback!!, 0.0001)
    }

    @Test
    fun `resolveUsdToQuoteRate falls back to Coinbase exchange-rates when CoinGecko fails on cold cache`() = runBlocking {
        val server = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))
        val body = """{"data":{"currency":"USD","rates":{"BRL":"5.678","EUR":"0.92"}}}"""
        val serverThread = thread(isDaemon = true) {
            runCatching {
                server.accept().use { socket ->
                    val reader = socket.getInputStream().bufferedReader()
                    while (true) {
                        val line = reader.readLine() ?: break
                        if (line.isEmpty()) break
                    }
                    val response = buildString {
                        append("HTTP/1.1 200 OK\r\n")
                        append("Content-Type: application/json\r\n")
                        append("Content-Length: ${body.toByteArray().size}\r\n")
                        append("Connection: close\r\n\r\n")
                        append(body)
                    }
                    socket.getOutputStream().write(response.toByteArray())
                    socket.getOutputStream().flush()
                }
            }
        }
        val client = HttpClient()
        try {
            val circuitBreaker = InMemoryNetworkCircuitBreaker(clockMillis = { cacheStore.nowMillis })
            val fallbackEnabledService = CoinGeckoUsdFxRateService(
                simplePriceService = simplePriceService,
                cacheStore = cacheStore,
                circuitBreaker = circuitBreaker,
                fallbackHttpClient = client,
                coinbaseRatesUrl = "http://127.0.0.1:${server.localPort}/v2/exchange-rates?currency=USD"
            )

            coEvery {
                simplePriceService.getSimplePrices(listOf("tether"), "brl")
            } throws RuntimeException("429 Too Many Requests")

            val resolved = fallbackEnabledService.resolveUsdToQuoteRate("brl")
            Assert.assertEquals(5.678, resolved!!, 0.0001)
            Assert.assertEquals(5.678, fallbackEnabledService.getCachedUsdToQuoteRate("brl")!!, 0.0001)
        } finally {
            client.close()
            server.close()
            serverThread.join(1_000L)
        }
    }
}
