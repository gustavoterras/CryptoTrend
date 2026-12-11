package br.com.terras.app.cryptotrend.ai

import android.util.Log
import br.com.terras.app.common.ai.AiAnalysisStreamEvent
import br.com.terras.app.common.ai.AiEducationalPill
import br.com.terras.app.common.ai.AiMarkdownParser
import br.com.terras.app.common.ai.AiOnChainDiagnosticReport
import br.com.terras.app.common.ai.AiOnChainDiagnosticRequest
import br.com.terras.app.common.ai.AiPortfolioComparisonReport
import br.com.terras.app.common.ai.AiPortfolioComparisonRequest
import br.com.terras.app.common.ai.AiPortfolioHealth
import br.com.terras.app.common.ai.AiWhaleAnalysisReport
import br.com.terras.app.common.ai.AiWhaleAnalysisRequest
import br.com.terras.app.common.ai.AiWhaleBias
import com.google.firebase.Firebase
import com.google.firebase.ai.TemplateGenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.PublicPreviewAPI
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG_ONCHAIN_AI = "OnChainAiEngine"
private const val ONCHAIN_DIAGNOSTIC_TEMPLATE_ID = "onchain-diagnostic-v1"
private const val PORTFOLIO_COMPARISON_TEMPLATE_ID = "portfolio-comparison-v1"
private const val WHALE_ANALYSIS_TEMPLATE_ID = "whale-analysis-v1"
private const val AI_TIMEOUT_MS = 60_000L

/**
 * Structured Gemini AI engine for Watch-Only Omnichain Wallet Diagnostics and
 * Portfolio Comparisons using dedicated Firebase AI Logic Server Prompt Templates
 * (`onchain-diagnostic-v1` and `portfolio-comparison-v1`) in Template-Only Mode.
 *
 * - Token economy: sends only aggregated JSON metrics (never raw tx lists)
 *   and caches responses in memory by SHA-256 payload hash + language.
 * - Server-side prompt & JSON schema enforcement: prompts, model configuration,
 *   and `output.format: json` schemas live on Firebase AI Logic server templates.
 */
@Singleton
@OptIn(PublicPreviewAPI::class)
class OnChainAiStructuredEngine @Inject constructor() {

    private val templateModel: TemplateGenerativeModel by lazy {
        Firebase.ai.templateGenerativeModel()
    }

    private val diagnosticCache = ConcurrentHashMap<String, AiOnChainDiagnosticReport>()
    private val comparisonCache = ConcurrentHashMap<String, AiPortfolioComparisonReport>()
    private val whaleCache = ConcurrentHashMap<String, AiWhaleAnalysisReport>()

    fun analyzeOnChainWalletStream(
        request: AiOnChainDiagnosticRequest
    ): Flow<AiAnalysisStreamEvent<AiOnChainDiagnosticReport>> = flow {
        val isPt = request.languageTag.startsWith("pt", ignoreCase = true)
        val cacheKey = "${request.payloadSha256}|${if (isPt) "pt" else "en"}"
        diagnosticCache[cacheKey]?.let { cached ->
            emit(AiAnalysisStreamEvent.Completed(cached))
            return@flow
        }

        val inputs = buildDiagnosticInputs(request, isPt)
        val rawJson = executeTemplateStream(
            templateId = ONCHAIN_DIAGNOSTIC_TEMPLATE_ID,
            inputs = inputs,
            isPt = isPt,
            operationLabel = "on-chain diagnostic"
        )
        val parsed = parseDiagnosticReport(rawJson, isPt)
        if (diagnosticCache.size > 32) {
            diagnosticCache.clear()
        }
        diagnosticCache[cacheKey] = parsed
        emit(AiAnalysisStreamEvent.Completed(parsed))
    }

    fun comparePortfoliosStream(
        request: AiPortfolioComparisonRequest
    ): Flow<AiAnalysisStreamEvent<AiPortfolioComparisonReport>> = flow {
        val isPt = request.languageTag.startsWith("pt", ignoreCase = true)
        val cacheKey = "${request.payloadSha256}|${if (isPt) "pt" else "en"}"
        comparisonCache[cacheKey]?.let { cached ->
            emit(AiAnalysisStreamEvent.Completed(cached))
            return@flow
        }

        val inputs = buildComparisonInputs(request, isPt)
        val rawJson = executeTemplateStream(
            templateId = PORTFOLIO_COMPARISON_TEMPLATE_ID,
            inputs = inputs,
            isPt = isPt,
            operationLabel = "portfolio comparison"
        )
        val parsed = parseComparisonReport(rawJson, isPt)
        if (comparisonCache.size > 32) {
            comparisonCache.clear()
        }
        comparisonCache[cacheKey] = parsed
        emit(AiAnalysisStreamEvent.Completed(parsed))
    }

    fun analyzeWhaleActivityStream(
        request: AiWhaleAnalysisRequest
    ): Flow<AiAnalysisStreamEvent<AiWhaleAnalysisReport>> = flow {
        val isPt = request.languageTag.startsWith("pt", ignoreCase = true)
        val cacheKey = "${request.coinId}|${request.payloadSha256}|${if (isPt) "pt" else "en"}"
        whaleCache[cacheKey]?.let { cached ->
            emit(AiAnalysisStreamEvent.Completed(cached))
            return@flow
        }

        val inputs = buildWhaleInputs(request, isPt)
        val rawJson = executeTemplateStream(
            templateId = WHALE_ANALYSIS_TEMPLATE_ID,
            inputs = inputs,
            isPt = isPt,
            operationLabel = "whale analysis"
        )
        val parsed = parseWhaleReport(rawJson, isPt)
        if (whaleCache.size > 32) {
            whaleCache.clear()
        }
        whaleCache[cacheKey] = parsed
        emit(AiAnalysisStreamEvent.Completed(parsed))
    }

    private suspend fun executeTemplateStream(
        templateId: String,
        inputs: Map<String, Any>,
        isPt: Boolean,
        operationLabel: String
    ): String {
        val buffer = StringBuilder()
        return try {
            withTimeout(AI_TIMEOUT_MS) {
                templateModel.generateContentStream(
                    templateId = templateId,
                    inputs = inputs
                ).collect { chunk ->
                    chunk.text?.let { buffer.append(it) }
                }
            }
            buffer.toString().trim().takeIf { it.isNotBlank() }
                ?: throw IllegalStateException(emptyResponseMessage(isPt))
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG_ONCHAIN_AI, "Template $templateId timed out for $operationLabel", e)
            throw IllegalStateException(timeoutMessage(isPt), e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG_ONCHAIN_AI, "Template $templateId failed for $operationLabel", e)
            throw IllegalStateException(friendlyErrorMessage(e, templateId, isPt), e)
        }
    }

    internal fun buildDiagnosticInputs(
        request: AiOnChainDiagnosticRequest,
        isPt: Boolean
    ): Map<String, Any> = mapOf(
        "responseLanguage" to if (isPt) "Portuguese (Brazil)" else "English",
        "walletLabel" to request.walletLabel,
        "networkFamilyLabel" to request.networkFamilyLabel,
        "totalValueUsdFormatted" to request.totalValueUsdFormatted,
        "totalValueBrlFormatted" to request.totalValueBrlFormatted,
        "l1AllocationPercent" to formatPct(request.l1AllocationPercent),
        "l2AllocationPercent" to formatPct(request.l2AllocationPercent),
        "stablecoinPercent" to formatPct(request.stablecoinPercent),
        "recentTransactionCount" to request.recentTransactionCount,
        "averageTxPerWeek" to formatDec1(request.averageTxPerWeek),
        "estimatedFeesUsdFormatted" to request.estimatedFeesUsdFormatted,
        "chainAllocationsSummaryJson" to request.chainAllocationsSummaryJson,
        "holdingsSummaryJson" to request.holdingsSummaryJson
    )

    internal fun buildComparisonInputs(
        request: AiPortfolioComparisonRequest,
        isPt: Boolean
    ): Map<String, Any> = mapOf(
        "responseLanguage" to if (isPt) "Portuguese (Brazil)" else "English",
        "sideALabel" to request.sideALabel,
        "sideBLabel" to request.sideBLabel,
        "comparisonSummaryJson" to request.comparisonSummaryJson
    )

    internal fun buildWhaleInputs(
        request: AiWhaleAnalysisRequest,
        isPt: Boolean
    ): Map<String, Any> = mapOf(
        "responseLanguage" to if (isPt) "Portuguese (Brazil)" else "English",
        "coinName" to request.coinName,
        "coinSymbol" to request.coinSymbol.uppercase(Locale.US),
        "spotPriceFormatted" to request.spotPriceFormatted,
        "minThresholdUsd" to String.format(Locale.US, "%.0f", request.minThresholdUsd),
        "exchangeFlowSummaryJson" to request.exchangeFlowSummaryJson,
        "orderBookWallsJson" to request.orderBookWallsJson,
        "topWhaleMovesJson" to request.topWhaleMovesJson,
        "watchlistSummaryJson" to request.watchlistSummaryJson
    )

    private fun parseDiagnosticReport(
        rawResponse: String,
        isPt: Boolean
    ): AiOnChainDiagnosticReport {
        val json = extractJsonObject(rawResponse)
        return AiOnChainDiagnosticReport(
            headline = json.optString("headline").trim().ifEmpty {
                if (isPt) "Diagnóstico estrutural da carteira on-chain" else "On-chain wallet structural diagnostic"
            },
            diversificationScore = json.optInt("diversificationScore", 5).coerceIn(0, 10),
            healthRating = AiPortfolioHealth.fromRaw(json.optString("healthRating", "BALANCED")),
            assetConcentrationSummary = json.optString("assetConcentrationSummary").trim(),
            omnichainDistributionSummary = json.optString("omnichainDistributionSummary").trim(),
            behaviorAndGasSummary = json.optString("behaviorAndGasSummary").trim(),
            structuralRisks = parseStringList(json.optJSONArray("structuralRisks")),
            educationalPills = parseEducationalPills(json.optJSONArray("educationalPills")),
            disclaimer = json.optString("disclaimer").trim().ifEmpty {
                defaultDisclaimer(isPt)
            }
        )
    }

    private fun parseComparisonReport(
        rawResponse: String,
        isPt: Boolean
    ): AiPortfolioComparisonReport {
        val json = extractJsonObject(rawResponse)
        return AiPortfolioComparisonReport(
            headline = json.optString("headline").trim().ifEmpty {
                if (isPt) "Comparativo estrutural entre carteiras" else "Structural portfolio comparison"
            },
            structuralRiskDifference = json.optString("structuralRiskDifference").trim(),
            liquidityAndStablecoinDifference = json.optString("liquidityAndStablecoinDifference").trim(),
            sectorAndNetworkDifference = json.optString("sectorAndNetworkDifference").trim(),
            sideAStrengths = parseStringList(json.optJSONArray("sideAStrengths")),
            sideBStrengths = parseStringList(json.optJSONArray("sideBStrengths")),
            educationalPills = parseEducationalPills(json.optJSONArray("educationalPills")),
            disclaimer = json.optString("disclaimer").trim().ifEmpty {
                defaultDisclaimer(isPt)
            }
        )
    }

    internal fun parseWhaleReport(
        rawResponse: String,
        isPt: Boolean
    ): AiWhaleAnalysisReport {
        val json = extractJsonObject(rawResponse)
        return AiWhaleAnalysisReport(
            headline = json.optString("headline").trim().ifEmpty {
                if (isPt) "Leitura institucional e fluxo de baleias" else "Institutional whale flow reading"
            },
            institutionalBias = AiWhaleBias.fromRaw(json.optString("institutionalBias", "NEUTRAL")),
            confidenceScore = json.optInt("confidenceScore", 5).coerceIn(0, 10),
            exchangeFlowAnalysis = json.optString("exchangeFlowAnalysis").trim(),
            orderBookWallAnalysis = json.optString("orderBookWallAnalysis").trim(),
            onChainActivitySummary = json.optString("onChainActivitySummary").trim(),
            keySignals = parseStringList(json.optJSONArray("keySignals")),
            riskNotes = parseStringList(json.optJSONArray("riskNotes")),
            educationalPills = parseEducationalPills(json.optJSONArray("educationalPills")),
            disclaimer = json.optString("disclaimer").trim().ifEmpty {
                defaultDisclaimer(isPt)
            }
        )
    }

    private fun extractJsonObject(raw: String): JSONObject {
        val cleaned = AiMarkdownParser.stripOuterCodeFence(raw).trim()
        if (cleaned.startsWith("{") && cleaned.endsWith("}")) {
            return JSONObject(cleaned)
        }
        val firstBrace = cleaned.indexOf('{')
        val lastBrace = cleaned.lastIndexOf('}')
        if (firstBrace >= 0 && lastBrace > firstBrace) {
            return JSONObject(cleaned.substring(firstBrace, lastBrace + 1))
        }
        return JSONObject(cleaned)
    }

    private fun parseStringList(array: JSONArray?): List<String> {
        if (array == null) return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val value = array.optString(i).trim()
                if (value.isNotEmpty()) add(value)
            }
        }
    }

    private fun parseEducationalPills(array: JSONArray?): List<AiEducationalPill> {
        if (array == null) return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i)
                if (obj != null) {
                    val title = obj.optString("title").trim()
                    val explanation = obj.optString("explanation").trim()
                    val category = obj.optString("category").trim().ifEmpty { "Web3" }
                    if (title.isNotEmpty() && explanation.isNotEmpty()) {
                        add(AiEducationalPill(title = title, category = category, explanation = explanation))
                    }
                    continue
                }
                val raw = array.optString(i).trim()
                if (raw.isEmpty()) continue
                val parts = raw.split("|").map { it.trim() }.filter { it.isNotEmpty() }
                when {
                    parts.size >= 3 -> add(
                        AiEducationalPill(
                            category = parts[0],
                            title = parts[1],
                            explanation = parts.drop(2).joinToString(" | ")
                        )
                    )
                    parts.size == 2 -> add(
                        AiEducationalPill(
                            category = "Web3",
                            title = parts[0],
                            explanation = parts[1]
                        )
                    )
                    else -> {
                        val colonIdx = raw.indexOf(':')
                        if (colonIdx in 2..60 && colonIdx < raw.length - 1) {
                            add(
                                AiEducationalPill(
                                    category = "Web3",
                                    title = raw.substring(0, colonIdx).trim(),
                                    explanation = raw.substring(colonIdx + 1).trim()
                                )
                            )
                        } else {
                            add(
                                AiEducationalPill(
                                    category = "Web3",
                                    title = "Web3",
                                    explanation = raw
                                )
                            )
                        }
                    }
                }
            }
        }
    }

    private fun formatPct(value: Double): String = String.format(Locale.US, "%.1f%%", value)
    private fun formatDec1(value: Double): String = String.format(Locale.US, "%.1f", value)

    private fun defaultDisclaimer(isPt: Boolean): String = if (isPt) {
        "Conteúdo estritamente educacional e analítico. Não constitui recomendação de compra ou venda."
    } else {
        "Strictly educational and analytical content. This is not financial, buy, or sell advice."
    }

    private fun emptyResponseMessage(isPt: Boolean): String = if (isPt) {
        "A IA retornou uma resposta vazia. Tente novamente."
    } else {
        "The AI returned an empty response. Please try again."
    }

    private fun timeoutMessage(isPt: Boolean): String = if (isPt) {
        "A análise com IA expirou após 60 segundos. Tente novamente em instantes."
    } else {
        "AI analysis timed out after 60 seconds. Please try again shortly."
    }

    private fun friendlyErrorMessage(
        e: Throwable,
        templateId: String,
        isPt: Boolean
    ): String {
        val msg = e.message.orEmpty()
        return when {
            msg.contains("NOT_FOUND", ignoreCase = true) ||
                msg.contains("404", ignoreCase = true) ||
                msg.contains("Template not found", ignoreCase = true) -> {
                if (isPt) {
                    "O template '$templateId' ainda não foi publicado no Firebase AI Logic."
                } else {
                    "Template '$templateId' has not been published in Firebase AI Logic yet."
                }
            }
            msg.contains("503", ignoreCase = true) ||
                msg.contains("429", ignoreCase = true) ||
                msg.contains("high demand", ignoreCase = true) ||
                msg.contains("overloaded", ignoreCase = true) ||
                msg.contains("unavailable", ignoreCase = true) -> {
                if (isPt) {
                    "O modelo de IA está com alta demanda no momento. Tente novamente em alguns instantes."
                } else {
                    "The AI model is experiencing high demand right now. Please try again in a moment."
                }
            }
            else -> e.localizedMessage?.takeIf { it.isNotBlank() } ?: if (isPt) {
                "Não foi possível concluir a análise on-chain com IA."
            } else {
                "Unable to complete the on-chain AI analysis."
            }
        }
    }
}
