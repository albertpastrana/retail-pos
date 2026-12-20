# Settle a customer visit: return some items, keep the rest, pay

Captured: 2026-12-11

Related: `tickets/done/credit-return-to-account.md`, `tickets/done/customer-account-tab.md`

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

## Implementation decisions

- Start from fetched `origin/main` at `36e022d9` in an isolated worktree; preserve
  unrelated local work in the original checkout.
- Enter from the customer sheet. Choose return quantities (keeps by default),
  full/nothing/partial collection and cash/card on the same screen. Excess
  returns default to voucher, with cash/card alternatives.
- Each original sale gets its own linked refund, all saved with the optional
  collection in one transaction. Refund line attributes retain the original
  line number, including ordinary refunds, so repeated products stay distinct.
- Payments remain account-level. Pending-sale status uses the account statement's
  oldest-first display convention; linked returns reduce their own sale before
  unallocated payments/legacy returns are applied. Fully covered sales disappear;
  partially covered sales show their unreturned quantities. Old unlinked refunds
  cannot be retroactively assigned to an original sale.
- Reject stale balances or changed pending quantities rather than collecting
  against a screen snapshot that is no longer current.
- Preserve the original-sale link when the existing exchange classification
  turns a mixed return/replacement into a normal receipt; its returned lines
  still count against the original quantities.

## Shipped implementation — 2026-12-13

- Local implementation on `feat/customer-account-settle-visit`, based on
  `36e022d9`. Entry: customer sheet → Account → Settle visit.
- `CustomerVisitDialog` reviews return quantities, account balance, full/partial/
  no collection, cash/card collection, and voucher/cash/card excess. Keeps is the
  default. A shared `JNumberKeys` supports touch input; Enter commits table edits
  without implicitly confirming a financial operation. One supervisor approval
  covers the complete settlement and the selected seller stays on the receipts.
- `CustomerVisit` revalidates the locked customer's balance and pending snapshot,
  saves all linked refunds and collection atomically through `DataLogicSales`,
  and uses the same tax calculation for the quote and persisted refunds. Printing
  happens after commit; stock uses the normal refund persistence path.
- V64 adds the nullable original-ticket reference, index and foreign key. Ordinary
  refunds retain original line numbers too. Account movements and printed
  statements include the original sale number. Historical unlinked refunds remain
  unlinked.

## Verification

- `CustomerVisitIT` passes on Derby, MySQL and PostgreSQL: fresh install, upgrade
  from V63 containing an old refund, migration rerun, foreign key enforcement,
  €200/€150/€50 and no/partial collection, stock and cash totals, multiple sales,
  fractional quantities, ordinary cash returns, exchanges, duplicate/stale
  selections, card collection, voucher excess, and rollback when the collection
  fails after refund/stock writes.
- `CustomerVisitUiTest` passes 24 visible-dialog scenarios: all four collection/
  excess flows in English, Spanish and Catalan and both themes. It checks safe
  defaults, the table's Enter action, decimal-comma input, numeric keypad actions,
  48px touch geometry, resize and translated-label widths. Seller-session excess
  flows exercise exactly one real supervisor prompt. Twelve rendered screenshots
  are in `build/reports/customer-visit-ui/` (normal and excess, each language/theme).
- Relevant existing credit return, customer-sheet partial payment and exchange
  tests pass. Two minimal stock-test schemas now include the TICKETS prerequisite
  needed by V64; their receiving/repository checks pass.
- `fastTest`, `externalDatabaseTest`, migration checksums, `spotlessCheck`,
  `verifyTestLaneCoverage` (355 assigned methods), and `git diff --check` pass.
- Ran `docker compose up -d --wait`, `./gradlew ciCheck` and the complete
  `./gradlew ciCheck --continue` diagnostic run. The full Derby lane has 123/124
  passing tests: the existing
  `ReleaseNotesUiTest.keyboardReachesBothActionsAndHistoryAndEscapeClosesIt` times
  out waiting for initial focus. Reproduced that same failure independently on a
  clean worktree at the unchanged base commit `36e022d9`; no release-notes code was
  changed. The new lane-count assertion was updated and rechecked successfully.
- Final targeted run: all seven credit/settlement/exchange tests pass, including
  the 24 settlement UI scenarios. Physical touch hardware/native OS scaling and
  a manual shop session are not claimed as tested. Automated checks are the
  evidence for the implementation, per the current main workflow.
- Disposable database containers were removed with `docker compose down -v`.
  No shop/development database or unrelated original-checkout work was changed.

## Requested visual E2E follow-up

- Run the real application in the light theme, capture the complete settlement
  flow and generate a reviewable HTML gallery. Include full/no/partial collection
  and excess refund, with real seller-session supervisor prompts and printed
  receipts. Seed only fictitious master data in a new in-memory test database;
  create all financial operations through the UI.

## Visual E2E result — 2026-12-14

- **PASS**: `CreditReturnEndToEndTest.cashierSettlesVisitInLightThemeWithScreenshots`.
  Real `JRootApp`, Catalan, light theme throughout, seller login, actual customer
  sheet → Account → Settle visit entry, and exactly one supervisor approval per
  settlement. No transaction fixtures, mocked services or direct persistence
  calls create the financial operations.
- 33 numbered screenshots with actions and expected results are embedded in the
  self-contained review gallery: `build/reports/customer-visit-e2e/index.html`.
  Original PNGs are kept alongside the HTML. The report includes a step index,
  verified outcomes, the 1024×768 settlement view, account movements and actual
  printed sale/refund/collection/voucher receipts.
- A: sell four €50 products on account; return three and collect €50 in the
  settlement dialog → debt €0, three stock returns, cash €50, pending list empty.
- B: second €200 sale; return three products and select no collection → debt €50,
  one item pending, no additional collection receipt or cash movement.
- C: reopen the visit; enter `20,00` using focused Swing keyboard events → debt
  €30 and cumulative cash €70, with the same item pending.
- D: return the remaining €50 item → debt reduction €30 plus voucher €20,
  debt €0 and no cash payout. All three refunds retain their original sale.
  Final stock is 10 each for products 1–3 and 9 for product 4 (one unit kept and
  paid in A). The actual close-cash overview displays €70 cash.
- The initial run exposed macOS application activation in the existing E2E
  harness: a native pointer click now activates the real text field before
  asserting focus and sending the existing Swing keyboard events. The close-cash
  assertion now reads the current overview's cash metric, replacing the obsolete
  `m_jCash` field. These are test-harness adjustments, not application changes.
- The existing sale/return/partial-payment/excess E2E also passes after the shared
  fixture changes. `spotlessCheck`, `verifyTestLaneCoverage` (356 methods) and
  compilation pass. Captures are supplied for the user's visual review; physical
  touch hardware is not claimed as tested.

Reproduce the light-theme gallery:

```sh
./gradlew visualE2eTest --tests 'com.openbravo.pos.forms.CreditReturnEndToEndTest.cashierSettlesVisitInLightThemeWithScreenshots'
```

## Recovery checkpoint — 2026-12-19

- The temporary worktree and generated HTML disappeared. Historical verification
  above describes the original runs; those artifacts are no longer available.
- Recovered the implementation, migration, translations and tests from the saved
  editing history on a new branch from freshly fetched `origin/main` (`36e022d9`):
  `feat/customer-account-settle-visit-recovered`.
- Persistent worktree: `/Users/albert/pworkspace/openbravopos-customer-account-settle-visit`.
  The original checkout's unrelated changes are preserved. The user requested
  one commit containing all task changes before continuing with gallery recovery.
- Compared all 19 recovered code/configuration files against the historical
  edits (ignoring formatting/comments): all match. Compilation and the 356-test
  lane assignment pass.
- Recovery verification: all seven targeted settlement/credit-return/exchange
  tests pass, including the 24 settlement dialog scenarios. Full
  `./gradlew ciCheck --continue` passes `fastTest`, `externalDatabaseTest`,
  formatting, checksums and lane assignment; Derby is 123/124 with the same
  previously reproduced release-notes initial-focus timeout. No release-notes
  change is included. Disposable database containers were removed afterwards.
- The visual E2E source and self-contained HTML generator are recovered and
  compile. The lost gallery has not yet been regenerated during this checkpoint;
  the requested single commit takes priority before continuing that work.

## PR review corrections — 2026-12-19

- PR: https://github.com/albertpastrana/retail-pos/pull/211. Initial GitHub
  Spotless, fast, Derby, external-database and check jobs all passed.
- CodeRabbit's six findings were verified and addressed. Original receipts with
  linked returns cannot be edited; persistence rejects the replacement before
  writing it. Linked refunds can be edited: the old receipt is deleted and its
  replacement validated/saved in one transaction, retaining all other returns in
  the quantity check. The completed-sales UI routes through this atomic method.
- Ordinary linked refunds acquire their original-ticket lock before cash-session
  or other consistent reads. Visit settlement locks selected originals before
  reading its snapshot. Regression tests use two sessions at REPEATABLE READ:
  an ordinary refund or settlement waits for the first return, then rejects the
  second return of the same unit without duplicating stock/payment effects.
- Total-discount lines are allocated to their eligible merchandise by tax group
  for both quoted and saved returns. A €100 article with a €10 total discount
  returns €90, also over successive fractional returns, without issuing an
  artificial excess voucher. Undiscounted returns retain their value.
- Refund printing failures now state that settlement is saved and direct the
  cashier to reprint the refund receipt (including its voucher code). Guidance
  and the linked-sale edit message are translated in all three languages.
- Standalone UI runs default screenshot output to `build` when no lane property
  is configured. The standalone 24-scenario UI test passes, as do both visual
  E2Es, formatting and test-lane coverage. Expanded discount, replacement,
  rollback and concurrency coverage passes on Derby, MySQL and PostgreSQL for
  fresh and upgraded databases. Shared-ticket and exchange checks also pass.

## Second review corrections and rollout contract — 2026-12-19

- Explicit Delete Ticket retains persistence; a separate `afterPayment` hook
  performs UI-only cleanup after successful checkout. A real completed-sales bag
  test verifies deletion removes the receipt/debt and checkout cleanup does not
  delete a persisted receipt. Linked originals remain protected from both edits
  and deletion.
- Replacement/deletion locks the customer before loading the balance to reverse.
  Settlement now uses the same original-before-customer order. Two-session RR
  coverage also races replacement with a collection on another sale: the paid
  amount is never overwritten, including when PostgreSQL safely aborts a stale
  transaction. The expanded tests pass on all three supported databases.
- Discounted returns allocate the rounded cumulative sale value less the actual
  linked amounts already returned. Two 9.99 units with a 9.99 discount return
  5.00 then 4.99, without issuing an artificial cent voucher. The quotation and
  persisted prices/taxes use the same allocation; undiscounted sales are unchanged.
- Snapshot items retain receipt UUID and product identity, rejecting a replaced
  sale even if its number, visible descriptions and prices stayed equal. Ordinary
  refund-line merging now also preserves the original-line identity; UI coverage
  verifies separate origins cannot merge and unlinked sales still can.
- Card collection/refund shows the external-terminal amount/direction and requires
  completion there before confirming the POS record, matching the existing manual
  card handoff. Three-language/both-theme coverage checks both directions. Refund
  printing is isolated by document: failures identify receipt numbers while later
  refund/collection printing still runs.
- **Deployment contract:** V64 is a coordinated upgrade, not a rolling/mixed-version
  writer protocol. Stop every till and other writer, preserve a database backup,
  replace all old binaries/launchers, migrate once, and only then restart updated
  tills. Disable/remove older launchers and prevent older database clients from
  reconnecting (including changing their database access where old binaries cannot
  be removed). Do not admit linked returns while any older writer can resume.
  Before live V64 writes, a failed cutover can return to the previous release by
  restoring the matching pre-upgrade database with writers stopped; never resume
  an older binary against the live V64 database. After live writes, recovery must
  preserve V64 state and follow the post-live procedure below, not restore that
  pre-upgrade snapshot as an ordinary rollback. This
  addresses both old save-then-delete writers and new unlinked legacy returns;
  the application does not claim database-level fencing of arbitrary old clients.
  Main integration does not deploy or migrate any shop database.
- Current targeted Derby/UI/shared component checks, MySQL/PostgreSQL regressions,
  formatting and lane assignment pass. The latest native desktop E2E retry stopped
  at customer-search focus before any financial operation; the earlier successful
  E2E runs remain historical evidence, not a claim that this retry passed.
- A separate Linux/Xvfb visual retry also could not finish (AWT native-queue idle
  synchronization in the temporary display); its disposable container was stopped.
  This does not replace the passing modal/controller/persistence regressions or
  the required GitHub CI checks, and is not reported as a successful E2E run.

## Third review corrections — 2026-12-19

- Use exclusive no-op UPDATE locks for customers and selected original UUIDs,
  not cursor-scoped FOR UPDATE reads. They survive result-set closure at Derby
  READ COMMITTED and retain the same lock order on MySQL/PostgreSQL. A two-session
  test invokes the lock, closes the statement, and verifies a competing collection
  cannot proceed until commit; it passes on all three engines, fresh and upgraded.
- Settlement requires `sales.Total`; selecting/saving any return additionally
  requires `sales.RefundTicket`. The entry button, row editing, confirmation and
  persistence handoff check the active user's permissions. UI tests use actual
  restricted role XML (checkout-only, refund-only and neither), including attempts
  to invoke saving after programmatically changing a disabled return selection.
- Before approval, card guidance explicitly says not to use the terminal yet.
  Only after supervisor approval does a contextual confirmation show the external
  amount/direction and ask the cashier to confirm terminal completion. Approval
  cancellation cannot reach this handoff. Three-language/both-theme tests verify
  rejected approvals open no terminal prompt and authorized card collection opens
  exactly one completion prompt. The POS remains a manual terminal integration.
- Targeted Derby/credit/exchange checks, all 24 modal scenarios plus restricted-role
  and cancellation coverage, both external databases, formatting and lane assignment
  pass. The existing native-display retry limitation above remains unchanged.
- The entitlement check also preserves the existing per-method permissions:
  positive cash/card collection requires `payment.cash`/`payment.magcard`, and
  excess refunds require the matching `refund.paper`/`refund.cash`/`refund.magcard`.
  Defaults prefer an allowed method. Restricted-role UI coverage verifies that
  withheld card collection or all excess-refund methods cannot be used even when
  checkout/refund actions themselves are granted; the account remains unchanged.

## Fourth review corrections — 2026-12-19

- Reject known linked-original edits both on opening the editor and in
  `preparePayment`, before any payment dialog. The locked persistence veto remains
  for races; failed ordinary card checkout now enters the same recovery path as
  visit settlement. A controller test verifies the pre-payment veto.
- Collection-only settlement depends on the locked account balance, not pending
  receipt instances or tax/item calculations. A same-balance receipt replacement
  no longer rejects a card collection with no returned merchandise; cross-database
  regression verifies this while returns still validate their original identity.
- The save API requires the approved return quote. Under its locks it recomputes
  refunds and rejects any changed total before writing receipts/stock/tenders.
  Regression changes a child tax without altering displayed item fields: the
  snapshot remains equal but the changed quote is rejected with no voucher,
  receipt or stock effect on Derby/MySQL/PostgreSQL.
- `CardPaymentRecovery.Completed` captures confirmed collection/refund amounts.
  A rejected/unconfirmed POS save keeps recovery application-modal until the
  cashier explicitly confirms external reconciliation/reversal after checking
  the account, receipts and terminal. Cancel/close keeps recovery open and never
  repeats the terminal handoff. This is a manual operational recovery, not an
  automatic bank reversal or a durable recovery claim across forced process exit.
  Successful POS saves with subsequent UI refresh failures report saved state,
  rather than directing reversal of a recorded payment.
- The UI regression completes one card handoff, commits a competing collection,
  forces stale-balance rejection, keeps recovery open once and then acknowledges
  reconciliation. It proves exactly one terminal handoff, preserved amount,
  unchanged failed-operation state and no duplicate card collection. Targeted
  Derby/controller/UI, external database, formatting and lane checks pass.

## Fifth review corrections — 2026-12-19

- Ordinary Sales History refund pickers now offer remaining quantities, preserving
  original-line IDs after filtering returned lines. A controller regression verifies
  that a half-unit already returned leaves only the remaining half in the picker.
  Gift vouchers and adjustment-only remainders cannot become merchandise refunds.
- A shared read-only linked-return preflight runs before the payment dialog; the
  same check is repeated under the original lock during persistence. Editing a
  saved refund excludes only that old receipt during preflight, while atomic
  replacement removes it before the authoritative check. Other returns still count.
- The additional JDBC commit comment was explicitly unverified, not an observed
  natural driver failure. Defensively, the touched failed-payment/settlement UI
  boundaries now roll back pending JDBC work even when Session already cleared
  its transaction flag; rollback failures abort/discard that connection before
  manual reconciliation or reuse. Shared Session/Transaction semantics are not
  otherwise changed, and this does not remove server-commit ambiguity.
- JDBC fault injection on actual Derby/MySQL/PostgreSQL connections models a
  failure before commit while writes remain pending, then a rollback failure.
  Cleanup removes/discards those pending writes: later successful transactions
  retain only their own rows. This tests the defensive boundary without claiming
  to have reproduced spontaneous driver commit failures.
- Visit loading uses the account statement's stored-balance snapshot and rejects
  disappearing source receipts cleanly, rather than combining an earlier customer
  balance with a later movement snapshot.

## Sixth review corrections — 2026-12-19

- Sales History and visit settlement now share the cumulative discounted-return
  allocation. The ordinary picker offers the remaining merchandise at its allocated
  value, without a standalone full-ticket discount. Before tender, selected return
  quantities are repriced with the same rule; save-time validation repeats the value
  check under the original UUID lock and rejects changed or unallocated values
  instead of changing an approved tender. Undiscounted returns retain their prices.
- Editing a linked refund excludes only its old UUID from both prior units and
  prior value. Mixed-flow regression covers visit → ordinary and ordinary → visit,
  Add Line over-refunds, Refund All under-refunds, atomic refund editing, zero final
  debt, and cumulative 5.00/4.99 rounding on Derby/MySQL/PostgreSQL, fresh and upgraded.
- Settlement, replacement and deletion take all their ticket locks in the same
  sorted UUID order, before customer locks. Replacement includes both old/new
  original UUIDs. A two-session regression holds the exchange UUID E < original A,
  observes replacement/deletion waiting for E first, then acquires A and completes
  both transactions without the previous parent/child lock cycle on all engines.
- Sales History checks the saved receipt UUID is still current before tender, in
  addition to the locked persistence veto. Controller coverage replaces a receipt
  while its old editor remains open and verifies payment preparation is rejected;
  the discount picker and pre-tender repricing are exercised through the real bag.
  The race after preflight remains protected by save-time validation/recovery.
- Targeted Derby/controller/UI/exchange checks, both external databases, formatting
  and 356-method lane coverage pass. Full `./gradlew ciCheck --continue` passes
  fast/external lanes, checksums and formatting; Derby is 123/124 with the same
  existing release-notes keyboard initial-focus timeout recorded above. The full
  run's first attempt exceeded the shell timeout; the completed retry confirms the
  sole failure. Disposable database containers were removed afterwards. No new
  native desktop E2E or physical-device verification is claimed for this revision.

## Seventh review corrections — 2026-12-19

- Loyalty redemptions are allocated with total discounts across the corresponding
  merchandise instead of dropping the redemption from the cumulative value. The
  100.00 merchandise / 10.00 loyalty / 9.00 total-discount sale returns 81.00, also
  across mixed visit/ordinary fractional returns. A loyalty-only sale returns 90.00.
  Explicit adjustment reversals are removed during pre-tender pricing so the same
  reduction is not counted twice. Existing total-discount-only cases remain covered.
- Return quantities and previous refund values now use one materialized history,
  not two independent history reads. Every original/refund reload is checked for
  disappearance and UUID replacement; stale reads raise the normal changed notice.
  Decimal quantity subtraction and shared boundary normalization accept typed 0.2
  after returning 0.1 of 0.3 without leaving a floating-point stock remainder.
- Sales History validates a repriced copy before applying it. Successful pricing
  updates the active lines, their receipt identity, visible rows and totals together;
  rejection leaves the draft unchanged. Refund One is disabled for a fractional
  remainder below one, while Refund Line remains available. Controller coverage
  inspects the actual rows/totals and both picker buttons, and scoped modal watchdogs
  turn unexpected dialogs into failures rather than hangs. Lock-order assertions
  now include E, A and customer, and mixed-return assertions check payout value and
  absence of an artificial voucher, not just debt and remaining units.
- **Correction rule:** a linked return/exchange with a recorded card operation is
  retained: Sales History and locked persistence reject its editing/deletion.
  The manual terminal integration has no durable external-reversal evidence, so a
  generic receipt correction must not release its consumed return entitlement.
  Supervisor/terminal reconciliation is separate and does not erase the recorded
  receipt. The notice is translated in English, Spanish and Catalan. Ordinary
  non-card linked corrections retain their existing atomic behavior.
- Voucher cancellation conditionally locks only unused issued vouchers and checks
  the affected count before removing the receipt. This is a current write even
  under MySQL REPEATABLE READ: a winning redemption vetoes correction; a winning
  cancellation makes redemption fail atomically. Two-session tests cover both
  outcomes on Derby, MySQL and PostgreSQL, fresh and upgraded. Card correction
  rejection tests verify receipt, stock, debt and consumed units remain unchanged.
- All targeted Derby/credit/UI/exchange/shared-ticket checks, both external engine
  regressions, fast tests, formatting and 356-method lane coverage pass. The previous
  commit's complete GitHub CI (including Derby) was green; current-head CI and final
  review must still be checked. Disposable database containers were removed. The
  previously documented native full-suite/E2E limitations remain unchanged.

## Eighth review corrections — 2026-12-19

- Loyalty is allocated over the full eligible merchandise value even when its tax
  ID does not match any merchandise. Total discounts retain tax-group allocation;
  the additional loyalty factor uses the actual shared tax calculator, including
  compound taxes. A complete return uses the full discounted sale entitlement for
  final cent rounding, minus prior payouts. Regression mixes 21%/10% merchandise
  with exempt loyalty, with/without a total discount, and mixes visit/ordinary
  halves: quotes and total payouts equal the original paid value, without excess.
- Voucher cancellation conditionally **deletes** unused vouchers in the receipt
  transaction and compares actual deleted rows, rolling back all deletions on a
  mismatch. It no longer depends on self-assignment update counts. The MySQL test
  preserves `useAffectedRows=true` in the fixture URL, asserts its no-op update
  returns zero, and verifies unused-voucher replacement plus both redemption races.
- Linked corrections lock/check the originating CLOSEDCASH row against till close
  before destructive writes. An already closed source is vetoed before tender too.
  Replacement and settlement take their target-terminal lock before customer locks;
  terminal existence uses a locking read so it does not establish an early MySQL
  RR snapshot. Two-session tests race deletion/replacement against actual till
  close in both orders. PostgreSQL may abort the losing close with SQLSTATE 40001;
  its explicit retry succeeds without removing a refund from closed history.
- Quote hydration checks the expected UUID still exists after reading its lines
  and payments. A JDBC-coordinated real second session replaces a 5.00 refund
  between its header and line reads: the interrupted quote raises changed(), and
  the retry still quotes 4.99. Valid below-limit quantities are never rounded up;
  tolerance only clamps representation overages down to the actual remainder.
- The ordinary picker subtracts matching original-line quantities already in the
  draft and refreshes displayed quantities/buttons after draft changes. Repeated
  Refund One cannot consume 2 units from an offered 1.5; Refund Line then consumes
  exactly the remaining 0.5. Deleting a draft line restores its availability.
- Targeted Derby/modal/controller/till-session checks and fresh/upgraded external
  regressions pass, including the additional MySQL driver mode. Fast tests,
  formatting and lane assignment pass. The native full-suite/E2E limitations
  recorded above are unchanged; current-head GitHub CI/review remain required.
- Full local `ciCheck --continue` again reaches Derby 123/124 with the known
  release-notes focus timeout. The first full external run reused databases already
  populated by the targeted till-session test and failed the fresh-install empty
  TERMINALS assertion. Recreated only the disposable containers and reran the
  complete external lane: all 17 methods pass. The earlier PostgreSQL race-test
  failure was its expected RR serialization outcome, now asserted by SQLSTATE and
  followed by a verified retry rather than accepted as an arbitrary failure.
  Disposable database containers were removed after verification.
- The first current-head CI run exposed a stock assertion representation difference
  on MySQL (`-13.25` versus computed `-13.250000000000002`). The concurrent-return
  stock check now uses 1e-8 tolerance, below the supported quantity boundary,
  while still requiring exactly one return's stock effect and one saved receipt.

## Operational recovery after cutover

- Before admitting live transactions, the operator verifies a usable pre-upgrade
  backup, exclusion of every old writer and successful V64 migration. Until the
  first live V64 write, a failed cutover can restore that matching snapshot while
  all writers remain stopped and then restart the matching previous release.
- After any live V64 transaction, stop all writers on a deployment/data failure
  and preserve a consistent copy of the current V64 database and its available
  database recovery logs. Retain the receipt/cash-session records, issued and
  redeemed vouchers, customer balances and stock movements together. Preserve
  the corresponding terminal transaction/batch reports before any recovery action.
- Recover forward on V64: repair the deployment against the preserved database or
  recover the latest consistent V64 backup with available database redo. Reconcile
  committed POS receipt IDs, account/stock/voucher effects and external terminal
  outcomes before resuming trade or retrying any collection/refund. Do not treat
  an absent/ambiguous POS receipt as permission to repeat a terminal operation.
- Restoring the pre-upgrade snapshot after live use is **not** a supported
  state-preserving downgrade: it loses later returns/collections and their consumed
  entitlements and does not undo money moved externally or issued vouchers. Keep
  the V64 evidence and writers stopped until the retained activity is recovered
  and reconciled; do not reopen old clients on an incomplete snapshot. This is an
  operator recovery procedure, not a claim that deployment, restore or terminal
  reconciliation has been performed by this PR.

## Ninth review corrections — 2026-12-20

- `saveTicket` now locks the customer immediately after the source-ticket and
  target-terminal locks and before any validator or account read can establish a
  MySQL RR snapshot. The ordinary `debt`/`debtpaid` branch reloads the customer
  balance under that lock before applying its delta. A regression captures a stale
  customer selection, commits a 20.00 collection from another session, then saves
  a 10.00 on-account sale; expected debt is 40.00 (50−20+10), not an overwrite to
  60.00. The fixture runs on Derby, MySQL and PostgreSQL.
- Linked refunds already paid as `cashrefund` or `magcardrefund` are retained just
  like recorded card operations. Sales History preflight and locked replacement or
  deletion reject edits while the cash session is open as well as closed. Tests
  assert cash/card payout receipts, stock, debt and consumed units remain intact.
  Unpaid-to-customer account-credit returns remain correctable as before.
- Account movements now carry their persisted receipt UUID into the visit preview.
  The handoff checks both that UUID and the requested customer before adding item
  names or quantities. A coordinated two-session regression reassigns the same
  receipt number to a different customer after the selected account's movement
  query; the preview rejects the successor rather than displaying its contents.
- Item-level visit history is loaded only for operators with the existing
  `com.openbravo.pos.sales.JPanelTicketEdits` permission. Users with checkout but
  without Sales History access still get the debt balance and collection controls,
  without sale line names/quantities. Return editing requires the same history
  permission. The role-XML UI test checks both the balance-only and full-history
  views, including a cashier allowed to collect cash but not view item history.
- Dialog entry first reads the account balance without hydrating sale lines. If an
  authorized item-history read fails because a linked receipt changed concurrently,
  the cashier can still collect the displayed debt; the dialog explicitly says to
  reopen the account to retry item returns. A separate account snapshot regression
  verifies balance-only loading omits line items.
- Stock assertions for replacement/correction now use 1e-8 tolerance where the
  database driver sums fractional REAL values differently (`-15.75` versus
  `-15.750000000000002`); receipt count, returned quantity and stock-effect
  assertions remain intact.
- A positive tax-group total-discount adjustment created to offset loyalty on a
  negative subtotal is valid when a loyalty redemption exists. Its per-tax-group
  merchandise factor can exceed one; the shared, tax-aware sale-level loyalty
  allocator applies the combined full-receipt cap afterwards. A 5.00 exempt item,
  100.00 taxed item, 10.00 exempt loyalty redemption and +0.50/−10.00 total
  discount now quotes and returns exactly the saved receipt total without excess.
- The tax-group merchandise base also excludes source lines with non-positive
  quantity. An exchange carrying 200 replacement units, a -100 original return,
  and a -10 total discount now allocates the discount over the 200 sold units and
  quotes/refunds 190, not 180: 90 reduces account debt and 100 is excess voucher.
- Targeted `CustomerVisitIT.derby`/UI tests, fresh/upgraded MySQL and PostgreSQL
  `CustomerVisitIT`, formatting, and the 359-method lane-coverage check pass. Full
  `ciCheck --continue` passes fast, external database, formatting, migration
  checksums and lane assignment; Derby is 123/124 with the same known
  `ReleaseNotesUiTest` initial-focus timeout reproduced and documented earlier.
  Disposable database containers were removed after the full run.
- After the balance-only/lazy return-history fallback, targeted Derby/UI and
  MySQL/PostgreSQL settlement tests pass again. The latest full local CI run has
  only the same `ReleaseNotesUiTest` focus timeout; external, fast, Spotless,
  checksum and lane coverage pass. Current-head CI/review for this final fallback
  is pending; disposable database containers were removed.
