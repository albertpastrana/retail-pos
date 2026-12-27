# Offer WhatsApp after manually receiving a customer order

Captured: 2026-12-27

Related: `tickets/done/receipt-whatsapp-notifications.md`

## Goal

After manually changing a pending or ordered customer request to received,
offer to open WhatsApp with the existing configured pickup message.

## Context

- Reuse the existing WhatsApp handoff and shop-wide message; no new template,
  automatic sending, notification marking, database changes or stock movements.
- Cover the detail next-step/status menu and saving an existing request form.
  Do not prompt on draft changes, new requests, already-received edits, delivery
  or reopening. Only offer after a successful write.
- Offer Open WhatsApp / Not now, defaulting safely to Not now. Closing or
  declining leaves the order received and unnotified.
- Only offer for an assigned customer with a valid WhatsApp phone. Missing or
  invalid phones remain handled by the existing customer-editing flow.

## Done when

- Successful pending/ordered-to-received changes offer the existing handoff;
  declining/closing never reverses receipt or marks notification.
- Failed/stale writes and other statuses or ineligible contacts never offer it.
- Automated tests cover both save paths, accept/decline and EN/ES/CA light/dark
  dialog rendering/keyboard defaults. Formatting and focused regression checks
  are recorded, and a task pull request is opened.

## Verification

- `spotlessApply`, `spotlessCheck` and `verifyTestLaneCoverage` pass.
- Full `fastTest`: 225 tests, one skipped, no failures.
- Focused `derbyTest` with `*Replenishment*`, `*CustomerOrderPickup*`,
  `*ReceiptNotifications*` and `*PickupMessage*`: all 59 tests pass.
- Both manual save paths cover pending/ordered receipt, accept/decline/window
  close, failed/stale writes, invalid/missing contacts and unrelated transitions.
  Opening WhatsApp cannot invoke notification recording.
- The database-backed sales flow explicitly declines the new prompt via its
  Enter action and verifies that receipt is already committed and remains
  unnotified before delivery. The initial broad run was stopped because this
  existing fixture did not yet dismiss the new dialog. A retry collided with
  the interrupted run's report files; the final serialized regression run passes.
- Dialogs are rendered and checked in EN/ES/CA, light/dark and 1/1.25/1.5/2
  scales: packed labels/buttons fit, actions are focusable with Enter bindings,
  Not now is the default, and touch targets are at least 48 scaled pixels.
  Inspected Catalan light and Spanish dark captures under
  `build/reports/order-received-whatsapp/`.
- No live WhatsApp sending, physical keyboard/touch/scanner test or real shop
  database changes. Original worktree files are untouched and excluded.

## Shipped

Implemented on `feat/order-received-whatsapp` from fetched `origin/main`.
`ReplenishmentPanel` offers the existing configured pickup-message handoff after
successful manual receipt; EN/ES/CA resources and two UI regression test classes
cover the change. PR #240 is open; not merged.
