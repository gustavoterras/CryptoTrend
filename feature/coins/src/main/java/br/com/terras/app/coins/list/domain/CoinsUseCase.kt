package br.com.terras.app.coins.list.domain

import br.com.terras.app.coingecko.fx.NoOpUsdFxRateService
import br.com.terras.app.coingecko.fx.UsdFxRateService
import br.com.terras.app.coins.list.data.CoinsRepository
import br.com.terras.app.coins.list.domain.model.CoinVO
import br.com.terras.app.coins.list.domain.model.GlobalMarketVO
import br.com.terras.app.coins.list.domain.model.RwaDetailVO
import br.com.terras.app.coins.list.domain.model.RwaVO
import br.com.terras.app.common.currentVsCurrency
import br.com.terras.app.common.localeForVsCurrency
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import javax.inject.Inject

interface CoinsUseCase {
    fun latestStaleSnapshotTimestampMillis(): Long? = null

    suspend fun getCoins(page: Int = 1): Result<List<CoinVO>>
    suspend fun getTrendingCoins(page: Int = 1): Result<List<CoinVO>>

    suspend fun getCachedCoins(page: Int = 1): List<CoinVO>? = null
    suspend fun getCoins(page: Int, forceRefresh: Boolean): Result<List<CoinVO>> = getCoins(page)
    suspend fun getCachedTrendingCoins(page: Int = 1): List<CoinVO>? = null
    suspend fun getTrendingCoins(page: Int, forceRefresh: Boolean): Result<List<CoinVO>> =
        getTrendingCoins(page)
    suspend fun getCachedGlobalMarketData(): GlobalMarketVO? = null
    suspend fun getGlobalMarketData(forceRefresh: Boolean = false): Result<GlobalMarketVO> =
        Result.failure(UnsupportedOperationException("Global market data not implemented"))
    suspend fun getCachedRwaMarkets(page: Int = 1, assetType: String? = null): List<RwaVO>? = null
    suspend fun getRwaMarkets(
        page: Int = 1,
        assetType: String? = null,
        forceRefresh: Boolean = false
    ): Result<List<RwaVO>> = Result.success(emptyList())
    suspend fun getRwaDetail(
        rwaId: String,
        fallback: RwaVO? = null
    ): Result<RwaDetailVO> = Result.failure(UnsupportedOperationException("RWA detail not implemented"))

    companion object {
        const val CRYPTO_PAGE_SIZE = 20
        const val TRENDING_PAGE_SIZE = 7
        const val RWA_PAGE_SIZE = 20
    }
}

class CoinsUseCaseImpl @Inject constructor(
    private val repository: CoinsRepository,
    private val mapper: CoinsMapper,
    private val fxRateService: UsdFxRateService = NoOpUsdFxRateService
) : CoinsUseCase {

    override fun latestStaleSnapshotTimestampMillis(): Long? =
        repository.latestStaleSnapshotTimestampMillis()

    override suspend fun getCoins(page: Int): Result<List<CoinVO>> =
        getCoins(page = page, forceRefresh = false)

    override suspend fun getCachedCoins(page: Int): List<CoinVO>? {
        val cached = repository.getCachedCoins(page.coerceAtLeast(1)) ?: return null
        return mapper.toCoins(cached)
    }

    override suspend fun getCoins(page: Int, forceRefresh: Boolean): Result<List<CoinVO>> {
        val safePage = page.coerceAtLeast(1)
        val result = if (forceRefresh) {
            repository.getCoins(page = safePage, forceRefresh = true)
        } else {
            repository.getCoins(safePage)
        }
        return result.map { items ->
            mapper.toCoins(items)
        }
    }

    override suspend fun getTrendingCoins(page: Int): Result<List<CoinVO>> =
        getTrendingCoins(page = page, forceRefresh = false)

    override suspend fun getCachedTrendingCoins(page: Int): List<CoinVO>? {
        if (page.coerceAtLeast(1) > 1) return emptyList()
        val cachedTrending = repository.getCachedTrendingCoins() ?: return null
        val displayConfig = resolveDisplayConfig(cacheOnly = true)
        return if (displayConfig != null) {
            mapper.toTrendingCoins(cachedTrending, displayConfig)
        } else {
            mapper.toTrendingCoins(cachedTrending)
        }
    }

    override suspend fun getTrendingCoins(page: Int, forceRefresh: Boolean): Result<List<CoinVO>> {
        val safePage = page.coerceAtLeast(1)
        if (!forceRefresh && safePage > 1) {
            return Result.success(emptyList())
        }
        return coroutineScope {
            val trendingDeferred = async {
                if (forceRefresh) {
                    repository.getTrendingCoins(forceRefresh = true)
                } else {
                    repository.getTrendingCoins()
                }
            }
            val displayConfigDeferred = async {
                resolveDisplayConfig(cacheOnly = false)
            }
            val trendingResult = trendingDeferred.await()
            val displayConfig = displayConfigDeferred.await()
            trendingResult.map { trendingResponse ->
                if (displayConfig != null) {
                    mapper.toTrendingCoins(trendingResponse, displayConfig)
                } else {
                    mapper.toTrendingCoins(trendingResponse)
                }
            }
        }
    }

    override suspend fun getCachedGlobalMarketData(): GlobalMarketVO? {
        val cached = repository.getCachedGlobalMarketData() ?: return null
        return mapper.toGlobalMarket(cached)
    }

    override suspend fun getGlobalMarketData(forceRefresh: Boolean): Result<GlobalMarketVO> {
        return repository.getGlobalMarketData(forceRefresh = forceRefresh).map { response ->
            mapper.toGlobalMarket(response)
        }
    }

    override suspend fun getCachedRwaMarkets(page: Int, assetType: String?): List<RwaVO>? {
        val safePage = page.coerceAtLeast(1)
        val cached = repository.getCachedRwaMarkets(page = safePage, assetType = assetType) ?: return null
        val displayConfig = resolveDisplayConfig(cacheOnly = true)
        return if (displayConfig != null) {
            mapper.toRwas(cached, page = safePage, pageSize = CoinsUseCase.RWA_PAGE_SIZE, displayConfig = displayConfig)
        } else {
            mapper.toRwas(cached, page = safePage, pageSize = CoinsUseCase.RWA_PAGE_SIZE)
        }
    }

    override suspend fun getRwaMarkets(
        page: Int,
        assetType: String?,
        forceRefresh: Boolean
    ): Result<List<RwaVO>> {
        val safePage = page.coerceAtLeast(1)
        return coroutineScope {
            val rwasDeferred = async {
                repository.getRwaMarkets(
                    page = safePage,
                    assetType = assetType,
                    forceRefresh = forceRefresh
                )
            }
            val displayConfigDeferred = async {
                resolveDisplayConfig(cacheOnly = false)
            }
            val rwasResult = rwasDeferred.await()
            val displayConfig = displayConfigDeferred.await()
            rwasResult.map { items ->
                if (displayConfig != null) {
                    mapper.toRwas(items, page = safePage, pageSize = CoinsUseCase.RWA_PAGE_SIZE, displayConfig = displayConfig)
                } else {
                    mapper.toRwas(items, page = safePage, pageSize = CoinsUseCase.RWA_PAGE_SIZE)
                }
            }
        }
    }

    override suspend fun getRwaDetail(
        rwaId: String,
        fallback: RwaVO?
    ): Result<RwaDetailVO> {
        return coroutineScope {
            val detailDeferred = async { repository.getRwaDetail(rwaId) }
            val displayConfigDeferred = async { resolveDisplayConfig(cacheOnly = false) }
            val detailResult = detailDeferred.await()
            val displayConfig = displayConfigDeferred.await()
            detailResult.map { response ->
                if (displayConfig != null) {
                    mapper.toRwaDetail(response, fallback = fallback, displayConfig = displayConfig)
                } else {
                    mapper.toRwaDetail(response, fallback = fallback)
                }
            }
        }
    }

    private suspend fun resolveDisplayConfig(cacheOnly: Boolean): CurrencyDisplayConfig? {
        val targetCurrency = currentVsCurrency()
        if (targetCurrency == "usd") return null
        val rate = if (cacheOnly) {
            fxRateService.getCachedUsdToQuoteRate(targetCurrency)
        } else {
            fxRateService.resolveUsdToQuoteRate(targetCurrency)
        }
        val validRate = rate?.takeIf { it.isFinite() && it > 0.0 } ?: return null
        return CurrencyDisplayConfig(
            vsCurrency = targetCurrency,
            fxRateFromUsd = validRate,
            locale = localeForVsCurrency(targetCurrency)
        )
    }
}