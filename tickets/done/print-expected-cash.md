# Print expected cash on closing ticket

Captured: 2026-12-31

Related: `tickets/done/cash-closing-report-redesign.md`

## Goal

Make the closed-session receipt print the expected cash drawer amount shown in
the cash-closing report.

## Context

The closing detail computes expected cash from cash payments, cash refunds, and
manual cash-in/cash-out movements. The current closing ticket focuses on payment
and tax totals and does not print that drawer figure. Do not include card,
voucher, or debt amounts in expected cash.

Do not migrate or change database-stored printer resources in this work. Add the
support and line to the source template only; the database template will be
updated separately later.

## Done when

- The source `Printer.CloseCash` template includes a clearly labelled
  expected-cash amount.
- The report and template use the same calculation, including cash refunds and
  signed manual cash movements.
- Relevant tests cover ordinary cash, refunds, and cash-in/cash-out movements.
- The label is available in English, Spanish, and Catalan.
- No production database template or migration is changed.

## Shipped

Added a shared expected-cash calculation to `PaymentsModel`, reused it in the
closing report, and added the translated amount to the source
`Printer.CloseCash.xml` template. Production database resources remain unchanged.
