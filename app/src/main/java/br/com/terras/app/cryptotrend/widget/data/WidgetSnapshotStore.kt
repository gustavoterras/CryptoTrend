package br.com.terras.app.cryptotrend.widget.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import br.com.terras.app.cryptotrend.widget.model.WidgetDefaults
import br.com.terras.app.cryptotrend.widget.model.WidgetInstanceConfig
import br.com.terras.app.cryptotrend.widget.model.WidgetRefreshSnapshot
import br.com.terras.app.cryptotrend.widget.model.WidgetType
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

private val Context.widgetDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "cryptotrend_widgets_store"
)

@Singleton
class WidgetSnapshotStore @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        isLenient = true
    }

    @Volatile
    private var refreshingIds: Set<Int> = emptySet()

    fun isWidgetRefreshing(appWidgetId: Int): Boolean = appWidgetId in refreshingIds

    fun markRefreshing(appWidgetIds: Collection<Int>, refreshing: Boolean) {
        refreshingIds = if (refreshing) {
            refreshingIds + appWidgetIds
        } else {
            refreshingIds - appWidgetIds.toSet()
        }
    }

    suspend fun readSnapshot(): WidgetRefreshSnapshot {
        val raw = context.widgetDataStore.data.first()[KEY_SNAPSHOT_JSON] ?: return WidgetRefreshSnapshot()
        return runCatching { json.decodeFromString<WidgetRefreshSnapshot>(raw) }
            .getOrDefault(WidgetRefreshSnapshot())
    }

    suspend fun writeSnapshot(snapshot: WidgetRefreshSnapshot) {
        val encoded = json.encodeToString(snapshot)
        context.widgetDataStore.edit { prefs ->
            prefs[KEY_SNAPSHOT_JSON] = encoded
        }
    }

    suspend fun updateSnapshot(transform: (WidgetRefreshSnapshot) -> WidgetRefreshSnapshot): WidgetRefreshSnapshot {
        var result = WidgetRefreshSnapshot()
        context.widgetDataStore.edit { prefs ->
            val current = prefs[KEY_SNAPSHOT_JSON]
                ?.let { runCatching { json.decodeFromString<WidgetRefreshSnapshot>(it) }.getOrNull() }
                ?: WidgetRefreshSnapshot()
            result = transform(current)
            prefs[KEY_SNAPSHOT_JSON] = json.encodeToString(result)
        }
        return result
    }

    suspend fun readAllConfigs(): Map<Int, WidgetInstanceConfig> {
        val raw = context.widgetDataStore.data.first()[KEY_CONFIGS_JSON] ?: return emptyMap()
        return runCatching { json.decodeFromString<Map<String, WidgetInstanceConfig>>(raw) }
            .getOrDefault(emptyMap())
            .entries
            .mapNotNull { (key, value) -> key.toIntOrNull()?.let { it to value } }
            .toMap()
    }

    suspend fun readConfig(appWidgetId: Int, defaultType: WidgetType): WidgetInstanceConfig {
        return readAllConfigs()[appWidgetId] ?: WidgetInstanceConfig(
            appWidgetId = appWidgetId,
            widgetType = defaultType,
            selectedCoinId = if (defaultType == WidgetType.SINGLE_COIN) {
                WidgetDefaults.DEFAULT_SINGLE_COIN_ID
            } else {
                null
            }
        )
    }

    suspend fun saveConfig(config: WidgetInstanceConfig) {
        context.widgetDataStore.edit { prefs ->
            val current = decodeConfigs(prefs[KEY_CONFIGS_JSON]).toMutableMap()
            current[config.appWidgetId] = config
            prefs[KEY_CONFIGS_JSON] = encodeConfigs(current)
        }
    }

    suspend fun removeConfigs(appWidgetIds: IntArray) {
        if (appWidgetIds.isEmpty()) return
        context.widgetDataStore.edit { prefs ->
            val current = decodeConfigs(prefs[KEY_CONFIGS_JSON])
            val pruned = WidgetDomainLogic.removeDeletedConfigs(current, appWidgetIds)
            prefs[KEY_CONFIGS_JSON] = encodeConfigs(pruned)
        }
    }

    suspend fun isPortfolioPrivacyHidden(): Boolean {
        return context.widgetDataStore.data.first()[KEY_PORTFOLIO_PRIVACY] ?: false
    }

    suspend fun setPortfolioPrivacyHidden(hidden: Boolean) {
        context.widgetDataStore.edit { prefs ->
            prefs[KEY_PORTFOLIO_PRIVACY] = hidden
        }
    }

    suspend fun togglePortfolioPrivacyHidden(): Boolean {
        var next = false
        context.widgetDataStore.edit { prefs ->
            next = !(prefs[KEY_PORTFOLIO_PRIVACY] ?: false)
            prefs[KEY_PORTFOLIO_PRIVACY] = next
        }
        return next
    }

    suspend fun readRefreshIntervalMinutes(): Long {
        val raw = context.widgetDataStore.data.first()[KEY_REFRESH_INTERVAL_MIN]
            ?: WidgetDefaults.DEFAULT_REFRESH_INTERVAL_MINUTES
        return raw.takeIf { it in WidgetDefaults.ALLOWED_INTERVALS_MINUTES }
            ?: WidgetDefaults.DEFAULT_REFRESH_INTERVAL_MINUTES
    }

    suspend fun setRefreshIntervalMinutes(minutes: Long) {
        val valid = minutes.takeIf { it in WidgetDefaults.ALLOWED_INTERVALS_MINUTES }
            ?: WidgetDefaults.DEFAULT_REFRESH_INTERVAL_MINUTES
        context.widgetDataStore.edit { prefs ->
            prefs[KEY_REFRESH_INTERVAL_MIN] = valid
        }
    }

    private fun decodeConfigs(raw: String?): Map<Int, WidgetInstanceConfig> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching { json.decodeFromString<Map<String, WidgetInstanceConfig>>(raw) }
            .getOrDefault(emptyMap())
            .entries
            .mapNotNull { (key, value) -> key.toIntOrNull()?.let { it to value } }
            .toMap()
    }

    private fun encodeConfigs(configs: Map<Int, WidgetInstanceConfig>): String {
        val keyed = configs.entries.associate { (k, v) -> k.toString() to v }
        return json.encodeToString(keyed)
    }

    private companion object {
        val KEY_SNAPSHOT_JSON = stringPreferencesKey("widget_refresh_snapshot_json")
        val KEY_CONFIGS_JSON = stringPreferencesKey("widget_instance_configs_json")
        val KEY_PORTFOLIO_PRIVACY = booleanPreferencesKey("widget_portfolio_privacy_hidden")
        val KEY_REFRESH_INTERVAL_MIN = longPreferencesKey("widget_refresh_interval_minutes")
    }
}
