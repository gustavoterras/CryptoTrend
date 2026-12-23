package br.com.terras.app.simbot.binance.vault

import br.com.terras.app.market.model.MarketCoinTarget
import br.com.terras.app.simbot.domain.SimBotRiskProfile

enum class BinanceSignatureType(val storageKey: String, val displayLabel: String) {
    HMAC_SHA256("hmac_sha256", "HMAC-SHA256"),
    ED25519("ed25519", "Ed25519");

    companion object {
        fun fromStorage(raw: String?): BinanceSignatureType =
            entries.firstOrNull { it.storageKey.equals(raw, ignoreCase = true) } ?: HMAC_SHA256
    }
}

enum class BinanceExecutionMode(val storageKey: String) {
    SIMULATED("SIMULATED"),
    LIVE("LIVE");

    companion object {
        fun fromStorage(raw: String?): BinanceExecutionMode =
            entries.firstOrNull { it.storageKey.equals(raw, ignoreCase = true) } ?: SIMULATED
    }
}

/**
 * In-memory decrypted credentials. NEVER log, serialize to plaintext, or retain in UI state.
 */
class BinanceCredentials(
    val apiKey: String,
    private val secretBytes: ByteArray,
    val signatureType: BinanceSignatureType
) {
    fun copySecretBytes(): ByteArray = secretBytes.copyOf()

    fun wipe() {
        secretBytes.fill(0)
    }

    override fun toString(): String = "BinanceCredentials(signatureType=$signatureType, key=****${apiKey.takeLast(4)})"
}

data class BinanceKeyVerificationResult(
    val clockSynced: Boolean = false,
    val serverTimeOffsetMs: Long = 0L,
    val spotTradingEnabled: Boolean = false,
    val withdrawalsDisabled: Boolean = false,
    val internalTransferDisabled: Boolean = false,
    val marginDisabled: Boolean = false,
    val freeUsdtBalance: Double = 0.0,
    val rejectionReason: String? = null
) {
    val isApprovedForLiveSpot: Boolean
        get() = clockSynced &&
            spotTradingEnabled &&
            withdrawalsDisabled &&
            internalTransferDisabled &&
            marginDisabled &&
            rejectionReason == null
}

data class BinanceVaultState(
    val isConfigured: Boolean = false,
    val keyFingerprint: String = "",
    val signatureType: BinanceSignatureType = BinanceSignatureType.HMAC_SHA256,
    val permissionsVerifiedAtMillis: Long? = null,
    val withdrawalsDisabledConfirmed: Boolean = false,
    val maxAllocatedCapitalUsd: Double = 0.0,
    val quoteAsset: String = "USDT",
    val profile: SimBotRiskProfile = SimBotRiskProfile.MODERATE,
    val isLiveBotActive: Boolean = false,
    val riskAckAcceptedAtMillis: Long? = null,
    val lastReconciledAtMillis: Long? = null,
    val lastPauseReason: String? = null,
    val trackedCoins: List<MarketCoinTarget> = emptyList()
)

sealed interface BinanceHealthStatus {
    data object Disconnected : BinanceHealthStatus
    data class Online(val syncedAtMillis: Long, val usedWeight1m: Int = 0) : BinanceHealthStatus
    data class Reconnecting(val attempt: Int) : BinanceHealthStatus
    data class RateLimited(val retryAfterSeconds: Int) : BinanceHealthStatus
    data class Desynced(val message: String) : BinanceHealthStatus
    data class KeyInvalid(val message: String) : BinanceHealthStatus
    data class EmergencyCloseTriggered(val symbol: String, val reason: String) : BinanceHealthStatus
}
