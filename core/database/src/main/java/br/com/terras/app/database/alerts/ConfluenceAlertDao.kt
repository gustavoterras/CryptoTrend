package br.com.terras.app.database.alerts

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ConfluenceAlertDao {

    @Query(
        """
        SELECT * FROM confluence_alerts
        ORDER BY isEnabled DESC, COALESCE(triggeredAtMillis, createdAtMillis) DESC
        """
    )
    fun observeAllAlerts(): Flow<List<ConfluenceAlertEntity>>

    @Query(
        """
        SELECT * FROM confluence_alerts
        WHERE coinId = :coinId
        ORDER BY isEnabled DESC, createdAtMillis DESC
        """
    )
    fun observeAlertsForCoin(coinId: String): Flow<List<ConfluenceAlertEntity>>

    @Query("SELECT COUNT(*) FROM confluence_alerts WHERE isEnabled = 1")
    fun observeActiveAlertsCount(): Flow<Int>

    @Query("SELECT * FROM confluence_alerts WHERE isEnabled = 1 ORDER BY createdAtMillis ASC")
    suspend fun getActiveAlerts(): List<ConfluenceAlertEntity>

    @Query("SELECT COUNT(*) FROM confluence_alerts WHERE isEnabled = 1")
    suspend fun countActiveAlerts(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAlert(entity: ConfluenceAlertEntity): Long

    @Query(
        """
        UPDATE confluence_alerts
        SET tradeType = :tradeType,
            horizon = :horizon,
            condition = :condition,
            targetScore = :targetScore,
            repeatEnabled = :repeatEnabled,
            repeatIntervalMinutes = :repeatIntervalMinutes,
            isEnabled = 1,
            triggeredAtMillis = NULL,
            lastTriggeredScore = NULL
        WHERE id = :id
        """
    )
    suspend fun updateAlert(
        id: Long,
        tradeType: String,
        horizon: String,
        condition: String,
        targetScore: Int,
        repeatEnabled: Boolean,
        repeatIntervalMinutes: Int
    )

    @Query("UPDATE confluence_alerts SET isEnabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: Long, enabled: Boolean)

    @Query(
        """
        UPDATE confluence_alerts
        SET isEnabled = 0,
            triggeredAtMillis = :triggeredAtMillis,
            lastTriggeredScore = :triggeredScore,
            triggerCount = triggerCount + 1
        WHERE id = :id
        """
    )
    suspend fun markTriggeredOneShot(id: Long, triggeredAtMillis: Long, triggeredScore: Int)

    @Query(
        """
        UPDATE confluence_alerts
        SET isEnabled = 1,
            triggeredAtMillis = :triggeredAtMillis,
            lastTriggeredScore = :triggeredScore,
            triggerCount = triggerCount + 1
        WHERE id = :id
        """
    )
    suspend fun markTriggeredRepeating(id: Long, triggeredAtMillis: Long, triggeredScore: Int)

    @Query("DELETE FROM confluence_alerts WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM confluence_alerts WHERE isEnabled = 0 AND triggeredAtMillis IS NOT NULL")
    suspend fun clearTriggeredHistory()
}
