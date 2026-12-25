package br.com.terras.app.cryptotrend.simbot

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import androidx.core.content.ContextCompat
import br.com.terras.app.simbot.binance.execution.BinanceLiveMarketCoordinator
import br.com.terras.app.simbot.binance.execution.BinanceLiveSessionCoordinator
import br.com.terras.app.simbot.session.SimBotMarketCoordinator
import br.com.terras.app.simbot.session.SimBotSessionManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Bridges [SimBotSessionManager.isBotActive] and [BinanceLiveSessionCoordinator.vaultState]
 * to [SimBotForegroundService] and ensures both [SimBotMarketCoordinator] and
 * [BinanceLiveMarketCoordinator] are active at application startup.
 */
@Singleton
class SimBotServiceController @Inject constructor(
    @ApplicationContext private val context: Context,
    private val simBotSessionManager: SimBotSessionManager,
    private val simBotMarketCoordinator: SimBotMarketCoordinator,
    private val binanceLiveSessionCoordinator: BinanceLiveSessionCoordinator,
    private val binanceLiveMarketCoordinator: BinanceLiveMarketCoordinator
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val observing = AtomicBoolean(false)

    @Volatile
    private var lastStartDispatchUptimeMs: Long = 0L

    private fun isAnyBotActive(): Boolean =
        simBotSessionManager.isBotActive.value ||
            (binanceLiveSessionCoordinator.vaultState.value.let { it.isConfigured && it.isLiveBotActive })

    fun startObserving() {
        simBotMarketCoordinator.ensureStarted()
        binanceLiveMarketCoordinator.ensureStarted()
        if (!observing.compareAndSet(false, true)) return
        scope.launch {
            combine(
                simBotSessionManager.isBotActive,
                binanceLiveSessionCoordinator.vaultState
            ) { simActive, binanceVault ->
                simActive || (binanceVault.isConfigured && binanceVault.isLiveBotActive)
            }
                .distinctUntilChanged()
                .collect { anyActive ->
                    if (anyActive) {
                        startForegroundServiceSafe()
                    } else {
                        stopForegroundServiceSafe()
                    }
                }
        }
    }

    fun syncIfNeeded() {
        simBotMarketCoordinator.ensureStarted()
        binanceLiveMarketCoordinator.ensureStarted()
        if (!isAnyBotActive()) return
        val elapsed = SystemClock.uptimeMillis() - lastStartDispatchUptimeMs
        if (lastStartDispatchUptimeMs != 0L && elapsed < START_DEDUPE_WINDOW_MS) return
        startForegroundServiceSafe(SimBotForegroundService.ACTION_START_BOT)
    }

    fun refreshNotification() {
        if (isAnyBotActive()) {
            startForegroundServiceSafe(SimBotForegroundService.ACTION_REFRESH_NOTIFICATION)
        }
    }

    private fun startForegroundServiceSafe(action: String = SimBotForegroundService.ACTION_START_BOT) {
        val intent = Intent(context, SimBotForegroundService::class.java).apply {
            this.action = action
        }
        val started = runCatching {
            ContextCompat.startForegroundService(context, intent)
        }.onFailure { error ->
            android.util.Log.w("SimBotServiceCtrl", "Failed to start SimBotForegroundService ($action)", error)
        }.isSuccess

        if (started) {
            lastStartDispatchUptimeMs = SystemClock.uptimeMillis()
        }
        simBotSessionManager.setBackgroundServiceActive(started)
    }

    private fun stopForegroundServiceSafe() {
        lastStartDispatchUptimeMs = 0L
        simBotSessionManager.setBackgroundServiceActive(false)
        runCatching {
            context.stopService(Intent(context, SimBotForegroundService::class.java))
        }
    }

    companion object {
        private const val START_DEDUPE_WINDOW_MS = 1_500L
    }
}
