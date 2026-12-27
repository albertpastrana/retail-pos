# Notify customers from stock receipts

Captured: 2026-12-27

Related: `tickets/done/customer-order-notification.md`, `tickets/done/batch-stock-receiving.md`

## Goal

Before posting a receipt, staff can review matching customer orders, open
WhatsApp with a configurable generic message and explicitly stage notification
marks from customer cards. Confirmation persists stock, received status and
checked notification marks atomically; the post-receipt worklist handles any
customers still unnotified.

## Context

- Start from origin/main at e0f1dd8b. Reuse existing notification metadata and
  stale-write guards; notification is separate from pickup/delivery.
- Group the summary by customer, with product details, current phone, and
  explicit Open WhatsApp and Mark notified actions. Closing leaves unnotified
  orders available in Replenishment / Awaiting notification.
- One plain message shared by the shop, editable in Configuration; no template
  variables or product/customer interpolation. Use the existing RESOURCES table,
  strict writes and uncached reads. No schema migration is necessary.
- Use the same message for received-order WhatsApp actions in Replenishment.
  Other customer-contact links remain generic.
- Unlinked manual requests are not auto-received. Match ordered product requests
  first, then pending linked customer requests (the user may physically receive
  an order that was never marked ordered). Receive oldest requests first, at most
  one request per received unit; store replenishment arrival does not reserve a
  customer unit. Return the exact affected IDs from the posting transaction.
- Opening WhatsApp never marks notifications. Explicit confirmation records the
  displayed customer's included unnotified orders atomically, guarded against
  stale versions. Existing undo notification remains in Replenishment.
- Updated after the local preview: show customer-order matches during receipt
  review, before confirmation, not only in the final summary. This is read-only:
  no receipt, order or notification state changes until confirmation.
- Review uses customer cards and labels, not selectable text fields. Each card
  offers Open WhatsApp and an explicit Already notified checkbox for requests
  covered by the incoming units, including pending linked customer requests.
  Requests without enough units remain visible but cannot be notified here.
- Opening WhatsApp never checks the box automatically. Checked notification
  intent is kept in the current receipt draft and persisted atomically with
  receipt confirmation, including the operator/time. Cancelling leaves database
  stock/order/notification state unchanged. Draft checkboxes are not persisted
  across application restarts; their label explicitly says "save on confirmation".
- Posting revalidates the exact request/customer/status/version of checked
  requests and that incoming units still cover them. Stale or uncovered marks
  roll back the entire post instead of being silently dropped.
- No scan-time popups/indicators.
  Missing/invalid phones are explained; existing customer editing remains the
  place to correct contact details. No automatic messages or WhatsApp API.
- Cross-engine coverage exposed the receiving repository's existing `LINES`
  alias as reserved syntax on MySQL. Rename it to `LINE_COUNT` in both session
  queries/readback so the receipt workflow works on that supported engine.

## Done when

- Posting reports only customer orders actually received by that transaction,
  grouped by customer, with product details and notification actions.
- Review displays matching customers/products and which requests will remain
  pending/ordered, before any stock change. Leaving or repeating review does not
  change data. The final posting transaction rechecks the actual matches.
- Partial deliveries never mark more customer requests received than units;
  failed/repeated posts do not produce a summary or duplicate stock.
- A configurable shared Unicode message survives reopening settings and is
  correctly encoded in WhatsApp links; failures are not reported as saved.
- Opening/cancelling WhatsApp changes no notification state. Explicit marking
  persists time/operator and does not deliver orders. Stale groups fail atomically.
- Replenishment uses the configured message for received customer orders and
  preserves generic contact links elsewhere.
- EN/ES/CA, light/dark, keyboard bindings, resize/touch sizing and failure/empty
  states have automated coverage. Record formatting and relevant CI checks.

## Verification

- Initial focused Derby receipt/notification tests pass, followed by the
  replenishment, pickup, stock-session/receiving regression subset and fast lane.
- Offscreen receipt summary screenshots are rendered under
  `build/reports/receipt-notifications/`; reviewed Catalan light and Spanish dark
  captures. Tests exercise grouped explicit marking, no implicit mark on
  WhatsApp handoff, invalid/missing phones, message-load failure, empty results,
  configuration dirty/save/reload state, translated labels and keyboard bindings.
- Full `ciCheck` ran against disposable `pos-receipt-notifications` databases on
  isolated ports 23316/25442, with asserted Gradle overrides. The existing
  `retail-pos` containers on 13306/15432 are not touched.
- The full run passed formatting, checksums, lane coverage and 225 fast tests
  (one skipped). Derby ran 192 tests: one new contact-route assertion was fixed
  by hiding the generic contact icon for received orders; the unrelated
  `ReleaseNotesUiTest.keyboardReachesBothActionsAndHistoryAndEscapeClosesIt`
  focus timeout reproduces in isolation on clean `origin/main` at e0f1dd8b.
  No release-notes code is changed.
- The initial external run exposed the MySQL alias above and a PostgreSQL test
  fixture using integer `1` for a boolean. Both are corrected. Final focused
  checks pass: nine Derby/UI/fallback tests and both new MySQL/PostgreSQL tests.
  Coverage includes exact receipt scope, partial arrivals/FIFO, failed/repeated
  posts, notification persistence/atomic stale-group rollback, shared Unicode
  message persistence and rollback, and EN/ES/CA light/dark layouts at
  1/1.25/1.5/2 scales.
- Final `spotlessCheck verifyTestLaneCoverage fastTest externalDatabaseTest`
  plus the affected Derby subset all pass: 225 fast tests (one skipped),
  56 affected Derby regression tests and all 23 external database tests.
  External tests ran on freshly recreated disposable databases. Removed only
  the isolated test containers/network with scoped `docker compose down -v`.
- No live WhatsApp message, physical scanner/touch/keyboard interaction or live
  shop database is used for verification.

## Shipped

Implemented on `feat/receipt-whatsapp-notifications` from origin/main e0f1dd8b.
Receipt posting returns the exact received customer-order IDs; the grouped
summary offers WhatsApp handoff and explicit atomic notification recording.
Configuration owns the shared plain-text message in RESOURCES without a schema
migration; received-order contacts in Replenishment reuse it. Generic customer
contact links remain unchanged. Includes EN/ES/CA resources and database/UI tests.
Submitted in PR #236. Pending pull-request review; not merged.

## Initial review-stage follow-up (superseded below)

- The receipt review now shows a read-only customer-order notice with names,
  products and the expected outcome before stock confirmation. Pending requests
  and ordered requests beyond the received quantity remain visible with an
  explicit explanation that they will not be marked received.
- Matching is read-only and FIFO for ordered requests. Posting still rechecks
  authoritative state, and WhatsApp/notification actions remain post-confirmation.
  A failed lookup is shown in the notice and disables confirmation until the
  review can be repeated successfully.
- Final follow-up checks pass: formatting, lane coverage, 225 fast tests (one
  skipped), seven affected Derby receipt/UI tests and both new cross-engine
  MySQL/PostgreSQL tests. Database assertions verify repeated review is read-only
  and its included IDs match the unchanged posting transaction.
- Automated layouts cover the new notice in EN/ES/CA and both themes at
  1/1.25/1.5/2 scales; rendered the actual receipt-review screen and inspected
  `build/receiving-ca-review.png`. Failure and empty-notice states are covered.
  Scoped disposable database containers have been removed again.

## Customer-card follow-up

- Replaced the review textarea with non-selectable JLabel customer cards. Each
  customer has Open WhatsApp and an explicit Already notified checkbox with a
  visible "saved on confirmation" explanation. Same-customer requests share one
  handoff; invalid phones and insufficient units disable the appropriate actions.
- Pending linked customer requests are now eligible after ordered requests, FIFO
  within each status and limited to the actual incoming units. This covers the
  user's observed pending-but-physically-received product. Pending store
  replenishments and unlinked manual requests remain unchanged.
- Notification checkboxes stage intent only. Confirmation locks and validates
  request/customer/status/version, receives the covered orders and records
  notification/operator/time in the stock transaction. Stale/uncovered requests
  roll back stock, statuses and notifications. Draft marks can be unchecked or
  explicitly cleared; they are not persisted across application restarts.
- Opening WhatsApp refreshes the included orders/current phone and never checks
  the box. When all received customer orders were marked during review, the
  redundant post-confirmation notification worklist is skipped.
- Formatting, lane coverage and 225 fast tests (one skipped) pass. Final focused
  coverage passes eight Derby receipt/UI tests plus both MySQL/PostgreSQL tests.
  The full 23-test external lane also passed during this follow-up. New assertions
  cover pending-order notification, quantity/customer/version races, atomic stock
  rollback, persisted notification metadata, explicit draft-only checkboxes and
  the absence of selectable text components in review cards.
- EN/ES/CA light/dark layouts and 1/1.25/1.5/2 scales pass. Reviewed the actual
  Catalan receipt-review screenshot and Catalan dark customer-card rendering under
  `build/reports/receipt-notifications/`. Confirmation stays beside the cards,
  rather than being pushed below them. Disposable database containers removed.
