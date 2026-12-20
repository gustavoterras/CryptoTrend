package br.com.terras.app.cryptotrend.simbot

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import br.com.terras.app.cryptotrend.MainActivity
import br.com.terras.app.cryptotrend.core.dsm.R
import br.com.terras.app.market.model.MarketCoinTarget
import br.com.terras.app.simbot.domain.SimBotPauseReason
import br.com.terras.app.simbot.domain.SimulatedTrade
import br.com.terras.app.simbot.session.SimBotMarketCoordinator
import br.com.terras.app.simbot.session.SimBotSessionManager
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.util.Locale
import javax.inject.Inject

/**
 * Thin Android Foreground Service (`foregroundServiceType="dataSync"`) that keeps
 * [SimBotMarketCoordinator] and [br.com.terras.app.market.hub.MarketStreamHub] running
 * continuously while the simulation bot is ON — across any tab and while the app is minimized.
 *
 * When the bot is paused (in-app or via notification action) or on Android 14+ timeout,
 * the service stops immediately so zero background work runs when the bot is OFF.
 */
@AndroidEntryPoint
class SimBotForegroundService : Service() {

    @Inject
    lateinit var simBotSessionManager: SimBotSessionManager

    @Inject
    lateinit var simBotMarketCoordinator: SimBotMarketCoordinator

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var stateObserverJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureChannel()

        if (intent?.action == ACTION_PAUSE_BOT) {
            serviceScope.launch {
                simBotSessionManager.pauseBot(SimBotPauseReason.USER)
                stopSelfSafely()
            }
            return START_NOT_STICKY
        }

        // Always promote to foreground immediately so Android never raises
        // ForegroundServiceDidNotStartInTimeException, even if the bot pauses moments later.
        val initialNotification = buildNotification(
            trackedCoins = simBotSessionManager.trackedCoins.value,
            activeTrades = simBotSessionManager.activeTrades.value
        )
        val startedForeground = runCatching {
            val serviceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            } else {
                0
            }
            ServiceCompat.startForeground(this, NOTIFICATION_ID, initialNotification, serviceType)
        }.isSuccess

        if (!startedForeground) {
            simBotSessionManager.setBackgroundServiceActive(false)
            stopSelf()
            return START_NOT_STICKY
        }

        simBotSessionManager.setBackgroundServiceActive(true)
        simBotMarketCoordinator.ensureStarted()
        observeBotState()
        return START_STICKY
    }

    override fun onTimeout(startId: Int) {
        serviceScope.launch {
            simBotSessionManager.onBackgroundServiceTimeout()
            stopSelfSafely()
        }
    }

    override fun onDestroy() {
        simBotSessionManager.setBackgroundServiceActive(false)
        stateObserverJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun observeBotState() {
        if (stateObserverJob?.isActive == true) return
        stateObserverJob = serviceScope.launch {
            combine(
                simBotSessionManager.isBotActive,
                simBotSessionManager.trackedCoins,
                simBotSessionManager.activeTrades
            ) { active, tracked, trades ->
                Triple(active, tracked, trades)
            }.collect { (active, tracked, trades) ->
                if (!active) {
                    stopSelfSafely()
                    return@collect
                }
                val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                manager?.notify(NOTIFICATION_ID, buildNotification(tracked, trades))
            }
        }
    }

    private fun stopSelfSafely() {
        simBotSessionManager.setBackgroundServiceActive(false)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun ensureChannel() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.simbot_fgs_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.simbot_fgs_channel_description)
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(
        trackedCoins: List<MarketCoinTarget>,
        activeTrades: List<SimulatedTrade>
    ): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            this,
            REQUEST_CODE_OPEN_APP,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val pauseIntent = Intent(this, SimBotForegroundService::class.java).apply {
            action = ACTION_PAUSE_BOT
        }
        val pausePendingIntent = PendingIntent.getService(
            this,
            REQUEST_CODE_PAUSE_BOT,
            pauseIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val symbolsText = trackedCoins
            .mapNotNull { coin ->
                coin.symbol.trim().uppercase(Locale.US).ifEmpty {
                    coin.coinId.trim().uppercase(Locale.US).ifEmpty { null }
                }
            }
            .distinct()
            .take(3)
            .joinToString(", ")

        val contentText = when {
            symbolsText.isNotEmpty() && activeTrades.isNotEmpty() -> {
                getString(
                    R.string.simbot_fgs_notification_monitoring_with_trades,
                    symbolsText,
                    activeTrades.size
                )
            }
            symbolsText.isNotEmpty() -> {
                getString(R.string.simbot_fgs_notification_monitoring, symbolsText)
            }
            else -> {
                getString(R.string.simbot_fgs_notification_idle)
            }
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_sim_bot_24dp)
            .setContentTitle(getString(R.string.simbot_fgs_notification_title))
            .setContentText(contentText)
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(contentPendingIntent)
            .addAction(
                0,
                getString(R.string.simbot_fgs_action_pause),
                pausePendingIntent
            )
            .build()
    }

    companion object {
        const val CHANNEL_ID = "simbot_active_channel"
        const val NOTIFICATION_ID = 4107
        const val ACTION_START_BOT = "br.com.terras.app.cryptotrend.simbot.ACTION_START"
        const val ACTION_PAUSE_BOT = "br.com.terras.app.cryptotrend.simbot.ACTION_PAUSE"
        private const val REQUEST_CODE_OPEN_APP = 4108
        private const val REQUEST_CODE_PAUSE_BOT = 4109
    }
}
