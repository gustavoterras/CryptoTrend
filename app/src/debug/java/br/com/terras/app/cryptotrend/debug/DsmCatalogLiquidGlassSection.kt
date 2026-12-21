package br.com.terras.app.cryptotrend.debug

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import br.com.terras.app.cryptotrend.R
import br.com.terras.app.cryptotrend.core.dsm.R as DsmR
import br.com.terras.app.dsm.ui.annotation.ThemePreviews
import br.com.terras.app.dsm.ui.component.OdometerText
import br.com.terras.app.dsm.ui.component.OptionChipGroup
import br.com.terras.app.dsm.ui.component.OptionChipItem
import br.com.terras.app.dsm.ui.component.OptionChipLayout
import br.com.terras.app.dsm.ui.component.OptionChipSize
import br.com.terras.app.dsm.ui.component.OptionChipStyle
import br.com.terras.app.dsm.ui.component.TrendColor
import br.com.terras.app.dsm.ui.theme.DSMTheme
import br.com.terras.app.dsm.ui.theme.LocalIsDarkTheme
import br.com.terras.app.dsm.ui.theme.asMoneyStyle
import kotlinx.coroutines.delay
import java.util.Locale

@Composable
internal fun LiquidGlassCatalogSection(
    onCardTapped: (String) -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    var selectedBackdrop by rememberSaveable { mutableStateOf(GlassBackdropStyle.TWILIGHT) }
    var enableGlow by rememberSaveable { mutableStateOf(true) }
    var selectedRadiusDp by rememberSaveable { mutableIntStateOf(20) }
    val cornerRadius = selectedRadiusDp.dp

    // Interactive state for the native Liquid Glass DSM components
    var navIndex by rememberSaveable { mutableIntStateOf(0) }
    var balance by remember { mutableDoubleStateOf(48920.34) }
    var searchText by remember { mutableStateOf("") }
    var assetText by remember { mutableStateOf("Solana (SOL)") }
    var errorText by remember { mutableStateOf("invalid#") }
    var segOpIndex by rememberSaveable { mutableIntStateOf(0) }
    var segPeriodIndex by rememberSaveable { mutableIntStateOf(1) }
    var selectedNetworks by remember { mutableStateOf(setOf("All")) }
    var selectedTags by remember { mutableStateOf(setOf("Layer 1", "DeFi")) }
    var selectedSignal by rememberSaveable { mutableStateOf("BUY") }
    var selectedFreq by rememberSaveable { mutableStateOf("ONCE") }
    var isFav by rememberSaveable { mutableStateOf(true) }
    var isSearchOpen by rememberSaveable { mutableStateOf(false) }
    var activeSort by rememberSaveable { mutableStateOf("Price") }
    var selectedDonut by rememberSaveable { mutableStateOf("BTC") }
    var isRefreshing by remember { mutableStateOf(false) }

    LaunchedEffect(isRefreshing) {
        if (isRefreshing) {
            delay(1200L)
            isRefreshing = false
        }
    }

    val bgLabels = GlassBackdropStyle.entries.map { stringResource(it.labelRes) }
    val bgItems = remember(bgLabels) {
        GlassBackdropStyle.entries.mapIndexed { idx, style ->
            OptionChipItem(
                value = style,
                label = bgLabels[idx],
                testTag = "dsm_lg_bg_${style.name.lowercase(Locale.US)}"
            )
        }
    }
    val radiusItems = remember {
        listOf(14, 18, 20, 24).map { r ->
            OptionChipItem(value = r, label = "$r.dp", testTag = "dsm_lg_radius_$r")
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Controls header
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.dsm_sec_liquid_glass),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.weight(1f)
                )
                val stateLabel = stringResource(
                    if (enableGlow) R.string.dsm_state_on else R.string.dsm_state_off
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (enableGlow) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier
                        .padding(start = 8.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(role = Role.Switch) { enableGlow = !enableGlow }
                        .testTag("dsm_lg_glow_toggle")
                ) {
                    Text(
                        text = stringResource(R.string.dsm_lg_atmosphere_toggle, stateLabel),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (enableGlow) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.surface,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
                    )
                }
            }

            OptionChipGroup(
                items = bgItems,
                selectedValue = selectedBackdrop,
                onSelect = { selectedBackdrop = it },
                style = OptionChipStyle.SUBTLE,
                size = OptionChipSize.SMALL,
                layout = OptionChipLayout.SCROLLABLE
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.dsm_lg_radius_label),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OptionChipGroup(
                    items = radiusItems,
                    selectedValue = selectedRadiusDp,
                    onSelect = { selectedRadiusDp = it },
                    style = OptionChipStyle.SUBTLE,
                    size = OptionChipSize.SMALL,
                    layout = OptionChipLayout.SCROLLABLE
                )
            }
        }

        // Continuous procedural backdrop canvas hosting EVERY rebuilt native Liquid Glass component
        GlassBackdropCanvas(
            style = selectedBackdrop,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp)
                .clip(RoundedCornerShape(26.dp))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                // 1. Glass Navigation (StickyHeader & FloatBottomNav)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    GlassSectionHeader(title = stringResource(R.string.dsm_lg_sec_nav))
                    GlassStickyHeaderComponent(
                        title = stringResource(DsmR.string.nav_market),
                        cornerRadius = cornerRadius,
                        enableGlow = enableGlow,
                        onActionClick = { onCardTapped("Glass Search Header") }
                    )
                    GlassBottomNavComponent(
                        selectedIndex = navIndex,
                        onSelect = { navIndex = it },
                        enableGlow = enableGlow
                    )
                }

                // 2. Hero Balance & OdometerText with native Glass Buttons
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassSectionHeader(title = stringResource(R.string.dsm_lg_sec_hero))
                    val formatted = remember(balance) { String.format(Locale.US, "%,.2f", balance) }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .liquidGlassMaterial(
                                cornerRadius = (cornerRadius.value + 4f).dp,
                                isDark = isDark,
                                accentColor = MaterialTheme.colorScheme.scrim,
                                elevated = true,
                                enableGlow = enableGlow
                            )
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.dsm_lg_hero_balance_label),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "+4.18% 24h",
                                style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
                                fontWeight = FontWeight.Bold,
                                color = if (isDark) MaterialTheme.colorScheme.scrim else TrendColor.UP.textColor,
                                modifier = Modifier
                                    .liquidGlassMaterial(
                                        cornerRadius = 10.dp,
                                        isDark = isDark,
                                        tintColor = MaterialTheme.colorScheme.scrim,
                                        accentColor = MaterialTheme.colorScheme.scrim,
                                        tintedFillAlpha = if (isDark) 0.24f else 0.18f,
                                        enableGlow = enableGlow,
                                        shadowElevation = 0.dp
                                    )
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        OdometerText(
                            text = "$$formatted",
                            rawValue = balance,
                            style = MaterialTheme.typography.headlineMedium.asMoneyStyle(),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.surface
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            GlassActionButton(
                                text = "+$1,250",
                                tone = GlassButtonTone.NEON_GREEN,
                                enableGlow = enableGlow,
                                modifier = Modifier.weight(1f),
                                onClick = { balance += 1250.25 }
                            )
                            GlassActionButton(
                                text = "-$840",
                                tone = GlassButtonTone.FROSTED,
                                enableGlow = enableGlow,
                                modifier = Modifier.weight(1f),
                                onClick = { balance = (balance - 840.10).coerceAtLeast(0.0) }
                            )
                        }
                    }
                }

                // 3. Neon Progress Rings (real BlurMaskFilter)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassSectionHeader(
                        title = stringResource(R.string.dsm_lg_neon_rings_title),
                        subtitle = stringResource(R.string.dsm_lg_neon_rings_sub)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .liquidGlassMaterial(
                                cornerRadius = (cornerRadius.value + 2f).dp,
                                isDark = isDark,
                                accentColor = MaterialTheme.colorScheme.scrim,
                                elevated = true,
                                enableGlow = enableGlow
                            )
                            .padding(vertical = 14.dp, horizontal = 10.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        NeonBlurProgressRing(
                            progress = 0.75f,
                            centerText = "75",
                            label = stringResource(R.string.dsm_lg_ring_score),
                            primaryColor = MaterialTheme.colorScheme.scrim,
                            secondaryColor = MaterialTheme.colorScheme.inversePrimary,
                            useRealBlurGlow = enableGlow
                        )
                        NeonBlurProgressRing(
                            progress = 0.42f,
                            centerText = "42%",
                            label = stringResource(R.string.dsm_lg_ring_risk),
                            primaryColor = MaterialTheme.colorScheme.inversePrimary,
                            secondaryColor = MaterialTheme.colorScheme.error,
                            useRealBlurGlow = enableGlow
                        )
                        NeonBlurProgressRing(
                            progress = 0.92f,
                            centerText = "92",
                            label = stringResource(R.string.dsm_lg_ring_conf),
                            primaryColor = MaterialTheme.colorScheme.scrim,
                            secondaryColor = Color(0xFF38BDF8),
                            useRealBlurGlow = enableGlow
                        )
                    }
                }

                // 4. Live AGSL Refraction Demo
                LiveAgslNeonDemoBlock(
                    cornerRadius = cornerRadius,
                    enableGlow = enableGlow,
                    onToggleGlow = { enableGlow = !enableGlow }
                )

                // 5. Native Glass Buttons
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassSectionHeader(title = stringResource(R.string.dsm_lg_sec_buttons))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        GlassActionButton(
                            text = "Confirm",
                            tone = GlassButtonTone.NEON_GREEN,
                            enableGlow = enableGlow,
                            modifier = Modifier.weight(1f),
                            onClick = { onCardTapped("Glass Neon Green") }
                        )
                        GlassActionButton(
                            text = "SimBot +30%",
                            tone = GlassButtonTone.NEON_AMBER,
                            enableGlow = enableGlow,
                            modifier = Modifier.weight(1f),
                            onClick = { onCardTapped("Glass Neon Amber") }
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        GlassActionButton(
                            text = "Frosted",
                            tone = GlassButtonTone.FROSTED,
                            enableGlow = enableGlow,
                            modifier = Modifier.weight(1f),
                            onClick = { onCardTapped("Glass Frosted") }
                        )
                        GlassActionButton(
                            text = "Stop Loss",
                            tone = GlassButtonTone.DANGER,
                            enableGlow = enableGlow,
                            modifier = Modifier.weight(1f),
                            onClick = { onCardTapped("Glass Danger") }
                        )
                    }
                }

                // 6. Native Recessed Glass TextFields
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    GlassSectionHeader(title = stringResource(R.string.dsm_lg_sec_inputs))
                    GlassInputField(
                        value = searchText,
                        onValueChange = { searchText = it },
                        label = "Search Crypto",
                        placeholder = "Bitcoin, Solana, ETH...",
                        enableGlow = enableGlow,
                        leadingIcon = Icons.Filled.Search
                    )
                    GlassInputField(
                        value = assetText,
                        onValueChange = { assetText = it },
                        label = "Asset Name",
                        placeholder = "Enter asset",
                        enableGlow = enableGlow
                    )
                    GlassInputField(
                        value = errorText,
                        onValueChange = { errorText = it },
                        label = "Validation",
                        placeholder = "Alphanumeric tag",
                        isError = true,
                        helperText = "Use alphanumeric characters",
                        enableGlow = enableGlow
                    )
                }

                // 7. Native Sliding Glass Segmented Controls
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    GlassSectionHeader(title = stringResource(R.string.dsm_lg_sec_segmented))
                    GlassSegmentedControlComponent(
                        items = listOf("Flexible", "Dates", "Orders"),
                        selectedIndex = segOpIndex,
                        onSelect = { segOpIndex = it },
                        enableGlow = enableGlow,
                        accentColor = MaterialTheme.colorScheme.inversePrimary,
                        height = 50.dp
                    )
                    GlassSegmentedControlComponent(
                        items = listOf("1D", "7D", "30D", "90D", "1Y"),
                        selectedIndex = segPeriodIndex,
                        onSelect = { segPeriodIndex = it },
                        enableGlow = enableGlow,
                        accentColor = MaterialTheme.colorScheme.scrim,
                        height = 42.dp
                    )
                }

                // 8. Individual Floating Glass Chips
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    GlassSectionHeader(title = stringResource(R.string.dsm_lg_sec_chips))
                    GlassChipGroupComponent(
                        items = listOf("All", "ETH", "SOL", "BTC", "ARB"),
                        selectedItems = selectedNetworks,
                        onToggle = { selectedNetworks = setOf(it) },
                        enableGlow = enableGlow
                    )
                    GlassChipGroupComponent(
                        items = listOf("Layer 1", "DeFi", "RWA", "Stablecoins"),
                        selectedItems = selectedTags,
                        onToggle = { tag ->
                            selectedTags = if (tag in selectedTags) selectedTags - tag else selectedTags + tag
                        },
                        enableGlow = enableGlow,
                        showCheck = true
                    )
                }

                // 9. Native Glass Selection Tiles & Expandable Glass Dropdown
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    GlassSectionHeader(title = stringResource(R.string.dsm_lg_sec_tiles_dd))
                    GlassSelectionTilesComponent(
                        selectedSignal = selectedSignal,
                        onSelect = { selectedSignal = it },
                        cornerRadius = cornerRadius,
                        enableGlow = enableGlow
                    )
                    GlassDropdownComponent(
                        selectedValue = selectedFreq,
                        onSelect = { selectedFreq = it },
                        cornerRadius = cornerRadius,
                        enableGlow = enableGlow
                    )
                }

                // 10. Chromatic Floating Glass Action Orbs
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    GlassSectionHeader(title = stringResource(R.string.dsm_lg_sec_actions))
                    GlassChromaticActionsRow(
                        isFav = isFav,
                        onToggleFav = { isFav = !isFav },
                        onAddClick = { onCardTapped("Glass Add Orb") },
                        isSearchOpen = isSearchOpen,
                        onSearchClick = { isSearchOpen = !isSearchOpen },
                        onClearClick = { searchText = "" },
                        enableGlow = enableGlow
                    )
                }

                // 11. Native Glass Sort Rail
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassSectionHeader(title = stringResource(R.string.dsm_lg_sec_sort))
                    GlassSortBarComponent(
                        activeColumn = activeSort,
                        onSelectColumn = { activeSort = it },
                        enableGlow = enableGlow
                    )
                }

                // 12. Native Neon Glow Donut Chart + Glass Legend Pills
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassSectionHeader(title = stringResource(R.string.dsm_lg_sec_donut))
                    GlassDonutComponent(
                        selectedSymbol = selectedDonut,
                        onSelectSymbol = { selectedDonut = it },
                        cornerRadius = cornerRadius,
                        enableGlow = enableGlow
                    )
                }

                // 13. Native Glowing Neon Sparklines
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassSectionHeader(title = stringResource(R.string.dsm_lg_sec_spark))
                    val sparkRows = listOf(
                        Triple("UP (+4.2%)", MaterialTheme.colorScheme.scrim, listOf(10.0, 11.2, 10.8, 12.1, 13.0, 12.6, 14.5)),
                        Triple("DOWN (-3.1%)", MaterialTheme.colorScheme.error, listOf(14.5, 13.8, 14.1, 12.9, 12.2, 11.9, 10.8)),
                        Triple("FLAT (0.0%)", MaterialTheme.colorScheme.outline, listOf(12.0, 12.1, 11.9, 12.0, 12.05, 11.98, 12.0))
                    )
                    sparkRows.forEach { (label, col, prices) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .liquidGlassMaterial(
                                    cornerRadius = 16.dp,
                                    isDark = isDark,
                                    accentColor = col,
                                    enableGlow = enableGlow
                                )
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
                                fontWeight = FontWeight.Bold,
                                color = col
                            )
                            NeonSparkline(
                                prices = prices,
                                lineColor = col,
                                enableGlow = enableGlow,
                                modifier = Modifier
                                    .fillMaxWidth(0.55f)
                                    .padding(start = 8.dp)
                                    .height(26.dp)
                            )
                        }
                    }
                }

                // 14. Native Glass Coin Rows
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassSectionHeader(title = stringResource(R.string.dsm_lg_sec_coins))
                    GlassCoinRowComponent(
                        symbol = "BTC",
                        name = "Bitcoin",
                        rank = "#1",
                        price = "R$ 512.430",
                        change = "+3.42%",
                        trend = TrendColor.UP,
                        prices = listOf(492000.0, 498500.0, 496100.0, 504000.0, 509200.0, 512430.0),
                        accentColor = MaterialTheme.colorScheme.inversePrimary,
                        cornerRadius = cornerRadius,
                        enableGlow = enableGlow,
                        onClick = { onCardTapped("Bitcoin Glass") }
                    )
                    GlassCoinRowComponent(
                        symbol = "ETH",
                        name = "Ethereum",
                        rank = "#2",
                        price = "R$ 18.210",
                        change = "-2.15%",
                        trend = TrendColor.DOWN,
                        prices = listOf(18800.0, 18720.0, 18590.0, 18440.0, 18310.0, 18210.5),
                        accentColor = MaterialTheme.colorScheme.error,
                        cornerRadius = cornerRadius,
                        enableGlow = enableGlow,
                        onClick = { onCardTapped("Ethereum Glass") }
                    )
                    GlassCoinRowComponent(
                        symbol = "SOL",
                        name = "Solana",
                        rank = "#4",
                        price = "R$ 1.248",
                        change = "+6.85%",
                        trend = TrendColor.UP,
                        prices = listOf(1140.0, 1170.0, 1162.0, 1198.0, 1221.0, 1248.0),
                        accentColor = MaterialTheme.colorScheme.scrim,
                        cornerRadius = cornerRadius,
                        enableGlow = enableGlow,
                        onClick = { onCardTapped("Solana Glass") }
                    )
                }

                // 15. Native Glass Shimmer Loading Rows
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassSectionHeader(title = stringResource(R.string.dsm_lg_sec_shimmer))
                    GlassShimmerRowComponent(cornerRadius = cornerRadius, enableGlow = enableGlow)
                    GlassShimmerRowComponent(cornerRadius = cornerRadius, enableGlow = enableGlow)
                }

                // 16. Native Glass Refresh Pill
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassSectionHeader(title = stringResource(R.string.dsm_lg_sec_pull))
                    GlassRefreshPillComponent(
                        isRefreshing = isRefreshing,
                        onRefresh = { isRefreshing = true },
                        enableGlow = enableGlow
                    )
                }

                // 17. SimBot & News Glass Contrast Cards
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassSectionHeader(title = stringResource(R.string.dsm_lg_kpi_title))
                    GlassSimBotAndNewsShowcase(
                        cornerRadius = cornerRadius,
                        enableGlow = enableGlow,
                        onCardTapped = onCardTapped
                    )
                }
            }
        }
    }
}

@ThemePreviews
@Composable
private fun LiquidGlassCatalogSectionPreview() {
    DSMTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            LiquidGlassCatalogSection(onCardTapped = {})
        }
    }
}
