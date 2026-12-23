package br.com.terras.app.coins.detail.presentation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.terras.app.cryptotrend.core.dsm.R
import kotlin.math.abs
import kotlin.math.exp

internal const val MIN_Y_AXIS_ZOOM = 0.35f
internal const val MAX_Y_AXIS_ZOOM = 4.0f
internal const val MAX_X_AXIS_ZOOM = 4.5f
internal const val MAX_Y_PAN_FRACTION = 2.0f
internal const val MAX_TRAILING_SCROLL_FRACTION = 0.5f
internal const val LEFT_EDGE_HISTORY_TRIGGER_ITEMS = 3
private const val Y_DRAG_ZOOM_SENSITIVITY = 0.0085f

data class ZoomedYBounds(
    val min: Double,
    val max: Double,
    val diff: Double,
    val safeRange: Double
)

/**
 * Applies vertical zoom and vertical pan around the midpoint of [autoMin]..[autoMax].
 * - [yZoomScale] == 1f & [yPanFraction] == 0f -> keeps auto-fitted bounds.
 * - [yZoomScale] > 1f -> zooms IN (narrows displayed price span, stretching candles/line taller).
 * - [yZoomScale] < 1f -> zooms OUT (widens displayed price span, compressing candles/line).
 * - [yPanFraction] > 0f -> shifts viewport UP toward higher prices (dragging chart downward).
 * - [yPanFraction] < 0f -> shifts viewport DOWN toward lower prices (dragging chart upward).
 */
fun computeZoomedYBounds(
    autoMin: Double,
    autoMax: Double,
    yZoomScale: Float,
    yPanFraction: Float = 0f
): ZoomedYBounds {
    val safeZoom = yZoomScale.coerceIn(MIN_Y_AXIS_ZOOM, MAX_Y_AXIS_ZOOM).toDouble()
    val safePan = yPanFraction.coerceIn(-MAX_Y_PAN_FRACTION, MAX_Y_PAN_FRACTION).toDouble()
    val rawDiff = (autoMax - autoMin).coerceAtLeast(0.0)
    if (abs(safeZoom - 1.0) < 0.0005 && abs(safePan) < 0.0005) {
        return ZoomedYBounds(
            min = autoMin,
            max = autoMax,
            diff = rawDiff,
            safeRange = if (rawDiff <= 0.0) 1.0 else rawDiff
        )
    }
    val baseSpan = if (rawDiff <= 0.0) {
        (abs(autoMax) * 0.02).coerceAtLeast(1.0)
    } else {
        rawDiff
    }
    val center = (autoMin + autoMax) / 2.0 + safePan * baseSpan
    val halfSpan = (baseSpan / 2.0) / safeZoom
    var zoomedMin = center - halfSpan
    var zoomedMax = center + halfSpan

    if (autoMin >= 0.0 && zoomedMin < 0.0) {
        zoomedMin = 0.0
        zoomedMax = (halfSpan * 2.0).coerceAtLeast(autoMax)
    }

    val finalDiff = (zoomedMax - zoomedMin).coerceAtLeast(0.0)
    return ZoomedYBounds(
        min = zoomedMin,
        max = zoomedMax,
        diff = finalDiff,
        safeRange = if (finalDiff <= 0.0) 1.0 else finalDiff
    )
}

/**
 * Converts a 1-finger vertical drag delta (in pixels) on the chart canvas into a [yPanFraction] delta
 * so chart content tracks the finger 1-to-1 vertically at any [yZoomScale].
 */
fun computeYPanFractionDelta(
    dragY: Float,
    usableHeightPx: Float,
    yZoomScale: Float
): Float {
    if (usableHeightPx <= 1f) return 0f
    val safeZoom = yZoomScale.coerceIn(MIN_Y_AXIS_ZOOM, MAX_Y_AXIS_ZOOM)
    return (dragY / usableHeightPx) / safeZoom
}

/**
 * Minimum horizontal scroll-back offset (negative) that allows panning the newest point
 * leftward until it sits at the horizontal center of the usable chart plot area.
 */
fun computeMinScrollBackPx(
    usableSpanPx: Float,
    allowTrailingScroll: Boolean
): Float {
    if (!allowTrailingScroll || usableSpanPx <= 0f) return 0f
    return -(usableSpanPx * MAX_TRAILING_SCROLL_FRACTION)
}

/**
 * Resolves a stable key for persisting interactive chart state (horizontal scroll, zoom, pan, and
 * inspection selection) across real-time live tick updates without automatically snapping or
 * recentering the viewport.
 */
fun resolveChartInteractionStateKey(
    coinSymbol: String?,
    selectedDays: Int?,
    isLive: Boolean,
    fallbackFirstTimestampMillis: Long?
): Any? {
    if (!coinSymbol.isNullOrBlank() || selectedDays != null) {
        return coinSymbol.orEmpty() to (selectedDays ?: 0)
    }
    return if (isLive) Unit else fallbackFirstTimestampMillis
}

/**
 * Computes the horizontal base scale factor for the line chart so prepending older historical
 * points expands the virtual canvas proportionally without compressing visible point spacing.
 */
fun computeLineBaseScaleFactor(
    currentCount: Int,
    anchorCount: Int,
    scrollable: Boolean
): Float {
    if (!scrollable || currentCount <= 1) return 1f
    val safeAnchor = anchorCount.coerceAtLeast(2)
    val anchorBaseScale = when {
        safeAnchor >= 40 -> 3.0f
        safeAnchor >= 16 -> 2.0f
        else -> 1.0f
    }
    val anchorIntervals = (safeAnchor - 1).coerceAtLeast(1).toFloat()
    val currentIntervals = (currentCount - 1).coerceAtLeast(1).toFloat()
    return (anchorBaseScale * (currentIntervals / anchorIntervals)).coerceAtLeast(1f)
}

/**
 * Returns how many strictly older items were prepended before [previousFirstTimestampMillis]
 * in [newTimestamps], or `0` if the series did not prepend older history.
 */
fun computePrependedItemCount(
    previousFirstTimestampMillis: Long?,
    newTimestamps: List<Long>
): Int {
    if (previousFirstTimestampMillis == null || previousFirstTimestampMillis <= 0L || newTimestamps.isEmpty()) {
        return 0
    }
    val newFirst = newTimestamps.firstOrNull { it > 0L } ?: return 0
    if (newFirst >= previousFirstTimestampMillis) return 0
    val idx = newTimestamps.indexOfFirst { it >= previousFirstTimestampMillis }
    return if (idx > 0) idx else 0
}

/**
 * Computes the next scroll-back offset so the data point under [centroidX] stays anchored
 * horizontally while zooming X from [oldScaleFactor] to [newScaleFactor].
 */
fun computeAnchoredScrollBack(
    currentScrollBackPx: Float,
    usableSpanPx: Float,
    anchorRightX: Float,
    centroidX: Float,
    oldScaleFactor: Float,
    newScaleFactor: Float,
    minScrollBackPx: Float = 0f
): Float {
    if (usableSpanPx <= 0f || oldScaleFactor <= 0f || newScaleFactor <= 0f) return 0f
    val oldVirtualWidth = usableSpanPx * oldScaleFactor
    val newVirtualWidth = usableSpanPx * newScaleFactor
    val safeMinScroll = minScrollBackPx.coerceAtMost(0f)
    val newMaxScroll = (newVirtualWidth - usableSpanPx).coerceAtLeast(0f)
    if (newMaxScroll <= safeMinScroll) return 0f

    val oldMaxScroll = (oldVirtualWidth - usableSpanPx).coerceAtLeast(0f)
    val clampedOldScroll = currentScrollBackPx.coerceIn(safeMinScroll, oldMaxScroll)
    val oldVirtualLeft = anchorRightX + clampedOldScroll - oldVirtualWidth
    val focalFraction = ((centroidX - oldVirtualLeft) / oldVirtualWidth).coerceIn(0f, 1f)
    val newVirtualLeft = centroidX - focalFraction * newVirtualWidth
    return (newVirtualLeft - anchorRightX + newVirtualWidth).coerceIn(safeMinScroll, newMaxScroll)
}

/**
 * Converts a vertical drag delta on the right Y-axis bar into a multiplicative Y zoom factor.
 * Dragging UP (negative dragAmount) zooms IN (> 1f); dragging DOWN zooms OUT (< 1f).
 */
fun computeYZoomDeltaFactor(verticalDragPx: Float): Float {
    return exp(-verticalDragPx * Y_DRAG_ZOOM_SENSITIVITY)
}

/**
 * Detects two-finger pinch gestures on a chart without interfering with 1-finger horizontal pan,
 * 1-finger tap gestures, or parent vertical scroll.
 */
suspend fun PointerInputScope.detectChartPinchZoom(
    onPinchZoom: (zoomFactor: Float, centroidX: Float) -> Unit
) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false)
        var pinching = false
        do {
            val event = awaitPointerEvent()
            val pressedCount = event.changes.count { it.pressed }
            if (pressedCount >= 2) {
                val zoomChange = event.calculateZoom()
                val centroid = event.calculateCentroid(useCurrent = false)
                if (zoomChange.isFinite() && zoomChange > 0f && abs(zoomChange - 1f) > 0.002f) {
                    pinching = true
                    onPinchZoom(zoomChange, centroid.x)
                }
                if (pinching || pressedCount >= 2) {
                    event.changes.forEach { change ->
                        if (change.positionChanged()) {
                            change.consume()
                        }
                    }
                }
            } else {
                pinching = false
            }
        } while (event.changes.any { it.pressed })
    }
}

/**
 * Handles smooth single-finger 2D panning (X horizontal + Y vertical) when Y-axis zoom/pan is active.
 * Waits for touch slop so single-finger taps still work, and yields immediately when 2+ fingers touch
 * down so pinch-to-zoom remains uninterrupted.
 */
suspend fun PointerInputScope.detectChart2DPan(
    isEnabled: () -> Boolean,
    onPan: (dragX: Float, dragY: Float) -> Unit
) {
    val touchSlop = viewConfiguration.touchSlop
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        if (!isEnabled()) return@awaitEachGesture

        var pastSlop = false
        var totalDx = 0f
        var totalDy = 0f
        var activePointerId = down.id

        while (true) {
            val event = awaitPointerEvent()
            val pressed = event.changes.filter { it.pressed }
            if (pressed.isEmpty()) break
            if (pressed.size >= 2 || !isEnabled()) {
                // Yield to 2-finger pinch zoom
                pastSlop = false
                continue
            }

            val change = pressed.firstOrNull { it.id == activePointerId } ?: pressed.first().also {
                activePointerId = it.id
            }
            val delta = change.positionChange()
            if (delta == Offset.Zero) continue

            if (!pastSlop) {
                totalDx += delta.x
                totalDy += delta.y
                if (totalDx * totalDx + totalDy * totalDy >= touchSlop * touchSlop) {
                    pastSlop = true
                    change.consume()
                    onPan(totalDx, totalDy)
                }
            } else {
                change.consume()
                onPan(delta.x, delta.y)
            }
        }
    }
}

/**
 * Attaches vertical drag zoom + double-tap reset directly on the right Y-axis scale column.
 */
suspend fun PointerInputScope.detectYAxisScaleDrag(
    onDragStart: () -> Unit,
    onDragEnd: () -> Unit,
    onVerticalDragZoom: (zoomMultiplier: Float) -> Unit
) {
    detectVerticalDragGestures(
        onDragStart = { onDragStart() },
        onDragEnd = { onDragEnd() },
        onDragCancel = { onDragEnd() },
        onVerticalDrag = { change, dragAmount ->
            change.consume()
            if (dragAmount != 0f) {
                onVerticalDragZoom(computeYZoomDeltaFactor(dragAmount))
            }
        }
    )
}

suspend fun PointerInputScope.detectYAxisDoubleTapReset(
    onReset: () -> Unit
) {
    detectTapGestures(
        onDoubleTap = { onReset() }
    )
}

/**
 * Draws the horizontal dotted reference line starting from the latest chart value
 * and connecting directly to the highlighted latest-price pill on the right Y-axis bar.
 */
fun DrawScope.drawLatestPriceDottedLineAndBadge(
    latestX: Float,
    latestY: Float,
    chartLeftPx: Float,
    chartRightPx: Float,
    paddingTop: Float,
    plotBottom: Float,
    yLabelEndInsetPx: Float,
    badgeTextLayout: TextLayoutResult,
    accentColor: Color,
    alpha: Float = 1f
) {
    val clampedAlpha = alpha.coerceIn(0f, 1f)
    if (clampedAlpha <= 0.02f) return

    val badgePadH = 5.dp.toPx()
    val badgePadV = 2.5.dp.toPx()
    val badgeWidth = badgeTextLayout.size.width + badgePadH * 2f
    val badgeHeight = badgeTextLayout.size.height + badgePadV * 2f
    val badgeLeft = (chartRightPx - badgeWidth - (yLabelEndInsetPx * 0.5f))
        .coerceAtLeast(chartLeftPx)

    val isWithinPlotY = latestY in (paddingTop - 2.dp.toPx())..(plotBottom + 2.dp.toPx())
    val clampedCenterY = latestY.coerceIn(
        minimumValue = (paddingTop + badgeHeight / 2f).coerceAtMost(plotBottom),
        maximumValue = (plotBottom - badgeHeight / 2f).coerceAtLeast(paddingTop)
    )
    val lineY = if (isWithinPlotY) latestY else clampedCenterY

    // Dotted horizontal line connecting latest value to the right Y-axis price pill
    val lineStartX = if (latestX in chartLeftPx..badgeLeft) {
        latestX
    } else {
        chartLeftPx
    }
    if (badgeLeft > lineStartX + 2.dp.toPx()) {
        drawLine(
            color = accentColor.copy(alpha = (if (isWithinPlotY) 0.85f else 0.45f) * clampedAlpha),
            start = Offset(lineStartX, lineY),
            end = Offset(badgeLeft, lineY),
            strokeWidth = 1.2.dp.toPx(),
            cap = StrokeCap.Round,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 5f), 0f)
        )
    }

    // Highlighted price pill anchored on the right Y-axis
    val badgeTop = (clampedCenterY - badgeHeight / 2f)
        .coerceIn(0f, (size.height - badgeHeight).coerceAtLeast(0f))
    drawRoundRect(
        color = accentColor.copy(alpha = clampedAlpha),
        topLeft = Offset(badgeLeft, badgeTop),
        size = Size(badgeWidth, badgeHeight),
        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
    )

    drawText(
        textLayoutResult = badgeTextLayout,
        topLeft = Offset(
            x = badgeLeft + badgePadH,
            y = badgeTop + badgePadV
        ),
        alpha = clampedAlpha
    )
}

fun latestPriceBadgeContentColor(accentColor: Color): Color {
    return if (accentColor.luminance() > 0.4f) Color(0xFF052E16) else Color.White
}

@Composable
fun ChartZoomResetBadge(
    visible: Boolean,
    onReset: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier
    ) {
        val shape = RoundedCornerShape(6.dp)
        Box(
            modifier = Modifier
                .clip(shape)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.92f))
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
                .clickable(onClick = onReset)
                .testTag("chart_zoom_reset_button")
                .padding(horizontal = 8.dp, vertical = 3.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = stringResource(R.string.chart_zoom_reset_auto),
                style = MaterialTheme.typography.labelSmall,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.scrim
            )
        }
    }
}

@Composable
fun ChartHistoryLoadingBadge(
    visible: Boolean,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier
    ) {
        val loadingCd = stringResource(R.string.chart_history_loading_cd)
        val shape = RoundedCornerShape(6.dp)
        Box(
            modifier = Modifier
                .clip(shape)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.92f))
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
                .semantics { contentDescription = loadingCd }
                .testTag("chart_history_loading_badge")
                .padding(horizontal = 6.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(11.dp),
                strokeWidth = 1.6.dp,
                color = MaterialTheme.colorScheme.scrim
            )
        }
    }
}
