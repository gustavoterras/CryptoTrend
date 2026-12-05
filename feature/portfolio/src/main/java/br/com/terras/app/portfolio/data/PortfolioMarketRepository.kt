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
                return Result.success(cachedDtos.mapNotNull { it.toDomainOrNull() }.associateBy { it.id })
            }
        }

        return cacheStore.singleFlight(key) {
            try {
                val response = circuitBreaker.execute(ProviderId.COINGECKO) {
                    api.getMarketQuotesByIds(cleanedIds.joinToString(","))
                }
                cacheStore.putSnapshot(
                    cacheKey = key,
                    category = CATEGORY_PORTFOLIO_QUOTES,
                    currency = currency,
                    payloadJson = cacheStore.encodePayload(response)
                )
                Result.success(response.mapNotNull { it.toDomainOrNull() }.associateBy { it.id })
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (cachedDtos != null) {
                    Result.success(cachedDtos.mapNotNull { it.toDomainOrNull() }.associateBy { it.id })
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
                return Result.success(cachedDtos.mapNotNull { it.toDomainOrNull() })
            }
        }

        return cacheStore.singleFlight(key) {
            try {
                val response = circuitBreaker.execute(ProviderId.COINGECKO) {
                    api.getTopMarketCoins(perPage = limit)
                }
                cacheStore.putSnapshot(
                    cacheKey = key,
                    category = CATEGORY_PORTFOLIO_TOP,
                    currency = currency,
                    payloadJson = cacheStore.encodePayload(response)
                )
                Result.success(response.mapNotNull { it.toDomainOrNull() })
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (cachedDtos != null) {
                    Result.success(cachedDtos.mapNotNull { it.toDomainOrNull() })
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
        val key = "portfolio_chart:$normalizedId:$days:$currency"

        val snapshot = cacheStore.getSnapshot(key)
        val cachedDto = snapshot?.let { cacheStore.decodeOrNull<PortfolioMarketChartDto>(it.payloadJson) }
        if (snapshot != null && cachedDto != null) {
            val age = cacheStore.currentTimeMillis() - snapshot.fetchedAtMillis
            if (age <= CHART_TTL_MILLIS) {
                return Result.success(cachedDto.toSeries())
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
                if (cachedDto != null) {
                    Result.success(cachedDto.toSeries())
                } else {
                    Result.failure(e)
                }
            }
        }
    }

    private fun PortfolioMarketChartDto.toSeries(): List<Pair<Long, Double>> =
        prices.mapNotNull { entry ->
            if (entry.size < 2) return@mapNotNull null
            val ts = entry[0].toLong()
            val price = entry[1]
            if (ts > 0L && price.isFinite() && price >= 0.0) ts to price else null
        }.sortedBy { it.first }

    private fun PortfolioMarketCoinDto.toDomainOrNull(): PortfolioMarketQuote? {
        val price = currentPrice ?: return null
        return PortfolioMarketQuote(
            id = id.trim().lowercase(),
            symbol = symbol.trim().uppercase(),
            name = name.trim(),
            imageUrl = image.trim(),
            currentPrice = price,
            priceChangePercentage24h = priceChangePercentage24h ?: 0.0
        )
    }

    internal companion object {
        internal const val CATEGORY_PORTFOLIO_QUOTES = "portfolio_quotes"
        internal const val CATEGORY_PORTFOLIO_TOP = "portfolio_top"
        internal const val CATEGORY_PORTFOLIO_CHART = "portfolio_chart"

        internal const val QUOTES_TTL_MILLIS = 2 * 60_000L
        internal const val TOP_COINS_TTL_MILLIS = 10 * 60_000L
        internal const val CHART_TTL_MILLIS = 15 * 60_000L
    }
}
