package br.com.terras.app.cryptotrend

import android.app.Application
import br.com.terras.app.cryptotrend.alerts.PriceAlertNotificationHelper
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

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        notificationHelper.ensureChannel()
        applicationScope.launch {
            runCatching {
                alertScheduler.syncSchedule(alertRepository.hasActiveAlerts())
            }
        }
    }
}