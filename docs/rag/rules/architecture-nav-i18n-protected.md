---
id: rule-arch-nav-i18n
title: Module Boundaries, Navigation, Localization, and Protected Files
kind: rule
domain: architecture
modules: [":app", ":core:dsm", ":core:navigation", ":core:network", ":core:database", ":core:common", ":data:coingecko", ":data:coinbase", ":data:rssfeeds", ":data:onchain", ":data:market", ":feature:favorites", ":feature:feeds", ":feature:coins", ":feature:search", ":feature:portfolio", ":feature:simbot"]
scope_paths: ["settings.gradle.kts", "gradle/**", "app/**", "core/**", "data/**", "feature/**"]
keywords: [modules, architecture, navigation, screen, portfolio, i18n, strings, values-pt, keystore, signing, metadata, gradle, icons]
triggers: ["adding modules, routes, or strings", "touching build.gradle.kts, NavigationGraph, or metadata.json"]
summary: Defines strict 17-module dependency boundaries, Screen.Portfolio data-object rule, EN/PT string parity in values-pt/, and protected build/signing files.
last_verified: 2026-12-21
source_of_truth: ["settings.gradle.kts", "core/navigation/src/main/java/br/com/terras/app/navigation/ScreenRouter.kt"]
related_ids: ["know-architecture-modules", "chk-strings-colors", "chk-build-tests"]
---

# Module Boundaries, Navigation, Localization, and Protected Files

Read this rule before changing Gradle dependencies, navigation routes, string resources, or build configuration.

## Architecture & Navigation

- Respect the 17-module boundaries (`:app`, `:core:*`, `:data:*`, `:feature:*`) and **never introduce circular dependencies**.
- Reuse existing screens with a compact mode switcher instead of duplicating screens (e.g., `PortfolioScreen` uses `StickyHeaderView`'s `centerContent` for the User/Bot icon toggle).
- Keep `Screen.Portfolio` as a `@Serializable data object` so bottom-nav `hasRoute` and `saveState`/`restoreState` remain intact; pass transient tab intents via state flags in `NavigationGraph` (e.g., `pendingPortfolioSimulatedTab`).
- Whenever custom state-switching is used for secondary/sub-screens instead of `NavHost`, attach `BackHandler` to pop back cleanly.

## Localization & Icons

- Keep all shared user-facing strings in `:core:dsm` with **100% EN/PT key parity**:
  - English: `core/dsm/src/main/res/values/strings.xml`
  - Portuguese: `core/dsm/src/main/res/values-pt/strings.xml` (**never** create or use `values-pt-rBR/`).
- Debug catalog strings live in `app/src/debug/res/values/strings.xml` and `app/src/debug/res/values-pt/strings.xml`.
- Only use icons from `material-icons-core` or custom vector drawables in `:core:dsm` — `material-icons-extended` (e.g., `Icons.Filled.Bolt`) is NOT a dependency.

## Protected Files, Build & Verification

- **NEVER modify** `debug.keystore`, `debug.keystore.base64`, `signingConfigs`, or `signingConfig` assignments in `buildTypes`.
- **NEVER change** pinned AGP (`8.4.1`), Kotlin (`2.0.0`), KSP (`2.0.0-1.0.21`), or SDK (`minSdk = 26`, `compileSdk = 34`, `targetSdk = 34`) versions, and never add product flavors or `local.properties`.
- Keep `metadata.json` `name` strictly synchronized with `app_name` in `strings.xml`, and preserve `MAJOR_CAPABILITY_SERVER_SIDE_GEMINI_API`.
- Always verify code changes with `compile_applet`, and run relevant module unit tests (such as `./gradlew :feature:simbot:testDebugUnitTest`) whenever domain logic changes.

## See Also

- [17-Module Architecture and Navigation Knowledge](../knowledge/architecture-modules.md)
- [Strings, Icons, and Colors Audit Checklist](../checklists/strings-icons-colors-audit.md)
