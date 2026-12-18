package br.com.terras.app.cryptotrend.ai

import br.com.terras.app.common.ai.AiChartAnalysisRequest
import br.com.terras.app.common.ai.AiDayTradeAnalysisRequest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FirebaseCryptoAiAnalyzerInputsTest {

    private val analyzer = FirebaseCryptoAiAnalyzer(OnChainAiStructuredEngine())

    private fun sampleRequest(
        confluenceSummary: String? = null,
        macroSummary: String? = null,
        languageTag: String = "pt"
    ): AiChartAnalysisRequest = AiChartAnalysisRequest(
        coinId = "bitcoin",
        coinName = "Bitcoin",
        coinSymbol = "BTC",
        currentPriceFormatted = "$95,000.00",
        rawPrice = 95_000.0,
        timeframeLabel = "24H",
        chartTypeLabel = "Candlestick",
        change24hFormatted = "+2.5%",
        high24hFormatted = "$96,000.00",
        low24hFormatted = "$92,000.00",
        volume24hFormatted = "$32B",
        periodChanges = listOf("24H" to "+2.5%"),
        chartPointsCount = 24,
        periodStartPriceFormatted = "$92,680.00",
        periodEndPriceFormatted = "$95,000.00",
        periodMinPriceFormatted = "$92,000.00",
        periodMaxPriceFormatted = "$96,000.00",
        periodChangePercentFormatted = "+2.5%",
        sampledPointsSummary = "10:00=$94,000 | 11:00=$95,000",
        confluenceSignalsSummary = confluenceSummary,
        macroContextSummary = macroSummary,
        languageTag = languageTag
    )

    @Test
    fun `buildChartInputs embeds confluence signals block for chart and day trade requests`() {
        val confluencePayload = "Verdict=STRONG_BUY (Compra Forte) | Score=+64/100 | Agreement=85%"
        val request = sampleRequest(
            confluenceSummary = confluencePayload,
            macroSummary = "=== FLUXO ON-CHAIN E BALEIAS ===\nNet Flow=+$12M"
        )

        val chartInputs = analyzer.buildChartInputs(request)
        val sampledSummary = chartInputs["sampledPointsSummary"] as String

        assertTrue(sampledSummary.contains("SINAIS DE CONFLUÊNCIA MULTI-PILAR DO APP"))
        assertTrue(sampledSummary.contains(confluencePayload))
        assertTrue(sampledSummary.contains("COMPLEMENTO DE VISÃO MACRO NO CHAT"))

        val dayTradeInputs = analyzer.buildDayTradeInputs(
            AiDayTradeAnalysisRequest(
                chartRequest = request,
                capitalAmount = 1_000.0,
                capitalFormatted = "$1,000.00",
                maxRiskAmount = 20.0,
                maxRiskFormatted = "$20.00",
                maxRiskPercentFormatted = "2.0%",
                currencyCode = "USD",
                tradeDirection = "LONG"
            )
        )
        val dayTradeSummary = dayTradeInputs["sampledPointsSummary"] as String
        assertTrue(dayTradeSummary.contains(confluencePayload))
    }

    @Test
    fun `buildChartInputs omits confluence block when summary is null or blank`() {
        val inputs = analyzer.buildChartInputs(sampleRequest(confluenceSummary = "   ", languageTag = "en"))
        val sampledSummary = inputs["sampledPointsSummary"] as String

        assertFalse(sampledSummary.contains("APP MULTI-PILLAR CONFLUENCE SIGNALS"))
    }
}
