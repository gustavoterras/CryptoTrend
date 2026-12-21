package br.com.terras.app.cryptotrend.widget.data

import br.com.terras.app.cryptotrend.widget.model.WidgetCoinSnapshot
import br.com.terras.app.cryptotrend.widget.model.WidgetInstanceConfig
import br.com.terras.app.cryptotrend.widget.model.WidgetSortOrder
import br.com.terras.app.cryptotrend.widget.model.WidgetType
import br.com.terras.app.database.portfolio.PortfolioTransactionRecord
import br.com.terras.app.database.portfolio.PortfolioTransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetDomainLogicTest {

    @Test
    fun collectUniqueBatchCoinIds_deduplicatesAcrossAllSources() {
        val configs = listOf(
            WidgetInstanceConfig(appWidgetId = 1, widgetType = WidgetType.SINGLE_COIN, selectedCoinId = "Bitcoin"),
            WidgetInstanceConfig(appWidgetId = 2, widgetType = WidgetType.SINGLE_COIN, selectedCoinId = "solana"),
            WidgetInstanceConfig(appWidgetId = 3, widgetType = WidgetType.PORTFOLIO)
        )
        val batch = WidgetDomainLogic.collectUniqueBatchCoinIds(
            activeConfigs = configs,
            hasPortfolioWidget = true,
            hasFavoritesWidget = true,
            favoriteIds = listOf("bitcoin", "ethereum", " SOLANA "),
            portfolioHoldingCoinIds = listOf("ethereum", "chainlink"),
            simBotCoinIds = listOf("BITCOIN", "cardano")
        )
        assertEquals(
            listOf("bitcoin", "ethereum", "solana", "chainlink", "cardano"),
            batch
        )
    }

    @Test
    fun collectUniqueBatchCoinIds_excludesFavoritesWhenWidgetNotInstalled() {
        val batch = WidgetDomainLogic.collectUniqueBatchCoinIds(
            activeConfigs = listOf(
                WidgetInstanceConfig(appWidgetId = 1, widgetType = WidgetType.SINGLE_COIN, selectedCoinId = "solana")
            ),
            hasPortfolioWidget = false,
            hasFavoritesWidget = false,
            favoriteIds = listOf("bitcoin", "ethereum"),
            portfolioHoldingCoinIds = listOf("chainlink"),
            simBotCoinIds = emptyList()
        )
        assertEquals(listOf("solana"), batch)
    }

    @Test
    fun sortFavoriteCoins_appliesAllSortOrders() {
        val coins = mapOf(
            "bitcoin" to WidgetCoinSnapshot("bitcoin", "BTC", "Bitcoin", price = 96000.0, change24h = 2.5),
            "ethereum" to WidgetCoinSnapshot("ethereum", "ETH", "Ethereum", price = 3400.0, change24h = 5.1),
            "solana" to WidgetCoinSnapshot("solana", "SOL", "Solana", price = 198.0, change24h = -1.8)
        )
        val favIds = listOf("bitcoin", "ethereum", "solana")

        assertEquals(
            listOf("bitcoin", "ethereum", "solana"),
            WidgetDomainLogic.sortFavoriteCoins(favIds, coins, WidgetSortOrder.RECENT).map { it.id }
        )
        assertEquals(
            listOf("ethereum", "bitcoin", "solana"),
            WidgetDomainLogic.sortFavoriteCoins(favIds, coins, WidgetSortOrder.CHANGE_DESC).map { it.id }
        )
        assertEquals(
            listOf("solana", "bitcoin", "ethereum"),
            WidgetDomainLogic.sortFavoriteCoins(favIds, coins, WidgetSortOrder.CHANGE_ASC).map { it.id }
        )
        assertEquals(
            listOf("bitcoin", "ethereum", "solana"),
            WidgetDomainLogic.sortFavoriteCoins(favIds, coins, WidgetSortOrder.PRICE_DESC).map { it.id }
        )
    }

    @Test
    fun buildPortfolioSummary_computesBalanceDeltaAllocationsAndSparkline() {
        val txs = listOf(
            PortfolioTransactionRecord(
                id = 1,
                coinId = "bitcoin",
                coinSymbol = "BTC",
                coinName = "Bitcoin",
                coinImageUrl = "",
                type = PortfolioTransactionType.BUY,
                quantity = 0.5,
                unitPrice = 60000.0,
                timestamp = 1000L
            ),
            PortfolioTransactionRecord(
                id = 2,
                coinId = "ethereum",
                coinSymbol = "ETH",
                coinName = "Ethereum",
                coinImageUrl = "",
                type = PortfolioTransactionType.BUY,
                quantity = 10.0,
                unitPrice = 2000.0,
                timestamp = 2000L
            ),
            PortfolioTransactionRecord(
                id = 3,
                coinId = "ethereum",
                coinSymbol = "ETH",
                coinName = "Ethereum",
                coinImageUrl = "",
                type = PortfolioTransactionType.SELL,
                quantity = 5.0,
                unitPrice = 3000.0,
                timestamp = 3000L
            )
        )
        val quotes = mapOf(
            "bitcoin" to WidgetCoinSnapshot("bitcoin", "BTC", "Bitcoin", price = 100000.0, change24h = 0.0, sparkline7d = listOf(90000.0, 95000.0, 100000.0)),
            "ethereum" to WidgetCoinSnapshot("ethereum", "ETH", "Ethereum", price = 2000.0, change24h = 0.0, sparkline7d = listOf(1800.0, 1900.0, 2000.0))
        )

        val summary = WidgetDomainLogic.buildPortfolioSummary(txs, quotes)
        assertTrue(summary.hasTransactions)
        // 0.5 BTC * 100k = 50k, 5 ETH * 2k = 10k -> 60k total
        assertEquals(60000.0, summary.totalValue, 0.01)
        assertEquals(0.0, summary.change24hValue, 0.01)
        assertEquals(2, summary.topAllocations.size)
        assertEquals("BTC", summary.topAllocations[0].symbol)
        assertEquals(83.33, summary.topAllocations[0].sharePercent, 0.1)
        assertEquals("ETH", summary.topAllocations[1].symbol)
        assertEquals(16.67, summary.topAllocations[1].sharePercent, 0.1)
        assertEquals(3, summary.sparkline7d.size)
        assertEquals(60000.0, summary.sparkline7d.last(), 0.01)
    }

    @Test
    fun buildPortfolioSummary_emptyTransactions() {
        val summary = WidgetDomainLogic.buildPortfolioSummary(emptyList(), emptyMap())
        assertFalse(summary.hasTransactions)
        assertEquals(0.0, summary.totalValue, 0.0)
        assertTrue(summary.topAllocations.isEmpty())
    }

    @Test
    fun removeDeletedConfigs_andWorkerCancellation() {
        val configs = mapOf(
            10 to WidgetInstanceConfig(10, WidgetType.SINGLE_COIN, "bitcoin"),
            20 to WidgetInstanceConfig(20, WidgetType.FAVORITES),
            30 to WidgetInstanceConfig(30, WidgetType.SIMBOT)
        )
        val remaining = WidgetDomainLogic.removeDeletedConfigs(configs, intArrayOf(10, 30))
        assertEquals(setOf(20), remaining.keys)
        assertFalse(WidgetDomainLogic.shouldCancelPeriodicWork(remaining.size))
        assertTrue(WidgetDomainLogic.shouldCancelPeriodicWork(0))
    }

    @Test
    fun formatSignedPercent_andElapsedDuration() {
        assertEquals("+2.48%", WidgetDomainLogic.formatSignedPercent(2.48))
        assertEquals("-0.84%", WidgetDomainLogic.formatSignedPercent(-0.84))
        assertEquals("—", WidgetDomainLogic.formatSignedPercent(null))
        assertEquals("01:42", WidgetDomainLogic.formatElapsedDuration(0L, 0L).let {
            WidgetDomainLogic.formatElapsedDuration(1_000L, 1_000L + (102 * 1000L))
        })
        assertEquals("02:15", WidgetDomainLogic.formatElapsedDuration(1_000L, 1_000L + (135 * 60 * 1000L)))
    }
}
