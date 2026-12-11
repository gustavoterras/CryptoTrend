package br.com.terras.app.coins.detail.domain

import br.com.terras.app.coins.detail.domain.model.CoinDetailPricePercentageVO
import br.com.terras.app.coins.detail.domain.model.CoinDetailSentimentVO
import br.com.terras.app.coins.detail.domain.model.CoinDetailVO
import br.com.terras.app.common.onchain.BlockchainNetwork
import br.com.terras.app.common.onchain.ExchangeFlowSummary
import br.com.terras.app.common.onchain.OrderBookWhaleWalls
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
    val pillars: List<ConfluencePillarResult>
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
    val coinDetail: CoinDetailVO?
)

/**
 * Pure JVM engine computing a multi-pillar Buy / Neutral / Sell confluence signal (-100..+100)
 * from chart indicators, live order book depth, on-chain exchange flows, and sentiment/momentum.
 *
 * Automatically redistributes weights when pillars are unavailable and caps to NEUTRAL when
 * active pillars show strong structural conflict or insufficient breadth (< 2 pillars).
 */
object TradingConfluenceCalculator {

    private const val STRONG_BUY_THRESHOLD = 55
    private const val BUY_THRESHOLD = 18
    private const val SELL_THRESHOLD = -18
    private const val STRONG_SELL_THRESHOLD = -55

    private const val CONFLICT_SINGLE_PILLAR_THRESHOLD = 35
    private const val CONFLICT_OPPOSING_WEIGHT_THRESHOLD = 30
    private const val CONFLICT_OPPOSING_PILLAR_THRESHOLD = 18

    private const val NEARBY_WALL_DISTANCE_PCT = 1.5
    private const val WALL_MEDIAN_MULTIPLE_THRESHOLD = 1.8

    fun calculate(input: TradingConfluenceInput): TradingConfluenceResult {
        val baseWeights = baseWeightsFor(input.horizon)

        val technicalDraft = evaluateTechnical(
            prices = input.chartPrices,
            volumes = input.chartVolumes,
            isChartLoading = input.isChartLoading,
            horizon = input.horizon
        )
        val orderBookDraft = evaluateOrderBook(
            walls = input.orderBookWalls,
            isLoading = input.isOrderBookLoading,
            isUnavailable = input.isOrderBookUnavailable
        )
        val whaleFlowDraft = evaluateWhaleFlow(
            flow = input.exchangeFlow,
            hasLoaded = input.hasLoadedWhaleData,
            isLoading = input.isWhaleLoading,
            supportedNetworks = input.supportedNetworks
        )
        val sentimentDraft = evaluateSentimentMomentum(
            coinDetail = input.coinDetail,
            horizon = input.horizon
        )

        val drafts = listOf(technicalDraft, orderBookDraft, whaleFlowDraft, sentimentDraft)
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
            (input.isChartLoading || input.isOrderBookLoading || input.isWhaleLoading)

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
                pillars = pillars
            )
        }

        val netScore = (activePillars.sumOf { it.score * it.effectiveWeightPercent } / 100.0)
            .roundToInt()
            .coerceIn(-100, 100)

        val hasStrongBull = activePillars.any { it.score >= CONFLICT_SINGLE_PILLAR_THRESHOLD }
        val hasStrongBear = activePillars.any { it.score <= -CONFLICT_SINGLE_PILLAR_THRESHOLD }
        val bullishWeight = activePillars
            .filter { it.score >= CONFLICT_OPPOSING_PILLAR_THRESHOLD }
            .sumOf { it.effectiveWeightPercent }
        val bearishWeight = activePillars
            .filter { it.score <= -CONFLICT_OPPOSING_PILLAR_THRESHOLD }
            .sumOf { it.effectiveWeightPercent }

        val hasConflict = activeCount >= 2 && (
            (hasStrongBull && hasStrongBear) ||
                (bullishWeight >= CONFLICT_OPPOSING_WEIGHT_THRESHOLD &&
                    bearishWeight >= CONFLICT_OPPOSING_WEIGHT_THRESHOLD)
            )

        val verdict = when {
            activeCount < 2 -> TradingVerdict.NEUTRAL
            hasConflict -> TradingVerdict.NEUTRAL
            netScore >= STRONG_BUY_THRESHOLD -> TradingVerdict.STRONG_BUY
            netScore >= BUY_THRESHOLD -> TradingVerdict.BUY
            netScore <= STRONG_SELL_THRESHOLD -> TradingVerdict.STRONG_SELL
            netScore <= SELL_THRESHOLD -> TradingVerdict.SELL
            else -> TradingVerdict.NEUTRAL
        }

        val agreementPercent = computeAgreementPercent(
            activePillars = activePillars,
            netScore = netScore,
            hasConflict = hasConflict
        )

        return TradingConfluenceResult(
            horizon = input.horizon,
            score = netScore,
            verdict = verdict,
            agreementPercent = agreementPercent,
            activePillarCount = activeCount,
            hasConflict = hasConflict,
            isPartialData = isPartialData,
            isLoadingInitial = isLoadingInitial,
            pillars = pillars
        )
    }

    private fun baseWeightsFor(horizon: TradingHorizon): Map<ConfluencePillarType, Int> =
        when (horizon) {
            TradingHorizon.SHORT_TERM -> mapOf(
                ConfluencePillarType.TECHNICAL to 35,
                ConfluencePillarType.ORDER_BOOK to 35,
                ConfluencePillarType.WHALE_FLOW to 15,
                ConfluencePillarType.SENTIMENT_MOMENTUM to 15
            )
            TradingHorizon.SWING -> mapOf(
                ConfluencePillarType.TECHNICAL to 35,
                ConfluencePillarType.ORDER_BOOK to 15,
                ConfluencePillarType.WHALE_FLOW to 30,
                ConfluencePillarType.SENTIMENT_MOMENTUM to 20
            )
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
        val available = drafts.filter { it.isAvailable }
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
        horizon: TradingHorizon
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

        val latestPrice = cleanPrices.last()
        val shortPeriod = 9
        val longPeriod = if (cleanPrices.size >= 21) 21 else cleanPrices.size

        val emaShort = ChartTechnicalIndicatorCalculator.calculateEma(cleanPrices, shortPeriod)
            .lastOrNull { it != null && it.isFinite() } ?: latestPrice
        val emaLong = ChartTechnicalIndicatorCalculator.calculateEma(cleanPrices, longPeriod)
            .lastOrNull { it != null && it.isFinite() } ?: latestPrice

        val emaBullish = emaShort >= emaLong
        val emaSpreadPct = if (emaLong > 0.0) ((emaShort - emaLong) / emaLong) * 100.0 else 0.0
        val emaCrossScore = if (emaBullish) 24.0 else -24.0
        val priceAboveShortScore = if (latestPrice >= emaShort) 14.0 else -14.0
        val spreadBoost = (emaSpreadPct * 4.0).coerceIn(-12.0, 12.0)
        val emaTotal = (emaCrossScore + priceAboveShortScore + spreadBoost).coerceIn(-50.0, 50.0)

        val rsiValue = ChartTechnicalIndicatorCalculator.calculateRsiSeries(cleanPrices, 14)
            .lastOrNull { it != null && it.isFinite() }
            ?: 50.0
        val rsiRounded = rsiValue.roundToInt().coerceIn(0, 100)

        val rsiComponent = when (horizon) {
            TradingHorizon.SHORT_TERM -> when {
                rsiValue <= 25.0 -> 38.0
                rsiValue < 32.0 -> 26.0
                rsiValue < 45.0 -> 10.0
                rsiValue <= 58.0 -> 0.0
                rsiValue <= 70.0 -> 8.0
                rsiValue < 78.0 -> -24.0
                else -> -36.0
            }
            TradingHorizon.SWING -> when {
                rsiValue <= 30.0 -> 22.0
                rsiValue < 45.0 -> -14.0
                rsiValue < 52.0 -> 0.0
                rsiValue <= 68.0 -> 24.0
                rsiValue <= 76.0 -> 6.0
                else -> -20.0
            }
        }

        val bollPeriod = if (cleanPrices.size >= 20) 20 else cleanPrices.size
        val boll = ChartTechnicalIndicatorCalculator.calculateBollinger(cleanPrices, bollPeriod, 2.0)
        val upper = boll.upper.lastOrNull { it != null && it.isFinite() }
        val lower = boll.lower.lastOrNull { it != null && it.isFinite() }
        var bollOverbought = false
        var bollOversold = false
        val bollComponent = if (upper != null && lower != null && upper > lower) {
            val pctB = ((latestPrice - lower) / (upper - lower)).coerceIn(-0.2, 1.2)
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

        val emaWeight = if (horizon == TradingHorizon.SWING) 1.05 else 0.80
        var combined = (emaTotal * emaWeight) + rsiComponent + bollComponent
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

        val baseImbalance = (walls.bidDominancePercent - 50) * 1.8
        val nearbySupport = walls.strongestBidWall?.let { w ->
            abs(w.distancePercentFromSpot) <= NEARBY_WALL_DISTANCE_PCT &&
                w.medianMultiple >= WALL_MEDIAN_MULTIPLE_THRESHOLD
        } ?: false
        val nearbyResistance = walls.strongestAskWall?.let { w ->
            abs(w.distancePercentFromSpot) <= NEARBY_WALL_DISTANCE_PCT &&
                w.medianMultiple >= WALL_MEDIAN_MULTIPLE_THRESHOLD
        } ?: false

        var wallBias = 0.0
        if (nearbySupport) wallBias += 16.0
        if (nearbyResistance) wallBias -= 16.0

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
            txCount >= 4 -> 1.0
            txCount >= 2 -> 0.85
            else -> 0.70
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
        coinDetail: CoinDetailVO?,
        horizon: TradingHorizon
    ): PillarDraft {
        if (coinDetail == null) {
            return PillarDraft(
                type = ConfluencePillarType.SENTIMENT_MOMENTUM,
                isAvailable = false,
                score = 0,
                reason = ConfluencePillarReason.SentimentUnavailable
            )
        }

        val allPeriods = coinDetail.priceChangePercentageList + coinDetail.extraPriceChangePercentageList
        val parsedPeriods = allPeriods.mapNotNull { item ->
            val value = resolvePeriodPercentage(item) ?: return@mapNotNull null
            item.priceChangeTime.uppercase() to value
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
        val sentiment: CoinDetailSentimentVO? = coinDetail.sentiment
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

        val totalScore = when {
            hasMomentum && sentiment != null -> momentumScore + sentimentScore
            hasMomentum -> (momentumScore / 65.0) * 100.0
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

    private fun resolvePeriodPercentage(item: CoinDetailPricePercentageVO): Double? {
        item.rawPercentage?.takeIf { it.isFinite() }?.let { return it }
        val cleaned = item.priceChangeValue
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
            val calmAgreement = (90.0 - avgAbs).roundToInt().coerceIn(30, 75)
            return if (hasConflict) minOf(calmAgreement, 45) else calmAgreement
        }

        val alignedWeight = activePillars
            .filter { it.score.sign == netSign || abs(it.score) < 10 }
            .sumOf { it.effectiveWeightPercent }
        val opposingWeight = activePillars
            .filter { it.score.sign == -netSign && abs(it.score) >= 18 }
            .sumOf { it.effectiveWeightPercent }

        val raw = (alignedWeight - (opposingWeight * 0.45)).roundToInt().coerceIn(25, 96)
        return if (hasConflict) minOf(raw, 49) else raw
    }
}
