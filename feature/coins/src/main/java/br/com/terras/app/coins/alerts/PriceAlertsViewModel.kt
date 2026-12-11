package br.com.terras.app.coins.alerts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import br.com.terras.app.coingecko.price.CoinGeckoSimplePriceService
import br.com.terras.app.coingecko.price.NoOpCoinGeckoSimplePriceService
import br.com.terras.app.database.alerts.ConfluenceAlertFrequency
import br.com.terras.app.database.alerts.ConfluenceAlertLocalRepository
import br.com.terras.app.database.alerts.ConfluenceAlertRecord
import br.com.terras.app.database.alerts.CreatePriceAlertRequest
import br.com.terras.app.database.alerts.NoOpConfluenceAlertLocalRepository
import br.com.terras.app.database.alerts.PriceAlertDirection
import br.com.terras.app.database.alerts.PriceAlertLocalRepository
import br.com.terras.app.database.alerts.PriceAlertRecord
import br.com.terras.app.database.alerts.UpdateConfluenceAlertRequest
import br.com.terras.app.database.alerts.UpdatePriceAlertRequest
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Locale
import javax.inject.Inject

@HiltViewModel
class PriceAlertsViewModel @Inject constructor(
    private val alertRepository: PriceAlertLocalRepository,
    private val simplePriceService: CoinGeckoSimplePriceService = NoOpCoinGeckoSimplePriceService,
    private val confluenceAlertRepository: ConfluenceAlertLocalRepository = NoOpConfluenceAlertLocalRepository
) : ViewModel() {

    val alerts: StateFlow<List<PriceAlertRecord>> = alertRepository.observeAllAlerts()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val confluenceAlerts: StateFlow<List<ConfluenceAlertRecord>> = confluenceAlertRepository.observeAllAlerts()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val activeAlertsCount: StateFlow<Int> = combine(
        alertRepository.observeActiveAlertsCount(),
        confluenceAlertRepository.observeActiveAlertsCount()
    ) { priceCount, confluenceCount ->
        priceCount + confluenceCount
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = 0
    )

    private val _livePrices = MutableStateFlow<Map<String, Double>>(emptyMap())
    val livePrices: StateFlow<Map<String, Double>> = _livePrices.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    init {
        viewModelScope.launch {
            alerts
                .map { records ->
                    records.map { record ->
                        record.coinId.trim().lowercase(Locale.US) to record.vsCurrency.trim().lowercase(Locale.US).ifEmpty { "usd" }
                    }.distinct()
                }
                .distinctUntilChanged()
                .collect { pairs ->
                    if (pairs.isNotEmpty()) {
                        fetchSpotPricesForPairs(pairs)
                    }
                }
        }
    }

    fun refreshLivePrices() {
        viewModelScope.launch {
            _isRefreshing.value = true
            try {
                val pairs = alerts.value.map { record ->
                    record.coinId.trim().lowercase(Locale.US) to record.vsCurrency.trim().lowercase(Locale.US).ifEmpty { "usd" }
                }.distinct()
                fetchSpotPricesForPairs(pairs)
            } finally {
                _isRefreshing.value = false
            }
        }
    }

    fun toggleAlert(alertId: Long, enabled: Boolean) {
        viewModelScope.launch {
            alertRepository.setEnabled(alertId = alertId, enabled = enabled)
        }
    }

    fun deleteAlert(alertId: Long) {
        viewModelScope.launch {
            alertRepository.deleteAlert(alertId = alertId)
        }
    }

    fun toggleConfluenceAlert(alertId: Long, enabled: Boolean) {
        viewModelScope.launch {
            confluenceAlertRepository.setEnabled(alertId = alertId, enabled = enabled)
        }
    }

    fun deleteConfluenceAlert(alertId: Long) {
        viewModelScope.launch {
            confluenceAlertRepository.deleteAlert(alertId = alertId)
        }
    }

    fun updateConfluenceAlert(
        alertId: Long,
        submission: ConfluenceAlertFormSubmission
    ) {
        viewModelScope.launch {
            confluenceAlertRepository.updateAlert(
                UpdateConfluenceAlertRequest(
                    alertId = alertId,
                    tradeType = submission.tradeType,
                    horizon = submission.horizon,
                    condition = submission.condition,
                    targetScore = submission.targetScore,
                    repeatEnabled = submission.repeatEnabled,
                    repeatIntervalMinutes = submission.repeatIntervalMinutes
                )
            )
        }
    }

    fun clearTriggeredHistory() {
        viewModelScope.launch {
            alertRepository.clearTriggeredHistory()
            confluenceAlertRepository.clearTriggeredHistory()
        }
    }

    fun updateAlert(
        alert: PriceAlertRecord,
        newDirection: PriceAlertDirection,
        newTargetPrice: Double,
        newFrequency: ConfluenceAlertFrequency = alert.frequency
    ) {
        if (!newTargetPrice.isFinite() || newTargetPrice <= 0.0) return
        viewModelScope.launch {
            alertRepository.updateAlert(
                UpdatePriceAlertRequest(
                    alertId = alert.id,
                    direction = newDirection,
                    targetPrice = newTargetPrice,
                    repeatEnabled = newFrequency.repeatEnabled,
                    repeatIntervalMinutes = newFrequency.intervalMinutes
                )
            )
        }
    }

    fun setAllAlertsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            val targetAlerts = alerts.value.filter { it.isEnabled != enabled }
            targetAlerts.forEach { record ->
                alertRepository.setEnabled(alertId = record.id, enabled = enabled)
            }
            val targetConfluenceAlerts = confluenceAlerts.value.filter { it.isEnabled != enabled }
            targetConfluenceAlerts.forEach { record ->
                confluenceAlertRepository.setEnabled(alertId = record.id, enabled = enabled)
            }
        }
    }

    private suspend fun fetchSpotPricesForPairs(pairs: List<Pair<String, String>>) {
        if (pairs.isEmpty()) return
        val updated = _livePrices.value.toMutableMap()
        val byCurrency = pairs.groupBy({ it.second }, { it.first })
        byCurrency.forEach { (currency, coinIds) ->
            runCatching {
                simplePriceService.getSimplePrices(
                    ids = coinIds.distinct(),
                    vsCurrency = currency
                )
            }.onSuccess { result ->
                result.forEach { (coinId, spot) ->
                    if (spot.price.isFinite() && spot.price > 0.0) {
                        updated[priceLookupKey(coinId, currency)] = spot.price
                    }
                }
            }
        }
        _livePrices.value = updated
    }

    companion object {
        fun priceLookupKey(coinId: String, vsCurrency: String): String =
            "${coinId.trim().lowercase(Locale.US)}|${vsCurrency.trim().lowercase(Locale.US).ifEmpty { "usd" }}"
    }
}
