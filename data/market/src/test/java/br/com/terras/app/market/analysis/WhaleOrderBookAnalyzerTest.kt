package br.com.terras.app.market.analysis

import br.com.terras.app.common.onchain.OrderBookWallSide
import br.com.terras.app.common.onchain.WhaleFlowCalculator
import br.com.terras.app.market.model.OrderBookEntryVO
import br.com.terras.app.market.model.OrderBookSnapshotVO
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WhaleOrderBookAnalyzerTest {

    @Test
    fun analyze_identifiesAnomalousBidAndAskWallsAndDominance() {
        val bids = listOf(
            OrderBookEntryVO(100.0, "$100.00", 200.0, "200", 200.0, 0.2f),      // $20k
            OrderBookEntryVO(99.5, "$99.50", 250.0, "250", 450.0, 0.3f),       // $24.875k
            OrderBookEntryVO(99.0, "$99.00", 5_000.0, "5,000", 5_450.0, 0.8f), // $495k (whale wall!)
            OrderBookEntryVO(98.5, "$98.50", 300.0, "300", 5_750.0, 0.9f),     // $29.55k
            OrderBookEntryVO(98.0, "$98.00", 1_500.0, "1,500", 7_250.0, 1.0f)  // $147k (whale wall!)
        )
        val asks = listOf(
            OrderBookEntryVO(100.2, "$100.20", 150.0, "150", 150.0, 0.2f),     // $15.03k
            OrderBookEntryVO(100.8, "$100.80", 200.0, "200", 350.0, 0.4f),     // $20.16k
            OrderBookEntryVO(101.5, "$101.50", 2_000.0, "2,000", 2_350.0, 1.0f)// $203k (ask wall!)
        )
        val snapshot = OrderBookSnapshotVO(
            pairSymbol = "SOL-USD",
            bids = bids,
            asks = asks,
            spreadAbsolute = 0.2,
            spreadAbsoluteFormatted = "$0.20",
            spreadPercentageFormatted = "0.20%",
            isLive = true
        )

        val result = WhaleOrderBookAnalyzer.analyze(
            snapshot = snapshot,
            spotPriceUsd = 100.1
        )

        assertEquals("SOL-USD", result.pairSymbol)
        assertEquals(2, result.bidWalls.size)
        assertEquals(99.0, result.bidWalls.first().price, 0.001)
        assertEquals(OrderBookWallSide.BID, result.bidWalls.first().side)
        assertTrue(result.bidWalls.first().medianMultiple > 10.0)
        assertTrue(result.bidWalls.first().distancePercentFromSpot < 0.0)

        assertEquals(1, result.askWalls.size)
        assertEquals(101.5, result.askWalls.first().price, 0.001)
        assertEquals(OrderBookWallSide.ASK, result.askWalls.first().side)
        assertTrue(result.askWalls.first().distancePercentFromSpot > 0.0)

        assertTrue(result.bidDominancePercent > 70)
        assertEquals(100, result.bidDominancePercent + result.askDominancePercent)

        // Bid depth curve is ordered left-to-right (lowest/farthest bid -> highest/closest bid near spot)
        assertEquals(5, result.bidDepthPoints.size)
        assertEquals(98.0, result.bidDepthPoints.first().price, 0.001)
        assertEquals(100.0, result.bidDepthPoints.last().price, 0.001)
        assertTrue(result.bidDepthPoints.first().cumulativeUsd > result.bidDepthPoints.last().cumulativeUsd)
        assertEquals(2, result.bidDepthPoints.count { it.isWhaleWall })

        // Ask depth curve is ordered left-to-right (lowest/closest ask near spot -> highest/farthest ask)
        assertEquals(3, result.askDepthPoints.size)
        assertEquals(100.2, result.askDepthPoints.first().price, 0.001)
        assertEquals(101.5, result.askDepthPoints.last().price, 0.001)
        assertTrue(result.askDepthPoints.last().cumulativeUsd > result.askDepthPoints.first().cumulativeUsd)
        assertEquals(1, result.askDepthPoints.count { it.isWhaleWall })

        assertEquals(99.0, result.strongestBidWall?.price ?: 0.0, 0.001)
        assertEquals(101.5, result.strongestAskWall?.price ?: 0.0, 0.001)
    }

    @Test
    fun analyze_uniformBookStillPopulatesDepthCurveAndStrongestFallback() {
        val snapshot = OrderBookSnapshotVO(
            pairSymbol = "ETH-USD",
            bids = listOf(OrderBookEntryVO(2_000.0, "$2,000", 10.0, "10", 10.0, 1f)),
            asks = listOf(OrderBookEntryVO(2_005.0, "$2,005", 10.0, "10", 10.0, 1f)),
            spreadAbsolute = 5.0,
            spreadAbsoluteFormatted = "$5.00",
            spreadPercentageFormatted = "0.25%",
            isLive = false
        )

        val result = WhaleOrderBookAnalyzer.analyze(
            snapshot = snapshot,
            spotPriceUsd = 2_002.5
        )

        assertTrue(result.bidWalls.isEmpty())
        assertTrue(result.askWalls.isEmpty())
        assertEquals(50, result.bidDominancePercent)
        assertEquals(50, result.askDominancePercent)
        assertEquals(1, result.bidDepthPoints.size)
        assertEquals(1, result.askDepthPoints.size)
        assertTrue(result.bidDepthPoints.none { it.isWhaleWall })
        assertEquals(2_000.0, result.strongestBidWall?.price ?: 0.0, 0.001)
        assertEquals(2_005.0, result.strongestAskWall?.price ?: 0.0, 0.001)
    }

    @Test
    fun analyze_propagatesVsCurrencyAndFormatsCompactCurrencyForBrlAndUsd() {
        val snapshot = OrderBookSnapshotVO(
            pairSymbol = "BTC-BRL",
            bids = listOf(OrderBookEntryVO(300_000.0, "R$ 300.000", 2.0, "2,000", 2.0, 1f)),
            asks = listOf(OrderBookEntryVO(300_100.0, "R$ 300.100", 2.0, "2,000", 2.0, 1f)),
            spreadAbsolute = 100.0,
            spreadAbsoluteFormatted = "R$ 100,00",
            spreadPercentageFormatted = "0,03%",
            isLive = true,
            vsCurrency = "brl"
        )

        val walls = WhaleOrderBookAnalyzer.analyze(snapshot = snapshot, spotPriceUsd = 300_050.0)
        assertEquals("brl", walls.vsCurrency)
        assertEquals("R$ 600,0K", WhaleFlowCalculator.formatCompactCurrency(walls.totalBidDepthUsd, vsCurrency = walls.vsCurrency))
        assertEquals("R$ 5,50M", WhaleFlowCalculator.formatCompactCurrency(1_000_000.0, usdToLocalRate = 5.5, vsCurrency = "brl"))
        assertEquals("-R$ 250,0K", WhaleFlowCalculator.formatCompactCurrency(-50_000.0, usdToLocalRate = 5.0, vsCurrency = "brl"))
        assertEquals("$1.00M", WhaleFlowCalculator.formatCompactCurrency(1_000_000.0, usdToLocalRate = 5.5, vsCurrency = "usd"))
        // Invalid FX rate falls back safely to USD
        assertEquals("$100.0K", WhaleFlowCalculator.formatCompactCurrency(100_000.0, usdToLocalRate = 0.0, vsCurrency = "brl"))
    }

    @Test
    fun oneSidedBook_reportsExact100To0Dominance() {
        val snapshot = OrderBookSnapshotVO(
            pairSymbol = "BTC-USD",
            bids = listOf(OrderBookEntryVO(100.0, "$100", 5.0, "5", 5.0, 1f)),
            asks = emptyList(),
            spreadAbsolute = 0.0,
            spreadAbsoluteFormatted = "$0",
            spreadPercentageFormatted = "0%",
            isLive = true
        )

        val walls = WhaleOrderBookAnalyzer.analyze(snapshot = snapshot, spotPriceUsd = 100.0)
        assertEquals(100, walls.bidDominancePercent)
        assertEquals(0, walls.askDominancePercent)
        assertEquals(null, walls.spreadPercent)
    }

    @Test
    fun analyze_computesSpreadPercentAndDiscountsFarSpoofWallsInNearDominance() {
        val snapshot = OrderBookSnapshotVO(
            pairSymbol = "BTC-USD",
            bids = listOf(
                OrderBookEntryVO(99.95, "$99.95", 10.0, "10", 10.0, 0.05f),     // ~$1,000 near spot
                OrderBookEntryVO(96.00, "$96.00", 1_000.0, "1,000", 1_010.0, 1f) // ~$96,000 far spoof (-4%)
            ),
            asks = listOf(
                OrderBookEntryVO(100.05, "$100.05", 50.0, "50", 50.0, 0.5f),     // ~$5,002.5 near spot
                OrderBookEntryVO(101.00, "$101.00", 50.0, "50", 100.0, 1f)       // ~$5,050 near spot
            ),
            spreadAbsolute = 0.10,
            spreadAbsoluteFormatted = "$0.10",
            spreadPercentageFormatted = "0.10%",
            isLive = true
        )

        val walls = WhaleOrderBookAnalyzer.analyze(snapshot = snapshot, spotPriceUsd = 100.0)
        assertEquals(0.10, walls.spreadPercent ?: -1.0, 0.005)
        // Raw total dominance is heavily skewed by the -4% far bid wall, whereas near dominance ignores it
        assertTrue("Expected raw bidDominance (${walls.bidDominancePercent}) > 80", walls.bidDominancePercent > 80)
        assertTrue(
            "Expected nearBidDominance (${walls.nearBidDominancePercent}) < 30 without far spoof wall",
            walls.nearBidDominancePercent < 30
        )
    }
}
