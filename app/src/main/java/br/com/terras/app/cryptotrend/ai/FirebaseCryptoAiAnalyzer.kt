package br.com.terras.app.cryptotrend.ai

import android.util.Log
import br.com.terras.app.common.ai.AiChartAnalysisReport
import br.com.terras.app.common.ai.AiChartAnalysisRequest
import br.com.terras.app.common.ai.AiPortfolioAnalysisReport
import br.com.terras.app.common.ai.AiPortfolioAnalysisRequest
import br.com.terras.app.common.ai.AiPortfolioHealth
import br.com.terras.app.common.ai.AiTrendBias
import br.com.terras.app.common.ai.CryptoAiAnalyzer
import com.google.firebase.Firebase
import com.google.firebase.ai.TemplateGenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.appcheck.FirebaseAppCheck
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "FirebaseCryptoAi"
private const val CHART_TEMPLATE_ID = "chart-analysis-v1"
private const val PORTFOLIO_TEMPLATE_ID = "portfolio-analysis-v1"
private const val AI_TIMEOUT_MS = 120_000L

@Singleton
@OptIn(PublicPreviewAPI::class)
class FirebaseCryptoAiAnalyzer @Inject constructor() : CryptoAiAnalyzer {

    private val templateModel: TemplateGenerativeModel by lazy {
        Firebase.ai.templateGenerativeModel()
    }

    override suspend fun analyzeChart(request: AiChartAnalysisRequest): AiChartAnalysisReport {
        val inputs = buildChartInputs(request)
        val isPt = request.languageTag.startsWith("pt", ignoreCase = true)
        return try {
            preflightAppCheckToken()
            val response = withTimeout(AI_TIMEOUT_MS) {
                templateModel.generateContent(
                    templateId = CHART_TEMPLATE_ID,
                    inputs = inputs
                )
            }
            val jsonText = response.text?.takeIf { it.isNotBlank() }
                ?: throw IllegalStateException(
                    if (isPt) "A IA retornou uma resposta vazia." else "The AI returned an empty response."
                )
            parseChartReport(jsonText, isPt)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Chart AI analysis timed out", e)
            throw IllegalStateException(
                if (isPt) {
                    "A análise do gráfico expirou após 120 segundos. Tente novamente."
                } else {
                    "Chart analysis timed out after 120 seconds. Please try again."
                },
                e
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Chart AI analysis failed", e)
            val friendlyMsg = mapFriendlyError(
                e = e,
                isPt = isPt,
                defaultPt = "Falha ao gerar análise gráfica.",
                defaultEn = "Failed to generate chart analysis."
            )
            throw IllegalStateException(friendlyMsg, e)
        }
    }

    override suspend fun analyzePortfolio(request: AiPortfolioAnalysisRequest): AiPortfolioAnalysisReport {
        val inputs = buildPortfolioInputs(request)
        val isPt = request.languageTag.startsWith("pt", ignoreCase = true)
        return try {
            preflightAppCheckToken()
            val response = withTimeout(AI_TIMEOUT_MS) {
                templateModel.generateContent(
                    templateId = PORTFOLIO_TEMPLATE_ID,
                    inputs = inputs
                )
            }
            val jsonText = response.text?.takeIf { it.isNotBlank() }
                ?: throw IllegalStateException(
                    if (isPt) "A IA retornou uma resposta vazia." else "The AI returned an empty response."
                )
            parsePortfolioReport(jsonText, isPt)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Portfolio AI analysis timed out", e)
            throw IllegalStateException(
                if (isPt) {
                    "A análise do portfólio expirou após 120 segundos. Tente novamente."
                } else {
                    "Portfolio analysis timed out after 120 seconds. Please try again."
                },
                e
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Portfolio AI analysis failed", e)
            val friendlyMsg = mapFriendlyError(
                e = e,
                isPt = isPt,
                defaultPt = "Falha ao gerar análise do portfólio.",
                defaultEn = "Failed to generate portfolio analysis."
            )
            throw IllegalStateException(friendlyMsg, e)
        }
    }

    internal fun buildChartInputs(request: AiChartAnalysisRequest): Map<String, Any> {
        val isPt = request.languageTag.startsWith("pt", ignoreCase = true)
        val responseLanguage = if (isPt) "Portuguese (Brazil)" else "English"
        val periodsText = if (request.periodChanges.isEmpty()) {
            "N/A"
        } else {
            request.periodChanges.joinToString(", ") { "${it.first}: ${it.second}" }
        }

        return buildMap {
            put("responseLanguage", responseLanguage)
            put("coinName", request.coinName)
            put("coinSymbol", request.coinSymbol.uppercase(Locale.US))
            put("coinId", request.coinId)
            put("currentPriceFormatted", request.currentPriceFormatted)
            put("timeframeLabel", request.timeframeLabel)
            put("chartTypeLabel", request.chartTypeLabel)
            put("chartPointsCount", request.chartPointsCount)
            put("change24hFormatted", request.change24hFormatted)
            put("high24hFormatted", request.high24hFormatted)
            put("low24hFormatted", request.low24hFormatted)
            put("volume24hFormatted", request.volume24hFormatted)
            put("periodsText", periodsText)
            put("periodStartPriceFormatted", request.periodStartPriceFormatted)
            put("periodEndPriceFormatted", request.periodEndPriceFormatted)
            put("periodMinPriceFormatted", request.periodMinPriceFormatted)
            put("periodMaxPriceFormatted", request.periodMaxPriceFormatted)
            put("periodChangePercentFormatted", request.periodChangePercentFormatted)
            put("sampledPointsSummary", request.sampledPointsSummary)
            request.orderBookSummary?.takeIf { it.isNotBlank() }?.let {
                put("orderBookSummary", it)
            }
            request.portfolioPositionSummary?.takeIf { it.isNotBlank() }?.let {
                put("portfolioPositionSummary", it)
            }
        }
    }

    internal fun buildPortfolioInputs(request: AiPortfolioAnalysisRequest): Map<String, Any> {
        val isPt = request.languageTag.startsWith("pt", ignoreCase = true)
        val responseLanguage = if (isPt) "Portuguese (Brazil)" else "English"

        val holdingsText = if (request.holdings.isEmpty()) {
            "- No open holdings (all positions currently closed)."
        } else {
            request.holdings.joinToString(separator = "\n") { h ->
                val allocStr = String.format(Locale.US, "%.1f%%", h.allocationPercent)
                "- ${h.name} (${h.symbol}): allocation=$allocStr, currentValue=${h.currentValueFormatted}, " +
                    "invested=${h.investedFormatted}, avgBuy=${h.averageBuyPriceFormatted}, " +
                    "currentPrice=${h.currentPriceFormatted}, unrealizedPnL=${h.unrealizedPnLFormatted} (${h.unrealizedPnLPercentFormatted}), " +
                    "24h=${h.change24hPercentFormatted}"
            }
        }

        return buildMap {
            put("responseLanguage", responseLanguage)
            put("totalBalanceFormatted", request.totalBalanceFormatted)
            put("totalInvestedFormatted", request.totalInvestedFormatted)
            put("totalPnLFormatted", request.totalPnLFormatted)
            put("unrealizedPnLPercentFormatted", request.unrealizedPnLPercentFormatted)
            put("realizedPnLFormatted", request.realizedPnLFormatted)
            put("change24hFormatted", request.change24hFormatted)
            put("assetCount", request.assetCount)
            put("transactionCount", request.transactionCount)
            put("isOfflineFallback", request.isOfflineFallback)
            put("holdingsText", holdingsText)
            if (request.recentTransactionsSummary.isNotEmpty()) {
                put(
                    "recentTransactionsText",
                    request.recentTransactionsSummary.joinToString(separator = "\n") { "- $it" }
                )
            }
        }
    }

    private suspend fun mapFriendlyError(
        e: Exception,
        isPt: Boolean,
        defaultPt: String,
        defaultEn: String
    ): String {
        val msg = e.message.orEmpty()
        return when {
            msg.contains("high demand", ignoreCase = true) ||
                msg.contains("ServerException", ignoreCase = true) ||
                msg.contains("503", ignoreCase = true) ||
                msg.contains("unavailable", ignoreCase = true) ||
                msg.contains("overloaded", ignoreCase = true) -> {
                if (isPt) {
                    "O modelo de IA está experimentando alta demanda no momento. Por favor, tente novamente em alguns instantes."
                } else {
                    "The AI model is currently experiencing high demand. Please try again in a few moments."
                }
            }

            msg.contains("App Check", ignoreCase = true) -> {
                val diagnostic = collectAppCheckDiagnostic()
                Log.e(TAG, "App Check failure diagnostic: $diagnostic")
                val baseMsg = e.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: if (isPt) defaultPt else defaultEn
                "$baseMsg ($diagnostic)"
            }

            else -> {
                e.localizedMessage?.takeIf { it.isNotBlank() } ?: if (isPt) defaultPt else defaultEn
            }
        }
    }

    private suspend fun preflightAppCheckToken() {
        withTimeoutOrNull(8_000L) {
            suspendCancellableCoroutine<Unit> { cont ->
                try {
                    FirebaseAppCheck.getInstance().getAppCheckToken(false)
                        .addOnSuccessListener {
                            if (cont.isActive) cont.resume(Unit)
                        }
                        .addOnFailureListener { ex ->
                            val msg = ex.localizedMessage ?: ex.javaClass.simpleName
                            Log.w(TAG, "App Check preflight failed: $msg", ex)
                            recordAppCheckTokenError(msg)
                            if (cont.isActive) cont.resume(Unit)
                        }
                } catch (ex: Exception) {
                    val msg = ex.localizedMessage ?: ex.javaClass.simpleName
                    Log.w(TAG, "App Check preflight threw: $msg", ex)
                    recordAppCheckTokenError(msg)
                    if (cont.isActive) cont.resume(Unit)
                }
            }
        }
    }

    private suspend fun collectAppCheckDiagnostic(): String {
        val diag = lastAppCheckDiagnostics
        val currentTokenError = withTimeoutOrNull(5_000L) {
            suspendCancellableCoroutine<String?> { cont ->
                try {
                    FirebaseAppCheck.getInstance().getAppCheckToken(false)
                        .addOnSuccessListener {
                            if (cont.isActive) cont.resume(null)
                        }
                        .addOnFailureListener { ex ->
                            val msg = ex.localizedMessage ?: ex.javaClass.simpleName
                            recordAppCheckTokenError(msg)
                            if (cont.isActive) cont.resume(msg)
                        }
                } catch (ex: Exception) {
                    val msg = ex.localizedMessage ?: ex.javaClass.simpleName
                    recordAppCheckTokenError(msg)
                    if (cont.isActive) cont.resume(msg)
                }
            }
        }
        val firstError = lastAppCheckDiagnostics.firstTokenError
        return buildString {
            append("provider=").append(diag.providerMode.name)
            append(", siteKey=").append(if (diag.hasRecaptchaSiteKey) "ok" else "missing")
            append(", debugToken=").append(if (diag.usedInjectedDebugToken) "injected" else "none")
            if (diag.initError != null) {
                append(", initError=").append(diag.initError)
            }
            if (!firstError.isNullOrBlank()) {
                append(", rootError=").append(firstError)
            }
            if (!currentTokenError.isNullOrBlank() && currentTokenError != firstError) {
                append(", tokenError=").append(currentTokenError)
            }
        }
    }

    private fun parseChartReport(jsonText: String, isPt: Boolean): AiChartAnalysisReport {
        val obj = JSONObject(jsonText)
        return AiChartAnalysisReport(
            headline = obj.optString("headline").ifBlank {
                if (isPt) "Leitura técnica do gráfico" else "Technical chart overview"
            },
            trendBias = AiTrendBias.fromRaw(obj.optString("trendBias")),
            summary = obj.optString("summary").ifBlank {
                if (isPt) "Sem resumo disponível." else "No summary available."
            },
            supportLevels = obj.optJSONArray("supportLevels").toStringList(),
            resistanceLevels = obj.optJSONArray("resistanceLevels").toStringList(),
            keyObservations = obj.optJSONArray("keyObservations").toStringList(),
            riskNote = obj.optString("riskNote").ifBlank {
                if (isPt) {
                    "Análise informativa baseada nos dados exibidos; não constitui recomendação financeira."
                } else {
                    "Informational analysis based on displayed data; not financial advice."
                }
            }
        )
    }

    private fun parsePortfolioReport(jsonText: String, isPt: Boolean): AiPortfolioAnalysisReport {
        val obj = JSONObject(jsonText)
        return AiPortfolioAnalysisReport(
            headline = obj.optString("headline").ifBlank {
                if (isPt) "Diagnóstico do portfólio" else "Portfolio diagnosis"
            },
            healthRating = AiPortfolioHealth.fromRaw(obj.optString("healthRating")),
            summary = obj.optString("summary").ifBlank {
                if (isPt) "Sem resumo disponível." else "No summary available."
            },
            strengths = obj.optJSONArray("strengths").toStringList(),
            risksAndConcentration = obj.optJSONArray("risksAndConcentration").toStringList(),
            actionableIdeas = obj.optJSONArray("actionableIdeas").toStringList(),
            disclaimer = obj.optString("disclaimer").ifBlank {
                if (isPt) {
                    "Análise educacional gerada por IA; não substitui aconselhamento financeiro profissional."
                } else {
                    "AI-generated educational analysis; does not constitute professional financial advice."
                }
            }
        )
    }

    private fun JSONArray?.toStringList(): List<String> {
        if (this == null) return emptyList()
        return buildList(length()) {
            for (i in 0 until length()) {
                val value = optString(i).trim()
                if (value.isNotEmpty()) add(value)
            }
        }
    }
}
