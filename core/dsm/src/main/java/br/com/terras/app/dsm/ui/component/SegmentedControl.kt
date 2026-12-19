package br.com.terras.app.dsm.ui.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toSize
import br.com.terras.app.dsm.ui.annotation.ThemePreviews
import br.com.terras.app.dsm.ui.theme.DSMTheme
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * Canonical size tiers for [SegmentedControl]:
 * - [SMALL]: Compact pills for chart timeframes and standalone secondary switches.
 * - [MEDIUM]: Secondary selectors for standalone section tabs or compact single-level toggles.
 * - [LARGE]: Primary top-level selectors in sheets, drawers, filters, and main mode switches.
 *
 * Design rule: Never stack a nested [SegmentedControl] as a sub-group directly beneath another
 * [SegmentedControl] (e.g., Transfer → Transfer In / Out). Use [OptionChipGroup] for sub-options.
 */
enum class SegmentedControlSize(
    val height: Dp,
    val horizontalPadding: Dp,
    val verticalPadding: Dp,
    val itemSpacing: Dp
) {
    SMALL(
        height = 32.dp,
        horizontalPadding = 8.dp,
        verticalPadding = 4.dp,
        itemSpacing = 6.dp
    ),
    MEDIUM(
        height = 40.dp,
        horizontalPadding = 10.dp,
        verticalPadding = 6.dp,
        itemSpacing = 6.dp
    ),
    LARGE(
        height = 48.dp,
        horizontalPadding = 12.dp,
        verticalPadding = 8.dp,
        itemSpacing = 6.dp
    )
}

/**
 * Visual container style for [SegmentedControl]:
 * - [SEPARATED]: Individual pill segments without an enclosing track background.
 * - [CONTAINED]: All segments sit inside a single rounded track background to visually unify the group.
 */
enum class SegmentedControlStyle {
    SEPARATED,
    CONTAINED
}

@Composable
fun SegmentedControl(
    items: List<String>,
    defaultSelectedItemIndex: Int = 0,
    size: SegmentedControlSize = SegmentedControlSize.LARGE,
    style: SegmentedControlStyle = SegmentedControlStyle.SEPARATED,
    useFixedWidth: Boolean = false,
    equalWidth: Boolean = false,
    itemWidth: Dp = 60.dp,
    itemSpacing: Dp = if (style == SegmentedControlStyle.CONTAINED) 2.dp else size.itemSpacing,
    chipHorizontalPadding: Dp = size.horizontalPadding,
    modifier: Modifier = Modifier,
    itemTestTags: List<String> = emptyList(),
    itemBadges: List<String?> = emptyList(),
    enabled: Boolean = true,
    onItemSelection: (selectedItemIndex: Int) -> Unit
) {
    val activeIndicatorColor = MaterialTheme.colorScheme.scrim
    val unselectedPillColor = MaterialTheme.colorScheme.tertiary
    val trackBorderColor = MaterialTheme.colorScheme.outlineVariant
    val trackPadding = when (size) {
        SegmentedControlSize.SMALL -> 3.dp
        SegmentedControlSize.MEDIUM -> 3.dp
        SegmentedControlSize.LARGE -> 4.dp
    }
    val selectedTextColor = if (activeIndicatorColor.luminance() > 0.4f) {
        Color(0xFF052E16)
    } else {
        Color.White
    }

    val resolvedTextStyle = when (size) {
        SegmentedControlSize.SMALL -> MaterialTheme.typography.labelSmall
        SegmentedControlSize.MEDIUM,
        SegmentedControlSize.LARGE -> MaterialTheme.typography.labelMedium
    }
    val resolvedBadgeFontSize = when (size) {
        SegmentedControlSize.SMALL -> 9.sp
        SegmentedControlSize.MEDIUM,
        SegmentedControlSize.LARGE -> 10.sp
    }

    val selectedIndex = remember(defaultSelectedItemIndex) { mutableIntStateOf(defaultSelectedItemIndex) }
    val itemBounds = remember { mutableStateMapOf<Int, Rect>() }

    LaunchedEffect(items.size) {
        val staleKeys = itemBounds.keys.filter { it >= items.size }
        staleKeys.forEach { itemBounds.remove(it) }
    }

    val indicatorLeft = remember { Animatable(0f) }
    val indicatorTop = remember { Animatable(0f) }
    val indicatorWidth = remember { Animatable(0f) }
    val indicatorHeight = remember { Animatable(0f) }
    var hasInitializedIndicator by remember { mutableStateOf(false) }
    var hadValidSelection by remember { mutableStateOf(defaultSelectedItemIndex in items.indices) }
    var lastAnimatedIndex by remember { mutableIntStateOf(-1) }

    val activeIndex = selectedIndex.intValue
    val hasValidSelection = activeIndex in items.indices
    val targetRect = if (hasValidSelection) itemBounds[activeIndex] else null

    val indicatorAlpha by animateFloatAsState(
        targetValue = if (hasValidSelection) 1f else 0f,
        animationSpec = tween(durationMillis = 180),
        label = "segmentIndicatorAlpha"
    )

    LaunchedEffect(activeIndex, targetRect) {
        if (!hasValidSelection) {
            hadValidSelection = false
            lastAnimatedIndex = -1
            return@LaunchedEffect
        }
        val rect = targetRect ?: return@LaunchedEffect
        if (!hasInitializedIndicator || !hadValidSelection || lastAnimatedIndex == activeIndex) {
            indicatorLeft.snapTo(rect.left)
            indicatorTop.snapTo(rect.top)
            indicatorWidth.snapTo(rect.width)
            indicatorHeight.snapTo(rect.height)
            hasInitializedIndicator = true
            hadValidSelection = true
            lastAnimatedIndex = activeIndex
        } else {
            lastAnimatedIndex = activeIndex
            val glideSpec = spring<Float>(
                dampingRatio = 0.82f,
                stiffness = 280f
            )
            coroutineScope {
                launch { indicatorLeft.animateTo(rect.left, glideSpec) }
                launch { indicatorTop.animateTo(rect.top, glideSpec) }
                launch { indicatorWidth.animateTo(rect.width, glideSpec) }
                launch { indicatorHeight.animateTo(rect.height, glideSpec) }
            }
        }
    }

    val outerHorizontalPadding = if (style == SegmentedControlStyle.CONTAINED) trackPadding else 0.dp
    val outerVerticalPadding = if (style == SegmentedControlStyle.CONTAINED) {
        ((size.height + trackPadding * 2) - 48.dp).coerceAtLeast(0.dp) / 2f
    } else {
        0.dp
    }

    Row(
        modifier = modifier
            .then(if (!enabled) Modifier.alpha(0.55f) else Modifier)
            .drawBehind {
                val offsetX = outerHorizontalPadding.toPx()
                val offsetY = outerVerticalPadding.toPx()

                if (style == SegmentedControlStyle.CONTAINED) {
                    val rects = items.indices.mapNotNull { itemBounds[it] }
                    if (rects.isNotEmpty()) {
                        val padPx = trackPadding.toPx()
                        val minLeft = rects.minOf { it.left } + offsetX - padPx
                        val minTop = rects.minOf { it.top } + offsetY - padPx
                        val maxRight = rects.maxOf { it.right } + offsetX + padPx
                        val maxBottom = rects.maxOf { it.bottom } + offsetY + padPx
                        val trackSize = Size(
                            width = (maxRight - minLeft).coerceAtLeast(0f),
                            height = (maxBottom - minTop).coerceAtLeast(0f)
                        )
                        val trackRadius = trackSize.height / 2f
                        drawRoundRect(
                            color = unselectedPillColor,
                            topLeft = Offset(minLeft, minTop),
                            size = trackSize,
                            cornerRadius = CornerRadius(trackRadius, trackRadius)
                        )
                        val borderStrokePx = 1.dp.toPx()
                        val halfStroke = borderStrokePx / 2f
                        drawRoundRect(
                            color = trackBorderColor,
                            topLeft = Offset(minLeft + halfStroke, minTop + halfStroke),
                            size = Size(
                                width = (trackSize.width - borderStrokePx).coerceAtLeast(0f),
                                height = (trackSize.height - borderStrokePx).coerceAtLeast(0f)
                            ),
                            cornerRadius = CornerRadius(trackRadius, trackRadius),
                            style = Stroke(width = borderStrokePx)
                        )
                    }
                } else {
                    for (index in items.indices) {
                        val rect = itemBounds[index] ?: continue
                        val radiusPx = rect.height / 2f
                        drawRoundRect(
                            color = unselectedPillColor,
                            topLeft = Offset(rect.left + offsetX, rect.top + offsetY),
                            size = rect.size,
                            cornerRadius = CornerRadius(radiusPx, radiusPx)
                        )
                    }
                }

                val useAnimatedBounds = hasInitializedIndicator && (hadValidSelection || !hasValidSelection)
                val drawLeft = if (useAnimatedBounds) indicatorLeft.value else targetRect?.left
                val drawTop = if (useAnimatedBounds) indicatorTop.value else targetRect?.top
                val drawWidth = if (useAnimatedBounds) indicatorWidth.value else targetRect?.width
                val drawHeight = if (useAnimatedBounds) indicatorHeight.value else targetRect?.height

                if (
                    indicatorAlpha > 0.01f &&
                    drawLeft != null &&
                    drawTop != null &&
                    drawWidth != null &&
                    drawHeight != null &&
                    drawWidth > 0f &&
                    drawHeight > 0f
                ) {
                    val radiusPx = drawHeight / 2f
                    drawRoundRect(
                        color = activeIndicatorColor.copy(alpha = activeIndicatorColor.alpha * indicatorAlpha),
                        topLeft = Offset(drawLeft + offsetX, drawTop + offsetY),
                        size = Size(drawWidth, drawHeight),
                        cornerRadius = CornerRadius(radiusPx, radiusPx)
                    )
                }
            }
            .padding(horizontal = outerHorizontalPadding, vertical = outerVerticalPadding),
        horizontalArrangement = Arrangement.spacedBy(itemSpacing),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items.forEachIndexed { index, item ->
            val isSelected = selectedIndex.intValue == index
            val interactionSource = remember { MutableInteractionSource() }
            var boxOffset by remember { mutableStateOf(Offset.Zero) }
            var innerOffset by remember { mutableStateOf(Offset.Zero) }
            var innerSize by remember { mutableStateOf(Size.Zero) }

            val touchContainerModifier = when {
                useFixedWidth -> Modifier
                    .width(itemWidth)
                    .heightIn(min = 48.dp)
                equalWidth -> Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                else -> Modifier
                    .minimumInteractiveComponentSize()
            }

            val visualPillModifier = when {
                useFixedWidth || equalWidth -> Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = size.height)
                else -> Modifier
                    .defaultMinSize(minWidth = 48.dp, minHeight = size.height)
            }

            val textColor by animateColorAsState(
                targetValue = if (isSelected) selectedTextColor else MaterialTheme.colorScheme.onSurfaceVariant,
                animationSpec = tween(durationMillis = 240),
                label = "segmentTextColor"
            )

            val tag = itemTestTags.getOrNull(index)
            val badge = itemBadges.getOrNull(index)

            Box(
                modifier = touchContainerModifier
                    .onPlaced { coordinates ->
                        boxOffset = coordinates.positionInParent()
                        if (innerSize != Size.Zero) {
                            val rect = Rect(offset = boxOffset + innerOffset, size = innerSize)
                            if (itemBounds[index] != rect) {
                                itemBounds[index] = rect
                            }
                        }
                    }
                    .clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        enabled = enabled,
                        role = Role.RadioButton
                    ) {
                        selectedIndex.intValue = index
                        onItemSelection(index)
                    }
                    .semantics { selected = isSelected }
                    .then(if (tag != null) Modifier.testTag(tag) else Modifier),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    modifier = visualPillModifier
                        .onPlaced { coordinates ->
                            innerOffset = coordinates.positionInParent()
                            innerSize = coordinates.size.toSize()
                            val rect = Rect(offset = boxOffset + innerOffset, size = innerSize)
                            if (itemBounds[index] != rect) {
                                itemBounds[index] = rect
                            }
                        }
                        .clip(CircleShape)
                        .indication(interactionSource, LocalIndication.current)
                        .padding(horizontal = chipHorizontalPadding, vertical = size.verticalPadding),
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (badge != null) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(
                                    if (isSelected) {
                                        selectedTextColor.copy(alpha = 0.20f)
                                    } else {
                                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                                    }
                                )
                                .padding(horizontal = 5.dp, vertical = 2.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = badge,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                fontSize = resolvedBadgeFontSize,
                                color = if (isSelected) {
                                    selectedTextColor
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }

                    Text(
                        text = item,
                        style = resolvedTextStyle,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = textColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        softWrap = false
                    )
                }
            }
        }
    }
}

@ThemePreviews
@Composable
private fun SegmentedControlPreview() {
    val periods = listOf("1D", "7D", "30D", "90D", "1Y")
    DSMTheme {
        Surface(color = MaterialTheme.colorScheme.primary) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SegmentedControl(
                    items = listOf("Buy", "Sell", "Transfer"),
                    defaultSelectedItemIndex = 2,
                    size = SegmentedControlSize.LARGE,
                    style = SegmentedControlStyle.CONTAINED,
                    equalWidth = true,
                    modifier = Modifier.fillMaxWidth()
                ) {}
                SegmentedControl(
                    items = periods,
                    defaultSelectedItemIndex = 0,
                    size = SegmentedControlSize.SMALL,
                    style = SegmentedControlStyle.CONTAINED,
                    equalWidth = true,
                    modifier = Modifier.fillMaxWidth()
                ) {}
                SegmentedControl(
                    items = listOf("Transfer In", "Transfer Out"),
                    defaultSelectedItemIndex = 0,
                    size = SegmentedControlSize.MEDIUM,
                    style = SegmentedControlStyle.SEPARATED,
                    equalWidth = true,
                    modifier = Modifier.fillMaxWidth()
                ) {}
            }
        }
    }
}