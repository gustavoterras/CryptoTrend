---
id: chk-android-review
title: Android and Jetpack Compose Code Review Checklist
kind: checklist
domain: quality
modules: [":app", ":core:dsm", ":core:navigation", ":feature:coins", ":feature:portfolio", ":feature:simbot", ":feature:favorites", ":feature:feeds", ":feature:search"]
keywords: [checklist, review, compose, flat, cardless, modalbottomsheet, insets, accessibility, testtag, navigation, backhandler, security, lifecycle]
triggers: ["reviewing Android Kotlin or Compose changes before finishing a task", "verifying UI compliance with project rules"]
summary: Pre-completion review checklist covering flat cardless UI, chart overlays, ModalBottomSheet insets, 48dp touch targets, navigation safety, and module boundaries.
last_verified: 2026-12-21
source_of_truth: ["docs/rag/rules/ui-flat-and-theme.md", "docs/rag/rules/sheets-layout-a11y.md", "core/navigation/src/main/java/br/com/terras/app/navigation/ScreenRouter.kt"]
related_ids: ["rule-ui-flat-theme", "rule-sheets-layout-a11y", "rule-charts-overlays", "rule-arch-nav-i18n", "rule-inputs-simbot", "chk-strings-colors", "chk-build-tests"]
---

# Android and Jetpack Compose Code Review Checklist

Run through these checks before marking any UI or feature implementation complete.

## UI & Visual Rhythm
- [ ] No `Card`, `OutlinedCard`, or bordered `Surface` boxes used for list items, KPI blocks, empty states, or read-only summaries (`rule-ui-flat-theme`).
- [ ] Content renders directly on `MaterialTheme.colorScheme.background` (or sheet background) with `HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)`.
- [ ] No hardcoded hex colors inside Composables; `MaterialTheme.colorScheme` tokens are used exclusively.
- [ ] Numeric prices, balances, and percentages use `asMoneyStyle()` / tabular numerals.
- [ ] Canvas glow paints (`BlurMaskFilter`) are cached with `remember(blurPx)` and softened in Light Mode.

## Charts, Overlays & Inputs
- [ ] No extra boxes, toggle bars, or marker footers added below the coin price chart (`rule-charts-overlays`).
- [ ] Simulated order overlays show entry line only while `ARMED`, reveal `SL`/`TP1`/`TP2` only when `status.isPositionOpen`, hide `TP1` after `tp1Hit == true`, and never expand chart Y-axis bounds with unexecuted `SL`/`TP`.
- [ ] User amount/equity text fields start empty (`""`) with a localized placeholder and disable confirmation until input `> 0` (`rule-inputs-simbot`).
- [ ] No unnecessary toggles, sliders, or manual "keep screen on" switches exposed.

## ModalBottomSheets & Responsive Layout
- [ ] Every `ModalBottomSheet` sets `windowInsets = WindowInsets(0, 0, 0, 0)`, `shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)`, and `modifier = Modifier.padding(top = statusBarTopPadding)`.
- [ ] Root sheet `Column` applies `.fillMaxWidth()`, `.widthIn(max = 600.dp)` + horizontal centering, `.navigationBarsPadding()` + `.imePadding()` **before** `.verticalScroll(rememberScrollState())`, then `.padding(horizontal = 20.dp)` + `.padding(bottom = AppBottomSpacing.BottomActionPadding)`.
- [ ] Top bars tested mentally against `360.dp` width so `48.dp` side icons never collide with centered mode switchers.

## Accessibility, Navigation & Architecture
- [ ] All interactive controls reserve at least `48.dp × 48.dp` touch targets (using `minimumInteractiveComponentSize()` before smaller visual sizes when needed).
- [ ] Meaningful icons/images have non-null `contentDescription`; primary actions have `snake_case` `Modifier.testTag(...)`.
- [ ] `Screen.Portfolio` remains a `data object` (`ScreenRouter.kt`); custom sub-screen state stacks include `BackHandler`.
- [ ] Module boundaries respected with zero circular dependencies; no secrets or API keys hardcoded in Kotlin or Gradle files.
- [ ] Protected files untouched (`debug.keystore*`, `signingConfigs`, pinned Kotlin/AGP/SDK versions).

## See Also

- [Strings, Icons, and Colors Audit Checklist](./strings-icons-colors-audit.md)
- [Build and Test Verification Checklist](./build-and-test-verification.md)
