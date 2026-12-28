---
id: rule-inputs-simbot
title: Minimal Configuration, Free Numeric Inputs, and SimBot Operational Rules
kind: rule
domain: simbot
modules: [":feature:simbot", ":feature:portfolio", ":feature:coins", ":app"]
scope_paths: ["feature/simbot/**", "app/src/main/java/**/simbot/**", "docs/simbot-calibration-log.md"]
keywords: [inputs, placeholder, equity, simbot, profile, conservative, moderate, advanced, keep_screen_on, on_stop, calibration, report]
triggers: ["editing amount/equity input fields", "modifying SimBot setup, lifecycle, or analyzing a SimBot report JSON"]
summary: Enforces empty numeric inputs with placeholders, profile-driven SimBot defaults without extra knobs, automatic screen-on/auto-pause, and mandatory calibration log checks.
last_verified: 2026-12-28
source_of_truth: ["docs/simbot-calibration-log.md", "feature/simbot/src/main/java/br/com/terras/app/simbot/domain/SimBotModels.kt"]
related_ids: ["know-simbot", "wf-simbot-report", "rule-charts-overlays", "chk-simbot-compliance"]
---

# Minimal Configuration, Free Numeric Inputs, and SimBot Operational Rules

Read this rule before changing user numeric inputs, SimBot configuration flows, or SimBot report analysis.

## Free Inputs & Minimal Configuration

- **Never pre-fill numeric values** in user amount, price, or equity fields: initialize as `""` with a localized `placeholder` only, and keep the confirm/start button disabled until a valid number `> 0` is entered.
- Do **not** expose extra toggles, sliders, or granular knobs when defaults should be derived from the selected `SimBotRiskProfile` (`CONSERVATIVE`, `MODERATE`, `ADVANCED`).
- Never add a manual "keep screen on" toggle: active simulation behavior is automatic (`FLAG_KEEP_SCREEN_ON` while active, and auto-pause lifecycle handling on `ON_STOP` unless foreground service continuity governs it).

## Mandatory SimBot Calibration Log Protocol

- **Before analyzing any new SimBot report JSON**, ALWAYS read `docs/simbot-calibration-log.md` in full first.
- Compare every new report side-by-side against previous baseline(s) using the standardized breakdowns:
  - Instant (`< 1s`) vs delayed (`>= 1s`) fills
  - `|score|` at exact profile floor vs above floor
  - Breakdown by coin, direction (`LONG`/`SHORT`), and close reason (`SL_FULL`, `DEFENSIVE_BE`, `PRE_TP1_PROFIT_LOCK`, `TP1_BE`, `TP1_TRAILING`, `TP2`, `EMERGENCY_CLOSE`)
  - Realized R:R (`avgWin / |avgLoss|`), `MFE >= 0.90%` reversals, post-stop bursts, `OCO_FAILED` events, and `hadAppPause`
- Record which calibration items (`M0`–`M15`, ...) were active, append every new report with deltas to `docs/simbot-calibration-log.md`, and mark improvement checkboxes `[x]` **only after code implementation**.

## See Also

- [SimBot Cross-Layer Rules and Confluence Compliance Audit](../checklists/simbot-rules-compliance.md)
- [SimBot Domain and Lifecycle Knowledge](../knowledge/simbot-domain-lifecycle.md)
- [Analyze SimBot Report Workflow](../workflows/analyze-simbot-report.md)
