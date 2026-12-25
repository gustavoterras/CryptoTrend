package br.com.terras.app.simbot.data

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        SimBotAccountEntity::class,
        SimulatedTradeEntity::class,
        SimulatedLedgerEntryEntity::class,
        SimulatedTradeEventEntity::class,
        SimPairLockEntity::class,
        SimCoinCooldownEntity::class
    ],
    version = 5,
    exportSchema = false
)
abstract class SimBotDatabase : RoomDatabase() {
    abstract fun simBotDao(): SimBotDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `sim_pair_locks` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `coinId` TEXT,
                        `reason` TEXT NOT NULL,
                        `lockedUntilMillis` INTEGER NOT NULL,
                        `createdAtMillis` INTEGER NOT NULL,
                        `detail` TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_sim_pair_locks_coinId` ON `sim_pair_locks` (`coinId`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_sim_pair_locks_lockedUntilMillis` ON `sim_pair_locks` (`lockedUntilMillis`)"
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `sim_trades` ADD COLUMN `clientOrderId` TEXT")
                db.execSQL("ALTER TABLE `sim_trades` ADD COLUMN `exchangeOrderId` TEXT")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `sim_coin_cooldowns` (
                        `coinId` TEXT NOT NULL PRIMARY KEY,
                        `cooldownUntilMillis` INTEGER NOT NULL,
                        `reason` TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_sim_coin_cooldowns_cooldownUntilMillis` ON `sim_coin_cooldowns` (`cooldownUntilMillis`)"
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `sim_trades` ADD COLUMN `executionMode` TEXT NOT NULL DEFAULT 'SIMULATED'")
                db.execSQL("ALTER TABLE `sim_trades` ADD COLUMN `orderListId` INTEGER")
                db.execSQL("ALTER TABLE `sim_trades` ADD COLUMN `tp1OrderListId` INTEGER")
                db.execSQL("ALTER TABLE `sim_trades` ADD COLUMN `tp2OrderListId` INTEGER")
                db.execSQL("ALTER TABLE `sim_trades` ADD COLUMN `commissionAsset` TEXT")
                db.execSQL("ALTER TABLE `sim_trades` ADD COLUMN `commissionAmount` REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE `sim_trades` ADD COLUMN `syncStatus` TEXT NOT NULL DEFAULT 'SYNCED'")
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_sim_trades_executionMode` ON `sim_trades` (`executionMode`)"
                )
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `sim_trades` ADD COLUMN `entryHtfTrend` TEXT NOT NULL DEFAULT 'UNKNOWN'")
            }
        }
    }
}
