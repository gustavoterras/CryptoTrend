package br.com.terras.app.database

import androidx.room.Database
import androidx.room.RoomDatabase
import br.com.terras.app.database.ai.AiAnalysisHistoryDao
import br.com.terras.app.database.ai.AiChartAnalysisHistoryEntity
import br.com.terras.app.database.ai.AiComparisonAnalysisHistoryEntity
import br.com.terras.app.database.ai.AiPortfolioAnalysisHistoryEntity
import br.com.terras.app.database.alerts.PriceAlertDao
import br.com.terras.app.database.alerts.PriceAlertEntity
import br.com.terras.app.database.cache.ListCacheDao
import br.com.terras.app.database.cache.ListCacheEntity
import br.com.terras.app.database.favorites.FavoriteCoinDao
import br.com.terras.app.database.favorites.FavoriteCoinEntity
import br.com.terras.app.database.portfolio.PortfolioTransactionDao
import br.com.terras.app.database.portfolio.PortfolioTransactionEntity

@Database(
    entities = [
        FavoriteCoinEntity::class,
        PortfolioTransactionEntity::class,
        ListCacheEntity::class,
        AiChartAnalysisHistoryEntity::class,
        AiPortfolioAnalysisHistoryEntity::class,
        AiComparisonAnalysisHistoryEntity::class,
        PriceAlertEntity::class
    ],
    version = 6,
    exportSchema = false
)
abstract class CryptoTrendDatabase : RoomDatabase() {
    abstract fun favoriteCoinDao(): FavoriteCoinDao
    abstract fun portfolioTransactionDao(): PortfolioTransactionDao
    abstract fun listCacheDao(): ListCacheDao
    abstract fun aiAnalysisHistoryDao(): AiAnalysisHistoryDao
    abstract fun priceAlertDao(): PriceAlertDao
}
