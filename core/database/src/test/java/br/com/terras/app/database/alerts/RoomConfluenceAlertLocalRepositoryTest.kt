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

class RoomConfluenceAlertLocalRepositoryTest {

    private val dao = FakeConfluenceAlertDao()
    private val scheduler = RecordingPriceAlertScheduler()
    private var otherActiveAlerts = 0
    private val repository = RoomConfluenceAlertLocalRepository(
        dao = dao,
        scheduler = scheduler,
        otherActiveAlertsCount = { otherActiveAlerts }
    )

    @Test
    fun `createAlert normalizes fields, clamps interval to systemic 15m min, and schedules worker`() = runTest {
        val insertedId = repository.createAlert(
            CreateConfluenceAlertRequest(
                coinId = "  bitcoin ",
                coinSymbol = "btc",
                coinName = "Bitcoin ",
                coinImageUrl = "https://img/btc.png",
                tradeType = ConfluenceTradeType.BUY,
                horizon = ConfluenceAlertHorizon.SHORT_TERM,
                condition = ConfluenceAlertCondition.ABOVE,
                targetScore = 55,
                repeatEnabled = true,
                repeatIntervalMinutes = 5
            )
        )

        assertTrue(insertedId > 0L)
        val stored = dao.currentEntities().single()
        assertEquals("bitcoin", stored.coinId)
        assertEquals("BTC", stored.coinSymbol)
        assertEquals("Bitcoin", stored.coinName)
        assertEquals(ConfluenceTradeType.BUY.name, stored.tradeType)
        assertEquals(ConfluenceAlertHorizon.SHORT_TERM.name, stored.horizon)
        assertEquals(ConfluenceAlertCondition.ABOVE.name, stored.condition)
        assertEquals(55, stored.targetScore)
        assertTrue(stored.repeatEnabled)
        assertEquals(ConfluenceAlertRecord.MIN_REPEAT_MINUTES, stored.repeatIntervalMinutes)
        assertTrue(stored.isEnabled)
        assertEquals(listOf(true), scheduler.syncCalls)
    }

    @Test
    fun `createAlert rejects out-of-range score without hitting dao`() = runTest {
        val invalid = repository.createAlert(
            CreateConfluenceAlertRequest(
                coinId = "bitcoin",
                coinSymbol = "BTC",
                coinName = "Bitcoin",
                coinImageUrl = "",
                tradeType = ConfluenceTradeType.SELL,
                horizon = ConfluenceAlertHorizon.SWING,
                condition = ConfluenceAlertCondition.BELOW,
                targetScore = -120,
                repeatEnabled = false,
                repeatIntervalMinutes = 15
            )
        )

        assertEquals(-1L, invalid)
        assertTrue(dao.currentEntities().isEmpty())
        assertTrue(scheduler.syncCalls.isEmpty())
    }

    @Test
    fun `markTriggered keeps repeating alerts enabled and increments count`() = runTest {
        val id = repository.createAlert(
            CreateConfluenceAlertRequest(
                coinId = "bitcoin",
                coinSymbol = "BTC",
                coinName = "Bitcoin",
                coinImageUrl = "",
                tradeType = ConfluenceTradeType.BUY,
                horizon = ConfluenceAlertHorizon.SHORT_TERM,
                condition = ConfluenceAlertCondition.ABOVE,
                targetScore = 40,
                repeatEnabled = true,
                repeatIntervalMinutes = 30
            )
        )
        scheduler.syncCalls.clear()

        repository.markTriggered(
            alertId = id,
            triggeredScore = 64,
            repeating = true,
            triggeredAtMillis = 10_000L
        )

        val stored = dao.currentEntities().single()
        assertTrue(stored.isEnabled)
        assertEquals(10_000L, stored.triggeredAtMillis)
        assertEquals(64, stored.lastTriggeredScore)
        assertEquals(1, stored.triggerCount)
        assertEquals(listOf(true), scheduler.syncCalls)
    }

    @Test
    fun `markTriggered disables one-shot alert and checks otherActiveAlerts before cancelling`() = runTest {
        val id = repository.createAlert(
            CreateConfluenceAlertRequest(
                coinId = "ethereum",
                coinSymbol = "ETH",
                coinName = "Ethereum",
                coinImageUrl = "",
                tradeType = ConfluenceTradeType.SELL,
                horizon = ConfluenceAlertHorizon.SWING,
                condition = ConfluenceAlertCondition.BELOW,
                targetScore = -45,
                repeatEnabled = false,
                repeatIntervalMinutes = 15
            )
        )
        scheduler.syncCalls.clear()

        otherActiveAlerts = 1
        repository.markTriggered(
            alertId = id,
            triggeredScore = -60,
            repeating = false,
            triggeredAtMillis = 20_000L
        )
        assertFalse(dao.currentEntities().single().isEnabled)
        assertEquals(listOf(true), scheduler.syncCalls)

        otherActiveAlerts = 0
        repository.deleteAlert(id)
        assertEquals(listOf(true, false), scheduler.syncCalls)
    }

    @Test
    fun `ConfluenceAlertRecord evaluates threshold, active pillars, and repeat cooldown with jitter tolerance`() {
        val oneShot = ConfluenceAlertRecord(
            id = 1L,
            coinId = "bitcoin",
            coinSymbol = "BTC",
            coinName = "Bitcoin",
            coinImageUrl = "",
            tradeType = ConfluenceTradeType.BUY,
            horizon = ConfluenceAlertHorizon.SHORT_TERM,
            condition = ConfluenceAlertCondition.ABOVE,
            targetScore = 50,
            repeatEnabled = false,
            repeatIntervalMinutes = 15,
            isEnabled = true,
            createdAtMillis = 0L
        )
        assertFalse(oneShot.isSatisfiedBy(score = 80, activePillarCount = 1))
        assertTrue(oneShot.isSatisfiedBy(score = 50, activePillarCount = 2))
        assertFalse(oneShot.isSatisfiedBy(score = 49, activePillarCount = 4))
        assertTrue(oneShot.canTriggerAt(100_000L))

        val triggeredAt = 1_000_000L
        val repeating = oneShot.copy(
            condition = ConfluenceAlertCondition.BELOW,
            targetScore = -35,
            repeatEnabled = true,
            repeatIntervalMinutes = 15,
            triggeredAtMillis = triggeredAt
        )
        assertTrue(repeating.isSatisfiedBy(score = -35, activePillarCount = 2))
        assertFalse(repeating.isSatisfiedBy(score = -20, activePillarCount = 2))
        assertFalse(repeating.canTriggerAt(triggeredAt + (10 * 60_000L)))
        assertTrue(repeating.canTriggerAt(triggeredAt + (14 * 60_000L)))
        assertTrue(repeating.canTriggerAt(triggeredAt + (15 * 60_000L)))
        assertEquals(ConfluenceAlertFrequency.ONCE, oneShot.frequency)
        assertEquals(ConfluenceAlertFrequency.ALWAYS, repeating.frequency)

        val daily = repeating.copy(
            repeatEnabled = true,
            repeatIntervalMinutes = ConfluenceAlertFrequency.ONCE_A_DAY.intervalMinutes,
            triggeredAtMillis = triggeredAt
        )
        assertEquals(ConfluenceAlertFrequency.ONCE_A_DAY, daily.frequency)
        assertFalse(daily.canTriggerAt(triggeredAt + (12 * 60 * 60_000L)))
        assertTrue(daily.canTriggerAt(triggeredAt + (24 * 60 * 60_000L)))
    }

    @Test
    fun `updateAlert updates fields cleanly`() = runTest {
        val id = repository.createAlert(
            CreateConfluenceAlertRequest(
                coinId = "solana",
                coinSymbol = "SOL",
                coinName = "Solana",
                coinImageUrl = "",
                tradeType = ConfluenceTradeType.BUY,
                horizon = ConfluenceAlertHorizon.SHORT_TERM,
                condition = ConfluenceAlertCondition.ABOVE,
                targetScore = 50,
                repeatEnabled = false,
                repeatIntervalMinutes = 15
            )
        )

        repository.updateAlert(
            UpdateConfluenceAlertRequest(
                alertId = id,
                tradeType = ConfluenceTradeType.SELL,
                horizon = ConfluenceAlertHorizon.SWING,
                condition = ConfluenceAlertCondition.BELOW,
                targetScore = -65,
                repeatEnabled = true,
                repeatIntervalMinutes = 60
            )
        )

        val updated = repository.observeAllAlerts().first().single()
        assertEquals(ConfluenceTradeType.SELL, updated.tradeType)
        assertEquals(ConfluenceAlertHorizon.SWING, updated.horizon)
        assertEquals(ConfluenceAlertCondition.BELOW, updated.condition)
        assertEquals(-65, updated.targetScore)
        assertTrue(updated.repeatEnabled)
        assertEquals(60, updated.repeatIntervalMinutes)
    }

    private class RecordingPriceAlertScheduler : PriceAlertScheduler {
        val syncCalls = mutableListOf<Boolean>()

        override fun syncSchedule(hasActiveAlerts: Boolean) {
            syncCalls += hasActiveAlerts
        }
    }

    private class FakeConfluenceAlertDao : ConfluenceAlertDao {
        private val state = MutableStateFlow<List<ConfluenceAlertEntity>>(emptyList())
        private var nextId = 1L

        fun currentEntities(): List<ConfluenceAlertEntity> = state.value

        override fun observeAllAlerts(): Flow<List<ConfluenceAlertEntity>> = state

        override fun observeAlertsForCoin(coinId: String): Flow<List<ConfluenceAlertEntity>> =
            state.map { list -> list.filter { it.coinId == coinId } }

        override fun observeActiveAlertsCount(): Flow<Int> =
            state.map { list -> list.count { it.isEnabled } }

        override suspend fun getActiveAlerts(): List<ConfluenceAlertEntity> =
            state.value.filter { it.isEnabled }

        override suspend fun countActiveAlerts(): Int =
            state.value.count { it.isEnabled }

        override suspend fun insertAlert(entity: ConfluenceAlertEntity): Long {
            val assignedId = if (entity.id == 0L) nextId++ else entity.id
            val saved = entity.copy(id = assignedId)
            state.value = state.value.filterNot { it.id == assignedId } + saved
            return assignedId
        }

        override suspend fun updateAlert(
            id: Long,
            tradeType: String,
            horizon: String,
            condition: String,
            targetScore: Int,
            repeatEnabled: Boolean,
            repeatIntervalMinutes: Int
        ) {
            state.value = state.value.map {
                if (it.id == id) {
                    it.copy(
                        tradeType = tradeType,
                        horizon = horizon,
                        condition = condition,
                        targetScore = targetScore,
                        repeatEnabled = repeatEnabled,
                        repeatIntervalMinutes = repeatIntervalMinutes
                    )
                } else {
                    it
                }
            }
        }

        override suspend fun setEnabled(id: Long, enabled: Boolean) {
            state.value = state.value.map { if (it.id == id) it.copy(isEnabled = enabled) else it }
        }

        override suspend fun markTriggeredOneShot(id: Long, triggeredAtMillis: Long, triggeredScore: Int) {
            state.value = state.value.map {
                if (it.id == id) {
                    it.copy(
                        isEnabled = false,
                        triggeredAtMillis = triggeredAtMillis,
                        lastTriggeredScore = triggeredScore,
                        triggerCount = it.triggerCount + 1
                    )
                } else {
                    it
                }
            }
        }

        override suspend fun markTriggeredRepeating(id: Long, triggeredAtMillis: Long, triggeredScore: Int) {
            state.value = state.value.map {
                if (it.id == id) {
                    it.copy(
                        isEnabled = true,
                        triggeredAtMillis = triggeredAtMillis,
                        lastTriggeredScore = triggeredScore,
                        triggerCount = it.triggerCount + 1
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
