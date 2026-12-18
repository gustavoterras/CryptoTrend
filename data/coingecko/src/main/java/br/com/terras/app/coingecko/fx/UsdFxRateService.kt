package br.com.terras.app.coingecko.fx

import br.com.terras.app.coingecko.price.CoinGeckoSimplePriceService
import br.com.terras.app.database.cache.ListCacheStore
import br.com.terras.app.database.cache.decodeOrNull
import br.com.terras.app.database.cache.encodePayload
import br.com.terras.app.network.di.DefaultHttpClient
import br.com.terras.app.network.resilience.NetworkCircuitBreaker
import br.com.terras.app.network.resilience.ProviderId
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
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
class CoinGeckoUsdFxRateService private constructor(
    private val simplePriceService: CoinGeckoSimplePriceService,
    private val cacheStore: ListCacheStore,
    private val circuitBreaker: NetworkCircuitBreaker,
    private val fallbackHttpClient: HttpClient?,
    private val json: Json,
    private val coinbaseRatesUrl: String
) : UsdFxRateService {

    @Inject
    constructor(
        simplePriceService: CoinGeckoSimplePriceService,
        cacheStore: ListCacheStore,
        circuitBreaker: NetworkCircuitBreaker,
        @DefaultHttpClient fallbackHttpClient: HttpClient,
        json: Json
    ) : this(
        simplePriceService = simplePriceService,
        cacheStore = cacheStore,
        circuitBreaker = circuitBreaker,
        fallbackHttpClient = fallbackHttpClient,
        json = json,
        coinbaseRatesUrl = COINBASE_EXCHANGE_RATES_URL
    )

    constructor(
        simplePriceService: CoinGeckoSimplePriceService,
        cacheStore: ListCacheStore,
        circuitBreaker: NetworkCircuitBreaker,
        fallbackHttpClient: HttpClient? = null,
        coinbaseRatesUrl: String = COINBASE_EXCHANGE_RATES_URL
    ) : this(
        simplePriceService = simplePriceService,
        cacheStore = cacheStore,
        circuitBreaker = circuitBreaker,
        fallbackHttpClient = fallbackHttpClient,
        json = DEFAULT_JSON,
        coinbaseRatesUrl = coinbaseRatesUrl
    )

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
            val coinGeckoRate = try {
                val quotes = circuitBreaker.execute(ProviderId.COINGECKO) {
                    simplePriceService.getSimplePrices(listOf(TETHER_ID), cleanCurrency)
                }
                quotes[TETHER_ID]?.price?.takeIf { it.isFinite() && it > 0.0 }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                null
            }

            val resolvedRate = coinGeckoRate ?: fetchCoinbaseFallbackRate(cleanCurrency)
            if (resolvedRate != null) {
                cacheStore.putSnapshot(
                    cacheKey = cacheKey,
                    category = CATEGORY_FX_RATE,
                    currency = cleanCurrency,
                    payloadJson = cacheStore.encodePayload(resolvedRate)
                )
                resolvedRate
            } else {
                cachedRate
            }
        }
    }

    private suspend fun fetchCoinbaseFallbackRate(cleanCurrency: String): Double? {
        val client = fallbackHttpClient ?: return null
        val quoteCode = cleanCurrency.uppercase(Locale.US)
        return try {
            val rawBody = circuitBreaker.execute(ProviderId.COINBASE) {
                client.get(coinbaseRatesUrl).bodyAsText()
            }
            parseCoinbaseUsdExchangeRate(rawText = rawBody, quoteCurrencyCode = quoteCode)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            null
        }
    }

    internal fun parseCoinbaseUsdExchangeRate(
        rawText: String,
        quoteCurrencyCode: String
    ): Double? {
        if (rawText.isBlank()) return null
        val root = runCatching { json.parseToJsonElement(rawText).jsonObject }.getOrNull() ?: return null
        val dataObj = root["data"]?.jsonObject ?: return null
        val ratesObj = dataObj["rates"]?.jsonObject ?: return null
        val ratePrimitive = ratesObj[quoteCurrencyCode]?.jsonPrimitive
            ?: ratesObj[quoteCurrencyCode.uppercase(Locale.US)]?.jsonPrimitive
            ?: ratesObj[quoteCurrencyCode.lowercase(Locale.US)]?.jsonPrimitive
            ?: return null
        return ratePrimitive.content.trim().toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 }
    }

    companion object {
        private const val DEFAULT_VS_CURRENCY = "usd"
        private const val TETHER_ID = "tether"
        private const val CATEGORY_FX_RATE = "fx_rate"
        const val FX_CACHE_TTL_MS = 30 * 60_000L
        const val COINBASE_EXCHANGE_RATES_URL = "https://api.coinbase.com/v2/exchange-rates?currency=USD"
        private val DEFAULT_JSON = Json {
            ignoreUnknownKeys = true
            isLenient = true
        }

        fun fxCacheKey(vsCurrency: String): String =
            "fx_rate:usd_${vsCurrency.trim().lowercase(Locale.US)}"
    }
}
