package br.com.terras.app.cryptotrend.alerts

import br.com.terras.app.coins.detail.domain.DetailUseCase
import br.com.terras.app.coins.detail.domain.model.CoinDetailVO
import br.com.terras.app.coins.detail.domain.toMarketCoinMetadata
import br.com.terras.app.coins.detail.presentation.DaysOfChart
import br.com.terras.app.market.analysis.TradingConfluenceCalculator
import br.com.terras.app.market.analysis.TradingConfluenceInput
import br.com.terras.app.market.analysis.TradingConfluenceResult
import br.com.terras.app.market.analysis.TradingHorizon
import br.com.terras.app.market.analysis.WhaleOrderBookAnalyzer
import br.com.terras.app.market.network.CoinbaseOrderBookService
import br.com.terras.app.market.network.OrderBookStreamEvent
import br.com.terras.app.common.onchain.BlockchainNetwork
import br.com.terras.app.common.onchain.CoinPlatformContract
import br.com.terras.app.common.onchain.ExchangeFlowSummary
import br.com.terras.app.common.onchain.OrderBookWhaleWalls
import br.com.terras.app.common.onchain.WhaleFlowCalculator
import br.com.terras.app.common.settings.AppSettingsRepository
import br.com.terras.app.common.settings.NoOpAppSettingsRepository
import br.com.terras.app.database.alerts.ConfluenceAlertHorizon
import br.com.terras.app.database.alerts.ConfluenceAlertLocalRepository
import br.com.terras.app.database.alerts.ConfluenceAlertRecord
import br.com.terras.app.database.alerts.NoOpPriceAlertLocalRepository
import br.com.terras.app.database.alerts.PriceAlertLocalRepository
import br.com.terras.app.database.alerts.PriceAlertScheduler
import br.com.terras.app.onchain.model.KnownWhaleRegistry
import br.com.terras.app.onchain.repository.WhaleActivityRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ConfluenceAlertEvaluator @Inject constructor(
    private val confluenceAlertRepository: ConfluenceAlertLocalRepository,
    private val detailUseCase: DetailUseCase,
    private val orderBookService: CoinbaseOrderBookService,
    private val whaleActivityRepository: WhaleActivityRepository,
    private val scheduler: PriceAlertScheduler,
    private val priceAlertRepository: PriceAlertLocalRepository = NoOpPriceAlertLocalRepository,
    private val settingsRepository: AppSettingsRepository = NoOpAppSettingsRepository()
) {
    suspend fun evaluateActiveAlerts(
        nowMillis: Long = System.currentTimeMillis(),
        onTriggered: (alert: ConfluenceAlertRecord, result: TradingConfluenceResult) -> Unit
    ): Boolean {
        val activeAlerts = confluenceAlertRepository.getActiveAlerts()
        if (activeAlerts.isEmpty()) {
            scheduler.syncSchedule(hasActiveAlerts = priceAlertRepository.hasActiveAlerts())
            return true
        }

        var hadNetworkFailure = false
        val alertsByCoin = activeAlerts.groupBy { it.coinId.trim().lowercase(Locale.US) }

        alertsByCoin.forEach { (coinId, alertsForCoin) ->
            if (coinId.isEmpty()) return@forEach
            val eligibleAlerts = alertsForCoin.filter { it.canTriggerAt(nowMillis) }
            if (eligibleAlerts.isEmpty()) return@forEach

            val marketData = fetchCoinMarketSnapshot(coinId)
            if (marketData == null) {
                hadNetworkFailure = true
                return@forEach
            }

            eligibleAlerts.forEach { alert ->
                val horizon = when (alert.horizon) {
                    ConfluenceAlertHorizon.SHORT_TERM -> TradingHorizon.SHORT_TERM
                    ConfluenceAlertHorizon.SWING -> TradingHorizon.SWING
                }
                val result = TradingConfluenceCalculator.calculate(
                    TradingConfluenceInput(
                        horizon = horizon,
                        chartPrices = marketData.chartPrices,
                        chartVolumes = marketData.chartVolumes,
                        isChartLoading = false,
                        orderBookWalls = marketData.orderBookWalls,
                        isOrderBookLoading = false,
                        isOrderBookUnavailable = marketData.isOrderBookUnavailable,
                        exchangeFlow = marketData.exchangeFlow,
                        hasLoadedWhaleData = marketData.hasLoadedWhaleData,
                        isWhaleLoading = false,
                        supportedNetworks = marketData.supportedNetworks,
                        coinMetadata = marketData.coinDetail?.toMarketCoinMetadata(coinId)
                    )
                )

                if (alert.isSatisfiedBy(
                        score = result.score,
                        activePillarCount = result.activePillarCount,
                        hasConflict = result.hasConflict
                    )
                ) {
                    confluenceAlertRepository.markTriggered(
                        alertId = alert.id,
                        triggeredScore = result.score,
                        repeating = alert.repeatEnabled,
                        triggeredAtMillis = nowMillis
                    )
                    onTriggered(alert, result)
                }
            }
        }

        return !hadNetworkFailure
    }

    private data class EvaluatedCoinSnapshot(
        val coinDetail: CoinDetailVO?,
        val chartPrices: List<Double>,
        val chartVolumes: List<Double>,
        val orderBookWalls: OrderBookWhaleWalls?,
        val isOrderBookUnavailable: Boolean,
        val exchangeFlow: ExchangeFlowSummary,
        val hasLoadedWhaleData: Boolean,
        val supportedNetworks: List<BlockchainNetwork>
    )

    private suspend fun fetchCoinMarketSnapshot(coinId: String): EvaluatedCoinSnapshot? = supervisorScope {
        val detailDeferred = async {
            try {
                detailUseCase.getDetailById(coinId)
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Result.failure(t)
            }
        }
        val chartDays = DaysOfChart.fromValue(
            settingsRepository.currentSettings().selectedChartDays
        )?.value ?: DaysOfChart.DAY.value
        val chartDeferred = async {
            try {
                detailUseCase.getChartDetailById(coinId, chartDays)
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Result.failure(t)
            }
        }

        val detailResult = detailDeferred.await()
        val chartResult = chartDeferred.await()
        if (detailResult.isFailure && chartResult.isFailure) {
            return@supervisorScope null
        }

        val coinDetail = detailResult.getOrNull()
        val chartPoints = chartResult.getOrNull()?.chartData.orEmpty()
        val symbol = coinDetail?.symbol?.trim().orEmpty().uppercase(Locale.US)
        val spotPrice = coinDetail?.rawPrice?.takeIf { it.isFinite() && it > 0.0 }
            ?: chartPoints.lastOrNull()?.y?.takeIf { it.isFinite() && it > 0.0 }
            ?: 0.0

        val orderBookDeferred = async {
            if (symbol.isBlank() || spotPrice <= 0.0) {
                null to true
            } else {
                fetchOrderBookWalls(symbol = symbol, spotPrice = spotPrice)
            }
        }

        val whaleDeferred = async {
            if (coinDetail == null || spotPrice <= 0.0) {
                Triple(ExchangeFlowSummary.EMPTY, false, emptyList<BlockchainNetwork>())
            } else {
                fetchWhaleFlow(coinId = coinId, coinDetail = coinDetail, spotPrice = spotPrice)
            }
        }

        val (orderBookWalls, isOrderBookUnavailable) = orderBookDeferred.await()
        val (exchangeFlow, hasLoadedWhale, supportedNetworks) = whaleDeferred.await()

        EvaluatedCoinSnapshot(
            coinDetail = coinDetail,
            chartPrices = chartPoints.map { it.y },
            chartVolumes = chartPoints.map { it.volume },
            orderBookWalls = orderBookWalls,
            isOrderBookUnavailable = isOrderBookUnavailable,
            exchangeFlow = exchangeFlow,
            hasLoadedWhaleData = hasLoadedWhale,
            supportedNetworks = supportedNetworks
        )
    }

    private suspend fun fetchOrderBookWalls(
        symbol: String,
        spotPrice: Double
    ): Pair<OrderBookWhaleWalls?, Boolean> {
        return try {
            val pairAvailable = withTimeoutOrNull(ORDER_BOOK_TIMEOUT_MS) {
                orderBookService.isPairAvailable(symbol)
            } ?: false
            if (!pairAvailable) {
                null to true
            } else {
                val event = withTimeoutOrNull(ORDER_BOOK_TIMEOUT_MS) {
                    orderBookService.observeOrderBook(symbol).firstOrNull {
                        it is OrderBookStreamEvent.Snapshot || it is OrderBookStreamEvent.Unavailable
                    }
                }
                when (event) {
                    is OrderBookStreamEvent.Snapshot -> {
                        val walls = WhaleOrderBookAnalyzer.analyze(
                            snapshot = event.data,
                            spotPriceUsd = spotPrice
                        )
                        walls to false
                    }
                    else -> null to true
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            null to true
        }
    }

    private suspend fun fetchWhaleFlow(
        coinId: String,
        coinDetail: CoinDetailVO,
        spotPrice: Double
    ): Triple<ExchangeFlowSummary, Boolean, List<BlockchainNetwork>> {
        val mappedPlatforms = coinDetail.platforms.map {
            CoinPlatformContract(networkName = it.network, contractAddress = it.contractAddress)
        }
        val cleanSymbol = coinDetail.symbol.trim().uppercase(Locale.US)
        val targets = KnownWhaleRegistry.resolveTargets(
            coinId = coinId,
            coinSymbol = cleanSymbol,
            platforms = mappedPlatforms
        )
        val supportedNetworks = targets.map { it.network }
        if (supportedNetworks.isEmpty()) {
            return Triple(ExchangeFlowSummary.EMPTY, false, emptyList())
        }

        return try {
            val snapshot = withTimeoutOrNull(WHALE_TIMEOUT_MS) {
                whaleActivityRepository.fetchWhaleSnapshot(
                    coinId = coinId,
                    coinSymbol = cleanSymbol,
                    spotPriceUsd = spotPrice,
                    platforms = mappedPlatforms,
                    customWatchlist = emptyList(),
                    forceRefresh = false
                ).getOrNull()
            }
            if (snapshot != null) {
                Triple(
                    WhaleFlowCalculator.computeSummary(snapshot.allTransactions),
                    true,
                    snapshot.supportedNetworks
                )
            } else {
                Triple(ExchangeFlowSummary.EMPTY, false, supportedNetworks)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            Triple(ExchangeFlowSummary.EMPTY, false, supportedNetworks)
        }
    }

    private companion object {
        private const val ORDER_BOOK_TIMEOUT_MS = 4_500L
        private const val WHALE_TIMEOUT_MS = 8_000L
    }
}
