package br.com.terras.app.simbot.domain

import kotlin.math.abs

enum class SimPairLockReason {
    STOPLOSS_GUARD_PAIR,
    STOPLOSS_GUARD_GLOBAL,
    MAX_DRAWDOWN_24H,
    LOW_PROFIT_PAIR;

    companion object {
        fun fromStorage(raw: String): SimPairLockReason =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: STOPLOSS_GUARD_PAIR
    }
}

data class SimPairLock(
    val id: Long = 0L,
    val coinId: String?,
    val reason: SimPairLockReason,
    val lockedUntilMillis: Long,
    val createdAtMillis: Long,
    val detail: String
) {
    val isGlobal: Boolean get() = coinId == null
    fun isActiveAt(nowMillis: Long): Boolean = nowMillis < lockedUntilMillis
}

data class SimProtectionSpec(
    val pairStopLimit: Int,
    val pairStopWindowMillis: Long,
    val pairStopLockMillis: Long,
    val globalStopLimit: Int,
    val globalStopWindowMillis: Long,
    val globalStopLockMillis: Long,
    val maxDrawdown24hPct: Double,
    val maxDrawdownLockMillis: Long,
    val lowProfitMinTrades: Int,
    val lowProfitWindowMillis: Long,
    val lowProfitLockMillis: Long,
    val lowProfitMinPf: Double = 0.80
)

/**
 * Pure JVM rolling-window protection engine inspired by Freqtrade's Protections/PairLocks:
 * - StoplossGuard (per-coin and global): counts ONLY genuine negative stop-loss exits
 *   (never positive break-even or profit-lock exits).
 * - MaxDrawdown (rolling 24h): includes realized PnL plus unrealized PnL on open positions.
 * - LowProfitPairs: temporarily quarantines coins with persistent negative edge (PF < 0.80 & PnL < 0).
 *
 * Zero UI knobs: every threshold is derived strictly from [SimBotRiskProfile].
 */
object SimBotProtectionEngine {

    private const val HOUR_MS = 60L * 60_000L
    private const val MINUTE_MS = 60_000L
    private const val ROLLING_24H_MS = 24L * HOUR_MS

    fun specFor(profile: SimBotRiskProfile): SimProtectionSpec = when (profile) {
        SimBotRiskProfile.CONSERVATIVE -> SimProtectionSpec(
            pairStopLimit = 2,
            pairStopWindowMillis = 6L * HOUR_MS,
            pairStopLockMillis = 4L * HOUR_MS,
            globalStopLimit = 3,
            globalStopWindowMillis = 6L * HOUR_MS,
            globalStopLockMillis = 3L * HOUR_MS,
            maxDrawdown24hPct = 2.0,
            maxDrawdownLockMillis = 6L * HOUR_MS,
            lowProfitMinTrades = 3,
            lowProfitWindowMillis = 48L * HOUR_MS,
            lowProfitLockMillis = 6L * HOUR_MS
        )
        SimBotRiskProfile.MODERATE -> SimProtectionSpec(
            pairStopLimit = 2,
            pairStopWindowMillis = 4L * HOUR_MS,
            pairStopLockMillis = 2L * HOUR_MS,
            globalStopLimit = 3,
            globalStopWindowMillis = 4L * HOUR_MS,
            globalStopLockMillis = 90L * MINUTE_MS,
            maxDrawdown24hPct = 3.5,
            maxDrawdownLockMillis = 4L * HOUR_MS,
            lowProfitMinTrades = 4,
            lowProfitWindowMillis = 48L * HOUR_MS,
            lowProfitLockMillis = 4L * HOUR_MS
        )
        SimBotRiskProfile.ADVANCED -> SimProtectionSpec(
            pairStopLimit = 2,
            pairStopWindowMillis = 2L * HOUR_MS,
            pairStopLockMillis = 60L * MINUTE_MS,
            globalStopLimit = 4,
            globalStopWindowMillis = 2L * HOUR_MS,
            globalStopLockMillis = 45L * MINUTE_MS,
            maxDrawdown24hPct = 6.0,
            maxDrawdownLockMillis = 2L * HOUR_MS,
            lowProfitMinTrades = 4,
            lowProfitWindowMillis = 24L * HOUR_MS,
            lowProfitLockMillis = 2L * HOUR_MS
        )
    }

    fun maxLookbackWindowMillis(profile: SimBotRiskProfile): Long {
        val spec = specFor(profile)
        return maxOf(
            spec.pairStopWindowMillis,
            spec.globalStopWindowMillis,
            ROLLING_24H_MS,
            spec.lowProfitWindowMillis
        )
    }

    fun activeLockFor(
        coinId: String,
        locks: List<SimPairLock>,
        nowMillis: Long
    ): SimPairLock? = locks
        .asSequence()
        .filter { it.isActiveAt(nowMillis) }
        .firstOrNull { it.isGlobal }
        ?: locks
            .asSequence()
            .filter { it.isActiveAt(nowMillis) }
            .firstOrNull { it.coinId == coinId }

    fun evaluateNewLocks(
        profile: SimBotRiskProfile,
        account: SimBotAccount,
        closedTrades: List<SimulatedTrade>,
        activeTrades: List<SimulatedTrade>,
        existingLocks: List<SimPairLock>,
        lastObservedPricesByCoin: Map<String, Double>,
        nowMillis: Long
    ): List<SimPairLock> {
        val spec = specFor(profile)
        val nonArchivedClosed = closedTrades.filter {
            !it.isArchivedSession && it.status == SimTradeStatus.CLOSED && it.closedAtMillis != null
        }
        val newLocks = mutableListOf<SimPairLock>()

        fun hasActive(coinId: String?, reason: SimPairLockReason): Boolean =
            existingLocks.any { it.isActiveAt(nowMillis) && it.coinId == coinId && it.reason == reason } ||
                newLocks.any { it.coinId == coinId && it.reason == reason }

        // 1. Negative-only StoplossGuard (global)
        val globalStops = nonArchivedClosed.count { trade ->
            val closedAt = trade.closedAtMillis ?: return@count false
            closedAt in (nowMillis - spec.globalStopWindowMillis)..nowMillis && isNegativeStopExit(trade)
        }
        if (globalStops >= spec.globalStopLimit && !hasActive(null, SimPairLockReason.STOPLOSS_GUARD_GLOBAL)) {
            newLocks.add(
                SimPairLock(
                    coinId = null,
                    reason = SimPairLockReason.STOPLOSS_GUARD_GLOBAL,
                    lockedUntilMillis = nowMillis + spec.globalStopLockMillis,
                    createdAtMillis = nowMillis,
                    detail = "StoplossGuard global: $globalStops stops na janela móvel"
                )
            )
        }

        // 2. Negative-only StoplossGuard (per-coin)
        val closedByCoin = nonArchivedClosed.groupBy { it.coinId }
        closedByCoin.forEach { (coinId, tradesForCoin) ->
            val pairStops = tradesForCoin.count { trade ->
                val closedAt = trade.closedAtMillis ?: return@count false
                closedAt in (nowMillis - spec.pairStopWindowMillis)..nowMillis && isNegativeStopExit(trade)
            }
            if (pairStops >= spec.pairStopLimit && !hasActive(coinId, SimPairLockReason.STOPLOSS_GUARD_PAIR)) {
                newLocks.add(
                    SimPairLock(
                        coinId = coinId,
                        reason = SimPairLockReason.STOPLOSS_GUARD_PAIR,
                        lockedUntilMillis = nowMillis + spec.pairStopLockMillis,
                        createdAtMillis = nowMillis,
                        detail = "StoplossGuard ($coinId): $pairStops stops na janela móvel"
                    )
                )
            }

            // 3. LowProfitPairs quarantine (per-coin)
            val windowTrades = tradesForCoin.filter { trade ->
                val closedAt = trade.closedAtMillis ?: return@filter false
                closedAt in (nowMillis - spec.lowProfitWindowMillis)..nowMillis
            }
            if (windowTrades.size >= spec.lowProfitMinTrades && !hasActive(coinId, SimPairLockReason.LOW_PROFIT_PAIR)) {
                val netPnl = windowTrades.sumOf { it.realizedPnlUsd }
                val grossWin = windowTrades.filter { it.realizedPnlUsd > 0.0 }.sumOf { it.realizedPnlUsd }
                val grossLossAbs = abs(windowTrades.filter { it.realizedPnlUsd <= 0.0 }.sumOf { it.realizedPnlUsd })
                val pf = if (grossLossAbs > 0.0) grossWin / grossLossAbs else if (grossWin > 0.0) 99.9 else 0.0
                if (netPnl < 0.0 && pf < spec.lowProfitMinPf) {
                    newLocks.add(
                        SimPairLock(
                            coinId = coinId,
                            reason = SimPairLockReason.LOW_PROFIT_PAIR,
                            lockedUntilMillis = nowMillis + spec.lowProfitLockMillis,
                            createdAtMillis = nowMillis,
                            detail = "LowProfitPairs ($coinId): ${windowTrades.size} trades, PF=${String.format(java.util.Locale.US, "%.2f", pf)}"
                        )
                    )
                }
            }
        }

        // 4. Rolling 24h MaxDrawdown (realized + unrealized PnL on open positions)
        val ddStatus = SimBotEngine.evaluateDailyLossKillSwitch(
            account = account,
            allTrades = closedTrades,
            nowMillis = nowMillis,
            activeTrades = activeTrades,
            lastObservedPricesByCoin = lastObservedPricesByCoin
        )
        if (ddStatus.isBreached && !hasActive(null, SimPairLockReason.MAX_DRAWDOWN_24H)) {
            newLocks.add(
                SimPairLock(
                    coinId = null,
                    reason = SimPairLockReason.MAX_DRAWDOWN_24H,
                    lockedUntilMillis = nowMillis + spec.maxDrawdownLockMillis,
                    createdAtMillis = nowMillis,
                    detail = "MaxDrawdown 24h: ${String.format(java.util.Locale.US, "%.2f", ddStatus.dailyLossPct)}% >= ${String.format(java.util.Locale.US, "%.2f", spec.maxDrawdown24hPct)}%"
                )
            )
        }

        return newLocks
    }

    /**
     * Exact Freqtrade StoplossGuard semantics: count ONLY genuine negative stop-loss exits.
     * Positive break-even / profit-lock exits (DEFENSIVE_BE, TP1_BE) never trigger a lock.
     */
    internal fun isNegativeStopExit(trade: SimulatedTrade): Boolean =
        trade.closeReason == SimTradeCloseReason.SL_FULL && trade.realizedPnlUsd < 0.0
}
