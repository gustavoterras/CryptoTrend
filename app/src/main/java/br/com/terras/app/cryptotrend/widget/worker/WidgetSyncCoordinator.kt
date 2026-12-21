package br.com.terras.app.cryptotrend.widget.worker

import android.content.Context
import androidx.glance.appwidget.updateAll
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import br.com.terras.app.common.settings.AppSettingsRepository
import br.com.terras.app.cryptotrend.widget.data.WidgetDomainLogic
import br.com.terras.app.cryptotrend.widget.data.WidgetRefreshEngine
import br.com.terras.app.cryptotrend.widget.data.WidgetSnapshotStore
import br.com.terras.app.cryptotrend.widget.widgets.FavoritesWidget
import br.com.terras.app.cryptotrend.widget.widgets.PortfolioWidget
import br.com.terras.app.cryptotrend.widget.widgets.SimBotWidget
import br.com.terras.app.database.favorites.FavoriteCoinsLocalRepository
import br.com.terras.app.database.portfolio.PortfolioLocalRepository
import br.com.terras.app.simbot.session.SimBotSessionManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Bridges in-app changes (favorites, portfolio transactions, SimBot state, currency/language)
 * to immediate widget snapshot refreshes and manages the single periodic WorkManager schedule.
 */
@Singleton
class WidgetSyncCoordinator @Inject constructor(
    @ApplicationContext private val context: Context,
    private val refreshEngine: WidgetRefreshEngine,
    private val snapshotStore: WidgetSnapshotStore,
    private val simBotSessionManager: SimBotSessionManager,
    private val favoriteCoinsRepository: FavoriteCoinsLocalRepository,
    private val portfolioRepository: PortfolioLocalRepository,
    private val appSettingsRepository: AppSettingsRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val observing = AtomicBoolean(false)

    @Suppress("OPT_IN_USAGE")
    fun startObserving() {
        if (!observing.compareAndSet(false, true)) return

        scope.launch {
            syncPeriodicSchedule()
        }

        // Instant SimBot widget updates (< 1s) whenever bot state, positions, or tracked coins change
        scope.launch {
            combine(
                simBotSessionManager.isBotActive,
                simBotSessionManager.activeTrades,
                simBotSessionManager.trackedCoins,
                simBotSessionManager.account
            ) { active, trades, tracked, account ->
                Triple(active, trades.size to trades.hashCode(), tracked.size to account?.profile)
            }
                .distinctUntilChanged()
                .collectLatest {
                    delay(250L)
                    if (refreshEngine.getActiveInventory().hasSimBot) {
                        refreshEngine.patchSimBotSnapshotOnly()
                        runCatching { SimBotWidget().updateAll(context) }
                    }
                }
        }

        // Push refresh on favorites change
        scope.launch {
            favoriteCoinsRepository.observeFavoriteIds()
                .distinctUntilChanged()
                .drop(1)
                .collectLatest {
                    delay(400L)
                    if (refreshEngine.getActiveInventory().hasFavorites) {
                        enqueueImmediateRefresh(useNetwork = true)
                    }
                }
        }

        // Push refresh on portfolio transactions change
        scope.launch {
            portfolioRepository.observeTransactionsChronological()
                .map { txs -> txs.size to txs.hashCode() }
                .distinctUntilChanged()
                .drop(1)
                .collectLatest {
                    delay(400L)
                    if (refreshEngine.getActiveInventory().hasPortfolio) {
                        enqueueImmediateRefresh(useNetwork = true)
                    }
                }
        }

        // Push refresh on currency or language switch
        scope.launch {
            appSettingsRepository.settings
                .map { it.currency to it.language }
                .distinctUntilChanged()
                .drop(1)
                .collectLatest {
                    delay(300L)
                    if (refreshEngine.getActiveInventory().hasAny) {
                        enqueueImmediateRefresh(useNetwork = true)
                    }
                }
        }
    }

    suspend fun syncPeriodicSchedule(forceUpdateInterval: Boolean = false) {
        val inventory = refreshEngine.getActiveInventory()
        val workManager = WorkManager.getInstance(context)
        if (WidgetDomainLogic.shouldCancelPeriodicWork(inventory.allIds.size)) {
            workManager.cancelUniqueWork(UNIQUE_PERIODIC_WORK_NAME)
            return
        }
        val intervalMinutes = snapshotStore.readRefreshIntervalMinutes()
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = PeriodicWorkRequestBuilder<WidgetRefreshWorker>(
            intervalMinutes,
            TimeUnit.MINUTES
        )
            .setConstraints(constraints)
            .setBackoffCriteria(
                BackoffPolicy.EXPONENTIAL,
                BACKOFF_MIN_SECONDS,
                TimeUnit.SECONDS
            )
            .build()
        workManager.enqueueUniquePeriodicWork(
            UNIQUE_PERIODIC_WORK_NAME,
            if (forceUpdateInterval) ExistingPeriodicWorkPolicy.UPDATE else ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }

    fun enqueueImmediateRefresh(
        useNetwork: Boolean = true,
        targetWidgetIds: IntArray = IntArray(0)
    ) {
        val inventory = refreshEngine.getActiveInventory()
        if (!inventory.hasAny) return
        val inputData = Data.Builder()
            .putBoolean(WidgetRefreshWorker.KEY_USE_NETWORK, useNetwork)
            .apply {
                if (targetWidgetIds.isNotEmpty()) {
                    putIntArray(WidgetRefreshWorker.KEY_TARGET_WIDGET_IDS, targetWidgetIds)
                }
            }
            .build()
        val request = OneTimeWorkRequestBuilder<WidgetRefreshWorker>()
            .setInputData(inputData)
            .setBackoffCriteria(
                BackoffPolicy.EXPONENTIAL,
                BACKOFF_MIN_SECONDS,
                TimeUnit.SECONDS
            )
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            UNIQUE_ONE_TIME_WORK_NAME,
            ExistingWorkPolicy.KEEP,
            request
        )
    }

    suspend fun onWidgetsDeleted(deletedIds: IntArray) {
        snapshotStore.removeConfigs(deletedIds)
        syncPeriodicSchedule()
    }

    suspend fun refreshSimBotWidgetNow() {
        refreshEngine.patchSimBotSnapshotOnly()
        runCatching { SimBotWidget().updateAll(context) }
    }

    suspend fun refreshPortfolioWidgetNow() {
        runCatching { PortfolioWidget().updateAll(context) }
    }

    suspend fun refreshFavoritesWidgetNow() {
        runCatching { FavoritesWidget().updateAll(context) }
    }

    companion object {
        const val UNIQUE_PERIODIC_WORK_NAME = "cryptotrend_widgets_periodic_refresh"
        const val UNIQUE_ONE_TIME_WORK_NAME = "cryptotrend_widgets_immediate_refresh"
        private const val BACKOFF_MIN_SECONDS = 30L
    }
}
