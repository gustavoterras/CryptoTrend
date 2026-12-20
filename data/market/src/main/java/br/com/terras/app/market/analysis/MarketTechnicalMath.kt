package br.com.terras.app.market.analysis

import kotlin.math.sqrt

/**
 * Pure JVM technical indicator math (SMA, EMA, Bollinger Bands, rolling VWAP, Wilder RSI)
 * shared by the 5-pillar confluence engine in `:data:market` and the chart overlay renderer
 * in `:feature:coins` so indicator formulas have a single source of truth.
 */
object MarketTechnicalMath {

    const val DEFAULT_BOLL_STD_DEV = 2.0
    const val DEFAULT_VWAP_DAYS = 1
    const val MIN_VWAP_DAYS = 1
    const val DEFAULT_VWAP_STD_DEV = 1.0
    const val DAY_MILLIS = 86_400_000L

    data class BollingerResult(
        val upper: List<Double?>,
        val middle: List<Double?>,
        val lower: List<Double?>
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
}
