package br.com.terras.app.coins.detail.presentation

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import br.com.terras.app.coins.detail.domain.ChartOverlayIndicator
import br.com.terras.app.cryptotrend.core.dsm.R
import br.com.terras.app.dsm.ui.annotation.ThemePreviews
import br.com.terras.app.dsm.ui.theme.DSMTheme
import br.com.terras.app.dsm.ui.theme.asMoneyStyle
import kotlin.math.abs

private val INDICATOR_SPINNER_ITEM_HEIGHT = 48.dp
private val INDICATOR_SPINNER_WIDTH = 112.dp
private val INDICATOR_SPINNER_SCRUB_STEP = 36.dp

private data class IndicatorSpinnerOption(
    val indicator: ChartOverlayIndicator,
    val label: String,
    val isActive: Boolean
)

@Composable
internal fun IndicatorSpinnerButton(
    activeChartIndicator: ChartOverlayIndicator,
    isVwapIndicatorEnabled: Boolean,
    isKeltnerIndicatorEnabled: Boolean = false,
    isFibonacciIndicatorEnabled: Boolean = false,
    isVolumeIndicatorEnabled: Boolean,
    isRsiIndicatorEnabled: Boolean,
    isWallsIndicatorEnabled: Boolean,
    isRealTimeAvailable: Boolean,
    buttonWidth: Dp,
    activeChipTextColor: Color,
    onOpenIndicatorSettings: () -> Unit,
    onToggleChartIndicator: (ChartOverlayIndicator) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val scrubStepPx = remember(density) { with(density) { INDICATOR_SPINNER_SCRUB_STEP.toPx() } }

    val maLabel = stringResource(R.string.chart_indicator_ma)
    val emaLabel = stringResource(R.string.chart_indicator_ema)
    val bollLabel = stringResource(R.string.chart_indicator_boll)
    val vwapLabel = stringResource(R.string.chart_indicator_vwap)
    val kcLabel = stringResource(R.string.chart_indicator_kc)
    val fibLabel = stringResource(R.string.chart_indicator_fib)
    val volLabel = stringResource(R.string.chart_indicator_vol)
    val rsiLabel = stringResource(R.string.chart_indicator_rsi)
    val wallsLabel = stringResource(R.string.chart_indicator_walls)

    val options = remember(
        activeChartIndicator,
        isVwapIndicatorEnabled,
        isKeltnerIndicatorEnabled,
        isFibonacciIndicatorEnabled,
        isVolumeIndicatorEnabled,
        isRsiIndicatorEnabled,
        isWallsIndicatorEnabled,
        isRealTimeAvailable,
        maLabel,
        emaLabel,
        bollLabel,
        vwapLabel,
        kcLabel,
        fibLabel,
        volLabel,
        rsiLabel,
        wallsLabel
    ) {
        buildList {
            add(IndicatorSpinnerOption(ChartOverlayIndicator.MA, maLabel, activeChartIndicator == ChartOverlayIndicator.MA))
            add(IndicatorSpinnerOption(ChartOverlayIndicator.EMA, emaLabel, activeChartIndicator == ChartOverlayIndicator.EMA))
            add(IndicatorSpinnerOption(ChartOverlayIndicator.BOLL, bollLabel, activeChartIndicator == ChartOverlayIndicator.BOLL))
            add(IndicatorSpinnerOption(ChartOverlayIndicator.VWAP, vwapLabel, isVwapIndicatorEnabled))
            add(IndicatorSpinnerOption(ChartOverlayIndicator.KELTNER, kcLabel, isKeltnerIndicatorEnabled))
            add(IndicatorSpinnerOption(ChartOverlayIndicator.FIBONACCI, fibLabel, isFibonacciIndicatorEnabled))
            add(IndicatorSpinnerOption(ChartOverlayIndicator.VOL, volLabel, isVolumeIndicatorEnabled))
            add(IndicatorSpinnerOption(ChartOverlayIndicator.RSI, rsiLabel, isRsiIndicatorEnabled))
            if (isRealTimeAvailable) {
                add(IndicatorSpinnerOption(ChartOverlayIndicator.WALLS, wallsLabel, isWallsIndicatorEnabled))
            }
        }
    }

    val activeIndicatorsCount = options.count { it.isActive }
    val hasActiveIndicators = activeIndicatorsCount > 0
    val indicatorsContentDesc = if (hasActiveIndicators) {
        stringResource(R.string.chart_indicator_toolbar_active_cd, activeIndicatorsCount)
    } else {
        stringResource(R.string.chart_indicator_toolbar_cd)
    }

    var isDragSelecting by remember { mutableStateOf(false) }
    var highlightedIndex by remember { mutableIntStateOf(0) }

    val latestOptions by rememberUpdatedState(options)
    val latestOnOpenSettings by rememberUpdatedState(onOpenIndicatorSettings)
    val latestOnToggleIndicator by rememberUpdatedState(onToggleChartIndicator)
    val latestHaptic by rememberUpdatedState(haptic)

    val buttonScale by animateFloatAsState(
        targetValue = if (isDragSelecting) 1.08f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "indicatorSpinnerScale"
    )
    val buttonBgColor by animateColorAsState(
        targetValue = when {
            isDragSelecting -> MaterialTheme.colorScheme.scrim
            hasActiveIndicators -> MaterialTheme.colorScheme.scrim.copy(alpha = 0.16f)
            else -> MaterialTheme.colorScheme.tertiary
        },
        animationSpec = tween(durationMillis = 180),
        label = "indicatorSpinnerBg"
    )
    val iconTint by animateColorAsState(
        targetValue = when {
            isDragSelecting -> activeChipTextColor
            hasActiveIndicators -> MaterialTheme.colorScheme.scrim
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = tween(durationMillis = 180),
        label = "indicatorSpinnerIconTint"
    )

    val toggleShape = RoundedCornerShape(8.dp)

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(width = buttonWidth, height = 32.dp)
                .graphicsLayer {
                    scaleX = buttonScale
                    scaleY = buttonScale
                }
                .clip(toggleShape)
                .background(buttonBgColor)
                .semantics {
                    contentDescription = indicatorsContentDesc
                    role = Role.Button
                    onClick(label = indicatorsContentDesc) {
                        latestOnOpenSettings()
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
                            latestOnOpenSettings()
                            return@awaitEachGesture
                        }

                        if (movedPastSlop || waitResult != null) {
                            return@awaitEachGesture
                        }

                        // Long press triggered: open quick-toggle indicator spinner in scrub mode
                        val currentOptions = latestOptions
                        if (currentOptions.isEmpty()) return@awaitEachGesture

                        val firstActiveIdx = currentOptions.indexOfFirst { it.isActive }
                        var currentIdx = if (firstActiveIdx >= 0) firstActiveIdx else 0
                        highlightedIndex = currentIdx
                        isDragSelecting = true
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
                                    val chosen = currentOptions.getOrNull(currentIdx)
                                    isDragSelecting = false
                                    if (chosen != null) {
                                        latestOnToggleIndicator(chosen.indicator)
                                    }
                                    committed = true
                                    break
                                }

                                change.consume()
                                val dy = change.position.y - lastY
                                lastY = change.position.y

                                // Prevent overshoot dead-zone at the top and bottom bounds
                                if ((currentIdx == 0 && dy < 0f) || (currentIdx == currentOptions.lastIndex && dy > 0f)) {
                                    accumulatedY = 0f
                                } else {
                                    accumulatedY += dy
                                }

                                var updatedIdx = currentIdx
                                while (accumulatedY >= scrubStepPx && updatedIdx < currentOptions.lastIndex) {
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
                            }
                        }
                    }
                }
                .testTag("chart_indicator_settings_button"),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(id = R.drawable.ic_chart_indicators_24dp),
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(18.dp)
            )
            if (hasActiveIndicators && !isDragSelecting) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 2.dp, end = 2.dp)
                        .size(13.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.scrim),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = activeIndicatorsCount.toString(),
                        style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
                        fontSize = 8.5.sp,
                        lineHeight = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = activeChipTextColor,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        if (isDragSelecting) {
            val popupOffsetY = with(density) { (32.dp + 8.dp).roundToPx() }
            Popup(
                alignment = Alignment.TopEnd,
                offset = IntOffset(0, popupOffsetY),
                properties = PopupProperties(
                    focusable = false,
                    dismissOnBackPress = false,
                    dismissOnClickOutside = false,
                    clippingEnabled = false
                )
            ) {
                IndicatorSpinnerPopupContent(
                    options = options,
                    highlightedIndex = highlightedIndex,
                    activeChipTextColor = activeChipTextColor
                )
            }
        }
    }
}

@Composable
private fun IndicatorSpinnerPopupContent(
    options: List<IndicatorSpinnerOption>,
    highlightedIndex: Int,
    activeChipTextColor: Color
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

    val clampedIdx = highlightedIndex.coerceIn(0, (options.size - 1).coerceAtLeast(0))
    val animatedIndex by animateFloatAsState(
        targetValue = clampedIdx.toFloat(),
        animationSpec = spring(
            dampingRatio = 0.80f,
            stiffness = 460f
        ),
        label = "indicatorSpinnerSlide"
    )
    val highlightColor = MaterialTheme.colorScheme.scrim

    Surface(
        modifier = Modifier
            .width(INDICATOR_SPINNER_WIDTH)
            .graphicsLayer {
                val p = openAnim.value
                alpha = p.coerceIn(0f, 1f)
                scaleX = 0.88f + 0.12f * p
                scaleY = 0.82f + 0.18f * p
                transformOrigin = TransformOrigin(1f, 0f)
            }
            .testTag("chart_indicator_spinner_panel"),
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
                        alpha = if (clampedIdx > 0) 0.9f else 0.28f
                    ),
                    modifier = Modifier.size(14.dp)
                )
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.scrim.copy(
                        alpha = if (clampedIdx < options.lastIndex) 0.9f else 0.28f
                    ),
                    modifier = Modifier.size(14.dp)
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .drawBehind {
                        if (options.isNotEmpty()) {
                            val rowH = INDICATOR_SPINNER_ITEM_HEIGHT.toPx()
                            val insetX = 6.dp.toPx()
                            val insetY = 5.dp.toPx()
                            val pillHeight = (rowH - insetY * 2f).coerceAtLeast(0f)
                            val pillWidth = (size.width - insetX * 2f).coerceAtLeast(0f)
                            val topY = animatedIndex * rowH + insetY
                            val radius = pillHeight / 2f
                            drawRoundRect(
                                color = highlightColor,
                                topLeft = Offset(insetX, topY),
                                size = Size(pillWidth, pillHeight),
                                cornerRadius = CornerRadius(radius, radius)
                            )
                        }
                    }
            ) {
                options.forEachIndexed { index, option ->
                    val isFocused = index == clampedIdx
                    val distance = abs(index - clampedIdx)
                    val itemAlpha by animateFloatAsState(
                        targetValue = when {
                            isFocused -> 1f
                            distance == 1 -> 0.80f
                            distance == 2 -> 0.58f
                            else -> 0.40f
                        },
                        animationSpec = tween(durationMillis = 140),
                        label = "indicatorRowAlpha_$index"
                    )
                    val textScale by animateFloatAsState(
                        targetValue = if (isFocused) 1.07f else 1f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMedium
                        ),
                        label = "indicatorRowScale_$index"
                    )
                    val textColor by animateColorAsState(
                        targetValue = when {
                            isFocused -> activeChipTextColor
                            option.isActive -> MaterialTheme.colorScheme.scrim
                            else -> MaterialTheme.colorScheme.surface
                        },
                        animationSpec = tween(durationMillis = 150),
                        label = "indicatorRowColor_$index"
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(INDICATOR_SPINNER_ITEM_HEIGHT)
                            .padding(horizontal = 14.dp)
                            .testTag("chart_indicator_spinner_option_${option.indicator.name}"),
                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = option.label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (isFocused || option.isActive) FontWeight.Bold else FontWeight.Medium,
                            color = textColor.copy(alpha = itemAlpha),
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.graphicsLayer {
                                scaleX = textScale
                                scaleY = textScale
                            }
                        )
                        if (option.isActive) {
                            if (isFocused) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = activeChipTextColor,
                                    modifier = Modifier.size(14.dp)
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.scrim.copy(alpha = itemAlpha))
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@ThemePreviews
@Composable
private fun IndicatorSpinnerPopupPreview() {
    DSMTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            Box(
                modifier = Modifier.padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                IndicatorSpinnerPopupContent(
                    options = listOf(
                        IndicatorSpinnerOption(ChartOverlayIndicator.MA, "MA", isActive = true),
                        IndicatorSpinnerOption(ChartOverlayIndicator.EMA, "EMA", isActive = false),
                        IndicatorSpinnerOption(ChartOverlayIndicator.BOLL, "BOLL", isActive = false),
                        IndicatorSpinnerOption(ChartOverlayIndicator.VWAP, "VWAP", isActive = false),
                        IndicatorSpinnerOption(ChartOverlayIndicator.KELTNER, "KC", isActive = false),
                        IndicatorSpinnerOption(ChartOverlayIndicator.FIBONACCI, "FIB", isActive = false),
                        IndicatorSpinnerOption(ChartOverlayIndicator.VOL, "VOL", isActive = true),
                        IndicatorSpinnerOption(ChartOverlayIndicator.RSI, "RSI", isActive = false),
                        IndicatorSpinnerOption(ChartOverlayIndicator.WALLS, "WALLS", isActive = false)
                    ),
                    highlightedIndex = 4,
                    activeChipTextColor = Color(0xFF052E16)
                )
            }
        }
    }
}
