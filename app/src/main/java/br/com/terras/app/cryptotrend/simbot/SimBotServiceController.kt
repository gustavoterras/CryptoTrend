package br.com.terras.app.cryptotrend.simbot

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import br.com.terras.app.simbot.session.SimBotMarketCoordinator
import br.com.terras.app.simbot.session.SimBotSessionManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Bridges [SimBotSessionManager.isBotActive] to [SimBotForegroundService] and ensures
 * [SimBotMarketCoordinator] is always active at application startup.
 */
@Singleton
class SimBotServiceController @Inject constructor(
    @ApplicationContext private val context: Context,
    private val simBotSessionManager: SimBotSessionManager,
    private val simBotMarketCoordinator: SimBotMarketCoordinator
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val observing = AtomicBoolean(false)

    fun startObserving() {
        simBotMarketCoordinator.ensureStarted()
        if (!observing.compareAndSet(false, true)) return
        scope.launch {
            simBotSessionManager.isBotActive
                .collect { active ->
                    if (active) {
                        startForegroundServiceSafe()
                    } else {
                        stopForegroundServiceSafe()
                    }
                }
        }
    }

    fun syncIfNeeded() {
        simBotMarketCoordinator.ensureStarted()
        if (simBotSessionManager.isBotActive.value) {
            startForegroundServiceSafe()
        }
    }

    private fun startForegroundServiceSafe() {
        val intent = Intent(context, SimBotForegroundService::class.java).apply {
            action = SimBotForegroundService.ACTION_START_BOT
        }
        val started = runCatching {
            ContextCompat.startForegroundService(context, intent)
        }.isSuccess

        simBotSessionManager.setBackgroundServiceActive(started)
    }

    private fun stopForegroundServiceSafe() {
        simBotSessionManager.setBackgroundServiceActive(false)
        runCatching {
            context.stopService(Intent(context, SimBotForegroundService::class.java))
        }
    }
}
