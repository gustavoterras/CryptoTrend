package br.com.terras.app.cryptotrend.widget.worker

import android.content.Context
import androidx.glance.appwidget.updateAll
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import br.com.terras.app.cryptotrend.widget.data.WidgetRefreshEngine
import br.com.terras.app.cryptotrend.widget.data.WidgetSnapshotStore
import br.com.terras.app.cryptotrend.widget.widgets.FavoritesWidget
import br.com.terras.app.cryptotrend.widget.widgets.PortfolioWidget
import br.com.terras.app.cryptotrend.widget.widgets.SimBotWidget
import br.com.terras.app.cryptotrend.widget.widgets.SingleCoinWidget
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent

/**
 * Single consolidated WorkManager worker that refreshes all active CryptoTrend home screen
 * widgets with one deduplicated CoinGecko batch call, preserving old snapshots on error.
 */
class WidgetRefreshWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface WidgetWorkerEntryPoint {
        fun refreshEngine(): WidgetRefreshEngine
        fun snapshotStore(): WidgetSnapshotStore
    }

    override suspend fun doWork(): Result {
        val entryPoint = EntryPointAccessors.fromApplication(
            applicationContext,
            WidgetWorkerEntryPoint::class.java
        )
        val engine = entryPoint.refreshEngine()
        val store = entryPoint.snapshotStore()
        val inventory = engine.getActiveInventory()

        if (!inventory.hasAny) {
            return Result.success()
        }

        val targetIds = inputData.getIntArray(KEY_TARGET_WIDGET_IDS)?.toList()
            ?.takeIf { it.isNotEmpty() }
            ?: inventory.allIds

        store.markRefreshing(targetIds, refreshing = true)
        return try {
            val useNetwork = inputData.getBoolean(KEY_USE_NETWORK, true)
            val succeeded = engine.refreshAll(useNetwork = useNetwork)
            updateAllWidgets(applicationContext, inventory)
            when {
                succeeded -> Result.success()
                runAttemptCount < MAX_RETRY_ATTEMPTS -> Result.retry()
                else -> Result.success() // keep last valid snapshot without aggressive retry loops
            }
        } finally {
            store.markRefreshing(targetIds, refreshing = false)
            updateAllWidgets(applicationContext, inventory)
        }
    }

    private suspend fun updateAllWidgets(
        context: Context,
        inventory: br.com.terras.app.cryptotrend.widget.data.ActiveWidgetInventory
    ) {
        if (inventory.hasPortfolio) runCatching { PortfolioWidget().updateAll(context) }
        if (inventory.hasFavorites) runCatching { FavoritesWidget().updateAll(context) }
        if (inventory.hasSingleCoin) runCatching { SingleCoinWidget().updateAll(context) }
        if (inventory.hasSimBot) runCatching { SimBotWidget().updateAll(context) }
    }

    companion object {
        const val KEY_USE_NETWORK = "key_use_network"
        const val KEY_TARGET_WIDGET_IDS = "key_target_widget_ids"
        private const val MAX_RETRY_ATTEMPTS = 2
    }
}
