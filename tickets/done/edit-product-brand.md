# Edit a product's brand in the product editor

Captured: 2026-12-06

Related: `tickets/done/product-editor-brand-not-visible.md`, `tickets/done/rename-brand-across-products.md`

## Goal

An operator can change the brand of one product from the product editor, and
the product's family follows the new brand.

## Context

Current behaviour: `ProductsEditor` shows the brand but never enables it for
insert/edit. The save path writes `BRAND` but not `FAMILY`.

Decisions:

- Enable the brand field in insert and edit mode; disable it in delete/empty mode.
- Preserve the stored model when changing brand or reference; update its brand
  namespace on save and in the read-only preview. A product without a stored
  model starts with its full reference. This supersedes brand-dependent parsing
  as recorded in `tickets/todo/explicit-catalog-models.md`.
- Use an editable combo suggesting existing brands (`getBrandsList()`).
- Trim the value; store an empty brand as `NULL`.
- Changing the brand does not reprice the product.
- Include brand edits in the batch navigator's other-field dirty detection.

Global rename belongs to the related ticket.

Interactive acceptance found that the brand/family inline row wrapped the family
value below its allocated height in the normal split editor at 1280×800. Use a
non-wrapping weighted GridBag row for brand and family, allowing both fields to
shrink with the split editor while keeping both labels/values in the allocated
row. Long family keys are also available as tooltips. A separate extra header
row was tried but rejected because it reduced the General tab's usable height.

## Done when

- Editing an existing product suggests existing brands and reloads the saved brand.
- The saved family follows the new brand and groups with its variants in replenishment.
- A new product can be created with a brand.
- Clearing the brand saves without errors and leaves brand and family empty.
- Price remains unchanged after a brand change.
- Labels and keyboard focus order work in English, Spanish and Catalan at supported sizes.

## Implementation and verification — 2026-12-06

Implemented on `edit-and-rename-brands`, based on `origin/main` at `216ec0c2`.
The implementation uses an isolated worktree to preserve unrelated local work.

- `ProductsEditor` uses an enabled editable brand combo for insert/edit, with
  existing-brand suggestions, dirty tracking and a live read-only family preview.
- Clearing/whitespace normalizes to null. The normal insert/update persistence
  writes family together with brand. Brand changes do not recalculate prices.
- Brand edits participate in the batch navigator's other-fields check.
- `BrandEditingUiTest` verifies insert, update, reload, clear, reference changes,
  family derivation, preserved prices and dirty detection on actual Swing controls
  in English, Spanish and Catalan, light/dark, at 1024 and 1280 logical widths.
- `./gradlew spotlessApply` and full `./gradlew ciCheck` pass (288 tests assigned
  across all lanes), including product persistence/batch and shared-menu tests.
- Generated screenshots are under `build/brand-review/`; representative Catalan
  product-editor and brand-list screenshots were inspected.

Parked back in todo for manual acceptance: open Inventory → Products in the full
application; check keyboard Tab/focus and scanner behaviour, supported display
scales, translated labels and replenishment grouping with edited products. No
manual full-application verification is claimed. PR publication and CI/CodeRabbit
review were requested after implementation; review outcomes will be recorded here.

PR: https://github.com/albertpastrana/retail-pos/pull/184

After rebasing onto current main and addressing CodeRabbit's initial findings,
full local `./gradlew ciCheck` passes with 303 registered tests. Brand input also
normalizes Unicode whitespace. Manual acceptance remains pending.

Second-review fixes also pass full local `./gradlew ciCheck` with 304 registered
tests; see the related brand-rename ticket for legacy pricing-identity decisions.

## Shipped

Interactive acceptance was completed in the full application on a disposable
Derby database, using the Manager administration login, Catalan, the application
font scaling and 1280×800 / 1024×768 windows. OS-level mouse and keyboard events
were used rather than invoking editor save methods directly.

- Opened Home → Catalogue → Products, changed a product from `Antiga prova` to
  `Nova prova`, tabbed to Name, saved, selected another row and reopened it.
  The editor and database both retained `Nova prova|S100-M` and the original
  17.00 sale price. The saved value also survived an application restart.
- Fixed the family preview wrapping below the header in the normal split
  editor: brand and family now use a non-wrapping weighted GridBag row, with a
  full-family tooltip for long keys. Both values are visible in their row and
  keyboard traversal still moves from Brand to Name.
- Rechecked actual application screenshots at both window sizes. The existing
  automated checks also cover English/Spanish/Catalan and light/dark themes;
  the regression now includes editor widths 480/600/1024/1280.
- `./gradlew spotlessApply` and targeted `BrandEditingUiTest` passed after the
  layout fix. PR #184 carries the final CI verification before rebase merge.

Only synthetic test data was changed. Physical scanner/printer hardware was not
part of this brand-editing acceptance pass.
