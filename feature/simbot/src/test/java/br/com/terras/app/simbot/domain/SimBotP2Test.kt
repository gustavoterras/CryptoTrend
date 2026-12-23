package br.com.terras.app.simbot.domain

import br.com.terras.app.simbot.data.SimBotRepository
import br.com.terras.app.simbot.session.SimBotSessionManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SimBotP2Test {

    private class P2TestRepo(initialAccount: SimBotAccount) : SimBotRepository {
        val accountFlow = MutableStateFlow<SimBotAccount?>(initialAccount)
        val trades = mutableListOf<SimulatedTrade>()
        val tradesFlow = MutableStateFlow<List<SimulatedTrade>>(emptyList())
        val cooldowns = mutableMapOf<String, Long>()
        private var nextId = 100L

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

    private class SnapshotGateway(
        var snapshotToReturn: ExchangeAccountSnapshot? = null
    ) : ExchangeExecutionGateway {
        private val delegate = SimulatedExchangeExecutionGateway()
        override val gatewayId: String = "snapshot_test_gw"
        override val executionConfig: ExchangeExecutionConfig = ExchangeExecutionConfig.REALISTIC_CRYPTO_DEFAULT
        override fun generateClientOrderId(coinSymbol: String, action: String, timestampMillis: Long): String =
            delegate.generateClientOrderId(coinSymbol, action, timestampMillis)

        override fun resolveSymbolFilters(
            coinSymbol: String,
            referencePrice: Double,
            availableEquityUsd: Double
        ): ExchangeSymbolFilters = delegate.resolveSymbolFilters(coinSymbol, referencePrice, availableEquityUsd)

        override suspend fun submitOrder(request: ExchangeOrderRequest): ExchangeOrderAck =
            delegate.submitOrder(request)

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
        ): List<ExchangeOrderAck> = delegate.syncProtectiveOrders(
            coinId, symbol, direction, remainingQty, stopLossPrice, tp1Price, tp1Qty, tp2Price, tp2Qty, timestampMillis
        )

        override suspend fun fetchAccountSnapshot(): ExchangeAccountSnapshot? = snapshotToReturn
    }

    private fun activeAccount(profile: SimBotRiskProfile = SimBotRiskProfile.CONSERVATIVE) = SimBotAccount(
        initialEquityUsd = 10_000.0,
        cashAvailableUsd = 10_000.0,
        reservedMarginUsd = 0.0,
        realizedPnlUsd = 0.0,
        profile = profile,
        status = SimBotAccountStatus.ACTIVE,
        updatedAtMillis = 1_000L
    )

    private fun openLongTrade(
        id: Long,
        coinId: String,
        symbol: String,
        entry: Double,
        sl: Double,
        tp1: Double,
        tp2: Double
    ) = SimulatedTrade(
        id = id,
        coinId = coinId,
        coinSymbol = symbol,
        coinName = symbol,
        coinImageUrl = "",
        profile = SimBotRiskProfile.CONSERVATIVE,
        direction = SimTradeDirection.LONG,
        status = SimTradeStatus.OPEN,
        setupStyle = "CONSERVATIVE_PULLBACK",
        setupAnchor = "VWAP",
        horizon = "SHORT_TERM",
        entryLow = entry * 0.999,
        entryHigh = entry * 1.001,
        entryTriggerPrice = entry,
        avgEntryPrice = entry,
        initialStopLossPrice = sl,
        currentStopLossPrice = sl,
        target1Price = tp1,
        target2Price = tp2,
        plannedRiskReward = 2.0,
        riskAllocatedUsd = 50.0,
        initialQuantity = 25.0,
        remainingQuantity = 25.0,
        reservedMarginUsd = 2_500.0,
        totalFeesUsd = 2.5,
        realizedPnlUsd = -2.5,
        closePrice = null,
        closeReason = SimTradeCloseReason.NONE,
        tp1Hit = false,
        tp1FillPrice = null,
        tp1FilledAtMillis = null,
        createdAtMillis = 1_000L,
        enteredAtMillis = 2_000L,
        closedAtMillis = null,
        expiresAtMillis = 999_999_999L,
        lastObservedPrice = entry,
        mfePct = 0.0,
        maePct = 0.0,
        hadAppPause = false,
        entryScore = 65,
        entryVerdict = "BUY",
        entryAgreementPct = 80,
        entryMarketRegime = "TRENDING_UP",
        entryAtrPct = 1.5,
        entryVwapDistancePct = 0.1,
        entrySmartAlerts = emptyList(),
        entryPillars = emptyList(),
        tp1Fraction = 0.65
    )

    private fun readyLongSignal(
        coinId: String,
        symbol: String,
        price: Double,
        score: Int,
        timestampMillis: Long = 10_000L
    ) = SimConfluenceSignalInput(
        coinId = coinId,
        coinSymbol = symbol,
        coinName = symbol,
        coinImageUrl = "",
        currentPriceUsd = price,
        score = score,
        verdict = "BUY",
        agreementPercent = 85,
        hasConflict = false,
        marketRegime = "TRENDING_UP",
        horizon = "SHORT_TERM",
        atrPercent = 1.5,
        vwapPrice = price,
        smartAlerts = emptyList(),
        pillars = listOf(SimPillarSnapshot("TECHNICAL", true, score, 40, 40)),
        setups = listOf(
            SimSetupCandidateInput(
                style = "CONSERVATIVE_PULLBACK",
                direction = SimTradeDirection.LONG,
                status = "READY",
                entryLow = price * 0.994,
                entryHigh = price * 0.998,
                entryTriggerPrice = price * 0.996,
                stopLossPrice = price * 0.976,
                target1Price = price * 1.032,
                target2Price = price * 1.060,
                riskRewardRatio = 2.0,
                anchor = "VWAP",
                isRecommended = true
            )
        ),
        timestampMillis = timestampMillis,
        higherTimeframeTrend = "BULLISH",
        isLoadingInitial = false
    )

    @Test
    fun `computeStopLimitPrice applies ratio and tick rounding for LONG and SHORT`() {
        val filters = ExchangeSymbolFilters("BTC", tickSize = 0.01, stepSize = 0.00001, minQty = 0.00001, minNotionalUsd = 10.0)
        val longLimit = ExchangeExecutionMath.computeStopLimitPrice(
            stopPrice = 100.0,
            direction = SimTradeDirection.LONG,
            limitRatio = 0.995,
            filters = filters
        )
        assertEquals(99.50, longLimit, 0.001)

        val shortLimit = ExchangeExecutionMath.computeStopLimitPrice(
            stopPrice = 100.0,
            direction = SimTradeDirection.SHORT,
            limitRatio = 0.995,
            filters = filters
        )
        assertTrue("Expected SHORT stop-limit above stopPrice (got $shortLimit)", shortLimit > 100.50)
    }

    @Test
    fun `order lifecycle state machine enforces valid transitions`() {
        assertTrue(ExchangeOrderLifecycleState.PENDING_SUBMIT.canTransitionTo(ExchangeOrderLifecycleState.SUBMITTED))
        assertTrue(ExchangeOrderLifecycleState.SUBMITTED.canTransitionTo(ExchangeOrderLifecycleState.OPEN))
        assertTrue(ExchangeOrderLifecycleState.OPEN.canTransitionTo(ExchangeOrderLifecycleState.FILLED))
        assertFalse(ExchangeOrderLifecycleState.PENDING_SUBMIT.canTransitionTo(ExchangeOrderLifecycleState.FILLED))
        assertFalse(ExchangeOrderLifecycleState.FILLED.canTransitionTo(ExchangeOrderLifecycleState.OPEN))
        assertFalse(ExchangeOrderLifecycleState.REJECTED.canTransitionTo(ExchangeOrderLifecycleState.SUBMITTED))
    }

    @Test
    fun `processGlobalBatch executes exits before entries freeing same-direction slot in same cycle`() = runBlocking {
        // CONSERVATIVE allows maxSameDirectionCoins = 1. BTC is already OPEN LONG.
        // In the same batch: BTC hits TP2 (closes), ETH has a valid READY LONG.
        // Because Phase 1 closes BTC before Phase 2 evaluates entries, ETH must be armed in this same batch.
        val account = activeAccount(SimBotRiskProfile.CONSERVATIVE).copy(
            cashAvailableUsd = 7_500.0,
            reservedMarginUsd = 2_500.0
        )
        val repo = P2TestRepo(account)
        val btcOpen = openLongTrade(
            id = 1L,
            coinId = "bitcoin",
            symbol = "BTC",
            entry = 100.0,
            sl = 98.0,
            tp1 = 102.0,
            tp2 = 105.0
        )
        repo.trades.add(btcOpen)
        repo.tradesFlow.value = repo.trades.toList()

        val manager = SimBotSessionManager(repository = repo, executionGateway = SnapshotGateway())
        // Pass ETH FIRST in the list to prove ordering is exits-before-entries regardless of input order
        manager.processGlobalBatch(
            listOf(
                readyLongSignal(coinId = "ethereum", symbol = "ETH", price = 200.0, score = 70, timestampMillis = 20_000L),
                readyLongSignal(coinId = "bitcoin", symbol = "BTC", price = 106.0, score = 30, timestampMillis = 20_000L)
            )
        )

        val closedBtc = repo.trades.first { it.coinId == "bitcoin" }
        assertEquals(SimTradeStatus.CLOSED, closedBtc.status)
        val armedEth = repo.trades.firstOrNull { it.coinId == "ethereum" }
        assertTrue("Expected ETH to be armed after BTC exited in the same batch", armedEth != null && armedEth.status == SimTradeStatus.ARMED)
    }

    @Test
    fun `processGlobalBatch prioritizes higher conviction score when competing for limited slot`() = runBlocking {
        // CONSERVATIVE allows maxSameDirectionCoins = 1. Both SOL (score 52) and ETH (score 82) compete.
        val repo = P2TestRepo(activeAccount(SimBotRiskProfile.CONSERVATIVE))
        val manager = SimBotSessionManager(repository = repo, executionGateway = SnapshotGateway())
        manager.processGlobalBatch(
            listOf(
                readyLongSignal(coinId = "solana", symbol = "SOL", price = 150.0, score = 52, timestampMillis = 20_000L),
                readyLongSignal(coinId = "ethereum", symbol = "ETH", price = 200.0, score = 82, timestampMillis = 20_000L)
            )
        )

        assertEquals(1, repo.trades.size)
        assertEquals("ethereum", repo.trades.single().coinId)
    }

    @Test
    fun `reconcileWithExchangeSnapshot pauses bot on cash or position mismatch and passes when synced`() = runBlocking {
        val repo = P2TestRepo(activeAccount())
        val gw = SnapshotGateway(snapshotToReturn = null)
        val manager = SimBotSessionManager(repository = repo, executionGateway = gw)

        // Null snapshot (local simulator) is always a healthy no-op
        assertTrue(manager.reconcileWithExchangeSnapshot())
        assertEquals(SimBotAccountStatus.ACTIVE, repo.accountFlow.value?.status)

        // Matching snapshot passes
        gw.snapshotToReturn = ExchangeAccountSnapshot(
            availableCashUsd = 10_020.0, // 0.2% drift <= 1%
            reservedMarginUsd = 0.0,
            openPositions = emptyList(),
            syncedAtMillis = 5_000L
        )
        assertTrue(manager.reconcileWithExchangeSnapshot())
        assertEquals(SimBotAccountStatus.ACTIVE, repo.accountFlow.value?.status)

        // Position mismatch pauses safely with INTERRUPTED
        gw.snapshotToReturn = ExchangeAccountSnapshot(
            availableCashUsd = 10_000.0,
            reservedMarginUsd = 0.0,
            openPositions = listOf(
                ExchangePositionSnapshot("BTC", SimTradeDirection.LONG, 1.0, 100.0, 0.0)
            ),
            syncedAtMillis = 6_000L
        )
        assertFalse(manager.reconcileWithExchangeSnapshot())
        assertEquals(SimBotAccountStatus.PAUSED, repo.accountFlow.value?.status)
        assertEquals(SimBotPauseReason.INTERRUPTED, repo.accountFlow.value?.pauseReason)

        // Reactivate and verify cash mismatch > 1% also pauses
        repo.saveAccount(activeAccount())
        gw.snapshotToReturn = ExchangeAccountSnapshot(
            availableCashUsd = 9_500.0, // 5% drift > 1%
            reservedMarginUsd = 0.0,
            openPositions = emptyList(),
            syncedAtMillis = 7_000L
        )
        assertFalse(manager.reconcileWithExchangeSnapshot())
        assertEquals(SimBotAccountStatus.PAUSED, repo.accountFlow.value?.status)
        assertEquals(SimBotPauseReason.INTERRUPTED, repo.accountFlow.value?.pauseReason)
    }
}
