package br.com.terras.app.coins.detail.presentation

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.terras.app.coins.detail.domain.ConfluenceScorePoint
import br.com.terras.app.coins.detail.domain.ConfluenceTimelineEvent
import br.com.terras.app.coins.detail.domain.TradingConfluenceResult
import br.com.terras.app.coins.detail.domain.TradingVerdict
import br.com.terras.app.common.defaultContentLocale
import br.com.terras.app.cryptotrend.core.dsm.R
import br.com.terras.app.dsm.ui.component.ShimmerEffect
import br.com.terras.app.dsm.ui.component.TrendColor
import br.com.terras.app.dsm.ui.theme.asMoneyStyle
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
internal fun TradingConfluenceSection(
    result: TradingConfluenceResult,
    onHelpClick: (AnalysisHelpTopic) -> Unit,
    modifier: Modifier = Modifier,
    priceFormatter: (Double) -> String = { price -> String.format(java.util.Locale.US, "$%.2f", price) },
    fxRate: Double = 1.0,
    vsCurrency: String = "usd",
    timelineEvents: List<ConfluenceTimelineEvent> = emptyList(),
    scoreHistory: List<ConfluenceScorePoint> = emptyList(),
    timeframeLabel: String? = null
) {
    val buyColor = TrendColor.UP.textColor
    val sellColor = TrendColor.DOWN.textColor
    val neutralColor = MaterialTheme.colorScheme.onSurfaceVariant

    val verdictAccentColor by animateColorAsState(
        targetValue = when (result.verdict) {
            TradingVerdict.STRONG_BUY, TradingVerdict.BUY -> buyColor
            TradingVerdict.STRONG_SELL, TradingVerdict.SELL -> sellColor
            TradingVerdict.NEUTRAL -> neutralColor
        },
        animationSpec = tween(durationMillis = 220),
        label = "confluenceVerdictColor"
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp)
            .testTag("analysis_confluence_section"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        val pillarsText = stringResource(
            R.string.analysis_confluence_active_pillars,
            result.activePillarCount,
            result.pillars.size
        )
        val trailingLabel = if (!timeframeLabel.isNullOrBlank()) {
            "$timeframeLabel · $pillarsText"
        } else {
            pillarsText
        }
        AnalysisSectionHeader(
            title = stringResource(R.string.analysis_confluence_title),
            helpTopic = AnalysisHelpTopic.CONFLUENCE_SIGNAL,
            onHelpClick = onHelpClick,
            iconRes = R.drawable.ic_show_chart_24dp,
            trailing = {
                Text(
                    text = trailingLabel,
                    style = MaterialTheme.typography.labelSmall.merge(
                        TextStyle(fontFeatureSettings = "tnum")
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("confluence_active_pillars_label")
                )
            }
        )

        if (result.isLoadingInitial) {
            TradingConfluenceSkeleton()
        } else {
            VerdictSummaryRow(
                result = result,
                verdictColor = verdictAccentColor
            )

            ConfluenceScoreHistoryChart(
                currentScore = result.score,
                scoreHistory = scoreHistory,
                buyColor = buyColor,
                sellColor = sellColor,
                markerColor = verdictAccentColor
            )

            ConfluenceTimelineCard(
                events = timelineEvents,
                buyColor = buyColor,
                sellColor = sellColor,
                priceFormatter = priceFormatter,
                fxRate = fxRate,
                vsCurrency = vsCurrency
            )
        }
    }
}

@Composable
internal fun VerdictSummaryRow(
    result: TradingConfluenceResult,
    verdictColor: Color
) {
    val verdictLabel = when (result.verdict) {
        TradingVerdict.STRONG_BUY -> stringResource(R.string.analysis_confluence_verdict_strong_buy)
        TradingVerdict.BUY -> stringResource(R.string.analysis_confluence_verdict_buy)
        TradingVerdict.NEUTRAL -> stringResource(R.string.analysis_confluence_verdict_neutral)
        TradingVerdict.SELL -> stringResource(R.string.analysis_confluence_verdict_sell)
        TradingVerdict.STRONG_SELL -> stringResource(R.string.analysis_confluence_verdict_strong_sell)
    }
    val pillBackground = when (result.verdict) {
        TradingVerdict.STRONG_BUY, TradingVerdict.BUY -> MaterialTheme.colorScheme.secondaryContainer
        TradingVerdict.STRONG_SELL, TradingVerdict.SELL -> MaterialTheme.colorScheme.error.copy(alpha = 0.14f)
        TradingVerdict.NEUTRAL -> MaterialTheme.colorScheme.tertiary
    }
    val pillTextColor = when (result.verdict) {
        TradingVerdict.STRONG_BUY, TradingVerdict.BUY -> MaterialTheme.colorScheme.onSecondaryContainer
        TradingVerdict.STRONG_SELL, TradingVerdict.SELL -> TrendColor.DOWN.textColor
        TradingVerdict.NEUTRAL -> MaterialTheme.colorScheme.surface
    }
    val signedScore = if (result.score > 0) "+${result.score}" else result.score.toString()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("confluence_verdict_row"),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(pillBackground)
                    .padding(horizontal = 10.dp, vertical = 5.dp)
                    .testTag("confluence_verdict_badge")
            ) {
                Text(
                    text = verdictLabel,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = pillTextColor
                )
            }
            Text(
                text = stringResource(
                    R.string.analysis_confluence_agreement_label,
                    result.agreementPercent
                ),
                style = MaterialTheme.typography.labelSmall.merge(
                    TextStyle(fontFeatureSettings = "tnum")
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("confluence_agreement_text")
            )
        }

        Text(
            text = signedScore,
            style = MaterialTheme.typography.headlineSmall.asMoneyStyle(),
            fontWeight = FontWeight.ExtraBold,
            color = verdictColor,
            modifier = Modifier.testTag("confluence_net_score")
        )
    }
}

@Composable
private fun ConfluenceScoreHistoryChart(
    currentScore: Int,
    scoreHistory: List<ConfluenceScorePoint>,
    buyColor: Color,
    sellColor: Color,
    markerColor: Color
) {
    val animatedLatestScoreState = animateFloatAsState(
        targetValue = currentScore.coerceIn(-100, 100).toFloat(),
        animationSpec = tween(durationMillis = 240),
        label = "confluenceLatestScoreY"
    )
    val pulseTransition = rememberInfiniteTransition(label = "confluenceLatestPointPulse")
    val pulseProgressState = pulseTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "confluencePulseRipple"
    )
    val pulseCoreAlphaState = pulseTransition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "confluencePulseCore"
    )
    val zeroLineColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
    val surfaceBackgroundColor = MaterialTheme.colorScheme.background
    val locale = defaultContentLocale()
    val timeFormatter = remember(locale) {
        DateTimeFormatter.ofPattern("HH:mm:ss", locale)
    }
    val prefixScores = remember(scoreHistory) {
        if (scoreHistory.size >= 2) {
            FloatArray(scoreHistory.size - 1) { idx ->
                scoreHistory[idx].score.coerceIn(-100, 100).toFloat()
            }
        } else {
            FloatArray(0)
        }
    }
    val startLabel = remember(scoreHistory.firstOrNull()?.timestampMillis, scoreHistory.size, timeFormatter) {
        val firstTs = scoreHistory.firstOrNull()?.timestampMillis
        if (firstTs != null && scoreHistory.size >= 2) {
            Instant.ofEpochMilli(firstTs)
                .atZone(ZoneId.systemDefault())
                .format(timeFormatter)
        } else {
            null
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .testTag("confluence_score_history_chart_container"),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(106.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Spacer(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .testTag("confluence_score_history_chart")
                    .drawWithCache {
                        val leftPad = 5.dp.toPx()
                        val topPad = 10.dp.toPx()
                        val bottomPad = 10.dp.toPx()
                        val rightPad = 10.dp.toPx()
                        val usableHeight = (size.height - topPad - bottomPad).coerceAtLeast(1f)
                        val usableWidth = (size.width - leftPad - rightPad).coerceAtLeast(1f)
                        val plotEndX = leftPad + usableWidth

                        fun yForScore(score: Float): Float {
                            val norm = ((score.coerceIn(-100f, 100f) + 100f) / 200f)
                            return topPad + usableHeight * (1f - norm)
                        }

                        val zeroY = yForScore(0f)
                        val strongBuyY = yForScore(55f)
                        val strongSellY = yForScore(-55f)
                        val fineDash = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))
                        val zeroDash = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))
                        val fineStrokePx = 0.9.dp.toPx()
                        val zeroStrokePx = 1.dp.toPx()
                        val strokeWidthPx = 2.dp.toPx()
                        val eventDotRadiusPx = 3.5.dp.toPx()
                        val eventDotStrokePx = 2.dp.toPx()
                        val haloMinRadius = 3.5.dp.toPx()
                        val haloMaxRadius = 9.5.dp.toPx()
                        val endpointBorderRadius = 4.2.dp.toPx()
                        val endpointCoreRadius = 3.0.dp.toPx()
                        val buyZoneColor = buyColor.copy(alpha = 0.06f)
                        val sellZoneColor = sellColor.copy(alpha = 0.06f)
                        val buyDashColor = buyColor.copy(alpha = 0.30f)
                        val sellDashColor = sellColor.copy(alpha = 0.30f)
                        val buyZoneHeight = (strongBuyY - topPad).coerceAtLeast(0f)
                        val sellZoneHeight = (topPad + usableHeight - strongSellY).coerceAtLeast(0f)

                        val count = if (scoreHistory.size >= 2) prefixScores.size + 1 else 2
                        val firstTs = scoreHistory.firstOrNull()?.timestampMillis
                        val lastTs = scoreHistory.lastOrNull()?.timestampMillis
                        val hasTimeSpan = scoreHistory.size >= 2 &&
                            firstTs != null &&
                            lastTs != null &&
                            lastTs > firstTs
                        val timeSpan = if (hasTimeSpan) (lastTs!! - firstTs!!).toFloat() else 1f
                        fun xForIndex(index: Int): Float {
                            return if (hasTimeSpan && index in scoreHistory.indices) {
                                val fraction = ((scoreHistory[index].timestampMillis - firstTs!!) / timeSpan)
                                    .coerceIn(0f, 1f)
                                leftPad + fraction * usableWidth
                            } else if (count > 1) {
                                leftPad + index * (usableWidth / (count - 1).toFloat())
                            } else {
                                leftPad + usableWidth
                            }
                        }

                        onDrawBehind {
                            val animatedLatestScore = animatedLatestScoreState.value
                            val pulseProgress = pulseProgressState.value
                            val pulseCoreAlpha = pulseCoreAlphaState.value

                            // Subtle Strong Buy (+55..+100) and Strong Sell (-55..-100) reference zones
                            drawRect(
                                color = buyZoneColor,
                                topLeft = Offset(leftPad, topPad),
                                size = Size(usableWidth, buyZoneHeight)
                            )
                            drawRect(
                                color = sellZoneColor,
                                topLeft = Offset(leftPad, strongSellY),
                                size = Size(usableWidth, sellZoneHeight)
                            )

                            drawLine(
                                color = buyDashColor,
                                start = Offset(leftPad, strongBuyY),
                                end = Offset(plotEndX, strongBuyY),
                                strokeWidth = fineStrokePx,
                                pathEffect = fineDash
                            )
                            drawLine(
                                color = sellDashColor,
                                start = Offset(leftPad, strongSellY),
                                end = Offset(plotEndX, strongSellY),
                                strokeWidth = fineStrokePx,
                                pathEffect = fineDash
                            )

                            // Centerline at 0
                            drawLine(
                                color = zeroLineColor,
                                start = Offset(leftPad, zeroY),
                                end = Offset(plotEndX, zeroY),
                                strokeWidth = zeroStrokePx,
                                pathEffect = zeroDash
                            )

                            fun scoreAt(index: Int): Float {
                                return if (scoreHistory.size >= 2) {
                                    if (index < prefixScores.size) prefixScores[index] else animatedLatestScore
                                } else {
                                    animatedLatestScore
                                }
                            }

                            // Draw bipolar segments split cleanly at zero crossings
                            for (i in 0 until count - 1) {
                                val s1 = scoreAt(i)
                                val s2 = scoreAt(i + 1)
                                val x1 = xForIndex(i)
                                val x2 = xForIndex(i + 1)
                                val y1 = yForScore(s1)
                                val y2 = yForScore(s2)

                                val crossesZero = (s1 > 0f && s2 < 0f) || (s1 < 0f && s2 > 0f)
                                if (crossesZero) {
                                    val t = (s1 / (s1 - s2)).coerceIn(0f, 1f)
                                    val crossX = x1 + (x2 - x1) * t
                                    drawBipolarSegment(
                                        xStart = x1,
                                        yStart = y1,
                                        xEnd = crossX,
                                        yEnd = zeroY,
                                        zeroY = zeroY,
                                        isBullish = s1 >= 0f,
                                        buyColor = buyColor,
                                        sellColor = sellColor,
                                        strokeWidthPx = strokeWidthPx
                                    )
                                    drawBipolarSegment(
                                        xStart = crossX,
                                        yStart = zeroY,
                                        xEnd = x2,
                                        yEnd = y2,
                                        zeroY = zeroY,
                                        isBullish = s2 >= 0f,
                                        buyColor = buyColor,
                                        sellColor = sellColor,
                                        strokeWidthPx = strokeWidthPx
                                    )
                                } else {
                                    val isBullish = if (s1 == 0f && s2 == 0f) {
                                        currentScore >= 0
                                    } else {
                                        (s1 + s2) >= 0f
                                    }
                                    drawBipolarSegment(
                                        xStart = x1,
                                        yStart = y1,
                                        xEnd = x2,
                                        yEnd = y2,
                                        zeroY = zeroY,
                                        isBullish = isBullish,
                                        buyColor = buyColor,
                                        sellColor = sellColor,
                                        strokeWidthPx = strokeWidthPx
                                    )
                                }
                            }

                            // Standardized hollow-ring event markers matching LineChartCompose & BarChartCompose
                            if (scoreHistory.size >= 2) {
                                scoreHistory.forEachIndexed { idx, point ->
                                    if (idx < count - 1 && point.isKeyEvent) {
                                        val px = xForIndex(idx)
                                        val py = yForScore(point.score.coerceIn(-100, 100).toFloat())
                                        val ptColor = when (point.verdict) {
                                            TradingVerdict.STRONG_BUY, TradingVerdict.BUY -> buyColor
                                            TradingVerdict.STRONG_SELL, TradingVerdict.SELL -> sellColor
                                            TradingVerdict.NEUTRAL -> zeroLineColor
                                        }
                                        drawCircle(
                                            color = surfaceBackgroundColor,
                                            radius = eventDotRadiusPx,
                                            center = Offset(px, py),
                                            style = Fill
                                        )
                                        drawCircle(
                                            color = ptColor,
                                            radius = eventDotRadiusPx,
                                            center = Offset(px, py),
                                            style = Stroke(width = eventDotStrokePx)
                                        )
                                    }
                                }
                            }

                            // Standardized live pulsing endpoint matching LineChartCompose & BarChartCompose
                            val lastX = plotEndX
                            val lastY = yForScore(animatedLatestScore)
                            val currentHaloRadius = haloMinRadius + (haloMaxRadius - haloMinRadius) * pulseProgress
                            val currentHaloAlpha = (1f - pulseProgress) * 0.36f
                            drawCircle(
                                color = markerColor.copy(alpha = currentHaloAlpha),
                                radius = currentHaloRadius,
                                center = Offset(lastX, lastY),
                                style = Fill
                            )
                            drawCircle(
                                color = surfaceBackgroundColor,
                                radius = endpointBorderRadius,
                                center = Offset(lastX, lastY),
                                style = Fill
                            )
                            drawCircle(
                                color = markerColor.copy(alpha = pulseCoreAlpha),
                                radius = endpointCoreRadius,
                                center = Offset(lastX, lastY),
                                style = Fill
                            )
                        }
                    }
            )

            // Compact vertical scale labels (+100 / +55 / 0 / -55 / -100)
            Column(
                modifier = Modifier
                    .width(28.dp)
                    .fillMaxHeight()
                    .padding(vertical = 2.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End
            ) {
                ScaleAxisLabel("+100", buyColor.copy(alpha = 0.85f))
                ScaleAxisLabel("+55", buyColor.copy(alpha = 0.65f))
                ScaleAxisLabel("0", MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f))
                ScaleAxisLabel("-55", sellColor.copy(alpha = 0.65f))
                ScaleAxisLabel("-100", sellColor.copy(alpha = 0.85f))
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = 34.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = startLabel ?: stringResource(R.string.analysis_confluence_chart_history_start),
                style = MaterialTheme.typography.labelSmall.merge(TextStyle(fontFeatureSettings = "tnum")),
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
            )
            Text(
                text = stringResource(R.string.analysis_confluence_chart_now),
                style = MaterialTheme.typography.labelSmall,
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
            )
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawBipolarSegment(
    xStart: Float,
    yStart: Float,
    xEnd: Float,
    yEnd: Float,
    zeroY: Float,
    isBullish: Boolean,
    buyColor: Color,
    sellColor: Color,
    strokeWidthPx: Float
) {
    val segColor = if (isBullish) buyColor else sellColor
    val areaPath = Path().apply {
        moveTo(xStart, zeroY)
        lineTo(xStart, yStart)
        lineTo(xEnd, yEnd)
        lineTo(xEnd, zeroY)
        close()
    }
    val topY = minOf(yStart, yEnd, zeroY)
    val bottomY = maxOf(yStart, yEnd, zeroY)
    val brush = if (isBullish) {
        Brush.verticalGradient(
            colors = listOf(segColor.copy(alpha = 0.24f), segColor.copy(alpha = 0.02f)),
            startY = topY,
            endY = zeroY.coerceAtLeast(topY + 1f)
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(segColor.copy(alpha = 0.02f), segColor.copy(alpha = 0.24f)),
            startY = zeroY,
            endY = bottomY.coerceAtLeast(zeroY + 1f)
        )
    }
    drawPath(path = areaPath, brush = brush)
    drawLine(
        color = segColor,
        start = Offset(xStart, yStart),
        end = Offset(xEnd, yEnd),
        strokeWidth = strokeWidthPx,
        cap = StrokeCap.Round
    )
}

@Composable
private fun ScaleAxisLabel(
    text: String,
    color: Color
) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall.merge(TextStyle(fontFeatureSettings = "tnum")),
        fontSize = 9.5.sp,
        lineHeight = 11.sp,
        color = color,
        textAlign = TextAlign.End,
        maxLines = 1
    )
}

@Composable
private fun TradingConfluenceSkeleton() {
    val shimmerBrush = ShimmerEffect()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("confluence_skeleton"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(
                    modifier = Modifier
                        .size(width = 116.dp, height = 28.dp)
                        .clip(CircleShape)
                        .background(shimmerBrush)
                )
                Box(
                    modifier = Modifier
                        .size(width = 104.dp, height = 12.dp)
                        .clip(CircleShape)
                        .background(shimmerBrush)
                )
            }
            Box(
                modifier = Modifier
                    .size(width = 52.dp, height = 30.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(shimmerBrush)
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(106.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(shimmerBrush)
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .size(width = 48.dp, height = 10.dp)
                    .clip(CircleShape)
                    .background(shimmerBrush)
            )
            Box(
                modifier = Modifier
                    .size(width = 82.dp, height = 10.dp)
                    .clip(CircleShape)
                    .background(shimmerBrush)
            )
            Box(
                modifier = Modifier
                    .size(width = 42.dp, height = 10.dp)
                    .clip(CircleShape)
                    .background(shimmerBrush)
            )
        }
    }
}
