---
id: wf-simbot-report
title: Workflow for Analyzing a SimBot Calibration Report JSON
kind: workflow
domain: simbot
modules: [":feature:simbot", ":app"]
keywords: [simbot, report, json, calibration, mfe, mae, baseline, comparison, rr, drawdown, instant, delayed, pause]
triggers: ["user pastes or uploads a SimBot calibration report JSON", "evaluating SimBot trading performance or tuning parameters"]
summary: Step-by-step protocol for comparing a new SimBot calibration report JSON against prior baselines in docs/simbot-calibration-log.md before proposing parameter changes.
last_verified: 2026-12-21
source_of_truth: ["docs/rag/rules/inputs-and-simbot-controls.md", "docs/simbot-calibration-log.md", "feature/simbot/src/main/java/br/com/terras/app/simbot/domain/SimBotModels.kt", "feature/simbot/src/main/java/br/com/terras/app/simbot/domain/SimBotEngine.kt"]
related_ids: ["know-simbot", "rule-inputs-simbot", "chk-build-tests"]
---

# Workflow for Analyzing a SimBot Calibration Report JSON

Follow this mandatory sequence whenever the user provides a new SimBot session report JSON for analysis or calibration.

## Step 1: Read the Existing Calibration Log First

1. Always read `/docs/simbot-calibration-log.md` in full before drawing conclusions from the new JSON.
2. Identify the active calibration baseline(s) and confirm which improvement items (`M0`, `M1`, `M2`, ...) were already implemented in code during the reported session.
3. Never mark a calibration item `[x]` unless its code change is actually present and verified in `:feature:simbot`.

## Step 2: Compute Mandatory Side-by-Side Breakdowns

Compare the new report against the previous baseline(s) across all required dimensions:

- **Fill Latency**: Instant fills (`< 1s`) vs delayed fills (`>= 1s`).
- **Score Threshold**: Trades at the `|score|` floor vs trades strictly above the floor.
- **Per-Coin Breakdown**: Win rate, net PnL, and stop frequency per monitored symbol.
- **Direction Split**: `LONG` vs `SHORT` performance and expectancy.
- **Close Reason Distribution**: `STOP_LOSS`, `TAKE_PROFIT_1`, `TAKE_PROFIT_2`, `TRAILING_STOP`, `PROFIT_LOCK`, `EXPIRED`, `MANUAL`, etc.
- **Realized Risk-Reward (R:R)**: Compute `avgWin / |avgLoss|` alongside profit factor and expectancy.
- **Reversal & Runaway Checks**:
  - Count trades with `MFE >= 0.90%` that reversed into a loss or sub-target exit.
  - Detect post-stop burst entries (rapid re-entries right after a stop-out).
  - Flag `hadAppPause` occurrences to distinguish strategy issues from background lifecycle pauses.

## Step 3: Append Results to the Calibration Log

1. Append a dated entry to `/docs/simbot-calibration-log.md` containing the new metrics, active `M#` items, and explicit deltas versus the previous baseline(s).
2. Keep recommendations grounded in `SimBotProfileMatrix` (`CONSERVATIVE`, `MODERATE`, `ADVANCED`) without introducing extra user-facing sliders or toggles (`rule-inputs-simbot`).

## Step 4: Verify Code Changes (If Tuning Was Requested)

- If calibration parameters or `SimBotEngine` rules are updated, run `:feature:simbot:testDebugUnitTest` and `compile_applet` (see [Build and Test Verification Checklist](../checklists/build-and-test-verification.md)).

## See Also

- [SimBot Simulated Trading Engine Reference](../knowledge/simbot-domain-lifecycle.md)
- [Free Inputs and SimBot Control Rules](../rules/inputs-and-simbot-controls.md)
- [Build and Test Verification Checklist](../checklists/build-and-test-verification.md)
