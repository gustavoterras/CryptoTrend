package br.com.terras.app.cryptotrend.alerts

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent

class PriceAlertWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface PriceAlertWorkerEntryPoint {
        fun evaluator(): PriceAlertEvaluator
        fun confluenceEvaluator(): ConfluenceAlertEvaluator
        fun notificationHelper(): PriceAlertNotificationHelper
    }

    override suspend fun doWork(): Result {
        val entryPoint = EntryPointAccessors.fromApplication(
            applicationContext,
            PriceAlertWorkerEntryPoint::class.java
        )
        val evaluator = entryPoint.evaluator()
        val confluenceEvaluator = entryPoint.confluenceEvaluator()
        val notificationHelper = entryPoint.notificationHelper()

        val priceSucceeded = evaluator.evaluateActiveAlerts { alert, currentPrice ->
            notificationHelper.showTriggeredAlert(alert, currentPrice)
        }
        val confluenceSucceeded = confluenceEvaluator.evaluateActiveAlerts { alert, result ->
            notificationHelper.showTriggeredConfluenceAlert(alert, result)
        }

        return when {
            priceSucceeded && confluenceSucceeded -> Result.success()
            runAttemptCount < MAX_RETRY_ATTEMPTS -> Result.retry()
            else -> Result.failure()
        }
    }

    private companion object {
        private const val MAX_RETRY_ATTEMPTS = 3
    }
}
