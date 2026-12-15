package br.com.terras.app.database.indicators

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ChartIndicatorDao {

    @Query("SELECT * FROM chart_indicator_active_state WHERE id = 1 LIMIT 1")
    fun observeActiveState(): Flow<ChartIndicatorActiveStateEntity?>

    @Query("SELECT * FROM chart_indicator_active_state WHERE id = 1 LIMIT 1")
    suspend fun getActiveState(): ChartIndicatorActiveStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertActiveState(entity: ChartIndicatorActiveStateEntity)

    @Query("SELECT * FROM chart_indicator_profiles ORDER BY updatedAtMillis DESC, id DESC")
    fun observeProfiles(): Flow<List<ChartIndicatorProfileEntity>>

    @Query("SELECT * FROM chart_indicator_profiles ORDER BY updatedAtMillis DESC, id DESC")
    suspend fun getProfiles(): List<ChartIndicatorProfileEntity>

    @Query("SELECT * FROM chart_indicator_profiles WHERE id = :id LIMIT 1")
    suspend fun getProfileById(id: Long): ChartIndicatorProfileEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertProfile(entity: ChartIndicatorProfileEntity): Long

    @Update
    suspend fun updateProfile(entity: ChartIndicatorProfileEntity)

    @Query("DELETE FROM chart_indicator_profiles WHERE id = :id")
    suspend fun deleteProfileById(id: Long)

    @Query("UPDATE chart_indicator_active_state SET activeProfileId = NULL WHERE id = 1 AND activeProfileId = :profileId")
    suspend fun clearActiveProfileIdIfMatches(profileId: Long)
}
