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
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.terras.app.coins.detail.domain.model.OrderBookMultiplier
import br.com.terras.app.coins.detail.domain.model.OrderBookUiState
import br.com.terras.app.coins.detail.network.TradeTapeFilter
import br.com.terras.app.coins.detail.presentation.AnalysisHelpTopic
import br.com.terras.app.coins.detail.presentation.AnalysisSectionHeader
import br.com.terras.app.coins.detail.presentation.OrderBookSection
import br.com.terras.app.cryptotrend.core.dsm.R
import br.com.terras.app.dsm.ui.component.SegmentedControl
import br.com.terras.app.dsm.ui.component.SegmentedControlSize
import br.com.terras.app.dsm.ui.component.ShimmerEffect
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale

@Composable
fun WhaleAnalysisSection(
    state: WhaleAnalysisUiState,
    onToggleExpand: () -> Unit,
    onRefresh: () -> Unit,
    onSelectTab: (WhaleAnalysisTab) -> Unit,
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
    fxRate: Double = 1.0,
    priceLocale: Locale = Locale.US,
    vsCurrency: String = "usd",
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
                onToggleOrderBookPaused = onToggleOrderBookPaused,
                onSelectOrderBookRefreshInterval = onSelectOrderBookRefreshInterval,
                onToggleTradeTapePaused = onToggleTradeTapePaused,
                onSelectTradeFlowRefreshInterval = onSelectTradeFlowRefreshInterval,
                onHelpClick = onHelpClick,
                fxRate = fxRate,
                priceLocale = priceLocale,
                vsCurrency = vsCurrency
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
                WhaleAnalysisTab.ORDER_BOOK
            )
        } else {
            listOf(WhaleAnalysisTab.OVERVIEW)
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
                    onToggleOrderBookPaused = onToggleOrderBookPaused,
                    onSelectOrderBookRefreshInterval = onSelectOrderBookRefreshInterval,
                    onToggleTradeTapePaused = onToggleTradeTapePaused,
                    onSelectTradeFlowRefreshInterval = onSelectTradeFlowRefreshInterval,
                    onSelectTradeTapeFilter = onSelectTradeTapeFilter,
                    onHelpClick = onHelpClick,
                    showNetworkStrip = true,
                    fxRate = fxRate,
                    priceLocale = priceLocale,
                    vsCurrency = vsCurrency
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
    onToggleOrderBookPaused: () -> Unit,
    onSelectOrderBookRefreshInterval: (OrderBookRefreshInterval) -> Unit,
    onToggleTradeTapePaused: () -> Unit,
    onSelectTradeFlowRefreshInterval: (OrderBookRefreshInterval) -> Unit,
    onHelpClick: (AnalysisHelpTopic) -> Unit,
    fxRate: Double,
    priceLocale: Locale,
    vsCurrency: String
) {
    val isInitialOnChainLoading = state.isLoading && !state.hasLoadedOnce

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (isInitialOnChainLoading) {
            WhaleAnalysisSkeleton(showTabsPlaceholder = false)
        } else {
            if (state.failedNetworks.isNotEmpty()) {
                WhaleInlineNotice(
                    text = stringResource(
                        R.string.whale_partial_failure_banner,
                        state.failedNetworks.joinToString(", ") { it.displayName }
                    ),
                    onRetry = onRefresh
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
                usdToLocalRate = fxRate,
                vsCurrency = vsCurrency,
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
            onHelpClick = onHelpClick,
            fxRate = fxRate,
            priceLocale = priceLocale,
            vsCurrency = vsCurrency
        )

        WhaleOrderBookDepthSection(
            walls = state.orderBookWalls,
            isLoading = state.isOrderBookWallsLoading,
            isUnavailable = state.isOrderBookUnavailable,
            isPaused = state.isOrderBookPaused,
            selectedRefreshInterval = state.orderBookRefreshInterval,
            onSelectRefreshInterval = onSelectOrderBookRefreshInterval,
            onTogglePaused = onToggleOrderBookPaused,
            onHelpClick = onHelpClick,
            fxRate = fxRate,
            priceLocale = priceLocale,
            vsCurrency = vsCurrency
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
                onHelpClick = onHelpClick,
                fxRate = fxRate,
                vsCurrency = vsCurrency
            )
        }
    }
}

@Composable
private fun OrderBookLiveSlot(
    fallbackState: OrderBookUiState,
    orderBookStateFlow: StateFlow<OrderBookUiState>?,
    onSelectOrderBookMultiplier: (OrderBookMultiplier) -> Unit,
    onHelpClick: (AnalysisHelpTopic) -> Unit,
    fxRate: Double,
    priceLocale: Locale,
    vsCurrency: String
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
                    onHelpClick = onHelpClick,
                    fxRate = fxRate,
                    priceLocale = priceLocale,
                    vsCurrency = vsCurrency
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
private fun WhaleAnalysisBodyContent(
    state: WhaleAnalysisUiState,
    availableTabs: List<WhaleAnalysisTab>,
    effectiveTab: WhaleAnalysisTab,
    orderBookState: OrderBookUiState,
    onSelectOrderBookMultiplier: (OrderBookMultiplier) -> Unit,
    onRefresh: () -> Unit,
    onSelectTab: (WhaleAnalysisTab) -> Unit,
    onToggleOrderBookPaused: () -> Unit,
    onSelectOrderBookRefreshInterval: (OrderBookRefreshInterval) -> Unit,
    onToggleTradeTapePaused: () -> Unit,
    onSelectTradeFlowRefreshInterval: (OrderBookRefreshInterval) -> Unit,
    onSelectTradeTapeFilter: (TradeTapeFilter) -> Unit,
    onHelpClick: (AnalysisHelpTopic) -> Unit,
    showNetworkStrip: Boolean,
    fxRate: Double,
    priceLocale: Locale,
    vsCurrency: String
) {
    if (availableTabs.size > 1) {
        val tabLabels = availableTabs.map { tab ->
            when (tab) {
                WhaleAnalysisTab.OVERVIEW -> stringResource(R.string.whale_tab_flow)
                WhaleAnalysisTab.ORDER_BOOK -> stringResource(R.string.whale_tab_order_book)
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
    }

    if (effectiveTab == WhaleAnalysisTab.ORDER_BOOK) {
        OrderBookSection(
            state = orderBookState,
            onToggleExpand = {},
            onSelectMultiplier = onSelectOrderBookMultiplier,
            embeddedInTab = true,
            fxRate = fxRate,
            priceLocale = priceLocale,
            vsCurrency = vsCurrency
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

    WhaleOverviewTab(
        state = state,
        onToggleOrderBookPaused = onToggleOrderBookPaused,
        onSelectOrderBookRefreshInterval = onSelectOrderBookRefreshInterval,
        onToggleTradeTapePaused = onToggleTradeTapePaused,
        onSelectTradeFlowRefreshInterval = onSelectTradeFlowRefreshInterval,
        onSelectTradeTapeFilter = onSelectTradeTapeFilter,
        onHelpClick = onHelpClick,
        fxRate = fxRate,
        priceLocale = priceLocale,
        vsCurrency = vsCurrency
    )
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
    onToggleOrderBookPaused: () -> Unit,
    onSelectOrderBookRefreshInterval: (OrderBookRefreshInterval) -> Unit,
    onToggleTradeTapePaused: () -> Unit,
    onSelectTradeFlowRefreshInterval: (OrderBookRefreshInterval) -> Unit,
    onSelectTradeTapeFilter: (TradeTapeFilter) -> Unit,
    onHelpClick: (AnalysisHelpTopic) -> Unit,
    fxRate: Double,
    priceLocale: Locale,
    vsCurrency: String
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        WhaleExchangeFlowSection(
            flow = state.exchangeFlow,
            transactions = state.transactions,
            usdToLocalRate = fxRate,
            vsCurrency = vsCurrency,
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
            onHelpClick = onHelpClick,
            fxRate = fxRate,
            priceLocale = priceLocale,
            vsCurrency = vsCurrency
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
                onHelpClick = onHelpClick,
                fxRate = fxRate,
                vsCurrency = vsCurrency
            )
        }
    }
}

@Composable
private fun WhaleAnalysisSkeleton(
    showTabsPlaceholder: Boolean = true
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
    }
}
