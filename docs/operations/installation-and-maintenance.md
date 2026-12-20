# Installation and maintenance

Configuration, catalogue imports, database resources and operational tools for Retail POS. Start with the [README](../../README.md) for the product overview, the [operator guide](../user/en/index.md) for shop workflows and the [development guide](../development.md) for builds, tests, CI and migration authoring.

Shell commands below run from the repository root unless stated otherwise. Catalogue/resource helper commands are source-checkout maintenance tools, not ordinary cashier actions.

## macOS application

For native macOS builds, open the DMG for your Mac (`arm64` for Apple Silicon,
`x86_64` for Intel), drag **Retail POS.app** to **Applications**, eject the disk
image, and open **Retail POS** from Applications. It can be kept in the Dock
like other Mac apps. Java 21 is included inside the app.

The initial native bundles are unsigned and not notarized. macOS may block a
downloaded copy; these builds do not yet have Developer ID/Gatekeeper approval.

The app uses the same `~/.retail-pos.properties` configuration as the portable
version. Logs are under `~/Library/Logs/Retail POS/`. Configuration and databases
are not stored inside the app. Quit the old application before installing or
opening the new one.

When a new version is available, the app can open its release page. Download the
new DMG, quit Retail POS, and replace the app in Applications. Native bundles do
not use the portable archive installer, even when `update.dir` is configured.

## Configuration

Locale, tax rates, receipt layout and shop details are configured per installation rather than baked into the build.

The app reads `~/.retail-pos.properties`. Existing installations using `~/openbravopos.properties` are migrated automatically. For a source checkout, `RETAIL_POS_CONFIG` can point to an alternative file. Copy the [tracked development template](../../dev.properties.example), which uses local Derby under `build/devdb` and on-screen devices, rather than relying on an existing shop configuration:

```sh
cp dev.properties.example dev.properties
RETAIL_POS_CONFIG="$PWD/dev.properties" ./start.sh
```

Open the configuration UI with `./configure.sh` or `configure.bat` from the application directory.

| Key | Purpose |
| --- | --- |
| `db.driver` / `db.URL` / `db.driverlib` | Database connection: Derby, MySQL or PostgreSQL. `db.driverlib` is optional for bundled drivers. |
| `user.language` / `user.country` | UI locale; translations live in `locales/`. |
| `machine.printer` | `screen`, or `epson:file,<path>` for a raw ESC/POS printer. See the [printer guide](../../escpos-printer.md). |
| `update.check` | Set to `false` to disable the startup update check. |
| `update.dir` | Directory containing local platform packages and matching `.sha256` files. |
| `update.url` | Compatible releases API endpoint; defaults to the project's latest GitHub release. |

The local file supplies the database connection and bootstrap settings. Operational preferences such as printer, display, locale and update-check preferences are stored by terminal identity in the shared database after registration.

Update checks run in the background and never prevent startup. When a newer stable release is found, the POS offers to install a verified local portable package and restart, or open the remote release page in the system browser. Native macOS bundles always use the release-page flow described above. Local portable updates replace only the application directory; configuration and databases remain external. Portable update diagnostics are written to `<install>.update.log`, while ordinary portable application logs live in `<install>/logs/`.

### Embedded-amount barcode devices

Ordinary product lookup takes precedence over embedded-amount formats, including
registered aliases and complete codes in the fallback catalogue. Fallback rows
still require the normal import confirmation; cancelling does not turn the code
into a synthetic ticket.

The legacy `250` external-ticket and `210` variable-price formats are **disabled
by default**. If a terminal uses such a device, explicitly enable its prefixes in
that terminal's local bootstrap properties file and restart the POS:

```properties
scanner.embedded.ticketPrefix=250
scanner.embedded.pricePrefix=210
```

Either setting may be omitted. Custom prefixes must be three ASCII digits and
the two prefixes must differ. These settings are local device integration
options, preserved when saving the local file; they are not shared database
preferences and are not exposed in the configuration UI. Remove/blank a setting
to disable its format. A full configuration reset also removes these opt-ins.

The supported layout is a valid EAN-13: three prefix digits, four item/ticket
digits, five amount digits in cents, and a valid check digit. Registered complete
codes retain their stored prices. Only unknown complete codes may create the
configured external ticket or use the seven-digit base product with an embedded
price. Invalid length, non-digits or a bad checksum use ordinary product lookup.
Invalid prefix settings disable that format; identical prefixes disable both.
Configuration diagnostics use `event=embedded_barcode_config_invalid`.

## First launch and upgrades

First launch against an empty database URL runs Flyway migrations and creates the schema. Default users have empty passwords: Administrator, Manager, Employee and Guest.

A database created by the old per-engine scripts is adopted on first launch: it is baselined at version 2, retaining the existing schema and seed data at that point and then applying later migrations. This does not bypass subsequent schema or data changes.

Derby databases still in the pre-10.7 file format are hard-upgraded at the same time. Older Derby versions cannot undo that conversion; take a copy of the database directory first. Review older product-attribute models, customisations and device integrations before an upgrade, rather than assuming every upstream installation is equivalent.

**Quit the POS before running database helpers.** Embedded Derby locks its database directory with `db.lck`; another process cannot use it concurrently. Before changing a real or remote database, identify the target, scope and backup or rollback path.

For migration development and test databases, see [Database migrations](../development.md#database-migrations) and [Full database verification](../development.md#full-database-verification).

## Shop LAN

For more than one till, run PostgreSQL on the Linux host and point each till at the same `db.URL`. Each terminal has its own printer, display, locale and operational preferences, stored by terminal identity in the shared database.

The tills share open sales, catalogue, stock, customers and cash data. If the PostgreSQL host or connection is unavailable, the other tills cannot sell. Do not synchronise Derby databases with Syncthing or git.

See [Two tills and the shop LAN](../user/en/use-cases/two-tills-and-lan.md), or [Dos caixers i LAN](../user/ca/use-cases/dos-caixers-i-lan.md) in Catalan, for the operator procedure and backup handling.

## Catalogue

There is one sellable SKU per barcode. Colour and size are part of the product row, not attribute sets. Variants can share a model family for assisted product creation; see [Product not found](../user/en/use-cases/product-not-found.md).

Catalogue source files are UTF-8 and tab-separated. Product and category files have no header; the price file has a header. Fields may be double-quoted, and the importer handles tabs or double quotes within quoted fields:

- `data/import-categories.tsv`: `id`, `name`, optional `parentid`.
- `data/import-products.tsv`: `id`, `reference`, `barcode`, `name`, `category_id`, `price_buy`, `price_sell`, optional `brand`, optional `model` (ninth column).
- `data/import-prices.tsv`: header followed by `barcode`, `reference`, `price_buy`, `price_sell`, `brand`, `source`.
- `data/import-reference-prices.tsv`: invoice costs with only a supplier reference, description, supplier, invoice and date.

Prices in the files are **before tax**. Imported products are assigned tax category `001`, whose rate is set under Stock → Taxes. The sales display uses `taxesincluded=true`, so prices are shown with tax.

`import-products.tsv` supplies the scan lookup loaded into the shared `CATALOG_FALLBACK_PRODUCTS` table. `import-prices.tsv` overlays costs in `CATALOG_FALLBACK_PRICES`, indexed by barcode and reference. Unmatched invoice lines remain in `import-reference-prices.tsv` for later reference-based imports. After updating `external-data/preus-cost-factures.csv`, regenerate the joins with:

```sh
python3 data/enrich-prices-from-invoices.py --write
```

Use the ninth `model` column for new catalogue data: it is authoritative even if
the brand or reference spelling changes. Eight-column legacy files use
`resources/catalog-reference-profiles.tsv`, shared by Java and Python, only when
importing. Stored `FAMILY` keys retain their model during brand changes; the
product editor never chooses a parser from the display brand. Without a stored
model, a manually created product starts with its whole reference. Signed
`products-*` files also accept an optional `model` column; omitting it on an
update preserves the existing model, while a blank value explicitly clears it.
Signed fallback files continue to accept explicit `family` keys. Reimporting an
old unsigned source can restore its original brand/model; update source metadata
before reimporting a renamed catalogue. Python 3 is needed for the shared-profile
regression test in `fastTest` and for the pricing helpers.

To prepare all sizes and colours of one model, supply the cost before tax and the retail price including VAT:

```sh
python3 data/apply-model-price.py Avet 3267 --cost 3.66 --price 5.95
python3 data/apply-model-price.py Avet 3267 --cost 3.66 --price 5.95 --apply --insert
```

`--apply` writes `import-prices.tsv`. `--insert` creates or updates the matching product rows without adding stock. This helper uses `dev.properties` for the database connection.

Suggested selling prices for scan-to-import come from purchase cost rather than copying the selling price in `import-prices.tsv`. Configure the default markup, brand overrides and rounding under **Stock → Price rules**. The dialog shows markup on cost and margin on the tax-inclusive retail price; staff can override the suggestion. Changing a rule can optionally reprice existing products that still match the old rule.

### Scan-to-import

If a scanned barcode is missing from `PRODUCTS`, the sales screen searches the shared fallback catalogue and overlays a matching price row. A match opens an editable creation dialog with the available data. Saving creates the product and its catalogue category if needed; cancelling leaves the database and receipt unchanged.

If the code is also absent from the fallback catalogue, sales shows a notice below the keypad instead of opening a creation dialog, and records the unknown-barcode event. Stock → Products can still open a blank creation dialog when searching for an unknown barcode.

When a model has several EANs, the family dialog lists its variants with all initially selected. Selecting a row opens that variant's fields, so exceptions such as a different cost or price for 3XL can be edited. Saving creates or updates selected variants. Only the scanned item goes onto the sales receipt; in Products, it remains the selected item.

Loading catalogue data does not record received goods. Confirm a goods-receiving session or enter a stock-diary movement to update `STOCKCURRENT`; any explicit opening-stock entry should reflect actual units.

### Bulk helpers

Gradle compiles the Java helpers in `data/`. Quit the POS first, especially with embedded Derby: helper tasks refuse a locked database directory.

| Task | Effect |
| --- | --- |
| `./gradlew applyStoreResources` | Upsert bundled receipt, logo and button-image resources and add discount permissions to Administrator and Manager. Default database: `data/retail-pos-database`. |
| `./gradlew importCatalog` | **Wipe** products, stock and extra categories, then load both catalogue TSVs and set tax category `001`. Destructive. |
| `./gradlew loadFallbackCatalog --args='JDBC_URL USER PASSWORD categories.tsv products.tsv prices.tsv'` | Replace shared fallback tables from TSV files without modifying products or stock. |
| `./gradlew keepCatalog --args='data/retail-pos-database path/to/keep.csv'` | Drop products whose `REFERENCE` is absent from the first CSV column after its header. Unlink historical ticket lines rather than deleting that history. |
| `python3 data/apply-model-price.py Avet 3267 --cost 3.66 --price 5.95 --apply --insert` | Set cost and retail price for a model's variants, then insert them. |
| `updateResource` / `dumpResource` / `dumpAllResources` / `showResource` | Inspect or replace database resources. See `./gradlew tasks --group pos`. |

`--args` replaces the complete argument list, including any default database path. Paths are relative to the repository root. For example:

```sh
./gradlew applyStoreResources --args='data/retail-pos-database'
```

## Signed startup catalogue and database imports

The POS can process signed import files automatically at startup. Configure a local import directory and public key:

```properties
catalog.import.directory=/path/to/catalog-import
catalog.import.publicKey=/path/to/catalog-import/catalog-import-public.pem
```

The directory is local to each till. Files are read only at startup and moved to `processed/` or `rejected/` afterwards. Each needs a detached Ed25519 signature with the same base name plus `.sig`:

```text
products-2026-10-05.tsv
products-2026-10-05.tsv.sig
fallback-products-2026-10-05.csv
fallback-products-2026-10-05.csv.sig
```

The filename selects the destination. `products-*` upserts `PRODUCTS` by barcode; `fallback-products-*` upserts the shared fallback catalogue. Catalogue imports do not delete rows or modify stock. Invalid signatures, unknown columns, duplicate barcodes, missing categories or database errors reject the complete file and are recorded in the application log.

The same directory accepts signed ad-hoc SQL migrations:

```text
migration-2026-10-28-repair-products.sql
migration-2026-10-28-repair-products.sql.sig
```

These run after regular Flyway migrations and are recorded after successful application. The importer starts a transaction for each file and attempts a rollback on failure, then moves failed files to `rejected/`. Successful files are recorded in the database and moved to `processed/`; recopying a successfully recorded migration does not execute it again. Unsigned, malformed or unsupported files are rejected.

Rollback depends on the database engine and statements. In particular, MySQL DDL such as `CREATE TABLE` commits implicitly and can also commit earlier changes, so a failed file can leave partial schema or data changes even though it is rejected and no success history row is written. Inspect the database state and restore the pre-import backup before retrying when necessary; do not simply recopy a failed file and assume it was undone.

SQL must target the database engine in use—Derby, MySQL or PostgreSQL—and should be reviewed for idempotence before signing. Back up the database before applying a data-changing migration. Do not include passwords, secrets or unreviewed destructive SQL.

### Keys and signing

Generate a key pair once on a trusted machine. Keep the private key in LastPass and install only the public key on tills:

```sh
openssl genpkey -algorithm Ed25519 -out catalog-import-private.pem
openssl pkey -in catalog-import-private.pem -pubout -out catalog-import-public.pem
```

Sign a catalogue file, then copy both the input and signature to the import directory:

```sh
openssl pkeyutl -sign -rawin -inkey catalog-import-private.pem \
  -in products-2026-10-05.tsv -out products-2026-10-05.tsv.sig
```

For a SQL migration, use the same command with the SQL filename:

```sh
openssl pkeyutl -sign -rawin -inkey catalog-import-private.pem \
  -in migration-2026-10-28-repair-products.sql \
  -out migration-2026-10-28-repair-products.sql.sig
```

Never install the private key on a till or commit it or production public-key configuration. During rotation, replace the public key on all tills before distributing imports signed with the new key.

## Receipt customisation

Receipt content, shop name, logos and other customisable resources are held in the database `RESOURCES` table. A deployed till does not simply read the source templates whenever it prints. Edit resources through Maintenance → Resources or the maintenance helpers, using `src-pos/com/openbravo/pos/templates/` as the bundled reference.

Stable sales actions such as Print and Open Drawer are code-owned in `JPanelButtons`, while their permissions, such as `button.print`, remain database-backed. Line and total discounts require `button.discount` and `button.discount.total`. For an existing database, `./gradlew applyStoreResources` adds them to Administrator and Manager alongside the bundled resources; review the target and existing customisations before applying those resources.

See [Receipt templates](../user/en/use-cases/receipt-templates.md) or the [Catalan XML/Velocity reference](../user/ca/use-cases/configuracio-tiquet.md). These guides also explain adopting newer default receipt formats without assuming existing custom templates change automatically.

## Diagnostics

[Application logging](logging.md) describes log locations, event conventions, levels and temporary diagnostics. Optional Linux host, PostgreSQL and POS log collection is documented under [Grafana Alloy](../../observability/alloy/); credentials are read from `/etc/alloy/env` rather than stored in the repository.
