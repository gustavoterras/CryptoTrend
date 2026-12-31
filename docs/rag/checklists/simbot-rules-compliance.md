---
id: chk-simbot-compliance
title: SimBot Cross-Layer Rules and Confluence Compliance Audit
kind: checklist
domain: simbot
modules: [":data:market", ":feature:simbot", ":feature:coins", ":feature:portfolio"]
keywords: [simbot, compliance, audit, invariants, breakout, pullback, market_momentum, htf, hysteresis, net_rr, cooldown, calibration, glossary]
triggers: ["modifying any SimBot rule, threshold, or lifecycle handler", "changing TradingConfluenceSetupBuilder or TradingConfluenceCalculator", "auditing compliance across SimBot layers before completing a task"]
summary: Mandatory cross-layer compliance checklist verifying signal generation, pure SimBotEngine rules (M0-M15), SimBotSessionManager and BinanceLiveExecutionManager orchestration, report exports, docs, and end-to-end invariant tests.
last_verified: 2026-12-28
source_of_truth: ["feature/simbot/src/main/java/br/com/terras/app/simbot/domain/SimBotEngine.kt", "feature/simbot/src/main/java/br/com/terras/app/simbot/domain/ExchangeExecutionGateway.kt", "feature/simbot/src/main/java/br/com/terras/app/simbot/session/SimBotSessionManager.kt", "feature/simbot/src/main/java/br/com/terras/app/simbot/binance/execution/BinanceLiveExecutionManager.kt", "data/market/src/main/java/br/com/terras/app/market/analysis/TradingConfluenceSetupBuilder.kt", "docs/simbot-calibration-log.md"]
related_ids: ["rule-inputs-simbot", "know-simbot", "know-simbot-exchange-readiness", "wf-simbot-report", "chk-build-tests", "chk-android-review"]
---

# SimBot Cross-Layer Rules and Confluence Compliance Audit

Run this cross-layer audit **before finishing any change** that touches `:data:market` confluence/setups, `:feature:simbot` domain/session logic, or SimBot calibration docs.

## Layer 1 — Signal & Setup Generation (`:data:market`)
- [ ] `TradingConfluenceSetupBuilder.evaluateHigherTimeframeTrend` resamples confirmed `15m` candles (`>= 24h`) into `1h` `higherTimeframeTrend` (`BULLISH` / `BEARISH` / `NEUTRAL`) with zero extra network calls (`M7`).
- [ ] `CONSERVATIVE_PULLBACK` entry zones stay strictly away from live spot (`pullbackHigh <= spot * 0.999` for LONG, `rallyLow >= spot * 1.001` for SHORT) so limit orders never false-fill at arming time (`M10`), using ATR-proportional gaps (`adaptiveMinCandidateGap` `[0.15%, 0.22%]`, `adaptiveMinPullbackGap` `[0.20%, 0.45%]`).
- [ ] Regime-aware pullback anchors unlock `EMA_FAST`, `KELTNER_CHANNEL`, and `bollMiddle` in trending/squeeze regimes while keeping `RANGING`/counter-trend conservative (no POC / Volume Profile); `EMA_FAST`, `KELTNER_CHANNEL`, and trend-mode `bollMiddle` do not falsely clamp `TP1`.
- [ ] `detectMarketRegime` uses **TTM Squeeze** (`bollUpper <= keltnerUpper && bollLower >= keltnerLower`) when Keltner bounds exist **with real OHLC highs/lows** (bandwidth heuristic as fallback on close-only series), and `detectOverextendedAlerts` flags double-band breaks outside both Bollinger and Keltner with `RSI >= 68` / `<= 32`.
- [ ] Fibonacci Golden Zone (`0.382–0.618`, `±0.10%` tolerance) acts strictly as confluence: `0.25%` anchor ranking bonus + `±5.0` score reinforcement only when `|score| >= 12.0` and `marketRegime` is aligned (`TRENDING_UP` / `TRENDING_DOWN`) — never a standalone directional signal.
- [ ] `BREAKOUT_MOMENTUM` triggers sit beyond spot (`>= spot * 1.004` LONG / `<= spot * 0.996` SHORT) with structural stops `>= 0.80%` from `breakTrigger` (`M5`/`M9`).
- [ ] Hard barriers (`ORDER_BOOK_WALL`, `RANGING` Bollinger) clamp `TP1` and downgrade setups with net R:R `< 1.10` to `WAIT` (`M8`).

## Layer 2 — Pure Engine Rules (`SimBotModels` & `SimBotEngine`)
- [ ] Every profile enforces `minStopDistancePct >= 0.80%` (`M5`), profile `minNetRiskReward` as the **sole** R:R execution gate (`M8`; no redundant gross `minRiskReward` filter), `stopLossCooldownMillis` (`M2`), and single-penalty `1h` HTF counter-trend protection (`M7`: `-25%` lives in `TradingConfluenceCalculator`, `CONSERVATIVE` blocks counter-trend, `MODERATE`/`ADVANCED` set `counterTrendMinScoreBoost = 0` with no `+15` stacking).
- [ ] `BREAKOUT_MOMENTUM` uses stop-entry semantics consistently across `isPriceInImmediateFillRegion`, `isSetupGeometryValid`, `armTrade`, `evaluateArmedTrade`, and `evaluateArmedOrderRenewal` (`M9`).
- [ ] `ADVANCED` pending expiration is `45m`, and delayed-fill revalidation (`>= 1s`) uses `delayedFillScoreHysteresis = 5` without relaxing direction flip, `blockCounterTrendHtf`, blocked alerts, or conflict guards (`M1`/`M10`).
- [ ] `MARKET_MOMENTUM` (`M11`–`M13`) is strictly disabled on `CONSERVATIVE`, gated on fresh coin entries only (`isMarketUpgrade` disabled in `evaluateArmedOrderRenewal` via `allowMarketPromotion = false`), requires `|score| >= 35`/`40` (`ADVANCED`/`MODERATE`) in `SQUEEZE_BREAKOUT` or `|score| >= 42`/`45` with `<= 1.0%` distance past the 15m pullback trigger (`maxMarketStructureExtensionPct`) in `TRENDING_UP`/`TRENDING_DOWN`, requires aligned `1h` HTF, zero conflict, zero exhaustion/trap alerts (`OVEREXTENDED_*`, `SPOOFING_RISK`, `SHORT_TRAP_RISK`), structural stop strictly within `[0.80%, 1.80%]` (`MAX_MARKET_STOP_DISTANCE_PCT = 1.80%`, falling back to limit pullback when wider), and valid `minNetRiskReward`.
- [ ] Correlated same-direction exposure across distinct coins is capped via `maxSameDirectionCoins` (`1` Conservative, `2` Moderate, `2` Advanced, `M12`) while preserving same-coin scaling and opposite-direction coins.
- [ ] Pre-TP1 MFE profit lock (`+0.80%` friction-safe BE / `+1.15%` trailing, `M3`/`M14`) passes `stopFrictionRate` consistently into `calculateBreakEvenStopPrice` (including `5 bps` overshoot buffer, `~0.42%` under `REALISTIC_CRYPTO_DEFAULT`), guarantees `DEFENSIVE_BE` classification (never `SL_FULL`) once SL has moved to/past `avgEntryPrice`, and preserves favorable-fill TPs (`M8`) and worst-case SL-first evaluation.
- [ ] **Binance Live OCO Safety (`BinanceLiveExecutionManager`)**: rejected/unfilled `emergencyMarketSell` keeps the trade `OPEN` with `remainingQuantity` intact, `syncStatus = SYNC_OCO_FAILED`, urgent event, and pauses the bot with `OCO_FAILED`; collapsed single-OCO (`tp1OrderListId != null && tp2OrderListId == null && !tp1Hit`) closing at `price >= target1Price * 0.995` classifies as `TP1_TRAILING` with `tp1Hit = true` and **no** `LIVE_SL_FULL` cooldown; `reconcileNow()` is serialized with a `Mutex` using `requestStartedAt` as `syncedAtMillis`, duplicate `executionReports` collectors are forbidden, and `reconcileOpenLiveTrade` must never close a trade from missing snapshot OCOs until `syncedAtMillis >= lastOcoPlacedAtByTradeId[trade.id]` and `queryOrderListStatus` confirms `ALL_DONE` with real executed order fills (unfilled `ALL_DONE` marks `SYNC_OCO_FAILED` without fake `SL_FULL`).

## Layer 3 — Real-Time Orchestrator (`SimBotMarketCoordinator` & `SimBotSessionManager`)
- [ ] `MarketCoinStreamState.toSimConfluenceSignalInput` forwards `higherTimeframeTrend`, `marketRegime`, `smartAlerts`, `pillars`, and all setup fields losslessly.
- [ ] Fresh `MARKET_MOMENTUM` orders execute synchronously on the **same signal tick** (`ARMED` → `OPEN`, 0ms delay) instead of sitting pending until a future tick (`M11`), while existing `ARMED` pullback/breakout orders never promote to market chases (`M12`).
- [ ] `SIGNAL_INVALIDATED` enforces the `60s` per-coin cooldown (`M6`) to prevent rapid arm/cancel loops.
- [ ] Explicit `USER` pause is never overridden by auto-resume; foreground service continuity keeps `hadAppPause = false`.

## Layer 4 — Telemetry, Docs & End-to-End Verification
- [ ] `SimCalibrationReportBuilder` includes `style` and `regime` in JSON and CSV exports and aggregates `bySetupStyle`.
- [ ] `docs/simbot-calibration-log.md`, `docs/simbot-glossary.md`, `docs/rag/knowledge/simbot-domain-lifecycle.md`, and `docs/rag/knowledge/simbot-exchange-readiness.md` match the implementation, and `python3 docs/rag/tools/indexer.py build && python3 docs/rag/tools/indexer.py validate` passes with `0 errors`.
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
