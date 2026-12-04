package br.com.terras.app.coins.detail.presentation

import br.com.terras.app.coins.detail.domain.model.CoinChartDetailVO
import br.com.terras.app.common.toChartAxisTime

enum class DaysOfChart(
    val text: String,
    val value: Int,
    val apiDays: Int,
    val isPrimary: Boolean,
    val windowDurationMs: Long? = null,
    val targetCandleCount: Int = 48
) {
    MINUTES_15(
        text = "15m",
        value = -15,
        apiDays = 1,
        isPrimary = true,
        windowDurationMs = 12L * 3_600_000L,
        targetCandleCount = 48
    ),
    HOUR_1(
        text = "1h",
        value = -60,
        apiDays = 2,
        isPrimary = true,
        windowDurationMs = 48L * 3_600_000L,
        targetCandleCount = 48
    ),
    HOUR_4(
        text = "4h",
        value = -240,
        apiDays = 7,
        isPrimary = true,
        windowDurationMs = 7L * 24L * 3_600_000L,
        targetCandleCount = 42
    ),
    DAY(
        text = "1d",
        value = 1,
        apiDays = 1,
        isPrimary = true,
        windowDurationMs = null,
        targetCandleCount = 48
    ),
    MINUTES_30(
        text = "30m",
        value = -30,
        apiDays = 1,
        isPrimary = false,
        windowDurationMs = 18L * 3_600_000L,
        targetCandleCount = 36
    ),
    HOUR_2(
        text = "2h",
        value = -120,
        apiDays = 4,
        isPrimary = false,
        windowDurationMs = 96L * 3_600_000L,
        targetCandleCount = 48
    ),
    HOUR_12(
        text = "12h",
        value = -720,
        apiDays = 14,
        isPrimary = false,
        windowDurationMs = 14L * 24L * 3_600_000L,
        targetCandleCount = 28
    ),
    WEEK(
        text = "7D",
        value = 7,
        apiDays = 7,
        isPrimary = false,
        windowDurationMs = null,
        targetCandleCount = 48
    ),
    MONTH(
        text = "30D",
        value = 30,
        apiDays = 30,
        isPrimary = false,
        windowDurationMs = null,
        targetCandleCount = 48
    ),
    TREE_MONTHS(
        text = "90D",
        value = 90,
        apiDays = 90,
        isPrimary = false,
        windowDurationMs = null,
        targetCandleCount = 48
    ),
    YEAR(
        text = "1Y",
        value = 365,
        apiDays = 365,
        isPrimary = false,
        windowDurationMs = null,
        targetCandleCount = 48
    );

    companion object {
        val primaryEntries: List<DaysOfChart> = entries.filter { it.isPrimary }
        val secondaryEntries: List<DaysOfChart> = entries.filterNot { it.isPrimary }

        fun fromValue(value: Int): DaysOfChart? = entries.firstOrNull { it.value == value }

        fun resolveApiDays(value: Int): Int {
            return fromValue(value)?.apiDays ?: value.coerceAtLeast(1)
        }

        fun resolveTargetCandleCount(value: Int): Int {
            return fromValue(value)?.targetCandleCount ?: 48
        }

        fun applyTimeframeWindow(chart: CoinChartDetailVO, value: Int): CoinChartDetailVO {
            val timeframe = fromValue(value) ?: return chart
            val windowMs = timeframe.windowDurationMs ?: return chart
            val points = chart.chartData
            if (points.size <= 8) return chart

            val firstTs = points.first().timestampMillis
            val lastTs = points.last().timestampMillis
            if (firstTs <= 0L || lastTs <= firstTs || (lastTs - firstTs) <= windowMs) {
                return chart
            }

            val cutoffTs = lastTs - windowMs
            val filtered = points.filter { it.timestampMillis >= cutoffTs }
                .let { slice ->
                    if (slice.size >= 12) slice else points.takeLast(12.coerceAtMost(points.size))
                }
            val spanHours = ((filtered.last().timestampMillis - filtered.first().timestampMillis)
                .coerceAtLeast(0L)) / 3_600_000L
            val relabeled = filtered.map { pt ->
                if (pt.timestampMillis > 0L) {
                    pt.copy(xLabel = pt.timestampMillis.toChartAxisTime(spanHours))
                } else {
                    pt
                }
            }
            return chart.copy(chartData = relabeled)
        }
    }
}