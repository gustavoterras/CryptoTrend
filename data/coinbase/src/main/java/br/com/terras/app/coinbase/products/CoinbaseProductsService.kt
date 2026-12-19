package br.com.terras.app.coinbase.products

import br.com.terras.app.coinbase.di.CoinbaseProductsUrl
import br.com.terras.app.network.di.DefaultHttpClient
import io.ktor.client.HttpClient
import io.ktor.client.plugins.ClientRequestException
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

interface CoinbaseProductsService {
    suspend fun getOnlineUsdProducts(): Set<String>?
    suspend fun isUsdPairAvailable(coinSymbol: String): Boolean
}

object NoOpCoinbaseProductsService : CoinbaseProductsService {
    override suspend fun getOnlineUsdProducts(): Set<String>? = null
    override suspend fun isUsdPairAvailable(coinSymbol: String): Boolean = true
}

@Singleton
class CoinbaseProductsServiceImpl @Inject constructor(
    @CoinbaseProductsUrl private val productsUrl: String,
    @DefaultHttpClient private val client: HttpClient,
    private val json: Json
) : CoinbaseProductsService {

    @Volatile
    private var cachedOnlineUsdProducts: Set<String> = emptySet()

    @Volatile
    private var productsCacheTimestampMs: Long = 0L

    private val availabilityCache = ConcurrentHashMap<String, Boolean>()

    override suspend fun getOnlineUsdProducts(): Set<String>? {
        val now = System.currentTimeMillis()
        val cached = cachedOnlineUsdProducts
        if (cached.isNotEmpty() && now - productsCacheTimestampMs < PRODUCTS_CACHE_TTL_MS) {
            return cached
        }

        return try {
            val rawBody = client.get(productsUrl).bodyAsText()
            val parsed = parseOnlineUsdProducts(rawJson = rawBody, json = json)
            if (parsed.isNotEmpty()) {
                cachedOnlineUsdProducts = parsed
                productsCacheTimestampMs = now
                parsed
            } else {
                cached.takeIf { it.isNotEmpty() }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            cached.takeIf { it.isNotEmpty() }
        }
    }

    override suspend fun isUsdPairAvailable(coinSymbol: String): Boolean {
        val cleanSymbol = coinSymbol.trim().uppercase(Locale.US)
        if (cleanSymbol.isEmpty() || cleanSymbol == QUOTE_USD) return false
        availabilityCache[cleanSymbol]?.let { return it }

        val productId = "$cleanSymbol-$QUOTE_USD"
        val now = System.currentTimeMillis()
        val cachedSet = cachedOnlineUsdProducts
        if (cachedSet.isNotEmpty() && now - productsCacheTimestampMs < PRODUCTS_CACHE_TTL_MS) {
            val available = productId in cachedSet
            availabilityCache[cleanSymbol] = available
            return available
        }

        val cleanBase = productsUrl.trimEnd('/')
        return try {
            val response = client.get("$cleanBase/$productId")
            when {
                response.status.value in 200..299 -> {
                    availabilityCache[cleanSymbol] = true
                    true
                }
                response.status == HttpStatusCode.NotFound -> {
                    availabilityCache[cleanSymbol] = false
                    false
                }
                else -> true
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: ClientRequestException) {
            if (e.response.status == HttpStatusCode.NotFound) {
                availabilityCache[cleanSymbol] = false
                false
            } else {
                true
            }
        } catch (_: Throwable) {
            true
        }
    }

    companion object {
        private const val QUOTE_USD = "USD"
        private const val PRODUCTS_CACHE_TTL_MS = 15 * 60_000L

        fun parseOnlineUsdProducts(
            rawJson: String,
            json: Json = Json { ignoreUnknownKeys = true; isLenient = true }
        ): Set<String> {
            val array = runCatching { json.parseToJsonElement(rawJson).jsonArray }.getOrNull()
                ?: return emptySet()
            val result = HashSet<String>()
            for (element in array) {
                val obj = element as? JsonObject ?: continue
                val quoteCurrency = obj["quote_currency"]?.jsonPrimitive?.contentOrNull?.uppercase(Locale.US)
                val status = obj["status"]?.jsonPrimitive?.contentOrNull?.lowercase(Locale.US)
                val id = obj["id"]?.jsonPrimitive?.contentOrNull?.uppercase(Locale.US) ?: continue
                if (quoteCurrency == QUOTE_USD && (status == null || status == "online")) {
                    result.add(id)
                }
            }
            return result
        }
    }
}

private val JsonPrimitive.contentOrNull: String?
    get() = if (isString) content else null
