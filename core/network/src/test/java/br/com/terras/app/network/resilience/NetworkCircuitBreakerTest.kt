package br.com.terras.app.network.resilience

import io.ktor.client.plugins.ClientRequestException
import io.ktor.client.statement.HttpResponse
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert
import org.junit.Test
import java.io.IOException

class NetworkCircuitBreakerTest {

    private var nowMillis: Long = 1_000_000L

    private fun createBreaker(): InMemoryNetworkCircuitBreaker =
        InMemoryNetworkCircuitBreaker(clockMillis = { nowMillis })

    private fun mock429Exception(retryAfterHeader: String? = null): ClientRequestException {
        val headers = Headers.build {
            if (retryAfterHeader != null) {
                append(HttpHeaders.RetryAfter, retryAfterHeader)
            }
        }
        val response = mockk<HttpResponse>(relaxed = true) {
            every { status } returns HttpStatusCode.TooManyRequests
            every { this@mockk.headers } returns headers
        }
        return ClientRequestException(response, "Too Many Requests")
    }

    @Test
    fun `HTTP 429 immediately opens circuit respecting Retry-After and blocks calls until cooldown elapses`() = runBlocking {
        val breaker = createBreaker()

        try {
            breaker.execute(ProviderId.COINGECKO) {
                throw mock429Exception(retryAfterHeader = "120")
            }
            Assert.fail("Expected 429 exception")
        } catch (_: ClientRequestException) {
            // expected
        }

        val openState = breaker.stateOf(ProviderId.COINGECKO) as CircuitState.Open
        Assert.assertEquals(nowMillis + 120_000L, openState.openUntilMillis)
        Assert.assertFalse(breaker.isCallAllowed(ProviderId.COINGECKO))

        var blockInvoked = false
        try {
            breaker.execute(ProviderId.COINGECKO) {
                blockInvoked = true
                "should-not-run"
            }
            Assert.fail("Expected CircuitBreakerOpenException")
        } catch (e: CircuitBreakerOpenException) {
            Assert.assertEquals(ProviderId.COINGECKO, e.providerId)
            Assert.assertFalse(blockInvoked)
        }

        // Advance time past cooldown -> transitions to HALF_OPEN and closes on success
        nowMillis += 120_001L
        Assert.assertEquals(CircuitState.HalfOpen, breaker.stateOf(ProviderId.COINGECKO))
        val result = breaker.execute(ProviderId.COINGECKO) { "recovered" }
        Assert.assertEquals("recovered", result)
        Assert.assertEquals(CircuitState.Closed, breaker.stateOf(ProviderId.COINGECKO))
    }

    @Test
    fun `HTTP 429 with short Retry-After clamps to minimum 60s cooldown`() = runBlocking {
        val breaker = createBreaker()

        runCatching {
            breaker.execute(ProviderId.COINGECKO) {
                throw mock429Exception(retryAfterHeader = "10")
            }
        }

        val openState = breaker.stateOf(ProviderId.COINGECKO) as CircuitState.Open
        Assert.assertEquals(nowMillis + 60_000L, openState.openUntilMillis)
    }

    @Test
    fun `three consecutive transient IO errors open circuit for 30s and isolate providers`() = runBlocking {
        val breaker = createBreaker()

        repeat(2) {
            runCatching {
                breaker.execute(ProviderId.COINGECKO) { throw IOException("timeout") }
            }
            Assert.assertEquals(CircuitState.Closed, breaker.stateOf(ProviderId.COINGECKO))
        }

        runCatching {
            breaker.execute(ProviderId.COINGECKO) { throw IOException("timeout 3") }
        }
        val openState = breaker.stateOf(ProviderId.COINGECKO) as CircuitState.Open
        Assert.assertEquals(nowMillis + 30_000L, openState.openUntilMillis)

        // RSS provider stays unaffected
        val rssResult = breaker.execute(ProviderId.RSS_FEEDS) { "ok-rss" }
        Assert.assertEquals("ok-rss", rssResult)
    }

    @Test
    fun `CancellationException is rethrown without tripping circuit breaker`() = runBlocking {
        val breaker = createBreaker()

        repeat(5) {
            try {
                breaker.execute(ProviderId.COINGECKO) { throw CancellationException("cancelled") }
                Assert.fail("Expected CancellationException")
            } catch (_: CancellationException) {
                // expected
            }
        }

        Assert.assertEquals(CircuitState.Closed, breaker.stateOf(ProviderId.COINGECKO))
    }
}
