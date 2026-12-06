package br.com.terras.app.common.onchain

import java.security.MessageDigest
import java.util.Locale

enum class WalletNetworkFamily {
    EVM,
    BITCOIN,
    SOLANA
}

enum class WalletSecurityBlockReason {
    SEED_PHRASE,
    PRIVATE_KEY
}

sealed interface WalletValidationResult {
    data object Empty : WalletValidationResult

    data class Valid(
        val normalizedAddress: String,
        val maskedAddress: String,
        val networkFamily: WalletNetworkFamily
    ) : WalletValidationResult

    data class SecurityBlocked(
        val reason: WalletSecurityBlockReason
    ) : WalletValidationResult

    data object InvalidFormat : WalletValidationResult
}

/**
 * Deterministic Watch-Only address validator.
 *
 * Never accepts or persists seed phrases or private keys; immediately blocks them
 * with a structured [WalletValidationResult.SecurityBlocked] result.
 */
object WalletAddressValidator {

    private val EVM_REGEX = Regex("^0x[a-fA-F0-9]{40}$")
    private val BITCOIN_REGEX = Regex("^(bc1|[13])[a-zA-HJ-NP-Z0-9]{25,62}$")
    private val SOLANA_REGEX = Regex("^[1-9A-HJ-NP-Za-km-z]{32,44}$")

    // Security threat patterns (never allowed in watch-only mode)
    private val HEX_PRIVATE_KEY_REGEX = Regex("^(0x)?[a-fA-F0-9]{64}$")
    private val BITCOIN_WIF_REGEX = Regex("^[5KL][1-9A-HJ-NP-Za-km-z]{50,51}$")
    private val SOLANA_PRIVATE_KEY_BASE58_REGEX = Regex("^[1-9A-HJ-NP-Za-km-z]{87,88}$")
    private val BYTE_ARRAY_SECRET_REGEX = Regex("^\\[\\s*\\d{1,3}(\\s*,\\s*\\d{1,3}){15,}\\s*\\]$")
    private val WORD_TOKEN_REGEX = Regex("^[a-zA-Z]{2,}$")

    private val INVISIBLE_CHARS_REGEX = Regex("[\\u200B-\\u200D\\uFEFF\\u2060\\u00AD]")

    fun validate(rawInput: String): WalletValidationResult {
        val trimmed = rawInput
            .replace(INVISIBLE_CHARS_REGEX, "")
            .replace('\u00A0', ' ')
            .trim()
        if (trimmed.isEmpty()) return WalletValidationResult.Empty

        // 1. Check for seed phrases (multiple space/newline separated words)
        if (looksLikeSeedPhrase(trimmed)) {
            return WalletValidationResult.SecurityBlocked(WalletSecurityBlockReason.SEED_PHRASE)
        }

        // 2. Check for byte-array secret keys (e.g. Solana JSON keypair)
        if (BYTE_ARRAY_SECRET_REGEX.matches(trimmed)) {
            return WalletValidationResult.SecurityBlocked(WalletSecurityBlockReason.PRIVATE_KEY)
        }

        // 3. Extract address from QR URI schemes (EIP-681, BIP-21, Solana Pay)
        val candidate = sanitizeQrUri(trimmed)

        // 4. Block private keys (64 hex chars with or without 0x, BTC WIF, Solana 88-char secret)
        if (HEX_PRIVATE_KEY_REGEX.matches(candidate) ||
            BITCOIN_WIF_REGEX.matches(candidate) ||
            SOLANA_PRIVATE_KEY_BASE58_REGEX.matches(candidate)
        ) {
            return WalletValidationResult.SecurityBlocked(WalletSecurityBlockReason.PRIVATE_KEY)
        }

        // 5. Match public address formats
        if (EVM_REGEX.matches(candidate)) {
            val normalized = candidate.lowercase(Locale.US)
            return WalletValidationResult.Valid(
                normalizedAddress = normalized,
                maskedAddress = maskAddress(candidate),
                networkFamily = WalletNetworkFamily.EVM
            )
        }

        val btcCandidate = if (candidate.startsWith("BC1")) candidate.lowercase(Locale.US) else candidate
        if (BITCOIN_REGEX.matches(btcCandidate)) {
            return WalletValidationResult.Valid(
                normalizedAddress = btcCandidate,
                maskedAddress = maskAddress(btcCandidate),
                networkFamily = WalletNetworkFamily.BITCOIN
            )
        }

        if (SOLANA_REGEX.matches(candidate)) {
            return WalletValidationResult.Valid(
                normalizedAddress = candidate,
                maskedAddress = maskAddress(candidate),
                networkFamily = WalletNetworkFamily.SOLANA
            )
        }

        return WalletValidationResult.InvalidFormat
    }

    fun maskAddress(address: String): String {
        val clean = address.trim()
        if (clean.length <= 12) return clean
        return "${clean.take(6)}...${clean.takeLast(4)}"
    }

    fun sha256Hex(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256")
            .digest(input.toByteArray(Charsets.UTF_8))
        return bytes.joinToString(separator = "") { b ->
            String.format(Locale.US, "%02x", b)
        }
    }

    private fun looksLikeSeedPhrase(input: String): Boolean {
        val tokens = input.split(Regex("[\\s,;]+")).filter { it.isNotBlank() }
        if (tokens.size < 2) return false
        val alphabeticTokens = tokens.count { WORD_TOKEN_REGEX.matches(it) }
        // Block 12/15/18/24-word mnemonics and any 3+ word paste (or 2+ purely alphabetic words)
        return alphabeticTokens >= 3 || (tokens.size >= 2 && alphabeticTokens == tokens.size)
    }

    private fun sanitizeQrUri(input: String): String {
        var value = input.trim()
        val lower = value.lowercase(Locale.US)
        val prefixes = listOf("ethereum:", "bitcoin:", "solana:", "pay:")
        for (prefix in prefixes) {
            if (lower.startsWith(prefix)) {
                value = value.substring(prefix.length)
                break
            }
        }
        // Strip EIP-681 chain suffix (@1), path segments (/transfer), and query parameters (?amount=...)
        value = value.substringBefore('?').substringBefore('@').substringBefore('/')
        return value.trim()
    }
}
