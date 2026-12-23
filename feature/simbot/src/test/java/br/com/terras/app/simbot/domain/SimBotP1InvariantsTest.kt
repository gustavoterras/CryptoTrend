package br.com.terras.app.simbot.domain

import br.com.terras.app.simbot.data.SimBotRepository
import br.com.terras.app.simbot.session.SimBotSessionManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SimBotP1InvariantsTest {

    private class AckTestRepo(initialAccount: SimBotAccount) : SimBotRepository {
        val accountFlow = MutableStateFlow<SimBotAccount?>(initialAccount)
        val trades = mutableListOf<SimulatedTrade>()
        val tradesFlow = MutableStateFlow<List<SimulatedTrade>>(emptyList())
        val cooldowns = mutableMapOf<String, Long>()
        private var nextId = 1L

        override fun observeAccount(): Flow<SimBotAccount?> = accountFlow
        override suspend fun getAccount(): SimBotAccount? = accountFlow.value
        override suspend fun saveAccount(account: SimBotAccount) {
            accountFlow.value = account
        }

        override fun observeAllTrades(): Flow<List<SimulatedTrade>> = tradesFlow
        override fun observeTradesByCoin(coinId: String): Flow<List<SimulatedTrade>> =
            tradesFlow.map { list -> list.filter { it.coinId == coinId } }

        override fun observeActiveTrades(): Flow<List<SimulatedTrade>> =
            tradesFlow.map { list -> list.filter { !it.isArchivedSession && it.status.isActive } }

        override suspend fun getActiveTrades(): List<SimulatedTrade> =
            trades.filter { !it.isArchivedSession && it.status.isActive }

        override suspend fun getTradeById(id: Long): SimulatedTrade? = trades.firstOrNull { it.id == id }
        override suspend fun getLastClosedTimestampForCoin(coinId: String): Long? =
            trades.filter { it.coinId == coinId && it.status == SimTradeStatus.CLOSED }.maxOfOrNull { it.closedAtMillis ?: 0L }

        override suspend fun getLastClosedTradeForCoin(coinId: String): SimulatedTrade? =
            trades.filter { it.coinId == coinId && it.status == SimTradeStatus.CLOSED }.maxByOrNull { it.closedAtMillis ?: 0L }

        override suspend fun getClosedTradesSince(sinceMillis: Long): List<SimulatedTrade> =
            trades.filter { it.status == SimTradeStatus.CLOSED && (it.closedAtMillis ?: 0L) >= sinceMillis }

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
                val created = trade.copy(id = nextId++)
                trades.add(created)
                created.id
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

        override suspend fun getActiveCoinCooldownUntil(coinId: String, nowMillis: Long): Long? =
            cooldowns[coinId]?.takeIf { it > nowMillis }

        override suspend fun saveCoinCooldown(coinId: String, cooldownUntilMillis: Long, reason: String) {
            cooldowns[coinId] = cooldownUntilMillis
        }

        override suspend fun pruneExpiredCoinCooldowns(nowMillis: Long) {
            cooldowns.entries.removeAll { it.value <= nowMillis }
        }

        override suspend fun clearAllCoinCooldowns() {
            cooldowns.clear()
        }
    }

    private class RejectingGateway(
        private val rejectEntry: Boolean = false,
        private val rejectStop: Boolean = false
    ) : ExchangeExecutionGateway {
        private val delegate = SimulatedExchangeExecutionGateway()
        var panicOrderSubmitted = false
        override val gatewayId: String = "rejecting_test_gw"
        override val executionConfig: ExchangeExecutionConfig = ExchangeExecutionConfig.REALISTIC_CRYPTO_DEFAULT
        override fun generateClientOrderId(coinSymbol: String, action: String, timestampMillis: Long): String =
            delegate.generateClientOrderId(coinSymbol, action, timestampMillis)

        override fun resolveSymbolFilters(
            coinSymbol: String,
            referencePrice: Double,
            availableEquityUsd: Double
        ): ExchangeSymbolFilters = delegate.resolveSymbolFilters(coinSymbol, referencePrice, availableEquityUsd)

        override suspend fun submitOrder(request: ExchangeOrderRequest): ExchangeOrderAck {
            if (request.clientOrderId.contains("_PANIC_")) {
                panicOrderSubmitted = true
            }
            if (rejectEntry && request.clientOrderId.contains("_ENTRY_")) {
                return ExchangeOrderAck(
                    clientOrderId = request.clientOrderId,
                    exchangeOrderId = "REJ_ENTRY_1",
                    status = ExchangeOrderStatus.REJECTED,
                    rejectReason = "INSUFFICIENT_MARGIN"
                )
            }
            return delegate.submitOrder(request)
        }

        override suspend fun cancelOrder(symbol: String, clientOrderId: String): Boolean =
            delegate.cancelOrder(symbol, clientOrderId)

        override suspend fun syncProtectiveOrders(
            coinId: String,
            symbol: String,
            direction: SimTradeDirection,
            remainingQty: Double,
            stopLossPrice: Double,
            tp1Price: Double?,
            tp1Qty: Double,
            tp2Price: Double,
            tp2Qty: Double,
            timestampMillis: Long
        ): List<ExchangeOrderAck> {
            val acks = delegate.syncProtectiveOrders(
                coinId, symbol, direction, remainingQty, stopLossPrice, tp1Price, tp1Qty, tp2Price, tp2Qty, timestampMillis
            )
            return if (rejectStop && remainingQty > 0.0) {
                acks.map { ack ->
                    if (ack.clientOrderId.contains("_SL_")) {
                        ack.copy(status = ExchangeOrderStatus.REJECTED, rejectReason = "STOP_REJECTED")
                    } else {
                        ack
                    }
                }
            } else {
                acks
            }
        }

        override suspend fun fetchAccountSnapshot(): ExchangeAccountSnapshot? = null
    }

    private fun activeAccount(profile: SimBotRiskProfile = SimBotRiskProfile.MODERATE) = SimBotAccount(
        initialEquityUsd = 10_000.0,
        cashAvailableUsd = 10_000.0,
        reservedMarginUsd = 0.0,
        realizedPnlUsd = 0.0,
        profile = profile,
        status = SimBotAccountStatus.ACTIVE,
        updatedAtMillis = 1_000L
    )

    private fun readyLongSignal(
        coinId: String = "bitcoin",
        symbol: String = "BTC",
        price: Double = 100.0,
        score: Int = 55,
        htf: String = "BULLISH",
        regime: String = "TRENDING_UP",
        entryTrigger: Double = 99.5,
        stop: Double = 98.0,
        tp1: Double = 103.5,
        tp2: Double = 106.0,
        now: Long = 10_000L
    ) = SimConfluenceSignalInput(
        coinId = coinId,
        coinSymbol = symbol,
        coinName = symbol,
        coinImageUrl = "",
        currentPriceUsd = price,
        score = score,
        verdict = "BUY",
        agreementPercent = 80,
        hasConflict = false,
        marketRegime = regime,
        horizon = "SHORT_TERM",
        atrPercent = 1.5,
        vwapPrice = price,
        smartAlerts = emptyList(),
        pillars = emptyList(),
        setups = listOf(
            SimSetupCandidateInput(
                style = "CONSERVATIVE_PULLBACK",
                direction = SimTradeDirection.LONG,
                status = "READY",
                entryLow = entryTrigger - 0.3,
                entryHigh = entryTrigger + 0.1,
                entryTriggerPrice = entryTrigger,
                stopLossPrice = stop,
                target1Price = tp1,
                target2Price = tp2,
                riskRewardRatio = 2.0,
                anchor = "VWAP",
                isRecommended = true
            )
        ),
        timestampMillis = now,
        higherTimeframeTrend = htf,
        isLoadingInitial = false
    )

    @Test
    fun `rejected entry ACK cancels trade releases margin and persists cooldown`() = runBlocking {
        val repo = AckTestRepo(activeAccount())
        val gw = RejectingGateway(rejectEntry = true)
        val manager = SimBotSessionManager(repository = repo, executionGateway = gw)

        manager.onSignalAndPriceUpdate(readyLongSignal(now = 10_000L))

        val cancelled = repo.trades.single()
        assertEquals(SimTradeStatus.CANCELLED, cancelled.status)
        assertEquals(SimTradeCloseReason.SIGNAL_INVALIDATED, cancelled.closeReason)
        assertEquals("REJ_ENTRY_1", cancelled.exchangeOrderId)
        assertEquals(10_000.0, repo.accountFlow.value!!.cashAvailableUsd, 0.01)
        assertEquals(0.0, repo.accountFlow.value!!.reservedMarginUsd, 0.01)
        assertNotNull(repo.cooldowns["bitcoin"])
    }

    @Test
    fun `rejected protective stop ACK triggers emergency close`() = runBlocking {
        val repo = AckTestRepo(activeAccount())
        val gw = RejectingGateway(rejectStop = true)
        val manager = SimBotSessionManager(repository = repo, executionGateway = gw)

        // Arm limit order at 99.5, then drop price to 99.2 to fill -> SL sync rejects -> emergency close fires!
        manager.onSignalAndPriceUpdate(readyLongSignal(price = 100.0, entryTrigger = 99.5, stop = 98.0, tp1 = 103.5, now = 10_000L))
        assertEquals(SimTradeStatus.ARMED, repo.trades.single().status)

        manager.onSignalAndPriceUpdate(readyLongSignal(price = 99.2, entryTrigger = 99.5, stop = 98.0, tp1 = 103.5, now = 12_000L))
        assertTrue(gw.panicOrderSubmitted)
        val closed = repo.trades.single()
        assertEquals(SimTradeStatus.CLOSED, closed.status)
        assertEquals(SimTradeCloseReason.EMERGENCY_CLOSE, closed.closeReason)
    }

    @Test
    fun `HTF UNKNOWN blocks CONSERVATIVE warm-up entries and SQUEEZE_BREAKOUT caps extension`() {
        val unknownSig = readyLongSignal(htf = "UNKNOWN", score = 65)
        val conEval = SimBotEngine.evaluateSetupWithReason(unknownSig, SimBotRiskProfile.CONSERVATIVE, emptyList(), null, 10_000L)
        assertEquals(SimSetupSkipReason.CONFLICT_DETECTED, conEval.skipReason)

        // SQUEEZE_BREAKOUT promotes clean pullback (0.90% ext, 0.86% base stop, 1.75% spot stop <= 1.80%)
        // and falls back to CONSERVATIVE_PULLBACK when overextended (1.60% ext, 2.60% spot stop)
        val withinCap = readyLongSignal(
            regime = "SQUEEZE_BREAKOUT",
            price = 100.0,
            entryTrigger = 99.1,
            stop = 98.25,
            tp1 = 103.5,
            tp2 = 106.0,
            score = 50
        )
        val beyondCap = readyLongSignal(
            regime = "SQUEEZE_BREAKOUT",
            price = 100.0,
            entryTrigger = 98.4,
            stop = 97.4,
            tp1 = 103.5,
            tp2 = 106.0,
            score = 50
        )
        val pickedWithin = SimBotEngine.selectEligibleSetup(withinCap, SimBotRiskProfile.MODERATE, emptyList(), null, 10_000L)
        val pickedBeyond = SimBotEngine.selectEligibleSetup(beyondCap, SimBotRiskProfile.MODERATE, emptyList(), null, 10_000L)
        assertEquals(SimBotEngine.STYLE_MARKET_MOMENTUM, pickedWithin?.style)
        assertEquals(SimBotEngine.STYLE_CONSERVATIVE_PULLBACK, pickedBeyond?.style)
    }

    @Test
    fun `stale ARMED order is preempted by superior READY setup when maxSameDirectionCoins is full`() {
        val now = 20L * 60_000L
        val acct = activeAccount(SimBotRiskProfile.CONSERVATIVE) // maxSameDirectionCoins = 1
        val btcSignal = readyLongSignal(coinId = "bitcoin", symbol = "BTC", score = 46, now = 1_000L)
        val btcSetup = SimBotEngine.selectEligibleSetup(btcSignal, acct.profile, emptyList(), null, 1_000L)!!
        val btcArmed = SimBotEngine.armTrade(acct, btcSignal, btcSetup, 1_000L)!!.updatedTrade.copy(id = 1L)

        // Score 65 >= 46 + 12 and age 20m >= 10m -> preempts BTC
        val ethSuperior = readyLongSignal(coinId = "ethereum", symbol = "ETH", score = 65, now = now)
        val preempt = SimBotEngine.findPreemptableArmedTrade(ethSuperior, acct.profile, listOf(btcArmed), now)
        assertNotNull(preempt)
        assertEquals("bitcoin", preempt!!.coinId)

        // Score 52 < 46 + 12 -> does NOT preempt
        val ethWeak = readyLongSignal(coinId = "ethereum", symbol = "ETH", score = 52, now = now)
        assertNull(SimBotEngine.findPreemptableArmedTrade(ethWeak, acct.profile, listOf(btcArmed), now))
    }

    @Test
    fun `PRE_TP1_PROFIT_LOCK separates locked profit stops from flat DEFENSIVE_BE and TIME_STOP exits stagnant trades`() {
        val acct = activeAccount(SimBotRiskProfile.ADVANCED) // timeStopTighten=3h, timeStopExit=6h
        val sig = readyLongSignal(price = 100.0, entryTrigger = 100.0, stop = 98.0, tp1 = 104.0, tp2 = 108.0)
        val armed = SimBotEngine.armTrade(acct, sig, sig.setups.first(), 1_000L)!!.updatedTrade.copy(id = 1L)
        val opened = armed.copy(
            status = SimTradeStatus.OPEN,
            enteredAtMillis = 1_000L,
            avgEntryPrice = 100.0,
            currentStopLossPrice = 101.2 // Strictly past break-even
        )
        val profitLockExit = SimBotEngine.onPriceTick(acct, opened, 101.1, 10_000L, executionConfig = ExchangeExecutionConfig.REALISTIC_CRYPTO_DEFAULT)!!
        assertEquals(SimTradeCloseReason.PRE_TP1_PROFIT_LOCK, profitLockExit.updatedTrade.closeReason)

        // Stagnant trade past 6h with MFE < 0.60% closes via TIME_STOP
        val stagnant = armed.copy(
            status = SimTradeStatus.OPEN,
            enteredAtMillis = 1_000L,
            avgEntryPrice = 100.0,
            currentStopLossPrice = 98.0,
            mfePct = 0.25
        )
        val timeStopped = SimBotEngine.onPriceTick(acct, stagnant, 100.1, 1_000L + 6L * 3_600_000L + 1_000L)!!
        assertEquals(SimTradeCloseReason.TIME_STOP, timeStopped.updatedTrade.closeReason)

        // Same age, but trade already hit TP1 -> TIME_STOP must NOT trigger
        val postTp1 = stagnant.copy(status = SimTradeStatus.PARTIAL_TP1, tp1Hit = true, currentStopLossPrice = 100.5)
        val notStopped = SimBotEngine.onPriceTick(acct, postTp1, 100.6, 1_000L + 6L * 3_600_000L + 1_000L)
        assertTrue(notStopped == null || notStopped.updatedTrade.closeReason != SimTradeCloseReason.TIME_STOP)
    }

    @Test
    fun `replay harness enforces conservative SL-first ordering and blocks same-candle reentry`() {
        val bar1Signal = readyLongSignal(price = 100.0, entryTrigger = 100.0, stop = 98.0, tp1 = 104.0, tp2 = 108.0, now = 1_000L)
        val bar2Signal = readyLongSignal(price = 101.0, entryTrigger = 100.0, stop = 98.0, tp1 = 104.0, tp2 = 108.0, now = 901_000L)
        val bars = listOf(
            // Bar 1: arms trade at 100.0
            SimReplayBar(1_000L, "bitcoin", "BTC", 100.0, 100.2, 99.8, 100.0, bar1Signal),
            // Bar 2: fills trade at 100.0 (low=99.8) then spikes to 105 (high=105)
            SimReplayBar(901_000L, "bitcoin", "BTC", 100.0, 100.2, 99.9, 100.1, bar2Signal),
            // Bar 3: spans BOTH SL (97.5) and TP1 (105.0) -> conservative SL-first MUST close as SL_FULL,
            // and same-candle reentry MUST be blocked even though bar3 has a valid READY signal.
            SimReplayBar(1_801_000L, "bitcoin", "BTC", 100.1, 105.0, 97.5, 101.0, bar2Signal.copy(timestampMillis = 1_801_000L))
        )

        val result = SimBotReplayHarness.replay(activeAccount(), bars)
        assertEquals(1, result.closedTrades.size)
        assertEquals(SimTradeCloseReason.SL_FULL, result.closedTrades.single().closeReason)
        assertEquals(1, result.blockedSameCandleReentries)
        assertTrue(result.activeTrades.isEmpty())
    }
}
