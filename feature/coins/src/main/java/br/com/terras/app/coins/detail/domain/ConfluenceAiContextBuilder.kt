package br.com.terras.app.coins.detail.domain

import br.com.terras.app.common.formatLivePrice
import br.com.terras.app.common.onchain.WhaleFlowCalculator
import br.com.terras.app.market.analysis.*
import java.util.Locale

/**
 * Formats live multi-pillar trading confluence readings, smart alerts, structural setups,
 * and recent timeline transitions into a compact, high-signal context block for AI analysis.
 */
internal object ConfluenceAiContextBuilder {

    private const val MAX_RECENT_EVENTS = 3
    private const val MAX_SETUPS = 2

    fun buildSummary(
        result: TradingConfluenceResult,
        timelineEvents: List<ConfluenceTimelineEvent> = emptyList(),
        isPortuguese: Boolean = true,
        priceLocale: Locale = if (isPortuguese) Locale("pt", "BR") else Locale.US,
        usdToLocalRate: Double = 1.0,
        vsCurrency: String = "usd"
    ): String? {
        if (result.isLoadingInitial || result.activePillarCount <= 0) return null
        val safeRate = if (usdToLocalRate.isFinite() && usdToLocalRate > 0.0) usdToLocalRate else 1.0
        val formatPrice: (Double) -> String = { usd -> (usd * safeRate).formatLivePrice(priceLocale) }

        return buildString {
            val verdictLabel = formatVerdictLabel(result.verdict, isPortuguese)
            val signedScore = formatSigned(result.score)
            val rawSuffix = if (result.rawScore != result.score) {
                " (raw=${formatSigned(result.rawScore)})"
            } else {
                ""
            }
            val totalPillars = result.pillars.size.coerceAtLeast(result.activePillarCount)
            appendLine(
                "Verdict=${result.verdict.name} ($verdictLabel) | Score=$signedScore/100$rawSuffix | " +
                    "Agreement=${result.agreementPercent}% | ActivePillars=${result.activePillarCount}/$totalPillars"
            )

            if (result.hasConflict) {
                appendLine(
                    if (isPortuguese) {
                        "CONFLICT_ALERT=true (pilares ativos em divergência direcional; priorizar cautela e confirmação)"
                    } else {
                        "CONFLICT_ALERT=true (active pillars disagree directionally; prioritize caution and confirmation)"
                    }
                )
            }
            if (result.isPartialData) {
                appendLine(
                    if (isPortuguese) {
                        "PartialData=true (nem todos os pilares estavam disponíveis no momento)"
                    } else {
                        "PartialData=true (not all pillars were available at calculation time)"
                    }
                )
            }

            val availablePillars = result.pillars.filter { it.isAvailable }
            if (availablePillars.isNotEmpty()) {
                appendLine(if (isPortuguese) "Pilares ativos:" else "Active pillars:")
                availablePillars.forEach { pillar ->
                    appendLine(
                        "- ${pillar.type.name} (score=${formatSigned(pillar.score)}, weight=${pillar.effectiveWeightPercent}%): " +
                            formatPillarReason(
                                reason = pillar.reason,
                                isPortuguese = isPortuguese,
                                usdToLocalRate = safeRate,
                                vsCurrency = vsCurrency
                            )
                    )
                }
            }

            val unavailablePillars = result.pillars.filterNot { it.isAvailable }
            if (unavailablePillars.isNotEmpty()) {
                val names = unavailablePillars.joinToString(", ") { it.type.name }
                appendLine("UnavailablePillars=$names")
            }

            val plan = result.entryPlan
            val regimeParts = buildList {
                add("Regime=${plan.marketRegime.name}")
                if (plan.atrPercent > 0.0) {
                    add("ATR=${String.format(Locale.US, "%.2f", plan.atrPercent)}%")
                }
                plan.vwapPrice?.takeIf { it > 0.0 }?.let { vwap ->
                    add("VWAP=${formatPrice(vwap)}")
                }
            }
            if (regimeParts.isNotEmpty()) {
                appendLine(regimeParts.joinToString(" | "))
            }

            if (plan.smartAlerts.isNotEmpty()) {
                val alertsText = plan.smartAlerts.joinToString(", ") { formatSmartAlert(it, isPortuguese) }
                appendLine("SmartAlerts=$alertsText")
            }

            if (plan.setups.isNotEmpty()) {
                appendLine(if (isPortuguese) "Setups estruturais de confluência:" else "Confluence structural setups:")
                plan.setups.take(MAX_SETUPS).forEach { setup ->
                    val entryText = if (setup.isZoneRange) {
                        "${formatPrice(setup.entryLow)}–${formatPrice(setup.entryHigh)}"
                    } else {
                        formatPrice(setup.entryTriggerPrice)
                    }
                    val stopText = "${formatPrice(setup.stopLossPrice)} (${String.format(Locale.US, "%.2f", setup.stopDistancePct)}%)"
                    val t1Text = "${formatPrice(setup.target1Price)} (${String.format(Locale.US, "%.2f", setup.target1DistancePct)}%)"
                    val t2Text = "${formatPrice(setup.target2Price)} (${String.format(Locale.US, "%.2f", setup.target2DistancePct)}%)"
                    val flags = buildList {
                        if (setup.isRecommended) add("recommended")
                        if (setup.requiresCvdConfirmation) add("needsCvdConfirmation")
                    }.joinToString(", ")
                    val flagsSuffix = if (flags.isNotBlank()) " [$flags]" else ""
                    appendLine(
                        "- ${setup.direction.name} ${setup.style.name} (${setup.status.name}, anchor=${setup.anchor.name}): " +
                            "entry=$entryText, stop=$stopText, T1=$t1Text, T2=$t2Text, R:R=${String.format(Locale.US, "%.2f", setup.riskRewardRatio)}$flagsSuffix"
                    )
                }
            } else {
                val waitReason = plan.waitReason
                if (waitReason != null) {
                    val triggerSuffix = plan.waitPriceTrigger?.takeIf { it > 0.0 }?.let {
                        ", trigger=${formatPrice(it)}"
                    }.orEmpty()
                    appendLine("SetupStatus=WAIT (reason=${waitReason.name}$triggerSuffix)")
                }
            }

            val recentEvents = timelineEvents.take(MAX_RECENT_EVENTS).reversed()
            if (recentEvents.isNotEmpty()) {
                val trajectory = recentEvents.joinToString(" -> ") { event ->
                    "${event.verdict.name}(${formatSigned(event.score)})"
                }
                appendLine("RecentSignalTrajectory=$trajectory")
            }
        }.trim().ifBlank { null }
    }

    private fun formatSigned(value: Int): String = if (value > 0) "+$value" else value.toString()

    private fun formatVerdictLabel(verdict: TradingVerdict, isPortuguese: Boolean): String =
        when (verdict) {
            TradingVerdict.STRONG_BUY -> if (isPortuguese) "Compra Forte" else "Strong Buy"
            TradingVerdict.BUY -> if (isPortuguese) "Compra" else "Buy"
            TradingVerdict.NEUTRAL -> if (isPortuguese) "Neutro" else "Neutral"
            TradingVerdict.SELL -> if (isPortuguese) "Venda" else "Sell"
            TradingVerdict.STRONG_SELL -> if (isPortuguese) "Venda Forte" else "Strong Sell"
        }

    private fun formatPillarReason(
        reason: ConfluencePillarReason,
        isPortuguese: Boolean,
        usdToLocalRate: Double,
        vsCurrency: String
    ): String =
        when (reason) {
            is ConfluencePillarReason.TechnicalSignal -> buildString {
                append(if (reason.emaBullish) "EMA=bullish" else "EMA=bearish")
                append(", RSI=${reason.rsiValue}")
                append(", volConfirmed=${reason.volumeConfirmed}")
                if (reason.bollOverbought) append(", boll=overbought")
                if (reason.bollOversold) append(", boll=oversold")
            }

            is ConfluencePillarReason.OrderBookImbalance -> buildString {
                append("Bid=${reason.bidPercent}% vs Ask=${reason.askPercent}%")
                if (reason.hasNearbySupportWall) append(", nearbySupportWall=true")
                if (reason.hasNearbyResistanceWall) append(", nearbyResistanceWall=true")
            }

            is ConfluencePillarReason.ExecutedFlowSummary -> buildString {
                append(
                    "CVD=${
                        WhaleFlowCalculator.formatCompactCurrency(
                            amount = reason.cvdDeltaUsd,
                            usdToLocalRate = usdToLocalRate,
                            vsCurrency = vsCurrency
                        )
                    }"
                )
                append(
                    ", whaleCVD=${
                        WhaleFlowCalculator.formatCompactCurrency(
                            amount = reason.whaleCvdUsd,
                            usdToLocalRate = usdToLocalRate,
                            vsCurrency = vsCurrency
                        )
                    }"
                )
                append(
                    ", retailCVD=${
                        WhaleFlowCalculator.formatCompactCurrency(
                            amount = reason.retailCvdUsd,
                            usdToLocalRate = usdToLocalRate,
                            vsCurrency = vsCurrency
                        )
                    }"
                )
                append(", tradesPerMin=${reason.tradesPerMinute}")
                if (reason.hasSweep) {
                    append(if (reason.sweepIsBuy) ", sweep=BUY" else ", sweep=SELL")
                }
            }

            is ConfluencePillarReason.WhaleFlowImbalance ->
                "exchangeOutflow=${reason.outflowPercent}%, exchangeInflow=${reason.inflowPercent}%, txs=${reason.txCount}"

            is ConfluencePillarReason.SentimentMomentumSummary -> buildString {
                val changeStr = String.format(Locale.US, "%+.2f%%", reason.dominantChangePercent)
                append("momentum($changeStr in ${reason.dominantPeriodLabel})")
                reason.bullishVotesPercent?.let { append(", bullishVotes=$it%") }
                if (reason.extremeCaution) append(", extremeCaution=true")
            }

            ConfluencePillarReason.ChartLoading,
            ConfluencePillarReason.ChartInsufficientData,
            ConfluencePillarReason.OrderBookLoading,
            ConfluencePillarReason.OrderBookUnavailable,
            ConfluencePillarReason.ExecutedFlowLoading,
            ConfluencePillarReason.ExecutedFlowUnavailable,
            ConfluencePillarReason.WhaleFlowLoading,
            ConfluencePillarReason.WhaleFlowUnavailable,
            ConfluencePillarReason.SentimentUnavailable ->
                if (isPortuguese) "indisponível" else "unavailable"
        }

    private fun formatSmartAlert(alert: ConfluenceSmartAlert, isPortuguese: Boolean): String =
        when (alert) {
            ConfluenceSmartAlert.SPOOFING_RISK ->
                if (isPortuguese) "SPOOFING_RISK (risco de spoofing no book)" else "SPOOFING_RISK"
            ConfluenceSmartAlert.SHORT_TRAP_RISK ->
                if (isPortuguese) "SHORT_TRAP_RISK (risco de armadilha/short squeeze)" else "SHORT_TRAP_RISK"
            ConfluenceSmartAlert.BUY_ABSORPTION ->
                if (isPortuguese) "BUY_ABSORPTION (absorção compradora)" else "BUY_ABSORPTION"
            ConfluenceSmartAlert.SELL_ABSORPTION ->
                if (isPortuguese) "SELL_ABSORPTION (absorção vendedora)" else "SELL_ABSORPTION"
            ConfluenceSmartAlert.OVEREXTENDED_BUY ->
                if (isPortuguese) "OVEREXTENDED_BUY (preço esticado na compra)" else "OVEREXTENDED_BUY"
            ConfluenceSmartAlert.OVEREXTENDED_SELL ->
                if (isPortuguese) "OVEREXTENDED_SELL (preço esticado na venda)" else "OVEREXTENDED_SELL"
        }
}
