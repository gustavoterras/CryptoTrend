package br.com.terras.app.market.hub

import br.com.terras.app.market.analysis.TradingHorizon
import br.com.terras.app.market.model.MarketCandlePoint
import br.com.terras.app.market.model.MarketCoinMetadata
import br.com.terras.app.market.model.MarketCoinStreamState
import br.com.terras.app.market.model.MarketCoinTarget
import br.com.terras.app.market.model.MarketPriceChange
import br.com.terras.app.market.model.MarketSentiment
import br.com.terras.app.market.model.MarketStreamConnectionStatus
import br.com.terras.app.market.model.OrderBookEntryVO
import br.com.terras.app.market.model.OrderBookMultiplier
import br.com.terras.app.market.model.OrderBookSnapshotVO
import br.com.terras.app.market.network.CoinWebSocketService
import br.com.terras.app.market.network.CoinbaseHistoricalCandlesService
import br.com.terras.app.market.network.CoinbaseHistoricalCandlesServiceImpl
import br.com.terras.app.market.network.CoinbaseMarketTradesService
import br.com.terras.app.market.network.CoinbaseOrderBookService
import br.com.terras.app.market.network.LiveCandleTick
import br.com.terras.app.market.network.LiveMarketStreamEvent
import br.com.terras.app.market.network.LivePriceSource
import br.com.terras.app.market.network.LivePriceTick
import br.com.terras.app.market.network.LiveTradeFlowSnapshot
import br.com.terras.app.market.network.MarketCoinMetadataService
import br.com.terras.app.market.network.MarketTradesStreamEvent
import br.com.terras.app.market.network.OrderBookStreamEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class MarketStreamHubTest {

    private class CountingWebSocketService : CoinWebSocketService {
        val activeCollectors = AtomicInteger(0)
        val totalSubscriptions = AtomicInteger(0)
        val events = MutableSharedFlow<LiveMarketStreamEvent>(replay = 1, extraBufferCapacity = 16)

        override fun observeLivePrice(coinId: String, coinSymbol: String): Flow<LivePriceTick> =
            kotlinx.coroutines.flow.emptyFlow()

        override fun observeLiveMarketStream(
            coinId: String,
            coinSymbol: String
        ): Flow<LiveMarketStreamEvent> = events
            .onStart {
                totalSubscriptions.incrementAndGet()
                activeCollectors.incrementAndGet()
            }
            .onCompletion {
                activeCollectors.decrementAndGet()
            }
    }

    private class CountingOrderBookService : CoinbaseOrderBookService {
        val activeCollectors = AtomicInteger(0)
        val totalSubscriptions = AtomicInteger(0)
        val events = MutableSharedFlow<OrderBookStreamEvent>(replay = 1, extraBufferCapacity = 16)

        override suspend fun isPairAvailable(coinSymbol: String): Boolean = true

        override fun observeOrderBook(
            coinSymbol: String,
            multiplier: StateFlow<OrderBookMultiplier>
        ): Flow<OrderBookStreamEvent> = events
            .onStart {
                totalSubscriptions.incrementAndGet()
                activeCollectors.incrementAndGet()
            }
            .onCompletion {
                activeCollectors.decrementAndGet()
            }
    }

    private class CountingMarketTradesService : CoinbaseMarketTradesService {
        val activeCollectors = AtomicInteger(0)
        val totalSubscriptions = AtomicInteger(0)
        val events = MutableSharedFlow<MarketTradesStreamEvent>(replay = 1, extraBufferCapacity = 16)

        override fun observeMarketTrades(coinSymbol: String): Flow<MarketTradesStreamEvent> = events
            .onStart {
                totalSubscriptions.incrementAndGet()
                activeCollectors.incrementAndGet()
            }
            .onCompletion {
                activeCollectors.decrementAndGet()
            }
    }

    private class FakeHistoricalCandlesService(
        private val candles: List<MarketCandlePoint>
    ) : CoinbaseHistoricalCandlesService {
        val requestedDaysValues = mutableListOf<Int>()

        override suspend fun fetchCandles(
            coinSymbol: String,
            daysValue: Int,
            forceRefresh: Boolean
        ): List<MarketCandlePoint> {
            synchronized(requestedDaysValues) { requestedDaysValues.add(daysValue) }
            return candles
        }
    }

    private class FakeMetadataService(
        private var metadata: MarketCoinMetadata
    ) : MarketCoinMetadataService {
        override suspend fun getCoinMetadata(coinId: String, forceRefresh: Boolean): MarketCoinMetadata = metadata
        override fun seedMetadata(metadata: MarketCoinMetadata) {
            this.metadata = metadata
        }
    }

    private fun sampleCandles(
        count: Int = 36,
        startPrice: Double = 90_000.0,
        intervalMs: Long = MarketStreamHubImpl.CONFLUENCE_BUCKET_MS
    ): List<MarketCandlePoint> {
        val baseTs = 1_764_150_300_000L // aligned to 15m boundary
        return List(count) { idx ->
            val close = startPrice + idx * 120.0
            MarketCandlePoint(
                timestampMillis = baseTs + idx * intervalMs,
                open = close - 50.0,
                high = close + 80.0,
                low = close - 90.0,
                close = close,
                volume = if (idx == count - 1) 4_000.0 else 1_000.0
            )
        }
    }

    @Test
    fun `multiple subscribers share one upstream session and tear down cleanly when all cancel`() = runBlocking {
        val ws = CountingWebSocketService()
        val ob = CountingOrderBookService()
        val trades = CountingMarketTradesService()
        val metadata = MarketCoinMetadata(
            coinId = "bitcoin",
            symbol = "BTC",
            name = "Bitcoin",
            spotPriceUsd = 94_000.0,
            priceChanges = listOf(MarketPriceChange("1D", "+4.5%", 4.5)),
            sentiment = MarketSentiment(upPercentage = 78.0, downPercentage = 22.0)
        )
        val candlesService = FakeHistoricalCandlesService(sampleCandles())
        val hubScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val hub = MarketStreamHubImpl(
            coinWebSocketService = ws,
            orderBookService = ob,
            marketTradesService = trades,
            historicalCandlesService = candlesService,
            metadataService = FakeMetadataService(metadata)
        ).apply {
            this.hubScope = hubScope
            this.sessionTeardownGraceMs = 50L
            this.candleRefreshIntervalMs = 60_000L
            this.whaleRefreshIntervalMs = 60_000L
        }

        val target = MarketCoinTarget(coinId = "bitcoin", symbol = "BTC", name = "Bitcoin")
        var latestSub1: MarketCoinStreamState? = null
        var latestSub2: MarketCoinStreamState? = null

        val job1 = launch {
            hub.observeCoinStream(target, TradingHorizon.SHORT_TERM, includeFullPillars = true)
                .collect { latestSub1 = it }
        }
        val job2 = launch {
            hub.observeCoinStream(target, TradingHorizon.SHORT_TERM, includeFullPillars = true)
                .collect { latestSub2 = it }
        }

        var waitedMs = 0L
        while (waitedMs < 1_000L && (ws.totalSubscriptions.get() < 1 || ob.totalSubscriptions.get() < 1 || trades.totalSubscriptions.get() < 1)) {
            delay(20L)
            waitedMs += 20L
        }

        // Single upstream subscription shared across both consumers
        assertEquals(setOf("bitcoin"), hub.activeMonitoredCoinIds.value)
        assertEquals(1, ws.totalSubscriptions.get())
        assertEquals(1, ob.totalSubscriptions.get())
        assertEquals(1, trades.totalSubscriptions.get())

        // Emit live market events across price, order book, and executed flow
        ws.events.emit(LiveMarketStreamEvent.Connected(coinId = "bitcoin"))
        ws.events.emit(
            LiveMarketStreamEvent.PriceTick(
                LivePriceTick(
                    coinId = "bitcoin",
                    vsCurrency = "usd",
                    price = 94_500.0,
                    timestampMillis = 1_764_170_000_000L,
                    source = LivePriceSource.WEBSOCKET
                )
            )
        )
        ob.events.emit(
            OrderBookStreamEvent.Snapshot(
                OrderBookSnapshotVO(
                    pairSymbol = "BTC-USD",
                    bids = listOf(
                        OrderBookEntryVO(94_490.0, "$94,490", 12.0, "12", 12.0, 1f)
                    ),
                    asks = listOf(
                        OrderBookEntryVO(94_510.0, "$94,510", 4.0, "4", 4.0, 0.33f)
                    ),
                    spreadAbsolute = 20.0,
                    spreadAbsoluteFormatted = "$20.00",
                    spreadPercentageFormatted = "0.02%",
                    isLive = true
                )
            )
        )
        trades.events.emit(
            MarketTradesStreamEvent.Snapshot(
                LiveTradeFlowSnapshot(
                    cvdUsd = 180_000.0,
                    buyVolumeUsd = 260_000.0,
                    sellVolumeUsd = 80_000.0,
                    buyPressureRatio = 0.76f,
                    whaleBuyCount = 4,
                    whaleSellCount = 1,
                    whaleThresholdUsd = 25_000.0,
                    totalTradesInWindow = 42,
                    whaleCvdUsd = 140_000.0,
                    retailCvdUsd = 40_000.0,
                    tradesPerMinute = 18,
                    isConnected = true
                )
            )
        )

        delay(150L)

        assertNotNull(latestSub1)
        assertNotNull(latestSub2)
        assertEquals(94_500.0, latestSub1!!.spotPriceUsd, 0.01)
        assertEquals(94_500.0, latestSub2!!.spotPriceUsd, 0.01)
        assertEquals(MarketStreamConnectionStatus.CONNECTED, latestSub1!!.connectionStatus)
        assertNotNull(latestSub1!!.confluenceResult)
        assertTrue(latestSub1!!.confluenceResult!!.activePillarCount >= 3)

        // Cancel first subscriber -> upstream MUST stay alive for second subscriber
        job1.cancel()
        delay(120L)
        assertEquals(setOf("bitcoin"), hub.activeMonitoredCoinIds.value)
        assertEquals(1, ws.activeCollectors.get())

        // Cancel second subscriber -> after teardown grace, all upstream streams stop
        job2.cancel()
        delay(180L)
        assertTrue(hub.activeMonitoredCoinIds.value.isEmpty())
        assertEquals(0, ws.activeCollectors.get())
        assertEquals(0, ob.activeCollectors.get())
        assertEquals(0, trades.activeCollectors.get())
        assertTrue(
            candlesService.requestedDaysValues.all {
                it == CoinbaseHistoricalCandlesServiceImpl.TIMEFRAME_CONFLUENCE_15M
            }
        )

        hubScope.cancel()
    }

    @Test
    fun `confluence request spec resolves to pure 15m granularity under Coinbase candle cap`() {
        val spec = CoinbaseHistoricalCandlesServiceImpl.resolveRequestSpec(
            CoinbaseHistoricalCandlesServiceImpl.TIMEFRAME_CONFLUENCE_15M
        )
        assertNotNull(spec)
        assertEquals(900, spec!!.granularitySeconds)
        val candleCount = spec.lookbackMs / (spec.granularitySeconds * 1_000L)
        assertEquals(240L, candleCount)
    }

    @Test
    fun `seedChartCandles ignores 1D and 5m series and accepts 15m series`() = runBlocking {
        val hubScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val hub = MarketStreamHubImpl().apply {
            this.hubScope = hubScope
            this.sessionTeardownGraceMs = 0L
        }
        val dailyCandles = sampleCandles(count = 12, intervalMs = 86_400_000L)
        val fiveMinCandles = sampleCandles(count = 12, intervalMs = 300_000L)
        val fifteenMinCandles = sampleCandles(count = 12, intervalMs = 900_000L)

        assertEquals(false, MarketStreamHubImpl.isFifteenMinuteCandleSeries(dailyCandles))
        assertEquals(false, MarketStreamHubImpl.isFifteenMinuteCandleSeries(fiveMinCandles))
        assertEquals(true, MarketStreamHubImpl.isFifteenMinuteCandleSeries(fifteenMinCandles))

        hub.seedChartCandles("bitcoin", dailyCandles)
        val target = MarketCoinTarget(coinId = "bitcoin", symbol = "BTC", name = "Bitcoin")
        var observed: MarketCoinStreamState? = null
        val job = launch {
            hub.observeCoinStream(target, TradingHorizon.SHORT_TERM, includeFullPillars = false)
                .collect { observed = it }
        }
        delay(60L)
        assertTrue(observed?.candles.isNullOrEmpty())

        hub.seedChartCandles("bitcoin", fifteenMinCandles)
        delay(60L)
        assertEquals(12, observed?.candles?.size)

        job.cancel()
        hubScope.cancel()
    }

    @Test
    fun `mergeLiveSubCandles aggregates 5m ticks into 15m buckets without double counting volume`() {
        val bucketStart = 1_764_150_300_000L // exact 15m boundary
        val tick1 = LiveCandleTick(
            coinId = "bitcoin",
            vsCurrency = "usd",
            startTimestampMillis = bucketStart,
            open = 100.0,
            high = 105.0,
            low = 99.0,
            close = 104.0,
            volume = 10.0
        )
        val tick2First = LiveCandleTick(
            coinId = "bitcoin",
            vsCurrency = "usd",
            startTimestampMillis = bucketStart + 300_000L,
            open = 104.0,
            high = 108.0,
            low = 103.0,
            close = 107.0,
            volume = 15.0
        )
        val tick2Updated = tick2First.copy(high = 110.0, close = 109.0, volume = 20.0)
        val tick3 = LiveCandleTick(
            coinId = "bitcoin",
            vsCurrency = "usd",
            startTimestampMillis = bucketStart + 600_000L,
            open = 109.0,
            high = 111.0,
            low = 102.0,
            close = 106.0,
            volume = 12.0
        )

        val merged = MarketStreamHubImpl.mergeLiveSubCandles(
            restCandles = emptyList(),
            liveSubCandles = listOf(tick1, tick2First, tick2Updated, tick3)
        )

        assertEquals(1, merged.size)
        val bar = merged.first()
        assertEquals(bucketStart, bar.timestampMillis)
        assertEquals(100.0, bar.open!!, 0.001)
        assertEquals(111.0, bar.high!!, 0.001)
        assertEquals(99.0, bar.low!!, 0.001)
        assertEquals(106.0, bar.close, 0.001)
        // Volume = tick1(10) + tick2Updated(20) + tick3(12) = 42 (not 57)
        assertEquals(42.0, bar.volume!!, 0.001)
    }

    @Test
    fun `applyPriceTickToCandles buckets new bars on 15m boundaries`() {
        val base = sampleCandles(count = 2, startPrice = 100.0)
        val lastTs = base.last().timestampMillis
        val withinSame15m = MarketStreamHubImpl.applyPriceTickToCandles(
            candles = base,
            price = 300.0,
            timestampMillis = lastTs + 600_000L // +10m, still same 15m bucket
        )
        assertEquals(2, withinSame15m.size)
        assertEquals(300.0, withinSame15m.last().close, 0.001)

        val next15m = MarketStreamHubImpl.applyPriceTickToCandles(
            candles = withinSame15m,
            price = 305.0,
            timestampMillis = lastTs + 900_000L // +15m, new bucket
        )
        assertEquals(3, next15m.size)
        assertEquals(lastTs + 900_000L, next15m.last().timestampMillis)
        assertEquals(305.0, next15m.last().close, 0.001)
    }
}
