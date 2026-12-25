package br.com.terras.app.cryptotrend.simbot

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import br.com.terras.app.common.formatLivePrice
import br.com.terras.app.cryptotrend.MainActivity
import br.com.terras.app.cryptotrend.R as AppR
import br.com.terras.app.cryptotrend.core.dsm.R
import br.com.terras.app.simbot.domain.SimBotNotificationEvent
import br.com.terras.app.simbot.domain.SimTradeCloseReason
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

/**
 * Posts high-priority Android notifications when Binance Spot (LIVE) or SimBot (SIMULATED)
 * orders are executed, hit TP1, close, or trip the rolling daily loss limit.
 *
 * Uses its own [CHANNEL_ID] (`IMPORTANCE_HIGH`) so execution alerts chime/vibrate independently
 * from the silent ongoing foreground notch chip (`SimBotForegroundService.CHANNEL_ID`).
 */
@Singleton
class BotExecutionNotificationHelper @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val nextNotificationId = AtomicInteger(EVENT_NOTIFICATION_BASE_ID)

    fun ensureChannel() {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.bot_events_channel_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.bot_events_channel_description)
            enableVibration(true)
        }
        manager.createNotificationChannel(channel)
    }

    private fun canPostNotifications(): Boolean {
        val hasRuntimePermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        return hasRuntimePermission && NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    @SuppressLint("MissingPermission")
    fun showExecutionEvent(event: SimBotNotificationEvent, isLive: Boolean) {
        val content = buildContent(event, isLive) ?: return
        ensureChannel()
        if (!canPostNotifications()) return

        val notificationId = nextNotificationId.getAndIncrement()
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (isLive) {
                putExtra(MainActivity.EXTRA_OPEN_BINANCE, true)
            } else {
                putExtra(MainActivity.EXTRA_OPEN_SIMBOT, true)
            }
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            notificationId,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(AppR.drawable.ic_stat_cryptotrend)
            .setColor(content.accentColor)
            .setContentTitle(content.title)
            .setContentText(content.body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(content.body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setAutoCancel(true)
            .setContentIntent(contentIntent)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
        }
    }

    private fun buildContent(event: SimBotNotificationEvent, isLive: Boolean): EventContent? {
        return when (event) {
            is SimBotNotificationEvent.TradeOpened -> {
                val symbol = event.symbol.uppercase(Locale.US)
                val titleRes = if (isLive) R.string.bot_event_title_opened_binance else R.string.bot_event_title_opened_sim
                EventContent(
                    title = context.getString(titleRes, symbol, event.direction.name),
                    body = context.getString(
                        R.string.bot_event_body_opened,
                        "$${event.entryPrice.formatLivePrice(Locale.US)}"
                    ),
                    accentColor = ACCENT_PROFIT
                )
            }
            is SimBotNotificationEvent.TradeTp1Hit -> {
                val symbol = event.symbol.uppercase(Locale.US)
                val titleRes = if (isLive) R.string.bot_event_title_tp1_binance else R.string.bot_event_title_tp1_sim
                EventContent(
                    title = context.getString(titleRes, symbol),
                    body = context.getString(
                        R.string.bot_event_body_tp1,
                        "$${event.price.formatLivePrice(Locale.US)}",
                        formatSignedUsd(event.pnlUsd)
                    ),
                    accentColor = ACCENT_PROFIT
                )
            }
            is SimBotNotificationEvent.TradeClosed -> {
                val symbol = event.symbol.uppercase(Locale.US)
                val titleRes = if (isLive) R.string.bot_event_title_closed_binance else R.string.bot_event_title_closed_sim
                EventContent(
                    title = context.getString(titleRes, symbol),
                    body = context.getString(
                        R.string.bot_event_body_closed,
                        closeReasonLabel(event.reason),
                        formatSignedUsd(event.pnlUsd)
                    ),
                    accentColor = if (event.pnlUsd >= 0.0) ACCENT_PROFIT else ACCENT_LOSS
                )
            }
            is SimBotNotificationEvent.DailyLossLimitReached -> {
                val titleRes = if (isLive) R.string.bot_event_title_daily_limit_binance else R.string.bot_event_title_daily_limit_sim
                EventContent(
                    title = context.getString(titleRes),
                    body = context.getString(
                        R.string.bot_event_body_daily_limit,
                        String.format(Locale.US, "%.2f%%", event.dailyLossPct),
                        String.format(Locale.US, "%.2f%%", event.limitPct)
                    ),
                    accentColor = ACCENT_LOSS
                )
            }
            is SimBotNotificationEvent.TradeArmed,
            is SimBotNotificationEvent.TradeReplaced,
            SimBotNotificationEvent.BotPausedOnAppClose -> null
        }
    }

    private fun closeReasonLabel(reason: SimTradeCloseReason): String = when (reason) {
        SimTradeCloseReason.TP2 -> "TP2"
        SimTradeCloseReason.TP1_TRAILING -> "Trailing Stop"
        SimTradeCloseReason.PRE_TP1_PROFIT_LOCK -> "Profit Lock"
        SimTradeCloseReason.TP1_BE, SimTradeCloseReason.DEFENSIVE_BE -> "Break-even"
        SimTradeCloseReason.TP1_SL, SimTradeCloseReason.SL_FULL -> "Stop Loss"
        SimTradeCloseReason.TIME_STOP -> "Time Stop"
        SimTradeCloseReason.EMERGENCY_CLOSE -> "Emergency Close"
        SimTradeCloseReason.MANUAL -> "Manual"
        else -> reason.name
    }

    private fun formatSignedUsd(pnlUsd: Double): String {
        val absVal = abs(pnlUsd)
        if (!pnlUsd.isFinite() || absVal < 0.005) return "$0.00"
        val sign = if (pnlUsd > 0.0) "+" else "-"
        return String.format(Locale.US, "%s$%.2f", sign, absVal)
    }

    private data class EventContent(
        val title: String,
        val body: String,
        val accentColor: Int
    )

    companion object {
        const val CHANNEL_ID = "simbot_trade_events_v1"
        private const val EVENT_NOTIFICATION_BASE_ID = 4200
        private val ACCENT_PROFIT = Color.parseColor("#00D65B")
        private val ACCENT_LOSS = Color.parseColor("#F56565")
    }
}
