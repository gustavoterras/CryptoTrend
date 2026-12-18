package br.com.terras.app.coins.detail.domain

import androidx.compose.runtime.Immutable
import kotlin.math.sqrt

enum class ChartOverlayIndicator {
    NONE,
    MA,
    EMA,
    BOLL,
    VWAP,
    VOL,
    RSI,
    WALLS
}

@Immutable
data class IndicatorLineSpec(
    val period: Int,
    val colorHex: Long
)

@Immutable
data class ChartIndicatorConfig(
    val maShortPeriod: Int = DEFAULT_MA_SHORT,
    val maLongPeriod: Int = DEFAULT_MA_LONG,
    val emaShortPeriod: Int = DEFAULT_EMA_SHORT,
    val emaLongPeriod: Int = DEFAULT_EMA_LONG,
    val bollPeriod: Int = DEFAULT_BOLL_PERIOD,
    val bollStdDevMultiplier: Double = DEFAULT_BOLL_STD_DEV,
    val maLines: List<IndicatorLineSpec> = defaultMaLines(maShortPeriod, maLongPeriod),
    val emaLines: List<IndicatorLineSpec> = defaultEmaLines(emaShortPeriod, emaLongPeriod),
    val volMaLines: List<IndicatorLineSpec> = defaultVolMaLines(),
    val rsiLines: List<IndicatorLineSpec> = defaultRsiLines(),
    val bollUpperColorHex: Long = COLOR_AMBER,
    val bollMiddleColorHex: Long = COLOR_SKY,
    val bollLowerColorHex: Long = COLOR_ROSE,
    val vwapDays: Int = DEFAULT_VWAP_DAYS,
    val vwapLineColorHex: Long = COLOR_SKY,
    val vwapShowBands: Boolean = false,
    val vwapStdDevMultiplier: Double = DEFAULT_VWAP_STD_DEV,
    val vwapBandColorHex: Long = COLOR_INDIGO,
    val wallZonePercents: List<Double> = DEFAULT_WALL_PERCENTS,
    val useCustomLineList: Boolean = false
) {
    fun isMaShortValid(): Boolean = maShortPeriod in MIN_SHORT_PERIOD..MAX_SHORT_PERIOD

    fun isMaLongValid(): Boolean =
        maLongPeriod in MIN_LONG_PERIOD..MAX_LONG_PERIOD && maShortPeriod < maLongPeriod

    fun isEmaShortValid(): Boolean = emaShortPeriod in MIN_SHORT_PERIOD..MAX_SHORT_PERIOD

    fun isEmaLongValid(): Boolean =
        emaLongPeriod in MIN_LONG_PERIOD..MAX_LONG_PERIOD && emaShortPeriod < emaLongPeriod

    fun isBollPeriodValid(): Boolean = bollPeriod in MIN_BOLL_PERIOD..MAX_BOLL_PERIOD

    fun isBollStdDevValid(): Boolean =
        bollStdDevMultiplier.isFinite() &&
            bollStdDevMultiplier in MIN_BOLL_STD_DEV..MAX_BOLL_STD_DEV

    fun isVwapDaysValid(): Boolean = vwapDays in MIN_VWAP_DAYS..MAX_VWAP_DAYS

    fun isVwapStdDevValid(): Boolean =
        vwapStdDevMultiplier.isFinite() &&
            vwapStdDevMultiplier in MIN_VWAP_STD_DEV..MAX_VWAP_STD_DEV

    fun areMaLinesValid(): Boolean =
        maLines.size in 1..MAX_INDICATOR_LINES &&
            maLines.all { it.period in MIN_SHORT_PERIOD..MAX_LONG_PERIOD } &&
            maLines.map { it.period }.distinct().size == maLines.size

    fun areEmaLinesValid(): Boolean =
        emaLines.size in 1..MAX_INDICATOR_LINES &&
            emaLines.all { it.period in MIN_SHORT_PERIOD..MAX_LONG_PERIOD } &&
            emaLines.map { it.period }.distinct().size == emaLines.size

    fun areVolMaLinesValid(): Boolean =
        volMaLines.size in 1..MAX_INDICATOR_LINES &&
            volMaLines.all { it.period in MIN_SHORT_PERIOD..MAX_LONG_PERIOD } &&
            volMaLines.map { it.period }.distinct().size == volMaLines.size

    fun areRsiLinesValid(): Boolean =
        rsiLines.size in 1..MAX_INDICATOR_LINES &&
            rsiLines.all { it.period in MIN_SHORT_PERIOD..MAX_LONG_PERIOD } &&
            rsiLines.map { it.period }.distinct().size == rsiLines.size

    fun areWallPercentsValid(): Boolean =
        wallZonePercents.size in 1..MAX_WALL_ZONES &&
            wallZonePercents.all { it.isFinite() && it in MIN_WALL_PERCENT..MAX_WALL_PERCENT } &&
            wallZonePercents.distinct().size == wallZonePercents.size

    fun isValid(): Boolean {
        val bollValid = isBollPeriodValid() && isBollStdDevValid()
        val vwapValid = isVwapDaysValid() && isVwapStdDevValid()
        val wallsValid = areWallPercentsValid()
        return if (useCustomLineList) {
            bollValid &&
                vwapValid &&
                wallsValid &&
                areMaLinesValid() &&
                areEmaLinesValid() &&
                areVolMaLinesValid() &&
                areRsiLinesValid()
        } else {
            isMaShortValid() &&
                isMaLongValid() &&
                isEmaShortValid() &&
                isEmaLongValid() &&
                bollValid &&
                vwapValid &&
                wallsValid &&
                areMaLinesValid() &&
                areEmaLinesValid() &&
                areVolMaLinesValid() &&
                areRsiLinesValid()
        }
    }

    companion object {
        const val DEFAULT_MA_SHORT = 7
        const val DEFAULT_MA_LONG = 25
        const val DEFAULT_EMA_SHORT = 7
        const val DEFAULT_EMA_LONG = 25
        const val DEFAULT_VOL_MA_SHORT = 5
        const val DEFAULT_VOL_MA_LONG = 10
        const val DEFAULT_RSI_SHORT = 6
        const val DEFAULT_RSI_LONG = 14
        const val DEFAULT_BOLL_PERIOD = 20
        const val DEFAULT_BOLL_STD_DEV = 2.0
        const val DEFAULT_VWAP_DAYS = 1
        const val DEFAULT_VWAP_STD_DEV = 1.0
        const val DEFAULT_WALL_PERCENT = 1.5

        const val MIN_SHORT_PERIOD = 2
        const val MAX_SHORT_PERIOD = 100
        const val MIN_LONG_PERIOD = 3
        const val MAX_LONG_PERIOD = 200
        const val MIN_BOLL_PERIOD = 5
        const val MAX_BOLL_PERIOD = 100
        const val MIN_BOLL_STD_DEV = 0.5
        const val MAX_BOLL_STD_DEV = 4.0
        const val MIN_VWAP_DAYS = 1
        const val MAX_VWAP_DAYS = 365
        const val MIN_VWAP_STD_DEV = 0.5
        const val MAX_VWAP_STD_DEV = 4.0
        const val MIN_WALL_PERCENT = 0.2
        const val MAX_WALL_PERCENT = 50.0
        const val DAY_MILLIS = 86_400_000L
        const val MAX_INDICATOR_LINES = 5
        const val MAX_WALL_ZONES = MAX_INDICATOR_LINES

        const val COLOR_AMBER = 0xFFF5B731L
        const val COLOR_PURPLE = 0xFFA78BFAL
        const val COLOR_SKY = 0xFF38BDF8L
        const val COLOR_ROSE = 0xFFFB7185L
        const val COLOR_EMERALD = 0xFF34D399L
        const val COLOR_ORANGE = 0xFFFB923CL
        const val COLOR_INDIGO = 0xFF818CF8L

        val PRESET_COLOR_HEXES: List<Long> = listOf(
            COLOR_AMBER,
            COLOR_PURPLE,
            COLOR_SKY,
            COLOR_ROSE,
            COLOR_EMERALD,
            COLOR_ORANGE,
            COLOR_INDIGO
        )

        val SUGGESTED_EXTRA_PERIODS: List<Int> = listOf(7, 25, 50, 99, 200)
        val SUGGESTED_VOL_PERIODS: List<Int> = listOf(5, 10, 20, 30, 60)
        val SUGGESTED_RSI_PERIODS: List<Int> = listOf(6, 12, 14, 24, 30)
        val SUGGESTED_WALL_PERCENTS: List<Double> = listOf(1.5, 4.5, 10.0, 20.0, 35.0)

        val DEFAULT_WALL_PERCENTS: List<Double> = listOf(DEFAULT_WALL_PERCENT)

        fun defaultMaLines(
            shortPeriod: Int = DEFAULT_MA_SHORT,
            longPeriod: Int = DEFAULT_MA_LONG
        ): List<IndicatorLineSpec> = listOf(
            IndicatorLineSpec(period = shortPeriod, colorHex = COLOR_AMBER),
            IndicatorLineSpec(period = longPeriod, colorHex = COLOR_PURPLE)
        )

        fun defaultEmaLines(
            shortPeriod: Int = DEFAULT_EMA_SHORT,
            longPeriod: Int = DEFAULT_EMA_LONG
        ): List<IndicatorLineSpec> = listOf(
            IndicatorLineSpec(period = shortPeriod, colorHex = COLOR_AMBER),
            IndicatorLineSpec(period = longPeriod, colorHex = COLOR_PURPLE)
        )

        fun defaultVolMaLines(
            shortPeriod: Int = DEFAULT_VOL_MA_SHORT,
            longPeriod: Int = DEFAULT_VOL_MA_LONG
        ): List<IndicatorLineSpec> = listOf(
            IndicatorLineSpec(period = shortPeriod, colorHex = COLOR_AMBER),
            IndicatorLineSpec(period = longPeriod, colorHex = COLOR_PURPLE)
        )

        fun defaultRsiLines(
            shortPeriod: Int = DEFAULT_RSI_SHORT,
            longPeriod: Int = DEFAULT_RSI_LONG
        ): List<IndicatorLineSpec> = listOf(
            IndicatorLineSpec(period = shortPeriod, colorHex = COLOR_AMBER),
            IndicatorLineSpec(period = longPeriod, colorHex = COLOR_PURPLE)
        )

        fun fromCustomLines(
            maLines: List<IndicatorLineSpec>,
            emaLines: List<IndicatorLineSpec>,
            bollPeriod: Int,
            bollStdDevMultiplier: Double,
            bollUpperColorHex: Long = COLOR_AMBER,
            bollMiddleColorHex: Long = COLOR_SKY,
            bollLowerColorHex: Long = COLOR_ROSE,
            volMaLines: List<IndicatorLineSpec> = defaultVolMaLines(),
            rsiLines: List<IndicatorLineSpec> = defaultRsiLines(),
            vwapDays: Int = DEFAULT_VWAP_DAYS,
            vwapLineColorHex: Long = COLOR_SKY,
            vwapShowBands: Boolean = false,
            vwapStdDevMultiplier: Double = DEFAULT_VWAP_STD_DEV,
            vwapBandColorHex: Long = COLOR_INDIGO,
            wallZonePercents: List<Double> = DEFAULT_WALL_PERCENTS
        ): ChartIndicatorConfig {
            val firstMa = maLines.firstOrNull()?.period ?: DEFAULT_MA_SHORT
            val secondMa = maLines.getOrNull(1)?.period ?: (firstMa + 18).coerceAtMost(MAX_LONG_PERIOD)
            val firstEma = emaLines.firstOrNull()?.period ?: DEFAULT_EMA_SHORT
            val secondEma = emaLines.getOrNull(1)?.period ?: (firstEma + 18).coerceAtMost(MAX_LONG_PERIOD)
            return ChartIndicatorConfig(
                maShortPeriod = firstMa,
                maLongPeriod = secondMa,
                emaShortPeriod = firstEma,
                emaLongPeriod = secondEma,
                bollPeriod = bollPeriod,
                bollStdDevMultiplier = bollStdDevMultiplier,
                maLines = maLines,
                emaLines = emaLines,
                volMaLines = volMaLines,
                rsiLines = rsiLines,
                bollUpperColorHex = bollUpperColorHex,
                bollMiddleColorHex = bollMiddleColorHex,
                bollLowerColorHex = bollLowerColorHex,
                vwapDays = vwapDays,
                vwapLineColorHex = vwapLineColorHex,
                vwapShowBands = vwapShowBands,
                vwapStdDevMultiplier = vwapStdDevMultiplier,
                vwapBandColorHex = vwapBandColorHex,
                wallZonePercents = wallZonePercents,
                useCustomLineList = true
            )
        }
    }
}

enum class IndicatorLineRole {
    FAST,
    SLOW,
    BOLL_UPPER,
    BOLL_MIDDLE,
    BOLL_LOWER,
    VWAP,
    VWAP_UPPER,
    VWAP_LOWER
}

@Immutable
data class IndicatorLineSeries(
    val label: String,
    val role: IndicatorLineRole,
    val values: List<Double?>,
    val colorHex: Long? = null
) {
    fun valueAtOrLatest(index: Int?): Double? {
        if (values.isEmpty()) return null
        if (index != null && index in values.indices) {
            return values[index]
        }
        return values.lastOrNull { it != null && it.isFinite() }
    }
}

@Immutable
data class ChartIndicatorOverlayData(
    val indicator: ChartOverlayIndicator,
    val lines: List<IndicatorLineSeries>,
    val bandUpper: List<Double?>? = null,
    val bandLower: List<Double?>? = null,
    val bandColorHex: Long? = null
) {
    fun overallMinMax(): Pair<Double, Double>? {
        var minVal = Double.POSITIVE_INFINITY
        var maxVal = Double.NEGATIVE_INFINITY
        lines.forEach { series ->
            series.values.forEach { v ->
                if (v != null && v.isFinite()) {
                    if (v < minVal) minVal = v
                    if (v > maxVal) maxVal = v
                }
            }
        }
        if (minVal == Double.POSITIVE_INFINITY || maxVal == Double.NEGATIVE_INFINITY) {
            return null
        }
        return minVal to maxVal
    }

    fun minMaxInRange(startIndex: Int, endIndex: Int): Pair<Double, Double>? {
        if (lines.isEmpty() || startIndex > endIndex) return null
        var minVal = Double.POSITIVE_INFINITY
        var maxVal = Double.NEGATIVE_INFINITY
        lines.forEach { series ->
            if (series.values.isNotEmpty()) {
                val safeStart = startIndex.coerceIn(0, series.values.lastIndex)
                val safeEnd = endIndex.coerceIn(safeStart, series.values.lastIndex)
                for (i in safeStart..safeEnd) {
                    val v = series.values[i]
                    if (v != null && v.isFinite()) {
                        if (v < minVal) minVal = v
                        if (v > maxVal) maxVal = v
                    }
                }
            }
        }
        if (minVal == Double.POSITIVE_INFINITY || maxVal == Double.NEGATIVE_INFINITY) {
            return null
        }
        return minVal to maxVal
    }
}

object ChartTechnicalIndicatorCalculator {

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

    data class BollingerResult(
        val upper: List<Double?>,
        val middle: List<Double?>,
        val lower: List<Double?>
    )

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
            ChartIndicatorConfig.DEFAULT_BOLL_STD_DEV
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

    data class VwapResult(
        val vwap: List<Double?>,
        val upper: List<Double?>,
        val lower: List<Double?>
    )

    fun calculateVwapSeries(
        prices: List<Double>,
        volumes: List<Double>,
        highs: List<Double>? = null,
        lows: List<Double>? = null,
        timestamps: List<Long>? = null,
        days: Int = ChartIndicatorConfig.DEFAULT_VWAP_DAYS,
        stdDevMultiplier: Double = ChartIndicatorConfig.DEFAULT_VWAP_STD_DEV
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
            ChartIndicatorConfig.DEFAULT_VWAP_STD_DEV
        }
        val effectiveDays = days.coerceAtLeast(ChartIndicatorConfig.MIN_VWAP_DAYS)
        val windowMs = effectiveDays.toLong() * ChartIndicatorConfig.DAY_MILLIS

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

    fun calculateVwap(
        prices: List<Double>,
        volumes: List<Double>,
        config: ChartIndicatorConfig,
        highs: List<Double>? = null,
        lows: List<Double>? = null,
        timestamps: List<Long>? = null
    ): ChartIndicatorOverlayData? {
        if (prices.isEmpty() || volumes.isEmpty() || volumes.all { !it.isFinite() || it <= 0.0 }) {
            return null
        }

        val result = calculateVwapSeries(
            prices = prices,
            volumes = volumes,
            highs = highs,
            lows = lows,
            timestamps = timestamps,
            days = config.vwapDays,
            stdDevMultiplier = config.vwapStdDevMultiplier
        )
        if (result.vwap.none { it != null && it.isFinite() }) return null

        val vwapSeries = IndicatorLineSeries(
            label = "VWAP(${config.vwapDays}d)",
            role = IndicatorLineRole.VWAP,
            values = result.vwap,
            colorHex = config.vwapLineColorHex
        )

        if (!config.vwapShowBands) {
            return ChartIndicatorOverlayData(
                indicator = ChartOverlayIndicator.VWAP,
                lines = listOf(vwapSeries)
            )
        }

        val stdTag = if (config.vwapStdDevMultiplier % 1.0 == 0.0) {
            config.vwapStdDevMultiplier.toInt().toString()
        } else {
            String.format(java.util.Locale.US, "%.1f", config.vwapStdDevMultiplier)
        }
        return ChartIndicatorOverlayData(
            indicator = ChartOverlayIndicator.VWAP,
            lines = listOf(
                vwapSeries,
                IndicatorLineSeries(
                    label = "+${stdTag}σ",
                    role = IndicatorLineRole.VWAP_UPPER,
                    values = result.upper,
                    colorHex = config.vwapBandColorHex
                ),
                IndicatorLineSeries(
                    label = "-${stdTag}σ",
                    role = IndicatorLineRole.VWAP_LOWER,
                    values = result.lower,
                    colorHex = config.vwapBandColorHex
                )
            ),
            bandUpper = result.upper,
            bandLower = result.lower,
            bandColorHex = config.vwapBandColorHex
        )
    }



    fun calculate(
        prices: List<Double>,
        indicator: ChartOverlayIndicator,
        config: ChartIndicatorConfig,
        volumes: List<Double> = emptyList(),
        highs: List<Double>? = null,
        lows: List<Double>? = null,
        timestamps: List<Long>? = null
    ): ChartIndicatorOverlayData? {
        if (indicator == ChartOverlayIndicator.NONE ||
            indicator == ChartOverlayIndicator.VOL ||
            indicator == ChartOverlayIndicator.RSI ||
            indicator == ChartOverlayIndicator.WALLS ||
            prices.isEmpty()
        ) {
            return null
        }

        return when (indicator) {
            ChartOverlayIndicator.NONE,
            ChartOverlayIndicator.VOL,
            ChartOverlayIndicator.RSI,
            ChartOverlayIndicator.WALLS -> null
            ChartOverlayIndicator.MA -> {
                val activeSpecs = config.maLines.ifEmpty {
                    ChartIndicatorConfig.defaultMaLines(config.maShortPeriod, config.maLongPeriod)
                }
                val seriesList = activeSpecs.mapIndexed { index, spec ->
                    IndicatorLineSeries(
                        label = "MA(${spec.period})",
                        role = if (index == 0) IndicatorLineRole.FAST else IndicatorLineRole.SLOW,
                        values = calculateSma(prices, spec.period),
                        colorHex = spec.colorHex
                    )
                }
                ChartIndicatorOverlayData(
                    indicator = ChartOverlayIndicator.MA,
                    lines = seriesList
                )
            }
            ChartOverlayIndicator.EMA -> {
                val activeSpecs = config.emaLines.ifEmpty {
                    ChartIndicatorConfig.defaultEmaLines(config.emaShortPeriod, config.emaLongPeriod)
                }
                val seriesList = activeSpecs.mapIndexed { index, spec ->
                    IndicatorLineSeries(
                        label = "EMA(${spec.period})",
                        role = if (index == 0) IndicatorLineRole.FAST else IndicatorLineRole.SLOW,
                        values = calculateEma(prices, spec.period),
                        colorHex = spec.colorHex
                    )
                }
                ChartIndicatorOverlayData(
                    indicator = ChartOverlayIndicator.EMA,
                    lines = seriesList
                )
            }
            ChartOverlayIndicator.BOLL -> {
                val boll = calculateBollinger(
                    prices = prices,
                    period = config.bollPeriod,
                    stdDevMultiplier = config.bollStdDevMultiplier
                )
                ChartIndicatorOverlayData(
                    indicator = ChartOverlayIndicator.BOLL,
                    lines = listOf(
                        IndicatorLineSeries(
                            label = "UP",
                            role = IndicatorLineRole.BOLL_UPPER,
                            values = boll.upper,
                            colorHex = config.bollUpperColorHex
                        ),
                        IndicatorLineSeries(
                            label = "MB(${config.bollPeriod})",
                            role = IndicatorLineRole.BOLL_MIDDLE,
                            values = boll.middle,
                            colorHex = config.bollMiddleColorHex
                        ),
                        IndicatorLineSeries(
                            label = "DN",
                            role = IndicatorLineRole.BOLL_LOWER,
                            values = boll.lower,
                            colorHex = config.bollLowerColorHex
                        )
                    ),
                    bandUpper = boll.upper,
                    bandLower = boll.lower,
                    bandColorHex = config.bollMiddleColorHex
                )
            }
            ChartOverlayIndicator.VWAP -> {
                calculateVwap(
                    prices = prices,
                    volumes = volumes,
                    config = config,
                    highs = highs,
                    lows = lows,
                    timestamps = timestamps
                )
            }
        }
    }

    fun normalizeVolumeSeries(
        volumes: List<Double>,
        prices: List<Double>
    ): List<Double> {
        if (volumes.isEmpty()) return emptyList()
        val hasAnyPositive = volumes.any { it.isFinite() && it > 0.0 }
        if (!hasAnyPositive) {
            return List(volumes.size) { idx ->
                val price = prices.getOrNull(idx)?.takeIf { it.isFinite() && it > 0.0 } ?: 0.0
                val prevPrice = prices.getOrNull(idx - 1)?.takeIf { it.isFinite() && it > 0.0 } ?: price
                if (price > 0.0) {
                    (kotlin.math.abs(price - prevPrice).coerceAtLeast(price * 0.002)) * 120.0
                } else {
                    0.0
                }
            }
        }

        val firstPositive = volumes.first { it.isFinite() && it > 0.0 }
        var lastValid = firstPositive
        return volumes.map { v ->
            if (v.isFinite() && v > 0.0) {
                lastValid = v
                v
            } else {
                lastValid
            }
        }
    }

    fun calculateVolume(
        volumes: List<Double>,
        isUpFlags: List<Boolean>,
        config: ChartIndicatorConfig
    ): ChartVolumeOverlayData? {
        if (volumes.isEmpty() || volumes.all { !it.isFinite() || it <= 0.0 }) return null
        val activeSpecs = config.volMaLines.ifEmpty {
            ChartIndicatorConfig.defaultVolMaLines()
        }
        val maSeries = activeSpecs.mapIndexed { index, spec ->
            IndicatorLineSeries(
                label = "MA(${spec.period})",
                role = if (index == 0) IndicatorLineRole.FAST else IndicatorLineRole.SLOW,
                values = calculateSma(volumes, spec.period),
                colorHex = spec.colorHex
            )
        }
        return ChartVolumeOverlayData(
            volumes = volumes,
            isUpFlags = isUpFlags,
            maLines = maSeries
        )
    }

    fun calculateRsiSeries(prices: List<Double>, period: Int): List<Double?> {
        if (prices.isEmpty() || period <= 0) return emptyList()
        if (prices.size <= period) return List(prices.size) { null }

        val result = ArrayList<Double?>(prices.size)
        result.add(null) // index 0 has no price delta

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

    fun calculateRsi(
        prices: List<Double>,
        config: ChartIndicatorConfig
    ): ChartRsiOverlayData? {
        if (prices.size < 2) return null
        val activeSpecs = config.rsiLines.ifEmpty {
            ChartIndicatorConfig.defaultRsiLines()
        }
        val rsiSeries = activeSpecs.mapIndexed { index, spec ->
            IndicatorLineSeries(
                label = "RSI(${spec.period})",
                role = if (index == 0) IndicatorLineRole.FAST else IndicatorLineRole.SLOW,
                values = calculateRsiSeries(prices, spec.period),
                colorHex = spec.colorHex
            )
        }
        return ChartRsiOverlayData(lines = rsiSeries)
    }
}

@Immutable
data class ChartRsiOverlayData(
    val lines: List<IndicatorLineSeries>,
    val overboughtLevel: Double = 70.0,
    val oversoldLevel: Double = 30.0
)

@Immutable
data class ChartVolumeOverlayData(
    val volumes: List<Double>,
    val isUpFlags: List<Boolean>,
    val maLines: List<IndicatorLineSeries>
) {
    fun volumeAtOrLatest(index: Int?): Double? {
        if (volumes.isEmpty()) return null
        if (index != null && index in volumes.indices) {
            return volumes[index].takeIf { it.isFinite() }
        }
        return volumes.lastOrNull { it.isFinite() && it > 0.0 }
            ?: volumes.lastOrNull { it.isFinite() }
    }

    fun isUpAtOrLatest(index: Int?): Boolean {
        if (isUpFlags.isEmpty()) return true
        if (index != null && index in isUpFlags.indices) {
            return isUpFlags[index]
        }
        return isUpFlags.last()
    }

    fun maxVolumeInRange(startIndex: Int, endIndex: Int): Double {
        return minMaxVolumeInRange(startIndex, endIndex).second
    }

    fun minMaxVolumeInRange(startIndex: Int, endIndex: Int): Pair<Double, Double> {
        if (volumes.isEmpty() || startIndex > endIndex) return 0.0 to 1.0
        val safeStart = startIndex.coerceIn(0, volumes.lastIndex)
        val safeEnd = endIndex.coerceIn(safeStart, volumes.lastIndex)
        var minVal = Double.POSITIVE_INFINITY
        var maxVal = Double.NEGATIVE_INFINITY
        for (i in safeStart..safeEnd) {
            val v = volumes[i]
            if (v.isFinite() && v > 0.0) {
                if (v < minVal) minVal = v
                if (v > maxVal) maxVal = v
            }
        }
        maLines.forEach { series ->
            for (i in safeStart..minOf(safeEnd, series.values.lastIndex)) {
                val mv = series.values[i]
                if (mv != null && mv.isFinite() && mv > 0.0) {
                    if (mv < minVal) minVal = mv
                    if (mv > maxVal) maxVal = mv
                }
            }
        }
        if (!minVal.isFinite() || !maxVal.isFinite() || maxVal <= 0.0) {
            return 0.0 to 1.0
        }
        return minVal to maxVal
    }

    fun averageVolumeInRange(startIndex: Int, endIndex: Int): Double {
        if (volumes.isEmpty() || startIndex > endIndex) return 0.0
        val safeStart = startIndex.coerceIn(0, volumes.lastIndex)
        val safeEnd = endIndex.coerceIn(safeStart, volumes.lastIndex)
        var sum = 0.0
        var count = 0
        for (i in safeStart..safeEnd) {
            val v = volumes[i]
            if (v.isFinite() && v > 0.0) {
                sum += v
                count++
            }
        }
        return if (count > 0) sum / count else 0.0
    }

}
