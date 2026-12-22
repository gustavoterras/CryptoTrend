package br.com.terras.app.simbot.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SimCalibrationReportBuilderTest {

    private fun closedTrade(
        id: Long,
        profile: SimBotRiskProfile,
        direction: SimTradeDirection,
        pnlUsd: Double,
        score: Int,
        reason: SimTradeCloseReason,
        tp1Hit: Boolean,
        hadAppPause: Boolean,
        pillarScore: Int
    ) = SimulatedTrade(
        id = id,
        coinId = "bitcoin",
        coinSymbol = "BTC",
        coinName = "Bitcoin",
        coinImageUrl = "",
        profile = profile,
        direction = direction,
        status = SimTradeStatus.CLOSED,
        setupStyle = "CONSERVATIVE_PULLBACK",
        setupAnchor = "VWAP",
        horizon = "SHORT_TERM",
        entryLow = 99.0,
        entryHigh = 100.0,
        entryTriggerPrice = 99.5,
        avgEntryPrice = 99.5,
        initialStopLossPrice = 95.0,
        currentStopLossPrice = 99.5,
        target1Price = 105.0,
        target2Price = 110.0,
        plannedRiskReward = 2.0,
        riskAllocatedUsd = 100.0,
        initialQuantity = 10.0,
        remainingQuantity = 0.0,
        reservedMarginUsd = 0.0,
        totalFeesUsd = 2.0,
        realizedPnlUsd = pnlUsd,
        closePrice = 105.0,
        closeReason = reason,
        tp1Hit = tp1Hit,
        tp1FillPrice = if (tp1Hit) 105.0 else null,
        tp1FilledAtMillis = if (tp1Hit) 2_000L else null,
        createdAtMillis = 1_000L * id,
        enteredAtMillis = 1_000L * id,
        closedAtMillis = 1_000L * id + 600_000L,
        expiresAtMillis = 99_999_999L,
        lastObservedPrice = 105.0,
        mfePct = 6.0,
        maePct = -1.5,
        hadAppPause = hadAppPause,
        entryScore = score,
        entryVerdict = "BUY",
        entryAgreementPct = 80,
        entryMarketRegime = "TRENDING_UP",
        entryAtrPct = 1.5,
        entryVwapDistancePct = 0.2,
        entrySmartAlerts = emptyList(),
        entryPillars = listOf(SimPillarSnapshot("TECHNICAL", true, pillarScore, 30, 30)),
        tp1Fraction = 0.5
    )

    @Test
    fun `report aggregates KPIs breakdowns equity curve and exports CSV and JSON`() {
        val trades = listOf(
            closedTrade(1, SimBotRiskProfile.MODERATE, SimTradeDirection.LONG, 200.0, 75, SimTradeCloseReason.TP2, true, false, 70),
            closedTrade(2, SimBotRiskProfile.CONSERVATIVE, SimTradeDirection.LONG, -50.0, 72, SimTradeCloseReason.SL_FULL, false, true, 10),
            closedTrade(3, SimBotRiskProfile.ADVANCED, SimTradeDirection.SHORT, 100.0, -65, SimTradeCloseReason.TP1_BE, true, false, -60)
        )

        val report = SimCalibrationReportBuilder.build(trades, initialEquityUsd = 10_000.0)
        assertEquals(3, report.totalClosedTrades)
        assertEquals(2, report.winCount)
        assertEquals(1, report.lossCount)
        assertEquals(250.0, report.netPnlUsd, 0.01)
        assertEquals(6.0, report.profitFactor, 0.01) // 300 / 50
        assertEquals(4, report.equityCurve.size)
        assertEquals(2, report.bySessionIntegrity.size)
        assertEquals(1, report.byPillar.size)
        assertEquals(2, report.byPillar.single().alignedCount)

        val continuousOnly = SimCalibrationReportBuilder.build(
            trades,
            initialEquityUsd = 10_000.0,
            filter = SimReportFilter(onlyContinuousSessions = true)
        )
        assertEquals(2, continuousOnly.totalClosedTrades)

        val csv = SimCalibrationReportBuilder.exportCsv(report.filteredTrades)
        assertTrue(csv.contains("entry_score"))
        assertTrue(csv.contains("opened_at,executed_at,closed_at"))
        assertTrue(csv.contains("1970-01-01T00:00:01Z"))
        assertTrue(csv.contains("BTC"))

        val json = SimCalibrationReportBuilder.exportJson(report)
        assertTrue(json.contains("\"totalClosedTrades\": 3"))
        assertTrue(json.contains("\"style\":\"CONSERVATIVE_PULLBACK\""))
        assertTrue(json.contains("\"regime\":\"TRENDING_UP\""))
        assertTrue(json.contains("\"openedAt\":\"1970-01-01T00:00:01Z\""))
        assertTrue(json.contains("\"executedAt\":\"1970-01-01T00:00:01Z\""))
        assertTrue(json.contains("\"closedAt\":\"1970-01-01T00:10:01Z\""))
    }
}
