package br.com.terras.app.database.alerts

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RoomPriceAlertLocalRepositoryTest {

    private val dao = FakePriceAlertDao()
    private val scheduler = RecordingPriceAlertScheduler()
    private val repository = RoomPriceAlertLocalRepository(dao = dao, scheduler = scheduler)

    @Test
    fun `createAlert normalizes fields, inserts row, and schedules periodic worker`() = runTest {
        val insertedId = repository.createAlert(
            CreatePriceAlertRequest(
                coinId = "  bitcoin ",
                coinSymbol = "btc",
                coinName = "Bitcoin ",
                coinImageUrl = "https://img/btc.png",
                vsCurrency = "BRL",
                direction = PriceAlertDirection.ABOVE,
                targetPrice = 400_000.0
            )
        )

        assertTrue(insertedId > 0L)
        val stored = dao.currentEntities().single()
        assertEquals("bitcoin", stored.coinId)
        assertEquals("BTC", stored.coinSymbol)
        assertEquals("Bitcoin", stored.coinName)
        assertEquals("brl", stored.vsCurrency)
        assertEquals("ABOVE", stored.direction)
        assertEquals(400_000.0, stored.targetPrice, 0.0)
        assertTrue(stored.isEnabled)
        assertEquals(listOf(true), scheduler.syncCalls)
    }

    @Test
    fun `createAlert rejects invalid target price without hitting dao`() = runTest {
        val result = repository.createAlert(
            CreatePriceAlertRequest(
                coinId = "bitcoin",
                coinSymbol = "BTC",
                coinName = "Bitcoin",
                coinImageUrl = "",
                vsCurrency = "usd",
                direction = PriceAlertDirection.BELOW,
                targetPrice = -10.0
            )
        )

        assertEquals(-1L, result)
        assertTrue(dao.currentEntities().isEmpty())
        assertTrue(scheduler.syncCalls.isEmpty())
    }

    @Test
    fun `markTriggered and deleteAlert cancel schedule when no active alerts remain`() = runTest {
        val id = repository.createAlert(
            CreatePriceAlertRequest(
                coinId = "bitcoin",
                coinSymbol = "BTC",
                coinName = "Bitcoin",
                coinImageUrl = "",
                vsCurrency = "usd",
                direction = PriceAlertDirection.ABOVE,
                targetPrice = 90_000.0
            )
        )
        scheduler.syncCalls.clear()

        repository.markTriggered(
            alertId = id,
            triggeredPrice = 95_000.0,
            repeating = false,
            triggeredAtMillis = 1_234L
        )
        val triggered = dao.currentEntities().single()
        assertFalse(triggered.isEnabled)
        assertEquals(1_234L, triggered.triggeredAtMillis)
        assertEquals(95_000.0, triggered.lastTriggeredPrice ?: 0.0, 0.0)
        assertEquals(listOf(false), scheduler.syncCalls)

        repository.deleteAlert(alertId = id)
        assertTrue(dao.currentEntities().isEmpty())
        assertEquals(listOf(false, false), scheduler.syncCalls)
    }

    @Test
    fun `repeating frequency keeps alert enabled on markTriggered and enforces cooldown`() = runTest {
        val dailyId = repository.createAlert(
            CreatePriceAlertRequest(
                coinId = "bitcoin",
                coinSymbol = "BTC",
                coinName = "Bitcoin",
                coinImageUrl = "",
                vsCurrency = "usd",
                direction = PriceAlertDirection.ABOVE,
                targetPrice = 90_000.0,
                repeatEnabled = true,
                repeatIntervalMinutes = 1440
            )
        )
        scheduler.syncCalls.clear()

        val t0 = 1_000_000_000L
        repository.markTriggered(
            alertId = dailyId,
            triggeredPrice = 91_500.0,
            repeating = true,
            triggeredAtMillis = t0
        )

        val storedAfterTrigger = repository.observeAllAlerts().first().single()
        assertTrue(storedAfterTrigger.isEnabled)
        assertEquals(ConfluenceAlertFrequency.ONCE_A_DAY, storedAfterTrigger.frequency)
        assertFalse(storedAfterTrigger.canTriggerAt(t0 + 60 * 60_000L))
        assertTrue(storedAfterTrigger.canTriggerAt(t0 + 24 * 60 * 60_000L))
        assertEquals(listOf(true), scheduler.syncCalls)

        repository.updateAlert(
            UpdatePriceAlertRequest(
                alertId = dailyId,
                direction = PriceAlertDirection.BELOW,
                targetPrice = 85_000.0,
                repeatEnabled = true,
                repeatIntervalMinutes = 15
            )
        )
        val updated = repository.observeAllAlerts().first().single()
        assertEquals(PriceAlertDirection.BELOW, updated.direction)
        assertEquals(85_000.0, updated.targetPrice, 0.0)
        assertEquals(ConfluenceAlertFrequency.ALWAYS, updated.frequency)
        assertTrue(updated.canTriggerAt(t0 + 15 * 60_000L - 60_000L))
    }

    @Test
    fun `observeAllAlerts maps entities and evaluates direction thresholds`() = runTest {
        dao.insertAlert(
            PriceAlertEntity(
                id = 1L,
                coinId = "ethereum",
                coinSymbol = "eth",
                coinName = "Ethereum",
                coinImageUrl = "",
                vsCurrency = "usd",
                direction = "BELOW",
                targetPrice = 2_500.0,
                isEnabled = true
            )
        )

        val records = repository.observeAllAlerts().first()
        assertEquals(1, records.size)
        val record = records.first()
        assertEquals("ETH", record.coinSymbol)
        assertEquals(PriceAlertDirection.BELOW, record.direction)
        assertTrue(record.isSatisfiedBy(2_500.0))
        assertTrue(record.isSatisfiedBy(2_400.0))
        assertFalse(record.isSatisfiedBy(2_600.0))
    }

    private class RecordingPriceAlertScheduler : PriceAlertScheduler {
        val syncCalls = mutableListOf<Boolean>()

        override fun syncSchedule(hasActiveAlerts: Boolean) {
            syncCalls += hasActiveAlerts
        }
    }

    private class FakePriceAlertDao : PriceAlertDao {
        private val state = MutableStateFlow<List<PriceAlertEntity>>(emptyList())
        private var nextId = 1L

        fun currentEntities(): List<PriceAlertEntity> = state.value

        override fun observeAllAlerts(): Flow<List<PriceAlertEntity>> = state

        override fun observeAlertsForCoin(coinId: String): Flow<List<PriceAlertEntity>> =
            state.map { list -> list.filter { it.coinId == coinId } }

        override fun observeActiveAlertsCount(): Flow<Int> =
            state.map { list -> list.count { it.isEnabled } }

        override suspend fun getActiveAlerts(): List<PriceAlertEntity> =
            state.value.filter { it.isEnabled }

        override suspend fun countActiveAlerts(): Int =
            state.value.count { it.isEnabled }

        override suspend fun insertAlert(entity: PriceAlertEntity): Long {
            val assignedId = if (entity.id == 0L) nextId++ else entity.id
            val saved = entity.copy(id = assignedId)
            state.value = state.value.filterNot { it.id == assignedId } + saved
            return assignedId
        }

        override suspend fun updateAlert(
            id: Long,
            direction: String,
            targetPrice: Double,
            repeatEnabled: Boolean,
            repeatIntervalMinutes: Int,
            vsCurrency: String?
        ) {
            state.value = state.value.map {
                if (it.id == id) {
                    it.copy(
                        direction = direction,
                        targetPrice = targetPrice,
                        repeatEnabled = repeatEnabled,
                        repeatIntervalMinutes = repeatIntervalMinutes,
                        vsCurrency = vsCurrency ?: it.vsCurrency
                    )
                } else {
                    it
                }
            }
        }

        override suspend fun setEnabled(id: Long, enabled: Boolean) {
            state.value = state.value.map { if (it.id == id) it.copy(isEnabled = enabled) else it }
        }

        override suspend fun markTriggeredOneShot(id: Long, triggeredAtMillis: Long, triggeredPrice: Double) {
            state.value = state.value.map {
                if (it.id == id) {
                    it.copy(
                        isEnabled = false,
                        triggeredAtMillis = triggeredAtMillis,
                        lastTriggeredPrice = triggeredPrice
                    )
                } else {
                    it
                }
            }
        }

        override suspend fun markTriggeredRepeating(id: Long, triggeredAtMillis: Long, triggeredPrice: Double) {
            state.value = state.value.map {
                if (it.id == id) {
                    it.copy(
                        isEnabled = true,
                        triggeredAtMillis = triggeredAtMillis,
                        lastTriggeredPrice = triggeredPrice
                    )
                } else {
                    it
                }
            }
        }

        override suspend fun deleteById(id: Long) {
            state.value = state.value.filterNot { it.id == id }
        }

        override suspend fun clearTriggeredHistory() {
            state.value = state.value.filterNot { !it.isEnabled && it.triggeredAtMillis != null }
        }
    }
}
