# Warn about other pending customer orders during receiving

Captured: 2027-01-02

Related: `tickets/done/receipt-whatsapp-notifications.md`

## Goal

When receiving covers a customer's order, show whether that customer still has
other uncovered orders, including products absent from this receipt.

## Context

- Add a read-only notice to the existing customer cards in receipt review.
- Include PENDING and ORDERED requests, including manual/unlinked requests.
- Exclude all requests covered by this receipt, received/delivered/cancelled
  requests, store replenishments and requests belonging to other customers.
- Show quantities and product/reference or manual description.
- Do not change WhatsApp text, links, notification actions, allocation or posting.
- No migration or live database access.

## Done when

- A covered order plus another uncovered request shows a clear notice and details.
- No notice appears if all of that customer's requests are covered.
- Automated database tests verify filtering and read-only behaviour.
- Automated UI tests cover EN/ES/CA, both themes, supported scales, resize and
  unchanged notification-action scope.

## Verification

- `./gradlew spotlessApply` and `spotlessCheck verifyTestLaneCoverage fastTest`
  pass: 262 fast tests, one skipped.
- Focused `derbyTest` passes nine tests across `ReceiptNotificationIT.derby`,
  `ReceiptNotificationsUiTest`, `StockReceiving*` and `StockSession*`.
- `ReceiptNotificationIT.mysql` and `.postgres` pass on disposable, isolated
  `pos-pending-orders` containers using ports 23316/25442, with asserted Gradle
  URL overrides. Containers and their volumes were removed with scoped
  `docker compose down -v`. No shop database was accessed.
- Database coverage checks same-product shortages, products absent from the
  receipt, manual requests, quantities, other-customer/store/history exclusion,
  all-covered/empty cases, repeat reads and unchanged receipt allocation,
  stock, notification marks and statuses.
- Automated receipt-review card layouts cover EN/ES/CA, light/dark, scales
  1/1.25/1.5/2, and widths 600/980. Existing action focusability/keyboard
  assertions and notification-scope checks pass. The integrated receiving
  layout test includes an unrelated manual request for a covered customer.
- Rendered screenshots: `build/reports/receipt-notifications/*-review-cards.png`;
  Catalan light and dark scale-1 captures inspected. No physical keyboard,
  touch/scanner or live WhatsApp interaction was tested.
- Initial test runs exposed a too-broad all-covered fixture (it also included
  a different customer) and missing columns in the lightweight layout schema;
  both fixtures were corrected. The URL assertion stopped an initial external
  run before database access; execution-time overrides then passed.

## Shipped

Implemented on `feat/receiving-other-pending-orders` from `origin/main` bc98c053.
`StockSessionRepository.pendingCustomerOrders` loads read-only context for
covered customers in a single review-only query, excluding every request
covered by this receipt. `StockReceivingPanel` supplies it separately to
`ReceiptOrderReviewPanel`, which shows a bold localized notice and pending
quantities/product details. Existing allocation, posting, WhatsApp and
notification behaviour is unchanged. No migration.
