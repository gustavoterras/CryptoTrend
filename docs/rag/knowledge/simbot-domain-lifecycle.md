---
id: know-simbot
title: SimBot Simulated Trading Engine, Risk Profiles, Lifecycle, and Calibration
kind: knowledge
domain: simbot
modules: [":feature:simbot", ":app", ":data:market", ":feature:portfolio", ":feature:coins"]
keywords: [simbot, trading, bot, conservative, moderate, advanced, profile, engine, foreground, service, notification, calibration, report, mfe, mae, tp1, tp2, sl, trailing, m15, oco, oco_failed]
triggers: ["editing SimBotEngine, SimBotModels, SimBotForegroundService, SimBotPortfolioContent, or analyzing SimBot reports"]
summary: Summarizes SimBot's isolated Room DB, risk profile matrix (CONSERVATIVE/MODERATE/ADVANCED), execution & profit-lock rules (M0-M15), ForegroundService live chip, and calibration log link.
last_verified: 2026-12-28
source_of_truth: ["feature/simbot/src/main/java/br/com/terras/app/simbot/domain/SimBotModels.kt", "feature/simbot/src/main/java/br/com/terras/app/simbot/domain/SimBotEngine.kt", "feature/simbot/src/main/java/br/com/terras/app/simbot/domain/ExchangeExecutionGateway.kt", "feature/simbot/src/main/java/br/com/terras/app/simbot/binance/execution/BinanceLiveExecutionManager.kt", "app/src/main/java/br/com/terras/app/cryptotrend/simbot/SimBotForegroundService.kt", "docs/simbot-calibration-log.md"]
related_ids: ["rule-inputs-simbot", "rule-charts-overlays", "know-simbot-exchange-readiness", "chk-simbot-compliance", "wf-simbot-report", "know-onchain-whales"]
---

# SimBot Simulated Trading Engine, Risk Profiles, Lifecycle, and Calibration

Use this reference when maintaining SimBot domain logic, UI, foreground execution, or calibration workflows.

## Architecture & Isolation

- **Module**: `:feature:simbot` owns its own isolated `SimBotDatabase` (v3, explicit `MIGRATION_1_2` and `MIGRATION_2_3` with no destructive fallback) containing `SimBotDao`, `SimBotEntities` (including `sim_pair_locks`, `sim_coin_cooldowns`, and `clientOrderId`/`exchangeOrderId` on `sim_trades`), and `SimBotRepository`, keeping simulated trades isolated from real portfolio Room tables.
- **UI Hosting**: Mounted inside `PortfolioScreen` via the compact centered User/Bot switcher in `StickyHeaderView` (`SimBotPortfolioContent`, `SimBotPortfolioTabs`, `SimBotActivationSheet`, `SimBotTopBarButton`). Empty state uses `simbot_empty_robot.json` with Gold (`inversePrimary`) accents.
- **Chart Integration**: `SimBotChartOverlay` draws live simulated orders over `LineChartCompose` / `BarChartCompose` strictly obeying `rule-charts-overlays` (`ARMED` shows entry only; `SL`/`TP1`/`TP2` only when `isPositionOpen`; hide `TP1` once `tp1Hit == true`).

## Risk Profile Matrix (`SimBotProfileMatrix` in `SimBotModels.kt`)

Defaults: `SIM_BOT_DEFAULT_FEE_RATE = 0.001` (0.10%/side, `0.20%` round-trip), `SIM_BOT_MAX_MONITORED_COINS = 5`, `minStopDistancePct = 0.80%`, `moveStopToBreakEvenAfterTp1 = true`.

| Parameter | `CONSERVATIVE` | `MODERATE` | `ADVANCED` |
| :--- | :---: | :---: | :---: |
| Risk / trade | `0.5%` | `1.0%` | `2.0%` |
| `minScore` / `minRiskReward` (display & TP floor) | `45` / `1.6` | `30` / `1.4` | `30` / `1.3` |
| `minNetRiskReward` (sole RR execution gate, after fees) | `1.25` | `1.15` | `1.10` |
| `TP1` / `TP2` split | `65%` / `35%` | `60%` / `40%` | `65%` / `35%` |
| Max concurrent / per coin / same-dir coins | `2` / `1` / `1` | `3` / `2` / `2` | `5` / `3` / `2` |
| Max exposure (per-order ceiling) | `25%` | `35%` | `50%` *(capped by `equity / effectiveSlots`)* |
| `allowBreakout` / `allowConditional` | `false` / `false` | `true` / `false` | `true` / `false` |
| `allowMarketMomentumEntry` (squeeze / trend score, max ext) | `false` / — | `true` (`40` / `45`, `<= 1.0%`) | `true` (`35` / `42`, `<= 1.0%`) |
| Order expiration / Delayed-fill hysteresis | `4h` / `5` pts | `2h` / `5` pts | `45m` / `5` pts |
| Cooldown / Post-SL cooldown | `15m` / `30m` | `8m` / `20m` | `3m` / `15m` |
| Profit-lock MFE / Trailing MFE | `0.75%` / `1.10%` | `0.80%` / `1.15%` | `0.80%` / `1.15%` |
| Daily loss kill-switch (`maxDailyLossPct`) | `2.0%` | `3.5%` | `6.0%` |
| Counter-trend `1h` HTF guard | Blocked | Single penalty (`-25%` in calculator), no conflict, no `+15` boost | Single penalty (`-25%` in calculator), no conflict, no `+15` boost |

## Execution Guards & Session Lifecycle

- **Real-Fill Stop & Anti-Churn Guards (`M5`/`M6`)**: `SimBotEngine` enforces `minStopDistancePct` (`>= 0.80%`) against both `entryTriggerPrice` and actual `currentPriceUsd`/`fillPrice` (rejecting already-breached stops and micro stops on immediate or gap fills), aligns `ADVANCED` delayed-fill conflict handling with arming rules for trend-aligned setups, and `SimBotSessionManager` applies a `60s` per-coin cooldown after `SIGNAL_INVALIDATED` to prevent rapid re-arm loops.
- **Higher-Timeframe Trend Filter (`M7` — Single Penalty)**: `SimBotMarketCoordinator` forwards `TradingEntryPlan.higherTimeframeTrend` (`1h` `EMA(9)/EMA(21)` resampled locally from `MarketStreamHub`'s `15m` candles). `TradingConfluenceCalculator` applies the single `25%` counter-trend headwind (`* 0.75`); `SimBotEngine` keeps `blockCounterTrendHtf = true` strictly for `CONSERVATIVE` and no longer stacks an extra `counterTrendMinScoreBoost` (`+15`) on `MODERATE`/`ADVANCED` (`counterTrendMinScoreBoost = 0`).
- **Fee-Aware Payoff & Target Preservation (`M8` — Net RR Only)**: `SimBotEngine.calculateNetRiskReward` (`>= minNetRiskReward`) is the **sole** R:R execution gate in both `evaluateSetupWithReason` and `buildEligibleMarketMomentumCandidate` (redundant gross `riskRewardRatio >= minRiskReward` filters were removed to avoid double-gating; `minRiskReward` remains on `SimBotProfileSpec` for UI display and the `targetTp1R` recalibration floor). Higher `TP1` partial fractions (`60%–65%`) improve `TP1_BE` realized payoff, and `recalibrateTargetsForFill` preserves structural `TP1`/`TP2` on favorable fills instead of compressing targets toward entry.
- **Binance Live OCO Reconciliation & Emergency-Sell Safety (`M15`)**: In `BinanceLiveExecutionManager`, when `placeProtectiveOcosOrEmergencyExit` calls `emergencyMarketSell` and receives `REJECTED` or `executedQty <= 0.0`, the trade stays `OPEN` (never zeroed or marked `CLOSED`) with `syncStatus = SYNC_OCO_FAILED`, an urgent event is recorded, and the live bot pauses with `OCO_FAILED`. In `reconcileOpenLiveTrade`, a collapsed single-OCO position (`tp1OrderListId != null && tp2OrderListId == null && !tp1Hit`) closing at `price >= target1Price * 0.995` is recorded as a winning `TP1_TRAILING` exit at `target1Price` (`tp1Hit = true`, **no** `LIVE_SL_FULL` cooldown).
- **Breakout Stop-Entry & Pullback Conversion (`M9`/`M10`)**: `SimBotEngine` distinguishes `BREAKOUT_MOMENTUM` (stop-entry: triggers on `price >= entryTriggerPrice` for LONG / `price <= entryTriggerPrice` for SHORT without false immediate spot fills) from `CONSERVATIVE_PULLBACK` (limit-entry). `ADVANCED` expiration is `45m` (3x `15m` candles), delayed fills allow `5`-point score hysteresis (`delayedFillScoreHysteresis`) while keeping direction and `1h` alignment intact, and `TradingConfluenceSetupBuilder` allows pullback zone edges up to `0.10%` from spot (`0.999` / `1.001`).
- **Disciplined Market-Momentum Entry, Anti-Chase & Directional Cap (`M11`–`M13`)**: For fresh coin entries on `MODERATE` and `ADVANCED`, `SimBotEngine` promotes `READY` setups to `MARKET_MOMENTUM` (executed synchronously on the same signal tick in `SimBotSessionManager` at live spot) only when aligned with `1h` HTF, zero pillar conflict, zero exhaustion/trap alerts (`OVEREXTENDED_*`, `SPOOFING_RISK`, `SHORT_TRAP_RISK`), directional regime (`SQUEEZE_BREAKOUT` with `|score| >= 35`/`40`, or `TRENDING_UP`/`TRENDING_DOWN` with `|score| >= 42`/`45` and spot `<= 1.0%` past the 15m pullback trigger anchor), hard structural stop cap `[0.80%, 1.80%]` (`MAX_MARKET_STOP_DISTANCE_PCT = 1.80%`, falling back to limit pullback when wider), and valid `minNetRiskReward`. Pending `ARMED` pullback/breakout renewals never upgrade into `MARKET_MOMENTUM` (`allowMarketPromotion = false`), and correlated directional exposure across distinct coins is capped by `maxSameDirectionCoins` (`1`/`2`/`2`).
- **Friction-Safe Break-Even & `DEFENSIVE_BE` Guarantee (`M4`/`M14`)**: Pre-TP1 MFE profit-lock (`evaluatePreTp1ProfitLock`) and defensive stop (`evaluatePreTp1DefensiveStop`) pass `stopFrictionRate` consistently into `calculateBreakEvenStopPrice` with a `5 bps` tick-overshoot cushion (`~0.42%` under `REALISTIC_CRYPTO_DEFAULT`, capped at `35%` of `tp1Span`), and `evaluateOpenTrade` strictly classifies any pre-TP1 stop already moved to/past `avgEntryPrice` as `DEFENSIVE_BE` (never `SL_FULL`, avoiding the `15m` post-SL cooldown).
- **Protection Engine & Rolling 24h Kill-Switch (`P0`)**: Pure Kotlin `SimBotProtectionEngine` evaluates rolling `StoplossGuard` (counting only negative `SL_FULL`), `MaxDrawdown`, and `LowProfitPairs` locks persisted in `sim_pair_locks`. `SimBotEngine.evaluateDailyLossKillSwitch` uses a rolling 24h window against real equity including unrealized PnL of open positions.
- **Execution Safety, Dynamic Symmetric Sizing & Lifecycle (`P1`)**: `SimBotSessionManager` consumes `ExchangeOrderAck` results (cancelling/releasing margin + persisting cooldown on `REJECTED` entries; firing `emergencyCloseUnprotectedTradeLocked` if any `_SL_` protective order is rejected), persists `SIGNAL_INVALIDATED`/`ENTRY_REJECTED` cooldowns in `sim_coin_cooldowns`, preempts stale lower-score `ARMED` orders (`findPreemptableArmedTrade`), and uses equity-anchored symmetric slot-based allocation (`min(equityUsd * maxExposurePct, equityUsd / effectiveSlots)`) with a `1.15x` adverse-gap risk cap. `SimBotEngine.computeEffectiveSlotCount` collapses `effectiveSlots` on small balances so both `TP1` and `TP2` legs stay above `max(minNotionalUsd, $5.00)` (e.g., `$35` equity → `2` slots / `$17.50` cap on `ADVANCED`, `$12.25` on `MODERATE`, `$8.75` on `CONSERVATIVE`), automatically expanding back up to `maxConcurrentPositions` as equity grows (`$100+` → `5` slots on `ADVANCED`). `TradingConfluenceSetupBuilder` emits `HigherTimeframeTrend.UNKNOWN` on short/invalid warm-up data (blocking `CONSERVATIVE`) and caps `SQUEEZE_BREAKOUT` extension at `1.8x`. Open trades pass live ATR to trailing stops, classify strictly locked pre-TP1 stops as `PRE_TP1_PROFIT_LOCK` (distinct from `DEFENSIVE_BE`), and apply profile-scaled pre-TP1 `TIME_STOP` (`12h/24h` Conservative, `6h/12h` Moderate, `3h/6h` Advanced; max MFE `0.60%`).
- **Global Batch Cycle, Boot Reconciliation & Institutional Metrics (`P2`)**: `SimBotSessionManager.processGlobalBatch` executes Freqtrade-style *exits-before-entries* across all coins before prioritizing entries by descending `|score|`; `reconcileWithExchangeSnapshot()` pauses safely under `INTERRUPTED` on material cash (`> 1%`) or position mismatch; `ExchangeExecutionGateway` includes `ExchangeOrderLifecycleState` and `stoplossOnExchangeLimitRatio` (`0.995` via `ExchangeExecutionMath.computeStopLimitPrice`).
- **Real-Exchange Compliance Layer (`ExchangeExecutionGateway`)**: `SimBotSessionManager` executes via `SimulatedExchangeExecutionGateway` (`ExchangeExecutionConfig.REALISTIC_CRYPTO_DEFAULT`), applying `tickSize`/`stepSize` rounding, anti-dust `TP1`/`TP2` splitting, `0.08%` maker / `0.10%` taker fees, bid-ask half-spread + market/stop slippage, idempotent `clientOrderId` submission, `reduceOnly = true` protective `SL`/`TP` sync, `SPOT_ONLY` short blocking, rolling 24h daily loss kill-switch (`DAILY_LOSS_LIMIT`), and emergency market liquidation (`EMERGENCY_CLOSE`). See `know-simbot-exchange-readiness`.
- `SimBotSessionManager` + `SimBotMarketCoordinator` subscribe to `MarketStreamHub` (pure `15m` candles + real-time ticks) and persist tracked coins in `SimBotTrackedCoinsStore`.
- `SimBotForegroundService` (`:app`) keeps monitoring alive in background with a Live Update status chip (rotating every `6s`, Gold accent `#FFD028`, promoted ongoing extras, and one-tap Pause / Open App actions).
- Calibration reports are built by `SimCalibrationReportBuilder` (including `sharpeRatio`, `sortinoRatio`, `calmarRatio`, `sqn`, `maxDrawdownDurationMinutes`, `maxConsecutiveLosses`, `byScoreBucket` `"30-34"`/`"35-44"`/`"<30"`, `byFillType`, and `byHtfAlignment`, all exported in JSON) and displayed/exported in `SimCalibrationReportScreen` (`Screen.SimBotReport`).

## Historical Calibration Log & Glossary

- All run baselines, M0/M1... calibration items, and deltas live in `docs/simbot-calibration-log.md`. Always follow `wf-simbot-report` before evaluating any new JSON report.
- Plain-language Portuguese definitions for SimBot regimes, entry styles, metrics, and alerts live in `docs/simbot-glossary.md`.

## See Also

- [SimBot Real-Exchange API Readiness and Market Compliance Architecture](./simbot-exchange-readiness.md)
- [SimBot Cross-Layer Rules and Confluence Compliance Audit](../checklists/simbot-rules-compliance.md)
- [Minimal Inputs and SimBot Rules](../rules/inputs-and-simbot-controls.md)
- [Analyze SimBot Report Workflow](../workflows/analyze-simbot-report.md)
