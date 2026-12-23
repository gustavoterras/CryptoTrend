package br.com.terras.app.coins.detail.presentation

import br.com.terras.app.coins.MainDispatcherRule
import br.com.terras.app.coins.detail.domain.ChartIndicatorConfig
import br.com.terras.app.coins.detail.domain.ChartOverlayIndicator
import br.com.terras.app.coins.detail.domain.ChartTechnicalIndicatorCalculator
import br.com.terras.app.coins.detail.domain.DetailUseCase
import br.com.terras.app.coins.detail.domain.IndicatorLineSpec
import br.com.terras.app.coins.detail.domain.mergePrependedOlderCandles
import br.com.terras.app.coins.detail.domain.model.DataPoint
import br.com.terras.app.common.ai.AiAnalysisHistoryRepository
import br.com.terras.app.common.ai.CryptoAiAnalyzer
import br.com.terras.app.database.favorites.FavoriteCoinsLocalRepository
import br.com.terras.app.database.portfolio.PortfolioLocalRepository
import br.com.terras.app.feeds.domain.FeedsUseCase
import br.com.terras.app.market.model.MarketCandlePoint
import br.com.terras.app.market.network.CoinWebSocketService
import br.com.terras.app.market.network.CoinbaseHistoricalCandlesService
import br.com.terras.app.market.network.CoinbaseOrderBookService
import br.com.terras.app.market.network.LiveMarketStreamEvent
import br.com.terras.app.market.network.LivePriceSource
import br.com.terras.app.market.network.LivePriceTick
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OnDemandChartHistoryPaginationTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private class RecordingHistoricalCandlesService(
        private val initialCandles: List<MarketCandlePoint>,
        private val olderPages: MutableList<List<MarketCandlePoint>?>
    ) : CoinbaseHistoricalCandlesService {

        data class OlderFetchCall(
            val symbol: String,
            val daysValue: Int,
            val beforeTimestampMillis: Long,
            val requestedRawCandles: Int
        )

        val olderFetchCalls = mutableListOf<OlderFetchCall>()

        override suspend fun fetchCandles(
            coinSymbol: String,
            daysValue: Int,
            forceRefresh: Boolean
        ): List<MarketCandlePoint>? = initialCandles

        override suspend fun fetchOlderCandles(
            coinSymbol: String,
            daysValue: Int,
            beforeTimestampMillis: Long,
            requestedRawCandles: Int
        ): List<MarketCandlePoint>? {
            olderFetchCalls += OlderFetchCall(
                symbol = coinSymbol,
                daysValue = daysValue,
                beforeTimestampMillis = beforeTimestampMillis,
                requestedRawCandles = requestedRawCandles
            )
            return if (olderPages.isNotEmpty()) olderPages.removeAt(0) else emptyList()
        }
    }

    private fun buildHourlyCandles(
        startTimestampMillis: Long,
        count: Int,
        basePrice: Double = 60_000.0
    ): List<MarketCandlePoint> {
        val hourMs = 3_600_000L
        return (0 until count).map { idx ->
            val price = basePrice + idx * 12.5
            MarketCandlePoint(
                timestampMillis = startTimestampMillis + idx * hourMs,
                open = price - 5.0,
                high = price + 15.0,
                low = price - 15.0,
                close = price,
                volume = 120.0 + idx
            )
        }
    }

    private fun createViewModel(
        historicalCandlesService: CoinbaseHistoricalCandlesService,
        wsFlow: MutableSharedFlow<LiveMarketStreamEvent> = MutableSharedFlow(extraBufferCapacity = 8)
    ): DetailViewModel {
        val useCase = mockk<DetailUseCase>(relaxed = true)
        val feedsUseCase = mockk<FeedsUseCase>(relaxed = true)
        val favoritesRepo = object : FavoriteCoinsLocalRepository {
            override fun observeFavoriteIds() = flowOf(emptyList<String>())
            override fun observeIsFavorite(coinId: String) = flowOf(false)
            override suspend fun toggleFavorite(coinId: String) = false
            override suspend fun addFavorite(coinId: String) = Unit
            override suspend fun removeFavorite(coinId: String) = Unit
        }
        val portfolioRepo = object : PortfolioLocalRepository {
            override fun observeTransactionsChronological() = flowOf(emptyList<br.com.terras.app.database.portfolio.PortfolioTransactionRecord>())
            override suspend fun getTransactionById(id: Long) = null
            override suspend fun insertTransaction(record: br.com.terras.app.database.portfolio.PortfolioTransactionRecord) = 1L
            override suspend fun updateTransaction(record: br.com.terras.app.database.portfolio.PortfolioTransactionRecord) = Unit
            override suspend fun deleteTransaction(id: Long) = Unit
        }
        val wsService = object : CoinWebSocketService {
            override fun observeLivePrice(coinId: String, coinSymbol: String) = emptyFlow<LivePriceTick>()
            override fun observeLiveCandleBatches(coinId: String, coinSymbol: String) = emptyFlow<List<br.com.terras.app.market.network.LiveCandleTick>>()
            override fun observeLiveMarketStream(coinId: String, coinSymbol: String) = wsFlow
        }
        val orderBookService = object : CoinbaseOrderBookService {
            override suspend fun isPairAvailable(coinSymbol: String) = true
            override fun observeOrderBook(
                coinSymbol: String,
                multiplierFlow: kotlinx.coroutines.flow.StateFlow<br.com.terras.app.market.model.OrderBookMultiplier>
            ) = emptyFlow<br.com.terras.app.market.network.OrderBookStreamEvent>()
        }
        val aiAnalyzer = object : CryptoAiAnalyzer {
            override suspend fun analyzeChart(request: br.com.terras.app.common.ai.AiChartAnalysisRequest) =
                error("Unused")
            override fun analyzeChartStream(request: br.com.terras.app.common.ai.AiChartAnalysisRequest) =
                emptyFlow<br.com.terras.app.common.ai.AiAnalysisStreamEvent<br.com.terras.app.common.ai.AiChartAnalysisReport>>()
            override fun analyzeDayTradeStream(request: br.com.terras.app.common.ai.AiDayTradeAnalysisRequest) =
                emptyFlow<br.com.terras.app.common.ai.AiAnalysisStreamEvent<br.com.terras.app.common.ai.AiFollowUpAnswer>>()
            override suspend fun analyzePortfolio(request: br.com.terras.app.common.ai.AiPortfolioAnalysisRequest) =
                error("Unused")
        }
        val aiHistoryRepo = object : AiAnalysisHistoryRepository {
            override fun currentDayKey() = "2026-12-23"
            override fun observeChartHistoryToday(coinId: String) =
                flowOf(emptyList<br.com.terras.app.common.ai.AiChartHistoryEntry>())
            override suspend fun getChartHistoryToday(coinId: String) =
                emptyList<br.com.terras.app.common.ai.AiChartHistoryEntry>()
            override suspend fun purgeExpiredChartHistory() = Unit
            override suspend fun saveChartAnalysis(
                coinId: String,
                coinSymbol: String,
                timeframeLabel: String,
                chartTypeLabel: String,
                priceFormatted: String,
                report: br.com.terras.app.common.ai.AiChartAnalysisReport,
                createdAtMillis: Long
            ): br.com.terras.app.common.ai.AiChartHistoryEntry = error("Unused")
            override suspend fun updateChartFollowUps(
                historyId: Long,
                followUpTurns: List<br.com.terras.app.common.ai.AiFollowUpTurn>
            ) = Unit
            override fun observePortfolioHistory() =
                flowOf(emptyList<br.com.terras.app.common.ai.AiPortfolioHistoryEntry>())
            override suspend fun getPortfolioHistory() =
                emptyList<br.com.terras.app.common.ai.AiPortfolioHistoryEntry>()
            override suspend fun savePortfolioAnalysis(
                totalBalanceFormatted: String,
                totalInvestedFormatted: String,
                totalPnLFormatted: String,
                unrealizedPnLPercentFormatted: String,
                assetCount: Int,
                transactionCount: Int,
                report: br.com.terras.app.common.ai.AiPortfolioAnalysisReport,
                createdAtMillis: Long
            ): br.com.terras.app.common.ai.AiPortfolioHistoryEntry = error("Unused")
            override suspend fun updatePortfolioFollowUps(
                historyId: Long,
                followUpTurns: List<br.com.terras.app.common.ai.AiFollowUpTurn>
            ) = Unit
            override suspend fun buildPortfolioHistoricalSummary(maxEntries: Int) = emptyList<String>()
        }
        return DetailViewModel(
            useCase = useCase,
            feedsUseCase = feedsUseCase,
            favoriteLocalRepository = favoritesRepo,
            portfolioLocalRepository = portfolioRepo,
            webSocketService = wsService,
            orderBookService = orderBookService,
            aiAnalyzer = aiAnalyzer,
            aiHistoryRepository = aiHistoryRepo,
            historicalCandlesService = historicalCandlesService
        )
    }

    @Test
    fun `requiredWarmupCandles returns zero without indicators and max period minus one when active`() {
        val defaultConfig = ChartIndicatorConfig()

        assertEquals(
            0,
            ChartTechnicalIndicatorCalculator.requiredWarmupCandles(
                activeOverlay = ChartOverlayIndicator.NONE,
                isVwapEnabled = false,
                isVolumeEnabled = false,
                isRsiEnabled = false,
                config = defaultConfig
            )
        )

        assertEquals(
            24,
            ChartTechnicalIndicatorCalculator.requiredWarmupCandles(
                activeOverlay = ChartOverlayIndicator.MA,
                isVwapEnabled = false,
                isVolumeEnabled = false,
                isRsiEnabled = false,
                config = defaultConfig
            )
        )

        val customMa200 = ChartIndicatorConfig.fromCustomLines(
            maLines = listOf(
                IndicatorLineSpec(7, ChartIndicatorConfig.COLOR_AMBER),
                IndicatorLineSpec(200, ChartIndicatorConfig.COLOR_PURPLE)
            ),
            emaLines = defaultConfig.emaLines,
            bollPeriod = 20,
            bollStdDevMultiplier = 2.0
        )
        assertEquals(
            199,
            ChartTechnicalIndicatorCalculator.requiredWarmupCandles(
                activeOverlay = ChartOverlayIndicator.MA,
                isVwapEnabled = false,
                isVolumeEnabled = false,
                isRsiEnabled = true,
                config = customMa200
            )
        )

        assertEquals(
            14,
            ChartTechnicalIndicatorCalculator.requiredWarmupCandles(
                activeOverlay = ChartOverlayIndicator.NONE,
                isVwapEnabled = false,
                isVolumeEnabled = false,
                isRsiEnabled = true,
                config = defaultConfig
            )
        )
    }

    @Test
    fun `mergePrependedOlderCandles prepends strictly older candles and deduplicates timestamps`() {
        val hourMs = 3_600_000L
        val t0 = 1_700_000_000_000L
        val existing = (0 until 5).map { i ->
            DataPoint(
                date = "d",
                y = 100.0 + i,
                xLabel = "$i:00",
                yLabel = "$${100.0 + i}",
                timestampMillis = t0 + i * hourMs
            )
        }
        val olderWithOverlap = listOf(
            MarketCandlePoint(t0 - 2 * hourMs, 97.0, 99.0, 96.0, 98.0, 10.0),
            MarketCandlePoint(t0 - hourMs, 98.0, 100.0, 97.0, 99.0, 11.0),
            MarketCandlePoint(t0, 99.0, 101.0, 98.0, 100.0, 12.0) // overlaps existing[0]
        )

        val merged = mergePrependedOlderCandles(existing, olderWithOverlap)
        assertEquals(7, merged.size)
        assertEquals(t0 - 2 * hourMs, merged.first().timestampMillis)
        assertEquals(t0 + 4 * hourMs, merged.last().timestampMillis)
        assertEquals(100.0, merged[2].y, 1e-6)
    }

    @Test
    fun `computeLineBaseScaleFactor preserves exact point spacing after prepending older points`() {
        val usableSpan = 300f
        val initialCount = 48
        val prepended = 96
        val expandedCount = initialCount + prepended

        val initialScale = computeLineBaseScaleFactor(
            currentCount = initialCount,
            anchorCount = initialCount,
            scrollable = true
        )
        val expandedScale = computeLineBaseScaleFactor(
            currentCount = expandedCount,
            anchorCount = initialCount,
            scrollable = true
        )

        val initialSpacing = (usableSpan * initialScale) / (initialCount - 1)
        val expandedSpacing = (usableSpan * expandedScale) / (expandedCount - 1)
        assertEquals(initialSpacing, expandedSpacing, 1e-4f)

        val timestamps = (0 until expandedCount).map { 1_000L + it * 60_000L }
        val prevFirstTs = timestamps[prepended]
        assertEquals(prepended, computePrependedItemCount(prevFirstTs, timestamps))
    }

    @Test
    fun `initial chart load without indicators does not fetch older history, then toggling MA warms up completely`() = runTest {
        val hourMs = 3_600_000L
        val baseStart = 1_750_000_000_000L
        val initialCandles = buildHourlyCandles(startTimestampMillis = baseStart, count = 48)
        val warmupCandles = buildHourlyCandles(startTimestampMillis = baseStart - 28 * hourMs, count = 28)

        val service = RecordingHistoricalCandlesService(
            initialCandles = initialCandles,
            olderPages = mutableListOf(warmupCandles)
        )
        val viewModel = createViewModel(service)

        viewModel.handleIntent(DetailViewModel.DetailIntent.LoadChart(id = "bitcoin", days = DaysOfChart.HOUR_1.value))
        advanceUntilIdle()

        // No indicators active -> zero on-demand older history requests!
        assertTrue(service.olderFetchCalls.isEmpty())
        val initialChart = viewModel.chart.value as DetailViewModel.DetailState.SuccessChart
        assertEquals(48, initialChart.chart.chartData.size)

        // Enabling MA (defaults MA7 / MA25) triggers on-demand warm-up fetch
        viewModel.handleIntent(DetailViewModel.DetailIntent.ToggleChartIndicator(ChartOverlayIndicator.MA))
        advanceUntilIdle()

        assertEquals(1, service.olderFetchCalls.size)
        assertEquals(baseStart, service.olderFetchCalls.first().beforeTimestampMillis)

        val warmedChart = viewModel.chart.value as DetailViewModel.DetailState.SuccessChart
        assertEquals(48 + 28, warmedChart.chart.chartData.size)

        // Verify MA(25) is now non-null across 100% of the original 48-candle visible window!
        val prices = warmedChart.chart.chartData.map { it.y }
        val ma25 = ChartTechnicalIndicatorCalculator.calculateSma(prices, 25)
        for (idx in 28 until prices.size) {
            assertNotNull("Expected MA(25) to be fully warmed up at index $idx", ma25[idx])
        }
    }

    @Test
    fun `left-edge scroll pagination loads older pages on demand and stops cleanly at end of history`() = runTest {
        val hourMs = 3_600_000L
        val baseStart = 1_750_000_000_000L
        val initialCandles = buildHourlyCandles(startTimestampMillis = baseStart, count = 48)
        val page1 = buildHourlyCandles(startTimestampMillis = baseStart - 48 * hourMs, count = 48)

        val service = RecordingHistoricalCandlesService(
            initialCandles = initialCandles,
            olderPages = mutableListOf(page1, emptyList())
        )
        val viewModel = createViewModel(service)

        viewModel.handleIntent(DetailViewModel.DetailIntent.LoadChart(id = "bitcoin", days = DaysOfChart.HOUR_1.value))
        advanceUntilIdle()
        assertTrue(viewModel.chartHistoryPagination.value.hasMoreOlderHistory)

        // First left-edge scroll fetches page 1
        viewModel.handleIntent(DetailViewModel.DetailIntent.LoadOlderChartHistory)
        advanceUntilIdle()
        assertEquals(1, service.olderFetchCalls.size)
        val afterPage1 = viewModel.chart.value as DetailViewModel.DetailState.SuccessChart
        assertEquals(96, afterPage1.chart.chartData.size)
        assertTrue(viewModel.chartHistoryPagination.value.hasMoreOlderHistory)
        assertFalse(viewModel.chartHistoryPagination.value.isLoadingOlder)

        // Second left-edge scroll receives emptyList() -> reaches history start
        viewModel.handleIntent(DetailViewModel.DetailIntent.LoadOlderChartHistory)
        advanceUntilIdle()
        assertEquals(2, service.olderFetchCalls.size)
        assertFalse(viewModel.chartHistoryPagination.value.hasMoreOlderHistory)

        // Subsequent scroll trigger does NOT hit network again
        viewModel.handleIntent(DetailViewModel.DetailIntent.LoadOlderChartHistory)
        advanceUntilIdle()
        assertEquals(2, service.olderFetchCalls.size)
    }

    @Test
    fun `live price rollover after history expansion preserves prepended older candles`() = runTest {
        val hourMs = 3_600_000L
        val baseStart = 1_750_000_000_000L
        val initialCandles = buildHourlyCandles(startTimestampMillis = baseStart, count = 48)
        val page1 = buildHourlyCandles(startTimestampMillis = baseStart - 48 * hourMs, count = 48)
        val wsFlow = MutableSharedFlow<LiveMarketStreamEvent>(extraBufferCapacity = 8)

        val service = RecordingHistoricalCandlesService(
            initialCandles = initialCandles,
            olderPages = mutableListOf(page1)
        )
        val viewModel = createViewModel(service, wsFlow)

        viewModel.handleIntent(DetailViewModel.DetailIntent.LoadChart(id = "bitcoin", days = DaysOfChart.HOUR_1.value))
        advanceUntilIdle()
        viewModel.handleIntent(DetailViewModel.DetailIntent.LoadOlderChartHistory)
        advanceUntilIdle()

        val expandedBeforeLive = (viewModel.chart.value as DetailViewModel.DetailState.SuccessChart).chart.chartData
        assertEquals(96, expandedBeforeLive.size)

        // Turn on real-time and emit a tick in the next hourly bucket (triggering candle rollover)
        viewModel.handleIntent(DetailViewModel.DetailIntent.ToggleRealTime(true, "bitcoin", "BTC"))
        advanceUntilIdle()
        val nextHourTs = expandedBeforeLive.last().timestampMillis + hourMs
        wsFlow.tryEmit(
            LiveMarketStreamEvent.PriceTick(
                LivePriceTick(
                    coinId = "bitcoin",
                    vsCurrency = "usd",
                    price = 62_500.0,
                    change24h = 2.1,
                    timestampMillis = nextHourTs,
                    source = LivePriceSource.WEBSOCKET
                )
            )
        )
        advanceUntilIdle()

        val afterLiveRollover = (viewModel.chart.value as DetailViewModel.DetailState.SuccessChart).chart.chartData
        assertEquals(97, afterLiveRollover.size)
        assertEquals(page1.first().timestampMillis, afterLiveRollover.first().timestampMillis)
    }
}
