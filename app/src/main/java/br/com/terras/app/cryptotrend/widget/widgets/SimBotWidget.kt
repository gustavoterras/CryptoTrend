package br.com.terras.app.cryptotrend.widget.widgets

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ColumnScope
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import br.com.terras.app.common.settings.AppSettingsRuntime
import br.com.terras.app.cryptotrend.core.dsm.R
import br.com.terras.app.cryptotrend.widget.data.WidgetDomainLogic
import br.com.terras.app.cryptotrend.widget.data.WidgetRefreshEngine
import br.com.terras.app.cryptotrend.widget.data.WidgetSnapshotStore
import br.com.terras.app.cryptotrend.widget.model.WidgetSimBotPosition
import br.com.terras.app.cryptotrend.widget.model.WidgetSimBotSummary
import br.com.terras.app.cryptotrend.widget.model.WidgetType
import br.com.terras.app.cryptotrend.widget.ui.PauseSimBotAction
import br.com.terras.app.cryptotrend.widget.ui.WidgetContainerShell
import br.com.terras.app.cryptotrend.widget.ui.WidgetDeepLinks
import br.com.terras.app.cryptotrend.widget.ui.WidgetPalette
import br.com.terras.app.cryptotrend.widget.ui.WidgetThemeResolver
import br.com.terras.app.cryptotrend.widget.ui.resolveProfileLabel
import br.com.terras.app.cryptotrend.widget.worker.WidgetSyncCoordinator
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@EntryPoint
@InstallIn(SingletonComponent::class)
interface SimBotWidgetEntryPoint {
    fun snapshotStore(): WidgetSnapshotStore
    fun refreshEngine(): WidgetRefreshEngine
    fun syncCoordinator(): WidgetSyncCoordinator
}

class SimBotWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Responsive(
        setOf(SIZE_SQUARE_2X2, SIZE_WIDE_4X2)
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val localizedContext = AppSettingsRuntime.wrapContextWithSavedLocale(context)
        val entryPoint = EntryPointAccessors.fromApplication(
            context.applicationContext,
            SimBotWidgetEntryPoint::class.java
        )
        val store = entryPoint.snapshotStore()
        val appWidgetId = runCatching {
            GlanceAppWidgetManager(context).getAppWidgetId(id)
        }.getOrDefault(0)

        val snapshot = entryPoint.refreshEngine().patchSimBotSnapshotOnly()
        val config = store.readConfig(appWidgetId, WidgetType.SIMBOT)
        val palette = WidgetThemeResolver.resolvePalette(
            context = localizedContext,
            themeOverride = config.themeOverride,
            appThemeMode = AppSettingsRuntime.activeThemeMode,
            opacity = config.surfaceOpacity
        )

        provideContent {
            SimBotWidgetContent(
                context = localizedContext,
                palette = palette,
                summary = snapshot.simBotSummary
            )
        }
    }

    @Composable
    private fun SimBotWidgetContent(
        context: Context,
        palette: WidgetPalette,
        summary: WidgetSimBotSummary
    ) {
        val isWide = LocalSize.current.width >= 220.dp
        val isActive = summary.isActive
        val hasOpenPosition = isActive && !summary.isMonitoring && summary.positions.isNotEmpty()
        val iconTint = if (isActive) palette.amber else palette.pausedIcon
        val statusDotColor = when {
            hasOpenPosition -> palette.positive
            isActive -> palette.amber
            else -> palette.pausedIcon
        }
        val statusLabel = when {
            hasOpenPosition -> context.getString(R.string.widget_simbot_status_active)
            isActive -> context.getString(R.string.widget_simbot_status_monitoring)
            else -> context.getString(R.string.widget_simbot_status_paused)
        }
        val profileLabel = resolveProfileLabel(context, summary.profileKey)
        val elapsedText = WidgetDomainLogic.formatElapsedDuration(
            summary.startedAtMillis,
            System.currentTimeMillis()
        )
        val pnlPositive = summary.openPnlUsd >= 0.0
        val pnlColor = when {
            !isActive -> palette.textSecondary
            summary.isMonitoring -> palette.textPrimary
            pnlPositive -> palette.positive
            else -> palette.negative
        }

        WidgetContainerShell(
            palette = palette,
            onClick = WidgetDeepLinks.openSimBot(context)
        ) {
            if (isWide) {
                WideContent(
                    context = context,
                    palette = palette,
                    summary = summary,
                    iconTint = iconTint,
                    statusDotColor = statusDotColor,
                    statusLabel = statusLabel,
                    profileLabel = profileLabel,
                    elapsedText = elapsedText,
                    pnlColor = pnlColor
                )
            } else {
                SquareContent(
                    context = context,
                    palette = palette,
                    summary = summary,
                    iconTint = iconTint,
                    statusDotColor = statusDotColor,
                    statusLabel = statusLabel,
                    profileLabel = profileLabel,
                    elapsedText = elapsedText,
                    pnlColor = pnlColor
                )
            }
        }
    }

    @Composable
    private fun ColumnScope.SquareContent(
        context: Context,
        palette: WidgetPalette,
        summary: WidgetSimBotSummary,
        iconTint: androidx.compose.ui.graphics.Color,
        statusDotColor: androidx.compose.ui.graphics.Color,
        statusLabel: String,
        profileLabel: String,
        elapsedText: String,
        pnlColor: androidx.compose.ui.graphics.Color
    ) {
        // Header with yellow robot line icon + status dot
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(
                provider = ImageProvider(R.drawable.ic_sim_bot_24dp),
                contentDescription = context.getString(R.string.widget_title_simbot),
                colorFilter = ColorFilter.tint(ColorProvider(iconTint)),
                modifier = GlanceModifier.size(20.dp)
            )
            Spacer(modifier = GlanceModifier.width(6.dp))
            Box(
                modifier = GlanceModifier
                    .size(7.dp)
                    .cornerRadius(4.dp)
                    .background(ColorProvider(statusDotColor))
            ) {}
            Spacer(modifier = GlanceModifier.width(5.dp))
            Text(
                text = statusLabel,
                style = TextStyle(
                    color = ColorProvider(if (summary.isActive) palette.textPrimary else palette.textSecondary),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                ),
                modifier = GlanceModifier.defaultWeight(),
                maxLines = 1
            )
        }

        Spacer(modifier = GlanceModifier.defaultWeight())

        if (!summary.isActive) {
            Text(
                text = context.getString(R.string.widget_simbot_paused_hint),
                style = TextStyle(
                    color = ColorProvider(palette.textSecondary),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                ),
                maxLines = 2
            )
            Spacer(modifier = GlanceModifier.defaultWeight())
            return
        }

        Text(
            text = WidgetDomainLogic.formatSignedCurrency(summary.openPnlUsd, "usd"),
            style = TextStyle(
                color = ColorProvider(pnlColor),
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            ),
            maxLines = 1
        )
        Spacer(modifier = GlanceModifier.height(2.dp))
        val subText = if (summary.isMonitoring) {
            "${context.getString(R.string.widget_simbot_monitoring_count, summary.monitoredCoinsCount)} · $profileLabel"
        } else {
            "${context.getString(R.string.widget_simbot_positions_count, summary.activePositionsCount, summary.maxPositions)} · $elapsedText"
        }
        Text(
            text = subText,
            style = TextStyle(
                color = ColorProvider(palette.textSecondary),
                fontSize = 10.sp
            ),
            maxLines = 1
        )

        Spacer(modifier = GlanceModifier.defaultWeight())

        PausePillButton(context = context, palette = palette, fillWidth = true)
    }

    @Composable
    private fun ColumnScope.WideContent(
        context: Context,
        palette: WidgetPalette,
        summary: WidgetSimBotSummary,
        iconTint: androidx.compose.ui.graphics.Color,
        statusDotColor: androidx.compose.ui.graphics.Color,
        statusLabel: String,
        profileLabel: String,
        elapsedText: String,
        pnlColor: androidx.compose.ui.graphics.Color
    ) {
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(
                provider = ImageProvider(R.drawable.ic_sim_bot_24dp),
                contentDescription = context.getString(R.string.widget_title_simbot),
                colorFilter = ColorFilter.tint(ColorProvider(iconTint)),
                modifier = GlanceModifier.size(22.dp)
            )
            Spacer(modifier = GlanceModifier.width(8.dp))
            Box(
                modifier = GlanceModifier
                    .size(7.dp)
                    .cornerRadius(4.dp)
                    .background(ColorProvider(statusDotColor))
            ) {}
            Spacer(modifier = GlanceModifier.width(5.dp))
            Text(
                text = "${context.getString(R.string.widget_title_simbot)} · $statusLabel",
                style = TextStyle(
                    color = ColorProvider(palette.textPrimary),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1
            )
            Spacer(modifier = GlanceModifier.width(8.dp))
            Box(
                modifier = GlanceModifier
                    .cornerRadius(6.dp)
                    .background(ColorProvider(palette.amberContainer))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = profileLabel,
                    style = TextStyle(
                        color = ColorProvider(palette.amber),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1
                )
            }
            Spacer(modifier = GlanceModifier.defaultWeight())
            if (summary.isActive) {
                Text(
                    text = elapsedText,
                    style = TextStyle(
                        color = ColorProvider(palette.textSecondary),
                        fontSize = 11.sp
                    ),
                    maxLines = 1
                )
            }
        }

        Spacer(modifier = GlanceModifier.height(6.dp))
        Box(
            modifier = GlanceModifier
                .fillMaxWidth()
                .height(1.dp)
                .background(ColorProvider(palette.divider))
        ) {}
        Spacer(modifier = GlanceModifier.height(6.dp))

        if (!summary.isActive) {
            Spacer(modifier = GlanceModifier.defaultWeight())
            Text(
                text = context.getString(R.string.widget_simbot_paused_hint),
                style = TextStyle(
                    color = ColorProvider(palette.textSecondary),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                ),
                maxLines = 1
            )
            Spacer(modifier = GlanceModifier.defaultWeight())
            return
        }

        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = GlanceModifier.defaultWeight()) {
                Text(
                    text = WidgetDomainLogic.formatSignedCurrency(summary.openPnlUsd, "usd"),
                    style = TextStyle(
                        color = ColorProvider(pnlColor),
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1
                )
                if (summary.positions.isEmpty()) {
                    Text(
                        text = context.getString(R.string.widget_simbot_open_positions_empty),
                        style = TextStyle(
                            color = ColorProvider(palette.textSecondary),
                            fontSize = 11.sp
                        ),
                        maxLines = 1
                    )
                } else {
                    summary.positions.take(2).forEach { pos ->
                        PositionRow(context, pos, palette)
                    }
                }
            }
            Spacer(modifier = GlanceModifier.width(12.dp))
            PausePillButton(context = context, palette = palette, fillWidth = false)
        }
    }

    @Composable
    private fun PositionRow(
        context: Context,
        pos: WidgetSimBotPosition,
        palette: WidgetPalette
    ) {
        val isLong = pos.direction.equals("LONG", ignoreCase = true)
        val dirLabel = context.getString(
            if (isLong) R.string.widget_simbot_direction_long else R.string.widget_simbot_direction_short
        )
        val posColor = if (pos.unrealizedPnlUsd >= 0.0) palette.positive else palette.negative
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${pos.symbol} $dirLabel",
                style = TextStyle(
                    color = ColorProvider(palette.textSecondary),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                ),
                modifier = GlanceModifier.defaultWeight(),
                maxLines = 1
            )
            Text(
                text = WidgetDomainLogic.formatSignedCurrency(pos.unrealizedPnlUsd, "usd"),
                style = TextStyle(
                    color = ColorProvider(posColor),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1
            )
        }
    }

    @Composable
    private fun PausePillButton(
        context: Context,
        palette: WidgetPalette,
        fillWidth: Boolean
    ) {
        val baseModifier = if (fillWidth) {
            GlanceModifier.fillMaxWidth()
        } else {
            GlanceModifier.padding(horizontal = 4.dp)
        }
        Box(
            modifier = baseModifier
                .height(34.dp)
                .cornerRadius(10.dp)
                .background(ColorProvider(palette.surfaceRaised))
                .clickable(actionRunCallback<PauseSimBotAction>())
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(
                    provider = ImageProvider(R.drawable.ic_pause_24dp),
                    contentDescription = context.getString(R.string.widget_simbot_pause_cd),
                    colorFilter = ColorFilter.tint(ColorProvider(palette.amber)),
                    modifier = GlanceModifier.size(14.dp)
                )
                Spacer(modifier = GlanceModifier.width(4.dp))
                Text(
                    text = context.getString(R.string.widget_simbot_action_pause),
                    style = TextStyle(
                        color = ColorProvider(palette.textPrimary),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1
                )
            }
        }
    }

    companion object {
        val SIZE_SQUARE_2X2 = DpSize(110.dp, 120.dp)
        val SIZE_WIDE_4X2 = DpSize(250.dp, 120.dp)
    }
}

class SimBotWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SimBotWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        val entryPoint = EntryPointAccessors.fromApplication(
            context.applicationContext,
            SimBotWidgetEntryPoint::class.java
        )
        CoroutineScope(Dispatchers.IO).launch {
            entryPoint.syncCoordinator().syncPeriodicSchedule()
            entryPoint.syncCoordinator().refreshSimBotWidgetNow()
        }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        val entryPoint = EntryPointAccessors.fromApplication(
            context.applicationContext,
            SimBotWidgetEntryPoint::class.java
        )
        CoroutineScope(Dispatchers.IO).launch {
            entryPoint.syncCoordinator().onWidgetsDeleted(appWidgetIds)
        }
    }
}
