package br.com.terras.app.coins.detail.presentation.whale

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.terras.app.coins.detail.presentation.AnalysisHelpTopic
import br.com.terras.app.coins.detail.presentation.AnalysisSectionHeader
import br.com.terras.app.common.onchain.ExchangeFlowSummary
import br.com.terras.app.common.onchain.WhaleDirection
import br.com.terras.app.common.onchain.WhaleFlowCalculator
import br.com.terras.app.common.onchain.WhaleSentiment
import br.com.terras.app.common.onchain.WhaleTransaction
import br.com.terras.app.cryptotrend.core.dsm.R
import br.com.terras.app.dsm.ui.component.TrendColor
import br.com.terras.app.dsm.ui.theme.asMoneyStyle
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

data class WhaleFlowChartBucket(
    val label: String,
    val outflowUsd: Double,
    val inflowUsd: Double,
    val netFlowUsd: Double,
    val cumulativeNetUsd: Double,
    val txCount: Int,
    val epochDay: Long? = null
)

/**
 * Pure JVM helper that groups exchange inflow/outflow transactions into active-only chronological buckets:
 * - Multi-day spans group cleanly by calendar day (skipping empty days completely).
 * - Intraday spans group into active time slices.
 */
object WhaleFlowChartBucketer {

    private val TIME_FORMATTER: DateTimeFormatter =
        DateTimeFormatter.ofPattern("HH:mm", Locale.US)
    private val DAY_FORMATTER: DateTimeFormatter =
        DateTimeFormatter.ofPattern("dd/MM", Locale.US)

    private data class RawFlowBucket(
        val label: String,
        val outflowUsd: Double,
        val inflowUsd: Double,
        val txCount: Int,
        val epochDay: Long?
    )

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
        val isMultiDay = minTs != null && maxTs != null && (maxTs - minTs) > 24L * 3600L * 1000L

        val rawBuckets: List<RawFlowBucket> = when {
            isMultiDay -> {
                // Group strictly by active calendar day so zero-activity days never render
                val byDate = linkedMapOf<LocalDate?, MutableList<WhaleTransaction>>()
                for (tx in sorted) {
                    val localDate = tx.timestampMillis?.let {
                        Instant.ofEpochMilli(it).atZone(zoneId).toLocalDate()
                    }
                    byDate.getOrPut(localDate) { mutableListOf() }.add(tx)
                }
                byDate.entries
                    .mapIndexedNotNull { idx, (date, list) ->
                        var outUsd = 0.0
                        var inUsd = 0.0
                        list.forEach { tx ->
                            if (tx.direction == WhaleDirection.EXCHANGE_OUTFLOW) outUsd += tx.amountUsd
                            else inUsd += tx.amountUsd
                        }
                        if (outUsd <= 0.0 && inUsd <= 0.0) return@mapIndexedNotNull null
                        val label = date?.let { DAY_FORMATTER.format(it) } ?: "#${idx + 1}"
                        RawFlowBucket(
                            label = label,
                            outflowUsd = outUsd,
                            inflowUsd = inUsd,
                            txCount = list.size,
                            epochDay = date?.toEpochDay()
                        )
                    }
                    .takeLast(maxBuckets.coerceIn(1, 10))
            }
            minTs != null && maxTs != null && maxTs > minTs && sorted.size > maxBuckets -> {
                val bucketCount = maxBuckets.coerceIn(2, 10)
                val span = (maxTs - minTs).coerceAtLeast(1L)
                val grouped = Array(bucketCount) { mutableListOf<WhaleTransaction>() }
                for (tx in sorted) {
                    val ts = tx.timestampMillis ?: maxTs
                    val normalized = ((ts - minTs).toDouble() / span.toDouble()).coerceIn(0.0, 1.0)
                    val idx = (normalized * (bucketCount - 1)).roundToInt().coerceIn(0, bucketCount - 1)
                    grouped[idx].add(tx)
                }
                grouped.mapIndexedNotNull { idx, list ->
                    if (list.isEmpty()) return@mapIndexedNotNull null
                    var outUsd = 0.0
                    var inUsd = 0.0
                    list.forEach { tx ->
                        if (tx.direction == WhaleDirection.EXCHANGE_OUTFLOW) outUsd += tx.amountUsd
                        else inUsd += tx.amountUsd
                    }
                    if (outUsd <= 0.0 && inUsd <= 0.0) return@mapIndexedNotNull null
                    val repTs = list.mapNotNull { it.timestampMillis }.maxOrNull()
                        ?: (minTs + ((span.toDouble() * (idx + 1)) / bucketCount).toLong())
                    val zdt = Instant.ofEpochMilli(repTs).atZone(zoneId)
                    RawFlowBucket(
                        label = TIME_FORMATTER.format(zdt),
                        outflowUsd = outUsd,
                        inflowUsd = inUsd,
                        txCount = list.size,
                        epochDay = zdt.toLocalDate().toEpochDay()
                    )
                }
            }
            else -> {
                sorted.takeLast(maxBuckets).mapIndexed { idx, tx ->
                    val zdt = tx.timestampMillis?.let { Instant.ofEpochMilli(it).atZone(zoneId) }
                    val label = zdt?.let { TIME_FORMATTER.format(it) } ?: "#${idx + 1}"
                    val outUsd = if (tx.direction == WhaleDirection.EXCHANGE_OUTFLOW) tx.amountUsd else 0.0
                    val inUsd = if (tx.direction == WhaleDirection.EXCHANGE_INFLOW) tx.amountUsd else 0.0
                    RawFlowBucket(
                        label = label,
                        outflowUsd = outUsd,
                        inflowUsd = inUsd,
                        txCount = 1,
                        epochDay = zdt?.toLocalDate()?.toEpochDay()
                    )
                }
            }
        }

        var runningNet = 0.0
        return rawBuckets.map { raw ->
            val net = raw.outflowUsd - raw.inflowUsd
            runningNet += net
            WhaleFlowChartBucket(
                label = raw.label,
                outflowUsd = raw.outflowUsd,
                inflowUsd = raw.inflowUsd,
                netFlowUsd = net,
                cumulativeNetUsd = runningNet,
                txCount = raw.txCount,
                epochDay = raw.epochDay
            )
        }
    }
}

/**
 * Flat, cardless Exchange Flow section featuring:
 * - Clear verdict pill (Accumulation / Sell Pressure / Balanced) & plain-language takeaway
 * - 3-metric KPI strip (Withdrawals, Deposits, Net Flow)
 * - Clean proportional Outflow (green) vs Inflow (red) split bar matching Sentiment visual weight
 */
@Composable
internal fun WhaleExchangeFlowSection(
    flow: ExchangeFlowSummary,
    @Suppress("UNUSED_PARAMETER") transactions: List<WhaleTransaction>,
    usdToLocalRate: Double = 1.0,
    vsCurrency: String = "usd",
    onHelpClick: (AnalysisHelpTopic) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val outflowColor = TrendColor.UP.textColor
    val inflowColor = TrendColor.DOWN.textColor

    val totalVolume = flow.totalExchangeVolumeUsd
    val outflowPct = if (totalVolume > 0.0) {
        ((flow.outflowUsd / totalVolume) * 100.0).roundToInt().coerceIn(0, 100)
    } else {
        50
    }
    val inflowPct = 100 - outflowPct
    val targetOutflowRatio = when {
        totalVolume <= 0.0 -> 0.5f
        flow.inflowUsd <= 0.0 -> 1f
        flow.outflowUsd <= 0.0 -> 0f
        else -> flow.outflowRatio.coerceIn(0.06f, 0.94f)
    }
    val animatedOutflowRatioState = animateFloatAsState(
        targetValue = targetOutflowRatio,
        animationSpec = tween(durationMillis = 280),
        label = "whaleFlowSplitRatio"
    )
    val netColor = when {
        flow.netFlowUsd > 0.0 -> outflowColor
        flow.netFlowUsd < 0.0 -> inflowColor
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val netFormatted = remember(flow.netFlowUsd, usdToLocalRate, vsCurrency) {
        val prefix = if (flow.netFlowUsd > 0.0) "+" else ""
        prefix + WhaleFlowCalculator.formatCompactCurrency(
            amount = flow.netFlowUsd,
            usdToLocalRate = usdToLocalRate,
            vsCurrency = vsCurrency
        )
    }

    val summaryRes = when (flow.sentiment) {
        WhaleSentiment.ACCUMULATION -> R.string.analysis_flow_summary_accumulation
        WhaleSentiment.DISTRIBUTION -> R.string.analysis_flow_summary_distribution
        WhaleSentiment.NEUTRAL -> R.string.analysis_flow_summary_neutral
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("whale_exchange_flow_section"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        AnalysisSectionHeader(
            title = stringResource(R.string.analysis_flow_title),
            helpTopic = AnalysisHelpTopic.EXCHANGE_FLOW,
            onHelpClick = onHelpClick,
            iconRes = R.drawable.ic_whale_radar_24dp
        )

        Text(
            text = stringResource(summaryRes),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            lineHeight = 17.sp
        )

        // Crisp 3-column summary (Withdrawals | Deposits | Net Flow)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "▲ ${stringResource(R.string.analysis_flow_outflow_short)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = WhaleFlowCalculator.formatCompactCurrency(
                        amount = flow.outflowUsd,
                        usdToLocalRate = usdToLocalRate,
                        vsCurrency = vsCurrency
                    ),
                    style = MaterialTheme.typography.titleSmall.asMoneyStyle(),
                    fontWeight = FontWeight.Bold,
                    color = outflowColor,
                    maxLines = 1
                )
                Text(
                    text = "$outflowPct% · ${stringResource(R.string.analysis_flow_txs_count, flow.outflowCount)}",
                    style = MaterialTheme.typography.labelSmall.merge(
                        TextStyle(fontFeatureSettings = "tnum")
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "${stringResource(R.string.analysis_flow_inflow_short)} ▼",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = WhaleFlowCalculator.formatCompactCurrency(
                        amount = flow.inflowUsd,
                        usdToLocalRate = usdToLocalRate,
                        vsCurrency = vsCurrency
                    ),
                    style = MaterialTheme.typography.titleSmall.asMoneyStyle(),
                    fontWeight = FontWeight.Bold,
                    color = inflowColor,
                    maxLines = 1
                )
                Text(
                    text = "$inflowPct% · ${stringResource(R.string.analysis_flow_txs_count, flow.inflowCount)}",
                    style = MaterialTheme.typography.labelSmall.merge(
                        TextStyle(fontFeatureSettings = "tnum")
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }

            Column(
                modifier = Modifier.weight(0.85f),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = stringResource(R.string.analysis_flow_net_short),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = netFormatted,
                    style = MaterialTheme.typography.titleSmall.asMoneyStyle(),
                    fontWeight = FontWeight.Bold,
                    color = netColor,
                    maxLines = 1
                )
            }
        }

        // Split dominance bar (10dp height matching Community Sentiment)
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .testTag("whale_flow_split_bar")
        ) {
            val radius = CornerRadius(size.height / 2f, size.height / 2f)
            if (totalVolume <= 0.0) {
                val gapPx = 3.dp.toPx()
                val half = ((size.width - gapPx) / 2f).coerceAtLeast(0f)
                drawRoundRect(
                    color = outflowColor.copy(alpha = 0.22f),
                    topLeft = Offset.Zero,
                    size = Size(half, size.height),
                    cornerRadius = radius
                )
                drawRoundRect(
                    color = inflowColor.copy(alpha = 0.22f),
                    topLeft = Offset(half + gapPx, 0f),
                    size = Size(half, size.height),
                    cornerRadius = radius
                )
            } else {
                val ratio = animatedOutflowRatioState.value.coerceIn(0f, 1f)
                val showBoth = ratio > 0.01f && ratio < 0.99f
                val gapPx = if (showBoth) 3.dp.toPx() else 0f
                val usableWidth = (size.width - gapPx).coerceAtLeast(0f)
                val leftWidth = usableWidth * ratio
                val rightWidth = (usableWidth - leftWidth).coerceAtLeast(0f)

                if (leftWidth > 0f) {
                    drawRoundRect(
                        color = outflowColor,
                        topLeft = Offset.Zero,
                        size = Size(leftWidth, size.height),
                        cornerRadius = radius
                    )
                }
                if (rightWidth > 0f) {
                    drawRoundRect(
                        color = inflowColor,
                        topLeft = Offset(leftWidth + gapPx, 0f),
                        size = Size(rightWidth, size.height),
                        cornerRadius = radius
                    )
                }
            }
        }

        if (totalVolume <= 0.0) {
            Text(
                text = stringResource(R.string.whale_chart_empty_flow),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 2.dp)
            )
        }

        if (flow.whaleToWhaleCount > 0) {
            Text(
                text = stringResource(
                    R.string.analysis_flow_otc_note,
                    WhaleFlowCalculator.formatCompactCurrency(
                        amount = flow.whaleToWhaleUsd,
                        usdToLocalRate = usdToLocalRate,
                        vsCurrency = vsCurrency
                    ),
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
