package br.com.terras.app.coins.detail.presentation

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.terras.app.common.formatAxisMoney
import br.com.terras.app.dsm.ui.theme.MoneyFontFamily
import br.com.terras.app.simbot.domain.SimBotChartOverlay
import java.util.Locale
import kotlin.math.abs

internal enum class SimBotLevelKind {
    ENTRY,
    STOP_LOSS,
    TARGET_1,
    TARGET_2
}

internal data class SimBotChartLevel(
    val kind: SimBotLevelKind,
    val label: String,
    val priceUsd: Double
)

internal data class ClassifiedSimBotLevels(
    val inRange: List<SimBotChartLevel>,
    val aboveRange: List<SimBotChartLevel>,
    val belowRange: List<SimBotChartLevel>
)

internal data class SimBotBadgePlacement(
    val level: SimBotChartLevel,
    val lineY: Float,
    val badgeCenterY: Float
)

/**
 * Extracts active SimBot price levels according to trading overlay visibility rules:
 * - While ARMED (not yet executed): only the entry trigger level (LONG/SHORT).
 * - Once open (OPEN / PARTIAL_TP1): entry (avgEntryPrice), SL, TP1 (only if not hit yet), and TP2.
 */
internal fun resolveSimBotChartLevels(overlay: SimBotChartOverlay?): List<SimBotChartLevel> {
    if (overlay == null) return emptyList()
    val trades = overlay.activeTrades.ifEmpty { listOfNotNull(overlay.activeTrade) }
    if (trades.isEmpty()) return emptyList()
    val showOrderIndex = trades.size > 1

    val levels = ArrayList<SimBotChartLevel>(trades.size * 4)
    trades.forEachIndexed { index, active ->
        val prefix = if (showOrderIndex) "#${index + 1} " else ""
        val isPositionOpen = active.status.isPositionOpen
        val entryPrice = if (isPositionOpen && active.avgEntryPrice > 0.0) {
            active.avgEntryPrice
        } else {
            active.entryTriggerPrice
        }

        if (entryPrice.isFinite() && entryPrice > 0.0) {
            levels.add(
                SimBotChartLevel(
                    kind = SimBotLevelKind.ENTRY,
                    label = "${prefix}${active.direction.name}",
                    priceUsd = entryPrice
                )
            )
        }

        if (isPositionOpen) {
            if (active.currentStopLossPrice.isFinite() && active.currentStopLossPrice > 0.0) {
                levels.add(
                    SimBotChartLevel(
                        kind = SimBotLevelKind.STOP_LOSS,
                        label = "${prefix}SL",
                        priceUsd = active.currentStopLossPrice
                    )
                )
            }
            if (!active.tp1Hit && active.target1Price.isFinite() && active.target1Price > 0.0) {
                levels.add(
                    SimBotChartLevel(
                        kind = SimBotLevelKind.TARGET_1,
                        label = "${prefix}TP1",
                        priceUsd = active.target1Price
                    )
                )
            }
            if (active.target2Price.isFinite() && active.target2Price > 0.0) {
                levels.add(
                    SimBotChartLevel(
                        kind = SimBotLevelKind.TARGET_2,
                        label = "${prefix}TP2",
                        priceUsd = active.target2Price
                    )
                )
            }
        }
    }
    return levels
}

/**
 * Classifies levels against the chart's current visible Y-axis price bounds so out-of-range
 * levels are never falsely clamped onto the top or bottom edge of the plot.
 */
internal fun classifySimBotLevels(
    levels: List<SimBotChartLevel>,
    minVisiblePrice: Double,
    maxVisiblePrice: Double
): ClassifiedSimBotLevels {
    if (levels.isEmpty() || !minVisiblePrice.isFinite() || !maxVisiblePrice.isFinite() || maxVisiblePrice < minVisiblePrice) {
        return ClassifiedSimBotLevels(emptyList(), emptyList(), emptyList())
    }
    val span = (maxVisiblePrice - minVisiblePrice).coerceAtLeast(0.0)
    val epsilon = (span * 1e-4).coerceAtLeast(1e-9)
    val inRange = ArrayList<SimBotChartLevel>(levels.size)
    val above = ArrayList<SimBotChartLevel>(levels.size)
    val below = ArrayList<SimBotChartLevel>(levels.size)

    levels.forEach { level ->
        when {
            level.priceUsd > maxVisiblePrice + epsilon -> above.add(level)
            level.priceUsd < minVisiblePrice - epsilon -> below.add(level)
            else -> inRange.add(level)
        }
    }
    // Sort above closest-to-top first (lowest price first), below closest-to-bottom first (highest price first)
    above.sortBy { it.priceUsd }
    below.sortByDescending { it.priceUsd }
    return ClassifiedSimBotLevels(
        inRange = inRange,
        aboveRange = above,
        belowRange = below
    )
}

/**
 * Deterministic vertical anti-collision solver for inline SimBot price level badges.
 * Preserves each level's true [lineY] while nudging overlapping pills apart inside `minY..maxY`.
 */
internal fun resolveSimBotBadgePlacements(
    entries: List<Pair<SimBotChartLevel, Float>>,
    minY: Float,
    maxY: Float,
    minSpacingPx: Float
): List<SimBotBadgePlacement> {
    if (entries.isEmpty()) return emptyList()
    val safeMinY = minY.coerceAtMost(maxY)
    val safeMaxY = maxY.coerceAtLeast(safeMinY)
    val sorted = entries.sortedBy { it.second }
    val centers = FloatArray(sorted.size) { i ->
        sorted[i].second.coerceIn(safeMinY, safeMaxY)
    }

    // Forward pass: push overlapping lower badges down
    for (i in 1 until centers.size) {
        val minAllowed = centers[i - 1] + minSpacingPx
        if (centers[i] < minAllowed) {
            centers[i] = minAllowed
        }
    }

    // Clamp last badge inside bottom bound, then backward pass to reclaim upward space
    if (centers.last() > safeMaxY) {
        centers[centers.lastIndex] = safeMaxY
        for (i in centers.lastIndex - 1 downTo 0) {
            val maxAllowed = centers[i + 1] - minSpacingPx
            if (centers[i] > maxAllowed) {
                centers[i] = maxAllowed
            }
        }
    }

    // Final safety clamp inside [safeMinY, safeMaxY]
    for (i in centers.indices) {
        centers[i] = centers[i].coerceIn(safeMinY, safeMaxY)
    }

    return sorted.mapIndexed { idx, (level, lineY) ->
        SimBotBadgePlacement(
            level = level,
            lineY = lineY,
            badgeCenterY = centers[idx]
        )
    }
}

/**
 * Pixel-accurate Canvas renderer for active SimBot trading levels (LONG/SHORT, SL, TP1, TP2).
 *
 * Rendered directly inside both [BarChartCompose] and [LineChartCompose] using the chart's own
 * [priceToY] mapping, visible `minVisiblePrice..maxVisiblePrice` bounds, and plot area so lines
 * always stay aligned with candles/curve and right Y-axis labels across every timeframe and zoom.
 */
internal fun DrawScope.drawChartSimBotOverlay(
    simBotOverlay: SimBotChartOverlay?,
    minVisiblePrice: Double,
    maxVisiblePrice: Double,
    chartLeftPx: Float,
    chartRightPx: Float,
    plotTopPx: Float,
    plotBottomPx: Float,
    yAxisReservedWidthPx: Float,
    priceToY: (Double) -> Float,
    textMeasurer: TextMeasurer,
    entryColor: Color,
    stopColor: Color,
    targetColor: Color,
    pillFillColor: Color,
    alpha: Float = 1f,
    fxRate: Double = 1.0,
    priceLocale: Locale = Locale.US
) {
    val effectiveAlpha = alpha.coerceIn(0f, 1f)
    if (effectiveAlpha <= 0.01f) return
    val levels = resolveSimBotChartLevels(simBotOverlay)
    if (levels.isEmpty()) return
    if (chartRightPx <= chartLeftPx + 1f || plotBottomPx <= plotTopPx + 1f) return

    val classified = classifySimBotLevels(
        levels = levels,
        minVisiblePrice = minVisiblePrice,
        maxVisiblePrice = maxVisiblePrice
    )

    fun colorFor(kind: SimBotLevelKind): Color = when (kind) {
        SimBotLevelKind.ENTRY -> entryColor
        SimBotLevelKind.STOP_LOSS -> stopColor
        SimBotLevelKind.TARGET_1, SimBotLevelKind.TARGET_2 -> targetColor
    }

    val badgeHorizontalPad = 5.dp.toPx()
    val badgeVerticalPad = 2.dp.toPx()
    val badgeLeftMargin = 6.dp.toPx()
    val lineToBadgeGap = 4.dp.toPx()
    val badgeBorderWidth = 0.9.dp.toPx()
    val pillMaxRight = (chartRightPx - yAxisReservedWidthPx - 4.dp.toPx())
        .coerceAtLeast(chartLeftPx + 40.dp.toPx())

    val dashEffect = PathEffect.dashPathEffect(
        intervals = floatArrayOf(6.dp.toPx(), 4.dp.toPx()),
        phase = 0f
    )

    // 1. Draw in-range horizontal price lines and vertically anti-collided inline badges
    val inRangeEntries = classified.inRange.mapNotNull { level ->
        val y = priceToY(level.priceUsd)
        if (y.isFinite()) level to y else null
    }

    if (inRangeEntries.isNotEmpty()) {
        val topSafePad = if (classified.aboveRange.isNotEmpty()) 22.dp.toPx() else 9.dp.toPx()
        val bottomSafePad = if (classified.belowRange.isNotEmpty()) 22.dp.toPx() else 9.dp.toPx()
        val placements = resolveSimBotBadgePlacements(
            entries = inRangeEntries,
            minY = (plotTopPx + topSafePad).coerceAtMost(plotBottomPx),
            maxY = (plotBottomPx - bottomSafePad).coerceAtLeast(plotTopPx),
            minSpacingPx = 19.dp.toPx()
        )

        placements.forEach { placement ->
            val level = placement.level
            val baseColor = colorFor(level.kind)
            val isSecondaryTarget = level.kind == SimBotLevelKind.TARGET_2
            val lineAlpha = (if (isSecondaryTarget) 0.72f else 0.90f) * effectiveAlpha
            val strokeWidthPx = if (isSecondaryTarget) 1.15.dp.toPx() else 1.4.dp.toPx()

            val formattedPrice = (level.priceUsd * fxRate).formatAxisMoney(priceLocale)
            val badgeText = "${level.label} $formattedPrice"
            val badgeStyle = TextStyle(
                fontFamily = MoneyFontFamily,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum",
                color = baseColor.copy(alpha = effectiveAlpha)
            )
            val measured = textMeasurer.measure(text = badgeText, style = badgeStyle)
            val pillWidth = measured.size.width + badgeHorizontalPad * 2f
            val pillHeight = measured.size.height + badgeVerticalPad * 2f
            val pillLeft = chartLeftPx + badgeLeftMargin
            val pillRight = (pillLeft + pillWidth).coerceAtMost(pillMaxRight)
            val isAlignedWithLine = abs(placement.badgeCenterY - placement.lineY) <= (pillHeight * 0.65f)

            val lineStartX = if (isAlignedWithLine) {
                (pillRight + lineToBadgeGap).coerceAtMost(chartRightPx)
            } else {
                chartLeftPx
            }

            if (chartRightPx > lineStartX) {
                drawLine(
                    color = baseColor.copy(alpha = lineAlpha),
                    start = Offset(lineStartX, placement.lineY),
                    end = Offset(chartRightPx, placement.lineY),
                    strokeWidth = strokeWidthPx,
                    cap = StrokeCap.Round,
                    pathEffect = dashEffect
                )
            }

            if (!isAlignedWithLine && pillRight < chartRightPx - 4.dp.toPx()) {
                val anchorX = pillRight + 2.dp.toPx()
                drawLine(
                    color = baseColor.copy(alpha = lineAlpha * 0.65f),
                    start = Offset(anchorX, placement.lineY),
                    end = Offset(anchorX, placement.badgeCenterY),
                    strokeWidth = 0.85.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            val pillTop = placement.badgeCenterY - (pillHeight / 2f)
            val corner = CornerRadius(5.dp.toPx(), 5.dp.toPx())
            drawRoundRect(
                color = pillFillColor.copy(alpha = 0.90f * effectiveAlpha),
                topLeft = Offset(pillLeft, pillTop),
                size = Size(pillWidth, pillHeight),
                cornerRadius = corner
            )
            drawRoundRect(
                color = baseColor.copy(alpha = 0.65f * effectiveAlpha),
                topLeft = Offset(pillLeft, pillTop),
                size = Size(pillWidth, pillHeight),
                cornerRadius = corner,
                style = Stroke(width = badgeBorderWidth)
            )
            drawText(
                textLayoutResult = measured,
                topLeft = Offset(
                    x = pillLeft + badgeHorizontalPad,
                    y = pillTop + badgeVerticalPad
                )
            )
        }
    }

    // 2. Render compact off-screen indicators (↑ above visible range / ↓ below visible range)
    //    without drawing false clamped horizontal lines.
    fun drawOffscreenStrip(
        offscreenLevels: List<SimBotChartLevel>,
        arrowPrefix: String,
        stripTopY: Float
    ) {
        if (offscreenLevels.isEmpty()) return
        var cursorX = chartLeftPx + badgeLeftMargin
        val gapX = 4.dp.toPx()
        val corner = CornerRadius(5.dp.toPx(), 5.dp.toPx())

        offscreenLevels.forEach { level ->
            val baseColor = colorFor(level.kind)
            val formattedPrice = (level.priceUsd * fxRate).formatAxisMoney(priceLocale)
            val badgeText = "$arrowPrefix ${level.label} $formattedPrice"
            val badgeStyle = TextStyle(
                fontFamily = MoneyFontFamily,
                fontSize = 9.sp,
                fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = "tnum",
                color = baseColor.copy(alpha = 0.92f * effectiveAlpha)
            )
            val measured = textMeasurer.measure(text = badgeText, style = badgeStyle)
            val pillWidth = measured.size.width + badgeHorizontalPad * 2f
            val pillHeight = measured.size.height + badgeVerticalPad * 2f
            if (cursorX + pillWidth > pillMaxRight) return@forEach

            drawRoundRect(
                color = pillFillColor.copy(alpha = 0.88f * effectiveAlpha),
                topLeft = Offset(cursorX, stripTopY),
                size = Size(pillWidth, pillHeight),
                cornerRadius = corner
            )
            drawRoundRect(
                color = baseColor.copy(alpha = 0.48f * effectiveAlpha),
                topLeft = Offset(cursorX, stripTopY),
                size = Size(pillWidth, pillHeight),
                cornerRadius = corner,
                style = Stroke(width = badgeBorderWidth)
            )
            drawText(
                textLayoutResult = measured,
                topLeft = Offset(
                    x = cursorX + badgeHorizontalPad,
                    y = stripTopY + badgeVerticalPad
                )
            )
            cursorX += pillWidth + gapX
        }
    }

    if (classified.aboveRange.isNotEmpty()) {
        drawOffscreenStrip(
            offscreenLevels = classified.aboveRange,
            arrowPrefix = "↑",
            stripTopY = (plotTopPx - 14.dp.toPx()).coerceAtLeast(2.dp.toPx())
        )
    }

    if (classified.belowRange.isNotEmpty()) {
        val sampleHeight = 16.dp.toPx()
        drawOffscreenStrip(
            offscreenLevels = classified.belowRange,
            arrowPrefix = "↓",
            stripTopY = (plotBottomPx - sampleHeight - 2.dp.toPx()).coerceAtLeast(plotTopPx)
        )
    }
}
