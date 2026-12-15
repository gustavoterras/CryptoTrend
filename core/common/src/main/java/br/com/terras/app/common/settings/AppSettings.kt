package br.com.terras.app.common.settings

import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import java.util.Locale

enum class AppThemeMode(val storageKey: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark");

    companion object {
        fun fromStorage(raw: String?): AppThemeMode =
            entries.firstOrNull { it.storageKey.equals(raw, ignoreCase = true) } ?: SYSTEM
    }
}

enum class AppLanguage(val storageKey: String, val languageTag: String) {
    PT("pt", "pt"),
    EN("en", "en");

    fun toLocale(): Locale = if (this == PT) Locale("pt", "BR") else Locale.US

    companion object {
        fun fromLocale(locale: Locale): AppLanguage =
            if (locale.language.equals("pt", ignoreCase = true)) PT else EN

        fun fromStorage(raw: String?, fallbackLocale: Locale = Locale.getDefault()): AppLanguage =
            entries.firstOrNull { it.storageKey.equals(raw, ignoreCase = true) }
                ?: fromLocale(fallbackLocale)
    }
}

enum class AppCurrency(
    val storageKey: String,
    val vsCurrency: String,
    val code: String,
    val symbol: String
) {
    USD(storageKey = "usd", vsCurrency = "usd", code = "USD", symbol = "$"),
    BRL(storageKey = "brl", vsCurrency = "brl", code = "BRL", symbol = "R$");

    fun toMoneyLocale(): Locale = if (this == BRL) Locale("pt", "BR") else Locale.US

    companion object {
        fun fromLocale(locale: Locale): AppCurrency =
            if (locale.language.equals("pt", ignoreCase = true)) BRL else USD

        fun fromStorage(raw: String?, fallbackLocale: Locale = Locale.getDefault()): AppCurrency =
            entries.firstOrNull {
                it.storageKey.equals(raw, ignoreCase = true) ||
                    it.vsCurrency.equals(raw, ignoreCase = true)
            } ?: fromLocale(fallbackLocale)
    }
}

data class AppSettingsState(
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val language: AppLanguage = AppLanguage.fromLocale(Locale.getDefault()),
    val currency: AppCurrency = AppCurrency.fromLocale(Locale.getDefault())
)

object AppSettingsRuntime {
    @Volatile
    var activeCurrency: AppCurrency? = null

    @Volatile
    var activeLanguage: AppLanguage? = null

    fun syncFromState(state: AppSettingsState) {
        activeCurrency = state.currency
        activeLanguage = state.language
    }

    fun applyLanguageToProcess(language: AppLanguage) {
        activeLanguage = language
        val targetLocale = language.toLocale()
        Locale.setDefault(targetLocale)
    }

    fun wrapContextWithSavedLocale(base: Context): Context {
        val state = AppSettingsBootCache.readOrSeed(base)
        syncFromState(state)
        val targetLocale = state.language.toLocale()
        Locale.setDefault(targetLocale)
        val config = Configuration(base.resources.configuration)
        config.setLocales(LocaleList(targetLocale))
        return base.createConfigurationContext(config)
    }
}

object AppSettingsBootCache {
    private const val PREFS_NAME = "cryptotrend_app_settings_boot"
    private const val KEY_THEME = "theme_mode"
    private const val KEY_LANGUAGE = "app_language"
    private const val KEY_CURRENCY = "app_currency"

    fun readOrSeed(context: Context): AppSettingsState {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val systemLocale = context.resources.configuration.locales.let { list ->
            if (!list.isEmpty) list[0] else Locale.getDefault()
        }
        val storedTheme = prefs.getString(KEY_THEME, null)
        val storedLang = prefs.getString(KEY_LANGUAGE, null)
        val storedCurrency = prefs.getString(KEY_CURRENCY, null)

        val resolved = AppSettingsState(
            themeMode = AppThemeMode.fromStorage(storedTheme),
            language = AppLanguage.fromStorage(storedLang, systemLocale),
            currency = AppCurrency.fromStorage(storedCurrency, systemLocale)
        )

        if (storedTheme == null || storedLang == null || storedCurrency == null) {
            prefs.edit()
                .putString(KEY_THEME, resolved.themeMode.storageKey)
                .putString(KEY_LANGUAGE, resolved.language.storageKey)
                .putString(KEY_CURRENCY, resolved.currency.storageKey)
                .apply()
        }

        return resolved
    }

    fun write(context: Context, state: AppSettingsState) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_THEME, state.themeMode.storageKey)
            .putString(KEY_LANGUAGE, state.language.storageKey)
            .putString(KEY_CURRENCY, state.currency.storageKey)
            .apply()
    }
}
