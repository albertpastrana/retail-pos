# Accent-insensitive customer search

Captured: 2026-12-31

Related: `tickets/done/customer-search-create-flow.md`

## Goal

Find customers by name regardless of accents in both the customer screen and
the shared customer finder.

## Context

Implementation branch: `fix/customer-search-accents`.

- Normalize comparison text in Java using Unicode decomposition, removal of
  combining marks and locale-independent case folding. Preserve stored names.
- Match name fragments in either direction (accented query or accented name),
  including decomposed Unicode, ü/u, ç/c and ñ/n.
- Keep phone matching, active/debt filters, database name ordering, and existing
  SQL LIKE name wildcards (`%` and `_`). No schema migration or UI layout changes.
- Read candidates after SQL active/debt filters, then compare in Java for the
  same behaviour on Derby, MySQL and PostgreSQL. Measure a representative
  customer-list workload; do not introduce a cache with stale-name risk.
- Work in an isolated branch from fetched `origin/main`; leave existing tickets
  and unrelated local files untouched.

## Done when

- Both search entry points find accented/unaccented names with mixed case,
  fragments and decomposed Unicode, without changing displayed names.
- Phone, blank/null queries, wildcards, name ordering and active/debt filters
  have regression coverage.
- Targeted tests pass on Derby, MySQL and PostgreSQL; automated customer
  screen/finder regression checks pass.

## Verification

- `./gradlew spotlessApply` and `./gradlew check verifyTestLaneCoverage` pass.
- `derbyTest --tests com.openbravo.pos.forms.CustomerSearchIT.derby` and
  `externalDatabaseTest --tests 'com.openbravo.pos.forms.CustomerSearchIT.*'`
  pass (three database scenarios, none skipped).
- `fastTest` passes: 228 tests, one pre-existing conditional skip.
- Targeted `derbyTest` passes: 28 tests across `CustomerSearchIT`,
  `CustomerFinderUiTest`, `SaleCustomerActionsTest`,
  `CustomerAccountNavigationTest` and `ReplenishmentPanelLayoutTest`.
- Search tests exercise both real data methods with en/es/ca/tr default locales,
  accent folding in both directions, composed/decomposed names, phone fragments
  and formatting, wildcard/literal punctuation, empty/null queries, result-order
  agreement, active/debt filtering, preserved fields and searches after renaming.
- Existing automated Swing checks cover the customer screen, finder, creation,
  sales assignment, account navigation and replenishment layout. Finder tests
  check en/es/ca, light/dark, 100/125/150/200% scales, focus, keyboard bindings and
  translated-label fit. No Swing components, text or geometry changed.
- A local Derby workload with 5,010 fixture customers completed ten searches
  across both methods in 112–162 ms (about 11–16 ms/search); this is not a
  benchmark of a remote shop database or network.
- Shared finder entry points inspected: sales, receipt editor, ticket search,
  replenishment creation and replenishment details. Full receipt/ticket-search
  flows and physical keyboard/scanner/touch use were not manually exercised.
- macOS emitted native AWT accessibility warnings during UI tests, without
  test failures. Compilation/Gradle also report existing deprecation warnings.
- Only temporary Derby and localhost Compose test databases were used; inserted
  customers are rolled back. Compose containers were stopped and removed with
  `docker compose down -v` after the external-database tests.

## Shipped

`DataLogicCustomers.java` now shares a Java Unicode-normalized name comparison
between the customer screen and finder, preserving database name ordering and
SQL active/debt filtering. Phone searches and original stored/displayed names
remain unchanged. No schema migration, new dependencies or UI changes.

Regression coverage lives in `CustomerSearchIT.java`, registered in the Derby
and external-database test lanes in `build.gradle.kts`.
