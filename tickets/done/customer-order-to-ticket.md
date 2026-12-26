# Transfer customer orders to a sale

Captured: 2026-12-26

Related: `tickets/done/customer-orders-delivered.md`, `tickets/done/customer-on-ticket.md`

## Goal

From a customer's detail, one button transfers all received orders awaiting
pickup to a sale, assigns the customer and marks those orders delivered.

## Context

- Use “Passar al tiquet” / “Pasar al ticket” / “Add to ticket” in the existing
  customer screen. No selection dialog, payment step or extra confirmation.
- Transfer only `RECEIVED` customer orders, one unit per request (requests have
  no quantity field). Pending, ordered and delivered entries stay unchanged.
- Append to the current sale if it has no customer. If it already has any
  customer, preserve it and create a new sale, even for the same customer.
- Navigating from sales parks the current ticket: recover that exact ticket
  when appending, rather than silently using the newly activated empty sale.
- Delivery is final at transfer time. Removing lines or cancelling the sale
  never reopens an order.
- Prepare every product first; an unresolved manual/deleted product must show
  an actionable error, not silently disappear or receive an invented price.
- Persist shared-ticket contents and delivery together; reject duplicate or
  stale pickup attempts. A failed transfer must not deliver any orders.
- Preserve existing local work and the separate customer-account redesign.

## Done when

- The received-orders action is available from the customer detail and opens
  Sales with all eligible products, current prices/taxes and the customer.
- Anonymous current sales retain their existing lines; customer-assigned
  sales are preserved separately.
- Delivery and ticket persistence succeed together, and repeated clicks cannot
  add the same received requests again.
- Tests cover state filtering, ticket selection, failure rollback, duplicate
  attempts, and no reopening after later ticket edits.
- Rendered layout checks cover English, Spanish and Catalan, both themes,
  keyboard activation and touch-sized controls.

## Verification

- `./gradlew spotlessApply` and compilation pass.
- Targeted integration tests pass: `CustomerOrderPickupIT`,
  `CustomersPanelLayoutTest`, `CustomersPanelSelectionTest`, `SharedTicketsIT`
  and `ReplenishmentStatusTest`.
- Pickup coverage includes both shared and simple ticket bags, preserving an
  already assigned customer's sale (including the same customer), recovering
  the exact anonymous parked sale, manual barcode resolution, missing products,
  stale snapshots, failed persistence rollback, concurrent tills and duplicate
  submissions. Later line removal and ticket deletion leave delivery final.
- Automated Swing checks render Summary and Orders at 900, 1024 and 1600 px,
  in English, Spanish and Catalan, in both themes. They assert the action's
  content-derived width, 48 px minimum height, focusability and Space activation.
  Screenshots: `build/screenshots/customer-order-pickup/`. Physical touch,
  scanner and keyboard testing has not been performed.
- Full `./gradlew ciCheck` initially exceeded the runner's 120-second limit.
  It also reported the unchanged
  `ReleaseNotesUiTest.keyboardReachesBothActionsAndHistoryAndEscapeClosesIt`
  timing out waiting for physical keyboard focus. The same test fails when
  rerun alone. A full `./gradlew ciCheck --continue` with a longer limit is
  running to collect the other lane results; GitHub's Linux/Xvfb checks will
  verify the branch independently.
- No migration or production database change is involved. Existing local test
  database containers were already running and are not task-owned.

## Shipped

The customer Summary and Orders tabs expose the one-click pickup action.
`CustomerOrderPickup` prepares and validates the whole draft, closes only the
received requests and saves the shared ticket in the same transaction. The
ticket bags preserve/recover the source sale across navigation and publish the
draft only after success. No payment or cancellation hooks reopen requests.
English and Catalan stock/order guides describe the new flow.
