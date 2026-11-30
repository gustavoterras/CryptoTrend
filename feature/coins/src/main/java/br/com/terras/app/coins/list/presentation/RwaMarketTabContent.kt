package br.com.terras.app.coins.list.presentation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.terras.app.coins.list.domain.model.RwaAssetTypeFilter
import br.com.terras.app.coins.list.domain.model.RwaTokenVO
import br.com.terras.app.coins.list.domain.model.RwaVO
import br.com.terras.app.coins.list.presentation.CoinsViewModel.RwaDetailSheetState
import br.com.terras.app.coins.list.presentation.CoinsViewModel.RwaState
import br.com.terras.app.cryptotrend.core.dsm.R
import br.com.terras.app.dsm.ui.component.AnimatedSearchClearButton
import br.com.terras.app.dsm.ui.component.CoinListItemShimmerRow
import br.com.terras.app.dsm.ui.component.CoinListItemView
import br.com.terras.app.dsm.ui.component.MarketSortBar
import br.com.terras.app.dsm.ui.component.MarketSortColumn
import br.com.terras.app.dsm.ui.component.MarketSortState
import br.com.terras.app.dsm.ui.component.PullToRefreshWrapper
import br.com.terras.app.dsm.ui.component.RippleButton
import br.com.terras.app.dsm.ui.component.TrendColor
import br.com.terras.app.dsm.ui.component.TypewriterSearchPlaceholder
import br.com.terras.app.dsm.ui.component.sortWithMarketState
import br.com.terras.app.dsm.ui.theme.asMoneyStyle
import com.airbnb.lottie.LottieProperty
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.LottieConstants
import com.airbnb.lottie.compose.rememberLottieComposition
import com.airbnb.lottie.compose.rememberLottieDynamicProperties
import com.airbnb.lottie.compose.rememberLottieDynamicProperty
import com.bumptech.glide.integration.compose.ExperimentalGlideComposeApi
import com.bumptech.glide.integration.compose.GlideImage
import kotlinx.coroutines.flow.distinctUntilChanged

@Composable
internal fun RwaMarketTabContent(
    rwaState: RwaState,
    selectedFilter: RwaAssetTypeFilter,
    searchQuery: String,
    isRefreshing: Boolean,
    isSearchOpen: Boolean,
    sortState: MarketSortState,
    focusRequester: FocusRequester,
    listState: LazyListState,
    onSelectFilter: (RwaAssetTypeFilter) -> Unit,
    onSortClick: (MarketSortColumn) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSearchExecute: () -> Unit,
    onSearchClearOrClose: () -> Unit,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
    onRwaClick: (RwaVO) -> Unit,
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
            RwaSearchInputBar(
                searchQuery = searchQuery,
                isSearchOpen = isSearchOpen,
                focusRequester = focusRequester,
                onSearchQueryChange = onSearchQueryChange,
                onSearchExecute = onSearchExecute,
                onSearchClearOrClose = onSearchClearOrClose
            )
        }

        RwaAssetTypeFilterRow(
            selectedFilter = selectedFilter,
            onSelectFilter = onSelectFilter
        )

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
            indicatorTestTag = "rwa_pull_to_refresh"
        ) {
            when (rwaState) {
                is RwaState.Loading -> RwaListLoading()
                is RwaState.Success -> {
                    val sortedRwas = remember(rwaState.rwaList, sortState) {
                        rwaState.rwaList.sortWithMarketState(
                            sortState = sortState,
                            nameSelector = { it.symbol.ifBlank { it.name } },
                            volumeSelector = { it.rawVolume },
                            priceSelector = { it.rawPrice },
                            change24hSelector = { it.rawPriceChangePercentage }
                        )
                    }
                    RwaListSuccess(
                        rwaList = sortedRwas,
                        listState = listState,
                        isLoadingMore = rwaState.isLoadingMore,
                        hasMorePages = rwaState.hasMorePages,
                        onLoadMore = onLoadMore,
                        onRwaClick = onRwaClick
                    )
                }
                is RwaState.EmptySearch -> RwaSearchEmpty(query = searchQuery)
                is RwaState.Error -> RwaErrorFallback(onRetry = onRetry)
            }
        }
    }
}

@Composable
private fun RwaSearchInputBar(
    searchQuery: String,
    isSearchOpen: Boolean,
    focusRequester: FocusRequester,
    onSearchQueryChange: (String) -> Unit,
    onSearchExecute: () -> Unit,
    onSearchClearOrClose: () -> Unit
) {
    val hasQuery = searchQuery.isNotEmpty()
    val leadingIconTint by animateColorAsState(
        targetValue = if (hasQuery) {
            MaterialTheme.colorScheme.scrim
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = tween(220),
        label = "rwaSearchLeadingTint"
    )
    val leadingIconScale by animateFloatAsState(
        targetValue = if (hasQuery) 1.12f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "rwaSearchLeadingScale"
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
                .testTag("rwa_search_input"),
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
                        scaleX = leadingIconScale
                        scaleY = leadingIconScale
                    }
                )
            },
            trailingIcon = {
                AnimatedSearchClearButton(
                    hasQuery = hasQuery,
                    onClick = onSearchClearOrClose,
                    testTag = "rwa_search_clear_button"
                )
            },
            placeholder = {
                TypewriterSearchPlaceholder(
                    text = stringResource(R.string.rwa_search_placeholder),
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

@Composable
private fun RwaAssetTypeFilterRow(
    selectedFilter: RwaAssetTypeFilter,
    onSelectFilter: (RwaAssetTypeFilter) -> Unit
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 18.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .testTag("rwa_filter_row")
    ) {
        items(RwaAssetTypeFilter.entries, key = { it.name }) { filter ->
            val isSelected = filter == selectedFilter
            val backgroundColor by animateColorAsState(
                targetValue = if (isSelected) {
                    MaterialTheme.colorScheme.scrim.copy(alpha = 0.14f)
                } else {
                    Color.Transparent
                },
                animationSpec = tween(180),
                label = "rwaFilterBg"
            )
            val borderColor by animateColorAsState(
                targetValue = if (isSelected) {
                    MaterialTheme.colorScheme.scrim.copy(alpha = 0.55f)
                } else {
                    MaterialTheme.colorScheme.outlineVariant
                },
                animationSpec = tween(180),
                label = "rwaFilterBorder"
            )
            val contentColor by animateColorAsState(
                targetValue = if (isSelected) {
                    MaterialTheme.colorScheme.scrim
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                animationSpec = tween(180),
                label = "rwaFilterContent"
            )

            Box(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(role = Role.Tab) { onSelectFilter(filter) }
                    .semantics { selected = isSelected }
                    .testTag("rwa_filter_${filter.name.lowercase()}"),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(backgroundColor)
                        .border(
                            border = BorderStroke(1.dp, borderColor),
                            shape = RoundedCornerShape(20.dp)
                        )
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(filter.labelRes),
                        style = MaterialTheme.typography.labelLarge,
                        fontSize = 12.5.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        color = contentColor,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun RwaListLoading() {
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(2.dp),
        contentPadding = PaddingValues(top = 4.dp, bottom = 100.dp),
        modifier = Modifier
            .fillMaxSize()
            .testTag("rwa_list_skeleton")
    ) {
        items(10) { index ->
            CoinListItemShimmerRow(variantIndex = index)
        }
    }
}

@Composable
private fun RwaListSuccess(
    rwaList: List<RwaVO>,
    listState: LazyListState,
    isLoadingMore: Boolean,
    hasMorePages: Boolean,
    onLoadMore: () -> Unit,
    onRwaClick: (RwaVO) -> Unit
) {
    LaunchedEffect(listState, rwaList.size, isLoadingMore, hasMorePages) {
        snapshotFlow {
            val layoutInfo = listState.layoutInfo
            val totalItems = layoutInfo.totalItemsCount
            val lastVisibleIndex = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            totalItems > 0 && lastVisibleIndex >= totalItems - 3
        }
            .distinctUntilChanged()
            .collect { isNearBottom ->
                if (isNearBottom && hasMorePages && !isLoadingMore) {
                    onLoadMore()
                }
            }
    }

    LazyColumn(
        state = listState,
        verticalArrangement = Arrangement.spacedBy(2.dp),
        contentPadding = PaddingValues(top = 4.dp, bottom = 112.dp),
        modifier = Modifier
            .fillMaxSize()
            .testTag("rwa_list")
    ) {
        itemsIndexed(rwaList, key = { index, rwa -> "${rwa.id}_$index" }) { _, rwa ->
            CoinListItemView(
                coinId = rwa.id,
                coinPosition = rwa.rank,
                coinLogo = rwa.image,
                coinName = rwa.name,
                coinSymbol = rwa.symbol,
                coinPrice = rwa.price,
                coinPriceChancePercentage = rwa.priceChangePercentage,
                trendColor = rwa.trendColor,
                coinVolume = rwa.volume,
                sparklinePrices = rwa.sparklinePrices,
                quoteCurrency = "USD",
                rawPrice = rwa.rawPrice,
                rawPriceChangePercentage = rwa.rawPriceChangePercentage,
                onItemClick = { onRwaClick(rwa) }
            )
        }
        if (isLoadingMore) {
            item(key = "rwa_pagination_loader") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rwa_pagination_loader")
                ) {
                    CoinListItemShimmerRow(variantIndex = 0)
                    CoinListItemShimmerRow(variantIndex = 1)
                }
            }
        }
    }
}

@Composable
private fun RwaSearchEmpty(query: String) {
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
                stringResource(R.string.rwa_empty_for_query, query)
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
private fun RwaErrorFallback(onRetry: () -> Unit) {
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
                .testTag("rwa_error_watermark_lottie")
        )
        Text(
            text = stringResource(R.string.error_loading_data),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            textAlign = TextAlign.Center
        )
        Box(modifier = Modifier.testTag("rwa_retry_button")) {
            RippleButton(
                text = stringResource(R.string.action_retry),
                onClick = onRetry
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalGlideComposeApi::class)
@Composable
internal fun RwaDetailBottomSheet(
    state: RwaDetailSheetState,
    onDismiss: () -> Unit,
    onOpenTokenDetail: (String) -> Unit
) {
    if (state is RwaDetailSheetState.Hidden) return

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val overview = when (state) {
        is RwaDetailSheetState.Loading -> state.preview
        is RwaDetailSheetState.Ready -> state.detail.overview
        is RwaDetailSheetState.Hidden -> return
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.surface,
        dragHandle = {
            BottomSheetDefaults.DragHandle(
                color = MaterialTheme.colorScheme.outlineVariant
            )
        },
        modifier = Modifier.testTag("rwa_detail_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(bottom = 24.dp)
        ) {
            // Header row: Logo + Name/Symbol/Type + Close
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                GlideImage(
                    model = overview.image,
                    contentDescription = overview.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                )

                Spacer(modifier = Modifier.width(12.dp))

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = overview.name.ifBlank { overview.symbol },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.surface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "${overview.symbol} / USD",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Medium
                        )
                        val assetTypeLabel = localizedAssetType(overview.assetType)
                        if (assetTypeLabel.isNotBlank()) {
                            Surface(
                                color = MaterialTheme.colorScheme.tertiary,
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = assetTypeLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }

                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("rwa_detail_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.action_close),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Hero USD price + 24h change pill
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (overview.price.isNotBlank()) {
                    Text(
                        text = overview.price,
                        style = MaterialTheme.typography.headlineSmall.asMoneyStyle(),
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.surface
                    )
                }
                if (overview.priceChangePercentage.isNotBlank()) {
                    val hasBadge = overview.trendColor != TrendColor.NONE
                    Surface(
                        color = overview.trendColor.color,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = overview.priceChangePercentage,
                            style = MaterialTheme.typography.labelMedium.asMoneyStyle(),
                            fontWeight = FontWeight.SemiBold,
                            color = if (hasBadge) {
                                overview.trendColor.onColor
                            } else {
                                overview.trendColor.textColor
                            },
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            // Metrics 2-column flat grid
            val metrics = buildList {
                if (overview.marketCap.isNotBlank()) {
                    add(RwaMetricItem(stringResource(R.string.rwa_detail_market_cap), overview.marketCap, null))
                }
                if (overview.volume.isNotBlank()) {
                    add(RwaMetricItem(stringResource(R.string.rwa_detail_volume_24h), overview.volume, null))
                }
                if (overview.high24h.isNotBlank()) {
                    add(RwaMetricItem(stringResource(R.string.rwa_detail_high_24h), overview.high24h, null))
                }
                if (overview.low24h.isNotBlank()) {
                    add(RwaMetricItem(stringResource(R.string.rwa_detail_low_24h), overview.low24h, null))
                }
                if (overview.change7d.isNotBlank()) {
                    add(RwaMetricItem(stringResource(R.string.rwa_detail_change_7d), overview.change7d, overview.change7dTrend))
                }
                if (overview.change30d.isNotBlank()) {
                    add(RwaMetricItem(stringResource(R.string.rwa_detail_change_30d), overview.change30d, overview.change30dTrend))
                }
            }

            if (metrics.isNotEmpty()) {
                Spacer(modifier = Modifier.height(16.dp))
                HorizontalDivider(
                    thickness = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    metrics.chunked(2).forEach { rowMetrics ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            rowMetrics.forEach { metric ->
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = metric.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = metric.value,
                                        style = MaterialTheme.typography.bodyLarge.asMoneyStyle(),
                                        fontWeight = FontWeight.SemiBold,
                                        color = metric.trendColor?.textColor
                                            ?: MaterialTheme.colorScheme.surface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            if (rowMetrics.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            HorizontalDivider(
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant
            )

            // Tokenized onchain assets section
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 14.dp)
            ) {
                Text(
                    text = stringResource(R.string.rwa_detail_tokens_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
                )

                when (state) {
                    is RwaDetailSheetState.Loading -> {
                        LinearProgressIndicator(
                            color = MaterialTheme.colorScheme.scrim,
                            trackColor = MaterialTheme.colorScheme.outlineVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 14.dp)
                                .testTag("rwa_detail_tokens_loading")
                        )
                    }
                    is RwaDetailSheetState.Ready -> {
                        val tokens = state.detail.tokens
                        if (tokens.isEmpty()) {
                            Text(
                                text = stringResource(R.string.rwa_detail_tokens_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
                            )
                        } else {
                            tokens.forEachIndexed { index, token ->
                                RwaTokenRow(
                                    token = token,
                                    onClick = { onOpenTokenDetail(token.id) }
                                )
                                if (index < tokens.lastIndex) {
                                    HorizontalDivider(
                                        thickness = 1.dp,
                                        color = MaterialTheme.colorScheme.outlineVariant,
                                        modifier = Modifier.padding(horizontal = 20.dp)
                                    )
                                }
                            }
                        }
                    }
                    is RwaDetailSheetState.Hidden -> Unit
                }
            }
        }
    }
}

@Composable
private fun RwaTokenRow(
    token: RwaTokenVO,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 10.dp)
            .testTag("rwa_token_item_${token.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = token.symbol.ifBlank { token.name },
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.surface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (token.name.isNotBlank() && !token.name.equals(token.symbol, ignoreCase = true)) {
                    Text(
                        text = token.name,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
            }
            if (token.issuerName.isNotBlank()) {
                Text(
                    text = stringResource(R.string.rwa_detail_issuer_prefix, token.issuerName),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (token.perpsVolume24h.isNotBlank()) {
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Vol ${token.perpsVolume24h}",
                style = MaterialTheme.typography.labelMedium.asMoneyStyle(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }

        Spacer(modifier = Modifier.width(6.dp))
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = stringResource(R.string.rwa_detail_open_token_cd, token.name),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
    }
}

private data class RwaMetricItem(
    val label: String,
    val value: String,
    val trendColor: TrendColor?
)

@Composable
private fun localizedAssetType(rawType: String): String {
    return when (rawType.trim().lowercase()) {
        "stock", "stocks", "equity" -> stringResource(R.string.rwa_type_stock)
        "commodity", "commodities" -> stringResource(R.string.rwa_type_commodity)
        "etf", "etfs" -> stringResource(R.string.rwa_type_etf)
        else -> rawType.trim().replaceFirstChar { it.uppercase() }
    }
}
