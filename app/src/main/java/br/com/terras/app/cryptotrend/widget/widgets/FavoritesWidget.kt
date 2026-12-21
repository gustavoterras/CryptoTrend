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
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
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
import br.com.terras.app.cryptotrend.widget.model.WidgetCoinSnapshot
import br.com.terras.app.cryptotrend.widget.model.WidgetType
import br.com.terras.app.cryptotrend.widget.render.SparklineBitmapRenderer
import br.com.terras.app.cryptotrend.widget.render.WidgetCoinIconCache
import br.com.terras.app.cryptotrend.widget.ui.WidgetChangeBadge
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
interface FavoritesWidgetEntryPoint {
    fun snapshotStore(): WidgetSnapshotStore
    fun refreshEngine(): WidgetRefreshEngine
    fun iconCache(): WidgetCoinIconCache
    fun syncCoordinator(): WidgetSyncCoordinator
}

private data class FavoriteRowRenderItem(
    val coin: WidgetCoinSnapshot,
    val iconBitmap: Bitmap,
    val sparklineBitmap: Bitmap?
)

class FavoritesWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Responsive(
        setOf(SIZE_COMPACT, SIZE_MEDIUM, SIZE_LARGE)
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val localizedContext = AppSettingsRuntime.wrapContextWithSavedLocale(context)
        val entryPoint = EntryPointAccessors.fromApplication(
            context.applicationContext,
            FavoritesWidgetEntryPoint::class.java
        )
        val store = entryPoint.snapshotStore()
        val iconCache = entryPoint.iconCache()
        val appWidgetId = runCatching {
            GlanceAppWidgetManager(context).getAppWidgetId(id)
        }.getOrDefault(0)

        var snapshot = store.readSnapshot()
        if (snapshot.updatedAtMillis == 0L) {
            runCatching { entryPoint.refreshEngine().refreshAll(useNetwork = false) }
            snapshot = store.readSnapshot()
        }

        val config = store.readConfig(appWidgetId, WidgetType.FAVORITES)
        val palette = WidgetThemeResolver.resolvePalette(
            context = localizedContext,
            themeOverride = config.themeOverride,
            appThemeMode = AppSettingsRuntime.activeThemeMode,
            opacity = config.surfaceOpacity
        )

        val sortedCoins = WidgetDomainLogic.sortFavoriteCoins(
            favoriteIds = snapshot.favoriteIds,
            coinsById = snapshot.coinsById,
            sortOrder = config.sortOrder
        ).take(MAX_RENDERED_COINS)

        val renderItems = sortedCoins.map { coin ->
            val isPositive = (coin.change24h ?: 0.0) >= 0.0
            FavoriteRowRenderItem(
                coin = coin,
                iconBitmap = iconCache.loadIconOrBadge(
                    coinId = coin.id,
                    symbol = coin.symbol,
                    badgeBgColor = palette.surfaceRaisedArgb,
                    badgeTextColor = palette.textPrimaryArgb
                ),
                sparklineBitmap = SparklineBitmapRenderer.render(
                    points = coin.sparkline7d,
                    widthPx = 112,
                    heightPx = 38,
                    lineColor = if (isPositive) palette.positiveArgb else palette.negativeArgb,
                    fillArea = false,
                    strokeWidthPx = 3f
                )
            )
        }

        provideContent {
            FavoritesWidgetContent(
                context = localizedContext,
                appWidgetId = appWidgetId,
                palette = palette,
                currencyCode = snapshot.currency,
                items = renderItems,
                updatedLabel = formatUpdatedLabel(localizedContext, snapshot.updatedAtMillis, snapshot.isOffline)
            )
        }
    }

    @Composable
    private fun FavoritesWidgetContent(
        context: Context,
        appWidgetId: Int,
        palette: WidgetPalette,
        currencyCode: String,
        items: List<FavoriteRowRenderItem>,
        updatedLabel: String
    ) {
        val height = LocalSize.current.height
        val visibleCount = when {
            height >= 260.dp -> 7
            height >= 190.dp -> 5
            else -> 3
        }
        val visibleItems = items.take(visibleCount)

        WidgetContainerShell(
            palette = palette,
            onClick = WidgetDeepLinks.openApp(context)
        ) {
            // Header
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = context.getString(R.string.widget_title_favorites),
                    style = TextStyle(
                        color = ColorProvider(palette.textPrimary),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    modifier = GlanceModifier.defaultWeight(),
                    maxLines = 1
                )
                Text(
                    text = updatedLabel,
                    style = TextStyle(
                        color = ColorProvider(palette.textSecondary),
                        fontSize = 10.sp
                    ),
                    maxLines = 1
                )
                WidgetRefreshIconButton(
                    appWidgetId = appWidgetId,
                    palette = palette,
                    contentDescription = context.getString(R.string.widget_refresh_cd)
                )
            }

            if (visibleItems.isEmpty()) {
                Spacer(modifier = GlanceModifier.defaultWeight())
                Column(
                    modifier = GlanceModifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = context.getString(R.string.widget_favorites_empty_title),
                        style = TextStyle(
                            color = ColorProvider(palette.textPrimary),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1
                    )
                    Spacer(modifier = GlanceModifier.height(4.dp))
                    Text(
                        text = context.getString(R.string.widget_favorites_empty_cta),
                        style = TextStyle(
                            color = ColorProvider(palette.textSecondary),
                            fontSize = 12.sp
                        ),
                        maxLines = 1
                    )
                }
                Spacer(modifier = GlanceModifier.defaultWeight())
                return@WidgetContainerShell
            }

            // Flat divider + rows
            Box(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(ColorProvider(palette.divider))
            ) {}

            visibleItems.forEachIndexed { index, item ->
                FavoriteCoinRow(
                    context = context,
                    item = item,
                    currencyCode = currencyCode,
                    palette = palette
                )
                if (index < visibleItems.lastIndex) {
                    Box(
                        modifier = GlanceModifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(ColorProvider(palette.divider))
                    ) {}
                }
            }
        }
    }

    @Composable
    private fun FavoriteCoinRow(
        context: Context,
        item: FavoriteRowRenderItem,
        currencyCode: String,
        palette: WidgetPalette
    ) {
        val coin = item.coin
        Row(
            modifier = GlanceModifier
                .fillMaxWidth()
                .padding(vertical = 7.dp)
                .clickable(WidgetDeepLinks.openCoinDetail(context, coin.id)),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(
                provider = ImageProvider(item.iconBitmap),
                contentDescription = coin.name.ifBlank { coin.symbol },
                modifier = GlanceModifier.size(22.dp)
            )
            Spacer(modifier = GlanceModifier.width(8.dp))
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
            if (item.sparklineBitmap != null) {
                Image(
                    provider = ImageProvider(item.sparklineBitmap),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = GlanceModifier
                        .width(46.dp)
                        .height(18.dp)
                )
                Spacer(modifier = GlanceModifier.width(8.dp))
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = WidgetDomainLogic.formatCurrency(coin.price, currencyCode),
                    style = TextStyle(
                        color = ColorProvider(palette.textPrimary),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1
                )
                Spacer(modifier = GlanceModifier.height(2.dp))
                WidgetChangeBadge(
                    change24h = coin.change24h,
                    palette = palette,
                    fontSizeSp = 10
                )
            }
        }
    }

    companion object {
        val SIZE_COMPACT = DpSize(250.dp, 120.dp)
        val SIZE_MEDIUM = DpSize(250.dp, 200.dp)
        val SIZE_LARGE = DpSize(250.dp, 280.dp)
        private const val MAX_RENDERED_COINS = 7
    }
}

class FavoritesWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = FavoritesWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        val entryPoint = EntryPointAccessors.fromApplication(
            context.applicationContext,
            FavoritesWidgetEntryPoint::class.java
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
            FavoritesWidgetEntryPoint::class.java
        )
        CoroutineScope(Dispatchers.IO).launch {
            entryPoint.syncCoordinator().onWidgetsDeleted(appWidgetIds)
        }
    }
}
