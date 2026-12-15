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
        assertEquals(1, evolution.topGainers.size)
        assertEquals("BTC", evolution.topGainers.first().symbol)
        assertEquals(50_000.0, evolution.topGainers.first().periodPnLValue, 1e-6)
        assertTrue(evolution.topLosers.isEmpty())
    }

    @Test
    fun `top gainers and top losers consider all portfolio cryptos for selected date filter`() {
        val dayMs = 86_400_000L
        val now = 200L * dayMs
        val sevenDaysAgo = now - 7L * dayMs
        val thirtyDaysAgo = now - 30L * dayMs

        val transactions = listOf(
            // BTC: bought 1 @ 100k before 30D; 30D ago=90k, 7D ago=110k, now=125k
            // 7D PnL = +15k; 30D PnL = +35k
            PortfolioTransactionRecord(
                id = 1L,
                coinId = "bitcoin",
                coinSymbol = "BTC",
                coinName = "Bitcoin",
                coinImageUrl = "",
                type = PortfolioTransactionType.BUY,
                quantity = 1.0,
                unitPrice = 100_000.0,
                timestamp = thirtyDaysAgo - 5L * dayMs
            ),
            // ETH: bought 2 @ 10k before 30D; 30D ago=8k, 7D ago=14k, now=11k
            // 7D PnL = 2 * (11k - 14k) = -6k (loser in 7D); 30D PnL = 2 * (11k - 8k) = +6k (gainer in 30D)
            PortfolioTransactionRecord(
                id = 2L,
                coinId = "ethereum",
                coinSymbol = "ETH",
                coinName = "Ethereum",
                coinImageUrl = "",
                type = PortfolioTransactionType.BUY,
                quantity = 2.0,
                unitPrice = 10_000.0,
                timestamp = thirtyDaysAgo - 5L * dayMs
            ),
            // SOL: bought 10 @ 1k before 30D; 30D ago=1.2k, 7D ago=1.5k, now=1.2k
            // 7D PnL = -3k (loser in 7D); 30D PnL = 0 (flat in 30D)
            PortfolioTransactionRecord(
                id = 3L,
                coinId = "solana",
                coinSymbol = "SOL",
                coinName = "Solana",
                coinImageUrl = "",
                type = PortfolioTransactionType.BUY,
                quantity = 10.0,
                unitPrice = 1_000.0,
                timestamp = thirtyDaysAgo - 5L * dayMs
            ),
            // ADA: bought 1000 @ 5 and sold all @ 7 twenty days ago (outside 7D, inside 30D) -> +2k realized
            PortfolioTransactionRecord(
                id = 4L,
                coinId = "cardano",
                coinSymbol = "ADA",
                coinName = "Cardano",
                coinImageUrl = "",
                type = PortfolioTransactionType.BUY,
                quantity = 1_000.0,
                unitPrice = 5.0,
                timestamp = thirtyDaysAgo + 2L * dayMs
            ),
            PortfolioTransactionRecord(
                id = 5L,
                coinId = "cardano",
                coinSymbol = "ADA",
                coinName = "Cardano",
                coinImageUrl = "",
                type = PortfolioTransactionType.SELL,
                quantity = 1_000.0,
                unitPrice = 7.0,
                timestamp = thirtyDaysAgo + 10L * dayMs
            )
        )

        val series = mapOf(
            "bitcoin" to listOf(
                thirtyDaysAgo to 90_000.0,
                sevenDaysAgo to 110_000.0,
                now to 125_000.0
            ),
            "ethereum" to listOf(
                thirtyDaysAgo to 8_000.0,
                sevenDaysAgo to 14_000.0,
                now to 11_000.0
            ),
            "solana" to listOf(
                thirtyDaysAgo to 1_200.0,
                sevenDaysAgo to 1_500.0,
                now to 1_200.0
            )
        )
        val quotes = mapOf(
            "bitcoin" to PortfolioMarketQuote("bitcoin", "BTC", "Bitcoin", "", 125_000.0, 2.0),
            "ethereum" to PortfolioMarketQuote("ethereum", "ETH", "Ethereum", "", 11_000.0, -3.0),
            "solana" to PortfolioMarketQuote("solana", "SOL", "Solana", "", 1_200.0, -1.0)
        )

        val weekEvolution = calculator.calculate(
            transactions = transactions,
            priceSeriesByCoin = series,
            quotes = quotes,
            period = PortfolioEvolutionPeriod.WEEK,
            nowMillis = now,
            sampleCount = 8,
            locale = ptBrLocale,
            zoneId = utcZone
        )

        // 7D: BTC (+15k) is sole gainer; ETH (-6k) then SOL (-3k) are losers; ADA closed prior to 7D
        assertEquals(listOf("BTC"), weekEvolution.topGainers.map { it.symbol })
        assertEquals(15_000.0, weekEvolution.topGainers.first().periodPnLValue, 1e-6)
        assertEquals(TrendColor.UP, weekEvolution.topGainers.first().trend)

        assertEquals(listOf("ETH", "SOL"), weekEvolution.topLosers.map { it.symbol })
        assertEquals(-6_000.0, weekEvolution.topLosers[0].periodPnLValue, 1e-6)
        assertEquals(-3_000.0, weekEvolution.topLosers[1].periodPnLValue, 1e-6)
        assertEquals(TrendColor.DOWN, weekEvolution.topLosers[0].trend)

        val monthEvolution = calculator.calculate(
            transactions = transactions,
            priceSeriesByCoin = series,
            quotes = quotes,
            period = PortfolioEvolutionPeriod.MONTH,
            nowMillis = now,
            sampleCount = 31,
            locale = ptBrLocale,
            zoneId = utcZone
        )

        // 30D: BTC (+35k), ETH (+6k), ADA (+2k realized); SOL is flat (0) so omitted
        assertEquals(listOf("BTC", "ETH", "ADA"), monthEvolution.topGainers.map { it.symbol })
        assertEquals(35_000.0, monthEvolution.topGainers[0].periodPnLValue, 1e-6)
        assertEquals(6_000.0, monthEvolution.topGainers[1].periodPnLValue, 1e-6)
        assertEquals(2_000.0, monthEvolution.topGainers[2].periodPnLValue, 1e-6)
        assertTrue(monthEvolution.topLosers.isEmpty())
    }

    @Test
    fun `top movers include realized loss from partial sell inside period`() {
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
            "solana" to PortfolioMarketQuote("solana", "SOL", "Solana", "", 800.0, -5.0)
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

        // Realized loss: 4 * (900 - 1000) = -400; Unrealized loss: 6 * (800 - 1000) = -1,200; Total = -1,600 (-16%)
        assertTrue(evolution.topGainers.isEmpty())
        assertEquals(1, evolution.topLosers.size)
        assertEquals(-1_600.0, evolution.topLosers.first().periodPnLValue, 1e-6)
        assertEquals(-16.0, evolution.topLosers.first().periodReturnPercentage, 1e-6)
    }

    @Test
    fun `converts stored USD transactions into BRL during evolution calculation`() {
        val dayMs = 86_400_000L
        val now = 100L * dayMs
        val buyTime = now - 5L * dayMs

        val transactions = listOf(
            PortfolioTransactionRecord(
                id = 1L,
                coinId = "bitcoin",
                coinSymbol = "BTC",
                coinName = "Bitcoin",
                coinImageUrl = "",
                type = PortfolioTransactionType.BUY,
                quantity = 1.0,
                unitPrice = 40_000.0,
                timestamp = buyTime,
                vsCurrency = "usd"
            )
        )
        val brlSeries = mapOf(
            "bitcoin" to listOf(
                buyTime to 200_000.0,
                now to 240_000.0
            )
        )
        val brlQuotes = mapOf(
            "bitcoin" to PortfolioMarketQuote("bitcoin", "BTC", "Bitcoin", "", 240_000.0, 2.0)
        )

        val evolution = calculator.calculate(
            transactions = transactions,
            priceSeriesByCoin = brlSeries,
            quotes = brlQuotes,
            period = PortfolioEvolutionPeriod.WEEK,
            nowMillis = now,
            sampleCount = 8,
            locale = ptBrLocale,
            zoneId = utcZone,
            targetVsCurrency = "brl",
            usdToBrlRate = 5.0
        )

        // 40,000 USD * 5.0 = 200,000 BRL cost; 240,000 BRL current -> +40,000 BRL (+20%)
        assertEquals(200_000.0, evolution.investedCapital, 1e-6)
        assertEquals(240_000.0, evolution.currentValue, 1e-6)
        assertEquals(40_000.0, evolution.periodChangeValue, 1e-6)
        assertEquals(20.0, evolution.periodChangePercentage, 1e-6)
        assertTrue(evolution.currentValueFormatted.contains("R$"))
    }
}
