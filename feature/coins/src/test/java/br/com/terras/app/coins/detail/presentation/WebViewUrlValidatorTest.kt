package br.com.terras.app.coins.detail.presentation

import br.com.terras.app.dsm.ui.component.WebViewShareFormatter
import br.com.terras.app.dsm.ui.component.WebViewUrlValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WebViewUrlValidatorTest {

    @Test
    fun `sanitizeHttpsWebUrl allows valid https URLs and blocks unsafe schemes or cleartext http`() {
        assertEquals(
            "https://www.coingecko.com/en/coins/bitcoin",
            WebViewUrlValidator.sanitizeHttpsWebUrl("  https://www.coingecko.com/en/coins/bitcoin  ")
        )
        assertNull(WebViewUrlValidator.sanitizeHttpsWebUrl("http://example.com/news"))
        assertNull(WebViewUrlValidator.sanitizeHttpsWebUrl("javascript:alert(1)"))
        assertNull(WebViewUrlValidator.sanitizeHttpsWebUrl("file:///etc/hosts"))
        assertNull(WebViewUrlValidator.sanitizeHttpsWebUrl("content://com.android.contacts/data"))
        assertNull(WebViewUrlValidator.sanitizeHttpsWebUrl("data:text/html,<script>alert(1)</script>"))
        assertNull(WebViewUrlValidator.sanitizeHttpsWebUrl("intent://scan/#Intent;scheme=zxing;end"))
        assertNull(WebViewUrlValidator.sanitizeHttpsWebUrl("https://user:pass@evil.example.com/"))
        assertNull(WebViewUrlValidator.sanitizeHttpsWebUrl("https://example.com/path\nnewline"))
    }

    @Test
    fun `sanitizeExternalHttpUrl allows https and http while blocking script and file schemes`() {
        assertEquals(
            "https://news.example.com/btc",
            WebViewUrlValidator.sanitizeExternalHttpUrl("https://news.example.com/btc")
        )
        assertEquals(
            "http://legacy.example.com/feed",
            WebViewUrlValidator.sanitizeExternalHttpUrl("http://legacy.example.com/feed")
        )
        assertNull(WebViewUrlValidator.sanitizeExternalHttpUrl("javascript:void(0)"))
        assertNull(WebViewUrlValidator.sanitizeExternalHttpUrl("file:///data/local/tmp"))
        assertNull(WebViewUrlValidator.sanitizeExternalHttpUrl("https://token@evil.example.com"))
    }

    @Test
    fun `WebViewShareFormatter formats host title and share payload cleanly`() {
        val url = "https://www.CoinTelegraph.com/news/bitcoin-etf"
        assertEquals("cointelegraph.com", WebViewShareFormatter.extractHost(url))
        assertEquals(
            "Bitcoin ETF surge\n$url",
            WebViewShareFormatter.formatTitleAndLink("Bitcoin ETF surge", url)
        )
        assertEquals(
            url,
            WebViewShareFormatter.formatTitleAndLink("about:blank", url)
        )
        val payload = WebViewShareFormatter.formatPlainText(
            title = "Bitcoin ETF surge",
            rawUrl = url,
            viaFooter = "Via CryptoTrend"
        )
        assertTrue(payload.contains("Bitcoin ETF surge"))
        assertTrue(payload.contains(url))
        assertTrue(payload.contains("Via CryptoTrend • cointelegraph.com"))
    }
}
