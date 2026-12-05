package br.com.terras.app.portfolio.data

import br.com.terras.app.database.cache.CachedListSnapshot
import br.com.terras.app.database.cache.ListCacheStore
import br.com.terras.app.portfolio.network.ApiServicePortfolio
import br.com.terras.app.portfolio.network.PortfolioMarketChartDto
import br.com.terras.app.portfolio.network.PortfolioMarketCoinDto
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert
import org.junit.Before
import org.junit.Test

private class InMemoryPortfolioCacheStore(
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

    override suspend fun updatePricesOnly(cacheKey: String, updatedPayloadJson: String, priceUpdatedAtMillis: Long) = Unit
    override suspend fun invalidateByPrefix(keyPrefix: String) = Unit
    override suspend fun invalidateOtherPages(category: String, currency: String, keepKey: String) = Unit
    override suspend fun <T> singleFlight(key: String, block: suspend () -> T): T = block()
}

class PortfolioMarketRepositoryImplTest {

    private val api: ApiServicePortfolio = mockk()
    private lateinit var cacheStore: InMemoryPortfolioCacheStore
    private lateinit var repository: PortfolioMarketRepository

    @Before
    fun setup() {
        cacheStore = InMemoryPortfolioCacheStore()
        repository = PortfolioMarketRepositoryImpl(api, cacheStore)
    }

    @Test
    fun `getMarketQuotes serves Room cache within 2m TTL and falls back to stale cache on 429`() = runBlocking {
        val btcDto = PortfolioMarketCoinDto(
            id = "bitcoin",
            symbol = "btc",
            name = "Bitcoin",
            image = "https://example.com/btc.png",
            currentPrice = 95000.0,
            priceChangePercentage24h = 2.1
        )
        coEvery { api.getMarketQuotesByIds("bitcoin") } returns listOf(btcDto)

        val first = repository.getMarketQuotes(listOf("bitcoin")).getOrThrow()
        Assert.assertEquals(95000.0, first["bitcoin"]!!.currentPrice, 0.001)

        // Within 2m TTL -> cache hit
        cacheStore.nowMillis += 60_000L
        val second = repository.getMarketQuotes(listOf("bitcoin")).getOrThrow()
        Assert.assertEquals(95000.0, second["bitcoin"]!!.currentPrice, 0.001)
        coVerify(exactly = 1) { api.getMarketQuotesByIds("bitcoin") }

        // Expired + 429 -> stale fallback
        cacheStore.nowMillis += PortfolioMarketRepositoryImpl.QUOTES_TTL_MILLIS + 10_000L
        coEvery { api.getMarketQuotesByIds("bitcoin") } throws RuntimeException("HTTP 429")
        val fallback = repository.getMarketQuotes(listOf("bitcoin")).getOrThrow()
        Assert.assertEquals(95000.0, fallback["bitcoin"]!!.currentPrice, 0.001)
    }

    @Test
    fun `getCoinMarketChart caches evolution series for 15m and falls back to stale on error`() = runBlocking {
        val dto = PortfolioMarketChartDto(
            prices = listOf(listOf(1_700_000_000_000.0, 90_000.0), listOf(1_700_003_600_000.0, 91_500.0))
        )
        coEvery { api.getCoinMarketChart("bitcoin", 7) } returns dto

        val first = repository.getCoinMarketChart("bitcoin", 7).getOrThrow()
        Assert.assertEquals(2, first.size)

        cacheStore.nowMillis += 5 * 60_000L
        val second = repository.getCoinMarketChart("bitcoin", 7).getOrThrow()
        Assert.assertEquals(2, second.size)
        coVerify(exactly = 1) { api.getCoinMarketChart("bitcoin", 7) }

        cacheStore.nowMillis += PortfolioMarketRepositoryImpl.CHART_TTL_MILLIS + 1_000L
        coEvery { api.getCoinMarketChart("bitcoin", 7) } throws RuntimeException("HTTP 429")
        val fallback = repository.getCoinMarketChart("bitcoin", 7).getOrThrow()
        Assert.assertEquals(2, fallback.size)
    }
}
