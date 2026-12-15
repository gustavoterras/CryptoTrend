@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalGlideComposeApi::class)

package br.com.terras.app.coins.alerts

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.terras.app.common.toFormatDateTime
import br.com.terras.app.cryptotrend.core.dsm.R
import br.com.terras.app.database.alerts.ConfluenceAlertCondition
import br.com.terras.app.database.alerts.ConfluenceAlertFrequency
import br.com.terras.app.database.alerts.ConfluenceAlertHorizon
import br.com.terras.app.database.alerts.ConfluenceAlertRecord
import br.com.terras.app.database.alerts.ConfluenceTradeType
import br.com.terras.app.dsm.ui.component.TrendColor
import br.com.terras.app.dsm.ui.theme.asMoneyStyle
import com.bumptech.glide.integration.compose.ExperimentalGlideComposeApi
import com.bumptech.glide.integration.compose.GlideImage
import java.util.Locale

enum class QuickAlertMode {
    PRICE,
    CONFLUENCE
}

data class ConfluenceAlertFormSubmission(
    val horizon: ConfluenceAlertHorizon,
    val condition: ConfluenceAlertCondition,
    val targetScore: Int,
    val frequency: ConfluenceAlertFrequency
) {
    val tradeType: ConfluenceTradeType
        get() = if (condition == ConfluenceAlertCondition.ABOVE) {
            ConfluenceTradeType.BUY
        } else {
            ConfluenceTradeType.SELL
        }

    val repeatEnabled: Boolean
        get() = frequency.repeatEnabled

    val repeatIntervalMinutes: Int
        get() = frequency.intervalMinutes
}

internal fun parseConfluenceTargetScoreInput(raw: String): Int? {
    val cleaned = raw.trim().replace("\\s+".toRegex(), "")
    if (cleaned.isEmpty()) return null
    val parsed = cleaned.toIntOrNull() ?: return null
    return parsed.takeIf { it in ConfluenceAlertRecord.MIN_SCORE..ConfluenceAlertRecord.MAX_SCORE }
}

internal fun formatConfluenceSignedScore(score: Int): String = when {
    score > 0 -> "+$score"
    else -> score.toString()
}

@Composable
internal fun confluenceFrequencyLabel(frequency: ConfluenceAlertFrequency): String = when (frequency) {
    ConfluenceAlertFrequency.ONCE -> stringResource(R.string.alert_confluence_frequency_once)
    ConfluenceAlertFrequency.ONCE_A_DAY -> stringResource(R.string.alert_confluence_frequency_daily)
    ConfluenceAlertFrequency.ALWAYS -> stringResource(R.string.alert_confluence_frequency_always)
}

@Composable
private fun confluenceFrequencyDescription(frequency: ConfluenceAlertFrequency): String = when (frequency) {
    ConfluenceAlertFrequency.ONCE -> stringResource(R.string.alert_confluence_frequency_once_desc)
    ConfluenceAlertFrequency.ONCE_A_DAY -> stringResource(R.string.alert_confluence_frequency_daily_desc)
    ConfluenceAlertFrequency.ALWAYS -> stringResource(R.string.alert_confluence_frequency_always_desc)
}

@Composable
internal fun ConfluenceAlertFormFields(
    selectedHorizon: ConfluenceAlertHorizon,
    onSelectHorizon: (ConfluenceAlertHorizon) -> Unit,
    selectedCondition: ConfluenceAlertCondition,
    onSelectCondition: (ConfluenceAlertCondition) -> Unit,
    targetScoreInput: String,
    onTargetScoreInputChange: (String) -> Unit,
    showValidationError: Boolean,
    onClearValidationError: () -> Unit,
    selectedFrequency: ConfluenceAlertFrequency,
    onSelectFrequency: (ConfluenceAlertFrequency) -> Unit,
    currentLiveScore: Int? = null
) {
    val buyColor = TrendColor.UP.textColor
    val sellColor = TrendColor.DOWN.textColor
    val parsedScore = remember(targetScoreInput) { parseConfluenceTargetScoreInput(targetScoreInput) }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (currentLiveScore != null) {
            val horizonName = stringResource(
                if (selectedHorizon == ConfluenceAlertHorizon.SHORT_TERM) {
                    R.string.analysis_confluence_horizon_short
                } else {
                    R.string.analysis_confluence_horizon_swing
                }
            )
            Text(
                text = stringResource(
                    R.string.alert_confluence_current_score,
                    formatConfluenceSignedScore(currentLiveScore),
                    horizonName
                ),
                style = MaterialTheme.typography.labelMedium.asMoneyStyle(),
                fontWeight = FontWeight.SemiBold,
                color = when {
                    currentLiveScore >= 18 -> buyColor
                    currentLiveScore <= -18 -> sellColor
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.testTag("confluence_alert_current_score")
            )
        }

        // Horizon: Short-Term vs Swing
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = stringResource(R.string.alert_confluence_horizon_label),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.surface
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                DirectionOptionChip(
                    label = stringResource(R.string.analysis_confluence_horizon_short),
                    selected = selectedHorizon == ConfluenceAlertHorizon.SHORT_TERM,
                    accentColor = MaterialTheme.colorScheme.scrim,
                    onClick = { onSelectHorizon(ConfluenceAlertHorizon.SHORT_TERM) },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .testTag("confluence_alert_horizon_short_chip")
                )
                DirectionOptionChip(
                    label = stringResource(R.string.analysis_confluence_horizon_swing),
                    selected = selectedHorizon == ConfluenceAlertHorizon.SWING,
                    accentColor = MaterialTheme.colorScheme.scrim,
                    onClick = { onSelectHorizon(ConfluenceAlertHorizon.SWING) },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .testTag("confluence_alert_horizon_swing_chip")
                )
            }
        }

        // Score condition: Above (Buy zone) or Below (Sell zone)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = stringResource(R.string.alert_confluence_condition_label),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.surface
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                DirectionOptionChip(
                    label = "▲ ${stringResource(R.string.alert_confluence_condition_above)}",
                    selected = selectedCondition == ConfluenceAlertCondition.ABOVE,
                    accentColor = buyColor,
                    onClick = { onSelectCondition(ConfluenceAlertCondition.ABOVE) },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .testTag("confluence_alert_condition_above_chip")
                )
                DirectionOptionChip(
                    label = "▼ ${stringResource(R.string.alert_confluence_condition_below)}",
                    selected = selectedCondition == ConfluenceAlertCondition.BELOW,
                    accentColor = sellColor,
                    onClick = { onSelectCondition(ConfluenceAlertCondition.BELOW) },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .testTag("confluence_alert_condition_below_chip")
                )
            }
        }

        // Quick score presets
        val presets = if (selectedCondition == ConfluenceAlertCondition.ABOVE) {
            listOf(18, 35, 55, 75)
        } else {
            listOf(-18, -35, -55, -75)
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            presets.forEach { preset ->
                val isSelectedPreset = parsedScore == preset
                val presetColor = if (preset >= 0) buyColor else sellColor
                Surface(
                    onClick = {
                        onTargetScoreInputChange(preset.toString())
                        onClearValidationError()
                    },
                    shape = RoundedCornerShape(10.dp),
                    color = if (isSelectedPreset) presetColor.copy(alpha = 0.14f) else MaterialTheme.colorScheme.background,
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (isSelectedPreset) presetColor else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("confluence_alert_preset_${preset}_chip")
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(vertical = 10.dp)
                    ) {
                        Text(
                            text = formatConfluenceSignedScore(preset),
                            style = MaterialTheme.typography.labelMedium.asMoneyStyle(),
                            fontWeight = FontWeight.SemiBold,
                            color = presetColor
                        )
                    }
                }
            }
        }

        // Target score input (-100..+100) with +/- sign flip button for IMEs without minus key
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(
                value = targetScoreInput,
                onValueChange = { updated ->
                    onTargetScoreInputChange(updated)
                    onClearValidationError()
                },
                label = {
                    Text(stringResource(R.string.alert_confluence_target_score_label))
                },
                placeholder = {
                    Text(stringResource(R.string.alert_confluence_target_score_placeholder))
                },
                trailingIcon = {
                    TextButton(
                        onClick = {
                            val current = parseConfluenceTargetScoreInput(targetScoreInput)
                            val flipped = when {
                                current != null && current != 0 -> (-current).toString()
                                targetScoreInput.startsWith("-") -> targetScoreInput.removePrefix("-")
                                else -> "-${targetScoreInput.removePrefix("+")}"
                            }
                            onTargetScoreInputChange(flipped)
                            onClearValidationError()
                        },
                        modifier = Modifier.testTag("confluence_alert_flip_sign_button")
                    ) {
                        Text(
                            text = "+/-",
                            style = MaterialTheme.typography.labelMedium.asMoneyStyle(),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.scrim
                        )
                    }
                },
                singleLine = true,
                isError = showValidationError,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = MaterialTheme.colorScheme.surface,
                    unfocusedTextColor = MaterialTheme.colorScheme.surface,
                    focusedBorderColor = MaterialTheme.colorScheme.scrim,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                    focusedLabelColor = MaterialTheme.colorScheme.scrim,
                    unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    cursorColor = MaterialTheme.colorScheme.scrim
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("confluence_alert_score_input")
            )

            if (showValidationError) {
                Text(
                    text = stringResource(R.string.alert_confluence_error_invalid_score),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }

        // Frequency dropdown selector (Only once / Once a day / Always)
        AlertFrequencyDropdown(
            selectedFrequency = selectedFrequency,
            onSelectFrequency = onSelectFrequency
        )
    }
}

@Composable
internal fun AlertFrequencyDropdown(
    selectedFrequency: ConfluenceAlertFrequency,
    onSelectFrequency: (ConfluenceAlertFrequency) -> Unit,
    modifier: Modifier = Modifier,
    testTagPrefix: String = "confluence"
) {
    var expanded by remember { mutableStateOf(false) }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = stringResource(R.string.alert_confluence_frequency_label),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.surface
        )

        Box(modifier = Modifier.fillMaxWidth()) {
            Surface(
                onClick = { expanded = true },
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .semantics { role = Role.DropdownList }
                    .testTag("${testTagPrefix}_frequency_dropdown")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = confluenceFrequencyLabel(selectedFrequency),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.surface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = confluenceFrequencyDescription(selectedFrequency),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Icon(
                        imageVector = Icons.Default.KeyboardArrowDown,
                        contentDescription = stringResource(R.string.alert_confluence_frequency_cd),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                modifier = Modifier
                    .background(MaterialTheme.colorScheme.background)
                    .testTag("${testTagPrefix}_frequency_menu")
            ) {
                ConfluenceAlertFrequency.entries.forEach { option ->
                    val isSelected = option == selectedFrequency
                    DropdownMenuItem(
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = confluenceFrequencyLabel(option),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.scrim
                                    } else {
                                        MaterialTheme.colorScheme.surface
                                    }
                                )
                                Text(
                                    text = confluenceFrequencyDescription(option),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        },
                        trailingIcon = if (isSelected) {
                            {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.scrim,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        } else {
                            null
                        },
                        onClick = {
                            expanded = false
                            onSelectFrequency(option)
                        },
                        modifier = Modifier.testTag(
                            "${testTagPrefix}_frequency_option_${option.name.lowercase(Locale.US)}"
                        )
                    )
                }
            }
        }

        AnimatedVisibility(visible = selectedFrequency == ConfluenceAlertFrequency.ALWAYS) {
            Text(
                text = stringResource(R.string.alert_confluence_repeat_system_note),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                lineHeight = 15.sp,
                modifier = Modifier.testTag("${testTagPrefix}_repeat_system_note")
            )
        }
    }
}

@Composable
internal fun CoinConfluenceAlertRowItem(
    alert: ConfluenceAlertRecord,
    onToggleEnabled: (Boolean) -> Unit,
    onDelete: () -> Unit
) {
    val conditionColor = if (alert.condition == ConfluenceAlertCondition.ABOVE) {
        TrendColor.UP.textColor
    } else {
        TrendColor.DOWN.textColor
    }
    val horizonLabel = stringResource(
        if (alert.horizon == ConfluenceAlertHorizon.SHORT_TERM) {
            R.string.analysis_confluence_horizon_short
        } else {
            R.string.analysis_confluence_horizon_swing
        }
    )
    val conditionPrefix = if (alert.condition == ConfluenceAlertCondition.ABOVE) "▲ ≥" else "▼ ≤"
    val targetFormatted = "$conditionPrefix ${formatConfluenceSignedScore(alert.targetScore)}"
    val frequencyLabel = confluenceFrequencyLabel(alert.frequency)
    val triggeredAt = alert.triggeredAtMillis
    val triggeredScore = alert.lastTriggeredScore
    val statusText = when {
        alert.isEnabled && alert.repeatEnabled && triggeredAt != null && triggeredScore != null -> {
            stringResource(
                R.string.alert_confluence_status_repeating_last,
                frequencyLabel,
                triggeredAt.toFormatDateTime(),
                formatConfluenceSignedScore(triggeredScore)
            )
        }
        alert.isEnabled && alert.repeatEnabled -> {
            stringResource(R.string.alert_confluence_status_repeating, frequencyLabel)
        }
        alert.isEnabled -> stringResource(R.string.alert_status_active)
        triggeredAt != null && triggeredScore != null -> {
            stringResource(
                R.string.alert_confluence_status_triggered,
                triggeredAt.toFormatDateTime(),
                formatConfluenceSignedScore(triggeredScore)
            )
        }
        else -> stringResource(R.string.alert_status_paused)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp)
            .testTag("coin_confluence_alert_item_${alert.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(conditionColor.copy(alpha = 0.14f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = targetFormatted,
                        style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
                        fontWeight = FontWeight.Bold,
                        color = conditionColor,
                        fontSize = 11.sp
                    )
                }
                Text(
                    text = horizonLabel,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.surface
                )
            }
            Text(
                text = statusText,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Switch(
            checked = alert.isEnabled,
            onCheckedChange = onToggleEnabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = MaterialTheme.colorScheme.secondary
            ),
            modifier = Modifier.testTag("coin_confluence_alert_toggle_${alert.id}")
        )

        IconButton(
            onClick = onDelete,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("coin_confluence_alert_delete_${alert.id}")
        ) {
            Icon(
                imageVector = Icons.Outlined.Delete,
                contentDescription = stringResource(R.string.alert_delete_cd),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
internal fun EditConfluenceAlertSheet(
    alert: ConfluenceAlertRecord,
    onSave: (ConfluenceAlertFormSubmission) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val statusBarTopPadding = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    var selectedHorizon by remember(alert.id) { mutableStateOf(alert.horizon) }
    var selectedCondition by remember(alert.id) { mutableStateOf(alert.condition) }
    var targetScoreInput by remember(alert.id) { mutableStateOf(alert.targetScore.toString()) }
    var showValidationError by remember { mutableStateOf(false) }
    var selectedFrequency by remember(alert.id) { mutableStateOf(alert.frequency) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        windowInsets = WindowInsets(0, 0, 0, 0),
        modifier = Modifier
            .padding(top = statusBarTopPadding)
            .testTag("edit_confluence_alert_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .align(Alignment.CenterHorizontally)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                GlideImage(
                    model = alert.coinImageUrl,
                    contentDescription = alert.coinName,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.alert_confluence_edit_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.surface
                    )
                    Text(
                        text = "${alert.coinName} (${alert.coinSymbol.uppercase(Locale.US)})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            ConfluenceAlertFormFields(
                selectedHorizon = selectedHorizon,
                onSelectHorizon = { selectedHorizon = it },
                selectedCondition = selectedCondition,
                onSelectCondition = { condition ->
                    selectedCondition = condition
                    val currentVal = parseConfluenceTargetScoreInput(targetScoreInput)
                    if (condition == ConfluenceAlertCondition.ABOVE && currentVal != null && currentVal < 0) {
                        targetScoreInput = (-currentVal).toString()
                    } else if (condition == ConfluenceAlertCondition.BELOW && currentVal != null && currentVal > 0) {
                        targetScoreInput = (-currentVal).toString()
                    }
                },
                targetScoreInput = targetScoreInput,
                onTargetScoreInputChange = { targetScoreInput = it },
                showValidationError = showValidationError,
                onClearValidationError = { showValidationError = false },
                selectedFrequency = selectedFrequency,
                onSelectFrequency = { selectedFrequency = it }
            )

            Button(
                onClick = {
                    val parsed = parseConfluenceTargetScoreInput(targetScoreInput)
                    if (parsed == null) {
                        showValidationError = true
                    } else {
                        onSave(
                            ConfluenceAlertFormSubmission(
                                horizon = selectedHorizon,
                                condition = selectedCondition,
                                targetScore = parsed,
                                frequency = selectedFrequency
                            )
                        )
                    }
                },
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.secondary,
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 4.dp)
                    .heightIn(min = 52.dp)
                    .testTag("edit_confluence_alert_save_button")
            ) {
                Text(
                    text = stringResource(R.string.alert_screen_save_changes),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
