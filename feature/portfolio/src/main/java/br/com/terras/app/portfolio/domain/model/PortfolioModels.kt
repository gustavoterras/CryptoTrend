package br.com.terras.app.portfolio.domain.model

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import br.com.terras.app.cryptotrend.core.dsm.R
import br.com.terras.app.dsm.ui.component.TrendColor
import br.com.terras.app.database.portfolio.PortfolioTransactionType

@Immutable
data class PortfolioMarketQuote(
    val id: String,
    val symbol: String,
    val name: String,
    val imageUrl: String,
    val currentPrice: Double,
    val priceChangePercentage24h: Double,
    val sparklineIn7dPrices: List<Double> = emptyList(),
    val sparklineFetchedAtMillis: Long = 0L
) {
    /**
     * Reconstructs a timestamped 7-day hourly price series from CoinGecko's `sparkline_in_7d`
     * array bundled inside the batch `/coins/markets` response, avoiding per-coin `/market_chart`
     * calls for 1D and 7D portfolio evolution charts.
     */
    fun toSparklineSeries(fallbackNowMillis: Long = System.currentTimeMillis()): List<Pair<Long, Double>> {
        val validPrices = sparklineIn7dPrices.filter { it.isFinite() && it >= 0.0 }
        if (validPrices.size < 2) return emptyList()
        val endMillis = sparklineFetchedAtMillis.takeIf { it > 0L } ?: fallbackNowMillis
        val spanMillis = SEVEN_DAYS_MILLIS
        val stepMillis = spanMillis.toDouble() / (validPrices.size - 1).toDouble()
        val startMillis = (endMillis - spanMillis).coerceAtLeast(0L)
        return validPrices.mapIndexed { idx, price ->
            val ts = if (idx == validPrices.lastIndex) {
                endMillis
            } else {
                startMillis + (stepMillis * idx).toLong()
            }
            ts to price
        }
    }

    private companion object {
        private const val SEVEN_DAYS_MILLIS = 7L * 86_400_000L
    }
}

@Immutable
data class SelectableCoinVO(
    val id: String,
    val symbol: String,
    val name: String,
    val imageUrl: String,
    val currentPrice: Double? = null
)

@Immutable
data class PortfolioSummaryVO(
    val totalValue: Double,
    val totalInvested: Double,
    val unrealizedPnLValue: Double,
    val unrealizedPnLPercentage: Double,
    val realizedPnLValue: Double,
    val totalPnLValue: Double,
    val change24hValue: Double,
    val change24hPercentage: Double,
    val assetCount: Int,
    val totalValueFormatted: String,
    val totalInvestedFormatted: String,
    val totalPnLFormatted: String,
    val unrealizedPnLFormatted: String,
    val unrealizedPnLPercentageFormatted: String,
    val realizedPnLFormatted: String,
    val change24hValueFormatted: String,
    val change24hPercentageFormatted: String,
    val totalPnLTrend: TrendColor,
    val unrealizedPnLTrend: TrendColor,
    val realizedPnLTrend: TrendColor,
    val change24hTrend: TrendColor
)

@Immutable
data class PortfolioHoldingVO(
    val coinId: String,
    val symbol: String,
    val name: String,
    val imageUrl: String,
    val quantity: Double,
    val averageBuyPrice: Double,
    val currentPrice: Double,
    val hasLiveQuote: Boolean,
    val investedCost: Double,
    val currentValue: Double,
    val unrealizedPnLValue: Double,
    val unrealizedPnLPercentage: Double,
    val realizedPnLValue: Double,
    val change24hPercentage: Double,
    val allocationPercentage: Double,
    val quantityFormatted: String,
    val averageBuyPriceFormatted: String,
    val currentPriceFormatted: String,
    val currentValueFormatted: String,
    val unrealizedPnLFormatted: String,
    val unrealizedPnLPercentageFormatted: String,
    val change24hFormatted: String,
    val allocationPercentageFormatted: String,
    val unrealizedTrend: TrendColor,
    val change24hTrend: TrendColor
)

@Immutable
data class PortfolioTransactionVO(
    val id: Long,
    val coinId: String,
    val coinSymbol: String,
    val coinName: String,
    val coinImageUrl: String,
    val type: PortfolioTransactionType,
    val quantity: Double,
    val unitPrice: Double,
    val totalValue: Double,
    val timestamp: Long,
    val note: String,
    val dateFormatted: String,
    val quantityFormatted: String,
    val unitPriceFormatted: String,
    val totalValueFormatted: String
)

@Immutable
data class PortfolioSnapshot(
    val summary: PortfolioSummaryVO,
    val holdings: List<PortfolioHoldingVO>,
    val transactions: List<PortfolioTransactionVO>,
    val availableQuantitiesByCoin: Map<String, Double>,
    val hasTransactions: Boolean
)

enum class PortfolioEvolutionPeriod(
    val label: String,
    val days: Int,
    @StringRes val labelRes: Int? = null
) {
    DAY("1D", 1),
    WEEK("7D", 7),
    MONTH("30D", 30),
    THREE_MONTHS("90D", 90),
    ALL("Tudo", 365, R.string.portfolio_evolution_period_all)
}

@Immutable
data class PortfolioEvolutionPointVO(
    val timestampMillis: Long,
    val portfolioValue: Double,
    val investedCapital: Double,
    val netProfit: Double,
    val axisLabel: String,
    val fullDateLabel: String
)

@Immutable
data class PortfolioPeriodMoverVO(
    val coinId: String,
    val symbol: String,
    val name: String,
    val imageUrl: String,
    val periodPnLValue: Double,
    val periodReturnPercentage: Double,
    val periodPnLValueFormatted: String,
    val periodReturnPercentageFormatted: String,
    val trend: TrendColor
)

@Immutable
data class PortfolioEvolutionVO(
    val period: PortfolioEvolutionPeriod,
    val points: List<PortfolioEvolutionPointVO>,
    val currentValue: Double,
    val investedCapital: Double,
    val periodChangeValue: Double,
    val periodChangePercentage: Double,
    val trend: TrendColor,
    val currentValueFormatted: String,
    val investedCapitalFormatted: String,
    val periodChangeValueFormatted: String,
    val periodChangePercentageFormatted: String,
    val topGainers: List<PortfolioPeriodMoverVO> = emptyList(),
    val topLosers: List<PortfolioPeriodMoverVO> = emptyList()
)

@Immutable
sealed interface PortfolioEvolutionState {
    data object Loading : PortfolioEvolutionState
    @Immutable
    data class Ready(val chart: PortfolioEvolutionVO) : PortfolioEvolutionState
    data object Error : PortfolioEvolutionState
}
