package br.com.terras.app.common.ai

import java.util.Locale

/**
 * Pure-Kotlin parser for streaming and completed Interactive Markdown responses from Gemini.
 *
 * Supports:
 * - Optional YAML-like frontmatter (`--- ... ---`) for structured metadata (`bias`, `health`,
 *   `healthScore`, `diversificationScore`, `riskScore`) without flashing raw metadata while streaming.
 * - Automatic extraction of the headline from the first `# ` heading (or first plain line).
 * - Extraction of interactive `app://` action links (`app://chart/{SYM}`, `app://trade/{SYM}`,
 *   `app://simulate/{SYM}/{PCT}`) directly from Markdown.
 */
object AiMarkdownParser {

    private val actionLinkRegex = Regex("""\[([^\]]+)]\((app://[^)\s]+)\)""")
    private val askLinkRegex = Regex("""\[([^\]]+)]\((app://(?:ask|followup|question|perguntar)(?:/[^)\s]*)?)\)""", RegexOption.IGNORE_CASE)
    private val dayTradeLinkRegex = Regex("""\[([^\]]+)]\((app://(?:daytrade|day-trade|day_trade)(?:/[^)\s]*)?)\)""", RegexOption.IGNORE_CASE)
    private val inlineMetricRegex = Regex(
        """(?i)(healthScore|health_score|sa[uú]de|diversificationScore|diversification_score|diversifica[cç][aã]o|riskScore|risk_score|risco|controle de risco)\s*[:=]\s*(\d{1,3})"""
    )

    data class ExtractedFrontmatter(
        val meta: Map<String, String>,
        val body: String,
        val isIncompleteFrontmatter: Boolean
    )

    fun parseChartMarkdown(
        raw: String,
        isPortuguese: Boolean,
        isStreaming: Boolean = false
    ): AiChartAnalysisReport? {
        val cleaned = stripOuterCodeFence(raw)
        val extracted = extractFrontmatter(cleaned)
        if (extracted.isIncompleteFrontmatter) return null

        val body = extracted.body.trimStart('\r', '\n')
        if (isStreaming && body.isBlank()) return null

        val headline = extractHeadline(body)
            ?: if (isPortuguese) "Leitura técnica do gráfico" else "Technical chart overview"
        val biasRaw = extracted.meta["bias"]
            ?: extracted.meta["trendbias"]
            ?: extracted.meta["trend"]
            ?: extracted.meta["vies"]
        val trendBias = if (!biasRaw.isNullOrBlank()) {
            AiTrendBias.fromRaw(biasRaw)
        } else {
            inferTrendBias(body)
        }

        val withoutH1 = stripLeadingH1IfMatches(body, headline).ifBlank { body }
        val prompts = extractSuggestedPrompts(withoutH1)
        return AiChartAnalysisReport(
            headline = headline,
            trendBias = trendBias,
            markdown = prompts.cleanedMarkdown.ifBlank { withoutH1 },
            suggestedQuestions = prompts.suggestedQuestions,
            dayTradePrompt = prompts.dayTradePrompt
        )
    }

    fun parsePortfolioMarkdown(
        raw: String,
        isPortuguese: Boolean,
        isStreaming: Boolean = false
    ): AiPortfolioAnalysisReport? {
        val cleaned = stripOuterCodeFence(raw)
        val extracted = extractFrontmatter(cleaned)
        if (extracted.isIncompleteFrontmatter) return null

        val body = extracted.body.trimStart('\r', '\n')
        if (isStreaming && body.isBlank()) return null

        val headline = extractHeadline(body)
            ?: if (isPortuguese) "Diagnóstico do portfólio" else "Portfolio diagnosis"

        val healthScore = parseScore(
            extracted.meta["healthscore"]
                ?: extracted.meta["health_score"]
                ?: extracted.meta["score"]
                ?: findInlineScore(body, setOf("healthscore", "health_score", "saúde", "saude"))
        )
        val diversificationScore = parseScore(
            extracted.meta["diversificationscore"]
                ?: extracted.meta["diversification_score"]
                ?: extracted.meta["diversificacao"]
                ?: findInlineScore(
                    body,
                    setOf("diversificationscore", "diversification_score", "diversificação", "diversificacao")
                )
        )
        val riskScore = parseScore(
            extracted.meta["riskscore"]
                ?: extracted.meta["risk_score"]
                ?: extracted.meta["risco"]
                ?: findInlineScore(body, setOf("riskscore", "risk_score", "risco", "controle de risco"))
        )

        val healthRaw = extracted.meta["health"]
            ?: extracted.meta["healthrating"]
            ?: extracted.meta["saude"]
        val healthRating = when {
            !healthRaw.isNullOrBlank() -> AiPortfolioHealth.fromRaw(healthRaw)
            healthScore != null -> when {
                healthScore >= 80 -> AiPortfolioHealth.STRONG
                healthScore >= 62 -> AiPortfolioHealth.BALANCED
                healthScore >= 42 -> AiPortfolioHealth.CONCENTRATED
                else -> AiPortfolioHealth.HIGH_RISK
            }
            else -> inferHealthRating(body)
        }

        val withoutH1 = stripLeadingH1IfMatches(body, headline).ifBlank { body }
        val (displayMarkdown, suggestedQuestions) = extractSuggestedQuestions(withoutH1)
        return AiPortfolioAnalysisReport(
            headline = headline,
            healthRating = healthRating,
            healthScore = healthScore,
            diversificationScore = diversificationScore,
            riskScore = riskScore,
            markdown = displayMarkdown.ifBlank { withoutH1 },
            suggestedQuestions = suggestedQuestions
        )
    }

    fun parseFollowUpMarkdown(
        raw: String,
        isStreaming: Boolean = false
    ): AiFollowUpAnswer? {
        val cleaned = stripOuterCodeFence(raw)
        val extracted = extractFrontmatter(cleaned)
        if (extracted.isIncompleteFrontmatter) return null

        val body = extracted.body.trimStart('\r', '\n')
        if (isStreaming && body.isBlank()) return null

        val (displayMarkdown, suggestedQuestions) = extractSuggestedQuestions(body)
        val resolvedMarkdown = displayMarkdown.trim()
        if (isStreaming && resolvedMarkdown.isBlank() && suggestedQuestions.isEmpty()) return null
        return AiFollowUpAnswer(
            markdown = resolvedMarkdown,
            suggestedQuestions = suggestedQuestions
        )
    }

    fun parseDayTradeMarkdown(
        raw: String,
        groundingSources: List<AiGroundingSource> = emptyList(),
        searchQueries: List<String> = emptyList(),
        isStreaming: Boolean = false
    ): AiFollowUpAnswer? {
        val cleaned = stripOuterCodeFence(raw)
        val extracted = extractFrontmatter(cleaned)
        if (extracted.isIncompleteFrontmatter) return null

        val body = extracted.body.trimStart('\r', '\n')
        if (isStreaming && body.isBlank()) return null

        val verdictRaw = extracted.meta["verdict"]
            ?: extracted.meta["riskverdict"]
            ?: extracted.meta["risk_verdict"]
            ?: extracted.meta["decision"]
            ?: extracted.meta["veredito"]
        val verdict = when {
            !verdictRaw.isNullOrBlank() -> AiDayTradeVerdict.fromRaw(verdictRaw)
            !isStreaming -> inferDayTradeVerdict(body)
            else -> null
        }

        val prompts = extractSuggestedPrompts(body)
        val resolvedMarkdown = prompts.cleanedMarkdown.trim()
        if (isStreaming && resolvedMarkdown.isBlank() && prompts.suggestedQuestions.isEmpty()) return null
        return AiFollowUpAnswer(
            markdown = resolvedMarkdown,
            suggestedQuestions = prompts.suggestedQuestions,
            dayTradeVerdict = verdict,
            groundingSources = groundingSources,
            searchQueries = searchQueries
        )
    }

    data class ExtractedPrompts(
        val cleanedMarkdown: String,
        val suggestedQuestions: List<String>,
        val dayTradePrompt: String? = null
    )

    fun extractSuggestedQuestions(markdown: String): Pair<String, List<String>> {
        val extracted = extractSuggestedPrompts(markdown)
        return extracted.cleanedMarkdown to extracted.suggestedQuestions
    }

    fun extractSuggestedPrompts(markdown: String): ExtractedPrompts {
        val normalized = markdown.replace("\r\n", "\n")
        val hasAsk = askLinkRegex.containsMatchIn(normalized)
        val hasDayTrade = dayTradeLinkRegex.containsMatchIn(normalized)
        if (!hasAsk && !hasDayTrade) {
            return ExtractedPrompts(normalized, emptyList(), null)
        }

        val questions = LinkedHashSet<String>()
        var dayTradePrompt: String? = null
        val originalLines = normalized.lines()
        val keptLines = mutableListOf<String>()
        var removedAnyLine = false

        for (line in originalLines) {
            val askMatches = askLinkRegex.findAll(line).toList()
            val dtMatches = dayTradeLinkRegex.findAll(line).toList()
            if (askMatches.isEmpty() && dtMatches.isEmpty()) {
                keptLines.add(line)
                continue
            }
            dtMatches.forEach { match ->
                val label = cleanInlineMarkers(match.groupValues[1])
                if (label.length >= 4 && dayTradePrompt == null) {
                    dayTradePrompt = label
                }
            }
            askMatches.forEach { match ->
                val label = cleanInlineMarkers(match.groupValues[1])
                if (label.length >= 4 && questions.size < MAX_SUGGESTED_QUESTIONS) {
                    questions.add(label)
                }
            }
            var remaining = askLinkRegex.replace(line, "")
            remaining = dayTradeLinkRegex.replace(remaining, "")
                .replace(Regex("""^\s*(?:[-*•]|\d+[.)])\s*"""), "")
                .replace("|", "")
                .replace("•", "")
                .trim()
            if (remaining.isNotEmpty()) {
                keptLines.add(remaining)
            } else {
                removedAnyLine = true
            }
        }

        // Trim blank lines, trailing dividers, or a dangling section heading left right before extracted questions
        if (removedAnyLine) {
            while (keptLines.isNotEmpty() && keptLines.last().isBlank()) {
                keptLines.removeAt(keptLines.lastIndex)
            }
            if (keptLines.isNotEmpty()) {
                val lastTrimmed = keptLines.last().trim()
                if (lastTrimmed.startsWith("#") || lastTrimmed == "---" || lastTrimmed == "***" || lastTrimmed == "___") {
                    keptLines.removeAt(keptLines.lastIndex)
                    while (keptLines.isNotEmpty() && (keptLines.last().isBlank() || keptLines.last().trim() == "---")) {
                        keptLines.removeAt(keptLines.lastIndex)
                    }
                }
            }
        }

        val cleanedMarkdown = keptLines.joinToString("\n").trimEnd()
        return ExtractedPrompts(
            cleanedMarkdown = cleanedMarkdown,
            suggestedQuestions = questions.toList(),
            dayTradePrompt = dayTradePrompt
        )
    }

    fun parseActionLink(label: String, url: String): AiMarkdownAction? {
        val cleanUrl = url.trim()
        if (!cleanUrl.startsWith("app://", ignoreCase = true)) return null
        val path = cleanUrl.substring(6).trim('/')
        val segments = path.split('/').filter { it.isNotBlank() }
        if (segments.isEmpty()) return null

        return when (segments[0].lowercase(Locale.US)) {
            "chart", "coin", "grafico" -> {
                val symbol = segments.getOrNull(1)?.uppercase(Locale.US) ?: return null
                AiMarkdownAction.OpenChart(symbol = symbol, label = label.trim())
            }
            "trade", "transaction", "buy", "sell", "operacao" -> {
                val symbol = segments.getOrNull(1)
                    ?.uppercase(Locale.US)
                    ?.takeIf { it != "NEW" && it != "ANY" }
                AiMarkdownAction.OpenTrade(symbol = symbol, label = label.trim())
            }
            "simulate", "rebalance", "simular" -> {
                val symbol = segments.getOrNull(1)?.uppercase(Locale.US) ?: return null
                val rawPct = segments.getOrNull(2)
                    ?.replace("%", "")
                    ?.replace(",", ".")
                    ?.toDoubleOrNull()
                    ?: return null
                AiMarkdownAction.SimulateRebalance(
                    symbol = symbol,
                    targetPercent = rawPct.coerceIn(0.0, 100.0),
                    label = label.trim()
                )
            }
            "ask", "followup", "question", "perguntar" -> {
                val question = label.trim().takeIf { it.isNotEmpty() } ?: return null
                AiMarkdownAction.AskFollowUp(question = question, label = question)
            }
            "daytrade", "day-trade", "day_trade" -> {
                val promptLabel = label.trim().takeIf { it.isNotEmpty() } ?: return null
                AiMarkdownAction.StartDayTrade(label = promptLabel)
            }
            else -> null
        }
    }

    fun extractSimulationActions(markdown: String): List<AiMarkdownAction.SimulateRebalance> {
        val seen = LinkedHashMap<String, AiMarkdownAction.SimulateRebalance>()
        actionLinkRegex.findAll(markdown).forEach { match ->
            val label = match.groupValues[1]
            val url = match.groupValues[2]
            val action = parseActionLink(label, url) as? AiMarkdownAction.SimulateRebalance ?: return@forEach
            seen.putIfAbsent(action.targetKey, action)
        }
        return seen.values.toList()
    }

    private const val MAX_SUGGESTED_QUESTIONS = 4

    fun stripOuterCodeFence(raw: String): String {
        val trimmed = raw.trimStart()
        if (!trimmed.startsWith("```")) return raw
        val firstNewline = trimmed.indexOf('\n')
        if (firstNewline == -1) return ""
        var content = trimmed.substring(firstNewline + 1)
        val trimmedEnd = content.trimEnd()
        if (trimmedEnd.endsWith("```")) {
            content = trimmedEnd.removeSuffix("```").trimEnd()
        }
        return content
    }

    fun extractFrontmatter(text: String): ExtractedFrontmatter {
        val normalized = text.replace("\r\n", "\n")
        val leading = normalized.trimStart('\n', ' ', '\t')
        if (!leading.startsWith("---")) {
            return ExtractedFrontmatter(emptyMap(), normalized, isIncompleteFrontmatter = false)
        }
        val firstNewline = leading.indexOf('\n')
        if (firstNewline == -1) {
            return ExtractedFrontmatter(emptyMap(), "", isIncompleteFrontmatter = true)
        }
        val firstLine = leading.substring(0, firstNewline).trim()
        if (firstLine != "---") {
            return ExtractedFrontmatter(emptyMap(), normalized, isIncompleteFrontmatter = false)
        }

        val rest = leading.substring(firstNewline + 1)
        val lines = rest.split('\n')
        val closingIndex = lines.indexOfFirst { it.trim() == "---" }
        if (closingIndex == -1) {
            // Still streaming frontmatter lines
            return ExtractedFrontmatter(emptyMap(), "", isIncompleteFrontmatter = true)
        }

        val meta = linkedMapOf<String, String>()
        for (i in 0 until closingIndex) {
            val line = lines[i].trim()
            val colon = line.indexOf(':')
            if (colon > 0) {
                val key = line.substring(0, colon).trim().lowercase(Locale.US)
                val value = line.substring(colon + 1).trim().trim('"', '\'')
                if (key.isNotEmpty() && value.isNotEmpty()) {
                    meta[key] = value
                }
            }
        }
        val body = lines.drop(closingIndex + 1).joinToString("\n")
        return ExtractedFrontmatter(meta = meta, body = body, isIncompleteFrontmatter = false)
    }

    private fun extractHeadline(markdown: String): String? {
        val lines = markdown.replace("\r\n", "\n").lines()
        for (rawLine in lines) {
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("![") || line == "---") continue
            if (line.startsWith("#")) {
                val heading = line.trimStart('#').trim()
                if (heading.isNotEmpty()) return cleanInlineMarkers(heading)
            }
            val cleaned = cleanInlineMarkers(line)
            if (cleaned.isNotEmpty()) return cleaned.take(96)
        }
        return null
    }

    private fun stripLeadingH1IfMatches(markdown: String, headline: String): String {
        val lines = markdown.replace("\r\n", "\n").lines()
        val firstNonBlankIdx = lines.indexOfFirst { it.isNotBlank() }
        if (firstNonBlankIdx == -1) return markdown
        val firstLine = lines[firstNonBlankIdx].trim()
        if (firstLine.startsWith("# ") && cleanInlineMarkers(firstLine.removePrefix("# ").trim()) == headline) {
            return lines.drop(firstNonBlankIdx + 1).joinToString("\n").trimStart('\n')
        }
        return markdown
    }

    private fun cleanInlineMarkers(text: String): String =
        text.replace("**", "")
            .replace("__", "")
            .replace("`", "")
            .trim()

    private fun parseScore(raw: String?): Int? {
        if (raw.isNullOrBlank()) return null
        val match = Regex("""\d{1,3}""").find(raw) ?: return null
        return match.value.toIntOrNull()?.coerceIn(0, 100)
    }

    private fun findInlineScore(body: String, keys: Set<String>): String? {
        inlineMetricRegex.findAll(body).forEach { match ->
            val key = match.groupValues[1].trim().lowercase(Locale.getDefault())
            if (key in keys) return match.groupValues[2]
        }
        return null
    }

    private fun inferTrendBias(body: String): AiTrendBias {
        val sample = body.take(400).lowercase(Locale.getDefault())
        return when {
            sample.contains("bullish") || sample.contains("viés de alta") || sample.contains("tendência de alta") ->
                AiTrendBias.BULLISH
            sample.contains("bearish") || sample.contains("viés de baixa") || sample.contains("tendência de baixa") ->
                AiTrendBias.BEARISH
            else -> AiTrendBias.NEUTRAL
        }
    }

    private fun inferHealthRating(body: String): AiPortfolioHealth {
        val sample = body.take(500).lowercase(Locale.getDefault())
        return when {
            sample.contains("alto risco") || sample.contains("high risk") || sample.contains("high_risk") ->
                AiPortfolioHealth.HIGH_RISK
            sample.contains("concentrad") -> AiPortfolioHealth.CONCENTRATED
            sample.contains("forte") || sample.contains("saudável") || sample.contains("strong") ->
                AiPortfolioHealth.STRONG
            else -> AiPortfolioHealth.BALANCED
        }
    }

    private fun inferDayTradeVerdict(body: String): AiDayTradeVerdict? {
        val sample = body.uppercase(Locale.getDefault())
        return when {
            sample.contains("BLOQUEAD") || sample.contains("BLOCK") -> AiDayTradeVerdict.BLOCK
            sample.contains("APROVAD") || sample.contains("PASS") -> AiDayTradeVerdict.PASS
            sample.contains("AGUARDAR") || sample.contains("WAIT") -> AiDayTradeVerdict.WAIT
            else -> null
        }
    }
}
