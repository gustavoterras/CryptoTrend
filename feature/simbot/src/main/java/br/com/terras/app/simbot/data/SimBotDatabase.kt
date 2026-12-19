package br.com.terras.app.simbot.data

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        SimBotAccountEntity::class,
        SimulatedTradeEntity::class,
        SimulatedLedgerEntryEntity::class,
        SimulatedTradeEventEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class SimBotDatabase : RoomDatabase() {
    abstract fun simBotDao(): SimBotDao
}
