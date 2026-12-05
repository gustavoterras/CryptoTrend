package br.com.terras.app.coins.detail.presentation

import br.com.terras.app.coins.detail.domain.model.DataPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChartInteractionHelpersTest {

    @Test
    fun `toCandlePoints connects each candle open to previous close and keeps final price`() {
        val points = (0 until 125).map { idx ->
            val price = 100.0 + idx * 1.5 + (if (idx % 2 == 0) 2.0 else -1.0)
            DataPoint(
                date = "Day $idx",
                y = price,
                xLabel = "$idx:00",
                yLabel = "$$price",
                timestampMillis = 1_700_000_000_000L + idx * 60_000L
            )
        }

        val candles = points.toCandlePoints(targetCount = 48)
        assertEquals(48, candles.size)
        // Last candle must close on the exact latest price point (never dropped by chunk truncation)
        assertEquals(points.last().y, candles.last().close, 1e-6)
        // Every candle after the first opens exactly at the previous candle's close
        for (i in 1 until candles.size) {
            assertEquals(candles[i - 1].close, candles[i].open, 1e-6)
            assertTrue(candles[i].high >= maxOf(candles[i].open, candles[i].close))
            assertTrue(candles[i].low <= minOf(candles[i].open, candles[i].close))
        }
    }

    @Test
    fun `computeZoomedYBounds keeps auto bounds at 1x, narrows span when zooming in, and widens when zooming out`() {
        val auto = computeZoomedYBounds(autoMin = 100.0, autoMax = 200.0, yZoomScale = 1f)
        assertEquals(100.0, auto.min, 1e-6)
        assertEquals(200.0, auto.max, 1e-6)

        val zoomedIn = computeZoomedYBounds(autoMin = 100.0, autoMax = 200.0, yZoomScale = 2f)
        assertEquals(125.0, zoomedIn.min, 1e-6)
        assertEquals(175.0, zoomedIn.max, 1e-6)
        assertEquals(50.0, zoomedIn.diff, 1e-6)

        val zoomedOut = computeZoomedYBounds(autoMin = 100.0, autoMax = 200.0, yZoomScale = 0.5f)
        assertEquals(50.0, zoomedOut.min, 1e-6)
        assertEquals(250.0, zoomedOut.max, 1e-6)
        assertEquals(200.0, zoomedOut.diff, 1e-6)
    }

    @Test
    fun `computeZoomedYBounds prevents negative minimum prices for non-negative price series`() {
        val zoomedOut = computeZoomedYBounds(autoMin = 5.0, autoMax = 25.0, yZoomScale = 0.35f)
        assertTrue(zoomedOut.min >= 0.0)
        assertTrue(zoomedOut.max > zoomedOut.min)
    }

    @Test
    fun `computeAnchoredScrollBack preserves focal point at right edge and center during X zoom`() {
        val usableSpan = 300f
        val anchorRightX = 300f

        // Anchored at right edge (newest point): zooming in keeps scrollBack = 0
        val rightEdgeScroll = computeAnchoredScrollBack(
            currentScrollBackPx = 0f,
            usableSpanPx = usableSpan,
            anchorRightX = anchorRightX,
            centroidX = anchorRightX,
            oldScaleFactor = 2f,
            newScaleFactor = 4f
        )
        assertEquals(0f, rightEdgeScroll, 1e-3f)

        // Anchored at center (150px): verify focal fraction maps back to 150px after zoom
        val oldScale = 2f
        val newScale = 4f
        val oldScroll = 100f
        val oldVirtualWidth = usableSpan * oldScale
        val oldVirtualLeft = anchorRightX + oldScroll - oldVirtualWidth
        val focalFractionBefore = (150f - oldVirtualLeft) / oldVirtualWidth

        val nextScroll = computeAnchoredScrollBack(
            currentScrollBackPx = oldScroll,
            usableSpanPx = usableSpan,
            anchorRightX = anchorRightX,
            centroidX = 150f,
            oldScaleFactor = oldScale,
            newScaleFactor = newScale
        )
        val newVirtualWidth = usableSpan * newScale
        val newVirtualLeft = anchorRightX + nextScroll - newVirtualWidth
        val focalFractionAfter = (150f - newVirtualLeft) / newVirtualWidth

        assertEquals(focalFractionBefore, focalFractionAfter, 1e-4f)
    }

    @Test
    fun `computeYZoomDeltaFactor zooms in when dragging up and zooms out when dragging down`() {
        assertTrue(computeYZoomDeltaFactor(verticalDragPx = -50f) > 1f)
        assertTrue(computeYZoomDeltaFactor(verticalDragPx = 50f) < 1f)
        assertEquals(1f, computeYZoomDeltaFactor(verticalDragPx = 0f), 1e-6f)
    }

    @Test
    fun `computeZoomedYBounds and computeYPanFractionDelta shift Y viewport 1-to-1 with vertical drag`() {
        // Auto range [100, 200] (span 100), zoomed 2x -> visible span 50 ([125, 175]), usableHeight = 200px (4px per $1)
        // Dragging finger DOWN by +100px should pull higher prices down by $25 -> visible range becomes [150, 200]
        val deltaDown = computeYPanFractionDelta(dragY = 100f, usableHeightPx = 200f, yZoomScale = 2f)
        assertEquals(0.25f, deltaDown, 1e-6f)
        val pannedUp = computeZoomedYBounds(
            autoMin = 100.0,
            autoMax = 200.0,
            yZoomScale = 2f,
            yPanFraction = deltaDown
        )
        assertEquals(150.0, pannedUp.min, 1e-6)
        assertEquals(200.0, pannedUp.max, 1e-6)

        // Dragging finger UP by -100px should pull lower prices up by $25 -> visible range becomes [100, 150]
        val deltaUp = computeYPanFractionDelta(dragY = -100f, usableHeightPx = 200f, yZoomScale = 2f)
        val pannedDown = computeZoomedYBounds(
            autoMin = 100.0,
            autoMax = 200.0,
            yZoomScale = 2f,
            yPanFraction = deltaUp
        )
        assertEquals(100.0, pannedDown.min, 1e-6)
        assertEquals(150.0, pannedDown.max, 1e-6)
    }

    @Test
    fun `computeMinScrollBackPx allows centering latest point and keeps it anchored during X zoom`() {
        val usableSpan = 300f
        val anchorRightX = 300f

        assertEquals(0f, computeMinScrollBackPx(usableSpan, allowTrailingScroll = false), 1e-6f)
        val minScroll = computeMinScrollBackPx(usableSpan, allowTrailingScroll = true)
        assertEquals(-150f, minScroll, 1e-6f)

        // With scrollBack = minScroll (-150px), latest point sits at exact plot center (150px)
        val latestXBefore = anchorRightX + minScroll
        assertEquals(150f, latestXBefore, 1e-4f)

        // Zooming X around the centered latest point keeps it pinned at the center
        val nextScroll = computeAnchoredScrollBack(
            currentScrollBackPx = minScroll,
            usableSpanPx = usableSpan,
            anchorRightX = anchorRightX,
            centroidX = 150f,
            oldScaleFactor = 2f,
            newScaleFactor = 4f,
            minScrollBackPx = minScroll
        )
        assertEquals(minScroll, nextScroll, 1e-3f)
        assertEquals(150f, anchorRightX + nextScroll, 1e-3f)
    }

    @Test
    fun `resolveChartInteractionStateKey keeps key stable across live updates and resets on coin or timeframe change`() {
        val beforeLiveTick = resolveChartInteractionStateKey(
            coinSymbol = "BTC",
            selectedDays = 1,
            isLive = true,
            fallbackFirstTimestampMillis = 1_700_000_000_000L
        )
        val afterLiveWindowShift = resolveChartInteractionStateKey(
            coinSymbol = "BTC",
            selectedDays = 1,
            isLive = true,
            fallbackFirstTimestampMillis = 1_700_000_060_000L
        )
        val afterDisablingLive = resolveChartInteractionStateKey(
            coinSymbol = "BTC",
            selectedDays = 1,
            isLive = false,
            fallbackFirstTimestampMillis = 1_700_000_060_000L
        )
        assertEquals(beforeLiveTick, afterLiveWindowShift)
        assertEquals(beforeLiveTick, afterDisablingLive)

        val differentTimeframe = resolveChartInteractionStateKey(
            coinSymbol = "BTC",
            selectedDays = 7,
            isLive = false,
            fallbackFirstTimestampMillis = 1_700_000_060_000L
        )
        val differentCoin = resolveChartInteractionStateKey(
            coinSymbol = "ETH",
            selectedDays = 1,
            isLive = false,
            fallbackFirstTimestampMillis = 1_700_000_060_000L
        )
        assertTrue(beforeLiveTick != differentTimeframe)
        assertTrue(beforeLiveTick != differentCoin)

        // Standalone live chart without coin/timeframe keys stays anchored across timestamp shifts
        assertEquals(
            Unit,
            resolveChartInteractionStateKey(
                coinSymbol = null,
                selectedDays = null,
                isLive = true,
                fallbackFirstTimestampMillis = 1_700_000_000_000L
            )
        )
    }
}
