package br.com.terras.app.coins.detail.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

class ChartTechnicalIndicatorCalculatorTest {

    @Test
    fun `calculateSma returns warm-up nulls and exact sliding window averages`() {
        val prices = listOf(10.0, 20.0, 30.0, 40.0, 50.0)
        val result = ChartTechnicalIndicatorCalculator.calculateSma(prices, period = 3)

        assertEquals(5, result.size)
        assertNull(result[0])
        assertNull(result[1])
        assertEquals(20.0, result[2]!!, 1e-6)
        assertEquals(30.0, result[3]!!, 1e-6)
        assertEquals(40.0, result[4]!!, 1e-6)
    }

    @Test
    fun `calculateSma returns all nulls when series shorter than period`() {
        val result = ChartTechnicalIndicatorCalculator.calculateSma(listOf(10.0, 20.0), period = 5)
        assertEquals(listOf<Double?>(null, null), result)
    }

    @Test
    fun `calculateEma seeds with SMA at period minus one and applies smoothing multiplier`() {
        val prices = listOf(10.0, 20.0, 30.0, 40.0, 50.0)
        val result = ChartTechnicalIndicatorCalculator.calculateEma(prices, period = 3)

        // k = 2 / (3 + 1) = 0.5
        // idx 2 seed = (10 + 20 + 30) / 3 = 20.0
        // idx 3 = (40 - 20) * 0.5 + 20 = 30.0
        // idx 4 = (50 - 30) * 0.5 + 30 = 40.0
        assertEquals(5, result.size)
        assertNull(result[0])
        assertNull(result[1])
        assertEquals(20.0, result[2]!!, 1e-6)
        assertEquals(30.0, result[3]!!, 1e-6)
        assertEquals(40.0, result[4]!!, 1e-6)
    }

    @Test
    fun `calculateEma responds faster to sudden price jump than SMA`() {
        val prices = listOf(100.0, 100.0, 100.0, 100.0, 100.0, 200.0)
        val sma = ChartTechnicalIndicatorCalculator.calculateSma(prices, period = 5)
        val ema = ChartTechnicalIndicatorCalculator.calculateEma(prices, period = 5)

        // At idx 5: SMA = (100*4 + 200)/5 = 120.0
        // EMA k = 2/6 = 1/3 -> (200 - 100)*(1/3) + 100 = 133.333333...
        assertEquals(120.0, sma[5]!!, 1e-6)
        assertEquals(133.333333, ema[5]!!, 1e-5)
        assertTrue(ema[5]!! > sma[5]!!)
    }

    @Test
    fun `calculateBollinger computes upper middle and lower bands using population std dev`() {
        val prices = listOf(10.0, 12.0, 14.0, 16.0, 18.0)
        val boll = ChartTechnicalIndicatorCalculator.calculateBollinger(
            prices = prices,
            period = 4,
            stdDevMultiplier = 2.0
        )

        assertNull(boll.middle[0])
        assertNull(boll.middle[1])
        assertNull(boll.middle[2])

        // Window [10, 12, 14, 16]: mean = 13.0, variance = ((9+1+1+9)/4) = 5.0, stdDev = sqrt(5)
        val expectedStd = sqrt(5.0)
        assertEquals(13.0, boll.middle[3]!!, 1e-6)
        assertEquals(13.0 + 2.0 * expectedStd, boll.upper[3]!!, 1e-6)
        assertEquals(13.0 - 2.0 * expectedStd, boll.lower[3]!!, 1e-6)

        // Window [12, 14, 16, 18]: mean = 15.0, variance = 5.0
        assertEquals(15.0, boll.middle[4]!!, 1e-6)
        assertEquals(15.0 + 2.0 * expectedStd, boll.upper[4]!!, 1e-6)
        assertEquals(15.0 - 2.0 * expectedStd, boll.lower[4]!!, 1e-6)
    }

    @Test
    fun `calculateBollinger handles flat price series with zero standard deviation`() {
        val prices = listOf(50.0, 50.0, 50.0, 50.0, 50.0)
        val boll = ChartTechnicalIndicatorCalculator.calculateBollinger(
            prices = prices,
            period = 5,
            stdDevMultiplier = 2.0
        )

        assertEquals(50.0, boll.middle[4]!!, 1e-6)
        assertEquals(50.0, boll.upper[4]!!, 1e-6)
        assertEquals(50.0, boll.lower[4]!!, 1e-6)
    }

    @Test
    fun `calculate returns null for NONE and builds expected labeled lines for MA EMA and BOLL`() {
        val prices = (1..30).map { it.toDouble() * 10.0 }
        val config = ChartIndicatorConfig(
            maShortPeriod = 5,
            maLongPeriod = 15,
            emaShortPeriod = 7,
            emaLongPeriod = 21,
            bollPeriod = 20,
            bollStdDevMultiplier = 2.5
        )

        assertNull(ChartTechnicalIndicatorCalculator.calculate(prices, ChartOverlayIndicator.NONE, config))

        val maOverlay = ChartTechnicalIndicatorCalculator.calculate(prices, ChartOverlayIndicator.MA, config)
        assertNotNull(maOverlay)
        assertEquals(2, maOverlay!!.lines.size)
        assertEquals("MA(5)", maOverlay.lines[0].label)
        assertEquals("MA(15)", maOverlay.lines[1].label)
        assertNull(maOverlay.bandUpper)

        val emaOverlay = ChartTechnicalIndicatorCalculator.calculate(prices, ChartOverlayIndicator.EMA, config)
        assertNotNull(emaOverlay)
        assertEquals("EMA(7)", emaOverlay!!.lines[0].label)
        assertEquals("EMA(21)", emaOverlay.lines[1].label)

        val bollOverlay = ChartTechnicalIndicatorCalculator.calculate(prices, ChartOverlayIndicator.BOLL, config)
        assertNotNull(bollOverlay)
        assertEquals(3, bollOverlay!!.lines.size)
        assertEquals("UP", bollOverlay.lines[0].label)
        assertEquals("MB(20)", bollOverlay.lines[1].label)
        assertEquals("DN", bollOverlay.lines[2].label)
        assertNotNull(bollOverlay.bandUpper)
        assertNotNull(bollOverlay.bandLower)

        val bounds = bollOverlay.overallMinMax()
        assertNotNull(bounds)
        assertTrue(bounds!!.first < bounds.second)
    }

    @Test
    fun `ChartIndicatorConfig validation enforces market bounds and short less than long`() {
        assertTrue(ChartIndicatorConfig().isValid())
        assertFalse(ChartIndicatorConfig(maShortPeriod = 1).isValid())
        assertFalse(ChartIndicatorConfig(maShortPeriod = 25, maLongPeriod = 25).isValid())
        assertFalse(ChartIndicatorConfig(maShortPeriod = 30, maLongPeriod = 20).isValid())
        assertFalse(ChartIndicatorConfig(emaShortPeriod = 20, emaLongPeriod = 10).isValid())
        assertFalse(ChartIndicatorConfig(bollPeriod = 4).isValid())
        assertFalse(ChartIndicatorConfig(bollPeriod = 101).isValid())
        assertFalse(ChartIndicatorConfig(bollStdDevMultiplier = 0.4).isValid())
        assertFalse(ChartIndicatorConfig(bollStdDevMultiplier = 4.5).isValid())
        assertTrue(
            ChartIndicatorConfig(
                maShortPeriod = 9,
                maLongPeriod = 50,
                emaShortPeriod = 12,
                emaLongPeriod = 26,
                bollPeriod = 20,
                bollStdDevMultiplier = 2.5,
                vwapDays = 14,
                vwapShowBands = true,
                vwapStdDevMultiplier = 1.5
            ).isValid()
        )
        assertFalse(ChartIndicatorConfig(vwapDays = 0).isValid())
        assertFalse(ChartIndicatorConfig(vwapDays = 366).isValid())
        assertFalse(ChartIndicatorConfig(vwapStdDevMultiplier = 0.4).isValid())
        assertFalse(ChartIndicatorConfig(vwapStdDevMultiplier = 4.5).isValid())
    }

    @Test
    fun `calculateVwapSeries computes cumulative typical-price weighted VWAP and deviation bands`() {
        val closes = listOf(10.0, 20.0)
        val highs = listOf(12.0, 24.0)
        val lows = listOf(8.0, 16.0)
        val volumes = listOf(100.0, 300.0)

        val result = ChartTechnicalIndicatorCalculator.calculateVwapSeries(
            prices = closes,
            volumes = volumes,
            highs = highs,
            lows = lows,
            stdDevMultiplier = 2.0
        )

        assertEquals(2, result.vwap.size)
        // Bar 0: TP = 10, vol = 100 -> VWAP = 10.0, std = 0
        assertEquals(10.0, result.vwap[0]!!, 1e-6)
        assertEquals(10.0, result.upper[0]!!, 1e-6)
        assertEquals(10.0, result.lower[0]!!, 1e-6)

        // Bar 1: TP = 20, vol = 300 -> cumPV = 7000, cumVol = 400 -> VWAP = 17.5
        // var = ((10-17.5)^2 * 100 + (20-17.5)^2 * 300) / 400 = (5625 + 1875)/400 = 18.75
        val expectedStd = sqrt(18.75)
        assertEquals(17.5, result.vwap[1]!!, 1e-6)
        assertEquals(17.5 + 2.0 * expectedStd, result.upper[1]!!, 1e-6)
        assertEquals(17.5 - 2.0 * expectedStd, result.lower[1]!!, 1e-6)
    }

    @Test
    fun `calculateVwapSeries applies rolling N-day window when timestamps are provided`() {
        val dayMs = ChartIndicatorConfig.DAY_MILLIS
        val baseTs = 1_700_000_000_000L
        val timestamps = listOf(baseTs, baseTs + dayMs, baseTs + 2L * dayMs)
        val prices = listOf(10.0, 20.0, 40.0)
        val volumes = listOf(100.0, 100.0, 100.0)

        val oneDayWindow = ChartTechnicalIndicatorCalculator.calculateVwapSeries(
            prices = prices,
            volumes = volumes,
            timestamps = timestamps,
            days = 1,
            stdDevMultiplier = 1.0
        )
        // Bar 0: 10.0
        assertEquals(10.0, oneDayWindow.vwap[0]!!, 1e-6)
        // Bar 1 (t = 1d, cutoff = 0d inclusive): bars 0 & 1 -> (10 + 20)/2 = 15.0
        assertEquals(15.0, oneDayWindow.vwap[1]!!, 1e-6)
        // Bar 2 (t = 2d, cutoff = 1d inclusive): excludes bar 0 -> bars 1 & 2 -> (20 + 40)/2 = 30.0
        assertEquals(30.0, oneDayWindow.vwap[2]!!, 1e-6)

        val threeDayWindow = ChartTechnicalIndicatorCalculator.calculateVwapSeries(
            prices = prices,
            volumes = volumes,
            timestamps = timestamps,
            days = 3,
            stdDevMultiplier = 1.0
        )
        // Includes all 3 bars: (10 + 20 + 40) / 3 = 23.3333...
        assertEquals(70.0 / 3.0, threeDayWindow.vwap[2]!!, 1e-6)
    }

    @Test
    fun `calculateVwap handles leading zero volume and returns null when all volumes invalid`() {
        val noVol = ChartTechnicalIndicatorCalculator.calculateVwap(
            prices = listOf(100.0, 105.0, 110.0),
            volumes = listOf(0.0, 0.0, 0.0),
            config = ChartIndicatorConfig()
        )
        assertNull(noVol)

        val overlay = ChartTechnicalIndicatorCalculator.calculateVwap(
            prices = listOf(100.0, 120.0, 150.0),
            volumes = listOf(0.0, 10.0, 30.0),
            config = ChartIndicatorConfig()
        )
        assertNotNull(overlay)
        assertEquals(ChartOverlayIndicator.VWAP, overlay!!.indicator)
        assertEquals(1, overlay.lines.size)
        assertEquals("VWAP(1d)", overlay.lines[0].label)
        assertNull(overlay.lines[0].values[0])
        assertEquals(120.0, overlay.lines[0].values[1]!!, 1e-6)
        // (120*10 + 150*30) / 40 = 5700 / 40 = 142.5
        assertEquals(142.5, overlay.lines[0].values[2]!!, 1e-6)
        assertNull(overlay.bandUpper)
        assertNull(overlay.bandLower)
    }

    @Test
    fun `calculate builds VWAP bands with configured day label when vwapShowBands is enabled`() {
        val config = ChartIndicatorConfig(
            vwapDays = 7,
            vwapShowBands = true,
            vwapStdDevMultiplier = 1.5
        )
        val overlay = ChartTechnicalIndicatorCalculator.calculate(
            prices = listOf(100.0, 110.0, 120.0),
            indicator = ChartOverlayIndicator.VWAP,
            config = config,
            volumes = listOf(50.0, 100.0, 150.0)
        )

        assertNotNull(overlay)
        assertEquals(3, overlay!!.lines.size)
        assertEquals("VWAP(7d)", overlay.lines[0].label)
        assertEquals("+1.5σ", overlay.lines[1].label)
        assertEquals("-1.5σ", overlay.lines[2].label)
        assertNotNull(overlay.bandUpper)
        assertNotNull(overlay.bandLower)
        assertTrue(overlay.lines[1].values.last()!! > overlay.lines[0].values.last()!!)
        assertTrue(overlay.lines[2].values.last()!! < overlay.lines[0].values.last()!!)
    }

    @Test
    fun `normalizeVolumeSeries fills gaps from valid neighbors without injecting synthetic outliers`() {
        val prices = listOf(90_000.0, 90_100.0, 90_250.0, 90_400.0)
        val rawVolumes = listOf(0.0, 12.0, Double.NaN, 18.0)

        val normalized = ChartTechnicalIndicatorCalculator.normalizeVolumeSeries(
            volumes = rawVolumes,
            prices = prices
        )

        assertEquals(listOf(12.0, 12.0, 12.0, 18.0), normalized)
    }

    @Test
    fun `normalizeVolumeSeries falls back to price-derived activity only when all volumes are invalid`() {
        val prices = listOf(100.0, 110.0, 110.0)
        val normalized = ChartTechnicalIndicatorCalculator.normalizeVolumeSeries(
            volumes = listOf(0.0, -5.0, Double.NaN),
            prices = prices
        )

        assertEquals(3, normalized.size)
        assertTrue(normalized.all { it > 0.0 })
        // Bar 1 has delta 10.0 -> 10 * 120 = 1200.0
        assertEquals(1200.0, normalized[1], 1e-6)
    }

    @Test
    fun `volumeAtOrLatest ignores trailing zero when no index selected and returns exact index when selected`() {
        val overlay = ChartVolumeOverlayData(
            volumes = listOf(100.0, 250.0, 0.0),
            isUpFlags = listOf(true, true, false),
            maLines = emptyList()
        )

        assertEquals(250.0, overlay.volumeAtOrLatest(null)!!, 1e-6)
        assertEquals(0.0, overlay.volumeAtOrLatest(2)!!, 1e-6)
        assertEquals(100.0, overlay.volumeAtOrLatest(0)!!, 1e-6)
    }

    @Test
    fun `calculateRsiSeries uses Wilder smoothing and returns all nulls when series lacks enough deltas`() {
        // Need period + 1 points for period deltas; 4 points is insufficient for RSI(4)
        val tooShort = ChartTechnicalIndicatorCalculator.calculateRsiSeries(
            prices = listOf(100.0, 102.0, 104.0, 106.0),
            period = 4
        )
        assertEquals(listOf<Double?>(null, null, null, null), tooShort)

        // RSI(3) on [10, 12, 11, 14, 13]:
        // deltas: +2, -1, +3, -1
        // idx 3 seed: avgGain = (2 + 0 + 3)/3 = 5/3, avgLoss = (0 + 1 + 0)/3 = 1/3 -> RS = 5 -> RSI = 100 - 100/6 = 83.333333
        // idx 4: avgGain = ((5/3)*2 + 0)/3 = 10/9, avgLoss = ((1/3)*2 + 1)/3 = 5/9 -> RS = 2 -> RSI = 100 - 100/3 = 66.666667
        val rsi3 = ChartTechnicalIndicatorCalculator.calculateRsiSeries(
            prices = listOf(10.0, 12.0, 11.0, 14.0, 13.0),
            period = 3
        )
        assertNull(rsi3[0])
        assertNull(rsi3[1])
        assertNull(rsi3[2])
        assertEquals(100.0 - (100.0 / 6.0), rsi3[3]!!, 1e-6)
        assertEquals(100.0 - (100.0 / 3.0), rsi3[4]!!, 1e-6)
    }

    @Test
    fun `calculateVwapSeries evicts zero-timestamp entries from rolling window and rejects non-positive OHLC`() {
        val dayMs = ChartIndicatorConfig.DAY_MILLIS
        val baseTs = 1_700_000_000_000L
        val vwap = ChartTechnicalIndicatorCalculator.calculateVwapSeries(
            prices = listOf(100.0, 20.0, 40.0),
            volumes = listOf(1_000.0, 100.0, 100.0),
            highs = listOf(100.0, 0.0, 45.0),
            lows = listOf(100.0, 0.0, 35.0),
            timestamps = listOf(0L, baseTs, baseTs + 2L * dayMs),
            days = 1
        )
        // Bar 1 has highs=0/lows=0 so falls back to close=20.0, and leading 0L ts is evicted
        assertEquals(20.0, vwap.vwap[1]!!, 1e-6)
        // Bar 2 (at +2d with 1d window): bar 0 (ts=0) & bar 1 (baseTs < cutoff) evicted -> only bar 2 TP = (45+35+40)/3 = 40.0
        assertEquals(40.0, vwap.vwap[2]!!, 1e-6)
    }

    @Test
    fun `calculateSma and calculateEma recover cleanly after non-finite input`() {
        val prices = listOf(10.0, Double.NaN, 20.0, 30.0, 40.0)
        val sma = ChartTechnicalIndicatorCalculator.calculateSma(prices, period = 2)
        assertNull(sma[1])
        assertNull(sma[2])
        assertEquals(25.0, sma[3]!!, 1e-6)
        assertEquals(35.0, sma[4]!!, 1e-6)

        val ema = ChartTechnicalIndicatorCalculator.calculateEma(prices, period = 2)
        assertNull(ema[1])
        assertNull(ema[2])
        assertEquals(25.0, ema[3]!!, 1e-6)
        assertEquals((40.0 - 25.0) * (2.0 / 3.0) + 25.0, ema[4]!!, 1e-6)
    }
}
