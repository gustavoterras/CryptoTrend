package br.com.terras.app.coins.detail.presentation

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.terras.app.coins.detail.domain.ChartTradeMarkerVO
import br.com.terras.app.coins.detail.domain.CoinPortfolioInsightVO
import br.com.terras.app.coins.detail.domain.model.DataPoint
import br.com.terras.app.cryptotrend.core.dsm.R
import br.com.terras.app.database.portfolio.PortfolioTransactionType
import br.com.terras.app.dsm.ui.component.OdometerText
import br.com.terras.app.dsm.ui.theme.LocalIsDarkTheme
import br.com.terras.app.dsm.ui.theme.MoneyFontFamily
import br.com.terras.app.dsm.ui.theme.asMoneyStyle
import java.time.Instant
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

data class PositionedChartTradeMarker(
    val marker: ChartTradeMarkerVO,
    val center: Offset
)

internal fun buyMarkerColor(isDark: Boolean): Color =
    if (isDark) Color(0xFF4BFF7A) else Color(0xFF00A846)

internal fun sellMarkerColor(isDark: Boolean): Color =
    if (isDark) Color(0xFFFF5A52) else Color(0xFFE04838)

private const val PRICE_MATCH_EPSILON = 1e-6

private fun trailingClockToleranceMillis(minTs: Long, maxTs: Long): Long {
    val span = (maxTs - minTs).coerceAtLeast(0L)
    return max((span * 0.02).toLong(), 15L * 60L * 1000L)
}

private fun localDayBoundsMillis(timestampMillis: Long, zoneId: ZoneId): Pair<Long, Long> {
    val localDate = Instant.ofEpochMilli(timestampMillis).atZone(zoneId).toLocalDate()
    val startMillis = localDate.atStartOfDay(zoneId).toInstant().toEpochMilli()
    val endMillis = localDate.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli() - 1L
    return startMillis to endMillis
}

private fun smoothstep(s: Double): Double = s * s * (3.0 - 2.0 * s)

private fun horizontalBezierX(s: Double): Double = s * (1.5 + s * (-1.5 + s))

private fun solveSmoothstep(target: Double): Double {
    val clamped = target.coerceIn(0.0, 1.0)
    if (clamped <= 0.0) return 0.0
    if (clamped >= 1.0) return 1.0
    var lo = 0.0
    var hi = 1.0
    repeat(28) {
        val mid = (lo + hi) * 0.5
        if (smoothstep(mid) < clamped) lo = mid else hi = mid
    }
    return (lo + hi) * 0.5
}

private fun solveHorizontalBezierX(targetX: Double): Double {
    val clamped = targetX.coerceIn(0.0, 1.0)
    if (clamped <= 0.0) return 0.0
    if (clamped >= 1.0) return 1.0
    var lo = 0.0
    var hi = 1.0
    repeat(28) {
        val mid = (lo + hi) * 0.5
        if (horizontalBezierX(mid) < clamped) lo = mid else hi = mid
    }
    return (lo + hi) * 0.5
}

private fun resolveTimestampLineFraction(
    data: List<DataPoint>,
    timestampMillis: Long
): Float {
    val minTs = data.first().timestampMillis
    val maxTs = data.last().timestampMillis
    val clampedTs = timestampMillis.coerceIn(minTs, maxTs)
    for (i in 0 until data.lastIndex) {
        val tsA = data[i].timestampMillis
        val tsB = data[i + 1].timestampMillis
        if (clampedTs <= tsB || i == data.lastIndex - 1) {
            val segSpan = tsB - tsA
            val localT = if (segSpan > 0L) {
                ((clampedTs - tsA).toDouble() / segSpan.toDouble()).toFloat().coerceIn(0f, 1f)
            } else {
                0f
            }
            return ((i + localT) / data.lastIndex.toFloat()).coerceIn(0f, 1f)
        }
    }
    return 1f
}

private fun resolveLineDatePriceFraction(
    data: List<DataPoint>,
    marker: ChartTradeMarkerVO,
    zoneId: ZoneId
): Float {
    val (dayStart, dayEnd) = localDayBoundsMillis(marker.timestampMillis, zoneId)
    val targetPrice = marker.unitPrice
    val lastIdxFloat = data.lastIndex.toFloat()
    val minTs = data.first().timestampMillis
    val maxTs = data.last().timestampMillis
    val upperBound = maxTs + trailingClockToleranceMillis(minTs, maxTs)

    var hasOverlap = false
    var closestFraction = 0f
    var closestDiff = Double.POSITIVE_INFINITY
    var closestTimeDiff = Long.MAX_VALUE

    var hasCrossing = false
    var bestCrossingFraction = 0f
    var bestCrossingTimeDiff = Long.MAX_VALUE
    var bestCrossingSegSpan = 0L

    fun considerClosest(fraction: Float, timestampMillis: Long, price: Double) {
        val diff = abs(price - targetPrice)
        val timeDiff = abs(timestampMillis - marker.timestampMillis)
        if (diff < closestDiff - PRICE_MATCH_EPSILON ||
            (abs(diff - closestDiff) <= PRICE_MATCH_EPSILON && timeDiff < closestTimeDiff)
        ) {
            closestDiff = diff
            closestTimeDiff = timeDiff
            closestFraction = fraction
        }
    }

    for (i in 0 until data.lastIndex) {
        val tsA = data[i].timestampMillis
        val tsB = data[i + 1].timestampMillis
        val segMinTs = min(tsA, tsB)
        val segMaxTs = max(tsA, tsB)
        if (segMaxTs < dayStart || segMinTs > dayEnd) continue

        hasOverlap = true
        val segSpan = tsB - tsA
        val tStart = if (segSpan > 0L) {
            ((max(tsA, dayStart) - tsA).toDouble() / segSpan.toDouble()).coerceIn(0.0, 1.0)
        } else {
            0.0
        }
        val tEnd = if (segSpan > 0L) {
            ((min(tsB, dayEnd) - tsA).toDouble() / segSpan.toDouble()).coerceIn(tStart, 1.0)
        } else {
            1.0
        }

        val sStart = solveHorizontalBezierX(tStart)
        val sEnd = solveHorizontalBezierX(tEnd)
        val pA = data[i].y
        val pB = data[i + 1].y
        val priceDelta = pB - pA
        val priceAtStart = pA + priceDelta * smoothstep(sStart)
        val priceAtEnd = pA + priceDelta * smoothstep(sEnd)
        val segLow = min(priceAtStart, priceAtEnd)
        val segHigh = max(priceAtStart, priceAtEnd)

        if (targetPrice >= segLow - PRICE_MATCH_EPSILON && targetPrice <= segHigh + PRICE_MATCH_EPSILON) {
            val matchedS = if (abs(priceDelta) <= PRICE_MATCH_EPSILON) {
                if (segSpan > 0L && marker.timestampMillis in segMinTs..segMaxTs) {
                    val targetT = ((marker.timestampMillis - tsA).toDouble() / segSpan.toDouble()).coerceIn(tStart, tEnd)
                    solveHorizontalBezierX(targetT)
                } else {
                    sStart
                }
            } else {
                val yRatio = ((targetPrice - pA) / priceDelta).coerceIn(0.0, 1.0)
                solveSmoothstep(yRatio).coerceIn(sStart, sEnd)
            }
            val localX = horizontalBezierX(matchedS).toFloat().coerceIn(0f, 1f)
            val fraction = ((i + localX) / lastIdxFloat).coerceIn(0f, 1f)
            val crossingTs = tsA + (localX.toDouble() * segSpan.toDouble()).toLong()
            val timeDiff = abs(crossingTs - marker.timestampMillis)
            if (!hasCrossing || timeDiff < bestCrossingTimeDiff) {
                hasCrossing = true
                bestCrossingFraction = fraction
                bestCrossingTimeDiff = timeDiff
                bestCrossingSegSpan = abs(segSpan)
            }
        }

        val startLocalX = horizontalBezierX(sStart).toFloat()
        val endLocalX = horizontalBezierX(sEnd).toFloat()
        val startTs = tsA + (startLocalX.toDouble() * segSpan.toDouble()).toLong()
        val endTs = tsA + (endLocalX.toDouble() * segSpan.toDouble()).toLong()
        val startFrac = ((i + startLocalX) / lastIdxFloat).coerceIn(0f, 1f)
        val endFrac = ((i + endLocalX) / lastIdxFloat).coerceIn(0f, 1f)
        considerClosest(startFrac, startTs, priceAtStart)
        considerClosest(endFrac, endTs, priceAtEnd)
    }

    if (hasCrossing) {
        if (bestCrossingSegSpan >= 12L * 3_600_000L) {
            return bestCrossingFraction
        }
        val subDailyTolerance = max((bestCrossingSegSpan * 3L) / 2L, 45L * 60L * 1000L)
        if (bestCrossingTimeDiff <= subDailyTolerance || marker.timestampMillis !in minTs..upperBound) {
            return bestCrossingFraction
        }
        return resolveTimestampLineFraction(data, marker.timestampMillis)
    }

    if (marker.timestampMillis in minTs..upperBound) {
        return resolveTimestampLineFraction(data, marker.timestampMillis)
    }

    return if (hasOverlap) {
        closestFraction
    } else {
        resolveTimestampLineFraction(data, marker.timestampMillis)
    }
}

private fun resolveCandleDatePricePosition(
    candles: List<CandlePoint>,
    marker: ChartTradeMarkerVO,
    zoneId: ZoneId
): Pair<Int, Float> {
    val (dayStart, dayEnd) = localDayBoundsMillis(marker.timestampMillis, zoneId)
    val targetPrice = marker.unitPrice

    val exactTimeIndices = mutableListOf<Int>()
    val dayIndices = mutableListOf<Int>()
    for (i in candles.indices) {
        val candle = candles[i]
        val cStart = min(candle.startTimestampMillis, candle.endTimestampMillis)
        val cEnd = max(candle.startTimestampMillis, candle.endTimestampMillis)
        if (marker.timestampMillis in cStart..cEnd) {
            exactTimeIndices.add(i)
        }
        if (cEnd >= dayStart && cStart <= dayEnd) {
            dayIndices.add(i)
        }
    }

    if (exactTimeIndices.isNotEmpty()) {
        val priceMatchingIdx = exactTimeIndices.firstOrNull { idx ->
            val candle = candles[idx]
            targetPrice >= candle.low - PRICE_MATCH_EPSILON &&
                targetPrice <= candle.high + PRICE_MATCH_EPSILON
        }
        if (priceMatchingIdx != null) {
            return priceMatchingIdx to 0.5f
        }
        val halfOpenIdx = exactTimeIndices.firstOrNull { idx ->
            val candle = candles[idx]
            val cEnd = max(candle.startTimestampMillis, candle.endTimestampMillis)
            marker.timestampMillis < cEnd
        } ?: exactTimeIndices.last()
        return halfOpenIdx to 0.5f
    }

    if (dayIndices.isNotEmpty()) {
        var bestIndex = dayIndices.first()
        var bestTimeDiff = Long.MAX_VALUE
        var bestPriceDiff = Double.POSITIVE_INFINITY
        for (i in dayIndices) {
            val candle = candles[i]
            val cStart = min(candle.startTimestampMillis, candle.endTimestampMillis)
            val cEnd = max(candle.startTimestampMillis, candle.endTimestampMillis)
            val centerTs = cStart + (cEnd - cStart) / 2L
            val timeDiff = abs(centerTs - marker.timestampMillis)
            val priceDiff = when {
                targetPrice < candle.low -> candle.low - targetPrice
                targetPrice > candle.high -> targetPrice - candle.high
                else -> 0.0
            }
            if (timeDiff < bestTimeDiff || (timeDiff == bestTimeDiff && priceDiff < bestPriceDiff - PRICE_MATCH_EPSILON)) {
                bestTimeDiff = timeDiff
                bestPriceDiff = priceDiff
                bestIndex = i
            }
        }
        return bestIndex to 0.5f
    }

    val minTs = candles.first().startTimestampMillis
    val maxTs = candles.last().endTimestampMillis
    val clampedTs = marker.timestampMillis.coerceIn(minTs, maxTs)
    val candleIndex = candles.indexOfFirst { clampedTs <= it.endTimestampMillis }
        .let { if (it < 0) candles.lastIndex else it }
    val candle = candles[candleIndex]
    val span = (candle.endTimestampMillis - candle.startTimestampMillis).coerceAtLeast(1L)
    val localT = if (candle.endTimestampMillis > candle.startTimestampMillis) {
        ((clampedTs - candle.startTimestampMillis).toDouble() / span.toDouble())
            .toFloat()
            .coerceIn(0.15f, 0.85f)
    } else {
        0.5f
    }
    return candleIndex to localT
}

fun filterVisibleTradeMarkers(
    markers: List<ChartTradeMarkerVO>,
    minTimestampMillis: Long,
    maxTimestampMillis: Long,
    zoneId: ZoneId = ZoneId.systemDefault()
): List<ChartTradeMarkerVO> {
    if (markers.isEmpty() || minTimestampMillis <= 0L || maxTimestampMillis <= minTimestampMillis) {
        return emptyList()
    }
    val upperBound = maxTimestampMillis + trailingClockToleranceMillis(minTimestampMillis, maxTimestampMillis)
    return markers.filter { marker ->
        if (marker.timestampMillis in minTimestampMillis..upperBound) {
            true
        } else {
            val (dayStart, dayEnd) = localDayBoundsMillis(marker.timestampMillis, zoneId)
            dayEnd >= minTimestampMillis && dayStart <= upperBound
        }
    }
}

fun resolveLineTradeMarkers(
    data: List<DataPoint>,
    markers: List<ChartTradeMarkerVO>,
    chartLeftPx: Float,
    chartWidth: Float,
    priceToY: (Double) -> Float,
    paddingTop: Float,
    plotBottom: Float,
    markerRadiusPx: Float,
    viewportLeftPx: Float = chartLeftPx,
    viewportRightPx: Float = chartLeftPx + chartWidth,
    zoneId: ZoneId = ZoneId.systemDefault()
): List<PositionedChartTradeMarker> {
    if (data.size < 2 || markers.isEmpty() || chartWidth <= 0f) return emptyList()

    val minTs = data.first().timestampMillis
    val maxTs = data.last().timestampMillis
    val visible = filterVisibleTradeMarkers(markers, minTs, maxTs, zoneId)
    if (visible.isEmpty()) return emptyList()

    val minY = paddingTop + markerRadiusPx
    val maxY = (plotBottom - markerRadiusPx).coerceAtLeast(minY)
    val allowedLeft = viewportLeftPx - markerRadiusPx
    val allowedRight = viewportRightPx + markerRadiusPx

    return visible.mapNotNull { marker ->
        val fraction = resolveLineDatePriceFraction(
            data = data,
            marker = marker,
            zoneId = zoneId
        )
        val rawX = chartLeftPx + fraction * chartWidth
        if (rawX < allowedLeft || rawX > allowedRight) return@mapNotNull null
        val x = rawX.coerceIn(
            viewportLeftPx + markerRadiusPx,
            (viewportRightPx - markerRadiusPx).coerceAtLeast(viewportLeftPx + markerRadiusPx)
        )
        val y = priceToY(marker.unitPrice).coerceIn(minY, maxY)
        PositionedChartTradeMarker(marker = marker, center = Offset(x, y))
    }
}

fun resolveCandleTradeMarkers(
    candles: List<CandlePoint>,
    markers: List<ChartTradeMarkerVO>,
    chartLeftPx: Float,
    chartWidth: Float,
    priceToY: (Double) -> Float,
    paddingTop: Float,
    chartBottom: Float,
    markerRadiusPx: Float,
    viewportLeftPx: Float = chartLeftPx,
    viewportRightPx: Float = chartLeftPx + chartWidth,
    zoneId: ZoneId = ZoneId.systemDefault()
): List<PositionedChartTradeMarker> {
    if (candles.isEmpty() || markers.isEmpty() || chartWidth <= 0f) return emptyList()

    val minTs = candles.first().startTimestampMillis
    val maxTs = candles.last().endTimestampMillis
    val visible = filterVisibleTradeMarkers(markers, minTs, maxTs, zoneId)
    if (visible.isEmpty()) return emptyList()

    val slotWidth = chartWidth / candles.size
    val minY = paddingTop + markerRadiusPx
    val maxY = (chartBottom - markerRadiusPx).coerceAtLeast(minY)
    val allowedLeft = viewportLeftPx - markerRadiusPx
    val allowedRight = viewportRightPx + markerRadiusPx

    return visible.mapNotNull { marker ->
        val (candleIndex, localT) = resolveCandleDatePricePosition(
            candles = candles,
            marker = marker,
            zoneId = zoneId
        )
        val rawX = chartLeftPx + slotWidth * candleIndex + slotWidth * localT
        if (rawX < allowedLeft || rawX > allowedRight) return@mapNotNull null
        val x = rawX.coerceIn(
            viewportLeftPx + markerRadiusPx,
            (viewportRightPx - markerRadiusPx).coerceAtLeast(viewportLeftPx + markerRadiusPx)
        )
        val y = priceToY(marker.unitPrice).coerceIn(minY, maxY)
        PositionedChartTradeMarker(marker = marker, center = Offset(x, y))
    }
}

fun findNearestTradeMarker(
    tapOffset: Offset,
    positionedMarkers: List<PositionedChartTradeMarker>,
    maxDistancePx: Float
): ChartTradeMarkerVO? {
    var bestMarker: ChartTradeMarkerVO? = null
    var bestDistance = maxDistancePx
    positionedMarkers.forEach { positioned ->
        val dist = hypot(
            (tapOffset.x - positioned.center.x).toDouble(),
            (tapOffset.y - positioned.center.y).toDouble()
        ).toFloat()
        if (dist <= bestDistance) {
            bestDistance = dist
            bestMarker = positioned.marker
        }
    }
    return bestMarker
}

fun DrawScope.drawTradeMarkers(
    positionedMarkers: List<PositionedChartTradeMarker>,
    plotBottom: Float,
    pointFillColor: Color,
    isDark: Boolean,
    selectedMarkerId: Long? = null,
    plotTop: Float = 0f
) {
    if (positionedMarkers.isEmpty()) return

    val stemDashEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 5f), 0f)
    val arrowOffsetPx = 7.dp.toPx()

    positionedMarkers.forEach { positioned ->
        val marker = positioned.marker
        val cx = positioned.center.x
        val cy = positioned.center.y
        val isBuy = marker.type == PortfolioTransactionType.BUY
        val markerColor = if (isBuy) buyMarkerColor(isDark) else sellMarkerColor(isDark)
        val isSelected = selectedMarkerId != null && selectedMarkerId == marker.transactionId

        val arrowHalfSize = if (isSelected) 6.6.dp.toPx() else 5.4.dp.toPx()
        val minCenterY = plotTop + arrowHalfSize + 3.dp.toPx()
        val maxCenterY = (plotBottom - arrowHalfSize - 3.dp.toPx()).coerceAtLeast(minCenterY)
        val preferredArrowY = if (isBuy) cy + arrowOffsetPx else cy - arrowOffsetPx
        val arrowCenterY = when {
            isBuy && preferredArrowY > maxCenterY -> (cy - arrowOffsetPx).coerceIn(minCenterY, maxCenterY)
            !isBuy && preferredArrowY < minCenterY -> (cy + arrowOffsetPx).coerceIn(minCenterY, maxCenterY)
            else -> preferredArrowY.coerceIn(minCenterY, maxCenterY)
        }

        // Subtle vertical guide to the time axis starting cleanly below the marker
        val stemStartY = if (arrowCenterY > cy) {
            arrowCenterY + arrowHalfSize * 0.45f
        } else {
            cy
        }
        if (plotBottom > stemStartY) {
            drawLine(
                color = markerColor.copy(alpha = if (isSelected) 0.78f else 0.36f),
                start = Offset(cx, stemStartY),
                end = Offset(cx, plotBottom),
                strokeWidth = if (isSelected) 1.5.dp.toPx() else 1.dp.toPx(),
                pathEffect = stemDashEffect
            )
        }

        val chevronPath = buildBadgeArrowPath(
            cx = cx,
            cy = arrowCenterY,
            size = arrowHalfSize,
            pointsUp = isBuy
        )

        // Soft shaped aura around the chevron so it pops cleanly without being large
        drawPath(
            path = chevronPath,
            color = markerColor.copy(alpha = if (isSelected) 0.34f else 0.22f),
            style = Stroke(
                width = if (isSelected) 6.5.dp.toPx() else 4.5.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )

        // High-contrast cutout outline separating the chevron from candles/lines
        drawPath(
            path = chevronPath,
            color = pointFillColor,
            style = Stroke(
                width = 2.6.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )

        // Solid vibrant fill
        drawPath(
            path = chevronPath,
            color = markerColor,
            style = Fill
        )
    }
}

private fun buildBadgeArrowPath(
    cx: Float,
    cy: Float,
    size: Float,
    pointsUp: Boolean
): Path = Path().apply {
    val halfWidth = size * 0.96f
    if (pointsUp) {
        moveTo(cx, cy - size)
        lineTo(cx + halfWidth, cy + size * 0.78f)
        lineTo(cx, cy + size * 0.24f)
        lineTo(cx - halfWidth, cy + size * 0.78f)
        close()
    } else {
        moveTo(cx, cy + size)
        lineTo(cx + halfWidth, cy - size * 0.78f)
        lineTo(cx, cy - size * 0.24f)
        lineTo(cx - halfWidth, cy - size * 0.78f)
        close()
    }
}

@Composable
fun ChartTradeMarkersFooter(
    markers: List<ChartTradeMarkerVO>,
    minChartTimestampMillis: Long,
    maxChartTimestampMillis: Long,
    selectedMarker: ChartTradeMarkerVO?,
    onSelectMarker: (ChartTradeMarkerVO?) -> Unit,
    modifier: Modifier = Modifier
) {
    if (markers.isEmpty()) return

    val isDark = LocalIsDarkTheme.current
    val buyColor = buyMarkerColor(isDark)
    val sellColor = sellMarkerColor(isDark)

    val visibleMarkers = filterVisibleTradeMarkers(
        markers = markers,
        minTimestampMillis = minChartTimestampMillis,
        maxTimestampMillis = maxChartTimestampMillis
    )
    val buyMarkers = visibleMarkers.filter { it.type == PortfolioTransactionType.BUY }
    val sellMarkers = visibleMarkers.filter { it.type == PortfolioTransactionType.SELL }
    val hiddenCount = (markers.size - visibleMarkers.size).coerceAtLeast(0)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp)
            .testTag("chart_trade_markers_footer"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (buyMarkers.isNotEmpty()) {
                    val isBuySelected = selectedMarker?.type == PortfolioTransactionType.BUY
                    TradeMarkerVisualPill(
                        label = "${stringResource(R.string.chart_marker_buy)} (${buyMarkers.size})",
                        isBuy = true,
                        accentColor = buyColor,
                        isSelected = isBuySelected,
                        onClick = {
                            val currentIdx = buyMarkers.indexOfFirst { it.transactionId == selectedMarker?.transactionId }
                            val next = buyMarkers[(currentIdx + 1) % buyMarkers.size]
                            onSelectMarker(if (currentIdx >= 0 && buyMarkers.size == 1) null else next)
                        }
                    )
                }
                if (sellMarkers.isNotEmpty()) {
                    val isSellSelected = selectedMarker?.type == PortfolioTransactionType.SELL
                    TradeMarkerVisualPill(
                        label = "${stringResource(R.string.chart_marker_sell)} (${sellMarkers.size})",
                        isBuy = false,
                        accentColor = sellColor,
                        isSelected = isSellSelected,
                        onClick = {
                            val currentIdx = sellMarkers.indexOfFirst { it.transactionId == selectedMarker?.transactionId }
                            val next = sellMarkers[(currentIdx + 1) % sellMarkers.size]
                            onSelectMarker(if (currentIdx >= 0 && sellMarkers.size == 1) null else next)
                        }
                    )
                }
                if (visibleMarkers.isEmpty()) {
                    Text(
                        text = stringResource(R.string.chart_marker_none_in_period, markers.size),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (hiddenCount > 0 && visibleMarkers.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.chart_marker_hidden_count, hiddenCount),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (selectedMarker != null) {
            val isBuy = selectedMarker.type == PortfolioTransactionType.BUY
            val accent = if (isBuy) buyColor else sellColor
            val typeLabel = if (isBuy) {
                stringResource(R.string.chart_marker_buy)
            } else {
                stringResource(R.string.chart_marker_sell)
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(accent.copy(alpha = 0.10f))
                    .clickable { onSelectMarker(null) }
                    .padding(horizontal = 10.dp, vertical = 8.dp)
                    .testTag("chart_selected_marker_callout"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TradeDirectionArrowIcon(
                    pointsUp = isBuy,
                    color = accent,
                    modifier = Modifier.size(16.dp)
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(1.dp)
                ) {
                    Text(
                        text = buildAnnotatedString {
                            append("$typeLabel · ${selectedMarker.quantityFormatted} @ ")
                            withStyle(
                                SpanStyle(
                                    fontFamily = MoneyFontFamily,
                                    fontFeatureSettings = "tnum"
                                )
                            ) {
                                append(selectedMarker.unitPriceFormatted)
                            }
                        },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.surface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = selectedMarker.dateFormatted,
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                        fontWeight = FontWeight.Medium
                    )
                }

                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = stringResource(R.string.action_close),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun TradeMarkerVisualPill(
    label: String,
    isBuy: Boolean,
    accentColor: Color,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(accentColor.copy(alpha = if (isSelected) 0.24f else 0.14f))
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        TradeDirectionArrowIcon(
            pointsUp = isBuy,
            color = accentColor,
            modifier = Modifier.size(11.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = accentColor
        )
    }
}

@Composable
internal fun TradeDirectionArrowIcon(
    pointsUp: Boolean,
    color: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val arrowSize = (size.minDimension / 2f) * 0.88f
        val path = buildBadgeArrowPath(
            cx = cx,
            cy = cy,
            size = arrowSize,
            pointsUp = pointsUp
        )
        drawPath(
            path = path,
            color = color,
            style = Fill
        )
    }
}

enum class DetailPortfolioMode {
    REAL,
    SIMULATED,
    BINANCE
}

@Composable
fun CoinPortfolioSummaryCard(
    insight: CoinPortfolioInsightVO,
    onNavigateToPortfolio: () -> Unit,
    modifier: Modifier = Modifier,
    isSimulated: Boolean = false,
    showModeToggle: Boolean = false,
    onSelectSimulated: ((Boolean) -> Unit)? = null,
    activeMode: DetailPortfolioMode = if (isSimulated) DetailPortfolioMode.SIMULATED else DetailPortfolioMode.REAL,
    availableModes: List<DetailPortfolioMode> = if (showModeToggle) {
        listOf(DetailPortfolioMode.REAL, DetailPortfolioMode.SIMULATED)
    } else {
        listOf(activeMode)
    },
    onSelectMode: ((DetailPortfolioMode) -> Unit)? = onSelectSimulated?.let { cb ->
        { mode -> cb(mode == DetailPortfolioMode.SIMULATED) }
    }
) {
    val realCd = stringResource(R.string.simbot_mode_real_cd)
    val botCd = stringResource(R.string.simbot_mode_bot_cd)
    val binanceCd = stringResource(R.string.binance_mode_cd)
    val displayToggle = availableModes.size > 1 && onSelectMode != null

    val cardTestTag = when (activeMode) {
        DetailPortfolioMode.REAL -> "detail_portfolio_card"
        DetailPortfolioMode.SIMULATED -> "detail_simbot_portfolio_card"
        DetailPortfolioMode.BINANCE -> "detail_binance_portfolio_card"
    }
    val headerIconRes = when (activeMode) {
        DetailPortfolioMode.REAL -> R.drawable.ic_portfolio_24dp
        DetailPortfolioMode.SIMULATED -> R.drawable.ic_sim_bot_24dp
        DetailPortfolioMode.BINANCE -> R.drawable.ic_binance_24dp
    }
    val headerIconTint = when (activeMode) {
        DetailPortfolioMode.REAL -> MaterialTheme.colorScheme.scrim
        DetailPortfolioMode.SIMULATED,
        DetailPortfolioMode.BINANCE -> MaterialTheme.colorScheme.inversePrimary
    }
    val badgeText = when (activeMode) {
        DetailPortfolioMode.REAL -> null
        DetailPortfolioMode.SIMULATED -> stringResource(R.string.simbot_badge_simulated)
        DetailPortfolioMode.BINANCE -> stringResource(R.string.binance_badge_live)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onNavigateToPortfolio)
            .padding(horizontal = 18.dp)
            .testTag(cardTestTag),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    painter = painterResource(id = headerIconRes),
                    contentDescription = null,
                    tint = headerIconTint,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = stringResource(R.string.detail_portfolio_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.surface
                )
                if (badgeText != null && !displayToggle) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.inversePrimary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(MaterialTheme.colorScheme.inversePrimary.copy(alpha = 0.14f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                if (displayToggle) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(0.dp)
                    ) {
                        availableModes.forEach { mode ->
                            val isSelected = mode == activeMode
                            val tabCd = when (mode) {
                                DetailPortfolioMode.REAL -> realCd
                                DetailPortfolioMode.SIMULATED -> botCd
                                DetailPortfolioMode.BINANCE -> binanceCd
                            }
                            val tabTag = when (mode) {
                                DetailPortfolioMode.REAL -> "detail_portfolio_tab_real"
                                DetailPortfolioMode.SIMULATED -> "detail_portfolio_tab_simulated"
                                DetailPortfolioMode.BINANCE -> "detail_portfolio_tab_binance"
                            }
                            val tabIcon = when (mode) {
                                DetailPortfolioMode.REAL -> R.drawable.person_24dp
                                DetailPortfolioMode.SIMULATED -> R.drawable.ic_sim_bot_24dp
                                DetailPortfolioMode.BINANCE -> R.drawable.ic_binance_24dp
                            }
                            val accentColor = when (mode) {
                                DetailPortfolioMode.REAL -> MaterialTheme.colorScheme.scrim
                                DetailPortfolioMode.SIMULATED,
                                DetailPortfolioMode.BINANCE -> MaterialTheme.colorScheme.inversePrimary
                            }
                            val pillAlpha = if (mode == DetailPortfolioMode.REAL) 0.16f else 0.2f
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable(role = Role.Tab, onClick = { onSelectMode(mode) })
                                    .semantics { contentDescription = tabCd }
                                    .testTag(tabTag),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(width = 34.dp, height = 26.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(
                                            if (isSelected) {
                                                accentColor.copy(alpha = pillAlpha)
                                            } else {
                                                Color.Transparent
                                            }
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        painter = painterResource(id = tabIcon),
                                        contentDescription = null,
                                        tint = if (isSelected) {
                                            accentColor
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clickable(onClick = onNavigateToPortfolio)
                    .padding(start = 8.dp)
                    .testTag("detail_portfolio_link"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = stringResource(R.string.detail_portfolio_view),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.scrim
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = stringResource(R.string.detail_portfolio_open_cd),
                    tint = MaterialTheme.colorScheme.scrim,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            val isDark = LocalIsDarkTheme.current
            val upFlashColor = MaterialTheme.colorScheme.scrim
            val downFlashColor = if (isDark) Color(0xFFFF6B63) else Color(0xFFE04838)
            val defaultPnLColor = insight.totalPnLTrend.textColor
            var pnlFlashColor by remember(insight.coinId) {
                mutableStateOf<Color?>(null)
            }
            var lastObservedPnL by remember(insight.coinId) {
                mutableStateOf<Double?>(null)
            }

            LaunchedEffect(insight.rawTotalPnL) {
                val current = insight.rawTotalPnL
                val previous = lastObservedPnL
                if (current.isFinite()) {
                    if (previous != null && current != previous) {
                        pnlFlashColor = if (current > previous) upFlashColor else downFlashColor
                        lastObservedPnL = current
                        delay(750L)
                        pnlFlashColor = null
                    } else {
                        lastObservedPnL = current
                    }
                }
            }

            val animatedPnLColor by animateColorAsState(
                targetValue = pnlFlashColor ?: defaultPnLColor,
                animationSpec = tween(durationMillis = if (pnlFlashColor != null) 140 else 550),
                label = "portfolioTotalPnLFlashColor"
            )
            val totalPnLFontSize = if (insight.totalPnLFormatted.length >= 14) 20.sp else 22.sp

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = stringResource(R.string.detail_portfolio_total_pnl),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OdometerText(
                        text = insight.totalPnLFormatted,
                        rawValue = insight.rawTotalPnL,
                        animateChanges = true,
                        style = MaterialTheme.typography.titleLarge.asMoneyStyle(),
                        fontSize = totalPnLFontSize,
                        fontWeight = FontWeight.Bold,
                        color = animatedPnLColor
                    )
                    OdometerText(
                        text = "(${insight.totalPnLPercentageFormatted})",
                        rawValue = insight.rawTotalPnLPercentage,
                        animateChanges = true,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = insight.totalPnLTrend.textColor
                    )
                }
            }

            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = if (insight.hasOpenPosition) {
                        stringResource(R.string.detail_portfolio_current_value)
                    } else {
                        stringResource(R.string.detail_portfolio_status)
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = if (insight.hasOpenPosition) {
                        insight.currentValueFormatted
                    } else {
                        stringResource(R.string.detail_portfolio_closed_position)
                    },
                    style = if (insight.hasOpenPosition) {
                        MaterialTheme.typography.titleMedium.asMoneyStyle()
                    } else {
                        MaterialTheme.typography.titleMedium
                    },
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.surface
                )
            }
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (insight.hasOpenPosition) {
                SectionInfoItem(
                    name = stringResource(R.string.detail_portfolio_quantity),
                    value = insight.quantityFormatted,
                    showDivider = false,
                    verticalPadding = 0.dp
                )
                SectionInfoItem(
                    name = stringResource(R.string.detail_portfolio_avg_price),
                    value = insight.averageBuyPriceFormatted,
                    showDivider = false,
                    verticalPadding = 0.dp,
                    isMonetary = true
                )
                if (insight.hasRealizedPnL) {
                    SectionInfoItem(
                        name = stringResource(R.string.detail_portfolio_realized_pnl_full),
                        value = insight.realizedPnLFormatted,
                        showDivider = false,
                        verticalPadding = 0.dp,
                        isMonetary = true
                    )
                }
            } else {
                SectionInfoItem(
                    name = stringResource(R.string.detail_portfolio_realized_pnl_short),
                    value = insight.realizedPnLFormatted,
                    showDivider = false,
                    verticalPadding = 0.dp,
                    isMonetary = true
                )
                SectionInfoItem(
                    name = stringResource(R.string.detail_portfolio_recorded_trades),
                    value = "${insight.tradeMarkers.size}",
                    showDivider = false,
                    verticalPadding = 0.dp
                )
            }
        }
    }
}
