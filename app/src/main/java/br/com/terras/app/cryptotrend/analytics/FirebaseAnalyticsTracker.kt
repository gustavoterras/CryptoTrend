package br.com.terras.app.cryptotrend.analytics

import android.content.Context
import android.os.Bundle
import br.com.terras.app.common.analytics.AnalyticsEvent
import br.com.terras.app.common.analytics.AnalyticsSanitizer
import br.com.terras.app.common.analytics.AnalyticsTracker
import com.google.firebase.analytics.FirebaseAnalytics
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FirebaseAnalyticsTracker @Inject constructor(
    @ApplicationContext context: Context
) : AnalyticsTracker {

    private val firebaseAnalytics: FirebaseAnalytics = FirebaseAnalytics.getInstance(context)

    override fun track(event: AnalyticsEvent) {
        val bundle = event.toBundle()
        firebaseAnalytics.logEvent(event.name, bundle)
    }

    private fun AnalyticsEvent.toBundle(): Bundle = Bundle().apply {
        when (this@toBundle) {
            is AnalyticsEvent.ScreenView -> {
                putSafeString(FirebaseAnalytics.Param.SCREEN_NAME, screenName)
                putSafeString(FirebaseAnalytics.Param.SCREEN_CLASS, screenClass)
            }
            is AnalyticsEvent.TabSelected -> {
                putSafeString("screen", screen)
                putSafeString("tab", tab)
            }
            is AnalyticsEvent.AlertCreated -> {
                putSafeString("alert_type", alertType)
                putSafeString("coin_id", coinId)
            }
            is AnalyticsEvent.AlertToggled -> {
                putSafeString("alert_type", alertType)
                putSafeString("enabled", enabled.toString())
            }
            is AnalyticsEvent.AlertDeleted -> {
                putSafeString("alert_type", alertType)
            }
            is AnalyticsEvent.FavoriteToggled -> {
                putSafeString("coin_id", coinId)
                putSafeString("is_favorite", isFavorite.toString())
            }
            is AnalyticsEvent.AiAnalysisStarted -> {
                putSafeString("source", source)
                coinId?.takeIf { it.isNotBlank() }?.let { putSafeString("coin_id", it) }
            }
            is AnalyticsEvent.AiFollowUpSent -> {
                putSafeString("source", source)
            }
            is AnalyticsEvent.Search -> {
                putSafeString(FirebaseAnalytics.Param.SEARCH_TERM, AnalyticsSanitizer.sanitizeSearchTerm(searchTerm))
                putSafeString("scope", scope)
            }
            is AnalyticsEvent.SelectContent -> {
                putSafeString(FirebaseAnalytics.Param.CONTENT_TYPE, contentType)
                putSafeString(FirebaseAnalytics.Param.ITEM_ID, itemId)
                putSafeString("source", source)
            }
            is AnalyticsEvent.PortfolioTransactionSaved -> {
                putSafeString("tx_type", txType)
                putSafeString("mode", mode)
                putSafeString("coin_id", coinId)
            }
            is AnalyticsEvent.PortfolioTransactionDeleted -> {
                putSafeString("coin_id", coinId)
            }
            is AnalyticsEvent.PortfolioComparisonStarted -> {
                putLong("wallet_count", walletCount.toLong())
            }
            is AnalyticsEvent.ArticleOpened -> {
                putSafeString("source", source)
                putSafeString("domain", domain)
            }
        }
    }

    private fun Bundle.putSafeString(key: String, value: String) {
        val sanitized = AnalyticsSanitizer.sanitizeParam(value)
        if (sanitized.isNotEmpty()) {
            putString(key, sanitized)
        }
    }
}
