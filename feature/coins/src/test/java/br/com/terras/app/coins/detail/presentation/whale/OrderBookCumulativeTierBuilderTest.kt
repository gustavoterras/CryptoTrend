package br.com.terras.app.coins.detail.presentation.whale

import br.com.terras.app.common.onchain.OrderBookDepthPoint
import br.com.terras.app.common.onchain.OrderBookWallSide
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OrderBookCumulativeTierBuilderTest {

    private fun point(
        side: OrderBookWallSide,
        price: Double,
        distPct: Double,
        levelUsd: Double,
        cumUsd: Double,
        isWall: Boolean = false
    ) = OrderBookDepthPoint(
        side = side,
        price = price,
        priceFormatted = "$${price.toInt()}",
        levelNotionalUsd = levelUsd,
        cumulativeUsd = cumUsd,
        distancePercentFromSpot = distPct,
        medianMultiple = if (isWall) 3.0 else 1.0,
        isWhaleWall = isWall
    )

    @Test
    fun buildZones_ordersResistanceHighToLowAndSupportNearToLowWithCumulativeTotals() {
        // Bids sorted farthest -> closest to Spot (matching WhaleOrderBookAnalyzer)
        val bidPoints = listOf(
            point(OrderBookWallSide.BID, 98_000.0, -2.00, 400_000.0, 1_500_000.0, isWall = false),
            point(OrderBookWallSide.BID, 98_500.0, -1.50, 350_000.0, 1_100_000.0, isWall = false),
            point(OrderBookWallSide.BID, 99_200.0, -0.80, 350_000.0, 750_000.0, isWall = true),
            point(OrderBookWallSide.BID, 99_650.0, -0.35, 250_000.0, 400_000.0, isWall = false),
            point(OrderBookWallSide.BID, 99_900.0, -0.10, 150_000.0, 150_000.0, isWall = false)
        )
        // Asks sorted closest -> farthest from Spot
        val askPoints = listOf(
            point(OrderBookWallSide.ASK, 100_120.0, 0.12, 120_000.0, 120_000.0, isWall = false),
            point(OrderBookWallSide.ASK, 100_400.0, 0.40, 280_000.0, 400_000.0, isWall = true),
            point(OrderBookWallSide.ASK, 100_900.0, 0.90, 220_000.0, 620_000.0, isWall = false),
            point(OrderBookWallSide.ASK, 101_450.0, 1.45, 380_000.0, 1_000_000.0, isWall = false)
        )

        val zoneMap = OrderBookPriceZoneBuilder.buildZones(
            bidPoints = bidPoints,
            askPoints = askPoints,
            maxZonesPerSide = 3
        )

        assertFalse(zoneMap.isEmpty)
        assertEquals(3, zoneMap.resistanceZones.size)
        assertEquals(3, zoneMap.supportZones.size)

        // Resistance ordered highest price at top -> closest above Spot
        assertEquals(101_450.0, zoneMap.resistanceZones.first().targetPrice, 0.01)
        assertEquals(100_120.0, zoneMap.resistanceZones.last().targetPrice, 0.01)
        assertEquals(1_000_000.0, zoneMap.resistanceZones.first().cumulativeUsd, 0.01)

        // Support ordered closest below Spot -> lowest price at bottom, with non-decreasing cumulative USD
        assertTrue(zoneMap.supportZones[0].targetPrice > zoneMap.supportZones[1].targetPrice)
        assertTrue(zoneMap.supportZones[1].targetPrice > zoneMap.supportZones[2].targetPrice)
        assertEquals(98_000.0, zoneMap.supportZones.last().targetPrice, 0.01)
        assertEquals(1_500_000.0, zoneMap.supportZones.last().cumulativeUsd, 0.01)

        // Shared dollar scale reflects overall max across both sides
        assertEquals(1_500_000.0, zoneMap.maxCumulativeUsd, 0.01)

        // Whale wall flagged accurately in both sides
        assertEquals(1, zoneMap.resistanceZones.count { it.hasWhaleWall })
        assertEquals(1, zoneMap.supportZones.count { it.hasWhaleWall })
    }

    @Test
    fun buildZones_handlesEmptyAndSinglePointBooksGracefully() {
        assertTrue(OrderBookPriceZoneBuilder.buildZones(emptyList(), emptyList()).isEmpty)

        val singleBid = listOf(point(OrderBookWallSide.BID, 99.99, -0.01, 50_000.0, 50_000.0, isWall = false))
        val singleAsk = listOf(point(OrderBookWallSide.ASK, 100.01, 0.01, 30_000.0, 30_000.0, isWall = false))

        val zoneMap = OrderBookPriceZoneBuilder.buildZones(singleBid, singleAsk, maxZonesPerSide = 3)
        assertEquals(1, zoneMap.supportZones.size)
        assertEquals(1, zoneMap.resistanceZones.size)
        assertEquals(50_000.0, zoneMap.supportZones.first().cumulativeUsd, 0.01)
        assertEquals(30_000.0, zoneMap.resistanceZones.first().cumulativeUsd, 0.01)
        assertEquals(50_000.0, zoneMap.maxCumulativeUsd, 0.01)
        assertFalse(zoneMap.supportZones.first().hasWhaleWall)
        assertFalse(zoneMap.resistanceZones.first().hasWhaleWall)
    }
}

