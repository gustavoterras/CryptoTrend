package br.com.terras.app.coins.detail.presentation

import br.com.terras.app.coins.detail.domain.model.DataPoint
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset

class TimeBucketedCandlePointsTest {

    private val utc = ZoneOffset.UTC
    private val fifteenMinMs = DaysOfChart.MINUTES_15.candleIntervalMs
    private val fourHourMs = DaysOfChart.HOUR_4.candleIntervalMs

    private fun pointAt(
        isoUtc: String,
        price: Double,
        volume: Double = 100.0,
        open: Double? = null,
        high: Double? = null,
        low: Double? = null
    ): DataPoint {
        val ts = Instant.parse(isoUtc).toEpochMilli()
        return DataPoint(
            date = isoUtc,
            y = price,
            xLabel = isoUtc,
            yLabel = "$$price",
            hourLabel = isoUtc,
            dayLabel = isoUtc,
            timestampMillis = ts,
            volume = volume,
            open = open,
            high = high,
            low = low
        )
    }

    @Test
    fun `15m timeframe groups irregular timestamps into exact clock-aligned 15-minute candles even when fewer than 48 points`() {
        val points = listOf(
            // Bucket 14:00..14:15
            pointAt("2026-12-18T14:01:20Z", 100.0),
            pointAt("2026-12-18T14:06:45Z", 104.0),
            pointAt("2026-12-18T14:12:10Z", 98.0),
            // Bucket 14:15..14:30
            pointAt("2026-12-18T14:16:05Z", 101.0),
            pointAt("2026-12-18T14:29:59Z", 106.0),
            // Bucket 14:30..14:45 (single live tick)
            pointAt("2026-12-18T14:30:10Z", 107.0)
        )

        val candles = points.toCandlePoints(
            targetCount = DaysOfChart.MINUTES_15.targetCandleCount,
            candleIntervalMs = fifteenMinMs,
            zoneId = utc
        )

        assertEquals(3, candles.size)

        // Candle 0: 14:00 -> 14:15
        assertEquals(Instant.parse("2026-12-18T14:00:00Z").toEpochMilli(), candles[0].startTimestampMillis)
        assertEquals(Instant.parse("2026-12-18T14:15:00Z").toEpochMilli(), candles[0].endTimestampMillis)
        assertEquals("14:00", candles[0].hourLabel)
        assertEquals(100.0, candles[0].open, 1e-6)
        assertEquals(104.0, candles[0].high, 1e-6)
        assertEquals(98.0, candles[0].low, 1e-6)
        assertEquals(98.0, candles[0].close, 1e-6)

        // Candle 1: 14:15 -> 14:30 (open links to previous candle close)
        assertEquals(Instant.parse("2026-12-18T14:15:00Z").toEpochMilli(), candles[1].startTimestampMillis)
        assertEquals(Instant.parse("2026-12-18T14:30:00Z").toEpochMilli(), candles[1].endTimestampMillis)
        assertEquals("14:15", candles[1].hourLabel)
        assertEquals(98.0, candles[1].open, 1e-6)
        assertEquals(106.0, candles[1].high, 1e-6)
        assertEquals(98.0, candles[1].low, 1e-6)
        assertEquals(106.0, candles[1].close, 1e-6)

        // Candle 2: 14:30 -> 14:45
        assertEquals(Instant.parse("2026-12-18T14:30:00Z").toEpochMilli(), candles[2].startTimestampMillis)
        assertEquals(Instant.parse("2026-12-18T14:45:00Z").toEpochMilli(), candles[2].endTimestampMillis)
        assertEquals("14:30", candles[2].hourLabel)
        assertEquals(106.0, candles[2].open, 1e-6)
        assertEquals(107.0, candles[2].close, 1e-6)
    }

    @Test
    fun `appending a new live point does not alter previous historical 15m candles`() {
        val basePoints = listOf(
            pointAt("2026-12-18T14:00:00Z", 100.0, volume = 10.0, open = 99.0, high = 102.0, low = 98.5),
            pointAt("2026-12-18T14:05:00Z", 101.0, volume = 15.0, open = 100.0, high = 103.0, low = 99.5),
            pointAt("2026-12-18T14:10:00Z", 102.0, volume = 20.0, open = 101.0, high = 102.5, low = 100.5),
            pointAt("2026-12-18T14:15:00Z", 103.0, volume = 12.0, open = 102.0, high = 104.0, low = 101.5)
        )
        val beforeLive = basePoints.toCandlePoints(candleIntervalMs = fifteenMinMs, zoneId = utc)
        val afterLive = (basePoints + pointAt("2026-12-18T14:20:00Z", 105.0, volume = 18.0, open = 103.0, high = 106.0, low = 102.5))
            .toCandlePoints(candleIntervalMs = fifteenMinMs, zoneId = utc)

        assertEquals(2, beforeLive.size)
        assertEquals(2, afterLive.size)
        // Historical 14:00 candle stays completely immutable (summed volume 10+15+20 = 45)
        assertEquals(beforeLive[0], afterLive[0])
        assertEquals(45.0, afterLive[0].volume, 1e-6)
        // Active 14:15 candle absorbs the 14:20 live candle (summed volume 12+18 = 30)
        assertEquals(102.0, afterLive[1].open, 1e-6)
        assertEquals(106.0, afterLive[1].high, 1e-6)
        assertEquals(101.5, afterLive[1].low, 1e-6)
        assertEquals(105.0, afterLive[1].close, 1e-6)
        assertEquals(30.0, afterLive[1].volume, 1e-6)
    }

    @Test
    fun `4h timeframe aligns candles to exact 4-hour boundaries`() {
        val points = listOf(
            pointAt("2026-12-18T01:00:00Z", 50.0),
            pointAt("2026-12-18T03:00:00Z", 55.0),
            pointAt("2026-12-18T04:00:00Z", 56.0),
            pointAt("2026-12-18T07:00:00Z", 52.0),
            pointAt("2026-12-18T08:30:00Z", 60.0)
        )

        val candles = points.toCandlePoints(candleIntervalMs = fourHourMs, zoneId = utc)

        assertEquals(3, candles.size)
        assertEquals("00:00", candles[0].hourLabel)
        assertEquals("04:00", candles[1].hourLabel)
        assertEquals("08:00", candles[2].hourLabel)
        assertEquals(fourHourMs, candles[0].endTimestampMillis - candles[0].startTimestampMillis)
        assertEquals(fourHourMs, candles[1].endTimestampMillis - candles[1].startTimestampMillis)
        assertEquals(fourHourMs, candles[2].endTimestampMillis - candles[2].startTimestampMillis)
    }

    @Test
    fun `1d timeframe uses 24-hour daily candles backed by multi-day API history`() {
        val dayMs = 24L * 3_600_000L
        assertEquals("1d", DaysOfChart.DAY.text)
        assertEquals(dayMs, DaysOfChart.DAY.candleIntervalMs)
        assertEquals(30, DaysOfChart.DAY.apiDays)

        val points = listOf(
            pointAt("2026-12-16T02:00:00Z", 90_000.0),
            pointAt("2026-12-16T22:00:00Z", 91_500.0),
            pointAt("2026-12-17T01:00:00Z", 91_200.0),
            pointAt("2026-12-17T18:00:00Z", 92_400.0),
            pointAt("2026-12-18T00:30:00Z", 92_900.0)
        )

        val candles = points.toCandlePoints(
            targetCount = DaysOfChart.DAY.targetCandleCount,
            candleIntervalMs = DaysOfChart.DAY.candleIntervalMs,
            zoneId = utc
        )

        assertEquals(3, candles.size)
        assertEquals(Instant.parse("2026-12-16T00:00:00Z").toEpochMilli(), candles[0].startTimestampMillis)
        assertEquals(Instant.parse("2026-12-17T00:00:00Z").toEpochMilli(), candles[0].endTimestampMillis)
        assertEquals(Instant.parse("2026-12-17T00:00:00Z").toEpochMilli(), candles[1].startTimestampMillis)
        assertEquals(Instant.parse("2026-12-18T00:00:00Z").toEpochMilli(), candles[2].startTimestampMillis)
        assertEquals(dayMs, candles[0].endTimestampMillis - candles[0].startTimestampMillis)
        assertEquals(dayMs, candles[1].endTimestampMillis - candles[1].startTimestampMillis)
        assertEquals(dayMs, candles[2].endTimestampMillis - candles[2].startTimestampMillis)
    }
}
