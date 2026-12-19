package br.com.terras.app.coins.detail.presentation.whale

import br.com.terras.app.coins.MainDispatcherRule
import br.com.terras.app.coins.detail.domain.model.OrderBookEntryVO
import br.com.terras.app.coins.detail.domain.model.OrderBookMultiplier
import br.com.terras.app.coins.detail.domain.model.OrderBookSnapshotVO
import br.com.terras.app.coins.detail.domain.model.OrderBookUiState
import br.com.terras.app.coins.detail.network.CoinbaseMarketTradesService
import br.com.terras.app.coins.detail.network.CoinbaseOrderBookService
import br.com.terras.app.coins.detail.network.CvdTimeBucket
import br.com.terras.app.coins.detail.network.LiveTradeFlowSnapshot
import br.com.terras.app.coins.detail.network.MarketTradesStreamEvent
import br.com.terras.app.coins.detail.network.OrderBookStreamEvent
import br.com.terras.app.common.ai.AiAnalysisHistoryRepository
import br.com.terras.app.common.ai.AiAnalysisStreamEvent
import br.com.terras.app.common.ai.AiAnalysisUiState
import br.com.terras.app.common.ai.AiChartAnalysisReport
import br.com.terras.app.common.ai.AiChartAnalysisRequest
import br.com.terras.app.common.ai.AiChartHistoryEntry
import br.com.terras.app.common.ai.AiFollowUpTurn
import br.com.terras.app.common.ai.AiPortfolioAnalysisReport
import br.com.terras.app.common.ai.AiPortfolioAnalysisRequest
import br.com.terras.app.common.ai.AiPortfolioHistoryEntry
import br.com.terras.app.common.ai.AiWhaleAnalysisReport
import br.com.terras.app.common.ai.AiWhaleAnalysisRequest
import br.com.terras.app.common.ai.AiWhaleBias
import br.com.terras.app.common.ai.AiWhaleHistoryEntry
import br.com.terras.app.common.ai.CryptoAiAnalyzer
import br.com.terras.app.common.onchain.BlockchainNetwork
import br.com.terras.app.common.onchain.CoinPlatformContract
import br.com.terras.app.common.onchain.WalletSecurityBlockReason
import br.com.terras.app.common.onchain.WalletValidationResult
import br.com.terras.app.common.onchain.WhaleAnalysisSnapshot
import br.com.terras.app.common.onchain.WhaleDirection
import br.com.terras.app.common.onchain.WhaleTransaction
import br.com.terras.app.common.onchain.WhaleWalletCategory
import br.com.terras.app.common.onchain.WhaleWalletWatchItem
import br.com.terras.app.common.onchain.WhaleWatchlistRecord
import br.com.terras.app.common.onchain.WhaleWatchlistRepository
import br.com.terras.app.onchain.repository.WhaleActivityRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class WhaleAnalysisViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private class FakeWhaleActivityRepository(
        private val snapshot: WhaleAnalysisSnapshot
    ) : WhaleActivityRepository {
        var fetchCount = 0

        override suspend fun fetchWhaleSnapshot(
            coinId: String,
            coinSymbol: String,
            spotPriceUsd: Double,
            platforms: List<CoinPlatformContract>,
            customWatchlist: List<WhaleWatchlistRecord>,
            forceRefresh: Boolean
        ): Result<WhaleAnalysisSnapshot> {
            fetchCount++
            return Result.success(snapshot)
        }

        override suspend fun fetchWalletStatus(
            record: WhaleWatchlistRecord,
            coinId: String,
            coinSymbol: String,
            spotPriceUsd: Double,
            platforms: List<CoinPlatformContract>
        ): WhaleWalletWatchItem = WhaleWalletWatchItem(
            id = record.id,
            address = record.address,
            maskedAddress = record.maskedAddress,
            label = record.label,
            network = record.network,
            coinId = record.coinId,
            category = WhaleWalletCategory.CUSTOM,
            assetBalance = 12.5,
            assetBalanceUsd = 12.5 * spotPriceUsd,
            explorerUrl = "https://eth.blockscout.com/address/${record.address}",
            isPredefined = false
        )

        override fun clearCache(coinId: String?) = Unit
    }

    private class FakeWhaleWatchlistRepository : WhaleWatchlistRepository {
        private val records = MutableStateFlow<List<WhaleWatchlistRecord>>(emptyList())
        private var nextId = 1L

        override fun observeCustomWallets(coinId: String): Flow<List<WhaleWatchlistRecord>> =
            records.map { list -> list.filter { it.coinId == null || it.coinId == coinId } }

        override suspend fun getCustomWallets(coinId: String): List<WhaleWatchlistRecord> =
            records.value.filter { it.coinId == null || it.coinId == coinId }

        override suspend fun addCustomWallet(
            address: String,
            maskedAddress: String,
            label: String,
            network: BlockchainNetwork,
            coinId: String?
        ): WhaleWatchlistRecord {
            val saved = WhaleWatchlistRecord(
                id = nextId++,
                address = address,
                maskedAddress = maskedAddress,
                label = label,
                network = network,
                coinId = coinId
            )
            records.value = listOf(saved) + records.value
            return saved
        }

        override suspend fun deleteCustomWallet(id: Long) {
            records.value = records.value.filterNot { it.id == id }
        }
    }

    private class FakeOrderBookService(
        private val available: Boolean = false
    ) : CoinbaseOrderBookService {
        var observeCount = 0
        override suspend fun isPairAvailable(coinSymbol: String): Boolean = available
        override fun observeOrderBook(
            coinSymbol: String,
            multiplier: StateFlow<OrderBookMultiplier>
        ): Flow<OrderBookStreamEvent> {
            observeCount++
            return emptyFlow()
        }
    }

    private class FakeWhaleAiAnalyzer(
        private val report: AiWhaleAnalysisReport? = null
    ) : CryptoAiAnalyzer {
        var callCount = 0

        override suspend fun analyzeChart(request: AiChartAnalysisRequest): AiChartAnalysisReport {
            throw UnsupportedOperationException()
        }

        override suspend fun analyzePortfolio(request: AiPortfolioAnalysisRequest): AiPortfolioAnalysisReport {
            throw UnsupportedOperationException()
        }

        override fun analyzeWhaleActivityStream(
            request: AiWhaleAnalysisRequest
        ): Flow<AiAnalysisStreamEvent<AiWhaleAnalysisReport>> = flow {
            callCount++
            val resolved = report ?: throw IllegalStateException("No stub report")
            emit(AiAnalysisStreamEvent.Completed(resolved))
        }
    }

    private class FakeAiHistoryRepository : AiAnalysisHistoryRepository {
        private val whaleEntries = MutableStateFlow<List<AiWhaleHistoryEntry>>(emptyList())
        private var nextId = 10L

        override fun currentDayKey(): String = "2026-12-11"
        override fun observeChartHistoryToday(coinId: String): Flow<List<AiChartHistoryEntry>> = flowOf(emptyList())
        override suspend fun getChartHistoryToday(coinId: String): List<AiChartHistoryEntry> = emptyList()
        override suspend fun purgeExpiredChartHistory() = Unit
        override suspend fun saveChartAnalysis(
            coinId: String,
            coinSymbol: String,
            timeframeLabel: String,
            chartTypeLabel: String,
            priceFormatted: String,
            report: AiChartAnalysisReport,
            createdAtMillis: Long
        ): AiChartHistoryEntry = throw UnsupportedOperationException()
        override suspend fun updateChartFollowUps(historyId: Long, followUpTurns: List<AiFollowUpTurn>) = Unit
        override fun observePortfolioHistory(): Flow<List<AiPortfolioHistoryEntry>> = flowOf(emptyList())
        override suspend fun getPortfolioHistory(): List<AiPortfolioHistoryEntry> = emptyList()
        override suspend fun savePortfolioAnalysis(
            totalBalanceFormatted: String,
            totalInvestedFormatted: String,
            totalPnLFormatted: String,
            unrealizedPnLPercentFormatted: String,
            assetCount: Int,
            transactionCount: Int,
            report: AiPortfolioAnalysisReport,
            createdAtMillis: Long
        ): AiPortfolioHistoryEntry = throw UnsupportedOperationException()
        override suspend fun updatePortfolioFollowUps(historyId: Long, followUpTurns: List<AiFollowUpTurn>) = Unit
        override suspend fun buildPortfolioHistoricalSummary(maxEntries: Int): List<String> = emptyList()

        override fun observeWhaleHistory(coinId: String): Flow<List<AiWhaleHistoryEntry>> =
            whaleEntries.map { list -> list.filter { it.coinId == coinId } }

        override suspend fun getWhaleHistory(coinId: String): List<AiWhaleHistoryEntry> =
            whaleEntries.value.filter { it.coinId == coinId }

        override suspend fun saveWhaleAnalysis(
            coinId: String,
            coinSymbol: String,
            minThresholdUsd: Double,
            spotPriceFormatted: String,
            payloadSha256: String,
            report: AiWhaleAnalysisReport,
            createdAtMillis: Long
        ): AiWhaleHistoryEntry {
            val entry = AiWhaleHistoryEntry(
                id = nextId++,
                coinId = coinId,
                coinSymbol = coinSymbol,
                minThresholdUsd = minThresholdUsd,
                spotPriceFormatted = spotPriceFormatted,
                payloadSha256 = payloadSha256,
                report = report,
                createdAtMillis = createdAtMillis
            )
            whaleEntries.value = listOf(entry) + whaleEntries.value
            return entry
        }
    }

    private fun sampleSnapshot(): WhaleAnalysisSnapshot = WhaleAnalysisSnapshot(
        coinId = "bitcoin",
        coinSymbol = "BTC",
        spotPriceUsd = 70_000.0,
        supportedNetworks = listOf(BlockchainNetwork.BITCOIN),
        allTransactions = listOf(
            WhaleTransaction(
                txHash = "tx_small",
                network = BlockchainNetwork.BITCOIN,
                coinSymbol = "BTC",
                quantity = 1.0,
                amountUsd = 70_000.0,
                direction = WhaleDirection.EXCHANGE_INFLOW,
                fromAddress = "bc1qaaa0000000000000000000000000000000000",
                toAddress = "34xp4vRoCGJym3xR7yCVPFHoCNxv4Twseo",
                timestampMillis = 1_000L,
                explorerUrl = "https://mempool.space/tx/tx_small"
            ),
            WhaleTransaction(
                txHash = "tx_large",
                network = BlockchainNetwork.BITCOIN,
                coinSymbol = "BTC",
                quantity = 20.0,
                amountUsd = 1_400_000.0,
                direction = WhaleDirection.EXCHANGE_OUTFLOW,
                fromAddress = "34xp4vRoCGJym3xR7yCVPFHoCNxv4Twseo",
                toAddress = "bc1qbbb0000000000000000000000000000000000",
                timestampMillis = 2_000L,
                explorerUrl = "https://mempool.space/tx/tx_large"
            )
        )
    )

    @Test
    fun lazyLoadOnExpand_surfacesAllCapturedTransactionsAndExchangeFlow() = runTest {
        val repo = FakeWhaleActivityRepository(sampleSnapshot())
        val vm = WhaleAnalysisViewModel(
            whaleRepository = repo,
            watchlistRepository = FakeWhaleWatchlistRepository(),
            orderBookService = FakeOrderBookService(),
            aiAnalyzer = FakeWhaleAiAnalyzer(),
            aiHistoryRepository = FakeAiHistoryRepository()
        )

        vm.bindCoinContext("bitcoin", "Bitcoin", "BTC", 70_000.0, "$70,000", emptyList())
        advanceUntilIdle()
        assertEquals(0, repo.fetchCount)

        vm.toggleExpanded()
        advanceUntilIdle()
        assertEquals(1, repo.fetchCount)
        assertEquals(listOf("tx_small", "tx_large"), vm.uiState.value.transactions.map { it.txHash })
        assertEquals(70_000.0, vm.uiState.value.exchangeFlow.inflowUsd, 0.01)
        assertEquals(1_400_000.0, vm.uiState.value.exchangeFlow.outflowUsd, 0.01)
    }

    @Test
    fun aiAnalysis_savesHistoryAndReusesCachedEntryForSameDigest() = runTest {
        val sampleReport = AiWhaleAnalysisReport(
            headline = "Net outflows suggest accumulation",
            institutionalBias = AiWhaleBias.ACCUMULATION,
            confidenceScore = 8,
            exchangeFlowAnalysis = "Strong outflows from exchanges.",
            orderBookWallAnalysis = "Order book unavailable.",
            onChainActivitySummary = "1 transfer above $100k.",
            keySignals = listOf("Large outflow"),
            riskNotes = listOf("Thin liquidity"),
            educationalPills = emptyList(),
            disclaimer = "Educational only."
        )
        val analyzer = FakeWhaleAiAnalyzer(sampleReport)
        val historyRepo = FakeAiHistoryRepository()
        val vm = WhaleAnalysisViewModel(
            whaleRepository = FakeWhaleActivityRepository(sampleSnapshot()),
            watchlistRepository = FakeWhaleWatchlistRepository(),
            orderBookService = FakeOrderBookService(),
            aiAnalyzer = analyzer,
            aiHistoryRepository = historyRepo
        )

        vm.bindCoinContext("bitcoin", "Bitcoin", "BTC", 70_000.0, "$70,000", emptyList())
        vm.toggleExpanded()
        advanceUntilIdle()

        vm.openAiAnalysisSheet(forceRefresh = false)
        advanceUntilIdle()
        assertEquals(1, analyzer.callCount)
        assertTrue(vm.uiState.value.aiState is AiAnalysisUiState.Success)
        assertEquals(1, vm.uiState.value.aiHistory.size)

        vm.openAiAnalysisSheet(forceRefresh = false)
        advanceUntilIdle()
        assertEquals(1, analyzer.callCount)
        assertTrue((vm.uiState.value.aiState as AiAnalysisUiState.Success).fromCache)
    }

    @Test
    fun orderBookThrottlingAndPause_freezesUpdatesAndAppliesLatestOnResume() = runTest {
        val vm = WhaleAnalysisViewModel(
            whaleRepository = FakeWhaleActivityRepository(sampleSnapshot()),
            watchlistRepository = FakeWhaleWatchlistRepository(),
            orderBookService = FakeOrderBookService(),
            aiAnalyzer = FakeWhaleAiAnalyzer(),
            aiHistoryRepository = FakeAiHistoryRepository()
        )
        var fakeClock = 10_000L
        vm.clockMillis = { fakeClock }
        vm.bindCoinContext("bitcoin", "Bitcoin", "BTC", 70_000.0, "$70,000", emptyList())

        fun bookWithBid(bidPrice: Double): OrderBookSnapshotVO = OrderBookSnapshotVO(
            pairSymbol = "BTC-USD",
            bids = listOf(OrderBookEntryVO(bidPrice, "$$bidPrice", 5.0, "5", 5.0, 1f)),
            asks = listOf(OrderBookEntryVO(bidPrice + 100.0, "$${bidPrice + 100.0}", 2.0, "2", 2.0, 1f)),
            spreadAbsolute = 100.0,
            spreadAbsoluteFormatted = "$100",
            spreadPercentageFormatted = "0.14%",
            isLive = true
        )

        // First snapshot applies immediately
        vm.updateExternalOrderBookSnapshot(bookWithBid(70_000.0))
        assertEquals(70_000.0, vm.uiState.value.orderBookWalls?.strongestBidWall?.price ?: 0.0, 0.01)

        // Tick 1.5s later is throttled (< 3s default)
        fakeClock = 11_500L
        vm.updateExternalOrderBookSnapshot(bookWithBid(70_500.0))
        assertEquals(70_000.0, vm.uiState.value.orderBookWalls?.strongestBidWall?.price ?: 0.0, 0.01)

        // Tick 3.5s later applies cleanly
        fakeClock = 13_500L
        vm.updateExternalOrderBookSnapshot(bookWithBid(71_000.0))
        assertEquals(71_000.0, vm.uiState.value.orderBookWalls?.strongestBidWall?.price ?: 0.0, 0.01)

        // Pause freezes chart even after >3s
        vm.toggleOrderBookPaused()
        assertTrue(vm.uiState.value.isOrderBookPaused)
        fakeClock = 25_000L
        vm.updateExternalOrderBookSnapshot(bookWithBid(72_000.0))
        assertEquals(71_000.0, vm.uiState.value.orderBookWalls?.strongestBidWall?.price ?: 0.0, 0.01)

        // Resuming immediately applies the latest buffered snapshot
        vm.toggleOrderBookPaused()
        assertFalse(vm.uiState.value.isOrderBookPaused)
        assertEquals(72_000.0, vm.uiState.value.orderBookWalls?.strongestBidWall?.price ?: 0.0, 0.01)
    }

    @Test
    fun orderBookRefreshInterval_updatesThrottleAndResumesWhenPaused() = runTest {
        val vm = WhaleAnalysisViewModel(
            whaleRepository = FakeWhaleActivityRepository(sampleSnapshot()),
            watchlistRepository = FakeWhaleWatchlistRepository(),
            orderBookService = FakeOrderBookService(),
            aiAnalyzer = FakeWhaleAiAnalyzer(),
            aiHistoryRepository = FakeAiHistoryRepository()
        )
        var fakeClock = 10_000L
        vm.clockMillis = { fakeClock }
        vm.bindCoinContext("bitcoin", "Bitcoin", "BTC", 70_000.0, "$70,000", emptyList())

        assertEquals(OrderBookRefreshInterval.SECONDS_3, vm.uiState.value.orderBookRefreshInterval)
        assertEquals(
            listOf(15, 10, 5, 3, 1),
            OrderBookRefreshInterval.entries.map { it.seconds }
        )

        fun bookWithBid(bidPrice: Double): OrderBookSnapshotVO = OrderBookSnapshotVO(
            pairSymbol = "BTC-USD",
            bids = listOf(OrderBookEntryVO(bidPrice, "$$bidPrice", 5.0, "5", 5.0, 1f)),
            asks = listOf(OrderBookEntryVO(bidPrice + 100.0, "$${bidPrice + 100.0}", 2.0, "2", 2.0, 1f)),
            spreadAbsolute = 100.0,
            spreadAbsoluteFormatted = "$100",
            spreadPercentageFormatted = "0.14%",
            isLive = true
        )

        vm.updateExternalOrderBookSnapshot(bookWithBid(70_000.0))
        assertEquals(70_000.0, vm.uiState.value.orderBookWalls?.strongestBidWall?.price ?: 0.0, 0.01)

        // Switch to 15s interval while within 15s: keeps existing value until 15s elapses
        vm.selectOrderBookRefreshInterval(OrderBookRefreshInterval.SECONDS_15)
        assertEquals(OrderBookRefreshInterval.SECONDS_15, vm.uiState.value.orderBookRefreshInterval)

        fakeClock = 20_000L // +10s (< 15s) -> throttled
        vm.updateExternalOrderBookSnapshot(bookWithBid(70_200.0))
        assertEquals(70_000.0, vm.uiState.value.orderBookWalls?.strongestBidWall?.price ?: 0.0, 0.01)

        fakeClock = 25_100L // +15.1s (>= 15s) -> applied
        vm.updateExternalOrderBookSnapshot(bookWithBid(70_300.0))
        assertEquals(70_300.0, vm.uiState.value.orderBookWalls?.strongestBidWall?.price ?: 0.0, 0.01)

        // Switch to 1s interval
        vm.selectOrderBookRefreshInterval(OrderBookRefreshInterval.SECONDS_1)
        assertEquals(OrderBookRefreshInterval.SECONDS_1, vm.uiState.value.orderBookRefreshInterval)
        fakeClock = 26_200L // +1.1s (>= 1s) -> applied
        vm.updateExternalOrderBookSnapshot(bookWithBid(70_400.0))
        assertEquals(70_400.0, vm.uiState.value.orderBookWalls?.strongestBidWall?.price ?: 0.0, 0.01)

        // Pause, buffer a new snapshot, and switch to 5s -> unpauses and applies immediately
        vm.toggleOrderBookPaused()
        assertTrue(vm.uiState.value.isOrderBookPaused)
        fakeClock = 28_000L
        vm.updateExternalOrderBookSnapshot(bookWithBid(70_500.0))
        assertEquals(70_400.0, vm.uiState.value.orderBookWalls?.strongestBidWall?.price ?: 0.0, 0.01)

        vm.selectOrderBookRefreshInterval(OrderBookRefreshInterval.SECONDS_5)
        assertFalse(vm.uiState.value.isOrderBookPaused)
        assertEquals(OrderBookRefreshInterval.SECONDS_5, vm.uiState.value.orderBookRefreshInterval)
        assertEquals(70_500.0, vm.uiState.value.orderBookWalls?.strongestBidWall?.price ?: 0.0, 0.01)

        // Also confirm 10s throttle behavior
        vm.selectOrderBookRefreshInterval(OrderBookRefreshInterval.SECONDS_10)
        fakeClock = 37_000L // +9s (< 10s) -> throttled
        vm.updateExternalOrderBookSnapshot(bookWithBid(70_900.0))
        assertEquals(70_500.0, vm.uiState.value.orderBookWalls?.strongestBidWall?.price ?: 0.0, 0.01)

        fakeClock = 38_100L // +10.1s (>= 10s) -> applied
        vm.updateExternalOrderBookSnapshot(bookWithBid(71_000.0))
        assertEquals(71_000.0, vm.uiState.value.orderBookWalls?.strongestBidWall?.price ?: 0.0, 0.01)
    }

    @Test
    fun externalOrderBookManaged_preventsDuplicateInternalWebSocketOnExpand() = runTest {
        val fakeOrderBookService = FakeOrderBookService(available = true)
        val vm = WhaleAnalysisViewModel(
            whaleRepository = FakeWhaleActivityRepository(sampleSnapshot()),
            watchlistRepository = FakeWhaleWatchlistRepository(),
            orderBookService = fakeOrderBookService,
            aiAnalyzer = FakeWhaleAiAnalyzer(),
            aiHistoryRepository = FakeAiHistoryRepository()
        )

        vm.bindCoinContext("bitcoin", "Bitcoin", "BTC", 70_000.0, "$70,000", emptyList())
        vm.updateExternalOrderBookState(OrderBookUiState.Collapsed("BTC-USD"))
        vm.setExpanded(true)
        vm.updateExternalOrderBookState(OrderBookUiState.Loading("BTC-USD"))
        advanceUntilIdle()

        assertEquals(0, fakeOrderBookService.observeCount)
        assertTrue(vm.uiState.value.isOrderBookWallsLoading)
        assertFalse(vm.uiState.value.isOrderBookUnavailable)
    }

    @Test
    fun bindCoinContext_ignoresLivePriceOnlyTicksToAvoidRecompositionStorm() = runTest {
        val vm = WhaleAnalysisViewModel(
            whaleRepository = FakeWhaleActivityRepository(sampleSnapshot()),
            watchlistRepository = FakeWhaleWatchlistRepository(),
            orderBookService = FakeOrderBookService(),
            aiAnalyzer = FakeWhaleAiAnalyzer(),
            aiHistoryRepository = FakeAiHistoryRepository()
        )

        vm.bindCoinContext("bitcoin", "Bitcoin", "BTC", 70_000.0, "$70,000", emptyList())
        val initialState = vm.uiState.value

        vm.bindCoinContext("bitcoin", "Bitcoin", "BTC", 70_125.50, "$70,125.50", emptyList())
        assertTrue(vm.uiState.value === initialState)
    }

    @Test
    fun tradeFlow_respectsRefreshIntervalThrottleAndUnpausesOnIntervalSelect() = runTest {
        val stream = MutableSharedFlow<MarketTradesStreamEvent>(extraBufferCapacity = 8)
        val fakeTradesService = object : CoinbaseMarketTradesService {
            override suspend fun isPairAvailable(coinSymbol: String): Boolean = true
            override fun observeMarketTrades(coinSymbol: String): Flow<MarketTradesStreamEvent> =
                stream.asSharedFlow()
        }
        var fakeNow = 10_000L
        val vm = WhaleAnalysisViewModel(
            whaleRepository = FakeWhaleActivityRepository(sampleSnapshot()),
            watchlistRepository = FakeWhaleWatchlistRepository(),
            orderBookService = FakeOrderBookService(available = false),
            aiAnalyzer = FakeWhaleAiAnalyzer(),
            aiHistoryRepository = FakeAiHistoryRepository(),
            marketTradesService = fakeTradesService
        ).apply {
            clockMillis = { fakeNow }
        }

        vm.bindCoinContext("bitcoin", "Bitcoin", "BTC", 70_000.0, "$70,000", emptyList())
        vm.setExpanded(true)
        advanceUntilIdle()

        val initialSnap = LiveTradeFlowSnapshot(
            isConnected = true,
            cvdUsd = 10_000.0,
            cvdTimeline = listOf(CvdTimeBucket(1L, 2L, 10_000.0, 10_000.0, 10_000.0, 0.0, 1))
        )
        stream.emit(MarketTradesStreamEvent.Snapshot(initialSnap))
        advanceUntilIdle()
        assertEquals(10_000.0, vm.uiState.value.tradeFlow.cvdUsd, 0.01)

        // Default interval is 3s; snapshot 1s later is throttled
        fakeNow += 1_000L
        val throttledSnap = initialSnap.copy(cvdUsd = 25_000.0)
        stream.emit(MarketTradesStreamEvent.Snapshot(throttledSnap))
        advanceUntilIdle()
        assertEquals(10_000.0, vm.uiState.value.tradeFlow.cvdUsd, 0.01)

        // Selecting 1s interval immediately applies buffered latest snapshot
        vm.selectTradeFlowRefreshInterval(OrderBookRefreshInterval.SECONDS_1)
        assertEquals(OrderBookRefreshInterval.SECONDS_1, vm.uiState.value.tradeFlowRefreshInterval)
        assertEquals(25_000.0, vm.uiState.value.tradeFlow.cvdUsd, 0.01)

        // Pausing holds updates, then selecting a new interval resumes and applies latest
        vm.toggleTradeTapePaused()
        assertTrue(vm.uiState.value.isTradeTapePaused)
        fakeNow += 5_000L
        val whilePausedSnap = initialSnap.copy(cvdUsd = 42_000.0)
        stream.emit(MarketTradesStreamEvent.Snapshot(whilePausedSnap))
        advanceUntilIdle()
        assertEquals(25_000.0, vm.uiState.value.tradeFlow.cvdUsd, 0.01)

        vm.selectTradeFlowRefreshInterval(OrderBookRefreshInterval.SECONDS_5)
        assertFalse(vm.uiState.value.isTradeTapePaused)
        assertEquals(OrderBookRefreshInterval.SECONDS_5, vm.uiState.value.tradeFlowRefreshInterval)
        assertEquals(42_000.0, vm.uiState.value.tradeFlow.cvdUsd, 0.01)
    }

    @Test
    fun externalOrderBook_collapsedAfterHiddenClearsUnavailableFlag() = runTest {
        val vm = WhaleAnalysisViewModel(
            whaleRepository = FakeWhaleActivityRepository(sampleSnapshot()),
            watchlistRepository = FakeWhaleWatchlistRepository(),
            orderBookService = FakeOrderBookService(available = true),
            aiAnalyzer = FakeWhaleAiAnalyzer(),
            aiHistoryRepository = FakeAiHistoryRepository()
        )

        vm.bindCoinContext("bitcoin", "Bitcoin", "BTC", 70_000.0, "$70,000", emptyList())
        vm.updateExternalOrderBookState(OrderBookUiState.Hidden)
        assertTrue(vm.uiState.value.isOrderBookUnavailable)

        vm.updateExternalOrderBookState(OrderBookUiState.Collapsed("BTC-USD"))
        assertFalse(vm.uiState.value.isOrderBookUnavailable)

        vm.setExpanded(true)
        assertTrue(vm.uiState.value.isOrderBookWallsLoading)
        assertFalse(vm.uiState.value.isOrderBookUnavailable)
    }

    @Test
    fun setExpandedBeforeBindCoinContext_startsWhaleAndTradeFlowOnceBound() = runTest {
        val repo = FakeWhaleActivityRepository(sampleSnapshot())
        val stream = MutableSharedFlow<MarketTradesStreamEvent>(extraBufferCapacity = 4)
        var observedSymbol: String? = null
        val fakeTradesService = object : CoinbaseMarketTradesService {
            override suspend fun isPairAvailable(coinSymbol: String): Boolean = true
            override fun observeMarketTrades(coinSymbol: String): Flow<MarketTradesStreamEvent> {
                observedSymbol = coinSymbol
                return stream.asSharedFlow()
            }
        }
        val vm = WhaleAnalysisViewModel(
            whaleRepository = repo,
            watchlistRepository = FakeWhaleWatchlistRepository(),
            orderBookService = FakeOrderBookService(available = false),
            aiAnalyzer = FakeWhaleAiAnalyzer(),
            aiHistoryRepository = FakeAiHistoryRepository(),
            marketTradesService = fakeTradesService
        )

        vm.setExpanded(true)
        vm.bindCoinContext("bitcoin", "Bitcoin", "BTC", 70_000.0, "$70,000", emptyList())
        advanceUntilIdle()

        assertTrue(vm.uiState.value.isExpanded)
        assertEquals(1, repo.fetchCount)
        assertEquals("BTC", observedSymbol)
    }

    @Test
    fun refreshIfStale_andForegroundLifecycle_refreshesAfterIntervalAndPausesStreamsInBackground() = runTest {
        var fakeNow = 1_000_000L
        var snapshotFetchedAt = fakeNow
        var fetchCalls = 0
        val repo = object : WhaleActivityRepository {
            override suspend fun fetchWhaleSnapshot(
                coinId: String,
                coinSymbol: String,
                spotPriceUsd: Double,
                platforms: List<CoinPlatformContract>,
                customWatchlist: List<WhaleWatchlistRecord>,
                forceRefresh: Boolean
            ): Result<WhaleAnalysisSnapshot> {
                fetchCalls++
                snapshotFetchedAt = fakeNow
                return Result.success(sampleSnapshot().copy(fetchedAtMillis = snapshotFetchedAt))
            }

            override suspend fun fetchWalletStatus(
                record: WhaleWatchlistRecord,
                coinId: String,
                coinSymbol: String,
                spotPriceUsd: Double,
                platforms: List<CoinPlatformContract>
            ): WhaleWalletWatchItem = throw UnsupportedOperationException()

            override fun clearCache(coinId: String?) = Unit
        }
        var tradeSubscriptions = 0
        val stream = MutableSharedFlow<MarketTradesStreamEvent>(extraBufferCapacity = 4)
        val fakeTradesService = object : CoinbaseMarketTradesService {
            override suspend fun isPairAvailable(coinSymbol: String): Boolean = true
            override fun observeMarketTrades(coinSymbol: String): Flow<MarketTradesStreamEvent> {
                tradeSubscriptions++
                return stream.asSharedFlow()
            }
        }
        val vm = WhaleAnalysisViewModel(
            whaleRepository = repo,
            watchlistRepository = FakeWhaleWatchlistRepository(),
            orderBookService = FakeOrderBookService(available = false),
            aiAnalyzer = FakeWhaleAiAnalyzer(),
            aiHistoryRepository = FakeAiHistoryRepository(),
            marketTradesService = fakeTradesService
        ).apply {
            clockMillis = { fakeNow }
        }

        vm.bindCoinContext("bitcoin", "Bitcoin", "BTC", 70_000.0, "$70,000", emptyList())
        vm.setExpanded(true)
        advanceUntilIdle()
        assertEquals(1, fetchCalls)
        assertEquals(1, tradeSubscriptions)

        // Not stale yet (2 minutes elapsed)
        fakeNow += 2 * 60_000L
        vm.refreshIfStale()
        advanceUntilIdle()
        assertEquals(1, fetchCalls)

        // Stale after 3 minutes -> silent auto-refresh triggers
        fakeNow += 60_000L
        vm.refreshIfStale()
        advanceUntilIdle()
        assertEquals(2, fetchCalls)

        // Going to background suppresses refresh and pauses trades; returning after 3m resumes both
        vm.setScreenForeground(false)
        fakeNow += 3 * 60_000L
        vm.refreshIfStale()
        advanceUntilIdle()
        assertEquals(2, fetchCalls)

        vm.setScreenForeground(true)
        advanceUntilIdle()
        assertEquals(3, fetchCalls)
        assertEquals(2, tradeSubscriptions)
    }
}
