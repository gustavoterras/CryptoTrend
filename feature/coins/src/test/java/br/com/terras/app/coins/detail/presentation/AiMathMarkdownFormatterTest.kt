package br.com.terras.app.coins.detail.presentation

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import br.com.terras.app.dsm.ui.component.AiMathMarkdownFormatter
import br.com.terras.app.dsm.ui.component.MarkdownBlock
import br.com.terras.app.dsm.ui.component.parseMarkdownBlocks
import br.com.terras.app.dsm.ui.component.parseRichInlineMarkdown
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AiMathMarkdownFormatterTest {

    @Test
    fun `formats loss display formula from screenshot cleanly`() {
        val raw = """\text{Loss} = 0.2207 \times \$1,200.00 = \mathbf{\$264.84}"""
        val formatted = AiMathMarkdownFormatter.formatLatexToReadableMath(raw)
        assertEquals("Loss = 0.2207 × $1,200.00 = **$264.84**", formatted)
    }

    @Test
    fun `formats position quantity fraction formula from screenshot cleanly`() {
        val raw =
            """\text{Quantity} = \frac{\text{Max Risk}}{|\text{Entry} - \text{Stop}|} = \frac{\$1,000.00}{\$1,200.00} = \mathbf{0.8333\text{ BTC}}"""
        val formatted = AiMathMarkdownFormatter.formatLatexToReadableMath(raw)
        assertEquals(
            "Quantity = Max Risk / |Entry - Stop| = $1,000.00 / $1,200.00 = **0.8333 BTC**",
            formatted
        )
    }

    @Test
    fun `wraps compound fraction numerator or denominator in parentheses when needed`() {
        val raw = """\frac{a + b}{c - d} = \sqrt{16} + x^2"""
        val formatted = AiMathMarkdownFormatter.formatLatexToReadableMath(raw)
        assertEquals("(a + b) / (c - d) = √(16) + x²", formatted)
    }

    @Test
    fun `preserves ordinary currency dollar signs and ranges untouched`() {
        val spotLine = "Spot Cap Allocation: $10,000.00 / $45,300.00 = 0.2207 BTC"
        val riskLine =
            "Well inside your $1,000.00 risk ceiling (actual risk is ~2.65% of your $10,000 total capital)."
        val rangeLine = "Expected support range $100-$200 remains intact."

        val spotStart = spotLine.indexOf('$')
        assertNull(AiMathMarkdownFormatter.findInlineLatexEnd(spotLine, spotStart))

        val riskStart = riskLine.indexOf('$')
        assertNull(AiMathMarkdownFormatter.findInlineLatexEnd(riskLine, riskStart))

        val rangeStart = rangeLine.indexOf('$')
        assertNull(AiMathMarkdownFormatter.findInlineLatexEnd(rangeLine, rangeStart))

        val annotated = parseRichInlineMarkdown(spotLine, Color.Gray, Color.White)
        assertEquals(spotLine, annotated.text)
    }

    @Test
    fun `parses inline latex bullet with escaped dollars into monospace code pill`() {
        val bullet =
            """**Notional Exposure:** $0.8333 \times \$45,300.00 = \mathbf{\$37,748.49\text{ USD}}$ (~3.77x account leverage)."""
        val annotated = parseRichInlineMarkdown(bullet, Color.DarkGray, Color.White)

        assertTrue(annotated.text.contains("Notional Exposure:"))
        assertTrue(annotated.text.contains("0.8333 × $45,300.00 = $37,748.49 USD"))
        assertTrue(annotated.text.contains("(~3.77x account leverage)."))
        assertFalse(annotated.text.contains("\\times"))
        assertFalse(annotated.text.contains("\\mathbf"))
        assertFalse(annotated.text.contains("\\text"))

        assertTrue(
            annotated.spanStyles.any {
                it.item.fontFamily == FontFamily.Monospace &&
                    annotated.text.substring(it.start, it.end).contains("0.8333 × $45,300.00")
            }
        )
        assertTrue(
            annotated.spanStyles.any {
                it.item.fontWeight == FontWeight.Bold &&
                    annotated.text.substring(it.start, it.end) == "$37,748.49 USD"
            }
        )
    }

    @Test
    fun `parseMarkdownBlocks strips all hashes on H4 headings and parses formula and code blocks`() {
        val markdown = """
            Intro paragraph
            $$\text{Loss} = 0.2207 \times \$1,200.00 = \mathbf{\$264.84}$$

            #### Option B: Margin / Derivatives Sizing (Targeting Full $1,000 Risk Limit)
            - Position Quantity Formula:
            \[
            \text{RSI}_{14} \geq 70 \implies \text{Overbought}
            \]

            ```json
            {"riskUsd": 1000}
            ```
        """.trimIndent()

        val blocks = parseMarkdownBlocks(markdown)
        assertEquals(6, blocks.size)

        assertEquals(MarkdownBlock.Paragraph("Intro paragraph", emptyList()), blocks[0])
        assertEquals(
            MarkdownBlock.FormulaBlock("Loss = 0.2207 × $1,200.00 = **$264.84**"),
            blocks[1]
        )
        assertEquals(
            MarkdownBlock.Heading(
                level = 3,
                text = "Option B: Margin / Derivatives Sizing (Targeting Full $1,000 Risk Limit)"
            ),
            blocks[2]
        )
        assertEquals(
            MarkdownBlock.BulletItem("Position Quantity Formula:", emptyList()),
            blocks[3]
        )
        assertEquals(
            MarkdownBlock.FormulaBlock("RSI_14 ≥ 70 ⇒ Overbought"),
            blocks[4]
        )
        assertEquals(
            MarkdownBlock.CodeBlock(language = "json", code = "{\"riskUsd\": 1000}"),
            blocks[5]
        )
    }
}
