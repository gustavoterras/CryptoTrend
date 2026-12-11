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

    @Test
    fun buildBuckets_omitsEmptyDaysOnSparseMultiDayTransfers() {
        val dayMs = 24L * 3600L * 1000L
        // 2023-11-15T08:00:00Z so +3h stays cleanly within the same UTC calendar day
        val baseTs = 1_700_035_200_000L
        // Cluster transactions on day 0 and day 7, leaving days 1..6 empty
        val txs = listOf(
            tx("d0_1", WhaleDirection.EXCHANGE_OUTFLOW, 400_000.0, baseTs),
            tx("d0_2", WhaleDirection.EXCHANGE_OUTFLOW, 250_000.0, baseTs + 3_600_000L),
            tx("d0_3", WhaleDirection.EXCHANGE_INFLOW, 150_000.0, baseTs + 7_200_000L),
            tx("d0_4", WhaleDirection.EXCHANGE_OUTFLOW, 300_000.0, baseTs + 10_800_000L),
            tx("d7_1", WhaleDirection.EXCHANGE_INFLOW, 500_000.0, baseTs + 7 * dayMs),
            tx("d7_2", WhaleDirection.EXCHANGE_INFLOW, 200_000.0, baseTs + 7 * dayMs + 3_600_000L),
            tx("d7_3", WhaleDirection.EXCHANGE_OUTFLOW, 100_000.0, baseTs + 7 * dayMs + 7_200_000L)
        )

        val buckets = WhaleFlowChartBucketer.buildBuckets(
            transactions = txs,
            maxBuckets = 6,
            zoneId = ZoneOffset.UTC
        )

        assertEquals(2, buckets.size)
        assertTrue(buckets.all { it.outflowUsd > 0.0 || it.inflowUsd > 0.0 })
        assertTrue(buckets.all { it.txCount > 0 })
        assertEquals(1_050_000.0, buckets.sumOf { it.outflowUsd }, 0.01)
        assertEquals(850_000.0, buckets.sumOf { it.inflowUsd }, 0.01)
    }
}
