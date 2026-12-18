package br.com.terras.app.coins.detail.presentation.whale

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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.terras.app.coins.detail.network.CvdTimeBucket
import br.com.terras.app.coins.detail.network.LiveTradeFlowSnapshot
import br.com.terras.app.coins.detail.network.TradeSweepBurst
import br.com.terras.app.coins.detail.presentation.AnalysisHelpTopic
import br.com.terras.app.coins.detail.presentation.AnalysisSectionHeader
import br.com.terras.app.common.onchain.WhaleFlowCalculator
import br.com.terras.app.cryptotrend.core.dsm.R
import br.com.terras.app.dsm.ui.component.ShimmerEffect
import br.com.terras.app.dsm.ui.component.TrendColor
import br.com.terras.app.dsm.ui.theme.asMoneyStyle
import kotlin.math.abs

@Composable
internal fun WhaleMarketTradesSection(
    tradeFlow: LiveTradeFlowSnapshot,
    isPaused: Boolean,
    selectedRefreshInterval: OrderBookRefreshInterval = OrderBookRefreshInterval.SECONDS_3,
    onSelectRefreshInterval: (OrderBookRefreshInterval) -> Unit = {},
    onTogglePaused: () -> Unit = {},
    onHelpClick: (AnalysisHelpTopic) -> Unit = {},
    modifier: Modifier = Modifier
) {
    if (tradeFlow.isUnavailable) {
        return
    }

    val buyColor = TrendColor.UP.textColor
    val sellColor = TrendColor.DOWN.textColor
    var refreshMenuExpanded by remember { mutableStateOf(false) }

    val thresholdFormatted = remember(
        tradeFlow.whaleThresholdUsd,
        tradeFlow.usdToLocalRate,
        tradeFlow.vsCurrency
    ) {
        WhaleFlowCalculator.formatCompactCurrency(
            amount = tradeFlow.whaleThresholdUsd,
            usdToLocalRate = tradeFlow.usdToLocalRate,
            vsCurrency = tradeFlow.vsCurrency
        )
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("whale_market_trades_section"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Cardless header with '?' explanation button and refresh-interval spinner
        val isShowingSkeleton = tradeFlow.isLoading && tradeFlow.cvdTimeline.isEmpty()

        AnalysisSectionHeader(
            title = stringResource(R.string.whale_tape_title),
            helpTopic = AnalysisHelpTopic.AGGRESSION_FLOW,
            onHelpClick = onHelpClick,
            iconRes = R.drawable.ic_whale_radar_24dp,
            trailing = if (!isShowingSkeleton) {
                {
                    Box {
                        val activeTint = if (isPaused || !tradeFlow.isConnected) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            buyColor
                        }
                        Row(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(
                                    role = Role.DropdownList,
                                    onClickLabel = stringResource(R.string.whale_tape_interval_cd),
                                    onClick = { refreshMenuExpanded = true }
                                )
                                .padding(horizontal = 8.dp)
                                .testTag("whale_tape_refresh_dropdown"),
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
                                    stringResource(R.string.whale_tape_paused_badge)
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
                                contentDescription = stringResource(R.string.whale_tape_interval_cd),
                                tint = activeTint,
                                modifier = Modifier.size(16.dp)
                            )
                        }

                        DropdownMenu(
                            expanded = refreshMenuExpanded,
                            onDismissRequest = { refreshMenuExpanded = false },
                            modifier = Modifier
                                .background(MaterialTheme.colorScheme.background)
                                .testTag("whale_tape_refresh_menu")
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
                                    modifier = Modifier.testTag("whale_tape_interval_option_${interval.seconds}s")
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
                                modifier = Modifier.testTag("whale_tape_pause_toggle")
                            )
                        }
                    }
                }
            } else {
                null
            }
        )

        if (isShowingSkeleton) {
            TradeTapeLoadingSkeleton()
            return
        }

        // Dynamic plain-language verdict exposing whale vs retail divergence or dominant aggression
        val verdictText = rememberAggressionVerdict(tradeFlow)
        Text(
            text = verdictText,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        // CVD Trajectory Curve + Delta Impulse Histogram
        val cvdFormatted = remember(
            tradeFlow.cvdUsd,
            tradeFlow.usdToLocalRate,
            tradeFlow.vsCurrency
        ) {
            formatSignedCurrency(
                amountUsd = tradeFlow.cvdUsd,
                usdToLocalRate = tradeFlow.usdToLocalRate,
                vsCurrency = tradeFlow.vsCurrency
            )
        }
        val cvdColor = deltaColor(tradeFlow.cvdUsd, buyColor, sellColor)

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.whale_tape_cvd_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    tradeFlow.activeSweep?.let { sweep ->
                        ActiveSweepBadge(
                            sweep = sweep,
                            usdToLocalRate = tradeFlow.usdToLocalRate,
                            vsCurrency = tradeFlow.vsCurrency,
                            buyColor = buyColor,
                            sellColor = sellColor
                        )
                    }
                    Text(
                        text = cvdFormatted,
                        style = MaterialTheme.typography.titleSmall.asMoneyStyle(),
                        fontWeight = FontWeight.Bold,
                        color = cvdColor,
                        modifier = Modifier.testTag("whale_tape_cvd_value")
                    )
                }
            }

            CvdTrajectoryCanvas(
                timeline = tradeFlow.cvdTimeline,
                buyColor = buyColor,
                sellColor = sellColor,
                baselineColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.28f),
                curveColor = cvdColor
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.whale_tape_axis_start),
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                )
                Text(
                    text = stringResource(R.string.whale_tape_axis_now),
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                )
            }
        }

        // Institutional (Whale) vs Retail Net Delta + Live Pace strip (cardless)
        val whaleDeltaFormatted = remember(
            tradeFlow.whaleCvdUsd,
            tradeFlow.usdToLocalRate,
            tradeFlow.vsCurrency
        ) {
            formatSignedCurrency(
                amountUsd = tradeFlow.whaleCvdUsd,
                usdToLocalRate = tradeFlow.usdToLocalRate,
                vsCurrency = tradeFlow.vsCurrency
            )
        }
        val retailDeltaFormatted = remember(
            tradeFlow.retailCvdUsd,
            tradeFlow.usdToLocalRate,
            tradeFlow.vsCurrency
        ) {
            formatSignedCurrency(
                amountUsd = tradeFlow.retailCvdUsd,
                usdToLocalRate = tradeFlow.usdToLocalRate,
                vsCurrency = tradeFlow.vsCurrency
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(
                modifier = Modifier.weight(1.25f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = stringResource(R.string.whale_tape_whales_net_label, thresholdFormatted),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = whaleDeltaFormatted,
                    style = MaterialTheme.typography.labelLarge.asMoneyStyle(),
                    fontWeight = FontWeight.Bold,
                    color = deltaColor(tradeFlow.whaleCvdUsd, buyColor, sellColor),
                    modifier = Modifier.testTag("whale_tape_whale_delta")
                )
                Text(
                    text = "▲ ${tradeFlow.whaleBuyCount} / ▼ ${tradeFlow.whaleSellCount}",
                    style = MaterialTheme.typography.labelSmall.merge(TextStyle(fontFeatureSettings = "tnum")),
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = stringResource(R.string.whale_tape_retail_net_label),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
                Text(
                    text = retailDeltaFormatted,
                    style = MaterialTheme.typography.labelLarge.asMoneyStyle(),
                    fontWeight = FontWeight.Bold,
                    color = deltaColor(tradeFlow.retailCvdUsd, buyColor, sellColor),
                    modifier = Modifier.testTag("whale_tape_retail_delta")
                )
            }

            Column(
                modifier = Modifier.weight(0.85f),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = stringResource(R.string.whale_tape_pace_label),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
                Text(
                    text = stringResource(R.string.whale_tape_pace_value, tradeFlow.tradesPerMinute),
                    style = MaterialTheme.typography.labelLarge.asMoneyStyle(),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.testTag("whale_tape_pace_value")
                )
            }
        }
    }
}

@Composable
private fun ActiveSweepBadge(
    sweep: TradeSweepBurst,
    usdToLocalRate: Double,
    vsCurrency: String,
    buyColor: Color,
    sellColor: Color
) {
    val color = if (sweep.isBuy) buyColor else sellColor
    val arrow = if (sweep.isBuy) "▲" else "▼"
    val totalFormatted = remember(sweep.totalNotionalUsd, usdToLocalRate, vsCurrency) {
        WhaleFlowCalculator.formatCompactCurrency(
            amount = sweep.totalNotionalUsd,
            usdToLocalRate = usdToLocalRate,
            vsCurrency = vsCurrency
        )
    }

    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(color.copy(alpha = 0.14f))
            .padding(horizontal = 6.dp, vertical = 2.dp)
            .testTag("whale_tape_sweep_badge")
    ) {
        Text(
            text = stringResource(
                R.string.whale_tape_sweep_badge,
                arrow,
                sweep.tradeCount,
                totalFormatted
            ),
            style = MaterialTheme.typography.labelSmall.merge(TextStyle(fontFeatureSettings = "tnum")),
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = color,
            maxLines = 1
        )
    }
}

@Composable
private fun CvdTrajectoryCanvas(
    timeline: List<CvdTimeBucket>,
    buyColor: Color,
    sellColor: Color,
    baselineColor: Color,
    curveColor: Color
) {
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(92.dp)
            .testTag("whale_tape_cvd_chart")
    ) {
        val topPad = 8.dp.toPx()
        val bottomPad = 8.dp.toPx()
        val usableHeight = (size.height - topPad - bottomPad).coerceAtLeast(1f)

        if (timeline.isEmpty()) {
            val midY = topPad + usableHeight / 2f
            drawLine(
                color = baselineColor,
                start = Offset(0f, midY),
                end = Offset(size.width, midY),
                strokeWidth = 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))
            )
            return@Canvas
        }

        // Compute CVD y-range ensuring 0.0 is always included
        var minCvd = 0.0
        var maxCvd = 0.0
        var maxAbsDelta = 1.0
        for (bucket in timeline) {
            if (bucket.cumulativeCvdUsd < minCvd) minCvd = bucket.cumulativeCvdUsd
            if (bucket.cumulativeCvdUsd > maxCvd) maxCvd = bucket.cumulativeCvdUsd
            val absDelta = abs(bucket.deltaUsd)
            if (absDelta > maxAbsDelta) maxAbsDelta = absDelta
        }
        val span = (maxCvd - minCvd).coerceAtLeast(1.0)
        fun yForCvd(value: Double): Float {
            val norm = ((value - minCvd) / span).toFloat().coerceIn(0f, 1f)
            return topPad + usableHeight * (1f - norm)
        }

        val zeroY = yForCvd(0.0)

        // Dashed zero baseline
        drawLine(
            color = baselineColor,
            start = Offset(0f, zeroY),
            end = Offset(size.width, zeroY),
            strokeWidth = 1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))
        )

        val count = timeline.size
        val stepX = if (count > 1) size.width / (count - 1).toFloat() else size.width
        val barWidth = if (count > 1) {
            (size.width / count.toFloat() * 0.42f).coerceIn(3.dp.toPx(), 12.dp.toPx())
        } else {
            10.dp.toPx()
        }
        val maxBarHeight = (usableHeight * 0.42f).coerceAtLeast(4.dp.toPx())

        // Draw subtle per-bucket net delta impulse bars anchored at zeroY
        timeline.forEachIndexed { idx, bucket ->
            val xCenter = if (count > 1) idx * stepX else size.width * 0.5f
            val barH = ((abs(bucket.deltaUsd) / maxAbsDelta).toFloat() * maxBarHeight)
                .coerceAtLeast(if (abs(bucket.deltaUsd) > 0.0) 2.dp.toPx() else 0f)
            if (barH > 0f) {
                val isPositive = bucket.deltaUsd >= 0.0
                val barTop = if (isPositive) {
                    (zeroY - barH).coerceAtLeast(topPad)
                } else {
                    zeroY
                }
                val clampedH = if (isPositive) {
                    (zeroY - barTop).coerceAtLeast(0f)
                } else {
                    barH.coerceAtMost((topPad + usableHeight - zeroY).coerceAtLeast(0f))
                }
                if (clampedH > 0f) {
                    drawRoundRect(
                        color = (if (isPositive) buyColor else sellColor).copy(alpha = 0.24f),
                        topLeft = Offset((xCenter - barWidth / 2f).coerceIn(0f, size.width - barWidth), barTop),
                        size = Size(barWidth, clampedH),
                        cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                    )
                }
            }
        }

        // Draw cumulative CVD curve + gradient fill toward zeroY
        val points = timeline.mapIndexed { idx, bucket ->
            val x = if (count > 1) idx * stepX else size.width
            Offset(x, yForCvd(bucket.cumulativeCvdUsd))
        }

        if (points.size >= 2) {
            val linePath = Path().apply {
                moveTo(points.first().x, points.first().y)
                for (i in 1 until points.size) {
                    val prev = points[i - 1]
                    val curr = points[i]
                    val midX = (prev.x + curr.x) / 2f
                    cubicTo(midX, prev.y, midX, curr.y, curr.x, curr.y)
                }
            }

            val fillPath = Path().apply {
                addPath(linePath)
                lineTo(points.last().x, zeroY)
                lineTo(points.first().x, zeroY)
                close()
            }

            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        curveColor.copy(alpha = 0.20f),
                        curveColor.copy(alpha = 0.02f)
                    ),
                    startY = topPad,
                    endY = size.height
                )
            )

            drawPath(
                path = linePath,
                color = curveColor,
                style = Stroke(
                    width = 2.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )
        }

        val lastPt = points.last()
        drawCircle(
            color = curveColor.copy(alpha = 0.24f),
            radius = 7.dp.toPx(),
            center = lastPt
        )
        drawCircle(
            color = curveColor,
            radius = 3.5.dp.toPx(),
            center = lastPt
        )
    }
}

@Composable
private fun rememberAggressionVerdict(tradeFlow: LiveTradeFlowSnapshot): String {
    val threshold = tradeFlow.whaleThresholdUsd
    val fxRate = tradeFlow.usdToLocalRate
    val vsCurrency = tradeFlow.vsCurrency

    val whaleSigned = remember(tradeFlow.whaleCvdUsd, fxRate, vsCurrency) {
        formatSignedCurrency(tradeFlow.whaleCvdUsd, fxRate, vsCurrency)
    }
    val retailSigned = remember(tradeFlow.retailCvdUsd, fxRate, vsCurrency) {
        formatSignedCurrency(tradeFlow.retailCvdUsd, fxRate, vsCurrency)
    }
    val netSigned = remember(tradeFlow.cvdUsd, fxRate, vsCurrency) {
        formatSignedCurrency(tradeFlow.cvdUsd, fxRate, vsCurrency)
    }

    return when {
        tradeFlow.whaleCvdUsd >= threshold * 0.5 && tradeFlow.retailCvdUsd <= -threshold * 0.2 -> {
            stringResource(R.string.whale_tape_verdict_divergence_bull, whaleSigned, retailSigned)
        }
        tradeFlow.whaleCvdUsd <= -threshold * 0.5 && tradeFlow.retailCvdUsd >= threshold * 0.2 -> {
            stringResource(R.string.whale_tape_verdict_divergence_bear, whaleSigned, retailSigned)
        }
        tradeFlow.cvdUsd >= threshold * 0.25 -> {
            stringResource(R.string.whale_tape_verdict_bull, netSigned)
        }
        tradeFlow.cvdUsd <= -threshold * 0.25 -> {
            stringResource(R.string.whale_tape_verdict_bear, netSigned)
        }
        else -> stringResource(R.string.whale_tape_verdict_balanced)
    }
}

@Composable
private fun TradeTapeLoadingSkeleton() {
    val brush = ShimmerEffect()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("whale_tape_loading"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(92.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(brush)
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(brush)
        )
    }
}

@Composable
private fun deltaColor(value: Double, buyColor: Color, sellColor: Color): Color = when {
    abs(value) < 1.0 -> MaterialTheme.colorScheme.onSurfaceVariant
    value > 0.0 -> buyColor
    else -> sellColor
}

private fun formatSignedCurrency(
    amountUsd: Double,
    usdToLocalRate: Double,
    vsCurrency: String
): String {
    val prefix = when {
        amountUsd >= 1.0 -> "+"
        amountUsd <= -1.0 -> "-"
        else -> ""
    }
    val magnitude = WhaleFlowCalculator.formatCompactCurrency(
        amount = abs(amountUsd),
        usdToLocalRate = usdToLocalRate,
        vsCurrency = vsCurrency
    )
    return "$prefix$magnitude"
}
