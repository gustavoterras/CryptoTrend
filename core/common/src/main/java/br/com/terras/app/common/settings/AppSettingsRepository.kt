package br.com.terras.app.common.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

private val Context.appSettingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "cryptotrend_app_settings"
)

interface AppSettingsRepository {
    val settings: StateFlow<AppSettingsState>
    val languageFlow: Flow<AppLanguage>
        get() = settings.map { it.language }
    val currencyFlow: Flow<AppCurrency>
        get() = settings.map { it.currency }
    val tradingQuoteFlow: Flow<AppTradingQuote>
        get() = settings.map { it.tradingQuote }
    val chartDaysFlow: Flow<Int>
        get() = settings.map { it.selectedChartDays }
    val chartTypeFlow: Flow<AppChartType>
        get() = settings.map { it.chartType }
    val onboardingCompletedFlow: Flow<Boolean>
        get() = settings.map { it.onboardingCompleted }

    fun currentSettings(): AppSettingsState = settings.value
    suspend fun setThemeMode(mode: AppThemeMode)
    suspend fun setLanguage(language: AppLanguage)
    suspend fun setCurrency(currency: AppCurrency)
    suspend fun setTradingQuote(tradingQuote: AppTradingQuote)
    suspend fun setSelectedChartDays(days: Int)
    suspend fun setChartType(chartType: AppChartType)
    suspend fun setOnboardingCompleted(completed: Boolean)
}

class NoOpAppSettingsRepository(
    initialState: AppSettingsState = AppSettingsState()
) : AppSettingsRepository {
    private val mutableSettings = MutableStateFlow(initialState)
    override val settings: StateFlow<AppSettingsState> = mutableSettings.asStateFlow()

    override suspend fun setThemeMode(mode: AppThemeMode) {
        mutableSettings.value = mutableSettings.value.copy(themeMode = mode)
    }

    override suspend fun setLanguage(language: AppLanguage) {
        mutableSettings.value = mutableSettings.value.copy(language = language)
    }

    override suspend fun setCurrency(currency: AppCurrency) {
        mutableSettings.value = mutableSettings.value.copy(currency = currency)
    }

    override suspend fun setTradingQuote(tradingQuote: AppTradingQuote) {
        mutableSettings.value = mutableSettings.value.copy(tradingQuote = tradingQuote)
    }

    override suspend fun setSelectedChartDays(days: Int) {
        mutableSettings.value = mutableSettings.value.copy(selectedChartDays = days)
    }

    override suspend fun setChartType(chartType: AppChartType) {
        mutableSettings.value = mutableSettings.value.copy(chartType = chartType)
    }

    override suspend fun setOnboardingCompleted(completed: Boolean) {
        mutableSettings.value = mutableSettings.value.copy(onboardingCompleted = completed)
    }
}

@Singleton
class DataStoreAppSettingsRepository @Inject constructor(
    @ApplicationContext private val context: Context
) : AppSettingsRepository {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val initialSnapshot: AppSettingsState = AppSettingsBootCache.readOrSeed(context).also {
        AppSettingsRuntime.syncFromState(it)
    }

    private val _settings = MutableStateFlow(initialSnapshot)
    override val settings: StateFlow<AppSettingsState> = _settings.asStateFlow()

    init {
        scope.launch {
            context.appSettingsDataStore.data.collect { prefs ->
                val current = _settings.value
                val theme = prefs[KEY_THEME]?.let { AppThemeMode.fromStorage(it) } ?: current.themeMode
                val lang = prefs[KEY_LANGUAGE]?.let { AppLanguage.fromStorage(it) } ?: current.language
                val currency = prefs[KEY_CURRENCY]?.let { AppCurrency.fromStorage(it) } ?: current.currency
                val tradingQuote = prefs[KEY_TRADING_QUOTE]?.let { AppTradingQuote.fromStorage(it) } ?: current.tradingQuote
                val chartDays = prefs[KEY_CHART_DAYS]?.takeIf { it != 0 } ?: current.selectedChartDays
                val chartType = prefs[KEY_CHART_TYPE]?.let { AppChartType.fromStorage(it) } ?: current.chartType
                val onboardingCompleted = prefs[KEY_ONBOARDING_COMPLETED] ?: current.onboardingCompleted
                val updated = AppSettingsState(
                    themeMode = theme,
                    language = lang,
                    currency = currency,
                    tradingQuote = tradingQuote,
                    selectedChartDays = chartDays,
                    chartType = chartType,
                    onboardingCompleted = onboardingCompleted
                )
                if (updated != current) {
                    _settings.value = updated
                    AppSettingsRuntime.syncFromState(updated)
                    AppSettingsBootCache.write(context, updated)
                } else if (
                    prefs[KEY_THEME] == null ||
                    prefs[KEY_LANGUAGE] == null ||
                    prefs[KEY_CURRENCY] == null ||
                    prefs[KEY_TRADING_QUOTE] == null ||
                    prefs[KEY_CHART_DAYS] == null ||
                    prefs[KEY_CHART_TYPE] == null ||
                    prefs[KEY_ONBOARDING_COMPLETED] == null
                ) {
                    persistToDataStore(updated)
                }
            }
        }
    }

    override suspend fun setThemeMode(mode: AppThemeMode) {
        val next = _settings.value.copy(themeMode = mode)
        _settings.value = next
        AppSettingsBootCache.write(context, next)
        persistToDataStore(next)
    }

    override suspend fun setLanguage(language: AppLanguage) {
        val next = _settings.value.copy(language = language)
        _settings.value = next
        AppSettingsRuntime.applyLanguageToProcess(language)
        AppSettingsBootCache.write(context, next)
        persistToDataStore(next)
    }

    override suspend fun setCurrency(currency: AppCurrency) {
        val next = _settings.value.copy(currency = currency)
        _settings.value = next
        AppSettingsRuntime.activeCurrency = currency
        AppSettingsBootCache.write(context, next)
        persistToDataStore(next)
    }

    override suspend fun setTradingQuote(tradingQuote: AppTradingQuote) {
        if (_settings.value.tradingQuote == tradingQuote) return
        val next = _settings.value.copy(tradingQuote = tradingQuote)
        _settings.value = next
        AppSettingsRuntime.activeTradingQuote = tradingQuote
        AppSettingsBootCache.write(context, next)
        persistToDataStore(next)
    }

    override suspend fun setSelectedChartDays(days: Int) {
        if (days == 0 || _settings.value.selectedChartDays == days) return
        val next = _settings.value.copy(selectedChartDays = days)
        _settings.value = next
        AppSettingsBootCache.write(context, next)
        persistToDataStore(next)
    }

    override suspend fun setChartType(chartType: AppChartType) {
        if (_settings.value.chartType == chartType) return
        val next = _settings.value.copy(chartType = chartType)
        _settings.value = next
        AppSettingsBootCache.write(context, next)
        persistToDataStore(next)
    }

    override suspend fun setOnboardingCompleted(completed: Boolean) {
        if (_settings.value.onboardingCompleted == completed) return
        val next = _settings.value.copy(onboardingCompleted = completed)
        _settings.value = next
        AppSettingsBootCache.write(context, next)
        persistToDataStore(next)
    }

    private suspend fun persistToDataStore(state: AppSettingsState) {
        context.appSettingsDataStore.edit { prefs ->
            prefs[KEY_THEME] = state.themeMode.storageKey
            prefs[KEY_LANGUAGE] = state.language.storageKey
            prefs[KEY_CURRENCY] = state.currency.storageKey
            prefs[KEY_TRADING_QUOTE] = state.tradingQuote.storageKey
            prefs[KEY_CHART_DAYS] = state.selectedChartDays
            prefs[KEY_CHART_TYPE] = state.chartType.storageKey
            prefs[KEY_ONBOARDING_COMPLETED] = state.onboardingCompleted
        }
    }

    private companion object {
        val KEY_THEME = stringPreferencesKey("theme_mode")
        val KEY_LANGUAGE = stringPreferencesKey("app_language")
        val KEY_CURRENCY = stringPreferencesKey("app_currency")
        val KEY_TRADING_QUOTE = stringPreferencesKey("app_trading_quote")
        val KEY_CHART_DAYS = intPreferencesKey("selected_chart_days")
        val KEY_CHART_TYPE = stringPreferencesKey("selected_chart_type")
        val KEY_ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class AppSettingsModule {
    @Binds
    @Singleton
    abstract fun bindAppSettingsRepository(
        impl: DataStoreAppSettingsRepository
    ): AppSettingsRepository
}
