---
id: know-onchain-whales
title: On-Chain Clients, Order Book, Liquidity Walls, Whales, and Confluence
kind: knowledge
domain: onchain
modules: [":data:onchain", ":data:market", ":core:common", ":core:database", ":feature:coins", ":feature:portfolio"]
keywords: [onchain, mempool, bitcoin, blockscout, evm, solana, rpc, whale, watchlist, orderbook, bids, asks, liquidity, walls, confluence, score, privacy, zero-retention]
triggers: ["editing whale radar, exchange flow, Order Book, liquidity walls, confluence score, or on-chain wallet clients"]
summary: Covers Mempool/Blockscout/Solana on-chain clients, zero-retention wallet privacy, WhaleOrderBookAnalyzer, KnownWhaleRegistry, and TradingConfluenceCalculator (-100..+100).
last_verified: 2026-12-21
source_of_truth: ["data/onchain/src/main/java/br/com/terras/app/onchain/repository/OnChainPortfolioRepository.kt", "data/onchain/src/main/java/br/com/terras/app/onchain/repository/WhaleActivityRepository.kt", "data/market/src/main/java/br/com/terras/app/market/analysis/TradingConfluenceCalculator.kt", "data/market/src/main/java/br/com/terras/app/market/analysis/WhaleOrderBookAnalyzer.kt"]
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
- `ConfluenceTimelineTracker` tracks historical score transitions; `ConfluenceAlertEvaluator` triggers background confluence alerts.

## See Also

- [Charts, Technical Indicators, and Overlays Knowledge](./charts-indicators-overlays.md)
- [SimBot Domain and Lifecycle Knowledge](./simbot-domain-lifecycle.md)
