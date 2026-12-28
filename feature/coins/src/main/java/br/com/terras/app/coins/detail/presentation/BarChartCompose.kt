package br.com.terras.app.coins.detail.presentation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.ScrollableDefaults
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberScrollableState
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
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
import br.com.terras.app.cryptotrend.core.dsm.R
import br.com.terras.app.coins.detail.domain.ChartIndicatorOverlayData
import br.com.terras.app.coins.detail.domain.ChartLiquidityWallsOverlay
import br.com.terras.app.coins.detail.domain.ChartRsiOverlayData
import br.com.terras.app.coins.detail.domain.ChartTechnicalIndicatorCalculator
import br.com.terras.app.coins.detail.domain.ChartTradeMarkerVO
import br.com.terras.app.coins.detail.domain.ChartVolumeOverlayData
import br.com.terras.app.coins.detail.domain.model.CoinDetailVO
import br.com.terras.app.simbot.domain.SimBotChartOverlay
import br.com.terras.app.coins.detail.domain.model.DataPoint
import br.com.terras.app.common.formatAxisMoney
import br.com.terras.app.common.formatLivePrice
import br.com.terras.app.common.formatMoney
import br.com.terras.app.common.formatPercentage
import br.com.terras.app.common.toChartAxisTime
import br.com.terras.app.common.toChartDay
import br.com.terras.app.common.toChartHour
import br.com.terras.app.common.toFormatDate
import br.com.terras.app.dsm.ui.annotation.ThemePreviews
import br.com.terras.app.dsm.ui.theme.DSMTheme
import br.com.terras.app.dsm.ui.theme.LocalIsDarkTheme
import br.com.terras.app.dsm.ui.theme.MoneyFontFamily
import br.com.terras.app.dsm.ui.theme.asMoneyStyle
import java.time.ZoneId
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private class CandleMarkerPositionHolder {
    var items: List<PositionedChartTradeMarker> = emptyList()
}

data class CandlePoint(
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val date: String,
    val priceLabel: String = "",
    val xLabel: String = "",
    val hourLabel: String = "",
    val dayLabel: String = "",
    val startTimestampMillis: Long = 0L,
    val endTimestampMillis: Long = 0L,
    val volume: Double = 0.0
) {
    val isUp: Boolean get() = close >= open
}

fun List<DataPoint>.toCandlePoints(
    targetCount: Int = 48,
    candleIntervalMs: Long? = null,
    zoneId: ZoneId = ZoneId.systemDefault()
): List<CandlePoint> {
    if (isEmpty()) return emptyList()
    val normalizedVolumes = ChartTechnicalIndicatorCalculator.normalizeVolumeSeries(
        volumes = map { it.volume },
        prices = map { it.y }
    )
    if (candleIntervalMs != null && candleIntervalMs > 0L && any { it.timestampMillis > 0L }) {
        return toTimeBucketedCandlePoints(
            normalizedVolumes = normalizedVolumes,
            candleIntervalMs = candleIntervalMs,
            zoneId = zoneId
        )
    }
    if (size <= targetCount) {
        return mapIndexed { index, dp ->
            val prev = getOrNull(index - 1)
            val prevPrice = prev?.y ?: dp.y
            val open = dp.open?.takeIf { it.isFinite() && it > 0.0 } ?: prevPrice
            val close = dp.y
            val realHigh = dp.high?.takeIf { it.isFinite() && it > 0.0 }
            val realLow = dp.low?.takeIf { it.isFinite() && it > 0.0 }
            val high = if (realHigh != null) maxOf(realHigh, open, close) else maxOf(open, close) * 1.0015
            val low = if (realLow != null) minOf(realLow, open, close) else minOf(open, close) * 0.9985
            val pointVolume = normalizedVolumes.getOrElse(index) { 0.0 }
            CandlePoint(
                open = open,
                high = high,
                low = low,
                close = close,
                date = dp.date,
                priceLabel = dp.yLabel ?: dp.y.formatMoney(),
                xLabel = dp.xLabel?.takeIf { it.isNotBlank() } ?: dp.date,
                hourLabel = dp.hourLabel.ifBlank { dp.xLabel.orEmpty() }.ifBlank { dp.date },
                dayLabel = dp.dayLabel.ifBlank { dp.date },
                startTimestampMillis = prev?.timestampMillis ?: dp.timestampMillis,
                endTimestampMillis = dp.timestampMillis,
                volume = pointVolume
            )
        }
    }

    val isPurePerCandleSeries = all { it.open != null }
    val result = ArrayList<CandlePoint>(targetCount)
    var previousClose: Double? = null
    for (bucketIndex in 0 until targetCount) {
        val start = (bucketIndex * size) / targetCount
        val endExclusive = (((bucketIndex + 1) * size) / targetCount).coerceAtLeast(start + 1).coerceAtMost(size)
        if (start >= size) break

        val firstPoint = this[start]
        val lastPoint = this[endExclusive - 1]
        val open = firstPoint.open?.takeIf { it.isFinite() && it > 0.0 } ?: previousClose ?: firstPoint.y
        val close = lastPoint.y
        var maxPrice = max(open, close)
        var minPrice = min(open, close)
        var volumeMax = 0.0
        var volumeSum = 0.0
        var volumeCount = 0
        for (i in start until endExclusive) {
            val pt = this[i]
            val ptHigh = pt.high?.takeIf { it.isFinite() && it > 0.0 } ?: pt.y
            val ptLow = pt.low?.takeIf { it.isFinite() && it > 0.0 } ?: pt.y
            if (ptHigh > maxPrice) maxPrice = ptHigh
            if (ptLow < minPrice) minPrice = ptLow
            if (pt.y > maxPrice) maxPrice = pt.y
            if (pt.y < minPrice) minPrice = pt.y
            val v = normalizedVolumes.getOrElse(i) { 0.0 }
            if (v > 0.0 && v.isFinite()) {
                if (v > volumeMax) volumeMax = v
                volumeSum += v
                volumeCount++
            }
        }

        if (maxPrice == minPrice) {
            maxPrice *= 1.0015
            minPrice *= 0.9985
        }
        val bucketVolume = if (volumeCount > 0) {
            if (isPurePerCandleSeries) {
                volumeSum
            } else {
                val relativeRange = ((maxPrice - minPrice) / close.coerceAtLeast(1e-9)).coerceIn(0.0, 0.08)
                val activityFactor = 1.0 + (relativeRange * 0.35)
                volumeMax * activityFactor
            }
        } else {
            result.lastOrNull()?.volume
                ?: ((maxPrice - minPrice).coerceAtLeast(close * 0.002)) * 120.0
        }

        result.add(
            CandlePoint(
                open = open,
                high = maxPrice,
                low = minPrice,
                close = close,
                date = lastPoint.date,
                priceLabel = lastPoint.yLabel ?: close.formatMoney(),
                xLabel = lastPoint.xLabel?.takeIf { it.isNotBlank() } ?: lastPoint.date,
                hourLabel = lastPoint.hourLabel.ifBlank { lastPoint.xLabel.orEmpty() }.ifBlank { lastPoint.date },
                dayLabel = lastPoint.dayLabel.ifBlank { lastPoint.date },
                startTimestampMillis = firstPoint.timestampMillis,
                endTimestampMillis = lastPoint.timestampMillis,
                volume = bucketVolume
            )
        )
        previousClose = close
    }
    return result
}

private fun List<DataPoint>.toTimeBucketedCandlePoints(
    normalizedVolumes: List<Double>,
    candleIntervalMs: Long,
    zoneId: ZoneId
): List<CandlePoint> {
    val indexedTimestamped = mapIndexedNotNull { index, dp ->
        if (dp.timestampMillis > 0L) {
            dp to normalizedVolumes.getOrElse(index) { 0.0 }
        } else {
            null
        }
    }.sortedBy { it.first.timestampMillis }
    if (indexedTimestamped.isEmpty()) return emptyList()

    val buckets = LinkedHashMap<Long, MutableList<Pair<DataPoint, Double>>>()
    for (entry in indexedTimestamped) {
        val bucketStart = DaysOfChart.alignTimestampToCandleBucket(
            timestampMillis = entry.first.timestampMillis,
            candleIntervalMs = candleIntervalMs,
            zoneId = zoneId
        )
        buckets.getOrPut(bucketStart) { ArrayList(4) }.add(entry)
    }
    if (buckets.isEmpty()) return emptyList()

    val firstBucketStart = buckets.keys.first()
    val lastBucketStart = buckets.keys.last()
    val spanHours = ((lastBucketStart - firstBucketStart).coerceAtLeast(0L) + candleIntervalMs) / 3_600_000L

    val result = ArrayList<CandlePoint>(buckets.size)
    var previousClose: Double? = null
    for ((bucketStart, entries) in buckets) {
        val firstPoint = entries.first().first
        val lastPoint = entries.last().first
        val open = firstPoint.open?.takeIf { it.isFinite() && it > 0.0 } ?: previousClose ?: firstPoint.y
        val close = lastPoint.y
        var maxPrice = max(open, close)
        var minPrice = min(open, close)
        var hasRealOhlc = false
        var volumeMax = 0.0
        var volumeSum = 0.0
        var volumeCount = 0
        var allPerCandleOhlcv = true

        for ((pt, vol) in entries) {
            if (pt.open == null) allPerCandleOhlcv = false
            val realHigh = pt.high?.takeIf { it.isFinite() && it > 0.0 }
            val realLow = pt.low?.takeIf { it.isFinite() && it > 0.0 }
            if (realHigh != null || realLow != null) hasRealOhlc = true
            val ptHigh = realHigh ?: pt.y
            val ptLow = realLow ?: pt.y
            if (ptHigh > maxPrice) maxPrice = ptHigh
            if (ptLow < minPrice) minPrice = ptLow
            if (pt.y > maxPrice) maxPrice = pt.y
            if (pt.y < minPrice) minPrice = pt.y
            if (vol > 0.0 && vol.isFinite()) {
                if (vol > volumeMax) volumeMax = vol
                volumeSum += vol
                volumeCount++
            }
        }

        if (maxPrice == minPrice && !hasRealOhlc) {
            maxPrice *= 1.0015
            minPrice *= 0.9985
        }
        val bucketVolume = if (volumeCount > 0) {
            if (allPerCandleOhlcv) {
                volumeSum
            } else {
                val relativeRange = ((maxPrice - minPrice) / close.coerceAtLeast(1e-9)).coerceIn(0.0, 0.08)
                val activityFactor = 1.0 + (relativeRange * 0.35)
                volumeMax * activityFactor
            }
        } else {
            result.lastOrNull()?.volume
                ?: ((maxPrice - minPrice).coerceAtLeast(close * 0.002)) * 120.0
        }

        val alignedAxisLabel = bucketStart.toChartAxisTime(spanHours, zoneId)
        val alignedHourLabel = bucketStart.toChartHour(zoneId)
        val alignedDayLabel = bucketStart.toChartDay(zoneId)
        val alignedDate = bucketStart.toFormatDate(zoneId)

        result.add(
            CandlePoint(
                open = open,
                high = maxPrice,
                low = minPrice,
                close = close,
                date = alignedDate,
                priceLabel = lastPoint.yLabel ?: close.formatMoney(),
                xLabel = alignedAxisLabel,
                hourLabel = alignedHourLabel,
                dayLabel = alignedDayLabel,
                startTimestampMillis = bucketStart,
                endTimestampMillis = bucketStart + candleIntervalMs,
                volume = bucketVolume
            )
        )
        previousClose = close
    }
    return result
}

@Composable
fun BarChartCompose(
    modifier: Modifier = Modifier,
    data: List<DataPoint>,
    coinInfo: CoinDetailVO? = null,
    selectedDays: Int = DaysOfChart.DAY.value,
    upColor: Color? = null,
    downColor: Color? = null,
    gridLineColor: Color? = null,
    axisLabelColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    calloutColor: Color = MaterialTheme.colorScheme.surface,
    pointFillColor: Color = MaterialTheme.colorScheme.primary,
    showHighLowCallouts: Boolean = true,
    showLatestPointPulse: Boolean = true,
    showFloatingCard: Boolean = true,
    tradeMarkers: List<ChartTradeMarkerVO> = emptyList(),
    selectedMarkerId: Long? = null,
    onMarkerClick: ((ChartTradeMarkerVO?) -> Unit)? = null,
    candlesOverride: List<CandlePoint>? = null,
    indicatorOverlay: ChartIndicatorOverlayData? = null,
    vwapOverlay: ChartIndicatorOverlayData? = null,
    keltnerOverlay: ChartIndicatorOverlayData? = null,
    fibonacciOverlay: br.com.terras.app.coins.detail.domain.ChartFibonacciOverlayData? = null,
    volumeOverlay: ChartVolumeOverlayData? = null,
    rsiOverlay: ChartRsiOverlayData? = null,
    wallsOverlay: ChartLiquidityWallsOverlay? = null,
    simBotOverlay: SimBotChartOverlay? = null,
    onSelectedCandleIndexChange: ((Int?) -> Unit)? = null,
    isLive: Boolean = false,
    isLoadingOlderHistory: Boolean = false,
    hasMoreOlderHistory: Boolean = false,
    onLoadOlderHistory: (() -> Unit)? = null,
    fxRate: Double = 1.0,
    priceLocale: Locale = Locale.US,
    vsCurrency: String = "usd"
) {
    if (data.isEmpty()) return

    val isDark = LocalIsDarkTheme.current
    val simColorScheme = MaterialTheme.colorScheme
    val effectiveUpColor = upColor ?: if (isDark) Color(0xFF4BFF7A) else Color(0xFF00C853)
    val effectiveDownColor = downColor ?: if (isDark) Color(0xFFFF5A52) else Color(0xFFE04838)
    val effectiveGridLineColor = gridLineColor ?: if (isDark) Color(0x1FFFFFFF) else Color(0x140F172A)
    val markerHolder = remember { CandleMarkerPositionHolder() }

    val resolvedTargetCandleCount = remember(selectedDays) {
        DaysOfChart.resolveTargetCandleCount(selectedDays)
    }
    val resolvedCandleIntervalMs = remember(selectedDays) {
        DaysOfChart.resolveCandleIntervalMs(selectedDays)
    }
    val candles = candlesOverride ?: remember(data, resolvedTargetCandleCount, resolvedCandleIntervalMs) {
        data.toCandlePoints(
            targetCount = resolvedTargetCandleCount,
            candleIntervalMs = resolvedCandleIntervalMs
        )
    }
    if (candles.isEmpty()) return

    val chartStateKey = resolveChartInteractionStateKey(
        coinSymbol = coinInfo?.symbol,
        selectedDays = selectedDays,
        isLive = isLive,
        fallbackFirstTimestampMillis = data.firstOrNull()?.timestampMillis
    )

    var selectedIndex by remember(chartStateKey) { mutableStateOf<Int?>(null) }
    var lastObservedFirstCandleTs by remember(chartStateKey) {
        mutableStateOf(candles.firstOrNull()?.startTimestampMillis)
    }
    var lastObservedCandleCount by remember(chartStateKey) {
        mutableIntStateOf(candles.size)
    }
    val currentFirstCandleTs = candles.firstOrNull()?.startTimestampMillis
    val prependedCandleDelta = remember(currentFirstCandleTs, candles.size) {
        computePrependedItemCount(
            previousFirstTimestampMillis = lastObservedFirstCandleTs,
            newTimestamps = candles.map { it.startTimestampMillis }
        )
    }
    if (currentFirstCandleTs != lastObservedFirstCandleTs) {
        if (prependedCandleDelta > 0) {
            selectedIndex = selectedIndex?.let { (it + prependedCandleDelta).coerceIn(candles.indices) }
        }
        lastObservedFirstCandleTs = currentFirstCandleTs
    }
    val safeSelectedIndex = selectedIndex?.takeIf { it in candles.indices }
    LaunchedEffect(candles.size) {
        val current = selectedIndex
        if (current != null && current !in candles.indices) {
            selectedIndex = null
        }
    }
    LaunchedEffect(safeSelectedIndex) {
        onSelectedCandleIndexChange?.invoke(safeSelectedIndex)
    }
    val currentCandle = safeSelectedIndex?.let { candles.getOrNull(it) }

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

    var displayedVolumeOverlay by remember { mutableStateOf(volumeOverlay) }
    if (volumeOverlay != null) displayedVolumeOverlay = volumeOverlay
    val isVolumeTargetActive = volumeOverlay != null && volumeOverlay.volumes.isNotEmpty()
    val volumeRevealProgress by animateFloatAsState(
        targetValue = if (isVolumeTargetActive) 1f else 0f,
        animationSpec = tween(durationMillis = 340, easing = FastOutSlowInEasing),
        visibilityThreshold = 0.002f,
        label = "barVolumeRevealProgress",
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
        label = "barRsiRevealProgress",
        finishedListener = { finalVal ->
            if (finalVal <= 0.01f && !isRsiTargetActive) {
                displayedRsiOverlay = null
            }
        }
    )

    val rawCandlesMin = remember(candles) { candles.minOf { it.low } }
    val rawCandlesMax = remember(candles) { candles.maxOf { it.high } }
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
    val allCandlesMin = remember(rawCandlesMin, overlayOverallBounds, vwapOverallBounds, keltnerOverallBounds, wallsOverallBounds) {
        listOfNotNull(
            rawCandlesMin,
            overlayOverallBounds?.first,
            vwapOverallBounds?.first,
            keltnerOverallBounds?.first,
            wallsOverallBounds?.first
        ).min()
    }
    val allCandlesMax = remember(rawCandlesMax, overlayOverallBounds, vwapOverallBounds, keltnerOverallBounds, wallsOverallBounds) {
        listOfNotNull(
            rawCandlesMax,
            overlayOverallBounds?.second,
            vwapOverallBounds?.second,
            keltnerOverallBounds?.second,
            wallsOverallBounds?.second
        ).max()
    }
    val overallRange = remember(allCandlesMin, allCandlesMax) {
        (allCandlesMax - allCandlesMin).let { if (it <= 0.0) 1.0 else it }
    }
    val scaleAnchorMin = remember(chartStateKey) { allCandlesMin }
    val scaleAnchorRange = remember(chartStateKey) { overallRange }

    val candlesPerViewport = 26
    val baseScaleFactor = remember(candles.size) {
        if (candles.size <= candlesPerViewport) 1f
        else candles.size.toFloat() / candlesPerViewport.toFloat()
    }
    var xZoomScale by remember(chartStateKey) { mutableFloatStateOf(1f) }
    var yZoomScale by remember(chartStateKey) { mutableFloatStateOf(1f) }
    var yPanFraction by remember(chartStateKey) { mutableFloatStateOf(0f) }
    var isDraggingYAxis by remember { mutableStateOf(false) }
    val isYPanActive = abs(yZoomScale - 1f) > 0.02f || abs(yPanFraction) > 0.005f

    val minXZoom = remember(baseScaleFactor) { (1f / baseScaleFactor).coerceAtMost(1f) }
    val contentScaleFactor = (baseScaleFactor * xZoomScale).coerceIn(1f, baseScaleFactor * MAX_X_AXIS_ZOOM)

    val gridLineCount = 5
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer(cacheSize = 64)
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
    val calloutTextStyle = remember(calloutColor) {
        TextStyle(
            color = calloutColor,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = MoneyFontFamily,
            fontFeatureSettings = "tnum"
        )
    }

    val lastCandle = candles.last()
    val latestCandleColor = if (lastCandle.isUp) effectiveUpColor else effectiveDownColor
    val latestPriceBadgeTextColor = remember(latestCandleColor) {
        latestPriceBadgeContentColor(latestCandleColor)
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
    val latestPriceText = remember(lastCandle.close, fxRate, priceLocale) {
        (lastCandle.close * fxRate).formatAxisMoney(priceLocale)
    }
    val latestPriceBadgeLayout = remember(latestPriceText, latestPriceBadgeTextStyle) {
        textMeasurer.measure(text = latestPriceText, style = latestPriceBadgeTextStyle)
    }

    val rightReferenceLabels = remember(allCandlesMin, allCandlesMax, fxRate, priceLocale) {
        (0 until gridLineCount).map { i ->
            val fraction = 1.0 - (i.toDouble() / (gridLineCount - 1))
            ((allCandlesMin + (allCandlesMax - allCandlesMin) * fraction) * fxRate).formatAxisMoney(priceLocale)
        }
    }
    val maxYLabelWidthPx = remember(rightReferenceLabels, yAxisTextStyle, latestPriceBadgeLayout) {
        val maxAxisWidth = rightReferenceLabels.maxOfOrNull { label ->
            textMeasurer.measure(text = label, style = yAxisTextStyle).size.width
        }?.toFloat() ?: 0f
        maxOf(maxAxisWidth, latestPriceBadgeLayout.size.width.toFloat() + 6f)
    }

    val yLabelEndInsetPx = with(density) { 8.dp.toPx() }
    val trailingPointMarginPx = with(density) { 12.dp.toPx() }
    val chartLeftPx = 0f
    val rightContentAnchorInsetPx = maxYLabelWidthPx + yLabelEndInsetPx + trailingPointMarginPx
    val reservedRightDp = with(density) { (maxYLabelWidthPx + yLabelEndInsetPx + 4.dp.toPx()).toDp() }

    var canvasWidthPx by remember { mutableIntStateOf(0) }
    var canvasHeightPx by remember { mutableIntStateOf(0) }
    val viewportWidthPx = canvasWidthPx.toFloat().coerceAtLeast(1f)
    val usableHeightForPanPx = (canvasHeightPx * 0.78f).coerceAtLeast(1f)
    val usableSpanPx = (viewportWidthPx - rightContentAnchorInsetPx).coerceAtLeast(1f)
    val totalContentWidthPx = usableSpanPx * contentScaleFactor
    val allowTrailingCenterScroll = candles.size > 1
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

    // scrollBackPx = 0f anchors newest candles at chartRight; positive scrolls into history, negative centers the newest candle
    var scrollBackPx by remember(chartStateKey) { mutableFloatStateOf(0f) }
    val currentCandles by rememberUpdatedState(candles)
    val currentScrollBackPx by rememberUpdatedState(scrollBackPx)
    val currentHasMoreOlderHistory by rememberUpdatedState(hasMoreOlderHistory)
    val currentIsLoadingOlderHistory by rememberUpdatedState(isLoadingOlderHistory)
    val currentOnLoadOlderHistory by rememberUpdatedState(onLoadOlderHistory)

    if (candles.size != lastObservedCandleCount) {
        val prevCount = lastObservedCandleCount
        if (prependedCandleDelta > 0 && prevCount in 1 until candlesPerViewport && candles.size > candlesPerViewport && scrollBackPx > 0f) {
            val prevSlot = (usableSpanPx * xZoomScale) / prevCount.toFloat()
            val nextSlot = (usableSpanPx * xZoomScale) / candlesPerViewport.toFloat()
            if (prevSlot > 0f) {
                scrollBackPx = (scrollBackPx * (nextSlot / prevSlot)).coerceIn(minScrollPx, maxScrollPx)
            }
        }
        lastObservedCandleCount = candles.size
    }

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

    val visibleCandleRange by remember(candles, totalContentWidthPx, viewportWidthPx, minScrollPx, maxScrollPx) {
        derivedStateOf {
            if (candles.size <= 1 || totalContentWidthPx <= 0f) {
                0..candles.lastIndex
            } else {
                val effectiveBack = scrollBackPx.coerceIn(minScrollPx, maxScrollPx)
                val scrollFromLeft = (maxScrollPx - effectiveBack).coerceAtLeast(0f)
                val slot = totalContentWidthPx / candles.size
                val startIdx = (scrollFromLeft / slot).toInt().coerceIn(0, candles.lastIndex)
                val endIdx = ((scrollFromLeft + viewportWidthPx) / slot).toInt().coerceIn(startIdx, candles.lastIndex)
                startIdx..endIdx
            }
        }
    }

    val maxCandleIndex = remember(candles, visibleCandleRange) {
        visibleCandleRange.maxByOrNull { candles[it].high } ?: 0
    }
    val minCandleIndex = remember(candles, visibleCandleRange) {
        visibleCandleRange.minByOrNull { candles[it].low } ?: 0
    }
    val overallMin = remember(candles, minCandleIndex) { candles[minCandleIndex].low }
    val overallMax = remember(candles, maxCandleIndex) { candles[maxCandleIndex].high }

    val visibleOverlayBounds = remember(indicatorOverlay, visibleCandleRange) {
        indicatorOverlay?.minMaxInRange(visibleCandleRange.first, visibleCandleRange.last)
    }
    val visibleVwapBounds = remember(vwapOverlay, visibleCandleRange) {
        vwapOverlay?.minMaxInRange(visibleCandleRange.first, visibleCandleRange.last)
    }
    val visibleKeltnerBounds = remember(keltnerOverlay, visibleCandleRange) {
        keltnerOverlay?.minMaxInRange(visibleCandleRange.first, visibleCandleRange.last)
    }
    val visibleMinForScale = listOfNotNull(
        overallMin,
        visibleOverlayBounds?.first,
        visibleVwapBounds?.first,
        visibleKeltnerBounds?.first,
        wallsOverallBounds?.first
    ).min()
    val visibleMaxForScale = listOfNotNull(
        overallMax,
        visibleOverlayBounds?.second,
        visibleVwapBounds?.second,
        visibleKeltnerBounds?.second,
        wallsOverallBounds?.second
    ).max()

    LaunchedEffect(
        visibleCandleRange.first,
        hasMoreOlderHistory,
        isLoadingOlderHistory,
        currentFirstCandleTs
    ) {
        if (hasMoreOlderHistory &&
            !isLoadingOlderHistory &&
            scrollBackPx > 1f &&
            visibleCandleRange.first <= LEFT_EDGE_HISTORY_TRIGGER_ITEMS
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
        label = "candleYMinNorm"
    )
    val animatedMaxNorm by animateFloatAsState(
        targetValue = targetMaxNorm,
        animationSpec = tween(durationMillis = 160),
        visibilityThreshold = 0.0005f,
        label = "candleYMaxNorm"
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
    val priceRange = zoomedYBounds.safeRange

    val yTickLabels = remember(displayMin, actualDiff, fxRate, priceLocale) {
        (0 until gridLineCount).map { i ->
            val fraction = 1.0 - (i.toDouble() / (gridLineCount - 1))
            ((displayMin + actualDiff * fraction) * fxRate).formatAxisMoney(priceLocale)
        }
    }

    val xTickIndices = remember(candles, contentScaleFactor) {
        val count = candles.size
        if (count <= 1) listOf(0)
        else {
            val tickCount = min(count, (4 * contentScaleFactor).roundToInt().coerceAtLeast(4))
            (0 until tickCount).map { tick ->
                ((tick.toFloat() / (tickCount - 1)) * (count - 1)).toInt()
            }.distinct()
        }
    }

    val yLabelLayouts = remember(yTickLabels, yAxisTextStyle) {
        yTickLabels.map { label ->
            textMeasurer.measure(text = label, style = yAxisTextStyle)
        }
    }
    val xLabelLayouts = remember(candles, xTickIndices, axisTextStyle) {
        xTickIndices.mapNotNull { index ->
            val label = candles[index].xLabel
            if (label.isBlank()) null
            else index to textMeasurer.measure(text = label, style = axisTextStyle)
        }
    }
    val maxCalloutLayout = remember(overallMax, calloutTextStyle, showHighLowCallouts, fxRate, priceLocale) {
        if (showHighLowCallouts) textMeasurer.measure(text = (overallMax * fxRate).formatMoney(priceLocale), style = calloutTextStyle)
        else null
    }
    val minCalloutLayout = remember(overallMin, calloutTextStyle, showHighLowCallouts, fxRate, priceLocale) {
        if (showHighLowCallouts) textMeasurer.measure(text = (overallMin * fxRate).formatMoney(priceLocale), style = calloutTextStyle)
        else null
    }

    val gridDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(12f, 12f), 0f) }
    val selectedDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f) }
    val xLabelMaxHeightPx = remember(xLabelLayouts) {
        xLabelLayouts.maxOfOrNull { it.second.size.height }?.toFloat()
    }
    val tapThresholdPx = with(density) { 24.dp.toPx() }

    BoxWithConstraints(modifier = modifier) {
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

        Canvas(
            modifier = scrollModifier
                .pointerInput(Unit) {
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
                .pointerInput(Unit) {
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
                .pointerInput(chartStateKey, rightContentAnchorInsetPx, tradeMarkers, selectedMarkerId, tapThresholdPx) {
                    detectTapGestures(
                        onTap = { offset ->
                            val tappedCandles = currentCandles
                            if (tappedCandles.isEmpty()) return@detectTapGestures
                            if (tradeMarkers.isNotEmpty() && onMarkerClick != null) {
                                val hit = findNearestTradeMarker(
                                    tapOffset = offset,
                                    positionedMarkers = markerHolder.items,
                                    maxDistancePx = tapThresholdPx
                                )
                                if (hit != null) {
                                    selectedIndex = null
                                    onMarkerClick(if (hit.transactionId == selectedMarkerId) null else hit)
                                    return@detectTapGestures
                                } else if (selectedMarkerId != null) {
                                    onMarkerClick(null)
                                }
                            }
                            val chartRightPx = size.width.toFloat().coerceAtLeast(1f)
                            val usableSpan = (chartRightPx - rightContentAnchorInsetPx).coerceAtLeast(1f)
                            val virtualWidth = usableSpan * currentContentScaleFactor
                            val canvasMinScroll = computeMinScrollBackPx(
                                usableSpanPx = usableSpan,
                                allowTrailingScroll = tappedCandles.size > 1
                            )
                            val canvasMaxScroll = (virtualWidth - usableSpan).coerceAtLeast(0f)
                            val effectiveBack = currentScrollBackPx.coerceIn(canvasMinScroll, canvasMaxScroll)
                            val virtualLeft = (chartRightPx - rightContentAnchorInsetPx) + effectiveBack - virtualWidth
                            val rawContentX = offset.x - virtualLeft
                            if (rawContentX < 0f || rawContentX > virtualWidth) {
                                selectedIndex = null
                                return@detectTapGestures
                            }
                            val slotWidth = virtualWidth / tappedCandles.size
                            val index = (rawContentX / slotWidth).toInt().coerceIn(0, tappedCandles.lastIndex)
                            selectedIndex = if (selectedIndex == index) null else index
                        }
                    )
                }
        ) {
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

            val dotRadiusPx = 3.5.dp.toPx()
            val calloutGapPx = 4.dp.toPx()
            val paddingTop = if (showHighLowCallouts && maxCalloutLayout != null) {
                maxCalloutLayout.size.height + dotRadiusPx + calloutGapPx + 4.dp.toPx()
            } else {
                12.dp.toPx()
            }
            val xAxisTopGap = 6.dp.toPx()
            val bottomPadding = 4.dp.toPx()
            val xLabelHeight = xLabelMaxHeightPx ?: 14.dp.toPx()
            val reservedXAxisBottom = xAxisTopGap + xLabelHeight + bottomPadding
            val showMinCallout = showHighLowCallouts && minCalloutLayout != null && (overallMax != overallMin || minCandleIndex != maxCandleIndex)
            val bottomCalloutReserve = if (showMinCallout) {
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
            val chartBottom = (pricePlotLimitBottom - bottomCalloutReserve).coerceAtLeast(paddingTop + 1f)
            val usableHeight = chartBottom - paddingTop

            // 1. Draw full-width horizontal dashed grid lines
            val gridStrokeWidth = 1.dp.toPx()
            for (i in 0 until gridLineCount) {
                val y = paddingTop + (usableHeight / (gridLineCount - 1)) * i
                drawLine(
                    color = effectiveGridLineColor,
                    start = Offset(chartLeftPx, y),
                    end = Offset(chartRight, y),
                    strokeWidth = gridStrokeWidth,
                    pathEffect = gridDashEffect
                )
            }

            // 2. Draw clipped horizontally scrollable candles, callouts, markers, and X-axis timestamps
            val slotWidth = virtualWidth / candles.size
            val candleBodyWidth = (slotWidth * 0.74f).coerceIn(2.dp.toPx(), 16.dp.toPx())
            val cornerRadius = CornerRadius(2.5.dp.toPx(), 2.5.dp.toPx())
            val wickStrokeWidth = 1.5.dp.toPx()

            fun priceToY(price: Double): Float {
                val ratio = if (actualDiff <= 0.0) 0.5f else ((price - displayMin) / priceRange).toFloat()
                return paddingTop + usableHeight * (1f - ratio)
            }

            fun candleCenterX(index: Int): Float = virtualLeftPx + slotWidth * index + (slotWidth / 2f)

            val plotClipBottom = pricePlotLimitBottom.coerceAtLeast(chartBottom)
            val drawStart = (visibleCandleRange.first - 1).coerceAtLeast(0)
            val drawEnd = (visibleCandleRange.last + 1).coerceAtMost(candles.lastIndex)
            val activeOverlay = displayedIndicatorOverlay
            val overlayProgress = overlayRevealAnim.value
            val activeVwapOverlay = displayedVwapOverlay
            val vwapProgress = vwapRevealAnim.value
            val activeWallsOverlay = displayedWallsOverlay
            val wallsProgress = wallsRevealAnim.value
            clipRect(
                left = chartLeftPx,
                top = 0f,
                right = chartRight,
                bottom = plotClipBottom
            ) {

                if (activeWallsOverlay != null && wallsProgress > 0.01f) {
                    drawChartLiquidityWallsOverlay(
                        wallsOverlay = activeWallsOverlay,
                        minVisiblePrice = displayMin,
                        maxVisiblePrice = displayMax,
                        chartLeftPx = chartLeftPx,
                        chartRightPx = chartRight,
                        plotTopPx = paddingTop,
                        plotBottomPx = chartBottom,
                        priceToY = ::priceToY,
                        textMeasurer = textMeasurer,
                        isDark = isDark,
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
                        indexToX = ::candleCenterX,
                        priceToY = ::priceToY,
                        isDark = isDark,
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
                        indexToX = ::candleCenterX,
                        priceToY = ::priceToY,
                        chartLeftPx = chartLeftPx,
                        chartRightPx = chartRight,
                        chartTopPx = paddingTop,
                        chartBottomPx = chartBottom,
                        isDark = isDark,
                        textMeasurer = textMeasurer,
                        priceFormatter = { (it * fxRate).formatLivePrice(priceLocale) },
                        drawFill = true,
                        drawLines = true,
                        drawLabels = false,
                        alpha = fibProgress
                    )
                }

                if (activeKeltnerOverlay != null && keltnerProgress > 0.01f) {
                    drawChartIndicatorOverlay(
                        overlayData = activeKeltnerOverlay,
                        startIndex = drawStart,
                        endIndex = drawEnd,
                        indexToX = ::candleCenterX,
                        priceToY = ::priceToY,
                        isDark = isDark,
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
                        indexToX = ::candleCenterX,
                        priceToY = ::priceToY,
                        isDark = isDark,
                        revealProgress = vwapProgress,
                        drawBandFill = true,
                        drawLines = false
                    )
                }

                candles.forEachIndexed { index, candle ->
                    val centerX = candleCenterX(index)
                    if (centerX + slotWidth < chartLeftPx || centerX - slotWidth > chartRight) {
                        return@forEachIndexed
                    }
                    val isSelected = safeSelectedIndex == index
                    val candleColor = if (candle.isUp) effectiveUpColor else effectiveDownColor

                    val openY = priceToY(candle.open)
                    val closeY = priceToY(candle.close)
                    val highY = priceToY(candle.high)
                    val lowY = priceToY(candle.low)

                    val bodyTopY = min(openY, closeY)
                    val bodyBottomY = max(openY, closeY)
                    val rawBodyHeight = bodyBottomY - bodyTopY
                    val bodyHeight = max(rawBodyHeight, 4.dp.toPx())

                    if (isSelected) {
                        drawLine(
                            color = candleColor.copy(alpha = 0.25f),
                            start = Offset(centerX, paddingTop),
                            end = Offset(centerX, chartBottom),
                            strokeWidth = 1.5.dp.toPx(),
                            pathEffect = selectedDashEffect
                        )
                    }

                    drawLine(
                        color = candleColor,
                        start = Offset(centerX, highY),
                        end = Offset(centerX, lowY),
                        strokeWidth = wickStrokeWidth
                    )

                    drawRoundRect(
                        color = candleColor,
                        topLeft = Offset(centerX - (candleBodyWidth / 2f), bodyTopY),
                        size = Size(candleBodyWidth, bodyHeight),
                        cornerRadius = cornerRadius
                    )
                }

                if (activeOverlay != null && overlayProgress > 0.01f) {
                    drawChartIndicatorOverlay(
                        overlayData = activeOverlay,
                        startIndex = drawStart,
                        endIndex = drawEnd,
                        indexToX = ::candleCenterX,
                        priceToY = ::priceToY,
                        isDark = isDark,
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
                        indexToX = ::candleCenterX,
                        priceToY = ::priceToY,
                        isDark = isDark,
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
                        indexToX = ::candleCenterX,
                        priceToY = ::priceToY,
                        isDark = isDark,
                        revealProgress = keltnerProgress,
                        drawBandFill = false,
                        drawLines = true
                    )
                }

                if (activeFibOverlay != null && fibProgress > 0.01f) {
                    drawFibonacciOverlay(
                        fibData = activeFibOverlay,
                        indexToX = ::candleCenterX,
                        priceToY = ::priceToY,
                        chartLeftPx = chartLeftPx,
                        chartRightPx = chartRight,
                        chartTopPx = paddingTop,
                        chartBottomPx = chartBottom,
                        isDark = isDark,
                        textMeasurer = textMeasurer,
                        priceFormatter = { (it * fxRate).formatLivePrice(priceLocale) },
                        drawFill = false,
                        drawLines = false,
                        drawLabels = true,
                        alpha = fibProgress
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
                        plotBottomPx = chartBottom,
                        priceToY = ::priceToY,
                        textMeasurer = textMeasurer,
                        isDark = isDark,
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
                        plotBottomPx = chartBottom,
                        yAxisReservedWidthPx = maxYLabelWidthPx + yLabelEndInsetPx + 14.dp.toPx(),
                        priceToY = ::priceToY,
                        textMeasurer = textMeasurer,
                        entryColor = simColorScheme.inversePrimary,
                        stopColor = simColorScheme.error,
                        targetColor = simColorScheme.scrim,
                        pillFillColor = simColorScheme.background,
                        fxRate = fxRate,
                        priceLocale = priceLocale
                    )
                }

                if (showHighLowCallouts && candles.isNotEmpty()) {
                    val maxCandle = candles[maxCandleIndex]
                    val maxCenterX = virtualLeftPx + slotWidth * maxCandleIndex + (slotWidth / 2f)
                    val maxY = priceToY(maxCandle.high)
                    val maxRingColor = if (maxCandle.isUp) effectiveUpColor else effectiveDownColor

                    drawCircle(
                        color = pointFillColor,
                        radius = dotRadiusPx,
                        center = Offset(maxCenterX, maxY),
                        style = Fill
                    )
                    drawCircle(
                        color = maxRingColor,
                        radius = dotRadiusPx,
                        center = Offset(maxCenterX, maxY),
                        style = Stroke(width = 2.dp.toPx())
                    )

                    maxCalloutLayout?.let { layout ->
                        val maxAllowedX = (chartRight - layout.size.width - 4.dp.toPx()).coerceAtLeast(chartLeftPx)
                        val labelX = (maxCenterX - layout.size.width / 2f).coerceIn(chartLeftPx + 4.dp.toPx(), maxAllowedX)
                        val labelY = (maxY - dotRadiusPx - calloutGapPx - layout.size.height)
                            .coerceAtLeast(2.dp.toPx())
                        drawText(
                            textLayoutResult = layout,
                            topLeft = Offset(labelX, labelY)
                        )
                    }

                    if (showMinCallout) {
                        val minCandle = candles[minCandleIndex]
                        val minCenterX = virtualLeftPx + slotWidth * minCandleIndex + (slotWidth / 2f)
                        val minY = priceToY(minCandle.low)
                        val minRingColor = if (minCandle.isUp) effectiveUpColor else effectiveDownColor

                        drawCircle(
                            color = pointFillColor,
                            radius = dotRadiusPx,
                            center = Offset(minCenterX, minY),
                            style = Fill
                        )
                        drawCircle(
                            color = minRingColor,
                            radius = dotRadiusPx,
                            center = Offset(minCenterX, minY),
                            style = Stroke(width = 2.dp.toPx())
                        )

                        minCalloutLayout?.let { layout ->
                            val maxAllowedX = (chartRight - layout.size.width - 4.dp.toPx()).coerceAtLeast(chartLeftPx)
                            val labelX = (minCenterX - layout.size.width / 2f).coerceIn(chartLeftPx + 4.dp.toPx(), maxAllowedX)
                            val maxLabelY = (pricePlotLimitBottom - layout.size.height - 2.dp.toPx())
                                .coerceAtLeast(minY)
                            val labelY = (minY + dotRadiusPx + calloutGapPx).coerceAtMost(maxLabelY)
                            drawText(
                                textLayoutResult = layout,
                                topLeft = Offset(labelX, labelY)
                            )
                        }
                    }
                }

                val positionedMarkers = resolveCandleTradeMarkers(
                    candles = candles,
                    markers = tradeMarkers,
                    chartLeftPx = virtualLeftPx,
                    chartWidth = virtualWidth,
                    priceToY = ::priceToY,
                    paddingTop = paddingTop,
                    chartBottom = chartBottom,
                    markerRadiusPx = 6.dp.toPx(),
                    viewportLeftPx = chartLeftPx,
                    viewportRightPx = chartRight
                )
                markerHolder.items = positionedMarkers
                drawTradeMarkers(
                    positionedMarkers = positionedMarkers,
                    plotBottom = chartBottom,
                    pointFillColor = pointFillColor,
                    isDark = isDark,
                    selectedMarkerId = selectedMarkerId,
                    plotTop = paddingTop
                )

                // Pulse is rendered in lightweight BarChartPulseOverlay below so 60-120fps pulse frames never recompose candles or labels
            }

            // 2b. Draw X-axis timestamps directly below the clipped candle plot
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
                    val centerX = virtualLeftPx + slotWidth * index + (slotWidth / 2f)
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

            // 2c. Draw Volume and RSI sub-panes below the X-axis timestamp band
            if (hasVolumePane || hasRsiPane) {
                clipRect(
                    left = chartLeftPx,
                    top = xAxisBandBottom,
                    right = chartRight,
                    bottom = canvasHeight
                ) {
                    if (hasVolumePane) {
                        drawChartVolumeSubPane(
                            volumeData = activeVolOverlay,
                            startIndex = drawStart,
                            endIndex = drawEnd,
                            indexToX = ::candleCenterX,
                            barWidthPx = candleBodyWidth,
                            volTopY = volumeTopY,
                            volBottomY = volumeBottomY,
                            chartLeftPx = chartLeftPx,
                            chartRightPx = chartRight,
                            upColor = effectiveUpColor,
                            downColor = effectiveDownColor,
                            dividerColor = effectiveGridLineColor,
                            isDark = isDark,
                            selectedIndex = safeSelectedIndex,
                            revealProgress = volumeRevealProgress
                        )
                    }

                    if (hasRsiPane) {
                        drawChartRsiSubPane(
                            rsiData = activeRsiOverlay,
                            startIndex = drawStart,
                            endIndex = drawEnd,
                            indexToX = ::candleCenterX,
                            rsiTopY = rsiTopY,
                            rsiBottomY = rsiBottomY,
                            chartLeftPx = chartLeftPx,
                            chartRightPx = chartRight,
                            dividerColor = effectiveGridLineColor,
                            isDark = isDark,
                            revealProgress = rsiRevealProgress,
                            textMeasurer = textMeasurer,
                            axisLabelColor = axisLabelColor,
                            backdropColor = pointFillColor,
                            yLabelEndInsetPx = yLabelEndInsetPx
                        )
                    }
                }
            }

            // 3. Draw fixed right Y-axis price labels in front of the scrolling candles
            val yBackdropWidth = maxYLabelWidthPx + yLabelEndInsetPx + 14.dp.toPx()
            val yBackdropStart = (chartRight - yBackdropWidth).coerceAtLeast(0f)
            val yBackdropBottom = plotClipBottom
            drawRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        Color.Transparent,
                        pointFillColor.copy(alpha = 0.62f),
                        pointFillColor.copy(alpha = 0.86f)
                    ),
                    startX = yBackdropStart,
                    endX = chartRight
                ),
                topLeft = Offset(yBackdropStart, 0f),
                size = Size(chartRight - yBackdropStart, yBackdropBottom)
            )

            if (isDraggingYAxis) {
                drawLine(
                    color = axisLabelColor.copy(alpha = 0.35f),
                    start = Offset(yBackdropStart + 8.dp.toPx(), paddingTop),
                    end = Offset(yBackdropStart + 8.dp.toPx(), chartBottom),
                    strokeWidth = 1.dp.toPx()
                )
            }

            for (i in 0 until gridLineCount) {
                val y = paddingTop + (usableHeight / (gridLineCount - 1)) * i
                val layout = yLabelLayouts[i]
                val labelX = (chartRight - layout.size.width - yLabelEndInsetPx).coerceAtLeast(0f)
                val labelY = (y - layout.size.height / 2f).coerceIn(0f, (plotClipBottom - layout.size.height).coerceAtLeast(0f))
                drawText(
                    textLayoutResult = layout,
                    topLeft = Offset(labelX, labelY)
                )
            }

            // 4. Dotted reference line from latest candle close to highlighted price pill on right Y-axis
            val latestX = candleCenterX(candles.lastIndex)
            val latestY = priceToY(lastCandle.close)
            drawLatestPriceDottedLineAndBadge(
                latestX = latestX,
                latestY = latestY,
                chartLeftPx = chartLeftPx,
                chartRightPx = chartRight,
                paddingTop = paddingTop,
                plotBottom = chartBottom,
                yLabelEndInsetPx = yLabelEndInsetPx,
                badgeTextLayout = latestPriceBadgeLayout,
                accentColor = latestCandleColor
            )
        }

        if (showLatestPointPulse && candles.isNotEmpty()) {
            val showMinCallout = showHighLowCallouts && minCalloutLayout != null && (overallMax != overallMin || minCandleIndex != maxCandleIndex)
            BarChartPulseOverlay(
                candlesCount = candles.size,
                latestClose = lastCandle.close,
                pulseColor = latestCandleColor,
                pointFillColor = pointFillColor,
                showHighLowCallouts = showHighLowCallouts,
                maxCalloutHeightPx = maxCalloutLayout?.size?.height?.toFloat() ?: 0f,
                showMinCallout = showMinCallout,
                minCalloutHeightPx = minCalloutLayout?.size?.height?.toFloat() ?: 0f,
                volumeRevealProgress = if (displayedVolumeOverlay != null && displayedVolumeOverlay!!.volumes.isNotEmpty()) volumeRevealProgress else 0f,
                rsiRevealProgress = if (displayedRsiOverlay != null && displayedRsiOverlay!!.lines.isNotEmpty()) rsiRevealProgress else 0f,
                xLabelHeightPx = xLabelMaxHeightPx,
                rightContentAnchorInsetPx = rightContentAnchorInsetPx,
                contentScaleFactor = contentScaleFactor,
                displayMin = displayMin,
                actualDiff = actualDiff,
                priceRange = priceRange,
                scrollBackProvider = { scrollBackPx },
                modifier = Modifier.fillMaxSize()
            )
        }

        // Interactive right Y-axis scale bar: drag vertically to zoom Y-axis, double-tap to reset
        val yAxisZoomCd = stringResource(R.string.chart_y_axis_zoom_cd)
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .width(maxOf(reservedRightDp + 8.dp, 52.dp))
                .semantics { contentDescription = yAxisZoomCd }
                .testTag("candle_y_axis_zoom_bar")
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

        // Floating Info Card positioned on opposite side of the tapped candle's on-screen position
        val selectedCenterXOnScreen = safeSelectedIndex?.let { idx ->
            val slot = totalContentWidthPx / candles.size
            val effectiveBack = scrollBackPx.coerceIn(minScrollPx, maxScrollPx)
            val virtualLeft = chartLeftPx + usableSpanPx + effectiveBack - totalContentWidthPx
            virtualLeft + slot * idx + (slot / 2f)
        } ?: 0f
        val viewportCenterX = chartLeftPx + viewportWidthPx / 2f
        val isSelectedOnRightHalf = selectedCenterXOnScreen >= viewportCenterX
        val cardAlignment = if (isSelectedOnRightHalf) Alignment.BottomStart else Alignment.BottomEnd

        val activeSubPaneCountForCard = (if (volumeOverlay != null && volumeOverlay.volumes.isNotEmpty()) 1 else 0) +
            (if (rsiOverlay != null && rsiOverlay.lines.isNotEmpty()) 1 else 0)
        val extraSubPaneBottomPadding = when (activeSubPaneCountForCard) {
            2 -> 108.dp
            1 -> 58.dp
            else -> 0.dp
        }

        AnimatedVisibility(
            visible = showFloatingCard && currentCandle != null,
            enter = fadeIn() + scaleIn(initialScale = 0.88f),
            exit = fadeOut() + scaleOut(targetScale = 0.88f),
            modifier = Modifier
                .align(cardAlignment)
                .padding(
                    start = 12.dp,
                    end = reservedRightDp + 4.dp,
                    top = 8.dp,
                    bottom = 36.dp + extraSubPaneBottomPadding
                )
        ) {
            if (currentCandle != null) {
                val variation = if (currentCandle.open != 0.0) {
                    ((currentCandle.close - currentCandle.open) / currentCandle.open) * 100.0
                } else 0.0

                val cardBgColor = Color(0xFF1E222B)
                val cardBorderColor = Color(0xFF323946)
                val labelColor = Color(0xFF9CA3AF)
                val valueColor = Color(0xFFF9FAFB)
                val variationColor = if (currentCandle.isUp) {
                    Color(0xFF4BFF7A)
                } else {
                    Color(0xFFFF6B63)
                }

                val isSubDayCandle = (resolvedCandleIntervalMs ?: 0L) < 24L * 3_600_000L
                val chartSpanMs = if (candles.size >= 2) {
                    (candles.last().endTimestampMillis - candles.first().startTimestampMillis)
                        .coerceAtLeast(0L)
                } else {
                    0L
                }
                val isMultiDayIntraday = isSubDayCandle && chartSpanMs > 24L * 3_600_000L
                val occurrenceLabel = if (isSubDayCandle && !isMultiDayIntraday) {
                    stringResource(R.string.chart_label_time)
                } else {
                    stringResource(R.string.chart_label_date)
                }
                val occurrenceValue = when {
                    !isSubDayCandle -> currentCandle.dayLabel
                    isMultiDayIntraday -> "${currentCandle.dayLabel.take(5)} ${currentCandle.hourLabel}"
                    else -> currentCandle.hourLabel
                }

                Card(
                    shape = RoundedCornerShape(10.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = cardBgColor
                    ),
                    border = BorderStroke(1.dp, cardBorderColor),
                    elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
                    modifier = Modifier
                        .widthIn(min = 145.dp, max = 172.dp)
                        .clickable { selectedIndex = null }
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        CandleInfoRow(
                            label = occurrenceLabel,
                            value = occurrenceValue,
                            labelColor = labelColor,
                            valueColor = valueColor,
                            isBold = true
                        )
                        HorizontalDivider(
                            thickness = 0.5.dp,
                            color = cardBorderColor,
                            modifier = Modifier.padding(vertical = 1.dp)
                        )
                        CandleInfoRow(label = stringResource(R.string.chart_label_open), value = (currentCandle.open * fxRate).formatMoney(priceLocale), labelColor = labelColor, valueColor = valueColor, isMonetary = true)
                        CandleInfoRow(label = stringResource(R.string.chart_label_high), value = (currentCandle.high * fxRate).formatMoney(priceLocale), labelColor = labelColor, valueColor = valueColor, isMonetary = true)
                        CandleInfoRow(label = stringResource(R.string.chart_label_low), value = (currentCandle.low * fxRate).formatMoney(priceLocale), labelColor = labelColor, valueColor = valueColor, isMonetary = true)
                        CandleInfoRow(label = stringResource(R.string.chart_label_close), value = (currentCandle.close * fxRate).formatMoney(priceLocale), labelColor = labelColor, valueColor = valueColor, isMonetary = true)
                        CandleInfoRow(
                            label = stringResource(R.string.chart_label_change),
                            value = variation.formatPercentage(),
                            labelColor = labelColor,
                            valueColor = variationColor,
                            isBold = true
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CandleInfoRow(
    label: String,
    value: String,
    labelColor: Color,
    valueColor: Color,
    isBold: Boolean = false,
    isMonetary: Boolean = false
) {
    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 0.5.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = labelColor,
            fontWeight = FontWeight.Medium,
            fontSize = 9.5.sp
        )
        Text(
            text = value,
            style = if (isMonetary) {
                MaterialTheme.typography.labelMedium.asMoneyStyle()
            } else {
                MaterialTheme.typography.labelMedium
            },
            fontWeight = if (isBold) FontWeight.Bold else FontWeight.SemiBold,
            color = valueColor,
            fontSize = 9.5.sp
        )
    }
}

@Composable
private fun BarChartPulseOverlay(
    candlesCount: Int,
    latestClose: Double,
    pulseColor: Color,
    pointFillColor: Color,
    showHighLowCallouts: Boolean,
    maxCalloutHeightPx: Float,
    showMinCallout: Boolean,
    minCalloutHeightPx: Float,
    volumeRevealProgress: Float,
    rsiRevealProgress: Float,
    xLabelHeightPx: Float?,
    rightContentAnchorInsetPx: Float,
    contentScaleFactor: Float,
    displayMin: Double,
    actualDiff: Double,
    priceRange: Double,
    scrollBackProvider: () -> Float,
    modifier: Modifier = Modifier
) {
    val pulseTransition = rememberInfiniteTransition(label = "latestCandlePulse")
    val pulseProgressState = pulseTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "latestCandlePulseRipple"
    )
    val pulseCoreAlphaState = pulseTransition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "latestCandlePulseCore"
    )

    Canvas(modifier = modifier) {
        val canvasWidth = size.width
        val canvasHeight = size.height
        val usableSpan = (canvasWidth - rightContentAnchorInsetPx).coerceAtLeast(1f)
        val virtualWidth = usableSpan * contentScaleFactor
        val canvasMinScroll = computeMinScrollBackPx(
            usableSpanPx = usableSpan,
            allowTrailingScroll = candlesCount > 1
        )
        val canvasMaxScroll = (virtualWidth - usableSpan).coerceAtLeast(0f)
        val effectiveBack = scrollBackProvider().coerceIn(canvasMinScroll, canvasMaxScroll)
        val virtualLeftPx = (canvasWidth - rightContentAnchorInsetPx) + effectiveBack - virtualWidth

        val dotRadiusPx = 3.5.dp.toPx()
        val calloutGapPx = 4.dp.toPx()
        val paddingTop = if (showHighLowCallouts && maxCalloutHeightPx > 0f) {
            maxCalloutHeightPx + dotRadiusPx + calloutGapPx + 4.dp.toPx()
        } else {
            12.dp.toPx()
        }
        val xAxisTopGap = 6.dp.toPx()
        val bottomPadding = 4.dp.toPx()
        val xLabelHeight = xLabelHeightPx ?: 14.dp.toPx()
        val reservedXAxisBottom = xAxisTopGap + xLabelHeight + bottomPadding
        val bottomCalloutReserve = if (showMinCallout && minCalloutHeightPx > 0f) {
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
        val chartBottom = (pricePlotLimitBottom - bottomCalloutReserve).coerceAtLeast(paddingTop + 1f)
        val usableHeight = chartBottom - paddingTop

        val slotWidth = virtualWidth / candlesCount
        val latestX = virtualLeftPx + slotWidth * (candlesCount - 1) + (slotWidth / 2f)
        val ratio = if (actualDiff <= 0.0) 0.5f else ((latestClose - displayMin) / priceRange).toFloat()
        val latestY = paddingTop + usableHeight * (1f - ratio)

        val haloMaxRadius = 9.0.dp.toPx()
        val haloMinRadius = 3.2.dp.toPx()
        val plotClipBottom = pricePlotLimitBottom.coerceAtLeast(chartBottom)
        if (latestX in (-haloMaxRadius)..(canvasWidth + haloMaxRadius) &&
            latestY in 0f..plotClipBottom
        ) {
            val pulseProgress = pulseProgressState.value
            val currentHaloRadius = haloMinRadius + (haloMaxRadius - haloMinRadius) * pulseProgress
            val currentHaloAlpha = (1f - pulseProgress) * 0.36f
            drawCircle(
                color = pulseColor.copy(alpha = currentHaloAlpha),
                radius = currentHaloRadius,
                center = Offset(latestX, latestY),
                style = Fill
            )
            drawCircle(
                color = pointFillColor,
                radius = 3.8.dp.toPx(),
                center = Offset(latestX, latestY),
                style = Fill
            )
            drawCircle(
                color = pulseColor.copy(alpha = pulseCoreAlphaState.value),
                radius = 2.6.dp.toPx(),
                center = Offset(latestX, latestY),
                style = Fill
            )
        }
    }
}

@ThemePreviews
@Composable
private fun BarChartComposePreview() {
    DSMTheme {
        Surface(color = MaterialTheme.colorScheme.primary) {
            BarChartCompose(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(300.dp)
                    .padding(16.dp),
                data = listOf(
                    DataPoint("10:00", 34100.0, "10:00", "$34,100"),
                    DataPoint("11:00", 34450.0, "11:00", "$34,450"),
                    DataPoint("12:00", 34200.0, "12:00", "$34,200"),
                    DataPoint("13:00", 33900.0, "13:00", "$33,900"),
                    DataPoint("14:00", 34300.0, "14:00", "$34,300"),
                    DataPoint("15:00", 34800.0, "15:00", "$34,800"),
                    DataPoint("16:00", 34600.0, "16:00", "$34,600"),
                    DataPoint("17:00", 35200.0, "17:00", "$35,200"),
                    DataPoint("18:00", 34950.0, "18:00", "$34,950"),
                    DataPoint("19:00", 34700.0, "19:00", "$34,700"),
                    DataPoint("20:00", 35100.0, "20:00", "$35,100"),
                    DataPoint("21:00", 35400.0, "21:00", "$35,400"),
                    DataPoint("22:00", 35050.0, "22:00", "$35,050"),
                    DataPoint("23:00", 35300.0, "23:00", "$35,300")
                )
            )
        }
    }
}
