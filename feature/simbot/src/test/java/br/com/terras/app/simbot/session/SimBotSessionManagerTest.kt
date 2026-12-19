package br.com.terras.app.simbot.session

import br.com.terras.app.simbot.data.SimBotRepository
import br.com.terras.app.simbot.domain.SimBotAccount
import br.com.terras.app.simbot.domain.SimBotAccountStatus
import br.com.terras.app.simbot.domain.SimBotPauseReason
import br.com.terras.app.simbot.domain.SimBotRiskProfile
import br.com.terras.app.simbot.domain.SimulatedLedgerEntry
import br.com.terras.app.simbot.domain.SimulatedTrade
import br.com.terras.app.simbot.domain.SimulatedTradeEvent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SimBotSessionManagerTest {

    private class FakeSimBotRepository(initial: SimBotAccount? = null) : SimBotRepository {
        val accountFlow = MutableStateFlow(initial)
        var markedOpenTradesPausedCount = 0

        override fun observeAccount(): Flow<SimBotAccount?> = accountFlow
        override suspend fun getAccount(): SimBotAccount? = accountFlow.value
        override suspend fun saveAccount(account: SimBotAccount) {
            accountFlow.value = account
        }

        override fun observeAllTrades(): Flow<List<SimulatedTrade>> = flowOf(emptyList())
        override fun observeTradesByCoin(coinId: String): Flow<List<SimulatedTrade>> = flowOf(emptyList())
        override fun observeActiveTrades(): Flow<List<SimulatedTrade>> = flowOf(emptyList())
        override suspend fun getActiveTrades(): List<SimulatedTrade> = emptyList()
        override suspend fun getTradeById(id: Long): SimulatedTrade? = null
        override suspend fun getLastClosedTimestampForCoin(coinId: String): Long? = null
        override suspend fun updateTrade(trade: SimulatedTrade) = Unit
        override suspend fun markOpenTradesHadAppPause() {
            markedOpenTradesPausedCount++
        }

        override fun observeLedgerEntries(): Flow<List<SimulatedLedgerEntry>> = flowOf(emptyList())
        override fun observeEventsForTrade(tradeId: Long): Flow<List<SimulatedTradeEvent>> = flowOf(emptyList())
        override suspend fun commitExecution(
            account: SimBotAccount,
            trade: SimulatedTrade,
            ledgerEntries: List<SimulatedLedgerEntry>,
            events: List<SimulatedTradeEvent>,
            isNewTrade: Boolean
        ): Long {
            accountFlow.value = account
            return 1L
        }

        override suspend fun resetSession(
            newAccount: SimBotAccount,
            resetLedgerEntry: SimulatedLedgerEntry,
            keepReportHistory: Boolean
        ) {
            accountFlow.value = newAccount
        }
    }

    @Test
    fun `auto-resumes after app closed or background pause`() = runBlocking {
        val repo = FakeSimBotRepository()
        val manager = SimBotSessionManager(repo)

        manager.activateBot(initialEquityUsd = 1_000.0, profile = SimBotRiskProfile.ADVANCED)
        assertEquals(SimBotAccountStatus.ACTIVE, repo.accountFlow.value?.status)

        manager.pauseBot(SimBotPauseReason.APP_CLOSED)
        assertEquals(SimBotAccountStatus.PAUSED, repo.accountFlow.value?.status)
        assertEquals(SimBotPauseReason.APP_CLOSED, repo.accountFlow.value?.pauseReason)
        assertEquals(1, repo.markedOpenTradesPausedCount)

        val resumed = manager.resumeIfAutoPaused()
        assertTrue(resumed)
        assertEquals(SimBotAccountStatus.ACTIVE, repo.accountFlow.value?.status)
        assertEquals(SimBotPauseReason.NONE, repo.accountFlow.value?.pauseReason)
    }

    @Test
    fun `auto-resumes when paused with NONE reason (unexpected pause)`() = runBlocking {
        val repo = FakeSimBotRepository(
            SimBotAccount(
                initialEquityUsd = 500.0,
                cashAvailableUsd = 500.0,
                profile = SimBotRiskProfile.MODERATE,
                status = SimBotAccountStatus.PAUSED,
                pauseReason = SimBotPauseReason.NONE
            )
        )
        val manager = SimBotSessionManager(repo)

        val resumed = manager.resumeIfAutoPaused()
        assertTrue(resumed)
        assertEquals(SimBotAccountStatus.ACTIVE, repo.accountFlow.value?.status)
    }

    @Test
    fun `does not auto-resume when explicitly stopped by user`() = runBlocking {
        val repo = FakeSimBotRepository()
        val manager = SimBotSessionManager(repo)

        manager.activateBot(initialEquityUsd = 1_000.0, profile = SimBotRiskProfile.MODERATE)
        manager.pauseBot(SimBotPauseReason.USER)
        assertEquals(SimBotAccountStatus.PAUSED, repo.accountFlow.value?.status)
        assertEquals(SimBotPauseReason.USER, repo.accountFlow.value?.pauseReason)

        val resumed = manager.resumeIfAutoPaused()
        assertFalse(resumed)
        assertEquals(SimBotAccountStatus.PAUSED, repo.accountFlow.value?.status)
        assertEquals(SimBotPauseReason.USER, repo.accountFlow.value?.pauseReason)

        // Once user manually resumes, future APP_CLOSED pauses auto-resume again
        manager.activateBot(initialEquityUsd = 1_000.0, profile = SimBotRiskProfile.MODERATE)
        manager.pauseBot(SimBotPauseReason.APP_CLOSED)
        assertTrue(manager.resumeIfAutoPaused())
        assertEquals(SimBotAccountStatus.ACTIVE, repo.accountFlow.value?.status)
    }
}
