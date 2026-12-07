# Rename a brand across all products

Captured: 2026-12-06

Related: `tickets/done/edit-product-brand.md`

## Goal

A manager can correct a misspelt brand once, updating every product, price rule
and fallback catalogue row together.

## Context

Brand is free text in `PRODUCTS`, `PRICE_RULES`, `CATALOG_FALLBACK_PRODUCTS`
and `CATALOG_FALLBACK_PRICES`. Do not introduce a brands table or schema migration.

Decisions:

- Add Brands under Inventory, listing distinct names, product counts and search.
- Preview affected row counts before confirmation.
- One transaction updates all four tables and rebrands product/fallback family
  namespaces while preserving their stored models.
- Renaming to an existing brand warns that the merge cannot later be split by rename.
- If both brands have price rules, explicitly choose which rule to keep.
- Test that renames into/out of legacy supplier names do not reinterpret models.
  This supersedes the original parser-based contract; see
  `tickets/todo/explicit-catalog-models.md`.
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

PR: https://github.com/albertpastrana/retail-pos/pull/184

CodeRabbit follow-up decisions:

- Read price rules from the shared database on each lookup instead of using a
  process-local cache, so edits/merges on another till are observed immediately.
- Price lookup uses exact normalized brand spelling, matching rename selection.
  A database-collation-equivalent rule with a different spelling blocks moving
  an existing rule; the operator must choose that exact destination to merge.
- Validate Unicode-blank names and derived family lengths before confirmation.
- If connection cleanup fails after commit, report explicitly that the rename
  was saved; retain the original failure when cleanup fails after rollback.
- Apply the same exact-spelling policy to bulk price-rule counts and updates.
- Add brand-renaming search terms to the home workflow entry.

Second review decisions:

- Preserve the existing ASCII `trim()` policy for stored pricing identities,
  matching catalogue imports and rule creation. Unicode padding in legacy brand
  names remains part of their exact spelling; do not strip it only at read time.
  Newly edited/renamed input can still remove boundary Unicode whitespace.
- Bulk repricing reads explicit-rule membership after beginning a serializable
  transaction, preventing a concurrent rename from mixing old rules/new products.
- Reject NBSP-only and other Unicode-space-only rename targets as blank names.

Second-review fixes pass full local `./gradlew ciCheck` on fresh Compose
databases (304 registered methods). The database tests now preserve legacy
Unicode-padded rule identities through lookup/count/reprice. A dedicated test
guards the JDBC rule-membership read to require an active serializable update
transaction and verifies that explicit-rule products remain excluded while
default-rule products are updated. NBSP/figure-space/narrow-NBSP-only targets
are rejected before confirmation.

Third-review decisions: protect transaction setup in both rename and bulk
repricing, always attempt isolation restoration even if restoring auto-commit
fails, and retain cleanup exceptions without replacing an earlier operation
failure. Extend JDBC failure-injection coverage for setup and both cleanup calls.
`spotlessApply` and targeted brand/price-rule Derby tests pass, including failure
of transaction setup, auto-commit cleanup and both cleanup operations together.
The final remote checks/review are requested for this follow-up as well.

All seven initial CodeRabbit findings have corresponding fixes. Full local
`./gradlew ciCheck` passes on fresh Compose databases after these fixes (303
registered test methods). Added checks cover another connection saving a rule,
case/accent-equivalent MySQL rule collisions, exact-spelling price lookup/bulk
updates, Unicode blank input, both family-column limits and committed rename
reporting when restoring auto-commit fails. Updated remote CI/review is pending.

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
  Success logs per-table counts. Price-rule lookups read the shared database
  directly so all tills observe committed rule edits and merges.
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

## Shipped

Interactive acceptance was completed in the full application against a disposable
Derby database, as Manager, in Catalan. The navigation, search, row selection,
name input, rule-choice combo and confirmations were driven with OS-level mouse
and keyboard events, with database reads used to verify persistence afterward.

- Opened Brands from the application's home/catalogue navigation. Searching for
  `Masana` showed two products. Preview reported two products, one fallback
  product and one fallback price. Enter on the default Cancel left every row
  unchanged. Confirming renamed them to `Massana`; both product variants and
  the fallback variant now share `Massana|A100`, and prices remain 17.00.
- Tried `Origen prova` → `Desti prova`, each with its own rule. Cancel preserved
  the two brands and the 35%/NONE and 55%/95 rules. A second attempt selected
  the source rule with the keyboard, displayed the irreversible-merge warning,
  and confirmed. Both products now use `Desti prova`; the surviving rule is
  the explicitly selected 35%/NONE source rule. Both sale prices remain 17.00.
- Fixed Rename button sizing to derive its width from the current font/caption
  instead of retaining a constructor-time width. Inspected full-application
  screenshots at 1280×800 and 1024×768; translated actions fit.
- Existing database checks cover Derby/MySQL/PostgreSQL, both rule choices,
  rollback, exact spellings, permissions and rule changes from another till.
  English/Spanish/Catalan light/dark Swing checks pass, including the new
  application-font-scaling caption assertion.
- All 12 previous CodeRabbit review threads were resolved. The final review's
  optional combined-failure test-matrix suggestion is not a functional blocker.
  PR #184 carries CI verification for this final visual acceptance adjustment.

Only synthetic local test data was changed; no store database was used.
