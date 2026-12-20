package br.com.terras.app.coins.detail.domain

import androidx.compose.runtime.Immutable
import br.com.terras.app.market.analysis.WhaleOrderBookAnalyzer
import br.com.terras.app.market.model.OrderBookDeepLevelVO
import br.com.terras.app.market.model.OrderBookSnapshotVO
import br.com.terras.app.common.onchain.OrderBookWallSide
import br.com.terras.app.common.onchain.OrderBookWhaleWall
import br.com.terras.app.common.onchain.OrderBookWhaleWalls
import br.com.terras.app.common.onchain.WhaleFlowCalculator
import java.util.Locale
import kotlin.math.abs

@Immutable
data class ChartWallLevel(
    val side: OrderBookWallSide,
    val price: Double,
    val priceFormatted: String,
    val notionalUsd: Double,
    val notionalFormatted: String,
    val strengthRatio: Float,
    val rank: Int,
    val distancePercentFromSpot: Double = 0.0,
    val distanceFormatted: String = "",
    val zoneIndex: Int = 0
)

@Immutable
data class ChartLiquidityWallsOverlay(
    val bidWalls: List<ChartWallLevel> = emptyList(),
    val askWalls: List<ChartWallLevel> = emptyList(),
    val strongestBid: ChartWallLevel? = null,
    val strongestAsk: ChartWallLevel? = null,
    val isLoading: Boolean = false,
    val isLive: Boolean = false,
    val vsCurrency: String = "usd",
    val zonePercents: List<Double> = ChartIndicatorConfig.DEFAULT_WALL_PERCENTS
) {
    val hasWalls: Boolean
        get() = bidWalls.isNotEmpty() || askWalls.isNotEmpty()

    val minWallPrice: Double?
        get() = (bidWalls + askWalls).minOfOrNull { it.price }

    val maxWallPrice: Double?
        get() = (bidWalls + askWalls).maxOfOrNull { it.price }
}

data class WallBadgeInput(
    val wall: ChartWallLevel,
    val lineY: Float
)

data class WallBadgePlacement(
    val wall: ChartWallLevel,
    val lineY: Float,
    val badgeCenterY: Float,
    val showBadge: Boolean
)

/**
 * Pure JVM builder and layout solver for the real-time Buy/Sell Liquidity Walls chart overlay.
 *
 * - Reads the full in-memory Level 2 book clusters ([OrderBookSnapshotVO.deepBids] / [OrderBookSnapshotVO.deepAsks]).
 * - Splits each side into 1 to 5 progressive, user-configurable distance zones (%)
 *   and picks the strongest real liquidity cluster inside each zone so lines stay well spaced.
 * - Normalizes visual strength ratio in [0.35f, 1.0f] per side and assigns rank #0 to the strongest wall.
 * - Resolves vertical badge collisions deterministically, prioritizing stronger walls.
 */
object ChartLiquidityWallsBuilder {

    const val DEFAULT_MAX_WALLS_PER_SIDE = 3
    private const val MIN_STRENGTH_RATIO = 0.35f
    private const val MAX_STRENGTH_RATIO = 1.0f
    private const val MAX_NUDGE_MULTIPLIER = 0.85f
    private const val MIN_INNER_DEADZONE_PERCENT = 0.15

    fun loading(
        vsCurrency: String = "usd",
        zonePercents: List<Double> = ChartIndicatorConfig.DEFAULT_WALL_PERCENTS
    ): ChartLiquidityWallsOverlay {
        return ChartLiquidityWallsOverlay(
            isLoading = true,
            isLive = false,
            vsCurrency = vsCurrency,
            zonePercents = normalizeZonePercents(zonePercents)
        )
    }

    fun fromDeepOrderBook(
        snapshot: OrderBookSnapshotVO,
        spotPrice: Double,
        zonePercents: List<Double> = ChartIndicatorConfig.DEFAULT_WALL_PERCENTS
    ): ChartLiquidityWallsOverlay {
        val sortedPercents = normalizeZonePercents(zonePercents)

        if (snapshot.deepBids.isEmpty() && snapshot.deepAsks.isEmpty()) {
            val fallback = WhaleOrderBookAnalyzer.analyze(
                snapshot = snapshot,
                spotPriceUsd = spotPrice
            )
            return fromWhaleWalls(
                walls = fallback,
                maxPerSide = sortedPercents.size,
                zonePercents = sortedPercents
            )
        }

        val referenceSpot = when {
            snapshot.midPrice.isFinite() && snapshot.midPrice > 0.0 -> snapshot.midPrice
            spotPrice.isFinite() && spotPrice > 0.0 -> spotPrice
            else -> snapshot.bids.firstOrNull()?.price ?: snapshot.asks.firstOrNull()?.price ?: 0.0
        }

        val bidWalls = selectZoneWallsForSide(
            side = OrderBookWallSide.BID,
            clusters = snapshot.deepBids,
            referenceSpot = referenceSpot,
            sortedPercents = sortedPercents,
            vsCurrency = snapshot.vsCurrency
        )
        val askWalls = selectZoneWallsForSide(
            side = OrderBookWallSide.ASK,
            clusters = snapshot.deepAsks,
            referenceSpot = referenceSpot,
            sortedPercents = sortedPercents,
            vsCurrency = snapshot.vsCurrency
        )

        return ChartLiquidityWallsOverlay(
            bidWalls = bidWalls,
            askWalls = askWalls,
            strongestBid = bidWalls.maxByOrNull { it.notionalUsd },
            strongestAsk = askWalls.maxByOrNull { it.notionalUsd },
            isLoading = false,
            isLive = snapshot.isLive,
            vsCurrency = snapshot.vsCurrency,
            zonePercents = sortedPercents
        )
    }

    fun fromWhaleWalls(
        walls: OrderBookWhaleWalls,
        maxPerSide: Int = DEFAULT_MAX_WALLS_PER_SIDE,
        zonePercents: List<Double> = ChartIndicatorConfig.DEFAULT_WALL_PERCENTS
    ): ChartLiquidityWallsOverlay {
        val normalizedPercents = normalizeZonePercents(zonePercents)
        val safeMax = maxPerSide.coerceIn(1, ChartIndicatorConfig.MAX_WALL_ZONES)
        val bids = buildSideLevelsFromWhales(
            rawWalls = walls.bidWalls,
            fallbackStrongest = walls.strongestBidWall,
            vsCurrency = walls.vsCurrency,
            maxPerSide = safeMax
        )
        val asks = buildSideLevelsFromWhales(
            rawWalls = walls.askWalls,
            fallbackStrongest = walls.strongestAskWall,
            vsCurrency = walls.vsCurrency,
            maxPerSide = safeMax
        )

        return ChartLiquidityWallsOverlay(
            bidWalls = bids,
            askWalls = asks,
            strongestBid = bids.maxByOrNull { it.notionalUsd },
            strongestAsk = asks.maxByOrNull { it.notionalUsd },
            isLoading = false,
            isLive = walls.isLive,
            vsCurrency = walls.vsCurrency,
            zonePercents = normalizedPercents
        )
    }

    fun filterVisible(
        overlay: ChartLiquidityWallsOverlay,
        minVisiblePrice: Double,
        maxVisiblePrice: Double
    ): List<ChartWallLevel> {
        if (!minVisiblePrice.isFinite() || !maxVisiblePrice.isFinite() || maxVisiblePrice <= minVisiblePrice) {
            return emptyList()
        }
        val visibleAsks = overlay.askWalls.filter { wall ->
            wall.price.isFinite() && wall.price in minVisiblePrice..maxVisiblePrice
        }
        val visibleBids = overlay.bidWalls.filter { wall ->
            wall.price.isFinite() && wall.price in minVisiblePrice..maxVisiblePrice
        }
        return visibleAsks + visibleBids
    }

    fun resolveBadgeLayout(
        entries: List<WallBadgeInput>,
        minY: Float,
        maxY: Float,
        minSpacingPx: Float
    ): List<WallBadgePlacement> {
        if (entries.isEmpty()) return emptyList()
        val safeMinY = minOf(minY, maxY)
        val safeMaxY = maxOf(minY, maxY)
        val spacing = minSpacingPx.coerceAtLeast(1f)
        val maxNudgePx = spacing * MAX_NUDGE_MULTIPLIER

        // Process strongest walls first so primary support/resistance always claims its ideal badge slot.
        val prioritized = entries.sortedWith(
            compareBy<WallBadgeInput> { it.wall.rank }
                .thenByDescending { it.wall.notionalUsd }
                .thenBy { it.lineY }
        )

        val placedBadgeYs = ArrayList<Float>(prioritized.size)
        val placements = ArrayList<WallBadgePlacement>(prioritized.size)

        prioritized.forEach { input ->
            val idealY = input.lineY.coerceIn(safeMinY, safeMaxY)
            if (isSlotClear(idealY, placedBadgeYs, spacing)) {
                placedBadgeYs.add(idealY)
                placements.add(
                    WallBadgePlacement(
                        wall = input.wall,
                        lineY = input.lineY,
                        badgeCenterY = idealY,
                        showBadge = true
                    )
                )
            } else {
                val nudgedY = findNearestClearSlot(
                    idealY = idealY,
                    placedYs = placedBadgeYs,
                    minY = safeMinY,
                    maxY = safeMaxY,
                    spacing = spacing,
                    maxNudgePx = maxNudgePx
                )
                if (nudgedY != null) {
                    placedBadgeYs.add(nudgedY)
                    placements.add(
                        WallBadgePlacement(
                            wall = input.wall,
                            lineY = input.lineY,
                            badgeCenterY = nudgedY,
                            showBadge = true
                        )
                    )
                } else {
                    // Chart is heavily compressed: still render the horizontal line, omit only overlapping badge text.
                    placements.add(
                        WallBadgePlacement(
                            wall = input.wall,
                            lineY = input.lineY,
                            badgeCenterY = idealY,
                            showBadge = false
                        )
                    )
                }
            }
        }

        // Return secondary walls first so primary walls paint cleanly on top.
        return placements.sortedWith(
            compareByDescending<WallBadgePlacement> { it.wall.rank }
                .thenBy { it.wall.notionalUsd }
        )
    }

    fun formatWallDistancePercent(distancePercent: Double): String {
        if (!distancePercent.isFinite()) return ""
        val sign = if (distancePercent >= 0.0) "+" else "-"
        val magnitude = abs(distancePercent)
        val formatted = if (magnitude >= 10.0) {
            String.format(Locale.US, "%.0f", magnitude)
        } else {
            String.format(Locale.US, "%.1f", magnitude)
        }
        return "$sign$formatted%"
    }

    private fun normalizeZonePercents(zonePercents: List<Double>): List<Double> {
        val cleaned = zonePercents
            .asSequence()
            .filter { it.isFinite() }
            .map {
                it.coerceIn(
                    ChartIndicatorConfig.MIN_WALL_PERCENT,
                    ChartIndicatorConfig.MAX_WALL_PERCENT
                )
            }
            .distinct()
            .sorted()
            .take(ChartIndicatorConfig.MAX_WALL_ZONES)
            .toList()
        return cleaned.ifEmpty { ChartIndicatorConfig.DEFAULT_WALL_PERCENTS }
    }

    private fun selectZoneWallsForSide(
        side: OrderBookWallSide,
        clusters: List<OrderBookDeepLevelVO>,
        referenceSpot: Double,
        sortedPercents: List<Double>,
        vsCurrency: String
    ): List<ChartWallLevel> {
        if (clusters.isEmpty() || sortedPercents.isEmpty()) return emptyList()

        val validClusters = clusters.filter { cluster ->
            cluster.price.isFinite() &&
                cluster.price > 0.0 &&
                cluster.notional.isFinite() &&
                cluster.notional > 0.0 &&
                when (side) {
                    OrderBookWallSide.BID -> referenceSpot <= 0.0 || cluster.price < referenceSpot
                    OrderBookWallSide.ASK -> referenceSpot <= 0.0 || cluster.price > referenceSpot
                }
        }
        if (validClusters.isEmpty()) return emptyList()

        val firstBound = sortedPercents.first()
        val innerDeadZone = minOf(MIN_INNER_DEADZONE_PERCENT, firstBound * 0.25)
        val zoneRanges = sortedPercents.mapIndexed { index, upper ->
            val lowerBound = if (index == 0) innerDeadZone else sortedPercents[index - 1]
            lowerBound to upper
        }

        data class ZonePick(
            val zoneIndex: Int,
            val cluster: OrderBookDeepLevelVO,
            val signedDistPct: Double
        )

        val picked = ArrayList<ZonePick>(zoneRanges.size)
        zoneRanges.forEachIndexed { zoneIndex, (minDist, maxDist) ->
            val inZone = validClusters.filter { cluster ->
                val signedPct = computeSignedDistancePct(cluster, referenceSpot, side)
                val absPct = abs(signedPct)
                if (zoneIndex == 0) {
                    absPct >= minDist && absPct <= maxDist
                } else {
                    absPct > minDist && absPct <= maxDist
                }
            }
            val winner = inZone.maxByOrNull { it.notional }
            if (winner != null) {
                picked.add(
                    ZonePick(
                        zoneIndex = zoneIndex,
                        cluster = winner,
                        signedDistPct = computeSignedDistancePct(winner, referenceSpot, side)
                    )
                )
            }
        }

        // If the inner dead-zone skipped everything in zone 0 on a tight book, fall back to closest strongest cluster <= firstBound.
        if (picked.none { it.zoneIndex == 0 }) {
            val tightZone0 = validClusters
                .filter { abs(computeSignedDistancePct(it, referenceSpot, side)) <= firstBound }
                .maxByOrNull { it.notional }
            if (tightZone0 != null) {
                picked.add(
                    0,
                    ZonePick(
                        zoneIndex = 0,
                        cluster = tightZone0,
                        signedDistPct = computeSignedDistancePct(tightZone0, referenceSpot, side)
                    )
                )
            }
        }

        if (picked.isEmpty()) return emptyList()

        val maxNotional = picked.maxOf { it.cluster.notional }.coerceAtLeast(1.0)
        val rankByZone = picked
            .sortedByDescending { it.cluster.notional }
            .mapIndexed { rank, item -> item.zoneIndex to rank }
            .toMap()

        return picked
            .sortedBy { it.zoneIndex }
            .map { item ->
                val normalized = (item.cluster.notional / maxNotional).toFloat().coerceIn(0f, 1f)
                val strength = (MIN_STRENGTH_RATIO + (MAX_STRENGTH_RATIO - MIN_STRENGTH_RATIO) * normalized)
                    .coerceIn(MIN_STRENGTH_RATIO, MAX_STRENGTH_RATIO)
                ChartWallLevel(
                    side = side,
                    price = item.cluster.price,
                    priceFormatted = item.cluster.priceFormatted,
                    notionalUsd = item.cluster.notional,
                    notionalFormatted = WhaleFlowCalculator.formatCompactCurrency(
                        amount = item.cluster.notional,
                        vsCurrency = vsCurrency
                    ),
                    strengthRatio = strength,
                    rank = rankByZone[item.zoneIndex] ?: item.zoneIndex,
                    distancePercentFromSpot = item.signedDistPct,
                    distanceFormatted = formatWallDistancePercent(item.signedDistPct),
                    zoneIndex = item.zoneIndex
                )
            }
    }

    private fun computeSignedDistancePct(
        cluster: OrderBookDeepLevelVO,
        referenceSpot: Double,
        side: OrderBookWallSide
    ): Double {
        val raw = if (cluster.distancePercentFromSpot.isFinite() && cluster.distancePercentFromSpot != 0.0) {
            cluster.distancePercentFromSpot
        } else if (referenceSpot > 0.0) {
            ((cluster.price - referenceSpot) / referenceSpot) * 100.0
        } else {
            0.0
        }
        return when (side) {
            OrderBookWallSide.BID -> -abs(raw)
            OrderBookWallSide.ASK -> abs(raw)
        }
    }

    private fun buildSideLevelsFromWhales(
        rawWalls: List<OrderBookWhaleWall>,
        fallbackStrongest: OrderBookWhaleWall?,
        vsCurrency: String,
        maxPerSide: Int
    ): List<ChartWallLevel> {
        val source = rawWalls
            .ifEmpty { listOfNotNull(fallbackStrongest) }
            .filter { it.price.isFinite() && it.price > 0.0 && it.notionalUsd.isFinite() && it.notionalUsd > 0.0 }
            .distinctBy { it.price }
            .sortedByDescending { it.notionalUsd }
            .take(maxPerSide)

        if (source.isEmpty()) return emptyList()

        val maxNotional = source.first().notionalUsd.coerceAtLeast(1.0)
        return source.mapIndexed { index, wall ->
            val normalized = (wall.notionalUsd / maxNotional).toFloat().coerceIn(0f, 1f)
            val strength = (MIN_STRENGTH_RATIO + (MAX_STRENGTH_RATIO - MIN_STRENGTH_RATIO) * normalized)
                .coerceIn(MIN_STRENGTH_RATIO, MAX_STRENGTH_RATIO)
            val signedDist = when (wall.side) {
                OrderBookWallSide.BID -> -abs(wall.distancePercentFromSpot)
                OrderBookWallSide.ASK -> abs(wall.distancePercentFromSpot)
            }
            ChartWallLevel(
                side = wall.side,
                price = wall.price,
                priceFormatted = wall.priceFormatted,
                notionalUsd = wall.notionalUsd,
                notionalFormatted = WhaleFlowCalculator.formatCompactCurrency(
                    amount = wall.notionalUsd,
                    vsCurrency = vsCurrency
                ),
                strengthRatio = strength,
                rank = index,
                distancePercentFromSpot = signedDist,
                distanceFormatted = formatWallDistancePercent(signedDist),
                zoneIndex = index
            )
        }
    }

    private fun isSlotClear(candidateY: Float, placedYs: List<Float>, spacing: Float): Boolean {
        for (placedY in placedYs) {
            if (abs(candidateY - placedY) < spacing) return false
        }
        return true
    }

    private fun findNearestClearSlot(
        idealY: Float,
        placedYs: List<Float>,
        minY: Float,
        maxY: Float,
        spacing: Float,
        maxNudgePx: Float
    ): Float? {
        val candidates = ArrayList<Float>(placedYs.size * 2)
        for (placedY in placedYs) {
            val above = placedY - spacing
            if (above in minY..maxY && abs(above - idealY) <= maxNudgePx) {
                candidates.add(above)
            }
            val below = placedY + spacing
            if (below in minY..maxY && abs(below - idealY) <= maxNudgePx) {
                candidates.add(below)
            }
        }
        return candidates
            .sortedBy { abs(it - idealY) }
            .firstOrNull { isSlotClear(it, placedYs, spacing) }
    }
}
