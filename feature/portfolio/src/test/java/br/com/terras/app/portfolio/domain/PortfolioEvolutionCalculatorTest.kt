package br.com.terras.app.portfolio.domain

import br.com.terras.app.database.portfolio.PortfolioTransactionRecord
import br.com.terras.app.database.portfolio.PortfolioTransactionType
import br.com.terras.app.dsm.ui.component.TrendColor
import br.com.terras.app.portfolio.domain.model.PortfolioEvolutionPeriod
import br.com.terras.app.portfolio.domain.model.PortfolioMarketQuote
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset
import java.util.Locale

class PortfolioEvolutionCalculatorTest {

    private val calculator = PortfolioEvolutionCalculator()
    private val ptBrLocale = Locale("pt", "BR")
    private val utcZone = ZoneOffset.UTC

    @Test
    fun `existing holding before period isolates market performance even with mid-period deposit`() {
        val dayMs = 86_400_000L
        val now = 100L * dayMs
        val periodStart = now - 7L * dayMs

        val transactions = listOf(
            PortfolioTransactionRecord(
                id = 1L,
                coinId = "bitcoin",
                coinSymbol = "BTC",
                coinName = "Bitcoin",
                coinImageUrl = "",
                type = PortfolioTransactionType.BUY,
                quantity = 1.0,
                unitPrice = 100_000.0,
                timestamp = periodStart - 10L * dayMs
            ),
            PortfolioTransactionRecord(
                id = 2L,
                coinId = "bitcoin",
                coinSymbol = "BTC",
                coinName = "Bitcoin",
                coinImageUrl = "",
                type = PortfolioTransactionType.BUY,
                quantity = 1.0,
                unitPrice = 110_000.0,
                timestamp = periodStart + 3L * dayMs
            )
        )

        val series = mapOf(
            "bitcoin" to listOf(
                periodStart to 100_000.0,
                (periodStart + 3L * dayMs) to 110_000.0,
                now to 120_000.0
            )
        )
        val quotes = mapOf(
            "bitcoin" to PortfolioMarketQuote(
                id = "bitcoin",
                symbol = "BTC",
                name = "Bitcoin",
                imageUrl = "",
                currentPrice = 120_000.0,
                priceChangePercentage24h = 4.0
            )
        )

        val evolution = calculator.calculate(
            transactions = transactions,
            priceSeriesByCoin = series,
            quotes = quotes,
            period = PortfolioEvolutionPeriod.WEEK,
            nowMillis = now,
            sampleCount = 8,
            locale = ptBrLocale,
            zoneId = utcZone
        )

        assertEquals(8, evolution.points.size)
        // First point: 1 BTC at 100k, invested 100k -> netProfit 0
        assertEquals(100_000.0, evolution.points.first().portfolioValue, 1e-6)
        assertEquals(100_000.0, evolution.points.first().investedCapital, 1e-6)

        // Last point: 2 BTC at 120k = 240k, invested 210k -> netProfit 30k
        assertEquals(240_000.0, evolution.currentValue, 1e-6)
        assertEquals(210_000.0, evolution.investedCapital, 1e-6)
        // Market profit delta over period: 30k - 0 = 30k (30% on 100k starting portfolio)
        assertEquals(30_000.0, evolution.periodChangeValue, 1e-6)
        assertEquals(30.0, evolution.periodChangePercentage, 1e-6)
        assertEquals(TrendColor.UP, evolution.trend)
    }

    @Test
    fun `portfolio starting mid-period starts at zero and steps at purchase`() {
        val dayMs = 86_400_000L
        val now = 100L * dayMs
        val periodStart = now - 7L * dayMs
        val buyTime = periodStart + 4L * dayMs

        val transactions = listOf(
            PortfolioTransactionRecord(
                id = 1L,
                coinId = "ethereum",
                coinSymbol = "ETH",
                coinName = "Ethereum",
                coinImageUrl = "",
                type = PortfolioTransactionType.BUY,
                quantity = 2.0,
                unitPrice = 10_000.0,
                timestamp = buyTime
            )
        )

        val series = mapOf(
            "ethereum" to listOf(
                periodStart to 9_000.0,
                buyTime to 10_000.0,
                now to 12_500.0
            )
        )
        val quotes = mapOf(
            "ethereum" to PortfolioMarketQuote(
                id = "ethereum",
                symbol = "ETH",
                name = "Ethereum",
                imageUrl = "",
                currentPrice = 12_500.0,
                priceChangePercentage24h = 2.0
            )
        )

        val evolution = calculator.calculate(
            transactions = transactions,
            priceSeriesByCoin = series,
            quotes = quotes,
            period = PortfolioEvolutionPeriod.WEEK,
            nowMillis = now,
            sampleCount = 8,
            locale = ptBrLocale,
            zoneId = utcZone
        )

        assertEquals(0.0, evolution.points.first().portfolioValue, 1e-6)
        assertEquals(0.0, evolution.points.first().investedCapital, 1e-6)
        assertEquals(25_000.0, evolution.currentValue, 1e-6)
        assertEquals(20_000.0, evolution.investedCapital, 1e-6)
        assertEquals(5_000.0, evolution.periodChangeValue, 1e-6)
        assertEquals(25.0, evolution.periodChangePercentage, 1e-6)
        assertEquals(TrendColor.UP, evolution.trend)
    }

    @Test
    fun `partial sell reduces invested capital and equity proportionally`() {
        val dayMs = 86_400_000L
        val now = 100L * dayMs
        val periodStart = now - 7L * dayMs
        val sellTime = periodStart + 3L * dayMs

        val transactions = listOf(
            PortfolioTransactionRecord(
                id = 1L,
                coinId = "solana",
                coinSymbol = "SOL",
                coinName = "Solana",
                coinImageUrl = "",
                type = PortfolioTransactionType.BUY,
                quantity = 10.0,
                unitPrice = 1_000.0,
                timestamp = periodStart - dayMs
            ),
            PortfolioTransactionRecord(
                id = 2L,
                coinId = "solana",
                coinSymbol = "SOL",
                coinName = "Solana",
                coinImageUrl = "",
                type = PortfolioTransactionType.SELL,
                quantity = 4.0,
                unitPrice = 900.0,
                timestamp = sellTime
            )
        )

        val series = mapOf(
            "solana" to listOf(
                periodStart to 1_000.0,
                sellTime to 900.0,
                now to 800.0
            )
        )
        val quotes = mapOf(
            "solana" to PortfolioMarketQuote(
                id = "solana",
                symbol = "SOL",
                name = "Solana",
                imageUrl = "",
                currentPrice = 800.0,
                priceChangePercentage24h = -5.0
            )
        )

        val evolution = calculator.calculate(
            transactions = transactions,
            priceSeriesByCoin = series,
            quotes = quotes,
            period = PortfolioEvolutionPeriod.WEEK,
            nowMillis = now,
            sampleCount = 8,
            locale = ptBrLocale,
            zoneId = utcZone
        )

        // Remaining: 6 SOL @ 800 = 4,800; remaining cost basis = 6,000
        assertEquals(4_800.0, evolution.currentValue, 1e-6)
        assertEquals(6_000.0, evolution.investedCapital, 1e-6)
        assertEquals(-1_200.0, evolution.periodChangeValue, 1e-6)
        assertEquals(TrendColor.DOWN, evolution.trend)
        assertTrue(evolution.points.zipWithNext().all { (a, b) -> a.timestampMillis <= b.timestampMillis })
    }

    @Test
    fun `all-time period starts right before earliest transaction and reports cumulative return`() {
        val dayMs = 86_400_000L
        val now = 200L * dayMs
        val firstBuy = now - 10L * dayMs

        val transactions = listOf(
            PortfolioTransactionRecord(
                id = 1L,
                coinId = "bitcoin",
                coinSymbol = "BTC",
                coinName = "Bitcoin",
                coinImageUrl = "",
                type = PortfolioTransactionType.BUY,
                quantity = 1.0,
                unitPrice = 200_000.0,
                timestamp = firstBuy
            )
        )
        val series = mapOf(
            "bitcoin" to listOf(
                firstBuy to 200_000.0,
                now to 250_000.0
            )
        )
        val quotes = mapOf(
            "bitcoin" to PortfolioMarketQuote(
                id = "bitcoin",
                symbol = "BTC",
                name = "Bitcoin",
                imageUrl = "",
                currentPrice = 250_000.0,
                priceChangePercentage24h = 1.5
            )
        )

        val evolution = calculator.calculate(
            transactions = transactions,
            priceSeriesByCoin = series,
            quotes = quotes,
            period = PortfolioEvolutionPeriod.ALL,
            nowMillis = now,
            sampleCount = 11,
            locale = ptBrLocale,
            zoneId = utcZone
        )

        assertEquals(PortfolioEvolutionPeriod.ALL, evolution.period)
        assertTrue(evolution.points.first().timestampMillis < firstBuy)
        assertEquals(0.0, evolution.points.first().portfolioValue, 1e-6)
        assertEquals(250_000.0, evolution.currentValue, 1e-6)
        assertEquals(50_000.0, evolution.periodChangeValue, 1e-6)
        assertEquals(25.0, evolution.periodChangePercentage, 1e-6)
    }
}
