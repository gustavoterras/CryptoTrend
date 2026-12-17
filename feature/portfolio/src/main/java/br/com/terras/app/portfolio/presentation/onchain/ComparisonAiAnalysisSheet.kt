package br.com.terras.app.portfolio.presentation.onchain

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.terras.app.common.ai.AiAnalysisUiState
import br.com.terras.app.common.ai.AiPortfolioComparisonHistoryEntry
import br.com.terras.app.common.ai.AiPortfolioComparisonReport
import br.com.terras.app.cryptotrend.core.dsm.R
import br.com.terras.app.dsm.ui.component.AiAnalysisBottomSheet
import br.com.terras.app.dsm.ui.component.AiAnalysisErrorContent
import br.com.terras.app.dsm.ui.component.AiAnalysisLoadingContent
import br.com.terras.app.dsm.ui.component.AiHistoryChipItem
import br.com.terras.app.dsm.ui.component.AiHistoryChipsRow
import br.com.terras.app.dsm.ui.component.AiRefreshButton
import br.com.terras.app.dsm.ui.component.AiRetryButton
import br.com.terras.app.dsm.ui.component.AiSheetTextStyles
import br.com.terras.app.dsm.ui.component.ShareableAiReportData
import br.com.terras.app.dsm.ui.component.aiSheetContentTransitionSpec
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun ComparisonAiAnalysisSheet(
    sideALabel: String,
    sideBLabel: String,
    canRegenerate: Boolean,
    state: AiAnalysisUiState<AiPortfolioComparisonReport>,
    historyEntries: List<AiPortfolioComparisonHistoryEntry>,
    selectedHistoryId: Long?,
    onSelectHistory: (Long) -> Unit,
    onRetry: () -> Unit,
    onDismiss: () -> Unit
) {
    val loadingPhrases = stringArrayResource(R.array.ai_portfolio_loading_phrases).toList()
    val isWaveActive = when (state) {
        is AiAnalysisUiState.Idle,
        is AiAnalysisUiState.Loading,
        is AiAnalysisUiState.Streaming -> true
        is AiAnalysisUiState.Success,
        is AiAnalysisUiState.Error -> false
    }

    val scrollState = rememberScrollState()
    var lastScrollHistoryId by remember { mutableStateOf(selectedHistoryId) }
    LaunchedEffect(selectedHistoryId) {
        if (selectedHistoryId != lastScrollHistoryId) {
            lastScrollHistoryId = selectedHistoryId
            scrollState.scrollTo(0)
        }
    }

    val selectedEntry = remember(historyEntries, selectedHistoryId) {
        selectedHistoryId?.let { id -> historyEntries.firstOrNull { it.id == id } }
    }
    val resolvedSideALabel = selectedEntry?.sideALabel?.ifBlank { sideALabel } ?: sideALabel
    val resolvedSideBLabel = selectedEntry?.sideBSubtitle?.ifBlank { selectedEntry.sideBLabel } ?: sideBLabel

    val historyChips = remember(historyEntries) {
        historyEntries.map { entry ->
            AiHistoryChipItem(
                id = entry.id,
                primaryLabel = formatComparisonHistoryDate(entry.createdAtMillis),
                secondaryLabel = entry.sideBSubtitle.substringBefore(" •").ifBlank { entry.sideBLabel }
            )
        }
    }

    val sheetTitle = stringResource(R.string.comparison_ai_sheet_title)
    val sheetSubtitle = stringResource(
        R.string.comparison_ai_sheet_subtitle,
        resolvedSideALabel,
        resolvedSideBLabel
    )

    val riskLabel = stringResource(R.string.comparison_ai_risk)
    val liquidityLabel = stringResource(R.string.comparison_ai_liquidity)
    val sectorLabel = stringResource(R.string.comparison_ai_sector)
    val highlightsALabel = stringResource(R.string.comparison_ai_highlights_a, resolvedSideALabel)
    val highlightsBLabel = stringResource(R.string.comparison_ai_highlights_b, resolvedSideBLabel)

    val shareReportData = if (state is AiAnalysisUiState.Success) {
        val report = state.data
        val savedMeta = state.analyzedAtMillis?.let {
            stringResource(R.string.ai_saved_at_label, formatComparisonHistoryDate(it))
        }
        val markdownBody = remember(
            report,
            riskLabel,
            liquidityLabel,
            sectorLabel,
            highlightsALabel,
            highlightsBLabel
        ) {
            buildShareableComparisonMarkdown(
                report = report,
                riskLabel = riskLabel,
                liquidityLabel = liquidityLabel,
                sectorLabel = sectorLabel,
                highlightsALabel = highlightsALabel,
                highlightsBLabel = highlightsBLabel
            )
        }
        ShareableAiReportData(
            sheetTitle = sheetTitle,
            contextSubtitle = sheetSubtitle,
            metaLabels = buildList {
                if (!savedMeta.isNullOrBlank()) add(savedMeta)
            },
            headline = report.headline,
            markdown = markdownBody,
            fileSlug = "portfolio-comparison-ai"
        )
    } else {
        null
    }

    AiAnalysisBottomSheet(
        title = sheetTitle,
        subtitle = sheetSubtitle,
        onDismiss = onDismiss,
        sheetTestTag = "comparison_ai_sheet",
        isWaveActive = isWaveActive,
        scrollState = scrollState,
        shareReportData = shareReportData,
        bottomBar = {
            when {
                state is AiAnalysisUiState.Error && canRegenerate -> {
                    AiRetryButton(
                        onClick = onRetry,
                        testTag = "comparison_ai_retry_button",
                        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp)
                    )
                }
                state is AiAnalysisUiState.Success && canRegenerate -> {
                    AiRefreshButton(
                        label = stringResource(R.string.comparison_ai_new_analysis),
                        onClick = onRetry,
                        testTag = "comparison_ai_reanalyze_button",
                        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp)
                    )
                }
                else -> Unit
            }
        }
    ) { _ ->
        if (historyChips.isNotEmpty()) {
            AiHistoryChipsRow(
                title = stringResource(R.string.comparison_ai_history_title, historyChips.size),
                items = historyChips,
                selectedId = selectedHistoryId,
                onSelect = onSelectHistory,
                testTagPrefix = "comparison_ai_history"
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
            label = "comparison_ai_sheet_transition"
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
                        retryTestTag = "comparison_ai_retry_button",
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
                    val analyzedAtMillis = (currentState as? AiAnalysisUiState.Success)?.analyzedAtMillis
                    val savedLabel = analyzedAtMillis?.let {
                        stringResource(R.string.ai_saved_at_label, formatComparisonHistoryDate(it))
                    }

                    ComparisonAiSheetReportContent(
                        sideALabel = resolvedSideALabel,
                        sideBLabel = resolvedSideBLabel,
                        savedLabel = savedLabel,
                        report = report
                    )
                }
            }
        }
    }
}

@Composable
private fun ComparisonAiSheetReportContent(
    sideALabel: String,
    sideBLabel: String,
    savedLabel: String?,
    report: AiPortfolioComparisonReport
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 108.dp)
            .padding(horizontal = 20.dp)
            .testTag("comparison_ai_report_body"),
        horizontalAlignment = Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.05f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.surface.copy(alpha = 0.12f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = report.headline,
                    style = AiSheetTextStyles.titleBold,
                    color = MaterialTheme.colorScheme.surface
                )
                if (!savedLabel.isNullOrBlank()) {
                    Text(
                        text = savedLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        DiagnosticTextSection(
            label = stringResource(R.string.comparison_ai_risk),
            body = report.structuralRiskDifference
        )
        DiagnosticTextSection(
            label = stringResource(R.string.comparison_ai_liquidity),
            body = report.liquidityAndStablecoinDifference
        )
        DiagnosticTextSection(
            label = stringResource(R.string.comparison_ai_sector),
            body = report.sectorAndNetworkDifference
        )

        if (report.sideAStrengths.isNotEmpty()) {
            ComparisonHighlightsBlock(
                title = stringResource(R.string.comparison_ai_highlights_a, sideALabel),
                bullets = report.sideAStrengths
            )
        }

        if (report.sideBStrengths.isNotEmpty()) {
            ComparisonHighlightsBlock(
                title = stringResource(R.string.comparison_ai_highlights_b, sideBLabel),
                bullets = report.sideBStrengths
            )
        }

        if (report.educationalPills.isNotEmpty()) {
            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
            EducationalPillsFlatSection(pills = report.educationalPills)
        }

        if (report.disclaimer.isNotBlank()) {
            Text(
                text = report.disclaimer,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 16.sp
            )
        }
    }
}

@Composable
private fun ComparisonHighlightsBlock(
    title: String,
    bullets: List<String>
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.surface
        )
        bullets.forEach { bullet ->
            Text(
                text = "• $bullet",
                style = AiSheetTextStyles.normal,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun buildShareableComparisonMarkdown(
    report: AiPortfolioComparisonReport,
    riskLabel: String,
    liquidityLabel: String,
    sectorLabel: String,
    highlightsALabel: String,
    highlightsBLabel: String
): String = buildString {
    if (report.structuralRiskDifference.isNotBlank()) {
        appendLine("## $riskLabel")
        appendLine(report.structuralRiskDifference)
        appendLine()
    }
    if (report.liquidityAndStablecoinDifference.isNotBlank()) {
        appendLine("## $liquidityLabel")
        appendLine(report.liquidityAndStablecoinDifference)
        appendLine()
    }
    if (report.sectorAndNetworkDifference.isNotBlank()) {
        appendLine("## $sectorLabel")
        appendLine(report.sectorAndNetworkDifference)
        appendLine()
    }
    if (report.sideAStrengths.isNotEmpty()) {
        appendLine("## $highlightsALabel")
        report.sideAStrengths.forEach { appendLine("- $it") }
        appendLine()
    }
    if (report.sideBStrengths.isNotEmpty()) {
        appendLine("## $highlightsBLabel")
        report.sideBStrengths.forEach { appendLine("- $it") }
        appendLine()
    }
    if (report.educationalPills.isNotEmpty()) {
        report.educationalPills.forEach { pill ->
            appendLine("### [${pill.category}] ${pill.title}")
            appendLine(pill.explanation)
            appendLine()
        }
    }
    if (report.disclaimer.isNotBlank()) {
        appendLine("> *${report.disclaimer}*")
    }
}.trim()

internal fun formatComparisonHistoryDate(millis: Long): String {
    val formatter = DateTimeFormatter.ofPattern("dd/MM HH:mm", br.com.terras.app.common.defaultContentLocale())
    return Instant.ofEpochMilli(millis)
        .atZone(ZoneId.systemDefault())
        .format(formatter)
}
