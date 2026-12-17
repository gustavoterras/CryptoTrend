package br.com.terras.app.portfolio.presentation

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import br.com.terras.app.common.ai.AiAnalysisUiState
import br.com.terras.app.common.ai.AiFollowUpTurn
import br.com.terras.app.common.ai.AiMarkdownAction
import br.com.terras.app.common.ai.AiMarkdownParser
import br.com.terras.app.common.ai.AiPortfolioAnalysisReport
import br.com.terras.app.common.ai.AiPortfolioHealth
import br.com.terras.app.common.ai.AiPortfolioHistoryEntry
import br.com.terras.app.cryptotrend.core.dsm.R
import br.com.terras.app.dsm.ui.component.AiAnalysisBottomSheet
import br.com.terras.app.dsm.ui.component.AiAnalysisErrorContent
import br.com.terras.app.dsm.ui.component.AiAnalysisLoadingContent
import br.com.terras.app.dsm.ui.component.AiFollowUpSection
import br.com.terras.app.dsm.ui.component.AiFollowUpTurnUi
import br.com.terras.app.dsm.ui.component.AiHistoryChipItem
import br.com.terras.app.dsm.ui.component.AiHistoryChipsRow
import br.com.terras.app.dsm.ui.component.AiInteractiveMarkdown
import br.com.terras.app.dsm.ui.component.AiRefreshButton
import br.com.terras.app.dsm.ui.component.AiRetryButton
import br.com.terras.app.dsm.ui.component.ShareableAiReportData
import br.com.terras.app.dsm.ui.component.aiSheetContentTransitionSpec
import br.com.terras.app.dsm.ui.component.rememberAiCursorAlpha
import br.com.terras.app.portfolio.domain.PortfolioAiInsightsEnricher
import br.com.terras.app.portfolio.domain.model.PortfolioHoldingVO
import br.com.terras.app.portfolio.domain.model.SelectableCoinVO
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun PortfolioAiAnalysisSheet(
    assetCount: Int,
    totalBalanceFormatted: String,
    state: AiAnalysisUiState<AiPortfolioAnalysisReport>,
    holdings: List<PortfolioHoldingVO> = emptyList(),
    coinIconsBySymbol: Map<String, String> = emptyMap(),
    historyEntries: List<AiPortfolioHistoryEntry> = emptyList(),
    selectedHistoryId: Long? = null,
    followUpTurns: List<AiFollowUpTurn> = emptyList(),
    isPrivacyMode: Boolean = false,
    onSelectHistory: (Long) -> Unit = {},
    onAskFollowUp: (String) -> Unit = {},
    onOpenCoinDetail: (String) -> Unit = {},
    onOpenTransaction: (SelectableCoinVO?) -> Unit = {},
    onRetry: () -> Unit,
    onDismiss: () -> Unit
) {
    val loadingPhrases = stringArrayResource(R.array.ai_portfolio_loading_phrases).toList()
    val isAnsweringFollowUp = remember(followUpTurns) {
        followUpTurns.any { it.isStreaming }
    }
    val isWaveActive = isAnsweringFollowUp || when (state) {
        is AiAnalysisUiState.Idle,
        is AiAnalysisUiState.Loading,
        is AiAnalysisUiState.Streaming -> true
        is AiAnalysisUiState.Success,
        is AiAnalysisUiState.Error -> false
    }

    val scrollState = rememberScrollState()
    var lastScrollHistoryId by remember { mutableStateOf(selectedHistoryId) }
    var lastScrollTurnCount by remember { mutableStateOf(followUpTurns.size) }
    LaunchedEffect(selectedHistoryId, followUpTurns.size) {
        val historyChanged = selectedHistoryId != lastScrollHistoryId
        val turnAdded = !historyChanged && followUpTurns.size > lastScrollTurnCount
        lastScrollHistoryId = selectedHistoryId
        lastScrollTurnCount = followUpTurns.size
        if (turnAdded) {
            scrollState.animateScrollTo(scrollState.maxValue)
        } else if (historyChanged) {
            scrollState.scrollTo(0)
        }
    }

    val historyChips = remember(historyEntries, isPrivacyMode) {
        historyEntries.map { entry ->
            AiHistoryChipItem(
                id = entry.id,
                primaryLabel = formatPortfolioHistoryDate(entry.createdAtMillis),
                secondaryLabel = if (isPrivacyMode) "••••••" else entry.totalBalanceFormatted
            )
        }
    }

    var selectedTab by remember(selectedHistoryId) { mutableStateOf(PortfolioAiTab.ANALYSIS) }
    var checkedItemKeys by remember(selectedHistoryId) { mutableStateOf(emptySet<String>()) }
    var enabledSimTargetKeys by remember(selectedHistoryId) { mutableStateOf<Set<String>?>(null) }

    val holdingsBySymbol = remember(holdings) {
        holdings.associateBy { it.symbol.trim().uppercase(Locale.US) }
    }
    val followUpUiTurns = remember(followUpTurns) {
        followUpTurns.map { turn ->
            AiFollowUpTurnUi(
                id = turn.id,
                question = turn.question,
                answerMarkdown = turn.answerMarkdown,
                isStreaming = turn.isStreaming,
                errorMessage = turn.errorMessage
            )
        }
    }

    val sheetTitle = stringResource(R.string.ai_portfolio_sheet_title)
    val sheetSubtitle = stringResource(
        R.string.ai_portfolio_sheet_subtitle,
        assetCount,
        totalBalanceFormatted
    )
    val shareReportData = if (state is AiAnalysisUiState.Success && !isAnsweringFollowUp) {
        val report = state.data
        val displayScores = remember(report, holdings) {
            PortfolioAiInsightsEnricher.resolveDisplayScores(report, holdings)
        }
        val healthLabel = when (report.healthRating) {
            AiPortfolioHealth.STRONG -> stringResource(R.string.ai_portfolio_health_strong)
            AiPortfolioHealth.BALANCED -> stringResource(R.string.ai_portfolio_health_balanced)
            AiPortfolioHealth.CONCENTRATED -> stringResource(R.string.ai_portfolio_health_concentrated)
            AiPortfolioHealth.HIGH_RISK -> stringResource(R.string.ai_portfolio_health_high_risk)
        }
        val healthScoreMeta = "${stringResource(R.string.ai_portfolio_score_label)}: ${displayScores.healthScore}/100"
        val divScoreMeta = "${stringResource(R.string.ai_portfolio_score_diversification)}: ${displayScores.diversificationScore}/100"
        val riskScoreMeta = "${stringResource(R.string.ai_portfolio_score_risk)}: ${displayScores.riskScore}/100"
        val savedMeta = state.analyzedAtMillis?.let {
            stringResource(R.string.ai_saved_at_label, formatPortfolioHistoryDate(it))
        }
        ShareableAiReportData(
            sheetTitle = sheetTitle,
            contextSubtitle = sheetSubtitle,
            statusLabel = healthLabel,
            metaLabels = buildList {
                add(healthScoreMeta)
                add(divScoreMeta)
                add(riskScoreMeta)
                if (!savedMeta.isNullOrBlank()) add(savedMeta)
            },
            headline = report.headline,
            markdown = report.markdown,
            followUpTurns = followUpUiTurns,
            checkedItemKeys = checkedItemKeys,
            fileSlug = "portfolio-ai"
        )
    } else {
        null
    }

    AiAnalysisBottomSheet(
        title = sheetTitle,
        subtitle = sheetSubtitle,
        onDismiss = onDismiss,
        sheetTestTag = "portfolio_ai_sheet",
        isWaveActive = isWaveActive,
        scrollState = scrollState,
        shareReportData = shareReportData,
        bottomBar = {
            when (state) {
                is AiAnalysisUiState.Error -> {
                    AiRetryButton(
                        onClick = onRetry,
                        testTag = "portfolio_ai_retry_button",
                        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp)
                    )
                }
                is AiAnalysisUiState.Success -> {
                    AiRefreshButton(
                        label = stringResource(R.string.ai_portfolio_new_analysis),
                        onClick = onRetry,
                        testTag = "portfolio_ai_reanalyze_button",
                        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp)
                    )
                }
                else -> Unit
            }
        }
    ) { _ ->
        if (historyChips.isNotEmpty()) {
            AiHistoryChipsRow(
                title = stringResource(R.string.ai_portfolio_history_title, historyChips.size),
                items = historyChips,
                selectedId = selectedHistoryId,
                onSelect = onSelectHistory,
                testTagPrefix = "portfolio_ai_history"
            )
            Spacer(modifier = Modifier.height(14.dp))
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
            label = "portfolio_ai_sheet_transition"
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
                        retryTestTag = "portfolio_ai_retry_button",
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
                    val isPortuguese = br.com.terras.app.common.defaultContentLocale().language.equals("pt", ignoreCase = true)
                    val displayScores = remember(report, holdings) {
                        PortfolioAiInsightsEnricher.resolveDisplayScores(report, holdings)
                    }
                    val combinedMarkdownForSim = remember(report.markdown, followUpTurns) {
                        buildString {
                            append(report.markdown)
                            followUpTurns.forEach { turn ->
                                if (turn.answerMarkdown.isNotBlank()) {
                                    append('\n')
                                    append(turn.answerMarkdown)
                                }
                            }
                        }
                    }
                    val simTargets = remember(combinedMarkdownForSim, holdings, isPortuguese) {
                        PortfolioAiInsightsEnricher.extractSimulationTargets(
                            markdown = combinedMarkdownForSim,
                            holdings = holdings,
                            isPortuguese = isPortuguese
                        )
                    }
                    val resolvedEnabledKeys = enabledSimTargetKeys ?: remember(simTargets) {
                        simTargets.map { it.targetKey }.toSet()
                    }
                    val activeSimUrls = remember(simTargets, resolvedEnabledKeys) {
                        simTargets
                            .filter { it.targetKey in resolvedEnabledKeys }
                            .map { "app://simulate/${it.symbol}/${it.targetPercent.toInt()}" }
                            .toSet()
                    }

                    val suggestedQuestions = remember(
                        report.suggestedQuestions,
                        followUpTurns,
                        holdings,
                        isPortuguese
                    ) {
                        val contentLocale = br.com.terras.app.common.defaultContentLocale()
                        val asked = followUpTurns.map { it.question.trim().lowercase(contentLocale) }.toSet()
                        val latestTurnQuestions = followUpTurns
                            .lastOrNull { !it.isStreaming && it.errorMessage == null && it.suggestedQuestions.isNotEmpty() }
                            ?.suggestedQuestions
                        val base = latestTurnQuestions
                            ?.takeIf { it.isNotEmpty() }
                            ?: report.suggestedQuestions.takeIf { it.isNotEmpty() }
                            ?: defaultPortfolioFollowUpQuestions(holdings, isPortuguese)
                        base.filter { it.trim().lowercase(contentLocale) !in asked }.take(3)
                    }

                    val handleAction: (String, String) -> Unit = { label, url ->
                        when (val action = AiMarkdownParser.parseActionLink(label, url)) {
                            is AiMarkdownAction.OpenChart -> {
                                val holding = holdingsBySymbol[action.symbol]
                                if (holding != null) {
                                    onDismiss()
                                    onOpenCoinDetail(holding.coinId)
                                }
                            }
                            is AiMarkdownAction.OpenTrade -> {
                                val holding = action.symbol?.let { holdingsBySymbol[it] }
                                val prefilled = holding?.let {
                                    SelectableCoinVO(
                                        id = it.coinId,
                                        symbol = it.symbol,
                                        name = it.name,
                                        imageUrl = it.imageUrl,
                                        currentPrice = it.currentPrice
                                    )
                                }
                                onDismiss()
                                onOpenTransaction(prefilled)
                            }
                            is AiMarkdownAction.SimulateRebalance -> {
                                enabledSimTargetKeys = setOf(action.targetKey)
                                selectedTab = PortfolioAiTab.SIMULATOR
                            }
                            is AiMarkdownAction.AskFollowUp -> {
                                onAskFollowUp(action.question)
                            }
                            is AiMarkdownAction.StartDayTrade,
                            null -> Unit
                        }
                    }

                    val avatarSlot: @Composable (String) -> Unit = { symbol ->
                        val normalized = symbol.trim().uppercase(Locale.US)
                        val holding = holdingsBySymbol[normalized]
                        val resolvedImageUrl = holding?.imageUrl?.takeIf { it.isNotBlank() }
                            ?: coinIconsBySymbol[normalized].orEmpty()
                        CoinAvatar(
                            imageUrl = resolvedImageUrl,
                            symbol = normalized,
                            sizeDp = 20
                        )
                    }

                    val analyzedAtMillis = (currentState as? AiAnalysisUiState.Success)?.analyzedAtMillis
                    val savedLabel = analyzedAtMillis?.let {
                        stringResource(R.string.ai_saved_at_label, formatPortfolioHistoryDate(it))
                    }
                    val cursorAlpha = if (isStreaming) rememberAiCursorAlpha() else 0f
                    val healthLabel = when (report.healthRating) {
                        AiPortfolioHealth.STRONG ->
                            stringResource(R.string.ai_portfolio_health_strong)
                        AiPortfolioHealth.BALANCED ->
                            stringResource(R.string.ai_portfolio_health_balanced)
                        AiPortfolioHealth.CONCENTRATED ->
                            stringResource(R.string.ai_portfolio_health_concentrated)
                        AiPortfolioHealth.HIGH_RISK ->
                            stringResource(R.string.ai_portfolio_health_high_risk)
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 108.dp)
                            .padding(horizontal = 20.dp),
                        horizontalAlignment = Alignment.Start,
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        PortfolioAiHeroCard(
                            headline = report.headline,
                            scores = displayScores,
                            healthLabel = healthLabel,
                            isStreaming = isStreaming,
                            savedDateLabel = savedLabel,
                            showHeadlineCursor = isStreaming && report.markdown.isBlank(),
                            cursorAlpha = cursorAlpha,
                            coinAvatarSlot = avatarSlot
                        )

                        if (!isStreaming && holdings.isNotEmpty()) {
                            PortfolioAiModeTabs(
                                selectedTab = selectedTab,
                                simulatorCount = simTargets.size,
                                onSelectTab = { selectedTab = it }
                            )
                        }

                        val effectiveTab = if (isStreaming || holdings.isEmpty()) {
                            PortfolioAiTab.ANALYSIS
                        } else {
                            selectedTab
                        }

                        when (effectiveTab) {
                            PortfolioAiTab.ANALYSIS -> {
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
                                        activeActionUrls = activeSimUrls,
                                        onActionClick = handleAction,
                                        coinAvatarSlot = avatarSlot
                                    )
                                }

                                if (!isStreaming) {
                                    AiFollowUpSection(
                                        turns = followUpUiTurns,
                                        suggestedQuestions = suggestedQuestions,
                                        isAnswering = isAnsweringFollowUp,
                                        onAskQuestion = onAskFollowUp,
                                        checkedItemKeys = checkedItemKeys,
                                        onToggleChecklistItem = { key ->
                                            checkedItemKeys = if (key in checkedItemKeys) {
                                                checkedItemKeys - key
                                            } else {
                                                checkedItemKeys + key
                                            }
                                        },
                                        activeActionUrls = activeSimUrls,
                                        onActionClick = handleAction,
                                        coinAvatarSlot = avatarSlot
                                    )
                                }
                            }

                            PortfolioAiTab.SIMULATOR -> {
                                PortfolioAiSimulatorSection(
                                    targets = simTargets,
                                    enabledTargetKeys = resolvedEnabledKeys,
                                    onToggleTarget = { key ->
                                        enabledSimTargetKeys = if (key in resolvedEnabledKeys) {
                                            resolvedEnabledKeys - key
                                        } else {
                                            resolvedEnabledKeys + key
                                        }
                                    },
                                    holdings = holdings,
                                    coinIconsBySymbol = coinIconsBySymbol,
                                    onApplyTransaction = { coin ->
                                        onDismiss()
                                        onOpenTransaction(coin)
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

private fun defaultPortfolioFollowUpQuestions(
    holdings: List<PortfolioHoldingVO>,
    isPortuguese: Boolean
): List<String> {
    val topSymbol = holdings.maxByOrNull { it.allocationPercentage }?.symbol?.uppercase(Locale.US)
    return if (isPortuguese) {
        buildList {
            if (topSymbol != null) {
                add("Como reduzir a concentração em $topSymbol de forma gradual?")
            } else {
                add("Como montar uma alocação equilibrada a partir de agora?")
            }
            add("Onde faria mais sentido direcionar o próximo aporte mensal?")
            add("Qual o maior risco da minha carteira se o mercado cair 20%?")
        }
    } else {
        buildList {
            if (topSymbol != null) {
                add("How can I reduce concentration in $topSymbol gradually?")
            } else {
                add("How should I structure a balanced allocation from here?")
            }
            add("Where would my next monthly contribution improve balance the most?")
            add("What is my portfolio's biggest risk in a 20% market drawdown?")
        }
    }
}

private fun formatPortfolioHistoryDate(millis: Long): String {
    val formatter = DateTimeFormatter.ofPattern("dd/MM HH:mm", br.com.terras.app.common.defaultContentLocale())
    return Instant.ofEpochMilli(millis)
        .atZone(ZoneId.systemDefault())
        .format(formatter)
}
