package br.com.terras.app.coins.list.domain.model

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import br.com.terras.app.cryptotrend.core.dsm.R
import br.com.terras.app.dsm.ui.component.TrendColor

enum class RwaAssetTypeFilter(
    val apiValue: String?,
    @StringRes val labelRes: Int
) {
    ALL(null, R.string.rwa_filter_all),
    STOCK("stock", R.string.rwa_filter_stock),
    COMMODITY("commodity", R.string.rwa_filter_commodity),
    ETF("etf", R.string.rwa_filter_etf)
}

@Immutable
data class RwaVO(
    val id: String,
    val symbol: String,
    val name: String,
    val assetType: String,
    val image: String,
    val rank: String,
    val price: String,
    val priceChangePercentage: String,
    val trendColor: TrendColor,
    val volume: String = "",
    val marketCap: String = "",
    val high24h: String = "",
    val low24h: String = "",
    val change7d: String = "",
    val change7dTrend: TrendColor = TrendColor.NONE,
    val change30d: String = "",
    val change30dTrend: TrendColor = TrendColor.NONE,
    val rawVolume: Double = 0.0,
    val rawPrice: Double = 0.0,
    val rawMarketCap: Double = 0.0,
    val rawPriceChangePercentage: Double = 0.0,
    val sparklinePrices: List<Double> = emptyList(),
    val quoteCurrencyCode: String = ""
)

@Immutable
data class RwaTokenVO(
    val id: String,
    val symbol: String,
    val name: String,
    val issuerName: String,
    val perpsVolume24h: String = ""
)

@Immutable
data class RwaDetailVO(
    val overview: RwaVO,
    val tokens: List<RwaTokenVO>
)
