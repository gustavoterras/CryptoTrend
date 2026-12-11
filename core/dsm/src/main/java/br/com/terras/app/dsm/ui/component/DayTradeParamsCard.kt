package br.com.terras.app.dsm.ui.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import br.com.terras.app.cryptotrend.core.dsm.R
import br.com.terras.app.dsm.ui.theme.asMoneyStyle

@Immutable
data class DayTradeSetupUiState(
    val isVisible: Boolean = false,
    val capitalInput: String = "",
    val isPercentRiskMode: Boolean = true,
    val riskInput: String = "",
    val isLongDirection: Boolean = true,
    val currencyCode: String = "BRL",
    val estimatedLossText: String? = null,
    val validationError: String? = null,
    val canSubmit: Boolean = false
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DayTradeParamsCard(
    state: DayTradeSetupUiState,
    isSubmitting: Boolean,
    onCapitalChange: (String) -> Unit,
    onRiskChange: (String) -> Unit,
    onSelectRiskMode: (isPercent: Boolean) -> Unit,
    onSelectDirection: (isLong: Boolean) -> Unit,
    onSubmit: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val singleColor = MaterialTheme.colorScheme.surface
    val accentContainer = MaterialTheme.colorScheme.secondaryContainer
    val onAccentContainer = MaterialTheme.colorScheme.onSecondaryContainer
    val errorColor = MaterialTheme.colorScheme.error
    val keyboardController = LocalSoftwareKeyboardController.current

    AnimatedVisibility(
        visible = state.isVisible,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically()
    ) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp)
                .testTag("day_trade_params_card"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            androidx.compose.material3.HorizontalDivider(
                thickness = 1.dp,
                color = singleColor.copy(alpha = 0.12f)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                    Surface(
                        shape = CircleShape,
                        color = accentContainer.copy(alpha = 0.4f),
                        modifier = Modifier.size(32.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_ai_sparkle_24dp),
                                contentDescription = null,
                                tint = onAccentContainer,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    Text(
                        text = stringResource(R.string.ai_daytrade_setup_title),
                        style = AiSheetTextStyles.normalBold,
                        color = singleColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    IconButton(
                        onClick = {
                            keyboardController?.hide()
                            onDismiss()
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("day_trade_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.ai_daytrade_close_cd),
                            tint = singleColor.copy(alpha = 0.72f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.ai_daytrade_setup_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = singleColor.copy(alpha = 0.76f)
                )

                // Direction selector
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(R.string.ai_daytrade_direction_label),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = singleColor.copy(alpha = 0.84f)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DayTradeOptionChip(
                            label = stringResource(R.string.ai_daytrade_direction_long),
                            selected = state.isLongDirection,
                            enabled = !isSubmitting,
                            onClick = { onSelectDirection(true) },
                            testTag = "day_trade_direction_long",
                            modifier = Modifier.weight(1f)
                        )
                        DayTradeOptionChip(
                            label = stringResource(R.string.ai_daytrade_direction_short),
                            selected = !state.isLongDirection,
                            enabled = !isSubmitting,
                            onClick = { onSelectDirection(false) },
                            testTag = "day_trade_direction_short",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Capital / budget input
                OutlinedTextField(
                    value = state.capitalInput,
                    onValueChange = { raw ->
                        onCapitalChange(sanitizeDecimalInput(raw))
                    },
                    enabled = !isSubmitting,
                    singleLine = true,
                    label = {
                        Text(
                            text = stringResource(R.string.ai_daytrade_capital_label, state.currencyCode),
                            style = MaterialTheme.typography.labelMedium
                        )
                    },
                    placeholder = {
                        Text(
                            text = stringResource(R.string.ai_daytrade_capital_placeholder),
                            style = AiSheetTextStyles.normal.asMoneyStyle(),
                            color = singleColor.copy(alpha = 0.42f)
                        )
                    },
                    textStyle = AiSheetTextStyles.normalBold.asMoneyStyle().copy(color = singleColor),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = accentContainer,
                        unfocusedBorderColor = singleColor.copy(alpha = 0.24f),
                        focusedLabelColor = accentContainer,
                        unfocusedLabelColor = singleColor.copy(alpha = 0.68f),
                        cursorColor = accentContainer,
                        focusedTextColor = singleColor,
                        unfocusedTextColor = singleColor
                    ),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal,
                        imeAction = ImeAction.Next
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("day_trade_capital_input")
                )

                // Risk mode & max risk input
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.ai_daytrade_risk_label),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = singleColor.copy(alpha = 0.84f)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DayTradeOptionChip(
                            label = stringResource(R.string.ai_daytrade_risk_mode_percent),
                            selected = state.isPercentRiskMode,
                            enabled = !isSubmitting,
                            onClick = { onSelectRiskMode(true) },
                            testTag = "day_trade_risk_mode_percent",
                            modifier = Modifier.weight(1f)
                        )
                        DayTradeOptionChip(
                            label = stringResource(R.string.ai_daytrade_risk_mode_fixed, state.currencyCode),
                            selected = !state.isPercentRiskMode,
                            enabled = !isSubmitting,
                            onClick = { onSelectRiskMode(false) },
                            testTag = "day_trade_risk_mode_fixed",
                            modifier = Modifier.weight(1f)
                        )
                    }

                    OutlinedTextField(
                        value = state.riskInput,
                        onValueChange = { raw ->
                            onRiskChange(sanitizeDecimalInput(raw))
                        },
                        enabled = !isSubmitting,
                        singleLine = true,
                        placeholder = {
                            Text(
                                text = if (state.isPercentRiskMode) {
                                    stringResource(R.string.ai_daytrade_risk_placeholder_percent)
                                } else {
                                    stringResource(R.string.ai_daytrade_risk_placeholder_fixed)
                                },
                                style = AiSheetTextStyles.normal.asMoneyStyle(),
                                color = singleColor.copy(alpha = 0.42f)
                            )
                        },
                        suffix = {
                            Text(
                                text = if (state.isPercentRiskMode) "%" else state.currencyCode,
                                style = MaterialTheme.typography.labelMedium.asMoneyStyle(),
                                fontWeight = FontWeight.SemiBold,
                                color = singleColor.copy(alpha = 0.72f)
                            )
                        },
                        textStyle = AiSheetTextStyles.normalBold.asMoneyStyle().copy(color = singleColor),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = accentContainer,
                            unfocusedBorderColor = singleColor.copy(alpha = 0.24f),
                            cursorColor = accentContainer,
                            focusedTextColor = singleColor,
                            unfocusedTextColor = singleColor
                        ),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Decimal,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = {
                                if (state.canSubmit && !isSubmitting) {
                                    keyboardController?.hide()
                                    onSubmit()
                                }
                            }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("day_trade_risk_input")
                    )

                    if (state.isPercentRiskMode) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf("1", "1.5", "2", "3").forEach { preset ->
                                val isPresetSelected = state.riskInput.replace(',', '.') == preset
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isPresetSelected) {
                                        accentContainer
                                    } else {
                                        singleColor.copy(alpha = 0.06f)
                                    },
                                    border = BorderStroke(
                                        1.dp,
                                        if (isPresetSelected) accentContainer else singleColor.copy(alpha = 0.16f)
                                    ),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable(enabled = !isSubmitting) {
                                            onRiskChange(preset)
                                        }
                                        .semantics { role = Role.Button }
                                        .testTag("day_trade_risk_preset_$preset")
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                    ) {
                                        Text(
                                            text = "$preset%",
                                            style = MaterialTheme.typography.labelLarge.asMoneyStyle(),
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (isPresetSelected) onAccentContainer else singleColor
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (!state.estimatedLossText.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = singleColor.copy(alpha = 0.06f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = state.estimatedLossText,
                            style = MaterialTheme.typography.labelMedium.asMoneyStyle(),
                            fontWeight = FontWeight.SemiBold,
                            color = singleColor.copy(alpha = 0.9f),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }

                if (!state.validationError.isNullOrBlank()) {
                    Text(
                        text = state.validationError,
                        style = MaterialTheme.typography.bodySmall,
                        color = errorColor,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.testTag("day_trade_validation_error")
                    )
                }

                Button(
                    onClick = {
                        keyboardController?.hide()
                        onSubmit()
                    },
                    enabled = state.canSubmit && !isSubmitting,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accentContainer,
                        contentColor = onAccentContainer,
                        disabledContainerColor = singleColor.copy(alpha = 0.10f),
                        disabledContentColor = singleColor.copy(alpha = 0.38f)
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("day_trade_submit_button")
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_ai_sparkle_24dp),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.size(8.dp))
                    Text(
                        text = stringResource(R.string.ai_daytrade_submit_cta),
                        style = AiSheetTextStyles.normalBold
                    )
                }
            androidx.compose.material3.HorizontalDivider(
                thickness = 1.dp,
                color = singleColor.copy(alpha = 0.12f)
            )
        }
    }
}

@Composable
private fun DayTradeOptionChip(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val singleColor = MaterialTheme.colorScheme.surface
    val accentContainer = MaterialTheme.colorScheme.secondaryContainer
    val onAccentContainer = MaterialTheme.colorScheme.onSecondaryContainer

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) accentContainer else singleColor.copy(alpha = 0.05f),
        border = BorderStroke(
            1.dp,
            if (selected) accentContainer else singleColor.copy(alpha = 0.18f)
        ),
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .semantics { role = Role.Tab }
            .testTag(testTag)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = if (selected) onAccentContainer else singleColor.copy(alpha = 0.84f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun sanitizeDecimalInput(raw: String): String {
    val builder = StringBuilder()
    var hasSeparator = false
    for (ch in raw) {
        when {
            ch.isDigit() -> builder.append(ch)
            (ch == '.' || ch == ',') && !hasSeparator -> {
                if (builder.isEmpty()) builder.append('0')
                builder.append('.')
                hasSeparator = true
            }
        }
    }
    return builder.take(14).toString()
}
