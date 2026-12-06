package br.com.terras.app.coingecko.fx

import br.com.terras.app.coingecko.price.CoinGeckoSimplePriceService
import br.com.terras.app.database.cache.ListCacheStore
import br.com.terras.app.database.cache.decodeOrNull
import br.com.terras.app.database.cache.encodePayload
import br.com.terras.app.network.resilience.NetworkCircuitBreaker
import br.com.terras.app.network.resilience.ProviderId
import kotlinx.coroutines.CancellationException
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

interface UsdFxRateService {
    suspend fun getCachedUsdToQuoteRate(vsCurrency: String): Double?
    suspend fun resolveUsdToQuoteRate(vsCurrency: String): Double?
}

object NoOpUsdFxRateService : UsdFxRateService {
    override suspend fun getCachedUsdToQuoteRate(vsCurrency: String): Double? {
        val clean = vsCurrency.trim().lowercase(Locale.US).ifEmpty { DEFAULT_VS_CURRENCY }
        return if (clean == DEFAULT_VS_CURRENCY) 1.0 else null
    }

    override suspend fun resolveUsdToQuoteRate(vsCurrency: String): Double? {
        val clean = vsCurrency.trim().lowercase(Locale.US).ifEmpty { DEFAULT_VS_CURRENCY }
        return if (clean == DEFAULT_VS_CURRENCY) 1.0 else null
    }

    private const val DEFAULT_VS_CURRENCY = "usd"
}

@Singleton
class CoinGeckoUsdFxRateService @Inject constructor(
    private val simplePriceService: CoinGeckoSimplePriceService,
    private val cacheStore: ListCacheStore,
    private val circuitBreaker: NetworkCircuitBreaker
) : UsdFxRateService {

    override suspend fun getCachedUsdToQuoteRate(vsCurrency: String): Double? {
        val cleanCurrency = vsCurrency.trim().lowercase(Locale.US).ifEmpty { DEFAULT_VS_CURRENCY }
        if (cleanCurrency == DEFAULT_VS_CURRENCY) return 1.0

        val snapshot = cacheStore.getSnapshot(fxCacheKey(cleanCurrency)) ?: return null
        return cacheStore.decodeOrNull<Double>(snapshot.payloadJson)
            ?.takeIf { it.isFinite() && it > 0.0 }
    }

    override suspend fun resolveUsdToQuoteRate(vsCurrency: String): Double? {
        val cleanCurrency = vsCurrency.trim().lowercase(Locale.US).ifEmpty { DEFAULT_VS_CURRENCY }
        if (cleanCurrency == DEFAULT_VS_CURRENCY) return 1.0

        val cacheKey = fxCacheKey(cleanCurrency)
        val snapshot = cacheStore.getSnapshot(cacheKey)
        val cachedRate = snapshot?.let { cacheStore.decodeOrNull<Double>(it.payloadJson) }
            ?.takeIf { it.isFinite() && it > 0.0 }
        val now = cacheStore.currentTimeMillis()
        if (snapshot != null && cachedRate != null && now - snapshot.fetchedAtMillis <= FX_CACHE_TTL_MS) {
            return cachedRate
        }

        return cacheStore.singleFlight(cacheKey) {
            try {
                val quotes = circuitBreaker.execute(ProviderId.COINGECKO) {
                    simplePriceService.getSimplePrices(listOf(TETHER_ID), cleanCurrency)
                }
                val freshRate = quotes[TETHER_ID]?.price?.takeIf { it.isFinite() && it > 0.0 }
                if (freshRate != null) {
                    cacheStore.putSnapshot(
                        cacheKey = cacheKey,
                        category = CATEGORY_FX_RATE,
                        currency = cleanCurrency,
                        payloadJson = cacheStore.encodePayload(freshRate)
                    )
                    freshRate
                } else {
                    cachedRate
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                cachedRate
            }
        }
    }

    companion object {
        private const val DEFAULT_VS_CURRENCY = "usd"
        private const val TETHER_ID = "tether"
        private const val CATEGORY_FX_RATE = "fx_rate"
        const val FX_CACHE_TTL_MS = 30 * 60_000L

        fun fxCacheKey(vsCurrency: String): String =
            "fx_rate:usd_${vsCurrency.trim().lowercase(Locale.US)}"
    }
}
