package br.com.terras.app.coins.detail.presentation

import br.com.terras.app.dsm.ui.component.AiDayTradeVerdictUi
import br.com.terras.app.dsm.ui.component.AiFollowUpTurnUi
import br.com.terras.app.dsm.ui.component.AiGroundingSourceUi
import br.com.terras.app.dsm.ui.component.AiReportShareFormatter
import br.com.terras.app.dsm.ui.component.ShareReportLabels
import br.com.terras.app.dsm.ui.component.ShareableAiReportData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AiReportShareFormatterTest {

    private val ptLabels = ShareReportLabels(
        followUpSectionTitle = "Perguntas e continuação",
        youLabel = "Você",
        sourcesLabel = "Fontes",
        formulaLabel = "Fórmula",
        codeLabel = "Código",
        verdictPassLabel = "APROVADO • PASS",
        verdictWaitLabel = "AGUARDAR • WAIT",
        verdictBlockLabel = "BLOQUEADO • BLOCK",
        generatedByFooter = "Gerado com CryptoTrend IA"
    )

    @Test
    fun `formatPlainText renders clean report stripping internal app links and asset banners`() {
        val report = ShareableAiReportData(
            sheetTitle = "Análise Gráfica com IA",
            contextSubtitle = "Bitcoin (BTC) • 24H",
            statusLabel = "Viés de Alta",
            metaLabels = listOf("Salvo às 14:30", "MA(7,25)"),
            headline = "![Bitcoin](coin://BTC) **Bitcoin** sustenta suporte em `$65,000`",
            markdown = """
                ![Banner](asset://wealth_evolution)

                ## Leitura Técnica
                - Preço acima da média móvel com **momentum comprador**.
                - Fórmula de risco:
                $$\text{Loss} = 0.5 \times \$200 = \mathbf{\$100}$$
                - [ ] Confirmar fechamento acima de `$66,200`
                - [ ] Ajustar stop abaixo de `$64,100`

                | Nível | Preço |
                | --- | --- |
                | Suporte | $64,800 |
                | Resistência | $67,500 |

                [Ver gráfico BTC](app://chart/BTC)
            """.trimIndent(),
            checkedItemKeys = setOf("chk_0"),
            fileSlug = "BTC-24H"
        )

        val formatted = AiReportShareFormatter.formatPlainText(report, ptLabels)

        assertTrue(formatted.contains("Análise Gráfica com IA"))
        assertTrue(formatted.contains("Bitcoin (BTC) • 24H"))
        assertTrue(formatted.contains("Viés de Alta • Salvo às 14:30 • MA(7,25)"))
        assertTrue(formatted.contains("Bitcoin sustenta suporte em $65,000"))
        assertFalse(formatted.contains("Bitcoin Bitcoin"))
        assertFalse(formatted.contains("coin://"))
        assertFalse(formatted.contains("asset://"))
        assertFalse(formatted.contains("app://chart/BTC"))
        assertFalse(formatted.contains("Ver gráfico BTC"))
        assertTrue(formatted.contains("• Preço acima da média móvel com momentum comprador."))
        assertTrue(formatted.contains("Fórmula: Loss = 0.5 × $200 = $100"))
        assertTrue(formatted.contains("[✓] Confirmar fechamento acima de $66,200"))
        assertTrue(formatted.contains("[ ] Ajustar stop abaixo de $64,100"))
        assertTrue(formatted.contains("Nível | Preço"))
        assertTrue(formatted.contains("Suporte | $64,800"))
        assertTrue(formatted.contains("— Gerado com CryptoTrend IA"))
    }

    @Test
    fun `formatPlainText includes completed followUpTurns with verdict and sources and skips incomplete turns`() {
        val report = ShareableAiReportData(
            sheetTitle = "Análise Gráfica com IA",
            contextSubtitle = "Ethereum (ETH) • 7D",
            statusLabel = "Neutro",
            headline = "Consolidação lateral",
            markdown = "Mercado aguardando catalisador.",
            followUpTurns = listOf(
                AiFollowUpTurnUi(
                    id = "turn_1",
                    question = "Qual o plano de Day Trade?",
                    answerMarkdown = """
                        Entrada apenas na confirmação.
                        - [ ] Romper `$3,250`
                    """.trimIndent(),
                    dayTradeVerdict = AiDayTradeVerdictUi.WAIT,
                    groundingSources = listOf(
                        AiGroundingSourceUi(
                            title = "CoinDesk Market Brief",
                            uri = "https://coindesk.com/eth",
                            domain = "coindesk.com"
                        )
                    ),
                    isStreaming = false
                ),
                AiFollowUpTurnUi(
                    id = "turn_2",
                    question = "Pergunta em andamento",
                    answerMarkdown = "Parcial...",
                    isStreaming = true
                ),
                AiFollowUpTurnUi(
                    id = "turn_3",
                    question = "Pergunta com erro",
                    errorMessage = "Falha de rede"
                )
            ),
            checkedItemKeys = setOf("turn_1_chk_0")
        )

        val formatted = AiReportShareFormatter.formatPlainText(report, ptLabels)

        assertTrue(formatted.contains("— Perguntas e continuação —"))
        assertTrue(formatted.contains("Você: Qual o plano de Day Trade?"))
        assertTrue(formatted.contains("[AGUARDAR • WAIT]"))
        assertTrue(formatted.contains("[✓] Romper $3,250"))
        assertTrue(formatted.contains("Fontes: coindesk.com (https://coindesk.com/eth)"))
        assertFalse(formatted.contains("Pergunta em andamento"))
        assertFalse(formatted.contains("Pergunta com erro"))
    }

    @Test
    fun `buildPdfFileName sanitizes accents symbols and whitespace`() {
        val fileName = AiReportShareFormatter.buildPdfFileName(
            ShareableAiReportData(
                sheetTitle = "Análise",
                contextSubtitle = "Bitcoin",
                fileSlug = "Portfólio Ásia / BTC (24H)"
            )
        )
        assertEquals("cryptotrend-portfolio-asia-btc-24h.pdf", fileName)
    }
}
