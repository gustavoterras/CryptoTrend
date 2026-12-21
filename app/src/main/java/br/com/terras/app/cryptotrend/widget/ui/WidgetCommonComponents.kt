package br.com.terras.app.cryptotrend.widget.ui

import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.Action
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ColumnScope
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import br.com.terras.app.cryptotrend.MainActivity
import br.com.terras.app.cryptotrend.core.dsm.R
import br.com.terras.app.cryptotrend.widget.config.WidgetConfigActivity
import br.com.terras.app.cryptotrend.widget.data.WidgetDomainLogic
import br.com.terras.app.simbot.domain.SimBotRiskProfile

object WidgetDeepLinks {

    fun openApp(context: Context): Action = actionStartActivity(
        Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
    )

    fun openCoinDetail(context: Context, coinId: String): Action = actionStartActivity(
        Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_ALERT_COIN_ID, WidgetDomainLogic.normalizeCoinId(coinId))
        }
    )

    fun openPortfolio(context: Context): Action = actionStartActivity(
        Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_OPEN_PORTFOLIO, true)
        }
    )

    fun openSimBot(context: Context): Action = actionStartActivity(
        Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_OPEN_SIMBOT, true)
        }
    )

    fun openConfig(context: Context, appWidgetId: Int): Action = actionStartActivity(
        Intent(context, WidgetConfigActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
        }
    )
}

/**
 * Editorial, flat container shell shared by all CryptoTrend Glance widgets.
 * Uses a subtle 1dp outer border via nested background padding so it stays crisp on any wallpaper.
 */
@Composable
fun WidgetContainerShell(
    palette: WidgetPalette,
    modifier: GlanceModifier = GlanceModifier,
    onClick: Action? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val outerModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        modifier
            .fillMaxSize()
            .cornerRadius(android.R.dimen.system_app_widget_background_radius)
    } else {
        modifier
            .fillMaxSize()
            .cornerRadius(22.dp)
    }
    val innerModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        GlanceModifier
            .fillMaxSize()
            .cornerRadius(android.R.dimen.system_app_widget_inner_radius)
            .background(ColorProvider(palette.background))
            .padding(horizontal = 14.dp, vertical = 12.dp)
    } else {
        GlanceModifier
            .fillMaxSize()
            .cornerRadius(21.dp)
            .background(ColorProvider(palette.background))
            .padding(horizontal = 14.dp, vertical = 12.dp)
    }
    val clickableInner = if (onClick != null) innerModifier.clickable(onClick) else innerModifier

    Box(
        modifier = outerModifier
            .background(ColorProvider(palette.border))
            .padding(1.dp)
    ) {
        Column(
            modifier = clickableInner,
            content = content
        )
    }
}

@Composable
fun WidgetRefreshIconButton(
    appWidgetId: Int,
    palette: WidgetPalette,
    contentDescription: String
) {
    Box(
        modifier = GlanceModifier
            .size(36.dp)
            .cornerRadius(18.dp)
            .clickable(
                actionRunCallback<RefreshWidgetAction>(
                    actionParametersOf(WidgetActionKeys.APP_WIDGET_ID to appWidgetId)
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Image(
            provider = ImageProvider(R.drawable.ic_refresh_24dp),
            contentDescription = contentDescription,
            colorFilter = ColorFilter.tint(ColorProvider(palette.textSecondary)),
            modifier = GlanceModifier.size(16.dp)
        )
    }
}

@Composable
fun WidgetChangeBadge(
    change24h: Double?,
    palette: WidgetPalette,
    fontSizeSp: Int = 11
) {
    val isPositive = (change24h ?: 0.0) >= 0.0
    val bgColor = if (isPositive) palette.positiveContainer else palette.negativeContainer
    val textColor = if (isPositive) palette.positiveOnContainer else palette.negative
    Box(
        modifier = GlanceModifier
            .cornerRadius(6.dp)
            .background(ColorProvider(bgColor))
            .padding(horizontal = 6.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = WidgetDomainLogic.formatSignedPercent(change24h),
            style = TextStyle(
                color = ColorProvider(textColor),
                fontSize = fontSizeSp.sp,
                fontWeight = FontWeight.Bold
            ),
            maxLines = 1
        )
    }
}

fun resolveProfileLabel(context: Context, profileKey: String): String {
    return when (SimBotRiskProfile.fromStorage(profileKey)) {
        SimBotRiskProfile.CONSERVATIVE -> context.getString(R.string.simbot_profile_conservative)
        SimBotRiskProfile.MODERATE -> context.getString(R.string.simbot_profile_moderate)
        SimBotRiskProfile.ADVANCED -> context.getString(R.string.simbot_profile_advanced)
    }
}

fun formatUpdatedLabel(context: Context, updatedAtMillis: Long, isOffline: Boolean): String {
    val time = WidgetDomainLogic.formatTimeOfDay(updatedAtMillis)
    return if (isOffline) {
        context.getString(R.string.widget_updated_offline, time)
    } else {
        context.getString(R.string.widget_updated_at, time)
    }
}
