package br.com.terras.app.coins.detail.presentation

import br.com.terras.app.simbot.domain.SimBotChartOverlay
import br.com.terras.app.simbot.domain.SimBotRiskProfile
import br.com.terras.app.simbot.domain.SimTradeCloseReason
import br.com.terras.app.simbot.domain.SimTradeDirection
import br.com.terras.app.simbot.domain.SimTradeStatus
import br.com.terras.app.simbot.domain.SimulatedTrade
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChartSimBotLevelsRendererTest {

    private fun sampleTrade(
        status: SimTradeStatus,
        direction: SimTradeDirection = SimTradeDirection.LONG,
        entryTrigger: Double = 70_000.0,
        avgEntry: Double = 70_050.0,
        sl: Double = 68_500.0,
        tp1: Double = 71_500.0,
        tp2: Double = 73_500.0,
        tp1Hit: Boolean = false
    ): SimulatedTrade = SimulatedTrade(
        id = 1L,
        coinId = "bitcoin",
        coinSymbol = "BTC",
        coinName = "Bitcoin",
        coinImageUrl = "",
        profile = SimBotRiskProfile.ADVANCED,
        direction = direction,
        status = status,
        setupStyle = "PULLBACK",
        setupAnchor = "EMA20",
        horizon = "SHORT_TERM",
        entryLow = entryTrigger - 50.0,
        entryHigh = entryTrigger + 50.0,
        entryTriggerPrice = entryTrigger,
        avgEntryPrice = avgEntry,
        initialStopLossPrice = sl,
        currentStopLossPrice = sl,
        target1Price = tp1,
        target2Price = tp2,
        plannedRiskReward = 2.0,
        riskAllocatedUsd = 20.0,
        initialQuantity = 0.01,
        remainingQuantity = 0.01,
        reservedMarginUsd = 200.0,
        totalFeesUsd = 0.2,
        realizedPnlUsd = 0.0,
        closePrice = null,
        closeReason = SimTradeCloseReason.NONE,
        tp1Hit = tp1Hit,
        tp1FillPrice = null,
        tp1FilledAtMillis = null,
        createdAtMillis = 1_000L,
        enteredAtMillis = if (status.isPositionOpen) 2_000L else null,
        closedAtMillis = null,
        expiresAtMillis = 999_000L,
        lastObservedPrice = 70_100.0,
        mfePct = 0.0,
        maePct = 0.0,
        hadAppPause = false,
        entryScore = 65,
        entryVerdict = "STRONG_BUY",
        entryAgreementPct = 80,
        entryMarketRegime = "TRENDING_UP",
        entryAtrPct = 1.2,
        entryVwapDistancePct = 0.3,
        entrySmartAlerts = emptyList(),
        entryPillars = emptyList(),
        tp1Fraction = 0.5
    )

    @Test
    fun `WHEN trade is ARMED THEN resolves only entry trigger level without SL or TP`() {
        val overlay = SimBotChartOverlay(
            activeTrade = sampleTrade(status = SimTradeStatus.ARMED, direction = SimTradeDirection.SHORT, avgEntry = 0.0)
        )

        val levels = resolveSimBotChartLevels(overlay)

        assertEquals(1, levels.size)
        assertEquals(SimBotLevelKind.ENTRY, levels[0].kind)
        assertEquals("SHORT", levels[0].label)
        assertEquals(70_000.0, levels[0].priceUsd, 0.001)
    }

    @Test
    fun `WHEN trade is OPEN THEN resolves avgEntry, SL, TP1, and TP2`() {
        val overlay = SimBotChartOverlay(
            activeTrade = sampleTrade(status = SimTradeStatus.OPEN, tp1Hit = false)
        )

        val levels = resolveSimBotChartLevels(overlay)

        assertEquals(4, levels.size)
        assertEquals(listOf("LONG", "SL", "TP1", "TP2"), levels.map { it.label })
        assertEquals(70_050.0, levels[0].priceUsd, 0.001)
    }

    @Test
    fun `WHEN TP1 is already hit THEN hides TP1 while keeping entry, SL, and TP2`() {
        val overlay = SimBotChartOverlay(
            activeTrade = sampleTrade(status = SimTradeStatus.PARTIAL_TP1, tp1Hit = true)
        )

        val levels = resolveSimBotChartLevels(overlay)

        assertEquals(listOf("LONG", "SL", "TP2"), levels.map { it.label })
    }

    @Test
    fun `WHEN timeframe price range changes THEN classifies in-range vs above vs below levels without clamping`() {
        val levels = resolveSimBotChartLevels(
            SimBotChartOverlay(activeTrade = sampleTrade(status = SimTradeStatus.OPEN))
        )

        // Tight 15m visible window: only LONG (70,050) sits inside 69,500..70,800
        val tight15m = classifySimBotLevels(
            levels = levels,
            minVisiblePrice = 69_500.0,
            maxVisiblePrice = 70_800.0
        )
        assertEquals(listOf("LONG"), tight15m.inRange.map { it.label })
        assertEquals(listOf("TP1", "TP2"), tight15m.aboveRange.map { it.label })
        assertEquals(listOf("SL"), tight15m.belowRange.map { it.label })

        // Wide 1D visible window: all 4 levels sit inside 67,000..75,000
        val wide1d = classifySimBotLevels(
            levels = levels,
            minVisiblePrice = 67_000.0,
            maxVisiblePrice = 75_000.0
        )
        assertEquals(4, wide1d.inRange.size)
        assertTrue(wide1d.aboveRange.isEmpty())
        assertTrue(wide1d.belowRange.isEmpty())
    }

    @Test
    fun `WHEN badges are vertically close on wide timeframe THEN separates badges while preserving exact lineY`() {
        val l1 = SimBotChartLevel(SimBotLevelKind.TARGET_2, "TP2", 73_500.0)
        val l2 = SimBotChartLevel(SimBotLevelKind.TARGET_1, "TP1", 71_500.0)
        val l3 = SimBotChartLevel(SimBotLevelKind.ENTRY, "LONG", 70_050.0)

        val placements = resolveSimBotBadgePlacements(
            entries = listOf(l1 to 100f, l2 to 104f, l3 to 108f),
            minY = 20f,
            maxY = 300f,
            minSpacingPx = 20f
        )

        assertEquals(3, placements.size)
        // Exact lineY values are never mutated
        assertEquals(100f, placements[0].lineY, 0.01f)
        assertEquals(104f, placements[1].lineY, 0.01f)
        assertEquals(108f, placements[2].lineY, 0.01f)
        // Badge centers are pushed apart by at least minSpacingPx
        assertTrue(placements[1].badgeCenterY - placements[0].badgeCenterY >= 19.9f)
        assertTrue(placements[2].badgeCenterY - placements[1].badgeCenterY >= 19.9f)
    }

    @Test
    fun `WHEN multiple active orders exist for same coin THEN resolves all orders with indexed labels and per-order visibility`() {
        val openOrder = sampleTrade(
            status = SimTradeStatus.OPEN,
            direction = SimTradeDirection.LONG,
            avgEntry = 70_050.0,
            sl = 68_500.0,
            tp1 = 71_500.0,
            tp2 = 73_500.0,
            tp1Hit = true
        )
        val armedOrder = sampleTrade(
            status = SimTradeStatus.ARMED,
            direction = SimTradeDirection.SHORT,
            entryTrigger = 72_200.0,
            avgEntry = 0.0
        )
        val overlay = SimBotChartOverlay(
            activeTrade = openOrder,
            activeTrades = listOf(openOrder, armedOrder)
        )

        val levels = resolveSimBotChartLevels(overlay)

        assertEquals(
            listOf("#1 LONG", "#1 SL", "#1 TP2", "#2 SHORT"),
            levels.map { it.label }
        )
        assertEquals(70_050.0, levels[0].priceUsd, 0.001)
        assertEquals(72_200.0, levels[3].priceUsd, 0.001)
    }
}
