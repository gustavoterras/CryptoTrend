package br.com.terras.app.simbot.binance

import br.com.terras.app.common.settings.AppTradingQuote
import br.com.terras.app.market.model.MarketCoinTarget
import br.com.terras.app.simbot.binance.execution.BinanceAssetBalanceUi
import br.com.terras.app.simbot.binance.execution.BinanceAssetFilter
import br.com.terras.app.simbot.binance.execution.BinanceLiveAccountSnapshot
import br.com.terras.app.simbot.binance.network.BinanceOrderResponse
import br.com.terras.app.simbot.binance.vault.BinanceKeyVerificationResult
import br.com.terras.app.simbot.binance.vault.BinanceQuoteAsset
import br.com.terras.app.simbot.binance.vault.toBinanceQuoteAsset
import br.com.terras.app.simbot.domain.SimBotRiskProfile
import br.com.terras.app.simbot.domain.SimTradeCloseReason
import br.com.terras.app.simbot.domain.SimTradeDirection
import br.com.terras.app.simbot.domain.SimTradeStatus
import br.com.terras.app.simbot.domain.SimulatedTrade
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BinanceAssetFilterTest {

    private fun sampleTrade(symbol: String, status: SimTradeStatus = SimTradeStatus.OPEN): SimulatedTrade =
        SimulatedTrade(
            id = 1L,
            coinId = symbol.lowercase(),
            coinSymbol = symbol.uppercase(),
            coinName = symbol,
            coinImageUrl = "",
            profile = SimBotRiskProfile.MODERATE,
            direction = SimTradeDirection.LONG,
            status = status,
            setupStyle = "CONSERVATIVE_PULLBACK",
            setupAnchor = "VWAP",
            horizon = "SHORT_TERM",
            entryLow = 99.0,
            entryHigh = 101.0,
            entryTriggerPrice = 100.0,
            avgEntryPrice = 100.0,
            initialStopLossPrice = 95.0,
            currentStopLossPrice = 95.0,
            target1Price = 110.0,
            target2Price = 120.0,
            plannedRiskReward = 2.0,
            riskAllocatedUsd = 50.0,
            initialQuantity = 1.0,
            remainingQuantity = if (status == SimTradeStatus.CLOSED) 0.0 else 1.0,
            reservedMarginUsd = if (status == SimTradeStatus.CLOSED) 0.0 else 100.0,
            totalFeesUsd = 0.2,
            realizedPnlUsd = if (status == SimTradeStatus.CLOSED) 10.0 else 0.0,
            closePrice = if (status == SimTradeStatus.CLOSED) 110.0 else null,
            closeReason = if (status == SimTradeStatus.CLOSED) SimTradeCloseReason.TP2 else SimTradeCloseReason.NONE,
            tp1Hit = status == SimTradeStatus.CLOSED,
            tp1FillPrice = if (status == SimTradeStatus.CLOSED) 110.0 else null,
            tp1FilledAtMillis = if (status == SimTradeStatus.CLOSED) 2_000L else null,
            createdAtMillis = 1_000L,
            enteredAtMillis = 1_500L,
            closedAtMillis = if (status == SimTradeStatus.CLOSED) 3_000L else null,
            expiresAtMillis = 99_999_999L,
            lastObservedPrice = 101.0,
            mfePct = 2.0,
            maePct = -0.5,
            hadAppPause = false,
            entryScore = 40,
            entryVerdict = "BUY",
            entryAgreementPct = 75,
            entryMarketRegime = "TRENDING_UP",
            entryAtrPct = 1.2,
            entryVwapDistancePct = 0.1,
            entrySmartAlerts = emptyList(),
            entryPillars = emptyList(),
            tp1Fraction = 0.5
        )

    @Test
    fun `filter returns only selected tracked coins and executed trade symbols excluding USDT and dust`() {
        val tracked = listOf(
            MarketCoinTarget(coinId = "bitcoin", symbol = "BTC", name = "Bitcoin", imageUrl = ""),
            MarketCoinTarget(coinId = "tether", symbol = "USDT", name = "Tether", imageUrl = "")
        )
        val trades = listOf(sampleTrade("SOL", SimTradeStatus.CLOSED))
        val balances = listOf(
            BinanceAssetBalanceUi("USDT", free = 500.0, locked = 0.0),
            BinanceAssetBalanceUi("BTC", free = 0.01, locked = 0.0),
            BinanceAssetBalanceUi("SOL", free = 1.2, locked = 0.0),
            BinanceAssetBalanceUi("DOGE", free = 999.0, locked = 0.0),
            BinanceAssetBalanceUi("BNB", free = 0.05, locked = 0.0)
        )

        val symbols = BinanceAssetFilter.filterRelevantSymbols(tracked, trades)
        assertEquals(setOf("BTC", "SOL"), symbols)

        val filtered = BinanceAssetFilter.filterBalances(balances, tracked, trades)
        assertEquals(listOf("BTC", "SOL"), filtered.map { it.asset })
    }

    @Test
    fun `filter orders hides unrelated exchange orders`() {
        val orders = listOf(
            BinanceOrderResponse(symbol = "BTCUSDT", orderId = 1L, clientOrderId = "a", status = "NEW", type = "LIMIT", side = "BUY", price = "60000", origQty = "0.01"),
            BinanceOrderResponse(symbol = "DOGEUSDT", orderId = 2L, clientOrderId = "b", status = "NEW", type = "LIMIT", side = "BUY", price = "0.1", origQty = "100")
        )
        val filtered = BinanceAssetFilter.filterOrdersBySymbols(orders, setOf("BTC"))
        assertEquals(1, filtered.size)
        assertEquals("BTCUSDT", filtered.first().symbol)
    }

    @Test
    fun `empty selection and no trades yields empty filtered lists`() {
        val balances = listOf(BinanceAssetBalanceUi("DOGE", free = 10.0, locked = 0.0))
        assertTrue(BinanceAssetFilter.filterRelevantSymbols(emptyList(), emptyList()).isEmpty())
        assertTrue(BinanceAssetFilter.filterBalances(balances, emptyList(), emptyList()).isEmpty())
    }

    @Test
    fun `filter supports USDC pairs and excludes USDC cash reserve`() {
        val tracked = listOf(
            MarketCoinTarget(coinId = "ethereum", symbol = "ETH", name = "Ethereum", imageUrl = ""),
            MarketCoinTarget(coinId = "usd-coin", symbol = "USDC", name = "USD Coin", imageUrl = "")
        )
        assertEquals(setOf("ETH"), BinanceAssetFilter.filterRelevantSymbols(tracked, emptyList()))

        val orders = listOf(
            BinanceOrderResponse(symbol = "ETHUSDC", orderId = 10L, clientOrderId = "c", status = "NEW", type = "LIMIT", side = "BUY", price = "3000", origQty = "0.1"),
            BinanceOrderResponse(symbol = "DOGEUSDC", orderId = 11L, clientOrderId = "d", status = "NEW", type = "LIMIT", side = "BUY", price = "0.2", origQty = "100")
        )
        val filtered = BinanceAssetFilter.filterOrdersBySymbols(orders, setOf("ETH"))
        assertEquals(1, filtered.size)
        assertEquals("ETHUSDC", filtered.first().symbol)
    }

    @Test
    fun `verification suggests USDC when only USDC balance exists and snapshot resolves active quote`() {
        val onlyUsdc = BinanceKeyVerificationResult(freeUsdtBalance = 0.0, freeUsdcBalance = 42.5)
        assertEquals(BinanceQuoteAsset.USDC, onlyUsdc.suggestedQuoteAsset())
        assertEquals(42.5, onlyUsdc.freeBalanceFor(BinanceQuoteAsset.USDC), 1e-6)

        val both = BinanceKeyVerificationResult(freeUsdtBalance = 17.0, freeUsdcBalance = 42.5)
        assertEquals(BinanceQuoteAsset.USDT, both.suggestedQuoteAsset())

        val usdcSnapshot = BinanceLiveAccountSnapshot(
            quoteAsset = BinanceQuoteAsset.USDC.symbol,
            freeUsdt = 10.0,
            lockedUsdt = 2.0,
            freeUsdc = 75.0,
            lockedUsdc = 5.0
        )
        assertEquals(75.0, usdcSnapshot.activeFreeQuote, 1e-6)
        assertEquals(5.0, usdcSnapshot.activeLockedQuote, 1e-6)
    }

    @Test
    fun `global AppTradingQuote maps losslessly to and from BinanceQuoteAsset`() {
        assertEquals(BinanceQuoteAsset.USDT, AppTradingQuote.USDT.toBinanceQuoteAsset())
        assertEquals(BinanceQuoteAsset.USDC, AppTradingQuote.USDC.toBinanceQuoteAsset())
        assertEquals(AppTradingQuote.USDT, BinanceQuoteAsset.USDT.toAppTradingQuote())
        assertEquals(AppTradingQuote.USDC, BinanceQuoteAsset.USDC.toAppTradingQuote())
    }
}
