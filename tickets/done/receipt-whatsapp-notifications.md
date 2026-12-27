# Notify customers from stock receipts

Captured: 2026-12-27

Related: `tickets/done/customer-order-notification.md`, `tickets/done/batch-stock-receiving.md`

## Goal

After posting a receipt, staff can separate received customer orders, open
WhatsApp with a configurable generic message, and explicitly record notification
without leaving the received-orders summary.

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
- Pending requests and unlinked manual requests are not auto-received. Match
  only ordered product requests. Receive oldest customer requests first, at most
  one request per received unit; store replenishment arrival does not reserve a
  customer unit. Return the exact affected IDs from the posting transaction.
- Opening WhatsApp never marks notifications. Explicit confirmation records the
  displayed customer's included unnotified orders atomically, guarded against
  stale versions. Existing undo notification remains in Replenishment.
- The first slice is the final receipt summary, not scan-time popups/indicators.
  Missing/invalid phones are explained; existing customer editing remains the
  place to correct contact details. No automatic messages or WhatsApp API.
- Cross-engine coverage exposed the receiving repository's existing `LINES`
  alias as reserved syntax on MySQL. Rename it to `LINE_COUNT` in both session
  queries/readback so the receipt workflow works on that supported engine.

## Done when

- Posting reports only customer orders actually received by that transaction,
  grouped by customer, with product details and notification actions.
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
