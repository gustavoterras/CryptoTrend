package br.com.terras.app.coins.detail.data

import br.com.terras.app.coins.detail.data.model.CoinDetailMarketChartResponse
import br.com.terras.app.coins.detail.data.model.CoinDetailResponse
import br.com.terras.app.coins.detail.data.model.CoinInsightResponse
import br.com.terras.app.coins.detail.network.ApiServiceDetail
import br.com.terras.app.common.defaultContentLocale
import br.com.terras.app.database.cache.ListCacheStore
import br.com.terras.app.database.cache.NoOpListCacheStore
import br.com.terras.app.database.cache.decodeOrNull
import br.com.terras.app.database.cache.encodePayload
import br.com.terras.app.network.resilience.NetworkCircuitBreaker
import br.com.terras.app.network.resilience.NoOpNetworkCircuitBreaker
import br.com.terras.app.network.resilience.ProviderId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import javax.inject.Inject

interface DetailRepository {
    fun latestStaleSnapshotTimestampMillis(): Long? = null

    suspend fun getDetailById(id: String): Result<CoinDetailResponse>
    suspend fun getChartDetailById(id: String, days: Int): Result<CoinDetailMarketChartResponse>
    suspend fun getInsightsByCoinId(coinId: String): Result<List<CoinInsightResponse>>
}

class DetailRepositoryImpl @Inject constructor(
    private val api: ApiServiceDetail,
    private val cacheStore: ListCacheStore = NoOpListCacheStore,
    private val circuitBreaker: NetworkCircuitBreaker = NoOpNetworkCircuitBreaker
) : DetailRepository {

    private val _staleSnapshotTimestampMillis = MutableStateFlow<Long?>(null)
    val staleSnapshotTimestampMillis: StateFlow<Long?> = _staleSnapshotTimestampMillis.asStateFlow()

    override fun latestStaleSnapshotTimestampMillis(): Long? = _staleSnapshotTimestampMillis.value

    override suspend fun getDetailById(id: String): Result<CoinDetailResponse> {
        val cleanId = id.trim().lowercase(Locale.US)
        val lang = defaultContentLocale().language.lowercase(Locale.US).ifEmpty { "en" }
        val key = "coin_detail:$cleanId:$lang:$CANONICAL_CURRENCY"

        val snapshot = cacheStore.getSnapshot(key)
        val cached = snapshot?.let { cacheStore.decodeOrNull<CoinDetailResponse>(it.payloadJson) }
        if (snapshot != null && cached != null) {
            val age = cacheStore.currentTimeMillis() - snapshot.fetchedAtMillis
            if (age <= DETAIL_TTL_MILLIS) {
                _staleSnapshotTimestampMillis.value = null
                return Result.success(cached)
            }
        }

        return cacheStore.singleFlight(key) {
            try {
                val response = circuitBreaker.execute(ProviderId.COINGECKO) {
                    api.getDetailById(id)
                }
                cacheStore.putSnapshot(
                    cacheKey = key,
                    category = CATEGORY_COIN_DETAIL,
                    currency = CANONICAL_CURRENCY,
                    payloadJson = cacheStore.encodePayload(response)
                )
                _staleSnapshotTimestampMillis.value = null
                Result.success(response)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (cached != null) {
                    _staleSnapshotTimestampMillis.value = snapshot?.fetchedAtMillis
                    Result.success(cached)
                } else {
                    Result.failure(e)
                }
            }
        }
    }

    override suspend fun getChartDetailById(id: String, days: Int): Result<CoinDetailMarketChartResponse> {
        val cleanId = id.trim().lowercase(Locale.US)
        val resolvedApiDays = br.com.terras.app.coins.detail.presentation.DaysOfChart.resolveApiDays(days)
        val key = "coin_chart:$cleanId:$resolvedApiDays:$CANONICAL_CURRENCY"
        val ttlMillis = chartTtlMillis(resolvedApiDays)

        val snapshot = cacheStore.getSnapshot(key)
        val cached = snapshot?.let { cacheStore.decodeOrNull<CoinDetailMarketChartResponse>(it.payloadJson) }
        if (snapshot != null && cached != null) {
            val age = cacheStore.currentTimeMillis() - snapshot.fetchedAtMillis
            if (age <= ttlMillis) {
                return Result.success(cached)
            }
        }

        return cacheStore.singleFlight(key) {
            try {
                val response = circuitBreaker.execute(ProviderId.COINGECKO) {
                    api.getChartDetailById(id, days)
                }
                cacheStore.putSnapshot(
                    cacheKey = key,
                    category = CATEGORY_COIN_CHART,
                    currency = CANONICAL_CURRENCY,
                    payloadJson = cacheStore.encodePayload(response)
                )
                _staleSnapshotTimestampMillis.value = null
                Result.success(response)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (cached != null) {
                    _staleSnapshotTimestampMillis.value = snapshot?.fetchedAtMillis
                    Result.success(cached)
                } else {
                    Result.failure(e)
                }
            }
        }
    }

    override suspend fun getInsightsByCoinId(coinId: String): Result<List<CoinInsightResponse>> {
        val cleanId = coinId.trim().lowercase(Locale.US)
        val key = "coin_insights:$cleanId"

        val snapshot = cacheStore.getSnapshot(key)
        val cached = snapshot?.let { cacheStore.decodeOrNull<List<CoinInsightResponse>>(it.payloadJson) }
        if (snapshot != null && cached != null) {
            val age = cacheStore.currentTimeMillis() - snapshot.fetchedAtMillis
            if (age <= INSIGHTS_TTL_MILLIS) {
                return Result.success(cached)
            }
        }

        return cacheStore.singleFlight(key) {
            try {
                val response = circuitBreaker.execute(ProviderId.COINGECKO) {
                    api.getInsightsByCoinId(coinId)
                }
                cacheStore.putSnapshot(
                    cacheKey = key,
                    category = CATEGORY_COIN_INSIGHTS,
                    currency = "global",
                    payloadJson = cacheStore.encodePayload(response)
                )
                Result.success(response)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (cached != null) {
                    Result.success(cached)
                } else {
                    Result.failure(e)
                }
            }
        }
    }

    private fun chartTtlMillis(days: Int): Long = when {
        days <= 1 -> CHART_SHORT_TTL_MILLIS
        days <= 30 -> CHART_MEDIUM_TTL_MILLIS
        else -> CHART_LONG_TTL_MILLIS
    }

    internal companion object {
        internal const val CANONICAL_CURRENCY = "usd"
        internal const val CATEGORY_COIN_DETAIL = "coin_detail"
        internal const val CATEGORY_COIN_CHART = "coin_chart"
        internal const val CATEGORY_COIN_INSIGHTS = "coin_insights"

        internal const val DETAIL_TTL_MILLIS = 15 * 60_000L
        internal const val CHART_SHORT_TTL_MILLIS = 3 * 60_000L
        internal const val CHART_MEDIUM_TTL_MILLIS = 15 * 60_000L
        internal const val CHART_LONG_TTL_MILLIS = 60 * 60_000L
        internal const val INSIGHTS_TTL_MILLIS = 30 * 60_000L
    }
}