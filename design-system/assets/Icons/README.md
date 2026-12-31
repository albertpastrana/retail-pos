The icon family uses Lucide as its reference: 24×24 viewBox, 2px stroke, rounded caps and joins, and `currentColor` so Swing can use the active light or dark theme. The replaceable icons are local copies of Lucide's `printer`, `credit-card`, `tag`, `search`, and `history` SVGs. `barcode-scan` and `cash-drawer` are POS-specific exceptions because their meanings are not provided by an exact Lucide glyph; they use the same outline geometry and stroke rules. The sidebar uses Lucide `panel-left-open` and `panel-left-close`.

Lucide assets are distributed under the ISC License. Source: https://github.com/lucide-icons/lucide. Keep the upstream SVG source local and do not add a JavaScript package or icon font to the Swing application.

The sidebar's Replenishment and orders action uses Lucide `clipboard-list`;
Catalogue and prices keeps its existing box icon. Source:
https://github.com/lucide-icons/lucide/blob/main/icons/clipboard-list.svg.
The matching runtime asset is `src-pos/com/openbravo/images/icons/clipboard-list.svg`.
