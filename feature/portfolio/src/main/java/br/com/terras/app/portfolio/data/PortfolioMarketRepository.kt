package br.com.terras.app.portfolio.data

import br.com.terras.app.common.currentVsCurrency
import br.com.terras.app.database.cache.ListCacheStore
import br.com.terras.app.database.cache.NoOpListCacheStore
import br.com.terras.app.database.cache.decodeOrNull
import br.com.terras.app.database.cache.encodePayload
import br.com.terras.app.network.resilience.NetworkCircuitBreaker
import br.com.terras.app.network.resilience.NoOpNetworkCircuitBreaker
import br.com.terras.app.network.resilience.ProviderId
import br.com.terras.app.portfolio.domain.model.PortfolioMarketQuote
import br.com.terras.app.portfolio.network.ApiServicePortfolio
import br.com.terras.app.portfolio.network.PortfolioMarketChartDto
import br.com.terras.app.portfolio.network.PortfolioMarketCoinDto
import kotlinx.coroutines.CancellationException
import javax.inject.Inject

interface PortfolioMarketRepository {
    suspend fun getMarketQuotes(coinIds: List<String>): Result<Map<String, PortfolioMarketQuote>>
    suspend fun getTopMarketCoins(limit: Int = 25): Result<List<PortfolioMarketQuote>>
    suspend fun getCoinMarketChart(coinId: String, days: Int): Result<List<Pair<Long, Double>>>
}

class PortfolioMarketRepositoryImpl @Inject constructor(
    private val api: ApiServicePortfolio,
    private val cacheStore: ListCacheStore = NoOpListCacheStore,
    private val circuitBreaker: NetworkCircuitBreaker = NoOpNetworkCircuitBreaker
) : PortfolioMarketRepository {

    override suspend fun getMarketQuotes(coinIds: List<String>): Result<Map<String, PortfolioMarketQuote>> {
        val cleanedIds = coinIds.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.distinct().sorted()
        if (cleanedIds.isEmpty()) {
            return Result.success(emptyMap())
        }
        val currency = currentVsCurrency()
        val key = "portfolio_quotes:${cleanedIds.joinToString(",")}:$currency"
        val snapshot = cacheStore.getSnapshot(key)
        val cachedDtos = snapshot?.let { cacheStore.decodeOrNull<List<PortfolioMarketCoinDto>>(it.payloadJson) }
        if (snapshot != null && cachedDtos != null) {
            val age = cacheStore.currentTimeMillis() - snapshot.fetchedAtMillis
            if (age <= QUOTES_TTL_MILLIS) {
                return Result.success(
                    cachedDtos.mapNotNull { it.toDomainOrNull(snapshot.fetchedAtMillis) }.associateBy { it.id }
                )
            }
        }

        return cacheStore.singleFlight(key) {
            try {
                val response = circuitBreaker.execute(ProviderId.COINGECKO) {
                    api.getMarketQuotesByIds(cleanedIds.joinToString(","))
                }
                val fetchedAt = cacheStore.currentTimeMillis()
                cacheStore.putSnapshot(
                    cacheKey = key,
                    category = CATEGORY_PORTFOLIO_QUOTES,
                    currency = currency,
                    payloadJson = cacheStore.encodePayload(response),
                    fetchedAtMillis = fetchedAt
                )
                Result.success(
                    response.mapNotNull { it.toDomainOrNull(fetchedAt) }.associateBy { it.id }
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (cachedDtos != null) {
                    val staleAt = snapshot?.fetchedAtMillis ?: cacheStore.currentTimeMillis()
                    Result.success(
                        cachedDtos.mapNotNull { it.toDomainOrNull(staleAt) }.associateBy { it.id }
                    )
                } else {
                    Result.failure(e)
                }
            }
        }
    }

    override suspend fun getTopMarketCoins(limit: Int): Result<List<PortfolioMarketQuote>> {
        val currency = currentVsCurrency()
        val key = "portfolio_top:$limit:$currency"
        val snapshot = cacheStore.getSnapshot(key)
        val cachedDtos = snapshot?.let { cacheStore.decodeOrNull<List<PortfolioMarketCoinDto>>(it.payloadJson) }
        if (snapshot != null && cachedDtos != null) {
            val age = cacheStore.currentTimeMillis() - snapshot.fetchedAtMillis
            if (age <= TOP_COINS_TTL_MILLIS) {
                return Result.success(cachedDtos.mapNotNull { it.toDomainOrNull(snapshot.fetchedAtMillis) })
            }
        }

        return cacheStore.singleFlight(key) {
            try {
                val response = circuitBreaker.execute(ProviderId.COINGECKO) {
                    api.getTopMarketCoins(perPage = limit)
                }
                val fetchedAt = cacheStore.currentTimeMillis()
                cacheStore.putSnapshot(
                    cacheKey = key,
                    category = CATEGORY_PORTFOLIO_TOP,
                    currency = currency,
                    payloadJson = cacheStore.encodePayload(response),
                    fetchedAtMillis = fetchedAt
                )
                Result.success(response.mapNotNull { it.toDomainOrNull(fetchedAt) })
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (cachedDtos != null) {
                    val staleAt = snapshot?.fetchedAtMillis ?: cacheStore.currentTimeMillis()
                    Result.success(cachedDtos.mapNotNull { it.toDomainOrNull(staleAt) })
                } else {
                    Result.failure(e)
                }
            }
        }
    }

    override suspend fun getCoinMarketChart(coinId: String, days: Int): Result<List<Pair<Long, Double>>> {
        val normalizedId = coinId.trim().lowercase()
        if (normalizedId.isEmpty()) return Result.success(emptyList())
        val currency = currentVsCurrency()
        val key = chartCacheKey(normalizedId, days, currency)

        // Check exact bucket first, then wider cached superset buckets (e.g. 365d covers 90d & 30d)
        // so switching periods never triggers redundant CoinGecko /market_chart requests.
        var bestStaleSeries: List<Pair<Long, Double>>? = null
        val candidateDays = buildList {
            add(days)
            SUPERSET_CHART_BUCKETS.forEach { bucket ->
                if (bucket > days) add(bucket)
            }
        }
        val now = cacheStore.currentTimeMillis()
        for (candidate in candidateDays) {
            val candidateKey = chartCacheKey(normalizedId, candidate, currency)
            val snapshot = cacheStore.getSnapshot(candidateKey) ?: continue
            val cachedDto = cacheStore.decodeOrNull<PortfolioMarketChartDto>(snapshot.payloadJson) ?: continue
            val series = cachedDto.toSeries()
            if (series.isEmpty()) continue
            val age = now - snapshot.fetchedAtMillis
            if (age <= chartTtlForDays(candidate)) {
                return Result.success(series)
            }
            if (bestStaleSeries == null) {
                bestStaleSeries = series
            }
        }

        return cacheStore.singleFlight(key) {
            try {
                val response = circuitBreaker.execute(ProviderId.COINGECKO) {
                    api.getCoinMarketChart(coinId = normalizedId, days = days)
                }
                cacheStore.putSnapshot(
                    cacheKey = key,
                    category = CATEGORY_PORTFOLIO_CHART,
                    currency = currency,
                    payloadJson = cacheStore.encodePayload(response)
                )
                Result.success(response.toSeries())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (bestStaleSeries != null) {
                    Result.success(bestStaleSeries)
                } else {
                    Result.failure(e)
                }
            }
        }
    }

    private fun chartCacheKey(coinId: String, days: Int, currency: String): String =
        "portfolio_chart:$coinId:$days:$currency"

    private fun chartTtlForDays(days: Int): Long = when {
        days <= 7 -> CHART_TTL_MILLIS
        days <= 90 -> CHART_MEDIUM_TTL_MILLIS
        else -> CHART_LONG_TTL_MILLIS
    }

    private fun PortfolioMarketChartDto.toSeries(): List<Pair<Long, Double>> =
        prices.mapNotNull { entry ->
            if (entry.size < 2) return@mapNotNull null
            val ts = entry[0].toLong()
            val price = entry[1]
            if (ts > 0L && price.isFinite() && price >= 0.0) ts to price else null
        }.sortedBy { it.first }

    private fun PortfolioMarketCoinDto.toDomainOrNull(fetchedAtMillis: Long): PortfolioMarketQuote? {
        val price = currentPrice ?: return null
        val sparklinePrices = sparklineIn7d?.price
            ?.filter { it.isFinite() && it >= 0.0 }
            .orEmpty()
        return PortfolioMarketQuote(
            id = id.trim().lowercase(),
            symbol = symbol.trim().uppercase(),
            name = name.trim(),
            imageUrl = image.trim(),
            currentPrice = price,
            priceChangePercentage24h = priceChangePercentage24h ?: 0.0,
            sparklineIn7dPrices = sparklinePrices,
            sparklineFetchedAtMillis = if (sparklinePrices.size >= 2) fetchedAtMillis else 0L
        )
    }

    internal companion object {
        internal const val CATEGORY_PORTFOLIO_QUOTES = "portfolio_quotes"
        internal const val CATEGORY_PORTFOLIO_TOP = "portfolio_top"
        internal const val CATEGORY_PORTFOLIO_CHART = "portfolio_chart"

        internal const val QUOTES_TTL_MILLIS = 2 * 60_000L
        internal const val TOP_COINS_TTL_MILLIS = 10 * 60_000L
        internal const val CHART_TTL_MILLIS = 30 * 60_000L
        internal const val CHART_MEDIUM_TTL_MILLIS = 60 * 60_000L
        internal const val CHART_LONG_TTL_MILLIS = 6 * 60 * 60_000L

        private val SUPERSET_CHART_BUCKETS = listOf(90, 365)
    }
}
