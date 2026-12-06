package br.com.terras.app.coins.list.domain.model

import androidx.compose.runtime.Immutable
import br.com.terras.app.dsm.ui.component.TrendColor

@Immutable
data class CoinVO(
    val id: String,
    val symbol: String,
    val name: String,
    val image: String,
    val marketCapRank: String,
    val price: String,
    val priceChangePercentage: String,
    val trendColor: TrendColor,
    val volume: String = "",
    val rawVolume: Double = 0.0,
    val rawPrice: Double = 0.0,
    val rawPriceChangePercentage: Double = 0.0,
    val sparklinePrices: List<Double> = emptyList(),
    val quoteCurrencyCode: String = ""
)