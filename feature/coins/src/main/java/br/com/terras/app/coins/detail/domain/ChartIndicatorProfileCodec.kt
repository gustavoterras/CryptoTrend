package br.com.terras.app.coins.detail.domain

import androidx.compose.runtime.Immutable
import br.com.terras.app.database.indicators.ChartIndicatorProfileRecord
import br.com.terras.app.database.indicators.SavedChartIndicatorSetup
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.Locale

@Immutable
data class DecodedChartIndicatorSetup(
    val activeOverlay: ChartOverlayIndicator,
    val isVwapEnabled: Boolean,
    val isVolumeEnabled: Boolean,
    val isRsiEnabled: Boolean,
    val isWallsEnabled: Boolean,
    val config: ChartIndicatorConfig
)

@Immutable
data class ChartIndicatorProfileUiModel(
    val id: Long,
    val name: String,
    val activeIndicatorsSummary: String,
    val colorHexes: List<Long>,
    val activeCount: Int,
    val updatedAtMillis: Long
)

object ChartIndicatorProfileCodec {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Serializable
    private data class SerializableLineSpec(
        val period: Int,
        val colorHex: Long
    )

    @Serializable
    private data class SerializableIndicatorConfig(
        val maShortPeriod: Int = ChartIndicatorConfig.DEFAULT_MA_SHORT,
        val maLongPeriod: Int = ChartIndicatorConfig.DEFAULT_MA_LONG,
        val emaShortPeriod: Int = ChartIndicatorConfig.DEFAULT_EMA_SHORT,
        val emaLongPeriod: Int = ChartIndicatorConfig.DEFAULT_EMA_LONG,
        val bollPeriod: Int = ChartIndicatorConfig.DEFAULT_BOLL_PERIOD,
        val bollStdDevMultiplier: Double = ChartIndicatorConfig.DEFAULT_BOLL_STD_DEV,
        val maLines: List<SerializableLineSpec> = emptyList(),
        val emaLines: List<SerializableLineSpec> = emptyList(),
        val volMaLines: List<SerializableLineSpec> = emptyList(),
        val rsiLines: List<SerializableLineSpec> = emptyList(),
        val bollUpperColorHex: Long = ChartIndicatorConfig.COLOR_AMBER,
        val bollMiddleColorHex: Long = ChartIndicatorConfig.COLOR_SKY,
        val bollLowerColorHex: Long = ChartIndicatorConfig.COLOR_ROSE,
        val vwapDays: Int = ChartIndicatorConfig.DEFAULT_VWAP_DAYS,
        val vwapLineColorHex: Long = ChartIndicatorConfig.COLOR_SKY,
        val vwapShowBands: Boolean = false,
        val vwapStdDevMultiplier: Double = ChartIndicatorConfig.DEFAULT_VWAP_STD_DEV,
        val vwapBandColorHex: Long = ChartIndicatorConfig.COLOR_INDIGO,
        val wallZonePercents: List<Double> = ChartIndicatorConfig.DEFAULT_WALL_PERCENTS,
        val useCustomLineList: Boolean = false
    )

    fun encodeConfig(config: ChartIndicatorConfig): String {
        val dto = SerializableIndicatorConfig(
            maShortPeriod = config.maShortPeriod,
            maLongPeriod = config.maLongPeriod,
            emaShortPeriod = config.emaShortPeriod,
            emaLongPeriod = config.emaLongPeriod,
            bollPeriod = config.bollPeriod,
            bollStdDevMultiplier = config.bollStdDevMultiplier,
            maLines = config.maLines.map { SerializableLineSpec(it.period, it.colorHex) },
            emaLines = config.emaLines.map { SerializableLineSpec(it.period, it.colorHex) },
            volMaLines = config.volMaLines.map { SerializableLineSpec(it.period, it.colorHex) },
            rsiLines = config.rsiLines.map { SerializableLineSpec(it.period, it.colorHex) },
            bollUpperColorHex = config.bollUpperColorHex,
            bollMiddleColorHex = config.bollMiddleColorHex,
            bollLowerColorHex = config.bollLowerColorHex,
            vwapDays = config.vwapDays,
            vwapLineColorHex = config.vwapLineColorHex,
            vwapShowBands = config.vwapShowBands,
            vwapStdDevMultiplier = config.vwapStdDevMultiplier,
            vwapBandColorHex = config.vwapBandColorHex,
            wallZonePercents = config.wallZonePercents,
            useCustomLineList = config.useCustomLineList
        )
        return json.encodeToString(dto)
    }

    fun decodeConfig(configJson: String): ChartIndicatorConfig {
        if (configJson.isBlank()) return ChartIndicatorConfig()
        val parsed = runCatching {
            json.decodeFromString<SerializableIndicatorConfig>(configJson)
        }.getOrNull() ?: return ChartIndicatorConfig()

        val candidate = ChartIndicatorConfig(
            maShortPeriod = parsed.maShortPeriod,
            maLongPeriod = parsed.maLongPeriod,
            emaShortPeriod = parsed.emaShortPeriod,
            emaLongPeriod = parsed.emaLongPeriod,
            bollPeriod = parsed.bollPeriod,
            bollStdDevMultiplier = parsed.bollStdDevMultiplier,
            maLines = parsed.maLines.map { IndicatorLineSpec(it.period, it.colorHex) }
                .ifEmpty { ChartIndicatorConfig.defaultMaLines(parsed.maShortPeriod, parsed.maLongPeriod) },
            emaLines = parsed.emaLines.map { IndicatorLineSpec(it.period, it.colorHex) }
                .ifEmpty { ChartIndicatorConfig.defaultEmaLines(parsed.emaShortPeriod, parsed.emaLongPeriod) },
            volMaLines = parsed.volMaLines.map { IndicatorLineSpec(it.period, it.colorHex) }
                .ifEmpty { ChartIndicatorConfig.defaultVolMaLines() },
            rsiLines = parsed.rsiLines.map { IndicatorLineSpec(it.period, it.colorHex) }
                .ifEmpty { ChartIndicatorConfig.defaultRsiLines() },
            bollUpperColorHex = parsed.bollUpperColorHex,
            bollMiddleColorHex = parsed.bollMiddleColorHex,
            bollLowerColorHex = parsed.bollLowerColorHex,
            vwapDays = parsed.vwapDays,
            vwapLineColorHex = parsed.vwapLineColorHex,
            vwapShowBands = parsed.vwapShowBands,
            vwapStdDevMultiplier = parsed.vwapStdDevMultiplier,
            vwapBandColorHex = parsed.vwapBandColorHex,
            wallZonePercents = parsed.wallZonePercents.ifEmpty { ChartIndicatorConfig.DEFAULT_WALL_PERCENTS },
            useCustomLineList = parsed.useCustomLineList
        )
        return if (candidate.isValid()) candidate else ChartIndicatorConfig()
    }

    fun toSavedSetup(
        activeOverlay: ChartOverlayIndicator,
        isVwapEnabled: Boolean,
        isVolumeEnabled: Boolean,
        isRsiEnabled: Boolean,
        isWallsEnabled: Boolean,
        config: ChartIndicatorConfig
    ): SavedChartIndicatorSetup {
        val normalizedOverlay = when (activeOverlay) {
            ChartOverlayIndicator.MA,
            ChartOverlayIndicator.EMA,
            ChartOverlayIndicator.BOLL -> activeOverlay.name
            else -> ChartOverlayIndicator.NONE.name
        }
        return SavedChartIndicatorSetup(
            activeOverlay = normalizedOverlay,
            isVwapEnabled = isVwapEnabled,
            isVolumeEnabled = isVolumeEnabled,
            isRsiEnabled = isRsiEnabled,
            isWallsEnabled = isWallsEnabled,
            configJson = encodeConfig(config)
        )
    }

    fun decodeSetup(setup: SavedChartIndicatorSetup): DecodedChartIndicatorSetup {
        val overlay = when (setup.activeOverlay.trim().uppercase(Locale.US)) {
            ChartOverlayIndicator.MA.name -> ChartOverlayIndicator.MA
            ChartOverlayIndicator.EMA.name -> ChartOverlayIndicator.EMA
            ChartOverlayIndicator.BOLL.name -> ChartOverlayIndicator.BOLL
            else -> ChartOverlayIndicator.NONE
        }
        return DecodedChartIndicatorSetup(
            activeOverlay = overlay,
            isVwapEnabled = setup.isVwapEnabled,
            isVolumeEnabled = setup.isVolumeEnabled,
            isRsiEnabled = setup.isRsiEnabled,
            isWallsEnabled = setup.isWallsEnabled,
            config = decodeConfig(setup.configJson)
        )
    }

    fun toUiModel(record: ChartIndicatorProfileRecord): ChartIndicatorProfileUiModel {
        val decoded = decodeSetup(record.setup)
        val cfg = decoded.config
        val parts = mutableListOf<String>()
        val dots = mutableListOf<Long>()

        when (decoded.activeOverlay) {
            ChartOverlayIndicator.MA -> {
                parts += "MA(${cfg.maLines.joinToString("/") { it.period.toString() }})"
                dots += cfg.maLines.map { it.colorHex }
            }
            ChartOverlayIndicator.EMA -> {
                parts += "EMA(${cfg.emaLines.joinToString("/") { it.period.toString() }})"
                dots += cfg.emaLines.map { it.colorHex }
            }
            ChartOverlayIndicator.BOLL -> {
                parts += "BOLL(${cfg.bollPeriod})"
                dots += listOf(cfg.bollUpperColorHex, cfg.bollMiddleColorHex, cfg.bollLowerColorHex)
            }
            else -> Unit
        }
        if (decoded.isVwapEnabled) {
            parts += "VWAP(${cfg.vwapDays}d)"
            dots += cfg.vwapLineColorHex
        }
        if (decoded.isVolumeEnabled) {
            parts += "VOL"
            dots += cfg.volMaLines.map { it.colorHex }
        }
        if (decoded.isRsiEnabled) {
            parts += "RSI(${cfg.rsiLines.joinToString("/") { it.period.toString() }})"
            dots += cfg.rsiLines.map { it.colorHex }
        }
        if (decoded.isWallsEnabled) {
            parts += "WALLS"
            dots += listOf(ChartIndicatorConfig.COLOR_EMERALD, ChartIndicatorConfig.COLOR_ROSE)
        }

        val activeCount =
            (if (decoded.activeOverlay != ChartOverlayIndicator.NONE) 1 else 0) +
                (if (decoded.isVwapEnabled) 1 else 0) +
                (if (decoded.isVolumeEnabled) 1 else 0) +
                (if (decoded.isRsiEnabled) 1 else 0) +
                (if (decoded.isWallsEnabled) 1 else 0)

        return ChartIndicatorProfileUiModel(
            id = record.id,
            name = record.name,
            activeIndicatorsSummary = parts.joinToString(" • "),
            colorHexes = dots.distinct().take(4),
            activeCount = activeCount,
            updatedAtMillis = record.updatedAtMillis
        )
    }
}
