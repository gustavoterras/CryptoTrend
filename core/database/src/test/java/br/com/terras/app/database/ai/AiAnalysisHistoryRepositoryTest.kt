package br.com.terras.app.database.ai

import br.com.terras.app.common.ai.AiChartAnalysisReport
import br.com.terras.app.common.ai.AiDayTradeVerdict
import br.com.terras.app.common.ai.AiFollowUpTurn
import br.com.terras.app.common.ai.AiGroundingSource
import br.com.terras.app.common.ai.AiPortfolioAnalysisReport
import br.com.terras.app.common.ai.AiPortfolioHealth
import br.com.terras.app.common.ai.AiTrendBias
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset

private class FakeAiAnalysisHistoryDao : AiAnalysisHistoryDao {
    private val chartRows = MutableStateFlow<List<AiChartAnalysisHistoryEntity>>(emptyList())
    private val portfolioRows = MutableStateFlow<List<AiPortfolioAnalysisHistoryEntity>>(emptyList())
    private val comparisonRows = MutableStateFlow<List<AiComparisonAnalysisHistoryEntity>>(emptyList())
    private val whaleRows = MutableStateFlow<List<AiWhaleAnalysisHistoryEntity>>(emptyList())
    private var nextChartId = 1L
    private var nextPortfolioId = 1L
    private var nextComparisonId = 1L
    private var nextWhaleId = 1L

    override fun observeChartHistoryForDay(
        coinId: String,
        dayKey: String
    ): Flow<List<AiChartAnalysisHistoryEntity>> = chartRows.map { rows ->
        rows.filter { it.coinId == coinId && it.dayKey == dayKey }
            .sortedWith(compareByDescending<AiChartAnalysisHistoryEntity> { it.createdAtMillis }.thenByDescending { it.id })
    }

    override suspend fun getChartHistoryForDay(
        coinId: String,
        dayKey: String
    ): List<AiChartAnalysisHistoryEntity> = observeChartHistoryForDay(coinId, dayKey).first()

    override suspend fun insertChartAnalysis(entity: AiChartAnalysisHistoryEntity): Long {
        val id = nextChartId++
        chartRows.value = chartRows.value + entity.copy(id = id)
        return id
    }

    override suspend fun getChartAnalysisById(id: Long): AiChartAnalysisHistoryEntity? =
        chartRows.value.firstOrNull { it.id == id }

    override suspend fun updateChartReportJson(id: Long, reportJson: String) {
        chartRows.value = chartRows.value.map { row ->
            if (row.id == id) row.copy(reportJson = reportJson) else row
        }
    }

    override suspend fun deleteChartHistoryNotForDay(currentDayKey: String) {
        chartRows.value = chartRows.value.filter { it.dayKey == currentDayKey }
    }

    override fun observePortfolioHistory(): Flow<List<AiPortfolioAnalysisHistoryEntity>> = portfolioRows.map { rows ->
        rows.sortedWith(compareByDescending<AiPortfolioAnalysisHistoryEntity> { it.createdAtMillis }.thenByDescending { it.id })
    }

    override suspend fun getPortfolioHistory(): List<AiPortfolioAnalysisHistoryEntity> =
        observePortfolioHistory().first()

    override suspend fun insertPortfolioAnalysis(entity: AiPortfolioAnalysisHistoryEntity): Long {
        val id = nextPortfolioId++
        portfolioRows.value = portfolioRows.value + entity.copy(id = id)
        return id
    }

    override suspend fun getPortfolioAnalysisById(id: Long): AiPortfolioAnalysisHistoryEntity? =
        portfolioRows.value.firstOrNull { it.id == id }

    override suspend fun updatePortfolioReportJson(id: Long, reportJson: String) {
        portfolioRows.value = portfolioRows.value.map { row ->
            if (row.id == id) row.copy(reportJson = reportJson) else row
        }
    }

    override fun observeComparisonHistory(): Flow<List<AiComparisonAnalysisHistoryEntity>> = comparisonRows.map { rows ->
        rows.sortedWith(compareByDescending<AiComparisonAnalysisHistoryEntity> { it.createdAtMillis }.thenByDescending { it.id })
    }

    override suspend fun getComparisonHistory(): List<AiComparisonAnalysisHistoryEntity> =
        observeComparisonHistory().first()

    override suspend fun insertComparisonAnalysis(entity: AiComparisonAnalysisHistoryEntity): Long {
        val id = nextComparisonId++
        comparisonRows.value = comparisonRows.value + entity.copy(id = id)
        return id
    }

    override fun observeWhaleHistory(coinId: String): Flow<List<AiWhaleAnalysisHistoryEntity>> = whaleRows.map { rows ->
        rows.filter { it.coinId == coinId }
            .sortedWith(compareByDescending<AiWhaleAnalysisHistoryEntity> { it.createdAtMillis }.thenByDescending { it.id })
    }

    override suspend fun getWhaleHistory(coinId: String): List<AiWhaleAnalysisHistoryEntity> =
        observeWhaleHistory(coinId).first()

    override suspend fun insertWhaleAnalysis(entity: AiWhaleAnalysisHistoryEntity): Long {
        val id = nextWhaleId++
        whaleRows.value = whaleRows.value + entity.copy(id = id)
        return id
    }

    fun allChartRowsCount(): Int = chartRows.value.size
}

class AiAnalysisHistoryRepositoryTest {

    @Test
    fun `chart history keeps same-day markdown analyses and purges previous days automatically`() = runTest {
        var currentDay = "2026-12-01"
        val dao = FakeAiAnalysisHistoryDao()
        val repo = AiAnalysisHistoryRepositoryImpl(
            dao = dao,
            dayKeyProvider = { currentDay },
            zoneIdProvider = { ZoneOffset.UTC }
        )

        val report1 = AiChartAnalysisReport(
            headline = "Análise manhã",
            trendBias = AiTrendBias.BULLISH,
            markdown = "## Resumo\nAlta moderada com suporte em `$90k`."
        )
        val report2 = report1.copy(headline = "Análise tarde")

        repo.saveChartAnalysis("bitcoin", "BTC", "1D", "Linha", "$95k", report1, createdAtMillis = 1_000L)
        repo.saveChartAnalysis("bitcoin", "BTC", "7D", "Candlestick", "$96k", report2, createdAtMillis = 2_000L)

        val day1Entries = repo.getChartHistoryToday("bitcoin")
        assertEquals(2, day1Entries.size)
        assertEquals("Análise tarde", day1Entries[0].report.headline)
        assertEquals("## Resumo\nAlta moderada com suporte em `$90k`.", day1Entries[0].report.markdown)
        assertEquals("Análise manhã", day1Entries[1].report.headline)

        currentDay = "2026-12-02"
        repo.purgeExpiredChartHistory()
        assertEquals(0, repo.getChartHistoryToday("bitcoin").size)
        assertEquals(0, dao.allChartRowsCount())
    }

    @Test
    fun `portfolio history persists markdown permanently including scores and historical summaries`() = runTest {
        var currentDay = "2026-12-01"
        val dao = FakeAiAnalysisHistoryDao()
        val repo = AiAnalysisHistoryRepositoryImpl(
            dao = dao,
            dayKeyProvider = { currentDay },
            zoneIdProvider = { ZoneOffset.UTC }
        )

        val olderReport = AiPortfolioAnalysisReport(
            headline = "Carteira concentrada em BTC",
            healthRating = AiPortfolioHealth.CONCENTRATED,
            healthScore = 52,
            diversificationScore = 30,
            riskScore = 44,
            markdown = "## Diagnóstico\nBTC acima de **80%**.\n\n[Simular BTC em 60%](app://simulate/BTC/60)"
        )
        val newerReport = olderReport.copy(
            headline = "Carteira mais equilibrada",
            healthRating = AiPortfolioHealth.BALANCED,
            healthScore = 76,
            diversificationScore = 68,
            riskScore = 72,
            markdown = "## Evolução\n> Crescimento patrimonial de +15% desde a última leitura."
        )

        repo.savePortfolioAnalysis(
            totalBalanceFormatted = "R$ 10.000,00",
            totalInvestedFormatted = "R$ 9.000,00",
            totalPnLFormatted = "+R$ 1.000,00",
            unrealizedPnLPercentFormatted = "+11,1%",
            assetCount = 1,
            transactionCount = 2,
            report = olderReport,
            createdAtMillis = 1_700_000_000_000L
        )

        currentDay = "2026-12-10"
        repo.purgeExpiredChartHistory()

        repo.savePortfolioAnalysis(
            totalBalanceFormatted = "R$ 11.500,00",
            totalInvestedFormatted = "R$ 9.500,00",
            totalPnLFormatted = "+R$ 2.000,00",
            unrealizedPnLPercentFormatted = "+21,0%",
            assetCount = 3,
            transactionCount = 5,
            report = newerReport,
            createdAtMillis = 1_700_864_000_000L
        )

        val history = repo.getPortfolioHistory()
        assertEquals(2, history.size)
        val latest = history[0].report
        assertEquals("Carteira mais equilibrada", latest.headline)
        assertEquals(76, latest.healthScore)
        assertEquals(68, latest.diversificationScore)
        assertEquals(72, latest.riskScore)
        assertTrue(latest.markdown.contains("Crescimento patrimonial de +15%"))

        val summaries = repo.buildPortfolioHistoricalSummary(maxEntries = 6)
        assertEquals(2, summaries.size)
        assertTrue(summaries[0].contains("bal=R$ 10.000,00"))
        assertTrue(summaries[0].contains("score=52/100"))
        assertTrue(summaries[1].contains("bal=R$ 11.500,00"))
        assertTrue(summaries[1].contains("score=76/100"))
    }

    @Test
    fun `decodes legacy JSON history entries seamlessly into Markdown`() {
        val repo = AiAnalysisHistoryRepositoryImpl(
            dao = FakeAiAnalysisHistoryDao(),
            dayKeyProvider = { "2026-12-01" },
            zoneIdProvider = { ZoneOffset.UTC }
        )

        val legacyPortfolioJson = """
            {
              "headline": "Legado BTC",
              "healthRating": "CONCENTRATED",
              "summary": "Resumo legado.",
              "evolutionSummary": "Evoluiu +8%",
              "strengths": ["Lucro"],
              "risksAndConcentration": ["Concentração alta"],
              "actionableIdeas": ["Diversificar em ETH"],
              "disclaimer": "Educacional"
            }
        """.trimIndent()

        val decoded = repo.decodePortfolioReport(legacyPortfolioJson)
        assertNotNull(decoded)
        assertEquals("Legado BTC", decoded!!.headline)
        assertTrue(decoded.markdown.contains("Resumo legado."))
        assertTrue(decoded.markdown.contains("Evoluiu +8%"))
        assertTrue(decoded.markdown.contains("- [ ] Diversificar em ETH"))
    }

    @Test
    fun `persists and restores suggestedQuestions for chart and portfolio reports`() = runTest {
        val dao = FakeAiAnalysisHistoryDao()
        val repo = AiAnalysisHistoryRepositoryImpl(
            dao = dao,
            dayKeyProvider = { "2026-12-01" },
            zoneIdProvider = { ZoneOffset.UTC }
        )

        val chartQuestions = listOf("Qual nível invalida a alta?", "Como está o volume?")
        val chartReport = AiChartAnalysisReport(
            headline = "BTC em alta",
            trendBias = AiTrendBias.BULLISH,
            markdown = "## Leitura\nTendência positiva.",
            suggestedQuestions = chartQuestions,
            dayTradePrompt = "Pretende fazer um day trade com BTC (7D)?"
        )
        repo.saveChartAnalysis("bitcoin", "BTC", "7D", "Linha", "$95k", chartReport, createdAtMillis = 5_000L)

        val portfolioQuestions = listOf("Como diluir BTC?", "Onde alocar o próximo aporte?")
        val portfolioReport = AiPortfolioAnalysisReport(
            headline = "Carteira concentrada",
            healthRating = AiPortfolioHealth.CONCENTRATED,
            healthScore = 58,
            markdown = "## Diagnóstico\nFoco em BTC.",
            suggestedQuestions = portfolioQuestions
        )
        repo.savePortfolioAnalysis(
            totalBalanceFormatted = "R$ 10.000,00",
            totalInvestedFormatted = "R$ 9.000,00",
            totalPnLFormatted = "+R$ 1.000,00",
            unrealizedPnLPercentFormatted = "+11,1%",
            assetCount = 1,
            transactionCount = 2,
            report = portfolioReport,
            createdAtMillis = 6_000L
        )

        val savedChart = repo.getChartHistoryToday("bitcoin").single()
        assertEquals(chartQuestions, savedChart.report.suggestedQuestions)
        assertEquals("Pretende fazer um day trade com BTC (7D)?", savedChart.report.dayTradePrompt)

        val savedPortfolio = repo.getPortfolioHistory().single()
        assertEquals(portfolioQuestions, savedPortfolio.report.suggestedQuestions)
    }

    @Test
    fun `persists and restores followUpTurns including day trade metadata and ignores incomplete turns`() = runTest {
        val dao = FakeAiAnalysisHistoryDao()
        val repo = AiAnalysisHistoryRepositoryImpl(
            dao = dao,
            dayKeyProvider = { "2026-12-01" },
            zoneIdProvider = { ZoneOffset.UTC }
        )

        val chartEntry = repo.saveChartAnalysis(
            coinId = "bitcoin",
            coinSymbol = "BTC",
            timeframeLabel = "1D",
            chartTypeLabel = "Candlestick",
            priceFormatted = "$95k",
            report = AiChartAnalysisReport(
                headline = "BTC em alta",
                trendBias = AiTrendBias.BULLISH,
                markdown = "## Leitura\nTendência positiva."
            ),
            createdAtMillis = 7_000L
        )
        val portfolioEntry = repo.savePortfolioAnalysis(
            totalBalanceFormatted = "R$ 10.000,00",
            totalInvestedFormatted = "R$ 9.000,00",
            totalPnLFormatted = "+R$ 1.000,00",
            unrealizedPnLPercentFormatted = "+11,1%",
            assetCount = 2,
            transactionCount = 4,
            report = AiPortfolioAnalysisReport(
                headline = "Carteira equilibrada",
                healthRating = AiPortfolioHealth.BALANCED,
                healthScore = 75,
                markdown = "## Diagnóstico\nBom equilíbrio."
            ),
            createdAtMillis = 8_000L
        )

        val chartTurns = listOf(
            AiFollowUpTurn(
                id = "chart_turn_1",
                question = "Qual o principal suporte?",
                answerMarkdown = "Suporte imediato em **$92.500**.",
                suggestedQuestions = listOf("E se perder $92.500?")
            ),
            AiFollowUpTurn(
                id = "chart_turn_2",
                question = "Day Trade (Compra)",
                answerMarkdown = "## Plano\nEntrada em `$95.000`, stop em `$93.000`.",
                suggestedQuestions = listOf("Qual o alvo parcial?"),
                dayTradeVerdict = AiDayTradeVerdict.PASS,
                groundingSources = listOf(
                    AiGroundingSource(
                        title = "ETF inflows surge",
                        uri = "https://news.example.com/etf",
                        domain = "news.example.com"
                    )
                ),
                searchQueries = listOf("bitcoin news today")
            ),
            AiFollowUpTurn(
                id = "chart_turn_3",
                question = "Pergunta com erro",
                answerMarkdown = "",
                isStreaming = false,
                errorMessage = "Timeout"
            )
        )
        repo.updateChartFollowUps(chartEntry.id, chartTurns)

        val restoredChart = repo.getChartHistoryToday("bitcoin").single()
        assertEquals(2, restoredChart.followUpTurns.size)
        assertEquals("Qual o principal suporte?", restoredChart.followUpTurns[0].question)
        assertEquals("Suporte imediato em **$92.500**.", restoredChart.followUpTurns[0].answerMarkdown)
        assertEquals(AiDayTradeVerdict.PASS, restoredChart.followUpTurns[1].dayTradeVerdict)
        assertEquals(1, restoredChart.followUpTurns[1].groundingSources.size)
        assertEquals("news.example.com", restoredChart.followUpTurns[1].groundingSources[0].domain)
        assertEquals(listOf("bitcoin news today"), restoredChart.followUpTurns[1].searchQueries)

        val portfolioTurns = listOf(
            AiFollowUpTurn(
                id = "portfolio_turn_1",
                question = "Onde alocar o próximo aporte?",
                answerMarkdown = "Considere reforçar **ETH** para reduzir concentração.",
                suggestedQuestions = listOf("Qual percentual ideal de ETH?")
            )
        )
        repo.updatePortfolioFollowUps(portfolioEntry.id, portfolioTurns)

        val restoredPortfolio = repo.getPortfolioHistory().single()
        assertEquals(1, restoredPortfolio.followUpTurns.size)
        assertEquals("Onde alocar o próximo aporte?", restoredPortfolio.followUpTurns[0].question)
        assertEquals(
            listOf("Qual percentual ideal de ETH?"),
            restoredPortfolio.followUpTurns[0].suggestedQuestions
        )
    }
}
