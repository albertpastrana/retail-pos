# Keep unknown barcode feedback beside the code field

Captured: 2026-12-26

Related: `tickets/done/unknown-barcode-notice.md`,
`tickets/done/sales-screen-summary-and-spacing.md`

## Goal

Cashiers see an unknown barcode notice immediately below Code, before the
numeric keypad, including on compact terminals.

## Context

The reported screenshot shows the notice below the keypad, amount readout and
loyalty row, separated from the scan field by a large blank area. Move the
existing inline notice; do not add a dialog or change barcode lookup, pending
barcode recording, input handling or loyalty behaviour.

Reserve at least two text lines using font metrics, allowing additional lines
when the translated EAN-length notice needs them on a platform, so showing and
clearing feedback does not move the keypad. Preserve existing translations and
theme behaviour.

CI follow-up approved by the user: the new regression increases the test
inventory from 369 to 370. Remove the hard-coded total from
`verifyTestLaneCoverage`, retaining the requirement that every discovered test
belongs to exactly one execution lane. Do not change lane membership.

Linux CI exposed a genuine clipping case: the English notice with a 13-digit
barcode needs 51 px (three lines) with Linux Dialog, while two font-metric lines
reserve only 34 px. Reproduced in a headless Linux container. Measure the same
HTML used by the real notice at keypad width with an EAN-length placeholder
instead of assuming all translations and platform fonts fit in two lines.

## Done when

- Unknown-barcode feedback appears between Code and the keypad and is not clipped.
- Empty and error states keep the code field and keypad in the same positions.
- Automated layout/rendering checks cover compact sizes, English, Spanish and
  Catalan, light/dark themes and supported display scales.
- The existing reset and keypad/keyboard input paths still work without the
  notice receiving focus.

## Shipped

- Moved the existing scan-status row in `JPanelTicket` directly below Code and
  above the keypad. Its minimum two-line reservation now follows font metrics,
  with compact padding and top-aligned HTML to avoid clipping the second line.
- Added regression coverage to `SalesCatalogLayoutTest` for both sales and
  ticket-editing panels: English/Spanish/Catalan, light/dark, 100/125/150/200%
  scales, 1024x650 and 1024x780 content areas, short/EAN-length codes, stable
  empty/error/reset geometry, ancestor clipping and wrapped-text paint position.
- Checked the existing reset path, simulated keyboard/scanner digit handling,
  touch-keypad input and non-focus-requesting notice. No lookup or persistence
  logic changed; physical scanner/focus testing was not performed.
- The new regression failed against the original layout before the fix.
  `./gradlew spotlessApply integrationTest --tests
  'com.openbravo.pos.panels.SalesCatalogLayoutTest'` and
  `./gradlew check fastTest` pass (223 fast tests, one pre-existing skip).
- Rendered 48 sales-panel screenshots under
  `build/reports/barcode-notice/`; inspected compact Catalan light and Spanish
  dark examples. These are isolated Swing layout renders, not a live database
  till session. Physical terminal checks were not performed.
- CI follow-up: removed only the fixed inventory total from
  `verifyTestLaneCoverage`; missing and duplicate lane assignments still fail.
  `./gradlew verifyTestLaneCoverage fastTest check` passes. Isolated temporary
  project probes confirm that an additional correctly assigned test is accepted
  (371 methods) and that unassigned and duplicate assignments are both rejected.
- Linux correction: reserve the greater of two font-metric lines and the actual
  translated HTML height for a 14-digit EAN placeholder at keypad width. Reuse
  the real notice formatter for measurement; the row remains stable across
  empty, error and reset states.
- Reproduced the Linux failure in `gradle:9.9.3-jdk21` before the correction.
  The full layout matrix now passes in headless Linux with 6-, 13- and 14-digit
  codes, both panels, all three languages, both themes, all four scales and both
  content sizes. `./gradlew spotlessApply verifyTestLaneCoverage fastTest check`
  and `git diff --check` pass on macOS too.
- Rebased onto `origin/main` at `2d442b77` after integration was blocked by a
  conflict in the test-inventory guard. Preserved main's new tests and resolved
  the guard by retaining unique lane assignment without a fixed count.
  `./gradlew spotlessApply verifyTestLaneCoverage fastTest check` passes after
  the rebase; no unrelated worktree changes are included.
