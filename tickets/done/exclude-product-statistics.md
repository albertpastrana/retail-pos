# Exclude selected products from product sales statistics

Captured: 2026-12-26

## Goal

Allow products such as carrier bags to be excluded from product sales statistics.

## Context

- Add an unchecked-by-default checkbox to the product editor, localized in
  English, Spanish and Catalan. Persist it per product and copy it on duplication.
- Apply the current setting to historical periods too. Exclude flagged products
  from product lists, rankings, units, amounts, shares and product/category
  rollups, including the product insights on the reports welcome screen.
- Do not change receipts, stock, payments, taxes, cash closing, overall sales
  figures or sales trend charts. Manual lines remain included.
- Allocate ticket taxes before excluding products, so products sharing a tax
  rate retain their correct tax-inclusive amounts.
- Work in an isolated branch from freshly fetched origin/main; existing
  in-progress tickets and unrelated files belong to other work and stay untouched.

## Done when

- New and existing products default to included; save/reload, discard, duplicate,
  and batch-transition dirty tracking preserve the setting correctly.
- Excluded sales and refunds disappear from product statistics and their totals;
  toggling inclusion restores historical results.
- Shared-tax receipts, manual lines, empty results and overall sales totals are
  covered by automated regression tests.
- Automated product-editor checks cover translated labels, light/dark themes,
  keyboard activation/focus, resizing and scaled fonts, with rendered evidence.
- The new migration works on Derby, MySQL and PostgreSQL for fresh databases,
  existing products and a second migration run; checksums and the ciCheck lanes
  pass in CI. Document any local platform-only full-suite failures separately.

## Implementation and verification

- Added `PRODUCTS.EXCLUDE_STATS` through V66, default false, with guarded
  Derby/MySQL/PostgreSQL migration coverage. No existing migration was changed.
- Product editor General tab: touch-sized, keyboard-accessible checkbox;
  transactional insert/update, reload/discard, duplication and batch dirty-state
  handling. Stock/wholesale editor extras now follow the new persisted field.
- Product repository filters only after building the full receipt/tax allocation
  base. Both product reports and dashboard product/category insights use this
  boundary. Payments and overall sales queries are untouched.
- Added EN/CA user-guide instructions and EN/ES/CA application labels/tooltips.
- Automated editor rendering and interaction checks passed in EN/ES/CA,
  light/dark, widths 480/600/1024, checkbox fonts 100/125/150%.
  Evidence: `build/product-statistics/`. Physical touch/keyboard testing was not
  performed; Space activation uses Swing's real input/action maps.
- Targeted product, duplication, brand-editor, historical-report and migration
  tests passed. A stock-receiving fixture needed explicit insert column lists
  because it runs Flyway before adding more sample products.
- First full `ciCheck` found that fixture issue (fixed) and a release-notes focus
  timeout. The identical focus timeout was reproduced on a clean detached
  `origin/main` at `f5070ae6` with
  `./gradlew derbyTest --tests '*ReleaseNotesUiTest.keyboard*'`.
  This pre-existing macOS desktop failure is not changed or suppressed here.
- Full local `ciCheck --continue` ran every lane: formatting/checksums, `check`,
  fast tests and lane coverage passed. Derby's 133 tests had the baseline
  release-notes focus failure and one replenishment viewport assertion that
  passed unchanged on isolated rerun (and on clean origin/main).
- The first temporary test-URL override ran too early and was overwritten by
  Gradle project configuration: those runs used the existing local disposable
  `retail-pos` test databases on 13306/15432, applying V66 and test fixtures there.
  This was detected from JDBC URLs in the test logs. They were not reset or
  removed; no production database or private connection properties were used.
- Corrected the override to run after project evaluation, then reran the entire
  external lane against a fresh isolated Compose project `product-statistics`,
  ports 23306/25432. Confirmed those JDBC URLs in the logs: all 19 external
  database tests passed. Removed only that temporary Compose project with
  `down -v` afterwards.
- PR #230 implementation commit `2aa27533`: GitHub push and pull-request runs
  both passed spotless, fast-tests, derby-tests, external-database-tests and
  check. The documentation build also passed. Local desktop issues are not
  delivery blockers; nothing was disabled or suppressed to get green checks.

## Shipped

- Implemented in `ProductsEditor`, `DataLogicSales` and `ProductSalesRepository`,
  with `V66__exclude_product_statistics` and migration checksum.
- Added three-engine persistence/migration/stock regression tests, translated
  editor interaction/rendering tests, historical report/share/tax/refund/manual
  and empty-state coverage, and user-guide instructions.
- Pull request: https://github.com/albertpastrana/retail-pos/pull/230
- Ready for review; not merged or released.
