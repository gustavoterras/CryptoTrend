package br.com.terras.app.portfolio.domain

import br.com.terras.app.common.currentVsCurrency
import br.com.terras.app.common.defaultMoneyLocale
import br.com.terras.app.common.onchain.OnChainHolding
import br.com.terras.app.database.portfolio.PortfolioLocalRepository
import br.com.terras.app.database.portfolio.PortfolioTransactionRecord
import br.com.terras.app.database.portfolio.PortfolioTransactionType
import br.com.terras.app.network.resilience.CircuitBreakerOpenException
import br.com.terras.app.portfolio.data.PortfolioMarketRepository
import br.com.terras.app.portfolio.domain.model.PortfolioEvolutionPeriod
import br.com.terras.app.portfolio.domain.model.PortfolioEvolutionVO
import br.com.terras.app.portfolio.domain.model.PortfolioMarketQuote
import br.com.terras.app.portfolio.domain.model.PortfolioSnapshot
import br.com.terras.app.portfolio.domain.model.SelectableCoinVO
import br.com.terras.app.search.domain.SearchUseCase
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject

interface PortfolioUseCase {
    fun observeTransactions(): Flow<List<PortfolioTransactionRecord>>
    fun buildSnapshot(
        transactions: List<PortfolioTransactionRecord>,
        quotes: Map<String, PortfolioMarketQuote>,
        locale: Locale = defaultMoneyLocale(),
        targetVsCurrency: String = currentVsCurrency(),
        usdToBrlRate: Double? = null
    ): PortfolioSnapshot

    fun buildEvolutionChart(
        transactions: List<PortfolioTransactionRecord>,
        priceSeriesByCoin: Map<String, List<Pair<Long, Double>>>,
        quotes: Map<String, PortfolioMarketQuote>,
        period: PortfolioEvolutionPeriod,
        locale: Locale = defaultMoneyLocale(),
        targetVsCurrency: String = currentVsCurrency(),
        usdToBrlRate: Double? = null
    ): PortfolioEvolutionVO

    fun canApplyTimelineMutation(
        transactions: List<PortfolioTransactionRecord>,
        coinId: String,
        candidateTransaction: PortfolioTransactionRecord?,
        excludingTransactionId: Long? = null
    ): Boolean

    fun availableQuantityForCoin(
        transactions: List<PortfolioTransactionRecord>,
        coinId: String,
        excludingTransactionId: Long? = null
    ): Double = PortfolioCalculator().availableQuantityForCoin(
        transactions = transactions,
        coinId = coinId,
        excludingTransactionId = excludingTransactionId
    )

    suspend fun getMarketQuotes(coinIds: List<String>): Result<Map<String, PortfolioMarketQuote>>
    suspend fun getCoinsMarketCharts(
        coinIds: List<String>,
        days: Int
    ): Result<Map<String, List<Pair<Long, Double>>>>
    suspend fun getTopSelectableCoins(): Result<List<SelectableCoinVO>>
    suspend fun searchSelectableCoins(query: String): Result<List<SelectableCoinVO>>
    suspend fun insertTransaction(record: PortfolioTransactionRecord): Long
    suspend fun updateTransaction(record: PortfolioTransactionRecord)
    suspend fun deleteTransaction(id: Long)
    suspend fun replacePortfolioWithOnChainHoldings(
        holdings: List<OnChainHolding>,
        quotePerUsd: Double,
        vsCurrency: String = currentVsCurrency()
    )
}

class PortfolioUseCaseImpl @Inject constructor(
    private val localRepository: PortfolioLocalRepository,
    private val marketRepository: PortfolioMarketRepository,
    private val searchUseCase: SearchUseCase,
    private val calculator: PortfolioCalculator,
    private val evolutionCalculator: PortfolioEvolutionCalculator = PortfolioEvolutionCalculator()
) : PortfolioUseCase {

    override fun observeTransactions(): Flow<List<PortfolioTransactionRecord>> =
        localRepository.observeTransactionsChronological()

    override fun buildSnapshot(
        transactions: List<PortfolioTransactionRecord>,
        quotes: Map<String, PortfolioMarketQuote>,
        locale: Locale,
        targetVsCurrency: String,
        usdToBrlRate: Double?
    ): PortfolioSnapshot = calculator.calculate(
        transactions = transactions,
        quotes = quotes,
        locale = locale,
        targetVsCurrency = targetVsCurrency,
        usdToBrlRate = usdToBrlRate
    )

    override fun buildEvolutionChart(
        transactions: List<PortfolioTransactionRecord>,
        priceSeriesByCoin: Map<String, List<Pair<Long, Double>>>,
        quotes: Map<String, PortfolioMarketQuote>,
        period: PortfolioEvolutionPeriod,
        locale: Locale,
        targetVsCurrency: String,
        usdToBrlRate: Double?
    ): PortfolioEvolutionVO = evolutionCalculator.calculate(
        transactions = transactions,
        priceSeriesByCoin = priceSeriesByCoin,
        quotes = quotes,
        period = period,
        locale = locale,
        targetVsCurrency = targetVsCurrency,
        usdToBrlRate = usdToBrlRate
    )

    override fun canApplyTimelineMutation(
        transactions: List<PortfolioTransactionRecord>,
        coinId: String,
        candidateTransaction: PortfolioTransactionRecord?,
        excludingTransactionId: Long?
    ): Boolean = calculator.availableQuantityBeforeOrWithReplacement(
        transactions = transactions,
        coinId = coinId,
        candidateTransaction = candidateTransaction,
        excludingTransactionId = excludingTransactionId
    )

    override fun availableQuantityForCoin(
        transactions: List<PortfolioTransactionRecord>,
        coinId: String,
        excludingTransactionId: Long?
    ): Double = calculator.availableQuantityForCoin(
        transactions = transactions,
        coinId = coinId,
        excludingTransactionId = excludingTransactionId
    )

    override suspend fun getMarketQuotes(coinIds: List<String>): Result<Map<String, PortfolioMarketQuote>> =
        marketRepository.getMarketQuotes(coinIds)

    override suspend fun getCoinsMarketCharts(
        coinIds: List<String>,
        days: Int
    ): Result<Map<String, List<Pair<Long, Double>>>> {
        val cleaned = coinIds.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.distinct()
        if (cleaned.isEmpty()) return Result.success(emptyMap())
        return coroutineScope {
            // Bound concurrent CoinGecko /market_chart requests so burst limits aren't tripped,
            // and short-circuit queued requests as soon as a 429 / open circuit breaker occurs.
            val semaphore = Semaphore(permits = MAX_CONCURRENT_CHART_FETCHES)
            val rateLimited = AtomicBoolean(false)

            val results = cleaned.map { coinId ->
                async {
                    semaphore.withPermit {
                        if (rateLimited.get()) {
                            coinId to null
                        } else {
                            val res = marketRepository.getCoinMarketChart(coinId, days)
                            res.exceptionOrNull()?.let { err ->
                                if (isRateLimitFailure(err)) {
                                    rateLimited.set(true)
                                }
                            }
                            coinId to res
                        }
                    }
                }
            }.awaitAll()

            val collected = linkedMapOf<String, List<Pair<Long, Double>>>()
            var firstFailure: Throwable? = null
            results.forEach { (coinId, result) ->
                result?.onSuccess { series ->
                    if (series.isNotEmpty()) {
                        collected[coinId] = series
                    }
                }?.onFailure { err ->
                    if (firstFailure == null) firstFailure = err
                }
            }
            if (collected.isEmpty() && firstFailure != null) {
                Result.failure(firstFailure!!)
            } else {
                Result.success(collected)
            }
        }
    }

    private fun isRateLimitFailure(error: Throwable): Boolean {
        var current: Throwable? = error
        while (current != null) {
            if (current is CircuitBreakerOpenException) return true
            val msg = current.message.orEmpty()
            if (msg.contains("429") || msg.contains("too many requests", ignoreCase = true)) {
                return true
            }
            current = current.cause
        }
        return false
    }

    override suspend fun getTopSelectableCoins(): Result<List<SelectableCoinVO>> {
        return marketRepository.getTopMarketCoins(limit = 25).map { quotes ->
            quotes.map { quote ->
                SelectableCoinVO(
                    id = quote.id,
                    symbol = quote.symbol,
                    name = quote.name,
                    imageUrl = quote.imageUrl,
                    currentPrice = quote.currentPrice
                )
            }
        }
    }

    override suspend fun searchSelectableCoins(query: String): Result<List<SelectableCoinVO>> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return Result.success(emptyList())
        return searchUseCase.searchCoins(trimmed).map { coins ->
            coins.map { coin ->
                SelectableCoinVO(
                    id = coin.id.trim().lowercase(),
                    symbol = coin.symbol.trim().uppercase(),
                    name = coin.name.trim(),
                    imageUrl = coin.thumb.trim(),
                    currentPrice = null
                )
            }
        }
    }

    override suspend fun insertTransaction(record: PortfolioTransactionRecord): Long =
        localRepository.insertTransaction(record)

    override suspend fun updateTransaction(record: PortfolioTransactionRecord) =
        localRepository.updateTransaction(record)

    override suspend fun deleteTransaction(id: Long) =
        localRepository.deleteTransaction(id)

    override suspend fun replacePortfolioWithOnChainHoldings(
        holdings: List<OnChainHolding>,
        quotePerUsd: Double,
        vsCurrency: String
    ) {
        val normalizedCurrency = vsCurrency.trim().lowercase(Locale.US).ifEmpty { "usd" }
        val fx = quotePerUsd.takeIf { it.isFinite() && it > 0.0 } ?: 1.0
        val now = System.currentTimeMillis()
        // Merge duplicate assets across L1/L2 networks (e.g., ETH on Ethereum + Arbitrum + Base)
        val mergedByCoinId = holdings
            .filter { it.quantity > 0.0 && it.unitPriceUsd > 0.0 }
            .groupBy { it.coinGeckoId.trim().lowercase() }

        val records = mergedByCoinId.mapNotNull { (coinId, items) ->
            if (coinId.isBlank()) return@mapNotNull null
            val rep = items.maxByOrNull { it.valueUsd } ?: items.first()
            val totalQty = items.sumOf { it.quantity }
            if (totalQty <= 0.0) return@mapNotNull null
            val unitPriceInQuote = rep.unitPriceUsd * fx
            val networksLabel = items.map { it.network.displayName }.distinct().joinToString(", ")
            PortfolioTransactionRecord(
                id = 0L,
                coinId = coinId,
                coinSymbol = rep.symbol,
                coinName = rep.name,
                coinImageUrl = rep.imageUrl,
                type = PortfolioTransactionType.BUY,
                quantity = totalQty,
                unitPrice = unitPriceInQuote,
                timestamp = now,
                note = "On-chain ($networksLabel)",
                vsCurrency = normalizedCurrency
            )
        }
        localRepository.replaceAllTransactions(records)
    }

    companion object {
        private const val MAX_CONCURRENT_CHART_FETCHES = 2
    }
}
