package br.com.terras.app.simbot.binance

import br.com.terras.app.simbot.binance.execution.BinanceSpotMath
import br.com.terras.app.simbot.binance.network.BinanceHosts
import br.com.terras.app.simbot.binance.vault.BinanceCredentials
import br.com.terras.app.simbot.binance.vault.BinanceSignatureType
import br.com.terras.app.simbot.binance.vault.HmacSha256BinanceSigner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets

class BinanceSignerAndHostsTest {

    @Test
    fun `hmac sha256 matches official binance sample vector`() {
        val secret = "NhqPtmdSJYdKjVHjA7PZj4Mge3R5YNiP1e3UZjInClVN65XAbvqqM6A7H5fATj0j"
        val query = "symbol=LTCBTC&side=BUY&type=LIMIT&timeInForce=GTC&quantity=1&price=0.1&recvWindow=5000&timestamp=1499827319559"
        val expected = "c8db56825ae71d6d79447849e617115f4a920fa2acdcab2b053c4b2838bd6b71"

        val actual = HmacSha256BinanceSigner.sign(query, secret.toByteArray(StandardCharsets.UTF_8))
        assertEquals(expected, actual)
    }

    @Test
    fun `hosts allowlist permits only official production binance endpoints`() {
        assertTrue(BinanceHosts.isAllowedUrl("https://api.binance.com/api/v3/time"))
        assertTrue(BinanceHosts.isAllowedUrl("https://api-gcp.binance.com/api/v3/exchangeInfo"))
        assertTrue(BinanceHosts.isAllowedUrl("wss://ws-api.binance.com:443/ws-api/v3"))

        // Reject testnet, plaintext HTTP, and phishing/unknown hosts
        assertFalse(BinanceHosts.isAllowedUrl("https://testnet.binance.vision/api/v3/time"))
        assertFalse(BinanceHosts.isAllowedUrl("http://api.binance.com/api/v3/time"))
        assertFalse(BinanceHosts.isAllowedUrl("https://evil.binance.com.attacker.io/api/v3/order"))
        assertFalse(BinanceHosts.isAllowedUrl("ws://ws-api.binance.com:443/ws-api/v3"))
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
        val creds = BinanceCredentials("my_api_key_9876", secret, BinanceSignatureType.HMAC_SHA256)
        assertFalse(creds.toString().contains("my_api_key_9876"))
        assertTrue(creds.toString().contains("****9876"))

        creds.wipe()
        assertTrue(creds.copySecretBytes().all { it == 0.toByte() })
    }
}
