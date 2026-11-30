package br.com.terras.app.coins.list.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

@Serializable
data class RwaMarketResponse(
    @SerialName("id") val id: String = "",
    @SerialName("symbol") val symbol: String = "",
    @SerialName("name") val name: String = "",
    @SerialName("asset_type") val assetType: String = "",
    @SerialName("image") val image: JsonElement? = null,
    @SerialName("tokenized_market_data") val tokenizedMarketData: RwaTokenizedMarketDataResponse? = null,
    @SerialName("current_price") val flatCurrentPrice: Double? = null,
    @SerialName("market_cap") val flatMarketCap: Double? = null,
    @SerialName("total_volume") val flatTotalVolume: Double? = null,
    @SerialName("price_change_percentage_24h") val flatPriceChangePercentage24h: Double? = null
) {
    fun resolveImageUrl(): String = extractImageUrl(image)
}

@Serializable
data class RwaTokenizedMarketDataResponse(
    @SerialName("current_price") val currentPrice: Double? = null,
    @SerialName("market_cap") val marketCap: Double? = null,
    @SerialName("total_volume") val totalVolume: Double? = null,
    @SerialName("high_24h") val high24h: Double? = null,
    @SerialName("low_24h") val low24h: Double? = null,
    @SerialName("price_change_24h") val priceChange24h: Double? = null,
    @SerialName("price_change_percentage_24h") val priceChangePercentage24h: Double? = null,
    @SerialName("price_change_percentage_1h_in_currency") val priceChangePercentage1h: Double? = null,
    @SerialName("price_change_percentage_24h_in_currency") val priceChangePercentage24hInCurrency: Double? = null,
    @SerialName("price_change_percentage_7d_in_currency") val priceChangePercentage7d: Double? = null,
    @SerialName("price_change_percentage_30d_in_currency") val priceChangePercentage30d: Double? = null,
    @SerialName("sparkline_in_7d") val sparklineIn7d: SparklineResponse? = null,
    @SerialName("last_updated") val lastUpdated: String? = null
)

@Serializable
data class RwaDetailResponse(
    @SerialName("id") val id: String = "",
    @SerialName("symbol") val symbol: String = "",
    @SerialName("name") val name: String = "",
    @SerialName("asset_type") val assetType: String = "",
    @SerialName("image") val image: JsonElement? = null,
    @SerialName("tokenized_market_data") val tokenizedMarketData: RwaTokenizedMarketDataResponse? = null,
    @SerialName("tokens") val tokens: List<RwaTokenItemResponse> = emptyList()
) {
    fun resolveImageUrl(): String = extractImageUrl(image)
}

@Serializable
data class RwaTokenItemResponse(
    @SerialName("id") val id: String = "",
    @SerialName("symbol") val symbol: String = "",
    @SerialName("name") val name: String = "",
    @SerialName("issuer_details") val issuerDetails: RwaIssuerDetailsResponse? = null,
    @SerialName("perps_market_data") val perpsMarketData: RwaPerpsMarketDataResponse? = null
)

@Serializable
data class RwaIssuerDetailsResponse(
    @SerialName("id") val id: String = "",
    @SerialName("name") val name: String = ""
)

@Serializable
data class RwaPerpsMarketDataResponse(
    @SerialName("volume_24h") val volume24h: Double? = null,
    @SerialName("open_interest_24h") val openInterest24h: Double? = null
)

private fun extractImageUrl(image: JsonElement?): String {
    val el = image ?: return ""
    return when (el) {
        is JsonPrimitive -> el.contentOrNull.orEmpty()
        is JsonObject -> {
            el["large"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                ?: el["small"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                ?: el["thumb"]?.jsonPrimitive?.contentOrNull.orEmpty()
        }
        else -> ""
    }
}
