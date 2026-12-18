package br.com.terras.app.cryptotrend.alerts

import br.com.terras.app.coins.detail.domain.DetailUseCase
import br.com.terras.app.coins.detail.domain.model.CoinChartDetailVO
import br.com.terras.app.coins.detail.domain.model.CoinDetailPricePercentageVO
import br.com.terras.app.coins.detail.domain.model.CoinDetailSentimentVO
import br.com.terras.app.coins.detail.domain.model.CoinDetailVO
import br.com.terras.app.coins.detail.domain.model.CoinInsightVO
import br.com.terras.app.coins.detail.domain.model.DataPoint
import br.com.terras.app.coins.detail.domain.model.OrderBookMultiplier
import br.com.terras.app.coins.detail.network.CoinbaseOrderBookService
import br.com.terras.app.coins.detail.network.OrderBookStreamEvent
import br.com.terras.app.database.alerts.ConfluenceAlertCondition
import br.com.terras.app.database.alerts.ConfluenceAlertHorizon
import br.com.terras.app.database.alerts.ConfluenceAlertLocalRepository
import br.com.terras.app.database.alerts.ConfluenceAlertRecord
import br.com.terras.app.database.alerts.ConfluenceTradeType
import br.com.terras.app.database.alerts.CreateConfluenceAlertRequest
import br.com.terras.app.database.alerts.PriceAlertScheduler
import br.com.terras.app.database.alerts.UpdateConfluenceAlertRequest
import br.com.terras.app.dsm.ui.component.TrendColor
import br.com.terras.app.onchain.repository.NoOpWhaleActivityRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfluenceAlertEvaluatorTest {

    @Test
    fun `evaluateActiveAlerts returns true and cancels schedule when no active alerts exist`() = runTest {
        val repo = FakeConfluenceAlertRepository(emptyList())
        val scheduler = RecordingScheduler()
        val evaluator = ConfluenceAlertEvaluator(
            confluenceAlertRepository = repo,
            detailUseCase = FakeDetailUseCase(),
            orderBookService = UnavailableOrderBookService,
            whaleActivityRepository = NoOpWhaleActivityRepository,
            scheduler = scheduler
        )
        var triggerCalls = 0

        val ok = evaluator.evaluateActiveAlerts { _, _ -> triggerCalls++ }

        assertTrue(ok)
        assertEquals(0, triggerCalls)
        assertEquals(listOf(false), scheduler.syncCalls)
    }

    @Test
    fun `evaluateActiveAlerts triggers bullish alert, marks repeating, and skips cooldown alerts`() = runTest {
        val now = 2_000_000L
        val eligibleBuy = ConfluenceAlertRecord(
            id = 1L,
            coinId = "bitcoin",
            coinSymbol = "BTC",
            coinName = "Bitcoin",
            coinImageUrl = "",
            tradeType = ConfluenceTradeType.BUY,
            horizon = ConfluenceAlertHorizon.SHORT_TERM,
            condition = ConfluenceAlertCondition.ABOVE,
            targetScore = 20,
            repeatEnabled = true,
            repeatIntervalMinutes = 15,
            isEnabled = true,
            createdAtMillis = 100L
        )
        val cooldownAlert = eligibleBuy.copy(
            id = 2L,
            repeatIntervalMinutes = 30,
            triggeredAtMillis = now - 5 * 60_000L
        )
        val repo = FakeConfluenceAlertRepository(listOf(eligibleBuy, cooldownAlert))
        val evaluator = ConfluenceAlertEvaluator(
            confluenceAlertRepository = repo,
            detailUseCase = FakeDetailUseCase(
                detailResult = Result.success(bullishCoinDetail()),
                chartResult = Result.success(bullishChartDetail())
            ),
            orderBookService = UnavailableOrderBookService,
            whaleActivityRepository = NoOpWhaleActivityRepository,
            scheduler = RecordingScheduler()
        )

        val firedIds = mutableListOf<Long>()
        val ok = evaluator.evaluateActiveAlerts(nowMillis = now) { alert, _ ->
            firedIds += alert.id
        }

        assertTrue(ok)
        assertEquals(listOf(1L), firedIds)
        assertEquals(1, repo.markedCalls.size)
        val marked = repo.markedCalls.single()
        assertEquals(1L, marked.alertId)
        assertTrue(marked.repeating)
        assertEquals(now, marked.triggeredAtMillis)
        assertTrue(marked.triggeredScore >= 20)
    }

    @Test
    fun `evaluateActiveAlerts returns false on detail and chart failure so WorkManager retries`() = runTest {
        val alert = ConfluenceAlertRecord(
            id = 10L,
            coinId = "bitcoin",
            coinSymbol = "BTC",
            coinName = "Bitcoin",
            coinImageUrl = "",
            tradeType = ConfluenceTradeType.SELL,
            horizon = ConfluenceAlertHorizon.SWING,
            condition = ConfluenceAlertCondition.BELOW,
            targetScore = -40,
            repeatEnabled = false,
            repeatIntervalMinutes = 15,
            isEnabled = true,
            createdAtMillis = 100L
        )
        val repo = FakeConfluenceAlertRepository(listOf(alert))
        val evaluator = ConfluenceAlertEvaluator(
            confluenceAlertRepository = repo,
            detailUseCase = FakeDetailUseCase(
                detailResult = Result.failure(RuntimeException("503")),
                chartResult = Result.failure(RuntimeException("503"))
            ),
            orderBookService = UnavailableOrderBookService,
            whaleActivityRepository = NoOpWhaleActivityRepository,
            scheduler = RecordingScheduler()
        )

        val ok = evaluator.evaluateActiveAlerts { _, _ -> }

        assertFalse(ok)
        assertTrue(repo.markedCalls.isEmpty())
    }

    @Test
    fun `evaluateActiveAlerts does not trigger when active pillars are in conflict`() = runTest {
        val alert = ConfluenceAlertRecord(
            id = 20L,
            coinId = "bitcoin",
            coinSymbol = "BTC",
            coinName = "Bitcoin",
            coinImageUrl = "",
            tradeType = ConfluenceTradeType.BUY,
            horizon = ConfluenceAlertHorizon.SHORT_TERM,
            condition = ConfluenceAlertCondition.ABOVE,
            targetScore = 22,
            repeatEnabled = false,
            repeatIntervalMinutes = 15,
            isEnabled = true,
            createdAtMillis = 100L
        )
        assertTrue(alert.isSatisfiedBy(score = 35, activePillarCount = 3, hasConflict = false))
        assertFalse(alert.isSatisfiedBy(score = 35, activePillarCount = 3, hasConflict = true))

        // Bullish chart vs strongly bearish sentiment -> triggers pillar conflict in calculator
        val bearishSentimentDetail = bullishCoinDetail().copy(
            priceChangePercentageList = listOf(
                CoinDetailPricePercentageVO("1H", "-4.5%", TrendColor.DOWN, rawPercentage = -4.5),
                CoinDetailPricePercentageVO("1D", "-12.0%", TrendColor.DOWN, rawPercentage = -12.0)
            ),
            extraPriceChangePercentageList = listOf(
                CoinDetailPricePercentageVO("7D", "-18.0%", TrendColor.DOWN, rawPercentage = -18.0)
            ),
            sentiment = CoinDetailSentimentVO(
                upPercentage = 20.0,
                downPercentage = 80.0,
                upLabel = "20%",
                downLabel = "80%"
            )
        )
        val repo = FakeConfluenceAlertRepository(listOf(alert))
        val evaluator = ConfluenceAlertEvaluator(
            confluenceAlertRepository = repo,
            detailUseCase = FakeDetailUseCase(
                detailResult = Result.success(bearishSentimentDetail),
                chartResult = Result.success(bullishChartDetail())
            ),
            orderBookService = UnavailableOrderBookService,
            whaleActivityRepository = NoOpWhaleActivityRepository,
            scheduler = RecordingScheduler()
        )

        val firedIds = mutableListOf<Long>()
        val ok = evaluator.evaluateActiveAlerts(nowMillis = 2_000_000L) { a, _ ->
            firedIds += a.id
        }

        assertTrue(ok)
        assertTrue(firedIds.isEmpty())
        assertTrue(repo.markedCalls.isEmpty())
    }

    private fun bullishCoinDetail(): CoinDetailVO = CoinDetailVO(
        symbol = "BTC",
        name = "Bitcoin",
        image = "",
        marketCapRank = "1",
        price = "$90,000",
        priceChangePercentageList = listOf(
            CoinDetailPricePercentageVO("1H", "+1.2%", TrendColor.UP, rawPercentage = 1.2),
            CoinDetailPricePercentageVO("1D", "+6.5%", TrendColor.UP, rawPercentage = 6.5)
        ),
        marketDataList = emptyList(),
        trendColor = TrendColor.UP,
        rawPrice = 90_000.0,
        extraPriceChangePercentageList = listOf(
            CoinDetailPricePercentageVO("7D", "+12.0%", TrendColor.UP, rawPercentage = 12.0)
        ),
        sentiment = CoinDetailSentimentVO(
            upPercentage = 78.0,
            downPercentage = 22.0,
            upLabel = "78%",
            downLabel = "22%"
        )
    )

    private fun bullishChartDetail(): CoinChartDetailVO {
        // Gentle zigzag uptrend with a brief pullback before the final bounce so
        // EMA9 > EMA21, price > EMA9, and RSI stays below overbought (< 70).
        val prices = listOf(
            82_000.0, 82_600.0, 82_200.0, 83_000.0, 82_500.0, 83_400.0, 82_900.0, 83_900.0,
            83_400.0, 84_500.0, 84_000.0, 85_200.0, 84_700.0, 85_900.0, 85_300.0, 86_600.0,
            86_000.0, 87_200.0, 86_600.0, 87_800.0, 87_100.0, 88_400.0, 87_600.0, 88_900.0,
            88_100.0, 89_300.0, 88_400.0, 89_500.0, 88_600.0, 89_100.0, 88_200.0, 89_600.0
        )
        val points = prices.mapIndexed { i, price ->
            DataPoint(
                date = "d$i",
                y = price,
                xLabel = "h$i",
                yLabel = "$price",
                volume = if (i == prices.lastIndex) 3_000_000.0 else 1_000_000.0
            )
        }
        return CoinChartDetailVO(chartData = points)
    }

    private object UnavailableOrderBookService : CoinbaseOrderBookService {
        override suspend fun isPairAvailable(coinSymbol: String): Boolean = false

        override fun observeOrderBook(
            coinSymbol: String,
            multiplier: StateFlow<OrderBookMultiplier>
        ): Flow<OrderBookStreamEvent> = flowOf(OrderBookStreamEvent.Unavailable)
    }

    private class FakeDetailUseCase(
        private val detailResult: Result<CoinDetailVO> = Result.failure(IllegalStateException("empty")),
        private val chartResult: Result<CoinChartDetailVO> = Result.failure(IllegalStateException("empty"))
    ) : DetailUseCase {
        override suspend fun getDetailById(id: String): Result<CoinDetailVO> = detailResult
        override suspend fun getChartDetailById(id: String, days: Int): Result<CoinChartDetailVO> = chartResult
        override suspend fun getInsightsByCoinId(coinId: String): Result<List<CoinInsightVO>> = Result.success(emptyList())
    }

    private class RecordingScheduler : PriceAlertScheduler {
        val syncCalls = mutableListOf<Boolean>()
        override fun syncSchedule(hasActiveAlerts: Boolean) {
            syncCalls += hasActiveAlerts
        }
    }

    private data class MarkedCall(
        val alertId: Long,
        val triggeredScore: Int,
        val repeating: Boolean,
        val triggeredAtMillis: Long
    )

    private class FakeConfluenceAlertRepository(
        initial: List<ConfluenceAlertRecord>
    ) : ConfluenceAlertLocalRepository {
        private val state = MutableStateFlow(initial)
        val markedCalls = mutableListOf<MarkedCall>()

        override fun observeAllAlerts(): Flow<List<ConfluenceAlertRecord>> = state
        override fun observeAlertsForCoin(coinId: String): Flow<List<ConfluenceAlertRecord>> =
            state.map { list -> list.filter { it.coinId == coinId } }
        override fun observeActiveAlertsCount(): Flow<Int> = state.map { list -> list.count { it.isEnabled } }
        override suspend fun getActiveAlerts(): List<ConfluenceAlertRecord> = state.value.filter { it.isEnabled }
        override suspend fun createAlert(request: CreateConfluenceAlertRequest): Long = 1L
        override suspend fun updateAlert(request: UpdateConfluenceAlertRequest) = Unit
        override suspend fun setEnabled(alertId: Long, enabled: Boolean) = Unit
        override suspend fun markTriggered(
            alertId: Long,
            triggeredScore: Int,
            repeating: Boolean,
            triggeredAtMillis: Long
        ) {
            markedCalls += MarkedCall(alertId, triggeredScore, repeating, triggeredAtMillis)
        }
        override suspend fun deleteAlert(alertId: Long) = Unit
        override suspend fun clearTriggeredHistory() = Unit
        override suspend fun hasActiveAlerts(): Boolean = state.value.any { it.isEnabled }
    }
}
