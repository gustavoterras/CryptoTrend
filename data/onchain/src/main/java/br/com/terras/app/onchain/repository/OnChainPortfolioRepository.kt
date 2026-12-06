package br.com.terras.app.onchain.repository

import br.com.terras.app.coingecko.fx.UsdFxRateService
import br.com.terras.app.coingecko.price.CoinGeckoSimplePriceService
import br.com.terras.app.common.onchain.BlockchainNetwork
import br.com.terras.app.common.onchain.ChainAllocation
import br.com.terras.app.common.onchain.ChainLayer
import br.com.terras.app.common.onchain.OnChainActivitySummary
import br.com.terras.app.common.onchain.OnChainAssetClassifier
import br.com.terras.app.common.onchain.OnChainHolding
import br.com.terras.app.common.onchain.OnChainPortfolio
import br.com.terras.app.common.onchain.WalletAddressValidator
import br.com.terras.app.common.onchain.WalletNetworkFamily
import br.com.terras.app.common.onchain.WalletValidationResult
import br.com.terras.app.onchain.client.BitcoinChainClient
import br.com.terras.app.onchain.client.EvmChainClient
import br.com.terras.app.onchain.client.SolanaChainClient
import br.com.terras.app.onchain.model.KnownOnChainTokenRegistry
import br.com.terras.app.onchain.model.RawChainHolding
import br.com.terras.app.onchain.model.RawChainSnapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.supervisorScope
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max

interface OnChainPortfolioRepository {
    suspend fun fetchWalletPortfolio(
        rawAddress: String,
        label: String? = null,
        forceRefresh: Boolean = false
    ): Result<OnChainPortfolio>

    fun clearEphemeralCache()
}

/**
 * Ephemeral omnichain repository with:
 * - Zero disk persistence of public wallet addresses (in-memory SHA-256 keyed 10-minute cache only)
 * - Parallel multichain aggregation using [supervisorScope] so one chain's HTTP 429/failure never aborts the rest
 * - Anti-spam/dust filter discarding unverified CoinGecko tokens or USD balances < $0.10
 */
@Singleton
class OnChainPortfolioRepositoryImpl @Inject constructor(
    private val evmClient: EvmChainClient,
    private val bitcoinClient: BitcoinChainClient,
    private val solanaClient: SolanaChainClient,
    private val coinGeckoPriceService: CoinGeckoSimplePriceService,
    private val usdFxRateService: UsdFxRateService
) : OnChainPortfolioRepository {

    internal var nowProvider: () -> Long = { System.currentTimeMillis() }

    private data class CacheEntry(
        val portfolio: OnChainPortfolio,
        val cachedAtMillis: Long
    )

    // Keyed exclusively by SHA-256 hash of normalized address; raw addresses are never retained.
    private val ephemeralCache = ConcurrentHashMap<String, CacheEntry>()

    override suspend fun fetchWalletPortfolio(
        rawAddress: String,
        label: String?,
        forceRefresh: Boolean
    ): Result<OnChainPortfolio> {
        val validation = WalletAddressValidator.validate(rawAddress)
        if (validation !is WalletValidationResult.Valid) {
            return Result.failure(IllegalArgumentException("Invalid or blocked wallet address."))
        }

        val addressHash = WalletAddressValidator.sha256Hex(
            "${validation.networkFamily.name}:${validation.normalizedAddress}"
        )
        val now = nowProvider()
        val cached = ephemeralCache[addressHash]
        if (!forceRefresh && cached != null && now - cached.cachedAtMillis <= CACHE_TTL_MS) {
            return Result.success(
                cached.portfolio.copy(
                    label = label?.takeIf { it.isNotBlank() } ?: cached.portfolio.label,
                    fromCache = true
                )
            )
        }

        val queriedChains = when (validation.networkFamily) {
            WalletNetworkFamily.EVM -> BlockchainNetwork.evmNetworks
            WalletNetworkFamily.BITCOIN -> listOf(BlockchainNetwork.BITCOIN)
            WalletNetworkFamily.SOLANA -> listOf(BlockchainNetwork.SOLANA)
        }

        val (snapshots, failedChains) = fetchChainsConcurrently(
            family = validation.networkFamily,
            normalizedAddress = validation.normalizedAddress,
            chains = queriedChains
        )

        if (snapshots.isEmpty() && failedChains.isNotEmpty()) {
            // Graceful fallback to stale in-memory snapshot if rate-limited (HTTP 429) or network unavailable
            if (cached != null) {
                return Result.success(
                    cached.portfolio.copy(
                        label = label?.takeIf { it.isNotBlank() } ?: cached.portfolio.label,
                        fromCache = true,
                        failedChains = failedChains
                    )
                )
            }
            return Result.failure(
                IllegalStateException("Unable to reach public blockchain explorers right now.")
            )
        }

        val portfolio = buildVerifiedPortfolio(
            displayLabel = label?.takeIf { it.isNotBlank() } ?: validation.maskedAddress,
            maskedAddress = validation.maskedAddress,
            networkFamily = validation.networkFamily,
            snapshots = snapshots,
            queriedChains = queriedChains,
            failedChains = failedChains,
            fetchedAtMillis = now
        )

        ephemeralCache[addressHash] = CacheEntry(
            portfolio = portfolio,
            cachedAtMillis = now
        )
        pruneExpiredCacheEntries(now)

        return Result.success(portfolio)
    }

    override fun clearEphemeralCache() {
        ephemeralCache.clear()
    }

    private suspend fun fetchChainsConcurrently(
        family: WalletNetworkFamily,
        normalizedAddress: String,
        chains: List<BlockchainNetwork>
    ): Pair<List<RawChainSnapshot>, List<BlockchainNetwork>> = supervisorScope {
        val deferreds = chains.map { chain ->
            async {
                chain to runCatching {
                    when (family) {
                        WalletNetworkFamily.EVM -> evmClient.fetchChainSnapshot(chain, normalizedAddress)
                        WalletNetworkFamily.BITCOIN -> bitcoinClient.fetchBitcoinSnapshot(normalizedAddress)
                        WalletNetworkFamily.SOLANA -> solanaClient.fetchSolanaSnapshot(normalizedAddress)
                    }
                }.onFailure { err ->
                    if (err is CancellationException) throw err
                }
            }
        }

        val results = deferreds.awaitAll()
        val succeeded = mutableListOf<RawChainSnapshot>()
        val failed = mutableListOf<BlockchainNetwork>()
        results.forEach { (chain, result) ->
            result.onSuccess { succeeded += it }
                .onFailure { failed += chain }
        }
        succeeded to failed
    }

    private suspend fun buildVerifiedPortfolio(
        displayLabel: String,
        maskedAddress: String,
        networkFamily: WalletNetworkFamily,
        snapshots: List<RawChainSnapshot>,
        queriedChains: List<BlockchainNetwork>,
        failedChains: List<BlockchainNetwork>,
        fetchedAtMillis: Long
    ): OnChainPortfolio {
        val rawHoldings = snapshots.flatMap { it.holdings }

        // Map each raw holding to a verified CoinGecko ID; unmapped tokens are filtered as spam.
        val mappedCandidates = mutableListOf<Pair<RawChainHolding, String>>()
        var filteredSpamCount = 0

        rawHoldings.forEach { holding ->
            val cgId = KnownOnChainTokenRegistry.resolveCoinGeckoId(
                network = holding.network,
                contractAddress = holding.contractAddress,
                symbol = holding.symbol,
                isNative = holding.isNative
            )
            if (cgId == null) {
                filteredSpamCount++
            } else {
                mappedCandidates += holding to cgId
            }
        }

        val idsToPrice = (mappedCandidates.map { it.second } + snapshots.map { it.network.nativeCoinGeckoId })
            .distinct()

        val usdPrices = runCatching {
            coinGeckoPriceService.getSimplePrices(ids = idsToPrice, vsCurrency = "usd")
        }.onFailure { if (it is CancellationException) throw it }
            .getOrDefault(emptyMap())

        val usdToBrl = runCatching {
            usdFxRateService.resolveUsdToQuoteRate("brl")
        }.onFailure { if (it is CancellationException) throw it }
            .getOrNull()
            ?.takeIf { it.isFinite() && it > 0.0 }
            ?: DEFAULT_USD_TO_BRL_FALLBACK

        // Anti-Spam & Dust Filter: discard tokens with no verified CoinGecko price or value < US$ 0.10
        val pricedHoldings = mutableListOf<OnChainHolding>()
        mappedCandidates.forEach { (raw, cgId) ->
            val priceUsd = usdPrices[cgId]?.price?.takeIf { it.isFinite() && it > 0.0 }
            if (priceUsd == null) {
                filteredSpamCount++
                return@forEach
            }
            val valueUsd = raw.quantity * priceUsd
            if (!valueUsd.isFinite() || valueUsd < MIN_VERIFIED_USD_VALUE) {
                filteredSpamCount++
                return@forEach
            }
            val symbolUpper = raw.symbol.trim().uppercase(Locale.US)
            pricedHoldings += OnChainHolding(
                coinGeckoId = cgId,
                symbol = symbolUpper,
                name = raw.name.ifBlank { symbolUpper },
                imageUrl = raw.imageUrl,
                network = raw.network,
                quantity = raw.quantity,
                unitPriceUsd = priceUsd,
                valueUsd = valueUsd,
                valueBrl = valueUsd * usdToBrl,
                allocationPercent = 0.0,
                isStablecoin = OnChainAssetClassifier.isStablecoin(symbolUpper),
                category = OnChainAssetClassifier.classify(symbolUpper, raw.network)
            )
        }

        val totalUsd = pricedHoldings.sumOf { it.valueUsd }
        val totalBrl = totalUsd * usdToBrl

        val finalizedHoldings = pricedHoldings
            .map { item ->
                val pct = if (totalUsd > 0.0) (item.valueUsd / totalUsd) * 100.0 else 0.0
                item.copy(allocationPercent = pct)
            }
            .sortedByDescending { it.valueUsd }

        val chainAllocations = finalizedHoldings
            .groupBy { it.network }
            .map { (network, items) ->
                val chainUsd = items.sumOf { it.valueUsd }
                ChainAllocation(
                    network = network,
                    valueUsd = chainUsd,
                    valueBrl = chainUsd * usdToBrl,
                    allocationPercent = if (totalUsd > 0.0) (chainUsd / totalUsd) * 100.0 else 0.0,
                    assetCount = items.size
                )
            }
            .sortedByDescending { it.valueUsd }

        val l1Usd = chainAllocations.filter { it.network.layer == ChainLayer.L1 }.sumOf { it.valueUsd }
        val l2Usd = chainAllocations.filter { it.network.layer == ChainLayer.L2 }.sumOf { it.valueUsd }
        val stableUsd = finalizedHoldings.filter { it.isStablecoin }.sumOf { it.valueUsd }

        val l1Percent = if (totalUsd > 0.0) (l1Usd / totalUsd) * 100.0 else 0.0
        val l2Percent = if (totalUsd > 0.0) (l2Usd / totalUsd) * 100.0 else 0.0
        val stablecoinPercent = if (totalUsd > 0.0) (stableUsd / totalUsd) * 100.0 else 0.0

        val activitySummary = buildActivitySummary(snapshots, usdPrices)
        val payloadHash = computeAggregatedPayloadHash(
            networkFamily = networkFamily,
            totalUsd = totalUsd,
            holdings = finalizedHoldings,
            activitySummary = activitySummary
        )

        return OnChainPortfolio(
            label = displayLabel,
            maskedAddress = maskedAddress,
            networkFamily = networkFamily,
            totalValueUsd = totalUsd,
            totalValueBrl = totalBrl,
            usdToBrlRate = usdToBrl,
            holdings = finalizedHoldings,
            chainAllocations = chainAllocations,
            l1AllocationPercent = l1Percent,
            l2AllocationPercent = l2Percent,
            stablecoinPercent = stablecoinPercent,
            activitySummary = activitySummary,
            queriedChains = queriedChains,
            failedChains = failedChains,
            filteredSpamCount = filteredSpamCount,
            fromCache = false,
            fetchedAtMillis = fetchedAtMillis,
            payloadSha256 = payloadHash
        )
    }

    private fun buildActivitySummary(
        snapshots: List<RawChainSnapshot>,
        usdPrices: Map<String, br.com.terras.app.coingecko.price.SimpleCoinPrice>
    ): OnChainActivitySummary {
        var totalTxs = 0
        var totalFeesUsd = 0.0
        val timestamps = mutableListOf<Long>()

        snapshots.forEach { snap ->
            val nativePriceUsd = usdPrices[snap.network.nativeCoinGeckoId]?.price ?: 0.0
            snap.recentTransactions.forEach { tx ->
                totalTxs++
                if (nativePriceUsd > 0.0 && tx.feeNativeAmount > 0.0) {
                    totalFeesUsd += tx.feeNativeAmount * nativePriceUsd
                }
                tx.timestampMillis?.let { timestamps += it }
            }
        }

        val minTs = timestamps.minOrNull()
        val maxTs = timestamps.maxOrNull()
        val windowDays = if (minTs != null && maxTs != null && maxTs > minTs) {
            max(1, ((maxTs - minTs) / MILLIS_PER_DAY).toInt())
        } else if (totalTxs > 0) {
            7
        } else {
            0
        }
        val avgPerWeek = if (windowDays > 0) {
            (totalTxs.toDouble() / windowDays.toDouble()) * 7.0
        } else {
            0.0
        }

        return OnChainActivitySummary(
            recentTransactionCount = totalTxs,
            estimatedFeesUsd = totalFeesUsd,
            activeDaysWindow = windowDays,
            averageTxPerWeek = avgPerWeek,
            lastTransactionTimestampMillis = maxTs
        )
    }

    private fun computeAggregatedPayloadHash(
        networkFamily: WalletNetworkFamily,
        totalUsd: Double,
        holdings: List<OnChainHolding>,
        activitySummary: OnChainActivitySummary
    ): String {
        val canonical = buildString {
            append(networkFamily.name)
            append('|').append(String.format(Locale.US, "%.2f", totalUsd))
            append('|').append(activitySummary.recentTransactionCount)
            append('|').append(String.format(Locale.US, "%.2f", activitySummary.estimatedFeesUsd))
            holdings.forEach { h ->
                append(';')
                    .append(h.network.id).append(':')
                    .append(h.symbol).append(':')
                    .append(String.format(Locale.US, "%.2f", h.allocationPercent))
            }
        }
        return WalletAddressValidator.sha256Hex(canonical)
    }

    private fun pruneExpiredCacheEntries(now: Long) {
        if (ephemeralCache.size <= MAX_CACHE_ENTRIES) return
        ephemeralCache.entries.removeIf { (_, entry) ->
            now - entry.cachedAtMillis > CACHE_TTL_MS * 2
        }
    }

    companion object {
        const val MIN_VERIFIED_USD_VALUE = 0.10
        const val CACHE_TTL_MS = 10 * 60_000L
        private const val MILLIS_PER_DAY = 86_400_000L
        private const val DEFAULT_USD_TO_BRL_FALLBACK = 5.20
        private const val MAX_CACHE_ENTRIES = 24
    }
}
