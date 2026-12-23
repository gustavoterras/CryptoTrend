package br.com.terras.app.simbot.binance.network

import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Tracks Binance Spot REST API IP weight (`X-MBX-USED-WEIGHT-1M`) and `Retry-After` backoff windows
 * so background polling never triggers HTTP 429/418 bans.
 */
@Singleton
class BinanceRateLimiter @Inject constructor() {
    private val usedWeight1m = AtomicInteger(0)
    private val blockedUntilMillis = AtomicLong(0L)

    fun recordHeaders(usedWeightHeader: String?) {
        usedWeightHeader?.trim()?.toIntOrNull()?.let { weight ->
            if (weight >= 0) usedWeight1m.set(weight)
        }
    }

    fun recordRateLimit(retryAfterSeconds: Int, nowMillis: Long = System.currentTimeMillis()) {
        val safeSeconds = retryAfterSeconds.coerceIn(1, 3_600)
        val nextAllowed = nowMillis + safeSeconds * 1_000L
        blockedUntilMillis.updateAndGet { current -> maxOf(current, nextAllowed) }
    }

    fun currentUsedWeight1m(): Int = usedWeight1m.get()

    fun remainingBackoffSeconds(nowMillis: Long = System.currentTimeMillis()): Int {
        val remainingMs = blockedUntilMillis.get() - nowMillis
        if (remainingMs <= 0L) return 0
        return ((remainingMs + 999L) / 1_000L).toInt()
    }

    fun shouldThrottleNonCritical(nowMillis: Long = System.currentTimeMillis()): Boolean =
        remainingBackoffSeconds(nowMillis) > 0 || usedWeight1m.get() >= SOFT_WEIGHT_LIMIT
        
    fun reset() {
        usedWeight1m.set(0)
        blockedUntilMillis.set(0L)
    }

    companion object {
        // Binance Spot IP weight limit is 6,000/min; pause non-critical calls past 4,800
        const val SOFT_WEIGHT_LIMIT = 4_800
    }
}
