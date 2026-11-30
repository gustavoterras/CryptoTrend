package br.com.terras.app.portfolio.domain

import br.com.terras.app.common.formatMoney
import br.com.terras.app.common.formatPercentage
import br.com.terras.app.common.toChartAxisTime
import br.com.terras.app.common.toChartDay
import br.com.terras.app.common.toChartHour
import br.com.terras.app.database.portfolio.PortfolioTransactionRecord
import br.com.terras.app.database.portfolio.PortfolioTransactionType
import br.com.terras.app.dsm.ui.component.TrendColor
import br.com.terras.app.portfolio.domain.model.PortfolioEvolutionPeriod
import br.com.terras.app.portfolio.domain.model.PortfolioEvolutionPointVO
import br.com.terras.app.portfolio.domain.model.PortfolioEvolutionVO
import br.com.terras.app.portfolio.domain.model.PortfolioMarketQuote
import java.time.ZoneId
import java.util.Locale
import javax.inject.Inject
import kotlin.math.abs

class PortfolioEvolutionCalculator @Inject constructor() {

    private data class HoldingState(
        var quantity: Double = 0.0,
        var costBasis: Double = 0.0,
        var lastTxPrice: Double = 0.0
    )

    companion object {
        private const val MILLIS_PER_DAY = 86_400_000L
        private const val DEFAULT_SAMPLE_COUNT = 56
        private const val QUANTITY_EPSILON = 1e-10
        private const val DISPLAY_VALUE_EPSILON = 0.005
    }

    fun calculate(
        transactions: List<PortfolioTransactionRecord>,
        priceSeriesByCoin: Map<String, List<Pair<Long, Double>>>,
        quotes: Map<String, PortfolioMarketQuote>,
        period: PortfolioEvolutionPeriod,
        nowMillis: Long = System.currentTimeMillis(),
        sampleCount: Int = DEFAULT_SAMPLE_COUNT,
        locale: Locale = Locale.getDefault(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): PortfolioEvolutionVO {
        val chronological = transactions.sortedWith(
            compareBy<PortfolioTransactionRecord> { it.timestamp }.thenBy { it.id }
        )

        val effectiveCount = sampleCount.coerceAtLeast(2)
        val startMillis: Long
        val spanHours: Long
        if (period == PortfolioEvolutionPeriod.ALL && chronological.isNotEmpty()) {
            val earliestTxMillis = chronological.first().timestamp.coerceAtMost(nowMillis)
            val activeSpan = (nowMillis - earliestTxMillis).coerceAtLeast(3_600_000L)
            val leadInMillis = (activeSpan / effectiveCount).coerceAtLeast(1L)
            startMillis = (earliestTxMillis - leadInMillis).coerceAtLeast(0L)
            spanHours = ((nowMillis - startMillis).coerceAtLeast(1L) / 3_600_000L).coerceAtLeast(1L)
        } else {
            val spanMillis = period.days.toLong() * MILLIS_PER_DAY
            startMillis = (nowMillis - spanMillis).coerceAtLeast(0L)
            spanHours = period.days * 24L
        }
        val stepMillis = (nowMillis - startMillis).coerceAtLeast(1L).toDouble() / (effectiveCount - 1)

        val timestamps = List(effectiveCount) { idx ->
            if (idx == effectiveCount - 1) nowMillis else startMillis + (stepMillis * idx).toLong()
        }

        val normalizedSeries = priceSeriesByCoin.mapKeys { it.key.trim().lowercase() }
            .mapValues { (_, list) -> list.sortedBy { it.first } }

        val holdings = linkedMapOf<String, HoldingState>()
        var txCursor = 0

        val points = timestamps.mapIndexed { idx, sampleTs ->
            while (txCursor < chronological.size && chronological[txCursor].timestamp <= sampleTs) {
                applyTransaction(chronological[txCursor], holdings)
                txCursor++
            }

            var portfolioValue = 0.0
            var investedCapital = 0.0

            holdings.forEach { (coinId, state) ->
                if (state.quantity > QUANTITY_EPSILON) {
                    val avgBuyPrice = state.costBasis / state.quantity
                    val priceAtSample = if (idx == timestamps.lastIndex) {
                        quotes[coinId]?.currentPrice
                            ?: interpolatePrice(normalizedSeries[coinId], sampleTs)
                            ?: avgBuyPrice
                    } else {
                        interpolatePrice(normalizedSeries[coinId], sampleTs)
                            ?: quotes[coinId]?.currentPrice
                            ?: state.lastTxPrice.takeIf { it > 0.0 }
                            ?: avgBuyPrice
                    }
                    portfolioValue += state.quantity * priceAtSample
                    investedCapital += state.costBasis
                }
            }

            val axisLabel = sampleTs.toChartAxisTime(spanHours = spanHours, zoneId = zoneId)
            val fullDateLabel = if (spanHours <= 48L) {
                "${sampleTs.toChartDay(zoneId)} ${sampleTs.toChartHour(zoneId)}"
            } else {
                sampleTs.toChartDay(zoneId)
            }

            PortfolioEvolutionPointVO(
                timestampMillis = sampleTs,
                portfolioValue = portfolioValue,
                investedCapital = investedCapital,
                netProfit = portfolioValue - investedCapital,
                axisLabel = axisLabel,
                fullDateLabel = fullDateLabel
            )
        }

        val firstPoint = points.first()
        val lastPoint = points.last()

        val periodChangeValue: Double
        val periodChangePercentage: Double
        if (period != PortfolioEvolutionPeriod.ALL &&
            firstPoint.portfolioValue > DISPLAY_VALUE_EPSILON &&
            firstPoint.investedCapital > DISPLAY_VALUE_EPSILON
        ) {
            // Isolate market performance over the period so new deposits don't look like artificial profits
            periodChangeValue = lastPoint.netProfit - firstPoint.netProfit
            periodChangePercentage = (periodChangeValue / firstPoint.portfolioValue) * 100.0
        } else {
            // Portfolio started during this period (or ALL): compare current equity vs invested capital
            periodChangeValue = lastPoint.netProfit
            periodChangePercentage = if (lastPoint.investedCapital > DISPLAY_VALUE_EPSILON) {
                (periodChangeValue / lastPoint.investedCapital) * 100.0
            } else {
                0.0
            }
        }

        val trend = when {
            periodChangeValue > DISPLAY_VALUE_EPSILON -> TrendColor.UP
            periodChangeValue < -DISPLAY_VALUE_EPSILON -> TrendColor.DOWN
            else -> TrendColor.FLAT
        }

        return PortfolioEvolutionVO(
            period = period,
            points = points,
            currentValue = lastPoint.portfolioValue,
            investedCapital = lastPoint.investedCapital,
            periodChangeValue = periodChangeValue,
            periodChangePercentage = periodChangePercentage,
            trend = trend,
            currentValueFormatted = lastPoint.portfolioValue.formatMoney(locale),
            investedCapitalFormatted = lastPoint.investedCapital.formatMoney(locale),
            periodChangeValueFormatted = periodChangeValue.formatSignedMoney(locale),
            periodChangePercentageFormatted = periodChangePercentage.formatPercentage(locale)
        )
    }

    private fun applyTransaction(
        tx: PortfolioTransactionRecord,
        holdings: MutableMap<String, HoldingState>
    ) {
        val coinId = tx.coinId.trim().lowercase()
        if (coinId.isEmpty()) return
        val state = holdings.getOrPut(coinId) { HoldingState() }
        when (tx.type) {
            PortfolioTransactionType.BUY,
            PortfolioTransactionType.TRANSFER_IN -> {
                val qty = tx.quantity.coerceAtLeast(0.0)
                val unitPrice = tx.unitPrice.coerceAtLeast(0.0)
                state.quantity += qty
                state.costBasis += qty * unitPrice
                if (unitPrice > 0.0) state.lastTxPrice = unitPrice
            }
            PortfolioTransactionType.SELL,
            PortfolioTransactionType.TRANSFER_OUT -> {
                val outQty = tx.quantity.coerceAtLeast(0.0).coerceAtMost(state.quantity)
                if (outQty > QUANTITY_EPSILON && state.quantity > QUANTITY_EPSILON) {
                    val avgCost = state.costBasis / state.quantity
                    val refPrice = tx.unitPrice.coerceAtLeast(0.0)
                    state.costBasis = (state.costBasis - avgCost * outQty).coerceAtLeast(0.0)
                    state.quantity -= outQty
                    if (refPrice > 0.0) state.lastTxPrice = refPrice
                    if (state.quantity <= QUANTITY_EPSILON) {
                        state.quantity = 0.0
                        state.costBasis = 0.0
                    }
                }
            }
        }
    }

    private fun interpolatePrice(
        series: List<Pair<Long, Double>>?,
        targetTimestamp: Long
    ): Double? {
        if (series.isNullOrEmpty()) return null
        if (targetTimestamp <= series.first().first) return series.first().second
        if (targetTimestamp >= series.last().first) return series.last().second

        var lo = 0
        var hi = series.lastIndex
        while (lo + 1 < hi) {
            val mid = (lo + hi) ushr 1
            if (series[mid].first <= targetTimestamp) lo = mid else hi = mid
        }

        val (t0, p0) = series[lo]
        val (t1, p1) = series[hi]
        val span = t1 - t0
        if (span <= 0L) return p0
        val fraction = ((targetTimestamp - t0).toDouble() / span.toDouble()).coerceIn(0.0, 1.0)
        return p0 + (p1 - p0) * fraction
    }

    private fun Double.formatSignedMoney(locale: Locale): String = when {
        this > DISPLAY_VALUE_EPSILON -> "+${this.formatMoney(locale)}"
        this < -DISPLAY_VALUE_EPSILON -> "-${abs(this).formatMoney(locale)}"
        else -> 0.0.formatMoney(locale)
    }
}
