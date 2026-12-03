package br.com.terras.app.database.cache

import br.com.terras.app.database.portfolio.CoinSymbolIconRow
import br.com.terras.app.database.portfolio.PortfolioTransactionDao
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class LocalCoinIconRepositoryImplTest {

    private val listCacheDao: ListCacheDao = mockk()
    private val portfolioTransactionDao: PortfolioTransactionDao = mockk()

    @Test
    fun `getCachedIconsBySymbol extracts icons from Room market, trending, and transaction caches`() = runTest {
        coEvery { listCacheDao.getCoinIconEntries() } returns listOf(
            ListCacheEntity(
                cacheKey = "coins_market:page_10:usd",
                category = "coins_market",
                currency = "usd",
                payloadJson = """[{"symbol":"sol","image":"https://img/wrapped_sol.png"}]""",
                fetchedAtMillis = 200L,
                priceUpdatedAtMillis = 200L
            ),
            ListCacheEntity(
                cacheKey = "coins_market:page_1:usd",
                category = "coins_market",
                currency = "usd",
                payloadJson = """
                    [
                      {"symbol":"btc","image":"https://img/btc.png"},
                      {"symbol":"sol","image":"https://img/sol.png"}
                    ]
                """.trimIndent(),
                fetchedAtMillis = 100L,
                priceUpdatedAtMillis = 100L
            ),
            ListCacheEntity(
                cacheKey = "coins_trending:global",
                category = "trending",
                currency = "global",
                payloadJson = """
                    {
                      "coins": [
                        {"item":{"symbol":"sui","large":"https://img/sui_large.png","thumb":"https://img/sui_thumb.png"}}
                      ]
                    }
                """.trimIndent(),
                fetchedAtMillis = 150L,
                priceUpdatedAtMillis = 150L
            )
        )
        coEvery { portfolioTransactionDao.getSavedCoinIcons() } returns listOf(
            CoinSymbolIconRow(coinSymbol = "ada", coinImageUrl = "https://img/ada.png"),
            CoinSymbolIconRow(coinSymbol = "btc", coinImageUrl = "https://img/old_btc.png")
        )

        val repo = LocalCoinIconRepositoryImpl(listCacheDao, portfolioTransactionDao)
        val result = repo.getCachedIconsBySymbol()

        assertEquals("https://img/btc.png", result["BTC"])
        assertEquals("https://img/sol.png", result["SOL"])
        assertEquals("https://img/sui_large.png", result["SUI"])
        assertEquals("https://img/ada.png", result["ADA"])
    }
}
