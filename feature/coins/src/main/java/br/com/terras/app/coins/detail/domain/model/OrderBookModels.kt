package br.com.terras.app.coins.detail.domain.model

import androidx.compose.runtime.Immutable

enum class OrderBookMultiplier(val factor: Int, val customStep: Double? = null) {
    X1(1),
    X10(10),
    X50(50),
    X100(100),
    X1000(1000),
    D100(0, 100.0),
    D1000(0, 1000.0);

    val label: String
        get() = when (this) {
            D100 -> "$100"
            D1000 -> "$1,000"
            else -> "${factor}x"
        }

    companion object {
        val DEFAULT: OrderBookMultiplier = X50
    }
}

@Immutable
data class OrderBookMultiplierOptionVO(
    val multiplier: OrderBookMultiplier,
    val stepFormatted: String,
    val step: Double = 0.0
)

@Immutable
data class OrderBookEntryVO(
    val price: Double,
    val priceFormatted: String,
    val size: Double,
    val sizeFormatted: String,
    val cumulativeTotal: Double,
    val depthPercentage: Float
)

@Immutable
data class OrderBookDeepLevelVO(
    val price: Double,
    val priceFormatted: String,
    val size: Double,
    val notional: Double,
    val distancePercentFromSpot: Double
)

@Immutable
data class OrderBookSnapshotVO(
    val pairSymbol: String,
    val bids: List<OrderBookEntryVO>,
    val asks: List<OrderBookEntryVO>,
    val spreadAbsolute: Double,
    val spreadAbsoluteFormatted: String,
    val spreadPercentageFormatted: String,
    val isLive: Boolean,
    val selectedMultiplier: OrderBookMultiplier = OrderBookMultiplier.DEFAULT,
    val selectedStepFormatted: String = "",
    val availableMultipliers: List<OrderBookMultiplierOptionVO> = emptyList(),
    val vsCurrency: String = "usd",
    val deepBids: List<OrderBookDeepLevelVO> = emptyList(),
    val deepAsks: List<OrderBookDeepLevelVO> = emptyList(),
    val midPrice: Double = 0.0
)

sealed interface OrderBookUiState {
    data object Hidden : OrderBookUiState
    data class Collapsed(val pairSymbol: String) : OrderBookUiState
    data class Loading(val pairSymbol: String) : OrderBookUiState
    data class Visible(val snapshot: OrderBookSnapshotVO) : OrderBookUiState
}
