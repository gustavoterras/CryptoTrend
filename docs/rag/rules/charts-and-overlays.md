---
id: rule-charts-overlays
title: Clean Chart Area and Trading Overlay Rules
kind: rule
domain: charts
modules: [":feature:coins", ":feature:simbot", ":core:dsm"]
scope_paths: ["feature/coins/src/main/java/**/detail/presentation/**", "feature/simbot/src/main/java/**/SimBotChartOverlay.kt", "core/dsm/src/main/java/**/SparklineChartView.kt", "core/dsm/src/main/java/**/AllocationDonutChart.kt"]
keywords: [chart, overlay, armed, open, tp1, tp2, sl, y-axis, bounds, candle, linechart, sparkline, donut, canvas, glow]
triggers: ["editing coin price charts, indicators, or SimBot chart overlays", "drawing Canvas glows or chart markers"]
summary: Protects clean chart chrome, strict ARMED vs OPEN overlay visibility (SL/TP1/TP2), Y-axis bound stability, and zero-allocation Canvas rendering.
last_verified: 2026-12-21
source_of_truth: ["feature/coins/src/main/java/br/com/terras/app/coins/detail/presentation/LineChartCompose.kt", "feature/simbot/src/main/java/br/com/terras/app/simbot/presentation/SimBotChartOverlay.kt"]
related_ids: ["know-charts-indicators", "know-simbot", "rule-ui-flat-theme"]
---

# Clean Chart Area and Trading Overlay Rules

Read this rule before modifying `LineChartCompose`, `BarChartCompose`, `SimBotChartOverlay`, `ChartLiquidityWallsRenderer`, `SparklineChartView`, or `AllocationDonutChart`.

## Mandatory Chart & Overlay Invariants

- **Do NOT add extra boxes, toggle bars, or marker footers below the coin price chart.** Keep the chart canvas clean and unobstructed.
- For simulated/trading overlays drawn on top of the chart (`SimBotChartOverlay`):
  - While an order is **`ARMED`** (not yet filled), render **only** the entry line and entry tag (`LONG` / `SHORT`).
  - Render **`SL`**, **`TP1`**, and **`TP2`** lines/tags **only after** the entry is filled (`status.isPositionOpen`).
  - Hide **`TP1`** as soon as `tp1Hit == true`.
  - **Never expand the chart Y-axis bounds** with unexecuted `SL` or `TP` levels.

## Canvas Performance & Visual Fidelity

- Always read dimensions from `DrawScope.size` (`size.width`, `size.height`), never external screen-size state.
- For neon glow effects:
  - In `AllocationDonutChart`, reuse a remembered `android.graphics.Paint` + `BlurMaskFilter` (keyed on density-derived `blurPx`) rather than allocating inside `Canvas { ... }`.
  - In `LineChartCompose` and `SparklineChartView`, draw a wider low-alpha under-stroke (`6.dp` line / `4.6.dp` sparkline) beneath the primary stroke.
- Never shadow `Paint.strokeWidth` inside `Paint().apply { ... }` with a local `val strokeWidth` — use an explicit name such as `haloStrokePx` or `this.strokeWidth`.

## See Also

- [Charts, Technical Indicators, and Overlays Knowledge](../knowledge/charts-indicators-overlays.md)
- [SimBot Domain and Lifecycle](../knowledge/simbot-domain-lifecycle.md)
