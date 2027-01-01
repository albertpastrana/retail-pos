# Collect or return one account ticket

Captured: 2027-01-01

Related: `tickets/done/customer-account-in-customers-screen.md`, `tickets/done/customer-account-settle-visit.md`

## Goal

Choose one pending account sale before collecting or returning. Other sales for
the same customer retain their pending amounts and items.

## Context

- Show number, date and pending amount. With multiple sales, require an explicit
  single selection; with one sale, open it directly.
- Only the selected sale's items and outstanding amount enter settlement.
  Support full, partial and mixed-tender collection, returns without collection,
  and excess refunds without paying down another sale.
- Persist receipt-to-sale debt allocations. Freeze the existing linked-return/
  oldest-first legacy distribution during migration; never invent historical
  operator selections. Preserve CURDEBT and existing receipts.
- Persist all future account reductions with allocations, including ordinary
  account refunds and legacy account-wide collection entry points. Deleting a
  reduction reverses its own allocations; reject editing/deleting sales with
  dependent allocations until those movements are reversed.
- Retain transactional locks, stale-state checks, supervisor/tender permissions,
  voucher redemption, card recovery and post-save print-error handling.
- Do not modify real databases or unrelated local files.
- The settlement summary says "Pending on #…" and "Left on ticket", not a zero
  account balance when another sale is still pending. Collection receipts identify
  the selected sale. Old account-wide entry points retain FIFO, now persisted.
- Allocation foreign keys use ordered account-ticket locks before terminal/customer
  locks. Derby uses explicit ordered write locks; MySQL/PostgreSQL use locking
  reads without establishing an obsolete repeatable-read snapshot.
- Deployment: back up the shop database and stop all tills before upgrading them
  together. Do not mix old account writers with ticket-specific settlement.
  Migration adds only the allocation table/index and derived rows; it does not
  rewrite receipts, stock or CURDEBT. An older binary cannot display the new
  ticket-specific allocations correctly; do not treat a binary downgrade as an
  accounting rollback.

## Done when

- With €40 and €60 sales, selecting and collecting the newer €60 sale leaves
  the older €40 pending, including after reload.
- Partial collection and item returns change only the selected sale. Returning
  more than its pending amount refunds the excess rather than reducing another sale.
- Cancel, stale selection, overpayment and cross-sale return selections save no
  unintended movement. Reversing/correcting an allocated collection is consistent.
- Migration preserves legacy pending amounts on Derby, MySQL and PostgreSQL;
  fresh install, upgrade and rerun checks pass.
- EN/ES/CA light/dark selection and settlement layouts are checked automatically,
  including keyboard selection, resizing and touch targets. Account guides explain
  selection.
- Formatting, relevant tests and CI verification are recorded.

## Verification

- Final targeted `CreditReturnIT` and the EN/ES/CA light/dark `CustomerVisitUiTest`
  pass. The 36 selection/selected-sale renders at 900/1024/1600 px are under
  `build/reports/account-ticket-selection/`; keyboard actions, explicit selection,
  cancellation, button text fit and 48 px targets are asserted. The picker also
  fits the Customers detail column's 440 px minimum width.
- `CustomerVisitIT.derby/mysql/postgres` passes with the new full/partial/mixed
  collection, selected return/excess, cross-sale rejection and reversal/correction
  cases, including empty/upgrade/rerun migration coverage. Same-total/stale
  allocations and correction of a scoped refund into an exchange are covered.
  A real Customers workspace save collects the newer €60 sale, verifies €40 remains
  on the older one and opens that sole remaining ticket directly afterward.
- Final `check`, migration checksums, `spotlessApply`, `verifyTestLaneCoverage` and
  `git diff --check` pass. All 23 targeted Derby cases pass, including the 16
  account-navigation cases and both stock-module migration/layout regressions.
- Full website/PDF/link/browser build passes.
- Full `ciCheck --continue` ran: the full fast and external-DB lanes passed.
  Derby had 208/211 passing cases: two stock-module schemas lacked CUSTOMERS
  (fixed in V69 and their final targeted rerun passes), and the unchanged
  `ReleaseNotesUiTest.keyboardReachesBothActionsAndHistoryAndEscapeClosesIt` timed
  out waiting for native keyboard focus, alongside macOS AWT accessibility errors.
  That unrelated full-suite failure is not reported as a pass; Linux PR CI remains
  the merge gate.
- MySQL stock aggregate verification exposed a binary floating-point difference
  below 3e-14. Its existing one-unit stock assertion now uses the suite's 1e-8
  tolerance, not exact DOUBLE equality; the final MySQL/PostgreSQL rerun passes.
- Tests used separate disposable Compose project `account-select-ticket`, ports
  23306/25432, with a temporary Gradle init script. Ran `up -d --wait` and removed
  that project's containers/network with `down -v`. The pre-existing `retail-pos`
  containers and the original checkout are untouched.
- No production database, physical till, touch hardware or printer verification
  is claimed.

## Shipped

- Implemented on `feat/customer-account-select-ticket` from fetched `origin/main`.
  Key paths: `CustomerAccountTicketPicker`, `CustomerAccountPanel`,
  `CustomerVisitPanel`, `CustomerVisit`, `CustomerAccountAllocations`,
  `CustomerAccount`, `CustomerAccountPrint`, `DataLogicSales` and `TicketInfo`.
- V69 persists and backfills allocations; historical receipts and CURDEBT are
  unchanged. English/Catalan guides and English/Spanish/Catalan labels describe
  single-ticket settlement.
- PR CI, review approval and rebase merge are delivery gates; no deployment or
  merge to main is claimed by this local implementation record.

## Integration authorisation

- The user approved rebasing PR #258 onto the latest `origin/main`, force-pushing
  the task branch and merging by rebase only after the new CI is green.
- Initial CI on `dfdf7c10` passed both complete build runs (format, fast, Derby,
  MySQL/PostgreSQL and check) and the website build. CodeRabbit and website
  deployment were skipped, not failed.
- Rebased onto fetched `origin/main` at `7ae014d1` without conflicts. `git range-diff`
  confirms the implementation patch is unchanged (`dfdf7c10` → `c5181dcd`).
  No unrelated worktree changes are present. Fresh post-rebase CI remains the
  merge gate.
