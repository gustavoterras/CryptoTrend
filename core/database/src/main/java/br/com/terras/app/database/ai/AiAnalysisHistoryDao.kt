package br.com.terras.app.database.ai

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface AiAnalysisHistoryDao {

    @Query(
        """
        SELECT * FROM ai_chart_analysis_history
        WHERE coinId = :coinId AND dayKey = :dayKey
        ORDER BY createdAtMillis DESC, id DESC
        """
    )
    fun observeChartHistoryForDay(
        coinId: String,
        dayKey: String
    ): Flow<List<AiChartAnalysisHistoryEntity>>

    @Query(
        """
        SELECT * FROM ai_chart_analysis_history
        WHERE coinId = :coinId AND dayKey = :dayKey
        ORDER BY createdAtMillis DESC, id DESC
        """
    )
    suspend fun getChartHistoryForDay(
        coinId: String,
        dayKey: String
    ): List<AiChartAnalysisHistoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChartAnalysis(entity: AiChartAnalysisHistoryEntity): Long

    @Query("SELECT * FROM ai_chart_analysis_history WHERE id = :id LIMIT 1")
    suspend fun getChartAnalysisById(id: Long): AiChartAnalysisHistoryEntity?

    @Query("UPDATE ai_chart_analysis_history SET reportJson = :reportJson WHERE id = :id")
    suspend fun updateChartReportJson(id: Long, reportJson: String)

    @Query("DELETE FROM ai_chart_analysis_history WHERE dayKey != :currentDayKey")
    suspend fun deleteChartHistoryNotForDay(currentDayKey: String)

    @Query(
        """
        SELECT * FROM ai_portfolio_analysis_history
        ORDER BY createdAtMillis DESC, id DESC
        """
    )
    fun observePortfolioHistory(): Flow<List<AiPortfolioAnalysisHistoryEntity>>

    @Query(
        """
        SELECT * FROM ai_portfolio_analysis_history
        ORDER BY createdAtMillis DESC, id DESC
        """
    )
    suspend fun getPortfolioHistory(): List<AiPortfolioAnalysisHistoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPortfolioAnalysis(entity: AiPortfolioAnalysisHistoryEntity): Long

    @Query("SELECT * FROM ai_portfolio_analysis_history WHERE id = :id LIMIT 1")
    suspend fun getPortfolioAnalysisById(id: Long): AiPortfolioAnalysisHistoryEntity?

    @Query("UPDATE ai_portfolio_analysis_history SET reportJson = :reportJson WHERE id = :id")
    suspend fun updatePortfolioReportJson(id: Long, reportJson: String)

    @Query(
        """
        SELECT * FROM ai_comparison_analysis_history
        ORDER BY createdAtMillis DESC, id DESC
        """
    )
    fun observeComparisonHistory(): Flow<List<AiComparisonAnalysisHistoryEntity>>

    @Query(
        """
        SELECT * FROM ai_comparison_analysis_history
        ORDER BY createdAtMillis DESC, id DESC
        """
    )
    suspend fun getComparisonHistory(): List<AiComparisonAnalysisHistoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertComparisonAnalysis(entity: AiComparisonAnalysisHistoryEntity): Long

    @Query(
        """
        SELECT * FROM ai_whale_analysis_history
        WHERE coinId = :coinId
        ORDER BY createdAtMillis DESC, id DESC
        """
    )
    fun observeWhaleHistory(coinId: String): Flow<List<AiWhaleAnalysisHistoryEntity>>

    @Query(
        """
        SELECT * FROM ai_whale_analysis_history
        WHERE coinId = :coinId
        ORDER BY createdAtMillis DESC, id DESC
        """
    )
    suspend fun getWhaleHistory(coinId: String): List<AiWhaleAnalysisHistoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWhaleAnalysis(entity: AiWhaleAnalysisHistoryEntity): Long
}
