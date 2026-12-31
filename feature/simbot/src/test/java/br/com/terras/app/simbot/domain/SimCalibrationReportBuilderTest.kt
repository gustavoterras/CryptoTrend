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
        assertTrue(json.contains("\"totalFeesUsd\":"))
        assertTrue(json.contains("\"avgRealizedR\":"))
        assertTrue(json.contains("\"bySetupStyle\":"))
        assertTrue(json.contains("\"byScoreBucket\":"))
        assertTrue(json.contains("\"avgEntry\":"))
        assertTrue(json.contains("\"tp1Hit\":"))
        assertTrue(json.contains("\"fillLatencyMs\":"))
        assertTrue(json.contains("\"riskUsd\":"))
        assertTrue(json.contains("\"feesUsd\":"))
        assertTrue(json.contains("\"style\":\"CONSERVATIVE_PULLBACK\""))
        assertTrue(json.contains("\"regime\":\"TRENDING_UP\""))
        assertTrue(json.contains("\"openedAt\":\"1970-01-01T00:00:01Z\""))
        assertTrue(json.contains("\"executedAt\":\"1970-01-01T00:00:01Z\""))
        assertTrue(json.contains("\"closedAt\":\"1970-01-01T00:10:01Z\""))
    }

    @Test
    fun `scoreBucket separates 30-34 and 35-44 cleanly`() {
        val trades = listOf(
            closedTrade(1, SimBotRiskProfile.ADVANCED, SimTradeDirection.LONG, 40.0, 32, SimTradeCloseReason.TP2, true, false, 30),
            closedTrade(2, SimBotRiskProfile.ADVANCED, SimTradeDirection.LONG, -20.0, 40, SimTradeCloseReason.SL_FULL, false, false, 35),
            closedTrade(3, SimBotRiskProfile.ADVANCED, SimTradeDirection.LONG, -10.0, 25, SimTradeCloseReason.SL_FULL, false, false, 20)
        )
        val report = SimCalibrationReportBuilder.build(trades, initialEquityUsd = 10_000.0)
        val buckets = report.byScoreBucket.map { it.key }.toSet()
        assertTrue("Expected 30-34 bucket in $buckets", "30-34" in buckets)
        assertTrue("Expected 35-44 bucket in $buckets", "35-44" in buckets)
        assertTrue("Expected <30 bucket in $buckets", "<30" in buckets)
    }

    @Test
    fun `institutional metrics drawdown duration streaks fill type and htf alignment are computed and exported`() {
        val baseTs = 1_700_000_000_000L
        val t1 = closedTrade(1, SimBotRiskProfile.MODERATE, SimTradeDirection.LONG, 300.0, 75, SimTradeCloseReason.TP2, true, false, 70)
            .copy(createdAtMillis = baseTs, enteredAtMillis = baseTs + 200L, closedAtMillis = baseTs + 600_000L) // INSTANT, peak 10300
        val t2 = closedTrade(2, SimBotRiskProfile.MODERATE, SimTradeDirection.LONG, -150.0, 60, SimTradeCloseReason.SL_FULL, false, false, 40)
            .copy(createdAtMillis = baseTs + 600_000L, enteredAtMillis = baseTs + 610_000L, closedAtMillis = baseTs + 2_400_000L) // DELAYED, eq 10150 (30m DD)
        val t3 = closedTrade(3, SimBotRiskProfile.MODERATE, SimTradeDirection.SHORT, -100.0, -55, SimTradeCloseReason.SL_FULL, false, false, -40)
            .copy(createdAtMillis = baseTs + 2_400_000L, enteredAtMillis = baseTs + 2_400_100L, closedAtMillis = baseTs + 4_200_000L) // INSTANT, eq 10050 (60m DD)
        val t4 = closedTrade(4, SimBotRiskProfile.MODERATE, SimTradeDirection.LONG, 400.0, 80, SimTradeCloseReason.TP2, true, false, 75)
            .copy(createdAtMillis = baseTs + 4_200_000L, enteredAtMillis = baseTs + 4_200_050L, closedAtMillis = baseTs + 6_000_000L) // INSTANT, eq 10450

        val htfMap = mapOf(
            1L to "BULLISH",  // LONG + BULLISH -> ALIGNED
            2L to "BEARISH",  // LONG + BEARISH -> COUNTER
            3L to "NEUTRAL",  // NEUTRAL
            4L to "UNKNOWN"   // UNKNOWN
        )

        val report = SimCalibrationReportBuilder.build(
            allTrades = listOf(t1, t2, t3, t4),
            initialEquityUsd = 10_000.0,
            htfTrendByTradeId = htfMap
        )

        assertTrue("Expected positive Sharpe ratio, got ${report.sharpeRatio}", report.sharpeRatio > 0.0)
        assertTrue("Expected positive Sortino ratio, got ${report.sortinoRatio}", report.sortinoRatio > 0.0)
        assertTrue("Expected positive Calmar ratio, got ${report.calmarRatio}", report.calmarRatio > 0.0)
        assertTrue("Expected positive SQN, got ${report.sqn}", report.sqn > 0.0)
        assertEquals(2, report.maxConsecutiveLosses)
        assertEquals(60L, report.maxDrawdownDurationMinutes)

        val fillKeys = report.byFillType.associateBy { it.key }
        assertEquals(3, fillKeys["INSTANT"]?.tradeCount)
        assertEquals(1, fillKeys["DELAYED"]?.tradeCount)

        val htfKeys = report.byHtfAlignment.associateBy { it.key }
        assertEquals(1, htfKeys["ALIGNED"]?.tradeCount)
        assertEquals(1, htfKeys["COUNTER"]?.tradeCount)
        assertEquals(1, htfKeys["NEUTRAL"]?.tradeCount)
        assertEquals(1, htfKeys["UNKNOWN"]?.tradeCount)

        val json = SimCalibrationReportBuilder.exportJson(report)
        assertTrue(json.contains("\"sharpeRatio\":"))
        assertTrue(json.contains("\"sortinoRatio\":"))
        assertTrue(json.contains("\"calmarRatio\":"))
        assertTrue(json.contains("\"sqn\":"))
        assertTrue(json.contains("\"maxDrawdownDurationMinutes\": 60"))
        assertTrue(json.contains("\"maxConsecutiveLosses\": 2"))
        assertTrue(json.contains("\"byFillType\":"))
        assertTrue(json.contains("\"byHtfAlignment\":"))
    }

    @Test
    fun `csv and json exports include close price distance and event detail for invalidated orders`() {
        val invalidated = closedTrade(
            id = 42L,
            profile = SimBotRiskProfile.ADVANCED,
            direction = SimTradeDirection.LONG,
            pnlUsd = 0.0,
            score = 35,
            reason = SimTradeCloseReason.SIGNAL_INVALIDATED,
            tp1Hit = false,
            hadAppPause = false,
            pillarScore = 35
        ).copy(
            coinId = "solana",
            coinSymbol = "SOL",
            status = SimTradeStatus.CANCELLED,
            avgEntryPrice = 59.70,
            closePrice = 59.74,
            enteredAtMillis = null
        )
        val event = SimulatedTradeEvent(
            tradeId = 42L,
            type = SimTradeEventType.CANCELLED,
            price = 59.74,
            detail = "Ordem armada cancelada no gatilho: score caiu \"baixo\" · entrada $59.70 · preço $59.74 (+0.07%)",
            timestampMillis = 5_000L
        )
        val eventsByTradeId = mapOf(42L to event)
        val report = SimCalibrationReportBuilder.build(listOf(invalidated), initialEquityUsd = 1_000.0)

        val csv = SimCalibrationReportBuilder.exportCsv(report.filteredTrades, eventsByTradeId)
        assertTrue(csv.contains("close_price,close_distance_pct,event_detail"))
        assertTrue(csv.contains("59.740000,0.07,"))
        assertTrue(csv.contains("\"\"baixo\"\""))

        val json = SimCalibrationReportBuilder.exportJson(report, eventsByTradeId)
        assertTrue(json.contains("\"closePrice\":59.740000"))
        assertTrue(json.contains("\"eventDistancePct\":0.07"))
        assertTrue(json.contains("\"eventDetail\":\"Ordem armada cancelada no gatilho: score caiu \\\"baixo\\\""))
    }

    @Test
    fun `byHtfAlignment and exports read persisted entryHtfTrend directly`() {
        val aligned = closedTrade(
            id = 10L,
            profile = SimBotRiskProfile.ADVANCED,
            direction = SimTradeDirection.LONG,
            pnlUsd = 20.0,
            score = 40,
            reason = SimTradeCloseReason.TP2,
            tp1Hit = true,
            hadAppPause = false,
            pillarScore = 40
        ).copy(entryHtfTrend = "BULLISH")
        val counter = closedTrade(
            id = 11L,
            profile = SimBotRiskProfile.ADVANCED,
            direction = SimTradeDirection.LONG,
            pnlUsd = -10.0,
            score = 35,
            reason = SimTradeCloseReason.SL_FULL,
            tp1Hit = false,
            hadAppPause = false,
            pillarScore = 35
        ).copy(entryHtfTrend = "BEARISH")
        val neutral = closedTrade(
            id = 12L,
            profile = SimBotRiskProfile.ADVANCED,
            direction = SimTradeDirection.SHORT,
            pnlUsd = 5.0,
            score = -35,
            reason = SimTradeCloseReason.DEFENSIVE_BE,
            tp1Hit = false,
            hadAppPause = false,
            pillarScore = -35
        ).copy(entryHtfTrend = "NEUTRAL")

        val report = SimCalibrationReportBuilder.build(
            allTrades = listOf(aligned, counter, neutral),
            initialEquityUsd = 1_000.0
        )

        val htfKeys = report.byHtfAlignment.associateBy { it.key }
        assertEquals(1, htfKeys["ALIGNED"]?.tradeCount)
        assertEquals(1, htfKeys["COUNTER"]?.tradeCount)
        assertEquals(1, htfKeys["NEUTRAL"]?.tradeCount)
        assertEquals(null, htfKeys["UNKNOWN"])

        val csv = SimCalibrationReportBuilder.exportCsv(report.filteredTrades)
        assertTrue(csv.contains(",htf_trend,htf_alignment"))
        assertTrue(csv.contains(",BULLISH,ALIGNED"))
        assertTrue(csv.contains(",BEARISH,COUNTER"))
        assertTrue(csv.contains(",NEUTRAL,NEUTRAL"))

        val json = SimCalibrationReportBuilder.exportJson(report)
        assertTrue(json.contains("\"htfTrend\":\"BULLISH\",\"htfAlignment\":\"ALIGNED\""))
        assertTrue(json.contains("\"htfTrend\":\"BEARISH\",\"htfAlignment\":\"COUNTER\""))
        assertTrue(json.contains("\"htfTrend\":\"NEUTRAL\",\"htfAlignment\":\"NEUTRAL\""))
    }

    @Test
    fun `localDateRangeToBounds returns inclusive bounds and normalizes reversed dates`() {
        val zone = java.time.ZoneOffset.UTC
        val d1 = java.time.LocalDate.of(2026, 12, 20)
        val d2 = java.time.LocalDate.of(2026, 12, 22)

        val (startMs, endMs) = SimCalibrationReportBuilder.localDateRangeToBounds(d1, d2, zone)
        val (revStartMs, revEndMs) = SimCalibrationReportBuilder.localDateRangeToBounds(d2, d1, zone)

        assertEquals(java.time.Instant.parse("2026-12-20T00:00:00Z").toEpochMilli(), startMs)
        assertEquals(java.time.Instant.parse("2026-12-22T23:59:59.999Z").toEpochMilli(), endMs)
        assertEquals(startMs, revStartMs)
        assertEquals(endMs, revEndMs)
    }

    @Test
    fun `buildDailyPnlMap groups wins losses fees and skipped ignoring active date filter`() {
        val zone = java.time.ZoneOffset.UTC
        val day1Win = closedTrade(1, SimBotRiskProfile.ADVANCED, SimTradeDirection.LONG, 12.0, 40, SimTradeCloseReason.TP2, true, false, 40)
            .copy(
                createdAtMillis = java.time.Instant.parse("2026-12-20T10:00:00Z").toEpochMilli(),
                closedAtMillis = java.time.Instant.parse("2026-12-20T12:00:00Z").toEpochMilli(),
                totalFeesUsd = 0.5
            )
        val day1Loss = closedTrade(2, SimBotRiskProfile.ADVANCED, SimTradeDirection.LONG, -4.0, 35, SimTradeCloseReason.SL_FULL, false, false, 30)
            .copy(
                createdAtMillis = java.time.Instant.parse("2026-12-20T14:00:00Z").toEpochMilli(),
                closedAtMillis = java.time.Instant.parse("2026-12-20T15:00:00Z").toEpochMilli(),
                totalFeesUsd = 0.25
            )
        val day1Cancelled = day1Loss.copy(
            id = 3,
            status = SimTradeStatus.CANCELLED,
            realizedPnlUsd = 0.0,
            totalFeesUsd = 0.0,
            closedAtMillis = java.time.Instant.parse("2026-12-20T18:00:00Z").toEpochMilli()
        )
        val day2Loss = closedTrade(4, SimBotRiskProfile.ADVANCED, SimTradeDirection.SHORT, -7.5, -45, SimTradeCloseReason.SL_FULL, false, false, -40)
            .copy(
                createdAtMillis = java.time.Instant.parse("2026-12-21T08:00:00Z").toEpochMilli(),
                closedAtMillis = java.time.Instant.parse("2026-12-21T09:00:00Z").toEpochMilli(),
                totalFeesUsd = 0.4
            )
        val day3Expired = day2Loss.copy(
            id = 5,
            status = SimTradeStatus.EXPIRED,
            realizedPnlUsd = 0.0,
            totalFeesUsd = 0.0,
            closedAtMillis = java.time.Instant.parse("2026-12-22T23:59:59Z").toEpochMilli()
        )

        val (filterStart, filterEnd) = SimCalibrationReportBuilder.localDateRangeToBounds(
            java.time.LocalDate.of(2026, 12, 21),
            java.time.LocalDate.of(2026, 12, 21),
            zone
        )
        val filter = SimReportFilter(startTimeMillis = filterStart, endTimeMillis = filterEnd)

        val dailyMap = SimCalibrationReportBuilder.buildDailyPnlMap(
            allTrades = listOf(day1Win, day1Loss, day1Cancelled, day2Loss, day3Expired),
            filter = filter,
            zoneId = zone
        )

        assertEquals(3, dailyMap.size)
        val d1 = dailyMap[java.time.LocalDate.of(2026, 12, 20)]!!
        assertEquals(8.0, d1.netPnlUsd, 0.001)
        assertEquals(2, d1.closedCount)
        assertEquals(1, d1.winCount)
        assertEquals(1, d1.lossCount)
        assertEquals(50.0, d1.winRatePct, 0.001)
        assertEquals(0.75, d1.feesUsd, 0.001)
        assertEquals(1, d1.cancelledOrExpiredCount)

        val d2 = dailyMap[java.time.LocalDate.of(2026, 12, 21)]!!
        assertEquals(-7.5, d2.netPnlUsd, 0.001)
        assertEquals(1, d2.closedCount)
        assertEquals(0, d2.winCount)
        assertEquals(1, d2.lossCount)

        val d3 = dailyMap[java.time.LocalDate.of(2026, 12, 22)]!!
        assertEquals(0, d3.closedCount)
        assertEquals(1, d3.cancelledOrExpiredCount)

        val rangeReport = SimCalibrationReportBuilder.build(
            allTrades = listOf(day1Win, day1Loss, day1Cancelled, day2Loss, day3Expired),
            initialEquityUsd = 1_000.0,
            filter = filter
        )
        assertEquals(1, rangeReport.totalClosedTrades)
        assertEquals(0, rangeReport.totalCancelledOrExpired)
        assertEquals(-7.5, rangeReport.netPnlUsd, 0.001)
        assertEquals(1, rangeReport.filteredTrades.size)

        val json = SimCalibrationReportBuilder.exportJson(rangeReport)
        assertTrue(json.contains("\"periodStart\": \"2026-12-21T00:00:00Z\""))
        assertTrue(json.contains("\"periodEnd\": \"2026-12-21T23:59:59.999Z\""))
        assertTrue(json.contains("\"id\":4,"))
        assertTrue(!json.contains("\"id\":1,"))
        assertTrue(!json.contains("\"id\":5,"))
    }
}
