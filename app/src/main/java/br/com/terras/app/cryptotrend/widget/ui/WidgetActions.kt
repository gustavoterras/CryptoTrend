package br.com.terras.app.cryptotrend.widget.ui

import android.content.Context
import android.content.Intent
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.updateAll
import br.com.terras.app.cryptotrend.simbot.SimBotForegroundService
import br.com.terras.app.cryptotrend.widget.data.WidgetRefreshEngine
import br.com.terras.app.cryptotrend.widget.data.WidgetSnapshotStore
import br.com.terras.app.cryptotrend.widget.widgets.PortfolioWidget
import br.com.terras.app.cryptotrend.widget.widgets.SimBotWidget
import br.com.terras.app.cryptotrend.widget.worker.WidgetSyncCoordinator
import br.com.terras.app.simbot.domain.SimBotPauseReason
import br.com.terras.app.simbot.session.SimBotSessionManager
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent

@EntryPoint
@InstallIn(SingletonComponent::class)
interface WidgetActionEntryPoint {
    fun syncCoordinator(): WidgetSyncCoordinator
    fun snapshotStore(): WidgetSnapshotStore
    fun refreshEngine(): WidgetRefreshEngine
    fun simBotSessionManager(): SimBotSessionManager
}

object WidgetActionKeys {
    val APP_WIDGET_ID = ActionParameters.Key<Int>("app_widget_id")
}

/**
 * Triggers a deduplicated immediate refresh via WorkManager.
 * Zero-argument constructor is required by Glance RunCallbackAction.
 */
class RefreshWidgetAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val entryPoint = EntryPointAccessors.fromApplication(
            context.applicationContext,
            WidgetActionEntryPoint::class.java
        )
        val widgetId = parameters[WidgetActionKeys.APP_WIDGET_ID]
        val ids = if (widgetId != null && widgetId != 0) intArrayOf(widgetId) else IntArray(0)
        entryPoint.syncCoordinator().enqueueImmediateRefresh(
            useNetwork = true,
            targetWidgetIds = ids
        )
    }
}

/**
 * Toggles the shared portfolio privacy mode (••••••) and immediately re-renders Portfolio widgets.
 */
class TogglePortfolioPrivacyAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val entryPoint = EntryPointAccessors.fromApplication(
            context.applicationContext,
            WidgetActionEntryPoint::class.java
        )
        entryPoint.snapshotStore().togglePortfolioPrivacyHidden()
        runCatching { PortfolioWidget().updateAll(context) }
    }
}

/**
 * Immediately pauses the simulation bot without opening the app and stops the foreground service.
 */
class PauseSimBotAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val entryPoint = EntryPointAccessors.fromApplication(
            context.applicationContext,
            WidgetActionEntryPoint::class.java
        )
        entryPoint.simBotSessionManager().pauseBot(SimBotPauseReason.USER)
        runCatching {
            context.stopService(Intent(context, SimBotForegroundService::class.java))
        }
        entryPoint.refreshEngine().patchSimBotSnapshotOnly()
        runCatching { SimBotWidget().updateAll(context) }
    }
}
