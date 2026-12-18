package br.com.terras.app.portfolio.presentation

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import br.com.terras.app.common.ai.AiAnalysisHistoryRepository
import br.com.terras.app.database.cache.LocalCoinIconRepository
import br.com.terras.app.database.cache.NoOpLocalCoinIconRepository
import br.com.terras.app.common.ai.AiAnalysisStreamEvent
import br.com.terras.app.common.ai.AiAnalysisUiState
import br.com.terras.app.common.ai.AiFollowUpAnswer
import br.com.terras.app.common.ai.AiFollowUpTurn
import br.com.terras.app.common.ai.AiPortfolioAnalysisReport
import br.com.terras.app.common.ai.AiPortfolioAnalysisRequest
import br.com.terras.app.common.ai.AiPortfolioHistoryEntry
import br.com.terras.app.common.ai.AiPortfolioHoldingInput
import br.com.terras.app.common.ai.CryptoAiAnalyzer
import br.com.terras.app.coingecko.fx.NoOpUsdFxRateService
import br.com.terras.app.coingecko.fx.UsdFxRateService
import br.com.terras.app.common.currentVsCurrency
import br.com.terras.app.common.defaultContentLocale
import br.com.terras.app.common.formatCryptoQuantity
import br.com.terras.app.common.localeForVsCurrency
import br.com.terras.app.common.analytics.AnalyticsEvent
import br.com.terras.app.common.analytics.AnalyticsTracker
import br.com.terras.app.common.analytics.NoOpAnalyticsTracker
import br.com.terras.app.common.settings.AppSettingsRepository
import br.com.terras.app.common.settings.NoOpAppSettingsRepository
import br.com.terras.app.cryptotrend.core.dsm.R
import br.com.terras.app.database.portfolio.PortfolioTransactionRecord
import br.com.terras.app.database.portfolio.PortfolioTransactionType
import br.com.terras.app.portfolio.data.PortfolioPreferences
import br.com.terras.app.portfolio.domain.PortfolioAiInsightsEnricher
import br.com.terras.app.portfolio.domain.PortfolioUseCase
import br.com.terras.app.portfolio.domain.model.PortfolioEvolutionPeriod
import br.com.terras.app.portfolio.domain.model.PortfolioEvolutionState
import br.com.terras.app.portfolio.domain.model.PortfolioEvolutionVO
import br.com.terras.app.portfolio.domain.model.PortfolioMarketQuote
import br.com.terras.app.portfolio.domain.model.PortfolioSnapshot
import br.com.terras.app.portfolio.domain.model.PortfolioTransactionVO
import br.com.terras.app.portfolio.domain.model.SelectableCoinVO
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale
import javax.inject.Inject
import kotlin.math.abs

@HiltViewModel
class PortfolioViewModel @Inject constructor(
    private val useCase: PortfolioUseCase,
    private val aiAnalyzer: CryptoAiAnalyzer,
    private val aiHistoryRepository: AiAnalysisHistoryRepository,
    private val preferences: PortfolioPreferences,
    private val localCoinIconRepository: LocalCoinIconRepository = NoOpLocalCoinIconRepository,
    private val settingsRepository: AppSettingsRepository = NoOpAppSettingsRepository(),
    private val fxRateService: UsdFxRateService = NoOpUsdFxRateService,
    private val analyticsTracker: AnalyticsTracker = NoOpAnalyticsTracker
) : ViewModel() {

    enum class PortfolioSubTab(
        val label: String,
        @StringRes val labelRes: Int
    ) {
        ASSETS("Ativos", R.string.portfolio_tab_assets),
        EVOLUTION("Evolução", R.string.portfolio_tab_evolution),
        HISTORY("Histórico", R.string.portfolio_tab_history)
    }

    @Immutable
    sealed interface PortfolioUiState {
        data object Loading : PortfolioUiState
        data object Empty : PortfolioUiState
        @Immutable
        data class Content(
            val snapshot: PortfolioSnapshot,
            val activeTab: PortfolioSubTab,
            val selectedSliceId: String?,
            val isRefreshing: Boolean,
            val isOfflineFallback: Boolean,
            val isPrivacyMode: Boolean = false,
            val selectedEvolutionPeriod: PortfolioEvolutionPeriod = PortfolioEvolutionPeriod.DAY,
            val evolutionState: PortfolioEvolutionState = PortfolioEvolutionState.Loading
        ) : PortfolioUiState
    }

    enum class TransactionAmountMode {
        QUANTITY,
        TOTAL
    }

    enum class TransactionEditorStep(val stepNumber: Int) {
        SELECT_COIN(1),
        AMOUNT_DETAILS(2),
        SUCCESS(3);

        companion object {
            const val TOTAL_STEPS = 3
        }
    }

    @Immutable
    data class SavedTransactionSummary(
        val coinSymbol: String,
        val coinName: String,
        val coinImageUrl: String,
        val type: PortfolioTransactionType,
        val quantity: Double,
        val totalValue: Double,
        val isEdit: Boolean
    )

    @Immutable
    data class TransactionEditorState(
        val isOpen: Boolean = false,
        val step: TransactionEditorStep = TransactionEditorStep.SELECT_COIN,
        val editingTransactionId: Long? = null,
        val isCoinLocked: Boolean = false,
        val selectedCoin: SelectableCoinVO? = null,
        val type: PortfolioTransactionType = PortfolioTransactionType.BUY,
        val amountInputMode: TransactionAmountMode = TransactionAmountMode.QUANTITY,
        val quantityInput: String = "",
        val totalAmountInput: String = "",
        val unitPriceInput: String = "",
        val timestamp: Long = System.currentTimeMillis(),
        val noteInput: String = "",
        val validationError: String? = null,
        val availableSellQuantity: Double = 0.0,
        val isFetchingPrice: Boolean = false,
        val isSaving: Boolean = false,
        val savedSummary: SavedTransactionSummary? = null
    )

    @Immutable
    data class CoinPickerState(
        val query: String = "",
        val topCoins: List<SelectableCoinVO> = emptyList(),
        val searchResults: List<SelectableCoinVO> = emptyList(),
        val isLoading: Boolean = false,
        val errorMessage: String? = null
    ) {
        val displayedCoins: List<SelectableCoinVO>
            get() = if (query.isBlank()) topCoins else searchResults
    }

    sealed interface PortfolioIntent {
        data object Refresh : PortfolioIntent
        data object TogglePrivacyMode : PortfolioIntent
        data class SelectEvolutionPeriod(val period: PortfolioEvolutionPeriod) : PortfolioIntent
        data object RetryEvolutionChart : PortfolioIntent
        data class SelectSubTab(val tab: PortfolioSubTab) : PortfolioIntent
        data class SelectAllocationSlice(val sliceId: String?) : PortfolioIntent
        data class OpenNewTransaction(
            val prefilledCoin: SelectableCoinVO? = null,
            val lockCoin: Boolean = false
        ) : PortfolioIntent
        data class OpenEditTransaction(val transaction: PortfolioTransactionVO) : PortfolioIntent
        data object DismissEditor : PortfolioIntent
        data class SelectEditorCoin(val coin: SelectableCoinVO) : PortfolioIntent
        data object ClearSelectedEditorCoin : PortfolioIntent
        data class UpdateEditorType(val type: PortfolioTransactionType) : PortfolioIntent
        data object ToggleAmountInputMode : PortfolioIntent
        data class UpdateQuantityInput(val value: String) : PortfolioIntent
        data class UpdateTotalAmountInput(val value: String) : PortfolioIntent
        data object ApplyMaxSellQuantity : PortfolioIntent
        data class UpdateUnitPriceInput(val value: String) : PortfolioIntent
        data object UseCurrentMarketPrice : PortfolioIntent
        data class UpdateTimestamp(val timestamp: Long) : PortfolioIntent
        data class UpdateNoteInput(val value: String) : PortfolioIntent
        data class UpdateCoinSearchQuery(val query: String) : PortfolioIntent
        data object SaveTransaction : PortfolioIntent
        data class RequestDeleteTransaction(val transaction: PortfolioTransactionVO) : PortfolioIntent
        data object DismissDeleteDialog : PortfolioIntent
        data object ConfirmDeleteTransaction : PortfolioIntent
        data object ClearDeleteError : PortfolioIntent
        data class AnalyzePortfolioWithAi(val forceRefresh: Boolean = false) : PortfolioIntent
        data class SelectPortfolioHistory(val historyId: Long) : PortfolioIntent
        data class AskPortfolioFollowUp(val question: String) : PortfolioIntent
        data object ClearPortfolioAiAnalysis : PortfolioIntent
    }

    private val _transactions = MutableStateFlow<List<PortfolioTransactionRecord>?>(null)
    private val _quotes = MutableStateFlow<Map<String, PortfolioMarketQuote>>(emptyMap())
    private val _activeTab = MutableStateFlow(PortfolioSubTab.ASSETS)
    private val _selectedSliceId = MutableStateFlow<String?>(null)
    private val _isRefreshing = MutableStateFlow(false)
    private val _isOfflineFallback = MutableStateFlow(false)
    private val _isPrivacyMode = MutableStateFlow(preferences.isPrivacyModeEnabled())
    private val _selectedEvolutionPeriod = MutableStateFlow(PortfolioEvolutionPeriod.DAY)
    private val _evolutionState = MutableStateFlow<PortfolioEvolutionState>(PortfolioEvolutionState.Loading)

    private val _editorState = MutableStateFlow(TransactionEditorState())
    val editorState: StateFlow<TransactionEditorState> = _editorState.asStateFlow()

    private val _coinPickerState = MutableStateFlow(CoinPickerState())
    val coinPickerState: StateFlow<CoinPickerState> = _coinPickerState.asStateFlow()

    private val _pendingDeleteTransaction = MutableStateFlow<PortfolioTransactionVO?>(null)
    val pendingDeleteTransaction: StateFlow<PortfolioTransactionVO?> = _pendingDeleteTransaction.asStateFlow()

    private val _deleteErrorMessage = MutableStateFlow<String?>(null)
    val deleteErrorMessage: StateFlow<String?> = _deleteErrorMessage.asStateFlow()

    private val _aiPortfolioAnalysis = MutableStateFlow<AiAnalysisUiState<AiPortfolioAnalysisReport>>(
        AiAnalysisUiState.Idle
    )
    val aiPortfolioAnalysis: StateFlow<AiAnalysisUiState<AiPortfolioAnalysisReport>> =
        _aiPortfolioAnalysis.asStateFlow()

    val aiPortfolioHistory: StateFlow<List<AiPortfolioHistoryEntry>> =
        aiHistoryRepository.observePortfolioHistory()
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = emptyList()
            )

    private val _selectedPortfolioHistoryId = MutableStateFlow<Long?>(null)
    val selectedPortfolioHistoryId: StateFlow<Long?> = _selectedPortfolioHistoryId.asStateFlow()

    private val _aiPortfolioFollowUps = MutableStateFlow<List<AiFollowUpTurn>>(emptyList())
    val aiPortfolioFollowUps: StateFlow<List<AiFollowUpTurn>> = _aiPortfolioFollowUps.asStateFlow()

    private val _coinIconsBySymbol = MutableStateFlow<Map<String, String>>(emptyMap())
    val coinIconsBySymbol: StateFlow<Map<String, String>> = _coinIconsBySymbol.asStateFlow()

    val activeVsCurrency: StateFlow<String> = settingsRepository.currencyFlow
        .map { it.vsCurrency }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = currentVsCurrency()
        )

    private val _usdToBrlRate = MutableStateFlow<Double?>(null)

    private val isPortuguese: Boolean
        get() = defaultContentLocale().language.equals("pt", ignoreCase = true)

    private var lastFetchedCoinIds: Set<String> = emptySet()
    private val chartSeriesCache = mutableMapOf<Pair<String, Int>, List<Pair<Long, Double>>>()
    private var evolutionDirty: Boolean = true
    private var activeEvolutionFetchKey: Triple<PortfolioEvolutionPeriod, Int, List<String>>? = null
    private var quotesJob: Job? = null
    private var evolutionJob: Job? = null
    private var pickerSearchJob: Job? = null
    private var portfolioAiJob: Job? = null
    private var portfolioFollowUpJob: Job? = null
    private var nextFollowUpTurnSeq: Int = 0
    private var autoDismissSuccessJob: Job? = null

    private data class StatusMeta(
        val activeTab: PortfolioSubTab,
        val selectedSliceId: String?,
        val isRefreshing: Boolean,
        val isOfflineFallback: Boolean
    )

    private data class UiMeta(
        val activeTab: PortfolioSubTab,
        val selectedSliceId: String?,
        val isRefreshing: Boolean,
        val isOfflineFallback: Boolean,
        val isPrivacyMode: Boolean,
        val selectedEvolutionPeriod: PortfolioEvolutionPeriod,
        val evolutionState: PortfolioEvolutionState
    )

    private sealed interface SnapshotState {
        data object Loading : SnapshotState
        data object Empty : SnapshotState
        data class Ready(val snapshot: PortfolioSnapshot) : SnapshotState
    }

    private val statusFlow = combine(
        _activeTab,
        _selectedSliceId,
        _isRefreshing,
        _isOfflineFallback
    ) { tab, sliceId, refreshing, offline ->
        StatusMeta(
            activeTab = tab,
            selectedSliceId = sliceId,
            isRefreshing = refreshing,
            isOfflineFallback = offline
        )
    }

    private val evolutionUiFlow = combine(
        _isPrivacyMode,
        _selectedEvolutionPeriod,
        _evolutionState
    ) { privacy, period, evoState ->
        Triple(privacy, period, evoState)
    }

    private val uiMetaFlow = combine(
        statusFlow,
        evolutionUiFlow
    ) { status, evo ->
        UiMeta(
            activeTab = status.activeTab,
            selectedSliceId = status.selectedSliceId,
            isRefreshing = status.isRefreshing,
            isOfflineFallback = status.isOfflineFallback,
            isPrivacyMode = evo.first,
            selectedEvolutionPeriod = evo.second,
            evolutionState = evo.third
        )
    }

    // Compute the expensive PortfolioSnapshot only when transactions, market quotes, currency/FX, or language change,
    // never on UI-only state changes (sub-tab switches, donut slice taps, privacy toggles, refresh flags, or chart updates).
    private val snapshotFlow = combine(
        _transactions,
        _quotes,
        activeVsCurrency,
        _usdToBrlRate,
        settingsRepository.languageFlow
    ) { transactions, quotes, vsCurrency, fxRate, _ ->
        when {
            transactions == null -> SnapshotState.Loading
            transactions.isEmpty() -> SnapshotState.Empty
            else -> SnapshotState.Ready(
                useCase.buildSnapshot(
                    transactions = transactions,
                    quotes = quotes,
                    locale = localeForVsCurrency(vsCurrency, defaultContentLocale()),
                    targetVsCurrency = vsCurrency,
                    usdToBrlRate = fxRate
                )
            )
        }
    }.distinctUntilChanged()

    val uiState: StateFlow<PortfolioUiState> = combine(
        snapshotFlow,
        uiMetaFlow
    ) { snapshotState, meta ->
        when (snapshotState) {
            is SnapshotState.Loading -> PortfolioUiState.Loading
            is SnapshotState.Empty -> PortfolioUiState.Empty
            is SnapshotState.Ready -> PortfolioUiState.Content(
                snapshot = snapshotState.snapshot,
                activeTab = meta.activeTab,
                selectedSliceId = meta.selectedSliceId,
                isRefreshing = meta.isRefreshing,
                isOfflineFallback = meta.isOfflineFallback,
                isPrivacyMode = meta.isPrivacyMode,
                selectedEvolutionPeriod = meta.selectedEvolutionPeriod,
                evolutionState = meta.evolutionState
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = PortfolioUiState.Loading
    )

    init {
        observeLocalTransactions()
        viewModelScope.launch {
            val cached = runCatching { localCoinIconRepository.getCachedIconsBySymbol() }.getOrDefault(emptyMap())
            if (cached.isNotEmpty()) {
                _coinIconsBySymbol.update { current -> cached + current }
            }
        }
        viewModelScope.launch {
            combine(_transactions, activeVsCurrency) { records, targetCurrency ->
                val target = targetCurrency.trim().lowercase(Locale.US).ifEmpty { "usd" }
                val hasMismatchedTx = records.orEmpty().any { !it.vsCurrency.equals(target, ignoreCase = true) }
                target == "brl" || hasMismatchedTx
            }
                .distinctUntilChanged()
                .collect { needsFx ->
                    if (needsFx) {
                        resolveBrlFxRate()
                    }
                }
        }
        viewModelScope.launch {
            var lastCurrency = settingsRepository.currentSettings().currency
            settingsRepository.settings
                .map { it.language to it.currency }
                .distinctUntilChanged()
                .drop(1)
                .collect { (_, newCurrency) ->
                    val currencyChanged = newCurrency != lastCurrency
                    lastCurrency = newCurrency
                    if (currencyChanged) {
                        lastFetchedCoinIds = emptySet()
                        _quotes.value = emptyMap()
                        chartSeriesCache.clear()
                        evolutionDirty = true
                        activeEvolutionFetchKey = null
                        _coinPickerState.update { it.copy(topCoins = emptyList()) }
                        val records = _transactions.value.orEmpty()
                        val coinIds = records.map { it.coinId.trim().lowercase() }
                            .filter { it.isNotEmpty() }
                            .distinct()
                        if (coinIds.isNotEmpty()) {
                            refreshMarketQuotes(coinIds, showRefreshingIndicator = false)
                            if (_activeTab.value == PortfolioSubTab.EVOLUTION) {
                                ensureEvolutionChart(
                                    records = records,
                                    period = _selectedEvolutionPeriod.value,
                                    forceRefresh = true
                                )
                            } else {
                                evolutionJob?.cancel()
                                _evolutionState.value = PortfolioEvolutionState.Loading
                            }
                        }
                        val openEditor = _editorState.value
                        if (openEditor.isOpen) {
                            if (!openEditor.isCoinLocked) {
                                loadTopCoinsIfNeeded()
                            }
                            val selectedCoin = openEditor.selectedCoin
                            if (selectedCoin != null && openEditor.editingTransactionId == null) {
                                fetchSelectedCoinPrice(selectedCoin)
                            }
                        }
                    } else if (_activeTab.value == PortfolioSubTab.EVOLUTION) {
                        rebuildEvolutionFromCacheIfReady()
                    } else {
                        evolutionDirty = true
                    }
                }
        }
    }

    private suspend fun resolveBrlFxRate() {
        if (_usdToBrlRate.value == null) {
            runCatching { fxRateService.getCachedUsdToQuoteRate("brl") }
                .getOrNull()
                ?.takeIf { it.isFinite() && it > 0.0 }
                ?.let {
                    _usdToBrlRate.value = it
                    rebuildEvolutionFromCacheIfReady()
                }
        }
        runCatching { fxRateService.resolveUsdToQuoteRate("brl") }
            .getOrNull()
            ?.takeIf { it.isFinite() && it > 0.0 }
            ?.let {
                _usdToBrlRate.value = it
                rebuildEvolutionFromCacheIfReady()
            }
    }

    private fun observeLocalTransactions() {
        viewModelScope.launch {
            useCase.observeTransactions().collect { records ->
                _transactions.value = records
                evolutionDirty = true
                val coinIds = records.map { it.coinId.trim().lowercase() }
                    .filter { it.isNotEmpty() }
                    .toSet()

                if (coinIds.isEmpty()) {
                    lastFetchedCoinIds = emptySet()
                    _isOfflineFallback.value = false
                    evolutionJob?.cancel()
                    activeEvolutionFetchKey = null
                    _evolutionState.value = PortfolioEvolutionState.Loading
                } else {
                    if (!lastFetchedCoinIds.containsAll(coinIds)) {
                        refreshMarketQuotes(coinIds.toList(), showRefreshingIndicator = false)
                    }
                    if (_activeTab.value == PortfolioSubTab.EVOLUTION) {
                        ensureEvolutionChart(
                            records = records,
                            period = _selectedEvolutionPeriod.value,
                            forceRefresh = false
                        )
                    }
                }
            }
        }
    }

    fun handleIntent(intent: PortfolioIntent) {
        when (intent) {
            is PortfolioIntent.Refresh -> {
                val ids = _transactions.value
                    ?.map { it.coinId.trim().lowercase() }
                    ?.filter { it.isNotEmpty() }
                    ?.distinct()
                    .orEmpty()
                if (ids.isNotEmpty()) {
                    refreshMarketQuotes(ids, showRefreshingIndicator = true)
                    val records = _transactions.value.orEmpty()
                    if (records.isNotEmpty() && _activeTab.value == PortfolioSubTab.EVOLUTION) {
                        ensureEvolutionChart(
                            records = records,
                            period = _selectedEvolutionPeriod.value,
                            forceRefresh = false
                        )
                    } else if (records.isNotEmpty()) {
                        evolutionDirty = true
                    }
                }
            }
            is PortfolioIntent.TogglePrivacyMode -> {
                val next = !_isPrivacyMode.value
                _isPrivacyMode.value = next
                preferences.setPrivacyModeEnabled(next)
            }
            is PortfolioIntent.SelectEvolutionPeriod -> {
                if (_selectedEvolutionPeriod.value == intent.period &&
                    !evolutionDirty &&
                    _evolutionState.value is PortfolioEvolutionState.Ready
                ) {
                    return
                }
                _selectedEvolutionPeriod.value = intent.period
                val records = _transactions.value.orEmpty()
                if (records.isNotEmpty()) {
                    ensureEvolutionChart(
                        records = records,
                        period = intent.period,
                        forceRefresh = false
                    )
                }
            }
            is PortfolioIntent.RetryEvolutionChart -> {
                val records = _transactions.value.orEmpty()
                if (records.isNotEmpty()) {
                    ensureEvolutionChart(
                        records = records,
                        period = _selectedEvolutionPeriod.value,
                        forceRefresh = true
                    )
                }
            }
            is PortfolioIntent.SelectSubTab -> {
                if (intent.tab != _activeTab.value) {
                    _activeTab.value = intent.tab
                    analyticsTracker.track(
                        AnalyticsEvent.TabSelected(
                            screen = "portfolio",
                            tab = intent.tab.name.lowercase(Locale.ROOT)
                        )
                    )
                }
                if (intent.tab == PortfolioSubTab.EVOLUTION &&
                    (evolutionDirty || _evolutionState.value !is PortfolioEvolutionState.Ready)
                ) {
                    val records = _transactions.value.orEmpty()
                    if (records.isNotEmpty()) {
                        ensureEvolutionChart(
                            records = records,
                            period = _selectedEvolutionPeriod.value,
                            forceRefresh = false
                        )
                    }
                }
            }
            is PortfolioIntent.SelectAllocationSlice -> {
                _selectedSliceId.value = intent.sliceId
            }
            is PortfolioIntent.OpenNewTransaction -> openNewTransaction(
                prefilledCoin = intent.prefilledCoin,
                lockCoin = intent.lockCoin
            )
            is PortfolioIntent.OpenEditTransaction -> openEditTransaction(intent.transaction)
            is PortfolioIntent.DismissEditor -> {
                pickerSearchJob?.cancel()
                autoDismissSuccessJob?.cancel()
                _editorState.value = TransactionEditorState()
            }
            is PortfolioIntent.SelectEditorCoin -> onSelectEditorCoin(intent.coin)
            is PortfolioIntent.ClearSelectedEditorCoin -> {
                _editorState.update {
                    it.copy(
                        step = TransactionEditorStep.SELECT_COIN,
                        selectedCoin = null,
                        unitPriceInput = "",
                        validationError = null,
                        availableSellQuantity = 0.0
                    )
                }
            }
            is PortfolioIntent.UpdateEditorType -> {
                _editorState.update {
                    it.copy(
                        type = intent.type,
                        validationError = null
                    )
                }
                refreshAvailableSellQuantity()
            }
            is PortfolioIntent.ToggleAmountInputMode -> toggleAmountInputMode()
            is PortfolioIntent.UpdateQuantityInput -> {
                _editorState.update {
                    it.copy(
                        quantityInput = intent.value,
                        validationError = null
                    )
                }
            }
            is PortfolioIntent.UpdateTotalAmountInput -> {
                _editorState.update {
                    it.copy(
                        totalAmountInput = intent.value,
                        validationError = null
                    )
                }
            }
            is PortfolioIntent.ApplyMaxSellQuantity -> {
                _editorState.update { current ->
                    current.copy(
                        amountInputMode = TransactionAmountMode.QUANTITY,
                        quantityInput = formatInputNumber(current.availableSellQuantity),
                        validationError = null
                    )
                }
            }
            is PortfolioIntent.UpdateUnitPriceInput -> {
                _editorState.update {
                    it.copy(
                        unitPriceInput = intent.value,
                        validationError = null
                    )
                }
            }
            is PortfolioIntent.UseCurrentMarketPrice -> applyCurrentMarketPrice()
            is PortfolioIntent.UpdateTimestamp -> {
                _editorState.update {
                    it.copy(
                        timestamp = intent.timestamp,
                        validationError = null
                    )
                }
            }
            is PortfolioIntent.UpdateNoteInput -> {
                _editorState.update {
                    it.copy(noteInput = intent.value)
                }
            }
            is PortfolioIntent.UpdateCoinSearchQuery -> onCoinSearchQueryChanged(intent.query)
            is PortfolioIntent.SaveTransaction -> saveTransaction()
            is PortfolioIntent.RequestDeleteTransaction -> {
                _deleteErrorMessage.value = null
                _pendingDeleteTransaction.value = intent.transaction
            }
            is PortfolioIntent.DismissDeleteDialog -> {
                _pendingDeleteTransaction.value = null
            }
            is PortfolioIntent.ConfirmDeleteTransaction -> confirmDeleteTransaction()
            is PortfolioIntent.ClearDeleteError -> {
                _deleteErrorMessage.value = null
            }
            is PortfolioIntent.AnalyzePortfolioWithAi -> analyzePortfolioWithAi(intent.forceRefresh)
            is PortfolioIntent.SelectPortfolioHistory -> selectPortfolioHistory(intent.historyId)
            is PortfolioIntent.AskPortfolioFollowUp -> askPortfolioFollowUp(intent.question)
            is PortfolioIntent.ClearPortfolioAiAnalysis -> {
                portfolioAiJob?.cancel()
                portfolioFollowUpJob?.cancel()
                _aiPortfolioAnalysis.value = AiAnalysisUiState.Idle
                _aiPortfolioFollowUps.value = emptyList()
                _selectedPortfolioHistoryId.value = null
            }
        }
    }

    private fun selectPortfolioHistory(historyId: Long) {
        portfolioAiJob?.cancel()
        portfolioFollowUpJob?.cancel()
        _aiPortfolioFollowUps.value = emptyList()
        val cachedInMemory = aiPortfolioHistory.value.firstOrNull { it.id == historyId }
        if (cachedInMemory != null) {
            _selectedPortfolioHistoryId.value = cachedInMemory.id
            restorePortfolioFollowUps(cachedInMemory.followUpTurns)
            _aiPortfolioAnalysis.value = AiAnalysisUiState.Success(
                data = cachedInMemory.report,
                fromCache = true,
                analyzedAtMillis = cachedInMemory.createdAtMillis
            )
            return
        }
        portfolioAiJob = viewModelScope.launch {
            val found = runCatching {
                aiHistoryRepository.getPortfolioHistory().firstOrNull { it.id == historyId }
            }.getOrNull() ?: return@launch
            _selectedPortfolioHistoryId.value = found.id
            restorePortfolioFollowUps(found.followUpTurns)
            _aiPortfolioAnalysis.value = AiAnalysisUiState.Success(
                data = found.report,
                fromCache = true,
                analyzedAtMillis = found.createdAtMillis
            )
        }
    }

    private fun buildPortfolioAnalysisRequest(
        content: PortfolioUiState.Content,
        historicalSummaries: List<String>,
        followUpQuestion: String? = null,
        conversationHistory: String? = null
    ): AiPortfolioAnalysisRequest {
        val snapshot = content.snapshot
        val summary = snapshot.summary
        val contentLocale = defaultContentLocale()
        val moneyLocale = localeForVsCurrency(activeVsCurrency.value, contentLocale)
        return AiPortfolioAnalysisRequest(
            totalBalanceFormatted = summary.totalValueFormatted,
            totalInvestedFormatted = summary.totalInvestedFormatted,
            totalPnLFormatted = summary.totalPnLFormatted,
            unrealizedPnLPercentFormatted = summary.unrealizedPnLPercentageFormatted,
            realizedPnLFormatted = summary.realizedPnLFormatted,
            change24hFormatted = "${summary.change24hValueFormatted} (${summary.change24hPercentageFormatted})",
            assetCount = summary.assetCount,
            transactionCount = snapshot.transactions.size,
            isOfflineFallback = content.isOfflineFallback,
            holdings = snapshot.holdings.map { h ->
                AiPortfolioHoldingInput(
                    symbol = h.symbol,
                    name = h.name,
                    allocationPercent = h.allocationPercentage,
                    investedFormatted = java.text.DecimalFormat.getCurrencyInstance(moneyLocale).format(h.investedCost),
                    currentValueFormatted = h.currentValueFormatted,
                    averageBuyPriceFormatted = h.averageBuyPriceFormatted,
                    currentPriceFormatted = h.currentPriceFormatted,
                    unrealizedPnLFormatted = h.unrealizedPnLFormatted,
                    unrealizedPnLPercentFormatted = h.unrealizedPnLPercentageFormatted,
                    change24hPercentFormatted = h.change24hFormatted
                )
            },
            recentTransactionsSummary = snapshot.transactions.take(MAX_RECENT_PORTFOLIO_TRANSACTIONS).map { tx ->
                "${tx.dateFormatted} | ${tx.type.name} ${tx.quantityFormatted} ${tx.coinSymbol} @ ${tx.unitPriceFormatted} (${tx.totalValueFormatted})"
            },
            historicalAnalysesSummary = historicalSummaries,
            topHoldingConcentrationPercent = PortfolioAiInsightsEnricher.topHoldingConcentrationPercent(snapshot.holdings),
            diversificationHhiScore = PortfolioAiInsightsEnricher.computeDiversificationIndexFromHoldings(snapshot.holdings),
            languageTag = contentLocale.language,
            followUpQuestion = followUpQuestion,
            conversationHistory = conversationHistory
        )
    }

    private fun analyzePortfolioWithAi(forceRefresh: Boolean = false) {
        val content = uiState.value as? PortfolioUiState.Content
        if (content == null) {
            _aiPortfolioAnalysis.value = AiAnalysisUiState.Error(
                if (isPortuguese) {
                    "Registre pelo menos uma operação para analisar o portfólio."
                } else {
                    "Record at least one transaction to analyze your portfolio."
                }
            )
            return
        }

        val snapshot = content.snapshot
        val summary = snapshot.summary

        portfolioAiJob?.cancel()
        portfolioFollowUpJob?.cancel()
        _aiPortfolioFollowUps.value = emptyList()
        portfolioAiJob = viewModelScope.launch {
            if (!forceRefresh) {
                val existingHistory = runCatching {
                    aiHistoryRepository.getPortfolioHistory()
                }.getOrDefault(emptyList())
                if (existingHistory.isNotEmpty()) {
                    val latest = existingHistory.first()
                    _selectedPortfolioHistoryId.value = latest.id
                    restorePortfolioFollowUps(latest.followUpTurns)
                    _aiPortfolioAnalysis.value = AiAnalysisUiState.Success(
                        data = latest.report,
                        fromCache = true,
                        analyzedAtMillis = latest.createdAtMillis
                    )
                    return@launch
                }
            }

            val historicalSummaries = runCatching {
                aiHistoryRepository.buildPortfolioHistoricalSummary(maxEntries = MAX_HISTORICAL_PORTFOLIO_ANALYSES)
            }.getOrDefault(emptyList())

            val request = buildPortfolioAnalysisRequest(
                content = content,
                historicalSummaries = historicalSummaries
            )

            _selectedPortfolioHistoryId.value = null
            _aiPortfolioAnalysis.value = AiAnalysisUiState.Loading
            analyticsTracker.track(
                AnalyticsEvent.AiAnalysisStarted(source = AnalyticsEvent.AiAnalysisStarted.SOURCE_PORTFOLIO)
            )
            try {
                var finalReport: AiPortfolioAnalysisReport? = null
                aiAnalyzer.analyzePortfolioStream(request).collect { event ->
                    when (event) {
                        is AiAnalysisStreamEvent.Partial -> {
                            _aiPortfolioAnalysis.value = AiAnalysisUiState.Streaming(event.partialData)
                        }
                        is AiAnalysisStreamEvent.Completed -> {
                            finalReport = event.data
                        }
                    }
                }
                val report = finalReport ?: throw IllegalStateException(
                    if (isPortuguese) {
                        "Não foi possível analisar o portfólio no momento."
                    } else {
                        "Unable to analyze your portfolio right now."
                    }
                )
                val nowMillis = System.currentTimeMillis()
                val savedEntry = runCatching {
                    aiHistoryRepository.savePortfolioAnalysis(
                        totalBalanceFormatted = summary.totalValueFormatted,
                        totalInvestedFormatted = summary.totalInvestedFormatted,
                        totalPnLFormatted = summary.totalPnLFormatted,
                        unrealizedPnLPercentFormatted = summary.unrealizedPnLPercentageFormatted,
                        assetCount = summary.assetCount,
                        transactionCount = snapshot.transactions.size,
                        report = report,
                        createdAtMillis = nowMillis
                    )
                }.getOrNull()
                _selectedPortfolioHistoryId.value = savedEntry?.id
                _aiPortfolioAnalysis.value = AiAnalysisUiState.Success(
                    data = report,
                    fromCache = false,
                    analyzedAtMillis = savedEntry?.createdAtMillis ?: nowMillis
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _aiPortfolioAnalysis.value = AiAnalysisUiState.Error(
                    e.localizedMessage?.takeIf { it.isNotBlank() }
                        ?: if (isPortuguese) {
                            "Não foi possível analisar o portfólio no momento."
                        } else {
                            "Unable to analyze your portfolio right now."
                        }
                )
            }
        }
    }

    private fun askPortfolioFollowUp(rawQuestion: String) {
        val question = rawQuestion.trim()
        if (question.isEmpty()) return
        if (_aiPortfolioFollowUps.value.any { it.isStreaming }) return
        val content = uiState.value as? PortfolioUiState.Content ?: return
        val baseReport = (_aiPortfolioAnalysis.value as? AiAnalysisUiState.Success)?.data ?: return

        val previousCompleted = _aiPortfolioFollowUps.value
            .filter { !it.isStreaming && it.errorMessage == null && it.answerMarkdown.isNotBlank() }
        val conversationHistory = buildString {
            appendLine("[Initial analysis]")
            appendLine(baseReport.headline)
            appendLine(baseReport.markdown.take(MAX_HISTORY_REPORT_CHARS))
            previousCompleted.takeLast(MAX_HISTORY_TURNS).forEach { turn ->
                appendLine()
                appendLine("User: ${turn.question}")
                appendLine("Assistant: ${turn.answerMarkdown.take(MAX_HISTORY_TURN_CHARS)}")
            }
        }.trim()

        val turnId = "portfolio_turn_${++nextFollowUpTurnSeq}"
        val pendingTurn = AiFollowUpTurn(
            id = turnId,
            question = question,
            isStreaming = true
        )
        analyticsTracker.track(
            AnalyticsEvent.AiFollowUpSent(source = AnalyticsEvent.AiFollowUpSent.SOURCE_PORTFOLIO)
        )
        _aiPortfolioFollowUps.update { current ->
            val last = current.lastOrNull()
            if (last != null && last.errorMessage != null && last.question == question) {
                current.dropLast(1) + pendingTurn
            } else {
                current + pendingTurn
            }
        }

        val targetHistoryId = _selectedPortfolioHistoryId.value
        portfolioFollowUpJob?.cancel()
        portfolioFollowUpJob = viewModelScope.launch {
            try {
                val historicalSummaries = runCatching {
                    aiHistoryRepository.buildPortfolioHistoricalSummary(maxEntries = MAX_HISTORICAL_PORTFOLIO_ANALYSES)
                }.getOrDefault(emptyList())
                val request = buildPortfolioAnalysisRequest(
                    content = content,
                    historicalSummaries = historicalSummaries,
                    followUpQuestion = question,
                    conversationHistory = conversationHistory
                )
                var finalAnswer: AiFollowUpAnswer? = null
                aiAnalyzer.askPortfolioFollowUpStream(request).collect { event ->
                    when (event) {
                        is AiAnalysisStreamEvent.Partial -> {
                            updatePortfolioFollowUpTurn(turnId) { turn ->
                                turn.copy(
                                    answerMarkdown = event.partialData.markdown,
                                    suggestedQuestions = event.partialData.suggestedQuestions,
                                    isStreaming = true,
                                    errorMessage = null
                                )
                            }
                        }
                        is AiAnalysisStreamEvent.Completed -> {
                            finalAnswer = event.data
                        }
                    }
                }
                val answer = finalAnswer ?: throw IllegalStateException(
                    if (isPortuguese) {
                        "Não foi possível responder sua pergunta agora."
                    } else {
                        "Unable to answer your question right now."
                    }
                )
                updatePortfolioFollowUpTurn(turnId) { turn ->
                    turn.copy(
                        answerMarkdown = answer.markdown,
                        suggestedQuestions = answer.suggestedQuestions,
                        isStreaming = false,
                        errorMessage = null
                    )
                }
                persistPortfolioFollowUpsIfBound(targetHistoryId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val message = e.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: if (isPortuguese) {
                        "Não foi possível responder sua pergunta agora."
                    } else {
                        "Unable to answer your question right now."
                    }
                updatePortfolioFollowUpTurn(turnId) { turn ->
                    turn.copy(
                        isStreaming = false,
                        errorMessage = message
                    )
                }
            }
        }
    }

    private fun restorePortfolioFollowUps(turns: List<AiFollowUpTurn>) {
        val maxExistingSeq = turns.maxOfOrNull { turn ->
            turn.id.substringAfterLast('_').toIntOrNull() ?: 0
        } ?: 0
        nextFollowUpTurnSeq = maxOf(nextFollowUpTurnSeq, maxExistingSeq, turns.size)
        _aiPortfolioFollowUps.value = turns
    }

    private suspend fun persistPortfolioFollowUpsIfBound(historyId: Long?) {
        if (historyId == null || _selectedPortfolioHistoryId.value != historyId) return
        val completedTurns = _aiPortfolioFollowUps.value
            .filter { !it.isStreaming && it.errorMessage == null && it.answerMarkdown.isNotBlank() }
        runCatching {
            aiHistoryRepository.updatePortfolioFollowUps(historyId, completedTurns)
        }
    }

    private fun updatePortfolioFollowUpTurn(
        turnId: String,
        transform: (AiFollowUpTurn) -> AiFollowUpTurn
    ) {
        _aiPortfolioFollowUps.update { list ->
            list.map { turn -> if (turn.id == turnId) transform(turn) else turn }
        }
    }

    override fun onCleared() {
        super.onCleared()
        portfolioAiJob?.cancel()
        portfolioFollowUpJob?.cancel()
        quotesJob?.cancel()
        evolutionJob?.cancel()
        autoDismissSuccessJob?.cancel()
    }

    private fun refreshMarketQuotes(coinIds: List<String>, showRefreshingIndicator: Boolean) {
        quotesJob?.cancel()
        quotesJob = viewModelScope.launch {
            if (showRefreshingIndicator) {
                _isRefreshing.value = true
            }
            useCase.getMarketQuotes(coinIds)
                .onSuccess { fetched ->
                    if (fetched.isNotEmpty()) {
                        val fetchedIcons = fetched.values
                            .mapNotNull { quote ->
                                val sym = quote.symbol.trim().uppercase(Locale.US)
                                val url = quote.imageUrl.trim()
                                if (sym.isNotEmpty() && url.isNotEmpty()) sym to url else null
                            }
                            .toMap()
                        if (fetchedIcons.isNotEmpty()) {
                            _coinIconsBySymbol.update { it + fetchedIcons }
                        }
                        val nowMillis = System.currentTimeMillis()
                        fetched.forEach { (coinId, quote) ->
                            val sparklineSeries = quote.toSparklineSeries(fallbackNowMillis = nowMillis)
                            if (sparklineSeries.isNotEmpty()) {
                                chartSeriesCache[coinId.trim().lowercase() to SPARKLINE_BUCKET_DAYS] = sparklineSeries
                            }
                        }
                    }
                    val previousQuotes = _quotes.value
                    val updatedQuotes = previousQuotes + fetched
                    val quotesChanged = updatedQuotes != previousQuotes
                    if (quotesChanged) {
                        _quotes.value = updatedQuotes
                    }
                    lastFetchedCoinIds = lastFetchedCoinIds + coinIds.toSet()
                    _isOfflineFallback.value = false
                    if (quotesChanged) {
                        if (_activeTab.value == PortfolioSubTab.EVOLUTION) {
                            rebuildEvolutionFromCacheIfReady()
                        } else {
                            evolutionDirty = true
                        }
                    }
                }
                .onFailure {
                    _isOfflineFallback.value = true
                }
            _isRefreshing.value = false
        }
    }

    /**
     * Canonicalizes fetch buckets to at most 2 granularities per coin:
     * - 7 days (served directly from batch `/coins/markets?sparkline=true` at 0 extra requests for 1D & 7D)
     * - 365 days (single Room-cached fetch reused across 30D, 90D, and ALL)
     */
    private fun resolveFetchDaysForPeriod(
        records: List<PortfolioTransactionRecord>,
        period: PortfolioEvolutionPeriod
    ): Int {
        return when (period) {
            PortfolioEvolutionPeriod.DAY,
            PortfolioEvolutionPeriod.WEEK -> SPARKLINE_BUCKET_DAYS
            PortfolioEvolutionPeriod.MONTH,
            PortfolioEvolutionPeriod.THREE_MONTHS -> LONG_HISTORY_BUCKET_DAYS
            PortfolioEvolutionPeriod.ALL -> {
                val earliestTs = records.minOfOrNull { it.timestamp } ?: return LONG_HISTORY_BUCKET_DAYS
                val elapsedDays = ((System.currentTimeMillis() - earliestTs).coerceAtLeast(0L) / MILLIS_PER_DAY).toInt() + 1
                if (elapsedDays <= SPARKLINE_BUCKET_DAYS) {
                    SPARKLINE_BUCKET_DAYS
                } else {
                    LONG_HISTORY_BUCKET_DAYS
                }
            }
        }
    }

    /**
     * Returns only coins that actually affect the chart in [period] (non-zero balance at window start
     * or transacted during the window), ordered by estimated value descending so major holdings are
     * prioritized and long-tail dust doesn't exhaust CoinGecko's rate limit.
     */
    private fun resolveActiveEvolutionCoinIds(
        records: List<PortfolioTransactionRecord>,
        period: PortfolioEvolutionPeriod,
        quotes: Map<String, PortfolioMarketQuote>,
        nowMillis: Long = System.currentTimeMillis()
    ): List<String> {
        if (records.isEmpty()) return emptyList()

        val chronological = records.sortedWith(
            compareBy<PortfolioTransactionRecord> { it.timestamp }.thenBy { it.id }
        )
        val startMillis = if (period == PortfolioEvolutionPeriod.ALL) {
            0L
        } else {
            (nowMillis - period.days.toLong() * MILLIS_PER_DAY).coerceAtLeast(0L)
        }

        val qtyBeforeStart = mutableMapOf<String, Double>()
        val qtyAtEnd = mutableMapOf<String, Double>()
        val lastPriceByCoin = mutableMapOf<String, Double>()
        val transactedInPeriod = mutableSetOf<String>()

        chronological.forEach { tx ->
            val coinId = tx.coinId.trim().lowercase()
            if (coinId.isEmpty()) return@forEach

            val delta = when (tx.type) {
                PortfolioTransactionType.BUY,
                PortfolioTransactionType.TRANSFER_IN -> tx.quantity.coerceAtLeast(0.0)
                PortfolioTransactionType.SELL,
                PortfolioTransactionType.TRANSFER_OUT -> -tx.quantity.coerceAtLeast(0.0)
            }
            if (tx.unitPrice > 0.0) {
                lastPriceByCoin[coinId] = tx.unitPrice
            }
            val updatedEnd = ((qtyAtEnd[coinId] ?: 0.0) + delta).coerceAtLeast(0.0)
            qtyAtEnd[coinId] = if (updatedEnd <= EVOLUTION_QTY_EPSILON) 0.0 else updatedEnd

            if (tx.timestamp < startMillis) {
                qtyBeforeStart[coinId] = qtyAtEnd[coinId] ?: 0.0
            } else {
                transactedInPeriod.add(coinId)
            }
        }

        val activeCoins = linkedSetOf<String>()
        qtyBeforeStart.forEach { (coinId, qty) ->
            if (qty > EVOLUTION_QTY_EPSILON) activeCoins.add(coinId)
        }
        activeCoins.addAll(transactedInPeriod)

        return activeCoins
            .sortedByDescending { coinId ->
                val price = quotes[coinId]?.currentPrice ?: lastPriceByCoin[coinId] ?: 0.0
                val peakQty = maxOf(qtyAtEnd[coinId] ?: 0.0, qtyBeforeStart[coinId] ?: 0.0)
                peakQty * price
            }
    }

    private fun seedSparklinesFromQuotes(coinIds: List<String>) {
        val currentQuotes = _quotes.value
        if (currentQuotes.isEmpty()) return
        val nowMillis = System.currentTimeMillis()
        coinIds.forEach { coinId ->
            if ((coinId to SPARKLINE_BUCKET_DAYS) !in chartSeriesCache) {
                val sparkline = currentQuotes[coinId]?.toSparklineSeries(fallbackNowMillis = nowMillis).orEmpty()
                if (sparkline.isNotEmpty()) {
                    chartSeriesCache[coinId to SPARKLINE_BUCKET_DAYS] = sparkline
                }
            }
        }
    }

    private fun cachedSeriesForCoins(
        coinIds: List<String>,
        fetchDays: Int,
        allowWiderFallback: Boolean = false
    ): Map<String, List<Pair<Long, Double>>> {
        val result = linkedMapOf<String, List<Pair<Long, Double>>>()
        coinIds.forEach { coinId ->
            val exact = chartSeriesCache[coinId to fetchDays]
            val series = when {
                exact != null && exact.isNotEmpty() -> exact
                allowWiderFallback && fetchDays < LONG_HISTORY_BUCKET_DAYS -> {
                    chartSeriesCache[coinId to LONG_HISTORY_BUCKET_DAYS]?.takeIf { it.isNotEmpty() }
                }
                else -> null
            }
            if (series != null) {
                result[coinId] = series
            }
        }
        return result
    }

    private fun ensureEvolutionChart(
        records: List<PortfolioTransactionRecord>,
        period: PortfolioEvolutionPeriod,
        forceRefresh: Boolean
    ) {
        if (records.isEmpty()) return

        val fetchDays = resolveFetchDaysForPeriod(records, period)
        val activeCoinIds = resolveActiveEvolutionCoinIds(records, period, _quotes.value)
        if (activeCoinIds.isEmpty()) {
            evolutionDirty = false
            _evolutionState.value = PortfolioEvolutionState.Ready(
                buildEvolutionChartForActiveCurrency(
                    records = records,
                    series = emptyMap(),
                    period = period
                )
            )
            return
        }

        if (fetchDays <= SPARKLINE_BUCKET_DAYS) {
            seedSparklinesFromQuotes(activeCoinIds)
        }

        val networkCandidateCoinIds = activeCoinIds.take(MAX_EVOLUTION_CHART_COINS)
        val missingCoinIds = if (forceRefresh) {
            networkCandidateCoinIds
        } else {
            networkCandidateCoinIds.filter { (it to fetchDays) !in chartSeriesCache }
        }

        if (missingCoinIds.isEmpty()) {
            val cachedSeries = cachedSeriesForCoins(activeCoinIds, fetchDays, allowWiderFallback = true)
            evolutionDirty = false
            _evolutionState.value = PortfolioEvolutionState.Ready(
                buildEvolutionChartForActiveCurrency(
                    records = records,
                    series = cachedSeries,
                    period = period
                )
            )
            return
        }

        val fetchKey = Triple(period, fetchDays, missingCoinIds)
        if (!forceRefresh && evolutionJob?.isActive == true && activeEvolutionFetchKey == fetchKey) {
            return
        }

        evolutionJob?.cancel()
        activeEvolutionFetchKey = fetchKey
        evolutionJob = viewModelScope.launch {
            try {
                _evolutionState.value = PortfolioEvolutionState.Loading

                // For 1D/7D, if batch quotes (with sparkline_in_7d) are currently loading,
                // wait briefly for them to populate the 7d sparkline cache before firing /market_chart.
                if (fetchDays <= SPARKLINE_BUCKET_DAYS && quotesJob?.isActive == true) {
                    quotesJob?.join()
                    seedSparklinesFromQuotes(activeCoinIds)
                }

                val remainingMissing = if (forceRefresh) {
                    if (fetchDays <= SPARKLINE_BUCKET_DAYS) {
                        networkCandidateCoinIds.filter { (it to SPARKLINE_BUCKET_DAYS) !in chartSeriesCache }
                    } else {
                        networkCandidateCoinIds
                    }
                } else {
                    networkCandidateCoinIds.filter { (it to fetchDays) !in chartSeriesCache }
                }

                if (remainingMissing.isEmpty()) {
                    val latestRecords = _transactions.value.orEmpty()
                    if (latestRecords.isNotEmpty()) {
                        val combinedSeries = cachedSeriesForCoins(activeCoinIds, fetchDays, allowWiderFallback = true)
                        evolutionDirty = false
                        _evolutionState.value = PortfolioEvolutionState.Ready(
                            buildEvolutionChartForActiveCurrency(
                                records = latestRecords,
                                series = combinedSeries,
                                period = period
                            )
                        )
                    }
                    return@launch
                }

                useCase.getCoinsMarketCharts(remainingMissing, fetchDays)
                    .onSuccess { fetchedMap ->
                        fetchedMap.forEach { (coinId, series) ->
                            chartSeriesCache[coinId to fetchDays] = series
                        }
                        val combinedSeries = cachedSeriesForCoins(activeCoinIds, fetchDays, allowWiderFallback = true)
                        val latestRecords = _transactions.value.orEmpty()
                        if (latestRecords.isNotEmpty()) {
                            evolutionDirty = false
                            _evolutionState.value = PortfolioEvolutionState.Ready(
                                buildEvolutionChartForActiveCurrency(
                                    records = latestRecords,
                                    series = combinedSeries,
                                    period = period
                                )
                            )
                        }
                    }
                    .onFailure {
                        val cachedAny = cachedSeriesForCoins(activeCoinIds, fetchDays, allowWiderFallback = true)
                        if (cachedAny.isNotEmpty()) {
                            evolutionDirty = false
                            _evolutionState.value = PortfolioEvolutionState.Ready(
                                buildEvolutionChartForActiveCurrency(
                                    records = _transactions.value.orEmpty(),
                                    series = cachedAny,
                                    period = period
                                )
                            )
                        } else {
                            _evolutionState.value = PortfolioEvolutionState.Error
                        }
                    }
            } finally {
                if (activeEvolutionFetchKey == fetchKey) {
                    activeEvolutionFetchKey = null
                }
            }
        }
    }

    private fun rebuildEvolutionFromCacheIfReady() {
        val records = _transactions.value.orEmpty()
        if (records.isEmpty()) return
        if (_evolutionState.value !is PortfolioEvolutionState.Ready) return
        val period = _selectedEvolutionPeriod.value
        val fetchDays = resolveFetchDaysForPeriod(records, period)
        val activeCoinIds = resolveActiveEvolutionCoinIds(records, period, _quotes.value)
        if (fetchDays <= SPARKLINE_BUCKET_DAYS) {
            seedSparklinesFromQuotes(activeCoinIds)
        }
        val cachedSeries = cachedSeriesForCoins(activeCoinIds, fetchDays, allowWiderFallback = true)
        if (cachedSeries.isNotEmpty() || activeCoinIds.isEmpty()) {
            evolutionDirty = false
            _evolutionState.value = PortfolioEvolutionState.Ready(
                buildEvolutionChartForActiveCurrency(
                    records = records,
                    series = cachedSeries,
                    period = period
                )
            )
        }
    }

    private fun buildEvolutionChartForActiveCurrency(
        records: List<PortfolioTransactionRecord>,
        series: Map<String, List<Pair<Long, Double>>>,
        period: PortfolioEvolutionPeriod
    ): PortfolioEvolutionVO {
        val vsCurrency = activeVsCurrency.value
        return useCase.buildEvolutionChart(
            transactions = records,
            priceSeriesByCoin = series,
            quotes = _quotes.value,
            period = period,
            locale = localeForVsCurrency(vsCurrency, defaultContentLocale()),
            targetVsCurrency = vsCurrency,
            usdToBrlRate = _usdToBrlRate.value
        )
    }

    private fun openNewTransaction(
        prefilledCoin: SelectableCoinVO?,
        lockCoin: Boolean
    ) {
        autoDismissSuccessJob?.cancel()
        val currentPrice = prefilledCoin?.currentPrice
            ?: prefilledCoin?.id?.let { _quotes.value[it.lowercase()]?.currentPrice }
        val resolvedCoin = prefilledCoin?.copy(currentPrice = currentPrice)

        _editorState.value = TransactionEditorState(
            isOpen = true,
            step = if (resolvedCoin == null) {
                TransactionEditorStep.SELECT_COIN
            } else {
                TransactionEditorStep.AMOUNT_DETAILS
            },
            editingTransactionId = null,
            isCoinLocked = lockCoin,
            selectedCoin = resolvedCoin,
            type = PortfolioTransactionType.BUY,
            amountInputMode = TransactionAmountMode.QUANTITY,
            quantityInput = "",
            totalAmountInput = "",
            unitPriceInput = currentPrice?.let(::formatInputNumber).orEmpty(),
            timestamp = System.currentTimeMillis(),
            noteInput = "",
            availableSellQuantity = resolvedCoin?.let { availableQuantityForCoin(it.id, null) } ?: 0.0,
            savedSummary = null
        )

        if (!lockCoin) {
            loadTopCoinsIfNeeded()
        }
        if (resolvedCoin != null && resolvedCoin.currentPrice == null) {
            fetchSelectedCoinPrice(resolvedCoin)
        }
    }

    private fun openEditTransaction(transaction: PortfolioTransactionVO) {
        autoDismissSuccessJob?.cancel()
        val quote = _quotes.value[transaction.coinId.lowercase()]
        val selectedCoin = SelectableCoinVO(
            id = transaction.coinId,
            symbol = transaction.coinSymbol,
            name = transaction.coinName,
            imageUrl = transaction.coinImageUrl,
            currentPrice = quote?.currentPrice
        )
        _editorState.value = TransactionEditorState(
            isOpen = true,
            step = TransactionEditorStep.AMOUNT_DETAILS,
            editingTransactionId = transaction.id,
            isCoinLocked = true,
            selectedCoin = selectedCoin,
            type = transaction.type,
            amountInputMode = TransactionAmountMode.QUANTITY,
            quantityInput = formatInputNumber(transaction.quantity),
            totalAmountInput = formatTotalInputNumber(transaction.totalValue),
            unitPriceInput = formatInputNumber(transaction.unitPrice),
            timestamp = transaction.timestamp,
            noteInput = transaction.note,
            availableSellQuantity = availableQuantityForCoin(transaction.coinId, transaction.id),
            savedSummary = null
        )

        if (quote == null) {
            fetchSelectedCoinPrice(selectedCoin)
        }
    }

    private fun toggleAmountInputMode() {
        _editorState.update { current ->
            val unitPrice = parseFlexibleDouble(current.unitPriceInput)
            when (current.amountInputMode) {
                TransactionAmountMode.QUANTITY -> {
                    val qty = parseFlexibleDouble(current.quantityInput)
                    val convertedTotal = if (qty != null && qty > 0.0 && unitPrice != null && unitPrice > 0.0) {
                        formatTotalInputNumber(qty * unitPrice)
                    } else {
                        current.totalAmountInput
                    }
                    current.copy(
                        amountInputMode = TransactionAmountMode.TOTAL,
                        totalAmountInput = convertedTotal,
                        validationError = null
                    )
                }
                TransactionAmountMode.TOTAL -> {
                    val total = parseFlexibleDouble(current.totalAmountInput)
                    val convertedQty = if (total != null && total > 0.0 && unitPrice != null && unitPrice > 0.0) {
                        formatCryptoInputNumber(total / unitPrice)
                    } else {
                        current.quantityInput
                    }
                    current.copy(
                        amountInputMode = TransactionAmountMode.QUANTITY,
                        quantityInput = convertedQty,
                        validationError = null
                    )
                }
            }
        }
    }

    private fun onSelectEditorCoin(coin: SelectableCoinVO) {
        val cachedPrice = coin.currentPrice ?: _quotes.value[coin.id.lowercase()]?.currentPrice
        val updatedCoin = coin.copy(currentPrice = cachedPrice)
        _editorState.update { current ->
            current.copy(
                step = TransactionEditorStep.AMOUNT_DETAILS,
                selectedCoin = updatedCoin,
                unitPriceInput = if (current.unitPriceInput.isBlank() && cachedPrice != null) {
                    formatInputNumber(cachedPrice)
                } else {
                    current.unitPriceInput
                },
                validationError = null,
                availableSellQuantity = availableQuantityForCoin(
                    coinId = updatedCoin.id,
                    excludingTransactionId = current.editingTransactionId
                )
            )
        }
        if (cachedPrice == null) {
            fetchSelectedCoinPrice(updatedCoin)
        }
    }

    private fun fetchSelectedCoinPrice(coin: SelectableCoinVO) {
        viewModelScope.launch {
            _editorState.update { it.copy(isFetchingPrice = true) }
            useCase.getMarketQuotes(listOf(coin.id))
                .onSuccess { quotesMap ->
                    _quotes.update { it + quotesMap }
                    val fetched = quotesMap[coin.id.lowercase()]
                    _editorState.update { current ->
                        if (current.selectedCoin?.id == coin.id) {
                            val updatedCoin = current.selectedCoin.copy(
                                currentPrice = fetched?.currentPrice ?: current.selectedCoin.currentPrice,
                                imageUrl = fetched?.imageUrl?.takeIf { it.isNotBlank() }
                                    ?: current.selectedCoin.imageUrl
                            )
                            current.copy(
                                selectedCoin = updatedCoin,
                                unitPriceInput = if (current.unitPriceInput.isBlank() && fetched != null) {
                                    formatInputNumber(fetched.currentPrice)
                                } else {
                                    current.unitPriceInput
                                },
                                isFetchingPrice = false
                            )
                        } else {
                            current.copy(isFetchingPrice = false)
                        }
                    }
                }
                .onFailure {
                    _editorState.update { it.copy(isFetchingPrice = false) }
                }
        }
    }

    private fun applyCurrentMarketPrice() {
        val coin = _editorState.value.selectedCoin ?: return
        val cached = coin.currentPrice ?: _quotes.value[coin.id.lowercase()]?.currentPrice
        if (cached != null) {
            _editorState.update {
                it.copy(
                    unitPriceInput = formatInputNumber(cached),
                    validationError = null
                )
            }
            return
        }

        viewModelScope.launch {
            _editorState.update { it.copy(isFetchingPrice = true) }
            useCase.getMarketQuotes(listOf(coin.id))
                .onSuccess { quotesMap ->
                    _quotes.update { it + quotesMap }
                    val price = quotesMap[coin.id.lowercase()]?.currentPrice
                    _editorState.update { current ->
                        current.copy(
                            selectedCoin = current.selectedCoin?.copy(currentPrice = price),
                            unitPriceInput = price?.let(::formatInputNumber) ?: current.unitPriceInput,
                            isFetchingPrice = false
                        )
                    }
                }
                .onFailure {
                    _editorState.update {
                        it.copy(
                            isFetchingPrice = false,
                            validationError = if (isPortuguese) {
                                "Não foi possível obter a cotação atual."
                            } else {
                                "Unable to fetch the current quote."
                            }
                        )
                    }
                }
        }
    }

    private fun loadTopCoinsIfNeeded() {
        if (_coinPickerState.value.topCoins.isNotEmpty()) return
        viewModelScope.launch {
            _coinPickerState.update { it.copy(isLoading = true, errorMessage = null) }
            useCase.getTopSelectableCoins()
                .onSuccess { list ->
                    _coinPickerState.update {
                        it.copy(
                            topCoins = list,
                            isLoading = false,
                            errorMessage = null
                        )
                    }
                }
                .onFailure {
                    _coinPickerState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = if (isPortuguese) {
                                "Não foi possível carregar a lista de moedas."
                            } else {
                                "Unable to load cryptocurrency list."
                            }
                        )
                    }
                }
        }
    }

    private fun onCoinSearchQueryChanged(query: String) {
        _coinPickerState.update {
            it.copy(query = query, errorMessage = null)
        }
        pickerSearchJob?.cancel()
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            _coinPickerState.update { it.copy(searchResults = emptyList(), isLoading = false) }
            loadTopCoinsIfNeeded()
            return
        }

        pickerSearchJob = viewModelScope.launch {
            delay(350)
            _coinPickerState.update { it.copy(isLoading = true, errorMessage = null) }
            useCase.searchSelectableCoins(trimmed)
                .onSuccess { results ->
                    _coinPickerState.update {
                        it.copy(
                            searchResults = results,
                            isLoading = false,
                            errorMessage = null
                        )
                    }
                }
                .onFailure {
                    _coinPickerState.update {
                        it.copy(
                            searchResults = emptyList(),
                            isLoading = false,
                            errorMessage = if (isPortuguese) {
                                "Erro ao buscar moedas. Verifique sua conexão."
                            } else {
                                "Error searching coins. Check your connection."
                            }
                        )
                    }
                }
        }
    }

    private fun refreshAvailableSellQuantity() {
        val state = _editorState.value
        val coin = state.selectedCoin ?: return
        _editorState.update {
            it.copy(
                availableSellQuantity = availableQuantityForCoin(coin.id, state.editingTransactionId)
            )
        }
    }

    private fun availableQuantityForCoin(
        coinId: String,
        excludingTransactionId: Long?
    ): Double = useCase.availableQuantityForCoin(
        transactions = _transactions.value.orEmpty(),
        coinId = coinId,
        excludingTransactionId = excludingTransactionId
    )

    private fun saveTransaction() {
        val state = _editorState.value
        if (state.isSaving || state.step == TransactionEditorStep.SUCCESS) return

        val coin = state.selectedCoin
        if (coin == null) {
            _editorState.update {
                it.copy(
                    validationError = if (isPortuguese) {
                        "Selecione uma criptomoeda."
                    } else {
                        "Select a cryptocurrency."
                    }
                )
            }
            return
        }

        val unitPrice = parseFlexibleDouble(state.unitPriceInput)
        val quantity = when (state.amountInputMode) {
            TransactionAmountMode.QUANTITY -> {
                val parsedQty = parseFlexibleDouble(state.quantityInput)
                if (parsedQty == null || parsedQty <= 0.0) {
                    _editorState.update {
                        it.copy(
                            validationError = if (isPortuguese) {
                                "Informe uma quantidade válida maior que zero."
                            } else {
                                "Enter a valid quantity greater than zero."
                            }
                        )
                    }
                    return
                }
                val allowsZeroPrice = state.type.isTransfer
                val invalidUnitPrice = unitPrice == null ||
                    if (allowsZeroPrice) unitPrice < 0.0 else unitPrice <= 0.0
                if (invalidUnitPrice) {
                    _editorState.update {
                        it.copy(
                            validationError = if (isPortuguese) {
                                "Informe um preço unitário válido maior que zero."
                            } else {
                                "Enter a valid unit price greater than zero."
                            }
                        )
                    }
                    return
                }
                parsedQty
            }
            TransactionAmountMode.TOTAL -> {
                val parsedTotal = parseFlexibleDouble(state.totalAmountInput)
                if (parsedTotal == null || parsedTotal <= 0.0) {
                    _editorState.update {
                        it.copy(
                            validationError = if (isPortuguese) {
                                "Informe um valor total válido maior que zero."
                            } else {
                                "Enter a valid total amount greater than zero."
                            }
                        )
                    }
                    return
                }
                if (unitPrice == null || unitPrice <= 0.0) {
                    _editorState.update {
                        it.copy(
                            validationError = if (isPortuguese) {
                                "Informe um preço unitário válido maior que zero."
                            } else {
                                "Enter a valid unit price greater than zero."
                            }
                        )
                    }
                    return
                }
                val computedQty = parsedTotal / unitPrice
                if (!computedQty.isFinite() || computedQty <= 0.0) {
                    _editorState.update {
                        it.copy(
                            validationError = if (isPortuguese) {
                                "Informe uma quantidade válida maior que zero."
                            } else {
                                "Enter a valid quantity greater than zero."
                            }
                        )
                    }
                    return
                }
                computedQty
            }
        }

        val candidate = PortfolioTransactionRecord(
            id = state.editingTransactionId ?: 0L,
            coinId = coin.id,
            coinSymbol = coin.symbol,
            coinName = coin.name,
            coinImageUrl = coin.imageUrl,
            type = state.type,
            quantity = quantity,
            unitPrice = unitPrice ?: 0.0,
            timestamp = state.timestamp,
            note = state.noteInput.trim(),
            vsCurrency = activeVsCurrency.value.lowercase(Locale.US)
        )

        val currentRecords = _transactions.value.orEmpty()
        val isTimelineValid = useCase.canApplyTimelineMutation(
            transactions = currentRecords,
            coinId = coin.id,
            candidateTransaction = candidate,
            excludingTransactionId = state.editingTransactionId
        )

        if (!isTimelineValid) {
            val available = availableQuantityForCoin(coin.id, state.editingTransactionId)
            _editorState.update {
                it.copy(
                    validationError = when (state.type) {
                        PortfolioTransactionType.SELL -> if (isPortuguese) {
                            "Saldo insuficiente para venda. Disponível: ${available.formatCryptoQuantity()} ${coin.symbol}."
                        } else {
                            "Insufficient balance to sell. Available: ${available.formatCryptoQuantity()} ${coin.symbol}."
                        }
                        PortfolioTransactionType.TRANSFER_OUT -> if (isPortuguese) {
                            "Saldo insuficiente para transferência de saída. Disponível: ${available.formatCryptoQuantity()} ${coin.symbol}."
                        } else {
                            "Insufficient balance to transfer out. Available: ${available.formatCryptoQuantity()} ${coin.symbol}."
                        }
                        else -> if (isPortuguese) {
                            "A alteração deixaria uma venda ou saída posterior sem saldo suficiente."
                        } else {
                            "This change would leave a later sell or transfer out without sufficient balance."
                        }
                    }
                )
            }
            return
        }

        viewModelScope.launch {
            _editorState.update { it.copy(isSaving = true, validationError = null) }
            try {
                val isCreate = state.editingTransactionId == null
                if (isCreate) {
                    useCase.insertTransaction(candidate)
                } else {
                    useCase.updateTransaction(candidate)
                }
                analyticsTracker.track(
                    AnalyticsEvent.PortfolioTransactionSaved(
                        txType = state.type.name.lowercase(Locale.ROOT),
                        mode = if (isCreate) {
                            AnalyticsEvent.PortfolioTransactionSaved.MODE_CREATE
                        } else {
                            AnalyticsEvent.PortfolioTransactionSaved.MODE_EDIT
                        },
                        coinId = coin.id
                    )
                )
                _editorState.update {
                    it.copy(
                        isSaving = false,
                        step = TransactionEditorStep.SUCCESS,
                        validationError = null,
                        savedSummary = SavedTransactionSummary(
                            coinSymbol = coin.symbol,
                            coinName = coin.name,
                            coinImageUrl = coin.imageUrl,
                            type = state.type,
                            quantity = quantity,
                            totalValue = quantity * (unitPrice ?: 0.0),
                            isEdit = state.editingTransactionId != null
                        )
                    )
                }
                autoDismissSuccessJob?.cancel()
                autoDismissSuccessJob = viewModelScope.launch {
                    delay(SUCCESS_AUTO_DISMISS_FALLBACK_MS)
                    _editorState.value = TransactionEditorState()
                }
            } catch (e: Exception) {
                _editorState.update {
                    it.copy(
                        isSaving = false,
                        validationError = if (isPortuguese) {
                            "Não foi possível salvar a operação localmente."
                        } else {
                            "Unable to save transaction locally."
                        }
                    )
                }
            }
        }
    }

    private fun confirmDeleteTransaction() {
        val pending = _pendingDeleteTransaction.value ?: return
        val currentRecords = _transactions.value.orEmpty()
        val isTimelineValid = useCase.canApplyTimelineMutation(
            transactions = currentRecords,
            coinId = pending.coinId,
            candidateTransaction = null,
            excludingTransactionId = pending.id
        )

        if (!isTimelineValid) {
            _pendingDeleteTransaction.value = null
            _deleteErrorMessage.value = if (isPortuguese) {
                "Não é possível excluir esta operação porque há vendas ou saídas posteriores de ${pending.coinSymbol} que dependem desse saldo."
            } else {
                "Cannot delete this transaction because later ${pending.coinSymbol} sells or transfers out depend on this balance."
            }
            return
        }

        viewModelScope.launch {
            useCase.deleteTransaction(pending.id)
            analyticsTracker.track(
                AnalyticsEvent.PortfolioTransactionDeleted(coinId = pending.coinId)
            )
            _pendingDeleteTransaction.value = null
        }
    }

    companion object {
        private const val SPARKLINE_BUCKET_DAYS = 7
        private const val LONG_HISTORY_BUCKET_DAYS = 365
        private const val MAX_EVOLUTION_CHART_COINS = 8
        private const val MILLIS_PER_DAY = 86_400_000L
        private const val EVOLUTION_QTY_EPSILON = 1e-10
        private const val MAX_RECENT_PORTFOLIO_TRANSACTIONS = 6
        private const val MAX_HISTORICAL_PORTFOLIO_ANALYSES = 6
        private const val MAX_HISTORY_REPORT_CHARS = 1800
        private const val MAX_HISTORY_TURN_CHARS = 700
        private const val MAX_HISTORY_TURNS = 4
        internal const val SUCCESS_UI_DISPLAY_MS = 3_000L
        private const val SUCCESS_AUTO_DISMISS_FALLBACK_MS = 3_400L

        fun parseFlexibleDouble(raw: String): Double? {
            val cleaned = raw.trim().replace(" ", "")
            if (cleaned.isEmpty()) return null

            val lastComma = cleaned.lastIndexOf(',')
            val lastDot = cleaned.lastIndexOf('.')

            val normalized = when {
                lastComma >= 0 && lastDot >= 0 -> {
                    if (lastComma > lastDot) {
                        cleaned.replace(".", "").replace(",", ".")
                    } else {
                        cleaned.replace(",", "")
                    }
                }
                lastComma >= 0 -> cleaned.replace(",", ".")
                else -> cleaned
            }

            return normalized.toDoubleOrNull()?.takeIf { it.isFinite() }
        }

        fun formatInputNumber(value: Double): String {
            if (!value.isFinite() || value == 0.0) return "0"
            return BigDecimal.valueOf(value)
                .stripTrailingZeros()
                .toPlainString()
        }

        fun formatCryptoInputNumber(value: Double): String {
            if (!value.isFinite() || value <= 0.0) return "0"
            return BigDecimal.valueOf(value)
                .setScale(8, RoundingMode.HALF_UP)
                .stripTrailingZeros()
                .toPlainString()
        }

        fun formatTotalInputNumber(value: Double): String {
            if (!value.isFinite() || value <= 0.0) return "0"
            val scale = if (abs(value) >= 1.0) 2 else 4
            return BigDecimal.valueOf(value)
                .setScale(scale, RoundingMode.HALF_UP)
                .stripTrailingZeros()
                .toPlainString()
        }
    }
}
