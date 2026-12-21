package br.com.terras.app.cryptotrend.widget.model

import kotlinx.serialization.Serializable

@Serializable
enum class WidgetType {
    PORTFOLIO,
    FAVORITES,
    SINGLE_COIN,
    SIMBOT
}

@Serializable
enum class WidgetThemeOverride {
    SYSTEM,
    DARK,
    LIGHT
}

@Serializable
enum class WidgetSurfaceOpacity(val alpha: Float) {
    SOLID(1f),
    TRANSLUCENT(0.85f)
}

@Serializable
enum class WidgetSortOrder {
    RECENT,
    CHANGE_DESC,
    CHANGE_ASC,
    PRICE_DESC
}

@Serializable
data class WidgetCoinSnapshot(
    val id: String,
    val symbol: String,
    val name: String,
    val price: Double,
    val change24h: Double? = null,
    val imageUrl: String = "",
    val sparkline7d: List<Double> = emptyList()
)

@Serializable
data class WidgetAllocationSlice(
    val coinId: String,
    val symbol: String,
    val value: Double,
    val sharePercent: Double
)

@Serializable
data class WidgetPortfolioSummary(
    val totalValue: Double = 0.0,
    val change24hValue: Double = 0.0,
    val change24hPercent: Double? = null,
    val hasTransactions: Boolean = false,
    val topAllocations: List<WidgetAllocationSlice> = emptyList(),
    val sparkline7d: List<Double> = emptyList()
)

@Serializable
data class WidgetSimBotPosition(
    val coinId: String,
    val symbol: String,
    val direction: String,
    val unrealizedPnlUsd: Double,
    val status: String
)

@Serializable
data class WidgetSimBotSummary(
    val isActive: Boolean = false,
    val isMonitoring: Boolean = false,
    val profileKey: String = "moderate",
    val openPnlUsd: Double = 0.0,
    val activePositionsCount: Int = 0,
    val maxPositions: Int = 3,
    val monitoredCoinsCount: Int = 0,
    val startedAtMillis: Long? = null,
    val positions: List<WidgetSimBotPosition> = emptyList()
)

@Serializable
data class WidgetRefreshSnapshot(
    val updatedAtMillis: Long = 0L,
    val currency: String = "usd",
    val isOffline: Boolean = false,
    val coinsById: Map<String, WidgetCoinSnapshot> = emptyMap(),
    val favoriteIds: List<String> = emptyList(),
    val portfolioSummary: WidgetPortfolioSummary = WidgetPortfolioSummary(),
    val simBotSummary: WidgetSimBotSummary = WidgetSimBotSummary()
)

@Serializable
data class WidgetInstanceConfig(
    val appWidgetId: Int,
    val widgetType: WidgetType,
    val selectedCoinId: String? = null,
    val themeOverride: WidgetThemeOverride = WidgetThemeOverride.SYSTEM,
    val surfaceOpacity: WidgetSurfaceOpacity = WidgetSurfaceOpacity.SOLID,
    val sortOrder: WidgetSortOrder = WidgetSortOrder.RECENT,
    val maxRows: Int = 5
)

object WidgetDefaults {
    const val DEFAULT_REFRESH_INTERVAL_MINUTES = 30L
    const val DEFAULT_SINGLE_COIN_ID = "bitcoin"
    const val MAX_SPARKLINE_POINTS = 28
    val ALLOWED_INTERVALS_MINUTES = listOf(15L, 30L, 60L)
}
