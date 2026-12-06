package br.com.terras.app.database.alerts

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

interface PriceAlertScheduler {
    fun syncSchedule(hasActiveAlerts: Boolean)
}

object NoOpPriceAlertScheduler : PriceAlertScheduler {
    override fun syncSchedule(hasActiveAlerts: Boolean) = Unit
}

data class CreatePriceAlertRequest(
    val coinId: String,
    val coinSymbol: String,
    val coinName: String,
    val coinImageUrl: String,
    val vsCurrency: String,
    val direction: PriceAlertDirection,
    val targetPrice: Double
)

interface PriceAlertLocalRepository {
    fun observeAllAlerts(): Flow<List<PriceAlertRecord>>
    fun observeAlertsForCoin(coinId: String): Flow<List<PriceAlertRecord>>
    fun observeActiveAlertsCount(): Flow<Int>
    suspend fun getActiveAlerts(): List<PriceAlertRecord>
    suspend fun createAlert(request: CreatePriceAlertRequest): Long
    suspend fun setEnabled(alertId: Long, enabled: Boolean)
    suspend fun markTriggered(alertId: Long, triggeredPrice: Double, triggeredAtMillis: Long = System.currentTimeMillis())
    suspend fun deleteAlert(alertId: Long)
    suspend fun clearTriggeredHistory()
    suspend fun hasActiveAlerts(): Boolean
}

object NoOpPriceAlertLocalRepository : PriceAlertLocalRepository {
    override fun observeAllAlerts(): Flow<List<PriceAlertRecord>> = flowOf(emptyList())
    override fun observeAlertsForCoin(coinId: String): Flow<List<PriceAlertRecord>> = flowOf(emptyList())
    override fun observeActiveAlertsCount(): Flow<Int> = flowOf(0)
    override suspend fun getActiveAlerts(): List<PriceAlertRecord> = emptyList()
    override suspend fun createAlert(request: CreatePriceAlertRequest): Long = -1L
    override suspend fun setEnabled(alertId: Long, enabled: Boolean) = Unit
    override suspend fun markTriggered(alertId: Long, triggeredPrice: Double, triggeredAtMillis: Long) = Unit
    override suspend fun deleteAlert(alertId: Long) = Unit
    override suspend fun clearTriggeredHistory() = Unit
    override suspend fun hasActiveAlerts(): Boolean = false
}

@Singleton
class RoomPriceAlertLocalRepository @Inject constructor(
    private val dao: PriceAlertDao,
    private val scheduler: PriceAlertScheduler
) : PriceAlertLocalRepository {

    override fun observeAllAlerts(): Flow<List<PriceAlertRecord>> =
        dao.observeAllAlerts().map { list -> list.map { it.toRecord() } }

    override fun observeAlertsForCoin(coinId: String): Flow<List<PriceAlertRecord>> {
        val cleanId = coinId.trim()
        return dao.observeAlertsForCoin(cleanId).map { list -> list.map { it.toRecord() } }
    }

    override fun observeActiveAlertsCount(): Flow<Int> = dao.observeActiveAlertsCount()

    override suspend fun getActiveAlerts(): List<PriceAlertRecord> =
        dao.getActiveAlerts().map { it.toRecord() }

    override suspend fun createAlert(request: CreatePriceAlertRequest): Long {
        val cleanCoinId = request.coinId.trim()
        if (cleanCoinId.isEmpty() || !request.targetPrice.isFinite() || request.targetPrice <= 0.0) {
            return -1L
        }
        val insertedId = dao.insertAlert(
            PriceAlertEntity(
                coinId = cleanCoinId,
                coinSymbol = request.coinSymbol.trim().uppercase(Locale.US),
                coinName = request.coinName.trim(),
                coinImageUrl = request.coinImageUrl.trim(),
                vsCurrency = request.vsCurrency.trim().lowercase(Locale.US).ifEmpty { "usd" },
                direction = request.direction.name,
                targetPrice = request.targetPrice,
                isEnabled = true,
                createdAtMillis = System.currentTimeMillis()
            )
        )
        scheduler.syncSchedule(hasActiveAlerts = true)
        return insertedId
    }

    override suspend fun setEnabled(alertId: Long, enabled: Boolean) {
        dao.setEnabled(alertId, enabled)
        scheduler.syncSchedule(hasActiveAlerts = dao.countActiveAlerts() > 0)
    }

    override suspend fun markTriggered(
        alertId: Long,
        triggeredPrice: Double,
        triggeredAtMillis: Long
    ) {
        dao.markTriggered(
            id = alertId,
            triggeredAtMillis = triggeredAtMillis,
            triggeredPrice = triggeredPrice
        )
        scheduler.syncSchedule(hasActiveAlerts = dao.countActiveAlerts() > 0)
    }

    override suspend fun deleteAlert(alertId: Long) {
        dao.deleteById(alertId)
        scheduler.syncSchedule(hasActiveAlerts = dao.countActiveAlerts() > 0)
    }

    override suspend fun clearTriggeredHistory() {
        dao.clearTriggeredHistory()
    }

    override suspend fun hasActiveAlerts(): Boolean = dao.countActiveAlerts() > 0
}
