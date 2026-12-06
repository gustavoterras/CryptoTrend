package br.com.terras.app.coins.alerts

import br.com.terras.app.coingecko.price.CoinGeckoSimplePriceService
import br.com.terras.app.coingecko.price.SimpleCoinPrice
import br.com.terras.app.coins.MainDispatcherRule
import br.com.terras.app.database.alerts.CreatePriceAlertRequest
import br.com.terras.app.database.alerts.PriceAlertDirection
import br.com.terras.app.database.alerts.PriceAlertLocalRepository
import br.com.terras.app.database.alerts.PriceAlertRecord
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
    fun `PriceAlertsViewModel delegates toggle, delete, updateAlert, and refreshLivePrices`() = runTest {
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
        val repository = FakePriceAlertRepository(listOf(sampleAlert))
        val priceService = FakeSimplePriceService(
            mapOf("bitcoin" to SimpleCoinPrice(price = 385_000.0, change24h = 1.5, lastUpdatedAtSeconds = 1L))
        )
        val viewModel = PriceAlertsViewModel(
            alertRepository = repository,
            simplePriceService = priceService
        )

        viewModel.toggleAlert(5L, false)
        viewModel.deleteAlert(6L)
        viewModel.clearTriggeredHistory()

        assertEquals(listOf(5L to false), repository.toggledCalls)
        assertEquals(listOf(6L), repository.deletedIds)
        assertEquals(1, repository.clearedHistoryCount)

        viewModel.updateAlert(
            alert = sampleAlert,
            newDirection = PriceAlertDirection.BELOW,
            newTargetPrice = 360_000.0
        )
        assertEquals(1, repository.createdRequests.size)
        assertEquals(PriceAlertDirection.BELOW, repository.createdRequests.single().direction)
        assertEquals(360_000.0, repository.createdRequests.single().targetPrice, 0.0)
        assertEquals(listOf(6L, 5L), repository.deletedIds)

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

        override suspend fun setEnabled(alertId: Long, enabled: Boolean) {
            toggledCalls += (alertId to enabled)
        }

        override suspend fun markTriggered(alertId: Long, triggeredPrice: Double, triggeredAtMillis: Long) = Unit

        override suspend fun deleteAlert(alertId: Long) {
            deletedIds += alertId
        }

        override suspend fun clearTriggeredHistory() {
            clearedHistoryCount++
        }
    }
}
