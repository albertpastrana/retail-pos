The icon family uses Lucide as its reference: 24×24 viewBox, 2px stroke, rounded caps and joins, and `currentColor` so Swing can use the active light or dark theme. The replaceable icons are local copies of Lucide's `printer`, `credit-card`, `tag`, `search`, and `history` SVGs. `barcode-scan` and `cash-drawer` are POS-specific exceptions because their meanings are not provided by an exact Lucide glyph; they use the same outline geometry and stroke rules. The sidebar uses Lucide `panel-left-open` and `panel-left-close`.

Lucide assets are distributed under the ISC License. Source: https://github.com/lucide-icons/lucide. Keep the upstream SVG source local and do not add a JavaScript package or icon font to the Swing application.

Request detail actions use upstream `package-check`, `clipboard-plus`,
`shopping-cart` and `barcode` (20 logical pixels through `PosIcons.glyph`).
They respectively advance status, start a new request using the product,
transfer the selected customer order to a sale, and copy its barcode.

All top-level sidebar actions use Lucide-outline SVGs through `PosIcons`, in both
compact and expanded modes, preserving the original symbols. Most are upstream
Lucide; the three POS-specific exceptions below retain meanings that do not have
an exact Lucide equivalent:

| Action | Lucide asset |
|---|---|
| Home | `house` |
| Sales / edit sales | `cash-register` (POS-specific) / `receipt-text` |
| Replenishment and orders | `file-pen-line` |
| Customers | `circle-user-round` |
| Cash movements | `cash-drawer` (POS-specific) |
| Open drawer | `eject` |
| Cash / voucher payment methods | `coins` / `receipt-text` |
| Close cash / closed cash | `safe-key` (POS-specific) / `file-text` |
| Catalogue and prices | `package` |
| Reports | `chart-line` |
| Administration | `wrench` |
| What's new | `history` |
| Configuration / printer | `settings` / `printer` |
| Change password / exit | `password` (POS-specific) / `log-out` |
| Expand / collapse menu | `panel-left-open` / `panel-left-close` |

Source files: `https://github.com/lucide-icons/lucide/blob/main/icons/<name>.svg`.
Runtime copies live in `src-pos/com/openbravo/images/icons/`; only XML whitespace
is normalized for upstream assets. The local `cash-register`, `safe-key` and
`password` drawings preserve the old register, keyed safe, and cursor/two-asterisk
symbols with the same 24x24, 2px, rounded, `currentColor` convention. Do not replace
them with a receipt, combination dial or ellipsis merely to change icon providers.
The shared colour filter uses the light/dark `ink` token.
Legacy submenu images and database-backed resources are not converted by this
sidebar change. The existing compact 56px buttons and expanded 48px action rows
are intentionally preserved. `PosIcons.sidebar(...)` fits every glyph, including
the panel toggle, into a fixed 24x24 box in the same Swing coordinates. This
cancels FlatSVGIcon's additional FlatLaf **user** scaling for this fixed-geometry
sidebar only, keeping a 2px stroke and 16px compact-button margins. Java2D
**device** scaling still renders 48 physical pixels on a 2x Retina display.
The same explicit-size SVG wrapper now applies to all screens. Never compensate with
per-glyph sizes, thinner strokes, PNG resampling or application-wide scale changes.

## Application-wide catalogue

See `../../icon-audit.md` for the inventory, loading paths, raster/data exceptions
and semantic-confusion review. `PosIcons.SvgIcon` is the shared renderer for all
built-in UI glyphs; `UiIconResources` maps historical resource keys to SVG names
and explicit logical sizes. Such keys may retain a `.png` suffix for compatibility
but never load that PNG as an action icon.

New code should use a named action factory or `PosIcons.glyph("check", 16)`.
Use `PosIcons.resource(...)` only at a historical-resource/API boundary. Keep
photographs, branding and customized image data outside that glyph catalogue.
Upstream Lucide assets retain the existing ISC/MIT notices under `licensing/`;
the only source normalization is XML whitespace.

`bookmark` marks customer-order products while receiving goods, always beside
the explicit Customer order label. Its source is
https://github.com/lucide-icons/lucide/blob/main/icons/bookmark.svg; the matching
runtime asset is `src-pos/com/openbravo/images/icons/bookmark.svg`.
