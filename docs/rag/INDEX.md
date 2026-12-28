# CryptoTrend Development Knowledge Hub (`INDEX.md`)

> **Auto-generated** by `docs/rag/tools/indexer.py build`. Do not edit manually.
> **Scope:** 100% LLM-agnostic, English-only development knowledge base for AI coding assistants (not bundled into the Android APK and not used by the app's runtime AI).

- **Indexed documents:** 23 (`rules`: 5, `knowledge`: 11, `workflows`: 3, `checklists`: 4)
- **Machine-readable index:** `docs/rag/index.json`
- **Living SimBot history log:** `docs/simbot-calibration-log.md`

## Quick Retrieval Protocol (Any AI / CLI)

1. Read this routing table first to pick the 1–3 relevant files for your task.
2. Or run ranked keyword search before opening files:
   ```bash
   python3 docs/rag/tools/indexer.py search "<topic or symbol>"
   python3 docs/rag/tools/indexer.py search "<topic>" --kind rule --domain dsm
   ```
3. After changing rules, modules, or docs in `docs/rag/`, rebuild and validate:
   ```bash
   python3 docs/rag/tools/indexer.py build && python3 docs/rag/tools/indexer.py validate
   ```

## Mandatory Rules (`rules/`)

| ID | Document | Domain | Modules | When to Read (Triggers) | Summary |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `rule-arch-nav-i18n` | [Module Boundaries, Navigation, Localization, and Protected Files](./rules/architecture-nav-i18n-protected.md) | `architecture` | `:app`, `:core:dsm`, `:core:navigation`, `:core:network` (+13) | adding modules, routes, or strings; touching build.gradle.kts, NavigationGraph, or metadata.json | Defines strict 17-module dependency boundaries, Screen.Portfolio data-object rule, EN/PT string parity in values-pt/, and protected build/signing files. |
| `rule-charts-overlays` | [Clean Chart Area and Trading Overlay Rules](./rules/charts-and-overlays.md) | `charts` | `:feature:coins`, `:feature:simbot`, `:core:dsm` | editing coin price charts, indicators, or SimBot chart overlays; drawing Canvas glows or chart markers | Protects clean chart chrome, strict ARMED vs OPEN overlay visibility (SL/TP1/TP2), Y-axis bound stability, and zero-allocation Canvas rendering. |
| `rule-inputs-simbot` | [Minimal Configuration, Free Numeric Inputs, and SimBot Operational Rules](./rules/inputs-and-simbot-controls.md) | `simbot` | `:feature:simbot`, `:feature:portfolio`, `:feature:coins`, `:app` | editing amount/equity input fields; modifying SimBot setup, lifecycle, or analyzing a SimBot report JSON | Enforces empty numeric inputs with placeholders, profile-driven SimBot defaults without extra knobs, automatic screen-on/auto-pause, and mandatory calibration log checks. |
| `rule-sheets-layout-a11y` | [ModalBottomSheet Insets, Adaptive Layout, and Accessibility Rules](./rules/sheets-layout-a11y.md) | `dsm` | `:core:dsm`, `:feature:coins`, `:feature:portfolio`, `:feature:simbot` (+4) | adding or editing any ModalBottomSheet; creating clickable controls, top bars, or numeric displays | Mandates edge-to-edge ModalBottomSheet anti-leak modifier order, 48.dp touch targets, 360.dp top-bar width budgets, snake_case testTags, and tabular numerals. |
| `rule-ui-flat-theme` | [Flat Cardless UI and DSM Theme Rules](./rules/ui-flat-and-theme.md) | `dsm` | `:core:dsm`, `:app`, `:feature:coins`, `:feature:portfolio` (+4) | building or editing any screen or UI component; changing colors, surfaces, or glow effects | Enforces flat cardless layouts on background with HorizontalDivider rhythm and centralized DSMTheme Lime+Gold tokens with original vermilion red. |

## System & Domain Knowledge (`knowledge/`)

| ID | Document | Domain | Modules | When to Read (Triggers) | Summary |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `know-ai-widgets-gotchas` | [App AI Layer (Maintenance Reference), Glance Widgets, WebView Security, and Known Gotchas](./knowledge/ai-internals-widgets-gotchas.md) | `ai_internals` | `:app`, `:core:common`, `:core:dsm`, `:core:database` | maintaining FirebaseCryptoAiAnalyzer, OnChainAiStructuredEngine, Glance widgets, WebViewScreen, or troubleshooting recurring Compose/Android gotchas | Passive code-maintenance reference for the app's Firebase AI Logic clients, Glance home-screen widgets, hardened WebView security, and verified repository gotchas. |
| `know-alerts-work` | [Price Alerts, Confluence Alerts, and WorkManager Background Execution](./knowledge/alerts-background-work.md) | `alerts` | `:feature:coins`, `:core:database`, `:app` | editing PriceAlertsScreenCompose, PriceAlertSheets, PriceAlertWorker, or alert Room entities | Explains Price and Confluence alert persistence, frequency rules, periodic WorkManager evaluation, notification deep-links, and top-bar bell animation. |
| `know-architecture-modules` | [17-Module Architecture, DI, Databases, and Type-Safe Navigation](./knowledge/architecture-modules.md) | `architecture` | `:app`, `:core:dsm`, `:core:navigation`, `:core:network` (+13) | understanding project layout or module boundaries; adding a screen, dependency, Room entity, or Hilt binding | Maps all 17 Gradle modules, dependency flow, type-safe Screen routes, dual Room databases, Hilt DI structure, and pinned toolchain versions. |
| `know-charts-indicators` | [Coin Detail Charts, Technical Indicators, and Trading Overlays](./knowledge/charts-indicators-overlays.md) | `charts` | `:feature:coins`, `:feature:simbot`, `:core:database`, `:core:dsm` | editing LineChartCompose, BarChartCompose, ChartIndicatorControls, ChartLiquidityWallsRenderer, or ChartTradeMarkerOverlay | Documents Line and Candlestick charts, persisted technical indicators (MA/EMA/BOLL/KC/FIB/VWAP/VOL/RSI), portfolio trade markers, liquidity walls, and SimBot overlay rules. |
| `know-dsm-theme-lottie` | [Design System (DSM), Active Lime+Gold Palette, Glows, and Lottie Assets](./knowledge/dsm-theme-lottie.md) | `dsm` | `:core:dsm`, `:app` | working with DSMTheme tokens, TrendColor, typography, or Lottie animations; inspecting or updating the debug DSM catalog | Documents the live Lime+Gold palette with original vermilion red, TrendColor semantics, Avenir Next + Space Grotesk typography, neon glow patterns, and all 8 active Lottie raw assets. |
| `know-network-cache` | [Live Data Pipelines, Network Resilience, and Local Caching](./knowledge/live-data-network-cache.md) | `market` | `:core:network`, `:core:database`, `:core:common`, `:data:market` (+3) | editing HTTP/WebSocket clients, MarketStreamHub, circuit breaker, FX conversion, or list caching | Details Ktor OkHttp setup, NetworkCircuitBreaker, CoinGecko/Coinbase live streaming in MarketStreamHub, Room ListCacheStore, FX rates, and DataRefreshCoordinator. |
| `know-market-rwa` | [Market Hub, Global Header, Favorites, Search, and RWA](./knowledge/market-favorites-search-rwa.md) | `market` | `:feature:coins`, `:feature:favorites`, `:feature:search`, `:feature:feeds` (+2) | editing market list, GlobalMarketHeader, RWA tab, favorites, search, or RSS feeds | Summarizes the Market Hub tabs (Favorites, Crypto, Trending, RWA), GlobalMarketHeader sentiment gauges, multi-column sorting, automatic BRL/USD formatting, and search/feeds screens. |
| `know-onchain-whales` | [On-Chain Clients, Order Book, Liquidity Walls, Whales, and Confluence](./knowledge/onchain-orderbook-whales.md) | `onchain` | `:data:onchain`, `:data:market`, `:core:common`, `:core:database` (+2) | editing whale radar, exchange flow, Order Book, liquidity walls, confluence score, or on-chain wallet clients | Covers Mempool/Blockscout/Solana on-chain clients, zero-retention wallet privacy, WhaleOrderBookAnalyzer, KnownWhaleRegistry, TradingConfluenceCalculator (-100..+100), TTM Squeeze, Fibonacci Golden Zone confluence, and regime-aware pullback anchors. |
| `know-portfolio` | [Portfolio Management, Allocation Donut, Evolution, and Comparison](./knowledge/portfolio-evolution-history.md) | `portfolio` | `:feature:portfolio`, `:core:database`, `:core:dsm`, `:core:common` (+1) | editing PortfolioScreen, transaction CRUD, P&L calculations, AllocationDonutChart, QR import, or PortfolioComparisonScreen | Details PortfolioScreen flat architecture, User/Bot mode switcher, weighted average cost & P&L, privacy mode, AllocationDonutChart glow, QR zero-retention import, and wallet comparison. |
| `know-simbot` | [SimBot Simulated Trading Engine, Risk Profiles, Lifecycle, and Calibration](./knowledge/simbot-domain-lifecycle.md) | `simbot` | `:feature:simbot`, `:app`, `:data:market`, `:feature:portfolio` (+1) | editing SimBotEngine, SimBotModels, SimBotForegroundService, SimBotPortfolioContent, or analyzing SimBot reports | Summarizes SimBot's isolated Room DB, risk profile matrix (CONSERVATIVE/MODERATE/ADVANCED), execution & profit-lock rules, ForegroundService live chip, and calibration log link. |
| `know-simbot-exchange-readiness` | [SimBot Real-Exchange API Readiness and Market Compliance Architecture](./knowledge/simbot-exchange-readiness.md) | `simbot` | `:feature:simbot`, `:data:market`, `:app` | connecting SimBot to any real crypto exchange API; modifying ExchangeExecutionGateway, ExchangeExecutionConfig, or ExchangeSymbolFilters | Architecture specification and live-trading readiness contract for plugging any crypto exchange API into SimBot without rewriting SimBotEngine rules. |

## Operational Workflows (`workflows/`)

| ID | Document | Domain | Modules | When to Read (Triggers) | Summary |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `wf-dsm-component` | [Workflow for Adding or Updating a DSM Component, Theme Token, or Lottie Asset](./workflows/add-dsm-component-or-theme.md) | `dsm` | `:core:dsm`, `:app` | adding a reusable Compose component in :core:dsm; updating theme palette colors or Lottie animation colors | Step-by-step workflow for creating or modifying :core:dsm UI components, DSMTheme tokens, Lottie JSON animations, and EN/PT string pairs. |
| `wf-simbot-report` | [Workflow for Analyzing a SimBot Calibration Report JSON](./workflows/analyze-simbot-report.md) | `simbot` | `:feature:simbot`, `:app` | user pastes or uploads a SimBot calibration report JSON; evaluating SimBot trading performance or tuning parameters | Step-by-step protocol for comparing a new SimBot calibration report JSON against prior baselines in docs/simbot-calibration-log.md before proposing parameter changes. |
| `wf-reindex-rag` | [Workflow for Updating Knowledge Docs and Rebuilding the RAG Index](./workflows/update-and-reindex-rag.md) | `quality` | `:app` | adding a new Gradle module, screen, rule, or architectural change; editing any document inside docs/rag/ | Procedure for authoring or updating LLM-agnostic docs under docs/rag/ and running docs/rag/tools/indexer.py build and validate. |

## Verification Checklists (`checklists/`)

| ID | Document | Domain | Modules | When to Read (Triggers) | Summary |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `chk-android-review` | [Android and Jetpack Compose Code Review Checklist](./checklists/android-code-review.md) | `quality` | `:app`, `:core:dsm`, `:core:navigation`, `:feature:coins` (+5) | reviewing Android Kotlin or Compose changes before finishing a task; verifying UI compliance with project rules | Pre-completion review checklist covering flat cardless UI, chart overlays, ModalBottomSheet insets, 48dp touch targets, navigation safety, and module boundaries. |
| `chk-build-tests` | [Build, Unit Tests, and RAG Index Verification Checklist](./checklists/build-and-test-verification.md) | `quality` | `:app`, `:feature:simbot`, `:core:dsm` | finishing code changes in any module; verifying compilation, domain unit tests, or RAG index integrity | Final verification checklist for Android compilation, targeted JVM/Robolectric unit tests, protected build config checks, and RAG index validation. |
| `chk-simbot-compliance` | [SimBot Cross-Layer Rules and Confluence Compliance Audit](./checklists/simbot-rules-compliance.md) | `simbot` | `:data:market`, `:feature:simbot`, `:feature:coins`, `:feature:portfolio` | modifying any SimBot rule, threshold, or lifecycle handler; changing TradingConfluenceSetupBuilder or TradingConfluenceCalculator | Mandatory cross-layer compliance checklist verifying signal generation, pure SimBotEngine rules (M0-M14), SimBotSessionManager real-time orchestration, report exports, docs, and end-to-end invariant tests. |
| `chk-strings-colors` | [Strings, Icons, Drawables, and Colors Audit Checklist](./checklists/strings-icons-colors-audit.md) | `dsm` | `:core:dsm`, `:app` | adding or removing strings, colors, drawables, or Lottie assets; auditing localization parity between EN and PT | Audit checklist guaranteeing 100% EN/PT string parity in :core:dsm, no values-pt-rBR folders, Lime+Gold+Vermilion palette alignment, and zero orphan resources. |
