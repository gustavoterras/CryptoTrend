package br.com.terras.app.coins.detail.presentation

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
import br.com.terras.app.common.ai.AiChartAnalysisReport
import br.com.terras.app.common.ai.AiTrendBias
import br.com.terras.app.cryptotrend.core.dsm.R
import br.com.terras.app.dsm.ui.component.AiAnalysisBottomSheet
import br.com.terras.app.dsm.ui.component.AiAnalysisErrorContent
import br.com.terras.app.dsm.ui.component.AiAnalysisLoadingContent
import br.com.terras.app.dsm.ui.component.AiBulletSection
import br.com.terras.app.dsm.ui.component.AiPriceLevelsCard
import br.com.terras.app.dsm.ui.component.AiRefreshButton
import br.com.terras.app.dsm.ui.component.AiRetryButton
import br.com.terras.app.dsm.ui.component.AiSheetTextStyles
import br.com.terras.app.dsm.ui.component.AiStatusBadge
import br.com.terras.app.dsm.ui.component.aiSheetContentTransitionSpec
import br.com.terras.app.dsm.ui.component.buildTypewriterAnnotatedString
import br.com.terras.app.dsm.ui.component.rememberAiCursorAlpha
import br.com.terras.app.dsm.ui.component.rememberSequentialTypewriter
import java.util.Locale

@Composable
fun DetailChartAiSheet(
    coinName: String,
    coinSymbol: String,
    timeframeLabel: String,
    state: AiAnalysisUiState<AiChartAnalysisReport>,
    onRetry: () -> Unit,
    onDismiss: () -> Unit
) {
    val upperSymbol = coinSymbol.uppercase(Locale.US)
    val rawPhrases = stringArrayResource(R.array.ai_chart_loading_phrases)
    val loadingPhrases = remember(rawPhrases, upperSymbol, timeframeLabel) {
        rawPhrases.map { template ->
            String.format(Locale.getDefault(), template, upperSymbol, timeframeLabel)
        }
    }
    var isResultTypingComplete by remember(state) { mutableStateOf(false) }
    val isWaveActive = when (state) {
        is AiAnalysisUiState.Idle,
        is AiAnalysisUiState.Loading -> true
        is AiAnalysisUiState.Success -> !isResultTypingComplete
        is AiAnalysisUiState.Error -> false
    }

    AiAnalysisBottomSheet(
        title = stringResource(R.string.ai_chart_sheet_title),
        subtitle = stringResource(
            R.string.ai_chart_sheet_subtitle,
            coinName,
            upperSymbol,
            timeframeLabel
        ),
        onDismiss = onDismiss,
        sheetTestTag = "detail_ai_chart_sheet",
        isWaveActive = isWaveActive,
        bottomBar = {
            when (state) {
                is AiAnalysisUiState.Error -> {
                    AiRetryButton(
                        onClick = onRetry,
                        testTag = "detail_ai_chart_retry_button",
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
                            testTag = "detail_ai_chart_reanalyze_button",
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
            label = "detail_chart_ai_sheet_transition"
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
                        retryTestTag = "detail_ai_chart_retry_button",
                        modifier = Modifier.padding(horizontal = 20.dp),
                        startDelayEnabled = isHeaderComplete,
                        showRetryButton = false
                    )
                }
                is AiAnalysisUiState.Success -> {
                    val report = currentState.data
                    val biasLabel = when (report.trendBias) {
                        AiTrendBias.BULLISH -> stringResource(R.string.ai_chart_bias_bullish)
                        AiTrendBias.BEARISH -> stringResource(R.string.ai_chart_bias_bearish)
                        AiTrendBias.NEUTRAL -> stringResource(R.string.ai_chart_bias_neutral)
                    }

                    val supportTitle = if (report.supportLevels.isNotEmpty()) {
                        stringResource(R.string.ai_chart_support_levels)
                    } else {
                        ""
                    }
                    val resistanceTitle = if (report.resistanceLevels.isNotEmpty()) {
                        stringResource(R.string.ai_chart_resistance_levels)
                    } else {
                        ""
                    }
                    val observationsTitle = if (report.keyObservations.isNotEmpty()) {
                        stringResource(R.string.ai_chart_observations)
                    } else {
                        ""
                    }
                    val riskNoteTitle = stringResource(R.string.ai_chart_risk_note)

                    val supportTitleIdx = 3
                    val supportStart = 4
                    val resistanceTitleIdx = supportStart + report.supportLevels.size
                    val resistanceStart = resistanceTitleIdx + 1
                    val observationTitleIdx = resistanceStart + report.resistanceLevels.size
                    val observationStart = observationTitleIdx + 1
                    val riskNoteTitleIdx = observationStart + report.keyObservations.size
                    val riskNoteIndex = riskNoteTitleIdx + 1

                    val segments = remember(
                        report,
                        biasLabel,
                        supportTitle,
                        resistanceTitle,
                        observationsTitle,
                        riskNoteTitle
                    ) {
                        buildList {
                            add(biasLabel)
                            add(report.headline)
                            add(report.summary)
                            add(supportTitle)
                            addAll(report.supportLevels)
                            add(resistanceTitle)
                            addAll(report.resistanceLevels)
                            add(observationsTitle)
                            addAll(report.keyObservations)
                            add(riskNoteTitle)
                            add(report.riskNote)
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

                    val visibleSupports = remember(typewriter) {
                        report.supportLevels.indices
                            .filter { typewriter.isStarted(supportStart + it) }
                            .map { typewriter.visibleStyledText(supportStart + it) }
                    }
                    val activeSupportIndex = report.supportLevels.indices
                        .indexOfFirst { typewriter.isActivelyTyping(supportStart + it) }

                    val visibleResistances = remember(typewriter) {
                        report.resistanceLevels.indices
                            .filter { typewriter.isStarted(resistanceStart + it) }
                            .map { typewriter.visibleStyledText(resistanceStart + it) }
                    }
                    val activeResistanceIndex = report.resistanceLevels.indices
                        .indexOfFirst { typewriter.isActivelyTyping(resistanceStart + it) }

                    val visibleObservations = remember(typewriter) {
                        report.keyObservations.indices
                            .filter { typewriter.isStarted(observationStart + it) }
                            .map { typewriter.visibleStyledText(observationStart + it) }
                    }
                    val activeObservationIndex = report.keyObservations.indices
                        .indexOfFirst { typewriter.isActivelyTyping(observationStart + it) }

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

                        if (report.supportLevels.isNotEmpty() && typewriter.isStarted(supportTitleIdx)) {
                            AiPriceLevelsCard(
                                title = typewriter.visibleStyledText(supportTitleIdx),
                                levels = visibleSupports,
                                accentColor = singleColor,
                                isTitleActivelyTyping = typewriter.isActivelyTyping(supportTitleIdx),
                                activeLevelIndex = activeSupportIndex,
                                cursorAlpha = cursorAlpha,
                                cursorColor = singleColor
                            )
                        }

                        if (report.resistanceLevels.isNotEmpty() && typewriter.isStarted(resistanceTitleIdx)) {
                            AiPriceLevelsCard(
                                title = typewriter.visibleStyledText(resistanceTitleIdx),
                                levels = visibleResistances,
                                accentColor = singleColor,
                                isTitleActivelyTyping = typewriter.isActivelyTyping(resistanceTitleIdx),
                                activeLevelIndex = activeResistanceIndex,
                                cursorAlpha = cursorAlpha,
                                cursorColor = singleColor
                            )
                        }

                        if (report.keyObservations.isNotEmpty() && typewriter.isStarted(observationTitleIdx)) {
                            AiBulletSection(
                                title = typewriter.visibleStyledText(observationTitleIdx),
                                items = visibleObservations,
                                bulletColor = singleColor,
                                isTitleActivelyTyping = typewriter.isActivelyTyping(observationTitleIdx),
                                activeItemIndex = activeObservationIndex,
                                cursorAlpha = cursorAlpha,
                                cursorColor = singleColor
                            )
                        }

                        if (typewriter.isStarted(riskNoteTitleIdx)) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = singleColor.copy(alpha = 0.06f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                    horizontalAlignment = Alignment.Start,
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = buildTypewriterAnnotatedString(
                                            text = typewriter.visibleStyledText(riskNoteTitleIdx),
                                            showCursor = typewriter.isActivelyTyping(riskNoteTitleIdx),
                                            cursorColor = singleColor,
                                            cursorAlpha = cursorAlpha
                                        ),
                                        style = AiSheetTextStyles.normalBold,
                                        color = singleColor,
                                        textAlign = TextAlign.Start,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    if (typewriter.isStarted(riskNoteIndex)) {
                                        Text(
                                            text = buildTypewriterAnnotatedString(
                                                text = typewriter.visibleStyledText(riskNoteIndex),
                                                showCursor = typewriter.isActivelyTyping(riskNoteIndex),
                                                cursorColor = singleColor,
                                                cursorAlpha = cursorAlpha
                                            ),
                                            style = AiSheetTextStyles.normalItalic,
                                            color = singleColor.copy(alpha = 0.78f),
                                            textAlign = TextAlign.Start,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
