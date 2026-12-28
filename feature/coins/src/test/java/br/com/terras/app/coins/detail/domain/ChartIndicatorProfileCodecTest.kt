package br.com.terras.app.coins.detail.domain

import br.com.terras.app.database.indicators.ChartIndicatorProfileRecord
import br.com.terras.app.database.indicators.SavedChartIndicatorSetup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChartIndicatorProfileCodecTest {

    @Test
    fun `WHEN custom ChartIndicatorConfig is encoded and decoded THEN all fields round-trip accurately`() {
        val custom = ChartIndicatorConfig.fromCustomLines(
            maLines = listOf(
                IndicatorLineSpec(5, ChartIndicatorConfig.COLOR_EMERALD),
                IndicatorLineSpec(20, ChartIndicatorConfig.COLOR_SKY),
                IndicatorLineSpec(60, ChartIndicatorConfig.COLOR_ORANGE)
            ),
            emaLines = listOf(
                IndicatorLineSpec(9, ChartIndicatorConfig.COLOR_PURPLE)
            ),
            bollPeriod = 22,
            bollStdDevMultiplier = 2.4,
            bollUpperColorHex = ChartIndicatorConfig.COLOR_INDIGO,
            bollMiddleColorHex = ChartIndicatorConfig.COLOR_AMBER,
            bollLowerColorHex = ChartIndicatorConfig.COLOR_EMERALD,
            volMaLines = listOf(
                IndicatorLineSpec(7, ChartIndicatorConfig.COLOR_ROSE)
            ),
            rsiLines = listOf(
                IndicatorLineSpec(6, ChartIndicatorConfig.COLOR_AMBER),
                IndicatorLineSpec(12, ChartIndicatorConfig.COLOR_SKY),
                IndicatorLineSpec(24, ChartIndicatorConfig.COLOR_PURPLE)
            ),
            vwapDays = 14,
            vwapLineColorHex = ChartIndicatorConfig.COLOR_ORANGE,
            vwapShowBands = true,
            vwapStdDevMultiplier = 1.8,
            vwapBandColorHex = ChartIndicatorConfig.COLOR_ROSE,
            wallZonePercents = listOf(0.8, 2.0, 4.5)
        )

        val setup = ChartIndicatorProfileCodec.toSavedSetup(
            activeOverlay = ChartOverlayIndicator.BOLL,
            isVwapEnabled = true,
            isVolumeEnabled = true,
            isRsiEnabled = true,
            isWallsEnabled = true,
            config = custom
        )
        val decoded = ChartIndicatorProfileCodec.decodeSetup(setup)

        assertEquals(ChartOverlayIndicator.BOLL, decoded.activeOverlay)
        assertTrue(decoded.isVwapEnabled)
        assertTrue(decoded.isVolumeEnabled)
        assertTrue(decoded.isRsiEnabled)
        assertTrue(decoded.isWallsEnabled)
        assertEquals(custom, decoded.config)
    }

    @Test
    fun `WHEN malformed json or unknown overlay is decoded THEN falls back safely to defaults`() {
        val malformedSetup = SavedChartIndicatorSetup(
            activeOverlay = "INVALID_OVERLAY",
            isVwapEnabled = true,
            isVolumeEnabled = false,
            isRsiEnabled = false,
            isWallsEnabled = false,
            configJson = "{not_valid_json"
        )

        val decoded = ChartIndicatorProfileCodec.decodeSetup(malformedSetup)

        assertEquals(ChartOverlayIndicator.NONE, decoded.activeOverlay)
        assertTrue(decoded.isVwapEnabled)
        assertFalse(decoded.isVolumeEnabled)
        assertEquals(ChartIndicatorConfig(), decoded.config)
    }

    @Test
    fun `WHEN profile record is mapped to UI model THEN builds concise indicator summary and distinct colors`() {
        val config = ChartIndicatorConfig(
            maShortPeriod = 9,
            maLongPeriod = 21,
            vwapDays = 3,
            wallZonePercents = listOf(1.5)
        )
        val setup = ChartIndicatorProfileCodec.toSavedSetup(
            activeOverlay = ChartOverlayIndicator.MA,
            isVwapEnabled = true,
            isVolumeEnabled = false,
            isRsiEnabled = true,
            isWallsEnabled = true,
            config = config
        )
        val record = ChartIndicatorProfileRecord(
            id = 42L,
            name = "Scalping",
            setup = setup,
            createdAtMillis = 100L,
            updatedAtMillis = 200L
        )

        val uiModel = ChartIndicatorProfileCodec.toUiModel(record)

        assertEquals(42L, uiModel.id)
        assertEquals("Scalping", uiModel.name)
        assertEquals(4, uiModel.activeCount)
        assertEquals("MA(9/21) • VWAP(3d) • RSI(6/14) • WALLS", uiModel.activeIndicatorsSummary)
        assertTrue(uiModel.colorHexes.size in 1..4)
    }

    @Test
    fun `WHEN keltner and fibonacci configs are encoded and decoded THEN all fields and flags round-trip`() {
        val custom = ChartIndicatorConfig.fromCustomLines(
            maLines = ChartIndicatorConfig.defaultMaLines(),
            emaLines = ChartIndicatorConfig.defaultEmaLines(),
            bollPeriod = 20,
            bollStdDevMultiplier = 2.0,
            keltnerEmaPeriod = 21,
            keltnerAtrPeriod = 10,
            keltnerMultiplier = 2.0,
            keltnerShowFill = false,
            keltnerUpperColorHex = ChartIndicatorConfig.COLOR_SKY,
            keltnerMiddleColorHex = ChartIndicatorConfig.COLOR_TEAL_MID,
            keltnerLowerColorHex = ChartIndicatorConfig.COLOR_INDIGO,
            fibAutoRange = false,
            fibLookbackCandles = 80,
            fibShowGoldenZone = true,
            fibShowLabels = false,
            fibShowGuideLine = false,
            fibLevels = listOf(0.0, 0.382, 0.5, 0.618, 1.0),
            fibColorHex = ChartIndicatorConfig.COLOR_ORANGE
        )

        val setup = ChartIndicatorProfileCodec.toSavedSetup(
            activeOverlay = ChartOverlayIndicator.NONE,
            isVwapEnabled = false,
            isKeltnerEnabled = true,
            isFibonacciEnabled = true,
            isVolumeEnabled = false,
            isRsiEnabled = false,
            isWallsEnabled = false,
            config = custom
        )
        val decoded = ChartIndicatorProfileCodec.decodeSetup(setup)

        assertTrue(decoded.isKeltnerEnabled)
        assertTrue(decoded.isFibonacciEnabled)
        assertEquals(custom, decoded.config)
        assertTrue(decoded.config.isValid())

        val uiModel = ChartIndicatorProfileCodec.toUiModel(
            ChartIndicatorProfileRecord(
                id = 7L,
                name = "KC+FIB",
                setup = setup,
                createdAtMillis = 100L,
                updatedAtMillis = 200L
            )
        )
        assertEquals(2, uiModel.activeCount)
        assertTrue(uiModel.activeIndicatorsSummary.contains("KC(21)"))
        assertTrue(uiModel.activeIndicatorsSummary.contains("FIB"))
    }
}
