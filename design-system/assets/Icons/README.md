The icon family uses Lucide as its reference: 24×24 viewBox, 2px stroke, rounded caps and joins, and `currentColor` so Swing can use the active light or dark theme. The replaceable icons are local copies of Lucide's `printer`, `credit-card`, `tag`, `search`, and `history` SVGs. `barcode-scan` and `cash-drawer` are POS-specific exceptions because their meanings are not provided by an exact Lucide glyph; they use the same outline geometry and stroke rules. The sidebar uses Lucide `panel-left-open` and `panel-left-close`.

Lucide assets are distributed under the ISC License. Source: https://github.com/lucide-icons/lucide. Keep the upstream SVG source local and do not add a JavaScript package or icon font to the Swing application.

All top-level sidebar actions use Lucide SVGs through `PosIcons`, in both compact
and expanded modes, at 24 logical pixels (scaled by FlatLaf for HiDPI):

| Action | Lucide asset |
|---|---|
| Home | `house` |
| Sales / edit sales | `receipt` / `receipt-text` |
| Replenishment and orders | `clipboard-list` |
| Customers | `users-round` |
| Cash movements | `banknote` |
| Close cash / closed cash | `vault` / `archive` |
| Catalogue and prices | `package` |
| Reports | `chart-no-axes-combined` |
| Administration | `wrench` |
| What's new | `history` |
| Configuration / printer | `settings` / `printer` |
| Change password / exit | `rectangle-ellipsis` / `log-out` |
| Expand / collapse menu | `panel-left-open` / `panel-left-close` |

Source files: `https://github.com/lucide-icons/lucide/blob/main/icons/<name>.svg`.
Runtime copies live in `src-pos/com/openbravo/images/icons/`; only XML whitespace
is normalized. The shared colour filter uses the light/dark `ink` token.
Legacy submenu images and database-backed resources are not converted by this
sidebar change. The existing compact 56px buttons and expanded 48px action rows
are intentionally preserved.
