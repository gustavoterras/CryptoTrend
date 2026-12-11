package br.com.terras.app.database.alerts

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.Locale

enum class PriceAlertDirection {
    ABOVE,
    BELOW;

    companion object {
        fun fromRaw(raw: String): PriceAlertDirection =
            if (raw.equals(BELOW.name, ignoreCase = true)) BELOW else ABOVE
    }
}

data class PriceAlertRecord(
    val id: Long,
    val coinId: String,
    val coinSymbol: String,
    val coinName: String,
    val coinImageUrl: String,
    val vsCurrency: String,
    val direction: PriceAlertDirection,
    val targetPrice: Double,
    val repeatEnabled: Boolean = false,
    val repeatIntervalMinutes: Int = MIN_REPEAT_MINUTES,
    val isEnabled: Boolean,
    val createdAtMillis: Long,
    val triggeredAtMillis: Long? = null,
    val lastTriggeredPrice: Double? = null
) {
    val frequency: ConfluenceAlertFrequency
        get() = ConfluenceAlertFrequency.fromPersistence(
            repeatEnabled = repeatEnabled,
            repeatIntervalMinutes = repeatIntervalMinutes
        )

    fun isSatisfiedBy(currentPrice: Double): Boolean {
        if (!currentPrice.isFinite() || currentPrice <= 0.0) return false
        return when (direction) {
            PriceAlertDirection.ABOVE -> currentPrice >= targetPrice
            PriceAlertDirection.BELOW -> currentPrice <= targetPrice
        }
    }

    fun canTriggerAt(nowMillis: Long): Boolean {
        if (!isEnabled) return false
        val lastTriggered = triggeredAtMillis ?: return true
        if (!repeatEnabled) return false
        val enforcedMinutes = repeatIntervalMinutes.coerceAtLeast(MIN_REPEAT_MINUTES)
        val cooldownMillis = (enforcedMinutes * 60_000L) - WORKMANAGER_JITTER_TOLERANCE_MILLIS
        return (nowMillis - lastTriggered) >= cooldownMillis.coerceAtLeast(0L)
    }

    companion object {
        const val MIN_REPEAT_MINUTES = 15
        private const val WORKMANAGER_JITTER_TOLERANCE_MILLIS = 60_000L
    }
}

@Entity(
    tableName = "price_alerts",
    indices = [
        Index(value = ["coinId"]),
        Index(value = ["isEnabled", "createdAtMillis"])
    ]
)
data class PriceAlertEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val coinId: String,
    val coinSymbol: String,
    val coinName: String,
    val coinImageUrl: String,
    val vsCurrency: String,
    val direction: String,
    val targetPrice: Double,
    val repeatEnabled: Boolean = false,
    val repeatIntervalMinutes: Int = PriceAlertRecord.MIN_REPEAT_MINUTES,
    val isEnabled: Boolean = true,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val triggeredAtMillis: Long? = null,
    val lastTriggeredPrice: Double? = null
)

fun PriceAlertEntity.toRecord(): PriceAlertRecord = PriceAlertRecord(
    id = id,
    coinId = coinId,
    coinSymbol = coinSymbol.uppercase(Locale.US),
    coinName = coinName,
    coinImageUrl = coinImageUrl,
    vsCurrency = vsCurrency.lowercase(Locale.US),
    direction = PriceAlertDirection.fromRaw(direction),
    targetPrice = targetPrice,
    repeatEnabled = repeatEnabled,
    repeatIntervalMinutes = repeatIntervalMinutes.coerceAtLeast(PriceAlertRecord.MIN_REPEAT_MINUTES),
    isEnabled = isEnabled,
    createdAtMillis = createdAtMillis,
    triggeredAtMillis = triggeredAtMillis,
    lastTriggeredPrice = lastTriggeredPrice
)
