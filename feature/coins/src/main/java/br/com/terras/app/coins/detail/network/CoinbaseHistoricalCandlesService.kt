package br.com.terras.app.coins.detail.network

import br.com.terras.app.coinbase.di.CoinbaseProductsUrl
import br.com.terras.app.coinbase.products.CoinbaseProductsService
import br.com.terras.app.coinbase.products.NoOpCoinbaseProductsService
import br.com.terras.app.coins.detail.domain.model.CoinChartDetailVO
import br.com.terras.app.coins.detail.domain.model.DataPoint
import br.com.terras.app.coins.detail.presentation.DaysOfChart
import br.com.terras.app.common.formatLivePrice
import br.com.terras.app.common.toChartAxisTime
import br.com.terras.app.common.toChartDay
import br.com.terras.app.common.toChartHour
import br.com.terras.app.common.toFormatDate
import br.com.terras.app.cryptotrend.data.coinbase.BuildConfig as CoinbaseBuildConfig
import br.com.terras.app.network.di.DefaultHttpClient
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.time.Instant
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Fetches authentic historical OHLCV candles from Coinbase Exchange's public REST API
 * (`GET /products/{SYMBOL}-USD/candles`) so candlestick timeframes (especially `1h`) render
 * true open/high/low/close wicks and volume aligned to exact exchange clock boundaries.
 */
interface CoinbaseHistoricalCandlesService {
    suspend fun fetchCandles(
        coinSymbol: String,
        daysValue: Int,
        forceRefresh: Boolean = false
    ): CoinChartDetailVO?
}

object NoOpCoinbaseHistoricalCandlesService : CoinbaseHistoricalCandlesService {
    override suspend fun fetchCandles(
        coinSymbol: String,
        daysValue: Int,
        forceRefresh: Boolean
    ): CoinChartDetailVO? = null
}

@Singleton
class CoinbaseHistoricalCandlesServiceImpl @Inject constructor(
    @DefaultHttpClient private val client: HttpClient,
    private val json: Json,
    private val productsService: CoinbaseProductsService = NoOpCoinbaseProductsService,
    @CoinbaseProductsUrl private val productsUrl: String = CoinbaseBuildConfig.BASE_REST_PRODUCTS_URL
) : CoinbaseHistoricalCandlesService {

    private data class CachedChart(
        val fetchedAtMillis: Long,
        val chart: CoinChartDetailVO
    )

    private val cache = ConcurrentHashMap<Pair<String, Int>, CachedChart>()

    override suspend fun fetchCandles(
        coinSymbol: String,
        daysValue: Int,
        forceRefresh: Boolean
    ): CoinChartDetailVO? {
        val cleanSymbol = coinSymbol.trim().uppercase(Locale.US)
        if (cleanSymbol.isEmpty() || cleanSymbol == QUOTE_USD) return null

        val spec = resolveRequestSpec(daysValue) ?: return null
        val cacheKey = cleanSymbol to daysValue
        val nowMillis = System.currentTimeMillis()
        if (!forceRefresh) {
            cache[cacheKey]?.let { entry ->
                if (nowMillis - entry.fetchedAtMillis < spec.cacheTtlMs) {
                    return entry.chart
                }
            }
        }

        if (!productsService.isUsdPairAvailable(cleanSymbol)) return null

        val endMillis = nowMillis
        val startMillis = (endMillis - spec.lookbackMs).coerceAtLeast(0L)
        val cleanBase = productsUrl.trimEnd('/')
        val productId = "$cleanSymbol-$QUOTE_USD"

        return try {
            val response = client.get("$cleanBase/$productId/candles") {
                parameter("granularity", spec.granularitySeconds)
                parameter("start", Instant.ofEpochMilli(startMillis).toString())
                parameter("end", Instant.ofEpochMilli(endMillis).toString())
            }
            if (!response.status.isSuccess()) return null
            val rawBody = response.bodyAsText()
            val parsed = parseCoinbaseCandlesJson(
                rawJson = rawBody,
                daysValue = daysValue,
                json = json
            )
            if (parsed == null || parsed.chartData.size < MIN_VALID_CANDLES) {
                return null
            }
            cache[cacheKey] = CachedChart(fetchedAtMillis = nowMillis, chart = parsed)
            parsed
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            null
        }
    }

    internal data class CandleRequestSpec(
        val granularitySeconds: Int,
        val lookbackMs: Long,
        val cacheTtlMs: Long
    )

    companion object {
        private const val QUOTE_USD = "USD"
        private const val MIN_VALID_CANDLES = 8
        private const val HOUR_MS = 3_600_000L
        private const val DAY_MS = 24L * HOUR_MS

        /**
         * Maps each [DaysOfChart] option to a supported Coinbase Exchange granularity
         * (`60`, `300`, `900`, `3600`, `21600`, `86400`) while staying well below the
         * Exchange API's 300-candles-per-request limit.
         */
        internal fun resolveRequestSpec(daysValue: Int): CandleRequestSpec? {
            return when (DaysOfChart.fromValue(daysValue)) {
                DaysOfChart.MINUTES_15 -> CandleRequestSpec(
                    granularitySeconds = 300,
                    lookbackMs = 12L * HOUR_MS + 30L * 60_000L,
                    cacheTtlMs = 30_000L
                )
                DaysOfChart.MINUTES_30 -> CandleRequestSpec(
                    granularitySeconds = 300,
                    lookbackMs = 18L * HOUR_MS + 30L * 60_000L,
                    cacheTtlMs = 30_000L
                )
                DaysOfChart.HOUR_1 -> CandleRequestSpec(
                    granularitySeconds = 3600,
                    lookbackMs = 50L * HOUR_MS,
                    cacheTtlMs = 45_000L
                )
                DaysOfChart.HOUR_2 -> CandleRequestSpec(
                    granularitySeconds = 3600,
                    lookbackMs = 100L * HOUR_MS,
                    cacheTtlMs = 60_000L
                )
                DaysOfChart.HOUR_4, DaysOfChart.WEEK -> CandleRequestSpec(
                    granularitySeconds = 3600,
                    lookbackMs = 172L * HOUR_MS,
                    cacheTtlMs = 60_000L
                )
                DaysOfChart.HOUR_12 -> CandleRequestSpec(
                    granularitySeconds = 21600,
                    lookbackMs = 14L * DAY_MS + 12L * HOUR_MS,
                    cacheTtlMs = 2 * 60_000L
                )
                DaysOfChart.DAY, DaysOfChart.MONTH -> CandleRequestSpec(
                    granularitySeconds = 86400,
                    lookbackMs = 31L * DAY_MS,
                    cacheTtlMs = 5 * 60_000L
                )
                DaysOfChart.TREE_MONTHS -> CandleRequestSpec(
                    granularitySeconds = 86400,
                    lookbackMs = 92L * DAY_MS,
                    cacheTtlMs = 10 * 60_000L
                )
                DaysOfChart.YEAR, null -> null
            }
        }

        /**
         * Parses Coinbase Exchange `/candles` JSON array (`[[time_sec, low, high, open, close, volume], ...]`)
         * into chronologically sorted [CoinChartDetailVO] with authentic OHLCV values.
         */
        internal fun parseCoinbaseCandlesJson(
            rawJson: String,
            daysValue: Int,
            json: Json = Json { ignoreUnknownKeys = true; isLenient = true }
        ): CoinChartDetailVO? {
            val root = runCatching { json.parseToJsonElement(rawJson).jsonArray }.getOrNull()
                ?: return null
            if (root.isEmpty()) return null

            data class RawCandle(
                val timestampMillis: Long,
                val open: Double,
                val high: Double,
                val low: Double,
                val close: Double,
                val volume: Double
            )

            val rawCandles = ArrayList<RawCandle>(root.size)
            for (element in root) {
                val arr = runCatching { element.jsonArray }.getOrNull() ?: continue
                if (arr.size < 6) continue
                val timeSec = arr[0].jsonPrimitive.longOrNull ?: continue
                val low = arr[1].jsonPrimitive.doubleOrNull ?: continue
                val high = arr[2].jsonPrimitive.doubleOrNull ?: continue
                val open = arr[3].jsonPrimitive.doubleOrNull ?: continue
                val close = arr[4].jsonPrimitive.doubleOrNull ?: continue
                val volume = arr[5].jsonPrimitive.doubleOrNull ?: 0.0
                if (timeSec <= 0L ||
                    !open.isFinite() || open <= 0.0 ||
                    !high.isFinite() || high <= 0.0 ||
                    !low.isFinite() || low <= 0.0 ||
                    !close.isFinite() || close <= 0.0
                ) {
                    continue
                }
                val safeHigh = maxOf(high, open, close)
                val safeLow = minOf(low, open, close)
                val safeVolume = volume.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
                rawCandles.add(
                    RawCandle(
                        timestampMillis = timeSec * 1_000L,
                        open = open,
                        high = safeHigh,
                        low = safeLow,
                        close = close,
                        volume = safeVolume
                    )
                )
            }
            if (rawCandles.isEmpty()) return null

            val sorted = rawCandles
                .sortedBy { it.timestampMillis }
                .distinctBy { it.timestampMillis }
            val spanHours = ((sorted.last().timestampMillis - sorted.first().timestampMillis)
                .coerceAtLeast(0L)) / HOUR_MS

            val dataPoints = sorted.map { c ->
                DataPoint(
                    date = c.timestampMillis.toFormatDate(),
                    y = c.close,
                    xLabel = c.timestampMillis.toChartAxisTime(spanHours),
                    yLabel = c.close.formatLivePrice(Locale.US),
                    hourLabel = c.timestampMillis.toChartHour(),
                    dayLabel = c.timestampMillis.toChartDay(),
                    timestampMillis = c.timestampMillis,
                    volume = c.volume,
                    open = c.open,
                    high = c.high,
                    low = c.low
                )
            }
            return DaysOfChart.applyTimeframeWindow(
                chart = CoinChartDetailVO(chartData = dataPoints),
                value = daysValue
            )
        }
    }
}
