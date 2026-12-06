package br.com.terras.app.portfolio.presentation.onchain

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.terras.app.common.ai.AiAnalysisUiState
import br.com.terras.app.common.ai.AiEducationalPill
import br.com.terras.app.common.ai.AiOnChainDiagnosticReport
import br.com.terras.app.common.formatCryptoQuantity
import br.com.terras.app.common.onchain.OnChainPortfolio
import br.com.terras.app.common.onchain.WalletNetworkFamily
import br.com.terras.app.common.onchain.WalletSecurityBlockReason
import br.com.terras.app.common.onchain.WalletValidationResult
import br.com.terras.app.cryptotrend.core.dsm.R
import br.com.terras.app.dsm.ui.theme.asMoneyStyle
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WatchOnlyWalletSheet(
    state: WatchOnlyUiState,
    onModeChange: (WatchOnlyMode) -> Unit,
    onAddressChange: (String) -> Unit,
    onQrError: (String?) -> Unit,
    onFetchWallet: () -> Unit,
    onRequestAiDiagnostic: () -> Unit,
    onConfirmImport: () -> Unit,
    onResetSession: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var showClipboardEmptyNotice by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 6.dp)
                .testTag("watchonly_wallet_sheet"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.watchonly_sheet_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.surface
                    )
                    Text(
                        text = stringResource(R.string.watchonly_sheet_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        .testTag("watchonly_close_btn")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.action_close),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Mode selector (flat underline TabRow)
            val selectedTabIndex = if (state.mode == WatchOnlyMode.IMPORT_FROM_SCRATCH) 0 else 1
            TabRow(
                selectedTabIndex = selectedTabIndex,
                containerColor = MaterialTheme.colorScheme.background,
                contentColor = MaterialTheme.colorScheme.surface,
                indicator = { positions ->
                    if (selectedTabIndex < positions.size) {
                        TabRowDefaults.SecondaryIndicator(
                            modifier = Modifier
                                .tabIndicatorOffset(positions[selectedTabIndex])
                                .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp)),
                            height = 2.5.dp,
                            color = MaterialTheme.colorScheme.scrim
                        )
                    }
                },
                divider = {
                    HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                }
            ) {
                Tab(
                    selected = selectedTabIndex == 0,
                    onClick = {
                        showClipboardEmptyNotice = false
                        onModeChange(WatchOnlyMode.IMPORT_FROM_SCRATCH)
                    },
                    modifier = Modifier.testTag("watchonly_mode_import_tab"),
                    text = {
                        Text(
                            text = stringResource(R.string.watchonly_mode_import),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (selectedTabIndex == 0) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                )
                Tab(
                    selected = selectedTabIndex == 1,
                    onClick = {
                        showClipboardEmptyNotice = false
                        onModeChange(WatchOnlyMode.EPHEMERAL_INSIGHTS)
                    },
                    modifier = Modifier.testTag("watchonly_mode_insights_tab"),
                    text = {
                        Text(
                            text = stringResource(R.string.watchonly_mode_insights),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (selectedTabIndex == 1) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                )
            }

            if (state.fetchedPortfolio == null) {
                WatchOnlyAddressInputSection(
                    addressInput = state.addressInput,
                    validation = state.validation,
                    isFetching = state.isFetching,
                    fetchError = state.fetchError,
                    qrErrorMessage = state.qrErrorMessage,
                    showClipboardEmptyNotice = showClipboardEmptyNotice,
                    mode = state.mode,
                    onAddressChange = { updated ->
                        showClipboardEmptyNotice = false
                        onAddressChange(updated)
                    },
                    onPasteClick = {
                        val pasted = ClipboardAddressReader.readText(context, clipboard)
                        if (!pasted.isNullOrEmpty()) {
                            showClipboardEmptyNotice = false
                            onAddressChange(pasted)
                        } else {
                            showClipboardEmptyNotice = true
                        }
                    },
                    onScanQrClick = {
                        showClipboardEmptyNotice = false
                        QrWalletScanner.scanQrAddress(
                            context = context,
                            onResult = onAddressChange,
                            onError = onQrError
                        )
                    },
                    onSubmit = onFetchWallet
                )
            } else {
                WatchOnlyFetchedPreviewSection(
                    portfolio = state.fetchedPortfolio,
                    mode = state.mode,
                    isImporting = state.isImporting,
                    fetchError = state.fetchError,
                    aiState = state.aiDiagnosticState,
                    onConfirmImport = onConfirmImport,
                    onRequestAiDiagnostic = onRequestAiDiagnostic,
                    onResetSession = onResetSession
                )
            }

            Spacer(modifier = Modifier.height(14.dp))
        }
    }
}

@Composable
internal fun WatchOnlyAddressInputSection(
    addressInput: String,
    validation: WalletValidationResult,
    isFetching: Boolean,
    fetchError: String?,
    qrErrorMessage: String?,
    showClipboardEmptyNotice: Boolean,
    mode: WatchOnlyMode,
    onAddressChange: (String) -> Unit,
    onPasteClick: () -> Unit,
    onScanQrClick: () -> Unit,
    onSubmit: () -> Unit
) {
    val accentColor = MaterialTheme.colorScheme.scrim
    val selectionColors = remember(accentColor) {
        TextSelectionColors(
            handleColor = accentColor,
            backgroundColor = accentColor.copy(alpha = 0.25f)
        )
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        OutlinedTextField(
            value = addressInput,
            onValueChange = onAddressChange,
            label = { Text(stringResource(R.string.watchonly_address_label)) },
            placeholder = { Text(stringResource(R.string.watchonly_address_placeholder)) },
            maxLines = 3,
            isError = validation is WalletValidationResult.SecurityBlocked ||
                validation is WalletValidationResult.InvalidFormat,
            keyboardOptions = KeyboardOptions(
                autoCorrect = false,
                keyboardType = KeyboardType.Ascii,
                imeAction = ImeAction.Done
            ),
            keyboardActions = KeyboardActions(
                onDone = {
                    if (validation is WalletValidationResult.Valid && !isFetching) {
                        onSubmit()
                    }
                }
            ),
            trailingIcon = {
                if (addressInput.isNotEmpty()) {
                    IconButton(
                        onClick = { onAddressChange("") },
                        modifier = Modifier.testTag("watchonly_clear_input_btn")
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
                        modifier = Modifier.testTag("watchonly_inline_paste_btn")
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
                .testTag("watchonly_address_input")
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onPasteClick,
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.surface
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("watchonly_paste_btn")
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_content_copy_24dp),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.size(6.dp))
                Text(
                    text = stringResource(R.string.watchonly_action_paste),
                    color = MaterialTheme.colorScheme.surface,
                    fontWeight = FontWeight.SemiBold
                )
            }

            OutlinedButton(
                onClick = onScanQrClick,
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.surface
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("watchonly_qr_btn")
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_qr_code_scanner_24dp),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.size(6.dp))
                Text(
                    text = stringResource(R.string.watchonly_action_scan_qr),
                    color = MaterialTheme.colorScheme.surface,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        WalletValidationFeedbackBanner(validation = validation)

        if (showClipboardEmptyNotice) {
            Text(
                text = stringResource(R.string.watchonly_clipboard_empty),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("watchonly_clipboard_empty_msg")
            )
        }

        if (qrErrorMessage != null) {
            Text(
                text = stringResource(R.string.watchonly_qr_unavailable),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (!fetchError.isNullOrBlank()) {
            Text(
                text = fetchError,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag("watchonly_fetch_error")
            )
        }

        if (isFetching) {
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
                    text = stringResource(R.string.watchonly_loading_chains),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Button(
            onClick = onSubmit,
            enabled = validation is WalletValidationResult.Valid && !isFetching,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.scrim,
                contentColor = Color.White
            ),
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 50.dp)
                .testTag("watchonly_submit_btn")
        ) {
            Text(
                text = if (mode == WatchOnlyMode.IMPORT_FROM_SCRATCH) {
                    stringResource(R.string.watchonly_action_fetch)
                } else {
                    stringResource(R.string.watchonly_action_analyze)
                },
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
internal fun WalletValidationFeedbackBanner(validation: WalletValidationResult) {
    when (validation) {
        is WalletValidationResult.Empty -> Unit
        is WalletValidationResult.Valid -> {
            val networkLabel = when (validation.networkFamily) {
                WalletNetworkFamily.EVM -> stringResource(R.string.watchonly_network_evm)
                WalletNetworkFamily.BITCOIN -> stringResource(R.string.watchonly_network_bitcoin)
                WalletNetworkFamily.SOLANA -> stringResource(R.string.watchonly_network_solana)
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("watchonly_valid_network_badge"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.scrim,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "$networkLabel • ${validation.maskedAddress}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.scrim
                )
            }
        }
        is WalletValidationResult.SecurityBlocked -> {
            val (titleRes, bodyRes) = when (validation.reason) {
                WalletSecurityBlockReason.SEED_PHRASE ->
                    R.string.watchonly_security_seed_title to R.string.watchonly_security_seed_body
                WalletSecurityBlockReason.PRIVATE_KEY ->
                    R.string.watchonly_security_privkey_title to R.string.watchonly_security_privkey_body
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.error.copy(alpha = 0.08f))
                    .padding(12.dp)
                    .testTag("watchonly_security_blocked_banner"),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Warning,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(20.dp)
                )
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(titleRes),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.error
                    )
                    Text(
                        text = stringResource(bodyRes),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.surface,
                        lineHeight = 18.sp
                    )
                }
            }
        }
        is WalletValidationResult.InvalidFormat -> {
            Text(
                text = stringResource(R.string.watchonly_invalid_format),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag("watchonly_invalid_format_msg")
            )
        }
    }
}

@Composable
internal fun WatchOnlyFetchedPreviewSection(
    portfolio: OnChainPortfolio,
    mode: WatchOnlyMode,
    isImporting: Boolean,
    fetchError: String?,
    aiState: AiAnalysisUiState<AiOnChainDiagnosticReport>,
    onConfirmImport: () -> Unit,
    onRequestAiDiagnostic: () -> Unit,
    onResetSession: () -> Unit,
    isEmptyPortfolio: Boolean = false
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("watchonly_fetched_preview"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Summary metrics (flat)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "${portfolio.maskedAddress} • ${portfolio.networkFamily.name}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = OnChainWalletViewModel.formatUsd(portfolio.totalValueUsd),
                    style = MaterialTheme.typography.headlineSmall.asMoneyStyle(),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.surface
                )
                Text(
                    text = OnChainWalletViewModel.formatBrl(portfolio.totalValueBrl),
                    style = MaterialTheme.typography.bodySmall.asMoneyStyle(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = String.format(
                        Locale.US,
                        "L1 %.0f%% • L2 %.0f%%",
                        portfolio.l1AllocationPercent,
                        portfolio.l2AllocationPercent
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.surface
                )
                Text(
                    text = String.format(Locale.US, "Stable %.0f%%", portfolio.stablecoinPercent),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (portfolio.fromCache) {
                    Text(
                        text = stringResource(R.string.watchonly_cache_badge),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.scrim
                    )
                }
            }
        }

        if (portfolio.activitySummary.recentTransactionCount > 0) {
            Text(
                text = stringResource(
                    R.string.watchonly_activity_summary,
                    portfolio.activitySummary.recentTransactionCount,
                    OnChainWalletViewModel.formatUsd(portfolio.activitySummary.estimatedFeesUsd)
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (portfolio.hasPartialFailure) {
            Text(
                text = stringResource(
                    R.string.watchonly_partial_failure_banner,
                    portfolio.failedChains.joinToString(", ") { it.displayName }
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }

        if (portfolio.filteredSpamCount > 0) {
            Text(
                text = stringResource(R.string.watchonly_spam_filtered_notice, portfolio.filteredSpamCount),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)

        if (portfolio.holdings.isEmpty()) {
            Text(
                text = stringResource(R.string.watchonly_empty_verified_balances),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            portfolio.holdings.take(10).forEachIndexed { idx, holding ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${holding.symbol} • ${holding.network.displayName}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.surface
                        )
                        Text(
                            text = "${holding.quantity.formatCryptoQuantity()} ${holding.symbol} (${String.format(Locale.US, "%.1f%%", holding.allocationPercent)})",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = OnChainWalletViewModel.formatUsd(holding.valueUsd),
                        style = MaterialTheme.typography.bodyMedium.asMoneyStyle(),
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.surface
                    )
                }
                if (idx != portfolio.holdings.take(10).lastIndex) {
                    HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }

        if (!fetchError.isNullOrBlank()) {
            Text(
                text = fetchError,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }

        if (mode == WatchOnlyMode.IMPORT_FROM_SCRATCH && portfolio.holdings.isNotEmpty()) {
            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = stringResource(
                        if (isEmptyPortfolio) {
                            R.string.portfolio_empty_import_privacy_notice
                        } else {
                            R.string.watchonly_import_replace_notice
                        }
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 18.sp
                )
            }
            val uniqueAssetCount = portfolio.holdings.map { it.coinGeckoId.lowercase(Locale.US) }.distinct().size
            Button(
                onClick = onConfirmImport,
                enabled = !isImporting,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.scrim,
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 50.dp)
                    .testTag("watchonly_confirm_import_btn")
            ) {
                Text(
                    text = stringResource(
                        if (isEmptyPortfolio) {
                            R.string.portfolio_empty_import_confirm_cta
                        } else {
                            R.string.watchonly_action_confirm_import
                        },
                        uniqueAssetCount
                    ),
                    fontWeight = FontWeight.Bold
                )
            }
        }

        if (mode == WatchOnlyMode.EPHEMERAL_INSIGHTS && portfolio.holdings.isNotEmpty()) {
            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
            OnChainAiDiagnosticBlock(
                aiState = aiState,
                onTrigger = onRequestAiDiagnostic
            )
        }

        TextButton(
            onClick = onResetSession,
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .defaultMinSize(minHeight = 48.dp)
                .testTag("watchonly_reset_btn")
        ) {
            Text(
                text = stringResource(R.string.watchonly_action_discard_and_new),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun OnChainAiDiagnosticBlock(
    aiState: AiAnalysisUiState<AiOnChainDiagnosticReport>,
    onTrigger: () -> Unit
) {
    when (aiState) {
        is AiAnalysisUiState.Idle -> {
            OutlinedButton(
                onClick = onTrigger,
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.surface
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("watchonly_ai_trigger_btn")
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_ai_sparkle_24dp),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.scrim,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.size(8.dp))
                Text(
                    text = stringResource(R.string.watchonly_action_analyze),
                    color = MaterialTheme.colorScheme.surface,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
        is AiAnalysisUiState.Loading -> {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.scrim
                )
                Text(
                    text = stringResource(R.string.watchonly_ai_loading),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        is AiAnalysisUiState.Streaming -> {
            OnChainAiDiagnosticContent(report = aiState.partialData)
        }
        is AiAnalysisUiState.Success -> {
            OnChainAiDiagnosticContent(report = aiState.data)
        }
        is AiAnalysisUiState.Error -> {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = aiState.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
                TextButton(onClick = onTrigger) {
                    Text(stringResource(R.string.action_retry), color = MaterialTheme.colorScheme.scrim)
                }
            }
        }
    }
}

@Composable
private fun OnChainAiDiagnosticContent(report: AiOnChainDiagnosticReport) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("watchonly_ai_diagnostic_content"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_ai_sparkle_24dp),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.scrim,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = stringResource(R.string.ai_badge_gemini),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.scrim
                )
            }
            Text(
                text = "${stringResource(R.string.watchonly_ai_score_label)}: ${report.diversificationScore}/10",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.surface
            )
        }

        Text(
            text = report.headline,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.surface
        )

        DiagnosticTextSection(
            label = stringResource(R.string.watchonly_ai_section_concentration),
            body = report.assetConcentrationSummary
        )
        DiagnosticTextSection(
            label = stringResource(R.string.watchonly_ai_section_omnichain),
            body = report.omnichainDistributionSummary
        )
        DiagnosticTextSection(
            label = stringResource(R.string.watchonly_ai_section_behavior),
            body = report.behaviorAndGasSummary
        )

        if (report.structuralRisks.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.watchonly_ai_section_risks),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.surface
                )
                report.structuralRisks.forEach { risk ->
                    Text(
                        text = "• $risk",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 18.sp
                    )
                }
            }
        }

        if (report.educationalPills.isNotEmpty()) {
            EducationalPillsFlatSection(pills = report.educationalPills)
        }

        Text(
            text = report.disclaimer,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            lineHeight = 16.sp
        )
    }
}

@Composable
internal fun DiagnosticTextSection(
    label: String,
    body: String
) {
    if (body.isBlank()) return
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.surface
        )
        Text(
            text = body,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            lineHeight = 18.sp
        )
    }
}

@Composable
internal fun EducationalPillsFlatSection(pills: List<AiEducationalPill>) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = stringResource(R.string.watchonly_ai_section_pills),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.surface
        )
        pills.forEachIndexed { index, pill ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = "${pill.category.uppercase(Locale.US)} • ${pill.title}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.scrim
                )
                Text(
                    text = pill.explanation,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 18.sp
                )
            }
            if (index != pills.lastIndex) {
                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
    }
}
