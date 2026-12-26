package br.com.terras.app.simbot.session

import br.com.terras.app.market.model.MarketCoinTarget
import br.com.terras.app.simbot.data.SimBotRepository
import br.com.terras.app.simbot.domain.ExchangeExecutionGateway
import br.com.terras.app.simbot.domain.ExchangeExecutionMath
import br.com.terras.app.simbot.domain.ExchangeOrderAck
import br.com.terras.app.simbot.domain.ExchangeOrderRequest
import br.com.terras.app.simbot.domain.ExchangeOrderStatus
import br.com.terras.app.simbot.domain.ExchangeOrderType
import br.com.terras.app.simbot.domain.SIM_BOT_DEFAULT_INITIAL_EQUITY_USD
import br.com.terras.app.simbot.domain.SIM_BOT_MAX_MONITORED_COINS
import br.com.terras.app.simbot.domain.SimBotAccount
import br.com.terras.app.simbot.domain.SimBotAccountStatus
import br.com.terras.app.simbot.domain.SimBotChartMarker
import br.com.terras.app.simbot.domain.SimBotChartOverlay
import br.com.terras.app.simbot.domain.SimBotEngine
import br.com.terras.app.simbot.domain.SimBotNotificationEvent
import br.com.terras.app.simbot.domain.SimBotPauseReason
import br.com.terras.app.simbot.domain.SimBotProtectionEngine
import br.com.terras.app.simbot.domain.SimBotRiskProfile
import br.com.terras.app.simbot.domain.SimConfluenceSignalInput
import br.com.terras.app.simbot.domain.SimLedgerEntryType
import br.com.terras.app.simbot.domain.SimSetupSkipReason
import br.com.terras.app.simbot.domain.SimTradeCloseReason
import br.com.terras.app.simbot.domain.SimTradeEventType
import br.com.terras.app.simbot.domain.SimTradeStatus
import br.com.terras.app.simbot.domain.SimulatedExchangeExecutionGateway
import br.com.terras.app.simbot.domain.SimulatedLedgerEntry
import br.com.terras.app.simbot.domain.SimulatedTrade
import br.com.terras.app.simbot.domain.SimulatedTradeEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

/**
 * Real-time session orchestrator for the simulation bot.
 * - Exposes [isBotActive] and [trackedCoins] so [SimBotMarketCoordinator] and the foreground
 *   service can monitor coins across tabs and in the background without requiring UI screens.
 * - While the foreground service is active ([isBackgroundServiceActive]), backgrounding the app
 *   keeps the bot running continuously; if background service is unavailable, falls back to
 *   auto-pausing on [onAppStopped] and auto-resuming on [onAppStarted].
 * - Serializes all price/confluence evaluations with a Mutex to guarantee idempotency.
 */
@Singleton
class SimBotSessionManager @Inject constructor(
    private val repository: SimBotRepository,
    private val trackedCoinsStore: SimBotTrackedCoinsStore = InMemorySimBotTrackedCoinsStore(),
    private val executionGateway: ExchangeExecutionGateway = SimulatedExchangeExecutionGateway()
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val evalMutex = Mutex()
    private val isAppInForeground = AtomicBoolean(false)
    private val isBackgroundServiceActive = AtomicBoolean(false)
    private val lastExcursionPersistAt = ConcurrentHashMap<Long, Long>()
    private val adverseFlowStreakByTrade = ConcurrentHashMap<Long, Pair<Long, Int>>()
    private val lastObservedPriceByCoin = ConcurrentHashMap<String, Double>()
    private val invalidatedCooldownUntilByCoin = ConcurrentHashMap<String, Long>()
    private val clientOrderIdByTradeId = ConcurrentHashMap<Long, String>()
    private val lastSkipReasonByCoin = MutableStateFlow<Map<String, SimSetupSkipReason?>>(emptyMap())

    private val _notifications = MutableSharedFlow<SimBotNotificationEvent>(extraBufferCapacity = 16)
    val notifications: SharedFlow<SimBotNotificationEvent> = _notifications.asSharedFlow()

    val account: StateFlow<SimBotAccount?> = repository.observeAccount()
        .stateIn(scope, SharingStarted.Eagerly, null)

    val isBotActive: StateFlow<Boolean> = account
        .map { it?.status == SimBotAccountStatus.ACTIVE }
        .stateIn(scope, SharingStarted.Eagerly, false)

    val activeTrades: StateFlow<List<SimulatedTrade>> = repository.observeActiveTrades()
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    val allTrades: StateFlow<List<SimulatedTrade>> = repository.observeAllTrades()
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    val ledgerEntries: StateFlow<List<SimulatedLedgerEntry>> = repository.observeLedgerEntries()
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    val terminalEventByTradeId: StateFlow<Map<Long, SimulatedTradeEvent>> =
        repository.observeTerminalNonFilledEvents()
            .map { events ->
                events.distinctBy { it.tradeId }.associateBy { it.tradeId }
            }
            .stateIn(scope, SharingStarted.Eagerly, emptyMap())

    val selectedTrackedCoins: StateFlow<List<MarketCoinTarget>> = trackedCoinsStore.selectedCoins

    val primaryTrackedCoin: StateFlow<MarketCoinTarget?> = trackedCoinsStore.primaryCoin

    /**
     * All coins that should be actively streamed whenever the bot is ON:
     * all user-selected coins plus any coin with an active (ARMED/OPEN/PARTIAL_TP1) trade.
     */
    val trackedCoins: StateFlow<List<MarketCoinTarget>> = combine(
        trackedCoinsStore.selectedCoins,
        activeTrades
    ) { selected, trades ->
        val byId = LinkedHashMap<String, MarketCoinTarget>()
        for (coin in selected) {
            val key = coin.coinId.trim().lowercase(Locale.US)
            if (key.isNotEmpty()) {
                byId[key] = coin.copy(coinId = key)
            }
        }
        for (trade in trades) {
            val key = trade.coinId.trim().lowercase(Locale.US)
            if (key.isNotEmpty() && key !in byId) {
                byId[key] = MarketCoinTarget(
                    coinId = key,
                    symbol = trade.coinSymbol.trim().uppercase(Locale.US),
                    name = trade.coinName.trim(),
                    imageUrl = trade.coinImageUrl.trim()
                )
            }
        }
        byId.values.toList()
    }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    fun setBackgroundServiceActive(active: Boolean) {
        isBackgroundServiceActive.set(active)
    }

    fun trackCoinForMonitoring(target: MarketCoinTarget) {
        if (target.coinId.isBlank()) return
        trackedCoinsStore.addSelectedCoin(target)
    }

    fun setTrackedCoinsForMonitoring(targets: List<MarketCoinTarget>) {
        trackedCoinsStore.setSelectedCoins(
            targets.filter { it.coinId.isNotBlank() }.take(SIM_BOT_MAX_MONITORED_COINS)
        )
    }

    fun latestPriceFor(coinId: String): Double? = lastObservedPriceByCoin[coinId]

    fun observeTradesForCoin(coinId: String): Flow<List<SimulatedTrade>> =
        repository.observeTradesByCoin(coinId)
            .map { trades -> trades.filter { !it.isArchivedSession } }

    fun observeLiveTradesForCoin(coinId: String): Flow<List<SimulatedTrade>> =
        repository.observeLiveTradesByCoin(coinId)
            .map { trades -> trades.filter { !it.isArchivedSession } }

    fun observeChartOverlayForCoin(coinId: String): Flow<SimBotChartOverlay> = combine(
        repository.observeTradesByCoin(coinId),
        isBotActive,
        lastSkipReasonByCoin
    ) { trades, active, skipReasons ->
        buildChartOverlay(
            trades = trades,
            active = active,
            skipReason = skipReasons[coinId],
            markerPrefix = "SIM"
        )
    }

    fun observeLiveChartOverlayForCoin(coinId: String): Flow<SimBotChartOverlay> =
        repository.observeLiveTradesByCoin(coinId)
            .map { trades ->
                buildChartOverlay(
                    trades = trades,
                    active = false,
                    skipReason = null,
                    markerPrefix = "LIVE"
                )
            }

    private fun buildChartOverlay(
        trades: List<SimulatedTrade>,
        active: Boolean,
        skipReason: SimSetupSkipReason?,
        markerPrefix: String
    ): SimBotChartOverlay {
        val currentSessionTrades = trades.filter { !it.isArchivedSession }
        val activeTrades = currentSessionTrades
            .filter { it.status.isActive }
            .sortedWith(
                compareByDescending<SimulatedTrade> { it.status.isPositionOpen }
                    .thenBy { it.createdAtMillis }
                    .thenBy { it.id }
            )
        val activeTrade = activeTrades.firstOrNull()
        val markers = buildChartMarkers(currentSessionTrades, markerPrefix)
        return SimBotChartOverlay(
            activeTrade = activeTrade,
            activeTrades = activeTrades,
            markers = markers,
            isBotActive = active,
            lastSkipReason = if (activeTrades.isEmpty()) skipReason else null
        )
    }

    private fun buildChartMarkers(
        trades: List<SimulatedTrade>,
        markerPrefix: String = "SIM"
    ): List<SimBotChartMarker> {
        val result = ArrayList<SimBotChartMarker>(trades.size * 3)
        trades.forEach { t ->
            val enteredAt = t.enteredAtMillis
            if (enteredAt != null) {
                result.add(
                    SimBotChartMarker(
                        tradeId = t.id,
                        timestampMillis = enteredAt,
                        price = t.avgEntryPrice,
                        label = "$markerPrefix ${if (t.direction.name == "LONG") "L" else "S"}",
                        direction = t.direction,
                        isEntry = true,
                        isWin = null,
                        quantity = t.initialQuantity,
                        pnlUsd = t.realizedPnlUsd,
                        score = t.entryScore
                    )
                )
            }
            val tp1At = t.tp1FilledAtMillis
            val tp1Price = t.tp1FillPrice
            if (t.tp1Hit && tp1At != null && tp1Price != null) {
                result.add(
                    SimBotChartMarker(
                        tradeId = t.id,
                        timestampMillis = tp1At,
                        price = tp1Price,
                        label = "TP1",
                        direction = t.direction,
                        isEntry = false,
                        isWin = true,
                        quantity = t.initialQuantity * t.tp1Fraction,
                        pnlUsd = t.realizedPnlUsd,
                        score = t.entryScore
                    )
                )
            }
            val closedAt = t.closedAtMillis
            val closePrice = t.closePrice
            if (t.status == SimTradeStatus.CLOSED && closedAt != null && closePrice != null) {
                val label = when (t.closeReason) {
                    SimTradeCloseReason.TP2 -> "TP2"
                    SimTradeCloseReason.TP1_TRAILING -> "TR"
                    SimTradeCloseReason.PRE_TP1_PROFIT_LOCK -> "PL"
                    SimTradeCloseReason.TP1_BE, SimTradeCloseReason.DEFENSIVE_BE -> "BE"
                    SimTradeCloseReason.TP1_SL, SimTradeCloseReason.SL_FULL -> "SL"
                    SimTradeCloseReason.TIME_STOP -> "TS"
                    SimTradeCloseReason.MANUAL -> "M"
                    else -> "X"
                }
                result.add(
                    SimBotChartMarker(
                        tradeId = t.id,
                        timestampMillis = closedAt,
                        price = closePrice,
                        label = label,
                        direction = t.direction,
                        isEntry = false,
                        isWin = t.realizedPnlUsd >= 0.0,
                        quantity = t.initialQuantity,
                        pnlUsd = t.realizedPnlUsd,
                        score = t.entryScore
                    )
                )
            }
        }
        return result
    }

    suspend fun activateBot(
        initialEquityUsd: Double,
        profile: SimBotRiskProfile,
        trackedCoin: MarketCoinTarget? = null,
        trackedCoins: List<MarketCoinTarget>? = null
    ) {
        if (trackedCoins != null) {
            val validList = trackedCoins.filter { it.coinId.isNotBlank() }.take(SIM_BOT_MAX_MONITORED_COINS)
            if (validList.isNotEmpty()) {
                trackedCoinsStore.setSelectedCoins(validList)
            }
        } else if (trackedCoin != null && trackedCoin.coinId.isNotBlank()) {
            trackedCoinsStore.addSelectedCoin(trackedCoin)
        }
        evalMutex.withLock {
            val now = System.currentTimeMillis()
            val sanitizedEquity = initialEquityUsd.takeIf { it.isFinite() && it > 0.0 }
                ?: SIM_BOT_DEFAULT_INITIAL_EQUITY_USD
            val existing = repository.getAccount()
            val active = repository.getActiveTrades()

            val updated = if (existing == null || (active.isEmpty() && existing.realizedPnlUsd == 0.0 && existing.reservedMarginUsd == 0.0)) {
                SimBotAccount(
                    id = 1L,
                    initialEquityUsd = sanitizedEquity,
                    cashAvailableUsd = sanitizedEquity,
                    reservedMarginUsd = 0.0,
                    realizedPnlUsd = 0.0,
                    profile = profile,
                    status = SimBotAccountStatus.ACTIVE,
                    pauseReason = SimBotPauseReason.NONE,
                    lastActiveAtMillis = now,
                    updatedAtMillis = now
                )
            } else {
                existing.copy(
                    profile = profile,
                    status = SimBotAccountStatus.ACTIVE,
                    pauseReason = SimBotPauseReason.NONE,
                    lastActiveAtMillis = now,
                    updatedAtMillis = now
                )
            }
            repository.saveAccount(updated)
        }
    }

    suspend fun updateProfile(profile: SimBotRiskProfile) {
        evalMutex.withLock {
            val existing = repository.getAccount() ?: return@withLock
            if (existing.profile == profile) return@withLock
            repository.saveAccount(
                existing.copy(
                    profile = profile,
                    updatedAtMillis = System.currentTimeMillis()
                )
            )
        }
    }

    suspend fun pauseBot(reason: SimBotPauseReason = SimBotPauseReason.USER) {
        evalMutex.withLock {
            pauseBotLocked(reason)
        }
    }

    private suspend fun pauseBotLocked(reason: SimBotPauseReason) {
        val existing = repository.getAccount() ?: return
        if (existing.status == SimBotAccountStatus.PAUSED) return
        val now = System.currentTimeMillis()
        repository.saveAccount(
            existing.copy(
                status = SimBotAccountStatus.PAUSED,
                pauseReason = reason,
                updatedAtMillis = now
            )
        )
        if (reason == SimBotPauseReason.APP_CLOSED || reason == SimBotPauseReason.INTERRUPTED) {
            repository.markOpenTradesHadAppPause()
        }
    }

    /**
     * Automatically resumes the bot when it was paused due to backgrounding, app closure,
     * or any non-user interruption. Respects explicit user stops ([SimBotPauseReason.USER]).
     */
    suspend fun resumeIfAutoPaused(): Boolean = evalMutex.withLock {
        resumeIfAutoPausedLocked()
    }

    private suspend fun resumeIfAutoPausedLocked(): Boolean {
        val existing = repository.getAccount() ?: return false
        if (existing.status != SimBotAccountStatus.PAUSED) return false
        if (existing.pauseReason == SimBotPauseReason.USER || existing.pauseReason == SimBotPauseReason.DAILY_LOSS_LIMIT) {
            return false
        }
        val now = System.currentTimeMillis()
        repository.saveAccount(
            existing.copy(
                status = SimBotAccountStatus.ACTIVE,
                pauseReason = SimBotPauseReason.NONE,
                lastActiveAtMillis = now,
                updatedAtMillis = now
            )
        )
        return true
    }

    suspend fun onBackgroundServiceTimeout() {
        isBackgroundServiceActive.set(false)
        evalMutex.withLock {
            pauseBotLocked(reason = SimBotPauseReason.INTERRUPTED)
        }
    }

    fun onAppStarted() {
        isAppInForeground.set(true)
        scope.launch {
            evalMutex.withLock {
                if (isAppInForeground.get()) {
                    resumeIfAutoPausedLocked()
                }
            }
        }
    }

    fun onAppStopped() {
        isAppInForeground.set(false)
        if (isBackgroundServiceActive.get()) {
            // Foreground service is actively monitoring in background; keep bot running.
            return
        }
        scope.launch {
            evalMutex.withLock {
                if (!isAppInForeground.get() && !isBackgroundServiceActive.get()) {
                    pauseBotLocked(reason = SimBotPauseReason.APP_CLOSED)
                }
            }
        }
    }

    /**
     * Reconciles local Room account cash and open positions against the execution gateway's
     * live snapshot (no-op returning `true` when the gateway returns `null`, such as the local
     * simulator). Pauses safely under [SimBotPauseReason.INTERRUPTED] on material divergence.
     */
    suspend fun reconcileWithExchangeSnapshot(): Boolean {
        val snapshot = executionGateway.fetchAccountSnapshot() ?: return true
        return evalMutex.withLock {
            val account = repository.getAccount() ?: return@withLock true
            val localOpen = repository.getActiveTrades().filter { it.status.isPositionOpen }

            val equityBase = maxOf(account.initialEquityUsd, account.totalRealizedEquityUsd, 1.0)
            val cashDeltaPct = abs(snapshot.availableCashUsd - account.cashAvailableUsd) / equityBase
            val cashMismatch = cashDeltaPct > SNAPSHOT_CASH_TOLERANCE_PCT

            val localKeys = localOpen
                .map { it.coinSymbol.trim().uppercase() to it.direction }
                .groupingBy { it }
                .eachCount()
            val remoteKeys = snapshot.openPositions
                .map { it.symbol.trim().uppercase() to it.direction }
                .groupingBy { it }
                .eachCount()
            val positionMismatch = snapshot.openPositions.size != localOpen.size || localKeys != remoteKeys

            if (cashMismatch || positionMismatch) {
                pauseBotLocked(reason = SimBotPauseReason.INTERRUPTED)
                false
            } else {
                true
            }
        }
    }

    /**
     * Global *exits-before-entries* batch cycle (Freqtrade `freqtradebot.py:process()` style):
     * 1. Evaluates all active trades and exits across every supplied signal first so freed slots,
     *    margin, pair locks, and the rolling 24h kill-switch are fully up to date.
     * 2. Evaluates renewals and new entries strictly afterward, ordered by descending `|score|`.
     */
    suspend fun processGlobalBatch(signals: List<SimConfluenceSignalInput>) {
        val validSignals = signals.filter { it.currentPriceUsd.isFinite() && it.currentPriceUsd > 0.0 }
        if (validSignals.isEmpty()) return
        validSignals.forEach { lastObservedPriceByCoin[it.coinId] = it.currentPriceUsd }

        evalMutex.withLock {
            var currentAccount = repository.getAccount() ?: return@withLock
            if (currentAccount.status != SimBotAccountStatus.ACTIVE) return@withLock

            val execConfig = executionGateway.executionConfig
            val currentActiveTrades = repository.getActiveTrades().toMutableList()
            var anyClosedTrade = false
            val latestTs = validSignals.maxOf { it.timestampMillis }
            val latestCoinId = validSignals.first().coinId

            // Phase 1: Manage all open/armed trades & exits across every coin before considering entries.
            validSignals.forEach { signal ->
                val symbolFilters = resolveSymbolFiltersFor(signal, currentAccount, execConfig)
                val (updatedAccount, closed) = processActiveTradesForSignalLocked(
                    initialAccount = currentAccount,
                    signal = signal,
                    currentActiveTrades = currentActiveTrades,
                    execConfig = execConfig,
                    symbolFilters = symbolFilters
                )
                currentAccount = updatedAccount
                if (closed) anyClosedTrade = true
            }

            if (anyClosedTrade) {
                evaluateAndPersistPairLocksLocked(
                    account = currentAccount,
                    activeTrades = currentActiveTrades,
                    nowMillis = latestTs
                )
                if (triggerDailyLossKillSwitchIfBreachedLocked(currentAccount, latestCoinId, latestTs, currentActiveTrades)) {
                    return@withLock
                }
            } else if (triggerDailyLossKillSwitchIfBreachedLocked(currentAccount, latestCoinId, latestTs, currentActiveTrades)) {
                return@withLock
            }

            // Phase 2: Evaluate renewals and new entries using freshly released slots & margin.
            val prioritizedSignals = validSignals.sortedByDescending { abs(it.score) }
            for (signal in prioritizedSignals) {
                val symbolFilters = resolveSymbolFiltersFor(signal, currentAccount, execConfig)
                currentAccount = processRenewalAndEntryForSignalLocked(
                    initialAccount = currentAccount,
                    signal = signal,
                    currentActiveTrades = currentActiveTrades,
                    execConfig = execConfig,
                    symbolFilters = symbolFilters
                )
            }
        }
    }

    suspend fun onSignalAndPriceUpdate(signal: SimConfluenceSignalInput) {
        if (!signal.currentPriceUsd.isFinite() || signal.currentPriceUsd <= 0.0) return
        lastObservedPriceByCoin[signal.coinId] = signal.currentPriceUsd

        evalMutex.withLock {
            var currentAccount = repository.getAccount() ?: return@withLock
            if (currentAccount.status != SimBotAccountStatus.ACTIVE) return@withLock

            val now = signal.timestampMillis
            val execConfig = executionGateway.executionConfig
            val symbolFilters = resolveSymbolFiltersFor(signal, currentAccount, execConfig)
            val currentActiveTrades = repository.getActiveTrades().toMutableList()

            // 1. Evaluate all active trades matching this coin for entry fills, SL, TP1, TP2, BE, on-chain defense, MFE/MAE
            val (afterActiveAccount, closedTradeOccurred) = processActiveTradesForSignalLocked(
                initialAccount = currentAccount,
                signal = signal,
                currentActiveTrades = currentActiveTrades,
                execConfig = execConfig,
                symbolFilters = symbolFilters
            )
            currentAccount = afterActiveAccount

            // Persist rolling-window protection locks and enforce 24h drawdown kill-switch after any realized trade close
            if (closedTradeOccurred) {
                evaluateAndPersistPairLocksLocked(
                    account = currentAccount,
                    activeTrades = currentActiveTrades,
                    nowMillis = now
                )
                if (triggerDailyLossKillSwitchIfBreachedLocked(currentAccount, signal.coinId, now, currentActiveTrades)) {
                    return@withLock
                }
            } else if (triggerDailyLossKillSwitchIfBreachedLocked(currentAccount, signal.coinId, now, currentActiveTrades)) {
                return@withLock
            }

            // 2. Evaluate renewal / new entry for this coin
            processRenewalAndEntryForSignalLocked(
                initialAccount = currentAccount,
                signal = signal,
                currentActiveTrades = currentActiveTrades,
                execConfig = execConfig,
                symbolFilters = symbolFilters
            )
        }
    }

    private fun resolveSymbolFiltersFor(
        signal: SimConfluenceSignalInput,
        account: SimBotAccount,
        execConfig: br.com.terras.app.simbot.domain.ExchangeExecutionConfig
    ): br.com.terras.app.simbot.domain.ExchangeSymbolFilters? = if (execConfig.enforceSymbolFilters) {
        executionGateway.resolveSymbolFilters(
            coinSymbol = signal.coinSymbol,
            referencePrice = signal.currentPriceUsd,
            availableEquityUsd = account.totalRealizedEquityUsd
        )
    } else {
        null
    }

    private suspend fun processActiveTradesForSignalLocked(
        initialAccount: SimBotAccount,
        signal: SimConfluenceSignalInput,
        currentActiveTrades: MutableList<SimulatedTrade>,
        execConfig: br.com.terras.app.simbot.domain.ExchangeExecutionConfig,
        symbolFilters: br.com.terras.app.simbot.domain.ExchangeSymbolFilters?
    ): Pair<SimBotAccount, Boolean> {
        var currentAccount = initialAccount
        val now = signal.timestampMillis
        var closedTradeOccurred = false

        val coinTrades = currentActiveTrades.filter { it.coinId == signal.coinId }
        coinTrades.forEach { trade ->
            val adverseFlowSustained = if (trade.status == SimTradeStatus.OPEN) {
                if (SimBotEngine.isConfluenceReversedAgainstTrade(trade, signal)) {
                    val existing = adverseFlowStreakByTrade[trade.id]
                    val firstSeen = existing?.first ?: now
                    val count = (existing?.second ?: 0) + 1
                    adverseFlowStreakByTrade[trade.id] = firstSeen to count
                    count >= 2 && (now - firstSeen) >= ADVERSE_FLOW_SUSTAIN_MILLIS
                } else {
                    adverseFlowStreakByTrade.remove(trade.id)
                    false
                }
            } else {
                adverseFlowStreakByTrade.remove(trade.id)
                false
            }

            val transition = SimBotEngine.onPriceTick(
                account = currentAccount,
                trade = trade,
                currentPrice = signal.currentPriceUsd,
                nowMillis = now,
                signal = signal,
                adverseFlowSustained = adverseFlowSustained,
                executionConfig = execConfig,
                symbolFilters = symbolFilters
            ) ?: return@forEach

            val isExcursionOnly = transition.ledgerEntries.isEmpty() && transition.events.isEmpty()
            if (isExcursionOnly) {
                val lastTs = lastExcursionPersistAt[trade.id] ?: 0L
                val movedEnough = trade.lastObservedPrice > 0.0 &&
                    abs(signal.currentPriceUsd - trade.lastObservedPrice) / trade.lastObservedPrice >= 0.0015
                if (now - lastTs >= 2_500L || movedEnough) {
                    lastExcursionPersistAt[trade.id] = now
                    repository.updateTrade(transition.updatedTrade)
                }
            } else {
                repository.commitExecution(
                    account = transition.updatedAccount,
                    trade = transition.updatedTrade,
                    ledgerEntries = transition.ledgerEntries,
                    events = transition.events,
                    isNewTrade = false
                )
                currentAccount = transition.updatedAccount
                val updatedTrade = transition.updatedTrade
                if (updatedTrade.status.isPositionOpen) {
                    syncProtectiveOrdersOnGateway(updatedTrade, symbolFilters, now)
                } else {
                    clientOrderIdByTradeId.remove(trade.id)?.let { clientId ->
                        if (updatedTrade.status == SimTradeStatus.CANCELLED || updatedTrade.status == SimTradeStatus.EXPIRED) {
                            executionGateway.cancelOrder(updatedTrade.coinSymbol, clientId)
                        }
                    }
                    if (updatedTrade.status == SimTradeStatus.CLOSED) {
                        closedTradeOccurred = true
                        clearProtectiveOrdersOnGateway(updatedTrade, now)
                    }
                }
                val idx = currentActiveTrades.indexOfFirst { it.id == trade.id }
                if (idx >= 0) {
                    if (updatedTrade.status.isActive) {
                        currentActiveTrades[idx] = updatedTrade
                    } else {
                        currentActiveTrades.removeAt(idx)
                        lastExcursionPersistAt.remove(trade.id)
                        adverseFlowStreakByTrade.remove(trade.id)
                        if (
                            updatedTrade.status == SimTradeStatus.CANCELLED &&
                            updatedTrade.closeReason == SimTradeCloseReason.SIGNAL_INVALIDATED
                        ) {
                            val until = now + SIGNAL_INVALIDATED_COOLDOWN_MILLIS
                            invalidatedCooldownUntilByCoin[signal.coinId] = until
                            repository.saveCoinCooldown(
                                coinId = signal.coinId,
                                cooldownUntilMillis = until,
                                reason = SimTradeCloseReason.SIGNAL_INVALIDATED.name
                            )
                        }
                    }
                }
                transition.notification?.let { _notifications.tryEmit(it) }
            }
        }
        return currentAccount to closedTradeOccurred
    }

    private suspend fun processRenewalAndEntryForSignalLocked(
        initialAccount: SimBotAccount,
        signal: SimConfluenceSignalInput,
        currentActiveTrades: MutableList<SimulatedTrade>,
        execConfig: br.com.terras.app.simbot.domain.ExchangeExecutionConfig,
        symbolFilters: br.com.terras.app.simbot.domain.ExchangeSymbolFilters?
    ): SimBotAccount {
        var currentAccount = initialAccount
        val now = signal.timestampMillis

        // If an ARMED order exists on this coin, renew it if price drifted away and signals offer a closer valid entry (or reversed direction)
        val existingArmed = currentActiveTrades.firstOrNull {
            it.coinId == signal.coinId && it.status == SimTradeStatus.ARMED
        }
        if (existingArmed != null) {
            val renewal = SimBotEngine.evaluateArmedOrderRenewal(
                account = currentAccount,
                existingTrade = existingArmed,
                signal = signal,
                activeTrades = currentActiveTrades,
                nowMillis = now,
                executionConfig = execConfig,
                symbolFilters = symbolFilters
            )
            if (renewal != null) {
                clientOrderIdByTradeId.remove(existingArmed.id)?.let { oldClientId ->
                    executionGateway.cancelOrder(existingArmed.coinSymbol, oldClientId)
                }
                repository.commitExecution(
                    account = renewal.cancelTransition.updatedAccount,
                    trade = renewal.cancelTransition.updatedTrade,
                    ledgerEntries = renewal.cancelTransition.ledgerEntries,
                    events = renewal.cancelTransition.events,
                    isNewTrade = false
                )
                lastExcursionPersistAt.remove(existingArmed.id)
                currentActiveTrades.removeAll { it.id == existingArmed.id }
                currentAccount = renewal.armTransition.updatedAccount
                lastSkipReasonByCoin.update { it - signal.coinId }
                val renewedTradeId = repository.commitExecution(
                    account = renewal.armTransition.updatedAccount,
                    trade = renewal.armTransition.updatedTrade,
                    ledgerEntries = renewal.armTransition.ledgerEntries,
                    events = renewal.armTransition.events,
                    isNewTrade = true
                )
                val renewedTrade = renewal.armTransition.updatedTrade.copy(id = renewedTradeId)
                submitEntryOrderToGateway(renewedTrade, now)
                if (renewedTrade.setupStyle.equals(SimBotEngine.STYLE_MARKET_MOMENTUM, ignoreCase = true)) {
                    val instantFill = SimBotEngine.onPriceTick(
                        account = currentAccount,
                        trade = renewedTrade,
                        currentPrice = signal.currentPriceUsd,
                        nowMillis = now,
                        signal = signal,
                        executionConfig = execConfig,
                        symbolFilters = symbolFilters
                    )
                    if (instantFill != null) {
                        repository.commitExecution(
                            account = instantFill.updatedAccount,
                            trade = instantFill.updatedTrade,
                            ledgerEntries = instantFill.ledgerEntries,
                            events = instantFill.events,
                            isNewTrade = false
                        )
                        currentAccount = instantFill.updatedAccount
                        if (instantFill.updatedTrade.status.isActive) {
                            currentActiveTrades.add(instantFill.updatedTrade)
                        }
                        if (instantFill.updatedTrade.status.isPositionOpen) {
                            syncProtectiveOrdersOnGateway(instantFill.updatedTrade, symbolFilters, now)
                        }
                        instantFill.notification?.let { _notifications.tryEmit(it) }
                        return currentAccount
                    }
                }
                currentActiveTrades.add(renewedTrade)
                renewal.armTransition.notification?.let { _notifications.tryEmit(it) }
                return currentAccount
            }
        }

        // If eligible, automatically arm a new setup for this coin using active profile rules
        repository.pruneExpiredCoinCooldowns(now)
        val memCooldownUntil = invalidatedCooldownUntilByCoin[signal.coinId] ?: 0L
        val dbCooldownUntil = repository.getActiveCoinCooldownUntil(signal.coinId, now) ?: 0L
        val invalidatedUntil = maxOf(memCooldownUntil, dbCooldownUntil)
        if (invalidatedUntil > 0L) {
            invalidatedCooldownUntilByCoin[signal.coinId] = invalidatedUntil
        }
        if (now < invalidatedUntil || isCoinBlockedByPairLockLocked(signal.coinId, now)) {
            lastSkipReasonByCoin.update {
                it + (signal.coinId to SimSetupSkipReason.COOLDOWN_ACTIVE)
            }
            return currentAccount
        }
        val lastClosedTrade = repository.getLastClosedTradeForCoin(signal.coinId)
        val lastClosedAt = lastClosedTrade?.closedAtMillis
            ?: repository.getLastClosedTimestampForCoin(signal.coinId)
        val lastClosedWasStopLoss = lastClosedTrade?.closeReason == SimTradeCloseReason.SL_FULL
        var evaluation = SimBotEngine.evaluateSetupWithReason(
            signal = signal,
            profile = currentAccount.profile,
            activeTrades = currentActiveTrades,
            lastClosedAtMillis = lastClosedAt,
            nowMillis = now,
            lastClosedWasStopLoss = lastClosedWasStopLoss,
            executionConfig = execConfig
        )
        // P1: Preempt a stale, lower-score ARMED order if maxSameDirectionCoins blocks a superior READY setup
        if (evaluation.setup == null && evaluation.skipReason == SimSetupSkipReason.MAX_CONCURRENT_POSITIONS) {
            val staleArmed = SimBotEngine.findPreemptableArmedTrade(
                candidateSignal = signal,
                profile = currentAccount.profile,
                activeTrades = currentActiveTrades,
                nowMillis = now
            )
            if (staleArmed != null) {
                val stalePrice = lastObservedPriceByCoin[staleArmed.coinId] ?: staleArmed.lastObservedPrice
                val cancelTransition = SimBotEngine.preemptArmedTrade(
                    account = currentAccount,
                    trade = staleArmed,
                    exitPrice = stalePrice,
                    nowMillis = now,
                    replacementSymbol = signal.coinSymbol,
                    replacementScore = signal.score
                )
                if (cancelTransition != null) {
                    val oldClientId = staleArmed.clientOrderId ?: clientOrderIdByTradeId.remove(staleArmed.id)
                    if (oldClientId != null) {
                        executionGateway.cancelOrder(staleArmed.coinSymbol, oldClientId)
                    }
                    clientOrderIdByTradeId.remove(staleArmed.id)
                    repository.commitExecution(
                        account = cancelTransition.updatedAccount,
                        trade = cancelTransition.updatedTrade,
                        ledgerEntries = cancelTransition.ledgerEntries,
                        events = cancelTransition.events,
                        isNewTrade = false
                    )
                    currentAccount = cancelTransition.updatedAccount
                    currentActiveTrades.removeAll { it.id == staleArmed.id }
                    evaluation = SimBotEngine.evaluateSetupWithReason(
                        signal = signal,
                        profile = currentAccount.profile,
                        activeTrades = currentActiveTrades,
                        lastClosedAtMillis = lastClosedAt,
                        nowMillis = now,
                        lastClosedWasStopLoss = lastClosedWasStopLoss,
                        executionConfig = execConfig
                    )
                }
            }
        }
        val chosenSetup = evaluation.setup
        if (chosenSetup == null) {
            lastSkipReasonByCoin.update { it + (signal.coinId to evaluation.skipReason) }
            return currentAccount
        }

        val armedTransition = SimBotEngine.armTrade(
            account = currentAccount,
            signal = signal,
            setup = chosenSetup,
            nowMillis = now,
            executionConfig = execConfig,
            symbolFilters = symbolFilters
        )
        if (armedTransition == null) {
            lastSkipReasonByCoin.update {
                it + (signal.coinId to SimSetupSkipReason.ORDER_TOO_SMALL)
            }
            return currentAccount
        }

        lastSkipReasonByCoin.update { it - signal.coinId }
        val newTradeId = repository.commitExecution(
            account = armedTransition.updatedAccount,
            trade = armedTransition.updatedTrade,
            ledgerEntries = armedTransition.ledgerEntries,
            events = armedTransition.events,
            isNewTrade = true
        )
        val persistedTrade = armedTransition.updatedTrade.copy(id = newTradeId)
        val entryAck = submitEntryOrderToGateway(persistedTrade, now)
        if (entryAck.status == ExchangeOrderStatus.REJECTED) {
            val rejectCancel = SimBotEngine.closeTradeManually(
                account = armedTransition.updatedAccount,
                trade = persistedTrade,
                exitPrice = signal.currentPriceUsd,
                nowMillis = now
            )
            if (rejectCancel != null) {
                val rejectUntil = now + SIGNAL_INVALIDATED_COOLDOWN_MILLIS
                invalidatedCooldownUntilByCoin[signal.coinId] = rejectUntil
                repository.saveCoinCooldown(
                    coinId = signal.coinId,
                    cooldownUntilMillis = rejectUntil,
                    reason = "ENTRY_REJECTED"
                )
                repository.commitExecution(
                    account = rejectCancel.updatedAccount,
                    trade = rejectCancel.updatedTrade.copy(
                        closeReason = SimTradeCloseReason.SIGNAL_INVALIDATED,
                        clientOrderId = entryAck.clientOrderId,
                        exchangeOrderId = entryAck.exchangeOrderId
                    ),
                    ledgerEntries = rejectCancel.ledgerEntries,
                    events = listOf(
                        SimulatedTradeEvent(
                            tradeId = newTradeId,
                            type = SimTradeEventType.CANCELLED,
                            price = signal.currentPriceUsd,
                            detail = "Ordem rejeitada pela exchange (${entryAck.rejectReason ?: "REJECTED"})",
                            timestampMillis = now
                        )
                    ),
                    isNewTrade = false
                )
                currentAccount = rejectCancel.updatedAccount
                clientOrderIdByTradeId.remove(newTradeId)
            }
            lastSkipReasonByCoin.update { it + (signal.coinId to SimSetupSkipReason.ORDER_TOO_SMALL) }
            return currentAccount
        }
        val ackedTrade = persistedTrade.copy(
            clientOrderId = entryAck.clientOrderId,
            exchangeOrderId = entryAck.exchangeOrderId
        )
        repository.updateTrade(ackedTrade)
        currentAccount = armedTransition.updatedAccount
        if (ackedTrade.setupStyle.equals(SimBotEngine.STYLE_MARKET_MOMENTUM, ignoreCase = true)) {
            val instantFill = SimBotEngine.onPriceTick(
                account = armedTransition.updatedAccount,
                trade = ackedTrade,
                currentPrice = signal.currentPriceUsd,
                nowMillis = now,
                signal = signal,
                executionConfig = execConfig,
                symbolFilters = symbolFilters
            )
            if (instantFill != null) {
                repository.commitExecution(
                    account = instantFill.updatedAccount,
                    trade = instantFill.updatedTrade,
                    ledgerEntries = instantFill.ledgerEntries,
                    events = instantFill.events,
                    isNewTrade = false
                )
                currentAccount = instantFill.updatedAccount
                if (instantFill.updatedTrade.status.isActive) {
                    currentActiveTrades.add(instantFill.updatedTrade)
                }
                if (instantFill.updatedTrade.status.isPositionOpen) {
                    syncProtectiveOrdersOnGateway(instantFill.updatedTrade, symbolFilters, now)
                }
                instantFill.notification?.let { _notifications.tryEmit(it) }
                return currentAccount
            }
        }
        currentActiveTrades.add(ackedTrade)
        armedTransition.notification?.let { _notifications.tryEmit(it) }
        return currentAccount
    }

    suspend fun closeTradeManually(tradeId: Long, fallbackMarketPrice: Double? = null) {
        evalMutex.withLock {
            val currentAccount = repository.getAccount() ?: return@withLock
            val trade = repository.getTradeById(tradeId) ?: return@withLock
            val price = fallbackMarketPrice?.takeIf { it.isFinite() && it > 0.0 }
                ?: lastObservedPriceByCoin[trade.coinId]
                ?: trade.lastObservedPrice
            val transition = SimBotEngine.closeTradeManually(
                account = currentAccount,
                trade = trade,
                exitPrice = price,
                nowMillis = System.currentTimeMillis()
            ) ?: return@withLock

            clientOrderIdByTradeId.remove(tradeId)?.let { clientId ->
                executionGateway.cancelOrder(trade.coinSymbol, clientId)
            }
            repository.commitExecution(
                account = transition.updatedAccount,
                trade = transition.updatedTrade,
                ledgerEntries = transition.ledgerEntries,
                events = transition.events,
                isNewTrade = false
            )
            lastExcursionPersistAt.remove(tradeId)
            transition.notification?.let { _notifications.tryEmit(it) }
        }
    }

    /**
     * Real-exchange panic/emergency liquidation of a single open position (`reduceOnly = true`
     * market exit). Keeps routine [closeTradeManually] strictly limited to pending ARMED orders.
     */
    suspend fun emergencyCloseTrade(tradeId: Long, fallbackMarketPrice: Double? = null) {
        evalMutex.withLock {
            val currentAccount = repository.getAccount() ?: return@withLock
            val trade = repository.getTradeById(tradeId) ?: return@withLock
            val price = fallbackMarketPrice?.takeIf { it.isFinite() && it > 0.0 }
                ?: lastObservedPriceByCoin[trade.coinId]
                ?: trade.lastObservedPrice
            val now = System.currentTimeMillis()
            val execConfig = executionGateway.executionConfig
            val filters = if (execConfig.enforceSymbolFilters) {
                executionGateway.resolveSymbolFilters(
                    coinSymbol = trade.coinSymbol,
                    referencePrice = price,
                    availableEquityUsd = currentAccount.totalRealizedEquityUsd
                )
            } else {
                null
            }
            val transition = SimBotEngine.emergencyClosePosition(
                account = currentAccount,
                trade = trade,
                marketPrice = price,
                nowMillis = now,
                executionConfig = execConfig,
                symbolFilters = filters
            ) ?: return@withLock

            executionGateway.submitOrder(
                ExchangeOrderRequest(
                    clientOrderId = executionGateway.generateClientOrderId(trade.coinSymbol, "EMERG", now),
                    coinId = trade.coinId,
                    symbol = trade.coinSymbol,
                    side = ExchangeExecutionMath.exitSideFor(trade.direction),
                    orderType = ExchangeOrderType.MARKET,
                    quantity = trade.remainingQuantity,
                    price = price,
                    reduceOnly = true,
                    postOnly = false,
                    timestampMillis = now
                )
            )
            clearProtectiveOrdersOnGateway(trade, now)
            repository.commitExecution(
                account = transition.updatedAccount,
                trade = transition.updatedTrade,
                ledgerEntries = transition.ledgerEntries,
                events = transition.events,
                isNewTrade = false
            )
            lastExcursionPersistAt.remove(tradeId)
            adverseFlowStreakByTrade.remove(tradeId)
            transition.notification?.let { _notifications.tryEmit(it) }
        }
    }

    /**
     * Global emergency kill-switch: cancels all pending ARMED orders, liquidates all OPEN /
     * PARTIAL_TP1 positions at market (`reduceOnly = true`), and pauses the bot under USER reason.
     */
    suspend fun emergencyCloseAllPositions() {
        evalMutex.withLock {
            var currentAccount = repository.getAccount() ?: return@withLock
            val active = repository.getActiveTrades()
            val now = System.currentTimeMillis()
            val execConfig = executionGateway.executionConfig
            active.forEach { trade ->
                val price = lastObservedPriceByCoin[trade.coinId] ?: trade.lastObservedPrice
                val transition = if (trade.status == SimTradeStatus.ARMED) {
                    clientOrderIdByTradeId.remove(trade.id)?.let { clientId ->
                        executionGateway.cancelOrder(trade.coinSymbol, clientId)
                    }
                    SimBotEngine.closeTradeManually(currentAccount, trade, price, now)
                } else {
                    val filters = if (execConfig.enforceSymbolFilters) {
                        executionGateway.resolveSymbolFilters(
                            coinSymbol = trade.coinSymbol,
                            referencePrice = price,
                            availableEquityUsd = currentAccount.totalRealizedEquityUsd
                        )
                    } else {
                        null
                    }
                    executionGateway.submitOrder(
                        ExchangeOrderRequest(
                            clientOrderId = executionGateway.generateClientOrderId(trade.coinSymbol, "PANIC", now),
                            coinId = trade.coinId,
                            symbol = trade.coinSymbol,
                            side = ExchangeExecutionMath.exitSideFor(trade.direction),
                            orderType = ExchangeOrderType.MARKET,
                            quantity = trade.remainingQuantity,
                            price = price,
                            reduceOnly = true,
                            postOnly = false,
                            timestampMillis = now
                        )
                    )
                    clearProtectiveOrdersOnGateway(trade, now)
                    SimBotEngine.emergencyClosePosition(
                        account = currentAccount,
                        trade = trade,
                        marketPrice = price,
                        nowMillis = now,
                        executionConfig = execConfig,
                        symbolFilters = filters
                    )
                } ?: return@forEach

                repository.commitExecution(
                    account = transition.updatedAccount,
                    trade = transition.updatedTrade,
                    ledgerEntries = transition.ledgerEntries,
                    events = transition.events,
                    isNewTrade = false
                )
                currentAccount = transition.updatedAccount
                lastExcursionPersistAt.remove(trade.id)
                adverseFlowStreakByTrade.remove(trade.id)
            }
            pauseBotLocked(SimBotPauseReason.USER)
        }
    }

    private suspend fun evaluateAndPersistPairLocksLocked(
        account: SimBotAccount,
        activeTrades: List<SimulatedTrade>,
        nowMillis: Long
    ) {
        repository.pruneExpiredPairLocks(nowMillis)
        val existingLocks = repository.getActivePairLocks(nowMillis)
        val lookbackStart = nowMillis - SimBotProtectionEngine.maxLookbackWindowMillis(account.profile)
        val closedFromDb = repository.getClosedTradesSince(lookbackStart)
        val combinedClosed = if (closedFromDb.isNotEmpty()) {
            closedFromDb
        } else {
            allTrades.value.filter { !it.isArchivedSession && it.status == SimTradeStatus.CLOSED }
        }
        val newLocks = SimBotProtectionEngine.evaluateNewLocks(
            profile = account.profile,
            account = account,
            closedTrades = combinedClosed,
            activeTrades = activeTrades,
            existingLocks = existingLocks,
            lastObservedPricesByCoin = lastObservedPriceByCoin,
            nowMillis = nowMillis
        )
        newLocks.forEach { lock ->
            repository.savePairLock(lock)
        }
    }

    private suspend fun isCoinBlockedByPairLockLocked(
        coinId: String,
        nowMillis: Long
    ): Boolean {
        repository.pruneExpiredPairLocks(nowMillis)
        val activeLocks = repository.getActivePairLocks(nowMillis)
        return SimBotProtectionEngine.activeLockFor(
            coinId = coinId,
            locks = activeLocks,
            nowMillis = nowMillis
        ) != null
    }

    private suspend fun triggerDailyLossKillSwitchIfBreachedLocked(
        account: SimBotAccount,
        coinId: String,
        nowMillis: Long,
        activeTrades: List<SimulatedTrade>
    ): Boolean {
        val execConfig = executionGateway.executionConfig
        if (!execConfig.enableDailyLossKillSwitch) return false
        val rollingWindowStart = nowMillis - (24L * 60L * 60L * 1000L)
        val closedFromDb = repository.getClosedTradesSince(rollingWindowStart)
        val combinedClosed = if (closedFromDb.isNotEmpty()) {
            closedFromDb
        } else {
            allTrades.value.filter { !it.isArchivedSession && it.status == SimTradeStatus.CLOSED }
        }
        val status = SimBotEngine.evaluateDailyLossKillSwitch(
            account = account,
            allTrades = combinedClosed,
            nowMillis = nowMillis,
            executionConfig = execConfig,
            activeTrades = activeTrades,
            lastObservedPricesByCoin = lastObservedPriceByCoin
        )
        if (!status.isBreached) return false

        lastSkipReasonByCoin.update { it + (coinId to SimSetupSkipReason.DAILY_LOSS_LIMIT_REACHED) }
        pauseBotLocked(SimBotPauseReason.DAILY_LOSS_LIMIT)
        _notifications.tryEmit(
            SimBotNotificationEvent.DailyLossLimitReached(
                dailyLossPct = status.dailyLossPct,
                limitPct = status.limitPct
            )
        )
        return true
    }

    private suspend fun submitEntryOrderToGateway(
        trade: SimulatedTrade,
        nowMillis: Long
    ): ExchangeOrderAck {
        val orderType = when {
            trade.setupStyle.equals(SimBotEngine.STYLE_MARKET_MOMENTUM, ignoreCase = true) -> ExchangeOrderType.MARKET
            trade.setupStyle.equals(SimBotEngine.STYLE_BREAKOUT_MOMENTUM, ignoreCase = true) -> ExchangeOrderType.STOP_MARKET
            else -> ExchangeOrderType.LIMIT
        }
        val clientId = executionGateway.generateClientOrderId(trade.coinSymbol, "ENTRY", nowMillis)
        clientOrderIdByTradeId[trade.id] = clientId
        return executionGateway.submitOrder(
            ExchangeOrderRequest(
                clientOrderId = clientId,
                coinId = trade.coinId,
                symbol = trade.coinSymbol,
                side = ExchangeExecutionMath.entrySideFor(trade.direction),
                orderType = orderType,
                quantity = trade.initialQuantity,
                price = if (orderType == ExchangeOrderType.LIMIT || orderType == ExchangeOrderType.MARKET) trade.entryTriggerPrice else null,
                stopPrice = if (orderType == ExchangeOrderType.STOP_MARKET) trade.entryTriggerPrice else null,
                reduceOnly = false,
                postOnly = orderType == ExchangeOrderType.LIMIT,
                timestampMillis = nowMillis
            )
        )
    }

    private suspend fun syncProtectiveOrdersOnGateway(
        trade: SimulatedTrade,
        filters: br.com.terras.app.simbot.domain.ExchangeSymbolFilters?,
        nowMillis: Long
    ) {
        val (tp1Qty, tp2Qty) = if (!trade.tp1Hit) {
            if (filters != null) {
                filters.sanitizeTp1Split(
                    totalQty = trade.remainingQuantity,
                    desiredTp1Fraction = trade.tp1Fraction,
                    tp1Price = trade.target1Price,
                    tp2Price = trade.target2Price
                )
            } else {
                val q1 = (trade.initialQuantity * trade.tp1Fraction).coerceAtMost(trade.remainingQuantity)
                q1 to (trade.remainingQuantity - q1).coerceAtLeast(0.0)
            }
        } else {
            0.0 to trade.remainingQuantity
        }
        val acks = executionGateway.syncProtectiveOrders(
            coinId = trade.coinId,
            symbol = trade.coinSymbol,
            direction = trade.direction,
            remainingQty = trade.remainingQuantity,
            stopLossPrice = trade.currentStopLossPrice,
            tp1Price = if (!trade.tp1Hit && tp1Qty > 0.0) trade.target1Price else null,
            tp1Qty = tp1Qty,
            tp2Price = trade.target2Price,
            tp2Qty = tp2Qty,
            timestampMillis = nowMillis
        )
        // P1 safety net: never leave an open position unprotected if the exchange rejects the SL order.
        val stopRejected = acks.any { ack ->
            ack.status == ExchangeOrderStatus.REJECTED && ack.clientOrderId.contains("_SL_")
        }
        if (stopRejected) {
            emergencyCloseUnprotectedTradeLocked(trade, filters, nowMillis)
        }
    }

    private suspend fun emergencyCloseUnprotectedTradeLocked(
        trade: SimulatedTrade,
        filters: br.com.terras.app.simbot.domain.ExchangeSymbolFilters?,
        nowMillis: Long
    ) {
        val account = repository.getAccount() ?: return
        val price = lastObservedPriceByCoin[trade.coinId] ?: trade.lastObservedPrice
        val transition = SimBotEngine.emergencyClosePosition(
            account = account,
            trade = trade,
            marketPrice = price,
            nowMillis = nowMillis,
            executionConfig = executionGateway.executionConfig,
            symbolFilters = filters
        ) ?: return
        executionGateway.submitOrder(
            ExchangeOrderRequest(
                clientOrderId = executionGateway.generateClientOrderId(trade.coinSymbol, "PANIC", nowMillis),
                coinId = trade.coinId,
                symbol = trade.coinSymbol,
                side = ExchangeExecutionMath.exitSideFor(trade.direction),
                orderType = ExchangeOrderType.MARKET,
                quantity = trade.remainingQuantity,
                price = price,
                reduceOnly = true,
                postOnly = false,
                timestampMillis = nowMillis
            )
        )
        clearProtectiveOrdersOnGateway(trade, nowMillis)
        repository.commitExecution(
            account = transition.updatedAccount,
            trade = transition.updatedTrade,
            ledgerEntries = transition.ledgerEntries,
            events = transition.events + SimulatedTradeEvent(
                tradeId = trade.id,
                type = SimTradeEventType.STOP_LOSS_HIT,
                price = price,
                detail = "Fechamento de emergência: ordem de Stop protetivo rejeitada",
                timestampMillis = nowMillis
            ),
            isNewTrade = false
        )
        lastExcursionPersistAt.remove(trade.id)
        adverseFlowStreakByTrade.remove(trade.id)
        transition.notification?.let { _notifications.tryEmit(it) }
    }

    private suspend fun clearProtectiveOrdersOnGateway(trade: SimulatedTrade, nowMillis: Long) {
        executionGateway.syncProtectiveOrders(
            coinId = trade.coinId,
            symbol = trade.coinSymbol,
            direction = trade.direction,
            remainingQty = 0.0,
            stopLossPrice = 0.0,
            tp1Price = null,
            tp1Qty = 0.0,
            tp2Price = 0.0,
            tp2Qty = 0.0,
            timestampMillis = nowMillis
        )
    }

    suspend fun resetAccount(
        newInitialEquityUsd: Double,
        newProfile: SimBotRiskProfile,
        keepReportHistory: Boolean = false
    ) {
        evalMutex.withLock {
            val now = System.currentTimeMillis()
            val sanitizedEquity = newInitialEquityUsd.takeIf { it.isFinite() && it > 0.0 }
                ?: SIM_BOT_DEFAULT_INITIAL_EQUITY_USD
            val newAccount = SimBotAccount(
                id = 1L,
                initialEquityUsd = sanitizedEquity,
                cashAvailableUsd = sanitizedEquity,
                reservedMarginUsd = 0.0,
                realizedPnlUsd = 0.0,
                profile = newProfile,
                status = SimBotAccountStatus.PAUSED,
                pauseReason = SimBotPauseReason.USER,
                lastActiveAtMillis = null,
                updatedAtMillis = now
            )
            val ledger = SimulatedLedgerEntry(
                tradeId = null,
                coinId = "account",
                coinSymbol = "USD",
                type = SimLedgerEntryType.RESET_ACCOUNT,
                direction = null,
                quantity = 0.0,
                unitPrice = 1.0,
                notionalUsd = sanitizedEquity,
                feeUsd = 0.0,
                realizedPnlUsd = 0.0,
                timestampMillis = now,
                note = "Reset ${newProfile.storageKey}"
            )
            lastExcursionPersistAt.clear()
            adverseFlowStreakByTrade.clear()
            invalidatedCooldownUntilByCoin.clear()
            repository.clearAllCoinCooldowns()
            clientOrderIdByTradeId.clear()
            lastSkipReasonByCoin.value = emptyMap()
            repository.resetSession(
                newAccount = newAccount,
                resetLedgerEntry = ledger,
                keepReportHistory = keepReportHistory
            )
        }
    }

    companion object {
        private const val ADVERSE_FLOW_SUSTAIN_MILLIS = 30_000L
        private const val SIGNAL_INVALIDATED_COOLDOWN_MILLIS = 60_000L
        private const val SNAPSHOT_CASH_TOLERANCE_PCT = 0.01
    }
}
