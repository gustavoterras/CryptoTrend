---
id: chk-strings-colors
title: Strings, Icons, Drawables, and Colors Audit Checklist
kind: checklist
domain: dsm
modules: [":core:dsm", ":app"]
keywords: [strings, xml, portuguese, english, pt, en, colors, icons, drawables, lottie, parity, unused, audit]
triggers: ["adding or removing strings, colors, drawables, or Lottie assets", "auditing localization parity between EN and PT", "cleaning up dead resources"]
summary: Audit checklist guaranteeing 100% EN/PT string parity in :core:dsm, no values-pt-rBR folders, Lime+Gold+Vermilion palette alignment, and zero orphan resources.
last_verified: 2026-12-21
source_of_truth: ["core/dsm/src/main/res/values/strings.xml", "core/dsm/src/main/res/values-pt/strings.xml", "core/dsm/src/main/java/br/com/terras/app/dsm/ui/theme/Color.kt", "app/src/main/res/values/colors.xml"]
related_ids: ["rule-arch-nav-i18n", "rule-ui-flat-theme", "know-dsm-theme-lottie", "wf-dsm-component"]
---

# Strings, Icons, Drawables, and Colors Audit Checklist

Use this checklist whenever modifying strings, colors, vector icons, or Lottie animations.

## Localization & `strings.xml` Parity
- [ ] All user-facing strings live in `:core:dsm` (not scattered inside feature modules), except debug-only catalog strings in `app/src/debug/res/`.
- [ ] Every string key exists in **both** `core/dsm/src/main/res/values/strings.xml` (EN) and `core/dsm/src/main/res/values-pt/strings.xml` (PT).
- [ ] No `values-pt-rBR/` folder exists anywhere in the project.
- [ ] String IDs use descriptive `snake_case` names (never generic names like `text1` or `label2`).
- [ ] Format placeholders (`%s`, `%1$s`, `%d`, `%%`) match identically in both EN and PT translations.
- [ ] Deleted UI features also have their orphaned string keys removed from both EN and PT files.
- [ ] `app_name` in `strings.xml` matches `name` in root `metadata.json` (and is <= 30 chars, no emojis/buzzwords).

## Palette & Color Resources
- [ ] Brand accents align with **Lime + Gold** (`#4BFF7A` / `#FFD028` dark; `#00D65B` / `#F5B700` light) and **original vermilion red** (`#E04838` / `#FF5A52` / `#FF6B63` / `#D93829`).
- [ ] No stray template colors (`purple_*`, `teal_*`) or pinkish coral reds (`#FF4769`, `#E63956`) reintroduced.
- [ ] Splash screen preserves `#0C7D52` (`splash_brand_green`) background with Lime + Gold animated highlights.

## Drawables, Icons & Lottie Assets
- [ ] Custom icons follow `ic_*` naming and have zero unused duplicates across `:app` and `:core:dsm`.
- [ ] Active Lottie animations in `res/raw/` match the current Lime + Gold palette (and original red for error states).
- [ ] No temporary generated images or unused raw animations remain in `src/assets/`, `app/src/main/assets/`, or `res/drawable/`.

## See Also

- [DSM Theme, Palette, and Lottie Reference](../knowledge/dsm-theme-lottie.md)
- [Add or Update a DSM Component Workflow](../workflows/add-dsm-component-or-theme.md)
