package br.com.terras.app.simbot.binance.execution

import br.com.terras.app.market.analysis.TradingHorizon
import br.com.terras.app.market.hub.MarketStreamHub
import br.com.terras.app.market.model.MarketCoinTarget
import br.com.terras.app.simbot.binance.network.BinanceUserDataStreamClient
import br.com.terras.app.simbot.session.SimBotMarketCoordinator.Companion.toSimConfluenceSignalInput
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Connects [MarketStreamHub] and [BinanceUserDataStreamClient] to [BinanceLiveExecutionManager]
 * whenever the user's Binance Live bot is active. Cancels every stream subscription immediately
 * when Live entries are paused or credentials are revoked.
 */
@Singleton
class BinanceLiveMarketCoordinator @Inject constructor(
    private val sessionCoordinator: BinanceLiveSessionCoordinator,
    private val executionManager: BinanceLiveExecutionManager,
    private val userDataStreamClient: BinanceUserDataStreamClient,
    private val marketStreamHub: MarketStreamHub
) {
    internal var coordinatorScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    internal var nowProvider: () -> Long = { System.currentTimeMillis() }

    private val started = AtomicBoolean(false)
    private val jobsLock = Any()
    private val coinJobs = HashMap<String, Job>()
    private var supervisorJob: Job? = null
    private var executionReportJob: Job? = null
    private var reconcileLoopJob: Job? = null

    private val _activeStreamCoinIds = MutableStateFlow<Set<String>>(emptySet())
    val activeStreamCoinIds: StateFlow<Set<String>> = _activeStreamCoinIds.asStateFlow()

    fun ensureStarted() {
        if (!started.compareAndSet(false, true)) return
        executionReportJob = coordinatorScope.launch {
            userDataStreamClient.executionReports.collect {
                if (!sessionCoordinator.vaultState.value.isConfigured) return@collect
                sessionCoordinator.reconcileNow()
                executionManager.reconcileActiveTradesWithExchange(nowProvider())
            }
        }
        supervisorJob = coordinatorScope.launch {
            sessionCoordinator.vaultState
                .map { state ->
                    if (state.isConfigured && state.isLiveBotActive) state.trackedCoins else emptyList()
                }
                .distinctUntilChanged()
                .collect { desiredTargets ->
                    if (desiredTargets.isNotEmpty()) {
                        sessionCoordinator.ensureStreamRunning()
                        sessionCoordinator.reconcileNow()
                        executionManager.reconcileActiveTradesWithExchange(nowProvider())
                        startReconcileLoopIfNeeded()
                    } else {
                        stopReconcileLoop()
                    }
                    syncCoinCollectors(desiredTargets)
                }
        }
    }

    fun stopAll() {
        started.set(false)
        supervisorJob?.cancel()
        supervisorJob = null
        executionReportJob?.cancel()
        executionReportJob = null
        stopReconcileLoop()
        synchronized(jobsLock) {
            coinJobs.values.forEach { it.cancel() }
            coinJobs.clear()
            _activeStreamCoinIds.value = emptySet()
        }
    }

    private fun startReconcileLoopIfNeeded() {
        if (reconcileLoopJob?.isActive == true) return
        reconcileLoopJob = coordinatorScope.launch {
            while (isActive) {
                delay(RECONCILE_INTERVAL_MS)
                val vault = sessionCoordinator.vaultState.value
                if (!vault.isConfigured || !vault.isLiveBotActive) continue
                sessionCoordinator.reconcileNow()
                executionManager.reconcileActiveTradesWithExchange(nowProvider())
            }
        }
    }

    private fun stopReconcileLoop() {
        reconcileLoopJob?.cancel()
        reconcileLoopJob = null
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
                            executionManager.onSignalAndPriceUpdate(input)
                        }
                    }
                }
            }

            _activeStreamCoinIds.value = coinJobs.keys.toSet()
        }
    }

    companion object {
        private const val RECONCILE_INTERVAL_MS = 30_000L
    }
}
