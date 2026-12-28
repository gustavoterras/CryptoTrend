package br.com.terras.app.coins.detail.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import br.com.terras.app.coins.detail.domain.ChartIndicatorConfig
import br.com.terras.app.coins.detail.domain.ChartIndicatorProfileCodec
import br.com.terras.app.coins.detail.domain.ChartIndicatorProfileUiModel
import br.com.terras.app.coins.detail.domain.ChartLiquidityWallsBuilder
import br.com.terras.app.coins.detail.domain.ChartLiquidityWallsOverlay
import br.com.terras.app.coins.detail.domain.ChartMacroContextBuilder
import br.com.terras.app.coins.detail.domain.ChartMacroEnrichmentPhase
import br.com.terras.app.coins.detail.domain.ChartMacroEnrichmentUiState
import br.com.terras.app.coins.detail.domain.ChartOverlayIndicator
import br.com.terras.app.coins.detail.domain.ChartTechnicalIndicatorCalculator
import br.com.terras.app.coins.detail.domain.CoinDetailPortfolioCalculator
import br.com.terras.app.coins.detail.domain.CoinPortfolioInsightVO
import br.com.terras.app.coins.detail.domain.ConfluenceAiContextBuilder
import br.com.terras.app.coins.detail.domain.DetailUseCase
import br.com.terras.app.coins.detail.domain.IndicatorLineRole
import br.com.terras.app.coins.detail.domain.model.CoinChartDetailVO
import br.com.terras.app.coins.detail.domain.model.CoinDetailVO
import br.com.terras.app.coins.detail.domain.model.CoinInsightVO
import br.com.terras.app.coins.detail.domain.model.DataPoint
import br.com.terras.app.coins.detail.domain.mergePrependedOlderCandles
import br.com.terras.app.coins.detail.domain.toCoinChartDetailVO
import br.com.terras.app.coins.detail.domain.toMarketCoinMetadata
import br.com.terras.app.market.analysis.ConfluenceSessionSnapshot
import br.com.terras.app.market.analysis.EntrySetupDirection
import br.com.terras.app.market.analysis.TradingConfluenceCalculator
import br.com.terras.app.market.analysis.TradingConfluenceInput
import br.com.terras.app.market.analysis.TradingConfluenceResult
import br.com.terras.app.market.analysis.TradingHorizon
import br.com.terras.app.market.analysis.WhaleOrderBookAnalyzer
import br.com.terras.app.market.hub.MarketStreamHub
import br.com.terras.app.market.hub.NoOpMarketStreamHub
import br.com.terras.app.market.model.MarketCoinTarget
import br.com.terras.app.market.model.OrderBookMultiplier
import br.com.terras.app.market.model.OrderBookSnapshotVO
import br.com.terras.app.market.model.OrderBookUiState
import br.com.terras.app.market.network.CoinWebSocketService
import br.com.terras.app.market.network.CoinbaseHistoricalCandlesService
import br.com.terras.app.market.network.CoinbaseHistoricalCandlesServiceImpl
import br.com.terras.app.market.network.CoinbaseOrderBookService
import br.com.terras.app.market.network.LiveCandleTick
import br.com.terras.app.market.network.LiveMarketStreamEvent
import br.com.terras.app.market.network.LivePriceTick
import br.com.terras.app.market.network.NoOpCoinbaseHistoricalCandlesService
import br.com.terras.app.market.network.OrderBookStreamEvent
import br.com.terras.app.common.ai.AiAnalysisHistoryRepository
import br.com.terras.app.common.analytics.AnalyticsEvent
import br.com.terras.app.common.analytics.AnalyticsSanitizer
import br.com.terras.app.common.analytics.AnalyticsTracker
import br.com.terras.app.common.analytics.NoOpAnalyticsTracker
import br.com.terras.app.database.cache.LocalCoinIconRepository
import br.com.terras.app.database.cache.NoOpLocalCoinIconRepository
import br.com.terras.app.common.ai.AiAnalysisStreamEvent
import br.com.terras.app.common.ai.AiAnalysisUiState
import br.com.terras.app.common.ai.AiChartAnalysisReport
import br.com.terras.app.common.ai.AiChartAnalysisRequest
import br.com.terras.app.common.ai.AiChartHistoryEntry
import br.com.terras.app.common.ai.AiDayTradeAnalysisRequest
import br.com.terras.app.common.ai.AiFollowUpAnswer
import br.com.terras.app.common.ai.AiFollowUpTurn
import br.com.terras.app.common.ai.CryptoAiAnalyzer
import br.com.terras.app.coingecko.fx.NoOpUsdFxRateService
import br.com.terras.app.coingecko.fx.UsdFxRateService
import br.com.terras.app.common.currentVsCurrency
import br.com.terras.app.common.defaultContentLocale
import br.com.terras.app.common.formatLivePrice
import br.com.terras.app.common.formatMoney
import br.com.terras.app.common.formatPercentage
import br.com.terras.app.common.formatShortMoney
import br.com.terras.app.common.localeForVsCurrency
import br.com.terras.app.common.resolveConvertedAmount
import br.com.terras.app.common.onchain.CoinPlatformContract
import br.com.terras.app.common.onchain.ExchangeFlowSummary
import br.com.terras.app.common.onchain.NoOpWhaleWatchlistRepository
import br.com.terras.app.common.onchain.OrderBookWhaleWalls
import br.com.terras.app.common.onchain.WhaleAnalysisSnapshot
import br.com.terras.app.common.onchain.WhaleFlowCalculator
import br.com.terras.app.common.onchain.WhaleWatchlistRepository
import br.com.terras.app.common.settings.AppChartType
import br.com.terras.app.common.settings.AppSettingsRepository
import br.com.terras.app.common.settings.NoOpAppSettingsRepository
import br.com.terras.app.common.toChartDay
import br.com.terras.app.common.toChartHour
import br.com.terras.app.common.toFormatDate
import br.com.terras.app.database.alerts.ConfluenceAlertCondition
import br.com.terras.app.database.alerts.ConfluenceAlertFrequency
import br.com.terras.app.database.alerts.ConfluenceAlertHorizon
import br.com.terras.app.database.alerts.ConfluenceAlertLocalRepository
import br.com.terras.app.database.alerts.ConfluenceAlertRecord
import br.com.terras.app.database.alerts.ConfluenceTradeType
import br.com.terras.app.database.alerts.CreateConfluenceAlertRequest
import br.com.terras.app.database.alerts.CreatePriceAlertRequest
import br.com.terras.app.database.alerts.NoOpConfluenceAlertLocalRepository
import br.com.terras.app.database.alerts.NoOpPriceAlertLocalRepository
import br.com.terras.app.database.alerts.PriceAlertDirection
import br.com.terras.app.database.alerts.PriceAlertLocalRepository
import br.com.terras.app.database.alerts.PriceAlertRecord
import br.com.terras.app.dsm.ui.component.DayTradeSetupUiState
import br.com.terras.app.dsm.ui.component.TrendColor
import br.com.terras.app.feeds.domain.FeedsUseCase
import br.com.terras.app.feeds.domain.model.ArticleVO
import br.com.terras.app.database.favorites.FavoriteCoinsLocalRepository
import br.com.terras.app.database.indicators.ChartIndicatorLocalRepository
import br.com.terras.app.database.indicators.ChartIndicatorProfileRecord
import br.com.terras.app.database.indicators.NoOpChartIndicatorLocalRepository
import br.com.terras.app.database.indicators.PersistedChartIndicatorState
import br.com.terras.app.database.indicators.SaveChartIndicatorProfileResult
import br.com.terras.app.database.indicators.SavedChartIndicatorSetup
import br.com.terras.app.database.portfolio.PortfolioLocalRepository
import br.com.terras.app.database.portfolio.PortfolioTransactionRecord
import br.com.terras.app.onchain.repository.NoOpWhaleActivityRepository
import br.com.terras.app.onchain.repository.WhaleActivityRepository
import br.com.terras.app.simbot.data.NoOpSimBotRepository
import br.com.terras.app.simbot.domain.SimBotAccount
import br.com.terras.app.simbot.domain.SimBotChartOverlay
import br.com.terras.app.simbot.domain.SimBotNotificationEvent
import br.com.terras.app.simbot.domain.SimBotPauseReason
import br.com.terras.app.simbot.domain.SimBotRiskProfile
import br.com.terras.app.simbot.domain.SimConfluenceSignalInput
import br.com.terras.app.simbot.domain.SimPillarSnapshot
import br.com.terras.app.simbot.domain.SimSetupCandidateInput
import br.com.terras.app.simbot.domain.SimTradeDirection
import br.com.terras.app.simbot.domain.SimulatedTrade
import br.com.terras.app.simbot.session.SimBotSessionManager
import dagger.hilt.android.lifecycle.HiltViewModel
import io.ktor.client.plugins.ClientRequestException
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class DetailViewModel @Inject constructor(
    private val useCase: DetailUseCase,
    private val feedsUseCase: FeedsUseCase,
    private val favoriteLocalRepository: FavoriteCoinsLocalRepository,
    private val portfolioLocalRepository: PortfolioLocalRepository,
    private val webSocketService: CoinWebSocketService,
    private val orderBookService: CoinbaseOrderBookService,
    private val aiAnalyzer: CryptoAiAnalyzer,
    private val aiHistoryRepository: AiAnalysisHistoryRepository,
    private val portfolioCalculator: CoinDetailPortfolioCalculator = CoinDetailPortfolioCalculator(),
    private val localCoinIconRepository: LocalCoinIconRepository = NoOpLocalCoinIconRepository,
    private val priceAlertRepository: PriceAlertLocalRepository = NoOpPriceAlertLocalRepository,
    private val whaleActivityRepository: WhaleActivityRepository = NoOpWhaleActivityRepository,
    private val whaleWatchlistRepository: WhaleWatchlistRepository = NoOpWhaleWatchlistRepository,
    private val confluenceAlertRepository: ConfluenceAlertLocalRepository = NoOpConfluenceAlertLocalRepository,
    private val chartIndicatorRepository: ChartIndicatorLocalRepository = NoOpChartIndicatorLocalRepository,
    private val settingsRepository: AppSettingsRepository = NoOpAppSettingsRepository(),
    private val fxRateService: UsdFxRateService = NoOpUsdFxRateService,
    private val analyticsTracker: AnalyticsTracker = NoOpAnalyticsTracker,
    private val simBotSessionManager: SimBotSessionManager = SimBotSessionManager(NoOpSimBotRepository),
    private val historicalCandlesService: CoinbaseHistoricalCandlesService = NoOpCoinbaseHistoricalCandlesService,
    private val marketStreamHub: MarketStreamHub = NoOpMarketStreamHub
) : ViewModel() {

    sealed interface DetailIntent {
        data class LoadDetail(val id: String) : DetailIntent
        data class LoadChart(val id: String, val days: Int? = null) : DetailIntent
        data object LoadOlderChartHistory : DetailIntent
        data class SelectChartType(val isBarChart: Boolean) : DetailIntent
        data class LoadInsights(val coinId: String) : DetailIntent
        data class LoadNews(val query: String) : DetailIntent
        data class ToggleFavorite(val coinId: String) : DetailIntent
        data class Refresh(val id: String, val days: Int? = null) : DetailIntent
        data class ToggleRealTime(
            val enabled: Boolean,
            val coinId: String,
            val coinSymbol: String = ""
        ) : DetailIntent
        data class ToggleOrderBookExpanded(val expanded: Boolean) : DetailIntent
        data class SelectOrderBookMultiplier(val multiplier: OrderBookMultiplier) : DetailIntent
        data class AnalyzeChartWithAi(
            val isBarChart: Boolean,
            val forceRefresh: Boolean = false
        ) : DetailIntent
        data object EnrichChartAnalysisWithMacro : DetailIntent
        data object DismissMacroEnrichmentPrompt : DetailIntent
        data class SelectChartHistory(val historyId: Long) : DetailIntent
        data class AskChartFollowUp(val question: String) : DetailIntent
        data object OpenDayTradeSetup : DetailIntent
        data object DismissDayTradeSetup : DetailIntent
        data class UpdateDayTradeCapital(val input: String) : DetailIntent
        data class UpdateDayTradeRisk(val input: String) : DetailIntent
        data class SelectDayTradeRiskMode(val isPercent: Boolean) : DetailIntent
        data class SelectDayTradeDirection(val isLong: Boolean) : DetailIntent
        data object SubmitDayTradeAnalysis : DetailIntent
        data object ClearChartAiAnalysis : DetailIntent
        data class ToggleChartIndicator(val indicator: ChartOverlayIndicator) : DetailIntent
        data object OpenChartIndicatorSettings : DetailIntent
        data object DismissChartIndicatorSettings : DetailIntent
        data class ApplyChartIndicatorConfig(val config: ChartIndicatorConfig) : DetailIntent
        data object ResetChartIndicatorConfig : DetailIntent
        data class SaveChartIndicatorProfile(
            val name: String,
            val configOverride: ChartIndicatorConfig? = null
        ) : DetailIntent
        data class SelectChartIndicatorProfile(val profileId: Long) : DetailIntent
        data class UpdateChartIndicatorProfile(
            val profileId: Long,
            val configOverride: ChartIndicatorConfig? = null
        ) : DetailIntent
        data class DeleteChartIndicatorProfile(val profileId: Long) : DetailIntent
        data class CreatePriceAlert(
            val coinId: String,
            val direction: PriceAlertDirection,
            val targetPrice: Double,
            val frequency: ConfluenceAlertFrequency = ConfluenceAlertFrequency.ONCE
        ) : DetailIntent
        data class TogglePriceAlert(val alertId: Long, val enabled: Boolean) : DetailIntent
        data class DeletePriceAlert(val alertId: Long) : DetailIntent
        data class CreateConfluenceAlert(
            val coinId: String,
            val tradeType: ConfluenceTradeType,
            val horizon: ConfluenceAlertHorizon,
            val condition: ConfluenceAlertCondition,
            val targetScore: Int,
            val repeatEnabled: Boolean,
            val repeatIntervalMinutes: Int
        ) : DetailIntent
        data class ToggleConfluenceAlert(val alertId: Long, val enabled: Boolean) : DetailIntent
        data class DeleteConfluenceAlert(val alertId: Long) : DetailIntent
        data class SelectTradingHorizon(val horizon: TradingHorizon) : DetailIntent
        data class SyncConfluenceSession(
            val coinSymbol: String,
            val snapshot: ConfluenceSessionSnapshot
        ) : DetailIntent
    }

    sealed interface DetailState {
        data object Loading : DetailState
        data class SuccessDetail(val coin: CoinDetailVO) : DetailState
        data class SuccessChart(val chart: CoinChartDetailVO, val days: Int = DaysOfChart.DAY.value) : DetailState
        data class SuccessInsights(val insights: List<CoinInsightVO>) : DetailState
        data class InsightsError(val message: String) : DetailState
        data class SuccessNews(val articles: List<ArticleVO>) : DetailState
        data object Error : DetailState
    }

    enum class RealTimeConnectionStatus {
        IDLE,
        CONNECTING,
        CONNECTED,
        RECONNECTING
    }

    data class ChartHistoryPaginationState(
        val isLoadingOlder: Boolean = false,
        val hasMoreOlderHistory: Boolean = true
    )

    private val currentCoinId: MutableStateFlow<String> = MutableStateFlow("")
    private var currentCoinName: String = ""
    private var currentCoinSymbol: String = ""
    private val isPortuguese: Boolean
        get() = defaultContentLocale().language.equals("pt", ignoreCase = true)

    val activeVsCurrency: StateFlow<String> = settingsRepository.currencyFlow
        .map { it.vsCurrency }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = currentVsCurrency()
        )

    private val _usdToBrlRate = MutableStateFlow<Double?>(null)
    val usdToBrlRate: StateFlow<Double?> = _usdToBrlRate.asStateFlow()

    val isFavorite: StateFlow<Boolean> = currentCoinId
        .flatMapLatest { coinId ->
            if (coinId.isBlank()) {
                flowOf(false)
            } else {
                favoriteLocalRepository.observeIsFavorite(coinId)
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = false
        )

    val coinAlerts: StateFlow<List<PriceAlertRecord>> = currentCoinId
        .flatMapLatest { coinId ->
            if (coinId.isBlank()) {
                flowOf(emptyList())
            } else {
                priceAlertRepository.observeAlertsForCoin(coinId)
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val coinConfluenceAlerts: StateFlow<List<ConfluenceAlertRecord>> = currentCoinId
        .flatMapLatest { coinId ->
            if (coinId.isBlank()) {
                flowOf(emptyList())
            } else {
                confluenceAlertRepository.observeAlertsForCoin(coinId)
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val simBotAccount: StateFlow<SimBotAccount?> = simBotSessionManager.account
    val isSimBotActive: StateFlow<Boolean> = simBotSessionManager.isBotActive
    val simBotNotifications: kotlinx.coroutines.flow.SharedFlow<SimBotNotificationEvent> =
        simBotSessionManager.notifications

    private val currentExecutionMode: MutableStateFlow<String?> = MutableStateFlow(null)

    fun setExecutionMode(mode: String?) {
        val normalized = mode?.trim()?.uppercase(Locale.US)?.takeIf { it == "LIVE" || it == "SIMULATED" }
        if (currentExecutionMode.value != normalized) {
            currentExecutionMode.value = normalized
        }
    }

    val simBotChartOverlay: StateFlow<SimBotChartOverlay> = combine(
        currentCoinId,
        currentExecutionMode
    ) { coinId, mode -> coinId to mode }
        .flatMapLatest { (coinId, mode) ->
            when {
                coinId.isBlank() -> flowOf(SimBotChartOverlay())
                mode == "LIVE" -> simBotSessionManager.observeLiveChartOverlayForCoin(coinId)
                else -> simBotSessionManager.observeChartOverlayForCoin(coinId)
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = SimBotChartOverlay()
        )

    fun activateSimBot(initialEquityUsd: Double, profile: SimBotRiskProfile) {
        val currentDetail = (_detail.value as? DetailState.SuccessDetail)?.coin
        val coinId = currentCoinId.value
        val trackedCoin = if (coinId.isNotBlank()) {
            MarketCoinTarget(
                coinId = coinId,
                symbol = currentCoinSymbol.ifBlank { currentDetail?.symbol.orEmpty() },
                name = currentCoinName.ifBlank { currentDetail?.name.orEmpty() },
                imageUrl = currentDetail?.image.orEmpty()
            )
        } else {
            null
        }
        if (currentDetail != null && coinId.isNotBlank()) {
            marketStreamHub.seedCoinMetadata(currentDetail.toMarketCoinMetadata(coinId = coinId))
        }
        viewModelScope.launch {
            simBotSessionManager.activateBot(
                initialEquityUsd = initialEquityUsd,
                profile = profile,
                trackedCoin = trackedCoin
            )
        }
    }

    fun pauseSimBot() {
        viewModelScope.launch {
            simBotSessionManager.pauseBot(SimBotPauseReason.USER)
        }
    }

    fun feedSimBotSignal(
        coinId: String,
        coinSymbol: String,
        coinName: String,
        coinImageUrl: String,
        spotPriceUsd: Double,
        result: TradingConfluenceResult
    ) {
        if (coinId.isBlank() || !spotPriceUsd.isFinite() || spotPriceUsd <= 0.0) return
        val input = SimConfluenceSignalInput(
            coinId = coinId,
            coinSymbol = coinSymbol,
            coinName = coinName,
            coinImageUrl = coinImageUrl,
            currentPriceUsd = spotPriceUsd,
            timestampMillis = System.currentTimeMillis(),
            horizon = result.horizon.name,
            score = result.score,
            verdict = result.verdict.name,
            agreementPercent = result.agreementPercent,
            marketRegime = result.entryPlan.marketRegime.name,
            atrPercent = result.entryPlan.atrPercent,
            vwapPrice = result.entryPlan.vwapPrice,
            smartAlerts = result.entryPlan.smartAlerts.map { it.name },
            pillars = result.pillars.map { p ->
                SimPillarSnapshot(
                    type = p.type.name,
                    isAvailable = p.isAvailable,
                    score = p.score,
                    baseWeightPercent = p.baseWeightPercent,
                    effectiveWeightPercent = p.effectiveWeightPercent
                )
            },
            setups = result.entryPlan.setups.map { s ->
                SimSetupCandidateInput(
                    style = s.style.name,
                    direction = if (s.direction == EntrySetupDirection.SHORT) {
                        SimTradeDirection.SHORT
                    } else {
                        SimTradeDirection.LONG
                    },
                    status = s.status.name,
                    entryLow = s.entryLow,
                    entryHigh = s.entryHigh,
                    entryTriggerPrice = s.entryTriggerPrice,
                    stopLossPrice = s.stopLossPrice,
                    target1Price = s.target1Price,
                    target2Price = s.target2Price,
                    riskRewardRatio = s.riskRewardRatio,
                    anchor = s.anchor.name,
                    isRecommended = s.isRecommended
                )
            },
            hasConflict = result.hasConflict,
            isLoadingInitial = result.isLoadingInitial
        )
        viewModelScope.launch {
            simBotSessionManager.onSignalAndPriceUpdate(input)
        }
    }

    private val _detail: MutableStateFlow<DetailState> = MutableStateFlow(DetailState.Loading)
    val detail: StateFlow<DetailState> = _detail.asStateFlow()

    val portfolioInsight: StateFlow<CoinPortfolioInsightVO?> = combine(
        currentCoinId,
        _detail,
        portfolioLocalRepository.observeTransactionsChronological(),
        activeVsCurrency,
        _usdToBrlRate,
        settingsRepository.languageFlow
    ) { values ->
        val coinId = values[0] as String
        val detailState = values[1] as DetailState
        @Suppress("UNCHECKED_CAST")
        val transactions = values[2] as List<PortfolioTransactionRecord>
        val vsCurrency = values[3] as String
        val fxRate = values[4] as Double?
        if (coinId.isBlank()) {
            null
        } else {
            val livePriceUsd = (detailState as? DetailState.SuccessDetail)?.coin?.rawPrice
            val convertedLivePrice = livePriceUsd?.takeIf { it.isFinite() && it > 0.0 }?.let { usd ->
                resolveConvertedAmount(
                    amount = usd,
                    storedVsCurrency = "usd",
                    targetVsCurrency = vsCurrency,
                    usdToBrlRate = fxRate
                ).first
            }
            val moneyLocale = localeForVsCurrency(vsCurrency, defaultContentLocale())
            portfolioCalculator.calculate(
                coinId = coinId,
                transactions = transactions,
                livePrice = convertedLivePrice,
                locale = moneyLocale,
                targetVsCurrency = vsCurrency,
                usdToBrlRate = fxRate
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = null
    )

    private val simBotTradesForCoin: kotlinx.coroutines.flow.Flow<List<SimulatedTrade>> =
        currentCoinId.flatMapLatest { coinId ->
            if (coinId.isBlank()) {
                flowOf(emptyList())
            } else {
                simBotSessionManager.observeTradesForCoin(coinId)
            }
        }

    val simBotPortfolioInsight: StateFlow<CoinPortfolioInsightVO?> = combine(
        currentCoinId,
        _detail,
        simBotTradesForCoin,
        activeVsCurrency,
        _usdToBrlRate,
        settingsRepository.languageFlow
    ) { values ->
        val coinId = values[0] as String
        val detailState = values[1] as DetailState
        @Suppress("UNCHECKED_CAST")
        val trades = values[2] as List<SimulatedTrade>
        val vsCurrency = values[3] as String
        val fxRate = values[4] as Double?
        if (coinId.isBlank() || trades.isEmpty()) {
            null
        } else {
            val livePriceUsd = (detailState as? DetailState.SuccessDetail)?.coin?.rawPrice
            val moneyLocale = localeForVsCurrency(vsCurrency, defaultContentLocale())
            portfolioCalculator.calculateFromSimTrades(
                coinId = coinId,
                trades = trades,
                livePriceUsd = livePriceUsd,
                locale = moneyLocale,
                targetVsCurrency = vsCurrency,
                usdToBrlRate = fxRate
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = null
    )

    private val binanceTradesForCoin: kotlinx.coroutines.flow.Flow<List<SimulatedTrade>> =
        currentCoinId.flatMapLatest { coinId ->
            if (coinId.isBlank()) {
                flowOf(emptyList())
            } else {
                simBotSessionManager.observeLiveTradesForCoin(coinId)
            }
        }

    val binancePortfolioInsight: StateFlow<CoinPortfolioInsightVO?> = combine(
        currentCoinId,
        _detail,
        binanceTradesForCoin,
        activeVsCurrency,
        _usdToBrlRate,
        settingsRepository.languageFlow
    ) { values ->
        val coinId = values[0] as String
        val detailState = values[1] as DetailState
        @Suppress("UNCHECKED_CAST")
        val trades = values[2] as List<SimulatedTrade>
        val vsCurrency = values[3] as String
        val fxRate = values[4] as Double?
        if (coinId.isBlank() || trades.isEmpty()) {
            null
        } else {
            val livePriceUsd = (detailState as? DetailState.SuccessDetail)?.coin?.rawPrice
            val moneyLocale = localeForVsCurrency(vsCurrency, defaultContentLocale())
            portfolioCalculator.calculateFromSimTrades(
                coinId = coinId,
                trades = trades,
                livePriceUsd = livePriceUsd,
                locale = moneyLocale,
                targetVsCurrency = vsCurrency,
                usdToBrlRate = fxRate
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = null
    )

    private data class OrderBookResolvedInput(
        val symbol: String,
        val isPairAvailable: Boolean,
        val shouldObserve: Boolean
    )

    private sealed interface LiveOrderBookFeed {
        data object Hidden : LiveOrderBookFeed
        data class Idle(val pairSymbol: String) : LiveOrderBookFeed
        data class Loading(val pairSymbol: String) : LiveOrderBookFeed
        data class Active(val snapshot: OrderBookSnapshotVO) : LiveOrderBookFeed
    }

    private val _orderBookPairAvailability: MutableStateFlow<Pair<String, Boolean>?> = MutableStateFlow(null)
    private val _isOrderBookExpanded: MutableStateFlow<Boolean> = MutableStateFlow(false)
    private val _orderBookMultiplier: MutableStateFlow<OrderBookMultiplier> = MutableStateFlow(OrderBookMultiplier.DEFAULT)
    private val _isWallsIndicatorEnabled: MutableStateFlow<Boolean> = MutableStateFlow(false)
    val isWallsIndicatorEnabled: StateFlow<Boolean> = _isWallsIndicatorEnabled.asStateFlow()

    private val liveOrderBookFeed: StateFlow<LiveOrderBookFeed> = combine(
        currentCoinId,
        _detail,
        _orderBookPairAvailability,
        _isOrderBookExpanded,
        _isWallsIndicatorEnabled
    ) { coinId, detailState, availability, isExpanded, isWallsEnabled ->
        val cleanSymbol = if (coinId.isBlank() || detailState !is DetailState.SuccessDetail) {
            ""
        } else {
            detailState.coin.symbol.trim().uppercase(Locale.US)
        }
        val available = cleanSymbol.isNotEmpty() &&
            availability?.first == cleanSymbol &&
            availability.second
        OrderBookResolvedInput(
            symbol = cleanSymbol,
            isPairAvailable = available,
            shouldObserve = isExpanded || isWallsEnabled
        )
    }
        .distinctUntilChanged()
        .flatMapLatest { input ->
            if (!input.isPairAvailable || input.symbol.isEmpty()) {
                flowOf<LiveOrderBookFeed>(LiveOrderBookFeed.Hidden)
            } else {
                val pairSymbol = "${input.symbol}-USD"
                if (!input.shouldObserve) {
                    flowOf<LiveOrderBookFeed>(LiveOrderBookFeed.Idle(pairSymbol))
                } else {
                    flow<LiveOrderBookFeed> {
                        emit(LiveOrderBookFeed.Loading(pairSymbol))
                        orderBookService.observeOrderBook(input.symbol, _orderBookMultiplier)
                            .map<OrderBookStreamEvent, LiveOrderBookFeed> { event ->
                                when (event) {
                                    is OrderBookStreamEvent.Snapshot -> LiveOrderBookFeed.Active(event.data)
                                    is OrderBookStreamEvent.Unavailable -> LiveOrderBookFeed.Hidden
                                }
                            }
                            .catch { emit(LiveOrderBookFeed.Hidden) }
                            .collect { emit(it) }
                    }
                }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = LiveOrderBookFeed.Hidden
        )

    val orderBookState: StateFlow<OrderBookUiState> = combine(
        liveOrderBookFeed,
        _isOrderBookExpanded
    ) { feed, isExpanded ->
        when (feed) {
            LiveOrderBookFeed.Hidden -> OrderBookUiState.Hidden
            is LiveOrderBookFeed.Idle -> OrderBookUiState.Collapsed(feed.pairSymbol)
            is LiveOrderBookFeed.Loading -> {
                if (isExpanded) OrderBookUiState.Loading(feed.pairSymbol)
                else OrderBookUiState.Collapsed(feed.pairSymbol)
            }
            is LiveOrderBookFeed.Active -> {
                if (isExpanded) OrderBookUiState.Visible(feed.snapshot)
                else OrderBookUiState.Collapsed(feed.snapshot.pairSymbol)
            }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = OrderBookUiState.Hidden
    )

    private val _chart: MutableStateFlow<DetailState> = MutableStateFlow(DetailState.Loading)
    val chart: StateFlow<DetailState> = _chart.asStateFlow()

    private val _chartHistoryPagination: MutableStateFlow<ChartHistoryPaginationState> =
        MutableStateFlow(ChartHistoryPaginationState())
    val chartHistoryPagination: StateFlow<ChartHistoryPaginationState> =
        _chartHistoryPagination.asStateFlow()

    private val _insights: MutableStateFlow<DetailState> = MutableStateFlow(DetailState.Loading)
    val insights: StateFlow<DetailState> = _insights.asStateFlow()

    private val _news: MutableStateFlow<DetailState> = MutableStateFlow(DetailState.Loading)
    val news: StateFlow<DetailState> = _news.asStateFlow()

    private val _isRefreshing: MutableStateFlow<Boolean> = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private val _lastUpdatedAtMillis: MutableStateFlow<Long?> = MutableStateFlow(null)
    val lastUpdatedAtMillis: StateFlow<Long?> = _lastUpdatedAtMillis.asStateFlow()

    private val _refreshErrorMessage: MutableStateFlow<String?> = MutableStateFlow(null)
    val refreshErrorMessage: StateFlow<String?> = _refreshErrorMessage.asStateFlow()

    private val _isRealTimeActive: MutableStateFlow<Boolean> = MutableStateFlow(false)
    val isRealTimeActive: StateFlow<Boolean> = _isRealTimeActive.asStateFlow()

    private val _realTimeConnectionStatus: MutableStateFlow<RealTimeConnectionStatus> =
        MutableStateFlow(RealTimeConnectionStatus.IDLE)
    val realTimeConnectionStatus: StateFlow<RealTimeConnectionStatus> =
        _realTimeConnectionStatus.asStateFlow()

    val isRealTimeAvailable: StateFlow<Boolean> = combine(
        currentCoinId,
        _detail,
        _orderBookPairAvailability
    ) { coinId, detailState, availability ->
        val cleanSymbol = if (coinId.isBlank() || detailState !is DetailState.SuccessDetail) {
            ""
        } else {
            detailState.coin.symbol.trim().uppercase(Locale.US)
        }
        cleanSymbol.isNotEmpty() &&
            availability?.first == cleanSymbol &&
            availability.second
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = false
    )

    private val _staleSnapshotTimestampMillis: MutableStateFlow<Long?> = MutableStateFlow(null)
    val staleSnapshotTimestampMillis: StateFlow<Long?> = _staleSnapshotTimestampMillis.asStateFlow()

    private fun syncStaleSnapshotTimestamp() {
        _staleSnapshotTimestampMillis.value =
            useCase.latestStaleSnapshotTimestampMillis()?.takeIf { it > 0L }
    }

    private val _aiChartAnalysis: MutableStateFlow<AiAnalysisUiState<AiChartAnalysisReport>> =
        MutableStateFlow(AiAnalysisUiState.Idle)
    val aiChartAnalysis: StateFlow<AiAnalysisUiState<AiChartAnalysisReport>> = _aiChartAnalysis.asStateFlow()

    val aiChartHistoryToday: StateFlow<List<AiChartHistoryEntry>> = currentCoinId
        .flatMapLatest { coinId ->
            if (coinId.isBlank()) {
                flowOf(emptyList())
            } else {
                aiHistoryRepository.observeChartHistoryToday(coinId)
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    private val _selectedChartHistoryId: MutableStateFlow<Long?> = MutableStateFlow(null)
    val selectedChartHistoryId: StateFlow<Long?> = _selectedChartHistoryId.asStateFlow()

    private val _aiChartFollowUps: MutableStateFlow<List<AiFollowUpTurn>> = MutableStateFlow(emptyList())
    val aiChartFollowUps: StateFlow<List<AiFollowUpTurn>> = _aiChartFollowUps.asStateFlow()

    private val _dayTradeSetupState: MutableStateFlow<DayTradeSetupUiState> =
        MutableStateFlow(defaultDayTradeSetupState())
    val dayTradeSetupState: StateFlow<DayTradeSetupUiState> = _dayTradeSetupState.asStateFlow()

    private val _macroEnrichmentState: MutableStateFlow<ChartMacroEnrichmentUiState> =
        MutableStateFlow(ChartMacroEnrichmentUiState())
    val macroEnrichmentState: StateFlow<ChartMacroEnrichmentUiState> = _macroEnrichmentState.asStateFlow()

    private val _coinIconsBySymbol: MutableStateFlow<Map<String, String>> = MutableStateFlow(emptyMap())
    val coinIconsBySymbol: StateFlow<Map<String, String>> = _coinIconsBySymbol.asStateFlow()

    private val _activeChartIndicator: MutableStateFlow<ChartOverlayIndicator> =
        MutableStateFlow(ChartOverlayIndicator.NONE)
    val activeChartIndicator: StateFlow<ChartOverlayIndicator> = _activeChartIndicator.asStateFlow()

    private val _isVwapIndicatorEnabled: MutableStateFlow<Boolean> = MutableStateFlow(false)
    val isVwapIndicatorEnabled: StateFlow<Boolean> = _isVwapIndicatorEnabled.asStateFlow()

    private val _isKeltnerIndicatorEnabled: MutableStateFlow<Boolean> = MutableStateFlow(false)
    val isKeltnerIndicatorEnabled: StateFlow<Boolean> = _isKeltnerIndicatorEnabled.asStateFlow()

    private val _isFibonacciIndicatorEnabled: MutableStateFlow<Boolean> = MutableStateFlow(false)
    val isFibonacciIndicatorEnabled: StateFlow<Boolean> = _isFibonacciIndicatorEnabled.asStateFlow()

    private val _isVolumeIndicatorEnabled: MutableStateFlow<Boolean> = MutableStateFlow(false)
    val isVolumeIndicatorEnabled: StateFlow<Boolean> = _isVolumeIndicatorEnabled.asStateFlow()

    private val _isRsiIndicatorEnabled: MutableStateFlow<Boolean> = MutableStateFlow(false)
    val isRsiIndicatorEnabled: StateFlow<Boolean> = _isRsiIndicatorEnabled.asStateFlow()

    private val _chartIndicatorConfig: MutableStateFlow<ChartIndicatorConfig> =
        MutableStateFlow(ChartIndicatorConfig())
    val chartIndicatorConfig: StateFlow<ChartIndicatorConfig> = _chartIndicatorConfig.asStateFlow()

    val chartLiquidityWallsOverlay: StateFlow<ChartLiquidityWallsOverlay?> = combine(
        liveOrderBookFeed,
        _isWallsIndicatorEnabled,
        _detail,
        _chartIndicatorConfig
    ) { feed, isWallsEnabled, detailState, config ->
        if (!isWallsEnabled) return@combine null
        when (feed) {
            LiveOrderBookFeed.Hidden -> null
            is LiveOrderBookFeed.Idle,
            is LiveOrderBookFeed.Loading -> ChartLiquidityWallsBuilder.loading(
                vsCurrency = "usd",
                zonePercents = config.wallZonePercents
            )
            is LiveOrderBookFeed.Active -> {
                val spotPrice = (detailState as? DetailState.SuccessDetail)?.coin?.rawPrice ?: 0.0
                ChartLiquidityWallsBuilder.fromDeepOrderBook(
                    snapshot = feed.snapshot,
                    spotPrice = spotPrice,
                    zonePercents = config.wallZonePercents
                )
            }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = null
    )

    private val _isIndicatorSettingsVisible: MutableStateFlow<Boolean> = MutableStateFlow(false)
    val isIndicatorSettingsVisible: StateFlow<Boolean> = _isIndicatorSettingsVisible.asStateFlow()

    private val _activeIndicatorProfileId: MutableStateFlow<Long?> = MutableStateFlow(null)
    val activeIndicatorProfileId: StateFlow<Long?> = _activeIndicatorProfileId.asStateFlow()

    private val savedIndicatorProfileRecords: StateFlow<List<ChartIndicatorProfileRecord>> =
        chartIndicatorRepository.observeProfiles()
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = emptyList()
            )

    val chartIndicatorProfiles: StateFlow<List<ChartIndicatorProfileUiModel>> =
        savedIndicatorProfileRecords
            .map { records -> records.map { ChartIndicatorProfileCodec.toUiModel(it) } }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = emptyList()
            )

    val isActiveProfileModified: StateFlow<Boolean> = combine(
        _activeIndicatorProfileId,
        savedIndicatorProfileRecords,
        combine(
            combine(
                _activeChartIndicator,
                _isVwapIndicatorEnabled,
                _isVolumeIndicatorEnabled,
                _isRsiIndicatorEnabled,
                _isWallsIndicatorEnabled
            ) { activeOverlay, vwap, vol, rsi, walls ->
                listOf(activeOverlay, vwap, vol, rsi, walls)
            },
            _isKeltnerIndicatorEnabled,
            _isFibonacciIndicatorEnabled
        ) { base, kc, fib ->
            base + listOf(kc, fib)
        },
        _chartIndicatorConfig
    ) { profileId, records, _, _ ->
        if (profileId == null) return@combine false
        val activeProfile = records.firstOrNull { it.id == profileId } ?: return@combine false
        currentSavedSetup() != activeProfile.setup
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = false
    )

    private val _tradingHorizon: MutableStateFlow<TradingHorizon> =
        MutableStateFlow(TradingHorizon.SHORT_TERM)
    val tradingHorizon: StateFlow<TradingHorizon> = _tradingHorizon.asStateFlow()

    private var hasLocalIndicatorMutation: Boolean = false

    init {
        viewModelScope.launch {
            val cached = runCatching { localCoinIconRepository.getCachedIconsBySymbol() }.getOrDefault(emptyMap())
            if (cached.isNotEmpty()) {
                _coinIconsBySymbol.update { current -> cached + current }
            }
        }
        viewModelScope.launch {
            val persisted = runCatching { chartIndicatorRepository.getActiveState() }.getOrNull()
            if (persisted != null && !hasLocalIndicatorMutation) {
                val decoded = ChartIndicatorProfileCodec.decodeSetup(persisted.setup)
                _activeChartIndicator.value = decoded.activeOverlay
                _isVwapIndicatorEnabled.value = decoded.isVwapEnabled
                _isKeltnerIndicatorEnabled.value = decoded.isKeltnerEnabled
                _isFibonacciIndicatorEnabled.value = decoded.isFibonacciEnabled
                _isVolumeIndicatorEnabled.value = decoded.isVolumeEnabled
                _isRsiIndicatorEnabled.value = decoded.isRsiEnabled
                _isWallsIndicatorEnabled.value = decoded.isWallsEnabled
                _chartIndicatorConfig.value = decoded.config
                _activeIndicatorProfileId.value = persisted.activeProfileId
                ensureIndicatorWarmupLoadedIfNeeded()
            }
        }
        viewModelScope.launch {
            combine(
                coinAlerts,
                portfolioLocalRepository.observeTransactionsChronological(),
                activeVsCurrency
            ) { alerts, transactions, targetCurrency ->
                val target = targetCurrency.trim().lowercase(Locale.US).ifEmpty { "usd" }
                val alertsNeedFx = alerts.any { !it.vsCurrency.equals(target, ignoreCase = true) }
                val txNeedFx = transactions.any { !it.vsCurrency.equals(target, ignoreCase = true) }
                target == "brl" || alertsNeedFx || txNeedFx
            }
                .distinctUntilChanged()
                .collect { needsFx ->
                    if (needsFx) {
                        resolveBrlFxRate()
                    }
                }
        }
        viewModelScope.launch {
            var lastLanguage: br.com.terras.app.common.settings.AppLanguage? = null
            settingsRepository.settings
                .map { it.language to it.currency }
                .distinctUntilChanged()
                .collect { (language, _) ->
                    val prevLang = lastLanguage
                    lastLanguage = language
                    if (prevLang == null) return@collect
                    _dayTradeSetupState.update { current -> recomputeDayTradeSetupState(current) }
                    if (prevLang != language) {
                        val coinId = currentCoinId.value.trim()
                        if (coinId.isNotEmpty()) {
                            getDetailById(coinId)
                            getInsightsByCoinId(coinId)
                            val newsQuery = currentCoinName.ifBlank { currentCoinSymbol }
                            if (newsQuery.isNotBlank()) {
                                getNewsByQuery(newsQuery)
                            }
                        }
                    }
                }
        }
    }

    private suspend fun resolveBrlFxRate() {
        if (_usdToBrlRate.value == null) {
            runCatching { fxRateService.getCachedUsdToQuoteRate("brl") }
                .getOrNull()
                ?.takeIf { it.isFinite() && it > 0.0 }
                ?.let { _usdToBrlRate.value = it }
        }
        runCatching { fxRateService.resolveUsdToQuoteRate("brl") }
            .getOrNull()
            ?.takeIf { it.isFinite() && it > 0.0 }
            ?.let { _usdToBrlRate.value = it }
    }

    private fun resolveStoredChartDays(days: Int): Int =
        DaysOfChart.fromValue(days)?.value ?: DaysOfChart.DAY.value

    private val _selectedChartDays: MutableStateFlow<Int> = MutableStateFlow(
        resolveStoredChartDays(settingsRepository.currentSettings().selectedChartDays)
    )
    val selectedChartDays: StateFlow<Int> = _selectedChartDays.asStateFlow()

    private val _selectedChartType: MutableStateFlow<AppChartType> = MutableStateFlow(
        settingsRepository.currentSettings().chartType
    )
    val selectedChartType: StateFlow<AppChartType> = _selectedChartType.asStateFlow()

    private var webSocketJob: Job? = null
    private var chartLoadJob: Job? = null
    private var olderHistoryJob: Job? = null
    private var chartAiJob: Job? = null
    private var chartFollowUpJob: Job? = null
    private var lastChartIsBar: Boolean = _selectedChartType.value.isBarChart
    private var lastLoadedChartDays: Int = _selectedChartDays.value
    private var initialChartOldestTimestampMillis: Long? = null
    private var hasExpandedChartHistory: Boolean = false
    private var pendingWarmupRecheck: Boolean = false
    private var lastOlderHistoryTransientFailureMillis: Long = 0L
    private var nextFollowUpTurnSeq: Int = 0
    private var activeRealTimeCoinId: String? = null
    private var isScreenForeground: Boolean = true
    private var hasReceivedLivePriceForSession: Boolean = false
    private var hasReceivedLiveCandlesForSession: Boolean = false
    private var latestLiveCandlesForSession: List<LiveCandleTick> = emptyList()
    private val sessionLiveCandlesByBucket = LinkedHashMap<Long, LiveCandleTick>()
    private val coinGeckoVolumeAnchors = HashMap<Pair<String, Int>, Double>()
    private var latestLivePriceTickForSession: LivePriceTick? = null
    private var lastDayTradeTurnRequest: Pair<String, AiDayTradeAnalysisRequest>? = null
    private var lastMacroTurnQuestion: String? = null
    private var latestConfluenceSession: Pair<String, ConfluenceSessionSnapshot>? = null

    fun handleIntent(intent: DetailIntent) {
        when (intent) {
            is DetailIntent.LoadDetail -> getDetailById(intent.id)
            is DetailIntent.LoadChart -> {
                resetChartAiState()
                val targetDays = intent.days ?: _selectedChartDays.value
                if (intent.days != null && DaysOfChart.fromValue(intent.days) != null) {
                    _selectedChartDays.value = intent.days
                    viewModelScope.launch {
                        settingsRepository.setSelectedChartDays(intent.days)
                    }
                }
                getChartById(intent.id, targetDays)
            }
            is DetailIntent.LoadOlderChartHistory -> loadOlderChartHistory(
                requestedCandles = DEFAULT_SCROLL_PAGE_CANDLES,
                isWarmupRequest = false
            )
            is DetailIntent.SelectChartType -> {
                val targetType = AppChartType.fromIsBarChart(intent.isBarChart)
                lastChartIsBar = targetType.isBarChart
                if (_selectedChartType.value != targetType) {
                    _selectedChartType.value = targetType
                    viewModelScope.launch {
                        settingsRepository.setChartType(targetType)
                    }
                }
            }
            is DetailIntent.LoadInsights -> getInsightsByCoinId(intent.coinId)
            is DetailIntent.LoadNews -> getNewsByQuery(intent.query)
            is DetailIntent.ToggleFavorite -> toggleFavorite(intent.coinId)
            is DetailIntent.Refresh -> {
                val targetDays = intent.days ?: _selectedChartDays.value
                refreshAll(intent.id, targetDays)
            }
            is DetailIntent.ToggleRealTime -> toggleRealTime(intent.enabled, intent.coinId, intent.coinSymbol)
            is DetailIntent.ToggleOrderBookExpanded -> {
                _isOrderBookExpanded.value = intent.expanded
            }
            is DetailIntent.SelectOrderBookMultiplier -> {
                _orderBookMultiplier.value = intent.multiplier
            }
            is DetailIntent.AnalyzeChartWithAi -> analyzeChartWithAi(
                isBarChart = intent.isBarChart,
                forceRefresh = intent.forceRefresh
            )
            is DetailIntent.EnrichChartAnalysisWithMacro -> enrichChartAnalysisWithMacro()
            is DetailIntent.DismissMacroEnrichmentPrompt -> {
                _macroEnrichmentState.update {
                    it.copy(isPromptDismissed = true, errorMessage = null)
                }
            }
            is DetailIntent.SelectChartHistory -> selectChartHistory(intent.historyId)
            is DetailIntent.AskChartFollowUp -> askChartFollowUp(intent.question)
            is DetailIntent.OpenDayTradeSetup -> openDayTradeSetup()
            is DetailIntent.DismissDayTradeSetup -> dismissDayTradeSetup()
            is DetailIntent.UpdateDayTradeCapital -> updateDayTradeCapital(intent.input)
            is DetailIntent.UpdateDayTradeRisk -> updateDayTradeRisk(intent.input)
            is DetailIntent.SelectDayTradeRiskMode -> selectDayTradeRiskMode(intent.isPercent)
            is DetailIntent.SelectDayTradeDirection -> selectDayTradeDirection(intent.isLong)
            is DetailIntent.SubmitDayTradeAnalysis -> submitDayTradeAnalysis()
            is DetailIntent.ClearChartAiAnalysis -> resetChartAiState()
            is DetailIntent.ToggleChartIndicator -> toggleChartIndicator(intent.indicator)
            is DetailIntent.OpenChartIndicatorSettings -> {
                _isIndicatorSettingsVisible.value = true
            }
            is DetailIntent.DismissChartIndicatorSettings -> {
                _isIndicatorSettingsVisible.value = false
            }
            is DetailIntent.ApplyChartIndicatorConfig -> applyChartIndicatorConfig(intent.config)
            is DetailIntent.ResetChartIndicatorConfig -> resetChartIndicatorConfig()
            is DetailIntent.SaveChartIndicatorProfile -> saveChartIndicatorProfile(
                name = intent.name,
                configOverride = intent.configOverride
            )
            is DetailIntent.SelectChartIndicatorProfile -> selectChartIndicatorProfile(intent.profileId)
            is DetailIntent.UpdateChartIndicatorProfile -> updateChartIndicatorProfile(
                profileId = intent.profileId,
                configOverride = intent.configOverride
            )
            is DetailIntent.DeleteChartIndicatorProfile -> deleteChartIndicatorProfile(intent.profileId)
            is DetailIntent.CreatePriceAlert -> createPriceAlert(
                coinId = intent.coinId,
                direction = intent.direction,
                targetPrice = intent.targetPrice,
                frequency = intent.frequency
            )
            is DetailIntent.TogglePriceAlert -> togglePriceAlert(intent.alertId, intent.enabled)
            is DetailIntent.DeletePriceAlert -> deletePriceAlert(intent.alertId)
            is DetailIntent.CreateConfluenceAlert -> createConfluenceAlert(
                coinId = intent.coinId,
                tradeType = intent.tradeType,
                horizon = intent.horizon,
                condition = intent.condition,
                targetScore = intent.targetScore,
                repeatEnabled = intent.repeatEnabled,
                repeatIntervalMinutes = intent.repeatIntervalMinutes
            )
            is DetailIntent.ToggleConfluenceAlert -> toggleConfluenceAlert(intent.alertId, intent.enabled)
            is DetailIntent.DeleteConfluenceAlert -> deleteConfluenceAlert(intent.alertId)
            is DetailIntent.SelectTradingHorizon -> {
                _tradingHorizon.value = intent.horizon
            }
            is DetailIntent.SyncConfluenceSession -> {
                latestConfluenceSession = intent.coinSymbol.uppercase(Locale.US) to intent.snapshot
            }
        }
    }

    private fun toggleChartIndicator(indicator: ChartOverlayIndicator) {
        hasLocalIndicatorMutation = true
        when (indicator) {
            ChartOverlayIndicator.VWAP -> _isVwapIndicatorEnabled.update { !it }
            ChartOverlayIndicator.KELTNER -> _isKeltnerIndicatorEnabled.update { !it }
            ChartOverlayIndicator.FIBONACCI -> _isFibonacciIndicatorEnabled.update { !it }
            ChartOverlayIndicator.VOL -> _isVolumeIndicatorEnabled.update { !it }
            ChartOverlayIndicator.RSI -> _isRsiIndicatorEnabled.update { !it }
            ChartOverlayIndicator.WALLS -> _isWallsIndicatorEnabled.update { !it }
            else -> _activeChartIndicator.update { current ->
                if (current == indicator) ChartOverlayIndicator.NONE else indicator
            }
        }
        persistCurrentIndicatorState()
        ensureIndicatorWarmupLoadedIfNeeded()
    }

    private fun applyChartIndicatorConfig(config: ChartIndicatorConfig) {
        if (!config.isValid()) return
        hasLocalIndicatorMutation = true
        _chartIndicatorConfig.value = config
        _isIndicatorSettingsVisible.value = false
        persistCurrentIndicatorState()
        ensureIndicatorWarmupLoadedIfNeeded()
    }

    private fun resetChartIndicatorConfig() {
        hasLocalIndicatorMutation = true
        _chartIndicatorConfig.value = ChartIndicatorConfig()
        persistCurrentIndicatorState()
        ensureIndicatorWarmupLoadedIfNeeded()
    }

    private fun currentSavedSetup(): SavedChartIndicatorSetup {
        return ChartIndicatorProfileCodec.toSavedSetup(
            activeOverlay = _activeChartIndicator.value,
            isVwapEnabled = _isVwapIndicatorEnabled.value,
            isKeltnerEnabled = _isKeltnerIndicatorEnabled.value,
            isFibonacciEnabled = _isFibonacciIndicatorEnabled.value,
            isVolumeEnabled = _isVolumeIndicatorEnabled.value,
            isRsiEnabled = _isRsiIndicatorEnabled.value,
            isWallsEnabled = _isWallsIndicatorEnabled.value,
            config = _chartIndicatorConfig.value
        )
    }

    private fun persistCurrentIndicatorState() {
        val snapshot = PersistedChartIndicatorState(
            setup = currentSavedSetup(),
            activeProfileId = _activeIndicatorProfileId.value
        )
        viewModelScope.launch {
            chartIndicatorRepository.saveActiveState(snapshot)
        }
    }

    private fun saveChartIndicatorProfile(
        name: String,
        configOverride: ChartIndicatorConfig?
    ) {
        hasLocalIndicatorMutation = true
        if (configOverride != null && configOverride.isValid()) {
            _chartIndicatorConfig.value = configOverride
            ensureIndicatorWarmupLoadedIfNeeded()
        }
        val setup = currentSavedSetup()
        viewModelScope.launch {
            val result = chartIndicatorRepository.saveNewProfile(
                name = name,
                setup = setup
            )
            if (result is SaveChartIndicatorProfileResult.Success) {
                _activeIndicatorProfileId.value = result.profile.id
            }
        }
    }

    private fun selectChartIndicatorProfile(profileId: Long) {
        hasLocalIndicatorMutation = true
        viewModelScope.launch {
            val selected = chartIndicatorRepository.selectProfile(profileId) ?: return@launch
            val decoded = ChartIndicatorProfileCodec.decodeSetup(selected.setup)
            _activeChartIndicator.value = decoded.activeOverlay
            _isVwapIndicatorEnabled.value = decoded.isVwapEnabled
            _isKeltnerIndicatorEnabled.value = decoded.isKeltnerEnabled
            _isFibonacciIndicatorEnabled.value = decoded.isFibonacciEnabled
            _isVolumeIndicatorEnabled.value = decoded.isVolumeEnabled
            _isRsiIndicatorEnabled.value = decoded.isRsiEnabled
            _isWallsIndicatorEnabled.value = decoded.isWallsEnabled
            _chartIndicatorConfig.value = decoded.config
            _activeIndicatorProfileId.value = selected.id
            ensureIndicatorWarmupLoadedIfNeeded()
        }
    }

    private fun updateChartIndicatorProfile(
        profileId: Long,
        configOverride: ChartIndicatorConfig?
    ) {
        hasLocalIndicatorMutation = true
        if (configOverride != null && configOverride.isValid()) {
            _chartIndicatorConfig.value = configOverride
            ensureIndicatorWarmupLoadedIfNeeded()
        }
        val setup = currentSavedSetup()
        viewModelScope.launch {
            val updated = chartIndicatorRepository.updateProfile(
                profileId = profileId,
                setup = setup
            )
            if (updated != null) {
                _activeIndicatorProfileId.value = updated.id
            }
        }
    }

    private fun deleteChartIndicatorProfile(profileId: Long) {
        viewModelScope.launch {
            chartIndicatorRepository.deleteProfile(profileId)
            if (_activeIndicatorProfileId.value == profileId) {
                _activeIndicatorProfileId.value = null
            }
        }
    }

    private fun resetChartAiState() {
        chartAiJob?.cancel()
        chartFollowUpJob?.cancel()
        _aiChartAnalysis.value = AiAnalysisUiState.Idle
        _aiChartFollowUps.value = emptyList()
        _selectedChartHistoryId.value = null
        lastDayTradeTurnRequest = null
        lastMacroTurnQuestion = null
        _dayTradeSetupState.value = defaultDayTradeSetupState()
        _macroEnrichmentState.value = ChartMacroEnrichmentUiState()
    }

    fun consumeRefreshErrorMessage() {
        _refreshErrorMessage.value = null
    }

    fun trackDetailTabSelected(tab: String) {
        analyticsTracker.track(
            AnalyticsEvent.TabSelected(
                screen = "coin_detail",
                tab = tab
            )
        )
    }

    fun trackArticleOpened(url: String) {
        if (url.isBlank()) return
        analyticsTracker.track(
            AnalyticsEvent.ArticleOpened(
                source = AnalyticsEvent.ArticleOpened.SOURCE_COIN_DETAIL,
                domain = AnalyticsSanitizer.extractDomain(url)
            )
        )
    }

    fun toggleFavorite(coinId: String) {
        if (coinId.isBlank()) return
        currentCoinId.value = coinId
        viewModelScope.launch {
            val isFavoriteNow = favoriteLocalRepository.toggleFavorite(coinId)
            analyticsTracker.track(
                AnalyticsEvent.FavoriteToggled(
                    coinId = coinId,
                    isFavorite = isFavoriteNow
                )
            )
        }
    }

    private fun createPriceAlert(
        coinId: String,
        direction: PriceAlertDirection,
        targetPrice: Double,
        frequency: ConfluenceAlertFrequency = ConfluenceAlertFrequency.ONCE
    ) {
        val cleanCoinId = coinId.trim()
        if (cleanCoinId.isEmpty() || !targetPrice.isFinite() || targetPrice <= 0.0) return
        val loadedCoin = (_detail.value as? DetailState.SuccessDetail)?.coin
        val symbol = loadedCoin?.symbol?.trim().orEmpty().ifBlank { currentCoinSymbol }
        val name = loadedCoin?.name?.trim().orEmpty().ifBlank { currentCoinName }
        val image = loadedCoin?.image?.trim().orEmpty()
        val vsCurrency = currentVsCurrency()
        viewModelScope.launch {
            priceAlertRepository.createAlert(
                CreatePriceAlertRequest(
                    coinId = cleanCoinId,
                    coinSymbol = symbol,
                    coinName = name,
                    coinImageUrl = image,
                    vsCurrency = vsCurrency,
                    direction = direction,
                    targetPrice = targetPrice,
                    repeatEnabled = frequency.repeatEnabled,
                    repeatIntervalMinutes = frequency.intervalMinutes
                )
            )
            analyticsTracker.track(
                AnalyticsEvent.AlertCreated(
                    alertType = AnalyticsEvent.AlertCreated.TYPE_PRICE,
                    coinId = cleanCoinId
                )
            )
        }
    }

    private fun togglePriceAlert(alertId: Long, enabled: Boolean) {
        viewModelScope.launch {
            priceAlertRepository.setEnabled(alertId = alertId, enabled = enabled)
            analyticsTracker.track(
                AnalyticsEvent.AlertToggled(
                    alertType = AnalyticsEvent.AlertCreated.TYPE_PRICE,
                    enabled = enabled
                )
            )
        }
    }

    private fun deletePriceAlert(alertId: Long) {
        viewModelScope.launch {
            priceAlertRepository.deleteAlert(alertId = alertId)
            analyticsTracker.track(
                AnalyticsEvent.AlertDeleted(alertType = AnalyticsEvent.AlertCreated.TYPE_PRICE)
            )
        }
    }

    private fun createConfluenceAlert(
        coinId: String,
        tradeType: ConfluenceTradeType,
        horizon: ConfluenceAlertHorizon,
        condition: ConfluenceAlertCondition,
        targetScore: Int,
        repeatEnabled: Boolean,
        repeatIntervalMinutes: Int
    ) {
        val cleanCoinId = coinId.trim()
        if (cleanCoinId.isEmpty() ||
            targetScore !in ConfluenceAlertRecord.MIN_SCORE..ConfluenceAlertRecord.MAX_SCORE
        ) {
            return
        }
        val loadedCoin = (_detail.value as? DetailState.SuccessDetail)?.coin
        val symbol = loadedCoin?.symbol?.trim().orEmpty().ifBlank { currentCoinSymbol }
        val name = loadedCoin?.name?.trim().orEmpty().ifBlank { currentCoinName }
        val image = loadedCoin?.image?.trim().orEmpty()
        viewModelScope.launch {
            confluenceAlertRepository.createAlert(
                CreateConfluenceAlertRequest(
                    coinId = cleanCoinId,
                    coinSymbol = symbol,
                    coinName = name,
                    coinImageUrl = image,
                    tradeType = tradeType,
                    horizon = horizon,
                    condition = condition,
                    targetScore = targetScore,
                    repeatEnabled = repeatEnabled,
                    repeatIntervalMinutes = repeatIntervalMinutes
                )
            )
            analyticsTracker.track(
                AnalyticsEvent.AlertCreated(
                    alertType = AnalyticsEvent.AlertCreated.TYPE_CONFLUENCE,
                    coinId = cleanCoinId
                )
            )
        }
    }

    private fun toggleConfluenceAlert(alertId: Long, enabled: Boolean) {
        viewModelScope.launch {
            confluenceAlertRepository.setEnabled(alertId = alertId, enabled = enabled)
            analyticsTracker.track(
                AnalyticsEvent.AlertToggled(
                    alertType = AnalyticsEvent.AlertCreated.TYPE_CONFLUENCE,
                    enabled = enabled
                )
            )
        }
    }

    private fun deleteConfluenceAlert(alertId: Long) {
        viewModelScope.launch {
            confluenceAlertRepository.deleteAlert(alertId = alertId)
            analyticsTracker.track(
                AnalyticsEvent.AlertDeleted(alertType = AnalyticsEvent.AlertCreated.TYPE_CONFLUENCE)
            )
        }
    }

    fun getDetailById(id: String) {
        val isNewCoin = currentCoinId.value.isNotBlank() && currentCoinId.value != id
        if (isNewCoin) {
            stopRealTime()
            chartAiJob?.cancel()
            chartFollowUpJob?.cancel()
            _aiChartAnalysis.value = AiAnalysisUiState.Idle
            _aiChartFollowUps.value = emptyList()
            _selectedChartHistoryId.value = null
            lastDayTradeTurnRequest = null
            lastMacroTurnQuestion = null
            _dayTradeSetupState.value = defaultDayTradeSetupState()
            _macroEnrichmentState.value = ChartMacroEnrichmentUiState()
            _isOrderBookExpanded.value = false
            _orderBookMultiplier.value = OrderBookMultiplier.DEFAULT
            _orderBookPairAvailability.value = null
            _isIndicatorSettingsVisible.value = false
        }
        currentCoinId.value = id
        viewModelScope.launch {
            if (isNewCoin || _detail.value is DetailState.Error) {
                _detail.value = DetailState.Loading
            }
            useCase.getDetailById(id)
                .onSuccess { result ->
                    syncStaleSnapshotTimestamp()
                    currentCoinName = result.name
                    currentCoinSymbol = result.symbol
                    marketStreamHub.seedCoinMetadata(result.toMarketCoinMetadata(coinId = id))
                    val cleanSymbol = result.symbol.trim().uppercase(Locale.US)
                    if (cleanSymbol.isNotEmpty() && result.image.isNotBlank()) {
                        _coinIconsBySymbol.update { it + (cleanSymbol to result.image) }
                    }
                    val pairAvailable = resolveOrderBookPairAvailability(cleanSymbol)
                    _orderBookPairAvailability.value = cleanSymbol to pairAvailable
                    val preserveLiveTimestamp = _isRealTimeActive.value &&
                        activeRealTimeCoinId.equals(id, ignoreCase = true) &&
                        hasReceivedLivePriceForSession
                    if (!preserveLiveTimestamp) {
                        _lastUpdatedAtMillis.value = System.currentTimeMillis()
                    }
                    _detail.update { current ->
                        DetailState.SuccessDetail(
                            mergeDetailPreservingLiveSnapshot(
                                coinId = id,
                                currentState = current,
                                fetched = result
                            )
                        )
                    }
                    if (pairAvailable && isScreenForeground) {
                        startRealTimeIfAvailable(
                            coinId = id,
                            coinSymbol = result.symbol
                        )
                    }
                    if (pairAvailable) {
                        upgradeChartWithHistoricalCandlesIfNeeded(
                            coinId = id,
                            coinSymbol = cleanSymbol
                        )
                    }
                }
                .onFailure {
                    syncStaleSnapshotTimestamp()
                    _detail.update {
                        DetailState.Error
                    }
                }
        }
    }

    private suspend fun resolveOrderBookPairAvailability(cleanSymbol: String): Boolean {
        if (cleanSymbol.isEmpty()) return false
        val cached = _orderBookPairAvailability.value
        if (cached != null && cached.first == cleanSymbol) {
            return cached.second
        }
        return try {
            orderBookService.isPairAvailable(cleanSymbol)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            false
        }
    }

    fun onScreenForeground() {
        isScreenForeground = true
        val coinId = currentCoinId.value.trim()
        val symbol = currentCoinSymbol.trim()
        if (coinId.isEmpty() || symbol.isEmpty()) return
        val cleanSymbol = symbol.uppercase(Locale.US)
        val knownAvailability = _orderBookPairAvailability.value
        if (knownAvailability != null && knownAvailability.first == cleanSymbol && knownAvailability.second) {
            startRealTimeIfAvailable(coinId = coinId, coinSymbol = symbol)
        }
    }

    fun onScreenBackground() {
        isScreenForeground = false
        stopRealTime()
    }

    fun toggleRealTime(enabled: Boolean, coinId: String, coinSymbol: String = "") {
        if (!enabled) {
            stopRealTime()
            return
        }
        startRealTimeIfAvailable(
            coinId = coinId,
            coinSymbol = coinSymbol,
            resetAiState = true
        )
    }

    private fun startRealTimeIfAvailable(
        coinId: String,
        coinSymbol: String = "",
        resetAiState: Boolean = false
    ) {
        val normalizedCoinId = coinId.trim()
        if (normalizedCoinId.isEmpty()) {
            stopRealTime()
            return
        }

        val resolvedSymbol = coinSymbol.trim()
            .ifBlank { (_detail.value as? DetailState.SuccessDetail)?.coin?.symbol.orEmpty().trim() }
            .ifBlank { currentCoinSymbol.trim() }
        val cleanSymbol = resolvedSymbol.uppercase(Locale.US)

        if (cleanSymbol.isEmpty()) {
            stopRealTime()
            return
        }

        val knownAvailability = _orderBookPairAvailability.value
        if (knownAvailability != null && knownAvailability.first == cleanSymbol && !knownAvailability.second) {
            stopRealTime()
            return
        }

        if (_isRealTimeActive.value &&
            activeRealTimeCoinId.equals(normalizedCoinId, ignoreCase = true) &&
            webSocketJob?.isActive == true
        ) {
            return
        }

        webSocketJob?.cancel()
        if (resetAiState) {
            resetChartAiState()
        }
        activeRealTimeCoinId = normalizedCoinId
        hasReceivedLivePriceForSession = false
        hasReceivedLiveCandlesForSession = false
        latestLiveCandlesForSession = emptyList()
        sessionLiveCandlesByBucket.clear()
        latestLivePriceTickForSession = null
        _isRealTimeActive.value = true
        _realTimeConnectionStatus.value = RealTimeConnectionStatus.CONNECTING

        webSocketJob = viewModelScope.launch {
            val pairAvailable = resolveOrderBookPairAvailability(cleanSymbol)
            _orderBookPairAvailability.value = cleanSymbol to pairAvailable
            if (!pairAvailable) {
                stopRealTime()
                return@launch
            }

            try {
                webSocketService.observeLiveMarketStream(
                    coinId = normalizedCoinId,
                    coinSymbol = cleanSymbol
                ).collect { event ->
                    when (event) {
                        is LiveMarketStreamEvent.Connected -> {
                            _realTimeConnectionStatus.value = RealTimeConnectionStatus.CONNECTED
                        }
                        is LiveMarketStreamEvent.Reconnecting -> {
                            _realTimeConnectionStatus.value = RealTimeConnectionStatus.RECONNECTING
                        }
                        is LiveMarketStreamEvent.Unavailable -> {
                            // Silently fall back to CoinGecko data; next foreground resume or pull-to-refresh will retry.
                            stopRealTime()
                        }
                        is LiveMarketStreamEvent.CandleBatch -> {
                            _realTimeConnectionStatus.value = RealTimeConnectionStatus.CONNECTED
                            applyLiveCandleBatch(
                                candles = event.candles,
                                coinId = normalizedCoinId,
                                locale = Locale.US
                            )
                        }
                        is LiveMarketStreamEvent.PriceTick -> {
                            _realTimeConnectionStatus.value = RealTimeConnectionStatus.CONNECTED
                            applyLivePriceTick(
                                tick = event.tick,
                                coinId = normalizedCoinId,
                                locale = Locale.US
                            )
                        }
                    }
                }
            } finally {
                if (activeRealTimeCoinId.equals(normalizedCoinId, ignoreCase = true)) {
                    activeRealTimeCoinId = null
                    hasReceivedLivePriceForSession = false
                    hasReceivedLiveCandlesForSession = false
                    latestLiveCandlesForSession = emptyList()
                    sessionLiveCandlesByBucket.clear()
                    latestLivePriceTickForSession = null
                    _isRealTimeActive.value = false
                    _realTimeConnectionStatus.value = RealTimeConnectionStatus.IDLE
                }
            }
        }
    }

    private fun applyLiveCandleBatch(
        candles: List<LiveCandleTick>,
        coinId: String,
        locale: Locale = Locale.US
    ) {
        val validCandles = filterValidCandles(candles, coinId)
        if (validCandles.isEmpty()) return
        hasReceivedLiveCandlesForSession = true
        validCandles.forEach { candle ->
            val bucket = candle.startTimestampMillis / LIVE_CANDLE_BUCKET_MS
            sessionLiveCandlesByBucket[bucket] = candle
        }
        if (sessionLiveCandlesByBucket.size > MAX_REALTIME_CHART_POINTS) {
            val sorted = sessionLiveCandlesByBucket.entries
                .sortedBy { it.key }
                .takeLast(MAX_REALTIME_CHART_POINTS)
            sessionLiveCandlesByBucket.clear()
            sorted.forEach { sessionLiveCandlesByBucket[it.key] = it.value }
        }
        val accumulatedCandles = sessionLiveCandlesByBucket.values
            .sortedBy { it.startTimestampMillis }
        latestLiveCandlesForSession = accumulatedCandles

        _chart.update { state ->
            mergeCandlesIntoChartState(
                coinId = coinId,
                chartState = state,
                candles = accumulatedCandles,
                locale = locale
            )
        }
    }

    private fun filterValidCandles(
        candles: List<LiveCandleTick>,
        coinId: String
    ): List<LiveCandleTick> = candles.filter { candle ->
        candle.coinId.equals(coinId, ignoreCase = true) &&
            candle.vsCurrency.equals("usd", ignoreCase = true) &&
            candle.startTimestampMillis > 0L &&
            candle.close.isFinite() &&
            candle.close > 0.0
    }

    private fun mergeCandlesIntoChartState(
        coinId: String,
        chartState: DetailState,
        candles: List<LiveCandleTick>,
        locale: Locale
    ): DetailState {
        if (candles.isEmpty()) return chartState
        val successChart = chartState as? DetailState.SuccessChart
        val resolvedDays = successChart?.days ?: lastLoadedChartDays
        val knownAnchorVolume = coinGeckoVolumeAnchors[coinId.lowercase(Locale.US) to resolvedDays]
        if (successChart == null || successChart.chart.chartData.isEmpty()) {
            val bootstrapped = mergeLiveCandleBatchIntoChartPoints(
                existing = emptyList(),
                candles = candles,
                formatClose = { close -> close.formatLivePrice(locale) },
                anchorVolumeOverride = knownAnchorVolume
            )
            if (bootstrapped.isEmpty()) return chartState
            val baseChart = CoinChartDetailVO(chartData = bootstrapped)
            return DetailState.SuccessChart(
                chart = DaysOfChart.applyTimeframeWindow(baseChart, resolvedDays),
                days = resolvedDays
            )
        }

        val existing = successChart.chart.chartData
        val effectiveAnchorVolume = knownAnchorVolume ?: resolveCoinGeckoAnchorVolume(existing)
        val candleIntervalMs = DaysOfChart.resolveCandleIntervalMs(successChart.days)
        val mergedPoints = if (DaysOfChart.resolveApiDays(successChart.days) > 1) {
            mergeLiveCandleBatchIntoMultiDayChartPoints(
                existing = existing,
                candles = candles,
                formatClose = { close -> close.formatLivePrice(locale) },
                anchorVolumeOverride = effectiveAnchorVolume,
                candleIntervalMs = candleIntervalMs
            )
        } else {
            mergeLiveCandleBatchIntoChartPoints(
                existing = existing,
                candles = candles,
                formatClose = { close -> close.formatLivePrice(locale) },
                maxPoints = maxOf(MAX_REALTIME_CHART_POINTS, existing.size + candles.size)
                    .coerceAtMost(MAX_EXTENDED_HISTORY_POINTS),
                anchorVolumeOverride = effectiveAnchorVolume
            )
        }
        val mergedChart = successChart.chart.copy(chartData = mergedPoints)
        val updatedChart = if (hasExpandedChartHistory) {
            mergedChart
        } else {
            DaysOfChart.applyTimeframeWindow(
                chart = mergedChart,
                value = successChart.days
            )
        }
        return successChart.copy(chart = updatedChart)
    }

    private fun applyLivePriceTick(
        tick: LivePriceTick,
        coinId: String,
        locale: Locale = Locale.US
    ) {
        val validated = validateAndFormatLiveTick(
            tick = tick,
            expectedCoinId = coinId,
            expectedVsCurrency = "usd",
            locale = locale
        ) ?: return

        hasReceivedLivePriceForSession = true
        latestLivePriceTickForSession = tick
        _lastUpdatedAtMillis.value = validated.timestampMillis

        _detail.update { state ->
            val success = state as? DetailState.SuccessDetail ?: return@update state
            val updatedTrend = validated.change24h?.let { change ->
                when {
                    change > 0.0 -> TrendColor.UP
                    change < 0.0 -> TrendColor.DOWN
                    else -> TrendColor.FLAT
                }
            } ?: success.coin.trendColor

            val updatedChanges = if (validated.formattedChange24h != null) {
                success.coin.priceChangePercentageList.mapIndexed { index, item ->
                    if (index == 0 || item.priceChangeTime.equals("1D", ignoreCase = true)) {
                        item.copy(
                            priceChangeValue = validated.formattedChange24h,
                            trendColor = updatedTrend,
                            rawPercentage = validated.change24h ?: item.rawPercentage
                        )
                    } else {
                        item
                    }
                }
            } else {
                success.coin.priceChangePercentageList
            }

            DetailState.SuccessDetail(
                success.coin.copy(
                    price = validated.formattedPrice,
                    rawPrice = validated.price,
                    trendColor = updatedTrend,
                    priceChangePercentageList = updatedChanges
                )
            )
        }

        _chart.update { state ->
            mergePriceTickIntoChartState(
                chartState = state,
                validated = validated
            )
        }
    }

    private fun mergePriceTickIntoChartState(
        chartState: DetailState,
        validated: ValidatedLiveTick
    ): DetailState {
        val successChart = chartState as? DetailState.SuccessChart ?: return chartState
        val existing = successChart.chart.chartData
        val last = existing.lastOrNull()
        val candleIntervalMs = DaysOfChart.resolveCandleIntervalMs(successChart.days)
        val isMultiDay = DaysOfChart.resolveApiDays(successChart.days) > 1 && existing.size >= 2
        val maxPoints = maxOf(MAX_REALTIME_CHART_POINTS, existing.size + 1)
            .coerceAtMost(MAX_EXTENDED_HISTORY_POINTS)
        var didRollOverCandle = false
        val updatedPoints = when {
            existing.isEmpty() -> listOf(
                DataPoint(
                    date = validated.timestampMillis.toFormatDate(),
                    y = validated.price,
                    xLabel = validated.timestampMillis.toChartHour(),
                    yLabel = validated.formattedPrice,
                    hourLabel = validated.timestampMillis.toChartHour(),
                    dayLabel = validated.timestampMillis.toChartDay(),
                    timestampMillis = validated.timestampMillis,
                    volume = 0.0
                )
            )
            isMultiDay && last != null -> {
                val effectiveIntervalMs = candleIntervalMs?.takeIf { it > 0L }
                    ?: (last.timestampMillis - existing[existing.lastIndex - 1].timestampMillis)
                        .coerceAtLeast(LIVE_CANDLE_BUCKET_MS)
                val lastBucket = DaysOfChart.alignTimestampToCandleBucket(
                    timestampMillis = last.timestampMillis,
                    candleIntervalMs = effectiveIntervalMs
                )
                val tickBucket = DaysOfChart.alignTimestampToCandleBucket(
                    timestampMillis = validated.timestampMillis,
                    candleIntervalMs = effectiveIntervalMs
                )
                if (tickBucket <= lastBucket) {
                    val updatedLast = last.copy(
                        y = validated.price,
                        yLabel = validated.formattedPrice,
                        open = last.open ?: last.y,
                        high = maxOf(last.high ?: last.y, last.y, validated.price),
                        low = minOf(last.low ?: last.y, last.y, validated.price)
                    )
                    existing.dropLast(1) + updatedLast
                } else {
                    didRollOverCandle = true
                    val isPureOhlcSeries = last.open != null
                    val newBar = DataPoint(
                        date = tickBucket.toFormatDate(),
                        y = validated.price,
                        xLabel = tickBucket.toChartHour(),
                        yLabel = validated.formattedPrice,
                        hourLabel = tickBucket.toChartHour(),
                        dayLabel = tickBucket.toChartDay(),
                        timestampMillis = tickBucket,
                        volume = if (isPureOhlcSeries) {
                            0.0
                        } else {
                            last.volume.takeIf { it.isFinite() && it > 0.0 } ?: 0.0
                        },
                        open = last.y,
                        high = maxOf(last.y, validated.price),
                        low = minOf(last.y, validated.price)
                    )
                    (existing + newBar).takeLast(maxPoints)
                }
            }
            last != null && last.open != null &&
                (validated.timestampMillis / LIVE_CANDLE_BUCKET_MS) == (last.timestampMillis / LIVE_CANDLE_BUCKET_MS) -> {
                val updatedCandle = last.copy(
                    y = validated.price,
                    yLabel = validated.formattedPrice,
                    high = maxOf(last.high ?: validated.price, validated.price),
                    low = minOf(last.low ?: validated.price, validated.price)
                )
                existing.dropLast(1) + updatedCandle
            }
            last != null &&
                last.timestampMillis >= validated.timestampMillis - LIVE_POINT_BUCKET_MS &&
                (candleIntervalMs == null ||
                    DaysOfChart.alignTimestampToCandleBucket(last.timestampMillis, candleIntervalMs) ==
                    DaysOfChart.alignTimestampToCandleBucket(validated.timestampMillis, candleIntervalMs)) -> {
                val livePoint = DataPoint(
                    date = validated.timestampMillis.toFormatDate(),
                    y = validated.price,
                    xLabel = validated.timestampMillis.toChartHour(),
                    yLabel = validated.formattedPrice,
                    hourLabel = validated.timestampMillis.toChartHour(),
                    dayLabel = validated.timestampMillis.toChartDay(),
                    timestampMillis = validated.timestampMillis,
                    volume = last.volume
                )
                existing.dropLast(1) + livePoint
            }
            else -> {
                val livePoint = DataPoint(
                    date = validated.timestampMillis.toFormatDate(),
                    y = validated.price,
                    xLabel = validated.timestampMillis.toChartHour(),
                    yLabel = validated.formattedPrice,
                    hourLabel = validated.timestampMillis.toChartHour(),
                    dayLabel = validated.timestampMillis.toChartDay(),
                    timestampMillis = validated.timestampMillis,
                    volume = last?.volume ?: 0.0
                )
                (existing + livePoint).takeLast(maxPoints)
            }
        }
        val baseChart = successChart.chart.copy(chartData = updatedPoints)
        val finalChart = if (didRollOverCandle && !hasExpandedChartHistory) {
            DaysOfChart.applyTimeframeWindow(chart = baseChart, value = successChart.days)
        } else {
            baseChart
        }
        return successChart.copy(chart = finalChart)
    }

    private fun overlayActiveLiveDataOntoChart(
        coinId: String,
        chartState: DetailState
    ): DetailState {
        if (!_isRealTimeActive.value || !activeRealTimeCoinId.equals(coinId, ignoreCase = true)) {
            return chartState
        }
        var updated = chartState
        val cachedCandles = filterValidCandles(latestLiveCandlesForSession, coinId)
        if (cachedCandles.isNotEmpty()) {
            updated = mergeCandlesIntoChartState(coinId, updated, cachedCandles, Locale.US)
        }
        val cachedTick = latestLivePriceTickForSession
        if (cachedTick != null) {
            val validated = validateAndFormatLiveTick(cachedTick, coinId, "usd", Locale.US)
            if (validated != null) {
                updated = mergePriceTickIntoChartState(updated, validated)
            }
        }
        return updated
    }

    private fun mergeDetailPreservingLiveSnapshot(
        coinId: String,
        currentState: DetailState,
        fetched: CoinDetailVO
    ): CoinDetailVO {
        val currentSuccess = currentState as? DetailState.SuccessDetail ?: return fetched
        if (!_isRealTimeActive.value ||
            !activeRealTimeCoinId.equals(coinId, ignoreCase = true) ||
            !hasReceivedLivePriceForSession
        ) {
            return fetched
        }
        val liveCoin = currentSuccess.coin
        val mergedChanges = if (
            fetched.priceChangePercentageList.isNotEmpty() &&
            liveCoin.priceChangePercentageList.isNotEmpty()
        ) {
            val liveFirst = liveCoin.priceChangePercentageList.firstOrNull {
                it.priceChangeTime.equals("1D", ignoreCase = true)
            } ?: liveCoin.priceChangePercentageList.first()
            fetched.priceChangePercentageList.mapIndexed { index, item ->
                if (index == 0 || item.priceChangeTime.equals("1D", ignoreCase = true)) {
                    item.copy(
                        priceChangeValue = liveFirst.priceChangeValue,
                        trendColor = liveFirst.trendColor,
                        rawPercentage = liveFirst.rawPercentage ?: item.rawPercentage
                    )
                } else {
                    item
                }
            }
        } else {
            fetched.priceChangePercentageList
        }
        return fetched.copy(
            price = liveCoin.price,
            rawPrice = liveCoin.rawPrice,
            trendColor = liveCoin.trendColor,
            priceChangePercentageList = mergedChanges
        )
    }

    private fun stopRealTime() {
        webSocketJob?.cancel()
        webSocketJob = null
        activeRealTimeCoinId = null
        hasReceivedLivePriceForSession = false
        hasReceivedLiveCandlesForSession = false
        latestLiveCandlesForSession = emptyList()
        sessionLiveCandlesByBucket.clear()
        latestLivePriceTickForSession = null
        _isRealTimeActive.value = false
        _realTimeConnectionStatus.value = RealTimeConnectionStatus.IDLE
    }

    override fun onCleared() {
        super.onCleared()
        webSocketJob?.cancel()
        chartAiJob?.cancel()
        chartFollowUpJob?.cancel()
    }

    private fun selectChartHistory(historyId: Long) {
        chartAiJob?.cancel()
        chartFollowUpJob?.cancel()
        _aiChartFollowUps.value = emptyList()
        lastDayTradeTurnRequest = null
        lastMacroTurnQuestion = null
        _dayTradeSetupState.update { it.copy(isVisible = false) }
        _macroEnrichmentState.value = ChartMacroEnrichmentUiState()
        val cachedInMemory = aiChartHistoryToday.value.firstOrNull { it.id == historyId }
        if (cachedInMemory != null) {
            _selectedChartHistoryId.value = cachedInMemory.id
            restoreChartFollowUps(cachedInMemory.followUpTurns)
            _aiChartAnalysis.value = AiAnalysisUiState.Success(
                data = cachedInMemory.report,
                fromCache = true,
                analyzedAtMillis = cachedInMemory.createdAtMillis
            )
            return
        }
        val coinId = currentCoinId.value
        if (coinId.isBlank()) return
        chartAiJob = viewModelScope.launch {
            val found = runCatching {
                aiHistoryRepository.getChartHistoryToday(coinId).firstOrNull { it.id == historyId }
            }.getOrNull() ?: return@launch
            _selectedChartHistoryId.value = found.id
            restoreChartFollowUps(found.followUpTurns)
            _aiChartAnalysis.value = AiAnalysisUiState.Success(
                data = found.report,
                fromCache = true,
                analyzedAtMillis = found.createdAtMillis
            )
        }
    }

    private fun buildChartAnalysisRequest(
        isBarChart: Boolean,
        followUpQuestion: String? = null,
        conversationHistory: String? = null,
        orderBookSummaryOverride: String? = null,
        confluenceSummaryOverride: String? = null,
        macroContextSummary: String? = null
    ): AiChartAnalysisRequest? {
        val detailSuccess = _detail.value as? DetailState.SuccessDetail ?: return null
        val chartSuccess = _chart.value as? DetailState.SuccessChart ?: return null
        val points = chartSuccess.chart.chartData
        if (points.isEmpty()) return null

        val coin = detailSuccess.coin
        val coinId = currentCoinId.value.ifBlank { coin.symbol.lowercase(Locale.US) }
        val contentLocale = defaultContentLocale()
        val displayCurrency = activeVsCurrency.value.ifBlank { currentVsCurrency() }.lowercase(Locale.US)
        val displayFxRate = effectiveDisplayFxRate(displayCurrency)
        val locale = localeForVsCurrency(displayCurrency, contentLocale)
        val formatUsdPrice: (Double) -> String = { usd -> (usd * displayFxRate).formatLivePrice(locale) }
        val formatUsdShort: (Double) -> String = { usd -> (usd * displayFxRate).formatShortMoney(locale) }
        val baseTimeframe = DaysOfChart.entries.firstOrNull { it.value == chartSuccess.days }?.text
            ?: "${chartSuccess.days}D"
        val timeframeLabel = if (_isRealTimeActive.value &&
            _realTimeConnectionStatus.value == RealTimeConnectionStatus.CONNECTED
        ) {
            if (isPortuguese) "$baseTimeframe • Ao Vivo" else "$baseTimeframe • Live"
        } else {
            baseTimeframe
        }
        val baseChartTypeLabel = if (isBarChart) {
            "Candlestick"
        } else {
            if (isPortuguese) "Linha" else "Line"
        }
        val (activeIndicatorLabels, activeIndicatorsSummary) = buildActiveIndicatorsContext(
            points = points,
            days = chartSuccess.days,
            isBarChart = isBarChart,
            fallbackLatestPrice = coin.rawPrice,
            locale = locale,
            fxRate = displayFxRate
        )
        val chartTypeLabel = if (activeIndicatorLabels.isEmpty()) {
            baseChartTypeLabel
        } else {
            "$baseChartTypeLabel (${activeIndicatorLabels.joinToString(", ")})"
        }

        val sampledPoints = sampleChartPoints(points, maxCount = MAX_AI_CHART_POINTS)
        val sampledSummary = sampledPoints.joinToString(separator = " | ") { pt ->
            val label = pt.date.ifBlank { pt.hourLabel }.ifBlank { "-" }
            "$label=${formatUsdPrice(pt.y)}"
        }

        val startPrice = points.first().y
        val endPrice = points.last().y
        val minPrice = points.minOf { it.y }
        val maxPrice = points.maxOf { it.y }
        val netChangePercent = if (startPrice > 0.0) {
            ((endPrice - startPrice) / startPrice) * 100.0
        } else {
            0.0
        }

        val rawMd = coin.rawMarketData
        val volume24h = rawMd?.volume24hUsd?.takeIf { it > 0.0 }?.let(formatUsdShort)
            ?: coin.marketDataList.firstOrNull { it.first == "Trading Volume 24h" }?.second ?: "-"
        val high24h = rawMd?.high24hUsd?.takeIf { it > 0.0 }?.let(formatUsdPrice)
            ?: coin.marketDataList.firstOrNull { it.first == "Highest Price 24h" }?.second ?: "-"
        val low24h = rawMd?.low24hUsd?.takeIf { it > 0.0 }?.let(formatUsdPrice)
            ?: coin.marketDataList.firstOrNull { it.first == "Lowest Price 24h" }?.second ?: "-"
        val change24h = coin.priceChangePercentageList.firstOrNull()?.priceChangeValue ?: "-"
        val allPeriodChanges = (coin.priceChangePercentageList + coin.extraPriceChangePercentageList)
            .map { it.priceChangeTime.uppercase(Locale.US) to it.priceChangeValue }

        val orderBookSummary = (orderBookState.value as? OrderBookUiState.Visible)?.snapshot?.let { ob ->
            val bestBid = ob.bids.firstOrNull()?.price?.let(formatUsdPrice) ?: "-"
            val bestAsk = ob.asks.firstOrNull()?.price?.let(formatUsdPrice) ?: "-"
            val spreadAbs = formatUsdPrice(ob.spreadAbsolute)
            "pair=${coin.symbol}-${displayCurrency.uppercase(Locale.US)}, spread=$spreadAbs (${ob.spreadPercentageFormatted}), bestBid=$bestBid, bestAsk=$bestAsk"
        }

        val positionSummary = portfolioInsight.value?.let { p ->
            "holding=${p.quantityFormatted} ${p.symbol}, avgBuy=${p.averageBuyPriceFormatted}, currentValue=${p.currentValueFormatted}, totalPnL=${p.totalPnLFormatted} (${p.totalPnLPercentageFormatted})"
        }

        val confluenceSummary = confluenceSummaryOverride ?: buildConfluenceSignalsSummary(
            coin = coin,
            points = points,
            locale = locale
        )

        val currentFormatted = if (coin.rawPrice > 0.0) formatUsdPrice(coin.rawPrice) else coin.price
        return AiChartAnalysisRequest(
            coinId = coinId,
            coinName = coin.name,
            coinSymbol = coin.symbol,
            currentPriceFormatted = currentFormatted,
            rawPrice = coin.rawPrice * displayFxRate,
            timeframeLabel = timeframeLabel,
            chartTypeLabel = chartTypeLabel,
            change24hFormatted = change24h,
            high24hFormatted = high24h,
            low24hFormatted = low24h,
            volume24hFormatted = volume24h,
            periodChanges = allPeriodChanges,
            chartPointsCount = points.size,
            periodStartPriceFormatted = formatUsdPrice(startPrice),
            periodEndPriceFormatted = formatUsdPrice(endPrice),
            periodMinPriceFormatted = formatUsdPrice(minPrice),
            periodMaxPriceFormatted = formatUsdPrice(maxPrice),
            periodChangePercentFormatted = netChangePercent.formatPercentage(contentLocale),
            sampledPointsSummary = sampledSummary,
            activeIndicatorLabels = activeIndicatorLabels,
            activeIndicatorsSummary = activeIndicatorsSummary,
            orderBookSummary = orderBookSummaryOverride ?: orderBookSummary,
            portfolioPositionSummary = positionSummary,
            confluenceSignalsSummary = confluenceSummary,
            macroContextSummary = macroContextSummary,
            languageTag = contentLocale.language,
            followUpQuestion = followUpQuestion,
            conversationHistory = conversationHistory
        )
    }

    private fun buildConfluenceSignalsSummary(
        coin: CoinDetailVO,
        points: List<DataPoint>,
        locale: Locale,
        whaleSnapshotOverride: WhaleAnalysisSnapshot? = null,
        orderBookWallsOverride: OrderBookWhaleWalls? = null
    ): String? {
        val normalizedSymbol = coin.symbol.uppercase(Locale.US)
        val syncedSnapshot = latestConfluenceSession
            ?.takeIf { it.first == normalizedSymbol }
            ?.second
        val displayCurrency = activeVsCurrency.value.ifBlank { currentVsCurrency() }.lowercase(Locale.US)
        val effectiveUsdToLocal = effectiveDisplayFxRate(displayCurrency)

        if (whaleSnapshotOverride != null || orderBookWallsOverride != null) {
            val exchangeFlow = whaleSnapshotOverride
                ?.let { WhaleFlowCalculator.computeSummary(it.allTransactions) }
                ?: ExchangeFlowSummary.EMPTY
            val freshResult = TradingConfluenceCalculator.calculate(
                TradingConfluenceInput(
                    horizon = _tradingHorizon.value,
                    chartPrices = points.map { it.y },
                    chartVolumes = points.map { it.volume },
                    isChartLoading = false,
                    orderBookWalls = orderBookWallsOverride,
                    isOrderBookLoading = false,
                    isOrderBookUnavailable = orderBookWallsOverride == null,
                    exchangeFlow = exchangeFlow,
                    hasLoadedWhaleData = whaleSnapshotOverride != null,
                    isWhaleLoading = false,
                    supportedNetworks = whaleSnapshotOverride?.supportedNetworks.orEmpty(),
                    coinMetadata = coin.toMarketCoinMetadata(coinId = currentCoinId.value),
                    chartHighs = points.map { it.high },
                    chartLows = points.map { it.low },
                    chartTimestamps = points.map { it.timestampMillis },
                    spotPrice = coin.rawPrice
                )
            )
            val chosenResult = if (
                syncedSnapshot != null &&
                !syncedSnapshot.currentResult.isLoadingInitial &&
                syncedSnapshot.currentResult.activePillarCount > freshResult.activePillarCount
            ) {
                syncedSnapshot.currentResult
            } else {
                freshResult
            }
            return ConfluenceAiContextBuilder.buildSummary(
                result = chosenResult,
                timelineEvents = syncedSnapshot?.timelineEvents.orEmpty(),
                isPortuguese = isPortuguese,
                priceLocale = locale,
                usdToLocalRate = effectiveUsdToLocal,
                vsCurrency = displayCurrency
            )
        }

        if (syncedSnapshot != null && !syncedSnapshot.currentResult.isLoadingInitial) {
            return ConfluenceAiContextBuilder.buildSummary(
                result = syncedSnapshot.currentResult,
                timelineEvents = syncedSnapshot.timelineEvents,
                isPortuguese = isPortuguese,
                priceLocale = locale,
                usdToLocalRate = effectiveUsdToLocal,
                vsCurrency = displayCurrency
            )
        }

        val existingOrderBookWalls = (orderBookState.value as? OrderBookUiState.Visible)
            ?.snapshot
            ?.let { snap ->
                WhaleOrderBookAnalyzer.analyze(
                    snapshot = snap,
                    spotPriceUsd = coin.rawPrice
                )
            }
        val fallbackResult = TradingConfluenceCalculator.calculate(
            TradingConfluenceInput(
                horizon = _tradingHorizon.value,
                chartPrices = points.map { it.y },
                chartVolumes = points.map { it.volume },
                isChartLoading = false,
                orderBookWalls = existingOrderBookWalls,
                isOrderBookLoading = false,
                isOrderBookUnavailable = existingOrderBookWalls == null,
                exchangeFlow = ExchangeFlowSummary.EMPTY,
                hasLoadedWhaleData = false,
                isWhaleLoading = false,
                supportedNetworks = emptyList(),
                coinMetadata = coin.toMarketCoinMetadata(coinId = currentCoinId.value),
                chartHighs = points.map { it.high },
                chartLows = points.map { it.low },
                chartTimestamps = points.map { it.timestampMillis },
                spotPrice = coin.rawPrice
            )
        )
        return ConfluenceAiContextBuilder.buildSummary(
            result = fallbackResult,
            isPortuguese = isPortuguese,
            priceLocale = locale,
            usdToLocalRate = effectiveUsdToLocal,
            vsCurrency = displayCurrency
        )
    }

    private fun effectiveDisplayFxRate(vsCurrency: String = activeVsCurrency.value.ifBlank { currentVsCurrency() }): Double {
        return if (vsCurrency.equals("brl", ignoreCase = true) && (_usdToBrlRate.value ?: 0.0) > 0.0) {
            _usdToBrlRate.value!!
        } else {
            1.0
        }
    }

    private fun buildActiveIndicatorsContext(
        points: List<DataPoint>,
        days: Int,
        isBarChart: Boolean,
        fallbackLatestPrice: Double,
        locale: Locale,
        fxRate: Double = 1.0
    ): Pair<List<String>, String?> {
        val activeOverlay = _activeChartIndicator.value
        val isVwapEnabled = _isVwapIndicatorEnabled.value
        val isKeltnerEnabled = _isKeltnerIndicatorEnabled.value
        val isFibonacciEnabled = _isFibonacciIndicatorEnabled.value
        val isVolumeEnabled = _isVolumeIndicatorEnabled.value
        val isRsiEnabled = _isRsiIndicatorEnabled.value
        if (activeOverlay == ChartOverlayIndicator.NONE &&
            !isVwapEnabled &&
            !isKeltnerEnabled &&
            !isFibonacciEnabled &&
            !isVolumeEnabled &&
            !isRsiEnabled
        ) {
            return emptyList<String>() to null
        }

        val pt = isPortuguese
        val config = _chartIndicatorConfig.value
        val targetCandleCount = DaysOfChart.resolveTargetCandleCount(days)
        val candleIntervalMs = DaysOfChart.resolveCandleIntervalMs(days)
        val candles = if (isBarChart) {
            points.toCandlePoints(
                targetCount = targetCandleCount,
                candleIntervalMs = candleIntervalMs
            )
        } else {
            emptyList()
        }
        val seriesPrices = if (isBarChart && candles.isNotEmpty()) {
            candles.map { it.close }
        } else {
            points.map { it.y }
        }
        val latestPrice = seriesPrices.lastOrNull() ?: fallbackLatestPrice

        val (volumes, isUpFlags) = if (isBarChart && candles.isNotEmpty()) {
            candles.map { it.volume } to candles.map { it.isUp }
        } else {
            val computedVolumes = ChartTechnicalIndicatorCalculator.normalizeVolumeSeries(
                volumes = points.map { it.volume },
                prices = points.map { it.y }
            )
            val flags = points.mapIndexed { idx, dp ->
                val prevY = points.getOrNull(idx - 1)?.y ?: dp.y
                dp.y >= prevY
            }
            computedVolumes to flags
        }

        val labels = mutableListOf<String>()
        val summaryLines = mutableListOf<String>()

        when (activeOverlay) {
            ChartOverlayIndicator.MA, ChartOverlayIndicator.EMA -> {
                val isEma = activeOverlay == ChartOverlayIndicator.EMA
                val prefix = if (isEma) "EMA" else "MA"
                val specs = if (isEma) {
                    config.emaLines.ifEmpty {
                        ChartIndicatorConfig.defaultEmaLines(config.emaShortPeriod, config.emaLongPeriod)
                    }
                } else {
                    config.maLines.ifEmpty {
                        ChartIndicatorConfig.defaultMaLines(config.maShortPeriod, config.maLongPeriod)
                    }
                }
                val periodsTag = specs.joinToString(",") { it.period.toString() }
                labels += "$prefix($periodsTag)"

                val computedLines = specs.mapNotNull { spec ->
                    val series = if (isEma) {
                        ChartTechnicalIndicatorCalculator.calculateEma(seriesPrices, spec.period)
                    } else {
                        ChartTechnicalIndicatorCalculator.calculateSma(seriesPrices, spec.period)
                    }
                    val validValues = series.filterNotNull().filter { it.isFinite() }
                    val lastVal = validValues.lastOrNull() ?: return@mapNotNull null
                    val prevVal = validValues.getOrNull(validValues.lastIndex - 1)
                    Triple(spec.period, lastVal, prevVal)
                }

                if (computedLines.isNotEmpty()) {
                    val valuesText = computedLines.joinToString(", ") { (period, lastVal, prevVal) ->
                        val diffPct = if (lastVal > 0.0) ((latestPrice - lastVal) / lastVal) * 100.0 else 0.0
                        val posText = if (latestPrice >= lastVal) {
                            if (pt) "preço +${String.format(Locale.US, "%.2f", diffPct)}% acima" else "price +${String.format(Locale.US, "%.2f", diffPct)}% above"
                        } else {
                            if (pt) "preço ${String.format(Locale.US, "%.2f", diffPct)}% abaixo" else "price ${String.format(Locale.US, "%.2f", diffPct)}% below"
                        }
                        val slopeText = when {
                            prevVal == null -> ""
                            lastVal > prevVal -> if (pt) ", inclinação ascendente" else ", rising slope"
                            lastVal < prevVal -> if (pt) ", inclinação descendente" else ", falling slope"
                            else -> ""
                        }
                        "$prefix($period)=${(lastVal * fxRate).formatLivePrice(locale)} ($posText$slopeText)"
                    }
                    val sortedByPeriod = computedLines.sortedBy { it.first }
                    val alignmentDiagnosis = if (sortedByPeriod.size >= 2) {
                        val isBullishAligned = sortedByPeriod.zipWithNext().all { (faster, slower) -> faster.second >= slower.second }
                        val isBearishAligned = sortedByPeriod.zipWithNext().all { (faster, slower) -> faster.second <= slower.second }
                        when {
                            isBullishAligned && latestPrice >= sortedByPeriod.first().second ->
                                if (pt) " | Diagnóstico: Alinhamento altista (médias curtas acima das longas e preço sustentado acima)"
                                else " | Diagnosis: Bullish alignment (faster averages above slower ones with price holding above)"
                            isBearishAligned && latestPrice <= sortedByPeriod.first().second ->
                                if (pt) " | Diagnóstico: Alinhamento baixista (médias curtas abaixo das longas e preço pressionado abaixo)"
                                else " | Diagnosis: Bearish alignment (faster averages below slower ones with price capped below)"
                            else ->
                                if (pt) " | Diagnóstico: Cruzamento/transição entre as médias"
                                else " | Diagnosis: Crossover/transition zone between averages"
                        }
                    } else {
                        ""
                    }
                    summaryLines += "- $prefix: $valuesText$alignmentDiagnosis"
                }
            }

            ChartOverlayIndicator.BOLL -> {
                val stdText = formatPlainInputDecimal(config.bollStdDevMultiplier)
                labels += "BOLL(${config.bollPeriod},$stdText)"
                val boll = ChartTechnicalIndicatorCalculator.calculateBollinger(
                    prices = seriesPrices,
                    period = config.bollPeriod,
                    stdDevMultiplier = config.bollStdDevMultiplier
                )
                val up = boll.upper.lastOrNull { it != null && it.isFinite() }
                val mb = boll.middle.lastOrNull { it != null && it.isFinite() }
                val dn = boll.lower.lastOrNull { it != null && it.isFinite() }
                if (up != null && mb != null && dn != null) {
                    val bandWidthPct = if (mb > 0.0) ((up - dn) / mb) * 100.0 else 0.0
                    val percentB = if (up > dn) ((latestPrice - dn) / (up - dn)) * 100.0 else 50.0
                    val positionDiagnosis = when {
                        latestPrice >= up ->
                            if (pt) "testando/rompendo a banda superior (UP)" else "testing/breaking upper band (UP)"
                        latestPrice <= dn ->
                            if (pt) "testando/rompendo a banda inferior (DN)" else "testing/breaking lower band (DN)"
                        latestPrice >= mb ->
                            if (pt) "acima da banda central MB (viés comprador)" else "above middle band MB (bullish bias)"
                        else ->
                            if (pt) "abaixo da banda central MB (viés vendedor)" else "below middle band MB (bearish bias)"
                    }
                    summaryLines += if (pt) {
                        "- Bandas de Bollinger (${config.bollPeriod}, ${stdText}σ): UP=${(up * fxRate).formatLivePrice(locale)}, MB(${config.bollPeriod})=${(mb * fxRate).formatLivePrice(locale)}, DN=${(dn * fxRate).formatLivePrice(locale)} | Largura=${String.format(Locale.US, "%.2f", bandWidthPct)}% | %B=${String.format(Locale.US, "%.1f", percentB)}% ($positionDiagnosis)"
                    } else {
                        "- Bollinger Bands (${config.bollPeriod}, ${stdText}σ): UP=${(up * fxRate).formatLivePrice(locale)}, MB(${config.bollPeriod})=${(mb * fxRate).formatLivePrice(locale)}, DN=${(dn * fxRate).formatLivePrice(locale)} | Bandwidth=${String.format(Locale.US, "%.2f", bandWidthPct)}% | %B=${String.format(Locale.US, "%.1f", percentB)}% ($positionDiagnosis)"
                    }
                }
            }

            ChartOverlayIndicator.NONE,
            ChartOverlayIndicator.VWAP,
            ChartOverlayIndicator.KELTNER,
            ChartOverlayIndicator.FIBONACCI,
            ChartOverlayIndicator.VOL,
            ChartOverlayIndicator.RSI,
            ChartOverlayIndicator.WALLS -> Unit
        }

        if (isVwapEnabled) {
            val stdText = formatPlainInputDecimal(config.vwapStdDevMultiplier)
            labels += if (config.vwapShowBands) {
                "VWAP(${config.vwapDays}d,±${stdText}σ)"
            } else {
                "VWAP(${config.vwapDays}d)"
            }

            val highs = if (isBarChart && candles.isNotEmpty()) candles.map { it.high } else null
            val lows = if (isBarChart && candles.isNotEmpty()) candles.map { it.low } else null
            val timestamps = if (isBarChart && candles.isNotEmpty()) {
                candles.map { it.endTimestampMillis.takeIf { ts -> ts > 0L } ?: it.startTimestampMillis }
            } else {
                points.map { it.timestampMillis }
            }
            val vwapResult = ChartTechnicalIndicatorCalculator.calculateVwapSeries(
                prices = seriesPrices,
                volumes = volumes,
                highs = highs,
                lows = lows,
                timestamps = timestamps,
                days = config.vwapDays,
                stdDevMultiplier = config.vwapStdDevMultiplier
            )
            val validVwap = vwapResult.vwap.filterNotNull().filter { it.isFinite() }
            val latestVwap = validVwap.lastOrNull()
            if (latestVwap != null) {
                val prevVwap = validVwap.getOrNull(validVwap.lastIndex - 1)
                val diffPct = if (latestVwap > 0.0) ((latestPrice - latestVwap) / latestVwap) * 100.0 else 0.0
                val positionText = if (latestPrice >= latestVwap) {
                    if (pt) "preço +${String.format(Locale.US, "%.2f", diffPct)}% acima (viés comprador)"
                    else "price +${String.format(Locale.US, "%.2f", diffPct)}% above (bullish bias)"
                } else {
                    if (pt) "preço ${String.format(Locale.US, "%.2f", diffPct)}% abaixo (viés vendedor)"
                    else "price ${String.format(Locale.US, "%.2f", diffPct)}% below (bearish bias)"
                }
                val slopeText = when {
                    prevVwap == null -> ""
                    latestVwap > prevVwap -> if (pt) ", inclinação ascendente" else ", rising slope"
                    latestVwap < prevVwap -> if (pt) ", inclinação descendente" else ", falling slope"
                    else -> ""
                }
                val bandsText = if (config.vwapShowBands) {
                    val upperBand = vwapResult.upper.lastOrNull { it != null && it.isFinite() }
                    val lowerBand = vwapResult.lower.lastOrNull { it != null && it.isFinite() }
                    if (upperBand != null && lowerBand != null) {
                        " | ±${stdText}σ: [${(lowerBand * fxRate).formatLivePrice(locale)} .. ${(upperBand * fxRate).formatLivePrice(locale)}]"
                    } else {
                        ""
                    }
                } else {
                    ""
                }
                summaryLines += "- VWAP(${config.vwapDays}d)=${(latestVwap * fxRate).formatLivePrice(locale)} ($positionText$slopeText)$bandsText"
            }
        }

        if (isKeltnerEnabled) {
            val multText = formatPlainInputDecimal(config.keltnerMultiplier)
            labels += "KC(${config.keltnerEmaPeriod},$multText)"
            val highs = if (isBarChart && candles.isNotEmpty()) candles.map { it.high } else null
            val lows = if (isBarChart && candles.isNotEmpty()) candles.map { it.low } else null
            val kcOverlay = ChartTechnicalIndicatorCalculator.calculateKeltner(
                prices = seriesPrices,
                config = config,
                highs = highs,
                lows = lows
            )
            val up = kcOverlay?.lines?.firstOrNull { it.role == IndicatorLineRole.KELTNER_UPPER }?.valueAtOrLatest(null)
            val mid = kcOverlay?.lines?.firstOrNull { it.role == IndicatorLineRole.KELTNER_MIDDLE }?.valueAtOrLatest(null)
            val dn = kcOverlay?.lines?.firstOrNull { it.role == IndicatorLineRole.KELTNER_LOWER }?.valueAtOrLatest(null)
            if (up != null && mid != null && dn != null) {
                val position = when {
                    latestPrice >= up -> if (pt) "acima da banda superior KC" else "above upper KC band"
                    latestPrice <= dn -> if (pt) "abaixo da banda inferior KC" else "below lower KC band"
                    latestPrice >= mid -> if (pt) "acima da linha central EMA" else "above middle EMA line"
                    else -> if (pt) "abaixo da linha central EMA" else "below middle EMA line"
                }
                summaryLines += if (pt) {
                    "- Bandas de Keltner (${config.keltnerEmaPeriod}, ATR ${config.keltnerAtrPeriod}, ${multText}x): UP=${(up * fxRate).formatLivePrice(locale)}, MID=${(mid * fxRate).formatLivePrice(locale)}, DN=${(dn * fxRate).formatLivePrice(locale)} ($position)"
                } else {
                    "- Keltner Channels (${config.keltnerEmaPeriod}, ATR ${config.keltnerAtrPeriod}, ${multText}x): UP=${(up * fxRate).formatLivePrice(locale)}, MID=${(mid * fxRate).formatLivePrice(locale)}, DN=${(dn * fxRate).formatLivePrice(locale)} ($position)"
                }
            }
        }

        if (isFibonacciEnabled) {
            labels += "FIB"
            val highs = if (isBarChart && candles.isNotEmpty()) candles.map { it.high } else null
            val lows = if (isBarChart && candles.isNotEmpty()) candles.map { it.low } else null
            val fibOverlay = ChartTechnicalIndicatorCalculator.calculateFibonacci(
                prices = seriesPrices,
                config = config,
                highs = highs,
                lows = lows
            )
            if (fibOverlay != null && fibOverlay.levels.isNotEmpty()) {
                val trendText = if (fibOverlay.isUptrend) {
                    if (pt) "tendência de alta" else "uptrend"
                } else {
                    if (pt) "tendência de baixa" else "downtrend"
                }
                val lvls = fibOverlay.levels
                    .filter { it.ratio in listOf(0.382, 0.5, 0.618) }
                    .joinToString(", ") { lvl ->
                        "${String.format(Locale.US, "%.1f", lvl.ratio * 100.0)}%=${(lvl.price * fxRate).formatLivePrice(locale)}"
                    }
                if (lvls.isNotEmpty()) {
                    summaryLines += if (pt) {
                        "- Retração de Fibonacci ($trendText): $lvls"
                    } else {
                        "- Fibonacci Retracement ($trendText): $lvls"
                    }
                }
            }
        }

        if (isVolumeEnabled) {
            val volSpecs = config.volMaLines.ifEmpty { ChartIndicatorConfig.defaultVolMaLines() }
            labels += "VOL(${volSpecs.joinToString(",") { it.period.toString() }})"

            val validVolumes = volumes.filter { it.isFinite() && it > 0.0 }
            if (validVolumes.isNotEmpty()) {
                val latestVol = validVolumes.last()
                val avgVol = validVolumes.average()
                val ratio = if (avgVol > 0.0) latestVol / avgVol else 1.0
                val recentWindow = isUpFlags.takeLast(6)
                val upBars = recentWindow.count { it }
                val downBars = recentWindow.size - upBars

                val maParts = volSpecs.mapNotNull { spec ->
                    val maVal = ChartTechnicalIndicatorCalculator.calculateSma(volumes, spec.period)
                        .lastOrNull { it != null && it.isFinite() } ?: return@mapNotNull null
                    "MA(${spec.period})=${formatCompactIndicatorVolume(maVal)}"
                }
                val maText = if (maParts.isNotEmpty()) " | ${maParts.joinToString(", ")}" else ""
                val pressureText = when {
                    upBars > downBars -> if (pt) "predomínio comprador recente ($upBars/${recentWindow.size} barras de alta)" else "recent buyer dominance ($upBars/${recentWindow.size} up bars)"
                    downBars > upBars -> if (pt) "predomínio vendedor recente ($downBars/${recentWindow.size} barras de baixa)" else "recent seller dominance ($downBars/${recentWindow.size} down bars)"
                    else -> if (pt) "equilíbrio entre barras compradoras e vendedoras" else "balanced buyer/seller bars"
                }
                summaryLines += if (pt) {
                    "- Volume (VOL): Atual=${formatCompactIndicatorVolume(latestVol)}, Média do período=${formatCompactIndicatorVolume(avgVol)} (${String.format(Locale.US, "%.2f", ratio)}x da média)$maText | Fluxo: $pressureText"
                } else {
                    "- Volume (VOL): Latest=${formatCompactIndicatorVolume(latestVol)}, Period Avg=${formatCompactIndicatorVolume(avgVol)} (${String.format(Locale.US, "%.2f", ratio)}x avg)$maText | Flow: $pressureText"
                }
            }
        }

        if (isRsiEnabled) {
            val rsiSpecs = config.rsiLines.ifEmpty { ChartIndicatorConfig.defaultRsiLines() }
            labels += "RSI(${rsiSpecs.joinToString(",") { it.period.toString() }})"

            val rsiParts = rsiSpecs.mapNotNull { spec ->
                val series = ChartTechnicalIndicatorCalculator.calculateRsiSeries(seriesPrices, spec.period)
                    .filterNotNull()
                    .filter { it.isFinite() }
                val latestRsi = series.lastOrNull() ?: return@mapNotNull null
                val prevRsi = series.getOrNull(series.lastIndex - 1)
                val minRsi = series.minOrNull() ?: latestRsi
                val maxRsi = series.maxOrNull() ?: latestRsi
                val zoneText = when {
                    latestRsi >= 70.0 -> if (pt) "sobrecomprado (>=70)" else "overbought (>=70)"
                    latestRsi <= 30.0 -> if (pt) "sobrevendido (<=30)" else "oversold (<=30)"
                    latestRsi >= 55.0 -> if (pt) "força compradora (50-70)" else "bullish momentum (50-70)"
                    latestRsi <= 45.0 -> if (pt) "pressão vendedora (30-50)" else "bearish momentum (30-50)"
                    else -> if (pt) "neutro (~50)" else "neutral (~50)"
                }
                val slopeText = when {
                    prevRsi == null -> ""
                    latestRsi > prevRsi -> if (pt) ", subindo" else ", rising"
                    latestRsi < prevRsi -> if (pt) ", caindo" else ", falling"
                    else -> ""
                }
                val rangeLabel = if (pt) "faixa" else "range"
                "RSI(${spec.period})=${String.format(Locale.US, "%.1f", latestRsi)} ($zoneText$slopeText, $rangeLabel ${String.format(Locale.US, "%.1f", minRsi)}-${String.format(Locale.US, "%.1f", maxRsi)})"
            }

            if (rsiParts.isNotEmpty()) {
                summaryLines += "- RSI (réguas 70/50/30): ${rsiParts.joinToString(" | ")}"
            }
        }

        val combinedSummary = summaryLines.takeIf { it.isNotEmpty() }?.joinToString(separator = "\n")
        return labels to combinedSummary
    }

    private fun formatCompactIndicatorVolume(value: Double): String {
        val absVal = kotlin.math.abs(value)
        return when {
            absVal >= 1_000_000_000.0 -> String.format(Locale.US, "%.2fB", value / 1_000_000_000.0)
            absVal >= 1_000_000.0 -> String.format(Locale.US, "%.2fM", value / 1_000_000.0)
            absVal >= 1_000.0 -> String.format(Locale.US, "%.2fK", value / 1_000.0)
            absVal >= 1.0 -> String.format(Locale.US, "%.2f", value)
            else -> String.format(Locale.US, "%.4f", value)
        }
    }

    private fun extractIndicatorSignature(chartTypeLabel: String): String {
        val openIdx = chartTypeLabel.indexOf('(')
        val closeIdx = chartTypeLabel.lastIndexOf(')')
        if (openIdx < 0 || closeIdx <= openIdx) return ""
        return chartTypeLabel.substring(openIdx + 1, closeIdx).trim().uppercase(Locale.US)
    }

    private fun analyzeChartWithAi(isBarChart: Boolean, forceRefresh: Boolean = false) {
        lastChartIsBar = isBarChart
        val request = buildChartAnalysisRequest(isBarChart = isBarChart)
        if (request == null) {
            _aiChartAnalysis.value = AiAnalysisUiState.Error(
                if (isPortuguese) {
                    "Aguarde o carregamento do gráfico antes de iniciar a análise."
                } else {
                    "Wait for the chart data to load before starting analysis."
                }
            )
            return
        }

        chartAiJob?.cancel()
        chartFollowUpJob?.cancel()
        _aiChartFollowUps.value = emptyList()
        lastDayTradeTurnRequest = null
        lastMacroTurnQuestion = null
        _dayTradeSetupState.update { it.copy(isVisible = false) }
        _macroEnrichmentState.value = ChartMacroEnrichmentUiState()
        chartAiJob = viewModelScope.launch {
            runCatching { aiHistoryRepository.purgeExpiredChartHistory() }

            if (!forceRefresh) {
                val todayHistory = runCatching {
                    aiHistoryRepository.getChartHistoryToday(request.coinId)
                }.getOrDefault(emptyList())
                val requestIndicatorSig = extractIndicatorSignature(request.chartTypeLabel)
                val matchingTimeframe = todayHistory.firstOrNull { entry ->
                    entry.timeframeLabel.equals(request.timeframeLabel, ignoreCase = true) &&
                        extractIndicatorSignature(entry.chartTypeLabel) == requestIndicatorSig
                }
                if (matchingTimeframe != null) {
                    _selectedChartHistoryId.value = matchingTimeframe.id
                    restoreChartFollowUps(matchingTimeframe.followUpTurns)
                    _aiChartAnalysis.value = AiAnalysisUiState.Success(
                        data = matchingTimeframe.report,
                        fromCache = true,
                        analyzedAtMillis = matchingTimeframe.createdAtMillis
                    )
                    return@launch
                }
            }

            _selectedChartHistoryId.value = null
            _aiChartAnalysis.value = AiAnalysisUiState.Loading
            analyticsTracker.track(
                AnalyticsEvent.AiAnalysisStarted(
                    source = AnalyticsEvent.AiAnalysisStarted.SOURCE_CHART,
                    coinId = request.coinId
                )
            )
            try {
                var finalReport: AiChartAnalysisReport? = null
                aiAnalyzer.analyzeChartStream(request).collect { event ->
                    when (event) {
                        is AiAnalysisStreamEvent.Partial -> {
                            _aiChartAnalysis.value = AiAnalysisUiState.Streaming(event.partialData)
                        }
                        is AiAnalysisStreamEvent.Completed -> {
                            finalReport = event.data
                        }
                    }
                }
                val report = finalReport ?: throw IllegalStateException(
                    if (isPortuguese) {
                        "Não foi possível gerar a análise do gráfico."
                    } else {
                        "Unable to generate chart analysis."
                    }
                )
                val nowMillis = System.currentTimeMillis()
                val savedEntry = runCatching {
                    aiHistoryRepository.saveChartAnalysis(
                        coinId = request.coinId,
                        coinSymbol = request.coinSymbol,
                        timeframeLabel = request.timeframeLabel,
                        chartTypeLabel = request.chartTypeLabel,
                        priceFormatted = request.currentPriceFormatted,
                        report = report,
                        createdAtMillis = nowMillis
                    )
                }.getOrNull()
                _selectedChartHistoryId.value = savedEntry?.id
                _aiChartAnalysis.value = AiAnalysisUiState.Success(
                    data = report,
                    fromCache = false,
                    analyzedAtMillis = savedEntry?.createdAtMillis ?: nowMillis
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _aiChartAnalysis.value = AiAnalysisUiState.Error(
                    e.localizedMessage?.takeIf { it.isNotBlank() }
                        ?: if (isPortuguese) {
                            "Não foi possível gerar a análise do gráfico."
                        } else {
                            "Unable to generate chart analysis."
                        }
                )
            }
        }
    }

    private fun enrichChartAnalysisWithMacro() {
        if (_macroEnrichmentState.value.isBusy) return
        if (_aiChartFollowUps.value.any { it.isStreaming }) return
        val currentSuccess = _aiChartAnalysis.value as? AiAnalysisUiState.Success ?: return
        val baseReport = currentSuccess.data
        if (baseReport.isMacroEnriched) return
        val detailSuccess = _detail.value as? DetailState.SuccessDetail ?: return
        val coin = detailSuccess.coin
        val coinId = currentCoinId.value.ifBlank { coin.symbol.lowercase(Locale.US) }
        val targetHistoryId = _selectedChartHistoryId.value
        val conversationHistory = buildChartConversationHistory(baseReport)

        val macroQuestion = if (isPortuguese) {
            "Adicionar análise detalhada com fluxo de baleias, livro de ordens, sentimento e notícias para uma visão macro."
        } else {
            "Add a deeper analysis combining whale flows, order book depth, community sentiment, and recent news for a unified macro view."
        }
        val turnId = "chart_macro_turn_${++nextFollowUpTurnSeq}"
        val pendingTurn = AiFollowUpTurn(
            id = turnId,
            question = macroQuestion,
            isStreaming = true
        )
        lastMacroTurnQuestion = macroQuestion
        analyticsTracker.track(
            AnalyticsEvent.AiAnalysisStarted(
                source = AnalyticsEvent.AiAnalysisStarted.SOURCE_MACRO,
                coinId = coinId
            )
        )
        _dayTradeSetupState.update { it.copy(isVisible = false) }
        _aiChartFollowUps.update { current ->
            val last = current.lastOrNull()
            if (last != null && last.errorMessage != null && last.question == macroQuestion) {
                current.dropLast(1) + pendingTurn
            } else {
                current + pendingTurn
            }
        }

        chartFollowUpJob?.cancel()
        chartFollowUpJob = viewModelScope.launch {
            _macroEnrichmentState.value = ChartMacroEnrichmentUiState(
                phase = ChartMacroEnrichmentPhase.FETCHING_DATA,
                isPromptDismissed = false,
                errorMessage = null
            )
            try {
                val platforms = coin.platforms.map {
                    CoinPlatformContract(networkName = it.network, contractAddress = it.contractAddress)
                }
                val macroData = supervisorScope {
                    val whaleDeferred = async {
                        withTimeoutOrNull(MACRO_ONCHAIN_TIMEOUT_MS) {
                            val customWallets = runCatching {
                                whaleWatchlistRepository.getCustomWallets(coinId)
                            }.getOrDefault(emptyList())
                            whaleActivityRepository.fetchWhaleSnapshot(
                                coinId = coinId,
                                coinSymbol = coin.symbol,
                                spotPriceUsd = coin.rawPrice,
                                platforms = platforms,
                                customWatchlist = customWallets,
                                forceRefresh = false
                            ).getOrNull()
                        }
                    }
                    val orderBookDeferred = async<OrderBookSnapshotVO?> {
                        val existingSnapshot = (orderBookState.value as? OrderBookUiState.Visible)?.snapshot
                        if (existingSnapshot != null) {
                            existingSnapshot
                        } else {
                            withTimeoutOrNull(MACRO_ORDERBOOK_TIMEOUT_MS) {
                                val available = runCatching {
                                    orderBookService.isPairAvailable(coin.symbol)
                                }.getOrDefault(false)
                                if (!available) {
                                    null
                                } else {
                                    orderBookService.observeOrderBook(
                                        coinSymbol = coin.symbol,
                                        multiplier = MutableStateFlow(OrderBookMultiplier.X100)
                                    )
                                        .catch { }
                                        .filterIsInstance<OrderBookStreamEvent.Snapshot>()
                                        .firstOrNull()
                                        ?.data
                                }
                            }
                        }
                    }
                    val newsDeferred = async {
                        withTimeoutOrNull(6_000L) {
                            runCatching {
                                resolveRecentNewsSummary(
                                    coinName = coin.name,
                                    coinSymbol = coin.symbol
                                )
                            }.getOrDefault(emptyList())
                        }.orEmpty()
                    }
                    Triple(
                        whaleDeferred.await(),
                        orderBookDeferred.await(),
                        newsDeferred.await()
                    )
                }
                val (whaleSnapshot, orderBookSnapshot, recentNewsHeadlines) = macroData

                val orderBookWalls = orderBookSnapshot?.let { snap ->
                    WhaleOrderBookAnalyzer.analyze(
                        snapshot = snap,
                        spotPriceUsd = coin.rawPrice
                    )
                }

                val macroContextSummary = ChartMacroContextBuilder.buildMacroContextSummary(
                    previousReport = baseReport,
                    coin = coin,
                    whaleSnapshot = whaleSnapshot,
                    orderBookWalls = orderBookWalls,
                    recentNewsHeadlines = recentNewsHeadlines,
                    isPortuguese = isPortuguese
                )
                val enrichedOrderBookSummary = ChartMacroContextBuilder.buildEnrichedOrderBookSummary(
                    snapshot = orderBookSnapshot,
                    walls = orderBookWalls
                )
                val chartPoints = (_chart.value as? DetailState.SuccessChart)?.chart?.chartData.orEmpty()
                val macroConfluenceSummary = buildConfluenceSignalsSummary(
                    coin = coin,
                    points = chartPoints,
                    locale = localeForVsCurrency(activeVsCurrency.value.ifBlank { currentVsCurrency() }, defaultContentLocale()),
                    whaleSnapshotOverride = whaleSnapshot,
                    orderBookWallsOverride = orderBookWalls
                )
                val enrichedRequest = buildChartAnalysisRequest(
                    isBarChart = lastChartIsBar,
                    followUpQuestion = macroQuestion,
                    conversationHistory = conversationHistory,
                    orderBookSummaryOverride = enrichedOrderBookSummary,
                    confluenceSummaryOverride = macroConfluenceSummary,
                    macroContextSummary = macroContextSummary
                ) ?: throw IllegalStateException(
                    if (isPortuguese) {
                        "Não foi possível preparar os dados para a análise macro."
                    } else {
                        "Unable to prepare data for macro analysis."
                    }
                )

                _macroEnrichmentState.value = ChartMacroEnrichmentUiState(
                    phase = ChartMacroEnrichmentPhase.GENERATING,
                    isPromptDismissed = false,
                    errorMessage = null
                )

                var finalAnswer: AiFollowUpAnswer? = null
                aiAnalyzer.askChartFollowUpStream(enrichedRequest).collect { event ->
                    when (event) {
                        is AiAnalysisStreamEvent.Partial -> {
                            updateChartFollowUpTurn(turnId) { turn ->
                                turn.copy(
                                    answerMarkdown = event.partialData.markdown,
                                    suggestedQuestions = event.partialData.suggestedQuestions,
                                    isStreaming = true,
                                    errorMessage = null
                                )
                            }
                        }
                        is AiAnalysisStreamEvent.Completed -> {
                            finalAnswer = event.data
                        }
                    }
                }
                val completedAnswer = finalAnswer ?: throw IllegalStateException(
                    if (isPortuguese) {
                        "Não foi possível gerar a visão macro unificada."
                    } else {
                        "Unable to generate the unified macro view."
                    }
                )

                updateChartFollowUpTurn(turnId) { turn ->
                    turn.copy(
                        answerMarkdown = completedAnswer.markdown,
                        suggestedQuestions = completedAnswer.suggestedQuestions,
                        isStreaming = false,
                        errorMessage = null
                    )
                }

                val updatedReport = baseReport.copy(isMacroEnriched = true)
                _aiChartAnalysis.value = currentSuccess.copy(data = updatedReport)

                if (targetHistoryId != null) {
                    runCatching {
                        aiHistoryRepository.updateChartReport(
                            historyId = targetHistoryId,
                            report = updatedReport,
                            followUpTurns = _aiChartFollowUps.value
                        )
                    }
                }
                _macroEnrichmentState.value = ChartMacroEnrichmentUiState(
                    phase = ChartMacroEnrichmentPhase.IDLE,
                    isPromptDismissed = true,
                    errorMessage = null
                )
            } catch (e: CancellationException) {
                _macroEnrichmentState.value = ChartMacroEnrichmentUiState(
                    phase = ChartMacroEnrichmentPhase.IDLE,
                    isPromptDismissed = false,
                    errorMessage = null
                )
                throw e
            } catch (e: Exception) {
                val message = e.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: if (isPortuguese) {
                        "Não foi possível gerar a visão macro agora. Tente novamente."
                    } else {
                        "Unable to generate the macro view right now. Please try again."
                    }
                updateChartFollowUpTurn(turnId) { turn ->
                    turn.copy(
                        isStreaming = false,
                        errorMessage = message
                    )
                }
                _macroEnrichmentState.value = ChartMacroEnrichmentUiState(
                    phase = ChartMacroEnrichmentPhase.IDLE,
                    isPromptDismissed = false,
                    errorMessage = null
                )
            }
        }
    }

    private fun buildChartConversationHistory(baseReport: AiChartAnalysisReport): String {
        val previousCompleted = _aiChartFollowUps.value
            .filter { !it.isStreaming && it.errorMessage == null && it.answerMarkdown.isNotBlank() }
        return buildString {
            appendLine("[Initial analysis]")
            appendLine(baseReport.headline)
            appendLine(baseReport.markdown.take(MAX_HISTORY_REPORT_CHARS))
            previousCompleted.takeLast(MAX_HISTORY_TURNS).forEach { turn ->
                appendLine()
                appendLine("User: ${turn.question}")
                appendLine("Assistant: ${turn.answerMarkdown.take(MAX_HISTORY_TURN_CHARS)}")
            }
        }.trim()
    }

    private fun askChartFollowUp(rawQuestion: String) {
        val question = rawQuestion.trim()
        if (question.isEmpty()) return
        if (_aiChartFollowUps.value.any { it.isStreaming }) return

        if (lastMacroTurnQuestion != null && lastMacroTurnQuestion == question) {
            enrichChartAnalysisWithMacro()
            return
        }

        val retryDayTrade = lastDayTradeTurnRequest
        if (retryDayTrade != null && retryDayTrade.first == question) {
            executeDayTradeStream(question, retryDayTrade.second)
            return
        }

        val baseReport = (_aiChartAnalysis.value as? AiAnalysisUiState.Success)?.data ?: return
        val conversationHistory = buildChartConversationHistory(baseReport)

        val request = buildChartAnalysisRequest(
            isBarChart = lastChartIsBar,
            followUpQuestion = question,
            conversationHistory = conversationHistory
        ) ?: return

        val turnId = "chart_turn_${++nextFollowUpTurnSeq}"
        val pendingTurn = AiFollowUpTurn(
            id = turnId,
            question = question,
            isStreaming = true
        )
        analyticsTracker.track(
            AnalyticsEvent.AiFollowUpSent(source = AnalyticsEvent.AiFollowUpSent.SOURCE_CHART)
        )
        _aiChartFollowUps.update { current ->
            val last = current.lastOrNull()
            if (last != null && last.errorMessage != null && last.question == question) {
                current.dropLast(1) + pendingTurn
            } else {
                current + pendingTurn
            }
        }

        val targetHistoryId = _selectedChartHistoryId.value
        chartFollowUpJob?.cancel()
        chartFollowUpJob = viewModelScope.launch {
            try {
                var finalAnswer: AiFollowUpAnswer? = null
                aiAnalyzer.askChartFollowUpStream(request).collect { event ->
                    when (event) {
                        is AiAnalysisStreamEvent.Partial -> {
                            updateChartFollowUpTurn(turnId) { turn ->
                                turn.copy(
                                    answerMarkdown = event.partialData.markdown,
                                    suggestedQuestions = event.partialData.suggestedQuestions,
                                    isStreaming = true,
                                    errorMessage = null
                                )
                            }
                        }
                        is AiAnalysisStreamEvent.Completed -> {
                            finalAnswer = event.data
                        }
                    }
                }
                val answer = finalAnswer ?: throw IllegalStateException(
                    if (isPortuguese) {
                        "Não foi possível responder sua pergunta agora."
                    } else {
                        "Unable to answer your question right now."
                    }
                )
                updateChartFollowUpTurn(turnId) { turn ->
                    turn.copy(
                        answerMarkdown = answer.markdown,
                        suggestedQuestions = answer.suggestedQuestions,
                        isStreaming = false,
                        errorMessage = null
                    )
                }
                persistChartFollowUpsIfBound(targetHistoryId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val message = e.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: if (isPortuguese) {
                        "Não foi possível responder sua pergunta agora."
                    } else {
                        "Unable to answer your question right now."
                    }
                updateChartFollowUpTurn(turnId) { turn ->
                    turn.copy(
                        isStreaming = false,
                        errorMessage = message
                    )
                }
            }
        }
    }

    private fun openDayTradeSetup() {
        if (_aiChartFollowUps.value.any { it.isStreaming }) return
        if (_aiChartAnalysis.value !is AiAnalysisUiState.Success) return
        _dayTradeSetupState.update { current ->
            recomputeDayTradeSetupState(
                current.copy(
                    isVisible = true,
                    riskInput = current.riskInput.ifBlank {
                        if (current.isPercentRiskMode) DEFAULT_DAY_TRADE_RISK_PERCENT else ""
                    }
                )
            )
        }
    }

    private fun dismissDayTradeSetup() {
        _dayTradeSetupState.update { it.copy(isVisible = false) }
    }

    private fun updateDayTradeCapital(input: String) {
        _dayTradeSetupState.update { current ->
            recomputeDayTradeSetupState(current.copy(capitalInput = input))
        }
    }

    private fun updateDayTradeRisk(input: String) {
        _dayTradeSetupState.update { current ->
            recomputeDayTradeSetupState(current.copy(riskInput = input))
        }
    }

    private fun selectDayTradeRiskMode(isPercent: Boolean) {
        _dayTradeSetupState.update { current ->
            if (current.isPercentRiskMode == isPercent) return@update current
            val capital = current.capitalInput.replace(',', '.').toDoubleOrNull()
            val oldRisk = current.riskInput.replace(',', '.').toDoubleOrNull()
            val convertedInput = when {
                isPercent && capital != null && capital > 0.0 && oldRisk != null && oldRisk > 0.0 && oldRisk <= capital -> {
                    formatPlainInputDecimal((oldRisk / capital) * 100.0)
                }
                !isPercent && capital != null && capital > 0.0 && oldRisk != null && oldRisk > 0.0 && oldRisk <= 100.0 -> {
                    formatPlainInputDecimal(capital * (oldRisk / 100.0))
                }
                isPercent -> DEFAULT_DAY_TRADE_RISK_PERCENT
                else -> ""
            }
            recomputeDayTradeSetupState(
                current.copy(
                    isPercentRiskMode = isPercent,
                    riskInput = convertedInput
                )
            )
        }
    }

    private fun selectDayTradeDirection(isLong: Boolean) {
        _dayTradeSetupState.update { current ->
            recomputeDayTradeSetupState(current.copy(isLongDirection = isLong))
        }
    }

    private fun submitDayTradeAnalysis() {
        if (_aiChartFollowUps.value.any { it.isStreaming }) return
        val evaluated = recomputeDayTradeSetupState(_dayTradeSetupState.value)
        _dayTradeSetupState.value = evaluated
        if (!evaluated.canSubmit) return

        val baseReport = (_aiChartAnalysis.value as? AiAnalysisUiState.Success)?.data ?: return
        val capital = evaluated.capitalInput.replace(',', '.').toDoubleOrNull() ?: return
        val riskValue = evaluated.riskInput.replace(',', '.').toDoubleOrNull() ?: return
        val maxRiskAmount = if (evaluated.isPercentRiskMode) {
            capital * (riskValue / 100.0)
        } else {
            riskValue
        }
        val riskPercent = if (evaluated.isPercentRiskMode) {
            riskValue
        } else {
            (riskValue / capital) * 100.0
        }

        val contentLocale = defaultContentLocale()
        val vsCurrency = currentVsCurrency()
        val moneyLocale = localeForVsCurrency(vsCurrency, contentLocale)
        val pt = isPortuguese
        val capitalFormatted = capital.formatMoney(moneyLocale)
        val maxRiskFormatted = maxRiskAmount.formatMoney(moneyLocale)
        val maxRiskPercentFormatted = formatPercentDisplay(riskPercent, contentLocale)
        val currencyCode = vsCurrency.uppercase(Locale.US)
        val tradeDirection = if (evaluated.isLongDirection) {
            if (pt) "Compra (Long)" else "Buy (Long)"
        } else {
            if (pt) "Venda (Short)" else "Sell (Short)"
        }
        val turnQuestion = if (pt) {
            "Day Trade ($tradeDirection) • Capital $capitalFormatted • Risco máx. $maxRiskFormatted ($maxRiskPercentFormatted)"
        } else {
            "Day Trade ($tradeDirection) • Capital $capitalFormatted • Max risk $maxRiskFormatted ($maxRiskPercentFormatted)"
        }

        val chartRequest = buildChartAnalysisRequest(
            isBarChart = lastChartIsBar,
            followUpQuestion = turnQuestion,
            conversationHistory = buildChartConversationHistory(baseReport)
        ) ?: return

        _dayTradeSetupState.update { it.copy(isVisible = false) }

        val request = AiDayTradeAnalysisRequest(
            chartRequest = chartRequest,
            capitalAmount = capital,
            capitalFormatted = capitalFormatted,
            maxRiskAmount = maxRiskAmount,
            maxRiskFormatted = maxRiskFormatted,
            maxRiskPercentFormatted = maxRiskPercentFormatted,
            currencyCode = currencyCode,
            tradeDirection = tradeDirection
        )
        executeDayTradeStream(turnQuestion = turnQuestion, baseRequest = request)
    }

    private fun executeDayTradeStream(
        turnQuestion: String,
        baseRequest: AiDayTradeAnalysisRequest
    ) {
        val turnId = "chart_turn_${++nextFollowUpTurnSeq}"
        val pendingTurn = AiFollowUpTurn(
            id = turnId,
            question = turnQuestion,
            isStreaming = true
        )
        _aiChartFollowUps.update { current ->
            val last = current.lastOrNull()
            if (last != null && last.errorMessage != null && last.question == turnQuestion) {
                current.dropLast(1) + pendingTurn
            } else {
                current + pendingTurn
            }
        }

        val targetHistoryId = _selectedChartHistoryId.value
        lastDayTradeTurnRequest = turnQuestion to baseRequest
        chartFollowUpJob?.cancel()
        chartFollowUpJob = viewModelScope.launch {
            try {
                val recentNewsSummary = resolveRecentNewsSummary(baseRequest.chartRequest)
                val enrichedRequest = baseRequest.copy(recentNewsSummary = recentNewsSummary)
                lastDayTradeTurnRequest = turnQuestion to enrichedRequest

                var finalAnswer: AiFollowUpAnswer? = null
                aiAnalyzer.analyzeDayTradeStream(enrichedRequest).collect { event ->
                    when (event) {
                        is AiAnalysisStreamEvent.Partial -> {
                            updateChartFollowUpTurn(turnId) { turn ->
                                turn.copy(
                                    answerMarkdown = event.partialData.markdown,
                                    suggestedQuestions = event.partialData.suggestedQuestions,
                                    dayTradeVerdict = event.partialData.dayTradeVerdict,
                                    groundingSources = event.partialData.groundingSources,
                                    searchQueries = event.partialData.searchQueries,
                                    isStreaming = true,
                                    errorMessage = null
                                )
                            }
                        }
                        is AiAnalysisStreamEvent.Completed -> {
                            finalAnswer = event.data
                        }
                    }
                }
                val answer = finalAnswer ?: throw IllegalStateException(
                    if (isPortuguese) {
                        "Não foi possível gerar o plano de Day Trade agora."
                    } else {
                        "Unable to generate the Day Trade plan right now."
                    }
                )
                updateChartFollowUpTurn(turnId) { turn ->
                    turn.copy(
                        answerMarkdown = answer.markdown,
                        suggestedQuestions = answer.suggestedQuestions,
                        dayTradeVerdict = answer.dayTradeVerdict,
                        groundingSources = answer.groundingSources,
                        searchQueries = answer.searchQueries,
                        isStreaming = false,
                        errorMessage = null
                    )
                }
                persistChartFollowUpsIfBound(targetHistoryId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val message = e.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: if (isPortuguese) {
                        "Não foi possível gerar o plano de Day Trade agora."
                    } else {
                        "Unable to generate the Day Trade plan right now."
                    }
                updateChartFollowUpTurn(turnId) { turn ->
                    turn.copy(
                        isStreaming = false,
                        errorMessage = message
                    )
                }
            }
        }
    }

    private fun restoreChartFollowUps(turns: List<AiFollowUpTurn>) {
        val maxExistingSeq = turns.maxOfOrNull { turn ->
            turn.id.substringAfterLast('_').toIntOrNull() ?: 0
        } ?: 0
        nextFollowUpTurnSeq = maxOf(nextFollowUpTurnSeq, maxExistingSeq, turns.size)
        _aiChartFollowUps.value = turns
    }

    private suspend fun persistChartFollowUpsIfBound(historyId: Long?) {
        if (historyId == null || _selectedChartHistoryId.value != historyId) return
        val completedTurns = _aiChartFollowUps.value
            .filter { !it.isStreaming && it.errorMessage == null && it.answerMarkdown.isNotBlank() }
        runCatching {
            aiHistoryRepository.updateChartFollowUps(historyId, completedTurns)
        }
    }

    private suspend fun resolveRecentNewsSummary(chartRequest: AiChartAnalysisRequest): List<String> =
        resolveRecentNewsSummary(
            coinName = chartRequest.coinName,
            coinSymbol = chartRequest.coinSymbol
        )

    private suspend fun resolveRecentNewsSummary(
        coinName: String,
        coinSymbol: String
    ): List<String> {
        var articles = (_news.value as? DetailState.SuccessNews)?.articles.orEmpty()
        if (articles.isEmpty()) {
            val query = coinName
                .ifBlank { currentCoinName }
                .ifBlank { coinSymbol }
            if (query.isNotBlank()) {
                val fetched = runCatching { feedsUseCase.getFeeds(query).getOrNull() }.getOrNull().orEmpty()
                if (fetched.isNotEmpty()) {
                    articles = fetched
                    _news.value = DetailState.SuccessNews(fetched)
                }
            }
        }
        return articles.take(MAX_DAY_TRADE_NEWS).mapNotNull { article ->
            val title = article.title.trim()
            if (title.isEmpty()) return@mapNotNull null
            val date = article.publishedAt.trim().take(16)
            val desc = article.description.trim().replace("\n", " ").take(140)
            buildString {
                if (date.isNotEmpty()) append("[$date] ")
                append(title)
                if (desc.isNotEmpty()) append(" — $desc")
            }
        }
    }

    private fun defaultDayTradeSetupState(): DayTradeSetupUiState = recomputeDayTradeSetupState(
        DayTradeSetupUiState(
            isVisible = false,
            capitalInput = "",
            isPercentRiskMode = true,
            riskInput = DEFAULT_DAY_TRADE_RISK_PERCENT,
            isLongDirection = true,
            currencyCode = currentVsCurrency().uppercase(Locale.US)
        )
    )

    private fun recomputeDayTradeSetupState(state: DayTradeSetupUiState): DayTradeSetupUiState {
        val contentLocale = defaultContentLocale()
        val vsCurrency = currentVsCurrency()
        val locale = localeForVsCurrency(vsCurrency, contentLocale)
        val pt = isPortuguese
        val currencyCode = vsCurrency.uppercase(Locale.US)
        val capital = state.capitalInput.replace(',', '.').toDoubleOrNull()
        val riskValue = state.riskInput.replace(',', '.').toDoubleOrNull()

        if (state.capitalInput.isBlank()) {
            return state.copy(
                currencyCode = currencyCode,
                estimatedLossText = null,
                validationError = null,
                canSubmit = false
            )
        }
        if (capital == null || !capital.isFinite() || capital <= 0.0) {
            return state.copy(
                currencyCode = currencyCode,
                estimatedLossText = null,
                validationError = if (pt) {
                    "Informe um capital maior que zero."
                } else {
                    "Enter a capital amount greater than zero."
                },
                canSubmit = false
            )
        }
        if (state.riskInput.isBlank()) {
            return state.copy(
                currencyCode = currencyCode,
                estimatedLossText = null,
                validationError = null,
                canSubmit = false
            )
        }
        if (riskValue == null || !riskValue.isFinite() || riskValue <= 0.0) {
            return state.copy(
                currencyCode = currencyCode,
                estimatedLossText = null,
                validationError = if (pt) {
                    "Informe um limite de risco maior que zero."
                } else {
                    "Enter a max risk limit greater than zero."
                },
                canSubmit = false
            )
        }

        if (state.isPercentRiskMode) {
            if (riskValue > 100.0) {
                return state.copy(
                    currencyCode = currencyCode,
                    estimatedLossText = null,
                    validationError = if (pt) {
                        "O risco percentual deve ser de até 100%."
                    } else {
                        "Percentage risk must be 100% or less."
                    },
                    canSubmit = false
                )
            }
            val maxRiskAmount = capital * (riskValue / 100.0)
            val lossFormatted = maxRiskAmount.formatMoney(locale)
            val pctFormatted = formatPercentDisplay(riskValue, contentLocale)
            val preview = if (pt) {
                "Perda máxima permitida: $lossFormatted ($pctFormatted)"
            } else {
                "Max allowed loss: $lossFormatted ($pctFormatted)"
            }
            return state.copy(
                currencyCode = currencyCode,
                estimatedLossText = preview,
                validationError = null,
                canSubmit = true
            )
        } else {
            if (riskValue > capital) {
                return state.copy(
                    currencyCode = currencyCode,
                    estimatedLossText = null,
                    validationError = if (pt) {
                        "O risco máximo não pode superar o capital informado."
                    } else {
                        "Max risk cannot exceed your capital."
                    },
                    canSubmit = false
                )
            }
            val pct = (riskValue / capital) * 100.0
            val lossFormatted = riskValue.formatMoney(locale)
            val pctFormatted = formatPercentDisplay(pct, contentLocale)
            val preview = if (pt) {
                "Perda máxima permitida: $lossFormatted ($pctFormatted)"
            } else {
                "Max allowed loss: $lossFormatted ($pctFormatted)"
            }
            return state.copy(
                currencyCode = currencyCode,
                estimatedLossText = preview,
                validationError = null,
                canSubmit = true
            )
        }
    }

    private fun formatPercentDisplay(value: Double, locale: Locale): String {
        val raw = String.format(locale, "%.2f", value)
        val trimmed = raw.trimEnd('0').trimEnd('.', ',')
        return "$trimmed%"
    }

    private fun formatPlainInputDecimal(value: Double): String {
        val raw = String.format(Locale.US, "%.2f", value)
        return raw.trimEnd('0').trimEnd('.')
    }

    private fun updateChartFollowUpTurn(
        turnId: String,
        transform: (AiFollowUpTurn) -> AiFollowUpTurn
    ) {
        _aiChartFollowUps.update { list ->
            list.map { turn -> if (turn.id == turnId) transform(turn) else turn }
        }
    }

    private fun sampleChartPoints(points: List<DataPoint>, maxCount: Int): List<DataPoint> {
        if (points.size <= maxCount) return points
        val lastIdx = points.lastIndex
        return (0 until maxCount).map { idx ->
            val mapped = ((idx.toDouble() / (maxCount - 1)) * lastIdx).toInt().coerceIn(0, lastIdx)
            points[mapped]
        }.distinct()
    }

    internal data class ValidatedLiveTick(
        val price: Double,
        val formattedPrice: String,
        val change24h: Double?,
        val formattedChange24h: String?,
        val timestampMillis: Long
    )

    internal fun validateAndFormatLiveTick(
        tick: LivePriceTick,
        expectedCoinId: String,
        expectedVsCurrency: String = "usd",
        locale: Locale = Locale.US,
        contentLocale: Locale = defaultContentLocale()
    ): ValidatedLiveTick? {
        if (!tick.price.isFinite() || tick.price <= 0.0) return null
        if (tick.coinId.isNotBlank() && !tick.coinId.equals(expectedCoinId, ignoreCase = true)) {
            return null
        }
        if (tick.vsCurrency.isNotBlank() && !tick.vsCurrency.equals(expectedVsCurrency, ignoreCase = true)) {
            return null
        }
        val formattedPrice = tick.price.formatLivePrice(locale).takeIf { it.isNotBlank() } ?: return null
        val validChange = tick.change24h?.takeIf { it.isFinite() }
        val formattedChange = validChange?.formatPercentage(contentLocale)
        val timestamp = tick.timestampMillis.takeIf { it > 0L } ?: System.currentTimeMillis()
        return ValidatedLiveTick(
            price = tick.price,
            formattedPrice = formattedPrice,
            change24h = validChange,
            formattedChange24h = formattedChange,
            timestampMillis = timestamp
        )
    }

    private fun resolveSymbolForHistoricalCandles(coinId: String): String {
        val loadedSymbol = (_detail.value as? DetailState.SuccessDetail)?.coin?.symbol?.trim().orEmpty()
        if (loadedSymbol.isNotEmpty()) return loadedSymbol.uppercase(Locale.US)
        val cachedSymbol = currentCoinSymbol.trim()
        if (cachedSymbol.isNotEmpty()) return cachedSymbol.uppercase(Locale.US)
        return KNOWN_COINBASE_SYMBOL_BY_ID[coinId.trim().lowercase(Locale.US)].orEmpty()
    }

    private fun resetChartHistoryPaginationForNewSeries(points: List<DataPoint>? = null) {
        olderHistoryJob?.cancel()
        olderHistoryJob = null
        hasExpandedChartHistory = false
        pendingWarmupRecheck = false
        lastOlderHistoryTransientFailureMillis = 0L
        initialChartOldestTimestampMillis = points?.firstOrNull { it.timestampMillis > 0L }?.timestampMillis
        _chartHistoryPagination.value = ChartHistoryPaginationState(
            isLoadingOlder = false,
            hasMoreOlderHistory = true
        )
    }

    private fun countLoadedWarmupCandles(
        points: List<DataPoint>,
        daysValue: Int
    ): Int {
        val anchorTs = initialChartOldestTimestampMillis ?: return 0
        val olderPoints = points.filter { it.timestampMillis in 1L until anchorTs }
        if (olderPoints.isEmpty()) return 0
        val candleIntervalMs = DaysOfChart.resolveCandleIntervalMs(daysValue)
        if (candleIntervalMs != null && candleIntervalMs > 0L) {
            return olderPoints
                .map { DaysOfChart.alignTimestampToCandleBucket(it.timestampMillis, candleIntervalMs) }
                .distinct()
                .size
        }
        return olderPoints.size
    }

    private fun ensureIndicatorWarmupLoadedIfNeeded() {
        val currentState = _chart.value as? DetailState.SuccessChart ?: return
        val points = currentState.chart.chartData
        if (points.isEmpty()) return
        if (!_chartHistoryPagination.value.hasMoreOlderHistory) return

        val requiredCandles = ChartTechnicalIndicatorCalculator.requiredWarmupCandles(
            activeOverlay = _activeChartIndicator.value,
            isVwapEnabled = _isVwapIndicatorEnabled.value,
            isKeltnerEnabled = _isKeltnerIndicatorEnabled.value,
            isVolumeEnabled = _isVolumeIndicatorEnabled.value,
            isRsiEnabled = _isRsiIndicatorEnabled.value,
            config = _chartIndicatorConfig.value,
            candleIntervalMs = DaysOfChart.resolveCandleIntervalMs(currentState.days)
        )
        if (requiredCandles <= 0) return

        if (initialChartOldestTimestampMillis == null) {
            initialChartOldestTimestampMillis = points.firstOrNull { it.timestampMillis > 0L }?.timestampMillis
        }
        val alreadyLoadedWarmup = countLoadedWarmupCandles(points, currentState.days)
        val missingCandles = requiredCandles - alreadyLoadedWarmup
        if (missingCandles <= 0) return

        loadOlderChartHistory(
            requestedCandles = missingCandles + WARMUP_SAFETY_BUFFER_CANDLES,
            isWarmupRequest = true
        )
    }

    private fun loadOlderChartHistory(
        requestedCandles: Int = DEFAULT_SCROLL_PAGE_CANDLES,
        isWarmupRequest: Boolean = false
    ) {
        val currentState = _chart.value as? DetailState.SuccessChart ?: return
        val existingPoints = currentState.chart.chartData
        if (existingPoints.isEmpty()) return
        if (!_chartHistoryPagination.value.hasMoreOlderHistory) return

        if (_chartHistoryPagination.value.isLoadingOlder) {
            if (isWarmupRequest) {
                pendingWarmupRecheck = true
            }
            return
        }

        if (!isWarmupRequest) {
            val now = System.currentTimeMillis()
            if (now - lastOlderHistoryTransientFailureMillis < OLDER_HISTORY_RETRY_COOLDOWN_MS) {
                return
            }
        }

        if (existingPoints.size >= MAX_EXTENDED_HISTORY_POINTS) {
            _chartHistoryPagination.update {
                it.copy(isLoadingOlder = false, hasMoreOlderHistory = false)
            }
            return
        }

        val coinId = currentCoinId.value.trim()
        val symbol = resolveSymbolForHistoricalCandles(coinId)
        if (symbol.isBlank()) {
            if (currentCoinSymbol.isNotBlank() || (_detail.value is DetailState.SuccessDetail)) {
                _chartHistoryPagination.update {
                    it.copy(isLoadingOlder = false, hasMoreOlderHistory = false)
                }
            }
            return
        }

        val targetDays = currentState.days
        val granularitySeconds = CoinbaseHistoricalCandlesServiceImpl.resolveGranularitySeconds(targetDays)
        if (granularitySeconds == null || granularitySeconds <= 0) {
            _chartHistoryPagination.update {
                it.copy(isLoadingOlder = false, hasMoreOlderHistory = false)
            }
            return
        }

        val oldestTimestampMillis = existingPoints.firstOrNull { it.timestampMillis > 0L }?.timestampMillis
            ?: return
        val granularityMs = granularitySeconds.toLong() * 1_000L
        val candleIntervalMs = DaysOfChart.resolveCandleIntervalMs(targetDays) ?: granularityMs
        val rawPointsPerCandle = ((candleIntervalMs + granularityMs - 1L) / granularityMs)
            .toInt()
            .coerceAtLeast(1)
        val maxRawBudget = if (isWarmupRequest) {
            MAX_RAW_WARMUP_CANDLES_PER_LOAD
        } else {
            MAX_RAW_SCROLL_CANDLES_PER_LOAD
        }
        val remainingCapacity = (MAX_EXTENDED_HISTORY_POINTS - existingPoints.size).coerceAtLeast(1)
        val requestedRawCandles = (requestedCandles * rawPointsPerCandle)
            .coerceIn(MIN_RAW_OLDER_CANDLES_PER_LOAD, minOf(maxRawBudget, remainingCapacity))

        _chartHistoryPagination.update { it.copy(isLoadingOlder = true) }
        olderHistoryJob = viewModelScope.launch {
            try {
                val olderCandles = historicalCandlesService.fetchOlderCandles(
                    coinSymbol = symbol,
                    daysValue = targetDays,
                    beforeTimestampMillis = oldestTimestampMillis,
                    requestedRawCandles = requestedRawCandles
                )

                // Ignore stale result if user switched coin or timeframe mid-flight
                if (!currentCoinId.value.trim().equals(coinId, ignoreCase = true) ||
                    lastLoadedChartDays != targetDays
                ) {
                    return@launch
                }

                when {
                    olderCandles == null -> {
                        lastOlderHistoryTransientFailureMillis = System.currentTimeMillis()
                        _chartHistoryPagination.update { it.copy(isLoadingOlder = false) }
                    }
                    olderCandles.isEmpty() -> {
                        _chartHistoryPagination.update {
                            it.copy(isLoadingOlder = false, hasMoreOlderHistory = false)
                        }
                    }
                    else -> {
                        var didExpand = false
                        var finalPointCount = existingPoints.size
                        _chart.update { state ->
                            val success = state as? DetailState.SuccessChart ?: return@update state
                            if (success.days != targetDays) return@update state
                            val merged = mergePrependedOlderCandles(
                                existingPoints = success.chart.chartData,
                                olderCandles = olderCandles
                            )
                            if (merged.size > success.chart.chartData.size) {
                                didExpand = true
                                finalPointCount = merged.size
                                success.copy(chart = success.chart.copy(chartData = merged))
                            } else {
                                state
                            }
                        }
                        if (didExpand) {
                            hasExpandedChartHistory = true
                        }
                        val canLoadMore = didExpand && finalPointCount < MAX_EXTENDED_HISTORY_POINTS
                        _chartHistoryPagination.update {
                            it.copy(
                                isLoadingOlder = false,
                                hasMoreOlderHistory = canLoadMore
                            )
                        }
                    }
                }
            } finally {
                val shouldRecheck = pendingWarmupRecheck
                pendingWarmupRecheck = false
                if (shouldRecheck && _chartHistoryPagination.value.hasMoreOlderHistory) {
                    ensureIndicatorWarmupLoadedIfNeeded()
                }
            }
        }
    }

    private fun upgradeChartWithHistoricalCandlesIfNeeded(
        coinId: String,
        coinSymbol: String
    ) {
        if (coinSymbol.isBlank()) return
        val currentState = _chart.value
        val needsUpgrade = when (currentState) {
            is DetailState.SuccessChart -> currentState.chart.chartData.none { it.open != null }
            is DetailState.Error -> true
            else -> false
        }
        if (!needsUpgrade) return
        val targetDays = (currentState as? DetailState.SuccessChart)?.days ?: lastLoadedChartDays
        viewModelScope.launch {
            val rawCandles = historicalCandlesService.fetchCandles(
                coinSymbol = coinSymbol,
                daysValue = targetDays
            ) ?: return@launch
            val ohlcChart = rawCandles.toCoinChartDetailVO()
            if (!currentCoinId.value.equals(coinId, ignoreCase = true) || lastLoadedChartDays != targetDays) {
                return@launch
            }
            resetChartHistoryPaginationForNewSeries(ohlcChart.chartData)
            val loaded = DetailState.SuccessChart(ohlcChart, targetDays)
            _chart.update {
                overlayActiveLiveDataOntoChart(coinId, loaded)
            }
            ensureIndicatorWarmupLoadedIfNeeded()
        }
    }

    fun getChartById(id: String, days: Int = _selectedChartDays.value) {
        if (id.isNotBlank() && currentCoinId.value.isBlank()) {
            currentCoinId.value = id
        }
        lastLoadedChartDays = days
        chartLoadJob?.cancel()
        resetChartHistoryPaginationForNewSeries()
        chartLoadJob = viewModelScope.launch {
            _chart.update { DetailState.Loading }
            val resolvedSymbol = resolveSymbolForHistoricalCandles(id)
            val rawCoinbaseCandles = if (resolvedSymbol.isNotBlank()) {
                historicalCandlesService.fetchCandles(
                    coinSymbol = resolvedSymbol,
                    daysValue = days
                )
            } else {
                null
            }
            if (rawCoinbaseCandles != null) {
                val coinbaseChart = rawCoinbaseCandles.toCoinChartDetailVO()
                syncStaleSnapshotTimestamp()
                resetChartHistoryPaginationForNewSeries(coinbaseChart.chartData)
                val loaded = DetailState.SuccessChart(coinbaseChart, days)
                _chart.update {
                    overlayActiveLiveDataOntoChart(id, loaded)
                }
                ensureIndicatorWarmupLoadedIfNeeded()
                return@launch
            }
            useCase.getChartDetailById(id, days)
                .onSuccess { result ->
                    syncStaleSnapshotTimestamp()
                    resolveCoinGeckoAnchorVolume(result.chartData)?.let { anchorVol ->
                        coinGeckoVolumeAnchors[id.lowercase(Locale.US) to days] = anchorVol
                    }
                    resetChartHistoryPaginationForNewSeries(result.chartData)
                    val loaded = DetailState.SuccessChart(result, days)
                    _chart.update {
                        overlayActiveLiveDataOntoChart(id, loaded)
                    }
                    ensureIndicatorWarmupLoadedIfNeeded()
                }
                .onFailure {
                    syncStaleSnapshotTimestamp()
                    val fallbackLive = overlayActiveLiveDataOntoChart(
                        coinId = id,
                        chartState = DetailState.Error
                    )
                    _chart.update { fallbackLive }
                }
        }
    }

    fun getInsightsByCoinId(coinId: String) {
        viewModelScope.launch {
            _insights.update { DetailState.Loading }
            useCase.getInsightsByCoinId(coinId)
                .onSuccess { insightsList ->
                    syncStaleSnapshotTimestamp()
                    _insights.update { DetailState.SuccessInsights(insightsList) }
                }
                .onFailure { throwable ->
                    syncStaleSnapshotTimestamp()
                    _insights.update { DetailState.InsightsError(mapInsightsError(throwable)) }
                }
        }
    }

    fun getNewsByQuery(query: String) {
        viewModelScope.launch {
            feedsUseCase.getFeeds(query)
                .onSuccess { articles ->
                    _news.update {
                        DetailState.SuccessNews(articles)
                    }
                }
                .onFailure {
                    _news.update {
                        DetailState.SuccessNews(emptyList())
                    }
                }
        }
    }

    private fun refreshAll(id: String, days: Int) {
        if (id.isBlank() || _isRefreshing.value) return
        currentCoinId.value = id
        lastLoadedChartDays = days
        viewModelScope.launch {
            _isRefreshing.value = true
            try {
                coroutineScope {
                    val detailDeferred = async { useCase.getDetailById(id) }
                    val chartDeferred = async {
                        val symbol = resolveSymbolForHistoricalCandles(id)
                        val rawCoinbaseCandles = if (symbol.isNotBlank()) {
                            historicalCandlesService.fetchCandles(
                                coinSymbol = symbol,
                                daysValue = days,
                                forceRefresh = true
                            )
                        } else {
                            null
                        }
                        if (rawCoinbaseCandles != null) {
                            Result.success(rawCoinbaseCandles.toCoinChartDetailVO())
                        } else {
                            useCase.getChartDetailById(id, days)
                        }
                    }
                    val insightsDeferred = async { useCase.getInsightsByCoinId(id) }
                    val newsName = currentCoinName
                    val newsDeferred = if (newsName.isNotBlank()) {
                        async { feedsUseCase.getFeeds(newsName) }
                    } else {
                        null
                    }

                    val detailResult = detailDeferred.await()
                    val chartResult = chartDeferred.await()
                    val insightsResult = insightsDeferred.await()
                    val newsResult = newsDeferred?.await()
                    syncStaleSnapshotTimestamp()

                    detailResult
                        .onSuccess { result ->
                            currentCoinName = result.name
                            currentCoinSymbol = result.symbol
                            val cleanSymbol = result.symbol.trim().uppercase(Locale.US)
                            val pairAvailable = resolveOrderBookPairAvailability(cleanSymbol)
                            _orderBookPairAvailability.value = cleanSymbol to pairAvailable
                            val preserveLivePrice = _isRealTimeActive.value &&
                                activeRealTimeCoinId.equals(id, ignoreCase = true) &&
                                hasReceivedLivePriceForSession
                            if (!preserveLivePrice) {
                                _lastUpdatedAtMillis.value = System.currentTimeMillis()
                            }
                            _detail.update { current ->
                                DetailState.SuccessDetail(
                                    mergeDetailPreservingLiveSnapshot(
                                        coinId = id,
                                        currentState = current,
                                        fetched = result
                                    )
                                )
                            }
                            if (pairAvailable && isScreenForeground) {
                                startRealTimeIfAvailable(
                                    coinId = id,
                                    coinSymbol = result.symbol
                                )
                            }
                            if (newsName.isBlank() && result.name.isNotBlank()) {
                                getNewsByQuery(result.name)
                            }
                        }
                        .onFailure {
                            if (_detail.value !is DetailState.SuccessDetail) {
                                _detail.update { DetailState.Error }
                            } else {
                                _refreshErrorMessage.value = if (isPortuguese) {
                                    "Não foi possível atualizar os dados no momento."
                                } else {
                                    "Unable to refresh data right now."
                                }
                            }
                        }

                    chartResult
                        .onSuccess { result ->
                            resolveCoinGeckoAnchorVolume(result.chartData)?.let { anchorVol ->
                                coinGeckoVolumeAnchors[id.lowercase(Locale.US) to days] = anchorVol
                            }
                            resetChartHistoryPaginationForNewSeries(result.chartData)
                            val loaded = DetailState.SuccessChart(result, days)
                            _chart.update {
                                overlayActiveLiveDataOntoChart(id, loaded)
                            }
                            ensureIndicatorWarmupLoadedIfNeeded()
                        }
                        .onFailure {
                            if (_chart.value !is DetailState.SuccessChart) {
                                _chart.update { overlayActiveLiveDataOntoChart(id, DetailState.Error) }
                            }
                        }

                    insightsResult
                        .onSuccess { insightsList ->
                            _insights.update { DetailState.SuccessInsights(insightsList) }
                        }
                        .onFailure { throwable ->
                            if (_insights.value !is DetailState.SuccessInsights) {
                                _insights.update {
                                    DetailState.InsightsError(mapInsightsError(throwable))
                                }
                            }
                        }

                    newsResult?.onSuccess { articles ->
                        _news.update { DetailState.SuccessNews(articles) }
                    }
                }
            } finally {
                _isRefreshing.value = false
            }
        }
    }

    private fun mapInsightsError(throwable: Throwable): String {
        val pt = isPortuguese
        return when (throwable) {
            is ClientRequestException -> when (throwable.response.status) {
                HttpStatusCode.Unauthorized, HttpStatusCode.Forbidden ->
                    if (pt) {
                        "Insights do CoinGecko requerem uma chave de API Pro (plano Analyst+)."
                    } else {
                        "CoinGecko Insights require a Pro API key (Analyst+ plan)."
                    }
                HttpStatusCode.TooManyRequests ->
                    if (pt) {
                        "Limite de requisições atingido. Tente novamente em instantes."
                    } else {
                        "Rate limit reached. Please try again shortly."
                    }
                else ->
                    if (pt) {
                        "Não foi possível carregar os insights (${throwable.response.status.value})."
                    } else {
                        "Unable to load insights (${throwable.response.status.value})."
                    }
            }
            else -> if (pt) {
                "Não foi possível carregar os insights de mercado no momento."
            } else {
                "Unable to load market insights right now."
            }
        }
    }

    companion object {
        private const val MAX_AI_CHART_POINTS = 12
        private const val LIVE_POINT_BUCKET_MS = 5_000L
        internal const val LIVE_CANDLE_BUCKET_MS = 5 * 60_000L
        private const val MAX_REALTIME_CHART_POINTS = 200
        private const val MAX_EXTENDED_HISTORY_POINTS = 1500
        private const val DEFAULT_SCROLL_PAGE_CANDLES = 48
        private const val WARMUP_SAFETY_BUFFER_CANDLES = 4
        private const val MIN_RAW_OLDER_CANDLES_PER_LOAD = 24
        private const val MAX_RAW_SCROLL_CANDLES_PER_LOAD = 280
        private const val MAX_RAW_WARMUP_CANDLES_PER_LOAD = 1120
        private const val OLDER_HISTORY_RETRY_COOLDOWN_MS = 3_000L
        private const val MIN_BOOTSTRAP_CANDLES = 10
        private const val MAX_HISTORY_REPORT_CHARS = 1800
        private const val MAX_HISTORY_TURN_CHARS = 700
        private const val MAX_HISTORY_TURNS = 4
        private const val MAX_DAY_TRADE_NEWS = 5
        private const val DEFAULT_DAY_TRADE_RISK_PERCENT = "1.5"
        private const val MACRO_ONCHAIN_TIMEOUT_MS = 12_000L
        private const val MACRO_ORDERBOOK_TIMEOUT_MS = 6_000L

        private val KNOWN_COINBASE_SYMBOL_BY_ID: Map<String, String> = mapOf(
            "bitcoin" to "BTC",
            "ethereum" to "ETH",
            "solana" to "SOL",
            "ripple" to "XRP",
            "cardano" to "ADA",
            "dogecoin" to "DOGE",
            "chainlink" to "LINK",
            "avalanche-2" to "AVAX",
            "polkadot" to "DOT",
            "litecoin" to "LTC",
            "sui" to "SUI",
            "uniswap" to "UNI",
            "aave" to "AAVE",
            "near" to "NEAR",
            "arbitrum" to "ARB",
            "optimism" to "OP",
            "aptos" to "APT",
            "render-token" to "RENDER",
            "pepe" to "PEPE",
            "shiba-inu" to "SHIB",
            "stellar" to "XLM",
            "hedera-hashgraph" to "HBAR",
            "bitcoin-cash" to "BCH",
            "ethereum-classic" to "ETC",
            "cosmos" to "ATOM",
            "filecoin" to "FIL",
            "internet-computer" to "ICP",
            "algorand" to "ALGO",
            "injective-protocol" to "INJ",
            "fetch-ai" to "FET",
            "ondo-finance" to "ONDO"
        )

        internal fun resolveCoinGeckoAnchorVolume(points: List<DataPoint>): Double? {
            val rollingVolumes = points
                .filter { it.open == null && it.volume.isFinite() && it.volume > 0.0 }
                .map { it.volume }
            if (rollingVolumes.isEmpty()) return null
            val tailWindow = rollingVolumes.takeLast(minOf(12, rollingVolumes.size))
            return medianDouble(tailWindow)
        }

        private fun resolveAnchoredExistingVolumeFallback(
            existing: List<DataPoint>,
            candles: List<LiveCandleTick>
        ): Double? {
            val existingVolumes = existing
                .mapNotNull { pt -> pt.volume.takeIf { it.isFinite() && it > 0.0 } }
            if (existingVolumes.isEmpty()) return null
            val maxCandleQuoteVol = candles
                .mapNotNull { c ->
                    if (c.volume.isFinite() && c.volume > 0.0 && c.close.isFinite() && c.close > 0.0) {
                        c.volume * c.close
                    } else null
                }
                .maxOrNull() ?: return null
            val existingMedian = medianDouble(existingVolumes) ?: return null
            return if (existingMedian >= maxCandleQuoteVol * 50.0) existingMedian else null
        }

        private fun resolveCoinbaseReferenceQuoteVolume(candles: List<LiveCandleTick>): Double? {
            val quoteVols = candles.mapNotNull { c ->
                if (c.volume.isFinite() && c.volume > 0.0 && c.close.isFinite() && c.close > 0.0) {
                    c.volume * c.close
                } else {
                    null
                }
            }
            if (quoteVols.isEmpty()) return null
            val referenceSlice = if (quoteVols.size >= 3) quoteVols.dropLast(1) else quoteVols
            return medianDouble(referenceSlice)
        }

        private fun medianDouble(values: List<Double>): Double? {
            if (values.isEmpty()) return null
            val sorted = values.sorted()
            val mid = sorted.size / 2
            return if (sorted.size % 2 == 0) {
                (sorted[mid - 1] + sorted[mid]) / 2.0
            } else {
                sorted[mid]
            }
        }

        private fun scaleLiveCandleVolume(
            candle: LiveCandleTick,
            anchorVolume: Double?,
            referenceQuoteVolume: Double?,
            fallbackVolume: Double
        ): Double {
            if (anchorVolume != null && anchorVolume.isFinite() && anchorVolume > 0.0) {
                if (candle.volume.isFinite() && candle.volume > 0.0 &&
                    candle.close.isFinite() && candle.close > 0.0 &&
                    referenceQuoteVolume != null && referenceQuoteVolume > 0.0
                ) {
                    val ratio = ((candle.volume * candle.close) / referenceQuoteVolume)
                        .coerceIn(0.20, 4.0)
                    return anchorVolume * ratio
                }
                return fallbackVolume.takeIf { it.isFinite() && it > 0.0 } ?: anchorVolume
            }
            return if (candle.volume.isFinite() && candle.volume > 0.0) {
                candle.volume
            } else {
                fallbackVolume.takeIf { it.isFinite() && it > 0.0 } ?: 0.0
            }
        }

        internal fun mergeLiveCandleIntoChartPoints(
            existing: List<DataPoint>,
            candle: LiveCandleTick,
            formattedClose: String,
            maxPoints: Int = MAX_REALTIME_CHART_POINTS,
            anchorVolumeOverride: Double? = null
        ): List<DataPoint> {
            val anchorVol = anchorVolumeOverride?.takeIf { it.isFinite() && it > 0.0 }
                ?: resolveCoinGeckoAnchorVolume(existing)
                ?: resolveAnchoredExistingVolumeFallback(existing, listOf(candle))
            val refQuoteVol = if (anchorVol != null) resolveCoinbaseReferenceQuoteVolume(listOf(candle)) else null
            val fallbackVol = existing.lastOrNull()?.volume?.takeIf { it.isFinite() && it > 0.0 } ?: 0.0
            val resolvedVol = scaleLiveCandleVolume(
                candle = candle,
                anchorVolume = anchorVol,
                referenceQuoteVolume = refQuoteVol,
                fallbackVolume = fallbackVol
            )
            val liveCandlePoint = candle.toChartDataPoint(formattedClose, resolvedVol) ?: return existing
            if (existing.isEmpty()) return listOf(liveCandlePoint)

            val last = existing.last()
            val lastBucket = last.timestampMillis / LIVE_CANDLE_BUCKET_MS
            val candleBucket = liveCandlePoint.timestampMillis / LIVE_CANDLE_BUCKET_MS
            return when {
                candleBucket < lastBucket -> existing
                candleBucket == lastBucket -> existing.dropLast(1) + liveCandlePoint
                else -> (existing + liveCandlePoint).takeLast(maxPoints)
            }
        }

        internal fun mergeLiveCandleBatchIntoChartPoints(
            existing: List<DataPoint>,
            candles: List<LiveCandleTick>,
            formatClose: (Double) -> String,
            maxPoints: Int = MAX_REALTIME_CHART_POINTS,
            anchorVolumeOverride: Double? = null
        ): List<DataPoint> {
            if (candles.isEmpty()) return existing
            if (candles.size == 1) {
                val single = candles.first()
                if (!single.close.isFinite() || single.close <= 0.0) return existing
                return mergeLiveCandleIntoChartPoints(
                    existing = existing,
                    candle = single,
                    formattedClose = formatClose(single.close),
                    maxPoints = maxPoints,
                    anchorVolumeOverride = anchorVolumeOverride
                )
            }

            val anchorVol = anchorVolumeOverride?.takeIf { it.isFinite() && it > 0.0 }
                ?: resolveCoinGeckoAnchorVolume(existing)
                ?: resolveAnchoredExistingVolumeFallback(existing, candles)
            val refQuoteVol = if (anchorVol != null) resolveCoinbaseReferenceQuoteVolume(candles) else null
            val existingFallbackVol = existing
                .lastOrNull { it.volume.isFinite() && it.volume > 0.0 }
                ?.volume
                ?: 0.0

            val byBucket = LinkedHashMap<Long, DataPoint>(candles.size)
            candles
                .asSequence()
                .filter { it.startTimestampMillis > 0L && it.close.isFinite() && it.close > 0.0 }
                .sortedBy { it.startTimestampMillis }
                .forEach { candle ->
                    val resolvedVol = scaleLiveCandleVolume(
                        candle = candle,
                        anchorVolume = anchorVol,
                        referenceQuoteVolume = refQuoteVol,
                        fallbackVolume = existingFallbackVol
                    )
                    val pt = candle.toChartDataPoint(formatClose(candle.close), resolvedVol) ?: return@forEach
                    byBucket[pt.timestampMillis / LIVE_CANDLE_BUCKET_MS] = pt
                }
            if (byBucket.isEmpty()) return existing

            if (existing.isEmpty()) {
                return byBucket.values.toList().takeLast(maxPoints)
            }

            val lastExistingBucket = existing.last().timestampMillis / LIVE_CANDLE_BUCKET_MS
            val updatedExisting = existing.mapIndexed { idx, pt ->
                val bucket = pt.timestampMillis / LIVE_CANDLE_BUCKET_MS
                val replacement = byBucket[bucket]
                if (replacement != null && (idx == existing.lastIndex || pt.open == null)) {
                    replacement
                } else {
                    pt
                }
            }
            val appended = byBucket.entries
                .asSequence()
                .filter { it.key > lastExistingBucket }
                .map { it.value }
                .toList()
            return (updatedExisting + appended).takeLast(maxPoints)
        }

        internal fun mergeLiveCandleBatchIntoMultiDayChartPoints(
            existing: List<DataPoint>,
            candles: List<LiveCandleTick>,
            formatClose: (Double) -> String,
            anchorVolumeOverride: Double? = null,
            candleIntervalMs: Long? = null
        ): List<DataPoint> {
            if (existing.isEmpty() || candles.isEmpty()) return existing
            val valid = candles
                .asSequence()
                .filter { it.startTimestampMillis > 0L && it.close.isFinite() && it.close > 0.0 }
                .sortedBy { it.startTimestampMillis }
                .toList()
            if (valid.isEmpty()) return existing

            val anchorVol = anchorVolumeOverride?.takeIf { it.isFinite() && it > 0.0 }
                ?: resolveCoinGeckoAnchorVolume(existing)
                ?: resolveAnchoredExistingVolumeFallback(existing, valid)
            val refQuoteVol = if (anchorVol != null) resolveCoinbaseReferenceQuoteVolume(valid) else null

            val last = existing.last()
            val resolvedCandleIntervalMs = candleIntervalMs?.takeIf { it > 0L }
            if (resolvedCandleIntervalMs != null) {
                val lastBucket = DaysOfChart.alignTimestampToCandleBucket(
                    timestampMillis = last.timestampMillis,
                    candleIntervalMs = resolvedCandleIntervalMs
                )
                val groupedByBucket = linkedMapOf<Long, MutableList<LiveCandleTick>>()
                valid.forEach { candle ->
                    val bucketStart = DaysOfChart.alignTimestampToCandleBucket(
                        timestampMillis = candle.startTimestampMillis,
                        candleIntervalMs = resolvedCandleIntervalMs
                    )
                    if (bucketStart >= lastBucket) {
                        groupedByBucket.getOrPut(bucketStart) { ArrayList(4) }.add(candle)
                    }
                }
                if (groupedByBucket.isEmpty()) return existing

                var updated = existing
                val inLastBar = groupedByBucket[lastBucket].orEmpty()
                if (inLastBar.isNotEmpty()) {
                    val latest = inLastBar.last()
                    val updatedLastVolume = if (anchorVol != null && refQuoteVol != null && refQuoteVol > 0.0) {
                        val activeRatios = inLastBar.mapNotNull { c ->
                            if (c.volume.isFinite() && c.volume > 0.0 && c.close.isFinite() && c.close > 0.0) {
                                ((c.volume * c.close) / refQuoteVol).coerceIn(0.20, 4.0)
                            } else null
                        }
                        if (activeRatios.isNotEmpty()) anchorVol * activeRatios.average() else last.volume
                    } else if (anchorVol != null) {
                        last.volume
                    } else {
                        maxOf(last.volume, inLastBar.sumOf { it.volume })
                    }
                    val updatedLast = last.copy(
                        y = latest.close,
                        yLabel = formatClose(latest.close),
                        volume = updatedLastVolume,
                        open = last.open ?: inLastBar.first().open,
                        high = maxOf(last.high ?: last.y, last.y, inLastBar.maxOf { it.high }),
                        low = minOf(last.low ?: last.y, last.y, inLastBar.minOf { it.low })
                    )
                    updated = updated.dropLast(1) + updatedLast
                }

                val newerBuckets = groupedByBucket.entries
                    .filter { it.key > lastBucket }
                    .sortedBy { it.key }
                if (newerBuckets.isNotEmpty()) {
                    val appendedBars = newerBuckets.map { (bucketStart, bucketCandles) ->
                        val firstNew = bucketCandles.first()
                        val lastNew = bucketCandles.last()
                        val resolvedNewBarVolume = if (anchorVol != null && refQuoteVol != null && refQuoteVol > 0.0) {
                            val ratios = bucketCandles.mapNotNull { c ->
                                if (c.volume.isFinite() && c.volume > 0.0 && c.close.isFinite() && c.close > 0.0) {
                                    ((c.volume * c.close) / refQuoteVol).coerceIn(0.20, 4.0)
                                } else null
                            }
                            if (ratios.isNotEmpty()) {
                                anchorVol * ratios.average()
                            } else {
                                last.volume.takeIf { it.isFinite() && it > 0.0 } ?: anchorVol
                            }
                        } else if (anchorVol != null) {
                            last.volume.takeIf { it.isFinite() && it > 0.0 } ?: anchorVol
                        } else {
                            bucketCandles.sumOf { it.volume }
                        }
                        DataPoint(
                            date = bucketStart.toFormatDate(),
                            y = lastNew.close,
                            xLabel = bucketStart.toChartHour(),
                            yLabel = formatClose(lastNew.close),
                            hourLabel = bucketStart.toChartHour(),
                            dayLabel = bucketStart.toChartDay(),
                            timestampMillis = bucketStart,
                            volume = resolvedNewBarVolume,
                            open = firstNew.open,
                            high = bucketCandles.maxOf { it.high },
                            low = bucketCandles.minOf { it.low }
                        )
                    }
                    updated = updated + appendedBars
                }
                return updated
            }

            val barIntervalMs = if (existing.size >= 2) {
                (last.timestampMillis - existing[existing.lastIndex - 1].timestampMillis)
                    .coerceAtLeast(LIVE_CANDLE_BUCKET_MS)
            } else {
                LIVE_CANDLE_BUCKET_MS
            }
            val tailCandles = valid.filter {
                it.startTimestampMillis >= last.timestampMillis - LIVE_CANDLE_BUCKET_MS
            }
            if (tailCandles.isEmpty()) return existing

            val inLastBar = tailCandles.filter {
                it.startTimestampMillis < last.timestampMillis + barIntervalMs
            }
            val newerBar = tailCandles.filter {
                it.startTimestampMillis >= last.timestampMillis + barIntervalMs
            }

            var updated = existing
            if (inLastBar.isNotEmpty()) {
                val latest = inLastBar.last()
                val updatedLastVolume = if (anchorVol != null && refQuoteVol != null && refQuoteVol > 0.0) {
                    val activeRatios = inLastBar.mapNotNull { c ->
                        if (c.volume.isFinite() && c.volume > 0.0 && c.close.isFinite() && c.close > 0.0) {
                            ((c.volume * c.close) / refQuoteVol).coerceIn(0.20, 4.0)
                        } else null
                    }
                    if (activeRatios.isNotEmpty()) anchorVol * activeRatios.average() else last.volume
                } else {
                    last.volume
                }
                val updatedLast = last.copy(
                    y = latest.close,
                    yLabel = formatClose(latest.close),
                    volume = updatedLastVolume,
                    open = last.open ?: inLastBar.first().open,
                    high = maxOf(last.high ?: last.y, last.y, inLastBar.maxOf { it.high }),
                    low = minOf(last.low ?: last.y, last.y, inLastBar.minOf { it.low })
                )
                updated = updated.dropLast(1) + updatedLast
            }
            if (newerBar.isNotEmpty()) {
                val firstNew = newerBar.first()
                val lastNew = newerBar.last()
                val resolvedNewBarVolume = if (anchorVol != null && refQuoteVol != null && refQuoteVol > 0.0) {
                    val ratios = newerBar.mapNotNull { c ->
                        if (c.volume.isFinite() && c.volume > 0.0 && c.close.isFinite() && c.close > 0.0) {
                            ((c.volume * c.close) / refQuoteVol).coerceIn(0.20, 4.0)
                        } else null
                    }
                    if (ratios.isNotEmpty()) {
                        anchorVol * ratios.average()
                    } else {
                        last.volume.takeIf { it.isFinite() && it > 0.0 } ?: anchorVol
                    }
                } else if (anchorVol != null) {
                    last.volume.takeIf { it.isFinite() && it > 0.0 } ?: anchorVol
                } else {
                    newerBar.sumOf { it.volume }
                }
                val aggregatedBar = DataPoint(
                    date = lastNew.startTimestampMillis.toFormatDate(),
                    y = lastNew.close,
                    xLabel = lastNew.startTimestampMillis.toChartDay(),
                    yLabel = formatClose(lastNew.close),
                    hourLabel = lastNew.startTimestampMillis.toChartHour(),
                    dayLabel = lastNew.startTimestampMillis.toChartDay(),
                    timestampMillis = lastNew.startTimestampMillis,
                    volume = resolvedNewBarVolume,
                    open = firstNew.open,
                    high = newerBar.maxOf { it.high },
                    low = newerBar.minOf { it.low }
                )
                updated = updated + aggregatedBar
            }
            return updated
        }

        private fun LiveCandleTick.toChartDataPoint(
            formattedClose: String,
            resolvedVolume: Double = volume
        ): DataPoint? {
            if (startTimestampMillis <= 0L || !close.isFinite() || close <= 0.0) return null
            return DataPoint(
                date = startTimestampMillis.toFormatDate(),
                y = close,
                xLabel = startTimestampMillis.toChartHour(),
                yLabel = formattedClose,
                hourLabel = startTimestampMillis.toChartHour(),
                dayLabel = startTimestampMillis.toChartDay(),
                timestampMillis = startTimestampMillis,
                volume = resolvedVolume,
                open = open,
                high = high,
                low = low
            )
        }
    }
}