package br.com.terras.app.simbot.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SimBotProtectionEngineTest {

    private fun account(
        profile: SimBotRiskProfile = SimBotRiskProfile.MODERATE,
        initialEquityUsd: Double = 10_000.0,
        realizedEquityUsd: Double = 10_000.0
    ) = SimBotAccount(
        initialEquityUsd = initialEquityUsd,
        cashAvailableUsd = realizedEquityUsd,
        reservedMarginUsd = 0.0,
        realizedPnlUsd = realizedEquityUsd - initialEquityUsd,
        profile = profile,
        status = SimBotAccountStatus.ACTIVE,
        updatedAtMillis = 0L
    )

    private fun closedTrade(
        id: Long,
        coinId: String = "bitcoin",
        pnlUsd: Double,
        reason: SimTradeCloseReason,
        closedAtMillis: Long,
        profile: SimBotRiskProfile = SimBotRiskProfile.MODERATE
    ) = SimulatedTrade(
        id = id,
        coinId = coinId,
        coinSymbol = coinId.take(3).uppercase(),
        coinName = coinId,
        coinImageUrl = "",
        profile = profile,
        direction = SimTradeDirection.LONG,
        status = SimTradeStatus.CLOSED,
        setupStyle = "CONSERVATIVE_PULLBACK",
        setupAnchor = "VWAP",
        horizon = "SHORT_TERM",
        entryLow = 99.0,
        entryHigh = 100.0,
        entryTriggerPrice = 100.0,
        avgEntryPrice = 100.0,
        initialStopLossPrice = 95.0,
        currentStopLossPrice = 95.0,
        target1Price = 106.0,
        target2Price = 112.0,
        plannedRiskReward = 2.0,
        riskAllocatedUsd = 100.0,
        initialQuantity = 10.0,
        remainingQuantity = 0.0,
        reservedMarginUsd = 0.0,
        totalFeesUsd = 2.0,
        realizedPnlUsd = pnlUsd,
        closePrice = if (pnlUsd >= 0.0) 105.0 else 95.0,
        closeReason = reason,
        tp1Hit = reason == SimTradeCloseReason.TP1_BE || reason == SimTradeCloseReason.TP2,
        tp1FillPrice = if (reason == SimTradeCloseReason.TP1_BE || reason == SimTradeCloseReason.TP2) 106.0 else null,
        tp1FilledAtMillis = if (reason == SimTradeCloseReason.TP1_BE || reason == SimTradeCloseReason.TP2) closedAtMillis - 100_000L else null,
        createdAtMillis = closedAtMillis - 600_000L,
        enteredAtMillis = closedAtMillis - 500_000L,
        closedAtMillis = closedAtMillis,
        expiresAtMillis = closedAtMillis + 600_000L,
        lastObservedPrice = if (pnlUsd >= 0.0) 105.0 else 95.0,
        mfePct = 2.0,
        maePct = -2.0,
        hadAppPause = false,
        entryScore = 70,
        entryVerdict = "BUY",
        entryAgreementPct = 75,
        entryMarketRegime = "TRENDING_UP",
        entryAtrPct = 1.5,
        entryVwapDistancePct = 0.1,
        entrySmartAlerts = emptyList(),
        entryPillars = emptyList(),
        tp1Fraction = 0.5
    )

    private fun openTrade(
        id: Long,
        coinId: String = "ethereum",
        direction: SimTradeDirection = SimTradeDirection.LONG,
        avgEntryPrice: Double = 100.0,
        qty: Double = 10.0,
        lastPrice: Double = 100.0
    ) = SimulatedTrade(
        id = id,
        coinId = coinId,
        coinSymbol = "ETH",
        coinName = "Ethereum",
        coinImageUrl = "",
        profile = SimBotRiskProfile.MODERATE,
        direction = direction,
        status = SimTradeStatus.OPEN,
        setupStyle = "CONSERVATIVE_PULLBACK",
        setupAnchor = "VWAP",
        horizon = "SHORT_TERM",
        entryLow = 99.0,
        entryHigh = 100.0,
        entryTriggerPrice = 100.0,
        avgEntryPrice = avgEntryPrice,
        initialStopLossPrice = 90.0,
        currentStopLossPrice = 90.0,
        target1Price = 110.0,
        target2Price = 120.0,
        plannedRiskReward = 2.0,
        riskAllocatedUsd = 100.0,
        initialQuantity = qty,
        remainingQuantity = qty,
        reservedMarginUsd = avgEntryPrice * qty,
        totalFeesUsd = 1.0,
        realizedPnlUsd = 0.0,
        closePrice = null,
        closeReason = SimTradeCloseReason.NONE,
        tp1Hit = false,
        tp1FillPrice = null,
        tp1FilledAtMillis = null,
        createdAtMillis = 1_000L,
        enteredAtMillis = 2_000L,
        closedAtMillis = null,
        expiresAtMillis = 999_999_999L,
        lastObservedPrice = lastPrice,
        mfePct = 0.0,
        maePct = 0.0,
        hadAppPause = false,
        entryScore = 72,
        entryVerdict = "BUY",
        entryAgreementPct = 80,
        entryMarketRegime = "TRENDING_UP",
        entryAtrPct = 1.5,
        entryVwapDistancePct = 0.1,
        entrySmartAlerts = emptyList(),
        entryPillars = emptyList(),
        tp1Fraction = 0.5
    )

    @Test
    fun `stoplossGuard locks pair and global on negative SL_FULL and ignores positive exits`() {
        val now = 10L * 60L * 60_000L
        val nonNegativeExits = listOf(
            closedTrade(1, "bitcoin", pnlUsd = 10.0, reason = SimTradeCloseReason.DEFENSIVE_BE, closedAtMillis = now - 20_000L),
            closedTrade(2, "bitcoin", pnlUsd = 25.0, reason = SimTradeCloseReason.TP1_BE, closedAtMillis = now - 15_000L),
            closedTrade(3, "bitcoin", pnlUsd = 80.0, reason = SimTradeCloseReason.TP2, closedAtMillis = now - 10_000L),
            closedTrade(4, "bitcoin", pnlUsd = 0.0, reason = SimTradeCloseReason.SL_FULL, closedAtMillis = now - 5_000L)
        )

        val noLocks = SimBotProtectionEngine.evaluateNewLocks(
            profile = SimBotRiskProfile.MODERATE,
            account = account(),
            closedTrades = nonNegativeExits,
            activeTrades = emptyList(),
            existingLocks = emptyList(),
            lastObservedPricesByCoin = emptyMap(),
            nowMillis = now
        )
        assertTrue(noLocks.isEmpty())

        val negativeStops = listOf(
            closedTrade(10, "bitcoin", pnlUsd = -40.0, reason = SimTradeCloseReason.SL_FULL, closedAtMillis = now - 30_000L),
            closedTrade(11, "bitcoin", pnlUsd = -45.0, reason = SimTradeCloseReason.SL_FULL, closedAtMillis = now - 20_000L),
            closedTrade(12, "solana", pnlUsd = -35.0, reason = SimTradeCloseReason.SL_FULL, closedAtMillis = now - 10_000L)
        )

        val locks = SimBotProtectionEngine.evaluateNewLocks(
            profile = SimBotRiskProfile.MODERATE,
            account = account(realizedEquityUsd = 9_880.0),
            closedTrades = negativeStops,
            activeTrades = emptyList(),
            existingLocks = emptyList(),
            lastObservedPricesByCoin = emptyMap(),
            nowMillis = now
        )
        assertTrue(locks.any { it.reason == SimPairLockReason.STOPLOSS_GUARD_PAIR && it.coinId == "bitcoin" })
        assertTrue(locks.any { it.reason == SimPairLockReason.STOPLOSS_GUARD_GLOBAL && it.isGlobal })
        assertNotNull(SimBotProtectionEngine.activeLockFor("ethereum", locks, now + 1_000L))

        // Duplicate lock suppression while existing locks are still active
        val duplicateCheck = SimBotProtectionEngine.evaluateNewLocks(
            profile = SimBotRiskProfile.MODERATE,
            account = account(realizedEquityUsd = 9_880.0),
            closedTrades = negativeStops,
            activeTrades = emptyList(),
            existingLocks = locks,
            lastObservedPricesByCoin = emptyMap(),
            nowMillis = now + 1_000L
        )
        assertTrue(duplicateCheck.isEmpty())
    }

    @Test
    fun `rolling 24h drawdown catches split losses across midnight UTC uses real equity and includes unrealized PnL`() {
        val dayMs = 24L * 60L * 60_000L
        val midnightUtc = 100L * dayMs
        val nowAfterMidnight = midnightUtc + 5L * 60_000L // 00:05 UTC

        // Realized equity already dropped from 10,000 initial to 8,000 on prior days;
        // 23:55 UTC loss (-160) + 00:05 UTC loss (-125) = -285 on 8,285 window-start equity (~3.44%),
        // plus -150 unrealized loss on open trade => -435 / 8,285 = 5.25% >= 3.5% MODERATE limit.
        val closedAcrossMidnight = listOf(
            closedTrade(1, "bitcoin", pnlUsd = -160.0, reason = SimTradeCloseReason.SL_FULL, closedAtMillis = midnightUtc - 5L * 60_000L),
            closedTrade(2, "solana", pnlUsd = -125.0, reason = SimTradeCloseReason.SL_FULL, closedAtMillis = midnightUtc + 4L * 60_000L)
        )
        val openLosing = listOf(
            openTrade(id = 3, coinId = "ethereum", direction = SimTradeDirection.LONG, avgEntryPrice = 100.0, qty = 15.0, lastPrice = 90.0)
        )

        val status = SimBotEngine.evaluateDailyLossKillSwitch(
            account = account(profile = SimBotRiskProfile.MODERATE, initialEquityUsd = 10_000.0, realizedEquityUsd = 8_000.0),
            allTrades = closedAcrossMidnight,
            nowMillis = nowAfterMidnight,
            activeTrades = openLosing,
            lastObservedPricesByCoin = mapOf("ethereum" to 90.0)
        )
        assertTrue(status.isBreached)
        assertTrue(status.dailyLossPct > 5.0) // Would have been < 3.5% if anchored to initialEquityUsd=10_000 or reset at midnight

        // Without unrealized loss and anchored only to 00:05 trade (-125), it would NOT have breached.
        val withoutUnrealized = SimBotEngine.evaluateDailyLossKillSwitch(
            account = account(profile = SimBotRiskProfile.MODERATE, initialEquityUsd = 10_000.0, realizedEquityUsd = 8_000.0),
            allTrades = closedAcrossMidnight,
            nowMillis = nowAfterMidnight
        )
        assertFalse(withoutUnrealized.isBreached)
    }

    @Test
    fun `lowProfitPairs quarantines only the failing coin`() {
        val now = 72L * 60L * 60_000L
        val trades = listOf(
            closedTrade(1, "dogecoin", pnlUsd = -30.0, reason = SimTradeCloseReason.SL_FULL, closedAtMillis = now - 4 * 3_600_000L),
            closedTrade(2, "dogecoin", pnlUsd = -25.0, reason = SimTradeCloseReason.MANUAL, closedAtMillis = now - 3 * 3_600_000L),
            closedTrade(3, "dogecoin", pnlUsd = 10.0, reason = SimTradeCloseReason.TP1_BE, closedAtMillis = now - 2 * 3_600_000L),
            closedTrade(4, "dogecoin", pnlUsd = -20.0, reason = SimTradeCloseReason.EMERGENCY_CLOSE, closedAtMillis = now - 1 * 3_600_000L),
            closedTrade(5, "bitcoin", pnlUsd = 80.0, reason = SimTradeCloseReason.TP2, closedAtMillis = now - 3_600_000L)
        )

        val locks = SimBotProtectionEngine.evaluateNewLocks(
            profile = SimBotRiskProfile.MODERATE,
            account = account(realizedEquityUsd = 10_015.0),
            closedTrades = trades,
            activeTrades = emptyList(),
            existingLocks = emptyList(),
            lastObservedPricesByCoin = emptyMap(),
            nowMillis = now
        )
        assertEquals(1, locks.size)
        assertEquals(SimPairLockReason.LOW_PROFIT_PAIR, locks.single().reason)
        assertEquals("dogecoin", locks.single().coinId)
        assertNotNull(SimBotProtectionEngine.activeLockFor("dogecoin", locks, now + 1_000L))
        assertNull(SimBotProtectionEngine.activeLockFor("bitcoin", locks, now + 1_000L))
    }
}
