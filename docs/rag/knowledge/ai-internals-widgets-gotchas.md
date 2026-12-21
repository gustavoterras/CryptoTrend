---
id: know-ai-widgets-gotchas
title: App AI Layer (Maintenance Reference), Glance Widgets, WebView Security, and Known Gotchas
kind: knowledge
domain: ai_internals
modules: [":app", ":core:common", ":core:dsm", ":core:database"]
keywords: [firebase, ai, template, cache, sha256, pdf, fileprovider, glance, widgets, webview, validator, gotchas, icons, strokeWidth, trendcolor, admob, analytics]
triggers: ["maintaining FirebaseCryptoAiAnalyzer, OnChainAiStructuredEngine, Glance widgets, WebViewScreen, or troubleshooting recurring Compose/Android gotchas"]
summary: Passive code-maintenance reference for the app's Firebase AI Logic clients, Glance home-screen widgets, hardened WebView security, and verified repository gotchas.
last_verified: 2026-12-21
source_of_truth: ["app/src/main/java/br/com/terras/app/cryptotrend/ai/FirebaseCryptoAiAnalyzer.kt", "app/src/main/java/br/com/terras/app/cryptotrend/ai/OnChainAiStructuredEngine.kt", "app/src/main/java/br/com/terras/app/cryptotrend/widget/widgets/PortfolioWidget.kt", "core/dsm/src/main/java/br/com/terras/app/dsm/ui/component/WebViewScreen.kt"]
related_ids: ["know-architecture-modules", "rule-arch-nav-i18n", "chk-android-review"]
---

# App AI Layer (Maintenance Reference), Glance Widgets, WebView Security, and Known Gotchas

> **Scope Note**: This RAG hub is strictly for **development AIs** maintaining this repo — it is **never** bundled into the APK or consumed by the app's runtime Firebase AI Logic features. The AI section below exists solely so refactoring never breaks existing runtime contracts.

## Runtime AI Layer (Passive Code Reference)

- **SDK**: Firebase AI Logic (`Firebase.ai.templateGenerativeModel()`) in **Template-Only Mode** protected by `AppCheckInitializer` (`FirebaseAppCheck`). Zero hardcoded API keys.
- **Clients (`:app`)**:
  - `FirebaseCryptoAiAnalyzer`: implements `CryptoAiAnalyzer` (`:core:common`) for `chart-analysis-v1`, `portfolio-analysis-v1`, and `day-trade-analysis-v1` (60s timeout, streaming + `AiMarkdownParser`).
  - `OnChainAiStructuredEngine`: handles `onchain-diagnostic-v1`, `portfolio-comparison-v1`, and `whale-analysis-v1` using aggregated JSON metrics only (never raw tx lists) with in-memory `ConcurrentHashMap` caching keyed by `payloadSha256 + language` (capped at 32 entries).
- **Persistence, Gating & Export**: Recent reports cache in Room (`AiAnalysisHistoryDao`); `NavigationGraph` gates AI unlock through `RewardedAdController` (`AdMobRewardedAdController`); `AiReportShareHelper` (`:core:dsm`) exports paginated PDFs via `PdfDocument` + `FileProvider` (`shared_reports/`).

## Jetpack Glance Home Screen Widgets (`:app/.../widget/`)

- **4 Widgets**: `PortfolioWidget`, `SingleCoinWidget`, `FavoritesWidget`, and `SimBotWidget`, configured via `WidgetConfigActivity`.
- **Manifest & Discovery**: All 4 `GlanceAppWidgetReceiver` declarations in `app/src/main/AndroidManifest.xml` MUST set `android:exported="true"` (with `APPWIDGET_UPDATE` intent filter) so launchers/widget pickers on Android 12–17+ can discover and update them. All 4 `app/src/main/res/xml/widget_*_info.xml` declare `android:widgetCategory="home_screen|keyguard"` to appear on both home screen and lock screen/hub pickers.
- **Pipeline**: `WidgetRefreshWorker` + `WidgetSyncCoordinator` -> `WidgetRefreshEngine` -> `WidgetMarketBatchFetcher` + `WidgetDomainLogic` -> `WidgetSnapshotStore`.
- **Visuals**: `WidgetTheme`, `WidgetCommonComponents`, `SparklineBitmapRenderer`, `WidgetCoinIconCache`; preview XML colors live in `app/src/main/res/values/colors_widget_preview.xml` and `values-night/colors_widget_preview.xml` (synced to Lime + Gold + original `#E04838` red).

## Hardened WebView (`WebViewScreen.kt` & `WebViewUrlValidator`)

- Blocks unsafe schemes (`javascript:`, `file://`, `content://`, `data:`, `intent://`, cleartext HTTP), sets `allowFileAccess = false`, `MIXED_CONTENT_NEVER_ALLOW`, enables Safe Browsing, recovers from renderer crashes, and provides `WebViewShareSheet`.

## Verified Repository Gotchas (Avoid Repeating These!)

1. **Missing Extended Icons**: `material-icons-extended` is NOT in `:app` or `:core:dsm` (e.g., `Icons.Filled.Bolt` fails to compile). Use `material-icons-core` (`Star`, `Search`, `Add`, `Close`, `Favorite`, `Check`, `KeyboardArrowDown`, `Refresh`) or `:core:dsm` vector drawables.
2. **Exhaustive `TrendColor`**: `TrendColor` has **4** entries (`NONE`, `UP`, `DOWN`, `FLAT`). Always handle `NONE` in `when` blocks.
3. **`Paint().apply` Shadowing**: Never name a local variable `val strokeWidth` before `Paint().apply { strokeWidth = ... }` — Kotlin shadows `Paint.strokeWidth` and fails with `'val' cannot be reassigned`. Use `val haloStrokePx` and `this.strokeWidth = haloStrokePx`.
4. **No `BlurMaskFilter` Allocation Per Frame**: Cache `Paint` + `BlurMaskFilter` via `remember(blurPx)` outside `Canvas { ... }`.
5. **Portuguese Resource Folder**: Always edit `values-pt/strings.xml`, **never** `values-pt-rBR/`.
6. **No `local.properties` / No `adb`**: Container uses `ANDROID_SDK_ROOT` and has no emulator/ADB; verify via `./gradlew` unit tests and compilation only.
7. **Glance Widget Receiver Export**: Never set `android:exported="false"` on `GlanceAppWidgetReceiver` entries in `AndroidManifest.xml` — launchers/Android 17 widget pickers hide or fail to communicate with non-exported widget receivers.

## See Also

- [17-Module Architecture Knowledge](./architecture-modules.md)
- [Android Code Review Checklist](../checklists/android-code-review.md)
