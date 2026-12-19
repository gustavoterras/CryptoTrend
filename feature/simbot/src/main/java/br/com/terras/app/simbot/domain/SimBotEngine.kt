package br.com.terras.app.simbot.domain

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

data class SimPositionSizingResult(
    val riskAllocatedUsd: Double,
    val quantity: Double,
    val notionalUsd: Double
)

data class SimEngineTransitionResult(
    val updatedAccount: SimBotAccount,
    val updatedTrade: SimulatedTrade,
    val ledgerEntries: List<SimulatedLedgerEntry> = emptyList(),
    val events: List<SimulatedTradeEvent> = emptyList(),
    val notification: SimBotNotificationEvent? = null,
    val shouldPersist: Boolean = true
)

data class SimSetupEvaluation(
    val setup: SimSetupCandidateInput? = null,
    val skipReason: SimSetupSkipReason? = null
)

data class SimOrderRenewalResult(
    val cancelTransition: SimEngineTransitionResult,
    val armTransition: SimEngineTransitionResult
)

/**
 * Pure, deterministic simulation engine for Long & Short confluence day trades.
 * Contains zero Android/Room dependencies so every rule is 100% unit-testable.
 */
object SimBotEngine {

    fun selectEligibleSetup(
        signal: SimConfluenceSignalInput,
        profile: SimBotRiskProfile,
        activeTrades: List<SimulatedTrade>,
        lastClosedAtMillis: Long?,
        nowMillis: Long
    ): SimSetupCandidateInput? = evaluateSetupWithReason(
        signal = signal,
        profile = profile,
        activeTrades = activeTrades,
        lastClosedAtMillis = lastClosedAtMillis,
        nowMillis = nowMillis
    ).setup

    fun evaluateSetupWithReason(
        signal: SimConfluenceSignalInput,
        profile: SimBotRiskProfile,
        activeTrades: List<SimulatedTrade>,
        lastClosedAtMillis: Long?,
        nowMillis: Long
    ): SimSetupEvaluation {
        if (signal.isLoadingInitial || !signal.currentPriceUsd.isFinite() || signal.currentPriceUsd <= 0.0) {
            return SimSetupEvaluation(skipReason = SimSetupSkipReason.NO_SETUPS)
        }
        val spec = SimBotProfileMatrix.specFor(profile)

        // Max active (armed/open/partial) trades per coin for this profile
        val coinActiveTrades = activeTrades.filter { it.coinId == signal.coinId && it.status.isActive }
        if (coinActiveTrades.size >= spec.maxActiveTradesPerCoin) {
            return SimSetupEvaluation(skipReason = SimSetupSkipReason.ACTIVE_TRADE_ON_COIN)
        }
        // Keep at most 1 pending ARMED order per coin so the bot never stacks duplicate limits
        if (coinActiveTrades.any { it.status == SimTradeStatus.ARMED }) {
            return SimSetupEvaluation(skipReason = SimSetupSkipReason.ACTIVE_TRADE_ON_COIN)
        }
        // Max concurrent positions across portfolio for this profile
        if (activeTrades.count { it.status.isActive } >= spec.maxConcurrentPositions) {
            return SimSetupEvaluation(skipReason = SimSetupSkipReason.MAX_CONCURRENT_POSITIONS)
        }
        // Cooldown after last closed trade on this coin
        if (lastClosedAtMillis != null && (nowMillis - lastClosedAtMillis) < spec.cooldownMillis) {
            return SimSetupEvaluation(skipReason = SimSetupSkipReason.COOLDOWN_ACTIVE)
        }
        // Minimum absolute confluence score magnitude
        if (abs(signal.score) < spec.minScore) {
            return SimSetupEvaluation(skipReason = SimSetupSkipReason.SCORE_BELOW_MIN)
        }
        // Avoid conflicting signals for Conservative/Moderate
        if (signal.hasConflict && profile != SimBotRiskProfile.ADVANCED) {
            return SimSetupEvaluation(skipReason = SimSetupSkipReason.CONFLICT_DETECTED)
        }
        // Block setups when profile-forbidden smart alerts are active
        if (signal.smartAlerts.any { it in spec.blockedAlerts }) {
            return SimSetupEvaluation(skipReason = SimSetupSkipReason.BLOCKED_SMART_ALERT)
        }
        if (signal.setups.isEmpty()) {
            return SimSetupEvaluation(skipReason = SimSetupSkipReason.NO_SETUPS)
        }

        val directionMatched = signal.setups.filter { setup ->
            when (setup.direction) {
                SimTradeDirection.LONG -> signal.score > 0
                SimTradeDirection.SHORT -> signal.score < 0
            }
        }
        if (directionMatched.isEmpty()) {
            return SimSetupEvaluation(skipReason = SimSetupSkipReason.INVALID_GEOMETRY)
        }

        val statusMatched = directionMatched.filter { setup ->
            setup.status.equals("READY", ignoreCase = true) ||
                (spec.allowConditionalStatus && setup.status.equals("CONDITIONAL", ignoreCase = true))
        }
        if (statusMatched.isEmpty()) {
            return SimSetupEvaluation(skipReason = SimSetupSkipReason.NO_ELIGIBLE_STATUS)
        }

        val styleMatched = statusMatched.filter { setup ->
            spec.allowBreakout || setup.style.equals("CONSERVATIVE_PULLBACK", ignoreCase = true)
        }
        if (styleMatched.isEmpty()) {
            return SimSetupEvaluation(skipReason = SimSetupSkipReason.STYLE_NOT_ALLOWED)
        }

        val rrMatched = styleMatched.filter { setup ->
            setup.riskRewardRatio >= spec.minRiskReward
        }
        if (rrMatched.isEmpty()) {
            return SimSetupEvaluation(skipReason = SimSetupSkipReason.RR_BELOW_MIN)
        }

        val geometryMatched = rrMatched.filter(::isSetupGeometryValid)
        if (geometryMatched.isEmpty()) {
            return SimSetupEvaluation(skipReason = SimSetupSkipReason.INVALID_GEOMETRY)
        }

        val maxEntryDistancePct = calculateMaxEntryDistancePct(
            profile = profile,
            atrPercent = signal.atrPercent,
            marketRegime = signal.marketRegime,
            smartAlerts = signal.smartAlerts
        )
        val distanceMatched = geometryMatched.filter { setup ->
            val distancePct = (abs(setup.entryTriggerPrice - signal.currentPriceUsd) / signal.currentPriceUsd) * 100.0
            distancePct <= maxEntryDistancePct
        }
        if (distanceMatched.isEmpty()) {
            return SimSetupEvaluation(skipReason = SimSetupSkipReason.ENTRY_TOO_FAR)
        }

        // Prevent stacking a duplicate entry directly on top of an already-open position in the same direction
        val openOnCoin = coinActiveTrades.filter { it.status.isPositionOpen }
        val nonDuplicateMatched = distanceMatched.filter { candidate ->
            openOnCoin.none { existing ->
                existing.direction == candidate.direction &&
                    existing.avgEntryPrice > 0.0 &&
                    (abs(candidate.entryTriggerPrice - existing.avgEntryPrice) / existing.avgEntryPrice) * 100.0 < spec.renewShiftMinPct
            }
        }
        if (nonDuplicateMatched.isEmpty()) {
            return SimSetupEvaluation(skipReason = SimSetupSkipReason.ACTIVE_TRADE_ON_COIN)
        }

        val best = nonDuplicateMatched
            .sortedWith(
                compareByDescending<SimSetupCandidateInput> { it.status.equals("READY", ignoreCase = true) }
                    .thenByDescending { it.isRecommended }
                    .thenByDescending { it.style.equals("CONSERVATIVE_PULLBACK", ignoreCase = true) }
                    .thenBy { abs(it.entryTriggerPrice - signal.currentPriceUsd) }
                    .thenByDescending { it.riskRewardRatio }
            )
            .firstOrNull()

        return SimSetupEvaluation(setup = best)
    }

    /**
     * Volatility-adaptive maximum limit entry distance (% from spot) for short-term execution.
     * Stays tight during calm/ranging conditions for realistic fill rates, and expands moderately
     * when volatility spikes or heavy order book absorption/squeeze regimes are active.
     */
    fun calculateMaxEntryDistancePct(
        profile: SimBotRiskProfile,
        atrPercent: Double,
        marketRegime: String,
        smartAlerts: List<String>
    ): Double {
        val spec = SimBotProfileMatrix.specFor(profile)
        val safeAtr = atrPercent.takeIf { it.isFinite() && it > 0.0 } ?: 1.0
        val isHighVolOrActiveBook = safeAtr >= 2.2 ||
            marketRegime.equals("SQUEEZE_BREAKOUT", ignoreCase = true) ||
            smartAlerts.any {
                it == "OVEREXTENDED_BUY" ||
                    it == "OVEREXTENDED_SELL" ||
                    it == "BUY_ABSORPTION" ||
                    it == "SELL_ABSORPTION"
            }
        val volatilityScale = if (isHighVolOrActiveBook) 1.35 else 1.0
        val cap = if (isHighVolOrActiveBook) spec.highVolMaxEntryDistancePctCap else spec.maxEntryDistancePctCap
        return max(0.6, safeAtr * spec.maxEntryDistanceAtrMultiple * volatilityScale).coerceAtMost(cap)
    }

    private fun isSetupGeometryValid(setup: SimSetupCandidateInput): Boolean {
        if (
            !setup.entryTriggerPrice.isFinite() || setup.entryTriggerPrice <= 0.0 ||
            !setup.stopLossPrice.isFinite() || setup.stopLossPrice <= 0.0 ||
            !setup.target1Price.isFinite() || setup.target1Price <= 0.0 ||
            !setup.target2Price.isFinite() || setup.target2Price <= 0.0
        ) {
            return false
        }
        return when (setup.direction) {
            SimTradeDirection.LONG ->
                setup.stopLossPrice < setup.entryTriggerPrice &&
                    setup.target1Price > setup.entryTriggerPrice &&
                    setup.target2Price >= setup.target1Price
            SimTradeDirection.SHORT ->
                setup.stopLossPrice > setup.entryTriggerPrice &&
                    setup.target1Price < setup.entryTriggerPrice &&
                    setup.target2Price <= setup.target1Price
        }
    }

    /**
     * Risk-based position sizing anchored to current liquid cash ([availableCashUsd]):
     * qty = (availableCash * riskPerTradePct) / |entry - stopLoss|,
     * capped by profile maxExposurePct * availableCash (e.g., 50% of remaining liquid on each
     * sequential order under Advanced, 35% Moderate, 25% Conservative) and fee-adjusted cash.
     * This guarantees sequential orders never exhaust 100% of the user's liquid balance.
     */
    fun calculatePositionSizing(
        equityUsd: Double,
        availableCashUsd: Double,
        profile: SimBotRiskProfile,
        entryPrice: Double,
        stopLossPrice: Double
    ): SimPositionSizingResult? {
        if (
            !equityUsd.isFinite() || equityUsd <= 0.0 ||
            !availableCashUsd.isFinite() || availableCashUsd <= 0.0 ||
            !entryPrice.isFinite() || entryPrice <= 0.0 ||
            !stopLossPrice.isFinite() || stopLossPrice <= 0.0
        ) {
            return null
        }
        val riskPerUnit = abs(entryPrice - stopLossPrice)
        if (riskPerUnit <= entryPrice * 1e-6) return null

        val spec = SimBotProfileMatrix.specFor(profile)
        val liquidBaseUsd = min(equityUsd, availableCashUsd)
        val targetRiskUsd = liquidBaseUsd * spec.riskPerTradePct
        val rawQty = targetRiskUsd / riskPerUnit
        val rawNotional = rawQty * entryPrice

        // Reserve room for entry fee and cap each order to profile maxExposurePct of current liquid cash
        val maxNotionalByCash = availableCashUsd / (1.0 + spec.feeRate)
        val maxNotionalByExposure = liquidBaseUsd * spec.maxExposurePct
        val cappedNotional = min(rawNotional, min(maxNotionalByCash, maxNotionalByExposure))
        // Scale dust floor down for small balances so sequential orders still arm proportionally
        val minOrderUsd = if (liquidBaseUsd < 100.0) 1.0 else 10.0
        if (cappedNotional < minOrderUsd) return null

        val finalQty = cappedNotional / entryPrice
        val actualRiskUsd = finalQty * riskPerUnit
        return SimPositionSizingResult(
            riskAllocatedUsd = actualRiskUsd,
            quantity = finalQty,
            notionalUsd = cappedNotional
        )
    }

    fun armTrade(
        account: SimBotAccount,
        signal: SimConfluenceSignalInput,
        setup: SimSetupCandidateInput,
        nowMillis: Long
    ): SimEngineTransitionResult? {
        val sizing = calculatePositionSizing(
            equityUsd = account.totalRealizedEquityUsd,
            availableCashUsd = account.cashAvailableUsd,
            profile = account.profile,
            entryPrice = setup.entryTriggerPrice,
            stopLossPrice = setup.stopLossPrice
        ) ?: return null

        val spec = SimBotProfileMatrix.specFor(account.profile)
        val vwapDistPct = signal.vwapPrice
            ?.takeIf { it.isFinite() && it > 0.0 }
            ?.let { ((signal.currentPriceUsd - it) / it) * 100.0 }

        val trade = SimulatedTrade(
            id = 0L,
            coinId = signal.coinId,
            coinSymbol = signal.coinSymbol.uppercase(),
            coinName = signal.coinName,
            coinImageUrl = signal.coinImageUrl,
            profile = account.profile,
            direction = setup.direction,
            status = SimTradeStatus.ARMED,
            setupStyle = setup.style,
            setupAnchor = setup.anchor,
            horizon = signal.horizon,
            entryLow = setup.entryLow,
            entryHigh = setup.entryHigh,
            entryTriggerPrice = setup.entryTriggerPrice,
            avgEntryPrice = setup.entryTriggerPrice,
            initialStopLossPrice = setup.stopLossPrice,
            currentStopLossPrice = setup.stopLossPrice,
            target1Price = setup.target1Price,
            target2Price = setup.target2Price,
            plannedRiskReward = setup.riskRewardRatio,
            riskAllocatedUsd = sizing.riskAllocatedUsd,
            initialQuantity = sizing.quantity,
            remainingQuantity = sizing.quantity,
            reservedMarginUsd = 0.0, // Reserved on actual entry fill
            totalFeesUsd = 0.0,
            realizedPnlUsd = 0.0,
            closePrice = null,
            closeReason = SimTradeCloseReason.NONE,
            tp1Hit = false,
            tp1FillPrice = null,
            tp1FilledAtMillis = null,
            createdAtMillis = nowMillis,
            enteredAtMillis = null,
            closedAtMillis = null,
            expiresAtMillis = nowMillis + spec.expirationMillis,
            lastObservedPrice = signal.currentPriceUsd,
            mfePct = 0.0,
            maePct = 0.0,
            hadAppPause = false,
            entryScore = signal.score,
            entryVerdict = signal.verdict,
            entryAgreementPct = signal.agreementPercent,
            entryMarketRegime = signal.marketRegime,
            entryAtrPct = signal.atrPercent,
            entryVwapDistancePct = vwapDistPct,
            entrySmartAlerts = signal.smartAlerts,
            entryPillars = signal.pillars,
            tp1Fraction = spec.tp1Fraction,
            isArchivedSession = false
        )

        val event = SimulatedTradeEvent(
            tradeId = 0L,
            type = SimTradeEventType.ARMED,
            price = setup.entryTriggerPrice,
            detail = "${setup.direction.name} ${setup.style} (Score ${signal.score}, Risco $${formatTinyUsd(sizing.riskAllocatedUsd)})",
            timestampMillis = nowMillis
        )

        return SimEngineTransitionResult(
            updatedAccount = account.copy(updatedAtMillis = nowMillis),
            updatedTrade = trade,
            ledgerEntries = emptyList(),
            events = listOf(event),
            notification = SimBotNotificationEvent.TradeArmed(
                symbol = trade.coinSymbol,
                direction = trade.direction,
                entryPrice = trade.entryTriggerPrice
            )
        )
    }

    /**
     * Evaluates whether an existing unfilled [SimTradeStatus.ARMED] order should be cancelled
     * and renewed at a fresher confluence entry point:
     * - Same direction: spot moved away past profile drift threshold AND the fresh setup
     *   offers a meaningfully closer entry price moving toward spot (prevents missing rallies/drops).
     * - Opposite direction: fresh eligible confluence setup cleanly flipped side.
     *
     * Guards against churn via minimum order age and minimum entry shift thresholds, and never
     * cancels the old order unless the replacement sizes and passes every entry filter.
     */
    fun evaluateArmedOrderRenewal(
        account: SimBotAccount,
        existingTrade: SimulatedTrade,
        signal: SimConfluenceSignalInput,
        activeTrades: List<SimulatedTrade>,
        nowMillis: Long
    ): SimOrderRenewalResult? {
        if (existingTrade.status != SimTradeStatus.ARMED) return null
        if (existingTrade.coinId != signal.coinId) return null
        val spot = signal.currentPriceUsd
        if (!spot.isFinite() || spot <= 0.0) return null

        val spec = SimBotProfileMatrix.specFor(account.profile)
        if ((nowMillis - existingTrade.createdAtMillis) < spec.renewMinAgeMillis) return null

        val otherActiveTrades = activeTrades.filterNot { it.id == existingTrade.id }
        val freshEval = evaluateSetupWithReason(
            signal = signal,
            profile = account.profile,
            activeTrades = otherActiveTrades,
            lastClosedAtMillis = null,
            nowMillis = nowMillis
        )
        val newSetup = freshEval.setup ?: return null

        val oldEntry = existingTrade.entryTriggerPrice
        if (!oldEntry.isFinite() || oldEntry <= 0.0) return null

        val maxEntryDistancePct = calculateMaxEntryDistancePct(
            profile = account.profile,
            atrPercent = signal.atrPercent,
            marketRegime = signal.marketRegime,
            smartAlerts = signal.smartAlerts
        )
        val oldDistancePct = (abs(oldEntry - spot) / spot) * 100.0
        val newDistancePct = (abs(newSetup.entryTriggerPrice - spot) / spot) * 100.0
        val shiftPct = (abs(newSetup.entryTriggerPrice - oldEntry) / oldEntry) * 100.0
        val driftThresholdPct = max(spec.renewDriftMinPct, maxEntryDistancePct * 0.55)

        val isSameDirectionTrailing = newSetup.direction == existingTrade.direction &&
            when (existingTrade.direction) {
                SimTradeDirection.LONG ->
                    spot > oldEntry && newSetup.entryTriggerPrice > oldEntry
                SimTradeDirection.SHORT ->
                    spot < oldEntry && newSetup.entryTriggerPrice < oldEntry
            } &&
            oldDistancePct >= driftThresholdPct &&
            newDistancePct < oldDistancePct &&
            shiftPct >= spec.renewShiftMinPct

        val isDirectionReversed = newSetup.direction != existingTrade.direction

        if (!isSameDirectionTrailing && !isDirectionReversed) return null

        val cancelAccount = account.copy(updatedAtMillis = nowMillis)
        val armedTransition = armTrade(
            account = cancelAccount,
            signal = signal,
            setup = newSetup,
            nowMillis = nowMillis
        ) ?: return null

        val reasonDetail = if (isDirectionReversed) {
            "Ordem renovada: direção invertida (${existingTrade.direction.name} → ${newSetup.direction.name}) · nova entrada $${formatTinyUsd(newSetup.entryTriggerPrice)}"
        } else {
            "Ordem renovada: preço afastou ${String.format(java.util.Locale.US, "%.2f", oldDistancePct)}% · nova entrada $${formatTinyUsd(newSetup.entryTriggerPrice)}"
        }
        val cancelTransition = SimEngineTransitionResult(
            updatedAccount = cancelAccount,
            updatedTrade = existingTrade.copy(
                status = SimTradeStatus.CANCELLED,
                closeReason = SimTradeCloseReason.REPLACED,
                closePrice = spot,
                closedAtMillis = nowMillis,
                lastObservedPrice = spot
            ),
            events = listOf(
                SimulatedTradeEvent(
                    tradeId = existingTrade.id,
                    type = SimTradeEventType.CANCELLED,
                    price = spot,
                    detail = reasonDetail,
                    timestampMillis = nowMillis
                )
            )
        )
        val replacedNotification = SimBotNotificationEvent.TradeReplaced(
            symbol = armedTransition.updatedTrade.coinSymbol,
            direction = armedTransition.updatedTrade.direction,
            oldEntryPrice = oldEntry,
            newEntryPrice = newSetup.entryTriggerPrice
        )
        return SimOrderRenewalResult(
            cancelTransition = cancelTransition,
            armTransition = armedTransition.copy(notification = replacedNotification)
        )
    }

    fun onPriceTick(
        account: SimBotAccount,
        trade: SimulatedTrade,
        currentPrice: Double,
        nowMillis: Long,
        feeRate: Double = SimBotProfileMatrix.specFor(trade.profile).feeRate
    ): SimEngineTransitionResult? {
        if (!currentPrice.isFinite() || currentPrice <= 0.0 || !trade.status.isActive) {
            return null
        }

        return when (trade.status) {
            SimTradeStatus.ARMED -> evaluateArmedTrade(account, trade, currentPrice, nowMillis, feeRate)
            SimTradeStatus.OPEN -> evaluateOpenTrade(account, trade, currentPrice, nowMillis, feeRate)
            SimTradeStatus.PARTIAL_TP1 -> evaluatePartialTp1Trade(account, trade, currentPrice, nowMillis, feeRate)
            else -> null
        }
    }

    private fun evaluateArmedTrade(
        account: SimBotAccount,
        trade: SimulatedTrade,
        price: Double,
        nowMillis: Long,
        feeRate: Double
    ): SimEngineTransitionResult? {
        // Expire stale pending setup
        if (nowMillis >= trade.expiresAtMillis) {
            return SimEngineTransitionResult(
                updatedAccount = account.copy(updatedAtMillis = nowMillis),
                updatedTrade = trade.copy(
                    status = SimTradeStatus.EXPIRED,
                    closeReason = SimTradeCloseReason.EXPIRED,
                    closePrice = price,
                    closedAtMillis = nowMillis,
                    lastObservedPrice = price
                ),
                events = listOf(
                    SimulatedTradeEvent(
                        tradeId = trade.id,
                        type = SimTradeEventType.EXPIRED,
                        price = price,
                        detail = "Setup expirou sem atingir a entrada",
                        timestampMillis = nowMillis
                    )
                )
            )
        }

        // Invalidate if price already hit stop loss before triggering entry
        val invalidatedByStop = when (trade.direction) {
            SimTradeDirection.LONG -> price <= trade.initialStopLossPrice
            SimTradeDirection.SHORT -> price >= trade.initialStopLossPrice
        }
        if (invalidatedByStop) {
            return SimEngineTransitionResult(
                updatedAccount = account.copy(updatedAtMillis = nowMillis),
                updatedTrade = trade.copy(
                    status = SimTradeStatus.CANCELLED,
                    closeReason = SimTradeCloseReason.SIGNAL_INVALIDATED,
                    closePrice = price,
                    closedAtMillis = nowMillis,
                    lastObservedPrice = price
                ),
                events = listOf(
                    SimulatedTradeEvent(
                        tradeId = trade.id,
                        type = SimTradeEventType.CANCELLED,
                        price = price,
                        detail = "Setup invalidado antes da entrada (tocou Stop)",
                        timestampMillis = nowMillis
                    )
                )
            )
        }

        // Cancel runaway armed orders that drifted too far from current spot price
        val maxDistPct = calculateMaxEntryDistancePct(
            profile = trade.profile,
            atrPercent = trade.entryAtrPct,
            marketRegime = trade.entryMarketRegime,
            smartAlerts = trade.entrySmartAlerts
        )
        val runawayLimitPct = max(maxDistPct * 1.6, 2.5)
        val driftedPct = (abs(trade.entryTriggerPrice - price) / price) * 100.0
        val ranAwayFromEntry = when (trade.direction) {
            SimTradeDirection.LONG -> price > trade.entryTriggerPrice && driftedPct > runawayLimitPct
            SimTradeDirection.SHORT -> price < trade.entryTriggerPrice && driftedPct > runawayLimitPct
        }
        if (ranAwayFromEntry) {
            return SimEngineTransitionResult(
                updatedAccount = account.copy(updatedAtMillis = nowMillis),
                updatedTrade = trade.copy(
                    status = SimTradeStatus.CANCELLED,
                    closeReason = SimTradeCloseReason.SIGNAL_INVALIDATED,
                    closePrice = price,
                    closedAtMillis = nowMillis,
                    lastObservedPrice = price
                ),
                events = listOf(
                    SimulatedTradeEvent(
                        tradeId = trade.id,
                        type = SimTradeEventType.CANCELLED,
                        price = price,
                        detail = "Ordem armada cancelada: preço afastou ${String.format(java.util.Locale.US, "%.2f", driftedPct)}% da entrada",
                        timestampMillis = nowMillis
                    )
                )
            )
        }

        // Check entry fill condition (zone or trigger cross)
        val prevPrice = trade.lastObservedPrice
        val inZone = price >= min(trade.entryLow, trade.entryHigh) &&
            price <= max(trade.entryLow, trade.entryHigh)
        val crossedTrigger = when (trade.direction) {
            SimTradeDirection.LONG ->
                price <= trade.entryTriggerPrice || (prevPrice > trade.entryTriggerPrice && price <= trade.entryTriggerPrice)
            SimTradeDirection.SHORT ->
                price >= trade.entryTriggerPrice || (prevPrice < trade.entryTriggerPrice && price >= trade.entryTriggerPrice)
        }

        if (!inZone && !crossedTrigger) {
            return null
        }

        // Re-check sizing against current available cash so we never go negative
        val sizing = calculatePositionSizing(
            equityUsd = account.totalRealizedEquityUsd,
            availableCashUsd = account.cashAvailableUsd,
            profile = trade.profile,
            entryPrice = price,
            stopLossPrice = trade.initialStopLossPrice
        ) ?: return SimEngineTransitionResult(
            updatedAccount = account.copy(updatedAtMillis = nowMillis),
            updatedTrade = trade.copy(
                status = SimTradeStatus.CANCELLED,
                closeReason = SimTradeCloseReason.SIGNAL_INVALIDATED,
                closePrice = price,
                closedAtMillis = nowMillis,
                lastObservedPrice = price
            ),
            events = listOf(
                SimulatedTradeEvent(
                    tradeId = trade.id,
                    type = SimTradeEventType.CANCELLED,
                    price = price,
                    detail = "Saldo insuficiente para executar entrada",
                    timestampMillis = nowMillis
                )
            )
        )

        val entryFee = sizing.notionalUsd * feeRate
        val updatedAccount = account.copy(
            cashAvailableUsd = (account.cashAvailableUsd - sizing.notionalUsd - entryFee).coerceAtLeast(0.0),
            reservedMarginUsd = account.reservedMarginUsd + sizing.notionalUsd,
            realizedPnlUsd = account.realizedPnlUsd - entryFee,
            updatedAtMillis = nowMillis
        )
        val updatedTrade = trade.copy(
            status = SimTradeStatus.OPEN,
            avgEntryPrice = price,
            initialQuantity = sizing.quantity,
            remainingQuantity = sizing.quantity,
            riskAllocatedUsd = sizing.riskAllocatedUsd,
            reservedMarginUsd = sizing.notionalUsd,
            totalFeesUsd = entryFee,
            realizedPnlUsd = -entryFee,
            enteredAtMillis = nowMillis,
            lastObservedPrice = price,
            mfePct = 0.0,
            maePct = 0.0
        )
        val ledgerType = if (trade.direction == SimTradeDirection.LONG) {
            SimLedgerEntryType.OPEN_LONG
        } else {
            SimLedgerEntryType.OPEN_SHORT
        }
        val ledger = SimulatedLedgerEntry(
            tradeId = trade.id,
            coinId = trade.coinId,
            coinSymbol = trade.coinSymbol,
            type = ledgerType,
            direction = trade.direction,
            quantity = sizing.quantity,
            unitPrice = price,
            notionalUsd = sizing.notionalUsd,
            feeUsd = entryFee,
            realizedPnlUsd = -entryFee,
            timestampMillis = nowMillis,
            note = "Entrada ${trade.profile.storageKey} (Score ${trade.entryScore})"
        )
        val event = SimulatedTradeEvent(
            tradeId = trade.id,
            type = SimTradeEventType.ENTRY_FILLED,
            price = price,
            detail = "Executado ${trade.direction.name} qty=${sizing.quantity}",
            timestampMillis = nowMillis
        )
        val stopSide = if (trade.direction == SimTradeDirection.LONG) "SELL STOP" else "BUY STOP"
        val stopOrderEvent = SimulatedTradeEvent(
            tradeId = trade.id,
            type = SimTradeEventType.STOP_ORDER_CREATED,
            price = trade.initialStopLossPrice,
            detail = "Ordem $stopSide criada em $${formatTinyUsd(trade.initialStopLossPrice)} (qty=${sizing.quantity})",
            timestampMillis = nowMillis
        )

        return SimEngineTransitionResult(
            updatedAccount = updatedAccount,
            updatedTrade = updatedTrade,
            ledgerEntries = listOf(ledger),
            events = listOf(event, stopOrderEvent),
            notification = SimBotNotificationEvent.TradeOpened(
                symbol = trade.coinSymbol,
                direction = trade.direction,
                entryPrice = price
            )
        )
    }

    private fun evaluateOpenTrade(
        account: SimBotAccount,
        trade: SimulatedTrade,
        price: Double,
        nowMillis: Long,
        feeRate: Double
    ): SimEngineTransitionResult? {
        val (newMfe, newMae) = updatedExcursions(trade, price)
        val hitStop = when (trade.direction) {
            SimTradeDirection.LONG -> price <= trade.currentStopLossPrice
            SimTradeDirection.SHORT -> price >= trade.currentStopLossPrice
        }
        val hitTp1 = when (trade.direction) {
            SimTradeDirection.LONG -> price >= trade.target1Price
            SimTradeDirection.SHORT -> price <= trade.target1Price
        }

        // Conservative worst-case rule: if price jumped across both SL and TP1, assume SL first
        if (hitStop) {
            return closeRemaining(
                account = account,
                trade = trade.copy(mfePct = newMfe, maePct = newMae),
                exitPrice = price,
                nowMillis = nowMillis,
                feeRate = feeRate,
                reason = SimTradeCloseReason.SL_FULL,
                eventType = SimTradeEventType.STOP_LOSS_HIT,
                eventDetail = "Stop Loss atingido"
            )
        }

        if (hitTp1) {
            val closeQty = (trade.initialQuantity * trade.tp1Fraction).coerceAtMost(trade.remainingQuantity)
            val remainingQty = (trade.remainingQuantity - closeQty).coerceAtLeast(0.0)
            val entryMarginReleased = trade.reservedMarginUsd * (closeQty / trade.initialQuantity.coerceAtLeast(1e-12))
            val exitNotional = closeQty * price
            val exitFee = exitNotional * feeRate
            val grossPnl = computePnl(trade.direction, trade.avgEntryPrice, price, closeQty)
            val netPnl = grossPnl - exitFee
            val newStop = if (SimBotProfileMatrix.specFor(trade.profile).moveStopToBreakEvenAfterTp1) {
                trade.avgEntryPrice
            } else {
                trade.currentStopLossPrice
            }

            val updatedAccount = account.copy(
                cashAvailableUsd = (account.cashAvailableUsd + entryMarginReleased + netPnl).coerceAtLeast(0.0),
                reservedMarginUsd = (account.reservedMarginUsd - entryMarginReleased).coerceAtLeast(0.0),
                realizedPnlUsd = account.realizedPnlUsd + netPnl,
                updatedAtMillis = nowMillis
            )

            // If TP1 consumed 100% (safety guard), close fully
            val newStatus = if (remainingQty <= 1e-10) SimTradeStatus.CLOSED else SimTradeStatus.PARTIAL_TP1
            val updatedTrade = trade.copy(
                status = newStatus,
                remainingQuantity = remainingQty,
                reservedMarginUsd = (trade.reservedMarginUsd - entryMarginReleased).coerceAtLeast(0.0),
                currentStopLossPrice = newStop,
                totalFeesUsd = trade.totalFeesUsd + exitFee,
                realizedPnlUsd = trade.realizedPnlUsd + netPnl,
                tp1Hit = true,
                tp1FillPrice = price,
                tp1FilledAtMillis = nowMillis,
                closePrice = if (newStatus == SimTradeStatus.CLOSED) price else null,
                closeReason = if (newStatus == SimTradeStatus.CLOSED) SimTradeCloseReason.TP2 else SimTradeCloseReason.NONE,
                closedAtMillis = if (newStatus == SimTradeStatus.CLOSED) nowMillis else null,
                lastObservedPrice = price,
                mfePct = newMfe,
                maePct = newMae
            )

            val ledgerType = if (trade.direction == SimTradeDirection.LONG) {
                SimLedgerEntryType.PARTIAL_CLOSE_TP1_LONG
            } else {
                SimLedgerEntryType.PARTIAL_CLOSE_TP1_SHORT
            }
            val ledger = SimulatedLedgerEntry(
                tradeId = trade.id,
                coinId = trade.coinId,
                coinSymbol = trade.coinSymbol,
                type = ledgerType,
                direction = trade.direction,
                quantity = closeQty,
                unitPrice = price,
                notionalUsd = exitNotional,
                feeUsd = exitFee,
                realizedPnlUsd = netPnl,
                timestampMillis = nowMillis,
                note = "Parcial Alvo 1 (${(trade.tp1Fraction * 100).toInt()}%) · Stop → BE"
            )
            val event = SimulatedTradeEvent(
                tradeId = trade.id,
                type = SimTradeEventType.TP1_HIT_BE_MOVED,
                price = price,
                detail = "Alvo 1 atingido · Stop movido para entrada (Break-Even)",
                timestampMillis = nowMillis
            )

            return SimEngineTransitionResult(
                updatedAccount = updatedAccount,
                updatedTrade = updatedTrade,
                ledgerEntries = listOf(ledger),
                events = listOf(event),
                notification = SimBotNotificationEvent.TradeTp1Hit(
                    symbol = trade.coinSymbol,
                    price = price,
                    pnlUsd = netPnl
                )
            )
        }

        // Update MFE/MAE only when changed meaningfully
        return if (newMfe != trade.mfePct || newMae != trade.maePct) {
            SimEngineTransitionResult(
                updatedAccount = account,
                updatedTrade = trade.copy(
                    lastObservedPrice = price,
                    mfePct = newMfe,
                    maePct = newMae
                ),
                shouldPersist = true
            )
        } else {
            null
        }
    }

    private fun evaluatePartialTp1Trade(
        account: SimBotAccount,
        trade: SimulatedTrade,
        price: Double,
        nowMillis: Long,
        feeRate: Double
    ): SimEngineTransitionResult? {
        val (newMfe, newMae) = updatedExcursions(trade, price)
        val hitStop = when (trade.direction) {
            SimTradeDirection.LONG -> price <= trade.currentStopLossPrice
            SimTradeDirection.SHORT -> price >= trade.currentStopLossPrice
        }
        val hitTp2 = when (trade.direction) {
            SimTradeDirection.LONG -> price >= trade.target2Price
            SimTradeDirection.SHORT -> price <= trade.target2Price
        }

        if (hitStop) {
            val isBreakEven = abs(trade.currentStopLossPrice - trade.avgEntryPrice) <= trade.avgEntryPrice * 1e-6
            return closeRemaining(
                account = account,
                trade = trade.copy(mfePct = newMfe, maePct = newMae),
                exitPrice = price,
                nowMillis = nowMillis,
                feeRate = feeRate,
                reason = if (isBreakEven) SimTradeCloseReason.TP1_BE else SimTradeCloseReason.TP1_SL,
                eventType = if (isBreakEven) SimTradeEventType.BREAK_EVEN_HIT else SimTradeEventType.STOP_LOSS_HIT,
                eventDetail = if (isBreakEven) "Saída restante no Break-Even após TP1" else "Stop atingido após TP1"
            )
        }

        if (hitTp2) {
            return closeRemaining(
                account = account,
                trade = trade.copy(mfePct = newMfe, maePct = newMae),
                exitPrice = price,
                nowMillis = nowMillis,
                feeRate = feeRate,
                reason = SimTradeCloseReason.TP2,
                eventType = SimTradeEventType.TP2_HIT,
                eventDetail = "Alvo 2 atingido — posição encerrada"
            )
        }

        return if (newMfe != trade.mfePct || newMae != trade.maePct) {
            SimEngineTransitionResult(
                updatedAccount = account,
                updatedTrade = trade.copy(
                    lastObservedPrice = price,
                    mfePct = newMfe,
                    maePct = newMae
                ),
                shouldPersist = true
            )
        } else {
            null
        }
    }

    /**
     * Only pending OPEN ([SimTradeStatus.ARMED]) orders may be closed/cancelled manually.
     * Already EXECUTED positions ([SimTradeStatus.OPEN] / [SimTradeStatus.PARTIAL_TP1])
     * cannot be manually closed and must finish via SL/TP rules.
     */
    fun closeTradeManually(
        account: SimBotAccount,
        trade: SimulatedTrade,
        exitPrice: Double,
        nowMillis: Long,
        feeRate: Double = SimBotProfileMatrix.specFor(trade.profile).feeRate
    ): SimEngineTransitionResult? {
        if (trade.status != SimTradeStatus.ARMED) return null
        return SimEngineTransitionResult(
            updatedAccount = account.copy(updatedAtMillis = nowMillis),
            updatedTrade = trade.copy(
                status = SimTradeStatus.CANCELLED,
                closeReason = SimTradeCloseReason.MANUAL,
                closePrice = exitPrice,
                closedAtMillis = nowMillis,
                lastObservedPrice = exitPrice
            ),
            events = listOf(
                SimulatedTradeEvent(
                    tradeId = trade.id,
                    type = SimTradeEventType.CANCELLED,
                    price = exitPrice,
                    detail = "Ordem aberta fechada manualmente",
                    timestampMillis = nowMillis
                )
            )
        )
    }

    private fun closeRemaining(
        account: SimBotAccount,
        trade: SimulatedTrade,
        exitPrice: Double,
        nowMillis: Long,
        feeRate: Double,
        reason: SimTradeCloseReason,
        eventType: SimTradeEventType,
        eventDetail: String
    ): SimEngineTransitionResult {
        val qty = trade.remainingQuantity
        val marginReleased = trade.reservedMarginUsd
        val exitNotional = qty * exitPrice
        val exitFee = exitNotional * feeRate
        val grossPnl = computePnl(trade.direction, trade.avgEntryPrice, exitPrice, qty)
        val netPnl = grossPnl - exitFee
        val totalTradePnl = trade.realizedPnlUsd + netPnl

        val updatedAccount = account.copy(
            cashAvailableUsd = (account.cashAvailableUsd + marginReleased + netPnl).coerceAtLeast(0.0),
            reservedMarginUsd = (account.reservedMarginUsd - marginReleased).coerceAtLeast(0.0),
            realizedPnlUsd = account.realizedPnlUsd + netPnl,
            updatedAtMillis = nowMillis
        )
        val updatedTrade = trade.copy(
            status = SimTradeStatus.CLOSED,
            remainingQuantity = 0.0,
            reservedMarginUsd = 0.0,
            totalFeesUsd = trade.totalFeesUsd + exitFee,
            realizedPnlUsd = totalTradePnl,
            closePrice = exitPrice,
            closeReason = reason,
            closedAtMillis = nowMillis,
            lastObservedPrice = exitPrice
        )
        val ledgerType = if (trade.direction == SimTradeDirection.LONG) {
            SimLedgerEntryType.CLOSE_LONG
        } else {
            SimLedgerEntryType.CLOSE_SHORT
        }
        val ledger = SimulatedLedgerEntry(
            tradeId = trade.id,
            coinId = trade.coinId,
            coinSymbol = trade.coinSymbol,
            type = ledgerType,
            direction = trade.direction,
            quantity = qty,
            unitPrice = exitPrice,
            notionalUsd = exitNotional,
            feeUsd = exitFee,
            realizedPnlUsd = netPnl,
            timestampMillis = nowMillis,
            note = eventDetail
        )
        val event = SimulatedTradeEvent(
            tradeId = trade.id,
            type = eventType,
            price = exitPrice,
            detail = eventDetail,
            timestampMillis = nowMillis
        )
        return SimEngineTransitionResult(
            updatedAccount = updatedAccount,
            updatedTrade = updatedTrade,
            ledgerEntries = listOf(ledger),
            events = listOf(event),
            notification = SimBotNotificationEvent.TradeClosed(
                symbol = trade.coinSymbol,
                reason = reason,
                pnlUsd = totalTradePnl
            )
        )
    }

    private fun computePnl(
        direction: SimTradeDirection,
        avgEntryPrice: Double,
        exitPrice: Double,
        quantity: Double
    ): Double = when (direction) {
        SimTradeDirection.LONG -> (exitPrice - avgEntryPrice) * quantity
        SimTradeDirection.SHORT -> (avgEntryPrice - exitPrice) * quantity
    }

    private fun updatedExcursions(trade: SimulatedTrade, price: Double): Pair<Double, Double> {
        if (trade.avgEntryPrice <= 0.0) return trade.mfePct to trade.maePct
        val rawMovePct = when (trade.direction) {
            SimTradeDirection.LONG -> ((price - trade.avgEntryPrice) / trade.avgEntryPrice) * 100.0
            SimTradeDirection.SHORT -> ((trade.avgEntryPrice - price) / trade.avgEntryPrice) * 100.0
        }
        val newMfe = max(trade.mfePct, max(0.0, rawMovePct))
        val newMae = min(trade.maePct, min(0.0, rawMovePct))
        return newMfe to newMae
    }

    private fun formatTinyUsd(value: Double): String = String.format(java.util.Locale.US, "%.2f", value)
}
