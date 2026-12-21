---
id: wf-reindex-rag
title: Workflow for Updating Knowledge Docs and Rebuilding the RAG Index
kind: workflow
domain: quality
modules: [":app"]
keywords: [rag, index, indexer, markdown, frontmatter, validate, search, documentation, maintenance, agnostic]
triggers: ["adding a new Gradle module, screen, rule, or architectural change", "editing any document inside docs/rag/", "verifying RAG links and index consistency"]
summary: Procedure for authoring or updating LLM-agnostic docs under docs/rag/ and running docs/rag/tools/indexer.py build and validate.
last_verified: 2026-12-21
source_of_truth: ["AGENTS.md", "settings.gradle.kts", "docs/rag/tools/indexer.py"]
related_ids: ["know-architecture-modules", "rule-arch-nav-i18n", "chk-build-tests"]
---

# Workflow for Updating Knowledge Docs and Rebuilding the RAG Index

Keep the repository's development Knowledge Hub accurate whenever rules, modules, domain models, or architectural patterns change.

## When to Update `/docs/rag/`

Update the relevant document(s) in the same turn/PR whenever you:
- Add, remove, or rename a Gradle module in `settings.gradle.kts`.
- Change a mandatory UI, chart, bottom-sheet, input, or navigation rule under `docs/rag/rules/`.
- Change active palette tokens, Lottie assets, Room schemas, network/cache TTLs, SimBot risk matrix parameters, or background workers.
- Delete deprecated files or resources that were previously referenced in `source_of_truth`.

## Authoring Rules (100% LLM-Agnostic & English)

1. Write all `/docs/rag/**` documents in **clear, concise English** (prefer tables and bullet points; target 60–150 lines per doc).
2. Keep the hub **strictly development-only and vendor-neutral**:
   - Do **not** create tool-specific hidden folders (`.claude/`, `.cursor/`, etc.) or vendor-specific syntax.
   - Do **not** bundle `/docs/rag/` into the Android APK or reference it from runtime Kotlin/Firebase AI Logic code.
3. Include complete YAML frontmatter with:
   - `id` (unique kebab-case), `title`, `kind` (`rule` | `knowledge` | `workflow` | `checklist`), `domain`
   - `modules` (exact Gradle paths from `settings.gradle.kts`)
   - `keywords`, `triggers`, `summary`, `last_verified` (`YYYY-MM-DD`)
   - `source_of_truth` (repo-relative paths to real files) and `related_ids` (existing doc `id`s)
   - `scope_paths` (for `kind: rule` documents)

## Rebuild and Validate Commands

Run both commands from the repository root after any edit to `/docs/rag/`:

```bash
python3 docs/rag/tools/indexer.py build
python3 docs/rag/tools/indexer.py validate
```

Optional sanity check with CLI search:

```bash
python3 docs/rag/tools/indexer.py search "your topic keywords"
```

## Validation Gate

- `indexer.py validate` **MUST exit with code 0 (0 errors)**.
- Never hand-edit `/docs/rag/INDEX.md` or `/docs/rag/index.json` — both are generated artifacts overwritten by `indexer.py build`.

## See Also

- [Architecture and 17-Module Reference](../knowledge/architecture-modules.md)
- [Architecture, Navigation, i18n, and Protected Files Rules](../rules/architecture-nav-i18n-protected.md)
