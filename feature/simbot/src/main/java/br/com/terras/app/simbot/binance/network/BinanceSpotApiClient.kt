package br.com.terras.app.simbot.binance.network

import br.com.terras.app.simbot.binance.vault.BinanceCredentials
import br.com.terras.app.simbot.binance.vault.signer
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Dedicated Binance Spot REST client.
 * Security invariants:
 * - Zero HTTP logging plugin installed (API keys, secrets, and signatures are never logged).
 * - Strict official host allowlist ([BinanceHosts]) with redirects disabled.
 * - Automatic clock offset synchronization with a single safe retry on HTTP/API `-1021`.
 */
@Singleton
class BinanceSpotApiClient @Inject constructor(
    private val rateLimiter: BinanceRateLimiter
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = false
    }

    private val client: HttpClient by lazy {
        HttpClient(OkHttp) {
            followRedirects = false
            install(ContentNegotiation) {
                json(json)
            }
            install(HttpTimeout) {
                requestTimeoutMillis = 15_000L
                connectTimeoutMillis = 10_000L
                socketTimeoutMillis = 15_000L
            }
        }
    }

    private val serverTimeOffsetMs = AtomicLong(0L)
    @Volatile
    private var activeBaseUrl: String = BinanceHosts.PRIMARY_REST_BASE_URL

    fun currentServerTimestampMillis(): Long = System.currentTimeMillis() + serverTimeOffsetMs.get()

    fun currentTimeOffsetMs(): Long = serverTimeOffsetMs.get()

    suspend fun syncServerTime(): Long {
        val localBefore = System.currentTimeMillis()
        val responseText = executePublicGet("/api/v3/time", emptyList())
        val localAfter = System.currentTimeMillis()
        val parsed = json.decodeFromString<BinanceServerTimeResponse>(responseText)
        val estimatedLocalMid = (localBefore + localAfter) / 2L
        val offset = parsed.serverTime - estimatedLocalMid
        serverTimeOffsetMs.set(offset)
        return offset
    }

    suspend fun getExchangeInfo(symbols: List<String>? = null): BinanceExchangeInfoResponse {
        val params = if (!symbols.isNullOrEmpty()) {
            val safeSymbols = symbols
                .map { it.trim().uppercase() }
                .filter { it.matches(SYMBOL_REGEX) }
            require(safeSymbols.isNotEmpty()) { "Invalid Binance symbol format" }
            val encodedSymbols = safeSymbols.joinToString(prefix = "[", postfix = "]", separator = ",") { "\"$it\"" }
            listOf("symbols" to encodedSymbols)
        } else {
            emptyList()
        }
        val body = executePublicGet("/api/v3/exchangeInfo", params)
        return json.decodeFromString(body)
    }

    suspend fun getApiRestrictions(credentials: BinanceCredentials): BinanceApiRestrictionsResponse {
        val body = executeSignedRequest(
            method = HttpMethodKind.GET,
            path = "/sapi/v1/account/apiRestrictions",
            params = emptyList(),
            credentials = credentials
        )
        return json.decodeFromString(body)
    }

    suspend fun getAccount(credentials: BinanceCredentials): BinanceAccountResponse {
        val body = executeSignedRequest(
            method = HttpMethodKind.GET,
            path = "/api/v3/account",
            params = listOf("omitZeroBalances" to "true"),
            credentials = credentials
        )
        return json.decodeFromString(body)
    }

    suspend fun getOpenOrders(
        credentials: BinanceCredentials,
        symbol: String? = null
    ): List<BinanceOrderResponse> {
        val params = if (symbol != null) listOf("symbol" to symbol) else emptyList()
        val body = executeSignedRequest(
            method = HttpMethodKind.GET,
            path = "/api/v3/openOrders",
            params = params,
            credentials = credentials
        )
        return json.decodeFromString(body)
    }

    suspend fun getOpenOrderLists(credentials: BinanceCredentials): List<BinanceOcoResponse> {
        val body = executeSignedRequest(
            method = HttpMethodKind.GET,
            path = "/api/v3/openOrderList",
            params = emptyList(),
            credentials = credentials
        )
        return json.decodeFromString(body)
    }

    suspend fun placeOrder(
        credentials: BinanceCredentials,
        params: List<Pair<String, String>>
    ): BinanceOrderResponse {
        val body = executeSignedRequest(
            method = HttpMethodKind.POST,
            path = "/api/v3/order",
            params = params,
            credentials = credentials
        )
        return json.decodeFromString(body)
    }

    suspend fun getTickerPrice(symbol: String): BinanceTickerPriceResponse {
        val safeSymbol = symbol.trim().uppercase()
        require(safeSymbol.matches(SYMBOL_REGEX)) { "Invalid Binance symbol format" }
        val body = executePublicGet("/api/v3/ticker/price", listOf("symbol" to safeSymbol))
        return json.decodeFromString(body)
    }

    suspend fun getMyTradesForOrder(
        credentials: BinanceCredentials,
        symbol: String,
        orderId: Long
    ): List<BinanceMyTradeDto> {
        val body = executeSignedRequest(
            method = HttpMethodKind.GET,
            path = "/api/v3/myTrades",
            params = listOf(
                "symbol" to symbol,
                "orderId" to orderId.toString()
            ),
            credentials = credentials
        )
        return json.decodeFromString(body)
    }

    suspend fun queryOrderByClientId(
        credentials: BinanceCredentials,
        symbol: String,
        origClientOrderId: String
    ): BinanceOrderResponse {
        val body = executeSignedRequest(
            method = HttpMethodKind.GET,
            path = "/api/v3/order",
            params = listOf(
                "symbol" to symbol,
                "origClientOrderId" to origClientOrderId
            ),
            credentials = credentials
        )
        return json.decodeFromString(body)
    }

    suspend fun queryOrderById(
        credentials: BinanceCredentials,
        symbol: String,
        orderId: Long
    ): BinanceOrderResponse {
        val body = executeSignedRequest(
            method = HttpMethodKind.GET,
            path = "/api/v3/order",
            params = listOf(
                "symbol" to symbol,
                "orderId" to orderId.toString()
            ),
            credentials = credentials
        )
        return json.decodeFromString(body)
    }

    suspend fun cancelOrder(
        credentials: BinanceCredentials,
        symbol: String,
        origClientOrderId: String
    ): BinanceOrderResponse {
        val body = executeSignedRequest(
            method = HttpMethodKind.DELETE,
            path = "/api/v3/order",
            params = listOf(
                "symbol" to symbol,
                "origClientOrderId" to origClientOrderId
            ),
            credentials = credentials
        )
        return json.decodeFromString(body)
    }

    suspend fun queryOrderList(
        credentials: BinanceCredentials,
        orderListId: Long
    ): BinanceOcoResponse {
        val body = executeSignedRequest(
            method = HttpMethodKind.GET,
            path = "/api/v3/orderList",
            params = listOf(
                "orderListId" to orderListId.toString()
            ),
            credentials = credentials
        )
        return json.decodeFromString(body)
    }

    suspend fun placeOcoOrder(
        credentials: BinanceCredentials,
        params: List<Pair<String, String>>
    ): BinanceOcoResponse {
        val body = executeSignedRequest(
            method = HttpMethodKind.POST,
            path = "/api/v3/orderList/oco",
            params = params,
            credentials = credentials
        )
        return json.decodeFromString(body)
    }

    suspend fun cancelOrderList(
        credentials: BinanceCredentials,
        symbol: String,
        orderListId: Long
    ): BinanceOcoResponse {
        val body = executeSignedRequest(
            method = HttpMethodKind.DELETE,
            path = "/api/v3/orderList",
            params = listOf(
                "symbol" to symbol,
                "orderListId" to orderListId.toString()
            ),
            credentials = credentials
        )
        return json.decodeFromString(body)
    }

    private suspend fun executePublicGet(
        path: String,
        params: List<Pair<String, String>>
    ): String {
        val primaryUrl = "$activeBaseUrl$path"
        return try {
            dispatchPublicGet(primaryUrl, params)
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (err: Throwable) {
            if (err is BinanceApiError) throw err
            val fallback = if (activeBaseUrl == BinanceHosts.PRIMARY_REST_BASE_URL) {
                BinanceHosts.FALLBACK_REST_BASE_URL
            } else {
                BinanceHosts.PRIMARY_REST_BASE_URL
            }
            activeBaseUrl = fallback
            dispatchPublicGet("$fallback$path", params)
        }
    }

    private suspend fun dispatchPublicGet(
        url: String,
        params: List<Pair<String, String>>
    ): String {
        require(BinanceHosts.isAllowedUrl(url)) { "Blocked disallowed Binance URL" }
        val response = client.get(url) {
            params.forEach { (k, v) -> parameter(k, v) }
        }
        return handleResponse(response)
    }

    private suspend fun executeSignedRequest(
        method: HttpMethodKind,
        path: String,
        params: List<Pair<String, String>>,
        credentials: BinanceCredentials,
        hasRetriedClock: Boolean = false
    ): String {
        val signedParams = buildList {
            addAll(params)
            add("recvWindow" to DEFAULT_RECV_WINDOW_MS.toString())
            add("timestamp" to currentServerTimestampMillis().toString())
        }
        val queryString = signedParams.joinToString("&") { (k, v) ->
            "${urlEncode(k)}=${urlEncode(v)}"
        }
        val secretBytes = credentials.copySecretBytes()
        val signature = try {
            credentials.signatureType.signer().sign(queryString, secretBytes)
        } finally {
            secretBytes.fill(0)
        }
        val fullUrl = "$activeBaseUrl$path?$queryString&signature=${urlEncode(signature)}"
        require(BinanceHosts.isAllowedUrl(fullUrl)) { "Blocked disallowed Binance signed URL" }

        val response = when (method) {
            HttpMethodKind.GET -> client.get(fullUrl) {
                header("X-MBX-APIKEY", credentials.apiKey.trim())
            }
            HttpMethodKind.POST -> client.post(fullUrl) {
                header("X-MBX-APIKEY", credentials.apiKey.trim())
            }
            HttpMethodKind.DELETE -> client.delete(fullUrl) {
                header("X-MBX-APIKEY", credentials.apiKey.trim())
            }
        }

        return try {
            handleResponse(response)
        } catch (err: BinanceApiError.ClockOutOfSync) {
            if (!hasRetriedClock) {
                syncServerTime()
                executeSignedRequest(method, path, params, credentials, hasRetriedClock = true)
            } else {
                throw err
            }
        }
    }

    private suspend fun handleResponse(response: HttpResponse): String {
        rateLimiter.recordHeaders(response.headers["X-MBX-USED-WEIGHT-1M"])
        val body = response.bodyAsText()
        if (response.status.isSuccess()) return body

        val parsedError = BinanceErrorParser.parse(
            httpStatus = response.status.value,
            rawBody = body,
            retryAfterHeader = response.headers["Retry-After"]
        )
        when (parsedError) {
            is BinanceApiError.RateLimited -> rateLimiter.recordRateLimit(parsedError.retryAfterSeconds)
            is BinanceApiError.IpBanned -> rateLimiter.recordRateLimit(parsedError.retryAfterSeconds)
            else -> Unit
        }
        throw parsedError
    }

    private fun urlEncode(value: String): String =
        URLEncoder.encode(value, StandardCharsets.UTF_8.name())

    private enum class HttpMethodKind { GET, POST, DELETE }

    companion object {
        const val DEFAULT_RECV_WINDOW_MS = 5_000L
        private val SYMBOL_REGEX = Regex("^[A-Z0-9]{2,20}$")
    }
}
