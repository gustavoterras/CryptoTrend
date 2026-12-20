package br.com.terras.app.market.hub

import br.com.terras.app.common.onchain.ExchangeFlowSummary
import br.com.terras.app.common.onchain.WhaleFlowCalculator
import br.com.terras.app.market.analysis.ConfluenceTimelineTracker
import br.com.terras.app.market.analysis.TradingConfluenceInput
import br.com.terras.app.market.analysis.TradingHorizon
import br.com.terras.app.market.analysis.WhaleOrderBookAnalyzer
import br.com.terras.app.market.model.MarketCandlePoint
import br.com.terras.app.market.model.MarketCoinMetadata
import br.com.terras.app.market.model.MarketCoinStreamState
import br.com.terras.app.market.model.MarketCoinTarget
import br.com.terras.app.market.model.MarketStreamConnectionStatus
import br.com.terras.app.market.network.CoinWebSocketService
import br.com.terras.app.market.network.CoinbaseHistoricalCandlesService
import br.com.terras.app.market.network.CoinbaseHistoricalCandlesServiceImpl
import br.com.terras.app.market.network.CoinbaseMarketTradesService
import br.com.terras.app.market.network.CoinbaseOrderBookService
import br.com.terras.app.market.network.LiveCandleTick
import br.com.terras.app.market.network.LiveMarketStreamEvent
import br.com.terras.app.market.network.LiveTradeFlowSnapshot
import br.com.terras.app.market.network.MarketCoinMetadataService
import br.com.terras.app.market.network.MarketTradesStreamEvent
import br.com.terras.app.market.network.NoOpCoinWebSocketService
import br.com.terras.app.market.network.NoOpCoinbaseHistoricalCandlesService
import br.com.terras.app.market.network.NoOpCoinbaseMarketTradesService
import br.com.terras.app.market.network.NoOpCoinbaseOrderBookService
import br.com.terras.app.market.network.NoOpMarketCoinMetadataService
import br.com.terras.app.market.network.OrderBookStreamEvent
import br.com.terras.app.onchain.model.KnownWhaleRegistry
import br.com.terras.app.onchain.repository.NoOpWhaleActivityRepository
import br.com.terras.app.onchain.repository.WhaleActivityRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max
import kotlin.math.min

/**
 * Centralized, reference-counted market data & 5-pillar confluence hub.
 *
 * Multiple consumers (e.g., `DetailViewModel`, `SimBotMarketCoordinator`, alerts) can subscribe
 * to the same coin simultaneously while sharing a single set of upstream Coinbase WebSockets,
 * historical candle buffers, on-chain whale polling, and [ConfluenceTimelineTracker] state.
 *
 * When the last subscriber for a coin cancels, all upstream streams for that coin are cleanly
 * torn down so zero connections remain open when neither the UI nor the bot is monitoring it.
 */
interface MarketStreamHub {
    val activeMonitoredCoinIds: StateFlow<Set<String>>

    fun observeCoinStream(
        target: MarketCoinTarget,
        horizon: TradingHorizon = TradingHorizon.SHORT_TERM,
        includeFullPillars: Boolean = true
    ): Flow<MarketCoinStreamState>

    fun seedCoinMetadata(metadata: MarketCoinMetadata)

    fun seedChartCandles(coinId: String, candles: List<MarketCandlePoint>)

    fun getLatestState(coinId: String): MarketCoinStreamState?
}

object NoOpMarketStreamHub : MarketStreamHub {
    private val _active = MutableStateFlow<Set<String>>(emptySet())
    override val activeMonitoredCoinIds: StateFlow<Set<String>> = _active.asStateFlow()

    override fun observeCoinStream(
        target: MarketCoinTarget,
        horizon: TradingHorizon,
        includeFullPillars: Boolean
    ): Flow<MarketCoinStreamState> = emptyFlow()

    override fun seedCoinMetadata(metadata: MarketCoinMetadata) = Unit

    override fun seedChartCandles(coinId: String, candles: List<MarketCandlePoint>) = Unit

    override fun getLatestState(coinId: String): MarketCoinStreamState? = null
}

@Singleton
class MarketStreamHubImpl @Inject constructor(
    private val coinWebSocketService: CoinWebSocketService = NoOpCoinWebSocketService,
    private val orderBookService: CoinbaseOrderBookService = NoOpCoinbaseOrderBookService,
    private val marketTradesService: CoinbaseMarketTradesService = NoOpCoinbaseMarketTradesService,
    private val historicalCandlesService: CoinbaseHistoricalCandlesService = NoOpCoinbaseHistoricalCandlesService,
    private val metadataService: MarketCoinMetadataService = NoOpMarketCoinMetadataService,
    private val whaleActivityRepository: WhaleActivityRepository = NoOpWhaleActivityRepository
) : MarketStreamHub {

    internal var hubScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    internal var nowProvider: () -> Long = { System.currentTimeMillis() }
    internal var sessionTeardownGraceMs: Long = DEFAULT_TEARDOWN_GRACE_MS
    internal var whaleRefreshIntervalMs: Long = DEFAULT_WHALE_REFRESH_INTERVAL_MS
    internal var candleRefreshIntervalMs: Long = DEFAULT_CANDLE_REFRESH_INTERVAL_MS

    private val lock = Any()
    private val sessions = HashMap<String, SharedCoinSession>()
    private val seededMetadata = ConcurrentHashMap<String, MarketCoinMetadata>()
    private val seededCandles = ConcurrentHashMap<String, List<MarketCandlePoint>>()

    private val _activeMonitoredCoinIds = MutableStateFlow<Set<String>>(emptySet())
    override val activeMonitoredCoinIds: StateFlow<Set<String>> = _activeMonitoredCoinIds.asStateFlow()

    override fun seedCoinMetadata(metadata: MarketCoinMetadata) {
        val key = normalizeCoinId(metadata.coinId)
        if (key.isEmpty()) return
        val normalized = metadata.copy(
            coinId = key,
            symbol = metadata.symbol.trim().uppercase(Locale.US)
        )
        seededMetadata[key] = normalized
        metadataService.seedMetadata(normalized)
        synchronized(lock) {
            sessions[key]?.applyMetadata(normalized)
        }
    }

    override fun seedChartCandles(coinId: String, candles: List<MarketCandlePoint>) {
        val key = normalizeCoinId(coinId)
        if (key.isEmpty() || candles.isEmpty()) return
        val sorted = candles
            .filter { it.close.isFinite() && it.close > 0.0 && it.timestampMillis > 0L }
            .sortedBy { it.timestampMillis }
            .takeLast(MAX_CANDLES_RETAINED)
        if (!isFifteenMinuteCandleSeries(sorted)) return
        seededCandles[key] = sorted
        synchronized(lock) {
            sessions[key]?.applySeededCandles(sorted)
        }
    }

    override fun getLatestState(coinId: String): MarketCoinStreamState? {
        val key = normalizeCoinId(coinId)
        if (key.isEmpty()) return null
        return synchronized(lock) { sessions[key]?.state?.value }
    }

    override fun observeCoinStream(
        target: MarketCoinTarget,
        horizon: TradingHorizon,
        includeFullPillars: Boolean
    ): Flow<MarketCoinStreamState> = callbackFlow {
        val key = normalizeCoinId(target.coinId)
        if (key.isEmpty()) {
            close()
            return@callbackFlow
        }

        val session = acquireSession(
            coinId = key,
            target = target,
            horizon = horizon,
            includeFullPillars = includeFullPillars
        )

        val collectorJob = launch {
            session.state.collect { state ->
                trySend(state)
            }
        }

        awaitClose {
            collectorJob.cancel()
            releaseSession(coinId = key, includeFullPillars = includeFullPillars)
        }
    }

    private fun acquireSession(
        coinId: String,
        target: MarketCoinTarget,
        horizon: TradingHorizon,
        includeFullPillars: Boolean
    ): SharedCoinSession = synchronized(lock) {
        val existing = sessions[coinId]
        if (existing != null) {
            existing.cancelTeardown()
            existing.totalSubscribers++
            if (includeFullPillars) {
                existing.fullPillarSubscribers++
            }
            existing.updateTargetHints(target, horizon)
            if (includeFullPillars && existing.fullPillarSubscribers == 1) {
                existing.startFullPillarCollectors()
            }
            return@synchronized existing
        }

        val initialMeta = seededMetadata[coinId]
        val initialSymbol = target.symbol.trim().uppercase(Locale.US)
            .ifBlank { initialMeta?.symbol.orEmpty() }
        val initialName = target.name.trim().ifBlank { initialMeta?.name.orEmpty() }
        val initialImage = target.imageUrl.trim().ifBlank { initialMeta?.imageUrl.orEmpty() }
        val initialCandles = seededCandles[coinId].orEmpty()

        val created = SharedCoinSession(
            coinId = coinId,
            initialSymbol = initialSymbol,
            initialName = initialName,
            initialImage = initialImage,
            initialHorizon = horizon,
            initialMetadata = initialMeta,
            initialCandles = initialCandles
        )
        created.totalSubscribers = 1
        created.fullPillarSubscribers = if (includeFullPillars) 1 else 0
        sessions[coinId] = created
        publishActiveCoinsLocked()
        created.startCoreCollectors()
        if (includeFullPillars) {
            created.startFullPillarCollectors()
        }
        created
    }

    private fun releaseSession(coinId: String, includeFullPillars: Boolean) {
        synchronized(lock) {
            val session = sessions[coinId] ?: return
            session.totalSubscribers = (session.totalSubscribers - 1).coerceAtLeast(0)
            if (includeFullPillars) {
                session.fullPillarSubscribers = (session.fullPillarSubscribers - 1).coerceAtLeast(0)
                if (session.fullPillarSubscribers == 0) {
                    session.stopFullPillarCollectors()
                }
            }
            if (session.totalSubscribers == 0) {
                session.scheduleTeardown(sessionTeardownGraceMs) {
                    synchronized(lock) {
                        val current = sessions[coinId]
                        if (current === session && current.totalSubscribers == 0) {
                            current.stopAll()
                            sessions.remove(coinId)
                            publishActiveCoinsLocked()
                        }
                    }
                }
            }
        }
    }

    private fun publishActiveCoinsLocked() {
        _activeMonitoredCoinIds.value = sessions.keys.toSet()
    }

    private inner class SharedCoinSession(
        val coinId: String,
        initialSymbol: String,
        initialName: String,
        initialImage: String,
        initialHorizon: TradingHorizon,
        initialMetadata: MarketCoinMetadata?,
        initialCandles: List<MarketCandlePoint>
    ) {
        var totalSubscribers: Int = 0
        var fullPillarSubscribers: Int = 0

        private val sessionLock = Any()
        private val confluenceTracker = ConfluenceTimelineTracker()
        private val restBaseCandlesByTs = LinkedHashMap<Long, MarketCandlePoint>().apply {
            for (bar in initialCandles) {
                put(alignToConfluenceBucket(bar.timestampMillis), bar.copy(timestampMillis = alignToConfluenceBucket(bar.timestampMillis)))
            }
        }
        private val liveSubCandlesByStartTs = LinkedHashMap<Long, LiveCandleTick>()
        private val initialSpot = initialMetadata?.spotPriceUsd?.takeIf { it > 0.0 }
            ?: initialCandles.lastOrNull()?.close
            ?: 0.0

        val state = MutableStateFlow(
            MarketCoinStreamState(
                coinId = coinId,
                symbol = initialSymbol,
                name = initialName,
                imageUrl = initialImage,
                horizon = initialHorizon,
                spotPriceUsd = initialSpot,
                candles = initialCandles,
                isChartLoading = initialCandles.isEmpty(),
                metadata = initialMetadata
            )
        )

        private var bootstrapJob: Job? = null
        private var tickerWsJob: Job? = null
        private var candleRefreshJob: Job? = null
        private var orderBookJob: Job? = null
        private var marketTradesJob: Job? = null
        private var whaleJob: Job? = null
        private var teardownJob: Job? = null
        private var resolvedSymbol: String = initialSymbol

        fun cancelTeardown() {
            teardownJob?.cancel()
            teardownJob = null
        }

        fun scheduleTeardown(graceMs: Long, onTeardown: () -> Unit) {
            teardownJob?.cancel()
            if (graceMs <= 0L) {
                onTeardown()
                return
            }
            teardownJob = hubScope.launch {
                delay(graceMs)
                onTeardown()
            }
        }

        fun updateTargetHints(target: MarketCoinTarget, horizon: TradingHorizon) {
            val cleanSymbol = target.symbol.trim().uppercase(Locale.US)
            val cleanName = target.name.trim()
            val cleanImage = target.imageUrl.trim()
            var symbolJustResolved = false
            synchronized(sessionLock) {
                if (resolvedSymbol.isBlank() && cleanSymbol.isNotBlank()) {
                    resolvedSymbol = cleanSymbol
                    symbolJustResolved = true
                }
                state.update { prev ->
                    prev.copy(
                        symbol = prev.symbol.ifBlank { cleanSymbol },
                        name = prev.name.ifBlank { cleanName },
                        imageUrl = prev.imageUrl.ifBlank { cleanImage },
                        horizon = horizon
                    )
                }
                recomputeConfluenceLocked()
            }
            if (symbolJustResolved) {
                startSymbolDependentStreams(cleanSymbol)
            }
        }

        fun applyMetadata(metadata: MarketCoinMetadata) {
            var symbolJustResolved = false
            synchronized(sessionLock) {
                if (resolvedSymbol.isBlank() && metadata.symbol.isNotBlank()) {
                    resolvedSymbol = metadata.symbol
                    symbolJustResolved = true
                }
                state.update { prev ->
                    val nextSpot = if (prev.spotPriceUsd > 0.0) prev.spotPriceUsd else metadata.spotPriceUsd
                    prev.copy(
                        symbol = prev.symbol.ifBlank { metadata.symbol },
                        name = prev.name.ifBlank { metadata.name },
                        imageUrl = prev.imageUrl.ifBlank { metadata.imageUrl },
                        spotPriceUsd = nextSpot,
                        metadata = metadata
                    )
                }
                recomputeConfluenceLocked()
            }
            if (symbolJustResolved) {
                startSymbolDependentStreams(metadata.symbol)
            }
        }

        fun applySeededCandles(candles: List<MarketCandlePoint>) {
            if (!isFifteenMinuteCandleSeries(candles)) return
            synchronized(sessionLock) {
                mergeIntoRestBaseLocked(candles)
                val merged = buildMergedCandlesLocked()
                state.update { prev ->
                    val nextSpot = if (prev.spotPriceUsd > 0.0) {
                        prev.spotPriceUsd
                    } else {
                        merged.lastOrNull()?.close ?: 0.0
                    }
                    prev.copy(
                        candles = merged,
                        isChartLoading = false,
                        spotPriceUsd = nextSpot
                    )
                }
                recomputeConfluenceLocked()
            }
        }

        private fun mergeIntoRestBaseLocked(incoming: List<MarketCandlePoint>) {
            for (bar in incoming) {
                if (!bar.close.isFinite() || bar.close <= 0.0 || bar.timestampMillis <= 0L) continue
                val bucketTs = alignToConfluenceBucket(bar.timestampMillis)
                restBaseCandlesByTs[bucketTs] = bar.copy(timestampMillis = bucketTs)
            }
            if (restBaseCandlesByTs.size > MAX_CANDLES_RETAINED) {
                val sortedKeys = restBaseCandlesByTs.keys.sorted()
                val dropCount = sortedKeys.size - MAX_CANDLES_RETAINED
                for (i in 0 until dropCount) {
                    restBaseCandlesByTs.remove(sortedKeys[i])
                }
            }
        }

        private fun recordLiveSubCandlesLocked(ticks: List<LiveCandleTick>) {
            for (tick in ticks) {
                if (!tick.close.isFinite() || tick.close <= 0.0 || tick.startTimestampMillis <= 0L) continue
                val subTs = (tick.startTimestampMillis / FIVE_MIN_SUB_BUCKET_MS) * FIVE_MIN_SUB_BUCKET_MS
                liveSubCandlesByStartTs[subTs] = tick.copy(startTimestampMillis = subTs)
            }
            if (liveSubCandlesByStartTs.size > MAX_LIVE_SUB_CANDLES) {
                val sortedKeys = liveSubCandlesByStartTs.keys.sorted()
                val dropCount = sortedKeys.size - MAX_LIVE_SUB_CANDLES
                for (i in 0 until dropCount) {
                    liveSubCandlesByStartTs.remove(sortedKeys[i])
                }
            }
        }

        private fun buildMergedCandlesLocked(): List<MarketCandlePoint> {
            return mergeLiveSubCandles(
                restCandles = restBaseCandlesByTs.values.toList(),
                liveSubCandles = liveSubCandlesByStartTs.values.toList()
            )
        }

        fun startCoreCollectors() {
            if (resolvedSymbol.isNotBlank()) {
                startCoreSymbolStreams(resolvedSymbol)
            }
            bootstrapJob?.cancel()
            bootstrapJob = hubScope.launch {
                val loaded = metadataService.getCoinMetadata(coinId)
                if (loaded != null) {
                    seededMetadata[coinId] = loaded
                    applyMetadata(loaded)
                }
            }
        }

        fun startFullPillarCollectors() {
            val symbol = synchronized(sessionLock) { resolvedSymbol }
            if (symbol.isNotBlank()) {
                startFullPillarSymbolStreams(symbol)
            }
        }

        fun stopFullPillarCollectors() {
            orderBookJob?.cancel()
            orderBookJob = null
            marketTradesJob?.cancel()
            marketTradesJob = null
            whaleJob?.cancel()
            whaleJob = null
        }

        fun stopAll() {
            teardownJob?.cancel()
            teardownJob = null
            bootstrapJob?.cancel()
            bootstrapJob = null
            tickerWsJob?.cancel()
            tickerWsJob = null
            candleRefreshJob?.cancel()
            candleRefreshJob = null
            stopFullPillarCollectors()
        }

        private fun startSymbolDependentStreams(symbol: String) {
            if (symbol.isBlank()) return
            startCoreSymbolStreams(symbol)
            val shouldStartFull = synchronized(lock) { fullPillarSubscribers > 0 }
            if (shouldStartFull) {
                startFullPillarSymbolStreams(symbol)
            }
        }

        private fun startCoreSymbolStreams(symbol: String) {
            if (tickerWsJob == null || tickerWsJob?.isActive != true) {
                tickerWsJob = hubScope.launch {
                    synchronized(sessionLock) {
                        state.update { it.copy(connectionStatus = MarketStreamConnectionStatus.CONNECTING) }
                    }
                    coinWebSocketService.observeLiveMarketStream(coinId = coinId, coinSymbol = symbol)
                        .collect { event ->
                            when (event) {
                                is LiveMarketStreamEvent.Connected -> {
                                    synchronized(sessionLock) {
                                        state.update {
                                            it.copy(connectionStatus = MarketStreamConnectionStatus.CONNECTED)
                                        }
                                    }
                                }
                                is LiveMarketStreamEvent.PriceTick -> {
                                    val tickPrice = event.tick.price
                                    if (tickPrice.isFinite() && tickPrice > 0.0) {
                                        synchronized(sessionLock) {
                                            state.update { prev ->
                                                val updatedCandles = applyPriceTickToCandles(
                                                    candles = prev.candles,
                                                    price = tickPrice,
                                                    timestampMillis = event.tick.timestampMillis
                                                )
                                                prev.copy(
                                                    spotPriceUsd = tickPrice,
                                                    lastPriceUpdateMillis = event.tick.timestampMillis,
                                                    connectionStatus = MarketStreamConnectionStatus.CONNECTED,
                                                    candles = updatedCandles
                                                )
                                            }
                                            recomputeConfluenceLocked()
                                        }
                                    }
                                }
                                is LiveMarketStreamEvent.CandleBatch -> {
                                    if (event.candles.isNotEmpty()) {
                                        synchronized(sessionLock) {
                                            recordLiveSubCandlesLocked(event.candles)
                                            val merged = buildMergedCandlesLocked()
                                            state.update { prev ->
                                                val latestClose = event.candles.last().close
                                                val nextSpot = if (prev.spotPriceUsd > 0.0) {
                                                    prev.spotPriceUsd
                                                } else {
                                                    latestClose
                                                }
                                                prev.copy(
                                                    candles = merged,
                                                    isChartLoading = false,
                                                    spotPriceUsd = nextSpot,
                                                    connectionStatus = MarketStreamConnectionStatus.CONNECTED
                                                )
                                            }
                                            recomputeConfluenceLocked()
                                        }
                                    }
                                }
                                is LiveMarketStreamEvent.Reconnecting -> {
                                    synchronized(sessionLock) {
                                        state.update {
                                            it.copy(connectionStatus = MarketStreamConnectionStatus.RECONNECTING)
                                        }
                                    }
                                }
                                is LiveMarketStreamEvent.Unavailable -> {
                                    synchronized(sessionLock) {
                                        state.update {
                                            it.copy(connectionStatus = MarketStreamConnectionStatus.UNAVAILABLE)
                                        }
                                    }
                                }
                            }
                        }
                }
            }

            if (candleRefreshJob == null || candleRefreshJob?.isActive != true) {
                candleRefreshJob = hubScope.launch {
                    while (isActive) {
                        val fetched = try {
                            historicalCandlesService.fetchCandles(
                                coinSymbol = symbol,
                                daysValue = DEFAULT_CONFLUENCE_CANDLES_DAYS
                            )
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Throwable) {
                            null
                        }
                        if (!fetched.isNullOrEmpty()) {
                            seededCandles[coinId] = fetched.takeLast(MAX_CANDLES_RETAINED)
                            synchronized(sessionLock) {
                                mergeIntoRestBaseLocked(fetched)
                                val merged = buildMergedCandlesLocked()
                                state.update { prev ->
                                    val nextSpot = if (prev.spotPriceUsd > 0.0) {
                                        prev.spotPriceUsd
                                    } else {
                                        merged.lastOrNull()?.close ?: 0.0
                                    }
                                    prev.copy(
                                        candles = merged,
                                        isChartLoading = false,
                                        spotPriceUsd = nextSpot
                                    )
                                }
                                recomputeConfluenceLocked()
                            }
                        } else {
                            synchronized(sessionLock) {
                                state.update { prev ->
                                    if (prev.isChartLoading) prev.copy(isChartLoading = false) else prev
                                }
                                recomputeConfluenceLocked()
                            }
                        }
                        delay(candleRefreshIntervalMs)
                    }
                }
            }
        }

        private fun startFullPillarSymbolStreams(symbol: String) {
            if (orderBookJob == null || orderBookJob?.isActive != true) {
                orderBookJob = hubScope.launch {
                    synchronized(sessionLock) {
                        state.update { it.copy(isOrderBookLoading = it.orderBookSnapshot == null) }
                    }
                    val available = try {
                        orderBookService.isPairAvailable(symbol)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Throwable) {
                        false
                    }
                    if (!available) {
                        synchronized(sessionLock) {
                            state.update {
                                it.copy(
                                    isOrderBookLoading = false,
                                    isOrderBookUnavailable = true
                                )
                            }
                            recomputeConfluenceLocked()
                        }
                        return@launch
                    }

                    orderBookService.observeOrderBook(coinSymbol = symbol).collect { event ->
                        when (event) {
                            is OrderBookStreamEvent.Snapshot -> {
                                synchronized(sessionLock) {
                                    val spot = state.value.spotPriceUsd
                                        .takeIf { it > 0.0 }
                                        ?: event.data.midPrice
                                    val walls = WhaleOrderBookAnalyzer.analyze(
                                        snapshot = event.data,
                                        spotPriceUsd = spot
                                    )
                                    state.update { prev ->
                                        prev.copy(
                                            orderBookSnapshot = event.data,
                                            orderBookWalls = walls,
                                            isOrderBookLoading = false,
                                            isOrderBookUnavailable = false,
                                            spotPriceUsd = if (prev.spotPriceUsd > 0.0) prev.spotPriceUsd else spot
                                        )
                                    }
                                    recomputeConfluenceLocked()
                                }
                            }
                            OrderBookStreamEvent.Unavailable -> {
                                synchronized(sessionLock) {
                                    state.update {
                                        it.copy(
                                            isOrderBookLoading = false,
                                            isOrderBookUnavailable = true
                                        )
                                    }
                                    recomputeConfluenceLocked()
                                }
                            }
                        }
                    }
                }
            }

            if (marketTradesJob == null || marketTradesJob?.isActive != true) {
                marketTradesJob = hubScope.launch {
                    val available = try {
                        marketTradesService.isPairAvailable(symbol)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Throwable) {
                        false
                    }
                    if (!available) {
                        synchronized(sessionLock) {
                            state.update {
                                it.copy(
                                    tradeFlow = LiveTradeFlowSnapshot(isUnavailable = true)
                                )
                            }
                            recomputeConfluenceLocked()
                        }
                        return@launch
                    }

                    marketTradesService.observeMarketTrades(coinSymbol = symbol).collect { event ->
                        when (event) {
                            is MarketTradesStreamEvent.Snapshot -> {
                                synchronized(sessionLock) {
                                    state.update { prev ->
                                        prev.copy(tradeFlow = event.data)
                                    }
                                    recomputeConfluenceLocked()
                                }
                            }
                            MarketTradesStreamEvent.Unavailable -> {
                                synchronized(sessionLock) {
                                    state.update { prev ->
                                        prev.copy(
                                            tradeFlow = LiveTradeFlowSnapshot(isUnavailable = true)
                                        )
                                    }
                                    recomputeConfluenceLocked()
                                }
                            }
                        }
                    }
                }
            }

            if (whaleJob == null || whaleJob?.isActive != true) {
                whaleJob = hubScope.launch {
                    while (isActive) {
                        val currentState = state.value
                        val platforms = currentState.metadata?.platforms.orEmpty()
                        val targets = KnownWhaleRegistry.resolveTargets(coinId, symbol, platforms)
                        if (targets.isEmpty()) {
                            synchronized(sessionLock) {
                                state.update {
                                    it.copy(
                                        supportedNetworks = emptyList(),
                                        hasLoadedWhaleData = true,
                                        isWhaleLoading = false
                                    )
                                }
                                recomputeConfluenceLocked()
                            }
                            delay(whaleRefreshIntervalMs)
                            continue
                        }

                        val spot = currentState.spotPriceUsd
                        if (spot <= 0.0) {
                            delay(WAIT_FOR_SPOT_POLL_MS)
                            continue
                        }

                        synchronized(sessionLock) {
                            state.update { it.copy(isWhaleLoading = !it.hasLoadedWhaleData) }
                        }

                        val result = try {
                            whaleActivityRepository.fetchWhaleSnapshot(
                                coinId = coinId,
                                coinSymbol = symbol,
                                spotPriceUsd = spot,
                                platforms = platforms,
                                customWatchlist = emptyList(),
                                forceRefresh = false
                            )
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Throwable) {
                            Result.failure(RuntimeException("whale_fetch_failed"))
                        }

                        result.onSuccess { snapshot ->
                            val flowSummary = WhaleFlowCalculator.computeSummary(snapshot.allTransactions)
                            synchronized(sessionLock) {
                                state.update { prev ->
                                    prev.copy(
                                        exchangeFlow = flowSummary,
                                        supportedNetworks = snapshot.supportedNetworks,
                                        hasLoadedWhaleData = true,
                                        isWhaleLoading = false
                                    )
                                }
                                recomputeConfluenceLocked()
                            }
                        }.onFailure {
                            synchronized(sessionLock) {
                                state.update { prev ->
                                    prev.copy(isWhaleLoading = false)
                                }
                            }
                        }

                        delay(whaleRefreshIntervalMs)
                    }
                }
            }
        }

        private fun recomputeConfluenceLocked() {
            val s = state.value
            val candles = s.candles
            val input = TradingConfluenceInput(
                horizon = s.horizon,
                chartPrices = candles.map { it.close },
                chartVolumes = candles.map { it.volume },
                chartHighs = candles.map { it.high },
                chartLows = candles.map { it.low },
                chartTimestamps = candles.map { it.timestampMillis },
                isChartLoading = s.isChartLoading,
                orderBookWalls = s.orderBookWalls,
                isOrderBookLoading = s.isOrderBookLoading,
                isOrderBookUnavailable = s.isOrderBookUnavailable,
                tradeFlow = s.tradeFlow ?: LiveTradeFlowSnapshot.EMPTY,
                exchangeFlow = s.exchangeFlow,
                hasLoadedWhaleData = s.hasLoadedWhaleData,
                isWhaleLoading = s.isWhaleLoading,
                supportedNetworks = s.supportedNetworks,
                coinMetadata = s.metadata,
                spotPrice = s.spotPriceUsd
            )
            val sessionSnapshot = confluenceTracker.process(
                input = input,
                nowMillis = nowProvider()
            )
            state.value = s.copy(confluenceSession = sessionSnapshot)
        }
    }

    companion object {
        // Pure 15m (900s) Coinbase Exchange candles (60h lookback = 240 candles)
        internal const val DEFAULT_CONFLUENCE_CANDLES_DAYS = CoinbaseHistoricalCandlesServiceImpl.TIMEFRAME_CONFLUENCE_15M
        internal const val CONFLUENCE_BUCKET_MS = 15 * 60_000L
        private const val FIVE_MIN_SUB_BUCKET_MS = 300_000L
        private const val MAX_LIVE_SUB_CANDLES = 24
        private const val MAX_CANDLES_RETAINED = 320
        private const val DEFAULT_TEARDOWN_GRACE_MS = 2_000L
        private const val DEFAULT_WHALE_REFRESH_INTERVAL_MS = 60_000L
        private const val DEFAULT_CANDLE_REFRESH_INTERVAL_MS = 5 * 60_000L
        private const val WAIT_FOR_SPOT_POLL_MS = 1_500L

        private fun normalizeCoinId(raw: String): String = raw.trim().lowercase(Locale.US)

        internal fun alignToConfluenceBucket(timestampMillis: Long): Long {
            return (timestampMillis / CONFLUENCE_BUCKET_MS) * CONFLUENCE_BUCKET_MS
        }

        internal fun isFifteenMinuteCandleSeries(candles: List<MarketCandlePoint>): Boolean {
            if (candles.size < 2) return false
            val sorted = candles.sortedBy { it.timestampMillis }
            val deltas = ArrayList<Long>(sorted.size - 1)
            for (i in 1 until sorted.size) {
                val delta = sorted[i].timestampMillis - sorted[i - 1].timestampMillis
                if (delta > 0L) deltas.add(delta)
            }
            if (deltas.isEmpty()) return false
            deltas.sort()
            val medianDelta = deltas[deltas.size / 2]
            val minAllowed = (CONFLUENCE_BUCKET_MS * 0.9).toLong()
            val maxAllowed = (CONFLUENCE_BUCKET_MS * 1.1).toLong()
            return medianDelta in minAllowed..maxAllowed
        }

        internal fun mergeCandleLists(
            existing: List<MarketCandlePoint>,
            incoming: List<MarketCandlePoint>
        ): List<MarketCandlePoint> {
            if (existing.isEmpty()) return incoming.sortedBy { it.timestampMillis }.takeLast(MAX_CANDLES_RETAINED)
            if (incoming.isEmpty()) return existing
            val byTs = LinkedHashMap<Long, MarketCandlePoint>(existing.size + incoming.size)
            for (bar in existing) {
                byTs[bar.timestampMillis] = bar
            }
            for (bar in incoming) {
                byTs[bar.timestampMillis] = bar
            }
            return byTs.values
                .sortedBy { it.timestampMillis }
                .takeLast(MAX_CANDLES_RETAINED)
        }

        internal fun mergeLiveSubCandles(
            restCandles: List<MarketCandlePoint>,
            liveSubCandles: List<LiveCandleTick>
        ): List<MarketCandlePoint> {
            val byTs = LinkedHashMap<Long, MarketCandlePoint>(restCandles.size + liveSubCandles.size)
            for (bar in restCandles) {
                val bucketTs = alignToConfluenceBucket(bar.timestampMillis)
                byTs[bucketTs] = bar.copy(timestampMillis = bucketTs)
            }
            if (liveSubCandles.isNotEmpty()) {
                val dedupedSubByStart = LinkedHashMap<Long, LiveCandleTick>(liveSubCandles.size)
                for (tick in liveSubCandles) {
                    if (!tick.close.isFinite() || tick.close <= 0.0 || tick.startTimestampMillis <= 0L) continue
                    val subTs = (tick.startTimestampMillis / FIVE_MIN_SUB_BUCKET_MS) * FIVE_MIN_SUB_BUCKET_MS
                    dedupedSubByStart[subTs] = tick.copy(startTimestampMillis = subTs)
                }
                val groupedBy15m = dedupedSubByStart.values
                    .sortedBy { it.startTimestampMillis }
                    .groupBy { alignToConfluenceBucket(it.startTimestampMillis) }

                for ((bucketTs, subTicks) in groupedBy15m) {
                    if (subTicks.isEmpty()) continue
                    val liveOpen = subTicks.first().open
                    var liveHigh = subTicks.first().high
                    var liveLow = subTicks.first().low
                    var liveVolume = 0.0
                    for (sub in subTicks) {
                        liveHigh = max(liveHigh, max(sub.high, sub.close))
                        liveLow = min(liveLow, min(sub.low, sub.close))
                        if (sub.volume.isFinite() && sub.volume > 0.0) {
                            liveVolume += sub.volume
                        }
                    }
                    val liveClose = subTicks.last().close
                    val base = byTs[bucketTs]
                    byTs[bucketTs] = if (base != null) {
                        MarketCandlePoint(
                            timestampMillis = bucketTs,
                            open = base.open ?: liveOpen,
                            high = max(base.high ?: liveHigh, liveHigh),
                            low = min(base.low ?: liveLow, liveLow),
                            close = liveClose,
                            volume = max(base.volume ?: 0.0, liveVolume)
                        )
                    } else {
                        MarketCandlePoint(
                            timestampMillis = bucketTs,
                            open = liveOpen,
                            high = liveHigh,
                            low = liveLow,
                            close = liveClose,
                            volume = liveVolume
                        )
                    }
                }
            }
            return byTs.values
                .sortedBy { it.timestampMillis }
                .takeLast(MAX_CANDLES_RETAINED)
        }

        internal fun mergeLiveCandles(
            existing: List<MarketCandlePoint>,
            ticks: List<LiveCandleTick>
        ): List<MarketCandlePoint> = mergeLiveSubCandles(
            restCandles = existing,
            liveSubCandles = ticks
        )

        internal fun applyPriceTickToCandles(
            candles: List<MarketCandlePoint>,
            price: Double,
            timestampMillis: Long
        ): List<MarketCandlePoint> {
            if (candles.isEmpty() || !price.isFinite() || price <= 0.0) return candles
            val last = candles.last()
            val bucketStart = if (timestampMillis > 0L) {
                alignToConfluenceBucket(timestampMillis)
            } else {
                last.timestampMillis
            }
            val updated = candles.toMutableList()
            if (bucketStart > last.timestampMillis) {
                updated.add(
                    MarketCandlePoint(
                        timestampMillis = bucketStart,
                        open = last.close,
                        high = max(last.close, price),
                        low = min(last.close, price),
                        close = price,
                        volume = 0.0
                    )
                )
                return updated.takeLast(MAX_CANDLES_RETAINED)
            } else {
                updated[updated.lastIndex] = last.copy(
                    open = last.open ?: last.close,
                    high = max(last.high ?: last.close, price),
                    low = min(last.low ?: last.close, price),
                    close = price
                )
                return updated
            }
        }
    }
}
