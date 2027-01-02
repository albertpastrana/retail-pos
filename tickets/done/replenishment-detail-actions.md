# Compact request detail actions

Captured: 2027-01-02

Related: `tickets/done/customer-order-to-ticket.md`

## Goal

Replace the detail's next-state button with four icon buttons in the same space:
advance state, create a new request using this product, add this order to a sale
and deliver it, and copy its barcode.

## Context

- Use local Lucide icons through PosIcons, with EN/ES/CA tooltips and accessible names.
- New request copies only the product (including manual descriptions/codes), starts
  pending with quantity 1 and no customer, notes, payments or previous lifecycle.
  Open the usual unsaved form, ready to assign a customer.
- Ticket transfer is for customer orders only, in any state including delivered;
  ordinary stock requests cannot use it. Transfer only this order, preserving the
  existing shared-sale recovery, pricing, tax, permissions and atomic persistence.
  Reject stale/repeated submissions; do not silently deliver an unresolved product.
- Preserve the existing next-state action and status menu. Copying is non-modal,
  with discrete feedback; missing barcodes disable the copy action.
- Keep all four slots visible, disabling advance when there is no next state.
  Save/undo dirty detail edits before starting a new request or transferring.
  Existing Sales/Replenishment permissions and Standard/shared bag are required
  for transfer, with localized explanations for disabled actions.
- Transfer the order's saved quantity, not the new-request default of 1.
  Append to the recovered anonymous sale; preserve an assigned sale separately,
  using the existing customer-order pickup policy. Unresolved products fail
  without delivery (the older all-received-orders manual reminder flow is unchanged).
- A fresh explicit action on an already-delivered order is allowed; repeating the
  exact old snapshot is not. Advance its version by at least one second to protect
  whole-second timestamp storage without a migration.
- No migration or changes to payment/cancellation behaviour.
- Existing unrelated in-progress tickets are left untouched.

## Done when

- Four equal icon buttons occupy the former next-state action row without overflow.
- New-request fields reset correctly and the original stays unchanged.
- Only orders can transfer, all lifecycle states work, and failure leaves the
  request and destination sale unchanged.
- Copy writes the exact code, reports success, and is disabled without a code.
- Automated behavioural and rendered UI checks cover EN/ES/CA, light/dark,
  supported sizes/scales, keyboard activation and the shared pickup regression suite.

## Verification

- Initial targeted tests pass for exact barcode copying, unsaved product-only
  drafts, order-only action availability, all-state single-order transfer,
  stale/repeated snapshot rejection and atomic rollback on a conflicting sale.
- Initial screenshots and bounds assertions cover EN/ES/CA, both themes,
  980/1200/1470 px and 100/125/150/200% user scale in Sales mode.
- A broad `integrationTest --tests '*Replenishment*'` also matched external
  database tests/methods. It was interrupted after connection-refused failures
  with MySQL/PostgreSQL unavailable. It also exposed an existing layout test's
  caption-based lookup, now updated to assert the icon button's tooltip.
- Final `./gradlew spotlessApply derbyTest --tests '*ReplenishmentPanelLayoutTest'
  --tests '*ReplenishmentDetailActionsTest' --tests '*CustomerOrderPickupIT'
  fastTest check verifyTestLaneCoverage -x syncRunJars --continue` passes:
  32 Derby tests, 252 fast tests passing and one existing fast-test skip.
- The broader Derby request/shared-ticket/account-navigation run passed 88 tests;
  its only failure was the caption lookup corrected above and passing in the final run.
- Rendered checks now cover Sales and Administration, EN/ES/CA, both themes,
  980/1200/1470 px and 100/125/150/200% user scale, plus live scale changes.
  They assert four equal visible buttons, icon loading, touch bounds, tooltips,
  accessible names and Enter/Space bindings. Behavioural tests invoke keyboard
  actions for new request/copy and exercise the selected-order Sales/shared-bag
  navigation path with anonymous and already-assigned source sales.
- Screenshots: `build/screenshots/replenishment-detail-actions/`.
  Physical keyboard/focus, touch and scanner checks remain unperformed.
- `git diff --check` passes. No migration, production database or local running
  application JARs were changed. External database checks remain for CI.

## Shipped

- `ReplenishmentPanel` exposes the four compact actions and unsaved product-only
  drafts. Clipboard feedback is a temporary check icon and localized tooltip.
- `CustomerOrderPickup`, the ticket bags and Sales request routing support an
  exact selected order in every state, with atomic delivery/persistence and
  snapshot protection. The existing all-received-orders flow is preserved.
- Local Lucide SVGs, EN/ES/CA tooltips, behavioural regressions and rendered
  layout/scale checks are included. Delivery is on the task branch pending PR review.
