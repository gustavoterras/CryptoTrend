package br.com.terras.app.coins.detail.network

import br.com.terras.app.coinbase.di.CoinbaseProductsUrl
import br.com.terras.app.coinbase.di.CoinbaseWsUrl
import br.com.terras.app.coinbase.products.CoinbaseProductsService
import br.com.terras.app.coinbase.products.NoOpCoinbaseProductsService
import br.com.terras.app.coinbase.ws.AdvancedTradeWsEnvelope
import br.com.terras.app.coinbase.ws.AdvancedTradeWsProtocol
import br.com.terras.app.cryptotrend.data.coinbase.BuildConfig as CoinbaseBuildConfig
import br.com.terras.app.network.di.DefaultHttpClient
import br.com.terras.app.network.di.WebSocketHttpClient
import io.ktor.client.HttpClient
import io.ktor.client.plugins.websocket.webSocket
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.websocket.Frame
import io.ktor.websocket.readText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs
import kotlin.math.min

enum class TradeTapeFilter {
    ALL,
    WHALES
}

data class MarketTradeItem(
    val tradeId: String,
    val productId: String,
    val priceUsd: Double,
    val size: Double,
    val notionalUsd: Double,
    val isBuy: Boolean,
    val timestampMillis: Long,
    val isWhalePrint: Boolean
)

data class CvdTimeBucket(
    val bucketStartMillis: Long,
    val bucketEndMillis: Long,
    val deltaUsd: Double,
    val cumulativeCvdUsd: Double,
    val buyVolumeUsd: Double,
    val sellVolumeUsd: Double,
    val tradeCount: Int
)

data class TradeSweepBurst(
    val isBuy: Boolean,
    val tradeCount: Int,
    val totalNotionalUsd: Double
)

data class LiveTradeFlowSnapshot(
    val isConnected: Boolean = false,
    val isLoading: Boolean = false,
    val isUnavailable: Boolean = false,
    val whaleThresholdUsd: Double = MarketTradeFlowAggregator.MAJOR_WHALE_THRESHOLD_USD,
    val buyVolumeUsd: Double = 0.0,
    val sellVolumeUsd: Double = 0.0,
    val cvdUsd: Double = 0.0,
    val buyPressureRatio: Float = 0.5f,
    val whaleBuyCount: Int = 0,
    val whaleSellCount: Int = 0,
    val whaleBuyVolumeUsd: Double = 0.0,
    val whaleSellVolumeUsd: Double = 0.0,
    val retailBuyVolumeUsd: Double = 0.0,
    val retailSellVolumeUsd: Double = 0.0,
    val whaleCvdUsd: Double = 0.0,
    val retailCvdUsd: Double = 0.0,
    val tradesPerMinute: Int = 0,
    val activeSweep: TradeSweepBurst? = null,
    val cvdTimeline: List<CvdTimeBucket> = emptyList(),
    val totalTradesInWindow: Int = 0,
    val recentTrades: List<MarketTradeItem> = emptyList()
) {
    companion object {
        val EMPTY = LiveTradeFlowSnapshot()
    }
}

sealed interface MarketTradesStreamEvent {
    data class Snapshot(val data: LiveTradeFlowSnapshot) : MarketTradesStreamEvent
    data object Unavailable : MarketTradesStreamEvent
}

interface CoinbaseMarketTradesService {
    suspend fun isPairAvailable(coinSymbol: String): Boolean = true
    fun observeMarketTrades(coinSymbol: String): Flow<MarketTradesStreamEvent>
}

object NoOpCoinbaseMarketTradesService : CoinbaseMarketTradesService {
    override suspend fun isPairAvailable(coinSymbol: String): Boolean = false
    override fun observeMarketTrades(coinSymbol: String): Flow<MarketTradesStreamEvent> = emptyFlow()
}

internal sealed interface MarketTradesFrameOutcome {
    data class TradesIngested(val count: Int) : MarketTradesFrameOutcome
    data class Rejected(val reason: String) : MarketTradesFrameOutcome
    data object Ignored : MarketTradesFrameOutcome
}

private class MarketTradesRejectedException(message: String) : RuntimeException(message)
private class MarketTradesTransientErrorException(message: String) : RuntimeException(message)

internal class MarketTradeFlowAggregator(
    private val coinSymbol: String,
    private val maxRecentTrades: Int = DEFAULT_MAX_RECENT_TRADES,
    private val windowMillis: Long = DEFAULT_CVD_WINDOW_MS,
    private val maxWindowEntries: Int = DEFAULT_MAX_WINDOW_ENTRIES,
    private val nowProvider: () -> Long = { System.currentTimeMillis() }
) {
    val whaleThresholdUsd: Double = whaleThresholdUsdForSymbol(coinSymbol)

    private data class WindowEntry(
        val notionalUsd: Double,
        val isBuy: Boolean,
        val isWhalePrint: Boolean,
        val timestampMillis: Long
    )

    private val recentTrades = ArrayDeque<MarketTradeItem>()
    private val windowEntries = ArrayDeque<WindowEntry>()
    private val seenTradeIds = LinkedHashSet<String>()

    private var buyVolumeUsd: Double = 0.0
    private var sellVolumeUsd: Double = 0.0
    private var whaleBuyVolumeUsd: Double = 0.0
    private var whaleSellVolumeUsd: Double = 0.0
    private var retailBuyVolumeUsd: Double = 0.0
    private var retailSellVolumeUsd: Double = 0.0
    private var whaleBuyCount: Int = 0
    private var whaleSellCount: Int = 0
    private var serverClockOffsetMs: Long? = null

    /**
     * Calibrates the offset between the local device/emulator clock and Coinbase's UTC server
     * clock so sliding CVD windows and trades-per-minute remain accurate even if the device clock
     * is skewed by minutes, hours, or months.
     */
    fun updateServerClock(serverNowMillis: Long) {
        if (serverNowMillis <= 0L) return
        val diff = nowProvider() - serverNowMillis
        serverClockOffsetMs = if (abs(diff) > CLOCK_SKEW_SNAP_THRESHOLD_MS) diff else 0L
    }

    private fun effectiveNowMillis(): Long = nowProvider() - (serverClockOffsetMs ?: 0L)

    fun ingestTrades(
        rawTrades: List<ParsedRawTrade>,
        serverNowMillis: Long? = null
    ): Int {
        if (rawTrades.isEmpty()) return 0

        if (serverNowMillis != null && serverNowMillis > 0L) {
            updateServerClock(serverNowMillis)
        } else {
            val maxTradeTs = rawTrades.maxOf { it.timestampMillis }
            val localNow = nowProvider()
            val existingOffset = serverClockOffsetMs
            if (existingOffset == null) {
                if (maxTradeTs > localNow + FALLBACK_FUTURE_SKEW_MS ||
                    localNow - maxTradeTs > FALLBACK_PAST_SKEW_MS
                ) {
                    serverClockOffsetMs = localNow - maxTradeTs
                }
            } else if (existingOffset != 0L) {
                val currentEffectiveNow = localNow - existingOffset
                if (maxTradeTs > currentEffectiveNow + CLOCK_SKEW_SNAP_THRESHOLD_MS) {
                    serverClockOffsetMs = localNow - maxTradeTs
                }
            }
        }

        val now = effectiveNowMillis()
        pruneExpiredWindow(now)

        // Sort chronologically ascending so newest trade ends up at the head of recentTrades
        val ordered = if (rawTrades.size > 1) {
            rawTrades.sortedBy { it.timestampMillis }
        } else {
            rawTrades
        }

        var ingested = 0
        for (raw in ordered) {
            if (raw.tradeId.isNotBlank() && !seenTradeIds.add(raw.tradeId)) {
                continue
            }
            if (seenTradeIds.size > MAX_SEEN_IDS) {
                val oldestId = seenTradeIds.iterator().next()
                seenTradeIds.remove(oldestId)
            }

            val notionalUsd = raw.priceUsd * raw.size
            if (!notionalUsd.isFinite() || notionalUsd <= 0.0) continue

            val isWhale = notionalUsd >= whaleThresholdUsd
            val item = MarketTradeItem(
                tradeId = raw.tradeId,
                productId = raw.productId,
                priceUsd = raw.priceUsd,
                size = raw.size,
                notionalUsd = notionalUsd,
                isBuy = raw.isBuy,
                timestampMillis = raw.timestampMillis,
                isWhalePrint = isWhale
            )

            insertRecentTrade(item)

            if (now - raw.timestampMillis <= windowMillis) {
                addWindowEntry(
                    WindowEntry(
                        notionalUsd = notionalUsd,
                        isBuy = raw.isBuy,
                        isWhalePrint = isWhale,
                        timestampMillis = raw.timestampMillis
                    )
                )
            }
            ingested++
        }

        return ingested
    }

    fun tradeCountInWindow(): Int = windowEntries.size

    fun buildSnapshot(
        isConnected: Boolean
    ): LiveTradeFlowSnapshot {
        val now = effectiveNowMillis()
        pruneExpiredWindow(now)

        val totalVolume = buyVolumeUsd + sellVolumeUsd
        val buyPressureRatio = if (totalVolume > 0.0) {
            (buyVolumeUsd / totalVolume).toFloat().coerceIn(0f, 1f)
        } else {
            0.5f
        }
        val cvdUsd = buyVolumeUsd - sellVolumeUsd
        val whaleCvdUsd = whaleBuyVolumeUsd - whaleSellVolumeUsd
        val retailCvdUsd = retailBuyVolumeUsd - retailSellVolumeUsd

        val oneMinuteCutoff = now - 60_000L
        var tradesLastMinute = 0
        for (entry in windowEntries) {
            if (entry.timestampMillis >= oneMinuteCutoff) {
                tradesLastMinute++
            }
        }

        val cvdTimeline = buildCvdTimeline()
        val activeSweep = detectActiveSweep()

        return LiveTradeFlowSnapshot(
            isConnected = isConnected,
            isLoading = false,
            isUnavailable = false,
            whaleThresholdUsd = whaleThresholdUsd,
            buyVolumeUsd = buyVolumeUsd,
            sellVolumeUsd = sellVolumeUsd,
            cvdUsd = cvdUsd,
            buyPressureRatio = buyPressureRatio,
            whaleBuyCount = whaleBuyCount,
            whaleSellCount = whaleSellCount,
            whaleBuyVolumeUsd = whaleBuyVolumeUsd,
            whaleSellVolumeUsd = whaleSellVolumeUsd,
            retailBuyVolumeUsd = retailBuyVolumeUsd,
            retailSellVolumeUsd = retailSellVolumeUsd,
            whaleCvdUsd = whaleCvdUsd,
            retailCvdUsd = retailCvdUsd,
            tradesPerMinute = tradesLastMinute,
            activeSweep = activeSweep,
            cvdTimeline = cvdTimeline,
            totalTradesInWindow = windowEntries.size,
            recentTrades = recentTrades.toList()
        )
    }

    private fun buildCvdTimeline(): List<CvdTimeBucket> {
        if (windowEntries.isEmpty()) return emptyList()
        val entries = windowEntries.sortedBy { it.timestampMillis }
        val minTs = entries.first().timestampMillis
        val maxTs = entries.last().timestampMillis
        val spanMs = (maxTs - minTs).coerceAtLeast(1L)
        val bucketCount = min(CVD_TIMELINE_MAX_BUCKETS, entries.size.coerceAtLeast(1))

        if (bucketCount == 1 || spanMs < CVD_MIN_SPAN_FOR_BUCKETS_MS) {
            // Single aggregate or ultra-short burst: split sequentially so initial ticks still form a trajectory
            val sliceCount = min(CVD_TIMELINE_MAX_BUCKETS, entries.size)
            val buckets = ArrayList<CvdTimeBucket>(sliceCount)
            var runningCvd = 0.0
            val chunkSize = ((entries.size + sliceCount - 1) / sliceCount).coerceAtLeast(1)
            var idx = 0
            while (idx < entries.size) {
                val end = min(idx + chunkSize, entries.size)
                var buyVol = 0.0
                var sellVol = 0.0
                for (j in idx until end) {
                    val e = entries[j]
                    if (e.isBuy) buyVol += e.notionalUsd else sellVol += e.notionalUsd
                }
                val delta = buyVol - sellVol
                runningCvd += delta
                buckets.add(
                    CvdTimeBucket(
                        bucketStartMillis = entries[idx].timestampMillis,
                        bucketEndMillis = entries[end - 1].timestampMillis,
                        deltaUsd = delta,
                        cumulativeCvdUsd = runningCvd,
                        buyVolumeUsd = buyVol,
                        sellVolumeUsd = sellVol,
                        tradeCount = end - idx
                    )
                )
                idx = end
            }
            return buckets
        }

        val bucketWidthMs = ((spanMs + bucketCount - 1) / bucketCount).coerceAtLeast(1L)
        val buyBins = DoubleArray(bucketCount)
        val sellBins = DoubleArray(bucketCount)
        val countBins = IntArray(bucketCount)

        for (entry in entries) {
            val rawIdx = ((entry.timestampMillis - minTs) / bucketWidthMs).toInt()
            val binIdx = rawIdx.coerceIn(0, bucketCount - 1)
            if (entry.isBuy) {
                buyBins[binIdx] += entry.notionalUsd
            } else {
                sellBins[binIdx] += entry.notionalUsd
            }
            countBins[binIdx]++
        }

        val buckets = ArrayList<CvdTimeBucket>(bucketCount)
        var runningCvd = 0.0
        for (i in 0 until bucketCount) {
            val delta = buyBins[i] - sellBins[i]
            runningCvd += delta
            val start = minTs + i * bucketWidthMs
            val end = if (i == bucketCount - 1) maxTs else (start + bucketWidthMs - 1L)
            buckets.add(
                CvdTimeBucket(
                    bucketStartMillis = start,
                    bucketEndMillis = end,
                    deltaUsd = delta,
                    cumulativeCvdUsd = runningCvd,
                    buyVolumeUsd = buyBins[i],
                    sellVolumeUsd = sellBins[i],
                    tradeCount = countBins[i]
                )
            )
        }
        return buckets
    }

    private fun detectActiveSweep(): TradeSweepBurst? {
        if (recentTrades.size < MIN_SWEEP_TRADES) return null
        val first = recentTrades.first()
        var count = 1
        var totalUsd = first.notionalUsd
        var prevTs = first.timestampMillis

        val iter = recentTrades.iterator()
        iter.next() // skip first
        while (iter.hasNext()) {
            val next = iter.next()
            if (next.isBuy != first.isBuy) break
            val gapMs = prevTs - next.timestampMillis
            if (gapMs > SWEEP_MAX_GAP_MS) break
            count++
            totalUsd += next.notionalUsd
            prevTs = next.timestampMillis
        }

        return if (count >= MIN_SWEEP_TRADES) {
            TradeSweepBurst(
                isBuy = first.isBuy,
                tradeCount = count,
                totalNotionalUsd = totalUsd
            )
        } else {
            null
        }
    }

    private fun insertRecentTrade(item: MarketTradeItem) {
        if (recentTrades.isEmpty() || item.timestampMillis >= recentTrades.first().timestampMillis) {
            recentTrades.addFirst(item)
        } else {
            var insertIdx = recentTrades.size
            for (i in recentTrades.indices) {
                if (item.timestampMillis >= recentTrades[i].timestampMillis) {
                    insertIdx = i
                    break
                }
            }
            recentTrades.add(insertIdx, item)
        }
        while (recentTrades.size > maxRecentTrades) {
            recentTrades.removeLast()
        }
    }

    private fun addWindowEntry(entry: WindowEntry) {
        if (windowEntries.isEmpty() || entry.timestampMillis >= windowEntries.last().timestampMillis) {
            windowEntries.addLast(entry)
        } else {
            var insertIdx = 0
            for (i in windowEntries.lastIndex downTo 0) {
                if (windowEntries[i].timestampMillis <= entry.timestampMillis) {
                    insertIdx = i + 1
                    break
                }
            }
            windowEntries.add(insertIdx, entry)
        }
        if (entry.isBuy) {
            buyVolumeUsd += entry.notionalUsd
            if (entry.isWhalePrint) {
                whaleBuyCount++
                whaleBuyVolumeUsd += entry.notionalUsd
            } else {
                retailBuyVolumeUsd += entry.notionalUsd
            }
        } else {
            sellVolumeUsd += entry.notionalUsd
            if (entry.isWhalePrint) {
                whaleSellCount++
                whaleSellVolumeUsd += entry.notionalUsd
            } else {
                retailSellVolumeUsd += entry.notionalUsd
            }
        }
        while (windowEntries.size > maxWindowEntries) {
            removeOldestWindowEntry()
        }
    }

    private fun pruneExpiredWindow(nowMillis: Long) {
        val cutoff = nowMillis - windowMillis
        while (windowEntries.isNotEmpty() && windowEntries.first().timestampMillis < cutoff) {
            removeOldestWindowEntry()
        }
    }

    private fun removeOldestWindowEntry() {
        val removed = windowEntries.removeFirstOrNull() ?: return
        if (removed.isBuy) {
            buyVolumeUsd = (buyVolumeUsd - removed.notionalUsd).coerceAtLeast(0.0)
            if (removed.isWhalePrint) {
                whaleBuyCount = (whaleBuyCount - 1).coerceAtLeast(0)
                whaleBuyVolumeUsd = (whaleBuyVolumeUsd - removed.notionalUsd).coerceAtLeast(0.0)
            } else {
                retailBuyVolumeUsd = (retailBuyVolumeUsd - removed.notionalUsd).coerceAtLeast(0.0)
            }
        } else {
            sellVolumeUsd = (sellVolumeUsd - removed.notionalUsd).coerceAtLeast(0.0)
            if (removed.isWhalePrint) {
                whaleSellCount = (whaleSellCount - 1).coerceAtLeast(0)
                whaleSellVolumeUsd = (whaleSellVolumeUsd - removed.notionalUsd).coerceAtLeast(0.0)
            } else {
                retailSellVolumeUsd = (retailSellVolumeUsd - removed.notionalUsd).coerceAtLeast(0.0)
            }
        }
    }

    companion object {
        const val MAJOR_WHALE_THRESHOLD_USD = 25_000.0
        const val ALTCOIN_WHALE_THRESHOLD_USD = 5_000.0
        const val DEFAULT_MAX_RECENT_TRADES = 150
        const val DEFAULT_CVD_WINDOW_MS = 10 * 60_000L
        const val DEFAULT_MAX_WINDOW_ENTRIES = 5_000
        private const val MAX_SEEN_IDS = 1_500
        private const val CVD_TIMELINE_MAX_BUCKETS = 16
        private const val CVD_MIN_SPAN_FOR_BUCKETS_MS = 4_000L
        private const val MIN_SWEEP_TRADES = 3
        private const val SWEEP_MAX_GAP_MS = 3_000L
        private const val CLOCK_SKEW_SNAP_THRESHOLD_MS = 5_000L
        private const val FALLBACK_FUTURE_SKEW_MS = 60_000L
        private const val FALLBACK_PAST_SKEW_MS = 30 * 60_000L

        private val MAJOR_SYMBOLS = setOf("BTC", "ETH")

        fun whaleThresholdUsdForSymbol(coinSymbol: String): Double {
            val normalized = coinSymbol.trim().uppercase(Locale.US)
            return if (normalized in MAJOR_SYMBOLS) {
                MAJOR_WHALE_THRESHOLD_USD
            } else {
                ALTCOIN_WHALE_THRESHOLD_USD
            }
        }
    }
}

internal data class ParsedRawTrade(
    val tradeId: String,
    val productId: String,
    val priceUsd: Double,
    val size: Double,
    val isBuy: Boolean,
    val timestampMillis: Long
)

@Singleton
class CoinbaseMarketTradesServiceImpl @Inject constructor(
    @WebSocketHttpClient private val wsClient: HttpClient,
    private val json: Json,
    private val productsService: CoinbaseProductsService = NoOpCoinbaseProductsService,
    @CoinbaseWsUrl private val coinbaseWsUrl: String = CoinbaseBuildConfig.BASE_WS_URL,
    @DefaultHttpClient private val restClient: HttpClient? = null,
    @CoinbaseProductsUrl private val productsUrl: String = CoinbaseBuildConfig.BASE_REST_PRODUCTS_URL
) : CoinbaseMarketTradesService {

    override suspend fun isPairAvailable(coinSymbol: String): Boolean {
        val cleanSymbol = coinSymbol.trim().uppercase(Locale.US)
        if (cleanSymbol.isEmpty()) return false
        return productsService.isUsdPairAvailable(cleanSymbol)
    }

    override fun observeMarketTrades(coinSymbol: String): Flow<MarketTradesStreamEvent> = channelFlow {
        val cleanSymbol = coinSymbol.trim().uppercase(Locale.US)
        if (cleanSymbol.isEmpty() || !productsService.isUsdPairAvailable(cleanSymbol)) {
            send(MarketTradesStreamEvent.Unavailable)
            return@channelFlow
        }

        val productId = "$cleanSymbol-USD"
        val stateMutex = Mutex()
        val aggregator = MarketTradeFlowAggregator(coinSymbol = cleanSymbol)
        var dirty = false
        var connected = false
        var isWsLive = false
        var isRestHealthy = false
        var hasEverEmittedData = false

        val emitterJob = launch {
            while (isActive) {
                delay(UI_EMIT_THROTTLE_MS)
                val snapshot = stateMutex.withLock {
                    if (!dirty) return@withLock null
                    dirty = false
                    hasEverEmittedData = true
                    aggregator.buildSnapshot(isConnected = connected || isRestHealthy)
                }
                if (snapshot != null) {
                    send(MarketTradesStreamEvent.Snapshot(snapshot))
                }
            }
        }

        // Fast REST trade history seed & fallback while WebSocket is connecting or reconnecting.
        // Automatically pauses REST polling whenever the live WebSocket trade stream is active.
        val restFallbackJob = if (restClient != null) {
            launch {
                while (isActive) {
                    val wsActive = stateMutex.withLock { isWsLive }
                    if (!wsActive) {
                        val restResult = fetchRestTrades(productId)
                        if (restResult != null) {
                            val immediate = stateMutex.withLock {
                                if (restResult.serverNowMillis != null) {
                                    aggregator.updateServerClock(restResult.serverNowMillis)
                                }
                                val count = aggregator.ingestTrades(
                                    rawTrades = restResult.trades,
                                    serverNowMillis = restResult.serverNowMillis
                                )
                                isRestHealthy = true
                                if (!hasEverEmittedData && aggregator.tradeCountInWindow() > 0) {
                                    hasEverEmittedData = true
                                    dirty = false
                                    aggregator.buildSnapshot(isConnected = true)
                                } else {
                                    if (count > 0 || hasEverEmittedData) {
                                        dirty = true
                                    }
                                    null
                                }
                            }
                            if (immediate != null) {
                                send(MarketTradesStreamEvent.Snapshot(immediate))
                            }
                        } else {
                            stateMutex.withLock {
                                if (isRestHealthy) {
                                    isRestHealthy = false
                                    if (hasEverEmittedData && !connected) {
                                        dirty = true
                                    }
                                }
                            }
                        }
                    }
                    delay(REST_FALLBACK_POLL_MS)
                }
            }
        } else {
            null
        }

        var attempt = 0
        try {
            while (currentCoroutineContext().isActive) {
                try {
                    wsClient.webSocket(urlString = coinbaseWsUrl) {
                        send(Frame.Text(buildSubscribeFrame(productId)))
                        send(Frame.Text(AdvancedTradeWsProtocol.buildHeartbeatsSubscribeFrame()))
                        attempt = 0

                        stateMutex.withLock {
                            connected = true
                            if (hasEverEmittedData || aggregator.tradeCountInWindow() > 0) {
                                dirty = true
                            }
                        }

                        for (frame in incoming) {
                            val rawText = (frame as? Frame.Text)?.readText() ?: continue
                            when (val outcome = processRawFrame(
                                rawText = rawText,
                                productId = productId,
                                aggregator = aggregator,
                                mutex = stateMutex
                            )) {
                                is MarketTradesFrameOutcome.TradesIngested -> {
                                    if (outcome.count > 0) {
                                        val immediate = stateMutex.withLock {
                                            isWsLive = true
                                            if (!hasEverEmittedData && aggregator.tradeCountInWindow() > 0) {
                                                hasEverEmittedData = true
                                                dirty = false
                                                aggregator.buildSnapshot(isConnected = true)
                                            } else {
                                                dirty = true
                                                null
                                            }
                                        }
                                        if (immediate != null) {
                                            send(MarketTradesStreamEvent.Snapshot(immediate))
                                        }
                                    }
                                }
                                is MarketTradesFrameOutcome.Rejected -> {
                                    when {
                                        isHeartbeatsError(outcome.reason) -> Unit
                                        isPermanentProductError(outcome.reason) ->
                                            throw MarketTradesRejectedException(outcome.reason)
                                        else ->
                                            throw MarketTradesTransientErrorException(outcome.reason)
                                    }
                                }
                                MarketTradesFrameOutcome.Ignored -> Unit
                            }
                        }
                    }
                    stateMutex.withLock {
                        connected = false
                        isWsLive = false
                        if (hasEverEmittedData) {
                            dirty = true
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: MarketTradesRejectedException) {
                    send(MarketTradesStreamEvent.Unavailable)
                    return@channelFlow
                } catch (_: MarketTradesTransientErrorException) {
                    stateMutex.withLock {
                        connected = false
                        isWsLive = false
                        if (hasEverEmittedData) {
                            dirty = true
                        }
                    }
                } catch (_: Throwable) {
                    stateMutex.withLock {
                        connected = false
                        isWsLive = false
                        if (hasEverEmittedData) {
                            dirty = true
                        }
                    }
                }

                attempt++
                val backoffMs = min(
                    INITIAL_RECONNECT_DELAY_MS * (1L shl min(attempt, 4)),
                    MAX_RECONNECT_DELAY_MS
                )
                delay(backoffMs)
            }
        } finally {
            restFallbackJob?.cancel()
            emitterJob.cancel()
        }
    }.flowOn(Dispatchers.Default)

    private data class RestTradesBatch(
        val trades: List<ParsedRawTrade>,
        val serverNowMillis: Long?
    )

    private suspend fun fetchRestTrades(productId: String): RestTradesBatch? {
        val client = restClient ?: return null
        // 1. Primary: Coinbase Advanced Trade public market trades (exact same taker side & trade_id format as WS)
        fetchAdvancedTradeRestTrades(client, productId)?.let { return it }
        // 2. Fallback: Coinbase Exchange public trades endpoint (maker side -> inverted to taker side)
        return fetchExchangeRestTrades(client, productId)
    }

    private suspend fun fetchAdvancedTradeRestTrades(
        client: HttpClient,
        productId: String
    ): RestTradesBatch? {
        return try {
            val response = client.get("$ADVANCED_TRADE_TICKER_BASE_URL/$productId/ticker?limit=$REST_TRADES_LIMIT")
            if (response.status.value !in 200..299) return null
            val serverNowMillis = parseHttpDateMillis(response.headers[HttpHeaders.Date])
            val body = response.bodyAsText()
            val trades = parseAdvancedTradeRestTickerJson(
                rawBody = body,
                expectedProductId = productId,
                fallbackTimestampMillis = serverNowMillis ?: System.currentTimeMillis()
            )
            if (trades.isEmpty()) null else RestTradesBatch(trades, serverNowMillis)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            null
        }
    }

    private suspend fun fetchExchangeRestTrades(
        client: HttpClient,
        productId: String
    ): RestTradesBatch? {
        val cleanBase = productsUrl.trimEnd('/')
        return try {
            val response = client.get("$cleanBase/$productId/trades?limit=$REST_TRADES_LIMIT")
            if (response.status.value !in 200..299) return null
            val serverNowMillis = parseHttpDateMillis(response.headers[HttpHeaders.Date])
            val body = response.bodyAsText()
            val trades = parseExchangeRestTradesJson(
                rawBody = body,
                expectedProductId = productId,
                fallbackTimestampMillis = serverNowMillis ?: System.currentTimeMillis()
            )
            if (trades.isEmpty()) null else RestTradesBatch(trades, serverNowMillis)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            null
        }
    }

    internal fun parseAdvancedTradeRestTickerJson(
        rawBody: String,
        expectedProductId: String,
        fallbackTimestampMillis: Long
    ): List<ParsedRawTrade> {
        val root = runCatching { json.parseToJsonElement(rawBody).jsonObject }.getOrNull()
            ?: return emptyList()
        val tradesArray = root["trades"] as? JsonArray ?: return emptyList()
        return parseTradesJsonArray(
            tradesArray = tradesArray,
            expectedProductId = expectedProductId,
            fallbackTimestampMillis = fallbackTimestampMillis,
            invertMakerSide = false
        )
    }

    internal fun parseExchangeRestTradesJson(
        rawBody: String,
        expectedProductId: String,
        fallbackTimestampMillis: Long
    ): List<ParsedRawTrade> {
        val tradesArray = runCatching { json.parseToJsonElement(rawBody).jsonArray }.getOrNull()
            ?: return emptyList()
        return parseTradesJsonArray(
            tradesArray = tradesArray,
            expectedProductId = expectedProductId,
            fallbackTimestampMillis = fallbackTimestampMillis,
            invertMakerSide = true
        )
    }

    internal suspend fun processRawFrame(
        rawText: String,
        productId: String,
        aggregator: MarketTradeFlowAggregator,
        mutex: Mutex
    ): MarketTradesFrameOutcome {
        val envelope = AdvancedTradeWsProtocol.parseEnvelope(rawText, json)
            ?: return MarketTradesFrameOutcome.Ignored

        return when (envelope) {
            is AdvancedTradeWsEnvelope.Error -> MarketTradesFrameOutcome.Rejected(envelope.message)
            is AdvancedTradeWsEnvelope.ChannelMessage -> {
                val envelopeTimestamp = envelope.timestampMillis
                if (envelopeTimestamp != null) {
                    mutex.withLock {
                        aggregator.updateServerClock(envelopeTimestamp)
                    }
                }
                if (envelope.channel != AdvancedTradeWsProtocol.CHANNEL_MARKET_TRADES) {
                    return MarketTradesFrameOutcome.Ignored
                }
                val parsed = parseMarketTradesEvents(
                    events = envelope.events,
                    expectedProductId = productId,
                    fallbackTimestampMillis = envelopeTimestamp ?: System.currentTimeMillis()
                )
                if (parsed.isEmpty()) {
                    return MarketTradesFrameOutcome.Ignored
                }
                val count = mutex.withLock {
                    aggregator.ingestTrades(
                        rawTrades = parsed,
                        serverNowMillis = envelopeTimestamp
                    )
                }
                MarketTradesFrameOutcome.TradesIngested(count)
            }
        }
    }

    internal fun parseMarketTradesEvents(
        events: JsonArray,
        expectedProductId: String,
        fallbackTimestampMillis: Long
    ): List<ParsedRawTrade> {
        if (events.isEmpty()) return emptyList()
        val result = ArrayList<ParsedRawTrade>()
        for (eventElement in events) {
            val eventObj = runCatching { eventElement.jsonObject }.getOrNull() ?: continue
            val tradesArray = eventObj["trades"] as? JsonArray ?: continue
            result.addAll(
                parseTradesJsonArray(
                    tradesArray = tradesArray,
                    expectedProductId = expectedProductId,
                    fallbackTimestampMillis = fallbackTimestampMillis,
                    invertMakerSide = false
                )
            )
        }
        return result
    }

    private fun parseTradesJsonArray(
        tradesArray: JsonArray,
        expectedProductId: String,
        fallbackTimestampMillis: Long,
        invertMakerSide: Boolean
    ): List<ParsedRawTrade> {
        if (tradesArray.isEmpty()) return emptyList()
        val result = ArrayList<ParsedRawTrade>(tradesArray.size)
        for (tradeElement in tradesArray) {
            val tradeObj = runCatching { tradeElement.jsonObject }.getOrNull() ?: continue
            val tradeProductId = AdvancedTradeWsProtocol.parseString(tradeObj, "product_id")
            if (!tradeProductId.isNullOrBlank() && !tradeProductId.equals(expectedProductId, ignoreCase = true)) {
                continue
            }
            val priceUsd = AdvancedTradeWsProtocol.parsePositiveDouble(tradeObj, "price") ?: continue
            val size = AdvancedTradeWsProtocol.parsePositiveDouble(tradeObj, "size") ?: continue
            val sideRaw = AdvancedTradeWsProtocol.parseString(tradeObj, "side")?.uppercase(Locale.US)
                ?: continue
            val rawIsBuy = when (sideRaw) {
                "BUY" -> true
                "SELL" -> false
                else -> continue
            }
            val isBuy = if (invertMakerSide) !rawIsBuy else rawIsBuy
            val tradeId = AdvancedTradeWsProtocol.parseString(tradeObj, "trade_id")
                ?: AdvancedTradeWsProtocol.parseLong(tradeObj, "trade_id")?.toString()
                ?: ""
            val timestampMillis = AdvancedTradeWsProtocol.parseIsoTimestampMillis(
                iso = AdvancedTradeWsProtocol.parseString(tradeObj, "time"),
                fallbackMillis = fallbackTimestampMillis
            )
            result.add(
                ParsedRawTrade(
                    tradeId = tradeId,
                    productId = tradeProductId ?: expectedProductId,
                    priceUsd = priceUsd,
                    size = size,
                    isBuy = isBuy,
                    timestampMillis = timestampMillis
                )
            )
        }
        return result
    }

    companion object {
        private const val UI_EMIT_THROTTLE_MS = 350L
        private const val REST_FALLBACK_POLL_MS = 4_000L
        private const val REST_TRADES_LIMIT = 100
        private const val INITIAL_RECONNECT_DELAY_MS = 1_500L
        private const val MAX_RECONNECT_DELAY_MS = 30_000L
        private const val ADVANCED_TRADE_TICKER_BASE_URL =
            "https://api.coinbase.com/api/v3/brokerage/market/products"

        internal fun parseHttpDateMillis(dateHeader: String?): Long? {
            if (dateHeader.isNullOrBlank()) return null
            return runCatching {
                ZonedDateTime.parse(dateHeader.trim(), DateTimeFormatter.RFC_1123_DATE_TIME)
                    .toInstant()
                    .toEpochMilli()
            }.getOrNull()
        }

        internal fun isPermanentProductError(message: String): Boolean =
            message.contains("valid product", ignoreCase = true) ||
                message.contains("invalid product", ignoreCase = true) ||
                message.contains("not found", ignoreCase = true)

        internal fun isHeartbeatsError(message: String): Boolean =
            message.contains("heartbeat", ignoreCase = true)

        internal fun buildSubscribeFrame(productId: String): String =
            AdvancedTradeWsProtocol.buildSubscribeFrame(
                channel = AdvancedTradeWsProtocol.CHANNEL_MARKET_TRADES,
                productIds = listOf(productId)
            )
    }
}
