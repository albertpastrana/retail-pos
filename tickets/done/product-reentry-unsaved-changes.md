# Avoid false unsaved changes when reopening Products

Captured: 2026-12-08

Related: `tickets/todo/explicit-catalog-models.md`

## Goal

Saving a product, leaving Products and reopening it without another edit must not
ask to save again. Actual pending changes still require a safe localized choice.

## Context

Full-application acceptance on `86b27456` reproduced the false prompt in English,
Spanish and Catalan. The dirty flag was false immediately after Save. On re-entry,
`ProductsEditor.activate` rebuilds brand/tax/category controls; their listeners
mark the record dirty before the filter reloads it. The shared pending-change
dialog also contains literal Catalan text.

Scope: protect programmatic editor activation, preserve selections and pre-existing
pending edits, and localize the shared navigation confirmation. Preserve the
Cancel/Discard/Save semantics. No pricing, family, schema or scanner changes.

## Done when

- Refreshing editor choices after save leaves the record clean and retains its
  brand, family, selected tax and prices; operator edits still become dirty.
- Leaving/reopening Products after saving shows no pending-change dialog in the
  full application in English, Spanish and Catalan.
- Real edits still prompt on navigation. Cancel keeps the edit, Discard reloads
  the stored value, and Save persists it; Cancel remains the default action.
- The actual dialog has translated message/title/actions and visible labels in
  all three languages. Relevant tests and full checks pass.

## Shipped

Initially implemented and verified on `fix-product-reentry-dirty`, based on
`origin/main` at `86b27456`. Republished on `fix-product-reentry-dirty-main` from
current main `05f780c1` after its test-registry changes conflicted with PR #197.
PR #199 was subsequently rebased on main `8a040488` after the shared date-range
tests landed. The user explicitly authorized `--force-with-lease` only for
`fix-product-reentry-dirty-main` so this PR can be retained during integration.
The user authorized publication and GitHub rebase merge after
green final-head CI and completed CodeRabbit review; those remote checks are
required before integration.

- `ProductsEditor.activate` protects programmatic hydration with the existing
  report lock and restores the incoming dirty/lock state in `finally`. It retains
  the selected tax when rebuilding its model and avoids reloading attributes over
  pending edits. Actual operator edits still become dirty.
- `BrowsableEditableData` uses translated pending-change message/title and the
  existing localized Cancel/Discard/Save actions. Shared navigation semantics and
  safe default remain unchanged. Added English/Spanish/Catalan data resources.
- Added an editor regression proving the original source fails after refreshing
  choices; the fixed source passes for clean and already-dirty records, preserving
  the full product value including the non-default tax selection.
- Added a shared-dialog regression exercising all three decisions and startup
  locales, checking navigation, dirty state, stored values, write counts, default
  Cancel and label visibility. LocalRes caches startup locale, so the test replaces
  and restores its resource cache when modelling separate starts in one JVM.

## Verification

- Latest combined registry contains 332 methods (330 on main plus these two
  regressions). `spotlessApply`, lane coverage and full `ciCheck` pass after the
  rebase on `8a040488`; fresh `product-reentry-check` services were removed. The
  production Java, translations and regression implementations are unchanged.

- PR #197 reached green CI after the graphical-lane correction, but main then
  incorporated independent report tests (327 methods). The replacement branch
  preserves all of those changes and adds these two regressions, for 329 methods.
  Full combined `ciCheck` and formatting pass on fresh `product-reentry-check`
  services; test containers/volumes were removed afterwards. The production fix
  and its translated dialog are unchanged by this integration refresh.

- PR #197 initially failed the headless fast lane with `HeadlessException` in the
  real modal-dialog regression. That test belongs to the existing graphical local
  UI lane (`derbyTest`, run through Xvfb on CI); its explicit assignment was moved
  there rather than disabling the test or adding a headless skip.

- Ran `./gradlew spotlessApply` after Java changes and the targeted editor/dialog
  tests. The new editor test failed on the original code before the fix.
- Full `./gradlew ciCheck` passes with 325 uniquely assigned test methods,
  including Derby/MySQL/PostgreSQL and the existing shared catalogue/barcode tests.
  Fresh disposable services used Compose project `product-reentry-check`; all
  test containers and volumes were removed afterwards.
- Repeated full application/frame bootstrap, actual navigation, editor save and
  modal-dialog flows with disposable Derby data in English, Spanish and Catalan.
  The helper bypasses the single-instance probe so it does not activate another
  running POS; application screens, permissions and persistence are real.
- Every full-application run confirms save → leave → reopen produces no false
  prompt. Genuine edits still prompt and Cancel retains them, Discard does not
  write, and Save persists before navigation. Both product prices remain 17/19;
  families, sales/inventory search, replenishment and historical report checks
  continue to pass.
- Full-application evidence in this worktree: `build/reentry-fixed-ca-01/`,
  `build/reentry-fixed-es-01/`, `build/reentry-fixed-en-01/`. Each contains
  `result.md` with `Findings: 0`, application logs, isolated fixtures and rendered
  windows. Genuine pending-change dialog images are `10-pending-cancel-JDialog.png`
  (and save/discard variants). JUnit images are in `build/pending-changes-review/`.
- Reviewed actual translated dialog renders in all three languages. Main frame
  sizes exercised are 1280×800 and 1024×800, light theme at the current display
  scale; existing multilingual light/dark editor tests also pass. Input is directed
  Swing events, not native desktop keyboard/scanner certification.
