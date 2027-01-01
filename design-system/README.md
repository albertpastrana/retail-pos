Retail POS is the till a small shop keeps running for a full trading day: touch-screen sales, a numeric keypad, receipt printing, stock and reports. It is not a marketing surface and not a kitchen-order screen — every rule below is written for someone standing at a counter, glancing at a screen at arm's length, often mid-conversation with a customer.

## Content fundamentals

Write for the person at the till, in the second person, in short imperative sentences: "Scan the barcode," "Select a payment method," not "The barcode should now be scanned." Screen titles and button labels are nouns or verb phrases in Title Case (`Sales`, `New sale`, `Void line`); body copy and helper text are sentence case. No exclamation marks, no "Oops!" — a till error is someone's money, keep it plain: "Barcode not found. Add it as a new product?" rather than "Uh-oh, we couldn't find that!" No emoji anywhere in the product. State amounts with the currency symbol and two decimals (`4,50 €` in `ca`/`es` locales, `€4.50` in `en`), set in `price` or `price-lg` so figures stay tabular.

## Colour

One accent, used deliberately: `brand` marks the single primary action on a screen (the sales screen's `Charge` button, a dialog's confirm button) and the active navigation item. It does not decorate cards, borders, or icons that aren't interactive — a screen with three orange elements has no primary action left. Semantic colour carries a fixed, narrow meaning and is never used for anything else: `success` for paid, completed, in stock; `warning` for low stock, a held ticket, a price override in effect; `danger` for void, refund, error, till closed; `info` for a passive notice such as a scan-to-import lookup. Every semantic colour is paired with its word or an icon (`discount-tag`, a check, a cross) — never colour alone, both because a busy floor is glanced at rather than read, and because `success` and `danger` must stay tellable apart under red–green colour vision. `success` is kept teal rather than a pure green for exactly that reason.

Build every screen from the surface scale, not from `ink` or `brand` as backgrounds: `surface-0` behind the whole window, `surface-100` for anything raised off it (the ticket panel, a dialog, a product tile), `surface-200` for anything sunken into it (the keypad's number well, a text input's fill, alternating table rows). `border` divides content that needs a visible line of its own — an input's outline, a table's rule — and is never decorative; `border-strong` is reserved for the focus ring and the selected state, so a till operator tabbing through a form can always find the cursor. Dark theme exists for the evening shift and unlit back rooms, not as a style option — it uses the same roles, never a black `surface-0` with the light theme's `brand` pasted on top.

`surface-200` is intentionally one step darker/more distinct than `surface-0` (`#e5dac5` in light and `#352d23` in dark). This is a deliberate contrast decision: an editable input or sunken well must not look like a disabled control. Disabled state is shared by every component: keep its normal colours and apply approximately 45% opacity, rather than inventing a fixed disabled background per widget.

Checkboxes use `surface-200` with a `border` outline and `brand` when selected. List and table selected rows use the low-intensity `brand-subtle` surface with `ink` text, so selection remains part of the one-accent system without falling back to Swing's default blue.

## Typography

Manrope carries every UI surface: `display` for the two screens someone reads from across the counter (a full-screen "Till closed" state, the day-end total), `heading` for screen and dialog titles, `body-lg` for anything a cashier reads while also watching the customer — product names, ticket lines, button and keypad labels — and `body`/`caption`/`label` for the denser settings and reports screens where the operator is sitting, not standing. IBM Plex Mono is reserved for figures: `price-lg` for the running total, `price` for line items, change due and keypad entry, `price-sm` for unit prices and barcodes. Keeping money in a monospaced, tabular face means a ticket's digits never shift sideways as it grows and a total never looks like it's still loading. Never set body copy in the mono family, and never set a price in Manrope — the two families are how a glance tells "this is a word" from "this is a number" before it's even read.

## Spacing, radius and elevation

Everything sits on the 4px scale from `space-1` to `space-16`; a keypad key or any primary touch target is never shorter than `space-12` (48px) on its tap axis — this runs on a fixed till screen someone hits fast, not a mouse cursor. Radius scales with a surface's size: `radius-sm` for inputs and small chips, `radius-md` for buttons, keys and product tiles, `radius-lg` for cards, panels and dialogs, `radius-full` for badges and the logo mark's own punch-hole. Elevation is one faint step (`shadow-raised`) for anything lifted off `surface-0`, and one for anything floating above the screen (`shadow-overlay`); depth otherwise comes from the surface scale, never from stacking shadows or adding a second, heavier one for "more important."

## Iconography

Retail POS uses Lucide as its primary UI glyph family, with no icon font or JavaScript icon package. The **Icons** asset group contains local 24×24 SVGs using a 2px stroke, rounded caps and joins, and `currentColor`: `printer`, `credit-card`, `tag`, `search`, `barcode-scan`, and `cash-drawer`. The first four are Lucide icons; the last two are documented POS-specific exceptions because their scan affordance and cash-drawer meaning have no exact Lucide equivalent. Swing renders these SVGs with `FlatSVGIcon` from `flatlaf-extras`, so the active light/dark theme supplies the colour at paint time. Use an icon beside its label the first time an action appears on a screen (a toolbar, a menu); once a cashier knows the sales screen, icon-only is fine for the same action repeated (a ticket line's void icon).

The main sidebar preserves its original action symbols. Its cash-register,
keyed-safe and password-with-asterisks SVGs are also documented POS-specific
exceptions to avoid replacing those meanings with different Lucide metaphors.
They follow the same 24x24, 2px outline rules; see `assets/Icons/README.md` for the
complete mapping and the fixed-sidebar versus device-scaling convention.

This convention now applies to built-in UI glyphs throughout the application,
not only the sidebar: `PosIcons.SvgIcon` supplies explicit logical sizing and
theme/control colours for named actions and historical-key adapters alike.
See `icon-audit.md` for the application-wide inventory, intentional image/brand
exceptions, and proposals for ambiguous symbols.

## Logo

The mark is a price tag: a rounded square with a punched string-hole, the one object every shop already has at the counter before Retail POS ever touches it. `retail-pos-mark.svg` is the light-background version in `brand`; `retail-pos-mark-on-dark.svg` swaps in the lighter dark-theme accent for a dark background — never place the light mark on a dark surface or vice-versa, the contrast is wrong both ways. `retail-pos-lockup.svg` / `retail-pos-lockup-on-dark.svg` add the wordmark, set in Manrope ExtraBold, for anywhere the app is named rather than just indicated (a login screen, a website header). `retail-pos-app-icon.svg` is the mark on a filled square for the window/taskbar icon, where a transparent background isn't an option. `retail-pos-ticket-logo.svg` is a separate, deliberately flat 1-bit black-on-white drawing — no accent colour, no soft edges — for the one output that can't render either: an ESC/POS thermal receipt printer, which dithers greys and drops anything under its resolution floor. Never scale the mark below 24px, never recolour it outside the two supplied variants, and never pair the mark with any wordmark but "Retail POS" in Manrope.

## Component catalogue

The component catalogue includes `Button` (with required `primary`, `secondary` and `danger` variants), `Checkbox`, `List` selection and `Table` selection. `secondary` is a production variant, not an optional fallback: use it for actions such as `Cancel`, `Delete`, `Save` and `Print copy` when they are not the screen's single primary action.

## What this system does not yet cover

This is a from-scratch system for a product still mid-modernisation, not a retrofit of the current Swing UI's Nimbus/Metal-era styling — [swing-development.md](swing-development.md) is the bridge from these tokens to FlatLaf, screen by screen, as the interface catches up. Add to the catalogue as real screens are rebuilt, matching an existing family before inventing a new one.
