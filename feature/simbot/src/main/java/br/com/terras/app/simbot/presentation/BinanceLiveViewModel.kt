package br.com.terras.app.simbot.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import br.com.terras.app.coingecko.fx.NoOpUsdFxRateService
import br.com.terras.app.coingecko.fx.UsdFxRateService
import br.com.terras.app.common.settings.AppCurrency
import br.com.terras.app.common.settings.AppSettingsRepository
import br.com.terras.app.common.settings.NoOpAppSettingsRepository
import br.com.terras.app.simbot.binance.execution.BinanceLiveAccountSnapshot
import br.com.terras.app.simbot.binance.execution.BinanceLiveSessionCoordinator
import br.com.terras.app.simbot.binance.vault.BinanceHealthStatus
import br.com.terras.app.simbot.binance.vault.BinanceKeyVerificationResult
import br.com.terras.app.simbot.binance.vault.BinanceSignatureType
import br.com.terras.app.simbot.binance.vault.BinanceVaultState
import br.com.terras.app.simbot.data.SimBotRepository
import br.com.terras.app.simbot.domain.SimBotRiskProfile
import br.com.terras.app.simbot.domain.SimulatedTrade
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface BinanceVerificationUiState {
    data object Idle : BinanceVerificationUiState
    data object Checking : BinanceVerificationUiState
    data class Completed(val result: BinanceKeyVerificationResult) : BinanceVerificationUiState
}

@HiltViewModel
class BinanceLiveViewModel @Inject constructor(
    private val coordinator: BinanceLiveSessionCoordinator,
    private val repository: SimBotRepository,
    private val settingsRepository: AppSettingsRepository = NoOpAppSettingsRepository(),
    private val fxRateService: UsdFxRateService = NoOpUsdFxRateService
) : ViewModel() {

    val vaultState: StateFlow<BinanceVaultState> = coordinator.vaultState
    val healthStatus: StateFlow<BinanceHealthStatus> = coordinator.healthStatus
    val accountSnapshot: StateFlow<BinanceLiveAccountSnapshot?> = coordinator.accountSnapshot

    val isBinanceConnected: StateFlow<Boolean> = vaultState
        .map { it.isConfigured }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = false
        )

    val liveTrades: StateFlow<List<SimulatedTrade>> = repository.observeLiveTrades()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    private val _usdToBrlRate = MutableStateFlow<Double?>(null)
    val displayCurrency: StateFlow<SimDisplayCurrency> = combine(
        settingsRepository.currencyFlow,
        _usdToBrlRate
    ) { currency, brlRate ->
        SimDisplayCurrency(
            vsCurrency = currency.vsCurrency,
            usdToBrlRate = if (currency == AppCurrency.BRL) brlRate else 1.0
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SimDisplayCurrency.USD
    )

    private val _verificationState = MutableStateFlow<BinanceVerificationUiState>(BinanceVerificationUiState.Idle)
    val verificationState: StateFlow<BinanceVerificationUiState> = _verificationState.asStateFlow()

    private val _isBusyAction = MutableStateFlow(false)
    val isBusyAction: StateFlow<Boolean> = _isBusyAction.asStateFlow()

    init {
        viewModelScope.launch {
            settingsRepository.currencyFlow.collect { currency ->
                if (currency == AppCurrency.BRL) {
                    if (_usdToBrlRate.value == null) {
                        runCatching { fxRateService.getCachedUsdToQuoteRate("brl") }
                            .getOrNull()
                            ?.takeIf { it.isFinite() && it > 0.0 }
                            ?.let { _usdToBrlRate.value = it }
                    }
                    runCatching { fxRateService.resolveUsdToQuoteRate("brl") }
                        .getOrNull()
                        ?.takeIf { it.isFinite() && it > 0.0 }
                        ?.let { _usdToBrlRate.value = it }
                }
            }
        }
        viewModelScope.launch {
            vaultState.collect { state ->
                if (state.isConfigured) {
                    coordinator.ensureStreamRunning()
                    if (accountSnapshot.value == null) {
                        coordinator.reconcileNow()
                    }
                }
            }
        }
    }

    fun verifyKey(
        apiKey: String,
        secretRaw: String,
        signatureType: BinanceSignatureType
    ) {
        viewModelScope.launch {
            _verificationState.value = BinanceVerificationUiState.Checking
            val result = coordinator.verifyCredentials(apiKey, secretRaw, signatureType)
            _verificationState.value = BinanceVerificationUiState.Completed(result)
        }
    }

    fun resetVerificationState() {
        _verificationState.value = BinanceVerificationUiState.Idle
    }

    fun saveVaultAndActivate(
        apiKey: String,
        secretRaw: String,
        signatureType: BinanceSignatureType,
        maxCapitalInDisplayCurrency: Double,
        profile: SimBotRiskProfile,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch {
            _isBusyAction.value = true
            val capUsd = displayCurrency.value.convertToUsd(maxCapitalInDisplayCurrency)
            val result = coordinator.saveVerifiedVault(
                apiKey = apiKey,
                secretRaw = secretRaw,
                signatureType = signatureType,
                maxAllocatedCapitalUsd = capUsd,
                profile = profile
            )
            _isBusyAction.value = false
            result.onSuccess {
                _verificationState.value = BinanceVerificationUiState.Idle
                onSuccess()
            }.onFailure { err ->
                onError(err.message ?: "SAVE_FAILED")
            }
        }
    }

    fun reconcileNow() {
        viewModelScope.launch {
            _isBusyAction.value = true
            coordinator.reconcileNow()
            _isBusyAction.value = false
        }
    }

    fun toggleLiveEntries() {
        viewModelScope.launch {
            coordinator.toggleLiveBotActive(!vaultState.value.isLiveBotActive)
        }
    }

    fun updateMaxCapital(amountInDisplayCurrency: Double) {
        viewModelScope.launch {
            val usd = displayCurrency.value.convertToUsd(amountInDisplayCurrency)
            coordinator.updateMaxCapital(usd)
        }
    }

    fun cancelOrder(symbol: String, clientOrderId: String) {
        viewModelScope.launch {
            _isBusyAction.value = true
            coordinator.cancelOpenOrder(symbol, clientOrderId)
            _isBusyAction.value = false
        }
    }

    fun cancelOcoList(symbol: String, orderListId: Long) {
        viewModelScope.launch {
            _isBusyAction.value = true
            coordinator.cancelOcoList(symbol, orderListId)
            _isBusyAction.value = false
        }
    }

    fun emergencyCloseAll(onDone: () -> Unit = {}) {
        viewModelScope.launch {
            _isBusyAction.value = true
            coordinator.emergencyCloseAll()
            _isBusyAction.value = false
            onDone()
        }
    }

    fun revokeVault(onRevoked: () -> Unit = {}) {
        viewModelScope.launch {
            _isBusyAction.value = true
            coordinator.revokeAndClearVault()
            _verificationState.value = BinanceVerificationUiState.Idle
            _isBusyAction.value = false
            onRevoked()
        }
    }
}
