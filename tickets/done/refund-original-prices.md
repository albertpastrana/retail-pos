# Preserve original merchandise prices on returns

Captured: 2026-12-28

Related: `tickets/done/sales-returns.md`, `tickets/done/manual-loyalty.md`

## Goal

Show and refund merchandise at its original receipt line price. Standalone discounts, including victorines, remain separate and must not be allocated into merchandise prices.

## Context

Receipt 173420 sold two Ysabel Mora pyjamas at EUR 29.95 each, with a separate EUR 5 loyalty redemption on a EUR 124.75 basket. Return 174692 incorrectly used EUR 28.75 per pyjama by prorating the redemption. The operator explicitly rejected this policy for both display and actual refund amounts.

Keep original line-level prices and discounts, quantity limits, original-line links, and tender validation. Do not automatically reverse standalone discount lines or change historical production receipts. Apply the same rule to Sales History returns, exchanges, and customer-account returns.

## Done when

- Return selection, tender, and saved merchandise use the original line price, including EUR 29.95 in the reported case.
- Separate total discounts and loyalty redemptions do not change return merchandise prices, including partial and successive returns.
- Automated coverage checks ordinary returns, exchanges, account returns, tax rounding, and quantity limits.
- No production database changes are made.

## Shipped

- Removed standalone-discount and loyalty proration from `src-pos/com/openbravo/pos/customers/CustomerVisit.java`. Account quotations, Sales History selection, pre-tender repricing, and persistence validation now retain the original merchandise line price. Standalone discount lines are still excluded from automatic returns.
- Kept original-line quantity checks, including a fresh remaining-quantity read during quotations; removing cumulative price allocation must not remove stale-history detection.
- Updated `src/integrationTest/java/com/openbravo/pos/forms/CustomerVisitIT.java` for full-price returns, split account/excess payments, successive returns, mixed VAT, and rollback validation. Added the reported EUR 119.75 basket with two EUR 29.95 pyjamas: the EUR 31.95 replacement produces a EUR 2 exchange balance, and the remaining unit also returns at EUR 29.95.
- `src/integrationTest/java/com/openbravo/pos/sales/RefundTablesLayoutTest.java` asserts original unit price, quantity two, and line total across English, Spanish, and Catalan. Rendered panels are saved under `build/test-screenshots/refund-original-prices-{en,es,ca}.png` and were inspected. Existing resize/scale assertions and payment-selector keyboard navigation remain covered.
- Passed `./gradlew spotlessApply`, targeted `CustomerVisitIT.derby`, all three `CustomerVisitIT` database variants (Derby, MySQL, PostgreSQL), `RefundTablesLayoutTest`, `CreditReturnUiTest`, and `./gradlew check`.
- Full `./gradlew ciCheck` stopped after 206 Derby-lane tests with one failure: `ReleaseNotesUiTest.keyboardReachesBothActionsAndHistoryAndEscapeClosesIt` timed out waiting for a keyboard/focus action. macOS AWT also logged accessibility peer errors. The isolated retry failed with the same timeout. This is outside the changed return path; no baseline comparison or root-cause claim has been made, and no unrelated UI code was changed.
- Separately, `fastTest` and `verifyTestLaneCoverage` passed. The external lane reported five failures: MySQL's fractional stock sum compared `69.75` to `69.75000000000001` in an existing `CustomerVisitIT` correction assertion; the two empty-database migration tests observed 30/50 terminals instead of zero in the already-running shared databases; and both terminal configuration tests received a null backup lease. Only the fractional-stock assertion was changed, to a one-millionth-unit tolerance; the shared databases were not cleared and no unrelated production logic was altered. After this test-only adjustment, all six targeted return/database/UI tests passed again (Derby, MySQL, PostgreSQL and translated UI), as did `./gradlew check`. The full local verification remains non-green because of the recorded focus and shared-database failures.
- Physical keyboard/touch operation and a deployed shop build have not been tested; no production records were changed. The local MySQL/PostgreSQL test containers were already running before this task and remain running; no volumes were removed.
