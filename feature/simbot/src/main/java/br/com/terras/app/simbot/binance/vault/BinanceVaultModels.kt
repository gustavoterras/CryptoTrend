package br.com.terras.app.simbot.binance.vault

import br.com.terras.app.common.settings.AppTradingQuote
import br.com.terras.app.market.model.MarketCoinTarget
import br.com.terras.app.simbot.domain.SimBotRiskProfile

enum class BinanceSignatureType(val storageKey: String, val displayLabel: String) {
    ED25519("ed25519", "Ed25519");

    companion object {
        fun fromStorage(raw: String?): BinanceSignatureType = ED25519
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
    val signatureType: BinanceSignatureType = BinanceSignatureType.ED25519
) {
    fun copySecretBytes(): ByteArray = secretBytes.copyOf()

    fun wipe() {
        secretBytes.fill(0)
    }

    override fun toString(): String = "BinanceCredentials(signatureType=$signatureType, key=****${apiKey.takeLast(4)})"
}

enum class BinanceQuoteAsset(val symbol: String) {
    USDT("USDT"),
    USDC("USDC");

    fun toAppTradingQuote(): AppTradingQuote = when (this) {
        USDT -> AppTradingQuote.USDT
        USDC -> AppTradingQuote.USDC
    }

    companion object {
        val supportedSymbols: Set<String> = entries.map { it.symbol }.toSet()

        fun fromStorage(raw: String?): BinanceQuoteAsset =
            entries.firstOrNull { it.symbol.equals(raw?.trim(), ignoreCase = true) } ?: USDT
    }
}

fun AppTradingQuote.toBinanceQuoteAsset(): BinanceQuoteAsset = when (this) {
    AppTradingQuote.USDT -> BinanceQuoteAsset.USDT
    AppTradingQuote.USDC -> BinanceQuoteAsset.USDC
}

data class BinanceKeyVerificationResult(
    val clockSynced: Boolean = false,
    val serverTimeOffsetMs: Long = 0L,
    val spotTradingEnabled: Boolean = false,
    val withdrawalsDisabled: Boolean = false,
    val internalTransferDisabled: Boolean = false,
    val marginDisabled: Boolean = false,
    val freeUsdtBalance: Double = 0.0,
    val freeUsdcBalance: Double = 0.0,
    val rejectionReason: String? = null
) {
    val isApprovedForLiveSpot: Boolean
        get() = clockSynced &&
            spotTradingEnabled &&
            withdrawalsDisabled &&
            internalTransferDisabled &&
            marginDisabled &&
            rejectionReason == null

    fun freeBalanceFor(quoteAsset: BinanceQuoteAsset): Double = when (quoteAsset) {
        BinanceQuoteAsset.USDT -> freeUsdtBalance
        BinanceQuoteAsset.USDC -> freeUsdcBalance
    }

    fun suggestedQuoteAsset(): BinanceQuoteAsset =
        if (freeUsdtBalance <= 0.0 && freeUsdcBalance > 0.0) {
            BinanceQuoteAsset.USDC
        } else {
            BinanceQuoteAsset.USDT
        }
}

data class BinanceVaultState(
    val isConfigured: Boolean = false,
    val keyFingerprint: String = "",
    val signatureType: BinanceSignatureType = BinanceSignatureType.ED25519,
    val permissionsVerifiedAtMillis: Long? = null,
    val withdrawalsDisabledConfirmed: Boolean = false,
    val maxAllocatedCapitalUsd: Double = 0.0,
    val quoteAsset: String = BinanceQuoteAsset.USDT.symbol,
    val profile: SimBotRiskProfile = SimBotRiskProfile.MODERATE,
    val isLiveBotActive: Boolean = false,
    val riskAckAcceptedAtMillis: Long? = null,
    val lastReconciledAtMillis: Long? = null,
    val lastPauseReason: String? = null,
    val trackedCoins: List<MarketCoinTarget> = emptyList()
) {
    val resolvedQuoteAsset: BinanceQuoteAsset
        get() = BinanceQuoteAsset.fromStorage(quoteAsset)
}

sealed interface BinanceHealthStatus {
    data object Disconnected : BinanceHealthStatus
    data class Online(val syncedAtMillis: Long, val usedWeight1m: Int = 0) : BinanceHealthStatus
    data class Reconnecting(val attempt: Int) : BinanceHealthStatus
    data class RateLimited(val retryAfterSeconds: Int) : BinanceHealthStatus
    data class Desynced(val message: String) : BinanceHealthStatus
    data class KeyInvalid(val message: String) : BinanceHealthStatus
    data class EmergencyCloseTriggered(val symbol: String, val reason: String) : BinanceHealthStatus
}
