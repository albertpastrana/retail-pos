# Customer account tab: balance, movements and partial payment

Captured: 2026-12-11

Implementation started from `origin/main` at `afe5f85f` in an isolated worktree.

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

## Implementation decisions

- The ledger groups account payments per receipt and method, with deterministic
  date/type/number/ID ordering. Running balances are calculated oldest first and
  displayed newest first. All payments and account returns cover oldest credit
  sales first; no allocation or schema is added.
- The account tab reports a discrepancy against `CURDEBT` without repairing it.
  Both the tab and a printed statement show the computed total when it differs.
- Collection keeps the existing supervisor authorisation and payment selector.
  A remaining-balance preview in the selector shows the balance before payment
  confirmation, including the manual-terminal instructions. Persistence checks the
  freshly read balance, rejects a changed balance or overpayment, and uses the
  existing compare-and-set/transaction pattern used for account returns.
- A collection balance snapshot is stored in existing receipt attributes so
  customized receipt templates and later reprints retain the historical balance.
  The collection slip identifies its receipt number, date, amount and remaining
  balance; the payment selector's print toggle is honoured. Statement printing
  uses the configured receipt printer, escapes XML text and wraps at the standard
  42 receipt columns. Print failure never retries the financial operation.
- The dialog uses layout managers, content-sized columns with horizontal scrolling,
  and scaled 48px minimum actions/rows. Its initial 680×288 table viewport is an
  intentional preferred viewing area, not fixed dialog geometry; the dialog packs
  its content, resizes, and enforces a content-derived action-row minimum width.

## Implementation and verification — 2026-12-12

Implemented locally on `feat/customer-account-tab`, in the isolated worktree
`/var/folders/bw/yjgfqxgj4bjg1y92lzts77_m0000gp/T/opencode/customer-account-tab`.
The original worktree and its unrelated changes are preserved.

- `CustomerAccount` reads the existing ledger and computes running balances,
  FIFO sale status and discrepancies. `CustomerAccountPrint` produces the
  statement and collection slip through the existing printer parser.
- `CustomerSheet` displays the tab, refreshes after collection and retains the
  shared customer object so a subsequent sale does not reuse an old debt.
- `DataLogicSales` atomically guards collections; `TicketInfo` and
  `DataLogicSystem` preserve/print historical collection balances, including
  customized receipt templates.
- `CreditReturnIT` verifies two sales, returns, partial collections, oldest-sale
  coverage, newest-first running balances, empty accounts, discrepancy reporting
  without repair, overpayment rejection, changed-balance rejection, escaped
  statements and historical collection receipts in all three languages.
- The visible `CreditReturnUiTest` verifies collection of 20 from 50, the updated
  table, statement printing and action bounds at 760/1024px in EN/ES/CA and both
  FlatLaf themes. It also passes with `flatlaf.uiScale=1.5`. Captures are under
  `build/reports/customer-account/` in this worktree.
- The real seller-session `visualE2eTest` verifies supervisor authorisation,
  sale → return → collection → another sale, the account tab's keyboard action,
  collection receipts and statements. The screenshot gallery is
  `build/reports/credit-return-e2e/index.html`; images 30 and 31 show collecting
  €20 from €50, the €30 receipt balance and the account statement. Input is
  programmatic Swing input, not a physical touchscreen/keyboard claim.
- `spotlessApply`, `check`, `verifyTestLaneCoverage`, `fastTest`, the full
  `derbyTest` lane, focused credit integration/UI tests, `visualE2eTest` and
  `git diff --check` pass. Tests use disposable in-memory databases; no shop
  database or physical printer was used. External MySQL/PostgreSQL services
  were not run; there is no migration.

## Delivery decision — 2026-12-12

CodeRabbit review fixes in PR #208:

- Keep persisted fractional precision throughout the ledger/FIFO calculation;
  round only for balance comparison and display. Regression: two 1.005 debts
  total 2.01 without a false discrepancy.
- Load stored debt, debt limit/date and movements in one SQL statement snapshot;
  neither the tab nor statement mixes the passed customer object's stale balance
  with newer ledger rows.
- Wrap printer text without splitting UTF-16 surrogate pairs; verify XML printing
  with a supplementary character at the 42-unit boundary.
- Show a read-only live balance preview for cash, voucher and card tenders in the
  payment selector, including split payments. No cancel/confirmation step follows
  acceptance of a tender. The preview does not execute or authorise payments.
- Capture layout assertions inside the UI test's failure/cleanup scope so a
  failed assertion cannot leave an application-modal customer sheet open.

The user explicitly requires automated verification as the delivery gate, for
this ticket and future work. Manual counter-side tests, physical keyboard/touch
checks and user screenshot approval must never block delivery. The repository
instructions and UI-review skill now record this policy. Automated acceptance
checks above satisfy this ticket; physical testing remains unclaimed.

## Shipped

- Account tab, FIFO sale status, partial collection safeguards, historical
  collection balances and printable statements are implemented in the paths
  above, with English, Spanish and Catalan labels.
- Delivery is through a pull request, green required checks and CodeRabbit
  review, followed by GitHub rebase merge as authorised by the user.
