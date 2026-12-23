package br.com.terras.app.market.analysis

import br.com.terras.app.common.onchain.ExchangeFlowSummary
import br.com.terras.app.market.network.LiveTradeFlowSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HigherTimeframeTrendTest {

    private val fifteenMinutesMs = 15L * 60_000L
    private val baseTimestampMs = 1_700_000_000_000L - (1_700_000_000_000L % (60L * 60_000L))

    @Test
    fun `resamples 15m candles into 1h bullish bearish and neutral trends`() {
        val count = 120 // 30 hours of 15m candles
        val timestamps = List(count) { idx -> baseTimestampMs + idx * fifteenMinutesMs }

        val risingCloses = List(count) { idx -> 100.0 + idx * 0.25 }
        assertEquals(
            HigherTimeframeTrend.BULLISH,
            TradingConfluenceSetupBuilder.evaluateHigherTimeframeTrend(risingCloses, timestamps)
        )

        val fallingCloses = List(count) { idx -> 130.0 - idx * 0.25 }
        assertEquals(
            HigherTimeframeTrend.BEARISH,
            TradingConfluenceSetupBuilder.evaluateHigherTimeframeTrend(fallingCloses, timestamps)
        )

        val flatCloses = List(count) { idx -> 100.0 + if (idx % 2 == 0) 0.03 else -0.03 }
        assertEquals(
            HigherTimeframeTrend.NEUTRAL,
            TradingConfluenceSetupBuilder.evaluateHigherTimeframeTrend(flatCloses, timestamps)
        )
    }

    @Test
    fun `returns unknown when timestamps are missing too short or non-15m`() {
        val count = 120
        val risingCloses = List(count) { idx -> 100.0 + idx * 0.25 }

        // Missing timestamps
        assertEquals(
            HigherTimeframeTrend.UNKNOWN,
            TradingConfluenceSetupBuilder.evaluateHigherTimeframeTrend(risingCloses, emptyList())
        )

        // Too few hourly candles (12 hours < 24 required)
        val shortCount = 48
        val shortTimestamps = List(shortCount) { idx -> baseTimestampMs + idx * fifteenMinutesMs }
        assertEquals(
            HigherTimeframeTrend.UNKNOWN,
            TradingConfluenceSetupBuilder.evaluateHigherTimeframeTrend(
                risingCloses.take(shortCount),
                shortTimestamps
            )
        )

        // Daily candles (24h spacing, not 15m)
        val dailyTimestamps = List(count) { idx -> baseTimestampMs + idx * 24L * 60L * 60_000L }
        assertEquals(
            HigherTimeframeTrend.UNKNOWN,
            TradingConfluenceSetupBuilder.evaluateHigherTimeframeTrend(risingCloses, dailyTimestamps)
        )
    }

    @Test
    fun `calculator applies 25pct headwind when 15m bullish bounce opposes 1h bearish trend`() {
        // 30h of 15m candles: steady 28h downtrend (1h EMA9 < EMA21 -> BEARISH) followed by 2h bounce (15m bullish)
        val count = 120
        val timestamps = List(count) { idx -> baseTimestampMs + idx * fifteenMinutesMs }
        val closes = List(count) { idx ->
            if (idx < 112) {
                140.0 - idx * 0.30 // drops from 140 down to ~106.4
            } else {
                val bounceStep = idx - 111
                106.4 + bounceStep * 0.65 // bounces from 106.4 up to ~111.6
            }
        }
        val volumes = List(count) { 1_000_000.0 }
        val bullFlow = LiveTradeFlowSnapshot(
            isConnected = true,
            buyVolumeUsd = 400_000.0,
            sellVolumeUsd = 100_000.0,
            cvdUsd = 300_000.0,
            buyPressureRatio = 0.80f,
            whaleBuyVolumeUsd = 220_000.0,
            whaleSellVolumeUsd = 40_000.0,
            whaleCvdUsd = 180_000.0,
            retailCvdUsd = 120_000.0,
            tradesPerMinute = 20,
            totalTradesInWindow = 80
        )

        val withHtf = TradingConfluenceCalculator.calculate(
            TradingConfluenceInput(
                horizon = TradingHorizon.SHORT_TERM,
                chartPrices = closes,
                chartVolumes = volumes,
                chartTimestamps = timestamps,
                isChartLoading = false,
                orderBookWalls = null,
                isOrderBookLoading = false,
                isOrderBookUnavailable = true,
                exchangeFlow = ExchangeFlowSummary.EMPTY,
                hasLoadedWhaleData = false,
                isWhaleLoading = false,
                supportedNetworks = emptyList(),
                coinMetadata = null,
                tradeFlow = bullFlow,
                spotPrice = closes.last()
            )
        )
        val withoutHtf = TradingConfluenceCalculator.calculate(
            TradingConfluenceInput(
                horizon = TradingHorizon.SHORT_TERM,
                chartPrices = closes,
                chartVolumes = volumes,
                chartTimestamps = emptyList(), // keeps HTF NEUTRAL for clean comparison
                isChartLoading = false,
                orderBookWalls = null,
                isOrderBookLoading = false,
                isOrderBookUnavailable = true,
                exchangeFlow = ExchangeFlowSummary.EMPTY,
                hasLoadedWhaleData = false,
                isWhaleLoading = false,
                supportedNetworks = emptyList(),
                coinMetadata = null,
                tradeFlow = bullFlow,
                spotPrice = closes.last()
            )
        )

        assertEquals(HigherTimeframeTrend.BEARISH, withHtf.entryPlan.higherTimeframeTrend)
        assertEquals(HigherTimeframeTrend.UNKNOWN, withoutHtf.entryPlan.higherTimeframeTrend)
        assertTrue(
            "Expected positive 15m bounce score without HTF (${withoutHtf.score}) > 0",
            withoutHtf.score > 0
        )
        assertTrue(
            "Expected 1h BEARISH headwind to dampen bullish score (${withHtf.score} < ${withoutHtf.score})",
            withHtf.score < withoutHtf.score
        )
    }

    @Test
    fun `M8 setup builder ensures unclamped READY setups satisfy fee-adjusted net R_R`() {
        val count = 120
        val timestamps = List(count) { idx -> baseTimestampMs + idx * fifteenMinutesMs }
        // Steady uptrend with mild pullbacks (healthy RSI ~60, not overextended) and low ATR
        val closes = List(count) { idx ->
            val wave = when (idx % 4) {
                0 -> 0.0
                1 -> 0.20
                2 -> -0.10
                else -> 0.12
            }
            100.0 + idx * 0.05 + wave
        }
        val volumes = List(count) { 1_500_000.0 }
        val bullFlow = LiveTradeFlowSnapshot(
            isConnected = true,
            buyVolumeUsd = 350_000.0,
            sellVolumeUsd = 90_000.0,
            cvdUsd = 260_000.0,
            buyPressureRatio = 0.80f,
            whaleBuyVolumeUsd = 200_000.0,
            whaleSellVolumeUsd = 30_000.0,
            whaleCvdUsd = 170_000.0,
            retailCvdUsd = 90_000.0,
            tradesPerMinute = 20,
            totalTradesInWindow = 80
        )

        val result = TradingConfluenceCalculator.calculate(
            TradingConfluenceInput(
                horizon = TradingHorizon.SHORT_TERM,
                chartPrices = closes,
                chartVolumes = volumes,
                chartTimestamps = timestamps,
                isChartLoading = false,
                orderBookWalls = null,
                isOrderBookLoading = false,
                isOrderBookUnavailable = true,
                exchangeFlow = ExchangeFlowSummary.EMPTY,
                hasLoadedWhaleData = false,
                isWhaleLoading = false,
                supportedNetworks = emptyList(),
                coinMetadata = null,
                tradeFlow = bullFlow,
                spotPrice = closes.last()
            )
        )

        val readySetups = result.entryPlan.setups.filter { it.status == EntrySetupStatus.READY }
        assertTrue("Expected at least one READY setup in bullish trend", readySetups.isNotEmpty())
        readySetups.forEach { setup ->
            val grossRiskPct = kotlin.math.abs(setup.entryTriggerPrice - setup.stopLossPrice) / setup.entryTriggerPrice
            val grossRewardPct = kotlin.math.abs(setup.target1Price - setup.entryTriggerPrice) / setup.entryTriggerPrice
            val netRr = (grossRewardPct - 0.0020) / (grossRiskPct + 0.0020)
            assertTrue(
                "Expected READY setup ${setup.style} net R:R ($netRr) >= 1.10 after 0.20% fees",
                netRr >= 1.10
            )
        }
    }

    @Test
    fun `drops trailing incomplete 1h bucket to prevent intrahour repainting`() {
        val fullHours = 28
        val fullCount = fullHours * 4
        val timestamps = MutableList(fullCount) { idx -> baseTimestampMs + idx * fifteenMinutesMs }
        val closes = MutableList(fullCount) { idx -> 100.0 + idx * 0.25 }

        // Append a single forming 15m candle in hour 29 with a sharp flash crash
        timestamps.add(baseTimestampMs + fullCount * fifteenMinutesMs)
        closes.add(40.0)

        assertEquals(
            HigherTimeframeTrend.BULLISH,
            TradingConfluenceSetupBuilder.evaluateHigherTimeframeTrend(closes, timestamps)
        )
    }
}

