package br.com.terras.app.cryptotrend.widget.data

import br.com.terras.app.common.resolveConvertedAmount
import br.com.terras.app.cryptotrend.widget.model.WidgetAllocationSlice
import br.com.terras.app.cryptotrend.widget.model.WidgetCoinSnapshot
import br.com.terras.app.cryptotrend.widget.model.WidgetDefaults
import br.com.terras.app.cryptotrend.widget.model.WidgetInstanceConfig
import br.com.terras.app.cryptotrend.widget.model.WidgetPortfolioSummary
import br.com.terras.app.cryptotrend.widget.model.WidgetSortOrder
import br.com.terras.app.cryptotrend.widget.model.WidgetType
import br.com.terras.app.database.portfolio.PortfolioTransactionRecord
import br.com.terras.app.database.portfolio.PortfolioTransactionType
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale
import kotlin.math.abs

/**
 * Pure, framework-free domain helpers for home screen widget aggregation, batching,
 * sorting, formatting, and state cleanup.
 */
object WidgetDomainLogic {

    private const val QUANTITY_EPSILON = 1e-10

    fun normalizeCoinId(raw: String): String = raw.trim().lowercase(Locale.US)

    /**
     * Collects a deduplicated, normalized set of CoinGecko IDs required by all installed
     * widget instances so the background worker issues a single consolidated batch call.
     */
    fun collectUniqueBatchCoinIds(
        activeConfigs: List<WidgetInstanceConfig>,
        hasPortfolioWidget: Boolean,
        hasFavoritesWidget: Boolean,
        favoriteIds: List<String>,
        portfolioHoldingCoinIds: List<String>,
        simBotCoinIds: List<String>
    ): List<String> {
        val unique = LinkedHashSet<String>()
        if (hasFavoritesWidget) {
            favoriteIds.map(::normalizeCoinId).filter { it.isNotEmpty() }.forEach(unique::add)
        }
        if (hasPortfolioWidget) {
            portfolioHoldingCoinIds.map(::normalizeCoinId).filter { it.isNotEmpty() }.forEach(unique::add)
        }
        activeConfigs.forEach { config ->
            if (config.widgetType == WidgetType.SINGLE_COIN) {
                val id = config.selectedCoinId?.let(::normalizeCoinId)
                    ?.takeIf { it.isNotEmpty() }
                    ?: WidgetDefaults.DEFAULT_SINGLE_COIN_ID
                unique.add(id)
            }
        }
        simBotCoinIds.map(::normalizeCoinId).filter { it.isNotEmpty() }.forEach(unique::add)
        return unique.toList()
    }

    /**
     * Computes net positive holdings by coinId from chronological portfolio transactions.
     */
    fun computeOpenQuantities(
        transactions: List<PortfolioTransactionRecord>
    ): Map<String, HoldingMeta> {
        val chronological = transactions.sortedWith(
            compareBy<PortfolioTransactionRecord> { it.timestamp }.thenBy { it.id }
        )
        val result = LinkedHashMap<String, HoldingMeta>()
        chronological.forEach { tx ->
            val id = normalizeCoinId(tx.coinId)
            if (id.isEmpty()) return@forEach
            val existing = result[id] ?: HoldingMeta(
                coinId = id,
                symbol = tx.coinSymbol.trim().uppercase(Locale.US),
                name = tx.coinName.trim(),
                imageUrl = tx.coinImageUrl.trim(),
                quantity = 0.0
            )
            val nextSymbol = tx.coinSymbol.trim().uppercase(Locale.US).ifEmpty { existing.symbol }
            val nextName = tx.coinName.trim().ifEmpty { existing.name }
            val nextImage = tx.coinImageUrl.trim().ifEmpty { existing.imageUrl }
            val nextQty = when (tx.type) {
                PortfolioTransactionType.BUY,
                PortfolioTransactionType.TRANSFER_IN -> existing.quantity + tx.quantity.coerceAtLeast(0.0)
                PortfolioTransactionType.SELL,
                PortfolioTransactionType.TRANSFER_OUT -> (existing.quantity - tx.quantity.coerceAtLeast(0.0)).coerceAtLeast(0.0)
            }
            result[id] = existing.copy(
                symbol = nextSymbol,
                name = nextName,
                imageUrl = nextImage,
                quantity = nextQty
            )
        }
        return result.filterValues { it.quantity > QUANTITY_EPSILON }
    }

    /**
     * Builds the compact portfolio summary used by the Portfolio widget, including
     * total value, 24h delta value and percentage, top 3 allocation slices, and weighted 7d curve.
     */
    fun buildPortfolioSummary(
        transactions: List<PortfolioTransactionRecord>,
        coinsById: Map<String, WidgetCoinSnapshot>,
        targetCurrency: String = "usd",
        usdToBrlRate: Double? = null
    ): WidgetPortfolioSummary {
        if (transactions.isEmpty()) {
            return WidgetPortfolioSummary(hasTransactions = false)
        }
        val holdings = computeOpenQuantities(transactions)
        if (holdings.isEmpty()) {
            return WidgetPortfolioSummary(hasTransactions = true)
        }

        val normalizedById = coinsById.entries.associate { (k, v) -> normalizeCoinId(k) to v }
        val valuedHoldings = mutableListOf<Triple<HoldingMeta, Double, WidgetCoinSnapshot?>>()
        var totalValue = 0.0
        var totalPrev24hValue = 0.0

        holdings.values.forEach { holding ->
            val quote = normalizedById[holding.coinId]
            val unitPrice = quote?.price?.takeIf { it.isFinite() && it >= 0.0 }
                ?: fallbackUnitPriceFromTransactions(transactions, holding.coinId, targetCurrency, usdToBrlRate)
            val currentVal = holding.quantity * unitPrice
            if (currentVal > 0.0) {
                valuedHoldings.add(Triple(holding, currentVal, quote))
                totalValue += currentVal
                val pct24h = quote?.change24h?.takeIf { it.isFinite() }
                val prevVal = if (pct24h != null && pct24h > -99.9) {
                    currentVal / (1.0 + pct24h / 100.0)
                } else {
                    currentVal
                }
                totalPrev24hValue += prevVal
            }
        }

        if (totalValue <= 0.0) {
            return WidgetPortfolioSummary(hasTransactions = true)
        }

        val deltaValue = totalValue - totalPrev24hValue
        val deltaPercent = if (totalPrev24hValue > 0.0) {
            (deltaValue / totalPrev24hValue) * 100.0
        } else {
            null
        }

        val topAllocations = valuedHoldings
            .sortedByDescending { it.second }
            .take(3)
            .map { (holding, value, quote) ->
                WidgetAllocationSlice(
                    coinId = holding.coinId,
                    symbol = quote?.symbol?.uppercase(Locale.US)?.ifBlank { holding.symbol } ?: holding.symbol,
                    value = value,
                    sharePercent = (value / totalValue) * 100.0
                )
            }

        val sparkline = buildWeightedSparkline(valuedHoldings)

        return WidgetPortfolioSummary(
            totalValue = totalValue,
            change24hValue = deltaValue,
            change24hPercent = deltaPercent,
            hasTransactions = true,
            topAllocations = topAllocations,
            sparkline7d = sparkline
        )
    }

    private fun fallbackUnitPriceFromTransactions(
        transactions: List<PortfolioTransactionRecord>,
        coinId: String,
        targetCurrency: String,
        usdToBrlRate: Double?
    ): Double {
        val lastTx = transactions
            .filter { normalizeCoinId(it.coinId) == coinId && it.unitPrice > 0.0 }
            .maxByOrNull { it.timestamp }
            ?: return 0.0
        return resolveConvertedAmount(
            amount = lastTx.unitPrice,
            storedVsCurrency = lastTx.vsCurrency,
            targetVsCurrency = targetCurrency,
            usdToBrlRate = usdToBrlRate
        ).first.coerceAtLeast(0.0)
    }

    private fun buildWeightedSparkline(
        valuedHoldings: List<Triple<HoldingMeta, Double, WidgetCoinSnapshot?>>
    ): List<Double> {
        val seriesWithQty = valuedHoldings.mapNotNull { (holding, _, quote) ->
            val raw = quote?.sparkline7d?.takeIf { it.size >= 2 } ?: return@mapNotNull null
            holding.quantity to downsample(raw, WidgetDefaults.MAX_SPARKLINE_POINTS)
        }
        if (seriesWithQty.isEmpty()) return emptyList()
        val length = seriesWithQty.minOf { it.second.size }
        if (length < 2) return emptyList()
        return List(length) { idx ->
            seriesWithQty.sumOf { (qty, points) -> qty * points[idx] }
        }
    }

    fun sortFavoriteCoins(
        favoriteIds: List<String>,
        coinsById: Map<String, WidgetCoinSnapshot>,
        sortOrder: WidgetSortOrder
    ): List<WidgetCoinSnapshot> {
        val normalizedMap = coinsById.entries.associate { (k, v) -> normalizeCoinId(k) to v }
        val ordered = favoriteIds
            .map(::normalizeCoinId)
            .distinct()
            .mapNotNull { normalizedMap[it] }

        return when (sortOrder) {
            WidgetSortOrder.RECENT -> ordered
            WidgetSortOrder.CHANGE_DESC -> ordered.sortedByDescending { it.change24h ?: Double.NEGATIVE_INFINITY }
            WidgetSortOrder.CHANGE_ASC -> ordered.sortedBy { it.change24h ?: Double.POSITIVE_INFINITY }
            WidgetSortOrder.PRICE_DESC -> ordered.sortedByDescending { it.price }
        }
    }

    fun downsample(values: List<Double>, maxPoints: Int = WidgetDefaults.MAX_SPARKLINE_POINTS): List<Double> {
        val clean = values.filter { it.isFinite() }
        if (clean.size <= maxPoints || maxPoints < 2) return clean
        val step = (clean.size - 1).toDouble() / (maxPoints - 1).toDouble()
        return List(maxPoints) { i ->
            val idx = (i * step).toInt().coerceIn(0, clean.lastIndex)
            clean[idx]
        }
    }

    fun removeDeletedConfigs(
        configs: Map<Int, WidgetInstanceConfig>,
        deletedIds: IntArray
    ): Map<Int, WidgetInstanceConfig> {
        if (deletedIds.isEmpty()) return configs
        val toRemove = deletedIds.toSet()
        return configs.filterKeys { it !in toRemove }
    }

    fun shouldCancelPeriodicWork(activeWidgetCount: Int): Boolean = activeWidgetCount <= 0

    fun formatCurrency(value: Double, currencyCode: String, compact: Boolean = false): String {
        val safe = if (value.isFinite()) value else 0.0
        val code = currencyCode.trim().uppercase(Locale.US).ifEmpty { "USD" }
        val locale = if (code == "BRL") Locale("pt", "BR") else Locale.US
        if (compact && abs(safe) >= 1000.0) {
            val symbol = if (code == "BRL") "R$" else "$"
            val sign = if (safe < 0) "-" else ""
            val absVal = abs(safe)
            return when {
                absVal >= 1_000_000_000.0 -> String.format(locale, "%s%s%.2fB", sign, symbol, absVal / 1_000_000_000.0)
                absVal >= 1_000_000.0 -> String.format(locale, "%s%s%.2fM", sign, symbol, absVal / 1_000_000.0)
                else -> String.format(locale, "%s%s%.1fk", sign, symbol, absVal / 1_000.0)
            }
        }
        val format = NumberFormat.getCurrencyInstance(locale)
        runCatching { format.currency = Currency.getInstance(code) }
        val absVal = abs(safe)
        when {
            absVal == 0.0 -> {
                format.minimumFractionDigits = 2
                format.maximumFractionDigits = 2
            }
            absVal < 0.01 -> {
                format.minimumFractionDigits = 4
                format.maximumFractionDigits = 6
            }
            absVal < 1.0 -> {
                format.minimumFractionDigits = 3
                format.maximumFractionDigits = 4
            }
            absVal >= 10_000.0 -> {
                format.minimumFractionDigits = 0
                format.maximumFractionDigits = 0
            }
            else -> {
                format.minimumFractionDigits = 2
                format.maximumFractionDigits = 2
            }
        }
        return format.format(safe)
    }

    fun formatSignedCurrency(value: Double, currencyCode: String): String {
        val safe = if (value.isFinite()) value else 0.0
        val prefix = if (safe >= 0.0) "+" else "-"
        return "$prefix${formatCurrency(abs(safe), currencyCode)}"
    }

    fun formatSignedPercent(value: Double?): String {
        if (value == null || !value.isFinite()) return "—"
        val prefix = if (value >= 0.0) "+" else ""
        return String.format(Locale.US, "%s%.2f%%", prefix, value)
    }

    fun formatElapsedDuration(startedAtMillis: Long?, nowMillis: Long): String {
        if (startedAtMillis == null || startedAtMillis <= 0L) return "00:00"
        val elapsedSeconds = ((nowMillis - startedAtMillis).coerceAtLeast(0L)) / 1000L
        val hours = elapsedSeconds / 3600L
        val minutes = (elapsedSeconds % 3600L) / 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%02d:%02d", hours, minutes)
        } else {
            val seconds = elapsedSeconds % 60L
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    fun formatTimeOfDay(millis: Long): String {
        if (millis <= 0L) return "--:--"
        val cal = java.util.Calendar.getInstance().apply { timeInMillis = millis }
        return String.format(
            Locale.US,
            "%02d:%02d",
            cal.get(java.util.Calendar.HOUR_OF_DAY),
            cal.get(java.util.Calendar.MINUTE)
        )
    }

    data class HoldingMeta(
        val coinId: String,
        val symbol: String,
        val name: String,
        val imageUrl: String,
        val quantity: Double
    )
}
