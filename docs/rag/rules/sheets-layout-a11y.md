---
id: rule-sheets-layout-a11y
title: ModalBottomSheet Insets, Adaptive Layout, and Accessibility Rules
kind: rule
domain: dsm
modules: [":core:dsm", ":feature:coins", ":feature:portfolio", ":feature:simbot", ":feature:favorites", ":feature:feeds", ":feature:search", ":app"]
scope_paths: ["core/dsm/**", "feature/**", "app/src/main/**"]
keywords: [modalbottomsheet, insets, ime, navigationbars, statusbars, 48dp, touch, target, testtag, contentdescription, asMoneyStyle, tabular, 360dp]
triggers: ["adding or editing any ModalBottomSheet", "creating clickable controls, top bars, or numeric displays"]
summary: Mandates edge-to-edge ModalBottomSheet anti-leak modifier order, 48.dp touch targets, 360.dp top-bar width budgets, snake_case testTags, and tabular numerals.
last_verified: 2026-12-21
source_of_truth: ["core/dsm/src/main/java/br/com/terras/app/dsm/ui/theme/Type.kt"]
related_ids: ["rule-ui-flat-theme", "know-dsm-theme-lottie", "chk-android-review"]
---

# ModalBottomSheet Insets, Adaptive Layout, and Accessibility Rules

Read this rule whenever building sheets, top bars, interactive controls, or formatted numbers.

## Mandatory ModalBottomSheet Anti-Leak Contract

Every `ModalBottomSheet` in this edge-to-edge app MUST disable default Material 3 sheet window insets and apply system bar / keyboard insets inside the sheet container:

1. Pass `windowInsets = WindowInsets(0, 0, 0, 0)`.
2. Pass `shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)`.
3. Compute `val statusBarTopPadding = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()` and apply `modifier = Modifier.padding(top = statusBarTopPadding)` on `ModalBottomSheet`.
4. On the root content `Column` inside the sheet, chain modifiers in **this exact order**:
   1. `.fillMaxWidth()`
   2. `.widthIn(max = 600.dp)` and `.align(Alignment.CenterHorizontally)`
   3. `.navigationBarsPadding()` and `.imePadding()` **before** `.verticalScroll(rememberScrollState())`
   4. `.padding(horizontal = 20.dp)` and `.padding(bottom = AppBottomSpacing.BottomActionPadding)`

## Touch Targets, Width Budgets, and Semantics

- Enforce a minimum **`48.dp x 48.dp`** touch target on every interactive control (icons, chips, steppers, pills):
  - Never apply `.size(< 48.dp)`, `.width(< 48.dp)`, or `.height(< 48.dp)` to `IconButton` or clickable `Surface` (size the inner `Icon` only).
  - On custom `< 48.dp` clickables, place `Modifier.minimumInteractiveComponentSize()` **before** `.size()` and `.clickable`.
- Verify horizontal width budgets on compact phones (`360.dp`): left/right `48.dp` top-bar actions must never collide with `StickyHeaderView`'s `centerContent`.
- Never use `LocalConfiguration.current` pixel math; prefer `BoxWithConstraints`, `fillMaxWidth()`, and `widthIn(max = 600.dp)`.
- Apply `asMoneyStyle()` (`Space Grotesk` + `fontFeatureSettings = "tnum"`) to all prices, balances, P&L figures, and percentages.
- Attach non-null `contentDescription` on every meaningful `Icon` / `Image`, and unique `snake_case` `Modifier.testTag(...)` on all primary actions.

## See Also

- [Flat Cardless UI and Theme Rules](./ui-flat-and-theme.md)
- [Android Code Review Checklist](../checklists/android-code-review.md)
