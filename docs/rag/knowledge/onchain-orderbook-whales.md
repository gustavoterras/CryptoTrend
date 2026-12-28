---
id: know-onchain-whales
title: On-Chain Clients, Order Book, Liquidity Walls, Whales, and Confluence
kind: knowledge
domain: onchain
modules: [":data:onchain", ":data:market", ":core:common", ":core:database", ":feature:coins", ":feature:portfolio"]
keywords: [onchain, mempool, bitcoin, blockscout, evm, solana, rpc, whale, watchlist, orderbook, bids, asks, liquidity, walls, confluence, score, privacy, zero-retention, keltner, fibonacci, ttm_squeeze, golden_zone, pullback, ema_fast]
triggers: ["editing whale radar, exchange flow, Order Book, liquidity walls, confluence score, or on-chain wallet clients"]
summary: Covers Mempool/Blockscout/Solana on-chain clients, zero-retention wallet privacy, WhaleOrderBookAnalyzer, KnownWhaleRegistry, TradingConfluenceCalculator (-100..+100), TTM Squeeze, Fibonacci Golden Zone confluence, and regime-aware pullback anchors.
last_verified: 2026-12-28
source_of_truth: ["data/onchain/src/main/java/br/com/terras/app/onchain/repository/OnChainPortfolioRepository.kt", "data/onchain/src/main/java/br/com/terras/app/onchain/repository/WhaleActivityRepository.kt", "data/market/src/main/java/br/com/terras/app/market/analysis/TradingConfluenceCalculator.kt", "data/market/src/main/java/br/com/terras/app/market/analysis/TradingConfluenceSetupBuilder.kt", "data/market/src/main/java/br/com/terras/app/market/analysis/WhaleOrderBookAnalyzer.kt"]
related_ids: ["know-charts-indicators", "know-portfolio", "know-simbot", "know-alerts-work"]
---

# On-Chain Clients, Order Book, Liquidity Walls, Whales, and Confluence

Use this reference when modifying on-chain readers, Order Book depth, Whale Radar, or the Confluence Signal engine.

## Direct Blockchain Clients (`:data:onchain`)

- **Bitcoin**: `MempoolBitcoinClient` (Mempool.space public API — UTXO balances, whale transactions, monitored exchange wallets, fee estimates).
- **EVM Chains**: `BlockscoutEvmClient` (Blockscout APIs — native balances, ERC-20 L1/L2/stablecoin breakdown, recent transactions).
- **Solana**: `SolanaRpcClient` (Solana JSON-RPC — native SOL + SPL holdings and transfers).
- **Validation & Registry**: `WalletAddressValidator` (`:core:common`) validates BTC/EVM/SOL formats before querying; `KnownWhaleRegistry` labels known exchange cold/hot wallets.
- **Zero-Retention Privacy Rule**: On-chain portfolio import reads public balances only, never asks for private keys/seed phrases, and **immediately discards the public address** after importing holdings. Custom whale watchlist addresses live locally in Room (`WhaleWatchlistEntity`).

## Order Book & Liquidity Zones (`:data:market`)

- `CoinbaseOrderBookService` + `StreamingL2FrameParser` stream real-time Bids and Asks with configurable grouping multipliers and spread calculation.
- `WhaleOrderBookAnalyzer` aggregates support/resistance depth zones (**Whale Walls**) above and below spot price, feeding both the Analysis tab and `ChartLiquidityWallsRenderer`.

## Multi-Pillar Confluence Signal (`:data:market`)

- `TradingConfluenceCalculator` synthesizes technical indicators, momentum, Order Book imbalance, and flow signals into a unified score in **`-100` (Strong Sell) to `+100` (Strong Buy)** with pillar agreement percentage and horizon toggle (**Short-Term** vs **Swing**).
- Calibrated signal thresholds:
  - `BUY` / `SELL` begins at `±18` (`±22` with hysteresis).
  - `STRONG_BUY` / `STRONG_SELL` begins at `±55` (`±58` with hysteresis).
- `TradingConfluenceSetupBuilder` derives actionable trade setups (entry, SL `>= 0.80%` buffer, TP1, TP2) enforcing both gross `MIN_ACCEPTABLE_RR = 1.30` and fee-adjusted `MIN_ACCEPTABLE_NET_RR = 1.10` (after `0.20%` round-trip fees), and resamples confirmed `15m` candles locally into `1h` closes (`EMA(9)/EMA(21)`, `HigherTimeframeTrend`: `BULLISH`/`BEARISH`/`NEUTRAL`) with zero extra network calls; `TradingConfluenceCalculator` applies a `25%` counter-trend headwind when the `15m` signal opposes the `1h` trend.
- **Keltner Channel & TTM Squeeze Signal Rules (no raw trend double-counting):**
  - Keltner Channel (`EMA 20`, `ATR 10`, `1.5×`) is **not** added directly to the directional technical score (avoids duplicating `EMA 9/21`).
  - `detectMarketRegime` uses classic **TTM Squeeze** (`bollUpper <= keltnerUpper && bollLower >= keltnerLower`) to classify `SQUEEZE_BREAKOUT` when Keltner bounds are available **with real OHLC highs/lows** (preventing false squeezes on close-only alternating series), falling back to the legacy Bollinger bandwidth heuristic (`<= 0.032` or `<= 0.78 × medianHistoricalBandwidth`) otherwise.
  - `detectOverextendedAlerts` also flags `OVEREXTENDED_BUY` / `OVEREXTENDED_SELL` on simultaneous **double-band breakouts** outside both Bollinger and Keltner outer bands with `RSI >= 68` (long) or `RSI <= 32` (short).
- **Fibonacci Golden Zone (`0.382–0.618`) Confluence Rules (never standalone):**
  - Retracement levels over the last `16–60` candles never generate a standalone directional signal.
  - `TradingConfluenceCalculator` applies a modest **`±5.0` score boost** (`FIB_GOLDEN_ZONE_SCORE_BOOST`) strictly when `spotPrice` is within `0.10%` (`FIB_GOLDEN_ZONE_TOLERANCE_PCT = 0.0010`) of `[0.382, 0.618]`, the pre-HTF score already shows directional conviction (`|score| >= 12.0`), and `marketRegime` is aligned (`TRENDING_UP` for `+5.0`, `TRENDING_DOWN` for `-5.0`).
  - During pullback anchor selection, Golden Zone confluence acts strictly as a ranking bonus (`FIB_CONFLUENCE_RANK_BONUS_PCT = 0.0025` with `0.0010` tolerance) and tie-breaker when blending nearby technical levels with an `ORDER_BOOK_WALL`.
- **Regime-Aware Pullback Anchors (no POC / Volume Profile):**
  - `TRENDING_UP` / `SQUEEZE_BREAKOUT` (LONG) and `TRENDING_DOWN` / `SQUEEZE_BREAKOUT` (SHORT) unlock `EMA_FAST` (`EMA 9`), `KELTNER_CHANNEL` (`middle` and outer band), and `bollMiddle` alongside `ORDER_BOOK_WALL`, `VWAP`, `EMA_BAND` (`EMA 21`), and outer `BOLLINGER_BAND`.
  - `RANGING` and counter-trend regimes stay conservative (`ORDER_BOOK_WALL`, `VWAP`, `VWAP ±1σ`, `EMA_BAND`, outer `BOLLINGER_BAND`, outer `KELTNER_CHANNEL`).
  - `adaptiveMinCandidateGap` (`0.30 × ATR%`, clamped `[0.15%, 0.22%]`) and `adaptiveMinPullbackGap` (`0.45 × ATR%`, clamped `[0.20%, 0.45%]`) prevent low-ATR pairs from anchoring ~1 full ATR away while strictly preserving `M10` (`pullbackHigh <= spot * 0.999` / `rallyLow >= spot * 1.001`).
  - `EMA_FAST`, `KELTNER_CHANNEL`, and trend-mode `bollMiddle` are **not** treated as hard TP1 barriers.
- `ConfluenceTimelineTracker` tracks historical score transitions; `ConfluenceAlertEvaluator` triggers background confluence alerts.

## See Also

- [Charts, Technical Indicators, and Overlays Knowledge](./charts-indicators-overlays.md)
- [SimBot Domain and Lifecycle Knowledge](./simbot-domain-lifecycle.md)
