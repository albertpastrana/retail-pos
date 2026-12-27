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
- User explicitly requested CI memory hardening in the same PR: isolate Derby
  classes with `forkEvery = 1`, keep the 1 GB heap, and clean up replenishment
  test resources (Swing timers/windows and disposable Derby memory databases).
  Runtime application behaviour and unrelated test assertions stay unchanged.
  Cleanup covers the six replenishment test classes in the forms package; it
  does not alter runtime database/session shutdown or unrelated test fixtures.
- User requested resolving the isolated Linux CI layout failures before the
  already-authorized conditional rebase merge. Keep the existing visual
  assertions and investigate theme initialization and queued Swing layout work;
  do not simply skip tests, relax bounds, or retry until green.

## Done when

- Changing tabs or queues combines the current text and selected status.
- Saving existing or new requests keeps text, visible results, counters, and the
  export query consistent, including empty results.
- Automated regression checks cover received/delivered states and both request
  types; existing EN/ES/CA light/dark sales/admin UI checks still pass.
- Formatting and focused automated checks pass; untested manual scenarios are
  recorded honestly.
- Derby classes run in separate JVMs, replenishment fixtures release resources
  even on failures, and the full Derby lane is rerun without increasing heap.

## Verification

- Before the fix, both regression tests failed: the received queue included an
  unrelated customer request and saving replaced the export/displayed search
  with an empty string.
- `./gradlew spotlessApply integrationTest --tests '*Replenishment*' --tests
  '*StockWelcome*'` passes all 34 focused tests.
- Initial, pre-hardening `./gradlew check verifyTestLaneCoverage fastTest derbyTest` was not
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

## CI memory hardening

- CI run `52088058452` ended with `OutOfMemoryError` in the Derby test worker,
  not an assertion failure: 173 recorded tests, zero assertion failures, one
  skipped. The five filter/layout tests in `ReplenishmentModesLayoutTest` passed.
- `derbyTest` now forks once per class while keeping the existing 1 GB heap and
  serial execution. Other test lanes and their assertions are unchanged.
- Test-only `ReplenishmentTestResources` owns only explicitly registered Derby
  memory URLs and replenishment panels. It stops filter timers and disposes
  windows created by each test on the EDT, drains queued panel callbacks, closes
  sessions and drops the memory databases (expected Derby SQLState `08006`).
  JUnit cleanup also runs if setup or assertions fail.
- Replenishment screenshot graphics are explicitly disposed.
- A regression test simulates a failing test body and checks stopped timers,
  disposed windows (when a display is available), actual database removal,
  repeat-safe cleanup and rejection of non-memory database URLs.
- `./gradlew spotlessApply derbyTest --tests '*Replenishment*' --tests
  '*StockWelcome*'` passes all 25 selected Derby tests after all six fixture
  conversions, including the new cleanup regression.
- `./gradlew check verifyTestLaneCoverage fastTest` passes on the final source.
- Full local `./gradlew check verifyTestLaneCoverage fastTest derbyTest` now
  completes all 178 Derby tests without exhausting memory. Only the previously
  observed Mac keyboard/focus failure in `ReleaseNotesUiTest` remains (one
  failure, no skips). The final supplier fixture conversions were subsequently
  checked by the focused command above. Linux CI is still the merge gate.

## Isolated Linux layout checks

- CI runs `52092118779` and `52092123188` finish without OOM but expose a
  deterministic stock-receiving heading failure at 320 px. One run also checks
  the replenishment viewport before its deferred row-height/scroll work settles.
- Reproduced the exact receiving failure (`358 > 284`) in a disposable Linux
  Java 21/Xvfb container with the source mounted read-only and isolated Derby
  test databases. An initial missing X11 native library was an environment
  setup failure, not application evidence; it was installed before reproducing.
- The receiving test installed plain FlatLaf but never registered the app's
  theme defaults or applied its fonts. Initialize these explicitly, as the app
  does, rather than inheriting them from a previously executed test class.
- The replenishment scroll assertion still requires the selected row to
  intersect the viewport. It now waits up to five seconds for that observable
  condition on the EDT instead of assuming two event-queue passes are enough.
  No production scroll/layout code or visual bounds assertions are relaxed.
- All seven targeted tests pass both on macOS and in the isolated Linux Java
  21/Xvfb container with the same per-class JVM isolation as CI.
- Final `./gradlew check verifyTestLaneCoverage fastTest` passes on macOS.
  The complete Linux check/fast/Derby run is also in progress in the disposable
  container; CI must pass before the authorized rebase merge.

## Shipped

Implemented on `fix/replenishment-text-filter`, based on `origin/main` at
`f3dcf5db`. `ReplenishmentPanel` now preserves the current search on new/existing
form saves and queue changes. Regression coverage is in
`ReplenishmentModesLayoutTest`; no unrelated worktree files are included.
Submitted in PR #232.
