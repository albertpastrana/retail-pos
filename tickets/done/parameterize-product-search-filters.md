# Parameterize product search filters

Captured: 2026-12-06

Related: `tickets/done/security-sql-injection.md`

## Goal

Product reference searches accept apostrophes as data and cannot change SQL structure.

## Context

The operator reported an SQL failure after entering an apostrophe in the product
reference search. QBFBuilder currently renders input into SQL through
DataWriteUtils, whose backslash quote escaping is incompatible with Derby and
standard PostgreSQL strings. StaticSentence executes those filters as text.
The exact reported incident is not present in the available recent local logs.

Replace QBF execution with JDBC prepared statements for every existing QBF caller,
preserving comparator, multi-term contains, category descendant and barcode
zero-padding semantics. No schema or visual changes. Other in-progress tickets
belong to existing work and are left with their owners; this fix uses an isolated
worktree based on origin/main.

## Done when

- Apostrophes and injection-shaped input execute safely and only match intended rows.
- Contains searches still require all terms, independent of case and term order.
- Category lists, barcode alternatives, scalar comparisons and null filters retain their behaviour.
- Regression coverage exercises actual QBF statement execution on isolated databases.
- Formatting and relevant regression checks pass; any missing engine or manual verification is recorded.

## Verification

- Reproduced the old apostrophe failure in isolated in-memory Derby by executing
  the legacy comparator expression: `UPPER(REFERENCE) LIKE UPPER('%\'%')`,
  which fails with SQLState `42X01`.
- `./gradlew spotlessApply`: passed.
- Targeted `ProductFilterTest`, `ProductSearchIT` and
  `DataLogicSalesPersistenceIT` checks: passed.
- `./gradlew ciCheck`: passed, including all 290 assigned integration tests
  across the fast, Derby and external-database lanes.
- ProductSearchIT runs the production catalogue reference filter, sales product
  list variants and ticket-list filter against Derby, MySQL and PostgreSQL.
  Coverage includes single apostrophes, stored quoted references, injection-shaped
  input, term order/case, category IN lists, padded primary/alternate barcodes,
  blank/cleared filters, pagination, numeric/boolean/date values and null predicates.
- External tests used disposable Compose project `pos-product-search-test` on
  loopback ports 13306/15432. Fixtures are rolled back; containers were removed
  with `docker compose -p pos-product-search-test down -v`.
- No production database was accessed. The original deployed screen has not
  been manually retested; the fix is verified through its actual query boundary.

## Shipped

- QBFBuilder collects raw values separately from SQL placeholders.
- QBFCompareEnum binds multi-term, prefix, category and barcode values without
  SQL literal escaping; barcode OR alternatives are grouped within other filters.
- StaticSentence executes QBF queries as JDBC PreparedStatements, including
  timestamp binding. All three production QBF call sites are covered.
- Regression checks live in ProductSearchIT and ProductFilterTest, with the
  new engine checks assigned to the existing Gradle test lanes.
- PR: https://github.com/albertpastrana/retail-pos/pull/185.
- After rebasing onto current main, all CI lanes passed with 299 assigned tests.
- CodeRabbit identified a PostgreSQL LIKE backslash regression. Contains/prefix
  queries now use explicit `ESCAPE '!'` and double literal exclamation marks in
  bound patterns, preserving `%` and `_` wildcard behaviour. Regression cases
  distinguish stored backslashes from unescaped text, including a trailing
  backslash and literal exclamation marks, on all three engines.
- Deployment remains pending.

## Pull request review

- CodeRabbit completed its review of the query change and confirmed the
  backslash fix at `92d1c71`; its only actionable review thread is resolved.
- All CI jobs passed at `92d1c71` after retrying a Maven Central HTTP 429
  dependency-download failure.
- Incorporated the subsequent brand-workflow changes from main; the test-lane
  count now combines main's 304 tests with the three product-search engine tests.
