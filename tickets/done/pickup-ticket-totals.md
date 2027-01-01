# Refresh totals when editing a picked-up order

Captured: 2027-01-01

Related: `tickets/done/customer-order-to-ticket.md`

## Goal

After transferring customer orders to Sales, adding or editing products immediately
shows the correct subtotal, taxes and total, without opening payment first.

## Context

- Reported example: lines of EUR 16.00 and EUR 18.50 show EUR 31.29 instead of
  EUR 34.50. Checkout recalculates correctly; cancelling it refreshes Sales.
- Pickup calculates and retains aggregate taxes. Ticket line mutations currently
  leave that aggregate valid, so the new subtotal is combined with old taxes.
- Invalidate calculated taxes when ticket lines change. Preserve explicit
  calculated taxes on unchanged tickets and the existing checkout calculation.
- No production database, migration, layout or translated-label changes.
- Work is isolated from other ongoing tickets and unrelated local files.
- Implementation branch: `fix/pickup-ticket-totals`.

## Done when

- A real pickup installed in the Sales editor shows correct totals immediately
  after adding another product, merging units, editing and removing lines.
- Regression tests cover all ticket line mutation methods with calculated taxes.
- Targeted integration tests, formatting and the relevant fast checks pass.

## Verification

- Before the fix, the real Sales-editor regression reproduced EUR 31.289256
  instead of EUR 34.50. All six model-mutation cases also failed before the fix.
- After the fix, the real pickup/install/add/merge/price-edit/remove flow passes
  in English, Spanish and Catalan. Assertions check the actual Sales subtotal,
  tax and total labels before payment, as well as unchanged final delivery.
- `./gradlew spotlessApply` and focused `TicketLineTaxTest` pass.
- Full `fastTest`, `check` and `verifyTestLaneCoverage` pass.
- Targeted `integrationTest` passes for `CustomerOrderPickupIT`,
  `SharedTicketsIT`, `CreditReturnIT` and `CustomerAccountNavigationTest`.
- Runs use `-x syncRunJars`; the running till's JARs are not replaced.
- No production database was accessed. Tests use disposable in-memory Derby.
  macOS emitted AWT accessibility diagnostics; all selected tests passed.
- No physical scanner/keyboard/payment, resizing or screenshot verification was
  performed. Layout, focus handling and translations are unchanged.
- Full external-database CI remains for the pull request; no manual-test gate.

## Shipped

`TicketInfo` invalidates aggregate taxes on add, insert, replace, remove and
replacement of its line list. Unchanged tickets retain explicitly calculated
taxes; checkout still calculates its final tax breakdown normally. Model and
real Sales-editor regressions protect the reported flow.
