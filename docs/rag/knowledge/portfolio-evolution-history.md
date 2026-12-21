---
id: know-portfolio
title: Portfolio Management, Allocation Donut, Evolution, and Comparison
kind: knowledge
domain: portfolio
modules: [":feature:portfolio", ":core:database", ":core:dsm", ":core:common", ":data:onchain"]
keywords: [portfolio, holdings, transactions, pnl, average price, evolution, equity, invested, donut, allocation, privacy, qr, watchonly, comparison]
triggers: ["editing PortfolioScreen, transaction CRUD, P&L calculations, AllocationDonutChart, QR import, or PortfolioComparisonScreen"]
summary: Details PortfolioScreen flat architecture, User/Bot mode switcher, weighted average cost & P&L, privacy mode, AllocationDonutChart glow, QR zero-retention import, and wallet comparison.
last_verified: 2026-12-21
source_of_truth: ["feature/portfolio/src/main/java/br/com/terras/app/portfolio/presentation/PortfolioScreen.kt", "core/dsm/src/main/java/br/com/terras/app/dsm/ui/component/AllocationDonutChart.kt", "core/database/src/main/java/br/com/terras/app/database/portfolio/PortfolioLocalRepository.kt"]
related_ids: ["rule-ui-flat-theme", "rule-sheets-layout-a11y", "know-simbot", "know-onchain-whales"]
---

# Portfolio Management, Allocation Donut, Evolution, and Comparison

Use this reference when modifying user portfolio holdings, transactions, evolution curves, or on-chain wallet imports/comparisons.

## Screen Architecture & Canonical Flat Rhythm

- `PortfolioScreen` is the **canonical visual reference** for CryptoTrend's flat/cardless UI (`rule-ui-flat-theme`):
  - `StickyHeaderView` with a compact centered **User / Bot icon switcher** in `centerContent` (reuses `Screen.Portfolio` instead of duplicating screens).
  - Unboxed balance header (`OdometerText` total balance + inline P&L / Invested / Realized metrics) + privacy eye toggle.
  - `HorizontalDivider` -> `AppTabBar` (`Assets`, `Evolution`, `History`) -> flat clickable rows separated by `HorizontalDivider`.
- Empty state uses `portfolio_empty_yield.json` watermark with manual entry and on-chain import CTAs.
- Floating `+` button uses `AnimatedAddFab` with `rememberLiquidGlassBackdropState()`.

## Transactions, Weighted Average Cost & Privacy

- Stored in Room (`PortfolioTransactionEntity` via `PortfolioLocalRepository`) supporting `BUY`, `SELL`, `TRANSFER_IN`, and `TRANSFER_OUT`.
- Automatically computes active holdings, weighted average cost (PM), unrealized P&L, realized P&L, and period **Top Gainers / Top Losers** alongside the **Equity vs Invested** curve (`1D`, `7D`, `30D`, `90D`, `All`).
- **Privacy Mode**: Masks all sensitive fiat balances and quantities (`PRIVACY_MASK_LONG`) immediately without mutating stored data.

## Allocation Donut & On-Chain Import / Comparison

- `AllocationDonutChart` (`:core:dsm`) renders interactive slices with animated sweep/stroke, `BlurMaskFilter` neon glow halo (stronger on selected slice, subtler when unselected, lower alpha in Light Mode), and `OdometerText` center readout.
- **QR / Address Import (`WatchOnlyWalletSheet`)**: Uses Google Play Services Code Scanner (`play-services-code-scanner`, zero camera permission required) or pasted BTC/EVM/SOL address, fetches live on-chain balances, previews L1/L2/stablecoin split, imports holdings, and discards the address immediately.
- **Wallet Comparison (`Screen.PortfolioComparison`)**: Compares allocation, overlap (`commonAssets`), and `topDivergences` between wallets (`OnChainPortfolioModels.kt`).

## See Also

- [Flat Cardless UI and Theme Rules](../rules/ui-flat-and-theme.md)
- [SimBot Domain and Lifecycle Knowledge](./simbot-domain-lifecycle.md)
