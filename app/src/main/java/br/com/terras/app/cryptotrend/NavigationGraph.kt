package br.com.terras.app.cryptotrend

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.toRoute
import br.com.terras.app.coins.alerts.PriceAlertsScreenCompose
import br.com.terras.app.coins.detail.presentation.DetailActivityCompose
import br.com.terras.app.coins.list.presentation.CoinsActivityCompose
import br.com.terras.app.common.ads.NoOpRewardedAdController
import br.com.terras.app.common.ads.RewardedAdController
import br.com.terras.app.common.analytics.AnalyticsEvent
import br.com.terras.app.common.analytics.AnalyticsSanitizer
import br.com.terras.app.common.analytics.AnalyticsTracker
import br.com.terras.app.common.analytics.NoOpAnalyticsTracker
import br.com.terras.app.dsm.ui.component.WebViewScreen
import br.com.terras.app.favorites.presentation.FavoriteActivityCompose
import br.com.terras.app.feeds.presentation.FeedsActivityCompose
import br.com.terras.app.navigation.Screen
import br.com.terras.app.portfolio.presentation.PortfolioActivityCompose
import br.com.terras.app.portfolio.presentation.onchain.PortfolioComparisonScreenCompose
import br.com.terras.app.simbot.presentation.BinanceLiveReportScreen
import br.com.terras.app.simbot.presentation.SimCalibrationReportScreen

@Composable
fun NavigationGraph(
    navController: NavHostController,
    analyticsTracker: AnalyticsTracker = NoOpAnalyticsTracker,
    rewardedAdController: RewardedAdController = NoOpRewardedAdController,
    openSimBotRequest: Boolean = false,
    onConsumeOpenSimBotRequest: () -> Unit = {},
    openBinanceRequest: Boolean = false,
    onConsumeOpenBinanceRequest: () -> Unit = {},
    openPortfolioRequest: Boolean = false,
    onConsumeOpenPortfolioRequest: () -> Unit = {}
) {
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    var lastTrackedScreen by remember { mutableStateOf<String?>(null) }
    var pendingPortfolioSimulatedTab by remember { mutableStateOf<Boolean?>(null) }
    var pendingPortfolioBinanceTab by remember { mutableStateOf(false) }
    val gateAiWithAd: (() -> Unit) -> Unit = remember(rewardedAdController) {
        { onUnlocked ->
            rewardedAdController.showForAiAnalysis(onRewardGranted = onUnlocked)
        }
    }

    LaunchedEffect(openSimBotRequest) {
        if (openSimBotRequest) {
            pendingPortfolioSimulatedTab = true
            navController.navigate(Screen.Portfolio) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
            onConsumeOpenSimBotRequest()
        }
    }

    LaunchedEffect(openBinanceRequest) {
        if (openBinanceRequest) {
            pendingPortfolioSimulatedTab = null
            pendingPortfolioBinanceTab = true
            navController.navigate(Screen.Portfolio) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
            onConsumeOpenBinanceRequest()
        }
    }

    LaunchedEffect(openPortfolioRequest) {
        if (openPortfolioRequest) {
            pendingPortfolioSimulatedTab = false
            navController.navigate(Screen.Portfolio) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
            onConsumeOpenPortfolioRequest()
        }
    }

    LaunchedEffect(navBackStackEntry?.destination) {
        val destination = navBackStackEntry?.destination ?: return@LaunchedEffect
        val screenName = when {
            destination.hasRoute<Screen.CoinsList>() -> "coins_list"
            destination.hasRoute<Screen.PriceAlerts>() -> "price_alerts"
            destination.hasRoute<Screen.CoinDetail>() -> "coin_detail"
            destination.hasRoute<Screen.Portfolio>() -> "portfolio"
            destination.hasRoute<Screen.PortfolioComparison>() -> "portfolio_comparison"
            destination.hasRoute<Screen.SimBotReport>() -> "simbot_report"
            destination.hasRoute<Screen.BinanceLiveReport>() -> "binance_live_report"
            destination.hasRoute<Screen.Feeds>() -> "feeds"
            destination.hasRoute<Screen.WebView>() -> "web_view"
            else -> return@LaunchedEffect
        }
        if (screenName != lastTrackedScreen) {
            lastTrackedScreen = screenName
            analyticsTracker.track(
                AnalyticsEvent.ScreenView(
                    screenName = screenName,
                    screenClass = screenName
                )
            )
        }
    }

    NavHost(navController = navController, startDestination = Screen.CoinsList) {
        composable<Screen.CoinsList> {
            CoinsActivityCompose(
                favoritesContent = {
                    FavoriteActivityCompose(showTopBar = false) { coinId ->
                        analyticsTracker.track(
                            AnalyticsEvent.SelectContent(
                                contentType = AnalyticsEvent.SelectContent.TYPE_COIN,
                                itemId = coinId,
                                source = "favorites"
                            )
                        )
                        navController.navigate(Screen.CoinDetail(id = coinId))
                    }
                },
                onOpenPriceAlerts = {
                    navController.navigate(Screen.PriceAlerts)
                },
                onItemClick = { coinId ->
                    analyticsTracker.track(
                        AnalyticsEvent.SelectContent(
                            contentType = AnalyticsEvent.SelectContent.TYPE_COIN,
                            itemId = coinId,
                            source = "coins_list"
                        )
                    )
                    navController.navigate(Screen.CoinDetail(id = coinId))
                }
            )
        }
        composable<Screen.PriceAlerts> {
            PriceAlertsScreenCompose(
                onBackPress = { navController.popBackStack() },
                onOpenCoin = { coinId ->
                    analyticsTracker.track(
                        AnalyticsEvent.SelectContent(
                            contentType = AnalyticsEvent.SelectContent.TYPE_COIN,
                            itemId = coinId,
                            source = "price_alerts"
                        )
                    )
                    navController.navigate(Screen.CoinDetail(id = coinId))
                }
            )
        }
        composable<Screen.CoinDetail> { backStackEntry ->
            val route = backStackEntry.toRoute<Screen.CoinDetail>()
            DetailActivityCompose(
                id = route.id,
                tradingQuote = route.tradingQuote,
                executionMode = route.executionMode,
                navHostController = navController,
                onNavigateToPortfolio = {
                    pendingPortfolioBinanceTab = false
                    pendingPortfolioSimulatedTab = false
                    navController.navigate(Screen.Portfolio) {
                        popUpTo(navController.graph.findStartDestination().id) {
                            saveState = true
                        }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                onNavigateToSimBotPortfolio = {
                    pendingPortfolioBinanceTab = false
                    pendingPortfolioSimulatedTab = true
                    navController.navigate(Screen.Portfolio) {
                        popUpTo(navController.graph.findStartDestination().id) {
                            saveState = true
                        }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                onNavigateToBinancePortfolio = {
                    pendingPortfolioBinanceTab = true
                    pendingPortfolioSimulatedTab = false
                    navController.navigate(Screen.Portfolio) {
                        popUpTo(navController.graph.findStartDestination().id) {
                            saveState = true
                        }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                onRequestAiAccess = gateAiWithAd,
                onOpenSimBotReport = {
                    navController.navigate(Screen.SimBotReport) {
                        launchSingleTop = true
                    }
                }
            )
        }
        composable<Screen.Portfolio> {
            PortfolioActivityCompose(
                requestedSimulatedTab = pendingPortfolioSimulatedTab,
                onConsumeRequestedSimulatedTab = { pendingPortfolioSimulatedTab = null },
                requestedBinanceTab = pendingPortfolioBinanceTab,
                onConsumeRequestedBinanceTab = { pendingPortfolioBinanceTab = false },
                onOpenComparison = {
                    navController.navigate(Screen.PortfolioComparison) {
                        launchSingleTop = true
                    }
                },
                onCoinClick = { coinId ->
                    analyticsTracker.track(
                        AnalyticsEvent.SelectContent(
                            contentType = AnalyticsEvent.SelectContent.TYPE_COIN,
                            itemId = coinId,
                            source = "portfolio"
                        )
                    )
                    navController.navigate(Screen.CoinDetail(id = coinId))
                },
                onCoinPairClick = { coinId, tradingQuote ->
                    analyticsTracker.track(
                        AnalyticsEvent.SelectContent(
                            contentType = AnalyticsEvent.SelectContent.TYPE_COIN,
                            itemId = coinId,
                            source = "portfolio_bot"
                        )
                    )
                    navController.navigate(
                        Screen.CoinDetail(
                            id = coinId,
                            tradingQuote = tradingQuote,
                            executionMode = "SIMULATED"
                        )
                    )
                },
                onBinanceCoinPairClick = { coinId, tradingQuote ->
                    analyticsTracker.track(
                        AnalyticsEvent.SelectContent(
                            contentType = AnalyticsEvent.SelectContent.TYPE_COIN,
                            itemId = coinId,
                            source = "portfolio_binance"
                        )
                    )
                    navController.navigate(
                        Screen.CoinDetail(
                            id = coinId,
                            tradingQuote = tradingQuote,
                            executionMode = "LIVE"
                        )
                    )
                },
                onRequestAiAccess = gateAiWithAd,
                onOpenSimBotReport = {
                    navController.navigate(Screen.SimBotReport) {
                        launchSingleTop = true
                    }
                },
                onOpenBinanceReport = {
                    navController.navigate(Screen.BinanceLiveReport) {
                        launchSingleTop = true
                    }
                }
            )
        }
        composable<Screen.SimBotReport> {
            SimCalibrationReportScreen(
                onBackPress = { navController.popBackStack() }
            )
        }
        composable<Screen.BinanceLiveReport> {
            BinanceLiveReportScreen(
                onBackPress = { navController.popBackStack() }
            )
        }
        composable<Screen.PortfolioComparison> {
            PortfolioComparisonScreenCompose(
                onBackPress = {
                    if (!navController.popBackStack()) {
                        navController.navigate(Screen.CoinsList) {
                            launchSingleTop = true
                        }
                    }
                },
                onRequestAiAccess = gateAiWithAd
            )
        }
        composable<Screen.Feeds> {
            FeedsActivityCompose { url ->
                analyticsTracker.track(
                    AnalyticsEvent.ArticleOpened(
                        source = AnalyticsEvent.ArticleOpened.SOURCE_FEEDS,
                        domain = AnalyticsSanitizer.extractDomain(url)
                    )
                )
                navController.navigate(Screen.WebView(url = url))
            }
        }
        composable<Screen.WebView> { backStackEntry ->
            val route = backStackEntry.toRoute<Screen.WebView>()
            WebViewScreen(
                url = route.url,
                onBackPress = { navController.popBackStack() }
            )
        }
    }
}