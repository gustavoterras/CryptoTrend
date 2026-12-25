package br.com.terras.app.cryptotrend

import android.Manifest
import android.animation.ObjectAnimator
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.animation.PathInterpolator
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.animation.doOnEnd
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import br.com.terras.app.common.ads.NoOpRewardedAdController
import br.com.terras.app.common.ads.RewardedAdController
import br.com.terras.app.common.analytics.AnalyticsTracker
import br.com.terras.app.common.analytics.NoOpAnalyticsTracker
import br.com.terras.app.common.settings.AppLanguage
import br.com.terras.app.common.settings.AppSettingsRuntime
import br.com.terras.app.common.settings.AppSettingsState
import br.com.terras.app.common.settings.AppThemeMode
import br.com.terras.app.cryptotrend.ads.AdMobRewardedAdController
import br.com.terras.app.cryptotrend.ai.configureAppCheck
import br.com.terras.app.cryptotrend.core.dsm.R
import br.com.terras.app.cryptotrend.onboarding.OnboardingScreen
import br.com.terras.app.cryptotrend.settings.AppSettingsViewModel
import br.com.terras.app.cryptotrend.settings.SettingsDrawerSheet
import br.com.terras.app.cryptotrend.splash.SplashScreen
import br.com.terras.app.dsm.ui.annotation.ThemePreviews
import br.com.terras.app.dsm.ui.component.BottomNavItem
import br.com.terras.app.dsm.ui.component.FloatBottomNavigation
import br.com.terras.app.dsm.ui.component.FullScreenOverlayHostState
import br.com.terras.app.dsm.ui.component.LocalFullScreenOverlayHost
import br.com.terras.app.dsm.ui.component.LocalIsDrawerOpen
import br.com.terras.app.dsm.ui.component.LocalLiquidGlassBackdrop
import br.com.terras.app.dsm.ui.component.LocalMenuIconAnimationState
import br.com.terras.app.dsm.ui.component.LocalOnMenuIconAnimationCompleted
import br.com.terras.app.dsm.ui.component.LocalOpenSettingsDrawer
import br.com.terras.app.dsm.ui.component.MenuIconAnimationState
import br.com.terras.app.dsm.ui.component.liquidGlassBackdropSource
import br.com.terras.app.dsm.ui.component.rememberLiquidGlassBackdropState
import br.com.terras.app.dsm.ui.theme.DSMTheme
import android.view.WindowManager
import br.com.terras.app.cryptotrend.simbot.SimBotServiceController
import br.com.terras.app.navigation.Screen
import br.com.terras.app.simbot.session.SimBotSessionManager
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private var isFirstFrameReady = false
    private var startSplashEntrance by mutableStateOf(false)
    private var pendingAlertCoinId by mutableStateOf<String?>(null)
    private var pendingOpenSimBot by mutableStateOf(false)
    private var pendingOpenBinance by mutableStateOf(false)
    private var pendingOpenPortfolio by mutableStateOf(false)
    private var lastKnownNotificationPermissionGranted: Boolean? = null
    private val settingsViewModel: AppSettingsViewModel by viewModels()

    @javax.inject.Inject
    lateinit var analyticsTracker: AnalyticsTracker

    @javax.inject.Inject
    lateinit var rewardedAdController: RewardedAdController

    @javax.inject.Inject
    lateinit var simBotSessionManager: SimBotSessionManager

    @javax.inject.Inject
    lateinit var binanceLiveSessionCoordinator: br.com.terras.app.simbot.binance.execution.BinanceLiveSessionCoordinator

    @javax.inject.Inject
    lateinit var simBotServiceController: SimBotServiceController

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppSettingsRuntime.wrapContextWithSavedLocale(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        splashScreen.setKeepOnScreenCondition { !isFirstFrameReady }
        splashScreen.setOnExitAnimationListener { splashProvider ->
            startSplashEntrance = true
            ObjectAnimator.ofFloat(splashProvider.view, View.ALPHA, 1f, 0f).apply {
                duration = 220L
                interpolator = PathInterpolator(0.22f, 1f, 0.36f, 1f)
                doOnEnd { splashProvider.remove() }
                start()
            }
        }
        super.onCreate(savedInstanceState)
        (rewardedAdController as? AdMobRewardedAdController)?.attachActivity(this)
        configureAppCheck(this, intent)
        pendingAlertCoinId = extractAlertCoinId(intent)
        pendingOpenSimBot = extractOpenSimBot(intent)
        pendingOpenBinance = extractOpenBinance(intent)
        pendingOpenPortfolio = extractOpenPortfolio(intent)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        setContent {
            val settingsState by settingsViewModel.settingsState.collectAsStateWithLifecycle()
            val activeAlertsCount by settingsViewModel.activeAlertsCount.collectAsStateWithLifecycle()
            val isLoadingRewardedAd by rewardedAdController.isLoadingAd.collectAsStateWithLifecycle()
            val isSimBotActive by simBotSessionManager.isBotActive.collectAsStateWithLifecycle()
            val binanceVaultState by binanceLiveSessionCoordinator.vaultState.collectAsStateWithLifecycle()
            val isAnyBotActive = isSimBotActive || (binanceVaultState.isConfigured && binanceVaultState.isLiveBotActive)

            var hasRequestedNotificationPermission by rememberSaveable { mutableStateOf(false) }
            val notificationPermissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission()
            ) { granted ->
                lastKnownNotificationPermissionGranted = granted
                if (granted) {
                    simBotServiceController.refreshNotification()
                }
            }

            DisposableEffect(isAnyBotActive) {
                if (isAnyBotActive) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
                onDispose {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }
            val systemDark = isSystemInDarkTheme()
            val isDarkTheme = when (settingsState.themeMode) {
                AppThemeMode.SYSTEM -> systemDark
                AppThemeMode.LIGHT -> false
                AppThemeMode.DARK -> true
            }

            DSMTheme(
                useDarkTheme = isDarkTheme,
                activeQuoteCurrency = settingsState.currency.code
            ) {
                var showSplash by rememberSaveable { mutableStateOf(true) }
                var showOnboarding by rememberSaveable { mutableStateOf(!settingsState.onboardingCompleted) }
                var mountMainContent by rememberSaveable { mutableStateOf(!showSplash && !showOnboarding) }
                val useLightSystemBars = !showSplash && !isDarkTheme

                LaunchedEffect(Unit) {
                    withFrameNanos { }
                    isFirstFrameReady = true
                    kotlinx.coroutines.delay(350L)
                    if (!startSplashEntrance) {
                        startSplashEntrance = true
                    }
                }

                // Request POST_NOTIFICATIONS on Android 13+ when the bot starts so the status-bar
                // icon beside the notch stays visible outside the app.
                LaunchedEffect(isAnyBotActive, showSplash, showOnboarding) {
                    if (
                        isAnyBotActive &&
                        !showSplash &&
                        !showOnboarding &&
                        !hasRequestedNotificationPermission &&
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                    ) {
                        val granted = ContextCompat.checkSelfPermission(
                            this@MainActivity,
                            Manifest.permission.POST_NOTIFICATIONS
                        ) == PackageManager.PERMISSION_GRANTED
                        if (!granted) {
                            hasRequestedNotificationPermission = true
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }
                }

                val applySystemBarsStyle = remember(useLightSystemBars) {
                    {
                        enableEdgeToEdge(
                            statusBarStyle = if (useLightSystemBars) {
                                SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                            } else {
                                SystemBarStyle.dark(Color.TRANSPARENT)
                            },
                            navigationBarStyle = if (useLightSystemBars) {
                                SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                            } else {
                                SystemBarStyle.dark(Color.TRANSPARENT)
                            }
                        )
                        val controller = WindowCompat.getInsetsController(window, window.decorView)
                        controller.isAppearanceLightStatusBars = useLightSystemBars
                        controller.isAppearanceLightNavigationBars = useLightSystemBars
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            window.isStatusBarContrastEnforced = false
                            window.isNavigationBarContrastEnforced = false
                        }
                    }
                }

                DisposableEffect(this@MainActivity, applySystemBarsStyle) {
                    applySystemBarsStyle()
                    val observer = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_RESUME) {
                            applySystemBarsStyle()
                        }
                    }
                    lifecycle.addObserver(observer)
                    onDispose {
                        lifecycle.removeObserver(observer)
                    }
                }

                val fullScreenOverlayHost = remember { FullScreenOverlayHostState() }

                CompositionLocalProvider(LocalFullScreenOverlayHost provides fullScreenOverlayHost) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        if (mountMainContent) {
                            MainScreenView(
                                showSplash = showSplash,
                                pendingAlertCoinId = pendingAlertCoinId,
                                onConsumePendingAlertCoinId = { pendingAlertCoinId = null },
                                pendingOpenSimBot = pendingOpenSimBot,
                                onConsumePendingOpenSimBot = { pendingOpenSimBot = false },
                                pendingOpenBinance = pendingOpenBinance,
                                onConsumePendingOpenBinance = { pendingOpenBinance = false },
                                pendingOpenPortfolio = pendingOpenPortfolio,
                                onConsumePendingOpenPortfolio = { pendingOpenPortfolio = false },
                                settingsState = settingsState,
                                activeAlertsCount = activeAlertsCount,
                                onSelectThemeMode = settingsViewModel::setThemeMode,
                                onSelectLanguage = { language ->
                                    settingsViewModel.setLanguage(language) {
                                        this@MainActivity.recreate()
                                    }
                                },
                                onSelectCurrency = settingsViewModel::setCurrency,
                                onOpenOnboarding = { showOnboarding = true },
                                analyticsTracker = analyticsTracker,
                                rewardedAdController = rewardedAdController
                            )
                        }

                        fullScreenOverlayHost.content?.invoke()

                        AnimatedVisibility(
                            visible = isLoadingRewardedAd && !showSplash && !showOnboarding,
                            enter = fadeIn(animationSpec = tween(durationMillis = 160)),
                            exit = fadeOut(animationSpec = tween(durationMillis = 160))
                        ) {
                            RewardedAdLoadingOverlay()
                        }

                        AnimatedVisibility(
                            visible = showOnboarding,
                            enter = if (showSplash) {
                                EnterTransition.None
                            } else {
                                fadeIn(animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing))
                            },
                            exit = fadeOut(
                                animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing)
                            ) + scaleOut(
                                targetScale = 1.03f,
                                animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing)
                            )
                        ) {
                            OnboardingScreen(
                                onFinished = { granted ->
                                    lastKnownNotificationPermissionGranted = granted
                                    hasRequestedNotificationPermission = true
                                    if (granted) {
                                        simBotServiceController.refreshNotification()
                                    }
                                    settingsViewModel.completeOnboarding()
                                    mountMainContent = true
                                    showOnboarding = false
                                }
                            )
                        }

                        AnimatedVisibility(
                            visible = showSplash,
                            enter = EnterTransition.None,
                            exit = if (showOnboarding) {
                                // Seamless emerald-to-emerald dissolve straight into Onboarding page 0
                                fadeOut(animationSpec = tween(durationMillis = 380, easing = FastOutSlowInEasing))
                            } else {
                                fadeOut(
                                    animationSpec = tween(durationMillis = 440, easing = FastOutSlowInEasing)
                                ) + scaleOut(
                                    targetScale = 1.04f,
                                    animationSpec = tween(durationMillis = 440, easing = FastOutSlowInEasing)
                                )
                            }
                        ) {
                            SplashScreen(
                                startEntrance = startSplashEntrance,
                                onEntranceSettled = {
                                    if (!showOnboarding) {
                                        mountMainContent = true
                                    }
                                },
                                onSplashFinished = {
                                    if (!showOnboarding) {
                                        mountMainContent = true
                                    }
                                    showSplash = false
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        simBotSessionManager.onAppStarted()
        simBotServiceController.syncIfNeeded()
    }

    override fun onResume() {
        super.onResume()
        (rewardedAdController as? AdMobRewardedAdController)?.attachActivity(this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            val previouslyGranted = lastKnownNotificationPermissionGranted
            lastKnownNotificationPermissionGranted = granted
            if (previouslyGranted == false && granted) {
                simBotServiceController.refreshNotification()
            }
        }
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) {
            simBotSessionManager.onAppStopped()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractAlertCoinId(intent)?.let { coinId ->
            pendingAlertCoinId = coinId
        }
        if (extractOpenSimBot(intent)) {
            pendingOpenSimBot = true
        }
        if (extractOpenBinance(intent)) {
            pendingOpenBinance = true
        }
        if (extractOpenPortfolio(intent)) {
            pendingOpenPortfolio = true
        }
    }

    private fun extractAlertCoinId(intent: Intent?): String? =
        intent?.getStringExtra(EXTRA_ALERT_COIN_ID)?.trim()?.takeIf { it.isNotEmpty() }

    private fun extractOpenSimBot(intent: Intent?): Boolean =
        intent?.getBooleanExtra(EXTRA_OPEN_SIMBOT, false) == true

    private fun extractOpenBinance(intent: Intent?): Boolean =
        intent?.getBooleanExtra(EXTRA_OPEN_BINANCE, false) == true

    private fun extractOpenPortfolio(intent: Intent?): Boolean =
        intent?.getBooleanExtra(EXTRA_OPEN_PORTFOLIO, false) == true

    @Composable
    fun MainScreenView(
        showSplash: Boolean = false,
        pendingAlertCoinId: String? = null,
        onConsumePendingAlertCoinId: () -> Unit = {},
        pendingOpenSimBot: Boolean = false,
        onConsumePendingOpenSimBot: () -> Unit = {},
        pendingOpenBinance: Boolean = false,
        onConsumePendingOpenBinance: () -> Unit = {},
        pendingOpenPortfolio: Boolean = false,
        onConsumePendingOpenPortfolio: () -> Unit = {},
        settingsState: AppSettingsState = AppSettingsState(),
        activeAlertsCount: Int = 0,
        onSelectThemeMode: (AppThemeMode) -> Unit = {},
        onSelectLanguage: (AppLanguage) -> Unit = {},
        onSelectCurrency: (br.com.terras.app.common.settings.AppCurrency) -> Unit = {},
        onOpenOnboarding: () -> Unit = {},
        analyticsTracker: AnalyticsTracker = NoOpAnalyticsTracker,
        rewardedAdController: RewardedAdController = NoOpRewardedAdController
    ) {
        val navController = rememberNavController()
        val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
        val scope = rememberCoroutineScope()

        LaunchedEffect(pendingAlertCoinId, showSplash) {
            val coinId = pendingAlertCoinId?.takeIf { it.isNotBlank() } ?: return@LaunchedEffect
            if (!showSplash) {
                navController.navigate(Screen.CoinDetail(id = coinId)) {
                    launchSingleTop = true
                }
                onConsumePendingAlertCoinId()
            }
        }

        val bottomNavItems = listOf(
            BottomNavItem(stringResource(R.string.nav_market), R.drawable.storefront_24dp, Screen.CoinsList),
            BottomNavItem(stringResource(R.string.nav_portfolio), R.drawable.ic_portfolio_24dp, Screen.Portfolio),
            BottomNavItem(stringResource(R.string.nav_news), R.drawable.newspaper_24dp, Screen.Feeds),
        )

        val navBackStackEntry by navController.currentBackStackEntryAsState()
        val currentDestination = navBackStackEntry?.destination
        val isFullScreenDestination = currentDestination?.hierarchy?.any {
            it.hasRoute<Screen.CoinDetail>() ||
                it.hasRoute<Screen.WebView>() ||
                it.hasRoute<Screen.PriceAlerts>() ||
                it.hasRoute<Screen.PortfolioComparison>() ||
                it.hasRoute<Screen.SimBotReport>() ||
                it.hasRoute<Screen.BinanceLiveReport>()
        } == true
        val isOnHome = currentDestination?.hierarchy?.any {
            it.hasRoute<Screen.CoinsList>()
        } == true
        var menuIconAnimationState by rememberSaveable {
            mutableStateOf(
                if (showSplash) MenuIconAnimationState.Waiting else MenuIconAnimationState.Completed
            )
        }

        LaunchedEffect(isOnHome, showSplash, menuIconAnimationState) {
            if (isOnHome && !showSplash && menuIconAnimationState == MenuIconAnimationState.Waiting) {
                delay(180L)
                menuIconAnimationState = MenuIconAnimationState.Playing
            }
        }

        val showBottomBar = !isFullScreenDestination
        val currentShowBottomBar by rememberUpdatedState(showBottomBar)

        LaunchedEffect(showBottomBar) {
            if (!showBottomBar && drawerState.isOpen) {
                drawerState.close()
            }
        }

        BackHandler(enabled = drawerState.isOpen) {
            scope.launch { drawerState.close() }
        }

        val liquidGlassBackdrop = rememberLiquidGlassBackdropState()
        val isBackdropCaptureEnabled = showBottomBar && !showSplash
        LaunchedEffect(currentDestination?.route, isBackdropCaptureEnabled) {
            if (isBackdropCaptureEnabled) {
                withFrameNanos { }
                liquidGlassBackdrop.notifyBackdropChanged()
            }
        }

        var isBottomBarCollapsed by rememberSaveable { mutableStateOf(false) }
        val currentCollapsed by rememberUpdatedState(isBottomBarCollapsed)
        var accumulatedScrollPx by remember { mutableFloatStateOf(0f) }
        val collapseThresholdPx = with(LocalDensity.current) { 12.dp.toPx() }

        val nestedScrollConnection = remember(collapseThresholdPx, liquidGlassBackdrop) {
            object : NestedScrollConnection {
                override fun onPostScroll(
                    consumed: Offset,
                    available: Offset,
                    source: NestedScrollSource
                ): Offset {
                    if (currentShowBottomBar && (abs(consumed.y) > 0.5f || abs(consumed.x) > 0.5f)) {
                        liquidGlassBackdrop.notifyBackdropChanged()
                    }
                    if (source == NestedScrollSource.UserInput && currentShowBottomBar && !currentCollapsed) {
                        val deltaY = abs(consumed.y)
                        if (deltaY > 0.5f) {
                            accumulatedScrollPx += deltaY
                            if (accumulatedScrollPx >= collapseThresholdPx) {
                                isBottomBarCollapsed = true
                                accumulatedScrollPx = 0f
                            }
                        }
                    } else if (!currentShowBottomBar || currentCollapsed) {
                        accumulatedScrollPx = 0f
                    }
                    return Offset.Zero
                }
            }
        }

        val openDrawerCallback = remember(scope, drawerState) {
            {
                scope.launch { drawerState.open() }
                Unit
            }
        }

        ModalNavigationDrawer(
            drawerState = drawerState,
            gesturesEnabled = showBottomBar && !showSplash,
            drawerContent = {
                SettingsDrawerSheet(
                    settingsState = settingsState,
                    activeAlertsCount = activeAlertsCount,
                    onCloseDrawer = {
                        scope.launch { drawerState.close() }
                    },
                    onNavigateToAlerts = {
                        scope.launch {
                            drawerState.close()
                            navController.navigate(Screen.PriceAlerts) {
                                launchSingleTop = true
                            }
                        }
                    },
                    onSelectThemeMode = onSelectThemeMode,
                    onSelectLanguage = { language ->
                        scope.launch {
                            drawerState.close()
                            onSelectLanguage(language)
                        }
                    },
                    onSelectCurrency = onSelectCurrency,
                    onOpenOnboarding = {
                        scope.launch {
                            drawerState.close()
                            onOpenOnboarding()
                        }
                    }
                )
            }
        ) {
            CompositionLocalProvider(
                LocalOpenSettingsDrawer provides openDrawerCallback,
                LocalIsDrawerOpen provides drawerState.isOpen,
                LocalMenuIconAnimationState provides menuIconAnimationState,
                LocalOnMenuIconAnimationCompleted provides {
                    menuIconAnimationState = MenuIconAnimationState.Completed
                },
                LocalLiquidGlassBackdrop provides liquidGlassBackdrop
            ) {
                var localOpenSimBotRequest by remember { mutableStateOf(false) }
                var localOpenBinanceRequest by remember { mutableStateOf(false) }
                var localOpenPortfolioRequest by remember { mutableStateOf(false) }

                LaunchedEffect(pendingOpenSimBot, showSplash) {
                    if (pendingOpenSimBot && !showSplash) {
                        localOpenSimBotRequest = true
                        onConsumePendingOpenSimBot()
                    }
                }
                LaunchedEffect(pendingOpenBinance, showSplash) {
                    if (pendingOpenBinance && !showSplash) {
                        localOpenBinanceRequest = true
                        onConsumePendingOpenBinance()
                    }
                }
                LaunchedEffect(pendingOpenPortfolio, showSplash) {
                    if (pendingOpenPortfolio && !showSplash) {
                        localOpenPortfolioRequest = true
                        onConsumePendingOpenPortfolio()
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .nestedScroll(nestedScrollConnection)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .liquidGlassBackdropSource(
                                state = liquidGlassBackdrop,
                                enabled = isBackdropCaptureEnabled
                            )
                    ) {
                        NavigationGraph(
                            navController = navController,
                            analyticsTracker = analyticsTracker,
                            rewardedAdController = rewardedAdController,
                            openSimBotRequest = localOpenSimBotRequest,
                            onConsumeOpenSimBotRequest = { localOpenSimBotRequest = false },
                            openBinanceRequest = localOpenBinanceRequest,
                            onConsumeOpenBinanceRequest = { localOpenBinanceRequest = false },
                            openPortfolioRequest = localOpenPortfolioRequest,
                            onConsumeOpenPortfolioRequest = { localOpenPortfolioRequest = false }
                        )
                    }

                    AnimatedVisibility(
                        visible = showBottomBar,
                        enter = fadeIn() + slideInVertically { it },
                        exit = fadeOut() + slideOutVertically { it },
                        modifier = Modifier.align(Alignment.BottomCenter)
                    ) {
                        FloatBottomNavigation(
                            items = bottomNavItems,
                            navController = navController,
                            isCollapsed = isBottomBarCollapsed,
                            onExpandRequest = {
                                accumulatedScrollPx = 0f
                                isBottomBarCollapsed = false
                            },
                            backdropState = liquidGlassBackdrop
                        )
                    }
                }
            }
        }
    }

    @Composable
    private fun RewardedAdLoadingOverlay() {
        val blockerInteraction = remember { MutableInteractionSource() }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background.copy(alpha = 0.68f))
                .clickable(
                    interactionSource = blockerInteraction,
                    indication = null,
                    onClick = {}
                )
                .testTag("rewarded_ad_loading_overlay"),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.primary,
                border = BorderStroke(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                ),
                shadowElevation = 8.dp,
                modifier = Modifier
                    .padding(horizontal = 24.dp)
                    .widthIn(min = 220.dp, max = 320.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        strokeWidth = 2.5.dp,
                        color = MaterialTheme.colorScheme.scrim
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = stringResource(R.string.admob_rewarded_loading_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.surface
                        )
                        Text(
                            text = stringResource(R.string.admob_rewarded_loading_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    @ThemePreviews
    @Composable
    fun MainActivityPreview() {
        DSMTheme {
            MainScreenView()
        }
    }

    companion object {
        const val EXTRA_ALERT_COIN_ID = "extra_alert_coin_id"
        const val EXTRA_OPEN_SIMBOT = "extra_open_simbot"
        const val EXTRA_OPEN_BINANCE = "extra_open_binance"
        const val EXTRA_OPEN_PORTFOLIO = "extra_open_portfolio"
    }
}