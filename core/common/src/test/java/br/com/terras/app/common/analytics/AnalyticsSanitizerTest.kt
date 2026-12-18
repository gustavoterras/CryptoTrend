package br.com.terras.app.common.analytics

import org.junit.Assert.assertEquals
import org.junit.Test

class AnalyticsSanitizerTest {

    @Test
    fun `extractDomain strips scheme path query and www prefix`() {
        assertEquals(
            "coindesk.com",
            AnalyticsSanitizer.extractDomain("https://www.coindesk.com/markets/2026/12/btc?utm_source=app&ref=1")
        )
        assertEquals(
            "cointelegraph.com",
            AnalyticsSanitizer.extractDomain("http://cointelegraph.com/news/eth")
        )
    }

    @Test
    fun `extractDomain returns unknown for blank or invalid urls`() {
        assertEquals("unknown", AnalyticsSanitizer.extractDomain(""))
        assertEquals("unknown", AnalyticsSanitizer.extractDomain("not a url"))
    }

    @Test
    fun `sanitizeSearchTerm trims lowercases and truncates to 60 chars`() {
        assertEquals("bitcoin", AnalyticsSanitizer.sanitizeSearchTerm("  BitCoin  "))
        val longQuery = "a".repeat(120)
        assertEquals(60, AnalyticsSanitizer.sanitizeSearchTerm(longQuery).length)
    }

    @Test
    fun `sanitizeParam trims and caps length at 100 chars`() {
        val longValue = " " + "x".repeat(150) + " "
        assertEquals(100, AnalyticsSanitizer.sanitizeParam(longValue).length)
    }

    @Test
    fun `NoOpAnalyticsTracker accepts events without throwing`() {
        NoOpAnalyticsTracker.track(AnalyticsEvent.ScreenView("coins_list"))
        NoOpAnalyticsTracker.track(AnalyticsEvent.FavoriteToggled("bitcoin", true))
    }
}
