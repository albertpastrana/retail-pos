# Clear the barcode when duplicating a product

Captured: 2027-01-01

Related: `tickets/done/duplicate-product.md`

## Goal

Duplicating a product opens an unsaved copy with its primary barcode field blank.

## Context

This supersedes the earlier decision to prefill the primary barcode. Keep the
reference, name, other copied fields, pending-change decisions and save validation
unchanged. Never change the source product's barcode or copy its barcode aliases.

## Done when

- Duplicate opens a blank, editable barcode field, including after saving pending edits.
- Entering a new barcode and saving preserves the source product.
- Automated duplication tests pass in English, Spanish and Catalan.

## Shipped

- `ProductsEditor.writeValueDuplicate` clears the primary barcode only on the new
  draft; ordinary product loading and the source record remain unchanged.
- `ProductDuplicationUiTest` verifies the blank editable barcode after discarding
  or saving pending edits, replacement-barcode persistence and source preservation.
  Existing coverage also exercises cancel, scanner-style/paste input, aliases,
  copied fields, discard and action layout at 480/600/1024px in all three languages
  and both themes.
- Passed `./gradlew spotlessApply derbyTest --tests com.openbravo.pos.inventory.ProductDuplicationUiTest --tests com.openbravo.pos.inventory.BrandEditingUiTest --tests com.openbravo.pos.inventory.ProductBatchNavigatorUiTest check verifyTestLaneCoverage`
  (5 tests, no failures or skips).
- No labels or layout changed. Physical keyboard/scanner/touch, OS display scaling
  and actual focus traversal were not manually tested.
