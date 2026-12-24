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
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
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
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import br.com.terras.app.dsm.ui.component.SelectionTileGroup
import br.com.terras.app.dsm.ui.component.SelectionTileItem
import br.com.terras.app.dsm.ui.theme.AppBottomSpacing
import br.com.terras.app.dsm.ui.theme.asMoneyStyle
import br.com.terras.app.market.model.MarketCoinTarget
import br.com.terras.app.simbot.domain.SimBotAccount
import br.com.terras.app.simbot.domain.SimBotAccountStatus
import br.com.terras.app.simbot.domain.SimBotPauseReason
import br.com.terras.app.simbot.domain.SimBotProfileMatrix
import br.com.terras.app.simbot.domain.SimBotRiskProfile
import java.util.Locale

/**
 * Step-by-step activation sheet for the simulation bot mirroring the new-transaction flow:
 * - When launched from Portfolio ([requireCoinSelection] = true):
 *   Step 1: Choose one or more cryptocurrencies to monitor.
 *   Step 2: Configure initial equity (free input, no pre-filled default) and risk profile.
 * - When launched from a Coin Detail screen ([requireCoinSelection] = false):
 *   Opens directly on equity & risk profile for that coin.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SimBotActivationSheet(
    coinSymbol: String,
    realCoinBalanceUsd: Double?,
    account: SimBotAccount?,
    onStartOrResume: (initialEquityUsd: Double, profile: SimBotRiskProfile) -> Unit,
    onPause: () -> Unit,
    onOpenReport: () -> Unit = {},
    onDismiss: () -> Unit,
    requireCoinSelection: Boolean = false,
    selectedCoins: List<MarketCoinTarget> = emptyList(),
    coinPickerQuery: String = "",
    coinPickerResults: List<MarketCoinTarget> = emptyList(),
    isCoinPickerLoading: Boolean = false,
    onCoinPickerQueryChange: (String) -> Unit = {},
    onToggleCoin: (MarketCoinTarget) -> Unit = {},
    coinAvatar: @Composable (imageUrl: String, symbol: String, sizeDp: Int) -> Unit = { _, _, _ -> },
    displayCurrency: SimDisplayCurrency = SimDisplayCurrency.USD,
    quoteOptions: List<String> = emptyList(),
    selectedQuote: String? = null,
    onQuoteSelect: ((String) -> Unit)? = null
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isCurrentlyActive = account?.status == SimBotAccountStatus.ACTIVE

    var currentStep by remember(requireCoinSelection) {
        mutableStateOf(
            if (requireCoinSelection) SimBotActivationStep.SELECT_COINS
            else SimBotActivationStep.CONFIGURE_BOT
        )
    }

    var equityInput by remember {
        mutableStateOf("")
    }
    var selectedProfile by remember(account?.profile) {
        mutableStateOf(account?.profile ?: SimBotRiskProfile.MODERATE)
    }

    val parsedEquity = remember(equityInput) { parseEquityInput(equityInput) }
    val parsedEquityUsd = remember(parsedEquity, displayCurrency) {
        parsedEquity?.let { displayCurrency.convertToUsd(it) }
    }
    val showEquityError = equityInput.isNotBlank() && parsedEquity == null
    val existingEquity = account?.initialEquityUsd?.takeIf { it.isFinite() && it > 0.0 }
    val effectiveEquity = if (equityInput.isBlank()) existingEquity else parsedEquityUsd
    val hasValidCoins = !requireCoinSelection || selectedCoins.any { it.coinId.isNotBlank() }
    val selectedSpec = remember(selectedProfile) { SimBotProfileMatrix.specFor(selectedProfile) }
    val maxMonitoredCoins = SimBotProfileMatrix.maxMonitoredCoins
    val showPositionsHint = requireCoinSelection && selectedCoins.size > selectedSpec.maxConcurrentPositions

    val selectedSymbolsSummary = remember(selectedCoins, coinSymbol) {
        if (selectedCoins.isNotEmpty()) {
            selectedCoins.joinToString(", ") { coin ->
                coin.symbol.ifBlank { coin.coinId.uppercase(Locale.US) }
            }
        } else {
            coinSymbol.trim().uppercase(Locale.US)
        }
    }

    val profileItems = listOf(
        SelectionTileItem(
            value = SimBotRiskProfile.CONSERVATIVE,
            title = SimBotRiskProfile.CONSERVATIVE.displayLabel(),
            subtitle = SimBotRiskProfile.CONSERVATIVE.subtitleLabel(),
            accentColor = MaterialTheme.colorScheme.scrim,
            testTag = "simbot_profile_conservative"
        ),
        SelectionTileItem(
            value = SimBotRiskProfile.MODERATE,
            title = SimBotRiskProfile.MODERATE.displayLabel(),
            subtitle = SimBotRiskProfile.MODERATE.subtitleLabel(),
            accentColor = MaterialTheme.colorScheme.inversePrimary,
            testTag = "simbot_profile_moderate"
        ),
        SelectionTileItem(
            value = SimBotRiskProfile.ADVANCED,
            title = SimBotRiskProfile.ADVANCED.displayLabel(),
            subtitle = SimBotRiskProfile.ADVANCED.subtitleLabel(),
            accentColor = MaterialTheme.colorScheme.error,
            testTag = "simbot_profile_advanced"
        )
    )

    val statusBarTopPadding = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        dragHandle = {
            if (requireCoinSelection) {
                SimBotStepDragHandle(
                    currentStep = currentStep.stepNumber,
                    totalSteps = SimBotActivationStep.TOTAL_STEPS
                )
            } else {
                BottomSheetDefaults.DragHandle()
            }
        },
        containerColor = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        windowInsets = WindowInsets(0, 0, 0, 0),
        modifier = Modifier
            .padding(top = statusBarTopPadding)
            .testTag("simbot_activation_sheet")
    ) {
        BackHandler(
            enabled = requireCoinSelection && currentStep == SimBotActivationStep.CONFIGURE_BOT
        ) {
            currentStep = SimBotActivationStep.SELECT_COINS
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .align(Alignment.CenterHorizontally)
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = AppBottomSpacing.BottomActionPadding)
        ) {
            // Step Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                when (currentStep) {
                    SimBotActivationStep.SELECT_COINS -> {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.simbot_step_choose_coins_title),
                                style = MaterialTheme.typography.titleLarge,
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

                    SimBotActivationStep.CONFIGURE_BOT -> {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (requireCoinSelection) {
                                IconButton(
                                    onClick = { currentStep = SimBotActivationStep.SELECT_COINS },
                                    modifier = Modifier.testTag("simbot_step_back_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = stringResource(R.string.simbot_step_back_cd),
                                        tint = MaterialTheme.colorScheme.surface
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .background(
                                        color = MaterialTheme.colorScheme.inversePrimary.copy(alpha = 0.16f),
                                        shape = RoundedCornerShape(10.dp)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    painter = painterResource(id = R.drawable.ic_sim_bot_24dp),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.inversePrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = if (requireCoinSelection) {
                                            stringResource(R.string.simbot_step_configure_title)
                                        } else {
                                            stringResource(R.string.simbot_sheet_title)
                                        },
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.surface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    SimBadgePill(text = stringResource(R.string.simbot_badge_simulated))
                                }
                                val subtitle = when {
                                    selectedSymbolsSummary.isNotBlank() ->
                                        stringResource(R.string.simbot_monitoring_label, selectedSymbolsSummary)
                                    isCurrentlyActive -> stringResource(R.string.simbot_status_active_live)
                                    account?.pauseReason == SimBotPauseReason.APP_CLOSED ->
                                        stringResource(R.string.simbot_status_paused_app_closed)
                                    else -> stringResource(R.string.simbot_status_paused)
                                }
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isCurrentlyActive && selectedSymbolsSummary.isBlank()) {
                                        MaterialTheme.colorScheme.scrim
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            if (currentStep == SimBotActivationStep.CONFIGURE_BOT) {
                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(
                    thickness = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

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
                label = "SimBotActivationStepContent"
            ) { step ->
                when (step) {
                    SimBotActivationStep.SELECT_COINS -> {
                        val continueLabel = if (selectedCoins.isNotEmpty()) {
                            stringResource(R.string.simbot_step_continue_count, selectedCoins.size)
                        } else {
                            stringResource(R.string.simbot_step_continue)
                        }
                        SimBotCoinPickerStepContent(
                            selectedCoins = selectedCoins,
                            maxSelection = maxMonitoredCoins,
                            query = coinPickerQuery,
                            results = coinPickerResults,
                            isLoading = isCoinPickerLoading,
                            confirmButtonLabel = continueLabel,
                            confirmButtonTestTag = "simbot_step_continue_button",
                            onQueryChange = onCoinPickerQueryChange,
                            onToggleCoin = onToggleCoin,
                            onConfirm = { currentStep = SimBotActivationStep.CONFIGURE_BOT },
                            coinAvatar = coinAvatar,
                            quoteOptions = quoteOptions,
                            selectedQuote = selectedQuote,
                            onQuoteSelect = onQuoteSelect
                        )
                    }

                    SimBotActivationStep.CONFIGURE_BOT -> {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f, fill = false)
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.simbot_sheet_subtitle),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )

                                // Initial equity
                                RippleTextField(
                                    value = equityInput,
                                    onValueChange = { equityInput = it },
                                    label = stringResource(R.string.simbot_field_initial_equity_currency, displayCurrency.code),
                                    placeholder = existingEquity?.let { formatEquityForInput(it, displayCurrency) }
                                        ?: stringResource(R.string.simbot_field_initial_equity_hint),
                                    prefix = {
                                        Text(
                                            text = displayCurrency.symbol,
                                            style = MaterialTheme.typography.bodyLarge.asMoneyStyle(),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    },
                                    isError = showEquityError,
                                    errorMessage = if (showEquityError) {
                                        stringResource(R.string.simbot_field_initial_equity_error)
                                    } else {
                                        null
                                    },
                                    textStyle = MaterialTheme.typography.bodyLarge.asMoneyStyle(),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("simbot_initial_equity_input")
                                )

                                // Risk profile
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = stringResource(R.string.simbot_profile_section_title),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.surface
                                    )
                                    SelectionTileGroup(
                                        items = profileItems,
                                        selectedValue = selectedProfile,
                                        onSelect = { selectedProfile = it },
                                        columns = 1,
                                        verticalSpacing = 8.dp
                                    )
                                    if (showPositionsHint) {
                                        Text(
                                            text = stringResource(
                                                R.string.simbot_coin_monitoring_vs_positions_hint,
                                                selectedCoins.size,
                                                selectedSpec.maxConcurrentPositions
                                            ),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier
                                                .padding(top = 4.dp)
                                                .testTag("simbot_profile_coin_limit_hint")
                                        )
                                    }
                                }

                                // Read-only auto-managed rules summary (flat, no card)
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp),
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
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            // Pinned action button
                            if (isCurrentlyActive) {
                                RippleButton(
                                    text = stringResource(R.string.simbot_action_pause),
                                    size = RippleButtonSize.FILL,
                                    variant = RippleButtonVariant.PRIMARY,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("simbot_pause_button"),
                                    onClick = {
                                        onPause()
                                        onDismiss()
                                    }
                                )
                            } else {
                                RippleButton(
                                    text = if (account != null && (account.realizedPnlUsd != 0.0 || account.reservedMarginUsd > 0.0)) {
                                        stringResource(R.string.simbot_action_resume)
                                    } else {
                                        stringResource(R.string.simbot_action_start)
                                    },
                                    size = RippleButtonSize.FILL,
                                    variant = RippleButtonVariant.PRIMARY,
                                    enabled = effectiveEquity != null && hasValidCoins,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("simbot_start_button"),
                                    onClick = {
                                        val validEquity = effectiveEquity ?: return@RippleButton
                                        if (!hasValidCoins) return@RippleButton
                                        onStartOrResume(validEquity, selectedProfile)
                                        onDismiss()
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun SimBadgePill(
    text: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.inversePrimary.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.inversePrimary.copy(alpha = 0.5f))
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.inversePrimary,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}
