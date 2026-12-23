package br.com.terras.app.simbot.presentation

import br.com.terras.app.coingecko.fx.UsdFxRateService
import br.com.terras.app.common.settings.AppCurrency
import br.com.terras.app.common.settings.AppSettingsState
import br.com.terras.app.common.settings.NoOpAppSettingsRepository
import br.com.terras.app.market.model.MarketCoinTarget
import br.com.terras.app.market.network.MarketCoinCatalogService
import br.com.terras.app.simbot.data.SimBotRepository
import br.com.terras.app.simbot.domain.SimBotAccount
import br.com.terras.app.simbot.domain.SimBotRiskProfile
import br.com.terras.app.simbot.domain.SimTradeCloseReason
import br.com.terras.app.simbot.domain.SimTradeDirection
import br.com.terras.app.simbot.domain.SimTradeStatus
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SimDisplayCurrencyTest {

    private val testDispatcher = StandardTestDispatcher()

    private class FakeRepo(
        private val trades: List<SimulatedTrade> = emptyList(),
        initialAccount: SimBotAccount? = null
    ) : SimBotRepository {
        val accountFlow = MutableStateFlow(initialAccount)
        private val allTradesFlow = MutableStateFlow(trades)

        override fun observeAccount(): Flow<SimBotAccount?> = accountFlow
        override suspend fun getAccount(): SimBotAccount? = accountFlow.value
        override suspend fun saveAccount(account: SimBotAccount) {
            accountFlow.value = account
        }

        override fun observeAllTrades(): Flow<List<SimulatedTrade>> = allTradesFlow
        override fun observeTradesByCoin(coinId: String): Flow<List<SimulatedTrade>> =
            flowOf(trades.filter { it.coinId == coinId })
        override fun observeActiveTrades(): Flow<List<SimulatedTrade>> = flowOf(emptyList())
        override suspend fun getActiveTrades(): List<SimulatedTrade> = emptyList()
        override suspend fun getTradeById(id: Long): SimulatedTrade? = trades.firstOrNull { it.id == id }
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

    private class FakeCatalog : MarketCoinCatalogService {
        override suspend fun getPopularCoins(limit: Int): List<MarketCoinTarget> = emptyList()
        override suspend fun searchCoins(query: String, limit: Int): List<MarketCoinTarget> = emptyList()
    }

    private class FakeFxRateService(
        var cachedRate: Double? = null,
        var liveRate: Double? = null
    ) : UsdFxRateService {
        override suspend fun getCachedUsdToQuoteRate(vsCurrency: String): Double? =
            if (vsCurrency.equals("usd", ignoreCase = true)) 1.0 else cachedRate

        override suspend fun resolveUsdToQuoteRate(vsCurrency: String): Double? =
            if (vsCurrency.equals("usd", ignoreCase = true)) 1.0 else liveRate
    }

    private fun closedTradeSample(): SimulatedTrade = SimulatedTrade(
        id = 10L,
        coinId = "bitcoin",
        coinSymbol = "BTC",
        coinName = "Bitcoin",
        coinImageUrl = "",
        profile = SimBotRiskProfile.MODERATE,
        direction = SimTradeDirection.LONG,
        status = SimTradeStatus.CLOSED,
        setupStyle = "CONSERVATIVE_PULLBACK",
        setupAnchor = "VWAP",
        horizon = "SHORT_TERM",
        entryLow = 49_900.0,
        entryHigh = 50_100.0,
        entryTriggerPrice = 50_000.0,
        avgEntryPrice = 50_000.0,
        initialStopLossPrice = 49_000.0,
        currentStopLossPrice = 49_000.0,
        target1Price = 51_000.0,
        target2Price = 52_000.0,
        plannedRiskReward = 2.0,
        riskAllocatedUsd = 100.0,
        initialQuantity = 0.1,
        remainingQuantity = 0.0,
        reservedMarginUsd = 0.0,
        totalFeesUsd = 5.0,
        realizedPnlUsd = 200.0,
        closePrice = 52_000.0,
        closeReason = SimTradeCloseReason.TP2,
        tp1Hit = true,
        tp1FillPrice = 51_000.0,
        tp1FilledAtMillis = 30_000L,
        createdAtMillis = 1_000L,
        enteredAtMillis = 2_000L,
        closedAtMillis = 62_000L,
        expiresAtMillis = 99_999_999L,
        lastObservedPrice = 52_000.0,
        mfePct = 4.0,
        maePct = -0.5,
        hadAppPause = false,
        entryScore = 80,
        entryVerdict = "BUY",
        entryAgreementPct = 80,
        entryMarketRegime = "TRENDING_UP",
        entryAtrPct = 1.5,
        entryVwapDistancePct = 0.2,
        entrySmartAlerts = emptyList(),
        entryPillars = emptyList(),
        tp1Fraction = 0.5
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `display currency converts USD to BRL when FX rate is valid`() {
        val brl = SimDisplayCurrency(vsCurrency = "brl", usdToBrlRate = 5.5)

        assertEquals("brl", brl.effectiveVsCurrency)
        assertEquals("BRL", brl.code)
        assertEquals("R$", brl.symbol)
        assertEquals(5.5, brl.effectiveRate, 0.0001)
        assertEquals(550.0, brl.convertFromUsd(100.0), 0.0001)
        assertEquals(100.0, brl.convertToUsd(550.0), 0.0001)
    }

    @Test
    fun `display currency safely falls back to USD when BRL FX rate is missing or invalid`() {
        listOf(null, 0.0, -5.0, Double.NaN, Double.POSITIVE_INFINITY).forEach { badRate ->
            val fallback = SimDisplayCurrency(vsCurrency = "brl", usdToBrlRate = badRate)
            assertEquals("usd", fallback.effectiveVsCurrency)
            assertEquals("USD", fallback.code)
            assertEquals("$", fallback.symbol)
            assertEquals(1.0, fallback.effectiveRate, 0.0001)
            assertEquals(100.0, fallback.convertFromUsd(100.0), 0.0001)
            assertEquals(100.0, fallback.convertToUsd(100.0), 0.0001)
        }
    }

    @Test
    fun `formatters convert values and preserve locale symbols`() {
        val usd = SimDisplayCurrency.USD
        val brl = SimDisplayCurrency(vsCurrency = "brl", usdToBrlRate = 5.0)

        assertTrue(formatUsd(100.0, usd).contains("$"))
        assertTrue(formatUsd(100.0, usd).contains("100.00"))
        assertTrue(formatUsd(100.0, brl).contains("R$"))
        assertTrue(formatUsd(100.0, brl).contains("500,00"))

        assertTrue(formatSignedUsd(25.0, brl).startsWith("+"))
        assertTrue(formatSignedUsd(25.0, brl).contains("125,00"))
        assertTrue(formatSignedUsd(-25.0, brl).startsWith("-"))
        assertTrue(formatSignedUsd(-25.0, brl).contains("125,00"))

        assertTrue(formatSimPrice(100.0, brl).contains("R$"))
        assertTrue(formatSimPrice(100.0, brl).contains("500,00"))

        assertEquals("5000", formatEquityForInput(1_000.0, brl))
        assertEquals("1000", formatEquityForInput(1_000.0, usd))
    }

    @Test
    fun `parseEquityInput supports BRL and USD formats`() {
        assertEquals(1000.50, parseEquityInput("R$ 1.000,50")!!, 0.001)
        assertEquals(1000.50, parseEquityInput("BRL 1.000,50")!!, 0.001)
        assertEquals(1000.50, parseEquityInput("$1,000.50")!!, 0.001)
        assertEquals(1000.50, parseEquityInput("US$ 1,000.50")!!, 0.001)
        assertEquals(1000.50, parseEquityInput("1000,50")!!, 0.001)
        assertEquals(null, parseEquityInput(""))
        assertEquals(null, parseEquityInput("abc"))
    }

    @Test
    fun `viewModel emits BRL displayCurrency while CSV and JSON exports remain in USD`() = runTest(testDispatcher) {
        val repo = FakeRepo(
            trades = listOf(closedTradeSample()),
            initialAccount = SimBotAccount(initialEquityUsd = 1_000.0, cashAvailableUsd = 1_200.0, realizedPnlUsd = 200.0)
        )
        val settings = NoOpAppSettingsRepository(AppSettingsState(currency = AppCurrency.BRL))
        val fx = FakeFxRateService(cachedRate = 5.0, liveRate = 5.5)
        val sessionManager = SimBotSessionManager(repo, InMemorySimBotTrackedCoinsStore())
        val viewModel = SimBotViewModel(
            sessionManager = sessionManager,
            coinCatalogService = FakeCatalog(),
            settingsRepository = settings,
            fxRateService = fx
        )

        val currencyCollector = backgroundScope.launch { viewModel.displayCurrency.collect {} }
        val reportCollector = backgroundScope.launch { viewModel.report.collect {} }
        advanceUntilIdle()

        val activeCurrency = withTimeout(3_000) {
            viewModel.displayCurrency.first { it.effectiveVsCurrency == "brl" && it.effectiveRate == 5.5 }
        }
        val builtReport = withTimeout(3_000) {
            viewModel.report.first { it.totalClosedTrades == 1 }
        }
        assertEquals("brl", activeCurrency.effectiveVsCurrency)
        assertEquals(5.5, activeCurrency.effectiveRate, 0.0001)
        assertEquals(1, builtReport.totalClosedTrades)

        val csv = viewModel.exportCsv()
        val json = viewModel.exportJson()

        // CSV/JSON MUST remain strictly USD (200.00 PnL, 50000 entry, 5.00 fee — NOT multiplied by 5.5)
        assertTrue("Expected USD realized PnL in CSV: $csv", csv.contains("200.00"))
        assertTrue("Expected USD fee in CSV: $csv", csv.contains("5.00"))
        assertFalse("CSV must not convert PnL to BRL (1100.00): $csv", csv.contains("1100.00"))
        assertFalse("CSV must not contain R$: $csv", csv.contains("R$"))

        assertTrue("Expected USD expectancy in JSON: $json", json.contains("\"expectancyUsd\":200.0") || json.contains("\"expectancyUsd\": 200.0"))
        assertTrue("Expected USD totalFeesUsd in JSON: $json", json.contains("\"totalFeesUsd\":5.0") || json.contains("\"totalFeesUsd\": 5.0"))
        assertFalse("JSON must not convert expectancy to BRL (1100): $json", json.contains("1100.0"))

        currencyCollector.cancel()
        reportCollector.cancel()
    }

    @Test
    fun `viewModel falls back to USD when BRL is selected without FX rate`() = runTest(testDispatcher) {
        val repo = FakeRepo()
        val settings = NoOpAppSettingsRepository(AppSettingsState(currency = AppCurrency.BRL))
        val fx = FakeFxRateService(cachedRate = null, liveRate = null)
        val sessionManager = SimBotSessionManager(repo, InMemorySimBotTrackedCoinsStore())
        val viewModel = SimBotViewModel(
            sessionManager = sessionManager,
            coinCatalogService = FakeCatalog(),
            settingsRepository = settings,
            fxRateService = fx
        )

        val currencyCollector = backgroundScope.launch { viewModel.displayCurrency.collect {} }
        advanceUntilIdle()

        assertEquals("usd", viewModel.displayCurrency.value.effectiveVsCurrency)
        assertEquals(1.0, viewModel.displayCurrency.value.effectiveRate, 0.0001)
        assertEquals("$", viewModel.displayCurrency.value.symbol)

        currencyCollector.cancel()
    }
}
