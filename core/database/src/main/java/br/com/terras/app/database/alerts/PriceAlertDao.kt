package br.com.terras.app.database.alerts

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface PriceAlertDao {

    @Query(
        """
        SELECT * FROM price_alerts
        ORDER BY isEnabled DESC, COALESCE(triggeredAtMillis, createdAtMillis) DESC
        """
    )
    fun observeAllAlerts(): Flow<List<PriceAlertEntity>>

    @Query(
        """
        SELECT * FROM price_alerts
        WHERE coinId = :coinId
        ORDER BY isEnabled DESC, createdAtMillis DESC
        """
    )
    fun observeAlertsForCoin(coinId: String): Flow<List<PriceAlertEntity>>

    @Query("SELECT COUNT(*) FROM price_alerts WHERE isEnabled = 1")
    fun observeActiveAlertsCount(): Flow<Int>

    @Query("SELECT * FROM price_alerts WHERE isEnabled = 1 ORDER BY createdAtMillis ASC")
    suspend fun getActiveAlerts(): List<PriceAlertEntity>

    @Query("SELECT COUNT(*) FROM price_alerts WHERE isEnabled = 1")
    suspend fun countActiveAlerts(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAlert(entity: PriceAlertEntity): Long

    @Query(
        """
        UPDATE price_alerts
        SET direction = :direction,
            targetPrice = :targetPrice,
            repeatEnabled = :repeatEnabled,
            repeatIntervalMinutes = :repeatIntervalMinutes,
            vsCurrency = COALESCE(:vsCurrency, vsCurrency)
        WHERE id = :id
        """
    )
    suspend fun updateAlert(
        id: Long,
        direction: String,
        targetPrice: Double,
        repeatEnabled: Boolean,
        repeatIntervalMinutes: Int,
        vsCurrency: String? = null
    )

    @Query("UPDATE price_alerts SET isEnabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: Long, enabled: Boolean)

    @Query(
        """
        UPDATE price_alerts
        SET isEnabled = 0, triggeredAtMillis = :triggeredAtMillis, lastTriggeredPrice = :triggeredPrice
        WHERE id = :id
        """
    )
    suspend fun markTriggeredOneShot(id: Long, triggeredAtMillis: Long, triggeredPrice: Double)

    @Query(
        """
        UPDATE price_alerts
        SET isEnabled = 1, triggeredAtMillis = :triggeredAtMillis, lastTriggeredPrice = :triggeredPrice
        WHERE id = :id
        """
    )
    suspend fun markTriggeredRepeating(id: Long, triggeredAtMillis: Long, triggeredPrice: Double)

    @Query("DELETE FROM price_alerts WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM price_alerts WHERE isEnabled = 0 AND triggeredAtMillis IS NOT NULL")
    suspend fun clearTriggeredHistory()
}
