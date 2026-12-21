---
id: wf-dsm-component
title: Workflow for Adding or Updating a DSM Component, Theme Token, or Lottie Asset
kind: workflow
domain: dsm
modules: [":core:dsm", ":app"]
keywords: [dsm, component, theme, color, lottie, strings, portuguese, english, catalog, dark, light, glow]
triggers: ["adding a reusable Compose component in :core:dsm", "updating theme palette colors or Lottie animation colors", "adding localized UI strings"]
summary: Step-by-step workflow for creating or modifying :core:dsm UI components, DSMTheme tokens, Lottie JSON animations, and EN/PT string pairs.
last_verified: 2026-12-21
source_of_truth: ["docs/rag/rules/ui-flat-and-theme.md", "core/dsm/src/main/java/br/com/terras/app/dsm/ui/theme/Color.kt", "core/dsm/src/main/java/br/com/terras/app/dsm/ui/component/TrendColor.kt", "core/dsm/src/main/res/values/strings.xml", "core/dsm/src/main/res/values-pt/strings.xml"]
related_ids: ["rule-ui-flat-theme", "rule-sheets-layout-a11y", "know-dsm-theme-lottie", "chk-strings-colors", "chk-android-review"]
---

# Workflow for Adding or Updating a DSM Component, Theme Token, or Lottie Asset

Follow this workflow whenever adding or changing shared UI primitives, colors, or animations in `:core:dsm`.

## Step 1: Check Rules & Existing Primitives First

1. Read [Flat Cardless UI and DSM Theme Rules](../rules/ui-flat-and-theme.md) and [DSM Theme, Palette, and Lottie Reference](../knowledge/dsm-theme-lottie.md).
2. Confirm no existing `:core:dsm` primitive already covers the need (`StickyHeaderView`, `AppTabBar`, `OdometerText`, `SparklineChartView`, `LineChartCompose`, `AllocationDonutChart`, etc.).
3. Do **not** wrap new list items, KPI summaries, or empty states in `Card` or bordered `Surface` boxes.

## Step 2: Implement Component or Theme Changes

- **Colors**: Use `MaterialTheme.colorScheme` tokens (`scrim` for Lime positive, `inversePrimary` for Gold highlight, `error` for original vermilion red negative). Never hardcode hex values inside Composables.
- **Neon Glow**: If adding Canvas glow, allocate `Paint` and `BlurMaskFilter` inside `remember(blurPx)` and attenuate alpha in Light Mode.
- **Typography & Numbers**: Apply `asMoneyStyle()` / tabular numerals for numeric prices, balances, and percentages.
- **Accessibility & Testability**:
  - Guarantee at least `48.dp × 48.dp` interactive touch targets.
  - Provide non-null `contentDescription` on meaningful icons/images.
  - Add `Modifier.testTag("snake_case_name")` on primary interactive controls.
- **ModalBottomSheets**: Follow every inset and modifier-order rule in [Sheets, Layout, and Accessibility Rules](../rules/sheets-layout-a11y.md).

## Step 3: Update Lottie Assets (If Palette Changed)

1. Verify active Lottie JSON files in `core/dsm/src/main/res/raw/` (and `app/src/main/res/raw/` if applicable).
2. Update embedded RGB fill/stroke arrays (`[r, g, b, 1]` in `0..1` normalized floats) to stay consistent with the Lime + Gold palette, preserving original vermilion red for error states.
3. Ensure no unused raw Lottie assets or drawables are left behind.

## Step 4: Sync Bilingual Strings & Verify

1. Add every user-facing string to **both** `core/dsm/src/main/res/values/strings.xml` (EN) and `core/dsm/src/main/res/values-pt/strings.xml` (PT — never `values-pt-rBR/`).
2. Run the [Strings, Icons, and Colors Audit Checklist](../checklists/strings-icons-colors-audit.md) and compile with `compile_applet`.
3. If public DSM primitives, tokens, or active Lottie files changed, update `know-dsm-theme-lottie` and rebuild the RAG index (`wf-reindex-rag`).

## See Also

- [DSM Theme, Palette, and Lottie Reference](../knowledge/dsm-theme-lottie.md)
- [Strings, Icons, and Colors Audit Checklist](../checklists/strings-icons-colors-audit.md)
- [Update and Re-index RAG Workflow](./update-and-reindex-rag.md)
