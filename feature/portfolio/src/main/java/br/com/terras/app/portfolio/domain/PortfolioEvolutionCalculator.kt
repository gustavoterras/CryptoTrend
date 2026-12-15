package br.com.terras.app.portfolio.domain

import br.com.terras.app.common.currentVsCurrency
import br.com.terras.app.common.defaultContentLocale
import br.com.terras.app.common.defaultMoneyLocale
import br.com.terras.app.common.formatMoney
import br.com.terras.app.common.formatPercentage
import br.com.terras.app.common.resolveConvertedAmount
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
import br.com.terras.app.portfolio.domain.model.PortfolioPeriodMoverVO
import java.time.ZoneId
import java.util.Locale
import javax.inject.Inject
import kotlin.math.abs

class PortfolioEvolutionCalculator @Inject constructor() {

    private data class HoldingState(
        var quantity: Double = 0.0,
        var costBasis: Double = 0.0,
        var realizedPnL: Double = 0.0,
        var totalInflows: Double = 0.0,
        var periodInflows: Double = 0.0,
        var lastTxPrice: Double = 0.0,
        var symbol: String = "",
        var name: String = "",
        var imageUrl: String = ""
    )

    private data class CoinPeriodBaseline(
        val equity: Double,
        val totalNetProfit: Double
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
        locale: Locale = defaultMoneyLocale(),
        zoneId: ZoneId = ZoneId.systemDefault(),
        targetVsCurrency: String = currentVsCurrency(),
        usdToBrlRate: Double? = null
    ): PortfolioEvolutionVO {
        val contentLocale = defaultContentLocale()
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
            .mapValues { (_, list) -> if (isSortedByTimestamp(list)) list else list.sortedBy { it.first } }
        val normalizedQuotes = quotes.mapKeys { it.key.trim().lowercase() }

        val holdings = linkedMapOf<String, HoldingState>()
        val startBaselines = mutableMapOf<String, CoinPeriodBaseline>()
        val activeCoinIdsInPeriod = linkedSetOf<String>()
        var txCursor = 0

        val points = timestamps.mapIndexed { idx, sampleTs ->
            val isInsidePeriodAfterStart = idx > 0
            while (txCursor < chronological.size && chronological[txCursor].timestamp <= sampleTs) {
                val tx = chronological[txCursor]
                applyTransaction(
                    tx = tx,
                    holdings = holdings,
                    trackPeriodInflow = isInsidePeriodAfterStart,
                    targetVsCurrency = targetVsCurrency,
                    usdToBrlRate = usdToBrlRate
                )
                if (isInsidePeriodAfterStart) {
                    val cid = tx.coinId.trim().lowercase()
                    if (cid.isNotEmpty()) activeCoinIdsInPeriod.add(cid)
                }
                txCursor++
            }

            var portfolioValue = 0.0
            var investedCapital = 0.0

            holdings.forEach { (coinId, state) ->
                if (state.quantity > QUANTITY_EPSILON) {
                    activeCoinIdsInPeriod.add(coinId)
                    val avgBuyPrice = state.costBasis / state.quantity
                    val priceAtSample = resolvePriceAtSample(
                        coinId = coinId,
                        sampleTs = sampleTs,
                        isLastSample = idx == timestamps.lastIndex,
                        avgBuyPrice = avgBuyPrice,
                        lastTxPrice = state.lastTxPrice,
                        normalizedSeries = normalizedSeries,
                        normalizedQuotes = normalizedQuotes
                    )
                    val equity = state.quantity * priceAtSample
                    portfolioValue += equity
                    investedCapital += state.costBasis

                    if (idx == 0) {
                        val unrealized = equity - state.costBasis
                        startBaselines[coinId] = CoinPeriodBaseline(
                            equity = equity,
                            totalNetProfit = unrealized + state.realizedPnL
                        )
                    }
                } else if (idx == 0) {
                    startBaselines[coinId] = CoinPeriodBaseline(
                        equity = 0.0,
                        totalNetProfit = state.realizedPnL
                    )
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

        val (topGainers, topLosers) = computePeriodMovers(
            holdings = holdings,
            activeCoinIdsInPeriod = activeCoinIdsInPeriod,
            startBaselines = startBaselines,
            normalizedSeries = normalizedSeries,
            normalizedQuotes = normalizedQuotes,
            period = period,
            nowMillis = nowMillis,
            locale = locale,
            contentLocale = contentLocale
        )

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
            periodChangePercentageFormatted = periodChangePercentage.formatPercentage(contentLocale),
            topGainers = topGainers,
            topLosers = topLosers
        )
    }

    private fun resolvePriceAtSample(
        coinId: String,
        sampleTs: Long,
        isLastSample: Boolean,
        avgBuyPrice: Double,
        lastTxPrice: Double,
        normalizedSeries: Map<String, List<Pair<Long, Double>>>,
        normalizedQuotes: Map<String, PortfolioMarketQuote>
    ): Double {
        return if (isLastSample) {
            normalizedQuotes[coinId]?.currentPrice
                ?: interpolatePrice(normalizedSeries[coinId], sampleTs)
                ?: avgBuyPrice
        } else {
            interpolatePrice(normalizedSeries[coinId], sampleTs)
                ?: normalizedQuotes[coinId]?.currentPrice
                ?: lastTxPrice.takeIf { it > 0.0 }
                ?: avgBuyPrice
        }
    }

    private fun computePeriodMovers(
        holdings: Map<String, HoldingState>,
        activeCoinIdsInPeriod: Set<String>,
        startBaselines: Map<String, CoinPeriodBaseline>,
        normalizedSeries: Map<String, List<Pair<Long, Double>>>,
        normalizedQuotes: Map<String, PortfolioMarketQuote>,
        period: PortfolioEvolutionPeriod,
        nowMillis: Long,
        locale: Locale,
        contentLocale: Locale
    ): Pair<List<PortfolioPeriodMoverVO>, List<PortfolioPeriodMoverVO>> {
        val candidateIds = if (period == PortfolioEvolutionPeriod.ALL) {
            holdings.keys
        } else {
            activeCoinIdsInPeriod
        }

        val movers = candidateIds.mapNotNull { coinId ->
            val state = holdings[coinId] ?: return@mapNotNull null
            val quote = normalizedQuotes[coinId]

            val endEquity = if (state.quantity > QUANTITY_EPSILON) {
                val avgBuyPrice = state.costBasis / state.quantity
                val endPrice = resolvePriceAtSample(
                    coinId = coinId,
                    sampleTs = nowMillis,
                    isLastSample = true,
                    avgBuyPrice = avgBuyPrice,
                    lastTxPrice = state.lastTxPrice,
                    normalizedSeries = normalizedSeries,
                    normalizedQuotes = normalizedQuotes
                )
                state.quantity * endPrice
            } else {
                0.0
            }

            val endUnrealized = if (state.quantity > QUANTITY_EPSILON) {
                endEquity - state.costBasis
            } else {
                0.0
            }
            val endTotalNetProfit = endUnrealized + state.realizedPnL

            val periodPnLValue: Double
            val capitalBase: Double
            if (period == PortfolioEvolutionPeriod.ALL) {
                periodPnLValue = endTotalNetProfit
                capitalBase = state.totalInflows.takeIf { it > DISPLAY_VALUE_EPSILON }
                    ?: state.costBasis
            } else {
                val baseline = startBaselines[coinId] ?: CoinPeriodBaseline(0.0, 0.0)
                periodPnLValue = endTotalNetProfit - baseline.totalNetProfit
                capitalBase = baseline.equity + state.periodInflows
            }

            if (abs(periodPnLValue) <= DISPLAY_VALUE_EPSILON) return@mapNotNull null

            val periodReturnPercentage = if (capitalBase > DISPLAY_VALUE_EPSILON) {
                (periodPnLValue / capitalBase) * 100.0
            } else {
                0.0
            }

            val trend = if (periodPnLValue > 0.0) TrendColor.UP else TrendColor.DOWN
            val resolvedSymbol = (quote?.symbol?.takeIf { it.isNotBlank() } ?: state.symbol)
                .ifBlank { coinId }
                .uppercase()
            val resolvedName = (quote?.name?.takeIf { it.isNotBlank() } ?: state.name)
                .ifBlank { resolvedSymbol }
            val resolvedImage = quote?.imageUrl?.takeIf { it.isNotBlank() } ?: state.imageUrl

            PortfolioPeriodMoverVO(
                coinId = coinId,
                symbol = resolvedSymbol,
                name = resolvedName,
                imageUrl = resolvedImage,
                periodPnLValue = periodPnLValue,
                periodReturnPercentage = periodReturnPercentage,
                periodPnLValueFormatted = periodPnLValue.formatSignedMoney(locale),
                periodReturnPercentageFormatted = periodReturnPercentage.formatPercentage(contentLocale),
                trend = trend
            )
        }

        val gainers = movers
            .filter { it.periodPnLValue > DISPLAY_VALUE_EPSILON }
            .sortedWith(
                compareByDescending<PortfolioPeriodMoverVO> { it.periodPnLValue }
                    .thenByDescending { it.periodReturnPercentage }
            )

        val losers = movers
            .filter { it.periodPnLValue < -DISPLAY_VALUE_EPSILON }
            .sortedWith(
                compareBy<PortfolioPeriodMoverVO> { it.periodPnLValue }
                    .thenBy { it.periodReturnPercentage }
            )

        return gainers to losers
    }

    private fun applyTransaction(
        tx: PortfolioTransactionRecord,
        holdings: MutableMap<String, HoldingState>,
        trackPeriodInflow: Boolean,
        targetVsCurrency: String,
        usdToBrlRate: Double?
    ) {
        val coinId = tx.coinId.trim().lowercase()
        if (coinId.isEmpty()) return
        val state = holdings.getOrPut(coinId) { HoldingState() }
        if (tx.coinSymbol.isNotBlank()) state.symbol = tx.coinSymbol.trim().uppercase()
        if (tx.coinName.isNotBlank()) state.name = tx.coinName.trim()
        if (tx.coinImageUrl.isNotBlank()) state.imageUrl = tx.coinImageUrl.trim()

        val convertedUnitPrice = resolveConvertedAmount(
            amount = tx.unitPrice.coerceAtLeast(0.0),
            storedVsCurrency = tx.vsCurrency,
            targetVsCurrency = targetVsCurrency,
            usdToBrlRate = usdToBrlRate
        ).first.coerceAtLeast(0.0)

        when (tx.type) {
            PortfolioTransactionType.BUY,
            PortfolioTransactionType.TRANSFER_IN -> {
                val qty = tx.quantity.coerceAtLeast(0.0)
                val unitPrice = convertedUnitPrice
                val cost = qty * unitPrice
                state.quantity += qty
                state.costBasis += cost
                state.totalInflows += cost
                if (trackPeriodInflow) {
                    state.periodInflows += cost
                }
                if (unitPrice > 0.0) state.lastTxPrice = unitPrice
            }
            PortfolioTransactionType.SELL,
            PortfolioTransactionType.TRANSFER_OUT -> {
                val outQty = tx.quantity.coerceAtLeast(0.0).coerceAtMost(state.quantity)
                if (outQty > QUANTITY_EPSILON && state.quantity > QUANTITY_EPSILON) {
                    val avgCost = state.costBasis / state.quantity
                    val refPrice = convertedUnitPrice
                    if (tx.type == PortfolioTransactionType.SELL) {
                        state.realizedPnL += (refPrice - avgCost) * outQty
                    }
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

    private fun isSortedByTimestamp(series: List<Pair<Long, Double>>): Boolean {
        for (i in 1 until series.size) {
            if (series[i].first < series[i - 1].first) return false
        }
        return true
    }

    private fun Double.formatSignedMoney(locale: Locale): String = when {
        this > DISPLAY_VALUE_EPSILON -> "+${this.formatMoney(locale)}"
        this < -DISPLAY_VALUE_EPSILON -> "-${abs(this).formatMoney(locale)}"
        else -> 0.0.formatMoney(locale)
    }
}
