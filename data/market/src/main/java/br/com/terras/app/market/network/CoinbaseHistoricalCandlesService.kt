package br.com.terras.app.market.network

import br.com.terras.app.coinbase.di.CoinbaseProductsUrl
import br.com.terras.app.coinbase.products.CoinbaseProductsService
import br.com.terras.app.coinbase.products.NoOpCoinbaseProductsService
import br.com.terras.app.cryptotrend.data.coinbase.BuildConfig as CoinbaseBuildConfig
import br.com.terras.app.market.model.MarketCandlePoint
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
 * (`GET /products/{SYMBOL}-USD/candles`) so candlestick timeframes (especially `1h`)
 * and headless 5-pillar technical analysis get true open/high/low/close wicks and volume
 * aligned to exact exchange clock boundaries.
 */
interface CoinbaseHistoricalCandlesService {
    suspend fun fetchCandles(
        coinSymbol: String,
        daysValue: Int,
        forceRefresh: Boolean = false
    ): List<MarketCandlePoint>?

    /**
     * Fetches older historical OHLCV candles strictly prior to [beforeTimestampMillis]
     * on demand (for indicator warm-up or left-edge chart scroll pagination).
     *
     * Return contract:
     * - Non-empty list: chronologically sorted older candles (`timestampMillis < beforeTimestampMillis`).
     * - Empty list: authoritative end of history (exchange has no older candles or pair unsupported).
     * - `null`: transient network/HTTP failure (caller may retry later).
     */
    suspend fun fetchOlderCandles(
        coinSymbol: String,
        daysValue: Int,
        beforeTimestampMillis: Long,
        requestedRawCandles: Int
    ): List<MarketCandlePoint>? = emptyList()
}

object NoOpCoinbaseHistoricalCandlesService : CoinbaseHistoricalCandlesService {
    override suspend fun fetchCandles(
        coinSymbol: String,
        daysValue: Int,
        forceRefresh: Boolean
    ): List<MarketCandlePoint>? = null

    override suspend fun fetchOlderCandles(
        coinSymbol: String,
        daysValue: Int,
        beforeTimestampMillis: Long,
        requestedRawCandles: Int
    ): List<MarketCandlePoint>? = emptyList()
}

@Singleton
class CoinbaseHistoricalCandlesServiceImpl @Inject constructor(
    @DefaultHttpClient private val client: HttpClient,
    private val json: Json,
    private val productsService: CoinbaseProductsService = NoOpCoinbaseProductsService,
    @CoinbaseProductsUrl private val productsUrl: String = CoinbaseBuildConfig.BASE_REST_PRODUCTS_URL
) : CoinbaseHistoricalCandlesService {

    private data class CachedCandles(
        val fetchedAtMillis: Long,
        val candles: List<MarketCandlePoint>
    )

    private val cache = ConcurrentHashMap<Pair<String, Int>, CachedCandles>()

    override suspend fun fetchCandles(
        coinSymbol: String,
        daysValue: Int,
        forceRefresh: Boolean
    ): List<MarketCandlePoint>? {
        val cleanSymbol = coinSymbol.trim().uppercase(Locale.US)
        if (cleanSymbol.isEmpty() || cleanSymbol == QUOTE_USD) return null

        val spec = resolveRequestSpec(daysValue) ?: return null
        val cacheKey = cleanSymbol to daysValue
        val nowMillis = System.currentTimeMillis()
        if (!forceRefresh) {
            cache[cacheKey]?.let { entry ->
                if (nowMillis - entry.fetchedAtMillis < spec.cacheTtlMs) {
                    return entry.candles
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
                json = json
            )
            if (parsed == null || parsed.size < MIN_VALID_CANDLES) {
                return null
            }
            cache[cacheKey] = CachedCandles(fetchedAtMillis = nowMillis, candles = parsed)
            parsed
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            null
        }
    }

    override suspend fun fetchOlderCandles(
        coinSymbol: String,
        daysValue: Int,
        beforeTimestampMillis: Long,
        requestedRawCandles: Int
    ): List<MarketCandlePoint>? {
        val cleanSymbol = coinSymbol.trim().uppercase(Locale.US)
        if (cleanSymbol.isEmpty() || cleanSymbol == QUOTE_USD || beforeTimestampMillis <= 0L) {
            return emptyList()
        }
        val granularitySeconds = resolveGranularitySeconds(daysValue) ?: return emptyList()
        val safeRequested = requestedRawCandles.coerceIn(1, MAX_TOTAL_OLDER_CANDLES_PER_CALL)
        if (!productsService.isUsdPairAvailable(cleanSymbol)) return emptyList()

        val granularityMs = granularitySeconds.toLong() * 1_000L
        val cleanBase = productsUrl.trimEnd('/')
        val productId = "$cleanSymbol-$QUOTE_USD"

        val accumulated = ArrayList<MarketCandlePoint>(safeRequested)
        var cursorEndMillis = beforeTimestampMillis
        var remaining = safeRequested
        var chunksFetched = 0

        while (remaining > 0 && chunksFetched < MAX_BACKFILL_CHUNKS_PER_CALL && cursorEndMillis > granularityMs) {
            val chunkSize = remaining.coerceAtMost(MAX_CANDLES_PER_REQUEST)
            val chunkStartMillis = (cursorEndMillis - (chunkSize.toLong() + 2L) * granularityMs)
                .coerceAtLeast(0L)
            if (chunkStartMillis >= cursorEndMillis) break

            val chunkResult = try {
                val response = client.get("$cleanBase/$productId/candles") {
                    parameter("granularity", granularitySeconds)
                    parameter("start", Instant.ofEpochMilli(chunkStartMillis).toString())
                    parameter("end", Instant.ofEpochMilli(cursorEndMillis).toString())
                }
                if (!response.status.isSuccess()) {
                    return if (accumulated.isNotEmpty()) {
                        accumulated.sortedBy { it.timestampMillis }.distinctBy { it.timestampMillis }
                    } else {
                        null
                    }
                }
                val rawBody = response.bodyAsText()
                parseCoinbaseCandlesJson(rawJson = rawBody, json = json).orEmpty()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                return if (accumulated.isNotEmpty()) {
                    accumulated.sortedBy { it.timestampMillis }.distinctBy { it.timestampMillis }
                } else {
                    null
                }
            }

            val strictlyOlder = chunkResult.filter {
                it.timestampMillis < cursorEndMillis && it.timestampMillis < beforeTimestampMillis
            }
            if (strictlyOlder.isEmpty()) {
                break
            }

            accumulated.addAll(strictlyOlder)
            val earliestFetchedTs = strictlyOlder.first().timestampMillis
            if (earliestFetchedTs >= cursorEndMillis) break
            cursorEndMillis = earliestFetchedTs
            remaining -= strictlyOlder.size
            chunksFetched++

            // If Coinbase returned significantly fewer candles than requested in this window,
            // we have reached the earliest available listing data for this product.
            if (strictlyOlder.size < (chunkSize / 2).coerceAtLeast(4)) {
                break
            }
        }

        if (accumulated.isEmpty()) return emptyList()
        return accumulated
            .sortedBy { it.timestampMillis }
            .distinctBy { it.timestampMillis }
    }

    data class CandleRequestSpec(
        val granularitySeconds: Int,
        val lookbackMs: Long,
        val cacheTtlMs: Long
    )

    companion object {
        private const val QUOTE_USD = "USD"
        private const val MIN_VALID_CANDLES = 8
        private const val MAX_CANDLES_PER_REQUEST = 280
        private const val MAX_BACKFILL_CHUNKS_PER_CALL = 4
        private const val MAX_TOTAL_OLDER_CANDLES_PER_CALL =
            MAX_CANDLES_PER_REQUEST * MAX_BACKFILL_CHUNKS_PER_CALL
        private const val HOUR_MS = 3_600_000L
        private const val DAY_MS = 24L * HOUR_MS

        // Canonical DaysOfChart values shared across UI and headless market engine
        const val TIMEFRAME_CONFLUENCE_15M = -900
        const val TIMEFRAME_15M = -15
        const val TIMEFRAME_30M = -30
        const val TIMEFRAME_1H = -60
        const val TIMEFRAME_2H = -120
        const val TIMEFRAME_4H = -240
        const val TIMEFRAME_12H = -720
        const val TIMEFRAME_1D = 1
        const val TIMEFRAME_7D = 7
        const val TIMEFRAME_30D = 30
        const val TIMEFRAME_90D = 90
        const val TIMEFRAME_1Y = 365

        fun resolveGranularitySeconds(daysValue: Int): Int? {
            return resolveRequestSpec(daysValue)?.granularitySeconds
                ?: if (daysValue == TIMEFRAME_1Y) 86400 else null
        }

        /**
         * Maps each chart timeframe code to a supported Coinbase Exchange granularity
         * (`60`, `300`, `900`, `3600`, `21600`, `86400`) while staying well below the
         * Exchange API's 300-candles-per-request limit.
         */
        fun resolveRequestSpec(daysValue: Int): CandleRequestSpec? {
            return when (daysValue) {
                TIMEFRAME_CONFLUENCE_15M -> CandleRequestSpec(
                    granularitySeconds = 900,
                    lookbackMs = 60L * HOUR_MS,
                    cacheTtlMs = 60_000L
                )
                TIMEFRAME_15M -> CandleRequestSpec(
                    granularitySeconds = 300,
                    lookbackMs = 12L * HOUR_MS + 30L * 60_000L,
                    cacheTtlMs = 30_000L
                )
                TIMEFRAME_30M -> CandleRequestSpec(
                    granularitySeconds = 300,
                    lookbackMs = 18L * HOUR_MS + 30L * 60_000L,
                    cacheTtlMs = 30_000L
                )
                TIMEFRAME_1H -> CandleRequestSpec(
                    granularitySeconds = 3600,
                    lookbackMs = 50L * HOUR_MS,
                    cacheTtlMs = 45_000L
                )
                TIMEFRAME_2H -> CandleRequestSpec(
                    granularitySeconds = 3600,
                    lookbackMs = 100L * HOUR_MS,
                    cacheTtlMs = 60_000L
                )
                TIMEFRAME_4H, TIMEFRAME_7D -> CandleRequestSpec(
                    granularitySeconds = 3600,
                    lookbackMs = 172L * HOUR_MS,
                    cacheTtlMs = 60_000L
                )
                TIMEFRAME_12H -> CandleRequestSpec(
                    granularitySeconds = 21600,
                    lookbackMs = 14L * DAY_MS + 12L * HOUR_MS,
                    cacheTtlMs = 2 * 60_000L
                )
                TIMEFRAME_1D, TIMEFRAME_30D -> CandleRequestSpec(
                    granularitySeconds = 86400,
                    lookbackMs = 31L * DAY_MS,
                    cacheTtlMs = 5 * 60_000L
                )
                TIMEFRAME_90D -> CandleRequestSpec(
                    granularitySeconds = 86400,
                    lookbackMs = 92L * DAY_MS,
                    cacheTtlMs = 10 * 60_000L
                )
                else -> null
            }
        }

        /**
         * Parses Coinbase Exchange `/candles` JSON array (`[[time_sec, low, high, open, close, volume], ...]`)
         * into chronologically sorted [MarketCandlePoint] entries with authentic OHLCV values.
         */
        fun parseCoinbaseCandlesJson(
            rawJson: String,
            json: Json = Json { ignoreUnknownKeys = true; isLenient = true }
        ): List<MarketCandlePoint>? {
            val root = runCatching { json.parseToJsonElement(rawJson).jsonArray }.getOrNull()
                ?: return null
            if (root.isEmpty()) return null

            val rawCandles = ArrayList<MarketCandlePoint>(root.size)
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
                    MarketCandlePoint(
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

            return rawCandles
                .sortedBy { it.timestampMillis }
                .distinctBy { it.timestampMillis }
        }
    }
}
