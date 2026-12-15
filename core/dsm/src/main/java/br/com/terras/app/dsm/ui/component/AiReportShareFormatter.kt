package br.com.terras.app.dsm.ui.component

import androidx.compose.runtime.Immutable
import java.text.Normalizer
import java.util.Locale

@Immutable
data class ShareableAiReportData(
    val sheetTitle: String,
    val contextSubtitle: String,
    val statusLabel: String = "",
    val metaLabels: List<String> = emptyList(),
    val headline: String = "",
    val markdown: String = "",
    val followUpTurns: List<AiFollowUpTurnUi> = emptyList(),
    val checkedItemKeys: Set<String> = emptySet(),
    val fileSlug: String = "ai-report"
)

data class ShareReportLabels(
    val followUpSectionTitle: String = "Q&A & Follow-ups",
    val youLabel: String = "You",
    val sourcesLabel: String = "Sources",
    val formulaLabel: String = "Formula",
    val codeLabel: String = "Code",
    val verdictPassLabel: String = "APPROVED • PASS",
    val verdictWaitLabel: String = "WAIT • HOLD",
    val verdictBlockLabel: String = "BLOCKED • RISK",
    val generatedByFooter: String = "Generated with CryptoTrend AI",
    val pageFooterPattern: String = "CryptoTrend • AI Report • Page %1\$d of %2\$d"
)

object AiReportShareFormatter {

    private val inlineCoinImageRegex = Regex("""!\[([^\]]*)]\(coin://([^)\s]+)\)""", RegexOption.IGNORE_CASE)
    private val internalAppLinkRegex = Regex("""\[([^\]]+)]\((app://[^)\s]+)\)""", RegexOption.IGNORE_CASE)
    private val externalLinkRegex = Regex("""\[([^\]]+)]\((https?://[^)\s]+)\)""", RegexOption.IGNORE_CASE)

    fun formatPlainText(
        data: ShareableAiReportData,
        labels: ShareReportLabels = ShareReportLabels()
    ): String = buildString {
        if (data.sheetTitle.isNotBlank()) {
            appendLine(data.sheetTitle.trim())
        }
        if (data.contextSubtitle.isNotBlank()) {
            appendLine(data.contextSubtitle.trim())
        }

        val badges = buildList {
            if (data.statusLabel.isNotBlank()) add(data.statusLabel.trim())
            data.metaLabels
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .forEach { add(it) }
        }
        if (badges.isNotEmpty()) {
            appendLine(badges.joinToString(" • "))
        }

        val cleanHeadline = cleanInlineMarkdownForShare(data.headline).trim()
        if (cleanHeadline.isNotBlank()) {
            appendLine()
            appendLine(cleanHeadline)
        }

        val bodyText = renderMarkdownToPlainText(
            markdown = data.markdown,
            checkedItemKeys = data.checkedItemKeys,
            keyPrefix = "",
            formulaLabel = labels.formulaLabel,
            codeLabel = labels.codeLabel
        )
        if (bodyText.isNotBlank()) {
            appendLine()
            appendLine(bodyText)
        }

        val completedTurns = data.followUpTurns.filter {
            !it.isStreaming && it.errorMessage == null && it.answerMarkdown.isNotBlank()
        }
        if (completedTurns.isNotEmpty()) {
            appendLine()
            appendLine("— ${labels.followUpSectionTitle} —")
            completedTurns.forEach { turn ->
                appendLine()
                appendLine("${labels.youLabel}: ${turn.question.trim()}")
                verdictLabel(turn.dayTradeVerdict, labels)?.let { verdict ->
                    appendLine("[$verdict]")
                }
                val answerText = renderMarkdownToPlainText(
                    markdown = turn.answerMarkdown,
                    checkedItemKeys = data.checkedItemKeys,
                    keyPrefix = "${turn.id}_",
                    formulaLabel = labels.formulaLabel,
                    codeLabel = labels.codeLabel
                )
                if (answerText.isNotBlank()) {
                    appendLine(answerText)
                }
                if (turn.groundingSources.isNotEmpty()) {
                    val sourceItems = turn.groundingSources.take(5).map { src ->
                        val title = src.domain?.takeIf { it.isNotBlank() } ?: src.title
                        "$title (${src.uri})"
                    }
                    appendLine("${labels.sourcesLabel}: ${sourceItems.joinToString(" | ")}")
                }
            }
        }

        appendLine()
        append("— ${labels.generatedByFooter}")
    }.trim()

    fun renderMarkdownToPlainText(
        markdown: String,
        checkedItemKeys: Set<String> = emptySet(),
        keyPrefix: String = "",
        formulaLabel: String = "Formula",
        codeLabel: String = "Code"
    ): String {
        if (markdown.isBlank()) return ""
        val blocks = parseMarkdownBlocks(markdown)
        val out = mutableListOf<String>()

        blocks.forEach { block ->
            when (block) {
                is MarkdownBlock.Heading -> {
                    val text = cleanInlineMarkdownForShare(block.text).trim()
                    if (text.isNotEmpty()) {
                        out += if (block.level == 1) text.uppercase(br.com.terras.app.common.defaultContentLocale()) else text
                    }
                }
                is MarkdownBlock.Paragraph -> {
                    val text = cleanInlineMarkdownForShare(block.text).trim()
                    if (text.isNotEmpty()) out += text
                }
                is MarkdownBlock.BulletItem -> {
                    val text = cleanInlineMarkdownForShare(block.text).trim()
                    if (text.isNotEmpty()) out += "• $text"
                }
                is MarkdownBlock.OrderedItem -> {
                    val text = cleanInlineMarkdownForShare(block.text).trim()
                    if (text.isNotEmpty()) out += "${block.number}. $text"
                }
                is MarkdownBlock.ChecklistItem -> {
                    val fullKey = "$keyPrefix${block.key}"
                    val isChecked = if (block.defaultChecked) {
                        fullKey !in checkedItemKeys
                    } else {
                        fullKey in checkedItemKeys
                    }
                    val mark = if (isChecked) "[✓]" else "[ ]"
                    val text = cleanInlineMarkdownForShare(block.text).trim()
                    if (text.isNotEmpty()) out += "$mark $text"
                }
                is MarkdownBlock.QuoteCard -> {
                    val lines = block.lines
                        .map { cleanInlineMarkdownForShare(it).trim() }
                        .filter { it.isNotEmpty() }
                    if (lines.isNotEmpty()) {
                        out += lines.joinToString("\n") { "> $it" }
                    }
                }
                is MarkdownBlock.FormulaBlock -> {
                    val cleanFormula = cleanFormulaMarkers(block.formula).trim()
                    if (cleanFormula.isNotEmpty()) {
                        out += "$formulaLabel: $cleanFormula"
                    }
                }
                is MarkdownBlock.CodeBlock -> {
                    val header = block.language?.takeIf { it.isNotBlank() }?.uppercase(Locale.US) ?: codeLabel
                    if (block.code.isNotBlank()) {
                        out += "[$header]\n${block.code.trimEnd()}"
                    }
                }
                is MarkdownBlock.Table -> {
                    val cleanHeaders = block.headers.map { cleanInlineMarkdownForShare(it).trim() }
                    if (cleanHeaders.isNotEmpty()) {
                        val tableLines = mutableListOf<String>()
                        tableLines += cleanHeaders.joinToString(" | ")
                        block.rows.forEach { row ->
                            val cells = cleanHeaders.indices.map { idx ->
                                cleanInlineMarkdownForShare(row.getOrNull(idx).orEmpty()).trim()
                            }
                            tableLines += cells.joinToString(" | ")
                        }
                        out += tableLines.joinToString("\n")
                    }
                }
                is MarkdownBlock.ImageBanner -> {
                    if (block.uri.startsWith("coin://", ignoreCase = true)) {
                        val sym = block.uri.substring(7).trim().uppercase(Locale.US)
                        val label = block.alt.trim().ifBlank { sym }
                        if (label.isNotEmpty()) out += label
                    }
                }
                is MarkdownBlock.ActionRow,
                MarkdownBlock.Divider -> Unit
            }
        }

        return out.joinToString("\n\n")
    }

    fun cleanInlineMarkdownForShare(raw: String): String {
        if (raw.isEmpty()) return ""
        var text = internalAppLinkRegex.replace(raw, "")
        text = externalLinkRegex.replace(text) { match ->
            val label = match.groupValues[1].trim()
            val url = match.groupValues[2].trim()
            if (label.equals(url, ignoreCase = true) || label.isEmpty()) url else "$label ($url)"
        }

        val sb = StringBuilder(text.length)
        var i = 0
        val n = text.length
        while (i < n) {
            val coinMatch = if (text[i] == '!') inlineCoinImageRegex.matchAt(text, i) else null
            when {
                coinMatch != null -> {
                    val altText = coinMatch.groupValues[1].trim()
                    val sym = coinMatch.groupValues[2].trim().uppercase(Locale.US)
                    val nextIdx = coinMatch.range.last + 1
                    val remaining = if (nextIdx < n) text.substring(nextIdx) else ""
                    val remainingClean = remaining.trimStart('*', '`', ' ', '\t')
                    val tokenLabel = altText.ifBlank { sym }
                    val duplicates = tokenLabel.isNotBlank() &&
                        remainingClean.startsWith(tokenLabel, ignoreCase = true)
                    if (!duplicates && tokenLabel.isNotBlank()) {
                        sb.append(tokenLabel).append(' ')
                    }
                    i = nextIdx
                }
                text[i] == '`' -> {
                    val close = text.indexOf('`', i + 1)
                    if (close > i + 1) {
                        sb.append(text.substring(i + 1, close))
                        i = close + 1
                    } else {
                        sb.append(text[i])
                        i++
                    }
                }
                text.startsWith("$$", i) -> {
                    val close = text.indexOf("$$", i + 2)
                    if (close > i + 2) {
                        val formatted = cleanFormulaMarkers(
                            AiMathMarkdownFormatter.formatLatexToReadableMath(text.substring(i + 2, close))
                        )
                        sb.append(formatted)
                        i = close + 2
                    } else {
                        sb.append(text[i])
                        i++
                    }
                }
                text.startsWith("\\(", i) -> {
                    val close = AiMathMarkdownFormatter.findParenInlineLatexEnd(text, i)
                    if (close != null && close > i + 2) {
                        val formatted = cleanFormulaMarkers(
                            AiMathMarkdownFormatter.formatLatexToReadableMath(text.substring(i + 2, close))
                        )
                        sb.append(formatted)
                        i = close + 2
                    } else {
                        sb.append(text[i])
                        i++
                    }
                }
                text[i] == '$' -> {
                    val close = AiMathMarkdownFormatter.findInlineLatexEnd(text, i)
                    if (close != null && close > i + 1) {
                        val formatted = cleanFormulaMarkers(
                            AiMathMarkdownFormatter.formatLatexToReadableMath(text.substring(i + 1, close))
                        )
                        sb.append(formatted)
                        i = close + 1
                    } else {
                        sb.append(text[i])
                        i++
                    }
                }
                text.startsWith("\\$", i) -> {
                    sb.append('$')
                    i += 2
                }
                text.startsWith("**", i) -> {
                    val close = text.indexOf("**", i + 2)
                    if (close > i + 2) {
                        sb.append(cleanInlineMarkdownForShare(text.substring(i + 2, close)))
                        i = close + 2
                    } else {
                        sb.append(text[i])
                        i++
                    }
                }
                text.startsWith("~~", i) -> {
                    val close = text.indexOf("~~", i + 2)
                    if (close > i + 2) {
                        sb.append(cleanInlineMarkdownForShare(text.substring(i + 2, close)))
                        i = close + 2
                    } else {
                        sb.append(text[i])
                        i++
                    }
                }
                text[i] == '*' && (i + 1 < n && !text[i + 1].isWhitespace()) -> {
                    val close = text.indexOf('*', i + 1)
                    if (close > i + 1 && !text[close - 1].isWhitespace()) {
                        sb.append(cleanInlineMarkdownForShare(text.substring(i + 1, close)))
                        i = close + 1
                    } else {
                        sb.append(text[i])
                        i++
                    }
                }
                text[i] == '_' &&
                    (i == 0 || !text[i - 1].isLetterOrDigit()) &&
                    (i + 1 < n && !text[i + 1].isWhitespace()) -> {
                    val close = text.indexOf('_', i + 1)
                    val validBoundary = close > i + 1 &&
                        !text[close - 1].isWhitespace() &&
                        (close + 1 == n || !text[close + 1].isLetterOrDigit())
                    if (validBoundary) {
                        sb.append(cleanInlineMarkdownForShare(text.substring(i + 1, close)))
                        i = close + 1
                    } else {
                        sb.append(text[i])
                        i++
                    }
                }
                else -> {
                    sb.append(text[i])
                    i++
                }
            }
        }
        return sb.toString().replace(Regex("""[ \t]{2,}"""), " ").trim()
    }

    internal fun cleanFormulaMarkers(formula: String): String =
        formula.replace("**", "").trim()

    internal fun verdictLabel(
        verdict: AiDayTradeVerdictUi?,
        labels: ShareReportLabels
    ): String? = when (verdict) {
        AiDayTradeVerdictUi.PASS -> labels.verdictPassLabel
        AiDayTradeVerdictUi.WAIT -> labels.verdictWaitLabel
        AiDayTradeVerdictUi.BLOCK -> labels.verdictBlockLabel
        null -> null
    }

    fun buildPdfFileName(data: ShareableAiReportData): String {
        val raw = data.fileSlug.ifBlank { data.contextSubtitle.ifBlank { "ai-report" } }
        val normalized = Normalizer.normalize(raw, Normalizer.Form.NFD)
            .replace(Regex("""\p{InCombiningDiacriticalMarks}+"""), "")
            .lowercase(Locale.US)
            .replace(Regex("""[^a-z0-9]+"""), "-")
            .trim('-')
            .take(48)
            .ifBlank { "ai-report" }
        return "cryptotrend-$normalized.pdf"
    }
}
