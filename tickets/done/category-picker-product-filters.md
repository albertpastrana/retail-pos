# Use the category picker in product filters and batch edits

Captured: 2026-12-19

Related: `tickets/todo/category-level-picker.md`

## Goal

Use the shared `CategoryPicker` when filtering products in product management,
searching for products from sales, and assigning a category in the product
batch editor.

## Context

The product management filter (`ProductFilter`) and sales product finder
(`ProductFilterSales`) still use flat category combo boxes. The batch category
editor in `ProductTableNavigator` also uses a combo box. The existing picker is
in `com.openbravo.pos.inventory` and exposes category IDs through
`getSelectedKey()`.

Keep current behavior: an empty filter means all categories; selecting a
category filters to that category and its descendants; the filter picker must
provide an explicit way to clear the selection. Batch edit keeps a no-change
choice and allows assigning a parent category. The picker's warning for a
parent with children must not block assignment. Do not change category
management's parent selector or unrelated report filters.

Do not expose or record picker recents in these three replacement workflows;
the previous combo boxes did not have recent selections, and picker history is
shared within the running process.

In filter mode, a parent category is a complete selection that includes its
descendants. Do not show the assignment warning or suggest choosing a
subcategory; use filter-specific wording for choosing the parent itself.

## Done when

- All three listed product workflows use `CategoryPicker`.
- Clearing either filter shows all products; selecting a parent includes all
  descendants and selecting a leaf includes only that category.
- Batch edit preserves no-change, preview, apply, reset and parent-category
  assignment behavior.
- Relevant tests cover the filter value mapping and batch edit interactions.
- The three screens have automated rendered/UI coverage in English, Spanish
  and Catalan, including keyboard/focus and constrained-size checks where
  feasible; any manual checks are recorded accurately.

## Shipped

- `ProductFilter`, `ProductFilterSales` and `ProductTableNavigator` now use
  `CategoryPicker`. The two filters show a localized “All categories” empty
  state and provide a clear-selection action in the popup. Filtering still
  includes descendants, and batch edit retains its “No change” state and can
  return to it after choosing a category.
- All three replacement workflows disable category recents so selection
  history is not exposed between operators. Re-entering Products resets the
  batch proposal state before refreshing the preview.
- Filter pickers treat parent categories as valid, hide assignment warnings,
  and show localized wording that filtering a parent includes its subcategories.
- Automated layout/text checks cover both filters in English, Spanish and
  Catalan at 1024x120 and 900x200. The batch navigator UI test checks all three
  languages at a constrained 900x650 size, including a parent with inline
  children. Existing picker keyboard navigation tests and the fallback import
  dialog test also pass. No hands-on cashier check was performed.
- Passed `./gradlew spotlessApply`, `./gradlew fastTest check
  verifyTestLaneCoverage`, and focused integration tests for `ProductFilterTest`,
  `ProductBatchNavigatorUiTest`, `CategoryPickerTest` and
  `CategoryPickerDialogTest`.
