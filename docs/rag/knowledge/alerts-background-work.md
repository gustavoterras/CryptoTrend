---
id: know-alerts-work
title: Price Alerts, Confluence Alerts, and WorkManager Background Execution
kind: knowledge
domain: alerts
modules: [":feature:coins", ":core:database", ":app"]
keywords: [alerts, price alert, confluence alert, workmanager, notification, frequency, repeat, evaluator, deeplink, bell, scheduler]
triggers: ["editing PriceAlertsScreenCompose, PriceAlertSheets, PriceAlertWorker, or alert Room entities"]
summary: Explains Price and Confluence alert persistence, frequency rules, periodic WorkManager evaluation, notification deep-links, and top-bar bell animation.
last_verified: 2026-12-21
source_of_truth: ["feature/coins/src/main/java/br/com/terras/app/coins/alerts/PriceAlertsScreenCompose.kt", "feature/coins/src/main/java/br/com/terras/app/coins/alerts/PriceAlertSheets.kt", "app/src/main/java/br/com/terras/app/cryptotrend/alerts/PriceAlertWorker.kt", "app/src/main/java/br/com/terras/app/cryptotrend/alerts/WorkManagerPriceAlertScheduler.kt", "core/database/src/main/java/br/com/terras/app/database/alerts/PriceAlertLocalRepository.kt"]
related_ids: ["know-onchain-whales", "know-dsm-theme-lottie", "rule-sheets-layout-a11y"]
---

# Price Alerts, Confluence Alerts, and WorkManager Background Execution

Use this reference when working on alert creation sheets, the Alert Center screen, or background evaluation workers.

## Alert Types & Persistence (`:core:database`)

- **Price Alerts (`PriceAlertEntity` / `PriceAlertLocalRepository`)**: Trigger when spot price reaches `ABOVE` (`>=`) or `BELOW` (`<=`) `targetPrice` in the active `vsCurrency`, showing live percentage distance during setup.
- **Confluence Alerts (`ConfluenceAlertEntity` / `ConfluenceAlertLocalRepository`)**: Trigger when a coin's confluence score (`-100..+100`) crosses the configured threshold (`ABOVE`/`BELOW`) on the selected horizon (`Short-Term` or `Swing`).
- **Frequencies**: One-time (`repeatEnabled = false`), daily / cooldown interval (`repeatIntervalMinutes >= MIN_REPEAT_MINUTES`), or continuous while in range.

## Background Pipeline (`:app`)

- `WorkManagerPriceAlertScheduler` (bound via `AlertsWorkerModule`) schedules or cancels periodic background work whenever `hasActiveAlerts` changes.
- `PriceAlertWorker` runs periodically (~15 min WorkManager floor), invoking:
  - `PriceAlertEvaluator` for price targets, and
  - `ConfluenceAlertEvaluator` for confluence thresholds.
- `PriceAlertNotificationHelper` posts system notifications with deep-link intents opening the exact `Screen.CoinDetail(id)` chart on tap.

## UI Entry Points (`:feature:coins`)

- Top-bar bell button in `PriceAlertSheets.kt`: plays `alert_bell_active.json` Lottie (dynamically tinted `onSecondaryContainer` + `scrim`) whenever active alerts exist.
- `PriceAlertsScreenCompose` (`Screen.PriceAlerts`): tabbed manager (`All`, `Price`, `Confluence`) with search, enable/pause switches, edit/delete, clear triggered history, and `alerts_empty_bell.json` empty watermark.
- All creation/edit sheets follow `rule-sheets-layout-a11y` (`ModalBottomSheet` anti-leak) and `rule-inputs-simbot` (no pre-filled numeric values).

## See Also

- [ModalBottomSheet, Layout, and Accessibility Rules](../rules/sheets-layout-a11y.md)
- [On-Chain, Order Book, and Confluence Knowledge](./onchain-orderbook-whales.md)
