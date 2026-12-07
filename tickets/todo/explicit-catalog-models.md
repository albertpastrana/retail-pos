# Preserve explicit catalogue models across brand changes

Captured: 2026-12-07

Related: `tickets/done/edit-product-brand.md`, `tickets/done/rename-brand-across-products.md`

## Goal

Changing a display brand must not reinterpret a model. Java catalogue imports and
Python pricing helpers must select the same variants.

## Context

Implements steps 1 (audit findings 1 and 4) of the locally captured
`tickets/todo/hard-coded-business-rules-audit.md`. The user requested this and
barcode precedence as two independent PRs.

- Existing `FAMILY` is the authoritative brand-scoped model identity. Rebrand its
  namespace while preserving the stored model, even when reference text changes.
- Products without a family use the complete reference as their initial model;
  ordinary editing must never select a supplier parser from a display brand.
- Legacy eight-column TSV interpretation remains supported only at the import
  boundary. One packaged declarative profile file is shared by Java and Python.
  A ninth TSV column supplies an explicit model and overrides legacy inference.
- Keep `CatalogVariantModel` frozen for historical V36 migration compatibility;
  do not edit released migrations or rewrite existing family data.
- Update the completed brand tickets' historical decisions with this superseding
  contract. No schema change, fiscal change or new brand-management screen.

## Done when

- Brand rename/merge into and out of legacy names preserves stored models in
  products and fallback rows; clear/rebrand and reference-edit semantics are tested.
- Legacy TSV families still load, explicit models override profiles, and Python
  pricing and Java agree on shared representative fixtures.
- Existing family and brand persistence/rollback tests pass, with formatting and
  appropriate broader checks recorded below.

## Implementation and verification

CodeRabbit follow-up: preserve literal model identities when matching, prevent
description guesses from overriding explicit models, distinguish blank model
cells from omitted columns, align Unicode import whitespace, accept both
historical/current brand namespaces, and quote helper insertion batches. Keep
the physical-line TSV format: embedded newlines must be rejected before insertion.

All eight initial findings are addressed with regression checks. Explicit model
matching is exact; normalized legacy matches spanning multiple model identities
are rejected by the pricing CLI and left unmatched by invoice enrichment. Selene
description fallback can only use legacy rows or a compatible explicit model.
Shared import whitespace follows Python's Unicode whitespace policy. Rename
tests use models different from their references and exercise Unicode-padded
brands written by both current and V36 writers. Signed imports cover omitted,
nonblank and blank model cells on insert/update. Insertion batches use CSV quoting
for tabs/quotes and reject CR/LF because Java helpers consume physical lines.
`spotlessApply`, targeted tests and full `ciCheck` pass after these fixes (317
methods); fresh `audit-models` services were removed afterwards.

Second CodeRabbit review identified one further edge case: a blank-model clear
must remain cleared when a later signed update omits `model`. The signed update
now preserves a null family, with a blank-then-omitted regression. Targeted signed
import tests and formatting pass; final-head remote checks/review are required
before the user-authorized rebase merge.

- `CatalogFamily` preserves stored models in brand rename and product editing.
  `CatalogImportModel` and Python `catalog_models` share the packaged legacy
  profiles. All three legacy Java import helpers persist the explicit model;
  signed product imports accept `model` and preserve it on omitted-field updates.
- The helper integration test exposed obsolete Derby driver loading, a stale
  insert placeholder layout and engine-wide shutdown. The affected helpers now
  load the shipped driver, bind the current product columns and shut down only
  their own Derby database.
- `./gradlew spotlessApply` and targeted family, brand persistence/UI and signed
  import tests pass. A new helper test exercises insert, update, fallback reload,
  repeated reload and destructive import only on a disposable Derby database.
- Full `./gradlew ciCheck` passes with 317 registered methods, including shared
  Java/Python fixtures and Derby/MySQL/PostgreSQL. Containers were owned by the
  `audit-models` Compose project and removed afterwards.
- Initial broad verification failed when external services disappeared; another
  run against previously used fixtures failed baseline assertions. The final
  successful run used fresh disposable database services.
- Automated Swing checks cover product editor save/reload/reference edit/clear
  and brand dialog cancel/confirm in English/Spanish/Catalan, light/dark themes,
  and editor widths 480/600/1024/1280. No new labels or geometry were introduced.
- Manual full-application acceptance (keyboard/scanner and resulting
  replenishment/report views) remains pending; keep the ticket in todo until that
  acceptance. The PR contains the implementation and automated verification.
