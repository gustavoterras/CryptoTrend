package br.com.terras.app.common.ai

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf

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
    val confluenceSignalsSummary: String? = null,
    val macroContextSummary: String? = null,
    val languageTag: String = "pt",
    val followUpQuestion: String? = null,
    val conversationHistory: String? = null
)

data class AiChartAnalysisReport(
    val headline: String,
    val trendBias: AiTrendBias,
    val markdown: String,
    val suggestedQuestions: List<String> = emptyList(),
    val dayTradePrompt: String? = null,
    val isMacroEnriched: Boolean = false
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

data class AiEducationalPill(
    val title: String,
    val category: String,
    val explanation: String
)

data class AiOnChainDiagnosticRequest(
    val walletLabel: String,
    val networkFamilyLabel: String,
    val totalValueUsdFormatted: String,
    val totalValueBrlFormatted: String,
    val l1AllocationPercent: Double,
    val l2AllocationPercent: Double,
    val stablecoinPercent: Double,
    val holdingsSummaryJson: String,
    val chainAllocationsSummaryJson: String,
    val recentTransactionCount: Int,
    val estimatedFeesUsdFormatted: String,
    val averageTxPerWeek: Double,
    val payloadSha256: String,
    val languageTag: String = "pt"
)

data class AiOnChainDiagnosticReport(
    val headline: String,
    val diversificationScore: Int,
    val healthRating: AiPortfolioHealth,
    val assetConcentrationSummary: String,
    val omnichainDistributionSummary: String,
    val behaviorAndGasSummary: String,
    val structuralRisks: List<String>,
    val educationalPills: List<AiEducationalPill>,
    val disclaimer: String
)

data class AiPortfolioComparisonRequest(
    val sideALabel: String,
    val sideBLabel: String,
    val comparisonSummaryJson: String,
    val payloadSha256: String,
    val languageTag: String = "pt"
)

data class AiPortfolioComparisonReport(
    val headline: String,
    val structuralRiskDifference: String,
    val liquidityAndStablecoinDifference: String,
    val sectorAndNetworkDifference: String,
    val sideAStrengths: List<String>,
    val sideBStrengths: List<String>,
    val educationalPills: List<AiEducationalPill>,
    val disclaimer: String
)

data class AiPortfolioComparisonHistoryEntry(
    val id: Long,
    val createdAtMillis: Long,
    val sideALabel: String,
    val sideBLabel: String,
    val sideBSubtitle: String,
    val sideATotalFormatted: String,
    val sideBTotalFormatted: String,
    val payloadSha256: String,
    val report: AiPortfolioComparisonReport
)

enum class AiWhaleBias {
    ACCUMULATION,
    DISTRIBUTION,
    NEUTRAL;

    companion object {
        fun fromRaw(raw: String): AiWhaleBias = when (raw.trim().uppercase()) {
            "ACCUMULATION", "ACUMULACAO", "ACUMULAÇÃO", "BULLISH", "COMPRA" -> ACCUMULATION
            "DISTRIBUTION", "DISTRIBUICAO", "DISTRIBUIÇÃO", "BEARISH", "VENDA", "SELL_PRESSURE" -> DISTRIBUTION
            else -> NEUTRAL
        }
    }
}

data class AiWhaleAnalysisRequest(
    val coinId: String,
    val coinName: String,
    val coinSymbol: String,
    val spotPriceFormatted: String,
    val minThresholdUsd: Double,
    val exchangeFlowSummaryJson: String,
    val orderBookWallsJson: String,
    val topWhaleMovesJson: String,
    val watchlistSummaryJson: String,
    val payloadSha256: String,
    val languageTag: String = "pt"
)

data class AiWhaleAnalysisReport(
    val headline: String,
    val institutionalBias: AiWhaleBias,
    val confidenceScore: Int,
    val exchangeFlowAnalysis: String,
    val orderBookWallAnalysis: String,
    val onChainActivitySummary: String,
    val keySignals: List<String>,
    val riskNotes: List<String>,
    val educationalPills: List<AiEducationalPill>,
    val disclaimer: String
)

data class AiWhaleHistoryEntry(
    val id: Long,
    val coinId: String,
    val coinSymbol: String,
    val createdAtMillis: Long,
    val minThresholdUsd: Double,
    val spotPriceFormatted: String,
    val payloadSha256: String,
    val report: AiWhaleAnalysisReport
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

    fun analyzeOnChainWalletStream(
        request: AiOnChainDiagnosticRequest
    ): Flow<AiAnalysisStreamEvent<AiOnChainDiagnosticReport>> = flow {
        throw UnsupportedOperationException("On-chain AI diagnostic not configured.")
    }

    fun comparePortfoliosStream(
        request: AiPortfolioComparisonRequest
    ): Flow<AiAnalysisStreamEvent<AiPortfolioComparisonReport>> = flow {
        throw UnsupportedOperationException("Portfolio comparison AI not configured.")
    }

    fun analyzeWhaleActivityStream(
        request: AiWhaleAnalysisRequest
    ): Flow<AiAnalysisStreamEvent<AiWhaleAnalysisReport>> = flow {
        throw UnsupportedOperationException("Whale AI analysis not configured.")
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

    suspend fun updateChartReport(
        historyId: Long,
        report: AiChartAnalysisReport,
        followUpTurns: List<AiFollowUpTurn> = emptyList()
    ) = Unit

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

    fun observeComparisonHistory(): Flow<List<AiPortfolioComparisonHistoryEntry>> = flowOf(emptyList())

    suspend fun getComparisonHistory(): List<AiPortfolioComparisonHistoryEntry> = emptyList()

    suspend fun saveComparisonAnalysis(
        sideALabel: String,
        sideBLabel: String,
        sideBSubtitle: String,
        sideATotalFormatted: String,
        sideBTotalFormatted: String,
        payloadSha256: String,
        report: AiPortfolioComparisonReport,
        createdAtMillis: Long = System.currentTimeMillis()
    ): AiPortfolioComparisonHistoryEntry = AiPortfolioComparisonHistoryEntry(
        id = 0L,
        createdAtMillis = createdAtMillis,
        sideALabel = sideALabel,
        sideBLabel = sideBLabel,
        sideBSubtitle = sideBSubtitle,
        sideATotalFormatted = sideATotalFormatted,
        sideBTotalFormatted = sideBTotalFormatted,
        payloadSha256 = payloadSha256,
        report = report
    )

    fun observeWhaleHistory(coinId: String): Flow<List<AiWhaleHistoryEntry>> = flowOf(emptyList())

    suspend fun getWhaleHistory(coinId: String): List<AiWhaleHistoryEntry> = emptyList()

    suspend fun saveWhaleAnalysis(
        coinId: String,
        coinSymbol: String,
        minThresholdUsd: Double,
        spotPriceFormatted: String,
        payloadSha256: String,
        report: AiWhaleAnalysisReport,
        createdAtMillis: Long = System.currentTimeMillis()
    ): AiWhaleHistoryEntry = AiWhaleHistoryEntry(
        id = 0L,
        coinId = coinId,
        coinSymbol = coinSymbol,
        createdAtMillis = createdAtMillis,
        minThresholdUsd = minThresholdUsd,
        spotPriceFormatted = spotPriceFormatted,
        payloadSha256 = payloadSha256,
        report = report
    )
}
