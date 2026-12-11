# Return goods from a credit sale to the customer account

Captured: 2026-12-11

Related: `tickets/todo/customer-account-tab.md`, `tickets/todo/customer-account-settle-visit.md`

## Goal

When a customer returns goods they took on account, the cashier can reduce the customer's debt by the returned value instead of paying cash back. Example: €200 sale on account, €150 returned → the customer owes €50, and no cash leaves the till.

## Context

Overall model (applies to all three credit tickets): each customer has one account. A sale on account adds to it, a return to account subtracts, a payment subtracts. The balance is the sum. Payments go to the account, never allocated to a receipt. Design canvas: https://claude.ai/artifact/NT6ehiMSY5tfurrCjCtuVp

Observed in the code today:

- The refund payment selector (`JPaymentSelectRefund`) only offers voucher, cash and card refund. There is no "to account" option, so a return of goods bought on account forces a cash payout while `CUSTOMERS.CURDEBT` stays unchanged. This is the cause of the shop's report.
- `DataLogicSales.saveTicket` updates `CURDEBT` by the payment total for every `debt` / `debtpaid` payment. A refund carries negative totals, so a `debt` payment with a negative total should reduce the debt with no persistence change. **Hypothesis: confirm with an integration test before relying on it.**
- "Pay debt" on the customer sheet (`CustomerSheet.payDebt`) enables OK for any positive amount (`setOKEnabled(isPositive)`), so partial payment probably already works. Verify it on screen as part of this ticket; do not build a new control if it works.

Decisions:

- Offer "Reduce account" in the refund selector whenever the ticket has a customer with debt > 0. Preselect it when the original sale had a `debt` payment. No customer or no debt: the option does not appear.
- If the return is worth more than the debt, apply it up to zero debt; the remainder is refunded the normal way, voucher by default. No negative (in favour) balances.
- A return to account is not a cash outflow in cash closing.
- Keep the existing supervisor authorisation for refunds.
- The refund receipt prints the new account balance.
- No schema change in this ticket.
- Receipt 25 (the shop's original report) will be corrected manually after the credit work ships. Out of scope here.

## Done when

- Credit sale of €200, return of €150 with "Reduce account", payment of €50 from the customer sheet → customer debt is €0. Covered by an integration test.
- A return larger than the remaining debt brings the debt to €0 and refunds the rest through the chosen normal refund method.
- Cash closing shows no cash payout for a return to account.
- Ordinary cash/card sales and refunds behave as before.
- Partial "Pay debt" verified on screen (pay €20 of €50 → €30 left); fixed here only if it does not work.
- New labels in English, Spanish and Catalan, checked in the refund flow with keyboard and touch.
