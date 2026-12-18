package br.com.terras.app.coins.list.presentation

import androidx.annotation.VisibleForTesting
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import br.com.terras.app.coins.list.domain.CoinsUseCase
import br.com.terras.app.coins.list.domain.model.CoinVO
import br.com.terras.app.coins.list.domain.model.GlobalMarketVO
import br.com.terras.app.coins.list.domain.model.RwaDetailVO
import br.com.terras.app.coins.list.domain.model.RwaVO
import br.com.terras.app.dsm.ui.component.TrendColor
import br.com.terras.app.feeds.domain.FeedsUseCase
import br.com.terras.app.database.favorites.FavoriteCoinsLocalRepository
import br.com.terras.app.common.analytics.AnalyticsEvent
import br.com.terras.app.common.analytics.AnalyticsSanitizer
import br.com.terras.app.common.analytics.AnalyticsTracker
import br.com.terras.app.common.analytics.NoOpAnalyticsTracker
import br.com.terras.app.common.refresh.DataRefreshCoordinator
import br.com.terras.app.common.settings.AppSettingsRepository
import br.com.terras.app.common.settings.NoOpAppSettingsRepository
import br.com.terras.app.search.domain.SearchUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class CoinsViewModel @Inject constructor(
    private val useCase: CoinsUseCase,
    private val searchUseCase: SearchUseCase,
    private val feedsUseCase: FeedsUseCase,
    private val refreshCoordinator: DataRefreshCoordinator,
    favoriteLocalRepository: FavoriteCoinsLocalRepository,
    private val settingsRepository: AppSettingsRepository = NoOpAppSettingsRepository(),
    private val analyticsTracker: AnalyticsTracker = NoOpAnalyticsTracker
) : ViewModel() {

    sealed interface CoinsIntent {
        data object LoadCoins : CoinsIntent
        data object LoadMoreCoins : CoinsIntent
        data object Refresh : CoinsIntent
        data class SearchQueryChanged(val query: String) : CoinsIntent
        data class ExecuteSearch(val query: String) : CoinsIntent
        data object ClearSearch : CoinsIntent
        data object LoadTrendingCoins : CoinsIntent
        data object LoadMoreTrendingCoins : CoinsIntent
        data object RefreshTrending : CoinsIntent
        data class TrendingSearchQueryChanged(val query: String) : CoinsIntent
        data class ExecuteTrendingSearch(val query: String) : CoinsIntent
        data object ClearTrendingSearch : CoinsIntent
        data object LoadGlobalMarket : CoinsIntent
        data object LoadGlobalMarketIfNeeded : CoinsIntent
        data object LoadRwas : CoinsIntent
        data object LoadMoreRwas : CoinsIntent
        data object RefreshRwas : CoinsIntent
        data class RwaSearchQueryChanged(val query: String) : CoinsIntent
        data class ExecuteRwaSearch(val query: String) : CoinsIntent
        data object ClearRwaSearch : CoinsIntent
        data class OpenRwaDetail(val rwa: RwaVO) : CoinsIntent
        data object DismissRwaDetail : CoinsIntent
    }

    sealed interface GlobalMarketState {
        data object Loading : GlobalMarketState
        data class Success(val data: GlobalMarketVO) : GlobalMarketState
        data object Empty : GlobalMarketState
    }

    sealed interface CoinsState {
        data object Loading : CoinsState
        data class Success(
            val coinsList: List<CoinVO>,
            val isFromSearchApi: Boolean = false,
            val isLoadingMore: Boolean = false,
            val hasMorePages: Boolean = false
        ) : CoinsState
        data object EmptySearch : CoinsState
        data object Error : CoinsState
    }

    sealed interface RwaState {
        data object Loading : RwaState
        data class Success(
            val rwaList: List<RwaVO>,
            val isLoadingMore: Boolean = false,
            val hasMorePages: Boolean = false
        ) : RwaState
        data object EmptySearch : RwaState
        data object Error : RwaState
    }

    sealed interface RwaDetailSheetState {
        data object Hidden : RwaDetailSheetState
        data class Loading(val preview: RwaVO) : RwaDetailSheetState
        data class Ready(val detail: RwaDetailVO) : RwaDetailSheetState
    }

    private val _coins: MutableStateFlow<CoinsState> = MutableStateFlow(CoinsState.Loading)
    val coins: StateFlow<CoinsState> = _coins.asStateFlow()

    private val _searchQuery: MutableStateFlow<String> = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _isRefreshing: MutableStateFlow<Boolean> = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private val _staleSnapshotTimestampMillis: MutableStateFlow<Long?> = MutableStateFlow(null)
    val staleSnapshotTimestampMillis: StateFlow<Long?> = _staleSnapshotTimestampMillis.asStateFlow()

    private fun syncStaleSnapshotTimestamp() {
        _staleSnapshotTimestampMillis.value =
            useCase.latestStaleSnapshotTimestampMillis()?.takeIf { it > 0L }
    }

    private val _trendingCoins: MutableStateFlow<CoinsState> = MutableStateFlow(CoinsState.Loading)
    val trendingCoins: StateFlow<CoinsState> = _trendingCoins.asStateFlow()

    private val _trendingSearchQuery: MutableStateFlow<String> = MutableStateFlow("")
    val trendingSearchQuery: StateFlow<String> = _trendingSearchQuery.asStateFlow()

    private val _isTrendingRefreshing: MutableStateFlow<Boolean> = MutableStateFlow(false)
    val isTrendingRefreshing: StateFlow<Boolean> = _isTrendingRefreshing.asStateFlow()

    private val _globalMarket: MutableStateFlow<GlobalMarketState> = MutableStateFlow(GlobalMarketState.Loading)
    val globalMarket: StateFlow<GlobalMarketState> = _globalMarket.asStateFlow()

    private val _rwaAssets: MutableStateFlow<RwaState> = MutableStateFlow(RwaState.Loading)
    val rwaAssets: StateFlow<RwaState> = _rwaAssets.asStateFlow()

    private val _rwaSearchQuery: MutableStateFlow<String> = MutableStateFlow("")
    val rwaSearchQuery: StateFlow<String> = _rwaSearchQuery.asStateFlow()

    private val _isRwaRefreshing: MutableStateFlow<Boolean> = MutableStateFlow(false)
    val isRwaRefreshing: StateFlow<Boolean> = _isRwaRefreshing.asStateFlow()

    private val _rwaDetailSheet: MutableStateFlow<RwaDetailSheetState> =
        MutableStateFlow(RwaDetailSheetState.Hidden)
    val rwaDetailSheet: StateFlow<RwaDetailSheetState> = _rwaDetailSheet.asStateFlow()

    val favoriteIds: StateFlow<Set<String>> = favoriteLocalRepository.observeFavoriteIds()
        .map { it.toSet() }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptySet()
        )

    private var allCoins: List<CoinVO> = emptyList()
    private var allTrendingCoins: List<CoinVO> = emptyList()
    private var allRwas: List<RwaVO> = emptyList()
    private var currentCoinsPage: Int = 1
    private var currentTrendingPage: Int = 1
    private var currentRwaPage: Int = 1
    private var hasMoreCoinsPages: Boolean = false
    private var hasMoreTrendingPages: Boolean = false
    private var hasMoreRwaPages: Boolean = false
    private var isLoadingMoreCoins: Boolean = false
    private var isLoadingMoreTrending: Boolean = false
    private var isLoadingMoreRwas: Boolean = false
    private var searchJob: Job? = null
    private var trendingSearchJob: Job? = null
    private var loadMoreCoinsJob: Job? = null
    private var loadMoreTrendingJob: Job? = null
    private var rwaLoadJob: Job? = null
    private var loadMoreRwasJob: Job? = null
    private var rwaDetailJob: Job? = null

    init {
        handleIntent(CoinsIntent.LoadGlobalMarket)
        observeSettingsChanges()
    }

    private fun observeSettingsChanges() {
        viewModelScope.launch {
            settingsRepository.settings
                .map { it.language to it.currency }
                .distinctUntilChanged()
                .drop(1)
                .collect {
                    allCoins = emptyList()
                    allTrendingCoins = emptyList()
                    allRwas = emptyList()
                    currentCoinsPage = 1
                    currentTrendingPage = 1
                    currentRwaPage = 1
                    fetchGlobalMarketData()
                    fetchCoins()
                    fetchTrendingCoins()
                    fetchRwas()
                    when (val openRwa = _rwaDetailSheet.value) {
                        is RwaDetailSheetState.Loading -> openRwaDetail(openRwa.preview)
                        is RwaDetailSheetState.Ready -> openRwaDetail(openRwa.detail.overview)
                        RwaDetailSheetState.Hidden -> Unit
                    }
                }
        }
    }

    fun handleIntent(intent: CoinsIntent) {
        when (intent) {
            is CoinsIntent.LoadCoins -> loadCoinsIfNeeded()
            is CoinsIntent.LoadMoreCoins -> loadMoreCoins()
            is CoinsIntent.Refresh -> refreshCoinsAndFeeds()
            is CoinsIntent.SearchQueryChanged -> onSearchQueryChanged(intent.query)
            is CoinsIntent.ExecuteSearch -> onExecuteSearch(intent.query)
            is CoinsIntent.ClearSearch -> clearSearch()
            is CoinsIntent.LoadTrendingCoins -> loadTrendingIfNeeded()
            is CoinsIntent.LoadMoreTrendingCoins -> loadMoreTrendingCoins()
            is CoinsIntent.RefreshTrending -> refreshTrendingAndFeeds()
            is CoinsIntent.TrendingSearchQueryChanged -> onTrendingSearchQueryChanged(intent.query)
            is CoinsIntent.ExecuteTrendingSearch -> onExecuteTrendingSearch(intent.query)
            is CoinsIntent.ClearTrendingSearch -> clearTrendingSearch()
            is CoinsIntent.LoadGlobalMarket -> fetchGlobalMarketData()
            is CoinsIntent.LoadGlobalMarketIfNeeded -> loadGlobalMarketIfNeeded()
            is CoinsIntent.LoadRwas -> loadRwasIfNeeded()
            is CoinsIntent.LoadMoreRwas -> loadMoreRwas()
            is CoinsIntent.RefreshRwas -> refreshRwas()
            is CoinsIntent.RwaSearchQueryChanged -> onRwaSearchQueryChanged(intent.query)
            is CoinsIntent.ExecuteRwaSearch -> onExecuteRwaSearch(intent.query)
            is CoinsIntent.ClearRwaSearch -> clearRwaSearch()
            is CoinsIntent.OpenRwaDetail -> openRwaDetail(intent.rwa)
            is CoinsIntent.DismissRwaDetail -> dismissRwaDetail()
        }
    }

    @VisibleForTesting
    fun getCoins() = fetchCoins()

    @VisibleForTesting
    fun getTrendingCoins() = fetchTrendingCoins()

    private fun loadCoinsIfNeeded() {
        if (allCoins.isNotEmpty() && _coins.value !is CoinsState.Error) return
        fetchCoins()
    }

    private fun loadTrendingIfNeeded() {
        if (allTrendingCoins.isNotEmpty() && _trendingCoins.value !is CoinsState.Error) return
        fetchTrendingCoins()
    }

    private fun loadGlobalMarketIfNeeded() {
        if (_globalMarket.value is GlobalMarketState.Success || _globalMarket.value is GlobalMarketState.Loading) {
            return
        }
        fetchGlobalMarketData()
    }

    private fun fetchGlobalMarketData() {
        viewModelScope.launch {
            val cached = runCatching { useCase.getCachedGlobalMarketData() }.getOrNull()
            if (cached != null) {
                _globalMarket.value = GlobalMarketState.Success(cached)
            } else if (_globalMarket.value !is GlobalMarketState.Success) {
                _globalMarket.value = GlobalMarketState.Loading
            }

            val data = runCatching {
                useCase.getGlobalMarketData().getOrNull()
            }.getOrNull()
            syncStaleSnapshotTimestamp()
            if (data != null) {
                _globalMarket.value = GlobalMarketState.Success(data)
            } else if (_globalMarket.value !is GlobalMarketState.Success) {
                _globalMarket.value = GlobalMarketState.Empty
            }
        }
    }

    private fun fetchCoins() {
        loadMoreCoinsJob?.cancel()
        isLoadingMoreCoins = false
        viewModelScope.launch {
            val cached = useCase.getCachedCoins(page = 1).orEmpty()
            if (cached.isNotEmpty()) {
                currentCoinsPage = 1
                hasMoreCoinsPages = cached.size >= CoinsUseCase.CRYPTO_PAGE_SIZE
                allCoins = cached.distinctBy { it.id }
                val currentQuery = _searchQuery.value.trim()
                if (currentQuery.isEmpty()) {
                    _coins.update {
                        CoinsState.Success(
                            coinsList = allCoins,
                            isLoadingMore = false,
                            hasMorePages = hasMoreCoinsPages
                        )
                    }
                } else {
                    searchLocalOrApi(currentQuery, debounceApi = false, showLoading = false)
                }
            } else if (allCoins.isEmpty()) {
                _coins.update { CoinsState.Loading }
            }

            useCase.getCoins(page = 1)
                .onFailure {
                    syncStaleSnapshotTimestamp()
                    if (allCoins.isEmpty()) {
                        _coins.update { CoinsState.Error }
                    }
                }
                .onSuccess { result ->
                    syncStaleSnapshotTimestamp()
                    currentCoinsPage = 1
                    hasMoreCoinsPages = result.size >= CoinsUseCase.CRYPTO_PAGE_SIZE
                    allCoins = result.distinctBy { it.id }
                    val currentQuery = _searchQuery.value.trim()
                    if (currentQuery.isEmpty()) {
                        _coins.update {
                            CoinsState.Success(
                                coinsList = allCoins,
                                isLoadingMore = false,
                                hasMorePages = hasMoreCoinsPages
                            )
                        }
                    } else {
                        searchLocalOrApi(currentQuery, debounceApi = false, showLoading = allCoins.isEmpty())
                    }
                }
        }
    }

    private fun loadMoreCoins() {
        if (_searchQuery.value.isNotBlank() ||
            _isRefreshing.value ||
            isLoadingMoreCoins ||
            !hasMoreCoinsPages ||
            _coins.value !is CoinsState.Success
        ) {
            return
        }

        isLoadingMoreCoins = true
        _coins.update {
            CoinsState.Success(
                coinsList = allCoins,
                isLoadingMore = true,
                hasMorePages = hasMoreCoinsPages
            )
        }

        loadMoreCoinsJob = viewModelScope.launch {
            val nextPage = currentCoinsPage + 1
            useCase.getCoins(page = nextPage)
                .onFailure {
                    isLoadingMoreCoins = false
                    if (_searchQuery.value.isBlank()) {
                        _coins.update {
                            CoinsState.Success(
                                coinsList = allCoins,
                                isLoadingMore = false,
                                hasMorePages = hasMoreCoinsPages
                            )
                        }
                    }
                }
                .onSuccess { nextPageItems ->
                    val existingIds = allCoins.asSequence().map { it.id }.toHashSet()
                    val uniqueNewItems = nextPageItems.filterNot { it.id in existingIds }
                    if (uniqueNewItems.isNotEmpty()) {
                        allCoins = allCoins + uniqueNewItems
                        currentCoinsPage = nextPage
                    }
                    hasMoreCoinsPages = uniqueNewItems.isNotEmpty() &&
                        nextPageItems.size >= CoinsUseCase.CRYPTO_PAGE_SIZE
                    isLoadingMoreCoins = false

                    val currentQuery = _searchQuery.value.trim()
                    if (currentQuery.isEmpty()) {
                        _coins.update {
                            CoinsState.Success(
                                coinsList = allCoins,
                                isLoadingMore = false,
                                hasMorePages = hasMoreCoinsPages
                            )
                        }
                    } else {
                        searchLocalOrApi(currentQuery, debounceApi = false, showLoading = false)
                    }
                }
        }
    }

    private fun fetchTrendingCoins() {
        loadMoreTrendingJob?.cancel()
        isLoadingMoreTrending = false
        viewModelScope.launch {
            val cached = useCase.getCachedTrendingCoins(page = 1).orEmpty()
            if (cached.isNotEmpty()) {
                currentTrendingPage = 1
                hasMoreTrendingPages = false
                allTrendingCoins = cached.distinctBy { it.id }
                val currentQuery = _trendingSearchQuery.value.trim()
                if (currentQuery.isEmpty()) {
                    _trendingCoins.update {
                        CoinsState.Success(
                            coinsList = allTrendingCoins,
                            isLoadingMore = false,
                            hasMorePages = hasMoreTrendingPages
                        )
                    }
                } else {
                    searchTrendingLocalOrApi(currentQuery, debounceApi = false, showLoading = false)
                }
            } else if (allTrendingCoins.isEmpty()) {
                _trendingCoins.update { CoinsState.Loading }
            }

            useCase.getTrendingCoins(page = 1)
                .onFailure {
                    syncStaleSnapshotTimestamp()
                    if (allTrendingCoins.isEmpty()) {
                        _trendingCoins.update { CoinsState.Error }
                    }
                }
                .onSuccess { result ->
                    syncStaleSnapshotTimestamp()
                    currentTrendingPage = 1
                    hasMoreTrendingPages = false
                    allTrendingCoins = result.distinctBy { it.id }
                    val currentQuery = _trendingSearchQuery.value.trim()
                    if (currentQuery.isEmpty()) {
                        _trendingCoins.update {
                            CoinsState.Success(
                                coinsList = allTrendingCoins,
                                isLoadingMore = false,
                                hasMorePages = hasMoreTrendingPages
                            )
                        }
                    } else {
                        searchTrendingLocalOrApi(currentQuery, debounceApi = false, showLoading = allTrendingCoins.isEmpty())
                    }
                }
        }
    }

    private fun loadMoreTrendingCoins() {
        if (_trendingSearchQuery.value.isNotBlank() ||
            _isTrendingRefreshing.value ||
            isLoadingMoreTrending ||
            !hasMoreTrendingPages ||
            _trendingCoins.value !is CoinsState.Success
        ) {
            return
        }

        isLoadingMoreTrending = true
        _trendingCoins.update {
            CoinsState.Success(
                coinsList = allTrendingCoins,
                isLoadingMore = true,
                hasMorePages = hasMoreTrendingPages
            )
        }

        loadMoreTrendingJob = viewModelScope.launch {
            val nextPage = currentTrendingPage + 1
            useCase.getTrendingCoins(page = nextPage)
                .onFailure {
                    isLoadingMoreTrending = false
                    if (_trendingSearchQuery.value.isBlank()) {
                        _trendingCoins.update {
                            CoinsState.Success(
                                coinsList = allTrendingCoins,
                                isLoadingMore = false,
                                hasMorePages = hasMoreTrendingPages
                            )
                        }
                    }
                }
                .onSuccess { nextPageItems ->
                    val existingIds = allTrendingCoins.asSequence().map { it.id }.toHashSet()
                    val uniqueNewItems = nextPageItems.filterNot { it.id in existingIds }
                    if (uniqueNewItems.isNotEmpty()) {
                        allTrendingCoins = allTrendingCoins + uniqueNewItems
                        currentTrendingPage = nextPage
                    }
                    hasMoreTrendingPages = uniqueNewItems.isNotEmpty() &&
                        nextPageItems.size >= CoinsUseCase.TRENDING_PAGE_SIZE
                    isLoadingMoreTrending = false

                    val currentQuery = _trendingSearchQuery.value.trim()
                    if (currentQuery.isEmpty()) {
                        _trendingCoins.update {
                            CoinsState.Success(
                                coinsList = allTrendingCoins,
                                isLoadingMore = false,
                                hasMorePages = hasMoreTrendingPages
                            )
                        }
                    } else {
                        searchTrendingLocalOrApi(currentQuery, debounceApi = false, showLoading = false)
                    }
                }
        }
    }

    private fun refreshCoinsAndFeeds() {
        if (_isRefreshing.value) return
        loadMoreCoinsJob?.cancel()
        isLoadingMoreCoins = false
        viewModelScope.launch {
            _isRefreshing.value = true
            try {
                refreshCoordinator.triggerRefresh()
                coroutineScope {
                    val coinsDeferred = async { useCase.getCoins(page = 1, forceRefresh = true) }
                    val feedsDeferred = async { feedsUseCase.getFeeds("bitcoin", forceRefresh = true) }
                    val globalDeferred = async {
                        runCatching { useCase.getGlobalMarketData(forceRefresh = true).getOrNull() }.getOrNull()
                    }
                    val coinsResult = coinsDeferred.await()
                    feedsDeferred.await()
                    globalDeferred.await()?.let { globalData ->
                        _globalMarket.value = GlobalMarketState.Success(globalData)
                    }
                    syncStaleSnapshotTimestamp()

                    coinsResult
                        .onFailure {
                            if (allCoins.isEmpty()) {
                                _coins.update { CoinsState.Error }
                            }
                        }
                        .onSuccess { result ->
                            currentCoinsPage = 1
                            hasMoreCoinsPages = result.size >= CoinsUseCase.CRYPTO_PAGE_SIZE
                            allCoins = result.distinctBy { it.id }
                            val currentQuery = _searchQuery.value.trim()
                            if (currentQuery.isEmpty()) {
                                _coins.update {
                                    CoinsState.Success(
                                        coinsList = allCoins,
                                        isLoadingMore = false,
                                        hasMorePages = hasMoreCoinsPages
                                    )
                                }
                            } else {
                                searchLocalOrApi(
                                    trimmedQuery = currentQuery,
                                    debounceApi = false,
                                    showLoading = false
                                )
                            }
                        }
                }
            } finally {
                _isRefreshing.value = false
            }
        }
    }

    private fun refreshTrendingAndFeeds() {
        if (_isTrendingRefreshing.value) return
        loadMoreTrendingJob?.cancel()
        isLoadingMoreTrending = false
        viewModelScope.launch {
            _isTrendingRefreshing.value = true
            try {
                refreshCoordinator.triggerRefresh()
                coroutineScope {
                    val trendingDeferred = async { useCase.getTrendingCoins(page = 1, forceRefresh = true) }
                    val feedsDeferred = async { feedsUseCase.getFeeds("bitcoin", forceRefresh = true) }
                    val globalDeferred = async {
                        runCatching { useCase.getGlobalMarketData(forceRefresh = true).getOrNull() }.getOrNull()
                    }
                    val trendingResult = trendingDeferred.await()
                    feedsDeferred.await()
                    globalDeferred.await()?.let { globalData ->
                        _globalMarket.value = GlobalMarketState.Success(globalData)
                    }
                    syncStaleSnapshotTimestamp()

                    trendingResult
                        .onFailure {
                            if (allTrendingCoins.isEmpty()) {
                                _trendingCoins.update { CoinsState.Error }
                            }
                        }
                        .onSuccess { result ->
                            currentTrendingPage = 1
                            hasMoreTrendingPages = false
                            allTrendingCoins = result.distinctBy { it.id }
                            val currentQuery = _trendingSearchQuery.value.trim()
                            if (currentQuery.isEmpty()) {
                                _trendingCoins.update {
                                    CoinsState.Success(
                                        coinsList = allTrendingCoins,
                                        isLoadingMore = false,
                                        hasMorePages = hasMoreTrendingPages
                                    )
                                }
                            } else {
                                searchTrendingLocalOrApi(
                                    trimmedQuery = currentQuery,
                                    debounceApi = false,
                                    showLoading = false
                                )
                            }
                        }
                }
            } finally {
                _isTrendingRefreshing.value = false
            }
        }
    }

    private fun onSearchQueryChanged(query: String) {
        _searchQuery.value = query
        searchLocalOrApi(query.trim(), debounceApi = true)
    }

    fun trackMarketTabSelected(tab: String) {
        analyticsTracker.track(
            AnalyticsEvent.TabSelected(
                screen = "coins_list",
                tab = tab
            )
        )
    }

    private fun onExecuteSearch(query: String) {
        _searchQuery.value = query
        val term = AnalyticsSanitizer.sanitizeSearchTerm(query)
        if (term.isNotEmpty()) {
            analyticsTracker.track(
                AnalyticsEvent.Search(
                    searchTerm = term,
                    scope = AnalyticsEvent.Search.SCOPE_CRYPTO
                )
            )
        }
        searchLocalOrApi(query.trim(), debounceApi = false)
    }

    private fun clearSearch() {
        searchJob?.cancel()
        _searchQuery.value = ""
        if (allCoins.isNotEmpty()) {
            _coins.update {
                CoinsState.Success(
                    coinsList = allCoins,
                    isLoadingMore = isLoadingMoreCoins,
                    hasMorePages = hasMoreCoinsPages
                )
            }
        } else {
            fetchCoins()
        }
    }

    private fun onTrendingSearchQueryChanged(query: String) {
        _trendingSearchQuery.value = query
        searchTrendingLocalOrApi(query.trim(), debounceApi = true)
    }

    private fun onExecuteTrendingSearch(query: String) {
        _trendingSearchQuery.value = query
        val term = AnalyticsSanitizer.sanitizeSearchTerm(query)
        if (term.isNotEmpty()) {
            analyticsTracker.track(
                AnalyticsEvent.Search(
                    searchTerm = term,
                    scope = AnalyticsEvent.Search.SCOPE_TRENDING
                )
            )
        }
        searchTrendingLocalOrApi(query.trim(), debounceApi = false)
    }

    private fun clearTrendingSearch() {
        trendingSearchJob?.cancel()
        _trendingSearchQuery.value = ""
        if (allTrendingCoins.isNotEmpty()) {
            _trendingCoins.update {
                CoinsState.Success(
                    coinsList = allTrendingCoins,
                    isLoadingMore = isLoadingMoreTrending,
                    hasMorePages = hasMoreTrendingPages
                )
            }
        } else {
            fetchTrendingCoins()
        }
    }

    private fun searchLocalOrApi(
        trimmedQuery: String,
        debounceApi: Boolean,
        showLoading: Boolean = true
    ) {
        searchJob?.cancel()
        if (trimmedQuery.isEmpty()) {
            if (allCoins.isNotEmpty()) {
                _coins.update {
                    CoinsState.Success(
                        coinsList = allCoins,
                        isLoadingMore = isLoadingMoreCoins,
                        hasMorePages = hasMoreCoinsPages
                    )
                }
            } else {
                fetchCoins()
            }
            return
        }

        val localMatches = allCoins.filter { coin ->
            coin.name.contains(trimmedQuery, ignoreCase = true) ||
                coin.symbol.contains(trimmedQuery, ignoreCase = true) ||
                coin.id.contains(trimmedQuery, ignoreCase = true)
        }

        if (localMatches.isNotEmpty()) {
            _coins.update { CoinsState.Success(localMatches, isFromSearchApi = false) }
        } else {
            if (showLoading) {
                _coins.update { CoinsState.Loading }
            }
            searchJob = viewModelScope.launch {
                if (debounceApi) {
                    delay(500L)
                }
                searchUseCase.searchCoins(trimmedQuery)
                    .onFailure {
                        _coins.update { CoinsState.Error }
                    }
                    .onSuccess { apiResults ->
                        if (apiResults.isNotEmpty()) {
                            val mappedCoins = mapSearchApiResults(apiResults)
                            _coins.update {
                                CoinsState.Success(mappedCoins, isFromSearchApi = true)
                            }
                        } else {
                            _coins.update { CoinsState.EmptySearch }
                        }
                    }
            }
        }
    }

    private fun searchTrendingLocalOrApi(
        trimmedQuery: String,
        debounceApi: Boolean,
        showLoading: Boolean = true
    ) {
        trendingSearchJob?.cancel()
        if (trimmedQuery.isEmpty()) {
            if (allTrendingCoins.isNotEmpty()) {
                _trendingCoins.update {
                    CoinsState.Success(
                        coinsList = allTrendingCoins,
                        isLoadingMore = isLoadingMoreTrending,
                        hasMorePages = hasMoreTrendingPages
                    )
                }
            } else {
                fetchTrendingCoins()
            }
            return
        }

        val localMatches = allTrendingCoins.filter { coin ->
            coin.name.contains(trimmedQuery, ignoreCase = true) ||
                coin.symbol.contains(trimmedQuery, ignoreCase = true) ||
                coin.id.contains(trimmedQuery, ignoreCase = true)
        }

        if (localMatches.isNotEmpty()) {
            _trendingCoins.update { CoinsState.Success(localMatches, isFromSearchApi = false) }
        } else {
            if (showLoading) {
                _trendingCoins.update { CoinsState.Loading }
            }
            trendingSearchJob = viewModelScope.launch {
                if (debounceApi) {
                    delay(500L)
                }
                searchUseCase.searchCoins(trimmedQuery)
                    .onFailure {
                        _trendingCoins.update { CoinsState.Error }
                    }
                    .onSuccess { apiResults ->
                        if (apiResults.isNotEmpty()) {
                            val mappedCoins = mapSearchApiResults(apiResults)
                            _trendingCoins.update {
                                CoinsState.Success(mappedCoins, isFromSearchApi = true)
                            }
                        } else {
                            _trendingCoins.update { CoinsState.EmptySearch }
                        }
                    }
            }
        }
    }

    private fun mapSearchApiResults(apiResults: List<br.com.terras.app.search.domain.model.CoinVO>): List<CoinVO> {
        return apiResults.take(20).map { searchCoin ->
            CoinVO(
                id = searchCoin.id,
                symbol = searchCoin.symbol,
                name = searchCoin.name,
                image = searchCoin.thumb,
                marketCapRank = "",
                price = "",
                priceChangePercentage = "",
                trendColor = TrendColor.NONE
            )
        }
    }

    private fun loadRwasIfNeeded() {
        if (allRwas.isNotEmpty() && _rwaAssets.value !is RwaState.Error) {
            return
        }
        fetchRwas()
    }

    private fun fetchRwas() {
        rwaLoadJob?.cancel()
        loadMoreRwasJob?.cancel()
        isLoadingMoreRwas = false

        rwaLoadJob = viewModelScope.launch {
            val cached = useCase.getCachedRwaMarkets(page = 1, assetType = null).orEmpty()

            if (cached.isNotEmpty()) {
                currentRwaPage = 1
                hasMoreRwaPages = cached.size >= CoinsUseCase.RWA_PAGE_SIZE
                allRwas = cached.distinctBy { it.id }
                emitRwaState()
            } else if (allRwas.isEmpty()) {
                _rwaAssets.value = RwaState.Loading
            }

            useCase.getRwaMarkets(page = 1, assetType = null)
                .onFailure {
                    syncStaleSnapshotTimestamp()
                    if (allRwas.isEmpty()) {
                        _rwaAssets.value = RwaState.Error
                    }
                }
                .onSuccess { result ->
                    syncStaleSnapshotTimestamp()
                    currentRwaPage = 1
                    hasMoreRwaPages = result.size >= CoinsUseCase.RWA_PAGE_SIZE
                    allRwas = result.distinctBy { it.id }
                    emitRwaState()
                }
        }
    }

    private fun loadMoreRwas() {
        if (_rwaSearchQuery.value.isNotBlank() ||
            _isRwaRefreshing.value ||
            isLoadingMoreRwas ||
            !hasMoreRwaPages ||
            _rwaAssets.value !is RwaState.Success
        ) {
            return
        }

        isLoadingMoreRwas = true
        _rwaAssets.update {
            RwaState.Success(
                rwaList = allRwas,
                isLoadingMore = true,
                hasMorePages = hasMoreRwaPages
            )
        }

        loadMoreRwasJob = viewModelScope.launch {
            val nextPage = currentRwaPage + 1
            useCase.getRwaMarkets(page = nextPage, assetType = null)
                .onFailure {
                    isLoadingMoreRwas = false
                    emitRwaState()
                }
                .onSuccess { nextPageItems ->
                    val existingIds = allRwas.asSequence().map { it.id }.toHashSet()
                    val uniqueNewItems = nextPageItems.filterNot { it.id in existingIds }
                    if (uniqueNewItems.isNotEmpty()) {
                        allRwas = allRwas + uniqueNewItems
                        currentRwaPage = nextPage
                    }
                    hasMoreRwaPages = uniqueNewItems.isNotEmpty() &&
                        nextPageItems.size >= CoinsUseCase.RWA_PAGE_SIZE
                    isLoadingMoreRwas = false
                    emitRwaState()
                }
        }
    }

    private fun refreshRwas() {
        if (_isRwaRefreshing.value) return
        rwaLoadJob?.cancel()
        loadMoreRwasJob?.cancel()
        isLoadingMoreRwas = false
        viewModelScope.launch {
            _isRwaRefreshing.value = true
            try {
                refreshCoordinator.triggerRefresh()
                coroutineScope {
                    val rwasDeferred = async {
                        useCase.getRwaMarkets(
                            page = 1,
                            assetType = null,
                            forceRefresh = true
                        )
                    }
                    val globalDeferred = async {
                        runCatching { useCase.getGlobalMarketData(forceRefresh = true).getOrNull() }.getOrNull()
                    }
                    val rwasResult = rwasDeferred.await()
                    globalDeferred.await()?.let { globalData ->
                        _globalMarket.value = GlobalMarketState.Success(globalData)
                    }
                    syncStaleSnapshotTimestamp()

                    rwasResult
                        .onFailure {
                            if (allRwas.isEmpty()) {
                                _rwaAssets.value = RwaState.Error
                            }
                        }
                        .onSuccess { result ->
                            currentRwaPage = 1
                            hasMoreRwaPages = result.size >= CoinsUseCase.RWA_PAGE_SIZE
                            allRwas = result.distinctBy { it.id }
                            emitRwaState()
                        }
                }
            } finally {
                _isRwaRefreshing.value = false
            }
        }
    }

    private fun onRwaSearchQueryChanged(query: String) {
        _rwaSearchQuery.value = query
        if (allRwas.isNotEmpty()) {
            emitRwaState()
        }
    }

    private fun onExecuteRwaSearch(query: String) {
        _rwaSearchQuery.value = query
        val term = AnalyticsSanitizer.sanitizeSearchTerm(query)
        if (term.isNotEmpty()) {
            analyticsTracker.track(
                AnalyticsEvent.Search(
                    searchTerm = term,
                    scope = AnalyticsEvent.Search.SCOPE_RWA
                )
            )
        }
        if (allRwas.isNotEmpty()) {
            emitRwaState()
        }
    }

    private fun clearRwaSearch() {
        _rwaSearchQuery.value = ""
        if (allRwas.isNotEmpty()) {
            emitRwaState()
        } else {
            fetchRwas()
        }
    }

    private fun emitRwaState() {
        val trimmedQuery = _rwaSearchQuery.value.trim()
        if (trimmedQuery.isEmpty()) {
            _rwaAssets.value = RwaState.Success(
                rwaList = allRwas,
                isLoadingMore = isLoadingMoreRwas,
                hasMorePages = hasMoreRwaPages
            )
            return
        }

        val matches = allRwas.filter { rwa ->
            rwa.name.contains(trimmedQuery, ignoreCase = true) ||
                rwa.symbol.contains(trimmedQuery, ignoreCase = true) ||
                rwa.id.contains(trimmedQuery, ignoreCase = true) ||
                rwa.assetType.contains(trimmedQuery, ignoreCase = true)
        }

        _rwaAssets.value = if (matches.isEmpty()) {
            RwaState.EmptySearch
        } else {
            RwaState.Success(
                rwaList = matches,
                isLoadingMore = false,
                hasMorePages = false
            )
        }
    }

    private fun openRwaDetail(rwa: RwaVO) {
        rwaDetailJob?.cancel()
        _rwaDetailSheet.value = RwaDetailSheetState.Loading(preview = rwa)
        rwaDetailJob = viewModelScope.launch {
            val detail = useCase.getRwaDetail(rwaId = rwa.id, fallback = rwa)
                .getOrElse {
                    RwaDetailVO(
                        overview = rwa,
                        tokens = emptyList()
                    )
                }
            _rwaDetailSheet.value = RwaDetailSheetState.Ready(detail = detail)
        }
    }

    private fun dismissRwaDetail() {
        rwaDetailJob?.cancel()
        _rwaDetailSheet.value = RwaDetailSheetState.Hidden
    }
}