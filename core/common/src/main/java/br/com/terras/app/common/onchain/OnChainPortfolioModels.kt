package br.com.terras.app.common.onchain

import java.util.Locale
import kotlin.math.abs

enum class ChainLayer {
    L1,
    L2
}

enum class BlockchainNetwork(
    val id: String,
    val displayName: String,
    val layer: ChainLayer,
    val family: WalletNetworkFamily,
    val nativeSymbol: String,
    val nativeName: String,
    val nativeCoinGeckoId: String
) {
    ETHEREUM(
        id = "ethereum",
        displayName = "Ethereum",
        layer = ChainLayer.L1,
        family = WalletNetworkFamily.EVM,
        nativeSymbol = "ETH",
        nativeName = "Ethereum",
        nativeCoinGeckoId = "ethereum"
    ),
    ARBITRUM(
        id = "arbitrum",
        displayName = "Arbitrum",
        layer = ChainLayer.L2,
        family = WalletNetworkFamily.EVM,
        nativeSymbol = "ETH",
        nativeName = "Ethereum",
        nativeCoinGeckoId = "ethereum"
    ),
    OPTIMISM(
        id = "optimism",
        displayName = "Optimism",
        layer = ChainLayer.L2,
        family = WalletNetworkFamily.EVM,
        nativeSymbol = "ETH",
        nativeName = "Ethereum",
        nativeCoinGeckoId = "ethereum"
    ),
    POLYGON(
        id = "polygon",
        displayName = "Polygon",
        layer = ChainLayer.L2,
        family = WalletNetworkFamily.EVM,
        nativeSymbol = "POL",
        nativeName = "POL (ex-MATIC)",
        nativeCoinGeckoId = "polygon-ecosystem-token"
    ),
    BASE(
        id = "base",
        displayName = "Base",
        layer = ChainLayer.L2,
        family = WalletNetworkFamily.EVM,
        nativeSymbol = "ETH",
        nativeName = "Ethereum",
        nativeCoinGeckoId = "ethereum"
    ),
    BNB_CHAIN(
        id = "bsc",
        displayName = "BNB Chain",
        layer = ChainLayer.L1,
        family = WalletNetworkFamily.EVM,
        nativeSymbol = "BNB",
        nativeName = "BNB",
        nativeCoinGeckoId = "binancecoin"
    ),
    BITCOIN(
        id = "bitcoin",
        displayName = "Bitcoin",
        layer = ChainLayer.L1,
        family = WalletNetworkFamily.BITCOIN,
        nativeSymbol = "BTC",
        nativeName = "Bitcoin",
        nativeCoinGeckoId = "bitcoin"
    ),
    SOLANA(
        id = "solana",
        displayName = "Solana",
        layer = ChainLayer.L1,
        family = WalletNetworkFamily.SOLANA,
        nativeSymbol = "SOL",
        nativeName = "Solana",
        nativeCoinGeckoId = "solana"
    );

    companion object {
        val evmNetworks: List<BlockchainNetwork> = entries.filter { it.family == WalletNetworkFamily.EVM }
    }
}

enum class OnChainAssetCategory {
    L1,
    L2,
    STABLECOIN,
    DEFI,
    MEMECOIN,
    OTHER
}

data class OnChainHolding(
    val coinGeckoId: String,
    val symbol: String,
    val name: String,
    val imageUrl: String = "",
    val network: BlockchainNetwork,
    val quantity: Double,
    val unitPriceUsd: Double,
    val valueUsd: Double,
    val valueBrl: Double,
    val allocationPercent: Double,
    val isStablecoin: Boolean,
    val category: OnChainAssetCategory
)

data class ChainAllocation(
    val network: BlockchainNetwork,
    val valueUsd: Double,
    val valueBrl: Double,
    val allocationPercent: Double,
    val assetCount: Int
)

data class OnChainActivitySummary(
    val recentTransactionCount: Int,
    val estimatedFeesUsd: Double,
    val activeDaysWindow: Int,
    val averageTxPerWeek: Double,
    val lastTransactionTimestampMillis: Long? = null
)

/**
 * Ephemeral on-chain snapshot. Never stores raw public addresses; only a masked label
 * and a SHA-256 digest of the aggregated payload for token-saving AI caching.
 */
data class OnChainPortfolio(
    val label: String,
    val maskedAddress: String,
    val networkFamily: WalletNetworkFamily,
    val totalValueUsd: Double,
    val totalValueBrl: Double,
    val usdToBrlRate: Double,
    val holdings: List<OnChainHolding>,
    val chainAllocations: List<ChainAllocation>,
    val l1AllocationPercent: Double,
    val l2AllocationPercent: Double,
    val stablecoinPercent: Double,
    val activitySummary: OnChainActivitySummary,
    val queriedChains: List<BlockchainNetwork>,
    val failedChains: List<BlockchainNetwork> = emptyList(),
    val filteredSpamCount: Int = 0,
    val fromCache: Boolean = false,
    val fetchedAtMillis: Long = System.currentTimeMillis(),
    val payloadSha256: String = ""
) {
    val hasPartialFailure: Boolean
        get() = failedChains.isNotEmpty()
}

data class ComparisonAssetAllocation(
    val symbol: String,
    val name: String,
    val coinGeckoId: String,
    val percentA: Double,
    val percentB: Double,
    val valueUsdA: Double,
    val valueUsdB: Double
) {
    val deltaPercent: Double
        get() = percentA - percentB
}

data class PortfolioComparisonSide(
    val title: String,
    val subtitle: String,
    val totalValueUsd: Double,
    val totalValueBrl: Double,
    val assetCount: Int,
    val l1Percent: Double,
    val l2Percent: Double,
    val stablecoinPercent: Double,
    val chainAllocations: List<ChainAllocation>,
    val topHoldings: List<OnChainHolding>,
    val activitySummary: OnChainActivitySummary? = null,
    val failedChains: List<BlockchainNetwork> = emptyList()
)

data class PortfolioComparison(
    val sideA: PortfolioComparisonSide,
    val sideB: PortfolioComparisonSide,
    val totalDifferenceUsd: Double,
    val totalDifferenceBrl: Double,
    val commonAssets: List<ComparisonAssetAllocation>,
    val topDivergences: List<ComparisonAssetAllocation>,
    val payloadSha256: String
)

object OnChainAssetClassifier {
    private val STABLECOIN_SYMBOLS = setOf(
        "USDT", "USDC", "DAI", "FDUSD", "TUSD", "USDE", "USDS", "FRAX", "LUSD", "PYUSD", "CRVUSD", "GHO", "EURC", "BRZ"
    )
    private val DEFI_SYMBOLS = setOf(
        "UNI", "AAVE", "LDO", "MKR", "CRV", "SNX", "COMP", "LINK", "SUSHI", "PENDLE", "GMX", "CAKE", "JUP", "RAY", "AERO", "ENA"
    )
    private val MEMECOIN_SYMBOLS = setOf(
        "DOGE", "SHIB", "PEPE", "WIF", "BONK", "FLOKI", "BRETT", "DEGEN", "POPCAT", "BOME", "MEME"
    )
    private val L2_TOKEN_SYMBOLS = setOf(
        "ARB", "OP", "POL", "MATIC", "STRK", "ZK", "MNT", "IMX", "METIS"
    )

    fun isStablecoin(symbol: String): Boolean =
        symbol.trim().uppercase(Locale.US) in STABLECOIN_SYMBOLS

    fun classify(symbol: String, network: BlockchainNetwork): OnChainAssetCategory {
        val upper = symbol.trim().uppercase(Locale.US)
        return when {
            upper in STABLECOIN_SYMBOLS -> OnChainAssetCategory.STABLECOIN
            upper in MEMECOIN_SYMBOLS -> OnChainAssetCategory.MEMECOIN
            upper in DEFI_SYMBOLS -> OnChainAssetCategory.DEFI
            upper in L2_TOKEN_SYMBOLS -> OnChainAssetCategory.L2
            upper == network.nativeSymbol && network.layer == ChainLayer.L2 -> OnChainAssetCategory.L2
            upper in setOf("BTC", "ETH", "SOL", "BNB", "AVAX", "ADA", "DOT", "ATOM", "SUI", "APT", "TON", "XRP", "TRX") ->
                OnChainAssetCategory.L1
            network.layer == ChainLayer.L2 -> OnChainAssetCategory.L2
            else -> OnChainAssetCategory.OTHER
        }
    }
}

object PortfolioComparisonCalculator {

    fun compare(
        sideA: PortfolioComparisonSide,
        sideB: PortfolioComparisonSide
    ): PortfolioComparison {
        val groupedA = aggregateBySymbol(sideA.topHoldings, sideA.totalValueUsd)
        val groupedB = aggregateBySymbol(sideB.topHoldings, sideB.totalValueUsd)

        val allSymbols = (groupedA.keys + groupedB.keys).distinct()
        val comparisons = allSymbols.map { symbol ->
            val a = groupedA[symbol]
            val b = groupedB[symbol]
            ComparisonAssetAllocation(
                symbol = symbol,
                name = a?.name ?: b?.name ?: symbol,
                coinGeckoId = a?.coinGeckoId ?: b?.coinGeckoId ?: symbol.lowercase(Locale.US),
                percentA = a?.percent ?: 0.0,
                percentB = b?.percent ?: 0.0,
                valueUsdA = a?.valueUsd ?: 0.0,
                valueUsdB = b?.valueUsd ?: 0.0
            )
        }

        val commonAssets = comparisons
            .filter { it.percentA > 0.0 && it.percentB > 0.0 }
            .sortedByDescending { it.percentA + it.percentB }

        val topDivergences = comparisons
            .filter { abs(it.deltaPercent) >= 1.0 }
            .sortedByDescending { abs(it.deltaPercent) }
            .take(8)

        val digestInput = buildString {
            append(sideA.title).append('|').append(String.format(Locale.US, "%.2f", sideA.totalValueUsd))
            append('|').append(sideB.title).append('|').append(String.format(Locale.US, "%.2f", sideB.totalValueUsd))
            comparisons.sortedBy { it.symbol }.forEach { item ->
                append(';').append(item.symbol)
                    .append(':').append(String.format(Locale.US, "%.1f", item.percentA))
                    .append('/').append(String.format(Locale.US, "%.1f", item.percentB))
            }
        }

        return PortfolioComparison(
            sideA = sideA,
            sideB = sideB,
            totalDifferenceUsd = sideA.totalValueUsd - sideB.totalValueUsd,
            totalDifferenceBrl = sideA.totalValueBrl - sideB.totalValueBrl,
            commonAssets = commonAssets,
            topDivergences = topDivergences,
            payloadSha256 = WalletAddressValidator.sha256Hex(digestInput)
        )
    }

    private data class AggregatedSymbol(
        val symbol: String,
        val name: String,
        val coinGeckoId: String,
        val valueUsd: Double,
        val percent: Double
    )

    private fun aggregateBySymbol(
        holdings: List<OnChainHolding>,
        totalValueUsd: Double
    ): Map<String, AggregatedSymbol> {
        if (holdings.isEmpty()) return emptyMap()
        return holdings
            .groupBy { it.symbol.trim().uppercase(Locale.US) }
            .mapValues { (symbol, items) ->
                val sumUsd = items.sumOf { it.valueUsd }
                val pct = if (totalValueUsd > 0.0) {
                    (sumUsd / totalValueUsd) * 100.0
                } else {
                    items.sumOf { it.allocationPercent }
                }
                val representative = items.maxByOrNull { it.valueUsd } ?: items.first()
                AggregatedSymbol(
                    symbol = symbol,
                    name = representative.name,
                    coinGeckoId = representative.coinGeckoId,
                    valueUsd = sumUsd,
                    percent = pct
                )
            }
    }
}
