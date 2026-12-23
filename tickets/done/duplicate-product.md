# Duplicate a product

Captured: 2026-12-22

## Goal

Create an editable new product from an existing product, and keep barcode entry
independent from the reference in the product editor.

## Context

Copy all product-editor fields, image and key/value attributes. Preserve the
prefilled reference, name and primary barcode for editing; existing uniqueness
rules for all three still apply on save. Do not copy stock, purchase history, stock movements or
additional barcode aliases. The copy has a new ID and is not saved until requested.
Resolve unsaved individual edits through the existing save/discard/cancel flow;
block duplication while batch changes are pending.
Keep changes local to product maintenance; do not change unrelated active tickets.

The editor action area uses two rows of two content-sized/touch-height actions:
adding a fourth action to the previous FlowLayout clipped wrapped buttons at the
480px editor width. New-product attribute persistence must run before the browser
reloads the inserted product, including saves through pending-change dialogs.
Product inserts/updates and their attributes share one transaction.

## Done when

- Duplicating an existing product opens an editable, unsaved new record.
- Saving an edited copy creates another product without changing the source;
  image, prices, flags, family, brand and attributes are preserved.
- Discarding a copy does not create a product; pending-edit cancellation preserves
  the current editor.
- Barcode typing, scanner-style entry and paste never change the reference.
- Automated checks cover duplication, persistence, independent identifiers and
  action labels/layout in English, Spanish and Catalan.

## PR review follow-up (2026-12-23)

- Persist pending attribute edits atomically on updates as well as inserts,
  including Duplicate → Save; preserve Discard/Cancel.
- Read duplication details strictly before leaving the source record. A failed
  image/wholesale/attribute read must leave the source editor available for retry,
  while successfully empty values remain valid.
- Additional barcode windows must keep the saved product identity they opened
  for; refuse opening for unsaved drafts and surface save failures without
  dismissing the window.
- User authorised fixing CI/review findings and rebase-merging PR #221 only
  after required checks are green.
- All three findings are fixed. Regression coverage edits attributes through
  Duplicate → Save/Discard/Cancel, rolls back invalid-attribute updates, injects
  failures for all three detail reads, checks valid empty values and retry, and
  drives a saved-product alias window across duplication with a failed save,
  rollback, retained window and successful retry against the captured identity.
- Review-fix verification:
  `./gradlew spotlessApply check verifyTestLaneCoverage integrationTest --tests com.openbravo.pos.inventory.ProductDuplicationUiTest --tests com.openbravo.pos.inventory.BrandEditingUiTest --tests com.openbravo.pos.inventory.CategoryPickerTest --tests com.openbravo.pos.inventory.ProductBatchNavigatorUiTest --tests com.openbravo.data.user.PendingChangesDialogTest`
  passed (16 passed, 1 optional physical-keyboard test skipped).
- Second review: guard update saves after a failed attribute load, and reject
  non-null image bytes that cannot be decoded (not just SQL read failures).
- Both are fixed and covered by regression checks: unread attributes reject
  Duplicate → Save with full rollback until a successful reload; valid empty
  sets remain savable. Random and truncated image bytes reject duplication
  without rewriting the source; SQL NULL images and valid PNGs remain valid.
  The same review-fix verification command above passed again.
- CI at 9167ed93: both build lanes passed fast/Derby/check; one external-database
  run passed and its duplicate failed on Maven Central HTTP 429 before tests.
  macOS Intel packaging passed; ARM job never acquired a runner (capacity
  annotation, no executed steps). Do not merge until reruns/current-head checks pass.

## Verification

- `./gradlew spotlessApply integrationTest --tests com.openbravo.pos.inventory.ProductDuplicationUiTest --tests com.openbravo.pos.inventory.BrandEditingUiTest --tests com.openbravo.pos.inventory.CategoryPickerTest --tests com.openbravo.pos.inventory.ProductBatchNavigatorUiTest --tests com.openbravo.data.user.PendingChangesDialogTest verifyTestLaneCoverage` passed.
- The new Derby-backed Swing test covers the actual ProductsPanel action,
  copied fields/image/attributes, fresh IDs and empty inventory, uniqueness
  rejection, rollback on invalid attributes, Save, Discard, save/discard/cancel
  pending-change decisions, pending-batch guard, barcode-only dirty tracking,
  scanner-style key events, paste-style replacement and blank/EOF action states.
- Layout assertions cover 480, 600 and 1024px editor widths in English, Spanish
  and Catalan, light and dark themes. Rendered screenshots are under
  `build/product-duplication/`; English/light, Spanish/light and Catalan/dark
  screenshots were inspected.
- Physical keyboard/scanner/touch input and OS-level display scaling were not
  manually exercised. Keyboard focusability and the reference focus/selection
  request are covered structurally; actual focus traversal is not claimed.
- Targeted run: 16 passed, 1 skipped (the existing optional physical-keyboard
  category-picker test). No failures.
- Broader `./gradlew check fastTest derbyTest`: check passed; fastTest had
  217 passed and 1 skipped; derbyTest had 124 passed and 1 failure in
  `ReleaseNotesUiTest.keyboardReachesBothActionsAndHistoryAndEscapeClosesIt`
  ("Timed out waiting for the keyboard/focus action"). The failing screen is
  outside the changed files; no claim is made that this failure predates the
  change. macOS also emitted AWT accessibility peer warnings during that run.
  External database and real-application visual E2E lanes were not run locally.

## Shipped

ProductsPanel provides Duplicate through ProductsEditor; the new draft retains
editable product fields, image and attributes, with independent identity and
empty inventory. Barcode edits no longer populate the reference and now mark
the editor dirty independently. Inserted attributes are saved before browser
reload in the same transaction, for both Save and navigation-confirmation saves.
Localized action labels and the Derby-backed ProductDuplicationUiTest are
registered in the standard test lanes.
