package br.com.terras.app.cryptotrend.debug

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import br.com.terras.app.cryptotrend.R
import br.com.terras.app.cryptotrend.core.dsm.R as DsmR
import br.com.terras.app.dsm.ui.component.AnimatedAddFab
import br.com.terras.app.dsm.ui.component.AnimatedFavoriteButton
import br.com.terras.app.dsm.ui.component.AnimatedSearchClearButton
import br.com.terras.app.dsm.ui.component.AnimatedSearchFab
import br.com.terras.app.dsm.ui.component.BottomNavItem
import br.com.terras.app.dsm.ui.component.FloatBottomNavigation
import br.com.terras.app.dsm.ui.component.MarketSortBar
import br.com.terras.app.dsm.ui.component.MarketSortState
import br.com.terras.app.dsm.ui.component.RippleButton
import br.com.terras.app.dsm.ui.component.RippleButtonSize
import br.com.terras.app.dsm.ui.component.RippleButtonVariant
import br.com.terras.app.dsm.ui.component.RippleDropdown
import br.com.terras.app.dsm.ui.component.RippleDropdownOption
import br.com.terras.app.dsm.ui.component.SelectionTileGroup
import br.com.terras.app.dsm.ui.component.SelectionTileItem
import androidx.compose.animation.AnimatedVisibility
import br.com.terras.app.dsm.ui.component.FilterChipGroup
import br.com.terras.app.dsm.ui.component.OptionChipGroup
import br.com.terras.app.dsm.ui.component.OptionChipItem
import br.com.terras.app.dsm.ui.component.OptionChipLayout
import br.com.terras.app.dsm.ui.component.OptionChipSize
import br.com.terras.app.dsm.ui.component.OptionChipStyle
import br.com.terras.app.dsm.ui.component.SegmentedControl
import br.com.terras.app.dsm.ui.component.SegmentedControlSize
import br.com.terras.app.dsm.ui.component.SegmentedControlStyle
import br.com.terras.app.dsm.ui.component.StickyHeaderView
import br.com.terras.app.dsm.ui.component.TrendColor
import br.com.terras.app.dsm.ui.component.portfolioChartPalette
import br.com.terras.app.dsm.ui.theme.typography
import br.com.terras.app.navigation.Screen

@Composable
internal fun CatalogSectionBlock(
    title: String,
    subtitle: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.surface
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        content()
    }
}

@Composable
internal fun CatalogDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 18.dp),
        thickness = 1.dp,
        color = MaterialTheme.colorScheme.outlineVariant
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ColorTokensCatalogSection() {
    val scheme = MaterialTheme.colorScheme
    val swatches = listOf(
        "background" to scheme.background,
        "primary" to scheme.primary,
        "tertiary" to scheme.tertiary,
        "secondary" to scheme.secondary,
        "secondaryContainer" to scheme.secondaryContainer,
        "onSecondaryContainer" to scheme.onSecondaryContainer,
        "scrim" to scheme.scrim,
        "surface" to scheme.surface,
        "onSurfaceVariant" to scheme.onSurfaceVariant,
        "outlineVariant" to scheme.outlineVariant,
        "error" to scheme.error,
        "inversePrimary" to scheme.inversePrimary
    )
    val chartColors = portfolioChartPalette()

    CatalogSectionBlock(
        title = stringResource(R.string.dsm_sec_colors),
        subtitle = "DSMTheme ColorScheme & portfolioChartPalette()"
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            swatches.forEach { (name, color) ->
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .border(1.dp, scheme.outlineVariant, RoundedCornerShape(10.dp))
                        .background(scheme.primary)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(color)
                            .border(1.dp, scheme.outlineVariant, CircleShape)
                    )
                    Text(
                        text = name,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = scheme.surface
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            chartColors.forEach { color ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(14.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(color)
                )
            }
        }
    }
}

@Composable
internal fun TypographyCatalogSection() {
    val entries: List<Pair<String, TextStyle>> = listOf(
        "headlineLarge · 28sp ExtraBold" to typography.headlineLarge,
        "headlineMedium · 26sp Bold" to typography.headlineMedium,
        "headlineSmall · 24sp SemiBold" to typography.headlineSmall,
        "titleLarge · 18sp Regular" to typography.titleLarge,
        "bodyLarge · 16sp ExtraLight" to typography.bodyLarge,
        "bodyMedium · 14sp Light" to typography.bodyMedium,
        "labelLarge · 12sp Bold" to typography.labelLarge,
        "labelMedium · 12sp Light" to typography.labelMedium,
        "labelSmall · 10sp Normal" to typography.labelSmall
    )

    CatalogSectionBlock(
        title = stringResource(R.string.dsm_sec_typography),
        subtitle = "avenirNextFontFamily"
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            entries.forEach { (label, style) ->
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "CryptoTrend BTC $96,420.50",
                        style = style,
                        color = MaterialTheme.colorScheme.surface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
internal fun StickyHeaderCatalogSection() {
    CatalogSectionBlock(
        title = stringResource(R.string.dsm_sec_sticky_header),
        subtitle = "App top brand header"
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                .consumeWindowInsets(WindowInsets.statusBars)
        ) {
            StickyHeaderView(title = stringResource(DsmR.string.nav_market))
        }
    }
}

@Composable
internal fun FloatBottomNavCatalogSection() {
    val previewNavController = rememberNavController()
    var isCollapsed by remember { mutableStateOf(false) }
    val items = listOf(
        BottomNavItem(stringResource(DsmR.string.nav_market), DsmR.drawable.storefront_24dp, Screen.CoinsList),
        BottomNavItem(stringResource(DsmR.string.nav_portfolio), DsmR.drawable.ic_portfolio_24dp, Screen.Portfolio),
        BottomNavItem(stringResource(DsmR.string.nav_news), DsmR.drawable.newspaper_24dp, Screen.Feeds)
    )

    CatalogSectionBlock(
        title = stringResource(R.string.dsm_sec_bottom_nav),
        subtitle = "Liquid Glass floating capsule with live refraction & drag-to-scrub"
    ) {
        NavHost(
            navController = previewNavController,
            startDestination = Screen.CoinsList,
            modifier = Modifier.size(0.dp)
        ) {
            composable<Screen.CoinsList> {}
            composable<Screen.Portfolio> {}
            composable<Screen.Feeds> {}
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.tertiary.copy(alpha = 0.55f))
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                .padding(top = 12.dp, bottom = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            RippleButton(
                text = stringResource(
                    R.string.dsm_action_toggle_collapse,
                    stringResource(if (isCollapsed) R.string.dsm_state_on else R.string.dsm_state_off)
                ),
                size = RippleButtonSize.SMALL,
                variant = RippleButtonVariant.SECONDARY,
                modifier = Modifier.testTag("dsm_toggle_bottom_nav_collapse"),
                onClick = { isCollapsed = !isCollapsed }
            )

            Box(
                modifier = Modifier.consumeWindowInsets(WindowInsets(0, 0, 0, 0)),
                contentAlignment = Alignment.Center
            ) {
                FloatBottomNavigation(
                    items = items,
                    navController = previewNavController,
                    isCollapsed = isCollapsed,
                    onExpandRequest = { isCollapsed = false }
                )
            }
        }
    }
}

@Composable
internal fun RippleButtonsCatalogSection() {
    var clickCount by remember { mutableIntStateOf(0) }

    CatalogSectionBlock(
        title = stringResource(R.string.dsm_sec_buttons),
        subtitle = stringResource(R.string.dsm_label_clicks, clickCount)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Sizes (SMALL, MEDIUM, LARGE)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            RippleButton(text = "SMALL Button", size = RippleButtonSize.SMALL) { clickCount++ }
            RippleButton(text = "MEDIUM Button", size = RippleButtonSize.MEDIUM) { clickCount++ }
            RippleButton(text = "LARGE Button", size = RippleButtonSize.LARGE) { clickCount++ }

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)

            Text(
                text = "Variants (PRIMARY, SECONDARY, DESTRUCTIVE)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            RippleButton(text = "PRIMARY Variant", size = RippleButtonSize.LARGE, variant = RippleButtonVariant.PRIMARY) { clickCount++ }
            RippleButton(text = "SECONDARY Variant", size = RippleButtonSize.LARGE, variant = RippleButtonVariant.SECONDARY) { clickCount++ }
            RippleButton(text = "DESTRUCTIVE Variant", size = RippleButtonSize.LARGE, variant = RippleButtonVariant.DESTRUCTIVE) { clickCount++ }
        }
    }
}

@Composable
internal fun SegmentedControlCatalogSection() {
    val operations = listOf("Buy", "Sell", "Transfer")
    val transferSubOptions = listOf("Transfer In", "Transfer Out")
    val periods = listOf("1D", "7D", "30D", "90D", "1Y")
    var selectedOperationIndex by remember { mutableIntStateOf(2) }
    var selectedTransferSubIndex by remember { mutableIntStateOf(0) }
    var selectedMediumIndex by remember { mutableIntStateOf(1) }
    var selectedSmallIndex by remember { mutableIntStateOf(0) }
    var selectedStyle by remember { mutableStateOf(SegmentedControlStyle.CONTAINED) }

    CatalogSectionBlock(
        title = stringResource(R.string.dsm_sec_segmented),
        subtitle = "Style (${selectedStyle.name}) · Sizes (LARGE, MEDIUM, SMALL) · ${stringResource(R.string.dsm_label_selected, operations[selectedOperationIndex])}"
    ) {
        OptionChipGroup(
            items = listOf(
                OptionChipItem(SegmentedControlStyle.SEPARATED, "SEPARATED", testTag = "dsm_seg_style_separated"),
                OptionChipItem(SegmentedControlStyle.CONTAINED, "CONTAINED", testTag = "dsm_seg_style_contained")
            ),
            selectedValue = selectedStyle,
            onSelect = { selectedStyle = it },
            style = OptionChipStyle.SUBTLE,
            layout = OptionChipLayout.EQUAL_WIDTH,
            size = OptionChipSize.SMALL,
            showSelectionDot = true
        )

        Text(
            text = "LARGE (Primary) → OptionChipGroup (Sub-group)",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        SegmentedControl(
            items = operations,
            defaultSelectedItemIndex = selectedOperationIndex,
            size = SegmentedControlSize.LARGE,
            style = selectedStyle,
            equalWidth = true,
            modifier = Modifier.fillMaxWidth(),
            onItemSelection = { selectedOperationIndex = it }
        )

        AnimatedVisibility(visible = selectedOperationIndex == 2) {
            OptionChipGroup(
                items = transferSubOptions.mapIndexed { idx, label ->
                    OptionChipItem(value = idx, label = label)
                },
                selectedValue = selectedTransferSubIndex,
                onSelect = { selectedTransferSubIndex = it },
                style = OptionChipStyle.SUBTLE,
                layout = OptionChipLayout.EQUAL_WIDTH,
                size = OptionChipSize.SMALL,
                showSelectionDot = true
            )
        }

        Text(
            text = "MEDIUM (40dp)",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        SegmentedControl(
            items = listOf("BRL", "USD", "BTC"),
            defaultSelectedItemIndex = selectedMediumIndex,
            size = SegmentedControlSize.MEDIUM,
            style = selectedStyle,
            useFixedWidth = true,
            itemWidth = 68.dp,
            onItemSelection = { selectedMediumIndex = it }
        )

        Text(
            text = "SMALL (32dp)",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        SegmentedControl(
            items = periods,
            defaultSelectedItemIndex = selectedSmallIndex,
            size = SegmentedControlSize.SMALL,
            style = selectedStyle,
            equalWidth = true,
            modifier = Modifier.fillMaxWidth(),
            onItemSelection = { selectedSmallIndex = it }
        )
    }
}

@Composable
internal fun OptionChipGroupCatalogSection() {
    val operations = listOf("Buy", "Sell", "Transfer")
    val transferDirections = listOf(
        OptionChipItem("in", "Transfer In", testTag = "dsm_chip_transfer_in"),
        OptionChipItem("out", "Transfer Out", testTag = "dsm_chip_transfer_out")
    )
    val alertModes = listOf("Price", "Confluence")
    val upColor = MaterialTheme.colorScheme.scrim
    val downColor = MaterialTheme.colorScheme.error
    val quickPercentPresets = listOf(-10, -5, 5, 10).map { pct ->
        val label = if (pct > 0) "+$pct%" else "$pct%"
        OptionChipItem(
            value = label,
            label = label,
            contentColor = if (pct >= 0) upColor else downColor,
            testTag = "dsm_chip_preset_$label"
        )
    }
    val networks = listOf(
        OptionChipItem("all", "All", badge = "8"),
        OptionChipItem("eth", "Ethereum", badge = "4"),
        OptionChipItem("arb", "Arbitrum", badge = "2"),
        OptionChipItem("sol", "Solana", badge = "1"),
        OptionChipItem("btc", "Bitcoin", badge = "1")
    )
    val tagItems = listOf("Stablecoins", "Layer 1", "Layer 2", "DeFi", "RWA").map {
        OptionChipItem(it, it, testTag = "dsm_chip_tag_$it")
    }

    var selectedOpIndex by remember { mutableIntStateOf(2) }
    var selectedTransferDir by remember { mutableStateOf("in") }
    var selectedAlertMode by remember { mutableIntStateOf(0) }
    var selectedPreset by remember { mutableStateOf("+5%") }
    var selectedNetwork by remember { mutableStateOf("all") }
    var selectedTags by remember { mutableStateOf(setOf("Layer 1", "Stablecoins")) }

    CatalogSectionBlock(
        title = stringResource(R.string.dsm_sec_option_chips),
        subtitle = "Companion for SegmentedControl · ${selectedTransferDir.uppercase()} · $selectedPreset · ${selectedTags.size} tags"
    ) {
        Text(
            text = "SegmentedControl (Primary) → OptionChipGroup SUBTLE (EQUAL_WIDTH + dot)",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        SegmentedControl(
            items = operations,
            defaultSelectedItemIndex = selectedOpIndex,
            size = SegmentedControlSize.LARGE,
            style = SegmentedControlStyle.CONTAINED,
            equalWidth = true,
            modifier = Modifier.fillMaxWidth(),
            onItemSelection = { selectedOpIndex = it }
        )
        AnimatedVisibility(visible = selectedOpIndex == 2) {
            OptionChipGroup(
                items = transferDirections,
                selectedValue = selectedTransferDir,
                onSelect = { selectedTransferDir = it },
                style = OptionChipStyle.SUBTLE,
                layout = OptionChipLayout.EQUAL_WIDTH,
                size = OptionChipSize.MEDIUM,
                showSelectionDot = true
            )
        }

        Text(
            text = "SegmentedControl → OptionChipGroup OUTLINED (SMALL presets)",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        SegmentedControl(
            items = alertModes,
            defaultSelectedItemIndex = selectedAlertMode,
            size = SegmentedControlSize.MEDIUM,
            equalWidth = true,
            modifier = Modifier.fillMaxWidth(),
            onItemSelection = { selectedAlertMode = it }
        )
        OptionChipGroup(
            items = quickPercentPresets,
            selectedValue = selectedPreset,
            onSelect = { selectedPreset = it },
            style = OptionChipStyle.OUTLINED,
            layout = OptionChipLayout.EQUAL_WIDTH,
            size = OptionChipSize.SMALL,
            useMoneyStyle = true
        )

        Text(
            text = "TONAL (SCROLLABLE + badges)",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OptionChipGroup(
            items = networks,
            selectedValue = selectedNetwork,
            onSelect = { selectedNetwork = it },
            style = OptionChipStyle.TONAL,
            layout = OptionChipLayout.SCROLLABLE,
            size = OptionChipSize.MEDIUM
        )

        Text(
            text = "FilterChipGroup (Multi-select · WRAP + checkmark)",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        FilterChipGroup(
            items = tagItems,
            selectedValues = selectedTags,
            onToggle = { tag ->
                selectedTags = if (tag in selectedTags) selectedTags - tag else selectedTags + tag
            },
            style = OptionChipStyle.SUBTLE,
            layout = OptionChipLayout.WRAP,
            size = OptionChipSize.MEDIUM
        )
    }
}

@Composable
internal fun SelectionTileCatalogSection() {
    var selectedSignal by remember { mutableStateOf("BUY") }
    val buyColor = TrendColor.UP.textColor
    val sellColor = TrendColor.DOWN.textColor
    val signalItems = listOf(
        SelectionTileItem("BUY", "Buy", "≥ +22", buyColor, useMoneySubtitle = true, testTag = "dsm_tile_buy"),
        SelectionTileItem("STRONG_BUY", "Strong Buy", "≥ +55", buyColor, useMoneySubtitle = true, testTag = "dsm_tile_strong_buy"),
        SelectionTileItem("SELL", "Sell", "≤ -22", sellColor, useMoneySubtitle = true, testTag = "dsm_tile_sell"),
        SelectionTileItem("STRONG_SELL", "Strong Sell", "≤ -55", sellColor, useMoneySubtitle = true, testTag = "dsm_tile_strong_sell")
    )

    CatalogSectionBlock(
        title = stringResource(R.string.dsm_sec_selection_tiles),
        subtitle = "2-column grid · semantic accents · ${stringResource(R.string.dsm_label_selected, selectedSignal)}"
    ) {
        SelectionTileGroup(
            items = signalItems,
            selectedValue = selectedSignal,
            onSelect = { selectedSignal = it },
            columns = 2
        )
    }
}

@Composable
internal fun RippleDropdownCatalogSection() {
    var selectedFrequency by remember { mutableStateOf("ONCE") }
    val options = listOf(
        RippleDropdownOption("ONCE", "Only once", "Triggers once and pauses automatically", testTag = "dsm_dd_once"),
        RippleDropdownOption("DAILY", "Once a day", "Maximum one notification every 24h", testTag = "dsm_dd_daily"),
        RippleDropdownOption("ALWAYS", "Always", "Repeats whenever condition is met", testTag = "dsm_dd_always")
    )

    CatalogSectionBlock(
        title = stringResource(R.string.dsm_sec_dropdown),
        subtitle = "Title + subtitle · checkmark · ${stringResource(R.string.dsm_label_selected, selectedFrequency)}"
    ) {
        RippleDropdown(
            label = "Alert frequency",
            options = options,
            selectedValue = selectedFrequency,
            onSelect = { selectedFrequency = it },
            helperText = if (selectedFrequency == "ALWAYS") {
                "Background checks respect system battery optimizations."
            } else {
                null
            },
            triggerTestTag = "dsm_dropdown_trigger",
            menuTestTag = "dsm_dropdown_menu"
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AnimatedActionsCatalogSection() {
    var favOff by remember { mutableStateOf(false) }
    var favOn by remember { mutableStateOf(true) }
    var searchOpen by remember { mutableStateOf(false) }
    var hasQuery by remember { mutableStateOf(true) }
    var addCount by remember { mutableIntStateOf(0) }

    CatalogSectionBlock(
        title = stringResource(R.string.dsm_sec_animated_actions),
        subtitle = "AnimatedFavoriteButton · AnimatedAddFab · AnimatedSearchFab · Clear (${stringResource(R.string.dsm_label_clicks, addCount)})"
    ) {
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                .padding(vertical = 14.dp, horizontal = 12.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AnimatedFavoriteButton(
                isFavorite = favOff,
                onToggle = { favOff = !favOff },
                testTag = "dsm_fav_button_1"
            )
            AnimatedFavoriteButton(
                isFavorite = favOn,
                onToggle = { favOn = !favOn },
                testTag = "dsm_fav_button_2"
            )
            AnimatedAddFab(
                onClick = { addCount++ },
                testTag = "dsm_add_fab"
            )
            AnimatedSearchFab(
                isSearchOpen = searchOpen,
                onClick = { searchOpen = !searchOpen },
                testTag = "dsm_search_fab"
            )
            AnimatedSearchClearButton(
                hasQuery = hasQuery,
                onClick = { hasQuery = !hasQuery },
                testTag = "dsm_search_clear"
            )
        }
    }
}

@Composable
internal fun MarketSortBarCatalogSection() {
    var sortState by remember { mutableStateOf(MarketSortState()) }
    var hasFavoriteColumn by remember { mutableStateOf(false) }

    val stateLabel = sortState.column?.let { col ->
        stringResource(R.string.dsm_label_sort_state, col.name, sortState.direction.name)
    } ?: stringResource(R.string.dsm_label_sort_none)

    CatalogSectionBlock(
        title = stringResource(R.string.dsm_sec_sort_bar),
        subtitle = stateLabel
    ) {
        RippleButton(
            text = stringResource(
                R.string.dsm_action_favorite_col,
                stringResource(if (hasFavoriteColumn) R.string.dsm_state_on else R.string.dsm_state_off)
            ),
            size = RippleButtonSize.SMALL,
            variant = RippleButtonVariant.SECONDARY,
            modifier = Modifier.testTag("dsm_toggle_favorite_col"),
            onClick = { hasFavoriteColumn = !hasFavoriteColumn }
        )

        Surface(
            color = MaterialTheme.colorScheme.background,
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            MarketSortBar(
                sortState = sortState,
                onSortClick = { column -> sortState = sortState.toggle(column) },
                hasFavoriteColumn = hasFavoriteColumn
            )
        }
    }
}
