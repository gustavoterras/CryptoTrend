package br.com.terras.app.simbot.presentation

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ApplicationInfo
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.terras.app.cryptotrend.core.dsm.R
import br.com.terras.app.dsm.ui.component.RippleButton
import br.com.terras.app.dsm.ui.component.RippleButtonSize
import br.com.terras.app.dsm.ui.component.RippleButtonVariant
import br.com.terras.app.dsm.ui.component.SelectionTileGroup
import androidx.compose.runtime.LaunchedEffect
import br.com.terras.app.dsm.ui.component.SelectionTileItem
import br.com.terras.app.dsm.ui.theme.AppBottomSpacing
import br.com.terras.app.dsm.ui.theme.asMoneyStyle
import br.com.terras.app.market.model.MarketCoinTarget
import br.com.terras.app.simbot.binance.vault.BinanceKeyVerificationResult
import br.com.terras.app.simbot.binance.vault.BinanceQrScanner
import br.com.terras.app.simbot.binance.vault.BinanceSignatureType
import br.com.terras.app.simbot.binance.vault.DeviceAuthHelper
import br.com.terras.app.simbot.binance.vault.Ed25519BinanceSigner
import br.com.terras.app.simbot.domain.SimBotProfileMatrix
import br.com.terras.app.simbot.domain.SimBotRiskProfile
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BinanceVaultWizardSheet(
    onConnected: () -> Unit,
    onDismiss: () -> Unit,
    coinAvatar: @Composable (imageUrl: String, symbol: String, sizeDp: Int) -> Unit = { _, _, _ -> },
    viewModel: BinanceLiveViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val statusBarTopPadding = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val verificationState by viewModel.verificationState.collectAsStateWithLifecycle()
    val displayCurrency by viewModel.displayCurrency.collectAsStateWithLifecycle()
    val coinPickerState by viewModel.coinPickerState.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusyAction.collectAsStateWithLifecycle()

    val clipboardManager = LocalClipboardManager.current
    val ed25519Supported = remember { Ed25519BinanceSigner.isSupportedOnCurrentRuntime() }

    var step by remember { mutableIntStateOf(1) }
    // Inputs intentionally start empty (zero pre-filled credentials or capital amounts)
    var apiKey by remember { mutableStateOf("") }
    var apiSecret by remember { mutableStateOf("") }
    var signatureType by remember {
        mutableStateOf(
            if (ed25519Supported) BinanceSignatureType.ED25519 else BinanceSignatureType.HMAC_SHA256
        )
    }
    var generatedPublicKeyPem by remember { mutableStateOf("") }
    var publicKeyCopied by remember { mutableStateOf(false) }
    var selectedCoins by remember { mutableStateOf<List<MarketCoinTarget>>(emptyList()) }
    var maxCapitalText by remember { mutableStateOf("") }
    var selectedProfile by remember { mutableStateOf(SimBotRiskProfile.MODERATE) }
    var riskAckChecked by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(step) {
        if (step == 3) {
            viewModel.loadPopularCoins()
        }
    }

    val authTitle = stringResource(R.string.binance_auth_title)
    val authDesc = stringResource(R.string.binance_auth_desc)

    val commitSave = remember(apiKey, apiSecret, signatureType, selectedCoins, maxCapitalText, selectedProfile) {
        {
            val parsedCap = maxCapitalText.replace(',', '.').trim().toDoubleOrNull() ?: 0.0
            viewModel.saveVaultAndActivate(
                apiKey = apiKey,
                secretRaw = apiSecret,
                signatureType = signatureType,
                maxCapitalInDisplayCurrency = parsedCap,
                profile = selectedProfile,
                trackedCoins = selectedCoins,
                onSuccess = {
                    apiKey = ""
                    apiSecret = ""
                    generatedPublicKeyPem = ""
                    publicKeyCopied = false
                    viewModel.resetCoinSearch()
                    onConnected()
                },
                onError = { reason -> localError = reason }
            )
        }
    }

    val authLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            commitSave()
        }
    }

    // Apply FLAG_SECURE only in release/production builds so debug testing can capture screenshots
    val isDebugBuild = remember(context) {
        (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
    }
    DisposableEffect(context, isDebugBuild) {
        val activity = context.findActivity()
        if (!isDebugBuild) {
            activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        onDispose {
            if (!isDebugBuild) {
                activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = {
            apiKey = ""
            apiSecret = ""
            generatedPublicKeyPem = ""
            publicKeyCopied = false
            viewModel.resetCoinSearch()
            viewModel.resetVerificationState()
            onDismiss()
        },
        sheetState = sheetState,
        dragHandle = {
            SimBotStepDragHandle(
                currentStep = step,
                totalSteps = 4
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        windowInsets = WindowInsets(0, 0, 0, 0),
        modifier = Modifier
            .padding(top = statusBarTopPadding)
            .testTag("binance_vault_wizard_sheet")
    ) {
        BackHandler(enabled = step > 1) { step -= 1 }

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
                Icon(
                    painter = painterResource(id = R.drawable.ic_binance_24dp),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.inversePrimary,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = when (step) {
                        1 -> stringResource(R.string.binance_wizard_step_1_title)
                        2 -> stringResource(R.string.binance_wizard_step_2_title)
                        3 -> stringResource(R.string.binance_wizard_step_3_title)
                        else -> stringResource(R.string.binance_wizard_step_4_title)
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.inversePrimary.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = stringResource(R.string.binance_badge_spot_long),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.inversePrimary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)

            when (step) {
                1 -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                    Text(
                        text = stringResource(R.string.binance_wizard_step_1_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        WizardRuleRow(text = stringResource(R.string.binance_wizard_rule_read), isAllowed = true)
                        WizardRuleRow(text = stringResource(R.string.binance_wizard_rule_spot), isAllowed = true)
                        WizardRuleRow(text = stringResource(R.string.binance_wizard_rule_no_withdraw), isAllowed = false)
                        WizardRuleRow(text = stringResource(R.string.binance_wizard_rule_no_transfer), isAllowed = false)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    RippleButton(
                        text = stringResource(R.string.binance_wizard_next),
                        size = RippleButtonSize.FILL,
                        variant = RippleButtonVariant.PRIMARY,
                        modifier = Modifier.testTag("binance_wizard_step1_next"),
                        onClick = { step = 2 }
                    )
                    }
                }

                2 -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = stringResource(R.string.binance_wizard_sig_type),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SignatureOptionChip(
                                label = BinanceSignatureType.ED25519.displayLabel,
                                selected = signatureType == BinanceSignatureType.ED25519,
                                enabled = ed25519Supported,
                                testTag = "binance_sig_ed25519",
                                onClick = {
                                    if (signatureType != BinanceSignatureType.ED25519) {
                                        signatureType = BinanceSignatureType.ED25519
                                        apiSecret = ""
                                        publicKeyCopied = false
                                        localError = null
                                        viewModel.resetVerificationState()
                                    }
                                }
                            )
                            SignatureOptionChip(
                                label = BinanceSignatureType.HMAC_SHA256.displayLabel,
                                selected = signatureType == BinanceSignatureType.HMAC_SHA256,
                                enabled = true,
                                testTag = "binance_sig_hmac",
                                onClick = {
                                    if (signatureType != BinanceSignatureType.HMAC_SHA256) {
                                        signatureType = BinanceSignatureType.HMAC_SHA256
                                        if (generatedPublicKeyPem.isNotEmpty()) {
                                            apiSecret = ""
                                        }
                                        generatedPublicKeyPem = ""
                                        publicKeyCopied = false
                                        localError = null
                                        viewModel.resetVerificationState()
                                    }
                                }
                            )
                        }
                        if (!ed25519Supported) {
                            Text(
                                text = stringResource(R.string.binance_wizard_ed25519_unavailable),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else if (signatureType == BinanceSignatureType.ED25519) {
                            Text(
                                text = stringResource(R.string.binance_wizard_ed25519_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (signatureType == BinanceSignatureType.ED25519 && ed25519Supported) {
                        val genErrPrefix = stringResource(R.string.binance_wizard_ed25519_gen_error, "%s")
                        RippleButton(
                            text = if (generatedPublicKeyPem.isEmpty()) {
                                stringResource(R.string.binance_wizard_ed25519_generate)
                            } else {
                                stringResource(R.string.binance_wizard_ed25519_regenerate)
                            },
                            size = RippleButtonSize.FILL,
                            variant = RippleButtonVariant.SECONDARY,
                            modifier = Modifier.testTag("binance_ed25519_generate_btn"),
                            onClick = {
                                runCatching { Ed25519BinanceSigner.generateKeyPair() }
                                    .onSuccess { pair ->
                                        generatedPublicKeyPem = pair.publicKeyPem
                                        apiSecret = pair.privateKeyPkcs8Base64
                                        publicKeyCopied = false
                                        localError = null
                                        viewModel.resetVerificationState()
                                    }
                                    .onFailure { err ->
                                        localError = genErrPrefix.replace(
                                            "%s",
                                            err.message ?: err.javaClass.simpleName
                                        )
                                    }
                            }
                        )

                        if (generatedPublicKeyPem.isNotEmpty()) {
                            HorizontalDivider(
                                thickness = 1.dp,
                                color = MaterialTheme.colorScheme.outlineVariant
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = stringResource(R.string.binance_wizard_ed25519_pub_label),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                SelectionContainer {
                                    Text(
                                        text = generatedPublicKeyPem,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontFamily = FontFamily.Monospace
                                        ),
                                        color = MaterialTheme.colorScheme.surface,
                                        modifier = Modifier.testTag("binance_ed25519_pub_text")
                                    )
                                }
                                RippleButton(
                                    text = if (publicKeyCopied) {
                                        stringResource(R.string.binance_wizard_ed25519_copied)
                                    } else {
                                        stringResource(R.string.binance_wizard_ed25519_copy_pub)
                                    },
                                    size = RippleButtonSize.FILL,
                                    variant = RippleButtonVariant.PRIMARY,
                                    modifier = Modifier.testTag("binance_ed25519_copy_pub_btn"),
                                    onClick = {
                                        clipboardManager.setText(AnnotatedString(generatedPublicKeyPem))
                                        publicKeyCopied = true
                                    }
                                )
                                Text(
                                    text = stringResource(R.string.binance_wizard_ed25519_priv_saved),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.scrim
                                )
                            }
                            HorizontalDivider(
                                thickness = 1.dp,
                                color = MaterialTheme.colorScheme.outlineVariant
                            )
                        }
                    }

                    val qrUnavailableText = stringResource(R.string.binance_wizard_qr_unavailable)
                    OutlinedTextField(
                        value = apiKey,
                        onValueChange = {
                            apiKey = it
                            localError = null
                        },
                        label = { Text(stringResource(R.string.binance_wizard_api_key_label)) },
                        placeholder = { Text(stringResource(R.string.binance_wizard_api_key_hint)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(
                                onClick = {
                                    BinanceQrScanner.scan(
                                        context = context,
                                        onResult = { payload ->
                                            apiKey = payload.apiKey
                                            if (
                                                signatureType == BinanceSignatureType.HMAC_SHA256 &&
                                                !payload.secretKey.isNullOrBlank()
                                            ) {
                                                apiSecret = payload.secretKey
                                            }
                                            localError = null
                                            viewModel.resetVerificationState()
                                        },
                                        onError = {
                                            localError = qrUnavailableText
                                        }
                                    )
                                },
                                modifier = Modifier.testTag("binance_api_key_qr_btn")
                            ) {
                                Icon(
                                    painter = painterResource(id = R.drawable.ic_qr_code_scanner_24dp),
                                    contentDescription = stringResource(R.string.binance_wizard_scan_qr_cd),
                                    tint = MaterialTheme.colorScheme.inversePrimary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        },
                        colors = vaultTextFieldColors(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("binance_api_key_input")
                    )

                    OutlinedTextField(
                        value = apiSecret,
                        onValueChange = {
                            apiSecret = it
                            localError = null
                        },
                        label = { Text(stringResource(R.string.binance_wizard_api_secret_label)) },
                        placeholder = { Text(stringResource(R.string.binance_wizard_api_secret_hint)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        colors = vaultTextFieldColors(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("binance_api_secret_input")
                    )

                    localError?.let { err ->
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    when (val state = verificationState) {
                        BinanceVerificationUiState.Idle -> Unit
                        BinanceVerificationUiState.Checking -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(vertical = 6.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.inversePrimary
                                )
                                Text(
                                    text = stringResource(R.string.binance_wizard_verifying),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        is BinanceVerificationUiState.Completed -> {
                            VerificationChecklist(result = state.result)
                        }
                    }

                    val verifiedResult = (verificationState as? BinanceVerificationUiState.Completed)?.result
                    val isApproved = verifiedResult?.isApprovedForLiveSpot == true

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        RippleButton(
                            text = stringResource(R.string.binance_wizard_back),
                            size = RippleButtonSize.FILL,
                            variant = RippleButtonVariant.SECONDARY,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("binance_wizard_step2_back"),
                            onClick = { step = 1 }
                        )
                        RippleButton(
                            text = if (isApproved) {
                                stringResource(R.string.binance_wizard_next)
                            } else {
                                stringResource(R.string.binance_wizard_verify_cta)
                            },
                            size = RippleButtonSize.FILL,
                            variant = RippleButtonVariant.PRIMARY,
                            enabled = apiKey.isNotBlank() && apiSecret.isNotBlank() && verificationState !is BinanceVerificationUiState.Checking,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("binance_wizard_verify_btn"),
                            onClick = {
                                if (isApproved) {
                                    step = 3
                                } else {
                                    viewModel.verifyKey(apiKey, apiSecret, signatureType)
                                }
                            }
                        )
                    }
                    }
                }

                3 -> {
                    val continueLabel = if (selectedCoins.isNotEmpty()) {
                        stringResource(R.string.simbot_step_continue_count, selectedCoins.size)
                    } else {
                        stringResource(R.string.simbot_step_continue)
                    }
                    SimBotCoinPickerStepContent(
                        selectedCoins = selectedCoins,
                        maxSelection = SimBotProfileMatrix.maxMonitoredCoins,
                        query = coinPickerState.query,
                        results = coinPickerState.coins,
                        isLoading = coinPickerState.isLoading,
                        confirmButtonLabel = continueLabel,
                        confirmButtonTestTag = "binance_step3_continue_btn",
                        onQueryChange = viewModel::updateCoinSearchQuery,
                        onToggleCoin = { coin ->
                            selectedCoins = toggleCoinInList(
                                current = selectedCoins,
                                coin = coin,
                                maxSelection = SimBotProfileMatrix.maxMonitoredCoins
                            )
                        },
                        onConfirm = {
                            viewModel.resetCoinSearch()
                            step = 4
                        },
                        coinAvatar = coinAvatar
                    )
                }

                else -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                    val freeUsdt = (verificationState as? BinanceVerificationUiState.Completed)?.result?.freeUsdtBalance ?: 0.0
                    val selectedSpec = remember(selectedProfile) { SimBotProfileMatrix.specFor(selectedProfile) }
                    val monitoredSummary = remember(selectedCoins) {
                        selectedCoins.joinToString(", ") { it.symbol.ifBlank { it.coinId.uppercase(Locale.US) } }
                    }
                    if (monitoredSummary.isNotBlank()) {
                        Text(
                            text = stringResource(R.string.simbot_monitoring_label, monitoredSummary),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.binance_wizard_free_usdt),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = formatUsd(freeUsdt, displayCurrency),
                            style = MaterialTheme.typography.titleMedium.asMoneyStyle(),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.scrim
                        )
                    }

                    SelectionTileGroup(
                        items = listOf(
                            SelectionTileItem(
                                value = SimBotRiskProfile.CONSERVATIVE,
                                title = SimBotRiskProfile.CONSERVATIVE.displayLabel(),
                                subtitle = SimBotRiskProfile.CONSERVATIVE.subtitleLabel(),
                                accentColor = MaterialTheme.colorScheme.scrim,
                                testTag = "binance_profile_conservative"
                            ),
                            SelectionTileItem(
                                value = SimBotRiskProfile.MODERATE,
                                title = SimBotRiskProfile.MODERATE.displayLabel(),
                                subtitle = SimBotRiskProfile.MODERATE.subtitleLabel(),
                                accentColor = MaterialTheme.colorScheme.inversePrimary,
                                testTag = "binance_profile_moderate"
                            ),
                            SelectionTileItem(
                                value = SimBotRiskProfile.ADVANCED,
                                title = SimBotRiskProfile.ADVANCED.displayLabel(),
                                subtitle = SimBotRiskProfile.ADVANCED.subtitleLabel(),
                                accentColor = MaterialTheme.colorScheme.error,
                                testTag = "binance_profile_advanced"
                            )
                        ),
                        selectedValue = selectedProfile,
                        onSelect = { selectedProfile = it },
                        columns = 1,
                        verticalSpacing = 8.dp
                    )

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.simbot_profile_rules_title),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = stringResource(
                                R.string.simbot_profile_rules_summary,
                                String.format(Locale.US, "%.1f%%", selectedSpec.riskPerTradePct * 100.0),
                                String.format(Locale.US, "1:%.1f", selectedSpec.minRiskReward),
                                (selectedSpec.tp1Fraction * 100).toInt(),
                                (selectedSpec.tp2Fraction * 100).toInt(),
                                selectedSpec.maxConcurrentPositions
                            ),
                            style = MaterialTheme.typography.bodySmall.asMoneyStyle(),
                            color = MaterialTheme.colorScheme.surface
                        )
                    }

                    OutlinedTextField(
                        value = maxCapitalText,
                        onValueChange = {
                            maxCapitalText = it
                            localError = null
                        },
                        label = {
                            Text(stringResource(R.string.binance_wizard_cap_label, displayCurrency.code))
                        },
                        placeholder = { Text(stringResource(R.string.binance_wizard_cap_hint)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        colors = vaultTextFieldColors(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("binance_max_capital_input")
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { riskAckChecked = !riskAckChecked }
                            .padding(vertical = 4.dp)
                            .testTag("binance_risk_ack_row"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Checkbox(
                            checked = riskAckChecked,
                            onCheckedChange = { riskAckChecked = it },
                            colors = CheckboxDefaults.colors(
                                checkedColor = MaterialTheme.colorScheme.scrim,
                                uncheckedColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        )
                        Text(
                            text = stringResource(R.string.binance_wizard_risk_ack),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    localError?.let { err ->
                        Text(
                            text = stringResource(R.string.binance_wizard_err_generic, err),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    val parsedCap = maxCapitalText.replace(',', '.').trim().toDoubleOrNull() ?: 0.0
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        RippleButton(
                            text = stringResource(R.string.binance_wizard_back),
                            size = RippleButtonSize.FILL,
                            variant = RippleButtonVariant.SECONDARY,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("binance_wizard_step4_back"),
                            onClick = { step = 3 }
                        )
                        RippleButton(
                            text = stringResource(R.string.binance_wizard_activate_cta),
                            size = RippleButtonSize.FILL,
                            variant = RippleButtonVariant.PRIMARY,
                            enabled = riskAckChecked && parsedCap > 0.0 && selectedCoins.isNotEmpty() && !isBusy,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("binance_wizard_activate_btn"),
                            onClick = {
                                val intent = DeviceAuthHelper.createConfirmCredentialIntent(
                                    context = context,
                                    title = authTitle,
                                    description = authDesc
                                )
                                if (intent != null) {
                                    authLauncher.launch(intent)
                                } else {
                                    commitSave()
                                }
                            }
                        )
                    }
                    }
                }
            }
        }
    }
}

@Composable
private fun WizardRuleRow(text: String, isAllowed: Boolean) {
    val dotColor = if (isAllowed) MaterialTheme.colorScheme.scrim else MaterialTheme.colorScheme.error
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.surface
        )
    }
}

@Composable
private fun SignatureOptionChip(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.inversePrimary.copy(alpha = 0.16f)
        } else {
            MaterialTheme.colorScheme.tertiary
        },
        border = BorderStroke(
            1.dp,
            if (selected) MaterialTheme.colorScheme.inversePrimary else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(testTag)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = when {
                    !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                    selected -> MaterialTheme.colorScheme.inversePrimary
                    else -> MaterialTheme.colorScheme.surface
                }
            )
        }
    }
}

@Composable
private fun VerificationChecklist(result: BinanceKeyVerificationResult) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        CheckLine(stringResource(R.string.binance_wizard_check_clock), result.clockSynced)
        CheckLine(stringResource(R.string.binance_wizard_check_spot), result.spotTradingEnabled)
        CheckLine(stringResource(R.string.binance_wizard_check_no_withdraw), result.withdrawalsDisabled)
        CheckLine(
            stringResource(R.string.binance_wizard_check_no_margin),
            result.internalTransferDisabled && result.marginDisabled
        )
        result.rejectionReason?.let { reason ->
            val msg = when (reason) {
                "WITHDRAWALS_ENABLED" -> stringResource(R.string.binance_wizard_err_withdraw)
                "INTERNAL_TRANSFER_ENABLED" -> stringResource(R.string.binance_wizard_err_transfer)
                "MARGIN_ENABLED" -> stringResource(R.string.binance_wizard_err_margin)
                "SPOT_TRADING_DISABLED" -> stringResource(R.string.binance_wizard_err_spot)
                "INVALID_KEY_OR_SIGNATURE" -> stringResource(R.string.binance_wizard_err_invalid)
                else -> stringResource(R.string.binance_wizard_err_generic, reason)
            }
            Text(
                text = msg,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
    }
}

@Composable
private fun CheckLine(label: String, ok: Boolean) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(if (ok) MaterialTheme.colorScheme.scrim else MaterialTheme.colorScheme.error)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = if (ok) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun vaultTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = MaterialTheme.colorScheme.inversePrimary,
    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
    focusedLabelColor = MaterialTheme.colorScheme.inversePrimary,
    unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
    focusedTextColor = MaterialTheme.colorScheme.surface,
    unfocusedTextColor = MaterialTheme.colorScheme.surface
)

private fun Context.findActivity(): Activity? {
    var current = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}
