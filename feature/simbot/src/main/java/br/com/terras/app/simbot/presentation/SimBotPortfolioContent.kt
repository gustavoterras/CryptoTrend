package br.com.terras.app.simbot.presentation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.airbnb.lottie.LottieProperty
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.LottieConstants
import com.airbnb.lottie.compose.rememberLottieComposition
import com.airbnb.lottie.compose.rememberLottieDynamicProperties
import com.airbnb.lottie.compose.rememberLottieDynamicProperty
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.terras.app.common.toCompactDateTime
import br.com.terras.app.cryptotrend.core.dsm.R
import br.com.terras.app.dsm.ui.component.AppTabBar
import br.com.terras.app.dsm.ui.component.AppTabItem
import br.com.terras.app.dsm.ui.component.OdometerText
import br.com.terras.app.dsm.ui.component.RippleButton
import br.com.terras.app.dsm.ui.component.RippleButtonSize
import br.com.terras.app.dsm.ui.component.RippleButtonVariant
import br.com.terras.app.dsm.ui.component.RippleTextField
import br.com.terras.app.dsm.ui.component.SelectionTileGroup
import br.com.terras.app.dsm.ui.component.SelectionTileItem
import br.com.terras.app.dsm.ui.component.TrendColor
import br.com.terras.app.dsm.ui.theme.AppBottomSpacing
import br.com.terras.app.dsm.ui.theme.AppTopSpacing
import br.com.terras.app.dsm.ui.theme.asMoneyStyle
import br.com.terras.app.market.model.MarketCoinTarget
import br.com.terras.app.simbot.domain.SimBotAccount
import br.com.terras.app.simbot.domain.SimBotAccountStatus
import br.com.terras.app.simbot.domain.SimBotPauseReason
import br.com.terras.app.simbot.domain.SimBotProfileMatrix
import br.com.terras.app.simbot.domain.SimBotRiskProfile
import br.com.terras.app.simbot.domain.SimTradeCloseReason
import br.com.terras.app.simbot.domain.SimTradeDirection
import br.com.terras.app.simbot.domain.SimTradeStatus
import br.com.terras.app.simbot.domain.SimulatedTrade
import java.util.Locale

@Composable
fun SimBotPortfolioContent(
    topPadding: Dp,
    onOpenReport: () -> Unit,
    onCoinClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    showSettingsSheet: Boolean = false,
    onDismissSettingsSheet: () -> Unit = {},
    onBinanceConnected: () -> Unit = {},
    coinAvatar: @Composable (imageUrl: String, symbol: String, sizeDp: Int) -> Unit = { _, _, _ -> },
    viewModel: SimBotViewModel = hiltViewModel()
) {
    val account by viewModel.account.collectAsStateWithLifecycle()
    val selectedTrackedCoins by viewModel.selectedTrackedCoins.collectAsStateWithLifecycle()
    val trackedCoins by viewModel.trackedCoins.collectAsStateWithLifecycle()
    val coinPickerState by viewModel.coinPickerState.collectAsStateWithLifecycle()
    val activeTrades by viewModel.activeTrades.collectAsStateWithLifecycle()
    val allTrades by viewModel.allTrades.collectAsStateWithLifecycle()
    val unrealizedPnl by viewModel.unrealizedPnlUsd.collectAsStateWithLifecycle()
    val report by viewModel.report.collectAsStateWithLifecycle()
    val displayCurrency by viewModel.displayCurrency.collectAsStateWithLifecycle()

    var showResetDialog by remember { mutableStateOf(false) }
    var showLocalSettingsSheet by remember { mutableStateOf(false) }
    var showBinanceSheet by remember { mutableStateOf(false) }
    var showStartSheet by remember { mutableStateOf(false) }
    var pendingSelectedCoins by remember { mutableStateOf<List<MarketCoinTarget>>(emptyList()) }
    var selectedSubTab by rememberSaveable { mutableIntStateOf(0) }
    var selectedSliceId by remember { mutableStateOf<String?>(null) }

    val currentAccount = account
    if (currentAccount == null && activeTrades.isEmpty() && allTrades.isEmpty()) {
        SimBotPortfolioEmptyState(
            topPadding = topPadding,
            onStart = {
                pendingSelectedCoins = selectedTrackedCoins
                viewModel.resetCoinSearch()
                viewModel.loadPopularCoins()
                showStartSheet = true
            },
            modifier = modifier
        )
        if (showStartSheet) {
            SimBotActivationSheet(
                coinSymbol = pendingSelectedCoins.firstOrNull()?.symbol.orEmpty(),
                realCoinBalanceUsd = null,
                account = null,
                requireCoinSelection = true,
                selectedCoins = pendingSelectedCoins,
                coinPickerQuery = coinPickerState.query,
                coinPickerResults = coinPickerState.coins,
                isCoinPickerLoading = coinPickerState.isLoading,
                onCoinPickerQueryChange = viewModel::updateCoinSearchQuery,
                onToggleCoin = { coin ->
                    pendingSelectedCoins = toggleCoinInList(
                        current = pendingSelectedCoins,
                        coin = coin,
                        maxSelection = SimBotProfileMatrix.maxMonitoredCoins
                    )
                },
                coinAvatar = coinAvatar,
                onStartOrResume = { equity, profile ->
                    if (pendingSelectedCoins.isEmpty()) return@SimBotActivationSheet
                    viewModel.activateBot(
                        initialEquityUsd = equity,
                        profile = profile,
                        trackedCoins = pendingSelectedCoins
                    )
                },
                onPause = {},
                onOpenReport = onOpenReport,
                onDismiss = {
                    showStartSheet = false
                    viewModel.resetCoinSearch()
                },
                displayCurrency = displayCurrency
            )
        }
        if (showSettingsSheet) {
            PortfolioBinanceOnlySettingsSheet(
                onOpenBinanceIntegration = {
                    onDismissSettingsSheet()
                    showBinanceSheet = true
                },
                onDismiss = onDismissSettingsSheet
            )
        }
        if (showBinanceSheet) {
            PortfolioBinanceSheetHost(
                coinAvatar = coinAvatar,
                onConnected = {
                    showBinanceSheet = false
                    onBinanceConnected()
                },
                onDismiss = { showBinanceSheet = false }
            )
        }
        return
    }

    val safeAccount = currentAccount ?: SimBotAccount()
    val totalEquity = (safeAccount.totalRealizedEquityUsd + unrealizedPnl).coerceAtLeast(0.0)
    val isActive = safeAccount.status == SimBotAccountStatus.ACTIVE
    val openPositions = remember(activeTrades) {
        activeTrades.filter { it.status.isPositionOpen }
    }
    val historyTrades = remember(allTrades) {
        allTrades
            .sortedByDescending { it.closedAtMillis ?: it.enteredAtMillis ?: it.createdAtMillis }
            .take(120)
    }
    val coinImagesById = remember(allTrades, activeTrades) {
        (allTrades + activeTrades)
            .filter { it.coinImageUrl.isNotBlank() }
            .associate { it.coinId to it.coinImageUrl }
    }

    val assetsLabel = stringResource(R.string.simbot_subtab_assets)
    val ordersLabel = stringResource(R.string.simbot_subtab_orders)
    val evolutionLabel = stringResource(R.string.simbot_subtab_evolution)
    val historyLabel = stringResource(R.string.simbot_subtab_history)
    val subTabs = remember(assetsLabel, ordersLabel, evolutionLabel, historyLabel) {
        listOf(
            AppTabItem(
                title = assetsLabel,
                iconRes = R.drawable.ic_portfolio_24dp,
                testTag = "simbot_subtab_assets",
                weight = 0.88f
            ),
            AppTabItem(
                title = ordersLabel,
                iconRes = R.drawable.ic_swap_vert_24dp,
                testTag = "simbot_subtab_orders",
                weight = 0.94f
            ),
            AppTabItem(
                title = evolutionLabel,
                iconRes = R.drawable.ic_trending_up_24dp,
                testTag = "simbot_subtab_evolution",
                weight = 1.09f
            ),
            AppTabItem(
                title = historyLabel,
                iconRes = R.drawable.ic_schedule_24dp,
                testTag = "simbot_subtab_history",
                weight = 1.09f
            )
        )
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("simbot_portfolio_list"),
        contentPadding = PaddingValues(
            top = topPadding,
            bottom = 116.dp
        )
    ) {
        item(key = "simbot_summary") {
            SimAccountSummaryHeader(
                account = safeAccount,
                totalEquity = totalEquity,
                unrealizedPnl = unrealizedPnl,
                isActive = isActive,
                trackedCoins = trackedCoins,
                displayCurrency = displayCurrency,
                onOpenSettings = { showLocalSettingsSheet = true }
            )
            HorizontalDivider(
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant
            )
        }

        item(key = "simbot_subtab_bar") {
            AppTabBar(
                tabs = subTabs,
                selectedTabIndex = selectedSubTab.coerceIn(0, subTabs.lastIndex),
                onSelectTab = { selectedSubTab = it },
                modifier = Modifier.testTag("simbot_subtab_control")
            )
        }

        when (selectedSubTab) {
            0 -> {
                simBotAssetsTabItems(
                    account = safeAccount,
                    openPositions = openPositions,
                    totalEquity = totalEquity,
                    selectedSliceId = selectedSliceId,
                    onSelectSlice = { selectedSliceId = it },
                    latestPriceFor = viewModel::latestPriceFor,
                    onCoinClick = onCoinClick,
                    coinAvatar = coinAvatar,
                    displayCurrency = displayCurrency
                )
            }
            1 -> {
                if (activeTrades.isEmpty()) {
                    item(key = "simbot_active_empty") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = stringResource(R.string.simbot_empty_active_positions),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                } else {
                    itemsIndexed(activeTrades, key = { _, it -> "active_${it.id}" }) { index, trade ->
                        val livePrice = viewModel.latestPriceFor(trade.coinId) ?: trade.lastObservedPrice
                        SimActiveTradeRow(
                            trade = trade,
                            currentPrice = livePrice,
                            displayCurrency = displayCurrency,
                            onClick = { onCoinClick(trade.coinId) },
                            onClose = { viewModel.closeTradeManually(trade.id) }
                        )
                        if (trade.status.isPositionOpen) {
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 18.dp),
                                thickness = 1.dp,
                                color = MaterialTheme.colorScheme.outlineVariant
                            )
                            SimProtectiveStopOrderRow(
                                trade = trade,
                                displayCurrency = displayCurrency,
                                onClick = { onCoinClick(trade.coinId) }
                            )
                        }
                        if (index != activeTrades.lastIndex) {
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 18.dp),
                                thickness = 1.dp,
                                color = MaterialTheme.colorScheme.outlineVariant
                            )
                        }
                    }
                }
            }
            2 -> {
                item(key = "simbot_evolution_tab") {
                    SimBotEvolutionTabContent(
                        report = report,
                        currentEquity = totalEquity,
                        initialEquity = safeAccount.initialEquityUsd,
                        displayCurrency = displayCurrency
                    )
                }
            }
            else -> {
                if (historyTrades.isEmpty()) {
                    item(key = "simbot_ledger_empty") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = stringResource(R.string.simbot_empty_ledger),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                } else {
                    itemsIndexed(historyTrades, key = { _, it -> "history_trade_${it.id}" }) { index, trade ->
                        SimOrderHistoryRow(
                            trade = trade,
                            coinImageUrl = trade.coinImageUrl.ifBlank { coinImagesById[trade.coinId].orEmpty() },
                            coinAvatar = coinAvatar,
                            displayCurrency = displayCurrency,
                            onClick = { onCoinClick(trade.coinId) }
                        )
                        if (index != historyTrades.lastIndex) {
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 18.dp),
                                thickness = 1.dp,
                                color = MaterialTheme.colorScheme.outlineVariant
                            )
                        }
                    }
                }
            }
        }
    }

    val isSettingsOpen = showSettingsSheet || showLocalSettingsSheet
    LaunchedEffect(isSettingsOpen) {
        if (isSettingsOpen) {
            viewModel.loadPopularCoins()
        } else {
            viewModel.resetCoinSearch()
        }
    }
    if (isSettingsOpen) {
        val currentMonitoredCoins = selectedTrackedCoins.ifEmpty { trackedCoins }
        SimBotSettingsSheet(
            account = safeAccount,
            isActive = isActive,
            monitoredCoins = currentMonitoredCoins,
            canResume = trackedCoins.isNotEmpty() || currentMonitoredCoins.isNotEmpty(),
            coinPickerQuery = coinPickerState.query,
            coinPickerResults = coinPickerState.coins,
            isCoinPickerLoading = coinPickerState.isLoading,
            onCoinPickerQueryChange = viewModel::updateCoinSearchQuery,
            onSaveMonitoredCoins = { updatedCoins ->
                viewModel.setTrackedCoins(updatedCoins)
                viewModel.resetCoinSearch()
            },
            coinAvatar = coinAvatar,
            onSelectProfile = { profile -> viewModel.updateProfile(profile) },
            onToggleActive = {
                if (isActive) {
                    viewModel.pauseBot()
                } else {
                    if (currentMonitoredCoins.isEmpty()) return@SimBotSettingsSheet
                    viewModel.activateBot(
                        initialEquityUsd = safeAccount.initialEquityUsd,
                        profile = safeAccount.profile,
                        trackedCoins = currentMonitoredCoins
                    )
                }
            },
            onOpenReset = {
                showLocalSettingsSheet = false
                onDismissSettingsSheet()
                showResetDialog = true
            },
            onOpenBinanceIntegration = {
                showLocalSettingsSheet = false
                onDismissSettingsSheet()
                showBinanceSheet = true
            },
            onDismiss = {
                showLocalSettingsSheet = false
                onDismissSettingsSheet()
            }
        )
    }

    if (showBinanceSheet) {
        PortfolioBinanceSheetHost(
            coinAvatar = coinAvatar,
            onConnected = {
                showBinanceSheet = false
                onBinanceConnected()
            },
            onDismiss = { showBinanceSheet = false }
        )
    }

    if (showResetDialog) {
        SimResetSessionDialog(
            currentEquity = safeAccount.initialEquityUsd,
            currentProfile = safeAccount.profile,
            displayCurrency = displayCurrency,
            onConfirm = { newEquity, newProfile, keepHistory ->
                viewModel.resetAccount(
                    newInitialEquityUsd = newEquity,
                    newProfile = newProfile,
                    keepReportHistory = keepHistory
                )
                showResetDialog = false
            },
            onDismiss = { showResetDialog = false }
        )
    }
}

@Composable
private fun SimAccountSummaryHeader(
    account: SimBotAccount,
    totalEquity: Double,
    unrealizedPnl: Double,
    isActive: Boolean,
    trackedCoins: List<MarketCoinTarget>,
    onOpenSettings: () -> Unit,
    displayCurrency: SimDisplayCurrency = SimDisplayCurrency.USD
) {
    val displayedBalance = formatUsd(totalEquity, displayCurrency)
    val balanceFontSize = when {
        displayedBalance.length >= 18 -> 28.sp
        displayedBalance.length >= 15 -> 31.sp
        displayedBalance.length >= 12 -> 34.sp
        else -> 36.sp
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("simbot_summary_header")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = 18.dp,
                    end = 18.dp,
                    top = AppTopSpacing.ContentTopPadding,
                    bottom = 14.dp
                ),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(end = 112.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.simbot_kpi_equity),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    SimBadgePill(text = stringResource(R.string.simbot_badge_simulated))
                }
                OdometerText(
                    text = displayedBalance,
                    rawValue = displayCurrency.convertFromUsd(totalEquity),
                    animateChanges = true,
                    style = MaterialTheme.typography.headlineLarge.asMoneyStyle(),
                    fontSize = balanceFontSize,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth()
                )
            }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = formatSignedUsd(unrealizedPnl, displayCurrency),
                    style = MaterialTheme.typography.bodyMedium.asMoneyStyle(),
                    fontWeight = FontWeight.SemiBold,
                    color = if (unrealizedPnl >= 0.0) {
                        MaterialTheme.colorScheme.scrim
                    } else {
                        MaterialTheme.colorScheme.error
                    }
                )
                Text(
                    text = when {
                        isActive -> stringResource(R.string.simbot_status_active_live)
                        account.pauseReason == SimBotPauseReason.DAILY_LOSS_LIMIT ->
                            stringResource(R.string.simbot_status_paused_daily_limit)
                        account.pauseReason == SimBotPauseReason.APP_CLOSED ->
                            stringResource(R.string.simbot_status_paused_app_closed)
                        else -> stringResource(R.string.simbot_status_paused)
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = when {
                        isActive -> MaterialTheme.colorScheme.scrim
                        account.pauseReason == SimBotPauseReason.DAILY_LOSS_LIMIT -> MaterialTheme.colorScheme.error
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
                val monitoredSymbols = remember(trackedCoins) {
                    trackedCoins.joinToString(", ") { coin ->
                        coin.symbol.ifBlank { coin.coinId.uppercase(Locale.US) }
                    }
                }
                Text(
                    text = if (monitoredSymbols.isNotEmpty()) {
                        stringResource(R.string.simbot_monitoring_label, monitoredSymbols)
                    } else {
                        stringResource(R.string.simbot_no_coin_selected)
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (monitoredSymbols.isNotEmpty()) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.error
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("simbot_monitored_coins_label")
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                SimMetricInlineRow(stringResource(R.string.simbot_kpi_cash), formatUsd(account.cashAvailableUsd, displayCurrency))
                SimMetricInlineRow(stringResource(R.string.simbot_kpi_margin), formatUsd(account.reservedMarginUsd, displayCurrency))
                SimMetricInlineRow(
                    stringResource(R.string.simbot_kpi_realized),
                    formatSignedUsd(account.realizedPnlUsd, displayCurrency),
                    valueColor = if (account.realizedPnlUsd >= 0.0) {
                        MaterialTheme.colorScheme.scrim
                    } else {
                        MaterialTheme.colorScheme.error
                    }
                )
            }
        }
        }

        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(end = 12.dp)
                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onOpenSettings)
                .padding(horizontal = 6.dp)
                .testTag("simbot_profile_pill"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(
                        if (isActive) {
                            MaterialTheme.colorScheme.scrim
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
            )
            Text(
                text = account.profile.displayLabel(),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.surface
            )
        }
    }
}

@Composable
private fun SimMetricInlineRow(
    label: String,
    value: String,
    valueColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.surface
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontSize = 11.5.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = valueColor,
            maxLines = 1,
            textAlign = TextAlign.End,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f, fill = false)
                .padding(start = 6.dp)
        )
    }
}

private enum class SimBotSettingsStep(val stepNumber: Int) {
    MAIN(1),
    EDIT_COINS(2)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SimBotSettingsSheet(
    account: SimBotAccount,
    isActive: Boolean,
    monitoredCoins: List<MarketCoinTarget>,
    canResume: Boolean,
    coinPickerQuery: String,
    coinPickerResults: List<MarketCoinTarget>,
    isCoinPickerLoading: Boolean,
    onCoinPickerQueryChange: (String) -> Unit,
    onSaveMonitoredCoins: (List<MarketCoinTarget>) -> Unit,
    coinAvatar: @Composable (imageUrl: String, symbol: String, sizeDp: Int) -> Unit,
    onSelectProfile: (SimBotRiskProfile) -> Unit,
    onToggleActive: () -> Unit,
    onOpenReset: () -> Unit,
    onOpenBinanceIntegration: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val statusBarTopPadding = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    var currentStep by remember { mutableStateOf(SimBotSettingsStep.MAIN) }
    var draftCoins by remember(monitoredCoins) { mutableStateOf(monitoredCoins) }
    val maxMonitoredCoins = SimBotProfileMatrix.maxMonitoredCoins
    val maxPositionsForProfile = remember(account.profile) {
        SimBotProfileMatrix.specFor(account.profile).maxConcurrentPositions
    }
    val showPositionsHint = monitoredCoins.size > maxPositionsForProfile

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        windowInsets = WindowInsets(0, 0, 0, 0),
        modifier = Modifier
            .padding(top = statusBarTopPadding)
            .testTag("simbot_settings_sheet")
    ) {
        BackHandler(enabled = currentStep == SimBotSettingsStep.EDIT_COINS) {
            draftCoins = monitoredCoins
            onCoinPickerQueryChange("")
            currentStep = SimBotSettingsStep.MAIN
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .align(Alignment.CenterHorizontally)
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = AppBottomSpacing.BottomActionPadding)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                when (currentStep) {
                    SimBotSettingsStep.MAIN -> {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_sim_bot_24dp),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.inversePrimary,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = stringResource(R.string.simbot_settings_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.surface
                        )
                        SimBadgePill(text = stringResource(R.string.simbot_badge_simulated))
                    }

                    SimBotSettingsStep.EDIT_COINS -> {
                        IconButton(
                            onClick = {
                                draftCoins = monitoredCoins
                                onCoinPickerQueryChange("")
                                currentStep = SimBotSettingsStep.MAIN
                            },
                            modifier = Modifier.testTag("simbot_settings_coins_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.simbot_step_back_cd),
                                tint = MaterialTheme.colorScheme.surface
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.simbot_step_choose_coins_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.surface
                            )
                            Text(
                                text = stringResource(R.string.simbot_step_choose_coins_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            AnimatedContent(
                targetState = currentStep,
                transitionSpec = {
                    val forward = targetState.stepNumber >= initialState.stepNumber
                    val enterSlide = slideInHorizontally(
                        animationSpec = tween(280, easing = FastOutSlowInEasing),
                        initialOffsetX = { fullWidth -> if (forward) fullWidth / 4 else -fullWidth / 4 }
                    ) + fadeIn(tween(240))
                    val exitSlide = slideOutHorizontally(
                        animationSpec = tween(220, easing = FastOutSlowInEasing),
                        targetOffsetX = { fullWidth -> if (forward) -fullWidth / 4 else fullWidth / 4 }
                    ) + fadeOut(tween(180))
                    enterSlide togetherWith exitSlide
                },
                label = "SimBotSettingsStepContent"
            ) { step ->
                when (step) {
                    SimBotSettingsStep.MAIN -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            // Flat monitored cryptocurrencies row
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.simbot_coin_section_title),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.surface
                                )
                                val monitoredSummary = remember(monitoredCoins) {
                                    monitoredCoins.joinToString(", ") { coin ->
                                        coin.symbol.ifBlank { coin.coinId.uppercase(Locale.US) }
                                    }
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = 48.dp)
                                        .clickable {
                                            draftCoins = monitoredCoins
                                            currentStep = SimBotSettingsStep.EDIT_COINS
                                        }
                                        .padding(vertical = 4.dp)
                                        .testTag("simbot_settings_coins_row"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = monitoredSummary.ifEmpty {
                                            stringResource(R.string.simbot_no_coin_selected)
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = if (monitoredSummary.isNotEmpty()) {
                                            MaterialTheme.colorScheme.surface
                                        } else {
                                            MaterialTheme.colorScheme.error
                                        },
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(end = 8.dp)
                                    )
                                    TextButton(
                                        onClick = {
                                            draftCoins = monitoredCoins
                                            currentStep = SimBotSettingsStep.EDIT_COINS
                                        },
                                        modifier = Modifier
                                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                            .testTag("simbot_change_coin_button")
                                    ) {
                                        Text(
                                            text = stringResource(R.string.simbot_coin_change_action),
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.scrim
                                        )
                                    }
                                }
                                if (showPositionsHint) {
                                    Text(
                                        text = stringResource(
                                            R.string.simbot_coin_monitoring_vs_positions_hint,
                                            monitoredCoins.size,
                                            maxPositionsForProfile
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier
                                            .padding(bottom = 6.dp)
                                            .testTag("simbot_settings_coin_limit_hint")
                                    )
                                }
                                HorizontalDivider(
                                    thickness = 1.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant
                                )
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = stringResource(R.string.simbot_profile_section_title),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.surface
                                )
                                SelectionTileGroup(
                                    items = listOf(
                                        SelectionTileItem(
                                            value = SimBotRiskProfile.CONSERVATIVE,
                                            title = SimBotRiskProfile.CONSERVATIVE.displayLabel(),
                                            subtitle = SimBotRiskProfile.CONSERVATIVE.subtitleLabel(),
                                            accentColor = MaterialTheme.colorScheme.scrim,
                                            testTag = "simbot_settings_profile_conservative"
                                        ),
                                        SelectionTileItem(
                                            value = SimBotRiskProfile.MODERATE,
                                            title = SimBotRiskProfile.MODERATE.displayLabel(),
                                            subtitle = SimBotRiskProfile.MODERATE.subtitleLabel(),
                                            accentColor = MaterialTheme.colorScheme.inversePrimary,
                                            testTag = "simbot_settings_profile_moderate"
                                        ),
                                        SelectionTileItem(
                                            value = SimBotRiskProfile.ADVANCED,
                                            title = SimBotRiskProfile.ADVANCED.displayLabel(),
                                            subtitle = SimBotRiskProfile.ADVANCED.subtitleLabel(),
                                            accentColor = MaterialTheme.colorScheme.error,
                                            testTag = "simbot_settings_profile_advanced"
                                        )
                                    ),
                                    selectedValue = account.profile,
                                    onSelect = onSelectProfile,
                                    columns = 1,
                                    verticalSpacing = 8.dp
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                RippleButton(
                                    text = stringResource(R.string.simbot_action_reset),
                                    size = RippleButtonSize.FILL,
                                    variant = RippleButtonVariant.SECONDARY,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("simbot_reset_button"),
                                    onClick = onOpenReset
                                )
                                RippleButton(
                                    text = if (isActive) {
                                        stringResource(R.string.simbot_action_stop)
                                    } else {
                                        stringResource(R.string.simbot_action_resume)
                                    },
                                    size = RippleButtonSize.FILL,
                                    variant = RippleButtonVariant.PRIMARY,
                                    enabled = isActive || canResume,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("simbot_settings_toggle_button"),
                                    onClick = onToggleActive
                                )
                            }

                            HorizontalDivider(
                                thickness = 1.dp,
                                color = MaterialTheme.colorScheme.outlineVariant
                            )

                            BinanceIntegrationSimpleRow(
                                onClick = onOpenBinanceIntegration
                            )
                        }
                    }

                    SimBotSettingsStep.EDIT_COINS -> {
                        val saveLabel = if (draftCoins.isNotEmpty()) {
                            stringResource(R.string.simbot_step_save_coins, draftCoins.size)
                        } else {
                            stringResource(R.string.simbot_step_continue)
                        }
                        SimBotCoinPickerStepContent(
                            selectedCoins = draftCoins,
                            maxSelection = maxMonitoredCoins,
                            query = coinPickerQuery,
                            results = coinPickerResults,
                            isLoading = isCoinPickerLoading,
                            confirmButtonLabel = saveLabel,
                            confirmButtonTestTag = "simbot_settings_save_coins_button",
                            onQueryChange = onCoinPickerQueryChange,
                            onToggleCoin = { coin ->
                                draftCoins = toggleCoinInList(
                                    current = draftCoins,
                                    coin = coin,
                                    maxSelection = maxMonitoredCoins
                                )
                            },
                            onConfirm = {
                                onSaveMonitoredCoins(draftCoins)
                                currentStep = SimBotSettingsStep.MAIN
                            },
                            coinAvatar = coinAvatar
                        )
                    }
                }
            }
        }
    }
}

internal fun toggleCoinInList(
    current: List<MarketCoinTarget>,
    coin: MarketCoinTarget,
    maxSelection: Int
): List<MarketCoinTarget> {
    val cleanId = coin.coinId.trim().lowercase(Locale.US)
    if (cleanId.isEmpty()) return current
    val exists = current.any { it.coinId.equals(cleanId, ignoreCase = true) }
    return when {
        exists -> current.filterNot { it.coinId.equals(cleanId, ignoreCase = true) }
        current.size >= maxSelection -> current
        else -> current + coin.copy(coinId = cleanId)
    }
}

@Composable
private fun SimMiniKpi(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.surface
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.asMoneyStyle(),
            fontWeight = FontWeight.SemiBold,
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun SimActiveTradeRow(
    trade: SimulatedTrade,
    currentPrice: Double,
    onClick: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    displayCurrency: SimDisplayCurrency = SimDisplayCurrency.USD
) {
    val isLong = trade.direction == SimTradeDirection.LONG
    val directionColor = if (isLong) MaterialTheme.colorScheme.scrim else MaterialTheme.colorScheme.error
    val unrealized = trade.unrealizedPnlUsd(currentPrice)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 12.dp)
            .testTag("simbot_active_trade_${trade.id}"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = trade.coinSymbol.uppercase(Locale.US),
                    style = MaterialTheme.typography.bodyLarge,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.surface
                )
                Text(
                    text = trade.direction.name,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = directionColor
                )
                Text(
                    text = trade.status.displayBadge(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = if (trade.status == SimTradeStatus.ARMED) {
                    stringResource(R.string.simbot_trade_score, trade.entryScore)
                } else {
                    formatSignedUsd(unrealized, displayCurrency)
                },
                style = MaterialTheme.typography.bodyMedium.asMoneyStyle(),
                fontWeight = FontWeight.Bold,
                color = when {
                    trade.status == SimTradeStatus.ARMED -> MaterialTheme.colorScheme.onSurfaceVariant
                    unrealized >= 0.0 -> MaterialTheme.colorScheme.scrim
                    else -> MaterialTheme.colorScheme.error
                }
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            SimMiniKpi(stringResource(R.string.simbot_trade_entry), formatSimPrice(trade.avgEntryPrice, displayCurrency))
            SimMiniKpi(stringResource(R.string.simbot_trade_stop), formatSimPrice(trade.currentStopLossPrice, displayCurrency), valueColor = MaterialTheme.colorScheme.error)
            SimMiniKpi(stringResource(R.string.simbot_trade_tp1), formatSimPrice(trade.target1Price, displayCurrency), valueColor = MaterialTheme.colorScheme.scrim)
            SimMiniKpi(stringResource(R.string.simbot_trade_tp2), formatSimPrice(trade.target2Price, displayCurrency), valueColor = MaterialTheme.colorScheme.scrim)
        }

        val openedText = stringResource(
            R.string.simbot_order_opened_at,
            trade.createdAtMillis.toCompactDateTime()
        )
        val executedText = trade.enteredAtMillis
            ?.takeIf { it != trade.createdAtMillis }
            ?.let { stringResource(R.string.simbot_order_executed_at, it.toCompactDateTime()) }

        Text(
            text = if (executedText != null) "$openedText · $executedText" else openedText,
            style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val qtyLabel = if (trade.status == SimTradeStatus.ARMED && trade.reservedMarginUsd > 0.0) {
                    "${formatSimQty(trade.remainingQuantity)} ${trade.coinSymbol.uppercase(Locale.US)} · ${formatUsd(trade.reservedMarginUsd, displayCurrency)}"
                } else {
                    "${formatSimQty(trade.remainingQuantity)} ${trade.coinSymbol.uppercase(Locale.US)}"
                }
                Text(
                    text = qtyLabel,
                    style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (trade.tp1Hit) {
                    Text(
                        text = stringResource(R.string.simbot_trade_be_active),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.scrim
                    )
                }
                if (trade.hadAppPause) {
                    Text(
                        text = stringResource(R.string.simbot_trade_paused_flag),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.inversePrimary
                    )
                }
            }
            if (trade.status == SimTradeStatus.ARMED) {
                TextButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("simbot_close_trade_${trade.id}")
                ) {
                    Text(
                        text = stringResource(R.string.simbot_action_cancel_order),
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
internal fun SimProtectiveStopOrderRow(
    trade: SimulatedTrade,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    displayCurrency: SimDisplayCurrency = SimDisplayCurrency.USD
) {
    val symbolUpper = trade.coinSymbol.uppercase(Locale.US)
    val stopSideLabel = if (trade.direction == SimTradeDirection.LONG) {
        stringResource(R.string.simbot_stop_side_sell)
    } else {
        stringResource(R.string.simbot_stop_side_buy)
    }
    val createdAt = trade.enteredAtMillis ?: trade.createdAtMillis
    val projectedStopPnl = trade.unrealizedPnlUsd(trade.currentStopLossPrice)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 12.dp)
            .testTag("simbot_stop_order_${trade.id}"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = symbolUpper,
                    style = MaterialTheme.typography.bodyLarge,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.surface
                )
                Text(
                    text = stopSideLabel,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.error
                )
                Text(
                    text = stringResource(R.string.simbot_trade_status_armed),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = formatSignedUsd(projectedStopPnl, displayCurrency),
                style = MaterialTheme.typography.bodyMedium.asMoneyStyle(),
                fontWeight = FontWeight.Bold,
                color = if (projectedStopPnl >= 0.0) {
                    MaterialTheme.colorScheme.scrim
                } else {
                    MaterialTheme.colorScheme.error
                }
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(28.dp)
        ) {
            SimMiniKpi(
                label = stringResource(R.string.simbot_trade_entry),
                value = formatSimPrice(trade.avgEntryPrice, displayCurrency)
            )
            SimMiniKpi(
                label = stringResource(R.string.simbot_trade_stop),
                value = formatSimPrice(trade.currentStopLossPrice, displayCurrency),
                valueColor = MaterialTheme.colorScheme.error
            )
        }

        Text(
            text = stringResource(R.string.simbot_order_opened_at, createdAt.toCompactDateTime()),
            style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "${formatSimQty(trade.remainingQuantity)} $symbolUpper",
                    style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (trade.tp1Hit) {
                    Text(
                        text = stringResource(R.string.simbot_trade_be_active),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.scrim
                    )
                }
                if (trade.hadAppPause) {
                    Text(
                        text = stringResource(R.string.simbot_trade_paused_flag),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.inversePrimary
                    )
                }
            }
        }
    }
}

@Composable
internal fun SimOrderHistoryRow(
    trade: SimulatedTrade,
    coinImageUrl: String,
    coinAvatar: @Composable (imageUrl: String, symbol: String, sizeDp: Int) -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    displayCurrency: SimDisplayCurrency = SimDisplayCurrency.USD
) {
    val symbolUpper = trade.coinSymbol.uppercase(Locale.US)
    val directionColor = if (trade.direction == SimTradeDirection.LONG) {
        TrendColor.UP.textColor
    } else {
        TrendColor.DOWN.textColor
    }
    val statusSuffix = buildString {
        append(trade.status.displayBadge())
        if (trade.closeReason != SimTradeCloseReason.NONE) {
            append(" · ")
            append(trade.closeReason.shortLabel())
        }
    }
    val priceLine = if (trade.closePrice != null && trade.status == SimTradeStatus.CLOSED) {
        "${formatSimQty(trade.initialQuantity)} · ${formatSimPrice(trade.avgEntryPrice, displayCurrency)} → ${formatSimPrice(trade.closePrice, displayCurrency)}"
    } else {
        "${formatSimQty(trade.initialQuantity)} × ${formatSimPrice(trade.avgEntryPrice, displayCurrency)}"
    }
    val openedText = stringResource(
        R.string.simbot_order_opened_at,
        trade.createdAtMillis.toCompactDateTime()
    )
    val executedText = trade.enteredAtMillis
        ?.takeIf { it != trade.createdAtMillis }
        ?.let { stringResource(R.string.simbot_order_executed_at, it.toCompactDateTime()) }
    val closedText = trade.closedAtMillis?.let {
        stringResource(R.string.simbot_order_closed_at, it.toCompactDateTime())
    }
    val notionalUsd = trade.avgEntryPrice * trade.initialQuantity
    val showPnl = trade.status == SimTradeStatus.CLOSED || trade.realizedPnlUsd != 0.0

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 12.dp)
            .testTag("simbot_history_trade_${trade.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1.35f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            coinAvatar(coinImageUrl, symbolUpper, 36)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = symbolUpper,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.surface,
                        maxLines = 1
                    )
                    Text(
                        text = trade.direction.name,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = directionColor,
                        maxLines = 1
                    )
                    Text(
                        text = statusSuffix,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = priceLine,
                    style = MaterialTheme.typography.bodySmall.asMoneyStyle(),
                    fontSize = 11.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (executedText != null) "$openedText · $executedText" else openedText,
                    style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (closedText != null) {
                    Text(
                        text = closedText,
                        style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        Column(
            modifier = Modifier.padding(start = 8.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = if (showPnl) {
                    formatSignedUsd(trade.realizedPnlUsd, displayCurrency)
                } else {
                    formatUsd(notionalUsd, displayCurrency)
                },
                style = MaterialTheme.typography.bodyMedium.asMoneyStyle(),
                fontWeight = FontWeight.Bold,
                color = when {
                    showPnl && trade.realizedPnlUsd > 0.0 -> MaterialTheme.colorScheme.scrim
                    showPnl && trade.realizedPnlUsd < 0.0 -> MaterialTheme.colorScheme.error
                    else -> MaterialTheme.colorScheme.surface
                }
            )
            if (trade.totalFeesUsd > 0.0) {
                Text(
                    text = "Fee ${formatUsd(trade.totalFeesUsd, displayCurrency)}",
                    style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SimBotPortfolioEmptyState(
    topPadding: Dp,
    onStart: () -> Unit,
    modifier: Modifier = Modifier
) {
    val composition by rememberLottieComposition(
        LottieCompositionSpec.RawRes(R.raw.simbot_empty_robot)
    )
    val watermarkBaseArgb = MaterialTheme.colorScheme.onSurfaceVariant.toArgb()
    val watermarkAccentArgb = MaterialTheme.colorScheme.inversePrimary.toArgb()
    val dynamicProperties = rememberLottieDynamicProperties(
        rememberLottieDynamicProperty(
            property = LottieProperty.COLOR,
            value = watermarkBaseArgb,
            keyPath = arrayOf("**", "BotBaseFill")
        ),
        rememberLottieDynamicProperty(
            property = LottieProperty.COLOR,
            value = watermarkBaseArgb,
            keyPath = arrayOf("**", "BotSoftFill")
        ),
        rememberLottieDynamicProperty(
            property = LottieProperty.COLOR,
            value = watermarkBaseArgb,
            keyPath = arrayOf("**", "BotBaseStroke")
        ),
        rememberLottieDynamicProperty(
            property = LottieProperty.STROKE_COLOR,
            value = watermarkBaseArgb,
            keyPath = arrayOf("**", "BotBaseStroke")
        ),
        rememberLottieDynamicProperty(
            property = LottieProperty.COLOR,
            value = watermarkAccentArgb,
            keyPath = arrayOf("**", "BotAccentFill")
        ),
        rememberLottieDynamicProperty(
            property = LottieProperty.COLOR,
            value = watermarkAccentArgb,
            keyPath = arrayOf("**", "BotAccentStroke")
        ),
        rememberLottieDynamicProperty(
            property = LottieProperty.STROKE_COLOR,
            value = watermarkAccentArgb,
            keyPath = arrayOf("**", "BotAccentStroke")
        )
    )
    val emptyContentDescription = stringResource(R.string.simbot_empty_animation_cd)

    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val imeBottom = WindowInsets.ime.asPaddingValues().calculateBottomPadding()
    val effectiveBottomPadding = maxOf(
        imeBottom + AppBottomSpacing.BottomActionPadding,
        navBarBottom + AppBottomSpacing.FloatingNavClearance
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(
                start = 20.dp,
                end = 20.dp,
                top = topPadding + AppTopSpacing.ContentTopPadding,
                bottom = effectiveBottomPadding
            )
            .testTag("simbot_empty_watermark"),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 460.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    LottieAnimation(
                        composition = composition,
                        iterations = LottieConstants.IterateForever,
                        speed = 0.85f,
                        dynamicProperties = dynamicProperties,
                        modifier = Modifier
                            .size(180.dp)
                            .alpha(0.28f)
                            .semantics { contentDescription = emptyContentDescription }
                            .testTag("simbot_empty_lottie")
                    )

                    Text(
                        text = stringResource(R.string.simbot_empty_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.surface,
                        textAlign = TextAlign.Center
                    )

                    Text(
                        text = stringResource(R.string.simbot_empty_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        lineHeight = 20.sp
                    )
                }
            }

            RippleButton(
                text = stringResource(R.string.simbot_action_start),
                size = RippleButtonSize.FILL,
                variant = RippleButtonVariant.PRIMARY,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .testTag("simbot_empty_start_button"),
                onClick = onStart
            )
        }
    }
}

@Composable
private fun SimResetSessionDialog(
    currentEquity: Double,
    currentProfile: SimBotRiskProfile,
    onConfirm: (Double, SimBotRiskProfile, Boolean) -> Unit,
    onDismiss: () -> Unit,
    displayCurrency: SimDisplayCurrency = SimDisplayCurrency.USD
) {
    var equityInput by remember { mutableStateOf("") }
    var selectedProfile by remember { mutableStateOf(currentProfile) }
    val parsed = remember(equityInput) { parseEquityInput(equityInput) }
    val parsedUsd = remember(parsed, displayCurrency) { parsed?.let { displayCurrency.convertToUsd(it) } }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.primary,
        title = {
            Text(
                text = stringResource(R.string.simbot_reset_dialog_title),
                color = MaterialTheme.colorScheme.surface
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                RippleTextField(
                    value = equityInput,
                    onValueChange = { equityInput = it },
                    label = stringResource(R.string.simbot_field_initial_equity_currency, displayCurrency.code),
                    placeholder = stringResource(R.string.simbot_field_initial_equity_hint),
                    prefix = {
                        Text(
                            text = displayCurrency.symbol,
                            style = MaterialTheme.typography.bodyLarge.asMoneyStyle(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    isError = equityInput.isNotBlank() && parsed == null,
                    textStyle = MaterialTheme.typography.bodyMedium.asMoneyStyle()
                )
                SelectionTileGroup(
                    items = listOf(
                        SelectionTileItem(
                            value = SimBotRiskProfile.CONSERVATIVE,
                            title = SimBotRiskProfile.CONSERVATIVE.displayLabel(),
                            subtitle = SimBotRiskProfile.CONSERVATIVE.subtitleLabel(),
                            accentColor = MaterialTheme.colorScheme.scrim
                        ),
                        SelectionTileItem(
                            value = SimBotRiskProfile.MODERATE,
                            title = SimBotRiskProfile.MODERATE.displayLabel(),
                            subtitle = SimBotRiskProfile.MODERATE.subtitleLabel(),
                            accentColor = MaterialTheme.colorScheme.inversePrimary
                        ),
                        SelectionTileItem(
                            value = SimBotRiskProfile.ADVANCED,
                            title = SimBotRiskProfile.ADVANCED.displayLabel(),
                            subtitle = SimBotRiskProfile.ADVANCED.subtitleLabel(),
                            accentColor = MaterialTheme.colorScheme.error
                        )
                    ),
                    selectedValue = selectedProfile,
                    onSelect = { selectedProfile = it },
                    columns = 1,
                    verticalSpacing = 8.dp
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = parsed != null,
                onClick = { onConfirm(parsedUsd ?: currentEquity, selectedProfile, true) },
                modifier = Modifier.testTag("simbot_reset_confirm_button")
            ) {
                Text(
                    text = stringResource(R.string.simbot_reset_dialog_confirm),
                    color = MaterialTheme.colorScheme.scrim,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = stringResource(R.string.simbot_reset_dialog_cancel),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    )
}

@Composable
private fun BinanceIntegrationSimpleRow(
    onClick: () -> Unit
) {
    val contentDesc = stringResource(R.string.drawer_binance_integration_cd)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .semantics { contentDescription = contentDesc }
            .padding(vertical = 8.dp)
            .testTag("portfolio_settings_binance_integration_row"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            painter = painterResource(id = R.drawable.ic_binance_24dp),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.inversePrimary,
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = stringResource(R.string.drawer_binance_integration_title),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.surface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PortfolioBinanceOnlySettingsSheet(
    onOpenBinanceIntegration: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val statusBarTopPadding = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        windowInsets = WindowInsets(0, 0, 0, 0),
        modifier = Modifier
            .padding(top = statusBarTopPadding)
            .testTag("portfolio_settings_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .align(Alignment.CenterHorizontally)
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = AppBottomSpacing.BottomActionPadding),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.simbot_settings_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.surface
            )
            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
            BinanceIntegrationSimpleRow(onClick = onOpenBinanceIntegration)
        }
    }
}

@Composable
private fun PortfolioBinanceSheetHost(
    coinAvatar: @Composable (imageUrl: String, symbol: String, sizeDp: Int) -> Unit = { _, _, _ -> },
    onConnected: () -> Unit,
    onDismiss: () -> Unit,
    viewModel: BinanceLiveViewModel = hiltViewModel()
) {
    val vaultState by viewModel.vaultState.collectAsStateWithLifecycle()
    val displayCurrency by viewModel.displayCurrency.collectAsStateWithLifecycle()
    val coinPickerState by viewModel.coinPickerState.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusyAction.collectAsStateWithLifecycle()

    LaunchedEffect(vaultState.isConfigured) {
        viewModel.loadPopularCoins()
    }

    if (vaultState.isConfigured) {
        BinanceControlSheet(
            vaultState = vaultState,
            displayCurrency = displayCurrency,
            isBusy = isBusy,
            coinPickerQuery = coinPickerState.query,
            coinPickerResults = coinPickerState.coins,
            isCoinPickerLoading = coinPickerState.isLoading,
            onCoinPickerQueryChange = viewModel::updateCoinSearchQuery,
            onSaveTrackedCoins = { coins ->
                viewModel.updateTrackedCoins(coins)
                viewModel.resetCoinSearch()
            },
            onSelectProfile = viewModel::updateProfile,
            coinAvatar = coinAvatar,
            onReconcileNow = viewModel::reconcileNow,
            onToggleActive = viewModel::toggleLiveEntries,
            onUpdateMaxCapital = viewModel::updateMaxCapital,
            onEmergencyCloseAll = { viewModel.emergencyCloseAll() },
            onRevokeVault = { viewModel.revokeVault(onRevoked = onDismiss) },
            onDismiss = {
                viewModel.resetCoinSearch()
                onDismiss()
            }
        )
    } else {
        BinanceVaultWizardSheet(
            coinAvatar = coinAvatar,
            onConnected = onConnected,
            onDismiss = onDismiss,
            viewModel = viewModel
        )
    }
}

