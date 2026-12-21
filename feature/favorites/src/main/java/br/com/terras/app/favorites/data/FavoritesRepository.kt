package br.com.terras.app.favorites.data

import br.com.terras.app.coingecko.price.CoinGeckoSimplePriceService
import br.com.terras.app.coingecko.price.NoOpCoinGeckoSimplePriceService
import br.com.terras.app.common.currentVsCurrency
import br.com.terras.app.database.cache.ListCacheStore
import br.com.terras.app.database.cache.NoOpListCacheStore
import br.com.terras.app.database.cache.decodeOrNull
import br.com.terras.app.database.cache.encodePayload
import br.com.terras.app.favorites.data.model.CoinsResponse
import br.com.terras.app.favorites.network.ApiServiceFavorites
import kotlinx.coroutines.CancellationException
import java.util.Locale
import javax.inject.Inject

interface FavoritesRepository {
    suspend fun getCoinsByIds(ids: List<String>): Result<List<CoinsResponse>>

    suspend fun getCachedCoinsByIds(ids: List<String>): List<CoinsResponse>? = null
    suspend fun getCoinsByIds(ids: List<String>, forceRefresh: Boolean): Result<List<CoinsResponse>> =
        getCoinsByIds(ids)
}

class FavoritesRepositoryImpl @Inject constructor(
    private val api: ApiServiceFavorites,
    private val simplePriceService: CoinGeckoSimplePriceService = NoOpCoinGeckoSimplePriceService,
    private val cacheStore: ListCacheStore = NoOpListCacheStore
) : FavoritesRepository {

    override suspend fun getCoinsByIds(ids: List<String>): Result<List<CoinsResponse>> =
        getCoinsByIds(ids = ids, forceRefresh = false)

    override suspend fun getCachedCoinsByIds(ids: List<String>): List<CoinsResponse>? {
        val requestIds = normalizeRequestIds(ids)
        val sortedIds = requestIds.sorted()
        if (sortedIds.isEmpty()) return emptyList()
        val currency = currentVsCurrency()
        val key = favoritesKey(sortedIds, currency)
        val exactCached = cacheStore.getSnapshot(key)
            ?.let { cacheStore.decodeOrNull<List<CoinsResponse>>(it.payloadJson) }
        if (exactCached != null && exactCached.size >= sortedIds.size) {
            return exactCached
        }
        val fallbackById = LinkedHashMap<String, CoinsResponse>()
        exactCached?.forEach { coin ->
            fallbackById[normalizeId(coin.id)] = coin
        }
        collectFallbackCoins(sortedIds, currency, fallbackById)
        return requestIds.mapNotNull { fallbackById[it] }.takeIf { it.isNotEmpty() }
    }

    override suspend fun getCoinsByIds(
        ids: List<String>,
        forceRefresh: Boolean
    ): Result<List<CoinsResponse>> {
        val requestIds = normalizeRequestIds(ids)
        val sortedIds = requestIds.sorted()
        if (sortedIds.isEmpty()) return Result.success(emptyList())

        val currency = currentVsCurrency()
        val key = favoritesKey(sortedIds, currency)

        if (forceRefresh) {
            return cacheStore.singleFlight("$key:force") {
                fetchAndCacheFavorites(requestIds, sortedIds, key, currency, fallbackSnapshot = null)
            }
        }

        val snapshot = cacheStore.getSnapshot(key)
        val cached = snapshot?.let { cacheStore.decodeOrNull<List<CoinsResponse>>(it.payloadJson) }
        if (snapshot != null && cached != null) {
            val now = cacheStore.currentTimeMillis()
            val structuralAge = now - snapshot.fetchedAtMillis
            val priceAge = now - snapshot.priceUpdatedAtMillis
            if (structuralAge <= FAVORITES_LIST_TTL_MILLIS) {
                if (priceAge <= PRICE_TTL_MILLIS) {
                    return Result.success(cached)
                }
                return overlaySimplePrices(key, currency, cached)
            }
            return cacheStore.singleFlight(key) {
                fetchAndCacheFavorites(requestIds, sortedIds, key, currency, fallbackSnapshot = cached)
            }
        }

        return cacheStore.singleFlight(key) {
            fetchAndCacheFavorites(requestIds, sortedIds, key, currency, fallbackSnapshot = null)
        }
    }

    private suspend fun fetchAndCacheFavorites(
        requestIds: List<String>,
        sortedIds: List<String>,
        key: String,
        currency: String,
        fallbackSnapshot: List<CoinsResponse>?
    ): Result<List<CoinsResponse>> {
        return try {
            val response = api.getCoinsByIds(requestIds.joinToString(","))
            if (response.isNotEmpty()) {
                cacheStore.putSnapshot(
                    cacheKey = key,
                    category = CATEGORY_FAVORITES,
                    currency = currency,
                    payloadJson = cacheStore.encodePayload(response)
                )
                saveToFavoritesIndex(currency, response)
                Result.success(response)
            } else {
                val fallback = fallbackSnapshot?.takeIf { it.isNotEmpty() }
                    ?: getCachedFallbackCoins(requestIds, sortedIds, currency)
                if (fallback != null) {
                    Result.success(fallback)
                } else {
                    Result.success(response)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val fallback = fallbackSnapshot?.takeIf { it.isNotEmpty() }
                ?: getCachedFallbackCoins(requestIds, sortedIds, currency)
            if (fallback != null) {
                Result.success(fallback)
            } else {
                Result.failure(e)
            }
        }
    }

    private suspend fun saveToFavoritesIndex(currency: String, coins: List<CoinsResponse>) {
        val indexKey = favoritesIndexKey(currency)
        val merged = LinkedHashMap<String, CoinsResponse>()
        cacheStore.getSnapshot(indexKey)
            ?.let { cacheStore.decodeOrNull<List<CoinsResponse>>(it.payloadJson) }
            ?.forEach { existing ->
                val id = normalizeId(existing.id)
                if (id.isNotEmpty()) merged[id] = existing
            }
        coins.forEach { fresh ->
            val id = normalizeId(fresh.id)
            if (id.isNotEmpty()) merged[id] = fresh
        }
        cacheStore.putSnapshot(
            cacheKey = indexKey,
            category = CATEGORY_FAVORITES_INDEX,
            currency = currency,
            payloadJson = cacheStore.encodePayload(merged.values.toList())
        )
    }

    private suspend fun getCachedFallbackCoins(
        requestIds: List<String>,
        sortedIds: List<String>,
        currency: String
    ): List<CoinsResponse>? {
        val byId = LinkedHashMap<String, CoinsResponse>()
        collectFallbackCoins(sortedIds, currency, byId)
        return requestIds.mapNotNull { byId[it] }.takeIf { it.isNotEmpty() }
    }

    private suspend fun collectFallbackCoins(
        sortedIds: List<String>,
        currency: String,
        out: MutableMap<String, CoinsResponse>
    ) {
        val needed = sortedIds.filterTo(LinkedHashSet()) { it !in out }
        if (needed.isEmpty()) return

        cacheStore.getSnapshot(favoritesIndexKey(currency))
            ?.let { cacheStore.decodeOrNull<List<CoinsResponse>>(it.payloadJson) }
            ?.forEach { coin ->
                val id = normalizeId(coin.id)
                if (id in needed) {
                    out[id] = coin
                    needed.remove(id)
                }
            }
        if (needed.isEmpty()) return

        for (page in 1..MAX_MARKET_CACHE_PAGES) {
            val marketSnapshot = cacheStore.getSnapshot(coinsMarketKey(page, currency)) ?: continue
            val coins = cacheStore.decodeOrNull<List<CoinsResponse>>(marketSnapshot.payloadJson) ?: continue
            coins.forEach { coin ->
                val id = normalizeId(coin.id)
                if (id in needed) {
                    out[id] = coin
                    needed.remove(id)
                }
            }
            if (needed.isEmpty()) return
        }
    }

    private suspend fun overlaySimplePrices(
        key: String,
        currency: String,
        cachedList: List<CoinsResponse>
    ): Result<List<CoinsResponse>> {
        return cacheStore.singleFlight("$key:price_overlay") {
            val updatedList = try {
                val ids = cachedList.map { it.id }
                val quotes = simplePriceService.getSimplePrices(ids, currency)
                if (quotes.isEmpty()) {
                    cachedList
                } else {
                    cachedList.map { coin ->
                        val fresh = quotes[coin.id] ?: return@map coin
                        coin.copy(
                            price = fresh.price,
                            priceChangePercentage = fresh.change24h ?: coin.priceChangePercentage
                        )
                    }.also { merged ->
                        cacheStore.updatePricesOnly(
                            cacheKey = key,
                            updatedPayloadJson = cacheStore.encodePayload(merged),
                            priceUpdatedAtMillis = cacheStore.currentTimeMillis()
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                cachedList
            }
            Result.success(updatedList)
        }
    }

    private fun normalizeRequestIds(ids: List<String>): List<String> =
        ids.asSequence()
            .map(::normalizeId)
            .filter { it.isNotEmpty() }
            .distinct()
            .toList()

    private fun normalizeId(id: String): String =
        id.trim().lowercase(Locale.US)

    private fun favoritesKey(sortedIds: List<String>, currency: String): String =
        "favorites:${sortedIds.joinToString(",")}:$currency"

    private fun favoritesIndexKey(currency: String): String =
        "favorites_index:$currency"

    private fun coinsMarketKey(page: Int, currency: String): String =
        "coins_market:page_${page}:$currency"

    internal companion object {
        const val CATEGORY_FAVORITES = "favorites"
        const val CATEGORY_FAVORITES_INDEX = "favorites_index"
        const val FAVORITES_LIST_TTL_MILLIS = 10 * 60_000L
        const val PRICE_TTL_MILLIS = 60_000L
        private const val MAX_MARKET_CACHE_PAGES = 10
    }
}