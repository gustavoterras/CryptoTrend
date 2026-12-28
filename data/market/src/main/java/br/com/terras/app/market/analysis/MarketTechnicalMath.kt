package br.com.terras.app.market.analysis

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Pure JVM technical indicator math (SMA, EMA, Bollinger Bands, Keltner Channels, Fibonacci
 * Retracement, rolling VWAP, Wilder RSI, Wilder ATR) shared by the confluence engine in
 * `:data:market` and chart overlay renderers in `:feature:coins`.
 */
object MarketTechnicalMath {

    const val DEFAULT_BOLL_STD_DEV = 2.0
    const val DEFAULT_KELTNER_EMA_PERIOD = 20
    const val DEFAULT_KELTNER_ATR_PERIOD = 14
    const val DEFAULT_KELTNER_MULTIPLIER = 1.5
    const val DEFAULT_VWAP_DAYS = 1
    const val MIN_VWAP_DAYS = 1
    const val DEFAULT_VWAP_STD_DEV = 1.0
    const val DAY_MILLIS = 86_400_000L

    val DEFAULT_FIB_LEVELS: List<Double> = listOf(0.0, 0.236, 0.382, 0.5, 0.618, 0.786, 1.0)

    data class BollingerResult(
        val upper: List<Double?>,
        val middle: List<Double?>,
        val lower: List<Double?>
    )

    data class KeltnerChannelResult(
        val upper: List<Double?>,
        val middle: List<Double?>,
        val lower: List<Double?>
    )

    data class FibonacciLevel(
        val ratio: Double,
        val price: Double,
        val isGoldenZone: Boolean
    )

    data class FibonacciRetracementResult(
        val anchorHighPrice: Double,
        val anchorHighIndex: Int,
        val anchorLowPrice: Double,
        val anchorLowIndex: Int,
        val isUptrend: Boolean,
        val levels: List<FibonacciLevel>
    )

    data class VwapResult(
        val vwap: List<Double?>,
        val upper: List<Double?>,
        val lower: List<Double?>
    )

    fun calculateSma(prices: List<Double>, period: Int): List<Double?> {
        if (prices.isEmpty()) return emptyList()
        if (period <= 0 || prices.size < period) {
            return List(prices.size) { null }
        }
        val result = ArrayList<Double?>(prices.size)
        var runningSum = 0.0
        var invalidInWindow = 0
        for (i in prices.indices) {
            val price = prices[i]
            if (price.isFinite()) {
                runningSum += price
            } else {
                invalidInWindow++
            }
            if (i >= period) {
                val outgoing = prices[i - period]
                if (outgoing.isFinite()) {
                    runningSum -= outgoing
                } else {
                    invalidInWindow--
                }
            }
            if (i >= period - 1 && invalidInWindow == 0) {
                result.add(runningSum / period)
            } else {
                result.add(null)
            }
        }
        return result
    }

    fun calculateEma(prices: List<Double>, period: Int): List<Double?> {
        if (prices.isEmpty()) return emptyList()
        if (period <= 0 || prices.size < period) {
            return List(prices.size) { null }
        }
        val result = ArrayList<Double?>(prices.size)
        val multiplier = 2.0 / (period + 1.0)
        var seedSum = 0.0
        var seedCount = 0
        var seeded = false
        var prevEma = 0.0

        for (price in prices) {
            if (!price.isFinite()) {
                if (!seeded) {
                    seedSum = 0.0
                    seedCount = 0
                }
                result.add(null)
                continue
            }
            if (!seeded) {
                seedSum += price
                seedCount++
                if (seedCount < period) {
                    result.add(null)
                } else {
                    prevEma = seedSum / period
                    seeded = true
                    result.add(prevEma)
                }
            } else {
                prevEma = (price - prevEma) * multiplier + prevEma
                result.add(prevEma)
            }
        }
        return result
    }

    fun calculateBollinger(
        prices: List<Double>,
        period: Int,
        stdDevMultiplier: Double
    ): BollingerResult {
        if (prices.isEmpty() || period <= 0 || prices.size < period) {
            val nulls = List<Double?>(prices.size) { null }
            return BollingerResult(upper = nulls, middle = nulls, lower = nulls)
        }

        val safeMultiplier = if (stdDevMultiplier.isFinite() && stdDevMultiplier >= 0.0) {
            stdDevMultiplier
        } else {
            DEFAULT_BOLL_STD_DEV
        }
        val upper = ArrayList<Double?>(prices.size)
        val middle = ArrayList<Double?>(prices.size)
        val lower = ArrayList<Double?>(prices.size)

        for (i in prices.indices) {
            if (i < period - 1) {
                upper.add(null)
                middle.add(null)
                lower.add(null)
            } else {
                var sum = 0.0
                var hasNonFinite = false
                val start = i - period + 1
                for (j in start..i) {
                    val p = prices[j]
                    if (!p.isFinite()) {
                        hasNonFinite = true
                        break
                    }
                    sum += p
                }
                if (hasNonFinite) {
                    upper.add(null)
                    middle.add(null)
                    lower.add(null)
                    continue
                }
                val mean = sum / period

                var varianceSum = 0.0
                for (j in start..i) {
                    val diff = prices[j] - mean
                    varianceSum += diff * diff
                }
                val stdDev = sqrt((varianceSum / period).coerceAtLeast(0.0))
                val offset = stdDev * safeMultiplier

                middle.add(mean)
                upper.add(mean + offset)
                lower.add(mean - offset)
            }
        }
        return BollingerResult(upper = upper, middle = middle, lower = lower)
    }

    fun calculateVwapSeries(
        prices: List<Double>,
        volumes: List<Double>,
        highs: List<Double>? = null,
        lows: List<Double>? = null,
        timestamps: List<Long>? = null,
        days: Int = DEFAULT_VWAP_DAYS,
        stdDevMultiplier: Double = DEFAULT_VWAP_STD_DEV
    ): VwapResult {
        if (prices.isEmpty() || volumes.isEmpty()) {
            val nulls = List<Double?>(prices.size) { null }
            return VwapResult(vwap = nulls, upper = nulls, lower = nulls)
        }

        val vwapValues = ArrayList<Double?>(prices.size)
        val upperValues = ArrayList<Double?>(prices.size)
        val lowerValues = ArrayList<Double?>(prices.size)

        val safeMultiplier = if (stdDevMultiplier.isFinite() && stdDevMultiplier > 0.0) {
            stdDevMultiplier
        } else {
            DEFAULT_VWAP_STD_DEV
        }
        val effectiveDays = days.coerceAtLeast(MIN_VWAP_DAYS)
        val windowMs = effectiveDays.toLong() * DAY_MILLIS

        val typicalPrices = DoubleArray(prices.size) { Double.NaN }
        val validVolumes = DoubleArray(prices.size) { 0.0 }
        for (i in prices.indices) {
            val close = prices[i]
            val vol = volumes.getOrElse(i) { 0.0 }
            val tp = if (highs != null && lows != null &&
                i in highs.indices && i in lows.indices &&
                highs[i].isFinite() && lows[i].isFinite() && close.isFinite() &&
                highs[i] > 0.0 && lows[i] > 0.0 && close > 0.0
            ) {
                (highs[i] + lows[i] + close) / 3.0
            } else {
                close
            }
            if (tp.isFinite() && tp > 0.0 && vol.isFinite() && vol > 0.0) {
                typicalPrices[i] = tp
                validVolumes[i] = vol
            }
        }

        var windowStart = 0
        for (i in prices.indices) {
            val currentTs = timestamps?.getOrNull(i) ?: 0L
            if (currentTs > 0L) {
                val cutoff = currentTs - windowMs
                while (windowStart < i) {
                    val startTs = timestamps?.getOrNull(windowStart) ?: 0L
                    if (startTs <= 0L || startTs < cutoff) {
                        windowStart++
                    } else {
                        break
                    }
                }
            }

            var sumPV = 0.0
            var sumVol = 0.0
            for (j in windowStart..i) {
                val tp = typicalPrices[j]
                val v = validVolumes[j]
                if (v > 0.0 && tp.isFinite()) {
                    sumPV += tp * v
                    sumVol += v
                }
            }

            if (sumVol > 0.0 && sumPV.isFinite()) {
                val vwapVal = sumPV / sumVol
                var weightedSqDiff = 0.0
                for (j in windowStart..i) {
                    val tp = typicalPrices[j]
                    val v = validVolumes[j]
                    if (v > 0.0 && tp.isFinite()) {
                        val diff = tp - vwapVal
                        weightedSqDiff += v * diff * diff
                    }
                }
                val stdDev = sqrt((weightedSqDiff / sumVol).coerceAtLeast(0.0))
                val offset = stdDev * safeMultiplier
                vwapValues.add(vwapVal)
                upperValues.add(vwapVal + offset)
                lowerValues.add(vwapVal - offset)
            } else {
                vwapValues.add(null)
                upperValues.add(null)
                lowerValues.add(null)
            }
        }

        return VwapResult(vwap = vwapValues, upper = upperValues, lower = lowerValues)
    }

    fun calculateRsiSeries(prices: List<Double>, period: Int): List<Double?> {
        if (prices.isEmpty() || period <= 0) return emptyList()
        if (prices.size <= period) return List(prices.size) { null }

        val result = ArrayList<Double?>(prices.size)
        result.add(null)

        var avgGain = 0.0
        var avgLoss = 0.0
        var validDeltas = 0
        var seeded = false

        for (i in 1 until prices.size) {
            val prev = prices[i - 1]
            val curr = prices[i]
            if (!prev.isFinite() || !curr.isFinite()) {
                if (!seeded) {
                    avgGain = 0.0
                    avgLoss = 0.0
                    validDeltas = 0
                }
                result.add(null)
                continue
            }
            val delta = curr - prev
            val gain = if (delta > 0.0) delta else 0.0
            val loss = if (delta < 0.0) -delta else 0.0

            if (!seeded) {
                avgGain += gain
                avgLoss += loss
                validDeltas++
                if (validDeltas < period) {
                    result.add(null)
                } else {
                    avgGain /= period
                    avgLoss /= period
                    seeded = true
                    val rsi = when {
                        avgLoss == 0.0 && avgGain == 0.0 -> 50.0
                        avgLoss == 0.0 -> 100.0
                        else -> 100.0 - (100.0 / (1.0 + (avgGain / avgLoss)))
                    }
                    result.add(rsi.coerceIn(0.0, 100.0))
                }
            } else {
                avgGain = ((avgGain * (period - 1)) + gain) / period
                avgLoss = ((avgLoss * (period - 1)) + loss) / period
                val rsi = when {
                    avgLoss == 0.0 && avgGain == 0.0 -> 50.0
                    avgLoss == 0.0 -> 100.0
                    else -> 100.0 - (100.0 / (1.0 + (avgGain / avgLoss)))
                }
                result.add(rsi.coerceIn(0.0, 100.0))
            }
        }
        return result
    }

    /**
     * Wilder Average True Range series aligned to input candle indices.
     * Falls back to `close` when `highs` or `lows` are missing/invalid at an index.
     */
    fun calculateAtrSeries(
        closes: List<Double>,
        highs: List<Double>? = null,
        lows: List<Double>? = null,
        period: Int = DEFAULT_KELTNER_ATR_PERIOD
    ): List<Double?> {
        if (closes.isEmpty() || period <= 0 || closes.size < period) {
            return List(closes.size) { null }
        }
        val tr = DoubleArray(closes.size) { Double.NaN }
        var prevValidClose: Double? = null
        for (i in closes.indices) {
            val close = closes[i]
            if (!close.isFinite() || close <= 0.0) continue
            val high = highs?.getOrNull(i)?.takeIf { it.isFinite() && it > 0.0 } ?: close
            val low = lows?.getOrNull(i)?.takeIf { it.isFinite() && it > 0.0 } ?: close
            val hi = max(high, max(low, close))
            val lo = minOf(low, minOf(high, close))
            val range = hi - lo
            val prev = prevValidClose
            tr[i] = if (prev != null) {
                max(range, max(abs(hi - prev), abs(lo - prev)))
            } else {
                range
            }
            prevValidClose = close
        }

        val result = ArrayList<Double?>(closes.size)
        var sumTr = 0.0
        var validCount = 0
        var atr = 0.0
        var seeded = false

        for (i in closes.indices) {
            val value = tr[i]
            if (!value.isFinite()) {
                result.add(if (seeded) atr else null)
                continue
            }
            if (!seeded) {
                sumTr += value
                validCount++
                if (validCount < period) {
                    result.add(null)
                } else {
                    atr = sumTr / period
                    seeded = true
                    result.add(atr)
                }
            } else {
                atr = ((atr * (period - 1)) + value) / period
                result.add(atr)
            }
        }
        return result
    }

    /**
     * Keltner Channel: `EMA(emaPeriod)` center line with `± (multiplier * ATR(atrPeriod))` bands.
     */
    fun calculateKeltnerChannel(
        closes: List<Double>,
        highs: List<Double>? = null,
        lows: List<Double>? = null,
        emaPeriod: Int = DEFAULT_KELTNER_EMA_PERIOD,
        atrPeriod: Int = DEFAULT_KELTNER_ATR_PERIOD,
        multiplier: Double = DEFAULT_KELTNER_MULTIPLIER
    ): KeltnerChannelResult {
        if (closes.isEmpty() || emaPeriod <= 0 || atrPeriod <= 0) {
            val nulls = List<Double?>(closes.size) { null }
            return KeltnerChannelResult(upper = nulls, middle = nulls, lower = nulls)
        }
        val safeMult = if (multiplier.isFinite() && multiplier > 0.0) multiplier else DEFAULT_KELTNER_MULTIPLIER
        val ema = calculateEma(closes, emaPeriod)
        val atr = calculateAtrSeries(closes, highs, lows, atrPeriod)

        val upper = ArrayList<Double?>(closes.size)
        val middle = ArrayList<Double?>(closes.size)
        val lower = ArrayList<Double?>(closes.size)
        for (i in closes.indices) {
            val mid = ema.getOrNull(i)
            val range = atr.getOrNull(i)
            if (mid != null && mid.isFinite() && range != null && range.isFinite() && range >= 0.0) {
                val offset = range * safeMult
                middle.add(mid)
                upper.add(mid + offset)
                lower.add(mid - offset)
            } else {
                middle.add(null)
                upper.add(null)
                lower.add(null)
            }
        }
        return KeltnerChannelResult(upper = upper, middle = middle, lower = lower)
    }

    /**
     * Automatic Fibonacci Retracement across startIndex..endIndex.
     * Detects swing direction from anchor ordering:
     * - Low before High (`anchorLowIndex < anchorHighIndex`) => uptrend retracement (`0%` at High, `100%` at Low).
     * - High before Low => downtrend retracement (`0%` at Low, `100%` at High).
     */
    fun calculateFibonacciRetracement(
        closes: List<Double>,
        highs: List<Double>? = null,
        lows: List<Double>? = null,
        startIndex: Int = 0,
        endIndex: Int = closes.lastIndex,
        visibleLevels: List<Double> = DEFAULT_FIB_LEVELS
    ): FibonacciRetracementResult? {
        if (closes.size < 2 || startIndex > endIndex) return null
        val safeStart = startIndex.coerceIn(0, closes.lastIndex)
        val safeEnd = endIndex.coerceIn(safeStart, closes.lastIndex)
        if (safeEnd - safeStart < 1) return null

        var maxPrice = Double.NEGATIVE_INFINITY
        var maxIdx = safeStart
        var minPrice = Double.POSITIVE_INFINITY
        var minIdx = safeStart

        for (i in safeStart..safeEnd) {
            val close = closes[i]
            if (!close.isFinite() || close <= 0.0) continue
            val hi = highs?.getOrNull(i)?.takeIf { it.isFinite() && it > 0.0 } ?: close
            val lo = lows?.getOrNull(i)?.takeIf { it.isFinite() && it > 0.0 } ?: close
            val effHi = max(hi, max(lo, close))
            val effLo = minOf(lo, minOf(hi, close))
            if (effHi >= maxPrice) {
                maxPrice = effHi
                maxIdx = i
            }
            if (effLo <= minPrice) {
                minPrice = effLo
                minIdx = i
            }
        }
        if (!maxPrice.isFinite() || !minPrice.isFinite() || maxPrice <= minPrice) {
            return null
        }

        val isUptrend = minIdx <= maxIdx
        val range = maxPrice - minPrice
        val sortedRatios = visibleLevels
            .filter { it.isFinite() && it in 0.0..1.0 }
            .distinct()
            .sorted()
            .ifEmpty { DEFAULT_FIB_LEVELS }

        val levels = sortedRatios.map { ratio ->
            val price = if (isUptrend) {
                maxPrice - range * ratio
            } else {
                minPrice + range * ratio
            }
            val isGolden = ratio in 0.381..0.619
            FibonacciLevel(
                ratio = ratio,
                price = price,
                isGoldenZone = isGolden
            )
        }

        return FibonacciRetracementResult(
            anchorHighPrice = maxPrice,
            anchorHighIndex = maxIdx,
            anchorLowPrice = minPrice,
            anchorLowIndex = minIdx,
            isUptrend = isUptrend,
            levels = levels
        )
    }
}
