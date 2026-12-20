package br.com.terras.app.market.network

import br.com.terras.app.coingecko.di.CoinGeckoBaseUrl
import br.com.terras.app.coingecko.di.CoinGeckoClient
import br.com.terras.app.common.onchain.CoinPlatformContract
import br.com.terras.app.market.model.MarketCoinMetadata
import br.com.terras.app.market.model.MarketPriceChange
import br.com.terras.app.market.model.MarketSentiment
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.request.url
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

interface MarketCoinMetadataService {
    suspend fun getCoinMetadata(coinId: String, forceRefresh: Boolean = false): MarketCoinMetadata?
    fun seedMetadata(metadata: MarketCoinMetadata)
}

object NoOpMarketCoinMetadataService : MarketCoinMetadataService {
    override suspend fun getCoinMetadata(coinId: String, forceRefresh: Boolean): MarketCoinMetadata? = null
    override fun seedMetadata(metadata: MarketCoinMetadata) = Unit
}

@Singleton
class MarketCoinMetadataServiceImpl @Inject constructor(
    @CoinGeckoBaseUrl private val baseUrl: String,
    @CoinGeckoClient private val client: HttpClient,
    private val json: Json
) : MarketCoinMetadataService {

    internal var nowProvider: () -> Long = { System.currentTimeMillis() }

    private data class CachedEntry(
        val metadata: MarketCoinMetadata,
        val cachedAtMillis: Long
    )

    private val cache = ConcurrentHashMap<String, CachedEntry>()

    override fun seedMetadata(metadata: MarketCoinMetadata) {
        val cleanId = metadata.coinId.trim().lowercase(Locale.US)
        if (cleanId.isEmpty()) return
        cache[cleanId] = CachedEntry(metadata.copy(coinId = cleanId), nowProvider())
    }

    override suspend fun getCoinMetadata(
        coinId: String,
        forceRefresh: Boolean
    ): MarketCoinMetadata? = withContext(Dispatchers.IO) {
        val cleanId = coinId.trim().lowercase(Locale.US)
        if (cleanId.isEmpty()) return@withContext null

        val now = nowProvider()
        val cached = cache[cleanId]
        if (!forceRefresh && cached != null && now - cached.cachedAtMillis < CACHE_TTL_MS) {
            return@withContext cached.metadata
        }

        try {
            val response = client.get {
                url("${baseUrl}v3/coins/$cleanId")
                parameter("localization", false)
                parameter("tickers", false)
                parameter("market_data", true)
                parameter("community_data", false)
                parameter("developer_data", false)
                parameter("sparkline", false)
            }
            if (response.status.value !in 200..299) {
                return@withContext cached?.metadata
            }
            val parsed = parseCoinMetadataJson(cleanId, response.bodyAsText())
            if (parsed != null) {
                cache[cleanId] = CachedEntry(parsed, nowProvider())
                parsed
            } else {
                cached?.metadata
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            cached?.metadata
        }
    }

    internal fun parseCoinMetadataJson(coinId: String, rawJson: String): MarketCoinMetadata? {
        val root = runCatching { json.parseToJsonElement(rawJson).jsonObject }.getOrNull()
            ?: return null
        val symbol = (root["symbol"] as? JsonPrimitive)?.content?.trim().orEmpty()
        val name = (root["name"] as? JsonPrimitive)?.content?.trim().orEmpty()
        val imageObj = root["image"] as? JsonObject
        val imageUrl = (imageObj?.get("large") as? JsonPrimitive)?.content
            ?: (imageObj?.get("small") as? JsonPrimitive)?.content
            ?: (imageObj?.get("thumb") as? JsonPrimitive)?.content
            ?: ""

        val marketData = root["market_data"] as? JsonObject
        val currentPriceObj = marketData?.get("current_price") as? JsonObject
        val spotPriceUsd = (currentPriceObj?.get("usd") as? JsonPrimitive)?.doubleOrNull
            ?.takeIf { it.isFinite() && it > 0.0 }
            ?: 0.0

        val priceChanges = buildList {
            readPercentage(marketData, "price_change_percentage_24h")?.let {
                add(MarketPriceChange(periodLabel = "24h", rawPercentage = it))
            }
            readPercentage(marketData, "price_change_percentage_7d")?.let {
                add(MarketPriceChange(periodLabel = "7d", rawPercentage = it))
            }
            readPercentage(marketData, "price_change_percentage_14d")?.let {
                add(MarketPriceChange(periodLabel = "14d", rawPercentage = it))
            }
            readPercentage(marketData, "price_change_percentage_30d")?.let {
                add(MarketPriceChange(periodLabel = "30d", rawPercentage = it))
            }
        }

        val upPct = (root["sentiment_votes_up_percentage"] as? JsonPrimitive)?.doubleOrNull
            ?.takeIf { it.isFinite() }
        val downPct = (root["sentiment_votes_down_percentage"] as? JsonPrimitive)?.doubleOrNull
            ?.takeIf { it.isFinite() }
        val sentiment = if (upPct != null && downPct != null && (upPct > 0.0 || downPct > 0.0)) {
            MarketSentiment(upPercentage = upPct, downPercentage = downPct)
        } else {
            null
        }

        val detailPlatforms = root["detail_platforms"] as? JsonObject
        val platforms = buildList {
            if (detailPlatforms != null) {
                for ((platformKey, value) in detailPlatforms) {
                    val obj = value as? JsonObject ?: continue
                    val address = (obj["contract_address"] as? JsonPrimitive)?.content?.trim().orEmpty()
                    if (platformKey.isNotBlank() && address.isNotBlank()) {
                        add(
                            CoinPlatformContract(
                                networkName = platformKey,
                                contractAddress = address
                            )
                        )
                    }
                }
            }
        }

        return MarketCoinMetadata(
            coinId = coinId,
            symbol = symbol.uppercase(Locale.US),
            name = name,
            imageUrl = imageUrl,
            spotPriceUsd = spotPriceUsd,
            priceChanges = priceChanges,
            sentiment = sentiment,
            platforms = platforms
        )
    }

    private fun readPercentage(obj: JsonObject?, key: String): Double? =
        (obj?.get(key) as? JsonPrimitive)?.doubleOrNull?.takeIf { it.isFinite() }

    companion object {
        private const val CACHE_TTL_MS = 5 * 60_000L
    }
}
