package br.com.terras.app.cryptotrend.alerts

import br.com.terras.app.coingecko.price.CoinGeckoSimplePriceService
import br.com.terras.app.database.alerts.ConfluenceAlertLocalRepository
import br.com.terras.app.database.alerts.NoOpConfluenceAlertLocalRepository
import br.com.terras.app.database.alerts.PriceAlertLocalRepository
import br.com.terras.app.database.alerts.PriceAlertRecord
import br.com.terras.app.database.alerts.PriceAlertScheduler
import br.com.terras.app.network.resilience.NetworkCircuitBreaker
import br.com.terras.app.network.resilience.ProviderId
import kotlinx.coroutines.CancellationException
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PriceAlertEvaluator @Inject constructor(
    private val alertRepository: PriceAlertLocalRepository,
    private val simplePriceService: CoinGeckoSimplePriceService,
    private val circuitBreaker: NetworkCircuitBreaker,
    private val scheduler: PriceAlertScheduler,
    private val confluenceAlertRepository: ConfluenceAlertLocalRepository = NoOpConfluenceAlertLocalRepository
) {
    suspend fun evaluateActiveAlerts(
        nowMillis: Long = System.currentTimeMillis(),
        onTriggered: (alert: PriceAlertRecord, currentPrice: Double) -> Unit
    ): Boolean {
        val activeAlerts = alertRepository.getActiveAlerts()
        if (activeAlerts.isEmpty()) {
            scheduler.syncSchedule(hasActiveAlerts = confluenceAlertRepository.hasActiveAlerts())
            return true
        }

        var hadNetworkFailure = false
        val alertsByCurrency = activeAlerts.groupBy { alert ->
            alert.vsCurrency.trim().lowercase(Locale.US).ifEmpty { DEFAULT_CURRENCY }
        }

        alertsByCurrency.forEach { (currency, alertsInCurrency) ->
            val eligibleAlerts = alertsInCurrency.filter { it.canTriggerAt(nowMillis) }
            if (eligibleAlerts.isEmpty()) return@forEach

            val coinIds = eligibleAlerts
                .asSequence()
                .map { it.coinId.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
                .toList()
            if (coinIds.isEmpty()) return@forEach

            val quotes = try {
                circuitBreaker.execute(ProviderId.COINGECKO) {
                    simplePriceService.getSimplePrices(ids = coinIds, vsCurrency = currency)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                hadNetworkFailure = true
                return@forEach
            }

            eligibleAlerts.forEach { alert ->
                val currentPrice = quotes[alert.coinId]?.price ?: return@forEach
                if (alert.isSatisfiedBy(currentPrice)) {
                    alertRepository.markTriggered(
                        alertId = alert.id,
                        triggeredPrice = currentPrice,
                        repeating = alert.repeatEnabled,
                        triggeredAtMillis = nowMillis
                    )
                    onTriggered(alert, currentPrice)
                }
            }
        }

        return !hadNetworkFailure
    }

    private companion object {
        private const val DEFAULT_CURRENCY = "usd"
    }
}
