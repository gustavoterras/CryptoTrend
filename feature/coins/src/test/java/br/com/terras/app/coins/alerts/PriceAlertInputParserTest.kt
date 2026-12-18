package br.com.terras.app.coins.alerts

import br.com.terras.app.coingecko.price.CoinGeckoSimplePriceService
import br.com.terras.app.coingecko.price.SimpleCoinPrice
import br.com.terras.app.coins.MainDispatcherRule
import br.com.terras.app.database.alerts.ConfluenceAlertCondition
import br.com.terras.app.database.alerts.ConfluenceAlertFrequency
import br.com.terras.app.database.alerts.ConfluenceAlertHorizon
import br.com.terras.app.database.alerts.ConfluenceAlertLocalRepository
import br.com.terras.app.database.alerts.ConfluenceAlertRecord
import br.com.terras.app.database.alerts.ConfluenceTradeType
import br.com.terras.app.database.alerts.CreateConfluenceAlertRequest
import br.com.terras.app.database.alerts.CreatePriceAlertRequest
import br.com.terras.app.database.alerts.PriceAlertDirection
import br.com.terras.app.database.alerts.PriceAlertLocalRepository
import br.com.terras.app.database.alerts.PriceAlertRecord
import br.com.terras.app.database.alerts.UpdateConfluenceAlertRequest
import br.com.terras.app.database.alerts.UpdatePriceAlertRequest
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class PriceAlertInputParserTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `parseAlertTargetPriceInput supports dot, comma, and grouped numbers`() {
        assertEquals(65000.5, parseAlertTargetPriceInput("65000.50")!!, 0.0001)
        assertEquals(350000.25, parseAlertTargetPriceInput("350000,25")!!, 0.0001)
        assertEquals(350000.25, parseAlertTargetPriceInput("350.000,25")!!, 0.0001)
        assertEquals(65000.75, parseAlertTargetPriceInput("65,000.75")!!, 0.0001)
        assertNull(parseAlertTargetPriceInput(""))
        assertNull(parseAlertTargetPriceInput("0"))
        assertNull(parseAlertTargetPriceInput("-10"))
        assertNull(parseAlertTargetPriceInput("abc"))
    }

    @Test
    fun `formatEditableTargetPrice trims trailing zeros cleanly`() {
        assertEquals("350000", formatEditableTargetPrice(350000.0))
        assertEquals("1.25", formatEditableTargetPrice(1.25))
        assertEquals("0.0045", formatEditableTargetPrice(0.0045))
        assertEquals("", formatEditableTargetPrice(0.0))
    }

    @Test
    fun `parseConfluenceTargetScoreInput validates signed integers between -100 and 100`() {
        assertEquals(55, parseConfluenceTargetScoreInput("55"))
        assertEquals(100, parseConfluenceTargetScoreInput("+100"))
        assertEquals(-55, parseConfluenceTargetScoreInput(" -55 "))
        assertEquals(0, parseConfluenceTargetScoreInput("0"))
        assertEquals(-100, parseConfluenceTargetScoreInput("-100"))
        assertNull(parseConfluenceTargetScoreInput("101"))
        assertNull(parseConfluenceTargetScoreInput("-101"))
        assertNull(parseConfluenceTargetScoreInput(""))
        assertNull(parseConfluenceTargetScoreInput("abc"))
        assertEquals("+55", formatConfluenceSignedScore(55))
        assertEquals("-35", formatConfluenceSignedScore(-35))
        assertEquals("0", formatConfluenceSignedScore(0))
    }

    @Test
    fun `ConfluenceAlertSignalPreset maps stored thresholds to the four signal levels`() {
        assertEquals(
            ConfluenceAlertSignalPreset.BUY,
            ConfluenceAlertSignalPreset.fromAlert(ConfluenceAlertCondition.ABOVE, 22)
        )
        assertEquals(
            ConfluenceAlertSignalPreset.BUY,
            ConfluenceAlertSignalPreset.fromAlert(ConfluenceAlertCondition.ABOVE, 18)
        )
        assertEquals(
            ConfluenceAlertSignalPreset.STRONG_BUY,
            ConfluenceAlertSignalPreset.fromAlert(ConfluenceAlertCondition.ABOVE, 55)
        )
        assertEquals(
            ConfluenceAlertSignalPreset.SELL,
            ConfluenceAlertSignalPreset.fromAlert(ConfluenceAlertCondition.BELOW, -22)
        )
        assertEquals(
            ConfluenceAlertSignalPreset.STRONG_SELL,
            ConfluenceAlertSignalPreset.fromAlert(ConfluenceAlertCondition.BELOW, -55)
        )
        assertEquals(
            ConfluenceAlertSignalPreset.STRONG_SELL,
            ConfluenceAlertSignalPreset.fromAlert(ConfluenceAlertCondition.BELOW, -75)
        )
    }

    @Test
    fun `PriceAlertsViewModel delegates toggle, delete, updateAlert, confluence alerts, and refreshLivePrices`() = runTest {
        val sampleAlert = PriceAlertRecord(
            id = 5L,
            coinId = "bitcoin",
            coinSymbol = "BTC",
            coinName = "Bitcoin",
            coinImageUrl = "https://img/btc.png",
            vsCurrency = "brl",
            direction = PriceAlertDirection.ABOVE,
            targetPrice = 400_000.0,
            isEnabled = true,
            createdAtMillis = 100L
        )
        val sampleConfluenceAlert = ConfluenceAlertRecord(
            id = 12L,
            coinId = "bitcoin",
            coinSymbol = "BTC",
            coinName = "Bitcoin",
            coinImageUrl = "https://img/btc.png",
            tradeType = ConfluenceTradeType.BUY,
            horizon = ConfluenceAlertHorizon.SHORT_TERM,
            condition = ConfluenceAlertCondition.ABOVE,
            targetScore = 55,
            repeatEnabled = true,
            repeatIntervalMinutes = 15,
            isEnabled = true,
            createdAtMillis = 200L
        )
        val repository = FakePriceAlertRepository(listOf(sampleAlert))
        val confluenceRepository = FakeConfluenceAlertRepository(listOf(sampleConfluenceAlert))
        val priceService = FakeSimplePriceService(
            mapOf("bitcoin" to SimpleCoinPrice(price = 385_000.0, change24h = 1.5, lastUpdatedAtSeconds = 1L))
        )
        val viewModel = PriceAlertsViewModel(
            alertRepository = repository,
            simplePriceService = priceService,
            confluenceAlertRepository = confluenceRepository
        )

        assertEquals(2, viewModel.activeAlertsCount.first { it == 2 })

        viewModel.toggleAlert(5L, false)
        viewModel.deleteAlert(6L)
        viewModel.toggleConfluenceAlert(12L, false)
        viewModel.deleteConfluenceAlert(13L)
        viewModel.updateConfluenceAlert(
            alertId = 12L,
            submission = ConfluenceAlertFormSubmission(
                horizon = ConfluenceAlertHorizon.SWING,
                condition = ConfluenceAlertCondition.BELOW,
                targetScore = -60,
                frequency = ConfluenceAlertFrequency.ONCE_A_DAY
            )
        )
        viewModel.clearTriggeredHistory()

        assertEquals(listOf(5L to false), repository.toggledCalls)
        assertEquals(listOf(6L), repository.deletedIds)
        assertEquals(1, repository.clearedHistoryCount)
        assertEquals(listOf(12L to false), confluenceRepository.toggledCalls)
        assertEquals(listOf(13L), confluenceRepository.deletedIds)
        assertEquals(1, confluenceRepository.clearedHistoryCount)
        assertEquals(1, confluenceRepository.updatedRequests.size)
        val updatedReq = confluenceRepository.updatedRequests.single()
        assertEquals(ConfluenceTradeType.SELL, updatedReq.tradeType)
        assertEquals(-60, updatedReq.targetScore)
        assertTrue(updatedReq.repeatEnabled)
        assertEquals(1440, updatedReq.repeatIntervalMinutes)

        viewModel.updateAlert(
            alert = sampleAlert,
            newDirection = PriceAlertDirection.BELOW,
            newTargetPrice = 360_000.0,
            newFrequency = ConfluenceAlertFrequency.ONCE_A_DAY
        )
        assertEquals(1, repository.updatedRequests.size)
        val updatedPriceReq = repository.updatedRequests.single()
        assertEquals(5L, updatedPriceReq.alertId)
        assertEquals(PriceAlertDirection.BELOW, updatedPriceReq.direction)
        assertEquals(360_000.0, updatedPriceReq.targetPrice, 0.0)
        assertTrue(updatedPriceReq.repeatEnabled)
        assertEquals(1440, updatedPriceReq.repeatIntervalMinutes)
        assertEquals(listOf(6L), repository.deletedIds)

        viewModel.refreshLivePrices()
        val lookupKey = PriceAlertsViewModel.priceLookupKey("bitcoin", "brl")
        assertEquals(385_000.0, viewModel.livePrices.value[lookupKey] ?: 0.0, 0.0)
    }

    private class FakeSimplePriceService(
        private val prices: Map<String, SimpleCoinPrice>
    ) : CoinGeckoSimplePriceService {
        override suspend fun getSimplePrices(
            ids: List<String>,
            vsCurrency: String
        ): Map<String, SimpleCoinPrice> = prices
    }

    private class FakePriceAlertRepository(
        initialAlerts: List<PriceAlertRecord> = emptyList()
    ) : PriceAlertLocalRepository {
        private val alerts = MutableStateFlow(initialAlerts)
        val createdRequests = mutableListOf<CreatePriceAlertRequest>()
        val updatedRequests = mutableListOf<UpdatePriceAlertRequest>()
        val toggledCalls = mutableListOf<Pair<Long, Boolean>>()
        val deletedIds = mutableListOf<Long>()
        var clearedHistoryCount = 0

        override fun observeAllAlerts(): Flow<List<PriceAlertRecord>> = alerts

        override fun observeAlertsForCoin(coinId: String): Flow<List<PriceAlertRecord>> =
            alerts.map { list -> list.filter { it.coinId == coinId } }

        override fun observeActiveAlertsCount(): Flow<Int> = MutableStateFlow(1)

        override suspend fun hasActiveAlerts(): Boolean = true

        override suspend fun getActiveAlerts(): List<PriceAlertRecord> = alerts.value

        override suspend fun createAlert(request: CreatePriceAlertRequest): Long {
            createdRequests += request
            return 99L
        }

        override suspend fun updateAlert(request: UpdatePriceAlertRequest) {
            updatedRequests += request
        }

        override suspend fun setEnabled(alertId: Long, enabled: Boolean) {
            toggledCalls += (alertId to enabled)
        }

        override suspend fun markTriggered(
            alertId: Long,
            triggeredPrice: Double,
            repeating: Boolean,
            triggeredAtMillis: Long
        ) = Unit

        override suspend fun deleteAlert(alertId: Long) {
            deletedIds += alertId
        }

        override suspend fun clearTriggeredHistory() {
            clearedHistoryCount++
        }
    }

    private class FakeConfluenceAlertRepository(
        initialAlerts: List<ConfluenceAlertRecord> = emptyList()
    ) : ConfluenceAlertLocalRepository {
        private val alerts = MutableStateFlow(initialAlerts)
        val updatedRequests = mutableListOf<UpdateConfluenceAlertRequest>()
        val toggledCalls = mutableListOf<Pair<Long, Boolean>>()
        val deletedIds = mutableListOf<Long>()
        var clearedHistoryCount = 0

        override fun observeAllAlerts(): Flow<List<ConfluenceAlertRecord>> = alerts

        override fun observeAlertsForCoin(coinId: String): Flow<List<ConfluenceAlertRecord>> =
            alerts.map { list -> list.filter { it.coinId == coinId } }

        override fun observeActiveAlertsCount(): Flow<Int> =
            alerts.map { list -> list.count { it.isEnabled } }

        override suspend fun getActiveAlerts(): List<ConfluenceAlertRecord> = alerts.value.filter { it.isEnabled }

        override suspend fun createAlert(request: CreateConfluenceAlertRequest): Long = 100L

        override suspend fun updateAlert(request: UpdateConfluenceAlertRequest) {
            updatedRequests += request
        }

        override suspend fun setEnabled(alertId: Long, enabled: Boolean) {
            toggledCalls += (alertId to enabled)
        }

        override suspend fun markTriggered(
            alertId: Long,
            triggeredScore: Int,
            repeating: Boolean,
            triggeredAtMillis: Long
        ) = Unit

        override suspend fun deleteAlert(alertId: Long) {
            deletedIds += alertId
        }

        override suspend fun clearTriggeredHistory() {
            clearedHistoryCount++
        }

        override suspend fun hasActiveAlerts(): Boolean = alerts.value.any { it.isEnabled }
    }
}
