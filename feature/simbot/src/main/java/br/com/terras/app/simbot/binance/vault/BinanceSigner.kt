package br.com.terras.app.simbot.binance.vault

import java.nio.charset.StandardCharsets
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.spec.PKCS8EncodedKeySpec
import java.util.Base64
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

interface BinanceRequestSigner {
    val signatureType: BinanceSignatureType
    fun sign(payload: String, secretBytes: ByteArray): String
}

object HmacSha256BinanceSigner : BinanceRequestSigner {
    override val signatureType: BinanceSignatureType = BinanceSignatureType.HMAC_SHA256

    override fun sign(payload: String, secretBytes: ByteArray): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(secretBytes, "HmacSHA256"))
        val digest = mac.doFinal(payload.toByteArray(StandardCharsets.UTF_8))
        return buildString(digest.size * 2) {
            for (b in digest) {
                val v = b.toInt() and 0xFF
                append(HEX_CHARS[v ushr 4])
                append(HEX_CHARS[v and 0x0F])
            }
        }
    }

    private val HEX_CHARS = "0123456789abcdef".toCharArray()
}

data class GeneratedEd25519KeyPair(
    val publicKeyPem: String,
    val privateKeyPkcs8Base64: String
) {
    override fun toString(): String =
        "GeneratedEd25519KeyPair(publicKeyLen=${publicKeyPem.length}, privateKey=REDACTED)"
}

/**
 * Ed25519 asymmetric signer using JVM/Android native JCA support (Android API 33+ / Java 15+).
 * Expects a Base64-encoded PKCS#8 private key (PEM headers/whitespace are stripped cleanly).
 */
object Ed25519BinanceSigner : BinanceRequestSigner {
    override val signatureType: BinanceSignatureType = BinanceSignatureType.ED25519

    fun isSupportedOnCurrentRuntime(): Boolean = runCatching {
        KeyPairGenerator.getInstance("Ed25519")
        KeyFactory.getInstance("Ed25519")
        Signature.getInstance("Ed25519")
        true
    }.getOrDefault(false)

    fun generateKeyPair(): GeneratedEd25519KeyPair {
        val pair = KeyPairGenerator.getInstance("Ed25519").generateKeyPair()
        val pubBase64 = Base64.getEncoder().encodeToString(pair.public.encoded)
        val wrappedPub = pubBase64.chunked(64).joinToString("\n")
        val publicPem = buildString {
            appendLine("-----BEGIN PUBLIC KEY-----")
            appendLine(wrappedPub)
            append("-----END PUBLIC KEY-----")
        }
        val privBytes = pair.private.encoded
        val privBase64 = try {
            Base64.getEncoder().encodeToString(privBytes)
        } finally {
            privBytes.fill(0)
        }
        return GeneratedEd25519KeyPair(
            publicKeyPem = publicPem,
            privateKeyPkcs8Base64 = privBase64
        )
    }

    override fun sign(payload: String, secretBytes: ByteArray): String {
        val cleaned = String(secretBytes, StandardCharsets.UTF_8)
            .replace("-----BEGIN PRIVATE KEY-----", "")
            .replace("-----END PRIVATE KEY-----", "")
            .replace("\\s+".toRegex(), "")
        val decodedKey = Base64.getDecoder().decode(cleaned)
        val privateKey = try {
            KeyFactory.getInstance("Ed25519").generatePrivate(PKCS8EncodedKeySpec(decodedKey))
        } finally {
            decodedKey.fill(0)
        }
        val sig = Signature.getInstance("Ed25519").apply {
            initSign(privateKey)
            update(payload.toByteArray(StandardCharsets.UTF_8))
        }
        return Base64.getEncoder().encodeToString(sig.sign())
    }
}

fun BinanceSignatureType.signer(): BinanceRequestSigner = when (this) {
    BinanceSignatureType.HMAC_SHA256 -> HmacSha256BinanceSigner
    BinanceSignatureType.ED25519 -> Ed25519BinanceSigner
}
