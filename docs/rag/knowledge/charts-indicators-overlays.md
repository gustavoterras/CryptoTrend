---
id: know-charts-indicators
title: Coin Detail Charts, Technical Indicators, and Trading Overlays
kind: knowledge
domain: charts
modules: [":feature:coins", ":feature:simbot", ":core:database", ":core:dsm"]
keywords: [linechart, barchart, candle, candlestick, ma, ema, boll, bollinger, keltner, kc, fibonacci, fib, vwap, vol, volume, rsi, walls, liquidity, marker, simbot, overlay, glow, indicator]
triggers: ["editing LineChartCompose, BarChartCompose, ChartIndicatorControls, ChartLiquidityWallsRenderer, or ChartTradeMarkerOverlay"]
summary: Documents Line and Candlestick charts, persisted technical indicators (MA/EMA/BOLL/KC/FIB/VWAP/VOL/RSI), portfolio trade markers, liquidity walls, and SimBot overlay rules.
last_verified: 2026-12-28
source_of_truth: ["feature/coins/src/main/java/br/com/terras/app/coins/detail/presentation/LineChartCompose.kt", "feature/coins/src/main/java/br/com/terras/app/coins/detail/presentation/BarChartCompose.kt", "feature/coins/src/main/java/br/com/terras/app/coins/detail/presentation/ChartIndicatorControls.kt", "feature/coins/src/main/java/br/com/terras/app/coins/detail/domain/ChartTechnicalIndicators.kt", "feature/coins/src/main/java/br/com/terras/app/coins/detail/presentation/ChartLiquidityWallsRenderer.kt", "feature/coins/src/main/java/br/com/terras/app/coins/detail/presentation/ChartTradeMarkerOverlay.kt"]
related_ids: ["rule-charts-overlays", "know-simbot", "know-onchain-whales"]
---

# Coin Detail Charts, Technical Indicators, and Trading Overlays

Use this reference before editing any chart renderer, indicator calculator, or overlay in `:feature:coins` detail screens.

## Chart Modes & Timeframes (`DetailActivityCompose`)

- **Header**: Live `HeroPriceDisplay` (`OdometerText` with up `#4BFF7A`/`#00D65B` and down `#FF6B63`/`#E04838` flash), live timestamp, and 24h High/Low/Volume.
- **Renderers**:
  - `LineChartCompose`: Smooth cubic path with vertical gradient fill, `6.dp` neon under-stroke glow (`alpha = 0.28f` dark / `0.14f` light), `2.2.dp` primary stroke, and vertical entry animation.
  - `BarChartCompose`: Candlestick OHLC renderer with dark tooltip card showing Open/High/Low/Close/Variation (`#4BFF7A` up, `#FF6B63` down).
- **Horizons**: `Live`, intraday (`15m`, `1h`, `4h`, `1d`), and extended (`7d`, `30d`, `90d`, `1y`).
- **Up/Down Chart Palette**: Up `#4BFF7A` dark / `#00C853` light; Down `#FF5A52` dark / `#E04838` light.

## Technical Indicators (`ChartTechnicalIndicators.kt` & `ChartIndicatorControls.kt`)

- Supported overlays & sub-panes: **MA**, **EMA**, **BOLL** (Bollinger Bands), **KC** (Keltner Channel), **FIB** (Fibonacci Retracement), **VWAP** (with configurable std-dev `0.5..4.0`), **VOL**, and **RSI**.
- Active toggles and custom parameter profiles persist in Room (`ChartIndicatorActiveStateEntity`, `ChartIndicatorProfileEntity` via `ChartIndicatorLocalRepository`).
- **Indicator Line Palette (`ChartIndicatorPalette`)**:
  - `FAST` & `BOLL_UPPER`: Gold (`#FFD028` dark / `#F5B700` light)
  - `SLOW`: Purple (`#A78BFA` / `#7C3AED`)
  - `BOLL_MIDDLE` & `VWAP`: Sky (`#38BDF8` / `#0284C7`)
  - `BOLL_LOWER`: Rose (`#FB7185` / `#E11D48`)
  - `VWAP_UPPER` / `VWAP_LOWER`: Indigo (`#818CF8` / `#4F46E5`)
  - Volume bars: Lime (`#4BFF7A` / `#00C853`) vs Red (`#FF5A52` / `#E04838`).

## Overlays Drawn on Top of Price Charts

1. **Portfolio Trade Markers (`ChartTradeMarkerOverlay.kt`)**: Plots buy (`#4BFF7A` / `#00A846`) and sell (`#FF5A52` / `#E04838`) triangles with tap callout and inline position insight block (quantity, avg price, realized/total P&L).
2. **Liquidity Walls (`ChartLiquidityWallsRenderer.kt`)**: Renders Order Book bid/ask depth zones (`MIN_WALL_PERCENT = 0.2`, `MAX_WALL_PERCENT = 50.0`, max `5` zones) using Lime bid lines/badges (`#4BFF7A`/`#00C853`) and original Red ask lines/badges (`#FF5A52`/`#E04838`).
3. **SimBot Overlay (`SimBotChartOverlay.kt`)**: Strictly obeys `rule-charts-overlays` — only entry line/tag while `ARMED`; `SL`/`TP1`/`TP2` only when `status.isPositionOpen`; hide `TP1` after `tp1Hit == true`; never expand Y-axis bounds with unexecuted `SL`/`TP`.

## See Also

- [Clean Chart Area and Trading Overlay Rules](../rules/charts-and-overlays.md)
- [On-Chain, Order Book, Liquidity, and Whales Knowledge](./onchain-orderbook-whales.md)
