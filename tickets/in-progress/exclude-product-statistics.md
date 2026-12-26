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
  existing products and a second migration run; checksums and ciCheck pass.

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
- Full verification is being repeated with `--continue` to exercise every lane.
  External tests use isolated disposable Compose project `product-statistics`,
  ports 23306/25432, and a temporary Gradle init script overriding only test URLs.
  The existing `retail-pos` containers and their data are not used or removed.
