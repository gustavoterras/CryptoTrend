package br.com.terras.app.market.analysis

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PullbackAnchorSelectionTest {

    private fun baseTech(
        spot: Double = 100.0,
        regime: MarketRegime = MarketRegime.RANGING,
        atrPct: Double = 0.50,
        emaShort: Double = 99.7,
        emaLong: Double = 99.1,
        vwap: Double? = null,
        vwapLower: Double? = null,
        vwapUpper: Double? = null,
        bollUpper: Double? = 101.2,
        bollMiddle: Double? = 99.6,
        bollLower: Double? = 98.8,
        keltnerUpper: Double? = 101.0,
        keltnerMiddle: Double? = 99.5,
        keltnerLower: Double? = 98.9,
        fibLow: Double? = null,
        fibHigh: Double? = null
    ) = TechnicalContextSnapshot(
        spotPrice = spot,
        emaShort = emaShort,
        emaLong = emaLong,
        emaSpreadPct = if (emaLong > 0.0) ((emaShort - emaLong) / emaLong) * 100.0 else 0.0,
        rsiValue = 55.0,
        vwapPrice = vwap,
        vwapUpper = vwapUpper,
        vwapLower = vwapLower,
        vwapDistancePct = vwap?.let { ((spot - it) / it) * 100.0 },
        bollUpper = bollUpper,
        bollMiddle = bollMiddle,
        bollLower = bollLower,
        bollPctB = 0.65,
        bollBandwidth = 0.024,
        keltnerUpper = keltnerUpper,
        keltnerMiddle = keltnerMiddle,
        keltnerLower = keltnerLower,
        fibGoldenZoneLow = fibLow,
        fibGoldenZoneHigh = fibHigh,
        atrValue = spot * (atrPct / 100.0),
        atrPercent = atrPct,
        swingHigh = spot * 1.02,
        swingLow = spot * 0.97,
        marketRegime = regime,
        higherTimeframeTrend = HigherTimeframeTrend.BULLISH
    )

    @Test
    fun `TRENDING_UP uses EMA_FAST pullback anchor while RANGING stays conservative`() {
        val trendPlan = TradingConfluenceSetupBuilder.buildEntryPlan(
            tech = baseTech(regime = MarketRegime.TRENDING_UP, atrPct = 0.50),
            orderBookWalls = null,
            verdict = TradingVerdict.BUY,
            score = 30,
            activePillarCount = 3,
            hasConflict = false,
            executedFlowScore = 20,
            smartAlerts = emptyList()
        )
        val trendPullback = trendPlan.setups.first { it.style == EntrySetupStyle.CONSERVATIVE_PULLBACK }
        assertEquals(EntrySetupAnchor.EMA_FAST, trendPullback.anchor)
        assertTrue("M10 invariant: entryHigh <= spot * 0.999", trendPullback.entryHigh <= 100.0 * 0.999 + 1e-9)

        val rangePlan = TradingConfluenceSetupBuilder.buildEntryPlan(
            tech = baseTech(regime = MarketRegime.RANGING, atrPct = 0.50),
            orderBookWalls = null,
            verdict = TradingVerdict.BUY,
            score = 30,
            activePillarCount = 3,
            hasConflict = false,
            executedFlowScore = 10,
            smartAlerts = emptyList()
        )
        val rangePullback = rangePlan.setups.first { it.style == EntrySetupStyle.CONSERVATIVE_PULLBACK }
        assertEquals(EntrySetupAnchor.EMA_BAND, rangePullback.anchor)
        assertTrue("M10 invariant: entryHigh <= spot * 0.999", rangePullback.entryHigh <= 100.0 * 0.999 + 1e-9)
    }

    @Test
    fun `SQUEEZE_BREAKOUT selects KELTNER_CHANNEL when closest valid support`() {
        val plan = TradingConfluenceSetupBuilder.buildEntryPlan(
            tech = baseTech(
                regime = MarketRegime.SQUEEZE_BREAKOUT,
                atrPct = 0.50,
                emaShort = 99.95, // too close to spot, ignored
                emaLong = 98.7,
                bollMiddle = 99.0,
                bollLower = 98.4,
                keltnerMiddle = 99.65,
                keltnerLower = 98.9
            ),
            orderBookWalls = null,
            verdict = TradingVerdict.BUY,
            score = 30,
            activePillarCount = 3,
            hasConflict = false,
            executedFlowScore = 25,
            smartAlerts = emptyList()
        )
        val pullback = plan.setups.first { it.style == EntrySetupStyle.CONSERVATIVE_PULLBACK }
        assertEquals(EntrySetupAnchor.KELTNER_CHANNEL, pullback.anchor)
        assertTrue(pullback.entryHigh <= 100.0 * 0.999 + 1e-9)
    }

    @Test
    fun `Fibonacci Golden Zone bonus prioritizes confluent EMA21 over slightly closer EMA9`() {
        val plan = TradingConfluenceSetupBuilder.buildEntryPlan(
            tech = baseTech(
                regime = MarketRegime.TRENDING_UP,
                atrPct = 0.60,
                emaShort = 99.60, // -0.40% from spot, NOT in Golden Zone
                emaLong = 99.45, // -0.55% from spot, INSIDE Golden Zone [99.2, 99.5]
                bollMiddle = 98.9,
                keltnerMiddle = 98.8,
                fibLow = 99.20,
                fibHigh = 99.45
            ),
            orderBookWalls = null,
            verdict = TradingVerdict.BUY,
            score = 30,
            activePillarCount = 3,
            hasConflict = false,
            executedFlowScore = 20,
            smartAlerts = emptyList()
        )
        val pullback = plan.setups.first { it.style == EntrySetupStyle.CONSERVATIVE_PULLBACK }
        assertEquals(EntrySetupAnchor.EMA_BAND, pullback.anchor)
    }

    @Test
    fun `RANGING uses VWAP lower band when closer than EMA21 and enforces M10`() {
        val plan = TradingConfluenceSetupBuilder.buildEntryPlan(
            tech = baseTech(
                regime = MarketRegime.RANGING,
                atrPct = 0.45,
                emaShort = 99.75, // ignored in RANGING
                emaLong = 98.8,
                vwap = 100.3, // above spot
                vwapLower = 99.45,
                bollLower = 98.5,
                keltnerLower = 98.7
            ),
            orderBookWalls = null,
            verdict = TradingVerdict.BUY,
            score = 30,
            activePillarCount = 3,
            hasConflict = false,
            executedFlowScore = 10,
            smartAlerts = emptyList()
        )
        val pullback = plan.setups.first { it.style == EntrySetupStyle.CONSERVATIVE_PULLBACK }
        assertEquals(EntrySetupAnchor.VWAP, pullback.anchor)
        assertTrue(pullback.entryHigh <= 100.0 * 0.999 + 1e-9)
    }

    @Test
    fun `low ATR pair tightens pullback center gap below 0_40 pct while keeping M10 buffer`() {
        val plan = TradingConfluenceSetupBuilder.buildEntryPlan(
            tech = baseTech(
                regime = MarketRegime.TRENDING_UP,
                atrPct = 0.40,
                emaShort = 99.78 // -0.22% below spot
            ),
            orderBookWalls = null,
            verdict = TradingVerdict.BUY,
            score = 30,
            activePillarCount = 3,
            hasConflict = false,
            executedFlowScore = 20,
            smartAlerts = emptyList()
        )
        val pullback = plan.setups.first { it.style == EntrySetupStyle.CONSERVATIVE_PULLBACK }
        // With atr=0.40%, adaptiveMinPullbackGap = 0.20%, so pullbackTrigger is closer than -0.40%
        assertTrue("Expected pullback closer than -0.40% on low ATR, got ${pullback.entryDistancePct}%", pullback.entryDistancePct > -0.35)
        assertTrue("M10 invariant: entryHigh <= spot * 0.999", pullback.entryHigh <= 100.0 * 0.999 + 1e-9)
    }

    @Test
    fun `short rally respects regime-aware anchors and M10 lower buffer`() {
        val plan = TradingConfluenceSetupBuilder.buildEntryPlan(
            tech = baseTech(
                regime = MarketRegime.TRENDING_DOWN,
                atrPct = 0.45,
                emaShort = 100.30,
                emaLong = 100.90,
                bollUpper = 101.4,
                bollMiddle = 100.6,
                keltnerMiddle = 100.55,
                keltnerUpper = 101.2
            ),
            orderBookWalls = null,
            verdict = TradingVerdict.SELL,
            score = -30,
            activePillarCount = 3,
            hasConflict = false,
            executedFlowScore = -20,
            smartAlerts = emptyList()
        )
        val rally = plan.setups.first { it.style == EntrySetupStyle.CONSERVATIVE_PULLBACK }
        assertEquals(EntrySetupDirection.SHORT, rally.direction)
        assertEquals(EntrySetupAnchor.EMA_FAST, rally.anchor)
        assertTrue("M10 invariant: entryLow >= spot * 1.001", rally.entryLow >= 100.0 * 1.001 - 1e-9)
    }

    @Test
    fun `analyzeTechnicalContext populates VWAP bands Keltner and Fibonacci Golden Zone`() {
        val count = 40
        val baseTs = 1_700_000_000_000L
        val closes = (0 until count).map { i -> 100.0 + i * 0.2 + if (i % 3 == 0) -0.15 else 0.1 }
        val highs = closes.map { it + 0.5 }
        val lows = closes.map { it - 0.5 }
        val volumes = List(count) { 1000.0 + it * 25.0 }
        val timestamps = (0 until count).map { baseTs + it * 15L * 60_000L }

        val snapshot = TradingConfluenceSetupBuilder.analyzeTechnicalContext(
            prices = closes,
            highs = highs,
            lows = lows,
            volumes = volumes,
            timestamps = timestamps,
            fallbackSpotPrice = closes.last()
        )

        assertNotNull(snapshot.vwapPrice)
        assertNotNull(snapshot.vwapUpper)
        assertNotNull(snapshot.vwapLower)
        assertNotNull(snapshot.keltnerUpper)
        assertNotNull(snapshot.keltnerMiddle)
        assertNotNull(snapshot.keltnerLower)
        assertNotNull(snapshot.fibGoldenZoneLow)
        assertNotNull(snapshot.fibGoldenZoneHigh)
        assertTrue(snapshot.keltnerUpper!! > snapshot.keltnerMiddle!!)
        assertTrue(snapshot.keltnerMiddle!! > snapshot.keltnerLower!!)
        assertTrue(snapshot.fibGoldenZoneHigh!! > snapshot.fibGoldenZoneLow!!)
    }

    @Test
    fun `detectMarketRegime uses TTM Squeeze when Keltner bounds are present`() {
        // Narrow bandwidth (0.020 <= 0.032) but Bollinger pokes OUTSIDE Keltner -> NOT a squeeze
        val notSqueeze = TradingConfluenceSetupBuilder.detectMarketRegime(
            spot = 100.0,
            emaShort = 100.2,
            emaLong = 100.0,
            emaSpreadPct = 0.2,
            vwapPrice = 100.0,
            bollBandwidth = 0.020,
            hasValidVolatility = true,
            atrPercent = 0.8,
            bollUpper = 101.0,
            bollLower = 99.0,
            keltnerUpper = 100.8,
            keltnerLower = 99.2
        )
        assertEquals(MarketRegime.RANGING, notSqueeze)

        // Bollinger fully INSIDE Keltner -> genuine TTM SQUEEZE_BREAKOUT even if bandwidth > 0.032
        val ttmSqueeze = TradingConfluenceSetupBuilder.detectMarketRegime(
            spot = 100.0,
            emaShort = 100.2,
            emaLong = 100.0,
            emaSpreadPct = 0.2,
            vwapPrice = 100.0,
            bollBandwidth = 0.038,
            hasValidVolatility = true,
            atrPercent = 1.0,
            bollUpper = 101.5,
            bollLower = 98.5,
            keltnerUpper = 101.8,
            keltnerLower = 98.2
        )
        assertEquals(MarketRegime.SQUEEZE_BREAKOUT, ttmSqueeze)

        // Fallback when Keltner bounds are absent
        val fallbackSqueeze = TradingConfluenceSetupBuilder.detectMarketRegime(
            spot = 100.0,
            emaShort = 100.2,
            emaLong = 100.0,
            emaSpreadPct = 0.2,
            vwapPrice = 100.0,
            bollBandwidth = 0.020,
            hasValidVolatility = true,
            atrPercent = 0.8
        )
        assertEquals(MarketRegime.SQUEEZE_BREAKOUT, fallbackSqueeze)
    }

    @Test
    fun `detectOverextendedAlerts catches double-band break outside both Bollinger and Keltner`() {
        val techUp = baseTech(
            spot = 102.0,
            regime = MarketRegime.TRENDING_UP,
            bollUpper = 101.5,
            keltnerUpper = 101.4
        ).copy(rsiValue = 69.0, bollPctB = 0.85, vwapDistancePct = 1.0)
        val alertsUp = TradingConfluenceSetupBuilder.detectOverextendedAlerts(
            tech = techUp,
            orderBookWalls = null,
            score = 25
        )
        assertTrue(ConfluenceSmartAlert.OVEREXTENDED_BUY in alertsUp)

        val techDown = baseTech(
            spot = 97.8,
            regime = MarketRegime.TRENDING_DOWN,
            bollLower = 98.2,
            keltnerLower = 98.4
        ).copy(rsiValue = 31.0, bollPctB = 0.15, vwapDistancePct = -1.0)
        val alertsDown = TradingConfluenceSetupBuilder.detectOverextendedAlerts(
            tech = techDown,
            orderBookWalls = null,
            score = -25
        )
        assertTrue(ConfluenceSmartAlert.OVEREXTENDED_SELL in alertsDown)
    }
}
