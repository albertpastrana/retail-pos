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
- Implemented and verified on `fix/parameterized-product-search`; commit, pull
  request and deployment remain pending.
