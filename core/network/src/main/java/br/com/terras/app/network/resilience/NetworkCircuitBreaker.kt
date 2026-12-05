package br.com.terras.app.network.resilience

import io.ktor.client.plugins.ClientRequestException
import io.ktor.client.plugins.ServerResponseException
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CancellationException
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

enum class ProviderId {
    COINGECKO,
    COINBASE,
    RSS_FEEDS
}

sealed interface CircuitState {
    data object Closed : CircuitState
    data class Open(
        val openUntilMillis: Long,
        val reason: String
    ) : CircuitState
    data object HalfOpen : CircuitState
}

class CircuitBreakerOpenException(
    val providerId: ProviderId,
    val openUntilMillis: Long,
    message: String = "Circuit breaker open for $providerId until $openUntilMillis"
) : RuntimeException(message)

interface NetworkCircuitBreaker {
    fun stateOf(provider: ProviderId): CircuitState
    fun isCallAllowed(provider: ProviderId): Boolean
    fun recordSuccess(provider: ProviderId)
    fun recordFailure(provider: ProviderId, error: Throwable)
    suspend fun <T> execute(provider: ProviderId, block: suspend () -> T): T
}

object NoOpNetworkCircuitBreaker : NetworkCircuitBreaker {
    override fun stateOf(provider: ProviderId): CircuitState = CircuitState.Closed
    override fun isCallAllowed(provider: ProviderId): Boolean = true
    override fun recordSuccess(provider: ProviderId) = Unit
    override fun recordFailure(provider: ProviderId, error: Throwable) = Unit
    override suspend fun <T> execute(provider: ProviderId, block: suspend () -> T): T = block()
}

@Singleton
class InMemoryNetworkCircuitBreaker(
    private val clockMillis: () -> Long
) : NetworkCircuitBreaker {

    @Inject
    constructor() : this(clockMillis = { System.currentTimeMillis() })

    private data class ProviderTracker(
        val consecutiveFailures: Int = 0,
        val openUntilMillis: Long = 0L,
        val openReason: String = ""
    )

    private val trackers = ConcurrentHashMap<ProviderId, ProviderTracker>()

    override fun stateOf(provider: ProviderId): CircuitState {
        val tracker = trackers[provider] ?: return CircuitState.Closed
        val now = clockMillis()
        return when {
            tracker.openUntilMillis <= 0L -> CircuitState.Closed
            now < tracker.openUntilMillis -> CircuitState.Open(
                openUntilMillis = tracker.openUntilMillis,
                reason = tracker.openReason
            )
            else -> CircuitState.HalfOpen
        }
    }

    override fun isCallAllowed(provider: ProviderId): Boolean {
        return stateOf(provider) !is CircuitState.Open
    }

    override fun recordSuccess(provider: ProviderId) {
        trackers[provider] = ProviderTracker()
    }

    override fun recordFailure(provider: ProviderId, error: Throwable) {
        if (error is CancellationException) return
        val now = clockMillis()
        val rateLimitCooldown = extractRateLimitCooldownMillis(error)
        if (rateLimitCooldown != null) {
            trackers[provider] = ProviderTracker(
                consecutiveFailures = FAILURE_THRESHOLD,
                openUntilMillis = now + rateLimitCooldown,
                openReason = "HTTP 429 rate limit"
            )
            return
        }

        if (!isTransientFailure(error)) return

        trackers.compute(provider) { _, current ->
            val prev = current ?: ProviderTracker()
            val nextFailures = prev.consecutiveFailures + 1
            if (nextFailures >= FAILURE_THRESHOLD) {
                ProviderTracker(
                    consecutiveFailures = nextFailures,
                    openUntilMillis = now + TRANSIENT_COOLDOWN_MILLIS,
                    openReason = error.javaClass.simpleName
                )
            } else {
                prev.copy(consecutiveFailures = nextFailures)
            }
        }
    }

    override suspend fun <T> execute(provider: ProviderId, block: suspend () -> T): T {
        val currentState = stateOf(provider)
        if (currentState is CircuitState.Open) {
            throw CircuitBreakerOpenException(
                providerId = provider,
                openUntilMillis = currentState.openUntilMillis
            )
        }
        return try {
            val result = block()
            recordSuccess(provider)
            result
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            recordFailure(provider, t)
            throw t
        }
    }

    internal fun extractRateLimitCooldownMillis(error: Throwable): Long? {
        if (error is ClientRequestException && error.response.status == HttpStatusCode.TooManyRequests) {
            val retryAfterHeader = error.response.headers[HttpHeaders.RetryAfter]?.trim()
            return parseRetryAfterMillis(retryAfterHeader)
        }
        val msg = error.message.orEmpty()
        if (msg.contains("429") || msg.contains("Too Many Requests", ignoreCase = true)) {
            return DEFAULT_RATE_LIMIT_COOLDOWN_MILLIS
        }
        return null
    }

    internal fun parseRetryAfterMillis(headerValue: String?): Long {
        val seconds = headerValue?.trim()?.toLongOrNull()
        if (seconds != null && seconds > 0L) {
            return (seconds * 1_000L).coerceIn(MIN_RATE_LIMIT_COOLDOWN_MILLIS, MAX_RATE_LIMIT_COOLDOWN_MILLIS)
        }
        return DEFAULT_RATE_LIMIT_COOLDOWN_MILLIS
    }

    private fun isTransientFailure(error: Throwable): Boolean {
        return error is ServerResponseException ||
            error is IOException ||
            error.javaClass.name.contains("Timeout", ignoreCase = true)
    }

    internal companion object {
        const val FAILURE_THRESHOLD = 3
        const val MIN_RATE_LIMIT_COOLDOWN_MILLIS = 60_000L
        const val DEFAULT_RATE_LIMIT_COOLDOWN_MILLIS = 60_000L
        const val MAX_RATE_LIMIT_COOLDOWN_MILLIS = 15 * 60_000L
        const val TRANSIENT_COOLDOWN_MILLIS = 30_000L
    }
}
