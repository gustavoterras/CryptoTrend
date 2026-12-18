package br.com.terras.app.coins.detail.domain.model

import androidx.compose.runtime.Immutable
import br.com.terras.app.dsm.ui.component.TrendColor

@Immutable
data class CoinDetailVO(
    val symbol: String,
    val name: String,
    val image: String,
    val marketCapRank: String,
    val price: String,
    val priceChangePercentageList: List<CoinDetailPricePercentageVO>,
    val marketDataList: List<Pair<String, String>>,
    val trendColor: TrendColor,
    val rawPrice: Double = 0.0,
    val extraPriceChangePercentageList: List<CoinDetailPricePercentageVO> = emptyList(),
    val marketDataTrends: Map<String, TrendColor> = emptyMap(),
    val sentiment: CoinDetailSentimentVO? = null,
    val description: String = "",
    val categories: List<String> = emptyList(),
    val platforms: List<CoinDetailPlatformVO> = emptyList(),
    val links: List<CoinDetailLinkVO> = emptyList(),
    val tickers: List<CoinDetailTickerVO> = emptyList(),
    val rawMarketData: CoinDetailRawMarketDataVO? = null
)

@Immutable
data class CoinDetailRawMarketDataVO(
    val marketCapUsd: Double? = null,
    val fdvUsd: Double? = null,
    val tvlUsd: Double? = null,
    val volume24hUsd: Double? = null,
    val high24hUsd: Double? = null,
    val low24hUsd: Double? = null,
    val athValueUsd: Double? = null,
    val athDistancePercent: Double? = null,
    val athDate: String? = null,
    val atlValueUsd: Double? = null,
    val atlDistancePercent: Double? = null,
    val atlDate: String? = null,
    val availableSupply: String? = null,
    val totalSupply: String? = null,
    val maxSupply: String? = null,
    val genesisDate: String? = null,
    val hashingAlgorithm: String? = null,
    val blockTime: String? = null,
    val watchlistUsers: String? = null,
    val lastUpdated: String? = null
)

@Immutable
data class CoinDetailPricePercentageVO(
    val priceChangeTime: String,
    val priceChangeValue: String,
    val trendColor: TrendColor,
    val rawPercentage: Double? = null
)

@Immutable
data class CoinDetailSentimentVO(
    val upPercentage: Double,
    val downPercentage: Double,
    val upLabel: String,
    val downLabel: String,
    val watchlistUsersLabel: String? = null
)

@Immutable
data class CoinDetailPlatformVO(
    val network: String,
    val contractAddress: String,
    val shortAddress: String
)

enum class CoinDetailLinkType {
    WEBSITE,
    WHITEPAPER,
    EXPLORER,
    GITHUB,
    BITBUCKET,
    TWITTER,
    REDDIT,
    FORUM,
    CHAT,
    ANNOUNCEMENTS
}

@Immutable
data class CoinDetailLinkVO(
    val type: CoinDetailLinkType,
    val url: String,
    val hostLabel: String? = null
)

enum class TickerTrustLevel {
    HIGH,
    MEDIUM,
    LOW,
    UNKNOWN
}

@Immutable
data class CoinDetailTickerVO(
    val marketName: String,
    val pairLabel: String,
    val lastPrice: String,
    val volume24h: String,
    val spreadLabel: String? = null,
    val trustLevel: TickerTrustLevel = TickerTrustLevel.UNKNOWN,
    val tradeUrl: String = "",
    val rawLastPriceUsd: Double? = null,
    val rawVolume24hUsd: Double? = null
)