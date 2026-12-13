# Redesign the close cash screen

Captured: 2026-12-08

## Implementation scope

Implement slice 1 on `feature/close-cash-screen-redesign`, based on fetched
`origin/main` (`afe5f85f`), in an isolated worktree. Slice 2 remains gated on
confirmation of its storage design and requires a separate PR. No counted-cash
input is presented before it can be persisted.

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

## Implementation status (2026-12-12)

Slice 1 is implemented on
`feature/close-cash-screen-redesign` in:
`/var/folders/bw/yjgfqxgj4bjg1y92lzts77_m0000gp/T/opencode/close-cash-screen-redesign`.
The original checkout has unrelated work and was not edited.

- `JPanelCloseMoney` keeps the existing supervisor authorization, confirmation,
  close operation, print templates, backup and success/error messages.
- `CloseCashView` supplies the responsive header/actions, summary, payment
  movements, tax bases/amounts/totals, drawer breakdown and unopened state.
  It uses theme tokens, bundled fonts, content-derived layouts and 48px action
  targets. The unopened action routes to `JPanelTicketSales`.
- `PaymentsModel` now includes each method's movement count in both existing
  grouped queries. Payment monetary aggregates and receipt templates are unchanged;
  category sale-base aggregation is corrected as recorded below.
- The payment total includes operational cash in/out, as the existing receipt
  does. Internal `paperin`/`paperout` rows are omitted from this table, matching
  the receipt's aggregate exclusion; they never contribute to expected cash.
  Drawer cash is `cash + cashrefund + cashin + cashout`, with zero lines hidden.
- `DataLogicSystem.findLastClosedCash` retrieves only the latest completed
  session for the current till. It does not open a session or load all history.
- Failed refreshes clear the old actions and show unavailable data rather than
  presenting a stale session or claiming the till is unopened.
- English, Spanish and Catalan resources are included.

Verified:

```sh
./gradlew spotlessApply
./gradlew fastTest --tests com.openbravo.pos.panels.CloseCashViewTest derbyTest --tests com.openbravo.pos.forms.OnDemandCashIT.closingAndMovementViewsHandleUnopenedAndMovementOnlySessions --tests com.openbravo.pos.reports.CashClosingTest
./gradlew check verifyTestLaneCoverage fastTest derbyTest
```

All passed. The full macOS run emitted native AWT accessibility diagnostics
while disposing test windows, without test failures. Layout checks assert
unclipped labels and touch targets at 800/1000/1280px widths, at 100/125/150%
scale, in all three languages and both themes, for open and unopened states.
Coverage also checks action callbacks, sales navigation, last closing scoped
to the current till, movement-only sessions, movement counts, voucher exclusion,
zero drawer lines and the existing report/receipt model consistency.
Generated component previews (reviewed, not operator acceptance) are in
`build/close-cash-preview/{light,dark}-{open,unopened}.png` in the worktree.

The redesigned build was launched successfully with the existing
`dev-pg.properties` on 2026-12-13; PostgreSQL connected, the schema was already
current (no migration applied), and the application logged `application_ready`.
Launching is operational evidence, not proof of manually exercising every flow.
Physical keyboard/touch, supervisor denial, confirmation cancel, successful
close, failure recovery and physical printing have not been manually verified.
Automated verification is the delivery gate; those optional manual scenarios
do not block the authorised PR/merge requested on 2026-12-13.

PR: https://github.com/albertpastrana/retail-pos/pull/209

Initial GitHub CI passed format, fast, Derby, external MySQL/PostgreSQL and
`check` jobs. CodeRabbit completed its review with one valid finding: the former
category aggregation summed one sale's base for each child tax. The newly
visible category base/total could therefore disagree with the footer.

### Category-base rule (review correction)

A category row represents original net sales, not the sum of child assessment
bases. Use each ticket line's `UNITS * PRICE` exactly once, grouped by the tax
category of the rule selected on that line. Allocate stored child tax amounts
up the tax-parent chain to that selected rule, following the existing
`ProductSalesRepository` allocation rule. This also covers nested children and
children whose category differs from the selected rule's category.

For both parallel and cascading child taxes, keep the original net sale base;
sum the stored child tax amounts without recalculating tax or adding tax-on-tax
assessment bases to sales. Refund bases/amounts remain signed. Single-tax sales
keep their original base and tax. Tax-only historical entries without a matching
sale line retain their stored tax amount under their own category, with zero
sale base. The existing billing adjustment still scales category figures and
footer figures together, as before.

Regression coverage includes single, compound and cascading taxes, repeated
sales and refunds in a category, a second category, category/footer consistency,
and both closing/partial receipt templates. Spotless and focused cash-closing,
on-demand and exchange checks passed after the correction. The full local
post-correction run passed `check`, lane coverage and fast tests, but Derby had
one failure in the unchanged `ReleaseNotesUiTest` keyboard test: its dialog did
not acquire initial focus on the macOS desktop. An isolated retry timed out at
the same initial-focus assertion. No unrelated release-notes code was changed.
Both GitHub CI runs on `cefc66f3` passed all jobs, including the complete Derby
and MySQL/PostgreSQL lanes. CodeRabbit marked its sole finding as addressed and
the thread is resolved. A requested incremental review was rate-limited by the
service; the completed original review and regression evidence remain available
on PR #209.

This ticket remains open for slice 2, which requires confirmation of its storage
design and a separate PR; it is not waiting for manual visual approval.
