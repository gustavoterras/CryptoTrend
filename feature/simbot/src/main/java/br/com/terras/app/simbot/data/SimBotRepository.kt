package br.com.terras.app.simbot.data

import br.com.terras.app.simbot.domain.SimBotAccount
import br.com.terras.app.simbot.domain.SimBotAccountStatus
import br.com.terras.app.simbot.domain.SimBotPauseReason
import br.com.terras.app.simbot.domain.SimBotRiskProfile
import br.com.terras.app.simbot.domain.SimLedgerEntryType
import br.com.terras.app.simbot.domain.SimPairLock
import br.com.terras.app.simbot.domain.SimPairLockReason
import br.com.terras.app.simbot.domain.SimPillarSnapshot
import br.com.terras.app.simbot.domain.SimTradeCloseReason
import br.com.terras.app.simbot.domain.SimTradeDirection
import br.com.terras.app.simbot.domain.SimTradeEventType
import br.com.terras.app.simbot.domain.SimTradeStatus
import br.com.terras.app.simbot.domain.SimulatedLedgerEntry
import br.com.terras.app.simbot.domain.SimulatedTrade
import br.com.terras.app.simbot.domain.SimulatedTradeEvent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

interface SimBotRepository {
    fun observeAccount(): Flow<SimBotAccount?>
    suspend fun getAccount(): SimBotAccount?
    suspend fun saveAccount(account: SimBotAccount)

    fun observeAllTrades(): Flow<List<SimulatedTrade>>
    fun observeLiveTrades(): Flow<List<SimulatedTrade>> = kotlinx.coroutines.flow.flowOf(emptyList())
    fun observeTradesByCoin(coinId: String): Flow<List<SimulatedTrade>>
    fun observeLiveTradesByCoin(coinId: String): Flow<List<SimulatedTrade>> =
        kotlinx.coroutines.flow.flowOf(emptyList())
    fun observeActiveTrades(): Flow<List<SimulatedTrade>>
    suspend fun getActiveTrades(): List<SimulatedTrade>
    suspend fun getTradeById(id: Long): SimulatedTrade?
    suspend fun getLastClosedTimestampForCoin(coinId: String): Long?
    suspend fun getLastClosedTradeForCoin(coinId: String): SimulatedTrade? = null
    suspend fun getClosedTradesSince(sinceMillis: Long): List<SimulatedTrade> = emptyList()
    suspend fun getActiveLiveTrades(): List<SimulatedTrade> = emptyList()
    suspend fun getLastClosedLiveTradeForCoin(coinId: String): SimulatedTrade? = null
    suspend fun getClosedLiveTradesSince(sinceMillis: Long): List<SimulatedTrade> = emptyList()
    suspend fun updateTrade(trade: SimulatedTrade)
    suspend fun markOpenTradesHadAppPause()

    fun observeLedgerEntries(): Flow<List<SimulatedLedgerEntry>>
    fun observeEventsForTrade(tradeId: Long): Flow<List<SimulatedTradeEvent>>
    fun observeTerminalNonFilledEvents(): Flow<List<SimulatedTradeEvent>> = kotlinx.coroutines.flow.flowOf(emptyList())

    suspend fun commitExecution(
        account: SimBotAccount,
        trade: SimulatedTrade,
        ledgerEntries: List<SimulatedLedgerEntry>,
        events: List<SimulatedTradeEvent>,
        isNewTrade: Boolean
    ): Long

    suspend fun commitLiveTrade(
        trade: SimulatedTrade,
        events: List<SimulatedTradeEvent>,
        isNewTrade: Boolean
    ): Long = 0L

    suspend fun resetSession(
        newAccount: SimBotAccount,
        resetLedgerEntry: SimulatedLedgerEntry,
        keepReportHistory: Boolean
    )

    suspend fun getActivePairLocks(nowMillis: Long): List<SimPairLock> = emptyList()
    suspend fun savePairLock(lock: SimPairLock): Long = 0L
    suspend fun pruneExpiredPairLocks(nowMillis: Long) = Unit

    suspend fun getActiveCoinCooldownUntil(coinId: String, nowMillis: Long): Long? = null
    suspend fun saveCoinCooldown(coinId: String, cooldownUntilMillis: Long, reason: String) = Unit
    suspend fun pruneExpiredCoinCooldowns(nowMillis: Long) = Unit
    suspend fun clearAllCoinCooldowns() = Unit
}

@Singleton
class SimBotRepositoryImpl @Inject constructor(
    private val dao: SimBotDao
) : SimBotRepository {

    private val json = Json { ignoreUnknownKeys = true }

    override fun observeAccount(): Flow<SimBotAccount?> =
        dao.observeAccount().map { it?.toDomain() }

    override suspend fun getAccount(): SimBotAccount? =
        dao.getAccount()?.toDomain()

    override suspend fun saveAccount(account: SimBotAccount) {
        dao.upsertAccount(account.toEntity())
    }

    override fun observeAllTrades(): Flow<List<SimulatedTrade>> =
        dao.observeAllTrades().map { list -> list.map { it.toDomain() } }

    override fun observeLiveTrades(): Flow<List<SimulatedTrade>> =
        dao.observeLiveTrades().map { list -> list.map { it.toDomain() } }

    override fun observeTradesByCoin(coinId: String): Flow<List<SimulatedTrade>> =
        dao.observeTradesByCoin(coinId).map { list -> list.map { it.toDomain() } }

    override fun observeLiveTradesByCoin(coinId: String): Flow<List<SimulatedTrade>> =
        dao.observeLiveTradesByCoin(coinId).map { list -> list.map { it.toDomain() } }

    override fun observeActiveTrades(): Flow<List<SimulatedTrade>> =
        dao.observeActiveTrades().map { list -> list.map { it.toDomain() } }

    override suspend fun getActiveTrades(): List<SimulatedTrade> =
        dao.getActiveTrades().map { it.toDomain() }

    override suspend fun getTradeById(id: Long): SimulatedTrade? =
        dao.getTradeById(id)?.toDomain()

    override suspend fun getLastClosedTimestampForCoin(coinId: String): Long? =
        dao.getLastClosedTimestampForCoin(coinId)

    override suspend fun getLastClosedTradeForCoin(coinId: String): SimulatedTrade? =
        dao.getLastClosedTradeForCoin(coinId)?.toDomain()

    override suspend fun getClosedTradesSince(sinceMillis: Long): List<SimulatedTrade> =
        dao.getClosedTradesSince(sinceMillis).map { it.toDomain() }

    override suspend fun getActiveLiveTrades(): List<SimulatedTrade> =
        dao.getActiveLiveTrades().map { it.toDomain() }

    override suspend fun getLastClosedLiveTradeForCoin(coinId: String): SimulatedTrade? =
        dao.getLastClosedLiveTradeForCoin(coinId)?.toDomain()

    override suspend fun getClosedLiveTradesSince(sinceMillis: Long): List<SimulatedTrade> =
        dao.getClosedLiveTradesSince(sinceMillis).map { it.toDomain() }

    override suspend fun updateTrade(trade: SimulatedTrade) {
        dao.updateTrade(trade.toEntity())
    }

    override suspend fun markOpenTradesHadAppPause() {
        dao.markOpenTradesHadAppPause()
    }

    override fun observeLedgerEntries(): Flow<List<SimulatedLedgerEntry>> =
        dao.observeLedgerEntries().map { list -> list.map { it.toDomain() } }

    override fun observeEventsForTrade(tradeId: Long): Flow<List<SimulatedTradeEvent>> =
        dao.observeEventsForTrade(tradeId).map { list -> list.map { it.toDomain() } }

    override fun observeTerminalNonFilledEvents(): Flow<List<SimulatedTradeEvent>> =
        dao.observeTerminalNonFilledEvents().map { list -> list.map { it.toDomain() } }

    override suspend fun commitExecution(
        account: SimBotAccount,
        trade: SimulatedTrade,
        ledgerEntries: List<SimulatedLedgerEntry>,
        events: List<SimulatedTradeEvent>,
        isNewTrade: Boolean
    ): Long = dao.commitExecution(
        account = account.toEntity(),
        trade = trade.toEntity(),
        ledgerEntries = ledgerEntries.map { it.toEntity() },
        events = events.map { it.toEntity() },
        isNewTrade = isNewTrade
    )

    override suspend fun commitLiveTrade(
        trade: SimulatedTrade,
        events: List<SimulatedTradeEvent>,
        isNewTrade: Boolean
    ): Long = dao.commitLiveTrade(
        trade = trade.toEntity(),
        events = events.map { it.toEntity() },
        isNewTrade = isNewTrade
    )

    override suspend fun resetSession(
        newAccount: SimBotAccount,
        resetLedgerEntry: SimulatedLedgerEntry,
        keepReportHistory: Boolean
    ) {
        dao.resetSession(
            newAccount = newAccount.toEntity(),
            resetLedgerEntry = resetLedgerEntry.toEntity(),
            keepReportHistory = keepReportHistory
        )
    }

    override suspend fun getActivePairLocks(nowMillis: Long): List<SimPairLock> =
        dao.getActivePairLocks(nowMillis).map { it.toDomain() }

    override suspend fun savePairLock(lock: SimPairLock): Long =
        dao.insertPairLock(lock.toEntity())

    override suspend fun pruneExpiredPairLocks(nowMillis: Long) {
        dao.deleteExpiredPairLocks(nowMillis)
    }

    override suspend fun getActiveCoinCooldownUntil(coinId: String, nowMillis: Long): Long? =
        dao.getActiveCoinCooldownUntil(coinId, nowMillis)

    override suspend fun saveCoinCooldown(coinId: String, cooldownUntilMillis: Long, reason: String) {
        dao.upsertCoinCooldown(
            SimCoinCooldownEntity(
                coinId = coinId,
                cooldownUntilMillis = cooldownUntilMillis,
                reason = reason
            )
        )
    }

    override suspend fun pruneExpiredCoinCooldowns(nowMillis: Long) {
        dao.deleteExpiredCoinCooldowns(nowMillis)
    }

    override suspend fun clearAllCoinCooldowns() {
        dao.deleteAllCoinCooldowns()
    }

    private fun SimBotAccountEntity.toDomain() = SimBotAccount(
        id = id,
        initialEquityUsd = initialEquityUsd,
        cashAvailableUsd = cashAvailableUsd,
        reservedMarginUsd = reservedMarginUsd,
        realizedPnlUsd = realizedPnlUsd,
        profile = SimBotRiskProfile.fromStorage(profile),
        status = SimBotAccountStatus.fromStorage(status),
        pauseReason = SimBotPauseReason.fromStorage(pauseReason),
        lastActiveAtMillis = lastActiveAtMillis,
        updatedAtMillis = updatedAtMillis
    )

    private fun SimBotAccount.toEntity() = SimBotAccountEntity(
        id = 1L,
        initialEquityUsd = initialEquityUsd,
        cashAvailableUsd = cashAvailableUsd,
        reservedMarginUsd = reservedMarginUsd,
        realizedPnlUsd = realizedPnlUsd,
        profile = profile.storageKey,
        status = status.name,
        pauseReason = pauseReason.name,
        lastActiveAtMillis = lastActiveAtMillis,
        updatedAtMillis = updatedAtMillis
    )

    private fun SimulatedTradeEntity.toDomain(): SimulatedTrade {
        val alerts = runCatching {
            json.decodeFromString<List<String>>(entrySmartAlertsJson)
        }.getOrDefault(emptyList())
        val pillars = runCatching {
            json.decodeFromString<List<SimPillarSnapshot>>(entryPillarsJson)
        }.getOrDefault(emptyList())
        return SimulatedTrade(
            id = id,
            coinId = coinId,
            coinSymbol = coinSymbol,
            coinName = coinName,
            coinImageUrl = coinImageUrl,
            profile = SimBotRiskProfile.fromStorage(profile),
            direction = SimTradeDirection.fromStorage(direction),
            status = SimTradeStatus.fromStorage(status),
            setupStyle = setupStyle,
            setupAnchor = setupAnchor,
            horizon = horizon,
            entryLow = entryLow,
            entryHigh = entryHigh,
            entryTriggerPrice = entryTriggerPrice,
            avgEntryPrice = avgEntryPrice,
            initialStopLossPrice = initialStopLossPrice,
            currentStopLossPrice = currentStopLossPrice,
            target1Price = target1Price,
            target2Price = target2Price,
            plannedRiskReward = plannedRiskReward,
            riskAllocatedUsd = riskAllocatedUsd,
            initialQuantity = initialQuantity,
            remainingQuantity = remainingQuantity,
            reservedMarginUsd = reservedMarginUsd,
            totalFeesUsd = totalFeesUsd,
            realizedPnlUsd = realizedPnlUsd,
            closePrice = closePrice,
            closeReason = SimTradeCloseReason.fromStorage(closeReason),
            tp1Hit = tp1Hit,
            tp1FillPrice = tp1FillPrice,
            tp1FilledAtMillis = tp1FilledAtMillis,
            createdAtMillis = createdAtMillis,
            enteredAtMillis = enteredAtMillis,
            closedAtMillis = closedAtMillis,
            expiresAtMillis = expiresAtMillis,
            lastObservedPrice = lastObservedPrice,
            mfePct = mfePct,
            maePct = maePct,
            hadAppPause = hadAppPause,
            entryScore = entryScore,
            entryVerdict = entryVerdict,
            entryAgreementPct = entryAgreementPct,
            entryMarketRegime = entryMarketRegime,
            entryHtfTrend = entryHtfTrend,
            entryAtrPct = entryAtrPct,
            entryVwapDistancePct = entryVwapDistancePct,
            entrySmartAlerts = alerts,
            entryPillars = pillars,
            tp1Fraction = tp1Fraction,
            isArchivedSession = isArchivedSession,
            clientOrderId = clientOrderId,
            exchangeOrderId = exchangeOrderId,
            executionMode = executionMode,
            orderListId = orderListId,
            tp1OrderListId = tp1OrderListId,
            tp2OrderListId = tp2OrderListId,
            commissionAsset = commissionAsset,
            commissionAmount = commissionAmount,
            syncStatus = syncStatus
        )
    }

    private fun SimulatedTrade.toEntity() = SimulatedTradeEntity(
        id = id,
        coinId = coinId,
        coinSymbol = coinSymbol,
        coinName = coinName,
        coinImageUrl = coinImageUrl,
        profile = profile.storageKey,
        direction = direction.name,
        status = status.name,
        setupStyle = setupStyle,
        setupAnchor = setupAnchor,
        horizon = horizon,
        entryLow = entryLow,
        entryHigh = entryHigh,
        entryTriggerPrice = entryTriggerPrice,
        avgEntryPrice = avgEntryPrice,
        initialStopLossPrice = initialStopLossPrice,
        currentStopLossPrice = currentStopLossPrice,
        target1Price = target1Price,
        target2Price = target2Price,
        plannedRiskReward = plannedRiskReward,
        riskAllocatedUsd = riskAllocatedUsd,
        initialQuantity = initialQuantity,
        remainingQuantity = remainingQuantity,
        reservedMarginUsd = reservedMarginUsd,
        totalFeesUsd = totalFeesUsd,
        realizedPnlUsd = realizedPnlUsd,
        closePrice = closePrice,
        closeReason = closeReason.name,
        tp1Hit = tp1Hit,
        tp1FillPrice = tp1FillPrice,
        tp1FilledAtMillis = tp1FilledAtMillis,
        createdAtMillis = createdAtMillis,
        enteredAtMillis = enteredAtMillis,
        closedAtMillis = closedAtMillis,
        expiresAtMillis = expiresAtMillis,
        lastObservedPrice = lastObservedPrice,
        mfePct = mfePct,
        maePct = maePct,
        hadAppPause = hadAppPause,
        entryScore = entryScore,
        entryVerdict = entryVerdict,
        entryAgreementPct = entryAgreementPct,
        entryMarketRegime = entryMarketRegime,
        entryHtfTrend = entryHtfTrend,
        entryAtrPct = entryAtrPct,
        entryVwapDistancePct = entryVwapDistancePct,
        entrySmartAlertsJson = json.encodeToString(entrySmartAlerts),
        entryPillarsJson = json.encodeToString(entryPillars),
        tp1Fraction = tp1Fraction,
        isArchivedSession = isArchivedSession,
        clientOrderId = clientOrderId,
        exchangeOrderId = exchangeOrderId,
        executionMode = executionMode,
        orderListId = orderListId,
        tp1OrderListId = tp1OrderListId,
        tp2OrderListId = tp2OrderListId,
        commissionAsset = commissionAsset,
        commissionAmount = commissionAmount,
        syncStatus = syncStatus
    )

    private fun SimulatedLedgerEntryEntity.toDomain() = SimulatedLedgerEntry(
        id = id,
        tradeId = tradeId,
        coinId = coinId,
        coinSymbol = coinSymbol,
        type = SimLedgerEntryType.fromStorage(type),
        direction = direction?.let { SimTradeDirection.fromStorage(it) },
        quantity = quantity,
        unitPrice = unitPrice,
        notionalUsd = notionalUsd,
        feeUsd = feeUsd,
        realizedPnlUsd = realizedPnlUsd,
        timestampMillis = timestampMillis,
        note = note
    )

    private fun SimulatedLedgerEntry.toEntity() = SimulatedLedgerEntryEntity(
        id = id,
        tradeId = tradeId,
        coinId = coinId,
        coinSymbol = coinSymbol,
        type = type.name,
        direction = direction?.name,
        quantity = quantity,
        unitPrice = unitPrice,
        notionalUsd = notionalUsd,
        feeUsd = feeUsd,
        realizedPnlUsd = realizedPnlUsd,
        timestampMillis = timestampMillis,
        note = note
    )

    private fun SimulatedTradeEventEntity.toDomain() = SimulatedTradeEvent(
        id = id,
        tradeId = tradeId,
        type = SimTradeEventType.fromStorage(type),
        price = price,
        detail = detail,
        timestampMillis = timestampMillis
    )

    private fun SimulatedTradeEvent.toEntity() = SimulatedTradeEventEntity(
        id = id,
        tradeId = tradeId,
        type = type.name,
        price = price,
        detail = detail,
        timestampMillis = timestampMillis
    )

    private fun SimPairLockEntity.toDomain() = SimPairLock(
        id = id,
        coinId = coinId,
        reason = SimPairLockReason.fromStorage(reason),
        lockedUntilMillis = lockedUntilMillis,
        createdAtMillis = createdAtMillis,
        detail = detail
    )

    private fun SimPairLock.toEntity() = SimPairLockEntity(
        id = id,
        coinId = coinId,
        reason = reason.name,
        lockedUntilMillis = lockedUntilMillis,
        createdAtMillis = createdAtMillis,
        detail = detail
    )
}

object NoOpSimBotRepository : SimBotRepository {
    override fun observeAccount(): Flow<SimBotAccount?> = kotlinx.coroutines.flow.flowOf(null)
    override suspend fun getAccount(): SimBotAccount? = null
    override suspend fun saveAccount(account: SimBotAccount) = Unit
    override fun observeAllTrades(): Flow<List<SimulatedTrade>> = kotlinx.coroutines.flow.flowOf(emptyList())
    override fun observeTradesByCoin(coinId: String): Flow<List<SimulatedTrade>> = kotlinx.coroutines.flow.flowOf(emptyList())
    override fun observeActiveTrades(): Flow<List<SimulatedTrade>> = kotlinx.coroutines.flow.flowOf(emptyList())
    override suspend fun getActiveTrades(): List<SimulatedTrade> = emptyList()
    override suspend fun getTradeById(id: Long): SimulatedTrade? = null
    override suspend fun getLastClosedTimestampForCoin(coinId: String): Long? = null
    override suspend fun updateTrade(trade: SimulatedTrade) = Unit
    override suspend fun markOpenTradesHadAppPause() = Unit
    override fun observeLedgerEntries(): Flow<List<SimulatedLedgerEntry>> = kotlinx.coroutines.flow.flowOf(emptyList())
    override fun observeEventsForTrade(tradeId: Long): Flow<List<SimulatedTradeEvent>> = kotlinx.coroutines.flow.flowOf(emptyList())
    override suspend fun commitExecution(
        account: SimBotAccount,
        trade: SimulatedTrade,
        ledgerEntries: List<SimulatedLedgerEntry>,
        events: List<SimulatedTradeEvent>,
        isNewTrade: Boolean
    ): Long = 0L
    override suspend fun resetSession(
        newAccount: SimBotAccount,
        resetLedgerEntry: SimulatedLedgerEntry,
        keepReportHistory: Boolean
    ) = Unit
}
