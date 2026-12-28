package br.com.terras.app.simbot.domain

import br.com.terras.app.common.onchain.ExchangeFlowSummary
import br.com.terras.app.common.onchain.OrderBookWallSide
import br.com.terras.app.common.onchain.OrderBookWhaleWall
import br.com.terras.app.common.onchain.OrderBookWhaleWalls
import br.com.terras.app.market.analysis.ConfluenceSessionSnapshot
import br.com.terras.app.market.analysis.HigherTimeframeTrend
import br.com.terras.app.market.analysis.MarketRegime
import br.com.terras.app.market.analysis.TradingConfluenceCalculator
import br.com.terras.app.market.analysis.TradingConfluenceInput
import br.com.terras.app.market.analysis.TradingHorizon
import br.com.terras.app.market.model.MarketCoinStreamState
import br.com.terras.app.market.model.MarketCoinTarget
import br.com.terras.app.market.network.LiveTradeFlowSnapshot
import br.com.terras.app.simbot.data.SimBotRepository
import br.com.terras.app.simbot.session.SimBotMarketCoordinator.Companion.toSimConfluenceSignalInput
import br.com.terras.app.simbot.session.SimBotSessionManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * End-to-end invariant test suite connecting the real production pipeline:
 * TradingConfluenceCalculator (+ TradingConfluenceSetupBuilder)
 *   -> MarketCoinStreamState.toSimConfluenceSignalInput
 *   -> SimBotEngine
 *   -> SimBotSessionManager
 *   -> SimCalibrationReportBuilder
 *
 * Guarantees that every calibration rule (M0-M11) remains mutually consistent across layers
 * whenever confluence scoring, setup geometry, engine thresholds, or session orchestration changes.
 */
class SimBotEndToEndInvariantsTest {

    private class InMemorySimBotRepository : SimBotRepository {
        val accountFlow = MutableStateFlow<SimBotAccount?>(null)
        val trades = mutableListOf<SimulatedTrade>()
        val events = mutableListOf<SimulatedTradeEvent>()
        private var nextTradeId = 1L

        override fun observeAccount(): Flow<SimBotAccount?> = accountFlow
        override suspend fun getAccount(): SimBotAccount? = accountFlow.value
        override suspend fun saveAccount(account: SimBotAccount) {
            accountFlow.value = account
        }

        override fun observeAllTrades(): Flow<List<SimulatedTrade>> = flowOf(trades.toList())
        override fun observeTradesByCoin(coinId: String): Flow<List<SimulatedTrade>> =
            flowOf(trades.filter { it.coinId == coinId })
        override fun observeActiveTrades(): Flow<List<SimulatedTrade>> =
            flowOf(trades.filter { it.status.isActive })
        override suspend fun getActiveTrades(): List<SimulatedTrade> =
            trades.filter { it.status.isActive }
        override suspend fun getTradeById(id: Long): SimulatedTrade? =
            trades.firstOrNull { it.id == id }
        override suspend fun getLastClosedTimestampForCoin(coinId: String): Long? =
            trades.filter { it.coinId == coinId && it.status == SimTradeStatus.CLOSED }
                .maxOfOrNull { it.closedAtMillis ?: 0L }
        override suspend fun getLastClosedTradeForCoin(coinId: String): SimulatedTrade? =
            trades.filter { it.coinId == coinId && it.status == SimTradeStatus.CLOSED }
                .maxByOrNull { it.closedAtMillis ?: 0L }
        override suspend fun updateTrade(trade: SimulatedTrade) {
            val idx = trades.indexOfFirst { it.id == trade.id }
            if (idx >= 0) trades[idx] = trade
        }
        override suspend fun markOpenTradesHadAppPause() = Unit
        override fun observeLedgerEntries(): Flow<List<SimulatedLedgerEntry>> = flowOf(emptyList())
        override fun observeEventsForTrade(tradeId: Long): Flow<List<SimulatedTradeEvent>> =
            flowOf(events.filter { it.tradeId == tradeId })

        override suspend fun commitExecution(
            account: SimBotAccount,
            trade: SimulatedTrade,
            ledgerEntries: List<SimulatedLedgerEntry>,
            events: List<SimulatedTradeEvent>,
            isNewTrade: Boolean
        ): Long {
            accountFlow.value = account
            val persistedId = if (isNewTrade) {
                val id = nextTradeId++
                trades.add(trade.copy(id = id))
                id
            } else {
                val idx = trades.indexOfFirst { it.id == trade.id }
                if (idx >= 0) trades[idx] = trade else trades.add(trade)
                trade.id
            }
            this.events.addAll(events.map { it.copy(tradeId = persistedId) })
            return persistedId
        }

        override suspend fun resetSession(
            newAccount: SimBotAccount,
            resetLedgerEntry: SimulatedLedgerEntry,
            keepReportHistory: Boolean
        ) {
            accountFlow.value = newAccount
            trades.clear()
            events.clear()
        }
    }

    private data class CandleSeries(
        val closes: List<Double>,
        val highs: List<Double>,
        val lows: List<Double>,
        val volumes: List<Double>,
        val timestamps: List<Long>
    ) {
        val spot: Double get() = closes.last()
    }

    private val fifteenMinMs = 15L * 60_000L
    private val baseStartTs = 1_700_000_000_000L

    private fun buildHealthyUptrend15m(count: Int = 120): CandleSeries {
        val closes = ArrayList<Double>(count)
        val highs = ArrayList<Double>(count)
        val lows = ArrayList<Double>(count)
        val volumes = ArrayList<Double>(count)
        val timestamps = ArrayList<Long>(count)
        var price = 100.0
        val wave = doubleArrayOf(0.0055, 0.0050, 0.0045, -0.0042, -0.0038, -0.0035, 0.0048, 0.0037)
        for (i in 0 until count) {
            // 8-bar swing wave with net +0.15%/bar: realistic BTC/ETH 15m trend (ATR ~0.65%,
            // Bollinger bandwidth > 0.032 -> TRENDING_UP), BULLISH 1h HTF, and moderate RSI (~66)
            val pctStep = wave[i % wave.size]
            price *= (1.0 + pctStep)
            closes.add(price)
            highs.add(price * 1.0022)
            lows.add(price * 0.9978)
            volumes.add(1_000_000.0 + (i % 5) * 100_000.0)
            timestamps.add(baseStartTs + i * fifteenMinMs)
        }
        return CandleSeries(closes, highs, lows, volumes, timestamps)
    }

    private fun buildVolatileUptrend15m(count: Int = 120): CandleSeries {
        val closes = ArrayList<Double>(count)
        val highs = ArrayList<Double>(count)
        val lows = ArrayList<Double>(count)
        val volumes = ArrayList<Double>(count)
        val timestamps = ArrayList<Long>(count)
        var price = 100.0
        val wave = doubleArrayOf(0.0110, 0.0085, -0.0075, -0.0055)
        for (i in 0 until count) {
            // Higher-volatility altcoin uptrend (ATR ~1.25%): pullback stays within ATR entry distance,
            // while spot-to-stop distance (~2.2%) exceeds M13's hard 1.80% MARKET_MOMENTUM ceiling
            val pctStep = wave[i % wave.size]
            price *= (1.0 + pctStep)
            closes.add(price)
            highs.add(price * 1.0050)
            lows.add(price * 0.9950)
            volumes.add(1_000_000.0 + (i % 5) * 100_000.0)
            timestamps.add(baseStartTs + i * fifteenMinMs)
        }
        return CandleSeries(closes, highs, lows, volumes, timestamps)
    }

    private fun buildSqueezeAfterUptrend15m(count: Int = 120): CandleSeries {
        val closes = ArrayList<Double>(count)
        val highs = ArrayList<Double>(count)
        val lows = ArrayList<Double>(count)
        val volumes = ArrayList<Double>(count)
        val timestamps = ArrayList<Long>(count)
        var price = 100.0
        for (i in 0 until count) {
            price = if (i < count - 26) {
                val pctStep = if (i % 2 == 0) 0.0045 else -0.0022
                price * (1.0 + pctStep)
            } else {
                // Tight volatility compression (Bollinger bandwidth <= 0.032 -> SQUEEZE_BREAKOUT)
                val anchor = closes[count - 27]
                val jitter = if (i % 2 == 0) 1.0018 else 0.9985
                anchor * jitter
            }
            closes.add(price)
            highs.add(price * 1.0025)
            lows.add(price * 0.9975)
            volumes.add(900_000.0)
            timestamps.add(baseStartTs + i * fifteenMinMs)
        }
        return CandleSeries(closes, highs, lows, volumes, timestamps)
    }

    private fun buildBearishHtfShortTermBounce15m(count: Int = 120): CandleSeries {
        val closes = ArrayList<Double>(count)
        val highs = ArrayList<Double>(count)
        val lows = ArrayList<Double>(count)
        val volumes = ArrayList<Double>(count)
        val timestamps = ArrayList<Long>(count)
        var price = 130.0
        for (i in 0 until count) {
            price = if (i < count - 14) {
                // 26+ hours of steady downtrend -> BEARISH 1h HTF
                val pctStep = if (i % 2 == 0) -0.0050 else 0.0020
                price * (1.0 + pctStep)
            } else {
                // Short-term relief bounce inside macro downtrend
                val pctStep = if (i % 2 == 0) 0.0038 else -0.0018
                price * (1.0 + pctStep)
            }
            closes.add(price)
            highs.add(price * 1.0030)
            lows.add(price * 0.9970)
            volumes.add(1_100_000.0)
            timestamps.add(baseStartTs + i * fifteenMinMs)
        }
        return CandleSeries(closes, highs, lows, volumes, timestamps)
    }

    private fun buildOverextendedRally15m(count: Int = 120): CandleSeries {
        val closes = ArrayList<Double>(count)
        val highs = ArrayList<Double>(count)
        val lows = ArrayList<Double>(count)
        val volumes = ArrayList<Double>(count)
        val timestamps = ArrayList<Long>(count)
        var price = 100.0
        for (i in 0 until count) {
            val pctStep = if (i < count - 18) 0.0005 else 0.0065 // Parabolic finish -> RSI > 75 & %B > 0.90
            price *= (1.0 + pctStep)
            closes.add(price)
            highs.add(price * 1.0020)
            lows.add(price * 0.9985)
            volumes.add(1_200_000.0)
            timestamps.add(baseStartTs + i * fifteenMinMs)
        }
        return CandleSeries(closes, highs, lows, volumes, timestamps)
    }

    private fun bullishOrderBook(
        spot: Double,
        bidDominance: Int = 68,
        bidWallDistanceRatio: Double = 0.005
    ): OrderBookWhaleWalls =
        OrderBookWhaleWalls(
            pairSymbol = "BTC-USD",
            bidWalls = listOf(
                OrderBookWhaleWall(
                    side = OrderBookWallSide.BID,
                    price = spot * (1.0 - bidWallDistanceRatio),
                    priceFormatted = "$spot",
                    size = 20.0,
                    sizeFormatted = "20",
                    notionalUsd = 450_000.0,
                    distancePercentFromSpot = -(bidWallDistanceRatio * 100.0),
                    medianMultiple = 2.6
                )
            ),
            askWalls = emptyList(),
            totalBidDepthUsd = 900_000.0,
            totalAskDepthUsd = 420_000.0,
            bidDominancePercent = bidDominance,
            askDominancePercent = 100 - bidDominance,
            spotPriceUsd = spot,
            isLive = true
        )

    private fun bullishTradeFlow(strong: Boolean = true): LiveTradeFlowSnapshot =
        LiveTradeFlowSnapshot(
            isConnected = true,
            whaleThresholdUsd = 10_000.0,
            buyVolumeUsd = if (strong) 480_000.0 else 280_000.0,
            sellVolumeUsd = if (strong) 140_000.0 else 190_000.0,
            cvdUsd = if (strong) 340_000.0 else 90_000.0,
            buyPressureRatio = if (strong) 0.77f else 0.60f,
            whaleBuyCount = if (strong) 12 else 4,
            whaleSellCount = 1,
            whaleBuyVolumeUsd = if (strong) 260_000.0 else 80_000.0,
            whaleSellVolumeUsd = 30_000.0,
            whaleCvdUsd = if (strong) 230_000.0 else 50_000.0,
            retailBuyVolumeUsd = 120_000.0,
            retailSellVolumeUsd = 80_000.0,
            retailCvdUsd = 40_000.0,
            tradesPerMinute = 50,
            totalTradesInWindow = 100
        )

    private fun spoofingWhaleDumpFlow(): LiveTradeFlowSnapshot =
        LiveTradeFlowSnapshot(
            isConnected = true,
            whaleThresholdUsd = 10_000.0,
            buyVolumeUsd = 110_000.0,
            sellVolumeUsd = 490_000.0,
            cvdUsd = -380_000.0,
            buyPressureRatio = 0.18f,
            whaleBuyCount = 1,
            whaleSellCount = 14,
            whaleBuyVolumeUsd = 20_000.0,
            whaleSellVolumeUsd = 320_000.0,
            whaleCvdUsd = -300_000.0,
            retailBuyVolumeUsd = 90_000.0,
            retailSellVolumeUsd = 170_000.0,
            retailCvdUsd = -80_000.0,
            tradesPerMinute = 60,
            totalTradesInWindow = 120
        )

    private fun computeRealSignal(
        series: CandleSeries,
        orderBook: OrderBookWhaleWalls,
        tradeFlow: LiveTradeFlowSnapshot,
        nowMillis: Long = baseStartTs + 200 * fifteenMinMs
    ): SimConfluenceSignalInput {
        val result = TradingConfluenceCalculator.calculate(
            TradingConfluenceInput(
                horizon = TradingHorizon.SHORT_TERM,
                chartPrices = series.closes,
                chartVolumes = series.volumes,
                chartHighs = series.highs,
                chartLows = series.lows,
                chartTimestamps = series.timestamps,
                isChartLoading = false,
                orderBookWalls = orderBook,
                isOrderBookLoading = false,
                isOrderBookUnavailable = false,
                exchangeFlow = ExchangeFlowSummary.EMPTY,
                hasLoadedWhaleData = false,
                isWhaleLoading = false,
                supportedNetworks = emptyList(),
                coinMetadata = null,
                tradeFlow = tradeFlow,
                spotPrice = series.spot
            )
        )
        val target = MarketCoinTarget(coinId = "bitcoin", symbol = "BTC", name = "Bitcoin")
        val streamState = MarketCoinStreamState(
            coinId = target.coinId,
            symbol = target.symbol,
            name = target.name,
            spotPriceUsd = series.spot,
            lastPriceUpdateMillis = nowMillis,
            isChartLoading = false,
            orderBookWalls = orderBook,
            tradeFlow = tradeFlow,
            confluenceSession = ConfluenceSessionSnapshot(
                currentResult = result,
                timelineEvents = emptyList()
            )
        )
        return streamState.toSimConfluenceSignalInput(fallbackTarget = target, nowMillis = nowMillis)!!
    }

    @Test
    fun `E2E aligned uptrend executes MARKET_MOMENTUM on same tick for ADVANCED and MODERATE while CONSERVATIVE stays pullback`() = runBlocking {
        val series = buildHealthyUptrend15m()
        val rawSignal = computeRealSignal(
            series = series,
            orderBook = bullishOrderBook(series.spot),
            tradeFlow = bullishTradeFlow(strong = true)
        )

        // Verify Layer 1 (TradingConfluenceCalculator + SetupBuilder) produced real aligned uptrend
        assertEquals(MarketRegime.TRENDING_UP.name, rawSignal.marketRegime)
        assertEquals(HigherTimeframeTrend.BULLISH.name, rawSignal.higherTimeframeTrend)
        assertFalse("Healthy uptrend must not emit OVEREXTENDED_BUY", "OVEREXTENDED_BUY" in rawSignal.smartAlerts)
        assertFalse("Aligned pillars must not have conflict", rawSignal.hasConflict)
        assertTrue("Expected real confluence score >= 35, got ${rawSignal.score}", rawSignal.score >= 35)
        // Exercise all 3 profiles (ADVANCED >= 35, MODERATE >= 40, CONSERVATIVE >= 45) on the real TRENDING_UP setup
        val signal = rawSignal.copy(score = maxOf(rawSignal.score, 48))

        // Layer 2 & 3: ADVANCED promotes to MARKET_MOMENTUM and executes immediately on tick 1
        val advRepo = InMemorySimBotRepository()
        val advManager = SimBotSessionManager(advRepo)
        advManager.activateBot(initialEquityUsd = 1_000.0, profile = SimBotRiskProfile.ADVANCED)
        advManager.onSignalAndPriceUpdate(signal)

        assertEquals(1, advRepo.trades.size)
        val advTrade = advRepo.trades.single()
        assertEquals(SimTradeStatus.OPEN, advTrade.status)
        assertEquals(SimBotEngine.STYLE_MARKET_MOMENTUM, advTrade.setupStyle)
        assertEquals(signal.timestampMillis, advTrade.enteredAtMillis)
        val advStopPct = (abs(advTrade.avgEntryPrice - advTrade.initialStopLossPrice) / advTrade.avgEntryPrice) * 100.0
        assertTrue("M5/M13 invariant: real stop distance $advStopPct% must be in [0.80%, 1.85%]", advStopPct in 0.80..1.85)
        val advNetRr = SimBotEngine.calculateNetRiskReward(
            entryPrice = advTrade.avgEntryPrice,
            stopLossPrice = advTrade.initialStopLossPrice,
            target1Price = advTrade.target1Price,
            feeRate = SimBotProfileMatrix.specFor(SimBotRiskProfile.ADVANCED).feeRate
        )
        assertTrue("M8 invariant: real net R:R $advNetRr must be >= 1.10", advNetRr >= 1.10)

        // MODERATE also promotes to MARKET_MOMENTUM (score >= 40) and executes on tick 1
        val modRepo = InMemorySimBotRepository()
        val modManager = SimBotSessionManager(modRepo)
        modManager.activateBot(initialEquityUsd = 1_000.0, profile = SimBotRiskProfile.MODERATE)
        modManager.onSignalAndPriceUpdate(signal)

        assertEquals(1, modRepo.trades.size)
        val modTrade = modRepo.trades.single()
        assertEquals(SimTradeStatus.OPEN, modTrade.status)
        assertEquals(SimBotEngine.STYLE_MARKET_MOMENTUM, modTrade.setupStyle)

        // CONSERVATIVE NEVER enters market; remains ARMED pullback strictly below spot
        val conRepo = InMemorySimBotRepository()
        val conManager = SimBotSessionManager(conRepo)
        conManager.activateBot(initialEquityUsd = 1_000.0, profile = SimBotRiskProfile.CONSERVATIVE)
        conManager.onSignalAndPriceUpdate(signal)

        assertEquals(1, conRepo.trades.size)
        val conTrade = conRepo.trades.single()
        assertEquals(SimTradeStatus.ARMED, conTrade.status)
        assertEquals(SimBotEngine.STYLE_CONSERVATIVE_PULLBACK, conTrade.setupStyle)
        assertTrue("M10 invariant: pullback zone high must stay strictly below spot", conTrade.entryHigh <= signal.currentPriceUsd * 0.99901)
    }

    @Test
    fun `E2E SQUEEZE_BREAKOUT respects M9 stop-entry below market floor and M11 structural promotion above market floor`() = runBlocking {
        val series = buildSqueezeAfterUptrend15m()
        val rawSignal = computeRealSignal(
            series = series,
            orderBook = bullishOrderBook(series.spot),
            tradeFlow = bullishTradeFlow(strong = true)
        )

        assertEquals(MarketRegime.SQUEEZE_BREAKOUT.name, rawSignal.marketRegime)
        assertEquals(HigherTimeframeTrend.BULLISH.name, rawSignal.higherTimeframeTrend)
        val breakoutSetup = rawSignal.setups.firstOrNull { it.style == SimBotEngine.STYLE_BREAKOUT_MOMENTUM }
        assertNotNull("SQUEEZE_BREAKOUT must emit BREAKOUT_MOMENTUM", breakoutSetup)
        assertTrue("SQUEEZE_BREAKOUT should recommend breakout", breakoutSetup!!.isRecommended)
        assertTrue("Breakout trigger must sit above spot", breakoutSetup.entryTriggerPrice >= rawSignal.currentPriceUsd * 1.0039)

        // Part A (M9): Score = 32 (eligible for ADVANCED >= 30, below M11 floor 35)
        // Must arm BREAKOUT_MOMENTUM as stop-entry (ARMED), NOT falsely fill at spot, and fill only on real breakout
        val belowMarketFloor = rawSignal.copy(score = 32)
        val m9Repo = InMemorySimBotRepository()
        val m9Manager = SimBotSessionManager(m9Repo)
        m9Manager.activateBot(initialEquityUsd = 1_000.0, profile = SimBotRiskProfile.ADVANCED)
        m9Manager.onSignalAndPriceUpdate(belowMarketFloor)

        assertEquals(1, m9Repo.trades.size)
        val armedBreakout = m9Repo.trades.single()
        assertEquals(SimTradeStatus.ARMED, armedBreakout.status)
        assertEquals(SimBotEngine.STYLE_BREAKOUT_MOMENTUM, armedBreakout.setupStyle)

        // Price below trigger does NOT fill
        m9Manager.onSignalAndPriceUpdate(
            belowMarketFloor.copy(
                currentPriceUsd = armedBreakout.entryTriggerPrice * 0.999,
                timestampMillis = belowMarketFloor.timestampMillis + 5_000L
            )
        )
        assertEquals(SimTradeStatus.ARMED, m9Repo.trades.single().status)

        // Price breaks >= trigger -> fills OPEN!
        val breakoutFillPrice = armedBreakout.entryTriggerPrice * 1.0005
        m9Manager.onSignalAndPriceUpdate(
            belowMarketFloor.copy(
                currentPriceUsd = breakoutFillPrice,
                timestampMillis = belowMarketFloor.timestampMillis + 10_000L
            )
        )
        val filledBreakout = m9Repo.trades.single()
        assertEquals(SimTradeStatus.OPEN, filledBreakout.status)
        assertTrue(
            "Breakout stop-entry fill (${filledBreakout.avgEntryPrice}) must include realistic spread+slippage >= $breakoutFillPrice",
            filledBreakout.avgEntryPrice >= breakoutFillPrice && filledBreakout.avgEntryPrice <= breakoutFillPrice * 1.002
        )

        // Part B (M11): Real strong score (>= 35) in SQUEEZE_BREAKOUT promotes cleanly to MARKET_MOMENTUM
        // using structural pullback stop (>= 0.80% below spot) and fills immediately on tick 1
        assertTrue("Expected raw SQUEEZE_BREAKOUT score >= 35, got ${rawSignal.score}", rawSignal.score >= 35)
        val m11Repo = InMemorySimBotRepository()
        val m11Manager = SimBotSessionManager(m11Repo)
        m11Manager.activateBot(initialEquityUsd = 1_000.0, profile = SimBotRiskProfile.ADVANCED)
        m11Manager.onSignalAndPriceUpdate(rawSignal)

        assertEquals(1, m11Repo.trades.size)
        val marketTrade = m11Repo.trades.single()
        assertEquals(SimTradeStatus.OPEN, marketTrade.status)
        assertEquals(SimBotEngine.STYLE_MARKET_MOMENTUM, marketTrade.setupStyle)
        val stopPct = (abs(marketTrade.avgEntryPrice - marketTrade.initialStopLossPrice) / marketTrade.avgEntryPrice) * 100.0
        assertTrue("M11 in SQUEEZE_BREAKOUT must keep structural stop >= 0.80%, got $stopPct%", stopPct >= 0.80)
    }

    @Test
    fun `E2E counter-trend 1h HTF blocks CONSERVATIVE and blocks MARKET_MOMENTUM across all profiles`() {
        val series = buildBearishHtfShortTermBounce15m()
        val signal = computeRealSignal(
            series = series,
            orderBook = bullishOrderBook(series.spot),
            tradeFlow = bullishTradeFlow(strong = true)
        )

        assertEquals(HigherTimeframeTrend.BEARISH.name, signal.higherTimeframeTrend)

        // Force strong bullish short-term score against BEARISH 1h HTF
        val counterTrendLong = signal.copy(score = 50, hasConflict = false)

        // CONSERVATIVE strictly blocks counter-trend 1h
        val conEval = SimBotEngine.evaluateSetupWithReason(
            signal = counterTrendLong,
            profile = SimBotRiskProfile.CONSERVATIVE,
            activeTrades = emptyList(),
            lastClosedAtMillis = null,
            nowMillis = counterTrendLong.timestampMillis
        )
        assertNull(conEval.setup)
        assertEquals(SimSetupSkipReason.CONFLICT_DETECTED, conEval.skipReason)

        // ADVANCED rejects below minScore (29); single -25% HTF headwind lives in TradingConfluenceCalculator
        val advBelowMin = SimBotEngine.evaluateSetupWithReason(
            signal = counterTrendLong.copy(score = 29),
            profile = SimBotRiskProfile.ADVANCED,
            activeTrades = emptyList(),
            lastClosedAtMillis = null,
            nowMillis = counterTrendLong.timestampMillis
        )
        assertNull(advBelowMin.setup)
        assertEquals(SimSetupSkipReason.SCORE_BELOW_MIN, advBelowMin.skipReason)

        // Even at score = 50 (conflict-free), counter-trend 1h MUST NEVER promote to MARKET_MOMENTUM
        val advStrongCounter = SimBotEngine.selectEligibleSetup(
            signal = counterTrendLong,
            profile = SimBotRiskProfile.ADVANCED,
            activeTrades = emptyList(),
            lastClosedAtMillis = null,
            nowMillis = counterTrendLong.timestampMillis
        )
        if (advStrongCounter != null) {
            assertFalse(
                "Counter-trend 1h must never promote to MARKET_MOMENTUM",
                advStrongCounter.style == SimBotEngine.STYLE_MARKET_MOMENTUM
            )
        }
    }

    @Test
    fun `E2E OVEREXTENDED_BUY blocks MARKET_MOMENTUM and SPOOFING_RISK blocks all profiles`() {
        // 1. Overextended rally -> TradingConfluenceSetupBuilder emits real OVEREXTENDED_BUY
        val overextendedSeries = buildOverextendedRally15m()
        val overextendedSignal = computeRealSignal(
            series = overextendedSeries,
            orderBook = bullishOrderBook(overextendedSeries.spot),
            tradeFlow = bullishTradeFlow(strong = true)
        )
        assertTrue(
            "Parabolic rally must emit OVEREXTENDED_BUY, got ${overextendedSignal.smartAlerts}",
            "OVEREXTENDED_BUY" in overextendedSignal.smartAlerts
        )
        val overextendedChoice = SimBotEngine.selectEligibleSetup(
            signal = overextendedSignal,
            profile = SimBotRiskProfile.ADVANCED,
            activeTrades = emptyList(),
            lastClosedAtMillis = null,
            nowMillis = overextendedSignal.timestampMillis
        )
        assertTrue(
            "OVEREXTENDED_BUY must never promote to MARKET_MOMENTUM",
            overextendedChoice == null || overextendedChoice.style != SimBotEngine.STYLE_MARKET_MOMENTUM
        )

        // 2. Spoofing trap -> bullish bid wall + aggressive whale selling CVD emits real SPOOFING_RISK
        val trendSeries = buildHealthyUptrend15m()
        val spoofingSignal = computeRealSignal(
            series = trendSeries,
            orderBook = bullishOrderBook(trendSeries.spot, bidDominance = 78),
            tradeFlow = spoofingWhaleDumpFlow()
        )
        assertTrue(
            "Bid book + whale dump must emit SPOOFING_RISK, got ${spoofingSignal.smartAlerts}",
            "SPOOFING_RISK" in spoofingSignal.smartAlerts
        )
        SimBotRiskProfile.entries.forEach { profile ->
            val eval = SimBotEngine.evaluateSetupWithReason(
                signal = spoofingSignal.copy(score = 50, hasConflict = false),
                profile = profile,
                activeTrades = emptyList(),
                lastClosedAtMillis = null,
                nowMillis = spoofingSignal.timestampMillis
            )
            assertNull("Profile $profile must block SPOOFING_RISK", eval.setup)
            assertEquals(SimSetupSkipReason.BLOCKED_SMART_ALERT, eval.skipReason)
        }
    }

    @Test
    fun `E2E full pullback lifecycle preserves M1-M10 invariants accounting accuracy and JSON telemetry`() = runBlocking {
        val series = buildHealthyUptrend15m()
        val baseSignal = computeRealSignal(
            series = series,
            orderBook = bullishOrderBook(series.spot),
            tradeFlow = bullishTradeFlow(strong = false)
        )
        // Keep score = 32 so ADVANCED arms CONSERVATIVE_PULLBACK (below 35 market floor)
        val armSignal = baseSignal.copy(score = 32)
        val repo = InMemorySimBotRepository()
        val manager = SimBotSessionManager(repo)
        manager.activateBot(initialEquityUsd = 1_000.0, profile = SimBotRiskProfile.ADVANCED)

        // 1. Arm pullback order and verify M10 45m expiration + 0.10% spot buffer
        manager.onSignalAndPriceUpdate(armSignal)
        assertEquals(1, repo.trades.size)
        val armed = repo.trades.single()
        assertEquals(SimTradeStatus.ARMED, armed.status)
        assertEquals(SimBotEngine.STYLE_CONSERVATIVE_PULLBACK, armed.setupStyle)
        assertEquals(45L * 60_000L, armed.expiresAtMillis - armed.createdAtMillis)
        assertTrue(armed.entryHigh <= armSignal.currentPriceUsd * 0.99901)

        // 2. Delayed fill (+5m) with mild score dip to 26 (within M10 5-pt hysteresis: >= 25) -> fills OPEN
        val fillTs = armSignal.timestampMillis + 5L * 60_000L
        val fillPrice = armed.entryHigh
        manager.onSignalAndPriceUpdate(
            armSignal.copy(
                currentPriceUsd = fillPrice,
                score = 26,
                timestampMillis = fillTs
            )
        )
        val opened = repo.trades.single()
        assertEquals(SimTradeStatus.OPEN, opened.status)
        assertEquals(fillPrice, opened.avgEntryPrice, 0.0001)

        // 3. M3 pre-TP1 MFE profit lock at +0.90% moves SL to fee-safe positive BE (> avgEntryPrice)
        val mfeLockPrice = opened.avgEntryPrice * 1.009
        if (mfeLockPrice < opened.target1Price) {
            manager.onSignalAndPriceUpdate(
                armSignal.copy(
                    currentPriceUsd = mfeLockPrice,
                    score = 34,
                    timestampMillis = fillTs + 60_000L
                )
            )
            val locked = repo.trades.single()
            assertEquals(SimTradeStatus.OPEN, locked.status)
            assertTrue(
                "M3/M4 invariant: SL (${locked.currentStopLossPrice}) must move above entry (${locked.avgEntryPrice})",
                locked.currentStopLossPrice > locked.avgEntryPrice
            )
        }

        // 4. Hit TP1 -> PARTIAL_TP1 with remaining 35% protected at fee-safe BE
        val tp1Ts = fillTs + 120_000L
        manager.onSignalAndPriceUpdate(
            armSignal.copy(
                currentPriceUsd = opened.target1Price * 1.0002,
                score = 40,
                timestampMillis = tp1Ts
            )
        )
        val partial = repo.trades.single()
        assertEquals(SimTradeStatus.PARTIAL_TP1, partial.status)
        assertTrue(partial.tp1Hit)
        assertTrue(partial.currentStopLossPrice > partial.avgEntryPrice)

        // 5. Hit TP2 -> CLOSED with positive net PnL and exact account equity conservation
        val tp2Ts = fillTs + 240_000L
        manager.onSignalAndPriceUpdate(
            armSignal.copy(
                currentPriceUsd = partial.target2Price * 1.0002,
                score = 42,
                timestampMillis = tp2Ts
            )
        )
        val closed = repo.trades.single()
        assertEquals(SimTradeStatus.CLOSED, closed.status)
        assertEquals(SimTradeCloseReason.TP2, closed.closeReason)
        assertTrue("Closed TP2 trade must have positive net PnL", closed.realizedPnlUsd > 0.0)

        val finalAccount = repo.accountFlow.value!!
        assertEquals(0.0, finalAccount.reservedMarginUsd, 0.0001)
        assertEquals(
            finalAccount.initialEquityUsd + finalAccount.realizedPnlUsd,
            finalAccount.totalRealizedEquityUsd,
            0.01
        )

        // 6. Verify calibration report JSON exports style, regime, and reason accurately
        val report = SimCalibrationReportBuilder.build(repo.trades, finalAccount.initialEquityUsd)
        val json = SimCalibrationReportBuilder.exportJson(report)
        assertTrue(json.contains("\"style\":\"CONSERVATIVE_PULLBACK\""))
        assertTrue(json.contains("\"regime\":\"TRENDING_UP\""))
        assertTrue(json.contains("\"reason\":\"TP2\""))
        assertTrue(json.contains("\"hadAppPause\":false"))
    }

    @Test
    fun `E2E post-SL cooldown M2 blocks re-entry for 15m on ADVANCED across real pipeline`() = runBlocking {
        val series = buildHealthyUptrend15m()
        val rawSignal = computeRealSignal(
            series = series,
            orderBook = bullishOrderBook(series.spot),
            tradeFlow = bullishTradeFlow(strong = true)
        )
        // Ensure strong TRENDING_UP conviction (>= 42 M12 threshold) so Tick 1 opens MARKET_MOMENTUM immediately
        val signal = rawSignal.copy(score = maxOf(rawSignal.score, 46))
        val repo = InMemorySimBotRepository()
        val manager = SimBotSessionManager(repo)
        manager.activateBot(initialEquityUsd = 1_000.0, profile = SimBotRiskProfile.ADVANCED)

        // Tick 1: opens MARKET_MOMENTUM immediately
        manager.onSignalAndPriceUpdate(signal)
        val openTrade = repo.trades.single()
        assertEquals(SimTradeStatus.OPEN, openTrade.status)

        // Tick 2: hits Stop Loss -> SL_FULL
        val slTs = signal.timestampMillis + 60_000L
        manager.onSignalAndPriceUpdate(
            signal.copy(
                currentPriceUsd = openTrade.initialStopLossPrice * 0.999,
                timestampMillis = slTs
            )
        )
        assertEquals(SimTradeStatus.CLOSED, repo.trades.single().status)
        assertEquals(SimTradeCloseReason.SL_FULL, repo.trades.single().closeReason)

        // Tick 3 (+5m < 15m SL cooldown): strong real signal MUST be blocked
        manager.onSignalAndPriceUpdate(signal.copy(timestampMillis = slTs + 5L * 60_000L))
        assertEquals("M2 invariant: must not re-enter during 15m post-SL cooldown", 1, repo.trades.size)

        // Tick 4 (+16m > 15m SL cooldown): eligible real signal can enter again
        manager.onSignalAndPriceUpdate(signal.copy(timestampMillis = slTs + 16L * 60_000L))
        assertEquals("Should allow fresh entry after 15m post-SL cooldown", 2, repo.trades.size)
        assertEquals(SimTradeStatus.OPEN, repo.trades.last().status)
    }

    @Test
    fun `E2E M12-M14 enforces wide-stop fallback correlated coin cap and positive DEFENSIVE_BE without SL cooldown`() = runBlocking {
        val series = buildHealthyUptrend15m()

        // 1. M13 E2E: High-volatility altcoin uptrend (ATR ~1.25%) produces structural stop > 1.80% from spot ->
        //    must NOT chase at market; falls back to ARMED CONSERVATIVE_PULLBACK
        val volatileSeries = buildVolatileUptrend15m()
        val wideSignal = computeRealSignal(
            series = volatileSeries,
            orderBook = bullishOrderBook(volatileSeries.spot, bidWallDistanceRatio = 0.005),
            tradeFlow = bullishTradeFlow(strong = true)
        ).copy(score = 48)
        val wideRepo = InMemorySimBotRepository()
        val wideManager = SimBotSessionManager(wideRepo)
        wideManager.activateBot(initialEquityUsd = 1_000.0, profile = SimBotRiskProfile.ADVANCED)
        wideManager.onSignalAndPriceUpdate(wideSignal)
        assertEquals(SimTradeStatus.ARMED, wideRepo.trades.single().status)
        assertEquals(SimBotEngine.STYLE_CONSERVATIVE_PULLBACK, wideRepo.trades.single().setupStyle)

        // 2. M12 + M14 E2E: Tight support opens MARKET_MOMENTUM, caps 3rd correlated LONG coin,
        //    and profit-lock BE closes as DEFENSIVE_BE (> $0) without triggering 15m SL cooldown
        val tightSignal = computeRealSignal(
            series = series,
            orderBook = bullishOrderBook(series.spot, bidWallDistanceRatio = 0.005),
            tradeFlow = bullishTradeFlow(strong = true)
        ).copy(score = 48)
        val repo = InMemorySimBotRepository()
        val manager = SimBotSessionManager(repo)
        manager.activateBot(initialEquityUsd = 1_000.0, profile = SimBotRiskProfile.ADVANCED)

        // Coin 1 (BTC) & Coin 2 (ETH) open LONG -> allowed (maxSameDirectionCoins = 2)
        manager.onSignalAndPriceUpdate(tightSignal)
        manager.onSignalAndPriceUpdate(tightSignal.copy(coinId = "ethereum", coinSymbol = "ETH", coinName = "Ethereum"))
        assertEquals(2, repo.trades.size)

        // Coin 3 (SOL) LONG while BTC & ETH LONG are active -> blocked by M12 correlated direction cap
        manager.onSignalAndPriceUpdate(tightSignal.copy(coinId = "solana", coinSymbol = "SOL", coinName = "Solana"))
        assertEquals("M12 must block 3rd simultaneous LONG coin", 2, repo.trades.size)

        // BTC runs +1.0% MFE -> profit-lock moves SL to friction-safe BE; reversal closes DEFENSIVE_BE with net PnL > 0
        val btcTrade = repo.trades.first { it.coinId == "bitcoin" }
        assertEquals(SimTradeStatus.OPEN, btcTrade.status)
        assertEquals(SimBotEngine.STYLE_MARKET_MOMENTUM, btcTrade.setupStyle)
        val lockTs = tightSignal.timestampMillis + 60_000L
        manager.onSignalAndPriceUpdate(
            tightSignal.copy(
                currentPriceUsd = btcTrade.avgEntryPrice * 1.010,
                timestampMillis = lockTs
            )
        )
        val lockedBtc = repo.trades.first { it.id == btcTrade.id }
        assertTrue(lockedBtc.currentStopLossPrice > lockedBtc.avgEntryPrice)

        val beTs = lockTs + 60_000L
        manager.onSignalAndPriceUpdate(
            tightSignal.copy(
                currentPriceUsd = lockedBtc.currentStopLossPrice * 0.9997,
                timestampMillis = beTs
            )
        )
        val closedBtc = repo.trades.first { it.id == btcTrade.id }
        assertEquals(SimTradeStatus.CLOSED, closedBtc.status)
        assertEquals(SimTradeCloseReason.DEFENSIVE_BE, closedBtc.closeReason)
        assertTrue("M14 E2E DEFENSIVE_BE must be net profitable, got ${closedBtc.realizedPnlUsd}", closedBtc.realizedPnlUsd > 0.0)

        // After normal 3m cooldown (+4m < 15m SL cooldown), BTC can re-enter because DEFENSIVE_BE is NOT SL_FULL
        manager.onSignalAndPriceUpdate(tightSignal.copy(timestampMillis = beTs + 4L * 60_000L))
        assertEquals("DEFENSIVE_BE must use standard 3m cooldown, not 15m SL cooldown", 3, repo.trades.size)
    }
}
