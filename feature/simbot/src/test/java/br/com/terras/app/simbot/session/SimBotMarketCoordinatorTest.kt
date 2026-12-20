package br.com.terras.app.simbot.session

import br.com.terras.app.market.analysis.ConfluencePillarReason
import br.com.terras.app.market.analysis.ConfluencePillarResult
import br.com.terras.app.market.analysis.ConfluencePillarType
import br.com.terras.app.market.analysis.ConfluenceSessionSnapshot
import br.com.terras.app.market.analysis.EntrySetupAnchor
import br.com.terras.app.market.analysis.EntrySetupDirection
import br.com.terras.app.market.analysis.EntrySetupStatus
import br.com.terras.app.market.analysis.EntrySetupStyle
import br.com.terras.app.market.analysis.MarketRegime
import br.com.terras.app.market.analysis.TradingConfluenceResult
import br.com.terras.app.market.analysis.TradingEntryPlan
import br.com.terras.app.market.analysis.TradingEntrySetup
import br.com.terras.app.market.analysis.TradingHorizon
import br.com.terras.app.market.analysis.TradingVerdict
import br.com.terras.app.market.hub.MarketStreamHub
import br.com.terras.app.market.model.MarketCandlePoint
import br.com.terras.app.market.model.MarketCoinMetadata
import br.com.terras.app.market.model.MarketCoinStreamState
import br.com.terras.app.market.model.MarketCoinTarget
import br.com.terras.app.simbot.data.SimBotRepository
import br.com.terras.app.simbot.domain.SimBotAccount
import br.com.terras.app.simbot.domain.SimBotAccountStatus
import br.com.terras.app.simbot.domain.SimBotPauseReason
import br.com.terras.app.simbot.domain.SimBotRiskProfile
import br.com.terras.app.simbot.domain.SimTradeCloseReason
import br.com.terras.app.simbot.domain.SimTradeDirection
import br.com.terras.app.simbot.domain.SimTradeStatus
import br.com.terras.app.simbot.domain.SimulatedLedgerEntry
import br.com.terras.app.simbot.domain.SimulatedTrade
import br.com.terras.app.simbot.domain.SimulatedTradeEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.ConcurrentHashMap

class SimBotMarketCoordinatorTest {

    private class FakeSimBotRepository(initial: SimBotAccount? = null) : SimBotRepository {
        val accountFlow = MutableStateFlow(initial)
        val tradesFlow = MutableStateFlow<List<SimulatedTrade>>(emptyList())
        private var nextTradeId = 1L

        override fun observeAccount(): Flow<SimBotAccount?> = accountFlow
        override suspend fun getAccount(): SimBotAccount? = accountFlow.value
        override suspend fun saveAccount(account: SimBotAccount) {
            accountFlow.value = account
        }

        override fun observeAllTrades(): Flow<List<SimulatedTrade>> = tradesFlow
        override fun observeTradesByCoin(coinId: String): Flow<List<SimulatedTrade>> = flowOf(
            tradesFlow.value.filter { it.coinId == coinId }
        )

        override fun observeActiveTrades(): Flow<List<SimulatedTrade>> =
            tradesFlow.map { list -> list.filter { it.status.isActive } }

        override suspend fun getActiveTrades(): List<SimulatedTrade> =
            tradesFlow.value.filter { it.status.isActive }

        override suspend fun getTradeById(id: Long): SimulatedTrade? =
            tradesFlow.value.firstOrNull { it.id == id }

        override suspend fun getLastClosedTimestampForCoin(coinId: String): Long? = null
        override suspend fun updateTrade(trade: SimulatedTrade) {
            tradesFlow.value = tradesFlow.value.map { if (it.id == trade.id) trade else it }
        }

        override suspend fun markOpenTradesHadAppPause() = Unit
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
            val saved = if (isNewTrade) trade.copy(id = nextTradeId++) else trade
            tradesFlow.value = if (isNewTrade) {
                tradesFlow.value + saved
            } else {
                tradesFlow.value.map { if (it.id == saved.id) saved else it }
            }
            return saved.id
        }

        override suspend fun resetSession(
            newAccount: SimBotAccount,
            resetLedgerEntry: SimulatedLedgerEntry,
            keepReportHistory: Boolean
        ) {
            accountFlow.value = newAccount
            tradesFlow.value = emptyList()
        }
    }

    private class FakeMarketStreamHub : MarketStreamHub {
        private val flows = ConcurrentHashMap<String, MutableSharedFlow<MarketCoinStreamState>>()
        private val _active = MutableStateFlow<Set<String>>(emptySet())
        override val activeMonitoredCoinIds: StateFlow<Set<String>> = _active.asStateFlow()

        fun flowFor(coinId: String): MutableSharedFlow<MarketCoinStreamState> =
            flows.computeIfAbsent(coinId) { MutableSharedFlow(replay = 1, extraBufferCapacity = 16) }

        override fun observeCoinStream(
            target: MarketCoinTarget,
            horizon: TradingHorizon,
            includeFullPillars: Boolean
        ): Flow<MarketCoinStreamState> = flowFor(target.coinId)
            .onStart { _active.update { it + target.coinId } }
            .onCompletion { _active.update { it - target.coinId } }

        override fun seedCoinMetadata(metadata: MarketCoinMetadata) = Unit
        override fun seedChartCandles(coinId: String, candles: List<MarketCandlePoint>) = Unit
        override fun getLatestState(coinId: String): MarketCoinStreamState? = null
    }

    private fun bullishStreamState(coinId: String, symbol: String, spotPrice: Double): MarketCoinStreamState {
        val setup = TradingEntrySetup(
            style = EntrySetupStyle.CONSERVATIVE_PULLBACK,
            direction = EntrySetupDirection.LONG,
            status = EntrySetupStatus.READY,
            entryLow = spotPrice * 0.996,
            entryHigh = spotPrice * 1.001,
            entryTriggerPrice = spotPrice * 0.998,
            entryDistancePct = -0.2,
            stopLossPrice = spotPrice * 0.985,
            stopDistancePct = 1.5,
            target1Price = spotPrice * 1.022,
            target1DistancePct = 2.2,
            target2Price = spotPrice * 1.045,
            target2DistancePct = 4.5,
            riskRewardRatio = 2.0,
            anchor = EntrySetupAnchor.ORDER_BOOK_WALL,
            requiresCvdConfirmation = false,
            isRecommended = true
        )
        val result = TradingConfluenceResult(
            horizon = TradingHorizon.SHORT_TERM,
            score = 68,
            rawScore = 70,
            verdict = TradingVerdict.STRONG_BUY,
            agreementPercent = 85,
            activePillarCount = 4,
            hasConflict = false,
            isPartialData = false,
            isLoadingInitial = false,
            pillars = listOf(
                ConfluencePillarResult(
                    type = ConfluencePillarType.TECHNICAL,
                    isAvailable = true,
                    score = 72,
                    baseWeightPercent = 30,
                    effectiveWeightPercent = 35,
                    reason = ConfluencePillarReason.TechnicalSignal(true, 58, true, false, false)
                )
            ),
            entryPlan = TradingEntryPlan(
                spotPrice = spotPrice,
                marketRegime = MarketRegime.TRENDING_UP,
                atrPercent = 1.8,
                vwapPrice = spotPrice * 0.995,
                smartAlerts = emptyList(),
                setups = listOf(setup)
            )
        )
        return MarketCoinStreamState(
            coinId = coinId,
            symbol = symbol,
            name = symbol,
            spotPriceUsd = spotPrice,
            confluenceSession = ConfluenceSessionSnapshot(
                currentResult = result,
                timelineEvents = emptyList()
            )
        )
    }

    @Test
    fun `coordinator monitors activated coin and active trade coins without UI and stops when paused`() = runBlocking {
        val repo = FakeSimBotRepository()
        // Pre-existing open ETH trade should also be monitored when bot activates on BTC
        repo.tradesFlow.value = listOf(
            SimulatedTrade(
                id = 99L,
                coinId = "ethereum",
                coinSymbol = "ETH",
                coinName = "Ethereum",
                coinImageUrl = "",
                profile = SimBotRiskProfile.MODERATE,
                direction = SimTradeDirection.LONG,
                status = SimTradeStatus.OPEN,
                setupStyle = "CONSERVATIVE_PULLBACK",
                setupAnchor = "VWAP",
                horizon = "SHORT_TERM",
                entryLow = 2_990.0,
                entryHigh = 3_010.0,
                entryTriggerPrice = 3_000.0,
                avgEntryPrice = 3_000.0,
                initialStopLossPrice = 2_900.0,
                currentStopLossPrice = 2_900.0,
                target1Price = 3_150.0,
                target2Price = 3_300.0,
                plannedRiskReward = 2.0,
                riskAllocatedUsd = 10.0,
                initialQuantity = 0.1,
                remainingQuantity = 0.1,
                reservedMarginUsd = 300.0,
                totalFeesUsd = 0.3,
                realizedPnlUsd = 0.0,
                closePrice = null,
                closeReason = SimTradeCloseReason.NONE,
                tp1Hit = false,
                tp1FillPrice = null,
                tp1FilledAtMillis = null,
                createdAtMillis = 1_000L,
                enteredAtMillis = 1_100L,
                closedAtMillis = null,
                expiresAtMillis = 100_000L,
                lastObservedPrice = 3_000.0,
                mfePct = 0.0,
                maePct = 0.0,
                hadAppPause = false,
                entryScore = 60,
                entryVerdict = "STRONG_BUY",
                entryAgreementPct = 80,
                entryMarketRegime = "TRENDING_UP",
                entryAtrPct = 2.0,
                entryVwapDistancePct = 0.2,
                entrySmartAlerts = emptyList(),
                entryPillars = emptyList(),
                tp1Fraction = 0.5
            )
        )

        val hub = FakeMarketStreamHub()
        val manager = SimBotSessionManager(repo, InMemorySimBotTrackedCoinsStore())
        val coordinatorScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val coordinator = SimBotMarketCoordinator(manager, hub).apply {
            this.coordinatorScope = coordinatorScope
        }
        coordinator.ensureStarted()

        // While bot is inactive, zero streams are subscribed
        delay(80L)
        assertTrue(hub.activeMonitoredCoinIds.value.isEmpty())

        // Activate bot on BTC -> hub monitors both BTC (primary) and ETH (active trade)
        manager.activateBot(
            initialEquityUsd = 1_000.0,
            profile = SimBotRiskProfile.MODERATE,
            trackedCoin = MarketCoinTarget(coinId = "bitcoin", symbol = "BTC", name = "Bitcoin")
        )
        withTimeout(3_000L) {
            hub.activeMonitoredCoinIds.first { it == setOf("bitcoin", "ethereum") }
            coordinator.activeStreamCoinIds.first { it == setOf("bitcoin", "ethereum") }
        }
        assertEquals(setOf("bitcoin", "ethereum"), hub.activeMonitoredCoinIds.value)
        assertEquals(setOf("bitcoin", "ethereum"), coordinator.activeStreamCoinIds.value)

        // Emit strong bullish BTC signal from hub -> bot arms BTC order automatically with zero UI
        hub.flowFor("bitcoin").emit(bullishStreamState("bitcoin", "BTC", 95_000.0))
        withTimeout(3_000L) {
            repo.tradesFlow.first { trades -> trades.any { it.coinId == "bitcoin" && it.status.isActive } }
        }
        assertTrue(repo.tradesFlow.value.any { it.coinId == "bitcoin" && it.status.isActive })

        // Backgrounding while foreground service is active MUST keep bot running
        manager.setBackgroundServiceActive(true)
        manager.onAppStopped()
        delay(80L)
        assertEquals(SimBotAccountStatus.ACTIVE, repo.accountFlow.value?.status)
        assertEquals(setOf("bitcoin", "ethereum"), hub.activeMonitoredCoinIds.value)

        // Pausing the bot immediately cancels all MarketStreamHub subscriptions
        manager.pauseBot(SimBotPauseReason.USER)
        withTimeout(3_000L) {
            hub.activeMonitoredCoinIds.first { it.isEmpty() }
            coordinator.activeStreamCoinIds.first { it.isEmpty() }
        }
        assertTrue(hub.activeMonitoredCoinIds.value.isEmpty())
        assertTrue(coordinator.activeStreamCoinIds.value.isEmpty())

        // Android 14+ foreground service timeout pauses cleanly with INTERRUPTED
        manager.activateBot(initialEquityUsd = 1_000.0, profile = SimBotRiskProfile.MODERATE)
        manager.setBackgroundServiceActive(true)
        manager.onBackgroundServiceTimeout()
        assertEquals(SimBotAccountStatus.PAUSED, repo.accountFlow.value?.status)
        assertEquals(SimBotPauseReason.INTERRUPTED, repo.accountFlow.value?.pauseReason)

        coordinator.stopAll()
        coordinatorScope.cancel()
    }
}
