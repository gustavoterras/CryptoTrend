package br.com.terras.app.cryptotrend.widget.widgets

import android.content.Context
import android.graphics.Bitmap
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
import androidx.glance.layout.ContentScale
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
import br.com.terras.app.cryptotrend.widget.model.WidgetPortfolioSummary
import br.com.terras.app.cryptotrend.widget.model.WidgetType
import br.com.terras.app.cryptotrend.widget.render.SparklineBitmapRenderer
import br.com.terras.app.cryptotrend.widget.ui.TogglePortfolioPrivacyAction
import br.com.terras.app.cryptotrend.widget.ui.WidgetContainerShell
import br.com.terras.app.cryptotrend.widget.ui.WidgetDeepLinks
import br.com.terras.app.cryptotrend.widget.ui.WidgetPalette
import br.com.terras.app.cryptotrend.widget.ui.WidgetRefreshIconButton
import br.com.terras.app.cryptotrend.widget.ui.WidgetThemeResolver
import br.com.terras.app.cryptotrend.widget.ui.formatUpdatedLabel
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
interface PortfolioWidgetEntryPoint {
    fun snapshotStore(): WidgetSnapshotStore
    fun refreshEngine(): WidgetRefreshEngine
    fun syncCoordinator(): WidgetSyncCoordinator
}

class PortfolioWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Responsive(
        setOf(SIZE_STANDARD, SIZE_TALL)
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val localizedContext = AppSettingsRuntime.wrapContextWithSavedLocale(context)
        val entryPoint = EntryPointAccessors.fromApplication(
            context.applicationContext,
            PortfolioWidgetEntryPoint::class.java
        )
        val store = entryPoint.snapshotStore()
        val appWidgetId = runCatching {
            GlanceAppWidgetManager(context).getAppWidgetId(id)
        }.getOrDefault(0)

        var snapshot = store.readSnapshot()
        if (snapshot.updatedAtMillis == 0L) {
            runCatching { entryPoint.refreshEngine().refreshAll(useNetwork = false) }
            snapshot = store.readSnapshot()
        }

        val config = store.readConfig(appWidgetId, WidgetType.PORTFOLIO)
        val isPrivacyHidden = store.isPortfolioPrivacyHidden()
        val palette = WidgetThemeResolver.resolvePalette(
            context = localizedContext,
            themeOverride = config.themeOverride,
            appThemeMode = AppSettingsRuntime.activeThemeMode,
            opacity = config.surfaceOpacity
        )
        val summary = snapshot.portfolioSummary
        val isPositive = (summary.change24hPercent ?: 0.0) >= 0.0
        val sparkBitmap = when {
            isPrivacyHidden -> SparklineBitmapRenderer.renderPrivacyLine(
                widthPx = 320,
                heightPx = 68,
                color = palette.textMutedArgb
            )
            summary.sparkline7d.size >= 2 -> SparklineBitmapRenderer.render(
                points = summary.sparkline7d,
                widthPx = 320,
                heightPx = 68,
                lineColor = if (isPositive) palette.positiveArgb else palette.negativeArgb,
                fillArea = true,
                strokeWidthPx = 4f
            )
            else -> null
        }
        val allocationBarBitmap = if (!isPrivacyHidden && summary.topAllocations.isNotEmpty()) {
            SparklineBitmapRenderer.renderAllocationBar(
                sharesPercent = summary.topAllocations.map { it.sharePercent },
                colors = palette.allocationColors,
                trackColor = palette.dividerArgb,
                widthPx = 320,
                heightPx = 12
            )
        } else {
            null
        }

        provideContent {
            PortfolioWidgetContent(
                context = localizedContext,
                appWidgetId = appWidgetId,
                palette = palette,
                currencyCode = snapshot.currency,
                summary = summary,
                isPrivacyHidden = isPrivacyHidden,
                sparklineBitmap = sparkBitmap,
                allocationBarBitmap = allocationBarBitmap,
                updatedLabel = formatUpdatedLabel(localizedContext, snapshot.updatedAtMillis, snapshot.isOffline)
            )
        }
    }

    @Composable
    private fun PortfolioWidgetContent(
        context: Context,
        appWidgetId: Int,
        palette: WidgetPalette,
        currencyCode: String,
        summary: WidgetPortfolioSummary,
        isPrivacyHidden: Boolean,
        sparklineBitmap: Bitmap?,
        allocationBarBitmap: Bitmap?,
        updatedLabel: String
    ) {
        val isTall = LocalSize.current.height >= 180.dp
        val isPositive = (summary.change24hPercent ?: 0.0) >= 0.0

        WidgetContainerShell(
            palette = palette,
            onClick = WidgetDeepLinks.openPortfolio(context)
        ) {
            // Header
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = context.getString(R.string.widget_title_portfolio),
                    style = TextStyle(
                        color = ColorProvider(palette.textSecondary),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    modifier = GlanceModifier.defaultWeight(),
                    maxLines = 1
                )
                Box(
                    modifier = GlanceModifier
                        .size(36.dp)
                        .cornerRadius(18.dp)
                        .clickable(actionRunCallback<TogglePortfolioPrivacyAction>()),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        provider = ImageProvider(
                            if (isPrivacyHidden) R.drawable.ic_visibility_off_24dp else R.drawable.ic_visibility_24dp
                        ),
                        contentDescription = context.getString(
                            if (isPrivacyHidden) R.string.widget_privacy_show_cd else R.string.widget_privacy_hide_cd
                        ),
                        colorFilter = ColorFilter.tint(ColorProvider(palette.textSecondary)),
                        modifier = GlanceModifier.size(16.dp)
                    )
                }
                WidgetRefreshIconButton(
                    appWidgetId = appWidgetId,
                    palette = palette,
                    contentDescription = context.getString(R.string.widget_refresh_cd)
                )
            }

            if (!summary.hasTransactions) {
                Spacer(modifier = GlanceModifier.defaultWeight())
                Column(
                    modifier = GlanceModifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = context.getString(R.string.widget_portfolio_empty_title),
                        style = TextStyle(
                            color = ColorProvider(palette.textPrimary),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1
                    )
                    Spacer(modifier = GlanceModifier.height(4.dp))
                    Box(
                        modifier = GlanceModifier
                            .cornerRadius(10.dp)
                            .background(ColorProvider(palette.positiveContainer))
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = context.getString(R.string.widget_portfolio_empty_cta),
                            style = TextStyle(
                                color = ColorProvider(palette.positiveOnContainer),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            maxLines = 1
                        )
                    }
                }
                Spacer(modifier = GlanceModifier.defaultWeight())
                return@WidgetContainerShell
            }

            // Balance + 24h delta badge
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val balanceText = if (isPrivacyHidden) {
                    context.getString(R.string.widget_balance_hidden)
                } else {
                    WidgetDomainLogic.formatCurrency(summary.totalValue, currencyCode)
                }
                Text(
                    text = balanceText,
                    style = TextStyle(
                        color = ColorProvider(palette.textPrimary),
                        fontSize = if (isTall) 26.sp else 22.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    modifier = GlanceModifier.defaultWeight(),
                    maxLines = 1
                )
                Spacer(modifier = GlanceModifier.width(8.dp))
                val deltaLabel = if (isPrivacyHidden) {
                    WidgetDomainLogic.formatSignedPercent(summary.change24hPercent)
                } else {
                    val pct = WidgetDomainLogic.formatSignedPercent(summary.change24hPercent)
                    val amt = WidgetDomainLogic.formatSignedCurrency(summary.change24hValue, currencyCode)
                    "$pct ($amt)"
                }
                Box(
                    modifier = GlanceModifier
                        .cornerRadius(6.dp)
                        .background(
                            ColorProvider(
                                if (isPrivacyHidden) palette.surfaceRaised
                                else if (isPositive) palette.positiveContainer else palette.negativeContainer
                            )
                        )
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = deltaLabel,
                        style = TextStyle(
                            color = ColorProvider(
                                if (isPrivacyHidden) palette.textSecondary
                                else if (isPositive) palette.positiveOnContainer else palette.negative
                            ),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1
                    )
                }
            }

            Spacer(modifier = GlanceModifier.height(if (isTall) 10.dp else 6.dp))

            // 7d sparkline (or neutral dashed privacy line)
            if (sparklineBitmap != null) {
                Image(
                    provider = ImageProvider(sparklineBitmap),
                    contentDescription = context.getString(R.string.widget_portfolio_period_7d),
                    contentScale = ContentScale.FillBounds,
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .height(if (isTall) 62.dp else 36.dp)
                )
            } else {
                Spacer(modifier = GlanceModifier.height(if (isTall) 40.dp else 20.dp))
            }

            Spacer(modifier = GlanceModifier.defaultWeight())

            // Allocation bar
            if (allocationBarBitmap != null && !isPrivacyHidden) {
                Image(
                    provider = ImageProvider(allocationBarBitmap),
                    contentDescription = null,
                    contentScale = ContentScale.FillBounds,
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .height(6.dp)
                )
                Spacer(modifier = GlanceModifier.height(6.dp))
            }

            // Footer: Top 3 allocation + timestamp
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val allocText = if (isPrivacyHidden) {
                    context.getString(R.string.widget_balance_hidden)
                } else {
                    summary.topAllocations.joinToString(" · ") { slice ->
                        "${slice.symbol} ${slice.sharePercent.toInt()}%"
                    }
                }
                Text(
                    text = allocText,
                    style = TextStyle(
                        color = ColorProvider(palette.textSecondary),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    modifier = GlanceModifier.defaultWeight(),
                    maxLines = 1
                )
                Spacer(modifier = GlanceModifier.width(6.dp))
                Text(
                    text = updatedLabel,
                    style = TextStyle(
                        color = ColorProvider(palette.textSecondary),
                        fontSize = 10.sp
                    ),
                    maxLines = 1
                )
            }
        }
    }

    companion object {
        val SIZE_STANDARD = DpSize(250.dp, 120.dp)
        val SIZE_TALL = DpSize(250.dp, 210.dp)
    }
}

class PortfolioWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = PortfolioWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        val entryPoint = EntryPointAccessors.fromApplication(
            context.applicationContext,
            PortfolioWidgetEntryPoint::class.java
        )
        CoroutineScope(Dispatchers.IO).launch {
            entryPoint.syncCoordinator().syncPeriodicSchedule()
            entryPoint.syncCoordinator().enqueueImmediateRefresh(useNetwork = true)
        }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        val entryPoint = EntryPointAccessors.fromApplication(
            context.applicationContext,
            PortfolioWidgetEntryPoint::class.java
        )
        CoroutineScope(Dispatchers.IO).launch {
            entryPoint.syncCoordinator().onWidgetsDeleted(appWidgetIds)
        }
    }
}
