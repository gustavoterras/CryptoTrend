package br.com.terras.app.simbot.session

import br.com.terras.app.market.model.MarketCoinTarget
import br.com.terras.app.simbot.data.SimBotRepository
import br.com.terras.app.simbot.domain.SIM_BOT_DEFAULT_INITIAL_EQUITY_USD
import br.com.terras.app.simbot.domain.SIM_BOT_MAX_MONITORED_COINS
import br.com.terras.app.simbot.domain.SimBotAccount
import br.com.terras.app.simbot.domain.SimBotAccountStatus
import br.com.terras.app.simbot.domain.SimBotChartMarker
import br.com.terras.app.simbot.domain.SimBotChartOverlay
import br.com.terras.app.simbot.domain.SimBotEngine
import br.com.terras.app.simbot.domain.SimBotNotificationEvent
import br.com.terras.app.simbot.domain.SimBotPauseReason
import br.com.terras.app.simbot.domain.SimBotRiskProfile
import br.com.terras.app.simbot.domain.SimConfluenceSignalInput
import br.com.terras.app.simbot.domain.SimLedgerEntryType
import br.com.terras.app.simbot.domain.SimTradeCloseReason
import br.com.terras.app.simbot.domain.SimTradeEventType
import br.com.terras.app.simbot.domain.SimTradeStatus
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
    private val trackedCoinsStore: SimBotTrackedCoinsStore = InMemorySimBotTrackedCoinsStore()
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val evalMutex = Mutex()
    private val isAppInForeground = AtomicBoolean(false)
    private val isBackgroundServiceActive = AtomicBoolean(false)
    private val lastExcursionPersistAt = ConcurrentHashMap<Long, Long>()
    private val adverseFlowStreakByTrade = ConcurrentHashMap<Long, Pair<Long, Int>>()
    private val lastObservedPriceByCoin = ConcurrentHashMap<String, Double>()
    private val invalidatedCooldownUntilByCoin = ConcurrentHashMap<String, Long>()
    private val lastSkipReasonByCoin = MutableStateFlow<Map<String, br.com.terras.app.simbot.domain.SimSetupSkipReason?>>(emptyMap())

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

    fun observeChartOverlayForCoin(coinId: String): Flow<SimBotChartOverlay> = combine(
        repository.observeTradesByCoin(coinId),
        isBotActive,
        lastSkipReasonByCoin
    ) { trades, active, skipReasons ->
        val currentSessionTrades = trades.filter { !it.isArchivedSession }
        val activeTrade = currentSessionTrades.firstOrNull { it.status.isActive }
        val markers = buildChartMarkers(currentSessionTrades)
        SimBotChartOverlay(
            activeTrade = activeTrade,
            markers = markers,
            isBotActive = active,
            lastSkipReason = if (activeTrade == null) skipReasons[coinId] else null
        )
    }

    private fun buildChartMarkers(trades: List<SimulatedTrade>): List<SimBotChartMarker> {
        val result = ArrayList<SimBotChartMarker>(trades.size * 3)
        trades.forEach { t ->
            val enteredAt = t.enteredAtMillis
            if (enteredAt != null) {
                result.add(
                    SimBotChartMarker(
                        tradeId = t.id,
                        timestampMillis = enteredAt,
                        price = t.avgEntryPrice,
                        label = "SIM ${if (t.direction.name == "LONG") "L" else "S"}",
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
                    SimTradeCloseReason.TP1_BE, SimTradeCloseReason.DEFENSIVE_BE -> "BE"
                    SimTradeCloseReason.TP1_SL, SimTradeCloseReason.SL_FULL -> "SL"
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
        if (existing.pauseReason == SimBotPauseReason.USER) return false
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

    suspend fun onSignalAndPriceUpdate(signal: SimConfluenceSignalInput) {
        if (!signal.currentPriceUsd.isFinite() || signal.currentPriceUsd <= 0.0) return
        lastObservedPriceByCoin[signal.coinId] = signal.currentPriceUsd

        evalMutex.withLock {
            var currentAccount = repository.getAccount() ?: return@withLock
            if (currentAccount.status != SimBotAccountStatus.ACTIVE) return@withLock

            val now = signal.timestampMillis
            val currentActiveTrades = repository.getActiveTrades().toMutableList()

            // 1. Evaluate all active trades matching this coin for entry fills, SL, TP1, TP2, BE, on-chain defense, MFE/MAE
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
                    adverseFlowSustained = adverseFlowSustained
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
                    val idx = currentActiveTrades.indexOfFirst { it.id == trade.id }
                    if (idx >= 0) {
                        if (transition.updatedTrade.status.isActive) {
                            currentActiveTrades[idx] = transition.updatedTrade
                        } else {
                            currentActiveTrades.removeAt(idx)
                            lastExcursionPersistAt.remove(trade.id)
                            adverseFlowStreakByTrade.remove(trade.id)
                            if (
                                transition.updatedTrade.status == SimTradeStatus.CANCELLED &&
                                transition.updatedTrade.closeReason == SimTradeCloseReason.SIGNAL_INVALIDATED
                            ) {
                                invalidatedCooldownUntilByCoin[signal.coinId] =
                                    now + SIGNAL_INVALIDATED_COOLDOWN_MILLIS
                            }
                        }
                    }
                    transition.notification?.let { _notifications.tryEmit(it) }
                }
            }

            // 2. If an ARMED order exists on this coin, renew it if price drifted away and signals offer a closer valid entry (or reversed direction)
            val existingArmed = currentActiveTrades.firstOrNull {
                it.coinId == signal.coinId && it.status == SimTradeStatus.ARMED
            }
            if (existingArmed != null) {
                val renewal = SimBotEngine.evaluateArmedOrderRenewal(
                    account = currentAccount,
                    existingTrade = existingArmed,
                    signal = signal,
                    activeTrades = currentActiveTrades,
                    nowMillis = now
                )
                if (renewal != null) {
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
                    repository.commitExecution(
                        account = renewal.armTransition.updatedAccount,
                        trade = renewal.armTransition.updatedTrade,
                        ledgerEntries = renewal.armTransition.ledgerEntries,
                        events = renewal.armTransition.events,
                        isNewTrade = true
                    )
                    renewal.armTransition.notification?.let { _notifications.tryEmit(it) }
                    return@withLock
                }
            }

            // 3. If eligible, automatically arm a new setup for this coin using active profile rules
            val invalidatedUntil = invalidatedCooldownUntilByCoin[signal.coinId] ?: 0L
            if (now < invalidatedUntil) {
                lastSkipReasonByCoin.update {
                    it + (signal.coinId to br.com.terras.app.simbot.domain.SimSetupSkipReason.COOLDOWN_ACTIVE)
                }
                return@withLock
            }
            val lastClosedTrade = repository.getLastClosedTradeForCoin(signal.coinId)
            val lastClosedAt = lastClosedTrade?.closedAtMillis
                ?: repository.getLastClosedTimestampForCoin(signal.coinId)
            val lastClosedWasStopLoss = lastClosedTrade?.closeReason ==
                br.com.terras.app.simbot.domain.SimTradeCloseReason.SL_FULL
            val evaluation = SimBotEngine.evaluateSetupWithReason(
                signal = signal,
                profile = currentAccount.profile,
                activeTrades = currentActiveTrades,
                lastClosedAtMillis = lastClosedAt,
                nowMillis = now,
                lastClosedWasStopLoss = lastClosedWasStopLoss
            )
            val chosenSetup = evaluation.setup
            if (chosenSetup == null) {
                lastSkipReasonByCoin.update { it + (signal.coinId to evaluation.skipReason) }
                return@withLock
            }

            val armedTransition = SimBotEngine.armTrade(
                account = currentAccount,
                signal = signal,
                setup = chosenSetup,
                nowMillis = now
            )
            if (armedTransition == null) {
                lastSkipReasonByCoin.update {
                    it + (signal.coinId to br.com.terras.app.simbot.domain.SimSetupSkipReason.ORDER_TOO_SMALL)
                }
                return@withLock
            }

            lastSkipReasonByCoin.update { it - signal.coinId }
            repository.commitExecution(
                account = armedTransition.updatedAccount,
                trade = armedTransition.updatedTrade,
                ledgerEntries = armedTransition.ledgerEntries,
                events = armedTransition.events,
                isNewTrade = true
            )
            armedTransition.notification?.let { _notifications.tryEmit(it) }
        }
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

    suspend fun resetAccount(
        newInitialEquityUsd: Double,
        newProfile: SimBotRiskProfile,
        keepReportHistory: Boolean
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
    }
}
