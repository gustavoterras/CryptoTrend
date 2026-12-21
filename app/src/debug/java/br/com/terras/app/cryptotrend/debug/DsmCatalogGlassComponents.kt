package br.com.terras.app.cryptotrend.debug

import android.graphics.BlurMaskFilter
import android.graphics.Paint
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import br.com.terras.app.cryptotrend.R
import br.com.terras.app.cryptotrend.core.dsm.R as DsmR
import br.com.terras.app.dsm.ui.component.ShimmerEffect
import br.com.terras.app.dsm.ui.component.TrendColor
import br.com.terras.app.dsm.ui.component.portfolioChartPalette
import br.com.terras.app.dsm.ui.theme.LocalIsDarkTheme
import br.com.terras.app.dsm.ui.theme.asMoneyStyle

/** 1. Floating Glass Top Header (rebuilt natively as Liquid Glass) */
@Composable
internal fun GlassStickyHeaderComponent(
    title: String,
    cornerRadius: Dp,
    enableGlow: Boolean,
    onActionClick: () -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val neonGreen = MaterialTheme.colorScheme.scrim

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlassMaterial(
                cornerRadius = cornerRadius,
                isDark = isDark,
                accentColor = neonGreen,
                elevated = true,
                enableGlow = enableGlow
            )
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(neonGreen)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.surface
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .liquidGlassMaterial(
                        cornerRadius = 19.dp,
                        isDark = isDark,
                        chromaticRim = true,
                        enableGlow = enableGlow,
                        shadowElevation = 4.dp
                    )
                    .clickable(role = Role.Button, onClick = onActionClick),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = "Search",
                    tint = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

/** 2. Floating Glass Capsule Bottom Nav with sliding convex glass pill indicator */
@Composable
internal fun GlassBottomNavComponent(
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    enableGlow: Boolean
) {
    val isDark = LocalIsDarkTheme.current
    val neonGreen = MaterialTheme.colorScheme.scrim
    val items = listOf(
        stringResource(DsmR.string.nav_market) to DsmR.drawable.storefront_24dp,
        stringResource(DsmR.string.nav_portfolio) to DsmR.drawable.ic_portfolio_24dp,
        stringResource(DsmR.string.nav_news) to DsmR.drawable.newspaper_24dp
    )

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
            .liquidGlassMaterial(
                cornerRadius = 32.dp,
                isDark = isDark,
                accentColor = neonGreen,
                elevated = true,
                enableGlow = enableGlow,
                shadowElevation = 14.dp
            )
            .padding(5.dp)
    ) {
        val tabWidth = maxWidth / items.size
        val pillOffset by animateDpAsState(
            targetValue = tabWidth * selectedIndex,
            animationSpec = spring(dampingRatio = 0.78f, stiffness = 420f),
            label = "glassNavThumb"
        )

        // Sliding convex glass active pill
        Box(
            modifier = Modifier
                .offset(x = pillOffset)
                .width(tabWidth)
                .fillMaxHeight()
                .liquidGlassMaterial(
                    cornerRadius = 27.dp,
                    isDark = isDark,
                    tintColor = neonGreen,
                    accentColor = neonGreen,
                    tintedFillAlpha = if (isDark) 0.24f else 0.20f,
                    elevated = true,
                    enableGlow = enableGlow,
                    shadowElevation = 6.dp
                )
        )

        Row(modifier = Modifier.fillMaxSize()) {
            items.forEachIndexed { idx, (label, iconRes) ->
                val selected = idx == selectedIndex
                val tint by animateColorAsState(
                    targetValue = if (selected) {
                        if (isDark) neonGreen else Color(0xFF005C36)
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    label = "navTint"
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(27.dp))
                        .clickable(role = Role.Tab) { onSelect(idx) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        painter = painterResource(id = iconRes),
                        contentDescription = label,
                        tint = tint,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = tint,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/** 3. Native Liquid Glass Buttons (NOT wrapping RippleButton!) */
internal enum class GlassButtonTone { FROSTED, NEON_GREEN, NEON_AMBER, DANGER }

@Composable
internal fun GlassActionButton(
    text: String,
    tone: GlassButtonTone,
    enableGlow: Boolean,
    modifier: Modifier = Modifier,
    height: Dp = 48.dp,
    onClick: () -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.96f else 1f, label = "glassBtnScale")

    val neonGreen = MaterialTheme.colorScheme.scrim
    val neonAmber = MaterialTheme.colorScheme.inversePrimary
    val neonRed = MaterialTheme.colorScheme.error

    val tintColor = when (tone) {
        GlassButtonTone.FROSTED -> null
        GlassButtonTone.NEON_GREEN -> neonGreen
        GlassButtonTone.NEON_AMBER -> neonAmber
        GlassButtonTone.DANGER -> neonRed
    }
    val textColor = when (tone) {
        GlassButtonTone.FROSTED -> MaterialTheme.colorScheme.surface
        GlassButtonTone.NEON_GREEN -> if (isDark) Color(0xFFE8FFF4) else Color(0xFF044A2C)
        GlassButtonTone.NEON_AMBER -> if (isDark) Color(0xFFFFF4DC) else Color(0xFF6B3E00)
        GlassButtonTone.DANGER -> if (isDark) Color(0xFFFFE4E7) else Color(0xFF7A1422)
    }

    Box(
        modifier = modifier
            .heightIn(min = 48.dp, max = height.coerceAtLeast(48.dp))
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .liquidGlassMaterial(
                cornerRadius = 24.dp,
                isDark = isDark,
                tintColor = tintColor,
                accentColor = tintColor ?: Color.White,
                tintedFillAlpha = if (isDark) 0.30f else 0.24f,
                elevated = tone != GlassButtonTone.FROSTED,
                enableGlow = enableGlow,
                shadowElevation = 8.dp
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = textColor,
            maxLines = 1
        )
    }
}

/** 4. Native Recessed Liquid Glass TextField */
@Composable
internal fun GlassInputField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String,
    enableGlow: Boolean,
    isError: Boolean = false,
    helperText: String? = null,
    leadingIcon: ImageVector? = null
) {
    val isDark = LocalIsDarkTheme.current
    val accent = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.scrim

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 6.dp)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 50.dp)
                .liquidGlassMaterial(
                    cornerRadius = 18.dp,
                    isDark = isDark,
                    accentColor = if (isError || value.isNotEmpty()) accent else Color.Transparent,
                    recessed = true,
                    enableGlow = enableGlow,
                    strokeWidth = if (isError) 1.5.dp else 1.1.dp
                )
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
            Box(modifier = Modifier.weight(1f)) {
                if (value.isEmpty()) {
                    Text(
                        text = placeholder,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.surface,
                        fontWeight = FontWeight.Medium
                    ),
                    cursorBrush = SolidColor(accent),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (value.isNotEmpty()) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "Clear",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(18.dp)
                        .clickable { onValueChange("") }
                )
            }
        }
        if (!helperText.isNullOrBlank()) {
            Text(
                text = helperText,
                style = MaterialTheme.typography.labelSmall,
                color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 6.dp)
            )
        }
    }
}

/** 5. Native Liquid Glass SegmentedControl (Flexible | Dates style from Screenshot 2!) */
@Composable
internal fun GlassSegmentedControlComponent(
    items: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    enableGlow: Boolean,
    accentColor: Color? = null,
    height: Dp = 48.dp
) {
    val isDark = LocalIsDarkTheme.current
    val accent = accentColor ?: MaterialTheme.colorScheme.scrim

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(height)
            .liquidGlassMaterial(
                cornerRadius = height / 2,
                isDark = isDark,
                recessed = true,
                enableGlow = enableGlow
            )
            .padding(4.dp)
    ) {
        val segWidth = maxWidth / items.size
        val thumbOffset by animateDpAsState(
            targetValue = segWidth * selectedIndex,
            animationSpec = spring(dampingRatio = 0.78f, stiffness = 420f),
            label = "glassSegThumb"
        )

        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .width(segWidth)
                .fillMaxHeight()
                .liquidGlassMaterial(
                    cornerRadius = (height - 8.dp) / 2,
                    isDark = isDark,
                    accentColor = accent,
                    elevated = true,
                    enableGlow = enableGlow,
                    shadowElevation = 6.dp
                )
        )

        Row(modifier = Modifier.fillMaxSize()) {
            items.forEachIndexed { idx, label ->
                val selected = idx == selectedIndex
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(height / 2))
                        .clickable(role = Role.Tab) { onSelect(idx) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/** 6. Individual Liquid Glass Chips (single & multi-select) */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GlassChipGroupComponent(
    items: List<String>,
    selectedItems: Set<String>,
    onToggle: (String) -> Unit,
    enableGlow: Boolean,
    showCheck: Boolean = false
) {
    val isDark = LocalIsDarkTheme.current
    val neonGreen = MaterialTheme.colorScheme.scrim

    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        items.forEach { label ->
            val selected = label in selectedItems
            Row(
                modifier = Modifier
                    .heightIn(min = 40.dp)
                    .liquidGlassMaterial(
                        cornerRadius = 20.dp,
                        isDark = isDark,
                        tintColor = if (selected) neonGreen else null,
                        accentColor = if (selected) neonGreen else Color.Transparent,
                        tintedFillAlpha = if (isDark) 0.28f else 0.22f,
                        elevated = selected,
                        enableGlow = enableGlow,
                        shadowElevation = if (selected) 8.dp else 3.dp
                    )
                    .clickable(role = Role.Checkbox) { onToggle(label) }
                    .padding(horizontal = 14.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (selected) {
                    if (showCheck) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = null,
                            tint = if (isDark) neonGreen else Color(0xFF005C36),
                            modifier = Modifier.size(14.dp)
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(neonGreen)
                        )
                    }
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = if (selected) {
                        if (isDark) Color(0xFFE8FFF4) else Color(0xFF044A2C)
                    } else {
                        MaterialTheme.colorScheme.surface
                    }
                )
            }
        }
    }
}

/** 7. Native 2x2 Liquid Glass Selection Tiles */
@Composable
internal fun GlassSelectionTilesComponent(
    selectedSignal: String,
    onSelect: (String) -> Unit,
    cornerRadius: Dp,
    enableGlow: Boolean
) {
    val isDark = LocalIsDarkTheme.current
    val up = MaterialTheme.colorScheme.scrim
    val down = MaterialTheme.colorScheme.error
    val tiles = listOf(
        Triple("BUY", "Buy", "≥ +22") to up,
        Triple("STRONG_BUY", "Strong Buy", "≥ +55") to up,
        Triple("SELL", "Sell", "≤ -22") to down,
        Triple("STRONG_SELL", "Strong Sell", "≤ -55") to down
    )

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        tiles.chunked(2).forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                rowItems.forEach { (data, accent) ->
                    val (key, title, threshold) = data
                    val selected = key == selectedSignal
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .liquidGlassMaterial(
                                cornerRadius = cornerRadius,
                                isDark = isDark,
                                tintColor = if (selected) accent else null,
                                accentColor = if (selected) accent else Color.Transparent,
                                tintedFillAlpha = if (isDark) 0.24f else 0.18f,
                                elevated = selected,
                                enableGlow = enableGlow,
                                strokeWidth = if (selected) 1.5.dp else 1.dp
                            )
                            .clickable(role = Role.RadioButton) { onSelect(key) }
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.surface
                        )
                        Text(
                            text = threshold,
                            style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
                            fontWeight = FontWeight.SemiBold,
                            color = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

/** 8. Native Expandable Liquid Glass Dropdown */
@Composable
internal fun GlassDropdownComponent(
    selectedValue: String,
    onSelect: (String) -> Unit,
    cornerRadius: Dp,
    enableGlow: Boolean
) {
    val isDark = LocalIsDarkTheme.current
    val neonGreen = MaterialTheme.colorScheme.scrim
    var expanded by remember { mutableStateOf(false) }
    val options = listOf(
        "ONCE" to "Only once",
        "DAILY" to "Once a day",
        "ALWAYS" to "Always"
    )
    val selectedLabel = options.firstOrNull { it.first == selectedValue }?.second ?: "Only once"

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 50.dp)
                .liquidGlassMaterial(
                    cornerRadius = cornerRadius,
                    isDark = isDark,
                    accentColor = if (expanded) neonGreen else Color.Transparent,
                    elevated = expanded,
                    enableGlow = enableGlow
                )
                .clickable(role = Role.Button) { expanded = !expanded }
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "Alert frequency",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = selectedLabel,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.surface
                )
            }
            Icon(
                imageVector = Icons.Filled.KeyboardArrowDown,
                contentDescription = "Expand",
                tint = MaterialTheme.colorScheme.surface
            )
        }
        AnimatedVisibility(visible = expanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlassMaterial(
                        cornerRadius = cornerRadius,
                        isDark = isDark,
                        accentColor = neonGreen,
                        elevated = true,
                        enableGlow = enableGlow,
                        shadowElevation = 12.dp
                    )
                    .padding(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                options.forEach { (key, label) ->
                    val selected = key == selectedValue
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .then(
                                if (selected) {
                                    Modifier.background(neonGreen.copy(alpha = if (isDark) 0.20f else 0.16f))
                                } else {
                                    Modifier
                                }
                            )
                            .clickable {
                                onSelect(key)
                                expanded = false
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = MaterialTheme.colorScheme.surface
                        )
                        if (selected) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = null,
                                tint = neonGreen,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 9. Chromatic Floating Liquid Glass Icon Orbs (Screenshot 2 paper-plane style!) */
@Composable
internal fun GlassChromaticActionsRow(
    isFav: Boolean,
    onToggleFav: () -> Unit,
    onAddClick: () -> Unit,
    isSearchOpen: Boolean,
    onSearchClick: () -> Unit,
    onClearClick: () -> Unit,
    enableGlow: Boolean
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        GlassChromaticOrb(
            icon = if (isFav) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
            cd = "Favorite",
            accent = MaterialTheme.colorScheme.inversePrimary,
            active = isFav,
            enableGlow = enableGlow,
            onClick = onToggleFav
        )
        GlassChromaticOrb(
            icon = Icons.Filled.Add,
            cd = "Add",
            accent = MaterialTheme.colorScheme.scrim,
            active = true,
            enableGlow = enableGlow,
            onClick = onAddClick
        )
        GlassChromaticOrb(
            icon = Icons.Filled.Search,
            cd = "Search",
            accent = Color(0xFF60A5FA),
            active = isSearchOpen,
            enableGlow = enableGlow,
            onClick = onSearchClick
        )
        GlassChromaticOrb(
            icon = Icons.Filled.Close,
            cd = "Clear",
            accent = MaterialTheme.colorScheme.error,
            active = false,
            enableGlow = enableGlow,
            onClick = onClearClick
        )
    }
}

@Composable
private fun GlassChromaticOrb(
    icon: ImageVector,
    cd: String,
    accent: Color,
    active: Boolean,
    enableGlow: Boolean,
    onClick: () -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.90f else 1f, label = "orbScale")

    Box(
        modifier = Modifier
            .size(58.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .liquidGlassMaterial(
                cornerRadius = 29.dp,
                isDark = isDark,
                tintColor = if (active) accent else null,
                accentColor = accent,
                tintedFillAlpha = if (isDark) 0.24f else 0.18f,
                elevated = true,
                chromaticRim = true,
                enableGlow = enableGlow,
                strokeWidth = 1.65.dp,
                shadowElevation = 10.dp
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = cd,
            tint = if (active && isDark) accent else MaterialTheme.colorScheme.surface,
            modifier = Modifier.size(22.dp)
        )
    }
}

/** 10. Native Liquid Glass Market Sort Rail */
@Composable
internal fun GlassSortBarComponent(
    activeColumn: String,
    onSelectColumn: (String) -> Unit,
    enableGlow: Boolean
) {
    val isDark = LocalIsDarkTheme.current
    val neonGreen = MaterialTheme.colorScheme.scrim
    val columns = listOf("Asset", "Price", "24h", "Vol")

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlassMaterial(
                cornerRadius = 16.dp,
                isDark = isDark,
                recessed = true,
                enableGlow = enableGlow
            )
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        columns.forEach { col ->
            val active = col == activeColumn
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 38.dp)
                    .then(
                        if (active) {
                            Modifier.liquidGlassMaterial(
                                cornerRadius = 12.dp,
                                isDark = isDark,
                                tintColor = neonGreen,
                                accentColor = neonGreen,
                                tintedFillAlpha = if (isDark) 0.22f else 0.16f,
                                enableGlow = enableGlow,
                                shadowElevation = 4.dp
                            )
                        } else {
                            Modifier
                        }
                    )
                    .clickable { onSelectColumn(col) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (active) "$col ↓" else col,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                    color = if (active) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/** 11. Native Glowing Neon Donut + Glass Legend Pills */
@Composable
internal fun GlassDonutComponent(
    selectedSymbol: String,
    onSelectSymbol: (String) -> Unit,
    cornerRadius: Dp,
    enableGlow: Boolean
) {
    val isDark = LocalIsDarkTheme.current
    val neonGreen = MaterialTheme.colorScheme.scrim
    val neonAmber = MaterialTheme.colorScheme.inversePrimary
    val basePalette = portfolioChartPalette()
    val data = listOf(
        Triple("BTC", 52f, neonAmber),
        Triple("ETH", 28f, Color(0xFF38BDF8)),
        Triple("SOL", 14f, neonGreen),
        Triple("LINK", 6f, basePalette.getOrElse(3) { Color(0xFFA78BFA) })
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlassMaterial(
                cornerRadius = cornerRadius,
                isDark = isDark,
                elevated = true,
                enableGlow = enableGlow
            )
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            modifier = Modifier.size(120.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokeBase = 14.dp.toPx()
                val inset = 12.dp.toPx()
                val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
                var startAngle = -90f
                data.forEach { (sym, pct, col) ->
                    val sweep = (pct / 100f) * 360f - 4f
                    val selected = sym == selectedSymbol
                    if (enableGlow && selected) {
                        val glowArgb = col.copy(alpha = if (isDark) 0.72f else 0.40f).toArgb()
                        val blurPx = 8.dp.toPx()
                        drawIntoCanvas { c ->
                            val p = Paint().apply {
                                isAntiAlias = true
                                style = Paint.Style.STROKE
                                strokeWidth = strokeBase * 1.4f
                                strokeCap = Paint.Cap.ROUND
                                color = glowArgb
                                maskFilter = BlurMaskFilter(blurPx, BlurMaskFilter.Blur.NORMAL)
                            }
                            c.nativeCanvas.drawArc(inset, inset, inset + arcSize.width, inset + arcSize.height, startAngle, sweep, false, p)
                        }
                    }
                    drawArc(
                        color = col.copy(alpha = if (selected) 1f else 0.62f),
                        startAngle = startAngle,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(width = if (selected) strokeBase + 3.dp.toPx() else strokeBase, cap = StrokeCap.Butt)
                    )
                    startAngle += (pct / 100f) * 360f
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = selectedSymbol,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.surface
                )
                Text(
                    text = "${data.first { it.first == selectedSymbol }.second.toInt()}%",
                    style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            data.forEach { (sym, pct, col) ->
                val selected = sym == selectedSymbol
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .liquidGlassMaterial(
                            cornerRadius = 12.dp,
                            isDark = isDark,
                            tintColor = if (selected) col else null,
                            accentColor = if (selected) col else Color.Transparent,
                            tintedFillAlpha = if (isDark) 0.20f else 0.16f,
                            elevated = selected,
                            enableGlow = enableGlow,
                            shadowElevation = if (selected) 4.dp else 0.dp
                        )
                        .clickable { onSelectSymbol(sym) }
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(col)
                        )
                        Text(
                            text = sym,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.surface
                        )
                    }
                    Text(
                        text = "${pct.toInt()}%",
                        style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

/** 12. Glowing Neon Sparkline Canvas */
@Composable
internal fun NeonSparkline(
    prices: List<Double>,
    lineColor: Color,
    enableGlow: Boolean,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkTheme.current
    Canvas(modifier = modifier) {
        if (prices.size < 2) return@Canvas
        val min = prices.minOrNull() ?: return@Canvas
        val max = prices.maxOrNull() ?: return@Canvas
        val range = (max - min).takeIf { it > 0.0 } ?: 1.0
        val pad = 4.dp.toPx()
        val w = size.width
        val h = size.height - pad * 2f
        val path = Path().apply {
            prices.forEachIndexed { idx, p ->
                val x = w * (idx.toFloat() / (prices.size - 1))
                val y = pad + h * (1f - ((p - min) / range).toFloat())
                if (idx == 0) moveTo(x, y) else lineTo(x, y)
            }
        }
        if (enableGlow) {
            drawPath(
                path = path,
                color = lineColor.copy(alpha = if (isDark) 0.42f else 0.25f),
                style = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round)
            )
        }
        drawPath(
            path = path,
            color = lineColor,
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
        )
    }
}

/** 13. Native Liquid Glass Coin Row (with glass avatar orb + neon sparkline + glass % pill) */
@Composable
internal fun GlassCoinRowComponent(
    symbol: String,
    name: String,
    rank: String,
    price: String,
    change: String,
    trend: TrendColor,
    prices: List<Double>,
    accentColor: Color,
    cornerRadius: Dp,
    enableGlow: Boolean,
    onClick: () -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val sparkColor = when (trend) {
        TrendColor.UP -> MaterialTheme.colorScheme.scrim
        TrendColor.DOWN -> MaterialTheme.colorScheme.error
        TrendColor.FLAT, TrendColor.NONE -> MaterialTheme.colorScheme.outline
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlassMaterial(
                cornerRadius = cornerRadius,
                isDark = isDark,
                accentColor = accentColor,
                enableGlow = enableGlow
            )
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1.35f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .liquidGlassMaterial(
                        cornerRadius = 18.dp,
                        isDark = isDark,
                        tintColor = accentColor,
                        accentColor = accentColor,
                        tintedFillAlpha = if (isDark) 0.22f else 0.18f,
                        enableGlow = enableGlow,
                        shadowElevation = 4.dp
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = symbol.take(1),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = accentColor
                )
            }
            Column {
                Text(
                    text = "$symbol / USDT",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.surface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "$rank  $name",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        NeonSparkline(
            prices = prices,
            lineColor = sparkColor,
            enableGlow = enableGlow,
            modifier = Modifier
                .width(62.dp)
                .height(26.dp)
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 6.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = price,
                style = MaterialTheme.typography.bodyMedium.asMoneyStyle(),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.surface,
                maxLines = 1
            )
            Box(
                modifier = Modifier
                    .liquidGlassMaterial(
                        cornerRadius = 8.dp,
                        isDark = isDark,
                        tintColor = sparkColor,
                        accentColor = sparkColor,
                        tintedFillAlpha = if (isDark) 0.22f else 0.16f,
                        enableGlow = enableGlow,
                        shadowElevation = 0.dp
                    )
                    .padding(horizontal = 7.dp, vertical = 2.dp)
            ) {
                Text(
                    text = change,
                    style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
                    fontWeight = FontWeight.Bold,
                    color = if (isDark) sparkColor else trend.textColor
                )
            }
        }
    }
}

/** 14. Native Liquid Glass Shimmer Skeleton Row */
@Composable
internal fun GlassShimmerRowComponent(cornerRadius: Dp, enableGlow: Boolean) {
    val isDark = LocalIsDarkTheme.current
    val brush = ShimmerEffect(showShimmer = true)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlassMaterial(
                cornerRadius = cornerRadius,
                isDark = isDark,
                enableGlow = enableGlow
            )
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(brush)
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.55f)
                    .height(12.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(brush)
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.32f)
                    .height(9.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(brush)
            )
        }
        Box(
            modifier = Modifier
                .width(64.dp)
                .height(22.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(brush)
        )
    }
}

/** 15. Native Liquid Glass Pull-to-Refresh Pill */
@Composable
internal fun GlassRefreshPillComponent(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    enableGlow: Boolean
) {
    val isDark = LocalIsDarkTheme.current
    val neonGreen = MaterialTheme.colorScheme.scrim

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlassMaterial(
                cornerRadius = 24.dp,
                isDark = isDark,
                tintColor = if (isRefreshing) neonGreen else null,
                accentColor = neonGreen,
                elevated = true,
                enableGlow = enableGlow
            )
            .clickable(role = Role.Button, onClick = onRefresh)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isRefreshing) {
            CircularProgressIndicator(
                color = neonGreen,
                strokeWidth = 2.5.dp,
                modifier = Modifier.size(18.dp)
            )
        } else {
            Icon(
                imageVector = Icons.Filled.Refresh,
                contentDescription = "Refresh",
                tint = neonGreen,
                modifier = Modifier.size(18.dp)
            )
        }
        Text(
            text = if (isRefreshing) "  Updating live prices..." else "  Tap to simulate glass refresh",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.surface
        )
    }
}

/** 16. SimBot Active & Editorial News Glass Cards */
@Composable
internal fun GlassSimBotAndNewsShowcase(
    cornerRadius: Dp,
    enableGlow: Boolean,
    onCardTapped: (String) -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val neonGreen = MaterialTheme.colorScheme.scrim
    val neonAmber = MaterialTheme.colorScheme.inversePrimary
    val amberInk = if (isDark) neonAmber else Color(0xFF7A4500)

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // SimBot signal card
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .liquidGlassMaterial(
                    cornerRadius = cornerRadius,
                    isDark = isDark,
                    accentColor = neonAmber,
                    elevated = true,
                    enableGlow = enableGlow
                )
                .clickable { onCardTapped("SimBot Glass") }
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(neonGreen)
                    )
                    Text(
                        text = stringResource(R.string.dsm_lg_simbot_badge),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = neonGreen
                    )
                }
                Text(
                    text = "SOL  LONG  •  Score 84/100",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.surface
                )
                Text(
                    text = "Entry $214.20  •  SL $208.50  •  TP $232.00",
                    style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Box(
                modifier = Modifier
                    .liquidGlassMaterial(
                        cornerRadius = 12.dp,
                        isDark = isDark,
                        tintColor = neonAmber,
                        accentColor = neonAmber,
                        tintedFillAlpha = if (isDark) 0.26f else 0.22f,
                        enableGlow = enableGlow,
                        shadowElevation = 4.dp
                    )
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Text(
                    text = "+30%",
                    style = MaterialTheme.typography.titleSmall.asMoneyStyle(),
                    fontWeight = FontWeight.ExtraBold,
                    color = amberInk
                )
            }
        }

        // News card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .liquidGlassMaterial(
                    cornerRadius = cornerRadius,
                    isDark = isDark,
                    accentColor = neonGreen,
                    elevated = true,
                    enableGlow = enableGlow
                )
                .clickable { onCardTapped("News Glass") }
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(
                                neonGreen.copy(alpha = 0.36f),
                                neonAmber.copy(alpha = 0.30f)
                            )
                        )
                    )
            )
            Text(
                text = stringResource(R.string.dsm_lg_news_title),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.surface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = stringResource(R.string.dsm_lg_news_cta),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                textDecoration = TextDecoration.Underline,
                color = neonGreen,
                modifier = Modifier.align(Alignment.End)
            )
        }
    }
}
