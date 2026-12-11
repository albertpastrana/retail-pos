# Settle a customer visit: return some items, keep the rest, pay

Captured: 2026-12-11

Related: `tickets/todo/credit-return-to-account.md`, `tickets/todo/customer-account-tab.md`

## Goal

A customer who took items on account comes back, returns some, keeps the rest and pays, all from one screen in one step.

## Context

Builds on the two earlier credit tickets. Design: screen "4 · Pantalla: Liquidar visita" on https://claude.ai/artifact/NT6ehiMSY5tfurrCjCtuVp

- Today a refund receipt does not record which sale it returns. Persist the original ticket on refund tickets: a new nullable column on `TICKETS`, added by a new versioned migration (Derby, MySQL, PostgreSQL; update `migration-checksums.sha256`; migration-path coverage per the repo rules). Old refunds keep it empty.
- Pending items = lines sold on account minus lines already returned against that sale.
- The screen lists pending items from all the customer's credit sales; each item is "Keeps" (default) or "Returns". It shows current debt, returned value, balance after the return, and the amount to collect now (full balance by default, "nothing, leave on account", or a typed partial amount).
- Confirming saves a refund-to-account ticket and, if an amount is collected, a payment receipt, in one transaction. Stock is returned as in a normal refund.
- One supervisor authorisation for the whole operation.
- Same rule as the return ticket when the return is worth more than the debt.

## Done when

- Sale on account of 4 items (€200); settle visit returning 3 (€150) and collecting €50 → debt €0, 3 items back in stock, pending items empty.
- The same visit collecting nothing leaves €50 on account and the kept item still pending.
- The refund ticket stores its original sale; the customer sheet movement list shows "Return (of 18)".
- Migration verified on an empty and an existing database, and when run a second time.
- Labels in English, Spanish and Catalan; verified with keyboard, touch and resize.
