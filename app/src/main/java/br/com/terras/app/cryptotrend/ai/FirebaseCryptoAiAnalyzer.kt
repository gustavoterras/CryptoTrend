package br.com.terras.app.cryptotrend.ai

import android.util.Log
import br.com.terras.app.common.ai.AiAnalysisStreamEvent
import br.com.terras.app.common.ai.AiChartAnalysisReport
import br.com.terras.app.common.ai.AiChartAnalysisRequest
import br.com.terras.app.common.ai.AiDayTradeAnalysisRequest
import br.com.terras.app.common.ai.AiFollowUpAnswer
import br.com.terras.app.common.ai.AiGroundingSource
import br.com.terras.app.common.ai.AiMarkdownParser
import br.com.terras.app.common.ai.AiOnChainDiagnosticReport
import br.com.terras.app.common.ai.AiOnChainDiagnosticRequest
import br.com.terras.app.common.ai.AiPortfolioAnalysisReport
import br.com.terras.app.common.ai.AiPortfolioAnalysisRequest
import br.com.terras.app.common.ai.AiPortfolioComparisonReport
import br.com.terras.app.common.ai.AiPortfolioComparisonRequest
import br.com.terras.app.common.ai.AiWhaleAnalysisReport
import br.com.terras.app.common.ai.AiWhaleAnalysisRequest
import br.com.terras.app.common.ai.CryptoAiAnalyzer
import com.google.firebase.Firebase
import com.google.firebase.ai.TemplateGenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.appcheck.FirebaseAppCheck
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

private const val TAG = "FirebaseCryptoAi"
private const val CHART_TEMPLATE_ID = "chart-analysis-v1"
private const val PORTFOLIO_TEMPLATE_ID = "portfolio-analysis-v1"
private const val DAY_TRADE_TEMPLATE_ID = "day-trade-analysis-v1"
private const val AI_TIMEOUT_MS = 60_000L

@Singleton
@OptIn(PublicPreviewAPI::class)
class FirebaseCryptoAiAnalyzer @Inject constructor(
    private val onChainAiEngine: OnChainAiStructuredEngine
) : CryptoAiAnalyzer {

    private val templateModel: TemplateGenerativeModel by lazy {
        Firebase.ai.templateGenerativeModel()
    }

    override fun analyzeOnChainWalletStream(
        request: AiOnChainDiagnosticRequest
    ): Flow<AiAnalysisStreamEvent<AiOnChainDiagnosticReport>> =
        onChainAiEngine.analyzeOnChainWalletStream(request)

    override fun comparePortfoliosStream(
        request: AiPortfolioComparisonRequest
    ): Flow<AiAnalysisStreamEvent<AiPortfolioComparisonReport>> =
        onChainAiEngine.comparePortfoliosStream(request)

    override fun analyzeWhaleActivityStream(
        request: AiWhaleAnalysisRequest
    ): Flow<AiAnalysisStreamEvent<AiWhaleAnalysisReport>> =
        onChainAiEngine.analyzeWhaleActivityStream(request)

    override suspend fun analyzeChart(request: AiChartAnalysisRequest): AiChartAnalysisReport {
        val inputs = buildChartInputs(request)
        val isPt = request.languageTag.startsWith("pt", ignoreCase = true)
        return try {
            val response = withTimeout(AI_TIMEOUT_MS) {
                templateModel.generateContent(
                    templateId = CHART_TEMPLATE_ID,
                    inputs = inputs
                )
            }
            val rawText = response.text?.takeIf { it.isNotBlank() }
                ?: throw IllegalStateException(
                    if (isPt) "A IA retornou uma resposta vazia." else "The AI returned an empty response."
                )
            AiMarkdownParser.parseChartMarkdown(rawText, isPortuguese = isPt, isStreaming = false)
                ?.copy(isMacroEnriched = !request.macroContextSummary.isNullOrBlank())
                ?: throw IllegalStateException(
                    if (isPt) "A IA retornou uma resposta vazia." else "The AI returned an empty response."
                )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Chart AI analysis timed out", e)
            throw IllegalStateException(
                if (isPt) {
                    "A análise do gráfico expirou após 60 segundos. Tente novamente."
                } else {
                    "Chart analysis timed out after 60 seconds. Please try again."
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

    override fun analyzeChartStream(
        request: AiChartAnalysisRequest
    ): Flow<AiAnalysisStreamEvent<AiChartAnalysisReport>> = flow {
        val inputs = buildChartInputs(request)
        val isPt = request.languageTag.startsWith("pt", ignoreCase = true)
        val buffer = StringBuilder()
        var lastEmittedPartial: AiChartAnalysisReport? = null

        try {
            val isMacro = !request.macroContextSummary.isNullOrBlank()
            withTimeout(AI_TIMEOUT_MS) {
                templateModel.generateContentStream(
                    templateId = CHART_TEMPLATE_ID,
                    inputs = inputs
                ).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                        val partial = AiMarkdownParser.parseChartMarkdown(
                            raw = buffer.toString(),
                            isPortuguese = isPt,
                            isStreaming = true
                        )?.copy(isMacroEnriched = isMacro)
                        if (partial != null && partial != lastEmittedPartial) {
                            lastEmittedPartial = partial
                            emit(AiAnalysisStreamEvent.Partial(partial))
                        }
                    }
                }
            }

            val fullText = buffer.toString().takeIf { it.isNotBlank() }
                ?: throw IllegalStateException(
                    if (isPt) "A IA retornou uma resposta vazia." else "The AI returned an empty response."
                )
            val finalReport = AiMarkdownParser.parseChartMarkdown(
                raw = fullText,
                isPortuguese = isPt,
                isStreaming = false
            )?.copy(isMacroEnriched = isMacro) ?: throw IllegalStateException(
                if (isPt) "A IA retornou uma resposta vazia." else "The AI returned an empty response."
            )
            emit(AiAnalysisStreamEvent.Completed(finalReport))
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Chart AI streaming timed out", e)
            throw IllegalStateException(
                if (isPt) {
                    "A análise do gráfico expirou após 60 segundos. Tente novamente."
                } else {
                    "Chart analysis timed out after 60 seconds. Please try again."
                },
                e
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Chart AI streaming failed", e)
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
            val response = withTimeout(AI_TIMEOUT_MS) {
                templateModel.generateContent(
                    templateId = PORTFOLIO_TEMPLATE_ID,
                    inputs = inputs
                )
            }
            val rawText = response.text?.takeIf { it.isNotBlank() }
                ?: throw IllegalStateException(
                    if (isPt) "A IA retornou uma resposta vazia." else "The AI returned an empty response."
                )
            AiMarkdownParser.parsePortfolioMarkdown(rawText, isPortuguese = isPt, isStreaming = false)
                ?: throw IllegalStateException(
                    if (isPt) "A IA retornou uma resposta vazia." else "The AI returned an empty response."
                )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Portfolio AI analysis timed out", e)
            throw IllegalStateException(
                if (isPt) {
                    "A análise do portfólio expirou após 60 segundos. Tente novamente."
                } else {
                    "Portfolio analysis timed out after 60 seconds. Please try again."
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

    override fun analyzePortfolioStream(
        request: AiPortfolioAnalysisRequest
    ): Flow<AiAnalysisStreamEvent<AiPortfolioAnalysisReport>> = flow {
        val inputs = buildPortfolioInputs(request)
        val isPt = request.languageTag.startsWith("pt", ignoreCase = true)
        val buffer = StringBuilder()
        var lastEmittedPartial: AiPortfolioAnalysisReport? = null

        try {
            withTimeout(AI_TIMEOUT_MS) {
                templateModel.generateContentStream(
                    templateId = PORTFOLIO_TEMPLATE_ID,
                    inputs = inputs
                ).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                        val partial = AiMarkdownParser.parsePortfolioMarkdown(
                            raw = buffer.toString(),
                            isPortuguese = isPt,
                            isStreaming = true
                        )
                        if (partial != null && partial != lastEmittedPartial) {
                            lastEmittedPartial = partial
                            emit(AiAnalysisStreamEvent.Partial(partial))
                        }
                    }
                }
            }

            val fullText = buffer.toString().takeIf { it.isNotBlank() }
                ?: throw IllegalStateException(
                    if (isPt) "A IA retornou uma resposta vazia." else "The AI returned an empty response."
                )
            val finalReport = AiMarkdownParser.parsePortfolioMarkdown(
                raw = fullText,
                isPortuguese = isPt,
                isStreaming = false
            ) ?: throw IllegalStateException(
                if (isPt) "A IA retornou uma resposta vazia." else "The AI returned an empty response."
            )
            emit(AiAnalysisStreamEvent.Completed(finalReport))
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Portfolio AI streaming timed out", e)
            throw IllegalStateException(
                if (isPt) {
                    "A análise do portfólio expirou após 60 segundos. Tente novamente."
                } else {
                    "Portfolio analysis timed out after 60 seconds. Please try again."
                },
                e
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Portfolio AI streaming failed", e)
            val friendlyMsg = mapFriendlyError(
                e = e,
                isPt = isPt,
                defaultPt = "Falha ao gerar análise do portfólio.",
                defaultEn = "Failed to generate portfolio analysis."
            )
            throw IllegalStateException(friendlyMsg, e)
        }
    }

    override fun askChartFollowUpStream(
        request: AiChartAnalysisRequest
    ): Flow<AiAnalysisStreamEvent<AiFollowUpAnswer>> = streamFollowUp(
        templateId = CHART_TEMPLATE_ID,
        inputs = buildChartInputs(request),
        isPt = request.languageTag.startsWith("pt", ignoreCase = true),
        defaultPt = "Não foi possível responder sua pergunta sobre o gráfico.",
        defaultEn = "Unable to answer your chart follow-up question."
    )

    override fun askPortfolioFollowUpStream(
        request: AiPortfolioAnalysisRequest
    ): Flow<AiAnalysisStreamEvent<AiFollowUpAnswer>> = streamFollowUp(
        templateId = PORTFOLIO_TEMPLATE_ID,
        inputs = buildPortfolioInputs(request),
        isPt = request.languageTag.startsWith("pt", ignoreCase = true),
        defaultPt = "Não foi possível responder sua pergunta sobre o portfólio.",
        defaultEn = "Unable to answer your portfolio follow-up question."
    )

    override fun analyzeDayTradeStream(
        request: AiDayTradeAnalysisRequest
    ): Flow<AiAnalysisStreamEvent<AiFollowUpAnswer>> = flow {
        val inputs = buildDayTradeInputs(request)
        val isPt = request.chartRequest.languageTag.startsWith("pt", ignoreCase = true)
        val buffer = StringBuilder()
        val sources = mutableListOf<AiGroundingSource>()
        val searchQueries = LinkedHashSet<String>()
        var lastEmittedPartial: AiFollowUpAnswer? = null

        try {
            withTimeout(AI_TIMEOUT_MS) {
                templateModel.generateContentStream(
                    templateId = DAY_TRADE_TEMPLATE_ID,
                    inputs = inputs
                ).collect { chunk ->
                    val metadata = chunk.candidates.firstOrNull()?.groundingMetadata
                    metadata?.groundingChunks.orEmpty().forEach { gc ->
                        val web = gc.web
                        val uri = web?.uri?.trim().orEmpty()
                        if (uri.isNotEmpty() && sources.none { it.uri == uri }) {
                            sources += AiGroundingSource(
                                title = web?.title?.trim()?.takeIf { it.isNotEmpty() }
                                    ?: web?.domain?.trim()?.takeIf { it.isNotEmpty() }
                                    ?: uri,
                                uri = uri,
                                domain = web?.domain?.trim()?.takeIf { it.isNotEmpty() }
                            )
                        }
                    }
                    metadata?.webSearchQueries.orEmpty().forEach { query ->
                        val cleanQuery = query.trim()
                        if (cleanQuery.isNotEmpty()) {
                            searchQueries.add(cleanQuery)
                        }
                    }

                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                        val partial = AiMarkdownParser.parseDayTradeMarkdown(
                            raw = buffer.toString(),
                            groundingSources = sources.toList(),
                            searchQueries = searchQueries.toList(),
                            isStreaming = true
                        )
                        if (partial != null && partial != lastEmittedPartial) {
                            lastEmittedPartial = partial
                            emit(AiAnalysisStreamEvent.Partial(partial))
                        }
                    }
                }
            }

            val fullText = buffer.toString().takeIf { it.isNotBlank() }
                ?: throw IllegalStateException(
                    if (isPt) "A IA retornou uma resposta vazia." else "The AI returned an empty response."
                )
            val finalAnswer = AiMarkdownParser.parseDayTradeMarkdown(
                raw = fullText,
                groundingSources = sources.toList(),
                searchQueries = searchQueries.toList(),
                isStreaming = false
            ) ?: throw IllegalStateException(
                if (isPt) "A IA retornou uma resposta vazia." else "The AI returned an empty response."
            )
            emit(AiAnalysisStreamEvent.Completed(finalAnswer))
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Day trade AI streaming timed out", e)
            throw IllegalStateException(
                if (isPt) {
                    "A análise de Day Trade expirou após 60 segundos. Tente novamente."
                } else {
                    "Day trade analysis timed out after 60 seconds. Please try again."
                },
                e
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Day trade AI streaming failed", e)
            val friendlyMsg = mapFriendlyError(
                e = e,
                isPt = isPt,
                defaultPt = "Não foi possível gerar o plano de Day Trade.",
                defaultEn = "Unable to generate the Day Trade plan."
            )
            throw IllegalStateException(friendlyMsg, e)
        }
    }

    private fun streamFollowUp(
        templateId: String,
        inputs: Map<String, Any>,
        isPt: Boolean,
        defaultPt: String,
        defaultEn: String
    ): Flow<AiAnalysisStreamEvent<AiFollowUpAnswer>> = flow {
        val buffer = StringBuilder()
        var lastEmittedPartial: AiFollowUpAnswer? = null

        try {
            withTimeout(AI_TIMEOUT_MS) {
                templateModel.generateContentStream(
                    templateId = templateId,
                    inputs = inputs
                ).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                        val partial = AiMarkdownParser.parseFollowUpMarkdown(
                            raw = buffer.toString(),
                            isStreaming = true
                        )
                        if (partial != null && partial != lastEmittedPartial) {
                            lastEmittedPartial = partial
                            emit(AiAnalysisStreamEvent.Partial(partial))
                        }
                    }
                }
            }

            val fullText = buffer.toString().takeIf { it.isNotBlank() }
                ?: throw IllegalStateException(
                    if (isPt) "A IA retornou uma resposta vazia." else "The AI returned an empty response."
                )
            val finalAnswer = AiMarkdownParser.parseFollowUpMarkdown(
                raw = fullText,
                isStreaming = false
            ) ?: throw IllegalStateException(
                if (isPt) "A IA retornou uma resposta vazia." else "The AI returned an empty response."
            )
            emit(AiAnalysisStreamEvent.Completed(finalAnswer))
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI follow-up streaming timed out ($templateId)", e)
            throw IllegalStateException(
                if (isPt) {
                    "A resposta expirou após 60 segundos. Tente novamente."
                } else {
                    "Follow-up timed out after 60 seconds. Please try again."
                },
                e
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI follow-up streaming failed ($templateId)", e)
            val friendlyMsg = mapFriendlyError(
                e = e,
                isPt = isPt,
                defaultPt = defaultPt,
                defaultEn = defaultEn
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

        val indicatorsBlock = request.activeIndicatorsSummary?.takeIf { it.isNotBlank() }
        val confluenceBlock = request.confluenceSignalsSummary?.takeIf { it.isNotBlank() }
        val macroBlock = request.macroContextSummary?.takeIf { it.isNotBlank() }
        val enrichedSampledSummary = buildString {
            append(request.sampledPointsSummary)
            if (indicatorsBlock != null) {
                val instruction = if (isPt) {
                    "[INDICADORES TÉCNICOS ATIVOS NA TELA — OBRIGATÓRIO: Interprete diretamente na sua análise cada indicador ativo abaixo (valores exatos, cruzamentos, bandas, médias de volume e zonas do RSI 70/50/30) e conecte-os aos suportes, resistências e cenários do ativo]"
                } else {
                    "[ACTIVE TECHNICAL INDICATORS ON SCREEN — MANDATORY: Explicitly interpret each active indicator below (exact values, crossovers, bands, volume moving averages, and RSI 70/50/30 zones) and integrate them into key levels and scenarios]"
                }
                append("\n\n").append(instruction).append(":\n").append(indicatorsBlock)
            }
            if (confluenceBlock != null) {
                val confluenceInstruction = if (isPt) {
                    "[SINAIS DE CONFLUÊNCIA MULTI-PILAR DO APP — OBRIGATÓRIO: Integre o veredito de confluência, a pontuação consolidada (-100 a +100), o nível de acordo entre pilares, eventuais alertas de conflito ou armadilhas/absorção e os setups estruturais abaixo diretamente na sua leitura de viés, cenários e gestão de risco. Se houver conflito entre pilares ou divergência em relação ao gráfico, destaque isso claramente.]"
                } else {
                    "[APP MULTI-PILLAR CONFLUENCE SIGNALS — MANDATORY: Integrate the confluence verdict, consolidated score (-100 to +100), pillar agreement percentage, any conflict/trap/absorption smart alerts, and structural setups below directly into your directional bias, scenarios, and risk management. If pillars conflict or diverge from the chart, call that out explicitly.]"
                }
                append("\n\n").append(confluenceInstruction).append("\n").append(confluenceBlock)
            }
            if (macroBlock != null) {
                val macroInstruction = if (isPt) {
                    "[COMPLEMENTO DE VISÃO MACRO NO CHAT — OBRIGATÓRIO: O usuário escolheu complementar a análise gráfica anterior com uma VISÃO MACRO UNIFICADA nesta nova resposta do chat. Sem repetir literalmente a introdução da análise anterior, conecte os pontos técnicos e os sinais de confluência aos novos dados abaixo (fluxo on-chain de baleias em exchanges, paredes de liquidez/profundidade do livro de ordens, sentimento da comunidade, fundamentos de mercado e notícias recentes) para entregar uma síntese macro coesa destacando confluências, divergências e cenários práticos.]"
                } else {
                    "[MACRO VIEW CHAT COMPLEMENT — MANDATORY: The user chose to expand the previous chart analysis with a UNIFIED MACRO VIEW in this new chat turn. Without repeating the earlier intro verbatim, connect the technical reading and confluence signals with the new data below (on-chain whale exchange flow, order book depth/whale walls, community sentiment, market fundamentals, and recent news) to deliver one cohesive macro synthesis highlighting confluences, divergences, and practical scenarios.]"
                }
                append("\n\n").append(macroInstruction).append("\n").append(macroBlock)
            }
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
            put("sampledPointsSummary", enrichedSampledSummary)
            request.orderBookSummary?.takeIf { it.isNotBlank() }?.let {
                put("orderBookSummary", it)
            }
            request.portfolioPositionSummary?.takeIf { it.isNotBlank() }?.let {
                put("portfolioPositionSummary", it)
            }
            request.followUpQuestion?.takeIf { it.isNotBlank() }?.let {
                put("followUpQuestion", it)
            }
            request.conversationHistory?.takeIf { it.isNotBlank() }?.let {
                put("conversationHistory", it)
            }
        }
    }

    internal fun buildDayTradeInputs(request: AiDayTradeAnalysisRequest): Map<String, Any> {
        val newsText = if (request.recentNewsSummary.isEmpty()) {
            "No recent app feed headlines available for this asset; use Google Search for latest news."
        } else {
            request.recentNewsSummary.joinToString(separator = "\n") { "- $it" }
        }
        return buildMap {
            putAll(buildChartInputs(request.chartRequest))
            put("capitalFormatted", request.capitalFormatted)
            put("capitalAmount", request.capitalAmount)
            put("maxRiskFormatted", request.maxRiskFormatted)
            put("maxRiskPercentFormatted", request.maxRiskPercentFormatted)
            put("maxRiskAmount", request.maxRiskAmount)
            put("currencyCode", request.currencyCode)
            put("tradeDirection", request.tradeDirection)
            put("recentNewsText", newsText)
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
                "- ${h.symbol} (${h.name}): $allocStr | val=${h.currentValueFormatted} | " +
                    "inv=${h.investedFormatted} | avg=${h.averageBuyPriceFormatted} | " +
                    "now=${h.currentPriceFormatted} | pnl=${h.unrealizedPnLFormatted} (${h.unrealizedPnLPercentFormatted}) | " +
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
            put(
                "topHoldingConcentrationPercent",
                String.format(Locale.US, "%.1f%%", request.topHoldingConcentrationPercent)
            )
            put("diversificationIndex", request.diversificationHhiScore)
            put("holdingsText", holdingsText)
            if (request.recentTransactionsSummary.isNotEmpty()) {
                put(
                    "recentTransactionsText",
                    request.recentTransactionsSummary.joinToString(separator = "\n") { "- $it" }
                )
            }
            if (request.historicalAnalysesSummary.isNotEmpty()) {
                put(
                    "historicalAnalysesText",
                    request.historicalAnalysesSummary.joinToString(separator = "\n") { "- $it" }
                )
            }
            request.followUpQuestion?.takeIf { it.isNotBlank() }?.let {
                put("followUpQuestion", it)
            }
            request.conversationHistory?.takeIf { it.isNotBlank() }?.let {
                put("conversationHistory", it)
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
}
