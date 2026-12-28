package br.com.terras.app.simbot.domain

import kotlinx.serialization.Serializable

const val SIM_BOT_DEFAULT_INITIAL_EQUITY_USD = 10_000.0
const val SIM_BOT_DEFAULT_FEE_RATE = 0.001 // 0.10% per execution
const val SIM_BOT_MAX_MONITORED_COINS = 5

enum class SimBotRiskProfile(val storageKey: String) {
    CONSERVATIVE("CONSERVATIVE"),
    MODERATE("MODERATE"),
    ADVANCED("ADVANCED");

    companion object {
        fun fromStorage(raw: String): SimBotRiskProfile =
            entries.firstOrNull { it.storageKey.equals(raw, ignoreCase = true) } ?: MODERATE
    }
}

data class SimBotProfileSpec(
    val profile: SimBotRiskProfile,
    val riskPerTradePct: Double,
    val minScore: Int,
    val minRiskReward: Double,
    val minNetRiskReward: Double = 1.10,
    val tp1Fraction: Double,
    val tp2Fraction: Double,
    val maxConcurrentPositions: Int,
    val maxSameDirectionCoins: Int = maxConcurrentPositions,
    val maxActiveTradesPerCoin: Int,
    val maxExposurePct: Double,
    val allowBreakout: Boolean,
    val allowConditionalStatus: Boolean = false,
    val allowMarketMomentumEntry: Boolean = false,
    val marketEntryMinScore: Int = Int.MAX_VALUE,
    val marketTrendEntryMinScore: Int = marketEntryMinScore,
    val maxMarketStructureExtensionPct: Double = 1.0,
    val delayedFillScoreHysteresis: Int = 5,
    val blockedAlerts: Set<String>,
    val expirationMillis: Long,
    val cooldownMillis: Long,
    val stopLossCooldownMillis: Long,
    val minStopDistancePct: Double = 0.80,
    val blockCounterTrendHtf: Boolean = false,
    val counterTrendMinScoreBoost: Int = 15,
    val maxEntryDistanceAtrMultiple: Double,
    val maxEntryDistancePctCap: Double,
    val highVolMaxEntryDistancePctCap: Double,
    val renewDriftMinPct: Double,
    val renewShiftMinPct: Double,
    val renewMinAgeMillis: Long,
    val minSameCoinSpacingPct: Double,
    val minSameCoinSpacingAtrMultiple: Double,
    val sameCoinEntryIntervalMillis: Long,
    val requireBreakEvenForScaling: Boolean,
    val dipReentryMinScore: Int,
    val trailingActivationProgress: Double,
    val trailingAtrMultiple: Double,
    val preTp1DefenseMinProgress: Double,
    val profitLockActivationMfePct: Double = 0.80,
    val profitLockTrailingStartMfePct: Double = 1.15,
    val maxDailyLossPct: Double = 3.5,
    val feeRate: Double = SIM_BOT_DEFAULT_FEE_RATE,
    val moveStopToBreakEvenAfterTp1: Boolean = true,
    val timeStopTightenMillis: Long = 6L * 60L * 60L * 1000L,
    val timeStopExitMillis: Long = 12L * 60L * 60L * 1000L,
    val timeStopMaxMfePct: Double = 0.60
)

/**
 * Calibrated against TradingConfluenceCalculator thresholds:
 * - BUY / SELL starts at ±18 (±22 with hysteresis)
 * - STRONG_BUY / STRONG_SELL starts at ±55 (±58 with hysteresis)
 * - TradingConfluenceSetupBuilder.MIN_ACCEPTABLE_RR = 1.30
 */
object SimBotProfileMatrix {
    private val specs = mapOf(
        SimBotRiskProfile.CONSERVATIVE to SimBotProfileSpec(
            profile = SimBotRiskProfile.CONSERVATIVE,
            riskPerTradePct = 0.005, // 0.5%
            minScore = 45,
            minRiskReward = 1.6,
            minNetRiskReward = 1.25,
            tp1Fraction = 0.65,
            tp2Fraction = 0.35,
            maxConcurrentPositions = 2,
            maxSameDirectionCoins = 1,
            maxActiveTradesPerCoin = 1,
            maxExposurePct = 0.25,
            allowBreakout = false,
            allowConditionalStatus = false,
            allowMarketMomentumEntry = false,
            marketEntryMinScore = Int.MAX_VALUE,
            marketTrendEntryMinScore = Int.MAX_VALUE,
            maxMarketStructureExtensionPct = 0.0,
            delayedFillScoreHysteresis = 5,
            blockedAlerts = setOf(
                "SPOOFING_RISK",
                "SHORT_TRAP_RISK",
                "OVEREXTENDED_BUY",
                "OVEREXTENDED_SELL"
            ),
            expirationMillis = 4L * 60L * 60L * 1000L, // 4h intraday limit
            cooldownMillis = 15L * 60L * 1000L,
            stopLossCooldownMillis = 30L * 60L * 1000L,
            minStopDistancePct = 0.80,
            blockCounterTrendHtf = true,
            counterTrendMinScoreBoost = 20,
            maxEntryDistanceAtrMultiple = 1.4,
            maxEntryDistancePctCap = 2.0,
            highVolMaxEntryDistancePctCap = 3.5,
            renewDriftMinPct = 1.1,
            renewShiftMinPct = 0.45,
            renewMinAgeMillis = 3L * 60L * 1000L,
            minSameCoinSpacingPct = 1.2,
            minSameCoinSpacingAtrMultiple = 1.2,
            sameCoinEntryIntervalMillis = 15L * 60L * 1000L,
            requireBreakEvenForScaling = true,
            dipReentryMinScore = 60,
            trailingActivationProgress = 0.35,
            trailingAtrMultiple = 0.90,
            preTp1DefenseMinProgress = 0.50,
            profitLockActivationMfePct = 0.75,
            profitLockTrailingStartMfePct = 1.10,
            maxDailyLossPct = 2.0,
            timeStopTightenMillis = 12L * 60L * 60L * 1000L,
            timeStopExitMillis = 24L * 60L * 60L * 1000L,
            timeStopMaxMfePct = 0.60
        ),
        SimBotRiskProfile.MODERATE to SimBotProfileSpec(
            profile = SimBotRiskProfile.MODERATE,
            riskPerTradePct = 0.01, // 1.0%
            minScore = 30,
            minRiskReward = 1.4,
            minNetRiskReward = 1.15,
            tp1Fraction = 0.60,
            tp2Fraction = 0.40,
            maxConcurrentPositions = 3,
            maxSameDirectionCoins = 2,
            maxActiveTradesPerCoin = 2,
            maxExposurePct = 0.35,
            allowBreakout = true,
            allowConditionalStatus = false,
            allowMarketMomentumEntry = true,
            marketEntryMinScore = 40,
            marketTrendEntryMinScore = 45,
            maxMarketStructureExtensionPct = 1.0,
            delayedFillScoreHysteresis = 5,
            blockedAlerts = setOf(
                "SPOOFING_RISK",
                "SHORT_TRAP_RISK"
            ),
            expirationMillis = 2L * 60L * 60L * 1000L, // 2h short-term limit
            cooldownMillis = 8L * 60L * 1000L,
            stopLossCooldownMillis = 20L * 60L * 1000L,
            minStopDistancePct = 0.80,
            blockCounterTrendHtf = false,
            // Single HTF penalty: TradingConfluenceCalculator already applies a 25% counter-trend headwind.
            counterTrendMinScoreBoost = 0,
            maxEntryDistanceAtrMultiple = 1.2,
            maxEntryDistancePctCap = 1.8,
            highVolMaxEntryDistancePctCap = 3.0,
            renewDriftMinPct = 0.9,
            renewShiftMinPct = 0.35,
            renewMinAgeMillis = 2L * 60L * 1000L,
            minSameCoinSpacingPct = 1.0,
            minSameCoinSpacingAtrMultiple = 1.0,
            sameCoinEntryIntervalMillis = 10L * 60L * 1000L,
            requireBreakEvenForScaling = true,
            dipReentryMinScore = 50,
            trailingActivationProgress = 0.45,
            trailingAtrMultiple = 1.10,
            preTp1DefenseMinProgress = 0.55,
            profitLockActivationMfePct = 0.80,
            profitLockTrailingStartMfePct = 1.15,
            maxDailyLossPct = 3.5,
            timeStopTightenMillis = 6L * 60L * 60L * 1000L,
            timeStopExitMillis = 12L * 60L * 60L * 1000L,
            timeStopMaxMfePct = 0.60
        ),
        SimBotRiskProfile.ADVANCED to SimBotProfileSpec(
            profile = SimBotRiskProfile.ADVANCED,
            riskPerTradePct = 0.02, // 2.0%
            minScore = 30,
            minRiskReward = 1.3,
            minNetRiskReward = 1.10,
            tp1Fraction = 0.65,
            tp2Fraction = 0.35,
            maxConcurrentPositions = 5,
            maxSameDirectionCoins = 2,
            maxActiveTradesPerCoin = 3,
            maxExposurePct = 0.50,
            allowBreakout = true,
            allowConditionalStatus = false,
            allowMarketMomentumEntry = true,
            marketEntryMinScore = 35,
            marketTrendEntryMinScore = 42,
            maxMarketStructureExtensionPct = 1.0,
            delayedFillScoreHysteresis = 5,
            blockedAlerts = setOf("SPOOFING_RISK"),
            expirationMillis = 45L * 60L * 1000L, // 45m (3x 15m candles), guarded by fill revalidation
            cooldownMillis = 3L * 60L * 1000L,
            stopLossCooldownMillis = 15L * 60L * 1000L,
            minStopDistancePct = 0.80,
            blockCounterTrendHtf = false,
            // Single HTF penalty: TradingConfluenceCalculator already applies a 25% counter-trend headwind.
            counterTrendMinScoreBoost = 0,
            maxEntryDistanceAtrMultiple = 1.0,
            maxEntryDistancePctCap = 1.4,
            highVolMaxEntryDistancePctCap = 2.5,
            renewDriftMinPct = 0.6,
            renewShiftMinPct = 0.25,
            renewMinAgeMillis = 60L * 1000L,
            minSameCoinSpacingPct = 0.75,
            minSameCoinSpacingAtrMultiple = 0.8,
            sameCoinEntryIntervalMillis = 5L * 60L * 1000L,
            requireBreakEvenForScaling = false,
            dipReentryMinScore = 45,
            trailingActivationProgress = 0.50,
            trailingAtrMultiple = 1.30,
            preTp1DefenseMinProgress = 0.60,
            profitLockActivationMfePct = 0.80,
            profitLockTrailingStartMfePct = 1.15,
            maxDailyLossPct = 6.0,
            timeStopTightenMillis = 3L * 60L * 60L * 1000L,
            timeStopExitMillis = 6L * 60L * 60L * 1000L,
            timeStopMaxMfePct = 0.60
        )
    )

    val maxMonitoredCoins: Int = SIM_BOT_MAX_MONITORED_COINS

    fun specFor(profile: SimBotRiskProfile): SimBotProfileSpec =
        specs.getValue(profile)
}

enum class SimSetupSkipReason {
    ACTIVE_TRADE_ON_COIN,
    MAX_CONCURRENT_POSITIONS,
    COOLDOWN_ACTIVE,
    SCORE_BELOW_MIN,
    CONFLICT_DETECTED,
    BLOCKED_SMART_ALERT,
    NO_SETUPS,
    NO_ELIGIBLE_STATUS,
    STYLE_NOT_ALLOWED,
    RR_BELOW_MIN,
    INVALID_GEOMETRY,
    ENTRY_TOO_FAR,
    ORDER_TOO_SMALL,
    SHORT_NOT_SUPPORTED_ON_SPOT,
    DAILY_LOSS_LIMIT_REACHED
}

enum class SimBotAccountStatus {
    ACTIVE,
    PAUSED;

    companion object {
        fun fromStorage(raw: String): SimBotAccountStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: PAUSED
    }
}

enum class SimBotPauseReason {
    NONE,
    USER,
    APP_CLOSED,
    INTERRUPTED,
    DAILY_LOSS_LIMIT;

    companion object {
        fun fromStorage(raw: String): SimBotPauseReason =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: NONE
    }
}

enum class SimTradeDirection {
    LONG,
    SHORT;

    companion object {
        fun fromStorage(raw: String): SimTradeDirection =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: LONG
    }
}

enum class SimTradeStatus {
    ARMED,
    OPEN,
    PARTIAL_TP1,
    CLOSED,
    CANCELLED,
    EXPIRED;

    val isActive: Boolean
        get() = this == ARMED || this == OPEN || this == PARTIAL_TP1

    val isPositionOpen: Boolean
        get() = this == OPEN || this == PARTIAL_TP1

    companion object {
        fun fromStorage(raw: String): SimTradeStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: ARMED
    }
}

enum class SimTradeCloseReason {
    NONE,
    TP2,
    TP1_TRAILING,
    TP1_BE,
    DEFENSIVE_BE,
    PRE_TP1_PROFIT_LOCK,
    TP1_SL,
    SL_FULL,
    TIME_STOP,
    MANUAL,
    EMERGENCY_CLOSE,
    EXPIRED,
    SIGNAL_INVALIDATED,
    REPLACED,
    PREEMPTED;

    companion object {
        fun fromStorage(raw: String): SimTradeCloseReason =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: NONE
    }
}

enum class SimLedgerEntryType {
    OPEN_LONG,
    PARTIAL_CLOSE_TP1_LONG,
    CLOSE_LONG,
    OPEN_SHORT,
    PARTIAL_CLOSE_TP1_SHORT,
    CLOSE_SHORT,
    RESET_ACCOUNT;

    companion object {
        fun fromStorage(raw: String): SimLedgerEntryType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: OPEN_LONG
    }
}

enum class SimTradeEventType {
    ARMED,
    ENTRY_FILLED,
    STOP_ORDER_CREATED,
    PRE_TP1_DEFENSE_STOP_MOVED,
    TP1_HIT_BE_MOVED,
    TRAILING_STOP_MOVED,
    TRAILING_STOP_HIT,
    TP2_HIT,
    STOP_LOSS_HIT,
    BREAK_EVEN_HIT,
    MANUAL_CLOSE,
    CANCELLED,
    EXPIRED,
    APP_PAUSED,
    RESUMED;

    companion object {
        fun fromStorage(raw: String): SimTradeEventType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: ARMED
    }
}

@Serializable
data class SimPillarSnapshot(
    val type: String,
    val isAvailable: Boolean,
    val score: Int,
    val baseWeightPercent: Int,
    val effectiveWeightPercent: Int
)

/**
 * Decoupled confluence setup DTO fed into :feature:simbot from :feature:coins
 * without creating any circular dependency between modules.
 */
data class SimSetupCandidateInput(
    val style: String, // "CONSERVATIVE_PULLBACK" | "BREAKOUT_MOMENTUM" | "MARKET_MOMENTUM"
    val direction: SimTradeDirection,
    val status: String, // "READY" | "CONDITIONAL" | "WAIT"
    val entryLow: Double,
    val entryHigh: Double,
    val entryTriggerPrice: Double,
    val stopLossPrice: Double,
    val target1Price: Double,
    val target2Price: Double,
    val riskRewardRatio: Double,
    val anchor: String,
    val isRecommended: Boolean
)

data class SimConfluenceSignalInput(
    val coinId: String,
    val coinSymbol: String,
    val coinName: String,
    val coinImageUrl: String,
    val currentPriceUsd: Double,
    val timestampMillis: Long,
    val horizon: String,
    val score: Int,
    val verdict: String,
    val agreementPercent: Int,
    val marketRegime: String,
    val higherTimeframeTrend: String = "NEUTRAL",
    val atrPercent: Double,
    val vwapPrice: Double?,
    val smartAlerts: List<String>,
    val pillars: List<SimPillarSnapshot>,
    val setups: List<SimSetupCandidateInput>,
    val hasConflict: Boolean,
    val isLoadingInitial: Boolean
)

data class SimBotAccount(
    val id: Long = 1L,
    val initialEquityUsd: Double = SIM_BOT_DEFAULT_INITIAL_EQUITY_USD,
    val cashAvailableUsd: Double = SIM_BOT_DEFAULT_INITIAL_EQUITY_USD,
    val reservedMarginUsd: Double = 0.0,
    val realizedPnlUsd: Double = 0.0,
    val profile: SimBotRiskProfile = SimBotRiskProfile.MODERATE,
    val status: SimBotAccountStatus = SimBotAccountStatus.PAUSED,
    val pauseReason: SimBotPauseReason = SimBotPauseReason.NONE,
    val lastActiveAtMillis: Long? = null,
    val updatedAtMillis: Long = System.currentTimeMillis()
) {
    val totalRealizedEquityUsd: Double
        get() = (cashAvailableUsd + reservedMarginUsd).coerceAtLeast(0.0)
}

data class SimulatedTrade(
    val id: Long = 0L,
    val coinId: String,
    val coinSymbol: String,
    val coinName: String,
    val coinImageUrl: String,
    val profile: SimBotRiskProfile,
    val direction: SimTradeDirection,
    val status: SimTradeStatus,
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
    val closeReason: SimTradeCloseReason,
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
    // Frozen calibration snapshot
    val entryScore: Int,
    val entryVerdict: String,
    val entryAgreementPct: Int,
    val entryMarketRegime: String,
    val entryHtfTrend: String = "UNKNOWN",
    val entryAtrPct: Double,
    val entryVwapDistancePct: Double?,
    val entrySmartAlerts: List<String>,
    val entryPillars: List<SimPillarSnapshot>,
    val tp1Fraction: Double,
    val isArchivedSession: Boolean = false,
    val clientOrderId: String? = null,
    val exchangeOrderId: String? = null,
    val executionMode: String = "SIMULATED",
    val orderListId: Long? = null,
    val tp1OrderListId: Long? = null,
    val tp2OrderListId: Long? = null,
    val commissionAsset: String? = null,
    val commissionAmount: Double = 0.0,
    val syncStatus: String = "SYNCED"
) {
    fun unrealizedPnlUsd(currentPrice: Double): Double {
        if (!status.isPositionOpen || remainingQuantity <= 0.0 || !currentPrice.isFinite() || currentPrice <= 0.0) {
            return 0.0
        }
        return when (direction) {
            SimTradeDirection.LONG -> (currentPrice - avgEntryPrice) * remainingQuantity
            SimTradeDirection.SHORT -> (avgEntryPrice - currentPrice) * remainingQuantity
        }
    }

    fun realizedReturnPctOnRisk(): Double {
        if (riskAllocatedUsd <= 0.0) return 0.0
        return (realizedPnlUsd / riskAllocatedUsd) * 100.0
    }

    fun durationMinutes(nowMillis: Long = System.currentTimeMillis()): Long {
        val start = enteredAtMillis ?: return 0L
        val end = closedAtMillis ?: nowMillis
        return ((end - start).coerceAtLeast(0L)) / 60_000L
    }
}

data class SimulatedLedgerEntry(
    val id: Long = 0L,
    val tradeId: Long?,
    val coinId: String,
    val coinSymbol: String,
    val type: SimLedgerEntryType,
    val direction: SimTradeDirection?,
    val quantity: Double,
    val unitPrice: Double,
    val notionalUsd: Double,
    val feeUsd: Double,
    val realizedPnlUsd: Double,
    val timestampMillis: Long,
    val note: String = ""
)

data class SimulatedTradeEvent(
    val id: Long = 0L,
    val tradeId: Long,
    val type: SimTradeEventType,
    val price: Double,
    val detail: String,
    val timestampMillis: Long
)

data class SimBotChartMarker(
    val tradeId: Long,
    val timestampMillis: Long,
    val price: Double,
    val label: String,
    val direction: SimTradeDirection,
    val isEntry: Boolean,
    val isWin: Boolean?,
    val quantity: Double,
    val pnlUsd: Double,
    val score: Int
)

data class SimBotChartOverlay(
    val activeTrade: SimulatedTrade? = null,
    val activeTrades: List<SimulatedTrade> = listOfNotNull(activeTrade),
    val markers: List<SimBotChartMarker> = emptyList(),
    val isBotActive: Boolean = false,
    val lastSkipReason: SimSetupSkipReason? = null
)

sealed interface SimBotNotificationEvent {
    data class TradeArmed(val symbol: String, val direction: SimTradeDirection, val entryPrice: Double) : SimBotNotificationEvent
    data class TradeReplaced(
        val symbol: String,
        val direction: SimTradeDirection,
        val oldEntryPrice: Double,
        val newEntryPrice: Double
    ) : SimBotNotificationEvent
    data class TradeOpened(val symbol: String, val direction: SimTradeDirection, val entryPrice: Double) : SimBotNotificationEvent
    data class TradeTp1Hit(val symbol: String, val price: Double, val pnlUsd: Double) : SimBotNotificationEvent
    data class TradeClosed(val symbol: String, val reason: SimTradeCloseReason, val pnlUsd: Double) : SimBotNotificationEvent
    data class DailyLossLimitReached(val dailyLossPct: Double, val limitPct: Double) : SimBotNotificationEvent
    data object BotPausedOnAppClose : SimBotNotificationEvent
}
