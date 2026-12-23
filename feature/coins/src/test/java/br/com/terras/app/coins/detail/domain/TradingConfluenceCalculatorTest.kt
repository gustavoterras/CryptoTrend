package br.com.terras.app.coins.detail.domain

import br.com.terras.app.coins.detail.domain.model.CoinDetailPricePercentageVO
import br.com.terras.app.coins.detail.domain.model.CoinDetailSentimentVO
import br.com.terras.app.coins.detail.domain.model.CoinDetailVO
import br.com.terras.app.market.analysis.*
import br.com.terras.app.market.network.LiveTradeFlowSnapshot
import br.com.terras.app.market.network.TradeSweepBurst
import br.com.terras.app.common.onchain.BlockchainNetwork
import br.com.terras.app.common.onchain.ExchangeFlowSummary
import br.com.terras.app.common.onchain.WhaleSentiment
import br.com.terras.app.common.onchain.OrderBookWallSide
import br.com.terras.app.common.onchain.OrderBookWhaleWall
import br.com.terras.app.common.onchain.OrderBookWhaleWalls
import br.com.terras.app.dsm.ui.component.TrendColor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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
                ),
                tradeFlow = LiveTradeFlowSnapshot(
                    isConnected = true,
                    buyVolumeUsd = 320_000.0,
                    sellVolumeUsd = 90_000.0,
                    cvdUsd = 230_000.0,
                    buyPressureRatio = 0.78f,
                    whaleBuyVolumeUsd = 210_000.0,
                    whaleSellVolumeUsd = 25_000.0,
                    whaleCvdUsd = 185_000.0,
                    retailCvdUsd = 45_000.0,
                    tradesPerMinute = 26,
                    totalTradesInWindow = 90
                ),
                spotPrice = 146.5
            )
        )

        assertTrue(result.verdict == TradingVerdict.BUY || result.verdict == TradingVerdict.STRONG_BUY)
        assertTrue(result.score >= 30)
        assertFalse(result.hasConflict)
        assertFalse(result.isPartialData)
        assertEquals(5, result.activePillarCount)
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
    fun strongConflictBetweenOrderBookAndWhaleFlow_preservesDirectionalVerdictWithoutForcingNeutral() {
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
        assertTrue(result.verdict != TradingVerdict.NEUTRAL || result.score != 0)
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
        assertTrue(result.entryPlan.setups.isEmpty())
        assertEquals(ConfluenceWaitReason.INSUFFICIENT_DATA, result.entryPlan.waitReason)
    }

    @Test
    fun executedFlowFifthPillar_activatesAndGeneratesValidLongEntrySetups() {
        val bullTradeFlow = LiveTradeFlowSnapshot(
            isConnected = true,
            buyVolumeUsd = 420_000.0,
            sellVolumeUsd = 110_000.0,
            cvdUsd = 310_000.0,
            buyPressureRatio = 0.79f,
            whaleBuyVolumeUsd = 260_000.0,
            whaleSellVolumeUsd = 35_000.0,
            whaleCvdUsd = 225_000.0,
            retailCvdUsd = 85_000.0,
            tradesPerMinute = 34,
            activeSweep = TradeSweepBurst(isBuy = true, tradeCount = 5, totalNotionalUsd = 180_000.0),
            totalTradesInWindow = 140
        )

        val result = TradingConfluenceCalculator.calculate(
            TradingConfluenceInput(
                horizon = TradingHorizon.SHORT_TERM,
                chartPrices = risingPrices(step = 0.6),
                chartVolumes = sampleVolumes(spikeLast = true),
                isChartLoading = false,
                orderBookWalls = sampleOrderBookWalls(bidDominance = 72, hasSupportWall = true),
                isOrderBookLoading = false,
                isOrderBookUnavailable = false,
                exchangeFlow = ExchangeFlowSummary(
                    inflowUsd = 1_000_000.0,
                    outflowUsd = 4_000_000.0,
                    netFlowUsd = 3_000_000.0,
                    whaleToWhaleUsd = 0.0,
                    inflowCount = 1,
                    outflowCount = 3,
                    whaleToWhaleCount = 0,
                    sentiment = WhaleSentiment.ACCUMULATION
                ),
                hasLoadedWhaleData = true,
                isWhaleLoading = false,
                supportedNetworks = listOf(BlockchainNetwork.BITCOIN),
                coinDetail = sampleCoinDetail(4.0, 9.0, 15.0, 72.0, 28.0),
                tradeFlow = bullTradeFlow,
                spotPrice = 146.5
            )
        )

        assertEquals(5, result.activePillarCount)
        assertEquals(100, result.pillars.sumOf { it.effectiveWeightPercent })
        val cvdPillar = result.pillars.first { it.type == ConfluencePillarType.EXECUTED_FLOW }
        assertTrue(cvdPillar.isAvailable)
        assertTrue(cvdPillar.score > 40)

        val setups = result.entryPlan.setups
        assertEquals(2, setups.size)
        setups.forEach { setup ->
            assertEquals(EntrySetupDirection.LONG, setup.direction)
            assertTrue("Expected Stop < EntryLow", setup.stopLossPrice < setup.entryLow)
            assertTrue("Expected EntryHigh < TP1", setup.entryHigh < setup.target1Price)
            assertTrue("Expected TP1 < TP2", setup.target1Price < setup.target2Price)
            assertTrue("Expected positive R:R >= 1.3", setup.riskRewardRatio >= 1.3)
        }
    }

    @Test
    fun spoofingTrap_heavyBidBookVsWhaleSelling_flagsSpoofingAndDampensOrderBook() {
        val heavySellFlow = LiveTradeFlowSnapshot(
            isConnected = true,
            buyVolumeUsd = 80_000.0,
            sellVolumeUsd = 390_000.0,
            cvdUsd = -310_000.0,
            buyPressureRatio = 0.17f,
            whaleBuyVolumeUsd = 10_000.0,
            whaleSellVolumeUsd = 280_000.0,
            whaleCvdUsd = -270_000.0,
            retailCvdUsd = -40_000.0,
            tradesPerMinute = 22,
            totalTradesInWindow = 90
        )

        val result = TradingConfluenceCalculator.calculate(
            TradingConfluenceInput(
                horizon = TradingHorizon.SHORT_TERM,
                chartPrices = List(32) { 146.5 },
                chartVolumes = sampleVolumes(spikeLast = false),
                isChartLoading = false,
                orderBookWalls = sampleOrderBookWalls(bidDominance = 82, hasSupportWall = true),
                isOrderBookLoading = false,
                isOrderBookUnavailable = false,
                exchangeFlow = ExchangeFlowSummary.EMPTY,
                hasLoadedWhaleData = false,
                isWhaleLoading = false,
                supportedNetworks = emptyList(),
                coinDetail = sampleCoinDetail(0.2, 0.5, 1.0, 52.0, 48.0),
                tradeFlow = heavySellFlow,
                spotPrice = 146.5
            )
        )

        assertTrue(ConfluenceSmartAlert.SPOOFING_RISK in result.entryPlan.smartAlerts)
    }

    @Test
    fun buyAbsorption_nearSupportWithWhaleBuyVsRetailSell_flagsAbsorption() {
        val absorptionFlow = LiveTradeFlowSnapshot(
            isConnected = true,
            buyVolumeUsd = 240_000.0,
            sellVolumeUsd = 180_000.0,
            cvdUsd = 60_000.0,
            buyPressureRatio = 0.57f,
            whaleBuyVolumeUsd = 210_000.0,
            whaleSellVolumeUsd = 30_000.0,
            whaleCvdUsd = 180_000.0,
            retailCvdUsd = -120_000.0,
            tradesPerMinute = 18,
            totalTradesInWindow = 75
        )

        val result = TradingConfluenceCalculator.calculate(
            TradingConfluenceInput(
                horizon = TradingHorizon.SHORT_TERM,
                chartPrices = fallingPrices(start = 160.0, step = 0.45),
                chartVolumes = sampleVolumes(spikeLast = true),
                isChartLoading = false,
                orderBookWalls = sampleOrderBookWalls(bidDominance = 66, hasSupportWall = true),
                isOrderBookLoading = false,
                isOrderBookUnavailable = false,
                exchangeFlow = ExchangeFlowSummary.EMPTY,
                hasLoadedWhaleData = false,
                isWhaleLoading = false,
                supportedNetworks = emptyList(),
                coinDetail = sampleCoinDetail(-1.5, 2.0, 5.0, 55.0, 45.0),
                tradeFlow = absorptionFlow,
                spotPrice = 146.5
            )
        )

        assertTrue(ConfluenceSmartAlert.BUY_ABSORPTION in result.entryPlan.smartAlerts)
    }

    @Test
    fun bearishConfluence_buildsValidShortSetupsWithInvariants() {
        val bearFlow = LiveTradeFlowSnapshot(
            isConnected = true,
            buyVolumeUsd = 60_000.0,
            sellVolumeUsd = 310_000.0,
            cvdUsd = -250_000.0,
            buyPressureRatio = 0.16f,
            whaleBuyVolumeUsd = 15_000.0,
            whaleSellVolumeUsd = 210_000.0,
            whaleCvdUsd = -195_000.0,
            retailCvdUsd = -55_000.0,
            tradesPerMinute = 25,
            totalTradesInWindow = 95
        )

        val result = TradingConfluenceCalculator.calculate(
            TradingConfluenceInput(
                horizon = TradingHorizon.SHORT_TERM,
                chartPrices = fallingPrices(start = 180.0, step = 1.05),
                chartVolumes = sampleVolumes(spikeLast = true),
                isChartLoading = false,
                orderBookWalls = sampleOrderBookWalls(bidDominance = 22, hasResistanceWall = true),
                isOrderBookLoading = false,
                isOrderBookUnavailable = false,
                exchangeFlow = ExchangeFlowSummary(
                    inflowUsd = 6_000_000.0,
                    outflowUsd = 1_000_000.0,
                    netFlowUsd = -5_000_000.0,
                    whaleToWhaleUsd = 0.0,
                    inflowCount = 4,
                    outflowCount = 1,
                    whaleToWhaleCount = 0,
                    sentiment = WhaleSentiment.DISTRIBUTION
                ),
                hasLoadedWhaleData = true,
                isWhaleLoading = false,
                supportedNetworks = listOf(BlockchainNetwork.BITCOIN),
                coinDetail = sampleCoinDetail(-5.5, -12.0, -18.0, 28.0, 72.0),
                tradeFlow = bearFlow,
                spotPrice = 146.5
            )
        )

        assertTrue(result.verdict == TradingVerdict.SELL || result.verdict == TradingVerdict.STRONG_SELL)
        val setups = result.entryPlan.setups
        assertEquals(2, setups.size)
        setups.forEach { setup ->
            assertEquals(EntrySetupDirection.SHORT, setup.direction)
            assertTrue("Expected Target2 < Target1", setup.target2Price < setup.target1Price)
            assertTrue("Expected Target1 < EntryLow", setup.target1Price < setup.entryLow)
            assertTrue("Expected EntryHigh < StopLoss", setup.entryHigh < setup.stopLossPrice)
            assertTrue("Expected positive R:R >= 1.3", setup.riskRewardRatio >= 1.3)
        }
    }

    @Test
    fun bollingerSqueeze_detectsCompressionRegimeAndProvidesWaitTriggerOnConflict() {
        // Gentle oscillation within narrow 0.8% band -> Bollinger Squeeze
        val tightPrices = List(32) { idx -> 100.0 + if (idx % 2 == 0) 0.2 else -0.2 }

        val squeezeResult = TradingConfluenceCalculator.calculate(
            TradingConfluenceInput(
                horizon = TradingHorizon.SHORT_TERM,
                chartPrices = tightPrices,
                chartVolumes = sampleVolumes(spikeLast = false),
                isChartLoading = false,
                orderBookWalls = sampleOrderBookWalls(bidDominance = 85, hasSupportWall = true),
                isOrderBookLoading = false,
                isOrderBookUnavailable = false,
                exchangeFlow = ExchangeFlowSummary(
                    inflowUsd = 8_000_000.0,
                    outflowUsd = 500_000.0,
                    netFlowUsd = -7_500_000.0,
                    whaleToWhaleUsd = 0.0,
                    inflowCount = 4,
                    outflowCount = 1,
                    whaleToWhaleCount = 0,
                    sentiment = WhaleSentiment.DISTRIBUTION
                ),
                hasLoadedWhaleData = true,
                isWhaleLoading = false,
                supportedNetworks = listOf(BlockchainNetwork.BITCOIN),
                coinDetail = sampleCoinDetail(0.1, 0.3, 0.4, 50.0, 50.0),
                spotPrice = 100.2
            )
        )

        assertEquals(MarketRegime.SQUEEZE_BREAKOUT, squeezeResult.entryPlan.marketRegime)
        assertTrue(squeezeResult.hasConflict)
        assertTrue(squeezeResult.agreementPercent <= 45)
        assertTrue(squeezeResult.entryPlan.setups.isEmpty())
        assertEquals(ConfluenceWaitReason.CONFLICT_DETECTED, squeezeResult.entryPlan.waitReason)
        assertNotNull(squeezeResult.entryPlan.waitPriceTrigger)
    }

    @Test
    fun executedFlow_whenDisconnected_isMarkedUnavailableEvenWithTrades() {
        val disconnectedFlow = LiveTradeFlowSnapshot(
            isConnected = false,
            buyVolumeUsd = 180_000.0,
            sellVolumeUsd = 40_000.0,
            cvdUsd = 140_000.0,
            buyPressureRatio = 0.82f,
            tradesPerMinute = 15,
            totalTradesInWindow = 40
        )

        val result = TradingConfluenceCalculator.calculate(
            TradingConfluenceInput(
                horizon = TradingHorizon.SHORT_TERM,
                chartPrices = risingPrices(),
                chartVolumes = sampleVolumes(spikeLast = true),
                isChartLoading = false,
                orderBookWalls = null,
                isOrderBookLoading = false,
                isOrderBookUnavailable = true,
                exchangeFlow = ExchangeFlowSummary.EMPTY,
                hasLoadedWhaleData = false,
                isWhaleLoading = false,
                supportedNetworks = emptyList(),
                coinDetail = sampleCoinDetail(2.0, 4.0, 6.0, 65.0, 35.0),
                tradeFlow = disconnectedFlow
            )
        )

        val pillar = result.pillars.first { it.type == ConfluencePillarType.EXECUTED_FLOW }
        assertFalse(pillar.isAvailable)
    }

    @Test
    fun executedFlow_preservesCanonicalUsdValuesInReason() {
        val tradeFlow = LiveTradeFlowSnapshot(
            isConnected = true,
            buyVolumeUsd = 180_000.0,
            sellVolumeUsd = 60_000.0,
            cvdUsd = 120_000.0,
            buyPressureRatio = 0.75f,
            whaleBuyVolumeUsd = 100_000.0,
            whaleSellVolumeUsd = 10_000.0,
            whaleCvdUsd = 90_000.0,
            retailCvdUsd = 30_000.0,
            tradesPerMinute = 12,
            totalTradesInWindow = 25
        )

        val result = TradingConfluenceCalculator.calculate(
            TradingConfluenceInput(
                horizon = TradingHorizon.SHORT_TERM,
                chartPrices = risingPrices(),
                chartVolumes = sampleVolumes(spikeLast = true),
                isChartLoading = false,
                orderBookWalls = null,
                isOrderBookLoading = false,
                isOrderBookUnavailable = true,
                exchangeFlow = ExchangeFlowSummary.EMPTY,
                hasLoadedWhaleData = false,
                isWhaleLoading = false,
                supportedNetworks = emptyList(),
                coinDetail = sampleCoinDetail(2.0, 4.0, 6.0, 65.0, 35.0),
                tradeFlow = tradeFlow
            )
        )

        val reason = result.pillars
            .first { it.type == ConfluencePillarType.EXECUTED_FLOW }
            .reason as ConfluencePillarReason.ExecutedFlowSummary
        assertEquals(120_000.0, reason.cvdDeltaUsd, 0.001)
        assertEquals(90_000.0, reason.whaleCvdUsd, 0.001)
        assertEquals(30_000.0, reason.retailCvdUsd, 0.001)
    }

    @Test
    fun longPullback_nearbyOrderBookAskWall_frontRunsWallInsteadOfJumpingBehindIt() {
        val bullFlow = LiveTradeFlowSnapshot(
            isConnected = true,
            buyVolumeUsd = 320_000.0,
            sellVolumeUsd = 100_000.0,
            cvdUsd = 220_000.0,
            buyPressureRatio = 0.76f,
            whaleBuyVolumeUsd = 180_000.0,
            whaleSellVolumeUsd = 30_000.0,
            whaleCvdUsd = 150_000.0,
            retailCvdUsd = 70_000.0,
            tradesPerMinute = 20,
            totalTradesInWindow = 80
        )
        // Strong ask wall right at 148.0 (~1.0% above spot 146.5): TP1 must front-run below 148.0, never jump behind it!
        val result = TradingConfluenceCalculator.calculate(
            TradingConfluenceInput(
                horizon = TradingHorizon.SHORT_TERM,
                chartPrices = risingPrices(step = 0.6),
                chartVolumes = sampleVolumes(spikeLast = true),
                isChartLoading = false,
                orderBookWalls = sampleOrderBookWalls(
                    bidDominance = 72,
                    hasSupportWall = true,
                    hasResistanceWall = true
                ),
                isOrderBookLoading = false,
                isOrderBookUnavailable = false,
                exchangeFlow = ExchangeFlowSummary.EMPTY,
                hasLoadedWhaleData = false,
                isWhaleLoading = false,
                supportedNetworks = emptyList(),
                coinDetail = sampleCoinDetail(3.5, 7.0, 12.0, 70.0, 30.0),
                tradeFlow = bullFlow,
                spotPrice = 146.5
            )
        )

        val pullback = result.entryPlan.setups.first { it.style == EntrySetupStyle.CONSERVATIVE_PULLBACK }
        assertTrue(
            "Expected TP1 (${pullback.target1Price}) to front-run the $148.0 ask wall instead of jumping behind it",
            pullback.target1Price < 148.0
        )
        if (pullback.riskRewardRatio < 1.30) {
            assertEquals(EntrySetupStatus.WAIT, pullback.status)
        }
    }

    @Test
    fun rangingRegime_producesTighterTpMultiplesThanTrendingRegime() {
        val bullFlow = LiveTradeFlowSnapshot(
            isConnected = true,
            buyVolumeUsd = 280_000.0,
            sellVolumeUsd = 120_000.0,
            cvdUsd = 160_000.0,
            buyPressureRatio = 0.70f,
            whaleBuyVolumeUsd = 150_000.0,
            whaleSellVolumeUsd = 40_000.0,
            whaleCvdUsd = 110_000.0,
            retailCvdUsd = 50_000.0,
            tradesPerMinute = 18,
            totalTradesInWindow = 65
        )
        // Sideways wide oscillation (bandwidth > 3.2% so RANGING, not SQUEEZE)
        val rangingPrices = List(32) { idx ->
            when (idx % 4) {
                0 -> 142.0
                1 -> 150.0
                2 -> 143.0
                else -> 146.5
            }
        }
        val rangingResult = TradingConfluenceCalculator.calculate(
            TradingConfluenceInput(
                horizon = TradingHorizon.SHORT_TERM,
                chartPrices = rangingPrices,
                chartVolumes = sampleVolumes(spikeLast = true),
                isChartLoading = false,
                orderBookWalls = sampleOrderBookWalls(bidDominance = 75, hasSupportWall = true),
                isOrderBookLoading = false,
                isOrderBookUnavailable = false,
                exchangeFlow = ExchangeFlowSummary.EMPTY,
                hasLoadedWhaleData = false,
                isWhaleLoading = false,
                supportedNetworks = emptyList(),
                coinDetail = sampleCoinDetail(2.5, 6.0, 10.0, 68.0, 32.0),
                tradeFlow = bullFlow,
                spotPrice = 146.5
            )
        )
        val trendingResult = TradingConfluenceCalculator.calculate(
            TradingConfluenceInput(
                horizon = TradingHorizon.SHORT_TERM,
                chartPrices = risingPrices(step = 0.6),
                chartVolumes = sampleVolumes(spikeLast = true),
                isChartLoading = false,
                orderBookWalls = sampleOrderBookWalls(bidDominance = 75, hasSupportWall = true),
                isOrderBookLoading = false,
                isOrderBookUnavailable = false,
                exchangeFlow = ExchangeFlowSummary.EMPTY,
                hasLoadedWhaleData = false,
                isWhaleLoading = false,
                supportedNetworks = emptyList(),
                coinDetail = sampleCoinDetail(4.0, 9.0, 15.0, 72.0, 28.0),
                tradeFlow = bullFlow,
                spotPrice = 146.5
            )
        )

        assertEquals(MarketRegime.RANGING, rangingResult.entryPlan.marketRegime)
        assertEquals(MarketRegime.TRENDING_UP, trendingResult.entryPlan.marketRegime)
        val rangingBreakout = rangingResult.entryPlan.setups.first { it.style == EntrySetupStyle.BREAKOUT_MOMENTUM }
        val trendingBreakout = trendingResult.entryPlan.setups.first { it.style == EntrySetupStyle.BREAKOUT_MOMENTUM }
        assertTrue(
            "Expected RANGING breakout R:R (${rangingBreakout.riskRewardRatio}) < TRENDING_UP (${trendingBreakout.riskRewardRatio})",
            rangingBreakout.riskRewardRatio < trendingBreakout.riskRewardRatio
        )
        val rangingTp2R = (rangingBreakout.target2Price - rangingBreakout.entryTriggerPrice) /
            (rangingBreakout.entryTriggerPrice - rangingBreakout.stopLossPrice)
        val trendingTp2R = (trendingBreakout.target2Price - trendingBreakout.entryTriggerPrice) /
            (trendingBreakout.entryTriggerPrice - trendingBreakout.stopLossPrice)
        assertTrue("Expected RANGING TP2 R ($rangingTp2R) < TRENDING TP2 R ($trendingTp2R)", rangingTp2R < trendingTp2R)
    }

    @Test
    fun singleWhaleTx_isDampenedComparedToHighSampleFlow() {
        val singleTx = TradingConfluenceCalculator.calculate(
            TradingConfluenceInput(
                horizon = TradingHorizon.SWING,
                chartPrices = List(32) { 100.0 },
                chartVolumes = sampleVolumes(spikeLast = false),
                isChartLoading = false,
                orderBookWalls = null,
                isOrderBookLoading = false,
                isOrderBookUnavailable = true,
                exchangeFlow = ExchangeFlowSummary(
                    inflowUsd = 0.0,
                    outflowUsd = 5_000_000.0,
                    netFlowUsd = 5_000_000.0,
                    whaleToWhaleUsd = 0.0,
                    inflowCount = 0,
                    outflowCount = 1,
                    whaleToWhaleCount = 0,
                    sentiment = WhaleSentiment.ACCUMULATION
                ),
                hasLoadedWhaleData = true,
                isWhaleLoading = false,
                supportedNetworks = listOf(BlockchainNetwork.BITCOIN),
                coinDetail = null
            )
        )
        val manyTx = TradingConfluenceCalculator.calculate(
            TradingConfluenceInput(
                horizon = TradingHorizon.SWING,
                chartPrices = List(32) { 100.0 },
                chartVolumes = sampleVolumes(spikeLast = false),
                isChartLoading = false,
                orderBookWalls = null,
                isOrderBookLoading = false,
                isOrderBookUnavailable = true,
                exchangeFlow = ExchangeFlowSummary(
                    inflowUsd = 0.0,
                    outflowUsd = 5_000_000.0,
                    netFlowUsd = 5_000_000.0,
                    whaleToWhaleUsd = 0.0,
                    inflowCount = 0,
                    outflowCount = 6,
                    whaleToWhaleCount = 0,
                    sentiment = WhaleSentiment.ACCUMULATION
                ),
                hasLoadedWhaleData = true,
                isWhaleLoading = false,
                supportedNetworks = listOf(BlockchainNetwork.BITCOIN),
                coinDetail = null
            )
        )

        assertEquals(35, singleTx.pillars.first { it.type == ConfluencePillarType.WHALE_FLOW }.score)
        assertEquals(100, manyTx.pillars.first { it.type == ConfluencePillarType.WHALE_FLOW }.score)
    }

    @Test
    fun momentumOnlySentimentFallback_isCappedAt65InsteadOf100() {
        val noSentimentDetail = sampleCoinDetail(
            change1d = 25.0,
            change7d = 40.0,
            change30d = 80.0,
            upVotes = 50.0,
            downVotes = 50.0
        ).copy(sentiment = null)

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
                hasLoadedWhaleData = false,
                isWhaleLoading = false,
                supportedNetworks = emptyList(),
                coinDetail = noSentimentDetail
            )
        )

        assertEquals(65, result.pillars.first { it.type == ConfluencePillarType.SENTIMENT_MOMENTUM }.score)
    }
}
