package br.com.terras.app.coins.detail.domain

import br.com.terras.app.coins.detail.domain.model.CoinDetailPricePercentageVO
import br.com.terras.app.coins.detail.domain.model.CoinDetailSentimentVO
import br.com.terras.app.coins.detail.domain.model.CoinDetailVO
import br.com.terras.app.market.analysis.*
import br.com.terras.app.market.network.LiveTradeFlowSnapshot
import br.com.terras.app.common.onchain.BlockchainNetwork
import br.com.terras.app.common.onchain.ExchangeFlowSummary
import br.com.terras.app.common.onchain.OrderBookWallSide
import br.com.terras.app.common.onchain.OrderBookWhaleWall
import br.com.terras.app.common.onchain.OrderBookWhaleWalls
import br.com.terras.app.common.onchain.WhaleSentiment
import br.com.terras.app.dsm.ui.component.TrendColor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfluenceTimelineTrackerTest {

    private fun risingPrices(count: Int = 32, start: Double = 100.0, step: Double = 0.8): List<Double> =
        List(count) { idx -> start + idx * step }

    private fun fallingPrices(count: Int = 32, start: Double = 160.0, step: Double = 1.0): List<Double> =
        List(count) { idx -> start - idx * step }

    private fun volumes(count: Int = 32): List<Double> =
        List(count) { idx -> if (idx == count - 1) 4000.0 else 1000.0 }

    private fun orderBook(bidDominance: Int, withSupport: Boolean = false, withResistance: Boolean = false): OrderBookWhaleWalls {
        val bidWall = if (withSupport) {
            OrderBookWhaleWall(
                side = OrderBookWallSide.BID,
                price = 124.0,
                priceFormatted = "$124",
                size = 100.0,
                sizeFormatted = "100",
                notionalUsd = 400_000.0,
                distancePercentFromSpot = -0.8,
                medianMultiple = 2.5
            )
        } else null
        val askWall = if (withResistance) {
            OrderBookWhaleWall(
                side = OrderBookWallSide.ASK,
                price = 127.0,
                priceFormatted = "$127",
                size = 100.0,
                sizeFormatted = "100",
                notionalUsd = 400_000.0,
                distancePercentFromSpot = 0.8,
                medianMultiple = 2.5
            )
        } else null
        return OrderBookWhaleWalls(
            pairSymbol = "BTC-USD",
            bidWalls = listOfNotNull(bidWall),
            askWalls = listOfNotNull(askWall),
            totalBidDepthUsd = bidDominance * 10_000.0,
            totalAskDepthUsd = (100 - bidDominance) * 10_000.0,
            bidDominancePercent = bidDominance,
            askDominancePercent = 100 - bidDominance,
            spotPriceUsd = 125.0,
            isLive = true,
            strongestBidWall = bidWall,
            strongestAskWall = askWall
        )
    }

    private fun coinDetail(change1d: Double, upVotes: Double): CoinDetailVO = CoinDetailVO(
        symbol = "BTC",
        name = "Bitcoin",
        image = "",
        marketCapRank = "1",
        price = "$125",
        priceChangePercentageList = listOf(
            CoinDetailPricePercentageVO("1D", "$change1d%", TrendColor.UP, rawPercentage = change1d),
            CoinDetailPricePercentageVO("7D", "${change1d * 2}%", TrendColor.UP, rawPercentage = change1d * 2)
        ),
        marketDataList = emptyList(),
        trendColor = TrendColor.UP,
        rawPrice = 125.0,
        sentiment = CoinDetailSentimentVO(
            upPercentage = upVotes,
            downPercentage = 100.0 - upVotes,
            upLabel = "$upVotes%",
            downLabel = "${100.0 - upVotes}%"
        )
    )

    private fun bullishInput(bidDominance: Int = 78): TradingConfluenceInput = TradingConfluenceInput(
        horizon = TradingHorizon.SHORT_TERM,
        chartPrices = risingPrices(),
        chartVolumes = volumes(),
        isChartLoading = false,
        orderBookWalls = orderBook(bidDominance = bidDominance, withSupport = true),
        isOrderBookLoading = false,
        isOrderBookUnavailable = false,
        exchangeFlow = ExchangeFlowSummary(
            inflowUsd = 1_000_000.0,
            outflowUsd = 6_000_000.0,
            netFlowUsd = 5_000_000.0,
            whaleToWhaleUsd = 0.0,
            inflowCount = 1,
            outflowCount = 4,
            whaleToWhaleCount = 0,
            sentiment = WhaleSentiment.ACCUMULATION
        ),
        hasLoadedWhaleData = true,
        isWhaleLoading = false,
        supportedNetworks = listOf(BlockchainNetwork.BITCOIN),
        coinDetail = coinDetail(change1d = 5.0, upVotes = 74.0),
        spotPrice = 125.0
    )

    private fun bearishInput(bidDominance: Int = 22): TradingConfluenceInput = TradingConfluenceInput(
        horizon = TradingHorizon.SHORT_TERM,
        chartPrices = fallingPrices(),
        chartVolumes = volumes(),
        isChartLoading = false,
        orderBookWalls = orderBook(bidDominance = bidDominance, withResistance = true),
        isOrderBookLoading = false,
        isOrderBookUnavailable = false,
        exchangeFlow = ExchangeFlowSummary(
            inflowUsd = 7_000_000.0,
            outflowUsd = 1_000_000.0,
            netFlowUsd = -6_000_000.0,
            whaleToWhaleUsd = 0.0,
            inflowCount = 4,
            outflowCount = 1,
            whaleToWhaleCount = 0,
            sentiment = WhaleSentiment.DISTRIBUTION
        ),
        hasLoadedWhaleData = true,
        isWhaleLoading = false,
        supportedNetworks = listOf(BlockchainNetwork.BITCOIN),
        coinDetail = coinDetail(change1d = -6.0, upVotes = 25.0),
        spotPrice = 125.0
    )

    @Test
    fun loadingInitialFrame_doesNotSeedZeroMomentumIntoFirstRealReading() {
        val tracker = ConfluenceTimelineTracker()
        val loadingInput = TradingConfluenceInput(
            horizon = TradingHorizon.SHORT_TERM,
            chartPrices = emptyList(),
            chartVolumes = emptyList(),
            isChartLoading = true,
            orderBookWalls = null,
            isOrderBookLoading = true,
            isOrderBookUnavailable = false,
            exchangeFlow = ExchangeFlowSummary.EMPTY,
            hasLoadedWhaleData = false,
            isWhaleLoading = true,
            supportedNetworks = emptyList(),
            coinDetail = null
        )

        val loadingSnapshot = tracker.process(loadingInput, nowMillis = 1_000L)
        assertTrue(loadingSnapshot.currentResult.isLoadingInitial)
        assertTrue(loadingSnapshot.timelineEvents.isEmpty())

        val firstReal = tracker.process(bullishInput(), nowMillis = 2_000L)
        val unsmoothedDirect = TradingConfluenceCalculator.calculate(bullishInput())
        assertEquals(unsmoothedDirect.score, firstReal.currentResult.score)
        assertEquals(1, firstReal.timelineEvents.size)
        assertEquals(firstReal.currentResult.agreementPercent, firstReal.timelineEvents.first().result.agreementPercent)
    }

    @Test
    fun identicalRepeatedInput_isDeduplicatedWithoutRunawayDecayOrDuplicateEvents() {
        val tracker = ConfluenceTimelineTracker()
        val first = tracker.process(bullishInput(), nowMillis = 1_000L)
        val shiftedOnce = tracker.process(bearishInput(bidDominance = 22), nowMillis = 2_000L)
        val repeatedSameInput = tracker.process(bearishInput(bidDominance = 22), nowMillis = 3_000L)

        assertEquals(shiftedOnce.currentResult.score, repeatedSameInput.currentResult.score)
        assertEquals(shiftedOnce.timelineEvents.size, repeatedSameInput.timelineEvents.size)
        // First bearish tick from strong bullish must be smoothed rather than snapping all the way to rawScore
        assertTrue(
            "Expected smoothed score (${shiftedOnce.currentResult.score}) to retain inertia above raw bearish score (${shiftedOnce.currentResult.rawScore})",
            shiftedOnce.currentResult.score > shiftedOnce.currentResult.rawScore
        )
        assertTrue(shiftedOnce.currentResult.score < first.currentResult.score)
    }

    @Test
    fun briefBearishNoise_doesNotFlipConfirmedBuyPrematurely() {
        val tracker = ConfluenceTimelineTracker()
        val initialBull = tracker.process(bullishInput(), nowMillis = 1_000L)
        assertTrue(initialBull.currentResult.verdict == TradingVerdict.BUY || initialBull.currentResult.verdict == TradingVerdict.STRONG_BUY)

        var latest = initialBull
        // 6 rapid 1-second bearish ticks (6s total << 30s half-life + 15s confirmation)
        listOf(24, 23, 22, 21, 20, 19).forEachIndexed { idx, bidDom ->
            latest = tracker.process(bearishInput(bidDominance = bidDom), nowMillis = 2_000L + idx * 1_000L)
        }

        // Score drifts downward smoothly, but bias stays protected from short-term whipsaw
        assertTrue(latest.currentResult.score < initialBull.currentResult.score)
        assertTrue(
            "Expected brief 6s bearish burst to keep confirmed BUY/STRONG_BUY bias, got ${latest.currentResult.verdict}",
            latest.currentResult.verdict == TradingVerdict.BUY || latest.currentResult.verdict == TradingVerdict.STRONG_BUY
        )
    }

    @Test
    fun sustainedBearishReadings_accumulateSmoothlyAndConfirmSellVerdict() {
        val tracker = ConfluenceTimelineTracker()
        val initialBull = tracker.process(bullishInput(), nowMillis = 1_000L)
        assertTrue(initialBull.currentResult.verdict == TradingVerdict.BUY || initialBull.currentResult.verdict == TradingVerdict.STRONG_BUY)

        var latest = initialBull
        val scores = mutableListOf(initialBull.currentResult.score)
        // Sustained bearish pressure over ~100 seconds (every 10 seconds)
        listOf(24, 23, 22, 21, 20, 19, 18, 17, 16, 15).forEachIndexed { idx, bidDom ->
            latest = tracker.process(bearishInput(bidDominance = bidDom), nowMillis = 11_000L + idx * 10_000L)
            scores += latest.currentResult.score
        }

        // Scores should monotonically decrease toward bearish territory
        for (i in 1 until scores.size) {
            assertTrue("Expected descending score progression: $scores", scores[i] <= scores[i - 1])
        }
        assertTrue(
            "Expected final verdict to confirm SELL or STRONG_SELL after sustained bearish pressure, got ${latest.currentResult.verdict} (score=${latest.currentResult.score})",
            latest.currentResult.verdict == TradingVerdict.SELL || latest.currentResult.verdict == TradingVerdict.STRONG_SELL
        )
    }

    @Test
    fun transientConflictIsDebounced_whilePersistentConflictConfirmsNeutralWithoutTimelineEntry() {
        val tracker = ConfluenceTimelineTracker()
        val neutralInput = TradingConfluenceInput(
            horizon = TradingHorizon.SHORT_TERM,
            chartPrices = List(32) { 125.0 },
            chartVolumes = volumes(),
            isChartLoading = false,
            orderBookWalls = orderBook(bidDominance = 50),
            isOrderBookLoading = false,
            isOrderBookUnavailable = false,
            exchangeFlow = ExchangeFlowSummary.EMPTY,
            hasLoadedWhaleData = false,
            isWhaleLoading = false,
            supportedNetworks = emptyList(),
            coinDetail = coinDetail(change1d = 0.0, upVotes = 50.0),
            spotPrice = 125.0
        )

        val neutralSnap = tracker.process(neutralInput, nowMillis = 1_000L)
        assertEquals(TradingVerdict.NEUTRAL, neutralSnap.currentResult.verdict)
        assertTrue(neutralSnap.timelineEvents.isEmpty())

        // Establish confirmed bullish verdict on a fresh tracker
        val bullTracker = ConfluenceTimelineTracker()
        val bullSnap = bullTracker.process(bullishInput(), nowMillis = 2_000L)
        assertTrue(bullSnap.timelineEvents.isNotEmpty())
        val initialVerdict = bullSnap.currentResult.verdict
        assertTrue(initialVerdict == TradingVerdict.BUY || initialVerdict == TradingVerdict.STRONG_BUY)

        fun conflictInput(bidDom: Int) = bullishInput(bidDominance = bidDom).copy(
            exchangeFlow = ExchangeFlowSummary(
                inflowUsd = 9_000_000.0,
                outflowUsd = 500_000.0,
                netFlowUsd = -8_500_000.0,
                whaleToWhaleUsd = 0.0,
                inflowCount = 5,
                outflowCount = 1,
                whaleToWhaleCount = 0,
                sentiment = WhaleSentiment.DISTRIBUTION
            )
        )

        // Short conflict spike (3s < 12s debounce) must NOT slam confirmed BUY into NEUTRAL
        val briefConflict1 = bullTracker.process(conflictInput(bidDom = 79), nowMillis = 5_000L)
        assertEquals(initialVerdict, briefConflict1.currentResult.verdict)

        // Conflict sustained past 12s debounce (5_000L -> 18_000L = 13s) confirms NEUTRAL
        val persistedConflict = bullTracker.process(conflictInput(bidDom = 77), nowMillis = 18_000L)
        assertEquals(TradingVerdict.NEUTRAL, persistedConflict.currentResult.verdict)
        assertTrue(persistedConflict.currentResult.hasConflict)
        assertTrue(persistedConflict.timelineEvents.none { it.verdict == TradingVerdict.NEUTRAL })
    }

    @Test
    fun hysteresisPreventsEdgeFlickerBetweenBuyAndNeutral() {
        // Score ~+16 is inside the hysteresis deadband (+12..+21):
        // coming from BUY -> stays BUY; coming from NEUTRAL -> stays NEUTRAL
        val mildBullInput = TradingConfluenceInput(
            horizon = TradingHorizon.SHORT_TERM,
            chartPrices = List(32) { 125.0 },
            chartVolumes = volumes(),
            isChartLoading = false,
            orderBookWalls = orderBook(bidDominance = 66),
            isOrderBookLoading = false,
            isOrderBookUnavailable = false,
            exchangeFlow = ExchangeFlowSummary.EMPTY,
            hasLoadedWhaleData = false,
            isWhaleLoading = false,
            supportedNetworks = emptyList(),
            coinDetail = coinDetail(change1d = 1.5, upVotes = 56.0),
            spotPrice = 125.0
        )

        val fromBuy = TradingConfluenceCalculator.calculate(
            mildBullInput.copy(previousScore = 16.0, elapsedMillis = 500L, previousVerdict = TradingVerdict.BUY)
        )
        val fromNeutral = TradingConfluenceCalculator.calculate(
            mildBullInput.copy(previousScore = 16.0, elapsedMillis = 500L, previousVerdict = TradingVerdict.NEUTRAL)
        )

        assertTrue("Expected score in hysteresis band +12..+21, got ${fromBuy.score}", fromBuy.score in 12..21)
        assertEquals(TradingVerdict.BUY, fromBuy.verdict)
        assertEquals(TradingVerdict.NEUTRAL, fromNeutral.verdict)
    }

    @Test
    fun smartAlertChange_recordsNewEventEvenWhenVerdictStaysSame() {
        var seq = 0
        val tracker = ConfluenceTimelineTracker(idGenerator = { "ev-${++seq}" })

        val baseBull = bullishInput(bidDominance = 78)
        val snap1 = tracker.process(baseBull, nowMillis = 1_000L)
        assertEquals(1, snap1.timelineEvents.size)

        // Add buy absorption flow (whales buying vs retail selling near support wall)
        val withAbsorption = baseBull.copy(
            tradeFlow = LiveTradeFlowSnapshot(
                isConnected = true,
                buyVolumeUsd = 260_000.0,
                sellVolumeUsd = 160_000.0,
                cvdUsd = 100_000.0,
                buyPressureRatio = 0.62f,
                whaleBuyVolumeUsd = 220_000.0,
                whaleSellVolumeUsd = 20_000.0,
                whaleCvdUsd = 200_000.0,
                retailCvdUsd = -100_000.0,
                tradesPerMinute = 20,
                totalTradesInWindow = 80
            )
        )
        val snap2 = tracker.process(withAbsorption, nowMillis = 2_000L)
        assertTrue(ConfluenceSmartAlert.BUY_ABSORPTION in snap2.currentResult.entryPlan.smartAlerts)
        assertEquals(2, snap2.timelineEvents.size)
        assertEquals("ev-2", snap2.timelineEvents.first().id)
        assertNotEquals(snap2.timelineEvents[0].entryPlan.smartAlerts, snap2.timelineEvents[1].entryPlan.smartAlerts)
    }

    @Test
    fun scoreHistory_tracksChronologicalProgressionAndCapsAtMaxPoints() {
        val tracker = ConfluenceTimelineTracker(maxScorePoints = 4)

        val s1 = tracker.process(bullishInput(bidDominance = 80), nowMillis = 1_000L)
        val s2 = tracker.process(bearishInput(bidDominance = 25), nowMillis = 11_000L)
        val s3 = tracker.process(bearishInput(bidDominance = 23), nowMillis = 21_000L)
        val s4 = tracker.process(bearishInput(bidDominance = 21), nowMillis = 31_000L)
        val s5 = tracker.process(bearishInput(bidDominance = 19), nowMillis = 41_000L)

        assertEquals(1, s1.scoreHistory.size)
        assertEquals(4, s5.scoreHistory.size)
        // Chronological order: oldest retained (11_000L) -> newest (41_000L)
        assertEquals(listOf(11_000L, 21_000L, 31_000L, 41_000L), s5.scoreHistory.map { it.timestampMillis })
        assertEquals(s2.currentResult.score, s5.scoreHistory[0].score)
        assertEquals(s3.currentResult.score, s5.scoreHistory[1].score)
        assertEquals(s4.currentResult.score, s5.scoreHistory[2].score)
        assertEquals(s5.currentResult.score, s5.scoreHistory[3].score)
    }

    @Test
    fun pureSpotPriceTick_doesNotAdvanceChartOrDecayMomentum() {
        val tracker = ConfluenceTimelineTracker()
        val initial = tracker.process(bullishInput(bidDominance = 78).copy(spotPrice = 125.0), nowMillis = 1_000L)
        val afterPriceTick1 = tracker.process(bullishInput(bidDominance = 78).copy(spotPrice = 125.05), nowMillis = 2_000L)
        val afterPriceTick2 = tracker.process(bullishInput(bidDominance = 78).copy(spotPrice = 125.10), nowMillis = 3_000L)

        assertEquals(1, initial.scoreHistory.size)
        assertEquals(1, afterPriceTick1.scoreHistory.size)
        assertEquals(1, afterPriceTick2.scoreHistory.size)
        assertEquals(initial.currentResult.score, afterPriceTick2.currentResult.score)
    }

    @Test
    fun pillarRefreshWithUnchangedScoreAndVerdict_doesNotAppendFlatDuplicatePoints() {
        val tracker = ConfluenceTimelineTracker()
        val s1 = tracker.process(bullishInput(bidDominance = 78), nowMillis = 1_000L)
        // Minor order-book notional tweak that keeps exact same bidDominance, score, verdict, alerts & regime
        val tweakedWalls = s1.currentResult.let {
            orderBook(bidDominance = 78, withSupport = true).copy(totalBidDepthUsd = 780_005.0)
        }
        val s2 = tracker.process(
            bullishInput(bidDominance = 78).copy(orderBookWalls = tweakedWalls),
            nowMillis = 4_000L
        )

        assertEquals(s1.currentResult.score, s2.currentResult.score)
        assertEquals(1, s2.scoreHistory.size)
        assertTrue(s2.scoreHistory.first().isKeyEvent)
    }

    @Test
    fun displayOnlySpotPriceUpdate_refreshesEntryPlanSpotWithoutMutatingHistory() {
        val tracker = ConfluenceTimelineTracker()
        val s1 = tracker.process(
            bullishInput(bidDominance = 78).copy(spotPrice = 125.0),
            nowMillis = 1_000L
        )
        val s2 = tracker.process(
            bullishInput(bidDominance = 78).copy(spotPrice = 128.0),
            nowMillis = 2_000L
        )

        assertEquals(125.0, s1.currentResult.entryPlan.spotPrice, 0.001)
        assertEquals(128.0, s2.currentResult.entryPlan.spotPrice, 0.001)
        assertEquals(s1.currentResult.score, s2.currentResult.score)
        assertEquals(1, s2.scoreHistory.size)
    }
}
