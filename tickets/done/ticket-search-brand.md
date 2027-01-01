# Search receipts by product brand

Captured: 2027-01-01

Related: `tickets/done/inline-ticket-search.md`

## Goal

Find receipts containing products of the entered brand using the existing inline search field.

## Context

- Add the current `PRODUCTS.BRAND` to product matching, without a new filter or schema change.
- Preserve case-insensitive literal substring matching and all-terms semantics; terms can match different receipt attributes.
- Keep product matching inside `EXISTS` so repeated lines never duplicate receipts or inflate payment totals.
- Update the search hint in English, Spanish and Catalan and existing English/Catalan operator guides.
- Unrelated tickets and original-worktree files are out of scope.

## Done when

- A brand absent from product names/references/barcodes finds historical receipts, including refunds when selected.
- Brand searches combine with other words, dates and amount filters, retaining correct totals and payment methods.
- Case-insensitive partial matching, literal special characters, nonmatching brands and products without a brand are covered.
- Targeted database tests pass for Derby, MySQL and PostgreSQL; existing search UI tests cover translated hints and unchanged keyboard/layout behaviour.

## Verification

- Passed: `./gradlew spotlessApply`.
- Passed: `./gradlew derbyTest --tests com.openbravo.pos.forms.TicketSearchIT.derby --tests com.openbravo.pos.sales.TicketSearchUiTest externalDatabaseTest --tests 'com.openbravo.pos.forms.TicketSearchIT.*'`.
- Passed: `./gradlew check verifyTestLaneCoverage fastTest`.
- Passed after adding explicit hint assertions: `./gradlew spotlessApply derbyTest --tests com.openbravo.pos.sales.TicketSearchUiTest`.
- Automated database coverage verifies brand-only historical search, mixed-case substrings, literal apostrophe/wildcard/escape characters, combined customer/product terms, refunds/all types, date/amount filters and unchanged totals/mixed payments with repeated matching lines. Existing searches still include products with a null brand.
- Automated completed-sales UI checks cover debounce, Enter/Down/Escape bindings, selection/preview/actions, empty/error states, and English/Spanish/Catalan hints (placeholder, tooltip and accessible name). Layout checks cover 1024/1280 widths, 100/125/150/200% scales, light/dark themes. Rendered screenshots are under `build/test-screenshots/ticket-search/`; inspected Catalan light search and Spanish dark filters.
- Physical keyboard/scanner/touch hardware and production operation were not manually tested. No production database was accessed. Test containers started for external database verification and removed with `docker compose down -v`.
- Full `ciCheck` was not run locally; CI remains responsible for broader lanes.
- Original worktree has unrelated untracked configuration/key/script/ticket files; none were read for their contents, changed or included. This dedicated worktree contains only this task.

## Shipped

- Added `PRODUCTS.BRAND` to the parameterized product `EXISTS` search in `DataLogicSales.searchTickets`, with database and UI regression coverage.
- Updated the search hint in English, Spanish and Catalan and the English/Catalan operator guides. No new controls, geometry, schema or persistence changes.
