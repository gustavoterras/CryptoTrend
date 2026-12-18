package br.com.terras.app.coins.detail.presentation

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import br.com.terras.app.cryptotrend.core.dsm.R
import br.com.terras.app.dsm.ui.annotation.ThemePreviews
import br.com.terras.app.dsm.ui.theme.DSMTheme
import kotlin.math.abs

private val SPINNER_ITEM_HEIGHT = 48.dp
private val SPINNER_WIDTH = 92.dp
private val SPINNER_SCRUB_STEP = 36.dp

@Composable
internal fun TimeframeSpinnerButton(
    secondaryTimeframes: List<DaysOfChart>,
    currentSelectedDays: Int,
    isExpanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onSelectTimeframe: (DaysOfChart) -> Unit,
    buttonWidth: Dp,
    activeChipTextColor: Color,
    modifier: Modifier = Modifier,
    isRealTimeActive: Boolean = false
) {
    if (secondaryTimeframes.isEmpty()) return

    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val scrubStepPx = remember(density) { with(density) { SPINNER_SCRUB_STEP.toPx() } }

    val activeSecondaryIndex = secondaryTimeframes.indexOfFirst { it.value == currentSelectedDays }
    val activeSecondaryTimeframe = secondaryTimeframes.getOrNull(activeSecondaryIndex)

    var isDragSelecting by remember { mutableStateOf(false) }
    var highlightedIndex by remember { mutableIntStateOf(activeSecondaryIndex.coerceAtLeast(0)) }

    // Keep state references fresh inside the long-lived pointerInput without restarting mid-gesture
    val latestTimeframes by rememberUpdatedState(secondaryTimeframes)
    val latestActiveIndex by rememberUpdatedState(activeSecondaryIndex)
    val latestIsExpanded by rememberUpdatedState(isExpanded)
    val latestOnExpandedChange by rememberUpdatedState(onExpandedChange)
    val latestOnSelectTimeframe by rememberUpdatedState(onSelectTimeframe)
    val latestHaptic by rememberUpdatedState(haptic)

    val displayedTimeframe = when {
        isDragSelecting -> secondaryTimeframes.getOrNull(highlightedIndex)
        else -> activeSecondaryTimeframe
    }
    val isHighlightedPill = displayedTimeframe != null
    val buttonLabel = displayedTimeframe?.text ?: "+"
    val moreButtonCd = stringResource(R.string.chart_timeframe_more)

    val buttonBgColor by animateColorAsState(
        targetValue = if (isHighlightedPill) {
            MaterialTheme.colorScheme.scrim
        } else {
            MaterialTheme.colorScheme.tertiary
        },
        animationSpec = tween(durationMillis = 200),
        label = "moreSpinnerBg"
    )
    val buttonTextColor by animateColorAsState(
        targetValue = when {
            isHighlightedPill -> activeChipTextColor
            isExpanded -> MaterialTheme.colorScheme.scrim
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = tween(durationMillis = 200),
        label = "moreSpinnerText"
    )
    val buttonScale by animateFloatAsState(
        targetValue = if (isDragSelecting) 1.08f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "moreSpinnerScale"
    )

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .width(buttonWidth)
                .heightIn(min = 48.dp)
                .semantics {
                    contentDescription = moreButtonCd
                    role = Role.DropdownList
                    onClick(label = moreButtonCd) {
                        isDragSelecting = false
                        highlightedIndex = activeSecondaryIndex.coerceAtLeast(0)
                        onExpandedChange(!isExpanded)
                        true
                    }
                }
                .pointerInput(scrubStepPx) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val downId = down.id
                        val startPos = down.position
                        val touchSlop = viewConfiguration.touchSlop
                        val longPressTimeout = viewConfiguration.longPressTimeoutMillis

                        var releasedBeforeTimeout = false
                        var movedPastSlop = false

                        val waitResult = withTimeoutOrNull(longPressTimeout) {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Main)
                                val change = event.changes.firstOrNull { it.id == downId } ?: break
                                if (!change.pressed) {
                                    releasedBeforeTimeout = true
                                    if (!change.isConsumed) {
                                        change.consume()
                                    }
                                    break
                                }
                                if (change.isConsumed || (change.position - startPos).getDistance() > touchSlop) {
                                    movedPastSlop = true
                                    break
                                }
                            }
                        }

                        if (releasedBeforeTimeout) {
                            isDragSelecting = false
                            highlightedIndex = latestActiveIndex.coerceAtLeast(0)
                            latestOnExpandedChange(!latestIsExpanded)
                            return@awaitEachGesture
                        }

                        if (movedPastSlop || waitResult != null) {
                            return@awaitEachGesture
                        }

                        // Long press triggered: open spinner in live swipe-up/down scrub mode
                        val frames = latestTimeframes
                        if (frames.isEmpty()) return@awaitEachGesture

                        var currentIdx = latestActiveIndex.coerceIn(0, frames.lastIndex)
                        highlightedIndex = currentIdx
                        isDragSelecting = true
                        latestOnExpandedChange(true)
                        latestHaptic.performHapticFeedback(HapticFeedbackType.LongPress)

                        var lastY = startPos.y
                        var accumulatedY = 0f
                        var committed = false

                        try {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Main)
                                val change = event.changes.firstOrNull { it.id == downId } ?: break
                                if (!change.pressed) {
                                    change.consume()
                                    val chosen = frames.getOrNull(currentIdx)
                                    isDragSelecting = false
                                    latestOnExpandedChange(false)
                                    if (chosen != null) {
                                        latestOnSelectTimeframe(chosen)
                                    }
                                    committed = true
                                    break
                                }

                                change.consume()
                                val dy = change.position.y - lastY
                                lastY = change.position.y

                                // Prevent overshoot dead-zone at the top and bottom bounds
                                if ((currentIdx == 0 && dy < 0f) || (currentIdx == frames.lastIndex && dy > 0f)) {
                                    accumulatedY = 0f
                                } else {
                                    accumulatedY += dy
                                }

                                var updatedIdx = currentIdx
                                while (accumulatedY >= scrubStepPx && updatedIdx < frames.lastIndex) {
                                    accumulatedY -= scrubStepPx
                                    updatedIdx++
                                }
                                while (accumulatedY <= -scrubStepPx && updatedIdx > 0) {
                                    accumulatedY += scrubStepPx
                                    updatedIdx--
                                }

                                if (updatedIdx != currentIdx) {
                                    currentIdx = updatedIdx
                                    highlightedIndex = currentIdx
                                    latestHaptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            }
                        } finally {
                            if (!committed) {
                                isDragSelecting = false
                                latestOnExpandedChange(false)
                            }
                        }
                    }
                }
                .testTag("chart_timeframe_more_button"),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(width = buttonWidth, height = 32.dp)
                    .graphicsLayer {
                        scaleX = buttonScale
                        scaleY = buttonScale
                    }
                    .clip(CircleShape)
                    .background(buttonBgColor),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = buttonLabel,
                    style = if (isHighlightedPill) {
                        MaterialTheme.typography.labelSmall
                    } else {
                        MaterialTheme.typography.labelLarge
                    },
                    fontWeight = if (isHighlightedPill || isExpanded) {
                        FontWeight.Bold
                    } else {
                        FontWeight.Medium
                    },
                    color = buttonTextColor,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        if (isExpanded) {
            val popupOffsetY = with(density) { (44.dp).roundToPx() }
            Popup(
                alignment = Alignment.TopCenter,
                offset = IntOffset(0, popupOffsetY),
                onDismissRequest = {
                    if (!isDragSelecting) {
                        onExpandedChange(false)
                    }
                },
                properties = PopupProperties(
                    focusable = !isDragSelecting,
                    dismissOnBackPress = !isDragSelecting,
                    dismissOnClickOutside = !isDragSelecting,
                    clippingEnabled = false
                )
            ) {
                TimeframeSpinnerPopupContent(
                    timeframes = secondaryTimeframes,
                    selectedIndex = if (isDragSelecting) highlightedIndex else activeSecondaryIndex,
                    isDragSelecting = isDragSelecting,
                    activeChipTextColor = activeChipTextColor,
                    onSelect = { timeframe ->
                        isDragSelecting = false
                        onExpandedChange(false)
                        onSelectTimeframe(timeframe)
                    }
                )
            }
        }
    }
}

@Composable
private fun TimeframeSpinnerPopupContent(
    timeframes: List<DaysOfChart>,
    selectedIndex: Int,
    isDragSelecting: Boolean,
    activeChipTextColor: Color,
    onSelect: (DaysOfChart) -> Unit
) {
    val openAnim = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        openAnim.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = 0.78f,
                stiffness = 520f
            )
        )
    }

    val hasSelection = selectedIndex in timeframes.indices
    val animatedIndex by animateFloatAsState(
        targetValue = selectedIndex.coerceAtLeast(0).toFloat(),
        animationSpec = spring(
            dampingRatio = 0.80f,
            stiffness = 460f
        ),
        label = "spinnerHighlightSlide"
    )
    val highlightAlpha by animateFloatAsState(
        targetValue = if (hasSelection) 1f else 0f,
        animationSpec = tween(durationMillis = 160),
        label = "spinnerHighlightAlpha"
    )
    val highlightColor = MaterialTheme.colorScheme.scrim

    Surface(
        modifier = Modifier
            .width(SPINNER_WIDTH)
            .graphicsLayer {
                val p = openAnim.value
                alpha = p.coerceIn(0f, 1f)
                scaleX = 0.88f + 0.12f * p
                scaleY = 0.82f + 0.18f * p
                transformOrigin = TransformOrigin(0.5f, 0f)
            }
            .testTag("chart_timeframe_more_panel"),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.primary,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 10.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (isDragSelecting) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 2.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowUp,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.scrim.copy(
                            alpha = if (selectedIndex > 0) 0.9f else 0.28f
                        ),
                        modifier = Modifier.size(14.dp)
                    )
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.scrim.copy(
                            alpha = if (selectedIndex < timeframes.lastIndex) 0.9f else 0.28f
                        ),
                        modifier = Modifier.size(14.dp)
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .drawBehind {
                        if (highlightAlpha > 0.01f && timeframes.isNotEmpty()) {
                            val rowH = SPINNER_ITEM_HEIGHT.toPx()
                            val insetX = 6.dp.toPx()
                            val insetY = 5.dp.toPx()
                            val pillHeight = (rowH - insetY * 2f).coerceAtLeast(0f)
                            val pillWidth = (size.width - insetX * 2f).coerceAtLeast(0f)
                            val topY = animatedIndex * rowH + insetY
                            val radius = pillHeight / 2f
                            drawRoundRect(
                                color = highlightColor.copy(alpha = highlightColor.alpha * highlightAlpha),
                                topLeft = Offset(insetX, topY),
                                size = Size(pillWidth, pillHeight),
                                cornerRadius = CornerRadius(radius, radius)
                            )
                        }
                    }
            ) {
                timeframes.forEachIndexed { index, timeframe ->
                    val isSelected = index == selectedIndex
                    val distance = if (isDragSelecting && hasSelection) abs(index - selectedIndex) else 0
                    val itemAlpha by animateFloatAsState(
                        targetValue = when {
                            isSelected -> 1f
                            !isDragSelecting -> 0.92f
                            distance == 1 -> 0.78f
                            distance == 2 -> 0.56f
                            else -> 0.38f
                        },
                        animationSpec = tween(durationMillis = 140),
                        label = "spinnerRowAlpha_$index"
                    )
                    val textScale by animateFloatAsState(
                        targetValue = if (isSelected) 1.08f else 1f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMedium
                        ),
                        label = "spinnerRowScale_$index"
                    )
                    val textColor by animateColorAsState(
                        targetValue = if (isSelected) {
                            activeChipTextColor
                        } else {
                            MaterialTheme.colorScheme.surface
                        },
                        animationSpec = tween(durationMillis = 150),
                        label = "spinnerRowColor_$index"
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(SPINNER_ITEM_HEIGHT)
                            .clip(CircleShape)
                            .clickable(
                                enabled = !isDragSelecting,
                                role = Role.RadioButton
                            ) {
                                onSelect(timeframe)
                            }
                            .semantics { selected = isSelected }
                            .testTag("chart_timeframe_more_option_${timeframe.text}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = timeframe.text,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = textColor.copy(alpha = itemAlpha),
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.graphicsLayer {
                                scaleX = textScale
                                scaleY = textScale
                            }
                        )
                    }
                }
            }
        }
    }
}

@ThemePreviews
@Composable
private fun TimeframeSpinnerPopupPreview() {
    DSMTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            Box(
                modifier = Modifier.padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                TimeframeSpinnerPopupContent(
                    timeframes = DaysOfChart.secondaryEntries,
                    selectedIndex = 3,
                    isDragSelecting = true,
                    activeChipTextColor = Color(0xFF052E16),
                    onSelect = {}
                )
            }
        }
    }
}
