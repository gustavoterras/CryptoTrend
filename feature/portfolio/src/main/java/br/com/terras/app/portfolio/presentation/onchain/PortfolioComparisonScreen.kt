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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import br.com.terras.app.dsm.ui.theme.asMoneyStyle
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PortfolioComparisonScreenCompose(
    viewModel: OnChainWalletViewModel = hiltViewModel(),
    onBackPress: () -> Unit
) {
    val state by viewModel.comparisonState.collectAsStateWithLifecycle()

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
                .padding(innerPadding)
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp, vertical = 12.dp),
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
                            .padding(top = 8.dp, bottom = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = {
                                QrWalletScanner.scanQrAddress(
                                    context = context,
                                    onResult = viewModel::onComparisonTargetAddressChanged,
                                    onError = viewModel::onComparisonQrError
                                )
                            },
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.surface
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 52.dp)
                                .testTag("comparison_qr_btn")
                        ) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_qr_code_scanner_24dp),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.scrim,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.size(6.dp))
                            Text(
                                text = stringResource(R.string.watchonly_action_scan_qr),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.surface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Button(
                            onClick = viewModel::runPortfolioComparison,
                            enabled = canCompare,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.scrim,
                                contentColor = Color.White
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 52.dp)
                                .testTag("comparison_submit_btn")
                        ) {
                            Text(
                                text = stringResource(R.string.portfolio_shortcut_compare),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        ComparisonResultSection(
                            comparison = state.comparison!!,
                            aiState = state.aiComparisonState,
                            onRequestAi = viewModel::openComparisonAiSheet,
                            onReset = viewModel::resetComparison
                        )
                        Spacer(modifier = Modifier.height(24.dp))
                    }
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
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.04f),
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
    val accentColor = MaterialTheme.colorScheme.scrim
    val selectionColors = remember(accentColor) {
        TextSelectionColors(
            handleColor = accentColor,
            backgroundColor = accentColor.copy(alpha = 0.25f)
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text(label) },
            placeholder = { Text(stringResource(R.string.watchonly_address_placeholder)) },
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
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = MaterialTheme.colorScheme.surface,
                unfocusedTextColor = MaterialTheme.colorScheme.surface,
                focusedBorderColor = MaterialTheme.colorScheme.scrim,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                focusedLabelColor = MaterialTheme.colorScheme.scrim,
                unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                focusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
                unfocusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
                cursorColor = MaterialTheme.colorScheme.scrim,
                selectionColors = selectionColors,
                errorBorderColor = MaterialTheme.colorScheme.error,
                errorLabelColor = MaterialTheme.colorScheme.error,
                errorCursorColor = MaterialTheme.colorScheme.error
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag(inputTag)
        )

        WalletValidationFeedbackBanner(validation = validation)
    }
}

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.ComparisonResultSection(
    comparison: PortfolioComparison,
    aiState: AiAnalysisUiState<AiPortfolioComparisonReport>,
    onRequestAi: () -> Unit,
    onReset: () -> Unit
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

    HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)

    // Top divergences
    if (comparison.topDivergences.isNotEmpty()) {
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
        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
    }

    // AI Comparative Analysis Section
    ComparisonAiSection(
        sideALabel = a.title,
        sideBLabel = b.title,
        aiState = aiState,
        onRequestAi = onRequestAi
    )

    TextButton(
        onClick = onReset,
        modifier = Modifier
            .align(Alignment.CenterHorizontally)
            .defaultMinSize(minHeight = 48.dp)
            .testTag("comparison_reset_btn")
    ) {
        Text(
            text = stringResource(R.string.comparison_action_new),
            color = MaterialTheme.colorScheme.onSurfaceVariant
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
private fun ComparisonAiSection(
    sideALabel: String,
    sideBLabel: String,
    aiState: AiAnalysisUiState<AiPortfolioComparisonReport>,
    onRequestAi: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = stringResource(R.string.comparison_section_ai),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.surface
        )

        val buttonLabel = when (aiState) {
            is AiAnalysisUiState.Success -> stringResource(R.string.comparison_ai_view_saved)
            is AiAnalysisUiState.Loading,
            is AiAnalysisUiState.Streaming -> stringResource(R.string.comparison_ai_loading)
            is AiAnalysisUiState.Idle,
            is AiAnalysisUiState.Error -> stringResource(R.string.comparison_ai_trigger)
        }

        OutlinedButton(
            onClick = onRequestAi,
            colors = ButtonDefaults.outlinedButtonColors(
                contentColor = MaterialTheme.colorScheme.surface
            ),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
                .testTag("comparison_ai_trigger_btn")
        ) {
            if (aiState is AiAnalysisUiState.Loading || aiState is AiAnalysisUiState.Streaming) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.scrim
                )
            } else {
                Icon(
                    painter = painterResource(id = R.drawable.ic_ai_sparkle_24dp),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.scrim,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.size(8.dp))
            Text(
                text = buttonLabel,
                color = MaterialTheme.colorScheme.surface,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (aiState is AiAnalysisUiState.Success) {
            Text(
                text = aiState.data.headline,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
