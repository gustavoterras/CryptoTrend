package br.com.terras.app.cryptotrend.widget.widgets

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.ColumnScope
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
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
import br.com.terras.app.cryptotrend.widget.model.WidgetCoinSnapshot
import br.com.terras.app.cryptotrend.widget.model.WidgetDefaults
import br.com.terras.app.cryptotrend.widget.model.WidgetType
import br.com.terras.app.cryptotrend.widget.render.SparklineBitmapRenderer
import br.com.terras.app.cryptotrend.widget.render.WidgetCoinIconCache
import br.com.terras.app.cryptotrend.widget.ui.WidgetChangeBadge
import br.com.terras.app.cryptotrend.widget.ui.WidgetContainerShell
import br.com.terras.app.cryptotrend.widget.ui.WidgetDeepLinks
import br.com.terras.app.cryptotrend.widget.ui.WidgetPalette
import br.com.terras.app.cryptotrend.widget.ui.WidgetThemeResolver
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
interface SingleCoinWidgetEntryPoint {
    fun snapshotStore(): WidgetSnapshotStore
    fun refreshEngine(): WidgetRefreshEngine
    fun iconCache(): WidgetCoinIconCache
    fun syncCoordinator(): WidgetSyncCoordinator
}

class SingleCoinWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Responsive(
        setOf(SIZE_PILL_2X1, SIZE_SQUARE_2X2, SIZE_BAR_4X1)
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val localizedContext = AppSettingsRuntime.wrapContextWithSavedLocale(context)
        val entryPoint = EntryPointAccessors.fromApplication(
            context.applicationContext,
            SingleCoinWidgetEntryPoint::class.java
        )
        val store = entryPoint.snapshotStore()
        val iconCache = entryPoint.iconCache()
        val appWidgetId = runCatching {
            GlanceAppWidgetManager(context).getAppWidgetId(id)
        }.getOrDefault(0)

        var snapshot = store.readSnapshot()
        val config = store.readConfig(appWidgetId, WidgetType.SINGLE_COIN)
        val targetCoinId = config.selectedCoinId?.let(WidgetDomainLogic::normalizeCoinId)
            ?.takeIf { it.isNotEmpty() }
            ?: WidgetDefaults.DEFAULT_SINGLE_COIN_ID

        if (snapshot.updatedAtMillis == 0L || targetCoinId !in snapshot.coinsById) {
            runCatching { entryPoint.refreshEngine().refreshAll(useNetwork = false) }
            snapshot = store.readSnapshot()
        }

        val palette = WidgetThemeResolver.resolvePalette(
            context = localizedContext,
            themeOverride = config.themeOverride,
            appThemeMode = AppSettingsRuntime.activeThemeMode,
            opacity = config.surfaceOpacity
        )
        val coin = snapshot.coinsById[targetCoinId]
        val iconBitmap = coin?.let {
            iconCache.loadIconOrBadge(
                coinId = it.id,
                symbol = it.symbol,
                badgeBgColor = palette.surfaceRaisedArgb,
                badgeTextColor = palette.textPrimaryArgb
            )
        }
        val sparklineBitmap = coin?.let {
            val isPositive = (it.change24h ?: 0.0) >= 0.0
            SparklineBitmapRenderer.render(
                points = it.sparkline7d,
                widthPx = 220,
                heightPx = 64,
                lineColor = if (isPositive) palette.positiveArgb else palette.negativeArgb,
                fillArea = true,
                strokeWidthPx = 4f
            )
        }

        provideContent {
            SingleCoinWidgetContent(
                context = localizedContext,
                appWidgetId = appWidgetId,
                palette = palette,
                currencyCode = snapshot.currency,
                coin = coin,
                iconBitmap = iconBitmap,
                sparklineBitmap = sparklineBitmap
            )
        }
    }

    @Composable
    private fun SingleCoinWidgetContent(
        context: Context,
        appWidgetId: Int,
        palette: WidgetPalette,
        currencyCode: String,
        coin: WidgetCoinSnapshot?,
        iconBitmap: Bitmap?,
        sparklineBitmap: Bitmap?
    ) {
        val size = LocalSize.current
        if (coin == null) {
            WidgetContainerShell(
                palette = palette,
                onClick = WidgetDeepLinks.openConfig(context, appWidgetId)
            ) {
                Spacer(modifier = GlanceModifier.defaultWeight())
                Text(
                    text = context.getString(R.string.widget_single_coin_empty_title),
                    style = TextStyle(
                        color = ColorProvider(palette.textPrimary),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1
                )
                Text(
                    text = context.getString(R.string.widget_single_coin_empty_cta),
                    style = TextStyle(
                        color = ColorProvider(palette.textSecondary),
                        fontSize = 11.sp
                    ),
                    maxLines = 1
                )
                Spacer(modifier = GlanceModifier.defaultWeight())
            }
            return
        }

        val openCoinAction = WidgetDeepLinks.openCoinDetail(context, coin.id)
        val isWideBar = size.width >= 220.dp && size.height < 110.dp
        val isSquareFocus = size.height >= 110.dp

        WidgetContainerShell(palette = palette, onClick = openCoinAction) {
            when {
                isWideBar -> WideBarContent(coin, currencyCode, palette, iconBitmap, sparklineBitmap)
                isSquareFocus -> SquareFocusContent(coin, currencyCode, palette, iconBitmap, sparklineBitmap)
                else -> CompactPillContent(coin, currencyCode, palette, iconBitmap)
            }
        }
    }

    @Composable
    private fun ColumnScope.CompactPillContent(
        coin: WidgetCoinSnapshot,
        currencyCode: String,
        palette: WidgetPalette,
        iconBitmap: Bitmap?
    ) {
        Spacer(modifier = GlanceModifier.defaultWeight())
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (iconBitmap != null) {
                Image(
                    provider = ImageProvider(iconBitmap),
                    contentDescription = coin.name.ifBlank { coin.symbol },
                    modifier = GlanceModifier.size(20.dp)
                )
                Spacer(modifier = GlanceModifier.width(6.dp))
            }
            Column(modifier = GlanceModifier.defaultWeight()) {
                Text(
                    text = coin.symbol,
                    style = TextStyle(
                        color = ColorProvider(palette.textSecondary),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1
                )
                Text(
                    text = WidgetDomainLogic.formatCurrency(coin.price, currencyCode, compact = true),
                    style = TextStyle(
                        color = ColorProvider(palette.textPrimary),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1
                )
            }
            WidgetChangeBadge(change24h = coin.change24h, palette = palette, fontSizeSp = 10)
        }
        Spacer(modifier = GlanceModifier.defaultWeight())
    }

    @Composable
    private fun ColumnScope.SquareFocusContent(
        coin: WidgetCoinSnapshot,
        currencyCode: String,
        palette: WidgetPalette,
        iconBitmap: Bitmap?,
        sparklineBitmap: Bitmap?
    ) {
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (iconBitmap != null) {
                Image(
                    provider = ImageProvider(iconBitmap),
                    contentDescription = coin.name.ifBlank { coin.symbol },
                    modifier = GlanceModifier.size(24.dp)
                )
                Spacer(modifier = GlanceModifier.width(8.dp))
            }
            Column(modifier = GlanceModifier.defaultWeight()) {
                Text(
                    text = coin.symbol,
                    style = TextStyle(
                        color = ColorProvider(palette.textPrimary),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1
                )
                if (coin.name.isNotBlank()) {
                    Text(
                        text = coin.name,
                        style = TextStyle(
                            color = ColorProvider(palette.textSecondary),
                            fontSize = 10.sp
                        ),
                        maxLines = 1
                    )
                }
            }
        }
        Spacer(modifier = GlanceModifier.defaultWeight())
        Text(
            text = WidgetDomainLogic.formatCurrency(coin.price, currencyCode),
            style = TextStyle(
                color = ColorProvider(palette.textPrimary),
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold
            ),
            maxLines = 1
        )
        Spacer(modifier = GlanceModifier.height(4.dp))
        WidgetChangeBadge(change24h = coin.change24h, palette = palette, fontSizeSp = 11)
        if (sparklineBitmap != null) {
            Spacer(modifier = GlanceModifier.height(6.dp))
            Image(
                provider = ImageProvider(sparklineBitmap),
                contentDescription = null,
                contentScale = ContentScale.FillBounds,
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .height(32.dp)
            )
        }
    }

    @Composable
    private fun ColumnScope.WideBarContent(
        coin: WidgetCoinSnapshot,
        currencyCode: String,
        palette: WidgetPalette,
        iconBitmap: Bitmap?,
        sparklineBitmap: Bitmap?
    ) {
        Spacer(modifier = GlanceModifier.defaultWeight())
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (iconBitmap != null) {
                Image(
                    provider = ImageProvider(iconBitmap),
                    contentDescription = coin.name.ifBlank { coin.symbol },
                    modifier = GlanceModifier.size(28.dp)
                )
                Spacer(modifier = GlanceModifier.width(10.dp))
            }
            Column {
                Text(
                    text = coin.name.ifBlank { coin.symbol },
                    style = TextStyle(
                        color = ColorProvider(palette.textPrimary),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1
                )
                Text(
                    text = coin.symbol,
                    style = TextStyle(
                        color = ColorProvider(palette.textSecondary),
                        fontSize = 11.sp
                    ),
                    maxLines = 1
                )
            }
            Spacer(modifier = GlanceModifier.width(10.dp))
            if (sparklineBitmap != null) {
                Image(
                    provider = ImageProvider(sparklineBitmap),
                    contentDescription = null,
                    contentScale = ContentScale.FillBounds,
                    modifier = GlanceModifier
                        .defaultWeight()
                        .height(30.dp)
                )
                Spacer(modifier = GlanceModifier.width(10.dp))
            } else {
                Spacer(modifier = GlanceModifier.defaultWeight())
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = WidgetDomainLogic.formatCurrency(coin.price, currencyCode),
                    style = TextStyle(
                        color = ColorProvider(palette.textPrimary),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1
                )
                Spacer(modifier = GlanceModifier.height(2.dp))
                WidgetChangeBadge(change24h = coin.change24h, palette = palette, fontSizeSp = 10)
            }
        }
        Spacer(modifier = GlanceModifier.defaultWeight())
    }

    companion object {
        val SIZE_PILL_2X1 = DpSize(110.dp, 56.dp)
        val SIZE_SQUARE_2X2 = DpSize(110.dp, 120.dp)
        val SIZE_BAR_4X1 = DpSize(250.dp, 56.dp)
    }
}

class SingleCoinWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SingleCoinWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        val entryPoint = EntryPointAccessors.fromApplication(
            context.applicationContext,
            SingleCoinWidgetEntryPoint::class.java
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
            SingleCoinWidgetEntryPoint::class.java
        )
        CoroutineScope(Dispatchers.IO).launch {
            entryPoint.syncCoordinator().onWidgetsDeleted(appWidgetIds)
        }
    }
}
