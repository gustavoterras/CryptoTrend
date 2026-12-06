package br.com.terras.app.cryptotrend.alerts

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import br.com.terras.app.database.alerts.PriceAlertScheduler
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class WorkManagerPriceAlertScheduler @Inject constructor(
    @ApplicationContext private val context: Context
) : PriceAlertScheduler {

    override fun syncSchedule(hasActiveAlerts: Boolean) {
        val workManager = WorkManager.getInstance(context)
        if (hasActiveAlerts) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = PeriodicWorkRequestBuilder<PriceAlertWorker>(
                REPEAT_INTERVAL_MINUTES,
                TimeUnit.MINUTES
            )
                .setConstraints(constraints)
                .setBackoffCriteria(
                    BackoffPolicy.EXPONENTIAL,
                    BACKOFF_MIN_MINUTES,
                    TimeUnit.MINUTES
                )
                .build()
            workManager.enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        } else {
            workManager.cancelUniqueWork(UNIQUE_WORK_NAME)
        }
    }

    private companion object {
        private const val UNIQUE_WORK_NAME = "cryptotrend_price_alert_periodic_check"
        private const val REPEAT_INTERVAL_MINUTES = 15L
        private const val BACKOFF_MIN_MINUTES = 15L
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class AlertsWorkerModule {

    @Binds
    @Singleton
    abstract fun bindPriceAlertScheduler(
        impl: WorkManagerPriceAlertScheduler
    ): PriceAlertScheduler
}
