package br.com.terras.app.coins.detail.presentation

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.ScrollableDefaults
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberScrollableState
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.terras.app.coins.detail.domain.ChartIndicatorOverlayData
import br.com.terras.app.coins.detail.domain.ChartLiquidityWallsOverlay
import br.com.terras.app.coins.detail.domain.ChartRsiOverlayData
import br.com.terras.app.coins.detail.domain.ChartTradeMarkerVO
import br.com.terras.app.coins.detail.domain.ChartVolumeOverlayData
import br.com.terras.app.coins.detail.domain.model.DataPoint
import br.com.terras.app.simbot.domain.SimBotChartOverlay
import br.com.terras.app.common.formatAxisMoney
import br.com.terras.app.common.formatLivePrice
import br.com.terras.app.common.formatMoney
import br.com.terras.app.cryptotrend.core.dsm.R
import br.com.terras.app.dsm.ui.annotation.ThemePreviews
import br.com.terras.app.dsm.ui.theme.DSMTheme
import br.com.terras.app.dsm.ui.theme.LocalIsDarkTheme
import br.com.terras.app.dsm.ui.theme.MoneyFontFamily
import java.util.Locale
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

private class LineMarkerPositionHolder {
    var items: List<PositionedChartTradeMarker> = emptyList()
}

@Composable
fun LineChartCompose(
    modifier: Modifier = Modifier,
    data: List<DataPoint>,
    graphColor: Color,
    showDashedLine: Boolean,
    showYLabels: Boolean = true,
    showXLabels: Boolean = true,
    showHighLowCallouts: Boolean = true,
    showLatestPointPulse: Boolean = true,
    scrollable: Boolean = true,
    pointFillColor: Color? = null,
    gridLineColor: Color? = null,
    colorScheme: ColorScheme = MaterialTheme.colorScheme,
    tradeMarkers: List<ChartTradeMarkerVO> = emptyList(),
    selectedMarkerId: Long? = null,
    onMarkerClick: ((ChartTradeMarkerVO?) -> Unit)? = null,
    indicatorOverlay: ChartIndicatorOverlayData? = null,
    vwapOverlay: ChartIndicatorOverlayData? = null,
    keltnerOverlay: ChartIndicatorOverlayData? = null,
    fibonacciOverlay: br.com.terras.app.coins.detail.domain.ChartFibonacciOverlayData? = null,
    volumeOverlay: ChartVolumeOverlayData? = null,
    rsiOverlay: ChartRsiOverlayData? = null,
    wallsOverlay: ChartLiquidityWallsOverlay? = null,
    simBotOverlay: SimBotChartOverlay? = null,
    selectedDays: Int? = null,
    coinSymbol: String? = null,
    isLive: Boolean = false,
    isLoadingOlderHistory: Boolean = false,
    hasMoreOlderHistory: Boolean = false,
    onLoadOlderHistory: (() -> Unit)? = null,
    fxRate: Double = 1.0,
    priceLocale: Locale = Locale.US,
    vsCurrency: String = "usd"
) {
    if (data.isEmpty()) {
        return
    }

    val isDark = LocalIsDarkTheme.current
    val effectiveUpColor = if (isDark) Color(0xFF4BFF7A) else Color(0xFF00C853)
    val effectiveDownColor = if (isDark) Color(0xFFFF5A52) else Color(0xFFE04838)
    val effectiveGridLineColor = gridLineColor ?: if (isDark) Color(0x1FFFFFFF) else Color(0x140F172A)
    val effectivePointFillColor = pointFillColor ?: colorScheme.primary
    val markerHolder = remember { LineMarkerPositionHolder() }

    // Animação de entrada: no carregamento inicial a linha começa flat na base e sobe verticalmente formando o gráfico
    val enterAnim = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        enterAnim.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = 950,
                easing = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)
            )
        )
    }

    val transparentGraphColor = remember(key1 = graphColor) {
        graphColor.copy(alpha = 0.28f)
    }

    var displayedIndicatorOverlay by remember { mutableStateOf(indicatorOverlay) }
    if (indicatorOverlay != null) displayedIndicatorOverlay = indicatorOverlay
    val overlayRevealAnim = remember { Animatable(if (indicatorOverlay != null) 1f else 0f) }
    LaunchedEffect(
        indicatorOverlay?.indicator,
        indicatorOverlay?.lines?.map { "${it.label}:${it.colorHex}" },
        indicatorOverlay != null
    ) {
        if (indicatorOverlay != null) {
            overlayRevealAnim.snapTo(0f)
            overlayRevealAnim.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 440, easing = FastOutSlowInEasing)
            )
        } else {
            overlayRevealAnim.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing)
            )
            displayedIndicatorOverlay = null
        }
    }

    var displayedVwapOverlay by remember { mutableStateOf(vwapOverlay) }
    if (vwapOverlay != null) displayedVwapOverlay = vwapOverlay
    val vwapRevealAnim = remember { Animatable(if (vwapOverlay != null) 1f else 0f) }
    LaunchedEffect(
        vwapOverlay?.lines?.map { "${it.label}:${it.colorHex}" },
        vwapOverlay != null
    ) {
        if (vwapOverlay != null) {
            vwapRevealAnim.snapTo(0f)
            vwapRevealAnim.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 440, easing = FastOutSlowInEasing)
            )
        } else {
            vwapRevealAnim.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing)
            )
            displayedVwapOverlay = null
        }
    }

    var displayedKeltnerOverlay by remember { mutableStateOf(keltnerOverlay) }
    if (keltnerOverlay != null) displayedKeltnerOverlay = keltnerOverlay
    val keltnerRevealAnim = remember { Animatable(if (keltnerOverlay != null) 1f else 0f) }
    LaunchedEffect(
        keltnerOverlay?.lines?.map { "${it.label}:${it.colorHex}" },
        keltnerOverlay?.bandUpper != null,
        keltnerOverlay != null
    ) {
        if (keltnerOverlay != null) {
            keltnerRevealAnim.snapTo(0f)
            keltnerRevealAnim.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 440, easing = FastOutSlowInEasing)
            )
        } else {
            keltnerRevealAnim.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing)
            )
            displayedKeltnerOverlay = null
        }
    }

    var displayedFibOverlay by remember { mutableStateOf(fibonacciOverlay) }
    if (fibonacciOverlay != null) displayedFibOverlay = fibonacciOverlay
    val fibRevealAnim = remember { Animatable(if (fibonacciOverlay != null) 1f else 0f) }
    LaunchedEffect(fibonacciOverlay != null) {
        if (fibonacciOverlay != null) {
            fibRevealAnim.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing)
            )
        } else {
            fibRevealAnim.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing)
            )
            displayedFibOverlay = null
        }
    }

    val hasActiveWalls = wallsOverlay != null && wallsOverlay.hasWalls
    var displayedWallsOverlay by remember { mutableStateOf(wallsOverlay?.takeIf { it.hasWalls }) }
    if (hasActiveWalls) {
        displayedWallsOverlay = wallsOverlay
    }
    val wallsRevealAnim = remember { Animatable(if (hasActiveWalls) 1f else 0f) }
    LaunchedEffect(hasActiveWalls) {
        if (hasActiveWalls) {
            wallsRevealAnim.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing)
            )
        } else {
            wallsRevealAnim.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing)
            )
            displayedWallsOverlay = null
        }
    }

    var displayedVolumeOverlay by remember { mutableStateOf(volumeOverlay) }
    if (volumeOverlay != null) displayedVolumeOverlay = volumeOverlay
    val isVolumeTargetActive = volumeOverlay != null && volumeOverlay.volumes.isNotEmpty()
    val volumeRevealProgress by animateFloatAsState(
        targetValue = if (isVolumeTargetActive) 1f else 0f,
        animationSpec = tween(durationMillis = 340, easing = FastOutSlowInEasing),
        visibilityThreshold = 0.002f,
        label = "lineVolumeRevealProgress",
        finishedListener = { finalVal ->
            if (finalVal <= 0.01f && !isVolumeTargetActive) {
                displayedVolumeOverlay = null
            }
        }
    )

    var displayedRsiOverlay by remember { mutableStateOf(rsiOverlay) }
    if (rsiOverlay != null) displayedRsiOverlay = rsiOverlay
    val isRsiTargetActive = rsiOverlay != null && rsiOverlay.lines.isNotEmpty()
    val rsiRevealProgress by animateFloatAsState(
        targetValue = if (isRsiTargetActive) 1f else 0f,
        animationSpec = tween(durationMillis = 340, easing = FastOutSlowInEasing),
        visibilityThreshold = 0.002f,
        label = "lineRsiRevealProgress",
        finishedListener = { finalVal ->
            if (finalVal <= 0.01f && !isRsiTargetActive) {
                displayedRsiOverlay = null
            }
        }
    )

    val priceOverallMin = remember(data) { data.minOf { it.y } }
    val priceOverallMax = remember(data) { data.maxOf { it.y } }
    val overlayOverallBounds = remember(indicatorOverlay) { indicatorOverlay?.overallMinMax() }
    val vwapOverallBounds = remember(vwapOverlay) { vwapOverlay?.overallMinMax() }
    val keltnerOverallBounds = remember(keltnerOverlay) { keltnerOverlay?.overallMinMax() }
    val wallsOverallBounds = remember(wallsOverlay) {
        val minW = wallsOverlay?.minWallPrice
        val maxW = wallsOverlay?.maxWallPrice
        if (minW != null && maxW != null) {
            val pad = ((maxW - minW) * 0.04).coerceAtLeast(minW * 0.002)
            (minW - pad) to (maxW + pad)
        } else {
            null
        }
    }
    val overallMin = remember(priceOverallMin, overlayOverallBounds, vwapOverallBounds, keltnerOverallBounds, wallsOverallBounds) {
        listOfNotNull(
            priceOverallMin,
            overlayOverallBounds?.first,
            vwapOverallBounds?.first,
            keltnerOverallBounds?.first,
            wallsOverallBounds?.first
        ).min()
    }
    val overallMax = remember(priceOverallMax, overlayOverallBounds, vwapOverallBounds, keltnerOverallBounds, wallsOverallBounds) {
        listOfNotNull(
            priceOverallMax,
            overlayOverallBounds?.second,
            vwapOverallBounds?.second,
            keltnerOverallBounds?.second,
            wallsOverallBounds?.second
        ).max()
    }
    val overallRange = remember(overallMin, overallMax) {
        (overallMax - overallMin).let { if (it <= 0.0) 1.0 else it }
    }

    val chartStateKey = resolveChartInteractionStateKey(
        coinSymbol = coinSymbol,
        selectedDays = selectedDays,
        isLive = isLive,
        fallbackFirstTimestampMillis = data.firstOrNull()?.timestampMillis
    )
    var anchorPointCount by remember(chartStateKey, scrollable) { mutableIntStateOf(data.size) }
    var lastObservedFirstTs by remember(chartStateKey) {
        mutableStateOf(data.firstOrNull()?.timestampMillis)
    }
    val currentFirstTs = data.firstOrNull()?.timestampMillis
    if (currentFirstTs != lastObservedFirstTs) {
        val didPrependOlder = lastObservedFirstTs != null &&
            lastObservedFirstTs!! > 0L &&
            currentFirstTs != null &&
            currentFirstTs > 0L &&
            currentFirstTs < lastObservedFirstTs!!
        if (!didPrependOlder) {
            anchorPointCount = data.size
        }
        lastObservedFirstTs = currentFirstTs
    }
    val baseScaleFactor = remember(data.size, anchorPointCount, scrollable) {
        computeLineBaseScaleFactor(
            currentCount = data.size,
            anchorCount = anchorPointCount,
            scrollable = scrollable
        )
    }
    val scaleAnchorMin = remember(chartStateKey) { overallMin }
    val scaleAnchorRange = remember(chartStateKey) { overallRange }
    var xZoomScale by remember(chartStateKey, scrollable) { mutableFloatStateOf(1f) }
    var yZoomScale by remember(chartStateKey, showYLabels) { mutableFloatStateOf(1f) }
    var yPanFraction by remember(chartStateKey, showYLabels) { mutableFloatStateOf(0f) }
    var isDraggingYAxis by remember { mutableStateOf(false) }
    val isYPanActive = showYLabels && (abs(yZoomScale - 1f) > 0.02f || abs(yPanFraction) > 0.005f)

    val minXZoom = remember(baseScaleFactor) { (1f / baseScaleFactor).coerceAtMost(1f) }
    val contentScaleFactor = if (!scrollable) {
        1f
    } else {
        (baseScaleFactor * xZoomScale).coerceIn(1f, baseScaleFactor * MAX_X_AXIS_ZOOM)
    }

    val gridLineCount = 5
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer(cacheSize = 64)
    val axisLabelColor = colorScheme.onSurfaceVariant
    val axisTextStyle = remember(axisLabelColor) {
        TextStyle(
            color = axisLabelColor,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium
        )
    }
    val yAxisTextStyle = remember(axisLabelColor) {
        TextStyle(
            color = axisLabelColor,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            fontFamily = MoneyFontFamily,
            fontFeatureSettings = "tnum"
        )
    }
    val calloutLabelColor = colorScheme.surface
    val calloutTextStyle = remember(calloutLabelColor) {
        TextStyle(
            color = calloutLabelColor,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = MoneyFontFamily,
            fontFeatureSettings = "tnum"
        )
    }

    val latestPrice = data.last().y
    val latestPriceBadgeTextColor = remember(graphColor) {
        latestPriceBadgeContentColor(graphColor)
    }
    val latestPriceBadgeTextStyle = remember(latestPriceBadgeTextColor) {
        TextStyle(
            color = latestPriceBadgeTextColor,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = MoneyFontFamily,
            fontFeatureSettings = "tnum"
        )
    }
    val latestPriceText = remember(latestPrice, showYLabels, fxRate, priceLocale) {
        if (showYLabels) (latestPrice * fxRate).formatAxisMoney(priceLocale) else ""
    }
    val latestPriceBadgeLayout = remember(latestPriceText, latestPriceBadgeTextStyle, showYLabels) {
        if (showYLabels && latestPriceText.isNotEmpty()) {
            textMeasurer.measure(text = latestPriceText, style = latestPriceBadgeTextStyle)
        } else {
            null
        }
    }

    // Estimate right Y-axis width from full dataset range so viewport width stays rock-steady while panning
    val rightReferenceLabels = remember(overallMin, overallRange, showYLabels, fxRate, priceLocale) {
        if (!showYLabels) emptyList()
        else (0 until gridLineCount).map { i ->
            val fraction = 1.0 - (i.toDouble() / (gridLineCount - 1))
            ((overallMin + (overallMax - overallMin) * fraction) * fxRate).formatAxisMoney(priceLocale)
        }
    }
    val maxYLabelWidthPx = remember(rightReferenceLabels, yAxisTextStyle, latestPriceBadgeLayout) {
        val maxAxisWidth = rightReferenceLabels.maxOfOrNull { label ->
            textMeasurer.measure(text = label, style = yAxisTextStyle).size.width
        }?.toFloat() ?: 0f
        val badgeWidth = latestPriceBadgeLayout?.size?.width?.toFloat()?.plus(6f) ?: 0f
        maxOf(maxAxisWidth, badgeWidth)
    }

    val yLabelEndInsetPx = with(density) { 8.dp.toPx() }
    val trailingPointMarginPx = with(density) { 16.dp.toPx() }
    val chartLeftPx = 0f
    val rightContentAnchorInsetPx = if (showYLabels) {
        maxYLabelWidthPx + yLabelEndInsetPx + trailingPointMarginPx
    } else {
        trailingPointMarginPx
    }
    val reservedRightDp = with(density) { (maxYLabelWidthPx + yLabelEndInsetPx + 4.dp.toPx()).toDp() }

    var canvasWidthPx by remember { mutableIntStateOf(0) }
    var canvasHeightPx by remember { mutableIntStateOf(0) }
    val viewportWidthPx = canvasWidthPx.toFloat().coerceAtLeast(1f)
    val usableHeightForPanPx = (canvasHeightPx * 0.78f).coerceAtLeast(1f)
    val usableSpanPx = (viewportWidthPx - rightContentAnchorInsetPx).coerceAtLeast(1f)
    val totalContentWidthPx = usableSpanPx * contentScaleFactor
    val allowTrailingCenterScroll = scrollable && data.size > 1
    val minScrollPx = computeMinScrollBackPx(
        usableSpanPx = usableSpanPx,
        allowTrailingScroll = allowTrailingCenterScroll
    )
    val maxScrollPx = (totalContentWidthPx - usableSpanPx).coerceAtLeast(0f)
    val currentMinScrollPx by rememberUpdatedState(minScrollPx)
    val currentMaxScrollPx by rememberUpdatedState(maxScrollPx)
    val currentContentScaleFactor by rememberUpdatedState(contentScaleFactor)
    val currentBaseScaleFactor by rememberUpdatedState(baseScaleFactor)
    val currentMinXZoom by rememberUpdatedState(minXZoom)
    val currentXZoomScale by rememberUpdatedState(xZoomScale)
    val currentYZoomScale by rememberUpdatedState(yZoomScale)
    val currentYPanFraction by rememberUpdatedState(yPanFraction)
    val currentIsYPanActive by rememberUpdatedState(isYPanActive)
    val currentUsableHeightPx by rememberUpdatedState(usableHeightForPanPx)
    val currentUsableSpanPx by rememberUpdatedState(usableSpanPx)
    val currentAnchorRightX by rememberUpdatedState(viewportWidthPx - rightContentAnchorInsetPx)

    // scrollBackPx = 0f anchors newest prices at chartRight; positive scrolls into history, negative centers the newest point
    var scrollBackPx by remember(chartStateKey, scrollable) { mutableFloatStateOf(0f) }
    val currentScrollBackPx by rememberUpdatedState(scrollBackPx)
    val currentHasMoreOlderHistory by rememberUpdatedState(hasMoreOlderHistory)
    val currentIsLoadingOlderHistory by rememberUpdatedState(isLoadingOlderHistory)
    val currentOnLoadOlderHistory by rememberUpdatedState(onLoadOlderHistory)

    LaunchedEffect(minScrollPx, maxScrollPx) {
        val clamped = scrollBackPx.coerceIn(minScrollPx, maxScrollPx)
        if (scrollBackPx != clamped) {
            scrollBackPx = clamped
        }
    }

    val scrollableState = rememberScrollableState { delta ->
        val minLimit = currentMinScrollPx
        val maxLimit = currentMaxScrollPx
        if (maxLimit <= minLimit) return@rememberScrollableState 0f
        val next = (scrollBackPx + delta).coerceIn(minLimit, maxLimit)
        val consumed = next - scrollBackPx
        scrollBackPx = next
        if (delta > 0f &&
            next >= maxLimit - 2f &&
            currentHasMoreOlderHistory &&
            !currentIsLoadingOlderHistory
        ) {
            currentOnLoadOlderHistory?.invoke()
        }
        consumed
    }

    val visibleIndexRange by remember(data, totalContentWidthPx, viewportWidthPx, minScrollPx, maxScrollPx) {
        derivedStateOf {
            if (data.size <= 1 || totalContentWidthPx <= 0f) {
                0..data.lastIndex
            } else {
                val effectiveBack = scrollBackPx.coerceIn(minScrollPx, maxScrollPx)
                val scrollFromLeft = (maxScrollPx - effectiveBack).coerceAtLeast(0f)
                val startIdx = ((scrollFromLeft / totalContentWidthPx) * data.lastIndex)
                    .toInt()
                    .coerceIn(0, data.lastIndex)
                val endIdx = (((scrollFromLeft + viewportWidthPx) / totalContentWidthPx) * data.lastIndex)
                    .toInt()
                    .plus(1)
                    .coerceIn(startIdx, data.lastIndex)
                startIdx..endIdx
            }
        }
    }

    val maxIndex = remember(data, visibleIndexRange) {
        visibleIndexRange.maxByOrNull { data[it].y } ?: 0
    }
    val minIndex = remember(data, visibleIndexRange) {
        visibleIndexRange.minByOrNull { data[it].y } ?: 0
    }
    val lowerValue = remember(data, minIndex) { data[minIndex] }
    val upperValue = remember(data, maxIndex) { data[maxIndex] }

    val visibleOverlayBounds = remember(indicatorOverlay, visibleIndexRange) {
        indicatorOverlay?.minMaxInRange(visibleIndexRange.first, visibleIndexRange.last)
    }
    val visibleVwapBounds = remember(vwapOverlay, visibleIndexRange) {
        vwapOverlay?.minMaxInRange(visibleIndexRange.first, visibleIndexRange.last)
    }
    val visibleKeltnerBounds = remember(keltnerOverlay, visibleIndexRange) {
        keltnerOverlay?.minMaxInRange(visibleIndexRange.first, visibleIndexRange.last)
    }
    val visibleMinForScale = listOfNotNull(
        lowerValue.y,
        visibleOverlayBounds?.first,
        visibleVwapBounds?.first,
        visibleKeltnerBounds?.first,
        wallsOverallBounds?.first
    ).min()
    val visibleMaxForScale = listOfNotNull(
        upperValue.y,
        visibleOverlayBounds?.second,
        visibleVwapBounds?.second,
        visibleKeltnerBounds?.second,
        wallsOverallBounds?.second
    ).max()

    LaunchedEffect(
        visibleIndexRange.first,
        hasMoreOlderHistory,
        isLoadingOlderHistory,
        currentFirstTs,
        scrollable
    ) {
        if (scrollable &&
            hasMoreOlderHistory &&
            !isLoadingOlderHistory &&
            scrollBackPx > 1f &&
            visibleIndexRange.first <= LEFT_EDGE_HISTORY_TRIGGER_ITEMS
        ) {
            currentOnLoadOlderHistory?.invoke()
        }
    }

    val targetMinNorm = ((visibleMinForScale - scaleAnchorMin) / scaleAnchorRange).toFloat()
    val targetMaxNorm = ((visibleMaxForScale - scaleAnchorMin) / scaleAnchorRange).toFloat()

    val animatedMinNorm by animateFloatAsState(
        targetValue = targetMinNorm,
        animationSpec = tween(durationMillis = 160),
        visibilityThreshold = 0.0005f,
        label = "lineYMinNorm"
    )
    val animatedMaxNorm by animateFloatAsState(
        targetValue = targetMaxNorm,
        animationSpec = tween(durationMillis = 160),
        visibilityThreshold = 0.0005f,
        label = "lineYMaxNorm"
    )

    val autoDisplayMin = scaleAnchorMin + animatedMinNorm * scaleAnchorRange
    val autoDisplayMax = scaleAnchorMin + animatedMaxNorm * scaleAnchorRange
    val zoomedYBounds = remember(autoDisplayMin, autoDisplayMax, yZoomScale, yPanFraction) {
        computeZoomedYBounds(
            autoMin = autoDisplayMin,
            autoMax = autoDisplayMax,
            yZoomScale = yZoomScale,
            yPanFraction = yPanFraction
        )
    }
    val displayMin = zoomedYBounds.min
    val displayMax = zoomedYBounds.max
    val actualDiff = zoomedYBounds.diff
    val safeRange = zoomedYBounds.safeRange

    val yTickLabels = remember(displayMin, actualDiff, showYLabels, fxRate, priceLocale) {
        if (!showYLabels) emptyList()
        else (0 until gridLineCount).map { i ->
            val fraction = 1.0 - (i.toDouble() / (gridLineCount - 1))
            ((displayMin + actualDiff * fraction) * fxRate).formatAxisMoney(priceLocale)
        }
    }

    val xTickIndices = remember(data, showXLabels, contentScaleFactor) {
        if (!showXLabels) emptyList()
        else {
            val count = data.size
            if (count <= 1) listOf(0)
            else {
                val tickCount = min(count, (4 * contentScaleFactor).roundToInt().coerceAtLeast(4))
                (0 until tickCount).map { tick ->
                    ((tick.toFloat() / (tickCount - 1)) * (count - 1)).toInt()
                }.distinct()
            }
        }
    }

    val yLabelLayouts = remember(yTickLabels, yAxisTextStyle) {
        yTickLabels.map { label ->
            textMeasurer.measure(text = label, style = yAxisTextStyle)
        }
    }
    val xLabelLayouts = remember(data, xTickIndices, axisTextStyle) {
        xTickIndices.mapNotNull { index ->
            val dp = data[index]
            val label = dp.xLabel?.takeIf { it.isNotBlank() } ?: dp.date
            if (label.isBlank()) null
            else index to textMeasurer.measure(text = label, style = axisTextStyle)
        }
    }

    val maxPriceText = remember(upperValue, fxRate, priceLocale) {
        (upperValue.y * fxRate).formatMoney(priceLocale)
    }
    val minPriceText = remember(lowerValue, fxRate, priceLocale) {
        (lowerValue.y * fxRate).formatMoney(priceLocale)
    }
    val maxCalloutLayout = remember(maxPriceText, calloutTextStyle, showHighLowCallouts) {
        if (showHighLowCallouts) textMeasurer.measure(text = maxPriceText, style = calloutTextStyle)
        else null
    }
    val minCalloutLayout = remember(minPriceText, calloutTextStyle, showHighLowCallouts) {
        if (showHighLowCallouts) textMeasurer.measure(text = minPriceText, style = calloutTextStyle)
        else null
    }

    val gridDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(12f, 12f), 0f) }
    val dottedDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(10f, 20f), 0f) }
    val tapThresholdPx = with(density) { 26.dp.toPx() }
    val baseSizeModifier = Modifier
        .fillMaxSize()
        .onSizeChanged {
            canvasWidthPx = it.width
            canvasHeightPx = it.height
        }
    val scrollModifier = if (maxScrollPx > minScrollPx && !isYPanActive) {
        baseSizeModifier.scrollable(
            state = scrollableState,
            orientation = Orientation.Horizontal,
            reverseDirection = false,
            flingBehavior = ScrollableDefaults.flingBehavior()
        )
    } else {
        baseSizeModifier
    }

    val pan2DModifier = if (showYLabels) {
        scrollModifier.pointerInput(Unit) {
            detectChart2DPan(
                isEnabled = { currentIsYPanActive },
                onPan = { dragX, dragY ->
                    val minScroll = currentMinScrollPx
                    val maxScroll = currentMaxScrollPx
                    if (maxScroll > minScroll && dragX != 0f) {
                        val nextScroll = (currentScrollBackPx + dragX).coerceIn(minScroll, maxScroll)
                        scrollBackPx = nextScroll
                        if (dragX > 0f &&
                            nextScroll >= maxScroll - 2f &&
                            currentHasMoreOlderHistory &&
                            !currentIsLoadingOlderHistory
                        ) {
                            currentOnLoadOlderHistory?.invoke()
                        }
                    }
                    if (dragY != 0f) {
                        val deltaY = computeYPanFractionDelta(
                            dragY = dragY,
                            usableHeightPx = currentUsableHeightPx,
                            yZoomScale = currentYZoomScale
                        )
                        yPanFraction = (currentYPanFraction + deltaY)
                            .coerceIn(-MAX_Y_PAN_FRACTION, MAX_Y_PAN_FRACTION)
                    }
                }
            )
        }
    } else {
        scrollModifier
    }

    val pinchModifier = if (scrollable) {
        pan2DModifier.pointerInput(Unit) {
            detectChartPinchZoom { zoomFactor, centroidX ->
                val oldZoom = currentXZoomScale
                val newZoom = (oldZoom * zoomFactor).coerceIn(currentMinXZoom, MAX_X_AXIS_ZOOM)
                if (abs(newZoom - oldZoom) > 0.0005f) {
                    val oldScale = currentContentScaleFactor
                    val newScale = (currentBaseScaleFactor * newZoom).coerceIn(
                        1f,
                        currentBaseScaleFactor * MAX_X_AXIS_ZOOM
                    )
                    scrollBackPx = computeAnchoredScrollBack(
                        currentScrollBackPx = currentScrollBackPx,
                        usableSpanPx = currentUsableSpanPx,
                        anchorRightX = currentAnchorRightX,
                        centroidX = centroidX,
                        oldScaleFactor = oldScale,
                        newScaleFactor = newScale,
                        minScrollBackPx = currentMinScrollPx
                    )
                    xZoomScale = newZoom
                }
            }
        }
    } else {
        pan2DModifier
    }

    val canvasModifier = if (tradeMarkers.isNotEmpty() && onMarkerClick != null) {
        pinchModifier.pointerInput(tradeMarkers, selectedMarkerId, tapThresholdPx) {
            detectTapGestures(
                onTap = { tapOffset ->
                    val hit = findNearestTradeMarker(
                        tapOffset = tapOffset,
                        positionedMarkers = markerHolder.items,
                        maxDistancePx = tapThresholdPx
                    )
                    if (hit != null) {
                        onMarkerClick(if (hit.transactionId == selectedMarkerId) null else hit)
                    } else if (selectedMarkerId != null) {
                        onMarkerClick(null)
                    }
                }
            )
        }
    } else {
        pinchModifier
    }

    val xLabelMaxHeightPx = remember(xLabelLayouts) {
        xLabelLayouts.maxOfOrNull { it.second.size.height }?.toFloat()
    }

    Box(modifier = modifier) {
        Canvas(modifier = canvasModifier) {
            val enterProgress = enterAnim.value
            val canvasWidth = size.width
            val canvasHeight = size.height

        val chartRight = canvasWidth
        val viewportWidth = chartRight - chartLeftPx
        val usableSpan = (viewportWidth - rightContentAnchorInsetPx).coerceAtLeast(1f)
        val virtualWidth = usableSpan * contentScaleFactor
        val canvasMinScroll = computeMinScrollBackPx(
            usableSpanPx = usableSpan,
            allowTrailingScroll = allowTrailingCenterScroll
        )
        val canvasMaxScroll = (virtualWidth - usableSpan).coerceAtLeast(0f)
        val effectiveBack = scrollBackPx.coerceIn(canvasMinScroll, canvasMaxScroll)
        val virtualLeftPx = (chartRight - rightContentAnchorInsetPx) + effectiveBack - virtualWidth

        val dotRadiusPx = 4.5.dp.toPx()
        val calloutGapPx = 5.dp.toPx()
        val paddingTop = if (showHighLowCallouts && maxCalloutLayout != null) {
            maxCalloutLayout.size.height + dotRadiusPx + calloutGapPx + 4.dp.toPx()
        } else {
            12.dp.toPx()
        }

        val xAxisTopGap = 6.dp.toPx()
        val bottomPadding = 4.dp.toPx()
        val xLabelHeight = if (showXLabels) {
            xLabelMaxHeightPx ?: 14.dp.toPx()
        } else 0f
        val reservedXAxisBottom = if (showXLabels) xAxisTopGap + xLabelHeight + bottomPadding else bottomPadding
        val bottomCalloutReserve = if (showHighLowCallouts && minCalloutLayout != null && minIndex != maxIndex) {
            minCalloutLayout.size.height + dotRadiusPx + calloutGapPx + 4.dp.toPx()
        } else {
            0f
        }

        val availablePlotHeight = (canvasHeight - paddingTop - reservedXAxisBottom).coerceAtLeast(1f)
        val activeVolOverlay = displayedVolumeOverlay
        val activeRsiOverlay = displayedRsiOverlay
        val hasVolumePane = activeVolOverlay != null && activeVolOverlay.volumes.isNotEmpty() && volumeRevealProgress > 0.01f
        val hasRsiPane = activeRsiOverlay != null && activeRsiOverlay.lines.isNotEmpty() && rsiRevealProgress > 0.01f
        val activeSubPanesWeight = (if (hasVolumePane) volumeRevealProgress else 0f) +
            (if (hasRsiPane) rsiRevealProgress else 0f)
        val twoPaneBlend = (activeSubPanesWeight - 1f).coerceIn(0f, 1f)
        val subPaneRatio = 0.23f - (0.04f * twoPaneBlend)
        val subPaneMinHeight = 32.dp.toPx() - (4.dp.toPx() * twoPaneBlend)
        val singleSubPaneHeight = (availablePlotHeight * subPaneRatio).coerceAtLeast(subPaneMinHeight)
        val rsiPaneHeight = if (hasRsiPane) singleSubPaneHeight * rsiRevealProgress else 0f
        val volumePaneHeight = if (hasVolumePane) singleSubPaneHeight * volumeRevealProgress else 0f
        val betweenSubPanesGap = if (hasVolumePane && hasRsiPane) {
            6.dp.toPx() * minOf(volumeRevealProgress, rsiRevealProgress)
        } else {
            0f
        }
        val xAxisToSubPaneGap = if (hasVolumePane || hasRsiPane) {
            4.dp.toPx() * maxOf(volumeRevealProgress, rsiRevealProgress)
        } else {
            0f
        }
        val totalSubPanesHeight = volumePaneHeight + rsiPaneHeight + betweenSubPanesGap + xAxisToSubPaneGap
        val xAxisBandBottom = (canvasHeight - totalSubPanesHeight).coerceAtLeast(paddingTop + reservedXAxisBottom)
        val pricePlotLimitBottom = (xAxisBandBottom - reservedXAxisBottom).coerceAtLeast(paddingTop + 1f)
        val subPanesStartTopY = xAxisBandBottom + xAxisToSubPaneGap
        val volumeTopY = subPanesStartTopY
        val volumeBottomY = (volumeTopY + volumePaneHeight - 2.dp.toPx()).coerceAtLeast(volumeTopY + 1f)
        val rsiTopY = if (hasVolumePane) {
            volumeTopY + volumePaneHeight + betweenSubPanesGap
        } else {
            subPanesStartTopY
        }
        val rsiBottomY = (canvasHeight - 2.dp.toPx()).coerceAtLeast(rsiTopY + 1f)
        val plotBottom = (pricePlotLimitBottom - bottomCalloutReserve)
            .coerceAtLeast(paddingTop + 1f)
        val usableHeight = plotBottom - paddingTop
        val gradientBottom = pricePlotLimitBottom.coerceAtLeast(plotBottom)

        // 1. Draw full-width subtle horizontal dashed grid lines
        val gridStrokePx = 1.dp.toPx()
        for (i in 0 until gridLineCount) {
            val y = paddingTop + (usableHeight / (gridLineCount - 1)) * i
            drawLine(
                color = effectiveGridLineColor,
                start = Offset(chartLeftPx, y),
                end = Offset(chartRight, y),
                strokeWidth = gridStrokePx,
                pathEffect = gridDashEffect
            )
        }

        val elementsAlpha = ((enterProgress - 0.45f) / 0.55f).coerceIn(0f, 1f)

        fun priceToY(price: Double): Float {
            val ratio = if (actualDiff <= 0.0) 0.5f else ((price - displayMin) / safeRange).toFloat()
            val targetY = paddingTop + usableHeight * (1f - ratio)
            return plotBottom - (plotBottom - targetY) * enterProgress
        }

        fun indexToX(index: Int): Float {
            return if (data.size <= 1) {
                chartLeftPx + usableSpan / 2f
            } else {
                virtualLeftPx + (index.toFloat() / data.lastIndex) * virtualWidth
            }
        }

        // 2. Draw full-width scrollable curve, gradient fill, high/low callouts, markers, pulse, and X labels
        val plotClipBottom = pricePlotLimitBottom.coerceAtLeast(plotBottom)
        val activeOverlay = displayedIndicatorOverlay
        val overlayProgress = overlayRevealAnim.value
        clipRect(
            left = chartLeftPx,
            top = 0f,
            right = chartRight,
            bottom = plotClipBottom
        ) {
            val firstY = priceToY(data.first().y)

            if (data.size == 1) {
                drawCircle(
                    color = graphColor,
                    radius = 4.dp.toPx(),
                    center = Offset(indexToX(0), firstY)
                )
            } else {
                val drawStart = (visibleIndexRange.first - 1).coerceAtLeast(0)
                val drawEnd = (visibleIndexRange.last + 1).coerceAtMost(data.lastIndex)
                val startX = indexToX(drawStart)
                val endX = indexToX(drawEnd)
                val activeVwapOverlay = displayedVwapOverlay
                val vwapProgress = vwapRevealAnim.value
                val activeWallsOverlay = displayedWallsOverlay
                val wallsProgress = wallsRevealAnim.value

                if (activeWallsOverlay != null && wallsProgress > 0.01f) {
                    drawChartLiquidityWallsOverlay(
                        wallsOverlay = activeWallsOverlay,
                        minVisiblePrice = displayMin,
                        maxVisiblePrice = displayMax,
                        chartLeftPx = chartLeftPx,
                        chartRightPx = chartRight,
                        plotTopPx = paddingTop,
                        plotBottomPx = plotBottom,
                        priceToY = ::priceToY,
                        textMeasurer = textMeasurer,
                        isDark = isDark,
                        alpha = enterProgress.coerceIn(0f, 1f),
                        revealProgress = wallsProgress,
                        drawBands = true,
                        drawLinesAndBadges = false,
                        fxRate = fxRate,
                        vsCurrency = vsCurrency
                    )
                }

                if (activeOverlay != null && overlayProgress > 0.01f) {
                    drawChartIndicatorOverlay(
                        overlayData = activeOverlay,
                        startIndex = drawStart,
                        endIndex = drawEnd,
                        indexToX = ::indexToX,
                        priceToY = ::priceToY,
                        isDark = isDark,
                        alpha = enterProgress.coerceIn(0f, 1f),
                        revealProgress = overlayProgress,
                        drawBandFill = true,
                        drawLines = false
                    )
                }

                val activeKeltnerOverlay = displayedKeltnerOverlay
                val keltnerProgress = keltnerRevealAnim.value
                val activeFibOverlay = displayedFibOverlay
                val fibProgress = fibRevealAnim.value

                if (activeFibOverlay != null && fibProgress > 0.01f) {
                    drawFibonacciOverlay(
                        fibData = activeFibOverlay,
                        indexToX = ::indexToX,
                        priceToY = ::priceToY,
                        chartLeftPx = chartLeftPx,
                        chartRightPx = chartRight,
                        chartTopPx = paddingTop,
                        chartBottomPx = plotBottom,
                        isDark = isDark,
                        textMeasurer = textMeasurer,
                        priceFormatter = { (it * fxRate).formatLivePrice(priceLocale) },
                        drawFill = true,
                        drawLines = true,
                        drawLabels = false,
                        alpha = enterProgress.coerceIn(0f, 1f) * fibProgress
                    )
                }

                if (activeKeltnerOverlay != null && keltnerProgress > 0.01f) {
                    drawChartIndicatorOverlay(
                        overlayData = activeKeltnerOverlay,
                        startIndex = drawStart,
                        endIndex = drawEnd,
                        indexToX = ::indexToX,
                        priceToY = ::priceToY,
                        isDark = isDark,
                        alpha = enterProgress.coerceIn(0f, 1f),
                        revealProgress = keltnerProgress,
                        drawBandFill = true,
                        drawLines = false
                    )
                }

                if (activeVwapOverlay != null && vwapProgress > 0.01f) {
                    drawChartIndicatorOverlay(
                        overlayData = activeVwapOverlay,
                        startIndex = drawStart,
                        endIndex = drawEnd,
                        indexToX = ::indexToX,
                        priceToY = ::priceToY,
                        isDark = isDark,
                        alpha = enterProgress.coerceIn(0f, 1f),
                        revealProgress = vwapProgress,
                        drawBandFill = true,
                        drawLines = false
                    )
                }

                val linePoints = ArrayList<Offset>(drawEnd - drawStart + 1)
                for (i in drawStart..drawEnd) {
                    linePoints.add(Offset(indexToX(i), priceToY(data[i].y)))
                }
                val strokePath = buildSmoothMonotonePath(linePoints)

                val fillPath = android.graphics.Path(strokePath.asAndroidPath())
                    .asComposePath()
                    .apply {
                        lineTo(endX, gradientBottom)
                        lineTo(startX, gradientBottom)
                        close()
                    }

                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            transparentGraphColor,
                            Color.Transparent
                        ),
                        startY = paddingTop,
                        endY = gradientBottom
                    )
                )

                drawPath(
                    path = strokePath,
                    color = graphColor.copy(alpha = if (isDark) 0.28f else 0.14f),
                    style = Stroke(
                        width = 6.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )

                drawPath(
                    path = strokePath,
                    color = graphColor,
                    style = Stroke(
                        width = 2.2.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )

                if (activeOverlay != null && overlayProgress > 0.01f) {
                    drawChartIndicatorOverlay(
                        overlayData = activeOverlay,
                        startIndex = drawStart,
                        endIndex = drawEnd,
                        indexToX = ::indexToX,
                        priceToY = ::priceToY,
                        isDark = isDark,
                        alpha = enterProgress.coerceIn(0f, 1f),
                        revealProgress = overlayProgress,
                        drawBandFill = false,
                        drawLines = true
                    )
                }

                if (activeVwapOverlay != null && vwapProgress > 0.01f) {
                    drawChartIndicatorOverlay(
                        overlayData = activeVwapOverlay,
                        startIndex = drawStart,
                        endIndex = drawEnd,
                        indexToX = ::indexToX,
                        priceToY = ::priceToY,
                        isDark = isDark,
                        alpha = enterProgress.coerceIn(0f, 1f),
                        revealProgress = vwapProgress,
                        drawBandFill = false,
                        drawLines = true
                    )
                }

                if (activeKeltnerOverlay != null && keltnerProgress > 0.01f) {
                    drawChartIndicatorOverlay(
                        overlayData = activeKeltnerOverlay,
                        startIndex = drawStart,
                        endIndex = drawEnd,
                        indexToX = ::indexToX,
                        priceToY = ::priceToY,
                        isDark = isDark,
                        alpha = enterProgress.coerceIn(0f, 1f),
                        revealProgress = keltnerProgress,
                        drawBandFill = false,
                        drawLines = true
                    )
                }

                if (activeFibOverlay != null && fibProgress > 0.01f) {
                    drawFibonacciOverlay(
                        fibData = activeFibOverlay,
                        indexToX = ::indexToX,
                        priceToY = ::priceToY,
                        chartLeftPx = chartLeftPx,
                        chartRightPx = chartRight,
                        chartTopPx = paddingTop,
                        chartBottomPx = plotBottom,
                        isDark = isDark,
                        textMeasurer = textMeasurer,
                        priceFormatter = { (it * fxRate).formatLivePrice(priceLocale) },
                        drawFill = false,
                        drawLines = false,
                        drawLabels = true,
                        alpha = enterProgress.coerceIn(0f, 1f) * fibProgress
                    )
                }

                if (activeWallsOverlay != null && wallsProgress > 0.01f) {
                    drawChartLiquidityWallsOverlay(
                        wallsOverlay = activeWallsOverlay,
                        minVisiblePrice = displayMin,
                        maxVisiblePrice = displayMax,
                        chartLeftPx = chartLeftPx,
                        chartRightPx = chartRight,
                        plotTopPx = paddingTop,
                        plotBottomPx = plotBottom,
                        priceToY = ::priceToY,
                        textMeasurer = textMeasurer,
                        isDark = isDark,
                        alpha = enterProgress.coerceIn(0f, 1f),
                        revealProgress = wallsProgress,
                        drawBands = false,
                        drawLinesAndBadges = true,
                        fxRate = fxRate,
                        vsCurrency = vsCurrency
                    )
                }

                if (simBotOverlay != null && (simBotOverlay.activeTrades.isNotEmpty() || simBotOverlay.activeTrade != null)) {
                    drawChartSimBotOverlay(
                        simBotOverlay = simBotOverlay,
                        minVisiblePrice = displayMin,
                        maxVisiblePrice = displayMax,
                        chartLeftPx = chartLeftPx,
                        chartRightPx = chartRight,
                        plotTopPx = paddingTop,
                        plotBottomPx = plotBottom,
                        yAxisReservedWidthPx = if (showYLabels) maxYLabelWidthPx + yLabelEndInsetPx + 14.dp.toPx() else 0f,
                        priceToY = ::priceToY,
                        textMeasurer = textMeasurer,
                        entryColor = colorScheme.inversePrimary,
                        stopColor = colorScheme.error,
                        targetColor = colorScheme.scrim,
                        pillFillColor = colorScheme.background,
                        alpha = enterProgress.coerceIn(0f, 1f),
                        fxRate = fxRate,
                        priceLocale = priceLocale
                    )
                }
            }

            if (showDashedLine && elementsAlpha > 0.02f) {
                drawLine(
                    color = graphColor.copy(alpha = .8f * elementsAlpha),
                    start = Offset(chartLeftPx, firstY),
                    end = Offset(chartRight, firstY),
                    strokeWidth = 1.5.dp.toPx(),
                    cap = StrokeCap.Round,
                    pathEffect = dottedDashEffect
                )
            }

            if (showHighLowCallouts && data.isNotEmpty() && elementsAlpha > 0.02f) {
                val maxX = indexToX(maxIndex)
                val maxY = priceToY(upperValue.y)

                drawCircle(
                    color = effectivePointFillColor.copy(alpha = elementsAlpha),
                    radius = dotRadiusPx,
                    center = Offset(maxX, maxY),
                    style = Fill
                )
                drawCircle(
                    color = graphColor.copy(alpha = elementsAlpha),
                    radius = dotRadiusPx,
                    center = Offset(maxX, maxY),
                    style = Stroke(width = 2.2.dp.toPx())
                )

                maxCalloutLayout?.let { layout ->
                    val maxAllowedX = (chartRight - layout.size.width - 4.dp.toPx()).coerceAtLeast(chartLeftPx)
                    val labelX = (maxX - layout.size.width / 2f).coerceIn(chartLeftPx + 4.dp.toPx(), maxAllowedX)
                    val labelY = (maxY - dotRadiusPx - calloutGapPx - layout.size.height)
                        .coerceAtLeast(2.dp.toPx())
                    drawText(
                        textLayoutResult = layout,
                        topLeft = Offset(labelX, labelY),
                        alpha = elementsAlpha
                    )
                }

                if (minIndex != maxIndex) {
                    val minX = indexToX(minIndex)
                    val minY = priceToY(lowerValue.y)

                    drawCircle(
                        color = effectivePointFillColor.copy(alpha = elementsAlpha),
                        radius = dotRadiusPx,
                        center = Offset(minX, minY),
                        style = Fill
                    )
                    drawCircle(
                        color = graphColor.copy(alpha = elementsAlpha),
                        radius = dotRadiusPx,
                        center = Offset(minX, minY),
                        style = Stroke(width = 2.2.dp.toPx())
                    )

                    minCalloutLayout?.let { layout ->
                        val maxAllowedX = (chartRight - layout.size.width - 4.dp.toPx()).coerceAtLeast(chartLeftPx)
                        val labelX = (minX - layout.size.width / 2f).coerceIn(chartLeftPx + 4.dp.toPx(), maxAllowedX)
                        val maxLabelY = (pricePlotLimitBottom - layout.size.height - 2.dp.toPx())
                            .coerceAtLeast(minY)
                        val labelY = (minY + dotRadiusPx + calloutGapPx).coerceAtMost(maxLabelY)
                        drawText(
                            textLayoutResult = layout,
                            topLeft = Offset(labelX, labelY),
                            alpha = elementsAlpha
                        )
                    }
                }
            }

            val positionedMarkers = resolveLineTradeMarkers(
                data = data,
                markers = tradeMarkers,
                chartLeftPx = virtualLeftPx,
                chartWidth = virtualWidth,
                priceToY = ::priceToY,
                paddingTop = paddingTop,
                plotBottom = plotBottom,
                markerRadiusPx = 6.dp.toPx(),
                viewportLeftPx = chartLeftPx,
                viewportRightPx = chartRight
            )
            markerHolder.items = positionedMarkers
            if (elementsAlpha > 0.02f) {
                drawTradeMarkers(
                    positionedMarkers = positionedMarkers,
                    plotBottom = plotBottom,
                    pointFillColor = effectivePointFillColor.copy(alpha = elementsAlpha),
                    isDark = isDark,
                    selectedMarkerId = selectedMarkerId,
                    plotTop = paddingTop
                )
            }

        }

        if (showXLabels) {
            clipRect(
                left = chartLeftPx,
                top = plotClipBottom,
                right = chartRight,
                bottom = xAxisBandBottom
            ) {
                val xLabelY = plotClipBottom + xAxisTopGap
                val minLabelGapPx = 10.dp.toPx()
                var lastLabelEndX = Float.NEGATIVE_INFINITY
                val xEdgeInset = 6.dp.toPx()

                xLabelLayouts.forEach { (index, layout) ->
                    val centerX = indexToX(index)
                    val maxAllowedX = (chartRight - layout.size.width - xEdgeInset).coerceAtLeast(xEdgeInset)
                    val labelX = (centerX - layout.size.width / 2f).coerceIn(xEdgeInset, maxAllowedX)
                    val labelEnd = labelX + layout.size.width

                    if (centerX >= chartLeftPx - layout.size.width &&
                        centerX <= chartRight + layout.size.width &&
                        labelX >= lastLabelEndX + minLabelGapPx
                    ) {
                        drawText(
                            textLayoutResult = layout,
                            topLeft = Offset(labelX, xLabelY)
                        )
                        lastLabelEndX = labelEnd
                    }
                }
            }
        }

        // 2c. Draw Volume and RSI sub-panes below the X-axis timestamp band
        if (hasVolumePane || hasRsiPane) {
            val drawStart = (visibleIndexRange.first - 1).coerceAtLeast(0)
            val drawEnd = (visibleIndexRange.last + 1).coerceAtMost(data.lastIndex)
            clipRect(
                left = chartLeftPx,
                top = xAxisBandBottom,
                right = chartRight,
                bottom = canvasHeight
            ) {
                if (hasVolumePane) {
                    val barSlotWidth = virtualWidth / data.size.coerceAtLeast(1)
                    val volumeBarWidthPx = (barSlotWidth * 0.62f).coerceIn(2.dp.toPx(), 10.dp.toPx())
                    drawChartVolumeSubPane(
                        volumeData = activeVolOverlay,
                        startIndex = drawStart,
                        endIndex = drawEnd,
                        indexToX = ::indexToX,
                        barWidthPx = volumeBarWidthPx,
                        volTopY = volumeTopY,
                        volBottomY = volumeBottomY,
                        chartLeftPx = chartLeftPx,
                        chartRightPx = chartRight,
                        upColor = effectiveUpColor,
                        downColor = effectiveDownColor,
                        dividerColor = effectiveGridLineColor,
                        isDark = isDark,
                        alpha = enterProgress.coerceIn(0f, 1f),
                        revealProgress = volumeRevealProgress
                    )
                }

                if (hasRsiPane) {
                    drawChartRsiSubPane(
                        rsiData = activeRsiOverlay,
                        startIndex = drawStart,
                        endIndex = drawEnd,
                        indexToX = ::indexToX,
                        rsiTopY = rsiTopY,
                        rsiBottomY = rsiBottomY,
                        chartLeftPx = chartLeftPx,
                        chartRightPx = chartRight,
                        dividerColor = effectiveGridLineColor,
                        isDark = isDark,
                        alpha = enterProgress.coerceIn(0f, 1f),
                        revealProgress = rsiRevealProgress,
                        textMeasurer = if (showYLabels) textMeasurer else null,
                        axisLabelColor = axisLabelColor,
                        backdropColor = effectivePointFillColor,
                        yLabelEndInsetPx = yLabelEndInsetPx
                    )
                }
            }
        }

        // 3. Draw fixed right Y-axis labels in front of the scrolling chart so data passes behind them
        if (showYLabels && yLabelLayouts.isNotEmpty()) {
            val yBackdropWidth = maxYLabelWidthPx + yLabelEndInsetPx + 14.dp.toPx()
            val yBackdropStart = (chartRight - yBackdropWidth).coerceAtLeast(0f)
            drawRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        Color.Transparent,
                        effectivePointFillColor.copy(alpha = 0.62f),
                        effectivePointFillColor.copy(alpha = 0.86f)
                    ),
                    startX = yBackdropStart,
                    endX = chartRight
                ),
                topLeft = Offset(yBackdropStart, 0f),
                size = Size(chartRight - yBackdropStart, gradientBottom)
            )

            if (isDraggingYAxis) {
                drawLine(
                    color = axisLabelColor.copy(alpha = 0.35f),
                    start = Offset(yBackdropStart + 8.dp.toPx(), paddingTop),
                    end = Offset(yBackdropStart + 8.dp.toPx(), plotBottom),
                    strokeWidth = 1.dp.toPx()
                )
            }

            for (i in 0 until gridLineCount) {
                if (i < yLabelLayouts.size) {
                    val y = paddingTop + (usableHeight / (gridLineCount - 1)) * i
                    val layout = yLabelLayouts[i]
                    val labelX = (chartRight - layout.size.width - yLabelEndInsetPx).coerceAtLeast(0f)
                    val labelY = (y - layout.size.height / 2f).coerceIn(0f, (plotClipBottom - layout.size.height).coerceAtLeast(0f))
                    drawText(
                        textLayoutResult = layout,
                        topLeft = Offset(labelX, labelY)
                    )
                }
            }

            // 4. Dotted reference line from latest price to highlighted pill on the right Y-axis
            if (latestPriceBadgeLayout != null && elementsAlpha > 0.02f) {
                val latestX = indexToX(data.lastIndex)
                val latestY = priceToY(latestPrice)
                drawLatestPriceDottedLineAndBadge(
                    latestX = latestX,
                    latestY = latestY,
                    chartLeftPx = chartLeftPx,
                    chartRightPx = chartRight,
                    paddingTop = paddingTop,
                    plotBottom = plotBottom,
                    yLabelEndInsetPx = yLabelEndInsetPx,
                    badgeTextLayout = latestPriceBadgeLayout,
                    accentColor = graphColor,
                    alpha = elementsAlpha
                )
            }
        }
        }

        if (showLatestPointPulse && data.isNotEmpty()) {
            LineChartPulseOverlay(
                dataCount = data.size,
                latestPrice = data.last().y,
                graphColor = graphColor,
                pointFillColor = effectivePointFillColor,
                showHighLowCallouts = showHighLowCallouts,
                maxCalloutHeightPx = maxCalloutLayout?.size?.height?.toFloat() ?: 0f,
                minCalloutHeightPx = minCalloutLayout?.size?.height?.toFloat() ?: 0f,
                hasDistinctMinMax = minIndex != maxIndex,
                volumeRevealProgress = if (displayedVolumeOverlay != null && displayedVolumeOverlay!!.volumes.isNotEmpty()) volumeRevealProgress else 0f,
                rsiRevealProgress = if (displayedRsiOverlay != null && displayedRsiOverlay!!.lines.isNotEmpty()) rsiRevealProgress else 0f,
                showXLabels = showXLabels,
                xLabelHeightPx = xLabelMaxHeightPx,
                rightContentAnchorInsetPx = rightContentAnchorInsetPx,
                contentScaleFactor = contentScaleFactor,
                allowTrailingCenterScroll = allowTrailingCenterScroll,
                displayMin = displayMin,
                actualDiff = actualDiff,
                safeRange = safeRange,
                enterProgressProvider = { enterAnim.value },
                scrollBackProvider = { scrollBackPx },
                modifier = Modifier.fillMaxSize()
            )
        }

        if (showYLabels) {
            val yAxisZoomCd = stringResource(R.string.chart_y_axis_zoom_cd)
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .width(maxOf(reservedRightDp + 8.dp, 52.dp))
                    .semantics { contentDescription = yAxisZoomCd }
                    .testTag("line_y_axis_zoom_bar")
                    .pointerInput(Unit) {
                        detectYAxisScaleDrag(
                            onDragStart = { isDraggingYAxis = true },
                            onDragEnd = { isDraggingYAxis = false },
                            onVerticalDragZoom = { factor ->
                                yZoomScale = (yZoomScale * factor).coerceIn(MIN_Y_AXIS_ZOOM, MAX_Y_AXIS_ZOOM)
                            }
                        )
                    }
                    .pointerInput(Unit) {
                        detectYAxisDoubleTapReset {
                            yZoomScale = 1f
                            yPanFraction = 0f
                        }
                    }
            )
        }

        if (scrollable || showYLabels) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 10.dp, top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ChartHistoryLoadingBadge(visible = isLoadingOlderHistory)
                ChartZoomResetBadge(
                    visible = abs(xZoomScale - 1f) > 0.02f || isYPanActive,
                    onReset = {
                        xZoomScale = 1f
                        yZoomScale = 1f
                        yPanFraction = 0f
                    }
                )
            }
        }
    }
}

@Composable
private fun LineChartPulseOverlay(
    dataCount: Int,
    latestPrice: Double,
    graphColor: Color,
    pointFillColor: Color,
    showHighLowCallouts: Boolean,
    maxCalloutHeightPx: Float,
    minCalloutHeightPx: Float,
    hasDistinctMinMax: Boolean,
    volumeRevealProgress: Float,
    rsiRevealProgress: Float,
    showXLabels: Boolean,
    xLabelHeightPx: Float?,
    rightContentAnchorInsetPx: Float,
    contentScaleFactor: Float,
    allowTrailingCenterScroll: Boolean,
    displayMin: Double,
    actualDiff: Double,
    safeRange: Double,
    enterProgressProvider: () -> Float,
    scrollBackProvider: () -> Float,
    modifier: Modifier = Modifier
) {
    val pulseTransition = rememberInfiniteTransition(label = "latestPointPulse")
    val pulseProgressState = pulseTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "latestPointPulseRipple"
    )
    val pulseCoreAlphaState = pulseTransition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "latestPointPulseCore"
    )

    Canvas(modifier = modifier) {
        val enterProgress = enterProgressProvider()
        val elementsAlpha = ((enterProgress - 0.45f) / 0.55f).coerceIn(0f, 1f)
        if (elementsAlpha <= 0.02f) return@Canvas

        val canvasWidth = size.width
        val canvasHeight = size.height
        val usableSpan = (canvasWidth - rightContentAnchorInsetPx).coerceAtLeast(1f)
        val virtualWidth = usableSpan * contentScaleFactor
        val canvasMinScroll = computeMinScrollBackPx(
            usableSpanPx = usableSpan,
            allowTrailingScroll = allowTrailingCenterScroll
        )
        val canvasMaxScroll = (virtualWidth - usableSpan).coerceAtLeast(0f)
        val effectiveBack = scrollBackProvider().coerceIn(canvasMinScroll, canvasMaxScroll)
        val virtualLeftPx = (canvasWidth - rightContentAnchorInsetPx) + effectiveBack - virtualWidth

        val dotRadiusPx = 4.5.dp.toPx()
        val calloutGapPx = 5.dp.toPx()
        val paddingTop = if (showHighLowCallouts && maxCalloutHeightPx > 0f) {
            maxCalloutHeightPx + dotRadiusPx + calloutGapPx + 4.dp.toPx()
        } else {
            12.dp.toPx()
        }
        val xAxisTopGap = 6.dp.toPx()
        val bottomPadding = 4.dp.toPx()
        val xLabelHeight = if (showXLabels) xLabelHeightPx ?: 14.dp.toPx() else 0f
        val reservedXAxisBottom = if (showXLabels) xAxisTopGap + xLabelHeight + bottomPadding else bottomPadding
        val bottomCalloutReserve = if (showHighLowCallouts && minCalloutHeightPx > 0f && hasDistinctMinMax) {
            minCalloutHeightPx + dotRadiusPx + calloutGapPx + 4.dp.toPx()
        } else {
            0f
        }
        val availablePlotHeight = (canvasHeight - paddingTop - reservedXAxisBottom).coerceAtLeast(1f)
        val hasVolumePane = volumeRevealProgress > 0.01f
        val hasRsiPane = rsiRevealProgress > 0.01f
        val activeSubPanesWeight = (if (hasVolumePane) volumeRevealProgress else 0f) +
            (if (hasRsiPane) rsiRevealProgress else 0f)
        val twoPaneBlend = (activeSubPanesWeight - 1f).coerceIn(0f, 1f)
        val subPaneRatio = 0.23f - (0.04f * twoPaneBlend)
        val subPaneMinHeight = 32.dp.toPx() - (4.dp.toPx() * twoPaneBlend)
        val singleSubPaneHeight = (availablePlotHeight * subPaneRatio).coerceAtLeast(subPaneMinHeight)
        val rsiPaneHeight = if (hasRsiPane) singleSubPaneHeight * rsiRevealProgress else 0f
        val volumePaneHeight = if (hasVolumePane) singleSubPaneHeight * volumeRevealProgress else 0f
        val betweenSubPanesGap = if (hasVolumePane && hasRsiPane) {
            6.dp.toPx() * minOf(volumeRevealProgress, rsiRevealProgress)
        } else {
            0f
        }
        val xAxisToSubPaneGap = if (hasVolumePane || hasRsiPane) {
            4.dp.toPx() * maxOf(volumeRevealProgress, rsiRevealProgress)
        } else {
            0f
        }
        val totalSubPanesHeight = volumePaneHeight + rsiPaneHeight + betweenSubPanesGap + xAxisToSubPaneGap
        val xAxisBandBottom = (canvasHeight - totalSubPanesHeight).coerceAtLeast(paddingTop + reservedXAxisBottom)
        val pricePlotLimitBottom = (xAxisBandBottom - reservedXAxisBottom).coerceAtLeast(paddingTop + 1f)
        val plotBottom = (pricePlotLimitBottom - bottomCalloutReserve)
            .coerceAtLeast(paddingTop + 1f)
        val usableHeight = plotBottom - paddingTop

        val latestX = if (dataCount <= 1) {
            usableSpan / 2f
        } else {
            virtualLeftPx + virtualWidth
        }
        val ratio = if (actualDiff <= 0.0) 0.5f else ((latestPrice - displayMin) / safeRange).toFloat()
        val targetY = paddingTop + usableHeight * (1f - ratio)
        val latestY = plotBottom - (plotBottom - targetY) * enterProgress

        val haloMaxRadius = 9.5.dp.toPx()
        val haloMinRadius = 3.5.dp.toPx()
        val plotClipBottom = pricePlotLimitBottom.coerceAtLeast(plotBottom)
        if (latestX in (-haloMaxRadius)..(canvasWidth + haloMaxRadius) &&
            latestY in 0f..plotClipBottom
        ) {
            val pulseProgress = pulseProgressState.value
            val currentHaloRadius = haloMinRadius + (haloMaxRadius - haloMinRadius) * pulseProgress
            val currentHaloAlpha = (1f - pulseProgress) * 0.36f * elementsAlpha
            drawCircle(
                color = graphColor.copy(alpha = currentHaloAlpha),
                radius = currentHaloRadius,
                center = Offset(latestX, latestY),
                style = Fill
            )
            drawCircle(
                color = pointFillColor.copy(alpha = elementsAlpha),
                radius = 4.2.dp.toPx(),
                center = Offset(latestX, latestY),
                style = Fill
            )
            drawCircle(
                color = graphColor.copy(alpha = pulseCoreAlphaState.value * elementsAlpha),
                radius = 3.0.dp.toPx(),
                center = Offset(latestX, latestY),
                style = Fill
            )
        }
    }
}

@ThemePreviews
@Composable
private fun LineChartComposePreview() {
    DSMTheme {
        Surface(color = MaterialTheme.colorScheme.primary) {
            LineChartCompose(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(),
                data = listOf(
                    DataPoint("10/10/2010", 34100.0, "10:00", "$34,100.00"),
                    DataPoint("10/10/2010", 34450.0, "12:00", "$34,450.00"),
                    DataPoint("10/10/2010", 34200.0, "14:00", "$34,200.00"),
                    DataPoint("10/10/2010", 33900.0, "16:00", "$33,900.00"),
                    DataPoint("10/10/2010", 34300.0, "18:00", "$34,300.00"),
                    DataPoint("10/10/2010", 34800.0, "20:00", "$34,800.00"),
                    DataPoint("10/10/2010", 34600.0, "22:00", "$34,600.00"),
                    DataPoint("10/10/2010", 35200.0, "00:00", "$35,200.00"),
                ),
                graphColor = Color(0xFF12A86E),
                showDashedLine = false,
                showYLabels = true
            )
        }
    }
}
