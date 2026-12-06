# Seller function-key spacing

Captured: 2026-12-06

Related: `tickets/done/till-sales-screen-buttons.md`

## Goal

Group the sales-screen seller buttons like a physical keyboard's function keys:
F1–F4, F5–F8, and F9.

## Context

The user confirmed spacing only. Keep the existing avatars, labels, selection,
focus handling, seller order, and F1–F9 bindings. Add a scaled space-4 (16 logical
pixels) separator before F5 and F9, only when those sellers exist. These fixed
gaps intentionally mirror the keyboard groups within the existing FlowLayout.
Work in the isolated `ui/seller-function-key-spacing` worktree from origin/main.

## Done when

- The sales row has wider gaps before F5 and F9, without trailing separators.
- Clicking sellers and using F1–F9 still selects the correct seller while the
  barcode field keeps focus.
- The row remains usable at supported window sizes and display scales in
  English, Spanish, and Catalan.
- Formatting and compilation pass; the user confirms the visual result.

## Verification

- Implemented the two conditional scaled separators in
  `src-pos/com/openbravo/pos/sales/shared/JTicketsBagShared.java`.
- Passed `./gradlew spotlessApply` and `./gradlew compileJava spotlessCheck`.
  Compilation reports existing deprecated API warnings.
- Manual sales-screen checks (clicks, F1–F9, scanner focus, resize, locales,
  display scales) and user visual confirmation remain pending. No application
  was launched or database accessed for this change.
## Parked

Implementation and automated checks are complete. Manual visual validation is
not active in this session, so this ticket is parked in backlog rather than
todo (not started), in-progress (actively implementing), or done. Resume it
when the sales-screen checks and user visual confirmation can be performed.
