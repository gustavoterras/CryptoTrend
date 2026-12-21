---
id: rule-ui-flat-theme
title: Flat Cardless UI and DSM Theme Rules
kind: rule
domain: dsm
modules: [":core:dsm", ":app", ":feature:coins", ":feature:portfolio", ":feature:simbot", ":feature:favorites", ":feature:feeds", ":feature:search"]
scope_paths: ["core/dsm/**", "feature/**", "app/src/main/**"]
keywords: [flat, cardless, theme, colors, lime, gold, red, neon, glow, blurmaskfilter, dsmtheme, surface, divider]
triggers: ["building or editing any screen or UI component", "changing colors, surfaces, or glow effects"]
summary: Enforces flat cardless layouts on background with HorizontalDivider rhythm and centralized DSMTheme Lime+Gold tokens with original vermilion red.
last_verified: 2026-12-21
source_of_truth: ["core/dsm/src/main/java/br/com/terras/app/dsm/ui/theme/Color.kt", "core/dsm/src/main/java/br/com/terras/app/dsm/ui/component/TrendColor.kt"]
related_ids: ["know-dsm-theme-lottie", "rule-sheets-layout-a11y", "wf-dsm-component"]
---

# Flat Cardless UI and DSM Theme Rules

Read this rule before creating or modifying any Jetpack Compose UI in production modules.

## Mandatory Invariants

- **Do NOT use cards or bordered containers** (`Card`, `OutlinedCard`, or `Surface` with `BorderStroke` / rounded box fills) for list rows, KPI blocks, empty states, report sections, or read-only summaries.
- Render content **directly on `MaterialTheme.colorScheme.background`** (or the sheet background inside `ModalBottomSheet`).
- Separate sections and rows strictly with spacing, typography hierarchy, and `HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)`.
- Match the canonical visual rhythm of `PortfolioScreen`: unboxed summary header (`OdometerText` + inline metric rows) -> `HorizontalDivider` -> `AppTabBar` -> flat clickable rows separated by `HorizontalDivider`.
- Reserve `Surface` exclusively for genuinely floating chrome: compact pills overlaid on a chart canvas, modal dialogs, or the compact top-bar User/Bot mode switcher.
- Keep experimental Liquid Glass surfaces strictly inside the debug DSM catalog (`app/src/debug/**`) and floating bottom-nav/FAB droplets (`LiquidGlassEffect.kt`) — never turn production screens into glass cards unless explicitly requested.

## Color & Glow Tokens

- **Never hardcode hex colors inside Composables** when a `MaterialTheme.colorScheme` token exists.
- Current active brand accents are **Lime + Gold** with the **original vermilion red** (do NOT re-introduce pinkish coral `#FF4769` / `#E63956`):
  - Positive / Bullish (`scrim`): Dark `#4BFF7A` | Light `#00D65B` (strong `secondary`: `#16C954` / `#00AD47`).
  - Highlight / Gold (`inversePrimary`): Dark `#FFD028` | Light `#F5B700`.
  - Negative / Bearish (`error`): `#E04838` (chart down `#FF5A52` dark / `#E04838` light; down text/flash `#FF6B63` dark / `#D93829` light).
- When adding neon glow to Canvas visuals, cache `Paint` and `BlurMaskFilter` via `remember(blurPx)` (never allocate inside draw loops) and lower alpha in Light Mode.

## See Also

- [DSM Theme, Palette, and Lottie Reference](../knowledge/dsm-theme-lottie.md)
- [Sheets, Layout, and Accessibility Rules](./sheets-layout-a11y.md)
- [Add or Update a DSM Component Workflow](../workflows/add-dsm-component-or-theme.md)
