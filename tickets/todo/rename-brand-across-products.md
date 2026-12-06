# Rename a brand across all products

Captured: 2026-12-06

Related: `tickets/todo/edit-product-brand.md`

## Goal

A manager can correct a misspelt brand once, updating every product, price rule
and fallback catalogue row together.

## Context

Brand is free text in `PRODUCTS`, `PRICE_RULES`, `CATALOG_FALLBACK_PRODUCTS`
and `CATALOG_FALLBACK_PRICES`. Do not introduce a brands table or schema migration.

Decisions:

- Add Brands under Inventory, listing distinct names, product counts and search.
- Preview affected row counts before confirmation.
- One transaction updates all four tables and recomputes product/fallback families.
- Renaming to an existing brand warns that the merge cannot later be split by rename.
- If both brands have price rules, explicitly choose which rule to keep.
- Test renames into/out of hard-coded `CatalogVariantModel` brand conventions.
- Restrict visibility and execution to managers/administrators; log old/new names
  and per-table counts as a generic flow event.
- Use existing role IDs for the built-in manager/admin grant so older databases
  gain access without a data migration; other roles remain denied.
- Prices are unchanged. Renaming does not rewrite signed import source files.

## Done when

- Renamed products show the new name in product editing, sales search, replenishment and reports.
- Families are recomputed and variants group consistently.
- Price rules follow the rename; merges warn and resolve price-rule conflicts.
- A forced mid-transaction failure changes no rows.
- Non-managers cannot see or execute the action.
- Derby, MySQL and PostgreSQL cover rename, merge, conflict and rollback.
- Labels and keyboard operation work in English, Spanish and Catalan at supported sizes.

## Implementation and verification — 2026-12-06

Implemented on `edit-and-rename-brands`, using an isolated worktree to preserve
unrelated local work.

- `BrandsPanel` is available under Inventory and in the home workflow catalogue.
  It lists brands from all four tables (including fallback-only brands), with
  product counts, literal text search, selection and a Rename action.
- The flow previews source row counts, warns for merges and explicitly chooses
  the surviving price rule. Final confirmation defaults to Cancel.
- `BrandService` checks the current user's manager/admin role and permission at
  read, preview and execution. Built-in roles gain access on older databases
  without modifying stored role XML or adding a migration.
- A serializable transaction revalidates the preview, updates all four tables,
  recomputes both families with `CatalogVariantModel`, and preserves prices.
  Success logs per-table counts and invalidates local price-rule caches.
- Exact stored spellings are checked in Java and rows updated by primary key,
  avoiding MySQL's case/accent-insensitive collation changing other spellings.
- Integration checks pass on Derby, MySQL and PostgreSQL for rename, merges,
  both price-rule choices, preserved prices, case/accent handling, stale previews,
  permissions and rollback after a forced failure at the final table update.
  A separate test checks entering/leaving special brand model conventions.
- Swing tests cover search/empty results, selection, translated layouts,
  cancellation, confirmation and safe default-button behaviour. English,
  Spanish and Catalan, light/dark, and widths 640/1024/1280 are covered.
- Full `./gradlew ciCheck` passes on fresh Compose databases; containers were
  stopped and removed with `docker compose down -v`. Earlier full-suite retries
  on reused databases failed fresh-install/terminal assertions; recreating the
  test containers resolved those failures.

Parked back in todo for manual acceptance: navigate from Inventory into Brands,
exercise rename/merge/conflict by keyboard at supported display scales, and
inspect resulting products in sales search, replenishment and reports. The
automated control/dialog checks and screenshot inspection do not claim a manual
full-application walkthrough. PR publication and CI/CodeRabbit review were
requested after implementation; review outcomes will be recorded here.
