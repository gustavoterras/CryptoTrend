package br.com.terras.app.coins.detail.domain

import br.com.terras.app.market.analysis.*
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class ConfluenceAiContextBuilderTest {

    @Test
    fun `returns null when confluence is still loading or has no active pillars`() {
        val loadingResult = TradingConfluenceResult(
            horizon = TradingHorizon.SHORT_TERM,
            score = 0,
            verdict = TradingVerdict.NEUTRAL,
            agreementPercent = 0,
            activePillarCount = 0,
            hasConflict = false,
            isPartialData = true,
            isLoadingInitial = true,
            pillars = emptyList()
        )
        assertNull(ConfluenceAiContextBuilder.buildSummary(loadingResult))
    }

    @Test
    fun `formats active pillars, conflict alert, smart alerts, setups, and recent trajectory`() {
        val setup = TradingEntrySetup(
            style = EntrySetupStyle.CONSERVATIVE_PULLBACK,
            direction = EntrySetupDirection.LONG,
            status = EntrySetupStatus.READY,
            entryLow = 99_500.0,
            entryHigh = 100_200.0,
            entryTriggerPrice = 99_800.0,
            entryDistancePct = -0.2,
            stopLossPrice = 97_800.0,
            stopDistancePct = 2.0,
            target1Price = 103_800.0,
            target1DistancePct = 4.0,
            target2Price = 106_000.0,
            target2DistancePct = 6.2,
            riskRewardRatio = 2.0,
            anchor = EntrySetupAnchor.ORDER_BOOK_WALL,
            requiresCvdConfirmation = true,
            isRecommended = true
        )
        val result = TradingConfluenceResult(
            horizon = TradingHorizon.SHORT_TERM,
            score = 62,
            rawScore = 66,
            verdict = TradingVerdict.STRONG_BUY,
            agreementPercent = 82,
            activePillarCount = 4,
            hasConflict = true,
            isPartialData = true,
            isLoadingInitial = false,
            pillars = listOf(
                ConfluencePillarResult(
                    type = ConfluencePillarType.TECHNICAL,
                    isAvailable = true,
                    score = 70,
                    baseWeightPercent = 30,
                    effectiveWeightPercent = 35,
                    reason = ConfluencePillarReason.TechnicalSignal(
                        emaBullish = true,
                        rsiValue = 61,
                        volumeConfirmed = true,
                        bollOverbought = false,
                        bollOversold = false
                    )
                ),
                ConfluencePillarResult(
                    type = ConfluencePillarType.ORDER_BOOK,
                    isAvailable = true,
                    score = 52,
                    baseWeightPercent = 25,
                    effectiveWeightPercent = 25,
                    reason = ConfluencePillarReason.OrderBookImbalance(
                        bidPercent = 68,
                        askPercent = 32,
                        hasNearbySupportWall = true,
                        hasNearbyResistanceWall = false
                    )
                ),
                ConfluencePillarResult(
                    type = ConfluencePillarType.EXECUTED_FLOW,
                    isAvailable = true,
                    score = 45,
                    baseWeightPercent = 20,
                    effectiveWeightPercent = 20,
                    reason = ConfluencePillarReason.ExecutedFlowSummary(
                        cvdDeltaUsd = 1_250_000.0,
                        whaleCvdUsd = 980_000.0,
                        retailCvdUsd = 270_000.0,
                        tradesPerMinute = 42,
                        hasSweep = true,
                        sweepIsBuy = true
                    )
                ),
                ConfluencePillarResult(
                    type = ConfluencePillarType.SENTIMENT_MOMENTUM,
                    isAvailable = true,
                    score = 30,
                    baseWeightPercent = 15,
                    effectiveWeightPercent = 20,
                    reason = ConfluencePillarReason.SentimentMomentumSummary(
                        dominantChangePercent = 4.8,
                        dominantPeriodLabel = "24h",
                        bullishVotesPercent = 76,
                        extremeCaution = false
                    )
                ),
                ConfluencePillarResult(
                    type = ConfluencePillarType.WHALE_FLOW,
                    isAvailable = false,
                    score = 0,
                    baseWeightPercent = 10,
                    effectiveWeightPercent = 0,
                    reason = ConfluencePillarReason.WhaleFlowUnavailable
                )
            ),
            entryPlan = TradingEntryPlan(
                spotPrice = 100_000.0,
                marketRegime = MarketRegime.TRENDING_UP,
                atrPercent = 2.35,
                vwapPrice = 99_400.0,
                smartAlerts = listOf(ConfluenceSmartAlert.BUY_ABSORPTION),
                setups = listOf(setup)
            )
        )
        val earlierResult = result.copy(score = 31, verdict = TradingVerdict.BUY)
        val timeline = listOf(
            ConfluenceTimelineEvent(id = "e2", timestampMillis = 2_000L, result = result),
            ConfluenceTimelineEvent(id = "e1", timestampMillis = 1_000L, result = earlierResult)
        )

        val summary = ConfluenceAiContextBuilder.buildSummary(
            result = result,
            timelineEvents = timeline,
            isPortuguese = true,
            priceLocale = Locale.US
        )

        assertNotNull(summary)
        val text = summary!!
        assertTrue(text.contains("Verdict=STRONG_BUY (Compra Forte)"))
        assertTrue(text.contains("Score=+62/100 (raw=+66)"))
        assertTrue(text.contains("Agreement=82%"))
        assertTrue(text.contains("CONFLICT_ALERT=true"))
        assertTrue(text.contains("TECHNICAL (score=+70, weight=35%)"))
        assertTrue(text.contains("ORDER_BOOK (score=+52, weight=25%)"))
        assertTrue(text.contains("EXECUTED_FLOW (score=+45, weight=20%)"))
        assertTrue(text.contains("UnavailablePillars=WHALE_FLOW"))
        assertTrue(text.contains("Regime=TRENDING_UP"))
        assertTrue(text.contains("BUY_ABSORPTION"))
        assertTrue(text.contains("LONG CONSERVATIVE_PULLBACK (READY"))
        assertTrue(text.contains("RecentSignalTrajectory=BUY(+31) -> STRONG_BUY(+62)"))
    }
}
