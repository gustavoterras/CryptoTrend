package br.com.terras.app.market.analysis

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sin

class LookaheadAndRecursiveStabilityTest {

    private val fifteenMinutesMs = 15L * 60_000L
    private val baseTs = 1_700_000_000_000L

    private fun buildSyntheticSeries(count: Int): Triple<List<Double>, List<Double>, List<Double>> {
        val closes = ArrayList<Double>(count)
        val highs = ArrayList<Double>(count)
        val lows = ArrayList<Double>(count)
        var price = 100.0
        for (i in 0 until count) {
            val drift = 0.04 + sin(i * 0.13) * 0.35
            price = (price + drift).coerceAtLeast(20.0)
            closes.add(price)
            highs.add(price * 1.008)
            lows.add(price * 0.992)
        }
        return Triple(closes, highs, lows)
    }

    @Test
    fun `lookahead bias check - prefix evaluation is strictly deterministic regardless of future candles`() {
        val total = 240
        val (closes, highs, lows) = buildSyntheticSeries(total)
        val timestamps = List(total) { idx -> baseTs + idx * fifteenMinutesMs }

        // Evaluate strictly on prefix [0..t] vs prefix cloned from a longer series with radically different future tail
        val mutatedFutureCloses = closes.toMutableList()
        val mutatedFutureHighs = highs.toMutableList()
        val mutatedFutureLows = lows.toMutableList()
        for (t in 160 until total) {
            mutatedFutureCloses[t] = closes[t] * 3.5
            mutatedFutureHighs[t] = highs[t] * 3.8
            mutatedFutureLows[t] = lows[t] * 3.1
        }

        val cut = 160
        val htfA = TradingConfluenceSetupBuilder.evaluateHigherTimeframeTrend(
            closes = closes.take(cut),
            timestamps = timestamps.take(cut)
        )
        val htfB = TradingConfluenceSetupBuilder.evaluateHigherTimeframeTrend(
            closes = mutatedFutureCloses.take(cut),
            timestamps = timestamps.take(cut)
        )
        assertEquals("HTF must have zero lookahead", htfA, htfB)

        val atrA = TradingConfluenceSetupBuilder.computeAtrValue(
            closes = closes.take(cut),
            highs = highs.take(cut),
            lows = lows.take(cut),
            spot = closes[cut - 1]
        )
        val atrB = TradingConfluenceSetupBuilder.computeAtrValue(
            closes = mutatedFutureCloses.take(cut),
            highs = mutatedFutureHighs.take(cut),
            lows = mutatedFutureLows.take(cut),
            spot = mutatedFutureCloses[cut - 1]
        )
        assertEquals("Wilder ATR must have zero lookahead", atrA, atrB, 1e-12)
    }

    @Test
    fun `recursive stability check - Wilder ATR and 1h HTF converge across 100 200 and 500 bar warmups`() {
        val total = 500
        val (closes, highs, lows) = buildSyntheticSeries(total)
        val timestamps = List(total) { idx -> baseTs + idx * fifteenMinutesMs }
        val spot = closes.last()

        val atr100 = TradingConfluenceSetupBuilder.computeAtrValue(
            closes = closes.takeLast(100),
            highs = highs.takeLast(100),
            lows = lows.takeLast(100),
            spot = spot
        )
        val atr200 = TradingConfluenceSetupBuilder.computeAtrValue(
            closes = closes.takeLast(200),
            highs = highs.takeLast(200),
            lows = lows.takeLast(200),
            spot = spot
        )
        val atr500 = TradingConfluenceSetupBuilder.computeAtrValue(
            closes = closes,
            highs = highs,
            lows = lows,
            spot = spot
        )

        val drift100vs500Pct = (abs(atr100 - atr500) / atr500) * 100.0
        val drift200vs500Pct = (abs(atr200 - atr500) / atr500) * 100.0
        assertTrue("ATR drift 100 vs 500 must be < 0.5%, got $drift100vs500Pct%", drift100vs500Pct < 0.5)
        assertTrue("ATR drift 200 vs 500 must be < 0.5%, got $drift200vs500Pct%", drift200vs500Pct < 0.5)

        val htf200 = TradingConfluenceSetupBuilder.evaluateHigherTimeframeTrend(
            closes = closes.takeLast(200),
            timestamps = timestamps.takeLast(200)
        )
        val htf500 = TradingConfluenceSetupBuilder.evaluateHigherTimeframeTrend(
            closes = closes,
            timestamps = timestamps
        )
        assertEquals("HTF trend must stabilize between 200 and 500 bars", htf500, htf200)
    }
}
