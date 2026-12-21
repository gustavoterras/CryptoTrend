package br.com.terras.app.simbot.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SimBotEngineTest {

    private fun sampleAccount(
        equity: Double = 10_000.0,
        profile: SimBotRiskProfile = SimBotRiskProfile.MODERATE
    ) = SimBotAccount(
        id = 1L,
        initialEquityUsd = equity,
        cashAvailableUsd = equity,
        reservedMarginUsd = 0.0,
        realizedPnlUsd = 0.0,
        profile = profile,
        status = SimBotAccountStatus.ACTIVE
    )

    private fun longSignal(
        score: Int = 72,
        price: Double = 100.0,
        style: String = "CONSERVATIVE_PULLBACK",
        rr: Double = 2.0,
        alerts: List<String> = emptyList(),
        hasConflict: Boolean = false
    ) = SimConfluenceSignalInput(
        coinId = "bitcoin",
        coinSymbol = "BTC",
        coinName = "Bitcoin",
        coinImageUrl = "",
        currentPriceUsd = price,
        timestampMillis = 1_000L,
        horizon = "SHORT_TERM",
        score = score,
        verdict = "BUY",
        agreementPercent = 80,
        marketRegime = "TRENDING_UP",
        atrPercent = 1.5,
        vwapPrice = 99.0,
        smartAlerts = alerts,
        pillars = listOf(
            SimPillarSnapshot("TECHNICAL", true, 75, 30, 30),
            SimPillarSnapshot("ORDER_BOOK", true, 60, 25, 25)
        ),
        setups = listOf(
            SimSetupCandidateInput(
                style = style,
                direction = SimTradeDirection.LONG,
                status = "READY",
                entryLow = 98.5,
                entryHigh = 99.5,
                entryTriggerPrice = 99.0,
                stopLossPrice = 94.0,
                target1Price = 104.0,
                target2Price = 109.0,
                riskRewardRatio = rr,
                anchor = "VWAP",
                isRecommended = true
            )
        ),
        hasConflict = hasConflict,
        isLoadingInitial = false
    )

    private fun shortSignal(score: Int = -75, price: Double = 100.0) = SimConfluenceSignalInput(
        coinId = "ethereum",
        coinSymbol = "ETH",
        coinName = "Ethereum",
        coinImageUrl = "",
        currentPriceUsd = price,
        timestampMillis = 1_000L,
        horizon = "SHORT_TERM",
        score = score,
        verdict = "SELL",
        agreementPercent = 80,
        marketRegime = "TRENDING_DOWN",
        atrPercent = 2.0,
        vwapPrice = 101.0,
        smartAlerts = emptyList(),
        pillars = listOf(
            SimPillarSnapshot("TECHNICAL", true, -70, 30, 30)
        ),
        setups = listOf(
            SimSetupCandidateInput(
                style = "CONSERVATIVE_PULLBACK",
                direction = SimTradeDirection.SHORT,
                status = "READY",
                entryLow = 100.5,
                entryHigh = 101.5,
                entryTriggerPrice = 101.0,
                stopLossPrice = 106.0,
                target1Price = 96.0,
                target2Price = 91.0,
                riskRewardRatio = 2.0,
                anchor = "EMA_BAND",
                isRecommended = true
            )
        ),
        hasConflict = false,
        isLoadingInitial = false
    )

    @Test
    fun `position sizing matches profile risk percentage and caps exposure`() {
        // Conservative: 0.5% of $10,000 = $50 risk. Entry $100, SL $95 -> riskPerUnit = $5 -> qty = 10 ($1,000 notional <= 20% cap)
        val conservative = SimBotEngine.calculatePositionSizing(
            equityUsd = 10_000.0,
            availableCashUsd = 10_000.0,
            profile = SimBotRiskProfile.CONSERVATIVE,
            entryPrice = 100.0,
            stopLossPrice = 95.0
        )
        assertNotNull(conservative)
        assertEquals(50.0, conservative!!.riskAllocatedUsd, 0.01)
        assertEquals(10.0, conservative.quantity, 0.0001)

        // Tight stop ($99.90) should cap notional at Conservative 25% ($2,500)
        val capped = SimBotEngine.calculatePositionSizing(
            equityUsd = 10_000.0,
            availableCashUsd = 10_000.0,
            profile = SimBotRiskProfile.CONSERVATIVE,
            entryPrice = 100.0,
            stopLossPrice = 99.90
        )
        assertNotNull(capped)
        assertEquals(2_500.0, capped!!.notionalUsd, 0.01)
    }

    @Test
    fun `sequential orders always cap at 50pct of remaining liquid cash under Advanced and never exhaust balance`() {
        var account = sampleAccount(equity = 10_000.0, profile = SimBotRiskProfile.ADVANCED)

        // Tight stop (1%) pushes raw risk sizing above 50% so every order hits the profile exposure cap
        fun fillOrder(coinId: String, symbol: String, now: Long): Double {
            val signal = longSignal(score = 72, price = 100.0).copy(
                coinId = coinId,
                coinSymbol = symbol,
                setups = listOf(
                    SimSetupCandidateInput(
                        style = "CONSERVATIVE_PULLBACK",
                        direction = SimTradeDirection.LONG,
                        status = "READY",
                        entryLow = 99.5,
                        entryHigh = 100.5,
                        entryTriggerPrice = 100.0,
                        stopLossPrice = 99.0,
                        target1Price = 102.0,
                        target2Price = 104.0,
                        riskRewardRatio = 2.0,
                        anchor = "VWAP",
                        isRecommended = true
                    )
                )
            )
            val armed = SimBotEngine.armTrade(account, signal, signal.setups.first(), now)!!
            val filled = SimBotEngine.onPriceTick(armed.updatedAccount, armed.updatedTrade, 100.0, now + 1_000L)!!
            account = filled.updatedAccount
            return filled.updatedTrade.reservedMarginUsd
        }

        val cashBefore1 = account.cashAvailableUsd
        val margin1 = fillOrder("bitcoin", "BTC", 1_000L)
        assertEquals(cashBefore1 * 0.50, margin1, 0.01) // $5,000.00
        assertTrue(account.cashAvailableUsd > 4_900.0)

        val cashBefore2 = account.cashAvailableUsd
        val margin2 = fillOrder("ethereum", "ETH", 5_000L)
        assertEquals(cashBefore2 * 0.50, margin2, 0.01) // ~50% of remaining liquid (~$2,497.50)
        assertTrue(account.cashAvailableUsd > 2_400.0)

        val cashBefore3 = account.cashAvailableUsd
        val margin3 = fillOrder("solana", "SOL", 9_000L)
        assertEquals(cashBefore3 * 0.50, margin3, 0.01) // ~50% of remaining liquid (~$1,247.50)
        assertTrue(account.cashAvailableUsd > 1_200.0)
    }

    @Test
    fun `calibrated profile thresholds accept real confluence BUY ranges`() {
        // Conservative rejects breakout even with high score, Moderate accepts it
        val breakout = longSignal(score = 52, style = "BREAKOUT_MOMENTUM")
        assertEquals(
            SimSetupSkipReason.STYLE_NOT_ALLOWED,
            SimBotEngine.evaluateSetupWithReason(breakout, SimBotRiskProfile.CONSERVATIVE, emptyList(), null, 2_000L).skipReason
        )
        assertNotNull(
            SimBotEngine.selectEligibleSetup(breakout, SimBotRiskProfile.MODERATE, emptyList(), null, 2_000L)
        )

        // Score 35 (real BUY signal): rejected by Conservative (>=45), accepted by Moderate (>=30)
        val buy35 = longSignal(score = 35, rr = 1.45)
        assertEquals(
            SimSetupSkipReason.SCORE_BELOW_MIN,
            SimBotEngine.evaluateSetupWithReason(buy35, SimBotRiskProfile.CONSERVATIVE, emptyList(), null, 2_000L).skipReason
        )
        assertNotNull(
            SimBotEngine.selectEligibleSetup(buy35, SimBotRiskProfile.MODERATE, emptyList(), null, 2_000L)
        )

        // Score 29: rejected by both Moderate (>=30) and calibrated Advanced (>=30)
        val buy29 = longSignal(score = 29, rr = 1.32)
        assertEquals(
            SimSetupSkipReason.SCORE_BELOW_MIN,
            SimBotEngine.evaluateSetupWithReason(buy29, SimBotRiskProfile.MODERATE, emptyList(), null, 2_000L).skipReason
        )
        assertEquals(
            SimSetupSkipReason.SCORE_BELOW_MIN,
            SimBotEngine.evaluateSetupWithReason(buy29, SimBotRiskProfile.ADVANCED, emptyList(), null, 2_000L).skipReason
        )
        // Score 32 with RR 1.32: rejected by Moderate (RR < 1.4), accepted by Advanced (score >= 30, RR >= 1.3)
        val buy32 = longSignal(score = 32, rr = 1.32)
        assertEquals(
            SimSetupSkipReason.RR_BELOW_MIN,
            SimBotEngine.evaluateSetupWithReason(buy32, SimBotRiskProfile.MODERATE, emptyList(), null, 2_000L).skipReason
        )
        assertNotNull(
            SimBotEngine.selectEligibleSetup(buy32, SimBotRiskProfile.ADVANCED, emptyList(), null, 2_000L)
        )
    }

    @Test
    fun `advanced profile rejects conditional setups after M2 calibration and small real-balance accounts arm orders`() {
        val conditionalSignal = longSignal(score = 38, rr = 1.4).copy(
            setups = listOf(
                SimSetupCandidateInput(
                    style = "BREAKOUT_MOMENTUM",
                    direction = SimTradeDirection.LONG,
                    status = "CONDITIONAL",
                    entryLow = 98.5,
                    entryHigh = 99.5,
                    entryTriggerPrice = 99.0,
                    stopLossPrice = 94.0,
                    target1Price = 106.0,
                    target2Price = 110.0,
                    riskRewardRatio = 1.4,
                    anchor = "VWAP",
                    isRecommended = true
                )
            )
        )
        assertEquals(
            SimSetupSkipReason.NO_ELIGIBLE_STATUS,
            SimBotEngine.evaluateSetupWithReason(conditionalSignal, SimBotRiskProfile.MODERATE, emptyList(), null, 2_000L).skipReason
        )
        assertEquals(
            SimSetupSkipReason.NO_ELIGIBLE_STATUS,
            SimBotEngine.evaluateSetupWithReason(conditionalSignal, SimBotRiskProfile.ADVANCED, emptyList(), null, 2_000L).skipReason
        )

        // Small $30 equity pulled from real coin balance should still arm under Conservative ($7.50 notional >= $1.00 floor)
        val smallSizing = SimBotEngine.calculatePositionSizing(
            equityUsd = 30.0,
            availableCashUsd = 30.0,
            profile = SimBotRiskProfile.CONSERVATIVE,
            entryPrice = 100.0,
            stopLossPrice = 98.0
        )
        assertNotNull(smallSizing)
        assertTrue(smallSizing!!.notionalUsd in 1.0..7.51)
    }

    @Test
    fun `full long lifecycle arms fills executes partial TP1 moves stop to BE and hits TP2`() {
        val account0 = sampleAccount(profile = SimBotRiskProfile.MODERATE)
        val signal = longSignal(score = 72, price = 100.0)
        val setup = SimBotEngine.selectEligibleSetup(signal, account0.profile, emptyList(), null, 1_000L)!!
        val armed = SimBotEngine.armTrade(account0, signal, setup, 1_000L)!!
        assertEquals(SimTradeStatus.ARMED, armed.updatedTrade.status)

        // Price dips into entry zone ($99) -> OPEN_LONG
        val opened = SimBotEngine.onPriceTick(armed.updatedAccount, armed.updatedTrade, 99.0, 2_000L)!!
        assertEquals(SimTradeStatus.OPEN, opened.updatedTrade.status)
        assertEquals(SimLedgerEntryType.OPEN_LONG, opened.ledgerEntries.single().type)
        assertTrue(opened.updatedAccount.reservedMarginUsd > 0.0)

        // Price rallies to TP1 ($104) -> PARTIAL_TP1 (50%), Stop moved to fee-safe Break-Even (> $99)
        val tp1 = SimBotEngine.onPriceTick(opened.updatedAccount, opened.updatedTrade, 104.0, 3_000L)!!
        assertEquals(SimTradeStatus.PARTIAL_TP1, tp1.updatedTrade.status)
        assertTrue(tp1.updatedTrade.tp1Hit)
        val expectedBeLong = SimBotEngine.calculateBreakEvenStopPrice(
            direction = SimTradeDirection.LONG,
            avgEntryPrice = 99.0,
            target1Price = 104.0,
            feeRate = SIM_BOT_DEFAULT_FEE_RATE
        )
        assertEquals(expectedBeLong, tp1.updatedTrade.currentStopLossPrice, 0.0001)
        assertTrue(tp1.updatedTrade.currentStopLossPrice > 99.0)
        assertEquals(SimLedgerEntryType.PARTIAL_CLOSE_TP1_LONG, tp1.ledgerEntries.single().type)

        // Price rallies to TP2 ($109) -> CLOSED with TP2
        val tp2 = SimBotEngine.onPriceTick(tp1.updatedAccount, tp1.updatedTrade, 109.0, 4_000L)!!
        assertEquals(SimTradeStatus.CLOSED, tp2.updatedTrade.status)
        assertEquals(SimTradeCloseReason.TP2, tp2.updatedTrade.closeReason)
        assertEquals(0.0, tp2.updatedTrade.remainingQuantity, 1e-9)
        assertEquals(0.0, tp2.updatedAccount.reservedMarginUsd, 0.01)
        assertTrue(tp2.updatedTrade.realizedPnlUsd > 0.0)
        assertTrue(tp2.updatedAccount.cashAvailableUsd > account0.initialEquityUsd)
    }

    @Test
    fun `short lifecycle profits when price falls and exits at break-even after TP1`() {
        val account0 = sampleAccount(profile = SimBotRiskProfile.MODERATE)
        val signal = shortSignal(score = -75, price = 100.0)
        val setup = SimBotEngine.selectEligibleSetup(signal, account0.profile, emptyList(), null, 1_000L)!!
        val armed = SimBotEngine.armTrade(account0, signal, setup, 1_000L)!!

        // Trigger short entry at $101
        val opened = SimBotEngine.onPriceTick(armed.updatedAccount, armed.updatedTrade, 101.0, 2_000L)!!
        assertEquals(SimTradeStatus.OPEN, opened.updatedTrade.status)
        assertEquals(SimLedgerEntryType.OPEN_SHORT, opened.ledgerEntries.single().type)

        // Drop to TP1 ($96) -> partial profit + stop moved to fee-safe Break-Even (< $101)
        val tp1 = SimBotEngine.onPriceTick(opened.updatedAccount, opened.updatedTrade, 96.0, 3_000L)!!
        assertEquals(SimTradeStatus.PARTIAL_TP1, tp1.updatedTrade.status)
        val expectedBeShort = SimBotEngine.calculateBreakEvenStopPrice(
            direction = SimTradeDirection.SHORT,
            avgEntryPrice = 101.0,
            target1Price = 96.0,
            feeRate = SIM_BOT_DEFAULT_FEE_RATE
        )
        assertEquals(expectedBeShort, tp1.updatedTrade.currentStopLossPrice, 0.0001)
        assertTrue(tp1.updatedTrade.currentStopLossPrice < 101.0)

        // Bounce back to fee-safe BE -> closes remaining with TP1_BE and remaining tranche covers its own fees
        val be = SimBotEngine.onPriceTick(tp1.updatedAccount, tp1.updatedTrade, expectedBeShort, 4_000L)!!
        assertEquals(SimTradeStatus.CLOSED, be.updatedTrade.status)
        assertEquals(SimTradeCloseReason.TP1_BE, be.updatedTrade.closeReason)
        assertTrue(be.updatedTrade.realizedPnlUsd > 0.0)
        assertTrue(
            "Expected fee-safe BE tranche net PnL >= 0, got ${be.ledgerEntries.single().realizedPnlUsd}",
            be.ledgerEntries.single().realizedPnlUsd >= 0.0
        )
    }

    @Test
    fun `long trade hitting stop loss closes with SL_FULL and limits loss`() {
        val account0 = sampleAccount(profile = SimBotRiskProfile.MODERATE)
        val signal = longSignal(score = 72, price = 100.0)
        val setup = SimBotEngine.selectEligibleSetup(signal, account0.profile, emptyList(), null, 1_000L)!!
        val armed = SimBotEngine.armTrade(account0, signal, setup, 1_000L)!!
        val opened = SimBotEngine.onPriceTick(armed.updatedAccount, armed.updatedTrade, 99.0, 2_000L)!!

        val stopped = SimBotEngine.onPriceTick(opened.updatedAccount, opened.updatedTrade, 94.0, 3_000L)!!
        assertEquals(SimTradeStatus.CLOSED, stopped.updatedTrade.status)
        assertEquals(SimTradeCloseReason.SL_FULL, stopped.updatedTrade.closeReason)
        assertTrue(stopped.updatedTrade.realizedPnlUsd < 0.0)
        assertEquals(0.0, stopped.updatedAccount.reservedMarginUsd, 0.01)
    }

    @Test
    fun `blocked smart alert prevents arming trade`() {
        val spoofed = longSignal(score = 88, alerts = listOf("SPOOFING_RISK"))
        assertNull(
            SimBotEngine.selectEligibleSetup(spoofed, SimBotRiskProfile.ADVANCED, emptyList(), null, 1_000L)
        )
    }

    @Test
    fun `rejects unrealistically far limit orders like 42k vs 47k BTC for short-term profiles`() {
        val farOrderSignal = longSignal(score = 40, price = 47_000.0).copy(
            atrPercent = 1.0,
            setups = listOf(
                SimSetupCandidateInput(
                    style = "CONSERVATIVE_PULLBACK",
                    direction = SimTradeDirection.LONG,
                    status = "READY",
                    entryLow = 41_900.0,
                    entryHigh = 42_100.0,
                    entryTriggerPrice = 42_000.0, // -10.6% away
                    stopLossPrice = 40_500.0,
                    target1Price = 46_500.0,
                    target2Price = 48_500.0,
                    riskRewardRatio = 3.0,
                    anchor = "ORDER_BOOK_WALL",
                    isRecommended = true
                )
            )
        )
        assertEquals(
            SimSetupSkipReason.ENTRY_TOO_FAR,
            SimBotEngine.evaluateSetupWithReason(
                farOrderSignal,
                SimBotRiskProfile.ADVANCED,
                emptyList(),
                null,
                2_000L
            ).skipReason
        )
    }

    @Test
    fun `expands allowed entry distance during high volatility and auto-cancels stale runaway armed orders`() {
        val widerPullback = longSignal(score = 40, price = 100.0).copy(
            atrPercent = 0.8,
            marketRegime = "RANGING",
            setups = listOf(
                SimSetupCandidateInput(
                    style = "CONSERVATIVE_PULLBACK",
                    direction = SimTradeDirection.LONG,
                    status = "READY",
                    entryLow = 97.6,
                    entryHigh = 98.0,
                    entryTriggerPrice = 97.8, // -2.2% away
                    stopLossPrice = 96.0,
                    target1Price = 101.0,
                    target2Price = 103.0,
                    riskRewardRatio = 1.78,
                    anchor = "ORDER_BOOK_WALL",
                    isRecommended = true
                )
            )
        )
        // Calm market -> rejected for ADVANCED (cap 1.4%)
        assertEquals(
            SimSetupSkipReason.ENTRY_TOO_FAR,
            SimBotEngine.evaluateSetupWithReason(widerPullback, SimBotRiskProfile.ADVANCED, emptyList(), null, 2_000L).skipReason
        )
        // High volatility + active order book absorption -> widened up to 2.5% -> accepted
        val volatileBookSignal = widerPullback.copy(
            atrPercent = 2.8,
            smartAlerts = listOf("BUY_ABSORPTION")
        )
        val eligible = SimBotEngine.selectEligibleSetup(volatileBookSignal, SimBotRiskProfile.ADVANCED, emptyList(), null, 2_000L)
        assertNotNull(eligible)

        // Existing stale armed order sitting at 42k while spot is at 47k auto-cancels immediately
        val account0 = sampleAccount(profile = SimBotRiskProfile.ADVANCED)
        val nearSignal = longSignal(score = 40, price = 42_300.0).copy(
            atrPercent = 1.0,
            setups = listOf(
                SimSetupCandidateInput(
                    style = "CONSERVATIVE_PULLBACK",
                    direction = SimTradeDirection.LONG,
                    status = "READY",
                    entryLow = 41_900.0,
                    entryHigh = 42_100.0,
                    entryTriggerPrice = 42_000.0,
                    stopLossPrice = 41_200.0,
                    target1Price = 43_500.0,
                    target2Price = 44_500.0,
                    riskRewardRatio = 1.88,
                    anchor = "VWAP",
                    isRecommended = true
                )
            )
        )
        val armed = SimBotEngine.armTrade(account0, nearSignal, nearSignal.setups.first(), 1_000L)!!
        val cancelled = SimBotEngine.onPriceTick(armed.updatedAccount, armed.updatedTrade, 47_000.0, 2_000L)!!
        assertEquals(SimTradeStatus.CANCELLED, cancelled.updatedTrade.status)
        assertEquals(SimTradeCloseReason.SIGNAL_INVALIDATED, cancelled.updatedTrade.closeReason)
    }

    @Test
    fun `renews armed LONG order when price climbs away and signals suggest closer higher entry`() {
        val account0 = sampleAccount(profile = SimBotRiskProfile.ADVANCED)
        val initialSignal = longSignal(score = 45, price = 47_000.0).copy(
            atrPercent = 1.0,
            setups = listOf(
                SimSetupCandidateInput(
                    style = "CONSERVATIVE_PULLBACK",
                    direction = SimTradeDirection.LONG,
                    status = "READY",
                    entryLow = 46_550.0,
                    entryHigh = 46_650.0,
                    entryTriggerPrice = 46_600.0,
                    stopLossPrice = 45_900.0,
                    target1Price = 47_500.0,
                    target2Price = 48_200.0,
                    riskRewardRatio = 1.6,
                    anchor = "VWAP",
                    isRecommended = true
                )
            )
        )
        val armed = SimBotEngine.armTrade(account0, initialSignal, initialSignal.setups.first(), 10_000L)!!
        val armedTrade = armed.updatedTrade.copy(id = 42L)

        // Spot climbed to 47,150 (+1.17% above old 46,600 entry); fresh signal offers 46,850 (-0.64% from spot)
        val climbedSignal = initialSignal.copy(
            currentPriceUsd = 47_150.0,
            setups = listOf(
                SimSetupCandidateInput(
                    style = "CONSERVATIVE_PULLBACK",
                    direction = SimTradeDirection.LONG,
                    status = "READY",
                    entryLow = 46_800.0,
                    entryHigh = 46_900.0,
                    entryTriggerPrice = 46_850.0,
                    stopLossPrice = 46_150.0,
                    target1Price = 47_800.0,
                    target2Price = 48_500.0,
                    riskRewardRatio = 1.6,
                    anchor = "EMA_BAND",
                    isRecommended = true
                )
            )
        )

        // Too soon (only 30s < 60s anti-churn minimum for ADVANCED) -> does not renew yet
        assertNull(
            SimBotEngine.evaluateArmedOrderRenewal(
                account = armed.updatedAccount,
                existingTrade = armedTrade,
                signal = climbedSignal,
                activeTrades = listOf(armedTrade),
                nowMillis = 40_000L
            )
        )

        // After minimum age (90s >= 60s) -> cancels old order with REPLACED and arms new closer entry
        val renewal = SimBotEngine.evaluateArmedOrderRenewal(
            account = armed.updatedAccount,
            existingTrade = armedTrade,
            signal = climbedSignal,
            activeTrades = listOf(armedTrade),
            nowMillis = 100_000L
        )
        assertNotNull(renewal)
        assertEquals(SimTradeStatus.CANCELLED, renewal!!.cancelTransition.updatedTrade.status)
        assertEquals(SimTradeCloseReason.REPLACED, renewal.cancelTransition.updatedTrade.closeReason)
        assertEquals(SimTradeStatus.ARMED, renewal.armTransition.updatedTrade.status)
        assertEquals(46_850.0, renewal.armTransition.updatedTrade.entryTriggerPrice, 0.01)
        assertTrue(renewal.armTransition.notification is SimBotNotificationEvent.TradeReplaced)
    }

    @Test
    fun `does not renew armed order with farther entry or micro shift, and renews on short drift or reversal`() {
        val account0 = sampleAccount(profile = SimBotRiskProfile.ADVANCED)
        val initialSignal = longSignal(score = 45, price = 100.0).copy(
            atrPercent = 1.0,
            setups = listOf(
                SimSetupCandidateInput(
                    style = "CONSERVATIVE_PULLBACK",
                    direction = SimTradeDirection.LONG,
                    status = "READY",
                    entryLow = 99.1,
                    entryHigh = 99.3,
                    entryTriggerPrice = 99.2,
                    stopLossPrice = 97.8,
                    target1Price = 101.2,
                    target2Price = 102.5,
                    riskRewardRatio = 1.5,
                    anchor = "VWAP",
                    isRecommended = true
                )
            )
        )
        val armed = SimBotEngine.armTrade(account0, initialSignal, initialSignal.setups.first(), 10_000L)!!
        val armedLong = armed.updatedTrade.copy(id = 7L)

        // Micro shift (+0.10% < 0.25% min shift) -> ignored to prevent order churn
        val microShiftSignal = initialSignal.copy(
            currentPriceUsd = 100.2,
            setups = listOf(
                initialSignal.setups.first().copy(
                    entryLow = 99.2,
                    entryHigh = 99.4,
                    entryTriggerPrice = 99.3
                )
            )
        )
        assertNull(
            SimBotEngine.evaluateArmedOrderRenewal(
                account = armed.updatedAccount,
                existingTrade = armedLong,
                signal = microShiftSignal,
                activeTrades = listOf(armedLong),
                nowMillis = 120_000L
            )
        )

        // Farther lower entry (98.9 < 99.2) -> never chases farther away
        val fartherSignal = initialSignal.copy(
            currentPriceUsd = 100.1,
            setups = listOf(
                initialSignal.setups.first().copy(
                    entryLow = 98.8,
                    entryHigh = 99.0,
                    entryTriggerPrice = 98.9,
                    stopLossPrice = 97.4
                )
            )
        )
        assertNull(
            SimBotEngine.evaluateArmedOrderRenewal(
                account = armed.updatedAccount,
                existingTrade = armedLong,
                signal = fartherSignal,
                activeTrades = listOf(armedLong),
                nowMillis = 120_000L
            )
        )

        // Clean direction flip (LONG -> SHORT) while still ARMED -> cancels LONG and arms SHORT
        val reversedShortSignal = shortSignal(score = -50, price = 100.0).copy(
            coinId = "bitcoin",
            coinSymbol = "BTC",
            atrPercent = 1.0,
            setups = listOf(
                SimSetupCandidateInput(
                    style = "CONSERVATIVE_PULLBACK",
                    direction = SimTradeDirection.SHORT,
                    status = "READY",
                    entryLow = 100.6,
                    entryHigh = 100.8,
                    entryTriggerPrice = 100.7,
                    stopLossPrice = 102.0,
                    target1Price = 98.7,
                    target2Price = 97.2,
                    riskRewardRatio = 1.6,
                    anchor = "EMA_BAND",
                    isRecommended = true
                )
            )
        )
        val flipped = SimBotEngine.evaluateArmedOrderRenewal(
            account = armed.updatedAccount,
            existingTrade = armedLong,
            signal = reversedShortSignal,
            activeTrades = listOf(armedLong),
            nowMillis = 120_000L
        )
        assertNotNull(flipped)
        assertEquals(SimTradeCloseReason.REPLACED, flipped!!.cancelTransition.updatedTrade.closeReason)
        assertEquals(SimTradeDirection.SHORT, flipped.armTransition.updatedTrade.direction)

        // Already OPEN position must NEVER be replaced
        val openedLong = armedLong.copy(status = SimTradeStatus.OPEN)
        assertNull(
            SimBotEngine.evaluateArmedOrderRenewal(
                account = armed.updatedAccount,
                existingTrade = openedLong,
                signal = reversedShortSignal,
                activeTrades = listOf(openedLong),
                nowMillis = 120_000L
            )
        )

        // Symmetric SHORT trailing renewal when price drops away
        val armedShort = SimBotEngine.armTrade(account0, reversedShortSignal, reversedShortSignal.setups.first(), 10_000L)!!
            .updatedTrade.copy(id = 8L)
        val droppedShortSignal = reversedShortSignal.copy(
            currentPriceUsd = 99.6, // -1.09% below 100.7
            setups = listOf(
                reversedShortSignal.setups.first().copy(
                    entryLow = 100.1,
                    entryHigh = 100.3,
                    entryTriggerPrice = 100.2,
                    stopLossPrice = 101.4,
                    target1Price = 98.2,
                    target2Price = 96.8
                )
            )
        )
        val shortRenewal = SimBotEngine.evaluateArmedOrderRenewal(
            account = armed.updatedAccount,
            existingTrade = armedShort,
            signal = droppedShortSignal,
            activeTrades = listOf(armedShort),
            nowMillis = 120_000L
        )
        assertNotNull(shortRenewal)
        assertEquals(100.2, shortRenewal!!.armTransition.updatedTrade.entryTriggerPrice, 0.01)
    }

    @Test
    fun `allows up to 1 active order per coin on Conservative, 2 on Moderate, and 3 on Advanced without duplicate stacking`() {
        val accountAdv = sampleAccount(profile = SimBotRiskProfile.ADVANCED)
        val signal1 = longSignal(score = 48, price = 100.0).copy(
            atrPercent = 1.0,
            setups = listOf(
                SimSetupCandidateInput(
                    style = "CONSERVATIVE_PULLBACK",
                    direction = SimTradeDirection.LONG,
                    status = "READY",
                    entryLow = 99.1,
                    entryHigh = 99.3,
                    entryTriggerPrice = 99.2,
                    stopLossPrice = 96.0,
                    target1Price = 104.0,
                    target2Price = 108.0,
                    riskRewardRatio = 1.5,
                    anchor = "VWAP",
                    isRecommended = true
                )
            )
        )
        val armed1 = SimBotEngine.armTrade(accountAdv, signal1, signal1.setups.first(), 1_000L)!!.updatedTrade.copy(id = 1L)

        // While order #1 is still ARMED, do NOT stack a second ARMED order on the same coin even on ADVANCED
        assertEquals(
            SimSetupSkipReason.ACTIVE_TRADE_ON_COIN,
            SimBotEngine.evaluateSetupWithReason(signal1, SimBotRiskProfile.ADVANCED, listOf(armed1), null, 2_000L).skipReason
        )

        // Once order #1 is executed and protected at Break-Even (TP1 hit) at 99.2:
        val open1 = armed1.copy(
            status = SimTradeStatus.PARTIAL_TP1,
            tp1Hit = true,
            avgEntryPrice = 99.2,
            enteredAtMillis = 1_000L,
            reservedMarginUsd = 2_000.0
        )

        // Conservative (max 1/coin) rejects a 2nd order even at a distinct price and after interval
        val afterModerateInterval = 602_000L // > 10 min
        val signal2 = signal1.copy(
            currentPriceUsd = 101.0,
            setups = listOf(
                signal1.setups.first().copy(
                    entryLow = 100.2,
                    entryHigh = 100.4,
                    entryTriggerPrice = 100.3, // +1.11% from 99.2 (>= 1.0% Moderate / 0.8% Advanced ATR spacing)
                    stopLossPrice = 97.0,
                    target1Price = 105.0,
                    target2Price = 109.0
                )
            )
        )
        assertEquals(
            SimSetupSkipReason.ACTIVE_TRADE_ON_COIN,
            SimBotEngine.evaluateSetupWithReason(signal2, SimBotRiskProfile.CONSERVATIVE, listOf(open1), null, afterModerateInterval).skipReason
        )

        // Duplicate entry right on top of open1 (99.25 vs 99.2 -> 0.05% < ATR spacing) is rejected
        val dupSignal = signal1.copy(
            currentPriceUsd = 100.0,
            setups = listOf(signal1.setups.first().copy(entryTriggerPrice = 99.25))
        )
        assertEquals(
            SimSetupSkipReason.ACTIVE_TRADE_ON_COIN,
            SimBotEngine.evaluateSetupWithReason(dupSignal, SimBotRiskProfile.ADVANCED, listOf(open1), null, afterModerateInterval).skipReason
        )

        // Moderate (max 2/coin) accepts order #2 at a distinct entry price once order #1 hit TP1/BE and interval passed
        assertNotNull(
            SimBotEngine.selectEligibleSetup(signal2, SimBotRiskProfile.MODERATE, listOf(open1), null, afterModerateInterval)
        )

        // Once order #2 is also OPEN + BE on coin, Moderate blocks #3 while Advanced allows #3 after 5m interval
        val open2 = open1.copy(
            id = 2L,
            avgEntryPrice = 100.3,
            entryTriggerPrice = 100.3,
            enteredAtMillis = afterModerateInterval
        )
        val afterSecondInterval = afterModerateInterval + 602_000L
        val signal3 = signal1.copy(
            currentPriceUsd = 102.0,
            setups = listOf(
                signal1.setups.first().copy(
                    entryLow = 101.3,
                    entryHigh = 101.5,
                    entryTriggerPrice = 101.4, // +1.10% from 100.3
                    stopLossPrice = 98.0,
                    target1Price = 106.0,
                    target2Price = 110.0
                )
            )
        )
        assertEquals(
            SimSetupSkipReason.ACTIVE_TRADE_ON_COIN,
            SimBotEngine.evaluateSetupWithReason(signal3, SimBotRiskProfile.MODERATE, listOf(open1, open2), null, afterSecondInterval).skipReason
        )
        assertNotNull(
            SimBotEngine.selectEligibleSetup(signal3, SimBotRiskProfile.ADVANCED, listOf(open1, open2), null, afterSecondInterval)
        )

        // Once 3 orders are active on coin, Advanced blocks #4
        val open3 = open1.copy(
            id = 3L,
            avgEntryPrice = 101.4,
            entryTriggerPrice = 101.4,
            enteredAtMillis = afterSecondInterval
        )
        val afterThirdInterval = afterSecondInterval + 602_000L
        val signal4 = signal1.copy(
            currentPriceUsd = 103.0,
            setups = listOf(
                signal1.setups.first().copy(
                    entryLow = 102.4,
                    entryHigh = 102.6,
                    entryTriggerPrice = 102.5,
                    stopLossPrice = 99.0,
                    target1Price = 107.0,
                    target2Price = 111.0
                )
            )
        )
        assertEquals(
            SimSetupSkipReason.ACTIVE_TRADE_ON_COIN,
            SimBotEngine.evaluateSetupWithReason(signal4, SimBotRiskProfile.ADVANCED, listOf(open1, open2, open3), null, afterThirdInterval).skipReason
        )
    }

    @Test
    fun `renews pending OPEN (ARMED) order to a better entry on mild pullback without stacking`() {
        val account0 = sampleAccount(profile = SimBotRiskProfile.MODERATE)
        // Initial LONG armed when spot = 100.0, entry = 99.2
        val initialLong = longSignal(score = 68, price = 100.0).copy(atrPercent = 1.0)
        val setup = SimBotEngine.selectEligibleSetup(initialLong, account0.profile, emptyList(), null, 1_000L)!!
        val armed = SimBotEngine.armTrade(account0, initialLong, setup, 1_000L)!!

        // Mild pullback: spot moved down from 100.0 -> 99.4 (not yet triggered 99.0) and fresh support is 98.5
        // shiftPct = (99.0 - 98.5) / 99.0 = 0.505% >= 0.35% Moderate renewShiftMinPct; age = 125s >= 120s
        val pullbackLong = initialLong.copy(
            currentPriceUsd = 99.4,
            setups = listOf(
                initialLong.setups.first().copy(
                    entryLow = 98.4,
                    entryHigh = 98.6,
                    entryTriggerPrice = 98.5,
                    stopLossPrice = 95.5,
                    target1Price = 103.5,
                    target2Price = 107.0
                )
            )
        )
        val longRenewal = SimBotEngine.evaluateArmedOrderRenewal(
            account = armed.updatedAccount,
            existingTrade = armed.updatedTrade,
            signal = pullbackLong,
            activeTrades = listOf(armed.updatedTrade),
            nowMillis = 126_000L
        )
        assertNotNull(longRenewal)
        assertEquals(SimTradeCloseReason.REPLACED, longRenewal!!.cancelTransition.updatedTrade.closeReason)
        assertEquals(98.5, longRenewal.armTransition.updatedTrade.entryTriggerPrice, 0.01)

        // Symmetric SHORT case: initial SHORT armed at spot = 100.0, entry = 100.8; mild bounce to 100.5 -> better entry 101.4
        val initialShort = shortSignal(score = -68, price = 100.0).copy(
            atrPercent = 1.0,
            setups = listOf(
                SimSetupCandidateInput(
                    style = "CONSERVATIVE_PULLBACK",
                    direction = SimTradeDirection.SHORT,
                    status = "READY",
                    entryLow = 100.7,
                    entryHigh = 100.9,
                    entryTriggerPrice = 100.8,
                    stopLossPrice = 104.0,
                    target1Price = 96.0,
                    target2Price = 92.0,
                    riskRewardRatio = 1.5,
                    anchor = "VWAP",
                    isRecommended = true
                )
            )
        )
        val armedShort = SimBotEngine.armTrade(account0, initialShort, initialShort.setups.first(), 1_000L)!!
        val bounceShort = initialShort.copy(
            currentPriceUsd = 100.5,
            setups = listOf(
                initialShort.setups.first().copy(
                    entryLow = 101.3,
                    entryHigh = 101.5,
                    entryTriggerPrice = 101.4,
                    stopLossPrice = 104.6,
                    target1Price = 96.5,
                    target2Price = 92.5
                )
            )
        )
        val shortRenewal = SimBotEngine.evaluateArmedOrderRenewal(
            account = armedShort.updatedAccount,
            existingTrade = armedShort.updatedTrade,
            signal = bounceShort,
            activeTrades = listOf(armedShort.updatedTrade),
            nowMillis = 126_000L
        )
        assertNotNull(shortRenewal)
        assertEquals(SimTradeCloseReason.REPLACED, shortRenewal!!.cancelTransition.updatedTrade.closeReason)
        assertEquals(101.4, shortRenewal.armTransition.updatedTrade.entryTriggerPrice, 0.01)
    }

    @Test
    fun `blocks opposite-direction hedging on the same coin even when existing trade hit TP1`() {
        val accountAdv = sampleAccount(profile = SimBotRiskProfile.ADVANCED)
        val signalLong = longSignal(score = 65, price = 100.0).copy(atrPercent = 1.0)
        val armedLong = SimBotEngine.armTrade(accountAdv, signalLong, signalLong.setups.first(), 1_000L)!!.updatedTrade.copy(id = 1L)
        val openLongProtected = armedLong.copy(
            status = SimTradeStatus.PARTIAL_TP1,
            tp1Hit = true,
            avgEntryPrice = 99.2,
            enteredAtMillis = 1_000L
        )

        val oppositeShort = shortSignal(score = -70, price = 102.0).copy(
            coinId = signalLong.coinId,
            coinSymbol = signalLong.coinSymbol,
            coinName = signalLong.coinName,
            atrPercent = 1.0,
            setups = listOf(
                SimSetupCandidateInput(
                    style = "CONSERVATIVE_PULLBACK",
                    direction = SimTradeDirection.SHORT,
                    status = "READY",
                    entryLow = 102.1,
                    entryHigh = 102.3,
                    entryTriggerPrice = 102.2,
                    stopLossPrice = 105.0,
                    target1Price = 98.0,
                    target2Price = 94.0,
                    riskRewardRatio = 1.5,
                    anchor = "EMA20",
                    isRecommended = true
                )
            )
        )
        val eval = SimBotEngine.evaluateSetupWithReason(
            signal = oppositeShort,
            profile = SimBotRiskProfile.ADVANCED,
            activeTrades = listOf(openLongProtected),
            lastClosedAtMillis = null,
            nowMillis = 900_000L
        )
        assertEquals(SimSetupSkipReason.ACTIVE_TRADE_ON_COIN, eval.skipReason)
    }

    @Test
    fun `enforces same-coin entry interval cooldown and ATR-adaptive spacing`() {
        val accountMod = sampleAccount(profile = SimBotRiskProfile.MODERATE)
        val signal1 = longSignal(score = 70, price = 100.0).copy(atrPercent = 3.0)
        val armed1 = SimBotEngine.armTrade(accountMod, signal1, signal1.setups.first(), 1_000L)!!.updatedTrade.copy(id = 1L)
        val open1 = armed1.copy(
            status = SimTradeStatus.PARTIAL_TP1,
            tp1Hit = true,
            avgEntryPrice = 100.0,
            enteredAtMillis = 1_000L
        )

        // With ATR = 3.0%, Moderate spacing = max(1.0%, 3.0% * 1.0) = 3.0%.
        // 1) Before 10m interval expires (at 5 min), even a well-spaced entry (+3.5%) returns COOLDOWN_ACTIVE
        val wellSpacedSignal = signal1.copy(
            currentPriceUsd = 104.0,
            atrPercent = 3.0,
            setups = listOf(
                signal1.setups.first().copy(
                    entryLow = 103.4,
                    entryHigh = 103.6,
                    entryTriggerPrice = 103.5, // +3.5% >= 3.0%
                    stopLossPrice = 99.5,
                    target1Price = 109.5,
                    target2Price = 114.0
                )
            )
        )
        assertEquals(
            SimSetupSkipReason.COOLDOWN_ACTIVE,
            SimBotEngine.evaluateSetupWithReason(
                signal = wellSpacedSignal,
                profile = SimBotRiskProfile.MODERATE,
                activeTrades = listOf(open1),
                lastClosedAtMillis = null,
                nowMillis = 301_000L // 5 min < 10 min Moderate interval
            ).skipReason
        )

        // 2) After 10m interval, a 2.0% spaced entry is still blocked because ATR spacing requires >= 3.0%
        val tooCloseForAtrSignal = wellSpacedSignal.copy(
            currentPriceUsd = 102.5,
            setups = listOf(
                wellSpacedSignal.setups.first().copy(
                    entryLow = 101.9,
                    entryHigh = 102.1,
                    entryTriggerPrice = 102.0, // +2.0% < 3.0% ATR spacing
                    stopLossPrice = 98.0,
                    target1Price = 108.0,
                    target2Price = 112.0
                )
            )
        )
        assertEquals(
            SimSetupSkipReason.ACTIVE_TRADE_ON_COIN,
            SimBotEngine.evaluateSetupWithReason(
                signal = tooCloseForAtrSignal,
                profile = SimBotRiskProfile.MODERATE,
                activeTrades = listOf(open1),
                lastClosedAtMillis = null,
                nowMillis = 602_000L
            ).skipReason
        )

        // 3) After 10m interval with >= 3.0% spacing, Moderate accepts
        assertNotNull(
            SimBotEngine.selectEligibleSetup(
                signal = wellSpacedSignal,
                profile = SimBotRiskProfile.MODERATE,
                activeTrades = listOf(open1),
                lastClosedAtMillis = null,
                nowMillis = 602_000L
            )
        )
    }

    @Test
    fun `requires break-even (TP1 hit) on Moderate before adding a second order on the same coin`() {
        val accountMod = sampleAccount(profile = SimBotRiskProfile.MODERATE)
        val signal1 = longSignal(score = 72, price = 100.0).copy(atrPercent = 1.0)
        val armed1 = SimBotEngine.armTrade(accountMod, signal1, signal1.setups.first(), 1_000L)!!.updatedTrade.copy(id = 1L)

        // Executed order WITHOUT TP1 hit yet
        val openWithoutTp1 = armed1.copy(
            status = SimTradeStatus.OPEN,
            tp1Hit = false,
            avgEntryPrice = 99.2,
            currentStopLossPrice = 96.0,
            enteredAtMillis = 1_000L
        )
        val candidateSignal = signal1.copy(
            currentPriceUsd = 101.5,
            setups = listOf(
                signal1.setups.first().copy(
                    entryLow = 100.9,
                    entryHigh = 101.1,
                    entryTriggerPrice = 101.0,
                    stopLossPrice = 97.5,
                    target1Price = 106.5,
                    target2Price = 110.0
                )
            )
        )
        // Blocked while tp1Hit == false
        assertEquals(
            SimSetupSkipReason.ACTIVE_TRADE_ON_COIN,
            SimBotEngine.evaluateSetupWithReason(
                signal = candidateSignal,
                profile = SimBotRiskProfile.MODERATE,
                activeTrades = listOf(openWithoutTp1),
                lastClosedAtMillis = null,
                nowMillis = 700_000L
            ).skipReason
        )

        // Allowed once tp1Hit == true (Break-Even protected)
        val openProtected = openWithoutTp1.copy(status = SimTradeStatus.PARTIAL_TP1, tp1Hit = true)
        assertNotNull(
            SimBotEngine.selectEligibleSetup(
                signal = candidateSignal,
                profile = SimBotRiskProfile.MODERATE,
                activeTrades = listOf(openProtected),
                lastClosedAtMillis = null,
                nowMillis = 700_000L
            )
        )
    }

    @Test
    fun `allows Advanced controlled pullback re-entry only when far from stop loss with strong conflict-free confluence`() {
        val accountAdv = sampleAccount(profile = SimBotRiskProfile.ADVANCED)
        val baseSignal = longSignal(score = 55, price = 100.0).copy(
            atrPercent = 1.0,
            setups = listOf(
                SimSetupCandidateInput(
                    style = "CONSERVATIVE_PULLBACK",
                    direction = SimTradeDirection.LONG,
                    status = "READY",
                    entryLow = 99.9,
                    entryHigh = 100.1,
                    entryTriggerPrice = 100.0,
                    stopLossPrice = 96.0, // stopDistance = 4.0 (4%)
                    target1Price = 106.0,
                    target2Price = 110.0,
                    riskRewardRatio = 1.5,
                    anchor = "VWAP",
                    isRecommended = true
                )
            )
        )
        val armed1 = SimBotEngine.armTrade(accountAdv, baseSignal, baseSignal.setups.first(), 1_000L)!!.updatedTrade.copy(id = 1L)
        // Executed LONG at 100.0 with SL at 96.0 (distance = 4.0) and TP1 not hit yet
        val open1 = armed1.copy(
            status = SimTradeStatus.OPEN,
            tp1Hit = false,
            avgEntryPrice = 100.0,
            currentStopLossPrice = 96.0,
            enteredAtMillis = 1_000L
        )
        val afterAdvInterval = 310_000L // > 5 min

        // 1) Controlled pullback: spot = 99.2 (20% toward SL < 50%), candidate = 98.8 (30% toward SL <= 65%, 1.2% spacing >= 0.8%), score = 50 >= 45, no conflict -> ALLOWED
        val safePullbackSignal = baseSignal.copy(
            score = 50,
            hasConflict = false,
            currentPriceUsd = 99.2,
            setups = listOf(
                baseSignal.setups.first().copy(
                    entryLow = 98.7,
                    entryHigh = 98.9,
                    entryTriggerPrice = 98.8,
                    stopLossPrice = 95.8,
                    target1Price = 104.0,
                    target2Price = 108.0
                )
            )
        )
        assertNotNull(
            SimBotEngine.selectEligibleSetup(
                signal = safePullbackSignal,
                profile = SimBotRiskProfile.ADVANCED,
                activeTrades = listOf(open1),
                lastClosedAtMillis = null,
                nowMillis = afterAdvInterval
            )
        )

        // 2) Dangerous downtrend approaching SL: spot = 97.9 (52.5% toward SL >= 50%) -> BLOCKED even with strong score
        val nearStopSignal = safePullbackSignal.copy(
            score = 70,
            currentPriceUsd = 97.9,
            setups = listOf(
                safePullbackSignal.setups.first().copy(
                    entryLow = 97.4,
                    entryHigh = 97.6,
                    entryTriggerPrice = 97.5,
                    stopLossPrice = 95.0,
                    target1Price = 102.0,
                    target2Price = 106.0
                )
            )
        )
        assertEquals(
            SimSetupSkipReason.ACTIVE_TRADE_ON_COIN,
            SimBotEngine.evaluateSetupWithReason(
                signal = nearStopSignal,
                profile = SimBotRiskProfile.ADVANCED,
                activeTrades = listOf(open1),
                lastClosedAtMillis = null,
                nowMillis = afterAdvInterval
            ).skipReason
        )

        // 3) Candidate entry too close to SL (97.2 -> 70% toward SL > 65%) even when spot is still < 50% (98.1 -> 47.5%) -> BLOCKED
        val candidateTooCloseToStop = safePullbackSignal.copy(
            currentPriceUsd = 98.1,
            setups = listOf(
                safePullbackSignal.setups.first().copy(
                    entryLow = 97.1,
                    entryHigh = 97.3,
                    entryTriggerPrice = 97.2,
                    stopLossPrice = 95.0,
                    target1Price = 102.0,
                    target2Price = 106.0
                )
            )
        )
        assertEquals(
            SimSetupSkipReason.ACTIVE_TRADE_ON_COIN,
            SimBotEngine.evaluateSetupWithReason(
                signal = candidateTooCloseToStop,
                profile = SimBotRiskProfile.ADVANCED,
                activeTrades = listOf(open1),
                lastClosedAtMillis = null,
                nowMillis = afterAdvInterval
            ).skipReason
        )

        // 4) Weak score (< 45) or pillar conflict during pullback -> BLOCKED
        assertEquals(
            SimSetupSkipReason.ACTIVE_TRADE_ON_COIN,
            SimBotEngine.evaluateSetupWithReason(
                signal = safePullbackSignal.copy(score = 40),
                profile = SimBotRiskProfile.ADVANCED,
                activeTrades = listOf(open1),
                lastClosedAtMillis = null,
                nowMillis = afterAdvInterval
            ).skipReason
        )
        assertEquals(
            SimSetupSkipReason.ACTIVE_TRADE_ON_COIN,
            SimBotEngine.evaluateSetupWithReason(
                signal = safePullbackSignal.copy(hasConflict = true),
                profile = SimBotRiskProfile.ADVANCED,
                activeTrades = listOf(open1),
                lastClosedAtMillis = null,
                nowMillis = afterAdvInterval
            ).skipReason
        )

        // 5) Trying to buy HIGHER (101.2) while existing trade has NOT hit TP1 yet -> BLOCKED
        val higherWithoutBeSignal = safePullbackSignal.copy(
            currentPriceUsd = 101.5,
            setups = listOf(
                safePullbackSignal.setups.first().copy(
                    entryLow = 101.1,
                    entryHigh = 101.3,
                    entryTriggerPrice = 101.2,
                    stopLossPrice = 97.5,
                    target1Price = 107.0,
                    target2Price = 111.0
                )
            )
        )
        assertEquals(
            SimSetupSkipReason.ACTIVE_TRADE_ON_COIN,
            SimBotEngine.evaluateSetupWithReason(
                signal = higherWithoutBeSignal,
                profile = SimBotRiskProfile.ADVANCED,
                activeTrades = listOf(open1),
                lastClosedAtMillis = null,
                nowMillis = afterAdvInterval
            ).skipReason
        )
    }

    @Test
    fun `executing an open order automatically creates a protective stop order event`() {
        val account0 = sampleAccount(profile = SimBotRiskProfile.MODERATE)
        val signal = longSignal(score = 72, price = 100.0)
        val setup = SimBotEngine.selectEligibleSetup(signal, account0.profile, emptyList(), null, 1_000L)!!
        val armed = SimBotEngine.armTrade(account0, signal, setup, 1_000L)!!

        val executed = SimBotEngine.onPriceTick(armed.updatedAccount, armed.updatedTrade, 99.0, 2_000L)!!
        assertEquals(SimTradeStatus.OPEN, executed.updatedTrade.status)
        assertEquals(2_000L, executed.updatedTrade.enteredAtMillis)

        val stopEvent = executed.events.firstOrNull { it.type == SimTradeEventType.STOP_ORDER_CREATED }
        assertNotNull(stopEvent)
        assertEquals(executed.updatedTrade.initialStopLossPrice, stopEvent!!.price, 0.0001)
        assertEquals(2_000L, stopEvent.timestampMillis)
    }

    @Test
    fun `only open (ARMED) orders can be closed manually while executed orders cannot`() {
        val account0 = sampleAccount(profile = SimBotRiskProfile.MODERATE)
        val signal = longSignal(score = 72, price = 100.0)
        val setup = SimBotEngine.selectEligibleSetup(signal, account0.profile, emptyList(), null, 1_000L)!!
        val armed = SimBotEngine.armTrade(account0, signal, setup, 1_000L)!!

        // Pending (ARMED / UI: OPEN) order CAN be closed manually and records closedAtMillis
        val cancelled = SimBotEngine.closeTradeManually(armed.updatedAccount, armed.updatedTrade, 99.5, 1_500L)
        assertNotNull(cancelled)
        assertEquals(SimTradeStatus.CANCELLED, cancelled!!.updatedTrade.status)
        assertEquals(SimTradeCloseReason.MANUAL, cancelled.updatedTrade.closeReason)
        assertEquals(1_500L, cancelled.updatedTrade.closedAtMillis)

        // Executed (OPEN / UI: EXECUTED) order CANNOT be closed manually
        val executed = SimBotEngine.onPriceTick(armed.updatedAccount, armed.updatedTrade, 99.0, 2_000L)!!
        assertNull(
            SimBotEngine.closeTradeManually(executed.updatedAccount, executed.updatedTrade, 100.0, 2_500L)
        )

        // Partially executed (PARTIAL_TP1) order CANNOT be closed manually
        val partial = SimBotEngine.onPriceTick(executed.updatedAccount, executed.updatedTrade, 104.0, 3_000L)!!
        assertEquals(SimTradeStatus.PARTIAL_TP1, partial.updatedTrade.status)
        assertNull(
            SimBotEngine.closeTradeManually(partial.updatedAccount, partial.updatedTrade, 105.0, 3_500L)
        )
    }

    @Test
    fun `same-tick gap past TP2 executes TP1 partial and closes TP2 immediately at limit target prices`() {
        val account0 = sampleAccount(profile = SimBotRiskProfile.MODERATE)
        val signal = longSignal(score = 72, price = 100.0)
        val setup = SimBotEngine.selectEligibleSetup(signal, account0.profile, emptyList(), null, 1_000L)!!
        val armed = SimBotEngine.armTrade(account0, signal, setup, 1_000L)!!
        val opened = SimBotEngine.onPriceTick(armed.updatedAccount, armed.updatedTrade, 99.0, 2_000L)!!

        // Price gaps directly to $112.0 (above TP1=$104 and TP2=$109) in a single tick
        val gapped = SimBotEngine.onPriceTick(opened.updatedAccount, opened.updatedTrade, 112.0, 3_000L)!!
        assertEquals(SimTradeStatus.CLOSED, gapped.updatedTrade.status)
        assertEquals(SimTradeCloseReason.TP2, gapped.updatedTrade.closeReason)
        assertTrue(gapped.updatedTrade.tp1Hit)
        // Resting limit TP fills at target prices ($104 and $109), NOT inflated $112 tick
        assertEquals(104.0, gapped.updatedTrade.tp1FillPrice!!, 0.0001)
        assertEquals(109.0, gapped.updatedTrade.closePrice!!, 0.0001)
        assertEquals(2, gapped.ledgerEntries.size)
        assertEquals(SimLedgerEntryType.PARTIAL_CLOSE_TP1_LONG, gapped.ledgerEntries[0].type)
        assertEquals(104.0, gapped.ledgerEntries[0].unitPrice, 0.0001)
        assertEquals(SimLedgerEntryType.CLOSE_LONG, gapped.ledgerEntries[1].type)
        assertEquals(109.0, gapped.ledgerEntries[1].unitPrice, 0.0001)
        assertTrue(gapped.events.any { it.type == SimTradeEventType.TP1_HIT_BE_MOVED })
        assertTrue(gapped.events.any { it.type == SimTradeEventType.TP2_HIT })
        assertEquals(0.0, gapped.updatedTrade.remainingQuantity, 1e-9)
        assertEquals(0.0, gapped.updatedAccount.reservedMarginUsd, 0.01)
    }

    @Test
    fun `limit TP fills at target1Price and target2Price without inflating profit on overshooting ticks`() {
        val account0 = sampleAccount(profile = SimBotRiskProfile.MODERATE)
        val signal = longSignal(score = 72, price = 100.0)
        val setup = SimBotEngine.selectEligibleSetup(signal, account0.profile, emptyList(), null, 1_000L)!!
        val armed = SimBotEngine.armTrade(account0, signal, setup, 1_000L)!!
        val opened = SimBotEngine.onPriceTick(armed.updatedAccount, armed.updatedTrade, 99.0, 2_000L)!!

        // Overshooting tick at $105.50 (above TP1=$104, below TP2=$109) fills TP1 at $104.00
        val tp1 = SimBotEngine.onPriceTick(opened.updatedAccount, opened.updatedTrade, 105.5, 3_000L)!!
        assertEquals(SimTradeStatus.PARTIAL_TP1, tp1.updatedTrade.status)
        assertEquals(104.0, tp1.updatedTrade.tp1FillPrice!!, 0.0001)
        assertEquals(104.0, tp1.ledgerEntries.single().unitPrice, 0.0001)

        // Overshooting tick at $111.00 (above TP2=$109) fills TP2 at $109.00
        val tp2 = SimBotEngine.onPriceTick(tp1.updatedAccount, tp1.updatedTrade, 111.0, 4_000L)!!
        assertEquals(SimTradeStatus.CLOSED, tp2.updatedTrade.status)
        assertEquals(109.0, tp2.updatedTrade.closePrice!!, 0.0001)
        assertEquals(109.0, tp2.ledgerEntries.single().unitPrice, 0.0001)
    }

    @Test
    fun `post-TP1 progressive trailing stop locks profit monotonically and closes with TP1_TRAILING`() {
        val account0 = sampleAccount(profile = SimBotRiskProfile.MODERATE)
        val signal = longSignal(score = 72, price = 100.0) // entry 99, SL 94, TP1 104, TP2 109, ATR 1.5%
        val setup = SimBotEngine.selectEligibleSetup(signal, account0.profile, emptyList(), null, 1_000L)!!
        val armed = SimBotEngine.armTrade(account0, signal, setup, 1_000L)!!
        val opened = SimBotEngine.onPriceTick(armed.updatedAccount, armed.updatedTrade, 99.0, 2_000L)!!

        // Hit TP1 at $104 -> moves stop to fee-safe BE (~$99.25)
        val tp1 = SimBotEngine.onPriceTick(opened.updatedAccount, opened.updatedTrade, 104.0, 3_000L)!!
        val beStop = tp1.updatedTrade.currentStopLossPrice
        assertTrue(beStop > 99.0 && beStop < 100.0)

        // Price advances to $107.5 (70% of TP1->TP2 range >= 45% Moderate activation & >= 65% milestone!)
        val trailed = SimBotEngine.onPriceTick(tp1.updatedAccount, tp1.updatedTrade, 107.5, 4_000L)!!
        assertEquals(SimTradeStatus.PARTIAL_TP1, trailed.updatedTrade.status)
        assertTrue(
            "Expected trailing stop (${trailed.updatedTrade.currentStopLossPrice}) to lock profit well above BE ($beStop)",
            trailed.updatedTrade.currentStopLossPrice >= 104.0
        )
        assertTrue(trailed.events.any { it.type == SimTradeEventType.TRAILING_STOP_MOVED })

        // Minor pullback to $106.5 must NEVER loosen the trailing stop
        val stopBeforePullback = trailed.updatedTrade.currentStopLossPrice
        val minorDip = SimBotEngine.onPriceTick(trailed.updatedAccount, trailed.updatedTrade, 106.5, 5_000L)
        if (minorDip != null) {
            assertEquals(stopBeforePullback, minorDip.updatedTrade.currentStopLossPrice, 0.0001)
        }

        // Deeper reversal hits the trailing stop -> closes remaining with TP1_TRAILING and positive tranche profit!
        val closedTrailing = SimBotEngine.onPriceTick(trailed.updatedAccount, trailed.updatedTrade, stopBeforePullback, 6_000L)!!
        assertEquals(SimTradeStatus.CLOSED, closedTrailing.updatedTrade.status)
        assertEquals(SimTradeCloseReason.TP1_TRAILING, closedTrailing.updatedTrade.closeReason)
        assertTrue(closedTrailing.events.any { it.type == SimTradeEventType.TRAILING_STOP_HIT })
        assertTrue(
            "Expected trailing stop exit tranche to lock positive profit",
            closedTrailing.ledgerEntries.single().realizedPnlUsd > 0.0
        )
    }

    @Test
    fun `recalibrates TP1 and TP2 proportionally when entry fills meaningfully away from planned trigger`() {
        val account0 = sampleAccount(profile = SimBotRiskProfile.MODERATE)
        // Planned: trigger = 99.0, SL = 94.0 (risk = 5.0), TP1 = 104.0 (1.0R), TP2 = 109.0 (2.0R)
        val signal = longSignal(score = 72, price = 100.0)
        val setup = SimBotEngine.selectEligibleSetup(signal, account0.profile, emptyList(), null, 1_000L)!!
        val armed = SimBotEngine.armTrade(account0, signal, setup, 1_000L)!!

        // Favorable gap fill at $97.0 (2.02% below planned trigger 99.0; actualRisk = 3.0 vs plannedRisk = 5.0)
        val opened = SimBotEngine.onPriceTick(armed.updatedAccount, armed.updatedTrade, 97.0, 2_000L)!!
        assertEquals(97.0, opened.updatedTrade.avgEntryPrice, 0.0001)
        // Planned TP1 R = 1.0, TP2 R = 2.0 -> recalibrated from $97 with risk $3 -> TP1 = $100.0, TP2 = $103.0
        assertEquals(100.0, opened.updatedTrade.target1Price, 0.01)
        assertEquals(103.0, opened.updatedTrade.target2Price, 0.01)
        assertEquals(1.0, opened.updatedTrade.plannedRiskReward, 0.01)
    }

    @Test
    fun `pre-TP1 5-pillar defense ignores noise or conflicting signals and protects on confirmed confluence reversal`() {
        val account0 = sampleAccount(profile = SimBotRiskProfile.MODERATE)
        // Sub-0.80% MFE scenario: SHORT at $46,892, TP1 at $46,400 (1.05%), SL at $47,250 (0.76%)
        val shortBase = shortSignal(score = -70, price = 46_892.0).copy(
            coinId = "bitcoin",
            coinSymbol = "BTC",
            coinName = "Bitcoin",
            atrPercent = 1.2,
            setups = listOf(
                SimSetupCandidateInput(
                    style = "CONSERVATIVE_PULLBACK",
                    direction = SimTradeDirection.SHORT,
                    status = "READY",
                    entryLow = 46_850.0,
                    entryHigh = 46_930.0,
                    entryTriggerPrice = 46_892.0,
                    stopLossPrice = 47_250.0,
                    target1Price = 46_400.0,
                    target2Price = 45_900.0,
                    riskRewardRatio = 1.37,
                    anchor = "VWAP",
                    isRecommended = true
                )
            )
        )
        val armed = SimBotEngine.armTrade(account0, shortBase, shortBase.setups.first(), 1_000L)!!
        val opened = SimBotEngine.onPriceTick(armed.updatedAccount, armed.updatedTrade, 46_892.0, 2_000L)!!

        // 1) Price drops to $46,560 (~0.71% MFE < 0.80% profit lock, 67.5% of the way to TP1) while confluence stays bearish (-35):
        //    Stop Loss MUST stay intact at $47,250!
        val stillBearishSignal = shortBase.copy(
            currentPriceUsd = 46_560.0,
            score = -35,
            agreementPercent = 72,
            hasConflict = false
        )
        val afterDip = SimBotEngine.onPriceTick(
            account = opened.updatedAccount,
            trade = opened.updatedTrade,
            currentPrice = 46_560.0,
            nowMillis = 30_000L,
            signal = stillBearishSignal,
            adverseFlowSustained = true
        )!!
        assertEquals(47_250.0, afterDip.updatedTrade.currentStopLossPrice, 0.01)
        assertTrue(afterDip.events.isEmpty())

        // 2) Unsustained 1-tick flip (adverseFlowSustained = false) MUST NOT move stop yet
        val reversedConfluenceSignal = shortBase.copy(
            currentPriceUsd = 46_600.0,
            score = 32,
            verdict = "BUY",
            agreementPercent = 70,
            hasConflict = false
        )
        val unsustained = SimBotEngine.onPriceTick(
            account = afterDip.updatedAccount,
            trade = afterDip.updatedTrade,
            currentPrice = 46_600.0,
            nowMillis = 40_000L,
            signal = reversedConfluenceSignal,
            adverseFlowSustained = false
        )
        if (unsustained != null) {
            assertEquals(47_250.0, unsustained.updatedTrade.currentStopLossPrice, 0.01)
        }

        // 3) Sustained 5-pillar confluence reversal (score +32, 70% agreement, no conflict) after reaching 67.5% to TP1:
        //    Stop moves defensively to fee-safe Break-Even
        val defended = SimBotEngine.onPriceTick(
            account = afterDip.updatedAccount,
            trade = afterDip.updatedTrade,
            currentPrice = 46_650.0,
            nowMillis = 75_000L,
            signal = reversedConfluenceSignal,
            adverseFlowSustained = true
        )!!
        val expectedBe = SimBotEngine.calculateBreakEvenStopPrice(
            direction = SimTradeDirection.SHORT,
            avgEntryPrice = 46_892.0,
            target1Price = 46_400.0,
            feeRate = SIM_BOT_DEFAULT_FEE_RATE
        )
        assertEquals(expectedBe, defended.updatedTrade.currentStopLossPrice, 0.01)
        assertTrue(defended.events.any { it.type == SimTradeEventType.PRE_TP1_DEFENSE_STOP_MOVED })

        // 4) Price continues reversing upward past defensive BE -> exits with DEFENSIVE_BE (>= $0 net) instead of SL_FULL!
        val closedDefensiveBe = SimBotEngine.onPriceTick(
            account = defended.updatedAccount,
            trade = defended.updatedTrade,
            currentPrice = expectedBe,
            nowMillis = 90_000L
        )!!
        assertEquals(SimTradeStatus.CLOSED, closedDefensiveBe.updatedTrade.status)
        assertEquals(SimTradeCloseReason.DEFENSIVE_BE, closedDefensiveBe.updatedTrade.closeReason)
        assertTrue(closedDefensiveBe.events.any { it.type == SimTradeEventType.BREAK_EVEN_HIT })
        assertTrue(
            "Expected defensive BE trade to finish net >= 0 (no SL_FULL loss), got ${closedDefensiveBe.updatedTrade.realizedPnlUsd}",
            closedDefensiveBe.updatedTrade.realizedPnlUsd >= 0.0
        )
    }

    @Test
    fun `pre-TP1 5-pillar defense rejects conflicting, weak, or low-agreement signals to avoid whipsaw stops`() {
        val account0 = sampleAccount(profile = SimBotRiskProfile.MODERATE)
        // Entry 100.0, SL 101.2 (1.2%), TP1 99.0 (1.0%), dip to 99.35 (0.65% MFE < 0.80% lock, 65% to TP1)
        val shortBase = shortSignal(score = -70, price = 100.0).copy(
            setups = listOf(
                SimSetupCandidateInput(
                    style = "CONSERVATIVE_PULLBACK",
                    direction = SimTradeDirection.SHORT,
                    status = "READY",
                    entryLow = 99.9,
                    entryHigh = 100.1,
                    entryTriggerPrice = 100.0,
                    stopLossPrice = 101.2,
                    target1Price = 99.0,
                    target2Price = 98.0,
                    riskRewardRatio = 1.4,
                    anchor = "VWAP",
                    isRecommended = true
                )
            )
        )
        val armed = SimBotEngine.armTrade(account0, shortBase, shortBase.setups.first(), 1_000L)!!
        val opened = SimBotEngine.onPriceTick(armed.updatedAccount, armed.updatedTrade, 100.0, 2_000L)!!
        val afterDip = SimBotEngine.onPriceTick(opened.updatedAccount, opened.updatedTrade, 99.35, 3_000L)!!

        // Conflicting pillars (hasConflict = true) -> rejected
        val conflicting = shortBase.copy(currentPriceUsd = 99.5, score = 40, agreementPercent = 75, hasConflict = true)
        assertTrue(!SimBotEngine.isConfluenceReversedAgainstTrade(afterDip.updatedTrade, conflicting))

        // Weak opposite score (+15 < 25) -> rejected
        val weak = shortBase.copy(currentPriceUsd = 99.5, score = 15, agreementPercent = 75, hasConflict = false)
        assertTrue(!SimBotEngine.isConfluenceReversedAgainstTrade(afterDip.updatedTrade, weak))

        // Low agreement across pillars (50% < 60%) -> rejected
        val lowAgreement = shortBase.copy(currentPriceUsd = 99.5, score = 35, agreementPercent = 50, hasConflict = false)
        assertTrue(!SimBotEngine.isConfluenceReversedAgainstTrade(afterDip.updatedTrade, lowAgreement))

        // None of these should alter Stop Loss
        assertNull(
            SimBotEngine.onPriceTick(
                account = afterDip.updatedAccount,
                trade = afterDip.updatedTrade,
                currentPrice = 99.5,
                nowMillis = 60_000L,
                signal = conflicting,
                adverseFlowSustained = true
            )
        )
    }

    @Test
    fun `M1 cancels delayed armed fill when signal flips or decays below minScore and expires ADVANCED orders in 20m`() {
        val account0 = sampleAccount(profile = SimBotRiskProfile.ADVANCED)
        val signal = longSignal(score = 36, price = 100.0).copy(atrPercent = 1.0)
        val armed = SimBotEngine.armTrade(account0, signal, signal.setups.first(), 10_000L)!!

        // ADVANCED expiration is calibrated to 20 minutes
        assertEquals(20L * 60L * 1000L, armed.updatedTrade.expiresAtMillis - armed.updatedTrade.createdAtMillis)

        // Delayed fill (>= 1s) with flipped score -> CANCELLED (SIGNAL_INVALIDATED)
        val flipped = SimBotEngine.onPriceTick(
            account = armed.updatedAccount,
            trade = armed.updatedTrade,
            currentPrice = 99.0,
            nowMillis = 15_000L,
            signal = signal.copy(score = -18, currentPriceUsd = 99.0)
        )!!
        assertEquals(SimTradeStatus.CANCELLED, flipped.updatedTrade.status)
        assertEquals(SimTradeCloseReason.SIGNAL_INVALIDATED, flipped.updatedTrade.closeReason)

        // Delayed fill with score dropped below minScore (22 < 30) -> CANCELLED
        val decayed = SimBotEngine.onPriceTick(
            account = armed.updatedAccount,
            trade = armed.updatedTrade,
            currentPrice = 99.0,
            nowMillis = 15_000L,
            signal = signal.copy(score = 22, currentPriceUsd = 99.0)
        )!!
        assertEquals(SimTradeStatus.CANCELLED, decayed.updatedTrade.status)
        assertEquals(SimTradeCloseReason.SIGNAL_INVALIDATED, decayed.updatedTrade.closeReason)

        // Delayed fill with healthy score (>= 30, same direction, no conflict) -> EXECUTED
        val valid = SimBotEngine.onPriceTick(
            account = armed.updatedAccount,
            trade = armed.updatedTrade,
            currentPrice = 99.0,
            nowMillis = 15_000L,
            signal = signal.copy(score = 34, currentPriceUsd = 99.0)
        )!!
        assertEquals(SimTradeStatus.OPEN, valid.updatedTrade.status)

        // Instant fill (< 1s) executes even if score briefly ticks down
        val instant = SimBotEngine.onPriceTick(
            account = armed.updatedAccount,
            trade = armed.updatedTrade,
            currentPrice = 99.0,
            nowMillis = 10_500L,
            signal = signal.copy(score = 22, currentPriceUsd = 99.0)
        )!!
        assertEquals(SimTradeStatus.OPEN, instant.updatedTrade.status)
    }

    @Test
    fun `M3 enforces 15m post-SL_FULL cooldown on ADVANCED and rejects micro stops tighter than 0_60pct`() {
        val signal = longSignal(score = 35, price = 100.0).copy(atrPercent = 1.0)
        val closedAt = 100_000L

        // Normal close (win/BE): after 4 min (> 3m cooldown) -> allowed
        assertNotNull(
            SimBotEngine.selectEligibleSetup(
                signal = signal,
                profile = SimBotRiskProfile.ADVANCED,
                activeTrades = emptyList(),
                lastClosedAtMillis = closedAt,
                nowMillis = closedAt + 4L * 60L * 1000L,
                lastClosedWasStopLoss = false
            )
        )

        // SL_FULL close: after 4 min (< 15m stopLossCooldown) -> blocked with COOLDOWN_ACTIVE
        assertEquals(
            SimSetupSkipReason.COOLDOWN_ACTIVE,
            SimBotEngine.evaluateSetupWithReason(
                signal = signal,
                profile = SimBotRiskProfile.ADVANCED,
                activeTrades = emptyList(),
                lastClosedAtMillis = closedAt,
                nowMillis = closedAt + 4L * 60L * 1000L,
                lastClosedWasStopLoss = true
            ).skipReason
        )
        // After 16 min (> 15m stopLossCooldown) -> allowed
        assertNotNull(
            SimBotEngine.selectEligibleSetup(
                signal = signal,
                profile = SimBotRiskProfile.ADVANCED,
                activeTrades = emptyList(),
                lastClosedAtMillis = closedAt,
                nowMillis = closedAt + 16L * 60L * 1000L,
                lastClosedWasStopLoss = true
            )
        )

        // Micro stop (0.35% < 0.60% floor) -> rejected with INVALID_GEOMETRY
        val microStopSignal = signal.copy(
            setups = listOf(
                signal.setups.first().copy(
                    entryLow = 99.8,
                    entryHigh = 100.0,
                    entryTriggerPrice = 99.9,
                    stopLossPrice = 99.55, // 0.35% stop distance
                    target1Price = 100.5,
                    target2Price = 101.0,
                    riskRewardRatio = 1.7
                )
            )
        )
        assertEquals(
            SimSetupSkipReason.INVALID_GEOMETRY,
            SimBotEngine.evaluateSetupWithReason(
                signal = microStopSignal,
                profile = SimBotRiskProfile.ADVANCED,
                activeTrades = emptyList(),
                lastClosedAtMillis = null,
                nowMillis = closedAt + 20L * 60L * 1000L
            ).skipReason
        )
    }

    @Test
    fun `M4 locks fee-safe positive break-even at 0_80pct MFE and trails stop further at 1_15pct MFE`() {
        val account0 = sampleAccount(profile = SimBotRiskProfile.ADVANCED)
        val signal = longSignal(score = 40, price = 100.0).copy(
            setups = listOf(
                SimSetupCandidateInput(
                    style = "CONSERVATIVE_PULLBACK",
                    direction = SimTradeDirection.LONG,
                    status = "READY",
                    entryLow = 99.9,
                    entryHigh = 100.1,
                    entryTriggerPrice = 100.0,
                    stopLossPrice = 98.8, // 1.2% SL
                    target1Price = 102.0, // 2.0% TP1
                    target2Price = 104.0,
                    riskRewardRatio = 1.67,
                    anchor = "VWAP",
                    isRecommended = true
                )
            )
        )
        val armed = SimBotEngine.armTrade(account0, signal, signal.setups.first(), 1_000L)!!
        val opened = SimBotEngine.onPriceTick(armed.updatedAccount, armed.updatedTrade, 100.0, 2_000L)!!

        // Reach +0.90% MFE ($100.90) without any confluence reversal -> moves stop to fee-safe positive BE ($100.30)
        val lockedBe = SimBotEngine.onPriceTick(opened.updatedAccount, opened.updatedTrade, 100.90, 3_000L)!!
        assertEquals(100.30, lockedBe.updatedTrade.currentStopLossPrice, 0.01)
        assertTrue(lockedBe.events.any { it.type == SimTradeEventType.PRE_TP1_DEFENSE_STOP_MOVED })

        // Extend to +1.30% MFE ($101.30) -> trails stop higher monotonically (~$100.585)
        val trailed = SimBotEngine.onPriceTick(lockedBe.updatedAccount, lockedBe.updatedTrade, 101.30, 4_000L)!!
        assertTrue(
            "Expected trailing stop (${trailed.updatedTrade.currentStopLossPrice}) > BE (100.30)",
            trailed.updatedTrade.currentStopLossPrice > 100.35
        )
        assertTrue(trailed.events.any { it.type == SimTradeEventType.TRAILING_STOP_MOVED })

        // Reversal back to locked stop exits with DEFENSIVE_BE and positive net PnL after round-trip fees
        val stopLevel = trailed.updatedTrade.currentStopLossPrice
        val closed = SimBotEngine.onPriceTick(trailed.updatedAccount, trailed.updatedTrade, stopLevel, 5_000L)!!
        assertEquals(SimTradeStatus.CLOSED, closed.updatedTrade.status)
        assertEquals(SimTradeCloseReason.DEFENSIVE_BE, closed.updatedTrade.closeReason)
        assertTrue(
            "Expected net PnL > 0 after round-trip fees, got ${closed.updatedTrade.realizedPnlUsd}",
            closed.updatedTrade.realizedPnlUsd > 0.0
        )
    }
}
