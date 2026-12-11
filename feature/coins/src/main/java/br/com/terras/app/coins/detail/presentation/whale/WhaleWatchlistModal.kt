package br.com.terras.app.coins.detail.presentation.whale

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import br.com.terras.app.common.onchain.BlockchainNetwork
import br.com.terras.app.common.onchain.WalletNetworkFamily
import br.com.terras.app.common.onchain.WalletSecurityBlockReason
import br.com.terras.app.common.onchain.WalletValidationResult
import br.com.terras.app.cryptotrend.core.dsm.R
import br.com.terras.app.dsm.ui.component.TrendColor
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WhaleAddWalletModal(
    state: WhaleAnalysisUiState,
    onAddressChange: (String) -> Unit,
    onLabelChange: (String) -> Unit,
    onNetworkSelected: (BlockchainNetwork) -> Unit,
    onScopeChanged: (Boolean) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val clipboardManager = LocalClipboardManager.current
    val context = LocalContext.current
    val qrUnavailableText = stringResource(R.string.watchonly_qr_unavailable)
    val clipboardEmptyText = stringResource(R.string.watchonly_clipboard_empty)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.background,
        modifier = Modifier.testTag("whale_add_wallet_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.whale_add_modal_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.surface
                )
                Text(
                    text = stringResource(R.string.whale_add_modal_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            OutlinedTextField(
                value = state.addWalletAddressInput,
                onValueChange = onAddressChange,
                label = { Text(stringResource(R.string.whale_add_modal_address_label)) },
                placeholder = { Text(stringResource(R.string.watchonly_address_placeholder)) },
                singleLine = true,
                isError = state.addWalletValidation is WalletValidationResult.SecurityBlocked ||
                    state.addWalletValidation is WalletValidationResult.InvalidFormat,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("whale_wallet_address_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        val pasted = clipboardManager.getText()?.text?.trim().orEmpty()
                        if (pasted.isNotEmpty()) {
                            onAddressChange(pasted)
                        } else {
                            Toast.makeText(context, clipboardEmptyText, Toast.LENGTH_SHORT).show()
                        }
                    },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("whale_wallet_paste_button")
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_content_copy_24dp),
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.whale_add_modal_paste),
                        style = MaterialTheme.typography.labelMedium
                    )
                }

                OutlinedButton(
                    onClick = {
                        scanWhaleQrAddress(
                            context = context,
                            onResult = onAddressChange,
                            onError = {
                                Toast.makeText(context, qrUnavailableText, Toast.LENGTH_SHORT).show()
                            }
                        )
                    },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("whale_wallet_qr_button")
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_qr_code_scanner_24dp),
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.whale_add_modal_scan_qr),
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }

            WhaleAddressValidationFeedback(validation = state.addWalletValidation)

            val validResult = state.addWalletValidation as? WalletValidationResult.Valid
            if (validResult?.networkFamily == WalletNetworkFamily.EVM) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(R.string.whale_add_modal_network_label),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.surface
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        BlockchainNetwork.entries
                            .filter { it.family == WalletNetworkFamily.EVM }
                            .forEach { network ->
                                val selected = state.addWalletSelectedNetwork == network
                                WhaleChoicePill(
                                    label = network.displayName,
                                    selected = selected,
                                    onClick = { onNetworkSelected(network) },
                                    testTag = "whale_network_chip_${network.name.lowercase()}"
                                )
                            }
                    }
                }
            }

            OutlinedTextField(
                value = state.addWalletLabelInput,
                onValueChange = onLabelChange,
                label = { Text(stringResource(R.string.whale_add_modal_label_field)) },
                placeholder = { Text(stringResource(R.string.whale_add_modal_label_placeholder)) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("whale_wallet_label_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                WhaleChoicePill(
                    label = stringResource(R.string.whale_add_modal_scope_coin, state.coinSymbol),
                    selected = state.addWalletCoinScoped,
                    onClick = { onScopeChanged(true) },
                    testTag = "whale_scope_coin_chip",
                    modifier = Modifier.weight(1f)
                )
                WhaleChoicePill(
                    label = stringResource(R.string.whale_add_modal_scope_all),
                    selected = !state.addWalletCoinScoped,
                    onClick = { onScopeChanged(false) },
                    testTag = "whale_scope_all_chip",
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(2.dp))

            Button(
                onClick = onSave,
                enabled = validResult != null && !state.isSavingWallet,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.scrim
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .testTag("whale_save_wallet_button")
            ) {
                if (state.isSavingWallet) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                } else {
                    Text(
                        text = stringResource(R.string.whale_add_modal_save),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun WhaleAddressValidationFeedback(
    validation: WalletValidationResult
) {
    when (validation) {
        WalletValidationResult.Empty -> Unit
        is WalletValidationResult.SecurityBlocked -> {
            val textRes = when (validation.reason) {
                WalletSecurityBlockReason.SEED_PHRASE -> R.string.whale_add_modal_blocked_seed
                WalletSecurityBlockReason.PRIVATE_KEY -> R.string.whale_add_modal_blocked_key
            }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.error.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("whale_wallet_security_blocked")
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(textRes),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
        WalletValidationResult.InvalidFormat -> {
            Text(
                text = stringResource(R.string.whale_add_modal_invalid_format),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error
            )
        }
        is WalletValidationResult.Valid -> {
            val familyLabel = when (validation.networkFamily) {
                WalletNetworkFamily.EVM -> "EVM"
                WalletNetworkFamily.BITCOIN -> "Bitcoin"
                WalletNetworkFamily.SOLANA -> "Solana"
            }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = TrendColor.UP.textColor.copy(alpha = 0.12f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = TrendColor.UP.textColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "$familyLabel • ${validation.maskedAddress}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = TrendColor.UP.textColor
                    )
                }
            }
        }
    }
}

@Composable
private fun WhaleChoicePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.scrim.copy(alpha = 0.18f)
        } else {
            MaterialTheme.colorScheme.surface.copy(alpha = 0.06f)
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) MaterialTheme.colorScheme.scrim else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(role = Role.RadioButton, onClick = onClick)
            .testTag(testTag)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) MaterialTheme.colorScheme.scrim else MaterialTheme.colorScheme.surface,
                maxLines = 1
            )
        }
    }
}

/**
 * Zero-permission QR Code scanner powered by Google Play Services Code Scanner.
 * Does NOT require android.permission.CAMERA in AndroidManifest.xml.
 */
private fun scanWhaleQrAddress(
    context: Context,
    onResult: (String) -> Unit,
    onError: (String?) -> Unit
) {
    try {
        val options = GmsBarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
            .enableAutoZoom()
            .build()
        GmsBarcodeScanning.getClient(context, options)
            .startScan()
            .addOnSuccessListener { barcode ->
                val rawValue = barcode.rawValue?.trim().orEmpty()
                if (rawValue.isNotEmpty()) {
                    onResult(rawValue)
                }
            }
            .addOnFailureListener { error ->
                onError(error.localizedMessage)
            }
    } catch (t: Throwable) {
        onError(t.localizedMessage)
    }
}
