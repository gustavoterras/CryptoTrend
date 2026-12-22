package br.com.terras.app.simbot.domain

import java.time.Instant
import java.util.Locale
import kotlin.math.abs

data class SimBreakdownRow(
    val key: String,
    val tradeCount: Int,
    val winRatePct: Double,
    val netPnlUsd: Double,
    val profitFactor: Double
)

data class SimPillarEffectivenessRow(
    val pillarType: String,
    val alignedCount: Int,
    val alignedWinRatePct: Double,
    val alignedNetPnlUsd: Double,
    val againstOrNeutralCount: Int,
    val againstOrNeutralWinRatePct: Double,
    val againstOrNeutralNetPnlUsd: Double
)

data class SimEquityPoint(
    val timestampMillis: Long,
    val equityUsd: Double
)

data class SimCalibrationReport(
    val totalClosedTrades: Int,
    val totalCancelledOrExpired: Int,
    val winCount: Int,
    val lossCount: Int,
    val winRatePct: Double,
    val netPnlUsd: Double,
    val totalFeesUsd: Double,
    val profitFactor: Double,
    val expectancyUsd: Double,
    val maxDrawdownPct: Double,
    val totalReturnPct: Double,
    val avgDurationMinutes: Double,
    val avgPlannedRr: Double,
    val avgRealizedR: Double,
    val tp1HitRatePct: Double,
    val tp2HitRatePct: Double,
    val avgMfePct: Double,
    val avgMaePct: Double,
    val equityCurve: List<SimEquityPoint>,
    val byProfile: List<SimBreakdownRow>,
    val byPillar: List<SimPillarEffectivenessRow>,
    val byScoreBucket: List<SimBreakdownRow>,
    val byRegime: List<SimBreakdownRow>,
    val bySetupStyle: List<SimBreakdownRow>,
    val byAnchor: List<SimBreakdownRow>,
    val byDirection: List<SimBreakdownRow>,
    val bySmartAlert: List<SimBreakdownRow>,
    val byCloseReason: List<SimBreakdownRow>,
    val bySessionIntegrity: List<SimBreakdownRow>,
    val filteredTrades: List<SimulatedTrade>
)

data class SimReportFilter(
    val coinId: String? = null,
    val profile: SimBotRiskProfile? = null,
    val direction: SimTradeDirection? = null,
    val closeReason: SimTradeCloseReason? = null,
    val onlyContinuousSessions: Boolean = false
)

object SimCalibrationReportBuilder {

    fun build(
        allTrades: List<SimulatedTrade>,
        initialEquityUsd: Double,
        filter: SimReportFilter = SimReportFilter()
    ): SimCalibrationReport {
        val filtered = allTrades.filter { trade ->
            (filter.coinId == null || trade.coinId == filter.coinId) &&
                (filter.profile == null || trade.profile == filter.profile) &&
                (filter.direction == null || trade.direction == filter.direction) &&
                (filter.closeReason == null || trade.closeReason == filter.closeReason) &&
                (!filter.onlyContinuousSessions || !trade.hadAppPause)
        }

        val closed = filtered
            .filter { it.status == SimTradeStatus.CLOSED }
            .sortedBy { it.closedAtMillis ?: it.createdAtMillis }
        val skipped = filtered.count {
            it.status == SimTradeStatus.CANCELLED || it.status == SimTradeStatus.EXPIRED
        }

        val wins = closed.filter { it.realizedPnlUsd > 0.0 }
        val losses = closed.filter { it.realizedPnlUsd <= 0.0 }
        val grossWin = wins.sumOf { it.realizedPnlUsd }
        val grossLossAbs = abs(losses.sumOf { it.realizedPnlUsd })
        val netPnl = closed.sumOf { it.realizedPnlUsd }
        val totalFees = closed.sumOf { it.totalFeesUsd }

        val winRate = if (closed.isNotEmpty()) (wins.size.toDouble() / closed.size) * 100.0 else 0.0
        val profitFactor = when {
            grossLossAbs > 0.0 -> grossWin / grossLossAbs
            grossWin > 0.0 -> 99.9
            else -> 0.0
        }
        val expectancy = if (closed.isNotEmpty()) netPnl / closed.size else 0.0
        val safeInitial = if (initialEquityUsd > 0.0) initialEquityUsd else SIM_BOT_DEFAULT_INITIAL_EQUITY_USD
        val totalReturnPct = (netPnl / safeInitial) * 100.0

        // Build equity curve + max drawdown
        val curve = ArrayList<SimEquityPoint>(closed.size + 1)
        var runningEquity = safeInitial
        var peakEquity = safeInitial
        var maxDdPct = 0.0
        val startTs = closed.firstOrNull()?.enteredAtMillis ?: closed.firstOrNull()?.createdAtMillis ?: 0L
        curve.add(SimEquityPoint(startTs, safeInitial))
        closed.forEach { trade ->
            runningEquity += trade.realizedPnlUsd
            if (runningEquity > peakEquity) peakEquity = runningEquity
            val dd = if (peakEquity > 0.0) ((peakEquity - runningEquity) / peakEquity) * 100.0 else 0.0
            if (dd > maxDdPct) maxDdPct = dd
            curve.add(SimEquityPoint(trade.closedAtMillis ?: trade.createdAtMillis, runningEquity))
        }

        val avgDuration = if (closed.isNotEmpty()) closed.map { it.durationMinutes() }.average() else 0.0
        val avgPlannedRr = if (closed.isNotEmpty()) closed.map { it.plannedRiskReward }.average() else 0.0
        val avgRealizedR = if (closed.isNotEmpty()) {
            closed.map { trade ->
                if (trade.riskAllocatedUsd > 0.0) trade.realizedPnlUsd / trade.riskAllocatedUsd else 0.0
            }.average()
        } else {
            0.0
        }
        val tp1HitRate = if (closed.isNotEmpty()) (closed.count { it.tp1Hit }.toDouble() / closed.size) * 100.0 else 0.0
        val tp2HitRate = if (closed.isNotEmpty()) (closed.count { it.closeReason == SimTradeCloseReason.TP2 }.toDouble() / closed.size) * 100.0 else 0.0
        val avgMfe = if (closed.isNotEmpty()) closed.map { it.mfePct }.average() else 0.0
        val avgMae = if (closed.isNotEmpty()) closed.map { it.maePct }.average() else 0.0

        val pillarTypes = closed.flatMap { t -> t.entryPillars.map { it.type } }.distinct()
        val byPillar = pillarTypes.map { type ->
            val aligned = mutableListOf<SimulatedTrade>()
            val other = mutableListOf<SimulatedTrade>()
            closed.forEach { trade ->
                val pillar = trade.entryPillars.firstOrNull { it.type == type }
                val isAligned = pillar != null && pillar.isAvailable && when (trade.direction) {
                    SimTradeDirection.LONG -> pillar.score >= 25
                    SimTradeDirection.SHORT -> pillar.score <= -25
                }
                if (isAligned) aligned.add(trade) else other.add(trade)
            }
            SimPillarEffectivenessRow(
                pillarType = type,
                alignedCount = aligned.size,
                alignedWinRatePct = winRateOf(aligned),
                alignedNetPnlUsd = aligned.sumOf { it.realizedPnlUsd },
                againstOrNeutralCount = other.size,
                againstOrNeutralWinRatePct = winRateOf(other),
                againstOrNeutralNetPnlUsd = other.sumOf { it.realizedPnlUsd }
            )
        }

        val alertRows = closed
            .flatMap { trade -> trade.entrySmartAlerts.map { alert -> alert to trade } }
            .groupBy({ it.first }, { it.second })
            .map { (alert, trades) -> toBreakdownRow(alert, trades) }
            .sortedByDescending { it.tradeCount }

        return SimCalibrationReport(
            totalClosedTrades = closed.size,
            totalCancelledOrExpired = skipped,
            winCount = wins.size,
            lossCount = losses.size,
            winRatePct = winRate,
            netPnlUsd = netPnl,
            totalFeesUsd = totalFees,
            profitFactor = profitFactor,
            expectancyUsd = expectancy,
            maxDrawdownPct = maxDdPct,
            totalReturnPct = totalReturnPct,
            avgDurationMinutes = avgDuration,
            avgPlannedRr = avgPlannedRr,
            avgRealizedR = avgRealizedR,
            tp1HitRatePct = tp1HitRate,
            tp2HitRatePct = tp2HitRate,
            avgMfePct = avgMfe,
            avgMaePct = avgMae,
            equityCurve = curve,
            byProfile = breakdownBy(closed) { it.profile.storageKey },
            byPillar = byPillar,
            byScoreBucket = breakdownBy(closed) { scoreBucket(abs(it.entryScore)) },
            byRegime = breakdownBy(closed) { it.entryMarketRegime },
            bySetupStyle = breakdownBy(closed) { it.setupStyle },
            byAnchor = breakdownBy(closed) { it.setupAnchor },
            byDirection = breakdownBy(closed) { it.direction.name },
            bySmartAlert = alertRows,
            byCloseReason = breakdownBy(closed) { it.closeReason.name },
            bySessionIntegrity = breakdownBy(closed) { if (it.hadAppPause) "PAUSA_APP" else "CONTINUA" },
            filteredTrades = filtered
        )
    }

    private fun scoreBucket(absScore: Int): String = when {
        absScore >= 85 -> "85-100"
        absScore >= 70 -> "70-84"
        absScore >= 55 -> "55-69"
        else -> "45-54"
    }

    private fun breakdownBy(
        trades: List<SimulatedTrade>,
        keySelector: (SimulatedTrade) -> String
    ): List<SimBreakdownRow> = trades
        .groupBy(keySelector)
        .map { (key, group) -> toBreakdownRow(key, group) }
        .sortedByDescending { it.tradeCount }

    private fun toBreakdownRow(key: String, trades: List<SimulatedTrade>): SimBreakdownRow {
        val grossWin = trades.filter { it.realizedPnlUsd > 0.0 }.sumOf { it.realizedPnlUsd }
        val grossLossAbs = abs(trades.filter { it.realizedPnlUsd <= 0.0 }.sumOf { it.realizedPnlUsd })
        val pf = when {
            grossLossAbs > 0.0 -> grossWin / grossLossAbs
            grossWin > 0.0 -> 99.9
            else -> 0.0
        }
        return SimBreakdownRow(
            key = key,
            tradeCount = trades.size,
            winRatePct = winRateOf(trades),
            netPnlUsd = trades.sumOf { it.realizedPnlUsd },
            profitFactor = pf
        )
    }

    private fun winRateOf(trades: List<SimulatedTrade>): Double =
        if (trades.isEmpty()) 0.0 else (trades.count { it.realizedPnlUsd > 0.0 }.toDouble() / trades.size) * 100.0

    fun exportCsv(trades: List<SimulatedTrade>): String {
        val sb = StringBuilder()
        sb.appendLine(
            "id,coin,profile,direction,status,opened_at,executed_at,closed_at,style,anchor,horizon,entry_score,verdict,agreement_pct,regime,atr_pct," +
                "avg_entry,initial_sl,current_sl,tp1,tp2,planned_rr,risk_usd,qty,fees_usd,pnl_usd,close_reason," +
                "tp1_hit,mfe_pct,mae_pct,duration_min,had_app_pause,smart_alerts,pillars"
        )
        trades.forEach { t ->
            val alerts = t.entrySmartAlerts.joinToString("|")
            val pillars = t.entryPillars.joinToString("|") { "${it.type}:${it.score}(${if (it.isAvailable) "1" else "0"})" }
            sb.appendLine(
                listOf(
                    t.id,
                    t.coinSymbol,
                    t.profile.storageKey,
                    t.direction.name,
                    exportStatusLabel(t.status),
                    formatIsoTimestamp(t.createdAtMillis),
                    formatIsoTimestamp(t.enteredAtMillis),
                    formatIsoTimestamp(t.closedAtMillis),
                    t.setupStyle,
                    t.setupAnchor,
                    t.horizon,
                    t.entryScore,
                    t.entryVerdict,
                    t.entryAgreementPct,
                    t.entryMarketRegime,
                    fmt(t.entryAtrPct),
                    fmt(t.avgEntryPrice, 6),
                    fmt(t.initialStopLossPrice, 6),
                    fmt(t.currentStopLossPrice, 6),
                    fmt(t.target1Price, 6),
                    fmt(t.target2Price, 6),
                    fmt(t.plannedRiskReward),
                    fmt(t.riskAllocatedUsd),
                    fmt(t.initialQuantity, 8),
                    fmt(t.totalFeesUsd, 4),
                    fmt(t.realizedPnlUsd, 4),
                    t.closeReason.name,
                    t.tp1Hit,
                    fmt(t.mfePct),
                    fmt(t.maePct),
                    t.durationMinutes(),
                    t.hadAppPause,
                    "\"$alerts\"",
                    "\"$pillars\""
                ).joinToString(",")
            )
        }
        return sb.toString()
    }

    fun exportJson(report: SimCalibrationReport): String {
        val sb = StringBuilder()
        sb.append("{\n")
        sb.append("  \"totalClosedTrades\": ${report.totalClosedTrades},\n")
        sb.append("  \"winRatePct\": ${fmt(report.winRatePct)},\n")
        sb.append("  \"netPnlUsd\": ${fmt(report.netPnlUsd)},\n")
        sb.append("  \"profitFactor\": ${fmt(report.profitFactor)},\n")
        sb.append("  \"expectancyUsd\": ${fmt(report.expectancyUsd)},\n")
        sb.append("  \"maxDrawdownPct\": ${fmt(report.maxDrawdownPct)},\n")
        sb.append("  \"totalReturnPct\": ${fmt(report.totalReturnPct)},\n")
        sb.append("  \"avgMfePct\": ${fmt(report.avgMfePct)},\n")
        sb.append("  \"avgMaePct\": ${fmt(report.avgMaePct)},\n")
        sb.append("  \"trades\": [\n")
        report.filteredTrades.forEachIndexed { idx, t ->
            val comma = if (idx < report.filteredTrades.lastIndex) "," else ""
            val openedIso = formatIsoTimestamp(t.createdAtMillis)
            val executedJson = t.enteredAtMillis?.let { "\"${formatIsoTimestamp(it)}\"" } ?: "null"
            val closedJson = t.closedAtMillis?.let { "\"${formatIsoTimestamp(it)}\"" } ?: "null"
            sb.append(
                "    {\"id\":${t.id},\"coin\":\"${t.coinSymbol}\",\"profile\":\"${t.profile.storageKey}\"," +
                    "\"direction\":\"${t.direction.name}\",\"style\":\"${t.setupStyle}\"," +
                    "\"regime\":\"${t.entryMarketRegime}\",\"status\":\"${exportStatusLabel(t.status)}\"," +
                    "\"openedAt\":\"$openedIso\",\"openedAtMillis\":${t.createdAtMillis}," +
                    "\"executedAt\":$executedJson,\"executedAtMillis\":${t.enteredAtMillis ?: "null"}," +
                    "\"closedAt\":$closedJson,\"closedAtMillis\":${t.closedAtMillis ?: "null"}," +
                    "\"score\":${t.entryScore},\"pnlUsd\":${fmt(t.realizedPnlUsd)}," +
                    "\"mfePct\":${fmt(t.mfePct)},\"maePct\":${fmt(t.maePct)}," +
                    "\"reason\":\"${t.closeReason.name}\",\"hadAppPause\":${t.hadAppPause}}$comma\n"
            )
        }
        sb.append("  ]\n")
        sb.append("}\n")
        return sb.toString()
    }

    private fun exportStatusLabel(status: SimTradeStatus): String = when (status) {
        SimTradeStatus.ARMED -> "OPEN"
        SimTradeStatus.OPEN -> "EXECUTED"
        else -> status.name
    }

    private fun formatIsoTimestamp(millis: Long?): String {
        if (millis == null || millis <= 0L) return ""
        return Instant.ofEpochMilli(millis).toString()
    }

    private fun fmt(value: Double, decimals: Int = 2): String =
        String.format(Locale.US, "%.${decimals}f", value)
}
