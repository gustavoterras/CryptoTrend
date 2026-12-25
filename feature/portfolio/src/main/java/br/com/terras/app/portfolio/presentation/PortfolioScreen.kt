package br.com.terras.app.portfolio.presentation

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.terras.app.common.defaultContentLocale
import br.com.terras.app.common.formatMoney
import br.com.terras.app.common.localeForVsCurrency
import br.com.terras.app.cryptotrend.core.dsm.R
import br.com.terras.app.database.portfolio.PortfolioTransactionType
import br.com.terras.app.dsm.ui.annotation.ThemePreviews
import br.com.terras.app.dsm.ui.component.AllocationDonutChart
import br.com.terras.app.dsm.ui.component.AllocationSlice
import br.com.terras.app.dsm.ui.component.AnimatedAddFab
import br.com.terras.app.dsm.ui.component.AnimatedAiButton
import br.com.terras.app.dsm.ui.component.AppTabBar
import br.com.terras.app.dsm.ui.component.AppTabBarSkeleton
import br.com.terras.app.dsm.ui.component.AppTabItem
import br.com.terras.app.dsm.ui.component.OdometerText
import br.com.terras.app.dsm.ui.component.PullToRefreshWrapper
import br.com.terras.app.dsm.ui.component.RippleButton
import br.com.terras.app.dsm.ui.component.RippleButtonSize
import br.com.terras.app.dsm.ui.component.RippleButtonVariant
import br.com.terras.app.dsm.ui.component.SegmentedControl
import br.com.terras.app.dsm.ui.component.SegmentedControlSize
import br.com.terras.app.dsm.ui.component.SegmentedControlStyle
import br.com.terras.app.dsm.ui.component.ShimmerEffect
import br.com.terras.app.dsm.ui.component.EMPTY_STATE_WATERMARK_ALPHA
import br.com.terras.app.dsm.ui.component.EmptyStateWatermarkSize
import br.com.terras.app.dsm.ui.component.StickyHeaderView
import br.com.terras.app.dsm.ui.component.TrendColor
import br.com.terras.app.dsm.ui.component.WatermarkEmptyStateContent
import br.com.terras.app.simbot.presentation.BinanceLiveViewModel
import br.com.terras.app.simbot.presentation.BinancePortfolioContent
import br.com.terras.app.simbot.presentation.SimBotPortfolioContent
import br.com.terras.app.simbot.presentation.SimBotViewModel
import br.com.terras.app.dsm.ui.component.liquidGlassBackdropSource
import br.com.terras.app.dsm.ui.component.liquidGlassScrollSync
import br.com.terras.app.dsm.ui.component.portfolioChartPalette
import br.com.terras.app.dsm.ui.component.rememberLiquidGlassBackdropState
import br.com.terras.app.dsm.ui.theme.AppBottomSpacing
import br.com.terras.app.dsm.ui.theme.AppTopSpacing
import br.com.terras.app.dsm.ui.theme.DSMTheme
import br.com.terras.app.dsm.ui.theme.LocalActiveQuoteCurrency
import br.com.terras.app.dsm.ui.theme.MoneyFontFamily
import br.com.terras.app.dsm.ui.theme.asMoneyStyle
import br.com.terras.app.portfolio.domain.model.PortfolioHoldingVO
import br.com.terras.app.portfolio.domain.model.PortfolioSummaryVO
import br.com.terras.app.portfolio.domain.model.PortfolioTransactionVO
import br.com.terras.app.portfolio.domain.model.SelectableCoinVO
import br.com.terras.app.portfolio.presentation.PortfolioViewModel.PortfolioIntent
import br.com.terras.app.portfolio.presentation.PortfolioViewModel.PortfolioSubTab
import br.com.terras.app.portfolio.presentation.PortfolioViewModel.PortfolioUiState
import br.com.terras.app.portfolio.presentation.onchain.OnChainWalletViewModel
import br.com.terras.app.portfolio.presentation.onchain.PortfolioEmptyImportSection
import br.com.terras.app.portfolio.presentation.onchain.WatchOnlyMode
import br.com.terras.app.portfolio.presentation.onchain.WatchOnlyUiState
import com.airbnb.lottie.LottieProperty
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.LottieConstants
import com.airbnb.lottie.compose.rememberLottieComposition
import com.airbnb.lottie.compose.rememberLottieDynamicProperties
import com.airbnb.lottie.compose.rememberLottieDynamicProperty
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private const val PRIVACY_MASK_LONG = "••••••"
private const val PRIVACY_MASK_SHORT = "••••"

private val MoneySpanStyle = SpanStyle(
    fontFamily = MoneyFontFamily,
    fontFeatureSettings = "tnum"
)

@Composable
fun PortfolioActivityCompose(
    viewModel: PortfolioViewModel = hiltViewModel(),
    onChainViewModel: OnChainWalletViewModel = hiltViewModel(),
    simBotViewModel: SimBotViewModel = hiltViewModel(),
    binanceLiveViewModel: BinanceLiveViewModel = hiltViewModel(),
    requestedSimulatedTab: Boolean? = null,
    onConsumeRequestedSimulatedTab: () -> Unit = {},
    requestedBinanceTab: Boolean = false,
    onConsumeRequestedBinanceTab: () -> Unit = {},
    onOpenComparison: () -> Unit = {},
    onCoinClick: (String) -> Unit,
    onCoinPairClick: (coinId: String, tradingQuote: String) -> Unit = { coinId, _ -> onCoinClick(coinId) },
    onBinanceCoinPairClick: (coinId: String, tradingQuote: String) -> Unit = onCoinPairClick,
    onRequestAiAccess: (onUnlocked: () -> Unit) -> Unit = { it() },
    onOpenSimBotReport: () -> Unit = {},
    onOpenBinanceReport: () -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val watchOnlyState by onChainViewModel.watchOnlyState.collectAsStateWithLifecycle()
    val simBotAccount by simBotViewModel.account.collectAsStateWithLifecycle()
    val isSimBotActive by simBotViewModel.isBotActive.collectAsStateWithLifecycle()
    val isBinanceConnected by binanceLiveViewModel.isBinanceConnected.collectAsStateWithLifecycle()
    val binanceVaultState by binanceLiveViewModel.vaultState.collectAsStateWithLifecycle()
    val isTransactionEditorOpen by remember(viewModel) {
        viewModel.editorState.map { it.isOpen }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = false)
    var showAiSheet by remember { mutableStateOf(false) }

    val onIntent = remember(viewModel) { viewModel::handleIntent }
    val onOpenAiAnalysis = remember(viewModel, onRequestAiAccess) {
        {
            onRequestAiAccess {
                showAiSheet = true
                viewModel.handleIntent(PortfolioIntent.AnalyzePortfolioWithAi(forceRefresh = false))
            }
        }
    }

    val onStartEmptyImport = remember(onChainViewModel) {
        { onChainViewModel.resetWatchOnlySession(WatchOnlyMode.IMPORT_FROM_SCRATCH) }
    }
    val onEmptyImportAddressChange = remember(onChainViewModel) { onChainViewModel::onWatchOnlyAddressChanged }
    val onEmptyImportQrError = remember(onChainViewModel) { onChainViewModel::onWatchOnlyQrError }
    val onEmptyImportFetch = remember(onChainViewModel) { onChainViewModel::fetchWatchOnlyWallet }
    val onEmptyImportRequestAi = remember(onChainViewModel, onRequestAiAccess) {
        {
            onRequestAiAccess {
                onChainViewModel.requestOnChainAiDiagnostic()
            }
        }
    }
    val onEmptyImportConfirm = remember(onChainViewModel) {
        { onChainViewModel.confirmImportFromScratch() }
    }

    PortfolioScreenContent(
        uiState = uiState,
        watchOnlyState = watchOnlyState,
        isAddTransactionOpen = isTransactionEditorOpen,
        hasSimBotSession = simBotAccount != null,
        isSimBotActive = isSimBotActive,
        isBinanceConnected = isBinanceConnected,
        isBinanceLiveActive = binanceVaultState.isLiveBotActive,
        requestedSimulatedTab = requestedSimulatedTab,
        onConsumeRequestedSimulatedTab = onConsumeRequestedSimulatedTab,
        requestedBinanceTab = requestedBinanceTab,
        onConsumeRequestedBinanceTab = onConsumeRequestedBinanceTab,
        onIntent = onIntent,
        onCoinClick = onCoinClick,
        onCoinPairClick = onCoinPairClick,
        onBinanceCoinPairClick = onBinanceCoinPairClick,
        onOpenAiAnalysis = onOpenAiAnalysis,
        onOpenComparison = onOpenComparison,
        onStartEmptyImport = onStartEmptyImport,
        onEmptyImportAddressChange = onEmptyImportAddressChange,
        onEmptyImportQrError = onEmptyImportQrError,
        onEmptyImportFetch = onEmptyImportFetch,
        onEmptyImportRequestAi = onEmptyImportRequestAi,
        onEmptyImportConfirm = onEmptyImportConfirm,
        onEmptyImportReset = onStartEmptyImport,
        onOpenSimBotReport = onOpenSimBotReport,
        onOpenBinanceReport = onOpenBinanceReport
    )

    if (showAiSheet) {
        val contentState = uiState as? PortfolioUiState.Content
        if (contentState != null) {
            PortfolioAiAnalysisHost(
                viewModel = viewModel,
                holdings = contentState.snapshot.holdings,
                assetCount = contentState.snapshot.summary.assetCount,
                totalBalanceFormatted = if (contentState.isPrivacyMode) {
                    PRIVACY_MASK_LONG
                } else {
                    contentState.snapshot.summary.totalValueFormatted
                },
                isPrivacyMode = contentState.isPrivacyMode,
                onOpenCoinDetail = onCoinClick,
                onOpenTransaction = { coin ->
                    viewModel.handleIntent(
                        PortfolioIntent.OpenNewTransaction(
                            prefilledCoin = coin,
                            lockCoin = false
                        )
                    )
                },
                onDismiss = { showAiSheet = false }
            )
        }
    }

    PortfolioTransactionSheetHost(
        viewModel = viewModel,
        onIntent = onIntent
    )

    PortfolioDeleteDialogsHost(
        viewModel = viewModel,
        onIntent = onIntent
    )
}

@Composable
private fun PortfolioAiAnalysisHost(
    viewModel: PortfolioViewModel,
    holdings: List<PortfolioHoldingVO>,
    assetCount: Int,
    totalBalanceFormatted: String,
    isPrivacyMode: Boolean,
    onOpenCoinDetail: (String) -> Unit,
    onOpenTransaction: (SelectableCoinVO?) -> Unit,
    onDismiss: () -> Unit
) {
    val aiAnalysisState by viewModel.aiPortfolioAnalysis.collectAsStateWithLifecycle()
    val historyEntries by viewModel.aiPortfolioHistory.collectAsStateWithLifecycle()
    val selectedHistoryId by viewModel.selectedPortfolioHistoryId.collectAsStateWithLifecycle()
    val followUpTurns by viewModel.aiPortfolioFollowUps.collectAsStateWithLifecycle()
    val coinIconsBySymbol by viewModel.coinIconsBySymbol.collectAsStateWithLifecycle()
    PortfolioAiAnalysisSheet(
        assetCount = assetCount,
        totalBalanceFormatted = totalBalanceFormatted,
        state = aiAnalysisState,
        holdings = holdings,
        coinIconsBySymbol = coinIconsBySymbol,
        historyEntries = historyEntries,
        selectedHistoryId = selectedHistoryId,
        followUpTurns = followUpTurns,
        isPrivacyMode = isPrivacyMode,
        onSelectHistory = { historyId ->
            viewModel.handleIntent(PortfolioIntent.SelectPortfolioHistory(historyId))
        },
        onAskFollowUp = { question ->
            viewModel.handleIntent(PortfolioIntent.AskPortfolioFollowUp(question))
        },
        onOpenCoinDetail = onOpenCoinDetail,
        onOpenTransaction = onOpenTransaction,
        onRetry = {
            viewModel.handleIntent(PortfolioIntent.AnalyzePortfolioWithAi(forceRefresh = true))
        },
        onDismiss = onDismiss
    )
}

@Composable
private fun PortfolioTransactionSheetHost(
    viewModel: PortfolioViewModel,
    onIntent: (PortfolioIntent) -> Unit
) {
    val editorState by viewModel.editorState.collectAsStateWithLifecycle()
    val pickerState by viewModel.coinPickerState.collectAsStateWithLifecycle()
    PortfolioTransactionSheet(
        editorState = editorState,
        pickerState = pickerState,
        onIntent = onIntent
    )
}

@Composable
private fun PortfolioDeleteDialogsHost(
    viewModel: PortfolioViewModel,
    onIntent: (PortfolioIntent) -> Unit
) {
    val pendingDelete by viewModel.pendingDeleteTransaction.collectAsStateWithLifecycle()
    val deleteError by viewModel.deleteErrorMessage.collectAsStateWithLifecycle()

    pendingDelete?.let { tx ->
        AlertDialog(
            onDismissRequest = { onIntent(PortfolioIntent.DismissDeleteDialog) },
            containerColor = MaterialTheme.colorScheme.primary,
            titleContentColor = MaterialTheme.colorScheme.surface,
            textContentColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
            title = { Text(stringResource(R.string.portfolio_delete_dialog_title)) },
            text = {
                val typeLabel = when (tx.type) {
                    PortfolioTransactionType.BUY -> stringResource(R.string.portfolio_type_buy_lower)
                    PortfolioTransactionType.SELL -> stringResource(R.string.portfolio_type_sell_lower)
                    PortfolioTransactionType.TRANSFER_IN -> stringResource(R.string.portfolio_type_transfer_in_lower)
                    PortfolioTransactionType.TRANSFER_OUT -> stringResource(R.string.portfolio_type_transfer_out_lower)
                }
                Text(
                    stringResource(
                        R.string.portfolio_delete_dialog_message,
                        typeLabel,
                        tx.quantityFormatted,
                        tx.coinSymbol,
                        tx.totalValueFormatted
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = { onIntent(PortfolioIntent.ConfirmDeleteTransaction) },
                    modifier = Modifier.testTag("portfolio_confirm_delete_btn")
                ) {
                    Text(
                        text = stringResource(R.string.action_delete),
                        color = TrendColor.DOWN.textColor,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { onIntent(PortfolioIntent.DismissDeleteDialog) }) {
                    Text(stringResource(R.string.action_cancel), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        )
    }

    deleteError?.let { msg ->
        AlertDialog(
            onDismissRequest = { onIntent(PortfolioIntent.ClearDeleteError) },
            containerColor = MaterialTheme.colorScheme.primary,
            titleContentColor = MaterialTheme.colorScheme.surface,
            textContentColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
            title = { Text(stringResource(R.string.portfolio_protected_dialog_title)) },
            text = { Text(msg) },
            confirmButton = {
                RippleButton(
                    text = stringResource(R.string.dialog_alert_acknowledge),
                    onClick = { onIntent(PortfolioIntent.ClearDeleteError) }
                )
            }
        )
    }
}

@Composable
fun PortfolioScreenContent(
    uiState: PortfolioUiState,
    onIntent: (PortfolioIntent) -> Unit,
    onCoinClick: (String) -> Unit,
    onCoinPairClick: (coinId: String, tradingQuote: String) -> Unit = { coinId, _ -> onCoinClick(coinId) },
    onBinanceCoinPairClick: (coinId: String, tradingQuote: String) -> Unit = onCoinPairClick,
    onOpenAiAnalysis: () -> Unit = {},
    onOpenComparison: () -> Unit = {},
    isAddTransactionOpen: Boolean = false,
    watchOnlyState: WatchOnlyUiState = WatchOnlyUiState(),
    onStartEmptyImport: () -> Unit = {},
    onEmptyImportAddressChange: (String) -> Unit = {},
    onEmptyImportQrError: (String?) -> Unit = {},
    onEmptyImportFetch: () -> Unit = {},
    onEmptyImportRequestAi: () -> Unit = {},
    onEmptyImportConfirm: () -> Unit = {},
    onEmptyImportReset: () -> Unit = {},
    hasSimBotSession: Boolean = false,
    isSimBotActive: Boolean = false,
    isBinanceConnected: Boolean = false,
    isBinanceLiveActive: Boolean = false,
    requestedSimulatedTab: Boolean? = null,
    onConsumeRequestedSimulatedTab: () -> Unit = {},
    requestedBinanceTab: Boolean = false,
    onConsumeRequestedBinanceTab: () -> Unit = {},
    onOpenSimBotReport: () -> Unit = {},
    onOpenBinanceReport: () -> Unit = {}
) {
    val addFabBackdrop = rememberLiquidGlassBackdropState()
    var selectedTab by rememberSaveable { mutableStateOf(PortfolioTabMode.PERSONAL) }
    var showPersonalSettingsSheet by remember { mutableStateOf(false) }
    var showSimBotSettingsSheet by remember { mutableStateOf(false) }
    var showBinanceControlSheet by remember { mutableStateOf(false) }

    LaunchedEffect(requestedSimulatedTab) {
        val target = requestedSimulatedTab ?: return@LaunchedEffect
        selectedTab = if (target) PortfolioTabMode.SIMULATED else PortfolioTabMode.PERSONAL
        onConsumeRequestedSimulatedTab()
    }

    LaunchedEffect(requestedBinanceTab) {
        if (!requestedBinanceTab) return@LaunchedEffect
        selectedTab = PortfolioTabMode.BINANCE
        onConsumeRequestedBinanceTab()
    }

    val isSimulatedTab = selectedTab == PortfolioTabMode.SIMULATED
    val isBinanceTab = selectedTab == PortfolioTabMode.BINANCE

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            StickyHeaderView(
                title = stringResource(R.string.nav_portfolio),
                centerContent = {
                    PortfolioModeSwitcher(
                        selectedTab = selectedTab,
                        isBotActive = isSimBotActive,
                        isBinanceLiveActive = isBinanceLiveActive,
                        onSelectTab = { selectedTab = it }
                    )
                },
                trailingAction = when {
                    isBinanceTab -> {
                        if (isBinanceConnected) {
                            {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(0.dp)
                                ) {
                                    IconButton(
                                        onClick = onOpenBinanceReport,
                                        modifier = Modifier
                                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                            .testTag("binance_topbar_report_btn")
                                    ) {
                                        Icon(
                                            painter = painterResource(id = R.drawable.ic_bar_chart_24dp),
                                            contentDescription = stringResource(R.string.simbot_action_report),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(21.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { showBinanceControlSheet = true },
                                        modifier = Modifier
                                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                            .testTag("binance_topbar_controls_btn")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Settings,
                                            contentDescription = stringResource(R.string.binance_controls_cd),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(21.dp)
                                        )
                                    }
                                }
                            }
                        } else {
                            null
                        }
                    }
                    isSimulatedTab -> {
                        if (hasSimBotSession) {
                            {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(0.dp)
                                ) {
                                    IconButton(
                                        onClick = onOpenSimBotReport,
                                        modifier = Modifier
                                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                            .testTag("simbot_topbar_report_btn")
                                    ) {
                                        Icon(
                                            painter = painterResource(id = R.drawable.ic_bar_chart_24dp),
                                            contentDescription = stringResource(R.string.simbot_action_report),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(21.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { showSimBotSettingsSheet = true },
                                        modifier = Modifier
                                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                            .testTag("simbot_topbar_settings_btn")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Settings,
                                            contentDescription = stringResource(R.string.simbot_settings_cd),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(21.dp)
                                        )
                                    }
                                }
                            }
                        } else {
                            null
                        }
                    }
                    else -> {
                        if (uiState is PortfolioUiState.Content) {
                            {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(0.dp)
                                ) {
                                    AnimatedAiButton(
                                        onClick = onOpenAiAnalysis,
                                        testTag = "portfolio_ai_analysis_button"
                                    )
                                    IconButton(
                                        onClick = { showPersonalSettingsSheet = true },
                                        modifier = Modifier
                                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                            .testTag("portfolio_topbar_settings_btn")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Settings,
                                            contentDescription = stringResource(R.string.portfolio_settings_cd),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(21.dp)
                                        )
                                    }
                                }
                            }
                        } else {
                            null
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            if (selectedTab == PortfolioTabMode.PERSONAL && uiState is PortfolioUiState.Content) {
                AnimatedAddFab(
                    onClick = { onIntent(PortfolioIntent.OpenNewTransaction()) },
                    isSelected = isAddTransactionOpen,
                    testTag = "portfolio_add_fab",
                    backdropState = addFabBackdrop
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .liquidGlassBackdropSource(
                    state = addFabBackdrop,
                    enabled = selectedTab == PortfolioTabMode.PERSONAL && uiState is PortfolioUiState.Content
                )
                .liquidGlassScrollSync(
                    state = addFabBackdrop,
                    enabled = selectedTab == PortfolioTabMode.PERSONAL && uiState is PortfolioUiState.Content
                )
        ) {
            if (isBinanceTab) {
                BinancePortfolioContent(
                    topPadding = innerPadding.calculateTopPadding(),
                    showControlSheet = showBinanceControlSheet,
                    onDismissControlSheet = { showBinanceControlSheet = false },
                    onVaultRevoked = {
                        showBinanceControlSheet = false
                    },
                    onCoinClick = onCoinClick,
                    onCoinPairClick = onCoinPairClick,
                    onLiveCoinPairClick = onBinanceCoinPairClick,
                    coinAvatar = { imageUrl, symbol, sizeDp ->
                        CoinAvatar(
                            imageUrl = imageUrl,
                            symbol = symbol,
                            sizeDp = sizeDp
                        )
                    }
                )
            } else if (isSimulatedTab) {
                SimBotPortfolioContent(
                    topPadding = innerPadding.calculateTopPadding(),
                    onOpenReport = onOpenSimBotReport,
                    onCoinClick = onCoinClick,
                    onCoinPairClick = onCoinPairClick,
                    showSettingsSheet = showSimBotSettingsSheet,
                    onDismissSettingsSheet = { showSimBotSettingsSheet = false },
                    coinAvatar = { imageUrl, symbol, sizeDp ->
                        CoinAvatar(
                            imageUrl = imageUrl,
                            symbol = symbol,
                            sizeDp = sizeDp
                        )
                    }
                )
            } else when (uiState) {
                is PortfolioUiState.Loading -> {
                    PortfolioLoadingView(topPadding = innerPadding.calculateTopPadding())
                }
                is PortfolioUiState.Empty -> {
                    PortfolioEmptyView(
                        topPadding = innerPadding.calculateTopPadding(),
                        watchOnlyState = watchOnlyState,
                        onAddFirstOperation = { onIntent(PortfolioIntent.OpenNewTransaction()) },
                        onStartEmptyImport = onStartEmptyImport,
                        onEmptyImportAddressChange = onEmptyImportAddressChange,
                        onEmptyImportQrError = onEmptyImportQrError,
                        onEmptyImportFetch = onEmptyImportFetch,
                        onEmptyImportRequestAi = onEmptyImportRequestAi,
                        onEmptyImportConfirm = onEmptyImportConfirm,
                        onEmptyImportReset = onEmptyImportReset
                    )
                }
                is PortfolioUiState.Content -> {
                    PullToRefreshWrapper(
                        isRefreshing = uiState.isRefreshing,
                        onRefresh = { onIntent(PortfolioIntent.Refresh) },
                        indicatorTopPadding = innerPadding.calculateTopPadding(),
                        indicatorTestTag = "portfolio_pull_to_refresh"
                    ) {
                        PortfolioSuccessContent(
                            state = uiState,
                            topPadding = innerPadding.calculateTopPadding(),
                            onIntent = onIntent,
                            onCoinClick = onCoinClick,
                            onOpenAiAnalysis = onOpenAiAnalysis,
                            onOpenComparison = onOpenComparison
                        )
                    }
                }
            }
        }
    }

    if (showPersonalSettingsSheet) {
        val contentState = uiState as? PortfolioUiState.Content
        if (contentState != null) {
            PersonalPortfolioSettingsSheet(
                isPrivacyMode = contentState.isPrivacyMode,
                onTogglePrivacy = {
                    onIntent(PortfolioIntent.TogglePrivacyMode)
                    showPersonalSettingsSheet = false
                },
                onDismiss = { showPersonalSettingsSheet = false }
            )
        } else {
            showPersonalSettingsSheet = false
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PersonalPortfolioSettingsSheet(
    isPrivacyMode: Boolean,
    onTogglePrivacy: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val statusBarTopPadding = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        windowInsets = WindowInsets(0, 0, 0, 0),
        modifier = Modifier
            .padding(top = statusBarTopPadding)
            .testTag("personal_portfolio_settings_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .align(Alignment.CenterHorizontally)
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = AppBottomSpacing.BottomActionPadding),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = stringResource(R.string.portfolio_settings_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.surface
            )
            Spacer(modifier = Modifier.height(2.dp))
            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(onClick = onTogglePrivacy)
                    .padding(vertical = 8.dp)
                    .testTag("portfolio_privacy_toggle"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    painter = painterResource(
                        id = if (isPrivacyMode) {
                            R.drawable.ic_visibility_off_24dp
                        } else {
                            R.drawable.ic_visibility_24dp
                        }
                    ),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.scrim,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = stringResource(
                        if (isPrivacyMode) {
                            R.string.portfolio_settings_privacy_show
                        } else {
                            R.string.portfolio_settings_privacy_hide
                        }
                    ),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

private enum class PortfolioTabMode {
    PERSONAL,
    SIMULATED,
    BINANCE
}

private fun floorMod3(value: Int): Int = ((value % 3) + 3) % 3

private fun lerpFloat(start: Float, stop: Float, fraction: Float): Float =
    start + (stop - start) * fraction

@Composable
private fun PortfolioModeSwitcher(
    selectedTab: PortfolioTabMode,
    isBotActive: Boolean,
    isBinanceLiveActive: Boolean,
    onSelectTab: (PortfolioTabMode) -> Unit
) {
    val realCd = stringResource(R.string.simbot_mode_real_cd)
    val botCd = stringResource(R.string.simbot_mode_bot_cd)
    val binanceCd = stringResource(R.string.binance_tab_cd)

    val tabs = remember { PortfolioTabMode.entries }
    val carouselWidth = 148.dp
    val slotStep = 48.dp
    val density = LocalDensity.current
    val stepPx = with(density) { slotStep.toPx() }
    val coroutineScope = rememberCoroutineScope()
    val latestOnSelectTab by rememberUpdatedState(onSelectTab)

    val carouselOffset = remember { Animatable(selectedTab.ordinal.toFloat()) }
    var settledStep by remember { mutableIntStateOf(selectedTab.ordinal) }

    val carouselSpring = remember {
        spring<Float>(
            dampingRatio = 0.78f,
            stiffness = Spring.StiffnessMedium
        )
    }

    LaunchedEffect(selectedTab) {
        val currentMod = floorMod3(settledStep)
        val targetIdx = selectedTab.ordinal
        if (currentMod != targetIdx) {
            val diff = floorMod3(targetIdx - currentMod)
            val signedDelta = if (diff == 2) -1 else diff
            settledStep += signedDelta
        }
        carouselOffset.animateTo(
            targetValue = settledStep.toFloat(),
            animationSpec = carouselSpring
        )
    }

    val centerPillTargetColor = when (selectedTab) {
        PortfolioTabMode.PERSONAL -> MaterialTheme.colorScheme.scrim.copy(alpha = 0.16f)
        PortfolioTabMode.SIMULATED,
        PortfolioTabMode.BINANCE -> MaterialTheme.colorScheme.inversePrimary.copy(alpha = 0.20f)
    }
    val centerPillBorderTargetColor = when (selectedTab) {
        PortfolioTabMode.PERSONAL -> MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f)
        PortfolioTabMode.SIMULATED,
        PortfolioTabMode.BINANCE -> MaterialTheme.colorScheme.inversePrimary.copy(alpha = 0.36f)
    }
    val centerPillColor by animateColorAsState(
        targetValue = centerPillTargetColor,
        animationSpec = tween(durationMillis = 220),
        label = "portfolioCarouselPillBg"
    )
    val centerPillBorderColor by animateColorAsState(
        targetValue = centerPillBorderTargetColor,
        animationSpec = tween(durationMillis = 220),
        label = "portfolioCarouselPillBorder"
    )

    val activeAccentPersonal = MaterialTheme.colorScheme.scrim
    val activeAccentGold = MaterialTheme.colorScheme.inversePrimary
    val liveDotColor = MaterialTheme.colorScheme.scrim
    val inactiveTint = MaterialTheme.colorScheme.onSurfaceVariant

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.tertiary,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .width(carouselWidth)
            .height(48.dp)
            .testTag("portfolio_mode_carousel")
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(18.dp))
                .pointerInput(stepPx) {
                    var startStep = settledStep
                    var totalDragSlots = 0f
                    detectHorizontalDragGestures(
                        onDragStart = {
                            startStep = settledStep
                            totalDragSlots = 0f
                            coroutineScope.launch { carouselOffset.stop() }
                        },
                        onDragCancel = {
                            coroutineScope.launch {
                                carouselOffset.animateTo(settledStep.toFloat(), carouselSpring)
                            }
                        },
                        onDragEnd = {
                            val currentValue = carouselOffset.value
                            var targetStep = currentValue.roundToInt()
                            if (targetStep == startStep && abs(totalDragSlots) >= 0.22f) {
                                targetStep = startStep + if (totalDragSlots > 0f) 1 else -1
                            }
                            settledStep = targetStep
                            val targetTab = tabs[floorMod3(targetStep)]
                            latestOnSelectTab(targetTab)
                            coroutineScope.launch {
                                carouselOffset.animateTo(targetStep.toFloat(), carouselSpring)
                            }
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            val deltaSlots = -dragAmount / stepPx
                            totalDragSlots += deltaSlots
                            coroutineScope.launch {
                                carouselOffset.snapTo(carouselOffset.value + deltaSlots)
                            }
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            // Fixed center focal lens pill — active tab always glides into center
            Box(
                modifier = Modifier
                    .size(width = 42.dp, height = 32.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(centerPillColor)
                    .border(
                        width = 0.75.dp,
                        color = centerPillBorderColor,
                        shape = RoundedCornerShape(16.dp)
                    )
            )

            val currentOffset = carouselOffset.value
            tabs.forEach { tab ->
                val raw = ((tab.ordinal - currentOffset) % 3f + 3f) % 3f
                val rel = if (raw >= 1.5f) raw - 3f else raw
                val absRel = abs(rel)

                val centerWeight = (1f - absRel.coerceIn(0f, 1f))
                val itemScale = if (absRel <= 1f) {
                    lerpFloat(0.82f, 1.06f, centerWeight)
                } else {
                    val edgeProgress = ((absRel - 1f) / 0.5f).coerceIn(0f, 1f)
                    lerpFloat(0.82f, 0.62f, edgeProgress)
                }
                val itemAlpha = if (absRel <= 1f) {
                    lerpFloat(0.62f, 1f, centerWeight)
                } else {
                    val edgeProgress = ((absRel - 1f) / 0.42f).coerceIn(0f, 1f)
                    lerpFloat(0.62f, 0f, edgeProgress)
                }

                val activeTint = when (tab) {
                    PortfolioTabMode.PERSONAL -> activeAccentPersonal
                    PortfolioTabMode.SIMULATED,
                    PortfolioTabMode.BINANCE -> activeAccentGold
                }
                val restingTint = when (tab) {
                    PortfolioTabMode.PERSONAL -> inactiveTint
                    PortfolioTabMode.SIMULATED -> if (isBotActive) liveDotColor else inactiveTint
                    PortfolioTabMode.BINANCE -> if (isBinanceLiveActive) liveDotColor else inactiveTint
                }
                val iconTint = lerp(restingTint, activeTint, centerWeight)

                val iconRes = when (tab) {
                    PortfolioTabMode.PERSONAL -> R.drawable.person_24dp
                    PortfolioTabMode.SIMULATED -> R.drawable.ic_sim_bot_24dp
                    PortfolioTabMode.BINANCE -> R.drawable.ic_binance_24dp
                }
                val tabCd = when (tab) {
                    PortfolioTabMode.PERSONAL -> realCd
                    PortfolioTabMode.SIMULATED -> botCd
                    PortfolioTabMode.BINANCE -> binanceCd
                }
                val tabTag = when (tab) {
                    PortfolioTabMode.PERSONAL -> "portfolio_tab_real"
                    PortfolioTabMode.SIMULATED -> "portfolio_tab_simulated"
                    PortfolioTabMode.BINANCE -> "portfolio_tab_binance"
                }
                val showLiveDot = when (tab) {
                    PortfolioTabMode.PERSONAL -> false
                    PortfolioTabMode.SIMULATED -> isBotActive
                    PortfolioTabMode.BINANCE -> isBinanceLiveActive
                }

                val xOffsetPx = (rel * stepPx).roundToInt()

                Box(
                    modifier = Modifier
                        .zIndex(2f - absRel)
                        .offset { IntOffset(x = xOffsetPx, y = 0) }
                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(
                            role = Role.Tab,
                            onClick = { onSelectTab(tab) }
                        )
                        .semantics {
                            contentDescription = tabCd
                            selected = tab == selectedTab
                        }
                        .testTag(tabTag),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 40.dp, height = 30.dp)
                            .graphicsLayer {
                                scaleX = itemScale
                                scaleY = itemScale
                                alpha = itemAlpha
                                rotationY = -rel * 14f
                                cameraDistance = 14f * density.density
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(id = iconRes),
                            contentDescription = null,
                            tint = iconTint,
                            modifier = Modifier.size(18.dp)
                        )
                        if (showLiveDot) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(top = 4.dp, end = 6.dp)
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(liveDotColor)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PortfolioLoadingView(topPadding: Dp) {
    val shimmerBrush = ShimmerEffect()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(top = topPadding, bottom = 116.dp)
            .testTag("portfolio_loading_skeleton")
    ) {
        // PortfolioSummaryHeader skeleton
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = 18.dp,
                    end = 18.dp,
                    top = AppTopSpacing.ContentTopPadding,
                    bottom = 14.dp
                ),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 76.dp, height = 13.dp)
                        .clip(CircleShape)
                        .background(shimmerBrush)
                )
                Box(
                    modifier = Modifier
                        .size(width = 184.dp, height = 36.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(shimmerBrush)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 76.dp, height = 12.dp)
                            .clip(CircleShape)
                            .background(shimmerBrush)
                    )
                    Box(
                        modifier = Modifier
                            .size(width = 44.dp, height = 12.dp)
                            .clip(CircleShape)
                            .background(shimmerBrush)
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    listOf(84.dp, 64.dp, 60.dp).forEach { valueWidth ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(width = 54.dp, height = 11.dp)
                                    .clip(CircleShape)
                                    .background(shimmerBrush)
                            )
                            Box(
                                modifier = Modifier
                                    .size(width = valueWidth, height = 11.dp)
                                    .clip(CircleShape)
                                    .background(shimmerBrush)
                            )
                        }
                    }
                }
            }
        }

        HorizontalDivider(
            thickness = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant
        )

        // Subtab bar skeleton matching AppTabBar (Ativos | Evolução | Histórico)
        AppTabBarSkeleton(
            tabLabelWidths = listOf(42.dp, 54.dp, 52.dp),
            showIcons = true,
            selectedTabIndex = 0,
            brush = shimmerBrush
        )

        // Allocation section skeleton (title + donut ring + legend pills)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(width = 76.dp, height = 16.dp)
                    .clip(CircleShape)
                    .background(shimmerBrush)
            )

            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val isCompact = maxWidth < 360.dp
                val donutBoxSize = if (isCompact) 168.dp else 188.dp
                val canvasSize = if (isCompact) 158.dp else 178.dp
                val baseStrokeDp = if (isCompact) 18.dp else 21.dp
                val selectedStrokeDp = if (isCompact) 23.dp else 27.dp

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(if (isCompact) 12.dp else 16.dp)
                ) {
                    Box(
                        modifier = Modifier.size(donutBoxSize),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.size(canvasSize)) {
                            val maxStrokePx = selectedStrokeDp.toPx()
                            val arcDiameter = size.minDimension - maxStrokePx
                            val topLeft = Offset(
                                x = (size.width - arcDiameter) / 2f,
                                y = (size.height - arcDiameter) / 2f
                            )
                            drawArc(
                                brush = shimmerBrush,
                                startAngle = 0f,
                                sweepAngle = 360f,
                                useCenter = false,
                                topLeft = topLeft,
                                size = Size(arcDiameter, arcDiameter),
                                style = Stroke(width = baseStrokeDp.toPx())
                            )
                        }

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(width = 48.dp, height = 10.dp)
                                    .clip(CircleShape)
                                    .background(shimmerBrush)
                            )
                            Box(
                                modifier = Modifier
                                    .size(width = 74.dp, height = 18.dp)
                                    .clip(CircleShape)
                                    .background(shimmerBrush)
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        repeat(4) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(26.dp)
                                    .clip(CircleShape)
                                    .background(shimmerBrush)
                            )
                        }
                    }
                }
            }
        }

        HorizontalDivider(
            modifier = Modifier.padding(horizontal = 18.dp),
            thickness = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant
        )

        // HoldingRow skeletons
        repeat(3) { index ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 18.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1.35f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(shimmerBrush)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Box(
                            modifier = Modifier
                                .size(width = 96.dp, height = 14.dp)
                                .clip(CircleShape)
                                .background(shimmerBrush)
                        )
                        Box(
                            modifier = Modifier
                                .size(width = 124.dp, height = 11.dp)
                                .clip(CircleShape)
                                .background(shimmerBrush)
                        )
                    }
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 8.dp),
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 76.dp, height = 14.dp)
                            .clip(CircleShape)
                            .background(shimmerBrush)
                    )
                    Box(
                        modifier = Modifier
                            .size(width = 88.dp, height = 11.dp)
                            .clip(CircleShape)
                            .background(shimmerBrush)
                    )
                }
                Box(
                    modifier = Modifier.size(48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(shimmerBrush)
                    )
                }
            }
            if (index != 2) {
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 18.dp),
                    thickness = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant
                )
            }
        }
    }
}

@Composable
private fun PortfolioEmptyView(
    topPadding: Dp,
    watchOnlyState: WatchOnlyUiState,
    onAddFirstOperation: () -> Unit,
    onStartEmptyImport: () -> Unit,
    onEmptyImportAddressChange: (String) -> Unit,
    onEmptyImportQrError: (String?) -> Unit,
    onEmptyImportFetch: () -> Unit,
    onEmptyImportRequestAi: () -> Unit,
    onEmptyImportConfirm: () -> Unit,
    onEmptyImportReset: () -> Unit
) {
    var showInlineImport by remember { mutableStateOf(false) }
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val imeBottom = WindowInsets.ime.asPaddingValues().calculateBottomPadding()
    val effectiveBottomPadding = maxOf(
        imeBottom + AppBottomSpacing.BottomActionPadding,
        navBarBottom + AppBottomSpacing.FloatingNavClearance
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(
                start = 20.dp,
                end = 20.dp,
                top = topPadding + AppTopSpacing.ContentTopPadding,
                bottom = effectiveBottomPadding
            ),
        contentAlignment = Alignment.TopCenter
    ) {
        AnimatedContent(
            targetState = showInlineImport,
            label = "portfolio_empty_mode_transition",
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 460.dp)
        ) { isImporting ->
            if (isImporting) {
                PortfolioEmptyImportSection(
                    state = watchOnlyState,
                    onAddressChange = onEmptyImportAddressChange,
                    onQrError = onEmptyImportQrError,
                    onFetchWallet = onEmptyImportFetch,
                    onRequestAiDiagnostic = onEmptyImportRequestAi,
                    onConfirmImport = onEmptyImportConfirm,
                    onResetSession = onEmptyImportReset,
                    onBack = {
                        showInlineImport = false
                        onEmptyImportReset()
                    }
                )
            } else {
                PortfolioEmptyChoiceSection(
                    onAddManually = onAddFirstOperation,
                    onImportWallet = {
                        onStartEmptyImport()
                        showInlineImport = true
                    }
                )
            }
        }
    }
}

@Composable
private fun PortfolioEmptyChoiceSection(
    onAddManually: () -> Unit,
    onImportWallet: () -> Unit
) {
    val composition by rememberLottieComposition(
        LottieCompositionSpec.RawRes(R.raw.portfolio_empty_yield)
    )
    val watermarkBaseArgb = MaterialTheme.colorScheme.onSurfaceVariant.toArgb()
    val watermarkAccentArgb = MaterialTheme.colorScheme.scrim.toArgb()
    val dynamicProperties = rememberLottieDynamicProperties(
        rememberLottieDynamicProperty(
            property = LottieProperty.COLOR,
            value = watermarkBaseArgb,
            keyPath = arrayOf("**", "YieldBaseFill")
        ),
        rememberLottieDynamicProperty(
            property = LottieProperty.COLOR,
            value = watermarkBaseArgb,
            keyPath = arrayOf("**", "YieldSoftFill")
        ),
        rememberLottieDynamicProperty(
            property = LottieProperty.COLOR,
            value = watermarkBaseArgb,
            keyPath = arrayOf("**", "YieldBaseStroke")
        ),
        rememberLottieDynamicProperty(
            property = LottieProperty.STROKE_COLOR,
            value = watermarkBaseArgb,
            keyPath = arrayOf("**", "YieldBaseStroke")
        ),
        rememberLottieDynamicProperty(
            property = LottieProperty.COLOR,
            value = watermarkAccentArgb,
            keyPath = arrayOf("**", "YieldAccentFill")
        ),
        rememberLottieDynamicProperty(
            property = LottieProperty.COLOR,
            value = watermarkAccentArgb,
            keyPath = arrayOf("**", "YieldAccentStroke")
        ),
        rememberLottieDynamicProperty(
            property = LottieProperty.STROKE_COLOR,
            value = watermarkAccentArgb,
            keyPath = arrayOf("**", "YieldAccentStroke")
        )
    )
    val emptyContentDescription = stringResource(R.string.portfolio_empty_animation_cd)

    WatermarkEmptyStateContent(
        title = stringResource(R.string.portfolio_empty_title),
        subtitle = stringResource(R.string.portfolio_empty_description),
        modifier = Modifier.testTag("portfolio_empty_watermark"),
        illustration = {
            LottieAnimation(
                composition = composition,
                iterations = LottieConstants.IterateForever,
                speed = 0.85f,
                dynamicProperties = dynamicProperties,
                modifier = Modifier
                    .size(EmptyStateWatermarkSize)
                    .alpha(EMPTY_STATE_WATERMARK_ALPHA)
                    .semantics { contentDescription = emptyContentDescription }
                    .testTag("portfolio_empty_lottie")
            )
        },
        bottomActions = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RippleButton(
                    text = stringResource(R.string.portfolio_empty_option_import),
                    size = RippleButtonSize.FILL,
                    variant = RippleButtonVariant.SECONDARY,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .testTag("portfolio_empty_import_btn"),
                    onClick = onImportWallet
                )

                RippleButton(
                    text = stringResource(R.string.portfolio_empty_option_manual),
                    size = RippleButtonSize.FILL,
                    variant = RippleButtonVariant.PRIMARY,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .testTag("portfolio_empty_cta"),
                    onClick = onAddManually
                )
            }
        }
    )
}

@Composable
private fun PortfolioSuccessContent(
    state: PortfolioUiState.Content,
    topPadding: Dp,
    onIntent: (PortfolioIntent) -> Unit,
    onCoinClick: (String) -> Unit,
    onOpenAiAnalysis: () -> Unit,
    onOpenComparison: () -> Unit = {}
) {
    val context = LocalContext.current
    val snapshot = state.snapshot
    val isPrivacyMode = state.isPrivacyMode
    val palette = portfolioChartPalette()
    val othersSymbol = stringResource(R.string.portfolio_others_symbol)
    val activeQuoteCurrency = LocalActiveQuoteCurrency.current
    val contentLocale = defaultContentLocale()
    val moneyLocale = remember(activeQuoteCurrency, contentLocale) {
        localeForVsCurrency(activeQuoteCurrency.lowercase(Locale.US), contentLocale)
    }
    val allocationSlices = remember(
        snapshot.holdings,
        palette,
        othersSymbol,
        isPrivacyMode,
        moneyLocale,
        contentLocale
    ) {
        buildAllocationSlices(
            holdings = snapshot.holdings,
            palette = palette,
            isPrivacyMode = isPrivacyMode,
            othersSymbol = othersSymbol,
            othersLabelProvider = { count ->
                context.getString(R.string.portfolio_others_label, count)
            },
            locale = moneyLocale,
            contentLocale = contentLocale
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("portfolio_content_list"),
        contentPadding = PaddingValues(
            top = topPadding,
            bottom = 116.dp
        )
    ) {
        if (state.isOfflineFallback) {
            item(key = "offline_banner", contentType = "offline_banner") {
                OfflineQuotesBanner(
                    onRetry = { onIntent(PortfolioIntent.Refresh) }
                )
            }
        }

        item(key = "summary_header", contentType = "summary_header") {
            PortfolioSummaryHeader(
                summary = snapshot.summary,
                isPrivacyMode = isPrivacyMode,
                onOpenComparison = onOpenComparison
            )
            HorizontalDivider(
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant
            )
        }

        item(key = "subtab_bar", contentType = "subtab_bar") {
            val selectedIdx = PortfolioSubTab.entries.indexOf(state.activeTab).coerceAtLeast(0)
            val assetsLabel = stringResource(PortfolioSubTab.ASSETS.labelRes)
            val evolutionLabel = stringResource(PortfolioSubTab.EVOLUTION.labelRes)
            val historyLabel = stringResource(PortfolioSubTab.HISTORY.labelRes)
            val subTabs = remember(assetsLabel, evolutionLabel, historyLabel) {
                listOf(
                    AppTabItem(
                        title = assetsLabel,
                        iconRes = R.drawable.ic_portfolio_24dp,
                        testTag = "portfolio_subtab_assets"
                    ),
                    AppTabItem(
                        title = evolutionLabel,
                        iconRes = R.drawable.ic_trending_up_24dp,
                        testTag = "portfolio_subtab_evolution"
                    ),
                    AppTabItem(
                        title = historyLabel,
                        iconRes = R.drawable.ic_schedule_24dp,
                        testTag = "portfolio_subtab_history"
                    )
                )
            }
            val onSelectTab = remember(onIntent) {
                { index: Int ->
                    PortfolioSubTab.entries.getOrNull(index)?.let {
                        onIntent(PortfolioIntent.SelectSubTab(it))
                    }
                    Unit
                }
            }
            AppTabBar(
                tabs = subTabs,
                selectedTabIndex = selectedIdx,
                onSelectTab = onSelectTab,
                modifier = Modifier.testTag("portfolio_subtab_control")
            )
        }

        when (state.activeTab) {
            PortfolioSubTab.ASSETS -> {
                if (allocationSlices.isNotEmpty()) {
                    item(key = "allocation_section", contentType = "allocation_section") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 18.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.portfolio_allocation_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.surface
                            )
                            val onSelectSlice = remember(onIntent) {
                                { sliceId: String? ->
                                    onIntent(PortfolioIntent.SelectAllocationSlice(sliceId))
                                }
                            }
                            AllocationDonutChart(
                                slices = allocationSlices,
                                totalValueText = if (isPrivacyMode) {
                                    PRIVACY_MASK_LONG
                                } else {
                                    snapshot.summary.totalValueFormatted
                                },
                                totalValueRaw = if (isPrivacyMode) null else snapshot.summary.totalValue,
                                assetCountLabel = if (snapshot.summary.assetCount == 1) {
                                    stringResource(R.string.portfolio_asset_count_singular)
                                } else {
                                    stringResource(R.string.portfolio_asset_count_plural, snapshot.summary.assetCount)
                                },
                                selectedSliceId = state.selectedSliceId,
                                onSelectSlice = onSelectSlice
                            )
                        }
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 18.dp),
                            thickness = 1.dp,
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                    }
                }

                if (snapshot.holdings.isEmpty()) {
                    item(key = "no_active_positions", contentType = "no_active_positions") {
                        NoActivePositionsSection(
                            onAddOperation = { onIntent(PortfolioIntent.OpenNewTransaction()) }
                        )
                    }
                } else {
                    itemsIndexed(
                        items = snapshot.holdings,
                        key = { _, item -> "holding_${item.coinId}" },
                        contentType = { _, _ -> "holding_row" }
                    ) { index, holding ->
                        val onOpenDetail = remember(holding.coinId, onCoinClick) {
                            { onCoinClick(holding.coinId) }
                        }
                        val onQuickAdd = remember(holding, onIntent) {
                            {
                                onIntent(
                                    PortfolioIntent.OpenNewTransaction(
                                        prefilledCoin = SelectableCoinVO(
                                            id = holding.coinId,
                                            symbol = holding.symbol,
                                            name = holding.name,
                                            imageUrl = holding.imageUrl,
                                            currentPrice = if (holding.hasLiveQuote) holding.currentPrice else null
                                        ),
                                        lockCoin = true
                                    )
                                )
                            }
                        }
                        HoldingRow(
                            holding = holding,
                            isHighlighted = state.selectedSliceId == holding.coinId,
                            isPrivacyMode = isPrivacyMode,
                            onOpenDetail = onOpenDetail,
                            onQuickAdd = onQuickAdd
                        )
                        if (index != snapshot.holdings.lastIndex) {
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 18.dp),
                                thickness = 1.dp,
                                color = MaterialTheme.colorScheme.outlineVariant
                            )
                        }
                    }
                }
            }
            PortfolioSubTab.EVOLUTION -> {
                item(key = "evolution_section", contentType = "evolution_section") {
                    val onSelectPeriod = remember(onIntent) {
                        { period: br.com.terras.app.portfolio.domain.model.PortfolioEvolutionPeriod ->
                            onIntent(PortfolioIntent.SelectEvolutionPeriod(period))
                        }
                    }
                    val onRetryEvolution = remember(onIntent) {
                        { onIntent(PortfolioIntent.RetryEvolutionChart) }
                    }
                    PortfolioEvolutionSection(
                        evolutionState = state.evolutionState,
                        selectedPeriod = state.selectedEvolutionPeriod,
                        isPrivacyMode = isPrivacyMode,
                        onSelectPeriod = onSelectPeriod,
                        onRetry = onRetryEvolution,
                        onCoinClick = onCoinClick
                    )
                }
            }
            PortfolioSubTab.HISTORY -> {
                itemsIndexed(
                    items = snapshot.transactions,
                    key = { _, tx -> "tx_${tx.id}" },
                    contentType = { _, _ -> "history_row" }
                ) { index, tx ->
                    val onEdit = remember(tx, onIntent) {
                        { onIntent(PortfolioIntent.OpenEditTransaction(tx)) }
                    }
                    val onDelete = remember(tx, onIntent) {
                        { onIntent(PortfolioIntent.RequestDeleteTransaction(tx)) }
                    }
                    TransactionHistoryRow(
                        transaction = tx,
                        isPrivacyMode = isPrivacyMode,
                        onEdit = onEdit,
                        onDelete = onDelete
                    )
                    if (index != snapshot.transactions.lastIndex) {
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 18.dp),
                            thickness = 1.dp,
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OfflineQuotesBanner(onRetry: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("portfolio_offline_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(R.string.portfolio_offline_banner),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onRetry) {
                Text(
                    text = stringResource(R.string.action_refresh),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.scrim
                )
            }
        }
        HorizontalDivider(
            modifier = Modifier.padding(horizontal = 18.dp),
            thickness = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant
        )
    }
}

@Composable
private fun PortfolioSummaryHeader(
    summary: PortfolioSummaryVO,
    isPrivacyMode: Boolean,
    onOpenComparison: () -> Unit = {}
) {
    val displayedBalance = if (isPrivacyMode) PRIVACY_MASK_LONG else summary.totalValueFormatted
    val balanceFontSize = when {
        displayedBalance.length >= 18 -> 28.sp
        displayedBalance.length >= 15 -> 31.sp
        displayedBalance.length >= 12 -> 34.sp
        else -> 36.sp
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("portfolio_summary_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = 18.dp,
                    end = 18.dp,
                    top = AppTopSpacing.ContentTopPadding,
                    bottom = 14.dp
                ),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = stringResource(R.string.portfolio_summary_total_balance),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(end = 44.dp)
                )
                OdometerText(
                    text = displayedBalance,
                    rawValue = if (isPrivacyMode) null else summary.totalValue,
                    animateChanges = !isPrivacyMode,
                    style = MaterialTheme.typography.headlineLarge.asMoneyStyle(),
                    fontSize = balanceFontSize,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth()
                )
            }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val change24hMoneyText = if (isPrivacyMode) {
                    PRIVACY_MASK_SHORT
                } else {
                    summary.change24hValueFormatted
                }
                val change24hAnnotated = remember(change24hMoneyText) {
                    buildAnnotatedString {
                        append("24h ")
                        withStyle(MoneySpanStyle) {
                            append(change24hMoneyText)
                        }
                    }
                }
                Text(
                    text = change24hAnnotated,
                    style = MaterialTheme.typography.bodySmall,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Text(
                    text = "(${summary.change24hPercentageFormatted})",
                    style = MaterialTheme.typography.bodySmall,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = summary.change24hTrend.textColor,
                    maxLines = 1
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                val pnlMoney = if (isPrivacyMode) PRIVACY_MASK_SHORT else summary.totalPnLFormatted
                PortfolioStatRow(
                    label = stringResource(R.string.portfolio_summary_total_pnl),
                    value = "$pnlMoney (${summary.unrealizedPnLPercentageFormatted})",
                    valueColor = summary.totalPnLTrend.textColor,
                    moneySubstring = pnlMoney
                )
                PortfolioStatRow(
                    label = stringResource(R.string.portfolio_summary_invested),
                    value = if (isPrivacyMode) PRIVACY_MASK_SHORT else summary.totalInvestedFormatted,
                    valueColor = MaterialTheme.colorScheme.surface
                )
                PortfolioStatRow(
                    label = stringResource(R.string.portfolio_summary_realized),
                    value = if (isPrivacyMode) PRIVACY_MASK_SHORT else summary.realizedPnLFormatted,
                    valueColor = summary.realizedPnLTrend.textColor
                )
            }
        }
        }

        IconButton(
            onClick = onOpenComparison,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(end = 4.dp)
                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                .testTag("portfolio_topbar_compare_btn")
        ) {
            Icon(
                painter = painterResource(id = R.drawable.ic_swap_vert_24dp),
                contentDescription = stringResource(R.string.portfolio_shortcut_compare_cd),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun PortfolioStatRow(
    label: String,
    value: String,
    valueColor: Color,
    moneySubstring: String? = null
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
        if (moneySubstring != null) {
            val annotatedValue = remember(value, moneySubstring) {
                buildAnnotatedString {
                    append(value)
                    val idx = value.indexOf(moneySubstring)
                    if (idx >= 0) {
                        addStyle(
                            SpanStyle(
                                fontFamily = MoneyFontFamily,
                                fontFeatureSettings = "tnum"
                            ),
                            idx,
                            idx + moneySubstring.length
                        )
                    }
                }
            }
            Text(
                text = annotatedValue,
                style = MaterialTheme.typography.labelSmall,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = valueColor,
                maxLines = 1,
                textAlign = TextAlign.End,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f, fill = false)
                    .padding(start = 6.dp)
            )
        } else {
            Text(
                text = value,
                style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = valueColor,
                maxLines = 1,
                textAlign = TextAlign.End,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f, fill = false)
                    .padding(start = 6.dp)
            )
        }
    }
}

@Composable
private fun HoldingRow(
    holding: PortfolioHoldingVO,
    isHighlighted: Boolean,
    isPrivacyMode: Boolean,
    onOpenDetail: () -> Unit,
    onQuickAdd: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (isHighlighted) {
                    MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.28f)
                } else {
                    Color.Transparent
                }
            )
            .clickable(role = Role.Button, onClick = onOpenDetail)
            .padding(start = 18.dp, end = 6.dp, top = 12.dp, bottom = 12.dp)
            .testTag("portfolio_holding_card_${holding.coinId}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1.35f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            CoinAvatar(imageUrl = holding.imageUrl, symbol = holding.symbol, sizeDp = 36)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = holding.symbol,
                        style = MaterialTheme.typography.bodyLarge,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.surface,
                        maxLines = 1
                    )
                    if (holding.name.isNotBlank() && !holding.name.equals(holding.symbol, ignoreCase = true)) {
                        Text(
                            text = holding.name,
                            style = MaterialTheme.typography.labelMedium,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                }
                val avgPrefix = stringResource(R.string.portfolio_holding_avg_prefix)
                val qtyDisplay = if (isPrivacyMode) PRIVACY_MASK_SHORT else holding.quantityFormatted
                val avgPriceDisplay = if (isPrivacyMode) PRIVACY_MASK_SHORT else holding.averageBuyPriceFormatted
                val holdingSubtitle = remember(qtyDisplay, avgPrefix, avgPriceDisplay) {
                    buildAnnotatedString {
                        append("$qtyDisplay • $avgPrefix ")
                        withStyle(MoneySpanStyle) {
                            append(avgPriceDisplay)
                        }
                    }
                }
                Text(
                    text = holdingSubtitle,
                    style = MaterialTheme.typography.labelMedium,
                    fontSize = 11.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 8.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = if (isPrivacyMode) PRIVACY_MASK_SHORT else holding.currentValueFormatted,
                style = MaterialTheme.typography.bodyLarge.asMoneyStyle(),
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.surface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End
            )
            val pnlDisplay = if (isPrivacyMode) PRIVACY_MASK_SHORT else holding.unrealizedPnLFormatted
            val pnlAnnotated = remember(pnlDisplay, holding.unrealizedPnLPercentageFormatted) {
                buildAnnotatedString {
                    withStyle(MoneySpanStyle) {
                        append(pnlDisplay)
                    }
                    append(" (${holding.unrealizedPnLPercentageFormatted})")
                }
            }
            Text(
                text = pnlAnnotated,
                style = MaterialTheme.typography.labelMedium,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = holding.unrealizedTrend.textColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End
            )
        }

        IconButton(
            onClick = onQuickAdd,
            modifier = Modifier
                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                .testTag("portfolio_holding_quick_add_${holding.coinId}")
        ) {
            Icon(
                imageVector = Icons.Filled.Add,
                contentDescription = stringResource(R.string.portfolio_holding_quick_add_cd, holding.name),
                tint = MaterialTheme.colorScheme.scrim,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun NoActivePositionsSection(onAddOperation: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = stringResource(R.string.portfolio_no_open_positions_title),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.surface
        )
        Text(
            text = stringResource(R.string.portfolio_no_open_positions_body),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        TextButton(onClick = onAddOperation) {
            Text(
                text = stringResource(R.string.portfolio_new_transaction),
                color = MaterialTheme.colorScheme.scrim,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun TransactionHistoryRow(
    transaction: PortfolioTransactionVO,
    isPrivacyMode: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val (typeLabel, typeColor) = when (transaction.type) {
        PortfolioTransactionType.BUY -> {
            stringResource(R.string.portfolio_tx_type_buy_badge) to TrendColor.UP.textColor
        }
        PortfolioTransactionType.SELL -> {
            stringResource(R.string.portfolio_tx_type_sell_badge) to TrendColor.DOWN.textColor
        }
        PortfolioTransactionType.TRANSFER_IN -> {
            stringResource(R.string.portfolio_tx_type_transfer_in_badge) to MaterialTheme.colorScheme.scrim
        }
        PortfolioTransactionType.TRANSFER_OUT -> {
            stringResource(R.string.portfolio_tx_type_transfer_out_badge) to MaterialTheme.colorScheme.onSurfaceVariant
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 18.dp, end = 6.dp, top = 12.dp, bottom = 12.dp)
            .testTag("portfolio_tx_card_${transaction.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1.25f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            CoinAvatar(
                imageUrl = transaction.coinImageUrl,
                symbol = transaction.coinSymbol,
                sizeDp = 36
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = transaction.coinSymbol,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.surface
                    )
                    Text(
                        text = typeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = typeColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                val qtyDisplay = if (isPrivacyMode) PRIVACY_MASK_SHORT else transaction.quantityFormatted
                val unitPriceDisplay = if (isPrivacyMode) PRIVACY_MASK_SHORT else transaction.unitPriceFormatted
                val txDetailsAnnotated = remember(qtyDisplay, unitPriceDisplay) {
                    buildAnnotatedString {
                        append("$qtyDisplay × ")
                        withStyle(MoneySpanStyle) {
                            append(unitPriceDisplay)
                        }
                    }
                }
                Text(
                    text = txDetailsAnnotated,
                    style = MaterialTheme.typography.bodySmall,
                    fontSize = 11.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val subtitle = if (transaction.note.isNotBlank()) {
                    "${transaction.dateFormatted} • ${transaction.note}"
                } else {
                    transaction.dateFormatted
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Column(
            modifier = Modifier.padding(start = 6.dp),
            horizontalAlignment = Alignment.End
        ) {
            Text(
                text = if (isPrivacyMode) PRIVACY_MASK_SHORT else transaction.totalValueFormatted,
                style = MaterialTheme.typography.bodyMedium.asMoneyStyle(),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.surface,
                maxLines = 1
            )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = onEdit,
                modifier = Modifier
                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    .testTag("portfolio_tx_edit_${transaction.id}")
            ) {
                Icon(
                    imageVector = Icons.Filled.Edit,
                    contentDescription = stringResource(R.string.portfolio_tx_edit_cd),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier
                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    .testTag("portfolio_tx_delete_${transaction.id}")
            ) {
                Icon(
                    imageVector = Icons.Filled.Delete,
                    contentDescription = stringResource(R.string.portfolio_tx_delete_cd),
                    tint = TrendColor.DOWN.textColor,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

private fun buildAllocationSlices(
    holdings: List<PortfolioHoldingVO>,
    palette: List<Color>,
    isPrivacyMode: Boolean = false,
    othersSymbol: String = "OTHERS",
    othersLabelProvider: (Int) -> String = { count -> "Others ($count)" },
    locale: Locale = br.com.terras.app.common.defaultMoneyLocale(),
    contentLocale: Locale = defaultContentLocale()
): List<AllocationSlice> {
    if (holdings.isEmpty() || palette.isEmpty()) return emptyList()
    val positiveHoldings = holdings.filter { it.allocationPercentage > 0.0 }
    if (positiveHoldings.isEmpty()) return emptyList()

    val maxDirectSlices = 5
    val slices = mutableListOf<AllocationSlice>()
    val top = positiveHoldings.take(maxDirectSlices)
    top.forEachIndexed { index, holding ->
        slices += AllocationSlice(
            id = holding.coinId,
            symbol = holding.symbol,
            label = holding.name,
            valueText = if (isPrivacyMode) PRIVACY_MASK_SHORT else holding.currentValueFormatted,
            percentage = holding.allocationPercentage.toFloat(),
            percentageText = holding.allocationPercentageFormatted,
            color = palette[index % palette.size],
            rawValue = if (isPrivacyMode) null else holding.currentValue
        )
    }
    if (positiveHoldings.size > maxDirectSlices) {
        val rest = positiveHoldings.drop(maxDirectSlices)
        val restPct = rest.sumOf { it.allocationPercentage }
        val restValue = rest.sumOf { it.currentValue }
        slices += AllocationSlice(
            id = "others",
            symbol = othersSymbol,
            label = othersLabelProvider(rest.size),
            valueText = if (isPrivacyMode) PRIVACY_MASK_SHORT else restValue.formatMoney(locale),
            percentage = restPct.toFloat(),
            percentageText = String.format(contentLocale, "%.1f%%", restPct),
            color = palette.last(),
            rawValue = if (isPrivacyMode) null else restValue
        )
    }
    return slices
}

@ThemePreviews
@Composable
private fun PortfolioEmptyPreview() {
    DSMTheme {
        PortfolioScreenContent(
            uiState = PortfolioUiState.Empty,
            onIntent = {},
            onCoinClick = {}
        )
    }
}
