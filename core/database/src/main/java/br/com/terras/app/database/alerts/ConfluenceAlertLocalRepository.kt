package br.com.terras.app.database.alerts

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import java.util.Locale

data class CreateConfluenceAlertRequest(
    val coinId: String,
    val coinSymbol: String,
    val coinName: String,
    val coinImageUrl: String,
    val tradeType: ConfluenceTradeType,
    val horizon: ConfluenceAlertHorizon,
    val condition: ConfluenceAlertCondition,
    val targetScore: Int,
    val repeatEnabled: Boolean,
    val repeatIntervalMinutes: Int
)

data class UpdateConfluenceAlertRequest(
    val alertId: Long,
    val tradeType: ConfluenceTradeType,
    val horizon: ConfluenceAlertHorizon,
    val condition: ConfluenceAlertCondition,
    val targetScore: Int,
    val repeatEnabled: Boolean,
    val repeatIntervalMinutes: Int
)

interface ConfluenceAlertLocalRepository {
    fun observeAllAlerts(): Flow<List<ConfluenceAlertRecord>>
    fun observeAlertsForCoin(coinId: String): Flow<List<ConfluenceAlertRecord>>
    fun observeActiveAlertsCount(): Flow<Int>
    suspend fun getActiveAlerts(): List<ConfluenceAlertRecord>
    suspend fun createAlert(request: CreateConfluenceAlertRequest): Long
    suspend fun updateAlert(request: UpdateConfluenceAlertRequest)
    suspend fun setEnabled(alertId: Long, enabled: Boolean)
    suspend fun markTriggered(
        alertId: Long,
        triggeredScore: Int,
        repeating: Boolean,
        triggeredAtMillis: Long = System.currentTimeMillis()
    )
    suspend fun deleteAlert(alertId: Long)
    suspend fun clearTriggeredHistory()
    suspend fun hasActiveAlerts(): Boolean
}

object NoOpConfluenceAlertLocalRepository : ConfluenceAlertLocalRepository {
    override fun observeAllAlerts(): Flow<List<ConfluenceAlertRecord>> = flowOf(emptyList())
    override fun observeAlertsForCoin(coinId: String): Flow<List<ConfluenceAlertRecord>> = flowOf(emptyList())
    override fun observeActiveAlertsCount(): Flow<Int> = flowOf(0)
    override suspend fun getActiveAlerts(): List<ConfluenceAlertRecord> = emptyList()
    override suspend fun createAlert(request: CreateConfluenceAlertRequest): Long = -1L
    override suspend fun updateAlert(request: UpdateConfluenceAlertRequest) = Unit
    override suspend fun setEnabled(alertId: Long, enabled: Boolean) = Unit
    override suspend fun markTriggered(
        alertId: Long,
        triggeredScore: Int,
        repeating: Boolean,
        triggeredAtMillis: Long
    ) = Unit
    override suspend fun deleteAlert(alertId: Long) = Unit
    override suspend fun clearTriggeredHistory() = Unit
    override suspend fun hasActiveAlerts(): Boolean = false
}

class RoomConfluenceAlertLocalRepository(
    private val dao: ConfluenceAlertDao,
    private val scheduler: PriceAlertScheduler,
    private val otherActiveAlertsCount: suspend () -> Int = { 0 }
) : ConfluenceAlertLocalRepository {

    override fun observeAllAlerts(): Flow<List<ConfluenceAlertRecord>> =
        dao.observeAllAlerts().map { list -> list.map { it.toRecord() } }

    override fun observeAlertsForCoin(coinId: String): Flow<List<ConfluenceAlertRecord>> {
        val cleanId = coinId.trim()
        return dao.observeAlertsForCoin(cleanId).map { list -> list.map { it.toRecord() } }
    }

    override fun observeActiveAlertsCount(): Flow<Int> = dao.observeActiveAlertsCount()

    override suspend fun getActiveAlerts(): List<ConfluenceAlertRecord> =
        dao.getActiveAlerts().map { it.toRecord() }

    override suspend fun createAlert(request: CreateConfluenceAlertRequest): Long {
        val cleanCoinId = request.coinId.trim()
        if (cleanCoinId.isEmpty() ||
            request.targetScore !in ConfluenceAlertRecord.MIN_SCORE..ConfluenceAlertRecord.MAX_SCORE
        ) {
            return -1L
        }
        val enforcedInterval = request.repeatIntervalMinutes
            .coerceAtLeast(ConfluenceAlertRecord.MIN_REPEAT_MINUTES)
        val insertedId = dao.insertAlert(
            ConfluenceAlertEntity(
                coinId = cleanCoinId,
                coinSymbol = request.coinSymbol.trim().uppercase(Locale.US),
                coinName = request.coinName.trim(),
                coinImageUrl = request.coinImageUrl.trim(),
                tradeType = request.tradeType.name,
                horizon = request.horizon.name,
                condition = request.condition.name,
                targetScore = request.targetScore,
                repeatEnabled = request.repeatEnabled,
                repeatIntervalMinutes = enforcedInterval,
                isEnabled = true,
                createdAtMillis = System.currentTimeMillis()
            )
        )
        scheduler.syncSchedule(hasActiveAlerts = true)
        return insertedId
    }

    override suspend fun updateAlert(request: UpdateConfluenceAlertRequest) {
        if (request.targetScore !in ConfluenceAlertRecord.MIN_SCORE..ConfluenceAlertRecord.MAX_SCORE) {
            return
        }
        val enforcedInterval = request.repeatIntervalMinutes
            .coerceAtLeast(ConfluenceAlertRecord.MIN_REPEAT_MINUTES)
        dao.updateAlert(
            id = request.alertId,
            tradeType = request.tradeType.name,
            horizon = request.horizon.name,
            condition = request.condition.name,
            targetScore = request.targetScore,
            repeatEnabled = request.repeatEnabled,
            repeatIntervalMinutes = enforcedInterval
        )
        scheduler.syncSchedule(hasActiveAlerts = true)
    }

    override suspend fun setEnabled(alertId: Long, enabled: Boolean) {
        dao.setEnabled(alertId, enabled)
        scheduler.syncSchedule(hasActiveAlerts = (dao.countActiveAlerts() + otherActiveAlertsCount()) > 0)
    }

    override suspend fun markTriggered(
        alertId: Long,
        triggeredScore: Int,
        repeating: Boolean,
        triggeredAtMillis: Long
    ) {
        if (repeating) {
            dao.markTriggeredRepeating(
                id = alertId,
                triggeredAtMillis = triggeredAtMillis,
                triggeredScore = triggeredScore
            )
        } else {
            dao.markTriggeredOneShot(
                id = alertId,
                triggeredAtMillis = triggeredAtMillis,
                triggeredScore = triggeredScore
            )
        }
        scheduler.syncSchedule(hasActiveAlerts = (dao.countActiveAlerts() + otherActiveAlertsCount()) > 0)
    }

    override suspend fun deleteAlert(alertId: Long) {
        dao.deleteById(alertId)
        scheduler.syncSchedule(hasActiveAlerts = (dao.countActiveAlerts() + otherActiveAlertsCount()) > 0)
    }

    override suspend fun clearTriggeredHistory() {
        dao.clearTriggeredHistory()
    }

    override suspend fun hasActiveAlerts(): Boolean = dao.countActiveAlerts() > 0
}
