package br.com.terras.app.coins.list.data

import br.com.terras.app.coingecko.price.CoinGeckoSimplePriceService
import br.com.terras.app.coingecko.price.NoOpCoinGeckoSimplePriceService
import br.com.terras.app.coins.list.data.model.CoinsResponse
import br.com.terras.app.coins.list.data.model.GlobalMarketResponse
import br.com.terras.app.coins.list.data.model.RwaDetailResponse
import br.com.terras.app.coins.list.data.model.RwaMarketResponse
import br.com.terras.app.coins.list.data.model.TrendingCoinsResponse
import br.com.terras.app.coins.list.network.ApiServiceCoins
import br.com.terras.app.common.currentVsCurrency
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
import javax.inject.Inject

interface CoinsRepository {
    fun latestStaleSnapshotTimestampMillis(): Long? = null

    suspend fun getCoins(page: Int = 1): Result<List<CoinsResponse>>
    suspend fun getTrendingCoins(): Result<TrendingCoinsResponse>

    suspend fun getCachedCoins(page: Int = 1): List<CoinsResponse>? = null
    suspend fun getCoins(page: Int, forceRefresh: Boolean): Result<List<CoinsResponse>> = getCoins(page)
    suspend fun getCachedTrendingCoins(): TrendingCoinsResponse? = null
    suspend fun getTrendingCoins(forceRefresh: Boolean): Result<TrendingCoinsResponse> = getTrendingCoins()
    suspend fun getCachedGlobalMarketData(): GlobalMarketResponse? = null
    suspend fun getGlobalMarketData(forceRefresh: Boolean = false): Result<GlobalMarketResponse> =
        Result.failure(UnsupportedOperationException("Global market data not implemented"))
    suspend fun getCachedRwaMarkets(page: Int = 1, assetType: String? = null): List<RwaMarketResponse>? = null
    suspend fun getRwaMarkets(
        page: Int = 1,
        assetType: String? = null,
        forceRefresh: Boolean = false
    ): Result<List<RwaMarketResponse>> = Result.success(emptyList())
    suspend fun getRwaDetail(rwaId: String): Result<RwaDetailResponse> =
        Result.failure(UnsupportedOperationException("RWA detail not implemented"))
}

class CoinsRepositoryImpl @Inject constructor(
    private val api: ApiServiceCoins,
    private val simplePriceService: CoinGeckoSimplePriceService = NoOpCoinGeckoSimplePriceService,
    private val cacheStore: ListCacheStore = NoOpListCacheStore,
    private val circuitBreaker: NetworkCircuitBreaker = NoOpNetworkCircuitBreaker
) : CoinsRepository {

    private val _staleSnapshotTimestampMillis = MutableStateFlow<Long?>(null)
    val staleSnapshotTimestampMillis: StateFlow<Long?> = _staleSnapshotTimestampMillis.asStateFlow()

    override fun latestStaleSnapshotTimestampMillis(): Long? = _staleSnapshotTimestampMillis.value

    override suspend fun getCoins(page: Int): Result<List<CoinsResponse>> =
        getCoins(page = page, forceRefresh = false)

    override suspend fun getCachedCoins(page: Int): List<CoinsResponse>? {
        val safePage = page.coerceAtLeast(1)
        val currency = currentVsCurrency()
        val key = coinsMarketKey(safePage, currency)
        val snapshot = cacheStore.getSnapshot(key) ?: return null
        return cacheStore.decodeOrNull<List<CoinsResponse>>(snapshot.payloadJson)
    }

    override suspend fun getCoins(page: Int, forceRefresh: Boolean): Result<List<CoinsResponse>> {
        val safePage = page.coerceAtLeast(1)
        val currency = currentVsCurrency()
        val key = coinsMarketKey(safePage, currency)

        val snapshot = cacheStore.getSnapshot(key)
        val cachedList = snapshot?.let { cacheStore.decodeOrNull<List<CoinsResponse>>(it.payloadJson) }

        if (forceRefresh) {
            return cacheStore.singleFlight("$key:force") {
                val result = fetchAndCacheCoins(
                    page = safePage,
                    key = key,
                    currency = currency,
                    fallbackSnapshot = cachedList,
                    fallbackTimestampMillis = snapshot?.fetchedAtMillis,
                    invalidateOtherPagesOnSuccess = safePage == 1
                )
                result
            }
        }

        if (snapshot != null && cachedList != null) {
            val now = cacheStore.currentTimeMillis()
            val structuralAge = now - snapshot.fetchedAtMillis
            val priceAge = now - snapshot.priceUpdatedAtMillis

            if (structuralAge <= COINS_LIST_TTL_MILLIS) {
                if (priceAge <= PRICE_TTL_MILLIS) {
                    return Result.success(cachedList)
                }
                return overlaySimplePrices(
                    key = key,
                    currency = currency,
                    cachedList = cachedList
                )
            }
            return cacheStore.singleFlight(key) {
                fetchAndCacheCoins(
                    page = safePage,
                    key = key,
                    currency = currency,
                    fallbackSnapshot = cachedList,
                    fallbackTimestampMillis = snapshot.fetchedAtMillis
                )
            }
        }

        return cacheStore.singleFlight(key) {
            fetchAndCacheCoins(
                page = safePage,
                key = key,
                currency = currency,
                fallbackSnapshot = null,
                fallbackTimestampMillis = null
            )
        }
    }

    override suspend fun getTrendingCoins(): Result<TrendingCoinsResponse> =
        getTrendingCoins(forceRefresh = false)

    override suspend fun getCachedTrendingCoins(): TrendingCoinsResponse? {
        val snapshot = cacheStore.getSnapshot(TRENDING_CACHE_KEY) ?: return null
        return cacheStore.decodeOrNull<TrendingCoinsResponse>(snapshot.payloadJson)
    }

    override suspend fun getTrendingCoins(forceRefresh: Boolean): Result<TrendingCoinsResponse> {
        val snapshot = cacheStore.getSnapshot(TRENDING_CACHE_KEY)
        val cached = snapshot?.let { cacheStore.decodeOrNull<TrendingCoinsResponse>(it.payloadJson) }

        if (forceRefresh) {
            return cacheStore.singleFlight("$TRENDING_CACHE_KEY:force") {
                fetchAndCacheTrending(
                    fallbackSnapshot = cached,
                    fallbackTimestampMillis = snapshot?.fetchedAtMillis
                )
            }
        }

        if (snapshot != null && cached != null) {
            val age = cacheStore.currentTimeMillis() - snapshot.fetchedAtMillis
            if (age <= TRENDING_TTL_MILLIS) {
                return Result.success(cached)
            }
            return cacheStore.singleFlight(TRENDING_CACHE_KEY) {
                fetchAndCacheTrending(
                    fallbackSnapshot = cached,
                    fallbackTimestampMillis = snapshot.fetchedAtMillis
                )
            }
        }

        return cacheStore.singleFlight(TRENDING_CACHE_KEY) {
            fetchAndCacheTrending(fallbackSnapshot = null, fallbackTimestampMillis = null)
        }
    }

    override suspend fun getCachedGlobalMarketData(): GlobalMarketResponse? {
        val snapshot = cacheStore.getSnapshot(GLOBAL_MARKET_CACHE_KEY) ?: return null
        return cacheStore.decodeOrNull<GlobalMarketResponse>(snapshot.payloadJson)
    }

    override suspend fun getGlobalMarketData(forceRefresh: Boolean): Result<GlobalMarketResponse> {
        val snapshot = cacheStore.getSnapshot(GLOBAL_MARKET_CACHE_KEY)
        val cached = snapshot?.let { cacheStore.decodeOrNull<GlobalMarketResponse>(it.payloadJson) }

        if (forceRefresh) {
            return cacheStore.singleFlight("$GLOBAL_MARKET_CACHE_KEY:force") {
                fetchAndCacheGlobalMarketData(
                    fallbackSnapshot = cached,
                    fallbackTimestampMillis = snapshot?.fetchedAtMillis
                )
            }
        }

        if (snapshot != null && cached != null) {
            val age = cacheStore.currentTimeMillis() - snapshot.fetchedAtMillis
            if (age <= GLOBAL_MARKET_TTL_MILLIS) {
                return Result.success(cached)
            }
            return cacheStore.singleFlight(GLOBAL_MARKET_CACHE_KEY) {
                fetchAndCacheGlobalMarketData(
                    fallbackSnapshot = cached,
                    fallbackTimestampMillis = snapshot.fetchedAtMillis
                )
            }
        }

        return cacheStore.singleFlight(GLOBAL_MARKET_CACHE_KEY) {
            fetchAndCacheGlobalMarketData(fallbackSnapshot = null, fallbackTimestampMillis = null)
        }
    }

    override suspend fun getCachedRwaMarkets(
        page: Int,
        assetType: String?
    ): List<RwaMarketResponse>? {
        val safePage = page.coerceAtLeast(1)
        val key = rwaMarketKey(safePage, assetType)
        val snapshot = cacheStore.getSnapshot(key) ?: return null
        return cacheStore.decodeOrNull<List<RwaMarketResponse>>(snapshot.payloadJson)
    }

    override suspend fun getRwaMarkets(
        page: Int,
        assetType: String?,
        forceRefresh: Boolean
    ): Result<List<RwaMarketResponse>> {
        val safePage = page.coerceAtLeast(1)
        val normalizedType = assetType?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
        val key = rwaMarketKey(safePage, normalizedType)

        val snapshot = cacheStore.getSnapshot(key)
        val cached = snapshot?.let { cacheStore.decodeOrNull<List<RwaMarketResponse>>(it.payloadJson) }

        if (forceRefresh) {
            return cacheStore.singleFlight("$key:force") {
                fetchAndCacheRwaMarkets(
                    page = safePage,
                    assetType = normalizedType,
                    key = key,
                    fallbackSnapshot = cached,
                    fallbackTimestampMillis = snapshot?.fetchedAtMillis,
                    invalidateOtherPagesOnSuccess = safePage == 1
                )
            }
        }

        if (snapshot != null && cached != null) {
            val age = cacheStore.currentTimeMillis() - snapshot.fetchedAtMillis
            if (age <= RWA_LIST_TTL_MILLIS) {
                return Result.success(cached)
            }
            return cacheStore.singleFlight(key) {
                fetchAndCacheRwaMarkets(
                    page = safePage,
                    assetType = normalizedType,
                    key = key,
                    fallbackSnapshot = cached,
                    fallbackTimestampMillis = snapshot.fetchedAtMillis
                )
            }
        }

        return cacheStore.singleFlight(key) {
            fetchAndCacheRwaMarkets(
                page = safePage,
                assetType = normalizedType,
                key = key,
                fallbackSnapshot = null,
                fallbackTimestampMillis = null
            )
        }
    }

    override suspend fun getRwaDetail(rwaId: String): Result<RwaDetailResponse> {
        val cleanId = rwaId.trim()
        if (cleanId.isEmpty()) return Result.failure(IllegalArgumentException("RWA id is blank"))
        val cacheKey = "rwa_detail:${cleanId.lowercase()}"
        val snapshot = cacheStore.getSnapshot(cacheKey)
        val cached = snapshot?.let { cacheStore.decodeOrNull<RwaDetailResponse>(it.payloadJson) }
        if (snapshot != null && cached != null &&
            cacheStore.currentTimeMillis() - snapshot.fetchedAtMillis <= RWA_DETAIL_TTL_MILLIS
        ) {
            return Result.success(cached)
        }

        return cacheStore.singleFlight(cacheKey) {
            try {
                val response = circuitBreaker.execute(ProviderId.COINGECKO) {
                    api.getRwaDetail(cleanId)
                }
                cacheStore.putSnapshot(
                    cacheKey = cacheKey,
                    category = CATEGORY_RWA_MARKET,
                    currency = "global",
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

    private suspend fun fetchAndCacheCoins(
        page: Int,
        key: String,
        currency: String,
        fallbackSnapshot: List<CoinsResponse>?,
        fallbackTimestampMillis: Long?,
        invalidateOtherPagesOnSuccess: Boolean = false
    ): Result<List<CoinsResponse>> {
        return try {
            val response = circuitBreaker.execute(ProviderId.COINGECKO) {
                api.getCoins(page)
            }
            if (invalidateOtherPagesOnSuccess) {
                cacheStore.invalidateOtherPages(
                    category = CATEGORY_COINS_MARKET,
                    currency = currency,
                    keepKey = key
                )
            }
            cacheStore.putSnapshot(
                cacheKey = key,
                category = CATEGORY_COINS_MARKET,
                currency = currency,
                payloadJson = cacheStore.encodePayload(response)
            )
            _staleSnapshotTimestampMillis.value = null
            Result.success(response)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (fallbackSnapshot != null) {
                _staleSnapshotTimestampMillis.value = fallbackTimestampMillis ?: cacheStore.currentTimeMillis()
                Result.success(fallbackSnapshot)
            } else {
                Result.failure(e)
            }
        }
    }

    private suspend fun fetchAndCacheTrending(
        fallbackSnapshot: TrendingCoinsResponse?,
        fallbackTimestampMillis: Long?
    ): Result<TrendingCoinsResponse> {
        return try {
            val response = circuitBreaker.execute(ProviderId.COINGECKO) {
                api.getTrendingCoins()
            }
            cacheStore.putSnapshot(
                cacheKey = TRENDING_CACHE_KEY,
                category = CATEGORY_TRENDING,
                currency = "global",
                payloadJson = cacheStore.encodePayload(response)
            )
            _staleSnapshotTimestampMillis.value = null
            Result.success(response)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (fallbackSnapshot != null) {
                _staleSnapshotTimestampMillis.value = fallbackTimestampMillis ?: cacheStore.currentTimeMillis()
                Result.success(fallbackSnapshot)
            } else {
                Result.failure(e)
            }
        }
    }

    private suspend fun fetchAndCacheGlobalMarketData(
        fallbackSnapshot: GlobalMarketResponse?,
        fallbackTimestampMillis: Long?
    ): Result<GlobalMarketResponse> {
        return try {
            val response = circuitBreaker.execute(ProviderId.COINGECKO) {
                api.getGlobalMarketData()
            }
            cacheStore.putSnapshot(
                cacheKey = GLOBAL_MARKET_CACHE_KEY,
                category = CATEGORY_GLOBAL_MARKET,
                currency = "global",
                payloadJson = cacheStore.encodePayload(response)
            )
            _staleSnapshotTimestampMillis.value = null
            Result.success(response)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (fallbackSnapshot != null) {
                _staleSnapshotTimestampMillis.value = fallbackTimestampMillis ?: cacheStore.currentTimeMillis()
                Result.success(fallbackSnapshot)
            } else {
                Result.failure(e)
            }
        }
    }

    private suspend fun overlaySimplePrices(
        key: String,
        currency: String,
        cachedList: List<CoinsResponse>
    ): Result<List<CoinsResponse>> {
        return cacheStore.singleFlight("$key:price_overlay") {
            val updatedList = runCatching {
                val ids = cachedList.map { it.id }
                val quotes = circuitBreaker.execute(ProviderId.COINGECKO) {
                    simplePriceService.getSimplePrices(ids, currency)
                }
                if (quotes.isEmpty()) {
                    cachedList
                } else {
                    cachedList.map { coin ->
                        val fresh = quotes[coin.id] ?: return@map coin
                        coin.copy(
                            price = fresh.price,
                            priceChangePercentage = fresh.change24h ?: coin.priceChangePercentage
                        )
                    }.also { merged ->
                        cacheStore.updatePricesOnly(
                            cacheKey = key,
                            updatedPayloadJson = cacheStore.encodePayload(merged),
                            priceUpdatedAtMillis = cacheStore.currentTimeMillis()
                        )
                    }
                }
            }.getOrDefault(cachedList)
            Result.success(updatedList)
        }
    }

    private suspend fun fetchAndCacheRwaMarkets(
        page: Int,
        assetType: String?,
        key: String,
        fallbackSnapshot: List<RwaMarketResponse>?,
        fallbackTimestampMillis: Long?,
        invalidateOtherPagesOnSuccess: Boolean = false
    ): Result<List<RwaMarketResponse>> {
        return try {
            val response = circuitBreaker.execute(ProviderId.COINGECKO) {
                api.getRwaMarkets(page = page, assetType = assetType)
            }
            if (invalidateOtherPagesOnSuccess) {
                cacheStore.invalidateOtherPages(
                    category = CATEGORY_RWA_MARKET,
                    currency = assetType ?: "all",
                    keepKey = key
                )
            }
            cacheStore.putSnapshot(
                cacheKey = key,
                category = CATEGORY_RWA_MARKET,
                currency = assetType ?: "all",
                payloadJson = cacheStore.encodePayload(response)
            )
            _staleSnapshotTimestampMillis.value = null
            Result.success(response)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (fallbackSnapshot != null) {
                _staleSnapshotTimestampMillis.value = fallbackTimestampMillis ?: cacheStore.currentTimeMillis()
                Result.success(fallbackSnapshot)
            } else {
                Result.failure(e)
            }
        }
    }

    private fun coinsMarketKey(page: Int, currency: String): String =
        "coins_market:page_${page}:$currency"

    private fun rwaMarketKey(page: Int, assetType: String?): String {
        val typeKey = assetType?.trim()?.lowercase()?.takeIf { it.isNotEmpty() } ?: "all"
        return "rwa_market:${typeKey}:page_$page"
    }

    internal companion object {
        private const val TRENDING_CACHE_KEY = "coins_trending:global"
        private const val GLOBAL_MARKET_CACHE_KEY = "global_market:global"

        internal const val CATEGORY_COINS_MARKET = "coins_market"
        internal const val CATEGORY_TRENDING = "trending"
        internal const val CATEGORY_GLOBAL_MARKET = "global_market"
        internal const val CATEGORY_RWA_MARKET = "rwa_market"
        internal const val COINS_LIST_TTL_MILLIS = 10 * 60_000L
        internal const val RWA_LIST_TTL_MILLIS = 10 * 60_000L
        internal const val RWA_DETAIL_TTL_MILLIS = 15 * 60_000L
        internal const val PRICE_TTL_MILLIS = 60_000L
        internal const val TRENDING_TTL_MILLIS = 15 * 60_000L
        internal const val GLOBAL_MARKET_TTL_MILLIS = 30 * 60_000L
    }
}