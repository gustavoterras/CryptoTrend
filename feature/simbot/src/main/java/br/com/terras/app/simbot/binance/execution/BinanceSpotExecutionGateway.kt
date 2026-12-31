package br.com.terras.app.simbot.binance.execution

import br.com.terras.app.simbot.binance.network.BinanceApiError
import br.com.terras.app.simbot.binance.network.BinanceFillDto
import br.com.terras.app.simbot.binance.network.BinanceOcoResponse
import br.com.terras.app.simbot.binance.network.BinanceOrderResponse
import br.com.terras.app.simbot.binance.network.BinanceSpotApiClient
import br.com.terras.app.simbot.binance.vault.BinanceCredentials
import br.com.terras.app.simbot.binance.vault.BinanceVaultStore
import br.com.terras.app.simbot.domain.ExchangeAccountSnapshot
import br.com.terras.app.simbot.domain.ExchangeExecutionConfig
import br.com.terras.app.simbot.domain.ExchangeExecutionGateway
import br.com.terras.app.simbot.domain.ExchangeExecutionMath
import br.com.terras.app.simbot.domain.ExchangeLiquidityRole
import br.com.terras.app.simbot.domain.ExchangeMarketMode
import br.com.terras.app.simbot.domain.ExchangeOrderAck
import br.com.terras.app.simbot.domain.ExchangeOrderRequest
import br.com.terras.app.simbot.domain.ExchangeOrderSide
import br.com.terras.app.simbot.domain.ExchangeOrderStatus
import br.com.terras.app.simbot.domain.ExchangeOrderType
import br.com.terras.app.simbot.domain.ExchangeSymbolCatalog
import br.com.terras.app.simbot.domain.ExchangeSymbolFilters
import br.com.terras.app.simbot.domain.SimTradeDirection
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton

data class DualOcoTranchePlan(
    val tp1Qty: Double,
    val tp1Price: Double?,
    val tp2Qty: Double,
    val tp2Price: Double,
    val stopPrice: Double,
    val stopLimitPrice: Double,
    val isSingleCollapsedOco: Boolean
)

enum class BinanceOcoListState {
    EXECUTING,
    ALL_DONE,
    UNKNOWN
}

data class BinanceOcoListStatus(
    val orderListId: Long,
    val state: BinanceOcoListState,
    val filledOrderAck: ExchangeOrderAck? = null
)

/**
 * Pure Binance Spot math helpers (clientOrderId length cap, base-asset fee net qty, dual-OCO split).
 */
object BinanceSpotMath {
    const val MAX_CLIENT_ORDER_ID_LENGTH = 36

    fun buildClientOrderId(
        coinSymbol: String,
        action: String,
        timestampMillis: Long,
        sequence: Long
    ): String {
        val sym = coinSymbol.trim().uppercase(Locale.US).replace(Regex("[^A-Z0-9]"), "").take(8)
        val act = action.trim().uppercase(Locale.US).replace(Regex("[^A-Z0-9]"), "").take(4)
        val tsBase36 = timestampMillis.coerceAtLeast(0L).toString(36).uppercase(Locale.US).takeLast(9)
        val seqBase36 = sequence.coerceAtLeast(0L).toString(36).uppercase(Locale.US).takeLast(4)
        val raw = "CTL_${sym}_${act}_${tsBase36}_${seqBase36}"
        return raw.take(MAX_CLIENT_ORDER_ID_LENGTH)
    }

    /**
     * Deducts fees charged directly in the base asset (e.g. BTC fee on a BTCUSDT BUY) so
     * subsequent OCO sell orders never fail with `-2010 insufficient balance`.
     */
    fun computeNetBaseQuantityAfterFee(
        executedQty: Double,
        baseAsset: String,
        commissionAmount: Double,
        commissionAsset: String?,
        filters: ExchangeSymbolFilters
    ): Double {
        val feeInBase = if (commissionAsset != null && commissionAsset.equals(baseAsset, ignoreCase = true)) {
            commissionAmount.coerceAtLeast(0.0)
        } else {
            0.0
        }
        val rawNet = (executedQty - feeInBase).coerceAtLeast(0.0)
        return filters.roundQtyDown(rawNet)
    }

    /**
     * Converts Binance execution fills into total USD fee value:
     * - USD-pegged stablecoins (`USDT`, `USDC`, `FDUSD`) count at face value.
     * - Base-asset commissions use the fill price (falling back to [avgFillPrice]).
     * - Third-party fee assets (e.g. `BNB`) resolve through [assetUsdPriceProvider].
     */
    suspend fun computeTotalFeeUsd(
        fills: List<BinanceFillDto>,
        baseAsset: String,
        avgFillPrice: Double,
        assetUsdPriceProvider: suspend (String) -> Double?
    ): Double {
        if (fills.isEmpty()) return 0.0
        var total = 0.0
        val resolvedPrices = HashMap<String, Double?>()
        for (fill in fills) {
            val amt = fill.commission.toDoubleOrNull() ?: 0.0
            if (amt <= 0.0) continue
            val asset = fill.commissionAsset.trim().uppercase(Locale.US)
            total += when {
                asset.isEmpty() -> 0.0
                asset == "USDT" || asset == "USDC" || asset == "FDUSD" -> amt
                asset.equals(baseAsset, ignoreCase = true) -> {
                    val fillPx = fill.price.toDoubleOrNull()?.takeIf { it > 0.0 } ?: avgFillPrice
                    amt * fillPx.coerceAtLeast(0.0)
                }
                else -> {
                    val usdPx = if (resolvedPrices.containsKey(asset)) {
                        resolvedPrices[asset]
                    } else {
                        assetUsdPriceProvider(asset).also { resolvedPrices[asset] = it }
                    }
                    if (usdPx != null && usdPx > 0.0) amt * usdPx else 0.0
                }
            }
        }
        return total
    }

    fun formatDecimal(value: Double, stepOrTick: Double): String {
        if (!value.isFinite() || value <= 0.0) return "0"
        val scale = if (stepOrTick > 0.0 && stepOrTick.isFinite()) {
            BigDecimal.valueOf(stepOrTick).stripTrailingZeros().scale().coerceAtLeast(0)
        } else {
            8
        }
        return BigDecimal.valueOf(value)
            .setScale(scale, RoundingMode.DOWN)
            .stripTrailingZeros()
            .toPlainString()
    }

    /**
     * Splits a LONG Spot position across 1 or 2 Binance OCO orders (LIMIT_MAKER TP + STOP_LOSS_LIMIT SL).
     * Collapses to a single 100% OCO on TP1 (or TP2 when TP1 is omitted) whenever either tranche
     * would violate Binance `minQty` or `NOTIONAL` filters.
     */
    fun planDualOco(
        remainingQty: Double,
        stopLossPrice: Double,
        tp1Price: Double?,
        desiredTp1Qty: Double,
        tp2Price: Double,
        desiredTp2Qty: Double,
        filters: ExchangeSymbolFilters,
        stopLimitRatio: Double = 0.995
    ): DualOcoTranchePlan? {
        val safeTotal = filters.roundQtyDown(remainingQty)
        val safeStop = filters.roundPrice(stopLossPrice, RoundingMode.FLOOR)
        val safeStopLimit = ExchangeExecutionMath.computeStopLimitPrice(
            stopPrice = safeStop,
            direction = SimTradeDirection.LONG,
            limitRatio = stopLimitRatio,
            filters = filters
        )
        val safeTp2Price = filters.roundPrice(tp2Price, RoundingMode.CEILING)
        if (safeTotal <= 0.0 || safeStop <= 0.0 || safeTp2Price <= 0.0) return null

        val hasTp1 = tp1Price != null && tp1Price.isFinite() && tp1Price > 0.0 && desiredTp1Qty > 0.0
        if (!hasTp1) {
            return if (filters.isOrderQuantityValid(safeTotal, safeTp2Price) && filters.isOrderQuantityValid(safeTotal, safeStopLimit)) {
                DualOcoTranchePlan(
                    tp1Qty = 0.0,
                    tp1Price = null,
                    tp2Qty = safeTotal,
                    tp2Price = safeTp2Price,
                    stopPrice = safeStop,
                    stopLimitPrice = safeStopLimit,
                    isSingleCollapsedOco = true
                )
            } else {
                null
            }
        }

        val safeTp1Price = filters.roundPrice(tp1Price!!, RoundingMode.CEILING)
        val tp1Rounded = filters.roundQtyDown(desiredTp1Qty).coerceAtMost(safeTotal)
        val tp2Rounded = filters.roundQtyDown(
            if (desiredTp2Qty > 0.0) desiredTp2Qty.coerceAtMost(safeTotal - tp1Rounded) else (safeTotal - tp1Rounded)
        )

        val tp1Valid = filters.isOrderQuantityValid(tp1Rounded, safeTp1Price) &&
            filters.isOrderQuantityValid(tp1Rounded, safeStopLimit)
        val tp2Valid = filters.isOrderQuantityValid(tp2Rounded, safeTp2Price) &&
            filters.isOrderQuantityValid(tp2Rounded, safeStopLimit)

        return if (tp1Valid && tp2Valid) {
            DualOcoTranchePlan(
                tp1Qty = tp1Rounded,
                tp1Price = safeTp1Price,
                tp2Qty = tp2Rounded,
                tp2Price = safeTp2Price,
                stopPrice = safeStop,
                stopLimitPrice = safeStopLimit,
                isSingleCollapsedOco = false
            )
        } else if (filters.isOrderQuantityValid(safeTotal, safeTp1Price) && filters.isOrderQuantityValid(safeTotal, safeStopLimit)) {
            DualOcoTranchePlan(
                tp1Qty = safeTotal,
                tp1Price = safeTp1Price,
                tp2Qty = 0.0,
                tp2Price = safeTp2Price,
                stopPrice = safeStop,
                stopLimitPrice = safeStopLimit,
                isSingleCollapsedOco = true
            )
        } else {
            null
        }
    }
}

/**
 * Real Binance Spot (LONG-only) execution gateway.
 * - Uses strict `CTL_...` clientOrderIds (`<= 36` chars).
 * - Reconciles ambiguous network timeouts via `GET /api/v3/order?origClientOrderId=...`.
 * - Protects open Spot positions server-side via Dual-OCO (`LIMIT_MAKER` + `STOP_LOSS_LIMIT`).
 * - Falls back to emergency `MARKET SELL` when protective OCO placement fails after an entry fill.
 */
@Singleton
class BinanceSpotExecutionGateway @Inject constructor(
    private val apiClient: BinanceSpotApiClient,
    private val vaultStore: BinanceVaultStore,
    private val filtersCache: BinanceSymbolFiltersCache
) : ExchangeExecutionGateway {

    override val gatewayId: String = "binance_spot_live_v1"
    override val executionConfig: ExchangeExecutionConfig = ExchangeExecutionConfig(
        marketMode = ExchangeMarketMode.SPOT_ONLY,
        makerFeeRate = 0.001,
        takerFeeRate = 0.001,
        halfSpreadBps = 2.0,
        marketSlippageBps = 3.0,
        stopSlippageBps = 5.0,
        enforceSymbolFilters = true,
        enableDailyLossKillSwitch = true,
        stoplossOnExchangeLimitRatio = 0.995
    )

    private val sequence = AtomicLong(1L)
    private val assetUsdPriceCache = ConcurrentHashMap<String, Pair<Double, Long>>()

    override fun generateClientOrderId(coinSymbol: String, action: String, timestampMillis: Long): String =
        BinanceSpotMath.buildClientOrderId(
            coinSymbol = coinSymbol,
            action = action,
            timestampMillis = timestampMillis,
            sequence = sequence.incrementAndGet()
        )

    private fun activeQuoteAsset(): String = vaultStore.state.value.resolvedQuoteAsset.symbol

    override fun resolveSymbolFilters(
        coinSymbol: String,
        referencePrice: Double,
        availableEquityUsd: Double
    ): ExchangeSymbolFilters =
        filtersCache.getCachedRule(coinSymbol, activeQuoteAsset())?.filters
            ?: ExchangeSymbolCatalog.defaultFiltersFor(
                coinSymbol = coinSymbol,
                referencePrice = referencePrice,
                availableEquityUsd = availableEquityUsd
            )

    override suspend fun submitOrder(request: ExchangeOrderRequest): ExchangeOrderAck {
        val credentials = vaultStore.loadCredentials()
            ?: return rejectedAck(request.clientOrderId, "VAULT_NOT_CONFIGURED")
        return try {
            val quote = activeQuoteAsset()
            val pair = filtersCache.toQuotePair(request.symbol, quote)
            val rule = filtersCache.getOrRefreshRule(request.symbol, quote)
                ?: return rejectedAck(request.clientOrderId, "SYMBOL_NOT_FOUND")
            if (!rule.isTrading) {
                return rejectedAck(request.clientOrderId, "SYMBOL_NOT_TRADING")
            }
            val filters = rule.filters
            val qty = filters.roundQtyDown(request.quantity)
            val refPrice = request.price ?: request.stopPrice ?: 0.0
            if (request.orderType == ExchangeOrderType.MARKET) {
                val belowMinQty = qty <= 0.0 || qty < filters.minQty
                val belowNotional = refPrice > 0.0 && !filters.isOrderQuantityValid(qty, refPrice)
                if (belowMinQty || belowNotional) {
                    return rejectedAck(request.clientOrderId, "ORDER_BELOW_EXCHANGE_FILTERS")
                }
            } else if (!filters.isOrderQuantityValid(qty, refPrice)) {
                return rejectedAck(request.clientOrderId, "ORDER_BELOW_EXCHANGE_FILTERS")
            }

            val params = buildList {
                add("symbol" to pair)
                add("side" to request.side.name)
                add("newClientOrderId" to request.clientOrderId.take(BinanceSpotMath.MAX_CLIENT_ORDER_ID_LENGTH))
                add("quantity" to BinanceSpotMath.formatDecimal(qty, filters.stepSize))
                when (request.orderType) {
                    ExchangeOrderType.MARKET -> {
                        add("type" to "MARKET")
                        add("newOrderRespType" to "FULL")
                    }
                    ExchangeOrderType.LIMIT -> {
                        val rawPx = request.price
                            ?: return rejectedAck(request.clientOrderId, "MISSING_LIMIT_PRICE")
                        val px = filters.roundPrice(rawPx)
                        add("type" to if (request.postOnly) "LIMIT_MAKER" else "LIMIT")
                        if (!request.postOnly) add("timeInForce" to "GTC")
                        add("price" to BinanceSpotMath.formatDecimal(px, filters.tickSize))
                        add("newOrderRespType" to "FULL")
                    }
                    ExchangeOrderType.TAKE_PROFIT_LIMIT -> {
                        val rawPx = request.price
                            ?: return rejectedAck(request.clientOrderId, "MISSING_TP_PRICE")
                        val px = filters.roundPrice(rawPx)
                        add("type" to "LIMIT_MAKER")
                        add("price" to BinanceSpotMath.formatDecimal(px, filters.tickSize))
                    }
                    ExchangeOrderType.STOP_MARKET -> {
                        val rawStop = request.stopPrice
                            ?: return rejectedAck(request.clientOrderId, "MISSING_STOP_PRICE")
                        val stopPx = filters.roundPrice(rawStop, RoundingMode.FLOOR)
                        val limitPx = ExchangeExecutionMath.computeStopLimitPrice(
                            stopPrice = stopPx,
                            direction = SimTradeDirection.LONG,
                            limitRatio = executionConfig.stoplossOnExchangeLimitRatio,
                            filters = filters
                        )
                        add("type" to "STOP_LOSS_LIMIT")
                        add("timeInForce" to "GTC")
                        add("stopPrice" to BinanceSpotMath.formatDecimal(stopPx, filters.tickSize))
                        add("price" to BinanceSpotMath.formatDecimal(limitPx, filters.tickSize))
                    }
                }
            }

            val response = try {
                apiClient.placeOrder(credentials, params)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (err: BinanceApiError) {
                return rejectedAck(request.clientOrderId, "${err.code ?: "ERR"}: ${err.message}")
            } catch (_: Throwable) {
                // Reconcile ambiguous timeout via origClientOrderId before surfacing status
                val recovered = runCatching {
                    apiClient.queryOrderByClientId(credentials, pair, request.clientOrderId)
                }.getOrNull() ?: run {
                    delay(500L)
                    runCatching {
                        apiClient.queryOrderByClientId(credentials, pair, request.clientOrderId)
                    }.getOrNull()
                }
                recovered ?: return ExchangeOrderAck(
                    clientOrderId = request.clientOrderId,
                    exchangeOrderId = "",
                    status = ExchangeOrderStatus.SUBMITTED,
                    rejectReason = "NETWORK_TIMEOUT_UNRECONCILED"
                )
            }

            mapOrderResponse(credentials, pair, response, filters, rule.baseAsset)
        } finally {
            credentials.wipe()
        }
    }

    override suspend fun cancelOrder(symbol: String, clientOrderId: String): Boolean {
        val credentials = vaultStore.loadCredentials() ?: return false
        return try {
            val pair = filtersCache.toQuotePair(symbol, activeQuoteAsset())
            runCatching { apiClient.cancelOrder(credentials, pair, clientOrderId) }.isSuccess
        } finally {
            credentials.wipe()
        }
    }

    suspend fun cancelOrderList(symbol: String, orderListId: Long): Boolean {
        val credentials = vaultStore.loadCredentials() ?: return false
        return try {
            val pair = filtersCache.toQuotePair(symbol, activeQuoteAsset())
            runCatching { apiClient.cancelOrderList(credentials, pair, orderListId) }.isSuccess
        } finally {
            credentials.wipe()
        }
    }

    suspend fun getOrRefreshFilters(coinSymbol: String): CachedBinanceSymbolRule? =
        filtersCache.getOrRefreshRule(coinSymbol, activeQuoteAsset())

    suspend fun queryOrderStatus(symbol: String, clientOrderId: String): ExchangeOrderAck? {
        val credentials = vaultStore.loadCredentials() ?: return null
        return try {
            val quote = activeQuoteAsset()
            val pair = filtersCache.toQuotePair(symbol, quote)
            val rule = filtersCache.getOrRefreshRule(symbol, quote) ?: return null
            val response = runCatching {
                apiClient.queryOrderByClientId(credentials, pair, clientOrderId)
            }.getOrNull() ?: return null
            mapOrderResponse(credentials, pair, response, rule.filters, rule.baseAsset)
        } finally {
            credentials.wipe()
        }
    }

    suspend fun queryOrderListStatus(symbol: String, orderListId: Long): BinanceOcoListStatus {
        val credentials = vaultStore.loadCredentials()
            ?: return BinanceOcoListStatus(orderListId, BinanceOcoListState.UNKNOWN)
        return try {
            val quote = activeQuoteAsset()
            val pair = filtersCache.toQuotePair(symbol, quote)
            val rule = filtersCache.getOrRefreshRule(symbol, quote)
                ?: return BinanceOcoListStatus(orderListId, BinanceOcoListState.UNKNOWN)
            val oco = apiClient.queryOrderList(credentials, orderListId)
            when (oco.listOrderStatus.uppercase(Locale.US)) {
                "EXECUTING" -> BinanceOcoListStatus(orderListId, BinanceOcoListState.EXECUTING)
                "ALL_DONE", "REJECT" -> {
                    val filledAck = oco.orders
                        .mapNotNull { lite ->
                            val resp = try {
                                apiClient.queryOrderById(credentials, lite.symbol.ifBlank { pair }, lite.orderId)
                            } catch (cancel: CancellationException) {
                                throw cancel
                            } catch (_: Throwable) {
                                return@mapNotNull null
                            }
                            mapOrderResponse(credentials, resp.symbol.ifBlank { pair }, resp, rule.filters, rule.baseAsset)
                        }
                        .filter { it.executedQty > 0.0 && (it.status == ExchangeOrderStatus.FILLED || it.status == ExchangeOrderStatus.PARTIALLY_FILLED) }
                        .maxByOrNull { it.executedQty }
                    BinanceOcoListStatus(
                        orderListId = orderListId,
                        state = BinanceOcoListState.ALL_DONE,
                        filledOrderAck = filledAck
                    )
                }
                else -> BinanceOcoListStatus(orderListId, BinanceOcoListState.UNKNOWN)
            }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Throwable) {
            BinanceOcoListStatus(orderListId, BinanceOcoListState.UNKNOWN)
        } finally {
            credentials.wipe()
        }
    }

    suspend fun emergencyMarketSell(
        symbol: String,
        quantity: Double,
        timestampMillis: Long
    ): ExchangeOrderAck {
        val clientOrderId = generateClientOrderId(symbol, "EMG", timestampMillis)
        return submitOrder(
            ExchangeOrderRequest(
                clientOrderId = clientOrderId,
                coinId = symbol.lowercase(Locale.US),
                symbol = symbol,
                side = ExchangeOrderSide.SELL,
                orderType = ExchangeOrderType.MARKET,
                quantity = quantity,
                timestampMillis = timestampMillis
            )
        )
    }

    override suspend fun syncProtectiveOrders(
        coinId: String,
        symbol: String,
        direction: SimTradeDirection,
        remainingQty: Double,
        stopLossPrice: Double,
        tp1Price: Double?,
        tp1Qty: Double,
        tp2Price: Double,
        tp2Qty: Double,
        timestampMillis: Long
    ): List<ExchangeOrderAck> {
        if (direction != SimTradeDirection.LONG) {
            return listOf(rejectedAck(generateClientOrderId(symbol, "REJ", timestampMillis), "SPOT_LONG_ONLY"))
        }
        val credentials = vaultStore.loadCredentials()
            ?: return listOf(rejectedAck(generateClientOrderId(symbol, "NOKEY", timestampMillis), "VAULT_NOT_CONFIGURED"))
        return try {
            val quote = activeQuoteAsset()
            val pair = filtersCache.toQuotePair(symbol, quote)
            val rule = filtersCache.getOrRefreshRule(symbol, quote)
                ?: return listOf(rejectedAck(generateClientOrderId(symbol, "NOSYM", timestampMillis), "SYMBOL_NOT_FOUND"))
            val plan = BinanceSpotMath.planDualOco(
                remainingQty = remainingQty,
                stopLossPrice = stopLossPrice,
                tp1Price = tp1Price,
                desiredTp1Qty = tp1Qty,
                tp2Price = tp2Price,
                desiredTp2Qty = tp2Qty,
                filters = rule.filters,
                stopLimitRatio = executionConfig.stoplossOnExchangeLimitRatio
            ) ?: return listOf(rejectedAck(generateClientOrderId(symbol, "DUST", timestampMillis), "BELOW_OCO_FILTERS"))

            val acks = mutableListOf<ExchangeOrderAck>()
            if (plan.tp1Qty > 0.0 && plan.tp1Price != null) {
                acks += submitSingleOco(
                    credentials = credentials,
                    pair = pair,
                    coinSymbol = symbol,
                    tag = "OC1",
                    qty = plan.tp1Qty,
                    tpPrice = plan.tp1Price,
                    stopPrice = plan.stopPrice,
                    stopLimitPrice = plan.stopLimitPrice,
                    filters = rule.filters,
                    timestampMillis = timestampMillis
                )
            }
            if (plan.tp2Qty > 0.0) {
                acks += submitSingleOco(
                    credentials = credentials,
                    pair = pair,
                    coinSymbol = symbol,
                    tag = "OC2",
                    qty = plan.tp2Qty,
                    tpPrice = plan.tp2Price,
                    stopPrice = plan.stopPrice,
                    stopLimitPrice = plan.stopLimitPrice,
                    filters = rule.filters,
                    timestampMillis = timestampMillis
                )
            }
            // If Dual-OCO partially failed, immediately cancel any accepted sibling leg so we never
            // leave the position half-protected on Binance.
            val hasRejected = acks.any { it.status == ExchangeOrderStatus.REJECTED || it.exchangeOrderId.isBlank() }
            if (hasRejected && acks.size > 1) {
                val rolledBack = acks.map { ack ->
                    if (ack.status != ExchangeOrderStatus.REJECTED && ack.exchangeOrderId.isNotBlank()) {
                        val listId = ack.exchangeOrderId.toLongOrNull()
                        if (listId != null) {
                            runCatching { apiClient.cancelOrderList(credentials, pair, listId) }
                        }
                        rejectedAck(ack.clientOrderId, "PARTIAL_OCO_ROLLED_BACK")
                    } else {
                        ack
                    }
                }
                return rolledBack
            }
            acks
        } finally {
            credentials.wipe()
        }
    }

    private suspend fun submitSingleOco(
        credentials: BinanceCredentials,
        pair: String,
        coinSymbol: String,
        tag: String,
        qty: Double,
        tpPrice: Double,
        stopPrice: Double,
        stopLimitPrice: Double,
        filters: ExchangeSymbolFilters,
        timestampMillis: Long
    ): ExchangeOrderAck {
        val listClientId = generateClientOrderId(coinSymbol, tag, timestampMillis)
        val params = listOf(
            "symbol" to pair,
            "side" to "SELL",
            "quantity" to BinanceSpotMath.formatDecimal(qty, filters.stepSize),
            "listClientOrderId" to listClientId,
            "aboveType" to "LIMIT_MAKER",
            "abovePrice" to BinanceSpotMath.formatDecimal(tpPrice, filters.tickSize),
            "belowType" to "STOP_LOSS_LIMIT",
            "belowStopPrice" to BinanceSpotMath.formatDecimal(stopPrice, filters.tickSize),
            "belowPrice" to BinanceSpotMath.formatDecimal(stopLimitPrice, filters.tickSize),
            "belowTimeInForce" to "GTC"
        )
        return try {
            val oco: BinanceOcoResponse = apiClient.placeOcoOrder(credentials, params)
            ExchangeOrderAck(
                clientOrderId = listClientId,
                exchangeOrderId = oco.orderListId.toString(),
                status = ExchangeOrderStatus.OPEN,
                executedQty = 0.0,
                avgFillPrice = tpPrice,
                feeUsd = 0.0,
                liquidityRole = ExchangeLiquidityRole.MAKER
            )
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (err: BinanceApiError) {
            rejectedAck(listClientId, "${err.code ?: "ERR"}: ${err.message}")
        } catch (err: Throwable) {
            rejectedAck(listClientId, err.message ?: "OCO_NETWORK_ERROR")
        }
    }

    override suspend fun fetchAccountSnapshot(): ExchangeAccountSnapshot? {
        val credentials = vaultStore.loadCredentials() ?: return null
        return try {
            val quote = activeQuoteAsset()
            val account = apiClient.getAccount(credentials)
            val quoteBalance = account.balances.firstOrNull { it.asset.equals(quote, ignoreCase = true) }
            val freeQuote = quoteBalance?.free?.toDoubleOrNull() ?: 0.0
            val lockedQuote = quoteBalance?.locked?.toDoubleOrNull() ?: 0.0
            ExchangeAccountSnapshot(
                availableCashUsd = freeQuote,
                reservedMarginUsd = lockedQuote,
                openPositions = emptyList(),
                syncedAtMillis = System.currentTimeMillis()
            )
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Throwable) {
            null
        } finally {
            credentials.wipe()
        }
    }

    private suspend fun mapOrderResponse(
        credentials: BinanceCredentials,
        pair: String,
        response: BinanceOrderResponse,
        filters: ExchangeSymbolFilters,
        baseAsset: String
    ): ExchangeOrderAck {
        val executedQty = response.executedQty.toDoubleOrNull() ?: 0.0
        val quoteQty = response.cummulativeQuoteQty.toDoubleOrNull() ?: 0.0
        val avgPrice = if (executedQty > 0.0 && quoteQty > 0.0) {
            quoteQty / executedQty
        } else {
            response.price.toDoubleOrNull() ?: 0.0
        }
        val status = when (response.status.uppercase(Locale.US)) {
            "NEW" -> ExchangeOrderStatus.OPEN
            "PARTIALLY_FILLED" -> ExchangeOrderStatus.PARTIALLY_FILLED
            "FILLED" -> ExchangeOrderStatus.FILLED
            "CANCELED", "PENDING_CANCEL" -> ExchangeOrderStatus.CANCELLED
            "EXPIRED", "EXPIRED_IN_MATCH" -> ExchangeOrderStatus.EXPIRED
            "REJECTED" -> ExchangeOrderStatus.REJECTED
            else -> ExchangeOrderStatus.SUBMITTED
        }
        // `GET /api/v3/order` omits `fills`; backfill from `/api/v3/myTrades` so reconciled
        // LIMIT fills and timeout recoveries report accurate USD fees and net base quantities.
        val fills = resolveFills(credentials, pair, response, status, executedQty)
        val feeUsd = BinanceSpotMath.computeTotalFeeUsd(
            fills = fills,
            baseAsset = baseAsset,
            avgFillPrice = avgPrice,
            assetUsdPriceProvider = ::resolveAssetUsdPrice
        )
        val baseCommission = fills
            .filter { it.commissionAsset.equals(baseAsset, ignoreCase = true) }
            .sumOf { it.commission.toDoubleOrNull() ?: 0.0 }
        val netQty = if (response.side.equals("BUY", ignoreCase = true) && baseCommission > 0.0) {
            BinanceSpotMath.computeNetBaseQuantityAfterFee(
                executedQty = executedQty,
                baseAsset = baseAsset,
                commissionAmount = baseCommission,
                commissionAsset = baseAsset,
                filters = filters
            )
        } else {
            executedQty
        }
        val role = if (response.type.equals("LIMIT_MAKER", ignoreCase = true) || response.type.equals("LIMIT", ignoreCase = true)) {
            ExchangeLiquidityRole.MAKER
        } else {
            ExchangeLiquidityRole.TAKER
        }
        return ExchangeOrderAck(
            clientOrderId = response.clientOrderId,
            exchangeOrderId = response.orderId.toString(),
            status = status,
            executedQty = netQty,
            avgFillPrice = avgPrice,
            feeUsd = feeUsd,
            liquidityRole = role
        )
    }

    private suspend fun resolveFills(
        credentials: BinanceCredentials,
        pair: String,
        response: BinanceOrderResponse,
        status: ExchangeOrderStatus,
        executedQty: Double
    ): List<BinanceFillDto> {
        if (response.fills.isNotEmpty()) return response.fills
        val shouldBackfill = executedQty > 0.0 &&
            response.orderId > 0L &&
            (status == ExchangeOrderStatus.FILLED || status == ExchangeOrderStatus.PARTIALLY_FILLED)
        if (!shouldBackfill) return emptyList()
        return try {
            apiClient.getMyTradesForOrder(credentials, pair, response.orderId).map { trade ->
                BinanceFillDto(
                    price = trade.price,
                    qty = trade.qty,
                    commission = trade.commission,
                    commissionAsset = trade.commissionAsset
                )
            }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Throwable) {
            emptyList()
        }
    }

    private suspend fun resolveAssetUsdPrice(asset: String): Double? {
        val upper = asset.trim().uppercase(Locale.US)
        if (upper.isEmpty()) return null
        val now = System.currentTimeMillis()
        assetUsdPriceCache[upper]?.let { (cachedPrice, cachedAt) ->
            if (now - cachedAt < ASSET_PRICE_CACHE_TTL_MS) return cachedPrice
        }
        val candidates = listOf("${upper}USDT", "${upper}USDC")
        for (symbol in candidates) {
            val price = try {
                apiClient.getTickerPrice(symbol).price.toDoubleOrNull()
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Throwable) {
                null
            }
            if (price != null && price.isFinite() && price > 0.0) {
                assetUsdPriceCache[upper] = price to now
                return price
            }
        }
        return null
    }

    private fun rejectedAck(clientOrderId: String, reason: String) = ExchangeOrderAck(
        clientOrderId = clientOrderId,
        exchangeOrderId = "",
        status = ExchangeOrderStatus.REJECTED,
        rejectReason = reason
    )

    companion object {
        private const val ASSET_PRICE_CACHE_TTL_MS = 60_000L
    }
}
