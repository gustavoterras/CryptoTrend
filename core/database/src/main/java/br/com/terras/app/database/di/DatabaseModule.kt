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

    private val MIGRATION_4_5 = object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `price_alerts` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `coinId` TEXT NOT NULL,
                    `coinSymbol` TEXT NOT NULL,
                    `coinName` TEXT NOT NULL,
                    `coinImageUrl` TEXT NOT NULL,
                    `vsCurrency` TEXT NOT NULL,
                    `direction` TEXT NOT NULL,
                    `targetPrice` REAL NOT NULL,
                    `isEnabled` INTEGER NOT NULL,
                    `createdAtMillis` INTEGER NOT NULL,
                    `triggeredAtMillis` INTEGER,
                    `lastTriggeredPrice` REAL
                )
                """.trimIndent()
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_price_alerts_coinId` ON `price_alerts` (`coinId`)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_price_alerts_isEnabled_createdAtMillis` ON `price_alerts` (`isEnabled`, `createdAtMillis`)"
            )
        }
    }

    private val MIGRATION_5_6 = object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `ai_comparison_analysis_history` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `createdAtMillis` INTEGER NOT NULL,
                    `sideALabel` TEXT NOT NULL,
                    `sideBLabel` TEXT NOT NULL,
                    `sideBSubtitle` TEXT NOT NULL,
                    `sideATotalFormatted` TEXT NOT NULL,
                    `sideBTotalFormatted` TEXT NOT NULL,
                    `payloadSha256` TEXT NOT NULL,
                    `headline` TEXT NOT NULL,
                    `reportJson` TEXT NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_ai_comparison_analysis_history_createdAtMillis` ON `ai_comparison_analysis_history` (`createdAtMillis`)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_ai_comparison_analysis_history_payloadSha256` ON `ai_comparison_analysis_history` (`payloadSha256`)"
            )
        }
    }

    private val MIGRATION_6_7 = object : Migration(6, 7) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `whale_watchlist_entries` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `address` TEXT NOT NULL,
                    `maskedAddress` TEXT NOT NULL,
                    `label` TEXT NOT NULL,
                    `network` TEXT NOT NULL,
                    `coinId` TEXT,
                    `createdAtMillis` INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_whale_watchlist_entries_coinId` ON `whale_watchlist_entries` (`coinId`)"
            )
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_whale_watchlist_entries_address_network` ON `whale_watchlist_entries` (`address`, `network`)"
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `ai_whale_analysis_history` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `coinId` TEXT NOT NULL,
                    `coinSymbol` TEXT NOT NULL,
                    `createdAtMillis` INTEGER NOT NULL,
                    `minThresholdUsd` REAL NOT NULL,
                    `spotPriceFormatted` TEXT NOT NULL,
                    `payloadSha256` TEXT NOT NULL,
                    `headline` TEXT NOT NULL,
                    `reportJson` TEXT NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_ai_whale_analysis_history_coinId_createdAtMillis` ON `ai_whale_analysis_history` (`coinId`, `createdAtMillis`)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_ai_whale_analysis_history_payloadSha256` ON `ai_whale_analysis_history` (`payloadSha256`)"
            )
        }
    }

    private val MIGRATION_7_8 = object : Migration(7, 8) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `confluence_alerts` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `coinId` TEXT NOT NULL,
                    `coinSymbol` TEXT NOT NULL,
                    `coinName` TEXT NOT NULL,
                    `coinImageUrl` TEXT NOT NULL,
                    `tradeType` TEXT NOT NULL,
                    `horizon` TEXT NOT NULL,
                    `condition` TEXT NOT NULL,
                    `targetScore` INTEGER NOT NULL,
                    `repeatEnabled` INTEGER NOT NULL,
                    `repeatIntervalMinutes` INTEGER NOT NULL,
                    `isEnabled` INTEGER NOT NULL,
                    `createdAtMillis` INTEGER NOT NULL,
                    `triggeredAtMillis` INTEGER,
                    `lastTriggeredScore` INTEGER,
                    `triggerCount` INTEGER NOT NULL DEFAULT 0
                )
                """.trimIndent()
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_confluence_alerts_coinId` ON `confluence_alerts` (`coinId`)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_confluence_alerts_isEnabled_createdAtMillis` ON `confluence_alerts` (`isEnabled`, `createdAtMillis`)"
            )
        }
    }

    private val MIGRATION_8_9 = object : Migration(8, 9) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "ALTER TABLE `price_alerts` ADD COLUMN `repeatEnabled` INTEGER NOT NULL DEFAULT 0"
            )
            db.execSQL(
                "ALTER TABLE `price_alerts` ADD COLUMN `repeatIntervalMinutes` INTEGER NOT NULL DEFAULT 15"
            )
        }
    }

    private val MIGRATION_9_10 = object : Migration(9, 10) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `chart_indicator_active_state` (
                    `id` INTEGER NOT NULL,
                    `activeOverlay` TEXT NOT NULL,
                    `isVwapEnabled` INTEGER NOT NULL,
                    `isVolumeEnabled` INTEGER NOT NULL,
                    `isRsiEnabled` INTEGER NOT NULL,
                    `isWallsEnabled` INTEGER NOT NULL,
                    `configJson` TEXT NOT NULL,
                    `activeProfileId` INTEGER,
                    `updatedAtMillis` INTEGER NOT NULL,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `chart_indicator_profiles` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `name` TEXT NOT NULL,
                    `activeOverlay` TEXT NOT NULL,
                    `isVwapEnabled` INTEGER NOT NULL,
                    `isVolumeEnabled` INTEGER NOT NULL,
                    `isRsiEnabled` INTEGER NOT NULL,
                    `isWallsEnabled` INTEGER NOT NULL,
                    `configJson` TEXT NOT NULL,
                    `createdAtMillis` INTEGER NOT NULL,
                    `updatedAtMillis` INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_chart_indicator_profiles_updatedAtMillis` ON `chart_indicator_profiles` (`updatedAtMillis`)"
            )
        }
    }

    private val MIGRATION_10_11 = object : Migration(10, 11) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "ALTER TABLE `portfolio_transactions` ADD COLUMN `quoteCurrency` TEXT NOT NULL DEFAULT 'usd'"
            )
        }
    }

    private val MIGRATION_11_12 = object : Migration(11, 12) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "ALTER TABLE `chart_indicator_active_state` ADD COLUMN `isKeltnerEnabled` INTEGER NOT NULL DEFAULT 0"
            )
            db.execSQL(
                "ALTER TABLE `chart_indicator_active_state` ADD COLUMN `isFibonacciEnabled` INTEGER NOT NULL DEFAULT 0"
            )
            db.execSQL(
                "ALTER TABLE `chart_indicator_profiles` ADD COLUMN `isKeltnerEnabled` INTEGER NOT NULL DEFAULT 0"
            )
            db.execSQL(
                "ALTER TABLE `chart_indicator_profiles` ADD COLUMN `isFibonacciEnabled` INTEGER NOT NULL DEFAULT 0"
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
            .addMigrations(
                MIGRATION_1_2,
                MIGRATION_3_4,
                MIGRATION_4_5,
                MIGRATION_5_6,
                MIGRATION_6_7,
                MIGRATION_7_8,
                MIGRATION_8_9,
                MIGRATION_9_10,
                MIGRATION_10_11,
                MIGRATION_11_12
            )
            .fallbackToDestructiveMigration()
            .build()
    }
}
