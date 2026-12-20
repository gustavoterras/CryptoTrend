package br.com.terras.app.coins.detail.presentation

import app.cash.turbine.test
import br.com.terras.app.coins.MainDispatcherRule
import br.com.terras.app.coins.detail.domain.ChartIndicatorConfig
import br.com.terras.app.coins.detail.domain.ChartOverlayIndicator
import br.com.terras.app.coins.detail.domain.CoinDetailPortfolioCalculator
import br.com.terras.app.coins.detail.domain.DetailUseCase
import br.com.terras.app.coins.detail.domain.model.CoinChartDetailVO
import br.com.terras.app.coins.detail.domain.model.CoinDetailPricePercentageVO
import br.com.terras.app.coins.detail.domain.model.DataPoint
import br.com.terras.app.coins.detail.domain.model.OrderBookEntryVO
import br.com.terras.app.coins.detail.domain.model.OrderBookMultiplier
import br.com.terras.app.coins.detail.domain.model.OrderBookSnapshotVO
import br.com.terras.app.coins.detail.domain.model.OrderBookUiState
import br.com.terras.app.coins.detail.network.CoinWebSocketService
import br.com.terras.app.coins.detail.network.CoinbaseOrderBookService
import br.com.terras.app.coins.detail.network.LiveCandleTick
import br.com.terras.app.coins.detail.network.LiveMarketStreamEvent
import br.com.terras.app.coins.detail.network.LivePriceSource
import br.com.terras.app.coins.detail.network.LivePriceTick
import br.com.terras.app.coins.detail.network.OrderBookStreamEvent
import br.com.terras.app.coins.detail.presentation.DetailViewModel.DetailState.Error
import br.com.terras.app.coins.detail.presentation.DetailViewModel.DetailState.InsightsError
import br.com.terras.app.coins.detail.presentation.DetailViewModel.DetailState.Loading
import br.com.terras.app.coins.detail.presentation.DetailViewModel.DetailState.SuccessChart
import br.com.terras.app.coins.detail.presentation.DetailViewModel.DetailState.SuccessDetail
import br.com.terras.app.coins.detail.presentation.DetailViewModel.DetailState.SuccessInsights
import br.com.terras.app.coins.mockCoinChartDetailVOStub
import br.com.terras.app.coins.mockCoinDetailVOStub
import br.com.terras.app.coins.mockCoinInsightVOStub
import br.com.terras.app.common.ai.AiAnalysisHistoryRepository
import br.com.terras.app.common.ai.AiAnalysisStreamEvent
import br.com.terras.app.common.ai.AiAnalysisUiState
import br.com.terras.app.common.ai.AiChartAnalysisReport
import br.com.terras.app.common.ai.AiChartAnalysisRequest
import br.com.terras.app.common.ai.AiChartHistoryEntry
import br.com.terras.app.common.ai.AiDayTradeAnalysisRequest
import br.com.terras.app.common.ai.AiDayTradeVerdict
import br.com.terras.app.common.ai.AiFollowUpAnswer
import br.com.terras.app.common.ai.AiFollowUpTurn
import br.com.terras.app.common.ai.AiGroundingSource
import br.com.terras.app.common.ai.AiPortfolioAnalysisReport
import br.com.terras.app.common.ai.AiPortfolioAnalysisRequest
import br.com.terras.app.common.ai.AiPortfolioHealth
import br.com.terras.app.common.ai.AiPortfolioHistoryEntry
import br.com.terras.app.common.ai.AiTrendBias
import br.com.terras.app.common.ai.CryptoAiAnalyzer
import br.com.terras.app.common.currentVsCurrency
import br.com.terras.app.common.formatLivePrice
import br.com.terras.app.dsm.ui.component.TrendColor
import br.com.terras.app.feeds.domain.FeedsUseCase
import br.com.terras.app.feeds.domain.model.ArticleVO
import br.com.terras.app.database.favorites.FavoriteCoinsLocalRepository
import br.com.terras.app.database.indicators.ChartIndicatorLocalRepository
import br.com.terras.app.database.indicators.ChartIndicatorProfileRecord
import br.com.terras.app.database.indicators.PersistedChartIndicatorState
import br.com.terras.app.database.indicators.SaveChartIndicatorProfileResult
import br.com.terras.app.database.indicators.SavedChartIndicatorSetup
import br.com.terras.app.database.portfolio.PortfolioLocalRepository
import br.com.terras.app.database.portfolio.PortfolioTransactionRecord
import br.com.terras.app.database.portfolio.PortfolioTransactionType
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.util.Locale

private class FakeDetailFavoriteLocalRepository : FavoriteCoinsLocalRepository {
    val favoriteIds = MutableStateFlow<List<String>>(emptyList())
    val isFavoriteFlow = MutableStateFlow(false)
    val toggledIds = mutableListOf<String>()

    override fun observeFavoriteIds(): Flow<List<String>> = favoriteIds
    override fun observeIsFavorite(coinId: String): Flow<Boolean> = isFavoriteFlow
    override suspend fun toggleFavorite(coinId: String): Boolean {
        toggledIds += coinId
        val next = !isFavoriteFlow.value
        isFavoriteFlow.value = next
        return next
    }
    override suspend fun addFavorite(coinId: String) = Unit
    override suspend fun removeFavorite(coinId: String) = Unit
}

private class FakeDetailPortfolioLocalRepository : PortfolioLocalRepository {
    val transactionsFlow = MutableStateFlow<List<PortfolioTransactionRecord>>(emptyList())

    override fun observeTransactionsChronological(): Flow<List<PortfolioTransactionRecord>> = transactionsFlow
    override suspend fun getTransactionById(id: Long): PortfolioTransactionRecord? =
        transactionsFlow.value.firstOrNull { it.id == id }
    override suspend fun insertTransaction(record: PortfolioTransactionRecord): Long {
        val nextId = (transactionsFlow.value.maxOfOrNull { it.id } ?: 0L) + 1L
        transactionsFlow.value = transactionsFlow.value + record.copy(id = nextId)
        return nextId
    }
    override suspend fun updateTransaction(record: PortfolioTransactionRecord) {
        transactionsFlow.value = transactionsFlow.value.map { if (it.id == record.id) record else it }
    }
    override suspend fun deleteTransaction(id: Long) {
        transactionsFlow.value = transactionsFlow.value.filterNot { it.id == id }
    }
}

private class FakeCoinWebSocketService : CoinWebSocketService {
    val ticksFlow = MutableSharedFlow<LivePriceTick>(extraBufferCapacity = 16)
    val candleBatchesFlow = MutableSharedFlow<List<LiveCandleTick>>(extraBufferCapacity = 16)
    val marketStreamEventsFlow = MutableSharedFlow<LiveMarketStreamEvent>(extraBufferCapacity = 16)
    var lastRequestedCoinId: String? = null
    var lastRequestedSymbol: String? = null

    override fun observeLivePrice(
        coinId: String,
        coinSymbol: String
    ): Flow<LivePriceTick> {
        lastRequestedCoinId = coinId
        lastRequestedSymbol = coinSymbol
        return ticksFlow
    }

    override fun observeLiveCandleBatches(
        coinId: String,
        coinSymbol: String
    ): Flow<List<LiveCandleTick>> = candleBatchesFlow

    override fun observeLiveMarketStream(
        coinId: String,
        coinSymbol: String
    ): Flow<LiveMarketStreamEvent> = merge(
        super.observeLiveMarketStream(coinId, coinSymbol),
        marketStreamEventsFlow
    )
}

private class FakeCoinbaseOrderBookService : CoinbaseOrderBookService {
    val eventsFlow = MutableSharedFlow<OrderBookStreamEvent>(replay = 1, extraBufferCapacity = 16)
    var lastRequestedSymbol: String? = null
    var lastMultiplierFlow: StateFlow<OrderBookMultiplier>? = null
    var pairAvailable: Boolean = true
    var availabilityCalls: Int = 0
    var pendingAvailability: CompletableDeferred<Boolean>? = null

    override suspend fun isPairAvailable(coinSymbol: String): Boolean {
        availabilityCalls++
        return pendingAvailability?.await() ?: pairAvailable
    }

    override fun observeOrderBook(
        coinSymbol: String,
        multiplier: StateFlow<OrderBookMultiplier>
    ): Flow<OrderBookStreamEvent> {
        lastRequestedSymbol = coinSymbol
        lastMultiplierFlow = multiplier
        return eventsFlow
    }
}

private class FakeDetailCryptoAiAnalyzer : CryptoAiAnalyzer {
    var lastChartRequest: AiChartAnalysisRequest? = null
    var chartCallCount: Int = 0
    var partialReport: AiChartAnalysisReport? = null
    var chartResult: Result<AiChartAnalysisReport> = Result.success(
        AiChartAnalysisReport(
            headline = "Estrutura de alta",
            trendBias = AiTrendBias.BULLISH,
            markdown = "## Resumo\nPreço consolidando acima do suporte imediato em `$480.00`.",
            dayTradePrompt = "Pretende fazer um day trade com BTC agora?"
        )
    )

    var lastDayTradeRequest: AiDayTradeAnalysisRequest? = null
    var dayTradeCallCount: Int = 0
    var dayTradeResult: Result<AiFollowUpAnswer> = Result.success(
        AiFollowUpAnswer(
            markdown = "## Plano de Day Trade\n- Entrada: `\$500.00`\n- Stop-Loss: `\$490.00`",
            suggestedQuestions = listOf("Onde proteger o lucro?"),
            dayTradeVerdict = AiDayTradeVerdict.PASS,
            groundingSources = listOf(
                AiGroundingSource(
                    title = "Bitcoin News",
                    uri = "https://example.com/btc",
                    domain = "example.com"
                )
            ),
            searchQueries = listOf("Bitcoin news today")
        )
    )

    override suspend fun analyzeChart(request: AiChartAnalysisRequest): AiChartAnalysisReport {
        chartCallCount++
        lastChartRequest = request
        return chartResult.getOrThrow()
    }

    override fun analyzeChartStream(
        request: AiChartAnalysisRequest
    ): Flow<AiAnalysisStreamEvent<AiChartAnalysisReport>> = flow {
        chartCallCount++
        lastChartRequest = request
        partialReport?.let { emit(AiAnalysisStreamEvent.Partial(it)) }
        emit(AiAnalysisStreamEvent.Completed(chartResult.getOrThrow()))
    }

    override fun analyzeDayTradeStream(
        request: AiDayTradeAnalysisRequest
    ): Flow<AiAnalysisStreamEvent<AiFollowUpAnswer>> = flow {
        dayTradeCallCount++
        lastDayTradeRequest = request
        emit(AiAnalysisStreamEvent.Completed(dayTradeResult.getOrThrow()))
    }

    override suspend fun analyzePortfolio(request: AiPortfolioAnalysisRequest): AiPortfolioAnalysisReport =
        AiPortfolioAnalysisReport(
            headline = "Equilibrado",
            healthRating = AiPortfolioHealth.BALANCED,
            markdown = "## Resumo\nCarteira equilibrada."
        )
}

private class FakeDetailAiHistoryRepository : AiAnalysisHistoryRepository {
    var dayKey: String = "2026-12-01"
    private val chartEntries = MutableStateFlow<List<AiChartHistoryEntry>>(emptyList())
    private var nextId = 1L

    override fun currentDayKey(): String = dayKey

    override fun observeChartHistoryToday(coinId: String): Flow<List<AiChartHistoryEntry>> =
        chartEntries.map { list ->
            list.filter { it.coinId == coinId.lowercase() && it.dayKey == dayKey }
                .sortedByDescending { it.createdAtMillis }
        }

    override suspend fun getChartHistoryToday(coinId: String): List<AiChartHistoryEntry> =
        chartEntries.value.filter { it.coinId == coinId.lowercase() && it.dayKey == dayKey }
            .sortedByDescending { it.createdAtMillis }

    override suspend fun purgeExpiredChartHistory() {
        chartEntries.value = chartEntries.value.filter { it.dayKey == dayKey }
    }

    override suspend fun saveChartAnalysis(
        coinId: String,
        coinSymbol: String,
        timeframeLabel: String,
        chartTypeLabel: String,
        priceFormatted: String,
        report: AiChartAnalysisReport,
        createdAtMillis: Long
    ): AiChartHistoryEntry {
        val entry = AiChartHistoryEntry(
            id = nextId++,
            coinId = coinId.lowercase(),
            coinSymbol = coinSymbol.uppercase(),
            timeframeLabel = timeframeLabel,
            chartTypeLabel = chartTypeLabel,
            priceFormatted = priceFormatted,
            createdAtMillis = createdAtMillis,
            dayKey = dayKey,
            report = report
        )
        chartEntries.value = listOf(entry) + chartEntries.value
        return entry
    }

    override suspend fun updateChartFollowUps(
        historyId: Long,
        followUpTurns: List<AiFollowUpTurn>
    ) {
        chartEntries.value = chartEntries.value.map { entry ->
            if (entry.id == historyId) entry.copy(followUpTurns = followUpTurns) else entry
        }
    }

    override fun observePortfolioHistory(): Flow<List<AiPortfolioHistoryEntry>> =
        MutableStateFlow(emptyList())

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
    ): AiPortfolioHistoryEntry = error("Not used in DetailViewModelTest")

    override suspend fun updatePortfolioFollowUps(
        historyId: Long,
        followUpTurns: List<AiFollowUpTurn>
    ) = Unit

    override suspend fun buildPortfolioHistoricalSummary(maxEntries: Int): List<String> = emptyList()
}

private class FakeDetailChartIndicatorLocalRepository : ChartIndicatorLocalRepository {
    val activeState = MutableStateFlow<PersistedChartIndicatorState?>(null)
    val profiles = MutableStateFlow<List<ChartIndicatorProfileRecord>>(emptyList())
    private var nextId = 1L
    private var clock = 1_000L

    override fun observeProfiles(): Flow<List<ChartIndicatorProfileRecord>> = profiles

    override suspend fun getActiveState(): PersistedChartIndicatorState? = activeState.value

    override suspend fun saveActiveState(state: PersistedChartIndicatorState) {
        activeState.value = state
    }

    override suspend fun saveNewProfile(
        name: String,
        setup: SavedChartIndicatorSetup
    ): SaveChartIndicatorProfileResult {
        val cleanName = name.trim().replace(Regex("\\s+"), " ").take(32)
        if (cleanName.isEmpty()) return SaveChartIndicatorProfileResult.EmptyName
        if (profiles.value.any { it.name.equals(cleanName, ignoreCase = true) }) {
            return SaveChartIndicatorProfileResult.DuplicateName
        }
        val now = ++clock
        val record = ChartIndicatorProfileRecord(
            id = nextId++,
            name = cleanName,
            setup = setup,
            createdAtMillis = now,
            updatedAtMillis = now
        )
        profiles.value = listOf(record) + profiles.value
        activeState.value = PersistedChartIndicatorState(setup = setup, activeProfileId = record.id)
        return SaveChartIndicatorProfileResult.Success(record)
    }

    override suspend fun updateProfile(
        profileId: Long,
        setup: SavedChartIndicatorSetup
    ): ChartIndicatorProfileRecord? {
        val existing = profiles.value.firstOrNull { it.id == profileId } ?: return null
        val updated = existing.copy(setup = setup, updatedAtMillis = ++clock)
        profiles.value = profiles.value.map { if (it.id == profileId) updated else it }
            .sortedByDescending { it.updatedAtMillis }
        activeState.value = PersistedChartIndicatorState(setup = setup, activeProfileId = profileId)
        return updated
    }

    override suspend fun selectProfile(profileId: Long): ChartIndicatorProfileRecord? {
        val existing = profiles.value.firstOrNull { it.id == profileId } ?: return null
        activeState.value = PersistedChartIndicatorState(setup = existing.setup, activeProfileId = existing.id)
        return existing
    }

    override suspend fun deleteProfile(profileId: Long) {
        profiles.value = profiles.value.filterNot { it.id == profileId }
        val current = activeState.value
        if (current != null && current.activeProfileId == profileId) {
            activeState.value = current.copy(activeProfileId = null)
        }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class DetailViewModelTest {
    private val userCase: DetailUseCase = mockk(relaxed = true)
    private val feedsUseCase: FeedsUseCase = mockk(relaxed = true)
    private lateinit var favoriteLocalRepository: FakeDetailFavoriteLocalRepository
    private lateinit var portfolioLocalRepository: FakeDetailPortfolioLocalRepository
    private lateinit var webSocketService: FakeCoinWebSocketService
    private lateinit var orderBookService: FakeCoinbaseOrderBookService
    private lateinit var aiAnalyzer: FakeDetailCryptoAiAnalyzer
    private lateinit var aiHistoryRepository: FakeDetailAiHistoryRepository
    private lateinit var chartIndicatorRepository: FakeDetailChartIndicatorLocalRepository

    private lateinit var viewModel: DetailViewModel

    @get:Rule
    val mainRule = MainDispatcherRule(UnconfinedTestDispatcher())

    @Before
    fun setup() {
        favoriteLocalRepository = FakeDetailFavoriteLocalRepository()
        portfolioLocalRepository = FakeDetailPortfolioLocalRepository()
        webSocketService = FakeCoinWebSocketService()
        orderBookService = FakeCoinbaseOrderBookService()
        aiAnalyzer = FakeDetailCryptoAiAnalyzer()
        aiHistoryRepository = FakeDetailAiHistoryRepository()
        chartIndicatorRepository = FakeDetailChartIndicatorLocalRepository()
        coEvery { feedsUseCase.getFeeds(any()) } returns Result.success(emptyList())
        viewModel = createViewModel()
    }

    private fun createViewModel(): DetailViewModel = DetailViewModel(
        useCase = userCase,
        feedsUseCase = feedsUseCase,
        favoriteLocalRepository = favoriteLocalRepository,
        portfolioLocalRepository = portfolioLocalRepository,
        webSocketService = webSocketService,
        orderBookService = orderBookService,
        aiAnalyzer = aiAnalyzer,
        aiHistoryRepository = aiHistoryRepository,
        portfolioCalculator = CoinDetailPortfolioCalculator(),
        chartIndicatorRepository = chartIndicatorRepository
    )

    @Test
    fun `Init ViewModel()`() {
        Assert.assertEquals(Loading, viewModel.detail.value)
        Assert.assertEquals(Loading, viewModel.chart.value)
    }

    @Test
    fun `WHEN getDetailById THEN return error`() = runBlocking {
        val id = "btc"
        coEvery {
            userCase.getDetailById(id)
        } returns Result.failure(IllegalAccessException())

        viewModel.getDetailById(id)

        viewModel.detail.test {
            Assert.assertEquals(Error, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `WHEN get getDetailById THEN return success`() = runBlocking {
        val id = "btc"
        val result = mockCoinDetailVOStub

        coEvery {
            userCase.getDetailById(id)
        } returns Result.success(result)

        viewModel.getDetailById(id)

        viewModel.detail.test {
            Assert.assertEquals(SuccessDetail(result), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `WHEN getChartDetailById THEN return error`() = runBlocking {
        val id = "btc"
        val days = DaysOfChart.DAY.value
        coEvery {
            userCase.getChartDetailById(id, days)
        } returns Result.failure(IllegalAccessException())

        viewModel.getChartById(id, days)

        viewModel.chart.test {
            Assert.assertEquals(Error, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `WHEN get getChartDetailById THEN return success`() = runBlocking {
        val id = "btc"
        val days = DaysOfChart.DAY.value
        val result = mockCoinChartDetailVOStub

        coEvery {
            userCase.getChartDetailById(id, days)
        } returns Result.success(result)

        viewModel.getChartById(id, days)

        viewModel.chart.test {
            Assert.assertEquals(SuccessChart(result), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `WHEN getInsightsByCoinId THEN return success`() = runBlocking {
        val coinId = "bitcoin"
        val insights = listOf(mockCoinInsightVOStub)

        coEvery {
            userCase.getInsightsByCoinId(coinId)
        } returns Result.success(insights)

        viewModel.handleIntent(DetailViewModel.DetailIntent.LoadInsights(coinId))

        viewModel.insights.test {
            Assert.assertEquals(SuccessInsights(insights), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `WHEN getInsightsByCoinId THEN return insights error`() = runBlocking {
        val coinId = "bitcoin"

        coEvery {
            userCase.getInsightsByCoinId(coinId)
        } returns Result.failure(IllegalStateException("Network failure"))

        viewModel.handleIntent(DetailViewModel.DetailIntent.LoadInsights(coinId))

        viewModel.insights.test {
            val state = awaitItem()
            Assert.assertTrue(state is InsightsError)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `WHEN ToggleFavorite intent THEN calls repository toggleFavorite and updates isFavorite`() = runBlocking {
        viewModel.isFavorite.test {
            Assert.assertFalse(awaitItem())
            viewModel.handleIntent(DetailViewModel.DetailIntent.ToggleFavorite("bitcoin"))
            Assert.assertEquals(listOf("bitcoin"), favoriteLocalRepository.toggledIds)
            Assert.assertTrue(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `WHEN coin has no portfolio transactions THEN portfolioInsight emits null`() = runBlocking {
        coEvery {
            userCase.getDetailById("bitcoin")
        } returns Result.success(mockCoinDetailVOStub.copy(rawPrice = 300000.0))

        viewModel.portfolioInsight.test {
            Assert.assertNull(awaitItem())
            viewModel.handleIntent(DetailViewModel.DetailIntent.LoadDetail("bitcoin"))
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `WHEN coin has portfolio transactions THEN portfolioInsight emits pnl and markers`() = runBlocking {
        coEvery {
            userCase.getDetailById("bitcoin")
        } returns Result.success(mockCoinDetailVOStub.copy(rawPrice = 150.0))

        portfolioLocalRepository.transactionsFlow.value = listOf(
            PortfolioTransactionRecord(
                id = 1L,
                coinId = "bitcoin",
                coinSymbol = "BTC",
                coinName = "Bitcoin",
                coinImageUrl = "",
                type = PortfolioTransactionType.BUY,
                quantity = 2.0,
                unitPrice = 100.0,
                timestamp = 1_700_000_000_000L
            )
        )

        viewModel.portfolioInsight.test {
            Assert.assertNull(awaitItem())
            viewModel.handleIntent(DetailViewModel.DetailIntent.LoadDetail("bitcoin"))
            val insight = expectMostRecentItem()
            Assert.assertNotNull(insight)
            Assert.assertEquals("BTC", insight!!.symbol)
            Assert.assertEquals(TrendColor.UP, insight.totalPnLTrend)
            Assert.assertEquals(1, insight.tradeMarkers.size)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `WHEN Refresh intent succeeds THEN reloads detail chart insights news and updates timestamp`() = runBlocking {
        val updatedDetail = mockCoinDetailVOStub.copy(name = "Bitcoin", price = "R$ 550.000,00")
        coEvery { userCase.getDetailById("bitcoin") } returns Result.success(updatedDetail)
        coEvery { userCase.getChartDetailById("bitcoin", 7) } returns Result.success(mockCoinChartDetailVOStub)
        coEvery { userCase.getInsightsByCoinId("bitcoin") } returns Result.success(listOf(mockCoinInsightVOStub))
        coEvery { feedsUseCase.getFeeds("Bitcoin") } returns Result.success(emptyList())

        viewModel.handleIntent(DetailViewModel.DetailIntent.Refresh("bitcoin", days = 7))

        Assert.assertFalse(viewModel.isRefreshing.value)
        Assert.assertEquals(SuccessDetail(updatedDetail), viewModel.detail.value)
        Assert.assertEquals(SuccessChart(mockCoinChartDetailVOStub, days = 7), viewModel.chart.value)
        Assert.assertEquals(SuccessInsights(listOf(mockCoinInsightVOStub)), viewModel.insights.value)
        Assert.assertNotNull(viewModel.lastUpdatedAtMillis.value)
        Assert.assertNull(viewModel.refreshErrorMessage.value)
    }

    @Test
    fun `WHEN Refresh intent fails after SuccessDetail THEN keeps existing detail and emits refresh error`() = runBlocking {
        val initialDetail = mockCoinDetailVOStub.copy(name = "Bitcoin")
        coEvery { userCase.getDetailById("bitcoin") } returns Result.success(initialDetail)
        viewModel.handleIntent(DetailViewModel.DetailIntent.LoadDetail("bitcoin"))

        coEvery { userCase.getDetailById("bitcoin") } returns Result.failure(RuntimeException("timeout"))
        coEvery { userCase.getChartDetailById("bitcoin", 1) } returns Result.failure(RuntimeException("timeout"))
        coEvery { userCase.getInsightsByCoinId("bitcoin") } returns Result.failure(RuntimeException("timeout"))

        viewModel.handleIntent(DetailViewModel.DetailIntent.Refresh("bitcoin", days = 1))

        Assert.assertFalse(viewModel.isRefreshing.value)
        Assert.assertEquals(SuccessDetail(initialDetail), viewModel.detail.value)
        Assert.assertNotNull(viewModel.refreshErrorMessage.value)

        viewModel.consumeRefreshErrorMessage()
        Assert.assertNull(viewModel.refreshErrorMessage.value)
    }

    @Test
    fun `WHEN ToggleRealTime enabled THEN validates tick updates price 24h change timestamp and chart`() = runBlocking {
        val initialDetail = mockCoinDetailVOStub.copy(
            symbol = "BTC",
            rawPrice = 500.0,
            priceChangePercentageList = listOf(
                CoinDetailPricePercentageVO("1D", "+1,0%", TrendColor.UP)
            ),
            trendColor = TrendColor.UP
        )
        val initialChart = CoinChartDetailVO(
            chartData = listOf(
                DataPoint("May 21", 490.0, "10:00", "$490.00", timestampMillis = 1_700_000_000_000L)
            )
        )
        coEvery { userCase.getDetailById("bitcoin") } returns Result.success(initialDetail)
        coEvery { userCase.getChartDetailById("bitcoin", 1) } returns Result.success(initialChart)

        viewModel.handleIntent(DetailViewModel.DetailIntent.LoadDetail("bitcoin"))
        viewModel.handleIntent(DetailViewModel.DetailIntent.LoadChart("bitcoin", 1))
        viewModel.handleIntent(DetailViewModel.DetailIntent.ToggleRealTime(true, "bitcoin", "BTC"))

        Assert.assertTrue(viewModel.isRealTimeActive.value)
        Assert.assertEquals("bitcoin", webSocketService.lastRequestedCoinId)
        Assert.assertEquals("BTC", webSocketService.lastRequestedSymbol)

        val liveTimestamp = 1_700_000_060_000L
        webSocketService.ticksFlow.tryEmit(
            LivePriceTick(
                coinId = "bitcoin",
                vsCurrency = "usd",
                price = 525.75,
                change24h = -2.5,
                timestampMillis = liveTimestamp,
                source = LivePriceSource.WEBSOCKET
            )
        )

        val updatedDetail = (viewModel.detail.value as SuccessDetail).coin
        Assert.assertEquals(525.75, updatedDetail.rawPrice, 0.0001)
        Assert.assertEquals(525.75.formatLivePrice(Locale.US), updatedDetail.price)
        Assert.assertEquals(TrendColor.DOWN, updatedDetail.trendColor)
        Assert.assertEquals(TrendColor.DOWN, updatedDetail.priceChangePercentageList.first().trendColor)
        Assert.assertEquals(-2.5, updatedDetail.priceChangePercentageList.first().rawPercentage!!, 0.0001)
        Assert.assertEquals(liveTimestamp, viewModel.lastUpdatedAtMillis.value)

        val updatedChart = (viewModel.chart.value as SuccessChart).chart.chartData
        Assert.assertEquals(2, updatedChart.size)
        Assert.assertEquals(525.75, updatedChart.last().y, 0.0001)
        Assert.assertEquals(liveTimestamp, updatedChart.last().timestampMillis)

        viewModel.handleIntent(DetailViewModel.DetailIntent.ToggleRealTime(false, "bitcoin"))
        Assert.assertFalse(viewModel.isRealTimeActive.value)
    }

    @Test
    fun `WHEN chart is Error and ToggleRealTime receives candle batch THEN bootstraps live 5m chart`() = runBlocking {
        coEvery { userCase.getDetailById("bitcoin") } returns Result.success(mockCoinDetailVOStub.copy(symbol = "BTC"))
        coEvery { userCase.getChartDetailById("bitcoin", 1) } returns Result.failure(RuntimeException("429"))

        viewModel.handleIntent(DetailViewModel.DetailIntent.LoadDetail("bitcoin"))
        viewModel.handleIntent(DetailViewModel.DetailIntent.LoadChart("bitcoin", 1))
        Assert.assertEquals(Error, viewModel.chart.value)

        viewModel.handleIntent(DetailViewModel.DetailIntent.ToggleRealTime(true, "bitcoin", "BTC"))
        val bucketStart = 1_764_150_000_000L
        webSocketService.candleBatchesFlow.tryEmit(
            listOf(
                LiveCandleTick("bitcoin", "usd", bucketStart, 500.0, 510.0, 495.0, 508.0, 12.0),
                LiveCandleTick("bitcoin", "usd", bucketStart + 300_000L, 508.0, 520.0, 505.0, 518.0, 15.0)
            )
        )

        val chartState = viewModel.chart.value as SuccessChart
        Assert.assertEquals(2, chartState.chart.chartData.size)
        Assert.assertEquals(508.0, chartState.chart.chartData[0].y, 0.01)
        Assert.assertEquals(518.0, chartState.chart.chartData[1].y, 0.01)
        Assert.assertEquals(508.0, chartState.chart.chartData[1].open!!, 0.01)

        viewModel.handleIntent(DetailViewModel.DetailIntent.ToggleRealTime(false, "bitcoin"))
    }

    @Test
    fun `WHEN ToggleRealTime receives invalid or mismatched ticks THEN ignores them`() = runBlocking {
        val initialDetail = mockCoinDetailVOStub.copy(price = "$100.00", rawPrice = 100.0)
        coEvery { userCase.getDetailById("bitcoin") } returns Result.success(initialDetail)
        viewModel.handleIntent(DetailViewModel.DetailIntent.LoadDetail("bitcoin"))
        viewModel.handleIntent(DetailViewModel.DetailIntent.ToggleRealTime(true, "bitcoin"))

        // Invalid NaN, <= 0, wrong coin, wrong currency
        webSocketService.ticksFlow.tryEmit(LivePriceTick("bitcoin", "usd", Double.NaN))
        webSocketService.ticksFlow.tryEmit(LivePriceTick("bitcoin", "usd", -10.0))
        webSocketService.ticksFlow.tryEmit(LivePriceTick("ethereum", "usd", 3000.0))
        webSocketService.ticksFlow.tryEmit(LivePriceTick("bitcoin", "eur", 90000.0))

        val detailAfter = (viewModel.detail.value as SuccessDetail).coin
        Assert.assertEquals(100.0, detailAfter.rawPrice, 0.0001)
        Assert.assertEquals("$100.00", detailAfter.price)
    }

    @Test
    fun `WHEN validateAndFormatLiveTick formats sub-dollar price THEN preserves small-cap precision`() {
        val tick = LivePriceTick(
            coinId = "shiba-inu",
            vsCurrency = "usd",
            price = 0.00001425,
            change24h = 4.2,
            timestampMillis = 1_700_000_000_000L
        )

        val validated = viewModel.validateAndFormatLiveTick(
            tick = tick,
            expectedCoinId = "shiba-inu",
            expectedVsCurrency = "usd",
            locale = Locale.US,
            contentLocale = Locale.US
        )

        Assert.assertNotNull(validated)
        Assert.assertEquals("$0.00001425", validated!!.formattedPrice)
        Assert.assertEquals("+4.2%", validated.formattedChange24h)
    }

    @Test
    fun `WHEN LoadChart intent is dispatched while RT active THEN keeps RT mode active`() = runBlocking {
        coEvery { userCase.getDetailById("bitcoin") } returns Result.success(mockCoinDetailVOStub)
        coEvery { userCase.getChartDetailById("bitcoin", 7) } returns Result.success(mockCoinChartDetailVOStub)

        viewModel.handleIntent(DetailViewModel.DetailIntent.LoadDetail("bitcoin"))
        viewModel.handleIntent(DetailViewModel.DetailIntent.ToggleRealTime(true, "bitcoin"))
        Assert.assertTrue(viewModel.isRealTimeActive.value)

        viewModel.handleIntent(DetailViewModel.DetailIntent.LoadChart("bitcoin", 7))
        Assert.assertTrue(viewModel.isRealTimeActive.value)
    }

    @Test
    fun `WHEN coin loads THEN orderBook starts Collapsed and shows Loading before Visible on expand`() = runBlocking {
        coEvery {
            userCase.getDetailById("bitcoin")
        } returns Result.success(mockCoinDetailVOStub.copy(symbol = "btc"))

        val sampleSnapshot = OrderBookSnapshotVO(
            pairSymbol = "BTC-USD",
            bids = listOf(OrderBookEntryVO(65000.0, "$65,000.00", 1.0, "1.000", 1.0, 1.0f)),
            asks = listOf(OrderBookEntryVO(65010.0, "$65,010.00", 0.5, "0.5000", 0.5, 0.5f)),
            spreadAbsolute = 10.0,
            spreadAbsoluteFormatted = "$10.00",
            spreadPercentageFormatted = "0.02%",
            isLive = true
        )

        val expectedPair = "BTC-${currentVsCurrency().uppercase(Locale.US)}"
        viewModel.orderBookState.test {
            Assert.assertEquals(OrderBookUiState.Hidden, awaitItem())

            viewModel.handleIntent(DetailViewModel.DetailIntent.LoadDetail("bitcoin"))
            Assert.assertEquals(OrderBookUiState.Collapsed(expectedPair), awaitItem())

            viewModel.handleIntent(DetailViewModel.DetailIntent.ToggleOrderBookExpanded(true))
            Assert.assertEquals(OrderBookUiState.Loading(expectedPair), awaitItem())
            Assert.assertEquals("BTC", orderBookService.lastRequestedSymbol)
            Assert.assertEquals(OrderBookMultiplier.DEFAULT, orderBookService.lastMultiplierFlow?.value)

            viewModel.handleIntent(DetailViewModel.DetailIntent.SelectOrderBookMultiplier(OrderBookMultiplier.X100))
            Assert.assertEquals(OrderBookMultiplier.X100, orderBookService.lastMultiplierFlow?.value)

            orderBookService.eventsFlow.tryEmit(OrderBookStreamEvent.Snapshot(sampleSnapshot))
            val visible = awaitItem()
            Assert.assertTrue(visible is OrderBookUiState.Visible)
            Assert.assertEquals("BTC-USD", (visible as OrderBookUiState.Visible).snapshot.pairSymbol)

            orderBookService.eventsFlow.tryEmit(OrderBookStreamEvent.Unavailable)
            Assert.assertEquals(OrderBookUiState.Hidden, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `WHEN pair is not available on Coinbase THEN orderBookState remains Hidden`() = runBlocking {
        orderBookService.pairAvailable = false
        coEvery {
            userCase.getDetailById("unlisted")
        } returns Result.success(mockCoinDetailVOStub.copy(symbol = "xyz"))

        viewModel.orderBookState.test {
            Assert.assertEquals(OrderBookUiState.Hidden, awaitItem())
            viewModel.handleIntent(DetailViewModel.DetailIntent.LoadDetail("unlisted"))
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `WHEN LoadDetail runs THEN detail remains Loading until sequential order book check completes`() = runBlocking {
        val availabilityGate = CompletableDeferred<Boolean>()
        orderBookService.pendingAvailability = availabilityGate
        val detailResult = mockCoinDetailVOStub.copy(symbol = "btc")
        coEvery { userCase.getDetailById("bitcoin") } returns Result.success(detailResult)

        viewModel.orderBookState.test {
            Assert.assertEquals(OrderBookUiState.Hidden, awaitItem())

            viewModel.handleIntent(DetailViewModel.DetailIntent.LoadDetail("bitcoin"))

            Assert.assertEquals(Loading, viewModel.detail.value)
            Assert.assertEquals(1, orderBookService.availabilityCalls)

            availabilityGate.complete(true)

            val expectedPair = "BTC-${currentVsCurrency().uppercase(Locale.US)}"
            Assert.assertEquals(SuccessDetail(detailResult), viewModel.detail.value)
            Assert.assertEquals(OrderBookUiState.Collapsed(expectedPair), awaitItem())

            viewModel.handleIntent(DetailViewModel.DetailIntent.ToggleOrderBookExpanded(true))
            Assert.assertEquals(OrderBookUiState.Loading(expectedPair), awaitItem())
            Assert.assertEquals(1, orderBookService.availabilityCalls)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `WHEN AnalyzeChartWithAi succeeds THEN emits Success immediately, saves to today history, and reuses cache on reopen`() = runTest {
        val sampleChart = CoinChartDetailVO(
            chartData = listOf(
                DataPoint("May 21", 480.0, "10:00", "$480.00", timestampMillis = 1_700_000_000_000L),
                DataPoint("May 22", 500.0, "10:00", "$500.00", timestampMillis = 1_700_086_400_000L)
            )
        )
        coEvery { userCase.getDetailById("bitcoin") } returns Result.success(
            mockCoinDetailVOStub.copy(name = "Bitcoin", symbol = "btc", price = "$500.00", rawPrice = 500.0)
        )
        coEvery { userCase.getChartDetailById("bitcoin", 7) } returns Result.success(sampleChart)

        viewModel.handleIntent(DetailViewModel.DetailIntent.LoadDetail("bitcoin"))
        viewModel.handleIntent(DetailViewModel.DetailIntent.LoadChart("bitcoin", 7))
        viewModel.handleIntent(DetailViewModel.DetailIntent.AnalyzeChartWithAi(isBarChart = false))
        advanceUntilIdle()

        val firstState = viewModel.aiChartAnalysis.value
        Assert.assertTrue(firstState is AiAnalysisUiState.Success)
        Assert.assertFalse((firstState as AiAnalysisUiState.Success).fromCache)
        Assert.assertEquals(1, aiAnalyzer.chartCallCount)
        Assert.assertEquals("Bitcoin", aiAnalyzer.lastChartRequest?.coinName)
        Assert.assertEquals("7D", aiAnalyzer.lastChartRequest?.timeframeLabel)
        Assert.assertEquals(2, aiAnalyzer.lastChartRequest?.chartPointsCount)

        // Reopening within the same day reuses saved cache with 0 extra AI calls
        viewModel.handleIntent(DetailViewModel.DetailIntent.AnalyzeChartWithAi(isBarChart = false, forceRefresh = false))
        advanceUntilIdle()
        val cachedState = viewModel.aiChartAnalysis.value
        Assert.assertTrue(cachedState is AiAnalysisUiState.Success)
        Assert.assertTrue((cachedState as AiAnalysisUiState.Success).fromCache)
        Assert.assertEquals(1, aiAnalyzer.chartCallCount)

        // Explicit re-analysis calls AI again and appends to today's history
        aiAnalyzer.chartResult = Result.success(
            aiAnalyzer.chartResult.getOrThrow().copy(headline = "Nova leitura atualizada")
        )
        viewModel.handleIntent(DetailViewModel.DetailIntent.AnalyzeChartWithAi(isBarChart = false, forceRefresh = true))
        advanceUntilIdle()
        val refreshedState = viewModel.aiChartAnalysis.value as AiAnalysisUiState.Success
        Assert.assertFalse(refreshedState.fromCache)
        Assert.assertEquals("Nova leitura atualizada", refreshedState.data.headline)
        Assert.assertEquals(2, aiAnalyzer.chartCallCount)

        // Selecting an older history item displays it immediately
        val todayHistory = aiHistoryRepository.getChartHistoryToday("bitcoin")
        Assert.assertEquals(2, todayHistory.size)
        val oldestId = todayHistory.last().id
        viewModel.handleIntent(DetailViewModel.DetailIntent.SelectChartHistory(oldestId))
        advanceUntilIdle()
        val selectedState = viewModel.aiChartAnalysis.value as AiAnalysisUiState.Success
        Assert.assertEquals("Estrutura de alta", selectedState.data.headline)
        Assert.assertEquals(oldestId, viewModel.selectedChartHistoryId.value)
    }

    @Test
    fun `WHEN AnalyzeChartWithAi fails THEN propagates authentic Error message immediately`() = runTest {
        val sampleChart = CoinChartDetailVO(
            chartData = listOf(
                DataPoint("May 21", 480.0, "10:00", "$480.00", timestampMillis = 1_700_000_000_000L),
                DataPoint("May 22", 500.0, "10:00", "$500.00", timestampMillis = 1_700_086_400_000L)
            )
        )
        coEvery { userCase.getDetailById("bitcoin") } returns Result.success(mockCoinDetailVOStub)
        coEvery { userCase.getChartDetailById("bitcoin", 1) } returns Result.success(sampleChart)
        aiAnalyzer.chartResult = Result.failure(IllegalStateException("App Check attestation failed"))

        viewModel.handleIntent(DetailViewModel.DetailIntent.LoadDetail("bitcoin"))
        viewModel.handleIntent(DetailViewModel.DetailIntent.LoadChart("bitcoin", 1))
        viewModel.handleIntent(DetailViewModel.DetailIntent.AnalyzeChartWithAi(isBarChart = true))
        advanceUntilIdle()

        val state = viewModel.aiChartAnalysis.value
        Assert.assertTrue(state is AiAnalysisUiState.Error)
        Assert.assertEquals("App Check attestation failed", (state as AiAnalysisUiState.Error).message)
    }

    @Test
    fun `WHEN AskChartFollowUp succeeds THEN appends turn with conversation history and clears on re-analysis`() = runTest {
        val sampleChart = CoinChartDetailVO(
            chartData = listOf(
                DataPoint("May 21", 480.0, "10:00", "$480.00", timestampMillis = 1_700_000_000_000L),
                DataPoint("May 22", 500.0, "10:00", "$500.00", timestampMillis = 1_700_086_400_000L)
            )
        )
        coEvery { userCase.getDetailById("bitcoin") } returns Result.success(
            mockCoinDetailVOStub.copy(name = "Bitcoin", symbol = "btc", price = "$500.00", rawPrice = 500.0)
        )
        coEvery { userCase.getChartDetailById("bitcoin", 7) } returns Result.success(sampleChart)

        viewModel.handleIntent(DetailViewModel.DetailIntent.LoadDetail("bitcoin"))
        viewModel.handleIntent(DetailViewModel.DetailIntent.LoadChart("bitcoin", 7))
        viewModel.handleIntent(DetailViewModel.DetailIntent.AnalyzeChartWithAi(isBarChart = false))
        advanceUntilIdle()

        viewModel.handleIntent(
            DetailViewModel.DetailIntent.AskChartFollowUp("O que invalida esse suporte?")
        )
        advanceUntilIdle()

        val turns = viewModel.aiChartFollowUps.value
        Assert.assertEquals(1, turns.size)
        Assert.assertEquals("O que invalida esse suporte?", turns[0].question)
        Assert.assertFalse(turns[0].isStreaming)
        Assert.assertNull(turns[0].errorMessage)
        Assert.assertTrue(turns[0].answerMarkdown.isNotBlank())
        Assert.assertEquals("O que invalida esse suporte?", aiAnalyzer.lastChartRequest?.followUpQuestion)
        Assert.assertTrue(aiAnalyzer.lastChartRequest?.conversationHistory.orEmpty().contains("Estrutura de alta"))

        // Re-analyzing resets previous follow-up turns
        viewModel.handleIntent(DetailViewModel.DetailIntent.AnalyzeChartWithAi(isBarChart = false, forceRefresh = true))
        advanceUntilIdle()
        Assert.assertTrue(viewModel.aiChartFollowUps.value.isEmpty())
    }

    @Test
    fun `WHEN switching to a different chart timeframe THEN AnalyzeChartWithAi runs a new analysis instead of opening another timeframe history`() = runTest {
        val sampleChart = CoinChartDetailVO(
            chartData = listOf(
                DataPoint("May 21", 480.0, "10:00", "$480.00", timestampMillis = 1_700_000_000_000L),
                DataPoint("May 22", 500.0, "10:00", "$500.00", timestampMillis = 1_700_086_400_000L)
            )
        )
        coEvery { userCase.getDetailById("bitcoin") } returns Result.success(
            mockCoinDetailVOStub.copy(name = "Bitcoin", symbol = "btc", price = "$500.00", rawPrice = 500.0)
        )
        coEvery { userCase.getChartDetailById("bitcoin", 7) } returns Result.success(sampleChart)
        coEvery { userCase.getChartDetailById("bitcoin", 30) } returns Result.success(sampleChart)

        // 1. Analyze 7D -> calls AI once and saves 7D history
        aiAnalyzer.chartResult = Result.success(
            aiAnalyzer.chartResult.getOrThrow().copy(headline = "Leitura 7D")
        )
        viewModel.handleIntent(DetailViewModel.DetailIntent.LoadDetail("bitcoin"))
        viewModel.handleIntent(DetailViewModel.DetailIntent.LoadChart("bitcoin", 7))
        viewModel.handleIntent(DetailViewModel.DetailIntent.AnalyzeChartWithAi(isBarChart = false))
        advanceUntilIdle()

        Assert.assertEquals(1, aiAnalyzer.chartCallCount)
        Assert.assertEquals("7D", aiAnalyzer.lastChartRequest?.timeframeLabel)
        Assert.assertEquals("Leitura 7D", (viewModel.aiChartAnalysis.value as AiAnalysisUiState.Success).data.headline)

        // 2. Switch to 30D -> must NOT reuse 7D history; must trigger a new AI analysis for 30D
        aiAnalyzer.chartResult = Result.success(
            aiAnalyzer.chartResult.getOrThrow().copy(headline = "Leitura 30D")
        )
        viewModel.handleIntent(DetailViewModel.DetailIntent.LoadChart("bitcoin", 30))
        viewModel.handleIntent(DetailViewModel.DetailIntent.AnalyzeChartWithAi(isBarChart = false))
        advanceUntilIdle()

        val state30d = viewModel.aiChartAnalysis.value as AiAnalysisUiState.Success
        Assert.assertFalse(state30d.fromCache)
        Assert.assertEquals("Leitura 30D", state30d.data.headline)
        Assert.assertEquals(2, aiAnalyzer.chartCallCount)
        Assert.assertEquals("30D", aiAnalyzer.lastChartRequest?.timeframeLabel)

        // 3. Switch back to 7D -> reuses existing 7D history for the same coin with 0 extra AI calls
        viewModel.handleIntent(DetailViewModel.DetailIntent.LoadChart("bitcoin", 7))
        viewModel.handleIntent(DetailViewModel.DetailIntent.AnalyzeChartWithAi(isBarChart = false))
        advanceUntilIdle()

        val cached7d = viewModel.aiChartAnalysis.value as AiAnalysisUiState.Success
        Assert.assertTrue(cached7d.fromCache)
        Assert.assertEquals("Leitura 7D", cached7d.data.headline)
        Assert.assertEquals(2, aiAnalyzer.chartCallCount)
    }

    @Test
    fun `WHEN Day Trade setup inputs change THEN validates capital, risk limits, and loss preview`() = runTest {
        val sampleChart = CoinChartDetailVO(
            chartData = listOf(
                DataPoint("May 21", 480.0, "10:00", "$480.00", timestampMillis = 1_700_000_000_000L),
                DataPoint("May 22", 500.0, "10:00", "$500.00", timestampMillis = 1_700_086_400_000L)
            )
        )
        coEvery { userCase.getDetailById("bitcoin") } returns Result.success(mockCoinDetailVOStub)
        coEvery { userCase.getChartDetailById("bitcoin", 1) } returns Result.success(sampleChart)

        viewModel.handleIntent(DetailViewModel.DetailIntent.LoadDetail("bitcoin"))
        viewModel.handleIntent(DetailViewModel.DetailIntent.LoadChart("bitcoin", 1))
        viewModel.handleIntent(DetailViewModel.DetailIntent.AnalyzeChartWithAi(isBarChart = true))
        advanceUntilIdle()

        viewModel.handleIntent(DetailViewModel.DetailIntent.OpenDayTradeSetup)
        Assert.assertTrue(viewModel.dayTradeSetupState.value.isVisible)
        Assert.assertFalse(viewModel.dayTradeSetupState.value.canSubmit)

        // Capital = 0 -> invalid
        viewModel.handleIntent(DetailViewModel.DetailIntent.UpdateDayTradeCapital("0"))
        Assert.assertFalse(viewModel.dayTradeSetupState.value.canSubmit)
        Assert.assertNotNull(viewModel.dayTradeSetupState.value.validationError)

        // Valid capital + 2% risk -> canSubmit = true and preview populated
        viewModel.handleIntent(DetailViewModel.DetailIntent.UpdateDayTradeCapital("2000"))
        viewModel.handleIntent(DetailViewModel.DetailIntent.UpdateDayTradeRisk("2"))
        Assert.assertTrue(viewModel.dayTradeSetupState.value.canSubmit)
        Assert.assertNull(viewModel.dayTradeSetupState.value.validationError)
        Assert.assertNotNull(viewModel.dayTradeSetupState.value.estimatedLossText)

        // Switching to fixed mode converts 2% of 2000 -> 40; exceeding capital fails validation
        viewModel.handleIntent(DetailViewModel.DetailIntent.SelectDayTradeRiskMode(isPercent = false))
        Assert.assertFalse(viewModel.dayTradeSetupState.value.isPercentRiskMode)
        Assert.assertEquals("40", viewModel.dayTradeSetupState.value.riskInput)

        viewModel.handleIntent(DetailViewModel.DetailIntent.UpdateDayTradeRisk("2500"))
        Assert.assertFalse(viewModel.dayTradeSetupState.value.canSubmit)
        Assert.assertNotNull(viewModel.dayTradeSetupState.value.validationError)
    }

    @Test
    fun `WHEN SubmitDayTradeAnalysis runs THEN sends budget, risk, news feed to Day Trade model and propagates verdict and sources`() = runTest {
        val sampleChart = CoinChartDetailVO(
            chartData = listOf(
                DataPoint("May 21", 480.0, "10:00", "$480.00", timestampMillis = 1_700_000_000_000L),
                DataPoint("May 22", 500.0, "10:00", "$500.00", timestampMillis = 1_700_086_400_000L)
            )
        )
        val newsList = listOf(
            ArticleVO(
                author = "Desk",
                title = "Bitcoin ETF inflows accelerate ahead of Fed minutes",
                description = "Institutional demand supports intraday breakout.",
                url = "https://news.example.com/etf",
                urlToImage = "",
                publishedAt = "2026-12-01T14:00:00Z",
                content = ""
            )
        )
        coEvery { userCase.getDetailById("bitcoin") } returns Result.success(
            mockCoinDetailVOStub.copy(name = "Bitcoin", symbol = "btc", price = "$500.00", rawPrice = 500.0)
        )
        coEvery { userCase.getChartDetailById("bitcoin", 1) } returns Result.success(sampleChart)
        coEvery { userCase.getChartDetailById("bitcoin", 7) } returns Result.success(sampleChart)
        coEvery { feedsUseCase.getFeeds("Bitcoin") } returns Result.success(newsList)

        viewModel.handleIntent(DetailViewModel.DetailIntent.LoadDetail("bitcoin"))
        viewModel.handleIntent(DetailViewModel.DetailIntent.LoadChart("bitcoin", 1))
        viewModel.handleIntent(DetailViewModel.DetailIntent.LoadNews("Bitcoin"))
        viewModel.handleIntent(DetailViewModel.DetailIntent.AnalyzeChartWithAi(isBarChart = true))
        advanceUntilIdle()

        viewModel.handleIntent(DetailViewModel.DetailIntent.OpenDayTradeSetup)
        viewModel.handleIntent(DetailViewModel.DetailIntent.SelectDayTradeDirection(isLong = false))
        viewModel.handleIntent(DetailViewModel.DetailIntent.UpdateDayTradeCapital("1000"))
        viewModel.handleIntent(DetailViewModel.DetailIntent.UpdateDayTradeRisk("2"))
        viewModel.handleIntent(DetailViewModel.DetailIntent.SubmitDayTradeAnalysis)
        advanceUntilIdle()

        Assert.assertFalse(viewModel.dayTradeSetupState.value.isVisible)
        Assert.assertEquals(1, aiAnalyzer.dayTradeCallCount)
        val dtRequest = aiAnalyzer.lastDayTradeRequest
        Assert.assertNotNull(dtRequest)
        Assert.assertEquals(1000.0, dtRequest!!.capitalAmount, 0.001)
        Assert.assertEquals(20.0, dtRequest.maxRiskAmount, 0.001)
        Assert.assertTrue(dtRequest.tradeDirection.contains("Short"))
        Assert.assertTrue(dtRequest.recentNewsSummary.any { it.contains("Bitcoin ETF inflows") })

        val turns = viewModel.aiChartFollowUps.value
        Assert.assertEquals(1, turns.size)
        Assert.assertEquals(AiDayTradeVerdict.PASS, turns[0].dayTradeVerdict)
        Assert.assertEquals(1, turns[0].groundingSources.size)
        Assert.assertEquals("example.com", turns[0].groundingSources[0].domain)
        Assert.assertFalse(turns[0].isStreaming)
        Assert.assertNull(turns[0].errorMessage)

        // Switching timeframe clears Day Trade setup and follow-ups
        viewModel.handleIntent(DetailViewModel.DetailIntent.LoadChart("bitcoin", 7))
        Assert.assertTrue(viewModel.aiChartFollowUps.value.isEmpty())
        Assert.assertFalse(viewModel.dayTradeSetupState.value.isVisible)
    }

    @Test
    fun `WHEN chart follow-up and Day Trade complete THEN persist in history and restore on reopen without turn ID collision`() = runTest {
        val sampleChart = CoinChartDetailVO(
            chartData = listOf(
                DataPoint("May 21", 480.0, "10:00", "$480.00", timestampMillis = 1_700_000_000_000L),
                DataPoint("May 22", 500.0, "10:00", "$500.00", timestampMillis = 1_700_086_400_000L)
            )
        )
        coEvery { userCase.getDetailById("bitcoin") } returns Result.success(
            mockCoinDetailVOStub.copy(name = "Bitcoin", symbol = "btc", price = "$500.00", rawPrice = 500.0)
        )
        coEvery { userCase.getChartDetailById("bitcoin", 1) } returns Result.success(sampleChart)
        coEvery { feedsUseCase.getFeeds("Bitcoin") } returns Result.success(emptyList())

        viewModel.handleIntent(DetailViewModel.DetailIntent.LoadDetail("bitcoin"))
        viewModel.handleIntent(DetailViewModel.DetailIntent.LoadChart("bitcoin", 1))
        viewModel.handleIntent(DetailViewModel.DetailIntent.AnalyzeChartWithAi(isBarChart = false))
        advanceUntilIdle()

        val firstHistoryId = viewModel.selectedChartHistoryId.value
        Assert.assertNotNull(firstHistoryId)

        viewModel.handleIntent(DetailViewModel.DetailIntent.AskChartFollowUp("Qual o suporte principal?"))
        advanceUntilIdle()

        viewModel.handleIntent(DetailViewModel.DetailIntent.OpenDayTradeSetup)
        viewModel.handleIntent(DetailViewModel.DetailIntent.UpdateDayTradeCapital("1000"))
        viewModel.handleIntent(DetailViewModel.DetailIntent.UpdateDayTradeRisk("2"))
        viewModel.handleIntent(DetailViewModel.DetailIntent.SubmitDayTradeAnalysis)
        advanceUntilIdle()

        Assert.assertEquals(2, viewModel.aiChartFollowUps.value.size)

        // Dismiss sheet and reopen from cached history
        viewModel.handleIntent(DetailViewModel.DetailIntent.ClearChartAiAnalysis)
        Assert.assertTrue(viewModel.aiChartFollowUps.value.isEmpty())

        viewModel.handleIntent(DetailViewModel.DetailIntent.AnalyzeChartWithAi(isBarChart = false, forceRefresh = false))
        advanceUntilIdle()

        val restored = viewModel.aiChartFollowUps.value
        Assert.assertEquals(2, restored.size)
        Assert.assertEquals("Qual o suporte principal?", restored[0].question)
        Assert.assertEquals(AiDayTradeVerdict.PASS, restored[1].dayTradeVerdict)

        // Fresh ViewModel (simulating app restart) restores turns and appends a 3rd turn with unique ID
        val freshViewModel = DetailViewModel(
            useCase = userCase,
            feedsUseCase = feedsUseCase,
            favoriteLocalRepository = favoriteLocalRepository,
            portfolioLocalRepository = portfolioLocalRepository,
            portfolioCalculator = CoinDetailPortfolioCalculator(),
            webSocketService = webSocketService,
            orderBookService = orderBookService,
            aiAnalyzer = aiAnalyzer,
            aiHistoryRepository = aiHistoryRepository
        )
        freshViewModel.handleIntent(DetailViewModel.DetailIntent.LoadDetail("bitcoin"))
        freshViewModel.handleIntent(DetailViewModel.DetailIntent.LoadChart("bitcoin", 1))
        freshViewModel.handleIntent(DetailViewModel.DetailIntent.SelectChartHistory(firstHistoryId!!))
        advanceUntilIdle()

        Assert.assertEquals(2, freshViewModel.aiChartFollowUps.value.size)
        freshViewModel.handleIntent(DetailViewModel.DetailIntent.AskChartFollowUp("E a resistência?"))
        advanceUntilIdle()

        val afterThird = freshViewModel.aiChartFollowUps.value
        Assert.assertEquals(3, afterThird.size)
        Assert.assertEquals(3, afterThird.map { it.id }.toSet().size)
        Assert.assertEquals("E a resistência?", afterThird[2].question)
        Assert.assertEquals(3, aiHistoryRepository.getChartHistoryToday("bitcoin").single().followUpTurns.size)
    }

    @Test
    fun `WHEN chart indicators are toggled THEN starts disabled, switches exclusively, and toggles off cleanly`() = runTest {
        Assert.assertEquals(ChartOverlayIndicator.NONE, viewModel.activeChartIndicator.value)
        Assert.assertEquals(ChartIndicatorConfig(), viewModel.chartIndicatorConfig.value)
        Assert.assertFalse(viewModel.isIndicatorSettingsVisible.value)

        viewModel.handleIntent(DetailViewModel.DetailIntent.ToggleChartIndicator(ChartOverlayIndicator.MA))
        Assert.assertEquals(ChartOverlayIndicator.MA, viewModel.activeChartIndicator.value)

        viewModel.handleIntent(DetailViewModel.DetailIntent.ToggleChartIndicator(ChartOverlayIndicator.EMA))
        Assert.assertEquals(ChartOverlayIndicator.EMA, viewModel.activeChartIndicator.value)

        viewModel.handleIntent(DetailViewModel.DetailIntent.ToggleChartIndicator(ChartOverlayIndicator.BOLL))
        Assert.assertEquals(ChartOverlayIndicator.BOLL, viewModel.activeChartIndicator.value)

        // Tapping active indicator disables overlay
        viewModel.handleIntent(DetailViewModel.DetailIntent.ToggleChartIndicator(ChartOverlayIndicator.BOLL))
        Assert.assertEquals(ChartOverlayIndicator.NONE, viewModel.activeChartIndicator.value)
    }

    @Test
    fun `WHEN chart indicator config is customized or reset THEN validates bounds and resets active overlay on coin switch`() = runTest {
        coEvery { userCase.getDetailById("bitcoin") } returns Result.success(mockCoinDetailVOStub)
        coEvery { userCase.getDetailById("ethereum") } returns Result.success(
            mockCoinDetailVOStub.copy(name = "Ethereum", symbol = "eth")
        )

        viewModel.handleIntent(DetailViewModel.DetailIntent.OpenChartIndicatorSettings)
        Assert.assertTrue(viewModel.isIndicatorSettingsVisible.value)

        // Invalid config (short >= long) must be rejected and keep sheet open
        val invalid = ChartIndicatorConfig(maShortPeriod = 30, maLongPeriod = 20)
        viewModel.handleIntent(DetailViewModel.DetailIntent.ApplyChartIndicatorConfig(invalid))
        Assert.assertEquals(ChartIndicatorConfig(), viewModel.chartIndicatorConfig.value)
        Assert.assertTrue(viewModel.isIndicatorSettingsVisible.value)

        // Valid config updates state and dismisses sheet
        val custom = ChartIndicatorConfig(
            maShortPeriod = 9,
            maLongPeriod = 50,
            emaShortPeriod = 12,
            emaLongPeriod = 26,
            bollPeriod = 20,
            bollStdDevMultiplier = 2.5
        )
        viewModel.handleIntent(DetailViewModel.DetailIntent.ApplyChartIndicatorConfig(custom))
        Assert.assertEquals(custom, viewModel.chartIndicatorConfig.value)
        Assert.assertFalse(viewModel.isIndicatorSettingsVisible.value)

        // Reset restores defaults
        viewModel.handleIntent(DetailViewModel.DetailIntent.ResetChartIndicatorConfig)
        Assert.assertEquals(ChartIndicatorConfig(), viewModel.chartIndicatorConfig.value)

        // Navigating to a different coin preserves the active overlay setting
        viewModel.handleIntent(DetailViewModel.DetailIntent.LoadDetail("bitcoin"))
        advanceUntilIdle()
        viewModel.handleIntent(DetailViewModel.DetailIntent.ToggleChartIndicator(ChartOverlayIndicator.MA))
        Assert.assertEquals(ChartOverlayIndicator.MA, viewModel.activeChartIndicator.value)

        viewModel.handleIntent(DetailViewModel.DetailIntent.LoadDetail("ethereum"))
        advanceUntilIdle()
        Assert.assertEquals(ChartOverlayIndicator.MA, viewModel.activeChartIndicator.value)
    }

    @Test
    fun `WHEN chart indicators are active on screen THEN AnalyzeChartWithAi includes calculated indicator summaries and triggers fresh analysis when indicators change`() = runTest {
        val sampleChart = CoinChartDetailVO(
            chartData = (1..120).map { idx ->
                val price = 480.0 + idx * 0.65
                DataPoint(
                    date = "May $idx",
                    y = price,
                    xLabel = "10:00",
                    yLabel = "$$price",
                    timestampMillis = 1_700_000_000_000L + idx * 3_600_000L,
                    volume = 1_000_000.0 + idx * 25_000.0
                )
            }
        )
        coEvery { userCase.getDetailById("bitcoin") } returns Result.success(
            mockCoinDetailVOStub.copy(name = "Bitcoin", symbol = "btc", price = "$555.00", rawPrice = 555.0)
        )
        coEvery { userCase.getChartDetailById("bitcoin", 7) } returns Result.success(sampleChart)

        viewModel.handleIntent(DetailViewModel.DetailIntent.LoadDetail("bitcoin"))
        viewModel.handleIntent(DetailViewModel.DetailIntent.LoadChart("bitcoin", 7))

        // 1. Analyze with no indicators
        viewModel.handleIntent(DetailViewModel.DetailIntent.AnalyzeChartWithAi(isBarChart = true))
        advanceUntilIdle()
        Assert.assertEquals(1, aiAnalyzer.chartCallCount)
        Assert.assertTrue(aiAnalyzer.lastChartRequest?.activeIndicatorLabels.isNullOrEmpty())
        Assert.assertNull(aiAnalyzer.lastChartRequest?.activeIndicatorsSummary)

        // 2. Enable EMA, VWAP, VOL, and RSI -> must trigger a fresh AI analysis with calculated values
        viewModel.handleIntent(DetailViewModel.DetailIntent.ToggleChartIndicator(ChartOverlayIndicator.EMA))
        viewModel.handleIntent(DetailViewModel.DetailIntent.ToggleChartIndicator(ChartOverlayIndicator.VWAP))
        viewModel.handleIntent(DetailViewModel.DetailIntent.ToggleChartIndicator(ChartOverlayIndicator.VOL))
        viewModel.handleIntent(DetailViewModel.DetailIntent.ToggleChartIndicator(ChartOverlayIndicator.RSI))
        viewModel.handleIntent(DetailViewModel.DetailIntent.AnalyzeChartWithAi(isBarChart = true))
        advanceUntilIdle()

        Assert.assertEquals(2, aiAnalyzer.chartCallCount)
        val requestWithIndicators = aiAnalyzer.lastChartRequest
        Assert.assertNotNull(requestWithIndicators)
        Assert.assertEquals(
            listOf("EMA(7,25)", "VWAP(1d)", "VOL(5,10)", "RSI(6,14)"),
            requestWithIndicators!!.activeIndicatorLabels
        )
        Assert.assertTrue(requestWithIndicators.chartTypeLabel.contains("EMA(7,25)"))
        Assert.assertTrue(requestWithIndicators.chartTypeLabel.contains("VWAP(1d)"))
        Assert.assertTrue(requestWithIndicators.chartTypeLabel.contains("VOL(5,10)"))
        Assert.assertTrue(requestWithIndicators.chartTypeLabel.contains("RSI(6,14)"))
        val summary = requestWithIndicators.activeIndicatorsSummary.orEmpty()
        Assert.assertTrue(summary.contains("EMA(7)"))
        Assert.assertTrue(summary.contains("EMA(25)"))
        Assert.assertTrue(summary.contains("VWAP(1d)="))
        Assert.assertTrue(summary.contains("VOL"))
        Assert.assertTrue(summary.contains("RSI(6)"))
        Assert.assertTrue(summary.contains("RSI(14)"))

        // 3. Customize VWAP days -> must update config and send VWAP(14d) in AI analysis
        val updatedConfig = viewModel.chartIndicatorConfig.value.copy(vwapDays = 14)
        viewModel.handleIntent(DetailViewModel.DetailIntent.ApplyChartIndicatorConfig(updatedConfig))
        viewModel.handleIntent(DetailViewModel.DetailIntent.AnalyzeChartWithAi(isBarChart = true))
        advanceUntilIdle()

        Assert.assertEquals(14, viewModel.chartIndicatorConfig.value.vwapDays)
        val customVwapRequest = aiAnalyzer.lastChartRequest
        Assert.assertNotNull(customVwapRequest)
        Assert.assertTrue(customVwapRequest!!.activeIndicatorLabels.contains("VWAP(14d)"))
        Assert.assertTrue(customVwapRequest.activeIndicatorsSummary.orEmpty().contains("VWAP(14d)="))
    }

    @Test
    fun `WHEN VWAP is toggled THEN toggles independently from MA EMA BOLL and resets on coin switch`() = runTest {
        coEvery { userCase.getDetailById("bitcoin") } returns Result.success(mockCoinDetailVOStub)
        coEvery { userCase.getDetailById("ethereum") } returns Result.success(
            mockCoinDetailVOStub.copy(name = "Ethereum", symbol = "eth")
        )

        Assert.assertFalse(viewModel.isVwapIndicatorEnabled.value)

        viewModel.handleIntent(DetailViewModel.DetailIntent.ToggleChartIndicator(ChartOverlayIndicator.MA))
        viewModel.handleIntent(DetailViewModel.DetailIntent.ToggleChartIndicator(ChartOverlayIndicator.VWAP))

        Assert.assertEquals(ChartOverlayIndicator.MA, viewModel.activeChartIndicator.value)
        Assert.assertTrue(viewModel.isVwapIndicatorEnabled.value)

        // Switching exclusive overlay keeps VWAP enabled
        viewModel.handleIntent(DetailViewModel.DetailIntent.ToggleChartIndicator(ChartOverlayIndicator.EMA))
        Assert.assertEquals(ChartOverlayIndicator.EMA, viewModel.activeChartIndicator.value)
        Assert.assertTrue(viewModel.isVwapIndicatorEnabled.value)

        // Switching coins preserves VWAP enabled state
        viewModel.handleIntent(DetailViewModel.DetailIntent.LoadDetail("bitcoin"))
        advanceUntilIdle()
        viewModel.handleIntent(DetailViewModel.DetailIntent.LoadDetail("ethereum"))
        advanceUntilIdle()
        Assert.assertTrue(viewModel.isVwapIndicatorEnabled.value)
    }

    @Test
    fun `WHEN coin is unavailable on Coinbase THEN isRealTimeAvailable is false and ToggleRealTime does not activate`() = runTest {
        orderBookService.pairAvailable = false
        coEvery {
            userCase.getDetailById("obscure-token")
        } returns Result.success(mockCoinDetailVOStub.copy(name = "Obscure", symbol = "OBSC"))

        viewModel.isRealTimeAvailable.test {
            Assert.assertFalse(awaitItem())

            viewModel.handleIntent(DetailViewModel.DetailIntent.LoadDetail("obscure-token"))
            advanceUntilIdle()

            viewModel.handleIntent(DetailViewModel.DetailIntent.ToggleRealTime(true, "obscure-token", "OBSC"))
            advanceUntilIdle()

            Assert.assertFalse(viewModel.isRealTimeAvailable.value)
            Assert.assertFalse(viewModel.isRealTimeActive.value)
            Assert.assertNull(webSocketService.lastRequestedCoinId)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `WHEN coin is available on Coinbase THEN isRealTimeAvailable becomes true after LoadDetail`() = runTest {
        orderBookService.pairAvailable = true
        coEvery {
            userCase.getDetailById("bitcoin")
        } returns Result.success(mockCoinDetailVOStub.copy(name = "Bitcoin", symbol = "BTC"))

        viewModel.isRealTimeAvailable.test {
            Assert.assertFalse(awaitItem())

            viewModel.handleIntent(DetailViewModel.DetailIntent.LoadDetail("bitcoin"))
            advanceUntilIdle()

            Assert.assertTrue(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `WHEN chart indicator setup is modified THEN persists across ViewModel recreation`() = runTest {
        val customConfig = ChartIndicatorConfig(
            maShortPeriod = 8,
            maLongPeriod = 34,
            vwapDays = 7,
            vwapShowBands = true,
            wallZonePercents = listOf(1.0, 3.0)
        )
        viewModel.handleIntent(DetailViewModel.DetailIntent.ToggleChartIndicator(ChartOverlayIndicator.MA))
        viewModel.handleIntent(DetailViewModel.DetailIntent.ToggleChartIndicator(ChartOverlayIndicator.VWAP))
        viewModel.handleIntent(DetailViewModel.DetailIntent.ToggleChartIndicator(ChartOverlayIndicator.RSI))
        viewModel.handleIntent(DetailViewModel.DetailIntent.ApplyChartIndicatorConfig(customConfig))
        advanceUntilIdle()

        val recreated = createViewModel()
        advanceUntilIdle()

        Assert.assertEquals(ChartOverlayIndicator.MA, recreated.activeChartIndicator.value)
        Assert.assertTrue(recreated.isVwapIndicatorEnabled.value)
        Assert.assertFalse(recreated.isVolumeIndicatorEnabled.value)
        Assert.assertTrue(recreated.isRsiIndicatorEnabled.value)
        Assert.assertFalse(recreated.isWallsIndicatorEnabled.value)
        Assert.assertEquals(customConfig, recreated.chartIndicatorConfig.value)
    }

    @Test
    fun `WHEN indicator profiles are saved switched updated and deleted THEN updates chart state and profile status`() = runTest {
        // Configure Setup A and save as "Day Trade"
        val dayTradeConfig = ChartIndicatorConfig(
            maShortPeriod = 5,
            maLongPeriod = 13,
            vwapDays = 1,
            wallZonePercents = listOf(1.0, 2.5)
        )
        viewModel.handleIntent(DetailViewModel.DetailIntent.ToggleChartIndicator(ChartOverlayIndicator.EMA))
        viewModel.handleIntent(DetailViewModel.DetailIntent.ToggleChartIndicator(ChartOverlayIndicator.VWAP))
        viewModel.handleIntent(DetailViewModel.DetailIntent.ToggleChartIndicator(ChartOverlayIndicator.WALLS))
        viewModel.handleIntent(
            DetailViewModel.DetailIntent.SaveChartIndicatorProfile(
                name = "Day Trade",
                configOverride = dayTradeConfig
            )
        )
        advanceUntilIdle()

        val profilesAfterFirst = chartIndicatorRepository.profiles.value
        Assert.assertEquals(1, profilesAfterFirst.size)
        val dayTradeProfileId = profilesAfterFirst.first().id
        Assert.assertEquals("Day Trade", profilesAfterFirst.first().name)
        Assert.assertEquals(dayTradeProfileId, viewModel.activeIndicatorProfileId.value)
        Assert.assertEquals(ChartOverlayIndicator.EMA, viewModel.activeChartIndicator.value)
        Assert.assertEquals(dayTradeConfig, viewModel.chartIndicatorConfig.value)

        // Configure Setup B and save as "Swing"
        val swingConfig = ChartIndicatorConfig(
            bollPeriod = 21,
            bollStdDevMultiplier = 2.5
        )
        viewModel.handleIntent(DetailViewModel.DetailIntent.ToggleChartIndicator(ChartOverlayIndicator.BOLL))
        viewModel.handleIntent(DetailViewModel.DetailIntent.ToggleChartIndicator(ChartOverlayIndicator.VWAP)) // off
        viewModel.handleIntent(DetailViewModel.DetailIntent.ToggleChartIndicator(ChartOverlayIndicator.WALLS)) // off
        viewModel.handleIntent(DetailViewModel.DetailIntent.ToggleChartIndicator(ChartOverlayIndicator.RSI)) // on
        viewModel.handleIntent(
            DetailViewModel.DetailIntent.SaveChartIndicatorProfile(
                name = "Swing",
                configOverride = swingConfig
            )
        )
        advanceUntilIdle()

        val profilesAfterSecond = chartIndicatorRepository.profiles.value
        Assert.assertEquals(2, profilesAfterSecond.size)
        val swingProfileId = profilesAfterSecond.first { it.name == "Swing" }.id
        Assert.assertEquals(swingProfileId, viewModel.activeIndicatorProfileId.value)

        // Switch back to "Day Trade"
        viewModel.handleIntent(DetailViewModel.DetailIntent.SelectChartIndicatorProfile(dayTradeProfileId))
        advanceUntilIdle()

        Assert.assertEquals(dayTradeProfileId, viewModel.activeIndicatorProfileId.value)
        Assert.assertEquals(ChartOverlayIndicator.EMA, viewModel.activeChartIndicator.value)
        Assert.assertTrue(viewModel.isVwapIndicatorEnabled.value)
        Assert.assertTrue(viewModel.isWallsIndicatorEnabled.value)
        Assert.assertFalse(viewModel.isRsiIndicatorEnabled.value)
        Assert.assertEquals(dayTradeConfig, viewModel.chartIndicatorConfig.value)

        // Modify active setup and verify isActiveProfileModified, then update profile
        viewModel.isActiveProfileModified.test {
            Assert.assertFalse(awaitItem())

            viewModel.handleIntent(DetailViewModel.DetailIntent.ToggleChartIndicator(ChartOverlayIndicator.VOL))
            advanceUntilIdle()
            Assert.assertTrue(awaitItem())

            val updatedConfig = dayTradeConfig.copy(vwapDays = 3)
            viewModel.handleIntent(
                DetailViewModel.DetailIntent.UpdateChartIndicatorProfile(
                    profileId = dayTradeProfileId,
                    configOverride = updatedConfig
                )
            )
            advanceUntilIdle()
            Assert.assertFalse(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }

        // Delete active profile clears activeIndicatorProfileId while preserving chart indicators
        viewModel.handleIntent(DetailViewModel.DetailIntent.DeleteChartIndicatorProfile(dayTradeProfileId))
        advanceUntilIdle()

        Assert.assertNull(viewModel.activeIndicatorProfileId.value)
        Assert.assertEquals(1, chartIndicatorRepository.profiles.value.size)
        Assert.assertEquals(ChartOverlayIndicator.EMA, viewModel.activeChartIndicator.value)
        Assert.assertTrue(viewModel.isVolumeIndicatorEnabled.value)
    }

    @Test
    fun `WHEN LoadDetail loads supported coin THEN auto-starts RT through CONNECTING, CONNECTED, RECONNECTING, and Unavailable falls back silently`() = runBlocking {
        coEvery { userCase.getDetailById("bitcoin") } returns Result.success(
            mockCoinDetailVOStub.copy(name = "Bitcoin", symbol = "BTC")
        )

        Assert.assertEquals(
            DetailViewModel.RealTimeConnectionStatus.IDLE,
            viewModel.realTimeConnectionStatus.value
        )

        viewModel.handleIntent(DetailViewModel.DetailIntent.LoadDetail("bitcoin"))
        Assert.assertTrue(viewModel.isRealTimeActive.value)
        Assert.assertEquals(
            DetailViewModel.RealTimeConnectionStatus.CONNECTING,
            viewModel.realTimeConnectionStatus.value
        )

        webSocketService.marketStreamEventsFlow.tryEmit(
            LiveMarketStreamEvent.Connected("bitcoin", "usd")
        )
        Assert.assertEquals(
            DetailViewModel.RealTimeConnectionStatus.CONNECTED,
            viewModel.realTimeConnectionStatus.value
        )

        webSocketService.marketStreamEventsFlow.tryEmit(
            LiveMarketStreamEvent.Reconnecting("transient")
        )
        Assert.assertEquals(
            DetailViewModel.RealTimeConnectionStatus.RECONNECTING,
            viewModel.realTimeConnectionStatus.value
        )

        webSocketService.ticksFlow.tryEmit(
            LivePriceTick(
                coinId = "bitcoin",
                vsCurrency = "usd",
                price = 620.0,
                timestampMillis = 1_764_150_100_000L
            )
        )
        Assert.assertEquals(
            DetailViewModel.RealTimeConnectionStatus.CONNECTED,
            viewModel.realTimeConnectionStatus.value
        )

        webSocketService.marketStreamEventsFlow.tryEmit(
            LiveMarketStreamEvent.Unavailable("failed")
        )
        Assert.assertFalse(viewModel.isRealTimeActive.value)
        Assert.assertEquals(
            DetailViewModel.RealTimeConnectionStatus.IDLE,
            viewModel.realTimeConnectionStatus.value
        )
        Assert.assertNull(viewModel.refreshErrorMessage.value)
    }

    @Test
    fun `WHEN screen moves to background and returns to foreground THEN pauses and resumes always-on RT`() = runBlocking {
        coEvery { userCase.getDetailById("bitcoin") } returns Result.success(
            mockCoinDetailVOStub.copy(name = "Bitcoin", symbol = "BTC")
        )

        viewModel.handleIntent(DetailViewModel.DetailIntent.LoadDetail("bitcoin"))
        Assert.assertTrue(viewModel.isRealTimeActive.value)
        Assert.assertEquals(
            DetailViewModel.RealTimeConnectionStatus.CONNECTING,
            viewModel.realTimeConnectionStatus.value
        )

        viewModel.onScreenBackground()
        Assert.assertFalse(viewModel.isRealTimeActive.value)
        Assert.assertEquals(
            DetailViewModel.RealTimeConnectionStatus.IDLE,
            viewModel.realTimeConnectionStatus.value
        )

        viewModel.onScreenForeground()
        Assert.assertTrue(viewModel.isRealTimeActive.value)
        Assert.assertEquals(
            DetailViewModel.RealTimeConnectionStatus.CONNECTING,
            viewModel.realTimeConnectionStatus.value
        )

        viewModel.onScreenBackground()
    }

    @Test
    fun `WHEN HOUR_4 chart is active with RT enabled THEN preserves HOUR_4 points and updates live tail bar`() = runBlocking {
        val t0 = 1_764_000_000_000L
        val t1 = t0 + 14_400_000L // +4h
        val t2 = t1 + 14_400_000L // +4h
        val multiDayPoints = listOf(
            DataPoint("Day 1", 400.0, "00:00", "$400.00", timestampMillis = t0),
            DataPoint("Day 1", 410.0, "04:00", "$410.00", timestampMillis = t1),
            DataPoint("Day 1", 420.0, "08:00", "$420.00", timestampMillis = t2)
        )
        coEvery { userCase.getDetailById("bitcoin") } returns Result.success(
            mockCoinDetailVOStub.copy(name = "Bitcoin", symbol = "BTC")
        )
        coEvery {
            userCase.getChartDetailById("bitcoin", DaysOfChart.HOUR_4.value)
        } returns Result.success(CoinChartDetailVO(chartData = multiDayPoints))

        viewModel.handleIntent(DetailViewModel.DetailIntent.LoadDetail("bitcoin"))
        viewModel.handleIntent(DetailViewModel.DetailIntent.LoadChart("bitcoin", DaysOfChart.HOUR_4.value))
        viewModel.handleIntent(DetailViewModel.DetailIntent.ToggleRealTime(true, "bitcoin", "BTC"))

        // Candles within the last 4h bar update it in place without dumping 5m bars across the 4h axis
        val batchInBar = (0 until 12).map { idx ->
            LiveCandleTick(
                coinId = "bitcoin",
                vsCurrency = "usd",
                startTimestampMillis = t2 + idx * 300_000L,
                open = 500.0 + idx,
                high = 505.0 + idx,
                low = 498.0 + idx,
                close = 502.0 + idx,
                volume = 10.0
            )
        }
        webSocketService.candleBatchesFlow.tryEmit(batchInBar)

        val chartPoints = (viewModel.chart.value as SuccessChart).chart.chartData
        Assert.assertEquals(3, chartPoints.size)
        Assert.assertEquals(t0, chartPoints.first().timestampMillis)
        Assert.assertEquals(513.0, chartPoints.last().y, 0.01)

        viewModel.handleIntent(DetailViewModel.DetailIntent.ToggleRealTime(false, "bitcoin"))
    }

    @Test
    fun `WHEN LoadChart switches to 7D while RT active THEN keeps RT active and overlays live price onto 7D chart`() = runBlocking {
        val dayChart = CoinChartDetailVO(
            chartData = listOf(
                DataPoint("Today", 500.0, "10:00", "$500.00", timestampMillis = 1_764_100_000_000L)
            )
        )
        val t0 = 1_763_600_000_000L
        val t1 = t0 + 3_600_000L
        val weekChart = CoinChartDetailVO(
            chartData = listOf(
                DataPoint("W1", 480.0, "10:00", "$480.00", timestampMillis = t0),
                DataPoint("W2", 495.0, "11:00", "$495.00", timestampMillis = t1)
            )
        )
        coEvery { userCase.getDetailById("bitcoin") } returns Result.success(
            mockCoinDetailVOStub.copy(name = "Bitcoin", symbol = "BTC")
        )
        coEvery { userCase.getChartDetailById("bitcoin", DaysOfChart.DAY.value) } returns Result.success(dayChart)
        coEvery { userCase.getChartDetailById("bitcoin", DaysOfChart.WEEK.value) } returns Result.success(weekChart)

        viewModel.handleIntent(DetailViewModel.DetailIntent.LoadDetail("bitcoin"))
        viewModel.handleIntent(DetailViewModel.DetailIntent.LoadChart("bitcoin", DaysOfChart.DAY.value))
        viewModel.handleIntent(DetailViewModel.DetailIntent.ToggleRealTime(true, "bitcoin", "BTC"))

        webSocketService.ticksFlow.tryEmit(
            LivePriceTick(
                coinId = "bitcoin",
                vsCurrency = "usd",
                price = 530.0,
                timestampMillis = t1 + 600_000L // within the latest 1h bar
            )
        )

        viewModel.handleIntent(DetailViewModel.DetailIntent.LoadChart("bitcoin", DaysOfChart.WEEK.value))

        Assert.assertTrue(viewModel.isRealTimeActive.value)
        val chartState = viewModel.chart.value as SuccessChart
        Assert.assertEquals(DaysOfChart.WEEK.value, chartState.days)
        Assert.assertEquals(2, chartState.chart.chartData.size)
        Assert.assertEquals(530.0, chartState.chart.chartData.last().y, 0.01)

        viewModel.handleIntent(DetailViewModel.DetailIntent.ToggleRealTime(false, "bitcoin"))
    }

    @Test
    fun `WHEN Refresh succeeds during active RT session THEN preserves live price and live candles`() = runBlocking {
        val restDetail = mockCoinDetailVOStub.copy(
            name = "Bitcoin",
            symbol = "BTC",
            price = "$450.00",
            rawPrice = 450.0,
            priceChangePercentageList = listOf(
                CoinDetailPricePercentageVO("1D", "-1.0%", TrendColor.DOWN, rawPercentage = -1.0)
            )
        )
        val restChart = CoinChartDetailVO(
            chartData = listOf(
                DataPoint("Rest", 450.0, "09:00", "$450.00", timestampMillis = 1_764_140_000_000L)
            )
        )
        coEvery { userCase.getDetailById("bitcoin") } returns Result.success(restDetail)
        coEvery { userCase.getChartDetailById("bitcoin", DaysOfChart.MINUTES_15.value) } returns Result.success(restChart)
        coEvery { userCase.getInsightsByCoinId("bitcoin") } returns Result.success(listOf(mockCoinInsightVOStub))

        viewModel.handleIntent(DetailViewModel.DetailIntent.LoadDetail("bitcoin"))
        viewModel.handleIntent(DetailViewModel.DetailIntent.LoadChart("bitcoin", DaysOfChart.MINUTES_15.value))
        viewModel.handleIntent(DetailViewModel.DetailIntent.ToggleRealTime(true, "bitcoin", "BTC"))

        val liveTimestamp = 1_764_150_600_000L
        webSocketService.candleBatchesFlow.tryEmit(
            listOf(
                LiveCandleTick("bitcoin", "usd", 1_764_150_000_000L, 600.0, 610.0, 595.0, 605.0, 10.0),
                LiveCandleTick("bitcoin", "usd", 1_764_150_300_000L, 605.0, 620.0, 602.0, 618.0, 12.0)
            )
        )
        webSocketService.ticksFlow.tryEmit(
            LivePriceTick(
                coinId = "bitcoin",
                vsCurrency = "usd",
                price = 622.5,
                change24h = 3.5,
                timestampMillis = liveTimestamp
            )
        )

        viewModel.handleIntent(DetailViewModel.DetailIntent.Refresh("bitcoin", days = DaysOfChart.MINUTES_15.value))

        val detailAfter = (viewModel.detail.value as SuccessDetail).coin
        Assert.assertEquals(622.5, detailAfter.rawPrice, 0.0001)
        Assert.assertEquals(3.5, detailAfter.priceChangePercentageList.first().rawPercentage!!, 0.0001)
        Assert.assertEquals(liveTimestamp, viewModel.lastUpdatedAtMillis.value)
        val chartAfter = (viewModel.chart.value as SuccessChart).chart.chartData
        Assert.assertTrue(chartAfter.size >= 2)
        Assert.assertEquals(622.5, chartAfter.last().y, 0.0001)

        viewModel.handleIntent(DetailViewModel.DetailIntent.ToggleRealTime(false, "bitcoin"))
    }

    @Test
    fun `WHEN CoinGecko chart with rolling volume is active with RT candle batch THEN keeps live volumes calibrated without cliff`() = runBlocking {
        val t0 = 1_764_150_000_000L
        val t1 = t0 + 300_000L
        val coinGeckoAnchor = 35_000_000_000.0
        val restChart = CoinChartDetailVO(
            chartData = listOf(
                DataPoint("Rest", 60_000.0, "09:55", "$60,000.00", timestampMillis = t0, volume = coinGeckoAnchor),
                DataPoint("Rest", 60_100.0, "10:00", "$60,100.00", timestampMillis = t1, volume = coinGeckoAnchor)
            )
        )
        coEvery { userCase.getDetailById("bitcoin") } returns Result.success(
            mockCoinDetailVOStub.copy(name = "Bitcoin", symbol = "BTC", rawPrice = 60_100.0)
        )
        coEvery { userCase.getChartDetailById("bitcoin", DaysOfChart.MINUTES_15.value) } returns Result.success(restChart)

        viewModel.handleIntent(DetailViewModel.DetailIntent.LoadDetail("bitcoin"))
        viewModel.handleIntent(DetailViewModel.DetailIntent.LoadChart("bitcoin", DaysOfChart.MINUTES_15.value))
        viewModel.handleIntent(DetailViewModel.DetailIntent.ToggleRealTime(true, "bitcoin", "BTC"))

        webSocketService.candleBatchesFlow.tryEmit(
            listOf(
                LiveCandleTick("bitcoin", "usd", t1, 60_050.0, 60_200.0, 60_000.0, 60_150.0, 10.0),
                LiveCandleTick("bitcoin", "usd", t1 + 300_000L, 60_150.0, 60_500.0, 60_120.0, 60_420.0, 22.0)
            )
        )

        val chartPoints = (viewModel.chart.value as SuccessChart).chart.chartData
        Assert.assertEquals(3, chartPoints.size)
        Assert.assertEquals(coinGeckoAnchor, chartPoints[0].volume, 1.0)
        Assert.assertTrue(chartPoints[1].volume > 1_000_000_000.0)
        Assert.assertTrue(chartPoints[2].volume > chartPoints[1].volume)

        viewModel.handleIntent(DetailViewModel.DetailIntent.ToggleRealTime(false, "bitcoin"))
    }

    @Test
    fun `WHEN chart timeframe is selected THEN it persists and restores automatically on next screen entry`() = runBlocking {
        val sharedSettings = br.com.terras.app.common.settings.NoOpAppSettingsRepository()
        val chart15m = CoinChartDetailVO(
            chartData = listOf(
                DataPoint("Rest", 60_000.0, "10:00", "$60,000.00", timestampMillis = 1_764_150_000_000L)
            )
        )
        coEvery { userCase.getChartDetailById("bitcoin", DaysOfChart.MINUTES_15.value) } returns Result.success(chart15m)
        coEvery { userCase.getChartDetailById("ethereum", DaysOfChart.MINUTES_15.value) } returns Result.success(chart15m)

        val firstVm = DetailViewModel(
            useCase = userCase,
            feedsUseCase = feedsUseCase,
            favoriteLocalRepository = favoriteLocalRepository,
            portfolioLocalRepository = portfolioLocalRepository,
            webSocketService = webSocketService,
            orderBookService = orderBookService,
            aiAnalyzer = aiAnalyzer,
            aiHistoryRepository = aiHistoryRepository,
            chartIndicatorRepository = chartIndicatorRepository,
            settingsRepository = sharedSettings
        )
        Assert.assertEquals(DaysOfChart.DAY.value, firstVm.selectedChartDays.value)

        firstVm.handleIntent(DetailViewModel.DetailIntent.LoadChart("bitcoin", DaysOfChart.MINUTES_15.value))
        Assert.assertEquals(DaysOfChart.MINUTES_15.value, firstVm.selectedChartDays.value)
        Assert.assertEquals(DaysOfChart.MINUTES_15.value, sharedSettings.currentSettings().selectedChartDays)

        val secondVm = DetailViewModel(
            useCase = userCase,
            feedsUseCase = feedsUseCase,
            favoriteLocalRepository = favoriteLocalRepository,
            portfolioLocalRepository = portfolioLocalRepository,
            webSocketService = webSocketService,
            orderBookService = orderBookService,
            aiAnalyzer = aiAnalyzer,
            aiHistoryRepository = aiHistoryRepository,
            chartIndicatorRepository = chartIndicatorRepository,
            settingsRepository = sharedSettings
        )
        Assert.assertEquals(DaysOfChart.MINUTES_15.value, secondVm.selectedChartDays.value)

        secondVm.handleIntent(DetailViewModel.DetailIntent.LoadChart("ethereum"))
        val restoredChart = secondVm.chart.value as SuccessChart
        Assert.assertEquals(DaysOfChart.MINUTES_15.value, restoredChart.days)
    }

    @Test
    fun `WHEN chart type is selected THEN it persists and restores automatically on next screen entry`() = runBlocking {
        val sharedSettings = br.com.terras.app.common.settings.NoOpAppSettingsRepository()

        val firstVm = DetailViewModel(
            useCase = userCase,
            feedsUseCase = feedsUseCase,
            favoriteLocalRepository = favoriteLocalRepository,
            portfolioLocalRepository = portfolioLocalRepository,
            webSocketService = webSocketService,
            orderBookService = orderBookService,
            aiAnalyzer = aiAnalyzer,
            aiHistoryRepository = aiHistoryRepository,
            chartIndicatorRepository = chartIndicatorRepository,
            settingsRepository = sharedSettings
        )
        Assert.assertEquals(br.com.terras.app.common.settings.AppChartType.LINE, firstVm.selectedChartType.value)

        firstVm.handleIntent(DetailViewModel.DetailIntent.SelectChartType(isBarChart = true))
        Assert.assertEquals(br.com.terras.app.common.settings.AppChartType.CANDLE, firstVm.selectedChartType.value)
        Assert.assertEquals(br.com.terras.app.common.settings.AppChartType.CANDLE, sharedSettings.currentSettings().chartType)

        val secondVm = DetailViewModel(
            useCase = userCase,
            feedsUseCase = feedsUseCase,
            favoriteLocalRepository = favoriteLocalRepository,
            portfolioLocalRepository = portfolioLocalRepository,
            webSocketService = webSocketService,
            orderBookService = orderBookService,
            aiAnalyzer = aiAnalyzer,
            aiHistoryRepository = aiHistoryRepository,
            chartIndicatorRepository = chartIndicatorRepository,
            settingsRepository = sharedSettings
        )
        Assert.assertEquals(br.com.terras.app.common.settings.AppChartType.CANDLE, secondVm.selectedChartType.value)

        secondVm.handleIntent(DetailViewModel.DetailIntent.SelectChartType(isBarChart = false))
        Assert.assertEquals(br.com.terras.app.common.settings.AppChartType.LINE, secondVm.selectedChartType.value)
        Assert.assertEquals(br.com.terras.app.common.settings.AppChartType.LINE, sharedSettings.currentSettings().chartType)
    }

    @Test
    fun `WHEN 1h live price tick crosses top of hour THEN new 1h candle opens immediately`() = runBlocking {
        val h03 = java.time.Instant.parse("2026-12-20T03:00:00Z").toEpochMilli()
        val h04Mid = java.time.Instant.parse("2026-12-20T04:55:00Z").toEpochMilli()
        val h05Start = java.time.Instant.parse("2026-12-20T05:00:00Z").toEpochMilli()
        val h05Tick = java.time.Instant.parse("2026-12-20T05:00:02Z").toEpochMilli()

        val chart1h = CoinChartDetailVO(
            chartData = listOf(
                DataPoint("20/12", 86_000.0, "03:00", "$86,000.00", "03:00", "20/12", timestampMillis = h03, open = 85_900.0, high = 86_200.0, low = 85_800.0, volume = 120.0),
                DataPoint("20/12", 86_300.0, "04:00", "$86,300.00", "04:00", "20/12", timestampMillis = h04Mid, open = 86_000.0, high = 86_400.0, low = 85_950.0, volume = 140.0)
            )
        )
        coEvery { userCase.getChartDetailById("bitcoin", DaysOfChart.HOUR_1.value) } returns Result.success(chart1h)

        viewModel.handleIntent(DetailViewModel.DetailIntent.LoadChart("bitcoin", DaysOfChart.HOUR_1.value))
        viewModel.handleIntent(DetailViewModel.DetailIntent.ToggleRealTime(true, "bitcoin", "BTC"))

        webSocketService.ticksFlow.tryEmit(
            LivePriceTick(
                coinId = "bitcoin",
                vsCurrency = "usd",
                price = 86_450.0,
                timestampMillis = h05Tick,
                source = LivePriceSource.WEBSOCKET
            )
        )

        val updated = (viewModel.chart.value as SuccessChart).chart.chartData
        Assert.assertEquals(3, updated.size)
        Assert.assertEquals(h05Start, updated.last().timestampMillis)
        Assert.assertEquals(86_300.0, updated.last().open!!, 0.01)
        Assert.assertEquals(86_450.0, updated.last().y, 0.01)
        Assert.assertEquals(86_450.0, updated.last().high!!, 0.01)
        Assert.assertEquals(86_300.0, updated.last().low!!, 0.01)

        viewModel.handleIntent(DetailViewModel.DetailIntent.ToggleRealTime(false, "bitcoin"))
    }
}