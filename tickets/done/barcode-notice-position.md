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

Reserve two text lines using font metrics so showing and clearing feedback does
not move the keypad. Preserve existing translations and theme behaviour.

CI follow-up approved by the user: the new regression increases the test
inventory from 369 to 370. Remove the hard-coded total from
`verifyTestLaneCoverage`, retaining the requirement that every discovered test
belongs to exactly one execution lane. Do not change lane membership.

## Done when

- Unknown-barcode feedback appears between Code and the keypad and is not clipped.
- Empty and error states keep the code field and keypad in the same positions.
- Automated layout/rendering checks cover compact sizes, English, Spanish and
  Catalan, light/dark themes and supported display scales.
- The existing reset and keypad/keyboard input paths still work without the
  notice receiving focus.

## Shipped

- Moved the existing scan-status row in `JPanelTicket` directly below Code and
  above the keypad. Its fixed two-line reservation now follows font metrics,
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
