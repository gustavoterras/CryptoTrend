package br.com.terras.app.navigation

import kotlinx.serialization.Serializable

sealed interface Screen {
    @Serializable
    data object CoinsList : Screen

    @Serializable
    data class CoinDetail(
        val id: String,
        val tradingQuote: String? = null,
        val executionMode: String? = null
    ) : Screen

    @Serializable
    data object Portfolio : Screen

    @Serializable
    data object Feeds : Screen

    @Serializable
    data object PortfolioComparison : Screen

    @Serializable
    data object PriceAlerts : Screen

    @Serializable
    data object SimBotReport : Screen

    @Serializable
    data object BinanceLiveReport : Screen

    @Serializable
    data class WebView(val url: String) : Screen
}