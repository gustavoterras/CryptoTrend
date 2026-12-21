---
id: know-dsm-theme-lottie
title: Design System (DSM), Active Lime+Gold Palette, Glows, and Lottie Assets
kind: knowledge
domain: dsm
modules: [":core:dsm", ":app"]
keywords: [dsm, theme, color, lime, gold, red, vermilion, trendcolor, typography, space grotesk, avenir, lottie, splash, catalog, liquid glass, blurmaskfilter]
triggers: ["working with DSMTheme tokens, TrendColor, typography, or Lottie animations", "inspecting or updating the debug DSM catalog"]
summary: Documents the live Lime+Gold palette with original vermilion red, TrendColor semantics, Avenir Next + Space Grotesk typography, neon glow patterns, and all 8 active Lottie raw assets.
last_verified: 2026-12-21
source_of_truth: ["core/dsm/src/main/java/br/com/terras/app/dsm/ui/theme/Color.kt", "core/dsm/src/main/java/br/com/terras/app/dsm/ui/theme/Theme.kt", "core/dsm/src/main/java/br/com/terras/app/dsm/ui/theme/Type.kt", "core/dsm/src/main/java/br/com/terras/app/dsm/ui/component/TrendColor.kt", "app/src/main/java/br/com/terras/app/cryptotrend/splash/SplashScreen.kt"]
related_ids: ["rule-ui-flat-theme", "rule-sheets-layout-a11y", "wf-dsm-component", "chk-strings-colors"]
---

# Design System (DSM), Active Lime+Gold Palette, Glows, and Lottie Assets

Use this reference for exact theme tokens, typography, glow recipes, and Lottie asset mappings in `:core:dsm` and `:app`.

## Active Color Scheme (`DSMTheme` — Lime + Gold + Original Red)

| Semantic Role (`colorScheme`) | Dark Mode | Light Mode | Primary Usage |
| :--- | :---: | :---: | :--- |
| `background` | `#12161A` | `#FFFFFF` | Main screen & sheet canvas (flat/cardless) |
| `primary` | `#1A2026` | `#F3F6FA` | Elevated chrome, floating pills, containers |
| `tertiary` | `#232A32` | `#E6ECF4` | Chips, inputs, secondary pill backgrounds |
| `surface` (primary text) | `#F8FAFC` | `#111827` | Headings, primary values, active icons |
| `onSurfaceVariant` | `#94A3B8` | `#4B5563` | Subtitles, metadata, inactive labels |
| `outlineVariant` | `#222930` | `#DCE4EE` | `1.dp` `HorizontalDivider` & hairline borders |
| `scrim` (Lime live/bullish) | `#4BFF7A` | `#00D65B` | Positive sparklines, live badge, bids, up flashes |
| `secondary` (Lime strong) | `#16C954` | `#00AD47` | Solid bullish fills & strong accents |
| `surfaceTint` | `#3AF26C` | `#00C853` | Active tabs, links, secondary CTAs |
| `secondaryContainer` / `on` | `#103A1E` / `#66FF8E` | `#D4FFE2` / `#006128` | Bullish badges & chips |
| `inversePrimary` (Gold) | `#FFD028` | `#F5B700` | Highlights, SimBot accent, favorites, fast MA |
| `error` (Original Red) | `#E04838` | `#E04838` | Bearish/error accents (never use coral pink `#FF4769`/`#E63956`) |

### `TrendColor` Enum (`NONE`, `UP`, `DOWN`, `FLAT`)

- Always handle **all 4 branches** in `when` expressions (missing `NONE` breaks compilation).
- `UP`: fill `#103A1E`/`#D4FFE2`, onColor `#66FF8E`/`#006128`, text `#4BFF7A`/`#00A846`.
- `DOWN`: fill `#281214`/`#FFF0EE`, onColor `#FF8F88`/`#C02D22`, text `#FF6B63`/`#D93829`.

### Chart & Allocation Palettes

- `AllocationDonutChart`: Dark `[#4BFF7A, #FFD028, #38BDF8, #A78BFA, #FF5A52, #94A3B8]`; Light `[#00C853, #F5B700, #0284C7, #7C3AED, #E04838, #64748B]`.
- Donut neon halo uses remembered `Paint` + `BlurMaskFilter(8.dp)` (`0.72f`/`0.40f` alpha when selected, `0.42f`/`0.22f` unselected).
- `SparklineChartView` and `LineChartCompose` add a soft wider under-stroke (`4.6.dp` / `6.dp`) beneath the main stroke.

## Typography & CompositionLocals

- **Display/UI**: `Avenir Next` (`avenirNextFontFamily`).
- **Numeric/Money**: `Space Grotesk` via `TextStyle.asMoneyStyle()` (`fontFeatureSettings = "tnum"`).
- **Locals**: `LocalIsDarkTheme` (use this instead of `isSystemInDarkTheme()` so user/catalog theme toggles apply cleanly) and `LocalActiveQuoteCurrency`.

## Active Lottie Raw Assets (`core/dsm/src/main/res/raw/`)

All 8 raw Lottie JSONs have embedded fallback colors aligned with **Lime + Gold** (and original red for error), while Compose callers also bind `rememberLottieDynamicProperties` to `DSMTheme` tokens:

| File | Primary Caller(s) | Dynamic Property KeyPaths |
| :--- | :--- | :--- |
| `menu_chart_hamburger.json` | `StickyHeaderView` | `ChartBarFill` (`surface`), `TrendLineStroke` (`scrim`) |
| `crypto_refresh_animation.json` | `PullToRefreshWrapper` | `BarColor` (`scrim`) |
| `alert_bell_active.json` | `PriceAlertSheets` (top bar) | `BellFill` (`onSecondaryContainer`), `WaveStroke` (`scrim`) |
| `alerts_empty_bell.json` | `PriceAlertsScreenCompose` | `AlertBase*`/`AlertSoftFill` (`onSurfaceVariant`), `AlertAccent*` (`scrim`) |
| `portfolio_empty_yield.json` | `PortfolioScreen` | `YieldBase*`/`YieldSoftFill` (`onSurfaceVariant`), `YieldAccent*` (`scrim`) |
| `favorites_empty_avatar.json` | `FavoritesActivityCompose` | `Avatar*` (`onSurfaceVariant`), `Accent*` (`scrim`) |
| `simbot_empty_robot.json` | `SimBotPortfolioContent` | `BotBase*`/`BotSoftFill` (`onSurfaceVariant`), `BotAccent*` (`inversePrimary` Gold) |
| `error_avatar_animation.json` | Coins, Detail, RWA, Feeds errors | `Error*` / `AlertAccent*` (`error`) |

- Note: `SplashScreen.kt` renders pure Compose/Canvas (zero Lottie file) using `#0C7D52` brand background for zero-seam OS splash handoff with `#4BFF7A` / `#FFD028` neon accents.

## Debug DSM Catalog & Liquid Glass

- Debug catalog (`app/src/debug/**`) hosts `DsmCatalogScreen`, `DsmCatalogNeonPaletteLab` (defaults to `CURRENT`, live override off), and `DsmCatalogLiquidGlassSection` (native glass component showcase over 5 procedural neon-contrast backdrops — zero static wallpaper JPGs).
- Production floating chrome (`FloatBottomNavigation`, `AnimatedSearchButton`, `AnimatedAddFab`) uses `LiquidGlassEffect.kt` droplets, while screen content stays flat/cardless.

## See Also

- [Flat Cardless UI and Theme Rules](../rules/ui-flat-and-theme.md)
- [Add or Update a DSM Component Workflow](../workflows/add-dsm-component-or-theme.md)
