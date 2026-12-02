package br.com.terras.app.database.ai

import br.com.terras.app.common.ai.AiAnalysisHistoryRepository
import br.com.terras.app.common.ai.AiChartAnalysisReport
import br.com.terras.app.common.ai.AiChartHistoryEntry
import br.com.terras.app.common.ai.AiPortfolioAnalysisReport
import br.com.terras.app.common.ai.AiPortfolioHealth
import br.com.terras.app.common.ai.AiPortfolioHistoryEntry
import br.com.terras.app.common.ai.AiTrendBias
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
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
            report = report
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
            report = report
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

    internal fun encodeChartReport(report: AiChartAnalysisReport): String {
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
        }
        return obj.toString()
    }

    internal fun decodeChartReport(raw: String): AiChartAnalysisReport? {
        return runCatching {
            val obj = json.parseToJsonElement(raw).jsonObject
            val markdown = obj.optionalString("markdown") ?: legacyChartJsonToMarkdown(obj)
            AiChartAnalysisReport(
                headline = obj.stringOrEmpty("headline"),
                trendBias = AiTrendBias.fromRaw(obj.stringOrEmpty("trendBias")),
                markdown = markdown,
                suggestedQuestions = obj.stringList("suggestedQuestions"),
                dayTradePrompt = obj.optionalString("dayTradePrompt")
            )
        }.getOrNull()
    }

    internal fun encodePortfolioReport(report: AiPortfolioAnalysisReport): String {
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
        }
        return obj.toString()
    }

    internal fun decodePortfolioReport(raw: String): AiPortfolioAnalysisReport? {
        return runCatching {
            val obj = json.parseToJsonElement(raw).jsonObject
            val markdown = obj.optionalString("markdown") ?: legacyPortfolioJsonToMarkdown(obj)
            AiPortfolioAnalysisReport(
                headline = obj.stringOrEmpty("headline"),
                healthRating = AiPortfolioHealth.fromRaw(obj.stringOrEmpty("healthRating")),
                healthScore = obj.optionalInt("healthScore")?.coerceIn(0, 100),
                diversificationScore = obj.optionalInt("diversificationScore")?.coerceIn(0, 100),
                riskScore = obj.optionalInt("riskScore")?.coerceIn(0, 100),
                markdown = markdown,
                suggestedQuestions = obj.stringList("suggestedQuestions")
            )
        }.getOrNull()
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
        val decoded = decodeChartReport(reportJson) ?: return null
        return AiChartHistoryEntry(
            id = id,
            coinId = coinId,
            coinSymbol = coinSymbol,
            timeframeLabel = timeframeLabel,
            chartTypeLabel = chartTypeLabel,
            priceFormatted = priceFormatted,
            createdAtMillis = createdAtMillis,
            dayKey = dayKey,
            report = decoded
        )
    }

    private fun AiPortfolioAnalysisHistoryEntity.toDomainOrNull(): AiPortfolioHistoryEntry? {
        val decoded = decodePortfolioReport(reportJson) ?: return null
        return AiPortfolioHistoryEntry(
            id = id,
            createdAtMillis = createdAtMillis,
            totalBalanceFormatted = totalBalanceFormatted,
            totalInvestedFormatted = totalInvestedFormatted,
            totalPnLFormatted = totalPnLFormatted,
            unrealizedPnLPercentFormatted = unrealizedPnLPercentFormatted,
            assetCount = assetCount,
            transactionCount = transactionCount,
            report = decoded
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

    private fun JsonObject.stringList(key: String): List<String> {
        val arr = this[key] as? JsonArray ?: return emptyList()
        return arr.mapNotNull { element ->
            (element as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
        }
    }
}
