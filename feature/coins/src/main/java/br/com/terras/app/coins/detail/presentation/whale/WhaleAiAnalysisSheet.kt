package br.com.terras.app.coins.detail.presentation.whale

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.terras.app.common.ai.AiAnalysisUiState
import br.com.terras.app.common.ai.AiEducationalPill
import br.com.terras.app.common.ai.AiWhaleAnalysisReport
import br.com.terras.app.common.ai.AiWhaleBias
import br.com.terras.app.common.ai.AiWhaleHistoryEntry
import br.com.terras.app.cryptotrend.core.dsm.R
import br.com.terras.app.dsm.ui.component.AiAnalysisBottomSheet
import br.com.terras.app.dsm.ui.component.AiAnalysisErrorContent
import br.com.terras.app.dsm.ui.component.AiAnalysisLoadingContent
import br.com.terras.app.dsm.ui.component.AiHistoryChipItem
import br.com.terras.app.dsm.ui.component.AiHistoryChipsRow
import br.com.terras.app.dsm.ui.component.AiMetaPill
import br.com.terras.app.dsm.ui.component.AiRefreshButton
import br.com.terras.app.dsm.ui.component.AiRetryButton
import br.com.terras.app.dsm.ui.component.AiSheetTextStyles
import br.com.terras.app.dsm.ui.component.AiStatusBadge
import br.com.terras.app.dsm.ui.component.ShareableAiReportData
import br.com.terras.app.dsm.ui.component.TrendColor
import br.com.terras.app.dsm.ui.component.aiSheetContentTransitionSpec
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun WhaleAiAnalysisSheet(
    coinName: String,
    coinSymbol: String,
    state: AiAnalysisUiState<AiWhaleAnalysisReport>,
    historyEntries: List<AiWhaleHistoryEntry>,
    selectedHistoryId: Long?,
    onSelectHistory: (Long) -> Unit,
    onRetry: () -> Unit,
    onDismiss: () -> Unit
) {
    val rawPhrases = stringArrayResource(R.array.ai_whale_loading_phrases)
    val loadingPhrases = remember(rawPhrases, coinSymbol) {
        rawPhrases.map { phrase ->
            runCatching { String.format(phrase, coinSymbol) }.getOrDefault(phrase)
        }
    }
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

    val historyChips = remember(historyEntries) {
        historyEntries.map { entry ->
            AiHistoryChipItem(
                id = entry.id,
                primaryLabel = formatWhaleHistoryDate(entry.createdAtMillis),
                secondaryLabel = entry.spotPriceFormatted.ifBlank { coinSymbol }
            )
        }
    }

    val sheetTitle = stringResource(R.string.whale_ai_sheet_title)
    val sheetSubtitle = stringResource(
        R.string.whale_ai_sheet_subtitle,
        coinName,
        coinSymbol
    )

    val flowLabel = stringResource(R.string.whale_ai_section_flow)
    val wallsLabel = stringResource(R.string.whale_ai_section_walls)
    val onChainLabel = stringResource(R.string.whale_ai_section_onchain)
    val signalsLabel = stringResource(R.string.whale_ai_section_signals)
    val risksLabel = stringResource(R.string.whale_ai_section_risks)

    val shareReportData = if (state is AiAnalysisUiState.Success) {
        val report = state.data
        val savedMeta = state.analyzedAtMillis?.let {
            stringResource(R.string.ai_saved_at_label, formatWhaleHistoryDate(it))
        }
        val confidenceMeta = stringResource(R.string.whale_ai_confidence, report.confidenceScore)
        val markdownBody = remember(report, flowLabel, wallsLabel, onChainLabel, signalsLabel, risksLabel) {
            buildShareableWhaleMarkdown(
                report = report,
                flowLabel = flowLabel,
                wallsLabel = wallsLabel,
                onChainLabel = onChainLabel,
                signalsLabel = signalsLabel,
                risksLabel = risksLabel
            )
        }
        ShareableAiReportData(
            sheetTitle = sheetTitle,
            contextSubtitle = sheetSubtitle,
            metaLabels = buildList {
                add(confidenceMeta)
                if (!savedMeta.isNullOrBlank()) add(savedMeta)
            },
            headline = report.headline,
            markdown = markdownBody,
            fileSlug = "whale-analysis-${coinSymbol.lowercase(Locale.US)}"
        )
    } else {
        null
    }

    AiAnalysisBottomSheet(
        title = sheetTitle,
        subtitle = sheetSubtitle,
        onDismiss = onDismiss,
        sheetTestTag = "whale_ai_sheet",
        isWaveActive = isWaveActive,
        scrollState = scrollState,
        shareReportData = shareReportData,
        bottomBar = {
            when (state) {
                is AiAnalysisUiState.Error -> {
                    AiRetryButton(
                        onClick = onRetry,
                        testTag = "whale_ai_retry_button",
                        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp)
                    )
                }
                is AiAnalysisUiState.Success -> {
                    AiRefreshButton(
                        label = stringResource(R.string.whale_ai_new_analysis),
                        onClick = onRetry,
                        testTag = "whale_ai_reanalyze_button",
                        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp)
                    )
                }
                else -> Unit
            }
        }
    ) { _ ->
        if (historyChips.isNotEmpty()) {
            AiHistoryChipsRow(
                title = stringResource(R.string.whale_ai_history_title, historyChips.size),
                items = historyChips,
                selectedId = selectedHistoryId,
                onSelect = onSelectHistory,
                testTagPrefix = "whale_ai_history"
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
            label = "whale_ai_sheet_transition"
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
                        retryTestTag = "whale_ai_retry_button",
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
                        stringResource(R.string.ai_saved_at_label, formatWhaleHistoryDate(it))
                    }
                    WhaleAiReportContent(
                        report = report,
                        savedLabel = savedLabel
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WhaleAiReportContent(
    report: AiWhaleAnalysisReport,
    savedLabel: String?
) {
    val (biasLabelRes, biasColor) = when (report.institutionalBias) {
        AiWhaleBias.ACCUMULATION -> R.string.whale_sentiment_accumulation to TrendColor.UP.textColor
        AiWhaleBias.DISTRIBUTION -> R.string.whale_sentiment_distribution to TrendColor.DOWN.textColor
        AiWhaleBias.NEUTRAL -> R.string.whale_sentiment_neutral to MaterialTheme.colorScheme.onSurfaceVariant
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 108.dp)
            .padding(horizontal = 20.dp)
            .testTag("whale_ai_report_body"),
        horizontalAlignment = Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AiStatusBadge(
                label = AnnotatedString(stringResource(biasLabelRes)),
                containerColor = biasColor.copy(alpha = 0.16f),
                contentColor = biasColor
            )
            AiMetaPill(
                label = stringResource(R.string.whale_ai_confidence, report.confidenceScore),
                highlighted = true
            )
        }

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

        WhaleAiTextSection(
            label = stringResource(R.string.whale_ai_section_flow),
            body = report.exchangeFlowAnalysis
        )
        WhaleAiTextSection(
            label = stringResource(R.string.whale_ai_section_walls),
            body = report.orderBookWallAnalysis
        )
        WhaleAiTextSection(
            label = stringResource(R.string.whale_ai_section_onchain),
            body = report.onChainActivitySummary
        )

        if (report.keySignals.isNotEmpty()) {
            WhaleAiBulletSection(
                title = stringResource(R.string.whale_ai_section_signals),
                bullets = report.keySignals
            )
        }

        if (report.riskNotes.isNotEmpty()) {
            WhaleAiBulletSection(
                title = stringResource(R.string.whale_ai_section_risks),
                bullets = report.riskNotes
            )
        }

        if (report.educationalPills.isNotEmpty()) {
            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
            WhaleAiEducationalPillsSection(pills = report.educationalPills)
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
private fun WhaleAiTextSection(
    label: String,
    body: String
) {
    if (body.isBlank()) return
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.surface
        )
        Text(
            text = body,
            style = AiSheetTextStyles.normal,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun WhaleAiBulletSection(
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

@Composable
private fun WhaleAiEducationalPillsSection(
    pills: List<AiEducationalPill>
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = stringResource(R.string.watchonly_ai_section_pills),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.surface
        )
        pills.forEach { pill ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.05f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (pill.category.isNotBlank()) {
                        Text(
                            text = pill.category.uppercase(Locale.US),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.scrim
                        )
                    }
                    Text(
                        text = pill.title,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.surface
                    )
                    Text(
                        text = pill.explanation,
                        style = AiSheetTextStyles.normal,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

private fun buildShareableWhaleMarkdown(
    report: AiWhaleAnalysisReport,
    flowLabel: String,
    wallsLabel: String,
    onChainLabel: String,
    signalsLabel: String,
    risksLabel: String
): String = buildString {
    if (report.exchangeFlowAnalysis.isNotBlank()) {
        appendLine("## $flowLabel")
        appendLine(report.exchangeFlowAnalysis)
        appendLine()
    }
    if (report.orderBookWallAnalysis.isNotBlank()) {
        appendLine("## $wallsLabel")
        appendLine(report.orderBookWallAnalysis)
        appendLine()
    }
    if (report.onChainActivitySummary.isNotBlank()) {
        appendLine("## $onChainLabel")
        appendLine(report.onChainActivitySummary)
        appendLine()
    }
    if (report.keySignals.isNotEmpty()) {
        appendLine("## $signalsLabel")
        report.keySignals.forEach { appendLine("- $it") }
        appendLine()
    }
    if (report.riskNotes.isNotEmpty()) {
        appendLine("## $risksLabel")
        report.riskNotes.forEach { appendLine("- $it") }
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

private fun formatWhaleHistoryDate(millis: Long): String {
    val formatter = DateTimeFormatter.ofPattern("dd/MM HH:mm", br.com.terras.app.common.defaultContentLocale())
    return Instant.ofEpochMilli(millis)
        .atZone(ZoneId.systemDefault())
        .format(formatter)
}
