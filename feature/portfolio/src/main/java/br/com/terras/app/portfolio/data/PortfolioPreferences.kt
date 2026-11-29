package br.com.terras.app.portfolio.data

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

interface PortfolioPreferences {
    fun isPrivacyModeEnabled(): Boolean
    fun setPrivacyModeEnabled(enabled: Boolean)
}

class SharedPreferencesPortfolioPreferences @Inject constructor(
    @ApplicationContext context: Context
) : PortfolioPreferences {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun isPrivacyModeEnabled(): Boolean =
        prefs.getBoolean(KEY_PRIVACY_MODE, false)

    override fun setPrivacyModeEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_PRIVACY_MODE, enabled).apply()
    }

    private companion object {
        const val PREFS_NAME = "cryptotrend_portfolio_prefs"
        const val KEY_PRIVACY_MODE = "privacy_mode_enabled"
    }
}
