package br.com.terras.app.simbot.presentation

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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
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
import br.com.terras.app.simbot.domain.SimBotAccount
import br.com.terras.app.simbot.domain.SimBotAccountStatus
import br.com.terras.app.simbot.domain.SimBotPauseReason
import br.com.terras.app.simbot.domain.SimBotProfileMatrix
import br.com.terras.app.simbot.domain.SimBotRiskProfile
import java.util.Locale

/**
 * Minimal activation sheet with strictly two user choices:
 * 1) Initial equity (free input with hint only, no pre-filled default).
 * 2) Risk profile (Conservative / Moderate / Advanced).
 *
 * Screen keep-on and background auto-pause are managed automatically with zero extra toggles.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SimBotActivationSheet(
    coinSymbol: String,
    realCoinBalanceUsd: Double?,
    account: SimBotAccount?,
    onStartOrResume: (initialEquityUsd: Double, profile: SimBotRiskProfile) -> Unit,
    onPause: () -> Unit,
    onOpenReport: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isCurrentlyActive = account?.status == SimBotAccountStatus.ACTIVE

    var equityInput by remember(coinSymbol) {
        mutableStateOf("")
    }
    var selectedProfile by remember(account?.profile) {
        mutableStateOf(account?.profile ?: SimBotRiskProfile.MODERATE)
    }

    val parsedEquity = remember(equityInput) { parseEquityInput(equityInput) }
    val showEquityError = equityInput.isNotBlank() && parsedEquity == null
    val selectedSpec = remember(selectedProfile) { SimBotProfileMatrix.specFor(selectedProfile) }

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
        containerColor = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        windowInsets = WindowInsets(0, 0, 0, 0),
        modifier = Modifier
            .padding(top = statusBarTopPadding)
            .testTag("simbot_activation_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .align(Alignment.CenterHorizontally)
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = AppBottomSpacing.BottomActionPadding),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .background(
                                color = MaterialTheme.colorScheme.inversePrimary.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(12.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_sim_bot_24dp),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.inversePrimary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.simbot_sheet_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.surface
                            )
                            SimBadgePill(text = stringResource(R.string.simbot_badge_simulated))
                        }
                        val statusText = when {
                            isCurrentlyActive -> stringResource(R.string.simbot_status_active_live)
                            account?.pauseReason == SimBotPauseReason.APP_CLOSED ->
                                stringResource(R.string.simbot_status_paused_app_closed)
                            else -> stringResource(R.string.simbot_status_paused)
                        }
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isCurrentlyActive) {
                                MaterialTheme.colorScheme.scrim
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }
            }

            Text(
                text = stringResource(R.string.simbot_sheet_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Choice 1: Initial equity
            RippleTextField(
                value = equityInput,
                onValueChange = { equityInput = it },
                label = stringResource(R.string.simbot_field_initial_equity),
                placeholder = stringResource(R.string.simbot_field_initial_equity_hint),
                prefix = {
                    Text(
                        text = "$",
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

            // Choice 2: Risk profile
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

            // Actions
            if (isCurrentlyActive) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    RippleButton(
                        text = stringResource(R.string.simbot_action_pause),
                        size = RippleButtonSize.FILL,
                        variant = RippleButtonVariant.SECONDARY,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("simbot_pause_button"),
                        onClick = {
                            onPause()
                            onDismiss()
                        }
                    )
                    RippleButton(
                        text = stringResource(R.string.simbot_action_report),
                        size = RippleButtonSize.FILL,
                        variant = RippleButtonVariant.PRIMARY,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("simbot_open_report_button"),
                        onClick = {
                            onDismiss()
                            onOpenReport()
                        }
                    )
                }
            } else {
                RippleButton(
                    text = if (account != null && (account.realizedPnlUsd != 0.0 || account.reservedMarginUsd > 0.0)) {
                        stringResource(R.string.simbot_action_resume)
                    } else {
                        stringResource(R.string.simbot_action_start)
                    },
                    size = RippleButtonSize.FILL,
                    variant = RippleButtonVariant.PRIMARY,
                    enabled = parsedEquity != null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("simbot_start_button"),
                    onClick = {
                        val validEquity = parsedEquity ?: return@RippleButton
                        onStartOrResume(validEquity, selectedProfile)
                        onDismiss()
                    }
                )
                if (account != null) {
                    Spacer(modifier = Modifier.height(0.dp))
                    RippleButton(
                        text = stringResource(R.string.simbot_action_view_report),
                        size = RippleButtonSize.FILL,
                        variant = RippleButtonVariant.SECONDARY,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("simbot_open_report_button"),
                        onClick = {
                            onDismiss()
                            onOpenReport()
                        }
                    )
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
