package br.com.terras.app.database.alerts

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.Locale

enum class ConfluenceTradeType {
    BUY,
    SELL;

    companion object {
        fun fromRaw(raw: String): ConfluenceTradeType =
            if (raw.equals(SELL.name, ignoreCase = true)) SELL else BUY
    }
}

enum class ConfluenceAlertHorizon {
    SHORT_TERM,
    SWING;

    companion object {
        fun fromRaw(raw: String): ConfluenceAlertHorizon =
            if (raw.equals(SWING.name, ignoreCase = true)) SWING else SHORT_TERM
    }
}

enum class ConfluenceAlertCondition {
    ABOVE,
    BELOW;

    companion object {
        fun fromRaw(raw: String): ConfluenceAlertCondition =
            if (raw.equals(BELOW.name, ignoreCase = true)) BELOW else ABOVE
    }
}

enum class ConfluenceAlertFrequency(
    val repeatEnabled: Boolean,
    val intervalMinutes: Int
) {
    ONCE(repeatEnabled = false, intervalMinutes = 15),
    ONCE_A_DAY(repeatEnabled = true, intervalMinutes = 1440),
    ALWAYS(repeatEnabled = true, intervalMinutes = 15);

    companion object {
        fun fromPersistence(
            repeatEnabled: Boolean,
            repeatIntervalMinutes: Int
        ): ConfluenceAlertFrequency {
            if (!repeatEnabled) return ONCE
            return if (repeatIntervalMinutes >= 720) ONCE_A_DAY else ALWAYS
        }
    }
}

data class ConfluenceAlertRecord(
    val id: Long,
    val coinId: String,
    val coinSymbol: String,
    val coinName: String,
    val coinImageUrl: String,
    val tradeType: ConfluenceTradeType,
    val horizon: ConfluenceAlertHorizon,
    val condition: ConfluenceAlertCondition,
    val targetScore: Int,
    val repeatEnabled: Boolean,
    val repeatIntervalMinutes: Int,
    val isEnabled: Boolean,
    val createdAtMillis: Long,
    val triggeredAtMillis: Long? = null,
    val lastTriggeredScore: Int? = null,
    val triggerCount: Int = 0
) {
    val frequency: ConfluenceAlertFrequency
        get() = ConfluenceAlertFrequency.fromPersistence(
            repeatEnabled = repeatEnabled,
            repeatIntervalMinutes = repeatIntervalMinutes
        )

    fun isSatisfiedBy(
        score: Int,
        activePillarCount: Int,
        hasConflict: Boolean = false
    ): Boolean {
        if (activePillarCount < 2 || hasConflict) return false
        val clampedTarget = targetScore.coerceIn(MIN_SCORE, MAX_SCORE)
        val clampedScore = score.coerceIn(MIN_SCORE, MAX_SCORE)
        return when (condition) {
            ConfluenceAlertCondition.ABOVE -> clampedScore >= clampedTarget
            ConfluenceAlertCondition.BELOW -> clampedScore <= clampedTarget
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
        const val MIN_SCORE = -100
        const val MAX_SCORE = 100
        const val MIN_REPEAT_MINUTES = 15
        private const val WORKMANAGER_JITTER_TOLERANCE_MILLIS = 60_000L
    }
}

@Entity(
    tableName = "confluence_alerts",
    indices = [
        Index(value = ["coinId"]),
        Index(value = ["isEnabled", "createdAtMillis"])
    ]
)
data class ConfluenceAlertEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val coinId: String,
    val coinSymbol: String,
    val coinName: String,
    val coinImageUrl: String,
    val tradeType: String,
    val horizon: String,
    val condition: String,
    val targetScore: Int,
    val repeatEnabled: Boolean,
    val repeatIntervalMinutes: Int,
    val isEnabled: Boolean = true,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val triggeredAtMillis: Long? = null,
    val lastTriggeredScore: Int? = null,
    val triggerCount: Int = 0
)

fun ConfluenceAlertEntity.toRecord(): ConfluenceAlertRecord = ConfluenceAlertRecord(
    id = id,
    coinId = coinId,
    coinSymbol = coinSymbol.uppercase(Locale.US),
    coinName = coinName,
    coinImageUrl = coinImageUrl,
    tradeType = ConfluenceTradeType.fromRaw(tradeType),
    horizon = ConfluenceAlertHorizon.fromRaw(horizon),
    condition = ConfluenceAlertCondition.fromRaw(condition),
    targetScore = targetScore.coerceIn(ConfluenceAlertRecord.MIN_SCORE, ConfluenceAlertRecord.MAX_SCORE),
    repeatEnabled = repeatEnabled,
    repeatIntervalMinutes = repeatIntervalMinutes.coerceAtLeast(ConfluenceAlertRecord.MIN_REPEAT_MINUTES),
    isEnabled = isEnabled,
    createdAtMillis = createdAtMillis,
    triggeredAtMillis = triggeredAtMillis,
    lastTriggeredScore = lastTriggeredScore,
    triggerCount = triggerCount
)
