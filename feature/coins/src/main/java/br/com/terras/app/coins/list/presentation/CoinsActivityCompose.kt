package br.com.terras.app.coins.list.presentation

import android.annotation.SuppressLint
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.toArgb
import com.airbnb.lottie.LottieProperty
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.LottieConstants
import com.airbnb.lottie.compose.rememberLottieComposition
import com.airbnb.lottie.compose.rememberLottieDynamicProperties
import com.airbnb.lottie.compose.rememberLottieDynamicProperty
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.terras.app.coins.alerts.AlertsHeaderButton
import br.com.terras.app.coins.alerts.PriceAlertsManagerSheet
import br.com.terras.app.coins.alerts.PriceAlertsViewModel
import br.com.terras.app.coins.list.domain.model.CoinVO
import br.com.terras.app.coins.list.presentation.CoinsViewModel.CoinsIntent
import br.com.terras.app.coins.list.presentation.CoinsViewModel.CoinsState.EmptySearch
import br.com.terras.app.coins.list.presentation.CoinsViewModel.CoinsState.Error
import br.com.terras.app.coins.list.presentation.CoinsViewModel.CoinsState.Loading
import br.com.terras.app.coins.list.presentation.CoinsViewModel.CoinsState.Success
import br.com.terras.app.cryptotrend.core.dsm.R
import br.com.terras.app.dsm.ui.annotation.ThemePreviews
import br.com.terras.app.dsm.ui.component.AnimatedSearchClearButton
import br.com.terras.app.dsm.ui.component.AnimatedSearchFab
import br.com.terras.app.dsm.ui.component.CoinListItemShimmerRow
import br.com.terras.app.dsm.ui.component.CoinListItemView
import br.com.terras.app.dsm.ui.component.MarketSortBar
import br.com.terras.app.dsm.ui.component.MarketSortState
import br.com.terras.app.dsm.ui.component.PullToRefreshWrapper
import br.com.terras.app.dsm.ui.component.RippleButton
import br.com.terras.app.dsm.ui.component.StaleCacheBanner
import br.com.terras.app.dsm.ui.component.StickyHeaderView
import br.com.terras.app.dsm.ui.component.TypewriterSearchPlaceholder
import br.com.terras.app.dsm.ui.component.sortWithMarketState
import br.com.terras.app.dsm.ui.theme.DSMTheme
import br.com.terras.app.dsm.ui.theme.LocalActiveQuoteCurrency
import kotlinx.coroutines.flow.distinctUntilChanged

@SuppressLint("UnusedMaterial3ScaffoldPaddingParameter")
@Composable
fun CoinsActivityCompose(
    viewModel: CoinsViewModel = hiltViewModel(),
    alertsViewModel: PriceAlertsViewModel = hiltViewModel(),
    favoritesContent: @Composable () -> Unit = {},
    onOpenPriceAlerts: () -> Unit = {},
    onItemClick: (String) -> Unit
) {
    var selectedTabIndex by rememberSaveable { mutableIntStateOf(0) }
    val activeAlertsCount by alertsViewModel.activeAlertsCount.collectAsStateWithLifecycle()
    var cryptoSortState by remember { mutableStateOf(MarketSortState()) }
    var trendingSortState by remember { mutableStateOf(MarketSortState()) }
    var rwaSortState by remember { mutableStateOf(MarketSortState()) }
    var isCryptoSearchOpen by rememberSaveable { mutableStateOf(false) }
    var isTrendingSearchOpen by rememberSaveable { mutableStateOf(false) }
    var isRwaSearchOpen by rememberSaveable { mutableStateOf(false) }

    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val cryptoLazyListState = rememberLazyListState()
    val trendingLazyListState = rememberLazyListState()
    val rwaLazyListState = rememberLazyListState()
    val globalMarketCollapseState = rememberGlobalMarketCollapseState()
    val globalMarketNestedScroll = rememberGlobalMarketNestedScrollConnection(globalMarketCollapseState)

    val isCurrentSearchOpen = when (selectedTabIndex) {
        1 -> isCryptoSearchOpen
        2 -> isTrendingSearchOpen
        3 -> isRwaSearchOpen
        else -> false
    }

    BackHandler(enabled = isCurrentSearchOpen) {
        when (selectedTabIndex) {
            1 -> {
                isCryptoSearchOpen = false
                keyboardController?.hide()
                viewModel.handleIntent(CoinsIntent.ClearSearch)
            }
            2 -> {
                isTrendingSearchOpen = false
                keyboardController?.hide()
                viewModel.handleIntent(CoinsIntent.ClearTrendingSearch)
            }
            3 -> {
                isRwaSearchOpen = false
                keyboardController?.hide()
                viewModel.handleIntent(CoinsIntent.ClearRwaSearch)
            }
        }
    }

    LaunchedEffect(selectedTabIndex) {
        globalMarketCollapseState.expandSmoothly()
        viewModel.handleIntent(CoinsIntent.LoadGlobalMarketIfNeeded)
        when (selectedTabIndex) {
            1 -> viewModel.handleIntent(CoinsIntent.LoadCoins)
            2 -> viewModel.handleIntent(CoinsIntent.LoadTrendingCoins)
            3 -> viewModel.handleIntent(CoinsIntent.LoadRwas)
        }
    }

    LaunchedEffect(isCurrentSearchOpen, selectedTabIndex) {
        if (selectedTabIndex in 1..3 && isCurrentSearchOpen) {
            focusRequester.requestFocus()
        }
    }

    val favTabLabel = stringResource(R.string.tab_favorites)
    val cryptoTabLabel = stringResource(R.string.tab_crypto)
    val trendingTabLabel = stringResource(R.string.tab_trending)
    val rwaTabLabel = stringResource(R.string.tab_rwa)
    val marketTabs = remember(favTabLabel, cryptoTabLabel, trendingTabLabel, rwaTabLabel) {
        listOf(
            favTabLabel to R.drawable.star_24dp,
            cryptoTabLabel to R.drawable.ic_show_chart_24dp,
            trendingTabLabel to R.drawable.ic_trending_up_24dp,
            rwaTabLabel to R.drawable.ic_rwa_24dp
        )
    }

    Scaffold(
        topBar = {
            StickyHeaderView(
                trailingAction = {
                    AlertsHeaderButton(
                        activeCount = activeAlertsCount,
                        onClick = onOpenPriceAlerts
                    )
                }
            )
        },
        floatingActionButton = {
            AnimatedVisibility(
                visible = selectedTabIndex in 1..3,
                enter = fadeIn(animationSpec = tween(200)) +
                    scaleIn(
                        initialScale = 0.7f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMedium
                        )
                    ),
                exit = fadeOut(animationSpec = tween(150)) +
                    scaleOut(targetScale = 0.7f, animationSpec = tween(150))
            ) {
                AnimatedSearchFab(
                    isSearchOpen = isCurrentSearchOpen,
                    onClick = {
                        when (selectedTabIndex) {
                            1 -> {
                                if (isCryptoSearchOpen) {
                                    isCryptoSearchOpen = false
                                    keyboardController?.hide()
                                    viewModel.handleIntent(CoinsIntent.ClearSearch)
                                } else {
                                    isCryptoSearchOpen = true
                                }
                            }
                            2 -> {
                                if (isTrendingSearchOpen) {
                                    isTrendingSearchOpen = false
                                    keyboardController?.hide()
                                    viewModel.handleIntent(CoinsIntent.ClearTrendingSearch)
                                } else {
                                    isTrendingSearchOpen = true
                                }
                            }
                            3 -> {
                                if (isRwaSearchOpen) {
                                    isRwaSearchOpen = false
                                    keyboardController?.hide()
                                    viewModel.handleIntent(CoinsIntent.ClearRwaSearch)
                                } else {
                                    isRwaSearchOpen = true
                                }
                            }
                        }
                    },
                    testTag = "market_search_fab"
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
                .nestedScroll(globalMarketNestedScroll)
        ) {
            GlobalMarketHeaderHost(
                viewModel = viewModel,
                collapseState = globalMarketCollapseState
            )

            MarketTabRow(
                tabs = marketTabs,
                selectedTabIndex = selectedTabIndex,
                onSelectTab = { index ->
                    selectedTabIndex = index
                    if (index == 0) {
                        keyboardController?.hide()
                    }
                }
            )

            val staleSnapshotTimestampMillis by viewModel.staleSnapshotTimestampMillis.collectAsStateWithLifecycle()
            StaleCacheBanner(
                staleTimestampMillis = staleSnapshotTimestampMillis,
                onRetry = {
                    when (selectedTabIndex) {
                        0 -> viewModel.handleIntent(CoinsIntent.LoadGlobalMarket)
                        2 -> viewModel.handleIntent(CoinsIntent.RefreshTrending)
                        3 -> viewModel.handleIntent(CoinsIntent.RefreshRwas)
                        else -> viewModel.handleIntent(CoinsIntent.Refresh)
                    }
                },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            )

            when (selectedTabIndex) {
                0 -> {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) {
                        favoritesContent()
                    }
                }
                1 -> {
                    val coinsListState by viewModel.coins.collectAsStateWithLifecycle()
                    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
                    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
                    val favoriteIds by viewModel.favoriteIds.collectAsStateWithLifecycle()
                    MarketCoinsTabContent(
                        coinsListState = coinsListState,
                        searchQuery = searchQuery,
                        isRefreshing = isRefreshing,
                        isSearchOpen = isCryptoSearchOpen,
                        sortState = cryptoSortState,
                        focusRequester = focusRequester,
                        listState = cryptoLazyListState,
                        pullToRefreshTestTag = "market_pull_to_refresh",
                        onSortClick = { column -> cryptoSortState = cryptoSortState.toggle(column) },
                        onSearchQueryChange = { query ->
                            viewModel.handleIntent(CoinsIntent.SearchQueryChanged(query))
                        },
                        onSearchExecute = {
                            viewModel.handleIntent(CoinsIntent.ExecuteSearch(searchQuery))
                            keyboardController?.hide()
                        },
                        onSearchClearOrClose = {
                            if (searchQuery.isNotEmpty()) {
                                viewModel.handleIntent(CoinsIntent.ClearSearch)
                            } else {
                                isCryptoSearchOpen = false
                                keyboardController?.hide()
                                viewModel.handleIntent(CoinsIntent.ClearSearch)
                            }
                        },
                        onRefresh = { viewModel.handleIntent(CoinsIntent.Refresh) },
                        onRetry = { viewModel.handleIntent(CoinsIntent.LoadCoins) },
                        onLoadMore = { viewModel.handleIntent(CoinsIntent.LoadMoreCoins) },
                        favoriteIds = favoriteIds,
                        onItemClick = onItemClick,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    )
                }
                2 -> {
                    val trendingListState by viewModel.trendingCoins.collectAsStateWithLifecycle()
                    val trendingSearchQuery by viewModel.trendingSearchQuery.collectAsStateWithLifecycle()
                    val isTrendingRefreshing by viewModel.isTrendingRefreshing.collectAsStateWithLifecycle()
                    val favoriteIds by viewModel.favoriteIds.collectAsStateWithLifecycle()
                    MarketCoinsTabContent(
                        coinsListState = trendingListState,
                        searchQuery = trendingSearchQuery,
                        isRefreshing = isTrendingRefreshing,
                        isSearchOpen = isTrendingSearchOpen,
                        sortState = trendingSortState,
                        focusRequester = focusRequester,
                        listState = trendingLazyListState,
                        pullToRefreshTestTag = "trending_pull_to_refresh",
                        onSortClick = { column -> trendingSortState = trendingSortState.toggle(column) },
                        onSearchQueryChange = { query ->
                            viewModel.handleIntent(CoinsIntent.TrendingSearchQueryChanged(query))
                        },
                        onSearchExecute = {
                            viewModel.handleIntent(CoinsIntent.ExecuteTrendingSearch(trendingSearchQuery))
                            keyboardController?.hide()
                        },
                        onSearchClearOrClose = {
                            if (trendingSearchQuery.isNotEmpty()) {
                                viewModel.handleIntent(CoinsIntent.ClearTrendingSearch)
                            } else {
                                isTrendingSearchOpen = false
                                keyboardController?.hide()
                                viewModel.handleIntent(CoinsIntent.ClearTrendingSearch)
                            }
                        },
                        onRefresh = { viewModel.handleIntent(CoinsIntent.RefreshTrending) },
                        onRetry = { viewModel.handleIntent(CoinsIntent.LoadTrendingCoins) },
                        onLoadMore = { viewModel.handleIntent(CoinsIntent.LoadMoreTrendingCoins) },
                        favoriteIds = favoriteIds,
                        quoteCurrency = LocalActiveQuoteCurrency.current,
                        onItemClick = onItemClick,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    )
                }
                else -> {
                    val rwaState by viewModel.rwaAssets.collectAsStateWithLifecycle()
                    val rwaSearchQuery by viewModel.rwaSearchQuery.collectAsStateWithLifecycle()
                    val isRwaRefreshing by viewModel.isRwaRefreshing.collectAsStateWithLifecycle()
                    RwaMarketTabContent(
                        rwaState = rwaState,
                        searchQuery = rwaSearchQuery,
                        isRefreshing = isRwaRefreshing,
                        isSearchOpen = isRwaSearchOpen,
                        sortState = rwaSortState,
                        focusRequester = focusRequester,
                        listState = rwaLazyListState,
                        onSortClick = { column -> rwaSortState = rwaSortState.toggle(column) },
                        onSearchQueryChange = { query ->
                            viewModel.handleIntent(CoinsIntent.RwaSearchQueryChanged(query))
                        },
                        onSearchExecute = {
                            viewModel.handleIntent(CoinsIntent.ExecuteRwaSearch(rwaSearchQuery))
                            keyboardController?.hide()
                        },
                        onSearchClearOrClose = {
                            if (rwaSearchQuery.isNotEmpty()) {
                                viewModel.handleIntent(CoinsIntent.ClearRwaSearch)
                            } else {
                                isRwaSearchOpen = false
                                keyboardController?.hide()
                                viewModel.handleIntent(CoinsIntent.ClearRwaSearch)
                            }
                        },
                        onRefresh = { viewModel.handleIntent(CoinsIntent.RefreshRwas) },
                        onRetry = { viewModel.handleIntent(CoinsIntent.LoadRwas) },
                        onLoadMore = { viewModel.handleIntent(CoinsIntent.LoadMoreRwas) },
                        onRwaClick = { rwa ->
                            viewModel.handleIntent(CoinsIntent.OpenRwaDetail(rwa))
                        },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    )
                }
            }
        }
    }

    RwaDetailSheetHost(
        viewModel = viewModel,
        onItemClick = onItemClick
    )
}

@Composable
private fun GlobalMarketHeaderHost(
    viewModel: CoinsViewModel,
    collapseState: GlobalMarketCollapseState
) {
    val globalMarketState by viewModel.globalMarket.collectAsStateWithLifecycle()
    CollapsingGlobalMarketHeader(
        state = globalMarketState,
        collapseState = collapseState
    )
}

@Composable
private fun RwaDetailSheetHost(
    viewModel: CoinsViewModel,
    onItemClick: (String) -> Unit
) {
    val rwaDetailSheetState by viewModel.rwaDetailSheet.collectAsStateWithLifecycle()
    RwaDetailBottomSheet(
        state = rwaDetailSheetState,
        onDismiss = { viewModel.handleIntent(CoinsIntent.DismissRwaDetail) },
        onOpenTokenDetail = { tokenId ->
            viewModel.handleIntent(CoinsIntent.DismissRwaDetail)
            onItemClick(tokenId)
        }
    )
}

@Composable
private fun MarketCoinsTabContent(
    coinsListState: CoinsViewModel.CoinsState,
    searchQuery: String,
    isRefreshing: Boolean,
    isSearchOpen: Boolean,
    sortState: MarketSortState,
    focusRequester: FocusRequester,
    listState: LazyListState,
    pullToRefreshTestTag: String,
    onSortClick: (br.com.terras.app.dsm.ui.component.MarketSortColumn) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSearchExecute: () -> Unit,
    onSearchClearOrClose: () -> Unit,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
    favoriteIds: Set<String> = emptySet(),
    quoteCurrency: String = LocalActiveQuoteCurrency.current,
    onItemClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        AnimatedVisibility(
            visible = isSearchOpen,
            enter = expandVertically(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            ) + fadeIn(animationSpec = tween(200)),
            exit = shrinkVertically(animationSpec = tween(180)) +
                fadeOut(animationSpec = tween(150))
        ) {
            val hasQuery = searchQuery.isNotEmpty()
            val leadingIconTint by animateColorAsState(
                targetValue = if (hasQuery) {
                    MaterialTheme.colorScheme.scrim
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                animationSpec = tween(220),
                label = "searchLeadingTint"
            )
            val leadingIconScaleState = animateFloatAsState(
                targetValue = if (hasQuery) 1.12f else 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium
                ),
                label = "searchLeadingScale"
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 4.dp)
            ) {
                TextField(
                    value = searchQuery,
                    singleLine = true,
                    onValueChange = onSearchQueryChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                        .testTag("market_search_input"),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        focusedTextColor = MaterialTheme.colorScheme.surface,
                        unfocusedTextColor = MaterialTheme.colorScheme.surface,
                        cursorColor = MaterialTheme.colorScheme.scrim
                    ),
                    leadingIcon = {
                        Icon(
                            painter = painterResource(id = R.drawable.search_24dp),
                            contentDescription = stringResource(R.string.search_action_cd),
                            tint = leadingIconTint,
                            modifier = Modifier.graphicsLayer {
                                val scale = leadingIconScaleState.value
                                scaleX = scale
                                scaleY = scale
                            }
                        )
                    },
                    trailingIcon = {
                        AnimatedSearchClearButton(
                            hasQuery = hasQuery,
                            onClick = onSearchClearOrClose,
                            testTag = "market_search_clear_button"
                        )
                    },
                    placeholder = {
                        TypewriterSearchPlaceholder(
                            text = stringResource(R.string.search_coins_placeholder),
                            isSearchOpen = isSearchOpen,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(
                        onSearch = { onSearchExecute() }
                    )
                )
                HorizontalDivider(
                    thickness = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant
                )
            }
        }

        MarketSortBar(
            sortState = sortState,
            onSortClick = onSortClick
        )

        PullToRefreshWrapper(
            isRefreshing = isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            indicatorTestTag = pullToRefreshTestTag
        ) {
            when (coinsListState) {
                is Loading -> OnCoinsListLoading()
                is Success -> {
                    val sortedCoins = remember(coinsListState.coinsList, sortState) {
                        coinsListState.coinsList.sortWithMarketState(
                            sortState = sortState,
                            nameSelector = { it.symbol.ifBlank { it.name } },
                            volumeSelector = { it.rawVolume },
                            priceSelector = { it.rawPrice },
                            change24hSelector = { it.rawPriceChangePercentage }
                        )
                    }
                    OnCoinsListSuccess(
                        coinsList = sortedCoins,
                        listState = listState,
                        isFromSearchApi = coinsListState.isFromSearchApi,
                        isLoadingMore = coinsListState.isLoadingMore,
                        hasMorePages = coinsListState.hasMorePages,
                        onLoadMore = onLoadMore,
                        favoriteIds = favoriteIds,
                        quoteCurrency = quoteCurrency,
                        onItemClick = onItemClick
                    )
                }
                is EmptySearch -> OnCoinsSearchEmpty(searchQuery)
                is Error -> OnCoinsErrorFallback(onRetry = onRetry)
            }
        }
    }
}

@Composable
private fun OnCoinsListLoading() {
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(2.dp),
        contentPadding = PaddingValues(top = 4.dp, bottom = 100.dp),
        modifier = Modifier
            .fillMaxSize()
            .testTag("coins_list_skeleton")
    ) {
        items(10, contentType = { "coin_shimmer_row" }) { index ->
            CoinListItemShimmerRow(variantIndex = index)
        }
    }
}

@Composable
private fun OnCoinsListSuccess(
    coinsList: List<CoinVO>,
    listState: LazyListState,
    isFromSearchApi: Boolean,
    isLoadingMore: Boolean,
    hasMorePages: Boolean,
    onLoadMore: () -> Unit,
    favoriteIds: Set<String>,
    quoteCurrency: String = LocalActiveQuoteCurrency.current,
    onItemClick: (String) -> Unit
) {
    LaunchedEffect(listState, coinsList.size, isLoadingMore, hasMorePages, isFromSearchApi) {
        snapshotFlow {
            val layoutInfo = listState.layoutInfo
            val totalItems = layoutInfo.totalItemsCount
            val lastVisibleIndex = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            totalItems > 0 && lastVisibleIndex >= totalItems - 3
        }
            .distinctUntilChanged()
            .collect { isNearBottom ->
                if (isNearBottom && hasMorePages && !isLoadingMore && !isFromSearchApi) {
                    onLoadMore()
                }
            }
    }

    LazyColumn(
        state = listState,
        verticalArrangement = Arrangement.spacedBy(2.dp),
        contentPadding = PaddingValues(top = 4.dp, bottom = 112.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        if (isFromSearchApi) {
            item(key = "search_api_results_banner", contentType = "search_banner") {
                Text(
                    text = stringResource(R.string.search_api_results_banner),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp)
                )
            }
        }
        items(
            items = coinsList,
            key = { coin -> coin.id },
            contentType = { "coin_row" }
        ) { coin ->
            CoinListItemView(
                coinId = coin.id,
                coinPosition = coin.marketCapRank,
                coinLogo = coin.image,
                coinName = coin.name,
                coinSymbol = coin.symbol,
                coinPrice = coin.price,
                coinPriceChancePercentage = coin.priceChangePercentage,
                trendColor = coin.trendColor,
                coinVolume = coin.volume,
                sparklinePrices = coin.sparklinePrices,
                quoteCurrency = coin.quoteCurrencyCode.ifBlank { quoteCurrency },
                isFavorite = coin.id in favoriteIds,
                onItemClick = onItemClick
            )
        }
        if (isLoadingMore) {
            item(key = "coins_pagination_loader", contentType = "pagination_loader") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("coins_pagination_loader")
                ) {
                    CoinListItemShimmerRow(variantIndex = 0)
                    CoinListItemShimmerRow(variantIndex = 1)
                }
            }
        }
    }
}

@Composable
private fun MarketTabRow(
    tabs: List<Pair<String, Int>>,
    selectedTabIndex: Int,
    onSelectTab: (Int) -> Unit
) {
    val tabBounds = remember { mutableStateMapOf<Int, Pair<Int, Int>>() }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .testTag("markets_tab_bar")
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                tabs.forEachIndexed { index, (title, iconRes) ->
                    val isSelected = selectedTabIndex == index
                    val tabTag = when (index) {
                        0 -> "markets_tab_favorites"
                        1 -> "markets_tab_crypto"
                        2 -> "markets_tab_trending"
                        else -> "markets_tab_rwa"
                    }
                    val tabWeight = when (index) {
                        0 -> 1.12f
                        1 -> 0.90f
                        2 -> 1.16f
                        else -> 0.82f
                    }
                    Tab(
                        selected = isSelected,
                        onClick = { onSelectTab(index) },
                        selectedContentColor = MaterialTheme.colorScheme.scrim,
                        unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .weight(tabWeight)
                            .onGloballyPositioned { coords ->
                                tabBounds[index] =
                                    coords.positionInParent().x.toInt() to coords.size.width
                            }
                            .testTag(tabTag)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .padding(horizontal = 3.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            val iconScaleState = animateFloatAsState(
                                targetValue = if (isSelected) 1.16f else 1f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                    stiffness = Spring.StiffnessMedium
                                ),
                                label = "marketTabIconScale"
                            )
                            val labelScaleState = animateFloatAsState(
                                targetValue = if (isSelected) 1.03f else 1f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                    stiffness = Spring.StiffnessMedium
                                ),
                                label = "marketTabLabelScale"
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                modifier = Modifier.graphicsLayer {
                                    val s = labelScaleState.value
                                    scaleX = s
                                    scaleY = s
                                }
                            ) {
                                Icon(
                                    painter = painterResource(id = iconRes),
                                    contentDescription = null,
                                    modifier = Modifier
                                        .size(14.dp)
                                        .graphicsLayer {
                                            val s = iconScaleState.value
                                            scaleX = s
                                            scaleY = s
                                        }
                                )
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontSize = 12.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            tabBounds[selectedTabIndex]?.let { (targetX, targetWidth) ->
                val indicatorOffsetPxState = animateFloatAsState(
                    targetValue = targetX.toFloat(),
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    ),
                    label = "marketTabIndicatorOffset"
                )
                val indicatorWidthPxState = animateFloatAsState(
                    targetValue = targetWidth.toFloat(),
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    ),
                    label = "marketTabIndicatorWidth"
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .layout { measurable, constraints ->
                            val w = indicatorWidthPxState.value.toInt().coerceAtLeast(0)
                            val placeable = measurable.measure(
                                constraints.copy(minWidth = w, maxWidth = w)
                            )
                            layout(w, placeable.height) {
                                placeable.placeRelative(
                                    indicatorOffsetPxState.value.toInt(),
                                    0
                                )
                            }
                        }
                        .height(3.dp)
                        .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                        .background(MaterialTheme.colorScheme.scrim)
                )
            }
        }

        HorizontalDivider(
            thickness = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant
        )
    }
}

@Composable
private fun OnCoinsSearchEmpty(query: String) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = if (query.isNotBlank()) {
                stringResource(R.string.search_empty_for_query, query)
            } else {
                stringResource(R.string.search_empty_generic)
            },
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.surface,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun OnCoinsErrorFallback(onRetry: () -> Unit) {
    val composition by rememberLottieComposition(
        LottieCompositionSpec.RawRes(R.raw.error_avatar_animation)
    )
    val errorTint = MaterialTheme.colorScheme.error
    val dynamicProperties = rememberLottieDynamicProperties(
        rememberLottieDynamicProperty(
            property = LottieProperty.COLOR,
            value = errorTint.toArgb(),
            keyPath = arrayOf("**", "ErrorAvatarFill")
        ),
        rememberLottieDynamicProperty(
            property = LottieProperty.COLOR,
            value = errorTint.toArgb(),
            keyPath = arrayOf("**", "ErrorSoftFill")
        ),
        rememberLottieDynamicProperty(
            property = LottieProperty.COLOR,
            value = errorTint.toArgb(),
            keyPath = arrayOf("**", "ErrorStroke")
        ),
        rememberLottieDynamicProperty(
            property = LottieProperty.STROKE_COLOR,
            value = errorTint.toArgb(),
            keyPath = arrayOf("**", "ErrorStroke")
        ),
        rememberLottieDynamicProperty(
            property = LottieProperty.COLOR,
            value = errorTint.toArgb(),
            keyPath = arrayOf("**", "AlertAccentFill")
        ),
        rememberLottieDynamicProperty(
            property = LottieProperty.COLOR,
            value = errorTint.toArgb(),
            keyPath = arrayOf("**", "AlertAccentStroke")
        ),
        rememberLottieDynamicProperty(
            property = LottieProperty.STROKE_COLOR,
            value = errorTint.toArgb(),
            keyPath = arrayOf("**", "AlertAccentStroke")
        )
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        LottieAnimation(
            composition = composition,
            iterations = LottieConstants.IterateForever,
            speed = 0.85f,
            dynamicProperties = dynamicProperties,
            modifier = Modifier
                .size(200.dp)
                .alpha(0.85f)
                .testTag("coins_error_watermark_lottie")
        )
        Text(
            text = stringResource(R.string.error_loading_data),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            textAlign = TextAlign.Center
        )
        Box(modifier = Modifier.testTag("coins_retry_button")) {
            RippleButton(
                text = stringResource(R.string.action_retry),
                onClick = onRetry
            )
        }
    }
}



@ThemePreviews
@Composable
private fun CoinsActivityComposePreview() {
    DSMTheme {
        Surface {
            CoinsActivityCompose {}
        }
    }
}