# Quantities for replenishment and customer orders

Captured: 2026-12-31

Related: `tickets/done/replenishment-suppliers-and-sharing.md`

## Goal

Record requested units for store replenishments and customer orders, show what
to set aside when goods arrive, and include totals in supplier orders.

## Context

- Positive whole units, default 1, editable with keyboard and touch minus/plus.
- Existing requests become 1 unit and remain editable.
- Show units in the list and details in both sales and administration modes.
- Supplier preview, WhatsApp, text file and print sum identical catalogue product
  IDs without combining internal requests or leaking private details. Manual
  products remain separate because matching descriptions do not establish identity.
  Explicit internal-detail exports retain individual requests and their details.
- Receiving alerts show requested units per customer. Quantities are informational:
  no automatic stock reservation/deduction, allocation or partial-receipt tracking.
- Inspect customer pickup-to-sale integration so tickets use requested units,
  rather than silently charging for only one unit.
- Preserve existing status transitions and send confirmation boundaries.
- Receiving's existing automatic receipt matching now consumes whole requested
  quantities, customer orders first (ordered, then pending, oldest first within
  each status), and then ordered store replenishments with remaining units.
  Requests that do not fit remain open; no partial quantities carry between receipts.
  This prevents the same arriving units completing both a customer order and a
  store replenishment. Physical stock still changes only by actual received units.

## Done when

- Create, reload and edit quantities for both request types; invalid quantities
  are rejected without changing saved data.
- Existing requests migrate to 1; fresh, upgrade and repeat migrations work on
  Derby, MySQL and PostgreSQL.
- Supplier output totals only included requests for the exact same product;
  internal requests and optional customer/note details remain intact.
- Receiving review/alerts and customer pickup display the correct requested units.
- Focused persistence/export/UI tests, EN/ES/CA layout/theme checks, formatting
  and full `ciCheck` pass. Record untested physical hardware scenarios honestly.

## Verification

- Focused persistence, upgrade/repeat migration, receiving, export and pickup
  quantity checks pass on Derby, MySQL and PostgreSQL.
- Existing WhatsApp test doubles were updated for the quantity-aware save API.
- The local full-suite attempt exposed a release-notes keyboard-focus timeout.
  The same test also fails on untouched `origin/main` (`ab649c15`) in an isolated
  baseline worktree. No release-notes changes are included here.
- Full-suite rerun and Linux PR checks are pending. Offscreen checks do not prove
  real touchscreen/scanner use or live WhatsApp/printing handoffs.
