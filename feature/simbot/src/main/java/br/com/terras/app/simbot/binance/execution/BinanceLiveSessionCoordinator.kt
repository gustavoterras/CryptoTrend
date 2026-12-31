package br.com.terras.app.simbot.binance.execution

import br.com.terras.app.common.settings.AppSettingsRepository
import br.com.terras.app.common.settings.NoOpAppSettingsRepository
import br.com.terras.app.market.model.MarketCoinTarget
import br.com.terras.app.simbot.binance.network.BinanceApiError
import br.com.terras.app.simbot.binance.network.BinanceApiRestrictionsResponse
import br.com.terras.app.simbot.binance.network.BinanceOcoResponse
import br.com.terras.app.simbot.binance.network.BinanceOrderResponse
import br.com.terras.app.simbot.binance.network.BinanceRateLimiter
import br.com.terras.app.simbot.binance.network.BinanceSpotApiClient
import br.com.terras.app.simbot.binance.network.BinanceUserDataStreamClient
import br.com.terras.app.simbot.binance.vault.BinanceCredentials
import br.com.terras.app.simbot.binance.vault.BinanceHealthStatus
import br.com.terras.app.simbot.binance.vault.BinanceKeyVerificationResult
import br.com.terras.app.simbot.binance.vault.BinanceQuoteAsset
import br.com.terras.app.simbot.binance.vault.BinanceSignatureType
import br.com.terras.app.simbot.binance.vault.BinanceVaultState
import br.com.terras.app.simbot.binance.vault.BinanceVaultStore
import br.com.terras.app.simbot.binance.vault.toBinanceQuoteAsset
import br.com.terras.app.simbot.domain.SimBotRiskProfile
import br.com.terras.app.simbot.domain.SimulatedTrade
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

data class BinanceAssetBalanceUi(
    val asset: String,
    val free: Double,
    val locked: Double
) {
    val total: Double get() = (free + locked).coerceAtLeast(0.0)
}

data class BinanceLiveAccountSnapshot(
    val quoteAsset: String = BinanceQuoteAsset.USDT.symbol,
    val freeUsdt: Double = 0.0,
    val lockedUsdt: Double = 0.0,
    val freeUsdc: Double = 0.0,
    val lockedUsdc: Double = 0.0,
    val balances: List<BinanceAssetBalanceUi> = emptyList(),
    val openOrders: List<BinanceOrderResponse> = emptyList(),
    val openOrderLists: List<BinanceOcoResponse> = emptyList(),
    val openOrdersLoaded: Boolean = true,
    val openOrderListsLoaded: Boolean = true,
    val syncedAtMillis: Long = 0L
) {
    val activeFreeQuote: Double
        get() = when (BinanceQuoteAsset.fromStorage(quoteAsset)) {
            BinanceQuoteAsset.USDT -> freeUsdt
            BinanceQuoteAsset.USDC -> freeUsdc
        }

    val activeLockedQuote: Double
        get() = when (BinanceQuoteAsset.fromStorage(quoteAsset)) {
            BinanceQuoteAsset.USDT -> lockedUsdt
            BinanceQuoteAsset.USDC -> lockedUsdc
        }

    val totalQuoteBalance: Double get() = (activeFreeQuote + activeLockedQuote).coerceAtLeast(0.0)
    val totalUsdtBalance: Double get() = (freeUsdt + lockedUsdt).coerceAtLeast(0.0)
}

/**
 * Pure filter guaranteeing the Binance Assets tab mirrors SimBot: show only selected tracked
 * coins and coins that already have executed/active bot trades (excluding USDT/USDC cash and
 * unrelated exchange balances).
 */
object BinanceAssetFilter {
    private fun stripSupportedQuoteSuffix(pair: String): String {
        val upper = pair.trim().uppercase()
        val matchedSuffix = BinanceQuoteAsset.supportedSymbols.firstOrNull { suffix ->
            upper.endsWith(suffix) && upper.length > suffix.length
        }
        return if (matchedSuffix != null) upper.removeSuffix(matchedSuffix) else upper
    }

    fun filterRelevantSymbols(
        trackedCoins: List<MarketCoinTarget>,
        liveTrades: List<SimulatedTrade>
    ): Set<String> {
        val tracked = trackedCoins
            .map { it.symbol.trim().uppercase() }
            .filter { it.isNotEmpty() && it !in BinanceQuoteAsset.supportedSymbols }
        val traded = liveTrades
            .map { it.coinSymbol.trim().uppercase() }
            .filter { it.isNotEmpty() && it !in BinanceQuoteAsset.supportedSymbols }
        return (tracked + traded).toSet()
    }

    fun filterBalances(
        balances: List<BinanceAssetBalanceUi>,
        trackedCoins: List<MarketCoinTarget>,
        liveTrades: List<SimulatedTrade>
    ): List<BinanceAssetBalanceUi> {
        val allowed = filterRelevantSymbols(trackedCoins, liveTrades)
        if (allowed.isEmpty()) return emptyList()
        return balances.filter { it.asset.trim().uppercase() in allowed }
    }

    fun filterOrdersBySymbols(
        orders: List<BinanceOrderResponse>,
        allowedSymbols: Set<String>
    ): List<BinanceOrderResponse> {
        if (allowedSymbols.isEmpty()) return emptyList()
        return orders.filter { order ->
            stripSupportedQuoteSuffix(order.symbol) in allowedSymbols
        }
    }

    fun filterOcoListsBySymbols(
        lists: List<BinanceOcoResponse>,
        allowedSymbols: Set<String>
    ): List<BinanceOcoResponse> {
        if (allowedSymbols.isEmpty()) return emptyList()
        return lists.filter { oco ->
            val pair = oco.orders.firstOrNull()?.symbol.orEmpty()
            stripSupportedQuoteSuffix(pair) in allowedSymbols
        }
    }
}

/**
 * Pure security permission gate enforcing Spot-trading-only keys (zero withdrawals, zero internal
 * transfer, zero margin borrowing).
 */
object BinancePermissionGate {
    fun evaluate(
        restrictions: BinanceApiRestrictionsResponse,
        clockOffsetMs: Long,
        freeUsdtBalance: Double,
        freeUsdcBalance: Double = 0.0
    ): BinanceKeyVerificationResult {
        val rejection = when {
            restrictions.enableWithdrawals -> "WITHDRAWALS_ENABLED"
            restrictions.enableInternalTransfer || restrictions.permitsUniversalTransfer -> "INTERNAL_TRANSFER_ENABLED"
            restrictions.enableMargin -> "MARGIN_ENABLED"
            !restrictions.enableSpotAndMarginTrading -> "SPOT_TRADING_DISABLED"
            else -> null
        }
        return BinanceKeyVerificationResult(
            clockSynced = true,
            serverTimeOffsetMs = clockOffsetMs,
            spotTradingEnabled = restrictions.enableSpotAndMarginTrading,
            withdrawalsDisabled = !restrictions.enableWithdrawals,
            internalTransferDisabled = !restrictions.enableInternalTransfer && !restrictions.permitsUniversalTransfer,
            marginDisabled = !restrictions.enableMargin,
            freeUsdtBalance = freeUsdtBalance,
            freeUsdcBalance = freeUsdcBalance,
            rejectionReason = rejection
        )
    }
}

@Singleton
class BinanceLiveSessionCoordinator @Inject constructor(
    private val apiClient: BinanceSpotApiClient,
    private val userDataStreamClient: BinanceUserDataStreamClient,
    private val vaultStore: BinanceVaultStore,
    private val executionGateway: BinanceSpotExecutionGateway,
    private val rateLimiter: BinanceRateLimiter,
    private val settingsRepository: AppSettingsRepository = NoOpAppSettingsRepository()
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val reconcileMutex = Mutex()
    private var streamJob: Job? = null

    val vaultState: StateFlow<BinanceVaultState> = vaultStore.state

    private val _healthStatus = MutableStateFlow<BinanceHealthStatus>(BinanceHealthStatus.Disconnected)
    val healthStatus: StateFlow<BinanceHealthStatus> = _healthStatus.asStateFlow()

    private val _accountSnapshot = MutableStateFlow<BinanceLiveAccountSnapshot?>(null)
    val accountSnapshot: StateFlow<BinanceLiveAccountSnapshot?> = _accountSnapshot.asStateFlow()

    internal fun setAccountSnapshotForTest(snapshot: BinanceLiveAccountSnapshot?) {
        _accountSnapshot.value = snapshot
    }

    init {
        scope.launch {
            userDataStreamClient.streamHealth.collect { status ->
                if (vaultState.value.isConfigured) {
                    _healthStatus.value = status
                }
            }
        }
        scope.launch {
            settingsRepository.tradingQuoteFlow
                .distinctUntilChanged()
                .collect { appQuote ->
                    val targetQuote = appQuote.toBinanceQuoteAsset()
                    if (vaultState.value.resolvedQuoteAsset != targetQuote) {
                        vaultStore.updateLiveConfig(quoteAsset = targetQuote)
                        _accountSnapshot.value = _accountSnapshot.value?.copy(quoteAsset = targetQuote.symbol)
                        if (vaultState.value.isConfigured) {
                            reconcileNow()
                        }
                    }
                }
        }
    }

    suspend fun verifyCredentials(
        apiKey: String,
        secretRaw: String
    ): BinanceKeyVerificationResult {
        val trimmedKey = apiKey.trim()
        val secretBytes = secretRaw.trim().toByteArray(Charsets.UTF_8)
        if (trimmedKey.isBlank() || secretBytes.isEmpty()) {
            secretBytes.fill(0)
            return BinanceKeyVerificationResult(rejectionReason = "EMPTY_CREDENTIALS")
        }
        val credentials = BinanceCredentials(
            apiKey = trimmedKey,
            secretBytes = secretBytes,
            signatureType = BinanceSignatureType.ED25519
        )
        return try {
            val offsetMs = apiClient.syncServerTime()
            val restrictions = apiClient.getApiRestrictions(credentials)
            val account = apiClient.getAccount(credentials)
            val freeUsdt = account.balances
                .firstOrNull { it.asset.equals(BinanceQuoteAsset.USDT.symbol, ignoreCase = true) }
                ?.free?.toDoubleOrNull() ?: 0.0
            val freeUsdc = account.balances
                .firstOrNull { it.asset.equals(BinanceQuoteAsset.USDC.symbol, ignoreCase = true) }
                ?.free?.toDoubleOrNull() ?: 0.0
            BinancePermissionGate.evaluate(
                restrictions = restrictions,
                clockOffsetMs = offsetMs,
                freeUsdtBalance = freeUsdt,
                freeUsdcBalance = freeUsdc
            )
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (err: BinanceApiError.InvalidKeyOrPermissions) {
            BinanceKeyVerificationResult(clockSynced = true, rejectionReason = "INVALID_KEY_OR_SIGNATURE")
        } catch (err: BinanceApiError.RateLimited) {
            _healthStatus.value = BinanceHealthStatus.RateLimited(err.retryAfterSeconds)
            BinanceKeyVerificationResult(rejectionReason = "RATE_LIMITED_${err.retryAfterSeconds}S")
        } catch (err: BinanceApiError) {
            BinanceKeyVerificationResult(rejectionReason = err.message ?: "API_ERROR")
        } catch (err: Throwable) {
            BinanceKeyVerificationResult(rejectionReason = err.message ?: "NETWORK_ERROR")
        } finally {
            credentials.wipe()
        }
    }

    suspend fun saveVerifiedVault(
        apiKey: String,
        secretRaw: String,
        maxAllocatedCapitalUsd: Double,
        profile: SimBotRiskProfile,
        trackedCoins: List<MarketCoinTarget> = emptyList(),
        quoteAsset: BinanceQuoteAsset = BinanceQuoteAsset.USDT
    ): Result<BinanceKeyVerificationResult> {
        val verification = verifyCredentials(apiKey, secretRaw)
        if (!verification.isApprovedForLiveSpot) {
            return Result.failure(IllegalStateException(verification.rejectionReason ?: "PERMISSION_DENIED"))
        }
        val secretBytes = secretRaw.trim().toByteArray(Charsets.UTF_8)
        val credentials = BinanceCredentials(
            apiKey = apiKey.trim(),
            secretBytes = secretBytes,
            signatureType = BinanceSignatureType.ED25519
        )
        return try {
            val now = System.currentTimeMillis()
            vaultStore.saveCredentials(
                credentials = credentials,
                verifiedAtMillis = now,
                maxAllocatedCapitalUsd = maxAllocatedCapitalUsd,
                profile = profile,
                riskAckAcceptedAtMillis = now,
                trackedCoins = trackedCoins,
                quoteAsset = quoteAsset
            )
            settingsRepository.setTradingQuote(quoteAsset.toAppTradingQuote())
            reconcileNow()
            ensureStreamRunning()
            Result.success(verification)
        } finally {
            credentials.wipe()
        }
    }

    fun ensureStreamRunning() {
        if (!vaultState.value.isConfigured) return
        if (streamJob?.isActive == true) return
        streamJob = scope.launch {
            userDataStreamClient.runStreamLoop(
                credentialsProvider = { vaultStore.loadCredentials() },
                onStreamReconnected = { reconcileNow() }
            )
        }
    }

    suspend fun reconcileNow(): Boolean = reconcileMutex.withLock {
        val credentials = vaultStore.loadCredentials() ?: run {
            _healthStatus.value = BinanceHealthStatus.Disconnected
            return@withLock false
        }
        if (rateLimiter.shouldThrottleNonCritical()) {
            credentials.wipe()
            val retrySec = rateLimiter.remainingBackoffSeconds().coerceAtLeast(10)
            _healthStatus.value = BinanceHealthStatus.RateLimited(retrySec)
            return@withLock false
        }
        val requestStartedAt = System.currentTimeMillis()
        try {
            apiClient.syncServerTime()
            val account = apiClient.getAccount(credentials)
            val openOrdersResult = try {
                Result.success(apiClient.getOpenOrders(credentials))
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (err: Throwable) {
                Result.failure(err)
            }
            val openListsResult = try {
                Result.success(apiClient.getOpenOrderLists(credentials))
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (err: Throwable) {
                Result.failure(err)
            }
            val previous = _accountSnapshot.value
            val openOrdersLoaded = openOrdersResult.isSuccess
            val openListsLoaded = openListsResult.isSuccess
            val openOrders = openOrdersResult.getOrElse { previous?.openOrders.orEmpty() }
            val openLists = openListsResult.getOrElse { previous?.openOrderLists.orEmpty() }
            val usdt = account.balances.firstOrNull { it.asset.equals(BinanceQuoteAsset.USDT.symbol, ignoreCase = true) }
            val usdc = account.balances.firstOrNull { it.asset.equals(BinanceQuoteAsset.USDC.symbol, ignoreCase = true) }
            val balances = account.balances.mapNotNull { dto ->
                val free = dto.free.toDoubleOrNull() ?: 0.0
                val locked = dto.locked.toDoubleOrNull() ?: 0.0
                if (free > 0.0 || locked > 0.0) {
                    BinanceAssetBalanceUi(asset = dto.asset.uppercase(), free = free, locked = locked)
                } else null
            }
            val syncedCompletedAt = System.currentTimeMillis()
            _accountSnapshot.value = BinanceLiveAccountSnapshot(
                quoteAsset = vaultState.value.resolvedQuoteAsset.symbol,
                freeUsdt = usdt?.free?.toDoubleOrNull() ?: 0.0,
                lockedUsdt = usdt?.locked?.toDoubleOrNull() ?: 0.0,
                freeUsdc = usdc?.free?.toDoubleOrNull() ?: 0.0,
                lockedUsdc = usdc?.locked?.toDoubleOrNull() ?: 0.0,
                balances = balances,
                openOrders = openOrders,
                openOrderLists = openLists,
                openOrdersLoaded = openOrdersLoaded,
                openOrderListsLoaded = openListsLoaded,
                syncedAtMillis = requestStartedAt
            )
            if (openOrdersLoaded && openListsLoaded) {
                vaultStore.updateLiveConfig(lastReconciledAtMillis = syncedCompletedAt)
                _healthStatus.value = BinanceHealthStatus.Online(
                    syncedAtMillis = syncedCompletedAt,
                    usedWeight1m = rateLimiter.currentUsedWeight1m()
                )
                true
            } else {
                val errMsg = openOrdersResult.exceptionOrNull()?.message
                    ?: openListsResult.exceptionOrNull()?.message
                    ?: "OPEN_ORDERS_SYNC_FAILED"
                _healthStatus.value = BinanceHealthStatus.Desynced(errMsg)
                false
            }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (err: BinanceApiError.InvalidKeyOrPermissions) {
            vaultStore.updateLiveConfig(isLiveBotActive = false, lastPauseReason = "KEY_INVALID")
            _healthStatus.value = BinanceHealthStatus.KeyInvalid(err.message ?: "HTTP -2015")
            false
        } catch (err: BinanceApiError.RateLimited) {
            _healthStatus.value = BinanceHealthStatus.RateLimited(err.retryAfterSeconds)
            false
        } catch (err: Throwable) {
            _healthStatus.value = BinanceHealthStatus.Desynced(err.message ?: "SYNC_FAILED")
            false
        } finally {
            credentials.wipe()
        }
    }

    suspend fun toggleLiveBotActive(active: Boolean, reason: String? = null) {
        vaultStore.updateLiveConfig(
            isLiveBotActive = active,
            lastPauseReason = if (active) null else (reason ?: "USER_PAUSED")
        )
        if (active) {
            ensureStreamRunning()
            reconcileNow()
        }
    }

    suspend fun updateMaxCapital(maxCapitalUsd: Double) {
        vaultStore.updateLiveConfig(maxAllocatedCapitalUsd = maxCapitalUsd.coerceAtLeast(0.0))
    }

    suspend fun updateProfile(profile: SimBotRiskProfile) {
        vaultStore.updateLiveConfig(profile = profile)
    }

    suspend fun updateTrackedCoins(coins: List<MarketCoinTarget>) {
        vaultStore.updateLiveConfig(trackedCoins = coins)
    }

    suspend fun updateQuoteAsset(quoteAsset: BinanceQuoteAsset) {
        vaultStore.updateLiveConfig(quoteAsset = quoteAsset)
        settingsRepository.setTradingQuote(quoteAsset.toAppTradingQuote())
        _accountSnapshot.value = _accountSnapshot.value?.copy(quoteAsset = quoteAsset.symbol)
        reconcileNow()
    }

    suspend fun cancelOpenOrder(symbol: String, clientOrderId: String): Boolean {
        val ok = executionGateway.cancelOrder(symbol, clientOrderId)
        if (ok) reconcileNow()
        return ok
    }

    suspend fun cancelOcoList(symbol: String, orderListId: Long): Boolean {
        val ok = executionGateway.cancelOrderList(symbol, orderListId)
        if (ok) reconcileNow()
        return ok
    }

    /**
     * Emergency close: pauses new live entries, cancels bot-managed open protective OCO lists and
     * orders (`CTL_`-prefixed or linked to active live trades), and submits MARKET SELL strictly
     * for quantities belonging to active bot positions (never touching unrelated Spot holdings).
     */
    suspend fun emergencyCloseAll(activeLiveTrades: List<SimulatedTrade> = emptyList()): Boolean {
        vaultStore.updateLiveConfig(isLiveBotActive = false, lastPauseReason = "EMERGENCY_CLOSE")
        if (!reconcileNow() && _accountSnapshot.value == null) return false
        val snapshot = _accountSnapshot.value ?: return false

        val trackedListIds = activeLiveTrades
            .flatMap { listOfNotNull(it.tp1OrderListId, it.tp2OrderListId) }
            .toSet()
        val trackedClientIds = activeLiveTrades
            .mapNotNull { it.clientOrderId?.takeIf { cid -> cid.isNotBlank() } }
            .toSet()

        snapshot.openOrderLists
            .filter { oco ->
                oco.orderListId in trackedListIds ||
                    oco.listClientOrderId.startsWith("CTL_") ||
                    oco.orders.any { it.clientOrderId.startsWith("CTL_") }
            }
            .forEach { oco ->
                val sym = oco.orders.firstOrNull()?.symbol ?: return@forEach
                executionGateway.cancelOrderList(sym, oco.orderListId)
            }
        snapshot.openOrders
            .filter { order ->
                order.clientOrderId in trackedClientIds || order.clientOrderId.startsWith("CTL_")
            }
            .forEach { order ->
                executionGateway.cancelOrder(order.symbol, order.clientOrderId)
            }

        reconcileNow()
        val refreshed = _accountSnapshot.value ?: return false
        val openQtyByAsset = activeLiveTrades
            .filter { it.status.isPositionOpen && it.remainingQuantity > 0.0 }
            .groupBy { it.coinSymbol.trim().uppercase() }
            .mapValues { (_, trades) -> trades.sumOf { it.remainingQuantity } }

        var sellIdx = 0L
        refreshed.balances
            .filter { bal ->
                val sym = bal.asset.trim().uppercase()
                sym !in BinanceQuoteAsset.supportedSymbols &&
                    bal.free > 0.0 &&
                    (openQtyByAsset[sym] ?: 0.0) > 0.0
            }
            .forEach { bal ->
                val sym = bal.asset.trim().uppercase()
                val qtyToSell = minOf(bal.free, openQtyByAsset[sym] ?: 0.0)
                if (qtyToSell > 0.0) {
                    executionGateway.emergencyMarketSell(
                        symbol = sym,
                        quantity = qtyToSell,
                        timestampMillis = System.currentTimeMillis() + (sellIdx++)
                    )
                }
            }
        reconcileNow()
        return true
    }

    suspend fun revokeAndClearVault() {
        streamJob?.cancel()
        streamJob = null
        userDataStreamClient.markDisconnected()
        _accountSnapshot.value = null
        _healthStatus.value = BinanceHealthStatus.Disconnected
        rateLimiter.reset()
        vaultStore.revokeAndClear()
    }
}
