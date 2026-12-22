# CryptoTrend — AI Development Entry Point

All mandatory project rules, architecture references, operational workflows, and checklists live in a single, LLM-agnostic English Knowledge Hub under `/docs/rag/` (strictly for development AIs — never bundled into the APK or used by the app's runtime AI).

## Mandatory Rules (`/docs/rag/rules/`)

Read the relevant rule file(s) **before** creating or modifying code:

| Task / Scope | Mandatory Rule File |
| :--- | :--- |
| Any UI screen, component, colors, surfaces, or glow effects | [`docs/rag/rules/ui-flat-and-theme.md`](docs/rag/rules/ui-flat-and-theme.md) |
| Any `ModalBottomSheet`, insets, touch targets, top bars, or typography | [`docs/rag/rules/sheets-layout-a11y.md`](docs/rag/rules/sheets-layout-a11y.md) |
| Price charts, technical indicators, Canvas glows, or trading overlays | [`docs/rag/rules/charts-and-overlays.md`](docs/rag/rules/charts-and-overlays.md) |
| Numeric inputs, SimBot controls/lifecycle, or SimBot report JSON analysis | [`docs/rag/rules/inputs-and-simbot-controls.md`](docs/rag/rules/inputs-and-simbot-controls.md) |
| Any SimBot rule, setup builder, engine, or session orchestrator change | [`docs/rag/checklists/simbot-rules-compliance.md`](docs/rag/checklists/simbot-rules-compliance.md) |
| Modules, Gradle, navigation routes, EN/PT strings, protected files, or build verification | [`docs/rag/rules/architecture-nav-i18n-protected.md`](docs/rag/rules/architecture-nav-i18n-protected.md) |

## Knowledge Hub & Fast Retrieval

1. Open [`docs/rag/INDEX.md`](docs/rag/INDEX.md) for the complete catalog (`rules`, `knowledge`, `workflows`, `checklists`).
2. Or run ranked keyword search before reading files:
   ```bash
   python3 docs/rag/tools/indexer.py search "<topic or symbol>"
   python3 docs/rag/tools/indexer.py search "<topic>" --kind rule --domain dsm
   ```
3. Living SimBot calibration history stays in [`docs/simbot-calibration-log.md`](docs/simbot-calibration-log.md).

## Maintenance Contract

Whenever rules, Gradle modules, palette tokens, or documented domain flows change:
1. Update the authoritative file(s) under `/docs/rag/` (do **not** duplicate detailed rules back into `AGENTS.md`).
2. Rebuild and validate the index (must pass with `0 errors`):
   ```bash
   python3 docs/rag/tools/indexer.py build && python3 docs/rag/tools/indexer.py validate
   ```
