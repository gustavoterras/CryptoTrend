package br.com.terras.app.coins.detail.presentation.whale

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import br.com.terras.app.coins.detail.domain.WhaleOrderBookAnalyzer
import br.com.terras.app.coins.detail.domain.model.CoinDetailPlatformVO
import br.com.terras.app.coins.detail.domain.model.OrderBookMultiplier
import br.com.terras.app.coins.detail.domain.model.OrderBookSnapshotVO
import br.com.terras.app.coins.detail.domain.model.OrderBookUiState
import br.com.terras.app.coins.detail.network.CoinbaseMarketTradesService
import br.com.terras.app.coins.detail.network.CoinbaseOrderBookService
import br.com.terras.app.coins.detail.network.LiveTradeFlowSnapshot
import br.com.terras.app.coins.detail.network.MarketTradesStreamEvent
import br.com.terras.app.coins.detail.network.NoOpCoinbaseMarketTradesService
import br.com.terras.app.coins.detail.network.OrderBookStreamEvent
import br.com.terras.app.coins.detail.network.TradeTapeFilter
import br.com.terras.app.common.ai.AiAnalysisHistoryRepository
import br.com.terras.app.common.ai.AiAnalysisStreamEvent
import br.com.terras.app.common.ai.AiAnalysisUiState
import br.com.terras.app.common.ai.AiWhaleAnalysisReport
import br.com.terras.app.common.ai.AiWhaleAnalysisRequest
import br.com.terras.app.common.ai.AiWhaleHistoryEntry
import br.com.terras.app.common.ai.CryptoAiAnalyzer
import br.com.terras.app.common.onchain.BlockchainNetwork
import br.com.terras.app.common.onchain.CoinPlatformContract
import br.com.terras.app.common.onchain.ExchangeFlowSummary
import br.com.terras.app.common.onchain.OrderBookWhaleWalls
import br.com.terras.app.common.onchain.WalletAddressValidator
import br.com.terras.app.common.onchain.WalletNetworkFamily
import br.com.terras.app.common.onchain.WalletValidationResult
import br.com.terras.app.common.onchain.WhaleAnalysisSnapshot
import br.com.terras.app.common.onchain.WhaleFlowCalculator
import br.com.terras.app.common.onchain.WhaleTransaction
import br.com.terras.app.common.onchain.WhaleWalletCategory
import br.com.terras.app.common.onchain.WhaleWalletWatchItem
import br.com.terras.app.common.onchain.WhaleWatchlistRecord
import br.com.terras.app.common.onchain.WhaleWatchlistRepository
import br.com.terras.app.onchain.model.KnownWhaleRegistry
import br.com.terras.app.onchain.repository.WhaleActivityRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import java.util.Locale
import javax.inject.Inject

enum class WhaleAnalysisTab {
    OVERVIEW,
    ORDER_BOOK
}

enum class OrderBookRefreshInterval(
    val seconds: Int,
    val throttleMillis: Long,
    val label: String
) {
    SECONDS_15(seconds = 15, throttleMillis = 15_000L, label = "15s"),
    SECONDS_10(seconds = 10, throttleMillis = 10_000L, label = "10s"),
    SECONDS_5(seconds = 5, throttleMillis = 5_000L, label = "5s"),
    SECONDS_3(seconds = 3, throttleMillis = 3_000L, label = "3s"),
    SECONDS_1(seconds = 1, throttleMillis = 1_000L, label = "1s")
}

data class WhaleAnalysisUiState(
    val coinId: String = "",
    val coinName: String = "",
    val coinSymbol: String = "",
    val spotPriceUsd: Double = 0.0,
    val spotPriceFormatted: String = "",
    val usdToLocalRate: Double = 1.0,
    val vsCurrency: String = "usd",
    val isExpanded: Boolean = false,
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val hasLoadedOnce: Boolean = false,
    val errorMessage: String? = null,
    val selectedTab: WhaleAnalysisTab = WhaleAnalysisTab.OVERVIEW,
    val supportedNetworks: List<BlockchainNetwork> = emptyList(),
    val failedNetworks: List<BlockchainNetwork> = emptyList(),
    val fromCache: Boolean = false,
    val fetchedAtMillis: Long? = null,
    val transactions: List<WhaleTransaction> = emptyList(),
    val exchangeFlow: ExchangeFlowSummary = ExchangeFlowSummary.EMPTY,
    val orderBookWalls: OrderBookWhaleWalls? = null,
    val isOrderBookWallsLoading: Boolean = false,
    val isOrderBookUnavailable: Boolean = false,
    val isOrderBookPaused: Boolean = false,
    val orderBookRefreshInterval: OrderBookRefreshInterval = OrderBookRefreshInterval.SECONDS_3,
    val tradeFlow: LiveTradeFlowSnapshot = LiveTradeFlowSnapshot.EMPTY,
    val tradeTapeFilter: TradeTapeFilter = TradeTapeFilter.ALL,
    val isTradeTapePaused: Boolean = false,
    val tradeFlowRefreshInterval: OrderBookRefreshInterval = OrderBookRefreshInterval.SECONDS_3,
    val isAiSheetVisible: Boolean = false,
    val aiState: AiAnalysisUiState<AiWhaleAnalysisReport> = AiAnalysisUiState.Idle,
    val aiHistory: List<AiWhaleHistoryEntry> = emptyList(),
    val selectedAiHistoryId: Long? = null
)

@HiltViewModel
class WhaleAnalysisViewModel @Inject constructor(
    private val whaleRepository: WhaleActivityRepository,
    private val watchlistRepository: WhaleWatchlistRepository,
    private val orderBookService: CoinbaseOrderBookService,
    private val aiAnalyzer: CryptoAiAnalyzer,
    private val aiHistoryRepository: AiAnalysisHistoryRepository,
    private val marketTradesService: CoinbaseMarketTradesService = NoOpCoinbaseMarketTradesService
) : ViewModel() {

    private val _uiState = MutableStateFlow(WhaleAnalysisUiState())
    val uiState: StateFlow<WhaleAnalysisUiState> = _uiState.asStateFlow()

    private var boundCoinId: String = ""
    private var currentPlatforms: List<CoinPlatformContract> = emptyList()
    private var rawSnapshot: WhaleAnalysisSnapshot? = null
    private var latestCustomRecords: List<WhaleWatchlistRecord> = emptyList()
    private var latestOrderBookSnapshot: OrderBookSnapshotVO? = null
    private var latestSpotPriceUsd: Double = 0.0
    private var latestSpotPriceFormatted: String = ""
    private var hasExternalOrderBookFeed: Boolean = false
    private var externalOrderBookManaged: Boolean = false
    private var lastOrderBookAppliedAtMillis: Long = 0L
    internal var clockMillis: () -> Long = { System.currentTimeMillis() }

    private var latestTradeFlowSnapshot: LiveTradeFlowSnapshot? = null
    private var lastTradeFlowAppliedAtMillis: Long = 0L
    private var isScreenForeground: Boolean = true
    private var loadJob: Job? = null
    private var aiHistoryJob: Job? = null
    private var internalOrderBookJob: Job? = null
    private var marketTradesJob: Job? = null
    private var aiAnalysisJob: Job? = null

    fun bindCoinContext(
        coinId: String,
        coinName: String,
        coinSymbol: String,
        spotPriceUsd: Double,
        spotPriceFormatted: String,
        platforms: List<CoinDetailPlatformVO>
    ) {
        val cleanCoinId = coinId.trim().lowercase(Locale.US)
        val cleanSymbol = coinSymbol.trim().uppercase(Locale.US)
        if (spotPriceUsd.isFinite() && spotPriceUsd > 0.0) {
            latestSpotPriceUsd = spotPriceUsd
        }
        if (spotPriceFormatted.isNotBlank()) {
            latestSpotPriceFormatted = spotPriceFormatted
        }

        val coinChanged = cleanCoinId != boundCoinId
        val mappedPlatforms = platforms.map {
            CoinPlatformContract(networkName = it.network, contractAddress = it.contractAddress)
        }
        val platformsChanged = coinChanged || mappedPlatforms != currentPlatforms
        currentPlatforms = mappedPlatforms

        if (coinChanged) {
            val wasExpanded = _uiState.value.isExpanded
            val targets = KnownWhaleRegistry.resolveTargets(
                coinId = cleanCoinId,
                coinSymbol = cleanSymbol,
                platforms = mappedPlatforms
            )
            val supported = targets.map { it.network }
            boundCoinId = cleanCoinId
            rawSnapshot = null
            latestOrderBookSnapshot = null
            latestTradeFlowSnapshot = null
            hasExternalOrderBookFeed = false
            externalOrderBookManaged = false
            lastOrderBookAppliedAtMillis = 0L
            lastTradeFlowAppliedAtMillis = 0L
            loadJob?.cancel()
            internalOrderBookJob?.cancel()
            internalOrderBookJob = null
            marketTradesJob?.cancel()
            marketTradesJob = null
            aiAnalysisJob?.cancel()

            _uiState.value = WhaleAnalysisUiState(
                coinId = cleanCoinId,
                coinName = coinName,
                coinSymbol = cleanSymbol,
                spotPriceUsd = spotPriceUsd,
                spotPriceFormatted = spotPriceFormatted,
                isExpanded = wasExpanded,
                supportedNetworks = supported
            )
            observeAiHistory(cleanCoinId)
            if (wasExpanded && isScreenForeground) {
                loadWhaleData(forceRefresh = false)
                ensureMarketTradesObservation()
            }
        } else {
            val current = _uiState.value
            val needsMetadataUpdate = current.coinName != coinName ||
                current.coinSymbol != cleanSymbol ||
                platformsChanged ||
                (current.spotPriceUsd <= 0.0 && spotPriceUsd > 0.0) ||
                (current.spotPriceFormatted.isBlank() && spotPriceFormatted.isNotBlank())
            if (needsMetadataUpdate) {
                val supported = if (platformsChanged) {
                    KnownWhaleRegistry.resolveTargets(
                        coinId = cleanCoinId,
                        coinSymbol = cleanSymbol,
                        platforms = mappedPlatforms
                    ).map { it.network }
                } else {
                    current.supportedNetworks
                }
                _uiState.update { state ->
                    state.copy(
                        coinName = coinName,
                        coinSymbol = cleanSymbol,
                        spotPriceUsd = if (spotPriceUsd > 0.0) spotPriceUsd else state.spotPriceUsd,
                        spotPriceFormatted = spotPriceFormatted.ifBlank { state.spotPriceFormatted },
                        supportedNetworks = supported
                    )
                }
                val updated = _uiState.value
                if (updated.isExpanded && isScreenForeground) {
                    if (!updated.hasLoadedOnce && !updated.isLoading) {
                        loadWhaleData(forceRefresh = false)
                    }
                    ensureMarketTradesObservation()
                }
            }
        }
    }

    fun updateExternalOrderBookState(orderBookState: OrderBookUiState) {
        externalOrderBookManaged = true
        when (orderBookState) {
            is OrderBookUiState.Visible -> {
                hasExternalOrderBookFeed = true
                internalOrderBookJob?.cancel()
                internalOrderBookJob = null
                applyOrderBookSnapshot(snapshot = orderBookState.snapshot, force = false)
            }
            is OrderBookUiState.Loading -> {
                hasExternalOrderBookFeed = true
                internalOrderBookJob?.cancel()
                internalOrderBookJob = null
                val current = _uiState.value
                val shouldShowLoading = current.orderBookWalls == null
                if (current.isOrderBookWallsLoading != shouldShowLoading || current.isOrderBookUnavailable) {
                    _uiState.update {
                        it.copy(
                            isOrderBookWallsLoading = shouldShowLoading,
                            isOrderBookUnavailable = false
                        )
                    }
                }
            }
            is OrderBookUiState.Collapsed -> {
                hasExternalOrderBookFeed = true
                internalOrderBookJob?.cancel()
                internalOrderBookJob = null
                val current = _uiState.value
                val shouldShowLoading = current.isExpanded && current.orderBookWalls == null
                if (current.isOrderBookUnavailable || current.isOrderBookWallsLoading != shouldShowLoading) {
                    _uiState.update {
                        it.copy(
                            isOrderBookWallsLoading = shouldShowLoading,
                            isOrderBookUnavailable = false
                        )
                    }
                }
            }
            is OrderBookUiState.Hidden -> {
                hasExternalOrderBookFeed = false
                internalOrderBookJob?.cancel()
                internalOrderBookJob = null
                val current = _uiState.value
                if (current.isOrderBookWallsLoading || !current.isOrderBookUnavailable || current.orderBookWalls != null) {
                    _uiState.update {
                        it.copy(
                            isOrderBookWallsLoading = false,
                            isOrderBookUnavailable = true,
                            orderBookWalls = null
                        )
                    }
                }
            }
        }
    }

    fun updateExternalOrderBookSnapshot(snapshot: OrderBookSnapshotVO?) {
        hasExternalOrderBookFeed = snapshot != null
        if (snapshot != null) {
            internalOrderBookJob?.cancel()
            internalOrderBookJob = null
            applyOrderBookSnapshot(snapshot = snapshot, force = false)
        } else if (_uiState.value.isExpanded && !externalOrderBookManaged) {
            ensureInternalOrderBookObservation()
        }
    }

    fun toggleOrderBookPaused() {
        val nextPaused = !_uiState.value.isOrderBookPaused
        _uiState.update { it.copy(isOrderBookPaused = nextPaused) }
        if (!nextPaused) {
            latestOrderBookSnapshot?.let { snap ->
                applyOrderBookSnapshot(snapshot = snap, force = true)
            }
        }
    }

    fun selectOrderBookRefreshInterval(interval: OrderBookRefreshInterval) {
        val wasPaused = _uiState.value.isOrderBookPaused
        _uiState.update {
            it.copy(
                orderBookRefreshInterval = interval,
                isOrderBookPaused = false
            )
        }
        latestOrderBookSnapshot?.let { snap ->
            val elapsed = clockMillis() - lastOrderBookAppliedAtMillis
            if (wasPaused || _uiState.value.orderBookWalls == null || elapsed >= interval.throttleMillis) {
                applyOrderBookSnapshot(snapshot = snap, force = true)
            }
        }
    }

    private fun applyOrderBookSnapshot(snapshot: OrderBookSnapshotVO, force: Boolean) {
        latestOrderBookSnapshot = snapshot
        val state = _uiState.value
        if (!force && state.isOrderBookPaused) return

        val now = clockMillis()
        val hasExisting = state.orderBookWalls != null
        if (!force && hasExisting && now - lastOrderBookAppliedAtMillis < state.orderBookRefreshInterval.throttleMillis) {
            return
        }
        lastOrderBookAppliedAtMillis = now
        val effectiveSpot = latestSpotPriceUsd.takeIf { it > 0.0 } ?: state.spotPriceUsd
        val walls = WhaleOrderBookAnalyzer.analyze(
            snapshot = snapshot,
            spotPriceUsd = effectiveSpot
        )
        _uiState.update {
            it.copy(
                orderBookWalls = walls,
                isOrderBookWallsLoading = false,
                isOrderBookUnavailable = false
            )
        }
    }

    fun toggleTradeTapePaused() {
        val nextPaused = !_uiState.value.isTradeTapePaused
        _uiState.update { state ->
            val latest = latestTradeFlowSnapshot
            if (!nextPaused && latest != null) {
                lastTradeFlowAppliedAtMillis = clockMillis()
                state.copy(isTradeTapePaused = false, tradeFlow = latest)
            } else {
                state.copy(isTradeTapePaused = nextPaused)
            }
        }
    }

    fun selectTradeFlowRefreshInterval(interval: OrderBookRefreshInterval) {
        val wasPaused = _uiState.value.isTradeTapePaused
        _uiState.update {
            it.copy(
                tradeFlowRefreshInterval = interval,
                isTradeTapePaused = false
            )
        }
        latestTradeFlowSnapshot?.let { snap ->
            val now = clockMillis()
            val elapsed = now - lastTradeFlowAppliedAtMillis
            if (wasPaused || _uiState.value.tradeFlow.cvdTimeline.isEmpty() || elapsed >= interval.throttleMillis) {
                lastTradeFlowAppliedAtMillis = now
                _uiState.update { it.copy(tradeFlow = snap) }
            }
        }
    }

    fun selectTradeTapeFilter(filter: TradeTapeFilter) {
        _uiState.update { it.copy(tradeTapeFilter = filter) }
    }

    fun toggleExpanded() {
        setExpanded(!_uiState.value.isExpanded)
    }

    fun setExpanded(expanded: Boolean) {
        if (_uiState.value.isExpanded == expanded) return
        _uiState.update { it.copy(isExpanded = expanded) }
        if (expanded) {
            if (!isScreenForeground) return
            if (!_uiState.value.hasLoadedOnce && !_uiState.value.isLoading) {
                loadWhaleData(forceRefresh = false)
            }
            if (!hasExternalOrderBookFeed && !externalOrderBookManaged) {
                ensureInternalOrderBookObservation()
            } else if (externalOrderBookManaged && hasExternalOrderBookFeed &&
                _uiState.value.orderBookWalls == null && !_uiState.value.isOrderBookUnavailable
            ) {
                _uiState.update { it.copy(isOrderBookWallsLoading = true) }
            }
            ensureMarketTradesObservation()
        } else {
            internalOrderBookJob?.cancel()
            internalOrderBookJob = null
            marketTradesJob?.cancel()
            marketTradesJob = null
        }
    }

    fun setScreenForeground(foreground: Boolean) {
        if (isScreenForeground == foreground) return
        isScreenForeground = foreground
        if (!foreground) {
            internalOrderBookJob?.cancel()
            internalOrderBookJob = null
            marketTradesJob?.cancel()
            marketTradesJob = null
            return
        }
        val current = _uiState.value
        if (current.isExpanded) {
            if (!current.hasLoadedOnce && !current.isLoading) {
                loadWhaleData(forceRefresh = false)
            } else {
                refreshIfStale()
            }
            if (!hasExternalOrderBookFeed && !externalOrderBookManaged) {
                ensureInternalOrderBookObservation()
            }
            ensureMarketTradesObservation()
        }
    }

    fun refresh(force: Boolean = true) {
        if (!_uiState.value.isExpanded && !force) return
        loadWhaleData(forceRefresh = true)
    }

    fun refreshIfStale(maxAgeMillis: Long = WHALE_AUTO_REFRESH_INTERVAL_MS) {
        val state = _uiState.value
        if (!state.isExpanded || !isScreenForeground || state.coinId.isBlank()) return
        if (state.isLoading || state.isRefreshing) return
        val lastFetched = state.fetchedAtMillis
        if (lastFetched == null || clockMillis() - lastFetched >= maxAgeMillis) {
            loadWhaleData(forceRefresh = true, silent = state.hasLoadedOnce)
        }
    }

    fun selectTab(tab: WhaleAnalysisTab) {
        _uiState.update { it.copy(selectedTab = tab) }
    }

    fun openAiAnalysisSheet(forceRefresh: Boolean = false) {
        _uiState.update { it.copy(isAiSheetVisible = true) }
        runWhaleAiAnalysis(forceRefresh = forceRefresh)
    }

    fun dismissAiAnalysisSheet() {
        _uiState.update { it.copy(isAiSheetVisible = false) }
    }

    fun selectAiHistory(historyId: Long) {
        val entry = _uiState.value.aiHistory.firstOrNull { it.id == historyId } ?: return
        aiAnalysisJob?.cancel()
        _uiState.update {
            it.copy(
                selectedAiHistoryId = entry.id,
                aiState = AiAnalysisUiState.Success(
                    data = entry.report,
                    fromCache = true,
                    analyzedAtMillis = entry.createdAtMillis
                )
            )
        }
    }

    private fun loadWhaleData(forceRefresh: Boolean, silent: Boolean = false) {
        val state = _uiState.value
        if (state.coinId.isBlank()) return

        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            if (!silent) {
                _uiState.update {
                    it.copy(
                        isLoading = !it.hasLoadedOnce,
                        isRefreshing = it.hasLoadedOnce,
                        errorMessage = null
                    )
                }
            }
            val customWallets = runCatching { watchlistRepository.getCustomWallets(state.coinId) }
                .getOrDefault(latestCustomRecords)
            val result = whaleRepository.fetchWhaleSnapshot(
                coinId = state.coinId,
                coinSymbol = state.coinSymbol,
                spotPriceUsd = latestSpotPriceUsd.takeIf { it > 0.0 } ?: state.spotPriceUsd,
                platforms = currentPlatforms,
                customWatchlist = customWallets,
                forceRefresh = forceRefresh
            )
            result.fold(
                onSuccess = { snapshot ->
                    rawSnapshot = snapshot
                    _uiState.update { current ->
                        val allTxs = snapshot.allTransactions
                        val flowSummary = WhaleFlowCalculator.computeSummary(allTxs)
                        current.copy(
                            isLoading = false,
                            isRefreshing = false,
                            hasLoadedOnce = true,
                            errorMessage = null,
                            usdToLocalRate = snapshot.usdToLocalRate,
                            vsCurrency = snapshot.vsCurrency,
                            supportedNetworks = snapshot.supportedNetworks,
                            failedNetworks = snapshot.failedNetworks,
                            fromCache = snapshot.fromCache,
                            fetchedAtMillis = snapshot.fetchedAtMillis,
                            transactions = allTxs,
                            exchangeFlow = flowSummary
                        )
                    }
                },
                onFailure = { error ->
                    _uiState.update { current ->
                        if (silent && current.hasLoadedOnce) {
                            current.copy(isLoading = false, isRefreshing = false)
                        } else {
                            current.copy(
                                isLoading = false,
                                isRefreshing = false,
                                hasLoadedOnce = true,
                                errorMessage = error.localizedMessage ?: "Unable to fetch whale activity."
                            )
                        }
                    }
                }
            )
        }
    }

    private fun ensureInternalOrderBookObservation() {
        val state = _uiState.value
        if (state.coinSymbol.isBlank() || hasExternalOrderBookFeed || internalOrderBookJob?.isActive == true) {
            return
        }
        internalOrderBookJob = viewModelScope.launch {
            _uiState.update { it.copy(isOrderBookWallsLoading = true, isOrderBookUnavailable = false) }
            val available = runCatching { orderBookService.isPairAvailable(state.coinSymbol) }
                .getOrDefault(false)
            if (!available) {
                _uiState.update {
                    it.copy(
                        isOrderBookWallsLoading = false,
                        isOrderBookUnavailable = true,
                        orderBookWalls = null
                    )
                }
                return@launch
            }
            orderBookService.observeOrderBook(
                coinSymbol = state.coinSymbol,
                multiplier = MutableStateFlow(OrderBookMultiplier.X100)
            )
                .catch {
                    _uiState.update {
                        it.copy(isOrderBookWallsLoading = false, isOrderBookUnavailable = true)
                    }
                }
                .collect { event ->
                    when (event) {
                        is OrderBookStreamEvent.Snapshot -> {
                            applyOrderBookSnapshot(snapshot = event.data, force = false)
                        }
                        is OrderBookStreamEvent.Unavailable -> {
                            _uiState.update {
                                it.copy(
                                    isOrderBookWallsLoading = false,
                                    isOrderBookUnavailable = true,
                                    orderBookWalls = null
                                )
                            }
                        }
                    }
                }
        }
    }

    private fun ensureMarketTradesObservation() {
        val state = _uiState.value
        if (state.coinSymbol.isBlank() || marketTradesJob?.isActive == true) {
            return
        }
        marketTradesJob = viewModelScope.launch {
            _uiState.update { current ->
                current.copy(
                    tradeFlow = current.tradeFlow.copy(
                        isLoading = current.tradeFlow.recentTrades.isEmpty(),
                        isUnavailable = false
                    )
                )
            }
            val available = runCatching { marketTradesService.isPairAvailable(state.coinSymbol) }
                .getOrDefault(false)
            if (!available) {
                _uiState.update { current ->
                    current.copy(
                        tradeFlow = LiveTradeFlowSnapshot.EMPTY.copy(
                            isLoading = false,
                            isUnavailable = true
                        )
                    )
                }
                return@launch
            }
            marketTradesService.observeMarketTrades(state.coinSymbol)
                .catch {
                    _uiState.update { current ->
                        current.copy(
                            tradeFlow = current.tradeFlow.copy(
                                isConnected = false,
                                isLoading = false,
                                isUnavailable = current.tradeFlow.recentTrades.isEmpty()
                            )
                        )
                    }
                }
                .collect { event ->
                    when (event) {
                        is MarketTradesStreamEvent.Snapshot -> {
                            latestTradeFlowSnapshot = event.data
                            val now = clockMillis()
                            _uiState.update { current ->
                                if (current.isTradeTapePaused) {
                                    current
                                } else {
                                    val hasTimeline = current.tradeFlow.cvdTimeline.isNotEmpty()
                                    val connectionChanged = event.data.isConnected != current.tradeFlow.isConnected
                                    val elapsed = now - lastTradeFlowAppliedAtMillis
                                    if (!hasTimeline || connectionChanged || elapsed >= current.tradeFlowRefreshInterval.throttleMillis) {
                                        lastTradeFlowAppliedAtMillis = now
                                        current.copy(tradeFlow = event.data)
                                    } else {
                                        current
                                    }
                                }
                            }
                        }
                        is MarketTradesStreamEvent.Unavailable -> {
                            _uiState.update { current ->
                                current.copy(
                                    tradeFlow = LiveTradeFlowSnapshot.EMPTY.copy(
                                        isLoading = false,
                                        isUnavailable = true
                                    )
                                )
                            }
                        }
                    }
                }
        }
    }

    private fun observeAiHistory(coinId: String) {
        aiHistoryJob?.cancel()
        aiHistoryJob = viewModelScope.launch {
            aiHistoryRepository.observeWhaleHistory(coinId).collectLatest { entries ->
                _uiState.update { it.copy(aiHistory = entries) }
            }
        }
    }

    private fun runWhaleAiAnalysis(forceRefresh: Boolean) {
        val state = _uiState.value
        val request = buildAiWhaleRequest(state)

        if (!forceRefresh) {
            val cachedMatch = state.aiHistory.firstOrNull { it.payloadSha256 == request.payloadSha256 }
            if (cachedMatch != null) {
                _uiState.update {
                    it.copy(
                        selectedAiHistoryId = cachedMatch.id,
                        aiState = AiAnalysisUiState.Success(
                            data = cachedMatch.report,
                            fromCache = true,
                            analyzedAtMillis = cachedMatch.createdAtMillis
                        )
                    )
                }
                return
            }
        }

        aiAnalysisJob?.cancel()
        aiAnalysisJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    selectedAiHistoryId = null,
                    aiState = AiAnalysisUiState.Loading
                )
            }
            try {
                var completedReport: AiWhaleAnalysisReport? = null
                aiAnalyzer.analyzeWhaleActivityStream(request).collect { event ->
                    when (event) {
                        is AiAnalysisStreamEvent.Partial -> {
                            _uiState.update {
                                it.copy(aiState = AiAnalysisUiState.Streaming(event.partialData))
                            }
                        }
                        is AiAnalysisStreamEvent.Completed -> {
                            completedReport = event.data
                        }
                    }
                }
                val finalReport = completedReport
                    ?: throw IllegalStateException("Empty AI whale response")
                val savedEntry = runCatching {
                    aiHistoryRepository.saveWhaleAnalysis(
                        coinId = state.coinId,
                        coinSymbol = state.coinSymbol,
                        minThresholdUsd = AUTO_ANALYSIS_BASELINE_USD,
                        spotPriceFormatted = latestSpotPriceFormatted.ifBlank { state.spotPriceFormatted },
                        payloadSha256 = request.payloadSha256,
                        report = finalReport
                    )
                }.getOrNull()

                _uiState.update {
                    it.copy(
                        selectedAiHistoryId = savedEntry?.id,
                        aiState = AiAnalysisUiState.Success(
                            data = finalReport,
                            fromCache = false,
                            analyzedAtMillis = savedEntry?.createdAtMillis ?: System.currentTimeMillis()
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                _uiState.update {
                    it.copy(
                        aiState = AiAnalysisUiState.Error(
                            e.localizedMessage?.takeIf { msg -> msg.isNotBlank() }
                                ?: "Unable to analyze whale activity."
                        )
                    )
                }
            }
        }
    }

    internal fun buildAiWhaleRequest(state: WhaleAnalysisUiState): AiWhaleAnalysisRequest {
        val exchangeFlowJson = buildJsonObject {
            put("sentiment", state.exchangeFlow.sentiment.name)
            put("inflowUsd", String.format(Locale.US, "%.0f", state.exchangeFlow.inflowUsd))
            put("inflowCount", state.exchangeFlow.inflowCount)
            put("outflowUsd", String.format(Locale.US, "%.0f", state.exchangeFlow.outflowUsd))
            put("outflowCount", state.exchangeFlow.outflowCount)
            put("netFlowUsd", String.format(Locale.US, "%.0f", state.exchangeFlow.netFlowUsd))
            put("whaleToWhaleUsd", String.format(Locale.US, "%.0f", state.exchangeFlow.whaleToWhaleUsd))
            put("whaleToWhaleCount", state.exchangeFlow.whaleToWhaleCount)
        }.toString()

        val walls = state.orderBookWalls
        val orderBookWallsJson = buildJsonObject {
            put("available", walls != null)
            if (walls != null) {
                val wallCurrency = walls.vsCurrency.ifBlank { "usd" }
                put("pair", walls.pairSymbol)
                put("currency", wallCurrency.uppercase(Locale.US))
                put("bidDominancePercent", walls.bidDominancePercent)
                put("askDominancePercent", walls.askDominancePercent)
                put("totalBidDepth", WhaleFlowCalculator.formatCompactCurrency(walls.totalBidDepthUsd, vsCurrency = wallCurrency))
                put("totalAskDepth", WhaleFlowCalculator.formatCompactCurrency(walls.totalAskDepthUsd, vsCurrency = wallCurrency))
                putJsonArray("bidWalls") {
                    walls.bidWalls.take(3).forEach { w ->
                        add(
                            buildJsonObject {
                                put("price", w.priceFormatted)
                                put("notional", WhaleFlowCalculator.formatCompactCurrency(w.notionalUsd, vsCurrency = wallCurrency))
                                put("distancePct", String.format(Locale.US, "%.2f%%", w.distancePercentFromSpot))
                                put("medianMultiple", String.format(Locale.US, "%.1fx", w.medianMultiple))
                            }
                        )
                    }
                }
                putJsonArray("askWalls") {
                    walls.askWalls.take(3).forEach { w ->
                        add(
                            buildJsonObject {
                                put("price", w.priceFormatted)
                                put("notional", WhaleFlowCalculator.formatCompactCurrency(w.notionalUsd, vsCurrency = wallCurrency))
                                put("distancePct", String.format(Locale.US, "%.2f%%", w.distancePercentFromSpot))
                                put("medianMultiple", String.format(Locale.US, "%.1fx", w.medianMultiple))
                            }
                        )
                    }
                }
            }
        }.toString()

        val topMovesJson = buildJsonArray {
            state.transactions.take(5).forEach { tx ->
                add(
                    buildJsonObject {
                        put("network", tx.network.displayName)
                        put("direction", tx.direction.name)
                        put("amountUsd", WhaleFlowCalculator.formatCompactUsd(tx.amountUsd))
                        put("quantity", String.format(Locale.US, "%.4f", tx.quantity))
                        put("from", KnownWhaleRegistry.displayAddressOrLabel(tx.fromAddress, tx.fromLabel))
                        put("to", KnownWhaleRegistry.displayAddressOrLabel(tx.toAddress, tx.toLabel))
                    }
                )
            }
        }.toString()

        val watchlistJson = "[]"

        val languageTag = if (br.com.terras.app.common.defaultContentLocale().language.equals("pt", ignoreCase = true)) "pt" else "en"
        val digestSource = listOf(
            state.coinId,
            "AUTO",
            exchangeFlowJson,
            orderBookWallsJson,
            topMovesJson,
            watchlistJson,
            languageTag
        ).joinToString("|")

        return AiWhaleAnalysisRequest(
            coinId = state.coinId,
            coinName = state.coinName,
            coinSymbol = state.coinSymbol,
            spotPriceFormatted = state.spotPriceFormatted,
            minThresholdUsd = AUTO_ANALYSIS_BASELINE_USD,
            exchangeFlowSummaryJson = exchangeFlowJson,
            orderBookWallsJson = orderBookWallsJson,
            topWhaleMovesJson = topMovesJson,
            watchlistSummaryJson = watchlistJson,
            payloadSha256 = WalletAddressValidator.sha256Hex(digestSource),
            languageTag = languageTag
        )
    }

    override fun onCleared() {
        loadJob?.cancel()
        aiHistoryJob?.cancel()
        internalOrderBookJob?.cancel()
        marketTradesJob?.cancel()
        aiAnalysisJob?.cancel()
        super.onCleared()
    }

    companion object {
        private const val AUTO_ANALYSIS_BASELINE_USD = 0.0
        const val WHALE_AUTO_REFRESH_INTERVAL_MS = 3 * 60_000L
    }
}
