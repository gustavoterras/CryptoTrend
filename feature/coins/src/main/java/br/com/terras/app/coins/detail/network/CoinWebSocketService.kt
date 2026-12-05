package br.com.terras.app.coins.detail.network

import br.com.terras.app.coinbase.di.CoinbaseWsUrl
import br.com.terras.app.coinbase.products.CoinbaseProductsService
import br.com.terras.app.coinbase.products.NoOpCoinbaseProductsService
import br.com.terras.app.coingecko.price.CoinGeckoSimplePriceService
import br.com.terras.app.cryptotrend.data.coinbase.BuildConfig as CoinbaseBuildConfig
import br.com.terras.app.database.cache.ListCacheStore
import br.com.terras.app.database.cache.NoOpListCacheStore
import br.com.terras.app.database.cache.decodeOrNull
import br.com.terras.app.database.cache.encodePayload
import br.com.terras.app.network.di.WebSocketHttpClient
import br.com.terras.app.network.resilience.NetworkCircuitBreaker
import br.com.terras.app.network.resilience.NoOpNetworkCircuitBreaker
import br.com.terras.app.network.resilience.ProviderId
import io.ktor.client.HttpClient
import io.ktor.client.plugins.websocket.webSocket
import io.ktor.websocket.Frame
import io.ktor.websocket.readText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.isActive
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.time.Instant
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

enum class LivePriceSource {
    WEBSOCKET
}

data class LivePriceTick(
    val coinId: String,
    val vsCurrency: String,
    val price: Double,
    val change24h: Double? = null,
    val timestampMillis: Long = System.currentTimeMillis(),
    val source: LivePriceSource = LivePriceSource.WEBSOCKET
)

interface CoinWebSocketService {
    fun observeLivePrice(
        coinId: String,
        coinSymbol: String,
        vsCurrency: String
    ): Flow<LivePriceTick>
}

sealed interface WebSocketFrameOutcome {
    data class Rejected(val reason: String) : WebSocketFrameOutcome
    data class PriceUpdate(val tick: LivePriceTick) : WebSocketFrameOutcome
    data object Ignored : WebSocketFrameOutcome
}

private class WebSocketRejectedException(message: String) : RuntimeException(message)

@Singleton
class CoinWebSocketServiceImpl @Inject constructor(
    @WebSocketHttpClient private val wsClient: HttpClient,
    private val simplePriceService: CoinGeckoSimplePriceService,
    private val json: Json,
    private val productsService: CoinbaseProductsService = NoOpCoinbaseProductsService,
    private val cacheStore: ListCacheStore = NoOpListCacheStore,
    private val circuitBreaker: NetworkCircuitBreaker = NoOpNetworkCircuitBreaker,
    @CoinbaseWsUrl private val coinbaseWsUrl: String = CoinbaseBuildConfig.BASE_WS_URL
) : CoinWebSocketService {

    override fun observeLivePrice(
        coinId: String,
        coinSymbol: String,
        vsCurrency: String
    ): Flow<LivePriceTick> = flow {
        val cleanCoinId = coinId.trim().lowercase(Locale.US)
        val cleanSymbol = coinSymbol.trim().uppercase(Locale.US)
        val cleanVsCurrency = vsCurrency.trim().lowercase(Locale.US).ifEmpty { DEFAULT_VS_CURRENCY }
        if (cleanCoinId.isEmpty() || cleanSymbol.isEmpty() || cleanSymbol == QUOTE_USD) return@flow

        val pairAvailable = try {
            productsService.isUsdPairAvailable(cleanSymbol)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            false
        }
        if (!pairAvailable) return@flow

        var reconnectDelayMs = RECONNECT_DELAY_MS
        while (currentCoroutineContext().isActive) {
            val fxRate = resolveUsdToQuoteRate(cleanVsCurrency)
            if (fxRate == null) {
                delay(reconnectDelayMs)
                reconnectDelayMs = (reconnectDelayMs * 2).coerceAtMost(MAX_RETRY_MS)
                continue
            }

            try {
                streamCoinbaseWebSocket(
                    coinId = cleanCoinId,
                    coinSymbol = cleanSymbol,
                    vsCurrency = cleanVsCurrency,
                    initialFxRate = fxRate
                )
                reconnectDelayMs = RECONNECT_DELAY_MS
                delay(reconnectDelayMs)
            } catch (e: CancellationException) {
                throw e
            } catch (_: WebSocketRejectedException) {
                // Pair is not supported on Coinbase WebSocket; finish cleanly without REST polling.
                return@flow
            } catch (_: Throwable) {
                delay(reconnectDelayMs)
                reconnectDelayMs = (reconnectDelayMs * 2).coerceAtMost(MAX_RETRY_MS)
            }
        }
    }

    private suspend fun FlowCollector<LivePriceTick>.streamCoinbaseWebSocket(
        coinId: String,
        coinSymbol: String,
        vsCurrency: String,
        initialFxRate: Double
    ) {
        val productId = "$coinSymbol-$QUOTE_USD"
        var currentFxRate = initialFxRate
        var lastFxRefreshMillis = cacheStore.currentTimeMillis()
        var lastEmitMillis = 0L

        wsClient.webSocket(urlString = coinbaseWsUrl) {
            send(Frame.Text(buildCoinbaseSubscribeFrame(productId)))

            for (frame in incoming) {
                if (frame !is Frame.Text) continue
                val rawText = frame.readText()
                val now = cacheStore.currentTimeMillis()
                if (vsCurrency != DEFAULT_VS_CURRENCY && now - lastFxRefreshMillis >= FX_CACHE_TTL_MS) {
                    lastFxRefreshMillis = now
                    resolveUsdToQuoteRate(vsCurrency)?.let { updatedRate ->
                        currentFxRate = updatedRate
                    }
                }

                when (val outcome = parseCoinbaseFrame(rawText, coinId, vsCurrency, currentFxRate)) {
                    is WebSocketFrameOutcome.PriceUpdate -> {
                        if (now - lastEmitMillis >= MIN_EMIT_INTERVAL_MS) {
                            lastEmitMillis = now
                            emit(outcome.tick)
                        }
                    }
                    is WebSocketFrameOutcome.Rejected -> throw WebSocketRejectedException(outcome.reason)
                    is WebSocketFrameOutcome.Ignored -> Unit
                }
            }
        }
    }

    internal suspend fun resolveUsdToQuoteRate(vsCurrency: String): Double? {
        if (vsCurrency == DEFAULT_VS_CURRENCY) return 1.0

        val cacheKey = fxCacheKey(vsCurrency)
        val snapshot = cacheStore.getSnapshot(cacheKey)
        val cachedRate = snapshot?.let { cacheStore.decodeOrNull<Double>(it.payloadJson) }
            ?.takeIf { it.isFinite() && it > 0.0 }
        val now = cacheStore.currentTimeMillis()

        if (snapshot != null && cachedRate != null && now - snapshot.fetchedAtMillis <= FX_CACHE_TTL_MS) {
            return cachedRate
        }

        return cacheStore.singleFlight(cacheKey) {
            try {
                val quotePrices = circuitBreaker.execute(ProviderId.COINGECKO) {
                    simplePriceService.getSimplePrices(listOf(TETHER_ID), vsCurrency)
                }
                val freshRate = quotePrices[TETHER_ID]?.price?.takeIf { it.isFinite() && it > 0.0 }
                if (freshRate != null) {
                    cacheStore.putSnapshot(
                        cacheKey = cacheKey,
                        category = CATEGORY_FX_RATE,
                        currency = vsCurrency,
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

    internal fun parseCoinbaseFrame(
        rawText: String,
        coinId: String,
        vsCurrency: String,
        fxRate: Double,
        nowMillis: Long = System.currentTimeMillis()
    ): WebSocketFrameOutcome {
        val root = runCatching { json.parseToJsonElement(rawText).jsonObject }.getOrNull()
            ?: return WebSocketFrameOutcome.Ignored

        val type = root["type"]?.jsonPrimitive?.contentOrNull?.lowercase(Locale.US)
            ?: return WebSocketFrameOutcome.Ignored

        if (type == "error") {
            val reason = root["reason"]?.jsonPrimitive?.contentOrNull
                ?: root["message"]?.jsonPrimitive?.contentOrNull
                ?: "Coinbase subscription error"
            return WebSocketFrameOutcome.Rejected(reason)
        }
        if (type != "ticker") return WebSocketFrameOutcome.Ignored

        val usdPrice = root["price"]?.jsonPrimitive?.contentOrNull?.toDoubleOrNull()
            ?: root["price"]?.jsonPrimitive?.doubleOrNull
            ?: return WebSocketFrameOutcome.Ignored
        if (!usdPrice.isFinite() || usdPrice <= 0.0 || !fxRate.isFinite() || fxRate <= 0.0) {
            return WebSocketFrameOutcome.Ignored
        }

        val open24h = root["open_24h"]?.jsonPrimitive?.contentOrNull?.toDoubleOrNull()
            ?: root["open_24h"]?.jsonPrimitive?.doubleOrNull
        val change24h = if (open24h != null && open24h.isFinite() && open24h > 0.0) {
            ((usdPrice - open24h) / open24h) * 100.0
        } else {
            null
        }

        val timestampMs = root["time"]?.jsonPrimitive?.contentOrNull
            ?.let { iso -> runCatching { Instant.parse(iso).toEpochMilli() }.getOrNull() }
            ?: nowMillis

        return WebSocketFrameOutcome.PriceUpdate(
            LivePriceTick(
                coinId = coinId,
                vsCurrency = vsCurrency,
                price = usdPrice * fxRate,
                change24h = change24h?.takeIf { it.isFinite() },
                timestampMillis = timestampMs,
                source = LivePriceSource.WEBSOCKET
            )
        )
    }

    companion object {
        private const val DEFAULT_VS_CURRENCY = "usd"
        private const val QUOTE_USD = "USD"
        private const val TETHER_ID = "tether"
        private const val CATEGORY_FX_RATE = "fx_rate"
        private const val RECONNECT_DELAY_MS = 2_000L
        private const val MAX_RETRY_MS = 30_000L
        internal const val FX_CACHE_TTL_MS = 30 * 60_000L
        private const val MIN_EMIT_INTERVAL_MS = 400L

        internal fun fxCacheKey(vsCurrency: String): String = "fx_rate:usd_${vsCurrency.lowercase(Locale.US)}"

        internal fun buildCoinbaseSubscribeFrame(productId: String): String {
            return buildJsonObject {
                put("type", "subscribe")
                put("product_ids", buildJsonArray { add(JsonPrimitive(productId)) })
                put("channels", buildJsonArray { add(JsonPrimitive("ticker")) })
            }.toString()
        }
    }
}

private val JsonPrimitive.contentOrNull: String?
    get() = if (isString) content else null
