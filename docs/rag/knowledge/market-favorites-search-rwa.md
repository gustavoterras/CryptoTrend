---
id: know-market-rwa
title: Market Hub, Global Header, Favorites, Search, and RWA
kind: knowledge
domain: market
modules: [":feature:coins", ":feature:favorites", ":feature:search", ":feature:feeds", ":core:common", ":core:dsm"]
keywords: [market, coins, global, fear, greed, altcoin, season, rwa, stocks, commodities, etf, favorites, search, sorting, sparkline, currency, brl, usd, feeds]
triggers: ["editing market list, GlobalMarketHeader, RWA tab, favorites, search, or RSS feeds"]
summary: Summarizes the Market Hub tabs (Favorites, Crypto, Trending, RWA), GlobalMarketHeader sentiment gauges, multi-column sorting, automatic BRL/USD formatting, and search/feeds screens.
last_verified: 2026-12-21
source_of_truth: ["feature/coins/src/main/java/br/com/terras/app/coins/list/presentation/CoinsActivityCompose.kt", "feature/coins/src/main/java/br/com/terras/app/coins/list/presentation/GlobalMarketHeader.kt", "feature/coins/src/main/java/br/com/terras/app/coins/list/presentation/RwaMarketTabContent.kt", "feature/coins/src/main/java/br/com/terras/app/coins/list/domain/model/RwaVO.kt"]
related_ids: ["know-network-cache", "know-dsm-theme-lottie", "rule-ui-flat-theme"]
---

# Market Hub, Global Header, Favorites, Search, and RWA

Use this reference when working on the primary Market tab (`Screen.CoinsList`), RWA listings, Favorites, Search, or Feeds.

## Market Hub Structure (`:feature:coins`)

- **Top Chrome**: `StickyHeaderView` (animated Lottie chart-menu trigger opening `SettingsDrawerSheet`, title, and active alerts bell button) + `GlobalMarketHeader`.
- **Global Market Header (`GlobalMarketHeader.kt`)**: Compact side-by-side strip with:
  - **Fear & Greed Index** arc gauge (`EXTREME_FEAR` `#FF6B63`/`#D93829`, `FEAR` `#FF9F43`/`#E66A00`, `NEUTRAL` `#FFD028`/`#D49A00`, `GREED` `#4ADE80`/`#16A34A`, `EXTREME_GREED` `#4BFF7A`/`#00A846`).
  - **Altcoin Season Index** (`0..100`), **Global Market Cap** (+24h delta), and **24h Volume**.
  - Dedicated `GlobalMarketSideBySideShimmer` skeleton while loading.
- **Segmented Sub-Tabs**: `Favorites`, `Crypto`, `Trending`, and `RWA` (Real World Assets).
- **Sorting (`MarketSortBar`)**: Supports ascending/descending sort by Name, Volume, Sparkline trend, or 24h change; each coin row (`CoinListItemView`) shows logo (Glide), symbol/quote, volume/rank, `SparklineChartView` with neon glow, `OdometerText` price with live up/down flash (`scrim` vs `#FF6B63`/`#E04838`), and percentage badge.
- **Floating Chrome**: Scroll-aware pill `FloatBottomNavigation` (Market, Portfolio, Feeds) and `AnimatedSearchButton` using `LiquidGlassBackdropState` droplets.

## RWA Tab (`RwaMarketTabContent.kt` & `RwaVO.kt`)

- Displays tokenized real-world assets (`RwaVO`, `RwaTokenVO`, `RwaDetailVO`) covering stocks, commodities, and ETFs with issuer details, 24h/7d/30d trends, sparklines, and on-chain token lists.
- Pull-to-refresh uses `PullToRefreshWrapper` and errors render `error_avatar_animation.json`.

## Favorites, Search, and Feeds

- **Favorites (`:feature:favorites`)**: Backed by Room `FavoriteCoinEntity` (`FavoriteCoinsLocalRepository`); empty state renders `favorites_empty_avatar.json` watermark.
- **Search (`:feature:search`)**: Combines instant local filtering with remote CoinGecko/RWA lookup triggered from the floating search button.
- **Feeds (`:feature:feeds`)**: Multi-language crypto RSS reader (`CryptoRssFeedsService`) matching device locale (PT/EN), opening articles inside hardened `Screen.WebView`.

## Locale & Currency Conversion

- Currency adapts automatically to device locale (`BRL` in Portuguese, `USD` in English) using `UsdFxRateService` and `LocalActiveQuoteCurrency`.
- All price, volume, market cap, Order Book, whale value, and portfolio formatters flow through `:core:common` (`Utils.kt`) and display with `asMoneyStyle()`.

## See Also

- [Live Data, Network, and Cache Knowledge](./live-data-network-cache.md)
- [Charts, Technical Indicators, and Overlays Knowledge](./charts-indicators-overlays.md)
