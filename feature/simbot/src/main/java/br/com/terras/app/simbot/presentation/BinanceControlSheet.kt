package br.com.terras.app.simbot.presentation

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import br.com.terras.app.cryptotrend.core.dsm.R
import br.com.terras.app.dsm.ui.component.RippleButton
import br.com.terras.app.dsm.ui.component.RippleButtonSize
import br.com.terras.app.dsm.ui.component.RippleButtonVariant
import br.com.terras.app.dsm.ui.component.RippleTextField
import br.com.terras.app.dsm.ui.component.RippleTextFieldSize
import br.com.terras.app.dsm.ui.component.SelectionTileGroup
import br.com.terras.app.dsm.ui.component.SelectionTileItem
import br.com.terras.app.dsm.ui.theme.AppBottomSpacing
import br.com.terras.app.dsm.ui.theme.asMoneyStyle
import br.com.terras.app.market.model.MarketCoinTarget
import br.com.terras.app.simbot.binance.vault.BinanceQuoteAsset
import br.com.terras.app.simbot.binance.vault.BinanceVaultState
import br.com.terras.app.simbot.domain.SimBotProfileMatrix
import br.com.terras.app.simbot.domain.SimBotRiskProfile
import java.util.Locale

private enum class BinanceControlStep(val stepNumber: Int) {
    MAIN(1),
    EDIT_COINS(2)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BinanceControlSheet(
    vaultState: BinanceVaultState,
    displayCurrency: SimDisplayCurrency,
    isBusy: Boolean,
    onReconcileNow: () -> Unit,
    onToggleActive: () -> Unit,
    onUpdateMaxCapital: (Double) -> Unit,
    onEmergencyCloseAll: () -> Unit,
    onRevokeVault: () -> Unit,
    onDismiss: () -> Unit,
    coinPickerQuery: String = "",
    coinPickerResults: List<MarketCoinTarget> = emptyList(),
    isCoinPickerLoading: Boolean = false,
    onCoinPickerQueryChange: (String) -> Unit = {},
    onSaveTrackedCoins: (List<MarketCoinTarget>) -> Unit = {},
    onSelectProfile: (SimBotRiskProfile) -> Unit = {},
    onSelectQuoteAsset: (BinanceQuoteAsset) -> Unit = {},
    coinAvatar: @Composable (imageUrl: String, symbol: String, sizeDp: Int) -> Unit = { _, _, _ -> }
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val statusBarTopPadding = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    var currentStep by remember { mutableStateOf(BinanceControlStep.MAIN) }
    var draftCoins by remember(vaultState.trackedCoins) { mutableStateOf(vaultState.trackedCoins) }
    var draftQuoteAsset by remember(vaultState.resolvedQuoteAsset) { mutableStateOf(vaultState.resolvedQuoteAsset) }
    val quoteOptions = remember { BinanceQuoteAsset.entries.map { it.symbol } }
    val formattedCurrentCap = remember(vaultState.maxAllocatedCapitalUsd, displayCurrency) {
        if (vaultState.maxAllocatedCapitalUsd > 0.0) {
            val converted = displayCurrency.convertFromUsd(vaultState.maxAllocatedCapitalUsd)
            if (kotlin.math.abs(converted - kotlin.math.round(converted)) < 0.005) {
                kotlin.math.round(converted).toLong().toString()
            } else {
                String.format(Locale.US, "%.2f", converted)
            }
        } else {
            ""
        }
    }
    var capInput by remember(formattedCurrentCap) { mutableStateOf(formattedCurrentCap) }
    var showEmergencyConfirm by remember { mutableStateOf(false) }
    var showRevokeConfirm by remember { mutableStateOf(false) }
    val maxMonitoredCoins = SimBotProfileMatrix.maxMonitoredCoins

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        windowInsets = WindowInsets(0, 0, 0, 0),
        modifier = Modifier
            .padding(top = statusBarTopPadding)
            .testTag("binance_control_sheet")
    ) {
        BackHandler(enabled = currentStep == BinanceControlStep.EDIT_COINS) {
            draftCoins = vaultState.trackedCoins
            draftQuoteAsset = vaultState.resolvedQuoteAsset
            onCoinPickerQueryChange("")
            currentStep = BinanceControlStep.MAIN
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .align(Alignment.CenterHorizontally)
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = AppBottomSpacing.BottomActionPadding),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                when (currentStep) {
                    BinanceControlStep.MAIN -> {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_binance_24dp),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.inversePrimary,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.binance_controls_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.surface
                            )
                            Text(
                                text = stringResource(
                                    R.string.binance_vault_fingerprint,
                                    vaultState.keyFingerprint.ifBlank { "----" },
                                    vaultState.signatureType.displayLabel
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        SimBadgePill(text = stringResource(R.string.binance_badge_spot_long))
                    }

                    BinanceControlStep.EDIT_COINS -> {
                        IconButton(
                            onClick = {
                                draftCoins = vaultState.trackedCoins
                                onCoinPickerQueryChange("")
                                currentStep = BinanceControlStep.MAIN
                            },
                            modifier = Modifier.testTag("binance_settings_coins_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.simbot_step_back_cd),
                                tint = MaterialTheme.colorScheme.surface
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.simbot_step_choose_coins_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.surface
                            )
                            Text(
                                text = stringResource(R.string.simbot_step_choose_coins_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            AnimatedContent(
                targetState = currentStep,
                transitionSpec = {
                    val forward = targetState.stepNumber >= initialState.stepNumber
                    val enterSlide = slideInHorizontally(
                        animationSpec = tween(280, easing = FastOutSlowInEasing),
                        initialOffsetX = { fullWidth -> if (forward) fullWidth / 4 else -fullWidth / 4 }
                    ) + fadeIn(tween(240))
                    val exitSlide = slideOutHorizontally(
                        animationSpec = tween(220, easing = FastOutSlowInEasing),
                        targetOffsetX = { fullWidth -> if (forward) -fullWidth / 4 else fullWidth / 4 }
                    ) + fadeOut(tween(180))
                    enterSlide togetherWith exitSlide
                },
                label = "BinanceControlStepContent"
            ) { step ->
                when (step) {
                    BinanceControlStep.MAIN -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            // Flat monitored cryptocurrencies row (exact SimBotSettingsSheet mirror)
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.simbot_coin_section_title),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.surface
                                )
                                val monitoredSummary = remember(vaultState.trackedCoins) {
                                    vaultState.trackedCoins.joinToString(", ") { coin ->
                                        coin.symbol.ifBlank { coin.coinId.uppercase(Locale.US) }
                                    }
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = 48.dp)
                                        .clickable {
                                            draftCoins = vaultState.trackedCoins
                                            draftQuoteAsset = vaultState.resolvedQuoteAsset
                                            currentStep = BinanceControlStep.EDIT_COINS
                                        }
                                        .padding(vertical = 4.dp)
                                        .testTag("binance_settings_coins_row"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = if (monitoredSummary.isNotEmpty()) {
                                            "$monitoredSummary · ${vaultState.resolvedQuoteAsset.symbol}"
                                        } else {
                                            stringResource(R.string.simbot_no_coin_selected)
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = if (monitoredSummary.isNotEmpty()) {
                                            MaterialTheme.colorScheme.surface
                                        } else {
                                            MaterialTheme.colorScheme.error
                                        },
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(end = 8.dp)
                                    )
                                    TextButton(
                                        onClick = {
                                            draftCoins = vaultState.trackedCoins
                                            draftQuoteAsset = vaultState.resolvedQuoteAsset
                                            currentStep = BinanceControlStep.EDIT_COINS
                                        },
                                        modifier = Modifier
                                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                            .testTag("binance_change_coin_button")
                                    ) {
                                        Text(
                                            text = stringResource(R.string.simbot_coin_change_action),
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.scrim
                                        )
                                    }
                                }
                            }

                            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)

                            // Risk profile tiles (exact SimBotSettingsSheet mirror)
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = stringResource(R.string.simbot_profile_section_title),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.surface
                                )
                                SelectionTileGroup(
                                    items = listOf(
                                        SelectionTileItem(
                                            value = SimBotRiskProfile.CONSERVATIVE,
                                            title = SimBotRiskProfile.CONSERVATIVE.displayLabel(),
                                            subtitle = SimBotRiskProfile.CONSERVATIVE.subtitleLabel(),
                                            accentColor = MaterialTheme.colorScheme.scrim,
                                            testTag = "binance_settings_profile_conservative"
                                        ),
                                        SelectionTileItem(
                                            value = SimBotRiskProfile.MODERATE,
                                            title = SimBotRiskProfile.MODERATE.displayLabel(),
                                            subtitle = SimBotRiskProfile.MODERATE.subtitleLabel(),
                                            accentColor = MaterialTheme.colorScheme.inversePrimary,
                                            testTag = "binance_settings_profile_moderate"
                                        ),
                                        SelectionTileItem(
                                            value = SimBotRiskProfile.ADVANCED,
                                            title = SimBotRiskProfile.ADVANCED.displayLabel(),
                                            subtitle = SimBotRiskProfile.ADVANCED.subtitleLabel(),
                                            accentColor = MaterialTheme.colorScheme.error,
                                            testTag = "binance_settings_profile_advanced"
                                        )
                                    ),
                                    selectedValue = vaultState.profile,
                                    onSelect = onSelectProfile,
                                    columns = 1,
                                    verticalSpacing = 8.dp
                                )
                            }

                            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)

                            Text(
                                text = stringResource(R.string.binance_edit_cap_title, displayCurrency.code),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.surface
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                RippleTextField(
                                    value = capInput,
                                    onValueChange = { capInput = it },
                                    placeholder = stringResource(R.string.binance_edit_cap_hint),
                                    prefix = {
                                        Text(
                                            text = displayCurrency.symbol,
                                            style = MaterialTheme.typography.bodyLarge.asMoneyStyle(),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    },
                                    textStyle = MaterialTheme.typography.bodyLarge.asMoneyStyle(),
                                    singleLine = true,
                                    size = RippleTextFieldSize.FILL,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("binance_edit_cap_input")
                                )
                                val parsed = capInput.replace(',', '.').trim().toDoubleOrNull() ?: 0.0
                                RippleButton(
                                    text = stringResource(R.string.binance_save_cap),
                                    size = RippleButtonSize.SMALL,
                                    variant = RippleButtonVariant.SECONDARY,
                                    enabled = parsed > 0.0 && !isBusy,
                                    modifier = Modifier.testTag("binance_save_cap_btn"),
                                    onClick = {
                                        onUpdateMaxCapital(parsed)
                                    }
                                )
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(IntrinsicSize.Min),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RippleButton(
                                    text = stringResource(R.string.binance_reconcile_now),
                                    size = RippleButtonSize.FILL,
                                    variant = RippleButtonVariant.SECONDARY,
                                    enabled = !isBusy,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .testTag("binance_reconcile_btn"),
                                    onClick = onReconcileNow
                                )
                                RippleButton(
                                    text = if (vaultState.isLiveBotActive) {
                                        stringResource(R.string.binance_pause_entries)
                                    } else {
                                        stringResource(R.string.binance_resume_entries)
                                    },
                                    size = RippleButtonSize.FILL,
                                    variant = RippleButtonVariant.PRIMARY,
                                    enabled = !isBusy && (vaultState.isLiveBotActive || vaultState.trackedCoins.isNotEmpty()),
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .testTag("binance_toggle_live_btn"),
                                    onClick = onToggleActive
                                )
                            }

                            Spacer(modifier = Modifier.height(2.dp))
                            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)

                            Text(
                                text = stringResource(R.string.binance_emergency_zone_title),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.error
                            )
                            Text(
                                text = stringResource(R.string.binance_report_usd_note),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            RippleButton(
                                text = stringResource(R.string.binance_emergency_close_all),
                                size = RippleButtonSize.FILL,
                                variant = RippleButtonVariant.DESTRUCTIVE,
                                enabled = !isBusy,
                                isLoading = isBusy,
                                modifier = Modifier.testTag("binance_emergency_close_btn"),
                                onClick = { showEmergencyConfirm = true }
                            )

                            RippleButton(
                                text = stringResource(R.string.binance_revoke_vault),
                                size = RippleButtonSize.FILL,
                                variant = RippleButtonVariant.SECONDARY,
                                enabled = !isBusy,
                                modifier = Modifier.testTag("binance_revoke_vault_btn"),
                                onClick = { showRevokeConfirm = true }
                            )
                        }
                    }

                    BinanceControlStep.EDIT_COINS -> {
                        val saveLabel = if (draftCoins.isNotEmpty()) {
                            stringResource(R.string.simbot_step_save_coins, draftCoins.size)
                        } else {
                            stringResource(R.string.simbot_step_continue)
                        }
                        SimBotCoinPickerStepContent(
                            selectedCoins = draftCoins,
                            maxSelection = maxMonitoredCoins,
                            query = coinPickerQuery,
                            results = coinPickerResults,
                            isLoading = isCoinPickerLoading,
                            confirmButtonLabel = saveLabel,
                            confirmButtonTestTag = "binance_settings_save_coins_button",
                            onQueryChange = onCoinPickerQueryChange,
                            onToggleCoin = { coin ->
                                draftCoins = toggleCoinInList(
                                    current = draftCoins,
                                    coin = coin,
                                    maxSelection = maxMonitoredCoins
                                )
                            },
                            onConfirm = {
                                if (draftQuoteAsset != vaultState.resolvedQuoteAsset) {
                                    onSelectQuoteAsset(draftQuoteAsset)
                                }
                                onSaveTrackedCoins(draftCoins)
                                currentStep = BinanceControlStep.MAIN
                            },
                            coinAvatar = coinAvatar,
                            quoteOptions = quoteOptions,
                            selectedQuote = draftQuoteAsset.symbol,
                            onQuoteSelect = { symbol ->
                                draftQuoteAsset = BinanceQuoteAsset.fromStorage(symbol)
                            }
                        )
                    }
                }
            }
        }
    }

    if (showEmergencyConfirm) {
        AlertDialog(
            onDismissRequest = { showEmergencyConfirm = false },
            containerColor = MaterialTheme.colorScheme.primary,
            titleContentColor = MaterialTheme.colorScheme.surface,
            textContentColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
            title = { Text(stringResource(R.string.binance_emergency_close_confirm_title)) },
            text = { Text(stringResource(R.string.binance_emergency_close_confirm_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showEmergencyConfirm = false
                        onEmergencyCloseAll()
                        onDismiss()
                    },
                    modifier = Modifier.testTag("binance_emergency_confirm_cta")
                ) {
                    Text(
                        text = stringResource(R.string.binance_emergency_close_confirm_cta),
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showEmergencyConfirm = false }) {
                    Text(
                        text = stringResource(R.string.binance_cancel),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        )
    }

    if (showRevokeConfirm) {
        AlertDialog(
            onDismissRequest = { showRevokeConfirm = false },
            containerColor = MaterialTheme.colorScheme.primary,
            titleContentColor = MaterialTheme.colorScheme.surface,
            textContentColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
            title = { Text(stringResource(R.string.binance_revoke_confirm_title)) },
            text = { Text(stringResource(R.string.binance_revoke_confirm_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showRevokeConfirm = false
                        onRevokeVault()
                        onDismiss()
                    },
                    modifier = Modifier.testTag("binance_revoke_confirm_cta")
                ) {
                    Text(
                        text = stringResource(R.string.binance_revoke_confirm_cta),
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showRevokeConfirm = false }) {
                    Text(
                        text = stringResource(R.string.binance_cancel),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        )
    }
}
