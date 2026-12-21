package br.com.terras.app.cryptotrend.widget.config

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.updateAll
import br.com.terras.app.common.settings.AppSettingsRepository
import br.com.terras.app.common.settings.AppSettingsRuntime
import br.com.terras.app.common.settings.AppThemeMode
import br.com.terras.app.cryptotrend.core.dsm.R
import br.com.terras.app.cryptotrend.widget.data.WidgetDomainLogic
import br.com.terras.app.cryptotrend.widget.data.WidgetMarketBatchFetcher
import br.com.terras.app.cryptotrend.widget.data.WidgetRefreshEngine
import br.com.terras.app.cryptotrend.widget.data.WidgetSnapshotStore
import br.com.terras.app.cryptotrend.widget.model.WidgetCoinSnapshot
import br.com.terras.app.cryptotrend.widget.model.WidgetDefaults
import br.com.terras.app.cryptotrend.widget.model.WidgetInstanceConfig
import br.com.terras.app.cryptotrend.widget.model.WidgetSortOrder
import br.com.terras.app.cryptotrend.widget.model.WidgetSurfaceOpacity
import br.com.terras.app.cryptotrend.widget.model.WidgetThemeOverride
import br.com.terras.app.cryptotrend.widget.model.WidgetType
import br.com.terras.app.cryptotrend.widget.widgets.FavoritesWidget
import br.com.terras.app.cryptotrend.widget.widgets.FavoritesWidgetReceiver
import br.com.terras.app.cryptotrend.widget.widgets.PortfolioWidget
import br.com.terras.app.cryptotrend.widget.widgets.PortfolioWidgetReceiver
import br.com.terras.app.cryptotrend.widget.widgets.SimBotWidget
import br.com.terras.app.cryptotrend.widget.widgets.SimBotWidgetReceiver
import br.com.terras.app.cryptotrend.widget.widgets.SingleCoinWidget
import br.com.terras.app.cryptotrend.widget.widgets.SingleCoinWidgetReceiver
import br.com.terras.app.cryptotrend.widget.worker.WidgetSyncCoordinator
import br.com.terras.app.database.favorites.FavoriteCoinsLocalRepository
import br.com.terras.app.dsm.ui.theme.DSMTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.Locale
import javax.inject.Inject

/**
 * Shared flat, cardless configuration screen for all v1 CryptoTrend home screen widgets.
 * Supports initial placement configuration and later reconfiguration (API 28+).
 */
@AndroidEntryPoint
class WidgetConfigActivity : ComponentActivity() {

    @Inject lateinit var snapshotStore: WidgetSnapshotStore
    @Inject lateinit var batchFetcher: WidgetMarketBatchFetcher
    @Inject lateinit var refreshEngine: WidgetRefreshEngine
    @Inject lateinit var syncCoordinator: WidgetSyncCoordinator
    @Inject lateinit var favoritesRepository: FavoriteCoinsLocalRepository
    @Inject lateinit var appSettingsRepository: AppSettingsRepository

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppSettingsRuntime.wrapContextWithSavedLocale(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val appWidgetId = intent?.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            setResult(RESULT_CANCELED)
            finish()
            return
        }

        // Default to CANCELED until the user taps Save
        setResult(
            RESULT_CANCELED,
            Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
        )

        val widgetType = resolveWidgetType(appWidgetId)

        setContent {
            val appSettings = appSettingsRepository.currentSettings()
            val systemDark = isSystemInDarkTheme()
            val useDark = when (appSettings.themeMode) {
                AppThemeMode.SYSTEM -> systemDark
                AppThemeMode.LIGHT -> false
                AppThemeMode.DARK -> true
            }

            DSMTheme(
                useDarkTheme = useDark,
                activeQuoteCurrency = appSettings.currency.code
            ) {
                WidgetConfigScreen(
                    appWidgetId = appWidgetId,
                    widgetType = widgetType,
                    currencyCode = appSettings.currency.code,
                    onClose = { finish() },
                    onSave = { config, intervalMinutes, privacyHidden ->
                        saveAndFinish(appWidgetId, config, intervalMinutes, privacyHidden)
                    }
                )
            }
        }
    }

    private fun resolveWidgetType(appWidgetId: Int): WidgetType {
        val providerClass = runCatching {
            AppWidgetManager.getInstance(this).getAppWidgetInfo(appWidgetId)?.provider?.className
        }.getOrNull()
        return when (providerClass) {
            PortfolioWidgetReceiver::class.java.name -> WidgetType.PORTFOLIO
            FavoritesWidgetReceiver::class.java.name -> WidgetType.FAVORITES
            SingleCoinWidgetReceiver::class.java.name -> WidgetType.SINGLE_COIN
            SimBotWidgetReceiver::class.java.name -> WidgetType.SIMBOT
            else -> WidgetType.SINGLE_COIN
        }
    }

    private suspend fun saveAndFinish(
        appWidgetId: Int,
        config: WidgetInstanceConfig,
        intervalMinutes: Long,
        privacyHidden: Boolean
    ) {
        snapshotStore.saveConfig(config)
        snapshotStore.setRefreshIntervalMinutes(intervalMinutes)
        if (config.widgetType == WidgetType.PORTFOLIO) {
            snapshotStore.setPortfolioPrivacyHidden(privacyHidden)
        }
        syncCoordinator.syncPeriodicSchedule(forceUpdateInterval = true)
        runCatching { refreshEngine.refreshAll(useNetwork = false) }
        when (config.widgetType) {
            WidgetType.PORTFOLIO -> runCatching { PortfolioWidget().updateAll(this) }
            WidgetType.FAVORITES -> runCatching { FavoritesWidget().updateAll(this) }
            WidgetType.SINGLE_COIN -> runCatching { SingleCoinWidget().updateAll(this) }
            WidgetType.SIMBOT -> runCatching { SimBotWidget().updateAll(this) }
        }
        syncCoordinator.enqueueImmediateRefresh(useNetwork = true, targetWidgetIds = intArrayOf(appWidgetId))

        setResult(
            RESULT_OK,
            Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
        )
        finish()
    }

    @Composable
    private fun WidgetConfigScreen(
        appWidgetId: Int,
        widgetType: WidgetType,
        currencyCode: String,
        onClose: () -> Unit,
        onSave: suspend (WidgetInstanceConfig, Long, Boolean) -> Unit
    ) {
        val scope = rememberCoroutineScope()
        var isLoaded by remember { mutableStateOf(false) }
        var isSaving by remember { mutableStateOf(false) }
        var themeOverride by remember { mutableStateOf(WidgetThemeOverride.SYSTEM) }
        var opacity by remember { mutableStateOf(WidgetSurfaceOpacity.SOLID) }
        var sortOrder by remember { mutableStateOf(WidgetSortOrder.RECENT) }
        var intervalMinutes by remember { mutableLongStateOf(WidgetDefaults.DEFAULT_REFRESH_INTERVAL_MINUTES) }
        var privacyHidden by remember { mutableStateOf(false) }
        var selectedCoinId by remember { mutableStateOf<String?>(null) }
        var searchQuery by remember { mutableStateOf("") }
        var availableCoins by remember { mutableStateOf<List<WidgetCoinSnapshot>>(emptyList()) }
        var favoriteIdSet by remember { mutableStateOf<Set<String>>(emptySet()) }
        var isLoadingCoins by remember { mutableStateOf(false) }

        LaunchedEffect(appWidgetId, widgetType) {
            val existing = snapshotStore.readConfig(appWidgetId, widgetType)
            themeOverride = existing.themeOverride
            opacity = existing.surfaceOpacity
            sortOrder = existing.sortOrder
            selectedCoinId = existing.selectedCoinId
            intervalMinutes = snapshotStore.readRefreshIntervalMinutes()
            privacyHidden = snapshotStore.isPortfolioPrivacyHidden()
            isLoaded = true

            if (widgetType == WidgetType.SINGLE_COIN) {
                isLoadingCoins = true
                val favIds = runCatching {
                    favoritesRepository.observeFavoriteIds().first()
                        .map(WidgetDomainLogic::normalizeCoinId)
                        .toSet()
                }.getOrDefault(emptySet())
                favoriteIdSet = favIds
                val topCoins = batchFetcher.fetchTopMarketCoins(currencyCode)
                availableCoins = topCoins.sortedByDescending { it.id in favIds }
                if (selectedCoinId.isNullOrBlank()) {
                    selectedCoinId = availableCoins.firstOrNull()?.id ?: WidgetDefaults.DEFAULT_SINGLE_COIN_ID
                }
                isLoadingCoins = false
            }
        }

        val filteredCoins = remember(availableCoins, searchQuery) {
            val q = searchQuery.trim().lowercase(Locale.US)
            if (q.isEmpty()) availableCoins
            else availableCoins.filter {
                it.symbol.lowercase(Locale.US).contains(q) ||
                    it.name.lowercase(Locale.US).contains(q) ||
                    it.id.contains(q)
            }
        }

        val titleRes = when (widgetType) {
            WidgetType.PORTFOLIO -> R.string.widget_portfolio_label
            WidgetType.FAVORITES -> R.string.widget_favorites_label
            WidgetType.SINGLE_COIN -> R.string.widget_single_coin_label
            WidgetType.SIMBOT -> R.string.widget_simbot_label
        }
        val canSave = isLoaded && !isSaving && (
            widgetType != WidgetType.SINGLE_COIN || !selectedCoinId.isNullOrBlank()
        )

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.testTag("widget_config_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(android.R.string.cancel),
                            tint = MaterialTheme.colorScheme.surface
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.widget_config_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.surface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(titleRes),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
            },
            bottomBar = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.background)
                        .navigationBarsPadding()
                ) {
                    HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 600.dp)
                            .align(Alignment.CenterHorizontally)
                            .padding(horizontal = 20.dp, vertical = 14.dp)
                    ) {
                        Button(
                            onClick = {
                                isSaving = true
                                val config = WidgetInstanceConfig(
                                    appWidgetId = appWidgetId,
                                    widgetType = widgetType,
                                    selectedCoinId = if (widgetType == WidgetType.SINGLE_COIN) selectedCoinId else null,
                                    themeOverride = themeOverride,
                                    surfaceOpacity = opacity,
                                    sortOrder = sortOrder
                                )
                                scope.launch {
                                    onSave(config, intervalMinutes, privacyHidden)
                                }
                            },
                            enabled = canSave,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.secondary,
                                contentColor = MaterialTheme.colorScheme.onSecondary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 50.dp)
                                .testTag("widget_config_save_button")
                        ) {
                            if (isSaving) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onSecondary
                                )
                            } else {
                                Text(
                                    text = stringResource(R.string.widget_config_save),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .widthIn(max = 600.dp)
            ) {
                item {
                    HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                }

                // Appearance (Theme)
                item {
                    ConfigSectionHeader(stringResource(R.string.widget_config_section_theme))
                    ConfigOptionRow(
                        label = stringResource(R.string.widget_config_theme_system),
                        selected = themeOverride == WidgetThemeOverride.SYSTEM,
                        onClick = { themeOverride = WidgetThemeOverride.SYSTEM },
                        testTag = "widget_theme_system"
                    )
                    ConfigOptionRow(
                        label = stringResource(R.string.widget_config_theme_dark),
                        selected = themeOverride == WidgetThemeOverride.DARK,
                        onClick = { themeOverride = WidgetThemeOverride.DARK },
                        testTag = "widget_theme_dark"
                    )
                    ConfigOptionRow(
                        label = stringResource(R.string.widget_config_theme_light),
                        selected = themeOverride == WidgetThemeOverride.LIGHT,
                        onClick = { themeOverride = WidgetThemeOverride.LIGHT },
                        testTag = "widget_theme_light"
                    )
                    HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                }

                // Background opacity
                item {
                    ConfigSectionHeader(stringResource(R.string.widget_config_section_opacity))
                    ConfigOptionRow(
                        label = stringResource(R.string.widget_config_opacity_solid),
                        selected = opacity == WidgetSurfaceOpacity.SOLID,
                        onClick = { opacity = WidgetSurfaceOpacity.SOLID },
                        testTag = "widget_opacity_solid"
                    )
                    ConfigOptionRow(
                        label = stringResource(R.string.widget_config_opacity_translucent),
                        selected = opacity == WidgetSurfaceOpacity.TRANSLUCENT,
                        onClick = { opacity = WidgetSurfaceOpacity.TRANSLUCENT },
                        testTag = "widget_opacity_translucent"
                    )
                    HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                }

                // Portfolio privacy default
                if (widgetType == WidgetType.PORTFOLIO) {
                    item {
                        ConfigSectionHeader(stringResource(R.string.widget_config_section_privacy))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { privacyHidden = !privacyHidden }
                                .padding(horizontal = 20.dp, vertical = 14.dp)
                                .testTag("widget_config_privacy_toggle"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.widget_config_privacy_label),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.surface
                                )
                                Text(
                                    text = stringResource(R.string.widget_config_privacy_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Switch(checked = privacyHidden, onCheckedChange = { privacyHidden = it })
                        }
                        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }

                // Favorites sort order
                if (widgetType == WidgetType.FAVORITES) {
                    item {
                        ConfigSectionHeader(stringResource(R.string.widget_config_section_sort))
                        ConfigOptionRow(
                            label = stringResource(R.string.widget_config_sort_recent),
                            selected = sortOrder == WidgetSortOrder.RECENT,
                            onClick = { sortOrder = WidgetSortOrder.RECENT },
                            testTag = "widget_sort_recent"
                        )
                        ConfigOptionRow(
                            label = stringResource(R.string.widget_config_sort_change_desc),
                            selected = sortOrder == WidgetSortOrder.CHANGE_DESC,
                            onClick = { sortOrder = WidgetSortOrder.CHANGE_DESC },
                            testTag = "widget_sort_change_desc"
                        )
                        ConfigOptionRow(
                            label = stringResource(R.string.widget_config_sort_change_asc),
                            selected = sortOrder == WidgetSortOrder.CHANGE_ASC,
                            onClick = { sortOrder = WidgetSortOrder.CHANGE_ASC },
                            testTag = "widget_sort_change_asc"
                        )
                        ConfigOptionRow(
                            label = stringResource(R.string.widget_config_sort_price_desc),
                            selected = sortOrder == WidgetSortOrder.PRICE_DESC,
                            onClick = { sortOrder = WidgetSortOrder.PRICE_DESC },
                            testTag = "widget_sort_price_desc"
                        )
                        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }

                // Refresh interval (for market-backed widgets)
                if (widgetType != WidgetType.SIMBOT) {
                    item {
                        ConfigSectionHeader(stringResource(R.string.widget_config_section_interval))
                        ConfigOptionRow(
                            label = stringResource(R.string.widget_config_interval_15),
                            selected = intervalMinutes == 15L,
                            onClick = { intervalMinutes = 15L },
                            testTag = "widget_interval_15"
                        )
                        ConfigOptionRow(
                            label = stringResource(R.string.widget_config_interval_30),
                            selected = intervalMinutes == 30L,
                            onClick = { intervalMinutes = 30L },
                            testTag = "widget_interval_30"
                        )
                        ConfigOptionRow(
                            label = stringResource(R.string.widget_config_interval_60),
                            selected = intervalMinutes == 60L,
                            onClick = { intervalMinutes = 60L },
                            testTag = "widget_interval_60"
                        )
                        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }

                // Single coin searchable picker
                if (widgetType == WidgetType.SINGLE_COIN) {
                    item {
                        ConfigSectionHeader(stringResource(R.string.widget_config_section_coin))
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text(stringResource(R.string.widget_config_search_coin_hint)) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = null
                                )
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 8.dp)
                                .testTag("widget_coin_search_input")
                        )
                    }

                    if (isLoadingCoins) {
                        item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = stringResource(R.string.widget_config_coin_loading),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else if (filteredCoins.isEmpty()) {
                        item {
                            Text(
                                text = stringResource(R.string.widget_config_coin_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp)
                            )
                        }
                    } else {
                        items(filteredCoins, key = { it.id }) { coin ->
                            val isSelected = selectedCoinId == coin.id
                            val isFav = coin.id in favoriteIdSet
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp)
                                    .clickable { selectedCoinId = coin.id }
                                    .padding(horizontal = 20.dp, vertical = 10.dp)
                                    .testTag("widget_coin_row_${coin.id}"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = coin.name.ifBlank { coin.symbol },
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.surface
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = coin.symbol,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        if (isFav) {
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = stringResource(R.string.widget_config_favorite_badge),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.inversePrimary
                                            )
                                        }
                                    }
                                    Text(
                                        text = WidgetDomainLogic.formatCurrency(coin.price, currencyCode),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary
                                    )
                                }
                            }
                            HorizontalDivider(
                                thickness = 1.dp,
                                color = MaterialTheme.colorScheme.outlineVariant,
                                modifier = Modifier.padding(horizontal = 20.dp)
                            )
                        }
                    }
                }

                item { Spacer(modifier = Modifier.height(16.dp)) }
            }
        }
    }

    @Composable
    private fun ConfigSectionHeader(title: String) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 6.dp)
        )
    }

    @Composable
    private fun ConfigOptionRow(
        label: String,
        selected: Boolean,
        onClick: () -> Unit,
        testTag: String
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(onClick = onClick)
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .testTag(testTag),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.weight(1f)
            )
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}
