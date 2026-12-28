package br.com.terras.app.database.indicators

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "chart_indicator_active_state")
data class ChartIndicatorActiveStateEntity(
    @PrimaryKey
    val id: Int = SINGLETON_ID,
    val activeOverlay: String,
    val isVwapEnabled: Boolean,
    val isVolumeEnabled: Boolean,
    val isRsiEnabled: Boolean,
    val isWallsEnabled: Boolean,
    val isKeltnerEnabled: Boolean = false,
    val isFibonacciEnabled: Boolean = false,
    val configJson: String,
    val activeProfileId: Long?,
    val updatedAtMillis: Long
) {
    companion object {
        const val SINGLETON_ID = 1
    }
}

@Entity(
    tableName = "chart_indicator_profiles",
    indices = [
        Index(value = ["updatedAtMillis"])
    ]
)
data class ChartIndicatorProfileEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val name: String,
    val activeOverlay: String,
    val isVwapEnabled: Boolean,
    val isVolumeEnabled: Boolean,
    val isRsiEnabled: Boolean,
    val isWallsEnabled: Boolean,
    val isKeltnerEnabled: Boolean = false,
    val isFibonacciEnabled: Boolean = false,
    val configJson: String,
    val createdAtMillis: Long,
    val updatedAtMillis: Long
)
