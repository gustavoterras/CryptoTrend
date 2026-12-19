package br.com.terras.app.dsm.ui.component

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.terras.app.dsm.ui.annotation.ThemePreviews
import br.com.terras.app.dsm.ui.theme.DSMTheme
import br.com.terras.app.dsm.ui.theme.asMoneyStyle

/**
 * Data model for an option inside [OptionChipGroup] or [FilterChipGroup].
 */
@Immutable
data class OptionChipItem<T>(
    val value: T,
    val label: String,
    @DrawableRes val iconRes: Int? = null,
    val badge: String? = null,
    val contentColor: Color? = null,
    val testTag: String? = null,
    val enabled: Boolean = true
)

/**
 * Visual hierarchy styles intentionally designed to complement [SegmentedControl]
 * without repeating its heavy solid emerald capsule:
 * - [SUBTLE]: Tinted emerald surface (`secondaryContainer`) + crisp border when active. Default companion directly under a [SegmentedControl].
 * - [OUTLINED]: Transparent hairline chips that highlight only border/text when selected. Best for quick presets (e.g. `-10%`, `+5%`).
 * - [TONAL]: Soft filled pills (`tertiary` -> `secondaryContainer`) for category bars and dense filter lists.
 */
enum class OptionChipStyle {
    SUBTLE,
    OUTLINED,
    TONAL
}

/**
 * Arrangement strategy for [OptionChipGroup] and [FilterChipGroup].
 */
enum class OptionChipLayout {
    EQUAL_WIDTH,
    SCROLLABLE,
    WRAP
}

/**
 * Visual density tiers for chips. Touch targets are always kept at >= `48.dp`.
 */
enum class OptionChipSize(
    val minHeight: Dp,
    val horizontalPadding: Dp,
    val verticalPadding: Dp,
    val cornerRadius: Dp
) {
    SMALL(
        minHeight = 32.dp,
        horizontalPadding = 10.dp,
        verticalPadding = 5.dp,
        cornerRadius = 9.dp
    ),
    MEDIUM(
        minHeight = 38.dp,
        horizontalPadding = 14.dp,
        verticalPadding = 8.dp,
        cornerRadius = 10.dp
    )
}

/**
 * Visual shape for chips. Defaults to [ROUNDED] so chips contrast cleanly
 * when paired directly beneath a full-capsule [SegmentedControl].
 */
enum class OptionChipShape {
    ROUNDED,
    PILL
}

/**
 * Single-selection chip strip designed as a lighter visual companion to [SegmentedControl]
 * (for nested sub-options, quick presets, and category filter bars).
 */
@Composable
fun <T> OptionChipGroup(
    items: List<OptionChipItem<T>>,
    selectedValue: T?,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    style: OptionChipStyle = OptionChipStyle.SUBTLE,
    layout: OptionChipLayout = OptionChipLayout.EQUAL_WIDTH,
    size: OptionChipSize = OptionChipSize.MEDIUM,
    chipShape: OptionChipShape = OptionChipShape.ROUNDED,
    showSelectionDot: Boolean = false,
    useMoneyStyle: Boolean = false,
    itemSpacing: Dp = 8.dp,
    enabled: Boolean = true
) {
    ChipGroupContainer(
        items = items,
        isItemSelected = { it == selectedValue },
        onItemClick = onSelect,
        role = Role.RadioButton,
        style = style,
        layout = layout,
        size = size,
        chipShape = chipShape,
        indicatorMode = if (showSelectionDot) ChipIndicatorMode.DOT else ChipIndicatorMode.NONE,
        useMoneyStyle = useMoneyStyle,
        itemSpacing = itemSpacing,
        enabled = enabled,
        modifier = modifier
    )
}

/**
 * Multi-selection chip group with animated check indicators for combinable filters
 * (networks, asset classes, tags, etc.).
 */
@Composable
fun <T> FilterChipGroup(
    items: List<OptionChipItem<T>>,
    selectedValues: Set<T>,
    onToggle: (T) -> Unit,
    modifier: Modifier = Modifier,
    style: OptionChipStyle = OptionChipStyle.SUBTLE,
    layout: OptionChipLayout = OptionChipLayout.WRAP,
    size: OptionChipSize = OptionChipSize.MEDIUM,
    chipShape: OptionChipShape = OptionChipShape.ROUNDED,
    showCheckmark: Boolean = true,
    itemSpacing: Dp = 8.dp,
    enabled: Boolean = true
) {
    ChipGroupContainer(
        items = items,
        isItemSelected = { it in selectedValues },
        onItemClick = onToggle,
        role = Role.Checkbox,
        style = style,
        layout = layout,
        size = size,
        chipShape = chipShape,
        indicatorMode = if (showCheckmark) ChipIndicatorMode.CHECK else ChipIndicatorMode.NONE,
        useMoneyStyle = false,
        itemSpacing = itemSpacing,
        enabled = enabled,
        modifier = modifier
    )
}

private enum class ChipIndicatorMode {
    NONE,
    DOT,
    CHECK
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> ChipGroupContainer(
    items: List<OptionChipItem<T>>,
    isItemSelected: (T) -> Boolean,
    onItemClick: (T) -> Unit,
    role: Role,
    style: OptionChipStyle,
    layout: OptionChipLayout,
    size: OptionChipSize,
    chipShape: OptionChipShape,
    indicatorMode: ChipIndicatorMode,
    useMoneyStyle: Boolean,
    itemSpacing: Dp,
    enabled: Boolean,
    modifier: Modifier = Modifier
) {
    val shape: Shape = when (chipShape) {
        OptionChipShape.ROUNDED -> RoundedCornerShape(size.cornerRadius)
        OptionChipShape.PILL -> CircleShape
    }

    when (layout) {
        OptionChipLayout.EQUAL_WIDTH -> {
            Row(
                modifier = modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(itemSpacing),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items.forEach { item ->
                    OptionChipCell(
                        item = item,
                        isSelected = isItemSelected(item.value),
                        groupEnabled = enabled,
                        role = role,
                        style = style,
                        size = size,
                        shape = shape,
                        fillAvailableWidth = true,
                        indicatorMode = indicatorMode,
                        useMoneyStyle = useMoneyStyle,
                        onClick = { onItemClick(item.value) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        OptionChipLayout.SCROLLABLE -> {
            Row(
                modifier = modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(itemSpacing),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items.forEach { item ->
                    OptionChipCell(
                        item = item,
                        isSelected = isItemSelected(item.value),
                        groupEnabled = enabled,
                        role = role,
                        style = style,
                        size = size,
                        shape = shape,
                        fillAvailableWidth = false,
                        indicatorMode = indicatorMode,
                        useMoneyStyle = useMoneyStyle,
                        onClick = { onItemClick(item.value) }
                    )
                }
            }
        }

        OptionChipLayout.WRAP -> {
            FlowRow(
                modifier = modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(itemSpacing),
                verticalArrangement = Arrangement.spacedBy(0.dp)
            ) {
                items.forEach { item ->
                    OptionChipCell(
                        item = item,
                        isSelected = isItemSelected(item.value),
                        groupEnabled = enabled,
                        role = role,
                        style = style,
                        size = size,
                        shape = shape,
                        fillAvailableWidth = false,
                        indicatorMode = indicatorMode,
                        useMoneyStyle = useMoneyStyle,
                        onClick = { onItemClick(item.value) }
                    )
                }
            }
        }
    }
}

@Composable
private fun <T> OptionChipCell(
    item: OptionChipItem<T>,
    isSelected: Boolean,
    groupEnabled: Boolean,
    role: Role,
    style: OptionChipStyle,
    size: OptionChipSize,
    shape: Shape,
    fillAvailableWidth: Boolean,
    indicatorMode: ChipIndicatorMode,
    useMoneyStyle: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isEnabled = groupEnabled && item.enabled
    val interactionSource = remember { MutableInteractionSource() }

    val customAccent = item.contentColor

    val targetContainerColor = when (style) {
        OptionChipStyle.SUBTLE -> if (isSelected) {
            customAccent?.copy(alpha = 0.14f) ?: MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.primary
        }

        OptionChipStyle.OUTLINED -> if (isSelected && customAccent != null) {
            customAccent.copy(alpha = 0.12f)
        } else {
            Color.Transparent
        }

        OptionChipStyle.TONAL -> if (isSelected) {
            customAccent?.copy(alpha = 0.16f) ?: MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.tertiary
        }
    }

    val targetBorderColor = when (style) {
        OptionChipStyle.SUBTLE -> if (isSelected) {
            customAccent ?: MaterialTheme.colorScheme.scrim
        } else {
            MaterialTheme.colorScheme.outlineVariant
        }

        OptionChipStyle.OUTLINED -> if (isSelected) {
            customAccent ?: MaterialTheme.colorScheme.scrim
        } else {
            MaterialTheme.colorScheme.outlineVariant
        }

        OptionChipStyle.TONAL -> if (isSelected) {
            (customAccent ?: MaterialTheme.colorScheme.scrim).copy(alpha = 0.55f)
        } else {
            Color.Transparent
        }
    }

    val targetContentColor = customAccent ?: when (style) {
        OptionChipStyle.SUBTLE,
        OptionChipStyle.TONAL -> if (isSelected) {
            MaterialTheme.colorScheme.onSecondaryContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        }

        OptionChipStyle.OUTLINED -> if (isSelected) {
            MaterialTheme.colorScheme.onSecondaryContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        }
    }

    val borderWidth = if (style == OptionChipStyle.OUTLINED && isSelected) 1.5.dp else 1.dp

    val animatedContainerColor by animateColorAsState(
        targetValue = targetContainerColor,
        animationSpec = tween(durationMillis = 180),
        label = "optionChipContainerColor"
    )
    val animatedBorderColor by animateColorAsState(
        targetValue = targetBorderColor,
        animationSpec = tween(durationMillis = 180),
        label = "optionChipBorderColor"
    )
    val animatedContentColor by animateColorAsState(
        targetValue = targetContentColor,
        animationSpec = tween(durationMillis = 180),
        label = "optionChipContentColor"
    )

    val baseTextStyle = when (size) {
        OptionChipSize.SMALL -> MaterialTheme.typography.labelSmall
        OptionChipSize.MEDIUM -> MaterialTheme.typography.labelMedium
    }
    val textStyle = if (useMoneyStyle) baseTextStyle.asMoneyStyle() else baseTextStyle
    val iconSize = when (size) {
        OptionChipSize.SMALL -> 14.dp
        OptionChipSize.MEDIUM -> 16.dp
    }
    val badgeFontSize = when (size) {
        OptionChipSize.SMALL -> 9.sp
        OptionChipSize.MEDIUM -> 10.sp
    }

    val outerModifier = modifier
        .then(if (!isEnabled) Modifier.alpha(0.50f) else Modifier)
        .then(
            if (fillAvailableWidth) {
                Modifier.heightIn(min = 48.dp)
            } else {
                Modifier.minimumInteractiveComponentSize()
            }
        )
        .clickable(
            interactionSource = interactionSource,
            indication = null,
            enabled = isEnabled,
            role = role,
            onClick = onClick
        )
        .semantics { selected = isSelected }
        .then(if (item.testTag != null) Modifier.testTag(item.testTag) else Modifier)

    val visualModifier = if (fillAvailableWidth) {
        Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = size.minHeight)
    } else {
        Modifier.defaultMinSize(minWidth = 48.dp, minHeight = size.minHeight)
    }

    Box(
        modifier = outerModifier,
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = visualModifier
                .clip(shape)
                .background(animatedContainerColor)
                .border(BorderStroke(borderWidth, animatedBorderColor), shape)
                .indication(interactionSource, LocalIndication.current)
                .padding(horizontal = size.horizontalPadding, vertical = size.verticalPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
        ) {
            if (indicatorMode != ChipIndicatorMode.NONE) {
                AnimatedVisibility(
                    visible = isSelected,
                    enter = fadeIn(tween(150)) + expandHorizontally(
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMedium
                        )
                    ),
                    exit = fadeOut(tween(120)) + shrinkHorizontally(tween(140))
                ) {
                    when (indicatorMode) {
                        ChipIndicatorMode.CHECK -> {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = null,
                                tint = animatedContentColor,
                                modifier = Modifier.size(iconSize)
                            )
                        }

                        ChipIndicatorMode.DOT -> {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.scrim)
                            )
                        }

                        ChipIndicatorMode.NONE -> Unit
                    }
                }
            }

            if (item.iconRes != null) {
                Icon(
                    painter = painterResource(id = item.iconRes),
                    contentDescription = null,
                    tint = animatedContentColor,
                    modifier = Modifier.size(iconSize)
                )
            }

            Text(
                text = item.label,
                style = textStyle,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                color = animatedContentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                softWrap = false
            )

            if (item.badge != null) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(
                            if (isSelected) {
                                MaterialTheme.colorScheme.scrim.copy(alpha = 0.18f)
                            } else {
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                            }
                        )
                        .padding(horizontal = 5.dp, vertical = 1.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = item.badge,
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = badgeFontSize,
                        fontWeight = FontWeight.Bold,
                        color = animatedContentColor,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@ThemePreviews
@Composable
private fun OptionChipGroupPreview() {
    var opIndex by remember { mutableStateOf(2) }
    var subDir by remember { mutableStateOf("in") }
    var preset by remember { mutableStateOf("+5%") }
    var filters by remember { mutableStateOf(setOf("L1", "Stables")) }

    DSMTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SegmentedControl(
                    items = listOf("Buy", "Sell", "Transfer"),
                    defaultSelectedItemIndex = opIndex,
                    size = SegmentedControlSize.LARGE,
                    equalWidth = true,
                    modifier = Modifier.fillMaxWidth(),
                    onItemSelection = { opIndex = it }
                )
                OptionChipGroup(
                    items = listOf(
                        OptionChipItem("in", "Transfer In"),
                        OptionChipItem("out", "Transfer Out")
                    ),
                    selectedValue = subDir,
                    onSelect = { subDir = it },
                    style = OptionChipStyle.SUBTLE,
                    layout = OptionChipLayout.EQUAL_WIDTH,
                    showSelectionDot = true
                )
                OptionChipGroup(
                    items = listOf("-10%", "-5%", "+5%", "+10%").map { OptionChipItem(it, it) },
                    selectedValue = preset,
                    onSelect = { preset = it },
                    style = OptionChipStyle.OUTLINED,
                    layout = OptionChipLayout.EQUAL_WIDTH,
                    size = OptionChipSize.SMALL
                )
                FilterChipGroup(
                    items = listOf("L1", "L2", "Stables", "DeFi", "RWA").map {
                        OptionChipItem(it, it)
                    },
                    selectedValues = filters,
                    onToggle = { value ->
                        filters = if (value in filters) filters - value else filters + value
                    },
                    style = OptionChipStyle.TONAL,
                    layout = OptionChipLayout.WRAP
                )
            }
        }
    }
}
