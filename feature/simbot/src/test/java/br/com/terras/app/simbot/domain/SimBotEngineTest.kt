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

        // Score 24 (early BUY signal): rejected by Moderate (>=30), accepted by Advanced (>=20)
        val buy24 = longSignal(score = 24, rr = 1.32)
        assertEquals(
            SimSetupSkipReason.SCORE_BELOW_MIN,
            SimBotEngine.evaluateSetupWithReason(buy24, SimBotRiskProfile.MODERATE, emptyList(), null, 2_000L).skipReason
        )
        assertNotNull(
            SimBotEngine.selectEligibleSetup(buy24, SimBotRiskProfile.ADVANCED, emptyList(), null, 2_000L)
        )
    }

    @Test
    fun `advanced profile allows conditional setups and small real-balance accounts arm orders`() {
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
        assertNotNull(
            SimBotEngine.selectEligibleSetup(conditionalSignal, SimBotRiskProfile.ADVANCED, emptyList(), null, 2_000L)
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

        // Price rallies to TP1 ($104) -> PARTIAL_TP1 (50%), Stop moved to avgEntryPrice ($99)
        val tp1 = SimBotEngine.onPriceTick(opened.updatedAccount, opened.updatedTrade, 104.0, 3_000L)!!
        assertEquals(SimTradeStatus.PARTIAL_TP1, tp1.updatedTrade.status)
        assertTrue(tp1.updatedTrade.tp1Hit)
        assertEquals(99.0, tp1.updatedTrade.currentStopLossPrice, 0.0001)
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

        // Drop to TP1 ($96) -> partial profit + stop moved to entry ($101)
        val tp1 = SimBotEngine.onPriceTick(opened.updatedAccount, opened.updatedTrade, 96.0, 3_000L)!!
        assertEquals(SimTradeStatus.PARTIAL_TP1, tp1.updatedTrade.status)
        assertEquals(101.0, tp1.updatedTrade.currentStopLossPrice, 0.0001)

        // Bounce back to BE ($101) -> closes remaining with TP1_BE and still net positive
        val be = SimBotEngine.onPriceTick(tp1.updatedAccount, tp1.updatedTrade, 101.0, 4_000L)!!
        assertEquals(SimTradeStatus.CLOSED, be.updatedTrade.status)
        assertEquals(SimTradeCloseReason.TP1_BE, be.updatedTrade.closeReason)
        assertTrue(be.updatedTrade.realizedPnlUsd > 0.0)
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

        // Once order #1 is OPEN at 99.2:
        val open1 = armed1.copy(status = SimTradeStatus.OPEN, avgEntryPrice = 99.2, reservedMarginUsd = 2_000.0)

        // Conservative (max 1/coin) rejects a 2nd order even at a distinct price
        val signal2 = signal1.copy(
            currentPriceUsd = 101.0,
            setups = listOf(
                signal1.setups.first().copy(
                    entryLow = 100.1,
                    entryHigh = 100.3,
                    entryTriggerPrice = 100.2,
                    stopLossPrice = 97.0,
                    target1Price = 105.0,
                    target2Price = 109.0
                )
            )
        )
        assertEquals(
            SimSetupSkipReason.ACTIVE_TRADE_ON_COIN,
            SimBotEngine.evaluateSetupWithReason(signal2, SimBotRiskProfile.CONSERVATIVE, listOf(open1), null, 3_000L).skipReason
        )

        // Duplicate entry right on top of open1 (99.25 vs 99.2 -> 0.05% < 0.25%) is rejected
        val dupSignal = signal1.copy(
            currentPriceUsd = 100.0,
            setups = listOf(signal1.setups.first().copy(entryTriggerPrice = 99.25))
        )
        assertEquals(
            SimSetupSkipReason.ACTIVE_TRADE_ON_COIN,
            SimBotEngine.evaluateSetupWithReason(dupSignal, SimBotRiskProfile.ADVANCED, listOf(open1), null, 3_000L).skipReason
        )

        // Moderate (max 2/coin) accepts order #2 at a distinct entry price
        assertNotNull(
            SimBotEngine.selectEligibleSetup(signal2, SimBotRiskProfile.MODERATE, listOf(open1), null, 3_000L)
        )

        // Once order #2 is also OPEN on coin, Moderate blocks #3 while Advanced allows #3
        val open2 = open1.copy(id = 2L, avgEntryPrice = 100.2, entryTriggerPrice = 100.2)
        val signal3 = signal1.copy(
            currentPriceUsd = 102.0,
            setups = listOf(
                signal1.setups.first().copy(
                    entryLow = 101.1,
                    entryHigh = 101.3,
                    entryTriggerPrice = 101.2,
                    stopLossPrice = 98.0,
                    target1Price = 106.0,
                    target2Price = 110.0
                )
            )
        )
        assertEquals(
            SimSetupSkipReason.ACTIVE_TRADE_ON_COIN,
            SimBotEngine.evaluateSetupWithReason(signal3, SimBotRiskProfile.MODERATE, listOf(open1, open2), null, 4_000L).skipReason
        )
        assertNotNull(
            SimBotEngine.selectEligibleSetup(signal3, SimBotRiskProfile.ADVANCED, listOf(open1, open2), null, 4_000L)
        )

        // Once 3 orders are active on coin, Advanced blocks #4
        val open3 = open1.copy(id = 3L, avgEntryPrice = 101.2, entryTriggerPrice = 101.2)
        val signal4 = signal1.copy(
            currentPriceUsd = 103.0,
            setups = listOf(
                signal1.setups.first().copy(
                    entryLow = 102.1,
                    entryHigh = 102.3,
                    entryTriggerPrice = 102.2,
                    stopLossPrice = 99.0,
                    target1Price = 107.0,
                    target2Price = 111.0
                )
            )
        )
        assertEquals(
            SimSetupSkipReason.ACTIVE_TRADE_ON_COIN,
            SimBotEngine.evaluateSetupWithReason(signal4, SimBotRiskProfile.ADVANCED, listOf(open1, open2, open3), null, 5_000L).skipReason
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
}
