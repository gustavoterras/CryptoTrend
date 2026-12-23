package br.com.terras.app.coins.detail.presentation

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import br.com.terras.app.cryptotrend.core.dsm.R
import br.com.terras.app.dsm.ui.annotation.ThemePreviews
import br.com.terras.app.dsm.ui.component.AppTabBarSkeleton
import br.com.terras.app.dsm.ui.component.ShimmerEffect
import br.com.terras.app.dsm.ui.theme.DSMTheme

internal val DETAIL_CHART_HEIGHT_BASE = 380.dp
internal val DETAIL_CHART_HEIGHT_ONE_PANE = 424.dp
internal val DETAIL_CHART_HEIGHT_TWO_PANES = 468.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun OnCoinDetailLoading(
    onBackPress: () -> Unit
) {
    val brush = ShimmerEffect()
    BackHandler(onBack = onBackPress)

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .testTag("detail_loading_skeleton"),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(brush)
                        )
                        Box(
                            modifier = Modifier
                                .width(84.dp)
                                .height(16.dp)
                                .clip(CircleShape)
                                .background(brush)
                        )
                        Box(
                            modifier = Modifier
                                .width(26.dp)
                                .height(12.dp)
                                .clip(CircleShape)
                                .background(brush)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    navigationIconContentColor = MaterialTheme.colorScheme.surface
                ),
                navigationIcon = {
                    IconButton(
                        onClick = onBackPress,
                        modifier = Modifier.testTag("loading_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back)
                        )
                    }
                },
                actions = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        repeat(4) { index ->
                            Box(
                                modifier = Modifier.size(48.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(if (index == 0) 26.dp else 22.dp)
                                        .clip(CircleShape)
                                        .background(brush)
                                )
                            }
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(
                    top = innerPadding.calculateTopPadding() + 4.dp,
                    bottom = innerPadding.calculateBottomPadding() + 20.dp
                ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                DetailHeaderStatsSkeleton(brush = brush)

                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 18.dp),
                    thickness = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant
                )

                DetailChartSkeleton(brush = brush)
            }

            DetailContentTabBarSkeleton(brush = brush)

            // Default active tab (Notícias): Insights first, then News carousel
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .clip(CircleShape)
                                .background(brush)
                        )
                        Box(
                            modifier = Modifier
                                .width(146.dp)
                                .height(16.dp)
                                .clip(CircleShape)
                                .background(brush)
                        )
                    }
                    DetailInsightsSkeleton(brush = brush)
                }

                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 18.dp),
                    thickness = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant
                )

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .clip(CircleShape)
                                .background(brush)
                        )
                        Box(
                            modifier = Modifier
                                .width(78.dp)
                                .height(16.dp)
                                .clip(CircleShape)
                                .background(brush)
                        )
                    }
                    DetailNewsSkeleton(brush = brush)
                }
            }
        }
    }
}

@Composable
private fun DetailContentTabBarSkeleton(brush: Brush) {
    AppTabBarSkeleton(
        tabLabelWidths = listOf(46.dp, 44.dp, 46.dp, 36.dp),
        tabWeights = listOf(1.05f, 1.05f, 1.02f, 0.88f),
        showIcons = true,
        selectedTabIndex = 0,
        brush = brush
    )
}

@Composable
private fun DetailHeaderStatsSkeleton(brush: Brush) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .width(164.dp)
                .height(34.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(brush)
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(86.dp)
                            .height(12.dp)
                            .clip(CircleShape)
                            .background(brush)
                    )
                    Box(
                        modifier = Modifier
                            .width(44.dp)
                            .height(12.dp)
                            .clip(CircleShape)
                            .background(brush)
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(24.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Box(
                        modifier = Modifier
                            .width(104.dp)
                            .height(11.dp)
                            .clip(CircleShape)
                            .background(brush)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                repeat(3) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .width(54.dp)
                                .height(11.dp)
                                .clip(CircleShape)
                                .background(brush)
                        )
                        Box(
                            modifier = Modifier
                                .width(68.dp)
                                .height(11.dp)
                                .clip(CircleShape)
                                .background(brush)
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun DetailChartSkeleton(
    modifier: Modifier = Modifier,
    brush: Brush = ShimmerEffect(),
    showControlsPlaceholder: Boolean = true,
    isVolumeEnabled: Boolean = false,
    isRsiEnabled: Boolean = false
) {
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
    val activeSubPanesCount = (if (isVolumeEnabled) 1 else 0) + (if (isRsiEnabled) 1 else 0)
    val chartHeight = when (activeSubPanesCount) {
        2 -> DETAIL_CHART_HEIGHT_TWO_PANES
        1 -> DETAIL_CHART_HEIGHT_ONE_PANE
        else -> DETAIL_CHART_HEIGHT_BASE
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("detail_chart_skeleton"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (showControlsPlaceholder) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
            ) {
                val primaryCount = DaysOfChart.primaryEntries.size
                val totalPeriodButtons = primaryCount + 2
                val totalButtons = totalPeriodButtons + 3
                val spacingBetweenButtons = 4.dp
                val minGroupGap = 6.dp
                val extraLiveChipWidth = 10.dp
                val totalOverhead = (spacingBetweenButtons * (totalPeriodButtons - 1)) +
                    (spacingBetweenButtons * 2) +
                    minGroupGap +
                    extraLiveChipWidth
                val buttonWidth = ((maxWidth - totalOverhead) / totalButtons)
                    .coerceIn(26.dp, 36.dp)
                val rtChipWidth = (buttonWidth + extraLiveChipWidth).coerceIn(38.dp, 50.dp)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(spacingBetweenButtons),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Standalone rectangular Live button
                        Box(
                            modifier = Modifier
                                .size(width = rtChipWidth, height = 32.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(brush)
                        )
                        // Rounded primary timeframe pills matching SegmentedControl
                        repeat(primaryCount) {
                            Box(
                                modifier = Modifier
                                    .size(width = buttonWidth, height = 32.dp)
                                    .clip(CircleShape)
                                    .background(brush)
                            )
                        }
                        // Rounded '+' secondary timeframe pill
                        Box(
                            modifier = Modifier
                                .size(width = buttonWidth, height = 32.dp)
                                .clip(CircleShape)
                                .background(brush)
                        )
                    }

                    // 3 standalone rectangular action buttons (candlestick, line, indicators)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(spacingBetweenButtons),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        repeat(3) {
                            Box(
                                modifier = Modifier
                                    .size(width = buttonWidth, height = 32.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(brush)
                            )
                        }
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(chartHeight),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(end = 56.dp, top = 16.dp, bottom = 12.dp)
                ) {
                    val w = size.width
                    val h = size.height
                    val dashEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f), 0f)
                    listOf(0.18f, 0.5f, 0.82f).forEach { ratio ->
                        val y = h * ratio
                        drawLine(
                            color = gridColor,
                            start = Offset(0f, y),
                            end = Offset(w, y),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = dashEffect
                        )
                    }

                    val curvePath = Path().apply {
                        moveTo(0f, h * 0.70f)
                        cubicTo(w * 0.16f, h * 0.42f, w * 0.24f, h * 0.62f, w * 0.38f, h * 0.45f)
                        cubicTo(w * 0.52f, h * 0.28f, w * 0.62f, h * 0.58f, w * 0.76f, h * 0.34f)
                        cubicTo(w * 0.86f, h * 0.18f, w * 0.94f, h * 0.44f, w, h * 0.30f)
                    }
                    drawPath(
                        path = curvePath,
                        brush = brush,
                        style = Stroke(
                            width = 3.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )
                }

                // Right-aligned Y-axis label skeletons matching chart Y-axis position
                Column(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(vertical = 12.dp, horizontal = 8.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.End
                ) {
                    repeat(4) { index ->
                        Box(
                            modifier = Modifier
                                .width(if (index % 2 == 0) 46.dp else 40.dp)
                                .height(10.dp)
                                .clip(CircleShape)
                                .background(brush)
                        )
                        if (index != 3) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }

            // X-axis timestamp placeholders directly below the price plot
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 8.dp, end = 56.dp, top = 4.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                repeat(4) {
                    Box(
                        modifier = Modifier
                            .width(34.dp)
                            .height(10.dp)
                            .clip(CircleShape)
                            .background(brush)
                    )
                }
            }

            // Optional Volume sub-pane skeleton below the X-axis
            if (isVolumeEnabled) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    HorizontalDivider(
                        thickness = 1.dp,
                        color = gridColor
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(start = 6.dp, end = 56.dp, top = 6.dp, bottom = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        val barRatios = listOf(
                            0.35f, 0.55f, 0.28f, 0.78f, 0.44f, 0.30f, 0.64f, 0.90f,
                            0.48f, 0.32f, 0.70f, 0.40f, 0.58f, 0.84f, 0.36f, 0.62f
                        )
                        barRatios.forEach { ratio ->
                            Box(
                                modifier = Modifier
                                    .width(5.dp)
                                    .height((36.dp * ratio).coerceAtLeast(6.dp))
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(brush)
                            )
                        }
                    }
                }
            }

            // Optional RSI sub-pane skeleton below the X-axis (with right-aligned 70/50/30 ruler placeholders)
            if (isRsiEnabled) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    HorizontalDivider(
                        thickness = 1.dp,
                        color = gridColor
                    )
                    Box(modifier = Modifier.fillMaxSize()) {
                        Canvas(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(end = 36.dp, top = 6.dp, bottom = 4.dp)
                        ) {
                            val w = size.width
                            val h = size.height
                            val dashEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
                            listOf(0.25f, 0.75f).forEach { ratio ->
                                val y = h * ratio
                                drawLine(
                                    color = gridColor,
                                    start = Offset(0f, y),
                                    end = Offset(w, y),
                                    strokeWidth = 0.8.dp.toPx(),
                                    pathEffect = dashEffect
                                )
                            }
                            val rsiPath = Path().apply {
                                moveTo(0f, h * 0.62f)
                                cubicTo(w * 0.22f, h * 0.30f, w * 0.45f, h * 0.74f, w * 0.68f, h * 0.38f)
                                cubicTo(w * 0.82f, h * 0.22f, w * 0.92f, h * 0.54f, w, h * 0.42f)
                            }
                            drawPath(
                                path = rsiPath,
                                brush = brush,
                                style = Stroke(
                                    width = 2.dp.toPx(),
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round
                                )
                            )
                        }
                        Column(
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .padding(end = 8.dp, top = 4.dp, bottom = 4.dp),
                            verticalArrangement = Arrangement.SpaceBetween,
                            horizontalAlignment = Alignment.End
                        ) {
                            repeat(2) {
                                Box(
                                    modifier = Modifier
                                        .width(16.dp)
                                        .height(8.dp)
                                        .clip(CircleShape)
                                        .background(brush)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun DetailInsightsSkeleton(
    modifier: Modifier = Modifier,
    brush: Brush = ShimmerEffect()
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("detail_insights_skeleton"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        repeat(2) { index ->
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(if (index == 0) 0.58f else 0.48f)
                        .height(14.dp)
                        .clip(CircleShape)
                        .background(brush)
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.95f)
                        .height(11.dp)
                        .clip(CircleShape)
                        .background(brush)
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.72f)
                        .height(11.dp)
                        .clip(CircleShape)
                        .background(brush)
                )
                Box(
                    modifier = Modifier
                        .width(68.dp)
                        .height(9.dp)
                        .clip(CircleShape)
                        .background(brush)
                )
            }
            if (index == 0) {
                HorizontalDivider(
                    thickness = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant
                )
            }
        }
    }
}

@Composable
internal fun DetailNewsSkeleton(
    modifier: Modifier = Modifier,
    brush: Brush = ShimmerEffect()
) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(horizontal = 18.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("detail_news_skeleton")
    ) {
        items(2) {
            Column(
                modifier = Modifier
                    .width(248.dp)
                    .height(232.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(112.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(brush)
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.92f)
                            .height(14.dp)
                            .clip(CircleShape)
                            .background(brush)
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.66f)
                            .height(14.dp)
                            .clip(CircleShape)
                            .background(brush)
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.84f)
                            .height(11.dp)
                            .clip(CircleShape)
                            .background(brush)
                    )
                }
                Box(
                    modifier = Modifier
                        .width(54.dp)
                        .height(11.dp)
                        .clip(CircleShape)
                        .background(brush)
                )
            }
        }
    }
}

@ThemePreviews
@Composable
private fun OnCoinDetailLoadingPreview() {
    DSMTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            OnCoinDetailLoading(onBackPress = {})
        }
    }
}
