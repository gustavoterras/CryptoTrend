package br.com.terras.app.market.network

import br.com.terras.app.coinbase.products.NoOpCoinbaseProductsService
import br.com.terras.app.market.model.MarketCoinTarget
import io.ktor.client.HttpClient
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class MarketCoinCatalogServiceTest {

    private val service = MarketCoinCatalogServiceImpl(
        baseUrl = "https://api.coingecko.com/api/",
        client = HttpClient(),
        productsService = NoOpCoinbaseProductsService,
        json = Json { ignoreUnknownKeys = true; isLenient = true }
    )

    @Test
    fun `parseMarketsJson extracts id symbol name and image`() {
        val raw = """
            [
              {"id": "bitcoin", "symbol": "btc", "name": "Bitcoin", "image": "https://img/btc.png"},
              {"id": "ethereum", "symbol": "eth", "name": "Ethereum", "image": "https://img/eth.png"},
              {"id": "bitcoin", "symbol": "btc", "name": "Duplicate Bitcoin", "image": ""}
            ]
        """.trimIndent()

        val parsed = service.parseMarketsJson(raw)
        assertEquals(2, parsed.size)
        assertEquals(
            MarketCoinTarget(
                coinId = "bitcoin",
                symbol = "BTC",
                name = "Bitcoin",
                imageUrl = "https://img/btc.png"
            ),
            parsed[0]
        )
        assertEquals("ETH", parsed[1].symbol)
    }

    @Test
    fun `parseSearchJson extracts coins array with large or thumb image`() {
        val raw = """
            {
              "coins": [
                {"id": "solana", "symbol": "sol", "name": "Solana", "large": "https://img/sol.png"},
                {"id": "chainlink", "symbol": "link", "name": "Chainlink", "thumb": "https://img/link.png"}
              ]
            }
        """.trimIndent()

        val parsed = service.parseSearchJson(raw)
        assertEquals(2, parsed.size)
        assertEquals("https://img/sol.png", parsed[0].imageUrl)
        assertEquals("https://img/link.png", parsed[1].imageUrl)
    }

    @Test
    fun `filterSupportedCoins removes unsupported pairs and stablecoins when requested`() {
        val candidates = listOf(
            MarketCoinTarget("bitcoin", "BTC", "Bitcoin"),
            MarketCoinTarget("tether", "USDT", "Tether"),
            MarketCoinTarget("monero", "XMR", "Monero"),
            MarketCoinTarget("solana", "SOL", "Solana")
        )
        val onlineProducts = setOf("BTC-USD", "USDT-USD", "SOL-USD")

        val popularFiltered = service.filterSupportedCoins(
            coins = candidates,
            onlineUsdProducts = onlineProducts,
            excludeStablecoins = true
        )
        assertEquals(listOf("BTC", "SOL"), popularFiltered.map { it.symbol })

        val searchFiltered = service.filterSupportedCoins(
            coins = candidates,
            onlineUsdProducts = onlineProducts,
            excludeStablecoins = false
        )
        assertEquals(listOf("BTC", "USDT", "SOL"), searchFiltered.map { it.symbol })
    }
}
