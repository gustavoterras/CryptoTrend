package br.com.terras.app.simbot.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import br.com.terras.app.coingecko.fx.NoOpUsdFxRateService
import br.com.terras.app.coingecko.fx.UsdFxRateService
import br.com.terras.app.common.settings.AppCurrency
import br.com.terras.app.common.settings.AppSettingsRepository
import br.com.terras.app.common.settings.AppTradingQuote
import br.com.terras.app.common.settings.NoOpAppSettingsRepository
import br.com.terras.app.market.model.MarketCoinTarget
import br.com.terras.app.market.network.MarketCoinCatalogService
import br.com.terras.app.simbot.binance.execution.BinanceLiveAccountSnapshot
import br.com.terras.app.simbot.binance.execution.BinanceLiveExecutionManager
import br.com.terras.app.simbot.binance.execution.BinanceLiveReportExporter
import br.com.terras.app.simbot.binance.execution.BinanceLiveSessionCoordinator
import br.com.terras.app.simbot.binance.vault.BinanceHealthStatus
import br.com.terras.app.simbot.binance.vault.BinanceKeyVerificationResult
import br.com.terras.app.simbot.binance.vault.BinanceQuoteAsset
import br.com.terras.app.simbot.binance.vault.BinanceVaultState
import br.com.terras.app.simbot.data.SimBotRepository
import br.com.terras.app.simbot.domain.SimBotRiskProfile
import br.com.terras.app.simbot.domain.SimCalibrationReport
import br.com.terras.app.simbot.domain.SimCalibrationReportBuilder
import br.com.terras.app.simbot.domain.SimReportFilter
import br.com.terras.app.simbot.domain.SimulatedTrade
import br.com.terras.app.simbot.domain.SimulatedTradeEvent
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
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
    private val executionManager: BinanceLiveExecutionManager,
    private val repository: SimBotRepository,
    private val coinCatalogService: MarketCoinCatalogService,
    private val settingsRepository: AppSettingsRepository = NoOpAppSettingsRepository(),
    private val fxRateService: UsdFxRateService = NoOpUsdFxRateService
) : ViewModel() {

    val vaultState: StateFlow<BinanceVaultState> = coordinator.vaultState
    val healthStatus: StateFlow<BinanceHealthStatus> = coordinator.healthStatus
    val accountSnapshot: StateFlow<BinanceLiveAccountSnapshot?> = coordinator.accountSnapshot
    val livePricesByCoin: StateFlow<Map<String, Double>> = executionManager.latestPricesFlow

    fun latestPriceFor(coinId: String): Double? = executionManager.latestPriceFor(coinId)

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

    val terminalEventByTradeId: StateFlow<Map<Long, SimulatedTradeEvent>> =
        repository.observeTerminalNonFilledEvents()
            .map { events ->
                events.distinctBy { it.tradeId }.associateBy { it.tradeId }
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = emptyMap()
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

    val tradingQuote: StateFlow<AppTradingQuote> = settingsRepository.tradingQuoteFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = AppTradingQuote.USDT
        )

    private val _verificationState = MutableStateFlow<BinanceVerificationUiState>(BinanceVerificationUiState.Idle)
    val verificationState: StateFlow<BinanceVerificationUiState> = _verificationState.asStateFlow()

    private val _coinPickerState = MutableStateFlow(SimBotCoinPickerState())
    val coinPickerState: StateFlow<SimBotCoinPickerState> = _coinPickerState.asStateFlow()
    private var coinSearchJob: Job? = null

    private val _reportFilter = MutableStateFlow(SimReportFilter())
    val reportFilter: StateFlow<SimReportFilter> = _reportFilter.asStateFlow()

    val report: StateFlow<SimCalibrationReport> = combine(
        liveTrades,
        vaultState,
        _reportFilter
    ) { trades, vault, filter ->
        SimCalibrationReportBuilder.build(
            allTrades = trades,
            initialEquityUsd = vault.maxAllocatedCapitalUsd.takeIf { it > 0.0 } ?: 1.0,
            filter = filter
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = SimCalibrationReportBuilder.build(
                allTrades = emptyList(),
                initialEquityUsd = 1.0
            )
        )

    fun updateReportFilter(transform: (SimReportFilter) -> SimReportFilter) {
        _reportFilter.value = transform(_reportFilter.value)
    }

    fun exportCsv(): String = BinanceLiveReportExporter.exportCsv(
        trades = report.value.filteredTrades,
        terminalEventByTradeId = terminalEventByTradeId.value
    )

    fun exportJson(): String = BinanceLiveReportExporter.exportJson(
        report = report.value,
        vaultState = vaultState.value,
        healthStatus = healthStatus.value,
        snapshot = accountSnapshot.value,
        allLiveTrades = liveTrades.value,
        terminalEventByTradeId = terminalEventByTradeId.value
    )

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
        secretRaw: String
    ) {
        viewModelScope.launch {
            _verificationState.value = BinanceVerificationUiState.Checking
            val result = coordinator.verifyCredentials(apiKey, secretRaw)
            _verificationState.value = BinanceVerificationUiState.Completed(result)
        }
    }

    fun resetVerificationState() {
        _verificationState.value = BinanceVerificationUiState.Idle
    }

    fun loadPopularCoins() {
        val current = _coinPickerState.value
        if (current.query.isBlank() && current.coins.isNotEmpty() && !current.isLoading) return
        coinSearchJob?.cancel()
        coinSearchJob = viewModelScope.launch {
            _coinPickerState.update { it.copy(isLoading = true) }
            val coins = coinCatalogService.getPopularCoins(limit = 25)
            _coinPickerState.update { state ->
                if (state.query.isBlank()) {
                    state.copy(coins = coins, isLoading = false)
                } else {
                    state.copy(isLoading = false)
                }
            }
        }
    }

    fun updateCoinSearchQuery(query: String) {
        _coinPickerState.update { it.copy(query = query) }
        coinSearchJob?.cancel()
        coinSearchJob = viewModelScope.launch {
            val trimmed = query.trim()
            if (trimmed.isEmpty()) {
                _coinPickerState.update { it.copy(isLoading = true) }
                val popular = coinCatalogService.getPopularCoins(limit = 25)
                _coinPickerState.update { it.copy(coins = popular, isLoading = false) }
            } else {
                _coinPickerState.update { it.copy(isLoading = true) }
                delay(250L)
                val results = coinCatalogService.searchCoins(query = trimmed, limit = 20)
                _coinPickerState.update { state ->
                    if (state.query.trim() == trimmed) {
                        state.copy(coins = results, isLoading = false)
                    } else {
                        state
                    }
                }
            }
        }
    }

    fun resetCoinSearch() {
        if (_coinPickerState.value.query.isNotEmpty()) {
            updateCoinSearchQuery("")
        } else if (_coinPickerState.value.coins.isEmpty()) {
            loadPopularCoins()
        }
    }

    fun saveVaultAndActivate(
        apiKey: String,
        secretRaw: String,
        maxCapitalInDisplayCurrency: Double,
        profile: SimBotRiskProfile,
        trackedCoins: List<MarketCoinTarget> = emptyList(),
        quoteAsset: BinanceQuoteAsset = BinanceQuoteAsset.USDT,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch {
            _isBusyAction.value = true
            val capUsd = displayCurrency.value.convertToUsd(maxCapitalInDisplayCurrency)
            val result = coordinator.saveVerifiedVault(
                apiKey = apiKey,
                secretRaw = secretRaw,
                maxAllocatedCapitalUsd = capUsd,
                profile = profile,
                trackedCoins = trackedCoins,
                quoteAsset = quoteAsset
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

    fun updateProfile(profile: SimBotRiskProfile) {
        viewModelScope.launch {
            coordinator.updateProfile(profile)
        }
    }

    fun updateTrackedCoins(coins: List<MarketCoinTarget>) {
        viewModelScope.launch {
            coordinator.updateTrackedCoins(coins)
        }
    }

    fun updateQuoteAsset(quoteAsset: BinanceQuoteAsset) {
        viewModelScope.launch {
            _isBusyAction.value = true
            coordinator.updateQuoteAsset(quoteAsset)
            _isBusyAction.value = false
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

    fun cancelLocalArmedTrade(tradeId: Long) {
        viewModelScope.launch {
            _isBusyAction.value = true
            executionManager.cancelLocalArmedTrade(tradeId)
            _isBusyAction.value = false
        }
    }

    fun emergencyCloseAll(onDone: () -> Unit = {}) {
        viewModelScope.launch {
            _isBusyAction.value = true
            executionManager.emergencyCloseAllActiveTrades()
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
