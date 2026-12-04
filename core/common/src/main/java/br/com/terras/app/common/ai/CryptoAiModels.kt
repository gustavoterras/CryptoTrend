package br.com.terras.app.common.ai

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

sealed interface AiAnalysisUiState<out T> {
    data object Idle : AiAnalysisUiState<Nothing>
    data object Loading : AiAnalysisUiState<Nothing>
    data class Streaming<T>(val partialData: T) : AiAnalysisUiState<T>
    data class Success<T>(
        val data: T,
        val fromCache: Boolean = false,
        val analyzedAtMillis: Long? = null
    ) : AiAnalysisUiState<T>
    data class Error(val message: String) : AiAnalysisUiState<Nothing>
}

sealed interface AiAnalysisStreamEvent<out T> {
    data class Partial<T>(val partialData: T) : AiAnalysisStreamEvent<T>
    data class Completed<T>(val data: T) : AiAnalysisStreamEvent<T>
}

enum class AiTrendBias {
    BULLISH,
    BEARISH,
    NEUTRAL;

    companion object {
        fun fromRaw(raw: String): AiTrendBias = when (raw.trim().uppercase()) {
            "BULLISH", "ALTA", "ALTISTA", "COMPRADOR" -> BULLISH
            "BEARISH", "BAIXA", "BAIXISTA", "VENDEDOR" -> BEARISH
            else -> NEUTRAL
        }
    }
}

enum class AiPortfolioHealth {
    STRONG,
    BALANCED,
    CONCENTRATED,
    HIGH_RISK;

    companion object {
        fun fromRaw(raw: String): AiPortfolioHealth = when (raw.trim().uppercase()) {
            "STRONG", "FORTE", "SAUDAVEL", "SAUDÁVEL" -> STRONG
            "BALANCED", "EQUILIBRADO", "EQUILIBRADA" -> BALANCED
            "CONCENTRATED", "CONCENTRADO", "CONCENTRADA" -> CONCENTRATED
            "HIGH_RISK", "ALTO_RISCO", "ALTO RISCO" -> HIGH_RISK
            else -> BALANCED
        }
    }
}

/**
 * Interactive actions embedded directly inside AI Markdown output via `app://` links:
 * - `[Ver gráfico BTC](app://chart/BTC)` -> [OpenChart]
 * - `[Registrar aporte ETH](app://trade/ETH)` -> [OpenTrade]
 * - `[Simular BTC em 55%](app://simulate/BTC/55)` -> [SimulateRebalance]
 * - `[Como reduzir risco em BTC?](app://ask)` -> [AskFollowUp]
 */
sealed interface AiMarkdownAction {
    val label: String

    data class OpenChart(
        val symbol: String,
        override val label: String
    ) : AiMarkdownAction

    data class OpenTrade(
        val symbol: String?,
        override val label: String
    ) : AiMarkdownAction

    data class SimulateRebalance(
        val symbol: String,
        val targetPercent: Double,
        override val label: String
    ) : AiMarkdownAction {
        val targetKey: String
            get() = "${symbol.uppercase()}_${targetPercent.toInt()}"
    }

    data class AskFollowUp(
        val question: String,
        override val label: String
    ) : AiMarkdownAction

    data class StartDayTrade(
        override val label: String
    ) : AiMarkdownAction
}

enum class AiDayTradeVerdict {
    PASS,
    WAIT,
    BLOCK;

    companion object {
        fun fromRaw(raw: String): AiDayTradeVerdict = when (raw.trim().uppercase()) {
            "PASS", "APROVADO", "APROVADA", "APPROVED", "OK" -> PASS
            "BLOCK", "BLOQUEADO", "BLOQUEADA", "BLOCKED", "REJECT", "REJECTED", "RECUSADO" -> BLOCK
            else -> WAIT
        }
    }
}

enum class AiDayTradeRiskMode {
    PERCENT,
    FIXED_AMOUNT
}

data class AiGroundingSource(
    val title: String,
    val uri: String,
    val domain: String? = null
)

data class AiFollowUpAnswer(
    val markdown: String,
    val suggestedQuestions: List<String> = emptyList(),
    val dayTradeVerdict: AiDayTradeVerdict? = null,
    val groundingSources: List<AiGroundingSource> = emptyList(),
    val searchQueries: List<String> = emptyList()
)

data class AiFollowUpTurn(
    val id: String,
    val question: String,
    val answerMarkdown: String = "",
    val suggestedQuestions: List<String> = emptyList(),
    val dayTradeVerdict: AiDayTradeVerdict? = null,
    val groundingSources: List<AiGroundingSource> = emptyList(),
    val searchQueries: List<String> = emptyList(),
    val isStreaming: Boolean = false,
    val errorMessage: String? = null
)

data class AiChartAnalysisRequest(
    val coinId: String,
    val coinName: String,
    val coinSymbol: String,
    val currentPriceFormatted: String,
    val rawPrice: Double,
    val timeframeLabel: String,
    val chartTypeLabel: String,
    val change24hFormatted: String,
    val high24hFormatted: String,
    val low24hFormatted: String,
    val volume24hFormatted: String,
    val periodChanges: List<Pair<String, String>>,
    val chartPointsCount: Int,
    val periodStartPriceFormatted: String,
    val periodEndPriceFormatted: String,
    val periodMinPriceFormatted: String,
    val periodMaxPriceFormatted: String,
    val periodChangePercentFormatted: String,
    val sampledPointsSummary: String,
    val activeIndicatorLabels: List<String> = emptyList(),
    val activeIndicatorsSummary: String? = null,
    val orderBookSummary: String? = null,
    val portfolioPositionSummary: String? = null,
    val languageTag: String = "pt",
    val followUpQuestion: String? = null,
    val conversationHistory: String? = null
)

data class AiChartAnalysisReport(
    val headline: String,
    val trendBias: AiTrendBias,
    val markdown: String,
    val suggestedQuestions: List<String> = emptyList(),
    val dayTradePrompt: String? = null
)

data class AiDayTradeAnalysisRequest(
    val chartRequest: AiChartAnalysisRequest,
    val capitalAmount: Double,
    val capitalFormatted: String,
    val maxRiskAmount: Double,
    val maxRiskFormatted: String,
    val maxRiskPercentFormatted: String,
    val currencyCode: String,
    val tradeDirection: String,
    val recentNewsSummary: List<String> = emptyList()
)

data class AiPortfolioHoldingInput(
    val symbol: String,
    val name: String,
    val allocationPercent: Double,
    val investedFormatted: String,
    val currentValueFormatted: String,
    val averageBuyPriceFormatted: String,
    val currentPriceFormatted: String,
    val unrealizedPnLFormatted: String,
    val unrealizedPnLPercentFormatted: String,
    val change24hPercentFormatted: String
)

data class AiPortfolioAnalysisRequest(
    val totalBalanceFormatted: String,
    val totalInvestedFormatted: String,
    val totalPnLFormatted: String,
    val unrealizedPnLPercentFormatted: String,
    val realizedPnLFormatted: String,
    val change24hFormatted: String,
    val assetCount: Int,
    val transactionCount: Int,
    val isOfflineFallback: Boolean,
    val holdings: List<AiPortfolioHoldingInput>,
    val recentTransactionsSummary: List<String>,
    val historicalAnalysesSummary: List<String> = emptyList(),
    val topHoldingConcentrationPercent: Double = 0.0,
    val diversificationHhiScore: Int = 0,
    val languageTag: String = "pt",
    val followUpQuestion: String? = null,
    val conversationHistory: String? = null
)

data class AiPortfolioAnalysisReport(
    val headline: String,
    val healthRating: AiPortfolioHealth,
    val healthScore: Int? = null,
    val diversificationScore: Int? = null,
    val riskScore: Int? = null,
    val markdown: String,
    val suggestedQuestions: List<String> = emptyList()
)

data class AiChartHistoryEntry(
    val id: Long,
    val coinId: String,
    val coinSymbol: String,
    val timeframeLabel: String,
    val chartTypeLabel: String,
    val priceFormatted: String,
    val createdAtMillis: Long,
    val dayKey: String,
    val report: AiChartAnalysisReport,
    val followUpTurns: List<AiFollowUpTurn> = emptyList()
)

data class AiPortfolioHistoryEntry(
    val id: Long,
    val createdAtMillis: Long,
    val totalBalanceFormatted: String,
    val totalInvestedFormatted: String,
    val totalPnLFormatted: String,
    val unrealizedPnLPercentFormatted: String,
    val assetCount: Int,
    val transactionCount: Int,
    val report: AiPortfolioAnalysisReport,
    val followUpTurns: List<AiFollowUpTurn> = emptyList()
)

interface CryptoAiAnalyzer {
    suspend fun analyzeChart(request: AiChartAnalysisRequest): AiChartAnalysisReport
    suspend fun analyzePortfolio(request: AiPortfolioAnalysisRequest): AiPortfolioAnalysisReport

    fun analyzeChartStream(
        request: AiChartAnalysisRequest
    ): Flow<AiAnalysisStreamEvent<AiChartAnalysisReport>> = flow {
        emit(AiAnalysisStreamEvent.Completed(analyzeChart(request)))
    }

    fun analyzePortfolioStream(
        request: AiPortfolioAnalysisRequest
    ): Flow<AiAnalysisStreamEvent<AiPortfolioAnalysisReport>> = flow {
        emit(AiAnalysisStreamEvent.Completed(analyzePortfolio(request)))
    }

    fun askChartFollowUpStream(
        request: AiChartAnalysisRequest
    ): Flow<AiAnalysisStreamEvent<AiFollowUpAnswer>> = flow {
        val report = analyzeChart(request)
        emit(
            AiAnalysisStreamEvent.Completed(
                AiFollowUpAnswer(
                    markdown = report.markdown,
                    suggestedQuestions = report.suggestedQuestions
                )
            )
        )
    }

    fun askPortfolioFollowUpStream(
        request: AiPortfolioAnalysisRequest
    ): Flow<AiAnalysisStreamEvent<AiFollowUpAnswer>> = flow {
        val report = analyzePortfolio(request)
        emit(
            AiAnalysisStreamEvent.Completed(
                AiFollowUpAnswer(
                    markdown = report.markdown,
                    suggestedQuestions = report.suggestedQuestions
                )
            )
        )
    }

    fun analyzeDayTradeStream(
        request: AiDayTradeAnalysisRequest
    ): Flow<AiAnalysisStreamEvent<AiFollowUpAnswer>> = flow {
        val fallbackReport = analyzeChart(request.chartRequest)
        emit(
            AiAnalysisStreamEvent.Completed(
                AiFollowUpAnswer(
                    markdown = fallbackReport.markdown,
                    suggestedQuestions = fallbackReport.suggestedQuestions
                )
            )
        )
    }
}

interface AiAnalysisHistoryRepository {
    fun currentDayKey(): String
    fun observeChartHistoryToday(coinId: String): Flow<List<AiChartHistoryEntry>>
    suspend fun getChartHistoryToday(coinId: String): List<AiChartHistoryEntry>
    suspend fun purgeExpiredChartHistory()
    suspend fun saveChartAnalysis(
        coinId: String,
        coinSymbol: String,
        timeframeLabel: String,
        chartTypeLabel: String,
        priceFormatted: String,
        report: AiChartAnalysisReport,
        createdAtMillis: Long = System.currentTimeMillis()
    ): AiChartHistoryEntry

    suspend fun updateChartFollowUps(
        historyId: Long,
        followUpTurns: List<AiFollowUpTurn>
    )

    fun observePortfolioHistory(): Flow<List<AiPortfolioHistoryEntry>>
    suspend fun getPortfolioHistory(): List<AiPortfolioHistoryEntry>
    suspend fun savePortfolioAnalysis(
        totalBalanceFormatted: String,
        totalInvestedFormatted: String,
        totalPnLFormatted: String,
        unrealizedPnLPercentFormatted: String,
        assetCount: Int,
        transactionCount: Int,
        report: AiPortfolioAnalysisReport,
        createdAtMillis: Long = System.currentTimeMillis()
    ): AiPortfolioHistoryEntry

    suspend fun updatePortfolioFollowUps(
        historyId: Long,
        followUpTurns: List<AiFollowUpTurn>
    )

    suspend fun buildPortfolioHistoricalSummary(maxEntries: Int = 6): List<String>
}
