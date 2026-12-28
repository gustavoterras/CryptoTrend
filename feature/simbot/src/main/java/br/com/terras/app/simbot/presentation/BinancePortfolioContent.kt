package br.com.terras.app.simbot.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.terras.app.cryptotrend.core.dsm.R
import br.com.terras.app.dsm.ui.component.AllocationDonutChart
import br.com.terras.app.dsm.ui.component.AllocationSlice
import br.com.terras.app.dsm.ui.component.AppTabBar
import br.com.terras.app.dsm.ui.component.AppTabItem
import br.com.terras.app.dsm.ui.component.EMPTY_STATE_WATERMARK_ALPHA
import br.com.terras.app.dsm.ui.component.EmptyStateWatermarkSize
import br.com.terras.app.dsm.ui.component.OdometerText
import br.com.terras.app.dsm.ui.component.RippleButton
import br.com.terras.app.dsm.ui.component.RippleButtonSize
import br.com.terras.app.dsm.ui.component.RippleButtonVariant
import br.com.terras.app.dsm.ui.component.WatermarkEmptyStateContent
import br.com.terras.app.dsm.ui.component.portfolioChartPalette
import br.com.terras.app.dsm.ui.theme.AppBottomSpacing
import br.com.terras.app.dsm.ui.theme.AppTopSpacing
import br.com.terras.app.dsm.ui.theme.asMoneyStyle
import br.com.terras.app.simbot.binance.execution.BinanceAssetFilter
import br.com.terras.app.simbot.binance.network.BinanceOcoResponse
import br.com.terras.app.simbot.binance.network.BinanceOrderResponse
import br.com.terras.app.simbot.binance.vault.BinanceHealthStatus
import br.com.terras.app.simbot.binance.vault.BinanceVaultState
import br.com.terras.app.simbot.domain.SimTradeStatus
import br.com.terras.app.simbot.domain.SimulatedTrade
import com.airbnb.lottie.LottieProperty
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.LottieConstants
import com.airbnb.lottie.compose.rememberLottieComposition
import com.airbnb.lottie.compose.rememberLottieDynamicProperties
import com.airbnb.lottie.compose.rememberLottieDynamicProperty
import java.util.Locale

private const val BINANCE_CASH_SLICE_ID = "__binance_cash__"
private const val BINANCE_ORDERS_SLICE_ID = "__binance_pending_orders__"

@Composable
fun BinancePortfolioContent(
    topPadding: Dp,
    showControlSheet: Boolean,
    onDismissControlSheet: () -> Unit,
    onVaultRevoked: () -> Unit,
    modifier: Modifier = Modifier,
    onCoinClick: (String) -> Unit = {},
    onCoinPairClick: (coinId: String, tradingQuote: String) -> Unit = { coinId, _ -> onCoinClick(coinId) },
    onLiveCoinPairClick: (coinId: String, tradingQuote: String) -> Unit = onCoinPairClick,
    coinAvatar: @Composable (imageUrl: String, symbol: String, sizeDp: Int) -> Unit = { _, _, _ -> },
    viewModel: BinanceLiveViewModel = hiltViewModel()
) {
    val vaultState by viewModel.vaultState.collectAsStateWithLifecycle()
    val healthStatus by viewModel.healthStatus.collectAsStateWithLifecycle()
    val snapshot by viewModel.accountSnapshot.collectAsStateWithLifecycle()
    val liveTrades by viewModel.liveTrades.collectAsStateWithLifecycle()
    val livePricesByCoin by viewModel.livePricesByCoin.collectAsStateWithLifecycle()
    val terminalEventByTradeId by viewModel.terminalEventByTradeId.collectAsStateWithLifecycle()
    val report by viewModel.report.collectAsStateWithLifecycle()
    val displayCurrency by viewModel.displayCurrency.collectAsStateWithLifecycle()
    val coinPickerState by viewModel.coinPickerState.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusyAction.collectAsStateWithLifecycle()

    var selectedSubTab by rememberSaveable { mutableIntStateOf(0) }
    var selectedSliceId by remember { mutableStateOf<String?>(null) }
    var showLocalControlSheet by remember { mutableStateOf(false) }
    var showWizardSheet by remember { mutableStateOf(false) }

    if (!vaultState.isConfigured) {
        BinancePortfolioEmptyState(
            topPadding = topPadding,
            onStartIntegration = {
                viewModel.resetVerificationState()
                viewModel.resetCoinSearch()
                viewModel.loadPopularCoins()
                showWizardSheet = true
            },
            modifier = modifier
        )
        if (showWizardSheet) {
            BinanceVaultWizardSheet(
                coinAvatar = coinAvatar,
                onConnected = { showWizardSheet = false },
                onDismiss = {
                    showWizardSheet = false
                    viewModel.resetCoinSearch()
                },
                viewModel = viewModel
            )
        }
        return
    }

    val activeQuoteSymbol = vaultState.resolvedQuoteAsset.symbol
    val freeUsdt = snapshot?.activeFreeQuote ?: 0.0
    val lockedUsdt = snapshot?.activeLockedQuote ?: 0.0
    val openPositions = remember(liveTrades) {
        liveTrades.filter { it.status.isPositionOpen }
    }
    val activeTrades = remember(liveTrades) {
        liveTrades.filter { it.status.isActive }
    }
    val historyTrades = remember(liveTrades) {
        liveTrades
            .sortedByDescending { it.closedAtMillis ?: it.enteredAtMillis ?: it.createdAtMillis }
            .take(120)
    }
    val unrealizedPnl = remember(openPositions, livePricesByCoin) {
        openPositions.sumOf { trade ->
            val currentPrice = livePricesByCoin[trade.coinId.trim().lowercase(Locale.US)]
                ?: livePricesByCoin[trade.coinId]
                ?: trade.lastObservedPrice
            trade.unrealizedPnlUsd(currentPrice)
        }
    }
    val realizedPnl = remember(liveTrades) {
        liveTrades.sumOf { it.realizedPnlUsd }
    }
    val totalEquity = remember(freeUsdt, lockedUsdt, openPositions, livePricesByCoin) {
        val openNotional = openPositions.sumOf { trade ->
            val currentPrice = livePricesByCoin[trade.coinId.trim().lowercase(Locale.US)]
                ?: livePricesByCoin[trade.coinId]
                ?: trade.lastObservedPrice
            (trade.remainingQuantity * currentPrice).coerceAtLeast(0.0)
        }
        (freeUsdt + lockedUsdt + openNotional).coerceAtLeast(0.0)
    }

    val trackedCoins = vaultState.trackedCoins
    val relevantSymbols = remember(trackedCoins, liveTrades) {
        BinanceAssetFilter.filterRelevantSymbols(trackedCoins, liveTrades)
    }
    val coinImagesById = remember(liveTrades, trackedCoins) {
        buildMap {
            trackedCoins.filter { it.imageUrl.isNotBlank() }.forEach { put(it.coinId, it.imageUrl) }
            liveTrades.filter { it.coinImageUrl.isNotBlank() }.forEach { put(it.coinId, it.coinImageUrl) }
        }
    }

    val filteredOcos = remember(snapshot?.openOrderLists, relevantSymbols) {
        BinanceAssetFilter.filterOcoListsBySymbols(snapshot?.openOrderLists.orEmpty(), relevantSymbols)
    }
    val filteredOpenOrders = remember(snapshot?.openOrders, relevantSymbols) {
        BinanceAssetFilter.filterOrdersBySymbols(snapshot?.openOrders.orEmpty(), relevantSymbols)
    }

    val ordersAllocationValue = remember(lockedUsdt, freeUsdt, filteredOpenOrders, activeTrades, activeQuoteSymbol) {
        val quoteUpper = activeQuoteSymbol.uppercase(Locale.US)
        val openBuyNotional = filteredOpenOrders
            .filter {
                it.side.equals("BUY", ignoreCase = true) &&
                    it.symbol.uppercase(Locale.US).endsWith(quoteUpper)
            }
            .sumOf { order ->
                val orig = order.origQty.toDoubleOrNull() ?: 0.0
                val executed = order.executedQty.toDoubleOrNull() ?: 0.0
                val price = order.price.toDoubleOrNull() ?: 0.0
                ((orig - executed).coerceAtLeast(0.0) * price).coerceAtLeast(0.0)
            }
        val exchangeOpenArmedReserved = activeTrades
            .filter {
                it.status == SimTradeStatus.ARMED &&
                    it.syncStatus.equals("EXCHANGE_OPEN", ignoreCase = true)
            }
            .sumOf { trade ->
                when {
                    trade.reservedMarginUsd > 0.0 -> trade.reservedMarginUsd
                    trade.initialQuantity > 0.0 && trade.entryTriggerPrice > 0.0 ->
                        trade.initialQuantity * trade.entryTriggerPrice
                    else -> 0.0
                }.coerceAtLeast(0.0)
            }
        val localArmedReserved = activeTrades
            .filter {
                it.status == SimTradeStatus.ARMED &&
                    it.exchangeOrderId.isNullOrBlank() &&
                    !it.syncStatus.equals("EXCHANGE_OPEN", ignoreCase = true)
            }
            .sumOf { trade ->
                when {
                    trade.reservedMarginUsd > 0.0 -> trade.reservedMarginUsd
                    trade.initialQuantity > 0.0 && trade.entryTriggerPrice > 0.0 ->
                        trade.initialQuantity * trade.entryTriggerPrice
                    else -> 0.0
                }.coerceAtLeast(0.0)
            }
        val exchangeLocked = maxOf(lockedUsdt, openBuyNotional, exchangeOpenArmedReserved)
        val extraExchangeLocked = (exchangeLocked - lockedUsdt).coerceAtLeast(0.0)
        val freeAfterExtraExchange = (freeUsdt - extraExchangeLocked).coerceAtLeast(0.0)
        val localSlice = localArmedReserved.coerceAtMost(freeAfterExtraExchange)
        (exchangeLocked + localSlice).coerceAtLeast(0.0)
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
                testTag = "binance_subtab_assets",
                weight = 0.88f
            ),
            AppTabItem(
                title = ordersLabel,
                iconRes = R.drawable.ic_swap_vert_24dp,
                testTag = "binance_subtab_orders",
                weight = 0.94f
            ),
            AppTabItem(
                title = evolutionLabel,
                iconRes = R.drawable.ic_trending_up_24dp,
                testTag = "binance_subtab_evolution",
                weight = 1.09f
            ),
            AppTabItem(
                title = historyLabel,
                iconRes = R.drawable.ic_schedule_24dp,
                testTag = "binance_subtab_history",
                weight = 1.09f
            )
        )
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("binance_portfolio_list"),
        contentPadding = PaddingValues(
            top = topPadding,
            bottom = 116.dp
        )
    ) {
        item(key = "binance_summary") {
            BinanceAccountSummaryHeader(
                vaultState = vaultState,
                healthStatus = healthStatus,
                totalEquity = totalEquity,
                freeUsdt = freeUsdt,
                lockedUsdt = lockedUsdt,
                realizedPnl = realizedPnl,
                unrealizedPnl = unrealizedPnl,
                displayCurrency = displayCurrency,
                onOpenSettings = { showLocalControlSheet = true }
            )
            HorizontalDivider(
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant
            )
        }

        item(key = "binance_subtab_bar") {
            AppTabBar(
                tabs = subTabs,
                selectedTabIndex = selectedSubTab.coerceIn(0, subTabs.lastIndex),
                onSelectTab = { selectedSubTab = it },
                modifier = Modifier.testTag("binance_subtab_control")
            )
        }

        when (selectedSubTab) {
            0 -> {
                item(key = "binance_allocation_section") {
                    BinanceAllocationSection(
                        freeUsdt = freeUsdt,
                        lockedUsdt = lockedUsdt,
                        ordersValue = ordersAllocationValue,
                        quoteSymbol = activeQuoteSymbol,
                        openPositions = openPositions,
                        livePricesByCoin = livePricesByCoin,
                        totalEquity = totalEquity,
                        selectedSliceId = selectedSliceId,
                        onSelectSlice = { selectedSliceId = it },
                        displayCurrency = displayCurrency
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 18.dp),
                        thickness = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                }

                if (openPositions.isEmpty()) {
                    item(key = "binance_assets_empty", contentType = "binance_assets_empty") {
                        EmptyHintRow(text = stringResource(R.string.simbot_empty_assets_tab))
                    }
                } else {
                    itemsIndexed(
                        items = openPositions,
                        key = { _, trade -> "bin_asset_${trade.id}" },
                        contentType = { _, _ -> "simbot_holding_row" }
                    ) { index, trade ->
                        val livePrice = livePricesByCoin[trade.coinId.trim().lowercase(Locale.US)]
                            ?: livePricesByCoin[trade.coinId]
                            ?: trade.lastObservedPrice
                        SimBotHoldingRow(
                            trade = trade,
                            currentPrice = livePrice,
                            isHighlighted = selectedSliceId == trade.coinId,
                            onClick = { onLiveCoinPairClick(trade.coinId, activeQuoteSymbol) },
                            coinAvatar = coinAvatar,
                            displayCurrency = displayCurrency,
                            quoteSymbol = activeQuoteSymbol
                        )
                        if (index != openPositions.lastIndex) {
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 18.dp),
                                thickness = 1.dp,
                                color = MaterialTheme.colorScheme.outlineVariant
                            )
                        }
                    }
                }
            }

            1 -> {
                if (activeTrades.isEmpty() && filteredOcos.isEmpty() && filteredOpenOrders.isEmpty()) {
                    item(key = "binance_orders_empty") {
                        EmptyHintRow(text = stringResource(R.string.simbot_empty_active_positions))
                    }
                } else {
                    itemsIndexed(
                        items = activeTrades,
                        key = { _, t -> "bin_active_${t.id}" }
                    ) { index, trade ->
                        val livePrice = livePricesByCoin[trade.coinId.trim().lowercase(Locale.US)]
                            ?: livePricesByCoin[trade.coinId]
                            ?: trade.lastObservedPrice
                        SimActiveTradeRow(
                            trade = trade,
                            currentPrice = livePrice,
                            displayCurrency = displayCurrency,
                            quoteSymbol = activeQuoteSymbol,
                            onClick = { onLiveCoinPairClick(trade.coinId, activeQuoteSymbol) },
                            onClose = {
                                val realClientOrderId = trade.clientOrderId?.takeIf { it.isNotBlank() }
                                if (realClientOrderId != null) {
                                    viewModel.cancelOrder("${trade.coinSymbol.uppercase(Locale.US)}$activeQuoteSymbol", realClientOrderId)
                                } else if (trade.status == SimTradeStatus.ARMED) {
                                    viewModel.cancelLocalArmedTrade(trade.id)
                                }
                            }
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
                                quoteSymbol = activeQuoteSymbol,
                                onClick = { onLiveCoinPairClick(trade.coinId, activeQuoteSymbol) }
                            )
                        }
                        if (index != activeTrades.lastIndex || filteredOcos.isNotEmpty() || filteredOpenOrders.isNotEmpty()) {
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 18.dp),
                                thickness = 1.dp,
                                color = MaterialTheme.colorScheme.outlineVariant
                            )
                        }
                    }

                    itemsIndexed(filteredOcos, key = { _, o -> "oco_${o.orderListId}" }) { index, oco ->
                        OcoFlatRow(
                            oco = oco,
                            onCancel = { sym, id -> viewModel.cancelOcoList(sym, id) }
                        )
                        if (index < filteredOcos.lastIndex || filteredOpenOrders.isNotEmpty()) {
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 18.dp),
                                thickness = 1.dp,
                                color = MaterialTheme.colorScheme.outlineVariant
                            )
                        }
                    }

                    itemsIndexed(filteredOpenOrders, key = { _, o -> "ord_${o.clientOrderId}" }) { index, order ->
                        OpenOrderFlatRow(
                            order = order,
                            onCancel = { sym, cid -> viewModel.cancelOrder(sym, cid) }
                        )
                        if (index < filteredOpenOrders.lastIndex) {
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
                item(key = "binance_evolution_tab") {
                    val evolutionInitialEquity = vaultState.maxAllocatedCapitalUsd.takeIf { it > 0.0 } ?: totalEquity
                    val evolutionCurrentEquity = (evolutionInitialEquity + realizedPnl + unrealizedPnl).coerceAtLeast(0.0)
                    SimBotEvolutionTabContent(
                        report = report,
                        currentEquity = evolutionCurrentEquity,
                        initialEquity = evolutionInitialEquity,
                        displayCurrency = displayCurrency
                    )
                }
            }

            else -> {
                if (historyTrades.isEmpty()) {
                    item(key = "binance_history_empty") {
                        EmptyHintRow(text = stringResource(R.string.simbot_empty_ledger))
                    }
                } else {
                    itemsIndexed(historyTrades, key = { _, t -> "bin_hist_${t.id}" }) { index, trade ->
                        SimOrderHistoryRow(
                            trade = trade,
                            coinImageUrl = trade.coinImageUrl.ifBlank { coinImagesById[trade.coinId].orEmpty() },
                            coinAvatar = coinAvatar,
                            displayCurrency = displayCurrency,
                            quoteSymbol = activeQuoteSymbol,
                            terminalEvent = terminalEventByTradeId[trade.id],
                            onClick = { onLiveCoinPairClick(trade.coinId, activeQuoteSymbol) }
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

    val isControlOpen = showControlSheet || showLocalControlSheet
    LaunchedEffect(isControlOpen) {
        if (isControlOpen) {
            viewModel.loadPopularCoins()
        } else {
            viewModel.resetCoinSearch()
        }
    }

    if (isControlOpen) {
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
            onSelectQuoteAsset = viewModel::updateQuoteAsset,
            coinAvatar = coinAvatar,
            onReconcileNow = viewModel::reconcileNow,
            onToggleActive = viewModel::toggleLiveEntries,
            onUpdateMaxCapital = viewModel::updateMaxCapital,
            onEmergencyCloseAll = { viewModel.emergencyCloseAll() },
            onRevokeVault = { viewModel.revokeVault(onRevoked = onVaultRevoked) },
            onDismiss = {
                showLocalControlSheet = false
                onDismissControlSheet()
            }
        )
    }
}

@Composable
private fun BinanceAccountSummaryHeader(
    vaultState: BinanceVaultState,
    healthStatus: BinanceHealthStatus,
    totalEquity: Double,
    freeUsdt: Double,
    lockedUsdt: Double,
    realizedPnl: Double,
    unrealizedPnl: Double,
    displayCurrency: SimDisplayCurrency,
    onOpenSettings: () -> Unit
) {
    val displayedBalance = formatUsd(totalEquity, displayCurrency)
    val balanceFontSize = when {
        displayedBalance.length >= 18 -> 28.sp
        displayedBalance.length >= 15 -> 31.sp
        displayedBalance.length >= 12 -> 34.sp
        else -> 36.sp
    }

    val (statusColor, statusLabel) = when (healthStatus) {
        is BinanceHealthStatus.Online -> if (vaultState.isLiveBotActive) {
            MaterialTheme.colorScheme.scrim to stringResource(R.string.binance_online_label)
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant to stringResource(R.string.binance_paused_label)
        }
        is BinanceHealthStatus.Reconnecting ->
            MaterialTheme.colorScheme.inversePrimary to stringResource(R.string.binance_reconnecting_label, healthStatus.attempt)
        is BinanceHealthStatus.RateLimited ->
            MaterialTheme.colorScheme.inversePrimary to stringResource(R.string.binance_rate_limited_label, healthStatus.retryAfterSeconds)
        is BinanceHealthStatus.Desynced ->
            MaterialTheme.colorScheme.error to stringResource(R.string.binance_desynced_label)
        is BinanceHealthStatus.KeyInvalid ->
            MaterialTheme.colorScheme.error to stringResource(R.string.binance_key_invalid_label)
        is BinanceHealthStatus.EmergencyCloseTriggered ->
            MaterialTheme.colorScheme.error to healthStatus.reason
        BinanceHealthStatus.Disconnected ->
            MaterialTheme.colorScheme.onSurfaceVariant to stringResource(R.string.binance_paused_label)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("binance_summary_header")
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
                    SimBadgePill(
                        text = "${stringResource(R.string.binance_badge_spot_long)} · ${vaultState.resolvedQuoteAsset.symbol}"
                    )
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
                        text = statusLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = statusColor
                    )
                    val monitoredSymbols = remember(vaultState.trackedCoins) {
                        vaultState.trackedCoins.joinToString(", ") { coin ->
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
                        modifier = Modifier.testTag("binance_monitored_coins_label")
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    BinanceMetricInlineRow(
                        label = stringResource(R.string.simbot_kpi_cash),
                        value = formatUsd(freeUsdt, displayCurrency)
                    )
                    BinanceMetricInlineRow(
                        label = stringResource(R.string.simbot_kpi_margin),
                        value = formatUsd(lockedUsdt, displayCurrency)
                    )
                    BinanceMetricInlineRow(
                        label = stringResource(R.string.simbot_kpi_realized),
                        value = formatSignedUsd(realizedPnl, displayCurrency),
                        valueColor = if (realizedPnl >= 0.0) {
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
                .testTag("binance_profile_pill"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(
                        if (vaultState.isLiveBotActive) {
                            MaterialTheme.colorScheme.scrim
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
            )
            Text(
                text = vaultState.profile.displayLabel(),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.surface
            )
        }
    }
}

@Composable
private fun BinanceMetricInlineRow(
    label: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.surface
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

@Composable
private fun BinanceAllocationSection(
    freeUsdt: Double,
    lockedUsdt: Double,
    ordersValue: Double,
    quoteSymbol: String,
    openPositions: List<SimulatedTrade>,
    livePricesByCoin: Map<String, Double>,
    totalEquity: Double,
    selectedSliceId: String?,
    onSelectSlice: (String?) -> Unit,
    displayCurrency: SimDisplayCurrency
) {
    val palette = portfolioChartPalette()
    val ordersSliceColor = MaterialTheme.colorScheme.inversePrimary
    val cashLabel = stringResource(R.string.simbot_allocation_cash_label)
    val cashSymbol = quoteSymbol.ifBlank { stringResource(R.string.simbot_allocation_cash_symbol) }
    val ordersLabel = stringResource(R.string.simbot_allocation_orders_label)
    val ordersSymbol = stringResource(R.string.simbot_allocation_orders_symbol)

    val slices = remember(
        freeUsdt,
        lockedUsdt,
        ordersValue,
        openPositions,
        livePricesByCoin,
        totalEquity,
        palette,
        ordersSliceColor,
        cashLabel,
        cashSymbol,
        ordersLabel,
        ordersSymbol,
        displayCurrency
    ) {
        if (palette.isEmpty()) return@remember emptyList<AllocationSlice>()
        val safeTotal = totalEquity.coerceAtLeast(0.01)
        val built = mutableListOf<AllocationSlice>()

        val grouped = openPositions
            .groupBy { it.coinId }
            .map { (coinId, trades) ->
                val sample = trades.first()
                val notional = trades.sumOf { trade ->
                    val currentPrice = livePricesByCoin[trade.coinId.trim().lowercase(Locale.US)]
                        ?: livePricesByCoin[trade.coinId]
                        ?: trade.lastObservedPrice
                    (trade.remainingQuantity * currentPrice).coerceAtLeast(0.0)
                }
                Triple(coinId, sample, notional)
            }
            .filter { it.third > 0.0 }
            .sortedByDescending { it.third }

        val assetSum = grouped.sumOf { it.third }
        val nonExchangeOrders = (ordersValue - lockedUsdt).coerceAtLeast(0.0)
        val cashSliceValue = (freeUsdt - nonExchangeOrders).coerceAtLeast(0.0)
        val denominator = (assetSum + ordersValue + cashSliceValue).coerceAtLeast(safeTotal)

        grouped.take(5).forEachIndexed { idx, (coinId, sample, value) ->
            val pct = (value / denominator) * 100.0
            built += AllocationSlice(
                id = coinId,
                symbol = sample.coinSymbol.uppercase(Locale.US),
                label = sample.coinName.ifBlank { sample.coinSymbol.uppercase(Locale.US) },
                valueText = formatUsd(value, displayCurrency),
                percentage = pct.toFloat(),
                percentageText = String.format(Locale.US, "%.1f%%", pct),
                color = palette[idx % palette.size],
                rawValue = displayCurrency.convertFromUsd(value)
            )
        }

        if (ordersValue > 0.01) {
            val pct = (ordersValue / denominator) * 100.0
            built += AllocationSlice(
                id = BINANCE_ORDERS_SLICE_ID,
                symbol = ordersSymbol,
                label = ordersLabel,
                valueText = formatUsd(ordersValue, displayCurrency),
                percentage = pct.toFloat(),
                percentageText = String.format(Locale.US, "%.1f%%", pct),
                color = ordersSliceColor,
                rawValue = displayCurrency.convertFromUsd(ordersValue)
            )
        }

        if (cashSliceValue > 0.01 || built.isEmpty()) {
            val pct = if (built.isEmpty() && cashSliceValue <= 0.01) {
                100.0
            } else {
                (cashSliceValue / denominator) * 100.0
            }
            built += AllocationSlice(
                id = BINANCE_CASH_SLICE_ID,
                symbol = cashSymbol,
                label = cashLabel,
                valueText = formatUsd(cashSliceValue, displayCurrency),
                percentage = pct.toFloat(),
                percentageText = String.format(Locale.US, "%.1f%%", pct),
                color = palette.last(),
                rawValue = displayCurrency.convertFromUsd(cashSliceValue)
            )
        }
        built
    }

    if (slices.isEmpty()) return

    val assetCount = remember(openPositions) { openPositions.map { it.coinId }.distinct().size }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = stringResource(R.string.portfolio_allocation_title),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.surface
        )
        AllocationDonutChart(
            slices = slices,
            totalValueText = formatUsd(totalEquity, displayCurrency),
            totalValueRaw = displayCurrency.convertFromUsd(totalEquity),
            assetCountLabel = if (assetCount == 1) {
                stringResource(R.string.portfolio_asset_count_singular)
            } else {
                stringResource(R.string.portfolio_asset_count_plural, assetCount)
            },
            selectedSliceId = selectedSliceId,
            onSelectSlice = onSelectSlice
        )
    }
}

@Composable
private fun OcoFlatRow(
    oco: BinanceOcoResponse,
    onCancel: (symbol: String, orderListId: Long) -> Unit
) {
    val pair = oco.orders.firstOrNull()?.symbol.orEmpty()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = pair,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.surface
            )
            Text(
                text = stringResource(R.string.binance_oco_badge, oco.orderListId),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.inversePrimary
            )
        }
        if (pair.isNotBlank()) {
            TextButton(
                onClick = { onCancel(pair, oco.orderListId) },
                modifier = Modifier
                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    .testTag("binance_cancel_oco_${oco.orderListId}")
            ) {
                Text(
                    text = stringResource(R.string.binance_cancel_order),
                    color = MaterialTheme.colorScheme.error,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun OpenOrderFlatRow(
    order: BinanceOrderResponse,
    onCancel: (symbol: String, clientOrderId: String) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "${order.symbol} · ${order.side} ${order.type}",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.surface
            )
            Text(
                text = "${order.origQty} @ ${order.price}",
                style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        TextButton(
            onClick = { onCancel(order.symbol, order.clientOrderId) },
            modifier = Modifier
                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                .testTag("binance_cancel_order_${order.clientOrderId}")
        ) {
            Text(
                text = stringResource(R.string.binance_cancel_order),
                color = MaterialTheme.colorScheme.error,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun EmptyHintRow(text: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 28.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun BinancePortfolioEmptyState(
    topPadding: Dp,
    onStartIntegration: () -> Unit,
    modifier: Modifier = Modifier
) {
    val composition by rememberLottieComposition(
        LottieCompositionSpec.RawRes(R.raw.binance_empty_integration)
    )
    val watermarkBaseArgb = MaterialTheme.colorScheme.onSurfaceVariant.toArgb()
    val watermarkAccentArgb = MaterialTheme.colorScheme.inversePrimary.toArgb()
    val dynamicProperties = rememberLottieDynamicProperties(
        rememberLottieDynamicProperty(
            property = LottieProperty.COLOR,
            value = watermarkBaseArgb,
            keyPath = arrayOf("**", "BinanceBaseStroke")
        ),
        rememberLottieDynamicProperty(
            property = LottieProperty.STROKE_COLOR,
            value = watermarkBaseArgb,
            keyPath = arrayOf("**", "BinanceBaseStroke")
        ),
        rememberLottieDynamicProperty(
            property = LottieProperty.COLOR,
            value = watermarkBaseArgb,
            keyPath = arrayOf("**", "BinanceBaseFill")
        ),
        rememberLottieDynamicProperty(
            property = LottieProperty.COLOR,
            value = watermarkBaseArgb,
            keyPath = arrayOf("**", "BinanceSoftFill")
        ),
        rememberLottieDynamicProperty(
            property = LottieProperty.COLOR,
            value = watermarkAccentArgb,
            keyPath = arrayOf("**", "BinanceAccentFill")
        ),
        rememberLottieDynamicProperty(
            property = LottieProperty.COLOR,
            value = watermarkAccentArgb,
            keyPath = arrayOf("**", "BinanceAccentStroke")
        ),
        rememberLottieDynamicProperty(
            property = LottieProperty.STROKE_COLOR,
            value = watermarkAccentArgb,
            keyPath = arrayOf("**", "BinanceAccentStroke")
        )
    )
    val emptyContentDescription = stringResource(R.string.binance_empty_animation_cd)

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
            .testTag("binance_empty_watermark"),
        contentAlignment = Alignment.TopCenter
    ) {
        WatermarkEmptyStateContent(
            title = stringResource(R.string.binance_empty_title),
            subtitle = stringResource(R.string.binance_empty_subtitle),
            illustration = {
                LottieAnimation(
                    composition = composition,
                    iterations = LottieConstants.IterateForever,
                    speed = 0.85f,
                    dynamicProperties = dynamicProperties,
                    modifier = Modifier
                        .size(EmptyStateWatermarkSize)
                        .alpha(EMPTY_STATE_WATERMARK_ALPHA)
                        .semantics { contentDescription = emptyContentDescription }
                        .testTag("binance_empty_lottie")
                )
            },
            bottomActions = {
                RippleButton(
                    text = stringResource(R.string.binance_empty_start_cta),
                    size = RippleButtonSize.FILL,
                    variant = RippleButtonVariant.PRIMARY,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("binance_empty_start_button"),
                    onClick = onStartIntegration
                )
            }
        )
    }
}
