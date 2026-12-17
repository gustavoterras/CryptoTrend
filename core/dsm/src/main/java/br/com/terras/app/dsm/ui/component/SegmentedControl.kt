package br.com.terras.app.dsm.ui.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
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

@Composable
fun SegmentedControl(
    items: List<String>,
    defaultSelectedItemIndex: Int = 0,
    useFixedWidth: Boolean = false,
    equalWidth: Boolean = false,
    itemWidth: Dp = 60.dp,
    itemHeight: Dp = 30.dp,
    cornerRadius: Dp? = null,
    itemSpacing: Dp = 6.dp,
    chipHorizontalPadding: Dp = 10.dp,
    chipVerticalPadding: Dp = 7.dp,
    textStyle: TextStyle = MaterialTheme.typography.labelMedium,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.scrim,
    unselectedColor: Color = MaterialTheme.colorScheme.tertiary,
    selectedTextColorOverride: Color? = null,
    trackColor: Color? = null,
    trackCornerRadius: Dp? = null,
    trackPadding: Dp = 4.dp,
    itemTestTags: List<String> = emptyList(),
    itemBadges: List<String?> = emptyList(),
    showSelectionDot: Boolean = false,
    enabled: Boolean = true,
    onItemSelection: (selectedItemIndex: Int) -> Unit
) {
    val selectedIndex = remember(defaultSelectedItemIndex) { mutableIntStateOf(defaultSelectedItemIndex) }
    val itemBounds = remember { mutableStateMapOf<Int, Rect>() }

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
    val animatedIndicatorColor by animateColorAsState(
        targetValue = color,
        animationSpec = tween(durationMillis = 220),
        label = "segmentIndicatorColor"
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

    val content: @Composable (Modifier) -> Unit = { rowModifier ->
        Row(
            modifier = rowModifier
                .then(if (!enabled) Modifier.alpha(0.55f) else Modifier)
                .drawBehind {
                if (unselectedColor != Color.Transparent) {
                    for (index in items.indices) {
                        val rect = itemBounds[index] ?: continue
                        val radiusPx = cornerRadius?.toPx()?.coerceAtMost(rect.height / 2f)
                            ?: (rect.height / 2f)
                        drawRoundRect(
                            color = unselectedColor,
                            topLeft = rect.topLeft,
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
                    val radiusPx = cornerRadius?.toPx()?.coerceAtMost(drawHeight / 2f)
                        ?: (drawHeight / 2f)
                    drawRoundRect(
                        color = animatedIndicatorColor.copy(alpha = animatedIndicatorColor.alpha * indicatorAlpha),
                        topLeft = Offset(drawLeft, drawTop),
                        size = Size(drawWidth, drawHeight),
                        cornerRadius = CornerRadius(radiusPx, radiusPx)
                    )
                }
            },
            horizontalArrangement = Arrangement.spacedBy(itemSpacing),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEachIndexed { index, item ->
                val isSelected = selectedIndex.intValue == index
                val itemModifier = when {
                    useFixedWidth -> Modifier
                        .width(itemWidth)
                        .height(itemHeight)
                    equalWidth -> Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = itemHeight)
                    else -> Modifier
                        .defaultMinSize(minWidth = 48.dp, minHeight = itemHeight)
                }

                val computedSelectedTextColor = selectedTextColorOverride
                    ?: if (color.luminance() > 0.4f) Color(0xFF052E16) else Color.White
                val textColor by animateColorAsState(
                    targetValue = if (isSelected) computedSelectedTextColor else MaterialTheme.colorScheme.onSurfaceVariant,
                    animationSpec = tween(durationMillis = 240),
                    label = "segmentTextColor"
                )

                val chipShape = cornerRadius?.let { RoundedCornerShape(it) } ?: CircleShape
                val tag = itemTestTags.getOrNull(index)
                val badge = itemBadges.getOrNull(index)

                Row(
                    modifier = itemModifier
                        .onPlaced { coordinates ->
                            val rect = Rect(
                                offset = coordinates.positionInParent(),
                                size = coordinates.size.toSize()
                            )
                            if (itemBounds[index] != rect) {
                                itemBounds[index] = rect
                            }
                        }
                        .clip(chipShape)
                        .clickable(enabled = enabled, role = Role.RadioButton) {
                            selectedIndex.intValue = index
                            onItemSelection(index)
                        }
                        .semantics { selected = isSelected }
                        .then(if (tag != null) Modifier.testTag(tag) else Modifier)
                        .padding(horizontal = chipHorizontalPadding, vertical = chipVerticalPadding),
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (badge != null) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(
                                    if (isSelected) {
                                        MaterialTheme.colorScheme.scrim.copy(alpha = 0.16f)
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
                                fontSize = 10.sp,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.scrim
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    } else if (showSelectionDot && isSelected) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.scrim)
                        )
                    }

                    Text(
                        text = item,
                        style = textStyle,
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

    if (trackColor != null) {
        val resolvedTrackShape = trackCornerRadius?.let { RoundedCornerShape(it) } ?: CircleShape
        Surface(
            modifier = modifier,
            shape = resolvedTrackShape,
            color = trackColor
        ) {
            content(
                Modifier
                    .fillMaxWidth()
                    .padding(trackPadding)
            )
        }
    } else {
        content(modifier)
    }
}

@ThemePreviews
@Composable
private fun SegmentedControlPreview() {
    val periods = listOf("1D", "7D", "30D", "90D", "1Y")
    DSMTheme {
        Surface(color = MaterialTheme.colorScheme.primary) {
            SegmentedControl(
                items = periods,
                defaultSelectedItemIndex = 0,
                equalWidth = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {}
        }
    }
}