package br.com.terras.app.simbot.binance.vault

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import br.com.terras.app.market.model.MarketCoinTarget
import br.com.terras.app.simbot.domain.SimBotRiskProfile
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.nio.charset.StandardCharsets
import javax.inject.Inject
import javax.inject.Singleton

private val Context.binanceVaultDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "cryptotrend_binance_vault"
)

interface BinanceVaultStore {
    val state: StateFlow<BinanceVaultState>
    suspend fun saveCredentials(
        credentials: BinanceCredentials,
        verifiedAtMillis: Long,
        maxAllocatedCapitalUsd: Double,
        profile: SimBotRiskProfile,
        riskAckAcceptedAtMillis: Long,
        trackedCoins: List<MarketCoinTarget> = emptyList(),
        quoteAsset: BinanceQuoteAsset = BinanceQuoteAsset.USDT
    )
    suspend fun loadCredentials(): BinanceCredentials?
    suspend fun updateLiveConfig(
        maxAllocatedCapitalUsd: Double? = null,
        quoteAsset: BinanceQuoteAsset? = null,
        profile: SimBotRiskProfile? = null,
        isLiveBotActive: Boolean? = null,
        lastReconciledAtMillis: Long? = null,
        lastPauseReason: String? = null,
        trackedCoins: List<MarketCoinTarget>? = null
    )
    suspend fun revokeAndClear()
}

@Serializable
private data class SerializedVaultSecret(
    val apiKey: String,
    val secretBase64: String,
    val signatureType: String
)

@Serializable
private data class StoredTrackedCoin(
    val coinId: String,
    val symbol: String,
    val name: String = "",
    val imageUrl: String = ""
)

@Singleton
class DataStoreBinanceVaultStore @Inject constructor(
    @ApplicationContext private val context: Context,
    private val cipher: SecretCipher
) : BinanceVaultStore {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json { ignoreUnknownKeys = true }
    private val _state = MutableStateFlow(BinanceVaultState())
    override val state: StateFlow<BinanceVaultState> = _state.asStateFlow()

    init {
        scope.launch {
            context.binanceVaultDataStore.data.collect { prefs ->
                _state.value = mapPrefsToState(prefs)
            }
        }
    }

    override suspend fun saveCredentials(
        credentials: BinanceCredentials,
        verifiedAtMillis: Long,
        maxAllocatedCapitalUsd: Double,
        profile: SimBotRiskProfile,
        riskAckAcceptedAtMillis: Long,
        trackedCoins: List<MarketCoinTarget>,
        quoteAsset: BinanceQuoteAsset
    ) {
        val secretBytes = credentials.copySecretBytes()
        val plaintextBytes = try {
            val payload = SerializedVaultSecret(
                apiKey = credentials.apiKey.trim(),
                secretBase64 = java.util.Base64.getEncoder().encodeToString(secretBytes),
                signatureType = credentials.signatureType.storageKey
            )
            json.encodeToString(payload).toByteArray(StandardCharsets.UTF_8)
        } finally {
            secretBytes.fill(0)
        }
        val encrypted = try {
            cipher.encrypt(plaintextBytes)
        } finally {
            plaintextBytes.fill(0)
        }
        val fingerprint = credentials.apiKey.trim().takeLast(4)
        val encodedCoins = encodeTrackedCoins(trackedCoins)
        context.binanceVaultDataStore.edit { prefs ->
            prefs[KEY_CIPHERTEXT] = encrypted.ciphertextBase64
            prefs[KEY_IV] = encrypted.ivBase64
            prefs[KEY_CONFIGURED] = true
            prefs[KEY_FINGERPRINT] = fingerprint
            prefs[KEY_SIGNATURE_TYPE] = credentials.signatureType.storageKey
            prefs[KEY_PERMISSIONS_VERIFIED_AT] = verifiedAtMillis
            prefs[KEY_WITHDRAWALS_DISABLED] = true
            prefs[KEY_MAX_CAPITAL_USD] = maxAllocatedCapitalUsd.coerceAtLeast(0.0)
            prefs[KEY_QUOTE_ASSET] = quoteAsset.symbol
            prefs[KEY_PROFILE] = profile.name
            prefs[KEY_RISK_ACK_AT] = riskAckAcceptedAtMillis
            prefs[KEY_LIVE_ACTIVE] = true
            prefs[KEY_TRACKED_COINS_JSON] = encodedCoins
            prefs.remove(KEY_PAUSE_REASON)
        }
        _state.value = mapPrefsToState(context.binanceVaultDataStore.data.first())
    }

    override suspend fun loadCredentials(): BinanceCredentials? {
        val prefs = context.binanceVaultDataStore.data.first()
        val ciphertext = prefs[KEY_CIPHERTEXT] ?: return null
        val iv = prefs[KEY_IV] ?: return null
        val decrypted = runCatching {
            cipher.decrypt(EncryptedPayload(ciphertextBase64 = ciphertext, ivBase64 = iv))
        }.getOrNull() ?: return null
        return try {
            val payload = json.decodeFromString<SerializedVaultSecret>(String(decrypted, StandardCharsets.UTF_8))
            if (!payload.signatureType.equals(BinanceSignatureType.ED25519.storageKey, ignoreCase = true)) {
                return null
            }
            val secretBytes = java.util.Base64.getDecoder().decode(payload.secretBase64)
            BinanceCredentials(
                apiKey = payload.apiKey,
                secretBytes = secretBytes,
                signatureType = BinanceSignatureType.ED25519
            )
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Throwable) {
            null
        } finally {
            decrypted.fill(0)
        }
    }

    override suspend fun updateLiveConfig(
        maxAllocatedCapitalUsd: Double?,
        quoteAsset: BinanceQuoteAsset?,
        profile: SimBotRiskProfile?,
        isLiveBotActive: Boolean?,
        lastReconciledAtMillis: Long?,
        lastPauseReason: String?,
        trackedCoins: List<MarketCoinTarget>?
    ) {
        context.binanceVaultDataStore.edit { prefs ->
            maxAllocatedCapitalUsd?.let { prefs[KEY_MAX_CAPITAL_USD] = it.coerceAtLeast(0.0) }
            quoteAsset?.let { prefs[KEY_QUOTE_ASSET] = it.symbol }
            profile?.let { prefs[KEY_PROFILE] = it.name }
            isLiveBotActive?.let { prefs[KEY_LIVE_ACTIVE] = it }
            lastReconciledAtMillis?.let { prefs[KEY_LAST_RECONCILED_AT] = it }
            trackedCoins?.let { prefs[KEY_TRACKED_COINS_JSON] = encodeTrackedCoins(it) }
            if (lastPauseReason != null) {
                prefs[KEY_PAUSE_REASON] = lastPauseReason
            } else if (isLiveBotActive == true) {
                prefs.remove(KEY_PAUSE_REASON)
            }
        }
    }

    override suspend fun revokeAndClear() {
        context.binanceVaultDataStore.edit { prefs -> prefs.clear() }
        cipher.deleteKey()
        _state.value = BinanceVaultState()
    }

    private fun mapPrefsToState(prefs: Preferences): BinanceVaultState {
        val isEd25519 = prefs[KEY_SIGNATURE_TYPE]
            .equals(BinanceSignatureType.ED25519.storageKey, ignoreCase = true)
        val configured = prefs[KEY_CONFIGURED] == true &&
            !prefs[KEY_CIPHERTEXT].isNullOrBlank() &&
            isEd25519
        val profileName = prefs[KEY_PROFILE]
        val profile = SimBotRiskProfile.entries.firstOrNull { it.name == profileName }
            ?: SimBotRiskProfile.MODERATE
        val coins = decodeTrackedCoins(prefs[KEY_TRACKED_COINS_JSON])
        return BinanceVaultState(
            isConfigured = configured,
            keyFingerprint = if (configured) prefs[KEY_FINGERPRINT].orEmpty() else "",
            signatureType = BinanceSignatureType.ED25519,
            permissionsVerifiedAtMillis = prefs[KEY_PERMISSIONS_VERIFIED_AT],
            withdrawalsDisabledConfirmed = configured && prefs[KEY_WITHDRAWALS_DISABLED] == true,
            maxAllocatedCapitalUsd = prefs[KEY_MAX_CAPITAL_USD] ?: 0.0,
            quoteAsset = BinanceQuoteAsset.fromStorage(prefs[KEY_QUOTE_ASSET]).symbol,
            profile = profile,
            isLiveBotActive = configured && prefs[KEY_LIVE_ACTIVE] == true,
            riskAckAcceptedAtMillis = prefs[KEY_RISK_ACK_AT],
            lastReconciledAtMillis = prefs[KEY_LAST_RECONCILED_AT],
            lastPauseReason = prefs[KEY_PAUSE_REASON],
            trackedCoins = coins
        )
    }

    private fun encodeTrackedCoins(coins: List<MarketCoinTarget>): String {
        val cleaned = coins
            .filter { it.coinId.isNotBlank() }
            .distinctBy { it.coinId.lowercase() }
            .map {
                StoredTrackedCoin(
                    coinId = it.coinId.trim().lowercase(),
                    symbol = it.symbol.trim().uppercase(),
                    name = it.name.trim(),
                    imageUrl = it.imageUrl.trim()
                )
            }
        return json.encodeToString(cleaned)
    }

    private fun decodeTrackedCoins(raw: String?): List<MarketCoinTarget> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            json.decodeFromString<List<StoredTrackedCoin>>(raw).map {
                MarketCoinTarget(
                    coinId = it.coinId,
                    symbol = it.symbol,
                    name = it.name,
                    imageUrl = it.imageUrl
                )
            }
        }.getOrDefault(emptyList())
    }

    private companion object {
        val KEY_CIPHERTEXT = stringPreferencesKey("vault_ciphertext")
        val KEY_IV = stringPreferencesKey("vault_iv")
        val KEY_CONFIGURED = booleanPreferencesKey("vault_configured")
        val KEY_FINGERPRINT = stringPreferencesKey("vault_fingerprint")
        val KEY_SIGNATURE_TYPE = stringPreferencesKey("vault_sig_type")
        val KEY_PERMISSIONS_VERIFIED_AT = longPreferencesKey("vault_perm_verified_at")
        val KEY_WITHDRAWALS_DISABLED = booleanPreferencesKey("vault_withdrawals_disabled")
        val KEY_MAX_CAPITAL_USD = doublePreferencesKey("vault_max_capital_usd")
        val KEY_QUOTE_ASSET = stringPreferencesKey("vault_quote_asset")
        val KEY_PROFILE = stringPreferencesKey("vault_profile")
        val KEY_RISK_ACK_AT = longPreferencesKey("vault_risk_ack_at")
        val KEY_LIVE_ACTIVE = booleanPreferencesKey("vault_live_active")
        val KEY_LAST_RECONCILED_AT = longPreferencesKey("vault_last_reconciled_at")
        val KEY_PAUSE_REASON = stringPreferencesKey("vault_pause_reason")
        val KEY_TRACKED_COINS_JSON = stringPreferencesKey("vault_tracked_coins_json")
    }
}
