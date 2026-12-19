package br.com.terras.app.coins.detail.domain

import androidx.compose.runtime.Immutable
import br.com.terras.app.common.currentVsCurrency
import br.com.terras.app.common.defaultContentLocale
import br.com.terras.app.common.defaultMoneyLocale
import br.com.terras.app.common.formatAxisMoney
import br.com.terras.app.common.formatCryptoQuantity
import br.com.terras.app.common.formatMoney
import br.com.terras.app.common.formatPercentage
import br.com.terras.app.common.resolveConvertedAmount
import br.com.terras.app.common.toFormatDateTime
import br.com.terras.app.dsm.ui.component.TrendColor
import br.com.terras.app.database.portfolio.PortfolioTransactionRecord
import br.com.terras.app.database.portfolio.PortfolioTransactionType
import br.com.terras.app.simbot.domain.SimTradeDirection
import br.com.terras.app.simbot.domain.SimTradeStatus
import br.com.terras.app.simbot.domain.SimulatedTrade
import java.util.Locale
import javax.inject.Inject
import kotlin.math.abs

@Immutable
data class ChartTradeMarkerVO(
    val transactionId: Long,
    val type: PortfolioTransactionType,
    val timestampMillis: Long,
    val unitPrice: Double,
    val quantityFormatted: String,
    val unitPriceFormatted: String,
    val dateFormatted: String
)

@Immutable
data class CoinPortfolioInsightVO(
    val coinId: String,
    val symbol: String,
    val hasOpenPosition: Boolean,
    val quantityFormatted: String,
    val averageBuyPriceFormatted: String,
    val currentValueFormatted: String,
    val investedCostFormatted: String,
    val totalPnLFormatted: String,
    val totalPnLPercentageFormatted: String,
    val totalPnLTrend: TrendColor,
    val unrealizedPnLFormatted: String,
    val realizedPnLFormatted: String,
    val hasRealizedPnL: Boolean,
    val tradeMarkers: List<ChartTradeMarkerVO>,
    val rawTotalPnL: Double = 0.0,
    val rawTotalPnLPercentage: Double = 0.0,
    val rawQuantity: Double = 0.0
)

class CoinDetailPortfolioCalculator @Inject constructor() {

    companion object {
        private const val QUANTITY_EPSILON = 1e-10
        private const val VALUE_EPSILON = 0.005
    }

    fun calculate(
        coinId: String,
        transactions: List<PortfolioTransactionRecord>,
        livePrice: Double?,
        locale: Locale = defaultMoneyLocale(),
        targetVsCurrency: String = currentVsCurrency(),
        usdToBrlRate: Double? = null
    ): CoinPortfolioInsightVO? {
        val normalizedId = coinId.trim().lowercase()
        if (normalizedId.isEmpty()) return null

        val coinTransactions = transactions
            .filter { it.coinId.trim().lowercase() == normalizedId }
            .sortedWith(compareBy<PortfolioTransactionRecord> { it.timestamp }.thenBy { it.id })

        if (coinTransactions.isEmpty()) return null

        val contentLocale = defaultContentLocale()
        var quantity = 0.0
        var costBasis = 0.0
        var realizedPnL = 0.0
        var totalBoughtCapital = 0.0
        var symbol = coinTransactions.last().coinSymbol.trim().uppercase()

        fun convertedUnitPrice(tx: PortfolioTransactionRecord): Double =
            resolveConvertedAmount(
                amount = tx.unitPrice.coerceAtLeast(0.0),
                storedVsCurrency = tx.vsCurrency,
                targetVsCurrency = targetVsCurrency,
                usdToBrlRate = usdToBrlRate
            ).first.coerceAtLeast(0.0)

        coinTransactions.forEach { tx ->
            if (tx.coinSymbol.isNotBlank()) {
                symbol = tx.coinSymbol.trim().uppercase()
            }
            when (tx.type) {
                PortfolioTransactionType.BUY,
                PortfolioTransactionType.TRANSFER_IN -> {
                    val qty = tx.quantity.coerceAtLeast(0.0)
                    val unitPrice = convertedUnitPrice(tx)
                    quantity += qty
                    costBasis += qty * unitPrice
                    totalBoughtCapital += qty * unitPrice
                }
                PortfolioTransactionType.SELL -> {
                    val sellQty = tx.quantity.coerceAtLeast(0.0).coerceAtMost(quantity)
                    if (sellQty > QUANTITY_EPSILON && quantity > QUANTITY_EPSILON) {
                        val avgCost = costBasis / quantity
                        val salePrice = convertedUnitPrice(tx)
                        realizedPnL += (salePrice - avgCost) * sellQty
                        costBasis = (costBasis - avgCost * sellQty).coerceAtLeast(0.0)
                        quantity -= sellQty
                        if (quantity <= QUANTITY_EPSILON) {
                            quantity = 0.0
                            costBasis = 0.0
                        }
                    }
                }
                PortfolioTransactionType.TRANSFER_OUT -> {
                    val outQty = tx.quantity.coerceAtLeast(0.0).coerceAtMost(quantity)
                    if (outQty > QUANTITY_EPSILON && quantity > QUANTITY_EPSILON) {
                        val avgCost = costBasis / quantity
                        costBasis = (costBasis - avgCost * outQty).coerceAtLeast(0.0)
                        quantity -= outQty
                        if (quantity <= QUANTITY_EPSILON) {
                            quantity = 0.0
                            costBasis = 0.0
                        }
                    }
                }
            }
        }

        val hasOpenPosition = quantity > QUANTITY_EPSILON
        val avgBuyPrice = if (hasOpenPosition) costBasis / quantity else 0.0
        val effectiveLivePrice = livePrice?.takeIf { it > 0.0 }
            ?: if (hasOpenPosition) avgBuyPrice else convertedUnitPrice(coinTransactions.last())
        val currentValue = if (hasOpenPosition) quantity * effectiveLivePrice else 0.0
        val unrealizedPnL = if (hasOpenPosition) currentValue - costBasis else 0.0
        val totalPnL = unrealizedPnL + realizedPnL

        val pnLPct = when {
            hasOpenPosition && costBasis > QUANTITY_EPSILON -> (unrealizedPnL / costBasis) * 100.0
            !hasOpenPosition && totalBoughtCapital > QUANTITY_EPSILON -> (realizedPnL / totalBoughtCapital) * 100.0
            else -> 0.0
        }

        val markers = coinTransactions
            .filter { it.type == PortfolioTransactionType.BUY || it.type == PortfolioTransactionType.SELL }
            .map { tx ->
                val txUnitPrice = convertedUnitPrice(tx)
                ChartTradeMarkerVO(
                    transactionId = tx.id,
                    type = tx.type,
                    timestampMillis = tx.timestamp,
                    unitPrice = txUnitPrice,
                    quantityFormatted = "${tx.quantity.formatCryptoQuantity(contentLocale)} $symbol",
                    unitPriceFormatted = txUnitPrice.formatAxisMoney(locale),
                    dateFormatted = tx.timestamp.toFormatDateTime()
                )
            }

        return CoinPortfolioInsightVO(
            coinId = normalizedId,
            symbol = symbol,
            hasOpenPosition = hasOpenPosition,
            quantityFormatted = "${quantity.formatCryptoQuantity(contentLocale)} $symbol",
            averageBuyPriceFormatted = avgBuyPrice.formatAxisMoney(locale),
            currentValueFormatted = currentValue.formatMoney(locale),
            investedCostFormatted = costBasis.formatMoney(locale),
            totalPnLFormatted = totalPnL.formatSignedMoney(locale),
            totalPnLPercentageFormatted = pnLPct.formatPercentage(contentLocale),
            totalPnLTrend = trendFor(totalPnL),
            unrealizedPnLFormatted = unrealizedPnL.formatSignedMoney(locale),
            realizedPnLFormatted = realizedPnL.formatSignedMoney(locale),
            hasRealizedPnL = abs(realizedPnL) > VALUE_EPSILON,
            tradeMarkers = markers,
            rawTotalPnL = totalPnL,
            rawTotalPnLPercentage = pnLPct,
            rawQuantity = quantity
        )
    }

    /**
     * Builds a [CoinPortfolioInsightVO] from executed simulation bot trades
     * (OPEN, PARTIAL_TP1, CLOSED) so the coin detail portfolio block can display
     * live bot positions and realized P&L in the active display currency.
     * Unfilled ARMED/CANCELLED/EXPIRED orders are intentionally excluded.
     */
    fun calculateFromSimTrades(
        coinId: String,
        trades: List<SimulatedTrade>,
        livePriceUsd: Double?,
        locale: Locale = defaultMoneyLocale(),
        targetVsCurrency: String = currentVsCurrency(),
        usdToBrlRate: Double? = null
    ): CoinPortfolioInsightVO? {
        val normalizedId = coinId.trim().lowercase()
        if (normalizedId.isEmpty()) return null

        val executedTrades = trades.filter {
            it.coinId.trim().lowercase() == normalizedId &&
                (it.status.isPositionOpen || it.status == SimTradeStatus.CLOSED)
        }
        if (executedTrades.isEmpty()) return null

        val contentLocale = defaultContentLocale()
        val symbol = executedTrades.firstOrNull { it.coinSymbol.isNotBlank() }
            ?.coinSymbol?.trim()?.uppercase()
            ?: normalizedId.uppercase()

        fun convertUsd(amount: Double): Double =
            resolveConvertedAmount(
                amount = amount,
                storedVsCurrency = "usd",
                targetVsCurrency = targetVsCurrency,
                usdToBrlRate = usdToBrlRate
            ).first

        val openTrades = executedTrades.filter { it.status.isPositionOpen }
        val closedTrades = executedTrades.filter { it.status == SimTradeStatus.CLOSED }

        val totalOpenQty = openTrades.sumOf { it.remainingQuantity.coerceAtLeast(0.0) }
        val hasOpenPosition = totalOpenQty > QUANTITY_EPSILON
        val totalReservedMarginUsd = openTrades.sumOf { it.reservedMarginUsd.coerceAtLeast(0.0) }
        val weightedAvgEntryUsd = if (hasOpenPosition) {
            openTrades.sumOf { it.avgEntryPrice * it.remainingQuantity.coerceAtLeast(0.0) } / totalOpenQty
        } else {
            0.0
        }

        val effectiveLivePriceUsd = livePriceUsd?.takeIf { it.isFinite() && it > 0.0 }
            ?: if (hasOpenPosition) weightedAvgEntryUsd else executedTrades.first().lastObservedPrice

        val unrealizedPnlUsd = if (hasOpenPosition) {
            openTrades.sumOf { it.unrealizedPnlUsd(effectiveLivePriceUsd) }
        } else {
            0.0
        }
        val realizedPnlUsd = executedTrades.sumOf { it.realizedPnlUsd }
        val totalPnlUsd = unrealizedPnlUsd + realizedPnlUsd
        val currentValueUsd = if (hasOpenPosition) {
            (totalReservedMarginUsd + unrealizedPnlUsd).coerceAtLeast(0.0)
        } else {
            0.0
        }
        val totalClosedNotionalUsd = closedTrades.sumOf {
            (it.initialQuantity * it.avgEntryPrice).coerceAtLeast(0.0)
        }

        val pnlPct = when {
            hasOpenPosition && totalReservedMarginUsd > VALUE_EPSILON ->
                (unrealizedPnlUsd / totalReservedMarginUsd) * 100.0
            !hasOpenPosition && totalClosedNotionalUsd > VALUE_EPSILON ->
                (realizedPnlUsd / totalClosedNotionalUsd) * 100.0
            else -> 0.0
        }

        val markers = executedTrades
            .sortedBy { it.enteredAtMillis ?: it.createdAtMillis }
            .mapNotNull { trade ->
                val ts = trade.enteredAtMillis ?: return@mapNotNull null
                val convertedEntry = convertUsd(trade.avgEntryPrice)
                ChartTradeMarkerVO(
                    transactionId = trade.id,
                    type = if (trade.direction == SimTradeDirection.LONG) {
                        PortfolioTransactionType.BUY
                    } else {
                        PortfolioTransactionType.SELL
                    },
                    timestampMillis = ts,
                    unitPrice = convertedEntry,
                    quantityFormatted = "${trade.initialQuantity.formatCryptoQuantity(contentLocale)} $symbol",
                    unitPriceFormatted = convertedEntry.formatAxisMoney(locale),
                    dateFormatted = ts.toFormatDateTime()
                )
            }

        val avgBuyConverted = convertUsd(weightedAvgEntryUsd)
        val currentValueConverted = convertUsd(currentValueUsd)
        val investedCostConverted = convertUsd(totalReservedMarginUsd)
        val unrealizedConverted = convertUsd(unrealizedPnlUsd)
        val realizedConverted = convertUsd(realizedPnlUsd)
        val totalConverted = convertUsd(totalPnlUsd)

        return CoinPortfolioInsightVO(
            coinId = normalizedId,
            symbol = symbol,
            hasOpenPosition = hasOpenPosition,
            quantityFormatted = "${totalOpenQty.formatCryptoQuantity(contentLocale)} $symbol",
            averageBuyPriceFormatted = avgBuyConverted.formatAxisMoney(locale),
            currentValueFormatted = currentValueConverted.formatMoney(locale),
            investedCostFormatted = investedCostConverted.formatMoney(locale),
            totalPnLFormatted = totalConverted.formatSignedMoney(locale),
            totalPnLPercentageFormatted = pnlPct.formatPercentage(contentLocale),
            totalPnLTrend = trendFor(totalConverted),
            unrealizedPnLFormatted = unrealizedConverted.formatSignedMoney(locale),
            realizedPnLFormatted = realizedConverted.formatSignedMoney(locale),
            hasRealizedPnL = abs(realizedConverted) > VALUE_EPSILON,
            tradeMarkers = markers,
            rawTotalPnL = totalConverted,
            rawTotalPnLPercentage = pnlPct,
            rawQuantity = totalOpenQty
        )
    }

    private fun Double.formatSignedMoney(locale: Locale): String = when {
        this > VALUE_EPSILON -> "+${this.formatMoney(locale)}"
        this < -VALUE_EPSILON -> "-${abs(this).formatMoney(locale)}"
        else -> 0.0.formatMoney(locale)
    }

    private fun trendFor(value: Double): TrendColor = when {
        value > VALUE_EPSILON -> TrendColor.UP
        value < -VALUE_EPSILON -> TrendColor.DOWN
        else -> TrendColor.FLAT
    }
}
