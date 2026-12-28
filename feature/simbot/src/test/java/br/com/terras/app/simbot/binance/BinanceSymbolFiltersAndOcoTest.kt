package br.com.terras.app.simbot.binance

import br.com.terras.app.simbot.binance.execution.BinancePermissionGate
import br.com.terras.app.simbot.binance.execution.BinanceSpotMath
import br.com.terras.app.simbot.binance.execution.BinanceSymbolFilterParser
import br.com.terras.app.simbot.binance.network.BinanceApiRestrictionsResponse
import br.com.terras.app.simbot.binance.network.BinanceFillDto
import br.com.terras.app.simbot.binance.network.BinanceSymbolFilterDto
import br.com.terras.app.simbot.binance.network.BinanceSymbolInfoDto
import br.com.terras.app.simbot.domain.ExchangeSymbolFilters
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BinanceSymbolFiltersAndOcoTest {

    private val btcFilters = ExchangeSymbolFilters(
        symbol = "BTC",
        tickSize = 0.01,
        stepSize = 0.00001,
        minQty = 0.00001,
        minNotionalUsd = 10.0
    )

    @Test
    fun `exchangeInfo parser extracts tick step minQty notional and price bands`() {
        val dto = BinanceSymbolInfoDto(
            symbol = "BTCUSDT",
            status = "TRADING",
            baseAsset = "BTC",
            quoteAsset = "USDT",
            filters = listOf(
                BinanceSymbolFilterDto(filterType = "PRICE_FILTER", tickSize = "0.01000000"),
                BinanceSymbolFilterDto(filterType = "LOT_SIZE", minQty = "0.00001000", stepSize = "0.00001000"),
                BinanceSymbolFilterDto(filterType = "NOTIONAL", minNotional = "5.00000000"),
                BinanceSymbolFilterDto(
                    filterType = "PERCENT_PRICE_BY_SIDE",
                    bidMultiplierUp = "1.2",
                    bidMultiplierDown = "0.8",
                    askMultiplierUp = "5.0",
                    askMultiplierDown = "0.2"
                )
            )
        )
        val rule = BinanceSymbolFilterParser.parse(dto)
        assertNotNull(rule)
        assertEquals("BTCUSDT", rule!!.pairSymbol)
        assertEquals(0.01, rule.filters.tickSize, 1e-9)
        assertEquals(0.00001, rule.filters.stepSize, 1e-9)
        assertEquals(5.0, rule.filters.minNotionalUsd, 1e-9)
        assertEquals(1.2, rule.priceBand.bidMultiplierUp, 1e-9)
        assertTrue(rule.isTrading)
    }

    @Test
    fun `dual oco splits valid position into two tranches and collapses small position to one`() {
        val dual = BinanceSpotMath.planDualOco(
            remainingQty = 0.01000,
            stopLossPrice = 58_000.0,
            tp1Price = 62_000.0,
            desiredTp1Qty = 0.00600,
            tp2Price = 65_000.0,
            desiredTp2Qty = 0.00400,
            filters = btcFilters
        )
        assertNotNull(dual)
        assertFalse(dual!!.isSingleCollapsedOco)
        assertEquals(0.006, dual.tp1Qty, 1e-8)
        assertEquals(0.004, dual.tp2Qty, 1e-8)
        assertEquals(57_710.0, dual.stopLimitPrice, 0.01)

        // Tiny ~$15 position where 40% TP2 leg ($6) falls below $10 minNotional collapses to 1 OCO
        val collapsed = BinanceSpotMath.planDualOco(
            remainingQty = 0.00025,
            stopLossPrice = 58_000.0,
            tp1Price = 62_000.0,
            desiredTp1Qty = 0.00015,
            tp2Price = 65_000.0,
            desiredTp2Qty = 0.00010,
            filters = btcFilters
        )
        assertNotNull(collapsed)
        assertTrue(collapsed!!.isSingleCollapsedOco)
        assertEquals(0.00025, collapsed.tp1Qty, 1e-8)
        assertEquals(0.0, collapsed.tp2Qty, 1e-8)
    }

    @Test
    fun `base asset fee is deducted from bought quantity and rounded down to stepSize`() {
        val net = BinanceSpotMath.computeNetBaseQuantityAfterFee(
            executedQty = 0.01000,
            baseAsset = "BTC",
            commissionAmount = 0.00001,
            commissionAsset = "BTC",
            filters = btcFilters
        )
        assertEquals(0.00999, net, 1e-8)

        val untouchedWhenUsdtFee = BinanceSpotMath.computeNetBaseQuantityAfterFee(
            executedQty = 0.01000,
            baseAsset = "BTC",
            commissionAmount = 0.60,
            commissionAsset = "USDT",
            filters = btcFilters
        )
        assertEquals(0.01000, untouchedWhenUsdtFee, 1e-8)
    }

    @Test
    fun `computeTotalFeeUsd converts stablecoin base asset and BNB fees with memoized price lookup`() = runBlocking {
        var bnbLookups = 0
        val fills = listOf(
            BinanceFillDto(price = "2.18", qty = "5.0", commission = "0.01", commissionAsset = "USDT"),
            BinanceFillDto(price = "2.18", qty = "5.0", commission = "0.005", commissionAsset = "FDUSD"),
            BinanceFillDto(price = "2.20", qty = "5.0", commission = "0.01", commissionAsset = "NEAR"),
            BinanceFillDto(price = "2.18", qty = "5.0", commission = "0.00002", commissionAsset = "BNB"),
            BinanceFillDto(price = "2.19", qty = "5.0", commission = "0.00003", commissionAsset = "bnb"),
            BinanceFillDto(price = "2.19", qty = "5.0", commission = "0.01", commissionAsset = "UNKNOWN")
        )
        val total = BinanceSpotMath.computeTotalFeeUsd(
            fills = fills,
            baseAsset = "NEAR",
            avgFillPrice = 2.185,
            assetUsdPriceProvider = { asset ->
                when (asset) {
                    "BNB" -> {
                        bnbLookups++
                        600.0
                    }
                    else -> null
                }
            }
        )
        // 0.01 (USDT) + 0.005 (FDUSD) + 0.01*2.20 (NEAR) + 0.00005*600 (BNB) + 0.0 (UNKNOWN)
        assertEquals(0.01 + 0.005 + 0.022 + 0.03, total, 1e-9)
        assertEquals(1, bnbLookups)
    }

    @Test
    fun `permission gate rejects withdrawals transfer margin and disabled spot while approving spot-only`() {
        val withdrawAllowed = BinancePermissionGate.evaluate(
            BinanceApiRestrictionsResponse(enableReading = true, enableSpotAndMarginTrading = true, enableWithdrawals = true),
            clockOffsetMs = 10L,
            freeUsdtBalance = 500.0
        )
        assertFalse(withdrawAllowed.isApprovedForLiveSpot)
        assertEquals("WITHDRAWALS_ENABLED", withdrawAllowed.rejectionReason)

        val transferAllowed = BinancePermissionGate.evaluate(
            BinanceApiRestrictionsResponse(enableReading = true, enableSpotAndMarginTrading = true, enableInternalTransfer = true),
            clockOffsetMs = 10L,
            freeUsdtBalance = 500.0
        )
        assertFalse(transferAllowed.isApprovedForLiveSpot)
        assertEquals("INTERNAL_TRANSFER_ENABLED", transferAllowed.rejectionReason)

        val marginAllowed = BinancePermissionGate.evaluate(
            BinanceApiRestrictionsResponse(enableReading = true, enableSpotAndMarginTrading = true, enableMargin = true),
            clockOffsetMs = 10L,
            freeUsdtBalance = 500.0
        )
        assertFalse(marginAllowed.isApprovedForLiveSpot)
        assertEquals("MARGIN_ENABLED", marginAllowed.rejectionReason)

        val spotDisabled = BinancePermissionGate.evaluate(
            BinanceApiRestrictionsResponse(enableReading = true, enableSpotAndMarginTrading = false),
            clockOffsetMs = 10L,
            freeUsdtBalance = 500.0
        )
        assertFalse(spotDisabled.isApprovedForLiveSpot)
        assertEquals("SPOT_TRADING_DISABLED", spotDisabled.rejectionReason)

        val safeSpotKey = BinancePermissionGate.evaluate(
            BinanceApiRestrictionsResponse(
                enableReading = true,
                enableSpotAndMarginTrading = true,
                enableWithdrawals = false,
                enableInternalTransfer = false,
                permitsUniversalTransfer = false,
                enableMargin = false
            ),
            clockOffsetMs = -25L,
            freeUsdtBalance = 1_250.50
        )
        assertTrue(safeSpotKey.isApprovedForLiveSpot)
        assertNull(safeSpotKey.rejectionReason)
        assertEquals(1_250.50, safeSpotKey.freeUsdtBalance, 1e-6)
    }
}
