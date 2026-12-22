---
id: chk-simbot-compliance
title: SimBot Cross-Layer Rules and Confluence Compliance Audit
kind: checklist
domain: simbot
modules: [":data:market", ":feature:simbot", ":feature:coins", ":feature:portfolio"]
keywords: [simbot, compliance, audit, invariants, breakout, pullback, market_momentum, htf, hysteresis, net_rr, cooldown, calibration, glossary]
triggers: ["modifying any SimBot rule, threshold, or lifecycle handler", "changing TradingConfluenceSetupBuilder or TradingConfluenceCalculator", "auditing compliance across SimBot layers before completing a task"]
summary: Mandatory cross-layer compliance checklist verifying signal generation, pure SimBotEngine rules (M0-M11), SimBotSessionManager real-time orchestration, report exports, docs, and end-to-end invariant tests.
last_verified: 2026-12-22
source_of_truth: ["feature/simbot/src/main/java/br/com/terras/app/simbot/domain/SimBotEngine.kt", "feature/simbot/src/main/java/br/com/terras/app/simbot/domain/ExchangeExecutionGateway.kt", "feature/simbot/src/main/java/br/com/terras/app/simbot/session/SimBotSessionManager.kt", "data/market/src/main/java/br/com/terras/app/market/analysis/TradingConfluenceSetupBuilder.kt", "docs/simbot-calibration-log.md"]
related_ids: ["rule-inputs-simbot", "know-simbot", "know-simbot-exchange-readiness", "wf-simbot-report", "chk-build-tests", "chk-android-review"]
---

# SimBot Cross-Layer Rules and Confluence Compliance Audit

Run this cross-layer audit **before finishing any change** that touches `:data:market` confluence/setups, `:feature:simbot` domain/session logic, or SimBot calibration docs.

## Layer 1 — Signal & Setup Generation (`:data:market`)
- [ ] `TradingConfluenceSetupBuilder.evaluateHigherTimeframeTrend` resamples confirmed `15m` candles (`>= 24h`) into `1h` `higherTimeframeTrend` (`BULLISH` / `BEARISH` / `NEUTRAL`) with zero extra network calls (`M7`).
- [ ] `CONSERVATIVE_PULLBACK` entry zones stay strictly away from live spot (`pullbackHigh <= spot * 0.999` for LONG, `rallyLow >= spot * 1.001` for SHORT) so limit orders never false-fill at arming time (`M10`).
- [ ] `BREAKOUT_MOMENTUM` triggers sit beyond spot (`>= spot * 1.004` LONG / `<= spot * 0.996` SHORT) with structural stops `>= 0.80%` from `breakTrigger` (`M5`/`M9`).
- [ ] Hard barriers (`ORDER_BOOK_WALL`, `RANGING` Bollinger) clamp `TP1` and downgrade setups with net R:R `< 1.10` to `WAIT` (`M8`).

## Layer 2 — Pure Engine Rules (`SimBotModels` & `SimBotEngine`)
- [ ] Every profile enforces `minStopDistancePct >= 0.80%` (`M5`), profile `minNetRiskReward` (`M8`), `stopLossCooldownMillis` (`M2`), and `1h` HTF counter-trend protection (`M7`).
- [ ] `BREAKOUT_MOMENTUM` uses stop-entry semantics consistently across `isPriceInImmediateFillRegion`, `isSetupGeometryValid`, `armTrade`, `evaluateArmedTrade`, and `evaluateArmedOrderRenewal` (`M9`).
- [ ] `ADVANCED` pending expiration is `45m`, and delayed-fill revalidation (`>= 1s`) uses `delayedFillScoreHysteresis = 5` without relaxing direction flip, `blockCounterTrendHtf`, blocked alerts, or conflict guards (`M1`/`M10`).
- [ ] `MARKET_MOMENTUM` (`M11`) is strictly disabled on `CONSERVATIVE`, gated on `MODERATE` (`|score| >= 40`) and `ADVANCED` (`|score| >= 35`), requires fresh coin entry, aligned `1h` HTF, zero conflict, zero exhaustion/trap alerts (`OVEREXTENDED_*`, `SPOOFING_RISK`, `SHORT_TRAP_RISK`), aligned directional regime (`TRENDING_UP`/`TRENDING_DOWN`/`SQUEEZE_BREAKOUT`), prefers structural pullback stop over tight breakout stop, and passes live-spot geometry (`>= 0.80%` stop) + `minNetRiskReward`.
- [ ] Pre-TP1 MFE profit lock (`+0.80%` fee-safe BE / `+1.15%` trailing, `M3`), fee-safe BE (`+0.30%`, `M4`), favorable-fill TP preservation (`M8`), and worst-case SL-first rule remain intact.

## Layer 3 — Real-Time Orchestrator (`SimBotMarketCoordinator` & `SimBotSessionManager`)
- [ ] `MarketCoinStreamState.toSimConfluenceSignalInput` forwards `higherTimeframeTrend`, `marketRegime`, `smartAlerts`, `pillars`, and all setup fields losslessly.
- [ ] `MARKET_MOMENTUM` orders (both fresh arming and `isMarketUpgrade` renewals) execute synchronously on the **same signal tick** (`ARMED` → `OPEN`, 0ms delay) instead of sitting pending until a future tick (`M11`).
- [ ] `SIGNAL_INVALIDATED` enforces the `60s` per-coin cooldown (`M6`) to prevent rapid arm/cancel loops.
- [ ] Explicit `USER` pause is never overridden by auto-resume; foreground service continuity keeps `hadAppPause = false`.

## Layer 4 — Telemetry, Docs & End-to-End Verification
- [ ] `SimCalibrationReportBuilder` includes `style` and `regime` in JSON and CSV exports and aggregates `bySetupStyle`.
- [ ] `docs/simbot-calibration-log.md`, `docs/simbot-glossary.md`, and `docs/rag/knowledge/simbot-domain-lifecycle.md` match the implementation, and `python3 docs/rag/tools/indexer.py build && python3 docs/rag/tools/indexer.py validate` passes with `0 errors`.
- [ ] `SimBotEndToEndInvariantsTest`, `ExchangeComplianceTest`, full module test suites (`:data:market:testDebugUnitTest`, `:feature:simbot:testDebugUnitTest`, `:feature:coins:testDebugUnitTest`), and `compile_applet` all pass.

## Layer 5 — Real-Exchange & Market Compliance (`ExchangeExecutionGateway`)
- [ ] `SimBotSessionManager` routes order intents, cancellations, and `reduceOnly = true` protective `SL`/`TP1`/`TP2` synchronization through `ExchangeExecutionGateway` with deterministic `clientOrderId` idempotency.
- [ ] Live simulated runs use `ExchangeExecutionConfig.REALISTIC_CRYPTO_DEFAULT` (`0.08%` maker / `0.10%` taker, spread + market/stop slippage, `tickSize`/`stepSize` `BigDecimal` rounding, and anti-dust `sanitizeTp1Split` on `TP1`).
- [ ] `ExchangeMarketMode.SPOT_ONLY` rejects `SHORT` setups with `SHORT_NOT_SUPPORTED_ON_SPOT` while allowing `LONG`.
- [ ] UTC Daily Loss Kill-Switch (`maxDailyLossPct`: `2.0%` Conservative / `3.5%` Moderate / `6.0%` Advanced) pauses the bot with `SimBotPauseReason.DAILY_LOSS_LIMIT` and blocks `resumeIfAutoPaused()`.
- [ ] Routine `closeTradeManually` remains `ARMED`-only, while `emergencyClosePosition` / `emergencyCloseTrade` / `emergencyCloseAllPositions` provide explicit `reduceOnly = true` market liquidation (`EMERGENCY_CLOSE`).
- [ ] Pending `ARMED` orders immediately lock `notional + estimatedEntryFee` from `cashAvailableUsd` into `reservedMarginUsd` (never sharing free cash across open orders), release 100% of their lock on cancel/expire/invalidate/replace, and settle their committed quantity against their own lock on fill.

## See Also

- [SimBot Real-Exchange API Readiness and Market Compliance Architecture](../knowledge/simbot-exchange-readiness.md)
- [Minimal Configuration, Free Numeric Inputs, and SimBot Operational Rules](../rules/inputs-and-simbot-controls.md)
- [SimBot Domain and Lifecycle Knowledge](../knowledge/simbot-domain-lifecycle.md)
- [Build and Test Verification Checklist](./build-and-test-verification.md)
