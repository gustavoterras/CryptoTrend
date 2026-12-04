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
                bollStdDevMultiplier = 2.5
            ).isValid()
        )
    }
}
