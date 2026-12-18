package br.com.terras.app.portfolio.presentation.onchain

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
import br.com.terras.app.common.onchain.PortfolioComparison
import br.com.terras.app.common.onchain.WalletValidationResult
import br.com.terras.app.cryptotrend.core.dsm.R
import br.com.terras.app.dsm.ui.component.RippleButton
import br.com.terras.app.dsm.ui.component.RippleButtonSize
import br.com.terras.app.dsm.ui.component.RippleButtonVariant
import br.com.terras.app.dsm.ui.component.RippleTextField
import br.com.terras.app.dsm.ui.component.RippleTextFieldSize
import br.com.terras.app.dsm.ui.theme.AppBottomSpacing
import br.com.terras.app.dsm.ui.theme.asMoneyStyle
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PortfolioComparisonScreenCompose(
    viewModel: OnChainWalletViewModel = hiltViewModel(),
    onBackPress: () -> Unit,
    onRequestAiAccess: (onUnlocked: () -> Unit) -> Unit = { it() }
) {
    val state by viewModel.comparisonState.collectAsStateWithLifecycle()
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
            Column {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        titleContentColor = MaterialTheme.colorScheme.surface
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
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                )
                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
    ) { innerPadding ->
        val context = LocalContext.current
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
                .navigationBarsPadding()
                .imePadding()
                .padding(
                    start = 20.dp,
                    end = 20.dp,
                    top = 12.dp,
                    bottom = AppBottomSpacing.BottomActionPadding
                ),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp)
            ) {
                if (state.comparison == null) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(top = 2.dp, bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        ComparisonInputBody(
                            state = state,
                            onTargetAddressChange = viewModel::onComparisonTargetAddressChanged,
                            onCompare = viewModel::runPortfolioComparison,
                            onOpenSavedComparison = viewModel::selectComparisonHistory
                        )
                    }

                    val canCompare = state.hasLocalPortfolioAssets &&
                        state.targetValidation is WalletValidationResult.Valid &&
                        !state.isFetching

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                            .height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RippleButton(
                            text = stringResource(R.string.watchonly_action_scan_qr),
                            size = RippleButtonSize.FILL,
                            variant = RippleButtonVariant.SECONDARY,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .testTag("comparison_qr_btn"),
                            onClick = {
                                QrWalletScanner.scanQrAddress(
                                    context = context,
                                    onResult = viewModel::onComparisonTargetAddressChanged,
                                    onError = viewModel::onComparisonQrError
                                )
                            }
                        )

                        RippleButton(
                            text = stringResource(R.string.portfolio_shortcut_compare),
                            size = RippleButtonSize.FILL,
                            variant = RippleButtonVariant.PRIMARY,
                            enabled = canCompare,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .testTag("comparison_submit_btn"),
                            onClick = viewModel::runPortfolioComparison
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(top = 2.dp, bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        ComparisonResultSection(
                            comparison = state.comparison!!,
                            aiState = state.aiComparisonState,
                            onRequestAi = onRequestComparisonAi
                        )
                    }

                    ComparisonResultBottomBar(
                        aiState = state.aiComparisonState,
                        onReset = viewModel::resetComparison,
                        onRequestAi = onRequestComparisonAi
                    )
                }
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
private fun ComparisonInputBody(
    state: ComparisonUiState,
    onTargetAddressChange: (String) -> Unit,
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
        Text(
            text = stringResource(R.string.comparison_my_portfolio_empty),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            lineHeight = 18.sp,
            modifier = Modifier.testTag("comparison_empty_local_warning")
        )
    }

    ComparisonAddressField(
        label = stringResource(R.string.comparison_side_b_label),
        value = state.targetAddressInput,
        validation = state.targetValidation,
        inputTag = "comparison_target_address_input",
        onValueChange = onTargetAddressChange,
        onDone = {
            if (state.hasLocalPortfolioAssets &&
                state.targetValidation is WalletValidationResult.Valid &&
                !state.isFetching
            ) {
                onCompare()
            }
        }
    )

    if (state.qrErrorMessage != null) {
        Text(
            text = stringResource(R.string.watchonly_qr_unavailable),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    if (!state.errorMessage.isNullOrBlank()) {
        Text(
            text = state.errorMessage,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.testTag("comparison_error_msg")
        )
    }

    if (state.isFetching) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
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

    if (state.comparisonHistory.isNotEmpty()) {
        Spacer(modifier = Modifier.height(4.dp))
        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
        SavedComparisonsListSection(
            entries = state.comparisonHistory,
            onSelect = onOpenSavedComparison
        )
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
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primary,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelect(entry.id) }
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
                                modifier = Modifier.weight(1f)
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
                autoCorrect = false,
                keyboardType = KeyboardType.Ascii,
                imeAction = ImeAction.Done
            ),
            keyboardActions = KeyboardActions(onDone = { onDone() }),
            trailingIcon = if (value.isNotEmpty()) {
                {
                    IconButton(
                        onClick = { onValueChange("") },
                        modifier = Modifier.testTag("comparison_clear_input_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.watchonly_action_clear),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                null
            },
            size = RippleTextFieldSize.FILL,
            modifier = Modifier.testTag(inputTag)
        )

        WalletValidationFeedbackBanner(validation = validation)
    }
}

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.ComparisonResultSection(
    comparison: PortfolioComparison,
    aiState: AiAnalysisUiState<AiPortfolioComparisonReport>,
    onRequestAi: () -> Unit
) {
    val a = comparison.sideA
    val b = comparison.sideB

    // Side-by-side headers
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("comparison_result_header"),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = a.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.surface
            )
            Text(
                text = a.subtitle,
                style = MaterialTheme.typography.labelSmall,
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
                text = b.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.surface,
                textAlign = TextAlign.End
            )
            Text(
                text = b.subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }

    HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)

    ComparisonMetricRow(
        label = stringResource(R.string.comparison_metric_total),
        leftPrimary = OnChainWalletViewModel.formatUsd(a.totalValueUsd),
        leftSecondary = OnChainWalletViewModel.formatBrl(a.totalValueBrl),
        rightPrimary = OnChainWalletViewModel.formatUsd(b.totalValueUsd),
        rightSecondary = OnChainWalletViewModel.formatBrl(b.totalValueBrl)
    )
    HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)

    ComparisonMetricRow(
        label = stringResource(R.string.comparison_metric_l1_l2),
        leftPrimary = String.format(Locale.US, "%.0f%% / %.0f%%", a.l1Percent, a.l2Percent),
        rightPrimary = String.format(Locale.US, "%.0f%% / %.0f%%", b.l1Percent, b.l2Percent)
    )
    HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)

    ComparisonMetricRow(
        label = stringResource(R.string.comparison_metric_stablecoins),
        leftPrimary = String.format(Locale.US, "%.1f%%", a.stablecoinPercent),
        rightPrimary = String.format(Locale.US, "%.1f%%", b.stablecoinPercent)
    )
    HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)

    ComparisonMetricRow(
        label = stringResource(R.string.comparison_metric_assets),
        leftPrimary = a.assetCount.toString(),
        rightPrimary = b.assetCount.toString()
    )
    HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)

    // Common assets
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(R.string.comparison_section_common, comparison.commonAssets.size),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.surface
        )
        if (comparison.commonAssets.isEmpty()) {
            Text(
                text = stringResource(R.string.comparison_section_common_empty),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            comparison.commonAssets.forEach { item ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = item.symbol,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.surface
                    )
                    Text(
                        text = String.format(Locale.US, "%.1f%% vs %.1f%%", item.percentA, item.percentB),
                        style = MaterialTheme.typography.bodySmall.asMoneyStyle(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    // Top divergences
    if (comparison.topDivergences.isNotEmpty()) {
        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = stringResource(R.string.comparison_section_divergences),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.surface
            )
            comparison.topDivergences.forEach { div ->
                val sign = if (div.deltaPercent >= 0.0) "+" else ""
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = div.symbol,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.surface
                    )
                    Text(
                        text = String.format(
                            Locale.US,
                            "%.1f%% vs %.1f%% (%s%.1f pp)",
                            div.percentA,
                            div.percentB,
                            sign,
                            div.deltaPercent
                        ),
                        style = MaterialTheme.typography.bodySmall.asMoneyStyle(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    // Inline saved AI preview or error feedback when available
    if (aiState is AiAnalysisUiState.Success || aiState is AiAnalysisUiState.Error) {
        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
        ComparisonAiInlineStatus(
            aiState = aiState,
            onOpenAi = onRequestAi
        )
    }
}

@Composable
private fun ComparisonMetricRow(
    label: String,
    leftPrimary: String,
    leftSecondary: String? = null,
    rightPrimary: String,
    rightSecondary: String? = null
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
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
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = leftPrimary,
                    style = MaterialTheme.typography.titleSmall.asMoneyStyle(),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.surface
                )
                if (!leftSecondary.isNullOrBlank()) {
                    Text(
                        text = leftSecondary,
                        style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.End
            ) {
                Text(
                    text = rightPrimary,
                    style = MaterialTheme.typography.titleSmall.asMoneyStyle(),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.surface,
                    textAlign = TextAlign.End
                )
                if (!rightSecondary.isNullOrBlank()) {
                    Text(
                        text = rightSecondary,
                        style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.End
                    )
                }
            }
        }
    }
}

@Composable
private fun ComparisonResultBottomBar(
    aiState: AiAnalysisUiState<AiPortfolioComparisonReport>,
    onReset: () -> Unit,
    onRequestAi: () -> Unit
) {
    val aiButtonLabel = when (aiState) {
        is AiAnalysisUiState.Success -> stringResource(R.string.comparison_ai_view_saved_short)
        is AiAnalysisUiState.Loading,
        is AiAnalysisUiState.Streaming -> stringResource(R.string.comparison_ai_loading_short)
        is AiAnalysisUiState.Idle,
        is AiAnalysisUiState.Error -> stringResource(R.string.watchonly_action_analyze)
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp)
                .height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RippleButton(
                text = stringResource(R.string.comparison_action_new),
                size = RippleButtonSize.FILL,
                variant = RippleButtonVariant.SECONDARY,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .testTag("comparison_reset_btn"),
                onClick = onReset
            )

            RippleButton(
                text = aiButtonLabel,
                size = RippleButtonSize.FILL,
                variant = RippleButtonVariant.PRIMARY,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .testTag("comparison_ai_trigger_btn"),
                onClick = onRequestAi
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
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primary,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .clickable(onClick = onOpenAi)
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
            Text(
                text = aiState.message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag("comparison_ai_error_msg")
            )
        }
        is AiAnalysisUiState.Idle,
        is AiAnalysisUiState.Loading,
        is AiAnalysisUiState.Streaming -> Unit
    }
}
