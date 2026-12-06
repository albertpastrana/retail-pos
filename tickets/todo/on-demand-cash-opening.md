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

- MySQL/PostgreSQL cases are registered in externalDatabaseTest but were not run:
  `docker compose ps` reports that the Docker daemon is unavailable.
- Manual running-POS acceptance: startup with no session, cancelled payment,
  first sale/refund/debt repayment, cash in/out, close and next operation; keyboard,
  focus, resized/translated screens, and partial/closing receipt printing.
- GitHub CI and CodeRabbit review will be recorded after the requested PR run.

The original source worktree has unrelated modified/untracked documentation,
catalog data, configuration, keys and tickets. None were copied or modified.
