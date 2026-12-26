package br.com.terras.app.simbot.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface SimBotDao {

    @Query("SELECT * FROM sim_bot_account WHERE id = 1")
    fun observeAccount(): Flow<SimBotAccountEntity?>

    @Query("SELECT * FROM sim_bot_account WHERE id = 1")
    suspend fun getAccount(): SimBotAccountEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAccount(account: SimBotAccountEntity)

    @Query("SELECT * FROM sim_trades WHERE executionMode = 'SIMULATED' ORDER BY createdAtMillis DESC")
    fun observeAllTrades(): Flow<List<SimulatedTradeEntity>>

    @Query("SELECT * FROM sim_trades WHERE executionMode = 'LIVE' ORDER BY createdAtMillis DESC")
    fun observeLiveTrades(): Flow<List<SimulatedTradeEntity>>

    @Query("SELECT * FROM sim_trades WHERE coinId = :coinId AND executionMode = 'SIMULATED' ORDER BY createdAtMillis DESC")
    fun observeTradesByCoin(coinId: String): Flow<List<SimulatedTradeEntity>>

    @Query("SELECT * FROM sim_trades WHERE coinId = :coinId AND executionMode = 'LIVE' ORDER BY createdAtMillis DESC")
    fun observeLiveTradesByCoin(coinId: String): Flow<List<SimulatedTradeEntity>>

    @Query("SELECT * FROM sim_trades WHERE status IN ('ARMED', 'OPEN', 'PARTIAL_TP1') AND isArchivedSession = 0 AND executionMode = 'SIMULATED' ORDER BY createdAtMillis DESC")
    fun observeActiveTrades(): Flow<List<SimulatedTradeEntity>>

    @Query("SELECT * FROM sim_trades WHERE status IN ('ARMED', 'OPEN', 'PARTIAL_TP1') AND isArchivedSession = 0 AND executionMode = 'SIMULATED'")
    suspend fun getActiveTrades(): List<SimulatedTradeEntity>

    @Query("SELECT * FROM sim_trades WHERE id = :id")
    suspend fun getTradeById(id: Long): SimulatedTradeEntity?

    @Query("SELECT MAX(closedAtMillis) FROM sim_trades WHERE coinId = :coinId AND isArchivedSession = 0 AND executionMode = 'SIMULATED' AND closedAtMillis IS NOT NULL AND status = 'CLOSED'")
    suspend fun getLastClosedTimestampForCoin(coinId: String): Long?

    @Query("SELECT * FROM sim_trades WHERE coinId = :coinId AND isArchivedSession = 0 AND executionMode = 'SIMULATED' AND closedAtMillis IS NOT NULL AND status = 'CLOSED' ORDER BY closedAtMillis DESC LIMIT 1")
    suspend fun getLastClosedTradeForCoin(coinId: String): SimulatedTradeEntity?

    @Query("SELECT * FROM sim_trades WHERE status = 'CLOSED' AND isArchivedSession = 0 AND executionMode = 'SIMULATED' AND closedAtMillis >= :sinceMillis ORDER BY closedAtMillis ASC")
    suspend fun getClosedTradesSince(sinceMillis: Long): List<SimulatedTradeEntity>

    @Query("SELECT * FROM sim_trades WHERE status IN ('ARMED', 'OPEN', 'PARTIAL_TP1') AND isArchivedSession = 0 AND executionMode = 'LIVE' ORDER BY createdAtMillis DESC")
    suspend fun getActiveLiveTrades(): List<SimulatedTradeEntity>

    @Query("SELECT * FROM sim_trades WHERE coinId = :coinId AND isArchivedSession = 0 AND executionMode = 'LIVE' AND closedAtMillis IS NOT NULL AND status = 'CLOSED' ORDER BY closedAtMillis DESC LIMIT 1")
    suspend fun getLastClosedLiveTradeForCoin(coinId: String): SimulatedTradeEntity?

    @Query("SELECT * FROM sim_trades WHERE status = 'CLOSED' AND isArchivedSession = 0 AND executionMode = 'LIVE' AND closedAtMillis >= :sinceMillis ORDER BY closedAtMillis ASC")
    suspend fun getClosedLiveTradesSince(sinceMillis: Long): List<SimulatedTradeEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTrade(trade: SimulatedTradeEntity): Long

    @Update
    suspend fun updateTrade(trade: SimulatedTradeEntity)

    @Query("UPDATE sim_trades SET hadAppPause = 1 WHERE status IN ('OPEN', 'PARTIAL_TP1') AND isArchivedSession = 0 AND executionMode = 'SIMULATED'")
    suspend fun markOpenTradesHadAppPause()

    @Query("UPDATE sim_trades SET isArchivedSession = 1 WHERE isArchivedSession = 0 AND executionMode = 'SIMULATED'")
    suspend fun archiveCurrentSessionTrades()

    @Query("DELETE FROM sim_trades WHERE executionMode = 'SIMULATED'")
    suspend fun deleteAllSimulatedTrades()

    @Query("DELETE FROM sim_trades")
    suspend fun deleteAllTrades()

    @Query("SELECT * FROM sim_ledger_entries ORDER BY timestampMillis DESC")
    fun observeLedgerEntries(): Flow<List<SimulatedLedgerEntryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLedgerEntry(entry: SimulatedLedgerEntryEntity): Long

    @Query("DELETE FROM sim_ledger_entries")
    suspend fun deleteAllLedgerEntries()

    @Query("SELECT * FROM sim_trade_events WHERE tradeId = :tradeId ORDER BY timestampMillis ASC")
    fun observeEventsForTrade(tradeId: Long): Flow<List<SimulatedTradeEventEntity>>

    @Query("SELECT * FROM sim_trade_events WHERE type IN ('CANCELLED', 'EXPIRED') ORDER BY timestampMillis DESC")
    fun observeTerminalNonFilledEvents(): Flow<List<SimulatedTradeEventEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEvent(event: SimulatedTradeEventEntity): Long

    @Query("DELETE FROM sim_trade_events WHERE tradeId IN (SELECT id FROM sim_trades WHERE executionMode = 'SIMULATED')")
    suspend fun deleteSimulatedTradeEvents()

    @Query("DELETE FROM sim_trade_events")
    suspend fun deleteAllEvents()

    @Transaction
    suspend fun commitExecution(
        account: SimBotAccountEntity,
        trade: SimulatedTradeEntity,
        ledgerEntries: List<SimulatedLedgerEntryEntity>,
        events: List<SimulatedTradeEventEntity>,
        isNewTrade: Boolean
    ): Long {
        upsertAccount(account)
        val tradeId = if (isNewTrade) {
            insertTrade(trade)
        } else {
            updateTrade(trade)
            trade.id
        }
        ledgerEntries.forEach { entry ->
            insertLedgerEntry(entry.copy(tradeId = tradeId))
        }
        events.forEach { event ->
            insertEvent(event.copy(tradeId = tradeId))
        }
        return tradeId
    }

    @Transaction
    suspend fun commitLiveTrade(
        trade: SimulatedTradeEntity,
        events: List<SimulatedTradeEventEntity>,
        isNewTrade: Boolean
    ): Long {
        val liveTrade = trade.copy(executionMode = "LIVE")
        val tradeId = if (isNewTrade) {
            insertTrade(liveTrade)
        } else {
            updateTrade(liveTrade)
            liveTrade.id
        }
        events.forEach { event ->
            insertEvent(event.copy(tradeId = tradeId))
        }
        return tradeId
    }

    @Query("SELECT * FROM sim_pair_locks WHERE lockedUntilMillis > :nowMillis ORDER BY lockedUntilMillis DESC")
    suspend fun getActivePairLocks(nowMillis: Long): List<SimPairLockEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPairLock(lock: SimPairLockEntity): Long

    @Query("DELETE FROM sim_pair_locks WHERE lockedUntilMillis <= :nowMillis")
    suspend fun deleteExpiredPairLocks(nowMillis: Long)

    @Query("DELETE FROM sim_pair_locks")
    suspend fun deleteAllPairLocks()

    @Query("SELECT cooldownUntilMillis FROM sim_coin_cooldowns WHERE coinId = :coinId AND cooldownUntilMillis > :nowMillis LIMIT 1")
    suspend fun getActiveCoinCooldownUntil(coinId: String, nowMillis: Long): Long?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCoinCooldown(cooldown: SimCoinCooldownEntity)

    @Query("DELETE FROM sim_coin_cooldowns WHERE cooldownUntilMillis <= :nowMillis")
    suspend fun deleteExpiredCoinCooldowns(nowMillis: Long)

    @Query("DELETE FROM sim_coin_cooldowns")
    suspend fun deleteAllCoinCooldowns()

    @Transaction
    suspend fun resetSession(
        newAccount: SimBotAccountEntity,
        resetLedgerEntry: SimulatedLedgerEntryEntity,
        keepReportHistory: Boolean
    ) {
        if (keepReportHistory) {
            archiveCurrentSessionTrades()
        } else {
            // Delete simulated events before simulated trades so the subquery resolves cleanly.
            // Binance LIVE trades (executionMode = 'LIVE') and their events are preserved.
            deleteSimulatedTradeEvents()
            deleteAllSimulatedTrades()
            deleteAllLedgerEntries()
            deleteAllPairLocks()
            deleteAllCoinCooldowns()
        }
        upsertAccount(newAccount)
        insertLedgerEntry(resetLedgerEntry)
    }
}
