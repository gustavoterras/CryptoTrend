package br.com.terras.app.portfolio.presentation.onchain

import br.com.terras.app.common.ai.AiAnalysisHistoryRepository
import br.com.terras.app.common.ai.AiAnalysisStreamEvent
import br.com.terras.app.common.ai.AiAnalysisUiState
import br.com.terras.app.common.ai.AiChartAnalysisReport
import br.com.terras.app.common.ai.AiChartAnalysisRequest
import br.com.terras.app.common.ai.AiChartHistoryEntry
import br.com.terras.app.common.ai.AiEducationalPill
import br.com.terras.app.common.ai.AiFollowUpTurn
import br.com.terras.app.common.ai.AiOnChainDiagnosticReport
import br.com.terras.app.common.ai.AiOnChainDiagnosticRequest
import br.com.terras.app.common.ai.AiPortfolioAnalysisReport
import br.com.terras.app.common.ai.AiPortfolioAnalysisRequest
import br.com.terras.app.common.ai.AiPortfolioComparisonHistoryEntry
import br.com.terras.app.common.ai.AiPortfolioComparisonReport
import br.com.terras.app.common.ai.AiPortfolioComparisonRequest
import br.com.terras.app.common.ai.AiPortfolioHealth
import br.com.terras.app.common.ai.AiPortfolioHistoryEntry
import br.com.terras.app.common.ai.CryptoAiAnalyzer
import br.com.terras.app.common.onchain.BlockchainNetwork
import br.com.terras.app.common.onchain.OnChainActivitySummary
import br.com.terras.app.common.onchain.OnChainAssetCategory
import br.com.terras.app.common.onchain.OnChainHolding
import br.com.terras.app.common.onchain.OnChainPortfolio
import br.com.terras.app.common.onchain.WalletNetworkFamily
import br.com.terras.app.common.onchain.WalletSecurityBlockReason
import br.com.terras.app.common.onchain.WalletValidationResult
import br.com.terras.app.database.portfolio.PortfolioTransactionRecord
import br.com.terras.app.database.portfolio.PortfolioTransactionType
import br.com.terras.app.onchain.repository.OnChainPortfolioRepository
import br.com.terras.app.portfolio.domain.PortfolioCalculator
import br.com.terras.app.portfolio.domain.PortfolioUseCase
import br.com.terras.app.portfolio.domain.model.PortfolioEvolutionPeriod
import br.com.terras.app.portfolio.domain.model.PortfolioEvolutionVO
import br.com.terras.app.portfolio.domain.model.PortfolioMarketQuote
import br.com.terras.app.portfolio.domain.model.PortfolioSnapshot
import br.com.terras.app.portfolio.domain.model.SelectableCoinVO
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OnChainWalletViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    private val validEvmA = "0xd8dA6BF26964aF9D7eEd9e03E53415D37aA96045"
    private val validEvmB = "0x742d35Cc6634C0532925a3b844Bc454e4438f44e"

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private class FakeComparisonAiHistoryRepository : AiAnalysisHistoryRepository {
        private val comparisons = MutableStateFlow<List<AiPortfolioComparisonHistoryEntry>>(emptyList())
        private var nextId = 1L

        override fun currentDayKey(): String = "2026-12-06"
        override fun observeChartHistoryToday(coinId: String): Flow<List<AiChartHistoryEntry>> =
            MutableStateFlow(emptyList())
        override suspend fun getChartHistoryToday(coinId: String): List<AiChartHistoryEntry> = emptyList()
        override suspend fun purgeExpiredChartHistory() = Unit
        override suspend fun saveChartAnalysis(
            coinId: String,
            coinSymbol: String,
            timeframeLabel: String,
            chartTypeLabel: String,
            priceFormatted: String,
            report: AiChartAnalysisReport,
            createdAtMillis: Long
        ): AiChartHistoryEntry = throw UnsupportedOperationException()
        override suspend fun updateChartFollowUps(historyId: Long, followUpTurns: List<AiFollowUpTurn>) = Unit
        override fun observePortfolioHistory(): Flow<List<AiPortfolioHistoryEntry>> =
            MutableStateFlow(emptyList())
        override suspend fun getPortfolioHistory(): List<AiPortfolioHistoryEntry> = emptyList()
        override suspend fun savePortfolioAnalysis(
            totalBalanceFormatted: String,
            totalInvestedFormatted: String,
            totalPnLFormatted: String,
            unrealizedPnLPercentFormatted: String,
            assetCount: Int,
            transactionCount: Int,
            report: AiPortfolioAnalysisReport,
            createdAtMillis: Long
        ): AiPortfolioHistoryEntry = throw UnsupportedOperationException()
        override suspend fun updatePortfolioFollowUps(historyId: Long, followUpTurns: List<AiFollowUpTurn>) = Unit
        override suspend fun buildPortfolioHistoricalSummary(maxEntries: Int): List<String> = emptyList()

        override fun observeComparisonHistory(): Flow<List<AiPortfolioComparisonHistoryEntry>> = comparisons
        override suspend fun getComparisonHistory(): List<AiPortfolioComparisonHistoryEntry> = comparisons.value
        override suspend fun saveComparisonAnalysis(
            sideALabel: String,
            sideBLabel: String,
            sideBSubtitle: String,
            sideATotalFormatted: String,
            sideBTotalFormatted: String,
            payloadSha256: String,
            report: AiPortfolioComparisonReport,
            createdAtMillis: Long
        ): AiPortfolioComparisonHistoryEntry {
            val entry = AiPortfolioComparisonHistoryEntry(
                id = nextId++,
                createdAtMillis = createdAtMillis,
                sideALabel = sideALabel,
                sideBLabel = sideBLabel,
                sideBSubtitle = sideBSubtitle,
                sideATotalFormatted = sideATotalFormatted,
                sideBTotalFormatted = sideBTotalFormatted,
                payloadSha256 = payloadSha256,
                report = report
            )
            comparisons.value = listOf(entry) + comparisons.value
            return entry
        }
    }

    private class FakeOnChainRepo(
        private val portfolioProvider: (String, String?) -> Result<OnChainPortfolio>
    ) : OnChainPortfolioRepository {
        var fetchCalls = 0
        override suspend fun fetchWalletPortfolio(
            rawAddress: String,
            label: String?,
            forceRefresh: Boolean
        ): Result<OnChainPortfolio> {
            fetchCalls++
            return portfolioProvider(rawAddress, label)
        }

        override fun clearEphemeralCache() = Unit
    }

    private class FakePortfolioUseCase : PortfolioUseCase {
        val transactions = MutableStateFlow<List<PortfolioTransactionRecord>>(emptyList())
        var replacedHoldings: List<OnChainHolding>? = null

        private val calculator = PortfolioCalculator()

        override fun observeTransactions(): Flow<List<PortfolioTransactionRecord>> = transactions
        override fun buildSnapshot(
            transactions: List<PortfolioTransactionRecord>,
            quotes: Map<String, PortfolioMarketQuote>,
            locale: Locale,
            targetVsCurrency: String,
            usdToBrlRate: Double?
        ): PortfolioSnapshot = calculator.calculate(
            transactions = transactions,
            quotes = quotes,
            locale = locale,
            targetVsCurrency = targetVsCurrency,
            usdToBrlRate = usdToBrlRate
        )

        override fun buildEvolutionChart(
            transactions: List<PortfolioTransactionRecord>,
            priceSeriesByCoin: Map<String, List<Pair<Long, Double>>>,
            quotes: Map<String, PortfolioMarketQuote>,
            period: PortfolioEvolutionPeriod,
            locale: Locale,
            targetVsCurrency: String,
            usdToBrlRate: Double?
        ): PortfolioEvolutionVO = throw UnsupportedOperationException()

        override fun canApplyTimelineMutation(
            transactions: List<PortfolioTransactionRecord>,
            coinId: String,
            candidateTransaction: PortfolioTransactionRecord?,
            excludingTransactionId: Long?
        ): Boolean = true

        override suspend fun getMarketQuotes(coinIds: List<String>): Result<Map<String, PortfolioMarketQuote>> =
            Result.success(emptyMap())

        override suspend fun getCoinsMarketCharts(
            coinIds: List<String>,
            days: Int
        ): Result<Map<String, List<Pair<Long, Double>>>> = Result.success(emptyMap())

        override suspend fun getTopSelectableCoins(): Result<List<SelectableCoinVO>> = Result.success(emptyList())
        override suspend fun searchSelectableCoins(query: String): Result<List<SelectableCoinVO>> = Result.success(emptyList())
        override suspend fun insertTransaction(record: PortfolioTransactionRecord): Long = 1L
        override suspend fun updateTransaction(record: PortfolioTransactionRecord) = Unit
        override suspend fun deleteTransaction(id: Long) = Unit
        override suspend fun replacePortfolioWithOnChainHoldings(
            holdings: List<OnChainHolding>,
            quotePerUsd: Double,
            vsCurrency: String
        ) {
            replacedHoldings = holdings
        }
    }

    private class FakeAiAnalyzer : CryptoAiAnalyzer {
        override suspend fun analyzeChart(request: AiChartAnalysisRequest): AiChartAnalysisReport =
            throw UnsupportedOperationException()

        override suspend fun analyzePortfolio(request: AiPortfolioAnalysisRequest): AiPortfolioAnalysisReport =
            throw UnsupportedOperationException()

        override fun analyzeOnChainWalletStream(
            request: AiOnChainDiagnosticRequest
        ): Flow<AiAnalysisStreamEvent<AiOnChainDiagnosticReport>> = flow {
            emit(
                AiAnalysisStreamEvent.Completed(
                    AiOnChainDiagnosticReport(
                        headline = "Carteira concentrada em ETH",
                        diversificationScore = 6,
                        healthRating = AiPortfolioHealth.BALANCED,
                        assetConcentrationSummary = "ETH representa 100%.",
                        omnichainDistributionSummary = "Predominância em L1.",
                        behaviorAndGasSummary = "Baixa frequência de transações.",
                        structuralRisks = listOf("Concentração em ativo único."),
                        educationalPills = listOf(
                            AiEducationalPill("Camada L1", "L1", "Redes base como Ethereum.")
                        ),
                        disclaimer = "Conteúdo educacional."
                    )
                )
            )
        }

        override fun comparePortfoliosStream(
            request: AiPortfolioComparisonRequest
        ): Flow<AiAnalysisStreamEvent<AiPortfolioComparisonReport>> = flow {
            emit(
                AiAnalysisStreamEvent.Completed(
                    AiPortfolioComparisonReport(
                        headline = "Comparação de perfil L1 vs Stablecoin",
                        structuralRiskDifference = "Carteira A tem menor volatilidade.",
                        liquidityAndStablecoinDifference = "Carteira A mantém reserva estável.",
                        sectorAndNetworkDifference = "Ambas operam em EVM.",
                        sideAStrengths = listOf("Maior liquidez imediata"),
                        sideBStrengths = listOf("Maior exposição a ativos L1"),
                        educationalPills = listOf(
                            AiEducationalPill("Stablecoins", "Stablecoin", "Reserva pareada ao dólar.")
                        ),
                        disclaimer = "Conteúdo educacional."
                    )
                )
            )
        }
    }

    private fun samplePortfolio(label: String, symbol: String, usd: Double): OnChainPortfolio =
        OnChainPortfolio(
            label = label,
            maskedAddress = "0xd8dA...6045",
            networkFamily = WalletNetworkFamily.EVM,
            totalValueUsd = usd,
            totalValueBrl = usd * 5.0,
            usdToBrlRate = 5.0,
            holdings = listOf(
                OnChainHolding(
                    coinGeckoId = if (symbol == "ETH") "ethereum" else "usd-coin",
                    symbol = symbol,
                    name = symbol,
                    network = BlockchainNetwork.ETHEREUM,
                    quantity = if (symbol == "ETH") usd / 2000.0 else usd,
                    unitPriceUsd = if (symbol == "ETH") 2000.0 else 1.0,
                    valueUsd = usd,
                    valueBrl = usd * 5.0,
                    allocationPercent = 100.0,
                    isStablecoin = symbol == "USDC",
                    category = if (symbol == "USDC") OnChainAssetCategory.STABLECOIN else OnChainAssetCategory.L1
                )
            ),
            chainAllocations = emptyList(),
            l1AllocationPercent = 100.0,
            l2AllocationPercent = 0.0,
            stablecoinPercent = if (symbol == "USDC") 100.0 else 0.0,
            activitySummary = OnChainActivitySummary(3, 4.2, 14, 1.5),
            queriedChains = listOf(BlockchainNetwork.ETHEREUM),
            payloadSha256 = "hash_$label"
        )

    @Test
    fun `blocks seed phrase input and never invokes onchain repository`() = runTest {
        val repo = FakeOnChainRepo { _, _ -> error("Should not be called") }
        val vm = OnChainWalletViewModel(
            repo,
            FakePortfolioUseCase(),
            FakeAiAnalyzer(),
            FakeComparisonAiHistoryRepository()
        )

        vm.onWatchOnlyAddressChanged("abandon ability able about above absent absorb abstract absurd abuse access accident")
        vm.fetchWatchOnlyWallet()
        advanceUntilIdle()

        val validation = vm.watchOnlyState.value.validation
        assertTrue(validation is WalletValidationResult.SecurityBlocked)
        assertEquals(WalletSecurityBlockReason.SEED_PHRASE, (validation as WalletValidationResult.SecurityBlocked).reason)
        assertEquals(0, repo.fetchCalls)
    }

    @Test
    fun `discards raw address immediately after fetch and replaces single portfolio on confirm`() = runTest {
        val useCase = FakePortfolioUseCase()
        val repo = FakeOnChainRepo { _, _ -> Result.success(samplePortfolio("Wallet", "ETH", 4_000.0)) }
        val vm = OnChainWalletViewModel(
            repo,
            useCase,
            FakeAiAnalyzer(),
            FakeComparisonAiHistoryRepository()
        )

        vm.onWatchOnlyAddressChanged(validEvmA)
        vm.fetchWatchOnlyWallet()
        advanceUntilIdle()

        // Privacy guarantee: raw public address is cleared immediately once extracted
        assertEquals("", vm.watchOnlyState.value.addressInput)
        assertNotNull(vm.watchOnlyState.value.fetchedPortfolio)

        var completedCallback = false
        vm.confirmImportFromScratch { completedCallback = true }
        advanceUntilIdle()

        assertTrue(completedCallback)
        assertEquals(1, useCase.replacedHoldings?.size)
        assertEquals("ETH", useCase.replacedHoldings?.first()?.symbol)
    }

    @Test
    fun `compares current portfolio against another wallet, discards address, saves AI comparison and opens sheet`() = runTest {
        val useCase = FakePortfolioUseCase().apply {
            transactions.value = listOf(
                PortfolioTransactionRecord(
                    id = 1L,
                    coinId = "usd-coin",
                    coinSymbol = "USDC",
                    coinName = "USD Coin",
                    coinImageUrl = "",
                    type = PortfolioTransactionType.BUY,
                    quantity = 5_000.0,
                    unitPrice = 1.0,
                    timestamp = 1_700_000_000_000L
                )
            )
        }
        val repo = FakeOnChainRepo { _, label ->
            Result.success(samplePortfolio(label ?: "Compared wallet", "ETH", 8_000.0))
        }
        val historyRepo = FakeComparisonAiHistoryRepository()
        val vm = OnChainWalletViewModel(repo, useCase, FakeAiAnalyzer(), historyRepo)
        advanceUntilIdle()

        assertTrue(vm.comparisonState.value.hasLocalPortfolioAssets)

        vm.onComparisonTargetAddressChanged(validEvmB)
        vm.runPortfolioComparison()
        advanceUntilIdle()

        assertEquals("", vm.comparisonState.value.targetAddressInput)
        assertNotNull(vm.comparisonState.value.comparison)
        assertEquals(1, vm.comparisonState.value.comparison!!.sideA.assetCount)
        assertEquals(1, vm.comparisonState.value.comparison!!.sideB.assetCount)

        vm.openComparisonAiSheet()
        advanceUntilIdle()

        val state = vm.comparisonState.value
        assertTrue(state.showAiComparisonSheet)
        assertEquals(1, state.comparisonHistory.size)
        assertNotNull(state.selectedComparisonHistoryId)
        val aiState = state.aiComparisonState
        assertTrue(aiState is AiAnalysisUiState.Success)
        assertEquals(
            "Comparação de perfil L1 vs Stablecoin",
            (aiState as AiAnalysisUiState.Success).data.headline
        )
    }
}
