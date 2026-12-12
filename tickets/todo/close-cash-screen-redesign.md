# Redesign the close cash screen

Captured: 2026-12-08

Related: `tickets/done/cash-closing-report-redesign.md` (same figures, report
side), `tickets/done/on-demand-cash-opening.md` (sessions open on the first operation)

Mockups in `tickets/todo/close-cash-screen-redesign/`, 1280 px wide. Amounts,
sequence numbers and dates in them are illustrative. The HTML files are the
source of the PNGs and can be opened in a browser for exact spacing and colours.
The design canvas it came from:
https://claude.ai/artifact/UgHdgBCxVnXiaL1tfjnn2S

| File | Shows |
| --- | --- |
| `open-session.png` / `.html` | An open session ready to close |
| `unopened.png` / `.html` | No open session ("Caixa sense obrir") |

![Open session](close-cash-screen-redesign/open-session.png)

![No open session](close-cash-screen-redesign/unopened.png)

## Goal

A cashier closing the till sees at a glance how much the session took, how it
was paid, what cash should be in the drawer and the tax split, and closes it
with one clear primary action. With no open session, the screen says so plainly
instead of showing an empty form.

## Context

Today `JPanelCloseMoney` (data from `PaymentsModel`) is three titled-border
groups of label + read-only field pairs: dates (sequence, start, end), a
payments table with "Pagaments" and "Efectiu" counts, and a sales table with
sales, subtotal, taxes and total. With no session, the sequence field reads
"Caixa sense obrir" and every other field is blank. Close is
`m_jCloseCash`, print is `m_jPrintCash`.

### Decisions

1. **Header**: screen title, an `Oberta` badge (`success`, with check icon), and
   one caption line: `Seqüència #<sequence> · oberta <date>, <time> · fa <duration>`.
   This replaces the "Dates de tancament" group. Actions on the right of the
   same row: secondary "Imprimeix informe" (existing print action) and primary
   `brand` "Tanca la caixa". Both 48 px high, width from content.
2. **Summary row**: four cards — total sales (tax included), tickets (with
   average ticket), cash, card. Amounts in `price-lg`. Cards wrap on narrow
   windows.
3. **Payments** table: method (with icon), movement count, amount, and a total
   row. Refund methods are shown in `danger` with a refund icon and a minus
   sign, never colour alone. A method with no movements is hidden.
4. **Sales by tax** table: tax name, base, tax, total per tax category, plus a
   total row. The mockup's single 21 % line is only an example.
5. **Cash drawer** panel on the right: the expected cash and how it is made up.
   Use the same rule as the cash-closing report: expected cash =
   `cash + cashrefund + cashin + cashout`. Show cash collected, cash refunds
   and cash in/out as separate lines (hide a line that is zero), then
   "Esperat al calaix". The mockup's "Fons inicial / Efectiu net" lines are
   illustrative: there is no opening float concept; a float is a `cashin`.
   `paperin`/`paperout` are gift vouchers, not drawer cash.
6. **Period** line at the bottom of the drawer panel: opening time → "en tancar".
7. **Close flow unchanged**: keep supervisor authorization, the confirmation
   dialog, printing and the success/error messages exactly as today.
8. **No open session**: replace the form with the empty state in
   `unopened.png`: `Sense obrir` badge (`danger`, with cross icon), the
   heading "Caixa sense obrir", a short explanation, a primary "Vés a vendes"
   action that opens the sales screen, and the last closing (sequence, date,
   time) as a caption. No other actions (no link to previous closings). The
   explanation says the session opens with the first operation, as
   implemented by `on-demand-cash-opening.md`.
9. Use design-system tokens only: surfaces `surface-0/100/200`, Manrope for
   words, IBM Plex Mono with tabular figures for every amount, count and time.
   Keep light and dark themes in sync. Standard Swing layout managers; no
   fixed geometry beyond the 48 px touch-target minimum.

### Slices

1. Layout and empty state (decisions 1–9). No schema change.
2. **Counted cash** (separate PR, needs a migration). Shown in the mockup
   inside the drawer panel: an "Efectiu comptat" input (large, `price`
   font, numeric keyboard/scanner-safe), a helper line, the difference
   against the expected cash ("Falten" / "Sobren" with `warning` and icon;
   nothing shown when it matches), and an optional "Motiu de la diferència"
   text field. Store counted cash and reason with the closed session, print
   them on the closing receipt and show them in the cash-closing report.
   Closing must still be possible without entering a count unless the user
   decides otherwise. Confirm the storage design in this ticket before
   starting; follow `AGENTS.md` migration rules (Derby, MySQL, PostgreSQL).

### Not in this ticket

- Previous closings from this screen (the report covers it).
- Sales by hour or category, comparison with other sessions.

## Done when

- With an open session, the screen shows header, summary cards, payments,
  sales by tax and drawer panel as in `open-session.png`; the figures match
  the closing receipt printed for the same session.
- Expected cash equals `cash + cashrefund + cashin + cashout`; vouchers are
  not counted as drawer cash; zero lines are hidden.
- Close still asks for supervisor authorization and confirmation, prints, and
  afterwards the screen shows the no-session state.
- With no open session, the screen shows the empty state in `unopened.png`,
  "Vés a vendes" opens the sales screen, and close/print are not offered.
- Keyboard: Tab reaches print, close (and in slice 2 the count and reason
  fields) in order, focus is visible with `border-strong`.
- Labels stay visible in English, Spanish and Catalan at the supported window
  sizes and display scales, in light and dark themes.
- Slice 2 only: counted cash and reason are stored, printed and shown in the
  report; migration tests cover empty DB, existing DB and a second run.
