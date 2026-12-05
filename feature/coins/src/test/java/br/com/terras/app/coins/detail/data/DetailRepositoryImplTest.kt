package br.com.terras.app.coins.detail.data

import br.com.terras.app.coins.MainDispatcherRule
import br.com.terras.app.coins.detail.network.ApiServiceDetail
import br.com.terras.app.coins.detail.presentation.DaysOfChart
import br.com.terras.app.coins.mockCoinDetailChartResponseStub
import br.com.terras.app.coins.mockCoinDetailResponseStub
import br.com.terras.app.coins.mockCoinInsightResponseStub
import br.com.terras.app.database.cache.CachedListSnapshot
import br.com.terras.app.database.cache.ListCacheStore
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.serialization.json.Json
import org.junit.Assert
import org.junit.Before
import org.junit.Rule
import org.junit.Test

private class InMemoryDetailCacheStore(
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
    override suspend fun invalidateOtherPages(category: String, currency: String, keepKey: String) = Unit
    override suspend fun <T> singleFlight(key: String, block: suspend () -> T): T = block()
}

@OptIn(ExperimentalCoroutinesApi::class)
class DetailRepositoryImplTest {
    private val services: ApiServiceDetail = mockk(relaxed = true)
    private lateinit var cacheStore: InMemoryDetailCacheStore
    private lateinit var repository: DetailRepository

    @get:Rule
    val mainRule = MainDispatcherRule(UnconfinedTestDispatcher())

    @Before
    fun setup() {
        cacheStore = InMemoryDetailCacheStore()
        repository = DetailRepositoryImpl(services, cacheStore)
    }

    @Test
    fun `WHEN getDetailById THEN should return success response`() = runBlocking {
        val id = "btc"
        coEvery {
            services.getDetailById(id)
        } returns mockCoinDetailResponseStub

        val result = repository.getDetailById(id)

        Assert.assertEquals(result, Result.success(mockCoinDetailResponseStub))
    }

    @Test
    fun `WHEN getDetailById within 15m TTL THEN serves Room cache without network call`() = runBlocking {
        val id = "bitcoin"
        coEvery { services.getDetailById(id) } returns mockCoinDetailResponseStub

        val first = repository.getDetailById(id)
        cacheStore.nowMillis += 5 * 60_000L
        val second = repository.getDetailById(id)

        Assert.assertEquals(Result.success(mockCoinDetailResponseStub), first)
        Assert.assertEquals(Result.success(mockCoinDetailResponseStub), second)
        coVerify(exactly = 1) { services.getDetailById(id) }
    }

    @Test
    fun `WHEN getDetailById cache expired and API fails with 429 THEN falls back to stale cache and records stale timestamp`() = runBlocking {
        val id = "bitcoin"
        val initialFetchedAt = cacheStore.nowMillis
        coEvery { services.getDetailById(id) } returns mockCoinDetailResponseStub
        repository.getDetailById(id)

        cacheStore.nowMillis += DetailRepositoryImpl.DETAIL_TTL_MILLIS + 60_000L
        coEvery { services.getDetailById(id) } throws RuntimeException("HTTP 429")

        val fallback = repository.getDetailById(id)

        Assert.assertEquals(Result.success(mockCoinDetailResponseStub), fallback)
        Assert.assertEquals(initialFetchedAt, repository.latestStaleSnapshotTimestampMillis())
    }

    @Test
    fun `WHEN getChartDetailById THEN should return success response`() = runBlocking {
        val id = "btc"
        val days = DaysOfChart.DAY
        coEvery {
            services.getChartDetailById(id, days.value)
        } returns mockCoinDetailChartResponseStub

        val result = repository.getChartDetailById(id, days.value)

        Assert.assertEquals(result, Result.success(mockCoinDetailChartResponseStub))
    }

    @Test
    fun `WHEN getInsightsByCoinId THEN should return success response`() = runBlocking {
        val coinId = "bitcoin"
        val response = listOf(mockCoinInsightResponseStub)
        coEvery {
            services.getInsightsByCoinId(coinId)
        } returns response

        val result = repository.getInsightsByCoinId(coinId)

        Assert.assertEquals(Result.success(response), result)
    }
}