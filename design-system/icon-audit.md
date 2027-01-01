# Application icon audit

Reviewed: 2027-01-01. Work item: `tickets/done/consistent-sidebar-icons.md`.

## Inventory and scope

The initial source inventory found 95 distinct built-in raster keys and 179
literal references outside committed database migrations. That count included
redundant keypad bitmap initialization, branding, photo placeholders and dynamic
menu/payment/till keys; it was not a count of 179 distinct visible controls.
There are no `.form` files in this checkout to regenerate.

The runtime compatibility catalogue now maps 81 historical keys to 51 SVG
glyphs. `src-pos/com/openbravo/images/icons/` holds 66 SVG resources in total,
including named-only icons, the WhatsApp mark and the documented POS exceptions.
`UiIconResources.all()` is the executable alias inventory; it deliberately does
not include photographs, logos or currency-denomination artwork.

| Loading/usage path | Result |
|---|---|
| Sidebar, compact and expanded | Selected SVGs, including A2 and B1; 24px slot |
| Welcome workflow cards and menu actions | Same action catalogue, not independent PNG artwork |
| Stock welcome cards, scan field and navigation | Old `LineIcon` is a semantic adapter to the shared SVG catalogue, not a geometry painter |
| Initial screen sales/admin, back and exit | Shared SVG geometry; primary/danger colours preserved intentionally |
| Till customer/search/edit/discount/loyalty/ticket controls | `TillButtons` resolves SVG at 32px, without raster thumbnail conversion |
| Edit completed sales in the sales finder | A2 document-and-pen, rather than a second unrelated pencil |
| Checkout and customer-account payment methods | Shared coins/card/receipt/external-voucher artwork |
| List renderers, savers, navigators and calendar/time/password dialogs | SVG through `PosIcons`, with explicit small-control sizes |
| Product/category image placeholders | SVG package/folder only when there is no real image |
| Image editor toolbar | SVG open/close/zoom; actual edited images remain raster/data |
| Core print/open-drawer buttons | Always packaged SVG; V70 removes their obsolete database image resources, including custom variants under those two exact keys |
| Close-cash status/refund and import checkbox check marks | Shared SVG check/cross/undo geometry |
| Stock receiving search/delete and replenishment overflow/selection | Shared SVG search/trash/ellipsis/check/minus geometry; dots used as data badges remain data |
| Numeric keypad | Native text was already the final display; removed redundant loading of immediately discarded bitmaps |

No committed migration was edited and no real shop/dev database was used for
verification. The single new migration,
`V70__remove_button_icon_resources.sql`, deletes exactly `Button.Print` and
`Button.OpenDrawer` from `RESOURCES`; this deliberately includes custom artwork
stored under those two standard-action keys. It leaves all logos and other
image resources untouched. Historical PNG templates remain packaged because
V16/V17 need them when replaying the complete migration chain on a fresh install.
Their presence does not mean they are painted as UI glyphs.

## One rendering contract

- `PosIcons` is the renderer and critical-resource validator. Named action
  factories, `glyph(name, size)` and `resource(oldKey[, size])` all produce the
  same `PosIcons.SvgIcon` type backed by `FlatSVGIcon`.
- `UiIconResources` translates known historical keys only; it is not another
  image loader. A key ending in `.png` does **not** load or rasterize that PNG.
  Unknown keys and missing/unsupported SVGs fail explicitly, never as blank
  controls or silent raster fallback.
- All outline glyph sources use 24x24 geometry, 2px strokes, rounded caps/joins.
  Use explicit Swing-coordinate sizes: 16 for compact navigation/table marks,
  20 for compact actions, 24 for main actions/menu entries, 32 for till actions,
  48 for an intentional empty-state illustration. Existing 14/22/28px slots
  remain only where an existing component explicitly requires that geometry.
- Java2D device scaling applies once. FlatLaf user scale must not enlarge an icon
  independently of an unchanged button. This rule now applies beyond the sidebar.
- Icons inherit the painting control's foreground (including selected/primary
  states), with theme `ink` when no component is supplied. Delete/trash artwork
  consistently uses `dangerText()`. Intentional semantic/primary overrides remain
  explicit and theme-aware. Disabled artwork uses FlatLaf's provider.
- Consumers get separate icon instances; per-control colour customization does
  not mutate another control. FlatSVGIcon caches parsed SVG documents.
- `HiDpiIcon` and `ImageIcon` are for real images/customized raster content, not
  new built-in action glyphs. No icon fonts, remote runtime assets or per-scale
  PNG exports are needed.

## Intentional exceptions

- `barcode-scan`, `cash-drawer`, `cash-register`, `safe-key`, and `password` are
  local POS-specific SVGs following Lucide's outline rules.
- WhatsApp is an identifiable brand mark from Simple Icons (CC0), not a Lucide
  outline re-interpretation.
- Product/category/user photos, avatar initials, count badges, branding/window
  icons, receipt logos, currency denominations and genuinely customized database
  images are data/identity artwork, not action glyphs. Do not vectorize, recolour,
  delete or replace them indiscriminately. Standard Print/Open drawer buttons
  are not customizable artwork and are explicitly excluded from this exception.
- Native widget chrome, chart lines, breadcrumb/category-path separators and
  textual trend/sort indicators are not imported glyph assets. Checkbox boxes
  remain widget painting; their custom check mark now uses the shared SVG.

## Semantic review

### Applied without changing the user's selected symbols

- **Edit sales vs replenishment:** latest review selects `receipt-text` versus
  `file-pen-line` everywhere those actions reappear, superseding A2/B1.
  A generic product-line edit remains a
  pencil; it is not the same operation as reopening a sale.
- **Customers vs staff:** customers retain the person-in-circle; staff/user
  administration uses a group. Do not switch customer actions back to the group.
- **Delete vs dismiss/cancel:** trash means deletion, cross means close/cancel.
  Delete uses the same danger-text colour policy in legacy controls and new ones.
- **Cash actions:** `eject` opens the drawer; `cash-drawer` identifies cash movements.
- **Payment meanings:** coins mean cash, card means card, receipt means
  internal paper voucher, and checked ticket means external voucher. Matching
  choices in account collection/refund use the checkout family.
- **Price rules vs reports in stock welcome:** replaced the old hand-painted
  bars used for price rules with a percent badge, not a sales-report chart.
- **Sales mode and sales destination:** the initial sales-mode button now uses
  the same register metaphor as the actual Sales entry.
- **Dark welcome surfaces:** replaced light-only welcome/card/link colours with
  the shared theme tokens so inherited SVG foregrounds remain readable.

### Proposals, not silently applied

These are labelled actions, so the shared-outline migration can ship without
inventing a new metaphor. A subsequent user choice should update the mapping in
one place and refresh the comparison board/tests.

| Possible confusion | Proposal |
|---|---|
| Products, Brands, Price rules and Sale marks historically reuse `menu-products.png` in generic menus | Keep package for Products; consider tag for Brands, sliders for pricing rules and percent badge for offers |
| Database backup and Demo mode both pass `ark2.png` | Keep database-backup for backup; choose a clearly separate experiment/test glyph for Demo mode |
| Several tax/debt/cash-closing reports use the same document, and low-stock reports share the general chart family | Consider report-specific compound glyphs, but keep the labels and avoid inventing unapproved filled artwork |
| Till plus-in-circle vs ordinary plus | Keep the circle only for the existing prominent new-ticket action; plain plus for adding within a form |
| Internal vs external voucher on an icon-only surface | Keep both payment labels; the symbols alone must not be used to distinguish financial instruments |

## Evidence

`UiIconConsistencyTest` checks aliases, selected-symbol reuse, source geometry,
nonblank output, explicit dimensions, pixel stability at 100/125/150/200% user
scale and 1x/2x device transforms, EN/ES/CA, light/dark, foreground/disabled
behaviour, missing-resource failure and construction of the standard till buttons
without any database image provider.
A source guard rejects reintroduced direct classpath PNG UI loading.

`ButtonIconResourcesMigrationIT` covers an existing-resource upgrade, deliberately
customized button art, preservation of logo/custom-image bytes, repeated Flyway
migration and repeated deletion on Derby, MySQL and PostgreSQL. Fresh-install
tests on all three engines also verify that the two resources are absent.

Rendered evidence is written to:

- `build/reports/ui-icons/catalogue-light.png` and `catalogue-dark.png`
- `build/reports/ui-icons/shared-light.png` and `shared-dark.png`
- `build/reports/sidebar-icons/`
- Existing screen tests also produce initial-screen, stock, checkout, customer
  account and report screenshots in their corresponding report folders.

The work item records actual commands/results and distinguishes automated
rendering from physical keyboard/touch/scanner testing.
