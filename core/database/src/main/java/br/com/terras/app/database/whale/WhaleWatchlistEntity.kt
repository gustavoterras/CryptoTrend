package br.com.terras.app.database.whale

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "whale_watchlist_entries",
    indices = [
        Index(value = ["coinId"]),
        Index(value = ["address", "network"], unique = true)
    ]
)
data class WhaleWatchlistEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val address: String,
    val maskedAddress: String,
    val label: String,
    val network: String,
    val coinId: String?,
    val createdAtMillis: Long
)
