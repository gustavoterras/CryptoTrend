package br.com.terras.app.coins.detail.domain

import br.com.terras.app.coins.detail.domain.model.CoinDetailPricePercentageVO
import br.com.terras.app.coins.detail.domain.model.CoinDetailSentimentVO
import br.com.terras.app.coins.detail.network.LiveTradeFlowSnapshot
import br.com.terras.app.common.onchain.BlockchainNetwork
import br.com.terras.app.common.onchain.ExchangeFlowSummary
import br.com.terras.app.common.onchain.OrderBookWhaleWalls
import java.util.UUID
import kotlin.math.abs

data class ConfluenceSessionSnapshot(
    val currentResult: TradingConfluenceResult,
    val timelineEvents: List<ConfluenceTimelineEvent>,
    val scoreHistory: List<ConfluenceScorePoint> = emptyList()
)

/**
 * Stateful per-coin session tracker that stabilizes live confluence readings by:
 * 1. Applying real-time half-life EMA inertia strictly once per distinct pillar-data update
 *    (ignoring pure spot-price ticker ticks).
 * 2. Applying hysteresis bands on verdict thresholds to prevent edge flickering.
 * 3. Debouncing transient pillar conflicts and requiring sustained confirmation time before
 *    flipping the confirmed directional bias.
 * 4. Recording score history points on meaningful changes and storing non-neutral events
 *    into a bounded timeline.
 */
class ConfluenceTimelineTracker(
    private val maxEvents: Int = DEFAULT_MAX_EVENTS,
    private val maxScorePoints: Int = DEFAULT_MAX_SCORE_POINTS,
    private val minScoreDeltaForEvent: Int = DEFAULT_MIN_SCORE_DELTA,
    private val verdictConfirmMillis: Long = DEFAULT_VERDICT_CONFIRM_MILLIS,
    private val intensityConfirmMillis: Long = DEFAULT_INTENSITY_CONFIRM_MILLIS,
    private val conflictConfirmMillis: Long = DEFAULT_CONFLICT_CONFIRM_MILLIS,
    private val idGenerator: () -> String = { UUID.randomUUID().toString() }
) {
    private data class PillarInputsKey(
        val horizon: TradingHorizon,
        val chartPrices: List<Double>,
        val chartVolumes: List<Double>,
        val chartHighs: List<Double?>,
        val chartLows: List<Double?>,
        val chartTimestamps: List<Long>,
        val isChartLoading: Boolean,
        val orderBookWalls: OrderBookWhaleWalls?,
        val isOrderBookLoading: Boolean,
        val isOrderBookUnavailable: Boolean,
        val tradeFlow: LiveTradeFlowSnapshot,
        val exchangeFlow: ExchangeFlowSummary,
        val hasLoadedWhaleData: Boolean,
        val isWhaleLoading: Boolean,
        val supportedNetworks: List<BlockchainNetwork>,
        val primaryChanges: List<CoinDetailPricePercentageVO>,
        val extraChanges: List<CoinDetailPricePercentageVO>,
        val sentiment: CoinDetailSentimentVO?
    )

    private data class DisplayInputsKey(
        val spotPrice: Double
    )

    private var lastInputsKey: PillarInputsKey? = null
    private var lastDisplayKey: DisplayInputsKey? = null
    private var lastSnapshot: ConfluenceSessionSnapshot? = null
    private var momentumScore: Double? = null
    private var lastMomentumTimestampMillis: Long? = null
    private var lastActivePillarCount: Int = 0
    private var lastHorizon: TradingHorizon? = null
    private var confirmedVerdict: TradingVerdict? = null
    private var pendingVerdict: TradingVerdict? = null
    private var pendingVerdictSinceMillis: Long? = null
    private var conflictStartMillis: Long? = null
    private var recordedEvents: List<ConfluenceTimelineEvent> = emptyList()
    private var recordedScores: List<ConfluenceScorePoint> = emptyList()

    fun process(
        input: TradingConfluenceInput,
        nowMillis: Long = System.currentTimeMillis()
    ): ConfluenceSessionSnapshot {
        val inputsKey = PillarInputsKey(
            horizon = input.horizon,
            chartPrices = input.chartPrices,
            chartVolumes = input.chartVolumes,
            chartHighs = input.chartHighs,
            chartLows = input.chartLows,
            chartTimestamps = input.chartTimestamps,
            isChartLoading = input.isChartLoading,
            orderBookWalls = input.orderBookWalls,
            isOrderBookLoading = input.isOrderBookLoading,
            isOrderBookUnavailable = input.isOrderBookUnavailable,
            tradeFlow = input.tradeFlow,
            exchangeFlow = input.exchangeFlow,
            hasLoadedWhaleData = input.hasLoadedWhaleData,
            isWhaleLoading = input.isWhaleLoading,
            supportedNetworks = input.supportedNetworks,
            primaryChanges = input.coinDetail?.priceChangePercentageList.orEmpty(),
            extraChanges = input.coinDetail?.extraPriceChangePercentageList.orEmpty(),
            sentiment = input.coinDetail?.sentiment
        )
        val displayKey = DisplayInputsKey(
            spotPrice = input.spotPrice
        )

        val cached = lastSnapshot
        if (cached != null && inputsKey == lastInputsKey) {
            if (displayKey == lastDisplayKey) {
                return cached
            }
            val refreshedResult = TradingConfluenceCalculator.calculate(
                input.copy(
                    previousScore = cached.currentResult.smoothedScoreExact,
                    elapsedMillis = 0L,
                    previousVerdict = cached.currentResult.verdict,
                    forcedVerdict = cached.currentResult.verdict
                )
            ).copy(
                score = cached.currentResult.score,
                smoothedScoreExact = cached.currentResult.smoothedScoreExact,
                agreementPercent = cached.currentResult.agreementPercent,
                hasConflict = cached.currentResult.hasConflict
            )
            val refreshedSnapshot = cached.copy(currentResult = refreshedResult)
            lastDisplayKey = displayKey
            lastSnapshot = refreshedSnapshot
            return refreshedSnapshot
        }

        // Reset stabilization state if horizon switched so scores/verdicts from different horizons don't mix.
        if (lastHorizon != null && lastHorizon != input.horizon) {
            resetStabilizationState()
        }

        // Count newly available pillars by doing a lightweight stateless pass when already hydrated
        // so arriving pillars (e.g., live trade flow or whale data) are not artificially lagged by EMA.
        val isNewPillarArriving = if (lastActivePillarCount >= 2) {
            val probe = TradingConfluenceCalculator.calculate(input)
            probe.activePillarCount > lastActivePillarCount
        } else {
            false
        }

        // Only carry momentum & hysteresis from a hydrated state (>= 2 active pillars) so initial
        // loading/zero or single-pillar reads never drag down the first valid signal.
        val previousScoreForCalc = if (lastActivePillarCount >= 2 && !isNewPillarArriving) momentumScore else null
        val elapsedForCalc = if (previousScoreForCalc != null && lastMomentumTimestampMillis != null) {
            (nowMillis - lastMomentumTimestampMillis!!).coerceAtLeast(0L)
        } else {
            null
        }
        val previousVerdictForCalc = if (lastActivePillarCount >= 2) confirmedVerdict else null

        var candidateResult = TradingConfluenceCalculator.calculate(
            input.copy(
                previousScore = previousScoreForCalc,
                elapsedMillis = elapsedForCalc,
                previousVerdict = previousVerdictForCalc
            )
        )

        // Debounce transient pillar conflict spikes when an active directional bias is already confirmed.
        val hasDirectionalConfirmed = confirmedVerdict != null && confirmedVerdict != TradingVerdict.NEUTRAL
        var suppressTransientConflict = false
        if (!candidateResult.isLoadingInitial && candidateResult.activePillarCount >= 2 && candidateResult.rawHasConflict) {
            val started = conflictStartMillis ?: nowMillis.also { conflictStartMillis = it }
            val conflictDuration = (nowMillis - started).coerceAtLeast(0L)
            if (hasDirectionalConfirmed && conflictDuration < conflictConfirmMillis) {
                suppressTransientConflict = true
                candidateResult = TradingConfluenceCalculator.calculate(
                    input.copy(
                        previousScore = previousScoreForCalc,
                        elapsedMillis = elapsedForCalc,
                        previousVerdict = previousVerdictForCalc,
                        suppressConflictOverride = true
                    )
                )
            }
        } else {
            conflictStartMillis = null
        }

        val finalResult = if (!candidateResult.isLoadingInitial && candidateResult.activePillarCount >= 2) {
            momentumScore = candidateResult.smoothedScoreExact
            lastMomentumTimestampMillis = nowMillis
            lastActivePillarCount = candidateResult.activePillarCount

            val activeConfirmed = confirmedVerdict
            val candidateVerdict = candidateResult.verdict

            when {
                activeConfirmed == null -> {
                    // Hydrate immediately on the first valid reading with >= 2 pillars.
                    confirmedVerdict = candidateVerdict
                    clearPendingVerdict()
                    candidateResult
                }
                candidateResult.hasConflict -> {
                    // Conflict has persisted across conflictConfirmMillis (or no directional bias existed).
                    confirmedVerdict = TradingVerdict.NEUTRAL
                    clearPendingVerdict()
                    candidateResult
                }
                candidateVerdict == activeConfirmed -> {
                    clearPendingVerdict()
                    candidateResult
                }
                else -> {
                    val requiredHoldMillis = if (isSameDirectionalSide(activeConfirmed, candidateVerdict)) {
                        intensityConfirmMillis
                    } else {
                        verdictConfirmMillis
                    }
                    val currentPending = pendingVerdict
                    if (currentPending == null ||
                        (currentPending != candidateVerdict && !isSameDirectionalSide(currentPending, candidateVerdict))
                    ) {
                        pendingVerdict = candidateVerdict
                        pendingVerdictSinceMillis = nowMillis
                    } else {
                        pendingVerdict = candidateVerdict
                    }

                    val elapsedPending = (nowMillis - (pendingVerdictSinceMillis ?: nowMillis)).coerceAtLeast(0L)
                    if (elapsedPending >= requiredHoldMillis) {
                        confirmedVerdict = candidateVerdict
                        clearPendingVerdict()
                        candidateResult
                    } else {
                        // Hold confirmed verdict and matching setups until the new bias sustains confirmation.
                        TradingConfluenceCalculator.calculate(
                            input.copy(
                                previousScore = previousScoreForCalc,
                                elapsedMillis = elapsedForCalc,
                                previousVerdict = previousVerdictForCalc,
                                suppressConflictOverride = suppressTransientConflict,
                                forcedVerdict = activeConfirmed
                            )
                        )
                    }
                }
            }
        } else {
            resetStabilizationState()
            lastActivePillarCount = candidateResult.activePillarCount
            candidateResult
        }

        val didRecordEvent = shouldRecordEvent(finalResult)
        if (didRecordEvent) {
            val newEvent = ConfluenceTimelineEvent(
                id = idGenerator(),
                timestampMillis = nowMillis,
                result = finalResult
            )
            recordedEvents = (listOf(newEvent) + recordedEvents)
                .filter { it.verdict != TradingVerdict.NEUTRAL }
                .take(maxEvents)
        }

        if (!finalResult.isLoadingInitial && finalResult.activePillarCount > 0) {
            val lastPoint = recordedScores.lastOrNull()
            val shouldPlotPoint = lastPoint == null ||
                didRecordEvent ||
                lastPoint.score != finalResult.score ||
                lastPoint.verdict != finalResult.verdict

            if (shouldPlotPoint) {
                val point = ConfluenceScorePoint(
                    timestampMillis = nowMillis,
                    score = finalResult.score,
                    verdict = finalResult.verdict,
                    isKeyEvent = didRecordEvent
                )
                recordedScores = (recordedScores + point).takeLast(maxScorePoints)
            }
        }

        val snapshot = ConfluenceSessionSnapshot(
            currentResult = finalResult,
            timelineEvents = recordedEvents,
            scoreHistory = recordedScores
        )
        lastInputsKey = inputsKey
        lastDisplayKey = displayKey
        lastHorizon = input.horizon
        lastSnapshot = snapshot
        return snapshot
    }

    private fun resetStabilizationState() {
        momentumScore = null
        lastMomentumTimestampMillis = null
        lastActivePillarCount = 0
        lastDisplayKey = null
        confirmedVerdict = null
        clearPendingVerdict()
        conflictStartMillis = null
    }

    private fun clearPendingVerdict() {
        pendingVerdict = null
        pendingVerdictSinceMillis = null
    }

    private fun isSameDirectionalSide(a: TradingVerdict, b: TradingVerdict): Boolean {
        val aBull = a == TradingVerdict.BUY || a == TradingVerdict.STRONG_BUY
        val bBull = b == TradingVerdict.BUY || b == TradingVerdict.STRONG_BUY
        val aBear = a == TradingVerdict.SELL || a == TradingVerdict.STRONG_SELL
        val bBear = b == TradingVerdict.SELL || b == TradingVerdict.STRONG_SELL
        return (aBull && bBull) || (aBear && bBear)
    }

    private fun shouldRecordEvent(result: TradingConfluenceResult): Boolean {
        if (result.isLoadingInitial) return false
        if (result.activePillarCount < 2) return false
        if (result.verdict == TradingVerdict.NEUTRAL) return false

        val last = recordedEvents.firstOrNull() ?: return true
        if (last.verdict != result.verdict) return true
        if (last.entryPlan.marketRegime != result.entryPlan.marketRegime) return true
        if (last.entryPlan.smartAlerts.toSet() != result.entryPlan.smartAlerts.toSet()) return true
        if (abs(last.score - result.score) >= minScoreDeltaForEvent) return true
        return false
    }

    companion object {
        const val DEFAULT_MAX_EVENTS = 15
        const val DEFAULT_MAX_SCORE_POINTS = 48
        const val DEFAULT_MIN_SCORE_DELTA = 10
        const val DEFAULT_VERDICT_CONFIRM_MILLIS = 15_000L
        const val DEFAULT_INTENSITY_CONFIRM_MILLIS = 6_000L
        const val DEFAULT_CONFLICT_CONFIRM_MILLIS = 12_000L
    }
}
