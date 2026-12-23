package br.com.terras.app.portfolio.presentation.onchain

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.terras.app.common.ai.AiAnalysisUiState
import br.com.terras.app.common.ai.AiPortfolioComparisonHistoryEntry
import br.com.terras.app.common.ai.AiPortfolioComparisonReport
import br.com.terras.app.common.defaultContentLocale
import br.com.terras.app.common.onchain.PortfolioComparison
import br.com.terras.app.common.onchain.PortfolioComparisonSide
import br.com.terras.app.common.onchain.WalletValidationResult
import br.com.terras.app.cryptotrend.core.dsm.R
import br.com.terras.app.dsm.ui.component.RippleButton
import br.com.terras.app.dsm.ui.component.RippleButtonSize
import br.com.terras.app.dsm.ui.theme.AppTopSpacing
import br.com.terras.app.dsm.ui.component.RippleButtonVariant
import br.com.terras.app.dsm.ui.component.RippleTextField
import br.com.terras.app.dsm.ui.component.RippleTextFieldSize
import br.com.terras.app.dsm.ui.component.TrendColor
import br.com.terras.app.dsm.ui.theme.AppBottomSpacing
import br.com.terras.app.dsm.ui.theme.LocalActiveQuoteCurrency
import br.com.terras.app.dsm.ui.theme.asMoneyStyle
import java.util.Locale

private val ScreenHorizontalPadding = 18.dp
private val CardCornerRadius = 14.dp
private val HeroCardCornerRadius = 16.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PortfolioComparisonScreenCompose(
    viewModel: OnChainWalletViewModel = hiltViewModel(),
    onBackPress: () -> Unit,
    onRequestAiAccess: (onUnlocked: () -> Unit) -> Unit = { it() }
) {
    val state by viewModel.comparisonState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var showClipboardEmptyNotice by remember { mutableStateOf(false) }

    val onRequestComparisonAi = remember(viewModel, onRequestAiAccess) {
        {
            onRequestAiAccess {
                viewModel.openComparisonAiSheet()
            }
        }
    }

    BackHandler(onBack = onBackPress)

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Column(modifier = Modifier.fillMaxWidth()) {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        titleContentColor = MaterialTheme.colorScheme.surface,
                        navigationIconContentColor = MaterialTheme.colorScheme.surface
                    ),
                    navigationIcon = {
                        IconButton(
                            onClick = onBackPress,
                            modifier = Modifier
                                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                .testTag("comparison_back_btn")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.action_back),
                                tint = MaterialTheme.colorScheme.surface
                            )
                        }
                    },
                    title = {
                        Text(
                            text = stringResource(R.string.comparison_screen_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.surface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                )
                HorizontalDivider(
                    thickness = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
                .navigationBarsPadding()
                .imePadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (state.comparison == null) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 600.dp)
                            .padding(
                                start = ScreenHorizontalPadding,
                                end = ScreenHorizontalPadding,
                                top = AppTopSpacing.ContentTopPadding,
                                bottom = 14.dp
                            ),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        ComparisonInputBody(
                            state = state,
                            showClipboardEmptyNotice = showClipboardEmptyNotice,
                            onTargetAddressChange = { updated ->
                                showClipboardEmptyNotice = false
                                viewModel.onComparisonTargetAddressChanged(updated)
                            },
                            onPasteClick = {
                                val pasted = ClipboardAddressReader.readText(context, clipboard)
                                if (!pasted.isNullOrEmpty()) {
                                    showClipboardEmptyNotice = false
                                    viewModel.onComparisonTargetAddressChanged(pasted)
                                } else {
                                    showClipboardEmptyNotice = true
                                }
                            },
                            onCompare = viewModel::runPortfolioComparison,
                            onOpenSavedComparison = viewModel::selectComparisonHistory
                        )
                    }
                }

                val canCompare = state.hasLocalPortfolioAssets &&
                    state.targetValidation is WalletValidationResult.Valid &&
                    !state.isFetching

                ComparisonBottomActionBar(
                    secondaryText = stringResource(R.string.watchonly_action_scan_qr),
                    secondaryTestTag = "comparison_qr_btn",
                    onSecondaryClick = {
                        showClipboardEmptyNotice = false
                        QrWalletScanner.scanQrAddress(
                            context = context,
                            onResult = viewModel::onComparisonTargetAddressChanged,
                            onError = viewModel::onComparisonQrError
                        )
                    },
                    primaryText = stringResource(R.string.portfolio_shortcut_compare),
                    primaryEnabled = canCompare,
                    primaryTestTag = "comparison_submit_btn",
                    onPrimaryClick = viewModel::runPortfolioComparison
                )
            } else {
                val aiButtonLabel = when (state.aiComparisonState) {
                    is AiAnalysisUiState.Success -> stringResource(R.string.comparison_ai_view_saved_short)
                    is AiAnalysisUiState.Loading,
                    is AiAnalysisUiState.Streaming -> stringResource(R.string.comparison_ai_loading_short)
                    is AiAnalysisUiState.Idle,
                    is AiAnalysisUiState.Error -> stringResource(R.string.watchonly_action_analyze)
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 600.dp)
                            .padding(
                                start = ScreenHorizontalPadding,
                                end = ScreenHorizontalPadding,
                                top = AppTopSpacing.ContentTopPadding,
                                bottom = 14.dp
                            ),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        ComparisonResultSection(
                            comparison = state.comparison!!,
                            aiState = state.aiComparisonState,
                            onRequestAi = onRequestComparisonAi
                        )
                    }
                }

                ComparisonBottomActionBar(
                    secondaryText = stringResource(R.string.comparison_action_new),
                    secondaryTestTag = "comparison_reset_btn",
                    onSecondaryClick = viewModel::resetComparison,
                    primaryText = aiButtonLabel,
                    primaryEnabled = true,
                    primaryTestTag = "comparison_ai_trigger_btn",
                    onPrimaryClick = onRequestComparisonAi
                )
            }
        }
    }

    if (state.showAiComparisonSheet) {
        val activeComparison = state.comparison
        val defaultSideA = activeComparison?.sideA?.title
            ?: stringResource(R.string.comparison_my_portfolio_label)
        val defaultSideB = activeComparison?.sideB?.subtitle
            ?: activeComparison?.sideB?.title
            ?: stringResource(R.string.comparison_screen_title)

        ComparisonAiAnalysisSheet(
            sideALabel = defaultSideA,
            sideBLabel = defaultSideB,
            canRegenerate = activeComparison != null,
            state = state.aiComparisonState,
            historyEntries = state.comparisonHistory,
            selectedHistoryId = state.selectedComparisonHistoryId,
            onSelectHistory = viewModel::selectComparisonHistory,
            onRetry = viewModel::requestComparisonAiAnalysis,
            onDismiss = viewModel::dismissComparisonAiSheet
        )
    }
}

@Composable
private fun ComparisonBottomActionBar(
    secondaryText: String,
    secondaryTestTag: String,
    onSecondaryClick: () -> Unit,
    primaryText: String,
    primaryEnabled: Boolean,
    primaryTestTag: String,
    onPrimaryClick: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            HorizontalDivider(
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .padding(
                        start = ScreenHorizontalPadding,
                        end = ScreenHorizontalPadding,
                        top = 12.dp,
                        bottom = AppBottomSpacing.BottomActionPadding
                    )
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RippleButton(
                    text = secondaryText,
                    size = RippleButtonSize.FILL,
                    variant = RippleButtonVariant.SECONDARY,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .testTag(secondaryTestTag),
                    onClick = onSecondaryClick
                )

                RippleButton(
                    text = primaryText,
                    size = RippleButtonSize.FILL,
                    variant = RippleButtonVariant.PRIMARY,
                    enabled = primaryEnabled,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .testTag(primaryTestTag),
                    onClick = onPrimaryClick
                )
            }
        }
    }
}

@Composable
private fun ComparisonInputBody(
    state: ComparisonUiState,
    showClipboardEmptyNotice: Boolean,
    onTargetAddressChange: (String) -> Unit,
    onPasteClick: () -> Unit,
    onCompare: () -> Unit,
    onOpenSavedComparison: (Long) -> Unit
) {
    Text(
        text = stringResource(R.string.comparison_subtitle),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        lineHeight = 20.sp
    )

    if (!state.hasLocalPortfolioAssets) {
        ComparisonErrorBanner(
            message = stringResource(R.string.comparison_my_portfolio_empty),
            testTag = "comparison_empty_local_warning"
        )
    }

    ComparisonAddressField(
        label = stringResource(R.string.comparison_side_b_label),
        value = state.targetAddressInput,
        validation = state.targetValidation,
        inputTag = "comparison_target_address_input",
        onValueChange = onTargetAddressChange,
        onPasteClick = onPasteClick,
        onDone = {
            if (state.hasLocalPortfolioAssets &&
                state.targetValidation is WalletValidationResult.Valid &&
                !state.isFetching
            ) {
                onCompare()
            }
        }
    )

    if (showClipboardEmptyNotice) {
        Text(
            text = stringResource(R.string.watchonly_clipboard_empty),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag("comparison_clipboard_empty_msg")
        )
    }

    if (state.qrErrorMessage != null) {
        Text(
            text = stringResource(R.string.watchonly_qr_unavailable),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    if (!state.errorMessage.isNullOrBlank()) {
        ComparisonErrorBanner(
            message = state.errorMessage,
            testTag = "comparison_error_msg"
        )
    }

    if (state.isFetching) {
        Surface(
            shape = RoundedCornerShape(CardCornerRadius),
            color = MaterialTheme.colorScheme.primary,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.scrim
                )
                Text(
                    text = stringResource(R.string.comparison_loading),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    if (state.comparisonHistory.isNotEmpty()) {
        Spacer(modifier = Modifier.height(2.dp))
        HorizontalDivider(
            thickness = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant
        )
        SavedComparisonsListSection(
            entries = state.comparisonHistory,
            onSelect = onOpenSavedComparison
        )
    }
}

@Composable
private fun ComparisonErrorBanner(
    message: String,
    testTag: String
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.error.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.24f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Warning,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                lineHeight = 18.sp
            )
        }
    }
}

@Composable
private fun SavedComparisonsListSection(
    entries: List<AiPortfolioComparisonHistoryEntry>,
    onSelect: (Long) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("comparison_saved_history_section"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = stringResource(R.string.comparison_ai_history_title, entries.size),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.surface
        )

        entries.forEach { entry ->
            Surface(
                onClick = { onSelect(entry.id) },
                shape = RoundedCornerShape(CardCornerRadius),
                color = MaterialTheme.colorScheme.primary,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("comparison_saved_item_${entry.id}")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_ai_sparkle_24dp),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.scrim,
                        modifier = Modifier.size(18.dp)
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = entry.sideBSubtitle.ifBlank { entry.sideBLabel },
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.surface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp)
                            )
                            Text(
                                text = formatComparisonHistoryDate(entry.createdAtMillis),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = entry.report.headline,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ComparisonAddressField(
    label: String,
    value: String,
    validation: WalletValidationResult,
    inputTag: String,
    onValueChange: (String) -> Unit,
    onPasteClick: () -> Unit,
    onDone: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        RippleTextField(
            value = value,
            onValueChange = onValueChange,
            label = label,
            placeholder = stringResource(R.string.watchonly_address_placeholder),
            singleLine = false,
            maxLines = 3,
            isError = validation is WalletValidationResult.SecurityBlocked ||
                validation is WalletValidationResult.InvalidFormat,
            keyboardOptions = KeyboardOptions(
                autoCorrectEnabled = false,
                keyboardType = KeyboardType.Ascii,
                imeAction = ImeAction.Done
            ),
            keyboardActions = KeyboardActions(onDone = { onDone() }),
            trailingIcon = {
                if (value.isNotEmpty()) {
                    IconButton(
                        onClick = { onValueChange("") },
                        modifier = Modifier
                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            .testTag("comparison_clear_input_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.watchonly_action_clear),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    IconButton(
                        onClick = onPasteClick,
                        modifier = Modifier
                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            .testTag("comparison_inline_paste_btn")
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_content_copy_24dp),
                            contentDescription = stringResource(R.string.watchonly_action_paste),
                            tint = MaterialTheme.colorScheme.scrim,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            },
            size = RippleTextFieldSize.FILL,
            modifier = Modifier.testTag(inputTag)
        )

        WalletValidationFeedbackBanner(validation = validation)
    }
}

@Composable
private fun ComparisonResultSection(
    comparison: PortfolioComparison,
    aiState: AiAnalysisUiState<AiPortfolioComparisonReport>,
    onRequestAi: () -> Unit
) {
    val a = comparison.sideA
    val b = comparison.sideB
    val activeQuoteCurrency = LocalActiveQuoteCurrency.current
    val contentLocale = defaultContentLocale()
    val preferBrl = remember(activeQuoteCurrency) {
        activeQuoteCurrency.equals("BRL", ignoreCase = true)
    }

    val leftTotalPrimary = remember(a.totalValueUsd, a.totalValueBrl, preferBrl) {
        if (preferBrl) OnChainWalletViewModel.formatBrl(a.totalValueBrl)
        else OnChainWalletViewModel.formatUsd(a.totalValueUsd)
    }
    val leftTotalSecondary = remember(a.totalValueUsd, a.totalValueBrl, preferBrl) {
        if (preferBrl) OnChainWalletViewModel.formatUsd(a.totalValueUsd)
        else OnChainWalletViewModel.formatBrl(a.totalValueBrl)
    }
    val rightTotalPrimary = remember(b.totalValueUsd, b.totalValueBrl, preferBrl) {
        if (preferBrl) OnChainWalletViewModel.formatBrl(b.totalValueBrl)
        else OnChainWalletViewModel.formatUsd(b.totalValueUsd)
    }
    val rightTotalSecondary = remember(b.totalValueUsd, b.totalValueBrl, preferBrl) {
        if (preferBrl) OnChainWalletViewModel.formatUsd(b.totalValueUsd)
        else OnChainWalletViewModel.formatBrl(b.totalValueBrl)
    }

    // Hero side-by-side summary card
    ComparisonHeroCard(
        sideA = a,
        sideB = b,
        leftTotalPrimary = leftTotalPrimary,
        leftTotalSecondary = leftTotalSecondary,
        rightTotalPrimary = rightTotalPrimary,
        rightTotalSecondary = rightTotalSecondary
    )

    // Key allocation metrics card
    Surface(
        shape = RoundedCornerShape(CardCornerRadius),
        color = MaterialTheme.colorScheme.primary,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            ComparisonAllocationBarRow(
                label = stringResource(R.string.comparison_metric_l1_l2),
                leftLabel = String.format(contentLocale, "%.0f%% / %.0f%%", a.l1Percent, a.l2Percent),
                rightLabel = String.format(contentLocale, "%.0f%% / %.0f%%", b.l1Percent, b.l2Percent),
                leftPrimaryFraction = (a.l1Percent / 100.0).toFloat().coerceIn(0f, 1f),
                rightPrimaryFraction = (b.l1Percent / 100.0).toFloat().coerceIn(0f, 1f)
            )
            HorizontalDivider(
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant,
                modifier = Modifier.padding(horizontal = 14.dp)
            )
            ComparisonMetricRow(
                label = stringResource(R.string.comparison_metric_stablecoins),
                leftPrimary = String.format(contentLocale, "%.1f%%", a.stablecoinPercent),
                rightPrimary = String.format(contentLocale, "%.1f%%", b.stablecoinPercent)
            )
            HorizontalDivider(
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant,
                modifier = Modifier.padding(horizontal = 14.dp)
            )
            ComparisonMetricRow(
                label = stringResource(R.string.comparison_metric_assets),
                leftPrimary = a.assetCount.toString(),
                rightPrimary = b.assetCount.toString()
            )
        }
    }

    // Common assets
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(R.string.comparison_section_common, comparison.commonAssets.size),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.surface
        )
        Surface(
            shape = RoundedCornerShape(CardCornerRadius),
            color = MaterialTheme.colorScheme.primary,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            if (comparison.commonAssets.isEmpty()) {
                Text(
                    text = stringResource(R.string.comparison_section_common_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp)
                )
            } else {
                Column(modifier = Modifier.fillMaxWidth()) {
                    comparison.commonAssets.forEachIndexed { index, item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = item.symbol,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.surface
                            )
                            Text(
                                text = String.format(
                                    contentLocale,
                                    "%.1f%% vs %.1f%%",
                                    item.percentA,
                                    item.percentB
                                ),
                                style = MaterialTheme.typography.bodySmall.asMoneyStyle(),
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (index != comparison.commonAssets.lastIndex) {
                            HorizontalDivider(
                                thickness = 1.dp,
                                color = MaterialTheme.colorScheme.outlineVariant,
                                modifier = Modifier.padding(horizontal = 14.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    // Top divergences
    if (comparison.topDivergences.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = stringResource(R.string.comparison_section_divergences),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.surface
            )
            Surface(
                shape = RoundedCornerShape(CardCornerRadius),
                color = MaterialTheme.colorScheme.primary,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    comparison.topDivergences.forEachIndexed { index, div ->
                        val sign = if (div.deltaPercent >= 0.0) "+" else ""
                        val deltaTrend = when {
                            div.deltaPercent > 0.05 -> TrendColor.UP
                            div.deltaPercent < -0.05 -> TrendColor.DOWN
                            else -> TrendColor.FLAT
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 11.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = div.symbol,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.surface
                                )
                                Text(
                                    text = String.format(
                                        contentLocale,
                                        "%.1f%% vs %.1f%%",
                                        div.percentA,
                                        div.percentB
                                    ),
                                    style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(deltaTrend.color)
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = String.format(
                                        contentLocale,
                                        "%s%.1f pp",
                                        sign,
                                        div.deltaPercent
                                    ),
                                    style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
                                    fontWeight = FontWeight.Bold,
                                    color = deltaTrend.onColor
                                )
                            }
                        }
                        if (index != comparison.topDivergences.lastIndex) {
                            HorizontalDivider(
                                thickness = 1.dp,
                                color = MaterialTheme.colorScheme.outlineVariant,
                                modifier = Modifier.padding(horizontal = 14.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    // Inline saved AI preview or error feedback when available
    if (aiState is AiAnalysisUiState.Success || aiState is AiAnalysisUiState.Error) {
        ComparisonAiInlineStatus(
            aiState = aiState,
            onOpenAi = onRequestAi
        )
    }
}

@Composable
private fun ComparisonHeroCard(
    sideA: PortfolioComparisonSide,
    sideB: PortfolioComparisonSide,
    leftTotalPrimary: String,
    leftTotalSecondary: String,
    rightTotalPrimary: String,
    rightTotalSecondary: String
) {
    Surface(
        shape = RoundedCornerShape(HeroCardCornerRadius),
        color = MaterialTheme.colorScheme.primary,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("comparison_result_header")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = sideA.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.surface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = sideA.subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.tertiary
                ) {
                    Text(
                        text = "VS",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.End
                ) {
                    Text(
                        text = sideB.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.surface,
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = sideB.subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            HorizontalDivider(
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant
            )

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.comparison_metric_total),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = leftTotalPrimary,
                            style = MaterialTheme.typography.titleMedium.asMoneyStyle(),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.surface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = leftTotalSecondary,
                            style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.End
                    ) {
                        Text(
                            text = rightTotalPrimary,
                            style = MaterialTheme.typography.titleMedium.asMoneyStyle(),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.surface,
                            textAlign = TextAlign.End,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = rightTotalSecondary,
                            style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.End,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ComparisonAllocationBarRow(
    label: String,
    leftLabel: String,
    rightLabel: String,
    leftPrimaryFraction: Float,
    rightPrimaryFraction: Float
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = leftLabel,
                    style = MaterialTheme.typography.titleSmall.asMoneyStyle(),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.surface
                )
                ComparisonMiniBar(fraction = leftPrimaryFraction)
            }
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = rightLabel,
                    style = MaterialTheme.typography.titleSmall.asMoneyStyle(),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.surface,
                    textAlign = TextAlign.End
                )
                ComparisonMiniBar(fraction = rightPrimaryFraction)
            }
        }
    }
}

@Composable
private fun ComparisonMiniBar(fraction: Float) {
    val clamped = fraction.coerceIn(0f, 1f)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.tertiary)
    ) {
        if (clamped > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(clamped)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.scrim)
            )
        }
    }
}

@Composable
private fun ComparisonMetricRow(
    label: String,
    leftPrimary: String,
    rightPrimary: String
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = leftPrimary,
                style = MaterialTheme.typography.titleSmall.asMoneyStyle(),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = rightPrimary,
                style = MaterialTheme.typography.titleSmall.asMoneyStyle(),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.surface,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun ComparisonAiInlineStatus(
    aiState: AiAnalysisUiState<AiPortfolioComparisonReport>,
    onOpenAi: () -> Unit
) {
    when (aiState) {
        is AiAnalysisUiState.Success -> {
            Surface(
                onClick = onOpenAi,
                shape = RoundedCornerShape(CardCornerRadius),
                color = MaterialTheme.colorScheme.primary,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("comparison_ai_saved_summary")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_ai_sparkle_24dp),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.scrim,
                        modifier = Modifier.size(18.dp)
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.comparison_section_ai),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.surface
                        )
                        Text(
                            text = aiState.data.headline,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
        is AiAnalysisUiState.Error -> {
            ComparisonErrorBanner(
                message = aiState.message,
                testTag = "comparison_ai_error_msg"
            )
        }
        is AiAnalysisUiState.Idle,
        is AiAnalysisUiState.Loading,
        is AiAnalysisUiState.Streaming -> Unit
    }
}
