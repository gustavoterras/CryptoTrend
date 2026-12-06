package br.com.terras.app.cryptotrend.alerts

import br.com.terras.app.coingecko.price.CoinGeckoSimplePriceService
import br.com.terras.app.coingecko.price.SimpleCoinPrice
import br.com.terras.app.database.alerts.CreatePriceAlertRequest
import br.com.terras.app.database.alerts.PriceAlertDirection
import br.com.terras.app.database.alerts.PriceAlertLocalRepository
import br.com.terras.app.database.alerts.PriceAlertRecord
import br.com.terras.app.database.alerts.PriceAlertScheduler
import br.com.terras.app.network.resilience.NoOpNetworkCircuitBreaker
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PriceAlertEvaluatorTest {

    @Test
    fun `evaluateActiveAlerts returns true and cancels schedule when there are no active alerts`() = runTest {
        val repository = FakeAlertRepository(emptyList())
        val priceService = FakeSimplePriceService()
        val scheduler = RecordingScheduler()
        val evaluator = PriceAlertEvaluator(
            alertRepository = repository,
            simplePriceService = priceService,
            circuitBreaker = NoOpNetworkCircuitBreaker,
            scheduler = scheduler
        )
        var triggeredCount = 0

        val result = evaluator.evaluateActiveAlerts { _, _ -> triggeredCount++ }

        assertTrue(result)
        assertEquals(0, triggeredCount)
        assertEquals(listOf(false), scheduler.syncCalls)
        assertTrue(priceService.requestedBatches.isEmpty())
    }

    @Test
    fun `evaluateActiveAlerts batches by currency and triggers only satisfied targets`() = runTest {
        val btcAbove = PriceAlertRecord(
            id = 1L,
            coinId = "bitcoin",
            coinSymbol = "BTC",
            coinName = "Bitcoin",
            coinImageUrl = "",
            vsCurrency = "brl",
            direction = PriceAlertDirection.ABOVE,
            targetPrice = 400_000.0,
            isEnabled = true,
            createdAtMillis = 100L
        )
        val ethBelow = PriceAlertRecord(
            id = 2L,
            coinId = "ethereum",
            coinSymbol = "ETH",
            coinName = "Ethereum",
            coinImageUrl = "",
            vsCurrency = "brl",
            direction = PriceAlertDirection.BELOW,
            targetPrice = 10_000.0,
            isEnabled = true,
            createdAtMillis = 200L
        )
        val solBelow = PriceAlertRecord(
            id = 3L,
            coinId = "solana",
            coinSymbol = "SOL",
            coinName = "Solana",
            coinImageUrl = "",
            vsCurrency = "usd",
            direction = PriceAlertDirection.BELOW,
            targetPrice = 120.0,
            isEnabled = true,
            createdAtMillis = 300L
        )
        val repository = FakeAlertRepository(listOf(btcAbove, ethBelow, solBelow))
        val priceService = FakeSimplePriceService(
            responses = mapOf(
                (listOf("bitcoin", "ethereum") to "brl") to mapOf(
                    "bitcoin" to SimpleCoinPrice(price = 412_000.0, change24h = 2.0, lastUpdatedAtSeconds = 1L),
                    "ethereum" to SimpleCoinPrice(price = 12_500.0, change24h = 1.0, lastUpdatedAtSeconds = 1L)
                ),
                (listOf("solana") to "usd") to mapOf(
                    "solana" to SimpleCoinPrice(price = 115.0, change24h = -4.0, lastUpdatedAtSeconds = 1L)
                )
            )
        )
        val scheduler = RecordingScheduler()
        val evaluator = PriceAlertEvaluator(
            alertRepository = repository,
            simplePriceService = priceService,
            circuitBreaker = NoOpNetworkCircuitBreaker,
            scheduler = scheduler
        )

        val triggered = mutableListOf<Pair<Long, Double>>()
        val result = evaluator.evaluateActiveAlerts(nowMillis = 9_999L) { alert, price ->
            triggered.add(alert.id to price)
        }

        assertTrue(result)
        assertEquals(listOf(1L to 412_000.0, 3L to 115.0), triggered)
        assertEquals(
            listOf(
                Triple(1L, 412_000.0, 9_999L),
                Triple(3L, 115.0, 9_999L)
            ),
            repository.markedTriggeredCalls
        )
    }

    @Test
    fun `evaluateActiveAlerts returns false when network throws so WorkManager can retry`() = runTest {
        val alert = PriceAlertRecord(
            id = 10L,
            coinId = "bitcoin",
            coinSymbol = "BTC",
            coinName = "Bitcoin",
            coinImageUrl = "",
            vsCurrency = "usd",
            direction = PriceAlertDirection.ABOVE,
            targetPrice = 100_000.0,
            isEnabled = true,
            createdAtMillis = 100L
        )
        val repository = FakeAlertRepository(listOf(alert))
        val priceService = FakeSimplePriceService(error = RuntimeException("429"))
        val evaluator = PriceAlertEvaluator(
            alertRepository = repository,
            simplePriceService = priceService,
            circuitBreaker = NoOpNetworkCircuitBreaker,
            scheduler = RecordingScheduler()
        )

        val result = evaluator.evaluateActiveAlerts { _, _ -> }

        assertFalse(result)
        assertTrue(repository.markedTriggeredCalls.isEmpty())
    }

    private class RecordingScheduler : PriceAlertScheduler {
        val syncCalls = mutableListOf<Boolean>()

        override fun syncSchedule(hasActiveAlerts: Boolean) {
            syncCalls += hasActiveAlerts
        }
    }

    private class FakeSimplePriceService(
        private val responses: Map<Pair<List<String>, String>, Map<String, SimpleCoinPrice>> = emptyMap(),
        private val error: Throwable? = null
    ) : CoinGeckoSimplePriceService {
        val requestedBatches = mutableListOf<Pair<List<String>, String>>()

        override suspend fun getSimplePrices(
            ids: List<String>,
            vsCurrency: String
        ): Map<String, SimpleCoinPrice> {
            requestedBatches += (ids to vsCurrency)
            error?.let { throw it }
            return responses[ids to vsCurrency].orEmpty()
        }
    }

    private class FakeAlertRepository(initialAlerts: List<PriceAlertRecord>) : PriceAlertLocalRepository {
        private val state = MutableStateFlow(initialAlerts)
        val markedTriggeredCalls = mutableListOf<Triple<Long, Double, Long>>()

        override fun observeAllAlerts(): Flow<List<PriceAlertRecord>> = state

        override fun observeAlertsForCoin(coinId: String): Flow<List<PriceAlertRecord>> =
            state.map { list -> list.filter { it.coinId == coinId } }

        override fun observeActiveAlertsCount(): Flow<Int> =
            state.map { list -> list.count { it.isEnabled } }

        override suspend fun hasActiveAlerts(): Boolean = state.value.any { it.isEnabled }

        override suspend fun getActiveAlerts(): List<PriceAlertRecord> = state.value.filter { it.isEnabled }

        override suspend fun createAlert(request: CreatePriceAlertRequest): Long = 1L

        override suspend fun setEnabled(alertId: Long, enabled: Boolean) = Unit

        override suspend fun markTriggered(alertId: Long, triggeredPrice: Double, triggeredAtMillis: Long) {
            markedTriggeredCalls += Triple(alertId, triggeredPrice, triggeredAtMillis)
        }

        override suspend fun deleteAlert(alertId: Long) = Unit

        override suspend fun clearTriggeredHistory() = Unit
    }
}
