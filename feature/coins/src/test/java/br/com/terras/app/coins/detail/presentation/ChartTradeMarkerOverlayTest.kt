package br.com.terras.app.coins.detail.presentation

import br.com.terras.app.coins.detail.domain.ChartTradeMarkerVO
import br.com.terras.app.coins.detail.domain.model.DataPoint
import br.com.terras.app.database.portfolio.PortfolioTransactionType
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChartTradeMarkerOverlayTest {

    private val utc: ZoneId = ZoneOffset.UTC

    private fun utcMillis(year: Int, month: Int, day: Int, hour: Int, minute: Int = 0): Long =
        LocalDateTime.of(year, month, day, hour, minute).toInstant(ZoneOffset.UTC).toEpochMilli()

    private fun point(price: Double, timestampMillis: Long): DataPoint = DataPoint(
        date = "",
        y = price,
        xLabel = null,
        yLabel = null,
        timestampMillis = timestampMillis
    )

    private fun marker(
        id: Long = 1L,
        type: PortfolioTransactionType = PortfolioTransactionType.BUY,
        price: Double,
        timestampMillis: Long
    ): ChartTradeMarkerVO = ChartTradeMarkerVO(
        transactionId = id,
        type = type,
        timestampMillis = timestampMillis,
        unitPrice = price,
        quantityFormatted = "0.1",
        unitPriceFormatted = "$$price",
        dateFormatted = "2026-11-29"
    )

    private fun linearPriceToY(minPrice: Double, maxPrice: Double, top: Float = 0f, bottom: Float = 100f): (Double) -> Float {
        return { price ->
            val ratio = ((price - minPrice) / (maxPrice - minPrice)).toFloat()
            bottom - ratio * (bottom - top)
        }
    }

    @Test
    fun `line chart places buy marker on the crossing closest to transaction time`() {
        val data = listOf(
            // Previous day hits 58,500 twice and closes below 58,500 before midnight — must NOT match Nov 29
            point(58_200.0, utcMillis(2026, 11, 28, 20, 0)), // index 0
            point(58_600.0, utcMillis(2026, 11, 28, 21, 0)), // index 1
            point(58_150.0, utcMillis(2026, 11, 28, 23, 0)), // index 2
            // Selected date: Nov 29
            point(58_200.0, utcMillis(2026, 11, 29, 8, 0)),  // index 3
            point(58_600.0, utcMillis(2026, 11, 29, 9, 0)),  // index 4 -> crossing 1 (~08:38)
            point(58_800.0, utcMillis(2026, 11, 29, 10, 0)), // index 5
            point(58_400.0, utcMillis(2026, 11, 29, 11, 0)), // index 6 -> crossing 2 (~10:42)
            point(58_800.0, utcMillis(2026, 11, 29, 12, 0))  // index 7 -> crossing 3 (~11:18)
        )
        val morningTrade = marker(
            id = 1L,
            price = 58_500.0,
            timestampMillis = utcMillis(2026, 11, 29, 8, 40)
        )
        val midMorningTrade = marker(
            id = 2L,
            price = 58_500.0,
            timestampMillis = utcMillis(2026, 11, 29, 10, 45)
        )
        val chartWidth = 700f
        val priceToY = linearPriceToY(minPrice = 58_000.0, maxPrice = 59_000.0, top = 0f, bottom = 100f)

        val positioned = resolveLineTradeMarkers(
            data = data,
            markers = listOf(morningTrade, midMorningTrade),
            chartLeftPx = 0f,
            chartWidth = chartWidth,
            priceToY = priceToY,
            paddingTop = 0f,
            plotBottom = 100f,
            markerRadiusPx = 0f,
            zoneId = utc
        )

        assertEquals(2, positioned.size)
        val morningPos = positioned[0].center
        val seg3StartX = (3f / 7f) * chartWidth // 300f
        val seg3EndX = (4f / 7f) * chartWidth   // 400f
        assertTrue("Expected X inside segment 3..4 [300, 400], was ${morningPos.x}", morningPos.x > seg3StartX && morningPos.x < seg3EndX)
        assertEquals(priceToY(58_500.0), morningPos.y, 0.01f)

        // Verify exact alignment on the rendered horizontal-tangent cubic Bezier curve:
        // yRatio = (58500 - 58200) / (58600 - 58200) = 0.75 => 3s^2 - 2s^3 = 0.75 => s ≈ 0.673648
        // localX = 1.5s - 1.5s^2 + s^3 ≈ 0.6354
        val localX = (morningPos.x - seg3StartX) / (seg3EndX - seg3StartX)
        assertEquals(0.6354f, localX, 0.002f)

        val midMorningPos = positioned[1].center
        val seg5StartX = (5f / 7f) * chartWidth // 500f
        val seg5EndX = (6f / 7f) * chartWidth   // 600f
        assertTrue("Expected X inside segment 5..6 [500, 600], was ${midMorningPos.x}", midMorningPos.x > seg5StartX && midMorningPos.x < seg5EndX)
        assertEquals(priceToY(58_500.0), midMorningPos.y, 0.01f)
    }

    @Test
    fun `line chart midnight-straddling segment only matches crossings occurring on the selected date`() {
        val data = listOf(
            // Straddles midnight: 58,000 at Nov 28 23:00 -> 59,000 at Nov 29 01:00
            // At midnight (midpoint), price is 58,500. So 58,200 happened BEFORE midnight (Nov 28),
            // and 58,800 happened AFTER midnight (Nov 29).
            point(58_000.0, utcMillis(2026, 11, 28, 23, 0)), // index 0
            point(59_000.0, utcMillis(2026, 11, 29, 1, 0)),  // index 1
            point(58_100.0, utcMillis(2026, 11, 29, 4, 0))   // index 2 -> crosses 58,200 on Nov 29
        )
        val chartWidth = 200f
        val priceToY = linearPriceToY(minPrice = 58_000.0, maxPrice = 59_000.0)

        val trade58200OnNov29 = marker(
            id = 1L,
            price = 58_200.0,
            timestampMillis = utcMillis(2026, 11, 29, 3, 30)
        )
        val trade58800OnNov29 = marker(
            id = 2L,
            price = 58_800.0,
            timestampMillis = utcMillis(2026, 11, 29, 0, 40)
        )

        val positioned = resolveLineTradeMarkers(
            data = data,
            markers = listOf(trade58200OnNov29, trade58800OnNov29),
            chartLeftPx = 0f,
            chartWidth = chartWidth,
            priceToY = priceToY,
            paddingTop = 0f,
            plotBottom = 100f,
            markerRadiusPx = 0f,
            zoneId = utc
        )

        assertEquals(2, positioned.size)
        // 58,200 happened before midnight on seg 0..1, so for Nov 29 it must match seg 1..2 (x in 100..200)
        assertTrue("Expected 58,200 on Nov 29 in seg 1..2 (>100), was ${positioned[0].center.x}", positioned[0].center.x > 100f)
        // 58,800 happened after midnight on seg 0..1 (x in 50..100)
        assertTrue(
            "Expected 58,800 on Nov 29 in seg 0..1 after midnight (50..100), was ${positioned[1].center.x}",
            positioned[1].center.x in 50f..100f
        )
    }

    @Test
    fun `line chart uses exact transaction time when curve did not reach trade price near that hour`() {
        val data = listOf(
            point(58_700.0, utcMillis(2026, 11, 29, 8, 0)),  // index 0
            point(58_500.0, utcMillis(2026, 11, 29, 9, 0)),  // index 1 -> crossing far from 12:00
            point(58_800.0, utcMillis(2026, 11, 29, 10, 0)), // index 2
            point(58_750.0, utcMillis(2026, 11, 29, 11, 0)), // index 3
            point(58_850.0, utcMillis(2026, 11, 29, 12, 0))  // index 4
        )
        val trade = marker(
            price = 58_500.0,
            timestampMillis = utcMillis(2026, 11, 29, 11, 30)
        )
        val chartWidth = 400f
        val priceToY = linearPriceToY(minPrice = 58_400.0, maxPrice = 59_000.0)

        val positioned = resolveLineTradeMarkers(
            data = data,
            markers = listOf(trade),
            chartLeftPx = 0f,
            chartWidth = chartWidth,
            priceToY = priceToY,
            paddingTop = 0f,
            plotBottom = 100f,
            markerRadiusPx = 0f,
            zoneId = utc
        )

        assertEquals(1, positioned.size)
        // 11:30 is halfway between index 3 (300f) and index 4 (400f) => 350f
        assertEquals(350f, positioned.first().center.x, 0.5f)
        assertEquals(priceToY(58_500.0), positioned.first().center.y, 0.01f)
    }

    @Test
    fun `line chart resolves daily 1Y points across local calendar timezone`() {
        val saoPaulo = ZoneId.of("America/Sao_Paulo") // UTC-3
        // CoinGecko 1Y daily points anchored at 00:00 UTC (21:00 previous day in Sao Paulo)
        val data = listOf(
            point(57_000.0, utcMillis(2026, 11, 28, 0, 0)), // Nov 27 21:00 -03:00
            point(58_000.0, utcMillis(2026, 11, 29, 0, 0)), // Nov 28 21:00 -03:00
            point(59_000.0, utcMillis(2026, 11, 30, 0, 0)), // Nov 29 21:00 -03:00
            point(60_000.0, utcMillis(2026, 12, 1, 0, 0))   // Nov 30 21:00 -03:00
        )
        val tradeOnNov29Local = marker(
            price = 58_500.0,
            timestampMillis = LocalDateTime.of(2026, 11, 29, 15, 30)
                .atZone(saoPaulo)
                .toInstant()
                .toEpochMilli()
        )
        val chartWidth = 300f
        val priceToY = linearPriceToY(minPrice = 57_000.0, maxPrice = 60_000.0)

        val positioned = resolveLineTradeMarkers(
            data = data,
            markers = listOf(tradeOnNov29Local),
            chartLeftPx = 0f,
            chartWidth = chartWidth,
            priceToY = priceToY,
            paddingTop = 0f,
            plotBottom = 100f,
            markerRadiusPx = 0f,
            zoneId = saoPaulo
        )

        assertEquals(1, positioned.size)
        // Midpoint between index 1 (x=100) and index 2 (x=200) is 150f because 58,500 is midpoint of 58,000..59,000
        assertEquals(150f, positioned.first().center.x, 0.5f)
        assertEquals(priceToY(58_500.0), positioned.first().center.y, 0.01f)
    }

    @Test
    fun `candle chart places marker on candle matching exact transaction time even when earlier candle also hit price`() {
        val candles = listOf(
            // Nov 28 candle containing 58,500 — different date
            CandlePoint(
                open = 58_400.0, high = 58_600.0, low = 58_300.0, close = 58_550.0,
                date = "28/11",
                startTimestampMillis = utcMillis(2026, 11, 28, 20, 0),
                endTimestampMillis = utcMillis(2026, 11, 28, 23, 0)
            ),
            // Nov 29 candle 1: below 58,500
            CandlePoint(
                open = 58_100.0, high = 58_350.0, low = 58_050.0, close = 58_300.0,
                date = "29/11",
                startTimestampMillis = utcMillis(2026, 11, 29, 0, 0),
                endTimestampMillis = utcMillis(2026, 11, 29, 4, 0)
            ),
            // Nov 29 candle 2 (04:00..08:00): also spans 58,500
            CandlePoint(
                open = 58_300.0, high = 58_650.0, low = 58_280.0, close = 58_600.0,
                date = "29/11",
                startTimestampMillis = utcMillis(2026, 11, 29, 4, 0),
                endTimestampMillis = utcMillis(2026, 11, 29, 8, 0)
            ),
            // Nov 29 candle 3 (08:00..12:00): matches trade timestamp 10:30 AND spans 58,500
            CandlePoint(
                open = 58_600.0, high = 58_850.0, low = 58_450.0, close = 58_800.0,
                date = "29/11",
                startTimestampMillis = utcMillis(2026, 11, 29, 8, 0),
                endTimestampMillis = utcMillis(2026, 11, 29, 12, 0)
            )
        )
        val trade = marker(
            price = 58_500.0,
            timestampMillis = utcMillis(2026, 11, 29, 10, 30)
        )
        val chartWidth = 400f // 4 candles -> slotWidth = 100f; centers at 50, 150, 250, 350
        val priceToY = linearPriceToY(minPrice = 58_000.0, maxPrice = 59_000.0)

        val positioned = resolveCandleTradeMarkers(
            candles = candles,
            markers = listOf(trade),
            chartLeftPx = 0f,
            chartWidth = chartWidth,
            priceToY = priceToY,
            paddingTop = 0f,
            chartBottom = 100f,
            markerRadiusPx = 0f,
            zoneId = utc
        )

        assertEquals(1, positioned.size)
        assertEquals(350f, positioned.first().center.x, 0.01f) // center of index 3 (08:00..12:00)
        assertEquals(priceToY(58_500.0), positioned.first().center.y, 0.01f)
    }

    @Test
    fun `candle chart keeps exact time candle even when trade price has slight spread outside candle range`() {
        val candles = listOf(
            CandlePoint(
                open = 58_700.0, high = 58_900.0, low = 58_650.0, close = 58_800.0,
                date = "29/11",
                startTimestampMillis = utcMillis(2026, 11, 29, 0, 0),
                endTimestampMillis = utcMillis(2026, 11, 29, 4, 0)
            ),
            CandlePoint(
                open = 58_600.0, high = 58_750.0, low = 58_550.0, close = 58_700.0,
                date = "29/11",
                startTimestampMillis = utcMillis(2026, 11, 29, 4, 0),
                endTimestampMillis = utcMillis(2026, 11, 29, 8, 0)
            ),
            CandlePoint(
                open = 58_700.0, high = 58_800.0, low = 58_580.0, close = 58_780.0,
                date = "29/11",
                startTimestampMillis = utcMillis(2026, 11, 29, 8, 0),
                endTimestampMillis = utcMillis(2026, 11, 29, 12, 0)
            )
        )
        val trade = marker(
            price = 58_500.0,
            timestampMillis = utcMillis(2026, 11, 29, 9, 15)
        )
        val chartWidth = 300f // 3 candles -> slotWidth = 100f; centers at 50, 150, 250
        val priceToY = linearPriceToY(minPrice = 58_400.0, maxPrice = 59_000.0)

        val positioned = resolveCandleTradeMarkers(
            candles = candles,
            markers = listOf(trade),
            chartLeftPx = 0f,
            chartWidth = chartWidth,
            priceToY = priceToY,
            paddingTop = 0f,
            chartBottom = 100f,
            markerRadiusPx = 0f,
            zoneId = utc
        )

        assertEquals(1, positioned.size)
        assertEquals(250f, positioned.first().center.x, 0.01f) // candle containing 09:15 (index 2)
    }

    @Test
    fun `filterVisibleTradeMarkers includes markers whose calendar day overlaps chart range and excludes older dates`() {
        val minTs = utcMillis(2026, 11, 28, 14, 0)
        val maxTs = utcMillis(2026, 11, 29, 14, 0)

        val earlierOnStartDay = marker(id = 1L, price = 58_500.0, timestampMillis = utcMillis(2026, 11, 28, 8, 0))
        val todayMarker = marker(id = 2L, price = 58_500.0, timestampMillis = utcMillis(2026, 11, 29, 10, 0))
        val olderDateMarker = marker(id = 3L, price = 58_500.0, timestampMillis = utcMillis(2026, 11, 27, 23, 0))

        val visible = filterVisibleTradeMarkers(
            markers = listOf(earlierOnStartDay, todayMarker, olderDateMarker),
            minTimestampMillis = minTs,
            maxTimestampMillis = maxTs,
            zoneId = utc
        )

        assertEquals(listOf(1L, 2L), visible.map { it.transactionId })
    }
}
