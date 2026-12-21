---
id: know-simbot
title: SimBot Simulated Trading Engine, Risk Profiles, Lifecycle, and Calibration
kind: knowledge
domain: simbot
modules: [":feature:simbot", ":app", ":data:market", ":feature:portfolio", ":feature:coins"]
keywords: [simbot, trading, bot, conservative, moderate, advanced, profile, engine, foreground, service, notification, calibration, report, mfe, mae, tp1, tp2, sl, trailing]
triggers: ["editing SimBotEngine, SimBotModels, SimBotForegroundService, SimBotPortfolioContent, or analyzing SimBot reports"]
summary: Summarizes SimBot's isolated Room DB, risk profile matrix (CONSERVATIVE/MODERATE/ADVANCED), execution & profit-lock rules, ForegroundService live chip, and calibration log link.
last_verified: 2026-12-21
source_of_truth: ["feature/simbot/src/main/java/br/com/terras/app/simbot/domain/SimBotModels.kt", "feature/simbot/src/main/java/br/com/terras/app/simbot/domain/SimBotEngine.kt", "app/src/main/java/br/com/terras/app/cryptotrend/simbot/SimBotForegroundService.kt", "docs/simbot-calibration-log.md"]
related_ids: ["rule-inputs-simbot", "rule-charts-overlays", "wf-simbot-report", "know-onchain-whales"]
---

# SimBot Simulated Trading Engine, Risk Profiles, Lifecycle, and Calibration

Use this reference when maintaining SimBot domain logic, UI, foreground execution, or calibration workflows.

## Architecture & Isolation

- **Module**: `:feature:simbot` owns its own isolated `SimBotDatabase` (`SimBotDao`, `SimBotEntities`, `SimBotRepository`) so simulated trades never pollute real portfolio Room tables.
- **UI Hosting**: Mounted inside `PortfolioScreen` via the compact centered User/Bot switcher in `StickyHeaderView` (`SimBotPortfolioContent`, `SimBotPortfolioTabs`, `SimBotActivationSheet`, `SimBotTopBarButton`). Empty state uses `simbot_empty_robot.json` with Gold (`inversePrimary`) accents.
- **Chart Integration**: `SimBotChartOverlay` draws live simulated orders over `LineChartCompose` / `BarChartCompose` strictly obeying `rule-charts-overlays` (`ARMED` shows entry only; `SL`/`TP1`/`TP2` only when `isPositionOpen`; hide `TP1` once `tp1Hit == true`).

## Risk Profile Matrix (`SimBotProfileMatrix` in `SimBotModels.kt`)

Defaults: `SIM_BOT_DEFAULT_FEE_RATE = 0.001` (0.10%/side), `SIM_BOT_MAX_MONITORED_COINS = 5`, `minStopDistancePct = 0.60%`, `moveStopToBreakEvenAfterTp1 = true`.

| Parameter | `CONSERVATIVE` | `MODERATE` | `ADVANCED` |
| :--- | :---: | :---: | :---: |
| Risk / trade | `0.5%` | `1.0%` | `2.0%` |
| `minScore` / `minRiskReward` | `45` / `1.6` | `30` / `1.4` | `30` / `1.3` |
| `TP1` / `TP2` split | `60%` / `40%` | `50%` / `50%` | `40%` / `60%` |
| Max concurrent / per coin | `2` / `1` | `3` / `2` | `5` / `3` |
| Max exposure | `25%` | `35%` | `50%` |
| `allowBreakout` / `allowConditional` | `false` / `false` | `true` / `false` | `true` / `false` |
| Order expiration | `4h` | `2h` | `20m` |
| Cooldown / Post-SL cooldown | `15m` / `30m` | `8m` / `20m` | `3m` / `15m` |
| Profit-lock MFE / Trailing MFE | `0.75%` / `1.10%` | `0.80%` / `1.15%` | `0.80%` / `1.15%` |

## Session Lifecycle & Background Continuity

- `SimBotSessionManager` + `SimBotMarketCoordinator` subscribe to `MarketStreamHub` (pure `15m` candles + real-time ticks) and persist tracked coins in `SimBotTrackedCoinsStore`.
- `SimBotForegroundService` (`:app`) keeps monitoring alive in background with a Live Update status chip (rotating every `6s`, Gold accent `#FFD028`, promoted ongoing extras, and one-tap Pause / Open App actions).
- Calibration reports are built by `SimCalibrationReportBuilder` and displayed/exported in `SimCalibrationReportScreen` (`Screen.SimBotReport`).

## Historical Calibration Log

- All run baselines, M0/M1... calibration items, and deltas live separately in `docs/simbot-calibration-log.md`. Always follow `wf-simbot-report` before evaluating any new JSON report.

## See Also

- [Minimal Inputs and SimBot Rules](../rules/inputs-and-simbot-controls.md)
- [Analyze SimBot Report Workflow](../workflows/analyze-simbot-report.md)
