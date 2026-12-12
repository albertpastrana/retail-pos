# Customer account tab: balance, movements and partial payment

Captured: 2026-12-11

Related: `tickets/done/credit-return-to-account.md`, `tickets/todo/customer-account-settle-visit.md`

## Goal

From the customer sheet, staff can see what the customer owes, every movement that built that balance, which credit sales are still pending, and collect any amount up to the balance.

## Context

Same account model as `tickets/done/credit-return-to-account.md`; builds on that implementation. Design: screen "3 · Pantalla: Compte del client" on https://claude.ai/artifact/NT6ehiMSY5tfurrCjCtuVp

- Today the debt is a single number (`CUSTOMERS.CURDEBT`) with no history on screen.
- Movements are read from existing data: `PAYMENTS` rows named `debt` and `debtpaid` for the customer's receipts, joined with `RECEIPTS` for the date and `TICKETS` for type and number. No schema change.
- Per-sale status ("Paid" / "Pending €X") is computed, not stored: payments and returns cover the oldest credit sale first. A payment can carry a receipt as an informative reference only; it is never allocated to it.
- "Collect" reuses the existing pay-debt flow (`RECEIPT_PAYMENT` with `debtpaid`) and shows the remaining balance before confirming. Overpayment is not allowed.
- Keep `CURDEBT` (the debt limit uses it). Add a check that recomputes it from the movements and reports a mismatch; do not silently rewrite it.
- Keep supervisor authorisation for collecting debt.

## Done when

- The customer sheet has an "Account" tab showing the balance, the debt limit and the movement list (date, movement, receipt, amount, running balance), newest first.
- Each credit sale shows "Paid" or "Pending €X" consistent with the balance.
- Collecting €20 of €50 records a payment and shows €30 left in the tab and on the printed receipt.
- An account statement can be printed.
- The recompute check reports no mismatch on a test database after sales, returns and payments.
- Labels in English, Spanish and Catalan; verified with keyboard, touch-sized controls and window resizing.
