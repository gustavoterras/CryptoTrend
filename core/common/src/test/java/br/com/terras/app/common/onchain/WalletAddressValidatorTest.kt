package br.com.terras.app.common.onchain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WalletAddressValidatorTest {

    @Test
    fun `validates standard EVM address and detects EVM family`() {
        val evm = "0xd8dA6BF26964aF9D7eEd9e03E53415D37aA96045"
        val result = WalletAddressValidator.validate(evm)

        assertTrue(result is WalletValidationResult.Valid)
        val valid = result as WalletValidationResult.Valid
        assertEquals(WalletNetworkFamily.EVM, valid.networkFamily)
        assertEquals(evm.lowercase(), valid.normalizedAddress)
        assertEquals("0xd8dA...6045", valid.maskedAddress)
    }

    @Test
    fun `validates Bitcoin bech32 and legacy addresses`() {
        val bech32 = "bc1qxy2kgdygjrsqtzq2n0yrf2493p83kkfjhx0wlh"
        val legacy = "1A1zP1eP5QGefi2DMPTfTL5SLmv7DivfNa"

        val resBech32 = WalletAddressValidator.validate(bech32) as WalletValidationResult.Valid
        val resLegacy = WalletAddressValidator.validate(legacy) as WalletValidationResult.Valid

        assertEquals(WalletNetworkFamily.BITCOIN, resBech32.networkFamily)
        assertEquals(WalletNetworkFamily.BITCOIN, resLegacy.networkFamily)
    }

    @Test
    fun `validates Solana base58 public address`() {
        val sol = "9xQeWvG816bUx9EPjHmaT23yvVM2ZWbrrpZb9PusVFin"
        val result = WalletAddressValidator.validate(sol) as WalletValidationResult.Valid

        assertEquals(WalletNetworkFamily.SOLANA, result.networkFamily)
        assertEquals(sol, result.normalizedAddress)
    }

    @Test
    fun `sanitizes QR URI prefixes and query parameters`() {
        val qrEvm = "ethereum:0xd8dA6BF26964aF9D7eEd9e03E53415D37aA96045@1?value=0"
        val qrBtc = "bitcoin:bc1qxy2kgdygjrsqtzq2n0yrf2493p83kkfjhx0wlh?amount=0.25"

        val evmValid = WalletAddressValidator.validate(qrEvm) as WalletValidationResult.Valid
        val btcValid = WalletAddressValidator.validate(qrBtc) as WalletValidationResult.Valid

        assertEquals(WalletNetworkFamily.EVM, evmValid.networkFamily)
        assertEquals(WalletNetworkFamily.BITCOIN, btcValid.networkFamily)
    }

    @Test
    fun `blocks 12 word seed phrase immediately with SEED_PHRASE reason`() {
        val seedPhrase = "abandon ability able about above absent absorb abstract absurd abuse access accident"
        val result = WalletAddressValidator.validate(seedPhrase)

        assertTrue(result is WalletValidationResult.SecurityBlocked)
        assertEquals(
            WalletSecurityBlockReason.SEED_PHRASE,
            (result as WalletValidationResult.SecurityBlocked).reason
        )
    }

    @Test
    fun `blocks 64 hex private key without 0x prefix`() {
        val privateKey = "a".repeat(64)
        val result = WalletAddressValidator.validate(privateKey)

        assertTrue(result is WalletValidationResult.SecurityBlocked)
        assertEquals(
            WalletSecurityBlockReason.PRIVATE_KEY,
            (result as WalletValidationResult.SecurityBlocked).reason
        )
    }

    @Test
    fun `blocks 64 hex private key with 0x prefix and Bitcoin WIF key`() {
        val hexWithPrefix = "0x" + "1b".repeat(32)
        val btcWif = "5HueCGU8rMjxEXxiPuD5BDku4MkFqeZyd4dZ1jvhTVqvbTLvyTJ"

        val resHex = WalletAddressValidator.validate(hexWithPrefix) as WalletValidationResult.SecurityBlocked
        val resWif = WalletAddressValidator.validate(btcWif) as WalletValidationResult.SecurityBlocked

        assertEquals(WalletSecurityBlockReason.PRIVATE_KEY, resHex.reason)
        assertEquals(WalletSecurityBlockReason.PRIVATE_KEY, resWif.reason)
    }

    @Test
    fun `rejects invalid single token format and hashes deterministically`() {
        assertEquals(WalletValidationResult.Empty, WalletAddressValidator.validate("   "))
        assertEquals(WalletValidationResult.InvalidFormat, WalletAddressValidator.validate("not-a-valid-address-123"))

        val hash1 = WalletAddressValidator.sha256Hex("payload-a")
        val hash2 = WalletAddressValidator.sha256Hex("payload-a")
        val hash3 = WalletAddressValidator.sha256Hex("payload-b")
        assertEquals(64, hash1.length)
        assertEquals(hash1, hash2)
        assertNotEquals(hash1, hash3)
    }
}
