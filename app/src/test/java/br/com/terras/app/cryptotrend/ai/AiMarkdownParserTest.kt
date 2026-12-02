package br.com.terras.app.cryptotrend.ai

import br.com.terras.app.common.ai.AiDayTradeVerdict
import br.com.terras.app.common.ai.AiGroundingSource
import br.com.terras.app.common.ai.AiMarkdownAction
import br.com.terras.app.common.ai.AiMarkdownParser
import br.com.terras.app.common.ai.AiPortfolioHealth
import br.com.terras.app.common.ai.AiTrendBias
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class AiMarkdownParserTest {

    @Test
    fun `suppresses incomplete frontmatter while streaming and parses once body starts`() {
        assertNull(
            AiMarkdownParser.parsePortfolioMarkdown(
                raw = "---\nhealth: CONCENTRATED\nhealthScore: 62",
                isPortuguese = true,
                isStreaming = true
            )
        )

        val streamed = """
            ---
            health: CONCENTRATED
            healthScore: 62
            diversificationScore: 38
            riskScore: 48
            ---
            # Carteira concentrada em Bitcoin

            ## Diagnóstico
            **82%** do saldo está em `BTC`.
        """.trimIndent()

        val report = AiMarkdownParser.parsePortfolioMarkdown(
            raw = streamed,
            isPortuguese = true,
            isStreaming = true
        )
        assertNotNull(report)
        assertEquals("Carteira concentrada em Bitcoin", report!!.headline)
        assertEquals(AiPortfolioHealth.CONCENTRATED, report.healthRating)
        assertEquals(62, report.healthScore)
        assertEquals(38, report.diversificationScore)
        assertEquals(48, report.riskScore)
        assertEquals("## Diagnóstico\n**82%** do saldo está em `BTC`.", report.markdown)
    }

    @Test
    fun `parses chart markdown with fenced block and bias frontmatter`() {
        val raw = """
            ```markdown
            ---
            bias: BULLISH
            ---
            # BTC rompe resistência imediata

            ## Níveis-chave
            - Suporte: `${'$'}92.000`
            - Resistência: `${'$'}98.500`
            ```
        """.trimIndent()

        val report = AiMarkdownParser.parseChartMarkdown(raw, isPortuguese = true)
        assertNotNull(report)
        assertEquals("BTC rompe resistência imediata", report!!.headline)
        assertEquals(AiTrendBias.BULLISH, report.trendBias)
        assertEquals("## Níveis-chave\n- Suporte: `${'$'}92.000`\n- Resistência: `${'$'}98.500`", report.markdown)
    }

    @Test
    fun `parses interactive app action links and extracts unique simulation targets`() {
        val chart = AiMarkdownParser.parseActionLink("Ver gráfico BTC", "app://chart/btc")
        assertEquals(AiMarkdownAction.OpenChart(symbol = "BTC", label = "Ver gráfico BTC"), chart)

        val trade = AiMarkdownParser.parseActionLink("Registrar aporte ETH", "app://trade/eth")
        assertEquals(AiMarkdownAction.OpenTrade(symbol = "ETH", label = "Registrar aporte ETH"), trade)

        val generalTrade = AiMarkdownParser.parseActionLink("Nova operação", "app://trade")
        assertEquals(AiMarkdownAction.OpenTrade(symbol = null, label = "Nova operação"), generalTrade)

        val dayTrade = AiMarkdownParser.parseActionLink("Pretende fazer um day trade?", "app://daytrade")
        assertEquals(AiMarkdownAction.StartDayTrade(label = "Pretende fazer um day trade?"), dayTrade)

        val markdown = """
            ## Propostas de melhoria
            - [ ] Reduzir peso em BTC para 60%
            [Simular BTC em 60%](app://simulate/BTC/60) [Ver gráfico BTC](app://chart/BTC)
            [Simular reserva em 15%](app://simulate/NEW/15)
        """.trimIndent()

        val sims = AiMarkdownParser.extractSimulationActions(markdown)
        assertEquals(2, sims.size)
        assertEquals("BTC", sims[0].symbol)
        assertEquals(60.0, sims[0].targetPercent, 0.01)
        assertEquals("NEW", sims[1].symbol)
        assertEquals(15.0, sims[1].targetPercent, 0.01)

        val ask = AiMarkdownParser.parseActionLink("Como diluir BTC sem vender?", "app://ask")
        assertEquals(
            AiMarkdownAction.AskFollowUp(
                question = "Como diluir BTC sem vender?",
                label = "Como diluir BTC sem vender?"
            ),
            ask
        )
    }

    @Test
    fun `extracts suggested follow-up questions and removes trailing questions heading from body`() {
        val raw = """
            ---
            health: CONCENTRATED
            healthScore: 60
            ---
            # Alta concentração em BTC

            ## Diagnóstico
            BTC representa **85%** da carteira.

            ## Próximas perguntas
            - [Como reduzir concentração em BTC usando apenas novos aportes?](app://ask)
            - [Qual seria o impacto de levar ETH para 25%?](app://ask)
            - [Quais riscos existem se BTC cair 20%?](app://ask)
        """.trimIndent()

        val report = AiMarkdownParser.parsePortfolioMarkdown(raw, isPortuguese = true)
        assertNotNull(report)
        assertEquals(3, report!!.suggestedQuestions.size)
        assertEquals(
            "Como reduzir concentração em BTC usando apenas novos aportes?",
            report.suggestedQuestions[0]
        )
        assertEquals("## Diagnóstico\nBTC representa **85%** da carteira.", report.markdown)
    }

    @Test
    fun `extracts dayTradePrompt separately from suggestedQuestions in chart report`() {
        val raw = """
            ---
            bias: BULLISH
            ---
            # BTC testa topo intraday

            ## Leitura
            Volume comprador sustenta o rompimento.

            ## Próximas perguntas
            - [Pretende fazer um day trade com BTC agora? Calcule entrada, stop e tamanho de posição.](app://daytrade)
            - [O que invalida o suporte imediato?](app://ask)
            - [Qual alvo de curto prazo observar?](app://ask)
        """.trimIndent()

        val report = AiMarkdownParser.parseChartMarkdown(raw, isPortuguese = true)
        assertNotNull(report)
        assertEquals(
            "Pretende fazer um day trade com BTC agora? Calcule entrada, stop e tamanho de posição.",
            report!!.dayTradePrompt
        )
        assertEquals(
            listOf(
                "O que invalida o suporte imediato?",
                "Qual alvo de curto prazo observar?"
            ),
            report.suggestedQuestions
        )
        assertEquals("## Leitura\nVolume comprador sustenta o rompimento.", report.markdown)
    }

    @Test
    fun `parses follow-up markdown answer and fresh suggested questions`() {
        val raw = """
            Você pode direcionar os próximos aportes para `ETH` até equilibrar os pesos.

            [Simular ETH em 25%](app://simulate/ETH/25)

            ### Continue exploring
            [Quanto tempo levaria com aportes mensais de R${'$'} 1.000?](app://ask)
            [Vale manter uma reserva em stablecoin?](app://ask)
        """.trimIndent()

        val answer = AiMarkdownParser.parseFollowUpMarkdown(raw, isStreaming = false)
        assertNotNull(answer)
        assertEquals(
            "Você pode direcionar os próximos aportes para `ETH` até equilibrar os pesos.\n\n[Simular ETH em 25%](app://simulate/ETH/25)",
            answer!!.markdown
        )
        assertEquals(
            listOf(
                "Quanto tempo levaria com aportes mensais de R${'$'} 1.000?",
                "Vale manter uma reserva em stablecoin?"
            ),
            answer.suggestedQuestions
        )
    }

    @Test
    fun `parses day trade markdown verdict, grounding sources, and follow-up questions`() {
        val raw = """
            ---
            verdict: PASS
            ---
            ## Gatekeeper de Risco
            Sem eventos críticos bloqueantes.

            ## Plano de Execução
            - Entrada: `R${'$'} 500.000,00`
            - Stop-Loss: `R${'$'} 490.000,00`

            ### Próximos passos
            - [Onde mover o stop para break-even?](app://ask)
            - [Qual cenário transforma o veredito em BLOCK?](app://ask)
        """.trimIndent()

        val sources = listOf(
            AiGroundingSource(
                title = "Bitcoin holds gains ahead of US macro data",
                uri = "https://example.com/btc-news",
                domain = "example.com"
            )
        )
        val answer = AiMarkdownParser.parseDayTradeMarkdown(
            raw = raw,
            groundingSources = sources,
            searchQueries = listOf("Bitcoin news today"),
            isStreaming = false
        )

        assertNotNull(answer)
        assertEquals(AiDayTradeVerdict.PASS, answer!!.dayTradeVerdict)
        assertEquals(sources, answer.groundingSources)
        assertEquals(listOf("Bitcoin news today"), answer.searchQueries)
        assertEquals(
            listOf(
                "Onde mover o stop para break-even?",
                "Qual cenário transforma o veredito em BLOCK?"
            ),
            answer.suggestedQuestions
        )
        assertEquals(
            "## Gatekeeper de Risco\nSem eventos críticos bloqueantes.\n\n## Plano de Execução\n- Entrada: `R${'$'} 500.000,00`\n- Stop-Loss: `R${'$'} 490.000,00`",
            answer.markdown
        )
    }
}
