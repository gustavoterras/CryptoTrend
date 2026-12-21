package br.com.terras.app.database.favorites

import kotlinx.coroutines.flow.Flow
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

interface FavoriteCoinsLocalRepository {
    fun observeFavoriteIds(): Flow<List<String>>
    fun observeIsFavorite(coinId: String): Flow<Boolean>
    suspend fun toggleFavorite(coinId: String): Boolean
    suspend fun addFavorite(coinId: String)
    suspend fun removeFavorite(coinId: String)
}

@Singleton
class FavoriteCoinsLocalRepositoryImpl @Inject constructor(
    private val dao: FavoriteCoinDao
) : FavoriteCoinsLocalRepository {

    override fun observeFavoriteIds(): Flow<List<String>> = dao.observeFavoriteIds()

    override fun observeIsFavorite(coinId: String): Flow<Boolean> =
        dao.observeIsFavorite(normalizeId(coinId))

    override suspend fun toggleFavorite(coinId: String): Boolean {
        val rawTrimmed = coinId.trim()
        val normalizedId = normalizeId(coinId)
        if (normalizedId.isEmpty()) return false
        val existsNormalized = dao.isFavorite(normalizedId)
        val existsRaw = rawTrimmed != normalizedId && dao.isFavorite(rawTrimmed)
        return if (existsNormalized || existsRaw) {
            if (existsNormalized) dao.deleteFavoriteById(normalizedId)
            if (existsRaw) dao.deleteFavoriteById(rawTrimmed)
            false
        } else {
            dao.insertFavorite(FavoriteCoinEntity(id = normalizedId))
            true
        }
    }

    override suspend fun addFavorite(coinId: String) {
        val normalizedId = normalizeId(coinId)
        if (normalizedId.isNotEmpty()) {
            dao.insertFavorite(FavoriteCoinEntity(id = normalizedId))
        }
    }

    override suspend fun removeFavorite(coinId: String) {
        val rawTrimmed = coinId.trim()
        val normalizedId = normalizeId(coinId)
        if (normalizedId.isNotEmpty()) {
            dao.deleteFavoriteById(normalizedId)
            if (rawTrimmed != normalizedId) {
                dao.deleteFavoriteById(rawTrimmed)
            }
        }
    }

    private fun normalizeId(coinId: String): String =
        coinId.trim().lowercase(Locale.US)
}
