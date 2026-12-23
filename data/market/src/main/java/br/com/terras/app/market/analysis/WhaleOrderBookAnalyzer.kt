package br.com.terras.app.market.analysis

import br.com.terras.app.common.onchain.OrderBookDepthPoint
import br.com.terras.app.common.onchain.OrderBookWallSide
import br.com.terras.app.common.onchain.OrderBookWhaleWall
import br.com.terras.app.common.onchain.OrderBookWhaleWalls
import br.com.terras.app.market.model.OrderBookEntryVO
import br.com.terras.app.market.model.OrderBookSnapshotVO
import kotlin.math.roundToInt

/**
 * Pure JVM analyzer that derives:
 * - Full Bid/Ask cumulative Liquidity Depth curves (for the Market Depth mountain chart)
 * - Institutional Whale Walls (anomalous liquidity spikes above the selected USD threshold)
 * - Strongest Bid support & Ask resistance clusters
 * directly from an existing Coinbase [OrderBookSnapshotVO] with zero extra network calls.
 */
object WhaleOrderBookAnalyzer {

    private const val MIN_ANOMALOUS_MEDIAN_MULTIPLE = 1.4
    private const val AUTO_WALL_MEDIAN_MULTIPLE = 1.8
    private const val MAX_WALLS_PER_SIDE = 3

    fun analyze(
        snapshot: OrderBookSnapshotVO,
        spotPriceUsd: Double,
        minThresholdUsd: Double = 0.0
    ): OrderBookWhaleWalls {
        val referenceSpot = resolveSpotPrice(snapshot, spotPriceUsd)
        val spotFormatted = snapshot.bids.firstOrNull()?.priceFormatted
            ?: snapshot.asks.firstOrNull()?.priceFormatted
            ?: ""

        val bidNotionals = snapshot.bids.map { it to (it.price * it.size).coerceAtLeast(0.0) }
        val askNotionals = snapshot.asks.map { it to (it.price * it.size).coerceAtLeast(0.0) }

        val totalBidUsd = bidNotionals.sumOf { it.second }
        val totalAskUsd = askNotionals.sumOf { it.second }
        val totalDepth = totalBidUsd + totalAskUsd
        val bidDominance = if (totalDepth > 0.0) {
            ((totalBidUsd / totalDepth) * 100.0).roundToInt().coerceIn(0, 100)
        } else {
            50
        }
        val askDominance = 100 - bidDominance

        val bidAnalysis = analyzeSide(
            side = OrderBookWallSide.BID,
            entriesWithNotional = bidNotionals,
            spotPriceUsd = referenceSpot,
            minThresholdUsd = minThresholdUsd
        )
        val askAnalysis = analyzeSide(
            side = OrderBookWallSide.ASK,
            entriesWithNotional = askNotionals,
            spotPriceUsd = referenceSpot,
            minThresholdUsd = minThresholdUsd
        )

        val nearBidDominance = computeDistanceWeightedBidDominance(
            bidDepthPoints = bidAnalysis.depthPointsFromSpot,
            askDepthPoints = askAnalysis.depthPointsFromSpot,
            fallbackDominance = bidDominance
        )
        val spreadPercent = computeSpreadPercent(snapshot)

        return OrderBookWhaleWalls(
            pairSymbol = snapshot.pairSymbol,
            bidWalls = bidAnalysis.walls,
            askWalls = askAnalysis.walls,
            totalBidDepthUsd = totalBidUsd,
            totalAskDepthUsd = totalAskUsd,
            bidDominancePercent = bidDominance,
            askDominancePercent = askDominance,
            spotPriceUsd = referenceSpot,
            isLive = snapshot.isLive,
            spotPriceFormatted = spotFormatted,
            bidDepthPoints = bidAnalysis.depthPointsFromSpot.asReversed(),
            askDepthPoints = askAnalysis.depthPointsFromSpot,
            strongestBidWall = bidAnalysis.strongestWall,
            strongestAskWall = askAnalysis.strongestWall,
            vsCurrency = snapshot.vsCurrency,
            spreadPercent = spreadPercent,
            nearBidDominancePercent = nearBidDominance
        )
    }

    private data class SideAnalysis(
        val walls: List<OrderBookWhaleWall>,
        val strongestWall: OrderBookWhaleWall?,
        val depthPointsFromSpot: List<OrderBookDepthPoint>
    )

    private fun analyzeSide(
        side: OrderBookWallSide,
        entriesWithNotional: List<Pair<OrderBookEntryVO, Double>>,
        spotPriceUsd: Double,
        minThresholdUsd: Double
    ): SideAnalysis {
        if (entriesWithNotional.isEmpty()) {
            return SideAnalysis(emptyList(), null, emptyList())
        }

        val positiveNotionals = entriesWithNotional.map { it.second }.filter { it > 0.0 }.sorted()
        val median = computeMedian(positiveNotionals).coerceAtLeast(1.0)

        val allLevels = entriesWithNotional.map { (entry, notional) ->
            val multiple = notional / median
            val distancePct = if (spotPriceUsd > 0.0) {
                ((entry.price - spotPriceUsd) / spotPriceUsd) * 100.0
            } else {
                0.0
            }
            OrderBookWhaleWall(
                side = side,
                price = entry.price,
                priceFormatted = entry.priceFormatted,
                size = entry.size,
                sizeFormatted = entry.sizeFormatted,
                notionalUsd = notional,
                distancePercentFromSpot = distancePct,
                medianMultiple = multiple
            )
        }

        val selectedWalls = if (minThresholdUsd > 0.0) {
            val qualifying = allLevels.filter { it.notionalUsd >= minThresholdUsd }
            val anomalous = qualifying.filter { it.medianMultiple >= MIN_ANOMALOUS_MEDIAN_MULTIPLE }
            (if (anomalous.isNotEmpty()) anomalous else qualifying)
                .sortedByDescending { it.notionalUsd }
                .take(MAX_WALLS_PER_SIDE)
        } else {
            allLevels
                .filter { it.notionalUsd > 0.0 && it.medianMultiple >= AUTO_WALL_MEDIAN_MULTIPLE }
                .sortedByDescending { it.notionalUsd }
                .take(MAX_WALLS_PER_SIDE)
        }

        val wallPriceKeys = selectedWalls.map { it.price }.toSet()
        val strongest = selectedWalls.firstOrNull()
            ?: allLevels.maxByOrNull { it.notionalUsd }

        var runningCumulativeUsd = 0.0
        val depthPointsFromSpot = allLevels.map { level ->
            runningCumulativeUsd += level.notionalUsd
            OrderBookDepthPoint(
                side = side,
                price = level.price,
                priceFormatted = level.priceFormatted,
                levelNotionalUsd = level.notionalUsd,
                cumulativeUsd = runningCumulativeUsd,
                distancePercentFromSpot = level.distancePercentFromSpot,
                medianMultiple = level.medianMultiple,
                isWhaleWall = level.price in wallPriceKeys
            )
        }

        return SideAnalysis(
            walls = selectedWalls,
            strongestWall = strongest,
            depthPointsFromSpot = depthPointsFromSpot
        )
    }

    private fun resolveSpotPrice(snapshot: OrderBookSnapshotVO, spotPriceUsd: Double): Double {
        val bestBid = snapshot.bids.firstOrNull()?.price ?: 0.0
        val bestAsk = snapshot.asks.firstOrNull()?.price ?: 0.0
        if (bestBid > 0.0 && bestAsk > 0.0) {
            return (bestBid + bestAsk) / 2.0
        }
        return spotPriceUsd.takeIf { it.isFinite() && it > 0.0 } ?: maxOf(bestBid, bestAsk)
    }

    private fun computeSpreadPercent(snapshot: OrderBookSnapshotVO): Double? {
        val bestBid = snapshot.bids.firstOrNull()?.price ?: return null
        val bestAsk = snapshot.asks.firstOrNull()?.price ?: return null
        if (!bestBid.isFinite() || !bestAsk.isFinite() || bestBid <= 0.0 || bestAsk <= 0.0 || bestAsk < bestBid) {
            return null
        }
        val mid = (bestBid + bestAsk) / 2.0
        if (mid <= 0.0) return null
        return ((bestAsk - bestBid) / mid) * 100.0
    }

    private fun computeDistanceWeightedBidDominance(
        bidDepthPoints: List<OrderBookDepthPoint>,
        askDepthPoints: List<OrderBookDepthPoint>,
        fallbackDominance: Int
    ): Int {
        var weightedBid = 0.0
        var weightedAsk = 0.0
        for (pt in bidDepthPoints) {
            val absDist = kotlin.math.abs(pt.distancePercentFromSpot)
            if (absDist <= NEAR_BOOK_WINDOW_PCT && pt.levelNotionalUsd > 0.0) {
                weightedBid += pt.levelNotionalUsd / (1.0 + absDist * NEAR_BOOK_DECAY_FACTOR)
            }
        }
        for (pt in askDepthPoints) {
            val absDist = kotlin.math.abs(pt.distancePercentFromSpot)
            if (absDist <= NEAR_BOOK_WINDOW_PCT && pt.levelNotionalUsd > 0.0) {
                weightedAsk += pt.levelNotionalUsd / (1.0 + absDist * NEAR_BOOK_DECAY_FACTOR)
            }
        }
        val totalWeighted = weightedBid + weightedAsk
        if (totalWeighted <= 0.0) return fallbackDominance
        return ((weightedBid / totalWeighted) * 100.0).roundToInt().coerceIn(0, 100)
    }

    private const val NEAR_BOOK_WINDOW_PCT = 2.0
    private const val NEAR_BOOK_DECAY_FACTOR = 1.5

    private fun computeMedian(sorted: List<Double>): Double {
        if (sorted.isEmpty()) return 0.0
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 0) {
            (sorted[mid - 1] + sorted[mid]) / 2.0
        } else {
            sorted[mid]
        }
    }
}
