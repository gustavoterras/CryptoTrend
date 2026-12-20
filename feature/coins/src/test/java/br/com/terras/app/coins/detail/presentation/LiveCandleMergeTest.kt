package br.com.terras.app.coins.detail.presentation

import br.com.terras.app.coins.detail.domain.model.DataPoint
import br.com.terras.app.coins.detail.domain.toCoinChartDetailVO
import br.com.terras.app.market.network.CoinbaseHistoricalCandlesServiceImpl
import br.com.terras.app.market.network.LiveCandleTick
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveCandleMergeTest {

    private val bucket0 = 1_764_150_000_000L // aligned to 5m boundary
    private val bucket1 = bucket0 + 300_000L
    private val bucket2 = bucket0 + 600_000L

    private fun basePoint(ts: Long, close: Double) = DataPoint(
        date = "2026-11-26",
        y = close,
        xLabel = "10:00",
        yLabel = "$$close",
        hourLabel = "10:00",
        dayLabel = "26 Nov",
        timestampMillis = ts
    )

    @Test
    fun `mergeLiveCandleIntoChartPoints replaces candle in same 5m bucket with real OHLC`() {
        val existing = listOf(
            basePoint(bucket0, 60_000.0),
            basePoint(bucket1, 60_100.0)
        )
        val candle = LiveCandleTick(
            coinId = "bitcoin",
            vsCurrency = "usd",
            startTimestampMillis = bucket1,
            open = 60_050.0,
            high = 60_400.0,
            low = 59_950.0,
            close = 60_300.0,
            volume = 25.0
        )

        val merged = DetailViewModel.mergeLiveCandleIntoChartPoints(
            existing = existing,
            candle = candle,
            formattedClose = "$60,300.00"
        )

        assertEquals(2, merged.size)
        assertEquals(60_000.0, merged[0].y, 0.01)
        assertEquals(60_300.0, merged[1].y, 0.01)
        assertEquals(60_050.0, merged[1].open!!, 0.01)
        assertEquals(60_400.0, merged[1].high!!, 0.01)
        assertEquals(59_950.0, merged[1].low!!, 0.01)
        assertEquals(25.0, merged[1].volume!!, 0.01)
    }

    @Test
    fun `mergeLiveCandleIntoChartPoints appends new 5m bucket and ignores stale bucket`() {
        val existing = listOf(
            basePoint(bucket0, 60_000.0),
            basePoint(bucket1, 60_100.0)
        )
        val newBucketCandle = LiveCandleTick(
            coinId = "bitcoin",
            vsCurrency = "usd",
            startTimestampMillis = bucket2,
            open = 60_100.0,
            high = 60_500.0,
            low = 60_050.0,
            close = 60_450.0,
            volume = 12.0
        )

        val afterAppend = DetailViewModel.mergeLiveCandleIntoChartPoints(
            existing = existing,
            candle = newBucketCandle,
            formattedClose = "$60,450.00"
        )
        assertEquals(3, afterAppend.size)
        assertEquals(bucket2, afterAppend.last().timestampMillis)

        // Stale candle from bucket0 must be ignored
        val staleCandle = LiveCandleTick(
            coinId = "bitcoin",
            vsCurrency = "usd",
            startTimestampMillis = bucket0,
            open = 59_000.0,
            high = 59_500.0,
            low = 58_900.0,
            close = 59_200.0,
            volume = 5.0
        )
        val afterStale = DetailViewModel.mergeLiveCandleIntoChartPoints(
            existing = afterAppend,
            candle = staleCandle,
            formattedClose = "$59,200.00"
        )
        assertEquals(afterAppend, afterStale)
    }

    @Test
    fun `toCandlePoints preserves authentic OHLC values when present on DataPoint`() {
        val points = listOf(
            DataPoint(
                date = "2026-11-26",
                y = 60_300.0,
                xLabel = "10:05",
                yLabel = "$60,300.00",
                hourLabel = "10:05",
                dayLabel = "26 Nov",
                timestampMillis = bucket1,
                volume = 40.0,
                open = 60_000.0,
                high = 60_600.0,
                low = 59_800.0
            )
        )

        val candles = points.toCandlePoints(targetCount = 1)
        assertEquals(1, candles.size)
        val c = candles.single()
        assertEquals(60_000.0, c.open, 0.01)
        assertEquals(60_600.0, c.high, 0.01)
        assertEquals(59_800.0, c.low, 0.01)
        assertEquals(60_300.0, c.close, 0.01)
        assertEquals(40.0, c.volume!!, 0.01)
    }

    @Test
    fun `mergeLiveCandleBatchIntoChartPoints bootstraps empty chart and upgrades overlapping buckets without OHLC`() {
        val batch = listOf(
            LiveCandleTick("bitcoin", "usd", bucket0, 60_000.0, 60_200.0, 59_900.0, 60_100.0, 10.0),
            LiveCandleTick("bitcoin", "usd", bucket1, 60_100.0, 60_500.0, 60_000.0, 60_400.0, 20.0),
            LiveCandleTick("bitcoin", "usd", bucket2, 60_400.0, 60_800.0, 60_300.0, 60_750.0, 30.0)
        )

        val bootstrapped = DetailViewModel.mergeLiveCandleBatchIntoChartPoints(
            existing = emptyList(),
            candles = batch,
            formatClose = { "$$it" }
        )
        assertEquals(3, bootstrapped.size)
        assertEquals(60_000.0, bootstrapped[0].open!!, 0.01)
        assertEquals(60_750.0, bootstrapped[2].y, 0.01)

        // Existing line-only points get upgraded with real OHLC and newer bucket appended
        val lineOnlyExisting = listOf(
            basePoint(bucket0, 60_050.0),
            basePoint(bucket1, 60_150.0)
        )
        val merged = DetailViewModel.mergeLiveCandleBatchIntoChartPoints(
            existing = lineOnlyExisting,
            candles = batch,
            formatClose = { "$$it" }
        )
        assertEquals(3, merged.size)
        assertEquals(60_100.0, merged[0].y, 0.01)
        assertEquals(60_000.0, merged[0].open!!, 0.01)
        assertEquals(60_400.0, merged[1].y, 0.01)
        assertEquals(60_750.0, merged[2].y, 0.01)
    }

    @Test
    fun `mergeLiveCandleBatchIntoChartPoints scales live volumes to CoinGecko rolling baseline without cliff`() {
        val coinGeckoVol = 35_000_000_000.0
        val existing = listOf(
            basePoint(bucket0, 60_000.0).copy(volume = coinGeckoVol),
            basePoint(bucket1, 60_100.0).copy(volume = coinGeckoVol * 1.02)
        )
        val batch1 = listOf(
            LiveCandleTick("bitcoin", "usd", bucket1, 60_050.0, 60_200.0, 60_000.0, 60_150.0, 10.0),
            LiveCandleTick("bitcoin", "usd", bucket2, 60_150.0, 60_500.0, 60_100.0, 60_400.0, 20.0)
        )

        val merged1 = DetailViewModel.mergeLiveCandleBatchIntoChartPoints(
            existing = existing,
            candles = batch1,
            formatClose = { "$$it" }
        )

        assertEquals(3, merged1.size)
        // First point keeps historical CoinGecko volume, live points stay on same 10^10 order of magnitude
        assertEquals(coinGeckoVol, merged1[0].volume, 1e-3)
        assertTrue(merged1[1].volume > 1_000_000_000.0)
        assertTrue(merged1[2].volume > merged1[1].volume)

        // Subsequent single-candle update when only anchored points remain also stays calibrated
        val followUp = LiveCandleTick(
            coinId = "bitcoin",
            vsCurrency = "usd",
            startTimestampMillis = bucket2 + 300_000L,
            open = 60_400.0,
            high = 60_600.0,
            low = 60_350.0,
            close = 60_550.0,
            volume = 15.0
        )
        val merged2 = DetailViewModel.mergeLiveCandleIntoChartPoints(
            existing = merged1,
            candle = followUp,
            formattedClose = "$60,550.00"
        )
        assertEquals(4, merged2.size)
        assertTrue(merged2.last().volume > 1_000_000_000.0)
    }

    @Test
    fun `mergeLiveCandleBatchIntoMultiDayChartPoints updates and appends bars using CoinGecko volume baseline`() {
        val anchorVol = 20_000_000_000.0
        val t0 = bucket0 - 14_400_000L
        val t1 = bucket0
        val existing = listOf(
            basePoint(t0, 59_500.0).copy(volume = anchorVol),
            basePoint(t1, 60_000.0).copy(volume = anchorVol * 1.05)
        )
        val batch = listOf(
            LiveCandleTick("bitcoin", "usd", t1 + 300_000L, 60_000.0, 60_150.0, 59_950.0, 60_100.0, 10.0),
            LiveCandleTick("bitcoin", "usd", t1 + 600_000L, 60_100.0, 60_300.0, 60_050.0, 60_250.0, 15.0),
            LiveCandleTick("bitcoin", "usd", t1 + 14_400_000L, 60_250.0, 60_500.0, 60_200.0, 60_450.0, 25.0)
        )

        val merged = DetailViewModel.mergeLiveCandleBatchIntoMultiDayChartPoints(
            existing = existing,
            candles = batch,
            formatClose = { "$$it" }
        )

        assertEquals(3, merged.size)
        assertTrue(merged[1].volume > 1_000_000_000.0)
        assertTrue(merged[2].volume > merged[1].volume)
    }

    @Test
    fun `toCandlePoints sums bucket volume for pure OHLCV series and preserves scale for rolling CoinGecko series`() {
        val pureOhlcv = (0 until 6).map { idx ->
            DataPoint(
                date = "2026-11-26",
                y = 60_000.0 + idx * 100.0,
                xLabel = "10:0$idx",
                yLabel = "$60,000",
                hourLabel = "10:0$idx",
                dayLabel = "26 Nov",
                timestampMillis = bucket0 + idx * 300_000L,
                volume = 10.0,
                open = 59_950.0 + idx * 100.0,
                high = 60_050.0 + idx * 100.0,
                low = 59_900.0 + idx * 100.0
            )
        }

        val aggregatedOhlcv = pureOhlcv.toCandlePoints(targetCount = 2)
        assertEquals(2, aggregatedOhlcv.size)
        // 3 points of volume 10.0 per bucket -> sum = 30.0
        assertEquals(30.0, aggregatedOhlcv[0].volume, 1e-6)
        assertEquals(30.0, aggregatedOhlcv[1].volume, 1e-6)

        val coinGeckoRolling = (0 until 6).map { idx ->
            basePoint(bucket0 + idx * 300_000L, 60_000.0 + idx * 50.0)
                .copy(volume = 35_000_000_000.0)
        }
        val aggregatedCoinGecko = coinGeckoRolling.toCandlePoints(targetCount = 2)
        assertEquals(2, aggregatedCoinGecko.size)
        // Should stay on the rolling-24h order of magnitude (~35B * activityFactor), not summed 3x to 105B
        assertTrue(aggregatedCoinGecko[0].volume in 20_000_000_000.0..55_000_000_000.0)
        assertTrue(aggregatedCoinGecko[1].volume in 20_000_000_000.0..55_000_000_000.0)
    }

    @Test
    fun `1h multi-day candle merge rolls over at exact top of hour even when last REST point is mid-hour`() {
        val h03 = java.time.Instant.parse("2026-12-20T03:02:00Z").toEpochMilli()
        val h04Mid = java.time.Instant.parse("2026-12-20T04:55:00Z").toEpochMilli()
        val h04Live = java.time.Instant.parse("2026-12-20T04:55:00Z").toEpochMilli()
        val h05Live = java.time.Instant.parse("2026-12-20T05:00:00Z").toEpochMilli()
        val h0505Live = java.time.Instant.parse("2026-12-20T05:05:00Z").toEpochMilli()

        val existing = listOf(
            basePoint(h03, 86_000.0),
            basePoint(h04Mid, 86_200.0)
        )
        val batch = listOf(
            LiveCandleTick("bitcoin", "usd", h04Live, 86_150.0, 86_300.0, 86_100.0, 86_250.0, 12.0),
            LiveCandleTick("bitcoin", "usd", h05Live, 86_250.0, 86_500.0, 86_200.0, 86_400.0, 18.0),
            LiveCandleTick("bitcoin", "usd", h0505Live, 86_400.0, 86_600.0, 86_350.0, 86_550.0, 15.0)
        )

        val merged = DetailViewModel.mergeLiveCandleBatchIntoMultiDayChartPoints(
            existing = existing,
            candles = batch,
            formatClose = { "$$it" },
            candleIntervalMs = DaysOfChart.HOUR_1.candleIntervalMs
        )

        assertEquals(3, merged.size)
        // 04:00 bar updated in place
        assertEquals(86_250.0, merged[1].y, 0.01)
        assertEquals(86_300.0, merged[1].high!!, 0.01)
        // New 05:00 candle opened immediately at 05:00:00 UTC with aggregated 05:00 + 05:05 OHLCV
        assertEquals(h05Live, merged[2].timestampMillis)
        assertEquals(86_250.0, merged[2].open!!, 0.01)
        assertEquals(86_600.0, merged[2].high!!, 0.01)
        assertEquals(86_200.0, merged[2].low!!, 0.01)
        assertEquals(86_550.0, merged[2].y, 0.01)
        assertEquals(33.0, merged[2].volume, 0.01)
    }

    @Test
    fun `CoinbaseHistoricalCandlesService parses reverse-sorted OHLCV JSON into ascending candles with real wicks`() {
        val rawJson = """
            [
              [1766206800, 86100.0, 86900.0, 86300.0, 86750.0, 320.5],
              [1766203200, 85800.0, 86450.0, 86000.0, 86300.0, 410.2]
            ]
        """.trimIndent()

        val parsed = CoinbaseHistoricalCandlesServiceImpl
            .parseCoinbaseCandlesJson(rawJson)
            ?.toCoinChartDetailVO()

        assertTrue(parsed != null)
        val pts = parsed!!.chartData
        assertEquals(2, pts.size)
        assertEquals(1766203200_000L, pts[0].timestampMillis)
        assertEquals(86_000.0, pts[0].open!!, 0.01)
        assertEquals(86_450.0, pts[0].high!!, 0.01)
        assertEquals(85_800.0, pts[0].low!!, 0.01)
        assertEquals(86_300.0, pts[0].y, 0.01)
        assertEquals(410.2, pts[0].volume, 0.01)

        assertEquals(1766206800_000L, pts[1].timestampMillis)
        assertEquals(86_300.0, pts[1].open!!, 0.01)
        assertEquals(86_900.0, pts[1].high!!, 0.01)
        assertEquals(86_100.0, pts[1].low!!, 0.01)
        assertEquals(86_750.0, pts[1].y, 0.01)
    }
}
