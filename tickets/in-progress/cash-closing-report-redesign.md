# Redesign the cash closing report as a session list with detail

Captured: 2026-12-06

Related: `tickets/todo/date-range-picker.md`,
`tickets/todo/reports-welcome-custom-range.md`,
`tickets/in-progress/rebuild-management-reports.md`

## Goal

Show each till session's takings and payment methods for any period and let the
owner inspect its drawer, refunds, tax and receipts, without UUID main labels
or a Load button.

## Decisions

- Closed sessions belong to DATEEND, with an inclusive operator end date and
  exclusive next-day query boundary. Open sessions appear first regardless of
  the period, except empty sessions remain hidden by default.
- Immediate filters: Today, Yesterday, This week, This month, Choose dates and
  Show sessions without sales. The checkbox is unchecked on entry; checking it
  includes empty sessions. Date changes preserve the checkbox choice.
- All tills are included; there is no till selector or explanatory closing-day
  text. The checkbox stays on the top filter row, including when dates wrap.
- The application shell supplies the title. Do not duplicate it inside the
  report or show the period-export toolbar.
- Period summary includes only the closed sessions listed: net, session count,
  receipts, average receipt, refunds and payment amounts/shares.
- Group sessions by closing day, newest first. Show sequence, status, till,
  opening/closing times (dates when different), net, receipts and nonzero refunds.
  Selection uses border-strong and surface-200. Never use UUID as the main label.
- Detail: session number and status in the main title; till identifier in a
  second, smaller caption aligned with the title and opening/support metadata.
  Include opening/closing time, duration, short support ID, net, receipts,
  average, refunds (zero in ink), payments and refunds by method, collected/net
  totals, expected drawer and taxable base/tax per category.
- Keep View receipts and Print together on the top detail row. The Print label
  is short in both states; its tooltip identifies closing/partial reports.
  Use content-derived widths, body-size text and 48px touch targets.
- Payment/refund/total rows stay at their content-derived height and top-align;
  adjacent drawer/tax content must not stretch the gaps between payment rows.
- Reuse PaymentsModel and Printer.CloseCash / Printer.PartialCash so the detail
  and closing receipt agree, including voucher-adjusted tax amounts.
- Use shared tokens, Manrope text and Plex Mono amounts; support light/dark,
  English/Spanish/Catalan, keyboard navigation and minimum window sizes.
- No schema changes, counted-cash differences, hourly/category sales or comparisons.

## Implementation findings

- CLOSEDCASH does not store an opening user. Display Not available rather than
  attributing the session to its first cashier; recording it needs separate work.
- cashin/cashout are manual drawer movements; paperin/paperout redeem/issue
  internal gift vouchers. Expected cash is cash + cashrefund + cashin + cashout.
  Sales exclude all four non-sales codes. PaymentsModel's total excludes manual
  movements while retaining their count so a float-only session can still close.
- The range-picker ticket has not landed; this report supplies a reusable range
  dialog without changing other reports' current selectors.
- Work is isolated on cash-closing-report-redesign because the original worktree
  contains unrelated modified/untracked files. Original mockups were reviewed
  locally under tickets/todo/cash-closing-report-redesign/ in that worktree.
- Operator review on 2026-12-06 produced the compact header, short Print label,
  secondary till identifier, compact payment rows and opt-in empty-session filter.
  The operator requested PR, green CI, CodeRabbit review and integration to main.

## Done when

- Closing-date filtering handles midnight/range-end crossings; open sessions
  outside the range are included when permitted by the empty-session filter.
- Filters apply immediately. Empty sessions are hidden on entry and shown only
  when checked. Session labels identify sequence/status rather than UUID.
- Detail payment/refund/drawer/tax figures match the closing receipt model.
- Period summary equals the closed sessions listed.
- Printing and receipt lookup work for both open and closed sessions.
- Tab reaches filters/list/actions, arrows change sessions and focus is visible.
- Labels fit all three languages in both themes and supported sizes/scales.
- Repository tests cover boundary crossings, open sessions and per-method totals.
- Required CI and CodeRabbit review are complete before rebase merge.

## Verification

Passed locally:

- ./gradlew spotlessApply
- ./gradlew derbyTest --tests com.openbravo.pos.reports.CashClosingTest --tests com.openbravo.pos.forms.ExchangePersistenceIT
- ./gradlew check verifyTestLaneCoverage fastTest derbyTest
- Subsequent focused CashClosingTest runs after operator refinements.
- Layout checks in English/Spanish/Catalan, light/dark, at 1000/1440 logical px
  and 100/125/150% FlatLaf scales. Assertions cover full labels, action bounds,
  checkbox position, aligned detail actions/till caption, compact rows and the
  absence of the inner title/export toolbar. Captures: build/cash-closing-preview/.
- Calendar checks: incomplete, reversed, single-day and cross-month selections.
- Repository/model checks: closing boundaries, open sessions, method/refund
  totals, cash versus vouchers, tax/base consistency, both printer templates,
  receipt lookup and existing exchange persistence.
- Live development PostgreSQL startup/report loading and operator screenshot
  review using the original dev-pg.properties; no production database used.
- git diff --check.

CI and CodeRabbit are pending. Physical printer delivery and a comprehensive
manual keyboard/error-state walkthrough have not been claimed as verified.
No schema, role or printer-template migration is included.
