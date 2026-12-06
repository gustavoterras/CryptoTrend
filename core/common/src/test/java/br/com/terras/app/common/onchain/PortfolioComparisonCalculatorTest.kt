package br.com.terras.app.common.onchain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PortfolioComparisonCalculatorTest {

    @Test
    fun `compares two portfolios computing common assets, divergences, and deterministic digest`() {
        val sideA = PortfolioComparisonSide(
            title = "Wallet A",
            subtitle = "0x1111...aaaa",
            totalValueUsd = 10_000.0,
            totalValueBrl = 52_000.0,
            assetCount = 2,
            l1Percent = 70.0,
            l2Percent = 30.0,
            stablecoinPercent = 30.0,
            chainAllocations = emptyList(),
            topHoldings = listOf(
                OnChainHolding(
                    coinGeckoId = "ethereum",
                    symbol = "ETH",
                    name = "Ethereum",
                    network = BlockchainNetwork.ETHEREUM,
                    quantity = 2.5,
                    unitPriceUsd = 2_800.0,
                    valueUsd = 7_000.0,
                    valueBrl = 36_400.0,
                    allocationPercent = 70.0,
                    isStablecoin = false,
                    category = OnChainAssetCategory.L1
                ),
                OnChainHolding(
                    coinGeckoId = "usd-coin",
                    symbol = "USDC",
                    name = "USD Coin",
                    network = BlockchainNetwork.ARBITRUM,
                    quantity = 3_000.0,
                    unitPriceUsd = 1.0,
                    valueUsd = 3_000.0,
                    valueBrl = 15_600.0,
                    allocationPercent = 30.0,
                    isStablecoin = true,
                    category = OnChainAssetCategory.STABLECOIN
                )
            )
        )

        val sideB = PortfolioComparisonSide(
            title = "Wallet B",
            subtitle = "0x2222...bbbb",
            totalValueUsd = 4_000.0,
            totalValueBrl = 20_800.0,
            assetCount = 2,
            l1Percent = 100.0,
            l2Percent = 0.0,
            stablecoinPercent = 0.0,
            chainAllocations = emptyList(),
            topHoldings = listOf(
                OnChainHolding(
                    coinGeckoId = "ethereum",
                    symbol = "ETH",
                    name = "Ethereum",
                    network = BlockchainNetwork.ETHEREUM,
                    quantity = 1.0,
                    unitPriceUsd = 2_800.0,
                    valueUsd = 2_800.0,
                    valueBrl = 14_560.0,
                    allocationPercent = 70.0,
                    isStablecoin = false,
                    category = OnChainAssetCategory.L1
                ),
                OnChainHolding(
                    coinGeckoId = "solana",
                    symbol = "SOL",
                    name = "Solana",
                    network = BlockchainNetwork.SOLANA,
                    quantity = 8.0,
                    unitPriceUsd = 150.0,
                    valueUsd = 1_200.0,
                    valueBrl = 6_240.0,
                    allocationPercent = 30.0,
                    isStablecoin = false,
                    category = OnChainAssetCategory.L1
                )
            )
        )

        val result = PortfolioComparisonCalculator.compare(sideA, sideB)

        assertEquals(6_000.0, result.totalDifferenceUsd, 0.01)
        assertEquals(31_200.0, result.totalDifferenceBrl, 0.01)
        assertEquals(1, result.commonAssets.size)
        assertEquals("ETH", result.commonAssets.first().symbol)
        assertTrue(result.topDivergences.any { it.symbol == "USDC" && it.deltaPercent == 30.0 })
        assertTrue(result.topDivergences.any { it.symbol == "SOL" && it.deltaPercent == -30.0 })
        assertEquals(64, result.payloadSha256.length)
    }
}
