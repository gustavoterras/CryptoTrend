package br.com.terras.app.database.ai

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "ai_whale_analysis_history",
    indices = [
        Index(value = ["coinId", "createdAtMillis"]),
        Index(value = ["payloadSha256"])
    ]
)
data class AiWhaleAnalysisHistoryEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val coinId: String,
    val coinSymbol: String,
    val createdAtMillis: Long,
    val minThresholdUsd: Double,
    val spotPriceFormatted: String,
    val payloadSha256: String,
    val headline: String,
    val reportJson: String
)
