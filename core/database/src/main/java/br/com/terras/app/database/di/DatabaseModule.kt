package br.com.terras.app.database.di

import android.content.Context
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import br.com.terras.app.database.CryptoTrendDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    private const val DATABASE_NAME = "cryptotrend_local.db"

    private val MIGRATION_1_2 = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `portfolio_transactions` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `coinId` TEXT NOT NULL,
                    `coinSymbol` TEXT NOT NULL,
                    `coinName` TEXT NOT NULL,
                    `coinImageUrl` TEXT NOT NULL,
                    `type` TEXT NOT NULL,
                    `quantity` REAL NOT NULL,
                    `unitPrice` REAL NOT NULL,
                    `timestamp` INTEGER NOT NULL,
                    `note` TEXT NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_portfolio_transactions_coinId` ON `portfolio_transactions` (`coinId`)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_portfolio_transactions_timestamp` ON `portfolio_transactions` (`timestamp`)"
            )
        }
    }

    private val MIGRATION_3_4 = object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `ai_chart_analysis_history` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `coinId` TEXT NOT NULL,
                    `coinSymbol` TEXT NOT NULL,
                    `timeframeLabel` TEXT NOT NULL,
                    `chartTypeLabel` TEXT NOT NULL,
                    `priceFormatted` TEXT NOT NULL,
                    `dayKey` TEXT NOT NULL,
                    `createdAtMillis` INTEGER NOT NULL,
                    `reportJson` TEXT NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_ai_chart_analysis_history_coinId_dayKey` ON `ai_chart_analysis_history` (`coinId`, `dayKey`)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_ai_chart_analysis_history_dayKey` ON `ai_chart_analysis_history` (`dayKey`)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_ai_chart_analysis_history_createdAtMillis` ON `ai_chart_analysis_history` (`createdAtMillis`)"
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `ai_portfolio_analysis_history` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `createdAtMillis` INTEGER NOT NULL,
                    `totalBalanceFormatted` TEXT NOT NULL,
                    `totalInvestedFormatted` TEXT NOT NULL,
                    `totalPnLFormatted` TEXT NOT NULL,
                    `unrealizedPnLPercentFormatted` TEXT NOT NULL,
                    `assetCount` INTEGER NOT NULL,
                    `transactionCount` INTEGER NOT NULL,
                    `healthRating` TEXT NOT NULL,
                    `headline` TEXT NOT NULL,
                    `reportJson` TEXT NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_ai_portfolio_analysis_history_createdAtMillis` ON `ai_portfolio_analysis_history` (`createdAtMillis`)"
            )
        }
    }

    @Provides
    @Singleton
    fun provideCryptoTrendDatabase(
        @ApplicationContext context: Context
    ): CryptoTrendDatabase {
        return Room.databaseBuilder(
            context,
            CryptoTrendDatabase::class.java,
            DATABASE_NAME
        )
            .addMigrations(MIGRATION_1_2, MIGRATION_3_4)
            .fallbackToDestructiveMigration()
            .build()
    }
}
