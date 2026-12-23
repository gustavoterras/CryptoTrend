package br.com.terras.app.simbot.presentation

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.unit.dp
import br.com.terras.app.cryptotrend.core.dsm.R
import br.com.terras.app.dsm.ui.component.RippleButton
import br.com.terras.app.dsm.ui.component.RippleButtonSize
import br.com.terras.app.dsm.ui.component.RippleButtonVariant
import br.com.terras.app.dsm.ui.theme.AppBottomSpacing
import br.com.terras.app.simbot.binance.vault.BinanceVaultState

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
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val statusBarTopPadding = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    var capInput by remember { mutableStateOf("") }
    var showEmergencyConfirm by remember { mutableStateOf(false) }
    var showRevokeConfirm by remember { mutableStateOf(false) }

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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_binance_24dp),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.inversePrimary,
                    modifier = Modifier.size(22.dp)
                )
                Column {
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
            }

            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)

            RippleButton(
                text = stringResource(R.string.binance_reconcile_now),
                size = RippleButtonSize.FILL,
                variant = RippleButtonVariant.SECONDARY,
                enabled = !isBusy,
                modifier = Modifier.testTag("binance_reconcile_btn"),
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
                enabled = !isBusy,
                modifier = Modifier.testTag("binance_toggle_live_btn"),
                onClick = onToggleActive
            )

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
                OutlinedTextField(
                    value = capInput,
                    onValueChange = { capInput = it },
                    placeholder = { Text(stringResource(R.string.binance_edit_cap_hint)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.inversePrimary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                        focusedTextColor = MaterialTheme.colorScheme.surface,
                        unfocusedTextColor = MaterialTheme.colorScheme.surface
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("binance_edit_cap_input")
                )
                val parsed = capInput.replace(',', '.').trim().toDoubleOrNull() ?: 0.0
                RippleButton(
                    text = stringResource(R.string.binance_save_cap),
                    size = RippleButtonSize.MEDIUM,
                    variant = RippleButtonVariant.SECONDARY,
                    enabled = parsed > 0.0 && !isBusy,
                    modifier = Modifier.testTag("binance_save_cap_btn"),
                    onClick = {
                        onUpdateMaxCapital(parsed)
                        capInput = ""
                    }
                )
            }

            Spacer(modifier = Modifier.height(4.dp))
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

            Button(
                onClick = { showEmergencyConfirm = true },
                enabled = !isBusy,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.surface
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("binance_emergency_close_btn")
            ) {
                Text(
                    text = stringResource(R.string.binance_emergency_close_all),
                    fontWeight = FontWeight.Bold
                )
            }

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

    if (showEmergencyConfirm) {
        AlertDialog(
            onDismissRequest = { showEmergencyConfirm = false },
            containerColor = MaterialTheme.colorScheme.primary,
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
                    Text(stringResource(R.string.binance_cancel))
                }
            }
        )
    }

    if (showRevokeConfirm) {
        AlertDialog(
            onDismissRequest = { showRevokeConfirm = false },
            containerColor = MaterialTheme.colorScheme.primary,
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
                    Text(stringResource(R.string.binance_cancel))
                }
            }
        )
    }
}
