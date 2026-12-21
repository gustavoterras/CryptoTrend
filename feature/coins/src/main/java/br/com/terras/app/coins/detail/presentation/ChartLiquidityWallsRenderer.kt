package br.com.terras.app.coins.detail.presentation

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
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
import br.com.terras.app.coins.detail.domain.ChartLiquidityWallsBuilder
import br.com.terras.app.coins.detail.domain.ChartLiquidityWallsOverlay
import br.com.terras.app.coins.detail.domain.WallBadgeInput
import br.com.terras.app.common.onchain.OrderBookWallSide
import br.com.terras.app.common.onchain.WhaleFlowCalculator
import br.com.terras.app.dsm.ui.theme.MoneyFontFamily
import kotlin.math.abs

/**
 * Two-pass Canvas renderer for live Buy/Sell Liquidity Walls on both Line and Candlestick charts.
 *
 * - Pass 1 ([drawBands] = true): soft horizontal translucent liquidity ribbons behind candles/curve.
 * - Pass 2 ([drawLinesAndBadges] = true): crisp horizontal anchor lines (solid for rank #1, dashed
 *   for secondary walls) and left-aligned volume badges with deterministic vertical anti-collision.
 */
fun DrawScope.drawChartLiquidityWallsOverlay(
    wallsOverlay: ChartLiquidityWallsOverlay,
    minVisiblePrice: Double,
    maxVisiblePrice: Double,
    chartLeftPx: Float,
    chartRightPx: Float,
    plotTopPx: Float,
    plotBottomPx: Float,
    priceToY: (Double) -> Float,
    textMeasurer: TextMeasurer,
    isDark: Boolean,
    alpha: Float = 1f,
    revealProgress: Float = 1f,
    drawBands: Boolean = true,
    drawLinesAndBadges: Boolean = true,
    fxRate: Double = 1.0,
    vsCurrency: String = "usd"
) {
    val effectiveAlpha = (alpha * revealProgress).coerceIn(0f, 1f)
    if (effectiveAlpha <= 0.01f || !wallsOverlay.hasWalls) return
    val chartWidth = chartRightPx - chartLeftPx
    if (chartWidth <= 1f || plotBottomPx <= plotTopPx) return

    val visibleWalls = ChartLiquidityWallsBuilder.filterVisible(
        overlay = wallsOverlay,
        minVisiblePrice = minVisiblePrice,
        maxVisiblePrice = maxVisiblePrice
    )
    if (visibleWalls.isEmpty()) return

    val bidLineBaseColor = if (isDark) Color(0xFF4BFF7A) else Color(0xFF00C853)
    val askLineBaseColor = if (isDark) Color(0xFFFF5A52) else Color(0xFFE04838)
    val bidBadgeFill = if (isDark) Color(0xFF103A1E) else Color(0xFFD4FFE2)
    val askBadgeFill = if (isDark) Color(0xFF281214) else Color(0xFFFFF0EE)
    val bidBadgeTextColor = if (isDark) Color(0xFF66FF8E) else Color(0xFF006128)
    val askBadgeTextColor = if (isDark) Color(0xFFFF8F88) else Color(0xFFC02D22)

    val badgeInputs = ArrayList<WallBadgeInput>(visibleWalls.size)
    visibleWalls.forEach { wall ->
        val y = priceToY(wall.price)
        if (y.isFinite() && y in plotTopPx..plotBottomPx) {
            badgeInputs.add(WallBadgeInput(wall = wall, lineY = y))
        }
    }
    if (badgeInputs.isEmpty()) return

    if (drawBands) {
        badgeInputs.forEach { input ->
            val wall = input.wall
            val isPrimary = wall.rank == 0
            val baseColor = if (wall.side == OrderBookWallSide.BID) bidLineBaseColor else askLineBaseColor
            val halfHeightPx = if (isPrimary) {
                (7.5f + 2.5f * wall.strengthRatio).dp.toPx()
            } else {
                (4.5f + 2.0f * wall.strengthRatio).dp.toPx()
            }
            val topY = (input.lineY - halfHeightPx).coerceAtLeast(plotTopPx)
            val bottomY = (input.lineY + halfHeightPx).coerceAtMost(plotBottomPx)
            val bandHeight = bottomY - topY
            if (bandHeight > 0.5f) {
                val centerAlpha = (
                    (if (isPrimary) 0.16f else 0.09f) *
                        (0.65f + 0.35f * wall.strengthRatio) *
                        effectiveAlpha
                    ).coerceIn(0f, 0.24f)
                val edgeAlpha = (centerAlpha * 0.12f).coerceIn(0f, 0.05f)
                drawRect(
                    brush = Brush.verticalGradient(
                        0.0f to baseColor.copy(alpha = edgeAlpha),
                        0.5f to baseColor.copy(alpha = centerAlpha),
                        1.0f to baseColor.copy(alpha = edgeAlpha),
                        startY = topY,
                        endY = bottomY
                    ),
                    topLeft = Offset(chartLeftPx, topY),
                    size = Size(chartWidth, bandHeight)
                )
            }
        }
    }

    if (!drawLinesAndBadges) return

    val badgeVerticalMarginPx = 10.dp.toPx()
    val badgeMinSpacingPx = 19.dp.toPx()
    val placements = ChartLiquidityWallsBuilder.resolveBadgeLayout(
        entries = badgeInputs,
        minY = (plotTopPx + badgeVerticalMarginPx).coerceAtMost(plotBottomPx),
        maxY = (plotBottomPx - badgeVerticalMarginPx).coerceAtLeast(plotTopPx),
        minSpacingPx = badgeMinSpacingPx
    )

    val secondaryDashEffect = PathEffect.dashPathEffect(
        intervals = floatArrayOf(5.dp.toPx(), 4.dp.toPx()),
        phase = 0f
    )
    val badgeHorizontalPaddingPx = 5.5.dp.toPx()
    val badgeVerticalPaddingPx = 2.dp.toPx()
    val badgeLeftMarginPx = 6.dp.toPx()
    val lineToBadgeGapPx = 4.dp.toPx()
    val badgeBorderWidthPx = 0.85.dp.toPx()

    placements.forEach { placement ->
        val wall = placement.wall
        val isPrimary = wall.rank == 0
        val isBid = wall.side == OrderBookWallSide.BID
        val baseColor = if (isBid) bidLineBaseColor else askLineBaseColor
        val badgeFill = if (isBid) bidBadgeFill else askBadgeFill
        val badgeTextColor = if (isBid) bidBadgeTextColor else askBadgeTextColor
        val lineAlpha = (
            (if (isPrimary) 0.86f else 0.56f + 0.22f * wall.strengthRatio) * effectiveAlpha
            ).coerceIn(0f, 1f)
        val strokeWidthPx = if (isPrimary) 1.35.dp.toPx() else 1.05.dp.toPx()

        val badgeStyle = TextStyle(
            fontFamily = MoneyFontFamily,
            fontSize = 9.5.sp,
            fontWeight = if (isPrimary) FontWeight.Bold else FontWeight.SemiBold,
            color = badgeTextColor.copy(alpha = effectiveAlpha)
        )

        val sidePrefix = if (isBid) "▲" else "▼"
        val formattedNotional = WhaleFlowCalculator.formatCompactCurrency(
            amount = wall.notionalUsd,
            usdToLocalRate = fxRate,
            vsCurrency = vsCurrency
        )
        val badgeText = if (wall.distanceFormatted.isNotBlank()) {
            "$sidePrefix $formattedNotional · ${wall.distanceFormatted}"
        } else {
            "$sidePrefix $formattedNotional"
        }
        val measuredBadge = if (placement.showBadge) {
            textMeasurer.measure(
                text = badgeText,
                style = badgeStyle
            )
        } else {
            null
        }

        val pillWidth = measuredBadge?.let { it.size.width + badgeHorizontalPaddingPx * 2f } ?: 0f
        val pillHeight = measuredBadge?.let { it.size.height + badgeVerticalPaddingPx * 2f } ?: 0f
        val pillLeft = chartLeftPx + badgeLeftMarginPx
        val pillRight = (pillLeft + pillWidth).coerceAtMost(chartRightPx - 4.dp.toPx())
        val isAlignedWithLine = measuredBadge != null &&
            abs(placement.badgeCenterY - placement.lineY) <= (pillHeight * 0.65f)

        val lineStartX = if (isAlignedWithLine) {
            (pillRight + lineToBadgeGapPx).coerceAtMost(chartRightPx)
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
                pathEffect = if (isPrimary) null else secondaryDashEffect
            )
        }

        if (measuredBadge != null) {
            val pillTop = placement.badgeCenterY - (pillHeight / 2f)
            val corner = CornerRadius(pillHeight / 2f, pillHeight / 2f)
            val fillColor = badgeFill.copy(alpha = (if (isDark) 0.92f else 0.95f) * effectiveAlpha)
            val borderColor = baseColor.copy(
                alpha = (if (isPrimary) 0.78f else 0.52f) * effectiveAlpha
            )

            // If badge was nudged vertically to prevent overlap, draw a crisp micro-connector to its line.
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

            drawRoundRect(
                color = fillColor,
                topLeft = Offset(pillLeft, pillTop),
                size = Size(pillWidth, pillHeight),
                cornerRadius = corner
            )
            drawRoundRect(
                color = borderColor,
                topLeft = Offset(pillLeft, pillTop),
                size = Size(pillWidth, pillHeight),
                cornerRadius = corner,
                style = Stroke(width = badgeBorderWidthPx)
            )
            drawText(
                textLayoutResult = measuredBadge,
                topLeft = Offset(
                    x = pillLeft + badgeHorizontalPaddingPx,
                    y = pillTop + badgeVerticalPaddingPx
                )
            )
        }
    }
}
