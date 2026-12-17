package br.com.terras.app.coins.detail.presentation

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.terras.app.coins.detail.domain.ChartMacroEnrichmentPhase
import br.com.terras.app.coins.detail.domain.ChartMacroEnrichmentUiState
import br.com.terras.app.common.ai.AiAnalysisUiState
import br.com.terras.app.common.ai.AiChartAnalysisReport
import br.com.terras.app.common.ai.AiChartHistoryEntry
import br.com.terras.app.common.ai.AiDayTradeVerdict
import br.com.terras.app.common.ai.AiFollowUpTurn
import br.com.terras.app.common.ai.AiMarkdownAction
import br.com.terras.app.common.ai.AiMarkdownParser
import br.com.terras.app.common.ai.AiTrendBias
import br.com.terras.app.cryptotrend.core.dsm.R
import br.com.terras.app.dsm.ui.component.AiAnalysisBottomSheet
import br.com.terras.app.dsm.ui.component.AiAnalysisErrorContent
import br.com.terras.app.dsm.ui.component.AiAnalysisLoadingContent
import br.com.terras.app.dsm.ui.component.AiDayTradeVerdictUi
import br.com.terras.app.dsm.ui.component.AiFollowUpSection
import br.com.terras.app.dsm.ui.component.AiFollowUpTurnUi
import br.com.terras.app.dsm.ui.component.AiGroundingSourceUi
import br.com.terras.app.dsm.ui.component.AiHistoryChipItem
import br.com.terras.app.dsm.ui.component.AiHistoryChipsRow
import br.com.terras.app.dsm.ui.component.AiInteractiveMarkdown
import br.com.terras.app.dsm.ui.component.AiMetaPill
import br.com.terras.app.dsm.ui.component.AiRefreshButton
import br.com.terras.app.dsm.ui.component.AiRetryButton
import br.com.terras.app.dsm.ui.component.AiSheetTextStyles
import br.com.terras.app.dsm.ui.component.AiStatusBadge
import br.com.terras.app.dsm.ui.component.DayTradeParamsCard
import br.com.terras.app.dsm.ui.component.DayTradeSetupUiState
import br.com.terras.app.dsm.ui.component.ShareableAiReportData
import br.com.terras.app.dsm.ui.component.aiSheetContentTransitionSpec
import br.com.terras.app.dsm.ui.component.buildTypewriterAnnotatedString
import br.com.terras.app.dsm.ui.component.parseRichInlineMarkdown
import br.com.terras.app.dsm.ui.component.rememberAiCursorAlpha
import br.com.terras.app.dsm.ui.component.rememberCoinInlineContent
import com.bumptech.glide.integration.compose.ExperimentalGlideComposeApi
import com.bumptech.glide.integration.compose.GlideImage
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class, ExperimentalGlideComposeApi::class)
@Composable
fun DetailChartAiSheet(
    coinName: String,
    coinSymbol: String,
    timeframeLabel: String,
    state: AiAnalysisUiState<AiChartAnalysisReport>,
    coinImageUrl: String = "",
    coinIconsBySymbol: Map<String, String> = emptyMap(),
    historyEntries: List<AiChartHistoryEntry> = emptyList(),
    selectedHistoryId: Long? = null,
    followUpTurns: List<AiFollowUpTurn> = emptyList(),
    dayTradeSetupState: DayTradeSetupUiState = DayTradeSetupUiState(),
    macroEnrichmentState: ChartMacroEnrichmentUiState = ChartMacroEnrichmentUiState(),
    activeIndicatorLabels: List<String> = emptyList(),
    onSelectHistory: (Long) -> Unit = {},
    onAskFollowUp: (String) -> Unit = {},
    onEnrichWithMacro: () -> Unit = {},
    onDismissMacroPrompt: () -> Unit = {},
    onOpenDayTradeSetup: () -> Unit = {},
    onDismissDayTradeSetup: () -> Unit = {},
    onDayTradeCapitalChange: (String) -> Unit = {},
    onDayTradeRiskChange: (String) -> Unit = {},
    onSelectDayTradeRiskMode: (Boolean) -> Unit = {},
    onSelectDayTradeDirection: (Boolean) -> Unit = {},
    onSubmitDayTrade: () -> Unit = {},
    onRetry: () -> Unit,
    onDismiss: () -> Unit
) {
    val upperSymbol = coinSymbol.uppercase(Locale.US)
    val rawPhrases = stringArrayResource(R.array.ai_chart_loading_phrases)
    val loadingPhrases = remember(rawPhrases, upperSymbol, timeframeLabel) {
        rawPhrases.map { template ->
            String.format(br.com.terras.app.common.defaultContentLocale(), template, upperSymbol, timeframeLabel)
        }
    }
    val isAnsweringFollowUp = remember(followUpTurns) {
        followUpTurns.any { it.isStreaming }
    }
    val isWaveActive = isAnsweringFollowUp || macroEnrichmentState.isBusy || when (state) {
        is AiAnalysisUiState.Idle,
        is AiAnalysisUiState.Loading,
        is AiAnalysisUiState.Streaming -> true
        is AiAnalysisUiState.Success,
        is AiAnalysisUiState.Error -> false
    }

    val scrollState = rememberScrollState()
    var lastScrollHistoryId by remember { mutableStateOf(selectedHistoryId) }
    var lastScrollTurnCount by remember { mutableStateOf(followUpTurns.size) }
    LaunchedEffect(selectedHistoryId, followUpTurns.size, dayTradeSetupState.isVisible) {
        val historyChanged = selectedHistoryId != lastScrollHistoryId
        val turnAdded = !historyChanged && followUpTurns.size > lastScrollTurnCount
        lastScrollHistoryId = selectedHistoryId
        lastScrollTurnCount = followUpTurns.size
        if (turnAdded || dayTradeSetupState.isVisible) {
            scrollState.animateScrollTo(scrollState.maxValue)
        } else if (historyChanged) {
            scrollState.scrollTo(0)
        }
    }

    val historyChips = remember(historyEntries) {
        historyEntries.map { entry ->
            val entryIndicators = parseIndicatorLabelsFromChartType(entry.chartTypeLabel)
            val compactIndicators = entryIndicators
                .map { it.substringBefore('(').trim() }
                .filter { it.isNotBlank() }
                .joinToString("+")
            val primary = if (compactIndicators.isNotEmpty()) {
                "${formatChartHistoryTime(entry.createdAtMillis)} • ${entry.timeframeLabel} • $compactIndicators"
            } else {
                "${formatChartHistoryTime(entry.createdAtMillis)} • ${entry.timeframeLabel}"
            }
            AiHistoryChipItem(
                id = entry.id,
                primaryLabel = primary,
                secondaryLabel = entry.priceFormatted
            )
        }
    }
    var checkedItemKeys by remember(selectedHistoryId) { mutableStateOf(emptySet<String>()) }
    val followUpUiTurns = remember(followUpTurns) {
        followUpTurns.map { turn ->
            AiFollowUpTurnUi(
                id = turn.id,
                question = turn.question,
                answerMarkdown = turn.answerMarkdown,
                dayTradeVerdict = when (turn.dayTradeVerdict) {
                    AiDayTradeVerdict.PASS -> AiDayTradeVerdictUi.PASS
                    AiDayTradeVerdict.WAIT -> AiDayTradeVerdictUi.WAIT
                    AiDayTradeVerdict.BLOCK -> AiDayTradeVerdictUi.BLOCK
                    null -> null
                },
                groundingSources = turn.groundingSources.map { src ->
                    AiGroundingSourceUi(
                        title = src.title,
                        uri = src.uri,
                        domain = src.domain
                    )
                },
                isStreaming = turn.isStreaming,
                errorMessage = turn.errorMessage
            )
        }
    }

    val selectedEntry = remember(historyEntries, selectedHistoryId) {
        historyEntries.firstOrNull { it.id == selectedHistoryId }
    }
    val displayedTimeframe = selectedEntry?.timeframeLabel ?: timeframeLabel
    val displayedIndicatorLabels = remember(selectedEntry, activeIndicatorLabels) {
        val fromEntry = selectedEntry?.chartTypeLabel?.let { parseIndicatorLabelsFromChartType(it) }.orEmpty()
        if (fromEntry.isNotEmpty()) fromEntry else activeIndicatorLabels
    }

    val sheetTitle = stringResource(R.string.ai_chart_sheet_title)
    val sheetSubtitle = stringResource(
        R.string.ai_chart_sheet_subtitle,
        coinName,
        upperSymbol,
        displayedTimeframe
    )
    val macroBadgeLabel = stringResource(R.string.ai_chart_macro_badge)
    val shareReportData = if (
        state is AiAnalysisUiState.Success &&
        !isAnsweringFollowUp &&
        !macroEnrichmentState.isBusy
    ) {
        val report = state.data
        val biasLabel = when (report.trendBias) {
            AiTrendBias.BULLISH -> stringResource(R.string.ai_chart_bias_bullish)
            AiTrendBias.BEARISH -> stringResource(R.string.ai_chart_bias_bearish)
            AiTrendBias.NEUTRAL -> stringResource(R.string.ai_chart_bias_neutral)
        }
        val savedMeta = state.analyzedAtMillis?.let {
            stringResource(R.string.ai_saved_at_label, formatChartHistoryTime(it))
        }
        val metaLabels = remember(savedMeta, displayedIndicatorLabels, report.isMacroEnriched, macroBadgeLabel) {
            buildList {
                if (report.isMacroEnriched) add(macroBadgeLabel)
                if (!savedMeta.isNullOrBlank()) add(savedMeta)
                addAll(displayedIndicatorLabels)
            }
        }
        ShareableAiReportData(
            sheetTitle = sheetTitle,
            contextSubtitle = sheetSubtitle,
            statusLabel = biasLabel,
            metaLabels = metaLabels,
            headline = report.headline,
            markdown = report.markdown,
            followUpTurns = followUpUiTurns,
            checkedItemKeys = checkedItemKeys,
            fileSlug = "$upperSymbol-$displayedTimeframe"
        )
    } else {
        null
    }

    AiAnalysisBottomSheet(
        title = sheetTitle,
        subtitle = sheetSubtitle,
        onDismiss = onDismiss,
        sheetTestTag = "detail_ai_chart_sheet",
        isWaveActive = isWaveActive,
        scrollState = scrollState,
        shareReportData = shareReportData,
        bottomBar = {
            when (state) {
                is AiAnalysisUiState.Error -> {
                    AiRetryButton(
                        onClick = onRetry,
                        testTag = "detail_ai_chart_retry_button",
                        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp)
                    )
                }
                is AiAnalysisUiState.Success -> {
                    if (!macroEnrichmentState.isBusy) {
                        AiRefreshButton(
                            label = stringResource(R.string.ai_chart_reanalyze_button),
                            onClick = onRetry,
                            testTag = "detail_ai_chart_reanalyze_button",
                            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp)
                        )
                    }
                }
                else -> Unit
            }
        }
    ) { _ ->
        if (historyChips.isNotEmpty()) {
            AiHistoryChipsRow(
                title = stringResource(R.string.ai_chart_history_today, historyChips.size),
                items = historyChips,
                selectedId = selectedHistoryId,
                onSelect = onSelectHistory,
                testTagPrefix = "detail_ai_chart_history"
            )
            Spacer(modifier = Modifier.height(16.dp))
        }

        AnimatedContent(
            targetState = state,
            contentKey = { target ->
                when (target) {
                    is AiAnalysisUiState.Idle,
                    is AiAnalysisUiState.Loading -> "loading"
                    is AiAnalysisUiState.Error -> "error"
                    is AiAnalysisUiState.Streaming,
                    is AiAnalysisUiState.Success -> "report"
                }
            },
            transitionSpec = { aiSheetContentTransitionSpec() },
            label = "detail_chart_ai_sheet_transition"
        ) { currentState ->
            when (currentState) {
                is AiAnalysisUiState.Idle,
                is AiAnalysisUiState.Loading -> {
                    AiAnalysisLoadingContent(phrases = loadingPhrases)
                }
                is AiAnalysisUiState.Error -> {
                    AiAnalysisErrorContent(
                        message = currentState.message,
                        onRetry = onRetry,
                        retryTestTag = "detail_ai_chart_retry_button",
                        modifier = Modifier.padding(horizontal = 20.dp),
                        startDelayEnabled = true,
                        startDelayMs = 0L,
                        showRetryButton = false
                    )
                }
                is AiAnalysisUiState.Streaming,
                is AiAnalysisUiState.Success -> {
                    val report = when (currentState) {
                        is AiAnalysisUiState.Streaming -> currentState.partialData
                        is AiAnalysisUiState.Success -> currentState.data
                        else -> return@AnimatedContent
                    }
                    val isStreaming = currentState is AiAnalysisUiState.Streaming
                    val analyzedAtMillis = (currentState as? AiAnalysisUiState.Success)?.analyzedAtMillis
                    val cursorAlpha = if (isStreaming) rememberAiCursorAlpha() else 0f
                    val singleColor = MaterialTheme.colorScheme.surface
                    val isPortuguese = br.com.terras.app.common.defaultContentLocale().language.equals("pt", ignoreCase = true)

                    val biasLabel = when (report.trendBias) {
                        AiTrendBias.BULLISH -> stringResource(R.string.ai_chart_bias_bullish)
                        AiTrendBias.BEARISH -> stringResource(R.string.ai_chart_bias_bearish)
                        AiTrendBias.NEUTRAL -> stringResource(R.string.ai_chart_bias_neutral)
                    }
                    val avatarSlot: @Composable (String) -> Unit = { symbol ->
                        val normalized = symbol.trim().uppercase(Locale.US)
                        val resolvedUrl = coinIconsBySymbol[normalized]?.takeIf { it.isNotBlank() }
                            ?: if (normalized == upperSymbol) coinImageUrl else ""
                        if (resolvedUrl.isNotBlank()) {
                            GlideImage(
                                model = resolvedUrl,
                                contentDescription = normalized,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.tertiary)
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.secondaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = normalized.take(3).ifBlank { "?" },
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 8.5.sp,
                                        lineHeight = 10.sp
                                    ),
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                    val headlineInlineContent = rememberCoinInlineContent(
                        markdown = report.headline,
                        coinAvatarSlot = avatarSlot
                    )
                    val headlineCodeBg = singleColor.copy(alpha = 0.11f)
                    val styledHeadline = remember(report.headline, headlineCodeBg, singleColor) {
                        parseRichInlineMarkdown(report.headline, headlineCodeBg, singleColor)
                    }

                    val suggestedQuestions = remember(
                        report.suggestedQuestions,
                        followUpTurns,
                        upperSymbol,
                        timeframeLabel,
                        isPortuguese,
                        displayedIndicatorLabels
                    ) {
                        val contentLocale = br.com.terras.app.common.defaultContentLocale()
                        val asked = followUpTurns.map { it.question.trim().lowercase(contentLocale) }.toSet()
                        val latestTurnQuestions = followUpTurns
                            .lastOrNull { !it.isStreaming && it.errorMessage == null && it.suggestedQuestions.isNotEmpty() }
                            ?.suggestedQuestions
                        val base = latestTurnQuestions
                            ?.takeIf { it.isNotEmpty() }
                            ?: report.suggestedQuestions.takeIf { it.isNotEmpty() }
                            ?: defaultChartFollowUpQuestions(
                                symbol = upperSymbol,
                                timeframeLabel = timeframeLabel,
                                isPortuguese = isPortuguese,
                                activeIndicatorLabels = displayedIndicatorLabels
                            )
                        base.filter { it.trim().lowercase(contentLocale) !in asked }.take(3)
                    }

                    val handleAction: (String, String) -> Unit = { label, url ->
                        when (val action = AiMarkdownParser.parseActionLink(label, url)) {
                            is AiMarkdownAction.AskFollowUp -> onAskFollowUp(action.question)
                            is AiMarkdownAction.StartDayTrade -> onOpenDayTradeSetup()
                            else -> Unit
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 108.dp)
                            .padding(horizontal = 20.dp),
                        horizontalAlignment = Alignment.Start,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AiStatusBadge(
                                label = AnnotatedString(biasLabel),
                                containerColor = singleColor.copy(alpha = 0.09f),
                                contentColor = singleColor
                            )
                            if (report.isMacroEnriched) {
                                AiMetaPill(
                                    label = macroBadgeLabel,
                                    highlighted = true
                                )
                            }
                            if (isStreaming) {
                                AiMetaPill(
                                    label = stringResource(R.string.ai_streaming_badge),
                                    highlighted = true
                                )
                            } else if (analyzedAtMillis != null) {
                                AiMetaPill(
                                    label = stringResource(
                                        R.string.ai_saved_at_label,
                                        formatChartHistoryTime(analyzedAtMillis)
                                    )
                                )
                            }
                            displayedIndicatorLabels.forEach { indicatorLabel ->
                                AiMetaPill(label = indicatorLabel)
                            }
                        }

                        if (report.headline.isNotBlank()) {
                            Text(
                                text = buildTypewriterAnnotatedString(
                                    text = styledHeadline,
                                    showCursor = isStreaming && report.markdown.isBlank(),
                                    cursorColor = singleColor,
                                    cursorAlpha = cursorAlpha
                                ),
                                inlineContent = headlineInlineContent,
                                style = AiSheetTextStyles.titleBold,
                                color = singleColor,
                                textAlign = TextAlign.Start,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        if (report.markdown.isNotBlank()) {
                            AiInteractiveMarkdown(
                                markdown = report.markdown,
                                isStreaming = isStreaming,
                                cursorAlpha = cursorAlpha,
                                checkedItemKeys = checkedItemKeys,
                                onToggleChecklistItem = { key ->
                                    checkedItemKeys = if (key in checkedItemKeys) {
                                        checkedItemKeys - key
                                    } else {
                                        checkedItemKeys + key
                                    }
                                },
                                onActionClick = handleAction,
                                coinAvatarSlot = avatarSlot
                            )
                        }

                        if (!isStreaming) {
                            val hasCompletedDayTrade = remember(followUpTurns) {
                                followUpTurns.any {
                                    it.dayTradeVerdict != null && !it.isStreaming && it.errorMessage == null
                                }
                            }
                            val resolvedDayTradePrompt = when {
                                dayTradeSetupState.isVisible || macroEnrichmentState.isBusy -> null
                                hasCompletedDayTrade -> stringResource(R.string.ai_daytrade_reconfigure_prompt)
                                !report.dayTradePrompt.isNullOrBlank() -> report.dayTradePrompt
                                else -> stringResource(
                                    R.string.ai_chart_daytrade_default_prompt,
                                    upperSymbol,
                                    displayedTimeframe
                                )
                            }
                            val resolvedMacroPrompt = if (
                                !report.isMacroEnriched &&
                                !macroEnrichmentState.isPromptDismissed &&
                                !macroEnrichmentState.isBusy
                            ) {
                                stringResource(R.string.ai_chart_macro_suggestion_prompt)
                            } else {
                                null
                            }
                            val resolvedMacroLoadingText = when (macroEnrichmentState.phase) {
                                ChartMacroEnrichmentPhase.FETCHING_DATA -> stringResource(R.string.ai_chart_macro_fetching)
                                ChartMacroEnrichmentPhase.GENERATING -> stringResource(R.string.ai_chart_macro_generating)
                                ChartMacroEnrichmentPhase.IDLE -> null
                            }

                            AiFollowUpSection(
                                turns = followUpUiTurns,
                                suggestedQuestions = suggestedQuestions,
                                isAnswering = isAnsweringFollowUp || macroEnrichmentState.isBusy,
                                onAskQuestion = onAskFollowUp,
                                dayTradePrompt = resolvedDayTradePrompt,
                                onTriggerDayTrade = onOpenDayTradeSetup,
                                dayTradeSetupContent = {
                                    DayTradeParamsCard(
                                        state = dayTradeSetupState,
                                        isSubmitting = isAnsweringFollowUp || macroEnrichmentState.isBusy,
                                        onCapitalChange = onDayTradeCapitalChange,
                                        onRiskChange = onDayTradeRiskChange,
                                        onSelectRiskMode = onSelectDayTradeRiskMode,
                                        onSelectDirection = onSelectDayTradeDirection,
                                        onSubmit = onSubmitDayTrade,
                                        onDismiss = onDismissDayTradeSetup
                                    )
                                },
                                macroAnalysisPrompt = resolvedMacroPrompt,
                                macroAnalysisBadgeLabel = macroBadgeLabel,
                                macroAnalysisErrorText = macroEnrichmentState.errorMessage,
                                streamingStatusText = resolvedMacroLoadingText,
                                onTriggerMacroAnalysis = onEnrichWithMacro,
                                checkedItemKeys = checkedItemKeys,
                                onToggleChecklistItem = { key ->
                                    checkedItemKeys = if (key in checkedItemKeys) {
                                        checkedItemKeys - key
                                    } else {
                                        checkedItemKeys + key
                                    }
                                },
                                onActionClick = handleAction,
                                coinAvatarSlot = avatarSlot
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun parseIndicatorLabelsFromChartType(chartTypeLabel: String): List<String> {
    val openIdx = chartTypeLabel.indexOf('(')
    val closeIdx = chartTypeLabel.lastIndexOf(')')
    if (openIdx < 0 || closeIdx <= openIdx) return emptyList()
    val inside = chartTypeLabel.substring(openIdx + 1, closeIdx).trim()
    if (inside.isEmpty()) return emptyList()
    val result = mutableListOf<String>()
    val current = StringBuilder()
    var depth = 0
    for (ch in inside) {
        when (ch) {
            '(' -> {
                depth++
                current.append(ch)
            }
            ')' -> {
                depth = (depth - 1).coerceAtLeast(0)
                current.append(ch)
            }
            ',' -> {
                if (depth == 0) {
                    val token = current.toString().trim()
                    if (token.isNotEmpty()) result += token
                    current.clear()
                } else {
                    current.append(ch)
                }
            }
            else -> current.append(ch)
        }
    }
    val tail = current.toString().trim()
    if (tail.isNotEmpty()) result += tail
    return result
}

private fun defaultChartFollowUpQuestions(
    symbol: String,
    timeframeLabel: String,
    isPortuguese: Boolean,
    activeIndicatorLabels: List<String> = emptyList()
): List<String> {
    val indicatorJoin = activeIndicatorLabels.joinToString(", ")
    return if (isPortuguese) {
        if (indicatorJoin.isNotBlank()) {
            listOf(
                "Como a confluência de $indicatorJoin influencia o próximo movimento de $symbol?",
                "O que invalidaria o cenário atual de $symbol no período $timeframeLabel?",
                "Quais níveis de suporte e resistência merecem mais atenção agora?"
            )
        } else {
            listOf(
                "O que invalidaria o cenário atual de $symbol no período $timeframeLabel?",
                "Como o volume e a volatilidade recente afetam os suportes de $symbol?",
                "Quais níveis de preço merecem mais atenção nas próximas sessões?"
            )
        }
    } else {
        if (indicatorJoin.isNotBlank()) {
            listOf(
                "How does the confluence of $indicatorJoin impact the next move for $symbol?",
                "What would invalidate the current $symbol setup on the $timeframeLabel timeframe?",
                "Which key support and resistance levels deserve closest watch now?"
            )
        } else {
            listOf(
                "What would invalidate the current $symbol setup on the $timeframeLabel timeframe?",
                "How do recent volume and volatility affect $symbol support zones?",
                "Which key price levels deserve closest watch over the next sessions?"
            )
        }
    }
}

private fun formatChartHistoryTime(millis: Long): String {
    val formatter = DateTimeFormatter.ofPattern("HH:mm", br.com.terras.app.common.defaultContentLocale())
    return Instant.ofEpochMilli(millis)
        .atZone(ZoneId.systemDefault())
        .format(formatter)
}
