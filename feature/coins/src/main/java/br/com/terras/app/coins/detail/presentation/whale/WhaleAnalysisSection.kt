package br.com.terras.app.coins.detail.presentation.whale

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import br.com.terras.app.coins.detail.domain.model.OrderBookMultiplier
import br.com.terras.app.coins.detail.domain.model.OrderBookUiState
import br.com.terras.app.coins.detail.network.TradeTapeFilter
import br.com.terras.app.coins.detail.presentation.AnalysisHelpTopic
import br.com.terras.app.coins.detail.presentation.AnalysisSectionHeader
import br.com.terras.app.coins.detail.presentation.OrderBookSection
import br.com.terras.app.common.onchain.WhaleDirection
import br.com.terras.app.common.onchain.WhaleFlowCalculator
import br.com.terras.app.common.onchain.WhaleTransaction
import br.com.terras.app.common.onchain.WhaleWalletCategory
import br.com.terras.app.common.onchain.WhaleWalletWatchItem
import br.com.terras.app.cryptotrend.core.dsm.R
import br.com.terras.app.dsm.ui.component.SegmentedControl
import br.com.terras.app.dsm.ui.component.SegmentedControlSize
import br.com.terras.app.dsm.ui.component.ShimmerEffect
import br.com.terras.app.dsm.ui.component.TrendColor
import br.com.terras.app.dsm.ui.theme.asMoneyStyle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.terras.app.onchain.model.KnownWhaleRegistry
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale
import kotlin.math.abs

@Composable
fun WhaleAnalysisSection(
    state: WhaleAnalysisUiState,
    onToggleExpand: () -> Unit,
    onRefresh: () -> Unit,
    onSelectTab: (WhaleAnalysisTab) -> Unit,
    onOpenExplorerUrl: (String) -> Unit,
    onOpenAddWallet: () -> Unit,
    onDeleteCustomWallet: (Long) -> Unit,
    onOpenAiAnalysis: () -> Unit,
    onToggleOrderBookPaused: () -> Unit = {},
    onSelectOrderBookRefreshInterval: (OrderBookRefreshInterval) -> Unit = {},
    onToggleTradeTapePaused: () -> Unit = {},
    onSelectTradeFlowRefreshInterval: (OrderBookRefreshInterval) -> Unit = {},
    onSelectTradeTapeFilter: (TradeTapeFilter) -> Unit = {},
    orderBookState: OrderBookUiState = OrderBookUiState.Hidden,
    orderBookStateFlow: StateFlow<OrderBookUiState>? = null,
    onSelectOrderBookMultiplier: (OrderBookMultiplier) -> Unit = {},
    onHelpClick: (AnalysisHelpTopic) -> Unit = {},
    embeddedInTab: Boolean = false,
    modifier: Modifier = Modifier
) {
    if (embeddedInTab) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .testTag("whale_analysis_section"),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            WhaleAnalysisFlatContent(
                state = state,
                orderBookState = orderBookState,
                orderBookStateFlow = orderBookStateFlow,
                onSelectOrderBookMultiplier = onSelectOrderBookMultiplier,
                onRefresh = onRefresh,
                onOpenExplorerUrl = onOpenExplorerUrl,
                onOpenAddWallet = onOpenAddWallet,
                onDeleteCustomWallet = onDeleteCustomWallet,
                onToggleOrderBookPaused = onToggleOrderBookPaused,
                onSelectOrderBookRefreshInterval = onSelectOrderBookRefreshInterval,
                onToggleTradeTapePaused = onToggleTradeTapePaused,
                onSelectTradeFlowRefreshInterval = onSelectTradeFlowRefreshInterval,
                onSelectTradeTapeFilter = onSelectTradeTapeFilter,
                onHelpClick = onHelpClick
            )
        }
        return
    }

    val effectiveOrderBookState = if (orderBookStateFlow != null) {
        orderBookStateFlow.collectAsStateWithLifecycle().value
    } else {
        orderBookState
    }
    val hasOrderBook = effectiveOrderBookState !is OrderBookUiState.Hidden
    val availableTabs = remember(hasOrderBook) {
        if (hasOrderBook) {
            listOf(
                WhaleAnalysisTab.OVERVIEW,
                WhaleAnalysisTab.ORDER_BOOK,
                WhaleAnalysisTab.TRANSACTIONS,
                WhaleAnalysisTab.WATCHLIST
            )
        } else {
            listOf(
                WhaleAnalysisTab.OVERVIEW,
                WhaleAnalysisTab.TRANSACTIONS,
                WhaleAnalysisTab.WATCHLIST
            )
        }
    }
    val effectiveTab = if (state.selectedTab in availableTabs) {
        state.selectedTab
    } else {
        WhaleAnalysisTab.OVERVIEW
    }

    val chevronRotation = animateFloatAsState(
        targetValue = if (state.isExpanded) 180f else 0f,
        animationSpec = tween(durationMillis = 200),
        label = "whaleAnalysisChevron"
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp)
            .testTag("whale_analysis_section")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(10.dp))
                .clickable(role = Role.Button, onClick = onToggleExpand)
                .testTag("whale_analysis_toggle_button"),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_whale_radar_24dp),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.scrim,
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.whale_section_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.surface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!state.isExpanded) {
                        Text(
                            text = stringResource(R.string.whale_section_subtitle_collapsed),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Icon(
                imageVector = Icons.Default.KeyboardArrowDown,
                contentDescription = stringResource(
                    if (state.isExpanded) R.string.whale_section_collapse_cd
                    else R.string.whale_section_expand_cd
                ),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .size(24.dp)
                    .graphicsLayer { rotationZ = chevronRotation.value }
            )
        }

        AnimatedVisibility(
            visible = state.isExpanded,
            enter = expandVertically(animationSpec = tween(220)) + fadeIn(animationSpec = tween(180)),
            exit = shrinkVertically(animationSpec = tween(200)) + fadeOut(animationSpec = tween(150))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, bottom = 4.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                WhaleAnalysisBodyContent(
                    state = state,
                    availableTabs = availableTabs,
                    effectiveTab = effectiveTab,
                    orderBookState = effectiveOrderBookState,
                    onSelectOrderBookMultiplier = onSelectOrderBookMultiplier,
                    onRefresh = onRefresh,
                    onSelectTab = onSelectTab,
                    onOpenExplorerUrl = onOpenExplorerUrl,
                    onOpenAddWallet = onOpenAddWallet,
                    onDeleteCustomWallet = onDeleteCustomWallet,
                    onOpenAiAnalysis = onOpenAiAnalysis,
                    onToggleOrderBookPaused = onToggleOrderBookPaused,
                    onSelectOrderBookRefreshInterval = onSelectOrderBookRefreshInterval,
                    onToggleTradeTapePaused = onToggleTradeTapePaused,
                    onSelectTradeFlowRefreshInterval = onSelectTradeFlowRefreshInterval,
                    onSelectTradeTapeFilter = onSelectTradeTapeFilter,
                    onHelpClick = onHelpClick,
                    showNetworkStrip = true
                )
            }
        }
    }
}

@Composable
private fun WhaleAnalysisFlatContent(
    state: WhaleAnalysisUiState,
    orderBookState: OrderBookUiState,
    orderBookStateFlow: StateFlow<OrderBookUiState>?,
    onSelectOrderBookMultiplier: (OrderBookMultiplier) -> Unit,
    onRefresh: () -> Unit,
    onOpenExplorerUrl: (String) -> Unit,
    onOpenAddWallet: () -> Unit,
    onDeleteCustomWallet: (Long) -> Unit,
    onToggleOrderBookPaused: () -> Unit,
    onSelectOrderBookRefreshInterval: (OrderBookRefreshInterval) -> Unit,
    onToggleTradeTapePaused: () -> Unit,
    onSelectTradeFlowRefreshInterval: (OrderBookRefreshInterval) -> Unit,
    onSelectTradeTapeFilter: (TradeTapeFilter) -> Unit,
    onHelpClick: (AnalysisHelpTopic) -> Unit
) {
    val isInitialOnChainLoading = state.isLoading && !state.hasLoadedOnce

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (isInitialOnChainLoading) {
            WhaleAnalysisSkeleton(
                showTabsPlaceholder = false,
                showTransactionsPreview = false
            )
        } else {
            if (state.failedNetworks.isNotEmpty()) {
                WhaleInlineNotice(
                    text = stringResource(
                        R.string.whale_partial_failure_banner,
                        state.failedNetworks.joinToString(", ") { it.displayName }
                    )
                )
            } else if (!state.errorMessage.isNullOrBlank()) {
                WhaleInlineNotice(
                    text = stringResource(R.string.whale_error_generic),
                    onRetry = onRefresh
                )
            }

            WhaleExchangeFlowSection(
                flow = state.exchangeFlow,
                transactions = state.transactions,
                usdToLocalRate = state.usdToLocalRate,
                vsCurrency = state.vsCurrency,
                onHelpClick = onHelpClick
            )
        }

        HorizontalDivider(
            thickness = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant
        )

        OrderBookLiveSlot(
            fallbackState = orderBookState,
            orderBookStateFlow = orderBookStateFlow,
            onSelectOrderBookMultiplier = onSelectOrderBookMultiplier,
            onHelpClick = onHelpClick
        )

        WhaleOrderBookDepthSection(
            walls = state.orderBookWalls,
            isLoading = state.isOrderBookWallsLoading,
            isUnavailable = state.isOrderBookUnavailable,
            isPaused = state.isOrderBookPaused,
            selectedRefreshInterval = state.orderBookRefreshInterval,
            onSelectRefreshInterval = onSelectOrderBookRefreshInterval,
            onTogglePaused = onToggleOrderBookPaused,
            onHelpClick = onHelpClick
        )

        if (!state.tradeFlow.isUnavailable) {
            HorizontalDivider(
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant
            )

            WhaleMarketTradesSection(
                tradeFlow = state.tradeFlow,
                isPaused = state.isTradeTapePaused,
                selectedRefreshInterval = state.tradeFlowRefreshInterval,
                onSelectRefreshInterval = onSelectTradeFlowRefreshInterval,
                onTogglePaused = onToggleTradeTapePaused,
                onHelpClick = onHelpClick
            )
        }

        HorizontalDivider(
            thickness = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant
        )

        if (isInitialOnChainLoading) {
            WhaleTransactionsPreviewSkeleton()
        } else {
            WhaleTransactionsInlineSection(
                state = state,
                onOpenExplorerUrl = onOpenExplorerUrl,
                onHelpClick = onHelpClick
            )

            HorizontalDivider(
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant
            )

            WhaleWatchlistInlineSection(
                coinId = state.coinId,
                items = state.watchlistItems,
                coinSymbol = state.coinSymbol,
                usdToLocalRate = state.usdToLocalRate,
                vsCurrency = state.vsCurrency,
                onOpenAddWallet = onOpenAddWallet,
                onDeleteCustomWallet = onDeleteCustomWallet,
                onOpenExplorerUrl = onOpenExplorerUrl,
                onHelpClick = onHelpClick
            )
        }
    }
}

@Composable
private fun OrderBookLiveSlot(
    fallbackState: OrderBookUiState,
    orderBookStateFlow: StateFlow<OrderBookUiState>?,
    onSelectOrderBookMultiplier: (OrderBookMultiplier) -> Unit,
    onHelpClick: (AnalysisHelpTopic) -> Unit
) {
    val liveOrderBookState = if (orderBookStateFlow != null) {
        orderBookStateFlow.collectAsStateWithLifecycle().value
    } else {
        fallbackState
    }
    val orderBookPairSymbol = when (liveOrderBookState) {
        is OrderBookUiState.Hidden -> null
        is OrderBookUiState.Collapsed -> liveOrderBookState.pairSymbol
        is OrderBookUiState.Loading -> liveOrderBookState.pairSymbol
        is OrderBookUiState.Visible -> liveOrderBookState.snapshot.pairSymbol
    }
    if (orderBookPairSymbol != null) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AnalysisSectionHeader(
                    title = stringResource(R.string.detail_order_book_title, orderBookPairSymbol),
                    helpTopic = AnalysisHelpTopic.ORDER_BOOK,
                    onHelpClick = onHelpClick,
                    iconRes = R.drawable.ic_bar_chart_24dp
                )

                OrderBookSection(
                    state = liveOrderBookState,
                    onToggleExpand = {},
                    onSelectMultiplier = onSelectOrderBookMultiplier,
                    embeddedInTab = true,
                    showPressureBar = false,
                    onHelpClick = onHelpClick
                )
            }

            HorizontalDivider(
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant
            )
        }
    }
}

@Composable
private fun WhaleTransactionsInlineSection(
    state: WhaleAnalysisUiState,
    onOpenExplorerUrl: (String) -> Unit,
    onHelpClick: (AnalysisHelpTopic) -> Unit
) {
    var showAll by rememberSaveable(state.coinId) { mutableStateOf(false) }
    val previewLimit = 5
    val visibleTransactions = if (showAll || state.transactions.size <= previewLimit) {
        state.transactions
    } else {
        state.transactions.take(previewLimit)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("whale_transactions_list"),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        AnalysisSectionHeader(
            title = stringResource(R.string.whale_tab_transactions),
            helpTopic = AnalysisHelpTopic.WHALE_TRANSACTIONS,
            onHelpClick = onHelpClick,
            iconRes = R.drawable.ic_swap_vert_24dp,
            trailing = if (state.transactions.isNotEmpty()) {
                {
                    Text(
                        text = state.transactions.size.toString(),
                        style = MaterialTheme.typography.labelMedium.merge(
                            TextStyle(fontFeatureSettings = "tnum")
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                null
            }
        )

        when {
            state.supportedNetworks.isEmpty() -> {
                WhaleEmptyInline(text = stringResource(R.string.whale_tx_empty_unsupported))
            }
            state.transactions.isEmpty() -> {
                WhaleEmptyInline(text = stringResource(R.string.whale_tx_empty_filtered))
            }
            else -> {
                visibleTransactions.forEachIndexed { index, tx ->
                    WhaleTransactionRow(
                        transaction = tx,
                        usdToLocalRate = state.usdToLocalRate,
                        vsCurrency = state.vsCurrency,
                        onClick = { onOpenExplorerUrl(tx.explorerUrl) }
                    )
                    if (index != visibleTransactions.lastIndex) {
                        HorizontalDivider(
                            thickness = 1.dp,
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                    }
                }
                if (state.transactions.size > previewLimit) {
                    TextButton(
                        onClick = { showAll = !showAll },
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .heightIn(min = 48.dp)
                            .testTag("whale_tx_show_all_button")
                    ) {
                        Text(
                            text = if (showAll) {
                                stringResource(R.string.detail_tickers_show_less)
                            } else {
                                stringResource(R.string.detail_tickers_show_all, state.transactions.size)
                            },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.scrim
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WhaleWatchlistInlineSection(
    coinId: String,
    items: List<WhaleWalletWatchItem>,
    coinSymbol: String,
    usdToLocalRate: Double = 1.0,
    vsCurrency: String = "usd",
    onOpenAddWallet: () -> Unit,
    onDeleteCustomWallet: (Long) -> Unit,
    onOpenExplorerUrl: (String) -> Unit,
    onHelpClick: (AnalysisHelpTopic) -> Unit
) {
    var showAll by rememberSaveable(coinId) { mutableStateOf(false) }
    val previewLimit = 4
    val visibleItems = if (showAll || items.size <= previewLimit) {
        items
    } else {
        items.take(previewLimit)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("whale_watchlist_tab"),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        AnalysisSectionHeader(
            title = if (items.isNotEmpty()) {
                "${stringResource(R.string.whale_tab_wallets)} (${items.size})"
            } else {
                stringResource(R.string.whale_tab_wallets)
            },
            helpTopic = AnalysisHelpTopic.WHALE_WALLETS,
            onHelpClick = onHelpClick,
            iconRes = R.drawable.ic_portfolio_24dp,
            trailing = {
                Row(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(role = Role.Button, onClick = onOpenAddWallet)
                        .padding(horizontal = 6.dp)
                        .testTag("whale_add_wallet_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.scrim,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = stringResource(R.string.whale_watchlist_add_button),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.scrim
                    )
                }
            }
        )

        if (items.isEmpty()) {
            WhaleEmptyInline(text = stringResource(R.string.whale_watchlist_empty))
        } else {
            visibleItems.forEachIndexed { index, item ->
                WhaleWatchlistRow(
                    item = item,
                    coinSymbol = coinSymbol,
                    usdToLocalRate = usdToLocalRate,
                    vsCurrency = vsCurrency,
                    onClick = { onOpenExplorerUrl(item.explorerUrl) },
                    onDelete = if (!item.isPredefined && item.id != null) {
                        { onDeleteCustomWallet(item.id!!) }
                    } else {
                        null
                    }
                )
                if (index != visibleItems.lastIndex) {
                    HorizontalDivider(
                        thickness = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                }
            }
            if (items.size > previewLimit) {
                TextButton(
                    onClick = { showAll = !showAll },
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .heightIn(min = 48.dp)
                        .testTag("whale_watchlist_show_all_button")
                ) {
                    Text(
                        text = if (showAll) {
                            stringResource(R.string.detail_tickers_show_less)
                        } else {
                            stringResource(R.string.detail_tickers_show_all, items.size)
                        },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.scrim
                    )
                }
            }
        }
    }
}

@Composable
private fun WhaleAnalysisBodyContent(
    state: WhaleAnalysisUiState,
    availableTabs: List<WhaleAnalysisTab>,
    effectiveTab: WhaleAnalysisTab,
    orderBookState: OrderBookUiState,
    onSelectOrderBookMultiplier: (OrderBookMultiplier) -> Unit,
    onRefresh: () -> Unit,
    onSelectTab: (WhaleAnalysisTab) -> Unit,
    onOpenExplorerUrl: (String) -> Unit,
    onOpenAddWallet: () -> Unit,
    onDeleteCustomWallet: (Long) -> Unit,
    onOpenAiAnalysis: () -> Unit,
    onToggleOrderBookPaused: () -> Unit,
    onSelectOrderBookRefreshInterval: (OrderBookRefreshInterval) -> Unit,
    onToggleTradeTapePaused: () -> Unit,
    onSelectTradeFlowRefreshInterval: (OrderBookRefreshInterval) -> Unit,
    onSelectTradeTapeFilter: (TradeTapeFilter) -> Unit,
    onHelpClick: (AnalysisHelpTopic) -> Unit,
    showNetworkStrip: Boolean
) {
    val tabLabels = availableTabs.map { tab ->
        when (tab) {
            WhaleAnalysisTab.OVERVIEW -> stringResource(R.string.whale_tab_flow)
            WhaleAnalysisTab.ORDER_BOOK -> stringResource(R.string.whale_tab_order_book)
            WhaleAnalysisTab.TRANSACTIONS -> stringResource(R.string.whale_tab_whales)
            WhaleAnalysisTab.WATCHLIST -> stringResource(R.string.whale_tab_wallets)
        }
    }
    val selectedIndex = availableTabs.indexOf(effectiveTab).coerceAtLeast(0)

    SegmentedControl(
        items = tabLabels,
        defaultSelectedItemIndex = selectedIndex,
        size = SegmentedControlSize.MEDIUM,
        equalWidth = true,
        itemSpacing = 4.dp,
        chipHorizontalPadding = 6.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("whale_tabs_segmented"),
        onItemSelection = { index ->
            availableTabs.getOrNull(index)?.let(onSelectTab)
        }
    )

    if (effectiveTab == WhaleAnalysisTab.ORDER_BOOK) {
        OrderBookSection(
            state = orderBookState,
            onToggleExpand = {},
            onSelectMultiplier = onSelectOrderBookMultiplier,
            embeddedInTab = true
        )
        return
    }

    if (state.isLoading && !state.hasLoadedOnce) {
        WhaleAnalysisSkeleton()
        return
    }

    if (showNetworkStrip && (state.supportedNetworks.isNotEmpty() || state.fromCache)) {
        WhaleNetworkMetaStrip(
            networkLabels = state.supportedNetworks.map { it.displayName },
            fromCache = state.fromCache
        )
    }

    if (state.failedNetworks.isNotEmpty()) {
        WhaleInlineNotice(
            text = stringResource(
                R.string.whale_partial_failure_banner,
                state.failedNetworks.joinToString(", ") { it.displayName }
            )
        )
    } else if (!state.errorMessage.isNullOrBlank()) {
        WhaleInlineNotice(
            text = stringResource(R.string.whale_error_generic),
            onRetry = onRefresh
        )
    }

    when (effectiveTab) {
        WhaleAnalysisTab.OVERVIEW -> WhaleOverviewTab(
            state = state,
            onOpenAiAnalysis = onOpenAiAnalysis,
            onToggleOrderBookPaused = onToggleOrderBookPaused,
            onSelectOrderBookRefreshInterval = onSelectOrderBookRefreshInterval,
            onToggleTradeTapePaused = onToggleTradeTapePaused,
            onSelectTradeFlowRefreshInterval = onSelectTradeFlowRefreshInterval,
            onSelectTradeTapeFilter = onSelectTradeTapeFilter,
            onHelpClick = onHelpClick
        )
        WhaleAnalysisTab.ORDER_BOOK -> Unit
        WhaleAnalysisTab.TRANSACTIONS -> WhaleTransactionsTab(
            state = state,
            onOpenExplorerUrl = onOpenExplorerUrl
        )
        WhaleAnalysisTab.WATCHLIST -> WhaleWatchlistTab(
            items = state.watchlistItems,
            coinSymbol = state.coinSymbol,
            usdToLocalRate = state.usdToLocalRate,
            vsCurrency = state.vsCurrency,
            onOpenAddWallet = onOpenAddWallet,
            onDeleteCustomWallet = onDeleteCustomWallet,
            onOpenExplorerUrl = onOpenExplorerUrl
        )
    }
}

@Composable
private fun WhaleNetworkMetaStrip(
    networkLabels: List<String>,
    fromCache: Boolean
) {
    val combined = buildList {
        addAll(networkLabels)
        if (fromCache) add(stringResource(R.string.whale_cache_badge))
    }.joinToString(" · ")

    if (combined.isNotBlank()) {
        Text(
            text = combined,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun WhaleInlineNotice(
    text: String,
    onRetry: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = Icons.Default.Warning,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        if (onRetry != null) {
            TextButton(
                onClick = onRetry,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(
                    text = stringResource(R.string.action_retry),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.scrim
                )
            }
        }
    }
}

@Composable
private fun WhaleOverviewTab(
    state: WhaleAnalysisUiState,
    onOpenAiAnalysis: () -> Unit,
    onToggleOrderBookPaused: () -> Unit,
    onSelectOrderBookRefreshInterval: (OrderBookRefreshInterval) -> Unit,
    onToggleTradeTapePaused: () -> Unit,
    onSelectTradeFlowRefreshInterval: (OrderBookRefreshInterval) -> Unit,
    onSelectTradeTapeFilter: (TradeTapeFilter) -> Unit,
    onHelpClick: (AnalysisHelpTopic) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        WhaleExchangeFlowSection(
            flow = state.exchangeFlow,
            transactions = state.transactions,
            usdToLocalRate = state.usdToLocalRate,
            vsCurrency = state.vsCurrency,
            onHelpClick = onHelpClick
        )

        HorizontalDivider(
            thickness = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant
        )

        WhaleOrderBookDepthSection(
            walls = state.orderBookWalls,
            isLoading = state.isOrderBookWallsLoading,
            isUnavailable = state.isOrderBookUnavailable,
            isPaused = state.isOrderBookPaused,
            selectedRefreshInterval = state.orderBookRefreshInterval,
            onSelectRefreshInterval = onSelectOrderBookRefreshInterval,
            onTogglePaused = onToggleOrderBookPaused,
            onHelpClick = onHelpClick
        )

        if (!state.tradeFlow.isUnavailable) {
            HorizontalDivider(
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant
            )

            WhaleMarketTradesSection(
                tradeFlow = state.tradeFlow,
                isPaused = state.isTradeTapePaused,
                selectedRefreshInterval = state.tradeFlowRefreshInterval,
                onSelectRefreshInterval = onSelectTradeFlowRefreshInterval,
                onTogglePaused = onToggleTradeTapePaused,
                onHelpClick = onHelpClick
            )
        }
    }
}

@Composable
private fun WhaleTransactionsTab(
    state: WhaleAnalysisUiState,
    onOpenExplorerUrl: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("whale_transactions_list")
    ) {
        when {
            state.supportedNetworks.isEmpty() -> {
                WhaleEmptyInline(text = stringResource(R.string.whale_tx_empty_unsupported))
            }
            state.transactions.isEmpty() -> {
                WhaleEmptyInline(text = stringResource(R.string.whale_tx_empty_filtered))
            }
            else -> {
                state.transactions.forEachIndexed { index, tx ->
                    WhaleTransactionRow(
                        transaction = tx,
                        usdToLocalRate = state.usdToLocalRate,
                        vsCurrency = state.vsCurrency,
                        onClick = { onOpenExplorerUrl(tx.explorerUrl) }
                    )
                    if (index != state.transactions.lastIndex) {
                        HorizontalDivider(
                            thickness = 1.dp,
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WhaleTransactionRow(
    transaction: WhaleTransaction,
    usdToLocalRate: Double = 1.0,
    vsCurrency: String = "usd",
    onClick: () -> Unit
) {
    val (dirLabelRes, dirColor, dirPrefix) = when (transaction.direction) {
        WhaleDirection.EXCHANGE_INFLOW -> Triple(R.string.whale_direction_inflow, TrendColor.DOWN.textColor, "▼")
        WhaleDirection.EXCHANGE_OUTFLOW -> Triple(R.string.whale_direction_outflow, TrendColor.UP.textColor, "▲")
        WhaleDirection.WHALE_TO_WHALE -> Triple(R.string.whale_direction_whale_to_whale, MaterialTheme.colorScheme.scrim, "⇄")
        WhaleDirection.UNKNOWN -> Triple(R.string.whale_direction_unknown, MaterialTheme.colorScheme.onSurfaceVariant, "•")
    }
    val fromText = remember(transaction.fromAddress, transaction.fromLabel) {
        KnownWhaleRegistry.displayAddressOrLabel(transaction.fromAddress, transaction.fromLabel)
    }
    val toText = remember(transaction.toAddress, transaction.toLabel) {
        KnownWhaleRegistry.displayAddressOrLabel(transaction.toAddress, transaction.toLabel)
    }
    val relativeTime = transaction.timestampMillis?.let { formatWhaleRelativeTime(it) }
        ?: stringResource(R.string.whale_tx_pending)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(6.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 10.dp)
            .testTag("whale_tx_item_${transaction.txHash.take(8)}"),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = "$dirPrefix ${stringResource(dirLabelRes)}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = dirColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "· ${transaction.network.displayName}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = relativeTime,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Icon(
                    painter = painterResource(id = R.drawable.ic_open_in_new_24dp),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(13.dp)
                )
            }
        }

        val formattedAmount = remember(transaction.amountUsd, usdToLocalRate, vsCurrency) {
            WhaleFlowCalculator.formatCompactCurrency(
                amount = transaction.amountUsd,
                usdToLocalRate = usdToLocalRate,
                vsCurrency = vsCurrency
            )
        }
        val formattedQuantity = remember(transaction.quantity, transaction.coinSymbol) {
            "${formatWhaleQuantity(transaction.quantity)} ${transaction.coinSymbol}"
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            Text(
                text = formattedAmount,
                style = MaterialTheme.typography.bodyMedium.asMoneyStyle(),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.surface
            )
            Text(
                text = formattedQuantity,
                style = MaterialTheme.typography.labelMedium.merge(
                    TextStyle(fontFeatureSettings = "tnum")
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Text(
            text = "$fromText → $toText",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun WhaleWatchlistTab(
    items: List<WhaleWalletWatchItem>,
    coinSymbol: String,
    usdToLocalRate: Double = 1.0,
    vsCurrency: String = "usd",
    onOpenAddWallet: () -> Unit,
    onDeleteCustomWallet: (Long) -> Unit,
    onOpenExplorerUrl: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("whale_watchlist_tab")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(8.dp))
                .clickable(role = Role.Button, onClick = onOpenAddWallet)
                .padding(vertical = 8.dp)
                .testTag("whale_add_wallet_button"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Add,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.scrim,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = stringResource(R.string.whale_watchlist_add_button),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.scrim
            )
        }

        HorizontalDivider(
            thickness = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant
        )

        if (items.isEmpty()) {
            WhaleEmptyInline(text = stringResource(R.string.whale_watchlist_empty))
        } else {
            items.forEachIndexed { index, item ->
                WhaleWatchlistRow(
                    item = item,
                    coinSymbol = coinSymbol,
                    usdToLocalRate = usdToLocalRate,
                    vsCurrency = vsCurrency,
                    onClick = { onOpenExplorerUrl(item.explorerUrl) },
                    onDelete = if (!item.isPredefined && item.id != null) {
                        { onDeleteCustomWallet(item.id!!) }
                    } else {
                        null
                    }
                )
                if (index != items.lastIndex) {
                    HorizontalDivider(
                        thickness = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun WhaleWatchlistRow(
    item: WhaleWalletWatchItem,
    coinSymbol: String,
    usdToLocalRate: Double = 1.0,
    vsCurrency: String = "usd",
    onClick: () -> Unit,
    onDelete: (() -> Unit)?
) {
    val categoryLabel = when (item.category) {
        WhaleWalletCategory.EXCHANGE -> stringResource(R.string.whale_watchlist_category_exchange)
        WhaleWalletCategory.TREASURY -> stringResource(R.string.whale_watchlist_category_treasury)
        WhaleWalletCategory.CUSTOM -> stringResource(R.string.whale_watchlist_category_custom)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(6.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 10.dp)
            .testTag("whale_watchlist_item_${item.maskedAddress}"),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.scrim)
                )
                Text(
                    text = item.label,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.surface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Text(
                    text = categoryLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.scrim
                )
            }
            Text(
                text = "${item.network.displayName} · ${item.maskedAddress}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val balanceUnavailableLabel = stringResource(R.string.whale_watchlist_balance_unavailable)
            val balanceText = remember(
                item.assetBalance,
                item.assetBalanceUsd,
                coinSymbol,
                usdToLocalRate,
                vsCurrency,
                balanceUnavailableLabel
            ) {
                if (item.assetBalance != null && item.assetBalanceUsd != null) {
                    val formattedBalance = WhaleFlowCalculator.formatCompactCurrency(
                        amount = item.assetBalanceUsd!!,
                        usdToLocalRate = usdToLocalRate,
                        vsCurrency = vsCurrency
                    )
                    "$formattedBalance (${formatWhaleQuantity(item.assetBalance!!)} $coinSymbol)"
                } else if (item.assetBalance != null) {
                    "${formatWhaleQuantity(item.assetBalance!!)} $coinSymbol"
                } else {
                    balanceUnavailableLabel
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = balanceText,
                    style = MaterialTheme.typography.labelMedium.asMoneyStyle(),
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.surface
                )
                item.lastActivityTimestampMillis?.let { lastTs ->
                    Text(
                        text = "· ${formatWhaleRelativeTime(lastTs)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (onDelete != null) {
            IconButton(
                onClick = onDelete,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("whale_delete_wallet_${item.id}")
            ) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = stringResource(R.string.whale_watchlist_delete_cd),
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(19.dp)
                )
            }
        } else {
            Icon(
                painter = painterResource(id = R.drawable.ic_open_in_new_24dp),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(15.dp)
            )
        }
    }
}

@Composable
private fun WhaleEmptyInline(
    text: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (actionLabel != null && onAction != null) {
            TextButton(
                onClick = onAction,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.scrim
                )
            }
        }
    }
}

@Composable
private fun WhaleAnalysisSkeleton(
    showTabsPlaceholder: Boolean = true,
    showTransactionsPreview: Boolean = !showTabsPlaceholder
) {
    val brush = ShimmerEffect()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("whale_analysis_skeleton"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (showTabsPlaceholder) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(36.dp)
                    .clip(CircleShape)
                    .background(brush)
            )
        }
        // Exchange Flow title row (icon + title)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(brush)
            )
            Box(
                modifier = Modifier
                    .width(128.dp)
                    .height(14.dp)
                    .clip(CircleShape)
                    .background(brush)
            )
        }
        // Inflow / Outflow / Netflow summary row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            repeat(3) {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Box(
                        modifier = Modifier
                            .width(56.dp)
                            .height(10.dp)
                            .clip(CircleShape)
                            .background(brush)
                    )
                    Box(
                        modifier = Modifier
                            .width(74.dp)
                            .height(13.dp)
                            .clip(CircleShape)
                            .background(brush)
                    )
                }
            }
        }
        // Ratio bar
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(CircleShape)
                .background(brush)
        )
        // Grouped Outflow/Inflow bar pairs matching WhaleGroupedFlowChart 152dp height
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(152.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            listOf(
                0.76f to 0.42f,
                0.54f to 0.80f,
                0.88f to 0.48f,
                0.62f to 0.56f,
                0.82f to 0.36f,
                0.68f to 0.72f
            ).forEach { (outFrac, inFrac) ->
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(outFrac)
                            .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                            .background(brush)
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(inFrac)
                            .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                            .background(brush)
                    )
                }
            }
        }

        if (showTransactionsPreview) {
            HorizontalDivider(
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant
            )
            WhaleTransactionsPreviewSkeleton(brush = brush)
        }
    }
}

@Composable
private fun WhaleTransactionsPreviewSkeleton(
    brush: androidx.compose.ui.graphics.Brush = ShimmerEffect()
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .width(120.dp)
                .height(14.dp)
                .clip(CircleShape)
                .background(brush)
        )
        repeat(3) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Box(
                        modifier = Modifier
                            .width(136.dp)
                            .height(12.dp)
                            .clip(CircleShape)
                            .background(brush)
                    )
                    Box(
                        modifier = Modifier
                            .width(92.dp)
                            .height(10.dp)
                            .clip(CircleShape)
                            .background(brush)
                    )
                }
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(68.dp)
                            .height(12.dp)
                            .clip(CircleShape)
                            .background(brush)
                    )
                    Box(
                        modifier = Modifier
                            .width(42.dp)
                            .height(10.dp)
                            .clip(CircleShape)
                            .background(brush)
                    )
                }
            }
        }
    }
}

private fun formatWhaleQuantity(quantity: Double): String {
    val safe = abs(if (quantity.isFinite()) quantity else 0.0)
    return when {
        safe >= 1_000_000.0 -> String.format(Locale.US, "%.2fM", safe / 1_000_000.0)
        safe >= 1_000.0 -> String.format(Locale.US, "%.1fK", safe / 1_000.0)
        safe >= 1.0 -> String.format(Locale.US, "%.2f", safe)
        else -> String.format(Locale.US, "%.4f", safe)
    }
}

private fun formatWhaleRelativeTime(timestampMillis: Long): String {
    val deltaSec = ((System.currentTimeMillis() - timestampMillis) / 1000L).coerceAtLeast(0L)
    return when {
        deltaSec < 60L -> "${deltaSec}s"
        deltaSec < 3600L -> "${deltaSec / 60L}m"
        deltaSec < 86_400L -> "${deltaSec / 3600L}h"
        else -> "${deltaSec / 86_400L}d"
    }
}
