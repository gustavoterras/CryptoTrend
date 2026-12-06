package br.com.terras.app.onchain.repository

import br.com.terras.app.coingecko.fx.UsdFxRateService
import br.com.terras.app.coingecko.price.CoinGeckoSimplePriceService
import br.com.terras.app.coingecko.price.SimpleCoinPrice
import br.com.terras.app.common.onchain.BlockchainNetwork
import br.com.terras.app.onchain.client.BitcoinChainClient
import br.com.terras.app.onchain.client.EvmChainClient
import br.com.terras.app.onchain.client.SolanaChainClient
import br.com.terras.app.onchain.model.OnChainRateLimitException
import br.com.terras.app.onchain.model.RawChainHolding
import br.com.terras.app.onchain.model.RawChainSnapshot
import br.com.terras.app.onchain.model.RawChainTransaction
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OnChainPortfolioRepositoryTest {

    private val validEvmAddress = "0xd8dA6BF26964aF9D7eEd9e03E53415D37aA96045"

    private class FakeEvmClient(
        private val handler: suspend (BlockchainNetwork, String) -> RawChainSnapshot
    ) : EvmChainClient {
        var callCount = 0
        override suspend fun fetchChainSnapshot(
            network: BlockchainNetwork,
            address: String
        ): RawChainSnapshot {
            callCount++
            return handler(network, address)
        }
    }

    private class FakeBitcoinClient : BitcoinChainClient {
        override suspend fun fetchBitcoinSnapshot(address: String): RawChainSnapshot =
            RawChainSnapshot(network = BlockchainNetwork.BITCOIN, holdings = emptyList(), recentTransactions = emptyList())
    }

    private class FakeSolanaClient : SolanaChainClient {
        override suspend fun fetchSolanaSnapshot(address: String): RawChainSnapshot =
            RawChainSnapshot(network = BlockchainNetwork.SOLANA, holdings = emptyList(), recentTransactions = emptyList())
    }

    private class FakePriceService(
        private val prices: Map<String, SimpleCoinPrice>
    ) : CoinGeckoSimplePriceService {
        override suspend fun getSimplePrices(
            ids: List<String>,
            vsCurrency: String
        ): Map<String, SimpleCoinPrice> = prices.filterKeys { it in ids }
    }

    private class FakeFxService(private val rate: Double = 5.0) : UsdFxRateService {
        override suspend fun getCachedUsdToQuoteRate(vsCurrency: String): Double? = rate
        override suspend fun resolveUsdToQuoteRate(vsCurrency: String): Double? = rate
    }

    @Test
    fun `partial omnichain failure on HTTP 429 does not abort other networks and filters spam plus dust`() = runTest {
        val evmClient = FakeEvmClient { network, _ ->
            when (network) {
                BlockchainNetwork.ARBITRUM -> throw OnChainRateLimitException(BlockchainNetwork.ARBITRUM)
                BlockchainNetwork.ETHEREUM -> RawChainSnapshot(
                    network = BlockchainNetwork.ETHEREUM,
                    holdings = listOf(
                        RawChainHolding(
                            network = BlockchainNetwork.ETHEREUM,
                            contractAddress = null,
                            symbol = "ETH",
                            name = "Ethereum",
                            quantity = 1.0,
                            isNative = true
                        ),
                        // Fake airdrop spam token (unknown contract/symbol)
                        RawChainHolding(
                            network = BlockchainNetwork.ETHEREUM,
                            symbol = "SCAMAIRDROP",
                            name = "Claim at scam.xyz",
                            contractAddress = "0xdeadbeef",
                            quantity = 999_999.0,
                            isNative = false
                        ),
                        // Dust USDC < $0.10
                        RawChainHolding(
                            network = BlockchainNetwork.ETHEREUM,
                            symbol = "USDC",
                            name = "USD Coin",
                            contractAddress = "0xa0b86991c6218b36c1d19d4a2e9eb0ce3606eb48",
                            quantity = 0.02,
                            isNative = false
                        )
                    ),
                    recentTransactions = listOf(
                        RawChainTransaction(
                            timestampMillis = 1_700_000_000_000L,
                            feeNativeAmount = 0.002
                        )
                    )
                )
                BlockchainNetwork.BASE -> RawChainSnapshot(
                    network = BlockchainNetwork.BASE,
                    holdings = listOf(
                        RawChainHolding(
                            network = BlockchainNetwork.BASE,
                            symbol = "USDC",
                            name = "USD Coin",
                            contractAddress = "0x833589fcd6edb6e08f4c7c32d4f71b54bda02913",
                            quantity = 500.0,
                            isNative = false
                        )
                    ),
                    recentTransactions = emptyList()
                )
                else -> RawChainSnapshot(network = network, holdings = emptyList(), recentTransactions = emptyList())
            }
        }

        val repo = OnChainPortfolioRepositoryImpl(
            evmClient = evmClient,
            bitcoinClient = FakeBitcoinClient(),
            solanaClient = FakeSolanaClient(),
            coinGeckoPriceService = FakePriceService(
                mapOf(
                    "ethereum" to SimpleCoinPrice(price = 3_000.0, change24h = null, lastUpdatedAtSeconds = null),
                    "usd-coin" to SimpleCoinPrice(price = 1.0, change24h = null, lastUpdatedAtSeconds = null)
                )
            ),
            usdFxRateService = FakeFxService(rate = 5.0)
        )

        val portfolio = repo.fetchWalletPortfolio(validEvmAddress).getOrThrow()

        assertTrue(portfolio.hasPartialFailure)
        assertEquals(listOf(BlockchainNetwork.ARBITRUM), portfolio.failedChains)
        assertEquals(2, portfolio.holdings.size)
        assertEquals(2, portfolio.filteredSpamCount) // 1 spam + 1 dust
        assertEquals(3_500.0, portfolio.totalValueUsd, 0.01)
        assertEquals(17_500.0, portfolio.totalValueBrl, 0.01)
        assertEquals(6.0, portfolio.activitySummary.estimatedFeesUsd, 0.01)
        assertFalse(portfolio.fromCache)
    }

    @Test
    fun `uses 10 minute in-memory SHA-256 cache and falls back gracefully on HTTP 429 after TTL`() = runTest {
        var shouldFailAll = false
        var currentTime = 1_000_000L

        val evmClient = FakeEvmClient { network, _ ->
            if (shouldFailAll) throw OnChainRateLimitException(network)
            if (network == BlockchainNetwork.ETHEREUM) {
                RawChainSnapshot(
                    network = network,
                    holdings = listOf(
                        RawChainHolding(
                            network = network,
                            contractAddress = null,
                            symbol = "ETH",
                            name = "Ethereum",
                            quantity = 2.0,
                            isNative = true
                        )
                    ),
                    recentTransactions = emptyList()
                )
            } else {
                RawChainSnapshot(network, emptyList(), emptyList())
            }
        }

        val repo = OnChainPortfolioRepositoryImpl(
            evmClient = evmClient,
            bitcoinClient = FakeBitcoinClient(),
            solanaClient = FakeSolanaClient(),
            coinGeckoPriceService = FakePriceService(
                mapOf("ethereum" to SimpleCoinPrice(price = 2_000.0, change24h = null, lastUpdatedAtSeconds = null))
            ),
            usdFxRateService = FakeFxService(rate = 5.0)
        ).apply {
            nowProvider = { currentTime }
        }

        // First fetch hits network (6 EVM chains)
        val first = repo.fetchWalletPortfolio(validEvmAddress).getOrThrow()
        assertFalse(first.fromCache)
        assertEquals(6, evmClient.callCount)

        // Second fetch within 10 min returns in-memory cache without calling network
        currentTime += 5 * 60_000L
        val second = repo.fetchWalletPortfolio(validEvmAddress).getOrThrow()
        assertTrue(second.fromCache)
        assertEquals(6, evmClient.callCount)

        // After TTL expires, if explorers return HTTP 429, gracefully falls back to stale cache
        currentTime += 15 * 60_000L
        shouldFailAll = true
        val staleFallback = repo.fetchWalletPortfolio(validEvmAddress).getOrThrow()
        assertTrue(staleFallback.fromCache)
        assertTrue(staleFallback.hasPartialFailure)
        assertEquals(4_000.0, staleFallback.totalValueUsd, 0.01)
    }

    @Test
    fun `rejects seed phrase before making any network calls`() = runTest {
        val evmClient = FakeEvmClient { _, _ -> error("Should never be called") }
        val repo = OnChainPortfolioRepositoryImpl(
            evmClient = evmClient,
            bitcoinClient = FakeBitcoinClient(),
            solanaClient = FakeSolanaClient(),
            coinGeckoPriceService = FakePriceService(emptyMap()),
            usdFxRateService = FakeFxService()
        )

        val result = repo.fetchWalletPortfolio(
            "abandon ability able about above absent absorb abstract absurd abuse access accident"
        )
        assertTrue(result.isFailure)
        assertEquals(0, evmClient.callCount)
    }
}
