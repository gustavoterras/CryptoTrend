package br.com.terras.app.simbot.domain

import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

/**
 * Exchange venue capability mode so the same confluence + engine pipeline can run against
 * spot-only exchanges (LONG-only, no margin borrowing) or isolated-margin perpetual futures.
 */
enum class ExchangeMarketMode {
    SPOT_ONLY,
    FUTURES_ISOLATED
}

enum class ExchangeOrderType {
    LIMIT,
    STOP_MARKET,
    MARKET,
    TAKE_PROFIT_LIMIT
}

enum class ExchangeOrderSide {
    BUY,
    SELL
}

enum class ExchangeOrderStatus {
    SUBMITTED,
    OPEN,
    PARTIALLY_FILLED,
    FILLED,
    CANCELLED,
    EXPIRED,
    REJECTED
}

/**
 * Explicit submission state machine (`PENDING_SUBMIT -> SUBMITTED -> OPEN -> terminal`)
 * shared with future real-exchange adapters to prevent duplicate/orphaned orders.
 */
enum class ExchangeOrderLifecycleState {
    PENDING_SUBMIT,
    SUBMITTED,
    OPEN,
    PARTIALLY_FILLED,
    FILLED,
    CANCELLED,
    EXPIRED,
    REJECTED;

    fun canTransitionTo(next: ExchangeOrderLifecycleState): Boolean = when (this) {
        PENDING_SUBMIT -> next == SUBMITTED || next == REJECTED || next == CANCELLED
        SUBMITTED -> next == OPEN || next == PARTIALLY_FILLED || next == FILLED || next == CANCELLED || next == REJECTED || next == EXPIRED
        OPEN -> next == PARTIALLY_FILLED || next == FILLED || next == CANCELLED || next == EXPIRED || next == REJECTED
        PARTIALLY_FILLED -> next == PARTIALLY_FILLED || next == FILLED || next == CANCELLED || next == EXPIRED
        FILLED, CANCELLED, EXPIRED, REJECTED -> false
    }
}

enum class ExchangeLiquidityRole {
    MAKER,
    TAKER
}

/**
 * Real exchange trading-pair filters equivalent to Binance/Bybit/OKX `/exchangeInfo` rules:
 * - [tickSize]: minimum price increment
 * - [stepSize]: minimum base-asset quantity increment
 * - [minQty]: minimum executable base-asset quantity
 * - [minNotionalUsd]: minimum quote order value in USD/USDT
 */
data class ExchangeSymbolFilters(
    val symbol: String,
    val tickSize: Double,
    val stepSize: Double,
    val minQty: Double,
    val minNotionalUsd: Double
) {
    fun roundPrice(price: Double, roundingMode: RoundingMode = RoundingMode.HALF_UP): Double {
        if (!price.isFinite() || price <= 0.0 || !tickSize.isFinite() || tickSize <= 0.0) return price
        val tick = BigDecimal.valueOf(tickSize)
        val steps = BigDecimal.valueOf(price).divide(tick, 0, roundingMode)
        return steps.multiply(tick).toDouble().coerceAtLeast(tickSize)
    }

    fun roundQtyDown(qty: Double): Double {
        if (!qty.isFinite() || qty <= 0.0) return 0.0
        if (!stepSize.isFinite() || stepSize <= 0.0) return qty
        val step = BigDecimal.valueOf(stepSize)
        val steps = BigDecimal.valueOf(qty).divide(step, 0, RoundingMode.DOWN)
        return steps.multiply(step).toDouble().coerceAtLeast(0.0)
    }

    fun isOrderQuantityValid(qty: Double, price: Double): Boolean {
        if (!qty.isFinite() || qty <= 0.0 || !price.isFinite() || price <= 0.0) return false
        return qty + 1e-12 >= minQty && (qty * price) + 1e-6 >= minNotionalUsd
    }

    /**
     * Computes exchange-compliant TP1 / TP2 partial exit quantities without leaving unsellable
     * "dust" below [minQty] or [minNotionalUsd] on the remaining TP2 tranche.
     *
     * If the remaining TP2 tranche would violate exchange minimums, promotes TP1 to close 100%
     * of [totalQty] cleanly so no stranded fractional position remains on the exchange.
     */
    fun sanitizeTp1Split(
        totalQty: Double,
        desiredTp1Fraction: Double,
        tp1Price: Double,
        tp2Price: Double
    ): Pair<Double, Double> {
        val safeTotal = roundQtyDown(totalQty)
        if (safeTotal <= 0.0) return 0.0 to 0.0
        val clampedFraction = desiredTp1Fraction.coerceIn(0.0, 1.0)
        if (clampedFraction >= 0.999) return safeTotal to 0.0

        val rawTp1Qty = roundQtyDown(safeTotal * clampedFraction).coerceAtMost(safeTotal)
        val remainingQty = roundQtyDown((safeTotal - rawTp1Qty).coerceAtLeast(0.0))

        val tp1Valid = isOrderQuantityValid(rawTp1Qty, tp1Price)
        val tp2Valid = isOrderQuantityValid(remainingQty, tp2Price)

        return when {
            tp1Valid && tp2Valid -> rawTp1Qty to remainingQty
            else -> safeTotal to 0.0
        }
    }
}

/**
 * Default exchange-compatible symbol filters for liquid crypto pairs, with automatic
 * price-magnitude fallback for any asset not explicitly listed.
 */
object ExchangeSymbolCatalog {
    fun defaultFiltersFor(
        coinSymbol: String,
        referencePrice: Double,
        availableEquityUsd: Double = SIM_BOT_DEFAULT_INITIAL_EQUITY_USD
    ): ExchangeSymbolFilters {
        val symbolUpper = coinSymbol.trim().uppercase(Locale.US)
        // Standard exchange minimum is $10 (scale down to $1 only for tiny simulated balances < $100)
        val minNotional = if (availableEquityUsd.isFinite() && availableEquityUsd in 0.01..99.99) 1.0 else 10.0

        return when (symbolUpper) {
            "BTC" -> ExchangeSymbolFilters(symbolUpper, tickSize = 0.01, stepSize = 0.00001, minQty = 0.00001, minNotionalUsd = minNotional)
            "ETH" -> ExchangeSymbolFilters(symbolUpper, tickSize = 0.01, stepSize = 0.0001, minQty = 0.0001, minNotionalUsd = minNotional)
            "BNB" -> ExchangeSymbolFilters(symbolUpper, tickSize = 0.01, stepSize = 0.001, minQty = 0.001, minNotionalUsd = minNotional)
            "SOL" -> ExchangeSymbolFilters(symbolUpper, tickSize = 0.01, stepSize = 0.01, minQty = 0.01, minNotionalUsd = minNotional)
            "AVAX", "LINK", "LTC", "AAVE" ->
                ExchangeSymbolFilters(symbolUpper, tickSize = 0.01, stepSize = 0.01, minQty = 0.01, minNotionalUsd = minNotional)
            "NEAR", "SUI", "ARB", "OP", "DOT", "ATOM", "UNI" ->
                ExchangeSymbolFilters(symbolUpper, tickSize = 0.001, stepSize = 0.1, minQty = 0.1, minNotionalUsd = minNotional)
            "XRP", "ADA", "DOGE", "TRX", "HBAR", "XLM" ->
                ExchangeSymbolFilters(symbolUpper, tickSize = 0.0001, stepSize = 1.0, minQty = 1.0, minNotionalUsd = minNotional)
            else -> inferFromPrice(symbolUpper, referencePrice, minNotional)
        }
    }

    private fun inferFromPrice(
        symbolUpper: String,
        referencePrice: Double,
        minNotional: Double
    ): ExchangeSymbolFilters {
        val safePrice = referencePrice.takeIf { it.isFinite() && it > 0.0 } ?: 1.0
        val tickSize = when {
            safePrice >= 1000.0 -> 0.01
            safePrice >= 10.0 -> 0.001
            safePrice >= 0.1 -> 0.0001
            safePrice >= 0.001 -> 0.000001
            else -> 0.00000001
        }
        val stepSize = when {
            safePrice >= 10_000.0 -> 0.00001
            safePrice >= 1_000.0 -> 0.0001
            safePrice >= 100.0 -> 0.001
            safePrice >= 10.0 -> 0.01
            safePrice >= 1.0 -> 0.1
            else -> 1.0
        }
        return ExchangeSymbolFilters(
            symbol = symbolUpper,
            tickSize = tickSize,
            stepSize = stepSize,
            minQty = stepSize,
            minNotionalUsd = minNotional
        )
    }
}

/**
 * Execution microstructure & venue realism settings shared between simulated trading and
 * future real-exchange adapters.
 *
 * - [makerFeeRate]: resting limit order fee (e.g., 0.08% on pullback entries & TP1/TP2 limits)
 * - [takerFeeRate]: aggressive order fee (e.g., 0.10% on market entries, breakout stop-entries, SL/BE/trailing stops)
 * - [halfSpreadBps]: half of the bid-ask spread in basis points (2 bps = 0.02% per side)
 * - [marketSlippageBps]: expected slippage on market / breakout stop-market entries (3 bps = 0.03%)
 * - [stopSlippageBps]: expected slippage on stop-loss / trailing stop market exits (5 bps = 0.05%)
 */
data class ExchangeExecutionConfig(
    val marketMode: ExchangeMarketMode = ExchangeMarketMode.FUTURES_ISOLATED,
    val makerFeeRate: Double = 0.0008,
    val takerFeeRate: Double = SIM_BOT_DEFAULT_FEE_RATE,
    val halfSpreadBps: Double = 2.0,
    val marketSlippageBps: Double = 3.0,
    val stopSlippageBps: Double = 5.0,
    val enforceSymbolFilters: Boolean = true,
    val enableDailyLossKillSwitch: Boolean = true,
    val stoplossOnExchangeLimitRatio: Double = 0.995
) {
    val marketFrictionRate: Double
        get() = ((halfSpreadBps + marketSlippageBps).coerceAtLeast(0.0)) / 10_000.0

    val stopFrictionRate: Double
        get() = ((halfSpreadBps + stopSlippageBps).coerceAtLeast(0.0)) / 10_000.0

    companion object {
        /**
         * Realistic exchange microstructure profile used by live [SimBotSessionManager] runs so
         * calibration reports already reflect spread, slippage, maker/taker fees, lot rounding,
         * and anti-dust TP splits.
         */
        val REALISTIC_CRYPTO_DEFAULT = ExchangeExecutionConfig()

        /**
         * Deterministic zero-friction profile preserved as the default for pure mathematical
         * engine unit tests.
         */
        val ZERO_FRICTION_LEGACY = ExchangeExecutionConfig(
            marketMode = ExchangeMarketMode.FUTURES_ISOLATED,
            makerFeeRate = SIM_BOT_DEFAULT_FEE_RATE,
            takerFeeRate = SIM_BOT_DEFAULT_FEE_RATE,
            halfSpreadBps = 0.0,
            marketSlippageBps = 0.0,
            stopSlippageBps = 0.0,
            enforceSymbolFilters = false,
            enableDailyLossKillSwitch = true
        )
    }
}

/**
 * Pure price/fee friction helper enforcing adverse spread + slippage on aggressive executions
 * while keeping passive limit executions at their limit price with maker fee rates.
 */
object ExchangeExecutionMath {
    fun applyAdverseFriction(
        referencePrice: Double,
        side: ExchangeOrderSide,
        frictionRate: Double,
        filters: ExchangeSymbolFilters? = null
    ): Double {
        if (!referencePrice.isFinite() || referencePrice <= 0.0) return referencePrice
        val safeRate = frictionRate.coerceIn(0.0, 0.05)
        val raw = when (side) {
            ExchangeOrderSide.BUY -> referencePrice * (1.0 + safeRate)
            ExchangeOrderSide.SELL -> (referencePrice * (1.0 - safeRate)).coerceAtLeast(referencePrice * 0.1)
        }
        return if (filters != null) {
            val mode = if (side == ExchangeOrderSide.BUY) RoundingMode.CEILING else RoundingMode.FLOOR
            filters.roundPrice(raw, mode)
        } else {
            raw
        }
    }

    fun entrySideFor(direction: SimTradeDirection): ExchangeOrderSide = when (direction) {
        SimTradeDirection.LONG -> ExchangeOrderSide.BUY
        SimTradeDirection.SHORT -> ExchangeOrderSide.SELL
    }

    fun exitSideFor(direction: SimTradeDirection): ExchangeOrderSide = when (direction) {
        SimTradeDirection.LONG -> ExchangeOrderSide.SELL
        SimTradeDirection.SHORT -> ExchangeOrderSide.BUY
    }

    /**
     * Computes a Freqtrade-style `stoploss_on_exchange_limit_ratio` stop-limit price so future
     * real-exchange adapters protect against wick slippage while preserving fillability.
     */
    fun computeStopLimitPrice(
        stopPrice: Double,
        direction: SimTradeDirection,
        limitRatio: Double = 0.995,
        filters: ExchangeSymbolFilters? = null
    ): Double {
        if (!stopPrice.isFinite() || stopPrice <= 0.0) return stopPrice
        val clampedRatio = limitRatio.coerceIn(0.90, 0.9999)
        val raw = when (direction) {
            SimTradeDirection.LONG -> stopPrice * clampedRatio
            SimTradeDirection.SHORT -> stopPrice / clampedRatio
        }
        return if (filters != null) {
            val mode = if (direction == SimTradeDirection.LONG) RoundingMode.FLOOR else RoundingMode.CEILING
            filters.roundPrice(raw, mode)
        } else {
            raw
        }
    }
}

/**
 * Idempotent order payload designed to map 1:1 to major crypto exchange REST/WebSocket APIs
 * (Binance, Bybit, OKX, Coinbase, Kraken).
 */
data class ExchangeOrderRequest(
    val clientOrderId: String,
    val coinId: String,
    val symbol: String,
    val side: ExchangeOrderSide,
    val orderType: ExchangeOrderType,
    val quantity: Double,
    val price: Double? = null,
    val stopPrice: Double? = null,
    val reduceOnly: Boolean = false,
    val postOnly: Boolean = false,
    val timestampMillis: Long
)

data class ExchangeOrderAck(
    val clientOrderId: String,
    val exchangeOrderId: String,
    val status: ExchangeOrderStatus,
    val executedQty: Double = 0.0,
    val avgFillPrice: Double = 0.0,
    val feeUsd: Double = 0.0,
    val liquidityRole: ExchangeLiquidityRole = ExchangeLiquidityRole.TAKER,
    val rejectReason: String? = null
)

data class ExchangePositionSnapshot(
    val symbol: String,
    val direction: SimTradeDirection,
    val quantity: Double,
    val avgEntryPrice: Double,
    val unrealizedPnlUsd: Double
)

data class ExchangeAccountSnapshot(
    val availableCashUsd: Double,
    val reservedMarginUsd: Double,
    val openPositions: List<ExchangePositionSnapshot>,
    val syncedAtMillis: Long
)

/**
 * Decoupled execution boundary between [SimBotEngine] / [SimBotSessionManager] and any trading
 * venue. Today bound to [SimulatedExchangeExecutionGateway]; in the future any real exchange
 * adapter (Binance, Bybit, OKX, etc.) implements this exact contract without changing engine rules.
 */
interface ExchangeExecutionGateway {
    val gatewayId: String
    val executionConfig: ExchangeExecutionConfig

    fun generateClientOrderId(coinSymbol: String, action: String, timestampMillis: Long): String

    fun resolveSymbolFilters(
        coinSymbol: String,
        referencePrice: Double,
        availableEquityUsd: Double
    ): ExchangeSymbolFilters

    suspend fun submitOrder(request: ExchangeOrderRequest): ExchangeOrderAck

    suspend fun cancelOrder(symbol: String, clientOrderId: String): Boolean

    /**
     * Synchronizes server-side `reduceOnly = true` protective orders (SL + TP1 + TP2) so open
     * positions remain protected on the exchange even if the mobile app loses connectivity.
     */
    suspend fun syncProtectiveOrders(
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
    ): List<ExchangeOrderAck>

    suspend fun fetchAccountSnapshot(): ExchangeAccountSnapshot?
}

/**
 * In-process realistic simulated exchange gateway implementing idempotency (`clientOrderId`),
 * lot/tick validation, and `reduceOnly` protective order synchronization.
 */
@Singleton
class SimulatedExchangeExecutionGateway @Inject constructor() : ExchangeExecutionGateway {
    override val gatewayId: String = "sim_exchange_realistic_v1"
    override val executionConfig: ExchangeExecutionConfig = ExchangeExecutionConfig.REALISTIC_CRYPTO_DEFAULT

    private val sequence = AtomicLong(0L)
    private val submittedOrdersByClientId = ConcurrentHashMap<String, ExchangeOrderAck>()
    private val protectiveOrdersBySymbol = ConcurrentHashMap<String, List<ExchangeOrderRequest>>()

    override fun generateClientOrderId(coinSymbol: String, action: String, timestampMillis: Long): String {
        val cleanSym = coinSymbol.trim().uppercase(Locale.US).take(10)
        val cleanAction = action.trim().uppercase(Locale.US).take(10)
        val seq = sequence.incrementAndGet()
        return "CT_${cleanSym}_${cleanAction}_${timestampMillis}_$seq"
    }

    override fun resolveSymbolFilters(
        coinSymbol: String,
        referencePrice: Double,
        availableEquityUsd: Double
    ): ExchangeSymbolFilters = ExchangeSymbolCatalog.defaultFiltersFor(
        coinSymbol = coinSymbol,
        referencePrice = referencePrice,
        availableEquityUsd = availableEquityUsd
    )

    override suspend fun submitOrder(request: ExchangeOrderRequest): ExchangeOrderAck {
        // Idempotency guarantee: re-submitting the same clientOrderId returns the original ack
        submittedOrdersByClientId[request.clientOrderId]?.let { existing ->
            return existing
        }

        val referencePrice = request.price ?: request.stopPrice ?: 0.0
        val ack = if (request.quantity <= 0.0 || !request.quantity.isFinite()) {
            ExchangeOrderAck(
                clientOrderId = request.clientOrderId,
                exchangeOrderId = "SIM_REJ_${sequence.incrementAndGet()}",
                status = ExchangeOrderStatus.REJECTED,
                rejectReason = "INVALID_QUANTITY"
            )
        } else if (request.orderType != ExchangeOrderType.MARKET && (referencePrice <= 0.0 || !referencePrice.isFinite())) {
            ExchangeOrderAck(
                clientOrderId = request.clientOrderId,
                exchangeOrderId = "SIM_REJ_${sequence.incrementAndGet()}",
                status = ExchangeOrderStatus.REJECTED,
                rejectReason = "INVALID_PRICE"
            )
        } else {
            val isImmediate = request.orderType == ExchangeOrderType.MARKET
            val role = when (request.orderType) {
                ExchangeOrderType.LIMIT, ExchangeOrderType.TAKE_PROFIT_LIMIT -> ExchangeLiquidityRole.MAKER
                ExchangeOrderType.MARKET, ExchangeOrderType.STOP_MARKET -> ExchangeLiquidityRole.TAKER
            }
            val feeRate = if (role == ExchangeLiquidityRole.MAKER) {
                executionConfig.makerFeeRate
            } else {
                executionConfig.takerFeeRate
            }
            val fillPrice = if (isImmediate && referencePrice > 0.0) {
                ExchangeExecutionMath.applyAdverseFriction(
                    referencePrice = referencePrice,
                    side = request.side,
                    frictionRate = executionConfig.marketFrictionRate
                )
            } else {
                referencePrice
            }
            val executedQty = if (isImmediate) request.quantity else 0.0
            ExchangeOrderAck(
                clientOrderId = request.clientOrderId,
                exchangeOrderId = "SIM_${sequence.incrementAndGet()}",
                status = if (isImmediate) ExchangeOrderStatus.FILLED else ExchangeOrderStatus.OPEN,
                executedQty = executedQty,
                avgFillPrice = fillPrice,
                feeUsd = executedQty * fillPrice * feeRate,
                liquidityRole = role
            )
        }
        submittedOrdersByClientId[request.clientOrderId] = ack
        return ack
    }

    override suspend fun cancelOrder(symbol: String, clientOrderId: String): Boolean {
        val existing = submittedOrdersByClientId[clientOrderId] ?: return true
        if (existing.status == ExchangeOrderStatus.FILLED) return false
        submittedOrdersByClientId[clientOrderId] = existing.copy(status = ExchangeOrderStatus.CANCELLED)
        return true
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
        val cleanSym = symbol.trim().uppercase(Locale.US)
        if (remainingQty <= 0.0) {
            protectiveOrdersBySymbol.remove(cleanSym)
            return emptyList()
        }
        val exitSide = ExchangeExecutionMath.exitSideFor(direction)
        val requests = buildList {
            if (stopLossPrice.isFinite() && stopLossPrice > 0.0) {
                add(
                    ExchangeOrderRequest(
                        clientOrderId = generateClientOrderId(cleanSym, "SL", timestampMillis),
                        coinId = coinId,
                        symbol = cleanSym,
                        side = exitSide,
                        orderType = ExchangeOrderType.STOP_MARKET,
                        quantity = remainingQty,
                        stopPrice = stopLossPrice,
                        reduceOnly = true,
                        postOnly = false,
                        timestampMillis = timestampMillis
                    )
                )
            }
            if (tp1Price != null && tp1Price.isFinite() && tp1Price > 0.0 && tp1Qty > 0.0) {
                add(
                    ExchangeOrderRequest(
                        clientOrderId = generateClientOrderId(cleanSym, "TP1", timestampMillis),
                        coinId = coinId,
                        symbol = cleanSym,
                        side = exitSide,
                        orderType = ExchangeOrderType.TAKE_PROFIT_LIMIT,
                        quantity = tp1Qty,
                        price = tp1Price,
                        reduceOnly = true,
                        postOnly = true,
                        timestampMillis = timestampMillis
                    )
                )
            }
            if (tp2Price.isFinite() && tp2Price > 0.0 && tp2Qty > 0.0) {
                add(
                    ExchangeOrderRequest(
                        clientOrderId = generateClientOrderId(cleanSym, "TP2", timestampMillis),
                        coinId = coinId,
                        symbol = cleanSym,
                        side = exitSide,
                        orderType = ExchangeOrderType.TAKE_PROFIT_LIMIT,
                        quantity = tp2Qty,
                        price = tp2Price,
                        reduceOnly = true,
                        postOnly = true,
                        timestampMillis = timestampMillis
                    )
                )
            }
        }
        protectiveOrdersBySymbol[cleanSym] = requests
        return requests.map { submitOrder(it) }
    }

    override suspend fun fetchAccountSnapshot(): ExchangeAccountSnapshot? = null

    fun recordedProtectiveOrdersFor(symbol: String): List<ExchangeOrderRequest> =
        protectiveOrdersBySymbol[symbol.trim().uppercase(Locale.US)].orEmpty()

    fun submittedOrderCount(): Int = submittedOrdersByClientId.size
}
