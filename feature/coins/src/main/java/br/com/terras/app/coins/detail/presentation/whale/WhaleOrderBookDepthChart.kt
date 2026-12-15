package br.com.terras.app.coins.detail.presentation.whale

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
 * - Auto-refreshes every 15 seconds (with Pause toggle)
 */
@Composable
internal fun WhaleOrderBookDepthSection(
    walls: OrderBookWhaleWalls?,
    isLoading: Boolean,
    isUnavailable: Boolean,
    isPaused: Boolean,
    selectedRefreshInterval: OrderBookRefreshInterval = OrderBookRefreshInterval.SECONDS_15,
    onSelectRefreshInterval: (OrderBookRefreshInterval) -> Unit = {},
    onTogglePaused: () -> Unit,
    onHelpClick: (AnalysisHelpTopic) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val bidColor = TrendColor.UP.textColor
    val askColor = TrendColor.DOWN.textColor

    val zoneMap = remember(walls?.bidDepthPoints, walls?.askDepthPoints) {
        if (walls == null) {
            OrderBookPriceZoneMap(emptyList(), emptyList(), 1.0)
        } else {
            OrderBookPriceZoneBuilder.buildZones(
                bidPoints = walls.bidDepthPoints,
                askPoints = walls.askDepthPoints,
                maxZonesPerSide = 3
            )
        }
    }

    var selectedZoneId by remember(walls?.pairSymbol) { mutableStateOf<String?>(null) }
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
            isUnavailable || walls == null || zoneMap.isEmpty -> {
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

                // Vertical Price Zone Map: Resistance (Top) -> Current Price -> Support (Bottom)
                VerticalPriceLiquidityMap(
                    zoneMap = zoneMap,
                    spotPriceFormatted = walls.spotPriceFormatted,
                    vsCurrency = walls.vsCurrency,
                    selectedZoneId = selectedZoneId,
                    onSelectZone = { id ->
                        selectedZoneId = if (selectedZoneId == id) null else id
                    },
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
                                    val matchingId = findZoneIdForWall(zoneMap.supportZones, strongestBid)
                                    if (matchingId != null) {
                                        selectedZoneId = if (selectedZoneId == matchingId) null else matchingId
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
                                title = stringResource(R.string.analysis_depth_wall_ask_title),
                                wall = strongestAsk,
                                vsCurrency = walls.vsCurrency,
                                accentColor = askColor,
                                prefix = "▼",
                                onClick = {
                                    val matchingId = findZoneIdForWall(zoneMap.resistanceZones, strongestAsk)
                                    if (matchingId != null) {
                                        selectedZoneId = if (selectedZoneId == matchingId) null else matchingId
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

private fun findZoneIdForWall(
    zones: List<OrderBookPriceZone>,
    wall: OrderBookWhaleWall
): String? {
    if (zones.isEmpty()) return null
    val absDist = abs(wall.distancePercentFromSpot)
    // Zones can be ascending or descending by distance; pick tightest zone covering this wall
    return zones
        .filter { abs(it.distancePercentFromSpot) + 1e-6 >= absDist }
        .minByOrNull { abs(it.distancePercentFromSpot) }
        ?.id
        ?: zones.maxByOrNull { abs(it.distancePercentFromSpot) }?.id
}

@Composable
private fun VerticalPriceLiquidityMap(
    zoneMap: OrderBookPriceZoneMap,
    spotPriceFormatted: String,
    vsCurrency: String,
    selectedZoneId: String?,
    onSelectZone: (String) -> Unit,
    bidColor: Color,
    askColor: Color
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("whale_depth_canvas"),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (zoneMap.resistanceZones.isNotEmpty()) {
            Text(
                text = stringResource(R.string.analysis_depth_zone_resistance_header),
                style = MaterialTheme.typography.labelSmall,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.5.sp,
                color = askColor.copy(alpha = 0.9f),
                modifier = Modifier.padding(top = 2.dp)
            )
            zoneMap.resistanceZones.forEach { zone ->
                PriceZoneRow(
                    zone = zone,
                    maxCumulativeUsd = zoneMap.maxCumulativeUsd,
                    vsCurrency = vsCurrency,
                    isSelected = selectedZoneId == zone.id,
                    onClick = { onSelectZone(zone.id) },
                    accentColor = askColor
                )
            }
        }

        // Current Spot Price Divider
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            HorizontalDivider(
                modifier = Modifier.weight(1f),
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.45f)
            )
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.scrim.copy(alpha = 0.5f)),
                modifier = Modifier.padding(horizontal = 8.dp)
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
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                )
            }
            HorizontalDivider(
                modifier = Modifier.weight(1f),
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.45f)
            )
        }

        if (zoneMap.supportZones.isNotEmpty()) {
            zoneMap.supportZones.forEach { zone ->
                PriceZoneRow(
                    zone = zone,
                    maxCumulativeUsd = zoneMap.maxCumulativeUsd,
                    vsCurrency = vsCurrency,
                    isSelected = selectedZoneId == zone.id,
                    onClick = { onSelectZone(zone.id) },
                    accentColor = bidColor
                )
            }
            Text(
                text = stringResource(R.string.analysis_depth_zone_support_header),
                style = MaterialTheme.typography.labelSmall,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.5.sp,
                color = bidColor.copy(alpha = 0.9f),
                modifier = Modifier.padding(top = 2.dp)
            )
        }
    }
}

@Composable
private fun PriceZoneRow(
    zone: OrderBookPriceZone,
    maxCumulativeUsd: Double,
    vsCurrency: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    accentColor: Color
) {
    val targetFrac = (zone.cumulativeUsd / maxCumulativeUsd).toFloat().coerceIn(0.06f, 1f)
    val animatedFracState = animateFloatAsState(
        targetValue = targetFrac,
        animationSpec = tween(durationMillis = 360),
        label = "zoneBar_${zone.id}"
    )
    val distFormatted = remember(zone.distancePercentFromSpot) {
        val sign = if (zone.distancePercentFromSpot >= 0.0) "+" else ""
        String.format(Locale.US, "%s%.1f%%", sign, zone.distancePercentFromSpot)
    }
    val cumulativeFormatted = remember(zone.cumulativeUsd, vsCurrency) {
        WhaleFlowCalculator.formatCompactCurrency(zone.cumulativeUsd, vsCurrency = vsCurrency)
    }
    val wallAccentColor = MaterialTheme.colorScheme.scrim

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(
                if (isSelected) MaterialTheme.colorScheme.surface.copy(alpha = 0.07f)
                else Color.Transparent
            )
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 6.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 28.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Left: Price target + % distance from current price
            Column(
                modifier = Modifier.width(114.dp),
                verticalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                Text(
                    text = stringResource(R.string.analysis_depth_zone_up_to, zone.targetPriceFormatted),
                    style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
                    fontSize = 11.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.surface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = distFormatted,
                        style = MaterialTheme.typography.labelSmall.merge(
                            TextStyle(fontFeatureSettings = "tnum")
                        ),
                        fontSize = 10.sp,
                        color = accentColor.copy(alpha = 0.9f),
                        maxLines = 1
                    )
                    if (zone.hasWhaleWall) {
                        Text(
                            text = "• ${stringResource(R.string.analysis_depth_zone_whale_tag)}",
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = wallAccentColor,
                            maxLines = 1
                        )
                    }
                }
            }

            // Middle: Shared-scale horizontal cumulative bar (state read deferred to Canvas draw phase)
            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .height(14.dp)
            ) {
                val radius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                drawRoundRect(
                    color = accentColor.copy(alpha = 0.10f),
                    topLeft = Offset.Zero,
                    size = size,
                    cornerRadius = radius
                )
                val barW = (size.width * animatedFracState.value).coerceAtLeast(6.dp.toPx())
                drawRoundRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            accentColor.copy(alpha = if (isSelected) 0.92f else 0.58f),
                            accentColor
                        ),
                        startX = 0f,
                        endX = barW
                    ),
                    topLeft = Offset.Zero,
                    size = Size(barW, size.height),
                    cornerRadius = radius
                )
            }

            // Right: Exact cumulative liquidity value in active currency
            Text(
                text = cumulativeFormatted,
                style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                color = accentColor,
                textAlign = TextAlign.End,
                maxLines = 1,
                modifier = Modifier.width(76.dp)
            )
        }

        AnimatedVisibility(visible = isSelected) {
            val detailText = if (zone.highlightedWallPriceFormatted != null && zone.highlightedWallUsd != null) {
                val formattedWall = WhaleFlowCalculator.formatCompactCurrency(zone.highlightedWallUsd, vsCurrency = vsCurrency)
                stringResource(
                    R.string.analysis_depth_zone_detail,
                    zone.levelCount,
                    "${zone.highlightedWallPriceFormatted} ($formattedWall)"
                )
            } else {
                stringResource(
                    R.string.analysis_depth_zone_detail_plain,
                    zone.levelCount,
                    zone.targetPriceFormatted
                )
            }
            Text(
                text = detailText,
                style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
                fontSize = 10.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .padding(top = 4.dp)
                    .testTag("whale_depth_inspected_readout")
            )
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
        // Top resistance rows + spot divider + bottom support rows
        listOf(0.85f, 0.45f).forEach { frac ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(26.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(96.dp)
                        .height(14.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(brush)
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(frac)
                            .height(14.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(brush)
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth(0.45f)
                .height(20.dp)
                .align(Alignment.CenterHorizontally)
                .clip(RoundedCornerShape(999.dp))
                .background(brush)
        )
        listOf(0.42f, 0.92f).forEach { frac ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(26.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(96.dp)
                        .height(14.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(brush)
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(frac)
                            .height(14.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(brush)
                    )
                }
            }
        }
    }
}
