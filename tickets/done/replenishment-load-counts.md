# Avoid loading replenishment rows just to count them

Captured: 2027-01-02

Related: `tickets/done/replenishment-active-history.md`

## Goal

Reduce the work needed to load and search replenishment/customer orders without
changing visible rows, counters, supplier grouping, exports, or stock behaviour.

## Context

Implementation started from `origin/main` on `perf/replenishment-counts`.

- Each panel refresh currently loads full historical rows for status counters,
  plus another full list for supplier counters when a supplier is selected.
- Replace those auxiliary lists with SQL aggregates, sharing the list filters.
  When all suppliers are visible, derive supplier counts from the visible list
  in one pass instead of querying or rescanning it for each supplier.
- Omit the text predicate entirely for null/blank searches. Preserve existing
  contains-search semantics, joins, history date boundaries and export ordering.
- Suppress the supplier-change reload during activation's filter reset: activation
  already loads the list explicitly once all filters are ready.
- No migration, speculative index, pagination, asynchronous connection/lifecycle
  change, new labels, or layout redesign belongs to this first optimization.
- Measure structural query/result-volume improvements with automated regression
  coverage; do not claim a production latency improvement without measurements.

## Done when

- List, export and aggregate counts agree across text, type, status, supplier,
  notification and history-period filters, including empty results.
- Panel refreshes materialize only the visible entries; counter queries return
  aggregate values and have no sorting or creator/notifier joins.
- Automated panel checks retain translated counts, filters, selection and layout
  behaviour in sales/administration modes.
- Formatting, focused tests and broader relevant checks have been run and their
  outcomes and any untested manual scenarios are recorded.

## Verification

- `ReplenishmentCountsIT` passes on Derby, MySQL and PostgreSQL. It compares
  aggregate/list/export results for all nine status filters, both request types,
  null/blank/text/phone searches, assigned/unassigned/missing suppliers, notified
  orders, empty results and inclusive history-date boundaries.
- A JDBC result-row probe verifies that adding 1,000 historical requests still
  returns one row for status counts, only supplier groups for sidebar counts,
  and only active entries for the active list. Blank counts have no joins,
  text predicates or sorting; text counts omit creator/notifier joins and sorting.
- The new panel regression verifies one list fetch per activation/supplier
  change, status counts scoped to that supplier, and sidebar counts that still
  cover all suppliers. Existing WhatsApp test doubles implement the new count
  methods without introducing a real database dependency.
- Reviewed rendered history captures in EN/ES/CA, including 980px Catalan
  administration/light and 1200px Spanish sales/dark. Layout and labels are
  unchanged. Physical keyboard/touch/scanner and production latency are untested.
- The first broad focused run exposed three WhatsApp test-double failures after
  adding count methods; those doubles were updated and all six WhatsApp tests
  passed in the subsequent focused run and full verification.
- `./gradlew spotlessApply` and `git diff --check` pass. Full
  `./gradlew ciCheck --continue` passes formatting, migration checksums, test-lane
  coverage, fast tests (262 tests, one skipped), external database tests (33 tests)
  and 235/236 Derby tests, including all replenishment tests.
- The only full-suite failure is
  `ReleaseNotesUiTest.keyboardReachesBothActionsAndHistoryAndEscapeClosesIt`:
  timed out with no active/focused window. The same isolated test fails on
  unchanged `origin/main` at `bc98c053` in a clean detached worktree. Overall
  local `ciCheck` is therefore not green; no unrelated focus fix is included.
- External tests use disposable local Compose containers owned by the
  `replenishment-performance` project and unique temporary schemas. No production
  database or original-worktree local files are accessed. Containers and their
  volumes were removed with `docker compose -p replenishment-performance down -v`.

## Shipped

Implemented on `perf/replenishment-counts` from `origin/main`. The repository now
shares list/count predicates, skips blank text searches and returns SQL aggregates
for auxiliary counts. The panel materializes only its visible list, counts visible
suppliers in one pass, and avoids the activation filter-reset reload. Cross-engine
query-volume/parity and panel refresh regressions are assigned to CI test lanes.
No schema, production database, translations, layout, or export scope changes.
