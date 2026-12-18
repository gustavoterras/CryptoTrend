package br.com.terras.app.common.analytics

import java.net.URI
import java.util.Locale

interface AnalyticsTracker {
    fun track(event: AnalyticsEvent)
}

object NoOpAnalyticsTracker : AnalyticsTracker {
    override fun track(event: AnalyticsEvent) = Unit
}

sealed interface AnalyticsEvent {
    val name: String

    data class ScreenView(
        val screenName: String,
        val screenClass: String = screenName
    ) : AnalyticsEvent {
        override val name: String = NAME

        companion object {
            const val NAME = "screen_view"
        }
    }

    data class TabSelected(
        val screen: String,
        val tab: String
    ) : AnalyticsEvent {
        override val name: String = NAME

        companion object {
            const val NAME = "tab_selected"
        }
    }

    data class AlertCreated(
        val alertType: String,
        val coinId: String
    ) : AnalyticsEvent {
        override val name: String = NAME

        companion object {
            const val NAME = "alert_created"
            const val TYPE_PRICE = "price"
            const val TYPE_CONFLUENCE = "confluence"
        }
    }

    data class AlertToggled(
        val alertType: String,
        val enabled: Boolean
    ) : AnalyticsEvent {
        override val name: String = NAME

        companion object {
            const val NAME = "alert_toggled"
        }
    }

    data class AlertDeleted(
        val alertType: String
    ) : AnalyticsEvent {
        override val name: String = NAME

        companion object {
            const val NAME = "alert_deleted"
        }
    }

    data class FavoriteToggled(
        val coinId: String,
        val isFavorite: Boolean
    ) : AnalyticsEvent {
        override val name: String = NAME

        companion object {
            const val NAME = "favorite_toggled"
        }
    }

    data class AiAnalysisStarted(
        val source: String,
        val coinId: String? = null
    ) : AnalyticsEvent {
        override val name: String = NAME

        companion object {
            const val NAME = "ai_analysis_started"
            const val SOURCE_CHART = "chart"
            const val SOURCE_MACRO = "macro"
            const val SOURCE_PORTFOLIO = "portfolio"
        }
    }

    data class AiFollowUpSent(
        val source: String
    ) : AnalyticsEvent {
        override val name: String = NAME

        companion object {
            const val NAME = "ai_followup_sent"
            const val SOURCE_CHART = "chart"
            const val SOURCE_PORTFOLIO = "portfolio"
        }
    }

    data class Search(
        val searchTerm: String,
        val scope: String
    ) : AnalyticsEvent {
        override val name: String = NAME

        companion object {
            const val NAME = "search"
            const val SCOPE_CRYPTO = "crypto"
            const val SCOPE_TRENDING = "trending"
            const val SCOPE_RWA = "rwa"
        }
    }

    data class SelectContent(
        val contentType: String,
        val itemId: String,
        val source: String
    ) : AnalyticsEvent {
        override val name: String = NAME

        companion object {
            const val NAME = "select_content"
            const val TYPE_COIN = "coin"
        }
    }

    data class PortfolioTransactionSaved(
        val txType: String,
        val mode: String,
        val coinId: String
    ) : AnalyticsEvent {
        override val name: String = NAME

        companion object {
            const val NAME = "portfolio_transaction_saved"
            const val MODE_CREATE = "create"
            const val MODE_EDIT = "edit"
        }
    }

    data class PortfolioTransactionDeleted(
        val coinId: String
    ) : AnalyticsEvent {
        override val name: String = NAME

        companion object {
            const val NAME = "portfolio_transaction_deleted"
        }
    }

    data class PortfolioComparisonStarted(
        val walletCount: Int
    ) : AnalyticsEvent {
        override val name: String = NAME

        companion object {
            const val NAME = "portfolio_comparison_started"
        }
    }

    data class ArticleOpened(
        val source: String,
        val domain: String
    ) : AnalyticsEvent {
        override val name: String = NAME

        companion object {
            const val NAME = "article_opened"
            const val SOURCE_FEEDS = "feeds"
            const val SOURCE_COIN_DETAIL = "coin_detail"
        }
    }
}

object AnalyticsSanitizer {
    private const val MAX_SEARCH_TERM_LENGTH = 60
    private const val MAX_PARAM_LENGTH = 100

    fun sanitizeParam(value: String): String =
        value.trim().take(MAX_PARAM_LENGTH)

    fun sanitizeSearchTerm(raw: String): String =
        raw.trim().lowercase(Locale.ROOT).take(MAX_SEARCH_TERM_LENGTH)

    fun extractDomain(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return "unknown"
        return runCatching {
            val host = URI(trimmed).host.orEmpty()
                .lowercase(Locale.ROOT)
                .removePrefix("www.")
            host.takeIf { it.isNotBlank() }?.take(MAX_PARAM_LENGTH) ?: "unknown"
        }.getOrDefault("unknown")
    }
}
