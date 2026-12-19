@file:OptIn(ExperimentalGlideComposeApi::class)

package br.com.terras.app.coins.detail.presentation

import android.annotation.SuppressLint
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import com.airbnb.lottie.LottieProperty
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.LottieConstants
import com.airbnb.lottie.compose.rememberLottieComposition
import com.airbnb.lottie.compose.rememberLottieDynamicProperties
import com.airbnb.lottie.compose.rememberLottieDynamicProperty
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavHostController
import br.com.terras.app.coins.detail.domain.ChartIndicatorConfig
import br.com.terras.app.coins.detail.domain.ChartIndicatorProfileUiModel
import br.com.terras.app.coins.detail.domain.ChartLiquidityWallsOverlay
import br.com.terras.app.coins.detail.domain.ChartOverlayIndicator
import br.com.terras.app.coins.detail.domain.ChartTechnicalIndicatorCalculator
import br.com.terras.app.coins.detail.domain.ChartTradeMarkerVO
import br.com.terras.app.coins.detail.domain.CoinPortfolioInsightVO
import br.com.terras.app.coins.detail.domain.ConfluenceSessionSnapshot
import br.com.terras.app.coins.detail.domain.ConfluenceTimelineTracker
import br.com.terras.app.coins.detail.domain.DetailMapperImpl
import br.com.terras.app.coins.detail.domain.TradingConfluenceInput
import br.com.terras.app.coins.detail.domain.TradingHorizon
import br.com.terras.app.coins.detail.domain.model.CoinChartDetailVO
import br.com.terras.app.coins.detail.domain.model.CoinDetailPricePercentageVO
import br.com.terras.app.coins.detail.domain.model.CoinDetailVO
import br.com.terras.app.coins.detail.domain.model.CoinInsightVO
import br.com.terras.app.coins.detail.domain.model.DataPoint
import br.com.terras.app.coins.detail.domain.model.OrderBookMultiplier
import br.com.terras.app.coins.detail.domain.model.OrderBookUiState
import br.com.terras.app.coins.detail.presentation.DetailViewModel.DetailState.InsightsError
import br.com.terras.app.coins.detail.presentation.DetailViewModel.DetailState.Loading
import br.com.terras.app.coins.detail.presentation.DetailViewModel.DetailState.SuccessChart
import br.com.terras.app.coins.detail.presentation.DetailViewModel.DetailState.SuccessDetail
import br.com.terras.app.coins.detail.presentation.DetailViewModel.DetailState.SuccessInsights
import br.com.terras.app.coins.alerts.ConfluenceAlertFormSubmission
import br.com.terras.app.coins.alerts.DetailAlertBellButton
import br.com.terras.app.coins.alerts.PriceAlertQuickSheet
import br.com.terras.app.coins.alerts.QuickAlertMode
import br.com.terras.app.coins.alerts.formatConfluenceSignedScore
import br.com.terras.app.coins.detail.presentation.whale.OrderBookRefreshInterval
import br.com.terras.app.coins.detail.presentation.whale.WhaleAnalysisSection
import br.com.terras.app.coins.detail.presentation.whale.WhaleAnalysisTab
import br.com.terras.app.coins.detail.presentation.whale.WhaleAnalysisUiState
import br.com.terras.app.coins.detail.network.TradeTapeFilter
import br.com.terras.app.coins.detail.presentation.whale.WhaleAnalysisViewModel
import br.com.terras.app.common.ai.AiAnalysisUiState
import br.com.terras.app.dsm.ui.theme.LocalActiveQuoteCurrency
import br.com.terras.app.dsm.ui.theme.LocalIsDarkTheme
import br.com.terras.app.common.ai.AiChartAnalysisReport
import br.com.terras.app.common.currentVsCurrency
import br.com.terras.app.common.defaultContentLocale
import br.com.terras.app.common.formatLivePrice
import br.com.terras.app.common.localeForVsCurrency
import br.com.terras.app.cryptotrend.core.dsm.R
import br.com.terras.app.database.alerts.ConfluenceAlertCondition
import br.com.terras.app.database.alerts.ConfluenceAlertFrequency
import br.com.terras.app.database.alerts.ConfluenceAlertHorizon
import br.com.terras.app.database.alerts.ConfluenceAlertRecord
import br.com.terras.app.database.alerts.PriceAlertDirection
import br.com.terras.app.database.alerts.PriceAlertRecord
import br.com.terras.app.dsm.ui.annotation.ThemePreviews
import br.com.terras.app.dsm.ui.component.AiAnalysisTriggerBanner
import br.com.terras.app.dsm.ui.component.AnimatedFavoriteButton
import br.com.terras.app.dsm.ui.component.AnimatedAiButton
import br.com.terras.app.dsm.ui.component.OdometerText
import br.com.terras.app.dsm.ui.component.PullToRefreshWrapper
import br.com.terras.app.dsm.ui.component.RippleButton
import br.com.terras.app.dsm.ui.component.SegmentedControl
import br.com.terras.app.dsm.ui.component.SegmentedControlSize
import br.com.terras.app.dsm.ui.component.StaleCacheBanner
import br.com.terras.app.dsm.ui.component.TrendColor
import br.com.terras.app.dsm.ui.theme.AppBottomSpacing
import br.com.terras.app.dsm.ui.theme.DSMTheme
import br.com.terras.app.dsm.ui.theme.asMoneyStyle
import br.com.terras.app.feeds.domain.model.ArticleVO
import br.com.terras.app.navigation.Screen
import br.com.terras.app.simbot.domain.SimBotAccount
import br.com.terras.app.simbot.domain.SimBotChartOverlay
import br.com.terras.app.simbot.domain.SimBotNotificationEvent
import br.com.terras.app.simbot.domain.SimBotRiskProfile
import br.com.terras.app.simbot.presentation.SimBotActivationSheet
import br.com.terras.app.simbot.presentation.SimBotChartOverlay as SimBotChartOverlayView
import br.com.terras.app.simbot.presentation.SimBotTopBarButton
import com.bumptech.glide.integration.compose.ExperimentalGlideComposeApi
import com.bumptech.glide.integration.compose.GlideImage

@Composable
fun DetailActivityCompose(
    id: String,
    navHostController: NavHostController,
    viewModel: DetailViewModel = hiltViewModel(),
    whaleViewModel: WhaleAnalysisViewModel = hiltViewModel(),
    onNavigateToPortfolio: () -> Unit = {},
    onNavigateToSimBotPortfolio: () -> Unit = {},
    onRequestAiAccess: (onUnlocked: () -> Unit) -> Unit = { it() },
    onOpenSimBotReport: () -> Unit = {}
) {
    val coinDetailState by viewModel.detail.collectAsStateWithLifecycle()
    val chartDetailState by viewModel.chart.collectAsStateWithLifecycle()
    val newsState by viewModel.news.collectAsStateWithLifecycle()
    val insightsState by viewModel.insights.collectAsStateWithLifecycle()
    val isFavorite by viewModel.isFavorite.collectAsStateWithLifecycle()
    val portfolioInsight by viewModel.portfolioInsight.collectAsStateWithLifecycle()
    val simBotPortfolioInsight by viewModel.simBotPortfolioInsight.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    val lastUpdatedAtMillis by viewModel.lastUpdatedAtMillis.collectAsStateWithLifecycle()
    val refreshErrorMessage by viewModel.refreshErrorMessage.collectAsStateWithLifecycle()
    val isRealTimeActive by viewModel.isRealTimeActive.collectAsStateWithLifecycle()
    val realTimeConnectionStatus by viewModel.realTimeConnectionStatus.collectAsStateWithLifecycle()
    val isRealTimeAvailable by viewModel.isRealTimeAvailable.collectAsStateWithLifecycle()
    val staleSnapshotTimestampMillis by viewModel.staleSnapshotTimestampMillis.collectAsStateWithLifecycle()
    val isOrderBookAvailable by remember(viewModel) {
        viewModel.orderBookState
            .map { it !is OrderBookUiState.Hidden }
            .distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = viewModel.orderBookState.value !is OrderBookUiState.Hidden)
    val isOrderBookLoading by remember(viewModel) {
        viewModel.orderBookState
            .map { it is OrderBookUiState.Loading }
            .distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = viewModel.orderBookState.value is OrderBookUiState.Loading)
    val whaleUiState by whaleViewModel.uiState.collectAsStateWithLifecycle()
    val activeChartIndicator by viewModel.activeChartIndicator.collectAsStateWithLifecycle()
    val isVwapIndicatorEnabled by viewModel.isVwapIndicatorEnabled.collectAsStateWithLifecycle()
    val isVolumeIndicatorEnabled by viewModel.isVolumeIndicatorEnabled.collectAsStateWithLifecycle()
    val isRsiIndicatorEnabled by viewModel.isRsiIndicatorEnabled.collectAsStateWithLifecycle()
    val isWallsIndicatorEnabled by viewModel.isWallsIndicatorEnabled.collectAsStateWithLifecycle()
    val chartLiquidityWallsOverlay by viewModel.chartLiquidityWallsOverlay.collectAsStateWithLifecycle()
    val chartIndicatorConfig by viewModel.chartIndicatorConfig.collectAsStateWithLifecycle()
    val isIndicatorSettingsVisible by viewModel.isIndicatorSettingsVisible.collectAsStateWithLifecycle()
    val chartIndicatorProfiles by viewModel.chartIndicatorProfiles.collectAsStateWithLifecycle()
    val activeIndicatorProfileId by viewModel.activeIndicatorProfileId.collectAsStateWithLifecycle()
    val isActiveProfileModified by viewModel.isActiveProfileModified.collectAsStateWithLifecycle()
    val coinAlerts by viewModel.coinAlerts.collectAsStateWithLifecycle()
    val coinConfluenceAlerts by viewModel.coinConfluenceAlerts.collectAsStateWithLifecycle()
    val usdToBrlRate by viewModel.usdToBrlRate.collectAsStateWithLifecycle()
    val tradingHorizon by viewModel.tradingHorizon.collectAsStateWithLifecycle()
    val simBotAccount by viewModel.simBotAccount.collectAsStateWithLifecycle()
    val isSimBotActive by viewModel.isSimBotActive.collectAsStateWithLifecycle()
    val simBotOverlay by viewModel.simBotChartOverlay.collectAsStateWithLifecycle()
    val activeDays = (chartDetailState as? SuccessChart)?.days ?: DaysOfChart.DAY.value
    val loadedCoin = (coinDetailState as? SuccessDetail)?.coin
    val loadedCoinName = loadedCoin?.name

    LaunchedEffect(id) {
        viewModel.handleIntent(DetailViewModel.DetailIntent.LoadDetail(id))
        viewModel.handleIntent(DetailViewModel.DetailIntent.LoadChart(id))
        viewModel.handleIntent(DetailViewModel.DetailIntent.LoadInsights(id))
    }

    LaunchedEffect(loadedCoinName) {
        if (!loadedCoinName.isNullOrBlank()) {
            viewModel.handleIntent(DetailViewModel.DetailIntent.LoadNews(loadedCoinName))
        }
    }

    LaunchedEffect(id, loadedCoin?.name, loadedCoin?.symbol, loadedCoin?.rawPrice, loadedCoin?.platforms) {
        val coin = loadedCoin ?: return@LaunchedEffect
        whaleViewModel.bindCoinContext(
            coinId = id,
            coinName = coin.name,
            coinSymbol = coin.symbol,
            spotPriceUsd = coin.rawPrice,
            spotPriceFormatted = coin.price,
            platforms = coin.platforms
        )
    }

    LaunchedEffect(viewModel, whaleViewModel) {
        viewModel.orderBookState.collect { latestOrderBookState ->
            whaleViewModel.updateExternalOrderBookState(latestOrderBookState)
        }
    }

    AnimatedContent(
        targetState = coinDetailState,
        contentKey = { state ->
            when (state) {
                is Loading -> "detail_loading"
                is SuccessDetail -> "detail_success"
                is DetailViewModel.DetailState.Error -> "detail_error"
                else -> "detail_other"
            }
        },
        transitionSpec = {
            fadeIn(
                animationSpec = tween(durationMillis = 340, easing = FastOutSlowInEasing)
            ).togetherWith(
                fadeOut(
                    animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
                )
            ).using(SizeTransform(clip = false))
        },
        label = "coinDetailStateTransition"
    ) { state ->
        when (state) {
            is Loading -> OnCoinDetailLoading(
                onBackPress = { navHostController.popBackStack() }
            )
            is SuccessDetail -> OnCoinDetailSuccess(
                state = state,
                chartDetailState = chartDetailState,
                newsState = newsState,
                insightsState = insightsState,
                portfolioInsight = portfolioInsight,
                simBotPortfolioInsight = simBotPortfolioInsight,
                simBotAccount = simBotAccount,
                isSimBotActive = isSimBotActive,
                simBotOverlay = simBotOverlay,
                simBotNotifications = viewModel.simBotNotifications,
                onActivateSimBot = viewModel::activateSimBot,
                onPauseSimBot = viewModel::pauseSimBot,
                onFeedSimBotSignal = { confluenceResult ->
                    viewModel.feedSimBotSignal(
                        coinId = id,
                        coinSymbol = state.coin.symbol,
                        coinName = state.coin.name,
                        coinImageUrl = state.coin.image,
                        spotPriceUsd = state.coin.rawPrice,
                        result = confluenceResult
                    )
                },
                onOpenSimBotReport = onOpenSimBotReport,
                orderBookStateFlow = viewModel.orderBookState,
                isOrderBookAvailable = isOrderBookAvailable,
                isOrderBookLoading = isOrderBookLoading,
                whaleUiState = whaleUiState,
                onToggleWhaleSection = whaleViewModel::toggleExpanded,
                onSetWhaleExpanded = whaleViewModel::setExpanded,
                onRefreshWhaleSection = { whaleViewModel.refresh(force = true) },
                onSelectWhaleTab = whaleViewModel::selectTab,
                onToggleWhaleOrderBookPaused = whaleViewModel::toggleOrderBookPaused,
                onSelectWhaleOrderBookRefreshInterval = whaleViewModel::selectOrderBookRefreshInterval,
                onToggleWhaleTradeTapePaused = whaleViewModel::toggleTradeTapePaused,
                onSelectWhaleTradeFlowRefreshInterval = whaleViewModel::selectTradeFlowRefreshInterval,
                onSelectWhaleTradeTapeFilter = whaleViewModel::selectTradeTapeFilter,
                isRefreshing = isRefreshing,
                lastUpdatedAtMillis = lastUpdatedAtMillis,
                refreshErrorMessage = refreshErrorMessage,
                onConsumeRefreshError = viewModel::consumeRefreshErrorMessage,
                onRefresh = {
                    viewModel.handleIntent(DetailViewModel.DetailIntent.Refresh(id, activeDays))
                    whaleViewModel.refresh(force = false)
                },
                onBackPress = {
                    navHostController.popBackStack()
                },
                onArticleClick = { url ->
                    if (url.isNotBlank()) {
                        viewModel.trackArticleOpened(url)
                        navHostController.navigate(Screen.WebView(url = url))
                    }
                },
                onDetailTabSelected = { tab ->
                    viewModel.trackDetailTabSelected(tab.name.lowercase(Locale.US))
                },
                isFavorite = isFavorite,
                isRealTimeActive = isRealTimeActive,
                realTimeConnectionStatus = realTimeConnectionStatus,
                isRealTimeAvailable = isRealTimeAvailable,
                staleSnapshotTimestampMillis = staleSnapshotTimestampMillis,
                onToggleRealTime = { enabled ->
                    viewModel.handleIntent(
                        DetailViewModel.DetailIntent.ToggleRealTime(
                            enabled = enabled,
                            coinId = id,
                            coinSymbol = state.coin.symbol
                        )
                    )
                },
                onToggleFavorite = {
                    viewModel.handleIntent(DetailViewModel.DetailIntent.ToggleFavorite(id))
                },
                onToggleOrderBook = { expanded ->
                    viewModel.handleIntent(DetailViewModel.DetailIntent.ToggleOrderBookExpanded(expanded))
                },
                onSelectOrderBookMultiplier = { multiplier ->
                    viewModel.handleIntent(DetailViewModel.DetailIntent.SelectOrderBookMultiplier(multiplier))
                },
                selectedTradingHorizon = tradingHorizon,
                onSelectTradingHorizon = { horizon ->
                    viewModel.handleIntent(DetailViewModel.DetailIntent.SelectTradingHorizon(horizon))
                },
                activeChartIndicator = activeChartIndicator,
                isVwapIndicatorEnabled = isVwapIndicatorEnabled,
                isVolumeIndicatorEnabled = isVolumeIndicatorEnabled,
                isRsiIndicatorEnabled = isRsiIndicatorEnabled,
                isWallsIndicatorEnabled = isWallsIndicatorEnabled,
                wallsOverlay = chartLiquidityWallsOverlay,
                chartIndicatorConfig = chartIndicatorConfig,
                isIndicatorSettingsVisible = isIndicatorSettingsVisible,
                onToggleChartIndicator = { indicator ->
                    viewModel.handleIntent(DetailViewModel.DetailIntent.ToggleChartIndicator(indicator))
                },
                onOpenIndicatorSettings = {
                    viewModel.handleIntent(DetailViewModel.DetailIntent.OpenChartIndicatorSettings)
                },
                onDismissIndicatorSettings = {
                    viewModel.handleIntent(DetailViewModel.DetailIntent.DismissChartIndicatorSettings)
                },
                onApplyIndicatorConfig = { config ->
                    viewModel.handleIntent(DetailViewModel.DetailIntent.ApplyChartIndicatorConfig(config))
                },
                onResetIndicatorConfig = {
                    viewModel.handleIntent(DetailViewModel.DetailIntent.ResetChartIndicatorConfig)
                },
                chartIndicatorProfiles = chartIndicatorProfiles,
                activeIndicatorProfileId = activeIndicatorProfileId,
                isActiveProfileModified = isActiveProfileModified,
                onSelectIndicatorProfile = { profileId ->
                    viewModel.handleIntent(DetailViewModel.DetailIntent.SelectChartIndicatorProfile(profileId))
                },
                onSaveIndicatorProfile = { name, configOverride ->
                    viewModel.handleIntent(
                        DetailViewModel.DetailIntent.SaveChartIndicatorProfile(
                            name = name,
                            configOverride = configOverride
                        )
                    )
                },
                onUpdateActiveIndicatorProfile = { profileId, configOverride ->
                    viewModel.handleIntent(
                        DetailViewModel.DetailIntent.UpdateChartIndicatorProfile(
                            profileId = profileId,
                            configOverride = configOverride
                        )
                    )
                },
                onDeleteIndicatorProfile = { profileId ->
                    viewModel.handleIntent(DetailViewModel.DetailIntent.DeleteChartIndicatorProfile(profileId))
                },
                onAnalyzeChartWithAi = { isBarChart ->
                    viewModel.handleIntent(
                        DetailViewModel.DetailIntent.AnalyzeChartWithAi(
                            isBarChart = isBarChart,
                            forceRefresh = false
                        )
                    )
                },
                onRequestAiAccess = onRequestAiAccess,
                aiChartSheetContent = { isBarChart, activeTimeframe, onDismiss ->
                    val aiChartAnalysis by viewModel.aiChartAnalysis.collectAsStateWithLifecycle()
                    val aiChartHistory by viewModel.aiChartHistoryToday.collectAsStateWithLifecycle()
                    val selectedHistoryId by viewModel.selectedChartHistoryId.collectAsStateWithLifecycle()
                    val followUpTurns by viewModel.aiChartFollowUps.collectAsStateWithLifecycle()
                    val dayTradeSetupState by viewModel.dayTradeSetupState.collectAsStateWithLifecycle()
                    val macroEnrichmentState by viewModel.macroEnrichmentState.collectAsStateWithLifecycle()
                    val coinIconsBySymbol by viewModel.coinIconsBySymbol.collectAsStateWithLifecycle()
                    val currentActiveIndicatorLabels = remember(
                        activeChartIndicator,
                        isVwapIndicatorEnabled,
                        isVolumeIndicatorEnabled,
                        isRsiIndicatorEnabled,
                        chartIndicatorConfig
                    ) {
                        buildList {
                            when (activeChartIndicator) {
                                ChartOverlayIndicator.MA -> {
                                    val specs = chartIndicatorConfig.maLines.ifEmpty {
                                        ChartIndicatorConfig.defaultMaLines(
                                            chartIndicatorConfig.maShortPeriod,
                                            chartIndicatorConfig.maLongPeriod
                                        )
                                    }
                                    add("MA(${specs.joinToString(",") { it.period.toString() }})")
                                }
                                ChartOverlayIndicator.EMA -> {
                                    val specs = chartIndicatorConfig.emaLines.ifEmpty {
                                        ChartIndicatorConfig.defaultEmaLines(
                                            chartIndicatorConfig.emaShortPeriod,
                                            chartIndicatorConfig.emaLongPeriod
                                        )
                                    }
                                    add("EMA(${specs.joinToString(",") { it.period.toString() }})")
                                }
                                ChartOverlayIndicator.BOLL -> {
                                    val stdStr = String.format(Locale.US, "%.2f", chartIndicatorConfig.bollStdDevMultiplier)
                                        .trimEnd('0')
                                        .trimEnd('.')
                                    add("BOLL(${chartIndicatorConfig.bollPeriod},$stdStr)")
                                }
                                ChartOverlayIndicator.NONE,
                                ChartOverlayIndicator.VWAP,
                                ChartOverlayIndicator.VOL,
                                ChartOverlayIndicator.RSI,
                                ChartOverlayIndicator.WALLS -> Unit
                            }
                            if (isVwapIndicatorEnabled) {
                                val stdStr = String.format(Locale.US, "%.2f", chartIndicatorConfig.vwapStdDevMultiplier)
                                    .trimEnd('0')
                                    .trimEnd('.')
                                add(
                                    if (chartIndicatorConfig.vwapShowBands) {
                                        "VWAP(${chartIndicatorConfig.vwapDays}d,±${stdStr}σ)"
                                    } else {
                                        "VWAP(${chartIndicatorConfig.vwapDays}d)"
                                    }
                                )
                            }
                            if (isVolumeIndicatorEnabled) {
                                val volSpecs = chartIndicatorConfig.volMaLines.ifEmpty {
                                    ChartIndicatorConfig.defaultVolMaLines()
                                }
                                add("VOL(${volSpecs.joinToString(",") { it.period.toString() }})")
                            }
                            if (isRsiIndicatorEnabled) {
                                val rsiSpecs = chartIndicatorConfig.rsiLines.ifEmpty {
                                    ChartIndicatorConfig.defaultRsiLines()
                                }
                                add("RSI(${rsiSpecs.joinToString(",") { it.period.toString() }})")
                            }
                        }
                    }
                    DetailChartAiSheet(
                        coinName = state.coin.name,
                        coinSymbol = state.coin.symbol,
                        timeframeLabel = activeTimeframe,
                        state = aiChartAnalysis,
                        coinImageUrl = state.coin.image,
                        coinIconsBySymbol = coinIconsBySymbol,
                        historyEntries = aiChartHistory,
                        selectedHistoryId = selectedHistoryId,
                        followUpTurns = followUpTurns,
                        dayTradeSetupState = dayTradeSetupState,
                        macroEnrichmentState = macroEnrichmentState,
                        activeIndicatorLabels = currentActiveIndicatorLabels,
                        onSelectHistory = { historyId ->
                            viewModel.handleIntent(
                                DetailViewModel.DetailIntent.SelectChartHistory(historyId)
                            )
                        },
                        onAskFollowUp = { question ->
                            viewModel.handleIntent(
                                DetailViewModel.DetailIntent.AskChartFollowUp(question)
                            )
                        },
                        onEnrichWithMacro = {
                            viewModel.handleIntent(
                                DetailViewModel.DetailIntent.EnrichChartAnalysisWithMacro
                            )
                        },
                        onDismissMacroPrompt = {
                            viewModel.handleIntent(
                                DetailViewModel.DetailIntent.DismissMacroEnrichmentPrompt
                            )
                        },
                        onOpenDayTradeSetup = {
                            viewModel.handleIntent(DetailViewModel.DetailIntent.OpenDayTradeSetup)
                        },
                        onDismissDayTradeSetup = {
                            viewModel.handleIntent(DetailViewModel.DetailIntent.DismissDayTradeSetup)
                        },
                        onDayTradeCapitalChange = { input ->
                            viewModel.handleIntent(
                                DetailViewModel.DetailIntent.UpdateDayTradeCapital(input)
                            )
                        },
                        onDayTradeRiskChange = { input ->
                            viewModel.handleIntent(
                                DetailViewModel.DetailIntent.UpdateDayTradeRisk(input)
                            )
                        },
                        onSelectDayTradeRiskMode = { isPercent ->
                            viewModel.handleIntent(
                                DetailViewModel.DetailIntent.SelectDayTradeRiskMode(isPercent)
                            )
                        },
                        onSelectDayTradeDirection = { isLong ->
                            viewModel.handleIntent(
                                DetailViewModel.DetailIntent.SelectDayTradeDirection(isLong)
                            )
                        },
                        onSubmitDayTrade = {
                            viewModel.handleIntent(DetailViewModel.DetailIntent.SubmitDayTradeAnalysis)
                        },
                        onRetry = {
                            viewModel.handleIntent(
                                DetailViewModel.DetailIntent.AnalyzeChartWithAi(
                                    isBarChart = isBarChart,
                                    forceRefresh = true
                                )
                            )
                        },
                        onDismiss = onDismiss
                    )
                },
                coinAlerts = coinAlerts,
                coinConfluenceAlerts = coinConfluenceAlerts,
                usdToBrlRate = usdToBrlRate,
                onCreatePriceAlert = { direction, targetPrice, frequency ->
                    viewModel.handleIntent(
                        DetailViewModel.DetailIntent.CreatePriceAlert(
                            coinId = id,
                            direction = direction,
                            targetPrice = targetPrice,
                            frequency = frequency
                        )
                    )
                },
                onTogglePriceAlert = { alertId, enabled ->
                    viewModel.handleIntent(DetailViewModel.DetailIntent.TogglePriceAlert(alertId, enabled))
                },
                onDeletePriceAlert = { alertId ->
                    viewModel.handleIntent(DetailViewModel.DetailIntent.DeletePriceAlert(alertId))
                },
                onCreateConfluenceAlert = { submission ->
                    viewModel.handleIntent(
                        DetailViewModel.DetailIntent.CreateConfluenceAlert(
                            coinId = id,
                            tradeType = submission.tradeType,
                            horizon = submission.horizon,
                            condition = submission.condition,
                            targetScore = submission.targetScore,
                            repeatEnabled = submission.repeatEnabled,
                            repeatIntervalMinutes = submission.repeatIntervalMinutes
                        )
                    )
                },
                onToggleConfluenceAlert = { alertId, enabled ->
                    viewModel.handleIntent(DetailViewModel.DetailIntent.ToggleConfluenceAlert(alertId, enabled))
                },
                onDeleteConfluenceAlert = { alertId ->
                    viewModel.handleIntent(DetailViewModel.DetailIntent.DeleteConfluenceAlert(alertId))
                },
                onNavigateToAlerts = {
                    navHostController.navigate(Screen.PriceAlerts)
                },
                onNavigateToPortfolio = onNavigateToPortfolio,
                onNavigateToSimBotPortfolio = onNavigateToSimBotPortfolio,
                onSyncConfluenceSession = { snapshot ->
                    viewModel.handleIntent(
                        DetailViewModel.DetailIntent.SyncConfluenceSession(
                            coinSymbol = state.coin.symbol,
                            snapshot = snapshot
                        )
                    )
                }
            ) { days ->
                viewModel.handleIntent(DetailViewModel.DetailIntent.LoadChart(id, days))
            }
            is DetailViewModel.DetailState.Error -> OnCoinDetailError(
                onBackPress = { navHostController.popBackStack() },
                onRetry = {
                    viewModel.handleIntent(DetailViewModel.DetailIntent.LoadDetail(id))
                    viewModel.handleIntent(DetailViewModel.DetailIntent.LoadChart(id))
                    viewModel.handleIntent(DetailViewModel.DetailIntent.LoadInsights(id))
                }
            )
            else -> {}
        }
        if (whaleUiState.isAiSheetVisible && loadedCoin != null) {
            br.com.terras.app.coins.detail.presentation.whale.WhaleAiAnalysisSheet(
                coinName = loadedCoin.name,
                coinSymbol = loadedCoin.symbol,
                state = whaleUiState.aiState,
                historyEntries = whaleUiState.aiHistory,
                selectedHistoryId = whaleUiState.selectedAiHistoryId,
                onSelectHistory = whaleViewModel::selectAiHistory,
                onRetry = { whaleViewModel.openAiAnalysisSheet(forceRefresh = true) },
                onDismiss = whaleViewModel::dismissAiAnalysisSheet
            )
        }
    }
}

@SuppressLint("UnusedMaterial3ScaffoldPaddingParameter")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OnCoinDetailSuccess(
    state: SuccessDetail,
    chartDetailState: DetailViewModel.DetailState,
    newsState: DetailViewModel.DetailState,
    insightsState: DetailViewModel.DetailState,
    portfolioInsight: CoinPortfolioInsightVO? = null,
    simBotPortfolioInsight: CoinPortfolioInsightVO? = null,
    orderBookState: OrderBookUiState = OrderBookUiState.Hidden,
    orderBookStateFlow: StateFlow<OrderBookUiState>? = null,
    isOrderBookAvailable: Boolean = orderBookState !is OrderBookUiState.Hidden,
    isOrderBookLoading: Boolean = orderBookState is OrderBookUiState.Loading,
    whaleUiState: WhaleAnalysisUiState = WhaleAnalysisUiState(),
    onToggleWhaleSection: () -> Unit = {},
    onSetWhaleExpanded: (Boolean) -> Unit = {},
    onRefreshWhaleSection: () -> Unit = {},
    onSelectWhaleTab: (WhaleAnalysisTab) -> Unit = {},
    onToggleWhaleOrderBookPaused: () -> Unit = {},
    onSelectWhaleOrderBookRefreshInterval: (OrderBookRefreshInterval) -> Unit = {},
    onToggleWhaleTradeTapePaused: () -> Unit = {},
    onSelectWhaleTradeFlowRefreshInterval: (OrderBookRefreshInterval) -> Unit = {},
    onSelectWhaleTradeTapeFilter: (TradeTapeFilter) -> Unit = {},
    isRefreshing: Boolean = false,
    lastUpdatedAtMillis: Long? = null,
    refreshErrorMessage: String? = null,
    onConsumeRefreshError: () -> Unit = {},
    onRefresh: () -> Unit = {},
    onBackPress: () -> Unit,
    onArticleClick: (String) -> Unit,
    onDetailTabSelected: (DetailContentTab) -> Unit = {},
    isFavorite: Boolean = false,
    isRealTimeActive: Boolean = false,
    realTimeConnectionStatus: DetailViewModel.RealTimeConnectionStatus = DetailViewModel.RealTimeConnectionStatus.IDLE,
    isRealTimeAvailable: Boolean = true,
    staleSnapshotTimestampMillis: Long? = null,
    onToggleRealTime: (Boolean) -> Unit = {},
    onToggleFavorite: () -> Unit = {},
    onToggleOrderBook: (Boolean) -> Unit = {},
    onSelectOrderBookMultiplier: (OrderBookMultiplier) -> Unit = {},
    selectedTradingHorizon: TradingHorizon = TradingHorizon.SHORT_TERM,
    onSelectTradingHorizon: (TradingHorizon) -> Unit = {},
    activeChartIndicator: ChartOverlayIndicator = ChartOverlayIndicator.NONE,
    isVwapIndicatorEnabled: Boolean = false,
    isVolumeIndicatorEnabled: Boolean = false,
    isRsiIndicatorEnabled: Boolean = false,
    isWallsIndicatorEnabled: Boolean = false,
    wallsOverlay: ChartLiquidityWallsOverlay? = null,
    chartIndicatorConfig: ChartIndicatorConfig = ChartIndicatorConfig(),
    isIndicatorSettingsVisible: Boolean = false,
    onToggleChartIndicator: (ChartOverlayIndicator) -> Unit = {},
    onOpenIndicatorSettings: () -> Unit = {},
    onDismissIndicatorSettings: () -> Unit = {},
    onApplyIndicatorConfig: (ChartIndicatorConfig) -> Unit = {},
    onResetIndicatorConfig: () -> Unit = {},
    chartIndicatorProfiles: List<ChartIndicatorProfileUiModel> = emptyList(),
    activeIndicatorProfileId: Long? = null,
    isActiveProfileModified: Boolean = false,
    onSelectIndicatorProfile: (Long) -> Unit = {},
    onSaveIndicatorProfile: (String, ChartIndicatorConfig?) -> Unit = { _, _ -> },
    onUpdateActiveIndicatorProfile: (Long, ChartIndicatorConfig?) -> Unit = { _, _ -> },
    onDeleteIndicatorProfile: (Long) -> Unit = {},
    aiChartAnalysisState: AiAnalysisUiState<AiChartAnalysisReport> = AiAnalysisUiState.Idle,
    onAnalyzeChartWithAi: (Boolean) -> Unit = {},
    onRequestAiAccess: (onUnlocked: () -> Unit) -> Unit = { it() },
    aiChartSheetContent: (@Composable (isBarChart: Boolean, activeTimeframe: String, onDismiss: () -> Unit) -> Unit)? = null,
    coinAlerts: List<PriceAlertRecord> = emptyList(),
    coinConfluenceAlerts: List<ConfluenceAlertRecord> = emptyList(),
    usdToBrlRate: Double? = null,
    onCreatePriceAlert: (PriceAlertDirection, Double, ConfluenceAlertFrequency) -> Unit = { _, _, _ -> },
    onTogglePriceAlert: (Long, Boolean) -> Unit = { _, _ -> },
    onDeletePriceAlert: (Long) -> Unit = {},
    onCreateConfluenceAlert: (ConfluenceAlertFormSubmission) -> Unit = {},
    onToggleConfluenceAlert: (Long, Boolean) -> Unit = { _, _ -> },
    onDeleteConfluenceAlert: (Long) -> Unit = {},
    onNavigateToAlerts: () -> Unit = {},
    onNavigateToPortfolio: () -> Unit = {},
    onNavigateToSimBotPortfolio: () -> Unit = {},
    onSyncConfluenceSession: (ConfluenceSessionSnapshot) -> Unit = {},
    simBotAccount: SimBotAccount? = null,
    isSimBotActive: Boolean = false,
    simBotOverlay: SimBotChartOverlay = SimBotChartOverlay(),
    simBotNotifications: kotlinx.coroutines.flow.Flow<SimBotNotificationEvent> = kotlinx.coroutines.flow.emptyFlow(),
    onActivateSimBot: (Double, SimBotRiskProfile) -> Unit = { _, _ -> },
    onPauseSimBot: () -> Unit = {},
    onFeedSimBotSignal: (br.com.terras.app.coins.detail.domain.TradingConfluenceResult) -> Unit = {},
    onOpenSimBotReport: () -> Unit = {},
    selectedDaysOfChart: (Int) -> Unit
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val clipboardManager = LocalClipboardManager.current
    val context = LocalContext.current

    LaunchedEffect(refreshErrorMessage) {
        val message = refreshErrorMessage ?: return@LaunchedEffect
        snackbarHostState.currentSnackbarData?.dismiss()
        snackbarHostState.showSnackbar(message)
        onConsumeRefreshError()
    }

    var isBarChart by remember { mutableStateOf(false) }
    var showAiChartSheet by remember { mutableStateOf(false) }
    var showSimBotSheet by remember { mutableStateOf(false) }
    var showPriceAlertSheet by remember { mutableStateOf(false) }
    var quickAlertInitialMode by remember { mutableStateOf(QuickAlertMode.PRICE) }
    var quickAlertPrefillPrice by remember { mutableStateOf<Double?>(null) }
    var quickAlertPrefillDirection by remember { mutableStateOf<PriceAlertDirection?>(null) }
    var activeHelpTopic by remember { mutableStateOf<AnalysisHelpTopic?>(null) }
    var currentSelectedDays by rememberSaveable { mutableIntStateOf(DaysOfChart.DAY.value) }
    var selectedDetailTab by rememberSaveable(state.coin.symbol) {
        mutableStateOf(DetailContentTab.NEWS)
    }
    val quoteCurrency = LocalActiveQuoteCurrency.current
    val activeCurrency = remember(quoteCurrency) { quoteCurrency.lowercase(Locale.US) }
    val effectiveFxRate = remember(activeCurrency, usdToBrlRate) {
        if (activeCurrency == "brl" && usdToBrlRate != null && usdToBrlRate.isFinite() && usdToBrlRate > 0.0) {
            usdToBrlRate
        } else {
            1.0
        }
    }
    val contentLocale = defaultContentLocale()
    val moneyLocale = remember(activeCurrency, contentLocale) {
        localeForVsCurrency(activeCurrency, contentLocale)
    }
    val displayPrice: (Double) -> String = remember(effectiveFxRate, moneyLocale) {
        { usdPrice -> (usdPrice * effectiveFxRate).formatLivePrice(moneyLocale) }
    }
    val displayedHeroPrice = remember(state.coin.rawPrice, state.coin.price, effectiveFxRate, moneyLocale) {
        if (state.coin.rawPrice.isFinite() && state.coin.rawPrice > 0.0) {
            (state.coin.rawPrice * effectiveFxRate).formatLivePrice(moneyLocale)
        } else {
            state.coin.price
        }
    }
    val displayedMarketDataList = remember(
        state.coin.rawMarketData,
        state.coin.marketDataList,
        effectiveFxRate,
        moneyLocale,
        contentLocale
    ) {
        val raw = state.coin.rawMarketData
        if (raw != null) {
            DetailMapperImpl.buildMarketDataList(
                raw = raw,
                fxRate = effectiveFxRate,
                moneyLocale = moneyLocale,
                contentLocale = contentLocale
            )
        } else {
            state.coin.marketDataList
        }
    }

    val confluenceTracker = remember(state.coin.symbol) { ConfluenceTimelineTracker() }
    val confluenceInput = remember(
        selectedTradingHorizon,
        chartDetailState,
        whaleUiState.orderBookWalls,
        whaleUiState.isOrderBookWallsLoading,
        whaleUiState.isOrderBookUnavailable,
        isOrderBookAvailable,
        isOrderBookLoading,
        whaleUiState.tradeFlow,
        whaleUiState.exchangeFlow,
        whaleUiState.hasLoadedOnce,
        whaleUiState.isLoading,
        whaleUiState.supportedNetworks,
        state.coin.rawPrice,
        state.coin.priceChangePercentageList,
        state.coin.extraPriceChangePercentageList,
        state.coin.sentiment
    ) {
        val chartPoints = (chartDetailState as? SuccessChart)?.chart?.chartData.orEmpty()
        val isObUnavailable = whaleUiState.isOrderBookUnavailable || !isOrderBookAvailable
        val isObLoading = !isObUnavailable &&
            (whaleUiState.orderBookWalls == null || whaleUiState.isOrderBookWallsLoading || isOrderBookLoading)
        TradingConfluenceInput(
            horizon = selectedTradingHorizon,
            chartPrices = chartPoints.map { it.y },
            chartVolumes = chartPoints.map { it.volume },
            isChartLoading = chartDetailState is Loading,
            orderBookWalls = whaleUiState.orderBookWalls,
            isOrderBookLoading = isObLoading,
            isOrderBookUnavailable = isObUnavailable,
            exchangeFlow = whaleUiState.exchangeFlow,
            hasLoadedWhaleData = whaleUiState.hasLoadedOnce,
            isWhaleLoading = whaleUiState.isLoading,
            supportedNetworks = whaleUiState.supportedNetworks,
            coinDetail = state.coin,
            chartHighs = chartPoints.map { it.high },
            chartLows = chartPoints.map { it.low },
            chartTimestamps = chartPoints.map { it.timestampMillis },
            tradeFlow = whaleUiState.tradeFlow,
            spotPrice = state.coin.rawPrice
        )
    }
    val confluenceSession = remember(confluenceTracker, confluenceInput) {
        confluenceTracker.process(confluenceInput)
    }
    val confluenceResult = confluenceSession.currentResult
    val timelineEvents = confluenceSession.timelineEvents

    LaunchedEffect(state.coin.symbol, confluenceSession) {
        onSyncConfluenceSession(confluenceSession)
    }

    LaunchedEffect(isSimBotActive, state.coin.rawPrice, confluenceResult.score, confluenceResult.verdict, confluenceResult.entryPlan.setups) {
        if (isSimBotActive && state.coin.rawPrice > 0.0 && !confluenceResult.isLoadingInitial) {
            onFeedSimBotSignal(confluenceResult)
        }
    }

    LaunchedEffect(simBotNotifications) {
        simBotNotifications.collect { event ->
            val msg = when (event) {
                is SimBotNotificationEvent.TradeArmed -> context.getString(
                    R.string.simbot_snackbar_trade_armed,
                    event.symbol.uppercase(Locale.US),
                    event.direction.name,
                    event.entryPrice.formatLivePrice(moneyLocale)
                )
                is SimBotNotificationEvent.TradeReplaced -> context.getString(
                    R.string.simbot_snackbar_trade_replaced,
                    event.symbol.uppercase(Locale.US),
                    event.direction.name,
                    event.oldEntryPrice.formatLivePrice(moneyLocale),
                    event.newEntryPrice.formatLivePrice(moneyLocale)
                )
                is SimBotNotificationEvent.TradeOpened -> context.getString(
                    R.string.simbot_snackbar_trade_opened,
                    event.symbol.uppercase(Locale.US),
                    event.direction.name,
                    event.entryPrice.formatLivePrice(moneyLocale)
                )
                is SimBotNotificationEvent.TradeTp1Hit -> context.getString(
                    R.string.simbot_snackbar_trade_tp1,
                    event.symbol.uppercase(Locale.US),
                    event.price.formatLivePrice(moneyLocale)
                )
                is SimBotNotificationEvent.TradeClosed -> context.getString(
                    R.string.simbot_snackbar_trade_closed,
                    event.symbol.uppercase(Locale.US),
                    event.reason.name,
                    String.format(Locale.US, "%+.2f USD", event.pnlUsd)
                )
                SimBotNotificationEvent.BotPausedOnAppClose ->
                    context.getString(R.string.simbot_snackbar_paused_app_closed)
            }
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(msg)
        }
    }

    LaunchedEffect(selectedDetailTab, isOrderBookAvailable) {
        val isAnalysisTab = selectedDetailTab == DetailContentTab.ANALYSIS
        onSetWhaleExpanded(isAnalysisTab)
        onToggleOrderBook(isAnalysisTab && isOrderBookAvailable)
    }

    LaunchedEffect(chartDetailState) {
        if (chartDetailState is SuccessChart) {
            currentSelectedDays = chartDetailState.days
        }
    }

    var selectedTradeMarker by remember(state.coin.symbol, currentSelectedDays, isBarChart) {
        mutableStateOf<ChartTradeMarkerVO?>(null)
    }
    LaunchedEffect(portfolioInsight?.tradeMarkers) {
        val selectedId = selectedTradeMarker?.transactionId ?: return@LaunchedEffect
        val markers = portfolioInsight?.tradeMarkers.orEmpty()
        if (markers.none { it.transactionId == selectedId }) {
            selectedTradeMarker = null
        }
    }
    var selectedCandleIndex by remember(isBarChart, currentSelectedDays, state.coin.symbol) {
        mutableStateOf<Int?>(null)
    }
    val volume24h = remember(displayedMarketDataList) {
        displayedMarketDataList
            .firstOrNull { it.first == "Trading Volume 24h" }
            ?.second
            ?.takeIf { it.isNotBlank() }
            ?: "-"
    }
    val highPrice24h = remember(displayedMarketDataList) {
        displayedMarketDataList
            .firstOrNull { it.first == "Highest Price 24h" }
            ?.second
            ?.takeIf { it.isNotBlank() }
            ?: "-"
    }
    val lowPrice24h = remember(displayedMarketDataList) {
        displayedMarketDataList
            .firstOrNull { it.first == "Lowest Price 24h" }
            ?.second
            ?.takeIf { it.isNotBlank() }
            ?: "-"
    }
    val change24h = remember(state.coin.priceChangePercentageList) {
        state.coin.priceChangePercentageList.firstOrNull()?.priceChangeValue.orEmpty()
    }
    val referencePrice = remember(chartDetailState, displayedHeroPrice, effectiveFxRate, moneyLocale) {
        val firstPoint = (chartDetailState as? SuccessChart)?.chart?.chartData?.firstOrNull()
        when {
            firstPoint != null && firstPoint.y.isFinite() && firstPoint.y > 0.0 ->
                (firstPoint.y * effectiveFxRate).formatLivePrice(moneyLocale)
            firstPoint != null && !firstPoint.yLabel.isNullOrBlank() -> firstPoint.yLabel.orEmpty()
            else -> displayedHeroPrice
        }
    }

    BackHandler(onBack = onBackPress)
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState)
        },
        topBar = {
        TopAppBar(
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GlideImage(
                        model = state.coin.image,
                        contentDescription = state.coin.name,
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                    )
                    Text(
                        text = "${state.coin.symbol.uppercase()}/$quoteCurrency",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.surface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (state.coin.marketCapRank.isNotBlank()) {
                        Text(
                            text = "#${state.coin.marketCapRank}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.background,
                navigationIconContentColor = MaterialTheme.colorScheme.surface,
                actionIconContentColor = MaterialTheme.colorScheme.inversePrimary
            ),
            navigationIcon = {
                IconButton(
                    onClick = onBackPress,
                    modifier = Modifier.testTag("back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.action_back)
                    )
                }
            },
            actions = {
                val addedFavoriteText = stringResource(
                    R.string.detail_added_favorite,
                    state.coin.symbol.uppercase()
                )
                val removedFavoriteText = stringResource(
                    R.string.detail_removed_favorite,
                    state.coin.symbol.uppercase()
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    SimBotTopBarButton(
                        isActive = isSimBotActive,
                        onClick = {
                            if (isSimBotActive) {
                                onNavigateToSimBotPortfolio()
                            } else {
                                showSimBotSheet = true
                            }
                        }
                    )

                    AnimatedAiButton(
                        onClick = {
                            onRequestAiAccess {
                                showAiChartSheet = true
                                onAnalyzeChartWithAi(isBarChart)
                            }
                        },
                        testTag = "detail_ai_chart_button"
                    )

                    AnimatedFavoriteButton(
                        isFavorite = isFavorite,
                        onToggle = {
                            val willFavorite = !isFavorite
                            onToggleFavorite()
                            coroutineScope.launch {
                                snackbarHostState.currentSnackbarData?.dismiss()
                                snackbarHostState.showSnackbar(
                                    if (willFavorite) addedFavoriteText else removedFavoriteText
                                )
                            }
                        },
                        testTag = "favorite_button"
                    )

                    DetailAlertBellButton(
                        hasActiveAlerts = coinAlerts.any { it.isEnabled } || coinConfluenceAlerts.any { it.isEnabled },
                        onClick = {
                            quickAlertPrefillPrice = null
                            quickAlertPrefillDirection = null
                            quickAlertInitialMode = QuickAlertMode.PRICE
                            showPriceAlertSheet = true
                        }
                    )
                }
            }
        )
    }) { innerPadding ->
        val updatedTimeLabel = remember(lastUpdatedAtMillis, isRealTimeActive) {
            lastUpdatedAtMillis?.let { millis ->
                formatDetailTimestamp(millis = millis, includeSeconds = isRealTimeActive)
            }
        }
        PullToRefreshWrapper(
            isRefreshing = isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding()),
            indicatorTestTag = "detail_pull_to_refresh"
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(
                        top = 4.dp,
                        bottom = innerPadding.calculateBottomPadding() + AppBottomSpacing.BottomActionPadding
                    ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (staleSnapshotTimestampMillis != null) {
                        StaleCacheBanner(
                            staleTimestampMillis = staleSnapshotTimestampMillis,
                            onRetry = onRefresh,
                            modifier = Modifier.padding(horizontal = 18.dp)
                        )
                    }

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        HeroPriceDisplay(
                            symbol = state.coin.symbol,
                            name = state.coin.name,
                            rawPrice = state.coin.rawPrice,
                            effectiveFxRate = effectiveFxRate,
                            displayedHeroPrice = displayedHeroPrice
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = referencePrice,
                                        style = MaterialTheme.typography.bodySmall.asMoneyStyle(),
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (change24h.isNotBlank()) {
                                        OdometerText(
                                            text = "($change24h)",
                                            animateChanges = true,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = state.coin.trendColor.textColor
                                        )
                                    }
                                }
                                val statusSlotHeight = with(LocalDensity.current) { 22.sp.toDp() }.coerceAtLeast(24.dp)
                                val statusDisplayState = if (isRealTimeAvailable && isRealTimeActive) {
                                    realTimeConnectionStatus
                                } else {
                                    null
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(statusSlotHeight),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    AnimatedContent(
                                        targetState = statusDisplayState,
                                        contentAlignment = Alignment.CenterStart,
                                        transitionSpec = {
                                            fadeIn(
                                                animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing)
                                            ).togetherWith(
                                                fadeOut(
                                                    animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing)
                                                )
                                            ).using(null)
                                        },
                                        label = "detailStatusBadgeTransition"
                                    ) { activeStatus ->
                                        if (activeStatus != null) {
                                            LivePulseBadge(
                                                connectionStatus = activeStatus,
                                                updatedTimeLabel = updatedTimeLabel,
                                                modifier = Modifier.testTag("detail_live_badge")
                                            )
                                        } else if (updatedTimeLabel != null) {
                                            Text(
                                                text = stringResource(R.string.detail_updated_at, updatedTimeLabel),
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontFeatureSettings = "tnum"
                                                ),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                ChartHeaderStatRow(label = stringResource(R.string.detail_header_vol_24h), value = volume24h)
                                ChartHeaderStatRow(label = stringResource(R.string.detail_header_high_price), value = highPrice24h)
                                ChartHeaderStatRow(label = stringResource(R.string.detail_header_low_price), value = lowPrice24h)
                            }
                        }
                    }

                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 18.dp),
                    thickness = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant
                )

                var isMoreTimeframesExpanded by rememberSaveable { mutableStateOf(false) }
                val primaryTimeframes = DaysOfChart.primaryEntries
                val secondaryTimeframes = DaysOfChart.secondaryEntries

                Column(
                    modifier = Modifier.fillMaxWidth()
                ) {
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp)
                    ) {
                        val effectiveRealTimeActive = isRealTimeAvailable && isRealTimeActive
                        val totalPeriodButtons = primaryTimeframes.size + if (isRealTimeAvailable) 2 else 1
                        val totalButtons = totalPeriodButtons + 3
                        val spacingBetweenButtons = 4.dp
                        val minGroupGap = 6.dp
                        val extraLiveChipWidth = if (isRealTimeAvailable) 10.dp else 0.dp
                        val totalOverhead = (spacingBetweenButtons * (totalPeriodButtons - 1)) +
                            (spacingBetweenButtons * 2) +
                            minGroupGap +
                            extraLiveChipWidth
                        val buttonWidth = ((maxWidth - totalOverhead) / totalButtons)
                            .coerceIn(26.dp, 36.dp)
                        val rtChipWidth = (buttonWidth + extraLiveChipWidth).coerceIn(38.dp, 50.dp)
                        val activeChipTextColor = if (MaterialTheme.colorScheme.scrim.luminance() > 0.4f) {
                            Color(0xFF052E16)
                        } else {
                            Color.White
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(spacingBetweenButtons),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (isRealTimeAvailable) {
                                    RealTimePeriodChip(
                                        isActive = effectiveRealTimeActive,
                                        width = rtChipWidth,
                                        height = 32.dp,
                                        onClick = {
                                            isMoreTimeframesExpanded = false
                                            onToggleRealTime(!isRealTimeActive)
                                        },
                                        modifier = Modifier.testTag("detail_rt_toggle_button")
                                    )
                                }

                                SegmentedControl(
                                    items = primaryTimeframes.map { day -> day.text },
                                    defaultSelectedItemIndex = primaryTimeframes.indexOfFirst {
                                        it.value == currentSelectedDays
                                    },
                                    size = SegmentedControlSize.SMALL,
                                    useFixedWidth = true,
                                    itemWidth = buttonWidth,
                                    itemSpacing = spacingBetweenButtons,
                                    chipHorizontalPadding = 0.dp
                                ) { index ->
                                    val selected = primaryTimeframes[index].value
                                    isMoreTimeframesExpanded = false
                                    currentSelectedDays = selected
                                    selectedDaysOfChart(selected)
                                }

                                TimeframeSpinnerButton(
                                    secondaryTimeframes = secondaryTimeframes,
                                    currentSelectedDays = currentSelectedDays,
                                    isExpanded = isMoreTimeframesExpanded,
                                    onExpandedChange = { isMoreTimeframesExpanded = it },
                                    onSelectTimeframe = { timeframe ->
                                        isMoreTimeframesExpanded = false
                                        currentSelectedDays = timeframe.value
                                        selectedDaysOfChart(timeframe.value)
                                    },
                                    buttonWidth = buttonWidth,
                                    activeChipTextColor = activeChipTextColor,
                                    isRealTimeActive = effectiveRealTimeActive
                                )
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(spacingBetweenButtons),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val inactiveToggleBg = MaterialTheme.colorScheme.tertiary
                                val toggleShape = RoundedCornerShape(8.dp)

                                Box(
                                    modifier = Modifier
                                        .width(buttonWidth)
                                        .heightIn(min = 48.dp)
                                        .testTag("chart_type_bar_button")
                                        .clickable { isBarChart = true },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(width = buttonWidth, height = 32.dp)
                                            .clip(toggleShape)
                                            .background(
                                                if (isBarChart) MaterialTheme.colorScheme.scrim else inactiveToggleBg
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            painter = painterResource(id = R.drawable.ic_candlestick_chart_24dp),
                                            contentDescription = stringResource(R.string.detail_bar_chart_cd),
                                            tint = if (isBarChart) activeChipTextColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }

                                Box(
                                    modifier = Modifier
                                        .width(buttonWidth)
                                        .heightIn(min = 48.dp)
                                        .testTag("chart_type_line_button")
                                        .clickable { isBarChart = false },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(width = buttonWidth, height = 32.dp)
                                            .clip(toggleShape)
                                            .background(
                                                if (!isBarChart) MaterialTheme.colorScheme.scrim else inactiveToggleBg
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            painter = painterResource(id = R.drawable.ic_show_chart_24dp),
                                            contentDescription = stringResource(R.string.detail_line_chart_cd),
                                            tint = if (!isBarChart) activeChipTextColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }

                                IndicatorSpinnerButton(
                                    activeChartIndicator = activeChartIndicator,
                                    isVwapIndicatorEnabled = isVwapIndicatorEnabled,
                                    isVolumeIndicatorEnabled = isVolumeIndicatorEnabled,
                                    isRsiIndicatorEnabled = isRsiIndicatorEnabled,
                                    isWallsIndicatorEnabled = isWallsIndicatorEnabled,
                                    isRealTimeAvailable = isRealTimeAvailable,
                                    buttonWidth = buttonWidth,
                                    activeChipTextColor = activeChipTextColor,
                                    onOpenIndicatorSettings = {
                                        isMoreTimeframesExpanded = false
                                        onOpenIndicatorSettings()
                                    },
                                    onToggleChartIndicator = { indicator ->
                                        isMoreTimeframesExpanded = false
                                        onToggleChartIndicator(indicator)
                                    }
                                )
                            }
                        }
                    }
                }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    AnimatedContent(
                        targetState = chartDetailState,
                        contentKey = { chartState ->
                            when (chartState) {
                                is SuccessChart -> "chart_success_${chartState.days}"
                                is Loading -> "chart_loading"
                                else -> "chart_other"
                            }
                        },
                        transitionSpec = {
                            fadeIn(
                                animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing)
                            ).togetherWith(
                                fadeOut(
                                    animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing)
                                )
                            )
                        },
                        label = "detailChartStateTransition"
                    ) { currentChartState ->
                        when (currentChartState) {
                            is SuccessChart -> {
                                val chartData = currentChartState.chart.chartData
                                val targetCandleCount = remember(currentChartState.days) {
                                    DaysOfChart.resolveTargetCandleCount(currentChartState.days)
                                }
                                val candleIntervalMs = remember(currentChartState.days) {
                                    DaysOfChart.resolveCandleIntervalMs(currentChartState.days)
                                }
                                val candles = remember(chartData, isBarChart, targetCandleCount, candleIntervalMs) {
                                    if (isBarChart) {
                                        chartData.toCandlePoints(
                                            targetCount = targetCandleCount,
                                            candleIntervalMs = candleIntervalMs
                                        )
                                    } else {
                                        emptyList()
                                    }
                                }
                                val indicatorOverlay = remember(
                                    chartData,
                                    candles,
                                    isBarChart,
                                    activeChartIndicator,
                                    chartIndicatorConfig
                                ) {
                                    if (activeChartIndicator == ChartOverlayIndicator.NONE) {
                                        null
                                    } else {
                                        val seriesPrices = if (isBarChart) {
                                            candles.map { it.close }
                                        } else {
                                            chartData.map { it.y }
                                        }
                                        ChartTechnicalIndicatorCalculator.calculate(
                                            prices = seriesPrices,
                                            indicator = activeChartIndicator,
                                            config = chartIndicatorConfig
                                        )
                                    }
                                }

                                val vwapOverlay = remember(
                                    chartData,
                                    candles,
                                    isBarChart,
                                    isVwapIndicatorEnabled,
                                    chartIndicatorConfig
                                ) {
                                    if (!isVwapIndicatorEnabled) {
                                        null
                                    } else if (isBarChart) {
                                        ChartTechnicalIndicatorCalculator.calculateVwap(
                                            prices = candles.map { it.close },
                                            volumes = candles.map { it.volume },
                                            config = chartIndicatorConfig,
                                            highs = candles.map { it.high },
                                            lows = candles.map { it.low },
                                            timestamps = candles.map {
                                                it.endTimestampMillis.takeIf { ts -> ts > 0L } ?: it.startTimestampMillis
                                            }
                                        )
                                    } else {
                                        val volumes = ChartTechnicalIndicatorCalculator.normalizeVolumeSeries(
                                            volumes = chartData.map { it.volume },
                                            prices = chartData.map { it.y }
                                        )
                                        ChartTechnicalIndicatorCalculator.calculateVwap(
                                            prices = chartData.map { it.y },
                                            volumes = volumes,
                                            config = chartIndicatorConfig,
                                            timestamps = chartData.map { it.timestampMillis }
                                        )
                                    }
                                }

                                val volumeOverlay = remember(
                                    chartData,
                                    candles,
                                    isBarChart,
                                    isVolumeIndicatorEnabled,
                                    chartIndicatorConfig
                                ) {
                                    if (!isVolumeIndicatorEnabled) {
                                        null
                                    } else if (isBarChart) {
                                        ChartTechnicalIndicatorCalculator.calculateVolume(
                                            volumes = candles.map { it.volume },
                                            isUpFlags = candles.map { it.isUp },
                                            config = chartIndicatorConfig
                                        )
                                    } else {
                                        val volumes = ChartTechnicalIndicatorCalculator.normalizeVolumeSeries(
                                            volumes = chartData.map { it.volume },
                                            prices = chartData.map { it.y }
                                        )
                                        val isUpFlags = chartData.mapIndexed { idx, dp ->
                                            val prevY = chartData.getOrNull(idx - 1)?.y ?: dp.y
                                            dp.y >= prevY
                                        }
                                        ChartTechnicalIndicatorCalculator.calculateVolume(
                                            volumes = volumes,
                                            isUpFlags = isUpFlags,
                                            config = chartIndicatorConfig
                                        )
                                    }
                                }

                                val rsiOverlay = remember(
                                    chartData,
                                    candles,
                                    isBarChart,
                                    isRsiIndicatorEnabled,
                                    chartIndicatorConfig
                                ) {
                                    if (!isRsiIndicatorEnabled) {
                                        null
                                    } else {
                                        val seriesPrices = if (isBarChart) {
                                            candles.map { it.close }
                                        } else {
                                            chartData.map { it.y }
                                        }
                                        ChartTechnicalIndicatorCalculator.calculateRsi(
                                            prices = seriesPrices,
                                            config = chartIndicatorConfig
                                        )
                                    }
                                }

                                Column(
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    ChartIndicatorReadoutStrip(
                                        overlayData = indicatorOverlay,
                                        inspectedIndex = if (isBarChart) selectedCandleIndex else null,
                                        vwapData = vwapOverlay,
                                        volumeData = volumeOverlay,
                                        rsiData = rsiOverlay,
                                        wallsData = wallsOverlay,
                                        fxRate = effectiveFxRate,
                                        priceLocale = moneyLocale,
                                        vsCurrency = activeCurrency,
                                        modifier = Modifier.padding(
                                            bottom = if (
                                                indicatorOverlay != null ||
                                                vwapOverlay != null ||
                                                volumeOverlay != null ||
                                                rsiOverlay != null ||
                                                wallsOverlay != null
                                            ) 4.dp else 0.dp
                                        )
                                    )

                                    val chartMarkers = portfolioInsight?.tradeMarkers.orEmpty()
                                    val activeSubPanesCount = (if (isVolumeIndicatorEnabled) 1 else 0) +
                                        (if (isRsiIndicatorEnabled) 1 else 0)
                                    val targetChartHeight = when (activeSubPanesCount) {
                                        2 -> DETAIL_CHART_HEIGHT_TWO_PANES
                                        1 -> DETAIL_CHART_HEIGHT_ONE_PANE
                                        else -> DETAIL_CHART_HEIGHT_BASE
                                    }
                                    val chartHeight by animateDpAsState(
                                        targetValue = targetChartHeight,
                                        animationSpec = tween(durationMillis = 340, easing = FastOutSlowInEasing),
                                        label = "detailChartSubPanesHeight"
                                    )
                                    val liveModeActive = isRealTimeAvailable && isRealTimeActive
                                    val chartMinPriceUsd = remember(chartData, simBotOverlay.activeTrade) {
                                        val dataMin = chartData.minOfOrNull { it.low ?: it.y } ?: 0.0
                                        val planMin = simBotOverlay.activeTrade?.let {
                                            if (it.status.isPositionOpen) {
                                                val entryPrice = if (it.avgEntryPrice > 0.0) it.avgEntryPrice else it.entryTriggerPrice
                                                if (it.tp1Hit) {
                                                    minOf(it.currentStopLossPrice, entryPrice, it.target2Price)
                                                } else {
                                                    minOf(it.currentStopLossPrice, entryPrice, it.target1Price, it.target2Price)
                                                }
                                            } else {
                                                it.entryTriggerPrice
                                            }
                                        }
                                        if (planMin != null && planMin > 0.0) minOf(dataMin, planMin) else dataMin
                                    }
                                    val chartMaxPriceUsd = remember(chartData, simBotOverlay.activeTrade) {
                                        val dataMax = chartData.maxOfOrNull { it.high ?: it.y } ?: 0.0
                                        val planMax = simBotOverlay.activeTrade?.let {
                                            if (it.status.isPositionOpen) {
                                                val entryPrice = if (it.avgEntryPrice > 0.0) it.avgEntryPrice else it.entryTriggerPrice
                                                if (it.tp1Hit) {
                                                    maxOf(it.currentStopLossPrice, entryPrice, it.target2Price)
                                                } else {
                                                    maxOf(it.currentStopLossPrice, entryPrice, it.target1Price, it.target2Price)
                                                }
                                            } else {
                                                it.entryTriggerPrice
                                            }
                                        }
                                        if (planMax != null && planMax > 0.0) maxOf(dataMax, planMax) else dataMax
                                    }
                                    val hasSimBotVisuals = simBotOverlay.activeTrade != null || simBotOverlay.markers.isNotEmpty()
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(chartHeight)
                                    ) {
                                        if (isBarChart) {
                                            BarChartCompose(
                                                modifier = Modifier.fillMaxSize(),
                                                data = chartData,
                                                coinInfo = state.coin,
                                                selectedDays = currentChartState.days,
                                                showHighLowCallouts = true,
                                                pointFillColor = MaterialTheme.colorScheme.background,
                                                tradeMarkers = chartMarkers,
                                                selectedMarkerId = selectedTradeMarker?.transactionId,
                                                onMarkerClick = { selectedTradeMarker = it },
                                                candlesOverride = candles,
                                                indicatorOverlay = indicatorOverlay,
                                                vwapOverlay = vwapOverlay,
                                                volumeOverlay = volumeOverlay,
                                                rsiOverlay = rsiOverlay,
                                                wallsOverlay = wallsOverlay,
                                                onSelectedCandleIndexChange = { selectedCandleIndex = it },
                                                isLive = liveModeActive,
                                                fxRate = effectiveFxRate,
                                                priceLocale = moneyLocale,
                                                vsCurrency = activeCurrency
                                            )
                                        } else {
                                            LineChartCompose(
                                                modifier = Modifier.fillMaxSize(),
                                                data = chartData,
                                                graphColor = MaterialTheme.colorScheme.scrim,
                                                showDashedLine = false,
                                                showYLabels = true,
                                                showHighLowCallouts = true,
                                                pointFillColor = MaterialTheme.colorScheme.background,
                                                tradeMarkers = chartMarkers,
                                                selectedMarkerId = selectedTradeMarker?.transactionId,
                                                onMarkerClick = { selectedTradeMarker = it },
                                                indicatorOverlay = indicatorOverlay,
                                                vwapOverlay = vwapOverlay,
                                                volumeOverlay = volumeOverlay,
                                                rsiOverlay = rsiOverlay,
                                                wallsOverlay = wallsOverlay,
                                                selectedDays = currentChartState.days,
                                                coinSymbol = state.coin.symbol,
                                                isLive = liveModeActive,
                                                fxRate = effectiveFxRate,
                                                priceLocale = moneyLocale,
                                                vsCurrency = activeCurrency
                                            )
                                        }
                                        if (hasSimBotVisuals) {
                                            SimBotChartOverlayView(
                                                overlay = simBotOverlay,
                                                minChartPrice = chartMinPriceUsd,
                                                maxChartPrice = chartMaxPriceUsd,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        }
                                    }
                                }
                            }
                            is Loading -> {
                                DetailChartSkeleton(
                                    showControlsPlaceholder = false,
                                    isVolumeEnabled = isVolumeIndicatorEnabled,
                                    isRsiEnabled = isRsiIndicatorEnabled
                                )
                            }
                            else -> {}
                        }
                    }

                    val activeSuccessChart = chartDetailState as? SuccessChart
                    val chartMarkers = portfolioInsight?.tradeMarkers.orEmpty()
                    if (activeSuccessChart != null &&
                        chartMarkers.isNotEmpty() &&
                        activeSuccessChart.chart.chartData.size >= 2
                    ) {
                        val chartData = activeSuccessChart.chart.chartData
                        ChartTradeMarkersFooter(
                            markers = chartMarkers,
                            minChartTimestampMillis = chartData.first().timestampMillis,
                            maxChartTimestampMillis = chartData.last().timestampMillis,
                            selectedMarker = selectedTradeMarker,
                            onSelectMarker = { selectedTradeMarker = it }
                        )
                    }
                }
            }

            val hasRealInsight = portfolioInsight != null
            val hasBotInsight = simBotPortfolioInsight != null
            if (hasRealInsight || hasBotInsight) {
                var selectedSimPortfolio by rememberSaveable(state.coin.symbol, isSimBotActive) {
                    mutableStateOf(isSimBotActive)
                }
                val showingSimulated = when {
                    hasRealInsight && hasBotInsight -> selectedSimPortfolio
                    hasBotInsight -> true
                    else -> false
                }
                val activeInsight = if (showingSimulated) simBotPortfolioInsight else portfolioInsight
                if (activeInsight != null) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 18.dp),
                        thickness = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant
                    )

                    CoinPortfolioSummaryCard(
                        insight = activeInsight,
                        isSimulated = showingSimulated,
                        showModeToggle = hasRealInsight && hasBotInsight,
                        onSelectSimulated = { selectedSimPortfolio = it },
                        onNavigateToPortfolio = {
                            if (showingSimulated) {
                                onNavigateToSimBotPortfolio()
                            } else {
                                onNavigateToPortfolio()
                            }
                        }
                    )
                }
            }

            DetailContentTabBar(
                selectedTab = selectedDetailTab,
                onSelectTab = { tab ->
                    if (tab != selectedDetailTab) {
                        selectedDetailTab = tab
                        onDetailTabSelected(tab)
                    }
                }
            )

            val hasPeriodChanges = state.coin.priceChangePercentageList.isNotEmpty() ||
                state.coin.extraPriceChangePercentageList.isNotEmpty()
            val aboutMarketData = remember(displayedMarketDataList) {
                displayedMarketDataList.filterNot { (key, _) ->
                    key == "Trading Volume 24h" ||
                        key == "Highest Price 24h" ||
                        key == "Lowest Price 24h"
                }
            }

            when (selectedDetailTab) {
                    DetailContentTab.MARKET -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("detail_tab_content_market"),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            if (aboutMarketData.isNotEmpty()) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 18.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Info,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.scrim,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Text(
                                            text = stringResource(R.string.detail_section_market_data),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.surface
                                        )
                                    }

                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        aboutMarketData.forEach { pair ->
                                            SectionInfoItem(
                                                name = localizedMarketDataLabel(pair.first),
                                                value = pair.second,
                                                showDivider = false,
                                                verticalPadding = 0.dp,
                                                valueColor = state.coin.marketDataTrends[pair.first]?.textColor
                                                    ?: MaterialTheme.colorScheme.surface,
                                                isMonetary = isMonetaryMarketDataKey(pair.first)
                                            )
                                        }
                                    }
                                }
                            }

                            if (state.coin.tickers.isNotEmpty()) {
                                if (aboutMarketData.isNotEmpty()) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(horizontal = 18.dp),
                                        thickness = 1.dp,
                                        color = MaterialTheme.colorScheme.outlineVariant
                                    )
                                }

                                WhereToTradeSection(
                                    tickers = state.coin.tickers,
                                    onTickerClick = onArticleClick,
                                    fxRate = effectiveFxRate,
                                    priceLocale = moneyLocale
                                )
                            }
                        }
                    }

                    DetailContentTab.ANALYSIS -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("detail_tab_content_analysis"),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            if (hasPeriodChanges) {
                                PriceChangePeriodStrip(
                                    primaryPeriods = state.coin.priceChangePercentageList,
                                    extraPeriods = state.coin.extraPriceChangePercentageList,
                                    onHelpClick = { activeHelpTopic = it }
                                )

                                HorizontalDivider(
                                    modifier = Modifier.padding(horizontal = 18.dp),
                                    thickness = 1.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant
                                )
                            }

                            val activeTimeframeLabel = remember(currentSelectedDays) {
                                DaysOfChart.entries.firstOrNull { it.value == currentSelectedDays }?.text
                                    ?: "${currentSelectedDays}D"
                            }
                            TradingConfluenceSection(
                                result = confluenceResult,
                                onHelpClick = { activeHelpTopic = it },
                                priceFormatter = displayPrice,
                                fxRate = effectiveFxRate,
                                vsCurrency = activeCurrency,
                                timelineEvents = timelineEvents,
                                scoreHistory = confluenceSession.scoreHistory,
                                timeframeLabel = activeTimeframeLabel
                            )

                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 18.dp),
                                thickness = 1.dp,
                                color = MaterialTheme.colorScheme.outlineVariant
                            )

                            state.coin.sentiment?.let { sentiment ->
                                CommunitySentimentSection(
                                    sentiment = sentiment,
                                    onHelpClick = { activeHelpTopic = it }
                                )

                                HorizontalDivider(
                                    modifier = Modifier.padding(horizontal = 18.dp),
                                    thickness = 1.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant
                                )
                            }

                            WhaleAnalysisSection(
                                state = whaleUiState,
                                onToggleExpand = onToggleWhaleSection,
                                onRefresh = onRefreshWhaleSection,
                                onSelectTab = onSelectWhaleTab,
                                onToggleOrderBookPaused = onToggleWhaleOrderBookPaused,
                                onSelectOrderBookRefreshInterval = onSelectWhaleOrderBookRefreshInterval,
                                onToggleTradeTapePaused = onToggleWhaleTradeTapePaused,
                                onSelectTradeFlowRefreshInterval = onSelectWhaleTradeFlowRefreshInterval,
                                onSelectTradeTapeFilter = onSelectWhaleTradeTapeFilter,
                                orderBookState = orderBookState,
                                orderBookStateFlow = orderBookStateFlow,
                                onSelectOrderBookMultiplier = onSelectOrderBookMultiplier,
                                onHelpClick = { activeHelpTopic = it },
                                embeddedInTab = true,
                                fxRate = effectiveFxRate,
                                priceLocale = moneyLocale,
                                vsCurrency = activeCurrency
                            )
                        }
                    }

                    DetailContentTab.NEWS -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("detail_tab_content_news"),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            // CoinGecko Insights Section
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp)
                                    .testTag("coin_insights_section"),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        painter = painterResource(id = R.drawable.ic_show_chart_24dp),
                                        contentDescription = "Insights",
                                        tint = MaterialTheme.colorScheme.scrim,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.detail_section_insights),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.surface
                                    )
                                }

                                AnimatedContent(
                                    targetState = insightsState,
                                    contentKey = { current ->
                                        when (current) {
                                            is SuccessInsights -> "insights_success"
                                            is InsightsError -> "insights_error"
                                            else -> "insights_loading"
                                        }
                                    },
                                    transitionSpec = {
                                        fadeIn(
                                            animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing)
                                        ).togetherWith(
                                            fadeOut(
                                                animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing)
                                            )
                                        )
                                    },
                                    label = "detailInsightsStateTransition"
                                ) { currentInsightsState ->
                                    when (currentInsightsState) {
                                        is SuccessInsights -> {
                                            if (currentInsightsState.insights.isEmpty()) {
                                                Text(
                                                    text = stringResource(R.string.detail_insights_empty, state.coin.name),
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            } else {
                                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                                    currentInsightsState.insights.forEachIndexed { index, insight ->
                                                        Column(
                                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                                        ) {
                                                            if (insight.title.isNotBlank()) {
                                                                Text(
                                                                    text = insight.title,
                                                                    style = MaterialTheme.typography.bodyMedium,
                                                                    fontWeight = FontWeight.SemiBold,
                                                                    color = MaterialTheme.colorScheme.surface
                                                                )
                                                            }
                                                            if (insight.description.isNotBlank()) {
                                                                Text(
                                                                    text = insight.description,
                                                                    style = MaterialTheme.typography.bodySmall,
                                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                                )
                                                            }
                                                            if (insight.postedAt.isNotBlank()) {
                                                                Text(
                                                                    text = insight.postedAt,
                                                                    style = MaterialTheme.typography.labelSmall,
                                                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                                                                )
                                                            }
                                                        }
                                                        if (index != currentInsightsState.insights.lastIndex) {
                                                            HorizontalDivider(
                                                                thickness = 1.dp,
                                                                color = MaterialTheme.colorScheme.outlineVariant
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                        is InsightsError -> {
                                            Text(
                                                text = currentInsightsState.message,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        else -> {
                                            DetailInsightsSkeleton()
                                        }
                                    }
                                }
                            }

                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 18.dp),
                                thickness = 1.dp,
                                color = MaterialTheme.colorScheme.outlineVariant
                            )

                            // News Section Filtered by Token in Horizontal Grid
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("coin_news_section"),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 18.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        painter = painterResource(id = R.drawable.newspaper_24dp),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.scrim,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.detail_section_news),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.surface
                                    )
                                }

                                AnimatedContent(
                                    targetState = newsState,
                                    contentKey = { current ->
                                        if (current is DetailViewModel.DetailState.SuccessNews) "news_success" else "news_loading"
                                    },
                                    transitionSpec = {
                                        fadeIn(
                                            animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing)
                                        ).togetherWith(
                                            fadeOut(
                                                animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing)
                                            )
                                        )
                                    },
                                    label = "detailNewsStateTransition"
                                ) { currentNewsState ->
                                    when (currentNewsState) {
                                        is DetailViewModel.DetailState.SuccessNews -> {
                                            val articles = currentNewsState.articles
                                            if (articles.isEmpty()) {
                                                Text(
                                                    text = stringResource(R.string.detail_news_empty, state.coin.name),
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp)
                                                )
                                            } else {
                                                androidx.compose.foundation.lazy.LazyRow(
                                                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                                                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 18.dp),
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    items(articles.size) { index ->
                                                        val article = articles[index]
                                                        Column(
                                                            modifier = Modifier
                                                                .width(248.dp)
                                                                .height(232.dp)
                                                                .clickable { onArticleClick(article.url) },
                                                            verticalArrangement = Arrangement.SpaceBetween
                                                        ) {
                                                            Column(
                                                                verticalArrangement = Arrangement.spacedBy(8.dp)
                                                            ) {
                                                                if (article.urlToImage.isNotBlank()) {
                                                                    GlideImage(
                                                                        model = article.urlToImage,
                                                                        contentDescription = article.title,
                                                                        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                                                        modifier = Modifier
                                                                            .fillMaxWidth()
                                                                            .height(112.dp)
                                                                            .clip(RoundedCornerShape(12.dp))
                                                                    )
                                                                }
                                                                Text(
                                                                    text = article.title,
                                                                    style = MaterialTheme.typography.bodyMedium,
                                                                    fontWeight = FontWeight.Bold,
                                                                    color = MaterialTheme.colorScheme.surface,
                                                                    maxLines = 2,
                                                                    overflow = TextOverflow.Ellipsis
                                                                )
                                                                Text(
                                                                    text = article.description,
                                                                    style = MaterialTheme.typography.bodySmall,
                                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                                    maxLines = 2,
                                                                    overflow = TextOverflow.Ellipsis
                                                                )
                                                            }
                                                            Text(
                                                                text = stringResource(R.string.action_see_more),
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = MaterialTheme.colorScheme.surfaceTint,
                                                                textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                        else -> {
                                            DetailNewsSkeleton()
                                        }
                                    }
                                }
                            }
                        }
                    }

                    DetailContentTab.ABOUT -> {
                        val hasExtras = state.coin.categories.isNotEmpty() ||
                            state.coin.description.isNotBlank() ||
                            state.coin.platforms.isNotEmpty()
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("detail_tab_content_about"),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            if (hasExtras) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 18.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    CoinAboutExtrasContent(
                                        categories = state.coin.categories,
                                        description = state.coin.description,
                                        platforms = state.coin.platforms,
                                        onCopyContract = { platform ->
                                            clipboardManager.setText(AnnotatedString(platform.contractAddress))
                                            coroutineScope.launch {
                                                snackbarHostState.currentSnackbarData?.dismiss()
                                                snackbarHostState.showSnackbar(
                                                    context.getString(R.string.detail_contract_copied, platform.network)
                                                )
                                            }
                                        }
                                    )
                                }
                            }

                            if (state.coin.links.isNotEmpty()) {
                                if (hasExtras) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(horizontal = 18.dp),
                                        thickness = 1.dp,
                                        color = MaterialTheme.colorScheme.outlineVariant
                                    )
                                }

                                OfficialLinksSection(
                                    links = state.coin.links,
                                    onLinkClick = onArticleClick
                                )
                            }

                            if (!hasExtras && state.coin.links.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.detail_about_empty, state.coin.name),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        activeHelpTopic?.let { topic ->
            AnalysisHelpDialog(
                topic = topic,
                onDismiss = { activeHelpTopic = null }
            )
        }

        if (showAiChartSheet) {
            val days = (chartDetailState as? SuccessChart)?.days ?: currentSelectedDays
            val baseTimeframe = DaysOfChart.entries.firstOrNull { it.value == days }?.text ?: "${days}D"
            val activeTimeframe = if (isRealTimeActive) {
                "$baseTimeframe • ${stringResource(R.string.detail_chart_period_rt)}"
            } else {
                baseTimeframe
            }
            if (aiChartSheetContent != null) {
                aiChartSheetContent(isBarChart, activeTimeframe) { showAiChartSheet = false }
            } else {
                DetailChartAiSheet(
                    coinName = state.coin.name,
                    coinSymbol = state.coin.symbol,
                    timeframeLabel = activeTimeframe,
                    state = aiChartAnalysisState,
                    coinImageUrl = state.coin.image,
                    onRetry = { onAnalyzeChartWithAi(isBarChart) },
                    onDismiss = { showAiChartSheet = false }
                )
            }
        }

        if (isIndicatorSettingsVisible) {
            ChartIndicatorSettingsSheet(
                config = chartIndicatorConfig,
                onApply = onApplyIndicatorConfig,
                onResetDefaults = onResetIndicatorConfig,
                onDismiss = onDismissIndicatorSettings,
                activeIndicator = activeChartIndicator,
                isVwapEnabled = isVwapIndicatorEnabled,
                isVolumeEnabled = isVolumeIndicatorEnabled,
                isRsiEnabled = isRsiIndicatorEnabled,
                isWallsEnabled = isWallsIndicatorEnabled,
                isWallsAvailable = isRealTimeAvailable,
                onToggleIndicator = onToggleChartIndicator,
                profiles = chartIndicatorProfiles,
                activeProfileId = activeIndicatorProfileId,
                isActiveProfileModified = isActiveProfileModified,
                onSelectProfile = onSelectIndicatorProfile,
                onSaveProfile = onSaveIndicatorProfile,
                onUpdateActiveProfile = onUpdateActiveIndicatorProfile,
                onDeleteProfile = onDeleteIndicatorProfile
            )
        }

        if (showPriceAlertSheet) {
            val aboveWord = stringResource(R.string.alert_direction_above)
            val belowWord = stringResource(R.string.alert_direction_below)
            val strongBuyWord = stringResource(R.string.analysis_confluence_verdict_strong_buy)
            val buyWord = stringResource(R.string.analysis_confluence_verdict_buy)
            val sellWord = stringResource(R.string.analysis_confluence_verdict_sell)
            val strongSellWord = stringResource(R.string.analysis_confluence_verdict_strong_sell)
            PriceAlertQuickSheet(
                coinName = state.coin.name,
                coinSymbol = state.coin.symbol,
                coinImageUrl = state.coin.image,
                currentPrice = state.coin.rawPrice * effectiveFxRate,
                currentPriceFormatted = displayedHeroPrice,
                quoteCurrencyCode = quoteCurrency,
                coinAlerts = coinAlerts,
                onCreateAlert = { direction, targetPrice, frequency ->
                    onCreatePriceAlert(direction, targetPrice, frequency)
                    showPriceAlertSheet = false
                    val directionLabel = if (direction == PriceAlertDirection.ABOVE) aboveWord else belowWord
                    val formattedTarget = targetPrice.formatLivePrice(moneyLocale)
                    val snackbarMessage = context.getString(
                        R.string.alert_created_snackbar,
                        state.coin.symbol.uppercase(Locale.US),
                        directionLabel,
                        formattedTarget
                    )
                    coroutineScope.launch {
                        snackbarHostState.currentSnackbarData?.dismiss()
                        snackbarHostState.showSnackbar(snackbarMessage)
                    }
                },
                onToggleAlert = onTogglePriceAlert,
                onDeleteAlert = onDeletePriceAlert,
                onOpenAllAlerts = onNavigateToAlerts,
                initialMode = quickAlertInitialMode,
                confluenceResult = confluenceResult,
                selectedTradingHorizon = selectedTradingHorizon,
                coinConfluenceAlerts = coinConfluenceAlerts,
                onCreateConfluenceAlert = { submission ->
                    onCreateConfluenceAlert(submission)
                    showPriceAlertSheet = false
                    val signalLabel = when (
                        br.com.terras.app.coins.alerts.ConfluenceAlertSignalPreset.fromAlert(
                            submission.condition,
                            submission.targetScore
                        )
                    ) {
                        br.com.terras.app.coins.alerts.ConfluenceAlertSignalPreset.STRONG_BUY -> strongBuyWord
                        br.com.terras.app.coins.alerts.ConfluenceAlertSignalPreset.BUY -> buyWord
                        br.com.terras.app.coins.alerts.ConfluenceAlertSignalPreset.SELL -> sellWord
                        br.com.terras.app.coins.alerts.ConfluenceAlertSignalPreset.STRONG_SELL -> strongSellWord
                    }
                    val conditionSymbol = if (submission.condition == ConfluenceAlertCondition.ABOVE) "≥" else "≤"
                    val snackbarMessage = context.getString(
                        R.string.alert_confluence_created_snackbar,
                        state.coin.symbol.uppercase(Locale.US),
                        signalLabel,
                        conditionSymbol,
                        formatConfluenceSignedScore(submission.targetScore)
                    )
                    coroutineScope.launch {
                        snackbarHostState.currentSnackbarData?.dismiss()
                        snackbarHostState.showSnackbar(snackbarMessage)
                    }
                },
                onToggleConfluenceAlert = onToggleConfluenceAlert,
                onDeleteConfluenceAlert = onDeleteConfluenceAlert,
                activeVsCurrency = activeCurrency,
                usdToBrlRate = usdToBrlRate,
                initialSuggestedTargetPrice = quickAlertPrefillPrice,
                initialSuggestedDirection = quickAlertPrefillDirection,
                onDismiss = {
                    quickAlertPrefillPrice = null
                    quickAlertPrefillDirection = null
                    showPriceAlertSheet = false
                }
            )
        }

        if (showSimBotSheet) {
            val realCoinBalanceUsd = portfolioInsight
                ?.takeIf { it.hasOpenPosition && it.rawQuantity > 0.0 && state.coin.rawPrice > 0.0 }
                ?.let { it.rawQuantity * state.coin.rawPrice }
            SimBotActivationSheet(
                coinSymbol = state.coin.symbol,
                realCoinBalanceUsd = realCoinBalanceUsd,
                account = simBotAccount,
                onStartOrResume = { initialEquityUsd, profile ->
                    onActivateSimBot(initialEquityUsd, profile)
                    val profileName = context.getString(
                        when (profile) {
                            SimBotRiskProfile.CONSERVATIVE -> R.string.simbot_profile_conservative
                            SimBotRiskProfile.MODERATE -> R.string.simbot_profile_moderate
                            SimBotRiskProfile.ADVANCED -> R.string.simbot_profile_advanced
                        }
                    )
                    val msg = context.getString(R.string.simbot_snackbar_activated, profileName)
                    coroutineScope.launch {
                        snackbarHostState.currentSnackbarData?.dismiss()
                        snackbarHostState.showSnackbar(msg)
                    }
                },
                onPause = {
                    onPauseSimBot()
                    val msg = context.getString(R.string.simbot_snackbar_paused)
                    coroutineScope.launch {
                        snackbarHostState.currentSnackbarData?.dismiss()
                        snackbarHostState.showSnackbar(msg)
                    }
                },
                onOpenReport = onOpenSimBotReport,
                onDismiss = { showSimBotSheet = false }
            )
        }
    }
}

private val detailTimeFormatterCache = ConcurrentHashMap<String, DateTimeFormatter>()

private fun formatDetailTimestamp(millis: Long, includeSeconds: Boolean): String {
    val locale = br.com.terras.app.common.defaultContentLocale()
    val pattern = if (includeSeconds) "HH:mm:ss" else "HH:mm"
    val cacheKey = "$pattern|${locale.toLanguageTag()}"
    val formatter = detailTimeFormatterCache.getOrPut(cacheKey) {
        DateTimeFormatter.ofPattern(pattern, locale)
    }
    return Instant.ofEpochMilli(millis)
        .atZone(ZoneId.systemDefault())
        .format(formatter)
}

@Composable
private fun ChartHeaderStatRow(
    label: String,
    value: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontSize = 11.5.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.surface,
            maxLines = 1,
            textAlign = TextAlign.End,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f, fill = false)
                .padding(start = 6.dp)
        )
    }
}

@Composable
fun SectionInfoItem(
    name: String,
    value: String,
    showDivider: Boolean,
    verticalPadding: Dp = 7.dp,
    valueColor: Color = MaterialTheme.colorScheme.surface,
    isMonetary: Boolean = false
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = verticalPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = name,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(modifier = Modifier.size(8.dp))

        Text(
            text = value,
            style = if (isMonetary) {
                MaterialTheme.typography.labelMedium.asMoneyStyle()
            } else {
                MaterialTheme.typography.labelMedium
            },
            fontWeight = FontWeight.SemiBold,
            color = valueColor,
            textAlign = TextAlign.End
        )
    }

    if (showDivider) {
        HorizontalDivider(
            color = MaterialTheme.colorScheme.outlineVariant
        )
    }
}


@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OnCoinDetailError(
    onBackPress: () -> Unit,
    onRetry: () -> Unit
) {
    BackHandler(onBack = onBackPress)
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {},
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    navigationIconContentColor = MaterialTheme.colorScheme.surface
                ),
                navigationIcon = {
                    IconButton(
                        onClick = onBackPress,
                        modifier = Modifier.testTag("error_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back)
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        val composition by rememberLottieComposition(
            LottieCompositionSpec.RawRes(R.raw.error_avatar_animation)
        )
        val errorTint = MaterialTheme.colorScheme.error
        val dynamicProperties = rememberLottieDynamicProperties(
            rememberLottieDynamicProperty(
                property = LottieProperty.COLOR,
                value = errorTint.toArgb(),
                keyPath = arrayOf("**", "ErrorAvatarFill")
            ),
            rememberLottieDynamicProperty(
                property = LottieProperty.COLOR,
                value = errorTint.toArgb(),
                keyPath = arrayOf("**", "ErrorSoftFill")
            ),
            rememberLottieDynamicProperty(
                property = LottieProperty.COLOR,
                value = errorTint.toArgb(),
                keyPath = arrayOf("**", "ErrorStroke")
            ),
            rememberLottieDynamicProperty(
                property = LottieProperty.STROKE_COLOR,
                value = errorTint.toArgb(),
                keyPath = arrayOf("**", "ErrorStroke")
            ),
            rememberLottieDynamicProperty(
                property = LottieProperty.COLOR,
                value = errorTint.toArgb(),
                keyPath = arrayOf("**", "AlertAccentFill")
            ),
            rememberLottieDynamicProperty(
                property = LottieProperty.COLOR,
                value = errorTint.toArgb(),
                keyPath = arrayOf("**", "AlertAccentStroke")
            ),
            rememberLottieDynamicProperty(
                property = LottieProperty.STROKE_COLOR,
                value = errorTint.toArgb(),
                keyPath = arrayOf("**", "AlertAccentStroke")
            )
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                LottieAnimation(
                    composition = composition,
                    iterations = LottieConstants.IterateForever,
                    speed = 0.85f,
                    dynamicProperties = dynamicProperties,
                    modifier = Modifier
                        .size(200.dp)
                        .alpha(0.85f)
                        .testTag("error_watermark_lottie")
                )

                Text(
                    text = stringResource(R.string.error_loading_data),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(4.dp))

                RippleButton(
                    text = stringResource(R.string.action_retry),
                    onClick = onRetry
                )
            }
        }
    }
}

@Composable
private fun LivePulseBadge(
    connectionStatus: DetailViewModel.RealTimeConnectionStatus,
    updatedTimeLabel: String?,
    modifier: Modifier = Modifier
) {
    val isConnected = connectionStatus == DetailViewModel.RealTimeConnectionStatus.CONNECTED
    val isReconnecting = connectionStatus == DetailViewModel.RealTimeConnectionStatus.RECONNECTING
    val transition = rememberInfiniteTransition(label = "detailLiveBadgePulse")
    val coreAlphaState = transition.animateFloat(
        initialValue = if (isConnected) 0.45f else 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isConnected) 750 else 1000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "detailLiveCoreAlpha"
    )
    val haloAlphaState = transition.animateFloat(
        initialValue = if (isConnected) 0.55f else 0f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1300, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "detailLiveHaloAlpha"
    )
    val badgeColor = when {
        isConnected -> TrendColor.UP.textColor
        isReconnecting -> Color(0xFFF59E0B)
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val badgeText = when {
        isConnected && updatedTimeLabel != null ->
            "${stringResource(R.string.detail_live_badge)} • $updatedTimeLabel"
        isConnected ->
            stringResource(R.string.detail_live_badge)
        isReconnecting ->
            stringResource(R.string.detail_live_reconnecting)
        else ->
            stringResource(R.string.detail_live_connecting)
    }

    Surface(
        shape = RoundedCornerShape(999.dp),
        color = badgeColor.copy(alpha = if (isConnected) 0.14f else 0.10f),
        border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.35f)),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                modifier = Modifier.size(10.dp),
                contentAlignment = Alignment.Center
            ) {
                if (isConnected) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .graphicsLayer { alpha = haloAlphaState.value }
                            .clip(CircleShape)
                            .background(badgeColor)
                    )
                }
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .graphicsLayer { alpha = coreAlphaState.value }
                        .clip(CircleShape)
                        .background(badgeColor)
                )
            }
            Text(
                text = badgeText,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum"
                ),
                color = badgeColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun RealTimePeriodChip(
    isActive: Boolean,
    width: Dp,
    height: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accentColor = MaterialTheme.colorScheme.scrim
    val selectedTextColor = if (accentColor.luminance() > 0.4f) Color(0xFF052E16) else Color.White

    val chipShape = RoundedCornerShape(8.dp)
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .widthIn(min = width)
            .clickable(onClickLabel = stringResource(R.string.detail_rt_toggle_cd), onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .height(height)
                .widthIn(min = width)
                .clip(chipShape)
                .background(
                    if (isActive) accentColor else MaterialTheme.colorScheme.tertiary
                )
                .padding(horizontal = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                if (isActive) {
                    val transition = rememberInfiniteTransition(label = "rtChipBlink")
                    val blinkAlphaState = transition.animateFloat(
                        initialValue = 0.3f,
                        targetValue = 1f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(durationMillis = 700, easing = FastOutSlowInEasing),
                            repeatMode = RepeatMode.Reverse
                        ),
                        label = "rtChipDotAlpha"
                    )
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .graphicsLayer { alpha = blinkAlphaState.value }
                            .clip(CircleShape)
                            .background(selectedTextColor)
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(TrendColor.UP.textColor)
                    )
                }
                Text(
                    text = stringResource(R.string.detail_chart_period_rt),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (isActive) selectedTextColor else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

private fun isMonetaryMarketDataKey(rawKey: String): Boolean = when (rawKey) {
    "Market Cap",
    "FDV",
    "TVL",
    "Trading Volume 24h",
    "Highest Price 24h",
    "Lowest Price 24h",
    "All-Time High Price",
    "All-Time Low Price" -> true
    else -> false
}

@Composable
private fun localizedMarketDataLabel(rawKey: String): String = when (rawKey) {
    "Market Cap" -> stringResource(R.string.detail_stat_market_cap)
    "FDV" -> stringResource(R.string.detail_stat_fdv)
    "TVL" -> stringResource(R.string.detail_stat_tvl)
    "Trading Volume 24h" -> stringResource(R.string.detail_stat_trading_volume_24h)
    "Highest Price 24h" -> stringResource(R.string.detail_stat_high_24h)
    "Lowest Price 24h" -> stringResource(R.string.detail_stat_low_24h)
    "Available Supply" -> stringResource(R.string.detail_stat_circulating_supply)
    "Total Supply" -> stringResource(R.string.detail_stat_total_supply)
    "Max Supply" -> stringResource(R.string.detail_stat_max_supply)
    "All-Time High Price" -> stringResource(R.string.detail_stat_ath_price)
    "Distance from ATH" -> stringResource(R.string.detail_stat_ath_distance)
    "All-Time Low Price" -> stringResource(R.string.detail_stat_atl_price)
    "Distance from ATL" -> stringResource(R.string.detail_stat_atl_distance)
    "All-Time High Date" -> stringResource(R.string.detail_stat_ath_date)
    "All-Time Low Date" -> stringResource(R.string.detail_stat_atl_date)
    "Genesis Date" -> stringResource(R.string.detail_stat_genesis_date)
    "Hashing Algorithm" -> stringResource(R.string.detail_stat_hashing_algorithm)
    "Block Time" -> stringResource(R.string.detail_stat_block_time)
    "Watchlist Users" -> stringResource(R.string.detail_stat_watchlist_users)
    "Last updated" -> stringResource(R.string.detail_stat_last_updated)
    else -> rawKey
}

@ThemePreviews
@Composable
private fun CoinsActivityComposePreview() {
    DSMTheme {
        Surface {
            OnCoinDetailSuccess(state = SuccessDetail(
                coin = CoinDetailVO(
                    symbol = "BTC",
                    name = "Bitcoin",
                    image = "https://assets.coingecko.com/coins/images/1/large/bitcoin.png?1547033579",
                    marketCapRank = "1",
                    price = "R$100,00",
                    priceChangePercentageList = arrayListOf(
                        CoinDetailPricePercentageVO(
                            priceChangeTime = "1d",
                            priceChangeValue = "+10%",
                            trendColor = TrendColor.UP
                        ),
                        CoinDetailPricePercentageVO(
                            priceChangeTime = "7d",
                            priceChangeValue = "-10%",
                            trendColor = TrendColor.DOWN
                        ),
                        CoinDetailPricePercentageVO(
                            priceChangeTime = "30d",
                            priceChangeValue = "-10%",
                            trendColor = TrendColor.DOWN
                        ), CoinDetailPricePercentageVO(
                            priceChangeTime = "90d",
                            priceChangeValue = "-10%",
                            trendColor = TrendColor.DOWN
                        ), CoinDetailPricePercentageVO(
                            priceChangeTime = "1y",
                            priceChangeValue = "-10%",
                            trendColor = TrendColor.DOWN
                        )
                    ),
                    marketDataList = listOf(
                        Pair("Market Cap", "R$100,00"),
                        Pair("Trading Volume 24h", "R$100,00"),
                        Pair("Highest Price 24h", "R$100,00"),
                        Pair("Lowest Price 24h", "R$100,00")
                    ),
                    trendColor = TrendColor.UP
                )
            ), chartDetailState = SuccessChart(
                chart = CoinChartDetailVO(
                    listOf(
                        DataPoint(
                            "price at May 21, 2024 ", 100.0, "$100.00", "$0.00"
                        ), DataPoint(
                            "price at May 21, 2024 ", 50.0, "$100.00", "$0.00"
                        ), DataPoint(
                            "price at May 21, 2024 ", 100.0, "$100.00", "$0.00"
                        ), DataPoint(
                            "price at May 21, 2024 ", 10.0, "$100.00", "$0.00"
                        )
                    )
                )
            ),
            newsState = DetailViewModel.DetailState.SuccessNews(emptyList()),
            insightsState = SuccessInsights(
                listOf(
                    CoinInsightVO(
                        title = "Volume institucional em alta",
                        description = "Fluxo de entrada líquido positivo em exchanges nas últimas 24h.",
                        postedAt = "20/11/2026"
                    )
                )
            ),
            onBackPress = {},
            onArticleClick = {},
            selectedDaysOfChart = {}
            )
        }
    }
}

@Composable
private fun HeroPriceDisplay(
    symbol: String,
    name: String,
    rawPrice: Double,
    effectiveFxRate: Double,
    displayedHeroPrice: String
) {
    val isDark = LocalIsDarkTheme.current
    val upFlashColor = MaterialTheme.colorScheme.scrim
    val downFlashColor = if (isDark) Color(0xFFFF6B63) else Color(0xFFE04838)
    val defaultPriceColor = MaterialTheme.colorScheme.surface
    var priceFlashColor by remember(symbol, name) {
        mutableStateOf<Color?>(null)
    }
    var lastObservedPrice by remember(symbol, name) {
        mutableStateOf<Double?>(null)
    }

    LaunchedEffect(rawPrice) {
        val previous = lastObservedPrice
        if (rawPrice.isFinite() && rawPrice > 0.0) {
            if (previous != null && rawPrice != previous) {
                priceFlashColor = if (rawPrice > previous) upFlashColor else downFlashColor
                lastObservedPrice = rawPrice
                delay(750L)
                priceFlashColor = null
            } else {
                lastObservedPrice = rawPrice
            }
        }
    }

    val animatedPriceColor by animateColorAsState(
        targetValue = priceFlashColor ?: defaultPriceColor,
        animationSpec = tween(durationMillis = if (priceFlashColor != null) 140 else 550),
        label = "detailPriceFlashColor"
    )
    val detailPriceFontSize = when {
        displayedHeroPrice.length >= 18 -> 28.sp
        displayedHeroPrice.length >= 15 -> 31.sp
        displayedHeroPrice.length >= 12 -> 34.sp
        else -> 36.sp
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        OdometerText(
            text = displayedHeroPrice,
            rawValue = rawPrice * effectiveFxRate,
            animateChanges = true,
            style = MaterialTheme.typography.headlineLarge.asMoneyStyle(),
            fontSize = detailPriceFontSize,
            fontWeight = FontWeight.Bold,
            color = animatedPriceColor
        )
    }
}