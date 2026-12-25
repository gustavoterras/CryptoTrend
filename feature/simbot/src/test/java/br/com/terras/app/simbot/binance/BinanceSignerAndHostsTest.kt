package br.com.terras.app.simbot.binance

import br.com.terras.app.simbot.binance.execution.BinanceSpotMath
import br.com.terras.app.simbot.binance.network.BinanceHosts
import br.com.terras.app.simbot.binance.vault.BinanceCredentials
import br.com.terras.app.simbot.binance.vault.BinanceQrParser
import br.com.terras.app.simbot.binance.vault.BinanceSignatureType
import br.com.terras.app.simbot.binance.vault.Ed25519BinanceSigner
import br.com.terras.app.simbot.binance.vault.signer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.nio.charset.StandardCharsets
import java.security.KeyFactory
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

class BinanceSignerAndHostsTest {

    @Test
    fun `signature type always resolves exclusively to Ed25519`() {
        assertEquals(listOf(BinanceSignatureType.ED25519), BinanceSignatureType.entries)
        assertEquals(BinanceSignatureType.ED25519, BinanceSignatureType.fromStorage("ed25519"))
        assertEquals(BinanceSignatureType.ED25519, BinanceSignatureType.fromStorage("hmac_sha256"))
        assertEquals(BinanceSignatureType.ED25519, BinanceSignatureType.fromStorage(null))
        assertEquals(Ed25519BinanceSigner, BinanceSignatureType.ED25519.signer())
    }

    @Test
    fun `hosts allowlist permits only official production binance endpoints`() {
        assertTrue(BinanceHosts.isAllowedUrl("https://api.binance.com/api/v3/time"))
        assertTrue(BinanceHosts.isAllowedUrl("https://api-gcp.binance.com/api/v3/exchangeInfo"))
        assertTrue(BinanceHosts.isAllowedUrl("wss://ws-api.binance.com:443/ws-api/v3"))

        // Reject testnet, plaintext HTTP, userInfo smuggling, unexpected ports, and phishing hosts
        assertFalse(BinanceHosts.isAllowedUrl("https://testnet.binance.vision/api/v3/time"))
        assertFalse(BinanceHosts.isAllowedUrl("http://api.binance.com/api/v3/time"))
        assertFalse(BinanceHosts.isAllowedUrl("https://evil.binance.com.attacker.io/api/v3/order"))
        assertFalse(BinanceHosts.isAllowedUrl("ws://ws-api.binance.com:443/ws-api/v3"))
        assertFalse(BinanceHosts.isAllowedUrl("https://api.binance.com@attacker.io/api/v3/order"))
        assertFalse(BinanceHosts.isAllowedUrl("https://api.binance.com:8443/api/v3/order"))
    }

    @Test
    fun `clientOrderId strictly obeys binance 36 character limit`() {
        val id = BinanceSpotMath.buildClientOrderId(
            coinSymbol = "SUPERLONGTOKEN",
            action = "EMERGENCY_CLOSE",
            timestampMillis = 1798041712290L,
            sequence = 987654L
        )
        assertTrue(id.startsWith("CTL_"))
        assertTrue(id.length <= BinanceSpotMath.MAX_CLIENT_ORDER_ID_LENGTH)
        assertTrue(id.matches(Regex("^[A-Z0-9_]{1,36}$")))
    }

    @Test
    fun `credentials wipe zeroes secret bytes and masks toString`() {
        val secret = "super-secret-value".toByteArray(StandardCharsets.UTF_8)
        val creds = BinanceCredentials("my_api_key_9876", secret, BinanceSignatureType.ED25519)
        assertFalse(creds.toString().contains("my_api_key_9876"))
        assertTrue(creds.toString().contains("****9876"))

        creds.wipe()
        assertTrue(creds.copySecretBytes().all { it == 0.toByte() })
    }

    @Test
    fun `ed25519 key pair generator produces valid pem and verifiable signatures`() {
        assumeTrue(Ed25519BinanceSigner.isSupportedOnCurrentRuntime())

        val pair = Ed25519BinanceSigner.generateKeyPair()
        assertTrue(pair.publicKeyPem.startsWith("-----BEGIN PUBLIC KEY-----"))
        assertTrue(pair.publicKeyPem.endsWith("-----END PUBLIC KEY-----"))
        assertFalse(pair.toString().contains(pair.privateKeyPkcs8Base64))
        assertTrue(pair.toString().contains("REDACTED"))

        val payload = "timestamp=1700000000000&recvWindow=5000"
        val sigBase64 = Ed25519BinanceSigner.sign(
            payload = payload,
            secretBytes = pair.privateKeyPkcs8Base64.toByteArray(StandardCharsets.UTF_8)
        )

        val pubCleaned = pair.publicKeyPem
            .replace("-----BEGIN PUBLIC KEY-----", "")
            .replace("-----END PUBLIC KEY-----", "")
            .replace("\\s+".toRegex(), "")
        val pubKey = KeyFactory.getInstance("Ed25519")
            .generatePublic(X509EncodedKeySpec(Base64.getDecoder().decode(pubCleaned)))
        val verifier = Signature.getInstance("Ed25519").apply {
            initVerify(pubKey)
            update(payload.toByteArray(StandardCharsets.UTF_8))
        }
        assertTrue(verifier.verify(Base64.getDecoder().decode(sigBase64)))
    }

    @Test
    fun `qr parser handles plain api key, json payload, blank input, and masks secrets`() {
        val plain = BinanceQrParser.parse("  abc123 \n def456  ")
        assertEquals("abc123def456", plain?.apiKey)
        assertEquals(null, plain?.secretKey)

        val json = BinanceQrParser.parse("""{"apiKey":"key_999","secretKey":"sec_888"}""")
        assertEquals("key_999", json?.apiKey)
        assertEquals("sec_888", json?.secretKey)
        assertFalse(json.toString().contains("key_999"))
        assertFalse(json.toString().contains("sec_888"))

        val snakeJson = BinanceQrParser.parse("""{"api_key":"k1","api_secret":"s1"}""")
        assertEquals("k1", snakeJson?.apiKey)
        assertEquals("s1", snakeJson?.secretKey)

        assertEquals(null, BinanceQrParser.parse("   "))
    }
}
