package br.com.terras.app.portfolio.presentation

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
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.terras.app.common.defaultContentLocale
import br.com.terras.app.common.formatMoney
import br.com.terras.app.common.formatShortMoney
import br.com.terras.app.common.localeForVsCurrency
import br.com.terras.app.cryptotrend.core.dsm.R
import br.com.terras.app.dsm.ui.component.SegmentedControl
import br.com.terras.app.dsm.ui.component.ShimmerEffect
import br.com.terras.app.dsm.ui.component.TrendColor
import br.com.terras.app.dsm.ui.theme.LocalActiveQuoteCurrency
import br.com.terras.app.dsm.ui.theme.asMoneyStyle
import br.com.terras.app.portfolio.domain.model.PortfolioEvolutionPeriod
import br.com.terras.app.portfolio.domain.model.PortfolioEvolutionPointVO
import br.com.terras.app.portfolio.domain.model.PortfolioEvolutionState
import br.com.terras.app.portfolio.domain.model.PortfolioEvolutionVO
import br.com.terras.app.portfolio.domain.model.PortfolioPeriodMoverVO
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private const val EVOLUTION_PRIVACY_MASK = "••••••"

@Composable
fun PortfolioEvolutionSection(
    evolutionState: PortfolioEvolutionState,
    selectedPeriod: PortfolioEvolutionPeriod,
    isPrivacyMode: Boolean,
    onSelectPeriod: (PortfolioEvolutionPeriod) -> Unit,
    onRetry: () -> Unit,
    onCoinClick: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 14.dp)
            .testTag("portfolio_evolution_section"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.portfolio_evolution_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.surface
            )

            if (evolutionState is PortfolioEvolutionState.Ready) {
                val chart = evolutionState.chart
                val changeColor = when (chart.trend) {
                    TrendColor.FLAT -> MaterialTheme.colorScheme.onSurfaceVariant
                    else -> chart.trend.textColor
                }
                val displayText = if (isPrivacyMode) {
                    "$EVOLUTION_PRIVACY_MASK (${chart.periodChangePercentageFormatted})"
                } else {
                    "${chart.periodChangeValueFormatted} (${chart.periodChangePercentageFormatted})"
                }
                Text(
                    text = displayText,
                    style = MaterialTheme.typography.labelMedium.asMoneyStyle(),
                    fontWeight = FontWeight.SemiBold,
                    color = changeColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("portfolio_evolution_period_delta")
                )
            }
        }

        val periods = PortfolioEvolutionPeriod.entries
        val allPeriodLabel = stringResource(R.string.portfolio_evolution_period_all)
        val periodLabels = remember(allPeriodLabel) {
            periods.map { period ->
                if (period.labelRes != null) allPeriodLabel else period.label
            }
        }
        SegmentedControl(
            items = periodLabels,
            defaultSelectedItemIndex = periods.indexOf(selectedPeriod).coerceAtLeast(0),
            equalWidth = true,
            itemHeight = 32.dp,
            itemSpacing = 6.dp,
            chipHorizontalPadding = 4.dp,
            chipVerticalPadding = 4.dp,
            textStyle = MaterialTheme.typography.labelSmall,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("portfolio_evolution_periods")
        ) { idx ->
            onSelectPeriod(periods[idx])
        }

        when (evolutionState) {
            is PortfolioEvolutionState.Loading -> {
                PortfolioEvolutionSkeleton()
            }
            is PortfolioEvolutionState.Error -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 28.dp)
                        .testTag("portfolio_evolution_error"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.portfolio_evolution_error),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TextButton(onClick = onRetry) {
                        Text(
                            text = stringResource(R.string.action_retry),
                            color = MaterialTheme.colorScheme.scrim,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
            is PortfolioEvolutionState.Ready -> {
                PortfolioEvolutionChartContent(
                    chart = evolutionState.chart,
                    isPrivacyMode = isPrivacyMode
                )
                PortfolioEvolutionMetricsRow(
                    chart = evolutionState.chart,
                    isPrivacyMode = isPrivacyMode
                )
                PortfolioEvolutionMoversSection(
                    chart = evolutionState.chart,
                    isPrivacyMode = isPrivacyMode,
                    onCoinClick = onCoinClick
                )
            }
        }
    }
}

@Composable
private fun PortfolioEvolutionSkeleton() {
    val shimmer = ShimmerEffect()
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("portfolio_evolution_loading"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Legend bar placeholder
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(width = 76.dp, height = 12.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(shimmer)
            )
            Box(
                modifier = Modifier
                    .size(width = 120.dp, height = 12.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(shimmer)
            )
        }

        // Evolution curve skeleton (192dp matching live chart)
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(192.dp)
        ) {
            val w = size.width
            val h = size.height
            val dashEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
            listOf(0.15f, 0.5f, 0.85f).forEach { ratio ->
                drawLine(
                    color = gridColor,
                    start = Offset(0f, h * ratio),
                    end = Offset(w, h * ratio),
                    strokeWidth = 0.8.dp.toPx(),
                    pathEffect = dashEffect
                )
            }
            val curve = Path().apply {
                moveTo(0f, h * 0.72f)
                cubicTo(w * 0.2f, h * 0.52f, w * 0.35f, h * 0.64f, w * 0.52f, h * 0.42f)
                cubicTo(w * 0.7f, h * 0.22f, w * 0.85f, h * 0.38f, w, h * 0.28f)
            }
            drawPath(
                path = curve,
                brush = shimmer,
                style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round)
            )
        }

        // X-axis labels
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            repeat(3) {
                Box(
                    modifier = Modifier
                        .size(width = 40.dp, height = 10.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(shimmer)
                )
            }
        }

        // PortfolioEvolutionMetricsRow skeleton
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp)
        ) {
            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                listOf(Alignment.Start, Alignment.Start, Alignment.End).forEach { align ->
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = align,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 56.dp, height = 10.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(shimmer)
                        )
                        Box(
                            modifier = Modifier
                                .size(width = 76.dp, height = 14.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(shimmer)
                        )
                    }
                }
            }
            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
        }

        // Movers section header + tabs + rows skeleton
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 128.dp, height = 15.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(shimmer)
                )
                Box(
                    modifier = Modifier
                        .size(width = 36.dp, height = 18.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(shimmer)
                )
            }

            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    repeat(2) { index ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(width = 86.dp, height = 14.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(shimmer)
                            )
                            if (index == 0) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .fillMaxWidth(0.76f)
                                        .height(3.dp)
                                        .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                                        .background(shimmer)
                                )
                            }
                        }
                    }
                }
                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
            }

            repeat(3) { index ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(shimmer)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Box(
                                modifier = Modifier
                                    .size(width = 48.dp, height = 13.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(shimmer)
                            )
                            Box(
                                modifier = Modifier
                                    .size(width = 82.dp, height = 10.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(shimmer)
                            )
                        }
                    }
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 72.dp, height = 13.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(shimmer)
                        )
                        Box(
                            modifier = Modifier
                                .size(width = 50.dp, height = 16.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(shimmer)
                        )
                    }
                }
                if (index != 2) {
                    HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
    }
}


@Composable
private fun PortfolioEvolutionChartContent(
    chart: PortfolioEvolutionVO,
    isPrivacyMode: Boolean
) {
    val points = chart.points
    if (points.size < 2) return

    val scrubbedIndexState = remember(chart.period, points.size) { mutableStateOf<Int?>(null) }

    val lineColor = when (chart.trend) {
        TrendColor.DOWN -> TrendColor.DOWN.textColor
        else -> MaterialTheme.colorScheme.scrim
    }
    val investedLineColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val pointSurfaceColor = MaterialTheme.colorScheme.background
    val chartCd = stringResource(R.string.portfolio_evolution_chart_cd)

    val minRaw = remember(points) {
        points.minOf { min(it.portfolioValue, it.investedCapital) }
    }
    val maxRaw = remember(points) {
        points.maxOf { max(it.portfolioValue, it.investedCapital) }
    }
    val activeQuoteCurrency = LocalActiveQuoteCurrency.current
    val contentLocale = defaultContentLocale()
    val moneyLocale = remember(activeQuoteCurrency, contentLocale) {
        localeForVsCurrency(activeQuoteCurrency.lowercase(Locale.US), contentLocale)
    }
    val maxFormatted = remember(maxRaw, moneyLocale) { maxRaw.formatShortMoney(moneyLocale) }
    val minFormatted = remember(minRaw, moneyLocale) { minRaw.formatShortMoney(moneyLocale) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        EvolutionChartHeaderSlot(
            points = points,
            scrubbedIndexState = scrubbedIndexState,
            equityColor = lineColor,
            investedColor = investedLineColor,
            investedFormatted = if (isPrivacyMode) EVOLUTION_PRIVACY_MASK else chart.investedCapitalFormatted,
            isPrivacyMode = isPrivacyMode
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(192.dp)
                .semantics { contentDescription = chartCd }
                .pointerInput(points) {
                    detectTapGestures(
                        onPress = { offset ->
                            val idx = ((offset.x / size.width.coerceAtLeast(1)) * (points.size - 1))
                                .roundToInt()
                                .coerceIn(0, points.lastIndex)
                            scrubbedIndexState.value = idx
                            tryAwaitRelease()
                            scrubbedIndexState.value = null
                        }
                    )
                }
                .pointerInput(points) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            val idx = ((offset.x / size.width.coerceAtLeast(1)) * (points.size - 1))
                                .roundToInt()
                                .coerceIn(0, points.lastIndex)
                            scrubbedIndexState.value = idx
                        },
                        onHorizontalDrag = { change, _ ->
                            val idx = ((change.position.x / size.width.coerceAtLeast(1)) * (points.size - 1))
                                .roundToInt()
                                .coerceIn(0, points.lastIndex)
                            scrubbedIndexState.value = idx
                        },
                        onDragEnd = { scrubbedIndexState.value = null },
                        onDragCancel = { scrubbedIndexState.value = null }
                    )
                }
                .testTag("portfolio_evolution_canvas")
        ) {
            // Static chart curves, gradient fill, and grid lines cached per size & dataset so scrub drags
            // allocate zero Paths/Brushes/PathEffects and only redraw the lightweight focus overlay.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithCache {
                        val topPad = 10.dp.toPx()
                        val bottomPad = 10.dp.toPx()
                        val usableHeight = (size.height - topPad - bottomPad).coerceAtLeast(1f)
                        val range = (maxRaw - minRaw).let { diff ->
                            if (diff < 1e-6) max(maxRaw * 0.1, 1.0) else diff
                        }
                        val paddedMin = (minRaw - range * 0.06).coerceAtLeast(0.0)
                        val paddedMax = maxRaw + range * 0.08
                        val paddedRange = (paddedMax - paddedMin).coerceAtLeast(1.0)

                        fun valueToY(value: Double): Float {
                            val ratio = ((value - paddedMin) / paddedRange).toFloat().coerceIn(0f, 1f)
                            return topPad + usableHeight * (1f - ratio)
                        }

                        fun indexToX(idx: Int): Float =
                            (idx.toFloat() / points.lastIndex.toFloat()) * size.width

                        val dashGrid = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                        val investedStroke = Stroke(
                            width = 1.4.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f),
                            cap = StrokeCap.Round
                        )
                        val equityStroke = Stroke(
                            width = 2.2.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                        val gridStrokeWidth = 0.8.dp.toPx()
                        val guideY0 = topPad
                        val guideY1 = topPad + usableHeight * 0.5f
                        val guideY2 = topPad + usableHeight
                        val gridLineColor = gridColor.copy(alpha = 0.55f)

                        val investedPath = Path().apply {
                            points.forEachIndexed { idx, p ->
                                val x = indexToX(idx)
                                val y = valueToY(p.investedCapital)
                                if (idx == 0) moveTo(x, y) else lineTo(x, y)
                            }
                        }

                        val equityStrokePath = Path().apply {
                            moveTo(indexToX(0), valueToY(points[0].portfolioValue))
                            for (i in 0 until points.lastIndex) {
                                val x1 = indexToX(i)
                                val y1 = valueToY(points[i].portfolioValue)
                                val x2 = indexToX(i + 1)
                                val y2 = valueToY(points[i + 1].portfolioValue)
                                val midX = (x1 + x2) / 2f
                                cubicTo(midX, y1, midX, y2, x2, y2)
                            }
                        }

                        val fillPath = android.graphics.Path(equityStrokePath.asAndroidPath())
                            .asComposePath()
                            .apply {
                                lineTo(size.width, size.height)
                                lineTo(0f, size.height)
                                close()
                            }

                        val fillBrush = Brush.verticalGradient(
                            colors = listOf(
                                lineColor.copy(alpha = 0.24f),
                                lineColor.copy(alpha = 0.02f),
                                Color.Transparent
                            ),
                            startY = topPad,
                            endY = size.height
                        )

                        val crosshairDash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                        val crosshairColor = lineColor.copy(alpha = 0.55f)
                        val crosshairWidth = 1.2.dp.toPx()
                        val scrubOuterRadius = 5.5.dp.toPx()
                        val restOuterRadius = 4.dp.toPx()
                        val scrubInnerRadius = 3.8.dp.toPx()
                        val restInnerRadius = 2.6.dp.toPx()

                        onDrawBehind {
                            drawLine(
                                color = gridLineColor,
                                start = Offset(0f, guideY0),
                                end = Offset(size.width, guideY0),
                                strokeWidth = gridStrokeWidth,
                                pathEffect = dashGrid
                            )
                            drawLine(
                                color = gridLineColor,
                                start = Offset(0f, guideY1),
                                end = Offset(size.width, guideY1),
                                strokeWidth = gridStrokeWidth,
                                pathEffect = dashGrid
                            )
                            drawLine(
                                color = gridLineColor,
                                start = Offset(0f, guideY2),
                                end = Offset(size.width, guideY2),
                                strokeWidth = gridStrokeWidth,
                                pathEffect = dashGrid
                            )

                            drawPath(
                                path = investedPath,
                                color = investedLineColor,
                                style = investedStroke
                            )
                            drawPath(
                                path = fillPath,
                                brush = fillBrush
                            )
                            drawPath(
                                path = equityStrokePath,
                                color = lineColor,
                                style = equityStroke
                            )

                            val currentScrubIdx = scrubbedIndexState.value
                            val focusIdx = currentScrubIdx ?: points.lastIndex
                            val focusPoint = points[focusIdx]
                            val focusX = indexToX(focusIdx)
                            val focusY = valueToY(focusPoint.portfolioValue)
                            val focusCenter = Offset(focusX, focusY)

                            if (currentScrubIdx != null) {
                                drawLine(
                                    color = crosshairColor,
                                    start = Offset(focusX, 0f),
                                    end = Offset(focusX, size.height),
                                    strokeWidth = crosshairWidth,
                                    pathEffect = crosshairDash
                                )
                            }

                            drawCircle(
                                color = pointSurfaceColor,
                                radius = if (currentScrubIdx != null) scrubOuterRadius else restOuterRadius,
                                center = focusCenter,
                                style = Fill
                            )
                            drawCircle(
                                color = lineColor,
                                radius = if (currentScrubIdx != null) scrubInnerRadius else restInnerRadius,
                                center = focusCenter,
                                style = Fill
                            )
                        }
                    }
            )

            if (!isPrivacyMode) {
                Column(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 2.dp),
                    horizontalAlignment = Alignment.End
                ) {
                    Text(
                        text = maxFormatted,
                        style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                    )
                }
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(bottom = 2.dp),
                    horizontalAlignment = Alignment.End
                ) {
                    Text(
                        text = minFormatted,
                        style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                    )
                }
            }
        }

        // X-axis reference timestamps
        val midPoint = points[points.size / 2]
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = points.first().axisLabel,
                style = MaterialTheme.typography.labelSmall,
                fontSize = 10.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = midPoint.axisLabel,
                style = MaterialTheme.typography.labelSmall,
                fontSize = 10.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = points.last().axisLabel,
                style = MaterialTheme.typography.labelSmall,
                fontSize = 10.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun EvolutionChartHeaderSlot(
    points: List<PortfolioEvolutionPointVO>,
    scrubbedIndexState: State<Int?>,
    equityColor: Color,
    investedColor: Color,
    investedFormatted: String,
    isPrivacyMode: Boolean
) {
    val activePoint = scrubbedIndexState.value?.let { points.getOrNull(it) }
    if (activePoint != null) {
        EvolutionScrubBar(
            point = activePoint,
            equityColor = equityColor,
            isPrivacyMode = isPrivacyMode
        )
    } else {
        EvolutionLegendBar(
            equityColor = equityColor,
            investedColor = investedColor,
            investedFormatted = investedFormatted
        )
    }
}

@Composable
private fun EvolutionLegendBar(
    equityColor: Color,
    investedColor: Color,
    investedFormatted: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(14.dp)
                        .height(2.5.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(equityColor)
                )
                Text(
                    text = stringResource(R.string.portfolio_evolution_equity),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.surface,
                    fontWeight = FontWeight.Medium
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Canvas(modifier = Modifier.size(width = 14.dp, height = 3.dp)) {
                    drawLine(
                        color = investedColor,
                        start = Offset(0f, size.height / 2f),
                        end = Offset(size.width, size.height / 2f),
                        strokeWidth = 2.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 4f), 0f)
                    )
                }
                Text(
                    text = "${stringResource(R.string.portfolio_evolution_invested)}: $investedFormatted",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun EvolutionScrubBar(
    point: PortfolioEvolutionPointVO,
    equityColor: Color,
    isPrivacyMode: Boolean
) {
    val activeQuoteCurrency = LocalActiveQuoteCurrency.current
    val moneyLocale = localeForVsCurrency(activeQuoteCurrency.lowercase(Locale.US), defaultContentLocale())
    val equityText = if (isPrivacyMode) EVOLUTION_PRIVACY_MASK else point.portfolioValue.formatMoney(moneyLocale)
    val investedText = if (isPrivacyMode) EVOLUTION_PRIVACY_MASK else point.investedCapital.formatMoney(moneyLocale)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("portfolio_evolution_scrub_readout"),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = point.fullDateLabel,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(modifier = Modifier.width(8.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = equityText,
                style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
                color = equityColor,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
            Text(
                text = "• ${stringResource(R.string.portfolio_evolution_invested)}: $investedText",
                style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun PortfolioEvolutionMetricsRow(
    chart: PortfolioEvolutionVO,
    isPrivacyMode: Boolean
) {
    val resultColor = when (chart.trend) {
        TrendColor.FLAT -> MaterialTheme.colorScheme.surface
        else -> chart.trend.textColor
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp)
            .testTag("portfolio_evolution_metrics_row")
    ) {
        HorizontalDivider(
            thickness = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            EvolutionMetricColumn(
                label = stringResource(R.string.portfolio_evolution_equity),
                value = if (isPrivacyMode) EVOLUTION_PRIVACY_MASK else chart.currentValueFormatted,
                valueColor = MaterialTheme.colorScheme.surface,
                modifier = Modifier.weight(1f)
            )
            EvolutionMetricColumn(
                label = stringResource(R.string.portfolio_evolution_invested),
                value = if (isPrivacyMode) EVOLUTION_PRIVACY_MASK else chart.investedCapitalFormatted,
                valueColor = MaterialTheme.colorScheme.surface,
                modifier = Modifier.weight(1f)
            )
            EvolutionMetricColumn(
                label = stringResource(R.string.portfolio_evolution_result),
                value = if (isPrivacyMode) {
                    "$EVOLUTION_PRIVACY_MASK (${chart.periodChangePercentageFormatted})"
                } else {
                    chart.periodChangeValueFormatted
                },
                valueColor = resultColor,
                modifier = Modifier.weight(1f),
                alignment = Alignment.End
            )
        }
        HorizontalDivider(
            thickness = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant
        )
    }
}

@Composable
private fun EvolutionMetricColumn(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier,
    alignment: Alignment.Horizontal = Alignment.Start
) {
    Column(
        modifier = modifier,
        horizontalAlignment = alignment,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge.asMoneyStyle(),
            fontWeight = FontWeight.Bold,
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private enum class EvolutionMoversTab {
    GAINERS,
    LOSERS
}

@Composable
private fun PortfolioEvolutionMoversSection(
    chart: PortfolioEvolutionVO,
    isPrivacyMode: Boolean,
    onCoinClick: (String) -> Unit
) {
    var selectedTab by remember(chart.period, chart.topGainers.isEmpty(), chart.topLosers.isEmpty()) {
        mutableStateOf(
            if (chart.topGainers.isEmpty() && chart.topLosers.isNotEmpty()) {
                EvolutionMoversTab.LOSERS
            } else {
                EvolutionMoversTab.GAINERS
            }
        )
    }

    val periodLabel = chart.period.labelRes?.let { stringResource(it) } ?: chart.period.label
    val displayedMovers = if (selectedTab == EvolutionMoversTab.GAINERS) {
        chart.topGainers
    } else {
        chart.topLosers
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .testTag("portfolio_evolution_movers_section"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.portfolio_evolution_movers_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.surface
            )
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = MaterialTheme.colorScheme.tertiary
            ) {
                Text(
                    text = periodLabel,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }

        val selectedTabIndex = EvolutionMoversTab.entries.indexOf(selectedTab).coerceAtLeast(0)
        TabRow(
            selectedTabIndex = selectedTabIndex,
            containerColor = MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.surface,
            indicator = { tabPositions ->
                if (selectedTabIndex < tabPositions.size) {
                    TabRowDefaults.SecondaryIndicator(
                        modifier = Modifier
                            .tabIndicatorOffset(tabPositions[selectedTabIndex])
                            .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp)),
                        height = 3.dp,
                        color = MaterialTheme.colorScheme.scrim
                    )
                }
            },
            divider = {
                HorizontalDivider(
                    thickness = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant
                )
            },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("evolution_movers_tab_bar")
        ) {
            EvolutionMoversTab.entries.forEachIndexed { index, tab ->
                val isSelected = selectedTabIndex == index
                val (label, testTag) = when (tab) {
                    EvolutionMoversTab.GAINERS -> {
                        stringResource(R.string.portfolio_evolution_top_gainers) to
                            "evolution_movers_gainers_tab"
                    }
                    EvolutionMoversTab.LOSERS -> {
                        stringResource(R.string.portfolio_evolution_top_losers) to
                            "evolution_movers_losers_tab"
                    }
                }
                Tab(
                    selected = isSelected,
                    onClick = { selectedTab = tab },
                    selectedContentColor = MaterialTheme.colorScheme.surface,
                    unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag(testTag),
                    text = {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                )
            }
        }

        if (displayedMovers.isEmpty()) {
            Text(
                text = if (selectedTab == EvolutionMoversTab.GAINERS) {
                    stringResource(R.string.portfolio_evolution_no_gainers)
                } else {
                    stringResource(R.string.portfolio_evolution_no_losers)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 20.dp)
                    .testTag("evolution_movers_empty")
            )
        } else {
            Column(modifier = Modifier.fillMaxWidth()) {
                displayedMovers.forEachIndexed { index, mover ->
                    EvolutionMoverRow(
                        mover = mover,
                        isPrivacyMode = isPrivacyMode,
                        onClick = { onCoinClick(mover.coinId) }
                    )
                    if (index != displayedMovers.lastIndex) {
                        HorizontalDivider(
                            thickness = 1.dp,
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EvolutionMoverRow(
    mover: PortfolioPeriodMoverVO,
    isPrivacyMode: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 10.dp)
            .testTag("evolution_mover_${mover.coinId}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            CoinAvatar(
                imageUrl = mover.imageUrl,
                symbol = mover.symbol,
                sizeDp = 34
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = mover.symbol,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.surface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = mover.name,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Column(
            modifier = Modifier.padding(start = 10.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = if (isPrivacyMode) EVOLUTION_PRIVACY_MASK else mover.periodPnLValueFormatted,
                style = MaterialTheme.typography.bodyMedium.asMoneyStyle(),
                fontWeight = FontWeight.Bold,
                color = mover.trend.textColor,
                maxLines = 1,
                textAlign = TextAlign.End
            )
            Surface(
                color = mover.trend.color,
                shape = RoundedCornerShape(6.dp)
            ) {
                Text(
                    text = mover.periodReturnPercentageFormatted,
                    style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
                    fontWeight = FontWeight.SemiBold,
                    color = mover.trend.onColor,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
    }
}
