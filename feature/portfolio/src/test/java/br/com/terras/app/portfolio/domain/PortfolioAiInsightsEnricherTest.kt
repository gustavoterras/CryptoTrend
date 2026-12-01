package br.com.terras.app.portfolio.domain

import br.com.terras.app.common.ai.AiMarkdownAction
import br.com.terras.app.common.ai.AiPortfolioAnalysisReport
import br.com.terras.app.common.ai.AiPortfolioHealth
import br.com.terras.app.dsm.ui.component.TrendColor
import br.com.terras.app.portfolio.domain.model.PortfolioHoldingVO
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PortfolioAiInsightsEnricherTest {

    private fun holding(
        coinId: String,
        symbol: String,
        name: String,
        allocationPercent: Double
    ): PortfolioHoldingVO = PortfolioHoldingVO(
        coinId = coinId,
        symbol = symbol,
        name = name,
        imageUrl = "https://example.com/$symbol.png",
        quantity = 1.0,
        averageBuyPrice = 100.0,
        currentPrice = 120.0,
        hasLiveQuote = true,
        investedCost = 100.0,
        currentValue = 120.0,
        unrealizedPnLValue = 20.0,
        unrealizedPnLPercentage = 20.0,
        realizedPnLValue = 0.0,
        change24hPercentage = 2.0,
        allocationPercentage = allocationPercent,
        quantityFormatted = "1",
        averageBuyPriceFormatted = "$100",
        currentPriceFormatted = "$120",
        currentValueFormatted = "$120",
        unrealizedPnLFormatted = "+$20",
        unrealizedPnLPercentageFormatted = "+20%",
        change24hFormatted = "+2%",
        allocationPercentageFormatted = "${allocationPercent.toInt()}%",
        unrealizedTrend = TrendColor.UP,
        change24hTrend = TrendColor.UP
    )

    @Test
    fun `computeDiversificationIndex increases monotonically with better diversification`() {
        val singleAsset = PortfolioAiInsightsEnricher.computeDiversificationIndex(listOf(100.0))
        val skewedTwo = PortfolioAiInsightsEnricher.computeDiversificationIndex(listOf(85.0, 15.0))
        val balancedTwo = PortfolioAiInsightsEnricher.computeDiversificationIndex(listOf(50.0, 50.0))
        val balancedFour = PortfolioAiInsightsEnricher.computeDiversificationIndex(listOf(25.0, 25.0, 25.0, 25.0))

        assertEquals(15, singleAsset)
        assertTrue(skewedTwo > singleAsset)
        assertTrue(balancedTwo > skewedTwo)
        assertTrue(balancedFour > balancedTwo)
    }

    @Test
    fun `resolveDisplayScores uses AI scores when provided and falls back cleanly when absent`() {
        val holdings = listOf(
            holding("bitcoin", "BTC", "Bitcoin", 85.0),
            holding("ethereum", "ETH", "Ethereum", 15.0)
        )
        val aiProvided = AiPortfolioAnalysisReport(
            headline = "Carteira equilibrada",
            healthRating = AiPortfolioHealth.BALANCED,
            healthScore = 81,
            diversificationScore = 64,
            riskScore = 75,
            markdown = "## Resumo"
        )
        val resolvedAi = PortfolioAiInsightsEnricher.resolveDisplayScores(aiProvided, holdings)
        assertEquals(81, resolvedAi.healthScore)
        assertEquals(64, resolvedAi.diversificationScore)
        assertEquals(75, resolvedAi.riskScore)

        val withoutScores = AiPortfolioAnalysisReport(
            headline = "Alta concentração",
            healthRating = AiPortfolioHealth.CONCENTRATED,
            markdown = "## Resumo"
        )
        val resolvedFallback = PortfolioAiInsightsEnricher.resolveDisplayScores(withoutScores, holdings)
        assertTrue(resolvedFallback.healthScore in 15..98)
        assertTrue(resolvedFallback.diversificationScore in 10..98)
        assertTrue(resolvedFallback.riskScore in 15..95)
    }

    @Test
    fun `extractSimulationTargets reads Markdown simulate links and falls back on high concentration`() {
        val holdings = listOf(
            holding("bitcoin", "BTC", "Bitcoin", 85.0),
            holding("ethereum", "ETH", "Ethereum", 15.0)
        )
        val markdownWithLink = """
            ## Propostas
            [Simular BTC em 55%](app://simulate/BTC/55)
        """.trimIndent()

        val extracted = PortfolioAiInsightsEnricher.extractSimulationTargets(
            markdown = markdownWithLink,
            holdings = holdings,
            isPortuguese = true
        )
        assertEquals(1, extracted.size)
        assertEquals("BTC", extracted[0].symbol)
        assertEquals(55.0, extracted[0].targetPercent, 0.01)

        val fallback = PortfolioAiInsightsEnricher.extractSimulationTargets(
            markdown = "## Sem links de simulação",
            holdings = holdings,
            isPortuguese = true
        )
        assertEquals(1, fallback.size)
        assertEquals("BTC", fallback[0].symbol)
        assertEquals(60.0, fallback[0].targetPercent, 0.01)
    }

    @Test
    fun `simulateRebalance redistributes reduced top asset and raises diversification score`() {
        val holdings = listOf(
            holding("bitcoin", "BTC", "Bitcoin", 85.0),
            holding("ethereum", "ETH", "Ethereum", 15.0)
        )
        val target = AiMarkdownAction.SimulateRebalance(
            symbol = "BTC",
            targetPercent = 55.0,
            label = "Simular BTC em 55%"
        )

        val result = PortfolioAiInsightsEnricher.simulateRebalance(
            holdings = holdings,
            activeTargets = listOf(target),
            newAssetReserveLabel = "Nova alocação"
        )

        val btc = result.assets.first { it.symbol == "BTC" }
        val eth = result.assets.first { it.symbol == "ETH" }
        assertEquals(55.0, btc.projectedPercent, 0.01)
        assertEquals(45.0, eth.projectedPercent, 0.01)
        assertTrue(result.projectedDiversificationScore > result.currentDiversificationScore)
        assertTrue(result.scoreDelta > 0)
    }

    @Test
    fun `simulateRebalance creates new allocation reserve bucket when reducing single-asset portfolio`() {
        val holdings = listOf(
            holding("bitcoin", "BTC", "Bitcoin", 100.0)
        )
        val target = AiMarkdownAction.SimulateRebalance(
            symbol = "BTC",
            targetPercent = 65.0,
            label = "Reduzir BTC para 65%"
        )

        val result = PortfolioAiInsightsEnricher.simulateRebalance(
            holdings = holdings,
            activeTargets = listOf(target),
            newAssetReserveLabel = "Nova alocação / Reserva"
        )

        val btc = result.assets.first { it.symbol == "BTC" }
        val reserve = result.assets.first { it.symbol == "NEW" }
        assertEquals(65.0, btc.projectedPercent, 0.01)
        assertEquals(35.0, reserve.projectedPercent, 0.01)
        assertEquals("Nova alocação / Reserva", reserve.name)
        assertTrue(result.scoreDelta > 20)
    }
}
