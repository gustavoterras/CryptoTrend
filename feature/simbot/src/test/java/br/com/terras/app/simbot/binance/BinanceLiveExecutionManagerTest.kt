package br.com.terras.app.simbot.binance.execution

import br.com.terras.app.market.model.MarketCoinTarget
import br.com.terras.app.simbot.binance.network.BinanceRateLimiter
import br.com.terras.app.simbot.binance.network.BinanceSpotApiClient
import br.com.terras.app.simbot.binance.network.BinanceUserDataStreamClient
import br.com.terras.app.simbot.binance.vault.BinanceCredentials
import br.com.terras.app.simbot.binance.vault.BinanceQuoteAsset
import br.com.terras.app.simbot.binance.vault.BinanceVaultState
import br.com.terras.app.simbot.binance.vault.BinanceVaultStore
import br.com.terras.app.simbot.data.SimBotRepository
import br.com.terras.app.simbot.domain.ExchangeExecutionConfig
import br.com.terras.app.simbot.domain.ExchangeMarketMode
import br.com.terras.app.simbot.domain.ExchangeOrderAck
import br.com.terras.app.simbot.domain.ExchangeOrderRequest
import br.com.terras.app.simbot.domain.ExchangeOrderStatus
import br.com.terras.app.simbot.domain.ExchangeOrderType
import br.com.terras.app.simbot.domain.ExchangeSymbolFilters
import br.com.terras.app.simbot.domain.SimBotAccount
import br.com.terras.app.simbot.domain.SimBotRiskProfile
import br.com.terras.app.simbot.domain.SimConfluenceSignalInput
import br.com.terras.app.simbot.domain.SimPillarSnapshot
import br.com.terras.app.simbot.domain.SimSetupCandidateInput
import br.com.terras.app.simbot.domain.SimTradeCloseReason
import br.com.terras.app.simbot.domain.SimTradeDirection
import br.com.terras.app.simbot.domain.SimTradeStatus
import br.com.terras.app.simbot.domain.SimulatedLedgerEntry
import br.com.terras.app.simbot.domain.SimulatedTrade
import br.com.terras.app.simbot.domain.SimulatedTradeEvent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BinanceLiveExecutionManagerTest {

    private class FakeVaultStore(initialState: BinanceVaultState) : BinanceVaultStore {
        private val _state = MutableStateFlow(initialState)
        override val state: StateFlow<BinanceVaultState> = _state.asStateFlow()

        override suspend fun saveCredentials(
            credentials: BinanceCredentials,
            verifiedAtMillis: Long,
            maxAllocatedCapitalUsd: Double,
            profile: SimBotRiskProfile,
            riskAckAcceptedAtMillis: Long,
            trackedCoins: List<MarketCoinTarget>,
            quoteAsset: BinanceQuoteAsset
        ) = Unit

        override suspend fun loadCredentials(): BinanceCredentials? = null

        override suspend fun updateLiveConfig(
            maxAllocatedCapitalUsd: Double?,
            quoteAsset: BinanceQuoteAsset?,
            profile: SimBotRiskProfile?,
            isLiveBotActive: Boolean?,
            lastReconciledAtMillis: Long?,
            lastPauseReason: String?,
            trackedCoins: List<MarketCoinTarget>?
        ) {
            val cur = _state.value
            _state.value = cur.copy(
                maxAllocatedCapitalUsd = maxAllocatedCapitalUsd ?: cur.maxAllocatedCapitalUsd,
                quoteAsset = quoteAsset?.symbol ?: cur.quoteAsset,
                profile = profile ?: cur.profile,
                isLiveBotActive = isLiveBotActive ?: cur.isLiveBotActive,
                lastReconciledAtMillis = lastReconciledAtMillis ?: cur.lastReconciledAtMillis,
                lastPauseReason = if (isLiveBotActive == true) null else (lastPauseReason ?: cur.lastPauseReason),
                trackedCoins = trackedCoins ?: cur.trackedCoins
            )
        }

        override suspend fun revokeAndClear() = Unit
    }

    private class FakeLiveRepository : SimBotRepository {
        val liveTrades = mutableListOf<SimulatedTrade>()
        val events = mutableListOf<SimulatedTradeEvent>()
        private val cooldowns = mutableMapOf<String, Long>()
        private var nextId = 1L

        override fun observeAccount(): Flow<SimBotAccount?> = flowOf(null)
        override suspend fun getAccount(): SimBotAccount? = null
        override suspend fun saveAccount(account: SimBotAccount) = Unit
        override fun observeAllTrades(): Flow<List<SimulatedTrade>> = flowOf(emptyList())
        override fun observeLiveTrades(): Flow<List<SimulatedTrade>> = flowOf(liveTrades.toList())
        override fun observeTradesByCoin(coinId: String): Flow<List<SimulatedTrade>> = flowOf(emptyList())
        override fun observeActiveTrades(): Flow<List<SimulatedTrade>> = flowOf(emptyList())
        override suspend fun getActiveTrades(): List<SimulatedTrade> = emptyList()
        override suspend fun getTradeById(id: Long): SimulatedTrade? = liveTrades.firstOrNull { it.id == id }
        override suspend fun getLastClosedTimestampForCoin(coinId: String): Long? = null
        override suspend fun getActiveLiveTrades(): List<SimulatedTrade> =
            liveTrades.filter { it.status.isActive && !it.isArchivedSession && it.executionMode == "LIVE" }
        override suspend fun getLastClosedLiveTradeForCoin(coinId: String): SimulatedTrade? =
            liveTrades.filter { it.coinId == coinId && it.status == SimTradeStatus.CLOSED && it.executionMode == "LIVE" }
                .maxByOrNull { it.closedAtMillis ?: 0L }
        override suspend fun getClosedLiveTradesSince(sinceMillis: Long): List<SimulatedTrade> =
            liveTrades.filter { it.status == SimTradeStatus.CLOSED && it.executionMode == "LIVE" && (it.closedAtMillis ?: 0L) >= sinceMillis }
        override suspend fun updateTrade(trade: SimulatedTrade) {
            val idx = liveTrades.indexOfFirst { it.id == trade.id }
            if (idx >= 0) liveTrades[idx] = trade
        }
        override suspend fun markOpenTradesHadAppPause() = Unit
        override fun observeLedgerEntries(): Flow<List<SimulatedLedgerEntry>> = flowOf(emptyList())
        override fun observeEventsForTrade(tradeId: Long): Flow<List<SimulatedTradeEvent>> =
            flowOf(events.filter { it.tradeId == tradeId })
        override suspend fun commitExecution(
            account: SimBotAccount,
            trade: SimulatedTrade,
            ledgerEntries: List<SimulatedLedgerEntry>,
            events: List<SimulatedTradeEvent>,
            isNewTrade: Boolean
        ): Long = 0L
        override suspend fun commitLiveTrade(
            trade: SimulatedTrade,
            events: List<SimulatedTradeEvent>,
            isNewTrade: Boolean
        ): Long {
            val id = if (isNewTrade) {
                val assigned = nextId++
                liveTrades.add(trade.copy(id = assigned, executionMode = "LIVE"))
                assigned
            } else {
                updateTrade(trade.copy(executionMode = "LIVE"))
                trade.id
            }
            this.events.addAll(events.map { it.copy(tradeId = id) })
            return id
        }
        override suspend fun resetSession(
            newAccount: SimBotAccount,
            resetLedgerEntry: SimulatedLedgerEntry,
            keepReportHistory: Boolean
        ) = Unit
        override suspend fun getActiveCoinCooldownUntil(coinId: String, nowMillis: Long): Long? =
            cooldowns[coinId]?.takeIf { it > nowMillis }
        override suspend fun saveCoinCooldown(coinId: String, cooldownUntilMillis: Long, reason: String) {
            cooldowns[coinId] = cooldownUntilMillis
        }
    }

    private class FakeExecutionPort : BinanceLiveExecutionPort {
        override val executionConfig = ExchangeExecutionConfig(
            marketMode = ExchangeMarketMode.SPOT_ONLY,
            makerFeeRate = 0.001,
            takerFeeRate = 0.001,
            enforceSymbolFilters = true,
            enableDailyLossKillSwitch = true
        )
        val submittedOrders = mutableListOf<ExchangeOrderRequest>()
        val emergencySells = mutableListOf<Pair<String, Double>>()
        val cancelledOcoIds = mutableListOf<Long>()
        var ocoShouldFail = false
        var partialOcoShouldFail = false
        var emergencySellShouldReject = false
        var queriedStatusAck: ExchangeOrderAck? = null
        var ocoListStatusOverride: ((Long) -> BinanceOcoListStatus)? = null
        var queriedOrderListCalls = 0
        var submitStatus = ExchangeOrderStatus.OPEN
        var marketSubmitStatusOverride: ExchangeOrderStatus? = null
        var fillPriceOverride: Double? = null
        private var seq = 1L

        override fun generateClientOrderId(coinSymbol: String, action: String, timestampMillis: Long): String =
            "CTL_${coinSymbol}_${action}_${seq++}"

        override suspend fun getOrRefreshFilters(coinSymbol: String): CachedBinanceSymbolRule =
            CachedBinanceSymbolRule(
                pairSymbol = "${coinSymbol}USDT",
                baseAsset = coinSymbol,
                quoteAsset = "USDT",
                filters = ExchangeSymbolFilters(
                    symbol = coinSymbol,
                    tickSize = 0.01,
                    stepSize = 0.001,
                    minQty = 0.001,
                    minNotionalUsd = 5.0
                ),
                priceBand = BinancePriceBand(),
                isTrading = true
            )

        override suspend fun submitOrder(request: ExchangeOrderRequest): ExchangeOrderAck {
            submittedOrders.add(request)
            val isMarket = request.orderType == ExchangeOrderType.MARKET
            val status = if (isMarket) (marketSubmitStatusOverride ?: ExchangeOrderStatus.FILLED) else submitStatus
            val px = fillPriceOverride ?: request.price ?: 100.0
            return ExchangeOrderAck(
                clientOrderId = request.clientOrderId,
                exchangeOrderId = if (status == ExchangeOrderStatus.SUBMITTED) "" else "EX_${seq++}",
                status = status,
                executedQty = if (status == ExchangeOrderStatus.FILLED) request.quantity else 0.0,
                avgFillPrice = px,
                feeUsd = if (status == ExchangeOrderStatus.FILLED) request.quantity * px * 0.001 else 0.0
            )
        }

        override suspend fun queryOrderStatus(symbol: String, clientOrderId: String): ExchangeOrderAck? = queriedStatusAck

        override suspend fun queryOrderListStatus(symbol: String, orderListId: Long): BinanceOcoListStatus {
            queriedOrderListCalls++
            return ocoListStatusOverride?.invoke(orderListId)
                ?: BinanceOcoListStatus(orderListId, BinanceOcoListState.UNKNOWN)
        }

        override suspend fun cancelOrder(symbol: String, clientOrderId: String): Boolean = true

        override suspend fun cancelOrderList(symbol: String, orderListId: Long): Boolean {
            cancelledOcoIds.add(orderListId)
            return true
        }

        override suspend fun syncProtectiveOrders(
            symbol: String,
            remainingQty: Double,
            stopLossPrice: Double,
            tp1Price: Double?,
            tp1Qty: Double,
            tp2Price: Double,
            tp2Qty: Double,
            timestampMillis: Long
        ): List<ExchangeOrderAck> {
            if (ocoShouldFail) {
                return listOf(
                    ExchangeOrderAck(
                        clientOrderId = "CTL_${symbol}_OC1_${seq++}",
                        exchangeOrderId = "",
                        status = ExchangeOrderStatus.REJECTED,
                        rejectReason = "-2010: Insufficient balance"
                    )
                )
            }
            val list = mutableListOf<ExchangeOrderAck>()
            if (tp1Price != null && tp1Qty > 0.0) {
                list += ExchangeOrderAck(
                    clientOrderId = "CTL_${symbol}_OC1_${seq++}",
                    exchangeOrderId = "1001",
                    status = ExchangeOrderStatus.OPEN
                )
            }
            if (tp2Qty > 0.0) {
                list += if (partialOcoShouldFail) {
                    ExchangeOrderAck(
                        clientOrderId = "CTL_${symbol}_OC2_${seq++}",
                        exchangeOrderId = "",
                        status = ExchangeOrderStatus.REJECTED,
                        rejectReason = "-2010: Partial reject"
                    )
                } else {
                    ExchangeOrderAck(
                        clientOrderId = "CTL_${symbol}_OC2_${seq++}",
                        exchangeOrderId = "1002",
                        status = ExchangeOrderStatus.OPEN
                    )
                }
            }
            return list
        }

        override suspend fun emergencyMarketSell(
            symbol: String,
            quantity: Double,
            timestampMillis: Long
        ): ExchangeOrderAck {
            emergencySells.add(symbol to quantity)
            if (emergencySellShouldReject) {
                return ExchangeOrderAck(
                    clientOrderId = "CTL_${symbol}_EMG_${seq++}",
                    exchangeOrderId = "",
                    status = ExchangeOrderStatus.REJECTED,
                    executedQty = 0.0,
                    avgFillPrice = 0.0,
                    feeUsd = 0.0,
                    rejectReason = "-2010: Insufficient balance"
                )
            }
            return ExchangeOrderAck(
                clientOrderId = "CTL_${symbol}_EMG_${seq++}",
                exchangeOrderId = "EMG_${seq++}",
                status = ExchangeOrderStatus.FILLED,
                executedQty = quantity,
                avgFillPrice = 100.0,
                feeUsd = quantity * 100.0 * 0.001
            )
        }
    }

    private fun buildCoordinator(vaultStore: FakeVaultStore, freeUsdt: Double = 500.0): BinanceLiveSessionCoordinator {
        val rateLimiter = BinanceRateLimiter()
        val apiClient = BinanceSpotApiClient(rateLimiter)
        val streamClient = BinanceUserDataStreamClient(apiClient)
        val filtersCache = BinanceSymbolFiltersCache(apiClient)
        val gateway = BinanceSpotExecutionGateway(apiClient, vaultStore, filtersCache)
        return BinanceLiveSessionCoordinator(apiClient, streamClient, vaultStore, gateway, rateLimiter).also {
            it.setAccountSnapshotForTest(
                BinanceLiveAccountSnapshot(
                    quoteAsset = "USDT",
                    freeUsdt = freeUsdt,
                    syncedAtMillis = 10_000L
                )
            )
        }
    }

    private fun activeVault(maxCapital: Double = 500.0) = BinanceVaultState(
        isConfigured = true,
        isLiveBotActive = true,
        maxAllocatedCapitalUsd = maxCapital,
        profile = SimBotRiskProfile.ADVANCED,
        quoteAsset = "USDT",
        trackedCoins = listOf(MarketCoinTarget("bitcoin", "BTC", "Bitcoin", ""))
    )

    private fun bullishPullbackSignal(
        score: Int = 36,
        price: Double = 100.0,
        ts: Long = 10_000L,
        htf: String = "BULLISH",
        regime: String = "TRENDING_UP"
    ) = SimConfluenceSignalInput(
        coinId = "bitcoin",
        coinSymbol = "BTC",
        coinName = "Bitcoin",
        coinImageUrl = "",
        currentPriceUsd = price,
        timestampMillis = ts,
        horizon = "SHORT_TERM",
        score = score,
        verdict = if (score > 0) "BUY" else "SELL",
        agreementPercent = 82,
        marketRegime = regime,
        higherTimeframeTrend = htf,
        atrPercent = 1.4,
        vwapPrice = 99.6,
        smartAlerts = emptyList(),
        pillars = listOf(SimPillarSnapshot("TECHNICAL", true, score, 30, 30)),
        setups = listOf(
            SimSetupCandidateInput(
                style = "CONSERVATIVE_PULLBACK",
                direction = if (score > 0) SimTradeDirection.LONG else SimTradeDirection.SHORT,
                status = "READY",
                entryLow = 99.3,
                entryHigh = 99.8,
                entryTriggerPrice = 99.55,
                stopLossPrice = if (score > 0) 98.5 else 101.2,
                target1Price = if (score > 0) 103.0 else 96.5,
                target2Price = if (score > 0) 105.0 else 94.0,
                riskRewardRatio = 3.29,
                anchor = "VWAP",
                isRecommended = true
            )
        ),
        hasConflict = false,
        isLoadingInitial = false
    )

    @Test
    fun `market momentum executes real MARKET BUY saves LIVE trade with HTF trend and attaches Dual OCO`() = runBlocking {
        val vault = FakeVaultStore(activeVault())
        val coordinator = buildCoordinator(vault)
        val repo = FakeLiveRepository()
        val port = FakeExecutionPort().apply { fillPriceOverride = 100.05 }
        val manager = BinanceLiveExecutionManager(repo, coordinator, port)

        manager.onSignalAndPriceUpdate(bullishPullbackSignal(score = 45, price = 100.0))

        assertEquals(1, port.submittedOrders.size)
        assertEquals(ExchangeOrderType.MARKET, port.submittedOrders.single().orderType)
        val saved = repo.liveTrades.single()
        assertEquals("LIVE", saved.executionMode)
        assertEquals(SimTradeStatus.OPEN, saved.status)
        assertEquals("BULLISH", saved.entryHtfTrend)
        assertEquals(1001L, saved.tp1OrderListId)
        assertEquals(1002L, saved.tp2OrderListId)
        assertTrue(port.emergencySells.isEmpty())
    }

    @Test
    fun `when protective OCO fails manager emergency sells pauses bot with OCO_FAILED`() = runBlocking {
        val vault = FakeVaultStore(activeVault())
        val coordinator = buildCoordinator(vault)
        val repo = FakeLiveRepository()
        val port = FakeExecutionPort().apply { ocoShouldFail = true }
        val manager = BinanceLiveExecutionManager(repo, coordinator, port)

        manager.onSignalAndPriceUpdate(bullishPullbackSignal(score = 45, price = 100.0))

        assertEquals(1, port.emergencySells.size)
        val saved = repo.liveTrades.single()
        assertEquals(SimTradeStatus.CLOSED, saved.status)
        assertEquals(SimTradeCloseReason.EMERGENCY_CLOSE, saved.closeReason)
        assertFalse(vault.state.value.isLiveBotActive)
        assertEquals("OCO_FAILED", vault.state.value.lastPauseReason)
    }

    @Test
    fun `limit pullback submits LIMIT order then reconciliation promotes FILLED order and places OCO`() = runBlocking {
        val vault = FakeVaultStore(activeVault())
        val coordinator = buildCoordinator(vault)
        val repo = FakeLiveRepository()
        val port = FakeExecutionPort()
        val manager = BinanceLiveExecutionManager(repo, coordinator, port)

        manager.onSignalAndPriceUpdate(bullishPullbackSignal(score = 34, price = 100.0))

        assertEquals(1, port.submittedOrders.size)
        val req = port.submittedOrders.single()
        assertEquals(ExchangeOrderType.LIMIT, req.orderType)
        assertFalse(req.postOnly)
        val armed = repo.liveTrades.single()
        assertEquals(SimTradeStatus.ARMED, armed.status)
        assertEquals("LIVE", armed.executionMode)
        assertNotNull(armed.clientOrderId)

        // Simulate fill on Binance discovered during reconciliation
        port.queriedStatusAck = ExchangeOrderAck(
            clientOrderId = armed.clientOrderId!!,
            exchangeOrderId = armed.exchangeOrderId!!,
            status = ExchangeOrderStatus.FILLED,
            executedQty = armed.initialQuantity,
            avgFillPrice = 99.55,
            feeUsd = armed.initialQuantity * 99.55 * 0.001
        )
        manager.reconcileActiveTradesWithExchange(nowMillis = 25_000L)

        val opened = repo.liveTrades.single()
        assertEquals(SimTradeStatus.OPEN, opened.status)
        assertEquals(99.55, opened.avgEntryPrice, 0.0001)
        assertEquals(1001L, opened.tp1OrderListId)
        assertEquals(1002L, opened.tp2OrderListId)
    }

    @Test
    fun `SHORT signals are strictly blocked on Binance Spot without submitting orders`() = runBlocking {
        val vault = FakeVaultStore(activeVault())
        val coordinator = buildCoordinator(vault)
        val repo = FakeLiveRepository()
        val port = FakeExecutionPort()
        val manager = BinanceLiveExecutionManager(repo, coordinator, port)

        manager.onSignalAndPriceUpdate(
            bullishPullbackSignal(score = -45, price = 100.0, htf = "BEARISH", regime = "TRENDING_DOWN")
        )

        assertTrue(port.submittedOrders.isEmpty())
        assertTrue(repo.liveTrades.isEmpty())
    }

    @Test
    fun `partial Dual-OCO failure cancels accepted leg emergency sells and pauses with OCO_FAILED`() = runBlocking {
        val vault = FakeVaultStore(activeVault())
        val coordinator = buildCoordinator(vault)
        val repo = FakeLiveRepository()
        val port = FakeExecutionPort().apply { partialOcoShouldFail = true }
        val manager = BinanceLiveExecutionManager(repo, coordinator, port)

        manager.onSignalAndPriceUpdate(bullishPullbackSignal(score = 45, price = 100.0))

        assertEquals(listOf(1001L), port.cancelledOcoIds)
        assertEquals(1, port.emergencySells.size)
        val saved = repo.liveTrades.single()
        assertEquals(SimTradeStatus.CLOSED, saved.status)
        assertEquals(SimTradeCloseReason.EMERGENCY_CLOSE, saved.closeReason)
        assertFalse(vault.state.value.isLiveBotActive)
        assertEquals("OCO_FAILED", vault.state.value.lastPauseReason)
    }

    @Test
    fun `transient openOrderLists sync failure never falsely closes open LIVE trade`() = runBlocking {
        val vault = FakeVaultStore(activeVault())
        val coordinator = buildCoordinator(vault)
        val repo = FakeLiveRepository()
        val port = FakeExecutionPort()
        val manager = BinanceLiveExecutionManager(repo, coordinator, port)

        manager.onSignalAndPriceUpdate(bullishPullbackSignal(score = 45, price = 100.0))
        val opened = repo.liveTrades.single()
        assertEquals(SimTradeStatus.OPEN, opened.status)

        // Simulate transient API failure returning empty openOrderLists with openOrderListsLoaded = false
        coordinator.setAccountSnapshotForTest(
            BinanceLiveAccountSnapshot(
                quoteAsset = "USDT",
                freeUsdt = 400.0,
                openOrderLists = emptyList(),
                openOrderListsLoaded = false,
                syncedAtMillis = 20_000L
            )
        )
        manager.reconcileActiveTradesWithExchange(nowMillis = 21_000L)

        assertEquals(SimTradeStatus.OPEN, repo.liveTrades.single().status)
    }

    @Test
    fun `unresolved MARKET timeout keeps trade ARMED for reconciliation without duplicate reject cooldown`() = runBlocking {
        val vault = FakeVaultStore(activeVault())
        val coordinator = buildCoordinator(vault)
        val repo = FakeLiveRepository()
        val port = FakeExecutionPort().apply { marketSubmitStatusOverride = ExchangeOrderStatus.SUBMITTED }
        val manager = BinanceLiveExecutionManager(repo, coordinator, port)

        manager.onSignalAndPriceUpdate(bullishPullbackSignal(score = 45, price = 100.0))

        val saved = repo.liveTrades.single()
        assertEquals(SimTradeStatus.ARMED, saved.status)
        assertNotNull(saved.clientOrderId)
        assertEquals("EXCHANGE_OPEN", saved.syncStatus)
        assertEquals(null, repo.getActiveCoinCooldownUntil("live:bitcoin", 10_000L))
    }

    @Test
    fun `cancelLocalArmedTrade cancels local stop-watch ARMED live order cleanly`() = runBlocking {
        val vault = FakeVaultStore(activeVault())
        val coordinator = buildCoordinator(vault)
        val repo = FakeLiveRepository()
        val port = FakeExecutionPort()
        val manager = BinanceLiveExecutionManager(repo, coordinator, port)

        manager.onSignalAndPriceUpdate(bullishPullbackSignal(score = 34, price = 100.0))
        val armed = repo.liveTrades.single()
        assertTrue(manager.cancelLocalArmedTrade(armed.id, nowMillis = 20_000L))

        val updated = repo.liveTrades.single()
        assertEquals(SimTradeStatus.CANCELLED, updated.status)
        assertEquals(SimTradeCloseReason.MANUAL, updated.closeReason)
        assertEquals(0.0, updated.reservedMarginUsd, 0.0001)
    }

    @Test
    fun `latestPricesFlow updates reactively on updateLivePrice and signal ticks`() = runBlocking {
        val vault = FakeVaultStore(activeVault())
        val coordinator = buildCoordinator(vault)
        val repo = FakeLiveRepository()
        val port = FakeExecutionPort()
        val manager = BinanceLiveExecutionManager(repo, coordinator, port)

        manager.updateLivePrice("Bitcoin", 101.25)
        assertEquals(101.25, manager.latestPricesFlow.value["bitcoin"] ?: 0.0, 0.0001)
        assertEquals(101.25, manager.latestPriceFor("bitcoin") ?: 0.0, 0.0001)

        manager.onSignalAndPriceUpdate(bullishPullbackSignal(score = 45, price = 104.5))
        assertEquals(104.5, manager.latestPricesFlow.value["bitcoin"] ?: 0.0, 0.0001)
        assertEquals(104.5, manager.latestPriceFor("BITCOIN") ?: 0.0, 0.0001)
    }

    @Test
    fun `when OCO fails and emergencyMarketSell is rejected trade stays OPEN with OCO_FAILED`() = runBlocking {
        val vault = FakeVaultStore(activeVault())
        val coordinator = buildCoordinator(vault)
        val repo = FakeLiveRepository()
        val port = FakeExecutionPort().apply {
            ocoShouldFail = true
            emergencySellShouldReject = true
        }
        val manager = BinanceLiveExecutionManager(repo, coordinator, port)

        manager.onSignalAndPriceUpdate(bullishPullbackSignal(score = 45, price = 100.0))

        assertEquals(1, port.emergencySells.size)
        val saved = repo.liveTrades.single()
        assertEquals(SimTradeStatus.OPEN, saved.status)
        assertTrue(saved.remainingQuantity > 0.0)
        assertEquals("OCO_FAILED", saved.syncStatus)
        assertFalse(vault.state.value.isLiveBotActive)
        assertEquals("OCO_FAILED", vault.state.value.lastPauseReason)
        assertTrue(repo.events.any { it.detail.contains("ALERTA URGENTE") && it.detail.contains("ABERTA") })
    }

    @Test
    fun `collapsed single-OCO TP1 close reconciles as TP1_TRAILING win with no SL_FULL cooldown`() = runBlocking {
        val vault = FakeVaultStore(activeVault())
        val coordinator = buildCoordinator(vault)
        val repo = FakeLiveRepository()
        val port = FakeExecutionPort()
        val manager = BinanceLiveExecutionManager(repo, coordinator, port)

        val tradeId = repo.commitLiveTrade(
            trade = SimulatedTrade(
                coinId = "bitcoin",
                coinSymbol = "BTC",
                coinName = "Bitcoin",
                coinImageUrl = "",
                profile = SimBotRiskProfile.ADVANCED,
                direction = SimTradeDirection.LONG,
                status = SimTradeStatus.OPEN,
                setupStyle = "CONSERVATIVE_PULLBACK",
                setupAnchor = "VWAP",
                horizon = "SHORT_TERM",
                entryLow = 99.8,
                entryHigh = 100.2,
                entryTriggerPrice = 100.0,
                avgEntryPrice = 100.0,
                initialStopLossPrice = 98.5,
                currentStopLossPrice = 98.5,
                target1Price = 103.0,
                target2Price = 106.0,
                plannedRiskReward = 2.0,
                riskAllocatedUsd = 0.30,
                initialQuantity = 0.2,
                remainingQuantity = 0.2,
                reservedMarginUsd = 0.0,
                totalFeesUsd = 0.02,
                realizedPnlUsd = 0.0,
                closePrice = null,
                closeReason = SimTradeCloseReason.NONE,
                tp1Hit = false,
                tp1FillPrice = null,
                tp1FilledAtMillis = null,
                createdAtMillis = 10_000L,
                enteredAtMillis = 10_000L,
                closedAtMillis = null,
                expiresAtMillis = 50_000L,
                lastObservedPrice = 103.1,
                mfePct = 3.1,
                maePct = 0.0,
                hadAppPause = false,
                entryScore = 40,
                entryVerdict = "BUY",
                entryAgreementPct = 80,
                entryMarketRegime = "TRENDING_UP",
                entryHtfTrend = "BULLISH",
                entryAtrPct = 1.4,
                entryVwapDistancePct = 0.0,
                entrySmartAlerts = emptyList(),
                entryPillars = emptyList(),
                tp1Fraction = 1.0,
                tp1OrderListId = 2001L,
                tp2OrderListId = null,
                executionMode = "LIVE",
                syncStatus = "SYNCED"
            ),
            events = emptyList(),
            isNewTrade = true
        )

        port.ocoListStatusOverride = { listId ->
            BinanceOcoListStatus(
                orderListId = listId,
                state = BinanceOcoListState.ALL_DONE,
                filledOrderAck = ExchangeOrderAck(
                    clientOrderId = "CTL_BTC_OC1_FILL",
                    exchangeOrderId = "9001",
                    status = ExchangeOrderStatus.FILLED,
                    executedQty = 0.2,
                    avgFillPrice = 103.0,
                    feeUsd = 0.0206
                )
            )
        }
        manager.updateLivePrice("bitcoin", 103.1)
        coordinator.setAccountSnapshotForTest(
            BinanceLiveAccountSnapshot(
                quoteAsset = "USDT",
                freeUsdt = 500.0,
                openOrderLists = emptyList(),
                openOrderListsLoaded = true,
                syncedAtMillis = 20_000L
            )
        )
        manager.reconcileActiveTradesWithExchange(nowMillis = 21_000L)

        val closed = repo.getTradeById(tradeId)!!
        assertEquals(SimTradeStatus.CLOSED, closed.status)
        assertEquals(SimTradeCloseReason.TP1_TRAILING, closed.closeReason)
        assertEquals(103.0, closed.closePrice ?: 0.0, 0.0001)
        assertEquals(0.0406, closed.totalFeesUsd, 0.0001)
        assertTrue(closed.tp1Hit)
        assertTrue(closed.realizedPnlUsd > 0.0)
        assertEquals(null, repo.getActiveCoinCooldownUntil("live:bitcoin", 21_000L))
    }

    @Test
    fun `stale openOrderLists snapshot predating OCO placement never falsely closes new trade as SL_FULL`() = runBlocking {
        val vault = FakeVaultStore(activeVault())
        val coordinator = buildCoordinator(vault)
        val repo = FakeLiveRepository()
        val port = FakeExecutionPort().apply {
            // Even if port would say ALL_DONE, snapshot predates OCO creation so it must be ignored
            ocoListStatusOverride = { listId ->
                BinanceOcoListStatus(
                    orderListId = listId,
                    state = BinanceOcoListState.ALL_DONE,
                    filledOrderAck = ExchangeOrderAck("C", "1", ExchangeOrderStatus.FILLED, 1.0, 98.5, 0.01)
                )
            }
        }
        val manager = BinanceLiveExecutionManager(repo, coordinator, port)

        manager.onSignalAndPriceUpdate(bullishPullbackSignal(score = 34, price = 100.0, ts = 10_000L))
        val armed = repo.liveTrades.single()
        port.queriedStatusAck = ExchangeOrderAck(
            clientOrderId = armed.clientOrderId!!,
            exchangeOrderId = armed.exchangeOrderId!!,
            status = ExchangeOrderStatus.FILLED,
            executedQty = armed.initialQuantity,
            avgFillPrice = 99.55,
            feeUsd = 0.01
        )
        // Snapshot synced at t=24_000 (empty openOrderLists) BEFORE fill reconciliation creates OCOs at t=25_000
        coordinator.setAccountSnapshotForTest(
            BinanceLiveAccountSnapshot(
                quoteAsset = "USDT",
                freeUsdt = 400.0,
                openOrderLists = emptyList(),
                openOrderListsLoaded = true,
                syncedAtMillis = 24_000L
            )
        )
        manager.reconcileActiveTradesWithExchange(nowMillis = 25_000L)
        assertEquals(SimTradeStatus.OPEN, repo.liveTrades.single().status)

        // Second executionReport arrives 691ms later while snapshot is still from t=24_000 (< 25_000)
        manager.reconcileActiveTradesWithExchange(nowMillis = 25_691L)

        val stillOpen = repo.liveTrades.single()
        assertEquals(SimTradeStatus.OPEN, stillOpen.status)
        assertEquals(0, port.queriedOrderListCalls)
        assertEquals(null, repo.getActiveCoinCooldownUntil("live:bitcoin", 25_691L))
    }

    @Test
    fun `missing OCO in snapshot stays OPEN when REST queryOrderListStatus reports EXECUTING or UNKNOWN`() = runBlocking {
        val vault = FakeVaultStore(activeVault())
        val coordinator = buildCoordinator(vault)
        val repo = FakeLiveRepository()
        val port = FakeExecutionPort()
        val manager = BinanceLiveExecutionManager(repo, coordinator, port)

        manager.onSignalAndPriceUpdate(bullishPullbackSignal(score = 45, price = 100.0, ts = 10_000L))
        coordinator.setAccountSnapshotForTest(
            BinanceLiveAccountSnapshot(
                quoteAsset = "USDT",
                freeUsdt = 400.0,
                openOrderLists = emptyList(),
                openOrderListsLoaded = true,
                syncedAtMillis = 15_000L
            )
        )

        port.ocoListStatusOverride = { listId -> BinanceOcoListStatus(listId, BinanceOcoListState.EXECUTING) }
        manager.reconcileActiveTradesWithExchange(nowMillis = 16_000L)
        assertEquals(SimTradeStatus.OPEN, repo.liveTrades.single().status)

        port.ocoListStatusOverride = { listId -> BinanceOcoListStatus(listId, BinanceOcoListState.UNKNOWN) }
        manager.reconcileActiveTradesWithExchange(nowMillis = 17_000L)
        assertEquals(SimTradeStatus.OPEN, repo.liveTrades.single().status)
        assertEquals(null, repo.getActiveCoinCooldownUntil("live:bitcoin", 17_000L))
    }

    @Test
    fun `all OCO lists ALL_DONE without any fill keeps trade OPEN as OCO_FAILED instead of fake SL_FULL`() = runBlocking {
        val vault = FakeVaultStore(activeVault())
        val coordinator = buildCoordinator(vault)
        val repo = FakeLiveRepository()
        val port = FakeExecutionPort().apply {
            ocoListStatusOverride = { listId ->
                BinanceOcoListStatus(listId, BinanceOcoListState.ALL_DONE, filledOrderAck = null)
            }
        }
        val manager = BinanceLiveExecutionManager(repo, coordinator, port)

        manager.onSignalAndPriceUpdate(bullishPullbackSignal(score = 45, price = 100.0, ts = 10_000L))
        coordinator.setAccountSnapshotForTest(
            BinanceLiveAccountSnapshot(
                quoteAsset = "USDT",
                freeUsdt = 400.0,
                openOrderLists = emptyList(),
                openOrderListsLoaded = true,
                syncedAtMillis = 15_000L
            )
        )
        manager.reconcileActiveTradesWithExchange(nowMillis = 16_000L)

        val saved = repo.liveTrades.single()
        assertEquals(SimTradeStatus.OPEN, saved.status)
        assertEquals("OCO_FAILED", saved.syncStatus)
        assertEquals(null, saved.tp1OrderListId)
        assertEquals(null, saved.tp2OrderListId)
        assertEquals(null, repo.getActiveCoinCooldownUntil("live:bitcoin", 16_000L))
    }

    @Test
    fun `PRE_TP1_PROFIT_LOCK reconciliation uses actual Binance fill price and fee instead of lastObservedPrice`() = runBlocking {
        val vault = FakeVaultStore(activeVault())
        val coordinator = buildCoordinator(vault)
        val repo = FakeLiveRepository()
        val port = FakeExecutionPort()
        val manager = BinanceLiveExecutionManager(repo, coordinator, port)

        val tradeId = repo.commitLiveTrade(
            trade = SimulatedTrade(
                coinId = "bitcoin",
                coinSymbol = "BTC",
                coinName = "Bitcoin",
                coinImageUrl = "",
                profile = SimBotRiskProfile.ADVANCED,
                direction = SimTradeDirection.LONG,
                status = SimTradeStatus.OPEN,
                setupStyle = "BREAKOUT_MOMENTUM",
                setupAnchor = "KELTNER_CHANNEL",
                horizon = "SHORT_TERM",
                entryLow = 99.8,
                entryHigh = 100.2,
                entryTriggerPrice = 100.0,
                avgEntryPrice = 100.0,
                initialStopLossPrice = 98.5,
                currentStopLossPrice = 100.8,
                target1Price = 103.0,
                target2Price = 106.0,
                plannedRiskReward = 2.0,
                riskAllocatedUsd = 0.30,
                initialQuantity = 0.2,
                remainingQuantity = 0.2,
                reservedMarginUsd = 0.0,
                totalFeesUsd = 0.02,
                realizedPnlUsd = 0.0,
                closePrice = null,
                closeReason = SimTradeCloseReason.NONE,
                tp1Hit = false,
                tp1FillPrice = null,
                tp1FilledAtMillis = null,
                createdAtMillis = 10_000L,
                enteredAtMillis = 10_000L,
                closedAtMillis = null,
                expiresAtMillis = 50_000L,
                lastObservedPrice = 100.6,
                mfePct = 1.2,
                maePct = -0.2,
                hadAppPause = false,
                entryScore = 40,
                entryVerdict = "BUY",
                entryAgreementPct = 80,
                entryMarketRegime = "TRENDING_UP",
                entryHtfTrend = "BULLISH",
                entryAtrPct = 1.0,
                entryVwapDistancePct = 0.0,
                entrySmartAlerts = emptyList(),
                entryPillars = emptyList(),
                tp1Fraction = 1.0,
                tp1OrderListId = 3001L,
                tp2OrderListId = null,
                executionMode = "LIVE",
                syncStatus = "SYNCED"
            ),
            events = emptyList(),
            isNewTrade = true
        )

        manager.updateLivePrice("bitcoin", 100.6) // stale spot lower than actual raised stop fill 100.8
        port.ocoListStatusOverride = { listId ->
            BinanceOcoListStatus(
                orderListId = listId,
                state = BinanceOcoListState.ALL_DONE,
                filledOrderAck = ExchangeOrderAck(
                    clientOrderId = "CTL_BTC_OC1_SL",
                    exchangeOrderId = "9002",
                    status = ExchangeOrderStatus.FILLED,
                    executedQty = 0.2,
                    avgFillPrice = 100.82,
                    feeUsd = 0.015
                )
            )
        }
        coordinator.setAccountSnapshotForTest(
            BinanceLiveAccountSnapshot(
                quoteAsset = "USDT",
                freeUsdt = 500.0,
                openOrderLists = emptyList(),
                openOrderListsLoaded = true,
                syncedAtMillis = 20_000L
            )
        )
        manager.reconcileActiveTradesWithExchange(nowMillis = 21_000L)

        val closed = repo.getTradeById(tradeId)!!
        assertEquals(SimTradeStatus.CLOSED, closed.status)
        assertEquals(SimTradeCloseReason.PRE_TP1_PROFIT_LOCK, closed.closeReason)
        assertEquals(100.82, closed.closePrice ?: 0.0, 0.0001)
        assertEquals(0.035, closed.totalFeesUsd, 0.0001)
        assertEquals(((100.82 - 100.0) * 0.2) - 0.015, closed.realizedPnlUsd, 0.0001)
    }
}
