package br.com.terras.app.dsm.ui.component

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.terras.app.cryptotrend.core.dsm.R

enum class AiDayTradeVerdictUi {
    PASS,
    WAIT,
    BLOCK
}

@Immutable
data class AiGroundingSourceUi(
    val title: String,
    val uri: String,
    val domain: String? = null
)

@Immutable
data class AiFollowUpTurnUi(
    val id: String,
    val question: String,
    val answerMarkdown: String = "",
    val dayTradeVerdict: AiDayTradeVerdictUi? = null,
    val groundingSources: List<AiGroundingSourceUi> = emptyList(),
    val isStreaming: Boolean = false,
    val errorMessage: String? = null
)

/**
 * Interactive multi-turn conversation thread + suggested follow-up question cards + custom input bar
 * rendered inside AI analysis bottom sheets.
 */
@Composable
fun AiFollowUpSection(
    turns: List<AiFollowUpTurnUi>,
    suggestedQuestions: List<String>,
    isAnswering: Boolean,
    onAskQuestion: (String) -> Unit,
    modifier: Modifier = Modifier,
    dayTradePrompt: String? = null,
    onTriggerDayTrade: (() -> Unit)? = null,
    dayTradeSetupContent: (@Composable () -> Unit)? = null,
    macroAnalysisPrompt: String? = null,
    macroAnalysisBadgeLabel: String? = null,
    macroAnalysisLoadingText: String? = null,
    macroAnalysisErrorText: String? = null,
    streamingStatusText: String? = null,
    onTriggerMacroAnalysis: (() -> Unit)? = null,
    checkedItemKeys: Set<String> = emptySet(),
    onToggleChecklistItem: (String) -> Unit = {},
    activeActionUrls: Set<String> = emptySet(),
    onActionClick: (label: String, url: String) -> Unit = { _, _ -> },
    coinAvatarSlot: (@Composable (symbol: String) -> Unit)? = null
) {
    val singleColor = MaterialTheme.colorScheme.surface
    val accentColor = MaterialTheme.colorScheme.scrim
    val accentContainer = MaterialTheme.colorScheme.secondaryContainer
    val onAccentContainer = MaterialTheme.colorScheme.onSecondaryContainer
    val cursorAlpha = if (isAnswering) rememberAiCursorAlpha() else 0f
    var draftQuestion by rememberSaveable { mutableStateOf("") }
    val keyboardController = LocalSoftwareKeyboardController.current

    fun submitDraft() {
        val cleaned = draftQuestion.trim()
        if (cleaned.isNotEmpty() && !isAnswering) {
            draftQuestion = ""
            keyboardController?.hide()
            onAskQuestion(cleaned)
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 6.dp)
            .testTag("ai_followup_section"),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (turns.isNotEmpty()) {
            HorizontalDivider(
                thickness = 1.dp,
                color = singleColor.copy(alpha = 0.14f)
            )

            turns.forEachIndexed { turnIndex, turn ->
                AiFollowUpTurnBlock(
                    turn = turn,
                    turnIndex = turnIndex,
                    cursorAlpha = cursorAlpha,
                    streamingStatusText = if (turn.isStreaming) streamingStatusText else null,
                    checkedItemKeys = checkedItemKeys,
                    onToggleChecklistItem = onToggleChecklistItem,
                    activeActionUrls = activeActionUrls,
                    onActionClick = onActionClick,
                    onRetry = { onAskQuestion(turn.question) },
                    coinAvatarSlot = coinAvatarSlot
                )
            }
        }

        HorizontalDivider(
            thickness = 1.dp,
            color = singleColor.copy(alpha = 0.14f)
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(
                painter = painterResource(id = R.drawable.ic_ai_sparkle_24dp),
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = stringResource(R.string.ai_followup_section_title),
                style = AiSheetTextStyles.normalBold,
                color = singleColor,
                modifier = Modifier.weight(1f)
            )
        }

        val hasDayTradeAction = !dayTradePrompt.isNullOrBlank() && onTriggerDayTrade != null
        val isMacroLoading = !macroAnalysisLoadingText.isNullOrBlank()
        val hasMacroAction = (!macroAnalysisPrompt.isNullOrBlank() && onTriggerMacroAnalysis != null) || isMacroLoading
        val rowDividerColor = singleColor.copy(alpha = 0.09f)
        if (hasMacroAction || hasDayTradeAction || suggestedQuestions.isNotEmpty()) {
            Column(
                modifier = Modifier.fillMaxWidth()
            ) {
                if (hasMacroAction) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(enabled = !isAnswering && !isMacroLoading) {
                                keyboardController?.hide()
                                onTriggerMacroAnalysis?.invoke()
                            }
                            .padding(vertical = 10.dp)
                            .semantics { role = Role.Button }
                            .testTag(
                                if (isMacroLoading) "detail_ai_chart_macro_loading"
                                else "detail_ai_chart_macro_confirm_button"
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (isMacroLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = accentColor
                            )
                            Text(
                                text = macroAnalysisLoadingText.orEmpty(),
                                style = AiSheetTextStyles.normal,
                                fontWeight = FontWeight.Medium,
                                color = singleColor.copy(alpha = 0.90f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        } else {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(
                                    text = macroAnalysisPrompt.orEmpty(),
                                    style = AiSheetTextStyles.normalBold,
                                    color = singleColor.copy(alpha = if (isAnswering) 0.45f else 0.96f),
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (!macroAnalysisBadgeLabel.isNullOrBlank()) {
                                    AiSuggestionMinimalTag(
                                        label = macroAnalysisBadgeLabel,
                                        containerColor = accentContainer,
                                        contentColor = onAccentContainer,
                                        borderColor = accentColor,
                                        enabled = !isAnswering
                                    )
                                }
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = accentColor.copy(alpha = if (isAnswering) 0.35f else 0.90f),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    if (!isMacroLoading && !macroAnalysisErrorText.isNullOrBlank()) {
                        Text(
                            text = macroAnalysisErrorText,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier
                                .padding(bottom = 8.dp)
                                .testTag("detail_ai_chart_macro_error")
                        )
                    }

                    if (hasDayTradeAction || suggestedQuestions.isNotEmpty()) {
                        HorizontalDivider(thickness = 1.dp, color = rowDividerColor)
                    }
                }

                if (hasDayTradeAction) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(enabled = !isAnswering) {
                                keyboardController?.hide()
                                onTriggerDayTrade?.invoke()
                            }
                            .padding(vertical = 10.dp)
                            .semantics { role = Role.Button }
                            .testTag("ai_followup_daytrade_suggestion"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                text = dayTradePrompt.orEmpty(),
                                style = AiSheetTextStyles.normalBold,
                                color = singleColor.copy(alpha = if (isAnswering) 0.45f else 0.96f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            AiSuggestionMinimalTag(
                                label = stringResource(R.string.ai_daytrade_badge_label),
                                containerColor = accentContainer,
                                contentColor = onAccentContainer,
                                borderColor = accentColor,
                                enabled = !isAnswering
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = accentColor.copy(alpha = if (isAnswering) 0.35f else 0.90f),
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    if (suggestedQuestions.isNotEmpty()) {
                        HorizontalDivider(thickness = 1.dp, color = rowDividerColor)
                    }
                }

                suggestedQuestions.forEachIndexed { idx, question ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(enabled = !isAnswering) {
                                keyboardController?.hide()
                                onAskQuestion(question)
                            }
                            .padding(vertical = 10.dp)
                            .semantics { role = Role.Button }
                            .testTag("ai_followup_suggestion_$idx"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = question,
                            style = AiSheetTextStyles.normal,
                            fontWeight = FontWeight.Medium,
                            color = singleColor.copy(alpha = if (isAnswering) 0.45f else 0.92f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = singleColor.copy(alpha = if (isAnswering) 0.28f else 0.65f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    if (idx != suggestedQuestions.lastIndex) {
                        HorizontalDivider(thickness = 1.dp, color = rowDividerColor)
                    }
                }
            }
        }

        dayTradeSetupContent?.invoke()

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = draftQuestion,
                onValueChange = { if (it.length <= 240) draftQuestion = it },
                enabled = !isAnswering,
                singleLine = true,
                placeholder = {
                    Text(
                        text = stringResource(R.string.ai_followup_input_placeholder),
                        style = AiSheetTextStyles.normal,
                        color = singleColor.copy(alpha = 0.48f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                textStyle = AiSheetTextStyles.normal.copy(color = singleColor),
                shape = RoundedCornerShape(24.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = accentContainer,
                    unfocusedBorderColor = singleColor.copy(alpha = 0.22f),
                    disabledBorderColor = singleColor.copy(alpha = 0.12f),
                    focusedContainerColor = singleColor.copy(alpha = 0.05f),
                    unfocusedContainerColor = singleColor.copy(alpha = 0.04f),
                    disabledContainerColor = singleColor.copy(alpha = 0.02f),
                    cursorColor = accentContainer,
                    focusedTextColor = singleColor,
                    unfocusedTextColor = singleColor
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { submitDraft() }),
                modifier = Modifier
                    .weight(1f)
                    .testTag("ai_followup_input")
            )

            val canSend = draftQuestion.isNotBlank() && !isAnswering
            Surface(
                shape = CircleShape,
                color = if (canSend) accentContainer else singleColor.copy(alpha = 0.10f),
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable(enabled = canSend) { submitDraft() }
                    .semantics { role = Role.Button }
                    .testTag("ai_followup_send_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = stringResource(R.string.ai_followup_send_cd),
                        tint = if (canSend) onAccentContainer else singleColor.copy(alpha = 0.35f),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun AiFollowUpTurnBlock(
    turn: AiFollowUpTurnUi,
    turnIndex: Int,
    cursorAlpha: Float,
    streamingStatusText: String?,
    checkedItemKeys: Set<String>,
    onToggleChecklistItem: (String) -> Unit,
    activeActionUrls: Set<String>,
    onActionClick: (label: String, url: String) -> Unit,
    onRetry: () -> Unit,
    coinAvatarSlot: (@Composable (symbol: String) -> Unit)?
) {
    val singleColor = MaterialTheme.colorScheme.surface
    val accentContainer = MaterialTheme.colorScheme.secondaryContainer
    val errorColor = MaterialTheme.colorScheme.error

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ai_followup_turn_$turnIndex"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // User question bubble aligned to end
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.CenterEnd
        ) {
            Surface(
                shape = RoundedCornerShape(
                    topStart = 16.dp,
                    topEnd = 16.dp,
                    bottomStart = 16.dp,
                    bottomEnd = 4.dp
                ),
                color = accentContainer.copy(alpha = 0.22f),
                border = BorderStroke(1.dp, accentContainer.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth(0.9f)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = stringResource(R.string.ai_followup_you_label),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = singleColor.copy(alpha = 0.65f)
                    )
                    Text(
                        text = turn.question,
                        style = AiSheetTextStyles.normalBold,
                        color = singleColor
                    )
                }
            }
        }

        // Assistant answer / loading / error
        when {
            turn.errorMessage != null -> {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = errorColor.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, errorColor.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = turn.errorMessage,
                            style = AiSheetTextStyles.normal,
                            color = singleColor.copy(alpha = 0.9f)
                        )
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = singleColor.copy(alpha = 0.1f),
                            border = BorderStroke(1.dp, singleColor.copy(alpha = 0.24f)),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(onClick = onRetry)
                                .semantics { role = Role.Button }
                                .testTag("ai_followup_retry_$turnIndex")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = null,
                                    tint = singleColor,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = stringResource(R.string.ai_followup_retry),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = singleColor
                                )
                            }
                        }
                    }
                }
            }

            turn.isStreaming && turn.answerMarkdown.isBlank() -> {
                val pulseTransition = rememberInfiniteTransition(label = "followup_thinking_pulse")
                val pulseAlpha by pulseTransition.animateFloat(
                    initialValue = 0.45f,
                    targetValue = 1f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 700, easing = FastOutSlowInEasing),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "followup_thinking_alpha"
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .alpha(pulseAlpha)
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_ai_sparkle_24dp),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.scrim,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = streamingStatusText ?: stringResource(R.string.ai_followup_thinking),
                        style = AiSheetTextStyles.normalItalic,
                        color = singleColor.copy(alpha = 0.78f)
                    )
                }
            }

            turn.answerMarkdown.isNotBlank() -> {
                if (turn.dayTradeVerdict != null) {
                    DayTradeVerdictPill(
                        verdict = turn.dayTradeVerdict,
                        modifier = Modifier.testTag("ai_daytrade_verdict_${turn.dayTradeVerdict.name.lowercase()}")
                    )
                }

                val prefixedKeys = remember(checkedItemKeys, turn.id) {
                    checkedItemKeys.mapNotNull { key ->
                        val prefix = "${turn.id}_"
                        if (key.startsWith(prefix)) key.removePrefix(prefix) else null
                    }.toSet()
                }
                AiInteractiveMarkdown(
                    markdown = turn.answerMarkdown,
                    isStreaming = turn.isStreaming,
                    cursorAlpha = cursorAlpha,
                    checkedItemKeys = prefixedKeys,
                    onToggleChecklistItem = { localKey ->
                        onToggleChecklistItem("${turn.id}_$localKey")
                    },
                    activeActionUrls = activeActionUrls,
                    onActionClick = onActionClick,
                    coinAvatarSlot = coinAvatarSlot
                )

                if (!turn.isStreaming && turn.groundingSources.isNotEmpty()) {
                    GroundingSourcesBlock(sources = turn.groundingSources)
                }
            }
        }
    }
}

@Composable
private fun DayTradeVerdictPill(
    verdict: AiDayTradeVerdictUi,
    modifier: Modifier = Modifier
) {
    val (containerColor, contentColor, labelRes) = when (verdict) {
        AiDayTradeVerdictUi.PASS -> Triple(
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.onSecondaryContainer,
            R.string.ai_daytrade_verdict_pass
        )
        AiDayTradeVerdictUi.WAIT -> Triple(
            MaterialTheme.colorScheme.inversePrimary.copy(alpha = 0.22f),
            MaterialTheme.colorScheme.inversePrimary,
            R.string.ai_daytrade_verdict_wait
        )
        AiDayTradeVerdictUi.BLOCK -> Triple(
            MaterialTheme.colorScheme.error.copy(alpha = 0.18f),
            MaterialTheme.colorScheme.error,
            R.string.ai_daytrade_verdict_block
        )
    }
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = containerColor,
        border = BorderStroke(1.dp, contentColor.copy(alpha = 0.45f)),
        modifier = modifier
    ) {
        Text(
            text = stringResource(labelRes),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = contentColor,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GroundingSourcesBlock(
    sources: List<AiGroundingSourceUi>,
    modifier: Modifier = Modifier
) {
    val singleColor = MaterialTheme.colorScheme.surface
    val uriHandler = LocalUriHandler.current

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 4.dp)
            .testTag("ai_daytrade_grounding_sources"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = stringResource(R.string.ai_daytrade_sources_title),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = singleColor.copy(alpha = 0.72f)
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            sources.take(5).forEachIndexed { idx, source ->
                val safeUri = WebViewUrlValidator.sanitizeExternalHttpUrl(source.uri) ?: return@forEachIndexed
                val openCd = stringResource(R.string.ai_daytrade_open_source_cd, source.title)
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = singleColor.copy(alpha = 0.06f),
                    border = BorderStroke(1.dp, singleColor.copy(alpha = 0.16f)),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            runCatching { uriHandler.openUri(safeUri) }
                        }
                        .semantics { role = Role.Button }
                        .testTag("ai_grounding_source_$idx")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = source.domain ?: source.title,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium,
                            color = singleColor.copy(alpha = 0.88f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = openCd,
                            tint = singleColor.copy(alpha = 0.65f),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AiSuggestionMinimalTag(
    label: String,
    containerColor: Color,
    contentColor: Color,
    borderColor: Color,
    enabled: Boolean
) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = containerColor.copy(alpha = if (enabled) 0.92f else 0.40f),
        border = BorderStroke(0.75.dp, borderColor.copy(alpha = if (enabled) 0.45f else 0.18f))
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                lineHeight = 12.sp,
                letterSpacing = 0.2.sp
            ),
            fontWeight = FontWeight.SemiBold,
            color = contentColor.copy(alpha = if (enabled) 1f else 0.45f),
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}
