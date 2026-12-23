package br.com.terras.app.simbot.binance

import br.com.terras.app.simbot.binance.network.BinanceApiError
import br.com.terras.app.simbot.binance.network.BinanceErrorParser
import br.com.terras.app.simbot.binance.network.BinanceRateLimiter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BinanceErrorAndRateLimiterTest {

    @Test
    fun `error parser maps binance codes to typed errors`() {
        assertTrue(BinanceErrorParser.parse(400, """{"code":-1021,"msg":"Timestamp outside recvWindow"}""") is BinanceApiError.ClockOutOfSync)
        assertTrue(BinanceErrorParser.parse(400, """{"code":-2010,"msg":"Account has insufficient balance"}""") is BinanceApiError.InsufficientBalance)
        assertTrue(BinanceErrorParser.parse(400, """{"code":-1013,"msg":"Filter failure: LOT_SIZE"}""") is BinanceApiError.FilterFailure)
        assertTrue(BinanceErrorParser.parse(401, """{"code":-2015,"msg":"Invalid API-key, IP, or permissions"}""") is BinanceApiError.InvalidKeyOrPermissions)

        val limited = BinanceErrorParser.parse(429, "Too many requests", retryAfterHeader = "45")
        assertTrue(limited is BinanceApiError.RateLimited)
        assertEquals(45, (limited as BinanceApiError.RateLimited).retryAfterSeconds)

        val banned = BinanceErrorParser.parse(418, "IP banned", retryAfterHeader = "120")
        assertTrue(banned is BinanceApiError.IpBanned)
        assertEquals(120, (banned as BinanceApiError.IpBanned).retryAfterSeconds)
    }

    @Test
    fun `rate limiter throttles past soft weight and respects Retry-After backoff`() {
        val limiter = BinanceRateLimiter()
        assertFalse(limiter.shouldThrottleNonCritical(nowMillis = 1_000L))

        limiter.recordHeaders("4800")
        assertEquals(4800, limiter.currentUsedWeight1m())
        assertTrue(limiter.shouldThrottleNonCritical(nowMillis = 1_000L))

        limiter.reset()
        assertFalse(limiter.shouldThrottleNonCritical(nowMillis = 1_000L))

        limiter.recordRateLimit(retryAfterSeconds = 30, nowMillis = 1_000L)
        assertEquals(30, limiter.remainingBackoffSeconds(nowMillis = 1_000L))
        assertTrue(limiter.shouldThrottleNonCritical(nowMillis = 15_000L))
        assertFalse(limiter.shouldThrottleNonCritical(nowMillis = 32_000L))
    }
}
