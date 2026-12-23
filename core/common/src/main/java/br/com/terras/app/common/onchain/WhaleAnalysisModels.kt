package br.com.terras.app.common.onchain

import br.com.terras.app.common.currentCurrencySymbol
import br.com.terras.app.common.localeForVsCurrency
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import java.util.Locale

enum class WhaleDirection {
    EXCHANGE_INFLOW,
    EXCHANGE_OUTFLOW,
    WHALE_TO_WHALE,
    UNKNOWN
}

enum class WhaleSentiment {
    ACCUMULATION,
    NEUTRAL,
    DISTRIBUTION
}

enum class WhaleThresholdUsd(
    val minUsd: Double,
    val label: String
) {
    USD_50K(50_000.0, "$50k"),
    USD_100K(100_000.0, "$100k"),
    USD_500K(500_000.0, "$500k"),
    USD_1M(1_000_000.0, "$1M"),
    USD_5M(5_000_000.0, "$5M");

    companion object {
        val DEFAULT: WhaleThresholdUsd = USD_100K

        fun fromMinUsd(value: Double): WhaleThresholdUsd =
            entries.minByOrNull { kotlin.math.abs(it.minUsd - value) } ?: DEFAULT
    }
}

enum class WhaleWalletCategory {
    EXCHANGE,
    TREASURY,
    CUSTOM
}

enum class OrderBookWallSide {
    BID,
    ASK
}

data class WhaleTransaction(
    val txHash: String,
    val network: BlockchainNetwork,
    val coinSymbol: String,
    val quantity: Double,
    val amountUsd: Double,
    val direction: WhaleDirection,
    val fromAddress: String,
    val fromLabel: String? = null,
    val toAddress: String,
    val toLabel: String? = null,
    val timestampMillis: Long? = null,
    val explorerUrl: String,
    val isConfirmed: Boolean = true
)

data class ExchangeFlowSummary(
    val inflowUsd: Double,
    val outflowUsd: Double,
    val netFlowUsd: Double,
    val inflowCount: Int,
    val outflowCount: Int,
    val whaleToWhaleUsd: Double,
    val whaleToWhaleCount: Int,
    val sentiment: WhaleSentiment
) {
    val totalExchangeVolumeUsd: Double
        get() = inflowUsd + outflowUsd

    val outflowRatio: Float
        get() {
            val total = totalExchangeVolumeUsd
            if (total <= 0.0) return 0.5f
            return (outflowUsd / total).toFloat().coerceIn(0f, 1f)
        }

    companion object {
        val EMPTY = ExchangeFlowSummary(
            inflowUsd = 0.0,
            outflowUsd = 0.0,
            netFlowUsd = 0.0,
            inflowCount = 0,
            outflowCount = 0,
            whaleToWhaleUsd = 0.0,
            whaleToWhaleCount = 0,
            sentiment = WhaleSentiment.NEUTRAL
        )
    }
}

data class OrderBookWhaleWall(
    val side: OrderBookWallSide,
    val price: Double,
    val priceFormatted: String,
    val size: Double,
    val sizeFormatted: String,
    val notionalUsd: Double,
    val distancePercentFromSpot: Double,
    val medianMultiple: Double
)

data class OrderBookDepthPoint(
    val side: OrderBookWallSide,
    val price: Double,
    val priceFormatted: String,
    val levelNotionalUsd: Double,
    val cumulativeUsd: Double,
    val distancePercentFromSpot: Double,
    val medianMultiple: Double,
    val isWhaleWall: Boolean
)

data class OrderBookWhaleWalls(
    val pairSymbol: String,
    val bidWalls: List<OrderBookWhaleWall>,
    val askWalls: List<OrderBookWhaleWall>,
    val totalBidDepthUsd: Double,
    val totalAskDepthUsd: Double,
    val bidDominancePercent: Int,
    val askDominancePercent: Int,
    val spotPriceUsd: Double,
    val isLive: Boolean,
    val spotPriceFormatted: String = "",
    val bidDepthPoints: List<OrderBookDepthPoint> = emptyList(),
    val askDepthPoints: List<OrderBookDepthPoint> = emptyList(),
    val strongestBidWall: OrderBookWhaleWall? = bidWalls.firstOrNull(),
    val strongestAskWall: OrderBookWhaleWall? = askWalls.firstOrNull(),
    val vsCurrency: String = "usd",
    val spreadPercent: Double? = null,
    val nearBidDominancePercent: Int = bidDominancePercent
)

data class WhaleWalletWatchItem(
    val id: Long? = null,
    val address: String,
    val maskedAddress: String,
    val label: String,
    val network: BlockchainNetwork,
    val coinId: String? = null,
    val category: WhaleWalletCategory,
    val assetBalance: Double? = null,
    val assetBalanceUsd: Double? = null,
    val lastActivityTimestampMillis: Long? = null,
    val lastActivityDirection: WhaleDirection? = null,
    val lastActivityAmountUsd: Double? = null,
    val explorerUrl: String,
    val isPredefined: Boolean
)

data class WhaleWatchlistRecord(
    val id: Long = 0L,
    val address: String,
    val maskedAddress: String,
    val label: String,
    val network: BlockchainNetwork,
    val coinId: String? = null,
    val createdAtMillis: Long = System.currentTimeMillis()
)

data class WhaleAnalysisSnapshot(
    val coinId: String,
    val coinSymbol: String,
    val spotPriceUsd: Double,
    val usdToLocalRate: Double = 1.0,
    val vsCurrency: String = "usd",
    val supportedNetworks: List<BlockchainNetwork>,
    val failedNetworks: List<BlockchainNetwork> = emptyList(),
    val allTransactions: List<WhaleTransaction> = emptyList(),
    val watchlistItems: List<WhaleWalletWatchItem> = emptyList(),
    val fromCache: Boolean = false,
    val fetchedAtMillis: Long = System.currentTimeMillis()
) {
    val hasPartialFailure: Boolean
        get() = failedNetworks.isNotEmpty()
}

data class CoinPlatformContract(
    val networkName: String,
    val contractAddress: String
)

object WhaleFlowCalculator {

    private const val NEUTRAL_BAND_RATIO = 0.12

    fun computeSummary(transactions: List<WhaleTransaction>): ExchangeFlowSummary {
        if (transactions.isEmpty()) return ExchangeFlowSummary.EMPTY

        var inflowUsd = 0.0
        var outflowUsd = 0.0
        var inflowCount = 0
        var outflowCount = 0
        var whaleToWhaleUsd = 0.0
        var whaleToWhaleCount = 0

        for (tx in transactions) {
            val safeUsd = tx.amountUsd.takeIf { it.isFinite() && it > 0.0 } ?: continue
            when (tx.direction) {
                WhaleDirection.EXCHANGE_INFLOW -> {
                    inflowUsd += safeUsd
                    inflowCount++
                }
                WhaleDirection.EXCHANGE_OUTFLOW -> {
                    outflowUsd += safeUsd
                    outflowCount++
                }
                WhaleDirection.WHALE_TO_WHALE,
                WhaleDirection.UNKNOWN -> {
                    whaleToWhaleUsd += safeUsd
                    whaleToWhaleCount++
                }
            }
        }

        val netFlowUsd = outflowUsd - inflowUsd
        val totalExchange = inflowUsd + outflowUsd
        val sentiment = when {
            totalExchange <= 0.0 -> WhaleSentiment.NEUTRAL
            netFlowUsd / totalExchange >= NEUTRAL_BAND_RATIO -> WhaleSentiment.ACCUMULATION
            netFlowUsd / totalExchange <= -NEUTRAL_BAND_RATIO -> WhaleSentiment.DISTRIBUTION
            else -> WhaleSentiment.NEUTRAL
        }

        return ExchangeFlowSummary(
            inflowUsd = inflowUsd,
            outflowUsd = outflowUsd,
            netFlowUsd = netFlowUsd,
            inflowCount = inflowCount,
            outflowCount = outflowCount,
            whaleToWhaleUsd = whaleToWhaleUsd,
            whaleToWhaleCount = whaleToWhaleCount,
            sentiment = sentiment
        )
    }

    fun filterTransactions(
        transactions: List<WhaleTransaction>,
        threshold: WhaleThresholdUsd
    ): List<WhaleTransaction> = transactions
        .filter { it.amountUsd >= threshold.minUsd }
        .sortedWith(
            compareByDescending<WhaleTransaction> { it.timestampMillis ?: Long.MIN_VALUE }
                .thenByDescending { it.amountUsd }
        )

    fun explorerTxUrl(network: BlockchainNetwork, txHash: String): String = when (network) {
        BlockchainNetwork.BITCOIN -> "https://mempool.space/tx/$txHash"
        BlockchainNetwork.ETHEREUM -> "https://eth.blockscout.com/tx/$txHash"
        BlockchainNetwork.ARBITRUM -> "https://arbitrum.blockscout.com/tx/$txHash"
        BlockchainNetwork.OPTIMISM -> "https://optimism.blockscout.com/tx/$txHash"
        BlockchainNetwork.POLYGON -> "https://polygon.blockscout.com/tx/$txHash"
        BlockchainNetwork.BASE -> "https://base.blockscout.com/tx/$txHash"
        BlockchainNetwork.BNB_CHAIN -> "https://bsc.blockscout.com/tx/$txHash"
        BlockchainNetwork.SOLANA -> "https://solscan.io/tx/$txHash"
    }

    fun explorerAddressUrl(network: BlockchainNetwork, address: String): String = when (network) {
        BlockchainNetwork.BITCOIN -> "https://mempool.space/address/$address"
        BlockchainNetwork.ETHEREUM -> "https://eth.blockscout.com/address/$address"
        BlockchainNetwork.ARBITRUM -> "https://arbitrum.blockscout.com/address/$address"
        BlockchainNetwork.OPTIMISM -> "https://optimism.blockscout.com/address/$address"
        BlockchainNetwork.POLYGON -> "https://polygon.blockscout.com/address/$address"
        BlockchainNetwork.BASE -> "https://base.blockscout.com/address/$address"
        BlockchainNetwork.BNB_CHAIN -> "https://bsc.blockscout.com/address/$address"
        BlockchainNetwork.SOLANA -> "https://solscan.io/account/$address"
    }

    fun formatCompactUsd(amountUsd: Double): String {
        val safe = if (amountUsd.isFinite()) amountUsd else 0.0
        val sign = if (safe < 0.0) "-" else ""
        val absVal = kotlin.math.abs(safe)
        return when {
            absVal >= 1_000_000_000.0 -> String.format(Locale.US, "%s$%.2fB", sign, absVal / 1_000_000_000.0)
            absVal >= 1_000_000.0 -> String.format(Locale.US, "%s$%.2fM", sign, absVal / 1_000_000.0)
            absVal >= 1_000.0 -> String.format(Locale.US, "%s$%.1fK", sign, absVal / 1_000.0)
            else -> String.format(Locale.US, "%s$%.0f", sign, absVal)
        }
    }

    fun formatCompactCurrency(
        amount: Double,
        usdToLocalRate: Double = 1.0,
        vsCurrency: String = "usd"
    ): String {
        val cleanCurrency = vsCurrency.trim().lowercase(Locale.US).ifEmpty { "usd" }
        val hasValidRate = usdToLocalRate.isFinite() && usdToLocalRate > 0.0
        val effectiveCurrency = if (cleanCurrency != "usd" && hasValidRate) cleanCurrency else "usd"
        val effectiveRate = if (effectiveCurrency == "usd") 1.0 else usdToLocalRate
        val safeAmount = if (amount.isFinite()) amount * effectiveRate else 0.0
        if (effectiveCurrency == "usd") {
            return formatCompactUsd(safeAmount)
        }
        val locale = localeForVsCurrency(effectiveCurrency)
        val currencySymbol = currentCurrencySymbol(locale)
        val prefix = if (currencySymbol == "R$") "R$ " else currencySymbol
        val sign = if (safeAmount < 0.0) "-" else ""
        val absVal = kotlin.math.abs(safeAmount)
        return when {
            absVal >= 1_000_000_000.0 -> String.format(locale, "%s%s%.2fB", sign, prefix, absVal / 1_000_000_000.0)
            absVal >= 1_000_000.0 -> String.format(locale, "%s%s%.2fM", sign, prefix, absVal / 1_000_000.0)
            absVal >= 1_000.0 -> String.format(locale, "%s%s%.1fK", sign, prefix, absVal / 1_000.0)
            else -> String.format(locale, "%s%s%.0f", sign, prefix, absVal)
        }
    }
}

interface WhaleWatchlistRepository {
    fun observeCustomWallets(coinId: String): Flow<List<WhaleWatchlistRecord>>
    suspend fun getCustomWallets(coinId: String): List<WhaleWatchlistRecord>
    suspend fun addCustomWallet(
        address: String,
        maskedAddress: String,
        label: String,
        network: BlockchainNetwork,
        coinId: String?
    ): WhaleWatchlistRecord
    suspend fun deleteCustomWallet(id: Long)
}

object NoOpWhaleWatchlistRepository : WhaleWatchlistRepository {
    override fun observeCustomWallets(coinId: String): Flow<List<WhaleWatchlistRecord>> = flowOf(emptyList())
    override suspend fun getCustomWallets(coinId: String): List<WhaleWatchlistRecord> = emptyList()
    override suspend fun addCustomWallet(
        address: String,
        maskedAddress: String,
        label: String,
        network: BlockchainNetwork,
        coinId: String?
    ): WhaleWatchlistRecord = WhaleWatchlistRecord(
        id = 0L,
        address = address,
        maskedAddress = maskedAddress,
        label = label,
        network = network,
        coinId = coinId
    )
    override suspend fun deleteCustomWallet(id: Long) = Unit
}
