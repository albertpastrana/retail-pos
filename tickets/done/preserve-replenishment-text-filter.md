# Preserve replenishment text search across status changes

Captured: 2026-12-27

Related: `tickets/done/replenishment-active-history.md`

## Goal

Keep the visible text search applied when changing replenishment/customer-order
views or saving a request, including received and delivered requests.

## Context

- Status-tab listeners already pass the current search text.
- Regression tests confirmed queue navigation and form saves reloaded with an
  empty search while leaving the text field populated. Both now pass the current
  field text, matching the existing status-tab and detail-action listeners.
- Preserve the existing reset on screen activation and existing status, supplier,
  date-period, stock, and delivery rules. No layout or translation changes.
- Work from current `origin/main` in an isolated task worktree; unrelated local
  files and existing tickets in progress are outside this task.
- Implementation started in `fix/replenishment-text-filter`.

## Done when

- Changing tabs or queues combines the current text and selected status.
- Saving existing or new requests keeps text, visible results, counters, and the
  export query consistent, including empty results.
- Automated regression checks cover received/delivered states and both request
  types; existing EN/ES/CA light/dark sales/admin UI checks still pass.
- Formatting and focused automated checks pass; untested manual scenarios are
  recorded honestly.

## Verification

- Before the fix, both regression tests failed: the received queue included an
  unrelated customer request and saving replaced the export/displayed search
  with an empty string.
- `./gradlew spotlessApply integrationTest --tests '*Replenishment*' --tests
  '*StockWelcome*'` passes all 34 focused tests.
- Broader `./gradlew check verifyTestLaneCoverage fastTest derbyTest` is not
  green locally: formatting, migration checksums, lane coverage and fast tests
  pass (225 tests, one skipped). Derby reports 173 tests, one failed and one
  skipped before its executor runs out of Java heap space. The reported failure
  is `ReleaseNotesUiTest.keyboardReachesBothActionsAndHistoryAndEscapeClosesIt`,
  outside the changed screen. No unrelated fix is included; CI verification
  remains required.
- Automated coverage checks creation and form saves through ordered, received,
  and delivered states in sales/admin modes for store and customer requests.
  Search text, empty/nonempty results, status counts, and export IDs agree.
- The existing UI matrix plus new queue assertions pass in EN/ES/CA, light/dark,
  and sales/admin modes. Existing layout/scale checks remain green; representative
  CA light sales and ES dark admin history screenshots were inspected.
- No labels, geometry, database schema, or database query semantics changed.
  Physical keyboard/touch/scanner hardware and a live till were not manually
  tested. All database verification uses isolated in-memory Derby databases.

## Shipped

Implemented on `fix/replenishment-text-filter`, based on `origin/main` at
`f3dcf5db`. `ReplenishmentPanel` now preserves the current search on new/existing
form saves and queue changes. Regression coverage is in
`ReplenishmentModesLayoutTest`; no unrelated worktree files are included.
Submitted in PR #232.
