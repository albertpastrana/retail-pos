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
- `./gradlew spotlessApply integrationTest --tests '*Replenishment*' --tests
  '*StockWelcome*'` passes all 32 focused tests. The scale matrix covers EN/ES/CA
  at 1/1.25/1.5/2 and 980/1200/1440px, including the history period and selected
  tab. UI action tests verify receive, deliver, and reopen without an archive
  step.
- Local `ciCheck` encounters
  `ReleaseNotesUiTest.keyboardReachesBothActionsAndHistoryAndEscapeClosesIt`:
  timed out waiting for keyboard/focus. The same isolated test fails unchanged
  in a clean detached `origin/main` worktree at `0f8bc1eb`; no unrelated fix is
  included here. Final `ciCheck --continue` passes formatting/checksum checks,
  test-lane coverage (371 assigned tests), fast tests (222, one skipped), and
  external database tests (17); Derby passes 129/130, with only this pre-existing
  focus failure. The overall local `ciCheck` command is therefore not green.
- MySQL/PostgreSQL verification used disposable containers on asserted isolated
  ports 23306/25432 via a temporary Gradle init script. They were removed with
  `docker compose ... down -v`. An initial init-script ordering mistake let
  Gradle override these URLs with the default local test ports; those runs were
  discarded and repeated with target assertions. Existing local test containers
  were not stopped or cleaned.
- Physical keyboard/touch/scanner hardware and a live till were not manually
  tested. Automated tests cover focusability, touch sizing, scanner-field and
  action flows; no stock movement or schema change is introduced.

## Shipped

Implemented on `task/replenishment-active-history` from `origin/main`, submitted
in PR #227. The inventory panel/repository now separate active work, awaiting
pickup, and history using existing rows and statuses. EN/ES/CA resources,
landing-screen counters, exports, and focused regression/UI coverage agree.
No unrelated original-worktree files are included.
