package br.com.terras.app.simbot.binance.execution

import br.com.terras.app.simbot.binance.network.BinanceExchangeInfoResponse
import br.com.terras.app.simbot.binance.network.BinanceSpotApiClient
import br.com.terras.app.simbot.binance.network.BinanceSymbolInfoDto
import br.com.terras.app.simbot.binance.vault.BinanceQuoteAsset
import br.com.terras.app.simbot.domain.ExchangeSymbolFilters
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

data class BinancePriceBand(
    val bidMultiplierUp: Double = Double.POSITIVE_INFINITY,
    val bidMultiplierDown: Double = 0.0,
    val askMultiplierUp: Double = Double.POSITIVE_INFINITY,
    val askMultiplierDown: Double = 0.0
)

data class CachedBinanceSymbolRule(
    val pairSymbol: String,
    val baseAsset: String,
    val quoteAsset: String,
    val filters: ExchangeSymbolFilters,
    val priceBand: BinancePriceBand,
    val isTrading: Boolean
)

/**
 * Pure parser for Binance `/api/v3/exchangeInfo` filters so unit tests can verify exact
 * PRICE_FILTER / LOT_SIZE / NOTIONAL / PERCENT_PRICE_BY_SIDE behavior without networking.
 */
object BinanceSymbolFilterParser {
    fun parse(dto: BinanceSymbolInfoDto): CachedBinanceSymbolRule? {
        val priceFilter = dto.filters.firstOrNull { it.filterType == "PRICE_FILTER" }
        val lotFilter = dto.filters.firstOrNull { it.filterType == "LOT_SIZE" }
        val notionalFilter = dto.filters.firstOrNull { it.filterType == "NOTIONAL" }
            ?: dto.filters.firstOrNull { it.filterType == "MIN_NOTIONAL" }
        val percentFilter = dto.filters.firstOrNull { it.filterType == "PERCENT_PRICE_BY_SIDE" }

        val tickSize = priceFilter?.tickSize?.toDoubleOrNull()?.takeIf { it > 0.0 } ?: return null
        val stepSize = lotFilter?.stepSize?.toDoubleOrNull()?.takeIf { it > 0.0 } ?: return null
        val minQty = lotFilter.minQty?.toDoubleOrNull()?.takeIf { it > 0.0 } ?: stepSize
        val minNotional = notionalFilter?.minNotional?.toDoubleOrNull()?.takeIf { it > 0.0 } ?: 5.0

        val band = if (percentFilter != null) {
            BinancePriceBand(
                bidMultiplierUp = percentFilter.bidMultiplierUp?.toDoubleOrNull() ?: Double.POSITIVE_INFINITY,
                bidMultiplierDown = percentFilter.bidMultiplierDown?.toDoubleOrNull() ?: 0.0,
                askMultiplierUp = percentFilter.askMultiplierUp?.toDoubleOrNull() ?: Double.POSITIVE_INFINITY,
                askMultiplierDown = percentFilter.askMultiplierDown?.toDoubleOrNull() ?: 0.0
            )
        } else {
            BinancePriceBand()
        }

        return CachedBinanceSymbolRule(
            pairSymbol = dto.symbol.uppercase(Locale.US),
            baseAsset = dto.baseAsset.uppercase(Locale.US),
            quoteAsset = dto.quoteAsset.uppercase(Locale.US),
            filters = ExchangeSymbolFilters(
                symbol = dto.baseAsset.uppercase(Locale.US),
                tickSize = tickSize,
                stepSize = stepSize,
                minQty = minQty,
                minNotionalUsd = minNotional
            ),
            priceBand = band,
            isTrading = dto.status.equals("TRADING", ignoreCase = true)
        )
    }

    fun parseAll(response: BinanceExchangeInfoResponse): Map<String, CachedBinanceSymbolRule> =
        response.symbols.mapNotNull { dto ->
            parse(dto)?.let { rule -> rule.pairSymbol to rule }
        }.toMap()
}

@Singleton
class BinanceSymbolFiltersCache @Inject constructor(
    private val apiClient: BinanceSpotApiClient
) {
    private val mutex = Mutex()
    @Volatile
    private var rulesByPair: Map<String, CachedBinanceSymbolRule> = emptyMap()
    @Volatile
    private var cachedAtByPair: Map<String, Long> = emptyMap()

    fun toQuotePair(
        coinSymbol: String,
        quoteAsset: String = BinanceQuoteAsset.USDT.symbol
    ): String {
        val clean = coinSymbol.trim().uppercase(Locale.US)
        val quote = BinanceQuoteAsset.fromStorage(quoteAsset).symbol
        val alreadyPaired = BinanceQuoteAsset.supportedSymbols.any { suffix ->
            clean.endsWith(suffix) && clean.length > suffix.length
        }
        return if (alreadyPaired) clean else "$clean$quote"
    }

    fun toUsdtPair(coinSymbol: String): String =
        toQuotePair(coinSymbol, BinanceQuoteAsset.USDT.symbol)

    fun getCachedRule(
        coinSymbol: String,
        quoteAsset: String = BinanceQuoteAsset.USDT.symbol
    ): CachedBinanceSymbolRule? =
        rulesByPair[toQuotePair(coinSymbol, quoteAsset)]

    private fun isPairFresh(pair: String, nowMillis: Long): Boolean {
        val fetchedAt = cachedAtByPair[pair] ?: return false
        return (nowMillis - fetchedAt) < CACHE_TTL_MS && rulesByPair.containsKey(pair)
    }

    suspend fun getOrRefreshRule(
        coinSymbol: String,
        quoteAsset: String = BinanceQuoteAsset.USDT.symbol,
        nowMillis: Long = System.currentTimeMillis()
    ): CachedBinanceSymbolRule? {
        val pair = toQuotePair(coinSymbol, quoteAsset)
        if (isPairFresh(pair, nowMillis)) {
            return rulesByPair[pair]
        }
        return mutex.withLock {
            if (isPairFresh(pair, nowMillis)) {
                return@withLock rulesByPair[pair]
            }
            val response = apiClient.getExchangeInfo(listOf(pair))
            val parsed = BinanceSymbolFilterParser.parseAll(response)
            if (parsed.isNotEmpty()) {
                rulesByPair = rulesByPair + parsed
                cachedAtByPair = cachedAtByPair + parsed.keys.associateWith { nowMillis }
            }
            rulesByPair[pair]
        }
    }

    suspend fun prefetchPairs(
        coinSymbols: Collection<String>,
        quoteAsset: String = BinanceQuoteAsset.USDT.symbol,
        nowMillis: Long = System.currentTimeMillis()
    ): Map<String, CachedBinanceSymbolRule> {
        val pairs = coinSymbols.map { toQuotePair(it, quoteAsset) }.distinct().filter { it.isNotBlank() }
        if (pairs.isEmpty()) return emptyMap()
        return mutex.withLock {
            val response = apiClient.getExchangeInfo(pairs)
            val parsed = BinanceSymbolFilterParser.parseAll(response)
            if (parsed.isNotEmpty()) {
                rulesByPair = rulesByPair + parsed
                cachedAtByPair = cachedAtByPair + parsed.keys.associateWith { nowMillis }
            }
            parsed
        }
    }

    fun isPriceWithinBand(
        coinSymbol: String,
        orderPrice: Double,
        referencePrice: Double,
        isBuy: Boolean,
        quoteAsset: String = BinanceQuoteAsset.USDT.symbol
    ): Boolean {
        val rule = getCachedRule(coinSymbol, quoteAsset) ?: return true
        if (!orderPrice.isFinite() || orderPrice <= 0.0 || !referencePrice.isFinite() || referencePrice <= 0.0) {
            return false
        }
        val ratio = orderPrice / referencePrice
        return if (isBuy) {
            ratio in rule.priceBand.bidMultiplierDown..rule.priceBand.bidMultiplierUp
        } else {
            ratio in rule.priceBand.askMultiplierDown..rule.priceBand.askMultiplierUp
        }
    }

    fun seedForTesting(rules: Map<String, CachedBinanceSymbolRule>, timestampMillis: Long) {
        rulesByPair = rules
        cachedAtByPair = rules.keys.associateWith { timestampMillis }
    }

    companion object {
        const val CACHE_TTL_MS = 6L * 60L * 60L * 1000L // 6 hours
    }
}
