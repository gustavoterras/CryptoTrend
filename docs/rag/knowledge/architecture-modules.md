---
id: know-architecture-modules
title: 17-Module Architecture, DI, Databases, and Type-Safe Navigation
kind: knowledge
domain: architecture
modules: [":app", ":core:dsm", ":core:navigation", ":core:network", ":core:database", ":core:common", ":data:coingecko", ":data:coinbase", ":data:rssfeeds", ":data:onchain", ":data:market", ":feature:favorites", ":feature:feeds", ":feature:coins", ":feature:search", ":feature:portfolio", ":feature:simbot"]
keywords: [architecture, modules, gradle, hilt, navigation, screen, room, datastore, routes, splash, clean, mvvm, mvi]
triggers: ["understanding project layout or module boundaries", "adding a screen, dependency, Room entity, or Hilt binding"]
summary: Maps all 17 Gradle modules, dependency flow, type-safe Screen routes, dual Room databases, Hilt DI structure, and pinned toolchain versions.
last_verified: 2026-12-21
source_of_truth: ["settings.gradle.kts", "gradle/libs.versions.toml", "core/navigation/src/main/java/br/com/terras/app/navigation/ScreenRouter.kt", "app/src/main/java/br/com/terras/app/cryptotrend/NavigationGraph.kt", "core/database/src/main/java/br/com/terras/app/database/CryptoTrendDatabase.kt"]
related_ids: ["rule-arch-nav-i18n", "know-network-cache", "know-ai-widgets-gotchas"]
---

# 17-Module Architecture, DI, Databases, and Type-Safe Navigation

Use this reference to orient quickly across the CryptoTrend multi-module Android codebase without scanning build files.

## Module Topology (17 Gradle Modules)

```text
:app (MainActivity, SplashScreen, NavigationGraph, WorkManager, Glance Widgets,
      SimBotForegroundService, Firebase AI Logic clients, AdMob, Analytics, Debug DSM Catalog)
  ├── :feature:* (UI + ViewModels + domain use-cases)
  │     ├── :feature:coins      (Market list, Global header, RWA, Detail, Charts, Whales, Alerts)
  │     ├── :feature:portfolio  (Holdings, Evolution, History, QR/On-Chain import, Comparison)
  │     ├── :feature:simbot     (Simulated trading bot engine, own Room DB, Calibration report)
  │     ├── :feature:favorites  (Watchlist / Favorites tab)
  │     ├── :feature:feeds      (Multi-language crypto RSS news feed)
  │     └── :feature:search     (Local + remote coin/RWA search)
  ├── :data:* (Network clients, WebSockets, repositories, market math)
  │     ├── :data:market        (MarketStreamHub, Confluence, Order Book, Coinbase candles/trades)
  │     ├── :data:coingecko     (CoinGecko v3 prices, FX rates)
  │     ├── :data:coinbase      (Advanced Trade WS protocol & products)
  │     ├── :data:onchain       (Mempool BTC, Blockscout EVM, Solana RPC, WhaleActivity)
  │     └── :data:rssfeeds      (PT/EN RSS news aggregator)
  └── :core:* (Shared foundations — never depend on :feature:* or :app)
        ├── :core:dsm           (Material 3 DSMTheme, shared components, Lottie raw assets, EN/PT strings)
        ├── :core:navigation    (@Serializable sealed interface Screen)
        ├── :core:database      (CryptoTrendDatabase v11, DAOs, local repositories)
        ├── :core:network       (Ktor 3 OkHttp client factory, NetworkCircuitBreaker)
        └── :core:common        (Currency/FX formatting, AI/OnChain contracts, DataStore AppSettings, DataRefreshCoordinator)
```

## Type-Safe Navigation (`ScreenRouter.kt` & `NavigationGraph.kt`)

All routes live in `:core:navigation` as `@Serializable` subtypes of `sealed interface Screen`:

| Route | Kind | Notes |
| :--- | :--- | :--- |
| `Screen.CoinsList` | `data object` | Bottom-nav start destination (Market hub) |
| `Screen.CoinDetail(val id: String)` | `data class` | Asset detail, chart, order book, whales, AI analysis |
| `Screen.Portfolio` | `data object` | **Must stay `data object`** for bottom-nav `hasRoute` + `saveState`/`restoreState`; SimBot tab jump uses `pendingPortfolioSimulatedTab` flag in `NavigationGraph` |
| `Screen.Feeds` | `data object` | Crypto RSS news tab |
| `Screen.PortfolioComparison` | `data object` | Side-by-side on-chain wallet comparison |
| `Screen.PriceAlerts` | `data object` | Price + Confluence alert center |
| `Screen.SimBotReport` | `data object` | SimBot calibration report viewer/exporter |
| `Screen.WebView(val url: String)` | `data class` | Hardened in-app article viewer with share sheet |

## Persistence & DI Summary

- **Main Room DB (`CryptoTrendDatabase`, version 11, `:core:database`)**: 12 entities covering `FavoriteCoin`, `PortfolioTransaction`, `ListCache`, 4 AI history caches (`AiChart`, `AiPortfolio`, `AiComparison`, `AiWhale`), `PriceAlert`, `ConfluenceAlert`, `WhaleWatchlist`, and 2 `ChartIndicator` tables.
- **Dedicated SimBot DB (`SimBotDatabase`, `:feature:simbot`)**: Keeps simulated sessions/orders/equity telemetry isolated from user portfolio data.
- **Preferences (`DataStore`)**: `AppSettingsRepository` in `:core:common` stores theme and app preferences.
- **DI**: Dagger Hilt (`2.51.1`) + KSP (`2.0.0-1.0.21`); every layer owns its own `@Module` (`NetworkModule`, `DatabaseModule`, `MarketDataModule`, `SimBotModule`, etc.).

## Pinned Toolchain (Do Not Bump)

- AGP `8.4.1`, Kotlin `2.0.0`, KSP `2.0.0-1.0.21`, `minSdk = 26`, `compileSdk = 34`, `targetSdk = 34`.
- Compose BOM `2024.05.00`, Material 3 `1.2.1`, Navigation Compose `2.8.0`, Ktor `3.0.3` (OkHttp engine), Room `2.6.1`, WorkManager `2.9.1`, Glance `1.1.0`, Lottie Compose `6.5.2`, Firebase BOM `34.12.0`.

## See Also

- [Module Boundaries, Navigation, and Protected Files Rule](../rules/architecture-nav-i18n-protected.md)
- [Live Data, Network, and Cache Knowledge](./live-data-network-cache.md)
