# Inline ticket search

Captured: 2027-01-01

Implementation started from the latest `origin/main` on `feat/inline-ticket-search`.

Related: `tickets/done/navigate-recent-sales-with-arrows.md`

## Goal

Find historical receipts in the existing sales list while keeping the receipt preview visible, without a separate ticket-selection dialog.

## Context

- One always-visible free-text field searches ticket number, customer, seller, and contained product name, reference or barcode (including registered barcode aliases).
- Like product search, whitespace-separated terms must all match; each term may match a different attribute. Ticket numbers match exactly; names, references and barcodes match as literal case-insensitive substrings, except for receipt-shaped terms as accepted below.
- No product-picker button or product-selection dialog. Dates, sale/refund/all and total amount remain optional inline expandable filters.
- Scanning a receipt's `T`/`R` barcode into the field selects the matching receipt type automatically; the existing receipt handoff API and numeric keypad remain available.
- Results come from the full receipt history, not the loaded recent rows. Product lines must not duplicate receipts or inflate payment totals.
- Single click and arrow selection update the existing preview and actions. Clearing the text restores recent receipts unless optional filters remain active. Collapsing filters keeps their values and indicates active filters.
- Preserve direct ticket-number entry, receipt scanning, printing, editing and refunds. Do not change schema or existing receipt-list consumers.

## Done when

- Typing/scanning into the single field filters the on-screen list after a short debounce; Enter applies immediately and Down moves into results.
- Filters expand in place and combine with text. Clearing filters restores the normal recent list.
- Empty/error results clear the previous preview and disable receipt actions; an old receipt cannot remain actionable.
- Receipt actions disable immediately on any search/filter change, including the debounce interval, and stay disabled until a successful result is selected. Selecting an old row while search is pending cannot re-enable them.
- Edit/Refund stop any pending timer before validation/authorization. A delayed search or receipt lookup cannot discard the original receipt baseline while editing; saving a correction replaces the original rather than inserting another sale.
- Automated database checks cover historical/product/barcode searches, combined terms, sale/refund selection, dates, totals, repeated product lines, mixed payments, literal wildcard/injection-shaped inputs, and the unchanged recent-list API.
- Automated UI checks cover inline interaction, selection/preview, clear/empty/error states, keyboard bindings, and readable English, Spanish and Catalan controls in light/dark themes at supported sizes/scales. Record any untested physical/manual scenarios.

## Verification

- Passed: `./gradlew spotlessApply compileJava`.
- Passed: `./gradlew spotlessApply verifyTestLaneCoverage derbyTest --tests com.openbravo.pos.forms.TicketSearchIT.derby --tests com.openbravo.pos.sales.TicketSearchUiTest externalDatabaseTest --tests 'com.openbravo.pos.forms.TicketSearchIT.*'`.
- Automated UI evidence covers the completed-sales screen: live debounce, scanner-style Enter, Down/Escape bindings, table arrow/single selection and real receipt preview loading, optional amount filters, collapsing/clearing, and blank/error results disabling all receipt actions.
- Rendered layout checks cover English, Spanish and Catalan, light/dark themes, 1024/1280-pixel windows, and 100/125/150/200% scales. Eighteen screenshots are generated under `build/test-screenshots/ticket-search/`, including disabled/pending actions; inspected the Catalan light and Spanish dark pending views as well as the earlier search/filter views.
- Physical scanner, touch hardware, real keyboard focus traversal and store operation have not been manually tested. No production or shop database was used.
- Operator instructions updated in `docs/user/ca/use-cases/devolucio-o-edicio.md` and `docs/user/en/use-cases/refund-or-edit.md`.
- The first full `./gradlew ciCheck` run reached the shell's two-minute limit. A second run completed the 215-test Derby lane with one failure in the untouched `ReleaseNotesUiTest.keyboardReachesBothActionsAndHistoryAndEscapeClosesIt`: its initial default-button focus wait timed out (line 144), with macOS AWT accessibility/peer warnings. The existing focus case also fails alone on this Mac; do not describe the full local check as green.
- Passed locally: `./gradlew fastTest externalDatabaseTest`. Test database containers were removed with `docker compose down -v`.
- GitHub Actions passed both full Derby runs (including the new search tests), both fast/check/formatting runs, and the branch's full external-database lane. The PR merge-ref external-database run initially failed in the untouched `CustomerVisitIT.mysql` stock assertion at line 365 and passed on rerun. All implementation checks are green on commit `b6360c89` / PR run `53146610560`. No unrelated application/test changes were made to hide these failures.
- Pull request: https://github.com/albertpastrana/retail-pos/pull/261 (awaiting review, not merged).
- Action-state follow-up passed `./gradlew spotlessApply derbyTest --tests com.openbravo.pos.sales.TicketSearchUiTest`, then `./gradlew spotlessApply check verifyTestLaneCoverage fastTest derbyTest --tests com.openbravo.pos.sales.TicketSearchUiTest --tests com.openbravo.pos.forms.DataLogicSalesPersistenceIT --tests com.openbravo.pos.forms.CustomerVisitIT.derby --tests com.openbravo.pos.reports.SharedDateRangeTest --tests com.openbravo.pos.forms.CustomerVisitUiTest`.
- Regression evidence: receipt actions disable during debounce and database loading, remain disabled after selecting an old row and after empty/error results (including a failed recent-list fallback), and ignore already-dispatched actions. Edit/Refund stop the timer before the actual supervisor dialog; cancel keeps the selection. A late hidden-card search and receipt lookup cannot clear the edit baseline; saving updates the original receipt number and keeps exactly two receipts/tickets in the two-sale fixture. Completing the edit restores the current filters.

## Review decisions

- Latest implementation/documentation baseline `7c3de3de` passed all GitHub CI checks; CodeRabbit completed its full review with four findings.
- Approved follow-up implemented and regression-tested: disable receipt actions immediately while search is pending/running (including debounce), re-enable only for ready results, and stop timers before Edit/Refund authorization. Defensive lookup/reload guards retain the active edit baseline; the persistence regression proves no extra receipt is inserted.
- Accepted limitation, no change requested: floating-point payment sums can miss exact/boundary amount filters for split payments (for example 0.10 + 0.20 versus 0.30). This concerns search filtering; no payment persistence changes are being made.
- Accepted limitation, no change requested: uppercase receipt-shaped product references such as `R123` can be interpreted as receipt identifiers instead of literal product terms; the equivalent lowercase reference may match differently.
- Documentation finding addressed in English and Catalan: text search defaults to Sales, Refunds/All must be selected to include refunds, and scanning a refund receipt barcode selects Refunds automatically.
- The previous documentation-only review follow-up passed `git diff --check` and targeted documentation assertions. The approved action-state follow-up changes the search panel, receipt-action state and UI regression tests only, plus the two operator guides and this ticket. No search matching, amount precision, schema or unrelated persistence changes. No new manual validation claims.

## Shipped

- Added the inline single-field search and collapsible filters in `src-pos/com/openbravo/pos/sales/TicketSearchPanel.java`, mounted by `JTicketsBagTicket`; removed that screen's ticket-picker dialog entry point.
- Added parameterized, all-terms historical receipt search in `DataLogicSales.searchTickets` with `TicketSearchFilter`. Product and alias matching use `EXISTS`, and total comparisons apply to the complete payment sum.
- Added translated controls, operator guidance and regression coverage in `TicketSearchIT` and `TicketSearchUiTest`, assigned to the Derby/external-database verification lanes.
- Disabled stale receipt actions immediately during pending/running searches and protected correction/refund entry and the active original-receipt baseline, with real Derby replacement and supervisor-dialog regression coverage.
