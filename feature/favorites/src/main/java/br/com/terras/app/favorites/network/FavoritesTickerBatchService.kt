package br.com.terras.app.favorites.network

import br.com.terras.app.coinbase.di.CoinbaseWsUrl
import br.com.terras.app.coinbase.products.CoinbaseProductsService
import br.com.terras.app.coinbase.products.CoinbaseProductsServiceImpl
import br.com.terras.app.coinbase.products.NoOpCoinbaseProductsService
import br.com.terras.app.coinbase.ws.AdvancedTradeWsEnvelope
import br.com.terras.app.coinbase.ws.AdvancedTradeWsProtocol
import br.com.terras.app.coingecko.fx.CoinGeckoUsdFxRateService
import br.com.terras.app.coingecko.fx.UsdFxRateService
import br.com.terras.app.coingecko.price.CoinGeckoSimplePriceService
import br.com.terras.app.cryptotrend.data.coinbase.BuildConfig as CoinbaseBuildConfig
import br.com.terras.app.database.cache.ListCacheStore
import br.com.terras.app.database.cache.NoOpListCacheStore
import br.com.terras.app.network.di.WebSocketHttpClient
import br.com.terras.app.network.resilience.NetworkCircuitBreaker
import br.com.terras.app.network.resilience.NoOpNetworkCircuitBreaker
import io.ktor.client.HttpClient
import io.ktor.client.plugins.websocket.webSocket
import io.ktor.websocket.Frame
import io.ktor.websocket.readText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.isActive
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.time.Instant
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

data class FavoriteTickerTarget(
    val coinId: String,
    val symbol: String
)

data class FavoriteLiveTicker(
    val coinId: String,
    val price: Double,
    val change24h: Double? = null,
    val timestampMillis: Long = System.currentTimeMillis()
)

sealed interface FavoriteTickerBatchEvent {
    data class Connected(val activeProductCount: Int) : FavoriteTickerBatchEvent
    data class Tick(val ticker: FavoriteLiveTicker) : FavoriteTickerBatchEvent
    data object Disconnected : FavoriteTickerBatchEvent
}

interface FavoritesTickerBatchService {
    fun observeTickerBatch(
        targets: List<FavoriteTickerTarget>,
        vsCurrency: String
    ): Flow<FavoriteTickerBatchEvent>
}

object NoOpFavoritesTickerBatchService : FavoritesTickerBatchService {
    override fun observeTickerBatch(
        targets: List<FavoriteTickerTarget>,
        vsCurrency: String
    ): Flow<FavoriteTickerBatchEvent> = emptyFlow()
}

internal sealed interface TickerBatchFrameOutcome {
    data class Subscribed(val productCount: Int) : TickerBatchFrameOutcome
    data class Ticks(val items: List<FavoriteLiveTicker>) : TickerBatchFrameOutcome
    data class Rejected(val reason: String) : TickerBatchFrameOutcome
    data object Ignored : TickerBatchFrameOutcome
}

private class TickerBatchRejectedException(message: String) : RuntimeException(message)

@Singleton
class FavoritesTickerBatchServiceImpl @Inject constructor(
    @WebSocketHttpClient private val wsClient: HttpClient,
    private val simplePriceService: CoinGeckoSimplePriceService,
    private val json: Json,
    private val productsService: CoinbaseProductsService = NoOpCoinbaseProductsService,
    private val cacheStore: ListCacheStore = NoOpListCacheStore,
    private val circuitBreaker: NetworkCircuitBreaker = NoOpNetworkCircuitBreaker,
    @CoinbaseWsUrl private val coinbaseWsUrl: String = CoinbaseBuildConfig.BASE_WS_URL,
    private val fxRateService: UsdFxRateService = CoinGeckoUsdFxRateService(
        simplePriceService = simplePriceService,
        cacheStore = cacheStore,
        circuitBreaker = circuitBreaker
    )
) : FavoritesTickerBatchService {

    private val rejectedProducts = ConcurrentHashMap.newKeySet<String>()

    override fun observeTickerBatch(
        targets: List<FavoriteTickerTarget>,
        vsCurrency: String
    ): Flow<FavoriteTickerBatchEvent> = flow {
        val cleanVsCurrency = vsCurrency.trim().lowercase(Locale.US).ifEmpty { DEFAULT_VS_CURRENCY }
        val productToCoinIds = linkedMapOf<String, MutableList<String>>()
        targets.forEach { target ->
            val cleanCoinId = target.coinId.trim().lowercase(Locale.US)
            val cleanSymbol = target.symbol.trim().uppercase(Locale.US)
            if (cleanCoinId.isEmpty() || cleanSymbol.isEmpty() || cleanSymbol == QUOTE_USD) return@forEach
            val productId = "$cleanSymbol-$QUOTE_USD"
            if (productId in rejectedProducts) return@forEach
            productToCoinIds.getOrPut(productId) { mutableListOf() }.add(cleanCoinId)
        }

        if (productToCoinIds.isEmpty()) {
            emit(FavoriteTickerBatchEvent.Disconnected)
            return@flow
        }

        val availableUsdProducts = productsService.getOnlineUsdProducts()
        val activeProducts = LinkedHashMap<String, List<String>>()
        productToCoinIds.forEach { (productId, coinIds) ->
            val supported = availableUsdProducts == null || productId in availableUsdProducts
            if (supported) {
                activeProducts[productId] = coinIds
            }
        }

        if (activeProducts.isEmpty()) {
            emit(FavoriteTickerBatchEvent.Disconnected)
            return@flow
        }

        var reconnectDelayMs = RECONNECT_DELAY_MS
        while (currentCoroutineContext().isActive && activeProducts.isNotEmpty()) {
            val fxRate = resolveUsdToQuoteRate(cleanVsCurrency)
            if (fxRate == null) {
                emit(FavoriteTickerBatchEvent.Disconnected)
                delay(reconnectDelayMs)
                reconnectDelayMs = (reconnectDelayMs * 2).coerceAtMost(MAX_RETRY_MS)
                continue
            }

            try {
                streamTickerBatchSocket(
                    productToCoinIds = activeProducts,
                    vsCurrency = cleanVsCurrency,
                    initialFxRate = fxRate
                )
                reconnectDelayMs = RECONNECT_DELAY_MS
            } catch (e: CancellationException) {
                throw e
            } catch (e: TickerBatchRejectedException) {
                val invalidProductId = extractInvalidProductId(e.message.orEmpty())
                if (invalidProductId != null && activeProducts.remove(invalidProductId) != null) {
                    rejectedProducts.add(invalidProductId)
                    if (activeProducts.isEmpty()) {
                        emit(FavoriteTickerBatchEvent.Disconnected)
                        return@flow
                    }
                    continue
                }
                emit(FavoriteTickerBatchEvent.Disconnected)
                delay(reconnectDelayMs)
                reconnectDelayMs = (reconnectDelayMs * 2).coerceAtMost(MAX_RETRY_MS)
                continue
            } catch (_: Throwable) {
                emit(FavoriteTickerBatchEvent.Disconnected)
                delay(reconnectDelayMs)
                reconnectDelayMs = (reconnectDelayMs * 2).coerceAtMost(MAX_RETRY_MS)
                continue
            }

            emit(FavoriteTickerBatchEvent.Disconnected)
            delay(reconnectDelayMs)
        }
    }

    private suspend fun FlowCollector<FavoriteTickerBatchEvent>.streamTickerBatchSocket(
        productToCoinIds: Map<String, List<String>>,
        vsCurrency: String,
        initialFxRate: Double
    ) {
        val productIds = productToCoinIds.keys.toList()
        var currentFxRate = initialFxRate
        var lastFxRefreshMillis = System.currentTimeMillis()
        var emittedConnected = false

        wsClient.webSocket(urlString = coinbaseWsUrl) {
            send(Frame.Text(buildTickerBatchSubscribeFrame(productIds)))
            send(Frame.Text(AdvancedTradeWsProtocol.buildHeartbeatsSubscribeFrame()))

            for (frame in incoming) {
                if (frame !is Frame.Text) continue
                val rawText = frame.readText()
                val now = System.currentTimeMillis()
                if (vsCurrency != DEFAULT_VS_CURRENCY && now - lastFxRefreshMillis >= FX_REFRESH_INTERVAL_MS) {
                    lastFxRefreshMillis = now
                    resolveUsdToQuoteRate(vsCurrency)?.let { updatedRate ->
                        currentFxRate = updatedRate
                    }
                }

                when (
                    val outcome = parseTickerBatchFrame(
                        rawText = rawText,
                        productToCoinIds = productToCoinIds,
                        fxRate = currentFxRate,
                        nowMillis = now
                    )
                ) {
                    is TickerBatchFrameOutcome.Subscribed -> {
                        if (outcome.productCount > 0 && !emittedConnected) {
                            emittedConnected = true
                            emit(FavoriteTickerBatchEvent.Connected(outcome.productCount))
                        }
                    }
                    is TickerBatchFrameOutcome.Ticks -> {
                        if (!emittedConnected) {
                            emittedConnected = true
                            emit(FavoriteTickerBatchEvent.Connected(productIds.size))
                        }
                        outcome.items.forEach { tick ->
                            emit(FavoriteTickerBatchEvent.Tick(tick))
                        }
                    }
                    is TickerBatchFrameOutcome.Rejected -> {
                        throw TickerBatchRejectedException(outcome.reason)
                    }
                    is TickerBatchFrameOutcome.Ignored -> Unit
                }
            }
        }
    }

    private suspend fun resolveUsdToQuoteRate(vsCurrency: String): Double? =
        fxRateService.resolveUsdToQuoteRate(vsCurrency)

    internal fun parseCoinbaseUsdProducts(rawJson: String): Set<String> =
        CoinbaseProductsServiceImpl.parseOnlineUsdProducts(rawJson = rawJson, json = json)

    internal fun parseTickerBatchFrame(
        rawText: String,
        productToCoinIds: Map<String, List<String>>,
        fxRate: Double,
        nowMillis: Long = System.currentTimeMillis()
    ): TickerBatchFrameOutcome {
        val envelope = AdvancedTradeWsProtocol.parseEnvelope(rawText, json)
            ?: return TickerBatchFrameOutcome.Ignored

        if (envelope is AdvancedTradeWsEnvelope.Error) {
            return TickerBatchFrameOutcome.Rejected(envelope.message)
        }

        val msg = envelope as AdvancedTradeWsEnvelope.ChannelMessage

        if (msg.channel == AdvancedTradeWsProtocol.CHANNEL_SUBSCRIPTIONS) {
            var subscribedCount = 0
            for (eventElem in msg.events) {
                val eventObj = eventElem as? JsonObject ?: continue
                val subscriptions = eventObj["subscriptions"] as? JsonObject ?: continue
                val batchProducts = (subscriptions[CHANNEL_TICKER_BATCH] as? JsonArray)
                    ?: (subscriptions[AdvancedTradeWsProtocol.CHANNEL_TICKER] as? JsonArray)
                subscribedCount += batchProducts?.size ?: 0
            }
            return if (subscribedCount > 0) {
                TickerBatchFrameOutcome.Subscribed(subscribedCount)
            } else {
                TickerBatchFrameOutcome.Ignored
            }
        }

        if (msg.channel != CHANNEL_TICKER_BATCH && msg.channel != AdvancedTradeWsProtocol.CHANNEL_TICKER) {
            return TickerBatchFrameOutcome.Ignored
        }
        if (!fxRate.isFinite() || fxRate <= 0.0) return TickerBatchFrameOutcome.Ignored

        val timestampMs = msg.timestampMillis ?: nowMillis
        val emitted = ArrayList<FavoriteLiveTicker>()

        for (eventElem in msg.events) {
            val eventObj = eventElem as? JsonObject ?: continue
            val tickers = eventObj["tickers"] as? JsonArray ?: continue
            for (tickerElem in tickers) {
                val tickerObj = tickerElem as? JsonObject ?: continue
                val productId = AdvancedTradeWsProtocol.parseString(tickerObj, "product_id")
                    ?.uppercase(Locale.US)
                    ?: continue
                val coinIds = productToCoinIds[productId] ?: continue
                val usdPrice = AdvancedTradeWsProtocol.parsePositiveDouble(tickerObj, "price")
                    ?: continue
                val change24h = AdvancedTradeWsProtocol.parseFiniteDouble(tickerObj, "price_percent_chg_24_h")
                val convertedPrice = usdPrice * fxRate

                coinIds.forEach { coinId ->
                    emitted.add(
                        FavoriteLiveTicker(
                            coinId = coinId,
                            price = convertedPrice,
                            change24h = change24h,
                            timestampMillis = timestampMs
                        )
                    )
                }
            }
        }

        return if (emitted.isNotEmpty()) {
            TickerBatchFrameOutcome.Ticks(emitted)
        } else {
            TickerBatchFrameOutcome.Ignored
        }
    }

    internal companion object {
        private const val CHANNEL_TICKER_BATCH = AdvancedTradeWsProtocol.CHANNEL_TICKER_BATCH
        private const val DEFAULT_VS_CURRENCY = "usd"
        private const val QUOTE_USD = "USD"
        private const val RECONNECT_DELAY_MS = 2_000L
        private const val MAX_RETRY_MS = 30_000L
        private const val FX_REFRESH_INTERVAL_MS = CoinGeckoUsdFxRateService.FX_CACHE_TTL_MS
        private val INVALID_PRODUCT_REGEX = Regex("""\b([A-Z0-9._-]+-USD)\b""", RegexOption.IGNORE_CASE)

        internal fun buildTickerBatchSubscribeFrame(productIds: List<String>): String =
            AdvancedTradeWsProtocol.buildSubscribeFrame(
                channel = CHANNEL_TICKER_BATCH,
                productIds = productIds
            )

        internal fun extractInvalidProductId(reason: String): String? {
            if (!reason.contains("valid product", ignoreCase = true) &&
                !reason.contains("not found", ignoreCase = true) &&
                !reason.contains("invalid product", ignoreCase = true)
            ) {
                return null
            }
            return INVALID_PRODUCT_REGEX.find(reason)?.groupValues?.getOrNull(1)?.uppercase(Locale.US)
        }
    }
}
