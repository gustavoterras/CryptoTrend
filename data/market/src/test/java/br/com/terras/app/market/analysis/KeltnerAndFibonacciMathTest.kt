package br.com.terras.app.market.analysis

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KeltnerAndFibonacciMathTest {

    @Test
    fun `calculateAtrSeries returns warm-up nulls and accurate Wilder ATR`() {
        val closes = listOf(10.0, 11.0, 12.0, 11.5, 13.0, 12.5)
        val highs = listOf(10.5, 11.5, 12.5, 12.2, 13.5, 13.2)
        val lows = listOf(9.5, 10.5, 11.5, 11.0, 12.0, 12.0)

        val atr = MarketTechnicalMath.calculateAtrSeries(
            closes = closes,
            highs = highs,
            lows = lows,
            period = 3
        )

        assertEquals(6, atr.size)
        assertNull(atr[0])
        assertNull(atr[1])
        assertNotNull(atr[2])
        assertTrue(atr[2]!! > 0.0)
        assertNotNull(atr[5])
        assertTrue(atr[5]!!.isFinite())
    }

    @Test
    fun `calculateAtrSeries returns all nulls when insufficient candles`() {
        val atr = MarketTechnicalMath.calculateAtrSeries(
            closes = listOf(10.0, 11.0),
            highs = listOf(10.5, 11.5),
            lows = listOf(9.5, 10.5),
            period = 14
        )
        assertTrue(atr.all { it == null })
    }

    @Test
    fun `calculateKeltnerChannel produces symmetric bands around EMA`() {
        val closes = (1..40).map { 100.0 + it * 0.5 + if (it % 2 == 0) 0.3 else -0.3 }
        val highs = closes.map { it + 1.0 }
        val lows = closes.map { it - 1.0 }

        val kc = MarketTechnicalMath.calculateKeltnerChannel(
            closes = closes,
            highs = highs,
            lows = lows,
            emaPeriod = 20,
            atrPeriod = 14,
            multiplier = 1.5
        )

        val atr = MarketTechnicalMath.calculateAtrSeries(
            closes = closes,
            highs = highs,
            lows = lows,
            period = 14
        )
        val lastMid = kc.middle.last()
        val lastUpper = kc.upper.last()
        val lastLower = kc.lower.last()
        val lastAtr = atr.last()
        assertNotNull(lastMid)
        assertNotNull(lastUpper)
        assertNotNull(lastLower)
        assertNotNull(lastAtr)
        assertEquals(lastMid!! + 1.5 * lastAtr!!, lastUpper!!, 1e-6)
        assertEquals(lastMid - 1.5 * lastAtr, lastLower!!, 1e-6)
    }

    @Test
    fun `calculateKeltnerChannel falls back to closes when highs and lows are omitted`() {
        val closes = (1..30).map { 50.0 + (it % 5) * 0.8 }
        val kc = MarketTechnicalIndicatorFallbackHelper.calculate(closes)

        assertNotNull(kc.middle.last())
        assertNotNull(kc.upper.last())
        assertNotNull(kc.lower.last())
        assertTrue(kc.upper.last()!! > kc.middle.last()!!)
        assertTrue(kc.middle.last()!! > kc.lower.last()!!)
    }

    @Test
    fun `calculateFibonacciRetracement computes uptrend levels from high down to low`() {
        // Low at index 0 (100), High at index 4 (200) -> uptrend
        val closes = listOf(100.0, 120.0, 150.0, 180.0, 200.0)
        val result = MarketTechnicalMath.calculateFibonacciRetracement(
            closes = closes,
            highs = closes,
            lows = closes,
            startIndex = 0,
            endIndex = closes.lastIndex
        )

        assertNotNull(result)
        assertTrue(result!!.isUptrend)
        assertEquals(200.0, result.anchorHighPrice, 1e-6)
        assertEquals(100.0, result.anchorLowPrice, 1e-6)
        val byRatio = result.levels.associateBy { it.ratio }
        assertEquals(200.0, byRatio[0.0]!!.price, 1e-6)
        assertEquals(161.8, byRatio[0.382]!!.price, 1e-6)
        assertEquals(150.0, byRatio[0.5]!!.price, 1e-6)
        assertEquals(138.2, byRatio[0.618]!!.price, 1e-6)
        assertEquals(100.0, byRatio[1.0]!!.price, 1e-6)
        assertTrue(byRatio[0.382]!!.isGoldenZone)
        assertTrue(byRatio[0.5]!!.isGoldenZone)
        assertTrue(byRatio[0.618]!!.isGoldenZone)
        assertFalse(byRatio[0.236]!!.isGoldenZone)
    }

    @Test
    fun `calculateFibonacciRetracement computes downtrend levels from low up to high`() {
        // High at index 0 (200), Low at index 4 (100) -> downtrend
        val closes = listOf(200.0, 175.0, 150.0, 125.0, 100.0)
        val result = MarketTechnicalMath.calculateFibonacciRetracement(
            closes = closes,
            highs = closes,
            lows = closes,
            startIndex = 0,
            endIndex = closes.lastIndex
        )

        assertNotNull(result)
        assertFalse(result!!.isUptrend)
        val byRatio = result.levels.associateBy { it.ratio }
        assertEquals(100.0, byRatio[0.0]!!.price, 1e-6)
        assertEquals(138.2, byRatio[0.382]!!.price, 1e-6)
        assertEquals(150.0, byRatio[0.5]!!.price, 1e-6)
        assertEquals(161.8, byRatio[0.618]!!.price, 1e-6)
        assertEquals(200.0, byRatio[1.0]!!.price, 1e-6)
    }

    @Test
    fun `calculateFibonacciRetracement returns null for flat range or insufficient data`() {
        assertNull(
            MarketTechnicalMath.calculateFibonacciRetracement(
                closes = listOf(100.0, 100.0, 100.0),
                highs = listOf(100.0, 100.0, 100.0),
                lows = listOf(100.0, 100.0, 100.0)
            )
        )
        assertNull(
            MarketTechnicalMath.calculateFibonacciRetracement(
                closes = listOf(100.0),
                highs = listOf(100.0),
                lows = listOf(100.0)
            )
        )
    }

    private object MarketTechnicalIndicatorFallbackHelper {
        fun calculate(closes: List<Double>): MarketTechnicalMath.KeltnerChannelResult {
            return MarketTechnicalMath.calculateKeltnerChannel(
                closes = closes,
                highs = null,
                lows = null,
                emaPeriod = 10,
                atrPeriod = 10,
                multiplier = 1.5
            )
        }
    }
}
