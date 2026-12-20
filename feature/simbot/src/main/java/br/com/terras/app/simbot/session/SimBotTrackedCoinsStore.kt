package br.com.terras.app.simbot.session

import android.content.Context
import br.com.terras.app.market.model.MarketCoinTarget
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Persists the cryptocurrency list selected by the user for simulated bot monitoring so
 * background monitoring continues seamlessly across screens and restarts without altering
 * the Room schema.
 */
interface SimBotTrackedCoinsStore {
    val selectedCoins: StateFlow<List<MarketCoinTarget>>
    val primaryCoin: StateFlow<MarketCoinTarget?>
    fun setSelectedCoins(targets: List<MarketCoinTarget>)
    fun addSelectedCoin(target: MarketCoinTarget)
    fun setPrimaryCoin(target: MarketCoinTarget?)
    fun clear()
}

class InMemorySimBotTrackedCoinsStore(
    initial: List<MarketCoinTarget> = emptyList()
) : SimBotTrackedCoinsStore {
    constructor(initialPrimary: MarketCoinTarget?) : this(listOfNotNull(initialPrimary))

    private val _selectedCoins = MutableStateFlow(initial.normalizedDistinct())
    override val selectedCoins: StateFlow<List<MarketCoinTarget>> = _selectedCoins.asStateFlow()

    private val _primaryCoin = MutableStateFlow(_selectedCoins.value.firstOrNull())
    override val primaryCoin: StateFlow<MarketCoinTarget?> = _primaryCoin.asStateFlow()

    override fun setSelectedCoins(targets: List<MarketCoinTarget>) {
        val normalized = targets.normalizedDistinct()
        _selectedCoins.value = normalized
        _primaryCoin.value = normalized.firstOrNull()
    }

    override fun addSelectedCoin(target: MarketCoinTarget) {
        val normalized = target.normalized() ?: return
        val updated = (_selectedCoins.value.filterNot { it.coinId == normalized.coinId } + normalized)
        setSelectedCoins(updated)
    }

    override fun setPrimaryCoin(target: MarketCoinTarget?) {
        val normalized = target?.normalized()
        if (normalized == null) {
            clear()
        } else {
            val remaining = _selectedCoins.value.filterNot { it.coinId == normalized.coinId }
            setSelectedCoins(listOf(normalized) + remaining)
        }
    }

    override fun clear() {
        _selectedCoins.value = emptyList()
        _primaryCoin.value = null
    }
}

@Serializable
private data class StoredTrackedCoin(
    val coinId: String,
    val symbol: String = "",
    val name: String = "",
    val imageUrl: String = ""
)

@Singleton
class SharedPrefsSimBotTrackedCoinsStore @Inject constructor(
    @ApplicationContext context: Context
) : SimBotTrackedCoinsStore {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private val _selectedCoins = MutableStateFlow(readFromPrefs())
    override val selectedCoins: StateFlow<List<MarketCoinTarget>> = _selectedCoins.asStateFlow()

    private val _primaryCoin = MutableStateFlow(_selectedCoins.value.firstOrNull())
    override val primaryCoin: StateFlow<MarketCoinTarget?> = _primaryCoin.asStateFlow()

    override fun setSelectedCoins(targets: List<MarketCoinTarget>) {
        val normalized = targets.normalizedDistinct()
        _selectedCoins.value = normalized
        _primaryCoin.value = normalized.firstOrNull()
        persistToPrefs(normalized)
    }

    override fun addSelectedCoin(target: MarketCoinTarget) {
        val normalized = target.normalized() ?: return
        val updated = _selectedCoins.value.filterNot { it.coinId == normalized.coinId } + normalized
        setSelectedCoins(updated)
    }

    override fun setPrimaryCoin(target: MarketCoinTarget?) {
        val normalized = target?.normalized()
        if (normalized == null) {
            clear()
        } else {
            val remaining = _selectedCoins.value.filterNot { it.coinId == normalized.coinId }
            setSelectedCoins(listOf(normalized) + remaining)
        }
    }

    override fun clear() {
        setSelectedCoins(emptyList())
    }

    private fun persistToPrefs(coins: List<MarketCoinTarget>) {
        val editor = prefs.edit()
        if (coins.isEmpty()) {
            editor
                .remove(KEY_SELECTED_COINS_JSON)
                .remove(KEY_COIN_ID)
                .remove(KEY_SYMBOL)
                .remove(KEY_NAME)
                .remove(KEY_IMAGE_URL)
        } else {
            val payload = coins.map {
                StoredTrackedCoin(
                    coinId = it.coinId,
                    symbol = it.symbol,
                    name = it.name,
                    imageUrl = it.imageUrl
                )
            }
            val encoded = runCatching { json.encodeToString(payload) }.getOrNull()
            if (encoded != null) {
                editor.putString(KEY_SELECTED_COINS_JSON, encoded)
            }
            val primary = coins.first()
            editor
                .putString(KEY_COIN_ID, primary.coinId)
                .putString(KEY_SYMBOL, primary.symbol)
                .putString(KEY_NAME, primary.name)
                .putString(KEY_IMAGE_URL, primary.imageUrl)
        }
        editor.apply()
    }

    private fun readFromPrefs(): List<MarketCoinTarget> {
        val rawJson = prefs.getString(KEY_SELECTED_COINS_JSON, null)
        if (!rawJson.isNullOrBlank()) {
            val decoded = runCatching {
                json.decodeFromString<List<StoredTrackedCoin>>(rawJson)
            }.getOrNull()
            if (decoded != null) {
                return decoded.map {
                    MarketCoinTarget(
                        coinId = it.coinId,
                        symbol = it.symbol,
                        name = it.name,
                        imageUrl = it.imageUrl
                    )
                }.normalizedDistinct()
            }
        }

        val legacyId = prefs.getString(KEY_COIN_ID, null)?.trim()?.lowercase(Locale.US)
        if (legacyId.isNullOrEmpty()) return emptyList()
        return listOf(
            MarketCoinTarget(
                coinId = legacyId,
                symbol = prefs.getString(KEY_SYMBOL, "").orEmpty().trim().uppercase(Locale.US),
                name = prefs.getString(KEY_NAME, "").orEmpty().trim(),
                imageUrl = prefs.getString(KEY_IMAGE_URL, "").orEmpty().trim()
            )
        ).normalizedDistinct()
    }

    companion object {
        private const val PREFS_NAME = "simbot_tracked_coins_prefs"
        private const val KEY_SELECTED_COINS_JSON = "selected_coins_json"
        private const val KEY_COIN_ID = "primary_coin_id"
        private const val KEY_SYMBOL = "primary_coin_symbol"
        private const val KEY_NAME = "primary_coin_name"
        private const val KEY_IMAGE_URL = "primary_coin_image_url"
    }
}

private fun MarketCoinTarget.normalized(): MarketCoinTarget? {
    val cleanId = coinId.trim().lowercase(Locale.US)
    if (cleanId.isEmpty()) return null
    return MarketCoinTarget(
        coinId = cleanId,
        symbol = symbol.trim().uppercase(Locale.US),
        name = name.trim(),
        imageUrl = imageUrl.trim()
    )
}

private fun List<MarketCoinTarget>.normalizedDistinct(): List<MarketCoinTarget> {
    val byId = LinkedHashMap<String, MarketCoinTarget>(size)
    for (item in this) {
        val norm = item.normalized() ?: continue
        byId[norm.coinId] = norm
    }
    return byId.values.toList()
}
