package br.com.terras.app.coins.detail.domain

import androidx.compose.runtime.Immutable
import br.com.terras.app.market.analysis.MarketTechnicalMath

enum class ChartOverlayIndicator {
    NONE,
    MA,
    EMA,
    BOLL,
    VWAP,
    KELTNER,
    FIBONACCI,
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
    val keltnerEmaPeriod: Int = DEFAULT_KELTNER_EMA_PERIOD,
    val keltnerAtrPeriod: Int = DEFAULT_KELTNER_ATR_PERIOD,
    val keltnerMultiplier: Double = DEFAULT_KELTNER_MULTIPLIER,
    val keltnerShowFill: Boolean = true,
    val keltnerUpperColorHex: Long = COLOR_TEAL,
    val keltnerMiddleColorHex: Long = COLOR_TEAL_MID,
    val keltnerLowerColorHex: Long = COLOR_TEAL,
    val fibAutoRange: Boolean = true,
    val fibLookbackCandles: Int = DEFAULT_FIB_LOOKBACK_CANDLES,
    val fibShowGoldenZone: Boolean = true,
    val fibShowLabels: Boolean = true,
    val fibShowGuideLine: Boolean = true,
    val fibLevels: List<Double> = DEFAULT_FIB_LEVELS,
    val fibColorHex: Long = COLOR_AMBER,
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

    fun isKeltnerEmaPeriodValid(): Boolean = keltnerEmaPeriod in MIN_KELTNER_EMA_PERIOD..MAX_KELTNER_EMA_PERIOD

    fun isKeltnerAtrPeriodValid(): Boolean = keltnerAtrPeriod in MIN_KELTNER_ATR_PERIOD..MAX_KELTNER_ATR_PERIOD

    fun isKeltnerMultiplierValid(): Boolean =
        keltnerMultiplier.isFinite() &&
            keltnerMultiplier in MIN_KELTNER_MULTIPLIER..MAX_KELTNER_MULTIPLIER

    fun isFibLookbackValid(): Boolean = fibLookbackCandles in MIN_FIB_LOOKBACK..MAX_FIB_LOOKBACK

    fun areFibLevelsValid(): Boolean =
        fibLevels.isNotEmpty() && fibLevels.all { it.isFinite() && it in 0.0..1.0 }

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
        val keltnerValid = isKeltnerEmaPeriodValid() && isKeltnerAtrPeriodValid() && isKeltnerMultiplierValid()
        val fibValid = isFibLookbackValid() && areFibLevelsValid()
        val wallsValid = areWallPercentsValid()
        return if (useCustomLineList) {
            bollValid &&
                vwapValid &&
                keltnerValid &&
                fibValid &&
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
                keltnerValid &&
                fibValid &&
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
        const val DEFAULT_KELTNER_EMA_PERIOD = MarketTechnicalMath.DEFAULT_KELTNER_EMA_PERIOD
        const val DEFAULT_KELTNER_ATR_PERIOD = MarketTechnicalMath.DEFAULT_KELTNER_ATR_PERIOD
        const val DEFAULT_KELTNER_MULTIPLIER = MarketTechnicalMath.DEFAULT_KELTNER_MULTIPLIER
        const val DEFAULT_FIB_LOOKBACK_CANDLES = 60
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
        const val MIN_KELTNER_EMA_PERIOD = 5
        const val MAX_KELTNER_EMA_PERIOD = 100
        const val MIN_KELTNER_ATR_PERIOD = 5
        const val MAX_KELTNER_ATR_PERIOD = 50
        const val MIN_KELTNER_MULTIPLIER = 0.5
        const val MAX_KELTNER_MULTIPLIER = 4.0
        const val MIN_FIB_LOOKBACK = 10
        const val MAX_FIB_LOOKBACK = 300
        const val MIN_WALL_PERCENT = 0.2
        const val MAX_WALL_PERCENT = 50.0
        const val DAY_MILLIS = 86_400_000L
        const val MAX_INDICATOR_LINES = 5
        const val MAX_WALL_ZONES = MAX_INDICATOR_LINES

        val DEFAULT_FIB_LEVELS: List<Double> = MarketTechnicalMath.DEFAULT_FIB_LEVELS

        const val COLOR_AMBER = 0xFFFFD028L
        const val COLOR_PURPLE = 0xFFA78BFAL
        const val COLOR_SKY = 0xFF38BDF8L
        const val COLOR_ROSE = 0xFFFB7185L
        const val COLOR_EMERALD = 0xFF4BFF7AL
        const val COLOR_ORANGE = 0xFFFB923CL
        const val COLOR_INDIGO = 0xFF818CF8L
        const val COLOR_TEAL = 0xFF2DD4BFL
        const val COLOR_TEAL_MID = 0xFF5EEAD4L

        val PRESET_COLOR_HEXES: List<Long> = listOf(
            COLOR_AMBER,
            COLOR_PURPLE,
            COLOR_SKY,
            COLOR_TEAL,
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
            keltnerEmaPeriod: Int = DEFAULT_KELTNER_EMA_PERIOD,
            keltnerAtrPeriod: Int = DEFAULT_KELTNER_ATR_PERIOD,
            keltnerMultiplier: Double = DEFAULT_KELTNER_MULTIPLIER,
            keltnerShowFill: Boolean = true,
            keltnerUpperColorHex: Long = COLOR_TEAL,
            keltnerMiddleColorHex: Long = COLOR_TEAL_MID,
            keltnerLowerColorHex: Long = COLOR_TEAL,
            fibAutoRange: Boolean = true,
            fibLookbackCandles: Int = DEFAULT_FIB_LOOKBACK_CANDLES,
            fibShowGoldenZone: Boolean = true,
            fibShowLabels: Boolean = true,
            fibShowGuideLine: Boolean = true,
            fibLevels: List<Double> = DEFAULT_FIB_LEVELS,
            fibColorHex: Long = COLOR_AMBER,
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
                keltnerEmaPeriod = keltnerEmaPeriod,
                keltnerAtrPeriod = keltnerAtrPeriod,
                keltnerMultiplier = keltnerMultiplier,
                keltnerShowFill = keltnerShowFill,
                keltnerUpperColorHex = keltnerUpperColorHex,
                keltnerMiddleColorHex = keltnerMiddleColorHex,
                keltnerLowerColorHex = keltnerLowerColorHex,
                fibAutoRange = fibAutoRange,
                fibLookbackCandles = fibLookbackCandles,
                fibShowGoldenZone = fibShowGoldenZone,
                fibShowLabels = fibShowLabels,
                fibShowGuideLine = fibShowGuideLine,
                fibLevels = fibLevels,
                fibColorHex = fibColorHex,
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
    VWAP_LOWER,
    KELTNER_UPPER,
    KELTNER_MIDDLE,
    KELTNER_LOWER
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

    fun calculateSma(prices: List<Double>, period: Int): List<Double?> =
        MarketTechnicalMath.calculateSma(prices, period)

    fun calculateEma(prices: List<Double>, period: Int): List<Double?> =
        MarketTechnicalMath.calculateEma(prices, period)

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
        val result = MarketTechnicalMath.calculateBollinger(prices, period, stdDevMultiplier)
        return BollingerResult(
            upper = result.upper,
            middle = result.middle,
            lower = result.lower
        )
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
        val result = MarketTechnicalMath.calculateVwapSeries(
            prices = prices,
            volumes = volumes,
            highs = highs,
            lows = lows,
            timestamps = timestamps,
            days = days,
            stdDevMultiplier = stdDevMultiplier
        )
        return VwapResult(
            vwap = result.vwap,
            upper = result.upper,
            lower = result.lower
        )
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



    fun calculateKeltner(
        prices: List<Double>,
        config: ChartIndicatorConfig,
        highs: List<Double>? = null,
        lows: List<Double>? = null
    ): ChartIndicatorOverlayData? {
        if (prices.size < maxOf(config.keltnerEmaPeriod, config.keltnerAtrPeriod)) return null
        val kc = MarketTechnicalMath.calculateKeltnerChannel(
            closes = prices,
            highs = highs,
            lows = lows,
            emaPeriod = config.keltnerEmaPeriod,
            atrPeriod = config.keltnerAtrPeriod,
            multiplier = config.keltnerMultiplier
        )
        if (kc.middle.none { it != null && it.isFinite() }) return null
        val multTag = if (config.keltnerMultiplier % 1.0 == 0.0) {
            config.keltnerMultiplier.toInt().toString()
        } else {
            String.format(java.util.Locale.US, "%.1f", config.keltnerMultiplier)
        }
        return ChartIndicatorOverlayData(
            indicator = ChartOverlayIndicator.KELTNER,
            lines = listOf(
                IndicatorLineSeries(
                    label = "UP",
                    role = IndicatorLineRole.KELTNER_UPPER,
                    values = kc.upper,
                    colorHex = config.keltnerUpperColorHex
                ),
                IndicatorLineSeries(
                    label = "KC(${config.keltnerEmaPeriod},${multTag})",
                    role = IndicatorLineRole.KELTNER_MIDDLE,
                    values = kc.middle,
                    colorHex = config.keltnerMiddleColorHex
                ),
                IndicatorLineSeries(
                    label = "DN",
                    role = IndicatorLineRole.KELTNER_LOWER,
                    values = kc.lower,
                    colorHex = config.keltnerLowerColorHex
                )
            ),
            bandUpper = if (config.keltnerShowFill) kc.upper else null,
            bandLower = if (config.keltnerShowFill) kc.lower else null,
            bandColorHex = config.keltnerUpperColorHex
        )
    }

    fun calculateFibonacci(
        prices: List<Double>,
        config: ChartIndicatorConfig,
        highs: List<Double>? = null,
        lows: List<Double>? = null,
        visibleStartIndex: Int = 0,
        visibleEndIndex: Int = prices.lastIndex
    ): ChartFibonacciOverlayData? {
        if (prices.size < 2) return null
        val endIdx = visibleEndIndex.coerceIn(0, prices.lastIndex)
        val startIdx = if (config.fibAutoRange) {
            visibleStartIndex.coerceIn(0, endIdx)
        } else {
            (endIdx - config.fibLookbackCandles + 1).coerceIn(0, endIdx)
        }
        val result = MarketTechnicalMath.calculateFibonacciRetracement(
            closes = prices,
            highs = highs,
            lows = lows,
            startIndex = startIdx,
            endIndex = endIdx,
            visibleLevels = config.fibLevels
        ) ?: return null
        return ChartFibonacciOverlayData(
            anchorHighPrice = result.anchorHighPrice,
            anchorHighIndex = result.anchorHighIndex,
            anchorLowPrice = result.anchorLowPrice,
            anchorLowIndex = result.anchorLowIndex,
            isUptrend = result.isUptrend,
            levels = result.levels.map {
                ChartFibonacciLevelData(
                    ratio = it.ratio,
                    price = it.price,
                    isGoldenZone = it.isGoldenZone
                )
            },
            showGoldenZone = config.fibShowGoldenZone,
            showLabels = config.fibShowLabels,
            showGuideLine = config.fibShowGuideLine,
            baseColorHex = config.fibColorHex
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
            indicator == ChartOverlayIndicator.FIBONACCI ||
            prices.isEmpty()
        ) {
            return null
        }

        return when (indicator) {
            ChartOverlayIndicator.NONE,
            ChartOverlayIndicator.VOL,
            ChartOverlayIndicator.RSI,
            ChartOverlayIndicator.WALLS,
            ChartOverlayIndicator.FIBONACCI -> null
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
            ChartOverlayIndicator.KELTNER -> {
                calculateKeltner(
                    prices = prices,
                    config = config,
                    highs = highs,
                    lows = lows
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

    fun calculateRsiSeries(prices: List<Double>, period: Int): List<Double?> =
        MarketTechnicalMath.calculateRsiSeries(prices, period)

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

    /**
     * Computes how many extra historical candles are required BEFORE the initial chart window
     * so every currently active technical indicator renders completely across the visible chart
     * without missing left-edge warm-up segments.
     *
     * Returns `0` when no active indicator requires prior warm-up candles.
     */
    fun requiredWarmupCandles(
        activeOverlay: ChartOverlayIndicator,
        isVwapEnabled: Boolean,
        isVolumeEnabled: Boolean,
        isRsiEnabled: Boolean,
        config: ChartIndicatorConfig,
        candleIntervalMs: Long? = null,
        isKeltnerEnabled: Boolean = false
    ): Int {
        var maxWarmup = 0

        when (activeOverlay) {
            ChartOverlayIndicator.MA -> {
                val activeSpecs = config.maLines.ifEmpty {
                    ChartIndicatorConfig.defaultMaLines(config.maShortPeriod, config.maLongPeriod)
                }
                val maxPeriod = activeSpecs.maxOfOrNull { it.period } ?: 0
                if (maxPeriod > 1) {
                    maxWarmup = maxOf(maxWarmup, maxPeriod - 1)
                }
            }
            ChartOverlayIndicator.EMA -> {
                val activeSpecs = config.emaLines.ifEmpty {
                    ChartIndicatorConfig.defaultEmaLines(config.emaShortPeriod, config.emaLongPeriod)
                }
                val maxPeriod = activeSpecs.maxOfOrNull { it.period } ?: 0
                if (maxPeriod > 1) {
                    maxWarmup = maxOf(maxWarmup, maxPeriod - 1)
                }
            }
            ChartOverlayIndicator.BOLL -> {
                if (config.bollPeriod > 1) {
                    maxWarmup = maxOf(maxWarmup, config.bollPeriod - 1)
                }
            }
            else -> Unit
        }

        if (isKeltnerEnabled) {
            val kcWarmup = maxOf(config.keltnerEmaPeriod, config.keltnerAtrPeriod)
            if (kcWarmup > 1) {
                maxWarmup = maxOf(maxWarmup, kcWarmup)
            }
        }

        if (isVolumeEnabled) {
            val activeVolSpecs = config.volMaLines.ifEmpty {
                ChartIndicatorConfig.defaultVolMaLines()
            }
            val maxVolPeriod = activeVolSpecs.maxOfOrNull { it.period } ?: 0
            if (maxVolPeriod > 1) {
                maxWarmup = maxOf(maxWarmup, maxVolPeriod - 1)
            }
        }

        if (isRsiEnabled) {
            val activeRsiSpecs = config.rsiLines.ifEmpty {
                ChartIndicatorConfig.defaultRsiLines()
            }
            val maxRsiPeriod = activeRsiSpecs.maxOfOrNull { it.period } ?: 0
            if (maxRsiPeriod > 0) {
                // Wilder RSI needs `period` diffs -> `period` prior candles before index 0
                maxWarmup = maxOf(maxWarmup, maxRsiPeriod)
            }
        }

        if (isVwapEnabled && config.vwapDays > 1 && candleIntervalMs != null && candleIntervalMs > 0L) {
            val vwapSpanMs = config.vwapDays.toLong() * ChartIndicatorConfig.DAY_MILLIS
            val vwapCandles = (vwapSpanMs / candleIntervalMs).toInt().coerceIn(0, 96)
            maxWarmup = maxOf(maxWarmup, vwapCandles)
        }

        return maxWarmup.coerceIn(0, ChartIndicatorConfig.MAX_LONG_PERIOD)
    }
}

@Immutable
data class ChartFibonacciLevelData(
    val ratio: Double,
    val price: Double,
    val isGoldenZone: Boolean
)

@Immutable
data class ChartFibonacciOverlayData(
    val anchorHighPrice: Double,
    val anchorHighIndex: Int,
    val anchorLowPrice: Double,
    val anchorLowIndex: Int,
    val isUptrend: Boolean,
    val levels: List<ChartFibonacciLevelData>,
    val showGoldenZone: Boolean = true,
    val showLabels: Boolean = true,
    val showGuideLine: Boolean = true,
    val baseColorHex: Long = ChartIndicatorConfig.COLOR_AMBER
)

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
