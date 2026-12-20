package br.com.terras.app.market.network

import br.com.terras.app.coinbase.products.CoinbaseProductsService
import br.com.terras.app.coingecko.di.CoinGeckoBaseUrl
import br.com.terras.app.coingecko.di.CoinGeckoClient
import br.com.terras.app.market.model.MarketCoinTarget
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.request.url
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Provides searchable, stream-compatible cryptocurrency targets for modules that
 * need coin selection without depending on UI search feature modules.
 */
interface MarketCoinCatalogService {
    suspend fun getPopularCoins(limit: Int = 25): List<MarketCoinTarget>
    suspend fun searchCoins(query: String, limit: Int = 20): List<MarketCoinTarget>
}

object NoOpMarketCoinCatalogService : MarketCoinCatalogService {
    override suspend fun getPopularCoins(limit: Int): List<MarketCoinTarget> = emptyList()
    override suspend fun searchCoins(query: String, limit: Int): List<MarketCoinTarget> = emptyList()
}

@Singleton
class MarketCoinCatalogServiceImpl @Inject constructor(
    @CoinGeckoBaseUrl private val baseUrl: String,
    @CoinGeckoClient private val client: HttpClient,
    private val productsService: CoinbaseProductsService,
    private val json: Json
) : MarketCoinCatalogService {

    internal var nowProvider: () -> Long = { System.currentTimeMillis() }

    @Volatile
    private var cachedPopularCoins: List<MarketCoinTarget> = emptyList()

    @Volatile
    private var cachedPopularTimestampMs: Long = 0L

    override suspend fun getPopularCoins(limit: Int): List<MarketCoinTarget> = withContext(Dispatchers.IO) {
        val safeLimit = limit.coerceAtLeast(1)
        val now = nowProvider()
        val cached = cachedPopularCoins
        if (cached.isNotEmpty() && now - cachedPopularTimestampMs < POPULAR_CACHE_TTL_MS) {
            return@withContext cached.take(safeLimit)
        }

        val onlineUsdProducts = runCatching { productsService.getOnlineUsdProducts() }.getOrNull()
        val fetched = try {
            val response = client.get {
                url("${baseUrl}v3/coins/markets")
                parameter("vs_currency", "usd")
                parameter("order", "market_cap_desc")
                parameter("per_page", 60)
                parameter("page", 1)
                parameter("sparkline", false)
            }
            if (response.status.value in 200..299) {
                parseMarketsJson(response.bodyAsText())
            } else {
                emptyList()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            emptyList()
        }

        val filtered = filterSupportedCoins(
            coins = fetched,
            onlineUsdProducts = onlineUsdProducts,
            excludeStablecoins = true
        )

        if (filtered.isNotEmpty()) {
            cachedPopularCoins = filtered
            cachedPopularTimestampMs = nowProvider()
            return@withContext filtered.take(safeLimit)
        }

        if (cached.isNotEmpty()) {
            return@withContext cached.take(safeLimit)
        }

        filterSupportedCoins(
            coins = FALLBACK_POPULAR_COINS,
            onlineUsdProducts = onlineUsdProducts,
            excludeStablecoins = true
        ).ifEmpty { FALLBACK_POPULAR_COINS }.take(safeLimit)
    }

    override suspend fun searchCoins(query: String, limit: Int): List<MarketCoinTarget> = withContext(Dispatchers.IO) {
        val cleanQuery = query.trim()
        val safeLimit = limit.coerceAtLeast(1)
        if (cleanQuery.isEmpty()) {
            return@withContext getPopularCoins(safeLimit)
        }

        val onlineUsdProducts = runCatching { productsService.getOnlineUsdProducts() }.getOrNull()
        val fetched = try {
            val response = client.get {
                url("${baseUrl}v3/search")
                parameter("query", cleanQuery)
            }
            if (response.status.value in 200..299) {
                parseSearchJson(response.bodyAsText())
            } else {
                emptyList()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            emptyList()
        }

        val filtered = filterSupportedCoins(
            coins = fetched,
            onlineUsdProducts = onlineUsdProducts,
            excludeStablecoins = false
        )
        if (filtered.isNotEmpty()) {
            return@withContext filtered.take(safeLimit)
        }

        // Local fallback over cached popular coins or curated defaults when API is throttled/offline
        val localSource = cachedPopularCoins.ifEmpty { FALLBACK_POPULAR_COINS }
        val normalizedQuery = cleanQuery.lowercase(Locale.US)
        localSource
            .filter { coin ->
                coin.symbol.lowercase(Locale.US).contains(normalizedQuery) ||
                    coin.name.lowercase(Locale.US).contains(normalizedQuery) ||
                    coin.coinId.lowercase(Locale.US).contains(normalizedQuery)
            }
            .take(safeLimit)
    }

    internal fun parseMarketsJson(rawJson: String): List<MarketCoinTarget> {
        val array = runCatching { json.parseToJsonElement(rawJson).jsonArray }.getOrNull()
            ?: return emptyList()
        return parseCoinArray(array)
    }

    internal fun parseSearchJson(rawJson: String): List<MarketCoinTarget> {
        val root = runCatching { json.parseToJsonElement(rawJson).jsonObject }.getOrNull()
            ?: return emptyList()
        val array = root["coins"] as? JsonArray ?: return emptyList()
        return parseCoinArray(array)
    }

    private fun parseCoinArray(array: JsonArray): List<MarketCoinTarget> {
        val seenIds = HashSet<String>(array.size)
        val result = ArrayList<MarketCoinTarget>(array.size)
        for (element in array) {
            val obj = element as? JsonObject ?: continue
            val coinId = obj.readString("id").lowercase(Locale.US)
            val symbol = obj.readString("symbol").uppercase(Locale.US)
            val name = obj.readString("name")
            if (coinId.isEmpty() || symbol.isEmpty() || !seenIds.add(coinId)) continue
            val imageUrl = obj.readString("image")
                .ifEmpty { obj.readString("large") }
                .ifEmpty { obj.readString("thumb") }
            result.add(
                MarketCoinTarget(
                    coinId = coinId,
                    symbol = symbol,
                    name = name.ifEmpty { symbol },
                    imageUrl = imageUrl
                )
            )
        }
        return result
    }

    internal fun filterSupportedCoins(
        coins: List<MarketCoinTarget>,
        onlineUsdProducts: Set<String>?,
        excludeStablecoins: Boolean
    ): List<MarketCoinTarget> {
        if (coins.isEmpty()) return emptyList()
        val hasProductList = !onlineUsdProducts.isNullOrEmpty()
        val seenSymbols = HashSet<String>(coins.size)
        return coins.filter { coin ->
            val sym = coin.symbol.trim().uppercase(Locale.US)
            if (sym.isEmpty() || sym == "USD") return@filter false
            if (excludeStablecoins && sym in EXCLUDED_POPULAR_STABLECOINS) return@filter false
            if (hasProductList && "$sym-USD" !in onlineUsdProducts!!) return@filter false
            seenSymbols.add(sym)
        }
    }

    private fun JsonObject.readString(key: String): String {
        val primitive = this[key] as? JsonPrimitive ?: return ""
        return if (primitive.isString) primitive.content.trim() else ""
    }

    companion object {
        private const val POPULAR_CACHE_TTL_MS = 5 * 60_000L

        private val EXCLUDED_POPULAR_STABLECOINS = setOf(
            "USDT", "USDC", "DAI", "FDUSD", "TUSD", "USDE", "USDS", "PYUSD", "BUSD", "RLUSD"
        )

        internal val FALLBACK_POPULAR_COINS: List<MarketCoinTarget> = listOf(
            MarketCoinTarget(coinId = "bitcoin", symbol = "BTC", name = "Bitcoin"),
            MarketCoinTarget(coinId = "ethereum", symbol = "ETH", name = "Ethereum"),
            MarketCoinTarget(coinId = "solana", symbol = "SOL", name = "Solana"),
            MarketCoinTarget(coinId = "ripple", symbol = "XRP", name = "XRP"),
            MarketCoinTarget(coinId = "cardano", symbol = "ADA", name = "Cardano"),
            MarketCoinTarget(coinId = "dogecoin", symbol = "DOGE", name = "Dogecoin"),
            MarketCoinTarget(coinId = "avalanche-2", symbol = "AVAX", name = "Avalanche"),
            MarketCoinTarget(coinId = "chainlink", symbol = "LINK", name = "Chainlink"),
            MarketCoinTarget(coinId = "sui", symbol = "SUI", name = "Sui"),
            MarketCoinTarget(coinId = "litecoin", symbol = "LTC", name = "Litecoin"),
            MarketCoinTarget(coinId = "bitcoin-cash", symbol = "BCH", name = "Bitcoin Cash"),
            MarketCoinTarget(coinId = "polkadot", symbol = "DOT", name = "Polkadot"),
            MarketCoinTarget(coinId = "uniswap", symbol = "UNI", name = "Uniswap"),
            MarketCoinTarget(coinId = "aave", symbol = "AAVE", name = "Aave"),
            MarketCoinTarget(coinId = "near", symbol = "NEAR", name = "NEAR Protocol")
        )
    }
}
