package br.com.terras.app.cryptotrend.settings

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import br.com.terras.app.common.settings.AppCurrency
import br.com.terras.app.common.settings.AppLanguage
import br.com.terras.app.common.settings.AppSettingsRepository
import br.com.terras.app.common.settings.AppSettingsRuntime
import br.com.terras.app.common.settings.AppSettingsState
import br.com.terras.app.common.settings.AppThemeMode
import br.com.terras.app.database.alerts.ConfluenceAlertLocalRepository
import br.com.terras.app.database.alerts.PriceAlertLocalRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AppSettingsViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val settingsRepository: AppSettingsRepository,
    priceAlertRepository: PriceAlertLocalRepository,
    confluenceAlertRepository: ConfluenceAlertLocalRepository
) : ViewModel() {

    val settingsState: StateFlow<AppSettingsState> = settingsRepository.settings

    val activeAlertsCount: StateFlow<Int> = combine(
        priceAlertRepository.observeActiveAlertsCount(),
        confluenceAlertRepository.observeActiveAlertsCount()
    ) { priceCount, confluenceCount ->
        (priceCount + confluenceCount).coerceAtLeast(0)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = 0
    )

    fun setThemeMode(mode: AppThemeMode) {
        if (settingsState.value.themeMode == mode) return
        viewModelScope.launch {
            settingsRepository.setThemeMode(mode)
        }
    }

    fun setCurrency(currency: AppCurrency) {
        if (settingsState.value.currency == currency) return
        viewModelScope.launch {
            settingsRepository.setCurrency(currency)
        }
    }

    fun setLanguage(language: AppLanguage, onApplied: () -> Unit) {
        if (settingsState.value.language == language) return
        viewModelScope.launch {
            settingsRepository.setLanguage(language)
            AppSettingsRuntime.applyLanguageToProcess(language)
            onApplied()
        }
    }

    fun completeOnboarding() {
        if (settingsState.value.onboardingCompleted) return
        viewModelScope.launch {
            settingsRepository.setOnboardingCompleted(true)
        }
    }
}
