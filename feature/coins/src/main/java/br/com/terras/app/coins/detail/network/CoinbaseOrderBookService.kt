package br.com.terras.app.coins.detail.network

import br.com.terras.app.coinbase.di.CoinbaseWsUrl
import br.com.terras.app.coinbase.products.CoinbaseProductsService
import br.com.terras.app.coinbase.products.NoOpCoinbaseProductsService
import br.com.terras.app.coinbase.ws.AdvancedTradeWsEnvelope
import br.com.terras.app.coinbase.ws.AdvancedTradeWsProtocol
import br.com.terras.app.coingecko.fx.CoinGeckoUsdFxRateService
import br.com.terras.app.coingecko.fx.NoOpUsdFxRateService
import br.com.terras.app.coingecko.fx.UsdFxRateService
import br.com.terras.app.coins.detail.domain.model.OrderBookDeepLevelVO
import br.com.terras.app.coins.detail.domain.model.OrderBookEntryVO
import br.com.terras.app.coins.detail.domain.model.OrderBookMultiplier
import br.com.terras.app.coins.detail.domain.model.OrderBookMultiplierOptionVO
import br.com.terras.app.coins.detail.domain.model.OrderBookSnapshotVO
import br.com.terras.app.common.currentVsCurrency
import br.com.terras.app.common.formatLivePrice
import br.com.terras.app.common.localeForVsCurrency
import br.com.terras.app.cryptotrend.data.coinbase.BuildConfig as CoinbaseBuildConfig
import br.com.terras.app.network.di.WebSocketHttpClient
import io.ktor.client.HttpClient
import io.ktor.client.plugins.websocket.webSocket
import io.ktor.websocket.Frame
import io.ktor.websocket.readText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.NumberFormat
import java.util.Collections
import java.util.Locale
import java.util.TreeMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max

sealed interface OrderBookStreamEvent {
    data class Snapshot(val data: OrderBookSnapshotVO) : OrderBookStreamEvent
    data object Unavailable : OrderBookStreamEvent
}

interface CoinbaseOrderBookService {
    suspend fun isPairAvailable(coinSymbol: String): Boolean = true
    fun observeOrderBook(
        coinSymbol: String,
        multiplier: StateFlow<OrderBookMultiplier> = MutableStateFlow(OrderBookMultiplier.DEFAULT)
    ): Flow<OrderBookStreamEvent>
}

internal sealed interface OrderBookFrameOutcome {
    data object SnapshotApplied : OrderBookFrameOutcome
    data object DeltaApplied : OrderBookFrameOutcome
    data class Rejected(val reason: String) : OrderBookFrameOutcome
    data object SequenceGap : OrderBookFrameOutcome
    data object Ignored : OrderBookFrameOutcome
}

private class OrderBookRejectedException(message: String) : RuntimeException(message)
private class OrderBookSequenceGapException : RuntimeException("Coinbase l2_data sequence gap detected")

internal class OrderBookAggregator(
    private val pairSymbol: String,
    private val maxLevels: Int = DEFAULT_MAX_LEVELS,
    private val priceLocale: Locale = Locale.US
) {
    private val bids: TreeMap<Double, Double> = TreeMap(Collections.reverseOrder())
    private val asks: TreeMap<Double, Double> = TreeMap()

    // Cached formatters (accessed only under caller synchronization / stateMutex)
    private val currencyFormatCache = HashMap<String, NumberFormat>()
    private val decimalFormatCache = HashMap<String, DecimalFormat>()
    private var cachedMultipliersKey: String? = null
    private var cachedMultipliers: List<OrderBookMultiplierOptionVO> = emptyList()

    fun applySnapshot(rawBids: JsonArray?, rawAsks: JsonArray?) {
        bids.clear()
        asks.clear()
        parseLevelsInto(rawBids, bids)
        parseLevelsInto(rawAsks, asks)
    }

    fun applyChanges(rawChanges: JsonArray?): Boolean {
        if (rawChanges == null || rawChanges.isEmpty()) return false
        var changed = false
        for (item in rawChanges) {
            val tuple = item as? JsonArray ?: continue
            if (tuple.size < 3) continue
            val side = (tuple[0] as? JsonPrimitive)?.contentOrNull?.lowercase(Locale.US) ?: continue
            val price = parsePositiveFiniteDouble(tuple[1] as? JsonPrimitive) ?: continue
            val size = parseNonNegativeFiniteDouble(tuple[2] as? JsonPrimitive) ?: continue

            val book = when (side) {
                "buy", "bid" -> bids
                "sell", "ask" -> asks
                else -> continue
            }

            if (size <= 0.0) {
                if (book.remove(price) != null) {
                    changed = true
                }
            } else {
                val previous = book.put(price, size)
                if (previous != size) {
                    changed = true
                }
            }
        }
        return changed
    }

    fun applyAdvancedTradeSnapshot(updates: JsonArray?): Boolean {
        bids.clear()
        asks.clear()
        return applyAdvancedTradeUpdates(updates)
    }

    fun applyAdvancedTradeUpdates(updates: JsonArray?): Boolean {
        if (updates == null || updates.isEmpty()) return false
        var changed = false
        for (item in updates) {
            val obj = item as? kotlinx.serialization.json.JsonObject ?: continue
            val side = AdvancedTradeWsProtocol.parseString(obj, "side")?.lowercase(Locale.US) ?: continue
            val price = AdvancedTradeWsProtocol.parsePositiveDouble(obj, "price_level") ?: continue
            val size = AdvancedTradeWsProtocol.parseNonNegativeDouble(obj, "new_quantity") ?: continue

            val book = when (side) {
                "bid", "buy" -> bids
                "offer", "ask", "sell" -> asks
                else -> continue
            }

            if (size <= 0.0) {
                if (book.remove(price) != null) {
                    changed = true
                }
            } else {
                val previous = book.put(price, size)
                if (previous != size) {
                    changed = true
                }
            }
        }
        return changed
    }

    fun buildSnapshot(
        multiplier: OrderBookMultiplier = OrderBookMultiplier.X1,
        isLive: Boolean = true,
        fxRate: Double = 1.0,
        priceLocaleOverride: Locale = priceLocale,
        displayPairSymbol: String = pairSymbol,
        vsCurrency: String = "usd"
    ): OrderBookSnapshotVO? {
        if (bids.isEmpty() || asks.isEmpty()) return null

        val safeFx = if (fxRate.isFinite() && fxRate > 0.0) fxRate else 1.0
        val rawBestBid = bids.firstKey() * safeFx
        val rawBestAsk = asks.firstKey() * safeFx
        val midPrice = (rawBestBid + rawBestAsk) / 2.0
        val baseTick = resolveBaseTick(midPrice)
        val availableOptions = getCachedAvailableMultipliers(
            midPrice = midPrice,
            baseTick = baseTick,
            locale = priceLocaleOverride
        )
        val targetMultiplier = if (multiplier == OrderBookMultiplier.X1 || multiplier == OrderBookMultiplier.DEFAULT) {
            availableOptions.getOrNull(availableOptions.size / 2)?.multiplier ?: multiplier
        } else {
            multiplier
        }
        val effectiveOption = availableOptions.firstOrNull { it.multiplier == targetMultiplier }
            ?: availableOptions.getOrNull(availableOptions.size / 2)
            ?: availableOptions.firstOrNull()
            ?: OrderBookMultiplierOptionVO(OrderBookMultiplier.X50, formatStepPrice(baseTick, priceLocaleOverride))
        val effectiveMultiplier = effectiveOption.multiplier
        val step = effectiveMultiplier.customStep ?: (baseTick * effectiveMultiplier.factor)

        val topBidsRaw = if (effectiveMultiplier == OrderBookMultiplier.X1) {
            bids.entries.take(maxLevels).map { (it.key * safeFx) to it.value }
        } else {
            aggregateSide(
                source = bids,
                step = step,
                roundingMode = RoundingMode.FLOOR,
                fxRate = safeFx
            )
        }

        val topAsksRaw = if (effectiveMultiplier == OrderBookMultiplier.X1) {
            asks.entries.take(maxLevels).map { (it.key * safeFx) to it.value }
        } else {
            aggregateSide(
                source = asks,
                step = step,
                roundingMode = RoundingMode.CEILING,
                fxRate = safeFx
            )
        }

        if (topBidsRaw.isEmpty() || topAsksRaw.isEmpty()) return null

        var bidCumulative = 0.0
        val bidEntriesTemp = topBidsRaw.map { (price, size) ->
            bidCumulative += size
            Triple(price, size, bidCumulative)
        }

        var askCumulative = 0.0
        val askEntriesTemp = topAsksRaw.map { (price, size) ->
            askCumulative += size
            Triple(price, size, askCumulative)
        }

        val maxCumulative = max(bidCumulative, askCumulative).coerceAtLeast(1e-12)

        val bidEntries = bidEntriesTemp.map { (price, size, cumulative) ->
            OrderBookEntryVO(
                price = price,
                priceFormatted = if (effectiveMultiplier == OrderBookMultiplier.X1) {
                    formatBookPrice(price, priceLocaleOverride)
                } else {
                    formatGroupedPrice(price, step, priceLocaleOverride)
                },
                size = size,
                sizeFormatted = formatBookSize(size, priceLocaleOverride),
                cumulativeTotal = cumulative,
                depthPercentage = (cumulative / maxCumulative).toFloat().coerceIn(MIN_DEPTH_BAR_FRACTION, 1f)
            )
        }

        val askEntries = askEntriesTemp.map { (price, size, cumulative) ->
            OrderBookEntryVO(
                price = price,
                priceFormatted = if (effectiveMultiplier == OrderBookMultiplier.X1) {
                    formatBookPrice(price, priceLocaleOverride)
                } else {
                    formatGroupedPrice(price, step, priceLocaleOverride)
                },
                size = size,
                sizeFormatted = formatBookSize(size, priceLocaleOverride),
                cumulativeTotal = cumulative,
                depthPercentage = (cumulative / maxCumulative).toFloat().coerceIn(MIN_DEPTH_BAR_FRACTION, 1f)
            )
        }

        val spreadAbsolute = (rawBestAsk - rawBestBid).coerceAtLeast(0.0)
        val spreadPercentage = if (rawBestAsk > 0.0) {
            (spreadAbsolute / rawBestAsk) * 100.0
        } else {
            0.0
        }

        val deepBids = buildDeepLiquidityClusters(
            source = bids,
            midPrice = midPrice,
            fxRate = safeFx,
            isBidSide = true,
            locale = priceLocaleOverride
        )
        val deepAsks = buildDeepLiquidityClusters(
            source = asks,
            midPrice = midPrice,
            fxRate = safeFx,
            isBidSide = false,
            locale = priceLocaleOverride
        )

        return OrderBookSnapshotVO(
            pairSymbol = displayPairSymbol,
            bids = bidEntries,
            asks = askEntries,
            spreadAbsolute = spreadAbsolute,
            spreadAbsoluteFormatted = formatBookPrice(spreadAbsolute, priceLocaleOverride),
            spreadPercentageFormatted = formatSpreadPercentage(spreadPercentage, priceLocaleOverride),
            isLive = isLive,
            selectedMultiplier = effectiveMultiplier,
            selectedStepFormatted = effectiveOption.stepFormatted,
            availableMultipliers = availableOptions,
            vsCurrency = vsCurrency,
            deepBids = deepBids,
            deepAsks = deepAsks,
            midPrice = midPrice
        )
    }

    /**
     * Scans the full in-memory Level 2 book up to ±55% from [midPrice] and groups orders into
     * proportional percentage clusters (0.25% step) so downstream chart overlays can locate
     * real liquidity walls at Near, Mid, and Far distance tiers without extra network calls.
     */
    private fun buildDeepLiquidityClusters(
        source: TreeMap<Double, Double>,
        midPrice: Double,
        fxRate: Double,
        isBidSide: Boolean,
        locale: Locale
    ): List<OrderBookDeepLevelVO> {
        if (source.isEmpty() || !midPrice.isFinite() || midPrice <= 0.0) return emptyList()

        val clusterStepPrice = (midPrice * DEEP_CLUSTER_STEP_FRACTION).coerceAtLeast(1e-9)
        val minAllowedPrice = midPrice * (1.0 - DEEP_SCAN_MAX_FRACTION)
        val maxAllowedPrice = midPrice * (1.0 + DEEP_SCAN_MAX_FRACTION)

        class ClusterAcc(
            var totalSize: Double = 0.0,
            var totalNotional: Double = 0.0
        )

        val buckets = LinkedHashMap<Long, ClusterAcc>(DEEP_CLUSTER_INITIAL_CAPACITY)

        for ((rawPrice, size) in source) {
            if (!size.isFinite() || size <= 0.0) continue
            val price = rawPrice * fxRate
            if (!price.isFinite() || price <= 0.0) continue
            if (isBidSide) {
                if (price < minAllowedPrice) break
                if (price > midPrice) continue
            } else {
                if (price > maxAllowedPrice) break
                if (price < midPrice) continue
            }

            val bucketIndex = floor(price / clusterStepPrice).toLong()
            val acc = buckets.getOrPut(bucketIndex) { ClusterAcc() }
            acc.totalSize += size
            acc.totalNotional += price * size
        }

        if (buckets.isEmpty()) return emptyList()

        return buckets.values.mapNotNull { acc ->
            if (acc.totalSize <= 0.0 || acc.totalNotional <= 0.0) return@mapNotNull null
            val weightedPrice = acc.totalNotional / acc.totalSize
            if (!weightedPrice.isFinite() || weightedPrice <= 0.0) return@mapNotNull null
            val distancePct = ((weightedPrice - midPrice) / midPrice) * 100.0
            OrderBookDeepLevelVO(
                price = weightedPrice,
                priceFormatted = formatBookPrice(weightedPrice, locale),
                size = acc.totalSize,
                notional = acc.totalNotional,
                distancePercentFromSpot = distancePct
            )
        }
    }

    private fun aggregateSide(
        source: TreeMap<Double, Double>,
        step: Double,
        roundingMode: RoundingMode,
        fxRate: Double = 1.0
    ): List<Pair<Double, Double>> {
        if (!step.isFinite() || step <= 0.0) {
            return source.entries.take(maxLevels).map { (it.key * fxRate) to it.value }
        }

        val isFloor = roundingMode == RoundingMode.FLOOR
        val buckets = LinkedHashMap<Long, Double>(maxLevels * 2)
        val stepBd = BigDecimal.valueOf(step)

        for ((rawPrice, size) in source) {
            val price = rawPrice * fxRate
            val scaled = price / step
            val bucketIndex = if (scaled.isFinite() && abs(scaled) < 1e15) {
                if (isFloor) {
                    floor(scaled + BUCKET_EPSILON).toLong()
                } else {
                    ceil(scaled - BUCKET_EPSILON).toLong()
                }
            } else {
                BigDecimal.valueOf(price)
                    .divide(stepBd, 0, roundingMode)
                    .toLong()
            }

            val existing = buckets[bucketIndex]
            if (existing == null) {
                if (buckets.size >= maxLevels) {
                    break
                }
                buckets[bucketIndex] = size
            } else {
                buckets[bucketIndex] = existing + size
            }
        }
        return buckets.entries.map { (bucketIdx, totalSize) ->
            BigDecimal.valueOf(bucketIdx).multiply(stepBd).toDouble() to totalSize
        }
    }

    private fun resolveBaseTick(midPrice: Double): Double = when {
        midPrice >= 10.0 -> 0.01
        midPrice >= 0.1 -> 0.0001
        midPrice >= 0.001 -> 0.000001
        else -> 0.00000001
    }

    private fun getCachedAvailableMultipliers(
        midPrice: Double,
        baseTick: Double,
        locale: Locale
    ): List<OrderBookMultiplierOptionVO> {
        val tier = when {
            midPrice >= 100.0 -> 4
            midPrice >= 10.0 -> 3
            midPrice >= 0.1 -> 2
            midPrice >= 0.001 -> 1
            else -> 0
        }
        val maxReasonableStep = (midPrice * 0.50).coerceAtLeast(baseTick * 10.0)
        // Quantize maxReasonableStep roughly so minor ticks reuse the cached list
        val key = "$tier|${locale.toLanguageTag()}|${OrderBookMultiplier.entries.count { (baseTick * it.factor) <= maxReasonableStep }}"
        if (key == cachedMultipliersKey && cachedMultipliers.isNotEmpty()) {
            return cachedMultipliers
        }
        val computed = buildAvailableMultipliers(midPrice, baseTick, locale)
        cachedMultipliersKey = key
        cachedMultipliers = computed
        return computed
    }

    private fun buildAvailableMultipliers(
        midPrice: Double,
        baseTick: Double,
        locale: Locale = priceLocale
    ): List<OrderBookMultiplierOptionVO> {
        val maxReasonableStep = (midPrice * 0.50).coerceAtLeast(baseTick * 10.0)
        return OrderBookMultiplier.entries
            .filter { option ->
                when (option) {
                    OrderBookMultiplier.D100 -> midPrice >= 10.0
                    OrderBookMultiplier.D1000 -> midPrice >= 100.0
                    OrderBookMultiplier.X1 -> true
                    else -> (baseTick * option.factor) <= maxReasonableStep
                }
            }
            .map { option ->
                val step = option.customStep ?: (baseTick * option.factor)
                OrderBookMultiplierOptionVO(
                    multiplier = option,
                    stepFormatted = formatStepPrice(step, locale)
                )
            }
    }

    private fun parseLevelsInto(levels: JsonArray?, target: TreeMap<Double, Double>) {
        if (levels == null) return
        for (entry in levels) {
            val pair = entry as? JsonArray ?: continue
            if (pair.size < 2) continue
            val price = parsePositiveFiniteDouble(pair[0] as? JsonPrimitive) ?: continue
            val size = parsePositiveFiniteDouble(pair[1] as? JsonPrimitive) ?: continue
            target[price] = size
        }
    }

    private fun getCurrencyFormatter(locale: Locale, decimals: Int): NumberFormat {
        val key = "${locale.toLanguageTag()}:$decimals"
        return currencyFormatCache.getOrPut(key) {
            DecimalFormat.getCurrencyInstance(locale).apply {
                maximumFractionDigits = decimals
                minimumFractionDigits = decimals
            }
        }
    }

    private fun getDecimalFormatter(locale: Locale, pattern: String): DecimalFormat {
        val key = "${locale.toLanguageTag()}:$pattern"
        return decimalFormatCache.getOrPut(key) {
            DecimalFormat(pattern, DecimalFormatSymbols(locale))
        }
    }

    private fun formatBookPrice(value: Double, locale: Locale = priceLocale): String {
        return value.formatLivePrice(locale)
    }

    private fun formatGroupedPrice(value: Double, step: Double, locale: Locale = priceLocale): String {
        val safe = if (value.isFinite() && value >= 0.0) value else 0.0
        val decimals = decimalsForStep(step)
        return getCurrencyFormatter(locale, decimals).format(safe)
    }

    private fun formatStepPrice(step: Double, locale: Locale = priceLocale): String {
        val decimals = decimalsForStep(step)
        return getCurrencyFormatter(locale, decimals).format(step)
    }

    private fun decimalsForStep(step: Double): Int = when {
        step >= 1.0 -> 0
        step >= 0.01 -> 2
        step >= 0.001 -> 3
        step >= 0.0001 -> 4
        step >= 0.00001 -> 5
        step >= 0.000001 -> 6
        else -> 8
    }

    private fun formatBookSize(size: Double, locale: Locale = priceLocale): String {
        val safe = if (size.isFinite() && size >= 0.0) size else 0.0
        val absValue = abs(safe)
        val pattern = when {
            absValue >= 1_000.0 -> "#,##0.0"
            absValue >= 10.0 -> "#,##0.00"
            absValue >= 1.0 -> "#,##0.000"
            absValue >= 0.01 -> "#,##0.0000"
            else -> "#,##0.000000"
        }
        return getDecimalFormatter(locale, pattern).format(safe)
    }

    private fun formatSpreadPercentage(percentage: Double, locale: Locale = priceLocale): String {
        val safe = if (percentage.isFinite() && percentage >= 0.0) percentage else 0.0
        return "${getDecimalFormatter(locale, "0.00").format(safe)}%"
    }

    private fun parsePositiveFiniteDouble(primitive: JsonPrimitive?): Double? {
        val value = primitive?.contentOrNull?.toDoubleOrNull()
            ?: primitive?.content?.toDoubleOrNull()
            ?: return null
        return value.takeIf { it.isFinite() && it > 0.0 }
    }

    private fun parseNonNegativeFiniteDouble(primitive: JsonPrimitive?): Double? {
        val value = primitive?.contentOrNull?.toDoubleOrNull()
            ?: primitive?.content?.toDoubleOrNull()
            ?: return null
        return value.takeIf { it.isFinite() && it >= 0.0 }
    }

    companion object {
        const val DEFAULT_MAX_LEVELS = 8
        private const val MIN_DEPTH_BAR_FRACTION = 0.04f
        private const val BUCKET_EPSILON = 1e-9
        private const val DEEP_CLUSTER_STEP_FRACTION = 0.0025
        private const val DEEP_SCAN_MAX_FRACTION = 0.55
        private const val DEEP_CLUSTER_INITIAL_CAPACITY = 256
    }
}

@Singleton
class CoinbaseOrderBookServiceImpl @Inject constructor(
    @WebSocketHttpClient private val wsClient: HttpClient,
    private val json: Json,
    private val productsService: CoinbaseProductsService = NoOpCoinbaseProductsService,
    @CoinbaseWsUrl private val coinbaseWsUrl: String = CoinbaseBuildConfig.BASE_WS_URL,
    private val fxRateService: UsdFxRateService = NoOpUsdFxRateService
) : CoinbaseOrderBookService {

    internal var nowProvider: () -> Long = { System.currentTimeMillis() }

    override suspend fun isPairAvailable(coinSymbol: String): Boolean =
        productsService.isUsdPairAvailable(coinSymbol)

    override fun observeOrderBook(
        coinSymbol: String,
        multiplier: StateFlow<OrderBookMultiplier>
    ): Flow<OrderBookStreamEvent> = channelFlow {
        val cleanSymbol = coinSymbol.trim().uppercase(Locale.US)
        if (cleanSymbol.isEmpty() || cleanSymbol == QUOTE_USD) {
            send(OrderBookStreamEvent.Unavailable)
            return@channelFlow
        }

        val productId = "$cleanSymbol-$QUOTE_USD"
        val requestedVsCurrency = currentVsCurrency().lowercase(Locale.US)
        val aggregator = OrderBookAggregator(pairSymbol = productId)
        val stateMutex = Mutex()
        var hasDirtyUpdate = false
        var hasEverReceivedSnapshot = false
        var initialConnectFailures = 0
        var activeMultiplier = multiplier.value
        var activeVsCurrency = QUOTE_USD_LOWER
        var activeFxRate = 1.0
        var activePriceLocale = Locale.US
        var activeDisplayPairSymbol = productId
        var lastFxRefreshMillis = 0L

        suspend fun refreshFxRateIfNeeded(force: Boolean) {
            if (requestedVsCurrency == QUOTE_USD_LOWER) return
            val now = nowProvider()
            if (!force && now - lastFxRefreshMillis < FX_CACHE_TTL_MS) return
            lastFxRefreshMillis = now
            val resolved = runCatching { fxRateService.resolveUsdToQuoteRate(requestedVsCurrency) }
                .onFailure { if (it is CancellationException) throw it }
                .getOrNull()
                ?.takeIf { it.isFinite() && it > 0.0 }
            if (resolved != null) {
                stateMutex.withLock {
                    if (activeFxRate != resolved || activeVsCurrency != requestedVsCurrency) {
                        activeFxRate = resolved
                        activeVsCurrency = requestedVsCurrency
                        activePriceLocale = localeForVsCurrency(requestedVsCurrency)
                        activeDisplayPairSymbol = "$cleanSymbol-${requestedVsCurrency.uppercase(Locale.US)}"
                        if (hasEverReceivedSnapshot) {
                            hasDirtyUpdate = true
                        }
                    }
                }
            }
        }

        fun buildCurrentSnapshotLocked(targetMultiplier: OrderBookMultiplier = activeMultiplier): OrderBookSnapshotVO? =
            aggregator.buildSnapshot(
                multiplier = targetMultiplier,
                isLive = true,
                fxRate = activeFxRate,
                priceLocaleOverride = activePriceLocale,
                displayPairSymbol = activeDisplayPairSymbol,
                vsCurrency = activeVsCurrency
            )

        refreshFxRateIfNeeded(force = true)

        val multiplierJob = launch {
            multiplier.collectLatest { nextMultiplier ->
                val snapshot = stateMutex.withLock {
                    activeMultiplier = nextMultiplier
                    if (hasEverReceivedSnapshot) {
                        hasDirtyUpdate = false
                        buildCurrentSnapshotLocked(nextMultiplier)
                    } else {
                        null
                    }
                }
                if (snapshot != null) {
                    send(OrderBookStreamEvent.Snapshot(snapshot))
                }
            }
        }

        val tickerJob = launch {
            while (isActive) {
                delay(EMIT_THROTTLE_MS)
                val snapshot = stateMutex.withLock {
                    if (hasDirtyUpdate) {
                        hasDirtyUpdate = false
                        buildCurrentSnapshotLocked()
                    } else {
                        null
                    }
                }
                if (snapshot != null) {
                    send(OrderBookStreamEvent.Snapshot(snapshot))
                }
            }
        }

        try {
            var reconnectDelayMs = RECONNECT_DELAY_MS
            while (currentCoroutineContext().isActive) {
                refreshFxRateIfNeeded(force = false)
                try {
                    wsClient.webSocket(urlString = coinbaseWsUrl) {
                        send(Frame.Text(buildSubscribeFrame(productId)))
                        send(Frame.Text(AdvancedTradeWsProtocol.buildHeartbeatsSubscribeFrame()))
                        reconnectDelayMs = RECONNECT_DELAY_MS
                        var lastSequenceNum: Long? = null

                        for (frame in incoming) {
                            if (frame !is Frame.Text) continue
                            refreshFxRateIfNeeded(force = false)
                            val rawText = frame.readText()
                            val envelope = AdvancedTradeWsProtocol.parseEnvelope(rawText, json)
                            if (envelope is AdvancedTradeWsEnvelope.ChannelMessage) {
                                val seq = envelope.sequenceNum
                                val prev = lastSequenceNum
                                if (seq != null && prev != null && seq > prev + 1L) {
                                    throw OrderBookSequenceGapException()
                                }
                                if (seq != null) {
                                    lastSequenceNum = seq
                                }
                            }

                            val outcome = processRawFrame(
                                rawText = rawText,
                                productId = productId,
                                aggregator = aggregator,
                                mutex = stateMutex
                            )
                            when (outcome) {
                                is OrderBookFrameOutcome.SnapshotApplied -> {
                                    hasEverReceivedSnapshot = true
                                    initialConnectFailures = 0
                                    val snapshot = stateMutex.withLock {
                                        hasDirtyUpdate = false
                                        buildCurrentSnapshotLocked()
                                    }
                                    if (snapshot != null) {
                                        send(OrderBookStreamEvent.Snapshot(snapshot))
                                    }
                                }
                                is OrderBookFrameOutcome.DeltaApplied -> {
                                    stateMutex.withLock {
                                        hasDirtyUpdate = true
                                    }
                                }
                                is OrderBookFrameOutcome.SequenceGap -> {
                                    throw OrderBookSequenceGapException()
                                }
                                is OrderBookFrameOutcome.Rejected -> {
                                    throw OrderBookRejectedException(outcome.reason)
                                }
                                is OrderBookFrameOutcome.Ignored -> Unit
                            }
                        }
                    }

                    if (!hasEverReceivedSnapshot) {
                        initialConnectFailures++
                        if (initialConnectFailures >= MAX_INITIAL_CONNECT_FAILURES) {
                            send(OrderBookStreamEvent.Unavailable)
                            return@channelFlow
                        }
                    }
                    delay(reconnectDelayMs)
                    reconnectDelayMs = (reconnectDelayMs * 2).coerceAtMost(MAX_RETRY_MS)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: OrderBookSequenceGapException) {
                    // Resync cleanly by reopening the session for a fresh l2_data snapshot
                    delay(500L)
                } catch (_: OrderBookRejectedException) {
                    send(OrderBookStreamEvent.Unavailable)
                    return@channelFlow
                } catch (_: Throwable) {
                    if (!hasEverReceivedSnapshot) {
                        initialConnectFailures++
                        if (initialConnectFailures >= MAX_INITIAL_CONNECT_FAILURES) {
                            send(OrderBookStreamEvent.Unavailable)
                            return@channelFlow
                        }
                    }
                    delay(reconnectDelayMs)
                    reconnectDelayMs = (reconnectDelayMs * 2).coerceAtMost(MAX_RETRY_MS)
                }
            }
        } finally {
            tickerJob.cancel()
            multiplierJob.cancel()
        }
    }.flowOn(Dispatchers.Default)

    internal suspend fun processRawFrame(
        rawText: String,
        productId: String,
        aggregator: OrderBookAggregator,
        mutex: Mutex
    ): OrderBookFrameOutcome {
        val envelope = AdvancedTradeWsProtocol.parseEnvelope(rawText, json)
            ?: return OrderBookFrameOutcome.Ignored

        if (envelope is AdvancedTradeWsEnvelope.Error) {
            return OrderBookFrameOutcome.Rejected(envelope.message)
        }

        val msg = envelope as AdvancedTradeWsEnvelope.ChannelMessage
        if (msg.channel != AdvancedTradeWsProtocol.CHANNEL_L2_DATA) {
            return OrderBookFrameOutcome.Ignored
        }

        var appliedSnapshot = false
        var appliedDelta = false

        for (eventElem in msg.events) {
            val eventObj = eventElem as? kotlinx.serialization.json.JsonObject ?: continue
            val frameProduct = AdvancedTradeWsProtocol.parseString(eventObj, "product_id")
            if (!frameProduct.isNullOrBlank() && !frameProduct.equals(productId, ignoreCase = true)) {
                continue
            }
            val eventType = AdvancedTradeWsProtocol.parseString(eventObj, "type")?.lowercase(Locale.US)
            val updates = eventObj["updates"] as? JsonArray ?: continue

            when (eventType) {
                "snapshot" -> {
                    mutex.withLock {
                        aggregator.applyAdvancedTradeSnapshot(updates)
                    }
                    appliedSnapshot = true
                }
                "update" -> {
                    val changed = mutex.withLock {
                        aggregator.applyAdvancedTradeUpdates(updates)
                    }
                    if (changed) {
                        appliedDelta = true
                    }
                }
            }
        }

        return when {
            appliedSnapshot -> OrderBookFrameOutcome.SnapshotApplied
            appliedDelta -> OrderBookFrameOutcome.DeltaApplied
            else -> OrderBookFrameOutcome.Ignored
        }
    }

    companion object {
        private const val QUOTE_USD = "USD"
        private const val QUOTE_USD_LOWER = "usd"
        private const val EMIT_THROTTLE_MS = 500L
        private const val RECONNECT_DELAY_MS = 2_000L
        private const val MAX_RETRY_MS = 30_000L
        private const val MAX_INITIAL_CONNECT_FAILURES = 2
        private const val FX_CACHE_TTL_MS = CoinGeckoUsdFxRateService.FX_CACHE_TTL_MS

        internal fun buildSubscribeFrame(productId: String): String =
            AdvancedTradeWsProtocol.buildSubscribeFrame(
                channel = AdvancedTradeWsProtocol.CHANNEL_LEVEL2,
                productIds = listOf(productId)
            )
    }
}

private val JsonPrimitive.contentOrNull: String?
    get() = if (isString) content else null
