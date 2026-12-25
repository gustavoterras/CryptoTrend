package br.com.terras.app.simbot.binance.network

import br.com.terras.app.simbot.binance.vault.BinanceCredentials
import br.com.terras.app.simbot.binance.vault.BinanceHealthStatus
import br.com.terras.app.simbot.binance.vault.signer
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.client.plugins.websocket.webSocket
import io.ktor.websocket.Frame
import io.ktor.websocket.readText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.min

/**
 * Binance Spot WebSocket API v3 user data stream client.
 * Uses `session.logon` (signed with stored API credentials) followed by `userDataStream.subscribe`.
 * Never logs credentials, signatures, or raw payload secrets.
 */
@Singleton
class BinanceUserDataStreamClient @Inject constructor(
    private val apiClient: BinanceSpotApiClient
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private val wsClient: HttpClient by lazy {
        HttpClient(OkHttp) {
            install(WebSockets) {
                pingIntervalMillis = 30_000L
            }
        }
    }

    private val _executionReports = MutableSharedFlow<BinanceExecutionReportEvent>(extraBufferCapacity = 64)
    val executionReports: SharedFlow<BinanceExecutionReportEvent> = _executionReports.asSharedFlow()

    private val _streamHealth = MutableStateFlow<BinanceHealthStatus>(BinanceHealthStatus.Disconnected)
    val streamHealth: StateFlow<BinanceHealthStatus> = _streamHealth.asStateFlow()

    suspend fun runStreamLoop(
        credentialsProvider: suspend () -> BinanceCredentials?,
        onStreamReconnected: suspend () -> Unit
    ) {
        require(BinanceHosts.isAllowedUrl(BinanceHosts.WS_API_URL)) { "Blocked disallowed Binance WS URL" }
        var attempt = 0
        while (true) {
            val credentials = credentialsProvider()
            if (credentials == null) {
                _streamHealth.value = BinanceHealthStatus.Disconnected
                return
            }
            try {
                if (attempt > 0) {
                    _streamHealth.value = BinanceHealthStatus.Reconnecting(attempt)
                }
                wsClient.webSocket(urlString = BinanceHosts.WS_API_URL) {
                    val logonReq = buildSessionLogonJson(credentials)
                    send(Frame.Text(logonReq))

                    var subscribed = false
                    for (frame in incoming) {
                        val text = (frame as? Frame.Text)?.readText() ?: continue
                        val root = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull() ?: continue

                        val status = root["status"]?.jsonPrimitive?.content?.toIntOrNull()
                        val id = root["id"]?.jsonPrimitive?.content
                        if (status != null && id == LOGON_REQUEST_ID) {
                            if (status == 200) {
                                send(Frame.Text(buildSubscribeJson()))
                                attempt = 0
                                _streamHealth.value = BinanceHealthStatus.Online(System.currentTimeMillis())
                                if (subscribed) {
                                    onStreamReconnected()
                                }
                            } else {
                                _streamHealth.value = BinanceHealthStatus.KeyInvalid("WS session.logon HTTP $status")
                                return@webSocket
                            }
                        } else if (status == 200 && id == SUBSCRIBE_REQUEST_ID) {
                            subscribed = true
                            onStreamReconnected()
                        } else {
                            val eventObj = root["event"]?.jsonObject ?: root
                            val eventType = eventObj["e"]?.jsonPrimitive?.content
                            if (eventType == "executionReport") {
                                runCatching {
                                    json.decodeFromString<BinanceExecutionReportEvent>(eventObj.toString())
                                }.getOrNull()?.let { report ->
                                    _executionReports.tryEmit(report)
                                }
                            }
                        }
                    }
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Throwable) {
                attempt += 1
                _streamHealth.value = BinanceHealthStatus.Reconnecting(attempt)
                val backoffMs = min(MAX_BACKOFF_MS, BASE_BACKOFF_MS * (1L shl min(attempt, 5)))
                delay(backoffMs)
            } finally {
                credentials.wipe()
            }
        }
    }

    fun markDisconnected() {
        _streamHealth.value = BinanceHealthStatus.Disconnected
    }

    private fun buildSessionLogonJson(credentials: BinanceCredentials): String {
        val timestamp = apiClient.currentServerTimestampMillis()
        val apiKey = credentials.apiKey.trim()
        val payload = "apiKey=$apiKey&timestamp=$timestamp"
        val secretBytes = credentials.copySecretBytes()
        val signature = try {
            credentials.signatureType.signer().sign(payload, secretBytes)
        } finally {
            secretBytes.fill(0)
        }
        return """{"id":"$LOGON_REQUEST_ID","method":"session.logon","params":{"apiKey":"${escapeJson(apiKey)}","signature":"${escapeJson(signature)}","timestamp":$timestamp}}"""
    }

    private fun buildSubscribeJson(): String {
        val reqId = SUBSCRIBE_REQUEST_ID.ifBlank { UUID.randomUUID().toString() }
        return """{"id":"$reqId","method":"userDataStream.subscribe"}"""
    }

    private fun escapeJson(raw: String): String = buildString(raw.length + 8) {
        for (ch in raw) {
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\b' -> append("\\b")
                '\u000C' -> append("\\f")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> if (ch.code < 0x20) {
                    append("\\u")
                    append(ch.code.toString(16).padStart(4, '0'))
                } else {
                    append(ch)
                }
            }
        }
    }

    companion object {
        private const val LOGON_REQUEST_ID = "ct-logon-1"
        private const val SUBSCRIBE_REQUEST_ID = "ct-sub-uds-1"
        private const val BASE_BACKOFF_MS = 2_000L
        private const val MAX_BACKOFF_MS = 30_000L
    }
}
