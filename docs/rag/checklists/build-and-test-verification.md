---
id: chk-build-tests
title: Build, Unit Tests, and RAG Index Verification Checklist
kind: checklist
domain: quality
modules: [":app", ":feature:simbot", ":core:dsm"]
keywords: [build, compile, gradle, test, unit, robolectric, verification, validate, indexer, keystore, clean]
triggers: ["finishing code changes in any module", "verifying compilation, domain unit tests, or RAG index integrity"]
summary: Final verification checklist for Android compilation, targeted JVM/Robolectric unit tests, protected build config checks, and RAG index validation.
last_verified: 2026-12-21
source_of_truth: ["docs/rag/rules/architecture-nav-i18n-protected.md", "app/build.gradle.kts", "settings.gradle.kts", "docs/rag/tools/indexer.py"]
related_ids: ["rule-arch-nav-i18n", "wf-reindex-rag", "wf-simbot-report", "chk-android-review"]
---

# Build, Unit Tests, and RAG Index Verification Checklist

Execute the applicable checks below before completing a task.

## Android Build Verification
- [ ] Run `compile_applet` after code, resource, or Gradle changes and confirm a clean build.
- [ ] Do **not** run `./gradlew clean` unless explicitly requested or strictly necessary.
- [ ] Do **not** run `adb` or instrumented `androidTest` suites (no emulator/ADB exists in the build environment).
- [ ] Confirm `debug.keystore`, `debug.keystore.base64`, `signingConfigs`, `compileSdk`/`targetSdk`/`minSdk`, and pinned Kotlin/AGP versions were **not** modified.
- [ ] Confirm no `local.properties` file was created or edited.

## Targeted Unit & Robolectric Tests
- [ ] When editing `:feature:simbot` domain logic, run `./gradlew :feature:simbot:testDebugUnitTest`.
- [ ] When editing complex domain logic or calculators in other modules, run the relevant module unit tests (e.g., `./gradlew :feature:coins:testDebugUnitTest`, `./gradlew :feature:portfolio:testDebugUnitTest`, `./gradlew :app:testDebugUnitTest`).

## RAG Knowledge Hub Integrity (When `/docs/rag/` or `AGENTS.md` Changed)
- [ ] Run `python3 docs/rag/tools/indexer.py build` to regenerate `/docs/rag/INDEX.md` and `/docs/rag/index.json`.
- [ ] Run `python3 docs/rag/tools/indexer.py validate` and confirm **0 errors** (valid frontmatter, existing modules, valid `related_ids`, valid markdown links, existing `source_of_truth` files).
- [ ] Verify `/docs/rag/` has zero references from Android Kotlin/Gradle source files (development-only boundary preserved).

## See Also

- [Android and Jetpack Compose Code Review Checklist](./android-code-review.md)
- [Update and Re-index RAG Workflow](../workflows/update-and-reindex-rag.md)
