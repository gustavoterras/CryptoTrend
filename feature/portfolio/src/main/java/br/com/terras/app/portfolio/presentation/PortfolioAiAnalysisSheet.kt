package br.com.terras.app.portfolio.presentation

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import br.com.terras.app.common.ai.AiAnalysisUiState
import br.com.terras.app.common.ai.AiPortfolioAnalysisReport
import br.com.terras.app.common.ai.AiPortfolioHealth
import br.com.terras.app.cryptotrend.core.dsm.R
import br.com.terras.app.dsm.ui.component.AiAnalysisBottomSheet
import br.com.terras.app.dsm.ui.component.AiAnalysisErrorContent
import br.com.terras.app.dsm.ui.component.AiAnalysisLoadingContent
import br.com.terras.app.dsm.ui.component.AiBulletSection
import br.com.terras.app.dsm.ui.component.AiRefreshButton
import br.com.terras.app.dsm.ui.component.AiRetryButton
import br.com.terras.app.dsm.ui.component.AiSheetTextStyles
import br.com.terras.app.dsm.ui.component.AiStatusBadge
import br.com.terras.app.dsm.ui.component.aiSheetContentTransitionSpec
import br.com.terras.app.dsm.ui.component.buildTypewriterAnnotatedString
import br.com.terras.app.dsm.ui.component.rememberAiCursorAlpha
import br.com.terras.app.dsm.ui.component.rememberSequentialTypewriter

@Composable
fun PortfolioAiAnalysisSheet(
    assetCount: Int,
    totalBalanceFormatted: String,
    state: AiAnalysisUiState<AiPortfolioAnalysisReport>,
    onRetry: () -> Unit,
    onDismiss: () -> Unit
) {
    val loadingPhrases = stringArrayResource(R.array.ai_portfolio_loading_phrases).toList()
    var isResultTypingComplete by remember(state) { mutableStateOf(false) }
    val isWaveActive = when (state) {
        is AiAnalysisUiState.Idle,
        is AiAnalysisUiState.Loading -> true
        is AiAnalysisUiState.Success -> !isResultTypingComplete
        is AiAnalysisUiState.Error -> false
    }

    AiAnalysisBottomSheet(
        title = stringResource(R.string.ai_portfolio_sheet_title),
        subtitle = stringResource(
            R.string.ai_portfolio_sheet_subtitle,
            assetCount,
            totalBalanceFormatted
        ),
        onDismiss = onDismiss,
        sheetTestTag = "portfolio_ai_sheet",
        isWaveActive = isWaveActive,
        bottomBar = {
            when (state) {
                is AiAnalysisUiState.Error -> {
                    AiRetryButton(
                        onClick = onRetry,
                        testTag = "portfolio_ai_retry_button",
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                    )
                }
                is AiAnalysisUiState.Success -> {
                    AnimatedVisibility(
                        visible = isResultTypingComplete,
                        enter = fadeIn(tween(durationMillis = 480, easing = FastOutSlowInEasing))
                    ) {
                        AiRefreshButton(
                            label = stringResource(R.string.ai_reanalyze),
                            onClick = onRetry,
                            testTag = "portfolio_ai_reanalyze_button",
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                        )
                    }
                }
                else -> Unit
            }
        }
    ) { isHeaderComplete ->
        AnimatedContent(
            targetState = state,
            contentKey = { target ->
                when (target) {
                    is AiAnalysisUiState.Idle,
                    is AiAnalysisUiState.Loading -> "loading"
                    is AiAnalysisUiState.Error -> "error"
                    is AiAnalysisUiState.Success -> "success"
                }
            },
            transitionSpec = { aiSheetContentTransitionSpec() },
            label = "portfolio_ai_sheet_transition"
        ) { currentState ->
            when (currentState) {
                is AiAnalysisUiState.Idle,
                is AiAnalysisUiState.Loading -> {
                    if (isHeaderComplete) {
                        AiAnalysisLoadingContent(phrases = loadingPhrases)
                    }
                }
                is AiAnalysisUiState.Error -> {
                    AiAnalysisErrorContent(
                        message = currentState.message,
                        onRetry = onRetry,
                        retryTestTag = "portfolio_ai_retry_button",
                        modifier = Modifier.padding(horizontal = 20.dp),
                        startDelayEnabled = isHeaderComplete,
                        showRetryButton = false
                    )
                }
                is AiAnalysisUiState.Success -> {
                    val report = currentState.data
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

                    val strengthsTitle = if (report.strengths.isNotEmpty()) {
                        stringResource(R.string.ai_portfolio_strengths)
                    } else {
                        ""
                    }
                    val risksTitle = if (report.risksAndConcentration.isNotEmpty()) {
                        stringResource(R.string.ai_portfolio_risks)
                    } else {
                        ""
                    }
                    val ideasTitle = if (report.actionableIdeas.isNotEmpty()) {
                        stringResource(R.string.ai_portfolio_ideas)
                    } else {
                        ""
                    }

                    val strengthTitleIdx = 3
                    val strengthStart = 4
                    val riskTitleIdx = strengthStart + report.strengths.size
                    val riskStart = riskTitleIdx + 1
                    val ideaTitleIdx = riskStart + report.risksAndConcentration.size
                    val ideaStart = ideaTitleIdx + 1
                    val disclaimerIndex = ideaStart + report.actionableIdeas.size

                    val segments = remember(
                        report,
                        healthLabel,
                        strengthsTitle,
                        risksTitle,
                        ideasTitle
                    ) {
                        buildList {
                            add(healthLabel)
                            add(report.headline)
                            add(report.summary)
                            add(strengthsTitle)
                            addAll(report.strengths)
                            add(risksTitle)
                            addAll(report.risksAndConcentration)
                            add(ideasTitle)
                            addAll(report.actionableIdeas)
                            add(report.disclaimer)
                        }
                    }
                    val typewriter = rememberSequentialTypewriter(
                        key = report,
                        segments = segments,
                        charsPerTick = 8,
                        tickDelayMs = 6L,
                        startDelayMs = 420L,
                        enabled = isHeaderComplete,
                        onCompletedChange = { isResultTypingComplete = it }
                    )
                    val cursorAlpha = rememberAiCursorAlpha()
                    val singleColor = MaterialTheme.colorScheme.surface

                    val visibleStrengths = remember(typewriter) {
                        report.strengths.indices
                            .filter { typewriter.isStarted(strengthStart + it) }
                            .map { typewriter.visibleStyledText(strengthStart + it) }
                    }
                    val activeStrengthIndex = report.strengths.indices
                        .indexOfFirst { typewriter.isActivelyTyping(strengthStart + it) }

                    val visibleRisks = remember(typewriter) {
                        report.risksAndConcentration.indices
                            .filter { typewriter.isStarted(riskStart + it) }
                            .map { typewriter.visibleStyledText(riskStart + it) }
                    }
                    val activeRiskIndex = report.risksAndConcentration.indices
                        .indexOfFirst { typewriter.isActivelyTyping(riskStart + it) }

                    val visibleIdeas = remember(typewriter) {
                        report.actionableIdeas.indices
                            .filter { typewriter.isStarted(ideaStart + it) }
                            .map { typewriter.visibleStyledText(ideaStart + it) }
                    }
                    val activeIdeaIndex = report.actionableIdeas.indices
                        .indexOfFirst { typewriter.isActivelyTyping(ideaStart + it) }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 108.dp)
                            .padding(horizontal = 20.dp),
                        horizontalAlignment = Alignment.Start,
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        if (isHeaderComplete && typewriter.isStarted(0)) {
                            AiStatusBadge(
                                label = typewriter.visibleStyledText(0),
                                containerColor = singleColor.copy(alpha = 0.09f),
                                contentColor = singleColor,
                                showCursor = typewriter.isActivelyTyping(0),
                                cursorAlpha = cursorAlpha
                            )
                        }

                        if (typewriter.isStarted(1)) {
                            Text(
                                text = buildTypewriterAnnotatedString(
                                    text = typewriter.visibleStyledText(1),
                                    showCursor = typewriter.isActivelyTyping(1),
                                    cursorColor = singleColor,
                                    cursorAlpha = cursorAlpha
                                ),
                                style = AiSheetTextStyles.titleBold,
                                color = singleColor,
                                textAlign = TextAlign.Start,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        if (typewriter.isStarted(2)) {
                            Text(
                                text = buildTypewriterAnnotatedString(
                                    text = typewriter.visibleStyledText(2),
                                    showCursor = typewriter.isActivelyTyping(2),
                                    cursorColor = singleColor,
                                    cursorAlpha = cursorAlpha
                                ),
                                style = AiSheetTextStyles.normal,
                                color = singleColor.copy(alpha = 0.88f),
                                textAlign = TextAlign.Start,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        if (report.strengths.isNotEmpty() && typewriter.isStarted(strengthTitleIdx)) {
                            AiBulletSection(
                                title = typewriter.visibleStyledText(strengthTitleIdx),
                                items = visibleStrengths,
                                bulletColor = singleColor,
                                isTitleActivelyTyping = typewriter.isActivelyTyping(strengthTitleIdx),
                                activeItemIndex = activeStrengthIndex,
                                cursorAlpha = cursorAlpha,
                                cursorColor = singleColor
                            )
                        }

                        if (report.risksAndConcentration.isNotEmpty() && typewriter.isStarted(riskTitleIdx)) {
                            AiBulletSection(
                                title = typewriter.visibleStyledText(riskTitleIdx),
                                items = visibleRisks,
                                bulletColor = singleColor,
                                isTitleActivelyTyping = typewriter.isActivelyTyping(riskTitleIdx),
                                activeItemIndex = activeRiskIndex,
                                cursorAlpha = cursorAlpha,
                                cursorColor = singleColor
                            )
                        }

                        if (report.actionableIdeas.isNotEmpty() && typewriter.isStarted(ideaTitleIdx)) {
                            AiBulletSection(
                                title = typewriter.visibleStyledText(ideaTitleIdx),
                                items = visibleIdeas,
                                bulletColor = singleColor,
                                isTitleActivelyTyping = typewriter.isActivelyTyping(ideaTitleIdx),
                                activeItemIndex = activeIdeaIndex,
                                cursorAlpha = cursorAlpha,
                                cursorColor = singleColor
                            )
                        }

                        if (typewriter.isStarted(disclaimerIndex)) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = singleColor.copy(alpha = 0.06f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = buildTypewriterAnnotatedString(
                                        text = typewriter.visibleStyledText(disclaimerIndex),
                                        showCursor = typewriter.isActivelyTyping(disclaimerIndex),
                                        cursorColor = singleColor,
                                        cursorAlpha = cursorAlpha
                                    ),
                                    style = AiSheetTextStyles.normalItalic,
                                    color = singleColor.copy(alpha = 0.78f),
                                    textAlign = TextAlign.Start,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 14.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
