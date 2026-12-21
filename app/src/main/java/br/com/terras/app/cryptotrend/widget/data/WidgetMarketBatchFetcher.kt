package br.com.terras.app.cryptotrend.widget.data

import br.com.terras.app.coingecko.di.CoinGeckoBaseUrl
import br.com.terras.app.coingecko.di.CoinGeckoClient
import br.com.terras.app.cryptotrend.widget.model.WidgetCoinSnapshot
import br.com.terras.app.database.cache.ListCacheStore
import br.com.terras.app.network.resilience.NetworkCircuitBreaker
import br.com.terras.app.network.resilience.ProviderId
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.request.url
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

data class BatchMarketResult(
    val coinsById: Map<String, WidgetCoinSnapshot>,
    val isFromNetwork: Boolean
)

/**
 * Fetches all unique coin IDs needed by active home screen widgets in a single consolidated
 * CoinGecko batch HTTP call, falling back cleanly to existing Room list caches on error/429.
 */
@Singleton
class WidgetMarketBatchFetcher @Inject constructor(
    @CoinGeckoBaseUrl private val baseUrl: String,
    @CoinGeckoClient private val httpClient: HttpClient,
    private val cacheStore: ListCacheStore,
    private val circuitBreaker: NetworkCircuitBreaker
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    suspend fun fetchBatchCoins(
        coinIds: List<String>,
        vsCurrency: String
    ): BatchMarketResult {
        val cleanIds = coinIds
            .map(WidgetDomainLogic::normalizeCoinId)
            .filter { it.isNotEmpty() }
            .distinct()
        if (cleanIds.isEmpty()) {
            return BatchMarketResult(emptyMap(), isFromNetwork = true)
        }
        val currency = vsCurrency.trim().lowercase(Locale.US).ifEmpty { "usd" }

        val networkMap = try {
            val aggregated = LinkedHashMap<String, WidgetCoinSnapshot>(cleanIds.size)
            cleanIds.chunked(MAX_BATCH_IDS).forEach { chunk ->
                val rawBody = circuitBreaker.execute(ProviderId.COINGECKO) {
                    httpClient.get {
                        url("${baseUrl}$MARKETS_ROUTE")
                        parameter("vs_currency", currency)
                        parameter("ids", chunk.joinToString(","))
                        parameter("order", "market_cap_desc")
                        parameter("per_page", chunk.size.coerceAtMost(MAX_BATCH_IDS))
                        parameter("page", 1)
                        parameter("sparkline", true)
                        parameter("price_change_percentage", "24h")
                    }.bodyAsText()
                }
                parseCoinsArray(rawBody).forEach { coin ->
                    aggregated[coin.id] = coin
                }
            }
            aggregated
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            null
        }

        if (!networkMap.isNullOrEmpty()) {
            val result = LinkedHashMap<String, WidgetCoinSnapshot>(networkMap)
            val missingIds = cleanIds.filter { it !in result }
            if (missingIds.isNotEmpty()) {
                readFallbackCoinsFromCache(missingIds, currency).forEach { (id, coin) ->
                    result.putIfAbsent(id, coin)
                }
            }
            return BatchMarketResult(result, isFromNetwork = true)
        }

        return BatchMarketResult(
            coinsById = readFallbackCoinsFromCache(cleanIds, currency),
            isFromNetwork = false
        )
    }

    /**
     * Returns top 50 market coins (cache-first with live refresh) for the Single Coin
     * widget configuration picker.
     */
    suspend fun fetchTopMarketCoins(vsCurrency: String): List<WidgetCoinSnapshot> {
        val currency = vsCurrency.trim().lowercase(Locale.US).ifEmpty { "usd" }
        val cachedPage1 = cacheStore.getSnapshot("coins_market:page_1:$currency")
            ?.let { parseCoinsArray(it.payloadJson) }
            .orEmpty()
        if (cachedPage1.isNotEmpty()) {
            return cachedPage1.take(50)
        }
        return try {
            val rawBody = circuitBreaker.execute(ProviderId.COINGECKO) {
                httpClient.get {
                    url("${baseUrl}$MARKETS_ROUTE")
                    parameter("vs_currency", currency)
                    parameter("order", "market_cap_desc")
                    parameter("per_page", 50)
                    parameter("page", 1)
                    parameter("sparkline", true)
                    parameter("price_change_percentage", "24h")
                }.bodyAsText()
            }
            parseCoinsArray(rawBody)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            emptyList()
        }
    }

    suspend fun readFallbackCoinsFromCache(
        coinIds: List<String>,
        vsCurrency: String
    ): Map<String, WidgetCoinSnapshot> {
        val targetSet = coinIds.map(WidgetDomainLogic::normalizeCoinId).toSet()
        if (targetSet.isEmpty()) return emptyMap()
        val currency = vsCurrency.trim().lowercase(Locale.US).ifEmpty { "usd" }
        val found = LinkedHashMap<String, WidgetCoinSnapshot>()

        cacheStore.getSnapshot("favorites_index:$currency")?.let { snapshot ->
            parseCoinsArray(snapshot.payloadJson).forEach { coin ->
                if (coin.id in targetSet) {
                    found.putIfAbsent(coin.id, coin)
                }
            }
        }

        if (found.size < targetSet.size) {
            for (page in 1..MAX_MARKET_CACHE_PAGES) {
                val snapshot = cacheStore.getSnapshot("coins_market:page_$page:$currency") ?: continue
                parseCoinsArray(snapshot.payloadJson).forEach { coin ->
                    if (coin.id in targetSet) {
                        found.putIfAbsent(coin.id, coin)
                    }
                }
                if (found.size >= targetSet.size) break
            }
        }
        return found
    }

    private fun parseCoinsArray(rawJson: String): List<WidgetCoinSnapshot> {
        val array = runCatching { json.parseToJsonElement(rawJson).jsonArray }.getOrNull() ?: return emptyList()
        val list = ArrayList<WidgetCoinSnapshot>(array.size)
        array.forEach { elem ->
            val obj = elem as? JsonObject ?: return@forEach
            val id = obj["id"]?.jsonPrimitive?.contentOrNull
                ?.let(WidgetDomainLogic::normalizeCoinId)
                ?.takeIf { it.isNotEmpty() }
                ?: return@forEach
            val symbol = obj["symbol"]?.jsonPrimitive?.contentOrNull
                ?.trim()?.uppercase(Locale.US).orEmpty()
            val name = obj["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val price = obj["current_price"]?.jsonPrimitive?.doubleOrNull
                ?.takeIf { it.isFinite() } ?: return@forEach
            val change24h = obj["price_change_percentage_24h"]?.jsonPrimitive?.doubleOrNull
                ?.takeIf { it.isFinite() }
                ?: obj["price_change_percentage_24h_in_currency"]?.jsonPrimitive?.doubleOrNull
                    ?.takeIf { it.isFinite() }
            val imageUrl = obj["image"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val sparklineRaw = extractSparklinePoints(obj)
            list.add(
                WidgetCoinSnapshot(
                    id = id,
                    symbol = symbol,
                    name = name,
                    price = price,
                    change24h = change24h,
                    imageUrl = imageUrl,
                    sparkline7d = WidgetDomainLogic.downsample(sparklineRaw)
                )
            )
        }
        return list
    }

    private fun extractSparklinePoints(obj: JsonObject): List<Double> {
        val sparkObj = obj["sparkline_in_7d"] as? JsonObject ?: return emptyList()
        val priceArr = sparkObj["price"] as? JsonArray ?: return emptyList()
        return priceArr.mapNotNull { it.jsonPrimitive.doubleOrNull?.takeIf(Double::isFinite) }
    }

    private companion object {
        const val MARKETS_ROUTE = "v3/coins/markets"
        const val MAX_BATCH_IDS = 100
        const val MAX_MARKET_CACHE_PAGES = 10
    }
}
