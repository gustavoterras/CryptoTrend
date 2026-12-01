package br.com.terras.app.database.ai

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "ai_portfolio_analysis_history",
    indices = [
        Index(value = ["createdAtMillis"])
    ]
)
data class AiPortfolioAnalysisHistoryEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val createdAtMillis: Long,
    val totalBalanceFormatted: String,
    val totalInvestedFormatted: String,
    val totalPnLFormatted: String,
    val unrealizedPnLPercentFormatted: String,
    val assetCount: Int,
    val transactionCount: Int,
    val healthRating: String,
    val headline: String,
    val reportJson: String
)
