package br.com.terras.app.simbot.presentation

import br.com.terras.app.market.model.MarketCoinTarget
import br.com.terras.app.market.network.MarketCoinCatalogService
import br.com.terras.app.simbot.data.SimBotRepository
import br.com.terras.app.simbot.domain.SimBotAccount
import br.com.terras.app.simbot.domain.SimBotAccountStatus
import br.com.terras.app.simbot.domain.SimBotRiskProfile
import br.com.terras.app.simbot.domain.SimulatedLedgerEntry
import br.com.terras.app.simbot.domain.SimulatedTrade
import br.com.terras.app.simbot.domain.SimulatedTradeEvent
import br.com.terras.app.simbot.session.InMemorySimBotTrackedCoinsStore
import br.com.terras.app.simbot.session.SimBotSessionManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SimBotViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    private class FakeSimBotRepository : SimBotRepository {
        val accountFlow = MutableStateFlow<SimBotAccount?>(null)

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
        override suspend fun markOpenTradesHadAppPause() = Unit
        override fun observeLedgerEntries(): Flow<List<SimulatedLedgerEntry>> = flowOf(emptyList())
        override fun observeEventsForTrade(tradeId: Long): Flow<List<SimulatedTradeEvent>> = flowOf(emptyList())
        override suspend fun commitExecution(
            account: SimBotAccount,
            trade: SimulatedTrade,
            ledgerEntries: List<SimulatedLedgerEntry>,
            events: List<SimulatedTradeEvent>,
            isNewTrade: Boolean
        ): Long = 1L

        override suspend fun resetSession(
            newAccount: SimBotAccount,
            resetLedgerEntry: SimulatedLedgerEntry,
            keepReportHistory: Boolean
        ) {
            accountFlow.value = newAccount
        }
    }

    private class FakeCatalogService : MarketCoinCatalogService {
        private val coins = listOf(
            MarketCoinTarget("bitcoin", "BTC", "Bitcoin"),
            MarketCoinTarget("ethereum", "ETH", "Ethereum"),
            MarketCoinTarget("solana", "SOL", "Solana")
        )

        override suspend fun getPopularCoins(limit: Int): List<MarketCoinTarget> = coins.take(limit)

        override suspend fun searchCoins(query: String, limit: Int): List<MarketCoinTarget> =
            coins.filter {
                it.symbol.contains(query, ignoreCase = true) ||
                    it.name.contains(query, ignoreCase = true)
            }.take(limit)
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `activateBot refuses to start when no cryptocurrencies are selected`() = runTest(testDispatcher) {
        val repo = FakeSimBotRepository()
        val sessionManager = SimBotSessionManager(repo, InMemorySimBotTrackedCoinsStore())
        val viewModel = SimBotViewModel(sessionManager, FakeCatalogService())

        viewModel.activateBot(
            initialEquityUsd = 1_000.0,
            profile = SimBotRiskProfile.MODERATE,
            trackedCoins = emptyList()
        )
        advanceUntilIdle()

        assertNull(repo.accountFlow.value)
    }

    @Test
    fun `activateBot starts and persists multiple selected cryptocurrencies`() = runTest(testDispatcher) {
        val repo = FakeSimBotRepository()
        val sessionManager = SimBotSessionManager(repo, InMemorySimBotTrackedCoinsStore())
        val viewModel = SimBotViewModel(sessionManager, FakeCatalogService())
        val btc = MarketCoinTarget("bitcoin", "BTC", "Bitcoin")
        val eth = MarketCoinTarget("ethereum", "ETH", "Ethereum")

        viewModel.activateBot(
            initialEquityUsd = 1_500.0,
            profile = SimBotRiskProfile.MODERATE,
            trackedCoins = listOf(btc, eth)
        )
        advanceUntilIdle()

        val savedAccount = withTimeout(3_000) {
            repo.accountFlow.first { it != null }
        }
        assertEquals(SimBotAccountStatus.ACTIVE, savedAccount?.status)
        assertEquals(listOf("bitcoin", "ethereum"), viewModel.selectedTrackedCoins.value.map { it.coinId })
    }

    @Test
    fun `setTrackedCoins updates monitored coins list`() = runTest(testDispatcher) {
        val repo = FakeSimBotRepository()
        val sessionManager = SimBotSessionManager(repo, InMemorySimBotTrackedCoinsStore())
        val viewModel = SimBotViewModel(sessionManager, FakeCatalogService())
        val sol = MarketCoinTarget("solana", "SOL", "Solana")
        val eth = MarketCoinTarget("ethereum", "ETH", "Ethereum")

        viewModel.setTrackedCoins(listOf(sol, eth))
        advanceUntilIdle()

        assertEquals(listOf("solana", "ethereum"), viewModel.selectedTrackedCoins.value.map { it.coinId })
    }

    @Test
    fun `activateBot allows up to 5 monitored coins regardless of profile`() = runTest(testDispatcher) {
        val repo = FakeSimBotRepository()
        val sessionManager = SimBotSessionManager(repo, InMemorySimBotTrackedCoinsStore())
        val viewModel = SimBotViewModel(sessionManager, FakeCatalogService())
        val coins = listOf(
            MarketCoinTarget("bitcoin", "BTC", "Bitcoin"),
            MarketCoinTarget("ethereum", "ETH", "Ethereum"),
            MarketCoinTarget("solana", "SOL", "Solana"),
            MarketCoinTarget("cardano", "ADA", "Cardano"),
            MarketCoinTarget("chainlink", "LINK", "Chainlink"),
            MarketCoinTarget("avalanche-2", "AVAX", "Avalanche")
        )

        viewModel.activateBot(
            initialEquityUsd = 1_000.0,
            profile = SimBotRiskProfile.CONSERVATIVE,
            trackedCoins = coins
        )
        advanceUntilIdle()

        assertEquals(
            listOf("bitcoin", "ethereum", "solana", "cardano", "chainlink"),
            viewModel.selectedTrackedCoins.value.map { it.coinId }
        )
    }

    @Test
    fun `loadPopularCoins and updateCoinSearchQuery populate coinPickerState`() = runTest(testDispatcher) {
        val repo = FakeSimBotRepository()
        val sessionManager = SimBotSessionManager(repo, InMemorySimBotTrackedCoinsStore())
        val viewModel = SimBotViewModel(sessionManager, FakeCatalogService())

        viewModel.loadPopularCoins()
        advanceUntilIdle()
        assertEquals(listOf("BTC", "ETH", "SOL"), viewModel.coinPickerState.value.coins.map { it.symbol })

        viewModel.updateCoinSearchQuery("sol")
        advanceTimeBy(300L)
        advanceUntilIdle()
        assertEquals(listOf("SOL"), viewModel.coinPickerState.value.coins.map { it.symbol })
    }
}
