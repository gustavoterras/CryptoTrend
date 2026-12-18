package br.com.terras.app.coins.alerts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import br.com.terras.app.coingecko.fx.NoOpUsdFxRateService
import br.com.terras.app.coingecko.fx.UsdFxRateService
import br.com.terras.app.coingecko.price.CoinGeckoSimplePriceService
import br.com.terras.app.coingecko.price.NoOpCoinGeckoSimplePriceService
import br.com.terras.app.common.analytics.AnalyticsEvent
import br.com.terras.app.common.analytics.AnalyticsTracker
import br.com.terras.app.common.analytics.NoOpAnalyticsTracker
import br.com.terras.app.common.currentVsCurrency
import br.com.terras.app.common.settings.AppSettingsRepository
import br.com.terras.app.common.settings.NoOpAppSettingsRepository
import br.com.terras.app.database.alerts.ConfluenceAlertFrequency
import br.com.terras.app.database.alerts.ConfluenceAlertLocalRepository
import br.com.terras.app.database.alerts.ConfluenceAlertRecord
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
    private val confluenceAlertRepository: ConfluenceAlertLocalRepository = NoOpConfluenceAlertLocalRepository,
    private val settingsRepository: AppSettingsRepository = NoOpAppSettingsRepository(),
    private val fxRateService: UsdFxRateService = NoOpUsdFxRateService,
    private val analyticsTracker: AnalyticsTracker = NoOpAnalyticsTracker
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

    val activeVsCurrency: StateFlow<String> = settingsRepository.currencyFlow
        .map { it.vsCurrency }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = currentVsCurrency()
        )

    private val _usdToBrlRate = MutableStateFlow<Double?>(null)
    val usdToBrlRate: StateFlow<Double?> = _usdToBrlRate.asStateFlow()

    private val _livePrices = MutableStateFlow<Map<String, Double>>(emptyMap())
    val livePrices: StateFlow<Map<String, Double>> = _livePrices.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    init {
        viewModelScope.launch {
            combine(alerts, activeVsCurrency) { records, targetCurrency ->
                val target = targetCurrency.trim().lowercase(Locale.US).ifEmpty { "usd" }
                val needsFx = records.any { record ->
                    !record.vsCurrency.trim().lowercase(Locale.US).ifEmpty { "usd" }.equals(target, ignoreCase = true)
                } || target == "brl"
                val pairs = buildSet {
                    records.forEach { record ->
                        val coinId = record.coinId.trim().lowercase(Locale.US)
                        if (coinId.isNotEmpty()) {
                            add(coinId to target)
                            val stored = record.vsCurrency.trim().lowercase(Locale.US).ifEmpty { "usd" }
                            add(coinId to stored)
                        }
                    }
                }.toList()
                needsFx to pairs
            }
                .distinctUntilChanged()
                .collect { (needsFx, pairs) ->
                    if (needsFx) {
                        resolveBrlFxRate()
                    }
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
                val target = activeVsCurrency.value.trim().lowercase(Locale.US).ifEmpty { "usd" }
                val currentAlerts = alerts.value
                val needsFx = currentAlerts.any {
                    !it.vsCurrency.trim().lowercase(Locale.US).ifEmpty { "usd" }.equals(target, ignoreCase = true)
                } || target == "brl"
                if (needsFx) {
                    resolveBrlFxRate()
                }
                val pairs = buildSet {
                    currentAlerts.forEach { record ->
                        val coinId = record.coinId.trim().lowercase(Locale.US)
                        if (coinId.isNotEmpty()) {
                            add(coinId to target)
                            val stored = record.vsCurrency.trim().lowercase(Locale.US).ifEmpty { "usd" }
                            add(coinId to stored)
                        }
                    }
                }.toList()
                fetchSpotPricesForPairs(pairs)
            } finally {
                _isRefreshing.value = false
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

    fun toggleAlert(alertId: Long, enabled: Boolean) {
        viewModelScope.launch {
            alertRepository.setEnabled(alertId = alertId, enabled = enabled)
            analyticsTracker.track(
                AnalyticsEvent.AlertToggled(
                    alertType = AnalyticsEvent.AlertCreated.TYPE_PRICE,
                    enabled = enabled
                )
            )
        }
    }

    fun deleteAlert(alertId: Long) {
        viewModelScope.launch {
            alertRepository.deleteAlert(alertId = alertId)
            analyticsTracker.track(
                AnalyticsEvent.AlertDeleted(alertType = AnalyticsEvent.AlertCreated.TYPE_PRICE)
            )
        }
    }

    fun toggleConfluenceAlert(alertId: Long, enabled: Boolean) {
        viewModelScope.launch {
            confluenceAlertRepository.setEnabled(alertId = alertId, enabled = enabled)
            analyticsTracker.track(
                AnalyticsEvent.AlertToggled(
                    alertType = AnalyticsEvent.AlertCreated.TYPE_CONFLUENCE,
                    enabled = enabled
                )
            )
        }
    }

    fun deleteConfluenceAlert(alertId: Long) {
        viewModelScope.launch {
            confluenceAlertRepository.deleteAlert(alertId = alertId)
            analyticsTracker.track(
                AnalyticsEvent.AlertDeleted(alertType = AnalyticsEvent.AlertCreated.TYPE_CONFLUENCE)
            )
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
        newFrequency: ConfluenceAlertFrequency = alert.frequency,
        newVsCurrency: String? = null
    ) {
        if (!newTargetPrice.isFinite() || newTargetPrice <= 0.0) return
        viewModelScope.launch {
            alertRepository.updateAlert(
                UpdatePriceAlertRequest(
                    alertId = alert.id,
                    direction = newDirection,
                    targetPrice = newTargetPrice,
                    repeatEnabled = newFrequency.repeatEnabled,
                    repeatIntervalMinutes = newFrequency.intervalMinutes,
                    vsCurrency = newVsCurrency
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
