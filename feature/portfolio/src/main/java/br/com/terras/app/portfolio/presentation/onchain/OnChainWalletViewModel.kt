package br.com.terras.app.portfolio.presentation.onchain

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import br.com.terras.app.common.ai.AiAnalysisHistoryRepository
import br.com.terras.app.common.ai.AiAnalysisStreamEvent
import br.com.terras.app.common.ai.AiAnalysisUiState
import br.com.terras.app.common.ai.AiOnChainDiagnosticReport
import br.com.terras.app.common.ai.AiOnChainDiagnosticRequest
import br.com.terras.app.common.ai.AiPortfolioComparisonHistoryEntry
import br.com.terras.app.common.ai.AiPortfolioComparisonReport
import br.com.terras.app.common.ai.AiPortfolioComparisonRequest
import br.com.terras.app.common.ai.CryptoAiAnalyzer
import br.com.terras.app.common.analytics.AnalyticsEvent
import br.com.terras.app.common.analytics.AnalyticsTracker
import br.com.terras.app.common.analytics.NoOpAnalyticsTracker
import br.com.terras.app.common.onchain.BlockchainNetwork
import br.com.terras.app.common.onchain.ChainAllocation
import br.com.terras.app.common.onchain.ChainLayer
import br.com.terras.app.common.onchain.OnChainAssetClassifier
import br.com.terras.app.common.onchain.OnChainHolding
import br.com.terras.app.common.onchain.OnChainPortfolio
import br.com.terras.app.common.onchain.PortfolioComparison
import br.com.terras.app.common.onchain.PortfolioComparisonCalculator
import br.com.terras.app.common.onchain.PortfolioComparisonSide
import br.com.terras.app.common.onchain.WalletAddressValidator
import br.com.terras.app.common.onchain.WalletNetworkFamily
import br.com.terras.app.common.onchain.WalletValidationResult
import br.com.terras.app.onchain.repository.OnChainPortfolioRepository
import br.com.terras.app.portfolio.domain.PortfolioUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale
import javax.inject.Inject

enum class WatchOnlyMode {
    IMPORT_FROM_SCRATCH,
    EPHEMERAL_INSIGHTS
}

@Immutable
data class WatchOnlyUiState(
    val mode: WatchOnlyMode = WatchOnlyMode.IMPORT_FROM_SCRATCH,
    val addressInput: String = "",
    val validation: WalletValidationResult = WalletValidationResult.Empty,
    val isFetching: Boolean = false,
    val fetchError: String? = null,
    val qrErrorMessage: String? = null,
    val fetchedPortfolio: OnChainPortfolio? = null,
    val isImporting: Boolean = false,
    val importedAssetCount: Int? = null,
    val aiDiagnosticState: AiAnalysisUiState<AiOnChainDiagnosticReport> = AiAnalysisUiState.Idle
)

@Immutable
data class ComparisonUiState(
    val hasLocalPortfolioAssets: Boolean = false,
    val targetAddressInput: String = "",
    val targetValidation: WalletValidationResult = WalletValidationResult.Empty,
    val isFetching: Boolean = false,
    val errorMessage: String? = null,
    val qrErrorMessage: String? = null,
    val comparison: PortfolioComparison? = null,
    val aiComparisonState: AiAnalysisUiState<AiPortfolioComparisonReport> = AiAnalysisUiState.Idle,
    val showAiComparisonSheet: Boolean = false,
    val comparisonHistory: List<AiPortfolioComparisonHistoryEntry> = emptyList(),
    val selectedComparisonHistoryId: Long? = null
)

@HiltViewModel
class OnChainWalletViewModel @Inject constructor(
    private val onChainRepository: OnChainPortfolioRepository,
    private val portfolioUseCase: PortfolioUseCase,
    private val aiAnalyzer: CryptoAiAnalyzer,
    private val aiHistoryRepository: AiAnalysisHistoryRepository,
    private val analyticsTracker: AnalyticsTracker = NoOpAnalyticsTracker
) : ViewModel() {

    private val _watchOnlyState = MutableStateFlow(WatchOnlyUiState())
    val watchOnlyState: StateFlow<WatchOnlyUiState> = _watchOnlyState.asStateFlow()

    private val _comparisonState = MutableStateFlow(ComparisonUiState())
    val comparisonState: StateFlow<ComparisonUiState> = _comparisonState.asStateFlow()

    private var diagnosticAiJob: Job? = null
    private var comparisonAiJob: Job? = null

    private val isPortuguese: Boolean
        get() = br.com.terras.app.common.defaultContentLocale().language.equals("pt", ignoreCase = true)

    init {
        viewModelScope.launch {
            portfolioUseCase.observeTransactions().collect { txs ->
                _comparisonState.update { state ->
                    state.copy(hasLocalPortfolioAssets = txs.isNotEmpty())
                }
            }
        }
        viewModelScope.launch {
            aiHistoryRepository.observeComparisonHistory().collect { history ->
                _comparisonState.update { state ->
                    state.copy(comparisonHistory = history)
                }
            }
        }
    }

    // -------------------------------------------------------------------------
    // Watch-Only Sheet Actions
    // -------------------------------------------------------------------------

    fun setWatchOnlyMode(mode: WatchOnlyMode) {
        _watchOnlyState.update { it.copy(mode = mode, fetchError = null) }
    }

    fun onWatchOnlyAddressChanged(raw: String) {
        val sanitized = ClipboardAddressReader.sanitizeInput(raw)
        val validation = WalletAddressValidator.validate(sanitized)
        _watchOnlyState.update {
            it.copy(
                addressInput = sanitized,
                validation = validation,
                fetchError = null,
                qrErrorMessage = null
            )
        }
    }

    fun onWatchOnlyQrError(message: String?) {
        _watchOnlyState.update { it.copy(qrErrorMessage = message ?: "") }
    }

    fun fetchWatchOnlyWallet() {
        val current = _watchOnlyState.value
        val valid = current.validation as? WalletValidationResult.Valid ?: return
        if (current.isFetching) return

        diagnosticAiJob?.cancel()
        viewModelScope.launch {
            _watchOnlyState.update {
                it.copy(
                    isFetching = true,
                    fetchError = null,
                    qrErrorMessage = null,
                    importedAssetCount = null,
                    aiDiagnosticState = AiAnalysisUiState.Idle
                )
            }

            onChainRepository.fetchWalletPortfolio(rawAddress = valid.normalizedAddress)
                .onSuccess { portfolio ->
                    // Privacy guarantee: immediately discard raw public address once extracted.
                    _watchOnlyState.update {
                        it.copy(
                            addressInput = "",
                            validation = WalletValidationResult.Empty,
                            isFetching = false,
                            fetchedPortfolio = portfolio
                        )
                    }
                    if (_watchOnlyState.value.mode == WatchOnlyMode.EPHEMERAL_INSIGHTS &&
                        portfolio.holdings.isNotEmpty()
                    ) {
                        requestOnChainAiDiagnostic(portfolio)
                    }
                }
                .onFailure { err ->
                    _watchOnlyState.update {
                        it.copy(
                            isFetching = false,
                            fetchError = err.localizedMessage?.takeIf { msg -> msg.isNotBlank() }
                                ?: if (isPortuguese) {
                                    "Não foi possível consultar os exploradores públicos agora."
                                } else {
                                    "Unable to query public blockchain explorers right now."
                                }
                        )
                    }
                }
        }
    }

    fun requestOnChainAiDiagnostic(portfolioOverride: OnChainPortfolio? = null) {
        val portfolio = portfolioOverride ?: _watchOnlyState.value.fetchedPortfolio ?: return
        if (portfolio.holdings.isEmpty()) return

        diagnosticAiJob?.cancel()
        diagnosticAiJob = viewModelScope.launch {
            _watchOnlyState.update { it.copy(aiDiagnosticState = AiAnalysisUiState.Loading) }
            try {
                val request = buildOnChainDiagnosticRequest(portfolio)
                var completed: AiOnChainDiagnosticReport? = null
                aiAnalyzer.analyzeOnChainWalletStream(request).collect { event ->
                    when (event) {
                        is AiAnalysisStreamEvent.Partial -> {
                            _watchOnlyState.update {
                                it.copy(aiDiagnosticState = AiAnalysisUiState.Streaming(event.partialData))
                            }
                        }
                        is AiAnalysisStreamEvent.Completed -> {
                            completed = event.data
                        }
                    }
                }
                val report = completed ?: throw IllegalStateException(
                    if (isPortuguese) "Resposta vazia da IA." else "Empty AI response."
                )
                _watchOnlyState.update {
                    it.copy(aiDiagnosticState = AiAnalysisUiState.Success(report))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _watchOnlyState.update {
                    it.copy(
                        aiDiagnosticState = AiAnalysisUiState.Error(
                            e.localizedMessage?.takeIf { m -> m.isNotBlank() }
                                ?: if (isPortuguese) {
                                    "Não foi possível gerar o diagnóstico com IA."
                                } else {
                                    "Unable to generate the AI diagnostic."
                                }
                        )
                    )
                }
            }
        }
    }

    fun confirmImportFromScratch(onCompleted: () -> Unit = {}) {
        val portfolio = _watchOnlyState.value.fetchedPortfolio ?: return
        if (portfolio.holdings.isEmpty() || _watchOnlyState.value.isImporting) return

        viewModelScope.launch {
            _watchOnlyState.update { it.copy(isImporting = true, fetchError = null) }
            try {
                val activeCurrency = br.com.terras.app.common.currentVsCurrency()
                val quotePerUsd = if (activeCurrency == "brl") portfolio.usdToBrlRate else 1.0
                val distinctAssets = portfolio.holdings
                    .map { it.coinGeckoId.trim().lowercase(Locale.US) }
                    .distinct()
                    .size
                portfolioUseCase.replacePortfolioWithOnChainHoldings(
                    holdings = portfolio.holdings,
                    quotePerUsd = quotePerUsd,
                    vsCurrency = activeCurrency
                )
                // Discard extracted on-chain state immediately after seeding the single portfolio
                _watchOnlyState.update {
                    it.copy(
                        addressInput = "",
                        validation = WalletValidationResult.Empty,
                        isImporting = false,
                        importedAssetCount = distinctAssets
                    )
                }
                onCompleted()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _watchOnlyState.update {
                    it.copy(
                        isImporting = false,
                        fetchError = e.localizedMessage?.takeIf { msg -> msg.isNotBlank() }
                            ?: if (isPortuguese) {
                                "Erro ao substituir o portfólio com os saldos importados."
                            } else {
                                "Error replacing portfolio with imported balances."
                            }
                    )
                }
            }
        }
    }

    fun resetWatchOnlySession(defaultMode: WatchOnlyMode = WatchOnlyMode.IMPORT_FROM_SCRATCH) {
        diagnosticAiJob?.cancel()
        _watchOnlyState.value = WatchOnlyUiState(mode = defaultMode)
    }

    // -------------------------------------------------------------------------
    // Portfolio Comparison Actions
    // -------------------------------------------------------------------------

    fun onComparisonTargetAddressChanged(raw: String) {
        val sanitized = ClipboardAddressReader.sanitizeInput(raw)
        _comparisonState.update {
            it.copy(
                targetAddressInput = sanitized,
                targetValidation = WalletAddressValidator.validate(sanitized),
                errorMessage = null,
                qrErrorMessage = null
            )
        }
    }

    fun onComparisonQrError(message: String?) {
        _comparisonState.update { it.copy(qrErrorMessage = message ?: "") }
    }

    fun resetComparison() {
        comparisonAiJob?.cancel()
        _comparisonState.update {
            it.copy(
                targetAddressInput = "",
                targetValidation = WalletValidationResult.Empty,
                isFetching = false,
                errorMessage = null,
                qrErrorMessage = null,
                comparison = null,
                aiComparisonState = AiAnalysisUiState.Idle,
                showAiComparisonSheet = false,
                selectedComparisonHistoryId = null
            )
        }
    }

    fun runPortfolioComparison() {
        val current = _comparisonState.value
        if (current.isFetching) return

        val validTarget = current.targetValidation as? WalletValidationResult.Valid ?: return

        analyticsTracker.track(
            AnalyticsEvent.PortfolioComparisonStarted(walletCount = 2)
        )

        comparisonAiJob?.cancel()
        viewModelScope.launch {
            _comparisonState.update {
                it.copy(
                    isFetching = true,
                    errorMessage = null,
                    qrErrorMessage = null,
                    aiComparisonState = AiAnalysisUiState.Idle,
                    selectedComparisonHistoryId = null
                )
            }

            try {
                val (localSide, targetSide) = supervisorScope {
                    val targetDeferred = async {
                        onChainRepository.fetchWalletPortfolio(
                            rawAddress = validTarget.normalizedAddress,
                            label = if (isPortuguese) "Carteira comparada" else "Compared wallet"
                        )
                    }
                    val targetPortfolio = targetDeferred.await().getOrThrow()
                    val currentPortfolioSide = buildLocalPortfolioComparisonSide(
                        usdToBrlRate = targetPortfolio.usdToBrlRate
                    ) ?: throw IllegalStateException(
                        if (isPortuguese) {
                            "Seu portfólio atual não possui posições abertas para comparar."
                        } else {
                            "Your current portfolio has no active positions to compare."
                        }
                    )
                    currentPortfolioSide to targetPortfolio.toComparisonSide()
                }

                val comparison = PortfolioComparisonCalculator.compare(localSide, targetSide)
                val existingSaved = _comparisonState.value.comparisonHistory
                    .firstOrNull { it.payloadSha256 == comparison.payloadSha256 }
                // Privacy guarantee: immediately discard raw public address after extraction.
                _comparisonState.update {
                    it.copy(
                        targetAddressInput = "",
                        targetValidation = WalletValidationResult.Empty,
                        isFetching = false,
                        comparison = comparison,
                        selectedComparisonHistoryId = existingSaved?.id,
                        aiComparisonState = if (existingSaved != null) {
                            AiAnalysisUiState.Success(
                                data = existingSaved.report,
                                fromCache = true,
                                analyzedAtMillis = existingSaved.createdAtMillis
                            )
                        } else {
                            AiAnalysisUiState.Idle
                        }
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _comparisonState.update {
                    it.copy(
                        isFetching = false,
                        errorMessage = e.localizedMessage?.takeIf { msg -> msg.isNotBlank() }
                            ?: if (isPortuguese) {
                                "Não foi possível carregar os dados para comparação."
                            } else {
                                "Unable to load portfolio data for comparison."
                            }
                    )
                }
            }
        }
    }

    fun openComparisonAiSheet() {
        val current = _comparisonState.value
        val comparison = current.comparison
        if (comparison == null) {
            val latest = current.comparisonHistory.firstOrNull() ?: return
            selectComparisonHistory(latest.id)
            return
        }

        _comparisonState.update { it.copy(showAiComparisonSheet = true) }

        when (current.aiComparisonState) {
            is AiAnalysisUiState.Loading,
            is AiAnalysisUiState.Streaming,
            is AiAnalysisUiState.Success -> return
            is AiAnalysisUiState.Idle,
            is AiAnalysisUiState.Error -> {
                val existingSaved = current.comparisonHistory
                    .firstOrNull { it.payloadSha256 == comparison.payloadSha256 }
                if (existingSaved != null && current.aiComparisonState is AiAnalysisUiState.Idle) {
                    _comparisonState.update {
                        it.copy(
                            selectedComparisonHistoryId = existingSaved.id,
                            aiComparisonState = AiAnalysisUiState.Success(
                                data = existingSaved.report,
                                fromCache = true,
                                analyzedAtMillis = existingSaved.createdAtMillis
                            )
                        )
                    }
                } else {
                    requestComparisonAiAnalysis()
                }
            }
        }
    }

    fun selectComparisonHistory(historyId: Long) {
        val entry = _comparisonState.value.comparisonHistory.firstOrNull { it.id == historyId } ?: return
        comparisonAiJob?.cancel()
        _comparisonState.update {
            it.copy(
                showAiComparisonSheet = true,
                selectedComparisonHistoryId = entry.id,
                aiComparisonState = AiAnalysisUiState.Success(
                    data = entry.report,
                    fromCache = true,
                    analyzedAtMillis = entry.createdAtMillis
                )
            )
        }
    }

    fun dismissComparisonAiSheet() {
        _comparisonState.update { it.copy(showAiComparisonSheet = false) }
    }

    fun requestComparisonAiAnalysis() {
        val comparison = _comparisonState.value.comparison ?: return
        comparisonAiJob?.cancel()
        comparisonAiJob = viewModelScope.launch {
            _comparisonState.update {
                it.copy(
                    showAiComparisonSheet = true,
                    aiComparisonState = AiAnalysisUiState.Loading,
                    selectedComparisonHistoryId = null
                )
            }
            try {
                val request = buildComparisonAiRequest(comparison)
                var completed: AiPortfolioComparisonReport? = null
                aiAnalyzer.comparePortfoliosStream(request).collect { event ->
                    when (event) {
                        is AiAnalysisStreamEvent.Partial -> {
                            _comparisonState.update {
                                it.copy(aiComparisonState = AiAnalysisUiState.Streaming(event.partialData))
                            }
                        }
                        is AiAnalysisStreamEvent.Completed -> {
                            completed = event.data
                        }
                    }
                }
                val report = completed ?: throw IllegalStateException(
                    if (isPortuguese) "Resposta vazia da IA." else "Empty AI response."
                )
                val nowMillis = System.currentTimeMillis()
                val isBrl = br.com.terras.app.common.currentVsCurrency().equals("brl", ignoreCase = true)
                val sideATotal = if (isBrl) formatBrl(comparison.sideA.totalValueBrl) else formatUsd(comparison.sideA.totalValueUsd)
                val sideBTotal = if (isBrl) formatBrl(comparison.sideB.totalValueBrl) else formatUsd(comparison.sideB.totalValueUsd)
                val savedEntry = runCatching {
                    aiHistoryRepository.saveComparisonAnalysis(
                        sideALabel = comparison.sideA.title,
                        sideBLabel = comparison.sideB.title,
                        sideBSubtitle = comparison.sideB.subtitle,
                        sideATotalFormatted = sideATotal,
                        sideBTotalFormatted = sideBTotal,
                        payloadSha256 = comparison.payloadSha256,
                        report = report,
                        createdAtMillis = nowMillis
                    )
                }.getOrNull()
                _comparisonState.update {
                    it.copy(
                        selectedComparisonHistoryId = savedEntry?.id,
                        aiComparisonState = AiAnalysisUiState.Success(
                            data = report,
                            fromCache = false,
                            analyzedAtMillis = savedEntry?.createdAtMillis ?: nowMillis
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _comparisonState.update {
                    it.copy(
                        aiComparisonState = AiAnalysisUiState.Error(
                            e.localizedMessage?.takeIf { m -> m.isNotBlank() }
                                ?: if (isPortuguese) {
                                    "Não foi possível gerar a análise comparativa com IA."
                                } else {
                                    "Unable to generate the AI comparative analysis."
                                }
                        )
                    )
                }
            }
        }
    }

    private suspend fun buildLocalPortfolioComparisonSide(usdToBrlRate: Double): PortfolioComparisonSide? {
        val txs = portfolioUseCase.observeTransactions().first()
        if (txs.isEmpty()) return null

        val coinIds = txs.map { it.coinId.trim().lowercase(Locale.US) }.filter { it.isNotEmpty() }.distinct()
        val quotes = portfolioUseCase.getMarketQuotes(coinIds).getOrDefault(emptyMap())
        val activeCurrency = br.com.terras.app.common.currentVsCurrency()
        val isBrl = activeCurrency.equals("brl", ignoreCase = true)
        val fx = usdToBrlRate.takeIf { it.isFinite() && it > 0.0 } ?: 5.20
        val snapshot = portfolioUseCase.buildSnapshot(
            transactions = txs,
            quotes = quotes,
            targetVsCurrency = activeCurrency,
            usdToBrlRate = fx
        )
        if (snapshot.holdings.isEmpty()) return null

        val holdings = snapshot.holdings.map { h ->
            val valueUsd = if (isBrl) h.currentValue / fx else h.currentValue
            val valueBrl = if (isBrl) h.currentValue else h.currentValue * fx
            val inferredNetwork = inferPrimaryNetworkForSymbol(h.symbol)
            OnChainHolding(
                coinGeckoId = h.coinId,
                symbol = h.symbol,
                name = h.name,
                imageUrl = h.imageUrl,
                network = inferredNetwork,
                quantity = h.quantity,
                unitPriceUsd = if (h.quantity > 0.0) valueUsd / h.quantity else 0.0,
                valueUsd = valueUsd,
                valueBrl = valueBrl,
                allocationPercent = h.allocationPercentage,
                isStablecoin = OnChainAssetClassifier.isStablecoin(h.symbol),
                category = OnChainAssetClassifier.classify(h.symbol, inferredNetwork)
            )
        }

        val totalUsd = holdings.sumOf { it.valueUsd }
        val totalBrl = holdings.sumOf { it.valueBrl }
        val chainAllocations = holdings.groupBy { it.network }.map { (net, list) ->
            val netUsd = list.sumOf { it.valueUsd }
            ChainAllocation(
                network = net,
                valueUsd = netUsd,
                valueBrl = netUsd * fx,
                allocationPercent = if (totalUsd > 0.0) (netUsd / totalUsd) * 100.0 else 0.0,
                assetCount = list.size
            )
        }.sortedByDescending { it.valueUsd }

        val l1Usd = chainAllocations.filter { it.network.layer == ChainLayer.L1 }.sumOf { it.valueUsd }
        val l2Usd = chainAllocations.filter { it.network.layer == ChainLayer.L2 }.sumOf { it.valueUsd }
        val stableUsd = holdings.filter { it.isStablecoin }.sumOf { it.valueUsd }

        return PortfolioComparisonSide(
            title = if (isPortuguese) "Meu Portfólio" else "My Portfolio",
            subtitle = if (isPortuguese) "Carteira local" else "Local portfolio",
            totalValueUsd = totalUsd,
            totalValueBrl = totalBrl,
            assetCount = holdings.size,
            l1Percent = if (totalUsd > 0.0) (l1Usd / totalUsd) * 100.0 else 0.0,
            l2Percent = if (totalUsd > 0.0) (l2Usd / totalUsd) * 100.0 else 0.0,
            stablecoinPercent = if (totalUsd > 0.0) (stableUsd / totalUsd) * 100.0 else 0.0,
            chainAllocations = chainAllocations,
            topHoldings = holdings
        )
    }

    private fun OnChainPortfolio.toComparisonSide(): PortfolioComparisonSide =
        PortfolioComparisonSide(
            title = label,
            subtitle = "$maskedAddress • ${networkFamily.name}",
            totalValueUsd = totalValueUsd,
            totalValueBrl = totalValueBrl,
            assetCount = holdings.size,
            l1Percent = l1AllocationPercent,
            l2Percent = l2AllocationPercent,
            stablecoinPercent = stablecoinPercent,
            chainAllocations = chainAllocations,
            topHoldings = holdings,
            activitySummary = activitySummary,
            failedChains = failedChains
        )

    private fun inferPrimaryNetworkForSymbol(symbol: String): BlockchainNetwork {
        return when (symbol.trim().uppercase(Locale.US)) {
            "BTC", "WBTC" -> BlockchainNetwork.BITCOIN
            "SOL", "JUP", "BONK", "WIF", "RAY" -> BlockchainNetwork.SOLANA
            "BNB", "CAKE" -> BlockchainNetwork.BNB_CHAIN
            "ARB", "GMX" -> BlockchainNetwork.ARBITRUM
            "OP" -> BlockchainNetwork.OPTIMISM
            "POL", "MATIC" -> BlockchainNetwork.POLYGON
            "AERO", "BRETT", "DEGEN" -> BlockchainNetwork.BASE
            else -> BlockchainNetwork.ETHEREUM
        }
    }

    private fun buildOnChainDiagnosticRequest(portfolio: OnChainPortfolio): AiOnChainDiagnosticRequest {
        val holdingsJson = buildJsonArray {
            portfolio.holdings.take(15).forEach { h ->
                add(
                    buildJsonObject {
                        put("symbol", h.symbol)
                        put("network", h.network.displayName)
                        put("layer", h.network.layer.name)
                        put("category", h.category.name)
                        put("allocPct", round1(h.allocationPercent))
                        put("usd", round2(h.valueUsd))
                    }
                )
            }
        }.toString()

        val chainsJson = buildJsonArray {
            portfolio.chainAllocations.forEach { c ->
                add(
                    buildJsonObject {
                        put("network", c.network.displayName)
                        put("layer", c.network.layer.name)
                        put("allocPct", round1(c.allocationPercent))
                        put("assets", c.assetCount)
                    }
                )
            }
        }.toString()

        return AiOnChainDiagnosticRequest(
            walletLabel = portfolio.maskedAddress,
            networkFamilyLabel = portfolio.networkFamily.name,
            totalValueUsdFormatted = formatUsd(portfolio.totalValueUsd),
            totalValueBrlFormatted = formatBrl(portfolio.totalValueBrl),
            l1AllocationPercent = portfolio.l1AllocationPercent,
            l2AllocationPercent = portfolio.l2AllocationPercent,
            stablecoinPercent = portfolio.stablecoinPercent,
            holdingsSummaryJson = holdingsJson,
            chainAllocationsSummaryJson = chainsJson,
            recentTransactionCount = portfolio.activitySummary.recentTransactionCount,
            estimatedFeesUsdFormatted = formatUsd(portfolio.activitySummary.estimatedFeesUsd),
            averageTxPerWeek = portfolio.activitySummary.averageTxPerWeek,
            payloadSha256 = portfolio.payloadSha256,
            languageTag = br.com.terras.app.common.defaultContentLocale().language
        )
    }

    private fun buildComparisonAiRequest(comparison: PortfolioComparison): AiPortfolioComparisonRequest {
        val payload = buildJsonObject {
            put("sideA", sideToJson(comparison.sideA))
            put("sideB", sideToJson(comparison.sideB))
            put("commonAssets", buildJsonArray {
                comparison.commonAssets.take(10).forEach { c ->
                    add(
                        buildJsonObject {
                            put("symbol", c.symbol)
                            put("pctA", round1(c.percentA))
                            put("pctB", round1(c.percentB))
                        }
                    )
                }
            })
            put("topDivergences", buildJsonArray {
                comparison.topDivergences.take(8).forEach { d ->
                    add(
                        buildJsonObject {
                            put("symbol", d.symbol)
                            put("pctA", round1(d.percentA))
                            put("pctB", round1(d.percentB))
                            put("deltaPct", round1(d.deltaPercent))
                        }
                    )
                }
            })
        }.toString()

        return AiPortfolioComparisonRequest(
            sideALabel = comparison.sideA.title,
            sideBLabel = comparison.sideB.title,
            comparisonSummaryJson = payload,
            payloadSha256 = comparison.payloadSha256,
            languageTag = br.com.terras.app.common.defaultContentLocale().language
        )
    }

    private fun sideToJson(side: PortfolioComparisonSide): JsonObject = buildJsonObject {
        put("title", side.title)
        put("totalUsd", round2(side.totalValueUsd))
        put("totalBrl", round2(side.totalValueBrl))
        put("assetCount", side.assetCount)
        put("l1Pct", round1(side.l1Percent))
        put("l2Pct", round1(side.l2Percent))
        put("stablecoinPct", round1(side.stablecoinPercent))
        put("topAssets", buildJsonArray {
            side.topHoldings.take(8).forEach { h ->
                add(
                    buildJsonObject {
                        put("symbol", h.symbol)
                        put("category", h.category.name)
                        put("network", h.network.displayName)
                        put("allocPct", round1(h.allocationPercent))
                    }
                )
            }
        })
    }

    private fun round1(value: Double): Double = kotlin.math.round(value * 10.0) / 10.0
    private fun round2(value: Double): Double = kotlin.math.round(value * 100.0) / 100.0

    override fun onCleared() {
        super.onCleared()
        diagnosticAiJob?.cancel()
        comparisonAiJob?.cancel()
    }

    companion object {
        fun formatUsd(value: Double): String {
            val nf = NumberFormat.getCurrencyInstance(Locale.US)
            nf.currency = Currency.getInstance("USD")
            return nf.format(value)
        }

        fun formatBrl(value: Double): String {
            val nf = NumberFormat.getCurrencyInstance(Locale("pt", "BR"))
            nf.currency = Currency.getInstance("BRL")
            return nf.format(value)
        }
    }
}
