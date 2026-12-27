# Edit product families manually

Captured: 2026-12-27

Related: `tickets/done/edit-product-brand.md`, `tickets/todo/explicit-catalog-models.md`

## Goal

Operators can enter, change and clear a product family in the product editor.

## Context

- Enable the existing family field for new, edited and duplicated products.
- Preserve brand-scoped family storage. Accept either a model or the displayed
  current-brand-prefixed family key; changing brand retains the chosen model.
- Keep reference-derived defaults until the operator explicitly edits the family.
  An explicit family (including a clear) must not be overwritten by reference edits.
- Existing records with an empty family stay empty on reload/save; only new
  records get the reference-derived default. This supersedes the older editor
  behaviour that invented a family whenever the stored model was absent.
- Track family edits as unsaved changes and batch other-field changes.
- Keep empty/deleted records disabled. No schema, import or global brand changes.
- Work in an isolated branch; existing in-progress tickets and unrelated files
  belong to other work and are not changed.

## Done when

- Automated Swing/persistence checks cover create, edit, clear, duplicate,
  save/reload, reference/brand changes and refresh without losing pending edits.
- Existing brand, duplication and batch regression tests pass.
- English, Spanish and Catalan controls remain usable in light/dark themes and
  supported split-editor widths; untested physical input is recorded honestly.

## Verification

- `./gradlew spotlessApply` passed.
- Targeted `derbyTest` passed for `BrandEditingUiTest`,
  `ProductDuplicationUiTest`, `ProductBatchNavigatorUiTest` and `BrandServiceTest`
  (9 test methods). The first run exposed a duplicate-name test fixture, corrected
  by assigning unique product names; no production database was accessed.
- Swing/persistence assertions cover manual insert/update/clear/duplicate,
  brand prefixes containing `|`, whitespace, dirty/batch tracking, refresh and
  unchanged prices in EN/ES/CA and light/dark. Existing width checks cover
  480/600/1024/1280 logical pixels. Catalan light/dark rendered editor screenshots
  were inspected in `build/brand-review/`.
- Physical keyboard/scanner/touch, actual focus traversal and display scaling
  were not manually exercised. No new labels, geometry or theme colours.
- Broader `check` and `fastTest` passed. Full `derbyTest` ran 176 methods
  with one failure: `ReleaseNotesUiTest.keyboardReachesBothActionsAndHistoryAndEscapeClosesIt`
  timed out waiting for desktop keyboard/focus. The same failure reproduces
  independently on the unchanged base `f3dcf5db` in an isolated worktree; it is
  not introduced by family editing. No release-notes code was changed.
- Separate `verifyTestLaneCoverage spotlessCheck` passed. External MySQL/PostgreSQL
  tests were not run locally; the PR's normal CI includes those lanes.

## Shipped

- `ProductsEditor` enables family input, tracks the operator's explicit model
  separately from new-record defaults, and preserves clears through reload.
- `BrandEditingUiTest` adds manual family persistence/regression coverage in the
  existing language/theme matrix. No production data or migrations changed.
