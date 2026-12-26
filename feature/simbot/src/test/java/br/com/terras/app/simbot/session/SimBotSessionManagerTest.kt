package br.com.terras.app.simbot.session

import br.com.terras.app.simbot.data.SimBotRepository
import br.com.terras.app.simbot.domain.SimBotAccount
import br.com.terras.app.simbot.domain.SimBotAccountStatus
import br.com.terras.app.simbot.domain.SimBotPauseReason
import br.com.terras.app.simbot.domain.SimBotRiskProfile
import br.com.terras.app.simbot.domain.SimConfluenceSignalInput
import br.com.terras.app.simbot.domain.SimPillarSnapshot
import br.com.terras.app.simbot.domain.SimSetupCandidateInput
import br.com.terras.app.simbot.domain.SimTradeCloseReason
import br.com.terras.app.simbot.domain.SimTradeDirection
import br.com.terras.app.simbot.domain.SimTradeStatus
import br.com.terras.app.simbot.domain.SimulatedLedgerEntry
import br.com.terras.app.simbot.domain.SimulatedTrade
import br.com.terras.app.simbot.domain.SimulatedTradeEvent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SimBotSessionManagerTest {

    private class FakeSimBotRepository(initial: SimBotAccount? = null) : SimBotRepository {
        val accountFlow = MutableStateFlow(initial)
        val trades = mutableListOf<SimulatedTrade>()
        private var nextTradeId = 1L
        var markedOpenTradesPausedCount = 0
        var lastKeepReportHistory: Boolean? = null

        override fun observeAccount(): Flow<SimBotAccount?> = accountFlow
        override suspend fun getAccount(): SimBotAccount? = accountFlow.value
        override suspend fun saveAccount(account: SimBotAccount) {
            accountFlow.value = account
        }

        override fun observeAllTrades(): Flow<List<SimulatedTrade>> = flowOf(trades.toList())
        override fun observeTradesByCoin(coinId: String): Flow<List<SimulatedTrade>> =
            flowOf(trades.filter { it.coinId == coinId && it.executionMode == "SIMULATED" })
        override fun observeLiveTradesByCoin(coinId: String): Flow<List<SimulatedTrade>> =
            flowOf(trades.filter { it.coinId == coinId && it.executionMode == "LIVE" })
        override fun observeActiveTrades(): Flow<List<SimulatedTrade>> =
            flowOf(trades.filter { it.status.isActive })
        override suspend fun getActiveTrades(): List<SimulatedTrade> =
            trades.filter { it.status.isActive }
        override suspend fun getTradeById(id: Long): SimulatedTrade? =
            trades.firstOrNull { it.id == id }
        override suspend fun getLastClosedTimestampForCoin(coinId: String): Long? =
            trades.filter { it.coinId == coinId && it.status == SimTradeStatus.CLOSED }
                .maxOfOrNull { it.closedAtMillis ?: 0L }
        override suspend fun updateTrade(trade: SimulatedTrade) {
            val idx = trades.indexOfFirst { it.id == trade.id }
            if (idx >= 0) trades[idx] = trade
        }
        override suspend fun markOpenTradesHadAppPause() {
            markedOpenTradesPausedCount++
        }

        override fun observeLedgerEntries(): Flow<List<SimulatedLedgerEntry>> = flowOf(emptyList())
        override fun observeEventsForTrade(tradeId: Long): Flow<List<SimulatedTradeEvent>> = flowOf(emptyList())
        override suspend fun commitExecution(
            account: SimBotAccount,
            trade: SimulatedTrade,
            ledgerEntries: List<SimulatedLedgerEntry>,
            events: List<SimulatedTradeEvent>,
            isNewTrade: Boolean
        ): Long {
            accountFlow.value = account
            return if (isNewTrade) {
                val id = nextTradeId++
                trades.add(trade.copy(id = id))
                id
            } else {
                val idx = trades.indexOfFirst { it.id == trade.id }
                if (idx >= 0) trades[idx] = trade else trades.add(trade)
                trade.id
            }
        }

        override suspend fun resetSession(
            newAccount: SimBotAccount,
            resetLedgerEntry: SimulatedLedgerEntry,
            keepReportHistory: Boolean
        ) {
            lastKeepReportHistory = keepReportHistory
            accountFlow.value = newAccount
            if (!keepReportHistory) {
                trades.removeAll { it.executionMode == "SIMULATED" }
            }
        }
    }

    @Test
    fun `auto-resumes after app closed or background pause`() = runBlocking {
        val repo = FakeSimBotRepository()
        val manager = SimBotSessionManager(repo)

        manager.activateBot(initialEquityUsd = 1_000.0, profile = SimBotRiskProfile.ADVANCED)
        assertEquals(SimBotAccountStatus.ACTIVE, repo.accountFlow.value?.status)

        manager.pauseBot(SimBotPauseReason.APP_CLOSED)
        assertEquals(SimBotAccountStatus.PAUSED, repo.accountFlow.value?.status)
        assertEquals(SimBotPauseReason.APP_CLOSED, repo.accountFlow.value?.pauseReason)
        assertEquals(1, repo.markedOpenTradesPausedCount)

        val resumed = manager.resumeIfAutoPaused()
        assertTrue(resumed)
        assertEquals(SimBotAccountStatus.ACTIVE, repo.accountFlow.value?.status)
        assertEquals(SimBotPauseReason.NONE, repo.accountFlow.value?.pauseReason)
    }

    @Test
    fun `auto-resumes when paused with NONE reason (unexpected pause)`() = runBlocking {
        val repo = FakeSimBotRepository(
            SimBotAccount(
                initialEquityUsd = 500.0,
                cashAvailableUsd = 500.0,
                profile = SimBotRiskProfile.MODERATE,
                status = SimBotAccountStatus.PAUSED,
                pauseReason = SimBotPauseReason.NONE
            )
        )
        val manager = SimBotSessionManager(repo)

        val resumed = manager.resumeIfAutoPaused()
        assertTrue(resumed)
        assertEquals(SimBotAccountStatus.ACTIVE, repo.accountFlow.value?.status)
    }

    @Test
    fun `does not auto-resume when explicitly stopped by user`() = runBlocking {
        val repo = FakeSimBotRepository()
        val manager = SimBotSessionManager(repo)

        manager.activateBot(initialEquityUsd = 1_000.0, profile = SimBotRiskProfile.MODERATE)
        manager.pauseBot(SimBotPauseReason.USER)
        assertEquals(SimBotAccountStatus.PAUSED, repo.accountFlow.value?.status)
        assertEquals(SimBotPauseReason.USER, repo.accountFlow.value?.pauseReason)

        val resumed = manager.resumeIfAutoPaused()
        assertFalse(resumed)
        assertEquals(SimBotAccountStatus.PAUSED, repo.accountFlow.value?.status)
        assertEquals(SimBotPauseReason.USER, repo.accountFlow.value?.pauseReason)

        // Once user manually resumes, future APP_CLOSED pauses auto-resume again
        manager.activateBot(initialEquityUsd = 1_000.0, profile = SimBotRiskProfile.MODERATE)
        manager.pauseBot(SimBotPauseReason.APP_CLOSED)
        assertTrue(manager.resumeIfAutoPaused())
        assertEquals(SimBotAccountStatus.ACTIVE, repo.accountFlow.value?.status)
    }

    @Test
    fun `M6 enforces 60s cooldown after SIGNAL_INVALIDATED to stop rapid re-arming loops`() = runBlocking {
        val repo = FakeSimBotRepository()
        val manager = SimBotSessionManager(repo)
        manager.activateBot(initialEquityUsd = 1_000.0, profile = SimBotRiskProfile.ADVANCED)

        fun hypeSignal(price: Double, score: Int, ts: Long) = SimConfluenceSignalInput(
            coinId = "hyperliquid",
            coinSymbol = "HYPE",
            coinName = "Hyperliquid",
            coinImageUrl = "",
            currentPriceUsd = price,
            timestampMillis = ts,
            horizon = "SHORT_TERM",
            score = score,
            verdict = "BUY",
            agreementPercent = 75,
            marketRegime = "TRENDING_UP",
            atrPercent = 1.2,
            vwapPrice = 39.8,
            smartAlerts = emptyList(),
            pillars = listOf(SimPillarSnapshot("TECHNICAL", true, score, 30, 30)),
            setups = listOf(
                SimSetupCandidateInput(
                    style = "CONSERVATIVE_PULLBACK",
                    direction = SimTradeDirection.LONG,
                    status = "READY",
                    entryLow = 39.90,
                    entryHigh = 40.10,
                    entryTriggerPrice = 40.00,
                    stopLossPrice = 39.60, // 1.0% SL from trigger
                    target1Price = 40.80,
                    target2Price = 41.40,
                    riskRewardRatio = 2.0,
                    anchor = "VWAP",
                    isRecommended = true
                )
            ),
            hasConflict = false,
            isLoadingInitial = false,
            higherTimeframeTrend = "BULLISH"
        )

        // 1. Arms cleanly as pullback (score 32 < M11 floor 35) when spot = 40.20 (above trigger 40.00)
        manager.onSignalAndPriceUpdate(hypeSignal(price = 40.20, score = 32, ts = 10_000L))
        assertEquals(1, repo.trades.size)
        assertEquals(SimTradeStatus.ARMED, repo.trades.single().status)

        // 2. Price gaps to 39.75 (only 0.38% from SL 39.60 < 0.80% M5 floor) -> cancelled as SIGNAL_INVALIDATED
        //    and MUST NOT immediately re-arm in the same tick or subsequent ticks for 60s
        manager.onSignalAndPriceUpdate(hypeSignal(price = 39.75, score = 32, ts = 11_000L))
        assertEquals(1, repo.trades.size)
        assertEquals(SimTradeStatus.CANCELLED, repo.trades.single().status)
        assertEquals(SimTradeCloseReason.SIGNAL_INVALIDATED, repo.trades.single().closeReason)

        // 3. Even if spot recovers to 40.20 just 10 seconds later (< 60s cooldown), still blocked
        manager.onSignalAndPriceUpdate(hypeSignal(price = 40.20, score = 32, ts = 21_000L))
        assertEquals(1, repo.trades.size)

        // 4. After 60s cooldown expires (11_000 + 60_000 = 71_000), eligible signal can arm again
        manager.onSignalAndPriceUpdate(hypeSignal(price = 40.20, score = 32, ts = 71_500L))
        assertEquals(2, repo.trades.size)
        assertEquals(SimTradeStatus.ARMED, repo.trades.last().status)
    }

    @Test
    fun `M11 executes eligible MARKET_MOMENTUM setup immediately on the same tick`() = runBlocking {
        val repo = FakeSimBotRepository()
        val manager = SimBotSessionManager(repo)
        manager.activateBot(initialEquityUsd = 1_000.0, profile = SimBotRiskProfile.ADVANCED)

        val strongTrendSignal = SimConfluenceSignalInput(
            coinId = "bitcoin",
            coinSymbol = "BTC",
            coinName = "Bitcoin",
            coinImageUrl = "",
            currentPriceUsd = 100.0,
            timestampMillis = 10_000L,
            horizon = "SHORT_TERM",
            score = 44, // M12: >= 42 required for TRENDING_UP MARKET_MOMENTUM on ADVANCED
            verdict = "BUY",
            agreementPercent = 82,
            marketRegime = "TRENDING_UP",
            higherTimeframeTrend = "BULLISH",
            atrPercent = 1.4,
            vwapPrice = 99.6,
            smartAlerts = emptyList(),
            pillars = listOf(SimPillarSnapshot("TECHNICAL", true, 44, 30, 30)),
            setups = listOf(
                SimSetupCandidateInput(
                    style = "CONSERVATIVE_PULLBACK",
                    direction = SimTradeDirection.LONG,
                    status = "READY",
                    entryLow = 99.3,
                    entryHigh = 99.8,
                    entryTriggerPrice = 99.55,
                    stopLossPrice = 98.5,
                    target1Price = 103.0,
                    target2Price = 105.0,
                    riskRewardRatio = 3.29,
                    anchor = "VWAP",
                    isRecommended = true
                )
            ),
            hasConflict = false,
            isLoadingInitial = false
        )

        // Single tick should arm and immediately fill MARKET_MOMENTUM -> OPEN at spot 100.0 + 5 bps friction (100.05)
        manager.onSignalAndPriceUpdate(strongTrendSignal)
        assertEquals(1, repo.trades.size)
        val trade = repo.trades.single()
        assertEquals(SimTradeStatus.OPEN, trade.status)
        assertEquals("MARKET_MOMENTUM", trade.setupStyle)
        assertEquals(100.05, trade.avgEntryPrice, 0.0001)
        assertEquals(10_000L, trade.enteredAtMillis)
    }

    @Test
    fun `observeLiveChartOverlayForCoin exposes LIVE OPEN trade SL TP1 TP2 isolated from SIMULATED`() = runBlocking {
        val repo = FakeSimBotRepository()
        val manager = SimBotSessionManager(repo)

        repo.trades.add(
            SimulatedTrade(
                id = 10L,
                coinId = "solana",
                coinSymbol = "SOL",
                coinName = "Solana",
                coinImageUrl = "",
                profile = SimBotRiskProfile.ADVANCED,
                direction = SimTradeDirection.LONG,
                status = SimTradeStatus.OPEN,
                setupStyle = "CONSERVATIVE_PULLBACK",
                setupAnchor = "ORDER_BOOK_WALL",
                horizon = "SHORT_TERM",
                entryLow = 59.8,
                entryHigh = 60.2,
                entryTriggerPrice = 60.0,
                avgEntryPrice = 60.0,
                initialStopLossPrice = 59.0,
                currentStopLossPrice = 59.0,
                target1Price = 62.0,
                target2Price = 64.0,
                plannedRiskReward = 2.0,
                riskAllocatedUsd = 1.0,
                initialQuantity = 1.0,
                remainingQuantity = 1.0,
                reservedMarginUsd = 60.0,
                totalFeesUsd = 0.0,
                realizedPnlUsd = 0.0,
                closePrice = null,
                closeReason = SimTradeCloseReason.NONE,
                tp1Hit = false,
                tp1FillPrice = null,
                tp1FilledAtMillis = null,
                createdAtMillis = 1_000L,
                enteredAtMillis = 1_100L,
                closedAtMillis = null,
                expiresAtMillis = 5_000L,
                lastObservedPrice = 60.5,
                mfePct = 0.0,
                maePct = 0.0,
                hadAppPause = false,
                entryScore = 45,
                entryVerdict = "BUY",
                entryAgreementPct = 80,
                entryMarketRegime = "TRENDING_UP",
                entryHtfTrend = "BULLISH",
                entryAtrPct = 0.8,
                entryVwapDistancePct = 0.1,
                entrySmartAlerts = emptyList(),
                entryPillars = emptyList(),
                tp1Fraction = 0.5,
                executionMode = "LIVE"
            )
        )

        val simOverlay = manager.observeChartOverlayForCoin("solana").first()
        assertTrue(simOverlay.activeTrades.isEmpty())
        assertTrue(simOverlay.markers.isEmpty())

        val liveOverlay = manager.observeLiveChartOverlayForCoin("solana").first()
        assertEquals(1, liveOverlay.activeTrades.size)
        val liveTrade = liveOverlay.activeTrade!!
        assertEquals(59.0, liveTrade.currentStopLossPrice, 0.0001)
        assertEquals(62.0, liveTrade.target1Price, 0.0001)
        assertEquals(64.0, liveTrade.target2Price, 0.0001)
        assertEquals("LIVE L", liveOverlay.markers.single().label)
    }

    @Test
    fun `resetAccount defaults to clearing simulated history without touching live trades`() = runBlocking {
        val repo = FakeSimBotRepository(
            SimBotAccount(
                initialEquityUsd = 1_000.0,
                cashAvailableUsd = 800.0,
                reservedMarginUsd = 200.0,
                realizedPnlUsd = 50.0,
                profile = SimBotRiskProfile.MODERATE,
                status = SimBotAccountStatus.ACTIVE,
                pauseReason = SimBotPauseReason.NONE
            )
        )
        val manager = SimBotSessionManager(repo)
        val baseTrade = SimulatedTrade(
            id = 1L,
            coinId = "bitcoin",
            coinSymbol = "BTC",
            coinName = "Bitcoin",
            coinImageUrl = "",
            profile = SimBotRiskProfile.MODERATE,
            direction = SimTradeDirection.LONG,
            status = SimTradeStatus.CLOSED,
            setupStyle = "CONSERVATIVE_PULLBACK",
            setupAnchor = "MID_ZONE",
            horizon = "SHORT_TERM",
            entryLow = 99_000.0,
            entryHigh = 100_000.0,
            entryTriggerPrice = 99_500.0,
            avgEntryPrice = 99_500.0,
            initialStopLossPrice = 98_000.0,
            currentStopLossPrice = 98_000.0,
            target1Price = 101_000.0,
            target2Price = 103_000.0,
            plannedRiskReward = 1.5,
            riskAllocatedUsd = 10.0,
            initialQuantity = 0.01,
            remainingQuantity = 0.0,
            reservedMarginUsd = 0.0,
            totalFeesUsd = 0.0,
            realizedPnlUsd = 50.0,
            closePrice = 101_000.0,
            closeReason = SimTradeCloseReason.TP1_TRAILING,
            tp1Hit = true,
            tp1FillPrice = 101_000.0,
            tp1FilledAtMillis = 2_000L,
            createdAtMillis = 1_000L,
            enteredAtMillis = 1_100L,
            closedAtMillis = 3_000L,
            expiresAtMillis = 5_000L,
            lastObservedPrice = 101_000.0,
            mfePct = 1.5,
            maePct = -0.2,
            hadAppPause = false,
            entryScore = 45,
            entryVerdict = "BUY",
            entryAgreementPct = 80,
            entryMarketRegime = "TRENDING_UP",
            entryHtfTrend = "BULLISH",
            entryAtrPct = 0.8,
            entryVwapDistancePct = 0.1,
            entrySmartAlerts = emptyList(),
            entryPillars = emptyList(),
            tp1Fraction = 0.5,
            executionMode = "SIMULATED"
        )
        repo.trades.add(baseTrade)
        repo.trades.add(baseTrade.copy(id = 2L, executionMode = "LIVE", status = SimTradeStatus.OPEN, remainingQuantity = 0.01))

        manager.resetAccount(
            newInitialEquityUsd = 2_500.0,
            newProfile = SimBotRiskProfile.ADVANCED
        )

        assertEquals(false, repo.lastKeepReportHistory)
        assertEquals(2_500.0, repo.accountFlow.value?.initialEquityUsd ?: 0.0, 0.0001)
        assertEquals(2_500.0, repo.accountFlow.value?.cashAvailableUsd ?: 0.0, 0.0001)
        assertEquals(0.0, repo.accountFlow.value?.realizedPnlUsd ?: -1.0, 0.0001)
        assertEquals(SimBotRiskProfile.ADVANCED, repo.accountFlow.value?.profile)
        assertEquals(SimBotAccountStatus.PAUSED, repo.accountFlow.value?.status)
        assertEquals(1, repo.trades.size)
        assertEquals("LIVE", repo.trades.single().executionMode)
    }
}

