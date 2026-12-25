package br.com.terras.app.simbot.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "sim_bot_account")
data class SimBotAccountEntity(
    @PrimaryKey val id: Long = 1L,
    val initialEquityUsd: Double,
    val cashAvailableUsd: Double,
    val reservedMarginUsd: Double,
    val realizedPnlUsd: Double,
    val profile: String,
    val status: String,
    val pauseReason: String,
    val lastActiveAtMillis: Long?,
    val updatedAtMillis: Long
)

@Entity(
    tableName = "sim_trades",
    indices = [
        Index(value = ["coinId"]),
        Index(value = ["status"]),
        Index(value = ["createdAtMillis"]),
        Index(value = ["isArchivedSession"]),
        Index(value = ["executionMode"])
    ]
)
data class SimulatedTradeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val coinId: String,
    val coinSymbol: String,
    val coinName: String,
    val coinImageUrl: String,
    val profile: String,
    val direction: String,
    val status: String,
    val setupStyle: String,
    val setupAnchor: String,
    val horizon: String,
    val entryLow: Double,
    val entryHigh: Double,
    val entryTriggerPrice: Double,
    val avgEntryPrice: Double,
    val initialStopLossPrice: Double,
    val currentStopLossPrice: Double,
    val target1Price: Double,
    val target2Price: Double,
    val plannedRiskReward: Double,
    val riskAllocatedUsd: Double,
    val initialQuantity: Double,
    val remainingQuantity: Double,
    val reservedMarginUsd: Double,
    val totalFeesUsd: Double,
    val realizedPnlUsd: Double,
    val closePrice: Double?,
    val closeReason: String,
    val tp1Hit: Boolean,
    val tp1FillPrice: Double?,
    val tp1FilledAtMillis: Long?,
    val createdAtMillis: Long,
    val enteredAtMillis: Long?,
    val closedAtMillis: Long?,
    val expiresAtMillis: Long,
    val lastObservedPrice: Double,
    val mfePct: Double,
    val maePct: Double,
    val hadAppPause: Boolean,
    val entryScore: Int,
    val entryVerdict: String,
    val entryAgreementPct: Int,
    val entryMarketRegime: String,
    val entryHtfTrend: String = "UNKNOWN",
    val entryAtrPct: Double,
    val entryVwapDistancePct: Double?,
    val entrySmartAlertsJson: String,
    val entryPillarsJson: String,
    val tp1Fraction: Double,
    val isArchivedSession: Boolean,
    val clientOrderId: String? = null,
    val exchangeOrderId: String? = null,
    val executionMode: String = "SIMULATED",
    val orderListId: Long? = null,
    val tp1OrderListId: Long? = null,
    val tp2OrderListId: Long? = null,
    val commissionAsset: String? = null,
    val commissionAmount: Double = 0.0,
    val syncStatus: String = "SYNCED"
)

@Entity(
    tableName = "sim_ledger_entries",
    indices = [
        Index(value = ["tradeId"]),
        Index(value = ["coinId"]),
        Index(value = ["timestampMillis"])
    ]
)
data class SimulatedLedgerEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val tradeId: Long?,
    val coinId: String,
    val coinSymbol: String,
    val type: String,
    val direction: String?,
    val quantity: Double,
    val unitPrice: Double,
    val notionalUsd: Double,
    val feeUsd: Double,
    val realizedPnlUsd: Double,
    val timestampMillis: Long,
    val note: String
)

@Entity(
    tableName = "sim_trade_events",
    indices = [
        Index(value = ["tradeId"]),
        Index(value = ["timestampMillis"])
    ]
)
data class SimulatedTradeEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val tradeId: Long,
    val type: String,
    val price: Double,
    val detail: String,
    val timestampMillis: Long
)

@Entity(
    tableName = "sim_pair_locks",
    indices = [
        Index(value = ["coinId"]),
        Index(value = ["lockedUntilMillis"])
    ]
)
data class SimPairLockEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val coinId: String?,
    val reason: String,
    val lockedUntilMillis: Long,
    val createdAtMillis: Long,
    val detail: String
)

@Entity(
    tableName = "sim_coin_cooldowns",
    indices = [
        Index(value = ["cooldownUntilMillis"])
    ]
)
data class SimCoinCooldownEntity(
    @PrimaryKey val coinId: String,
    val cooldownUntilMillis: Long,
    val reason: String
)
