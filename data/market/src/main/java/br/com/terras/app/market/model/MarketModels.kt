package br.com.terras.app.market.model

import br.com.terras.app.common.onchain.BlockchainNetwork
import br.com.terras.app.common.onchain.CoinPlatformContract
import br.com.terras.app.common.onchain.ExchangeFlowSummary
import br.com.terras.app.common.onchain.OrderBookWhaleWalls
import br.com.terras.app.market.analysis.ConfluenceSessionSnapshot
import br.com.terras.app.market.analysis.TradingConfluenceResult
import br.com.terras.app.market.analysis.TradingHorizon
import br.com.terras.app.market.network.LiveTradeFlowSnapshot

enum class MarketStreamConnectionStatus {
    IDLE,
    CONNECTING,
    CONNECTED,
    RECONNECTING,
    UNAVAILABLE
}

data class MarketPriceChange(
    val periodLabel: String,
    val formattedValue: String = "",
    val rawPercentage: Double? = null
)

data class MarketSentiment(
    val upPercentage: Double,
    val downPercentage: Double
)

/**
 * UI-independent market metadata for a coin, shared by the 5-pillar confluence engine,
 * the live [br.com.terras.app.market.hub.MarketStreamHub], the simulation bot, and alerts.
 */
data class MarketCoinMetadata(
    val coinId: String,
    val symbol: String,
    val name: String = "",
    val imageUrl: String = "",
    val spotPriceUsd: Double = 0.0,
    val priceChanges: List<MarketPriceChange> = emptyList(),
    val sentiment: MarketSentiment? = null,
    val platforms: List<CoinPlatformContract> = emptyList()
)

/**
 * Pure OHLCV market candle bar (UTC epoch milliseconds), free of UI formatting.
 */
data class MarketCandlePoint(
    val timestampMillis: Long,
    val open: Double?,
    val high: Double?,
    val low: Double?,
    val close: Double,
    val volume: Double = 0.0
)

/**
 * Identifies a coin to monitor in [br.com.terras.app.market.hub.MarketStreamHub].
 */
data class MarketCoinTarget(
    val coinId: String,
    val symbol: String = "",
    val name: String = "",
    val imageUrl: String = ""
)

/**
 * Live unified market & 5-pillar confluence snapshot emitted by
 * [br.com.terras.app.market.hub.MarketStreamHub] for a single coin.
 */
data class MarketCoinStreamState(
    val coinId: String,
    val symbol: String,
    val name: String = "",
    val imageUrl: String = "",
    val horizon: TradingHorizon = TradingHorizon.SHORT_TERM,
    val spotPriceUsd: Double = 0.0,
    val lastPriceUpdateMillis: Long = 0L,
    val connectionStatus: MarketStreamConnectionStatus = MarketStreamConnectionStatus.IDLE,
    val candles: List<MarketCandlePoint> = emptyList(),
    val isChartLoading: Boolean = true,
    val orderBookSnapshot: OrderBookSnapshotVO? = null,
    val orderBookWalls: OrderBookWhaleWalls? = null,
    val isOrderBookLoading: Boolean = false,
    val isOrderBookUnavailable: Boolean = false,
    val tradeFlow: LiveTradeFlowSnapshot? = null,
    val exchangeFlow: ExchangeFlowSummary = ExchangeFlowSummary.EMPTY,
    val supportedNetworks: List<BlockchainNetwork> = emptyList(),
    val hasLoadedWhaleData: Boolean = false,
    val isWhaleLoading: Boolean = false,
    val metadata: MarketCoinMetadata? = null,
    val confluenceSession: ConfluenceSessionSnapshot? = null
) {
    val confluenceResult: TradingConfluenceResult?
        get() = confluenceSession?.currentResult
}
