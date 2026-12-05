package br.com.terras.app.coinbase.products

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CoinbaseProductsServiceTest {

    @Test
    fun `parseOnlineUsdProducts keeps only online USD pairs and normalizes casing`() {
        val raw = """
            [
              {"id":"btc-usd","quote_currency":"usd","status":"online"},
              {"id":"ETH-EUR","quote_currency":"EUR","status":"online"},
              {"id":"OLD-USD","quote_currency":"USD","status":"delisted"},
              {"id":"SOL-USD","quote_currency":"USD"}
            ]
        """.trimIndent()

        val parsed = CoinbaseProductsServiceImpl.parseOnlineUsdProducts(raw)
        assertEquals(setOf("BTC-USD", "SOL-USD"), parsed)
    }

    @Test
    fun `parseOnlineUsdProducts returns empty set on malformed JSON`() {
        assertEquals(emptySet<String>(), CoinbaseProductsServiceImpl.parseOnlineUsdProducts("not-json"))
    }

    @Test
    fun `NoOpCoinbaseProductsService safely returns defaults`() = runBlocking {
        assertEquals(null, NoOpCoinbaseProductsService.getOnlineUsdProducts())
        assertTrue(NoOpCoinbaseProductsService.isUsdPairAvailable("BTC"))
        assertFalse(!NoOpCoinbaseProductsService.isUsdPairAvailable("ETH"))
    }
}
