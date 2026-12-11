package br.com.terras.app.database.whale

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface WhaleWatchlistDao {

    @Query(
        """
        SELECT * FROM whale_watchlist_entries
        WHERE coinId IS NULL OR coinId = :coinId
        ORDER BY createdAtMillis DESC, id DESC
        """
    )
    fun observeForCoin(coinId: String): Flow<List<WhaleWatchlistEntity>>

    @Query(
        """
        SELECT * FROM whale_watchlist_entries
        WHERE coinId IS NULL OR coinId = :coinId
        ORDER BY createdAtMillis DESC, id DESC
        """
    )
    suspend fun getForCoin(coinId: String): List<WhaleWatchlistEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: WhaleWatchlistEntity): Long

    @Query("DELETE FROM whale_watchlist_entries WHERE id = :id")
    suspend fun deleteById(id: Long)
}
