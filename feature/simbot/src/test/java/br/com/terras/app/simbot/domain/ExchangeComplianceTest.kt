package br.com.terras.app.simbot.domain

import br.com.terras.app.simbot.data.SimBotRepository
import br.com.terras.app.simbot.session.InMemorySimBotTrackedCoinsStore
import br.com.terras.app.simbot.session.SimBotSessionManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class ExchangeComplianceTest {

    private fun account(
        equity: Double = 1_000.0,
        profile: SimBotRiskProfile = SimBotRiskProfile.MODERATE
    ) = SimBotAccount(
        id = 1L,
        initialEquityUsd = equity,
        cashAvailableUsd = equity,
        reservedMarginUsd = 0.0,
        realizedPnlUsd = 0.0,
        profile = profile,
        status = SimBotAccountStatus.ACTIVE,
        pauseReason = SimBotPauseReason.NONE,
        lastActiveAtMillis = 1_000L,
        updatedAtMillis = 1_000L
    )

    private fun signal(
        coinId: String = "solana",
        symbol: String = "SOL",
        price: Double = 100.0,
        score: Int = 34,
        direction: SimTradeDirection = SimTradeDirection.LONG,
        regime: String = "TRENDING_UP",
        htf: String = "BULLISH",
        style: String = SimBotEngine.STYLE_CONSERVATIVE_PULLBACK,
        entryTrigger: Double = if (direction == SimTradeDirection.LONG) 99.0 else 101.0,
        sl: Double = if (direction == SimTradeDirection.LONG) 96.5 else 103.5,
        tp1: Double = if (direction == SimTradeDirection.LONG) 104.0 else 96.0,
        tp2: Double = if (direction == SimTradeDirection.LONG) 109.0 else 91.0,
        nowMillis: Long = 1_700_000_000_000L
    ): SimConfluenceSignalInput {
        val risk = abs(entryTrigger - sl)
        val reward = abs(tp1 - entryTrigger)
        return SimConfluenceSignalInput(
            coinId = coinId,
            coinSymbol = symbol,
            coinName = symbol,
            coinImageUrl = "",
            currentPriceUsd = price,
            timestampMillis = nowMillis,
            horizon = "SHORT_TERM",
            score = score,
            verdict = if (score > 0) "BUY" else "SELL",
            agreementPercent = 80,
            marketRegime = regime,
            higherTimeframeTrend = htf,
            atrPercent = 1.2,
            vwapPrice = price,
            smartAlerts = emptyList(),
            pillars = emptyList(),
            setups = listOf(
                SimSetupCandidateInput(
                    style = style,
                    direction = direction,
                    status = "READY",
                    entryLow = minOf(entryTrigger, entryTrigger * 0.999),
                    entryHigh = maxOf(entryTrigger, entryTrigger * 1.001),
                    entryTriggerPrice = entryTrigger,
                    stopLossPrice = sl,
                    target1Price = tp1,
                    target2Price = tp2,
                    riskRewardRatio = reward / risk,
                    anchor = "EMA_SUPPORT",
                    isRecommended = true
                )
            ),
            hasConflict = false,
            isLoadingInitial = false
        )
    }

    @Test
    fun `symbol filters quantize price and floor quantity without floating-point drift`() {
        val btcFilters = ExchangeSymbolCatalog.defaultFiltersFor("BTC", 95_000.0, 10_000.0)
        assertEquals(0.01, btcFilters.tickSize, 1e-12)
        assertEquals(0.00001, btcFilters.stepSize, 1e-12)

        assertEquals(95_123.46, btcFilters.roundPrice(95_123.4567), 1e-9)
        // Always floors quantity so orders never exceed available cash
        assertEquals(0.01234, btcFilters.roundQtyDown(0.01234999), 1e-9)
        assertTrue(btcFilters.isOrderQuantityValid(0.001, 95_000.0))
        assertFalse(btcFilters.isOrderQuantityValid(0.00005, 95_000.0)) // $4.75 < $10 minNotional
    }

    @Test
    fun `anti-dust TP1 split consolidates to 100 percent when remaining TP2 would be below minNotional`() {
        val solFilters = ExchangeSymbolFilters(
            symbol = "SOL",
            tickSize = 0.01,
            stepSize = 0.01,
            minQty = 0.01,
            minNotionalUsd = 10.0
        )
        // Total position = 0.20 SOL (~$20.80 at TP1=$104). 65% = 0.13 SOL ($13.52), remaining = 0.07 SOL ($7.63 < $10 dust!)
        val (tp1Qty, tp2Qty) = solFilters.sanitizeTp1Split(
            totalQty = 0.20,
            desiredTp1Fraction = 0.65,
            tp1Price = 104.0,
            tp2Price = 109.0
        )
        assertEquals(0.20, tp1Qty, 1e-9)
        assertEquals(0.0, tp2Qty, 1e-9)

        // Larger position = 1.00 SOL ($104): 65% = 0.65 SOL ($67.60) and 0.35 SOL ($38.15) both valid
        val (validTp1, validTp2) = solFilters.sanitizeTp1Split(
            totalQty = 1.00,
            desiredTp1Fraction = 0.65,
            tp1Price = 104.0,
            tp2Price = 109.0
        )
        assertEquals(0.65, validTp1, 1e-9)
        assertEquals(0.35, validTp2, 1e-9)
    }

    @Test
    fun `SPOT_ONLY venue mode rejects SHORT setups while allowing LONG setups`() {
        val spotConfig = ExchangeExecutionConfig.REALISTIC_CRYPTO_DEFAULT.copy(
            marketMode = ExchangeMarketMode.SPOT_ONLY
        )
        val shortSignal = signal(
            direction = SimTradeDirection.SHORT,
            score = -45,
            regime = "TRENDING_DOWN",
            htf = "BEARISH"
        )
        val shortEval = SimBotEngine.evaluateSetupWithReason(
            signal = shortSignal,
            profile = SimBotRiskProfile.MODERATE,
            activeTrades = emptyList(),
            lastClosedAtMillis = null,
            nowMillis = 10_000L,
            executionConfig = spotConfig
        )
        assertNull(shortEval.setup)
        assertEquals(SimSetupSkipReason.SHORT_NOT_SUPPORTED_ON_SPOT, shortEval.skipReason)

        val longSignal = signal(
            direction = SimTradeDirection.LONG,
            score = 45,
            regime = "TRENDING_UP",
            htf = "BULLISH"
        )
        val longEval = SimBotEngine.evaluateSetupWithReason(
            signal = longSignal,
            profile = SimBotRiskProfile.MODERATE,
            activeTrades = emptyList(),
            lastClosedAtMillis = null,
            nowMillis = 10_000L,
            executionConfig = spotConfig
        )
        assertNotNull(longEval.setup)
    }

    @Test
    fun `realistic execution applies maker fee on pullback limit and taker fee plus slippage on market and stop fills`() {
        val cfg = ExchangeExecutionConfig.REALISTIC_CRYPTO_DEFAULT
        val acc0 = account(equity = 1_000.0, profile = SimBotRiskProfile.MODERATE)

        // 1. Passive pullback entry uses MAKER fee (0.08%) and no adverse market slippage
        val pbSig = signal(score = 34, price = 100.0, entryTrigger = 99.0, sl = 96.5, tp1 = 104.0, tp2 = 109.0)
        val pbSetup = SimBotEngine.selectEligibleSetup(pbSig, acc0.profile, emptyList(), null, 1_000L, executionConfig = cfg)!!
        assertEquals(SimBotEngine.STYLE_CONSERVATIVE_PULLBACK, pbSetup.style)
        val pbArmed = SimBotEngine.armTrade(acc0, pbSig, pbSetup, 1_000L, executionConfig = cfg)!!
        val pbOpened = SimBotEngine.onPriceTick(
            account = pbArmed.updatedAccount,
            trade = pbArmed.updatedTrade,
            currentPrice = 99.0,
            nowMillis = 1_500L,
            executionConfig = cfg
        )!!
        assertEquals(99.0, pbOpened.updatedTrade.avgEntryPrice, 0.01)
        val expectedMakerFee = pbOpened.updatedTrade.reservedMarginUsd * cfg.makerFeeRate
        assertEquals(expectedMakerFee, pbOpened.updatedTrade.totalFeesUsd, 0.0001)

        // Stop Loss exit applies adverse stop friction (half-spread + stop slippage) + TAKER fee (0.10%)
        val slClosed = SimBotEngine.onPriceTick(
            account = pbOpened.updatedAccount,
            trade = pbOpened.updatedTrade,
            currentPrice = 96.5,
            nowMillis = 2_500L,
            executionConfig = cfg
        )!!
        assertEquals(SimTradeCloseReason.SL_FULL, slClosed.updatedTrade.closeReason)
        assertTrue(
            "Stop exit price (${slClosed.updatedTrade.closePrice}) must include adverse slippage below trigger 96.5",
            slClosed.updatedTrade.closePrice!! < 96.5
        )
        val exitLedger = slClosed.ledgerEntries.single()
        assertEquals(exitLedger.notionalUsd * cfg.takerFeeRate, exitLedger.feeUsd, 0.0001)

        // 2. M13: Wide stop (> 1.80% from spot) must NOT promote to MARKET_MOMENTUM (falls back to pullback)
        val wideStopSig = signal(score = 50, price = 100.0, entryTrigger = 99.2, sl = 97.5, tp1 = 104.5, tp2 = 109.0)
        val wideStopSetup = SimBotEngine.selectEligibleSetup(wideStopSig, acc0.profile, emptyList(), null, 10_000L, executionConfig = cfg)!!
        assertEquals(SimBotEngine.STYLE_CONSERVATIVE_PULLBACK, wideStopSetup.style)

        // 3. MARKET_MOMENTUM entry with tight structural stop (<= 1.80%) applies adverse market friction + TAKER fee
        val mktSig = signal(score = 50, price = 100.0, entryTrigger = 99.3, sl = 98.5, tp1 = 103.5, tp2 = 106.5)
        val mktSetup = SimBotEngine.selectEligibleSetup(mktSig, acc0.profile, emptyList(), null, 10_000L, executionConfig = cfg)!!
        assertEquals(SimBotEngine.STYLE_MARKET_MOMENTUM, mktSetup.style)
        val mktArmed = SimBotEngine.armTrade(acc0, mktSig, mktSetup, 10_000L, executionConfig = cfg)!!
        val mktOpened = SimBotEngine.onPriceTick(
            account = mktArmed.updatedAccount,
            trade = mktArmed.updatedTrade,
            currentPrice = 100.0,
            nowMillis = 10_000L,
            executionConfig = cfg
        )!!
        assertTrue(
            "LONG market entry (${mktOpened.updatedTrade.avgEntryPrice}) must pay adverse spread+slippage above spot 100.0",
            mktOpened.updatedTrade.avgEntryPrice > 100.0
        )
        assertEquals(
            mktOpened.updatedTrade.reservedMarginUsd * cfg.takerFeeRate,
            mktOpened.updatedTrade.totalFeesUsd,
            0.0001
        )

        // 4. M14: Pre-TP1 MFE profit lock under realistic friction moves SL to ~0.42% buffer and closes as DEFENSIVE_BE with net PnL > 0
        val entry = mktOpened.updatedTrade.avgEntryPrice
        val locked = SimBotEngine.onPriceTick(
            account = mktOpened.updatedAccount,
            trade = mktOpened.updatedTrade,
            currentPrice = entry * 1.010, // +1.00% MFE >= 0.80% activation, still below TP1
            nowMillis = 15_000L,
            executionConfig = cfg
        )!!
        assertTrue(
            "M14 BE stop (${locked.updatedTrade.currentStopLossPrice}) must cover taker fees + stop friction (> +0.37%)",
            locked.updatedTrade.currentStopLossPrice >= entry * 1.0038
        )
        // Reversal with slight tick overshoot (-0.04% below locked stop) still closes DEFENSIVE_BE with positive net PnL
        val beClosed = SimBotEngine.onPriceTick(
            account = locked.updatedAccount,
            trade = locked.updatedTrade,
            currentPrice = locked.updatedTrade.currentStopLossPrice * 0.9996,
            nowMillis = 20_000L,
            executionConfig = cfg
        )!!
        assertEquals(SimTradeStatus.CLOSED, beClosed.updatedTrade.status)
        assertEquals(SimTradeCloseReason.DEFENSIVE_BE, beClosed.updatedTrade.closeReason)
        assertTrue(
            "M14 DEFENSIVE_BE under realistic fees+slippage must finish net positive, got ${beClosed.updatedTrade.realizedPnlUsd}",
            beClosed.updatedTrade.realizedPnlUsd > 0.0
        )
    }

    @Test
    fun `emergencyClosePosition liquidates OPEN positions with taker fee and exact equity conservation while closeTradeManually stays ARMED-only`() {
        val cfg = ExchangeExecutionConfig.REALISTIC_CRYPTO_DEFAULT
        val acc0 = account(equity = 1_000.0, profile = SimBotRiskProfile.MODERATE)
        val sig = signal(score = 34, price = 100.0, entryTrigger = 99.0, sl = 96.5, tp1 = 104.0, tp2 = 109.0)
        val setup = SimBotEngine.selectEligibleSetup(sig, acc0.profile, emptyList(), null, 1_000L, executionConfig = cfg)!!
        val armed = SimBotEngine.armTrade(acc0, sig, setup, 1_000L, executionConfig = cfg)!!
        val opened = SimBotEngine.onPriceTick(armed.updatedAccount, armed.updatedTrade, 99.0, 1_500L, executionConfig = cfg)!!

        // Routine closeTradeManually still refuses open positions
        assertNull(SimBotEngine.closeTradeManually(opened.updatedAccount, opened.updatedTrade, 101.0, 2_000L))

        // Explicit emergencyClosePosition liquidates the open position at market with slippage + taker fee
        val emergency = SimBotEngine.emergencyClosePosition(
            account = opened.updatedAccount,
            trade = opened.updatedTrade,
            marketPrice = 101.0,
            nowMillis = 2_000L,
            executionConfig = cfg
        )
        assertNotNull(emergency)
        assertEquals(SimTradeStatus.CLOSED, emergency!!.updatedTrade.status)
        assertEquals(SimTradeCloseReason.EMERGENCY_CLOSE, emergency.updatedTrade.closeReason)
        assertEquals(0.0, emergency.updatedAccount.reservedMarginUsd, 0.0001)
        assertTrue(emergency.updatedTrade.closePrice!! < 101.0)
        // Exact accounting conservation: initialEquity + realizedPnl == totalRealizedEquity
        assertEquals(
            acc0.initialEquityUsd + emergency.updatedAccount.realizedPnlUsd,
            emergency.updatedAccount.totalRealizedEquityUsd,
            0.01
        )
    }

    @Test
    fun `gateway guarantees clientOrderId idempotency and reduceOnly protective SL and TP synchronization`() = runTest {
        val gateway = SimulatedExchangeExecutionGateway()
        val cid = gateway.generateClientOrderId("SOL", "ENTRY", 1_000L)
        val req = ExchangeOrderRequest(
            clientOrderId = cid,
            coinId = "solana",
            symbol = "SOL",
            side = ExchangeOrderSide.BUY,
            orderType = ExchangeOrderType.MARKET,
            quantity = 2.0,
            price = 100.0,
            reduceOnly = false,
            postOnly = false,
            timestampMillis = 1_000L
        )
        val ack1 = gateway.submitOrder(req)
        val ack2 = gateway.submitOrder(req)
        assertEquals(ack1, ack2)
        assertEquals(1, gateway.submittedOrderCount())
        assertEquals(ExchangeOrderStatus.FILLED, ack1.status)
        assertEquals(ExchangeLiquidityRole.TAKER, ack1.liquidityRole)

        val protectiveAcks = gateway.syncProtectiveOrders(
            coinId = "solana",
            symbol = "SOL",
            direction = SimTradeDirection.LONG,
            remainingQty = 2.0,
            stopLossPrice = 96.5,
            tp1Price = 104.0,
            tp1Qty = 1.2,
            tp2Price = 109.0,
            tp2Qty = 0.8,
            timestampMillis = 1_100L
        )
        assertEquals(3, protectiveAcks.size)
        val recorded = gateway.recordedProtectiveOrdersFor("SOL")
        assertEquals(3, recorded.size)
        assertTrue("Every protective order MUST be reduceOnly=true", recorded.all { it.reduceOnly })
        assertTrue(recorded.any { it.orderType == ExchangeOrderType.STOP_MARKET && it.stopPrice == 96.5 })
        assertTrue(recorded.any { it.orderType == ExchangeOrderType.TAKE_PROFIT_LIMIT && it.price == 104.0 && it.postOnly })
        assertTrue(recorded.any { it.orderType == ExchangeOrderType.TAKE_PROFIT_LIMIT && it.price == 109.0 && it.postOnly })
    }

    @Test
    fun `daily loss kill-switch pauses bot under DAILY_LOSS_LIMIT and blocks auto-resume`() = runTest {
        val repo = InMemoryComplianceRepo()
        val gateway = SimulatedExchangeExecutionGateway()
        val manager = SimBotSessionManager(
            repository = repo,
            trackedCoinsStore = InMemorySimBotTrackedCoinsStore(),
            executionGateway = gateway
        )
        val utcMidnight = 1_700_006_400_000L
        val now = utcMidnight + 3_600_000L // 01:00:00 UTC so closedAtMillis (00:59 UTC) is inside today's UTC window
        // CONSERVATIVE profile has 2.0% daily loss limit -> -$22 on $1,000 equity breaches limit
        repo.saveAccount(
            account(equity = 1_000.0, profile = SimBotRiskProfile.CONSERVATIVE).copy(
                cashAvailableUsd = 978.0,
                realizedPnlUsd = -22.0
            )
        )
        repo.seedClosedTrade(
            SimulatedTrade(
                id = 99L,
                coinId = "bitcoin",
                coinSymbol = "BTC",
                coinName = "Bitcoin",
                coinImageUrl = "",
                profile = SimBotRiskProfile.CONSERVATIVE,
                direction = SimTradeDirection.LONG,
                status = SimTradeStatus.CLOSED,
                setupStyle = SimBotEngine.STYLE_CONSERVATIVE_PULLBACK,
                setupAnchor = "EMA_SUPPORT",
                horizon = "SHORT_TERM",
                entryLow = 99.0,
                entryHigh = 99.2,
                entryTriggerPrice = 99.0,
                avgEntryPrice = 99.0,
                initialStopLossPrice = 96.5,
                currentStopLossPrice = 96.5,
                target1Price = 104.0,
                target2Price = 109.0,
                plannedRiskReward = 2.0,
                riskAllocatedUsd = 20.0,
                initialQuantity = 8.0,
                remainingQuantity = 0.0,
                reservedMarginUsd = 0.0,
                totalFeesUsd = 1.6,
                realizedPnlUsd = -22.0,
                closePrice = 96.45,
                closeReason = SimTradeCloseReason.SL_FULL,
                tp1Hit = false,
                tp1FillPrice = null,
                tp1FilledAtMillis = null,
                createdAtMillis = now - 300_000L,
                enteredAtMillis = now - 250_000L,
                closedAtMillis = now - 60_000L,
                expiresAtMillis = now + 3_600_000L,
                lastObservedPrice = 96.45,
                mfePct = 0.1,
                maePct = -2.5,
                hadAppPause = false,
                entryScore = 50,
                entryVerdict = "BUY",
                entryAgreementPct = 80,
                entryMarketRegime = "TRENDING_UP",
                entryAtrPct = 1.2,
                entryVwapDistancePct = 0.0,
                entrySmartAlerts = emptyList(),
                entryPillars = emptyList(),
                tp1Fraction = 0.65
            )
        )

        manager.onSignalAndPriceUpdate(
            signal(
                coinId = "solana",
                symbol = "SOL",
                score = 55,
                nowMillis = now
            )
        )

        val pausedAccount = repo.getAccount()!!
        assertEquals(SimBotAccountStatus.PAUSED, pausedAccount.status)
        assertEquals(SimBotPauseReason.DAILY_LOSS_LIMIT, pausedAccount.pauseReason)
        assertTrue("No new SOL trade may be armed once kill-switch trips", repo.getActiveTrades().isEmpty())

        // Auto-resume MUST refuse to restart a kill-switched bot
        assertFalse(manager.resumeIfAutoPaused())
        assertEquals(SimBotAccountStatus.PAUSED, repo.getAccount()!!.status)
    }

    @Test
    fun `multiple simultaneous ARMED orders lock dedicated margin immediately and never share free cash`() {
        val cfg = ExchangeExecutionConfig.REALISTIC_CRYPTO_DEFAULT
        var acc = account(equity = 1_000.0, profile = SimBotRiskProfile.ADVANCED)

        // Arm 3 concurrent pending pullback orders (BTC, ETH, SOL) without filling any yet
        val btcSig = signal(coinId = "bitcoin", symbol = "BTC", score = 45, price = 100.0, nowMillis = 1_000L)
        val btcArmed = SimBotEngine.armTrade(acc, btcSig, btcSig.setups.first(), 1_000L, executionConfig = cfg)!!
        val btcTrade = btcArmed.updatedTrade.copy(id = 1L)
        acc = btcArmed.updatedAccount

        assertTrue("BTC ARMED order must immediately lock margin", btcTrade.reservedMarginUsd > 0.0)
        assertTrue("Free cash must drop immediately after arming BTC", acc.cashAvailableUsd < 1_000.0)
        assertEquals(1_000.0, acc.totalRealizedEquityUsd, 0.0001)
        assertEquals(btcTrade.reservedMarginUsd, acc.reservedMarginUsd, 0.0001)

        val cashAfterBtc = acc.cashAvailableUsd
        val ethSig = signal(coinId = "ethereum", symbol = "ETH", score = 45, price = 100.0, nowMillis = 2_000L)
        val ethArmed = SimBotEngine.armTrade(acc, ethSig, ethSig.setups.first(), 2_000L, executionConfig = cfg)!!
        val ethTrade = ethArmed.updatedTrade.copy(id = 2L)
        acc = ethArmed.updatedAccount

        assertEquals(
            "ETH order must receive symmetric slot allocation equal to BTC under equity-anchored sizing",
            btcTrade.reservedMarginUsd,
            ethTrade.reservedMarginUsd,
            0.5
        )
        assertTrue("Free cash must shrink by ETH's locked margin", acc.cashAvailableUsd < cashAfterBtc)
        assertEquals(1_000.0, acc.totalRealizedEquityUsd, 0.0001)
        assertEquals(btcTrade.reservedMarginUsd + ethTrade.reservedMarginUsd, acc.reservedMarginUsd, 0.0001)

        val solSig = signal(coinId = "solana", symbol = "SOL", score = 45, price = 100.0, nowMillis = 3_000L)
        val solArmed = SimBotEngine.armTrade(acc, solSig, solSig.setups.first(), 3_000L, executionConfig = cfg)!!
        val solTrade = solArmed.updatedTrade.copy(id = 3L)
        acc = solArmed.updatedAccount

        assertEquals(
            "SOL order must receive symmetric slot allocation equal to ETH under equity-anchored sizing",
            ethTrade.reservedMarginUsd,
            solTrade.reservedMarginUsd,
            0.5
        )
        assertEquals(
            btcTrade.reservedMarginUsd + ethTrade.reservedMarginUsd + solTrade.reservedMarginUsd,
            acc.reservedMarginUsd,
            0.0001
        )
        assertEquals(1_000.0, acc.cashAvailableUsd + acc.reservedMarginUsd, 0.0001)
        assertTrue("Free cash can never go negative", acc.cashAvailableUsd >= 0.0)

        // Now fill BTC at better price ($98.80) while ETH and SOL remain ARMED:
        // BTC executes its own committed quantity and returns price-improvement surplus to free cash
        val cashBeforeBtcFill = acc.cashAvailableUsd
        val btcFilled = SimBotEngine.onPriceTick(
            account = acc,
            trade = btcTrade,
            currentPrice = 98.80,
            nowMillis = 5_000L,
            signal = btcSig.copy(currentPriceUsd = 98.80, timestampMillis = 5_000L),
            executionConfig = cfg
        )!!
        acc = btcFilled.updatedAccount
        assertEquals(SimTradeStatus.OPEN, btcFilled.updatedTrade.status)
        assertEquals(btcTrade.initialQuantity, btcFilled.updatedTrade.initialQuantity, 0.0001)
        assertTrue(
            "Favorable fill below trigger must return unused locked surplus to free cash",
            acc.cashAvailableUsd > cashBeforeBtcFill
        )
        assertEquals(
            btcFilled.updatedTrade.reservedMarginUsd + ethTrade.reservedMarginUsd + solTrade.reservedMarginUsd,
            acc.reservedMarginUsd,
            0.0001
        )
        assertEquals(
            acc.initialEquityUsd + acc.realizedPnlUsd,
            acc.totalRealizedEquityUsd,
            0.001
        )
    }

    @Test
    fun `cancelling expiring and renewing ARMED orders release locked margin cleanly without double locking`() {
        val cfg = ExchangeExecutionConfig.REALISTIC_CRYPTO_DEFAULT
        var acc = account(equity = 1_000.0, profile = SimBotRiskProfile.ADVANCED)

        // 1. Manual cancel returns 100% of locked collateral
        val btcSig = signal(coinId = "bitcoin", symbol = "BTC", score = 45, price = 100.0, nowMillis = 1_000L)
        val armed1 = SimBotEngine.armTrade(acc, btcSig, btcSig.setups.first(), 1_000L, executionConfig = cfg)!!
        assertTrue(armed1.updatedAccount.reservedMarginUsd > 0.0)
        val cancelled = SimBotEngine.closeTradeManually(
            account = armed1.updatedAccount,
            trade = armed1.updatedTrade,
            exitPrice = 100.0,
            nowMillis = 2_000L
        )!!
        assertEquals(0.0, cancelled.updatedTrade.reservedMarginUsd, 0.0001)
        assertEquals(0.0, cancelled.updatedAccount.reservedMarginUsd, 0.0001)
        assertEquals(1_000.0, cancelled.updatedAccount.cashAvailableUsd, 0.0001)

        // 2. Expiration returns 100% of locked collateral
        val armed2 = SimBotEngine.armTrade(cancelled.updatedAccount, btcSig, btcSig.setups.first(), 10_000L, executionConfig = cfg)!!
        val expired = SimBotEngine.onPriceTick(
            account = armed2.updatedAccount,
            trade = armed2.updatedTrade,
            currentPrice = 100.0,
            nowMillis = armed2.updatedTrade.expiresAtMillis + 1L,
            executionConfig = cfg
        )!!
        assertEquals(SimTradeStatus.EXPIRED, expired.updatedTrade.status)
        assertEquals(0.0, expired.updatedTrade.reservedMarginUsd, 0.0001)
        assertEquals(0.0, expired.updatedAccount.reservedMarginUsd, 0.0001)
        assertEquals(1_000.0, expired.updatedAccount.cashAvailableUsd, 0.0001)

        // 3. Renewal releases old lock BEFORE locking replacement (zero double-lock)
        val armed3 = SimBotEngine.armTrade(expired.updatedAccount, btcSig, btcSig.setups.first(), 20_000L, executionConfig = cfg)!!
        val oldTrade = armed3.updatedTrade.copy(id = 77L)
        val driftedSig = btcSig.copy(
            currentPriceUsd = 101.20,
            timestampMillis = 90_000L,
            setups = listOf(
                SimSetupCandidateInput(
                    style = SimBotEngine.STYLE_CONSERVATIVE_PULLBACK,
                    direction = SimTradeDirection.LONG,
                    status = "READY",
                    entryLow = 100.30,
                    entryHigh = 100.60,
                    entryTriggerPrice = 100.50,
                    stopLossPrice = 98.00,
                    target1Price = 105.50,
                    target2Price = 110.50,
                    riskRewardRatio = 2.0,
                    anchor = "EMA_SUPPORT",
                    isRecommended = true
                )
            )
        )
        val renewal = SimBotEngine.evaluateArmedOrderRenewal(
            account = armed3.updatedAccount,
            existingTrade = oldTrade,
            signal = driftedSig,
            activeTrades = listOf(oldTrade),
            nowMillis = 90_000L,
            executionConfig = cfg
        )!!
        assertEquals(0.0, renewal.cancelTransition.updatedTrade.reservedMarginUsd, 0.0001)
        assertEquals(1_000.0, renewal.cancelTransition.updatedAccount.cashAvailableUsd, 0.0001)
        assertEquals(0.0, renewal.cancelTransition.updatedAccount.reservedMarginUsd, 0.0001)
        assertEquals(
            renewal.armTransition.updatedTrade.reservedMarginUsd,
            renewal.armTransition.updatedAccount.reservedMarginUsd,
            0.0001
        )
        assertEquals(1_000.0, renewal.armTransition.updatedAccount.totalRealizedEquityUsd, 0.0001)
    }

    private class InMemoryComplianceRepo : SimBotRepository {
        val accountFlow = MutableStateFlow<SimBotAccount?>(null)
        val trades = mutableListOf<SimulatedTrade>()
        private val tradesFlow = MutableStateFlow<List<SimulatedTrade>>(emptyList())
        private var nextId = 1L

        fun seedClosedTrade(trade: SimulatedTrade) {
            trades.add(trade)
            tradesFlow.value = trades.toList()
        }

        override fun observeAccount(): Flow<SimBotAccount?> = accountFlow
        override suspend fun getAccount(): SimBotAccount? = accountFlow.value
        override suspend fun saveAccount(account: SimBotAccount) {
            accountFlow.value = account
        }

        override fun observeAllTrades(): Flow<List<SimulatedTrade>> = tradesFlow
        override fun observeTradesByCoin(coinId: String): Flow<List<SimulatedTrade>> =
            tradesFlow.map { list -> list.filter { it.coinId == coinId } }

        override fun observeActiveTrades(): Flow<List<SimulatedTrade>> =
            tradesFlow.map { list -> list.filter { it.status.isActive && !it.isArchivedSession } }

        override suspend fun getActiveTrades(): List<SimulatedTrade> =
            trades.filter { it.status.isActive && !it.isArchivedSession }

        override suspend fun getTradeById(id: Long): SimulatedTrade? = trades.firstOrNull { it.id == id }
        override suspend fun getLastClosedTimestampForCoin(coinId: String): Long? =
            trades.filter { it.coinId == coinId && !it.isArchivedSession && it.status == SimTradeStatus.CLOSED }
                .mapNotNull { it.closedAtMillis }.maxOrNull()

        override suspend fun getLastClosedTradeForCoin(coinId: String): SimulatedTrade? =
            trades.filter { it.coinId == coinId && !it.isArchivedSession && it.status == SimTradeStatus.CLOSED }
                .maxByOrNull { it.closedAtMillis ?: 0L }

        override suspend fun getClosedTradesSince(sinceMillis: Long): List<SimulatedTrade> =
            trades.filter {
                !it.isArchivedSession && it.status == SimTradeStatus.CLOSED && (it.closedAtMillis ?: 0L) >= sinceMillis
            }

        override suspend fun updateTrade(trade: SimulatedTrade) {
            val idx = trades.indexOfFirst { it.id == trade.id }
            if (idx >= 0) trades[idx] = trade
            tradesFlow.value = trades.toList()
        }

        override suspend fun markOpenTradesHadAppPause() = Unit
        override fun observeLedgerEntries(): Flow<List<SimulatedLedgerEntry>> = MutableStateFlow(emptyList())
        override fun observeEventsForTrade(tradeId: Long): Flow<List<SimulatedTradeEvent>> = MutableStateFlow(emptyList())

        override suspend fun commitExecution(
            account: SimBotAccount,
            trade: SimulatedTrade,
            ledgerEntries: List<SimulatedLedgerEntry>,
            events: List<SimulatedTradeEvent>,
            isNewTrade: Boolean
        ): Long {
            accountFlow.value = account
            val id = if (isNewTrade) {
                val assigned = nextId++
                trades.add(trade.copy(id = assigned))
                assigned
            } else {
                val idx = trades.indexOfFirst { it.id == trade.id }
                if (idx >= 0) trades[idx] = trade else trades.add(trade)
                trade.id
            }
            tradesFlow.value = trades.toList()
            return id
        }

        override suspend fun resetSession(
            newAccount: SimBotAccount,
            resetLedgerEntry: SimulatedLedgerEntry,
            keepReportHistory: Boolean
        ) {
            accountFlow.value = newAccount
            trades.clear()
            tradesFlow.value = emptyList()
        }
    }
}
