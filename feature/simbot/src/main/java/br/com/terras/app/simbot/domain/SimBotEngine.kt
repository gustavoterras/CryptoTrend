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
        nowMillis: Long,
        lastClosedWasStopLoss: Boolean = false
    ): SimSetupCandidateInput? = evaluateSetupWithReason(
        signal = signal,
        profile = profile,
        activeTrades = activeTrades,
        lastClosedAtMillis = lastClosedAtMillis,
        nowMillis = nowMillis,
        lastClosedWasStopLoss = lastClosedWasStopLoss
    ).setup

    fun evaluateSetupWithReason(
        signal: SimConfluenceSignalInput,
        profile: SimBotRiskProfile,
        activeTrades: List<SimulatedTrade>,
        lastClosedAtMillis: Long?,
        nowMillis: Long,
        lastClosedWasStopLoss: Boolean = false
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
        // Cooldown after last closed trade on this coin (extended after SL_FULL to avoid whipsaw bursts)
        val requiredCooldownMillis = if (lastClosedWasStopLoss) spec.stopLossCooldownMillis else spec.cooldownMillis
        if (lastClosedAtMillis != null && (nowMillis - lastClosedAtMillis) < requiredCooldownMillis) {
            return SimSetupEvaluation(skipReason = SimSetupSkipReason.COOLDOWN_ACTIVE)
        }
        // Minimum absolute confluence score magnitude (with M7 1h higher-timeframe counter-trend guard)
        val isCounterTrendHtf =
            (signal.higherTimeframeTrend.equals("BEARISH", ignoreCase = true) && signal.score > 0) ||
                (signal.higherTimeframeTrend.equals("BULLISH", ignoreCase = true) && signal.score < 0)
        if (isCounterTrendHtf && spec.blockCounterTrendHtf) {
            return SimSetupEvaluation(skipReason = SimSetupSkipReason.CONFLICT_DETECTED)
        }
        val effectiveMinScore = if (isCounterTrendHtf) {
            spec.minScore + spec.counterTrendMinScoreBoost
        } else {
            spec.minScore
        }
        if (abs(signal.score) < effectiveMinScore) {
            return SimSetupEvaluation(skipReason = SimSetupSkipReason.SCORE_BELOW_MIN)
        }
        // Avoid conflicting signals for Conservative/Moderate, and always reject conflicting counter-trend entries
        if (signal.hasConflict && (profile != SimBotRiskProfile.ADVANCED || isCounterTrendHtf)) {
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

        val geometryMatched = rrMatched.filter { setup ->
            isSetupGeometryValid(
                setup = setup,
                minStopDistancePct = spec.minStopDistancePct,
                currentPriceUsd = signal.currentPriceUsd
            )
        }
        if (geometryMatched.isEmpty()) {
            return SimSetupEvaluation(skipReason = SimSetupSkipReason.INVALID_GEOMETRY)
        }

        // M8: Validate net R:R after round-trip fees (2 * feeRate) against effective entry price
        val netRrMatched = geometryMatched.filter { setup ->
            val fillsImmediately = signal.currentPriceUsd.isFinite() && signal.currentPriceUsd > 0.0 &&
                isPriceInImmediateFillRegion(
                    direction = setup.direction,
                    price = signal.currentPriceUsd,
                    entryLow = setup.entryLow,
                    entryHigh = setup.entryHigh,
                    entryTriggerPrice = setup.entryTriggerPrice
                )
            val effectiveEntry = if (fillsImmediately) signal.currentPriceUsd else setup.entryTriggerPrice
            calculateNetRiskReward(
                entryPrice = effectiveEntry,
                stopLossPrice = setup.stopLossPrice,
                target1Price = setup.target1Price,
                feeRate = spec.feeRate
            ) >= spec.minNetRiskReward
        }
        if (netRrMatched.isEmpty()) {
            return SimSetupEvaluation(skipReason = SimSetupSkipReason.RR_BELOW_MIN)
        }

        val maxEntryDistancePct = calculateMaxEntryDistancePct(
            profile = profile,
            atrPercent = signal.atrPercent,
            marketRegime = signal.marketRegime,
            smartAlerts = signal.smartAlerts
        )
        val distanceMatched = netRrMatched.filter { setup ->
            val distancePct = (abs(setup.entryTriggerPrice - signal.currentPriceUsd) / signal.currentPriceUsd) * 100.0
            distancePct <= maxEntryDistancePct
        }
        if (distanceMatched.isEmpty()) {
            return SimSetupEvaluation(skipReason = SimSetupSkipReason.ENTRY_TOO_FAR)
        }

        // Enforce minimum interval between consecutive executed entries on the same coin
        val openOnCoin = coinActiveTrades.filter { it.status.isPositionOpen }
        if (openOnCoin.isNotEmpty()) {
            val latestEntryTs = openOnCoin.maxOf { it.enteredAtMillis ?: it.createdAtMillis }
            if ((nowMillis - latestEntryTs) < spec.sameCoinEntryIntervalMillis) {
                return SimSetupEvaluation(skipReason = SimSetupSkipReason.COOLDOWN_ACTIVE)
            }
        }

        val minSameCoinSpacingPct = calculateMinSameCoinSpacingPct(
            profile = profile,
            atrPercent = signal.atrPercent
        )

        // Anti-hedging, ATR-adaptive spacing, and risk-guarded scaling rules for coins with executed positions
        val scalingMatched = distanceMatched.filter { candidate ->
            if (openOnCoin.isEmpty()) return@filter true

            // 1) Never open opposite-direction positions on the same coin simultaneously (no hedging)
            if (openOnCoin.any { it.direction != candidate.direction }) {
                return@filter false
            }

            // 2) Require ATR-adaptive minimum distance from every already-executed entry on this coin
            val respectsSpacing = openOnCoin.all { existing ->
                existing.avgEntryPrice > 0.0 &&
                    (abs(candidate.entryTriggerPrice - existing.avgEntryPrice) / existing.avgEntryPrice) * 100.0 >= minSameCoinSpacingPct
            }
            if (!respectsSpacing) return@filter false

            // 3) If every open position on this coin is already protected at Break-Even (TP1 hit), allow pyramiding
            val allProtectedAtBreakEven = openOnCoin.all { it.tp1Hit }
            if (allProtectedAtBreakEven) return@filter true

            // 4) Moderate/Conservative require Break-Even protection before adding exposure on the same coin
            if (spec.requireBreakEvenForScaling) return@filter false

            // 5) Advanced controlled pullback re-entry:
            //    - Requires strong confluence without pillar conflict
            //    - Must be at a strictly better entry price than existing un-protected position(s)
            //    - Never adds when price or candidate entry is heading close to any existing position's Stop Loss
            if (abs(signal.score) < spec.dipReentryMinScore || signal.hasConflict) {
                return@filter false
            }
            openOnCoin.filterNot { it.tp1Hit }.all { existing ->
                isSafeControlledPullbackReentry(
                    existing = existing,
                    candidateEntryPrice = candidate.entryTriggerPrice,
                    currentSpotPrice = signal.currentPriceUsd
                )
            }
        }
        if (scalingMatched.isEmpty()) {
            return SimSetupEvaluation(skipReason = SimSetupSkipReason.ACTIVE_TRADE_ON_COIN)
        }

        val best = scalingMatched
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
     * ATR-adaptive minimum price spacing (% from existing avgEntryPrice) required before
     * placing an additional order on a coin that already has an executed position.
     */
    fun calculateMinSameCoinSpacingPct(
        profile: SimBotRiskProfile,
        atrPercent: Double
    ): Double {
        val spec = SimBotProfileMatrix.specFor(profile)
        val safeAtr = atrPercent.takeIf { it.isFinite() && it > 0.0 } ?: 1.0
        return max(spec.minSameCoinSpacingPct, safeAtr * spec.minSameCoinSpacingAtrMultiple)
    }

    private fun isSafeControlledPullbackReentry(
        existing: SimulatedTrade,
        candidateEntryPrice: Double,
        currentSpotPrice: Double
    ): Boolean {
        val entry = existing.avgEntryPrice
        val stop = existing.currentStopLossPrice
        if (!entry.isFinite() || entry <= 0.0 || !stop.isFinite() || stop <= 0.0) return false

        val stopDistance = abs(entry - stop)
        if (stopDistance <= entry * 1e-6) return false

        val isStrictlyBetterEntry = when (existing.direction) {
            SimTradeDirection.LONG -> candidateEntryPrice < entry && candidateEntryPrice > stop
            SimTradeDirection.SHORT -> candidateEntryPrice > entry && candidateEntryPrice < stop
        }
        if (!isStrictlyBetterEntry) return false

        // Reject if spot has already lost >= 50% of the distance toward Stop Loss (reversal / stop danger)
        val spotAdverseMove = when (existing.direction) {
            SimTradeDirection.LONG -> (entry - currentSpotPrice).coerceAtLeast(0.0)
            SimTradeDirection.SHORT -> (currentSpotPrice - entry).coerceAtLeast(0.0)
        }
        if ((spotAdverseMove / stopDistance) >= 0.50) return false

        // Reject if candidate entry sits too close to the existing Stop Loss (keep >= 35% buffer above SL)
        val candidateAdverseMove = abs(entry - candidateEntryPrice)
        if ((candidateAdverseMove / stopDistance) > 0.65) return false

        return true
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

    private fun isPriceInImmediateFillRegion(
        direction: SimTradeDirection,
        price: Double,
        entryLow: Double,
        entryHigh: Double,
        entryTriggerPrice: Double
    ): Boolean {
        val inZone = price >= min(entryLow, entryHigh) && price <= max(entryLow, entryHigh)
        val crossedTrigger = when (direction) {
            SimTradeDirection.LONG -> price <= entryTriggerPrice
            SimTradeDirection.SHORT -> price >= entryTriggerPrice
        }
        return inZone || crossedTrigger
    }

    private fun isSetupGeometryValid(
        setup: SimSetupCandidateInput,
        minStopDistancePct: Double = 0.0,
        currentPriceUsd: Double = Double.NaN
    ): Boolean {
        if (
            !setup.entryTriggerPrice.isFinite() || setup.entryTriggerPrice <= 0.0 ||
            !setup.stopLossPrice.isFinite() || setup.stopLossPrice <= 0.0 ||
            !setup.target1Price.isFinite() || setup.target1Price <= 0.0 ||
            !setup.target2Price.isFinite() || setup.target2Price <= 0.0
        ) {
            return false
        }
        val basicOrderValid = when (setup.direction) {
            SimTradeDirection.LONG ->
                setup.stopLossPrice < setup.entryTriggerPrice &&
                    setup.target1Price > setup.entryTriggerPrice &&
                    setup.target2Price >= setup.target1Price
            SimTradeDirection.SHORT ->
                setup.stopLossPrice > setup.entryTriggerPrice &&
                    setup.target1Price < setup.entryTriggerPrice &&
                    setup.target2Price <= setup.target1Price
        }
        if (!basicOrderValid) return false

        val plannedStopDistancePct = (abs(setup.entryTriggerPrice - setup.stopLossPrice) / setup.entryTriggerPrice) * 100.0
        if (minStopDistancePct > 0.0 && plannedStopDistancePct + 1e-6 < minStopDistancePct) {
            return false
        }

        // M5 & M6: Reject setups whose stop is already violated by live spot or whose immediate fill
        // price leaves less than minStopDistancePct to the structural stop loss.
        if (currentPriceUsd.isFinite() && currentPriceUsd > 0.0) {
            val stopAlreadyViolated = when (setup.direction) {
                SimTradeDirection.LONG -> currentPriceUsd <= setup.stopLossPrice
                SimTradeDirection.SHORT -> currentPriceUsd >= setup.stopLossPrice
            }
            if (stopAlreadyViolated) return false

            val fillsImmediately = isPriceInImmediateFillRegion(
                direction = setup.direction,
                price = currentPriceUsd,
                entryLow = setup.entryLow,
                entryHigh = setup.entryHigh,
                entryTriggerPrice = setup.entryTriggerPrice
            )
            if (fillsImmediately && minStopDistancePct > 0.0) {
                val immediateStopDistancePct =
                    (abs(currentPriceUsd - setup.stopLossPrice) / currentPriceUsd) * 100.0
                if (immediateStopDistancePct + 1e-6 < minStopDistancePct) {
                    return false
                }
            }
        }
        return true
    }

    /**
     * Net Risk/Reward ratio at TP1 after round-trip trading fees (entry + exit = 2 * [feeRate]).
     * Losses grow by round-trip fees while TP1 gains shrink by round-trip fees, preventing
     * tight stops from passing nominal R:R while carrying negative real payoff.
     */
    fun calculateNetRiskReward(
        entryPrice: Double,
        stopLossPrice: Double,
        target1Price: Double,
        feeRate: Double = SIM_BOT_DEFAULT_FEE_RATE
    ): Double {
        if (
            !entryPrice.isFinite() || entryPrice <= 0.0 ||
            !stopLossPrice.isFinite() || stopLossPrice <= 0.0 ||
            !target1Price.isFinite() || target1Price <= 0.0
        ) {
            return 0.0
        }
        val safeFee = feeRate.coerceAtLeast(0.0)
        val roundTripFeePct = safeFee * 2.0
        val grossRiskPct = abs(entryPrice - stopLossPrice) / entryPrice
        val grossRewardPct = abs(target1Price - entryPrice) / entryPrice
        val netLossPct = grossRiskPct + roundTripFeePct
        if (netLossPct <= 1e-6) return 0.0
        val netRewardPct = (grossRewardPct - roundTripFeePct).coerceAtLeast(0.0)
        return netRewardPct / netLossPct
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
        val spec = SimBotProfileMatrix.specFor(account.profile)
        // M5 & M6: Ensure geometry & sizing are valid at live spot too when an order would fill immediately
        if (!isSetupGeometryValid(setup, spec.minStopDistancePct, signal.currentPriceUsd)) {
            return null
        }
        val fillsImmediately = signal.currentPriceUsd.isFinite() && signal.currentPriceUsd > 0.0 &&
            isPriceInImmediateFillRegion(
                direction = setup.direction,
                price = signal.currentPriceUsd,
                entryLow = setup.entryLow,
                entryHigh = setup.entryHigh,
                entryTriggerPrice = setup.entryTriggerPrice
            )
        val sizingEntryPrice = if (fillsImmediately) signal.currentPriceUsd else setup.entryTriggerPrice
        val sizing = calculatePositionSizing(
            equityUsd = account.totalRealizedEquityUsd,
            availableCashUsd = account.cashAvailableUsd,
            profile = account.profile,
            entryPrice = sizingEntryPrice,
            stopLossPrice = setup.stopLossPrice
        ) ?: return null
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

        // Pending OPEN order improvement during a mild pullback: replace with a better lower LONG
        // (or higher SHORT) support/resistance before execution without stacking duplicate pending orders.
        val prevSpot = existingTrade.lastObservedPrice
        val isPullbackBetterPrice = newSetup.direction == existingTrade.direction &&
            prevSpot.isFinite() && prevSpot > 0.0 &&
            when (existingTrade.direction) {
                SimTradeDirection.LONG ->
                    spot < prevSpot && spot > newSetup.entryTriggerPrice && newSetup.entryTriggerPrice < oldEntry
                SimTradeDirection.SHORT ->
                    spot > prevSpot && spot < newSetup.entryTriggerPrice && newSetup.entryTriggerPrice > oldEntry
            } &&
            shiftPct >= spec.renewShiftMinPct

        val isDirectionReversed = newSetup.direction != existingTrade.direction

        if (!isSameDirectionTrailing && !isPullbackBetterPrice && !isDirectionReversed) return null

        val cancelAccount = account.copy(updatedAtMillis = nowMillis)
        val armedTransition = armTrade(
            account = cancelAccount,
            signal = signal,
            setup = newSetup,
            nowMillis = nowMillis
        ) ?: return null

        val reasonDetail = when {
            isDirectionReversed ->
                "Ordem renovada: direção invertida (${existingTrade.direction.name} → ${newSetup.direction.name}) · nova entrada $${formatTinyUsd(newSetup.entryTriggerPrice)}"
            isPullbackBetterPrice ->
                "Ordem renovada: recuo com melhor ponto de entrada · nova entrada $${formatTinyUsd(newSetup.entryTriggerPrice)}"
            else ->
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
        feeRate: Double = SimBotProfileMatrix.specFor(trade.profile).feeRate,
        signal: SimConfluenceSignalInput? = null,
        adverseFlowSustained: Boolean = true
    ): SimEngineTransitionResult? {
        if (!currentPrice.isFinite() || currentPrice <= 0.0 || !trade.status.isActive) {
            return null
        }

        return when (trade.status) {
            SimTradeStatus.ARMED -> evaluateArmedTrade(
                account = account,
                trade = trade,
                price = currentPrice,
                nowMillis = nowMillis,
                feeRate = feeRate,
                signal = signal
            )
            SimTradeStatus.OPEN -> evaluateOpenTrade(
                account = account,
                trade = trade,
                price = currentPrice,
                nowMillis = nowMillis,
                feeRate = feeRate,
                signal = signal,
                adverseFlowSustained = adverseFlowSustained
            )
            SimTradeStatus.PARTIAL_TP1 -> evaluatePartialTp1Trade(account, trade, currentPrice, nowMillis, feeRate)
            else -> null
        }
    }

    private const val ARMED_FILL_REVALIDATION_MIN_AGE_MILLIS = 1_000L

    private fun evaluateArmedTrade(
        account: SimBotAccount,
        trade: SimulatedTrade,
        price: Double,
        nowMillis: Long,
        feeRate: Double,
        signal: SimConfluenceSignalInput? = null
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

        // Revalidate confluence on delayed fills (>= 1s) so stale pending orders never execute after signal reversal/decay
        val spec = SimBotProfileMatrix.specFor(trade.profile)
        val isDelayedFill = (nowMillis - trade.createdAtMillis) >= ARMED_FILL_REVALIDATION_MIN_AGE_MILLIS
        if (isDelayedFill && signal != null && !signal.isLoadingInitial) {
            val directionMatches = when (trade.direction) {
                SimTradeDirection.LONG -> signal.score > 0
                SimTradeDirection.SHORT -> signal.score < 0
            }
            val isCounterTrendHtf =
                (signal.higherTimeframeTrend.equals("BEARISH", ignoreCase = true) && trade.direction == SimTradeDirection.LONG) ||
                    (signal.higherTimeframeTrend.equals("BULLISH", ignoreCase = true) && trade.direction == SimTradeDirection.SHORT)
            val effectiveMinScore = if (isCounterTrendHtf) {
                spec.minScore + spec.counterTrendMinScoreBoost
            } else {
                spec.minScore
            }
            val blockedAlert = signal.smartAlerts.firstOrNull { it in spec.blockedAlerts }
            val invalidReason: String? = when {
                !directionMatches ->
                    "Ordem armada cancelada no gatilho: direção da confluência virou (Score ${signal.score})"
                isCounterTrendHtf && spec.blockCounterTrendHtf ->
                    "Ordem armada cancelada no gatilho: contra-tendência no 1h (${signal.higherTimeframeTrend})"
                abs(signal.score) < effectiveMinScore ->
                    "Ordem armada cancelada no gatilho: score caiu para ${signal.score} (mín. ±$effectiveMinScore)"
                blockedAlert != null ->
                    "Ordem armada cancelada no gatilho: alerta bloqueado ($blockedAlert)"
                signal.hasConflict && (trade.profile != SimBotRiskProfile.ADVANCED || isCounterTrendHtf) ->
                    "Ordem armada cancelada no gatilho: conflito entre pilares de confluência"
                else -> null
            }
            if (invalidReason != null) {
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
                            detail = invalidReason,
                            timestampMillis = nowMillis
                        )
                    )
                )
            }
        }

        // M5: Enforce minimum real stop distance at actual fill price so fills deep inside the zone
        // never open with a micro stop (< minStopDistancePct) vulnerable to 15m noise
        val actualStopDistancePct = (abs(price - trade.initialStopLossPrice) / price) * 100.0
        if (spec.minStopDistancePct > 0.0 && actualStopDistancePct + 1e-6 < spec.minStopDistancePct) {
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
                        detail = "Ordem armada cancelada no gatilho: stop real muito curto (${String.format(java.util.Locale.US, "%.2f", actualStopDistancePct)}% < ${String.format(java.util.Locale.US, "%.2f", spec.minStopDistancePct)}%)",
                        timestampMillis = nowMillis
                    )
                )
            )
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

        val (recalTp1, recalTp2, recalRr) = recalibrateTargetsForFill(trade = trade, fillPrice = price)
        // M8: Reject execution if adverse fill gap compressed net R:R after fees below profile floor
        val actualNetRr = calculateNetRiskReward(
            entryPrice = price,
            stopLossPrice = trade.initialStopLossPrice,
            target1Price = recalTp1,
            feeRate = feeRate
        )
        if (spec.minNetRiskReward > 0.0 && actualNetRr < spec.minNetRiskReward) {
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
                        detail = "Ordem armada cancelada no gatilho: R:R líquido pós-taxas baixo (${String.format(java.util.Locale.US, "%.2f", actualNetRr)} < ${String.format(java.util.Locale.US, "%.2f", spec.minNetRiskReward)})",
                        timestampMillis = nowMillis
                    )
                )
            )
        }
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
            target1Price = recalTp1,
            target2Price = recalTp2,
            plannedRiskReward = recalRr,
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

    /**
     * When actual fill price deviates meaningfully (>= 0.20%) from the planned trigger price:
     * - Favorable fill (actualRisk <= plannedRisk): keep the original structural TP1/TP2 intact
     *   so better fills improve realized R:R instead of compressing profit targets toward entry.
     * - Unfavorable fill (actualRisk > plannedRisk): recalibrate TP1/TP2 proportionally (capped
     *   at ±2.5% from structural targets) to preserve R:R without unrealistic target stretching.
     */
    private fun recalibrateTargetsForFill(
        trade: SimulatedTrade,
        fillPrice: Double
    ): Triple<Double, Double, Double> {
        val plannedEntry = trade.entryTriggerPrice
        val stop = trade.initialStopLossPrice
        if (!plannedEntry.isFinite() || plannedEntry <= 0.0 || !stop.isFinite() || stop <= 0.0) {
            return Triple(trade.target1Price, trade.target2Price, trade.plannedRiskReward)
        }
        val deviationPct = abs(fillPrice - plannedEntry) / plannedEntry
        if (deviationPct < 0.002) {
            return Triple(trade.target1Price, trade.target2Price, trade.plannedRiskReward)
        }
        val plannedRisk = abs(plannedEntry - stop)
        val actualRisk = abs(fillPrice - stop)
        val validSideOfStop = when (trade.direction) {
            SimTradeDirection.LONG -> fillPrice > stop
            SimTradeDirection.SHORT -> fillPrice < stop
        }
        if (!validSideOfStop || plannedRisk <= plannedEntry * 1e-5 || actualRisk <= fillPrice * 1e-5) {
            return Triple(trade.target1Price, trade.target2Price, trade.plannedRiskReward)
        }

        // M8: Never pull structural TP1/TP2 closer to entry on a favorable fill
        if (actualRisk <= plannedRisk) {
            val improvedRr = (abs(trade.target1Price - fillPrice) / actualRisk).coerceAtLeast(0.1)
            return Triple(trade.target1Price, trade.target2Price, improvedRr)
        }

        val plannedTp1R = (abs(trade.target1Price - plannedEntry) / plannedRisk).coerceAtLeast(1.0)
        val plannedTp2R = (abs(trade.target2Price - plannedEntry) / plannedRisk).coerceAtLeast(plannedTp1R + 0.5)

        val (newTp1, newTp2) = when (trade.direction) {
            SimTradeDirection.LONG -> {
                val rawTp1 = fillPrice + actualRisk * plannedTp1R
                val rawTp2 = fillPrice + actualRisk * plannedTp2R
                val maxTp1 = trade.target1Price * 1.025
                val maxTp2 = trade.target2Price * 1.025
                val tp1 = rawTp1.coerceAtMost(maxTp1).coerceAtLeast(fillPrice * 1.003)
                val tp2 = rawTp2.coerceAtMost(maxTp2).coerceAtLeast(tp1 + actualRisk * 0.5)
                tp1 to tp2
            }
            SimTradeDirection.SHORT -> {
                val rawTp1 = (fillPrice - actualRisk * plannedTp1R).coerceAtLeast(fillPrice * 0.25)
                val rawTp2 = (fillPrice - actualRisk * plannedTp2R).coerceAtLeast(fillPrice * 0.15)
                val minTp1 = trade.target1Price * 0.975
                val minTp2 = trade.target2Price * 0.975
                val tp1 = rawTp1.coerceAtLeast(minTp1).coerceAtMost(fillPrice * 0.997)
                val tp2 = rawTp2.coerceAtLeast(minTp2).coerceAtMost((tp1 - actualRisk * 0.5).coerceAtLeast(fillPrice * 0.10))
                tp1 to tp2
            }
        }
        val newRr = (abs(newTp1 - fillPrice) / actualRisk).coerceAtLeast(0.1)
        return Triple(newTp1, newTp2, newRr)
    }

    /**
     * Fee-safe Break-Even stop price: offsets slightly in the profitable direction so that
     * stopping out the remaining tranche after TP1 covers both entry and exit fees instead
     * of realizing a net fee loss.
     */
    fun calculateBreakEvenStopPrice(
        direction: SimTradeDirection,
        avgEntryPrice: Double,
        target1Price: Double,
        feeRate: Double
    ): Double {
        if (!avgEntryPrice.isFinite() || avgEntryPrice <= 0.0) return avgEntryPrice
        // 3x single-side feeRate (0.30% at 0.10%/side) covers 0.20% round-trip fees with +0.10% slippage buffer
        val feeBufferPct = (feeRate * 3.0).coerceAtLeast(0.002)
        val tp1Span = abs(target1Price - avgEntryPrice)
        val maxAllowedOffset = tp1Span * 0.25
        val offset = min(avgEntryPrice * feeBufferPct, maxAllowedOffset)
        return when (direction) {
            SimTradeDirection.LONG -> avgEntryPrice + offset
            SimTradeDirection.SHORT -> (avgEntryPrice - offset).coerceAtLeast(avgEntryPrice * 0.1)
        }
    }

    private fun calculateTrailingStopCandidate(
        trade: SimulatedTrade,
        price: Double
    ): Double? {
        val spec = SimBotProfileMatrix.specFor(trade.profile)
        val tp1 = trade.target1Price
        val tp2 = trade.target2Price
        val entry = trade.avgEntryPrice
        val tpSpan = abs(tp2 - tp1)
        if (!tpSpan.isFinite() || tpSpan <= entry * 1e-5) return null

        val progress = when (trade.direction) {
            SimTradeDirection.LONG -> (price - tp1) / tpSpan
            SimTradeDirection.SHORT -> (tp1 - price) / tpSpan
        }
        if (progress < spec.trailingActivationProgress) return null

        val safeAtrPct = trade.entryAtrPct.takeIf { it.isFinite() && it > 0.0 } ?: 1.5
        val atrOffset = price * (safeAtrPct / 100.0) * spec.trailingAtrMultiple
        val tp1Gain = abs(tp1 - entry)
        val minStep = entry * 0.0015 // Require >= 0.15% improvement to avoid micro-event spam

        return when (trade.direction) {
            SimTradeDirection.LONG -> {
                val atrTrail = price - atrOffset
                val milestoneFloor = if (progress >= 0.65) tp1 else entry + tp1Gain * 0.50
                val candidate = max(atrTrail, milestoneFloor).coerceAtMost(price - price * 0.002)
                if (candidate >= trade.currentStopLossPrice + minStep && candidate < price) candidate else null
            }
            SimTradeDirection.SHORT -> {
                val atrTrail = price + atrOffset
                val milestoneFloor = if (progress >= 0.65) tp1 else entry - tp1Gain * 0.50
                val candidate = min(atrTrail, milestoneFloor).coerceAtLeast(price + price * 0.002)
                if (candidate <= trade.currentStopLossPrice - minStep && candidate > price) candidate else null
            }
        }
    }

    private const val PRE_TP1_DEFENSE_MIN_OPPOSITE_SCORE = 25
    private const val PRE_TP1_DEFENSE_MIN_AGREEMENT_PCT = 60

    /**
     * Uses the unified 5-pillar confluence output (Technical, Order Book, Executed Flow/CVD,
     * On-Chain Whale Flow, Sentiment/Momentum) to detect a genuine consensus reversal against
     * an open position while ignoring noisy/conflicting short-term fluctuations.
     */
    fun isConfluenceReversedAgainstTrade(
        trade: SimulatedTrade,
        signal: SimConfluenceSignalInput
    ): Boolean {
        if (signal.isLoadingInitial || signal.hasConflict) return false
        if (signal.agreementPercent < PRE_TP1_DEFENSE_MIN_AGREEMENT_PCT) return false
        return when (trade.direction) {
            SimTradeDirection.LONG -> signal.score <= -PRE_TP1_DEFENSE_MIN_OPPOSITE_SCORE
            SimTradeDirection.SHORT -> signal.score >= PRE_TP1_DEFENSE_MIN_OPPOSITE_SCORE
        }
    }

    private fun evaluatePreTp1DefensiveStop(
        trade: SimulatedTrade,
        price: Double,
        newMfePct: Double,
        signal: SimConfluenceSignalInput?,
        adverseFlowSustained: Boolean,
        feeRate: Double
    ): Pair<Double, String>? {
        if (signal == null || !adverseFlowSustained) return null
        if (!isConfluenceReversedAgainstTrade(trade, signal)) return null

        val spec = SimBotProfileMatrix.specFor(trade.profile)
        val entry = trade.avgEntryPrice
        val tp1Span = abs(trade.target1Price - entry)
        if (!entry.isFinite() || entry <= 0.0 || !tp1Span.isFinite() || tp1Span <= entry * 1e-5) {
            return null
        }

        val peakGain = entry * (newMfePct.coerceAtLeast(0.0) / 100.0)
        val peakProgressToTp1 = peakGain / tp1Span
        if (peakProgressToTp1 < spec.preTp1DefenseMinProgress) return null

        val beStop = calculateBreakEvenStopPrice(
            direction = trade.direction,
            avgEntryPrice = entry,
            target1Price = trade.target1Price,
            feeRate = feeRate
        )
        val alreadyAtOrBetterThanBe = when (trade.direction) {
            SimTradeDirection.LONG -> trade.currentStopLossPrice >= beStop - entry * 1e-5
            SimTradeDirection.SHORT -> trade.currentStopLossPrice <= beStop + entry * 1e-5
        }
        if (alreadyAtOrBetterThanBe) return null

        val minStep = entry * 0.0015
        val signedScore = if (signal.score > 0) "+${signal.score}" else "${signal.score}"
        val signalContext = "Score $signedScore, ${signal.agreementPercent}% acordo"

        return when (trade.direction) {
            SimTradeDirection.LONG -> {
                if (price >= beStop * 1.001) {
                    beStop to "Defesa 5 pilares ($signalContext) · Stop → Break-Even ($${formatTinyUsd(beStop)})"
                } else {
                    val tightened = ((price + trade.currentStopLossPrice) / 2.0)
                        .coerceAtMost(price * 0.9975)
                    if (tightened >= trade.currentStopLossPrice + minStep && tightened < price) {
                        tightened to "Defesa 5 pilares ($signalContext) · Stop reduzido para $${formatTinyUsd(tightened)}"
                    } else {
                        null
                    }
                }
            }
            SimTradeDirection.SHORT -> {
                if (price <= beStop * 0.999) {
                    beStop to "Defesa 5 pilares ($signalContext) · Stop → Break-Even ($${formatTinyUsd(beStop)})"
                } else {
                    val tightened = ((price + trade.currentStopLossPrice) / 2.0)
                        .coerceAtLeast(price * 1.0025)
                    if (tightened <= trade.currentStopLossPrice - minStep && tightened > price) {
                        tightened to "Defesa 5 pilares ($signalContext) · Stop reduzido para $${formatTinyUsd(tightened)}"
                    } else {
                        null
                    }
                }
            }
        }
    }

    private fun evaluatePreTp1ProfitLock(
        trade: SimulatedTrade,
        price: Double,
        newMfePct: Double,
        feeRate: Double
    ): Triple<Double, SimTradeEventType, String>? {
        val spec = SimBotProfileMatrix.specFor(trade.profile)
        if (newMfePct < spec.profitLockActivationMfePct) return null
        val entry = trade.avgEntryPrice
        if (!entry.isFinite() || entry <= 0.0) return null

        val beStop = calculateBreakEvenStopPrice(
            direction = trade.direction,
            avgEntryPrice = entry,
            target1Price = trade.target1Price,
            feeRate = feeRate
        )
        val isExtendedMove = newMfePct >= spec.profitLockTrailingStartMfePct
        val targetStop = if (isExtendedMove) {
            val lockedPct = (newMfePct * 0.45).coerceAtLeast(feeRate * 3.0 * 100.0)
            val tp1Span = abs(trade.target1Price - entry)
            val rawOffset = min(entry * (lockedPct / 100.0), tp1Span * 0.70)
            when (trade.direction) {
                SimTradeDirection.LONG -> max(beStop, entry + rawOffset)
                SimTradeDirection.SHORT -> min(beStop, (entry - rawOffset).coerceAtLeast(entry * 0.1))
            }
        } else {
            beStop
        }

        val minStep = entry * 0.001
        val canApply = when (trade.direction) {
            SimTradeDirection.LONG ->
                targetStop >= trade.currentStopLossPrice + minStep && price >= targetStop * 1.001
            SimTradeDirection.SHORT ->
                targetStop <= trade.currentStopLossPrice - minStep && price <= targetStop * 0.999
        }
        if (!canApply) return null

        val mfeLabel = String.format(java.util.Locale.US, "%.2f", newMfePct)
        val isTrailingLock = abs(targetStop - beStop) > entry * 1e-4
        val eventType = if (isTrailingLock) {
            SimTradeEventType.TRAILING_STOP_MOVED
        } else {
            SimTradeEventType.PRE_TP1_DEFENSE_STOP_MOVED
        }
        val detail = if (isTrailingLock) {
            "Proteção de lucro (MFE +$mfeLabel%) · Stop travado em $${formatTinyUsd(targetStop)}"
        } else {
            "Break-Even positivo (MFE +$mfeLabel%, taxas cobertas) · Stop → $${formatTinyUsd(targetStop)}"
        }
        return Triple(targetStop, eventType, detail)
    }

    private fun evaluateOpenTrade(
        account: SimBotAccount,
        trade: SimulatedTrade,
        price: Double,
        nowMillis: Long,
        feeRate: Double,
        signal: SimConfluenceSignalInput? = null,
        adverseFlowSustained: Boolean = true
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
        val hitTp2 = when (trade.direction) {
            SimTradeDirection.LONG -> price >= trade.target2Price
            SimTradeDirection.SHORT -> price <= trade.target2Price
        }

        // Conservative worst-case rule: if price jumped across both SL and TP1, assume SL first
        if (hitStop) {
            val beStop = calculateBreakEvenStopPrice(
                direction = trade.direction,
                avgEntryPrice = trade.avgEntryPrice,
                target1Price = trade.target1Price,
                feeRate = feeRate
            )
            val isDefensiveBe = when (trade.direction) {
                SimTradeDirection.LONG -> trade.currentStopLossPrice >= beStop - trade.avgEntryPrice * 1e-4
                SimTradeDirection.SHORT -> trade.currentStopLossPrice <= beStop + trade.avgEntryPrice * 1e-4
            }
            return closeRemaining(
                account = account,
                trade = trade.copy(mfePct = newMfe, maePct = newMae),
                exitPrice = price,
                nowMillis = nowMillis,
                feeRate = feeRate,
                reason = if (isDefensiveBe) SimTradeCloseReason.DEFENSIVE_BE else SimTradeCloseReason.SL_FULL,
                eventType = if (isDefensiveBe) SimTradeEventType.BREAK_EVEN_HIT else SimTradeEventType.STOP_LOSS_HIT,
                eventDetail = if (isDefensiveBe) {
                    "Break-Even defensivo atingido (proteção on-chain/fluxo)"
                } else {
                    "Stop Loss atingido"
                }
            )
        }

        if (hitTp1) {
            // Resting limit TP order fills at target1Price (prevents inflating simulated profit on tick gaps)
            val tp1ExecutionPrice = trade.target1Price
            val closeQty = (trade.initialQuantity * trade.tp1Fraction).coerceAtMost(trade.remainingQuantity)
            val remainingQty = (trade.remainingQuantity - closeQty).coerceAtLeast(0.0)
            val entryMarginReleased = trade.reservedMarginUsd * (closeQty / trade.initialQuantity.coerceAtLeast(1e-12))
            val exitNotional = closeQty * tp1ExecutionPrice
            val exitFee = exitNotional * feeRate
            val grossPnl = computePnl(trade.direction, trade.avgEntryPrice, tp1ExecutionPrice, closeQty)
            val netPnl = grossPnl - exitFee
            val newStop = if (SimBotProfileMatrix.specFor(trade.profile).moveStopToBreakEvenAfterTp1) {
                calculateBreakEvenStopPrice(
                    direction = trade.direction,
                    avgEntryPrice = trade.avgEntryPrice,
                    target1Price = trade.target1Price,
                    feeRate = feeRate
                )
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
                tp1FillPrice = tp1ExecutionPrice,
                tp1FilledAtMillis = nowMillis,
                closePrice = if (newStatus == SimTradeStatus.CLOSED) tp1ExecutionPrice else null,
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
            val tp1Ledger = SimulatedLedgerEntry(
                tradeId = trade.id,
                coinId = trade.coinId,
                coinSymbol = trade.coinSymbol,
                type = ledgerType,
                direction = trade.direction,
                quantity = closeQty,
                unitPrice = tp1ExecutionPrice,
                notionalUsd = exitNotional,
                feeUsd = exitFee,
                realizedPnlUsd = netPnl,
                timestampMillis = nowMillis,
                note = "Parcial Alvo 1 (${(trade.tp1Fraction * 100).toInt()}%) · Stop → BE"
            )
            val tp1Event = SimulatedTradeEvent(
                tradeId = trade.id,
                type = SimTradeEventType.TP1_HIT_BE_MOVED,
                price = tp1ExecutionPrice,
                detail = "Alvo 1 atingido · Stop movido para Break-Even ($${formatTinyUsd(newStop)}, taxas cobertas)",
                timestampMillis = nowMillis
            )

            // Same-tick gap past TP2: immediately fill TP2 on the remaining tranche as well
            if (hitTp2 && newStatus == SimTradeStatus.PARTIAL_TP1 && remainingQty > 1e-10) {
                val tp2Close = closeRemaining(
                    account = updatedAccount,
                    trade = updatedTrade,
                    exitPrice = trade.target2Price,
                    nowMillis = nowMillis,
                    feeRate = feeRate,
                    reason = SimTradeCloseReason.TP2,
                    eventType = SimTradeEventType.TP2_HIT,
                    eventDetail = "Alvo 2 atingido no mesmo movimento — posição encerrada"
                )
                return tp2Close.copy(
                    updatedTrade = tp2Close.updatedTrade.copy(lastObservedPrice = price),
                    ledgerEntries = listOf(tp1Ledger) + tp2Close.ledgerEntries,
                    events = listOf(tp1Event) + tp2Close.events
                )
            }

            // If price already moved far enough past TP1 in this tick, arm trailing stop immediately
            val trailingCandidate = if (newStatus == SimTradeStatus.PARTIAL_TP1) {
                calculateTrailingStopCandidate(updatedTrade, price)
            } else {
                null
            }
            val finalTrade = if (trailingCandidate != null) {
                updatedTrade.copy(currentStopLossPrice = trailingCandidate)
            } else {
                updatedTrade
            }
            val events = buildList {
                add(tp1Event)
                if (trailingCandidate != null) {
                    add(
                        SimulatedTradeEvent(
                            tradeId = trade.id,
                            type = SimTradeEventType.TRAILING_STOP_MOVED,
                            price = trailingCandidate,
                            detail = "Trailing Stop ajustado para $${formatTinyUsd(trailingCandidate)}",
                            timestampMillis = nowMillis
                        )
                    )
                }
            }

            return SimEngineTransitionResult(
                updatedAccount = updatedAccount,
                updatedTrade = finalTrade,
                ledgerEntries = listOf(tp1Ledger),
                events = events,
                notification = SimBotNotificationEvent.TradeTp1Hit(
                    symbol = trade.coinSymbol,
                    price = tp1ExecutionPrice,
                    pnlUsd = netPnl
                )
            )
        }

        // Early MFE profit lock: move stop to fee-safe positive BE (and lock partial gains as MFE extends)
        val profitLock = evaluatePreTp1ProfitLock(
            trade = trade,
            price = price,
            newMfePct = newMfe,
            feeRate = feeRate
        )
        if (profitLock != null) {
            val (newStop, eventType, detail) = profitLock
            return SimEngineTransitionResult(
                updatedAccount = account.copy(updatedAtMillis = nowMillis),
                updatedTrade = trade.copy(
                    currentStopLossPrice = newStop,
                    lastObservedPrice = price,
                    mfePct = newMfe,
                    maePct = newMae
                ),
                events = listOf(
                    SimulatedTradeEvent(
                        tradeId = trade.id,
                        type = eventType,
                        price = newStop,
                        detail = detail,
                        timestampMillis = nowMillis
                    )
                ),
                shouldPersist = true
            )
        }

        // On-chain + microstructure pre-TP1 defense: tighten stop only when institutional flow flips against the trade
        val defensiveStop = evaluatePreTp1DefensiveStop(
            trade = trade,
            price = price,
            newMfePct = newMfe,
            signal = signal,
            adverseFlowSustained = adverseFlowSustained,
            feeRate = feeRate
        )
        if (defensiveStop != null) {
            val (newStop, detail) = defensiveStop
            return SimEngineTransitionResult(
                updatedAccount = account.copy(updatedAtMillis = nowMillis),
                updatedTrade = trade.copy(
                    currentStopLossPrice = newStop,
                    lastObservedPrice = price,
                    mfePct = newMfe,
                    maePct = newMae
                ),
                events = listOf(
                    SimulatedTradeEvent(
                        tradeId = trade.id,
                        type = SimTradeEventType.PRE_TP1_DEFENSE_STOP_MOVED,
                        price = newStop,
                        detail = detail,
                        timestampMillis = nowMillis
                    )
                ),
                shouldPersist = true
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
            val beStop = calculateBreakEvenStopPrice(
                direction = trade.direction,
                avgEntryPrice = trade.avgEntryPrice,
                target1Price = trade.target1Price,
                feeRate = feeRate
            )
            val isTrailingProfitStop = when (trade.direction) {
                SimTradeDirection.LONG -> trade.currentStopLossPrice > beStop + trade.avgEntryPrice * 1e-5
                SimTradeDirection.SHORT -> trade.currentStopLossPrice < beStop - trade.avgEntryPrice * 1e-5
            }
            val isBreakEven = !isTrailingProfitStop && (
                abs(trade.currentStopLossPrice - beStop) <= trade.avgEntryPrice * 1e-4 ||
                    abs(trade.currentStopLossPrice - trade.avgEntryPrice) <= trade.avgEntryPrice * 1e-5
                )
            val reason = when {
                isTrailingProfitStop -> SimTradeCloseReason.TP1_TRAILING
                isBreakEven -> SimTradeCloseReason.TP1_BE
                else -> SimTradeCloseReason.TP1_SL
            }
            val eventType = when {
                isTrailingProfitStop -> SimTradeEventType.TRAILING_STOP_HIT
                isBreakEven -> SimTradeEventType.BREAK_EVEN_HIT
                else -> SimTradeEventType.STOP_LOSS_HIT
            }
            val eventDetail = when {
                isTrailingProfitStop -> "Trailing Stop atingido com lucro protegido após TP1"
                isBreakEven -> "Saída restante no Break-Even (taxas cobertas) após TP1"
                else -> "Stop atingido após TP1"
            }
            return closeRemaining(
                account = account,
                trade = trade.copy(mfePct = newMfe, maePct = newMae),
                exitPrice = price,
                nowMillis = nowMillis,
                feeRate = feeRate,
                reason = reason,
                eventType = eventType,
                eventDetail = eventDetail
            )
        }

        if (hitTp2) {
            // Resting limit TP2 order fills at target2Price (no artificial gap profit inflation)
            return closeRemaining(
                account = account,
                trade = trade.copy(mfePct = newMfe, maePct = newMae),
                exitPrice = trade.target2Price,
                nowMillis = nowMillis,
                feeRate = feeRate,
                reason = SimTradeCloseReason.TP2,
                eventType = SimTradeEventType.TP2_HIT,
                eventDetail = "Alvo 2 atingido — posição encerrada"
            )
        }

        // Progressive monotonic Trailing Stop once price advances sufficiently past TP1 toward TP2
        val trailingStop = calculateTrailingStopCandidate(trade = trade, price = price)
        if (trailingStop != null) {
            return SimEngineTransitionResult(
                updatedAccount = account.copy(updatedAtMillis = nowMillis),
                updatedTrade = trade.copy(
                    currentStopLossPrice = trailingStop,
                    lastObservedPrice = price,
                    mfePct = newMfe,
                    maePct = newMae
                ),
                events = listOf(
                    SimulatedTradeEvent(
                        tradeId = trade.id,
                        type = SimTradeEventType.TRAILING_STOP_MOVED,
                        price = trailingStop,
                        detail = "Trailing Stop ajustado para $${formatTinyUsd(trailingStop)}",
                        timestampMillis = nowMillis
                    )
                ),
                shouldPersist = true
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
