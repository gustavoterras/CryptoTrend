---
id: know-simbot-exchange-readiness
title: SimBot Real-Exchange API Readiness and Market Compliance Architecture
kind: knowledge
domain: simbot
modules: [":feature:simbot", ":data:market", ":app"]
keywords: [exchange, api, binance, bybit, okx, coinbase, gateway, ticksize, stepsize, minnotional, dust, spread, slippage, maker, taker, reduce_only, kill_switch, daily_loss, idempotency, client_order_id, spot, futures, funding_rate, emergency_close, oco, oco_failed, live, mytrades]
triggers: ["connecting SimBot to any real crypto exchange API", "modifying ExchangeExecutionGateway, ExchangeExecutionConfig, ExchangeSymbolFilters, BinanceLiveExecutionManager, or BinanceSpotExecutionGateway", "auditing real-market execution realism, fees, slippage, OCO safety, or kill-switches"]
summary: Architecture specification and implemented Binance Spot live-trading contract covering ExchangeExecutionGateway, BinanceLiveExecutionManager Dual/Single-OCO safety, fee backfill, and kill-switches.
last_verified: 2026-12-28
source_of_truth: ["feature/simbot/src/main/java/br/com/terras/app/simbot/domain/ExchangeExecutionGateway.kt", "feature/simbot/src/main/java/br/com/terras/app/simbot/domain/SimBotEngine.kt", "feature/simbot/src/main/java/br/com/terras/app/simbot/session/SimBotSessionManager.kt", "feature/simbot/src/main/java/br/com/terras/app/simbot/binance/execution/BinanceLiveExecutionManager.kt", "feature/simbot/src/main/java/br/com/terras/app/simbot/binance/execution/BinanceSpotExecutionGateway.kt"]
related_ids: ["know-simbot", "chk-simbot-compliance", "rule-inputs-simbot"]
---

# SimBot Real-Exchange API Readiness and Market Compliance Architecture

Use this specification whenever maintaining simulated market realism or implementing a real exchange adapter (Binance, Bybit, OKX, Coinbase, Kraken, etc.) for `:feature:simbot`.

## 1. Decoupled Execution Boundary (`ExchangeExecutionGateway`)

`SimBotEngine` remains a pure, deterministic decision engine with zero network or Android dependencies. All venue-specific behavior crosses `ExchangeExecutionGateway`:

- **Simulated:** Bound via Hilt in `SimBotModule` to `SimulatedExchangeExecutionGateway`, using `ExchangeExecutionConfig.REALISTIC_CRYPTO_DEFAULT`.
- **Live Binance Spot:** Implemented via `BinanceSpotExecutionGateway`, `BinanceLiveExecutionManager`, `BinanceLiveSessionCoordinator`, and `BinanceSymbolFiltersCache` (see Section 7 below).
- **Idempotency (`clientOrderId`):** Every order submission generates a deterministic, unique `clientOrderId` (`CT_<SYMBOL>_<ACTION>_<TS>_<SEQ>` or `CTL_...` for live). Retrying after a network timeout with the same `clientOrderId` must never create duplicate positions.

## 2. Exchange Symbol Filters & Anti-Dust Protection (`ExchangeSymbolFilters`)

Real exchanges reject orders that violate trading-pair precision or minimum notional constraints:

- **`tickSize`:** Prices (`entry`, `SL`, `TP1`, `TP2`, `BE`, `Trailing`) are quantized via `BigDecimal` division/multiplication (zero IEEE-754 drift).
- **`stepSize`:** Quantities are always floored (`RoundingMode.DOWN`) so order sizing never exceeds available balance or open position size.
- **`minQty` & `minNotionalUsd`:** Validated before arming and again on execution (`$10` standard exchange floor; scaled to `$1` only for micro simulated equity `< $100`).
- **Anti-Dust `TP1`/`TP2` Split (`sanitizeTp1Split`):** When splitting `remainingQuantity` across `TP1` (`60%–65%`) and `TP2` (`35%–40%`), if the remaining `TP2` tranche would fall below `minQty` or `minNotionalUsd`, `TP1` automatically consolidates to `100%` so no unsellable dust remains stranded on the exchange.
- **Pending Order Margin Hold (No Shared Cash Across Open Orders):** Just like real exchange order books, `SimBotEngine.armTrade` immediately reserves `notional + estimatedEntryFee` from `cashAvailableUsd` into `reservedMarginUsd` (stored on `trade.reservedMarginUsd`), preventing multiple simultaneous `ARMED` orders from double-spending the same free cash. Cancelling, expiring, invalidating, or replacing (`REPLACED`) an `ARMED` order releases its exact locked collateral back to `cashAvailableUsd`; filling settles the order's committed quantity against its own lock and returns any price-improvement surplus to free cash.

## 3. Microstructure Realism (`ExchangeExecutionConfig`)

`ExchangeExecutionConfig.REALISTIC_CRYPTO_DEFAULT` ensures simulated calibration reports mirror real exchange costs:

| Order Type / Event | Liquidity Role | Default Fee | Adverse Price Friction |
| :--- | :---: | :---: | :---: |
| `CONSERVATIVE_PULLBACK` entry | `MAKER` | `0.08%` | `0 bps` (passive limit) |
| `TP1` / `TP2` limit exit | `MAKER` | `0.08%` | `0 bps` (resting limit) |
| `MARKET_MOMENTUM` entry | `TAKER` | `0.10%` | `5 bps` (`2 bps` half-spread + `3 bps` market slippage) |
| `BREAKOUT_MOMENTUM` stop-entry | `TAKER` | `0.10%` | `5 bps` (`2 bps` half-spread + `3 bps` market slippage) |
| `SL_FULL` / `BE` / `Trailing` stop exit | `TAKER` | `0.10%` | `7 bps` (`2 bps` half-spread + `5 bps` stop slippage) |
| `EMERGENCY_CLOSE` market exit | `TAKER` | `0.10%` | `5 bps` (`2 bps` half-spread + `3 bps` market slippage) |

- `calculateNetRiskReward` (`>= minNetRiskReward`) deducts entry fee + exit fee + aggressive entry/stop friction and acts as the **sole** R:R execution gate in `SimBotEngine` (`M8`/`M15`; redundant gross `riskRewardRatio >= minRiskReward` filters were removed).
- `calculateBreakEvenStopPrice` adds `stopFrictionRate` on top of round-trip fees so defensive BE exits cover real slippage.

## 4. Market Modes: Spot vs. Perpetual Futures (`ExchangeMarketMode`)

- **`SPOT_ONLY`:** Long-only execution without margin borrowing. `SimBotEngine.evaluateSetupWithReason` immediately rejects `SHORT` setups with `SimSetupSkipReason.SHORT_NOT_SUPPORTED_ON_SPOT`.
- **`FUTURES_ISOLATED`:** Supports both `LONG` and `SHORT` with isolated margin (1x default in simulator, no cross-margin contagion, no same-coin hedging — compatible with exchange One-Way mode).
- **Mandatory additions before enabling live Futures trading:**
  - Enforce isolated margin mode and explicit leverage cap on the exchange at session start.
  - Track periodic `fundingRate` cashflows in realized PnL and verify liquidation price sits strictly outside `initialStopLossPrice` with a safety buffer.

## 5. Server-Side Protection, Kill-Switches & Emergency Liquidation

- **Server-Side `reduceOnly = true` Orders:** Whenever a position opens, hits `TP1`, or moves `SL`/`BE`/`Trailing`, `SimBotSessionManager` calls `executionGateway.syncProtectiveOrders(...)` with `reduceOnly = true` for `SL` (`STOP_MARKET`) and `TP1`/`TP2` (`TAKE_PROFIT_LIMIT`, `postOnly = true`). Live adapters must place these orders directly on the exchange server so positions remain protected if the device loses power or connectivity.
- **UTC Daily Loss Kill-Switch (`SimBotPauseReason.DAILY_LOSS_LIMIT`):** Derived automatically from the active `SimBotRiskProfile` (zero extra UI knobs):
  - `CONSERVATIVE`: `-2.0%` daily realized loss
  - `MODERATE`: `-3.5%` daily realized loss
  - `ADVANCED`: `-6.0%` daily realized loss
  - When breached, the bot pauses under `DAILY_LOSS_LIMIT`, blocks auto-resume (`resumeIfAutoPaused()` returns `false`), and emits `SimBotNotificationEvent.DailyLossLimitReached`.
- **Emergency Position Liquidation (`EMERGENCY_CLOSE`):** While routine `closeTradeManually` remains restricted to pending `ARMED` orders, `SimBotEngine.emergencyClosePosition` and `SimBotSessionManager.emergencyCloseTrade` / `emergencyCloseAllPositions` provide explicit `reduceOnly = true` market liquidation for live panic/kill-switch recovery.

## 6. Live API Security, Rate-Limiting & Store Compliance (Pre-Launch Checklist)

Before shipping any real-money exchange integration:
1. API keys must have **Withdrawals DISABLED** and ideally IP-allowlisted via a signed backend relay (never store raw exchange secrets in plaintext or bundle secrets in the APK).
2. Throttle stop-loss / renewal order updates per symbol to respect exchange REST/WebSocket rate limits (already aided by `minStep` thresholds and `renewMinAgeMillis`).
3. Reconcile local Room state against `fetchAccountSnapshot()` on every reconnect before arming new trades.
4. Review Google Play Financial Services & Real-Money Trading disclosures before enabling live execution in production releases.

## 7. Implemented Binance Spot Live Execution (`binance/execution/`)

- **Order Lifecycle & Timeout Safety (`BinanceLiveExecutionManager`):**
  - `SPOT_ONLY` blocks `SHORT` signals before submission.
  - Unresolved `MARKET` order timeouts stay `ARMED` (`syncStatus = EXCHANGE_OPEN`) for reconciliation instead of triggering duplicate reject cooldowns.
  - Transient `openOrderLists` sync failures (`openOrderListsLoaded == false`) never falsely close open live positions.
- **Dual-OCO & Collapsed Single-OCO Reconciliation (`M15`):**
  - When a position fits both legs above `minNotionalUsd`, `placeProtectiveOcosOrEmergencyExit` attaches Dual-OCO lists (`_OC1_` at `TP1`, `_OC2_` at `TP2`). Partial acceptance cancels any orphan leg before emergency liquidation.
  - When a small position collapses into a single OCO leg targeting `target1Price` (`tp1OrderListId != null && tp2OrderListId == null && !tp1Hit`), `reconcileOpenLiveTrade` checks `price >= target1Price * 0.995` **before** falling through to `SL_FULL` — recording a winning `TP1_TRAILING` exit at `target1Price` (`tp1Hit = true`, **no** `LIVE_SL_FULL` cooldown).
- **Emergency Market Sell Failure Safety (`M15`):**
  - If `placeProtectiveOcosOrEmergencyExit` triggers `emergencyMarketSell` and receives `ExchangeOrderStatus.REJECTED` or `executedQty <= 0.0`, the trade remains **`OPEN`** (never marked `CLOSED`, `remainingQuantity` untouched) with `syncStatus = SYNC_OCO_FAILED`, an urgent event detailing the rejection is persisted, `TradeClosed` is **not** emitted, and the live bot pauses under `OCO_FAILED`.
  - Similarly, `TIME_STOP` checks `sellAck.status == REJECTED || sellAck.executedQty <= 0.0` before closing and attempts to re-protect the position instead.
- **Commission Accounting (`BinanceSpotExecutionGateway`):**
  - Because `GET /api/v3/order` omits `fills`, reconciled orders backfill fills from `/api/v3/myTrades`.
  - USD-pegged stablecoins (`USDT`, `USDC`, `FDUSD`) count at face value; third-party fee assets (e.g., `BNB`) resolve via `assetUsdPriceProvider`; `BUY` commissions paid in `baseAsset` deduct from `netQty`.

## See Also

- [SimBot Simulated Trading Engine, Risk Profiles, Lifecycle, and Calibration](./simbot-domain-lifecycle.md)
- [SimBot Cross-Layer Rules and Confluence Compliance Audit](../checklists/simbot-rules-compliance.md)
- [Minimal Configuration, Free Numeric Inputs, and SimBot Operational Rules](../rules/inputs-and-simbot-controls.md)
