package br.com.terras.app.simbot.session

import br.com.terras.app.market.analysis.EntrySetupDirection
import br.com.terras.app.market.analysis.TradingHorizon
import br.com.terras.app.market.hub.MarketStreamHub
import br.com.terras.app.market.model.MarketCoinStreamState
import br.com.terras.app.market.model.MarketCoinTarget
import br.com.terras.app.simbot.domain.SimConfluenceSignalInput
import br.com.terras.app.simbot.domain.SimPillarSnapshot
import br.com.terras.app.simbot.domain.SimSetupCandidateInput
import br.com.terras.app.simbot.domain.SimTradeDirection
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Connects [MarketStreamHub] directly to [SimBotSessionManager] so the simulation bot receives
 * live prices and 5-pillar confluence updates continuously — regardless of which screen or tab
 * is currently visible, and while the app is minimized inside the foreground service.
 *
 * When the bot is paused, every hub subscription held by this coordinator is canceled immediately.
 */
@Singleton
class SimBotMarketCoordinator @Inject constructor(
    private val sessionManager: SimBotSessionManager,
    private val marketStreamHub: MarketStreamHub
) {
    internal var coordinatorScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    internal var nowProvider: () -> Long = { System.currentTimeMillis() }

    private val started = AtomicBoolean(false)
    private val jobsLock = Any()
    private val coinJobs = HashMap<String, Job>()
    private var supervisorJob: Job? = null

    private val _activeStreamCoinIds = MutableStateFlow<Set<String>>(emptySet())
    val activeStreamCoinIds: StateFlow<Set<String>> = _activeStreamCoinIds.asStateFlow()

    fun ensureStarted() {
        if (!started.compareAndSet(false, true)) return
        supervisorJob = coordinatorScope.launch {
            combine(
                sessionManager.isBotActive,
                sessionManager.trackedCoins
            ) { isActive, targets ->
                if (!isActive) emptyList() else targets
            }
                .distinctUntilChanged()
                .collect { desiredTargets ->
                    syncCoinCollectors(desiredTargets)
                }
        }
    }

    fun stopAll() {
        started.set(false)
        supervisorJob?.cancel()
        supervisorJob = null
        synchronized(jobsLock) {
            coinJobs.values.forEach { it.cancel() }
            coinJobs.clear()
            _activeStreamCoinIds.value = emptySet()
        }
    }

    private fun syncCoinCollectors(desiredTargets: List<MarketCoinTarget>) {
        val desiredById = LinkedHashMap<String, MarketCoinTarget>()
        for (target in desiredTargets) {
            val key = target.coinId.trim().lowercase(Locale.US)
            if (key.isNotEmpty()) {
                desiredById[key] = target.copy(coinId = key)
            }
        }

        synchronized(jobsLock) {
            val removedIds = coinJobs.keys.filter { it !in desiredById }
            for (id in removedIds) {
                coinJobs.remove(id)?.cancel()
            }

            for ((id, target) in desiredById) {
                val existing = coinJobs[id]
                if (existing == null || !existing.isActive) {
                    coinJobs[id] = coordinatorScope.launch {
                        marketStreamHub.observeCoinStream(
                            target = target,
                            horizon = TradingHorizon.SHORT_TERM,
                            includeFullPillars = true
                        ).collect { streamState ->
                            val input = streamState.toSimConfluenceSignalInput(
                                fallbackTarget = target,
                                nowMillis = nowProvider()
                            ) ?: return@collect
                            sessionManager.onSignalAndPriceUpdate(input)
                        }
                    }
                }
            }

            _activeStreamCoinIds.value = coinJobs.keys.toSet()
        }
    }

    companion object {
        internal fun MarketCoinStreamState.toSimConfluenceSignalInput(
            fallbackTarget: MarketCoinTarget,
            nowMillis: Long = System.currentTimeMillis()
        ): SimConfluenceSignalInput? {
            if (!spotPriceUsd.isFinite() || spotPriceUsd <= 0.0) return null
            val result = confluenceResult ?: return null
            val resolvedCoinId = coinId.ifBlank { fallbackTarget.coinId }.trim().lowercase(Locale.US)
            if (resolvedCoinId.isEmpty()) return null

            val resolvedSymbol = symbol.ifBlank { fallbackTarget.symbol }.trim().uppercase(Locale.US)
            val resolvedName = name.ifBlank { fallbackTarget.name.ifBlank { resolvedSymbol } }
            val resolvedImage = imageUrl.ifBlank { fallbackTarget.imageUrl }

            return SimConfluenceSignalInput(
                coinId = resolvedCoinId,
                coinSymbol = resolvedSymbol,
                coinName = resolvedName,
                coinImageUrl = resolvedImage,
                currentPriceUsd = spotPriceUsd,
                timestampMillis = nowMillis,
                horizon = result.horizon.name,
                score = result.score,
                verdict = result.verdict.name,
                agreementPercent = result.agreementPercent,
                marketRegime = result.entryPlan.marketRegime.name,
                higherTimeframeTrend = result.entryPlan.higherTimeframeTrend.name,
                atrPercent = result.entryPlan.atrPercent,
                vwapPrice = result.entryPlan.vwapPrice,
                smartAlerts = result.entryPlan.smartAlerts.map { it.name },
                pillars = result.pillars.map { p ->
                    SimPillarSnapshot(
                        type = p.type.name,
                        isAvailable = p.isAvailable,
                        score = p.score,
                        baseWeightPercent = p.baseWeightPercent,
                        effectiveWeightPercent = p.effectiveWeightPercent
                    )
                },
                setups = result.entryPlan.setups.map { s ->
                    SimSetupCandidateInput(
                        style = s.style.name,
                        direction = if (s.direction == EntrySetupDirection.SHORT) {
                            SimTradeDirection.SHORT
                        } else {
                            SimTradeDirection.LONG
                        },
                        status = s.status.name,
                        entryLow = s.entryLow,
                        entryHigh = s.entryHigh,
                        entryTriggerPrice = s.entryTriggerPrice,
                        stopLossPrice = s.stopLossPrice,
                        target1Price = s.target1Price,
                        target2Price = s.target2Price,
                        riskRewardRatio = s.riskRewardRatio,
                        anchor = s.anchor.name,
                        isRecommended = s.isRecommended
                    )
                },
                hasConflict = result.hasConflict,
                isLoadingInitial = result.isLoadingInitial
            )
        }
    }
}
