# Manual batch prices override brand rules

Captured: 2026-12-20

Related: `tickets/done/batch-edit-products.md`

## Goal

A manual product-price edit takes precedence over a brand price rule, including
when multiple products are selected.

## Context

- Reproduced in the running POS using `dev-pg.properties`: filtering `19660`
  returns 12 products at EUR 4.50 in Calces / Calça Normal. Applying Calces /
  Bikini and a fixed EUR 4.95 saves the category but skips all 12 price changes.
- The result reports 12 saved, zero errors and 12 excluded because of a brand
  rule. The preview nevertheless announces the requested new price.
- User decision: manual edits override any price rule. This supersedes the
  rule-priced-product locking decisions in the original batch-edit ticket.
- Remove price exclusions and lock indicators from batch preview and saving.
  Keep the existing percentage rounding, conflict detection, retry and undo.
- Scope is the product batch editor; no database/schema changes.

## Done when

- Fixed, percentage and absolute manual batch price edits preview and save for
  products whose current prices match a brand rule.
- A simultaneous category and price edit saves both fields for those products.
- No price-lock indicator or skipped-price message contradicts a manual edit.
- Automated Swing/Derby coverage verifies persisted values and undo; existing
  conflict/retry and English/Catalan/Spanish layout checks pass.

## Verification

- Passed `./gradlew spotlessApply`, focused integration tests for
  `ProductBatchNavigatorUiTest`, `ProductBatchUpdateTest`, `ProductBatchDraftTest`
  and `PriceRuleServiceTest`, `./gradlew check`, and `git diff --check`.
- Swing/Derby coverage now includes a product explicitly verified to match its
  brand rule before editing: fixed-price/category apply, percentage rounding,
  absolute increments and undo all persist correctly. Existing conflict/retry,
  draft handoff and offscreen EN/CA/ES layout checks pass.
- Running application, Catalan, local PostgreSQL configured by
  `dev-pg.properties`: selected the 12 results for `19660`, typed `4,95`, verified
  each preview showed EUR 4.95 with EUR 4.50 struck through, then applied.
  Result: 12 saved, zero errors, no exclusions. Re-running the filter showed
  all 12 still at EUR 4.95 in Calces / Bikini. Those requested data changes are
  left in the development database; the original price was EUR 4.50 for all 12.
- Full-application EN/ES and resize checks were not repeated; the layout is
  covered offscreen in all three locales. External-database CI was not run.

## Shipped

Implemented and verified on `manual-batch-price-override`. Removed batch
price-rule exclusions and their UI lock indicators in
`ProductTableNavigator.java`, with regression coverage in
`ProductBatchNavigatorUiTest.java`.
