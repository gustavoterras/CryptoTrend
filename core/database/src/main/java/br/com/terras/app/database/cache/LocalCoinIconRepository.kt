package br.com.terras.app.database.cache

import br.com.terras.app.database.portfolio.PortfolioTransactionDao
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

interface LocalCoinIconRepository {
    suspend fun getCachedIconsBySymbol(): Map<String, String>
}

object NoOpLocalCoinIconRepository : LocalCoinIconRepository {
    override suspend fun getCachedIconsBySymbol(): Map<String, String> = emptyMap()
}

@Singleton
class LocalCoinIconRepositoryImpl @Inject constructor(
    private val listCacheDao: ListCacheDao,
    private val portfolioTransactionDao: PortfolioTransactionDao
) : LocalCoinIconRepository {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    override suspend fun getCachedIconsBySymbol(): Map<String, String> {
        val icons = LinkedHashMap<String, String>()

        // 1. CoinGecko cached market/trending/RWA snapshots stored locally in Room
        val entries = runCatching { listCacheDao.getCoinIconEntries() }.getOrDefault(emptyList())
        // Process coins_market first (page 1 before page 2..10) so market-cap leaders win ties
        val orderedEntries = entries.sortedWith(
            compareBy<ListCacheEntity>(
                {
                    when (it.category) {
                        "coins_market" -> 0
                        "trending" -> 1
                        else -> 2
                    }
                },
                {
                    Regex("""page_(\d+)""").find(it.cacheKey)?.groupValues?.get(1)?.toIntOrNull()
                        ?: Int.MAX_VALUE
                },
                { it.cacheKey }
            )
        )
        orderedEntries.forEach { entry ->
            extractIconsFromJson(entry.payloadJson, icons)
        }

        // 2. Coin image URLs saved in local portfolio transactions
        val txIcons = runCatching { portfolioTransactionDao.getSavedCoinIcons() }.getOrDefault(emptyList())
        txIcons.forEach { row ->
            putIfValid(icons, row.coinSymbol, row.coinImageUrl)
        }

        return icons
    }

    private fun extractIconsFromJson(payloadJson: String, target: MutableMap<String, String>) {
        val root = runCatching { json.parseToJsonElement(payloadJson) }.getOrNull() ?: return
        when (root) {
            is JsonArray -> extractFromCoinArray(root, target)
            is JsonObject -> extractFromTrendingObject(root, target)
            else -> Unit
        }
    }

    private fun extractFromCoinArray(array: JsonArray, target: MutableMap<String, String>) {
        array.forEach { element ->
            val obj = element as? JsonObject ?: return@forEach
            val symbol = obj["symbol"]?.jsonPrimitive?.contentOrNull
            val image = obj["image"]?.jsonPrimitive?.contentOrNull
            putIfValid(target, symbol, image)
        }
    }

    private fun extractFromTrendingObject(obj: JsonObject, target: MutableMap<String, String>) {
        val coins = runCatching { obj["coins"]?.jsonArray }.getOrNull() ?: return
        coins.forEach { wrapper ->
            val item = runCatching { wrapper.jsonObject["item"]?.jsonObject }.getOrNull() ?: return@forEach
            val symbol = item["symbol"]?.jsonPrimitive?.contentOrNull
            val image = item["large"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                ?: item["small"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                ?: item["thumb"]?.jsonPrimitive?.contentOrNull
            putIfValid(target, symbol, image)
        }
    }

    private fun putIfValid(
        target: MutableMap<String, String>,
        rawSymbol: String?,
        rawUrl: String?
    ) {
        val symbol = rawSymbol?.trim()?.uppercase(Locale.US)?.takeIf { it.isNotEmpty() } ?: return
        val url = rawUrl?.trim()?.takeIf {
            it.startsWith("https://", ignoreCase = true) ||
                it.startsWith("http://", ignoreCase = true)
        } ?: return
        target.putIfAbsent(symbol, url)
    }
}
