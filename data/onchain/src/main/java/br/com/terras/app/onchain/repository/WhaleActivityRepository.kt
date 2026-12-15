package br.com.terras.app.onchain.repository

import br.com.terras.app.coingecko.fx.UsdFxRateService
import br.com.terras.app.coingecko.price.CoinGeckoSimplePriceService
import br.com.terras.app.common.currentVsCurrency
import br.com.terras.app.common.onchain.BlockchainNetwork
import br.com.terras.app.common.onchain.CoinPlatformContract
import br.com.terras.app.common.onchain.WalletAddressValidator
import br.com.terras.app.common.onchain.WhaleAnalysisSnapshot
import br.com.terras.app.common.onchain.WhaleDirection
import br.com.terras.app.common.onchain.WhaleFlowCalculator
import br.com.terras.app.common.onchain.WhaleTransaction
import br.com.terras.app.common.onchain.WhaleWalletCategory
import br.com.terras.app.common.onchain.WhaleWalletWatchItem
import br.com.terras.app.common.onchain.WhaleWatchlistRecord
import br.com.terras.app.onchain.client.BitcoinChainClient
import br.com.terras.app.onchain.client.EvmChainClient
import br.com.terras.app.onchain.client.SolanaChainClient
import br.com.terras.app.onchain.model.KnownWhaleRegistry
import br.com.terras.app.onchain.model.RawWhaleTransfer
import br.com.terras.app.onchain.model.RawWhaleWalletStatus
import br.com.terras.app.onchain.model.WhaleTargetNetwork
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.supervisorScope
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

interface WhaleActivityRepository {
    suspend fun fetchWhaleSnapshot(
        coinId: String,
        coinSymbol: String,
        spotPriceUsd: Double,
        platforms: List<CoinPlatformContract>,
        customWatchlist: List<WhaleWatchlistRecord>,
        forceRefresh: Boolean = false
    ): Result<WhaleAnalysisSnapshot>

    suspend fun fetchWalletStatus(
        record: WhaleWatchlistRecord,
        coinId: String,
        coinSymbol: String,
        spotPriceUsd: Double,
        platforms: List<CoinPlatformContract>
    ): WhaleWalletWatchItem

    fun clearCache(coinId: String? = null)
}

object NoOpWhaleActivityRepository : WhaleActivityRepository {
    override suspend fun fetchWhaleSnapshot(
        coinId: String,
        coinSymbol: String,
        spotPriceUsd: Double,
        platforms: List<CoinPlatformContract>,
        customWatchlist: List<WhaleWatchlistRecord>,
        forceRefresh: Boolean
    ): Result<WhaleAnalysisSnapshot> = Result.success(
        WhaleAnalysisSnapshot(
            coinId = coinId,
            coinSymbol = coinSymbol,
            spotPriceUsd = spotPriceUsd,
            fetchedAtMillis = 0L,
            supportedNetworks = emptyList(),
            failedNetworks = emptyList(),
            allTransactions = emptyList(),
            watchlistItems = emptyList(),
            fromCache = false
        )
    )

    override suspend fun fetchWalletStatus(
        record: WhaleWatchlistRecord,
        coinId: String,
        coinSymbol: String,
        spotPriceUsd: Double,
        platforms: List<CoinPlatformContract>
    ): WhaleWalletWatchItem = WhaleWalletWatchItem(
        id = record.id,
        address = record.address,
        maskedAddress = record.maskedAddress,
        label = record.label,
        network = record.network,
        coinId = record.coinId,
        category = WhaleWalletCategory.CUSTOM,
        explorerUrl = WhaleFlowCalculator.explorerAddressUrl(record.network, record.address),
        isPredefined = false
    )

    override fun clearCache(coinId: String?) = Unit
}

@Singleton
class WhaleActivityRepositoryImpl @Inject constructor(
    private val evmClient: EvmChainClient,
    private val bitcoinClient: BitcoinChainClient,
    private val solanaClient: SolanaChainClient,
    private val coinGeckoPriceService: CoinGeckoSimplePriceService,
    private val usdFxRateService: UsdFxRateService
) : WhaleActivityRepository {

    internal var nowProvider: () -> Long = { System.currentTimeMillis() }

    private data class CachedSnapshot(
        val snapshot: WhaleAnalysisSnapshot,
        val cachedAtMillis: Long
    )

    private val cache = ConcurrentHashMap<String, CachedSnapshot>()

    override suspend fun fetchWhaleSnapshot(
        coinId: String,
        coinSymbol: String,
        spotPriceUsd: Double,
        platforms: List<CoinPlatformContract>,
        customWatchlist: List<WhaleWatchlistRecord>,
        forceRefresh: Boolean
    ): Result<WhaleAnalysisSnapshot> = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val cleanCoinId = coinId.trim().lowercase(Locale.US)
        val cleanSymbol = coinSymbol.trim().uppercase(Locale.US)
        val activeCurrency = currentVsCurrency().lowercase(Locale.US)
        val cacheKey = "$cleanCoinId:$activeCurrency"
        val now = nowProvider()

        val cached = cache[cacheKey]
        if (!forceRefresh && cached != null && now - cached.cachedAtMillis <= CACHE_TTL_MS) {
            return@withContext Result.success(
                cached.snapshot.copy(
                    fromCache = true,
                    watchlistItems = mergeCustomWalletsIfNeeded(
                        existing = cached.snapshot.watchlistItems,
                        customWatchlist = customWatchlist
                    )
                )
            )
        }

        val resolvedFx = if (activeCurrency == "usd") {
            1.0
        } else {
            runCatching { usdFxRateService.resolveUsdToQuoteRate(activeCurrency) }
                .onFailure { if (it is CancellationException) throw it }
                .getOrNull()
                ?.takeIf { it.isFinite() && it > 0.0 }
        }
        val effectiveCurrency = if (resolvedFx != null) activeCurrency else "usd"
        val usdToLocal = resolvedFx ?: 1.0
        val resolvedSpotUsd = resolveUsdSpotPrice(
            coinId = cleanCoinId,
            providedSpot = spotPriceUsd,
            activeCurrency = activeCurrency,
            usdToLocalRate = resolvedFx
        )
        val targets = KnownWhaleRegistry.resolveTargets(
            coinId = cleanCoinId,
            coinSymbol = cleanSymbol,
            platforms = platforms
        )
        val supportedNetworks = targets.map { it.network }
        val baseMinQuantity = if (resolvedSpotUsd > 0.0) {
            BASE_FETCH_MIN_USD / resolvedSpotUsd
        } else {
            1.0
        }

        val failedNetworks = mutableListOf<BlockchainNetwork>()
        val rawTransfers = mutableListOf<RawWhaleTransfer>()

        supervisorScope {
            val transferResults = targets.map { target ->
                async {
                    target.network to runCatching {
                        fetchTransfersForTarget(target, baseMinQuantity)
                    }.onFailure { if (it is CancellationException) throw it }
                }
            }.awaitAll()

            for ((network, result) in transferResults) {
                result.fold(
                    onSuccess = { list -> rawTransfers.addAll(list) },
                    onFailure = { failedNetworks.add(network) }
                )
            }
        }

        // If every supported network failed and we have a stale cache, return stale snapshot gracefully
        if (targets.isNotEmpty() && failedNetworks.size == targets.size && cached != null) {
            return@withContext Result.success(
                cached.snapshot.copy(
                    failedNetworks = failedNetworks.distinct(),
                    fromCache = true
                )
            )
        }

        val classifiedTxs = rawTransfers
            .distinctBy { "${it.network.name}:${it.txHash}" }
            .map { raw ->
                val classified = KnownWhaleRegistry.classifyTransfer(
                    network = raw.network,
                    fromAddress = raw.fromAddress,
                    fromExplorerName = raw.fromExplorerName,
                    fromExplorerTags = raw.fromExplorerTags,
                    toAddress = raw.toAddress,
                    toExplorerName = raw.toExplorerName,
                    toExplorerTags = raw.toExplorerTags
                )
                val amountUsd = raw.quantity * resolvedSpotUsd
                WhaleTransaction(
                    txHash = raw.txHash,
                    network = raw.network,
                    coinSymbol = cleanSymbol,
                    quantity = raw.quantity,
                    amountUsd = amountUsd,
                    direction = classified.direction,
                    fromAddress = raw.fromAddress,
                    fromLabel = classified.fromLabel,
                    toAddress = raw.toAddress,
                    toLabel = classified.toLabel,
                    timestampMillis = raw.timestampMillis,
                    explorerUrl = WhaleFlowCalculator.explorerTxUrl(raw.network, raw.txHash),
                    isConfirmed = raw.isConfirmed
                )
            }
            .filter { it.amountUsd >= BASE_FETCH_MIN_USD }
            .sortedWith(
                compareByDescending<WhaleTransaction> { it.timestampMillis ?: Long.MIN_VALUE }
                    .thenByDescending { it.amountUsd }
            )

        val watchlistItems = fetchWatchlistItems(
            targets = targets,
            spotPriceUsd = resolvedSpotUsd,
            customWatchlist = customWatchlist
        )

        val snapshot = WhaleAnalysisSnapshot(
            coinId = cleanCoinId,
            coinSymbol = cleanSymbol,
            spotPriceUsd = resolvedSpotUsd,
            usdToLocalRate = usdToLocal,
            vsCurrency = effectiveCurrency,
            supportedNetworks = supportedNetworks,
            failedNetworks = failedNetworks.distinct(),
            allTransactions = classifiedTxs,
            watchlistItems = watchlistItems,
            fromCache = false,
            fetchedAtMillis = now
        )

        if (cache.size > 20) cache.clear()
        cache[cacheKey] = CachedSnapshot(snapshot = snapshot, cachedAtMillis = now)
        Result.success(snapshot)
    }

    override suspend fun fetchWalletStatus(
        record: WhaleWatchlistRecord,
        coinId: String,
        coinSymbol: String,
        spotPriceUsd: Double,
        platforms: List<CoinPlatformContract>
    ): WhaleWalletWatchItem {
        val activeCurrency = currentVsCurrency().lowercase(Locale.US)
        val resolvedFx = if (activeCurrency == "usd") {
            1.0
        } else {
            runCatching { usdFxRateService.resolveUsdToQuoteRate(activeCurrency) }
                .onFailure { if (it is CancellationException) throw it }
                .getOrNull()
                ?.takeIf { it.isFinite() && it > 0.0 }
        }
        val resolvedSpotUsd = resolveUsdSpotPrice(
            coinId = coinId.trim().lowercase(Locale.US),
            providedSpot = spotPriceUsd,
            activeCurrency = activeCurrency,
            usdToLocalRate = resolvedFx
        )
        val targets = KnownWhaleRegistry.resolveTargets(coinId, coinSymbol, platforms)
        val matchingTarget = targets.firstOrNull { it.network == record.network }
        val status = runCatching {
            queryWalletStatus(
                network = record.network,
                address = record.address,
                contractAddress = matchingTarget?.contractAddress
            )
        }.onFailure { if (it is CancellationException) throw it }
            .getOrDefault(RawWhaleWalletStatus())

        return buildWatchItem(
            id = record.id,
            address = record.address,
            maskedAddress = record.maskedAddress,
            label = record.label,
            network = record.network,
            coinId = record.coinId,
            category = WhaleWalletCategory.CUSTOM,
            isPredefined = false,
            status = status,
            spotPriceUsd = resolvedSpotUsd
        )
    }

    override fun clearCache(coinId: String?) {
        if (coinId.isNullOrBlank()) {
            cache.clear()
        } else {
            val prefix = "${coinId.trim().lowercase(Locale.US)}:"
            cache.keys.removeIf { it.startsWith(prefix) }
        }
    }

    private suspend fun fetchTransfersForTarget(
        target: WhaleTargetNetwork,
        minQuantity: Double
    ): List<RawWhaleTransfer> {
        val monitored = KnownWhaleRegistry.monitoredExchangeAddressesFor(target.network)
        return when (target.network) {
            BlockchainNetwork.BITCOIN -> bitcoinClient.fetchRecentLargeBtcTransfers(
                minBtc = minQuantity,
                monitoredAddresses = monitored
            )
            BlockchainNetwork.SOLANA -> solanaClient.fetchRecentSolWhaleTransfers(
                monitoredAddresses = monitored,
                minSol = minQuantity
            )
            else -> {
                if (target.isNative || target.contractAddress.isNullOrBlank()) {
                    evmClient.fetchRecentNativeWhaleTransfers(
                        network = target.network,
                        minNativeAmount = minQuantity,
                        monitoredAddresses = monitored
                    )
                } else {
                    evmClient.fetchRecentTokenWhaleTransfers(
                        network = target.network,
                        contractAddress = target.contractAddress,
                        minQuantity = minQuantity
                    )
                }
            }
        }
    }

    private suspend fun fetchWatchlistItems(
        targets: List<WhaleTargetNetwork>,
        spotPriceUsd: Double,
        customWatchlist: List<WhaleWatchlistRecord>
    ): List<WhaleWalletWatchItem> = supervisorScope {
        val targetByNetwork = targets.associateBy { it.network }
        val predefined = KnownWhaleRegistry.predefinedWalletsFor(targets.map { it.network })

        val customDeferred = customWatchlist.take(MAX_CUSTOM_WALLETS_FETCHED).map { record ->
            async {
                val contract = targetByNetwork[record.network]?.contractAddress
                val status = runCatching {
                    queryWalletStatus(record.network, record.address, contract)
                }.onFailure { if (it is CancellationException) throw it }
                    .getOrDefault(RawWhaleWalletStatus())

                buildWatchItem(
                    id = record.id,
                    address = record.address,
                    maskedAddress = record.maskedAddress,
                    label = record.label,
                    network = record.network,
                    coinId = record.coinId,
                    category = WhaleWalletCategory.CUSTOM,
                    isPredefined = false,
                    status = status,
                    spotPriceUsd = spotPriceUsd
                )
            }
        }

        val predefinedDeferred = predefined.take(MAX_PREDEFINED_WALLETS_FETCHED).map { entity ->
            async {
                val contract = targetByNetwork[entity.network]?.contractAddress
                val status = runCatching {
                    queryWalletStatus(entity.network, entity.address, contract)
                }.onFailure { if (it is CancellationException) throw it }
                    .getOrDefault(RawWhaleWalletStatus())

                buildWatchItem(
                    id = null,
                    address = entity.address,
                    maskedAddress = WalletAddressValidator.maskAddress(entity.address),
                    label = entity.label,
                    network = entity.network,
                    coinId = null,
                    category = entity.category,
                    isPredefined = true,
                    status = status,
                    spotPriceUsd = spotPriceUsd
                )
            }
        }

        customDeferred.awaitAll() + predefinedDeferred.awaitAll()
    }

    private suspend fun queryWalletStatus(
        network: BlockchainNetwork,
        address: String,
        contractAddress: String?
    ): RawWhaleWalletStatus = when (network) {
        BlockchainNetwork.BITCOIN -> bitcoinClient.fetchAddressBtcStatus(address)
        BlockchainNetwork.SOLANA -> solanaClient.fetchAddressSolOrSplStatus(address, contractAddress)
        else -> evmClient.fetchAddressAssetStatus(network, address, contractAddress)
    }

    private fun buildWatchItem(
        id: Long?,
        address: String,
        maskedAddress: String,
        label: String,
        network: BlockchainNetwork,
        coinId: String?,
        category: WhaleWalletCategory,
        isPredefined: Boolean,
        status: RawWhaleWalletStatus,
        spotPriceUsd: Double
    ): WhaleWalletWatchItem {
        val balance = status.assetBalance
        val balanceUsd = if (balance != null && spotPriceUsd > 0.0) balance * spotPriceUsd else null
        val lastQty = status.lastActivityQuantity
        val lastUsd = if (lastQty != null && spotPriceUsd > 0.0) lastQty * spotPriceUsd else null
        val lastDir = when {
            status.isLastActivityIncoming == null -> null
            category == WhaleWalletCategory.EXCHANGE && status.isLastActivityIncoming -> WhaleDirection.EXCHANGE_INFLOW
            category == WhaleWalletCategory.EXCHANGE && !status.isLastActivityIncoming -> WhaleDirection.EXCHANGE_OUTFLOW
            else -> WhaleDirection.WHALE_TO_WHALE
        }

        return WhaleWalletWatchItem(
            id = id,
            address = address,
            maskedAddress = maskedAddress,
            label = label,
            network = network,
            coinId = coinId,
            category = category,
            assetBalance = balance,
            assetBalanceUsd = balanceUsd,
            lastActivityTimestampMillis = status.lastActivityTimestampMillis,
            lastActivityDirection = lastDir,
            lastActivityAmountUsd = lastUsd,
            explorerUrl = WhaleFlowCalculator.explorerAddressUrl(network, address),
            isPredefined = isPredefined
        )
    }

    private fun mergeCustomWalletsIfNeeded(
        existing: List<WhaleWalletWatchItem>,
        customWatchlist: List<WhaleWatchlistRecord>
    ): List<WhaleWalletWatchItem> {
        val predefined = existing.filter { it.isPredefined }
        val existingCustomByKey = existing
            .filter { !it.isPredefined }
            .associateBy { "${it.network.name}:${it.address.lowercase(Locale.US)}" }

        val syncedCustom = customWatchlist.map { rec ->
            val key = "${rec.network.name}:${rec.address.lowercase(Locale.US)}"
            existingCustomByKey[key]?.copy(id = rec.id, label = rec.label)
                ?: WhaleWalletWatchItem(
                    id = rec.id,
                    address = rec.address,
                    maskedAddress = rec.maskedAddress,
                    label = rec.label,
                    network = rec.network,
                    coinId = rec.coinId,
                    category = WhaleWalletCategory.CUSTOM,
                    explorerUrl = WhaleFlowCalculator.explorerAddressUrl(rec.network, rec.address),
                    isPredefined = false
                )
        }
        return syncedCustom + predefined
    }

    private suspend fun resolveUsdSpotPrice(
        coinId: String,
        providedSpot: Double,
        activeCurrency: String = "usd",
        usdToLocalRate: Double? = 1.0
    ): Double {
        if (providedSpot.isFinite() && providedSpot > 0.0) {
            if (activeCurrency == "usd") {
                return providedSpot
            }
            if (usdToLocalRate != null && usdToLocalRate.isFinite() && usdToLocalRate > 0.0) {
                return providedSpot / usdToLocalRate
            }
        }
        val fetchedUsd = runCatching {
            coinGeckoPriceService.getSimplePrices(listOf(coinId), "usd")[coinId]?.price ?: 0.0
        }.getOrDefault(0.0)
        return if (fetchedUsd > 0.0) {
            fetchedUsd
        } else {
            providedSpot.takeIf { it.isFinite() && it > 0.0 } ?: 0.0
        }
    }

    private companion object {
        const val CACHE_TTL_MS = 3 * 60 * 1000L // 3 minutes
        const val BASE_FETCH_MIN_USD = 25_000.0
        const val MAX_PREDEFINED_WALLETS_FETCHED = 4
        const val MAX_CUSTOM_WALLETS_FETCHED = 6
    }
}
