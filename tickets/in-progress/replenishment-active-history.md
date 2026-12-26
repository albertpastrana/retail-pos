# Separate active replenishment work from history

Captured: 2026-12-26

Related: `tickets/done/separate-store-replenishment-and-customer-orders.md`

## Goal

Received store replenishments stop accumulating alongside customer orders that
still need handing over, without another archive action or lost history.

## Context

- Default to active work: pending, ordered, and received customer orders.
- Show Pending, Ordered, Awaiting pickup, and History alongside Active.
- Awaiting pickup contains only received entries with a customer. History
  contains received store replenishments and delivered customer orders.
- Keep existing statuses, timestamps, stock behaviour, and reopening actions.
  Existing rows participate immediately; no migration or data rewriting.
- History supports the existing text/supplier search and an updated-date period
  filter (all dates, last 30/90/365 days), also respected by exports.
- Landing-screen customer-order counts include received orders awaiting pickup.

## Done when

- Receiving a store request removes it from active work automatically.
- Receiving a customer order keeps it active and awaiting pickup until delivery.
- History includes existing completed entries, supports searching/date periods,
  and allows reopening; list counts and exports agree with their filters.
- Automated database/UI coverage verifies both request types, landing counts,
  filtering and transitions, and EN/ES/CA light/dark layouts.
- Formatting and focused checks pass; broader automated verification has no new
  failures. Untested physical keyboard/touch scenarios are recorded, not delivery
  blockers.

## Verification

- Automated Derby checks cover request-type/status partitioning, receive/deliver/
  reopen transitions, existing historical rows, inclusive updated-date boundaries,
  text/type/supplier filtering, and date-filtered export parity.
- Automated offscreen UI checks cover sales and administration, EN/ES/CA,
  light/dark, narrow/wide layouts, searchable history and period counts. The
  selected tab is scrolled fully into view on narrow layouts. Representative
  history captures in `build/reports/replenishment-screenshots/` were reviewed.
- Local `ciCheck` encounters
  `ReleaseNotesUiTest.keyboardReachesBothActionsAndHistoryAndEscapeClosesIt`:
  timed out waiting for keyboard/focus. The same isolated test fails unchanged
  in a clean detached `origin/main` worktree at `0f8bc1eb`; no unrelated fix is
  included here. Remaining lanes are being run with `--continue`.
- Physical keyboard/touch/scanner hardware and a live till were not manually
  tested. Automated tests cover focusability, touch sizing, scanner-field and
  action flows; no stock movement or schema change is introduced.
