package br.com.terras.app.portfolio.presentation

import br.com.terras.app.common.ai.AiAnalysisHistoryRepository
import br.com.terras.app.common.ai.AiAnalysisStreamEvent
import br.com.terras.app.common.ai.AiAnalysisUiState
import br.com.terras.app.common.ai.AiChartAnalysisReport
import br.com.terras.app.common.ai.AiChartAnalysisRequest
import br.com.terras.app.common.ai.AiChartHistoryEntry
import br.com.terras.app.common.ai.AiFollowUpTurn
import br.com.terras.app.common.ai.AiPortfolioAnalysisReport
import br.com.terras.app.common.ai.AiPortfolioAnalysisRequest
import br.com.terras.app.common.ai.AiPortfolioHealth
import br.com.terras.app.common.ai.AiPortfolioHistoryEntry
import br.com.terras.app.common.ai.AiTrendBias
import br.com.terras.app.common.ai.CryptoAiAnalyzer
import br.com.terras.app.database.portfolio.PortfolioLocalRepository
import br.com.terras.app.database.portfolio.PortfolioTransactionRecord
import br.com.terras.app.database.portfolio.PortfolioTransactionType
import br.com.terras.app.portfolio.data.PortfolioMarketRepository
import br.com.terras.app.portfolio.data.PortfolioPreferences
import br.com.terras.app.portfolio.domain.PortfolioCalculator
import br.com.terras.app.portfolio.domain.PortfolioUseCaseImpl
import br.com.terras.app.portfolio.domain.model.PortfolioEvolutionPeriod
import br.com.terras.app.portfolio.domain.model.PortfolioEvolutionState
import br.com.terras.app.portfolio.domain.model.PortfolioMarketQuote
import br.com.terras.app.portfolio.domain.model.SelectableCoinVO
import br.com.terras.app.portfolio.presentation.PortfolioViewModel.PortfolioIntent
import br.com.terras.app.portfolio.presentation.PortfolioViewModel.PortfolioSubTab
import br.com.terras.app.portfolio.presentation.PortfolioViewModel.PortfolioUiState
import br.com.terras.app.portfolio.presentation.PortfolioViewModel.TransactionAmountMode
import br.com.terras.app.portfolio.presentation.PortfolioViewModel.TransactionEditorStep
import br.com.terras.app.search.domain.SearchUseCase
import br.com.terras.app.search.domain.model.CoinVO
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PortfolioViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    private class FakePortfolioLocalRepository : PortfolioLocalRepository {
        private val flow = MutableStateFlow<List<PortfolioTransactionRecord>>(emptyList())
        private var nextId = 1L

        override fun observeTransactionsChronological(): Flow<List<PortfolioTransactionRecord>> =
            flow.map { list ->
                list.sortedWith(compareBy<PortfolioTransactionRecord> { it.timestamp }.thenBy { it.id })
            }

        override suspend fun getTransactionById(id: Long): PortfolioTransactionRecord? =
            flow.value.firstOrNull { it.id == id }

        override suspend fun insertTransaction(record: PortfolioTransactionRecord): Long {
            val id = nextId++
            flow.value = flow.value + record.copy(id = id)
            return id
        }

        override suspend fun updateTransaction(record: PortfolioTransactionRecord) {
            flow.value = flow.value.map { if (it.id == record.id) record else it }
        }

        override suspend fun deleteTransaction(id: Long) {
            flow.value = flow.value.filterNot { it.id == id }
        }
    }

    private class FakePortfolioMarketRepository(
        var quotesResult: Result<Map<String, PortfolioMarketQuote>> = Result.success(
            mapOf(
                "bitcoin" to PortfolioMarketQuote(
                    id = "bitcoin",
                    symbol = "BTC",
                    name = "Bitcoin",
                    imageUrl = "https://img/btc.png",
                    currentPrice = 400_000.0,
                    priceChangePercentage24h = 2.5
                )
            )
        ),
        var topCoinsResult: Result<List<PortfolioMarketQuote>> = Result.success(
            listOf(
                PortfolioMarketQuote(
                    id = "bitcoin",
                    symbol = "BTC",
                    name = "Bitcoin",
                    imageUrl = "https://img/btc.png",
                    currentPrice = 400_000.0,
                    priceChangePercentage24h = 2.5
                )
            )
        )
    ) : PortfolioMarketRepository {
        var quotesFetchCount = 0
        var chartFetchCount = 0
        val chartFetchCalls = mutableListOf<Pair<String, Int>>()

        override suspend fun getMarketQuotes(coinIds: List<String>): Result<Map<String, PortfolioMarketQuote>> {
            quotesFetchCount++
            return quotesResult
        }

        override suspend fun getTopMarketCoins(limit: Int): Result<List<PortfolioMarketQuote>> =
            topCoinsResult

        override suspend fun getCoinMarketChart(
            coinId: String,
            days: Int
        ): Result<List<Pair<Long, Double>>> {
            chartFetchCount++
            chartFetchCalls += coinId to days
            val now = System.currentTimeMillis()
            val start = now - days * 86_400_000L
            return Result.success(
                listOf(
                    start to 350_000.0,
                    (start + now) / 2 to 380_000.0,
                    now to 400_000.0
                )
            )
        }
    }

    private class FakePortfolioPreferences(
        private var privacyMode: Boolean = false
    ) : PortfolioPreferences {
        override fun isPrivacyModeEnabled(): Boolean = privacyMode
        override fun setPrivacyModeEnabled(enabled: Boolean) {
            privacyMode = enabled
        }
    }

    private class FakeSearchUseCase : SearchUseCase {
        override suspend fun searchCoins(query: String): Result<List<CoinVO>> =
            Result.success(
                listOf(
                    CoinVO(id = "solana", symbol = "SOL", name = "Solana", thumb = "https://img/sol.png")
                )
            )
    }

    private class FakePortfolioCryptoAiAnalyzer : CryptoAiAnalyzer {
        var lastPortfolioRequest: AiPortfolioAnalysisRequest? = null
        var portfolioCallCount: Int = 0
        var portfolioResult: Result<AiPortfolioAnalysisReport> = Result.success(
            AiPortfolioAnalysisReport(
                headline = "Carteira concentrada em BTC",
                healthRating = AiPortfolioHealth.CONCENTRATED,
                healthScore = 58,
                diversificationScore = 25,
                riskScore = 44,
                markdown = "## Diagnóstico\n100% do capital está alocado em Bitcoin.\n\n[Simular BTC em 60%](app://simulate/BTC/60)"
            )
        )

        override suspend fun analyzeChart(request: AiChartAnalysisRequest): AiChartAnalysisReport =
            AiChartAnalysisReport(
                headline = "Neutro",
                trendBias = AiTrendBias.NEUTRAL,
                markdown = "## Resumo\nMercado lateral."
            )

        override suspend fun analyzePortfolio(request: AiPortfolioAnalysisRequest): AiPortfolioAnalysisReport {
            portfolioCallCount++
            lastPortfolioRequest = request
            return portfolioResult.getOrThrow()
        }

        override fun analyzePortfolioStream(
            request: AiPortfolioAnalysisRequest
        ): Flow<AiAnalysisStreamEvent<AiPortfolioAnalysisReport>> = flow {
            portfolioCallCount++
            lastPortfolioRequest = request
            emit(AiAnalysisStreamEvent.Completed(portfolioResult.getOrThrow()))
        }
    }

    private class FakePortfolioAiHistoryRepository : AiAnalysisHistoryRepository {
        private val entries = MutableStateFlow<List<AiPortfolioHistoryEntry>>(emptyList())
        private var nextId = 1L

        override fun currentDayKey(): String = "2026-12-01"
        override fun observeChartHistoryToday(coinId: String): Flow<List<AiChartHistoryEntry>> =
            MutableStateFlow(emptyList())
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
        ): AiChartHistoryEntry = error("Not used")

        override suspend fun updateChartFollowUps(
            historyId: Long,
            followUpTurns: List<AiFollowUpTurn>
        ) = Unit

        override fun observePortfolioHistory(): Flow<List<AiPortfolioHistoryEntry>> = entries

        override suspend fun getPortfolioHistory(): List<AiPortfolioHistoryEntry> = entries.value

        override suspend fun savePortfolioAnalysis(
            totalBalanceFormatted: String,
            totalInvestedFormatted: String,
            totalPnLFormatted: String,
            unrealizedPnLPercentFormatted: String,
            assetCount: Int,
            transactionCount: Int,
            report: AiPortfolioAnalysisReport,
            createdAtMillis: Long
        ): AiPortfolioHistoryEntry {
            val entry = AiPortfolioHistoryEntry(
                id = nextId++,
                createdAtMillis = createdAtMillis,
                totalBalanceFormatted = totalBalanceFormatted,
                totalInvestedFormatted = totalInvestedFormatted,
                totalPnLFormatted = totalPnLFormatted,
                unrealizedPnLPercentFormatted = unrealizedPnLPercentFormatted,
                assetCount = assetCount,
                transactionCount = transactionCount,
                report = report
            )
            entries.value = listOf(entry) + entries.value
            return entry
        }

        override suspend fun updatePortfolioFollowUps(
            historyId: Long,
            followUpTurns: List<AiFollowUpTurn>
        ) {
            entries.value = entries.value.map { entry ->
                if (entry.id == historyId) entry.copy(followUpTurns = followUpTurns) else entry
            }
        }

        override suspend fun buildPortfolioHistoricalSummary(maxEntries: Int): List<String> =
            entries.value.take(maxEntries).asReversed().map { e ->
                "bal=${e.totalBalanceFormatted} | health=${e.report.healthRating.name} | note=${e.report.headline}"
            }
    }

    private lateinit var localRepo: FakePortfolioLocalRepository
    private lateinit var marketRepo: FakePortfolioMarketRepository
    private lateinit var aiAnalyzer: FakePortfolioCryptoAiAnalyzer
    private lateinit var aiHistoryRepository: FakePortfolioAiHistoryRepository
    private lateinit var preferences: FakePortfolioPreferences
    private lateinit var viewModel: PortfolioViewModel

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        localRepo = FakePortfolioLocalRepository()
        marketRepo = FakePortfolioMarketRepository()
        aiAnalyzer = FakePortfolioCryptoAiAnalyzer()
        aiHistoryRepository = FakePortfolioAiHistoryRepository()
        preferences = FakePortfolioPreferences()
        val useCase = PortfolioUseCaseImpl(
            localRepository = localRepo,
            marketRepository = marketRepo,
            searchUseCase = FakeSearchUseCase(),
            calculator = PortfolioCalculator()
        )
        viewModel = PortfolioViewModel(useCase, aiAnalyzer, aiHistoryRepository, preferences)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `initial state transitions to Empty when no local transactions exist`() = runTest {
        advanceUntilIdle()
        assertEquals(PortfolioUiState.Empty, viewModel.uiState.value)
    }

    @Test
    fun `saving a buy transaction transitions to Content and computes live balance`() = runTest {
        advanceUntilIdle()

        viewModel.handleIntent(
            PortfolioIntent.OpenNewTransaction(
                prefilledCoin = SelectableCoinVO("bitcoin", "BTC", "Bitcoin", "https://img/btc.png", 400_000.0)
            )
        )
        viewModel.handleIntent(PortfolioIntent.UpdateQuantityInput("0,5"))
        viewModel.handleIntent(PortfolioIntent.UpdateUnitPriceInput("300000"))
        viewModel.handleIntent(PortfolioIntent.SaveTransaction)
        advanceUntilIdle()

        val state = viewModel.uiState.value as PortfolioUiState.Content
        assertFalse(viewModel.editorState.value.isOpen)
        assertEquals(1, state.snapshot.holdings.size)
        assertEquals(200_000.0, state.snapshot.summary.totalValue, 1e-6)
        assertEquals(150_000.0, state.snapshot.summary.totalInvested, 1e-6)
        assertEquals(50_000.0, state.snapshot.summary.totalPnLValue, 1e-6)
    }

    @Test
    fun `attempting to sell more than held shows inline validation error`() = runTest {
        localRepo.insertTransaction(
            PortfolioTransactionRecord(
                coinId = "bitcoin",
                coinSymbol = "BTC",
                coinName = "Bitcoin",
                coinImageUrl = "",
                type = PortfolioTransactionType.BUY,
                quantity = 0.25,
                unitPrice = 300_000.0,
                timestamp = 1000L
            )
        )
        advanceUntilIdle()

        viewModel.handleIntent(
            PortfolioIntent.OpenNewTransaction(
                prefilledCoin = SelectableCoinVO("bitcoin", "BTC", "Bitcoin", "", 400_000.0),
                lockCoin = true
            )
        )
        viewModel.handleIntent(PortfolioIntent.UpdateEditorType(PortfolioTransactionType.SELL))
        viewModel.handleIntent(PortfolioIntent.UpdateQuantityInput("1.0"))
        viewModel.handleIntent(PortfolioIntent.UpdateUnitPriceInput("400000"))
        viewModel.handleIntent(PortfolioIntent.SaveTransaction)
        advanceUntilIdle()

        assertTrue(viewModel.editorState.value.isOpen)
        assertNotNull(viewModel.editorState.value.validationError)
    }

    @Test
    fun `offline market failure activates fallback banner without losing local holdings`() = runTest {
        marketRepo.quotesResult = Result.failure(RuntimeException("Network down"))
        localRepo.insertTransaction(
            PortfolioTransactionRecord(
                coinId = "bitcoin",
                coinSymbol = "BTC",
                coinName = "Bitcoin",
                coinImageUrl = "",
                type = PortfolioTransactionType.BUY,
                quantity = 1.0,
                unitPrice = 250_000.0,
                timestamp = 1000L
            )
        )
        advanceUntilIdle()

        val state = viewModel.uiState.value as PortfolioUiState.Content
        assertTrue(state.isOfflineFallback)
        assertEquals(1, state.snapshot.holdings.size)
        assertEquals(250_000.0, state.snapshot.summary.totalValue, 1e-6)
    }

    @Test
    fun `switching subtab and selecting slice updates state`() = runTest {
        localRepo.insertTransaction(
            PortfolioTransactionRecord(
                coinId = "bitcoin",
                coinSymbol = "BTC",
                coinName = "Bitcoin",
                coinImageUrl = "",
                type = PortfolioTransactionType.BUY,
                quantity = 1.0,
                unitPrice = 250_000.0,
                timestamp = 1000L
            )
        )
        advanceUntilIdle()

        viewModel.handleIntent(PortfolioIntent.SelectSubTab(PortfolioSubTab.EVOLUTION))
        advanceUntilIdle()
        assertEquals(PortfolioSubTab.EVOLUTION, (viewModel.uiState.value as PortfolioUiState.Content).activeTab)

        viewModel.handleIntent(PortfolioIntent.SelectSubTab(PortfolioSubTab.HISTORY))
        viewModel.handleIntent(PortfolioIntent.SelectAllocationSlice("bitcoin"))
        advanceUntilIdle()

        val state = viewModel.uiState.value as PortfolioUiState.Content
        assertEquals(PortfolioSubTab.HISTORY, state.activeTab)
        assertEquals("bitcoin", state.selectedSliceId)
    }

    @Test
    fun `analyzing portfolio saves permanent history, reuses latest on reopen, and forwards history on refresh`() = runTest {
        localRepo.insertTransaction(
            PortfolioTransactionRecord(
                coinId = "bitcoin",
                coinSymbol = "BTC",
                coinName = "Bitcoin",
                coinImageUrl = "",
                type = PortfolioTransactionType.BUY,
                quantity = 0.5,
                unitPrice = 300_000.0,
                timestamp = 1000L
            )
        )
        advanceUntilIdle()

        viewModel.handleIntent(PortfolioIntent.AnalyzePortfolioWithAi(forceRefresh = false))
        advanceUntilIdle()

        val firstState = viewModel.aiPortfolioAnalysis.value as AiAnalysisUiState.Success
        assertFalse(firstState.fromCache)
        assertEquals(1, aiAnalyzer.portfolioCallCount)
        assertEquals(1, aiAnalyzer.lastPortfolioRequest?.holdings?.size)
        assertEquals("BTC", aiAnalyzer.lastPortfolioRequest?.holdings?.first()?.symbol)
        assertTrue(aiAnalyzer.lastPortfolioRequest?.historicalAnalysesSummary.orEmpty().isEmpty())

        // Reopening reuses latest saved portfolio analysis immediately without calling AI
        viewModel.handleIntent(PortfolioIntent.AnalyzePortfolioWithAi(forceRefresh = false))
        advanceUntilIdle()
        val cachedState = viewModel.aiPortfolioAnalysis.value as AiAnalysisUiState.Success
        assertTrue(cachedState.fromCache)
        assertEquals(1, aiAnalyzer.portfolioCallCount)

        // Forced new analysis forwards saved history to AI for wealth evolution analysis
        aiAnalyzer.portfolioResult = Result.success(
            aiAnalyzer.portfolioResult.getOrThrow().copy(
                headline = "Evolução positiva do patrimônio",
                markdown = "## Evolução patrimonial\n> Saldo cresceu consistentemente desde a leitura anterior."
            )
        )
        viewModel.handleIntent(PortfolioIntent.AnalyzePortfolioWithAi(forceRefresh = true))
        advanceUntilIdle()

        val refreshedState = viewModel.aiPortfolioAnalysis.value as AiAnalysisUiState.Success
        assertFalse(refreshedState.fromCache)
        assertEquals(2, aiAnalyzer.portfolioCallCount)
        assertEquals(1, aiAnalyzer.lastPortfolioRequest?.historicalAnalysesSummary?.size)
        assertTrue(
            refreshedState.data.markdown.contains("Saldo cresceu consistentemente desde a leitura anterior.")
        )

        // Selecting older history entry restores it immediately
        val history = aiHistoryRepository.getPortfolioHistory()
        assertEquals(2, history.size)
        val olderId = history.last().id
        viewModel.handleIntent(PortfolioIntent.SelectPortfolioHistory(olderId))
        advanceUntilIdle()
        val selectedState = viewModel.aiPortfolioAnalysis.value as AiAnalysisUiState.Success
        assertEquals("Carteira concentrada em BTC", selectedState.data.headline)
        assertEquals(olderId, viewModel.selectedPortfolioHistoryId.value)
    }

    @Test
    fun `asking portfolio follow-up appends turn, retries errored turn cleanly, and clears on history switch`() = runTest {
        localRepo.insertTransaction(
            PortfolioTransactionRecord(
                coinId = "bitcoin",
                coinSymbol = "BTC",
                coinName = "Bitcoin",
                coinImageUrl = "",
                type = PortfolioTransactionType.BUY,
                quantity = 0.5,
                unitPrice = 300_000.0,
                timestamp = 1000L
            )
        )
        advanceUntilIdle()

        viewModel.handleIntent(PortfolioIntent.AnalyzePortfolioWithAi(forceRefresh = true))
        advanceUntilIdle()

        // First follow-up fails
        aiAnalyzer.portfolioResult = Result.failure(IllegalStateException("Temporary overload"))
        viewModel.handleIntent(PortfolioIntent.AskPortfolioFollowUp("Como reduzir risco em BTC?"))
        advanceUntilIdle()

        val failedTurns = viewModel.aiPortfolioFollowUps.value
        assertEquals(1, failedTurns.size)
        assertEquals("Temporary overload", failedTurns[0].errorMessage)
        assertFalse(failedTurns[0].isStreaming)

        // Retrying same question replaces errored turn instead of duplicating
        aiAnalyzer.portfolioResult = Result.success(
            AiPortfolioAnalysisReport(
                headline = "Follow-up",
                healthRating = AiPortfolioHealth.CONCENTRATED,
                markdown = "Direcione novos aportes para ETH e reserve 10% em caixa.",
                suggestedQuestions = listOf("Quanto aportar por mês?")
            )
        )
        viewModel.handleIntent(PortfolioIntent.AskPortfolioFollowUp("Como reduzir risco em BTC?"))
        advanceUntilIdle()

        val recoveredTurns = viewModel.aiPortfolioFollowUps.value
        assertEquals(1, recoveredTurns.size)
        assertNull(recoveredTurns[0].errorMessage)
        assertFalse(recoveredTurns[0].isStreaming)
        assertTrue(recoveredTurns[0].answerMarkdown.contains("Direcione novos aportes"))
        assertEquals(listOf("Quanto aportar por mês?"), recoveredTurns[0].suggestedQuestions)
        assertEquals("Como reduzir risco em BTC?", aiAnalyzer.lastPortfolioRequest?.followUpQuestion)
        assertTrue(aiAnalyzer.lastPortfolioRequest?.conversationHistory.orEmpty().contains("Carteira concentrada em BTC"))

        // Clearing analysis resets follow-ups
        viewModel.handleIntent(PortfolioIntent.ClearPortfolioAiAnalysis)
        assertTrue(viewModel.aiPortfolioFollowUps.value.isEmpty())
    }

    @Test
    fun `portfolio AI failure propagates authentic Error state`() = runTest {
        aiAnalyzer.portfolioResult = Result.failure(IllegalStateException("Network timeout"))
        localRepo.insertTransaction(
            PortfolioTransactionRecord(
                coinId = "bitcoin",
                coinSymbol = "BTC",
                coinName = "Bitcoin",
                coinImageUrl = "",
                type = PortfolioTransactionType.BUY,
                quantity = 1.0,
                unitPrice = 250_000.0,
                timestamp = 1000L
            )
        )
        advanceUntilIdle()

        viewModel.handleIntent(PortfolioIntent.AnalyzePortfolioWithAi(forceRefresh = false))
        advanceUntilIdle()

        val aiState = viewModel.aiPortfolioAnalysis.value
        assertTrue(aiState is AiAnalysisUiState.Error)
        assertEquals("Network timeout", (aiState as AiAnalysisUiState.Error).message)
    }

    @Test
    fun `toggle privacy mode updates uiState and persists preference`() = runTest {
        localRepo.insertTransaction(
            PortfolioTransactionRecord(
                coinId = "bitcoin",
                coinSymbol = "BTC",
                coinName = "Bitcoin",
                coinImageUrl = "",
                type = PortfolioTransactionType.BUY,
                quantity = 1.0,
                unitPrice = 250_000.0,
                timestamp = 1000L
            )
        )
        advanceUntilIdle()

        assertFalse((viewModel.uiState.value as PortfolioUiState.Content).isPrivacyMode)
        assertFalse(preferences.isPrivacyModeEnabled())

        viewModel.handleIntent(PortfolioIntent.TogglePrivacyMode)
        advanceUntilIdle()

        assertTrue((viewModel.uiState.value as PortfolioUiState.Content).isPrivacyMode)
        assertTrue(preferences.isPrivacyModeEnabled())
    }

    @Test
    fun `selecting evolution period loads lazily on evolution tab and shares canonical buckets`() = runTest {
        localRepo.insertTransaction(
            PortfolioTransactionRecord(
                coinId = "bitcoin",
                coinSymbol = "BTC",
                coinName = "Bitcoin",
                coinImageUrl = "",
                type = PortfolioTransactionType.BUY,
                quantity = 1.0,
                unitPrice = 250_000.0,
                timestamp = 1000L
            )
        )
        advanceUntilIdle()

        // Default tab is ASSETS -> zero evolution /market_chart requests should fire eagerly
        val initialState = viewModel.uiState.value as PortfolioUiState.Content
        assertEquals(PortfolioSubTab.ASSETS, initialState.activeTab)
        assertEquals(0, marketRepo.chartFetchCount)

        // Opening EVOLUTION tab loads the default DAY period via canonical 7d bucket
        viewModel.handleIntent(PortfolioIntent.SelectSubTab(PortfolioSubTab.EVOLUTION))
        advanceUntilIdle()
        val evolutionInitial = viewModel.uiState.value as PortfolioUiState.Content
        assertEquals(PortfolioEvolutionPeriod.DAY, evolutionInitial.selectedEvolutionPeriod)
        assertTrue(evolutionInitial.evolutionState is PortfolioEvolutionState.Ready)
        val fetchesAfterDay = marketRepo.chartFetchCount
        assertEquals(1, fetchesAfterDay)

        // WEEK shares the canonical 7d bucket -> zero extra requests
        viewModel.handleIntent(PortfolioIntent.SelectEvolutionPeriod(PortfolioEvolutionPeriod.WEEK))
        advanceUntilIdle()
        assertEquals(fetchesAfterDay, marketRepo.chartFetchCount)

        // MONTH fetches canonical 365d bucket once
        viewModel.handleIntent(PortfolioIntent.SelectEvolutionPeriod(PortfolioEvolutionPeriod.MONTH))
        advanceUntilIdle()
        val monthState = viewModel.uiState.value as PortfolioUiState.Content
        assertEquals(PortfolioEvolutionPeriod.MONTH, monthState.selectedEvolutionPeriod)
        assertTrue(monthState.evolutionState is PortfolioEvolutionState.Ready)
        val fetchesAfterMonth = marketRepo.chartFetchCount
        assertEquals(fetchesAfterDay + 1, fetchesAfterMonth)
        assertEquals("bitcoin" to 365, marketRepo.chartFetchCalls.last())

        // THREE_MONTHS and ALL reuse the same 365d cache -> zero extra requests
        viewModel.handleIntent(PortfolioIntent.SelectEvolutionPeriod(PortfolioEvolutionPeriod.THREE_MONTHS))
        advanceUntilIdle()
        assertEquals(fetchesAfterMonth, marketRepo.chartFetchCount)

        viewModel.handleIntent(PortfolioIntent.SelectEvolutionPeriod(PortfolioEvolutionPeriod.ALL))
        advanceUntilIdle()
        val allState = viewModel.uiState.value as PortfolioUiState.Content
        assertEquals(PortfolioEvolutionPeriod.ALL, allState.selectedEvolutionPeriod)
        assertTrue(allState.evolutionState is PortfolioEvolutionState.Ready)
        assertEquals(fetchesAfterMonth, marketRepo.chartFetchCount)

        // Switching back to cached DAY period reuses cache without refetching
        viewModel.handleIntent(PortfolioIntent.SelectEvolutionPeriod(PortfolioEvolutionPeriod.DAY))
        advanceUntilIdle()
        assertEquals(fetchesAfterMonth, marketRepo.chartFetchCount)
    }

    @Test
    fun `evolution 1D and 7D use batch quote sparklines with zero market_chart calls`() = runTest {
        val now = System.currentTimeMillis()
        marketRepo.quotesResult = Result.success(
            mapOf(
                "bitcoin" to PortfolioMarketQuote(
                    id = "bitcoin",
                    symbol = "BTC",
                    name = "Bitcoin",
                    imageUrl = "https://img/btc.png",
                    currentPrice = 400_000.0,
                    priceChangePercentage24h = 2.5,
                    sparklineIn7dPrices = List(168) { idx -> 380_000.0 + idx * 120.0 },
                    sparklineFetchedAtMillis = now
                )
            )
        )
        localRepo.insertTransaction(
            PortfolioTransactionRecord(
                coinId = "bitcoin",
                coinSymbol = "BTC",
                coinName = "Bitcoin",
                coinImageUrl = "",
                type = PortfolioTransactionType.BUY,
                quantity = 1.0,
                unitPrice = 350_000.0,
                timestamp = now - 30L * 86_400_000L
            )
        )
        advanceUntilIdle()

        viewModel.handleIntent(PortfolioIntent.SelectSubTab(PortfolioSubTab.EVOLUTION))
        advanceUntilIdle()
        assertTrue((viewModel.uiState.value as PortfolioUiState.Content).evolutionState is PortfolioEvolutionState.Ready)
        assertEquals(0, marketRepo.chartFetchCount)

        viewModel.handleIntent(PortfolioIntent.SelectEvolutionPeriod(PortfolioEvolutionPeriod.WEEK))
        advanceUntilIdle()
        assertTrue((viewModel.uiState.value as PortfolioUiState.Content).evolutionState is PortfolioEvolutionState.Ready)
        assertEquals(0, marketRepo.chartFetchCount)
    }

    @Test
    fun `evolution skips closed historical positions when fetching charts for recent periods`() = runTest {
        val now = System.currentTimeMillis()
        val sixtyDaysAgo = now - 60L * 86_400_000L
        localRepo.insertTransaction(
            PortfolioTransactionRecord(
                coinId = "ethereum",
                coinSymbol = "ETH",
                coinName = "Ethereum",
                coinImageUrl = "",
                type = PortfolioTransactionType.BUY,
                quantity = 2.0,
                unitPrice = 10_000.0,
                timestamp = sixtyDaysAgo
            )
        )
        localRepo.insertTransaction(
            PortfolioTransactionRecord(
                coinId = "ethereum",
                coinSymbol = "ETH",
                coinName = "Ethereum",
                coinImageUrl = "",
                type = PortfolioTransactionType.SELL,
                quantity = 2.0,
                unitPrice = 12_000.0,
                timestamp = sixtyDaysAgo + 86_400_000L
            )
        )
        localRepo.insertTransaction(
            PortfolioTransactionRecord(
                coinId = "bitcoin",
                coinSymbol = "BTC",
                coinName = "Bitcoin",
                coinImageUrl = "",
                type = PortfolioTransactionType.BUY,
                quantity = 1.0,
                unitPrice = 300_000.0,
                timestamp = sixtyDaysAgo
            )
        )
        advanceUntilIdle()

        viewModel.handleIntent(PortfolioIntent.SelectSubTab(PortfolioSubTab.EVOLUTION))
        advanceUntilIdle()

        assertTrue((viewModel.uiState.value as PortfolioUiState.Content).evolutionState is PortfolioEvolutionState.Ready)
        assertEquals(listOf("bitcoin" to 7), marketRepo.chartFetchCalls)
    }

    @Test
    fun `toggling amount input mode converts values and saves buy by total spent`() = runTest {
        advanceUntilIdle()

        viewModel.handleIntent(
            PortfolioIntent.OpenNewTransaction(
                prefilledCoin = SelectableCoinVO("bitcoin", "BTC", "Bitcoin", "https://img/btc.png", 400_000.0)
            )
        )
        assertEquals(TransactionAmountMode.QUANTITY, viewModel.editorState.value.amountInputMode)

        // Type quantity 0.5 BTC @ 400,000 -> toggle to TOTAL -> shows 200000
        viewModel.handleIntent(PortfolioIntent.UpdateQuantityInput("0.5"))
        viewModel.handleIntent(PortfolioIntent.ToggleAmountInputMode)
        assertEquals(TransactionAmountMode.TOTAL, viewModel.editorState.value.amountInputMode)
        assertEquals("200000", viewModel.editorState.value.totalAmountInput)

        // Enter 60,000 total @ 400,000 -> toggle to QUANTITY -> shows 0.15
        viewModel.handleIntent(PortfolioIntent.UpdateTotalAmountInput("60000"))
        viewModel.handleIntent(PortfolioIntent.ToggleAmountInputMode)
        assertEquals(TransactionAmountMode.QUANTITY, viewModel.editorState.value.amountInputMode)
        assertEquals("0.15", viewModel.editorState.value.quantityInput)

        // Toggle back to TOTAL, enter 100,000, and save directly in TOTAL mode
        viewModel.handleIntent(PortfolioIntent.ToggleAmountInputMode)
        viewModel.handleIntent(PortfolioIntent.UpdateTotalAmountInput("100000"))
        viewModel.handleIntent(PortfolioIntent.SaveTransaction)
        advanceUntilIdle()

        val state = viewModel.uiState.value as PortfolioUiState.Content
        assertFalse(viewModel.editorState.value.isOpen)
        assertEquals(1, state.snapshot.holdings.size)
        assertEquals(0.25, state.snapshot.holdings.first().quantity, 1e-6)
        assertEquals(100_000.0, state.snapshot.summary.totalInvested, 1e-6)
    }

    @Test
    fun `new transaction progresses through coin selection, amount, animated success, and auto dismiss`() = runTest {
        advanceUntilIdle()

        // Step 1: Select coin
        viewModel.handleIntent(PortfolioIntent.OpenNewTransaction())
        assertTrue(viewModel.editorState.value.isOpen)
        assertEquals(TransactionEditorStep.SELECT_COIN, viewModel.editorState.value.step)

        // Step 2: Select BTC -> advances to AMOUNT_DETAILS
        val btc = SelectableCoinVO("bitcoin", "BTC", "Bitcoin", "https://img/btc.png", 400_000.0)
        viewModel.handleIntent(PortfolioIntent.SelectEditorCoin(btc))
        assertEquals(TransactionEditorStep.AMOUNT_DETAILS, viewModel.editorState.value.step)

        // Going back returns to Step 1
        viewModel.handleIntent(PortfolioIntent.ClearSelectedEditorCoin)
        assertEquals(TransactionEditorStep.SELECT_COIN, viewModel.editorState.value.step)

        // Re-select coin, enter value, save -> Step 3: SUCCESS
        viewModel.handleIntent(PortfolioIntent.SelectEditorCoin(btc))
        viewModel.handleIntent(PortfolioIntent.UpdateQuantityInput("0.5"))
        viewModel.handleIntent(PortfolioIntent.SaveTransaction)
        advanceTimeBy(500L)

        assertTrue(viewModel.editorState.value.isOpen)
        assertEquals(TransactionEditorStep.SUCCESS, viewModel.editorState.value.step)
        assertNotNull(viewModel.editorState.value.savedSummary)
        assertEquals("BTC", viewModel.editorState.value.savedSummary?.coinSymbol)
        assertEquals(0.5, viewModel.editorState.value.savedSummary?.quantity ?: 0.0, 1e-6)

        // Auto-dismiss closes the sheet after delay
        advanceUntilIdle()
        assertFalse(viewModel.editorState.value.isOpen)
    }

    @Test
    fun `portfolio AI follow-ups persist in history and restore on reopen or history selection`() = runTest {
        localRepo.insertTransaction(
            PortfolioTransactionRecord(
                coinId = "bitcoin",
                coinSymbol = "BTC",
                coinName = "Bitcoin",
                coinImageUrl = "",
                type = PortfolioTransactionType.BUY,
                quantity = 1.0,
                unitPrice = 250_000.0,
                timestamp = 1000L
            )
        )
        advanceUntilIdle()

        viewModel.handleIntent(PortfolioIntent.AnalyzePortfolioWithAi(forceRefresh = false))
        advanceUntilIdle()
        val firstHistoryId = viewModel.selectedPortfolioHistoryId.value
        assertNotNull(firstHistoryId)

        viewModel.handleIntent(PortfolioIntent.AskPortfolioFollowUp("Como diversificar melhor?"))
        advanceUntilIdle()
        assertEquals(1, viewModel.aiPortfolioFollowUps.value.size)

        // Dismiss sheet and reopen from cached history
        viewModel.handleIntent(PortfolioIntent.ClearPortfolioAiAnalysis)
        assertTrue(viewModel.aiPortfolioFollowUps.value.isEmpty())

        viewModel.handleIntent(PortfolioIntent.AnalyzePortfolioWithAi(forceRefresh = false))
        advanceUntilIdle()
        assertEquals(1, viewModel.aiPortfolioFollowUps.value.size)
        assertEquals("Como diversificar melhor?", viewModel.aiPortfolioFollowUps.value[0].question)

        // Create a second analysis and switch back to the first one
        viewModel.handleIntent(PortfolioIntent.AnalyzePortfolioWithAi(forceRefresh = true))
        advanceUntilIdle()
        assertTrue(viewModel.aiPortfolioFollowUps.value.isEmpty())

        viewModel.handleIntent(PortfolioIntent.SelectPortfolioHistory(firstHistoryId!!))
        advanceUntilIdle()
        assertEquals(1, viewModel.aiPortfolioFollowUps.value.size)
        assertEquals("Como diversificar melhor?", viewModel.aiPortfolioFollowUps.value[0].question)

        // Asking another question on restored entry appends without ID collision
        viewModel.handleIntent(PortfolioIntent.AskPortfolioFollowUp("Qual percentual para ETH?"))
        advanceUntilIdle()
        assertEquals(2, viewModel.aiPortfolioFollowUps.value.size)
        assertEquals(2, viewModel.aiPortfolioFollowUps.value.map { it.id }.toSet().size)
        val persistedEntry = aiHistoryRepository.getPortfolioHistory().first { it.id == firstHistoryId }
        assertEquals(2, persistedEntry.followUpTurns.size)
    }
}
