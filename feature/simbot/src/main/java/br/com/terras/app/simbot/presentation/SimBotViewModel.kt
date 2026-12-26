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
import br.com.terras.app.simbot.domain.SIM_BOT_DEFAULT_INITIAL_EQUITY_USD
import br.com.terras.app.simbot.domain.SimBotAccount
import br.com.terras.app.simbot.domain.SimBotNotificationEvent
import br.com.terras.app.simbot.domain.SimBotPauseReason
import br.com.terras.app.simbot.domain.SimBotRiskProfile
import br.com.terras.app.simbot.domain.SimCalibrationReport
import br.com.terras.app.simbot.domain.SimCalibrationReportBuilder
import br.com.terras.app.simbot.domain.SimReportFilter
import br.com.terras.app.simbot.domain.SimulatedLedgerEntry
import br.com.terras.app.simbot.domain.SimulatedTrade
import br.com.terras.app.simbot.domain.SimulatedTradeEvent
import br.com.terras.app.simbot.session.SimBotSessionManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SimBotCoinPickerState(
    val query: String = "",
    val coins: List<MarketCoinTarget> = emptyList(),
    val isLoading: Boolean = false
)

@HiltViewModel
class SimBotViewModel @Inject constructor(
    private val sessionManager: SimBotSessionManager,
    private val coinCatalogService: MarketCoinCatalogService,
    private val settingsRepository: AppSettingsRepository = NoOpAppSettingsRepository(),
    private val fxRateService: UsdFxRateService = NoOpUsdFxRateService
) : ViewModel() {

    val account: StateFlow<SimBotAccount?> = sessionManager.account
    val isBotActive: StateFlow<Boolean> = sessionManager.isBotActive
    val selectedTrackedCoins: StateFlow<List<MarketCoinTarget>> = sessionManager.selectedTrackedCoins
    val primaryTrackedCoin: StateFlow<MarketCoinTarget?> = sessionManager.primaryTrackedCoin
    val trackedCoins: StateFlow<List<MarketCoinTarget>> = sessionManager.trackedCoins
    val activeTrades: StateFlow<List<SimulatedTrade>> = sessionManager.activeTrades
    val allTrades: StateFlow<List<SimulatedTrade>> = sessionManager.allTrades
    val ledgerEntries: StateFlow<List<SimulatedLedgerEntry>> = sessionManager.ledgerEntries
    val terminalEventByTradeId: StateFlow<Map<Long, SimulatedTradeEvent>> = sessionManager.terminalEventByTradeId
    val notifications: SharedFlow<SimBotNotificationEvent> = sessionManager.notifications

    private val _coinPickerState = MutableStateFlow(SimBotCoinPickerState())
    val coinPickerState: StateFlow<SimBotCoinPickerState> = _coinPickerState.asStateFlow()
    private var coinSearchJob: Job? = null

    private val _reportFilter = MutableStateFlow(SimReportFilter())
    val reportFilter: StateFlow<SimReportFilter> = _reportFilter.asStateFlow()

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

    init {
        viewModelScope.launch {
            settingsRepository.currencyFlow.collect { currency ->
                if (currency == AppCurrency.BRL) {
                    resolveBrlFxRate()
                }
            }
        }
    }

    private suspend fun resolveBrlFxRate() {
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

    val unrealizedPnlUsd: StateFlow<Double> = activeTrades
        .combine(account) { trades, _ ->
            trades.sumOf { trade ->
                val price = sessionManager.latestPriceFor(trade.coinId) ?: trade.lastObservedPrice
                trade.unrealizedPnlUsd(price)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0.0)

    val report: StateFlow<SimCalibrationReport> = combine(
        allTrades,
        account,
        _reportFilter
    ) { trades, acc, filter ->
        SimCalibrationReportBuilder.build(
            allTrades = trades,
            initialEquityUsd = acc?.initialEquityUsd ?: SIM_BOT_DEFAULT_INITIAL_EQUITY_USD,
            filter = filter
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = SimCalibrationReportBuilder.build(
                allTrades = emptyList(),
                initialEquityUsd = SIM_BOT_DEFAULT_INITIAL_EQUITY_USD
            )
        )

    fun latestPriceFor(coinId: String): Double? = sessionManager.latestPriceFor(coinId)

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

    fun setTrackedCoins(coins: List<MarketCoinTarget>) {
        sessionManager.setTrackedCoinsForMonitoring(coins)
    }

    fun activateBot(
        initialEquityUsd: Double,
        profile: SimBotRiskProfile,
        trackedCoins: List<MarketCoinTarget> = emptyList()
    ) {
        val validExplicit = trackedCoins.filter { it.coinId.isNotBlank() }
        val resolvedCoins = validExplicit.ifEmpty {
            sessionManager.selectedTrackedCoins.value.ifEmpty {
                sessionManager.trackedCoins.value
            }
        }
        if (resolvedCoins.isEmpty()) return

        viewModelScope.launch {
            sessionManager.activateBot(
                initialEquityUsd = initialEquityUsd,
                profile = profile,
                trackedCoins = resolvedCoins
            )
        }
    }

    fun updateProfile(profile: SimBotRiskProfile) {
        viewModelScope.launch {
            sessionManager.updateProfile(profile)
        }
    }

    fun updateTradingQuote(tradingQuote: AppTradingQuote) {
        viewModelScope.launch {
            settingsRepository.setTradingQuote(tradingQuote)
        }
    }

    fun pauseBot() {
        viewModelScope.launch {
            sessionManager.pauseBot(SimBotPauseReason.USER)
        }
    }

    fun closeTradeManually(tradeId: Long) {
        viewModelScope.launch {
            sessionManager.closeTradeManually(tradeId)
        }
    }

    fun resetAccount(
        newInitialEquityUsd: Double,
        newProfile: SimBotRiskProfile,
        keepReportHistory: Boolean = false
    ) {
        _reportFilter.value = SimReportFilter()
        viewModelScope.launch {
            sessionManager.resetAccount(
                newInitialEquityUsd = newInitialEquityUsd,
                newProfile = newProfile,
                keepReportHistory = keepReportHistory
            )
        }
    }

    fun updateFilter(transform: (SimReportFilter) -> SimReportFilter) {
        _reportFilter.value = transform(_reportFilter.value)
    }

    fun exportCsv(): String = SimCalibrationReportBuilder.exportCsv(
        trades = report.value.filteredTrades,
        terminalEventByTradeId = terminalEventByTradeId.value
    )

    fun exportJson(): String = SimCalibrationReportBuilder.exportJson(
        report = report.value,
        terminalEventByTradeId = terminalEventByTradeId.value
    )
}
