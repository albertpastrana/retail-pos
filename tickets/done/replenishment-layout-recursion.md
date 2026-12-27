# Prevent recursive replenishment filter layout

Captured: 2026-12-27

Related: `tickets/done/customer-order-notification.md`

## Goal

Opening Replenishment / Customer orders must not freeze the Swing event thread,
and the selected status filter must remain visible after opening or resizing.

## Context

- Observed in the local PR #236 preview using dev-pg.properties, PostgreSQL
  already at V67. At task_open_start the event thread throws StackOverflowError.
- The recorded stack repeats statusToggles.doLayout -> scrollRectToVisible ->
  JViewport.validateView -> Container.validateTree -> statusToggles.doLayout.
  This is a layout failure, not evidence of slow SQL.
- The same synchronous scroll call is present on origin/main e0f1dd8b.
  Fix it independently of the WhatsApp feature; no database or unrelated UI edits.
- Existing offscreen tests do not create native peers, so they do not exercise
  Swing's real validation path. Add a displayable-window regression.

## Done when

- A regression reproduces the recursion before the fix and passes afterwards.
- Status filters remain visible through real viewport validation, selection and
  resize in EN/ES/CA, light/dark and supported display scales.
- Formatting and the nearest replenishment UI checks pass; record any limits.
- Open a dedicated PR, and provide a local preview retaining the WhatsApp work.

## Verification

- Before the fix, the new native-peer regression fails on origin/main code with
  StackOverflowError at the first English/light/1x/640px validation, reproducing
  the logged production call cycle without database queries.
- After the fix, it passes EN/ES/CA, both themes, 1/1.25/1.5/2 scales, all six
  selected filters and 640/980/1200/980/640 viewport widths. Native peers are
  created without showing or focusing test windows.
- `spotlessApply`, `spotlessCheck`, `verifyTestLaneCoverage`, all 27
  `*Replenishment*` Derby tests and the fast lane pass.
- The application has been rebuilt and started with the user's dev-pg.properties
  in a local-only `preview/receipt-whatsapp-layout` branch. It combines PR #236
  with this fix, and logs application_ready against the requested development
  PostgreSQL database. No migrations are pending and no database changes were
  made for diagnosis. Physical interaction with the reopened screen remains
  unverified; automated viewport validation is the regression evidence.

## Shipped

The status strip now adjusts the horizontal JViewport position directly, only
when necessary, instead of recursively asking Swing to validate its own view
inside doLayout. Layout, selected-filter visibility and existing offscreen UI
coverage are preserved. Includes a dedicated native-viewport test and test-lane
registration. Implemented independently of the WhatsApp PR, from origin/main
e0f1dd8b; pending PR review, not merged.
