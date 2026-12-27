# Record customer order notifications

Captured: 2026-12-27

Related: `tickets/done/replenishment-active-history.md`

## Goal

Staff can record that a customer has been notified about a received order,
without changing its received/awaiting-pickup status.

## Context

- Record notification time and operator; expose a reversible action on received
  customer orders, a list indicator, and an Awaiting notification filter.
- This records an external call/message only; never send messages automatically.
  Do not require a channel or note.
- Preserve the mark on delivery. Clear it when reopening, returning to an earlier
  status, or changing/removing the customer, so a new receipt/customer is not
  treated as already notified. Existing rows start unnotified.
- Guard writes against stale state. Keep note/customer edits and pickup delivery
  working. No changes to stock or ordinary store replenishment.
- Add a new migration for Derby/MySQL/PostgreSQL and EN/ES/CA labels using existing
  screen/layout/theme patterns.
- Notification actions are immediate and disabled while note/customer edits are
  unsaved, with an explanatory tooltip. Saving or undoing those edits re-enables
  the action; recording an alert never silently discards draft changes.

## Done when

- Received customer orders can be marked and unmarked, with persisted timestamp
  and operator visible in details and a concise list indicator.
- Awaiting notification includes only received customer orders without a mark;
  awaiting pickup still includes both notified and unnotified orders.
- Ineligible/stale actions fail safely; receiving/delivery/reopening/customer
  changes and ordinary replenishments retain the specified behaviour.
- Automated database and UI tests cover these flows, translated layouts, migration
  upgrades and reruns. Formatting, focused checks and CI verification are recorded.

## Verification

- `spotlessApply` and 59 focused integration tests (`*Replenishment*`,
  `*CustomerOrderPickup*`, `*StockWelcome*`) pass.
- New database coverage runs on Derby, MySQL and PostgreSQL: existing-table upgrade,
  fresh Flyway migration, repeat migration preserving notifications, mark/undo,
  stale/ineligible writes, list/export filter parity, pickup-query metadata,
  customer/note edits, delivery and reopening.
- Automated offscreen notification UI coverage exercises sales/admin modes,
  EN/ES/CA, light/dark, 1/1.25/1.5/2 scales and 980/1200/1440 widths. It verifies
  mark/undo actions, counts, selected-tab visibility, action focusability/Enter
  binding, touch targets, viewport containment, and compact/full list indicators.
- Reviewed rendered CA light and ES dark notification screenshots under
  `build/reports/replenishment-screenshots/`. Reused the panel's viewport-tracking
  form container so the new detail action stays inside the visible column.
- Updated the export test's hand-built schema with the new nullable fields.
- External tests use disposable `pos-notification` containers on isolated
  23306/25432 ports, with asserted Gradle URL overrides. Existing `retail-pos`
  containers and databases on 13306/15432 are not touched.
- Physical keyboard/touch/scanner hardware and a live till are not manually tested.
- Initial full local `ciCheck --continue`: checksums, formatting, lane coverage,
  fast tests (225; one skipped) and external database tests (21) passed. Derby
  reported the existing release-notes keyboard/focus timeout, a scrolled-row
  assertion and an eventual 1 GB heap exhaustion. It also exposed V67 running
  against the stock-receiving test's partial schema: fixed by using the existing
  schema-scoped table-existence helper, consistently with prior migrations.
- The release-notes keyboard timeout reproduces unchanged on clean `origin/main`
  at `f3dcf5db`. The selected-row test passes in isolation on both branches.
- After that correction, notification tests on all three engines, the selected-row
  test and stock-receiving layout tests pass together. New Derby test databases
  are explicitly dropped after testing rather than retained for the whole suite.
- Final local `ciCheck --continue` completes without heap exhaustion: formatting,
  checksums, coverage and fast tests pass. Derby runs 178 tests with two failures:
  the confirmed baseline release-notes focus timeout and a customer-account layout
  edge assertion. The customer-account test passes in isolation on both this
  branch and clean `origin/main`; no customer-account change is included.
- Reusing the first run's disposable database state caused four external-suite
  assertions about an empty database/backup lease. Recreated only the isolated
  `pos-notification` containers and reran `externalDatabaseTest --rerun-tasks`:
  all 21 external tests pass. Removed those containers with scoped
  `docker compose ... down -v`; original local containers remain untouched.
- Overall local `ciCheck` is not green because of the recorded UI-suite failures.
  The complete PR #234 CI passes on implementation commit `7de6f959`: formatting,
  fast tests, Derby tests, MySQL/PostgreSQL tests and checks are all green.

## Shipped

Implemented on `feat/customer-order-notification` from current `origin/main`,
submitted in PR #234.
Replenishment entry/repository/panel, EN/ES/CA resources, V67/checksum, Gradle lanes
and automated regression coverage are included. No automatic messaging or stock
movement is introduced. Not merged to `main`; awaiting review approval.
