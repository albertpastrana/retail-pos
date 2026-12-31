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
- Receiving alerts show requested units per customer. No persistent stock
  reservation/allocation or partial-receipt tracking is added; requested units
  do not deduct physical stock.
- Customer pickup-to-sale uses requested units rather than charging for only one.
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
  and every `ciCheck` gate pass on a supported test platform. Record untested
  physical hardware scenarios and platform-specific failures honestly.

## Verification

- Focused persistence, upgrade/repeat migration, receiving, export and pickup
  quantity checks pass on Derby, MySQL and PostgreSQL.
- Existing WhatsApp test doubles were updated for the quantity-aware save API.
- The local full-suite attempt exposed a release-notes keyboard-focus timeout.
  The same test also fails on untouched `origin/main` (`ab649c15`) in an isolated
  baseline worktree. No release-notes changes are included here.
- Local `ciCheck --continue` also encountered a native macOS AWT/JVM crash.
  The external database lane passed all 27 tests; the fast lane, checksum,
  formatting and lane-coverage tasks passed. This is not a clean local full run.
- All Linux PR gates passed for code commit `568518a9`: `spotless`, `fast-tests`,
  `derby-tests`, `external-database-tests` and `check` (including launcher checks).
  Evidence: https://github.com/albertpastrana/retail-pos/actions/runs/53031625529
- Automated sales/admin flows cover create/reset, editing, undo and saving units
  with status transitions; customer cards, receipt review/notification details,
  supplier scope/privacy and pickup ticket/manual-reminder quantities are checked.
- EN/ES/CA light/dark layouts and rendered screenshots cover the concrete
  replenishment form/detail/list and receiving flows. Quantity controls are
  checked at 1/1.25/1.5/2 scales with keyboard entry and touch-sized buttons.
  Representative CA sales and ES dark administration screenshots were inspected.
- Offscreen checks do not prove real touchscreen/scanner use, live focus
  behavior or WhatsApp/printing handoffs. Those manual scenarios remain untested,
  not delivery blockers. Disposable Compose containers were stopped and removed.

## Shipped

Implemented on `feat/replenishment-quantities`, PR
https://github.com/albertpastrana/retail-pos/pull/256 (not merged).
V68 persists positive requested quantities with an existing-row default of 1.
Inventory capture/details/list, supplier text totals, receiving matching/review,
customer cards and pickup-to-sale preserve quantities. Operator documentation and
CA/ES/EN strings are updated. No unrelated original-worktree files are included.
