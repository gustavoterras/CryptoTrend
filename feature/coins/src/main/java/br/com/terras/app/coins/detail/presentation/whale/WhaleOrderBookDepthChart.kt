package br.com.terras.app.coins.detail.presentation.whale

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.terras.app.coins.detail.presentation.AnalysisHelpTopic
import br.com.terras.app.coins.detail.presentation.AnalysisSectionHeader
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
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Single cumulative price zone above (Resistance) or below (Support) the current Spot price.
 */
data class OrderBookPriceZone(
    val id: String,
    val side: OrderBookWallSide,
    val targetPrice: Double,
    val targetPriceFormatted: String,
    val distancePercentFromSpot: Double,
    val cumulativeUsd: Double,
    val levelCount: Int,
    val hasWhaleWall: Boolean,
    val highlightedWallPriceFormatted: String?,
    val highlightedWallUsd: Double?
)

data class OrderBookPriceZoneMap(
    val resistanceZones: List<OrderBookPriceZone>,
    val supportZones: List<OrderBookPriceZone>,
    val maxCumulativeUsd: Double
) {
    val isEmpty: Boolean
        get() = resistanceZones.isEmpty() && supportZones.isEmpty()
}

/**
 * Pure JVM builder creating a natural vertical price axis:
 * - Resistance Zones (Asks above Spot): ordered highest price -> closest above Spot
 * - Support Zones (Bids below Spot): ordered closest below Spot -> lowest price
 * Every bar shares [maxCumulativeUsd] so buyers vs sellers compare directly on one dollar scale.
 */
object OrderBookPriceZoneBuilder {

    fun buildZones(
        bidPoints: List<OrderBookDepthPoint>,
        askPoints: List<OrderBookDepthPoint>,
        maxZonesPerSide: Int = 3
    ): OrderBookPriceZoneMap {
        val zoneCount = maxZonesPerSide.coerceIn(1, 5)
        // Sort near-to-far from Spot price so cumulative slices naturally expand outward
        val bidsNearToFar = bidPoints.sortedBy { abs(it.distancePercentFromSpot) }
        val asksNearToFar = askPoints.sortedBy { abs(it.distancePercentFromSpot) }

        val supportZones = buildSideZones(
            side = OrderBookWallSide.BID,
            nearToFar = bidsNearToFar,
            zoneCount = zoneCount
        )
        // Resistance goes ABOVE Spot, so reverse order puts highest price at the top
        val resistanceZones = buildSideZones(
            side = OrderBookWallSide.ASK,
            nearToFar = asksNearToFar,
            zoneCount = zoneCount
        ).asReversed()

        val maxUsd = max(
            resistanceZones.maxOfOrNull { it.cumulativeUsd } ?: 0.0,
            supportZones.maxOfOrNull { it.cumulativeUsd } ?: 0.0
        ).coerceAtLeast(1.0)

        return OrderBookPriceZoneMap(
            resistanceZones = resistanceZones,
            supportZones = supportZones,
            maxCumulativeUsd = maxUsd
        )
    }

    private fun buildSideZones(
        side: OrderBookWallSide,
        nearToFar: List<OrderBookDepthPoint>,
        zoneCount: Int
    ): List<OrderBookPriceZone> {
        if (nearToFar.isEmpty()) return emptyList()

        val lastIdx = nearToFar.lastIndex
        val rawEndIndices = LinkedHashSet<Int>()
        for (step in 1..zoneCount) {
            val idx = if (step == zoneCount) {
                lastIdx
            } else {
                ((nearToFar.size * step) / zoneCount.toFloat()).roundToInt()
                    .minus(1)
                    .coerceIn(0, lastIdx)
            }
            rawEndIndices.add(idx)
        }

        val zones = mutableListOf<OrderBookPriceZone>()
        var prevEndIdx = -1
        var prevCumulativeUsd = -1.0

        val sortedEndIndices = rawEndIndices.sorted()
        sortedEndIndices.forEachIndexed { idxPos, endIdx ->
            val cumulativeSlice = nearToFar.subList(0, endIdx + 1)
            val cumulativeUsd = cumulativeSlice.maxOfOrNull { it.cumulativeUsd } ?: 0.0
            val isLast = idxPos == sortedEndIndices.lastIndex

            // Skip redundant slice if no extra USD depth was added unless it's the final zone
            if (cumulativeUsd <= prevCumulativeUsd + 1e-3 && !isLast) {
                return@forEachIndexed
            }

            val edgePoint = nearToFar[endIdx]
            val ringSlice = nearToFar.subList(prevEndIdx + 1, endIdx + 1)
            val strongestRingWall = ringSlice
                .filter { it.isWhaleWall }
                .maxByOrNull { it.levelNotionalUsd }

            zones.add(
                OrderBookPriceZone(
                    id = "${side.name}_$endIdx",
                    side = side,
                    targetPrice = edgePoint.price,
                    targetPriceFormatted = edgePoint.priceFormatted,
                    distancePercentFromSpot = edgePoint.distancePercentFromSpot,
                    cumulativeUsd = cumulativeUsd,
                    levelCount = endIdx + 1,
                    hasWhaleWall = strongestRingWall != null,
                    highlightedWallPriceFormatted = strongestRingWall?.priceFormatted,
                    highlightedWallUsd = strongestRingWall?.levelNotionalUsd
                )
            )
            prevEndIdx = endIdx
            prevCumulativeUsd = cumulativeUsd
        }

        return zones
    }
}

/**
 * Flat, cardless Vertical Price Zone Liquidity Map:
 * - Red Resistance zones ABOVE Current Price (selling walls to break upward)
 * - Highlighted Current Price divider in the center
 * - Green Support zones BELOW Current Price (buying liquidity cushioning drops)
 * - Auto-refreshes every 3 seconds by default (configurable 1s–15s, with Pause toggle)
 */
@Composable
internal fun WhaleOrderBookDepthSection(
    walls: OrderBookWhaleWalls?,
    isLoading: Boolean,
    isUnavailable: Boolean,
    isPaused: Boolean,
    selectedRefreshInterval: OrderBookRefreshInterval = OrderBookRefreshInterval.SECONDS_3,
    onSelectRefreshInterval: (OrderBookRefreshInterval) -> Unit = {},
    onTogglePaused: () -> Unit,
    onHelpClick: (AnalysisHelpTopic) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val bidColor = TrendColor.UP.textColor
    val askColor = TrendColor.DOWN.textColor

    val bidsNearToFar = remember(walls?.bidDepthPoints) {
        walls?.bidDepthPoints.orEmpty().sortedBy { abs(it.distancePercentFromSpot) }
    }
    val asksNearToFar = remember(walls?.askDepthPoints) {
        walls?.askDepthPoints.orEmpty().sortedBy { abs(it.distancePercentFromSpot) }
    }
    val hasDepthPoints = bidsNearToFar.isNotEmpty() || asksNearToFar.isNotEmpty()

    var inspectedPoint by remember(walls?.pairSymbol) { mutableStateOf<OrderBookDepthPoint?>(null) }
    var refreshMenuExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("whale_orderbook_depth_section"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        AnalysisSectionHeader(
            title = stringResource(R.string.analysis_depth_title),
            helpTopic = AnalysisHelpTopic.LIQUIDITY_DEPTH,
            onHelpClick = onHelpClick,
            iconRes = R.drawable.ic_show_chart_24dp,
            trailing = if (walls != null) {
                {
                    Box {
                        val activeTint = if (isPaused) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            bidColor
                        }
                        Row(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(
                                    role = Role.DropdownList,
                                    onClickLabel = stringResource(R.string.whale_depth_interval_cd),
                                    onClick = { refreshMenuExpanded = true }
                                )
                                .padding(horizontal = 8.dp)
                                .testTag("whale_depth_refresh_dropdown"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(activeTint)
                            )
                            Text(
                                text = if (isPaused) {
                                    stringResource(R.string.whale_depth_paused_badge)
                                } else {
                                    selectedRefreshInterval.label
                                },
                                style = MaterialTheme.typography.labelSmall.merge(
                                    TextStyle(fontFeatureSettings = "tnum")
                                ),
                                fontWeight = FontWeight.SemiBold,
                                color = activeTint
                            )
                            Icon(
                                imageVector = Icons.Default.KeyboardArrowDown,
                                contentDescription = stringResource(R.string.whale_depth_interval_cd),
                                tint = activeTint,
                                modifier = Modifier.size(16.dp)
                            )
                        }

                        DropdownMenu(
                            expanded = refreshMenuExpanded,
                            onDismissRequest = { refreshMenuExpanded = false },
                            modifier = Modifier
                                .background(MaterialTheme.colorScheme.background)
                                .testTag("whale_depth_refresh_menu")
                        ) {
                            OrderBookRefreshInterval.entries.forEach { interval ->
                                val isSelected = !isPaused && interval == selectedRefreshInterval
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = interval.label,
                                            style = MaterialTheme.typography.labelLarge.merge(
                                                TextStyle(fontFeatureSettings = "tnum")
                                            ),
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                            color = if (isSelected) {
                                                MaterialTheme.colorScheme.scrim
                                            } else {
                                                MaterialTheme.colorScheme.surface
                                            }
                                        )
                                    },
                                    trailingIcon = if (isSelected) {
                                        {
                                            Icon(
                                                imageVector = Icons.Default.Check,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.scrim,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    } else {
                                        null
                                    },
                                    onClick = {
                                        refreshMenuExpanded = false
                                        onSelectRefreshInterval(interval)
                                    },
                                    modifier = Modifier.testTag("whale_depth_interval_option_${interval.seconds}s")
                                )
                            }

                            HorizontalDivider(
                                thickness = 1.dp,
                                color = MaterialTheme.colorScheme.outlineVariant
                            )

                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = stringResource(
                                            if (isPaused) R.string.whale_depth_resume_action
                                            else R.string.whale_depth_pause_action
                                        ),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                },
                                onClick = {
                                    refreshMenuExpanded = false
                                    onTogglePaused()
                                },
                                modifier = Modifier.testTag("whale_depth_pause_toggle")
                            )
                        }
                    }
                }
            } else {
                null
            }
        )

        when {
            isLoading && walls == null -> {
                WhaleOrderBookDepthSkeleton()
            }
            isUnavailable || walls == null || !hasDepthPoints -> {
                Text(
                    text = stringResource(R.string.whale_walls_unavailable),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
            }
            else -> {
                // Plain-language bias summary
                val biasText = when {
                    walls.bidDominancePercent >= 55 -> stringResource(
                        R.string.analysis_depth_bias_buy,
                        walls.bidDominancePercent,
                        walls.askDominancePercent
                    )
                    walls.askDominancePercent >= 55 -> stringResource(
                        R.string.analysis_depth_bias_sell,
                        walls.askDominancePercent,
                        walls.bidDominancePercent
                    )
                    else -> stringResource(R.string.analysis_depth_bias_balanced)
                }
                Text(
                    text = biasText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // Clean 2-column Buy vs Sell cumulative totals
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "▲ ${stringResource(R.string.analysis_depth_buy_liquidity)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${WhaleFlowCalculator.formatCompactCurrency(walls.totalBidDepthUsd, vsCurrency = walls.vsCurrency)} (${walls.bidDominancePercent}%)",
                            style = MaterialTheme.typography.titleSmall.asMoneyStyle(),
                            fontWeight = FontWeight.Bold,
                            color = bidColor
                        )
                    }
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "${stringResource(R.string.analysis_depth_sell_liquidity)} ▼",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "(${walls.askDominancePercent}%) ${WhaleFlowCalculator.formatCompactCurrency(walls.totalAskDepthUsd, vsCurrency = walls.vsCurrency)}",
                            style = MaterialTheme.typography.titleSmall.asMoneyStyle(),
                            fontWeight = FontWeight.Bold,
                            color = askColor
                        )
                    }
                }

                // Smooth dominance split bar (state read deferred to Canvas draw phase)
                val bidRatioState = animateFloatAsState(
                    targetValue = (walls.bidDominancePercent / 100f).coerceIn(0.05f, 0.95f),
                    animationSpec = tween(durationMillis = 360),
                    label = "whaleDepthDominanceRatio"
                )
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                ) {
                    val gapPx = 3.dp.toPx()
                    val usable = (size.width - gapPx).coerceAtLeast(0f)
                    val bidW = usable * bidRatioState.value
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

                Text(
                    text = stringResource(R.string.analysis_depth_zone_hint),
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 10.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f)
                )

                // Side-by-side Depth Chart: Green Support (Left) <- Spot -> Red Resistance (Right)
                SideBySideLiquidityDepthChart(
                    bidsNearToFar = bidsNearToFar,
                    asksNearToFar = asksNearToFar,
                    spotPriceFormatted = walls.spotPriceFormatted,
                    vsCurrency = walls.vsCurrency,
                    inspectedPoint = inspectedPoint,
                    onInspectPoint = { point -> inspectedPoint = point },
                    bidColor = bidColor,
                    askColor = askColor
                )

                // Strongest Bid Support & Ask Resistance callouts
                val strongestBid = walls.strongestBidWall
                val strongestAsk = walls.strongestAskWall
                if (strongestBid != null || strongestAsk != null) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        if (strongestBid != null) {
                            WhaleKeyWallLine(
                                title = stringResource(R.string.analysis_depth_wall_bid_title),
                                wall = strongestBid,
                                vsCurrency = walls.vsCurrency,
                                accentColor = bidColor,
                                prefix = "▲",
                                onClick = {
                                    val match = findClosestPointForWall(bidsNearToFar, strongestBid)
                                    inspectedPoint = if (inspectedPoint == match) null else match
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
                                title = stringResource(R.string.analysis_depth_wall_ask_title),
                                wall = strongestAsk,
                                vsCurrency = walls.vsCurrency,
                                accentColor = askColor,
                                prefix = "▼",
                                onClick = {
                                    val match = findClosestPointForWall(asksNearToFar, strongestAsk)
                                    inspectedPoint = if (inspectedPoint == match) null else match
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun findClosestPointForWall(
    points: List<OrderBookDepthPoint>,
    wall: OrderBookWhaleWall
): OrderBookDepthPoint? {
    if (points.isEmpty()) return null
    return points.minByOrNull { abs(it.price - wall.price) }
}

@Composable
private fun SideBySideLiquidityDepthChart(
    bidsNearToFar: List<OrderBookDepthPoint>,
    asksNearToFar: List<OrderBookDepthPoint>,
    spotPriceFormatted: String,
    vsCurrency: String,
    inspectedPoint: OrderBookDepthPoint?,
    onInspectPoint: (OrderBookDepthPoint?) -> Unit,
    bidColor: Color,
    askColor: Color
) {
    val maxSharedUsd = remember(bidsNearToFar, asksNearToFar) {
        max(
            bidsNearToFar.maxOfOrNull { it.cumulativeUsd } ?: 0.0,
            asksNearToFar.maxOfOrNull { it.cumulativeUsd } ?: 0.0
        ).coerceAtLeast(1.0)
    }
    val maxBidDist = remember(bidsNearToFar) {
        bidsNearToFar.maxOfOrNull { abs(it.distancePercentFromSpot) }?.coerceAtLeast(0.05) ?: 1.0
    }
    val maxAskDist = remember(asksNearToFar) {
        asksNearToFar.maxOfOrNull { abs(it.distancePercentFromSpot) }?.coerceAtLeast(0.05) ?: 1.0
    }

    val gridColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.22f)
    val spineColor = MaterialTheme.colorScheme.scrim.copy(alpha = 0.55f)
    val surfaceBg = MaterialTheme.colorScheme.background
    var canvasWidthPx by remember { mutableStateOf(1) }

    fun resolvePointAtX(xPx: Float): OrderBookDepthPoint? {
        val width = canvasWidthPx.toFloat().coerceAtLeast(1f)
        val centerX = width / 2f
        return if (xPx <= centerX) {
            if (bidsNearToFar.isEmpty()) return null
            val fracOutward = ((centerX - xPx) / centerX).coerceIn(0f, 1f)
            val targetDist = fracOutward.toDouble() * maxBidDist
            bidsNearToFar.minByOrNull { abs(abs(it.distancePercentFromSpot) - targetDist) }
        } else {
            if (asksNearToFar.isEmpty()) return null
            val fracOutward = ((xPx - centerX) / centerX).coerceIn(0f, 1f)
            val targetDist = fracOutward.toDouble() * maxAskDist
            asksNearToFar.minByOrNull { abs(abs(it.distancePercentFromSpot) - targetDist) }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("whale_depth_canvas"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Side headers + Center Spot pill
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.analysis_depth_zone_support_header),
                style = MaterialTheme.typography.labelSmall,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.4.sp,
                color = bidColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.scrim.copy(alpha = 0.45f)),
                modifier = Modifier.padding(horizontal = 6.dp)
            ) {
                Text(
                    text = if (spotPriceFormatted.isNotBlank()) {
                        stringResource(R.string.analysis_depth_zone_spot_divider, spotPriceFormatted)
                    } else {
                        stringResource(R.string.whale_depth_spot_label)
                    },
                    style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                )
            }
            Text(
                text = stringResource(R.string.analysis_depth_zone_resistance_header),
                style = MaterialTheme.typography.labelSmall,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.4.sp,
                color = askColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
                textAlign = androidx.compose.ui.text.style.TextAlign.End
            )
        }

        // Side-by-side Butterfly Depth Area Canvas (Left = Green Bids, Right = Red Asks)
        Box(modifier = Modifier.fillMaxWidth()) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(144.dp)
                    .onSizeChanged { canvasWidthPx = it.width }
                    .pointerInput(bidsNearToFar, asksNearToFar) {
                        detectTapGestures { offset ->
                            val tapped = resolvePointAtX(offset.x)
                            onInspectPoint(if (tapped == inspectedPoint) null else tapped)
                        }
                    }
                    .pointerInput(bidsNearToFar, asksNearToFar) {
                        detectHorizontalDragGestures { change, _ ->
                            change.consume()
                            onInspectPoint(resolvePointAtX(change.position.x))
                        }
                    }
            ) {
                val topPad = 10.dp.toPx()
                val bottomPad = 4.dp.toPx()
                val canvasWidth = size.width
                val usableHeight = (size.height - topPad - bottomPad).coerceAtLeast(1f)
                val baseY = topPad + usableHeight
                val centerX = canvasWidth / 2f

                fun yForUsd(usd: Double): Float {
                    val ratio = (usd / maxSharedUsd).toFloat().coerceIn(0f, 1f)
                    return baseY - usableHeight * ratio
                }

                // Subtle horizontal depth grid lines (50% and 100%)
                listOf(0.5f, 1.0f).forEach { frac ->
                    val y = baseY - usableHeight * frac
                    drawLine(
                        color = gridColor,
                        start = Offset(0f, y),
                        end = Offset(canvasWidth, y),
                        strokeWidth = 0.8.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))
                    )
                }

                // Baseline along bottom
                drawLine(
                    color = gridColor,
                    start = Offset(0f, baseY),
                    end = Offset(canvasWidth, baseY),
                    strokeWidth = 1.dp.toPx()
                )

                // Left side: Green Support (Bids) from centerX outward to 0f
                if (bidsNearToFar.isNotEmpty()) {
                    val bidOffsets = buildList {
                        add(Offset(centerX, baseY))
                        if (bidsNearToFar.size == 1) {
                            val ptY = yForUsd(bidsNearToFar.first().cumulativeUsd)
                            add(Offset(centerX, ptY))
                            add(Offset(0f, ptY))
                        } else {
                            bidsNearToFar.forEach { pt ->
                                val distFrac = (abs(pt.distancePercentFromSpot) / maxBidDist)
                                    .toFloat()
                                    .coerceIn(0f, 1f)
                                val x = centerX * (1f - distFrac)
                                add(Offset(x, yForUsd(pt.cumulativeUsd)))
                            }
                            if (last().x > 0f) {
                                add(Offset(0f, last().y))
                            }
                        }
                    }

                    val linePath = Path().apply {
                        moveTo(bidOffsets.first().x, bidOffsets.first().y)
                        for (i in 1 until bidOffsets.size) {
                            lineTo(bidOffsets[i].x, bidOffsets[i].y)
                        }
                    }
                    val fillPath = Path().apply {
                        addPath(linePath)
                        lineTo(0f, baseY)
                        lineTo(centerX, baseY)
                        close()
                    }
                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                bidColor.copy(alpha = 0.30f),
                                bidColor.copy(alpha = 0.04f)
                            ),
                            startY = topPad,
                            endY = baseY
                        )
                    )
                    drawPath(
                        path = linePath,
                        color = bidColor,
                        style = Stroke(
                            width = 2.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )

                    // Subtle markers for whale walls on bid side
                    bidsNearToFar.filter { it.isWhaleWall }.forEach { wallPt ->
                        val x = centerX * (1f - (abs(wallPt.distancePercentFromSpot) / maxBidDist).toFloat().coerceIn(0f, 1f))
                        val y = yForUsd(wallPt.cumulativeUsd)
                        drawCircle(color = bidColor.copy(alpha = 0.25f), radius = 5.5.dp.toPx(), center = Offset(x, y))
                        drawCircle(color = bidColor, radius = 2.5.dp.toPx(), center = Offset(x, y))
                    }
                }

                // Right side: Red Resistance (Asks) from centerX outward to canvasWidth
                if (asksNearToFar.isNotEmpty()) {
                    val askOffsets = buildList {
                        add(Offset(centerX, baseY))
                        if (asksNearToFar.size == 1) {
                            val ptY = yForUsd(asksNearToFar.first().cumulativeUsd)
                            add(Offset(centerX, ptY))
                            add(Offset(canvasWidth, ptY))
                        } else {
                            asksNearToFar.forEach { pt ->
                                val distFrac = (abs(pt.distancePercentFromSpot) / maxAskDist)
                                    .toFloat()
                                    .coerceIn(0f, 1f)
                                val x = centerX + (canvasWidth - centerX) * distFrac
                                add(Offset(x, yForUsd(pt.cumulativeUsd)))
                            }
                            if (last().x < canvasWidth) {
                                add(Offset(canvasWidth, last().y))
                            }
                        }
                    }

                    val linePath = Path().apply {
                        moveTo(askOffsets.first().x, askOffsets.first().y)
                        for (i in 1 until askOffsets.size) {
                            lineTo(askOffsets[i].x, askOffsets[i].y)
                        }
                    }
                    val fillPath = Path().apply {
                        addPath(linePath)
                        lineTo(size.width, baseY)
                        lineTo(centerX, baseY)
                        close()
                    }
                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                askColor.copy(alpha = 0.30f),
                                askColor.copy(alpha = 0.04f)
                            ),
                            startY = topPad,
                            endY = baseY
                        )
                    )
                    drawPath(
                        path = linePath,
                        color = askColor,
                        style = Stroke(
                            width = 2.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )

                    // Subtle markers for whale walls on ask side
                    asksNearToFar.filter { it.isWhaleWall }.forEach { wallPt ->
                        val x = centerX + (size.width - centerX) * (abs(wallPt.distancePercentFromSpot) / maxAskDist).toFloat().coerceIn(0f, 1f)
                        val y = yForUsd(wallPt.cumulativeUsd)
                        drawCircle(color = askColor.copy(alpha = 0.25f), radius = 5.5.dp.toPx(), center = Offset(x, y))
                        drawCircle(color = askColor, radius = 2.5.dp.toPx(), center = Offset(x, y))
                    }
                }

                // Center Spot divider spine
                drawLine(
                    color = spineColor,
                    start = Offset(centerX, 0f),
                    end = Offset(centerX, baseY),
                    strokeWidth = 1.2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))
                )

                // Selected inspection crosshair + highlighted point
                inspectedPoint?.let { sel ->
                    val isBid = sel.side == OrderBookWallSide.BID
                    val selColor = if (isBid) bidColor else askColor
                    val selX = if (isBid) {
                        centerX * (1f - (abs(sel.distancePercentFromSpot) / maxBidDist).toFloat().coerceIn(0f, 1f))
                    } else {
                        centerX + (size.width - centerX) * (abs(sel.distancePercentFromSpot) / maxAskDist).toFloat().coerceIn(0f, 1f)
                    }
                    val selY = yForUsd(sel.cumulativeUsd)

                    drawLine(
                        color = selColor.copy(alpha = 0.65f),
                        start = Offset(selX, topPad),
                        end = Offset(selX, baseY),
                        strokeWidth = 1.2.dp.toPx()
                    )
                    drawCircle(
                        color = selColor.copy(alpha = 0.26f),
                        radius = 8.dp.toPx(),
                        center = Offset(selX, selY)
                    )
                    drawCircle(
                        color = surfaceBg,
                        radius = 4.5.dp.toPx(),
                        center = Offset(selX, selY)
                    )
                    drawCircle(
                        color = selColor,
                        radius = 3.2.dp.toPx(),
                        center = Offset(selX, selY)
                    )
                }
            }

            // Shared vertical dollar scale top watermark
            val maxScaleLabel = remember(maxSharedUsd, vsCurrency) {
                WhaleFlowCalculator.formatCompactCurrency(maxSharedUsd, vsCurrency = vsCurrency)
            }
            Text(
                text = maxScaleLabel,
                style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 1.dp, end = 2.dp)
            )
        }

        // Bottom Price Axis Strip: Furthest Bid <- Spot -> Furthest Ask
        val furthestBid = bidsNearToFar.lastOrNull()
        val furthestAsk = asksNearToFar.lastOrNull()
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = furthestBid?.let {
                    "${it.priceFormatted} (${String.format(Locale.US, "%.1f%%", it.distancePercentFromSpot)})"
                }.orEmpty(),
                style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
                fontSize = 10.sp,
                color = bidColor.copy(alpha = 0.9f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = stringResource(R.string.whale_depth_spot_label),
                style = MaterialTheme.typography.labelSmall,
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp)
            )
            Text(
                text = furthestAsk?.let {
                    "${it.priceFormatted} (+${String.format(Locale.US, "%.1f%%", abs(it.distancePercentFromSpot))})"
                }.orEmpty(),
                style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
                fontSize = 10.sp,
                color = askColor.copy(alpha = 0.9f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = androidx.compose.ui.text.style.TextAlign.End,
                modifier = Modifier.weight(1f)
            )
        }

        AnimatedVisibility(visible = inspectedPoint != null) {
            inspectedPoint?.let { sel ->
                val isBid = sel.side == OrderBookWallSide.BID
                val selColor = if (isBid) bidColor else askColor
                val sideLabel = stringResource(
                    if (isBid) R.string.analysis_depth_buy_liquidity
                    else R.string.analysis_depth_sell_liquidity
                )
                val distSign = if (sel.distancePercentFromSpot >= 0.0) "+" else ""
                val distText = String.format(Locale.US, "%s%.2f%%", distSign, sel.distancePercentFromSpot)
                val cumText = WhaleFlowCalculator.formatCompactCurrency(sel.cumulativeUsd, vsCurrency = vsCurrency)
                val summary = stringResource(
                    R.string.analysis_depth_inspected_point,
                    sideLabel,
                    sel.priceFormatted,
                    distText,
                    cumText
                )
                val wallSuffix = if (sel.isWhaleWall) {
                    " · ${stringResource(R.string.analysis_depth_zone_whale_tag)} ${String.format(Locale.US, "%.1fx", sel.medianMultiple)}"
                } else {
                    ""
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(selColor.copy(alpha = 0.10f))
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .testTag("whale_depth_inspected_readout"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(selColor)
                    )
                    Text(
                        text = "$summary$wallSuffix",
                        style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.surface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun WhaleKeyWallLine(
    title: String,
    wall: OrderBookWhaleWall,
    vsCurrency: String,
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
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = "$prefix $title",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = accentColor,
                maxLines = 1
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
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
        }

        Text(
            text = "${WhaleFlowCalculator.formatCompactCurrency(wall.notionalUsd, vsCurrency = vsCurrency)} · ${String.format(Locale.US, "%.1fx", wall.medianMultiple)}",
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
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("whale_depth_skeleton"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(0.76f)
                .height(12.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(brush)
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(
                    modifier = Modifier
                        .width(96.dp)
                        .height(10.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(brush)
                )
                Box(
                    modifier = Modifier
                        .width(82.dp)
                        .height(14.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(brush)
                )
            }
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(96.dp)
                        .height(10.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(brush)
                )
                Box(
                    modifier = Modifier
                        .width(82.dp)
                        .height(14.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(brush)
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(7.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(brush)
        )
        // Side-by-side placeholder (green left + red right)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(144.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(126.dp)
                    .clip(RoundedCornerShape(topStart = 12.dp, bottomStart = 6.dp, topEnd = 4.dp, bottomEnd = 6.dp))
                    .background(brush)
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(110.dp)
                    .clip(RoundedCornerShape(topEnd = 12.dp, bottomEnd = 6.dp, topStart = 4.dp, bottomStart = 6.dp))
                    .background(brush)
            )
        }
    }
}
