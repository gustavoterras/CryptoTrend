package br.com.terras.app.onchain.model

import br.com.terras.app.common.onchain.BlockchainNetwork
import br.com.terras.app.common.onchain.CoinPlatformContract
import br.com.terras.app.common.onchain.WhaleDirection
import br.com.terras.app.common.onchain.WhaleFlowCalculator
import br.com.terras.app.common.onchain.WhaleSentiment
import br.com.terras.app.common.onchain.WhaleThresholdUsd
import br.com.terras.app.common.onchain.WhaleTransaction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KnownWhaleRegistryTest {

    @Test
    fun resolveTargets_mapsBitcoinNativeAsset() {
        val targets = KnownWhaleRegistry.resolveTargets(
            coinId = "bitcoin",
            coinSymbol = "btc",
            platforms = emptyList()
        )
        assertEquals(1, targets.size)
        assertEquals(BlockchainNetwork.BITCOIN, targets.first().network)
        assertTrue(targets.first().isNative)
    }

    @Test
    fun resolveTargets_mapsEthereumWithL2s() {
        val targets = KnownWhaleRegistry.resolveTargets(
            coinId = "ethereum",
            coinSymbol = "ETH",
            platforms = emptyList()
        )
        assertEquals(
            listOf(BlockchainNetwork.ETHEREUM, BlockchainNetwork.ARBITRUM, BlockchainNetwork.BASE),
            targets.map { it.network }
        )
        assertTrue(targets.all { it.isNative })
    }

    @Test
    fun resolveTargets_mapsPlatformContractsForErc20Token() {
        val targets = KnownWhaleRegistry.resolveTargets(
            coinId = "custom-token",
            coinSymbol = "CTK",
            platforms = listOf(
                CoinPlatformContract("Arbitrum One", "0x1111111111111111111111111111111111111111"),
                CoinPlatformContract("Ethereum", "0x2222222222222222222222222222222222222222")
            )
        )
        assertEquals(listOf(BlockchainNetwork.ETHEREUM, BlockchainNetwork.ARBITRUM), targets.map { it.network })
        assertEquals("0x2222222222222222222222222222222222222222", targets[0].contractAddress)
        assertTrue(targets.none { it.isNative })
    }

    @Test
    fun classifyTransfer_detectsExchangeInflowAndOutflowFromRegistryAndExplorerTags() {
        val inflow = KnownWhaleRegistry.classifyTransfer(
            network = BlockchainNetwork.ETHEREUM,
            fromAddress = "0x1234567890abcdef1234567890abcdef12345678",
            fromExplorerName = null,
            fromExplorerTags = emptyList(),
            toAddress = "0x28c6c06298d514db089934071355e5743bf21d60",
            toExplorerName = null,
            toExplorerTags = emptyList()
        )
        assertEquals(WhaleDirection.EXCHANGE_INFLOW, inflow.direction)
        assertEquals("Binance 14", inflow.toLabel)

        val outflow = KnownWhaleRegistry.classifyTransfer(
            network = BlockchainNetwork.ETHEREUM,
            fromAddress = "0xaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",
            fromExplorerName = "Kraken Hot Wallet",
            fromExplorerTags = listOf("Exchange"),
            toAddress = "0xbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb",
            toExplorerName = null,
            toExplorerTags = emptyList()
        )
        assertEquals(WhaleDirection.EXCHANGE_OUTFLOW, outflow.direction)

        val whaleToWhale = KnownWhaleRegistry.classifyTransfer(
            network = BlockchainNetwork.ETHEREUM,
            fromAddress = "0xaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",
            fromExplorerName = null,
            fromExplorerTags = emptyList(),
            toAddress = "0xbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb",
            toExplorerName = null,
            toExplorerTags = emptyList()
        )
        assertEquals(WhaleDirection.WHALE_TO_WHALE, whaleToWhale.direction)
    }

    @Test
    fun whaleFlowCalculator_filtersThresholdsAndComputesAccumulationSentiment() {
        val txs = listOf(
            WhaleTransaction(
                txHash = "tx1",
                network = BlockchainNetwork.BITCOIN,
                coinSymbol = "BTC",
                quantity = 20.0,
                amountUsd = 1_500_000.0,
                direction = WhaleDirection.EXCHANGE_OUTFLOW,
                fromAddress = "34xp4vRoCGJym3xR7yCVPFHoCNxv4Twseo",
                toAddress = "bc1qreceiver000000000000000000000000000000",
                timestampMillis = 2_000L,
                explorerUrl = "https://mempool.space/tx/tx1"
            ),
            WhaleTransaction(
                txHash = "tx2",
                network = BlockchainNetwork.BITCOIN,
                coinSymbol = "BTC",
                quantity = 1.0,
                amountUsd = 75_000.0,
                direction = WhaleDirection.EXCHANGE_INFLOW,
                fromAddress = "bc1qsender00000000000000000000000000000000",
                toAddress = "34xp4vRoCGJym3xR7yCVPFHoCNxv4Twseo",
                timestampMillis = 3_000L,
                explorerUrl = "https://mempool.space/tx/tx2"
            ),
            WhaleTransaction(
                txHash = "tx3",
                network = BlockchainNetwork.BITCOIN,
                coinSymbol = "BTC",
                quantity = 5.0,
                amountUsd = 350_000.0,
                direction = WhaleDirection.EXCHANGE_INFLOW,
                fromAddress = "bc1qsender20000000000000000000000000000000",
                toAddress = "34xp4vRoCGJym3xR7yCVPFHoCNxv4Twseo",
                timestampMillis = 1_000L,
                explorerUrl = "https://mempool.space/tx/tx3"
            )
        )

        val filtered100k = WhaleFlowCalculator.filterTransactions(txs, WhaleThresholdUsd.USD_100K)
        assertEquals(listOf("tx1", "tx3"), filtered100k.map { it.txHash })

        val summary = WhaleFlowCalculator.computeSummary(filtered100k)
        assertEquals(1_500_000.0, summary.outflowUsd, 0.01)
        assertEquals(350_000.0, summary.inflowUsd, 0.01)
        assertEquals(1_150_000.0, summary.netFlowUsd, 0.01)
        assertEquals(WhaleSentiment.ACCUMULATION, summary.sentiment)
    }
}
