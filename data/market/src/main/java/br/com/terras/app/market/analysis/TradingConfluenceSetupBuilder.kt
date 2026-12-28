package br.com.terras.app.market.analysis

import br.com.terras.app.common.onchain.OrderBookWhaleWalls
import br.com.terras.app.market.network.LiveTradeFlowSnapshot
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

internal data class TechnicalContextSnapshot(
    val spotPrice: Double,
    val emaShort: Double,
    val emaLong: Double,
    val emaSpreadPct: Double,
    val rsiValue: Double,
    val vwapPrice: Double?,
    val vwapUpper: Double? = null,
    val vwapLower: Double? = null,
    val vwapDistancePct: Double?,
    val bollUpper: Double?,
    val bollMiddle: Double?,
    val bollLower: Double?,
    val bollPctB: Double?,
    val bollBandwidth: Double?,
    val keltnerUpper: Double? = null,
    val keltnerMiddle: Double? = null,
    val keltnerLower: Double? = null,
    val fibGoldenZoneLow: Double? = null,
    val fibGoldenZoneHigh: Double? = null,
    val atrValue: Double,
    val atrPercent: Double,
    val swingHigh: Double?,
    val swingLow: Double?,
    val marketRegime: MarketRegime,
    val higherTimeframeTrend: HigherTimeframeTrend = HigherTimeframeTrend.NEUTRAL
)

internal object TradingConfluenceSetupBuilder {

    private const val MIN_ACCEPTABLE_RR = 1.30
    private const val MIN_ACCEPTABLE_NET_RR = 1.10
    private const val ESTIMATED_ROUND_TRIP_FEE = 0.0020 // 0.10% entry + 0.10% exit
    private const val FEE_SAFE_TARGET_NET_RR = 1.25
    private const val NEARBY_WALL_TOLERANCE_PCT = 1.5
    private const val SQUEEZE_BANDWIDTH_THRESHOLD = 0.032
    private const val FIFTEEN_MIN_MIN_DELTA_MS = 12L * 60_000L
    private const val FIFTEEN_MIN_MAX_DELTA_MS = 18L * 60_000L
    private const val ONE_HOUR_BUCKET_MS = 60L * 60_000L
    private const val MIN_HTF_HOURLY_CANDLES = 24
    private const val MIN_FIB_SWING_CANDLES = 16
    private const val FIB_SWING_LOOKBACK_CANDLES = 60
    private const val FIB_GOLDEN_ZONE_TOLERANCE_PCT = 0.0010
    private const val FIB_CONFLUENCE_RANK_BONUS_PCT = 0.0025

    fun analyzeTechnicalContext(
        prices: List<Double>,
        highs: List<Double?>,
        lows: List<Double?>,
        volumes: List<Double>,
        timestamps: List<Long>,
        fallbackSpotPrice: Double
    ): TechnicalContextSnapshot {
        val cleanPairs = prices.mapIndexedNotNull { idx, close ->
            if (!close.isFinite() || close <= 0.0) null else idx to close
        }
        val spot = fallbackSpotPrice.takeIf { it.isFinite() && it > 0.0 }
            ?: cleanPairs.lastOrNull()?.second
            ?: 0.0

        if (cleanPairs.isEmpty() || spot <= 0.0) {
            return TechnicalContextSnapshot(
                spotPrice = spot,
                emaShort = spot,
                emaLong = spot,
                emaSpreadPct = 0.0,
                rsiValue = 50.0,
                vwapPrice = null,
                vwapDistancePct = null,
                bollUpper = null,
                bollMiddle = null,
                bollLower = null,
                bollPctB = null,
                bollBandwidth = null,
                atrValue = spot * 0.015,
                atrPercent = 1.5,
                swingHigh = null,
                swingLow = null,
                marketRegime = MarketRegime.RANGING
            )
        }

        val cleanCloses = cleanPairs.map { it.second }
        val cleanHighs = cleanPairs.map { (idx, close) ->
            highs.getOrNull(idx)?.takeIf { it.isFinite() && it >= close } ?: close
        }
        val cleanLows = cleanPairs.map { (idx, close) ->
            lows.getOrNull(idx)?.takeIf { it.isFinite() && it > 0.0 && it <= close } ?: close
        }
        val cleanVolumes = cleanPairs.map { (idx, _) ->
            volumes.getOrNull(idx)?.takeIf { it.isFinite() && it > 0.0 } ?: 0.0
        }
        val cleanTimestamps = cleanPairs.map { (idx, _) ->
            timestamps.getOrNull(idx) ?: 0L
        }

        val shortPeriod = 9
        val longPeriod = if (cleanCloses.size >= 21) 21 else cleanCloses.size
        val emaShort = MarketTechnicalMath.calculateEma(cleanCloses, shortPeriod)
            .lastOrNull { it != null && it.isFinite() } ?: spot
        val emaLong = MarketTechnicalMath.calculateEma(cleanCloses, longPeriod)
            .lastOrNull { it != null && it.isFinite() } ?: spot
        val emaSpreadPct = if (emaLong > 0.0) ((emaShort - emaLong) / emaLong) * 100.0 else 0.0

        val rsiValue = MarketTechnicalMath.calculateRsiSeries(cleanCloses, 14)
            .lastOrNull { it != null && it.isFinite() }
            ?: 50.0

        val bollPeriod = if (cleanCloses.size >= 20) 20 else cleanCloses.size
        val boll = MarketTechnicalMath.calculateBollinger(cleanCloses, bollPeriod, 2.0)
        val bollUpper = boll.upper.lastOrNull { it != null && it.isFinite() }
        val bollMiddle = boll.middle.lastOrNull { it != null && it.isFinite() }
        val bollLower = boll.lower.lastOrNull { it != null && it.isFinite() }

        val hasSpread = bollUpper != null && bollLower != null && bollMiddle != null &&
            bollMiddle > 0.0 && bollUpper > bollLower + (spot * 1e-6)

        val bollPctB = if (hasSpread) {
            ((spot - bollLower!!) / (bollUpper!! - bollLower)).coerceIn(-0.3, 1.3)
        } else {
            null
        }
        val bollBandwidth = if (hasSpread) {
            (bollUpper!! - bollLower!!) / bollMiddle!!
        } else {
            null
        }

        val hasVolumes = cleanVolumes.any { it > 0.0 }
        val vwapResult = if (hasVolumes) {
            MarketTechnicalMath.calculateVwapSeries(
                prices = cleanCloses,
                volumes = cleanVolumes,
                highs = cleanHighs,
                lows = cleanLows,
                timestamps = cleanTimestamps.takeIf { it.any { ts -> ts > 0L } }
            )
        } else {
            null
        }
        val vwapPrice = vwapResult?.vwap?.lastOrNull { it != null && it.isFinite() && it > 0.0 }
        val vwapUpper = vwapResult?.upper?.lastOrNull { it != null && it.isFinite() && it > 0.0 }
        val vwapLower = vwapResult?.lower?.lastOrNull { it != null && it.isFinite() && it > 0.0 }
        val vwapDistancePct = vwapPrice?.let { ((spot - it) / it) * 100.0 }

        val keltnerResult = if (cleanCloses.size >= max(MarketTechnicalMath.DEFAULT_KELTNER_EMA_PERIOD, MarketTechnicalMath.DEFAULT_KELTNER_ATR_PERIOD)) {
            MarketTechnicalMath.calculateKeltnerChannel(
                closes = cleanCloses,
                highs = cleanHighs,
                lows = cleanLows,
                emaPeriod = MarketTechnicalMath.DEFAULT_KELTNER_EMA_PERIOD,
                atrPeriod = MarketTechnicalMath.DEFAULT_KELTNER_ATR_PERIOD,
                multiplier = MarketTechnicalMath.DEFAULT_KELTNER_MULTIPLIER
            )
        } else {
            null
        }
        val keltnerUpper = keltnerResult?.upper?.lastOrNull { it != null && it.isFinite() && it > 0.0 }
        val keltnerMiddle = keltnerResult?.middle?.lastOrNull { it != null && it.isFinite() && it > 0.0 }
        val keltnerLower = keltnerResult?.lower?.lastOrNull { it != null && it.isFinite() && it > 0.0 }

        val fibResult = if (cleanCloses.size >= MIN_FIB_SWING_CANDLES) {
            val fibLookback = min(FIB_SWING_LOOKBACK_CANDLES, cleanCloses.size)
            MarketTechnicalMath.calculateFibonacciRetracement(
                closes = cleanCloses,
                highs = cleanHighs,
                lows = cleanLows,
                startIndex = (cleanCloses.size - fibLookback).coerceAtLeast(0),
                endIndex = cleanCloses.lastIndex,
                visibleLevels = listOf(0.382, 0.618)
            )
        } else {
            null
        }
        val fibGoldenPrices = fibResult?.levels?.map { it.price }?.filter { it.isFinite() && it > 0.0 }.orEmpty()
        val fibGoldenZoneLow = fibGoldenPrices.minOrNull()?.takeIf { fibGoldenPrices.size >= 2 }
        val fibGoldenZoneHigh = fibGoldenPrices.maxOrNull()?.takeIf { fibGoldenPrices.size >= 2 }

        val atrValue = computeAtrValue(
            closes = cleanCloses,
            highs = cleanHighs,
            lows = cleanLows,
            spot = spot
        )
        val atrPercent = ((atrValue / spot) * 100.0).coerceIn(0.4, 8.0)

        val lookback = min(24, cleanCloses.size)
        val swingHigh = cleanHighs.takeLast(lookback).maxOrNull()
        val swingLow = cleanLows.takeLast(lookback).minOrNull()

        val historicalBandwidths = ArrayList<Double>(boll.middle.size)
        for (i in 0 until (boll.middle.size - 1)) {
            val u = boll.upper.getOrNull(i)
            val m = boll.middle.getOrNull(i)
            val l = boll.lower.getOrNull(i)
            if (u != null && m != null && l != null && u.isFinite() && m.isFinite() && l.isFinite() &&
                m > 0.0 && u > l + (spot * 1e-6)
            ) {
                historicalBandwidths.add((u - l) / m)
            }
        }
        val medianHistoricalBandwidth = if (historicalBandwidths.size >= 20) {
            historicalBandwidths.sort()
            val mid = historicalBandwidths.size / 2
            if (historicalBandwidths.size % 2 == 0) {
                (historicalBandwidths[mid - 1] + historicalBandwidths[mid]) / 2.0
            } else {
                historicalBandwidths[mid]
            }
        } else {
            null
        }

        val hasSeparateHighLow = cleanHighs.indices.any { idx ->
            cleanHighs[idx] > cleanCloses[idx] * 1.0001 || cleanLows[idx] < cleanCloses[idx] * 0.9999
        }
        val marketRegime = detectMarketRegime(
            spot = spot,
            emaShort = emaShort,
            emaLong = emaLong,
            emaSpreadPct = emaSpreadPct,
            vwapPrice = vwapPrice,
            bollBandwidth = bollBandwidth,
            hasValidVolatility = hasSpread,
            atrPercent = atrPercent,
            medianHistoricalBandwidth = medianHistoricalBandwidth,
            bollUpper = bollUpper,
            bollLower = bollLower,
            keltnerUpper = keltnerUpper.takeIf { hasSeparateHighLow },
            keltnerLower = keltnerLower.takeIf { hasSeparateHighLow }
        )

        val higherTimeframeTrend = evaluateHigherTimeframeTrend(
            closes = cleanCloses,
            timestamps = cleanTimestamps
        )

        return TechnicalContextSnapshot(
            spotPrice = spot,
            emaShort = emaShort,
            emaLong = emaLong,
            emaSpreadPct = emaSpreadPct,
            rsiValue = rsiValue,
            vwapPrice = vwapPrice,
            vwapUpper = vwapUpper,
            vwapLower = vwapLower,
            vwapDistancePct = vwapDistancePct,
            bollUpper = bollUpper,
            bollMiddle = bollMiddle,
            bollLower = bollLower,
            bollPctB = bollPctB,
            bollBandwidth = bollBandwidth,
            keltnerUpper = keltnerUpper,
            keltnerMiddle = keltnerMiddle,
            keltnerLower = keltnerLower,
            fibGoldenZoneLow = fibGoldenZoneLow,
            fibGoldenZoneHigh = fibGoldenZoneHigh,
            atrValue = atrValue,
            atrPercent = atrPercent,
            swingHigh = swingHigh,
            swingLow = swingLow,
            marketRegime = marketRegime,
            higherTimeframeTrend = higherTimeframeTrend
        )
    }

    /**
     * Derives a 1-hour higher-timeframe trend directly from the existing 15m candle history
     * (zero extra network calls). Activates only when confirmed 15m timestamps span >= 24 hours.
     */
    internal fun evaluateHigherTimeframeTrend(
        closes: List<Double>,
        timestamps: List<Long>
    ): HigherTimeframeTrend {
        if (closes.size < MIN_HTF_HOURLY_CANDLES * 4 || timestamps.size != closes.size) {
            return HigherTimeframeTrend.UNKNOWN
        }

        val timedPoints = closes.indices.mapNotNull { idx ->
            val ts = timestamps[idx]
            val c = closes[idx]
            if (ts > 0L && c.isFinite() && c > 0.0) ts to c else null
        }.sortedBy { it.first }

        if (timedPoints.size < MIN_HTF_HOURLY_CANDLES * 4) {
            return HigherTimeframeTrend.UNKNOWN
        }

        val deltas = ArrayList<Long>(timedPoints.size - 1)
        for (i in 1 until timedPoints.size) {
            val delta = timedPoints[i].first - timedPoints[i - 1].first
            if (delta > 0L) deltas.add(delta)
        }
        if (deltas.isEmpty()) return HigherTimeframeTrend.UNKNOWN
        deltas.sort()
        val medianDelta = deltas[deltas.size / 2]
        if (medianDelta !in FIFTEEN_MIN_MIN_DELTA_MS..FIFTEEN_MIN_MAX_DELTA_MS) {
            return HigherTimeframeTrend.UNKNOWN
        }

        // Resample 15m candles into chronological 1h buckets (taking last close per hour)
        // and drop a trailing incomplete forming hour (< 4 x 15m candles) to prevent intrahour repainting.
        val hourlyByBucket = LinkedHashMap<Long, Double>()
        val bucketCounts = LinkedHashMap<Long, Int>()
        for ((ts, close) in timedPoints) {
            val bucket = ts / ONE_HOUR_BUCKET_MS
            hourlyByBucket[bucket] = close
            bucketCounts[bucket] = (bucketCounts[bucket] ?: 0) + 1
        }
        val lastBucketKey = bucketCounts.keys.lastOrNull()
        if (lastBucketKey != null && (bucketCounts[lastBucketKey] ?: 0) < 4) {
            hourlyByBucket.remove(lastBucketKey)
        }
        val hourlyCloses = hourlyByBucket.values.toList()
        if (hourlyCloses.size < MIN_HTF_HOURLY_CANDLES) {
            return HigherTimeframeTrend.UNKNOWN
        }

        val htfFast = MarketTechnicalMath.calculateEma(hourlyCloses, 9)
            .lastOrNull { it != null && it.isFinite() } ?: return HigherTimeframeTrend.UNKNOWN
        val htfSlow = MarketTechnicalMath.calculateEma(hourlyCloses, 21)
            .lastOrNull { it != null && it.isFinite() } ?: return HigherTimeframeTrend.UNKNOWN
        if (htfSlow <= 0.0) return HigherTimeframeTrend.UNKNOWN

        val latest = hourlyCloses.last()
        val spreadPct = ((htfFast - htfSlow) / htfSlow) * 100.0
        return when {
            (spreadPct >= 0.25 && latest >= htfSlow) || (spreadPct >= 0.50 && htfFast > htfSlow) ->
                HigherTimeframeTrend.BULLISH
            (spreadPct <= -0.25 && latest <= htfSlow) || (spreadPct <= -0.50 && htfFast < htfSlow) ->
                HigherTimeframeTrend.BEARISH
            else -> HigherTimeframeTrend.NEUTRAL
        }
    }

    internal fun computeAtrValue(
        closes: List<Double>,
        highs: List<Double>,
        lows: List<Double>,
        spot: Double
    ): Double {
        if (closes.size < 3) return spot * 0.015
        val period = 14
        val trueRanges = ArrayList<Double>(closes.size)
        val hasSeparateHighLow = highs.indices.any { idx ->
            highs[idx] > closes[idx] * 1.0001 || lows[idx] < closes[idx] * 0.9999
        }
        for (i in 1 until closes.size) {
            val prevClose = closes[i - 1]
            val tr = if (hasSeparateHighLow) {
                max(
                    highs[i] - lows[i],
                    max(abs(highs[i] - prevClose), abs(lows[i] - prevClose))
                )
            } else {
                abs(closes[i] - prevClose) * 1.35
            }
            if (tr.isFinite() && tr > 0.0) {
                trueRanges.add(tr)
            }
        }
        val rawAtr = when {
            trueRanges.isEmpty() -> spot * 0.015
            trueRanges.size <= period -> trueRanges.average()
            else -> {
                var rma = trueRanges.take(period).average()
                for (i in period until trueRanges.size) {
                    rma = ((rma * (period - 1)) + trueRanges[i]) / period
                }
                rma
            }
        }
        return rawAtr.coerceIn(spot * 0.004, spot * 0.08)
    }

    internal fun detectMarketRegime(
        spot: Double,
        emaShort: Double,
        emaLong: Double,
        emaSpreadPct: Double,
        vwapPrice: Double?,
        bollBandwidth: Double?,
        hasValidVolatility: Boolean,
        atrPercent: Double = 1.0,
        medianHistoricalBandwidth: Double? = null,
        bollUpper: Double? = null,
        bollLower: Double? = null,
        keltnerUpper: Double? = null,
        keltnerLower: Double? = null
    ): MarketRegime {
        if (hasValidVolatility && bollBandwidth != null) {
            val hasKeltnerBounds = bollUpper != null && bollLower != null &&
                keltnerUpper != null && keltnerLower != null &&
                bollUpper.isFinite() && bollLower.isFinite() &&
                keltnerUpper.isFinite() && keltnerLower.isFinite() &&
                keltnerUpper > keltnerLower
            val isSqueeze = when {
                // Classic TTM Squeeze: Bollinger Bands compressed inside the Keltner Channel
                hasKeltnerBounds -> bollUpper!! <= keltnerUpper!! && bollLower!! >= keltnerLower!!
                medianHistoricalBandwidth != null && medianHistoricalBandwidth > 0.0 &&
                    medianHistoricalBandwidth < SQUEEZE_BANDWIDTH_THRESHOLD ->
                    // Low-volatility assets (e.g. BTC) must compress relative to their own baseline
                    bollBandwidth <= min(SQUEEZE_BANDWIDTH_THRESHOLD, medianHistoricalBandwidth * 0.78)
                else -> bollBandwidth <= SQUEEZE_BANDWIDTH_THRESHOLD
            }
            if (isSqueeze) {
                return MarketRegime.SQUEEZE_BREAKOUT
            }
        }
        val trendThreshold = (atrPercent * 0.35).coerceIn(0.45, 0.90)
        val strongTrendThreshold = (trendThreshold * 2.0).coerceIn(0.90, 1.80)
        val aboveVwapOrNoVwap = vwapPrice == null || spot >= vwapPrice * 0.997
        val belowVwapOrNoVwap = vwapPrice == null || spot <= vwapPrice * 1.003
        return when {
            emaSpreadPct >= trendThreshold && spot >= emaLong && aboveVwapOrNoVwap -> MarketRegime.TRENDING_UP
            emaSpreadPct <= -trendThreshold && spot <= emaLong && belowVwapOrNoVwap -> MarketRegime.TRENDING_DOWN
            abs(emaSpreadPct) >= strongTrendThreshold && emaShort > emaLong -> MarketRegime.TRENDING_UP
            abs(emaSpreadPct) >= strongTrendThreshold && emaShort < emaLong -> MarketRegime.TRENDING_DOWN
            else -> MarketRegime.RANGING
        }
    }

    fun detectSmartAlerts(
        tech: TechnicalContextSnapshot,
        orderBookWalls: OrderBookWhaleWalls?,
        orderBookScore: Int,
        orderBookAvailable: Boolean,
        executedFlowScore: Int,
        executedFlowAvailable: Boolean,
        tradeFlow: LiveTradeFlowSnapshot,
        preliminaryScore: Int,
        includeOverextended: Boolean = true
    ): List<ConfluenceSmartAlert> {
        val alerts = mutableListOf<ConfluenceSmartAlert>()

        if (orderBookAvailable && executedFlowAvailable) {
            val whaleSellingHard = tradeFlow.whaleCvdUsd < 0.0 && executedFlowScore <= -22
            val whaleBuyingHard = tradeFlow.whaleCvdUsd > 0.0 && executedFlowScore >= 22
            if (orderBookScore >= 25 && whaleSellingHard) {
                alerts.add(ConfluenceSmartAlert.SPOOFING_RISK)
            } else if (orderBookScore <= -25 && whaleBuyingHard) {
                alerts.add(ConfluenceSmartAlert.SHORT_TRAP_RISK)
            }
        }

        if (executedFlowAvailable) {
            val nearSupport = (tech.bollPctB != null && tech.bollPctB <= 0.25) ||
                (orderBookWalls?.strongestBidWall?.let {
                    it.medianMultiple >= ANOMALOUS_WALL_MIN_MULTIPLE &&
                        abs(it.distancePercentFromSpot) <= NEARBY_WALL_TOLERANCE_PCT
                } == true)
            val nearResistance = (tech.bollPctB != null && tech.bollPctB >= 0.75) ||
                (orderBookWalls?.strongestAskWall?.let {
                    it.medianMultiple >= ANOMALOUS_WALL_MIN_MULTIPLE &&
                        abs(it.distancePercentFromSpot) <= NEARBY_WALL_TOLERANCE_PCT
                } == true)

            val whaleCvdThreshold = if (tradeFlow.whaleThresholdUsd.isFinite() && tradeFlow.whaleThresholdUsd > 0.0) {
                (tradeFlow.whaleThresholdUsd * 0.4).coerceIn(250.0, 5_000.0)
            } else {
                1_000.0
            }
            val retailCvdThreshold = (whaleCvdThreshold * 0.3).coerceIn(100.0, 1_500.0)

            val whaleBuyRetailSell = tradeFlow.whaleCvdUsd > whaleCvdThreshold && tradeFlow.retailCvdUsd < -retailCvdThreshold
            val whaleSellRetailBuy = tradeFlow.whaleCvdUsd < -whaleCvdThreshold && tradeFlow.retailCvdUsd > retailCvdThreshold

            if (nearSupport && whaleBuyRetailSell) {
                alerts.add(ConfluenceSmartAlert.BUY_ABSORPTION)
            } else if (nearResistance && whaleSellRetailBuy) {
                alerts.add(ConfluenceSmartAlert.SELL_ABSORPTION)
            }
        }

        if (includeOverextended) {
            alerts.addAll(
                detectOverextendedAlerts(
                    tech = tech,
                    orderBookWalls = orderBookWalls,
                    score = preliminaryScore
                )
            )
        }

        return alerts.distinct()
    }

    fun detectOverextendedAlerts(
        tech: TechnicalContextSnapshot,
        orderBookWalls: OrderBookWhaleWalls?,
        score: Int
    ): List<ConfluenceSmartAlert> {
        val alerts = mutableListOf<ConfluenceSmartAlert>()

        val doubleBandBreakUp = tech.bollUpper != null && tech.keltnerUpper != null &&
            tech.spotPrice > tech.bollUpper && tech.spotPrice > tech.keltnerUpper &&
            tech.rsiValue >= 68.0
        val stretchedUp = doubleBandBreakUp || (
            tech.rsiValue >= 71.0 &&
                ((tech.bollPctB != null && tech.bollPctB >= 0.88) ||
                    (tech.vwapDistancePct != null && tech.vwapDistancePct >= 2.2))
            )
        val pinnedUnderWall = orderBookWalls?.strongestAskWall?.let { wall ->
            abs(wall.distancePercentFromSpot) <= 0.85 && wall.medianMultiple >= ANOMALOUS_WALL_MIN_MULTIPLE
        } == true
        if (score >= 18 && (stretchedUp || (pinnedUnderWall && tech.rsiValue >= 64.0))) {
            alerts.add(ConfluenceSmartAlert.OVEREXTENDED_BUY)
        }

        val doubleBandBreakDown = tech.bollLower != null && tech.keltnerLower != null &&
            tech.spotPrice < tech.bollLower && tech.spotPrice < tech.keltnerLower &&
            tech.rsiValue <= 32.0
        val stretchedDown = doubleBandBreakDown || (
            tech.rsiValue <= 29.0 &&
                ((tech.bollPctB != null && tech.bollPctB <= 0.12) ||
                    (tech.vwapDistancePct != null && tech.vwapDistancePct <= -2.2))
            )
        val pinnedAboveWall = orderBookWalls?.strongestBidWall?.let { wall ->
            abs(wall.distancePercentFromSpot) <= 0.85 && wall.medianMultiple >= ANOMALOUS_WALL_MIN_MULTIPLE
        } == true
        if (score <= -18 && (stretchedDown || (pinnedAboveWall && tech.rsiValue <= 36.0))) {
            alerts.add(ConfluenceSmartAlert.OVEREXTENDED_SELL)
        }

        return alerts
    }

    private const val ANOMALOUS_WALL_MIN_MULTIPLE = 1.8

    fun buildEntryPlan(
        tech: TechnicalContextSnapshot,
        orderBookWalls: OrderBookWhaleWalls?,
        verdict: TradingVerdict,
        score: Int,
        activePillarCount: Int,
        hasConflict: Boolean,
        executedFlowScore: Int,
        smartAlerts: List<ConfluenceSmartAlert>
    ): TradingEntryPlan {
        val spot = tech.spotPrice
        if (spot <= 0.0 || activePillarCount < 2) {
            return TradingEntryPlan(
                spotPrice = spot.coerceAtLeast(0.0),
                marketRegime = tech.marketRegime,
                higherTimeframeTrend = tech.higherTimeframeTrend,
                atrPercent = tech.atrPercent,
                vwapPrice = tech.vwapPrice,
                smartAlerts = smartAlerts,
                setups = emptyList(),
                waitPriceTrigger = null,
                waitReason = ConfluenceWaitReason.INSUFFICIENT_DATA
            )
        }

        val supportAnchor = resolveSupportLevel(spot = spot, tech = tech, walls = orderBookWalls)
        val resistanceAnchor = resolveResistanceLevel(spot = spot, tech = tech, walls = orderBookWalls)

        val verdictContradictsScore = ((verdict == TradingVerdict.BUY || verdict == TradingVerdict.STRONG_BUY) && score < 10) ||
            ((verdict == TradingVerdict.SELL || verdict == TradingVerdict.STRONG_SELL) && score > -10)
        if (hasConflict || abs(score) < 10 || verdictContradictsScore) {
            val trigger = if (score >= 0) {
                supportAnchor.price
            } else {
                resistanceAnchor.price
            }
            return TradingEntryPlan(
                spotPrice = spot,
                marketRegime = tech.marketRegime,
                higherTimeframeTrend = tech.higherTimeframeTrend,
                atrPercent = tech.atrPercent,
                vwapPrice = tech.vwapPrice,
                smartAlerts = smartAlerts,
                setups = emptyList(),
                waitPriceTrigger = trigger,
                waitReason = if (hasConflict || verdictContradictsScore) {
                    ConfluenceWaitReason.CONFLICT_DETECTED
                } else {
                    ConfluenceWaitReason.LOW_RISK_REWARD
                }
            )
        }

        val isLongBias = verdict == TradingVerdict.BUY ||
            verdict == TradingVerdict.STRONG_BUY ||
            (verdict == TradingVerdict.NEUTRAL && score >= 10)

        val setups = if (isLongBias) {
            buildLongSetups(
                spot = spot,
                tech = tech,
                support = supportAnchor,
                resistance = resistanceAnchor,
                verdict = verdict,
                executedFlowScore = executedFlowScore,
                smartAlerts = smartAlerts
            )
        } else {
            buildShortSetups(
                spot = spot,
                tech = tech,
                support = supportAnchor,
                resistance = resistanceAnchor,
                verdict = verdict,
                executedFlowScore = executedFlowScore,
                smartAlerts = smartAlerts
            )
        }

        val allWait = setups.all { it.status == EntrySetupStatus.WAIT }
        val waitReason = when {
            allWait && (ConfluenceSmartAlert.OVEREXTENDED_BUY in smartAlerts || ConfluenceSmartAlert.OVEREXTENDED_SELL in smartAlerts) ->
                ConfluenceWaitReason.OVEREXTENDED_PRICE
            allWait -> ConfluenceWaitReason.LOW_RISK_REWARD
            else -> null
        }
        val recommended = setups.firstOrNull { it.isRecommended } ?: setups.firstOrNull()

        return TradingEntryPlan(
            spotPrice = spot,
            marketRegime = tech.marketRegime,
            higherTimeframeTrend = tech.higherTimeframeTrend,
            atrPercent = tech.atrPercent,
            vwapPrice = tech.vwapPrice,
            smartAlerts = smartAlerts,
            setups = setups,
            waitPriceTrigger = recommended?.entryTriggerPrice,
            waitReason = waitReason
        )
    }

    private data class AnchoredLevel(
        val price: Double,
        val anchor: EntrySetupAnchor
    )

    private fun adaptiveIntradayMaxDist(tech: TechnicalContextSnapshot): Double {
        val isHighVol = tech.atrPercent >= 2.2 || tech.marketRegime == MarketRegime.SQUEEZE_BREAKOUT
        val atrMultiple = if (isHighVol) 1.8 else 1.4
        val minPct = if (isHighVol) 2.0 else 1.2
        val maxPct = if (isHighVol) 5.0 else 3.0
        return (tech.atrPercent * atrMultiple).coerceIn(minPct, maxPct) / 100.0
    }

    private fun adaptiveMinCandidateGap(tech: TechnicalContextSnapshot): Double {
        return (tech.atrPercent * 0.30 / 100.0).coerceIn(0.0015, 0.0022)
    }

    private fun adaptiveMinPullbackGap(tech: TechnicalContextSnapshot): Double {
        return (tech.atrPercent * 0.45 / 100.0).coerceIn(0.0020, 0.0045)
    }

    internal fun isNearFibonacciGoldenZone(
        price: Double,
        tech: TechnicalContextSnapshot,
        spot: Double
    ): Boolean {
        val low = tech.fibGoldenZoneLow ?: return false
        val high = tech.fibGoldenZoneHigh ?: return false
        if (!price.isFinite() || spot <= 0.0 || low <= 0.0 || high < low) return false
        val tolerance = spot * FIB_GOLDEN_ZONE_TOLERANCE_PCT
        return price >= (low - tolerance) && price <= (high + tolerance)
    }

    private fun selectPreferredTechnicalCandidate(
        spot: Double,
        techCandidates: List<AnchoredLevel>,
        tech: TechnicalContextSnapshot
    ): AnchoredLevel? {
        if (techCandidates.isEmpty() || spot <= 0.0) return null
        return techCandidates.minByOrNull { candidate ->
            val distancePct = abs(spot - candidate.price) / spot
            val fibBonus = if (isNearFibonacciGoldenZone(candidate.price, tech, spot)) {
                FIB_CONFLUENCE_RANK_BONUS_PCT
            } else {
                0.0
            }
            distancePct - fibBonus
        }
    }

    private fun resolveSupportLevel(
        spot: Double,
        tech: TechnicalContextSnapshot,
        walls: OrderBookWhaleWalls?
    ): AnchoredLevel {
        val maxWallDist = adaptiveIntradayMaxDist(tech)
        val minCandidateGap = adaptiveMinCandidateGap(tech)
        val upperCandidateBound = spot * (1.0 - minCandidateGap)
        val minAllowedPrice = spot * (1.0 - maxWallDist)
        val maxTechPrice = spot * (1.0 - maxWallDist * 1.15)
        val isBullishTrendRegime =
            tech.marketRegime == MarketRegime.TRENDING_UP ||
                tech.marketRegime == MarketRegime.SQUEEZE_BREAKOUT
        val candidates = mutableListOf<AnchoredLevel>()

        walls?.strongestBidWall
            ?.takeIf { it.medianMultiple >= ANOMALOUS_WALL_MIN_MULTIPLE }
            ?.let { w ->
                if (w.price > 0.0 && w.price < upperCandidateBound && w.price >= minAllowedPrice) {
                    candidates.add(AnchoredLevel(w.price, EntrySetupAnchor.ORDER_BOOK_WALL))
                }
            }
        walls?.bidDepthPoints
            ?.asSequence()
            ?.filter { it.isWhaleWall }
            ?.map { it.price }
            ?.filter { it > 0.0 && it < upperCandidateBound && it >= minAllowedPrice }
            ?.maxOrNull()
            ?.let { candidates.add(AnchoredLevel(it, EntrySetupAnchor.ORDER_BOOK_WALL)) }

        tech.vwapPrice?.takeIf { it < upperCandidateBound && it >= maxTechPrice }?.let {
            candidates.add(AnchoredLevel(it, EntrySetupAnchor.VWAP))
        }
        tech.emaLong.takeIf { it > 0.0 && it < upperCandidateBound && it >= maxTechPrice }?.let {
            candidates.add(AnchoredLevel(it, EntrySetupAnchor.EMA_BAND))
        }
        tech.bollLower?.takeIf { it > 0.0 && it < upperCandidateBound && it >= maxTechPrice }?.let {
            candidates.add(AnchoredLevel(it, EntrySetupAnchor.BOLLINGER_BAND))
        }

        if (isBullishTrendRegime) {
            tech.emaShort.takeIf { it > 0.0 && it < upperCandidateBound && it >= maxTechPrice }?.let {
                candidates.add(AnchoredLevel(it, EntrySetupAnchor.EMA_FAST))
            }
            tech.keltnerMiddle?.takeIf { it > 0.0 && it < upperCandidateBound && it >= maxTechPrice }?.let {
                candidates.add(AnchoredLevel(it, EntrySetupAnchor.KELTNER_CHANNEL))
            }
            tech.keltnerLower?.takeIf { it > 0.0 && it < upperCandidateBound && it >= maxTechPrice }?.let {
                candidates.add(AnchoredLevel(it, EntrySetupAnchor.KELTNER_CHANNEL))
            }
            tech.bollMiddle?.takeIf { it > 0.0 && it < upperCandidateBound && it >= maxTechPrice }?.let {
                candidates.add(AnchoredLevel(it, EntrySetupAnchor.BOLLINGER_BAND))
            }
        } else {
            tech.vwapLower?.takeIf { it > 0.0 && it < upperCandidateBound && it >= maxTechPrice }?.let {
                candidates.add(AnchoredLevel(it, EntrySetupAnchor.VWAP))
            }
            tech.keltnerLower?.takeIf { it > 0.0 && it < upperCandidateBound && it >= maxTechPrice }?.let {
                candidates.add(AnchoredLevel(it, EntrySetupAnchor.KELTNER_CHANNEL))
            }
        }

        val bestOb = candidates
            .filter { it.anchor == EntrySetupAnchor.ORDER_BOOK_WALL }
            .maxByOrNull { it.price }
        if (bestOb != null) {
            val nearbyTechs = candidates.filter {
                it.anchor != EntrySetupAnchor.ORDER_BOOK_WALL &&
                    abs(it.price - bestOb.price) / spot <= 0.008
            }
            val nearbyTech = nearbyTechs.firstOrNull { isNearFibonacciGoldenZone(it.price, tech, spot) }
                ?: nearbyTechs.firstOrNull()
            val blended = if (nearbyTech != null) (bestOb.price + nearbyTech.price) / 2.0 else bestOb.price
            return AnchoredLevel(blended, EntrySetupAnchor.ORDER_BOOK_WALL)
        }

        val bestTech = selectPreferredTechnicalCandidate(
            spot = spot,
            techCandidates = candidates.filter { it.anchor != EntrySetupAnchor.ORDER_BOOK_WALL },
            tech = tech
        )
        if (bestTech != null) return bestTech

        val atrOffset = (tech.atrValue * 0.65).coerceIn(spot * 0.004, spot * maxWallDist)
        return AnchoredLevel((spot - atrOffset).coerceAtLeast(spot * 0.5), EntrySetupAnchor.ATR_VOLATILITY)
    }

    private fun resolveResistanceLevel(
        spot: Double,
        tech: TechnicalContextSnapshot,
        walls: OrderBookWhaleWalls?
    ): AnchoredLevel {
        val maxWallDist = adaptiveIntradayMaxDist(tech)
        val minCandidateGap = adaptiveMinCandidateGap(tech)
        val lowerCandidateBound = spot * (1.0 + minCandidateGap)
        val maxAllowedPrice = spot * (1.0 + maxWallDist)
        val maxTechPrice = spot * (1.0 + maxWallDist * 1.15)
        val isBearishTrendRegime =
            tech.marketRegime == MarketRegime.TRENDING_DOWN ||
                tech.marketRegime == MarketRegime.SQUEEZE_BREAKOUT
        val candidates = mutableListOf<AnchoredLevel>()

        walls?.strongestAskWall
            ?.takeIf { it.medianMultiple >= ANOMALOUS_WALL_MIN_MULTIPLE }
            ?.let { w ->
                if (w.price > lowerCandidateBound && w.price <= maxAllowedPrice) {
                    candidates.add(AnchoredLevel(w.price, EntrySetupAnchor.ORDER_BOOK_WALL))
                }
            }
        walls?.askDepthPoints
            ?.asSequence()
            ?.filter { it.isWhaleWall }
            ?.map { it.price }
            ?.filter { it > lowerCandidateBound && it <= maxAllowedPrice }
            ?.minOrNull()
            ?.let { candidates.add(AnchoredLevel(it, EntrySetupAnchor.ORDER_BOOK_WALL)) }

        tech.vwapPrice?.takeIf { it > lowerCandidateBound && it <= maxTechPrice }?.let {
            candidates.add(AnchoredLevel(it, EntrySetupAnchor.VWAP))
        }
        tech.emaLong.takeIf { it > lowerCandidateBound && it <= maxTechPrice }?.let {
            candidates.add(AnchoredLevel(it, EntrySetupAnchor.EMA_BAND))
        }
        tech.bollUpper?.takeIf { it > lowerCandidateBound && it <= maxTechPrice }?.let {
            candidates.add(AnchoredLevel(it, EntrySetupAnchor.BOLLINGER_BAND))
        }

        if (isBearishTrendRegime) {
            tech.emaShort.takeIf { it > lowerCandidateBound && it <= maxTechPrice }?.let {
                candidates.add(AnchoredLevel(it, EntrySetupAnchor.EMA_FAST))
            }
            tech.keltnerMiddle?.takeIf { it > lowerCandidateBound && it <= maxTechPrice }?.let {
                candidates.add(AnchoredLevel(it, EntrySetupAnchor.KELTNER_CHANNEL))
            }
            tech.keltnerUpper?.takeIf { it > lowerCandidateBound && it <= maxTechPrice }?.let {
                candidates.add(AnchoredLevel(it, EntrySetupAnchor.KELTNER_CHANNEL))
            }
            tech.bollMiddle?.takeIf { it > lowerCandidateBound && it <= maxTechPrice }?.let {
                candidates.add(AnchoredLevel(it, EntrySetupAnchor.BOLLINGER_BAND))
            }
        } else {
            tech.vwapUpper?.takeIf { it > lowerCandidateBound && it <= maxTechPrice }?.let {
                candidates.add(AnchoredLevel(it, EntrySetupAnchor.VWAP))
            }
            tech.keltnerUpper?.takeIf { it > lowerCandidateBound && it <= maxTechPrice }?.let {
                candidates.add(AnchoredLevel(it, EntrySetupAnchor.KELTNER_CHANNEL))
            }
        }

        val bestOb = candidates
            .filter { it.anchor == EntrySetupAnchor.ORDER_BOOK_WALL }
            .minByOrNull { it.price }
        if (bestOb != null) {
            val nearbyTechs = candidates.filter {
                it.anchor != EntrySetupAnchor.ORDER_BOOK_WALL &&
                    abs(it.price - bestOb.price) / spot <= 0.008
            }
            val nearbyTech = nearbyTechs.firstOrNull { isNearFibonacciGoldenZone(it.price, tech, spot) }
                ?: nearbyTechs.firstOrNull()
            val blended = if (nearbyTech != null) (bestOb.price + nearbyTech.price) / 2.0 else bestOb.price
            return AnchoredLevel(blended, EntrySetupAnchor.ORDER_BOOK_WALL)
        }

        val bestTech = selectPreferredTechnicalCandidate(
            spot = spot,
            techCandidates = candidates.filter { it.anchor != EntrySetupAnchor.ORDER_BOOK_WALL },
            tech = tech
        )
        if (bestTech != null) return bestTech

        val atrOffset = (tech.atrValue * 0.65).coerceIn(spot * 0.004, spot * maxWallDist)
        return AnchoredLevel(spot + atrOffset, EntrySetupAnchor.ATR_VOLATILITY)
    }

    private data class RegimeTargetMultipliers(
        val pullbackTp1R: Double,
        val pullbackTp2R: Double,
        val pullbackTp2StepR: Double,
        val breakoutTp1R: Double,
        val breakoutTp2R: Double
    )

    private fun resolveTargetMultipliers(
        regime: MarketRegime,
        direction: EntrySetupDirection
    ): RegimeTargetMultipliers {
        val isAlignedTrend = (regime == MarketRegime.TRENDING_UP && direction == EntrySetupDirection.LONG) ||
            (regime == MarketRegime.TRENDING_DOWN && direction == EntrySetupDirection.SHORT)
        return when {
            regime == MarketRegime.RANGING -> RegimeTargetMultipliers(
                pullbackTp1R = 1.65,
                pullbackTp2R = 2.30,
                pullbackTp2StepR = 0.70,
                breakoutTp1R = 1.70,
                breakoutTp2R = 2.40
            )
            regime == MarketRegime.SQUEEZE_BREAKOUT -> RegimeTargetMultipliers(
                pullbackTp1R = 2.00,
                pullbackTp2R = 3.20,
                pullbackTp2StepR = 1.10,
                breakoutTp1R = 2.10,
                breakoutTp2R = 3.40
            )
            isAlignedTrend -> RegimeTargetMultipliers(
                pullbackTp1R = 1.90,
                pullbackTp2R = 2.95,
                pullbackTp2StepR = 1.00,
                breakoutTp1R = 1.95,
                breakoutTp2R = 3.15
            )
            else -> RegimeTargetMultipliers(
                pullbackTp1R = 1.65,
                pullbackTp2R = 2.35,
                pullbackTp2StepR = 0.75,
                breakoutTp1R = 1.70,
                breakoutTp2R = 2.45
            )
        }
    }

    private fun computeNetRiskReward(
        entryPrice: Double,
        stopLossPrice: Double,
        target1Price: Double
    ): Double {
        if (!entryPrice.isFinite() || entryPrice <= 0.0) return 0.0
        val grossRiskPct = abs(entryPrice - stopLossPrice) / entryPrice
        val grossRewardPct = abs(target1Price - entryPrice) / entryPrice
        val netLossPct = grossRiskPct + ESTIMATED_ROUND_TRIP_FEE
        if (netLossPct <= 1e-6) return 0.0
        val netRewardPct = (grossRewardPct - ESTIMATED_ROUND_TRIP_FEE).coerceAtLeast(0.0)
        return netRewardPct / netLossPct
    }

    private fun feeSafeMinRewardDistance(entryPrice: Double, riskDistance: Double): Double {
        if (!entryPrice.isFinite() || entryPrice <= 0.0) return riskDistance * FEE_SAFE_TARGET_NET_RR
        val grossRiskPct = riskDistance / entryPrice
        val minGrossRewardPct = (grossRiskPct + ESTIMATED_ROUND_TRIP_FEE) * FEE_SAFE_TARGET_NET_RR +
            ESTIMATED_ROUND_TRIP_FEE
        return entryPrice * minGrossRewardPct
    }

    private fun buildLongSetups(
        spot: Double,
        tech: TechnicalContextSnapshot,
        support: AnchoredLevel,
        resistance: AnchoredLevel,
        verdict: TradingVerdict,
        executedFlowScore: Int,
        smartAlerts: List<ConfluenceSmartAlert>
    ): List<TradingEntrySetup> {
        val atr = tech.atrValue.coerceAtLeast(spot * 0.005)
        val bandHalf = (atr * 0.25).coerceIn(spot * 0.0015, spot * 0.006)
        val frontRunOffset = min(atr * 0.15, spot * 0.0025)
        val targetMults = resolveTargetMultipliers(tech.marketRegime, EntrySetupDirection.LONG)
        val isOverextended = ConfluenceSmartAlert.OVEREXTENDED_BUY in smartAlerts
        val hasSpoofing = ConfluenceSmartAlert.SPOOFING_RISK in smartAlerts

        val minPullbackGap = adaptiveMinPullbackGap(tech)
        val pullbackCenter = min(support.price, spot * (1.0 - minPullbackGap))
        val pullbackLow = (pullbackCenter - bandHalf).coerceAtLeast(spot * 0.80)
        val pullbackHigh = min(pullbackCenter + bandHalf, spot * 0.999).coerceAtLeast(pullbackLow)
        val pullbackTrigger = (pullbackLow + pullbackHigh) / 2.0
        val pullbackStopBuffer = max(atr * 1.1, pullbackCenter * 0.008)
        val pullbackStop = (pullbackLow - pullbackStopBuffer).coerceAtLeast(spot * 0.65)
        val pullbackRisk = (pullbackTrigger - pullbackStop).coerceAtLeast(spot * 0.003)

        val minFeeSafePullbackReward = feeSafeMinRewardDistance(pullbackTrigger, pullbackRisk)
        val worstEdgeRisk = (pullbackHigh - pullbackStop).coerceAtLeast(pullbackRisk)
        val minFeeSafeWorstEdgeTp1 = pullbackHigh + feeSafeMinRewardDistance(pullbackHigh, worstEdgeRisk)
        val fallbackPullbackTp1 = max(
            pullbackTrigger + max(
                pullbackRisk * targetMults.pullbackTp1R,
                minFeeSafePullbackReward
            ),
            minFeeSafeWorstEdgeTp1
        )
        val frontRunResistance = resistance.price - frontRunOffset
        val isHardBarrier = resistance.anchor == EntrySetupAnchor.ORDER_BOOK_WALL ||
            (tech.marketRegime == MarketRegime.RANGING && resistance.anchor == EntrySetupAnchor.BOLLINGER_BAND)
        val clampedByHardBarrier = isHardBarrier &&
            frontRunResistance > pullbackHigh &&
            frontRunResistance < fallbackPullbackTp1
        val rawPullbackTp1 = when {
            clampedByHardBarrier -> frontRunResistance
            resistance.anchor != EntrySetupAnchor.ATR_VOLATILITY &&
                frontRunResistance >= pullbackTrigger + pullbackRisk * MIN_ACCEPTABLE_RR &&
                computeNetRiskReward(pullbackTrigger, pullbackStop, frontRunResistance) >= MIN_ACCEPTABLE_NET_RR &&
                frontRunResistance > pullbackHigh -> frontRunResistance
            else -> fallbackPullbackTp1
        }
        val pullbackTp1 = if (clampedByHardBarrier) {
            max(rawPullbackTp1, pullbackHigh + spot * 0.0005)
        } else {
            max(rawPullbackTp1, spot * 1.005)
        }
        val pullbackTp2 = max(
            pullbackTp1 + pullbackRisk * targetMults.pullbackTp2StepR,
            pullbackTrigger + pullbackRisk * targetMults.pullbackTp2R
        )
        val pullbackRr = ((pullbackTp1 - pullbackTrigger) / pullbackRisk).coerceAtLeast(0.1)
        val pullbackNetRr = computeNetRiskReward(pullbackTrigger, pullbackStop, pullbackTp1)

        val pullbackStatus = when {
            pullbackRr < MIN_ACCEPTABLE_RR || pullbackNetRr < MIN_ACCEPTABLE_NET_RR -> EntrySetupStatus.WAIT
            hasSpoofing || verdict == TradingVerdict.NEUTRAL || isOverextended -> EntrySetupStatus.CONDITIONAL
            else -> EntrySetupStatus.READY
        }

        val breakTrigger = max(resistance.price * 1.0025, spot * 1.004)
        val breakLow = breakTrigger * 0.999
        val breakHigh = breakTrigger * 1.002
        val breakStop = (resistance.price - max(atr * 0.90, breakTrigger * 0.008))
            .coerceAtMost(breakLow * 0.992)
            .coerceAtLeast(spot * 0.65)
        val breakRisk = (breakTrigger - breakStop).coerceAtLeast(spot * 0.003)
        val breakTp1 = breakTrigger + max(
            breakRisk * targetMults.breakoutTp1R,
            feeSafeMinRewardDistance(breakTrigger, breakRisk)
        )
        val breakTp2 = max(
            breakTp1 + breakRisk * targetMults.pullbackTp2StepR,
            breakTrigger + breakRisk * targetMults.breakoutTp2R
        )
        val breakRr = (breakTp1 - breakTrigger) / breakRisk
        val breakNetRr = computeNetRiskReward(breakTrigger, breakStop, breakTp1)

        val breakStatus = when {
            isOverextended || hasSpoofing || breakRr < MIN_ACCEPTABLE_RR || breakNetRr < MIN_ACCEPTABLE_NET_RR ->
                EntrySetupStatus.WAIT
            tech.marketRegime == MarketRegime.SQUEEZE_BREAKOUT ||
                (tech.marketRegime == MarketRegime.TRENDING_UP && executedFlowScore >= 20) -> EntrySetupStatus.READY
            else -> EntrySetupStatus.CONDITIONAL
        }

        val recommendBreakout = !isOverextended &&
            !hasSpoofing &&
            breakStatus != EntrySetupStatus.WAIT &&
            (tech.marketRegime == MarketRegime.SQUEEZE_BREAKOUT ||
                (tech.marketRegime == MarketRegime.TRENDING_UP && executedFlowScore >= 25 &&
                    abs(resistance.price - spot) / spot <= 0.012))

        return listOf(
            TradingEntrySetup(
                style = EntrySetupStyle.CONSERVATIVE_PULLBACK,
                direction = EntrySetupDirection.LONG,
                status = pullbackStatus,
                entryLow = pullbackLow,
                entryHigh = pullbackHigh,
                entryTriggerPrice = pullbackTrigger,
                entryDistancePct = pctDiff(from = spot, to = pullbackTrigger),
                stopLossPrice = pullbackStop,
                stopDistancePct = pctDiff(from = pullbackTrigger, to = pullbackStop),
                target1Price = pullbackTp1,
                target1DistancePct = pctDiff(from = pullbackTrigger, to = pullbackTp1),
                target2Price = pullbackTp2,
                target2DistancePct = pctDiff(from = pullbackTrigger, to = pullbackTp2),
                riskRewardRatio = pullbackRr,
                anchor = support.anchor,
                requiresCvdConfirmation = hasSpoofing || isOverextended,
                isRecommended = !recommendBreakout
            ),
            TradingEntrySetup(
                style = EntrySetupStyle.BREAKOUT_MOMENTUM,
                direction = EntrySetupDirection.LONG,
                status = breakStatus,
                entryLow = breakLow,
                entryHigh = breakHigh,
                entryTriggerPrice = breakTrigger,
                entryDistancePct = pctDiff(from = spot, to = breakTrigger),
                stopLossPrice = breakStop,
                stopDistancePct = pctDiff(from = breakTrigger, to = breakStop),
                target1Price = breakTp1,
                target1DistancePct = pctDiff(from = breakTrigger, to = breakTp1),
                target2Price = breakTp2,
                target2DistancePct = pctDiff(from = breakTrigger, to = breakTp2),
                riskRewardRatio = breakRr,
                anchor = resistance.anchor,
                requiresCvdConfirmation = true,
                isRecommended = recommendBreakout
            )
        )
    }

    private fun buildShortSetups(
        spot: Double,
        tech: TechnicalContextSnapshot,
        support: AnchoredLevel,
        resistance: AnchoredLevel,
        verdict: TradingVerdict,
        executedFlowScore: Int,
        smartAlerts: List<ConfluenceSmartAlert>
    ): List<TradingEntrySetup> {
        val atr = tech.atrValue.coerceAtLeast(spot * 0.005)
        val bandHalf = (atr * 0.25).coerceIn(spot * 0.0015, spot * 0.006)
        val frontRunOffset = min(atr * 0.15, spot * 0.0025)
        val targetMults = resolveTargetMultipliers(tech.marketRegime, EntrySetupDirection.SHORT)
        val isOverextended = ConfluenceSmartAlert.OVEREXTENDED_SELL in smartAlerts
        val hasShortTrap = ConfluenceSmartAlert.SHORT_TRAP_RISK in smartAlerts

        val minPullbackGap = adaptiveMinPullbackGap(tech)
        val rallyCenter = max(resistance.price, spot * (1.0 + minPullbackGap))
        val rallyLow = max(rallyCenter - bandHalf, spot * 1.001)
        val rallyHigh = (rallyCenter + bandHalf).coerceAtLeast(rallyLow)
        val rallyTrigger = (rallyLow + rallyHigh) / 2.0
        val rallyStopBuffer = max(atr * 1.1, rallyCenter * 0.008)
        val rallyStop = rallyHigh + rallyStopBuffer
        val rallyRisk = (rallyStop - rallyTrigger).coerceAtLeast(spot * 0.003)

        val minFeeSafeRallyReward = feeSafeMinRewardDistance(rallyTrigger, rallyRisk)
        val worstRallyEdgeRisk = (rallyStop - rallyLow).coerceAtLeast(rallyRisk)
        val minFeeSafeWorstRallyTp1 = rallyLow - feeSafeMinRewardDistance(rallyLow, worstRallyEdgeRisk)
        val fallbackRallyTp1 = min(
            rallyTrigger - max(rallyRisk * targetMults.pullbackTp1R, minFeeSafeRallyReward),
            minFeeSafeWorstRallyTp1
        ).coerceAtLeast(spot * 0.35)
        val frontRunSupport = support.price + frontRunOffset
        val isHardBarrier = support.anchor == EntrySetupAnchor.ORDER_BOOK_WALL ||
            (tech.marketRegime == MarketRegime.RANGING && support.anchor == EntrySetupAnchor.BOLLINGER_BAND)
        val clampedByHardBarrier = isHardBarrier &&
            frontRunSupport < rallyLow &&
            frontRunSupport > fallbackRallyTp1
        val rawRallyTp1 = when {
            clampedByHardBarrier -> frontRunSupport
            support.anchor != EntrySetupAnchor.ATR_VOLATILITY &&
                frontRunSupport <= rallyTrigger - rallyRisk * MIN_ACCEPTABLE_RR &&
                computeNetRiskReward(rallyTrigger, rallyStop, frontRunSupport) >= MIN_ACCEPTABLE_NET_RR &&
                frontRunSupport < rallyLow -> frontRunSupport
            else -> fallbackRallyTp1
        }
        val rallyTp1 = if (clampedByHardBarrier) {
            min(rawRallyTp1, rallyLow - spot * 0.0005).coerceAtLeast(spot * 0.35)
        } else {
            min(rawRallyTp1, spot * 0.995).coerceAtLeast(spot * 0.35)
        }
        val rallyTp2 = min(
            rallyTp1 - rallyRisk * targetMults.pullbackTp2StepR,
            rallyTrigger - rallyRisk * targetMults.pullbackTp2R
        ).coerceAtLeast(spot * 0.20)
        val rallyRr = ((rallyTrigger - rallyTp1) / rallyRisk).coerceAtLeast(0.1)
        val rallyNetRr = computeNetRiskReward(rallyTrigger, rallyStop, rallyTp1)

        val rallyStatus = when {
            rallyRr < MIN_ACCEPTABLE_RR || rallyNetRr < MIN_ACCEPTABLE_NET_RR -> EntrySetupStatus.WAIT
            hasShortTrap || verdict == TradingVerdict.NEUTRAL || isOverextended -> EntrySetupStatus.CONDITIONAL
            else -> EntrySetupStatus.READY
        }

        val breakTrigger = min(support.price * 0.9975, spot * 0.996).coerceAtLeast(spot * 0.5)
        val breakLow = breakTrigger * 0.998
        val breakHigh = breakTrigger * 1.001
        val breakStop = (support.price + max(atr * 0.90, breakTrigger * 0.008))
            .coerceAtLeast(breakHigh * 1.008)
        val breakRisk = (breakStop - breakTrigger).coerceAtLeast(spot * 0.003)
        val breakTp1 = (
            breakTrigger - max(breakRisk * targetMults.breakoutTp1R, feeSafeMinRewardDistance(breakTrigger, breakRisk))
        ).coerceAtLeast(spot * 0.30)
        val breakTp2 = min(
            breakTp1 - breakRisk * targetMults.pullbackTp2StepR,
            breakTrigger - breakRisk * targetMults.breakoutTp2R
        ).coerceAtLeast(spot * 0.18)
        val breakRr = (breakTrigger - breakTp1) / breakRisk
        val breakNetRr = computeNetRiskReward(breakTrigger, breakStop, breakTp1)

        val breakStatus = when {
            isOverextended || hasShortTrap || breakRr < MIN_ACCEPTABLE_RR || breakNetRr < MIN_ACCEPTABLE_NET_RR ->
                EntrySetupStatus.WAIT
            tech.marketRegime == MarketRegime.SQUEEZE_BREAKOUT ||
                (tech.marketRegime == MarketRegime.TRENDING_DOWN && executedFlowScore <= -20) -> EntrySetupStatus.READY
            else -> EntrySetupStatus.CONDITIONAL
        }

        val recommendBreakdown = !isOverextended &&
            !hasShortTrap &&
            breakStatus != EntrySetupStatus.WAIT &&
            (tech.marketRegime == MarketRegime.SQUEEZE_BREAKOUT ||
                (tech.marketRegime == MarketRegime.TRENDING_DOWN && executedFlowScore <= -25 &&
                    abs(spot - support.price) / spot <= 0.012))

        return listOf(
            TradingEntrySetup(
                style = EntrySetupStyle.CONSERVATIVE_PULLBACK,
                direction = EntrySetupDirection.SHORT,
                status = rallyStatus,
                entryLow = rallyLow,
                entryHigh = rallyHigh,
                entryTriggerPrice = rallyTrigger,
                entryDistancePct = pctDiff(from = spot, to = rallyTrigger),
                stopLossPrice = rallyStop,
                stopDistancePct = pctDiff(from = rallyTrigger, to = rallyStop),
                target1Price = rallyTp1,
                target1DistancePct = pctDiff(from = rallyTrigger, to = rallyTp1),
                target2Price = rallyTp2,
                target2DistancePct = pctDiff(from = rallyTrigger, to = rallyTp2),
                riskRewardRatio = rallyRr,
                anchor = resistance.anchor,
                requiresCvdConfirmation = hasShortTrap || isOverextended,
                isRecommended = !recommendBreakdown
            ),
            TradingEntrySetup(
                style = EntrySetupStyle.BREAKOUT_MOMENTUM,
                direction = EntrySetupDirection.SHORT,
                status = breakStatus,
                entryLow = breakLow,
                entryHigh = breakHigh,
                entryTriggerPrice = breakTrigger,
                entryDistancePct = pctDiff(from = spot, to = breakTrigger),
                stopLossPrice = breakStop,
                stopDistancePct = pctDiff(from = breakTrigger, to = breakStop),
                target1Price = breakTp1,
                target1DistancePct = pctDiff(from = breakTrigger, to = breakTp1),
                target2Price = breakTp2,
                target2DistancePct = pctDiff(from = breakTrigger, to = breakTp2),
                riskRewardRatio = breakRr,
                anchor = support.anchor,
                requiresCvdConfirmation = true,
                isRecommended = recommendBreakdown
            )
        )
    }

    private fun pctDiff(from: Double, to: Double): Double {
        if (from <= 0.0 || !from.isFinite() || !to.isFinite()) return 0.0
        return ((to - from) / from) * 100.0
    }
}
