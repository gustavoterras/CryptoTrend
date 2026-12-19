package br.com.terras.app.simbot.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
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
import br.com.terras.app.simbot.session.SimBotSessionManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SimBotViewModel @Inject constructor(
    private val sessionManager: SimBotSessionManager
) : ViewModel() {

    val account: StateFlow<SimBotAccount?> = sessionManager.account
    val isBotActive: StateFlow<Boolean> = sessionManager.isBotActive
    val activeTrades: StateFlow<List<SimulatedTrade>> = sessionManager.activeTrades
    val allTrades: StateFlow<List<SimulatedTrade>> = sessionManager.allTrades
    val ledgerEntries: StateFlow<List<SimulatedLedgerEntry>> = sessionManager.ledgerEntries
    val notifications: SharedFlow<SimBotNotificationEvent> = sessionManager.notifications

    private val _reportFilter = MutableStateFlow(SimReportFilter())
    val reportFilter: StateFlow<SimReportFilter> = _reportFilter.asStateFlow()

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

    fun activateBot(initialEquityUsd: Double, profile: SimBotRiskProfile) {
        viewModelScope.launch {
            sessionManager.activateBot(
                initialEquityUsd = initialEquityUsd,
                profile = profile
            )
        }
    }

    fun updateProfile(profile: SimBotRiskProfile) {
        viewModelScope.launch {
            sessionManager.updateProfile(profile)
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
        keepReportHistory: Boolean
    ) {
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

    fun exportCsv(): String = SimCalibrationReportBuilder.exportCsv(report.value.filteredTrades)

    fun exportJson(): String = SimCalibrationReportBuilder.exportJson(report.value)
}
