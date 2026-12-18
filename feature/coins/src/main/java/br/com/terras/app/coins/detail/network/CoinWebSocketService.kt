package br.com.terras.app.coins.detail.network

import br.com.terras.app.coinbase.di.CoinbaseWsUrl
import br.com.terras.app.coinbase.products.CoinbaseProductsService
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.isActive
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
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
    val high24h: Double? = null,
    val low24h: Double? = null,
    val volume24h: Double? = null,
    val timestampMillis: Long = System.currentTimeMillis(),
    val source: LivePriceSource = LivePriceSource.WEBSOCKET
)

/**
 * Real-time 5-minute OHLCV candle streamed from Coinbase Advanced Trade `candles` channel,
 * already converted into [vsCurrency].
 */
data class LiveCandleTick(
    val coinId: String,
    val vsCurrency: String,
    val startTimestampMillis: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Double
)

sealed interface LiveMarketStreamEvent {
    data class Connected(val coinId: String, val vsCurrency: String) : LiveMarketStreamEvent
    data class PriceTick(val tick: LivePriceTick) : LiveMarketStreamEvent
    data class CandleBatch(val candles: List<LiveCandleTick>) : LiveMarketStreamEvent
    data class Reconnecting(val reason: String? = null) : LiveMarketStreamEvent
    data class Unavailable(val reason: String? = null) : LiveMarketStreamEvent
}

interface CoinWebSocketService {
    fun observeLivePrice(
        coinId: String,
        coinSymbol: String,
        vsCurrency: String
    ): Flow<LivePriceTick>

    fun observeLiveCandles(
        coinId: String,
        coinSymbol: String,
        vsCurrency: String
    ): Flow<LiveCandleTick> = emptyFlow()

    fun observeLiveCandleBatches(
        coinId: String,
        coinSymbol: String,
        vsCurrency: String
    ): Flow<List<LiveCandleTick>> =
        observeLiveCandles(coinId, coinSymbol, vsCurrency).map { listOf(it) }

    fun observeLiveMarketStream(
        coinId: String,
        coinSymbol: String,
        vsCurrency: String
    ): Flow<LiveMarketStreamEvent> = merge(
        observeLivePrice(coinId, coinSymbol, vsCurrency)
            .map<LivePriceTick, LiveMarketStreamEvent> { LiveMarketStreamEvent.PriceTick(it) },
        observeLiveCandleBatches(coinId, coinSymbol, vsCurrency)
            .map<List<LiveCandleTick>, LiveMarketStreamEvent> { LiveMarketStreamEvent.CandleBatch(it) }
    )
}

sealed interface WebSocketFrameOutcome {
    data class Rejected(val reason: String) : WebSocketFrameOutcome
    data class PriceUpdate(val tick: LivePriceTick) : WebSocketFrameOutcome
    data object Ignored : WebSocketFrameOutcome
}

sealed interface CandleFrameOutcome {
    data class Rejected(val reason: String) : CandleFrameOutcome
    data class CandleUpdates(val candles: List<LiveCandleTick>) : CandleFrameOutcome
    data object Ignored : CandleFrameOutcome
}

internal sealed interface MarketStreamFrameOutcome {
    data object Subscribed : MarketStreamFrameOutcome
    data class PriceUpdate(val tick: LivePriceTick) : MarketStreamFrameOutcome
    data class CandleUpdates(val candles: List<LiveCandleTick>) : MarketStreamFrameOutcome
    data class Rejected(val reason: String) : MarketStreamFrameOutcome
    data object Ignored : MarketStreamFrameOutcome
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
    @CoinbaseWsUrl private val coinbaseWsUrl: String = CoinbaseBuildConfig.BASE_WS_URL,
    private val fxRateService: UsdFxRateService = CoinGeckoUsdFxRateService(
        simplePriceService = simplePriceService,
        cacheStore = cacheStore,
        circuitBreaker = circuitBreaker
    )
) : CoinWebSocketService {

    override fun observeLiveMarketStream(
        coinId: String,
        coinSymbol: String,
        vsCurrency: String
    ): Flow<LiveMarketStreamEvent> = flow {
        val cleanCoinId = coinId.trim().lowercase(Locale.US)
        val cleanSymbol = coinSymbol.trim().uppercase(Locale.US)
        val cleanVsCurrency = vsCurrency.trim().lowercase(Locale.US).ifEmpty { DEFAULT_VS_CURRENCY }
        if (cleanCoinId.isEmpty() || cleanSymbol.isEmpty() || cleanSymbol == QUOTE_USD) {
            emit(LiveMarketStreamEvent.Unavailable("invalid_symbol"))
            return@flow
        }

        val pairAvailable = try {
            productsService.isUsdPairAvailable(cleanSymbol)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            false
        }
        if (!pairAvailable) {
            emit(LiveMarketStreamEvent.Unavailable("pair_unavailable"))
            return@flow
        }

        var reconnectDelayMs = RECONNECT_DELAY_MS
        while (currentCoroutineContext().isActive) {
            val fxRate = resolveUsdToQuoteRate(cleanVsCurrency)
            if (fxRate == null) {
                emit(LiveMarketStreamEvent.Reconnecting("fx_unavailable"))
                delay(reconnectDelayMs)
                reconnectDelayMs = (reconnectDelayMs * 2).coerceAtMost(MAX_RETRY_MS)
                continue
            }

            try {
                streamCoinbaseMarketWebSocket(
                    coinId = cleanCoinId,
                    coinSymbol = cleanSymbol,
                    vsCurrency = cleanVsCurrency,
                    initialFxRate = fxRate,
                    onConnectedResetBackoff = { reconnectDelayMs = RECONNECT_DELAY_MS }
                )
                if (currentCoroutineContext().isActive) {
                    emit(LiveMarketStreamEvent.Reconnecting("stream_closed"))
                    delay(reconnectDelayMs)
                    reconnectDelayMs = (reconnectDelayMs * 2).coerceAtMost(MAX_RETRY_MS)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: WebSocketRejectedException) {
                emit(LiveMarketStreamEvent.Unavailable(e.message))
                return@flow
            } catch (t: Throwable) {
                emit(LiveMarketStreamEvent.Reconnecting(t.message))
                delay(reconnectDelayMs)
                reconnectDelayMs = (reconnectDelayMs * 2).coerceAtMost(MAX_RETRY_MS)
            }
        }
    }.flowOn(Dispatchers.Default)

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
                streamCoinbaseTickerWebSocket(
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
                return@flow
            } catch (_: Throwable) {
                delay(reconnectDelayMs)
                reconnectDelayMs = (reconnectDelayMs * 2).coerceAtMost(MAX_RETRY_MS)
            }
        }
    }.flowOn(Dispatchers.Default)

    override fun observeLiveCandles(
        coinId: String,
        coinSymbol: String,
        vsCurrency: String
    ): Flow<LiveCandleTick> = flow {
        observeLiveCandleBatches(coinId, coinSymbol, vsCurrency).collect { batch ->
            batch.forEach { emit(it) }
        }
    }

    override fun observeLiveCandleBatches(
        coinId: String,
        coinSymbol: String,
        vsCurrency: String
    ): Flow<List<LiveCandleTick>> = flow {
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
                streamCoinbaseCandlesWebSocket(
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
                return@flow
            } catch (_: Throwable) {
                delay(reconnectDelayMs)
                reconnectDelayMs = (reconnectDelayMs * 2).coerceAtMost(MAX_RETRY_MS)
            }
        }
    }.flowOn(Dispatchers.Default)

    private suspend fun FlowCollector<LiveMarketStreamEvent>.streamCoinbaseMarketWebSocket(
        coinId: String,
        coinSymbol: String,
        vsCurrency: String,
        initialFxRate: Double,
        onConnectedResetBackoff: () -> Unit
    ) {
        val productId = "$coinSymbol-$QUOTE_USD"
        var currentFxRate = initialFxRate
        var lastFxRefreshMillis = cacheStore.currentTimeMillis()
        var lastEmitMillis = Long.MIN_VALUE
        var emittedConnected = false

        wsClient.webSocket(urlString = coinbaseWsUrl) {
            send(Frame.Text(buildCoinbaseSubscribeFrame(productId)))
            send(Frame.Text(buildCandlesSubscribeFrame(productId)))
            send(Frame.Text(AdvancedTradeWsProtocol.buildHeartbeatsSubscribeFrame()))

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

                when (
                    val outcome = parseMarketStreamFrame(
                        rawText = rawText,
                        coinId = coinId,
                        vsCurrency = vsCurrency,
                        fxRate = currentFxRate,
                        nowMillis = now,
                        expectedProductId = productId
                    )
                ) {
                    is MarketStreamFrameOutcome.Subscribed -> {
                        onConnectedResetBackoff()
                        if (!emittedConnected) {
                            emittedConnected = true
                            emit(LiveMarketStreamEvent.Connected(coinId, vsCurrency))
                        }
                    }
                    is MarketStreamFrameOutcome.PriceUpdate -> {
                        onConnectedResetBackoff()
                        if (!emittedConnected) {
                            emittedConnected = true
                            emit(LiveMarketStreamEvent.Connected(coinId, vsCurrency))
                        }
                        if (lastEmitMillis == Long.MIN_VALUE || now - lastEmitMillis >= MIN_EMIT_INTERVAL_MS) {
                            lastEmitMillis = now
                            emit(LiveMarketStreamEvent.PriceTick(outcome.tick))
                        }
                    }
                    is MarketStreamFrameOutcome.CandleUpdates -> {
                        onConnectedResetBackoff()
                        if (!emittedConnected) {
                            emittedConnected = true
                            emit(LiveMarketStreamEvent.Connected(coinId, vsCurrency))
                        }
                        emit(LiveMarketStreamEvent.CandleBatch(outcome.candles))
                    }
                    is MarketStreamFrameOutcome.Rejected -> throw WebSocketRejectedException(outcome.reason)
                    is MarketStreamFrameOutcome.Ignored -> Unit
                }
            }
        }
    }

    private suspend fun FlowCollector<LivePriceTick>.streamCoinbaseTickerWebSocket(
        coinId: String,
        coinSymbol: String,
        vsCurrency: String,
        initialFxRate: Double
    ) {
        val productId = "$coinSymbol-$QUOTE_USD"
        var currentFxRate = initialFxRate
        var lastFxRefreshMillis = cacheStore.currentTimeMillis()
        var lastEmitMillis = Long.MIN_VALUE

        wsClient.webSocket(urlString = coinbaseWsUrl) {
            send(Frame.Text(buildCoinbaseSubscribeFrame(productId)))
            send(Frame.Text(AdvancedTradeWsProtocol.buildHeartbeatsSubscribeFrame()))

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

                when (
                    val outcome = parseCoinbaseFrame(
                        rawText = rawText,
                        coinId = coinId,
                        vsCurrency = vsCurrency,
                        fxRate = currentFxRate,
                        nowMillis = now,
                        expectedProductId = productId
                    )
                ) {
                    is WebSocketFrameOutcome.PriceUpdate -> {
                        if (lastEmitMillis == Long.MIN_VALUE || now - lastEmitMillis >= MIN_EMIT_INTERVAL_MS) {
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

    private suspend fun FlowCollector<List<LiveCandleTick>>.streamCoinbaseCandlesWebSocket(
        coinId: String,
        coinSymbol: String,
        vsCurrency: String,
        initialFxRate: Double
    ) {
        val productId = "$coinSymbol-$QUOTE_USD"
        var currentFxRate = initialFxRate
        var lastFxRefreshMillis = cacheStore.currentTimeMillis()

        wsClient.webSocket(urlString = coinbaseWsUrl) {
            send(Frame.Text(buildCandlesSubscribeFrame(productId)))
            send(Frame.Text(AdvancedTradeWsProtocol.buildHeartbeatsSubscribeFrame()))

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

                when (
                    val outcome = parseCandlesFrame(
                        rawText = rawText,
                        coinId = coinId,
                        vsCurrency = vsCurrency,
                        fxRate = currentFxRate,
                        expectedProductId = productId
                    )
                ) {
                    is CandleFrameOutcome.CandleUpdates -> {
                        emit(outcome.candles)
                    }
                    is CandleFrameOutcome.Rejected -> throw WebSocketRejectedException(outcome.reason)
                    is CandleFrameOutcome.Ignored -> Unit
                }
            }
        }
    }

    internal suspend fun resolveUsdToQuoteRate(vsCurrency: String): Double? =
        fxRateService.resolveUsdToQuoteRate(vsCurrency)

    internal fun parseMarketStreamFrame(
        rawText: String,
        coinId: String,
        vsCurrency: String,
        fxRate: Double,
        nowMillis: Long = System.currentTimeMillis(),
        expectedProductId: String? = null
    ): MarketStreamFrameOutcome {
        val envelope = AdvancedTradeWsProtocol.parseEnvelope(rawText, json)
            ?: return MarketStreamFrameOutcome.Ignored

        if (envelope is AdvancedTradeWsEnvelope.Error) {
            return MarketStreamFrameOutcome.Rejected(envelope.message)
        }

        val msg = envelope as AdvancedTradeWsEnvelope.ChannelMessage
        return when (msg.channel) {
            AdvancedTradeWsProtocol.CHANNEL_SUBSCRIPTIONS -> {
                if (hasActiveMarketSubscriptions(msg.events)) {
                    MarketStreamFrameOutcome.Subscribed
                } else {
                    MarketStreamFrameOutcome.Ignored
                }
            }
            AdvancedTradeWsProtocol.CHANNEL_TICKER,
            AdvancedTradeWsProtocol.CHANNEL_TICKER_BATCH -> {
                val tick = parseTickerMessage(
                    msg = msg,
                    coinId = coinId,
                    vsCurrency = vsCurrency,
                    fxRate = fxRate,
                    nowMillis = nowMillis,
                    expectedProductId = expectedProductId
                )
                if (tick != null) {
                    MarketStreamFrameOutcome.PriceUpdate(tick)
                } else {
                    MarketStreamFrameOutcome.Ignored
                }
            }
            AdvancedTradeWsProtocol.CHANNEL_CANDLES -> {
                val candles = parseCandlesMessage(
                    msg = msg,
                    coinId = coinId,
                    vsCurrency = vsCurrency,
                    fxRate = fxRate,
                    expectedProductId = expectedProductId
                )
                if (candles.isNotEmpty()) {
                    MarketStreamFrameOutcome.CandleUpdates(candles)
                } else {
                    MarketStreamFrameOutcome.Ignored
                }
            }
            else -> MarketStreamFrameOutcome.Ignored
        }
    }

    internal fun parseCoinbaseFrame(
        rawText: String,
        coinId: String,
        vsCurrency: String,
        fxRate: Double,
        nowMillis: Long = System.currentTimeMillis(),
        expectedProductId: String? = null
    ): WebSocketFrameOutcome {
        val envelope = AdvancedTradeWsProtocol.parseEnvelope(rawText, json)
            ?: return WebSocketFrameOutcome.Ignored

        if (envelope is AdvancedTradeWsEnvelope.Error) {
            return WebSocketFrameOutcome.Rejected(envelope.message)
        }

        val msg = envelope as AdvancedTradeWsEnvelope.ChannelMessage
        if (msg.channel != AdvancedTradeWsProtocol.CHANNEL_TICKER &&
            msg.channel != AdvancedTradeWsProtocol.CHANNEL_TICKER_BATCH
        ) {
            return WebSocketFrameOutcome.Ignored
        }
        val latestTick = parseTickerMessage(
            msg = msg,
            coinId = coinId,
            vsCurrency = vsCurrency,
            fxRate = fxRate,
            nowMillis = nowMillis,
            expectedProductId = expectedProductId
        )
        return if (latestTick != null) {
            WebSocketFrameOutcome.PriceUpdate(latestTick)
        } else {
            WebSocketFrameOutcome.Ignored
        }
    }

    internal fun parseCandlesFrame(
        rawText: String,
        coinId: String,
        vsCurrency: String,
        fxRate: Double,
        expectedProductId: String? = null
    ): CandleFrameOutcome {
        val envelope = AdvancedTradeWsProtocol.parseEnvelope(rawText, json)
            ?: return CandleFrameOutcome.Ignored

        if (envelope is AdvancedTradeWsEnvelope.Error) {
            return CandleFrameOutcome.Rejected(envelope.message)
        }

        val msg = envelope as AdvancedTradeWsEnvelope.ChannelMessage
        if (msg.channel != AdvancedTradeWsProtocol.CHANNEL_CANDLES) {
            return CandleFrameOutcome.Ignored
        }
        val parsed = parseCandlesMessage(
            msg = msg,
            coinId = coinId,
            vsCurrency = vsCurrency,
            fxRate = fxRate,
            expectedProductId = expectedProductId
        )
        return if (parsed.isNotEmpty()) {
            CandleFrameOutcome.CandleUpdates(parsed)
        } else {
            CandleFrameOutcome.Ignored
        }
    }

    private fun hasActiveMarketSubscriptions(events: JsonArray): Boolean {
        for (eventElem in events) {
            val eventObj = eventElem as? JsonObject ?: continue
            val subscriptions = eventObj["subscriptions"] as? JsonObject ?: continue
            val tickerCount = (subscriptions[AdvancedTradeWsProtocol.CHANNEL_TICKER] as? JsonArray)?.size ?: 0
            val candlesCount = (subscriptions[AdvancedTradeWsProtocol.CHANNEL_CANDLES] as? JsonArray)?.size ?: 0
            val batchCount = (subscriptions[AdvancedTradeWsProtocol.CHANNEL_TICKER_BATCH] as? JsonArray)?.size ?: 0
            if (tickerCount > 0 || candlesCount > 0 || batchCount > 0) {
                return true
            }
        }
        return false
    }

    private fun parseTickerMessage(
        msg: AdvancedTradeWsEnvelope.ChannelMessage,
        coinId: String,
        vsCurrency: String,
        fxRate: Double,
        nowMillis: Long,
        expectedProductId: String?
    ): LivePriceTick? {
        if (!fxRate.isFinite() || fxRate <= 0.0) return null

        val timestampMs = msg.timestampMillis ?: nowMillis
        var latestTick: LivePriceTick? = null

        for (eventElem in msg.events) {
            val eventObj = eventElem as? JsonObject ?: continue
            val tickers = eventObj["tickers"] as? JsonArray ?: continue
            for (tickerElem in tickers) {
                val tickerObj = tickerElem as? JsonObject ?: continue
                val productId = AdvancedTradeWsProtocol.parseString(tickerObj, "product_id")
                if (expectedProductId != null &&
                    !productId.isNullOrBlank() &&
                    !productId.equals(expectedProductId, ignoreCase = true)
                ) {
                    continue
                }
                val usdPrice = AdvancedTradeWsProtocol.parsePositiveDouble(tickerObj, "price")
                    ?: continue
                val change24h = AdvancedTradeWsProtocol.parseFiniteDouble(tickerObj, "price_percent_chg_24_h")
                val high24h = AdvancedTradeWsProtocol.parsePositiveDouble(tickerObj, "high_24_h")?.times(fxRate)
                val low24h = AdvancedTradeWsProtocol.parsePositiveDouble(tickerObj, "low_24_h")?.times(fxRate)
                val volume24h = AdvancedTradeWsProtocol.parseNonNegativeDouble(tickerObj, "volume_24_h")

                latestTick = LivePriceTick(
                    coinId = coinId,
                    vsCurrency = vsCurrency,
                    price = usdPrice * fxRate,
                    change24h = change24h,
                    high24h = high24h,
                    low24h = low24h,
                    volume24h = volume24h,
                    timestampMillis = timestampMs,
                    source = LivePriceSource.WEBSOCKET
                )
            }
        }
        return latestTick
    }

    private fun parseCandlesMessage(
        msg: AdvancedTradeWsEnvelope.ChannelMessage,
        coinId: String,
        vsCurrency: String,
        fxRate: Double,
        expectedProductId: String?
    ): List<LiveCandleTick> {
        if (!fxRate.isFinite() || fxRate <= 0.0) return emptyList()

        val parsed = ArrayList<LiveCandleTick>()
        for (eventElem in msg.events) {
            val eventObj = eventElem as? JsonObject ?: continue
            val candles = eventObj["candles"] as? JsonArray ?: continue
            for (candleElem in candles) {
                val candleObj = candleElem as? JsonObject ?: continue
                val productId = AdvancedTradeWsProtocol.parseString(candleObj, "product_id")
                if (expectedProductId != null &&
                    !productId.isNullOrBlank() &&
                    !productId.equals(expectedProductId, ignoreCase = true)
                ) {
                    continue
                }
                val startSec = AdvancedTradeWsProtocol.parseLong(candleObj, "start") ?: continue
                if (startSec <= 0L) continue
                val open = AdvancedTradeWsProtocol.parsePositiveDouble(candleObj, "open") ?: continue
                val high = AdvancedTradeWsProtocol.parsePositiveDouble(candleObj, "high") ?: continue
                val low = AdvancedTradeWsProtocol.parsePositiveDouble(candleObj, "low") ?: continue
                val close = AdvancedTradeWsProtocol.parsePositiveDouble(candleObj, "close") ?: continue
                val volume = AdvancedTradeWsProtocol.parseNonNegativeDouble(candleObj, "volume") ?: 0.0

                val convertedOpen = open * fxRate
                val convertedClose = close * fxRate
                val convertedHigh = maxOf(high * fxRate, convertedOpen, convertedClose)
                val convertedLow = minOf(low * fxRate, convertedOpen, convertedClose)

                parsed.add(
                    LiveCandleTick(
                        coinId = coinId,
                        vsCurrency = vsCurrency,
                        startTimestampMillis = startSec * 1_000L,
                        open = convertedOpen,
                        high = convertedHigh,
                        low = convertedLow,
                        close = convertedClose,
                        volume = volume
                    )
                )
            }
        }

        if (parsed.isEmpty()) return emptyList()
        parsed.sortBy { it.startTimestampMillis }
        return parsed
    }

    companion object {
        private const val DEFAULT_VS_CURRENCY = "usd"
        private const val QUOTE_USD = "USD"
        private const val RECONNECT_DELAY_MS = 2_000L
        private const val MAX_RETRY_MS = 30_000L
        internal const val FX_CACHE_TTL_MS = CoinGeckoUsdFxRateService.FX_CACHE_TTL_MS
        private const val MIN_EMIT_INTERVAL_MS = 400L

        internal fun fxCacheKey(vsCurrency: String): String =
            CoinGeckoUsdFxRateService.fxCacheKey(vsCurrency)

        internal fun buildCoinbaseSubscribeFrame(productId: String): String =
            AdvancedTradeWsProtocol.buildSubscribeFrame(
                channel = AdvancedTradeWsProtocol.CHANNEL_TICKER,
                productIds = listOf(productId)
            )

        internal fun buildCandlesSubscribeFrame(productId: String): String =
            AdvancedTradeWsProtocol.buildSubscribeFrame(
                channel = AdvancedTradeWsProtocol.CHANNEL_CANDLES,
                productIds = listOf(productId)
            )
    }
}
