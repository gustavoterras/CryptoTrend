package br.com.terras.app.database.ai

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "ai_chart_analysis_history",
    indices = [
        Index(value = ["coinId", "dayKey"]),
        Index(value = ["dayKey"]),
        Index(value = ["createdAtMillis"])
    ]
)
data class AiChartAnalysisHistoryEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val coinId: String,
    val coinSymbol: String,
    val timeframeLabel: String,
    val chartTypeLabel: String,
    val priceFormatted: String,
    val dayKey: String,
    val createdAtMillis: Long,
    val reportJson: String
)
