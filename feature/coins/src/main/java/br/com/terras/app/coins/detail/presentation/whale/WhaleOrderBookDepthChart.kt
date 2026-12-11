package br.com.terras.app.coins.detail.presentation.whale

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.terras.app.common.onchain.OrderBookDepthPoint
import br.com.terras.app.common.onchain.OrderBookWallSide
import br.com.terras.app.common.onchain.OrderBookWhaleWall
import br.com.terras.app.common.onchain.OrderBookWhaleWalls
import br.com.terras.app.common.onchain.WhaleFlowCalculator
import br.com.terras.app.cryptotrend.core.dsm.R
import br.com.terras.app.dsm.ui.component.ShimmerEffect
import br.com.terras.app.dsm.ui.component.TrendColor
import br.com.terras.app.dsm.ui.theme.asMoneyStyle
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Flat, cardless Market Depth Mountain Chart + Whale Wall spike markers for Coinbase Order Book.
 *
 * Designed for calm readability:
 * - Always renders the full cumulative Bid (green, left) vs. Ask (red, right) liquidity curve
 *   around Spot Price so the visual never collapses or flickers when individual ticks fluctuate.
 * - Highlights institutional Whale Walls directly on the curve with vertical liquidity spikes + pins.
 * - Supports tap & horizontal scrub crosshair inspection + a one-tap Pause/3s Live toggle.
 */
@Composable
internal fun WhaleOrderBookDepthSection(
    walls: OrderBookWhaleWalls?,
    isLoading: Boolean,
    isUnavailable: Boolean,
    isPaused: Boolean,
    onTogglePaused: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bidColor = TrendColor.UP.textColor
    val askColor = TrendColor.DOWN.textColor
    val wallAccentColor = MaterialTheme.colorScheme.scrim

    // Combine Bid (left) + Ask (right) depth points into one continuous scrub index
    val combinedPoints = remember(walls?.bidDepthPoints, walls?.askDepthPoints) {
        if (walls == null) emptyList() else walls.bidDepthPoints + walls.askDepthPoints
    }
    var inspectedIndex by remember(walls?.pairSymbol) { mutableStateOf<Int?>(null) }
    val activePoint = inspectedIndex?.let { idx -> combinedPoints.getOrNull(idx) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("whale_orderbook_depth_section"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Header + Pause / 3s Live toggle
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.whale_walls_card_title),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.surface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (walls != null) {
                    Text(
                        text = "${WhaleFlowCalculator.formatCompactUsd(walls.totalBidDepthUsd)} Bid · ${WhaleFlowCalculator.formatCompactUsd(walls.totalAskDepthUsd)} Ask",
                        style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }

            if (walls != null) {
                Row(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(
                            role = Role.Switch,
                            onClickLabel = stringResource(
                                if (isPaused) R.string.whale_depth_resume_cd
                                else R.string.whale_depth_pause_cd
                            ),
                            onClick = onTogglePaused
                        )
                        .padding(horizontal = 8.dp)
                        .testTag("whale_depth_pause_toggle"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(if (isPaused) MaterialTheme.colorScheme.onSurfaceVariant else bidColor)
                    )
                    Text(
                        text = stringResource(
                            if (isPaused) R.string.whale_depth_paused_badge
                            else R.string.whale_depth_live_badge
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isPaused) MaterialTheme.colorScheme.onSurfaceVariant else bidColor
                    )
                }
            }
        }

        when {
            isLoading && walls == null -> {
                WhaleOrderBookDepthSkeleton()
            }
            isUnavailable || walls == null || combinedPoints.isEmpty() -> {
                Text(
                    text = stringResource(R.string.whale_walls_unavailable),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
            }
            else -> {
                // Dominance bar (smoothly animated, never flickers)
                val bidRatio by animateFloatAsState(
                    targetValue = (walls.bidDominancePercent / 100f).coerceIn(0.05f, 0.95f),
                    animationSpec = tween(durationMillis = 320),
                    label = "whaleDepthDominanceRatio"
                )
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                ) {
                    val gapPx = 2.dp.toPx()
                    val usable = (size.width - gapPx).coerceAtLeast(0f)
                    val bidW = usable * bidRatio
                    val askW = (usable - bidW).coerceAtLeast(0f)
                    val radius = CornerRadius(size.height / 2f, size.height / 2f)
                    drawRoundRect(
                        color = bidColor,
                        topLeft = Offset.Zero,
                        size = Size(bidW, size.height),
                        cornerRadius = radius
                    )
                    if (askW > 0f) {
                        drawRoundRect(
                            color = askColor,
                            topLeft = Offset(bidW + gapPx, 0f),
                            size = Size(askW, size.height),
                            cornerRadius = radius
                        )
                    }
                }

                // Fixed-height interactive readout / legend strip (zero layout jump)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 20.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (activePoint != null) {
                        val sideLabel = stringResource(
                            if (activePoint.side == OrderBookWallSide.BID) R.string.whale_depth_bid_side
                            else R.string.whale_depth_ask_side
                        )
                        val sideColor = if (activePoint.side == OrderBookWallSide.BID) bidColor else askColor
                        val distSign = if (activePoint.distancePercentFromSpot >= 0.0) "+" else ""
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("whale_depth_inspected_readout"),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "$sideLabel ${activePoint.priceFormatted} (${String.format(Locale.US, "%s%.2f%%", distSign, activePoint.distancePercentFromSpot)})",
                                style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
                                fontWeight = FontWeight.Bold,
                                color = sideColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "${stringResource(R.string.whale_depth_cumulative_short, WhaleFlowCalculator.formatCompactUsd(activePoint.cumulativeUsd))} · ${stringResource(R.string.whale_depth_level_short, WhaleFlowCalculator.formatCompactUsd(activePoint.levelNotionalUsd))}",
                                style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
                                color = MaterialTheme.colorScheme.surface,
                                maxLines = 1
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(
                                    R.string.whale_walls_dominance,
                                    walls.bidDominancePercent,
                                    walls.askDominancePercent
                                ),
                                style = MaterialTheme.typography.labelSmall.merge(
                                    TextStyle(fontFeatureSettings = "tnum")
                                ),
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(wallAccentColor)
                                )
                                Text(
                                    text = stringResource(R.string.whale_depth_wall_legend),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // Split Market Depth Mountain Chart + Whale Wall Vertical Spikes
                MarketDepthWallCanvas(
                    bidPoints = walls.bidDepthPoints,
                    askPoints = walls.askDepthPoints,
                    spotPriceFormatted = walls.spotPriceFormatted,
                    inspectedIndex = inspectedIndex,
                    onInspectIndex = { idx -> inspectedIndex = idx },
                    bidColor = bidColor,
                    askColor = askColor,
                    wallAccentColor = wallAccentColor,
                    gridColor = MaterialTheme.colorScheme.outlineVariant
                )

                // Strongest Bid Support & Ask Resistance flat one-line callouts (tap to highlight on chart)
                val strongestBid = walls.strongestBidWall
                val strongestAsk = walls.strongestAskWall
                if (strongestBid != null || strongestAsk != null) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        if (strongestBid != null) {
                            WhaleKeyWallLine(
                                title = stringResource(R.string.whale_depth_strongest_bid),
                                wall = strongestBid,
                                accentColor = bidColor,
                                prefix = "▲",
                                onClick = {
                                    val idx = walls.bidDepthPoints.indexOfFirst { it.price == strongestBid.price }
                                    if (idx >= 0) {
                                        inspectedIndex = if (inspectedIndex == idx) null else idx
                                    }
                                }
                            )
                        }
                        if (strongestBid != null && strongestAsk != null) {
                            HorizontalDivider(
                                thickness = 1.dp,
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                            )
                        }
                        if (strongestAsk != null) {
                            WhaleKeyWallLine(
                                title = stringResource(R.string.whale_depth_strongest_ask),
                                wall = strongestAsk,
                                accentColor = askColor,
                                prefix = "▼",
                                onClick = {
                                    val askIdx = walls.askDepthPoints.indexOfFirst { it.price == strongestAsk.price }
                                    if (askIdx >= 0) {
                                        val globalIdx = walls.bidDepthPoints.size + askIdx
                                        inspectedIndex = if (inspectedIndex == globalIdx) null else globalIdx
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MarketDepthWallCanvas(
    bidPoints: List<OrderBookDepthPoint>,
    askPoints: List<OrderBookDepthPoint>,
    spotPriceFormatted: String,
    inspectedIndex: Int?,
    onInspectIndex: (Int?) -> Unit,
    bidColor: Color,
    askColor: Color,
    wallAccentColor: Color,
    gridColor: Color
) {
    val maxCumulative = remember(bidPoints, askPoints) {
        val bidMax = bidPoints.maxOfOrNull { it.cumulativeUsd } ?: 0.0
        val askMax = askPoints.maxOfOrNull { it.cumulativeUsd } ?: 0.0
        max(bidMax, askMax).coerceAtLeast(1.0)
    }
    val maxLevelNotional = remember(bidPoints, askPoints) {
        val bidLevelMax = bidPoints.maxOfOrNull { it.levelNotionalUsd } ?: 0.0
        val askLevelMax = askPoints.maxOfOrNull { it.levelNotionalUsd } ?: 0.0
        max(bidLevelMax, askLevelMax).coerceAtLeast(1.0)
    }

    val totalCount = bidPoints.size + askPoints.size

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("whale_depth_canvas"),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Compact Y-axis depth scale
            Column(
                modifier = Modifier
                    .width(44.dp)
                    .height(144.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End
            ) {
                Text(
                    text = WhaleFlowCalculator.formatCompactUsd(maxCumulative),
                    style = MaterialTheme.typography.labelSmall.merge(
                        TextStyle(fontFeatureSettings = "tnum")
                    ),
                    fontSize = 9.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
                Text(
                    text = WhaleFlowCalculator.formatCompactUsd(maxCumulative / 2.0),
                    style = MaterialTheme.typography.labelSmall.merge(
                        TextStyle(fontFeatureSettings = "tnum")
                    ),
                    fontSize = 9.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
                Text(
                    text = "$0",
                    style = MaterialTheme.typography.labelSmall.merge(
                        TextStyle(fontFeatureSettings = "tnum")
                    ),
                    fontSize = 9.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }

            Spacer(modifier = Modifier.width(6.dp))

            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .height(144.dp)
                    .pointerInput(bidPoints.size, askPoints.size) {
                        fun mapXToIndex(x: Float): Int? {
                            if (totalCount == 0 || size.width <= 0) return null
                            val midX = size.width / 2f
                            return if (x < midX && bidPoints.isNotEmpty()) {
                                val frac = (x / midX).coerceIn(0f, 1f)
                                (frac * (bidPoints.lastIndex)).roundToInt().coerceIn(0, bidPoints.lastIndex)
                            } else if (askPoints.isNotEmpty()) {
                                val frac = ((x - midX) / midX).coerceIn(0f, 1f)
                                bidPoints.size + (frac * (askPoints.lastIndex)).roundToInt().coerceIn(0, askPoints.lastIndex)
                            } else {
                                null
                            }
                        }

                        detectTapGestures { offset ->
                            val tapped = mapXToIndex(offset.x)
                            onInspectIndex(if (inspectedIndex == tapped) null else tapped)
                        }
                    }
                    .pointerInput(bidPoints.size, askPoints.size) {
                        fun mapXToIndex(x: Float): Int? {
                            if (totalCount == 0 || size.width <= 0) return null
                            val midX = size.width / 2f
                            return if (x < midX && bidPoints.isNotEmpty()) {
                                val frac = (x / midX).coerceIn(0f, 1f)
                                (frac * (bidPoints.lastIndex)).roundToInt().coerceIn(0, bidPoints.lastIndex)
                            } else if (askPoints.isNotEmpty()) {
                                val frac = ((x - midX) / midX).coerceIn(0f, 1f)
                                bidPoints.size + (frac * (askPoints.lastIndex)).roundToInt().coerceIn(0, askPoints.lastIndex)
                            } else {
                                null
                            }
                        }

                        detectHorizontalDragGestures(
                            onHorizontalDrag = { change, _ ->
                                change.consume()
                                onInspectIndex(mapXToIndex(change.position.x))
                            }
                        )
                    }
            ) {
                val topPad = 10.dp.toPx()
                val bottomY = size.height - 4.dp.toPx()
                val plotHeight = (bottomY - topPad).coerceAtLeast(1f)
                val centerGap = 6.dp.toPx()
                val halfWidth = ((size.width - centerGap) / 2f).coerceAtLeast(1f)
                val centerX = size.width / 2f
                val dashed = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)

                // Horizontal grid lines (top, mid, baseline)
                drawLine(
                    color = gridColor.copy(alpha = 0.4f),
                    start = Offset(0f, topPad),
                    end = Offset(size.width, topPad),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = dashed
                )
                drawLine(
                    color = gridColor.copy(alpha = 0.4f),
                    start = Offset(0f, topPad + plotHeight / 2f),
                    end = Offset(size.width, topPad + plotHeight / 2f),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = dashed
                )
                drawLine(
                    color = gridColor,
                    start = Offset(0f, bottomY),
                    end = Offset(size.width, bottomY),
                    strokeWidth = 1.dp.toPx()
                )
                // Vertical Spot Price centerline
                drawLine(
                    color = gridColor.copy(alpha = 0.8f),
                    start = Offset(centerX, topPad),
                    end = Offset(centerX, bottomY),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = dashed
                )

                fun yForCumulative(usd: Double): Float {
                    val frac = (usd / maxCumulative).toFloat().coerceIn(0f, 1f)
                    return bottomY - plotHeight * frac
                }

                // 1. Draw BID Depth Mountain (left side: 0 .. halfWidth)
                val bidCoords = ArrayList<Offset>(bidPoints.size)
                if (bidPoints.isNotEmpty()) {
                    val step = if (bidPoints.size > 1) halfWidth / (bidPoints.size - 1).toFloat() else 0f
                    bidPoints.forEachIndexed { idx, pt ->
                        val x = if (bidPoints.size == 1) halfWidth * 0.5f else idx * step
                        bidCoords.add(Offset(x, yForCumulative(pt.cumulativeUsd)))
                    }
                    val strokePath = Path().apply {
                        moveTo(bidCoords.first().x, bidCoords.first().y)
                        for (i in 1 until bidCoords.size) {
                            lineTo(bidCoords[i].x, bidCoords[i - 1].y)
                            lineTo(bidCoords[i].x, bidCoords[i].y)
                        }
                    }
                    val fillPath = Path().apply {
                        addPath(strokePath)
                        lineTo(bidCoords.last().x, bottomY)
                        lineTo(bidCoords.first().x, bottomY)
                        close()
                    }
                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(bidColor.copy(alpha = 0.30f), bidColor.copy(alpha = 0.03f)),
                            startY = topPad,
                            endY = bottomY
                        )
                    )
                    drawPath(
                        path = strokePath,
                        color = bidColor,
                        style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )

                    // Overlay individual level liquidity bars + Whale Wall markers
                    bidPoints.forEachIndexed { idx, pt ->
                        val coord = bidCoords[idx]
                        val barH = plotHeight * 0.45f * (pt.levelNotionalUsd / maxLevelNotional).toFloat().coerceIn(0.05f, 1f)
                        val barW = if (pt.isWhaleWall) 4.dp.toPx() else 2.dp.toPx()
                        drawRoundRect(
                            color = if (pt.isWhaleWall) wallAccentColor.copy(alpha = 0.85f) else bidColor.copy(alpha = 0.25f),
                            topLeft = Offset(coord.x - barW / 2f, bottomY - barH),
                            size = Size(barW, barH),
                            cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                        )
                        if (pt.isWhaleWall) {
                            drawCircle(
                                color = wallAccentColor,
                                radius = 4.dp.toPx(),
                                center = coord
                            )
                        }
                    }
                }

                // 2. Draw ASK Depth Mountain (right side: centerX + centerGap/2 .. size.width)
                val askStartX = centerX + centerGap / 2f
                val askCoords = ArrayList<Offset>(askPoints.size)
                if (askPoints.isNotEmpty()) {
                    val step = if (askPoints.size > 1) halfWidth / (askPoints.size - 1).toFloat() else 0f
                    askPoints.forEachIndexed { idx, pt ->
                        val x = if (askPoints.size == 1) askStartX + halfWidth * 0.5f else askStartX + idx * step
                        askCoords.add(Offset(x, yForCumulative(pt.cumulativeUsd)))
                    }
                    val strokePath = Path().apply {
                        moveTo(askCoords.first().x, askCoords.first().y)
                        for (i in 1 until askCoords.size) {
                            lineTo(askCoords[i].x, askCoords[i - 1].y)
                            lineTo(askCoords[i].x, askCoords[i].y)
                        }
                    }
                    val fillPath = Path().apply {
                        addPath(strokePath)
                        lineTo(askCoords.last().x, bottomY)
                        lineTo(askCoords.first().x, bottomY)
                        close()
                    }
                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(askColor.copy(alpha = 0.30f), askColor.copy(alpha = 0.03f)),
                            startY = topPad,
                            endY = bottomY
                        )
                    )
                    drawPath(
                        path = strokePath,
                        color = askColor,
                        style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )

                    askPoints.forEachIndexed { idx, pt ->
                        val coord = askCoords[idx]
                        val barH = plotHeight * 0.45f * (pt.levelNotionalUsd / maxLevelNotional).toFloat().coerceIn(0.05f, 1f)
                        val barW = if (pt.isWhaleWall) 4.dp.toPx() else 2.dp.toPx()
                        drawRoundRect(
                            color = if (pt.isWhaleWall) wallAccentColor.copy(alpha = 0.85f) else askColor.copy(alpha = 0.25f),
                            topLeft = Offset(coord.x - barW / 2f, bottomY - barH),
                            size = Size(barW, barH),
                            cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                        )
                        if (pt.isWhaleWall) {
                            drawCircle(
                                color = wallAccentColor,
                                radius = 4.dp.toPx(),
                                center = coord
                            )
                        }
                    }
                }

                // 3. Draw active crosshair when inspecting
                if (inspectedIndex != null) {
                    val isBid = inspectedIndex < bidCoords.size
                    val targetCoord = if (isBid) {
                        bidCoords.getOrNull(inspectedIndex)
                    } else {
                        askCoords.getOrNull(inspectedIndex - bidCoords.size)
                    }
                    if (targetCoord != null) {
                        val indicatorColor = if (isBid) bidColor else askColor
                        drawLine(
                            color = indicatorColor.copy(alpha = 0.7f),
                            start = Offset(targetCoord.x, topPad),
                            end = Offset(targetCoord.x, bottomY),
                            strokeWidth = 1.2.dp.toPx(),
                            pathEffect = dashed
                        )
                        drawCircle(
                            color = indicatorColor.copy(alpha = 0.25f),
                            radius = 8.dp.toPx(),
                            center = targetCoord
                        )
                        drawCircle(
                            color = indicatorColor,
                            radius = 4.dp.toPx(),
                            center = targetCoord
                        )
                    }
                }
            }
        }

        // X-axis price anchors (Farthest Bid | Spot | Farthest Ask)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 50.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = bidPoints.firstOrNull()?.priceFormatted.orEmpty(),
                style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
                fontSize = 9.5.sp,
                color = bidColor.copy(alpha = 0.85f),
                maxLines = 1
            )
            Text(
                text = if (spotPriceFormatted.isNotBlank()) {
                    "${stringResource(R.string.whale_depth_spot_label)} $spotPriceFormatted"
                } else {
                    stringResource(R.string.whale_depth_spot_label)
                },
                style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
                fontSize = 9.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1
            )
            Text(
                text = askPoints.lastOrNull()?.priceFormatted.orEmpty(),
                style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
                fontSize = 9.5.sp,
                color = askColor.copy(alpha = 0.85f),
                textAlign = TextAlign.End,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun WhaleKeyWallLine(
    title: String,
    wall: OrderBookWhaleWall,
    accentColor: Color,
    prefix: String,
    onClick: () -> Unit
) {
    val distSign = if (wall.distancePercentFromSpot >= 0.0) "+" else ""
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(6.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.weight(1f)
        ) {
            Text(
                text = "$prefix $title",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = accentColor,
                maxLines = 1
            )
            Text(
                text = wall.priceFormatted,
                style = MaterialTheme.typography.labelMedium.asMoneyStyle(),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.surface,
                maxLines = 1
            )
            Text(
                text = String.format(Locale.US, "(%s%.2f%%)", distSign, wall.distancePercentFromSpot),
                style = MaterialTheme.typography.labelSmall.merge(
                    TextStyle(fontFeatureSettings = "tnum")
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }

        Text(
            text = "${WhaleFlowCalculator.formatCompactUsd(wall.notionalUsd)} · ${String.format(Locale.US, "%.1fx", wall.medianMultiple)}",
            style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.surface,
            maxLines = 1
        )
    }
}

@Composable
private fun WhaleOrderBookDepthSkeleton() {
    val brush = ShimmerEffect()
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("whale_depth_skeleton"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(brush)
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .width(92.dp)
                    .height(11.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(brush)
            )
            Box(
                modifier = Modifier
                    .width(92.dp)
                    .height(11.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(brush)
            )
        }
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(144.dp)
        ) {
            val w = size.width
            val h = size.height
            val midX = w * 0.5f
            val dashEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
            listOf(0.25f, 0.55f, 0.85f).forEach { ratio ->
                val y = h * ratio
                drawLine(
                    color = gridColor,
                    start = Offset(0f, y),
                    end = Offset(w, y),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = dashEffect
                )
            }
            val bidPath = Path().apply {
                moveTo(0f, h)
                lineTo(0f, h * 0.24f)
                lineTo(w * 0.14f, h * 0.36f)
                lineTo(w * 0.28f, h * 0.58f)
                lineTo(w * 0.40f, h * 0.78f)
                lineTo(midX - 4.dp.toPx(), h * 0.94f)
                lineTo(midX - 4.dp.toPx(), h)
                close()
            }
            val askPath = Path().apply {
                moveTo(midX + 4.dp.toPx(), h)
                lineTo(midX + 4.dp.toPx(), h * 0.92f)
                lineTo(w * 0.62f, h * 0.74f)
                lineTo(w * 0.76f, h * 0.52f)
                lineTo(w * 0.88f, h * 0.32f)
                lineTo(w, h * 0.20f)
                lineTo(w, h)
                close()
            }
            drawPath(path = bidPath, brush = brush)
            drawPath(path = askPath, brush = brush)
        }
    }
}
