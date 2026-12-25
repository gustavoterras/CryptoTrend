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

data class SimDailyLossKillSwitchStatus(
    val isBreached: Boolean,
    val dailyRealizedPnlUsd: Double,
    val dailyLossPct: Double,
    val limitPct: Double
)

/**
 * Pure, deterministic simulation engine for Long & Short confluence day trades.
 * Contains zero Android/Room dependencies so every rule is 100% unit-testable.
 */
object SimBotEngine {

    const val STYLE_CONSERVATIVE_PULLBACK = "CONSERVATIVE_PULLBACK"
    const val STYLE_BREAKOUT_MOMENTUM = "BREAKOUT_MOMENTUM"
    const val STYLE_MARKET_MOMENTUM = "MARKET_MOMENTUM"
    private const val MIN_SPLIT_NOTIONAL_REFERENCE_USD = 5.0

    private val MARKET_ENTRY_BLOCKED_ALERTS = setOf(
        "OVEREXTENDED_BUY",
        "OVEREXTENDED_SELL",
        "SPOOFING_RISK",
        "SHORT_TRAP_RISK"
    )

    private fun isBreakoutStyle(style: String): Boolean =
        style.equals(STYLE_BREAKOUT_MOMENTUM, ignoreCase = true)

    private fun isMarketStyle(style: String): Boolean =
        style.equals(STYLE_MARKET_MOMENTUM, ignoreCase = true)

    fun selectEligibleSetup(
        signal: SimConfluenceSignalInput,
        profile: SimBotRiskProfile,
        activeTrades: List<SimulatedTrade>,
        lastClosedAtMillis: Long?,
        nowMillis: Long,
        lastClosedWasStopLoss: Boolean = false,
        executionConfig: ExchangeExecutionConfig = ExchangeExecutionConfig.ZERO_FRICTION_LEGACY
    ): SimSetupCandidateInput? = evaluateSetupWithReason(
        signal = signal,
        profile = profile,
        activeTrades = activeTrades,
        lastClosedAtMillis = lastClosedAtMillis,
        nowMillis = nowMillis,
        lastClosedWasStopLoss = lastClosedWasStopLoss,
        executionConfig = executionConfig
    ).setup

    fun evaluateSetupWithReason(
        signal: SimConfluenceSignalInput,
        profile: SimBotRiskProfile,
        activeTrades: List<SimulatedTrade>,
        lastClosedAtMillis: Long?,
        nowMillis: Long,
        lastClosedWasStopLoss: Boolean = false,
        executionConfig: ExchangeExecutionConfig = ExchangeExecutionConfig.ZERO_FRICTION_LEGACY,
        allowMarketPromotion: Boolean = true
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
        // Minimum absolute confluence score magnitude (with M7 1h higher-timeframe counter-trend & warm-up guard)
        if (signal.higherTimeframeTrend.equals("UNKNOWN", ignoreCase = true) && spec.blockCounterTrendHtf) {
            return SimSetupEvaluation(skipReason = SimSetupSkipReason.CONFLICT_DETECTED)
        }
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

        // M12: Cap correlated directional exposure across distinct coins (e.g. prevent 4 simultaneous LONGs at a rally top)
        val candidateDirection = directionMatched.first().direction
        val activeSameDirectionCoins = activeTrades
            .asSequence()
            .filter { it.status.isActive && it.direction == candidateDirection }
            .map { it.coinId }
            .toSet()
        if (signal.coinId !in activeSameDirectionCoins && activeSameDirectionCoins.size >= spec.maxSameDirectionCoins) {
            return SimSetupEvaluation(skipReason = SimSetupSkipReason.MAX_CONCURRENT_POSITIONS)
        }

        // Exchange venue capability gate: SPOT_ONLY venues cannot open native SHORT positions
        val venueMatched = if (executionConfig.marketMode == ExchangeMarketMode.SPOT_ONLY) {
            directionMatched.filter { it.direction == SimTradeDirection.LONG }
        } else {
            directionMatched
        }
        if (venueMatched.isEmpty()) {
            return SimSetupEvaluation(skipReason = SimSetupSkipReason.SHORT_NOT_SUPPORTED_ON_SPOT)
        }

        val statusMatched = venueMatched.filter { setup ->
            setup.status.equals("READY", ignoreCase = true) ||
                (spec.allowConditionalStatus && setup.status.equals("CONDITIONAL", ignoreCase = true))
        }
        if (statusMatched.isEmpty()) {
            return SimSetupEvaluation(skipReason = SimSetupSkipReason.NO_ELIGIBLE_STATUS)
        }

        val styleMatched = statusMatched.filter { setup ->
            spec.allowBreakout || setup.style.equals(STYLE_CONSERVATIVE_PULLBACK, ignoreCase = true)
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

        // M8 + Exchange realism: Validate net R:R after maker/taker fees + expected aggressive friction
        val netRrMatched = geometryMatched.filter { setup ->
            val fillsImmediately = signal.currentPriceUsd.isFinite() && signal.currentPriceUsd > 0.0 &&
                isPriceInImmediateFillRegion(
                    style = setup.style,
                    direction = setup.direction,
                    price = signal.currentPriceUsd,
                    entryLow = setup.entryLow,
                    entryHigh = setup.entryHigh,
                    entryTriggerPrice = setup.entryTriggerPrice
                )
            val isAggressiveEntry = isMarketStyle(setup.style) || isBreakoutStyle(setup.style)
            val entryFee = if (isAggressiveEntry) executionConfig.takerFeeRate else executionConfig.makerFeeRate
            val entryFriction = if (isAggressiveEntry) executionConfig.marketFrictionRate else 0.0
            val effectiveEntry = if (fillsImmediately) signal.currentPriceUsd else setup.entryTriggerPrice
            calculateNetRiskReward(
                entryPrice = effectiveEntry,
                stopLossPrice = setup.stopLossPrice,
                target1Price = setup.target1Price,
                feeRate = entryFee,
                exitTpFeeRate = executionConfig.makerFeeRate,
                exitSlFeeRate = executionConfig.takerFeeRate,
                entryFrictionRate = entryFriction,
                stopFrictionRate = executionConfig.stopFrictionRate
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
                    .thenByDescending { it.style.equals(STYLE_CONSERVATIVE_PULLBACK, ignoreCase = true) }
                    .thenBy { abs(it.entryTriggerPrice - signal.currentPriceUsd) }
                    .thenByDescending { it.riskRewardRatio }
            )
            .firstOrNull()
            ?: return SimSetupEvaluation(skipReason = SimSetupSkipReason.NO_SETUPS)

        // M11/M12/M13: Disciplined Market-Momentum entry promotion for fresh positions when trend,
        // higher-timeframe alignment, strong conviction, low VWAP extension, clean alerts, and tight live-spot geometry all align.
        // Never runs on pending order renewals (allowMarketPromotion == false) to avoid late top-chasing upgrades.
        val promotedMarket = if (allowMarketPromotion) {
            val marketBaseCandidates = buildList {
                val pullbackPool = if (openOnCoin.isEmpty()) netRrMatched else scalingMatched
                pullbackPool
                    .filter { it.style.equals(STYLE_CONSERVATIVE_PULLBACK, ignoreCase = true) }
                    .sortedWith(
                        compareByDescending<SimSetupCandidateInput> { it.status.equals("READY", ignoreCase = true) }
                            .thenBy { abs(it.entryTriggerPrice - signal.currentPriceUsd) }
                            .thenByDescending { it.riskRewardRatio }
                    )
                    .forEach { add(it) }
                if (none { it === best }) add(best)
            }
            marketBaseCandidates.firstNotNullOfOrNull { candidate ->
                buildEligibleMarketMomentumCandidate(
                    baseSetup = candidate,
                    signal = signal,
                    spec = spec,
                    isCounterTrendHtf = isCounterTrendHtf,
                    openOnCoinEmpty = openOnCoin.isEmpty(),
                    executionConfig = executionConfig
                )
            }
        } else {
            null
        }
        return SimSetupEvaluation(setup = promotedMarket ?: best)
    }

    private const val MAX_MARKET_STOP_DISTANCE_PCT = 1.80
    private const val UNOBSTRUCTED_BASE_RR_THRESHOLD = 1.80
    private const val BE_TICK_OVERSHOOT_BUFFER_RATE = 0.0005 // 5 bps safety cushion against live tick overshoot

    private fun buildEligibleMarketMomentumCandidate(
        baseSetup: SimSetupCandidateInput,
        signal: SimConfluenceSignalInput,
        spec: SimBotProfileSpec,
        isCounterTrendHtf: Boolean,
        openOnCoinEmpty: Boolean,
        executionConfig: ExchangeExecutionConfig = ExchangeExecutionConfig.ZERO_FRICTION_LEGACY
    ): SimSetupCandidateInput? {
        if (!spec.allowMarketMomentumEntry || !openOnCoinEmpty || isCounterTrendHtf) return null
        if (signal.hasConflict) return null
        if (signal.smartAlerts.any { it in MARKET_ENTRY_BLOCKED_ALERTS }) return null
        if (!baseSetup.status.equals("READY", ignoreCase = true)) return null

        val isSqueezeBreakout = signal.marketRegime.equals("SQUEEZE_BREAKOUT", ignoreCase = true)
        val regimeAligned = when (baseSetup.direction) {
            SimTradeDirection.LONG ->
                signal.marketRegime.equals("TRENDING_UP", ignoreCase = true) || isSqueezeBreakout
            SimTradeDirection.SHORT ->
                signal.marketRegime.equals("TRENDING_DOWN", ignoreCase = true) || isSqueezeBreakout
        }
        if (!regimeAligned) return null

        // M12: Require higher conviction on already-trending moves than on fresh SQUEEZE_BREAKOUT releases
        val requiredMarketScore = if (isSqueezeBreakout) {
            spec.marketEntryMinScore
        } else {
            spec.marketTrendEntryMinScore
        }
        if (abs(signal.score) < requiredMarketScore) return null

        val spot = signal.currentPriceUsd
        // M12 + P1: Reject chasing spot beyond maxMarketStructureExtensionPct in TRENDING_*
        // and apply a more tolerant 1.8x ceiling in SQUEEZE_BREAKOUT (never unlimited).
        if (baseSetup.style.equals(STYLE_CONSERVATIVE_PULLBACK, ignoreCase = true) &&
            spec.maxMarketStructureExtensionPct > 0.0
        ) {
            val structureExtensionPct = when (baseSetup.direction) {
                SimTradeDirection.LONG -> ((spot - baseSetup.entryTriggerPrice) / spot) * 100.0
                SimTradeDirection.SHORT -> ((baseSetup.entryTriggerPrice - spot) / spot) * 100.0
            }
            val extensionCap = if (isSqueezeBreakout) {
                spec.maxMarketStructureExtensionPct * 1.8
            } else {
                spec.maxMarketStructureExtensionPct
            }
            if (structureExtensionPct > extensionCap) return null
        }

        val spotStopDist = abs(spot - baseSetup.stopLossPrice)
        if (spotStopDist <= spot * 1e-6) return null
        val spotStopPct = (spotStopDist / spot) * 100.0
        // M13: Hard 1.80% ceiling on MARKET_MOMENTUM stop distance so live market entries never chase far from structure
        if (spotStopPct + 1e-6 < spec.minStopDistancePct || spotStopPct > MAX_MARKET_STOP_DISTANCE_PCT) {
            return null
        }

        // Preserve hard barrier TP1 when base setup was clamped by a nearby wall (baseActualRr < 1.80);
        // otherwise recalibrate TP1/TP2 from live spot so pullback-anchored targets don't artificially compress R:R.
        val baseStopDist = abs(baseSetup.entryTriggerPrice - baseSetup.stopLossPrice)
        val baseActualRr = if (baseStopDist > baseSetup.entryTriggerPrice * 1e-6) {
            abs(baseSetup.target1Price - baseSetup.entryTriggerPrice) / baseStopDist
        } else {
            baseSetup.riskRewardRatio
        }
        val (marketTp1, marketTp2) = if (baseActualRr >= UNOBSTRUCTED_BASE_RR_THRESHOLD) {
            val targetTp1R = min(baseActualRr, 1.85).coerceAtLeast(max(spec.minRiskReward, 1.55))
            val targetTp2R = targetTp1R + 0.90
            when (baseSetup.direction) {
                SimTradeDirection.LONG -> {
                    val tp1 = max(baseSetup.target1Price, spot + spotStopDist * targetTp1R)
                    val tp2 = max(baseSetup.target2Price, max(spot + spotStopDist * targetTp2R, tp1 + spotStopDist * 0.5))
                    tp1 to tp2
                }
                SimTradeDirection.SHORT -> {
                    val tp1 = min(baseSetup.target1Price, (spot - spotStopDist * targetTp1R).coerceAtLeast(spot * 0.30))
                    val tp2 = min(
                        baseSetup.target2Price,
                        min(spot - spotStopDist * targetTp2R, tp1 - spotStopDist * 0.5).coerceAtLeast(spot * 0.15)
                    )
                    tp1 to tp2
                }
            }
        } else {
            baseSetup.target1Price to baseSetup.target2Price
        }

        val spotTp1Dist = abs(marketTp1 - spot)
        if (spotTp1Dist <= spot * 1e-6) return null
        val spotGrossRr = spotTp1Dist / spotStopDist
        if (spotGrossRr < spec.minRiskReward) return null

        val marketCandidate = baseSetup.copy(
            style = STYLE_MARKET_MOMENTUM,
            entryLow = spot,
            entryHigh = spot,
            entryTriggerPrice = spot,
            target1Price = marketTp1,
            target2Price = marketTp2,
            riskRewardRatio = spotGrossRr
        )
        if (!isSetupGeometryValid(marketCandidate, spec.minStopDistancePct, spot)) return null
        val spotNetRr = calculateNetRiskReward(
            entryPrice = spot,
            stopLossPrice = marketCandidate.stopLossPrice,
            target1Price = marketCandidate.target1Price,
            feeRate = executionConfig.takerFeeRate,
            exitTpFeeRate = executionConfig.makerFeeRate,
            exitSlFeeRate = executionConfig.takerFeeRate,
            entryFrictionRate = executionConfig.marketFrictionRate,
            stopFrictionRate = executionConfig.stopFrictionRate
        )
        if (spotNetRr < spec.minNetRiskReward) return null
        return marketCandidate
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
        style: String,
        direction: SimTradeDirection,
        price: Double,
        entryLow: Double,
        entryHigh: Double,
        entryTriggerPrice: Double
    ): Boolean {
        if (isMarketStyle(style)) return true
        // M9: Breakout entries use stop-entry semantics (trigger only when price breaks through level)
        if (isBreakoutStyle(style)) {
            return when (direction) {
                SimTradeDirection.LONG -> price >= entryTriggerPrice
                SimTradeDirection.SHORT -> price <= entryTriggerPrice
            }
        }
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
                style = setup.style,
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
     * Net Risk/Reward ratio at TP1 after entry/exit trading fees and expected aggressive execution
     * friction (spread + slippage). Defaults to symmetric round-trip fees with zero friction so
     * existing pure tests remain exact while realistic exchange configs account for maker/taker
     * asymmetry and stop/market slippage.
     */
    fun calculateNetRiskReward(
        entryPrice: Double,
        stopLossPrice: Double,
        target1Price: Double,
        feeRate: Double = SIM_BOT_DEFAULT_FEE_RATE,
        exitTpFeeRate: Double = feeRate,
        exitSlFeeRate: Double = feeRate,
        entryFrictionRate: Double = 0.0,
        stopFrictionRate: Double = 0.0
    ): Double {
        if (
            !entryPrice.isFinite() || entryPrice <= 0.0 ||
            !stopLossPrice.isFinite() || stopLossPrice <= 0.0 ||
            !target1Price.isFinite() || target1Price <= 0.0
        ) {
            return 0.0
        }
        val safeEntryFee = feeRate.coerceAtLeast(0.0)
        val safeTpFee = exitTpFeeRate.coerceAtLeast(0.0)
        val safeSlFee = exitSlFeeRate.coerceAtLeast(0.0)
        val safeEntryFriction = entryFrictionRate.coerceAtLeast(0.0)
        val safeStopFriction = stopFrictionRate.coerceAtLeast(0.0)
        val grossRiskPct = abs(entryPrice - stopLossPrice) / entryPrice
        val grossRewardPct = abs(target1Price - entryPrice) / entryPrice
        val netLossPct = grossRiskPct + safeEntryFee + safeSlFee + safeEntryFriction + safeStopFriction
        if (netLossPct <= 1e-6) return 0.0
        val netRewardPct = (grossRewardPct - safeEntryFee - safeTpFee - safeEntryFriction).coerceAtLeast(0.0)
        return netRewardPct / netLossPct
    }

    /**
     * Computes the effective symmetric slot count so small balances keep each order large enough
     * for clean TP1 + TP2 partial exits above exchange `minNotionalUsd` (at least $5 reference),
     * scaling back up to [SimBotProfileSpec.maxConcurrentPositions] as equity grows.
     */
    internal fun computeEffectiveSlotCount(
        equityUsd: Double,
        spec: SimBotProfileSpec,
        minOrderUsd: Double
    ): Int {
        val maxSlots = spec.maxConcurrentPositions.coerceAtLeast(1)
        if (maxSlots <= 1 || !equityUsd.isFinite() || equityUsd <= 0.0) return 1
        val minLegFraction = min(spec.tp1Fraction, spec.tp2Fraction)
        val splitReferenceMinUsd = max(minOrderUsd.coerceAtLeast(0.0), MIN_SPLIT_NOTIONAL_REFERENCE_USD)
        val minViableSplitSlotUsd = if (minLegFraction > 0.0) {
            splitReferenceMinUsd / minLegFraction
        } else {
            splitReferenceMinUsd
        }
        if (minViableSplitSlotUsd <= 0.0) return maxSlots
        val affordableSlots = (equityUsd / minViableSplitSlotUsd).toInt()
        return affordableSlots.coerceIn(1, maxSlots)
    }

    /**
     * Equity-anchored symmetric slot-based position sizing:
     * targetRisk = equity * riskPerTradePct, qty = targetRisk / |entry - stopLoss|,
     * capped by min(equity * maxExposurePct, equity / effectiveSlots) and fee-adjusted cash.
     * On small balances, `effectiveSlots` shrinks automatically so each slot stays large enough
     * for clean TP1 + TP2 partial exits above exchange `minNotionalUsd` (at least $5 reference).
     * When [symbolFilters] is provided, floors quantity to exchange `stepSize` and verifies
     * `minQty` and `minNotionalUsd` compliance.
     */
    fun calculatePositionSizing(
        equityUsd: Double,
        availableCashUsd: Double,
        profile: SimBotRiskProfile,
        entryPrice: Double,
        stopLossPrice: Double,
        symbolFilters: ExchangeSymbolFilters? = null,
        feeRate: Double = SimBotProfileMatrix.specFor(profile).feeRate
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
        val safeFeeRate = feeRate.coerceAtLeast(0.0)
        val minOrderUsd = symbolFilters?.minNotionalUsd ?: if (equityUsd < 100.0) 1.0 else 10.0
        // Symmetric slot-based sizing anchored to total equity so tick arrival order doesn't shrink
        // sequential positions, while collapsing slot count on small balances to keep TP1/TP2 viable.
        val effectiveSlots = computeEffectiveSlotCount(
            equityUsd = equityUsd,
            spec = spec,
            minOrderUsd = minOrderUsd
        )
        val slotNotionalCapUsd = equityUsd / effectiveSlots
        val targetRiskUsd = equityUsd * spec.riskPerTradePct
        val rawQty = targetRiskUsd / riskPerUnit
        val rawNotional = rawQty * entryPrice

        val maxNotionalByCash = availableCashUsd / (1.0 + safeFeeRate)
        val maxNotionalByExposure = min(equityUsd * spec.maxExposurePct, slotNotionalCapUsd)
        val cappedNotional = min(rawNotional, min(maxNotionalByCash, maxNotionalByExposure))
        if (cappedNotional < minOrderUsd) return null

        val rawFinalQty = cappedNotional / entryPrice
        val finalQty = if (symbolFilters != null) {
            symbolFilters.roundQtyDown(rawFinalQty)
        } else {
            rawFinalQty
        }
        if (symbolFilters != null && !symbolFilters.isOrderQuantityValid(finalQty, entryPrice)) {
            return null
        }
        val finalNotional = finalQty * entryPrice
        if (finalNotional < minOrderUsd - 1e-6) return null

        val actualRiskUsd = finalQty * riskPerUnit
        return SimPositionSizingResult(
            riskAllocatedUsd = actualRiskUsd,
            quantity = finalQty,
            notionalUsd = finalNotional
        )
    }

    fun armTrade(
        account: SimBotAccount,
        signal: SimConfluenceSignalInput,
        setup: SimSetupCandidateInput,
        nowMillis: Long,
        executionConfig: ExchangeExecutionConfig = ExchangeExecutionConfig.ZERO_FRICTION_LEGACY,
        symbolFilters: ExchangeSymbolFilters? = null
    ): SimEngineTransitionResult? {
        val spec = SimBotProfileMatrix.specFor(account.profile)
        val activeFilters = resolveActiveFilters(
            coinSymbol = signal.coinSymbol,
            referencePrice = signal.currentPriceUsd,
            equityUsd = account.totalRealizedEquityUsd,
            executionConfig = executionConfig,
            explicitFilters = symbolFilters
        )
        val normalizedSetup = quantizeSetupPrices(setup, activeFilters)
        // M5 & M6: Ensure geometry & sizing are valid at live spot too when an order would fill immediately
        if (!isSetupGeometryValid(normalizedSetup, spec.minStopDistancePct, signal.currentPriceUsd)) {
            return null
        }
        val fillsImmediately = signal.currentPriceUsd.isFinite() && signal.currentPriceUsd > 0.0 &&
            isPriceInImmediateFillRegion(
                style = normalizedSetup.style,
                direction = normalizedSetup.direction,
                price = signal.currentPriceUsd,
                entryLow = normalizedSetup.entryLow,
                entryHigh = normalizedSetup.entryHigh,
                entryTriggerPrice = normalizedSetup.entryTriggerPrice
            )
        val isAggressiveEntry = isMarketStyle(normalizedSetup.style) || isBreakoutStyle(normalizedSetup.style)
        val entryFeeRate = if (isAggressiveEntry) executionConfig.takerFeeRate else executionConfig.makerFeeRate
        val sizingEntryPrice = if (fillsImmediately) signal.currentPriceUsd else normalizedSetup.entryTriggerPrice
        val sizing = calculatePositionSizing(
            equityUsd = account.totalRealizedEquityUsd,
            availableCashUsd = account.cashAvailableUsd,
            profile = account.profile,
            entryPrice = sizingEntryPrice,
            stopLossPrice = normalizedSetup.stopLossPrice,
            symbolFilters = activeFilters,
            feeRate = entryFeeRate
        ) ?: return null
        val estimatedEntryFee = sizing.notionalUsd * entryFeeRate
        val orderMarginLock = (sizing.notionalUsd + estimatedEntryFee)
            .coerceAtMost(account.cashAvailableUsd)
        val updatedAccount = account.copy(
            cashAvailableUsd = (account.cashAvailableUsd - orderMarginLock).coerceAtLeast(0.0),
            reservedMarginUsd = account.reservedMarginUsd + orderMarginLock,
            updatedAtMillis = nowMillis
        )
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
            direction = normalizedSetup.direction,
            status = SimTradeStatus.ARMED,
            setupStyle = normalizedSetup.style,
            setupAnchor = normalizedSetup.anchor,
            horizon = signal.horizon,
            entryLow = normalizedSetup.entryLow,
            entryHigh = normalizedSetup.entryHigh,
            entryTriggerPrice = normalizedSetup.entryTriggerPrice,
            avgEntryPrice = normalizedSetup.entryTriggerPrice,
            initialStopLossPrice = normalizedSetup.stopLossPrice,
            currentStopLossPrice = normalizedSetup.stopLossPrice,
            target1Price = normalizedSetup.target1Price,
            target2Price = normalizedSetup.target2Price,
            plannedRiskReward = normalizedSetup.riskRewardRatio,
            riskAllocatedUsd = sizing.riskAllocatedUsd,
            initialQuantity = sizing.quantity,
            remainingQuantity = sizing.quantity,
            reservedMarginUsd = orderMarginLock, // Locked immediately on arming (matches real exchange order margin hold)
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
            entryHtfTrend = signal.higherTimeframeTrend.trim().uppercase(java.util.Locale.US).ifBlank { "UNKNOWN" },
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
            updatedAccount = updatedAccount,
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
        nowMillis: Long,
        executionConfig: ExchangeExecutionConfig = ExchangeExecutionConfig.ZERO_FRICTION_LEGACY,
        symbolFilters: ExchangeSymbolFilters? = null
    ): SimOrderRenewalResult? {
        if (existingTrade.status != SimTradeStatus.ARMED) return null
        if (existingTrade.coinId != signal.coinId) return null
        val spot = signal.currentPriceUsd
        if (!spot.isFinite() || spot <= 0.0) return null

        val spec = SimBotProfileMatrix.specFor(account.profile)
        if ((nowMillis - existingTrade.createdAtMillis) < spec.renewMinAgeMillis) return null

        val otherActiveTrades = activeTrades.filterNot { it.id == existingTrade.id }
        // M12: Never promote an existing ARMED limit/breakout order into a late MARKET_MOMENTUM chase
        val freshEval = evaluateSetupWithReason(
            signal = signal,
            profile = account.profile,
            activeTrades = otherActiveTrades,
            lastClosedAtMillis = null,
            nowMillis = nowMillis,
            executionConfig = executionConfig,
            allowMarketPromotion = false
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

        if (isMarketStyle(existingTrade.setupStyle)) return null

        val isSameDirectionTrailing = newSetup.direction == existingTrade.direction &&
            when {
                isBreakoutStyle(existingTrade.setupStyle) && isBreakoutStyle(newSetup.style) ->
                    when (existingTrade.direction) {
                        SimTradeDirection.LONG ->
                            spot < oldEntry && newSetup.entryTriggerPrice < oldEntry && newSetup.entryTriggerPrice > spot
                        SimTradeDirection.SHORT ->
                            spot > oldEntry && newSetup.entryTriggerPrice > oldEntry && newSetup.entryTriggerPrice < spot
                    }
                else ->
                    when (existingTrade.direction) {
                        SimTradeDirection.LONG ->
                            spot > oldEntry && newSetup.entryTriggerPrice > oldEntry
                        SimTradeDirection.SHORT ->
                            spot < oldEntry && newSetup.entryTriggerPrice < oldEntry
                    }
            } &&
            oldDistancePct >= driftThresholdPct &&
            newDistancePct < oldDistancePct &&
            shiftPct >= spec.renewShiftMinPct

        // Pending OPEN order improvement during a mild pullback: replace with a better lower LONG
        // (or higher SHORT) support/resistance before execution without stacking duplicate pending orders.
        val prevSpot = existingTrade.lastObservedPrice
        val isPullbackBetterPrice = newSetup.direction == existingTrade.direction &&
            !isBreakoutStyle(existingTrade.setupStyle) &&
            !isBreakoutStyle(newSetup.style) &&
            !isMarketStyle(newSetup.style) &&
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

        val cancelAccount = releaseArmedReservation(account, existingTrade, nowMillis)
        val armedTransition = armTrade(
            account = cancelAccount,
            signal = signal,
            setup = newSetup,
            nowMillis = nowMillis,
            executionConfig = executionConfig,
            symbolFilters = symbolFilters
        ) ?: return null

        val spotSnapshot = formatSpotSnapshot(oldEntry, spot)
        val reasonDetail = when {
            isDirectionReversed ->
                "Ordem renovada: direção invertida (${existingTrade.direction.name} → ${newSetup.direction.name}) · nova entrada $${formatEventPrice(newSetup.entryTriggerPrice)} · $spotSnapshot"
            isPullbackBetterPrice ->
                "Ordem renovada: recuo com melhor ponto de entrada · nova entrada $${formatEventPrice(newSetup.entryTriggerPrice)} · $spotSnapshot"
            else ->
                "Ordem renovada: preço afastou ${String.format(java.util.Locale.US, "%.2f", oldDistancePct)}% · nova entrada $${formatEventPrice(newSetup.entryTriggerPrice)} · $spotSnapshot"
        }
        val cancelTransition = SimEngineTransitionResult(
            updatedAccount = cancelAccount,
            updatedTrade = existingTrade.copy(
                status = SimTradeStatus.CANCELLED,
                reservedMarginUsd = 0.0,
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
        adverseFlowSustained: Boolean = true,
        executionConfig: ExchangeExecutionConfig = ExchangeExecutionConfig.ZERO_FRICTION_LEGACY,
        symbolFilters: ExchangeSymbolFilters? = null
    ): SimEngineTransitionResult? {
        if (!currentPrice.isFinite() || currentPrice <= 0.0 || !trade.status.isActive) {
            return null
        }

        val spec = SimBotProfileMatrix.specFor(trade.profile)
        val useCustomFeeOverride = abs(feeRate - spec.feeRate) > 1e-9
        val effectiveMakerFee = if (useCustomFeeOverride) feeRate else executionConfig.makerFeeRate
        val effectiveTakerFee = if (useCustomFeeOverride) feeRate else executionConfig.takerFeeRate
        val activeFilters = resolveActiveFilters(
            coinSymbol = trade.coinSymbol,
            referencePrice = currentPrice,
            equityUsd = account.totalRealizedEquityUsd,
            executionConfig = executionConfig,
            explicitFilters = symbolFilters
        )

        return when (trade.status) {
            SimTradeStatus.ARMED -> evaluateArmedTrade(
                account = account,
                trade = trade,
                price = currentPrice,
                nowMillis = nowMillis,
                makerFeeRate = effectiveMakerFee,
                takerFeeRate = effectiveTakerFee,
                signal = signal,
                executionConfig = executionConfig,
                symbolFilters = activeFilters
            )
            SimTradeStatus.OPEN -> evaluateOpenTrade(
                account = account,
                trade = trade,
                price = currentPrice,
                nowMillis = nowMillis,
                makerFeeRate = effectiveMakerFee,
                takerFeeRate = effectiveTakerFee,
                signal = signal,
                adverseFlowSustained = adverseFlowSustained,
                executionConfig = executionConfig,
                symbolFilters = activeFilters
            )
            SimTradeStatus.PARTIAL_TP1 -> evaluatePartialTp1Trade(
                account = account,
                trade = trade,
                price = currentPrice,
                nowMillis = nowMillis,
                makerFeeRate = effectiveMakerFee,
                takerFeeRate = effectiveTakerFee,
                signal = signal,
                executionConfig = executionConfig,
                symbolFilters = activeFilters
            )
            else -> null
        }
    }

    private const val ARMED_FILL_REVALIDATION_MIN_AGE_MILLIS = 1_000L

    private fun evaluateArmedTrade(
        account: SimBotAccount,
        trade: SimulatedTrade,
        price: Double,
        nowMillis: Long,
        makerFeeRate: Double,
        takerFeeRate: Double,
        signal: SimConfluenceSignalInput? = null,
        executionConfig: ExchangeExecutionConfig = ExchangeExecutionConfig.ZERO_FRICTION_LEGACY,
        symbolFilters: ExchangeSymbolFilters? = null
    ): SimEngineTransitionResult? {
        // Expire stale pending setup
        if (nowMillis >= trade.expiresAtMillis) {
            return SimEngineTransitionResult(
                updatedAccount = releaseArmedReservation(account, trade, nowMillis),
                updatedTrade = trade.copy(
                    status = SimTradeStatus.EXPIRED,
                    reservedMarginUsd = 0.0,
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
                        detail = "Setup expirou sem atingir a entrada · ${formatSpotSnapshot(trade.entryTriggerPrice, price)}",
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
                updatedAccount = releaseArmedReservation(account, trade, nowMillis),
                updatedTrade = trade.copy(
                    status = SimTradeStatus.CANCELLED,
                    reservedMarginUsd = 0.0,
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
                        detail = "Setup invalidado antes da entrada (tocou Stop $${formatEventPrice(trade.initialStopLossPrice)}) · ${formatSpotSnapshot(trade.entryTriggerPrice, price)}",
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
        val ranAwayFromEntry = when {
            isMarketStyle(trade.setupStyle) -> false
            isBreakoutStyle(trade.setupStyle) -> when (trade.direction) {
                SimTradeDirection.LONG -> price < trade.entryTriggerPrice && driftedPct > runawayLimitPct
                SimTradeDirection.SHORT -> price > trade.entryTriggerPrice && driftedPct > runawayLimitPct
            }
            else -> when (trade.direction) {
                SimTradeDirection.LONG -> price > trade.entryTriggerPrice && driftedPct > runawayLimitPct
                SimTradeDirection.SHORT -> price < trade.entryTriggerPrice && driftedPct > runawayLimitPct
            }
        }
        if (ranAwayFromEntry) {
            return SimEngineTransitionResult(
                updatedAccount = releaseArmedReservation(account, trade, nowMillis),
                updatedTrade = trade.copy(
                    status = SimTradeStatus.CANCELLED,
                    reservedMarginUsd = 0.0,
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
                        detail = "Ordem armada cancelada: preço afastou ${String.format(java.util.Locale.US, "%.2f", driftedPct)}% da entrada · ${formatSpotSnapshot(trade.entryTriggerPrice, price)}",
                        timestampMillis = nowMillis
                    )
                )
            )
        }

        // Check entry fill condition (M9: stop-entry semantics for breakout, limit-entry for pullback, instant for market)
        val prevPrice = trade.lastObservedPrice
        val triggered = when {
            isMarketStyle(trade.setupStyle) -> true
            isBreakoutStyle(trade.setupStyle) -> when (trade.direction) {
                SimTradeDirection.LONG ->
                    price >= trade.entryTriggerPrice || (prevPrice < trade.entryTriggerPrice && price >= trade.entryTriggerPrice)
                SimTradeDirection.SHORT ->
                    price <= trade.entryTriggerPrice || (prevPrice > trade.entryTriggerPrice && price <= trade.entryTriggerPrice)
            }
            else -> {
                val inZone = price >= min(trade.entryLow, trade.entryHigh) &&
                    price <= max(trade.entryLow, trade.entryHigh)
                val crossedTrigger = when (trade.direction) {
                    SimTradeDirection.LONG ->
                        price <= trade.entryTriggerPrice || (prevPrice > trade.entryTriggerPrice && price <= trade.entryTriggerPrice)
                    SimTradeDirection.SHORT ->
                        price >= trade.entryTriggerPrice || (prevPrice < trade.entryTriggerPrice && price >= trade.entryTriggerPrice)
                }
                inZone || crossedTrigger
            }
        }

        if (!triggered) {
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
            // M10: Allow small hysteresis (5 pts) on delayed fills so natural pullback cooling doesn't cancel valid entries
            val revalidationMinScore = (effectiveMinScore - spec.delayedFillScoreHysteresis).coerceAtLeast(15)
            val blockedAlert = signal.smartAlerts.firstOrNull { it in spec.blockedAlerts }
            val invalidReason: String? = when {
                !directionMatches ->
                    "Ordem armada cancelada no gatilho: direção da confluência virou (Score ${signal.score})"
                isCounterTrendHtf && spec.blockCounterTrendHtf ->
                    "Ordem armada cancelada no gatilho: contra-tendência no 1h (${signal.higherTimeframeTrend})"
                abs(signal.score) < revalidationMinScore ->
                    "Ordem armada cancelada no gatilho: score caiu para ${signal.score} (mín. ±$revalidationMinScore)"
                blockedAlert != null ->
                    "Ordem armada cancelada no gatilho: alerta bloqueado ($blockedAlert)"
                signal.hasConflict && (trade.profile != SimBotRiskProfile.ADVANCED || isCounterTrendHtf) ->
                    "Ordem armada cancelada no gatilho: conflito entre pilares de confluência"
                else -> null
            }
            if (invalidReason != null) {
                return SimEngineTransitionResult(
                    updatedAccount = releaseArmedReservation(account, trade, nowMillis),
                    updatedTrade = trade.copy(
                        status = SimTradeStatus.CANCELLED,
                        reservedMarginUsd = 0.0,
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
                            detail = "$invalidReason · ${formatSpotSnapshot(trade.entryTriggerPrice, price)}",
                            timestampMillis = nowMillis
                        )
                    )
                )
            }
        }

        // Exchange realism: apply adverse half-spread + market slippage on aggressive fills
        // (MARKET_MOMENTUM & BREAKOUT_MOMENTUM stop-entries); resting pullback limits use maker fee.
        val isAggressiveEntry = isMarketStyle(trade.setupStyle) || isBreakoutStyle(trade.setupStyle)
        val entryFeeRate = if (isAggressiveEntry) takerFeeRate else makerFeeRate
        val fillPrice = if (isAggressiveEntry && executionConfig.marketFrictionRate > 0.0) {
            ExchangeExecutionMath.applyAdverseFriction(
                referencePrice = price,
                side = ExchangeExecutionMath.entrySideFor(trade.direction),
                frictionRate = executionConfig.marketFrictionRate,
                filters = symbolFilters
            )
        } else if (symbolFilters != null) {
            symbolFilters.roundPrice(price)
        } else {
            price
        }

        // M5: Enforce minimum real stop distance at actual fill price so fills deep inside the zone
        // never open with a micro stop (< minStopDistancePct) vulnerable to 15m noise
        val actualStopDistancePct = (abs(fillPrice - trade.initialStopLossPrice) / fillPrice) * 100.0
        if (spec.minStopDistancePct > 0.0 && actualStopDistancePct + 1e-6 < spec.minStopDistancePct) {
            return SimEngineTransitionResult(
                updatedAccount = releaseArmedReservation(account, trade, nowMillis),
                updatedTrade = trade.copy(
                    status = SimTradeStatus.CANCELLED,
                    reservedMarginUsd = 0.0,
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
                        detail = "Ordem armada cancelada no gatilho: stop real muito curto (${String.format(java.util.Locale.US, "%.2f", actualStopDistancePct)}% < ${String.format(java.util.Locale.US, "%.2f", spec.minStopDistancePct)}%) · ${formatSpotSnapshot(trade.entryTriggerPrice, price)}",
                        timestampMillis = nowMillis
                    )
                )
            )
        }

        // Release this order's own locked collateral into the settlement pool, then settle its
        // committed quantity (real exchange order-book semantics). Legacy rows with 0 reserved
        // margin fall back to fresh position sizing for seamless backwards compatibility.
        val settlementAccount = releaseArmedReservation(account, trade, nowMillis)
        val sizing = if (trade.reservedMarginUsd > 0.0 && trade.initialQuantity > 0.0) {
            settleCommittedOrderSizing(
                committedQty = trade.initialQuantity,
                availableCashUsd = settlementAccount.cashAvailableUsd,
                equityUsd = settlementAccount.totalRealizedEquityUsd,
                fillPrice = fillPrice,
                stopLossPrice = trade.initialStopLossPrice,
                symbolFilters = symbolFilters,
                feeRate = entryFeeRate,
                maxRiskUsd = settlementAccount.totalRealizedEquityUsd * spec.riskPerTradePct * 1.15
            )
        } else {
            calculatePositionSizing(
                equityUsd = settlementAccount.totalRealizedEquityUsd,
                availableCashUsd = settlementAccount.cashAvailableUsd,
                profile = trade.profile,
                entryPrice = fillPrice,
                stopLossPrice = trade.initialStopLossPrice,
                symbolFilters = symbolFilters,
                feeRate = entryFeeRate
            )
        } ?: return SimEngineTransitionResult(
            updatedAccount = settlementAccount,
            updatedTrade = trade.copy(
                status = SimTradeStatus.CANCELLED,
                reservedMarginUsd = 0.0,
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
                    detail = "Saldo insuficiente para executar entrada · ${formatSpotSnapshot(trade.entryTriggerPrice, price)}",
                    timestampMillis = nowMillis
                )
            )
        )

        val (rawRecalTp1, rawRecalTp2, recalRr) = recalibrateTargetsForFill(trade = trade, fillPrice = fillPrice)
        val recalTp1 = symbolFilters?.roundPrice(rawRecalTp1) ?: rawRecalTp1
        val recalTp2 = symbolFilters?.roundPrice(rawRecalTp2) ?: rawRecalTp2
        // M8: Reject execution if adverse fill gap compressed net R:R after fees below profile floor
        val actualNetRr = calculateNetRiskReward(
            entryPrice = fillPrice,
            stopLossPrice = trade.initialStopLossPrice,
            target1Price = recalTp1,
            feeRate = entryFeeRate,
            exitTpFeeRate = makerFeeRate,
            exitSlFeeRate = takerFeeRate,
            entryFrictionRate = 0.0, // already baked into fillPrice
            stopFrictionRate = executionConfig.stopFrictionRate
        )
        if (spec.minNetRiskReward > 0.0 && actualNetRr < spec.minNetRiskReward) {
            return SimEngineTransitionResult(
                updatedAccount = settlementAccount,
                updatedTrade = trade.copy(
                    status = SimTradeStatus.CANCELLED,
                    reservedMarginUsd = 0.0,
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
                        detail = "Ordem armada cancelada no gatilho: R:R líquido pós-taxas baixo (${String.format(java.util.Locale.US, "%.2f", actualNetRr)} < ${String.format(java.util.Locale.US, "%.2f", spec.minNetRiskReward)}) · ${formatSpotSnapshot(trade.entryTriggerPrice, price)}",
                        timestampMillis = nowMillis
                    )
                )
            )
        }
        val entryFee = sizing.notionalUsd * entryFeeRate
        val updatedAccount = settlementAccount.copy(
            cashAvailableUsd = (settlementAccount.cashAvailableUsd - sizing.notionalUsd - entryFee).coerceAtLeast(0.0),
            reservedMarginUsd = settlementAccount.reservedMarginUsd + sizing.notionalUsd,
            realizedPnlUsd = settlementAccount.realizedPnlUsd - entryFee,
            updatedAtMillis = nowMillis
        )
        val updatedTrade = trade.copy(
            status = SimTradeStatus.OPEN,
            avgEntryPrice = fillPrice,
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
        val liquidityTag = if (isAggressiveEntry) "TAKER" else "MAKER"
        val ledger = SimulatedLedgerEntry(
            tradeId = trade.id,
            coinId = trade.coinId,
            coinSymbol = trade.coinSymbol,
            type = ledgerType,
            direction = trade.direction,
            quantity = sizing.quantity,
            unitPrice = fillPrice,
            notionalUsd = sizing.notionalUsd,
            feeUsd = entryFee,
            realizedPnlUsd = -entryFee,
            timestampMillis = nowMillis,
            note = "Entrada ${trade.profile.storageKey} $liquidityTag (Score ${trade.entryScore})"
        )
        val event = SimulatedTradeEvent(
            tradeId = trade.id,
            type = SimTradeEventType.ENTRY_FILLED,
            price = fillPrice,
            detail = "Executado ${trade.direction.name} $liquidityTag qty=${sizing.quantity}",
            timestampMillis = nowMillis
        )
        val stopSide = if (trade.direction == SimTradeDirection.LONG) "SELL STOP" else "BUY STOP"
        val stopOrderEvent = SimulatedTradeEvent(
            tradeId = trade.id,
            type = SimTradeEventType.STOP_ORDER_CREATED,
            price = trade.initialStopLossPrice,
            detail = "Ordem $stopSide reduce-only criada em $${formatTinyUsd(trade.initialStopLossPrice)} (qty=${sizing.quantity})",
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
                entryPrice = fillPrice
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
        feeRate: Double,
        stopFrictionRate: Double = 0.0
    ): Double {
        if (!avgEntryPrice.isFinite() || avgEntryPrice <= 0.0) return avgEntryPrice
        // M14: 3x single-side feeRate (0.30% at 0.10%/side) + realistic stop friction + 5 bps tick overshoot cushion (~0.42%)
        val safeStopFriction = stopFrictionRate.coerceAtLeast(0.0)
        val overshootCushion = if (safeStopFriction > 0.0) BE_TICK_OVERSHOOT_BUFFER_RATE else 0.0
        val feeBufferPct = (feeRate * 3.0 + safeStopFriction + overshootCushion).coerceAtLeast(0.002)
        val tp1Span = abs(target1Price - avgEntryPrice)
        val maxAllowedOffset = tp1Span * 0.35
        val offset = min(avgEntryPrice * feeBufferPct, maxAllowedOffset)
        return when (direction) {
            SimTradeDirection.LONG -> avgEntryPrice + offset
            SimTradeDirection.SHORT -> (avgEntryPrice - offset).coerceAtLeast(avgEntryPrice * 0.1)
        }
    }

    private fun calculateTrailingStopCandidate(
        trade: SimulatedTrade,
        price: Double,
        liveAtrPct: Double? = null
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

        val baseAtrPct = trade.entryAtrPct.takeIf { it.isFinite() && it > 0.0 } ?: 1.5
        val safeAtrPct = if (liveAtrPct != null && liveAtrPct.isFinite() && liveAtrPct > 0.0) {
            max(baseAtrPct * 0.5, liveAtrPct)
        } else {
            baseAtrPct
        }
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

    /**
     * P1: Identifies a stale unexecuted ARMED order in the same direction that can be safely
     * preempted when [maxSameDirectionCoins] blocks a clearly superior READY setup on another coin.
     */
    fun findPreemptableArmedTrade(
        candidateSignal: SimConfluenceSignalInput,
        profile: SimBotRiskProfile,
        activeTrades: List<SimulatedTrade>,
        nowMillis: Long
    ): SimulatedTrade? {
        if (candidateSignal.hasConflict) return null
        val spec = SimBotProfileMatrix.specFor(profile)
        val hasReadySetup = candidateSignal.setups.any { it.status.equals("READY", ignoreCase = true) }
        if (!hasReadySetup) return null
        if (activeTrades.any { it.coinId == candidateSignal.coinId && it.status.isActive }) return null
        val candidateDirection = when {
            candidateSignal.score > 0 -> SimTradeDirection.LONG
            candidateSignal.score < 0 -> SimTradeDirection.SHORT
            else -> return null
        }
        val sameDirCoins = activeTrades
            .asSequence()
            .filter { it.status.isActive && it.direction == candidateDirection }
            .map { it.coinId }
            .toSet()
        if (sameDirCoins.size < spec.maxSameDirectionCoins) return null

        val minStaleAgeMillis = max(spec.renewMinAgeMillis * 2L, 5L * 60_000L)
        return activeTrades
            .filter {
                it.status == SimTradeStatus.ARMED &&
                    it.direction == candidateDirection &&
                    it.coinId != candidateSignal.coinId &&
                    (nowMillis - it.createdAtMillis) >= minStaleAgeMillis &&
                    abs(candidateSignal.score) >= abs(it.entryScore) + 12
            }
            .minByOrNull { abs(it.entryScore) }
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
        feeRate: Double,
        stopFrictionRate: Double = 0.0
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
            feeRate = feeRate,
            stopFrictionRate = stopFrictionRate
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
        feeRate: Double,
        stopFrictionRate: Double = 0.0
    ): Triple<Double, SimTradeEventType, String>? {
        val spec = SimBotProfileMatrix.specFor(trade.profile)
        if (newMfePct < spec.profitLockActivationMfePct) return null
        val entry = trade.avgEntryPrice
        if (!entry.isFinite() || entry <= 0.0) return null

        val beStop = calculateBreakEvenStopPrice(
            direction = trade.direction,
            avgEntryPrice = entry,
            target1Price = trade.target1Price,
            feeRate = feeRate,
            stopFrictionRate = stopFrictionRate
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
        makerFeeRate: Double,
        takerFeeRate: Double,
        signal: SimConfluenceSignalInput? = null,
        adverseFlowSustained: Boolean = true,
        executionConfig: ExchangeExecutionConfig = ExchangeExecutionConfig.ZERO_FRICTION_LEGACY,
        symbolFilters: ExchangeSymbolFilters? = null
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
                feeRate = takerFeeRate,
                stopFrictionRate = executionConfig.stopFrictionRate
            )
            // M14 + P1: Distinguish flat/near-BE protected exits (DEFENSIVE_BE) from stops strictly
            // locked in profit beyond break-even (PRE_TP1_PROFIT_LOCK); neither is ever classified as SL_FULL.
            val isPreTp1ProfitLock = when (trade.direction) {
                SimTradeDirection.LONG -> trade.currentStopLossPrice > beStop + trade.avgEntryPrice * 1e-4
                SimTradeDirection.SHORT -> trade.currentStopLossPrice < beStop - trade.avgEntryPrice * 1e-4
            }
            val isDefensiveBe = !isPreTp1ProfitLock && when (trade.direction) {
                SimTradeDirection.LONG ->
                    trade.currentStopLossPrice >= trade.avgEntryPrice ||
                        trade.currentStopLossPrice >= beStop - trade.avgEntryPrice * 1e-4
                SimTradeDirection.SHORT ->
                    trade.currentStopLossPrice <= trade.avgEntryPrice ||
                        trade.currentStopLossPrice <= beStop + trade.avgEntryPrice * 1e-4
            }
            val closeReason = when {
                isPreTp1ProfitLock -> SimTradeCloseReason.PRE_TP1_PROFIT_LOCK
                isDefensiveBe -> SimTradeCloseReason.DEFENSIVE_BE
                else -> SimTradeCloseReason.SL_FULL
            }
            val eventType = when {
                isPreTp1ProfitLock -> SimTradeEventType.TRAILING_STOP_HIT
                isDefensiveBe -> SimTradeEventType.BREAK_EVEN_HIT
                else -> SimTradeEventType.STOP_LOSS_HIT
            }
            val eventDetail = when {
                isPreTp1ProfitLock -> "Trava de lucro pré-TP1 atingida"
                isDefensiveBe -> "Break-Even defensivo atingido (proteção de lucro/fluxo)"
                else -> "Stop Loss atingido"
            }
            val slExitPrice = if (executionConfig.stopFrictionRate > 0.0) {
                ExchangeExecutionMath.applyAdverseFriction(
                    referencePrice = price,
                    side = ExchangeExecutionMath.exitSideFor(trade.direction),
                    frictionRate = executionConfig.stopFrictionRate,
                    filters = symbolFilters
                )
            } else {
                price
            }
            return closeRemaining(
                account = account,
                trade = trade.copy(mfePct = newMfe, maePct = newMae),
                exitPrice = slExitPrice,
                nowMillis = nowMillis,
                feeRate = takerFeeRate,
                reason = closeReason,
                eventType = eventType,
                eventDetail = eventDetail
            )
        }

        if (hitTp1) {
            // Resting limit TP order fills at target1Price with maker fee + anti-dust quantity split
            val tp1ExecutionPrice = trade.target1Price
            val (closeQty, remainingQty) = if (symbolFilters != null) {
                symbolFilters.sanitizeTp1Split(
                    totalQty = trade.remainingQuantity,
                    desiredTp1Fraction = trade.tp1Fraction,
                    tp1Price = tp1ExecutionPrice,
                    tp2Price = trade.target2Price
                )
            } else {
                val qty = (trade.initialQuantity * trade.tp1Fraction).coerceAtMost(trade.remainingQuantity)
                qty to (trade.remainingQuantity - qty).coerceAtLeast(0.0)
            }
            val entryMarginReleased = if (remainingQty <= 1e-10) {
                trade.reservedMarginUsd
            } else {
                trade.reservedMarginUsd * (closeQty / trade.remainingQuantity.coerceAtLeast(1e-12))
            }
            val exitNotional = closeQty * tp1ExecutionPrice
            val exitFee = exitNotional * makerFeeRate
            val grossPnl = computePnl(trade.direction, trade.avgEntryPrice, tp1ExecutionPrice, closeQty)
            val netPnl = grossPnl - exitFee
            val newStop = if (SimBotProfileMatrix.specFor(trade.profile).moveStopToBreakEvenAfterTp1) {
                val rawBe = calculateBreakEvenStopPrice(
                    direction = trade.direction,
                    avgEntryPrice = trade.avgEntryPrice,
                    target1Price = trade.target1Price,
                    feeRate = takerFeeRate,
                    stopFrictionRate = executionConfig.stopFrictionRate
                )
                symbolFilters?.roundPrice(rawBe) ?: rawBe
            } else {
                trade.currentStopLossPrice
            }

            val updatedAccount = account.copy(
                cashAvailableUsd = (account.cashAvailableUsd + entryMarginReleased + netPnl).coerceAtLeast(0.0),
                reservedMarginUsd = (account.reservedMarginUsd - entryMarginReleased).coerceAtLeast(0.0),
                realizedPnlUsd = account.realizedPnlUsd + netPnl,
                updatedAtMillis = nowMillis
            )

            // If TP1 consumed 100% (safety guard or anti-dust consolidation), close fully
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
                    feeRate = makerFeeRate,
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
                calculateTrailingStopCandidate(updatedTrade, price, liveAtrPct = signal?.atrPercent)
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
            feeRate = takerFeeRate,
            stopFrictionRate = executionConfig.stopFrictionRate
        )
        if (profitLock != null) {
            val (rawStop, eventType, detail) = profitLock
            val newStop = symbolFilters?.roundPrice(rawStop) ?: rawStop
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
            feeRate = takerFeeRate,
            stopFrictionRate = executionConfig.stopFrictionRate
        )
        if (defensiveStop != null) {
            val (rawStop, detail) = defensiveStop
            val newStop = symbolFilters?.roundPrice(rawStop) ?: rawStop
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

        // P1: Pre-TP1 Time-Stop for stagnant trades (never closes trades that hit TP1 or achieved MFE >= timeStopMaxMfePct)
        val spec = SimBotProfileMatrix.specFor(trade.profile)
        val enteredAt = trade.enteredAtMillis
        if (!trade.tp1Hit && enteredAt != null && newMfe < spec.timeStopMaxMfePct) {
            val ageMillis = (nowMillis - enteredAt).coerceAtLeast(0L)
            if (ageMillis >= spec.timeStopExitMillis) {
                val exitPrice = if (executionConfig.marketFrictionRate > 0.0) {
                    ExchangeExecutionMath.applyAdverseFriction(
                        referencePrice = price,
                        side = ExchangeExecutionMath.exitSideFor(trade.direction),
                        frictionRate = executionConfig.marketFrictionRate,
                        filters = symbolFilters
                    )
                } else {
                    price
                }
                return closeRemaining(
                    account = account,
                    trade = trade.copy(mfePct = newMfe, maePct = newMae),
                    exitPrice = exitPrice,
                    nowMillis = nowMillis,
                    feeRate = takerFeeRate,
                    reason = SimTradeCloseReason.TIME_STOP,
                    eventType = SimTradeEventType.MANUAL_CLOSE,
                    eventDetail = "Time-Stop pré-TP1: trade estagnado por ${ageMillis / 3_600_000L}h (MFE ${String.format(java.util.Locale.US, "%.2f", newMfe)}%)"
                )
            } else if (ageMillis >= spec.timeStopTightenMillis) {
                val minStep = trade.avgEntryPrice * 0.001
                val tightenedRaw = ((price + trade.currentStopLossPrice) / 2.0)
                val canTighten = when (trade.direction) {
                    SimTradeDirection.LONG ->
                        tightenedRaw >= trade.currentStopLossPrice + minStep && tightenedRaw < price * 0.998
                    SimTradeDirection.SHORT ->
                        tightenedRaw <= trade.currentStopLossPrice - minStep && tightenedRaw > price * 1.002
                }
                if (canTighten) {
                    val newStop = symbolFilters?.roundPrice(tightenedRaw) ?: tightenedRaw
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
                                detail = "Aperto defensivo Time-Stop (${ageMillis / 3_600_000L}h sem TP1) · Stop → $${formatTinyUsd(newStop)}",
                                timestampMillis = nowMillis
                            )
                        ),
                        shouldPersist = true
                    )
                }
            }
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
        makerFeeRate: Double,
        takerFeeRate: Double,
        signal: SimConfluenceSignalInput? = null,
        executionConfig: ExchangeExecutionConfig = ExchangeExecutionConfig.ZERO_FRICTION_LEGACY,
        symbolFilters: ExchangeSymbolFilters? = null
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
                feeRate = takerFeeRate,
                stopFrictionRate = executionConfig.stopFrictionRate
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
            val slExitPrice = if (executionConfig.stopFrictionRate > 0.0) {
                ExchangeExecutionMath.applyAdverseFriction(
                    referencePrice = price,
                    side = ExchangeExecutionMath.exitSideFor(trade.direction),
                    frictionRate = executionConfig.stopFrictionRate,
                    filters = symbolFilters
                )
            } else {
                price
            }
            return closeRemaining(
                account = account,
                trade = trade.copy(mfePct = newMfe, maePct = newMae),
                exitPrice = slExitPrice,
                nowMillis = nowMillis,
                feeRate = takerFeeRate,
                reason = reason,
                eventType = eventType,
                eventDetail = eventDetail
            )
        }

        if (hitTp2) {
            // Resting limit TP2 order fills at target2Price with maker fee
            return closeRemaining(
                account = account,
                trade = trade.copy(mfePct = newMfe, maePct = newMae),
                exitPrice = trade.target2Price,
                nowMillis = nowMillis,
                feeRate = makerFeeRate,
                reason = SimTradeCloseReason.TP2,
                eventType = SimTradeEventType.TP2_HIT,
                eventDetail = "Alvo 2 atingido — posição encerrada"
            )
        }

        // Progressive monotonic Trailing Stop once price advances sufficiently past TP1 toward TP2
        val rawTrailingStop = calculateTrailingStopCandidate(
            trade = trade,
            price = price,
            liveAtrPct = signal?.atrPercent
        )
        val trailingStop = rawTrailingStop?.let { symbolFilters?.roundPrice(it) ?: it }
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
            updatedAccount = releaseArmedReservation(account, trade, nowMillis),
            updatedTrade = trade.copy(
                status = SimTradeStatus.CANCELLED,
                reservedMarginUsd = 0.0,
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

    /**
     * Cancels a stale, lower-score pending ([SimTradeStatus.ARMED]) order to free a slot
     * for a superior READY setup on another coin. Uses [SimTradeCloseReason.PREEMPTED]
     * and records the spot price snapshot so telemetry distinguishes preemption from
     * manual cancellations and same-coin renewals ([SimTradeCloseReason.REPLACED]).
     */
    fun preemptArmedTrade(
        account: SimBotAccount,
        trade: SimulatedTrade,
        exitPrice: Double,
        nowMillis: Long,
        replacementSymbol: String,
        replacementScore: Int
    ): SimEngineTransitionResult? {
        if (trade.status != SimTradeStatus.ARMED) return null
        val spotSnapshot = formatSpotSnapshot(trade.avgEntryPrice, exitPrice)
        val detail = "Ordem substituída (preempção por setup superior em $replacementSymbol, " +
            "score $replacementScore vs ${trade.entryScore}) · $spotSnapshot"
        return SimEngineTransitionResult(
            updatedAccount = releaseArmedReservation(account, trade, nowMillis),
            updatedTrade = trade.copy(
                status = SimTradeStatus.CANCELLED,
                reservedMarginUsd = 0.0,
                closeReason = SimTradeCloseReason.PREEMPTED,
                closePrice = exitPrice,
                closedAtMillis = nowMillis,
                lastObservedPrice = exitPrice
            ),
            events = listOf(
                SimulatedTradeEvent(
                    tradeId = trade.id,
                    type = SimTradeEventType.CANCELLED,
                    price = exitPrice,
                    detail = detail,
                    timestampMillis = nowMillis
                )
            )
        )
    }

    /**
     * Explicit real-exchange emergency market liquidation for an already-open position
     * ([SimTradeStatus.OPEN] or [SimTradeStatus.PARTIAL_TP1]). Kept distinct from routine
     * [closeTradeManually] (which only cancels pending [SimTradeStatus.ARMED] orders).
     */
    fun emergencyClosePosition(
        account: SimBotAccount,
        trade: SimulatedTrade,
        marketPrice: Double,
        nowMillis: Long,
        executionConfig: ExchangeExecutionConfig = ExchangeExecutionConfig.REALISTIC_CRYPTO_DEFAULT,
        symbolFilters: ExchangeSymbolFilters? = null
    ): SimEngineTransitionResult? {
        if (!trade.status.isPositionOpen || !marketPrice.isFinite() || marketPrice <= 0.0) {
            return null
        }
        val activeFilters = resolveActiveFilters(
            coinSymbol = trade.coinSymbol,
            referencePrice = marketPrice,
            equityUsd = account.totalRealizedEquityUsd,
            executionConfig = executionConfig,
            explicitFilters = symbolFilters
        )
        val exitPrice = if (executionConfig.marketFrictionRate > 0.0) {
            ExchangeExecutionMath.applyAdverseFriction(
                referencePrice = marketPrice,
                side = ExchangeExecutionMath.exitSideFor(trade.direction),
                frictionRate = executionConfig.marketFrictionRate,
                filters = activeFilters
            )
        } else {
            marketPrice
        }
        val (newMfe, newMae) = updatedExcursions(trade, marketPrice)
        return closeRemaining(
            account = account,
            trade = trade.copy(mfePct = newMfe, maePct = newMae),
            exitPrice = exitPrice,
            nowMillis = nowMillis,
            feeRate = executionConfig.takerFeeRate,
            reason = SimTradeCloseReason.EMERGENCY_CLOSE,
            eventType = SimTradeEventType.MANUAL_CLOSE,
            eventDetail = "Fechamento de emergência a mercado (reduce-only)"
        )
    }

    /**
     * Real-market Rolling 24h Drawdown Kill-Switch: sums realized PnL of non-archived closed trades
     * within the trailing 24-hour rolling window (closing the UTC midnight reset loophole) plus
     * unrealized PnL on active open positions, evaluated against the real window-start equity
     * (never inflated back up to [SimBotAccount.initialEquityUsd] after prior-day losses).
     */
    fun evaluateDailyLossKillSwitch(
        account: SimBotAccount,
        allTrades: List<SimulatedTrade>,
        nowMillis: Long,
        executionConfig: ExchangeExecutionConfig = ExchangeExecutionConfig.REALISTIC_CRYPTO_DEFAULT,
        activeTrades: List<SimulatedTrade> = emptyList(),
        lastObservedPricesByCoin: Map<String, Double> = emptyMap()
    ): SimDailyLossKillSwitchStatus {
        val spec = SimBotProfileMatrix.specFor(account.profile)
        if (!executionConfig.enableDailyLossKillSwitch || spec.maxDailyLossPct <= 0.0) {
            return SimDailyLossKillSwitchStatus(
                isBreached = false,
                dailyRealizedPnlUsd = 0.0,
                dailyLossPct = 0.0,
                limitPct = spec.maxDailyLossPct
            )
        }
        val rollingWindowMillis = 24L * 60L * 60L * 1000L
        val windowStart = nowMillis - rollingWindowMillis
        val windowRealizedPnl = allTrades
            .asSequence()
            .filter { !it.isArchivedSession && it.status == SimTradeStatus.CLOSED }
            .filter { trade ->
                val closedAt = trade.closedAtMillis ?: return@filter false
                closedAt in windowStart..nowMillis
            }
            .sumOf { it.realizedPnlUsd }
        val openUnrealizedPnl = activeTrades
            .asSequence()
            .filter { !it.isArchivedSession && it.status.isPositionOpen && it.remainingQuantity > 0.0 }
            .sumOf { trade ->
                val markPrice = lastObservedPricesByCoin[trade.coinId]
                    ?.takeIf { it.isFinite() && it > 0.0 }
                    ?: trade.lastObservedPrice.takeIf { it.isFinite() && it > 0.0 }
                    ?: return@sumOf 0.0
                when (trade.direction) {
                    SimTradeDirection.LONG -> (markPrice - trade.avgEntryPrice) * trade.remainingQuantity
                    SimTradeDirection.SHORT -> (trade.avgEntryPrice - markPrice) * trade.remainingQuantity
                }
            }
        val combinedWindowPnl = windowRealizedPnl + openUnrealizedPnl
        val windowStartEquity = (account.totalRealizedEquityUsd - windowRealizedPnl)
            .coerceAtLeast(1.0)
        val rollingLossPct = if (combinedWindowPnl < 0.0) {
            (-combinedWindowPnl / windowStartEquity) * 100.0
        } else {
            0.0
        }
        return SimDailyLossKillSwitchStatus(
            isBreached = rollingLossPct + 1e-6 >= spec.maxDailyLossPct,
            dailyRealizedPnlUsd = windowRealizedPnl,
            dailyLossPct = rollingLossPct,
            limitPct = spec.maxDailyLossPct
        )
    }

    private fun releaseArmedReservation(
        account: SimBotAccount,
        trade: SimulatedTrade,
        nowMillis: Long
    ): SimBotAccount {
        val locked = trade.reservedMarginUsd.coerceAtLeast(0.0)
        if (locked <= 0.0) return account.copy(updatedAtMillis = nowMillis)
        val releasable = min(locked, account.reservedMarginUsd.coerceAtLeast(0.0))
        return account.copy(
            cashAvailableUsd = account.cashAvailableUsd + releasable,
            reservedMarginUsd = (account.reservedMarginUsd - releasable).coerceAtLeast(0.0),
            updatedAtMillis = nowMillis
        )
    }

    private fun settleCommittedOrderSizing(
        committedQty: Double,
        availableCashUsd: Double,
        equityUsd: Double,
        fillPrice: Double,
        stopLossPrice: Double,
        symbolFilters: ExchangeSymbolFilters?,
        feeRate: Double,
        maxRiskUsd: Double? = null
    ): SimPositionSizingResult? {
        if (
            !committedQty.isFinite() || committedQty <= 0.0 ||
            !availableCashUsd.isFinite() || availableCashUsd <= 0.0 ||
            !fillPrice.isFinite() || fillPrice <= 0.0 ||
            !stopLossPrice.isFinite() || stopLossPrice <= 0.0
        ) {
            return null
        }
        val riskPerUnit = abs(fillPrice - stopLossPrice)
        if (riskPerUnit <= fillPrice * 1e-6) return null

        val safeFeeRate = feeRate.coerceAtLeast(0.0)
        val minOrderUsd = symbolFilters?.minNotionalUsd ?: if (min(equityUsd, availableCashUsd) < 100.0) 1.0 else 10.0
        var targetQty = symbolFilters?.roundQtyDown(committedQty) ?: committedQty
        // P1: Trim committed quantity if an adverse fill gap pushed dollar risk past the cap (e.g. 1.15x target)
        if (maxRiskUsd != null && maxRiskUsd.isFinite() && maxRiskUsd > 0.0 && targetQty * riskPerUnit > maxRiskUsd) {
            val riskCappedQty = maxRiskUsd / riskPerUnit
            targetQty = symbolFilters?.roundQtyDown(riskCappedQty) ?: riskCappedQty
        }
        val neededCash = targetQty * fillPrice * (1.0 + safeFeeRate)
        val finalQty = if (neededCash <= availableCashUsd + 1e-6) {
            targetQty
        } else {
            val affordableQty = availableCashUsd / (fillPrice * (1.0 + safeFeeRate))
            symbolFilters?.roundQtyDown(affordableQty) ?: affordableQty
        }
        if (finalQty <= 0.0) return null
        if (symbolFilters != null && !symbolFilters.isOrderQuantityValid(finalQty, fillPrice)) {
            return null
        }
        val finalNotional = finalQty * fillPrice
        if (finalNotional < minOrderUsd - 1e-6) return null

        return SimPositionSizingResult(
            riskAllocatedUsd = finalQty * riskPerUnit,
            quantity = finalQty,
            notionalUsd = finalNotional
        )
    }

    private fun resolveActiveFilters(
        coinSymbol: String,
        referencePrice: Double,
        equityUsd: Double,
        executionConfig: ExchangeExecutionConfig,
        explicitFilters: ExchangeSymbolFilters?
    ): ExchangeSymbolFilters? {
        if (explicitFilters != null) return explicitFilters
        if (!executionConfig.enforceSymbolFilters) return null
        return ExchangeSymbolCatalog.defaultFiltersFor(
            coinSymbol = coinSymbol,
            referencePrice = referencePrice,
            availableEquityUsd = equityUsd
        )
    }

    private fun quantizeSetupPrices(
        setup: SimSetupCandidateInput,
        filters: ExchangeSymbolFilters?
    ): SimSetupCandidateInput {
        if (filters == null) return setup
        val qTrigger = filters.roundPrice(setup.entryTriggerPrice)
        val qLow = filters.roundPrice(setup.entryLow)
        val qHigh = filters.roundPrice(setup.entryHigh)
        val qSl = filters.roundPrice(setup.stopLossPrice)
        val qTp1 = filters.roundPrice(setup.target1Price)
        val qTp2 = filters.roundPrice(setup.target2Price)
        val quantized = setup.copy(
            entryLow = min(qLow, qHigh),
            entryHigh = max(qLow, qHigh),
            entryTriggerPrice = qTrigger,
            stopLossPrice = qSl,
            target1Price = qTp1,
            target2Price = qTp2
        )
        return if (isSetupGeometryValid(quantized)) quantized else setup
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

    private fun formatEventPrice(value: Double): String = when {
        !value.isFinite() || value <= 0.0 -> "0.00"
        value >= 1.0 -> String.format(java.util.Locale.US, "%.2f", value)
        value >= 0.01 -> String.format(java.util.Locale.US, "%.4f", value)
        else -> String.format(java.util.Locale.US, "%.6f", value)
    }

    private fun formatSpotSnapshot(entryPrice: Double, currentPrice: Double): String {
        val currentText = "$${formatEventPrice(currentPrice)}"
        if (!entryPrice.isFinite() || entryPrice <= 0.0 || !currentPrice.isFinite() || currentPrice <= 0.0) {
            return "preço $currentText"
        }
        val diffPct = ((currentPrice - entryPrice) / entryPrice) * 100.0
        val sign = if (diffPct >= 0.0) "+" else ""
        return "entrada $${formatEventPrice(entryPrice)} · preço $currentText ($sign${String.format(java.util.Locale.US, "%.2f", diffPct)}%)"
    }
}
