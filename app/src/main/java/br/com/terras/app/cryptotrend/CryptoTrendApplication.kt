package br.com.terras.app.cryptotrend

import android.app.Application
import android.content.Context
import br.com.terras.app.common.settings.AppSettingsBootCache
import br.com.terras.app.common.settings.AppSettingsRuntime
import br.com.terras.app.cryptotrend.ads.AdMobInitializer
import br.com.terras.app.cryptotrend.ads.AdMobRewardedAdController
import br.com.terras.app.cryptotrend.alerts.PriceAlertNotificationHelper
import br.com.terras.app.cryptotrend.simbot.SimBotServiceController
import br.com.terras.app.cryptotrend.widget.worker.WidgetSyncCoordinator
import br.com.terras.app.database.alerts.PriceAlertLocalRepository
import br.com.terras.app.database.alerts.PriceAlertScheduler
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class CryptoTrendApplication : Application() {

    @Inject
    lateinit var notificationHelper: PriceAlertNotificationHelper

    @Inject
    lateinit var alertRepository: PriceAlertLocalRepository

    @Inject
    lateinit var alertScheduler: PriceAlertScheduler

    @Inject
    lateinit var rewardedAdController: AdMobRewardedAdController

    @Inject
    lateinit var simBotServiceController: SimBotServiceController

    @Inject
    lateinit var widgetSyncCoordinator: WidgetSyncCoordinator

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun attachBaseContext(base: Context) {
        val state = AppSettingsBootCache.readOrSeed(base)
        AppSettingsRuntime.syncFromState(state)
        super.attachBaseContext(AppSettingsRuntime.wrapContextWithSavedLocale(base))
    }

    override fun onCreate() {
        super.onCreate()
        val state = AppSettingsBootCache.readOrSeed(this)
        AppSettingsRuntime.syncFromState(state)
        AppSettingsRuntime.applyLanguageToProcess(state.language)
        notificationHelper.ensureChannel()
        rewardedAdController.registerLifecycleCallbacks()
        simBotServiceController.startObserving()
        widgetSyncCoordinator.startObserving()
        applicationScope.launch {
            AdMobInitializer.initialize(this@CryptoTrendApplication) { initialized ->
                if (initialized) {
                    rewardedAdController.preload()
                }
            }
            runCatching {
                alertScheduler.syncSchedule(alertRepository.hasActiveAlerts())
            }
        }
    }
}