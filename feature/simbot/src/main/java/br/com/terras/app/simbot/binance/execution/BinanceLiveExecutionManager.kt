package br.com.terras.app.simbot.binance.execution

import br.com.terras.app.simbot.data.SimBotRepository
import br.com.terras.app.simbot.domain.ExchangeExecutionConfig
import br.com.terras.app.simbot.domain.ExchangeOrderAck
import br.com.terras.app.simbot.domain.ExchangeOrderRequest
import br.com.terras.app.simbot.domain.ExchangeOrderSide
import br.com.terras.app.simbot.domain.ExchangeOrderStatus
import br.com.terras.app.simbot.domain.ExchangeOrderType
import br.com.terras.app.simbot.domain.ExchangeSymbolFilters
import br.com.terras.app.simbot.domain.SimBotAccount
import br.com.terras.app.simbot.domain.SimBotAccountStatus
import br.com.terras.app.simbot.domain.SimBotEngine
import br.com.terras.app.simbot.domain.SimBotNotificationEvent
import br.com.terras.app.simbot.domain.SimBotProfileMatrix
import br.com.terras.app.simbot.domain.SimBotRiskProfile
import br.com.terras.app.simbot.domain.SimConfluenceSignalInput
import br.com.terras.app.simbot.domain.SimTradeCloseReason
import br.com.terras.app.simbot.domain.SimTradeDirection
import br.com.terras.app.simbot.domain.SimTradeEventType
import br.com.terras.app.simbot.domain.SimTradeStatus
import br.com.terras.app.simbot.domain.SimulatedTrade
import br.com.terras.app.simbot.domain.SimulatedTradeEvent
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

/**
 * Narrow port over [BinanceSpotExecutionGateway] so live execution logic can be unit-tested
 * deterministically with fake exchange acks and zero network calls.
 */
interface BinanceLiveExecutionPort {
    val executionConfig: ExchangeExecutionConfig
    fun generateClientOrderId(coinSymbol: String, action: String, timestampMillis: Long): String
    suspend fun getOrRefreshFilters(coinSymbol: String): CachedBinanceSymbolRule?
    suspend fun submitOrder(request: ExchangeOrderRequest): ExchangeOrderAck
    suspend fun queryOrderStatus(symbol: String, clientOrderId: String): ExchangeOrderAck?
    suspend fun queryOrderListStatus(symbol: String, orderListId: Long): BinanceOcoListStatus
    suspend fun cancelOrder(symbol: String, clientOrderId: String): Boolean
    suspend fun cancelOrderList(symbol: String, orderListId: Long): Boolean
    suspend fun syncProtectiveOrders(
        symbol: String,
        remainingQty: Double,
        stopLossPrice: Double,
        tp1Price: Double?,
        tp1Qty: Double,
        tp2Price: Double,
        tp2Qty: Double,
        timestampMillis: Long
    ): List<ExchangeOrderAck>
    suspend fun emergencyMarketSell(
        symbol: String,
        quantity: Double,
        timestampMillis: Long
    ): ExchangeOrderAck
}

@Singleton
class BinanceSpotLiveExecutionPort @Inject constructor(
    private val gateway: BinanceSpotExecutionGateway
) : BinanceLiveExecutionPort {
    override val executionConfig: ExchangeExecutionConfig
        get() = gateway.executionConfig

    override fun generateClientOrderId(coinSymbol: String, action: String, timestampMillis: Long): String =
        gateway.generateClientOrderId(coinSymbol, action, timestampMillis)

    override suspend fun getOrRefreshFilters(coinSymbol: String): CachedBinanceSymbolRule? =
        gateway.getOrRefreshFilters(coinSymbol)

    override suspend fun submitOrder(request: ExchangeOrderRequest): ExchangeOrderAck =
        gateway.submitOrder(request)

    override suspend fun queryOrderStatus(symbol: String, clientOrderId: String): ExchangeOrderAck? =
        gateway.queryOrderStatus(symbol, clientOrderId)

    override suspend fun queryOrderListStatus(symbol: String, orderListId: Long): BinanceOcoListStatus =
        gateway.queryOrderListStatus(symbol, orderListId)

    override suspend fun cancelOrder(symbol: String, clientOrderId: String): Boolean =
        gateway.cancelOrder(symbol, clientOrderId)

    override suspend fun cancelOrderList(symbol: String, orderListId: Long): Boolean =
        gateway.cancelOrderList(symbol, orderListId)

    override suspend fun syncProtectiveOrders(
        symbol: String,
        remainingQty: Double,
        stopLossPrice: Double,
        tp1Price: Double?,
        tp1Qty: Double,
        tp2Price: Double,
        tp2Qty: Double,
        timestampMillis: Long
    ): List<ExchangeOrderAck> = gateway.syncProtectiveOrders(
        coinId = symbol.lowercase(Locale.US),
        symbol = symbol,
        direction = SimTradeDirection.LONG,
        remainingQty = remainingQty,
        stopLossPrice = stopLossPrice,
        tp1Price = tp1Price,
        tp1Qty = tp1Qty,
        tp2Price = tp2Price,
        tp2Qty = tp2Qty,
        timestampMillis = timestampMillis
    )

    override suspend fun emergencyMarketSell(
        symbol: String,
        quantity: Double,
        timestampMillis: Long
    ): ExchangeOrderAck = gateway.emergencyMarketSell(symbol, quantity, timestampMillis)
}

/**
 * Connects live [MarketStreamHub] confluence signals to real Binance Spot (LONG-only) execution.
 *
 * Safety invariants:
 * - Strictly isolated from simulated trades (`executionMode = "LIVE"`, never mutates `sim_bot_account`).
 * - Sizes every trade against `min(maxAllocatedCapitalUsd, real free USDT/USDC balance + reserved live margin)`.
 * - Enforces rolling 24h Daily Loss Kill-Switch (`maxDailyLossPct`) and pauses live entries on breach.
 * - Uses `MARKET` BUY on immediate `MARKET_MOMENTUM` and triggered `BREAKOUT_MOMENTUM` (avoiding Binance BUY
 *   `STOP_LOSS_LIMIT` rejection pitfalls) and GTC `LIMIT` BUY for `CONSERVATIVE_PULLBACK`.
 * - Protects every filled Spot position server-side via Dual-OCO; if OCO placement fails, executes an
 *   emergency `MARKET SELL` immediately and pauses live entries with `OCO_FAILED`.
 */
@Singleton
class BinanceLiveExecutionManager @Inject constructor(
    private val repository: SimBotRepository,
    private val coordinator: BinanceLiveSessionCoordinator,
    private val executionPort: BinanceLiveExecutionPort
) {
    private val evalMutex = Mutex()
    private val lastObservedPriceByCoin = ConcurrentHashMap<String, Double>()
    private val lastExcursionPersistAt = ConcurrentHashMap<Long, Long>()
    private val lastOcoPlacedAtByTradeId = ConcurrentHashMap<Long, Long>()

    private val _latestPricesFlow = MutableStateFlow<Map<String, Double>>(emptyMap())
    val latestPricesFlow: StateFlow<Map<String, Double>> = _latestPricesFlow.asStateFlow()

    private val _lastSkipReasonByCoin = MutableStateFlow<Map<String, String>>(emptyMap())
    val lastSkipReasonByCoin: StateFlow<Map<String, String>> = _lastSkipReasonByCoin.asStateFlow()

    private val _notifications = MutableSharedFlow<SimBotNotificationEvent>(extraBufferCapacity = 16)
    val notifications: SharedFlow<SimBotNotificationEvent> = _notifications.asSharedFlow()

    fun latestPriceFor(coinId: String): Double? {
        val key = coinId.trim().lowercase(Locale.US)
        return lastObservedPriceByCoin[key] ?: lastObservedPriceByCoin[coinId]
    }

    fun updateLivePrice(coinId: String, priceUsd: Double) {
        if (!priceUsd.isFinite() || priceUsd <= 0.0) return
        val key = coinId.trim().lowercase(Locale.US)
        if (key.isEmpty()) return
        lastObservedPriceByCoin[key] = priceUsd
        _latestPricesFlow.update { current ->
            if (current[key] == priceUsd) current else current + (key to priceUsd)
        }
    }

    suspend fun onSignalAndPriceUpdate(signal: SimConfluenceSignalInput) {
        if (!signal.currentPriceUsd.isFinite() || signal.currentPriceUsd <= 0.0) return
        val vault = coordinator.vaultState.value
        if (!vault.isConfigured) return

        updateLivePrice(signal.coinId, signal.currentPriceUsd)

        evalMutex.withLock {
            val freshVault = coordinator.vaultState.value
            if (!freshVault.isConfigured) return@withLock

            val activeLiveTrades = repository.getActiveLiveTrades().toMutableList()
            val existingForCoin = activeLiveTrades.firstOrNull { it.coinId == signal.coinId }
            // Strictly block NEW entries when paused, while continuing to manage existing active positions
            if (!freshVault.isLiveBotActive && existingForCoin == null) return@withLock

            val now = signal.timestampMillis.takeIf { it > 0L } ?: System.currentTimeMillis()
            val snapshot = coordinator.accountSnapshot.value ?: run {
                coordinator.reconcileNow()
                coordinator.accountSnapshot.value
            } ?: return@withLock

            val maxCapital = freshVault.maxAllocatedCapitalUsd.coerceAtLeast(0.0)
            if (maxCapital <= 0.0 && existingForCoin == null) {
                recordSkip(signal.coinId, "CAPITAL_ZERO")
                return@withLock
            }

            if (freshVault.isLiveBotActive &&
                maxCapital > 0.0 &&
                checkDailyLossLimitAndPause(freshVault.profile, maxCapital, activeLiveTrades, now) &&
                existingForCoin == null
            ) {
                return@withLock
            }

            val execConfig = executionPort.executionConfig
            val rule = executionPort.getOrRefreshFilters(signal.coinSymbol)
            if (rule == null || !rule.isTrading) {
                recordSkip(signal.coinId, "SYMBOL_UNAVAILABLE")
                return@withLock
            }
            val filters = rule.filters
            val syntheticAccount = buildSyntheticAccount(
                profile = freshVault.profile,
                maxCapitalUsd = maxCapital.coerceAtLeast(1.0),
                freeQuoteUsd = snapshot.activeFreeQuote,
                activeLiveTrades = activeLiveTrades,
                nowMillis = now
            )

            if (existingForCoin != null) {
                handleExistingLiveTrade(
                    account = syntheticAccount,
                    trade = existingForCoin,
                    activeTrades = activeLiveTrades,
                    signal = signal,
                    filters = filters,
                    nowMillis = now
                )
                return@withLock
            }

            if (signal.isLoadingInitial) return@withLock
            val cooldownUntil = repository.getActiveCoinCooldownUntil(liveCooldownKey(signal.coinId), now)
            val lastClosedTrade = repository.getLastClosedLiveTradeForCoin(signal.coinId)
            val lastClosedAt = maxOf(lastClosedTrade?.closedAtMillis ?: 0L, cooldownUntil ?: 0L)
                .takeIf { it > 0L }
            val lastClosedWasSl = lastClosedTrade?.closeReason == SimTradeCloseReason.SL_FULL

            val evaluation = SimBotEngine.evaluateSetupWithReason(
                signal = signal,
                profile = freshVault.profile,
                activeTrades = activeLiveTrades,
                lastClosedAtMillis = lastClosedAt,
                nowMillis = now,
                lastClosedWasStopLoss = lastClosedWasSl,
                executionConfig = execConfig
            )
            val chosenSetup = evaluation.setup
            if (chosenSetup == null) {
                recordSkip(signal.coinId, evaluation.skipReason?.name ?: "NO_SETUP")
                return@withLock
            }

            // Extra Spot safety guard (defense in depth alongside SPOT_ONLY config)
            if (chosenSetup.direction != SimTradeDirection.LONG) {
                recordSkip(signal.coinId, "SHORT_NOT_SUPPORTED_ON_SPOT")
                return@withLock
            }

            val armedTransition = SimBotEngine.armTrade(
                account = syntheticAccount,
                signal = signal,
                setup = chosenSetup,
                nowMillis = now,
                executionConfig = execConfig,
                symbolFilters = filters
            ) ?: run {
                recordSkip(signal.coinId, "ORDER_TOO_SMALL")
                return@withLock
            }

            clearSkip(signal.coinId)
            val baseTrade = armedTransition.updatedTrade.copy(executionMode = MODE_LIVE)
            val isMarket = chosenSetup.style.equals(SimBotEngine.STYLE_MARKET_MOMENTUM, ignoreCase = true)
            val isBreakout = chosenSetup.style.equals(SimBotEngine.STYLE_BREAKOUT_MOMENTUM, ignoreCase = true)

            when {
                isMarket -> executeMarketEntryAndProtect(
                    armedTrade = baseTrade,
                    armedEvents = armedTransition.events,
                    filters = filters,
                    nowMillis = now,
                    isNewTrade = true
                )
                isBreakout -> {
                    // Hold breakout stop-entry locally and trigger a clean MARKET BUY on cross
                    // so we never hit Binance BUY STOP_LOSS_LIMIT rejections.
                    val localTrade = baseTrade.copy(syncStatus = SYNC_LOCAL_STOP_WATCH)
                    repository.commitLiveTrade(localTrade, armedTransition.events, isNewTrade = true)
                }
                else -> executeLimitPullbackEntry(
                    armedTrade = baseTrade,
                    armedEvents = armedTransition.events,
                    filters = filters,
                    nowMillis = now
                )
            }
        }
    }

    suspend fun reconcileActiveTradesWithExchange(nowMillis: Long = System.currentTimeMillis()) {
        val vault = coordinator.vaultState.value
        if (!vault.isConfigured) return

        evalMutex.withLock {
            val activeLiveTrades = repository.getActiveLiveTrades()
            if (activeLiveTrades.isEmpty()) return@withLock
            val snapshot = coordinator.accountSnapshot.value ?: return@withLock
            val openOrderListIds = snapshot.openOrderLists.map { it.orderListId }.toSet()

            for (trade in activeLiveTrades) {
                when (trade.status) {
                    SimTradeStatus.ARMED -> reconcileArmedLiveTrade(trade, nowMillis)
                    SimTradeStatus.OPEN, SimTradeStatus.PARTIAL_TP1 -> {
                        if (snapshot.openOrderListsLoaded) {
                            reconcileOpenLiveTrade(trade, snapshot, openOrderListIds, nowMillis)
                        }
                    }
                    else -> Unit
                }
            }
        }
    }

    suspend fun cancelLocalArmedTrade(tradeId: Long, nowMillis: Long = System.currentTimeMillis()): Boolean {
        return evalMutex.withLock {
            val trade = repository.getTradeById(tradeId) ?: return@withLock false
            if (trade.executionMode != MODE_LIVE || trade.status != SimTradeStatus.ARMED) return@withLock false
            val exitPrice = lastObservedPriceByCoin[trade.coinId] ?: trade.lastObservedPrice
            repository.commitLiveTrade(
                trade = trade.copy(
                    status = SimTradeStatus.CANCELLED,
                    closeReason = SimTradeCloseReason.MANUAL,
                    closePrice = exitPrice,
                    closedAtMillis = nowMillis,
                    reservedMarginUsd = 0.0,
                    executionMode = MODE_LIVE,
                    syncStatus = SYNC_SYNCED
                ),
                events = listOf(
                    SimulatedTradeEvent(
                        tradeId = trade.id,
                        type = SimTradeEventType.CANCELLED,
                        price = exitPrice,
                        detail = "Ordem armada cancelada manualmente pelo usuário",
                        timestampMillis = nowMillis
                    )
                ),
                isNewTrade = false
            )
            true
        }
    }

    suspend fun emergencyCloseAllActiveTrades(nowMillis: Long = System.currentTimeMillis()): Boolean {
        return evalMutex.withLock {
            val activeLiveTrades = repository.getActiveLiveTrades()
            val ok = coordinator.emergencyCloseAll(activeLiveTrades)
            if (ok) {
                for (trade in activeLiveTrades) {
                    val exitPrice = lastObservedPriceByCoin[trade.coinId] ?: trade.lastObservedPrice
                    val pnl = if (trade.status.isPositionOpen && trade.remainingQuantity > 0.0) {
                        trade.realizedPnlUsd + ((exitPrice - trade.avgEntryPrice) * trade.remainingQuantity)
                    } else {
                        trade.realizedPnlUsd
                    }
                    repository.commitLiveTrade(
                        trade = trade.copy(
                            status = SimTradeStatus.CLOSED,
                            closeReason = SimTradeCloseReason.EMERGENCY_CLOSE,
                            closePrice = exitPrice,
                            closedAtMillis = nowMillis,
                            remainingQuantity = 0.0,
                            reservedMarginUsd = 0.0,
                            realizedPnlUsd = pnl,
                            tp1OrderListId = null,
                            tp2OrderListId = null,
                            executionMode = MODE_LIVE,
                            syncStatus = SYNC_SYNCED
                        ),
                        events = listOf(
                            SimulatedTradeEvent(
                                tradeId = trade.id,
                                type = SimTradeEventType.STOP_LOSS_HIT,
                                price = exitPrice,
                                detail = "Fechamento de emergência acionado pelo usuário",
                                timestampMillis = nowMillis
                            )
                        ),
                        isNewTrade = false
                    )
                    lastExcursionPersistAt.remove(trade.id)
                    lastOcoPlacedAtByTradeId.remove(trade.id)
                    _notifications.tryEmit(
                        SimBotNotificationEvent.TradeClosed(
                            symbol = trade.coinSymbol,
                            reason = SimTradeCloseReason.EMERGENCY_CLOSE,
                            pnlUsd = pnl
                        )
                    )
                }
            }
            ok
        }
    }

    private suspend fun handleExistingLiveTrade(
        account: SimBotAccount,
        trade: SimulatedTrade,
        activeTrades: List<SimulatedTrade>,
        signal: SimConfluenceSignalInput,
        filters: ExchangeSymbolFilters,
        nowMillis: Long
    ) {
        val execConfig = executionPort.executionConfig
        if (trade.status == SimTradeStatus.ARMED) {
            val isLocalBreakout = trade.syncStatus == SYNC_LOCAL_STOP_WATCH
            val transition = SimBotEngine.onPriceTick(
                account = account,
                trade = trade,
                currentPrice = signal.currentPriceUsd,
                nowMillis = nowMillis,
                signal = signal,
                executionConfig = execConfig,
                symbolFilters = filters
            )
            if (transition != null) {
                val updated = transition.updatedTrade
                when {
                    isLocalBreakout && updated.status == SimTradeStatus.OPEN -> {
                        executeMarketEntryAndProtect(
                            armedTrade = trade,
                            armedEvents = emptyList(),
                            filters = filters,
                            nowMillis = nowMillis,
                            isNewTrade = false
                        )
                    }
                    updated.status == SimTradeStatus.CANCELLED || updated.status == SimTradeStatus.EXPIRED -> {
                        cancelArmedOnExchangeIfNeeded(trade, updated, transition.events, filters, nowMillis)
                    }
                }
                return
            }

            val renewal = SimBotEngine.evaluateArmedOrderRenewal(
                account = account,
                existingTrade = trade,
                activeTrades = activeTrades,
                signal = signal,
                nowMillis = nowMillis,
                executionConfig = execConfig,
                symbolFilters = filters
            )
            if (renewal != null) {
                val cancelled = cancelArmedOnExchangeIfNeeded(
                    originalTrade = trade,
                    updatedTrade = renewal.cancelTransition.updatedTrade,
                    events = renewal.cancelTransition.events,
                    filters = filters,
                    nowMillis = nowMillis
                )
                if (cancelled) {
                    val newTrade = renewal.armTransition.updatedTrade.copy(executionMode = MODE_LIVE)
                    val isBreakout = newTrade.setupStyle.equals(SimBotEngine.STYLE_BREAKOUT_MOMENTUM, ignoreCase = true)
                    if (isBreakout) {
                        repository.commitLiveTrade(
                            newTrade.copy(syncStatus = SYNC_LOCAL_STOP_WATCH),
                            renewal.armTransition.events,
                            isNewTrade = true
                        )
                    } else {
                        executeLimitPullbackEntry(newTrade, renewal.armTransition.events, filters, nowMillis)
                    }
                }
            }
            return
        }

        // Open position: track excursion and propagate tightened stops / TIME_STOP to Binance OCOs
        val tickTransition = SimBotEngine.onPriceTick(
            account = account,
            trade = trade,
            currentPrice = signal.currentPriceUsd,
            nowMillis = nowMillis,
            signal = signal,
            executionConfig = execConfig,
            symbolFilters = filters
        )
        if (tickTransition != null) {
            val next = tickTransition.updatedTrade
            if (next.status == SimTradeStatus.CLOSED && next.closeReason == SimTradeCloseReason.TIME_STOP) {
                val cancelled = cancelProtectiveOcos(trade)
                if (!cancelled) {
                    coordinator.reconcileNow()
                    return
                }
                val sellAck = executionPort.emergencyMarketSell(trade.coinSymbol, trade.remainingQuantity, nowMillis)
                if (sellAck.status == ExchangeOrderStatus.REJECTED || sellAck.executedQty <= 0.0) {
                    // Re-protect position or reconcile instead of falsely closing an unsold trade
                    placeProtectiveOcosOrEmergencyExit(trade, emptyList(), filters, nowMillis, isNewTrade = false)
                    return
                }
                val closedPrice = sellAck.avgFillPrice.takeIf { it > 0.0 } ?: signal.currentPriceUsd
                val fee = trade.totalFeesUsd + sellAck.feeUsd
                val gross = (closedPrice - trade.avgEntryPrice) * trade.remainingQuantity
                val closedTrade = next.copy(
                    closePrice = closedPrice,
                    totalFeesUsd = fee,
                    realizedPnlUsd = trade.realizedPnlUsd + gross - sellAck.feeUsd,
                    executionMode = MODE_LIVE,
                    tp1OrderListId = null,
                    tp2OrderListId = null,
                    syncStatus = SYNC_SYNCED
                )
                repository.commitLiveTrade(closedTrade, tickTransition.events, isNewTrade = false)
                _notifications.tryEmit(
                    SimBotNotificationEvent.TradeClosed(
                        symbol = trade.coinSymbol,
                        reason = SimTradeCloseReason.TIME_STOP,
                        pnlUsd = closedTrade.realizedPnlUsd
                    )
                )
                lastExcursionPersistAt.remove(trade.id)
                lastOcoPlacedAtByTradeId.remove(trade.id)
                return
            }
            val stopTightened = next.status.isPositionOpen && next.currentStopLossPrice > trade.currentStopLossPrice * 1.0005
            if (stopTightened) {
                val cancelled = cancelProtectiveOcos(trade)
                if (!cancelled) {
                    // OCO may have already filled right before cancel; reconcile instead of double-selling
                    coordinator.reconcileNow()
                    return
                }
                val updatedTrade = trade.copy(
                    currentStopLossPrice = next.currentStopLossPrice,
                    mfePct = next.mfePct,
                    maePct = next.maePct,
                    lastObservedPrice = signal.currentPriceUsd
                )
                placeProtectiveOcosOrEmergencyExit(updatedTrade, tickTransition.events, filters, nowMillis, isNewTrade = false)
                return
            }

            val lastPersisted = lastExcursionPersistAt[trade.id] ?: 0L
            if (tickTransition.shouldPersist || (nowMillis - lastPersisted) >= EXCURSION_PERSIST_INTERVAL_MS) {
                repository.updateTrade(
                    trade.copy(
                        mfePct = next.mfePct,
                        maePct = next.maePct,
                        lastObservedPrice = signal.currentPriceUsd,
                        executionMode = MODE_LIVE
                    )
                )
                lastExcursionPersistAt[trade.id] = nowMillis
            }
        } else {
            val lastPersisted = lastExcursionPersistAt[trade.id] ?: 0L
            val movedEnough = trade.lastObservedPrice <= 0.0 ||
                abs(signal.currentPriceUsd - trade.lastObservedPrice) / trade.lastObservedPrice >= 0.0005
            if (movedEnough && (nowMillis - lastPersisted) >= EXCURSION_PERSIST_INTERVAL_MS) {
                repository.updateTrade(
                    trade.copy(
                        lastObservedPrice = signal.currentPriceUsd,
                        executionMode = MODE_LIVE
                    )
                )
                lastExcursionPersistAt[trade.id] = nowMillis
            }
        }
    }

    private suspend fun executeLimitPullbackEntry(
        armedTrade: SimulatedTrade,
        armedEvents: List<SimulatedTradeEvent>,
        filters: ExchangeSymbolFilters,
        nowMillis: Long
    ) {
        val clientId = executionPort.generateClientOrderId(armedTrade.coinSymbol, "LIM", nowMillis)
        val ack = executionPort.submitOrder(
            ExchangeOrderRequest(
                clientOrderId = clientId,
                coinId = armedTrade.coinId,
                symbol = armedTrade.coinSymbol,
                side = ExchangeOrderSide.BUY,
                orderType = ExchangeOrderType.LIMIT,
                quantity = armedTrade.initialQuantity,
                price = armedTrade.entryTriggerPrice,
                reduceOnly = false,
                postOnly = false, // GTC avoids immediate-match rejection on touch
                timestampMillis = nowMillis
            )
        )
        if (ack.status == ExchangeOrderStatus.REJECTED) {
            val detail = "Entrada LIMIT rejeitada pela Binance: ${ack.rejectReason ?: "REJECTED"}"
            repository.commitLiveTrade(
                trade = armedTrade.copy(
                    status = SimTradeStatus.CANCELLED,
                    closeReason = SimTradeCloseReason.SIGNAL_INVALIDATED,
                    closePrice = armedTrade.lastObservedPrice,
                    closedAtMillis = nowMillis,
                    reservedMarginUsd = 0.0,
                    clientOrderId = clientId,
                    syncStatus = SYNC_REJECTED
                ),
                events = armedEvents + SimulatedTradeEvent(
                    tradeId = 0L,
                    type = SimTradeEventType.CANCELLED,
                    price = armedTrade.lastObservedPrice,
                    detail = detail,
                    timestampMillis = nowMillis
                ),
                isNewTrade = true
            )
            repository.saveCoinCooldown(liveCooldownKey(armedTrade.coinId), nowMillis + REJECT_COOLDOWN_MS, "BINANCE_REJECT")
            return
        }

        if (ack.status == ExchangeOrderStatus.FILLED && ack.executedQty > 0.0) {
            val fillPrice = ack.avgFillPrice.takeIf { it > 0.0 } ?: armedTrade.entryTriggerPrice
            val openedTrade = armedTrade.copy(
                status = SimTradeStatus.OPEN,
                avgEntryPrice = fillPrice,
                initialQuantity = ack.executedQty,
                remainingQuantity = ack.executedQty,
                totalFeesUsd = ack.feeUsd,
                commissionAmount = ack.feeUsd,
                enteredAtMillis = nowMillis,
                clientOrderId = clientId,
                exchangeOrderId = ack.exchangeOrderId.ifBlank { null },
                executionMode = MODE_LIVE,
                syncStatus = SYNC_SYNCED
            )
            val fillEvent = SimulatedTradeEvent(
                tradeId = 0L,
                type = SimTradeEventType.ENTRY_FILLED,
                price = fillPrice,
                detail = "Ordem LIMIT executada na Binance (qty ${formatQty(ack.executedQty)})",
                timestampMillis = nowMillis
            )
            val protected = placeProtectiveOcosOrEmergencyExit(openedTrade, armedEvents + fillEvent, filters, nowMillis, isNewTrade = true)
            if (protected) {
                _notifications.tryEmit(
                    SimBotNotificationEvent.TradeOpened(
                        symbol = openedTrade.coinSymbol,
                        direction = openedTrade.direction,
                        entryPrice = fillPrice
                    )
                )
            }
            return
        }

        val liveArmed = armedTrade.copy(
            clientOrderId = clientId,
            exchangeOrderId = ack.exchangeOrderId.ifBlank { null },
            executionMode = MODE_LIVE,
            syncStatus = SYNC_EXCHANGE_OPEN
        )
        repository.commitLiveTrade(liveArmed, armedEvents, isNewTrade = true)
    }

    private suspend fun executeMarketEntryAndProtect(
        armedTrade: SimulatedTrade,
        armedEvents: List<SimulatedTradeEvent>,
        filters: ExchangeSymbolFilters,
        nowMillis: Long,
        isNewTrade: Boolean
    ) {
        val clientId = executionPort.generateClientOrderId(armedTrade.coinSymbol, "MKT", nowMillis)
        val ack = executionPort.submitOrder(
            ExchangeOrderRequest(
                clientOrderId = clientId,
                coinId = armedTrade.coinId,
                symbol = armedTrade.coinSymbol,
                side = ExchangeOrderSide.BUY,
                orderType = ExchangeOrderType.MARKET,
                quantity = armedTrade.initialQuantity,
                price = armedTrade.lastObservedPrice,
                reduceOnly = false,
                postOnly = false,
                timestampMillis = nowMillis
            )
        )
        if (ack.status == ExchangeOrderStatus.SUBMITTED && ack.executedQty <= 0.0) {
            // Unconfirmed network timeout: keep ARMED with clientOrderId so reconciliation resolves it
            // without risking a duplicate BUY order on the next tick.
            repository.commitLiveTrade(
                trade = armedTrade.copy(
                    status = SimTradeStatus.ARMED,
                    clientOrderId = clientId,
                    executionMode = MODE_LIVE,
                    syncStatus = SYNC_EXCHANGE_OPEN
                ),
                events = armedEvents,
                isNewTrade = isNewTrade
            )
            return
        }
        if (ack.status == ExchangeOrderStatus.REJECTED || ack.executedQty <= 0.0) {
            val detail = "Entrada MARKET rejeitada pela Binance: ${ack.rejectReason ?: ack.status.name}"
            repository.commitLiveTrade(
                trade = armedTrade.copy(
                    status = SimTradeStatus.CANCELLED,
                    closeReason = SimTradeCloseReason.SIGNAL_INVALIDATED,
                    closePrice = armedTrade.lastObservedPrice,
                    closedAtMillis = nowMillis,
                    reservedMarginUsd = 0.0,
                    clientOrderId = clientId,
                    syncStatus = SYNC_REJECTED
                ),
                events = armedEvents + SimulatedTradeEvent(
                    tradeId = armedTrade.id,
                    type = SimTradeEventType.CANCELLED,
                    price = armedTrade.lastObservedPrice,
                    detail = detail,
                    timestampMillis = nowMillis
                ),
                isNewTrade = isNewTrade
            )
            repository.saveCoinCooldown(liveCooldownKey(armedTrade.coinId), nowMillis + REJECT_COOLDOWN_MS, "BINANCE_REJECT")
            return
        }

        val fillPrice = ack.avgFillPrice.takeIf { it > 0.0 } ?: armedTrade.lastObservedPrice
        val openedTrade = armedTrade.copy(
            status = SimTradeStatus.OPEN,
            avgEntryPrice = fillPrice,
            initialQuantity = ack.executedQty,
            remainingQuantity = ack.executedQty,
            totalFeesUsd = ack.feeUsd,
            commissionAmount = ack.feeUsd,
            enteredAtMillis = nowMillis,
            clientOrderId = clientId,
            exchangeOrderId = ack.exchangeOrderId.ifBlank { null },
            executionMode = MODE_LIVE,
            syncStatus = SYNC_SYNCED
        )
        val fillEvent = SimulatedTradeEvent(
            tradeId = armedTrade.id,
            type = SimTradeEventType.ENTRY_FILLED,
            price = fillPrice,
            detail = "Entrada MARKET executada na Binance (qty ${formatQty(ack.executedQty)})",
            timestampMillis = nowMillis
        )
        val protected = placeProtectiveOcosOrEmergencyExit(openedTrade, armedEvents + fillEvent, filters, nowMillis, isNewTrade = isNewTrade)
        if (protected) {
            _notifications.tryEmit(
                SimBotNotificationEvent.TradeOpened(
                    symbol = openedTrade.coinSymbol,
                    direction = openedTrade.direction,
                    entryPrice = fillPrice
                )
            )
        }
    }

    private suspend fun placeProtectiveOcosOrEmergencyExit(
        openTrade: SimulatedTrade,
        priorEvents: List<SimulatedTradeEvent>,
        filters: ExchangeSymbolFilters,
        nowMillis: Long,
        isNewTrade: Boolean
    ): Boolean {
        val (tp1Qty, tp2Qty) = if (!openTrade.tp1Hit) {
            filters.sanitizeTp1Split(
                totalQty = openTrade.remainingQuantity,
                desiredTp1Fraction = openTrade.tp1Fraction,
                tp1Price = openTrade.target1Price,
                tp2Price = openTrade.target2Price
            )
        } else {
            0.0 to openTrade.remainingQuantity
        }
        val acks = executionPort.syncProtectiveOrders(
            symbol = openTrade.coinSymbol,
            remainingQty = openTrade.remainingQuantity,
            stopLossPrice = openTrade.currentStopLossPrice,
            tp1Price = if (!openTrade.tp1Hit && tp1Qty > 0.0) openTrade.target1Price else null,
            tp1Qty = tp1Qty,
            tp2Price = openTrade.target2Price,
            tp2Qty = tp2Qty,
            timestampMillis = nowMillis
        )
        val accepted = acks.filter { it.status != ExchangeOrderStatus.REJECTED && it.exchangeOrderId.isNotBlank() }
        val allAccepted = acks.isNotEmpty() && accepted.size == acks.size
        if (!allAccepted) {
            // Cancel any partial OCO leg that was accepted so we never leave half the position unprotected
            accepted.forEach { partial ->
                partial.exchangeOrderId.toLongOrNull()?.let { listId ->
                    executionPort.cancelOrderList(openTrade.coinSymbol, listId)
                }
            }
            val reasons = acks.mapNotNull { it.rejectReason }.joinToString("; ").ifBlank { "OCO_FAILED" }
            val panicAck = executionPort.emergencyMarketSell(openTrade.coinSymbol, openTrade.remainingQuantity, nowMillis)
            if (panicAck.status == ExchangeOrderStatus.REJECTED || panicAck.executedQty <= 0.0) {
                val panicReason = panicAck.rejectReason?.takeIf { it.isNotBlank() } ?: panicAck.status.name
                repository.commitLiveTrade(
                    trade = openTrade.copy(
                        tp1OrderListId = null,
                        tp2OrderListId = null,
                        executionMode = MODE_LIVE,
                        syncStatus = SYNC_OCO_FAILED
                    ),
                    events = priorEvents + SimulatedTradeEvent(
                        tradeId = openTrade.id,
                        type = SimTradeEventType.STOP_LOSS_HIT,
                        price = openTrade.lastObservedPrice,
                        detail = "ALERTA URGENTE: OCO falhou ($reasons) e venda de emergência foi rejeitada/não preenchida ($panicReason). Posição permanece ABERTA sem proteção.",
                        timestampMillis = nowMillis
                    ),
                    isNewTrade = isNewTrade
                )
                coordinator.toggleLiveBotActive(active = false, reason = "OCO_FAILED")
                return false
            }
            val exitPrice = panicAck.avgFillPrice.takeIf { it > 0.0 } ?: openTrade.lastObservedPrice
            val totalFees = openTrade.totalFeesUsd + panicAck.feeUsd
            val pnl = openTrade.realizedPnlUsd + ((exitPrice - openTrade.avgEntryPrice) * openTrade.remainingQuantity) - panicAck.feeUsd
            repository.commitLiveTrade(
                trade = openTrade.copy(
                    status = SimTradeStatus.CLOSED,
                    closePrice = exitPrice,
                    closeReason = SimTradeCloseReason.EMERGENCY_CLOSE,
                    closedAtMillis = nowMillis,
                    totalFeesUsd = totalFees,
                    realizedPnlUsd = pnl,
                    remainingQuantity = 0.0,
                    reservedMarginUsd = 0.0,
                    tp1OrderListId = null,
                    tp2OrderListId = null,
                    syncStatus = SYNC_OCO_FAILED
                ),
                events = priorEvents + SimulatedTradeEvent(
                    tradeId = openTrade.id,
                    type = SimTradeEventType.STOP_LOSS_HIT,
                    price = exitPrice,
                    detail = "Saída de emergência: OCO protetivo falhou ($reasons)",
                    timestampMillis = nowMillis
                ),
                isNewTrade = isNewTrade
            )
            coordinator.toggleLiveBotActive(active = false, reason = "OCO_FAILED")
            _notifications.tryEmit(
                SimBotNotificationEvent.TradeClosed(
                    symbol = openTrade.coinSymbol,
                    reason = SimTradeCloseReason.EMERGENCY_CLOSE,
                    pnlUsd = pnl
                )
            )
            return false
        }

        val tp1ListId = accepted.firstOrNull { it.clientOrderId.contains("_OC1_") }?.exchangeOrderId?.toLongOrNull()
        val tp2ListId = accepted.firstOrNull { it.clientOrderId.contains("_OC2_") }?.exchangeOrderId?.toLongOrNull()
        val committedId = repository.commitLiveTrade(
            trade = openTrade.copy(
                tp1OrderListId = tp1ListId,
                tp2OrderListId = tp2ListId,
                executionMode = MODE_LIVE,
                syncStatus = SYNC_SYNCED
            ),
            events = priorEvents,
            isNewTrade = isNewTrade
        )
        if (committedId > 0L) {
            lastOcoPlacedAtByTradeId[committedId] = nowMillis
        }
        return true
    }

    private suspend fun reconcileArmedLiveTrade(trade: SimulatedTrade, nowMillis: Long) {
        if (trade.syncStatus == SYNC_LOCAL_STOP_WATCH || trade.clientOrderId == null) return
        val statusAck = executionPort.queryOrderStatus(trade.coinSymbol, trade.clientOrderId) ?: return
        val rule = executionPort.getOrRefreshFilters(trade.coinSymbol) ?: return
        when (statusAck.status) {
            ExchangeOrderStatus.FILLED -> {
                val fillPrice = statusAck.avgFillPrice.takeIf { it > 0.0 } ?: trade.entryTriggerPrice
                val opened = trade.copy(
                    status = SimTradeStatus.OPEN,
                    avgEntryPrice = fillPrice,
                    initialQuantity = statusAck.executedQty.takeIf { it > 0.0 } ?: trade.initialQuantity,
                    remainingQuantity = statusAck.executedQty.takeIf { it > 0.0 } ?: trade.remainingQuantity,
                    totalFeesUsd = statusAck.feeUsd,
                    commissionAmount = statusAck.feeUsd,
                    enteredAtMillis = nowMillis,
                    executionMode = MODE_LIVE,
                    syncStatus = SYNC_SYNCED
                )
                val fillEvent = SimulatedTradeEvent(
                    tradeId = trade.id,
                    type = SimTradeEventType.ENTRY_FILLED,
                    price = fillPrice,
                    detail = "Ordem LIMIT confirmada como executada na reconciliação",
                    timestampMillis = nowMillis
                )
                val protected = placeProtectiveOcosOrEmergencyExit(opened, listOf(fillEvent), rule.filters, nowMillis, isNewTrade = false)
                if (protected) {
                    _notifications.tryEmit(
                        SimBotNotificationEvent.TradeOpened(
                            symbol = opened.coinSymbol,
                            direction = opened.direction,
                            entryPrice = fillPrice
                        )
                    )
                }
            }
            ExchangeOrderStatus.CANCELLED, ExchangeOrderStatus.EXPIRED, ExchangeOrderStatus.REJECTED -> {
                val reason = if (statusAck.status == ExchangeOrderStatus.EXPIRED) {
                    SimTradeCloseReason.EXPIRED
                } else {
                    SimTradeCloseReason.SIGNAL_INVALIDATED
                }
                val newStatus = if (reason == SimTradeCloseReason.EXPIRED) SimTradeStatus.EXPIRED else SimTradeStatus.CANCELLED
                repository.commitLiveTrade(
                    trade = trade.copy(
                        status = newStatus,
                        closeReason = reason,
                        closePrice = lastObservedPriceByCoin[trade.coinId] ?: trade.lastObservedPrice,
                        closedAtMillis = nowMillis,
                        reservedMarginUsd = 0.0,
                        syncStatus = SYNC_SYNCED
                    ),
                    events = listOf(
                        SimulatedTradeEvent(
                            tradeId = trade.id,
                            type = if (newStatus == SimTradeStatus.EXPIRED) SimTradeEventType.EXPIRED else SimTradeEventType.CANCELLED,
                            price = lastObservedPriceByCoin[trade.coinId] ?: trade.lastObservedPrice,
                            detail = "Ordem encerrada externamente na Binance (${statusAck.status.name})",
                            timestampMillis = nowMillis
                        )
                    ),
                    isNewTrade = false
                )
            }
            else -> Unit
        }
    }

    private suspend fun reconcileOpenLiveTrade(
        trade: SimulatedTrade,
        snapshot: BinanceLiveAccountSnapshot,
        openOrderListIds: Set<Long>,
        nowMillis: Long
    ) {
        val tp1Id = trade.tp1OrderListId
        val tp2Id = trade.tp2OrderListId
        if (tp1Id == null && tp2Id == null) return

        // Never evaluate OCO disappearance against a snapshot fetched before this trade's OCOs were created
        val ocoPlacedAt = lastOcoPlacedAtByTradeId[trade.id] ?: 0L
        if (ocoPlacedAt > 0L && snapshot.syncedAtMillis < ocoPlacedAt) return

        val tp1Open = tp1Id != null && tp1Id in openOrderListIds
        val tp2Open = tp2Id != null && tp2Id in openOrderListIds
        if (tp1Open || (tp1Id == null && tp2Open)) return

        val price = lastObservedPriceByCoin[trade.coinId] ?: trade.lastObservedPrice
        if (tp1Id != null && !tp1Open && tp2Open && !trade.tp1Hit) {
            val tp1Status = executionPort.queryOrderListStatus(trade.coinSymbol, tp1Id)
            if (tp1Status.state != BinanceOcoListState.ALL_DONE) return
            val tp1Fill = tp1Status.filledOrderAck
            if (tp1Fill == null) {
                repository.commitLiveTrade(
                    trade = trade.copy(
                        tp1OrderListId = null,
                        executionMode = MODE_LIVE,
                        syncStatus = SYNC_OCO_FAILED
                    ),
                    events = listOf(
                        SimulatedTradeEvent(
                            tradeId = trade.id,
                            type = SimTradeEventType.STOP_LOSS_HIT,
                            price = price,
                            detail = "ALERTA: OCO TP1 encerrado na Binance sem execução — verifique a proteção manualmente.",
                            timestampMillis = nowMillis
                        )
                    ),
                    isNewTrade = false
                )
                return
            }
            val tp1Qty = tp1Fill.executedQty.coerceAtMost(trade.remainingQuantity)
            val tp1ExitPrice = tp1Fill.avgFillPrice.takeIf { it > 0.0 } ?: trade.target1Price
            val tp1Fee = tp1Fill.feeUsd
            val tp1Pnl = ((tp1ExitPrice - trade.avgEntryPrice) * tp1Qty) - tp1Fee
            val updated = trade.copy(
                status = SimTradeStatus.PARTIAL_TP1,
                tp1Hit = true,
                tp1FillPrice = tp1ExitPrice,
                tp1FilledAtMillis = nowMillis,
                tp1OrderListId = null,
                remainingQuantity = (trade.remainingQuantity - tp1Qty).coerceAtLeast(0.0),
                totalFeesUsd = trade.totalFeesUsd + tp1Fee,
                realizedPnlUsd = trade.realizedPnlUsd + tp1Pnl,
                executionMode = MODE_LIVE
            )
            repository.commitLiveTrade(
                trade = updated,
                events = listOf(
                    SimulatedTradeEvent(
                        tradeId = trade.id,
                        type = SimTradeEventType.TP1_HIT_BE_MOVED,
                        price = tp1ExitPrice,
                        detail = "OCO TP1 executado na Binance",
                        timestampMillis = nowMillis
                    )
                ),
                isNewTrade = false
            )
            _notifications.tryEmit(
                SimBotNotificationEvent.TradeTp1Hit(
                    symbol = updated.coinSymbol,
                    price = tp1ExitPrice,
                    pnlUsd = tp1Pnl
                )
            )
            return
        }

        // Verify every tracked OCO list directly via REST before closing, preventing false SL_FULL
        // closures from stale openOrderLists snapshots or exchange eventual-consistency lag.
        val ocoIds = listOfNotNull(tp1Id, tp2Id)
        val ocoStatuses = ocoIds.map { id -> executionPort.queryOrderListStatus(trade.coinSymbol, id) }
        if (ocoStatuses.any { it.state != BinanceOcoListState.ALL_DONE }) return

        val filledAcks = ocoStatuses.mapNotNull { it.filledOrderAck }
        if (filledAcks.isEmpty()) {
            // All OCO lists were cancelled/expired without executing — never record a fake SL_FULL loss
            // or trigger LIVE_SL_FULL cooldown while the Spot asset may still be held.
            repository.commitLiveTrade(
                trade = trade.copy(
                    tp1OrderListId = null,
                    tp2OrderListId = null,
                    executionMode = MODE_LIVE,
                    syncStatus = SYNC_OCO_FAILED
                ),
                events = listOf(
                    SimulatedTradeEvent(
                        tradeId = trade.id,
                        type = SimTradeEventType.STOP_LOSS_HIT,
                        price = price,
                        detail = "ALERTA: OCO encerrado na Binance sem execução — posição mantida ABERTA para verificação manual.",
                        timestampMillis = nowMillis
                    )
                ),
                isNewTrade = false
            )
            lastOcoPlacedAtByTradeId.remove(trade.id)
            return
        }

        val totalFilledQty = filledAcks.sumOf { it.executedQty }.takeIf { it > 0.0 } ?: trade.remainingQuantity
        val weightedExitPrice = filledAcks
            .sumOf { (it.avgFillPrice.takeIf { px -> px > 0.0 } ?: price) * it.executedQty }
            .takeIf { totalFilledQty > 0.0 && it > 0.0 }
            ?.div(totalFilledQty)
            ?: price
        val actualFeeUsd = filledAcks.sumOf { it.feeUsd }

        val isSingleCollapsedTp1Oco = tp1Id != null && tp2Id == null && !trade.tp1Hit
        val reason = when {
            isSingleCollapsedTp1Oco && weightedExitPrice >= trade.target1Price * 0.995 -> SimTradeCloseReason.TP1_TRAILING
            weightedExitPrice >= trade.target2Price * 0.995 -> SimTradeCloseReason.TP2
            trade.tp1Hit -> if (weightedExitPrice >= trade.avgEntryPrice) SimTradeCloseReason.TP1_TRAILING else SimTradeCloseReason.TP1_SL
            trade.currentStopLossPrice > trade.avgEntryPrice -> SimTradeCloseReason.PRE_TP1_PROFIT_LOCK
            else -> SimTradeCloseReason.SL_FULL
        }
        val hitCollapsedTp1Win = isSingleCollapsedTp1Oco && reason == SimTradeCloseReason.TP1_TRAILING
        val realizedPnl = trade.realizedPnlUsd + ((weightedExitPrice - trade.avgEntryPrice) * trade.remainingQuantity) - actualFeeUsd
        val closeEventType = when {
            hitCollapsedTp1Win -> SimTradeEventType.TP1_HIT_BE_MOVED
            reason == SimTradeCloseReason.TP2 -> SimTradeEventType.TP2_HIT
            else -> SimTradeEventType.STOP_LOSS_HIT
        }
        val closeDetail = if (hitCollapsedTp1Win) {
            "Posição encerrada com lucro via OCO único (TP1) na Binance (${reason.name})"
        } else {
            "Posição encerrada via OCO na Binance (${reason.name})"
        }
        repository.commitLiveTrade(
            trade = trade.copy(
                status = SimTradeStatus.CLOSED,
                closeReason = reason,
                closePrice = weightedExitPrice,
                closedAtMillis = nowMillis,
                tp1Hit = if (hitCollapsedTp1Win) true else trade.tp1Hit,
                tp1FillPrice = if (hitCollapsedTp1Win) weightedExitPrice else trade.tp1FillPrice,
                tp1FilledAtMillis = if (hitCollapsedTp1Win) nowMillis else trade.tp1FilledAtMillis,
                remainingQuantity = 0.0,
                reservedMarginUsd = 0.0,
                totalFeesUsd = trade.totalFeesUsd + actualFeeUsd,
                realizedPnlUsd = realizedPnl,
                tp1OrderListId = null,
                tp2OrderListId = null,
                executionMode = MODE_LIVE,
                syncStatus = SYNC_SYNCED
            ),
            events = listOf(
                SimulatedTradeEvent(
                    tradeId = trade.id,
                    type = closeEventType,
                    price = weightedExitPrice,
                    detail = closeDetail,
                    timestampMillis = nowMillis
                )
            ),
            isNewTrade = false
        )
        _notifications.tryEmit(
            SimBotNotificationEvent.TradeClosed(
                symbol = trade.coinSymbol,
                reason = reason,
                pnlUsd = realizedPnl
            )
        )
        lastExcursionPersistAt.remove(trade.id)
        lastOcoPlacedAtByTradeId.remove(trade.id)
        if (reason == SimTradeCloseReason.SL_FULL) {
            val slCooldown = SimBotProfileMatrix.specFor(trade.profile).stopLossCooldownMillis
            repository.saveCoinCooldown(liveCooldownKey(trade.coinId), nowMillis + slCooldown, "LIVE_SL_FULL")
        }
    }

    private suspend fun cancelArmedOnExchangeIfNeeded(
        originalTrade: SimulatedTrade,
        updatedTrade: SimulatedTrade,
        events: List<SimulatedTradeEvent>,
        filters: ExchangeSymbolFilters,
        nowMillis: Long
    ): Boolean {
        val clientId = originalTrade.clientOrderId
        if (originalTrade.syncStatus == SYNC_EXCHANGE_OPEN && clientId != null) {
            val cancelled = executionPort.cancelOrder(originalTrade.coinSymbol, clientId)
            if (!cancelled) {
                val ack = executionPort.queryOrderStatus(originalTrade.coinSymbol, clientId)
                if (ack?.status == ExchangeOrderStatus.FILLED && ack.executedQty > 0.0) {
                    val fillPrice = ack.avgFillPrice.takeIf { it > 0.0 } ?: originalTrade.entryTriggerPrice
                    val opened = originalTrade.copy(
                        status = SimTradeStatus.OPEN,
                        avgEntryPrice = fillPrice,
                        initialQuantity = ack.executedQty,
                        remainingQuantity = ack.executedQty,
                        totalFeesUsd = ack.feeUsd,
                        enteredAtMillis = nowMillis,
                        executionMode = MODE_LIVE,
                        syncStatus = SYNC_SYNCED
                    )
                    val protected = placeProtectiveOcosOrEmergencyExit(opened, emptyList(), filters, nowMillis, isNewTrade = false)
                    if (protected) {
                        _notifications.tryEmit(
                            SimBotNotificationEvent.TradeOpened(
                                symbol = opened.coinSymbol,
                                direction = opened.direction,
                                entryPrice = fillPrice
                            )
                        )
                    }
                    return false
                }
            }
        }
        repository.commitLiveTrade(
            trade = updatedTrade.copy(executionMode = MODE_LIVE, syncStatus = SYNC_SYNCED),
            events = events,
            isNewTrade = false
        )
        return true
    }

    private suspend fun cancelProtectiveOcos(trade: SimulatedTrade): Boolean {
        val ids = listOfNotNull(trade.tp1OrderListId, trade.tp2OrderListId)
        if (ids.isEmpty()) return true
        var allCancelled = true
        for (listId in ids) {
            if (!executionPort.cancelOrderList(trade.coinSymbol, listId)) {
                allCancelled = false
            }
        }
        return allCancelled
    }

    private suspend fun checkDailyLossLimitAndPause(
        profile: SimBotRiskProfile,
        maxCapitalUsd: Double,
        activeLiveTrades: List<SimulatedTrade>,
        nowMillis: Long
    ): Boolean {
        val maxDailyLossPct = SimBotProfileMatrix.specFor(profile).maxDailyLossPct
        if (maxDailyLossPct <= 0.0 || maxCapitalUsd <= 0.0) return false
        val closed24h = repository.getClosedLiveTradesSince(nowMillis - ROLLING_24H_MS)
        val realized24h = closed24h.sumOf { it.realizedPnlUsd }
        val unrealized = activeLiveTrades.sumOf { t ->
            t.unrealizedPnlUsd(lastObservedPriceByCoin[t.coinId] ?: t.lastObservedPrice)
        }
        val net24h = realized24h + unrealized
        if (net24h < 0.0) {
            val lossPct = (abs(net24h) / maxCapitalUsd) * 100.0
            if (lossPct >= maxDailyLossPct) {
                coordinator.toggleLiveBotActive(active = false, reason = "DAILY_LOSS_LIMIT")
                _notifications.tryEmit(
                    SimBotNotificationEvent.DailyLossLimitReached(
                        dailyLossPct = lossPct,
                        limitPct = maxDailyLossPct
                    )
                )
                return true
            }
        }
        return false
    }

    private fun buildSyntheticAccount(
        profile: SimBotRiskProfile,
        maxCapitalUsd: Double,
        freeQuoteUsd: Double,
        activeLiveTrades: List<SimulatedTrade>,
        nowMillis: Long
    ): SimBotAccount {
        val reserved = activeLiveTrades.sumOf { it.reservedMarginUsd.coerceAtLeast(0.0) }
        val remainingCap = (maxCapitalUsd - reserved).coerceAtLeast(0.0)
        val effectiveCash = minOf(remainingCap, freeQuoteUsd.coerceAtLeast(0.0))
        return SimBotAccount(
            id = 1L,
            initialEquityUsd = maxCapitalUsd,
            cashAvailableUsd = effectiveCash,
            reservedMarginUsd = reserved,
            realizedPnlUsd = 0.0,
            profile = profile,
            status = SimBotAccountStatus.ACTIVE,
            updatedAtMillis = nowMillis
        )
    }

    private fun recordSkip(coinId: String, reason: String) {
        val current = _lastSkipReasonByCoin.value
        if (current[coinId] != reason) {
            _lastSkipReasonByCoin.value = current + (coinId to reason)
        }
    }

    private fun clearSkip(coinId: String) {
        val current = _lastSkipReasonByCoin.value
        if (current.containsKey(coinId)) {
            _lastSkipReasonByCoin.value = current - coinId
        }
    }

    private fun liveCooldownKey(coinId: String): String = "live:$coinId"

    private fun formatQty(value: Double): String = String.format(Locale.US, "%.6f", value).trimEnd('0').trimEnd('.')

    companion object {
        const val MODE_LIVE = "LIVE"
        private const val SYNC_SYNCED = "SYNCED"
        private const val SYNC_EXCHANGE_OPEN = "EXCHANGE_OPEN"
        private const val SYNC_LOCAL_STOP_WATCH = "LOCAL_STOP_WATCH"
        private const val SYNC_REJECTED = "REJECTED"
        private const val SYNC_OCO_FAILED = "OCO_FAILED"
        private const val ROLLING_24H_MS = 24L * 60L * 60L * 1000L
        private const val REJECT_COOLDOWN_MS = 60_000L
        private const val EXCURSION_PERSIST_INTERVAL_MS = 5_000L
    }
}
