package br.com.terras.app.market.analysis

enum class MarketRegime {
    TRENDING_UP,
    TRENDING_DOWN,
    SQUEEZE_BREAKOUT,
    RANGING
}

enum class HigherTimeframeTrend {
    BULLISH,
    BEARISH,
    NEUTRAL,
    UNKNOWN
}

enum class ConfluenceSmartAlert {
    SPOOFING_RISK,
    SHORT_TRAP_RISK,
    BUY_ABSORPTION,
    SELL_ABSORPTION,
    OVEREXTENDED_BUY,
    OVEREXTENDED_SELL
}

enum class EntrySetupStyle {
    CONSERVATIVE_PULLBACK,
    BREAKOUT_MOMENTUM
}

enum class EntrySetupDirection {
    LONG,
    SHORT
}

enum class EntrySetupStatus {
    READY,
    CONDITIONAL,
    WAIT
}

enum class EntrySetupAnchor {
    ORDER_BOOK_WALL,
    VWAP,
    EMA_BAND,
    EMA_FAST,
    KELTNER_CHANNEL,
    BOLLINGER_BAND,
    ATR_VOLATILITY
}

enum class ConfluenceWaitReason {
    CONFLICT_DETECTED,
    LOW_RISK_REWARD,
    OVEREXTENDED_PRICE,
    INSUFFICIENT_DATA
}

data class TradingEntrySetup(
    val style: EntrySetupStyle,
    val direction: EntrySetupDirection,
    val status: EntrySetupStatus,
    val entryLow: Double,
    val entryHigh: Double,
    val entryTriggerPrice: Double,
    val entryDistancePct: Double,
    val stopLossPrice: Double,
    val stopDistancePct: Double,
    val target1Price: Double,
    val target1DistancePct: Double,
    val target2Price: Double,
    val target2DistancePct: Double,
    val riskRewardRatio: Double,
    val anchor: EntrySetupAnchor,
    val requiresCvdConfirmation: Boolean,
    val isRecommended: Boolean
) {
    val isZoneRange: Boolean
        get() = kotlin.math.abs(entryHigh - entryLow) / entryTriggerPrice.coerceAtLeast(1e-9) >= 0.001
}

data class TradingEntryPlan(
    val spotPrice: Double,
    val marketRegime: MarketRegime,
    val higherTimeframeTrend: HigherTimeframeTrend = HigherTimeframeTrend.NEUTRAL,
    val atrPercent: Double,
    val vwapPrice: Double?,
    val smartAlerts: List<ConfluenceSmartAlert>,
    val setups: List<TradingEntrySetup>,
    val waitPriceTrigger: Double? = null,
    val waitReason: ConfluenceWaitReason? = null
) {
    companion object {
        val EMPTY = TradingEntryPlan(
            spotPrice = 0.0,
            marketRegime = MarketRegime.RANGING,
            higherTimeframeTrend = HigherTimeframeTrend.NEUTRAL,
            atrPercent = 0.0,
            vwapPrice = null,
            smartAlerts = emptyList(),
            setups = emptyList(),
            waitPriceTrigger = null,
            waitReason = ConfluenceWaitReason.INSUFFICIENT_DATA
        )
    }
}

data class ConfluenceScorePoint(
    val timestampMillis: Long,
    val score: Int,
    val verdict: TradingVerdict,
    val isKeyEvent: Boolean = false
)

data class ConfluenceTimelineEvent(
    val id: String,
    val timestampMillis: Long,
    val result: TradingConfluenceResult
) {
    val verdict: TradingVerdict get() = result.verdict
    val score: Int get() = result.score
    val pillars: List<ConfluencePillarResult> get() = result.pillars
    val entryPlan: TradingEntryPlan get() = result.entryPlan
}
