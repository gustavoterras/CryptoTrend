package br.com.terras.app.cryptotrend.simbot

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.DrawableCompat
import br.com.terras.app.cryptotrend.MainActivity
import br.com.terras.app.cryptotrend.core.dsm.R
import br.com.terras.app.market.model.MarketCoinTarget
import br.com.terras.app.simbot.domain.SimBotPauseReason
import br.com.terras.app.simbot.domain.SimBotProfileMatrix
import br.com.terras.app.simbot.domain.SimBotRiskProfile
import br.com.terras.app.simbot.domain.SimulatedTrade
import br.com.terras.app.simbot.binance.execution.BinanceLiveMarketCoordinator
import br.com.terras.app.simbot.binance.execution.BinanceLiveSessionCoordinator
import br.com.terras.app.simbot.session.SimBotMarketCoordinator
import br.com.terras.app.simbot.session.SimBotSessionManager
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale
import javax.inject.Inject
import kotlin.math.abs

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

    @Inject
    lateinit var binanceLiveSessionCoordinator: BinanceLiveSessionCoordinator

    @Inject
    lateinit var binanceLiveMarketCoordinator: BinanceLiveMarketCoordinator

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var stateObserverJob: Job? = null
    private var rotationJob: Job? = null
    private var latestSnapshot: NotificationSnapshot? = null
    private var rotationStep: Int = 0
    private var cachedLargeIcon: Bitmap? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureChannel()

        if (intent?.action == ACTION_PAUSE_BOT) {
            serviceScope.launch {
                simBotSessionManager.pauseBot(SimBotPauseReason.USER)
                if (binanceLiveSessionCoordinator.vaultState.value.isLiveBotActive) {
                    binanceLiveSessionCoordinator.toggleLiveBotActive(false, reason = "USER_PAUSED")
                }
                stopSelfSafely()
            }
            return START_NOT_STICKY
        }

        // Always promote to foreground immediately so Android never raises
        // ForegroundServiceDidNotStartInTimeException, even if the bot pauses moments later.
        val initialAccount = simBotSessionManager.account.value
        val initialSnapshot = NotificationSnapshot(
            isActive = simBotSessionManager.isBotActive.value,
            trackedCoins = simBotSessionManager.trackedCoins.value,
            activeTrades = simBotSessionManager.activeTrades.value,
            startedAtMillis = initialAccount?.lastActiveAtMillis,
            profile = initialAccount?.profile ?: SimBotRiskProfile.MODERATE
        )
        latestSnapshot = initialSnapshot
        val initialNotification = buildNotification(initialSnapshot, currentChipMode(initialSnapshot))
        val startedForeground = runCatching {
            val serviceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            } else {
                0
            }
            ServiceCompat.startForeground(this, NOTIFICATION_ID, initialNotification, serviceType)
        }.isSuccess

        if (!startedForeground) {
            Log.w(TAG, "Failed to promote SimBotForegroundService to foreground")
            simBotSessionManager.setBackgroundServiceActive(false)
            stopSelf()
            return START_NOT_STICKY
        }

        // Explicitly re-post so Android 13+/14+ immediately displays the status-bar icon/chip after permission grant or refresh.
        postNotification(initialNotification)

        simBotSessionManager.setBackgroundServiceActive(true)
        simBotMarketCoordinator.ensureStarted()
        binanceLiveMarketCoordinator.ensureStarted()
        observeBotState()
        startChipRotation()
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
        rotationJob?.cancel()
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
                simBotSessionManager.activeTrades,
                simBotSessionManager.account,
                binanceLiveSessionCoordinator.vaultState
            ) { active, tracked, trades, account, binanceVault ->
                val liveActive = binanceVault.isConfigured && binanceVault.isLiveBotActive
                NotificationSnapshot(
                    isActive = active || liveActive,
                    trackedCoins = if (active) tracked else binanceVault.trackedCoins,
                    activeTrades = trades,
                    startedAtMillis = account?.lastActiveAtMillis,
                    profile = if (active) (account?.profile ?: SimBotRiskProfile.MODERATE) else binanceVault.profile
                )
            }.collect { snapshot ->
                latestSnapshot = snapshot
                if (!snapshot.isActive) {
                    stopSelfSafely()
                    return@collect
                }
                postNotification(buildNotification(snapshot, currentChipMode(snapshot)))
            }
        }
    }

    private fun startChipRotation() {
        if (rotationJob?.isActive == true) return
        rotationJob = serviceScope.launch {
            while (isActive) {
                delay(CHIP_ROTATION_INTERVAL_MS)
                val snapshot = latestSnapshot ?: continue
                if (!snapshot.isActive) continue
                rotationStep++
                postNotification(buildNotification(snapshot, currentChipMode(snapshot)))
            }
        }
    }

    private fun postNotification(notification: Notification) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        runCatching {
            manager?.notify(NOTIFICATION_ID, notification)
        }.onFailure { error ->
            Log.w(TAG, "Failed to post SimBot notification", error)
        }
    }

    private enum class ChipMode {
        PNL,
        TIMER,
        ACTIVE_TRADES,
        MONITORING
    }

    private fun currentChipMode(snapshot: NotificationSnapshot): ChipMode {
        val hasOpenPositions = snapshot.activeTrades.any { it.status.isPositionOpen }
        val hasActiveTrades = snapshot.activeTrades.isNotEmpty()
        val hasTrackedCoins = snapshot.trackedCoins.isNotEmpty()
        val modes = when {
            hasOpenPositions -> listOf(ChipMode.PNL, ChipMode.TIMER, ChipMode.ACTIVE_TRADES)
            hasActiveTrades -> listOf(ChipMode.TIMER, ChipMode.ACTIVE_TRADES)
            hasTrackedCoins -> listOf(ChipMode.TIMER, ChipMode.MONITORING)
            else -> listOf(ChipMode.TIMER)
        }
        return modes[rotationStep % modes.size]
    }

    private data class NotificationSnapshot(
        val isActive: Boolean,
        val trackedCoins: List<MarketCoinTarget>,
        val activeTrades: List<SimulatedTrade>,
        val startedAtMillis: Long?,
        val profile: SimBotRiskProfile
    )

    private fun stopSelfSafely() {
        rotationJob?.cancel()
        simBotSessionManager.setBackgroundServiceActive(false)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun ensureChannel() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        // Clean up legacy channels so devices never inherit a muted/hidden status-bar icon config.
        LEGACY_CHANNEL_IDS.forEach { legacyId ->
            if (manager.getNotificationChannel(legacyId) != null) {
                manager.deleteNotificationChannel(legacyId)
            }
        }
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.simbot_fgs_channel_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = getString(R.string.simbot_fgs_channel_description)
            setSound(null, null)
            enableVibration(false)
            setShowBadge(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(
        snapshot: NotificationSnapshot,
        chipMode: ChipMode
    ): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_OPEN_SIMBOT, true)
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

        val distinctSymbols = snapshot.trackedCoins
            .mapNotNull { coin ->
                coin.symbol.trim().uppercase(Locale.US).ifEmpty {
                    coin.coinId.trim().uppercase(Locale.US).ifEmpty { null }
                }
            }
            .distinct()
        val symbolsText = distinctSymbols.take(3).joinToString(", ")

        val contentText = when {
            symbolsText.isNotEmpty() && snapshot.activeTrades.isNotEmpty() -> {
                getString(
                    R.string.simbot_fgs_notification_monitoring_with_trades,
                    symbolsText,
                    snapshot.activeTrades.size
                )
            }
            symbolsText.isNotEmpty() -> {
                getString(R.string.simbot_fgs_notification_monitoring, symbolsText)
            }
            else -> {
                getString(R.string.simbot_fgs_notification_idle)
            }
        }

        val totalOpenPnlUsd = snapshot.activeTrades
            .filter { it.status.isPositionOpen }
            .sumOf { trade ->
                val livePrice = simBotSessionManager.latestPriceFor(trade.coinId) ?: trade.lastObservedPrice
                trade.unrealizedPnlUsd(livePrice)
            }
        val maxPositions = SimBotProfileMatrix.specFor(snapshot.profile).maxConcurrentPositions
        val profileLabel = getString(profileLabelRes(snapshot.profile))
        val metricsLine = getString(
            R.string.simbot_fgs_expanded_metrics,
            formatExpandedPnl(totalOpenPnlUsd),
            snapshot.activeTrades.size,
            maxPositions,
            profileLabel
        )
        val expandedText = "$contentText\n$metricsLine"

        val subText = when {
            snapshot.activeTrades.isNotEmpty() -> getString(R.string.simbot_fgs_subtext_active_trades, snapshot.activeTrades.size)
            distinctSymbols.isNotEmpty() -> getString(R.string.simbot_fgs_subtext_monitoring, distinctSymbols.size)
            else -> profileLabel
        }

        val chronometerBase = snapshot.startedAtMillis?.takeIf { it > 0L } ?: System.currentTimeMillis()
        val shortChipText: String? = when (chipMode) {
            ChipMode.PNL -> formatChipPnl(totalOpenPnlUsd)
            ChipMode.ACTIVE_TRADES -> getString(R.string.simbot_fgs_chip_active_trades, snapshot.activeTrades.size)
            ChipMode.MONITORING -> getString(R.string.simbot_fgs_chip_monitoring, distinctSymbols.size)
            ChipMode.TIMER -> null // Let Android 16/17 render the live Chronometer inside the notch chip
        }

        val liveUpdateExtras = Bundle().apply {
            // Official AOSP Notification.EXTRA_REQUEST_PROMOTED_ONGOING (Android 16/17 Live Updates chip)
            putBoolean(EXTRA_REQUEST_PROMOTED_ONGOING, true)
            if (shortChipText != null) {
                putCharSequence(EXTRA_SHORT_CRITICAL_TEXT, shortChipText)
            }
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_sim_bot_24dp)
            .setLargeIcon(getOrCreateLargeIcon())
            .setColor(STATUS_ACCENT_COLOR)
            .setContentTitle(getString(R.string.simbot_fgs_notification_title))
            .setContentText(contentText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(expandedText))
            .setSubText(subText)
            .setShowWhen(true)
            .setWhen(chronometerBase)
            .setUsesChronometer(true)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .addExtras(liveUpdateExtras)
            .setContentIntent(contentPendingIntent)
            .addAction(
                0,
                getString(R.string.simbot_fgs_action_pause),
                pausePendingIntent
            )
            .build()
    }

    private fun profileLabelRes(profile: SimBotRiskProfile): Int = when (profile) {
        SimBotRiskProfile.CONSERVATIVE -> R.string.simbot_profile_conservative
        SimBotRiskProfile.MODERATE -> R.string.simbot_profile_moderate
        SimBotRiskProfile.ADVANCED -> R.string.simbot_profile_advanced
    }

    /**
     * Strictly compact (<= 7 chars) so Android 16/17 keeps the text visible inside the 96dp status chip.
     */
    private fun formatChipPnl(pnlUsd: Double): String {
        val absVal = abs(pnlUsd)
        if (!pnlUsd.isFinite() || absVal < 0.05) return "$0.0"
        val sign = if (pnlUsd > 0.0) "+" else "-"
        return when {
            absVal >= 1_000.0 -> String.format(Locale.US, "%s$%.1fk", sign, absVal / 1_000.0)
            absVal >= 100.0 -> String.format(Locale.US, "%s$%.0f", sign, absVal)
            else -> String.format(Locale.US, "%s$%.1f", sign, absVal)
        }
    }

    private fun formatExpandedPnl(pnlUsd: Double): String {
        val absVal = abs(pnlUsd)
        if (!pnlUsd.isFinite() || absVal < 0.005) return "$0.00"
        val sign = if (pnlUsd > 0.0) "+" else "-"
        return String.format(Locale.US, "%s$%.2f", sign, absVal)
    }

    private fun getOrCreateLargeIcon(): Bitmap? {
        cachedLargeIcon?.let { return it }
        val baseDrawable = ContextCompat.getDrawable(this, R.drawable.ic_sim_bot_24dp) ?: return null
        val drawable = DrawableCompat.wrap(baseDrawable.mutate())
        DrawableCompat.setTint(drawable, STATUS_ACCENT_COLOR)
        val sizePx = (48f * resources.displayMetrics.density).toInt().coerceAtLeast(96)
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val inset = (sizePx * 0.08f).toInt()
        drawable.setBounds(inset, inset, sizePx - inset, sizePx - inset)
        drawable.draw(canvas)
        cachedLargeIcon = bitmap
        return bitmap
    }

    companion object {
        private const val TAG = "SimBotFgs"
        private val LEGACY_CHANNEL_IDS = listOf(
            "simbot_active_channel",
            "simbot_active_channel_v2"
        )
        const val CHANNEL_ID = "simbot_active_channel_v3"
        const val NOTIFICATION_ID = 4107
        const val ACTION_START_BOT = "br.com.terras.app.cryptotrend.simbot.ACTION_START"
        const val ACTION_REFRESH_NOTIFICATION = "br.com.terras.app.cryptotrend.simbot.ACTION_REFRESH"
        const val ACTION_PAUSE_BOT = "br.com.terras.app.cryptotrend.simbot.ACTION_PAUSE"
        private const val REQUEST_CODE_OPEN_APP = 4108
        private const val REQUEST_CODE_PAUSE_BOT = 4109
        private const val CHIP_ROTATION_INTERVAL_MS = 6_000L
        private const val EXTRA_REQUEST_PROMOTED_ONGOING = "android.requestPromotedOngoing"
        private const val EXTRA_SHORT_CRITICAL_TEXT = "android.shortCriticalText"
        private val STATUS_ACCENT_COLOR = Color.parseColor("#FFD028")
    }
}
