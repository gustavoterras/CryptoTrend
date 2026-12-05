package br.com.terras.app.search.data

import br.com.terras.app.database.cache.ListCacheStore
import br.com.terras.app.database.cache.NoOpListCacheStore
import br.com.terras.app.database.cache.decodeOrNull
import br.com.terras.app.database.cache.encodePayload
import br.com.terras.app.network.resilience.NetworkCircuitBreaker
import br.com.terras.app.network.resilience.NoOpNetworkCircuitBreaker
import br.com.terras.app.network.resilience.ProviderId
import br.com.terras.app.search.data.model.SearchResponse
import br.com.terras.app.search.network.ApiServiceSearch
import kotlinx.coroutines.CancellationException
import java.util.Locale
import javax.inject.Inject

interface SearchRepository {
    suspend fun searchCoins(query: String): Result<SearchResponse>
}

class SearchRepositoryImpl @Inject constructor(
    private val api: ApiServiceSearch,
    private val cacheStore: ListCacheStore = NoOpListCacheStore,
    private val circuitBreaker: NetworkCircuitBreaker = NoOpNetworkCircuitBreaker
) : SearchRepository {

    override suspend fun searchCoins(query: String): Result<SearchResponse> {
        val normalized = query.trim().lowercase(Locale.US)
        val key = "search_coins:$normalized"

        val snapshot = cacheStore.getSnapshot(key)
        val cached = snapshot?.let { cacheStore.decodeOrNull<SearchResponse>(it.payloadJson) }
        if (snapshot != null && cached != null) {
            val age = cacheStore.currentTimeMillis() - snapshot.fetchedAtMillis
            if (age <= SEARCH_TTL_MILLIS) {
                return Result.success(cached)
            }
        }

        return cacheStore.singleFlight(key) {
            try {
                val response = circuitBreaker.execute(ProviderId.COINGECKO) {
                    api.searchCoins(query)
                }
                cacheStore.putSnapshot(
                    cacheKey = key,
                    category = CATEGORY_SEARCH,
                    currency = "global",
                    payloadJson = cacheStore.encodePayload(response)
                )
                Result.success(response)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (cached != null) {
                    Result.success(cached)
                } else {
                    Result.failure(e)
                }
            }
        }
    }

    internal companion object {
        internal const val CATEGORY_SEARCH = "search_coins"
        internal const val SEARCH_TTL_MILLIS = 10 * 60_000L
    }
}