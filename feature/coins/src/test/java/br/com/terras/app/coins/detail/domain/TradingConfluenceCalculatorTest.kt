package br.com.terras.app.coins.detail.domain

import br.com.terras.app.coins.detail.domain.model.CoinDetailPricePercentageVO
import br.com.terras.app.coins.detail.domain.model.CoinDetailSentimentVO
import br.com.terras.app.coins.detail.domain.model.CoinDetailVO
import br.com.terras.app.common.onchain.BlockchainNetwork
import br.com.terras.app.common.onchain.ExchangeFlowSummary
import br.com.terras.app.common.onchain.WhaleSentiment
import br.com.terras.app.common.onchain.OrderBookWallSide
import br.com.terras.app.common.onchain.OrderBookWhaleWall
import br.com.terras.app.common.onchain.OrderBookWhaleWalls
import br.com.terras.app.dsm.ui.component.TrendColor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TradingConfluenceCalculatorTest {

    private fun risingPrices(count: Int = 32, start: Double = 100.0, step: Double = 1.5): List<Double> =
        List(count) { idx -> start + idx * step }

    private fun fallingPrices(count: Int = 32, start: Double = 150.0, step: Double = 1.5): List<Double> =
        List(count) { idx -> start - idx * step }

    private fun sampleVolumes(count: Int = 32, spikeLast: Boolean = true): List<Double> =
        List(count) { idx -> if (spikeLast && idx == count - 1) 5000.0 else 1000.0 }

    private fun sampleOrderBookWalls(bidDominance: Int, hasSupportWall: Boolean = false, hasResistanceWall: Boolean = false): OrderBookWhaleWalls {
        val bidWall = if (hasSupportWall) {
            OrderBookWhaleWall(
                side = OrderBookWallSide.BID,
                price = 145.0,
                priceFormatted = "$145",
                size = 100.0,
                sizeFormatted = "100",
                notionalUsd = 500_000.0,
                distancePercentFromSpot = -0.8,
                medianMultiple = 2.5
            )
        } else null
        val askWall = if (hasResistanceWall) {
            OrderBookWhaleWall(
                side = OrderBookWallSide.ASK,
                price = 148.0,
                priceFormatted = "$148",
                size = 100.0,
                sizeFormatted = "100",
                notionalUsd = 500_000.0,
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
            spotPriceUsd = 146.5,
            isLive = true,
            strongestBidWall = bidWall,
            strongestAskWall = askWall
        )
    }

    private fun sampleCoinDetail(
        change1d: Double,
        change7d: Double,
        change30d: Double,
        upVotes: Double,
        downVotes: Double
    ): CoinDetailVO = CoinDetailVO(
        symbol = "BTC",
        name = "Bitcoin",
        image = "",
        marketCapRank = "1",
        price = "$70,000",
        priceChangePercentageList = listOf(
            CoinDetailPricePercentageVO("1D", "$change1d%", TrendColor.UP, rawPercentage = change1d),
            CoinDetailPricePercentageVO("7D", "$change7d%", TrendColor.UP, rawPercentage = change7d),
            CoinDetailPricePercentageVO("30D", "$change30d%", TrendColor.UP, rawPercentage = change30d)
        ),
        marketDataList = emptyList(),
        trendColor = TrendColor.UP,
        rawPrice = 70_000.0,
        sentiment = CoinDetailSentimentVO(
            upPercentage = upVotes,
            downPercentage = downVotes,
            upLabel = "$upVotes%",
            downLabel = "$downVotes%"
        )
    )

    @Test
    fun allBullishPillars_yieldStrongBuyWithHighAgreement() {
        val result = TradingConfluenceCalculator.calculate(
            TradingConfluenceInput(
                horizon = TradingHorizon.SWING,
                chartPrices = risingPrices(step = 0.8),
                chartVolumes = sampleVolumes(spikeLast = true),
                isChartLoading = false,
                orderBookWalls = sampleOrderBookWalls(bidDominance = 78, hasSupportWall = true),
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
                coinDetail = sampleCoinDetail(
                    change1d = 4.5,
                    change7d = 12.0,
                    change30d = 18.0,
                    upVotes = 74.0,
                    downVotes = 26.0
                )
            )
        )

        assertTrue(result.verdict == TradingVerdict.BUY || result.verdict == TradingVerdict.STRONG_BUY)
        assertTrue(result.score >= 30)
        assertFalse(result.hasConflict)
        assertFalse(result.isPartialData)
        assertEquals(4, result.activePillarCount)
        assertEquals(100, result.pillars.sumOf { it.effectiveWeightPercent })
        assertTrue(result.agreementPercent >= 75)
    }

    @Test
    fun allBearishPillars_yieldSellOrStrongSell() {
        val result = TradingConfluenceCalculator.calculate(
            TradingConfluenceInput(
                horizon = TradingHorizon.SWING,
                chartPrices = fallingPrices(step = 1.2),
                chartVolumes = sampleVolumes(spikeLast = true),
                isChartLoading = false,
                orderBookWalls = sampleOrderBookWalls(bidDominance = 22, hasResistanceWall = true),
                isOrderBookLoading = false,
                isOrderBookUnavailable = false,
                exchangeFlow = ExchangeFlowSummary(
                    inflowUsd = 8_000_000.0,
                    outflowUsd = 1_000_000.0,
                    netFlowUsd = -7_000_000.0,
                    whaleToWhaleUsd = 0.0,
                    inflowCount = 5,
                    outflowCount = 1,
                    whaleToWhaleCount = 0,
                    sentiment = WhaleSentiment.DISTRIBUTION
                ),
                hasLoadedWhaleData = true,
                isWhaleLoading = false,
                supportedNetworks = listOf(BlockchainNetwork.BITCOIN),
                coinDetail = sampleCoinDetail(
                    change1d = -6.0,
                    change7d = -14.0,
                    change30d = -22.0,
                    upVotes = 25.0,
                    downVotes = 75.0
                )
            )
        )

        assertTrue(result.verdict == TradingVerdict.SELL || result.verdict == TradingVerdict.STRONG_SELL)
        assertTrue(result.score <= -30)
        assertFalse(result.hasConflict)
        assertEquals(4, result.activePillarCount)
    }

    @Test
    fun strongConflictBetweenOrderBookAndWhaleFlow_forcesNeutralVerdict() {
        val result = TradingConfluenceCalculator.calculate(
            TradingConfluenceInput(
                horizon = TradingHorizon.SHORT_TERM,
                chartPrices = risingPrices(step = 0.5),
                chartVolumes = sampleVolumes(spikeLast = false),
                isChartLoading = false,
                orderBookWalls = sampleOrderBookWalls(bidDominance = 85, hasSupportWall = true),
                isOrderBookLoading = false,
                isOrderBookUnavailable = false,
                exchangeFlow = ExchangeFlowSummary(
                    inflowUsd = 9_000_000.0,
                    outflowUsd = 500_000.0,
                    netFlowUsd = -8_500_000.0,
                    whaleToWhaleUsd = 0.0,
                    inflowCount = 4,
                    outflowCount = 1,
                    whaleToWhaleCount = 0,
                    sentiment = WhaleSentiment.DISTRIBUTION
                ),
                hasLoadedWhaleData = true,
                isWhaleLoading = false,
                supportedNetworks = listOf(BlockchainNetwork.ETHEREUM),
                coinDetail = sampleCoinDetail(
                    change1d = 3.0,
                    change7d = 5.0,
                    change30d = 8.0,
                    upVotes = 65.0,
                    downVotes = 35.0
                )
            )
        )

        assertTrue(result.hasConflict)
        assertEquals(TradingVerdict.NEUTRAL, result.verdict)
        assertTrue(result.agreementPercent <= 52)
    }

    @Test
    fun unavailableOrderBookAndWhaleFlow_redistributesWeightsCleanlyToActivePillars() {
        val result = TradingConfluenceCalculator.calculate(
            TradingConfluenceInput(
                horizon = TradingHorizon.SHORT_TERM,
                chartPrices = risingPrices(step = 0.6),
                chartVolumes = sampleVolumes(),
                isChartLoading = false,
                orderBookWalls = null,
                isOrderBookLoading = false,
                isOrderBookUnavailable = true,
                exchangeFlow = ExchangeFlowSummary.EMPTY,
                hasLoadedWhaleData = true,
                isWhaleLoading = false,
                supportedNetworks = emptyList(),
                coinDetail = sampleCoinDetail(
                    change1d = 5.0,
                    change7d = 9.0,
                    change30d = 15.0,
                    upVotes = 70.0,
                    downVotes = 30.0
                )
            )
        )

        assertTrue(result.isPartialData)
        assertEquals(2, result.activePillarCount)
        assertEquals(100, result.pillars.sumOf { it.effectiveWeightPercent })

        val obPillar = result.pillars.first { it.type == ConfluencePillarType.ORDER_BOOK }
        val whalePillar = result.pillars.first { it.type == ConfluencePillarType.WHALE_FLOW }
        val techPillar = result.pillars.first { it.type == ConfluencePillarType.TECHNICAL }
        val sentPillar = result.pillars.first { it.type == ConfluencePillarType.SENTIMENT_MOMENTUM }

        assertFalse(obPillar.isAvailable)
        assertEquals(0, obPillar.effectiveWeightPercent)
        assertFalse(whalePillar.isAvailable)
        assertEquals(0, whalePillar.effectiveWeightPercent)
        assertEquals(70, techPillar.effectiveWeightPercent)
        assertEquals(30, sentPillar.effectiveWeightPercent)
    }

    @Test
    fun switchingHorizon_changesPillarBaseWeightsAndScoreSensitivity() {
        val baseInput = TradingConfluenceInput(
            horizon = TradingHorizon.SHORT_TERM,
            chartPrices = List(32) { 100.0 },
            chartVolumes = sampleVolumes(spikeLast = false),
            isChartLoading = false,
            orderBookWalls = sampleOrderBookWalls(bidDominance = 78), // strong short-term bid
            isOrderBookLoading = false,
            isOrderBookUnavailable = false,
            exchangeFlow = ExchangeFlowSummary(
                inflowUsd = 2_000_000.0,
                outflowUsd = 2_300_000.0, // near flat whale flow
                netFlowUsd = 300_000.0,
                whaleToWhaleUsd = 0.0,
                inflowCount = 2,
                outflowCount = 2,
                whaleToWhaleCount = 0,
                sentiment = WhaleSentiment.NEUTRAL
            ),
            hasLoadedWhaleData = true,
            isWhaleLoading = false,
            supportedNetworks = listOf(BlockchainNetwork.BITCOIN),
            coinDetail = sampleCoinDetail(
                change1d = 1.0,
                change7d = 2.0,
                change30d = 4.0,
                upVotes = 55.0,
                downVotes = 45.0
            )
        )

        val shortTerm = TradingConfluenceCalculator.calculate(baseInput)
        val swing = TradingConfluenceCalculator.calculate(baseInput.copy(horizon = TradingHorizon.SWING))

        assertEquals(
            35,
            shortTerm.pillars.first { it.type == ConfluencePillarType.ORDER_BOOK }.effectiveWeightPercent
        )
        assertEquals(
            15,
            swing.pillars.first { it.type == ConfluencePillarType.ORDER_BOOK }.effectiveWeightPercent
        )
        assertEquals(
            15,
            shortTerm.pillars.first { it.type == ConfluencePillarType.WHALE_FLOW }.effectiveWeightPercent
        )
        assertEquals(
            30,
            swing.pillars.first { it.type == ConfluencePillarType.WHALE_FLOW }.effectiveWeightPercent
        )
        // Because Order Book is strongly bullish and weighs 35% in Short-Term vs 15% in Swing,
        // Short-Term reflects stronger immediate buy pressure.
        assertTrue(shortTerm.score > swing.score)
    }

    @Test
    fun singleActivePillar_capsVerdictAtNeutralToAvoidOverconfidence() {
        val result = TradingConfluenceCalculator.calculate(
            TradingConfluenceInput(
                horizon = TradingHorizon.SHORT_TERM,
                chartPrices = emptyList(),
                chartVolumes = emptyList(),
                isChartLoading = false,
                orderBookWalls = null,
                isOrderBookLoading = false,
                isOrderBookUnavailable = true,
                exchangeFlow = ExchangeFlowSummary.EMPTY,
                hasLoadedWhaleData = true,
                isWhaleLoading = false,
                supportedNetworks = emptyList(),
                coinDetail = sampleCoinDetail(
                    change1d = 9.0,
                    change7d = 20.0,
                    change30d = 35.0,
                    upVotes = 75.0,
                    downVotes = 25.0
                )
            )
        )

        assertEquals(1, result.activePillarCount)
        assertEquals(TradingVerdict.NEUTRAL, result.verdict)
    }
}
