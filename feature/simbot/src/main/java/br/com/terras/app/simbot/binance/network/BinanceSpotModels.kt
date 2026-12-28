package br.com.terras.app.simbot.binance.network

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class BinanceServerTimeResponse(
    val serverTime: Long
)

@Serializable
data class BinanceApiRestrictionsResponse(
    val ipRestrict: Boolean = false,
    val createTime: Long = 0L,
    val enableWithdrawals: Boolean = false,
    val enableInternalTransfer: Boolean = false,
    val permitsUniversalTransfer: Boolean = false,
    val enableVanillaOptions: Boolean = false,
    val enableReading: Boolean = false,
    val enableFutures: Boolean = false,
    val enableMargin: Boolean = false,
    val enableSpotAndMarginTrading: Boolean = false
)

@Serializable
data class BinanceBalanceDto(
    val asset: String,
    val free: String,
    val locked: String
)

@Serializable
data class BinanceAccountResponse(
    val canTrade: Boolean = false,
    val canWithdraw: Boolean = false,
    val canDeposit: Boolean = false,
    val balances: List<BinanceBalanceDto> = emptyList()
)

@Serializable
data class BinanceSymbolFilterDto(
    val filterType: String,
    val minPrice: String? = null,
    val maxPrice: String? = null,
    val tickSize: String? = null,
    val minQty: String? = null,
    val maxQty: String? = null,
    val stepSize: String? = null,
    val minNotional: String? = null,
    val maxNotional: String? = null,
    val multiplierUp: String? = null,
    val multiplierDown: String? = null,
    val bidMultiplierUp: String? = null,
    val bidMultiplierDown: String? = null,
    val askMultiplierUp: String? = null,
    val askMultiplierDown: String? = null
)

@Serializable
data class BinanceSymbolInfoDto(
    val symbol: String,
    val status: String,
    val baseAsset: String,
    val quoteAsset: String,
    val filters: List<BinanceSymbolFilterDto> = emptyList()
)

@Serializable
data class BinanceExchangeInfoResponse(
    val symbols: List<BinanceSymbolInfoDto> = emptyList()
)

@Serializable
data class BinanceFillDto(
    val price: String,
    val qty: String,
    val commission: String = "0",
    val commissionAsset: String = ""
)

@Serializable
data class BinanceTickerPriceResponse(
    val symbol: String,
    val price: String
)

@Serializable
data class BinanceMyTradeDto(
    val symbol: String = "",
    val id: Long = 0L,
    val orderId: Long = 0L,
    val price: String = "0",
    val qty: String = "0",
    val quoteQty: String = "0",
    val commission: String = "0",
    val commissionAsset: String = ""
)

@Serializable
data class BinanceOrderResponse(
    val symbol: String,
    val orderId: Long,
    val orderListId: Long = -1L,
    val clientOrderId: String,
    val status: String,
    val side: String,
    val type: String,
    val price: String = "0",
    val origQty: String = "0",
    val executedQty: String = "0",
    val cummulativeQuoteQty: String = "0",
    val fills: List<BinanceFillDto> = emptyList()
)

@Serializable
data class BinanceOrderReportLite(
    val symbol: String,
    val orderId: Long,
    val clientOrderId: String
)

@Serializable
data class BinanceOcoResponse(
    val orderListId: Long,
    val contingencyType: String = "OCO",
    val listStatusType: String = "",
    val listOrderStatus: String = "",
    val listClientOrderId: String = "",
    val orders: List<BinanceOrderReportLite> = emptyList(),
    val orderReports: List<BinanceOrderResponse> = emptyList()
)

@Serializable
data class BinanceExecutionReportEvent(
    @SerialName("e") val eventType: String = "",
    @SerialName("E") val eventTime: Long = 0L,
    @SerialName("s") val symbol: String = "",
    @SerialName("c") val clientOrderId: String = "",
    @SerialName("C") val originalClientOrderId: String = "",
    @SerialName("S") val side: String = "",
    @SerialName("o") val orderType: String = "",
    @SerialName("X") val orderStatus: String = "",
    @SerialName("i") val orderId: Long = 0L,
    @SerialName("g") val orderListId: Long = -1L,
    @SerialName("l") val lastExecutedQty: String = "0",
    @SerialName("z") val cumulativeFilledQty: String = "0",
    @SerialName("L") val lastExecutedPrice: String = "0",
    @SerialName("n") val commissionAmount: String = "0",
    @SerialName("N") val commissionAsset: String? = null
)
