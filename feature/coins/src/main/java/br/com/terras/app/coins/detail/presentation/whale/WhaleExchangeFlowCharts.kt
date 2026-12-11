package br.com.terras.app.coins.detail.presentation.whale

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.terras.app.common.onchain.ExchangeFlowSummary
import br.com.terras.app.common.onchain.WhaleDirection
import br.com.terras.app.common.onchain.WhaleFlowCalculator
import br.com.terras.app.common.onchain.WhaleSentiment
import br.com.terras.app.common.onchain.WhaleTransaction
import br.com.terras.app.cryptotrend.core.dsm.R
import br.com.terras.app.dsm.ui.component.TrendColor
import br.com.terras.app.dsm.ui.theme.asMoneyStyle
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

data class WhaleFlowChartBucket(
    val label: String,
    val outflowUsd: Double,
    val inflowUsd: Double,
    val netFlowUsd: Double,
    val cumulativeNetUsd: Double,
    val txCount: Int
)

/**
 * Pure JVM helper that groups exchange inflow/outflow transactions into chronological buckets
 * for the diverging Outflow (+) / Inflow (-) bar + cumulative Net Flow chart.
 */
object WhaleFlowChartBucketer {

    private val TIME_FORMATTER: DateTimeFormatter =
        DateTimeFormatter.ofPattern("HH:mm", Locale.US)
    private val DAY_FORMATTER: DateTimeFormatter =
        DateTimeFormatter.ofPattern("dd/MM", Locale.US)

    fun buildBuckets(
        transactions: List<WhaleTransaction>,
        maxBuckets: Int = 8,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<WhaleFlowChartBucket> {
        val exchangeTxs = transactions.filter {
            (it.direction == WhaleDirection.EXCHANGE_INFLOW ||
                it.direction == WhaleDirection.EXCHANGE_OUTFLOW) &&
                it.amountUsd.isFinite() &&
                it.amountUsd > 0.0
        }
        if (exchangeTxs.isEmpty()) return emptyList()

        val sorted = exchangeTxs.sortedBy { it.timestampMillis ?: Long.MAX_VALUE }
        val timestamps = sorted.mapNotNull { it.timestampMillis }
        val minTs = timestamps.minOrNull()
        val maxTs = timestamps.maxOrNull()

        val rawBuckets: List<Triple<String, Double, Pair<Double, Int>>> =
            if (minTs != null && maxTs != null && maxTs > minTs && sorted.size > maxBuckets) {
                val bucketCount = maxBuckets.coerceIn(2, 10)
                val span = (maxTs - minTs).coerceAtLeast(1L)
                val showDate = span > 24L * 3600L * 1000L
                val grouped = Array(bucketCount) { mutableListOf<WhaleTransaction>() }
                for (tx in sorted) {
                    val ts = tx.timestampMillis ?: maxTs
                    val normalized = ((ts - minTs).toDouble() / span.toDouble()).coerceIn(0.0, 1.0)
                    val idx = (normalized * (bucketCount - 1)).roundToInt().coerceIn(0, bucketCount - 1)
                    grouped[idx].add(tx)
                }
                grouped.mapIndexed { idx, list ->
                    val bucketEndTs = minTs + ((span.toDouble() * (idx + 1)) / bucketCount).toLong()
                    val label = formatTimestamp(bucketEndTs, showDate, zoneId)
                    var outUsd = 0.0
                    var inUsd = 0.0
                    list.forEach { tx ->
                        if (tx.direction == WhaleDirection.EXCHANGE_OUTFLOW) outUsd += tx.amountUsd
                        else inUsd += tx.amountUsd
                    }
                    Triple(label, outUsd, inUsd to list.size)
                }
            } else {
                val showDate = minTs != null && maxTs != null && (maxTs - minTs) > 24L * 3600L * 1000L
                val sliced = sorted.takeLast(maxBuckets)
                sliced.mapIndexed { idx, tx ->
                    val label = tx.timestampMillis?.let { formatTimestamp(it, showDate, zoneId) }
                        ?: "#${idx + 1}"
                    val outUsd = if (tx.direction == WhaleDirection.EXCHANGE_OUTFLOW) tx.amountUsd else 0.0
                    val inUsd = if (tx.direction == WhaleDirection.EXCHANGE_INFLOW) tx.amountUsd else 0.0
                    Triple(label, outUsd, inUsd to 1)
                }
            }

        var runningNet = 0.0
        return rawBuckets.map { (label, outUsd, inPair) ->
            val (inUsd, count) = inPair
            val net = outUsd - inUsd
            runningNet += net
            WhaleFlowChartBucket(
                label = label,
                outflowUsd = outUsd,
                inflowUsd = inUsd,
                netFlowUsd = net,
                cumulativeNetUsd = runningNet,
                txCount = count
            )
        }
    }

    private fun formatTimestamp(millis: Long, showDate: Boolean, zoneId: ZoneId): String {
        val zdt = Instant.ofEpochMilli(millis).atZone(zoneId)
        return (if (showDate) DAY_FORMATTER else TIME_FORMATTER).format(zdt)
    }
}

/**
 * Flat, cardless Exchange Inflow vs. Outflow visual section with:
 * 1. Proportional Outflow vs. Inflow pressure bar (matching DetailCoinSections / OrderBook style)
 * 2. Diverging Outflow (+) / Inflow (-) vertical bar chart + Cumulative Net Flow line overlay
 *    with tap-to-inspect period readout
 * 3. Compact Net Exchange Flow & Whale-to-Whale summary line
 */
@Composable
internal fun WhaleExchangeFlowSection(
    flow: ExchangeFlowSummary,
    transactions: List<WhaleTransaction>,
    modifier: Modifier = Modifier
) {
    val outflowColor = TrendColor.UP.textColor
    val inflowColor = TrendColor.DOWN.textColor
    val netLineColor = MaterialTheme.colorScheme.scrim

    val buckets = remember(transactions) {
        WhaleFlowChartBucketer.buildBuckets(transactions = transactions, maxBuckets = 8)
    }
    var selectedBucketIndex by remember(buckets) { mutableStateOf<Int?>(null) }

    val totalVolume = flow.totalExchangeVolumeUsd
    val outflowPct = if (totalVolume > 0.0) {
        ((flow.outflowUsd / totalVolume) * 100.0).roundToInt().coerceIn(0, 100)
    } else {
        50
    }
    val inflowPct = 100 - outflowPct
    val animatedOutflowRatio by animateFloatAsState(
        targetValue = if (totalVolume > 0.0) flow.outflowRatio.coerceIn(0.05f, 0.95f) else 0.5f,
        animationSpec = tween(durationMillis = 280),
        label = "whaleFlowSplitRatio"
    )
    val netColor = when {
        flow.netFlowUsd > 0.0 -> outflowColor
        flow.netFlowUsd < 0.0 -> inflowColor
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val netFormatted = remember(flow.netFlowUsd) {
        val prefix = if (flow.netFlowUsd > 0.0) "+" else ""
        prefix + WhaleFlowCalculator.formatCompactUsd(flow.netFlowUsd)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("whale_exchange_flow_section"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                painter = painterResource(id = R.drawable.ic_whale_radar_24dp),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.scrim,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = stringResource(R.string.whale_flow_card_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.surface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        // Top KPI metrics row (flat, tabular numbers)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "▲ ${stringResource(R.string.whale_flow_outflow)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = WhaleFlowCalculator.formatCompactUsd(flow.outflowUsd),
                        style = MaterialTheme.typography.titleSmall.asMoneyStyle(),
                        fontWeight = FontWeight.Bold,
                        color = outflowColor
                    )
                    Text(
                        text = "$outflowPct% · ${flow.outflowCount}",
                        style = MaterialTheme.typography.labelSmall.merge(
                            TextStyle(fontFeatureSettings = "tnum")
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.End
            ) {
                Text(
                    text = "${stringResource(R.string.whale_flow_inflow)} ▼",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "${flow.inflowCount} · $inflowPct%",
                        style = MaterialTheme.typography.labelSmall.merge(
                            TextStyle(fontFeatureSettings = "tnum")
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = WhaleFlowCalculator.formatCompactUsd(flow.inflowUsd),
                        style = MaterialTheme.typography.titleSmall.asMoneyStyle(),
                        fontWeight = FontWeight.Bold,
                        color = inflowColor
                    )
                }
            }
        }

        // Sleek split dominance bar (matches CommunitySentimentSection & OrderBookPressureHeader)
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .testTag("whale_flow_split_bar")
        ) {
            val gapPx = 3.dp.toPx()
            val usableWidth = (size.width - gapPx).coerceAtLeast(0f)
            val leftWidth = usableWidth * animatedOutflowRatio
            val rightWidth = (usableWidth - leftWidth).coerceAtLeast(0f)
            val radius = CornerRadius(size.height / 2f, size.height / 2f)

            drawRoundRect(
                color = if (totalVolume > 0.0) outflowColor else outflowColor.copy(alpha = 0.25f),
                topLeft = Offset.Zero,
                size = Size(leftWidth, size.height),
                cornerRadius = radius
            )
            if (rightWidth > 0f) {
                drawRoundRect(
                    color = if (totalVolume > 0.0) inflowColor else inflowColor.copy(alpha = 0.25f),
                    topLeft = Offset(leftWidth + gapPx, 0f),
                    size = Size(rightWidth, size.height),
                    cornerRadius = radius
                )
            }
        }

        // Diverging Outflow (+) vs Inflow (-) Canvas Chart with Cumulative Net Line
        if (buckets.isNotEmpty()) {
            val selectedBucket = selectedBucketIndex?.let { buckets.getOrNull(it) }

            // Chart legend + interactive inspection readout
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (selectedBucket != null) {
                    val bucketNetPrefix = if (selectedBucket.netFlowUsd > 0.0) "+" else ""
                    Text(
                        text = "${selectedBucket.label}  ▲ ${WhaleFlowCalculator.formatCompactUsd(selectedBucket.outflowUsd)}  ▼ ${WhaleFlowCalculator.formatCompactUsd(selectedBucket.inflowUsd)}  (${bucketNetPrefix}${WhaleFlowCalculator.formatCompactUsd(selectedBucket.netFlowUsd)})",
                        style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.surface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("whale_chart_selected_readout")
                    )
                } else {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FlowChartLegendDot(
                            color = outflowColor,
                            label = stringResource(R.string.whale_chart_legend_outflow)
                        )
                        FlowChartLegendDot(
                            color = inflowColor,
                            label = stringResource(R.string.whale_chart_legend_inflow)
                        )
                        FlowChartLegendLine(
                            color = netLineColor,
                            label = stringResource(R.string.whale_chart_legend_net)
                        )
                    }
                }
            }

            WhaleDivergingFlowChart(
                buckets = buckets,
                selectedIndex = selectedBucketIndex,
                onSelectIndex = { idx ->
                    selectedBucketIndex = if (selectedBucketIndex == idx) null else idx
                },
                outflowColor = outflowColor,
                inflowColor = inflowColor,
                netLineColor = netLineColor,
                gridColor = MaterialTheme.colorScheme.outlineVariant,
                highlightColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.08f)
            )
        } else {
            Text(
                text = stringResource(R.string.whale_chart_empty_flow),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 4.dp)
            )
        }

        // Bottom net flow & whale-to-whale inline summary
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = stringResource(R.string.whale_flow_net_label),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = netFormatted,
                    style = MaterialTheme.typography.labelMedium.asMoneyStyle(),
                    fontWeight = FontWeight.Bold,
                    color = netColor
                )
            }
            if (flow.whaleToWhaleCount > 0) {
                Text(
                    text = stringResource(
                        R.string.whale_flow_whale_to_whale,
                        WhaleFlowCalculator.formatCompactUsd(flow.whaleToWhaleUsd),
                        flow.whaleToWhaleCount
                    ),
                    style = MaterialTheme.typography.labelSmall.merge(
                        TextStyle(fontFeatureSettings = "tnum")
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun WhaleDivergingFlowChart(
    buckets: List<WhaleFlowChartBucket>,
    selectedIndex: Int?,
    onSelectIndex: (Int) -> Unit,
    outflowColor: Color,
    inflowColor: Color,
    netLineColor: Color,
    gridColor: Color,
    highlightColor: Color
) {
    val maxBarMagnitude = remember(buckets) {
        buckets.maxOfOrNull { max(it.outflowUsd, it.inflowUsd) }?.coerceAtLeast(1.0) ?: 1.0
    }
    val maxNetMagnitude = remember(buckets) {
        buckets.maxOfOrNull { abs(it.cumulativeNetUsd) }?.coerceAtLeast(1.0) ?: 1.0
    }
    val scaleMax = max(maxBarMagnitude, maxNetMagnitude)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("whale_diverging_flow_chart"),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left Y-axis scale (+max, $0, -max)
            Column(
                modifier = Modifier
                    .width(44.dp)
                    .height(148.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End
            ) {
                Text(
                    text = "+${WhaleFlowCalculator.formatCompactUsd(scaleMax)}",
                    style = MaterialTheme.typography.labelSmall.merge(
                        TextStyle(fontFeatureSettings = "tnum")
                    ),
                    fontSize = 9.5.sp,
                    color = outflowColor.copy(alpha = 0.85f),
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
                Text(
                    text = "-${WhaleFlowCalculator.formatCompactUsd(scaleMax)}",
                    style = MaterialTheme.typography.labelSmall.merge(
                        TextStyle(fontFeatureSettings = "tnum")
                    ),
                    fontSize = 9.5.sp,
                    color = inflowColor.copy(alpha = 0.85f),
                    maxLines = 1
                )
            }

            Spacer(modifier = Modifier.width(6.dp))

            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .height(148.dp)
                    .pointerInput(buckets) {
                        detectTapGestures { offset ->
                            if (buckets.isEmpty() || size.width <= 0) return@detectTapGestures
                            val slotWidth = size.width.toFloat() / buckets.size.toFloat()
                            val idx = (offset.x / slotWidth).toInt().coerceIn(0, buckets.lastIndex)
                            onSelectIndex(idx)
                        }
                    }
            ) {
                val count = buckets.size
                if (count == 0) return@Canvas

                val topPad = 8.dp.toPx()
                val bottomPad = 8.dp.toPx()
                val usableHeight = (size.height - topPad - bottomPad).coerceAtLeast(1f)
                val zeroY = topPad + usableHeight / 2f
                val halfHeight = (usableHeight / 2f).coerceAtLeast(1f)
                val slotWidth = size.width / count.toFloat()
                val barWidth = (slotWidth * 0.44f).coerceIn(8.dp.toPx(), 26.dp.toPx())
                val cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())

                val dashed = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)

                // Subtle top & bottom reference lines
                drawLine(
                    color = gridColor.copy(alpha = 0.45f),
                    start = Offset(0f, topPad),
                    end = Offset(size.width, topPad),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = dashed
                )
                drawLine(
                    color = gridColor.copy(alpha = 0.45f),
                    start = Offset(0f, size.height - bottomPad),
                    end = Offset(size.width, size.height - bottomPad),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = dashed
                )
                // Crisp zero baseline separating Outflow (+) above and Inflow (-) below
                drawLine(
                    color = gridColor,
                    start = Offset(0f, zeroY),
                    end = Offset(size.width, zeroY),
                    strokeWidth = 1.2.dp.toPx()
                )

                val netPoints = ArrayList<Offset>(count)

                buckets.forEachIndexed { index, bucket ->
                    val centerX = slotWidth * index + slotWidth / 2f
                    val isSelected = selectedIndex == index

                    if (isSelected) {
                        drawRoundRect(
                            color = highlightColor,
                            topLeft = Offset(slotWidth * index + 2.dp.toPx(), topPad / 2f),
                            size = Size((slotWidth - 4.dp.toPx()).coerceAtLeast(1f), size.height - topPad),
                            cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                        )
                    }

                    // Outflow bar (ABOVE zero baseline — green)
                    if (bucket.outflowUsd > 0.0) {
                        val frac = (bucket.outflowUsd / scaleMax).toFloat().coerceIn(0.04f, 1f)
                        val barHeight = (halfHeight - 2.dp.toPx()) * frac
                        val topY = zeroY - barHeight
                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    outflowColor,
                                    outflowColor.copy(alpha = if (isSelected) 0.72f else 0.48f)
                                ),
                                startY = topY,
                                endY = zeroY
                            ),
                            topLeft = Offset(centerX - barWidth / 2f, topY),
                            size = Size(barWidth, barHeight),
                            cornerRadius = cornerRadius
                        )
                    }

                    // Inflow bar (BELOW zero baseline — red)
                    if (bucket.inflowUsd > 0.0) {
                        val frac = (bucket.inflowUsd / scaleMax).toFloat().coerceIn(0.04f, 1f)
                        val barHeight = (halfHeight - 2.dp.toPx()) * frac
                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    inflowColor.copy(alpha = if (isSelected) 0.72f else 0.48f),
                                    inflowColor
                                ),
                                startY = zeroY,
                                endY = zeroY + barHeight
                            ),
                            topLeft = Offset(centerX - barWidth / 2f, zeroY),
                            size = Size(barWidth, barHeight),
                            cornerRadius = cornerRadius
                        )
                    }

                    // Cumulative Net Flow point
                    val netFrac = (bucket.cumulativeNetUsd / scaleMax).toFloat().coerceIn(-1f, 1f)
                    val netY = zeroY - (halfHeight - 4.dp.toPx()) * netFrac
                    netPoints.add(Offset(centerX, netY))
                }

                // Draw cumulative Net Flow trend polyline
                if (netPoints.size >= 2) {
                    val path = Path().apply {
                        moveTo(netPoints.first().x, netPoints.first().y)
                        for (i in 1 until netPoints.size) {
                            val prev = netPoints[i - 1]
                            val curr = netPoints[i]
                            val midX = (prev.x + curr.x) / 2f
                            cubicTo(midX, prev.y, midX, curr.y, curr.x, curr.y)
                        }
                    }
                    drawPath(
                        path = path,
                        color = netLineColor,
                        style = Stroke(
                            width = 2.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )
                }

                // Draw dots on cumulative Net Flow curve
                netPoints.forEachIndexed { idx, pt ->
                    val radius = if (selectedIndex == idx) 4.dp.toPx() else 2.5.dp.toPx()
                    drawCircle(
                        color = netLineColor,
                        radius = radius,
                        center = pt
                    )
                }
            }
        }

        // X-axis time labels aligned with bars
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 50.dp)
        ) {
            buckets.forEachIndexed { idx, bucket ->
                val showLabel = buckets.size <= 5 || idx == 0 || idx == buckets.lastIndex || idx % 2 == 0 || selectedIndex == idx
                Text(
                    text = if (showLabel) bucket.label else "",
                    style = MaterialTheme.typography.labelSmall.merge(
                        TextStyle(fontFeatureSettings = "tnum")
                    ),
                    fontSize = 9.5.sp,
                    fontWeight = if (selectedIndex == idx) FontWeight.Bold else FontWeight.Normal,
                    color = if (selectedIndex == idx) {
                        MaterialTheme.colorScheme.surface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun FlowChartLegendDot(
    color: Color,
    label: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontSize = 10.5.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun FlowChartLegendLine(
    color: Color,
    label: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .width(12.dp)
                .height(2.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontSize = 10.5.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
internal fun WhaleSentimentText(
    sentiment: WhaleSentiment,
    modifier: Modifier = Modifier
) {
    val (labelRes, color) = when (sentiment) {
        WhaleSentiment.ACCUMULATION -> R.string.whale_sentiment_accumulation to TrendColor.UP.textColor
        WhaleSentiment.DISTRIBUTION -> R.string.whale_sentiment_distribution to TrendColor.DOWN.textColor
        WhaleSentiment.NEUTRAL -> R.string.whale_sentiment_neutral to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = stringResource(labelRes),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = color,
            maxLines = 1
        )
    }
}
