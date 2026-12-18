@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalGlideComposeApi::class)

package br.com.terras.app.coins.alerts

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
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
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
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
import br.com.terras.app.dsm.ui.component.RippleButton
import br.com.terras.app.dsm.ui.component.RippleButtonSize
import br.com.terras.app.dsm.ui.component.RippleButtonVariant
import br.com.terras.app.dsm.ui.component.TrendColor
import br.com.terras.app.dsm.ui.theme.AppBottomSpacing
import br.com.terras.app.dsm.ui.theme.asMoneyStyle
import com.bumptech.glide.integration.compose.ExperimentalGlideComposeApi
import com.bumptech.glide.integration.compose.GlideImage
import java.util.Locale

enum class QuickAlertMode {
    PRICE,
    CONFLUENCE
}

enum class ConfluenceAlertSignalPreset(
    val condition: ConfluenceAlertCondition,
    val targetScore: Int
) {
    BUY(condition = ConfluenceAlertCondition.ABOVE, targetScore = 22),
    STRONG_BUY(condition = ConfluenceAlertCondition.ABOVE, targetScore = 55),
    SELL(condition = ConfluenceAlertCondition.BELOW, targetScore = -22),
    STRONG_SELL(condition = ConfluenceAlertCondition.BELOW, targetScore = -55);

    val isBullish: Boolean
        get() = condition == ConfluenceAlertCondition.ABOVE

    companion object {
        fun fromAlert(
            condition: ConfluenceAlertCondition,
            targetScore: Int
        ): ConfluenceAlertSignalPreset = when (condition) {
            ConfluenceAlertCondition.ABOVE -> if (targetScore >= 45) STRONG_BUY else BUY
            ConfluenceAlertCondition.BELOW -> if (targetScore <= -45) STRONG_SELL else SELL
        }
    }
}

data class ConfluenceAlertFormSubmission(
    val horizon: ConfluenceAlertHorizon = ConfluenceAlertHorizon.SHORT_TERM,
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
internal fun confluenceSignalLabel(
    condition: ConfluenceAlertCondition,
    targetScore: Int
): String = when (ConfluenceAlertSignalPreset.fromAlert(condition, targetScore)) {
    ConfluenceAlertSignalPreset.STRONG_BUY -> stringResource(R.string.analysis_confluence_verdict_strong_buy)
    ConfluenceAlertSignalPreset.BUY -> stringResource(R.string.analysis_confluence_verdict_buy)
    ConfluenceAlertSignalPreset.SELL -> stringResource(R.string.analysis_confluence_verdict_sell)
    ConfluenceAlertSignalPreset.STRONG_SELL -> stringResource(R.string.analysis_confluence_verdict_strong_sell)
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
    selectedSignal: ConfluenceAlertSignalPreset,
    onSelectSignal: (ConfluenceAlertSignalPreset) -> Unit,
    selectedFrequency: ConfluenceAlertFrequency,
    onSelectFrequency: (ConfluenceAlertFrequency) -> Unit,
    currentLiveScore: Int? = null
) {
    val buyColor = TrendColor.UP.textColor
    val sellColor = TrendColor.DOWN.textColor

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (currentLiveScore != null) {
            Text(
                text = stringResource(
                    R.string.alert_confluence_current_score_simple,
                    formatConfluenceSignedScore(currentLiveScore)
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

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = stringResource(R.string.alert_confluence_signal_label),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.surface
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ConfluenceSignalOptionTile(
                    preset = ConfluenceAlertSignalPreset.BUY,
                    isSelected = selectedSignal == ConfluenceAlertSignalPreset.BUY,
                    accentColor = buyColor,
                    onClick = { onSelectSignal(ConfluenceAlertSignalPreset.BUY) },
                    modifier = Modifier.weight(1f)
                )
                ConfluenceSignalOptionTile(
                    preset = ConfluenceAlertSignalPreset.STRONG_BUY,
                    isSelected = selectedSignal == ConfluenceAlertSignalPreset.STRONG_BUY,
                    accentColor = buyColor,
                    onClick = { onSelectSignal(ConfluenceAlertSignalPreset.STRONG_BUY) },
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ConfluenceSignalOptionTile(
                    preset = ConfluenceAlertSignalPreset.SELL,
                    isSelected = selectedSignal == ConfluenceAlertSignalPreset.SELL,
                    accentColor = sellColor,
                    onClick = { onSelectSignal(ConfluenceAlertSignalPreset.SELL) },
                    modifier = Modifier.weight(1f)
                )
                ConfluenceSignalOptionTile(
                    preset = ConfluenceAlertSignalPreset.STRONG_SELL,
                    isSelected = selectedSignal == ConfluenceAlertSignalPreset.STRONG_SELL,
                    accentColor = sellColor,
                    onClick = { onSelectSignal(ConfluenceAlertSignalPreset.STRONG_SELL) },
                    modifier = Modifier.weight(1f)
                )
            }

            Text(
                text = stringResource(R.string.alert_confluence_conflict_guard_note),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                lineHeight = 15.sp,
                modifier = Modifier.padding(top = 2.dp)
            )
        }

        // Frequency dropdown selector (Only once / Once a day / Always)
        AlertFrequencyDropdown(
            selectedFrequency = selectedFrequency,
            onSelectFrequency = onSelectFrequency
        )
    }
}

@Composable
private fun ConfluenceSignalOptionTile(
    preset: ConfluenceAlertSignalPreset,
    isSelected: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val label = confluenceSignalLabel(preset.condition, preset.targetScore)
    val operator = if (preset.isBullish) "≥" else "≤"
    val thresholdText = "$operator ${formatConfluenceSignedScore(preset.targetScore)}"

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (isSelected) accentColor.copy(alpha = 0.14f) else Color.Transparent,
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) accentColor else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier
            .heightIn(min = 58.dp)
            .semantics {
                role = Role.RadioButton
                selected = isSelected
            }
            .testTag("confluence_alert_signal_${preset.name.lowercase(Locale.US)}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                color = if (isSelected) accentColor else MaterialTheme.colorScheme.surface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = thresholdText,
                style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
                fontWeight = FontWeight.Medium,
                color = if (isSelected) accentColor.copy(alpha = 0.9f) else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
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
    val signalLabel = confluenceSignalLabel(alert.condition, alert.targetScore)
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
                    text = signalLabel,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.surface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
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

    var selectedSignal by remember(alert.id) {
        mutableStateOf(ConfluenceAlertSignalPreset.fromAlert(alert.condition, alert.targetScore))
    }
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
                .padding(bottom = AppBottomSpacing.BottomActionPadding),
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
                selectedSignal = selectedSignal,
                onSelectSignal = { selectedSignal = it },
                selectedFrequency = selectedFrequency,
                onSelectFrequency = { selectedFrequency = it }
            )

            RippleButton(
                text = stringResource(R.string.alert_screen_save_changes),
                size = RippleButtonSize.FILL,
                variant = RippleButtonVariant.PRIMARY,
                modifier = Modifier
                    .padding(top = 8.dp)
                    .testTag("edit_confluence_alert_save_button"),
                onClick = {
                    onSave(
                        ConfluenceAlertFormSubmission(
                            horizon = ConfluenceAlertHorizon.SHORT_TERM,
                            condition = selectedSignal.condition,
                            targetScore = selectedSignal.targetScore,
                            frequency = selectedFrequency
                        )
                    )
                }
            )
        }
    }
}
