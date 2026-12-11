package br.com.terras.app.database.ai

import br.com.terras.app.common.ai.AiAnalysisHistoryRepository
import br.com.terras.app.common.ai.AiChartAnalysisReport
import br.com.terras.app.common.ai.AiChartHistoryEntry
import br.com.terras.app.common.ai.AiDayTradeVerdict
import br.com.terras.app.common.ai.AiEducationalPill
import br.com.terras.app.common.ai.AiFollowUpTurn
import br.com.terras.app.common.ai.AiGroundingSource
import br.com.terras.app.common.ai.AiPortfolioAnalysisReport
import br.com.terras.app.common.ai.AiPortfolioComparisonHistoryEntry
import br.com.terras.app.common.ai.AiPortfolioComparisonReport
import br.com.terras.app.common.ai.AiPortfolioHealth
import br.com.terras.app.common.ai.AiPortfolioHistoryEntry
import br.com.terras.app.common.ai.AiTrendBias
import br.com.terras.app.common.ai.AiWhaleAnalysisReport
import br.com.terras.app.common.ai.AiWhaleBias
import br.com.terras.app.common.ai.AiWhaleHistoryEntry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AiAnalysisHistoryRepositoryImpl internal constructor(
    private val dao: AiAnalysisHistoryDao,
    private val dayKeyProvider: () -> String,
    private val zoneIdProvider: () -> ZoneId
) : AiAnalysisHistoryRepository {

    @Inject
    constructor(dao: AiAnalysisHistoryDao) : this(
        dao = dao,
        dayKeyProvider = { LocalDate.now().toString() },
        zoneIdProvider = { ZoneId.systemDefault() }
    )

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    override fun currentDayKey(): String = dayKeyProvider()

    override fun observeChartHistoryToday(coinId: String): Flow<List<AiChartHistoryEntry>> {
        val normalizedCoinId = coinId.trim().lowercase(Locale.US)
        val today = currentDayKey()
        return dao.observeChartHistoryForDay(normalizedCoinId, today).map { entities ->
            entities.mapNotNull { it.toDomainOrNull() }
        }
    }

    override suspend fun getChartHistoryToday(coinId: String): List<AiChartHistoryEntry> {
        val normalizedCoinId = coinId.trim().lowercase(Locale.US)
        val today = currentDayKey()
        return dao.getChartHistoryForDay(normalizedCoinId, today).mapNotNull { it.toDomainOrNull() }
    }

    override suspend fun purgeExpiredChartHistory() {
        dao.deleteChartHistoryNotForDay(currentDayKey())
    }

    override suspend fun saveChartAnalysis(
        coinId: String,
        coinSymbol: String,
        timeframeLabel: String,
        chartTypeLabel: String,
        priceFormatted: String,
        report: AiChartAnalysisReport,
        createdAtMillis: Long
    ): AiChartHistoryEntry {
        val normalizedCoinId = coinId.trim().lowercase(Locale.US)
        val today = currentDayKey()
        dao.deleteChartHistoryNotForDay(today)
        val entity = AiChartAnalysisHistoryEntity(
            coinId = normalizedCoinId,
            coinSymbol = coinSymbol.trim().uppercase(Locale.US),
            timeframeLabel = timeframeLabel,
            chartTypeLabel = chartTypeLabel,
            priceFormatted = priceFormatted,
            dayKey = today,
            createdAtMillis = createdAtMillis,
            reportJson = encodeChartReport(report)
        )
        val insertedId = dao.insertChartAnalysis(entity)
        return AiChartHistoryEntry(
            id = insertedId,
            coinId = entity.coinId,
            coinSymbol = entity.coinSymbol,
            timeframeLabel = entity.timeframeLabel,
            chartTypeLabel = entity.chartTypeLabel,
            priceFormatted = entity.priceFormatted,
            createdAtMillis = entity.createdAtMillis,
            dayKey = entity.dayKey,
            report = report,
            followUpTurns = emptyList()
        )
    }

    override suspend fun updateChartFollowUps(
        historyId: Long,
        followUpTurns: List<AiFollowUpTurn>
    ) {
        val existing = dao.getChartAnalysisById(historyId) ?: return
        val report = decodeChartReport(existing.reportJson) ?: return
        val completedTurns = sanitizePersistableFollowUps(followUpTurns)
        dao.updateChartReportJson(
            id = historyId,
            reportJson = encodeChartReport(report, completedTurns)
        )
    }

    override suspend fun updateChartReport(
        historyId: Long,
        report: AiChartAnalysisReport,
        followUpTurns: List<AiFollowUpTurn>
    ) {
        dao.getChartAnalysisById(historyId) ?: return
        val completedTurns = sanitizePersistableFollowUps(followUpTurns)
        dao.updateChartReportJson(
            id = historyId,
            reportJson = encodeChartReport(report, completedTurns)
        )
    }

    override fun observePortfolioHistory(): Flow<List<AiPortfolioHistoryEntry>> {
        return dao.observePortfolioHistory().map { entities ->
            entities.mapNotNull { it.toDomainOrNull() }
        }
    }

    override suspend fun getPortfolioHistory(): List<AiPortfolioHistoryEntry> {
        return dao.getPortfolioHistory().mapNotNull { it.toDomainOrNull() }
    }

    override suspend fun savePortfolioAnalysis(
        totalBalanceFormatted: String,
        totalInvestedFormatted: String,
        totalPnLFormatted: String,
        unrealizedPnLPercentFormatted: String,
        assetCount: Int,
        transactionCount: Int,
        report: AiPortfolioAnalysisReport,
        createdAtMillis: Long
    ): AiPortfolioHistoryEntry {
        val entity = AiPortfolioAnalysisHistoryEntity(
            createdAtMillis = createdAtMillis,
            totalBalanceFormatted = totalBalanceFormatted,
            totalInvestedFormatted = totalInvestedFormatted,
            totalPnLFormatted = totalPnLFormatted,
            unrealizedPnLPercentFormatted = unrealizedPnLPercentFormatted,
            assetCount = assetCount,
            transactionCount = transactionCount,
            healthRating = report.healthRating.name,
            headline = report.headline,
            reportJson = encodePortfolioReport(report)
        )
        val insertedId = dao.insertPortfolioAnalysis(entity)
        return AiPortfolioHistoryEntry(
            id = insertedId,
            createdAtMillis = entity.createdAtMillis,
            totalBalanceFormatted = entity.totalBalanceFormatted,
            totalInvestedFormatted = entity.totalInvestedFormatted,
            totalPnLFormatted = entity.totalPnLFormatted,
            unrealizedPnLPercentFormatted = entity.unrealizedPnLPercentFormatted,
            assetCount = entity.assetCount,
            transactionCount = entity.transactionCount,
            report = report,
            followUpTurns = emptyList()
        )
    }

    override suspend fun updatePortfolioFollowUps(
        historyId: Long,
        followUpTurns: List<AiFollowUpTurn>
    ) {
        val existing = dao.getPortfolioAnalysisById(historyId) ?: return
        val report = decodePortfolioReport(existing.reportJson) ?: return
        val completedTurns = sanitizePersistableFollowUps(followUpTurns)
        dao.updatePortfolioReportJson(
            id = historyId,
            reportJson = encodePortfolioReport(report, completedTurns)
        )
    }

    override suspend fun buildPortfolioHistoricalSummary(maxEntries: Int): List<String> {
        val entries = getPortfolioHistory()
            .take(maxEntries.coerceAtLeast(1))
            .asReversed()
        if (entries.isEmpty()) return emptyList()

        val formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.US)
        val zone = zoneIdProvider()
        return entries.map { entry ->
            val dateText = Instant.ofEpochMilli(entry.createdAtMillis)
                .atZone(zone)
                .format(formatter)
            val compactHeadline = entry.report.headline
                .replace('\n', ' ')
                .trim()
                .take(80)
            val scorePart = entry.report.healthScore?.let { " | score=$it/100" }.orEmpty()
            "$dateText | bal=${entry.totalBalanceFormatted} | inv=${entry.totalInvestedFormatted} | " +
                "pnl=${entry.totalPnLFormatted} (${entry.unrealizedPnLPercentFormatted}) | " +
                "assets=${entry.assetCount} | health=${entry.report.healthRating.name}$scorePart | " +
                "note=$compactHeadline"
        }
    }

    override fun observeComparisonHistory(): Flow<List<AiPortfolioComparisonHistoryEntry>> {
        return dao.observeComparisonHistory().map { entities ->
            entities.mapNotNull { it.toDomainOrNull() }
        }
    }

    override suspend fun getComparisonHistory(): List<AiPortfolioComparisonHistoryEntry> {
        return dao.getComparisonHistory().mapNotNull { it.toDomainOrNull() }
    }

    override suspend fun saveComparisonAnalysis(
        sideALabel: String,
        sideBLabel: String,
        sideBSubtitle: String,
        sideATotalFormatted: String,
        sideBTotalFormatted: String,
        payloadSha256: String,
        report: AiPortfolioComparisonReport,
        createdAtMillis: Long
    ): AiPortfolioComparisonHistoryEntry {
        val entity = AiComparisonAnalysisHistoryEntity(
            createdAtMillis = createdAtMillis,
            sideALabel = sideALabel,
            sideBLabel = sideBLabel,
            sideBSubtitle = sideBSubtitle,
            sideATotalFormatted = sideATotalFormatted,
            sideBTotalFormatted = sideBTotalFormatted,
            payloadSha256 = payloadSha256,
            headline = report.headline,
            reportJson = encodeComparisonReport(report)
        )
        val insertedId = dao.insertComparisonAnalysis(entity)
        return AiPortfolioComparisonHistoryEntry(
            id = insertedId,
            createdAtMillis = entity.createdAtMillis,
            sideALabel = entity.sideALabel,
            sideBLabel = entity.sideBLabel,
            sideBSubtitle = entity.sideBSubtitle,
            sideATotalFormatted = entity.sideATotalFormatted,
            sideBTotalFormatted = entity.sideBTotalFormatted,
            payloadSha256 = entity.payloadSha256,
            report = report
        )
    }

    override fun observeWhaleHistory(coinId: String): Flow<List<AiWhaleHistoryEntry>> {
        val normalizedCoinId = coinId.trim().lowercase(Locale.US)
        return dao.observeWhaleHistory(normalizedCoinId).map { entities ->
            entities.mapNotNull { it.toDomainOrNull() }
        }
    }

    override suspend fun getWhaleHistory(coinId: String): List<AiWhaleHistoryEntry> {
        val normalizedCoinId = coinId.trim().lowercase(Locale.US)
        return dao.getWhaleHistory(normalizedCoinId).mapNotNull { it.toDomainOrNull() }
    }

    override suspend fun saveWhaleAnalysis(
        coinId: String,
        coinSymbol: String,
        minThresholdUsd: Double,
        spotPriceFormatted: String,
        payloadSha256: String,
        report: AiWhaleAnalysisReport,
        createdAtMillis: Long
    ): AiWhaleHistoryEntry {
        val normalizedCoinId = coinId.trim().lowercase(Locale.US)
        val normalizedSymbol = coinSymbol.trim().uppercase(Locale.US)
        val entity = AiWhaleAnalysisHistoryEntity(
            coinId = normalizedCoinId,
            coinSymbol = normalizedSymbol,
            createdAtMillis = createdAtMillis,
            minThresholdUsd = minThresholdUsd,
            spotPriceFormatted = spotPriceFormatted,
            payloadSha256 = payloadSha256,
            headline = report.headline,
            reportJson = encodeWhaleReport(report)
        )
        val insertedId = dao.insertWhaleAnalysis(entity)
        return AiWhaleHistoryEntry(
            id = insertedId,
            coinId = normalizedCoinId,
            coinSymbol = normalizedSymbol,
            createdAtMillis = createdAtMillis,
            minThresholdUsd = minThresholdUsd,
            spotPriceFormatted = spotPriceFormatted,
            payloadSha256 = payloadSha256,
            report = report
        )
    }

    internal fun encodeChartReport(
        report: AiChartAnalysisReport,
        followUpTurns: List<AiFollowUpTurn> = emptyList()
    ): String {
        val obj = buildJsonObject {
            put("headline", report.headline)
            put("trendBias", report.trendBias.name)
            put("markdown", report.markdown)
            if (report.suggestedQuestions.isNotEmpty()) {
                putJsonArray("suggestedQuestions") {
                    report.suggestedQuestions.forEach { add(JsonPrimitive(it)) }
                }
            }
            report.dayTradePrompt?.takeIf { it.isNotBlank() }?.let {
                put("dayTradePrompt", it)
            }
            if (report.isMacroEnriched) {
                put("isMacroEnriched", true)
            }
            putFollowUpTurns(followUpTurns)
        }
        return obj.toString()
    }

    internal fun decodeChartReport(raw: String): AiChartAnalysisReport? {
        return runCatching {
            val obj = json.parseToJsonElement(raw).jsonObject
            decodeChartReportFromObject(obj)
        }.getOrNull()
    }

    private fun decodeChartReportFromObject(obj: JsonObject): AiChartAnalysisReport {
        val markdown = obj.optionalString("markdown") ?: legacyChartJsonToMarkdown(obj)
        return AiChartAnalysisReport(
            headline = obj.stringOrEmpty("headline"),
            trendBias = AiTrendBias.fromRaw(obj.stringOrEmpty("trendBias")),
            markdown = markdown,
            suggestedQuestions = obj.stringList("suggestedQuestions"),
            dayTradePrompt = obj.optionalString("dayTradePrompt"),
            isMacroEnriched = obj.optionalBoolean("isMacroEnriched") == true
        )
    }

    internal fun encodePortfolioReport(
        report: AiPortfolioAnalysisReport,
        followUpTurns: List<AiFollowUpTurn> = emptyList()
    ): String {
        val obj = buildJsonObject {
            put("headline", report.headline)
            put("healthRating", report.healthRating.name)
            report.healthScore?.let { put("healthScore", it) }
            report.diversificationScore?.let { put("diversificationScore", it) }
            report.riskScore?.let { put("riskScore", it) }
            put("markdown", report.markdown)
            if (report.suggestedQuestions.isNotEmpty()) {
                putJsonArray("suggestedQuestions") {
                    report.suggestedQuestions.forEach { add(JsonPrimitive(it)) }
                }
            }
            putFollowUpTurns(followUpTurns)
        }
        return obj.toString()
    }

    internal fun decodePortfolioReport(raw: String): AiPortfolioAnalysisReport? {
        return runCatching {
            val obj = json.parseToJsonElement(raw).jsonObject
            decodePortfolioReportFromObject(obj)
        }.getOrNull()
    }

    private fun decodePortfolioReportFromObject(obj: JsonObject): AiPortfolioAnalysisReport {
        val markdown = obj.optionalString("markdown") ?: legacyPortfolioJsonToMarkdown(obj)
        return AiPortfolioAnalysisReport(
            headline = obj.stringOrEmpty("headline"),
            healthRating = AiPortfolioHealth.fromRaw(obj.stringOrEmpty("healthRating")),
            healthScore = obj.optionalInt("healthScore")?.coerceIn(0, 100),
            diversificationScore = obj.optionalInt("diversificationScore")?.coerceIn(0, 100),
            riskScore = obj.optionalInt("riskScore")?.coerceIn(0, 100),
            markdown = markdown,
            suggestedQuestions = obj.stringList("suggestedQuestions")
        )
    }

    private fun sanitizePersistableFollowUps(turns: List<AiFollowUpTurn>): List<AiFollowUpTurn> =
        turns.filter { turn ->
            !turn.isStreaming &&
                turn.errorMessage == null &&
                turn.question.isNotBlank() &&
                turn.answerMarkdown.isNotBlank()
        }.map { turn ->
            turn.copy(isStreaming = false, errorMessage = null)
        }

    private fun JsonObjectBuilder.putFollowUpTurns(turns: List<AiFollowUpTurn>) {
        val sanitized = sanitizePersistableFollowUps(turns)
        if (sanitized.isEmpty()) return
        putJsonArray("followUpTurns") {
            sanitized.forEach { turn ->
                add(
                    buildJsonObject {
                        put("id", turn.id)
                        put("question", turn.question)
                        put("answerMarkdown", turn.answerMarkdown)
                        if (turn.suggestedQuestions.isNotEmpty()) {
                            putJsonArray("suggestedQuestions") {
                                turn.suggestedQuestions.forEach { add(JsonPrimitive(it)) }
                            }
                        }
                        turn.dayTradeVerdict?.let { verdict ->
                            put("dayTradeVerdict", verdict.name)
                        }
                        if (turn.groundingSources.isNotEmpty()) {
                            putJsonArray("groundingSources") {
                                turn.groundingSources.forEach { source ->
                                    add(
                                        buildJsonObject {
                                            put("title", source.title)
                                            put("uri", source.uri)
                                            source.domain?.takeIf { it.isNotBlank() }?.let {
                                                put("domain", it)
                                            }
                                        }
                                    )
                                }
                            }
                        }
                        if (turn.searchQueries.isNotEmpty()) {
                            putJsonArray("searchQueries") {
                                turn.searchQueries.forEach { add(JsonPrimitive(it)) }
                            }
                        }
                    }
                )
            }
        }
    }

    private fun decodeFollowUpTurns(obj: JsonObject): List<AiFollowUpTurn> {
        val arr = obj["followUpTurns"] as? JsonArray ?: return emptyList()
        return arr.mapIndexedNotNull { index, element ->
            val turnObj = element as? JsonObject ?: return@mapIndexedNotNull null
            val question = turnObj.optionalString("question") ?: return@mapIndexedNotNull null
            val answerMarkdown = turnObj.optionalString("answerMarkdown") ?: return@mapIndexedNotNull null
            val id = turnObj.optionalString("id") ?: "saved_turn_${index + 1}"
            val verdict = turnObj.optionalString("dayTradeVerdict")?.let { AiDayTradeVerdict.fromRaw(it) }
            val groundingSources = (turnObj["groundingSources"] as? JsonArray)
                ?.mapNotNull { sourceEl ->
                    val srcObj = sourceEl as? JsonObject ?: return@mapNotNull null
                    val title = srcObj.optionalString("title") ?: return@mapNotNull null
                    val uri = srcObj.optionalString("uri") ?: return@mapNotNull null
                    AiGroundingSource(
                        title = title,
                        uri = uri,
                        domain = srcObj.optionalString("domain")
                    )
                }.orEmpty()
            AiFollowUpTurn(
                id = id,
                question = question,
                answerMarkdown = answerMarkdown,
                suggestedQuestions = turnObj.stringList("suggestedQuestions"),
                dayTradeVerdict = verdict,
                groundingSources = groundingSources,
                searchQueries = turnObj.stringList("searchQueries"),
                isStreaming = false,
                errorMessage = null
            )
        }
    }

    private fun legacyChartJsonToMarkdown(obj: JsonObject): String = buildString {
        val summary = obj.stringOrEmpty("summary")
        if (summary.isNotBlank()) appendLine(summary).appendLine()
        val supports = obj.stringList("supportLevels")
        if (supports.isNotEmpty()) {
            appendLine("## Suportes")
            appendLine(supports.joinToString(" • ") { "`$it`" })
            appendLine()
        }
        val resistances = obj.stringList("resistanceLevels")
        if (resistances.isNotEmpty()) {
            appendLine("## Resistências")
            appendLine(resistances.joinToString(" • ") { "`$it`" })
            appendLine()
        }
        val observations = obj.stringList("keyObservations")
        if (observations.isNotEmpty()) {
            appendLine("## Observações")
            observations.forEach { appendLine("- $it") }
            appendLine()
        }
        val riskNote = obj.stringOrEmpty("riskNote")
        if (riskNote.isNotBlank()) {
            appendLine("> $riskNote")
        }
    }.trim()

    private fun legacyPortfolioJsonToMarkdown(obj: JsonObject): String = buildString {
        val summary = obj.stringOrEmpty("summary")
        if (summary.isNotBlank()) appendLine(summary).appendLine()
        val evolution = obj.optionalString("evolutionSummary")
        if (!evolution.isNullOrBlank()) {
            appendLine("## Evolução patrimonial")
            appendLine("![Evolução patrimonial](asset://wealth_evolution)")
            appendLine("> $evolution")
            appendLine()
        }
        val strengths = obj.stringList("strengths")
        if (strengths.isNotEmpty()) {
            appendLine("## Pontos fortes")
            strengths.forEach { appendLine("- $it") }
            appendLine()
        }
        val risks = obj.stringList("risksAndConcentration")
        if (risks.isNotEmpty()) {
            appendLine("## Riscos e concentração")
            risks.forEach { appendLine("- $it") }
            appendLine()
        }
        val ideas = obj.stringList("actionableIdeas")
        if (ideas.isNotEmpty()) {
            appendLine("## Propostas de melhoria")
            ideas.forEach { appendLine("- [ ] $it") }
            appendLine()
        }
        val disclaimer = obj.stringOrEmpty("disclaimer")
        if (disclaimer.isNotBlank()) {
            appendLine("> *$disclaimer*")
        }
    }.trim()

    private fun AiChartAnalysisHistoryEntity.toDomainOrNull(): AiChartHistoryEntry? {
        val obj = runCatching { json.parseToJsonElement(reportJson).jsonObject }.getOrNull() ?: return null
        val decoded = runCatching { decodeChartReportFromObject(obj) }.getOrNull() ?: return null
        val turns = decodeFollowUpTurns(obj)
        return AiChartHistoryEntry(
            id = id,
            coinId = coinId,
            coinSymbol = coinSymbol,
            timeframeLabel = timeframeLabel,
            chartTypeLabel = chartTypeLabel,
            priceFormatted = priceFormatted,
            createdAtMillis = createdAtMillis,
            dayKey = dayKey,
            report = decoded,
            followUpTurns = turns
        )
    }

    private fun AiPortfolioAnalysisHistoryEntity.toDomainOrNull(): AiPortfolioHistoryEntry? {
        val obj = runCatching { json.parseToJsonElement(reportJson).jsonObject }.getOrNull() ?: return null
        val decoded = runCatching { decodePortfolioReportFromObject(obj) }.getOrNull() ?: return null
        val turns = decodeFollowUpTurns(obj)
        return AiPortfolioHistoryEntry(
            id = id,
            createdAtMillis = createdAtMillis,
            totalBalanceFormatted = totalBalanceFormatted,
            totalInvestedFormatted = totalInvestedFormatted,
            totalPnLFormatted = totalPnLFormatted,
            unrealizedPnLPercentFormatted = unrealizedPnLPercentFormatted,
            assetCount = assetCount,
            transactionCount = transactionCount,
            report = decoded,
            followUpTurns = turns
        )
    }

    internal fun encodeComparisonReport(report: AiPortfolioComparisonReport): String {
        val obj = buildJsonObject {
            put("headline", report.headline)
            put("structuralRiskDifference", report.structuralRiskDifference)
            put("liquidityAndStablecoinDifference", report.liquidityAndStablecoinDifference)
            put("sectorAndNetworkDifference", report.sectorAndNetworkDifference)
            if (report.sideAStrengths.isNotEmpty()) {
                putJsonArray("sideAStrengths") {
                    report.sideAStrengths.forEach { add(JsonPrimitive(it)) }
                }
            }
            if (report.sideBStrengths.isNotEmpty()) {
                putJsonArray("sideBStrengths") {
                    report.sideBStrengths.forEach { add(JsonPrimitive(it)) }
                }
            }
            if (report.educationalPills.isNotEmpty()) {
                putJsonArray("educationalPills") {
                    report.educationalPills.forEach { pill ->
                        add(
                            buildJsonObject {
                                put("title", pill.title)
                                put("category", pill.category)
                                put("explanation", pill.explanation)
                            }
                        )
                    }
                }
            }
            put("disclaimer", report.disclaimer)
        }
        return obj.toString()
    }

    private fun AiComparisonAnalysisHistoryEntity.toDomainOrNull(): AiPortfolioComparisonHistoryEntry? {
        val obj = runCatching { json.parseToJsonElement(reportJson).jsonObject }.getOrNull() ?: return null
        val pills = (obj["educationalPills"] as? JsonArray)?.mapNotNull { el ->
            val pillObj = el as? JsonObject ?: return@mapNotNull null
            val title = pillObj.optionalString("title") ?: return@mapNotNull null
            val explanation = pillObj.optionalString("explanation") ?: return@mapNotNull null
            AiEducationalPill(
                title = title,
                category = pillObj.optionalString("category") ?: "Web3",
                explanation = explanation
            )
        }.orEmpty()
        val report = AiPortfolioComparisonReport(
            headline = obj.stringOrEmpty("headline").ifBlank { headline },
            structuralRiskDifference = obj.stringOrEmpty("structuralRiskDifference"),
            liquidityAndStablecoinDifference = obj.stringOrEmpty("liquidityAndStablecoinDifference"),
            sectorAndNetworkDifference = obj.stringOrEmpty("sectorAndNetworkDifference"),
            sideAStrengths = obj.stringList("sideAStrengths"),
            sideBStrengths = obj.stringList("sideBStrengths"),
            educationalPills = pills,
            disclaimer = obj.stringOrEmpty("disclaimer")
        )
        return AiPortfolioComparisonHistoryEntry(
            id = id,
            createdAtMillis = createdAtMillis,
            sideALabel = sideALabel,
            sideBLabel = sideBLabel,
            sideBSubtitle = sideBSubtitle,
            sideATotalFormatted = sideATotalFormatted,
            sideBTotalFormatted = sideBTotalFormatted,
            payloadSha256 = payloadSha256,
            report = report
        )
    }

    internal fun encodeWhaleReport(report: AiWhaleAnalysisReport): String {
        val obj = buildJsonObject {
            put("headline", report.headline)
            put("institutionalBias", report.institutionalBias.name)
            put("confidenceScore", report.confidenceScore)
            put("exchangeFlowAnalysis", report.exchangeFlowAnalysis)
            put("orderBookWallAnalysis", report.orderBookWallAnalysis)
            put("onChainActivitySummary", report.onChainActivitySummary)
            if (report.keySignals.isNotEmpty()) {
                putJsonArray("keySignals") {
                    report.keySignals.forEach { add(JsonPrimitive(it)) }
                }
            }
            if (report.riskNotes.isNotEmpty()) {
                putJsonArray("riskNotes") {
                    report.riskNotes.forEach { add(JsonPrimitive(it)) }
                }
            }
            if (report.educationalPills.isNotEmpty()) {
                putJsonArray("educationalPills") {
                    report.educationalPills.forEach { pill ->
                        add(
                            buildJsonObject {
                                put("title", pill.title)
                                put("category", pill.category)
                                put("explanation", pill.explanation)
                            }
                        )
                    }
                }
            }
            put("disclaimer", report.disclaimer)
        }
        return obj.toString()
    }

    private fun AiWhaleAnalysisHistoryEntity.toDomainOrNull(): AiWhaleHistoryEntry? {
        val obj = runCatching { json.parseToJsonElement(reportJson).jsonObject }.getOrNull() ?: return null
        val pills = (obj["educationalPills"] as? JsonArray)?.mapNotNull { el ->
            val pillObj = el as? JsonObject ?: return@mapNotNull null
            val title = pillObj.optionalString("title") ?: return@mapNotNull null
            val explanation = pillObj.optionalString("explanation") ?: return@mapNotNull null
            AiEducationalPill(
                title = title,
                category = pillObj.optionalString("category") ?: "On-Chain",
                explanation = explanation
            )
        }.orEmpty()
        val report = AiWhaleAnalysisReport(
            headline = obj.stringOrEmpty("headline").ifBlank { headline },
            institutionalBias = AiWhaleBias.fromRaw(obj.stringOrEmpty("institutionalBias")),
            confidenceScore = (obj.optionalInt("confidenceScore") ?: 5).coerceIn(0, 10),
            exchangeFlowAnalysis = obj.stringOrEmpty("exchangeFlowAnalysis"),
            orderBookWallAnalysis = obj.stringOrEmpty("orderBookWallAnalysis"),
            onChainActivitySummary = obj.stringOrEmpty("onChainActivitySummary"),
            keySignals = obj.stringList("keySignals"),
            riskNotes = obj.stringList("riskNotes"),
            educationalPills = pills,
            disclaimer = obj.stringOrEmpty("disclaimer")
        )
        return AiWhaleHistoryEntry(
            id = id,
            coinId = coinId,
            coinSymbol = coinSymbol,
            createdAtMillis = createdAtMillis,
            minThresholdUsd = minThresholdUsd,
            spotPriceFormatted = spotPriceFormatted,
            payloadSha256 = payloadSha256,
            report = report
        )
    }

    private fun JsonObject.stringOrEmpty(key: String): String {
        val primitive = this[key] as? JsonPrimitive ?: return ""
        return primitive.contentOrNull.orEmpty()
    }

    private fun JsonObject.optionalString(key: String): String? {
        val primitive = this[key] as? JsonPrimitive ?: return null
        return primitive.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
    }

    private fun JsonObject.optionalInt(key: String): Int? {
        val primitive = this[key] as? JsonPrimitive ?: return null
        return primitive.intOrNull ?: primitive.doubleOrNull?.toInt()
    }

    private fun JsonObject.optionalBoolean(key: String): Boolean? {
        val primitive = this[key] as? JsonPrimitive ?: return null
        return primitive.contentOrNull?.toBooleanStrictOrNull()
    }

    private fun JsonObject.stringList(key: String): List<String> {
        val arr = this[key] as? JsonArray ?: return emptyList()
        return arr.mapNotNull { element ->
            (element as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
        }
    }
}
