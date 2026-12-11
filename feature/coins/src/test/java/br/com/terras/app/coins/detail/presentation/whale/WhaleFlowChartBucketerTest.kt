package br.com.terras.app.coins.detail.presentation.whale

import br.com.terras.app.common.onchain.BlockchainNetwork
import br.com.terras.app.common.onchain.WhaleDirection
import br.com.terras.app.common.onchain.WhaleTransaction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset

class WhaleFlowChartBucketerTest {

    private fun tx(
        hash: String,
        direction: WhaleDirection,
        amountUsd: Double,
        timestampMillis: Long
    ) = WhaleTransaction(
        txHash = hash,
        network = BlockchainNetwork.BITCOIN,
        coinSymbol = "BTC",
        quantity = 1.0,
        amountUsd = amountUsd,
        direction = direction,
        fromAddress = "a",
        toAddress = "b",
        timestampMillis = timestampMillis,
        explorerUrl = "https://mempool.space/tx/$hash"
    )

    @Test
    fun buildBuckets_ignoresNonExchangeTransfersAndComputesCumulativeNetFlow() {
        val baseTs = 1_700_000_000_000L
        val txs = listOf(
            tx("1", WhaleDirection.EXCHANGE_OUTFLOW, 500_000.0, baseTs),
            tx("2", WhaleDirection.WHALE_TO_WHALE, 2_000_000.0, baseTs + 60_000L),
            tx("3", WhaleDirection.EXCHANGE_INFLOW, 200_000.0, baseTs + 120_000L),
            tx("4", WhaleDirection.EXCHANGE_OUTFLOW, 300_000.0, baseTs + 180_000L)
        )

        val buckets = WhaleFlowChartBucketer.buildBuckets(
            transactions = txs,
            maxBuckets = 8,
            zoneId = ZoneOffset.UTC
        )

        assertEquals(3, buckets.size)
        assertEquals(500_000.0, buckets[0].outflowUsd, 0.01)
        assertEquals(500_000.0, buckets[0].cumulativeNetUsd, 0.01)

        assertEquals(200_000.0, buckets[1].inflowUsd, 0.01)
        assertEquals(300_000.0, buckets[1].cumulativeNetUsd, 0.01)

        assertEquals(300_000.0, buckets[2].outflowUsd, 0.01)
        assertEquals(600_000.0, buckets[2].cumulativeNetUsd, 0.01)
    }

    @Test
    fun buildBuckets_aggregatesDenseTransfersIntoMaxBuckets() {
        val baseTs = 1_700_000_000_000L
        val txs = (0 until 20).map { i ->
            tx(
                hash = "tx_$i",
                direction = if (i % 2 == 0) WhaleDirection.EXCHANGE_OUTFLOW else WhaleDirection.EXCHANGE_INFLOW,
                amountUsd = 100_000.0,
                timestampMillis = baseTs + i * 600_000L
            )
        }

        val buckets = WhaleFlowChartBucketer.buildBuckets(
            transactions = txs,
            maxBuckets = 6,
            zoneId = ZoneOffset.UTC
        )

        assertEquals(6, buckets.size)
        assertEquals(1_000_000.0, buckets.sumOf { it.outflowUsd }, 0.01)
        assertEquals(1_000_000.0, buckets.sumOf { it.inflowUsd }, 0.01)
        assertEquals(0.0, buckets.last().cumulativeNetUsd, 0.01)
        assertTrue(buckets.all { it.label.isNotBlank() })
    }
}
