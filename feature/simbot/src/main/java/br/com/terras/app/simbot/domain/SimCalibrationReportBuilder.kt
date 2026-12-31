package br.com.terras.app.simbot.domain

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import kotlin.math.abs
import kotlin.math.sqrt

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
    val maxDrawdownDurationMinutes: Long = 0L,
    val totalReturnPct: Double,
    val sharpeRatio: Double = 0.0,
    val sortinoRatio: Double = 0.0,
    val calmarRatio: Double = 0.0,
    val sqn: Double = 0.0,
    val maxConsecutiveLosses: Int = 0,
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
    val byFillType: List<SimBreakdownRow> = emptyList(),
    val byHtfAlignment: List<SimBreakdownRow> = emptyList(),
    val filteredTrades: List<SimulatedTrade>,
    val periodStartMillis: Long? = null,
    val periodEndMillis: Long? = null
)

data class SimDailyPnlSummary(
    val date: LocalDate,
    val netPnlUsd: Double,
    val closedCount: Int,
    val winCount: Int,
    val lossCount: Int,
    val feesUsd: Double,
    val cancelledOrExpiredCount: Int
) {
    val winRatePct: Double
        get() = if (closedCount > 0) (winCount.toDouble() / closedCount) * 100.0 else 0.0
}

data class SimReportFilter(
    val coinId: String? = null,
    val profile: SimBotRiskProfile? = null,
    val direction: SimTradeDirection? = null,
    val closeReason: SimTradeCloseReason? = null,
    val onlyContinuousSessions: Boolean = false,
    val startTimeMillis: Long? = null,
    val endTimeMillis: Long? = null
)

object SimCalibrationReportBuilder {

    fun build(
        allTrades: List<SimulatedTrade>,
        initialEquityUsd: Double,
        filter: SimReportFilter = SimReportFilter(),
        htfTrendByTradeId: Map<Long, String> = emptyMap()
    ): SimCalibrationReport {
        val filtered = allTrades.filter { trade ->
            matchesNonDateFilter(trade, filter) && matchesDateRange(trade, filter.startTimeMillis, filter.endTimeMillis)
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

        // Build equity curve + max drawdown + drawdown duration + per-trade returns/streaks
        val curve = ArrayList<SimEquityPoint>(closed.size + 1)
        var runningEquity = safeInitial
        var peakEquity = safeInitial
        val startTs = closed.firstOrNull()?.enteredAtMillis ?: closed.firstOrNull()?.createdAtMillis ?: 0L
        var peakTs = startTs
        var maxDdPct = 0.0
        var maxDdDurationMs = 0L
        var currentLossStreak = 0
        var maxConsecutiveLosses = 0
        val tradeReturns = ArrayList<Double>(closed.size)
        val realizedRValues = ArrayList<Double>(closed.size)
        curve.add(SimEquityPoint(startTs, safeInitial))
        closed.forEach { trade ->
            val equityBefore = runningEquity
            val tradeReturn = if (equityBefore > 0.0) trade.realizedPnlUsd / equityBefore else 0.0
            tradeReturns.add(tradeReturn)
            val realizedR = if (trade.riskAllocatedUsd > 0.0) trade.realizedPnlUsd / trade.riskAllocatedUsd else 0.0
            realizedRValues.add(realizedR)

            if (trade.realizedPnlUsd <= 0.0) {
                currentLossStreak++
                if (currentLossStreak > maxConsecutiveLosses) {
                    maxConsecutiveLosses = currentLossStreak
                }
            } else {
                currentLossStreak = 0
            }

            val ts = trade.closedAtMillis ?: trade.createdAtMillis
            runningEquity += trade.realizedPnlUsd
            if (runningEquity >= peakEquity) {
                val underwaterMs = (ts - peakTs).coerceAtLeast(0L)
                if (runningEquity == peakEquity && underwaterMs > maxDdDurationMs && peakEquity > safeInitial - 1e-9 && maxDdPct > 0.0) {
                    maxDdDurationMs = underwaterMs
                }
                peakEquity = runningEquity
                peakTs = ts
            } else {
                val dd = if (peakEquity > 0.0) ((peakEquity - runningEquity) / peakEquity) * 100.0 else 0.0
                if (dd > maxDdPct) maxDdPct = dd
                val underwaterMs = (ts - peakTs).coerceAtLeast(0L)
                if (underwaterMs > maxDdDurationMs) maxDdDurationMs = underwaterMs
            }
            curve.add(SimEquityPoint(ts, runningEquity))
        }
        val maxDdDurationMinutes = maxDdDurationMs / 60_000L

        val sharpeRatio = computeSharpe(tradeReturns)
        val sortinoRatio = computeSortino(tradeReturns)
        val calmarRatio = if (maxDdPct > 0.0) totalReturnPct / maxDdPct else 0.0
        val sqn = computeSqn(realizedRValues)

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
            maxDrawdownDurationMinutes = maxDdDurationMinutes,
            totalReturnPct = totalReturnPct,
            sharpeRatio = sharpeRatio,
            sortinoRatio = sortinoRatio,
            calmarRatio = calmarRatio,
            sqn = sqn,
            maxConsecutiveLosses = maxConsecutiveLosses,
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
            byFillType = breakdownBy(closed) { fillTypeOf(it) },
            byHtfAlignment = breakdownBy(closed) { htfAlignmentOf(it, htfTrendByTradeId[it.id] ?: it.entryHtfTrend) },
            filteredTrades = filtered,
            periodStartMillis = filter.startTimeMillis,
            periodEndMillis = filter.endTimeMillis
        )
    }

    /**
     * Converts an inclusive [startDate]..[endDate] range in [zoneId] into inclusive epoch-millisecond bounds.
     */
    fun localDateRangeToBounds(
        startDate: LocalDate,
        endDate: LocalDate,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Pair<Long, Long> {
        val safeStart = if (startDate <= endDate) startDate else endDate
        val safeEnd = if (startDate <= endDate) endDate else startDate
        val startMs = safeStart.atStartOfDay(zoneId).toInstant().toEpochMilli()
        val endMs = safeEnd.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli() - 1L
        return startMs to endMs
    }

    /**
     * Aggregates daily P&L summaries across all matching trades (ignoring any active date filter
     * so the calendar always displays full green/red history while browsing or selecting ranges).
     */
    fun buildDailyPnlMap(
        allTrades: List<SimulatedTrade>,
        filter: SimReportFilter = SimReportFilter(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Map<LocalDate, SimDailyPnlSummary> {
        val grouped = HashMap<LocalDate, MutableList<SimulatedTrade>>()
        allTrades.forEach { trade ->
            if (!matchesNonDateFilter(trade, filter)) return@forEach
            val ts = when (trade.status) {
                SimTradeStatus.CLOSED,
                SimTradeStatus.CANCELLED,
                SimTradeStatus.EXPIRED -> trade.closedAtMillis ?: trade.createdAtMillis
                else -> return@forEach
            }
            if (ts <= 0L) return@forEach
            val date = Instant.ofEpochMilli(ts).atZone(zoneId).toLocalDate()
            grouped.getOrPut(date) { mutableListOf() }.add(trade)
        }
        return grouped.mapValues { (date, trades) ->
            val closed = trades.filter { it.status == SimTradeStatus.CLOSED }
            val wins = closed.count { it.realizedPnlUsd > 0.0 }
            val losses = closed.count { it.realizedPnlUsd <= 0.0 }
            val skipped = trades.count {
                it.status == SimTradeStatus.CANCELLED || it.status == SimTradeStatus.EXPIRED
            }
            SimDailyPnlSummary(
                date = date,
                netPnlUsd = closed.sumOf { it.realizedPnlUsd },
                closedCount = closed.size,
                winCount = wins,
                lossCount = losses,
                feesUsd = closed.sumOf { it.totalFeesUsd },
                cancelledOrExpiredCount = skipped
            )
        }
    }

    private fun matchesNonDateFilter(trade: SimulatedTrade, filter: SimReportFilter): Boolean =
        (filter.coinId == null || trade.coinId == filter.coinId) &&
            (filter.profile == null || trade.profile == filter.profile) &&
            (filter.direction == null || trade.direction == filter.direction) &&
            (filter.closeReason == null || trade.closeReason == filter.closeReason) &&
            (!filter.onlyContinuousSessions || !trade.hadAppPause)

    private fun matchesDateRange(
        trade: SimulatedTrade,
        startTimeMillis: Long?,
        endTimeMillis: Long?
    ): Boolean {
        if (startTimeMillis == null && endTimeMillis == null) return true
        val ts = when (trade.status) {
            SimTradeStatus.CLOSED,
            SimTradeStatus.CANCELLED,
            SimTradeStatus.EXPIRED -> trade.closedAtMillis ?: trade.createdAtMillis
            else -> trade.createdAtMillis
        }
        val afterStart = startTimeMillis == null || ts >= startTimeMillis
        val beforeEnd = endTimeMillis == null || ts <= endTimeMillis
        return afterStart && beforeEnd
    }

    private fun computeSharpe(returns: List<Double>): Double {
        if (returns.size < 2) return 0.0
        val mean = returns.average()
        val variance = returns.sumOf { (it - mean) * (it - mean) } / (returns.size - 1)
        val stdDev = sqrt(variance)
        return if (stdDev > 1e-12 && stdDev.isFinite()) mean / stdDev else 0.0
    }

    private fun computeSortino(returns: List<Double>): Double {
        if (returns.size < 2) return 0.0
        val mean = returns.average()
        val downsideVariance = returns.sumOf { r -> if (r < 0.0) r * r else 0.0 } / returns.size
        val downsideDev = sqrt(downsideVariance)
        return if (downsideDev > 1e-12 && downsideDev.isFinite()) mean / downsideDev else 0.0
    }

    private fun computeSqn(rValues: List<Double>): Double {
        if (rValues.size < 2) return 0.0
        val mean = rValues.average()
        val variance = rValues.sumOf { (it - mean) * (it - mean) } / (rValues.size - 1)
        val stdDev = sqrt(variance)
        return if (stdDev > 1e-12 && stdDev.isFinite()) sqrt(rValues.size.toDouble()) * (mean / stdDev) else 0.0
    }

    private fun fillTypeOf(trade: SimulatedTrade): String {
        val entered = trade.enteredAtMillis ?: return "UNKNOWN"
        val latencyMs = (entered - trade.createdAtMillis).coerceAtLeast(0L)
        return if (latencyMs < 1_000L) "INSTANT" else "DELAYED"
    }

    private fun htfAlignmentOf(trade: SimulatedTrade, rawHtfTrend: String?): String {
        val trend = rawHtfTrend?.trim()?.uppercase(Locale.US) ?: return "UNKNOWN"
        return when (trend) {
            "BULLISH" -> if (trade.direction == SimTradeDirection.LONG) "ALIGNED" else "COUNTER"
            "BEARISH" -> if (trade.direction == SimTradeDirection.SHORT) "ALIGNED" else "COUNTER"
            "NEUTRAL" -> "NEUTRAL"
            else -> "UNKNOWN"
        }
    }

    private fun scoreBucket(absScore: Int): String = when {
        absScore >= 85 -> "85-100"
        absScore >= 70 -> "70-84"
        absScore >= 55 -> "55-69"
        absScore >= 45 -> "45-54"
        absScore >= 35 -> "35-44"
        absScore >= 30 -> "30-34"
        else -> "<30"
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

    fun exportCsv(
        trades: List<SimulatedTrade>,
        terminalEventByTradeId: Map<Long, SimulatedTradeEvent> = emptyMap()
    ): String {
        val sb = StringBuilder()
        sb.appendLine(
            "id,coin,profile,direction,status,opened_at,executed_at,closed_at,style,anchor,horizon,entry_score,verdict,agreement_pct,regime,atr_pct," +
                "avg_entry,initial_sl,current_sl,tp1,tp2,planned_rr,risk_usd,qty,fees_usd,pnl_usd,close_reason," +
                "tp1_hit,mfe_pct,mae_pct,duration_min,had_app_pause,smart_alerts,pillars,close_price,close_distance_pct,event_detail,htf_trend,htf_alignment"
        )
        trades.forEach { t ->
            val alerts = t.entrySmartAlerts.joinToString("|")
            val pillars = t.entryPillars.joinToString("|") { "${it.type}:${it.score}(${if (it.isAvailable) "1" else "0"})" }
            val isNonFilled = t.status == SimTradeStatus.CANCELLED || t.status == SimTradeStatus.EXPIRED
            val terminalEvent = if (isNonFilled) terminalEventByTradeId[t.id] else null
            val closePrice = (t.closePrice ?: terminalEvent?.price)?.takeIf { it.isFinite() && it > 0.0 }
            val closeDistancePct = computeEventDistancePct(t.avgEntryPrice, closePrice)
            val eventDetail = terminalEvent?.detail?.takeIf { it.isNotBlank() }.orEmpty()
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
                    "\"$pillars\"",
                    closePrice?.let { fmt(it, 6) }.orEmpty(),
                    closeDistancePct?.let { fmt(it, 2) }.orEmpty(),
                    csvQuote(eventDetail),
                    t.entryHtfTrend,
                    htfAlignmentOf(t, t.entryHtfTrend)
                ).joinToString(",")
            )
        }
        return sb.toString()
    }

    fun exportJson(
        report: SimCalibrationReport,
        terminalEventByTradeId: Map<Long, SimulatedTradeEvent> = emptyMap()
    ): String {
        val sb = StringBuilder()
        sb.append("{\n")
        if (report.periodStartMillis != null) {
            sb.append("  \"periodStart\": \"${formatIsoTimestamp(report.periodStartMillis)}\",\n")
        }
        if (report.periodEndMillis != null) {
            sb.append("  \"periodEnd\": \"${formatIsoTimestamp(report.periodEndMillis)}\",\n")
        }
        sb.append("  \"totalClosedTrades\": ${report.totalClosedTrades},\n")
        sb.append("  \"totalCancelledOrExpired\": ${report.totalCancelledOrExpired},\n")
        sb.append("  \"winCount\": ${report.winCount},\n")
        sb.append("  \"lossCount\": ${report.lossCount},\n")
        sb.append("  \"winRatePct\": ${fmt(report.winRatePct)},\n")
        sb.append("  \"netPnlUsd\": ${fmt(report.netPnlUsd)},\n")
        sb.append("  \"totalFeesUsd\": ${fmt(report.totalFeesUsd, 4)},\n")
        sb.append("  \"profitFactor\": ${fmt(report.profitFactor)},\n")
        sb.append("  \"expectancyUsd\": ${fmt(report.expectancyUsd)},\n")
        sb.append("  \"maxDrawdownPct\": ${fmt(report.maxDrawdownPct)},\n")
        sb.append("  \"maxDrawdownDurationMinutes\": ${report.maxDrawdownDurationMinutes},\n")
        sb.append("  \"totalReturnPct\": ${fmt(report.totalReturnPct)},\n")
        sb.append("  \"sharpeRatio\": ${fmt(report.sharpeRatio, 4)},\n")
        sb.append("  \"sortinoRatio\": ${fmt(report.sortinoRatio, 4)},\n")
        sb.append("  \"calmarRatio\": ${fmt(report.calmarRatio, 4)},\n")
        sb.append("  \"sqn\": ${fmt(report.sqn, 4)},\n")
        sb.append("  \"maxConsecutiveLosses\": ${report.maxConsecutiveLosses},\n")
        sb.append("  \"avgDurationMinutes\": ${fmt(report.avgDurationMinutes)},\n")
        sb.append("  \"avgPlannedRr\": ${fmt(report.avgPlannedRr)},\n")
        sb.append("  \"avgRealizedR\": ${fmt(report.avgRealizedR)},\n")
        sb.append("  \"tp1HitRatePct\": ${fmt(report.tp1HitRatePct)},\n")
        sb.append("  \"tp2HitRatePct\": ${fmt(report.tp2HitRatePct)},\n")
        sb.append("  \"avgMfePct\": ${fmt(report.avgMfePct)},\n")
        sb.append("  \"avgMaePct\": ${fmt(report.avgMaePct)},\n")
        sb.append("  \"bySetupStyle\": ${formatBreakdownJson(report.bySetupStyle)},\n")
        sb.append("  \"byRegime\": ${formatBreakdownJson(report.byRegime)},\n")
        sb.append("  \"byCloseReason\": ${formatBreakdownJson(report.byCloseReason)},\n")
        sb.append("  \"byScoreBucket\": ${formatBreakdownJson(report.byScoreBucket)},\n")
        sb.append("  \"byFillType\": ${formatBreakdownJson(report.byFillType)},\n")
        sb.append("  \"byHtfAlignment\": ${formatBreakdownJson(report.byHtfAlignment)},\n")
        sb.append("  \"trades\": [\n")
        report.filteredTrades.forEachIndexed { idx, t ->
            val comma = if (idx < report.filteredTrades.lastIndex) "," else ""
            val openedIso = formatIsoTimestamp(t.createdAtMillis)
            val executedJson = t.enteredAtMillis?.let { "\"${formatIsoTimestamp(it)}\"" } ?: "null"
            val closedJson = t.closedAtMillis?.let { "\"${formatIsoTimestamp(it)}\"" } ?: "null"
            val fillLatencyMs = t.enteredAtMillis?.let { (it - t.createdAtMillis).coerceAtLeast(0L) }
            val isNonFilled = t.status == SimTradeStatus.CANCELLED || t.status == SimTradeStatus.EXPIRED
            val terminalEvent = if (isNonFilled) terminalEventByTradeId[t.id] else null
            val closePrice = (t.closePrice ?: terminalEvent?.price)?.takeIf { it.isFinite() && it > 0.0 }
            val closePriceJson = closePrice?.let { fmt(it, 6) } ?: "null"
            val eventDistanceJson = computeEventDistancePct(t.avgEntryPrice, closePrice)?.let { fmt(it, 2) } ?: "null"
            val eventDetailJson = terminalEvent?.detail?.takeIf { it.isNotBlank() }?.let { "\"${escapeJson(it)}\"" } ?: "null"
            sb.append(
                "    {\"id\":${t.id},\"coin\":\"${t.coinSymbol}\",\"profile\":\"${t.profile.storageKey}\"," +
                    "\"direction\":\"${t.direction.name}\",\"style\":\"${t.setupStyle}\"," +
                    "\"anchor\":\"${t.setupAnchor}\",\"regime\":\"${t.entryMarketRegime}\"," +
                    "\"status\":\"${exportStatusLabel(t.status)}\"," +
                    "\"openedAt\":\"$openedIso\",\"openedAtMillis\":${t.createdAtMillis}," +
                    "\"executedAt\":$executedJson,\"executedAtMillis\":${t.enteredAtMillis ?: "null"}," +
                    "\"closedAt\":$closedJson,\"closedAtMillis\":${t.closedAtMillis ?: "null"}," +
                    "\"fillLatencyMs\":${fillLatencyMs ?: "null"}," +
                    "\"score\":${t.entryScore},\"atrPct\":${fmt(t.entryAtrPct)}," +
                    "\"avgEntry\":${fmt(t.avgEntryPrice, 6)},\"closePrice\":$closePriceJson," +
                    "\"eventDistancePct\":$eventDistanceJson," +
                    "\"initialSl\":${fmt(t.initialStopLossPrice, 6)}," +
                    "\"currentSl\":${fmt(t.currentStopLossPrice, 6)},\"tp1\":${fmt(t.target1Price, 6)}," +
                    "\"tp2\":${fmt(t.target2Price, 6)},\"plannedRr\":${fmt(t.plannedRiskReward)}," +
                    "\"riskUsd\":${fmt(t.riskAllocatedUsd)},\"feesUsd\":${fmt(t.totalFeesUsd, 4)}," +
                    "\"tp1Hit\":${t.tp1Hit},\"pnlUsd\":${fmt(t.realizedPnlUsd)}," +
                    "\"mfePct\":${fmt(t.mfePct)},\"maePct\":${fmt(t.maePct)}," +
                    "\"reason\":\"${t.closeReason.name}\",\"eventDetail\":$eventDetailJson," +
                    "\"htfTrend\":\"${escapeJson(t.entryHtfTrend)}\",\"htfAlignment\":\"${htfAlignmentOf(t, t.entryHtfTrend)}\"," +
                    "\"hadAppPause\":${t.hadAppPause}}$comma\n"
            )
        }
        sb.append("  ]\n")
        sb.append("}\n")
        return sb.toString()
    }

    private fun computeEventDistancePct(entryPrice: Double, closePrice: Double?): Double? {
        if (closePrice == null || !closePrice.isFinite() || closePrice <= 0.0) return null
        if (!entryPrice.isFinite() || entryPrice <= 0.0) return null
        return ((closePrice - entryPrice) / entryPrice) * 100.0
    }

    private fun csvQuote(raw: String): String =
        if (raw.isEmpty()) "" else "\"${raw.replace("\"", "\"\"").replace("\n", " ").replace("\r", " ")}\""

    private fun escapeJson(raw: String): String = raw
        .replace("\\", "\\\\")
        .replace("\"", "\\\"")
        .replace("\n", "\\n")
        .replace("\r", "\\r")

    private fun formatBreakdownJson(rows: List<SimBreakdownRow>): String =
        rows.joinToString(prefix = "[", postfix = "]") { r ->
            "{\"key\":\"${r.key}\",\"count\":${r.tradeCount},\"winRatePct\":${fmt(r.winRatePct)}," +
                "\"netPnlUsd\":${fmt(r.netPnlUsd)},\"profitFactor\":${fmt(r.profitFactor)}}"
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
