package br.com.terras.app.cryptotrend.alerts

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import br.com.terras.app.market.analysis.TradingConfluenceResult
import br.com.terras.app.market.analysis.TradingVerdict
import br.com.terras.app.common.formatLivePrice
import br.com.terras.app.common.localeForVsCurrency
import br.com.terras.app.cryptotrend.MainActivity
import br.com.terras.app.cryptotrend.R as AppR
import br.com.terras.app.cryptotrend.core.dsm.R
import br.com.terras.app.database.alerts.ConfluenceAlertCondition
import br.com.terras.app.database.alerts.ConfluenceAlertRecord
import br.com.terras.app.database.alerts.PriceAlertDirection
import br.com.terras.app.database.alerts.PriceAlertRecord
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PriceAlertNotificationHelper @Inject constructor(
    @ApplicationContext private val context: Context
) {
    fun ensureChannel() {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return
        val existing = manager.getNotificationChannel(CHANNEL_ID)
        if (existing != null) return

        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.alert_channel_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.alert_channel_description)
            enableVibration(true)
        }
        manager.createNotificationChannel(channel)
    }

    fun canPostNotifications(): Boolean {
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
    fun showTriggeredAlert(alert: PriceAlertRecord, currentPrice: Double) {
        ensureChannel()
        if (!canPostNotifications()) return

        val targetLocale = localeForVsCurrency(alert.vsCurrency, br.com.terras.app.common.defaultContentLocale())
        val formattedTarget = alert.targetPrice.formatLivePrice(targetLocale)
        val formattedCurrent = currentPrice.formatLivePrice(targetLocale)
        val symbolUpper = alert.coinSymbol.uppercase(Locale.US)

        val titleRes = when (alert.direction) {
            PriceAlertDirection.ABOVE -> R.string.alert_notification_title_above
            PriceAlertDirection.BELOW -> R.string.alert_notification_title_below
        }
        val title = context.getString(titleRes, alert.coinName, symbolUpper, formattedTarget)
        val body = context.getString(R.string.alert_notification_body, formattedCurrent)

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_ALERT_COIN_ID, alert.coinId)
        }
        val requestCode = alert.id.toInt().takeIf { it != 0 } ?: alert.coinId.hashCode()
        val contentIntent = PendingIntent.getActivity(
            context,
            requestCode,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(AppR.drawable.ic_stat_cryptotrend)
            .setLargeIcon(createBrandLargeIcon())
            .setColor(NOTIFICATION_ACCENT_COLOR)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(contentIntent)
            .build()

        NotificationManagerCompat.from(context).notify(requestCode, notification)
    }

    @SuppressLint("MissingPermission")
    fun showTriggeredConfluenceAlert(
        alert: ConfluenceAlertRecord,
        result: TradingConfluenceResult
    ) {
        ensureChannel()
        if (!canPostNotifications()) return

        val symbolUpper = alert.coinSymbol.uppercase(Locale.US)
        val signedScore = if (result.score > 0) "+${result.score}" else result.score.toString()
        val signedTarget = if (alert.targetScore > 0) "+${alert.targetScore}" else alert.targetScore.toString()
        val conditionText = when (alert.condition) {
            ConfluenceAlertCondition.ABOVE -> "≥ $signedTarget"
            ConfluenceAlertCondition.BELOW -> "≤ $signedTarget"
        }
        val verdictText = when (result.verdict) {
            TradingVerdict.STRONG_BUY -> context.getString(R.string.analysis_confluence_verdict_strong_buy)
            TradingVerdict.BUY -> context.getString(R.string.analysis_confluence_verdict_buy)
            TradingVerdict.NEUTRAL -> context.getString(R.string.analysis_confluence_verdict_neutral)
            TradingVerdict.SELL -> context.getString(R.string.analysis_confluence_verdict_sell)
            TradingVerdict.STRONG_SELL -> context.getString(R.string.analysis_confluence_verdict_strong_sell)
        }
        val title = context.getString(
            R.string.alert_confluence_notification_title,
            alert.coinName,
            symbolUpper,
            signedScore
        )
        val body = context.getString(
            R.string.alert_confluence_notification_body,
            verdictText,
            signedScore,
            result.agreementPercent,
            conditionText
        )

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_ALERT_COIN_ID, alert.coinId)
        }
        val notificationId = CONFLUENCE_NOTIFICATION_ID_OFFSET +
            (alert.id.toInt().takeIf { it != 0 } ?: (alert.coinId.hashCode() and 0x7FFF))
        val contentIntent = PendingIntent.getActivity(
            context,
            notificationId,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(AppR.drawable.ic_stat_cryptotrend)
            .setLargeIcon(createBrandLargeIcon())
            .setColor(NOTIFICATION_ACCENT_COLOR)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(contentIntent)
            .build()

        NotificationManagerCompat.from(context).notify(notificationId, notification)
    }

    private fun createBrandLargeIcon(): Bitmap? {
        val drawable = ContextCompat.getDrawable(context, AppR.drawable.ic_brand_emblem) ?: return null
        val sizePx = (48f * context.resources.displayMetrics.density).toInt().coerceAtLeast(96)
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, sizePx, sizePx)
        drawable.draw(canvas)
        return bitmap
    }

    companion object {
        const val CHANNEL_ID = "cryptotrend_price_alerts"
        private const val CONFLUENCE_NOTIFICATION_ID_OFFSET = 1_000_000
        private val NOTIFICATION_ACCENT_COLOR = Color.parseColor("#00D65B")
    }
}
