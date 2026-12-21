package br.com.terras.app.cryptotrend.widget.data

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import br.com.terras.app.coingecko.fx.UsdFxRateService
import br.com.terras.app.common.settings.AppSettingsRepository
import br.com.terras.app.cryptotrend.widget.model.WidgetCoinSnapshot
import br.com.terras.app.cryptotrend.widget.model.WidgetRefreshSnapshot
import br.com.terras.app.cryptotrend.widget.model.WidgetSimBotPosition
import br.com.terras.app.cryptotrend.widget.model.WidgetSimBotSummary
import br.com.terras.app.cryptotrend.widget.render.WidgetCoinIconCache
import br.com.terras.app.cryptotrend.widget.widgets.FavoritesWidgetReceiver
import br.com.terras.app.cryptotrend.widget.widgets.PortfolioWidgetReceiver
import br.com.terras.app.cryptotrend.widget.widgets.SimBotWidgetReceiver
import br.com.terras.app.cryptotrend.widget.widgets.SingleCoinWidgetReceiver
import br.com.terras.app.database.favorites.FavoriteCoinsLocalRepository
import br.com.terras.app.database.portfolio.PortfolioLocalRepository
import br.com.terras.app.simbot.domain.SimBotRiskProfile
import br.com.terras.app.simbot.domain.SimTradeDirection
import br.com.terras.app.simbot.domain.SimTradeStatus
import br.com.terras.app.simbot.session.SimBotSessionManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

data class ActiveWidgetInventory(
    val portfolioIds: IntArray,
    val favoritesIds: IntArray,
    val singleCoinIds: IntArray,
    val simBotIds: IntArray
) {
    val allIds: List<Int> = (portfolioIds + favoritesIds + singleCoinIds + simBotIds).toList()
    val hasAny: Boolean = allIds.isNotEmpty()
    val hasPortfolio: Boolean = portfolioIds.isNotEmpty()
    val hasFavorites: Boolean = favoritesIds.isNotEmpty()
    val hasSingleCoin: Boolean = singleCoinIds.isNotEmpty()
    val hasSimBot: Boolean = simBotIds.isNotEmpty()
}

/**
 * Coordinates snapshot computation across Room, SimBotSessionManager, CoinGecko batch API,
 * FX rates, and local circular coin icon cache.
 */
@Singleton
class WidgetRefreshEngine @Inject constructor(
    @ApplicationContext private val context: Context,
    private val snapshotStore: WidgetSnapshotStore,
    private val batchFetcher: WidgetMarketBatchFetcher,
    private val iconCache: WidgetCoinIconCache,
    private val favoriteCoinsRepository: FavoriteCoinsLocalRepository,
    private val portfolioRepository: PortfolioLocalRepository,
    private val appSettingsRepository: AppSettingsRepository,
    private val usdFxRateService: UsdFxRateService,
    private val simBotSessionManager: SimBotSessionManager
) {
    fun getActiveInventory(): ActiveWidgetInventory {
        val manager = AppWidgetManager.getInstance(context)
        fun idsOf(cls: Class<*>): IntArray =
            runCatching { manager.getAppWidgetIds(ComponentName(context, cls)) }
                .getOrDefault(IntArray(0))

        return ActiveWidgetInventory(
            portfolioIds = idsOf(PortfolioWidgetReceiver::class.java),
            favoritesIds = idsOf(FavoritesWidgetReceiver::class.java),
            singleCoinIds = idsOf(SingleCoinWidgetReceiver::class.java),
            simBotIds = idsOf(SimBotWidgetReceiver::class.java)
        )
    }

    suspend fun refreshAll(useNetwork: Boolean = true): Boolean = withContext(Dispatchers.IO) {
        val inventory = getActiveInventory()
        if (!inventory.hasAny) return@withContext true

        val currency = appSettingsRepository.currentSettings().currency.code.lowercase(Locale.US)
        val previous = snapshotStore.readSnapshot()
        val configs = snapshotStore.readAllConfigs().values.toList()
        val favoriteIds = runCatching {
            favoriteCoinsRepository.observeFavoriteIds().first()
                .map(WidgetDomainLogic::normalizeCoinId)
                .filter { it.isNotEmpty() }
                .distinct()
        }.getOrDefault(previous.favoriteIds)

        val transactions = runCatching {
            portfolioRepository.observeTransactionsChronological().first()
        }.getOrDefault(emptyList())
        val openHoldings = WidgetDomainLogic.computeOpenQuantities(transactions)

        val simBotCoinIds = simBotSessionManager.trackedCoins.value.map { it.coinId }
        val batchCoinIds = WidgetDomainLogic.collectUniqueBatchCoinIds(
            activeConfigs = configs,
            hasPortfolioWidget = inventory.hasPortfolio,
            hasFavoritesWidget = inventory.hasFavorites,
            favoriteIds = favoriteIds,
            portfolioHoldingCoinIds = openHoldings.keys.toList(),
            simBotCoinIds = simBotCoinIds
        )

        val mergedCoins = LinkedHashMap<String, WidgetCoinSnapshot>()
        if (previous.currency.equals(currency, ignoreCase = true)) {
            mergedCoins.putAll(previous.coinsById)
        }

        val fetchedFromNetwork: Boolean
        if (useNetwork && batchCoinIds.isNotEmpty()) {
            val batchResult = batchFetcher.fetchBatchCoins(batchCoinIds, currency)
            mergedCoins.putAll(batchResult.coinsById)
            fetchedFromNetwork = batchResult.isFromNetwork
        } else {
            val cached = batchFetcher.readFallbackCoinsFromCache(batchCoinIds, currency)
            mergedCoins.putAll(cached)
            fetchedFromNetwork = !useNetwork
        }

        val usdToBrlRate = if (currency == "brl") {
            runCatching { usdFxRateService.resolveUsdToQuoteRate("brl") }.getOrNull()
                ?: runCatching { usdFxRateService.getCachedUsdToQuoteRate("brl") }.getOrNull()
        } else {
            1.0
        }

        val portfolioSummary = WidgetDomainLogic.buildPortfolioSummary(
            transactions = transactions,
            coinsById = mergedCoins,
            targetCurrency = currency,
            usdToBrlRate = usdToBrlRate
        )

        val simBotSummary = buildSimBotSummary()

        // Prefetch circular coin icons for visible assets (bounded small set)
        val iconUrls = mergedCoins.values
            .filter { it.imageUrl.isNotBlank() }
            .take(MAX_PREFETCHED_ICONS)
            .associate { it.id to it.imageUrl }
        if (useNetwork && iconUrls.isNotEmpty()) {
            iconCache.prefetchIcons(iconUrls)
        }

        val nextSnapshot = WidgetRefreshSnapshot(
            updatedAtMillis = if (fetchedFromNetwork || previous.updatedAtMillis == 0L) {
                System.currentTimeMillis()
            } else {
                previous.updatedAtMillis
            },
            currency = currency,
            isOffline = useNetwork && !fetchedFromNetwork && batchCoinIds.isNotEmpty(),
            coinsById = mergedCoins,
            favoriteIds = favoriteIds,
            portfolioSummary = portfolioSummary,
            simBotSummary = simBotSummary
        )
        snapshotStore.writeSnapshot(nextSnapshot)
        return@withContext fetchedFromNetwork || batchCoinIds.isEmpty() || !useNetwork
    }

    suspend fun patchSimBotSnapshotOnly(): WidgetRefreshSnapshot = withContext(Dispatchers.IO) {
        val summary = buildSimBotSummary()
        snapshotStore.updateSnapshot { current ->
            current.copy(simBotSummary = summary)
        }
    }

    fun buildSimBotSummary(): WidgetSimBotSummary {
        val account = simBotSessionManager.account.value
        val isActive = simBotSessionManager.isBotActive.value
        val activeTrades = simBotSessionManager.activeTrades.value
        val trackedCoins = simBotSessionManager.trackedCoins.value

        var totalOpenPnl = 0.0
        val openPositions = mutableListOf<WidgetSimBotPosition>()

        activeTrades.forEach { trade ->
            val currentPrice = simBotSessionManager.latestPriceFor(trade.coinId)
                ?.takeIf { it.isFinite() && it > 0.0 }
                ?: trade.lastObservedPrice.takeIf { it.isFinite() && it > 0.0 }
                ?: trade.avgEntryPrice
            val isLong = trade.direction == SimTradeDirection.LONG
            val unrealized = if (trade.status.isPositionOpen && trade.avgEntryPrice > 0.0) {
                val diff = if (isLong) {
                    currentPrice - trade.avgEntryPrice
                } else {
                    trade.avgEntryPrice - currentPrice
                }
                diff * trade.remainingQuantity
            } else {
                0.0
            }
            if (trade.status.isPositionOpen) {
                totalOpenPnl += unrealized
            }
            openPositions.add(
                WidgetSimBotPosition(
                    coinId = trade.coinId,
                    symbol = trade.coinSymbol.trim().uppercase(Locale.US),
                    direction = trade.direction.name,
                    unrealizedPnlUsd = unrealized,
                    status = trade.status.name
                )
            )
        }

        val sortedPositions = openPositions
            .sortedByDescending { it.status == SimTradeStatus.OPEN.name || it.status == SimTradeStatus.PARTIAL_TP1.name }

        return WidgetSimBotSummary(
            isActive = isActive,
            isMonitoring = isActive && sortedPositions.isEmpty(),
            profileKey = (account?.profile ?: SimBotRiskProfile.MODERATE).storageKey,
            openPnlUsd = totalOpenPnl,
            activePositionsCount = activeTrades.count { it.status.isActive },
            maxPositions = MAX_SIMBOT_POSITIONS,
            monitoredCoinsCount = trackedCoins.size,
            startedAtMillis = account?.lastActiveAtMillis,
            positions = sortedPositions.take(2)
        )
    }

    private companion object {
        const val MAX_PREFETCHED_ICONS = 20
        const val MAX_SIMBOT_POSITIONS = 3
    }
}
