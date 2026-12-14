package br.com.terras.app.cryptotrend

import androidx.compose.runtime.Composable
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import br.com.terras.app.coins.alerts.PriceAlertsScreenCompose
import br.com.terras.app.coins.detail.presentation.DetailActivityCompose
import br.com.terras.app.coins.list.presentation.CoinsActivityCompose
import br.com.terras.app.dsm.ui.component.WebViewScreen
import br.com.terras.app.favorites.presentation.FavoriteActivityCompose
import br.com.terras.app.feeds.presentation.FeedsActivityCompose
import br.com.terras.app.navigation.Screen
import br.com.terras.app.portfolio.presentation.PortfolioActivityCompose
import br.com.terras.app.portfolio.presentation.onchain.PortfolioComparisonScreenCompose

@Composable
fun NavigationGraph(navController: NavHostController) {
    NavHost(navController = navController, startDestination = Screen.CoinsList) {
        composable<Screen.CoinsList> {
            CoinsActivityCompose(
                favoritesContent = {
                    FavoriteActivityCompose(showTopBar = false) { coinId ->
                        navController.navigate(Screen.CoinDetail(id = coinId))
                    }
                },
                onOpenPriceAlerts = {
                    navController.navigate(Screen.PriceAlerts)
                },
                onItemClick = { coinId ->
                    navController.navigate(Screen.CoinDetail(id = coinId))
                }
            )
        }
        composable<Screen.PriceAlerts> {
            PriceAlertsScreenCompose(
                onBackPress = { navController.popBackStack() },
                onOpenCoin = { coinId ->
                    navController.navigate(Screen.CoinDetail(id = coinId))
                }
            )
        }
        composable<Screen.CoinDetail> { backStackEntry ->
            val route = backStackEntry.toRoute<Screen.CoinDetail>()
            DetailActivityCompose(
                id = route.id,
                navHostController = navController,
                onNavigateToPortfolio = {
                    navController.navigate(Screen.Portfolio) {
                        popUpTo(navController.graph.findStartDestination().id) {
                            saveState = true
                        }
                        launchSingleTop = true
                        restoreState = true
                    }
                }
            )
        }
        composable<Screen.Portfolio> {
            PortfolioActivityCompose(
                onOpenComparison = {
                    navController.navigate(Screen.PortfolioComparison) {
                        launchSingleTop = true
                    }
                },
                onCoinClick = { coinId ->
                    navController.navigate(Screen.CoinDetail(id = coinId))
                }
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
                }
            )
        }
        composable<Screen.Feeds> {
            FeedsActivityCompose { url ->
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