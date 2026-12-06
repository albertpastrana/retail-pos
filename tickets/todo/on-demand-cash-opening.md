# Open till sessions on demand

Captured: 2026-12-06

## Goal

Create a till session only when the first operation requiring it is committed.
Starting the POS, browsing, preparing/cancelling a ticket and closing a session
must not create an empty successor session.

## Context

- Resume an existing open session for the terminal, including legacy sessions.
- All persisted receipts need a session: sales (any payment method), refunds,
  exchanges, voucher operations, customer debt payments and manual cash in/out.
- Create the session and its first receipt in one transaction. Serialize opening
  and closing through the terminal row; publish application state after commit.
- Opening time is the first persisted operation time; allocate sequence on creation.
  Assign receipt and closing times while holding the terminal lock. A timestamp
  captured before acquiring the lock is not persisted as the operation time.
  Clamp operation time to the last persisted close if MySQL rounded it up.
- A movement reversal is bound to the displayed session. Reject a stale reversal
  before creating anything; reload the movement list and clear its selection.
- Closing clears the terminal's active session atomically, retaining history.
- No migration or cleanup of old sessions. No automatic closing or new cash count.
- Work is isolated from unrelated source-worktree changes on feature/on-demand-cash,
  based on fetched origin/main d191d4c5. Related cash-closing report redesign is
  separate work and must remain compatible with movement-only sessions.

## Done when

- Starting/restarting without an operation creates no session; existing sessions resume.
- Sales, refunds, customer payments and cash in/out can each be the first operation.
- Cancelled/failed operations leave no new session or dangling terminal reference.
- Later operations reuse the active session; concurrent connections create only one.
- Closing creates no successor; the next operation creates the next sequence.
- A session containing only cash movements can be closed and printed.
- No-session status and closing/movement views work in English, Spanish and Catalan.
- Formatting, focused persistence/concurrency tests and relevant UI checks pass;
  manual verification limitations are explicitly recorded before handoff.

## Implementation status (2026-12-06)

Implemented in the isolated worktree
`/var/folders/bw/yjgfqxgj4bjg1y92lzts77_m0000gp/T/opencode/on-demand-cash`
on `feature/on-demand-cash`. The user requested a PR, green CI and CodeRabbit
review, then rebase integration into main. Keep in todo until remaining manual
acceptance resumes; integration is not evidence of physical printing validation.

- `CashSession` centralizes read-only resume, transactional opening and closing.
  A terminal-row write lock serializes opening/closing across connections. The
  sequence and first receipt roll back together on persistence failure.
- Startup only resumes. Closing atomically sets DATEEND and clears ACTIVE_CASH;
  it does not create a successor. Existing session history is retained.
- Checkout (including its outer shared-ticket transaction), customer debt payment
  and cash in/out publish application state only after the operation commits.
  The existing explicit-session persistence APIs remain for compatibility.
- Closing and movement screens refresh persisted state on activation. No-session
  closing/printing are disabled. The initial screen explains automatic opening
  in English, Spanish and Catalan. Movement-only sessions remain closable.
- No schema changes, migration or cleanup of historical sessions were added.

Verified:

- `./gradlew spotlessApply`
- Focused OnDemandCashIT Derby persistence/concurrency and screen-state checks,
  DataLogicSalesPersistenceIT, ExchangePersistenceIT and CashClosingTest.
- `./gradlew check verifyTestLaneCoverage fastTest`
- `./gradlew derbyTest` (full lane).
- New coverage includes sales/refunds and a real debt repayment as the first
  operation; cash-in/out and reversal; rollback after receipt creation and after
  outer shared-ticket completion failure; reuse/restart, sequence allocation,
  stale-close rejection and simultaneous opening from two connections.
- Component checks cover unopened/movement-only closing and movement screens in
  all three languages. Existing initial-screen layout previews cover both themes.

Pending:

- MySQL/PostgreSQL cases passed in PR #183 CI for the initial implementation.
  Local Docker remains unavailable. Review fixes add a useAffectedRows=true case
  and stale-reversal/same-second timestamp assertions on all three engines.
- Manual running-POS acceptance: startup with no session, cancelled payment,
  first sale/refund/debt repayment, cash in/out, close and next operation; keyboard,
  focus, resized/translated screens, and partial/closing receipt printing.
- PR: https://github.com/albertpastrana/retail-pos/pull/183. Initial CI passed all
  lanes. After the quota reset, CodeRabbit completed its full review. Its three
  findings are addressed: session-bound reversals, timestamps assigned under the
  lock (including MySQL whole-second precision), and terminal existence verification independent of MySQL update
  counts (retain the write lock and check existence in a separate read).
- Final implementation CI passed at `8087d5ee` on both push and PR workflows:
  spotless, fast-tests, check, derby-tests and external-database-tests. The
  external lane includes MySQL default mode, MySQL useAffectedRows=true and
  PostgreSQL. CodeRabbit completed the full review and its follow-up inspection
  supports the under-lock timestamp replacement; passing CI was reported back
  on the review thread. The manual acceptance above remains outstanding.

CI follow-up: the initial timestamp-rejection approach caused false rejections
when MySQL rounded a close into the next second. CodeRabbit also identified that
rounding down could admit an older captured timestamp. Replaced that approach
with the common under-lock timestamp rule above, covering sales/refunds, debt
payments, vouchers, stock history and cash movements. Added same-second and
rounded-up-boundary regression assertions. Transient Maven HTTP 429 failures and
an unrelated replenishment scrolling test failure were also observed in CI.

The original source worktree has unrelated modified/untracked documentation,
catalog data, configuration, keys and tickets. None were copied or modified.
