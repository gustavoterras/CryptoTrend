# CryptoTrend — Project & UI Instructions

Follow these rules on every feature, screen, or refactor in this repository.

## 1. Flat, Cardless UI (Mandatory)
- **Do NOT use cards or bordered boxes** (`Card`, `OutlinedCard`, or `Surface` with `BorderStroke`/rounded container background) for list items, KPI blocks, empty states, report sections, or read-only summaries.
- Render content **directly on `MaterialTheme.colorScheme.background`** (or the sheet background for `ModalBottomSheet`).
- Separate sections and list rows strictly using spacing, typography hierarchy, and `HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)`.
- Before creating any new screen or section, match the existing visual rhythm of `PortfolioScreen.kt`:
  - Unboxed summary header (`OdometerText` balance + inline metric rows)
  - `HorizontalDivider`
  - `AppTabBar` for sub-tabs
  - Flat clickable rows with `HorizontalDivider` between items
- Use `Surface` only for genuinely floating/overlay chrome (e.g., compact pills on top of a chart canvas, modal dialogs, or the small top-bar mode switcher).

## 2. Clean Chart Area & Trading Overlay Rules
- Do **not** add extra boxes, toggle bars, or marker footers below the coin price chart.
- For simulated/trading overlays drawn on top of the chart:
  - While an order is `ARMED` (not yet executed), display **only** the entry line and entry label (`LONG`/`SHORT`).
  - Show `SL`, `TP1`, and `TP2` lines/tags **only after** the entry is executed (`status.isPositionOpen`).
  - Hide `TP1` once it has already been hit (`tp1Hit == true`).
  - Do not expand the chart Y-axis bounds with unexecuted `SL`/`TP` levels.

## 3. Minimal Configuration & Free Inputs
- **No pre-filled numeric values** in user amount/equity fields: start empty (`""`) with a localized `placeholder`/hint only, and keep the confirm/start button disabled until a valid value `> 0` is typed.
- Do not expose extra toggles, sliders, or granular knobs when the bot/system should decide defaults from a simple risk profile (`CONSERVATIVE`, `MODERATE`, `ADVANCED`).
- Never add a manual "keep screen on" toggle when behavior is automatic (active bot keeps screen on via `FLAG_KEEP_SCREEN_ON` and auto-pauses on `ON_STOP`).

## 4. Reuse Screens & Safe Navigation
- Reuse existing screens with a compact mode switcher rather than duplicating screens (e.g., `PortfolioScreen` uses `StickyHeaderView`'s `centerContent` slot for the small centered User/Bot icon toggle).
- Keep `Screen.Portfolio` as a `data object` so bottom-nav `hasRoute` and `saveState`/`restoreState` remain intact. Pass transient tab intents via state flags in `NavigationGraph`.
- Verify horizontal width budgets on compact phones (`360.dp`): ensure `48.dp` icons on left/right never overlap centered top-bar controls.

## 5. Multi-Module, Theme & Accessibility Standards
- Respect module boundaries (`:core:dsm`, `:core:navigation`, `:feature:coins`, `:feature:portfolio`, `:feature:simbot`, `:app`). Do not introduce circular dependencies.
- Keep all user-facing strings in `:core:dsm` in both:
  - `core/dsm/src/main/res/values/strings.xml` (EN)
  - `core/dsm/src/main/res/values-pt/strings.xml` (PT — do **not** use `values-pt-rBR/`).
- Never hardcode hex colors inside Composables; always use `MaterialTheme.colorScheme` tokens (`DSMTheme`).
- Use `asMoneyStyle()` / tabular numerals for prices, balances, and percentages.
- Reserve at least `48.dp × 48.dp` touch targets on all interactive elements, provide `contentDescription` for meaningful icons/images, and add `snake_case` `testTag`s on primary actions.

## 6. Verification & Protected Files
- Never modify `debug.keystore`, `debug.keystore.base64`, `signingConfigs`, or pinned Kotlin/AGP/SDK versions.
- Do not rename the app in `metadata.json` without updating `app_name` in `strings.xml`.
- Run `compile_applet` after code changes (and module unit tests such as `:feature:simbot:testDebugUnitTest` when domain logic changes).

## 7. ModalBottomSheet Insets & Anti-Leak Rules (Mandatory)
- Every `ModalBottomSheet` in this edge-to-edge app **MUST** explicitly disable default Material 3 sheet window insets and apply system bar/keyboard insets inside the sheet container to prevent transparent gaps or content leaking behind system bars/keyboard:
  - Set `windowInsets = WindowInsets(0, 0, 0, 0)`.
  - Set `shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)`.
  - Compute `val statusBarTopPadding = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()` and pass `modifier = Modifier.padding(top = statusBarTopPadding)` on the `ModalBottomSheet`.
  - On the root content `Column` inside the sheet, apply modifiers **in this order**:
    1. `.fillMaxWidth()`
    2. `.widthIn(max = 600.dp)` and `.align(Alignment.CenterHorizontally)`
    3. `.navigationBarsPadding()` and `.imePadding()` **before** `.verticalScroll(rememberScrollState())` (so the scroll viewport stops cleanly above the gesture bar and keyboard instead of clipping/leaking).
    4. `.padding(horizontal = 20.dp)` and `.padding(bottom = AppBottomSpacing.BottomActionPadding)`.

## 8. SimBot Calibration Log (Mandatory)
- **Before analyzing any new SimBot report JSON**, ALWAYS read `/docs/simbot-calibration-log.md` first using `view_file`.
- Compare the new report side-by-side against the previous baseline(s) using the same breakdowns (instant `<1s` vs delayed `>=1s` fills, `|score|` floor vs above, coin, direction, close reason, realized R:R `avgWin / |avgLoss|`, `MFE >= 0.90%` reversals, post-stop bursts, and `hadAppPause`).
- Track which calibration items (`M0`, `M1`, ...) were active during each run.
- Append every new report and its comparison deltas to `/docs/simbot-calibration-log.md`, and mark improvement items `[x]` only after they are actually implemented in code.
