package br.com.terras.app.coins.detail.domain

import br.com.terras.app.coins.detail.domain.model.OrderBookDeepLevelVO
import br.com.terras.app.coins.detail.domain.model.OrderBookSnapshotVO
import br.com.terras.app.common.onchain.OrderBookWallSide
import br.com.terras.app.common.onchain.OrderBookWhaleWall
import br.com.terras.app.common.onchain.OrderBookWhaleWalls
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChartLiquidityWallsBuilderTest {

    private fun wall(
        side: OrderBookWallSide,
        price: Double,
        notionalUsd: Double
    ): OrderBookWhaleWall {
        return OrderBookWhaleWall(
            side = side,
            price = price,
            priceFormatted = "$$price",
            size = notionalUsd / price,
            sizeFormatted = "10",
            notionalUsd = notionalUsd,
            distancePercentFromSpot = 1.0,
            medianMultiple = 3.0
        )
    }

    @Test
    fun `fromDeepOrderBook selects strongest wall in each configured distance zone up to 5`() {
        val spot = 100_000.0
        val snapshot = OrderBookSnapshotVO(
            pairSymbol = "BTC-USD",
            bids = emptyList(),
            asks = emptyList(),
            spreadAbsolute = 1.0,
            spreadAbsoluteFormatted = "$1.00",
            spreadPercentageFormatted = "0.001%",
            isLive = true,
            vsCurrency = "usd",
            midPrice = spot,
            deepBids = listOf(
                // Zone 0 (0.15%..2%): two clusters -> 98_800 ($2.2M) must win over 99_200 ($800K)
                OrderBookDeepLevelVO(99_200.0, "$99,200", 8.0, 800_000.0, -0.8),
                OrderBookDeepLevelVO(98_800.0, "$98,800", 22.0, 2_200_000.0, -1.2),
                // Zone 1 (2%..5%): two clusters -> 96_000 ($4.5M) must win over 97_000 ($1.1M)
                OrderBookDeepLevelVO(97_000.0, "$97,000", 11.0, 1_100_000.0, -3.0),
                OrderBookDeepLevelVO(96_000.0, "$96,000", 47.0, 4_500_000.0, -4.0),
                // Zone 2 (5%..12%): two clusters -> 90_000 ($6.0M) must win over 93_000 ($2.0M)
                OrderBookDeepLevelVO(93_000.0, "$93,000", 21.0, 2_000_000.0, -7.0),
                OrderBookDeepLevelVO(90_000.0, "$90,000", 66.0, 6_000_000.0, -10.0),
                // Outside far bound (12%): must be ignored
                OrderBookDeepLevelVO(80_000.0, "$80,000", 200.0, 16_000_000.0, -20.0)
            ),
            deepAsks = listOf(
                OrderBookDeepLevelVO(101_500.0, "$101,500", 18.0, 1_800_000.0, 1.5),
                OrderBookDeepLevelVO(104_000.0, "$104,000", 35.0, 3_600_000.0, 4.0),
                OrderBookDeepLevelVO(110_000.0, "$110,000", 50.0, 5_500_000.0, 10.0)
            )
        )

        val overlay = ChartLiquidityWallsBuilder.fromDeepOrderBook(
            snapshot = snapshot,
            spotPrice = spot,
            zonePercents = listOf(12.0, 2.0, 5.0)
        )

        assertEquals(listOf(2.0, 5.0, 12.0), overlay.zonePercents)
        assertEquals(listOf(98_800.0, 96_000.0, 90_000.0), overlay.bidWalls.map { it.price })
        assertEquals(listOf(0, 1, 2), overlay.bidWalls.map { it.zoneIndex })
        assertEquals(listOf("-1.2%", "-4.0%", "-10%"), overlay.bidWalls.map { it.distanceFormatted })
        assertEquals(90_000.0, overlay.strongestBid!!.price, 0.001)
        assertEquals(0, overlay.bidWalls.first { it.price == 90_000.0 }.rank)

        assertEquals(listOf(101_500.0, 104_000.0, 110_000.0), overlay.askWalls.map { it.price })
        assertEquals(listOf("+1.5%", "+4.0%", "+10%"), overlay.askWalls.map { it.distanceFormatted })
        assertEquals(110_000.0, overlay.strongestAsk!!.price, 0.001)
        assertEquals(90_000.0, overlay.minWallPrice!!, 0.001)
        assertEquals(110_000.0, overlay.maxWallPrice!!, 0.001)

        // Default single-zone configuration produces 1 wall per side within default 1.5%
        val defaultOverlay = ChartLiquidityWallsBuilder.fromDeepOrderBook(
            snapshot = snapshot,
            spotPrice = spot
        )
        assertEquals(ChartIndicatorConfig.DEFAULT_WALL_PERCENTS, defaultOverlay.zonePercents)
        assertEquals(listOf(98_800.0), defaultOverlay.bidWalls.map { it.price })
        assertEquals(listOf(101_500.0), defaultOverlay.askWalls.map { it.price })
    }

    @Test
    fun `chart indicator config validates 1 to 5 distinct wall percentage zones with default 1`() {
        val defaultConfig = ChartIndicatorConfig()
        assertEquals(listOf(ChartIndicatorConfig.DEFAULT_WALL_PERCENT), defaultConfig.wallZonePercents)
        assertTrue(defaultConfig.isValid())

        assertTrue(
            ChartIndicatorConfig(
                wallZonePercents = listOf(1.5, 4.5, 10.0, 20.0, 35.0)
            ).isValid()
        )
        assertFalse(
            ChartIndicatorConfig(
                wallZonePercents = emptyList()
            ).isValid()
        )
        assertFalse(
            ChartIndicatorConfig(
                wallZonePercents = listOf(1.0, 2.0, 4.0, 8.0, 15.0, 25.0)
            ).isValid()
        )
        assertFalse(
            ChartIndicatorConfig(
                wallZonePercents = listOf(1.5, 1.5)
            ).isValid()
        )
        assertFalse(
            ChartIndicatorConfig(
                wallZonePercents = listOf(0.1)
            ).isValid()
        )
        assertFalse(
            ChartIndicatorConfig(
                wallZonePercents = listOf(55.0)
            ).isValid()
        )
    }

    @Test
    fun `fromWhaleWalls ranks top 3 per side and normalizes strength ratio`() {
        val input = OrderBookWhaleWalls(
            pairSymbol = "BTC-USD",
            bidWalls = listOf(
                wall(OrderBookWallSide.BID, 94_000.0, 600_000.0),
                wall(OrderBookWallSide.BID, 95_200.0, 2_400_000.0),
                wall(OrderBookWallSide.BID, 93_500.0, 400_000.0),
                wall(OrderBookWallSide.BID, 94_800.0, 1_200_000.0)
            ),
            askWalls = listOf(
                wall(OrderBookWallSide.ASK, 98_400.0, 900_000.0),
                wall(OrderBookWallSide.ASK, 97_850.0, 1_900_000.0)
            ),
            totalBidDepthUsd = 4_600_000.0,
            totalAskDepthUsd = 2_800_000.0,
            bidDominancePercent = 62,
            askDominancePercent = 38,
            spotPriceUsd = 96_500.0,
            isLive = true,
            vsCurrency = "usd"
        )

        val overlay = ChartLiquidityWallsBuilder.fromWhaleWalls(input)

        assertEquals(3, overlay.bidWalls.size)
        assertEquals(2, overlay.askWalls.size)
        assertEquals(95_200.0, overlay.strongestBid!!.price, 0.001)
        assertEquals(97_850.0, overlay.strongestAsk!!.price, 0.001)

        assertEquals(0, overlay.bidWalls[0].rank)
        assertEquals(1.0f, overlay.bidWalls[0].strengthRatio, 0.001f)
        assertEquals(1, overlay.bidWalls[1].rank)
        assertTrue(overlay.bidWalls[1].strengthRatio in 0.35f..0.99f)
        assertEquals(2, overlay.bidWalls[2].rank)
        assertTrue(overlay.bidWalls[2].strengthRatio < overlay.bidWalls[1].strengthRatio)
        assertTrue(overlay.bidWalls[2].strengthRatio >= 0.35f)
        assertTrue(overlay.isLive)
        assertFalse(overlay.isLoading)
    }

    @Test
    fun `fromWhaleWalls falls back to strongest wall when wall list is empty`() {
        val fallbackBid = wall(OrderBookWallSide.BID, 3_360.0, 1_800_000.0)
        val input = OrderBookWhaleWalls(
            pairSymbol = "ETH-USD",
            bidWalls = emptyList(),
            askWalls = emptyList(),
            totalBidDepthUsd = 1_800_000.0,
            totalAskDepthUsd = 0.0,
            bidDominancePercent = 100,
            askDominancePercent = 0,
            spotPriceUsd = 3_420.0,
            isLive = true,
            strongestBidWall = fallbackBid,
            strongestAskWall = null,
            vsCurrency = "usd"
        )

        val overlay = ChartLiquidityWallsBuilder.fromWhaleWalls(input)

        assertEquals(1, overlay.bidWalls.size)
        assertEquals(3_360.0, overlay.strongestBid!!.price, 0.001)
        assertNull(overlay.strongestAsk)
        assertTrue(overlay.hasWalls)
    }

    @Test
    fun `filterVisible strictly includes only levels inside visible price range`() {
        val overlay = ChartLiquidityWallsOverlay(
            bidWalls = listOf(
                ChartWallLevel(OrderBookWallSide.BID, 90_000.0, "$90,000", 2_000_000.0, "$2.0M", 1.0f, 0),
                ChartWallLevel(OrderBookWallSide.BID, 95_000.0, "$95,000", 1_500_000.0, "$1.5M", 0.8f, 1)
            ),
            askWalls = listOf(
                ChartWallLevel(OrderBookWallSide.ASK, 97_500.0, "$97,500", 1_900_000.0, "$1.9M", 1.0f, 0),
                ChartWallLevel(OrderBookWallSide.ASK, 105_000.0, "$105,000", 1_100_000.0, "$1.1M", 0.7f, 1)
            )
        )

        val visible = ChartLiquidityWallsBuilder.filterVisible(
            overlay = overlay,
            minVisiblePrice = 94_000.0,
            maxVisiblePrice = 99_000.0
        )

        assertEquals(listOf(97_500.0, 95_000.0), visible.map { it.price })
        assertTrue(ChartLiquidityWallsBuilder.filterVisible(overlay, 99_000.0, 94_000.0).isEmpty())
    }

    @Test
    fun `resolveBadgeLayout prevents badge overlap while prioritizing strongest wall`() {
        val primaryBid = ChartWallLevel(OrderBookWallSide.BID, 95_200.0, "$95,200", 2_400_000.0, "$2.4M", 1.0f, 0)
        val secondaryBid = ChartWallLevel(OrderBookWallSide.BID, 95_100.0, "$95,100", 1_100_000.0, "$1.1M", 0.6f, 1)
        val tertiaryBid = ChartWallLevel(OrderBookWallSide.BID, 95_090.0, "$95,090", 600_000.0, "$600K", 0.4f, 2)

        val placements = ChartLiquidityWallsBuilder.resolveBadgeLayout(
            entries = listOf(
                WallBadgeInput(primaryBid, lineY = 120f),
                WallBadgeInput(secondaryBid, lineY = 126f),
                WallBadgeInput(tertiaryBid, lineY = 124f)
            ),
            minY = 20f,
            maxY = 260f,
            minSpacingPx = 20f
        )

        val shown = placements.filter { it.showBadge }
        val primaryPlacement = placements.first { it.wall == primaryBid }
        assertTrue(primaryPlacement.showBadge)
        assertEquals(120f, primaryPlacement.badgeCenterY, 0.001f)

        for (i in shown.indices) {
            for (j in i + 1 until shown.size) {
                assertTrue(abs(shown[i].badgeCenterY - shown[j].badgeCenterY) >= 19.9f)
            }
        }
        assertEquals(primaryBid, placements.last().wall)
    }

    @Test
    fun `technical indicator calculator ignores WALLS overlay safely`() {
        val result = ChartTechnicalIndicatorCalculator.calculate(
            prices = listOf(100.0, 102.0, 104.0, 103.0),
            indicator = ChartOverlayIndicator.WALLS,
            config = ChartIndicatorConfig()
        )
        assertNull(result)
    }
}
