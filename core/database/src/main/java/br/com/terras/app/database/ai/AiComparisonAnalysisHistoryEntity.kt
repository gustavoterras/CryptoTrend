package br.com.terras.app.database.ai

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "ai_comparison_analysis_history",
    indices = [
        Index(value = ["createdAtMillis"]),
        Index(value = ["payloadSha256"])
    ]
)
data class AiComparisonAnalysisHistoryEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val createdAtMillis: Long,
    val sideALabel: String,
    val sideBLabel: String,
    val sideBSubtitle: String,
    val sideATotalFormatted: String,
    val sideBTotalFormatted: String,
    val payloadSha256: String,
    val headline: String,
    val reportJson: String
)
