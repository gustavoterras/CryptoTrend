package br.com.terras.app.simbot.binance.execution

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
import br.com.terras.app.simbot.binance.vault.BinanceSignatureType
import br.com.terras.app.simbot.binance.vault.BinanceVaultState
import br.com.terras.app.market.model.MarketCoinTarget
import br.com.terras.app.simbot.binance.vault.BinanceVaultStore
import br.com.terras.app.simbot.domain.SimBotRiskProfile
import br.com.terras.app.simbot.domain.SimulatedTrade
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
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
    val freeUsdt: Double = 0.0,
    val lockedUsdt: Double = 0.0,
    val balances: List<BinanceAssetBalanceUi> = emptyList(),
    val openOrders: List<BinanceOrderResponse> = emptyList(),
    val openOrderLists: List<BinanceOcoResponse> = emptyList(),
    val syncedAtMillis: Long = 0L
) {
    val totalUsdtBalance: Double get() = (freeUsdt + lockedUsdt).coerceAtLeast(0.0)
}

/**
 * Pure filter guaranteeing the Binance Assets tab mirrors SimBot: show only selected tracked
 * coins and coins that already have executed/active bot trades (excluding USDT cash and unrelated
 * exchange balances).
 */
object BinanceAssetFilter {
    fun filterRelevantSymbols(
        trackedCoins: List<MarketCoinTarget>,
        liveTrades: List<SimulatedTrade>
    ): Set<String> {
        val tracked = trackedCoins.map { it.symbol.trim().uppercase() }.filter { it.isNotEmpty() && it != "USDT" }
        val traded = liveTrades.map { it.coinSymbol.trim().uppercase() }.filter { it.isNotEmpty() && it != "USDT" }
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
            val base = order.symbol.uppercase().removeSuffix("USDT")
            base in allowedSymbols
        }
    }

    fun filterOcoListsBySymbols(
        lists: List<BinanceOcoResponse>,
        allowedSymbols: Set<String>
    ): List<BinanceOcoResponse> {
        if (allowedSymbols.isEmpty()) return emptyList()
        return lists.filter { oco ->
            val pair = oco.orders.firstOrNull()?.symbol.orEmpty().uppercase()
            pair.removeSuffix("USDT") in allowedSymbols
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
        freeUsdtBalance: Double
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
    private val rateLimiter: BinanceRateLimiter
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var streamJob: Job? = null

    val vaultState: StateFlow<BinanceVaultState> = vaultStore.state

    private val _healthStatus = MutableStateFlow<BinanceHealthStatus>(BinanceHealthStatus.Disconnected)
    val healthStatus: StateFlow<BinanceHealthStatus> = _healthStatus.asStateFlow()

    private val _accountSnapshot = MutableStateFlow<BinanceLiveAccountSnapshot?>(null)
    val accountSnapshot: StateFlow<BinanceLiveAccountSnapshot?> = _accountSnapshot.asStateFlow()

    init {
        scope.launch {
            userDataStreamClient.streamHealth.collect { status ->
                if (vaultState.value.isConfigured) {
                    _healthStatus.value = status
                }
            }
        }
        scope.launch {
            userDataStreamClient.executionReports.collect {
                reconcileNow()
            }
        }
    }

    suspend fun verifyCredentials(
        apiKey: String,
        secretRaw: String,
        signatureType: BinanceSignatureType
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
            signatureType = signatureType
        )
        return try {
            val offsetMs = apiClient.syncServerTime()
            val restrictions = apiClient.getApiRestrictions(credentials)
            val account = apiClient.getAccount(credentials)
            val freeUsdt = account.balances
                .firstOrNull { it.asset.equals("USDT", ignoreCase = true) }
                ?.free?.toDoubleOrNull() ?: 0.0
            BinancePermissionGate.evaluate(
                restrictions = restrictions,
                clockOffsetMs = offsetMs,
                freeUsdtBalance = freeUsdt
            )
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
        signatureType: BinanceSignatureType,
        maxAllocatedCapitalUsd: Double,
        profile: SimBotRiskProfile,
        trackedCoins: List<MarketCoinTarget> = emptyList()
    ): Result<BinanceKeyVerificationResult> {
        val verification = verifyCredentials(apiKey, secretRaw, signatureType)
        if (!verification.isApprovedForLiveSpot) {
            return Result.failure(IllegalStateException(verification.rejectionReason ?: "PERMISSION_DENIED"))
        }
        val secretBytes = secretRaw.trim().toByteArray(Charsets.UTF_8)
        val credentials = BinanceCredentials(
            apiKey = apiKey.trim(),
            secretBytes = secretBytes,
            signatureType = signatureType
        )
        return try {
            val now = System.currentTimeMillis()
            vaultStore.saveCredentials(
                credentials = credentials,
                verifiedAtMillis = now,
                maxAllocatedCapitalUsd = maxAllocatedCapitalUsd,
                profile = profile,
                riskAckAcceptedAtMillis = now,
                trackedCoins = trackedCoins
            )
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

    suspend fun reconcileNow(): Boolean {
        val credentials = vaultStore.loadCredentials() ?: run {
            _healthStatus.value = BinanceHealthStatus.Disconnected
            return false
        }
        if (rateLimiter.shouldThrottleNonCritical()) {
            credentials.wipe()
            val retrySec = rateLimiter.remainingBackoffSeconds().coerceAtLeast(10)
            _healthStatus.value = BinanceHealthStatus.RateLimited(retrySec)
            return false
        }
        return try {
            apiClient.syncServerTime()
            val account = apiClient.getAccount(credentials)
            val openOrders = runCatching { apiClient.getOpenOrders(credentials) }.getOrDefault(emptyList())
            val openLists = runCatching { apiClient.getOpenOrderLists(credentials) }.getOrDefault(emptyList())
            val usdt = account.balances.firstOrNull { it.asset.equals("USDT", ignoreCase = true) }
            val balances = account.balances.mapNotNull { dto ->
                val free = dto.free.toDoubleOrNull() ?: 0.0
                val locked = dto.locked.toDoubleOrNull() ?: 0.0
                if (free > 0.0 || locked > 0.0) {
                    BinanceAssetBalanceUi(asset = dto.asset.uppercase(), free = free, locked = locked)
                } else null
            }
            val now = System.currentTimeMillis()
            _accountSnapshot.value = BinanceLiveAccountSnapshot(
                freeUsdt = usdt?.free?.toDoubleOrNull() ?: 0.0,
                lockedUsdt = usdt?.locked?.toDoubleOrNull() ?: 0.0,
                balances = balances,
                openOrders = openOrders,
                openOrderLists = openLists,
                syncedAtMillis = now
            )
            vaultStore.updateLiveConfig(lastReconciledAtMillis = now)
            _healthStatus.value = BinanceHealthStatus.Online(
                syncedAtMillis = now,
                usedWeight1m = rateLimiter.currentUsedWeight1m()
            )
            true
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
        if (active) ensureStreamRunning()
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
     * Emergency close: pauses new live entries, cancels open protective OCO lists and orders,
     * and submits MARKET SELL for any non-USDT base balances held in the Spot account.
     */
    suspend fun emergencyCloseAll(): Boolean {
        vaultStore.updateLiveConfig(isLiveBotActive = false, lastPauseReason = "EMERGENCY_CLOSE")
        val snapshot = _accountSnapshot.value ?: run {
            reconcileNow()
            _accountSnapshot.value
        } ?: return false
        val now = System.currentTimeMillis()
        snapshot.openOrderLists.forEach { oco ->
            val sym = oco.orders.firstOrNull()?.symbol ?: return@forEach
            executionGateway.cancelOrderList(sym, oco.orderListId)
        }
        snapshot.openOrders.forEach { order ->
            executionGateway.cancelOrder(order.symbol, order.clientOrderId)
        }
        reconcileNow()
        val refreshed = _accountSnapshot.value ?: return false
        refreshed.balances
            .filter { !it.asset.equals("USDT", ignoreCase = true) && it.free > 0.0 }
            .forEach { bal ->
                executionGateway.emergencyMarketSell(
                    symbol = bal.asset,
                    quantity = bal.free,
                    timestampMillis = now
                )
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
