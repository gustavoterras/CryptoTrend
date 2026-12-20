package br.com.terras.app.coins.detail.domain

import br.com.terras.app.coins.detail.domain.model.CoinChartDetailVO
import br.com.terras.app.coins.detail.domain.model.CoinDetailVO
import br.com.terras.app.coins.detail.domain.model.DataPoint
import br.com.terras.app.common.formatLivePrice
import br.com.terras.app.common.onchain.BlockchainNetwork
import br.com.terras.app.common.onchain.CoinPlatformContract
import br.com.terras.app.common.onchain.ExchangeFlowSummary
import br.com.terras.app.common.onchain.OrderBookWhaleWalls
import br.com.terras.app.common.toChartAxisTime
import br.com.terras.app.common.toChartDay
import br.com.terras.app.common.toChartHour
import br.com.terras.app.common.toFormatDate
import br.com.terras.app.market.analysis.TradingConfluenceInput
import br.com.terras.app.market.analysis.TradingHorizon
import br.com.terras.app.market.analysis.TradingVerdict
import br.com.terras.app.market.model.MarketCandlePoint
import br.com.terras.app.market.model.MarketCoinMetadata
import br.com.terras.app.market.model.MarketPriceChange
import br.com.terras.app.market.model.MarketSentiment
import br.com.terras.app.market.network.LiveTradeFlowSnapshot

/**
 * Converts a UI [CoinDetailVO] into a UI-independent [MarketCoinMetadata] used by `:data:market`.
 */
fun CoinDetailVO.toMarketCoinMetadata(coinId: String = ""): MarketCoinMetadata =
    MarketCoinMetadata(
        coinId = coinId,
        symbol = symbol,
        name = name,
        imageUrl = image,
        spotPriceUsd = rawPrice,
        priceChanges = (priceChangePercentageList + extraPriceChangePercentageList).map {
            MarketPriceChange(
                periodLabel = it.priceChangeTime,
                formattedValue = it.priceChangeValue,
                rawPercentage = it.rawPercentage
            )
        },
        sentiment = sentiment?.let {
            MarketSentiment(
                upPercentage = it.upPercentage,
                downPercentage = it.downPercentage
            )
        },
        platforms = platforms.map {
            CoinPlatformContract(
                networkName = it.network,
                contractAddress = it.contractAddress
            )
        }
    )

/**
 * Maps pure [MarketCandlePoint] bars from `:data:market` into UI-formatted [CoinChartDetailVO].
 */
fun List<MarketCandlePoint>.toCoinChartDetailVO(): CoinChartDetailVO {
    if (isEmpty()) return CoinChartDetailVO(emptyList())
    val sorted = sortedBy { it.timestampMillis }
    val spanHours = ((sorted.last().timestampMillis - sorted.first().timestampMillis)
        .coerceAtLeast(0L)) / 3_600_000L
    val points = sorted.map { bar ->
        DataPoint(
            date = bar.timestampMillis.toFormatDate(),
            y = bar.close,
            xLabel = bar.timestampMillis.toChartAxisTime(spanHours),
            yLabel = bar.close.formatLivePrice(),
            hourLabel = bar.timestampMillis.toChartHour(),
            dayLabel = bar.timestampMillis.toChartDay(),
            timestampMillis = bar.timestampMillis,
            volume = bar.volume,
            open = bar.open,
            high = bar.high,
            low = bar.low
        )
    }
    return CoinChartDetailVO(chartData = points)
}

/**
 * Convenience bridge factory for callers in `:feature:coins` (including unit tests) that build
 * a [TradingConfluenceInput] directly from a [CoinDetailVO].
 */
fun TradingConfluenceInput(
    horizon: TradingHorizon,
    chartPrices: List<Double>,
    chartVolumes: List<Double>,
    isChartLoading: Boolean,
    orderBookWalls: OrderBookWhaleWalls?,
    isOrderBookLoading: Boolean,
    isOrderBookUnavailable: Boolean,
    exchangeFlow: ExchangeFlowSummary,
    hasLoadedWhaleData: Boolean,
    isWhaleLoading: Boolean,
    supportedNetworks: List<BlockchainNetwork>,
    coinDetail: CoinDetailVO?,
    chartHighs: List<Double?> = emptyList(),
    chartLows: List<Double?> = emptyList(),
    chartTimestamps: List<Long> = emptyList(),
    tradeFlow: LiveTradeFlowSnapshot = LiveTradeFlowSnapshot.EMPTY,
    spotPrice: Double = 0.0,
    previousScore: Double? = null,
    elapsedMillis: Long? = null,
    previousVerdict: TradingVerdict? = null,
    suppressConflictOverride: Boolean = false,
    forcedVerdict: TradingVerdict? = null
): TradingConfluenceInput = TradingConfluenceInput(
    horizon = horizon,
    chartPrices = chartPrices,
    chartVolumes = chartVolumes,
    isChartLoading = isChartLoading,
    orderBookWalls = orderBookWalls,
    isOrderBookLoading = isOrderBookLoading,
    isOrderBookUnavailable = isOrderBookUnavailable,
    exchangeFlow = exchangeFlow,
    hasLoadedWhaleData = hasLoadedWhaleData,
    isWhaleLoading = isWhaleLoading,
    supportedNetworks = supportedNetworks,
    coinMetadata = coinDetail?.toMarketCoinMetadata(),
    chartHighs = chartHighs,
    chartLows = chartLows,
    chartTimestamps = chartTimestamps,
    tradeFlow = tradeFlow,
    spotPrice = spotPrice,
    previousScore = previousScore,
    elapsedMillis = elapsedMillis,
    previousVerdict = previousVerdict,
    suppressConflictOverride = suppressConflictOverride,
    forcedVerdict = forcedVerdict
)
