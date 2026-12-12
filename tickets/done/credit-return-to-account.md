# Return goods from a credit sale to the customer account

Captured: 2026-12-11

## Integration decision

The user authorised committing, pushing, opening the application PR and merging
with rebase after checks pass. Integration branch
`feat/credit-return-to-account-main` starts at latest `origin/main` (`58cc22aa`).
Only the implementation, its reviewed layout fixes, translations, verification
and their tickets are carried over. Preserve newer release-note functionality
and the already-published documentation; unrelated local work remains untouched
in the original feature worktree.

Related: `tickets/todo/customer-account-tab.md`, `tickets/todo/customer-account-settle-visit.md`

Visual-review follow-up: `tickets/done/refund-table-column-widths.md` covers the
user-reported truncation in both refund tables and its updated screenshots.
The payment selector follow-up is `tickets/done/payment-selector-layout.md`;
website documentation and its verified draft are tracked in
`tickets/done/document-credit-account-flows.md`.

## Goal

When a customer returns goods they took on account, the cashier can reduce the customer's debt by the returned value instead of paying cash back. Example: €200 sale on account, €150 returned → the customer owes €50, and no cash leaves the till.

## Context

Overall model (applies to all three credit tickets): each customer has one account. A sale on account adds to it, a return to account subtracts, a payment subtracts. The balance is the sum. Payments go to the account, never allocated to a receipt. Design canvas: https://claude.ai/artifact/NT6ehiMSY5tfurrCjCtuVp

Observed before implementation:

- The refund payment selector (`JPaymentSelectRefund`) only offers voucher, cash and card refund. There is no "to account" option, so a return of goods bought on account forces a cash payout while `CUSTOMERS.CURDEBT` stays unchanged. This is the cause of the shop's report.
- `DataLogicSales.saveTicket` updates `CURDEBT` by the payment total for every `debt` / `debtpaid` payment. Negative `debt` payments represent account reductions. Integration coverage confirms this model; refund persistence now additionally protects against overdrawing a changed balance.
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

## Implementation and verification — 2026-12-11

Visual end-to-end verification with step-by-step screenshots was completed at
the user's request, using an isolated test database and the real application.

Implemented locally on `feat/credit-return-to-account`:

- `JPaymentSelectRefund` offers the account option only for an indebted customer.
  The original credit-sale preference is kept in receipt attributes so cancelling
  and reopening checkout does not lose it. Existing refund authorisation remains.
- `JPaymentAccountRefund` applies at most the outstanding debt. Its explicit
  partial-apply action returns to the normal refund selector, voucher first;
  undoing the split restores the available account reduction. Refund tabs support
  keyboard navigation and the new action has a content-sized, 48px-minimum target.
- The customer is refreshed at checkout. `DataLogicSales` stores the reduction
  and receipt atomically with a compare-and-set balance update, currency rounding,
  and rollback on failure. No schema change or receipt allocation is introduced.
- The balance at return time is saved in existing receipt attributes. Runtime
  decoration of printable receipt resources includes it on customized templates
  and reprints without editing database resources. Disabling receipt printing
  still leaves the standard display-only template display-only.
- Reuse the checkout permission (`sales.Total`) for the account tab; no new role
  permission or supervisor bypass is introduced.

Automated verification:

- `CreditReturnIT`: €200 credit sale, €150 account return, collecting the remaining
  €50 (also split into €20 + €30), stock restored, no cash payout, historical
  balance on reprint, voucher/cash/card excess, stale balance rejection, rollback,
  and decimal amounts that exhaust the balance exactly.
- `CreditReturnUiTest`: actual visible modal refund selectors in English, Spanish
  and Catalan; default selection, reused dialogs, split/undo, voucher remainder,
  hidden account option without debt, Swing keyboard-navigation actions,
  translated action width and touch minimum. The actual customer-sheet payment
  flow collects €20 of €50 and displays/persists €30 in each language, without
  changing the existing partial-payment control.
- 28 targeted Derby tests pass, including existing sale/refund persistence,
  payment-total validation, exchanges and cash-closing coverage. `fastTest` passes.
- `verifyTestLaneCoverage`, `spotlessCheck`, and `git diff --check` pass.

## Visual end-to-end verification — 2026-12-11

- Run: `./gradlew visualE2eTest`. Result: **PASS**, 32 numbered screenshots.
- Driver: `src/integrationTest/java/com/openbravo/pos/forms/CreditReturnEndToEndTest.java`.
  This opt-in lane launches the real `JRootApp` in a visible desktop window with
  normal seller-session permissions and supervisor prompts. It seeds only master
  data (customer, terminal, products and starting stock) in a new in-memory Derby
  database. Every sale, return and collection is made through real UI controls and
  focus-targeted Swing keyboard events. There are no mocked application services,
  direct transaction inserts or direct calls to `saveTicket` in this test.
- Gallery: `build/reports/credit-return-e2e/index.html`, with `01.png`–`32.png`.
  Captures render the actual displayed Swing components and actual screen-printer
  receipts; they are not mockups or desktop-wide screenshots. Each numbered image
  has its action and expected amount in the gallery. The test database is discarded
  on process exit; production and development databases are untouched.
- Main flow: four €50 products sold on account → debt €200; three returned with
  Reduce account preselected → debt €50, returned stock restored, cash €0; collect
  €50 from the customer sheet after supervisor authorisation → debt €0, cash €50.
- Second flow in dark theme: €50 sale on account; collect €20 → debt €30; return
  €50 → account reduction €30 plus voucher €20, debt €0. Final actual drawer cash
  is €70, with no `cashrefund` rows; account movements sum to zero. Three original
  articles are back in stock and the fourth remains sold.
- Reviewed screenshots include both themes at a 1280×900 desktop window, account
  selection, actual refund receipts and voucher codes, both supervisor prompts,
  partial-payment focus and Enter confirmation, customer balances, and cash closing.

Issues exposed and fixed by this E2E run:

1. `CustomerSheet.payDebt` used only `getTicketUserInfo()`, which is null in a
   normal seller session. Collection failed with `missing_ticket_user`. It now
   falls back to the already-selected ticket seller, preserving authorisation.
2. The sheet's fixed 390×230 geometry clipped the Close action. It now uses its
   packed content size; the E2E asserts that Close fits inside the action panel.
3. `JPanelCloseMoney` labelled the total of all payment methods as Cash, showing
   €50 after the account-only sale/return despite a zero drawer balance. That
   field now reads the actual cash total; the E2E asserts €0 at that step.
4. The screen-printer's white paper inherited a pale foreground in dark theme.
   `printer/screen/JTicket` now uses black ink on its existing fixed white paper,
   intentionally independent of application theme. Both rendered refund receipts
   are captured and the E2E checks the ink colour.

After these fixes, the credit integration/UI tests, cash-closing tests and the
relevant on-demand-cash tests pass, as do the E2E, lane coverage and formatting
checks. The seller-session E2E supplies regression coverage for the collection
failure that the earlier administrator-only UI test could not detect.

## Shipped implementation

- The user reviewed the running preview and screenshots, requested the table and
  payment-layout corrections, then authorised integrating the complete application
  change into main through its PR and green CI. Those corrections are included.
- Revalidated on a clean branch from latest main, preserving 3.2.0 release notes
  and previously published guides. Narrow persistence/payment/cash-closing tests,
  both-theme three-language dialog checks and refund-table tests pass. The full
  32-step desktop E2E and `verifyTestLaneCoverage`/`spotlessCheck` also pass.
- Existing release notes are marked as already seen only in the isolated E2E
  fixture, so the real new main login flow remains intact. Recent receipts are
  selected through their real table; scanner and collection keyboard input still
  use the actual Swing controls.
- Account returns use negative debt movements, guarded compare-and-set updates
  and transactional persistence. Old refund balance metadata is cleared if an
  edited return switches to a cash-only tender; regression coverage verifies it.
- Main implementation paths: `JPaymentAccountRefund`, `JPaymentSelectRefund`,
  `DataLogicSales`, `TicketInfo`, `DataLogicSystem` and `CustomerSheet`. The shared
  layout and cash-field fixes are covered by the same integration and E2E flows.
- No schema change, real database edit or receipt-25 correction is included.
  Physical touch hardware and native OS display scaling are not claimed as tested;
  touch geometry, keyboard actions and scaled table fonts are checked automatically.
- Application integration does not publish a new packaged release. Documentation
  distinguishes main development builds from the unchanged published 3.2.0 build.
