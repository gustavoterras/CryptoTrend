package br.com.terras.app.market.analysis

import br.com.terras.app.common.onchain.BlockchainNetwork
import br.com.terras.app.common.onchain.ExchangeFlowSummary
import br.com.terras.app.common.onchain.OrderBookWhaleWalls
import br.com.terras.app.market.model.MarketCoinMetadata
import br.com.terras.app.market.model.MarketPriceChange
import br.com.terras.app.market.model.MarketSentiment
import br.com.terras.app.market.network.LiveTradeFlowSnapshot
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign

enum class TradingHorizon {
    SHORT_TERM,
    SWING
}

enum class TradingVerdict {
    STRONG_BUY,
    BUY,
    NEUTRAL,
    SELL,
    STRONG_SELL
}

enum class ConfluencePillarType {
    TECHNICAL,
    ORDER_BOOK,
    EXECUTED_FLOW,
    WHALE_FLOW,
    SENTIMENT_MOMENTUM
}

sealed interface ConfluencePillarReason {
    data object ChartLoading : ConfluencePillarReason
    data object ChartInsufficientData : ConfluencePillarReason
    data class TechnicalSignal(
        val emaBullish: Boolean,
        val rsiValue: Int,
        val volumeConfirmed: Boolean,
        val bollOverbought: Boolean,
        val bollOversold: Boolean
    ) : ConfluencePillarReason

    data object OrderBookLoading : ConfluencePillarReason
    data object OrderBookUnavailable : ConfluencePillarReason
    data class OrderBookImbalance(
        val bidPercent: Int,
        val askPercent: Int,
        val hasNearbySupportWall: Boolean,
        val hasNearbyResistanceWall: Boolean
    ) : ConfluencePillarReason

    data object ExecutedFlowLoading : ConfluencePillarReason
    data object ExecutedFlowUnavailable : ConfluencePillarReason
    data class ExecutedFlowSummary(
        val cvdDeltaUsd: Double,
        val whaleCvdUsd: Double,
        val retailCvdUsd: Double,
        val tradesPerMinute: Int,
        val hasSweep: Boolean,
        val sweepIsBuy: Boolean
    ) : ConfluencePillarReason

    data object WhaleFlowLoading : ConfluencePillarReason
    data object WhaleFlowUnavailable : ConfluencePillarReason
    data class WhaleFlowImbalance(
        val outflowPercent: Int,
        val inflowPercent: Int,
        val txCount: Int
    ) : ConfluencePillarReason

    data object SentimentUnavailable : ConfluencePillarReason
    data class SentimentMomentumSummary(
        val dominantChangePercent: Double,
        val dominantPeriodLabel: String,
        val bullishVotesPercent: Int?,
        val extremeCaution: Boolean
    ) : ConfluencePillarReason
}

data class ConfluencePillarResult(
    val type: ConfluencePillarType,
    val isAvailable: Boolean,
    val score: Int,
    val baseWeightPercent: Int,
    val effectiveWeightPercent: Int,
    val reason: ConfluencePillarReason
)

data class TradingConfluenceResult(
    val horizon: TradingHorizon,
    val score: Int,
    val verdict: TradingVerdict,
    val agreementPercent: Int,
    val activePillarCount: Int,
    val hasConflict: Boolean,
    val isPartialData: Boolean,
    val isLoadingInitial: Boolean,
    val pillars: List<ConfluencePillarResult>,
    val entryPlan: TradingEntryPlan = TradingEntryPlan.EMPTY,
    val rawScore: Int = score,
    val smoothedScoreExact: Double = score.toDouble(),
    val rawHasConflict: Boolean = hasConflict
)

data class TradingConfluenceInput(
    val horizon: TradingHorizon,
    val chartPrices: List<Double>,
    val chartVolumes: List<Double>,
    val isChartLoading: Boolean,
    val orderBookWalls: OrderBookWhaleWalls?,
    val isOrderBookLoading: Boolean,
    val isOrderBookUnavailable: Boolean,
    val exchangeFlow: ExchangeFlowSummary,
    val hasLoadedWhaleData: Boolean,
    val isWhaleLoading: Boolean,
    val supportedNetworks: List<BlockchainNetwork>,
    val coinMetadata: MarketCoinMetadata?,
    val chartHighs: List<Double?> = emptyList(),
    val chartLows: List<Double?> = emptyList(),
    val chartTimestamps: List<Long> = emptyList(),
    val tradeFlow: LiveTradeFlowSnapshot = LiveTradeFlowSnapshot.EMPTY,
    val spotPrice: Double = 0.0,
    val previousScore: Double? = null,
    val elapsedMillis: Long? = null,
    val previousVerdict: TradingVerdict? = null,
    val suppressConflictOverride: Boolean = false,
    val forcedVerdict: TradingVerdict? = null
)

/**
 * Pure JVM engine computing a multi-pillar Buy / Neutral / Sell confluence signal (-100..+100)
 * from chart indicators (EMA, RSI, Bollinger, VWAP, ATR), live order book depth, executed CVD flow,
 * on-chain whale flows, and sentiment/momentum — plus smart regime weighting, trap/absorption detection,
 * time-based EMA smoothing, verdict hysteresis, and concrete entry setups with structural stops,
 * targets, and Risk:Reward ratios.
 */
object TradingConfluenceCalculator {

    private const val STRONG_BUY_THRESHOLD = 55
    private const val BUY_THRESHOLD = 18
    private const val SELL_THRESHOLD = -18
    private const val STRONG_SELL_THRESHOLD = -55

    private const val HYST_STRONG_BUY_ENTER = 58
    private const val HYST_STRONG_BUY_EXIT = 48
    private const val HYST_BUY_ENTER = 22
    private const val HYST_BUY_EXIT = 12
    private const val HYST_SELL_ENTER = -22
    private const val HYST_SELL_EXIT = -12
    private const val HYST_STRONG_SELL_ENTER = -58
    private const val HYST_STRONG_SELL_EXIT = -48

    private const val CONFLICT_SINGLE_PILLAR_THRESHOLD = 35
    private const val CONFLICT_OPPOSING_WEIGHT_THRESHOLD = 30
    private const val CONFLICT_OPPOSING_PILLAR_THRESHOLD = 18

    private const val NEARBY_WALL_DISTANCE_PCT = 1.5
    private const val WALL_MEDIAN_MULTIPLE_THRESHOLD = 1.8

    private const val MOMENTUM_RETENTION_WEIGHT = 0.75
    private const val MOMENTUM_NEW_SAMPLE_WEIGHT = 0.25

    const val SHORT_TERM_HALF_LIFE_SECONDS = 30.0
    const val SWING_HALF_LIFE_SECONDS = 90.0
    private const val MIN_ELAPSED_SECONDS = 0.25
    private const val MAX_ELAPSED_SECONDS = 300.0
    private const val FIB_CONFLUENCE_MIN_TREND_SCORE = 12.0
    private const val FIB_GOLDEN_ZONE_SCORE_BOOST = 5.0

    fun calculate(input: TradingConfluenceInput): TradingConfluenceResult {
        val fallbackSpot = input.spotPrice.takeIf { it.isFinite() && it > 0.0 }
            ?: input.coinMetadata?.spotPriceUsd?.takeIf { it.isFinite() && it > 0.0 }
            ?: input.orderBookWalls?.spotPriceUsd?.takeIf { it.isFinite() && it > 0.0 }
            ?: 0.0

        val techContext = TradingConfluenceSetupBuilder.analyzeTechnicalContext(
            prices = input.chartPrices,
            highs = input.chartHighs,
            lows = input.chartLows,
            volumes = input.chartVolumes,
            timestamps = input.chartTimestamps,
            fallbackSpotPrice = fallbackSpot
        )

        val technicalDraft = evaluateTechnical(
            prices = input.chartPrices,
            volumes = input.chartVolumes,
            isChartLoading = input.isChartLoading,
            horizon = input.horizon,
            techContext = techContext
        )
        val orderBookDraft = evaluateOrderBook(
            walls = input.orderBookWalls,
            isLoading = input.isOrderBookLoading,
            isUnavailable = input.isOrderBookUnavailable
        )
        val executedFlowDraft = evaluateExecutedFlow(tradeFlow = input.tradeFlow)
        val whaleFlowDraft = evaluateWhaleFlow(
            flow = input.exchangeFlow,
            hasLoaded = input.hasLoadedWhaleData,
            isLoading = input.isWhaleLoading,
            supportedNetworks = input.supportedNetworks
        )
        val sentimentDraft = evaluateSentimentMomentum(
            metadata = input.coinMetadata,
            horizon = input.horizon
        )

        val drafts = listOf(
            technicalDraft,
            orderBookDraft,
            executedFlowDraft,
            whaleFlowDraft,
            sentimentDraft
        )
        val baseWeights = baseWeightsFor(
            horizon = input.horizon,
            regime = techContext.marketRegime,
            hasExecutedFlow = executedFlowDraft.isAvailable
        )
        val effectiveWeights = redistributeWeights(drafts, baseWeights)

        val pillars = drafts.map { draft ->
            ConfluencePillarResult(
                type = draft.type,
                isAvailable = draft.isAvailable,
                score = if (draft.isAvailable) draft.score.coerceIn(-100, 100) else 0,
                baseWeightPercent = baseWeights.getValue(draft.type),
                effectiveWeightPercent = effectiveWeights.getValue(draft.type),
                reason = draft.reason
            )
        }

        val activePillars = pillars.filter { it.isAvailable }
        val activeCount = activePillars.size
        val isPartialData = activeCount in 1 until pillars.size
        val isLoadingInitial = activeCount == 0 &&
            (input.isChartLoading || input.isOrderBookLoading || input.isWhaleLoading || input.tradeFlow.isLoading)

        if (activeCount == 0) {
            return TradingConfluenceResult(
                horizon = input.horizon,
                score = 0,
                verdict = TradingVerdict.NEUTRAL,
                agreementPercent = 0,
                activePillarCount = 0,
                hasConflict = false,
                isPartialData = false,
                isLoadingInitial = isLoadingInitial,
                pillars = pillars,
                entryPlan = TradingEntryPlan.EMPTY
            )
        }

        val preliminaryScore = (activePillars.sumOf { it.score * it.effectiveWeightPercent } / 100.0)
            .roundToInt()
            .coerceIn(-100, 100)

        val flowAndTrapAlerts = TradingConfluenceSetupBuilder.detectSmartAlerts(
            tech = techContext,
            orderBookWalls = input.orderBookWalls,
            orderBookScore = orderBookDraft.score,
            orderBookAvailable = orderBookDraft.isAvailable,
            executedFlowScore = executedFlowDraft.score,
            executedFlowAvailable = executedFlowDraft.isAvailable,
            tradeFlow = input.tradeFlow,
            preliminaryScore = preliminaryScore,
            includeOverextended = false
        )

        var adjustedScoreDouble = activePillars.sumOf { pillar ->
            val obMultiplier = when {
                pillar.type == ConfluencePillarType.ORDER_BOOK &&
                    (ConfluenceSmartAlert.SPOOFING_RISK in flowAndTrapAlerts ||
                        ConfluenceSmartAlert.SHORT_TRAP_RISK in flowAndTrapAlerts) -> 0.55
                else -> 1.0
            }
            (pillar.score * obMultiplier * pillar.effectiveWeightPercent) / 100.0
        }

        if (ConfluenceSmartAlert.BUY_ABSORPTION in flowAndTrapAlerts) adjustedScoreDouble += 8.0
        if (ConfluenceSmartAlert.SELL_ABSORPTION in flowAndTrapAlerts) adjustedScoreDouble -= 8.0

        // Modest Fibonacci Golden Zone (0.382-0.618) pullback confluence boost — never standalone
        if (TradingConfluenceSetupBuilder.isNearFibonacciGoldenZone(
                price = techContext.spotPrice,
                tech = techContext,
                spot = techContext.spotPrice
            )
        ) {
            if (adjustedScoreDouble >= FIB_CONFLUENCE_MIN_TREND_SCORE &&
                techContext.marketRegime == MarketRegime.TRENDING_UP
            ) {
                adjustedScoreDouble += FIB_GOLDEN_ZONE_SCORE_BOOST
            } else if (adjustedScoreDouble <= -FIB_CONFLUENCE_MIN_TREND_SCORE &&
                techContext.marketRegime == MarketRegime.TRENDING_DOWN
            ) {
                adjustedScoreDouble -= FIB_GOLDEN_ZONE_SCORE_BOOST
            }
        }

        // M7: Apply a 25% counter-trend headwind when 15m signal opposes the derived 1h macro trend
        val isCounterTrendHtf =
            (techContext.higherTimeframeTrend == HigherTimeframeTrend.BEARISH && adjustedScoreDouble > 0.0) ||
                (techContext.higherTimeframeTrend == HigherTimeframeTrend.BULLISH && adjustedScoreDouble < 0.0)
        if (isCounterTrendHtf) {
            adjustedScoreDouble *= 0.75
        }

        val rawNetScoreDouble = adjustedScoreDouble.coerceIn(-100.0, 100.0)
        val rawNetScore = rawNetScoreDouble.roundToInt().coerceIn(-100, 100)
        val smartAlerts = (flowAndTrapAlerts + TradingConfluenceSetupBuilder.detectOverextendedAlerts(
            tech = techContext,
            orderBookWalls = input.orderBookWalls,
            score = rawNetScore
        )).distinct()
        val prev = input.previousScore?.takeIf { it.isFinite() }
        val smoothedScoreDouble = if (prev != null) {
            val alpha = computeSmoothingAlpha(
                horizon = input.horizon,
                elapsedMillis = input.elapsedMillis
            )
            (prev * (1.0 - alpha) + rawNetScoreDouble * alpha)
                .coerceIn(-100.0, 100.0)
        } else {
            rawNetScoreDouble
        }
        val netScore = smoothedScoreDouble.roundToInt().coerceIn(-100, 100)

        val hasStrongBull = activePillars.any { it.score >= CONFLICT_SINGLE_PILLAR_THRESHOLD }
        val hasStrongBear = activePillars.any { it.score <= -CONFLICT_SINGLE_PILLAR_THRESHOLD }
        val bullishWeight = activePillars
            .filter { it.score >= CONFLICT_OPPOSING_PILLAR_THRESHOLD }
            .sumOf { it.effectiveWeightPercent }
        val bearishWeight = activePillars
            .filter { it.score <= -CONFLICT_OPPOSING_PILLAR_THRESHOLD }
            .sumOf { it.effectiveWeightPercent }

        val rawHasConflict = activeCount >= 2 && (
            (hasStrongBull && hasStrongBear) ||
                (bullishWeight >= CONFLICT_OPPOSING_WEIGHT_THRESHOLD &&
                    bearishWeight >= CONFLICT_OPPOSING_WEIGHT_THRESHOLD)
            )
        val effectiveHasConflict = rawHasConflict && !input.suppressConflictOverride

        val rawVerdict = resolveVerdict(
            activeCount = activeCount,
            hasConflict = effectiveHasConflict,
            netScore = netScore,
            previousVerdict = input.previousVerdict
        )

        val unclampedVerdict = when {
            rawVerdict == TradingVerdict.STRONG_BUY &&
                ConfluenceSmartAlert.OVEREXTENDED_BUY in smartAlerts -> TradingVerdict.BUY
            rawVerdict == TradingVerdict.STRONG_SELL &&
                ConfluenceSmartAlert.OVEREXTENDED_SELL in smartAlerts -> TradingVerdict.SELL
            else -> rawVerdict
        }
        val verdict = input.forcedVerdict ?: unclampedVerdict

        val agreementPercent = computeAgreementPercent(
            activePillars = activePillars,
            netScore = netScore,
            hasConflict = effectiveHasConflict
        )

        val entryPlan = TradingConfluenceSetupBuilder.buildEntryPlan(
            tech = techContext,
            orderBookWalls = input.orderBookWalls,
            verdict = verdict,
            score = netScore,
            activePillarCount = activeCount,
            hasConflict = effectiveHasConflict,
            executedFlowScore = if (executedFlowDraft.isAvailable) executedFlowDraft.score else 0,
            smartAlerts = smartAlerts
        )

        return TradingConfluenceResult(
            horizon = input.horizon,
            score = netScore,
            verdict = verdict,
            agreementPercent = agreementPercent,
            activePillarCount = activeCount,
            hasConflict = effectiveHasConflict,
            isPartialData = isPartialData,
            isLoadingInitial = isLoadingInitial,
            pillars = pillars,
            entryPlan = entryPlan,
            rawScore = rawNetScore,
            smoothedScoreExact = smoothedScoreDouble,
            rawHasConflict = rawHasConflict
        )
    }

    private fun computeSmoothingAlpha(
        horizon: TradingHorizon,
        elapsedMillis: Long?
    ): Double {
        if (elapsedMillis == null) return MOMENTUM_NEW_SAMPLE_WEIGHT
        val dtSeconds = (elapsedMillis / 1000.0).coerceIn(MIN_ELAPSED_SECONDS, MAX_ELAPSED_SECONDS)
        val halfLifeSeconds = when (horizon) {
            TradingHorizon.SHORT_TERM -> SHORT_TERM_HALF_LIFE_SECONDS
            TradingHorizon.SWING -> SWING_HALF_LIFE_SECONDS
        }
        return (1.0 - Math.pow(0.5, dtSeconds / halfLifeSeconds)).coerceIn(0.01, 0.95)
    }

    private fun resolveVerdict(
        activeCount: Int,
        hasConflict: Boolean,
        netScore: Int,
        previousVerdict: TradingVerdict?
    ): TradingVerdict {
        if (activeCount < 2 || hasConflict) return TradingVerdict.NEUTRAL
        if (previousVerdict == null) {
            return when {
                netScore >= STRONG_BUY_THRESHOLD -> TradingVerdict.STRONG_BUY
                netScore >= BUY_THRESHOLD -> TradingVerdict.BUY
                netScore <= STRONG_SELL_THRESHOLD -> TradingVerdict.STRONG_SELL
                netScore <= SELL_THRESHOLD -> TradingVerdict.SELL
                else -> TradingVerdict.NEUTRAL
            }
        }
        return when (previousVerdict) {
            TradingVerdict.STRONG_BUY -> when {
                netScore >= HYST_STRONG_BUY_EXIT -> TradingVerdict.STRONG_BUY
                netScore >= HYST_BUY_EXIT -> TradingVerdict.BUY
                netScore <= HYST_STRONG_SELL_ENTER -> TradingVerdict.STRONG_SELL
                netScore <= HYST_SELL_ENTER -> TradingVerdict.SELL
                else -> TradingVerdict.NEUTRAL
            }
            TradingVerdict.BUY -> when {
                netScore >= HYST_STRONG_BUY_ENTER -> TradingVerdict.STRONG_BUY
                netScore >= HYST_BUY_EXIT -> TradingVerdict.BUY
                netScore <= HYST_STRONG_SELL_ENTER -> TradingVerdict.STRONG_SELL
                netScore <= HYST_SELL_ENTER -> TradingVerdict.SELL
                else -> TradingVerdict.NEUTRAL
            }
            TradingVerdict.SELL -> when {
                netScore <= HYST_STRONG_SELL_ENTER -> TradingVerdict.STRONG_SELL
                netScore <= HYST_SELL_EXIT -> TradingVerdict.SELL
                netScore >= HYST_STRONG_BUY_ENTER -> TradingVerdict.STRONG_BUY
                netScore >= HYST_BUY_ENTER -> TradingVerdict.BUY
                else -> TradingVerdict.NEUTRAL
            }
            TradingVerdict.STRONG_SELL -> when {
                netScore <= HYST_STRONG_SELL_EXIT -> TradingVerdict.STRONG_SELL
                netScore <= HYST_SELL_EXIT -> TradingVerdict.SELL
                netScore >= HYST_STRONG_BUY_ENTER -> TradingVerdict.STRONG_BUY
                netScore >= HYST_BUY_ENTER -> TradingVerdict.BUY
                else -> TradingVerdict.NEUTRAL
            }
            TradingVerdict.NEUTRAL -> when {
                netScore >= HYST_STRONG_BUY_ENTER -> TradingVerdict.STRONG_BUY
                netScore >= HYST_BUY_ENTER -> TradingVerdict.BUY
                netScore <= HYST_STRONG_SELL_ENTER -> TradingVerdict.STRONG_SELL
                netScore <= HYST_SELL_ENTER -> TradingVerdict.SELL
                else -> TradingVerdict.NEUTRAL
            }
        }
    }

    private fun baseWeightsFor(
        horizon: TradingHorizon,
        regime: MarketRegime,
        hasExecutedFlow: Boolean
    ): Map<ConfluencePillarType, Int> {
        if (!hasExecutedFlow) {
            return when (horizon) {
                TradingHorizon.SHORT_TERM -> mapOf(
                    ConfluencePillarType.TECHNICAL to 35,
                    ConfluencePillarType.ORDER_BOOK to 35,
                    ConfluencePillarType.EXECUTED_FLOW to 0,
                    ConfluencePillarType.WHALE_FLOW to 15,
                    ConfluencePillarType.SENTIMENT_MOMENTUM to 15
                )
                TradingHorizon.SWING -> mapOf(
                    ConfluencePillarType.TECHNICAL to 35,
                    ConfluencePillarType.ORDER_BOOK to 15,
                    ConfluencePillarType.EXECUTED_FLOW to 0,
                    ConfluencePillarType.WHALE_FLOW to 30,
                    ConfluencePillarType.SENTIMENT_MOMENTUM to 20
                )
            }
        }

        return when (horizon) {
            TradingHorizon.SHORT_TERM -> when (regime) {
                MarketRegime.SQUEEZE_BREAKOUT -> mapOf(
                    ConfluencePillarType.TECHNICAL to 24,
                    ConfluencePillarType.ORDER_BOOK to 30,
                    ConfluencePillarType.EXECUTED_FLOW to 26,
                    ConfluencePillarType.WHALE_FLOW to 10,
                    ConfluencePillarType.SENTIMENT_MOMENTUM to 10
                )
                MarketRegime.TRENDING_UP, MarketRegime.TRENDING_DOWN -> mapOf(
                    ConfluencePillarType.TECHNICAL to 30,
                    ConfluencePillarType.ORDER_BOOK to 24,
                    ConfluencePillarType.EXECUTED_FLOW to 24,
                    ConfluencePillarType.WHALE_FLOW to 12,
                    ConfluencePillarType.SENTIMENT_MOMENTUM to 10
                )
                MarketRegime.RANGING -> mapOf(
                    ConfluencePillarType.TECHNICAL to 26,
                    ConfluencePillarType.ORDER_BOOK to 32,
                    ConfluencePillarType.EXECUTED_FLOW to 20,
                    ConfluencePillarType.WHALE_FLOW to 12,
                    ConfluencePillarType.SENTIMENT_MOMENTUM to 10
                )
            }
            TradingHorizon.SWING -> when (regime) {
                MarketRegime.SQUEEZE_BREAKOUT -> mapOf(
                    ConfluencePillarType.TECHNICAL to 32,
                    ConfluencePillarType.ORDER_BOOK to 16,
                    ConfluencePillarType.EXECUTED_FLOW to 18,
                    ConfluencePillarType.WHALE_FLOW to 20,
                    ConfluencePillarType.SENTIMENT_MOMENTUM to 14
                )
                MarketRegime.TRENDING_UP, MarketRegime.TRENDING_DOWN -> mapOf(
                    ConfluencePillarType.TECHNICAL to 34,
                    ConfluencePillarType.ORDER_BOOK to 12,
                    ConfluencePillarType.EXECUTED_FLOW to 16,
                    ConfluencePillarType.WHALE_FLOW to 24,
                    ConfluencePillarType.SENTIMENT_MOMENTUM to 14
                )
                MarketRegime.RANGING -> mapOf(
                    ConfluencePillarType.TECHNICAL to 30,
                    ConfluencePillarType.ORDER_BOOK to 18,
                    ConfluencePillarType.EXECUTED_FLOW to 14,
                    ConfluencePillarType.WHALE_FLOW to 24,
                    ConfluencePillarType.SENTIMENT_MOMENTUM to 14
                )
            }
        }
    }

    private data class PillarDraft(
        val type: ConfluencePillarType,
        val isAvailable: Boolean,
        val score: Int,
        val reason: ConfluencePillarReason
    )

    private fun redistributeWeights(
        drafts: List<PillarDraft>,
        baseWeights: Map<ConfluencePillarType, Int>
    ): Map<ConfluencePillarType, Int> {
        val available = drafts.filter { it.isAvailable && baseWeights.getValue(it.type) > 0 }
        val totalBaseAvailable = available.sumOf { baseWeights.getValue(it.type) }
        if (available.isEmpty() || totalBaseAvailable <= 0) {
            return drafts.associate { it.type to 0 }
        }

        val rawAllocations = available.map { draft ->
            val exact = (baseWeights.getValue(draft.type) * 100.0) / totalBaseAvailable
            val floored = exact.toInt()
            Triple(draft.type, floored, exact - floored)
        }.toMutableList()

        var remainder = 100 - rawAllocations.sumOf { it.second }
        val indicesByRemainder = rawAllocations.indices.sortedByDescending { rawAllocations[it].third }
        var cursor = 0
        while (remainder > 0 && indicesByRemainder.isNotEmpty()) {
            val idx = indicesByRemainder[cursor % indicesByRemainder.size]
            val item = rawAllocations[idx]
            rawAllocations[idx] = item.copy(second = item.second + 1)
            remainder--
            cursor++
        }

        val result = drafts.associate { it.type to 0 }.toMutableMap()
        rawAllocations.forEach { (type, weight, _) ->
            result[type] = weight
        }
        return result
    }

    private fun evaluateTechnical(
        prices: List<Double>,
        volumes: List<Double>,
        isChartLoading: Boolean,
        horizon: TradingHorizon,
        techContext: TechnicalContextSnapshot
    ): PillarDraft {
        val cleanPrices = prices.filter { it.isFinite() && it > 0.0 }
        if (cleanPrices.size < 15) {
            return PillarDraft(
                type = ConfluencePillarType.TECHNICAL,
                isAvailable = false,
                score = 0,
                reason = if (isChartLoading) {
                    ConfluencePillarReason.ChartLoading
                } else {
                    ConfluencePillarReason.ChartInsufficientData
                }
            )
        }

        val latestPrice = techContext.spotPrice.takeIf { it.isFinite() && it > 0.0 } ?: cleanPrices.last()
        val emaShort = techContext.emaShort
        val emaLong = techContext.emaLong
        val emaBullish = emaShort >= emaLong
        val emaSpreadPct = techContext.emaSpreadPct
        val emaCrossScore = if (emaBullish) 24.0 else -24.0
        val priceAboveShortScore = if (latestPrice >= emaShort) 14.0 else -14.0
        // Volatility-normalize EMA spread so calm assets (BTC) and volatile alts scale comparably
        val normAtr = techContext.atrPercent.coerceAtLeast(0.5)
        val spreadBoost = ((emaSpreadPct / normAtr) * 6.0).coerceIn(-12.0, 12.0)
        val emaTotal = (emaCrossScore + priceAboveShortScore + spreadBoost).coerceIn(-50.0, 50.0)

        val rsiValue = techContext.rsiValue
        val rsiRounded = rsiValue.roundToInt().coerceIn(0, 100)

        // Smooth piecewise-linear RSI response eliminates the 32-point step cliff at RSI 70
        val rsiComponent = when (horizon) {
            TradingHorizon.SHORT_TERM -> interpolatePiecewiseLinear(
                x = rsiValue,
                knots = SHORT_TERM_RSI_KNOTS
            )
            TradingHorizon.SWING -> interpolatePiecewiseLinear(
                x = rsiValue,
                knots = SWING_RSI_KNOTS
            )
        }

        val pctB = techContext.bollPctB
        var bollOverbought = false
        var bollOversold = false
        val bollComponent = if (pctB != null) {
            bollOversold = pctB <= 0.12
            bollOverbought = pctB >= 0.88
            when (horizon) {
                TradingHorizon.SHORT_TERM -> when {
                    pctB <= 0.12 -> 16.0
                    pctB >= 0.90 -> -16.0
                    else -> 0.0
                }
                TradingHorizon.SWING -> when {
                    pctB in 0.55..0.85 -> 12.0
                    pctB in 0.15..0.42 -> -10.0
                    else -> 0.0
                }
            }
        } else {
            0.0
        }

        val positiveVolumes = volumes.filter { it.isFinite() && it > 0.0 }
        var volumeConfirmed = false
        if (positiveVolumes.size >= 8) {
            val latestVol = positiveVolumes.last()
            val baselineWindow = positiveVolumes.dropLast(1).takeLast(15)
            val avgVol = if (baselineWindow.isNotEmpty()) baselineWindow.average() else 0.0
            if (avgVol > 0.0 && latestVol / avgVol >= 1.25) {
                volumeConfirmed = true
            }
        }

        val vwapScore = techContext.vwapDistancePct?.let { distPct ->
            when {
                distPct in 0.1..2.0 -> 6.0
                distPct in -2.0..-0.1 -> -6.0
                else -> 0.0
            }
        } ?: 0.0

        val emaWeight = if (horizon == TradingHorizon.SWING) 1.05 else 0.80
        var combined = (emaTotal * emaWeight) + rsiComponent + bollComponent + vwapScore
        if (volumeConfirmed && abs(combined) >= 12.0) {
            combined *= 1.15
        }

        return PillarDraft(
            type = ConfluencePillarType.TECHNICAL,
            isAvailable = true,
            score = combined.roundToInt().coerceIn(-100, 100),
            reason = ConfluencePillarReason.TechnicalSignal(
                emaBullish = emaBullish,
                rsiValue = rsiRounded,
                volumeConfirmed = volumeConfirmed,
                bollOverbought = bollOverbought,
                bollOversold = bollOversold
            )
        )
    }

    private fun evaluateOrderBook(
        walls: OrderBookWhaleWalls?,
        isLoading: Boolean,
        isUnavailable: Boolean
    ): PillarDraft {
        if (walls == null || isUnavailable) {
            return PillarDraft(
                type = ConfluencePillarType.ORDER_BOOK,
                isAvailable = false,
                score = 0,
                reason = if (isLoading && !isUnavailable) {
                    ConfluencePillarReason.OrderBookLoading
                } else {
                    ConfluencePillarReason.OrderBookUnavailable
                }
            )
        }

        val baseImbalance = (walls.nearBidDominancePercent - 50) * 1.8
        val nearbySupport = walls.strongestBidWall?.let { w ->
            abs(w.distancePercentFromSpot) <= NEARBY_WALL_DISTANCE_PCT &&
                w.medianMultiple >= WALL_MEDIAN_MULTIPLE_THRESHOLD
        } ?: false
        val nearbyResistance = walls.strongestAskWall?.let { w ->
            abs(w.distancePercentFromSpot) <= NEARBY_WALL_DISTANCE_PCT &&
                w.medianMultiple >= WALL_MEDIAN_MULTIPLE_THRESHOLD
        } ?: false

        // Reduced from ±16 to ±10 because nearby walls already contribute to nearBidDominancePercent
        var wallBias = 0.0
        if (nearbySupport) wallBias += 10.0
        if (nearbyResistance) wallBias -= 10.0

        val totalScore = (baseImbalance + wallBias).roundToInt().coerceIn(-100, 100)
        return PillarDraft(
            type = ConfluencePillarType.ORDER_BOOK,
            isAvailable = true,
            score = totalScore,
            reason = ConfluencePillarReason.OrderBookImbalance(
                bidPercent = walls.bidDominancePercent,
                askPercent = walls.askDominancePercent,
                hasNearbySupportWall = nearbySupport,
                hasNearbyResistanceWall = nearbyResistance
            )
        )
    }

    private fun evaluateExecutedFlow(tradeFlow: LiveTradeFlowSnapshot): PillarDraft {
        val totalVolume = tradeFlow.buyVolumeUsd + tradeFlow.sellVolumeUsd
        if (tradeFlow.isUnavailable || !tradeFlow.isConnected || tradeFlow.totalTradesInWindow < 3 || totalVolume <= 0.0) {
            return PillarDraft(
                type = ConfluencePillarType.EXECUTED_FLOW,
                isAvailable = false,
                score = 0,
                reason = if (tradeFlow.isLoading && !tradeFlow.isUnavailable) {
                    ConfluencePillarReason.ExecutedFlowLoading
                } else {
                    ConfluencePillarReason.ExecutedFlowUnavailable
                }
            )
        }

        val ratioScore = ((tradeFlow.buyPressureRatio - 0.5f) * 140.0).coerceIn(-70.0, 70.0)
        val whaleTotal = tradeFlow.whaleBuyVolumeUsd + tradeFlow.whaleSellVolumeUsd
        val minWhaleTotal = if (tradeFlow.whaleThresholdUsd.isFinite() && tradeFlow.whaleThresholdUsd > 0.0) {
            (tradeFlow.whaleThresholdUsd * 0.5).coerceIn(500.0, 25_000.0)
        } else {
            2_500.0
        }
        val whaleScore = if (whaleTotal >= minWhaleTotal) {
            val whaleRatio = ((tradeFlow.whaleCvdUsd) / whaleTotal).coerceIn(-1.0, 1.0)
            whaleRatio * 28.0
        } else {
            0.0
        }
        val sweepScore = tradeFlow.activeSweep?.takeIf { it.tradeCount >= 3 }?.let { sweep ->
            if (sweep.isBuy) 12.0 else -12.0
        } ?: 0.0

        val combined = (ratioScore + whaleScore + sweepScore).roundToInt().coerceIn(-100, 100)

        return PillarDraft(
            type = ConfluencePillarType.EXECUTED_FLOW,
            isAvailable = true,
            score = combined,
            reason = ConfluencePillarReason.ExecutedFlowSummary(
                cvdDeltaUsd = tradeFlow.cvdUsd,
                whaleCvdUsd = tradeFlow.whaleCvdUsd,
                retailCvdUsd = tradeFlow.retailCvdUsd,
                tradesPerMinute = tradeFlow.tradesPerMinute,
                hasSweep = tradeFlow.activeSweep != null,
                sweepIsBuy = tradeFlow.activeSweep?.isBuy == true
            )
        )
    }

    private fun evaluateWhaleFlow(
        flow: ExchangeFlowSummary,
        hasLoaded: Boolean,
        isLoading: Boolean,
        supportedNetworks: List<BlockchainNetwork>
    ): PillarDraft {
        val totalFlowUsd = flow.inflowUsd + flow.outflowUsd
        if (supportedNetworks.isEmpty() || !hasLoaded || totalFlowUsd <= 0.0) {
            return PillarDraft(
                type = ConfluencePillarType.WHALE_FLOW,
                isAvailable = false,
                score = 0,
                reason = if (isLoading && !hasLoaded && supportedNetworks.isNotEmpty()) {
                    ConfluencePillarReason.WhaleFlowLoading
                } else {
                    ConfluencePillarReason.WhaleFlowUnavailable
                }
            )
        }

        val outflowShare = (flow.outflowUsd / totalFlowUsd).coerceIn(0.0, 1.0)
        val outflowPct = (outflowShare * 100.0).roundToInt().coerceIn(0, 100)
        val inflowPct = 100 - outflowPct
        val txCount = flow.inflowCount + flow.outflowCount
        val rawRatio = ((flow.outflowUsd - flow.inflowUsd) / totalFlowUsd).coerceIn(-1.0, 1.0)
        val sampleScale = when {
            txCount >= 6 -> 1.0
            txCount >= 4 -> 0.85
            txCount >= 2 -> 0.60
            else -> 0.35
        }
        val score = (rawRatio * 100.0 * sampleScale).roundToInt().coerceIn(-100, 100)

        return PillarDraft(
            type = ConfluencePillarType.WHALE_FLOW,
            isAvailable = true,
            score = score,
            reason = ConfluencePillarReason.WhaleFlowImbalance(
                outflowPercent = outflowPct,
                inflowPercent = inflowPct,
                txCount = txCount
            )
        )
    }

    private fun evaluateSentimentMomentum(
        metadata: MarketCoinMetadata?,
        horizon: TradingHorizon
    ): PillarDraft {
        if (metadata == null) {
            return PillarDraft(
                type = ConfluencePillarType.SENTIMENT_MOMENTUM,
                isAvailable = false,
                score = 0,
                reason = ConfluencePillarReason.SentimentUnavailable
            )
        }

        val parsedPeriods = metadata.priceChanges.mapNotNull { item ->
            val value = resolvePeriodPercentage(item) ?: return@mapNotNull null
            item.periodLabel.uppercase() to value
        }.toMap()

        val momentumWeights = when (horizon) {
            TradingHorizon.SHORT_TERM -> listOf("1D" to 0.75, "7D" to 0.25)
            TradingHorizon.SWING -> listOf("1D" to 0.20, "7D" to 0.45, "30D" to 0.35)
        }

        var weightedChangeSum = 0.0
        var activeChangeWeight = 0.0
        var dominantLabel = "1D"
        var dominantChange = 0.0
        var dominantBestWeight = -1.0

        momentumWeights.forEach { (label, weight) ->
            val pct = parsedPeriods[label] ?: return@forEach
            weightedChangeSum += pct * weight
            activeChangeWeight += weight
            if (weight > dominantBestWeight) {
                dominantBestWeight = weight
                dominantLabel = label
                dominantChange = pct
            }
        }

        val hasMomentum = activeChangeWeight > 0.0
        val sentiment: MarketSentiment? = metadata.sentiment
        if (!hasMomentum && sentiment == null) {
            return PillarDraft(
                type = ConfluencePillarType.SENTIMENT_MOMENTUM,
                isAvailable = false,
                score = 0,
                reason = ConfluencePillarReason.SentimentUnavailable
            )
        }

        val momentumScore = if (hasMomentum) {
            val normalizedChange = weightedChangeSum / activeChangeWeight
            val scaleMaxPct = if (horizon == TradingHorizon.SHORT_TERM) 10.0 else 20.0
            ((normalizedChange / scaleMaxPct) * 65.0).coerceIn(-65.0, 65.0)
        } else {
            0.0
        }

        var extremeCaution = false
        val sentimentScore = if (sentiment != null) {
            val delta = sentiment.upPercentage - sentiment.downPercentage
            val isExtreme = sentiment.upPercentage >= 85.0 || sentiment.upPercentage <= 15.0
            extremeCaution = isExtreme
            val multiplier = if (isExtreme) 0.15 else 0.35
            (delta * multiplier).coerceIn(-35.0, 35.0)
        } else {
            0.0
        }

        // Keep momentum-only fallback capped at ±65 so lagged price changes don't double-count as full sentiment
        val totalScore = when {
            hasMomentum && sentiment != null -> momentumScore + sentimentScore
            hasMomentum -> momentumScore
            else -> (sentimentScore / 35.0) * 80.0
        }.roundToInt().coerceIn(-100, 100)

        return PillarDraft(
            type = ConfluencePillarType.SENTIMENT_MOMENTUM,
            isAvailable = true,
            score = totalScore,
            reason = ConfluencePillarReason.SentimentMomentumSummary(
                dominantChangePercent = dominantChange,
                dominantPeriodLabel = dominantLabel,
                bullishVotesPercent = sentiment?.upPercentage?.roundToInt()?.coerceIn(0, 100),
                extremeCaution = extremeCaution
            )
        )
    }

    private fun resolvePeriodPercentage(item: MarketPriceChange): Double? {
        item.rawPercentage?.takeIf { it.isFinite() }?.let { return it }
        val cleaned = item.formattedValue
            .replace("%", "")
            .replace("+", "")
            .replace(" ", "")
            .trim()
        if (cleaned.isEmpty()) return null
        val normalized = if (cleaned.contains(",") && !cleaned.contains(".")) {
            cleaned.replace(",", ".")
        } else {
            cleaned.replace(",", "")
        }
        return normalized.toDoubleOrNull()?.takeIf { it.isFinite() }
    }

    private fun computeAgreementPercent(
        activePillars: List<ConfluencePillarResult>,
        netScore: Int,
        hasConflict: Boolean
    ): Int {
        if (activePillars.isEmpty()) return 0
        if (activePillars.size == 1) {
            return if (abs(netScore) >= 20) 45 else 30
        }
        val netSign = netScore.sign
        if (netSign == 0) {
            val avgAbs = activePillars.sumOf { abs(it.score) } / activePillars.size.toDouble()
            return (90.0 - avgAbs).roundToInt().coerceIn(30, 75)
        }

        val alignedWeight = activePillars
            .filter { it.score.sign == netSign || abs(it.score) < 10 }
            .sumOf { it.effectiveWeightPercent }
        val opposingWeight = activePillars
            .filter { it.score.sign == -netSign && abs(it.score) >= 18 }
            .sumOf { it.effectiveWeightPercent }

        val rawAgreement = (alignedWeight - (opposingWeight * 0.45)).roundToInt().coerceIn(25, 96)
        return if (hasConflict) rawAgreement.coerceAtMost(45) else rawAgreement
    }

    private val SHORT_TERM_RSI_KNOTS: List<Pair<Double, Double>> = listOf(
        25.0 to 34.0,
        32.0 to 24.0,
        45.0 to 6.0,
        55.0 to 0.0,
        64.0 to 8.0,
        70.0 to 2.0,
        74.0 to -10.0,
        78.0 to -24.0,
        84.0 to -36.0
    )

    private val SWING_RSI_KNOTS: List<Pair<Double, Double>> = listOf(
        25.0 to 24.0,
        32.0 to 16.0,
        42.0 to -10.0,
        50.0 to 0.0,
        62.0 to 22.0,
        70.0 to 14.0,
        76.0 to 2.0,
        82.0 to -20.0
    )

    private fun interpolatePiecewiseLinear(
        x: Double,
        knots: List<Pair<Double, Double>>
    ): Double {
        if (knots.isEmpty()) return 0.0
        if (x <= knots.first().first) return knots.first().second
        if (x >= knots.last().first) return knots.last().second
        for (i in 0 until knots.lastIndex) {
            val (x0, y0) = knots[i]
            val (x1, y1) = knots[i + 1]
            if (x in x0..x1) {
                val span = x1 - x0
                if (span <= 0.0) return y0
                val t = (x - x0) / span
                return y0 + (y1 - y0) * t
            }
        }
        return knots.last().second
    }
}
