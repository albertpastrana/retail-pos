# Transfer customer orders to a sale

Captured: 2026-12-26

Related: `tickets/done/customer-orders-delivered.md`, `tickets/done/customer-on-ticket.md`

## Goal

From a customer's detail, one button transfers all received orders awaiting
pickup to a sale, assigns the customer and marks those orders delivered.

## Context

- Use “Passar al tiquet” / “Pasar al ticket” / “Add to ticket” in the existing
  customer screen. No selection dialog, payment step or extra confirmation.
- Transfer only `RECEIVED` customer orders, one unit per request (requests have
  no quantity field). Pending, ordered and delivered entries stay unchanged.
- Append to the current sale if it has no customer. If it already has any
  customer, preserve it and create a new sale, even for the same customer.
- Navigating from sales parks the current ticket: recover that exact ticket
  when appending, rather than silently using the newly activated empty sale.
- Delivery is final at transfer time. Removing lines or cancelling the sale
  never reopens an order.
- Manual-review correction (2026-12-26): transfer resolvable products normally.
  If a manual/deleted product cannot be resolved, show its name in an explicit
  warning asking the cashier to add it manually. Do not invent a price or block
  the rest of the transfer. All received requests still become delivered,
  including the products the cashier must add manually.
- The all-manual case must open the correct customer sale without inserting
  artificial product lines. Its empty shared ticket must remain recoverable
  when parked and must not be orphaned when cancelled.
- The pickup caption must remain fully visible after font, scale or look-and-feel
  changes; do not cache its preferred width during construction.
- Persist shared-ticket contents and delivery together; reject duplicate or
  stale pickup attempts. A failed transfer must not deliver any orders.
- Preserve existing local work and the separate customer-account redesign.
- Integration follow-up: rebase onto the shipped customer-account workflow,
  preserve its guarded same-sale restoration and non-resurrection protections,
  and treat pickup as an explicit customer request so ordinary account restore
  cannot replace it. Reuse the shared parked-ticket reclaim API.
- CodeRabbit follow-up: pickup requires the Standard/shared bag. Simple mode
  has no durable destination or parked-sale selector, so disable pickup there
  and reject direct non-shared transfers before writes. Do not silently publish
  a Simple-mode source to the shared queue.
- Retain the suspended shared source across a failed pickup and subsequent
  Customers/Sales navigation until a successful retry or explicit New/Cancel.
- Recalculate all retained draft lines' taxes with the assigned customer before
  saving, not only the newly added lines.
- Keep empty pickup drafts durable after ordinary line edits; only explicit
  cancellation/payment removes them. Persist the names requiring manual entry
  on the ticket and remind the next operator on shared restore/takeover. This is
  a reminder, not a payment blocker or an automatically verified checklist.
- Deployment: update all tills sharing the queue before using empty pickups.
  Reconcile all empty pickups and every mixed pickup carrying manual reminders
  before rollback; old versions cannot display that handoff. No mixed-version parity.
- Second CodeRabbit review: carry the persisted shared identity into account
  navigation even for zero-line pickups. Use optimistic versions on editor saves
  so a stale note/status/customer edit cannot undo delivery. Pickup requires both
  Sales and Replenishment permissions, checked in the UI and command boundary.
- Keep each manual reminder associated with its original customer after customer
  reassignment or subsequent pickup. Label reminders for other customers with
  their original name, preserving the requested anonymous-sale append contract.
- Third review: retain a suspended source even if Sales fails before bag
  activation and pickup is called with no active ticket. Direct entry updates
  must check expected status as well as timestamp, including second-precision MySQL.
- Shared Sales operators are fulfillment delegates for the minimum manual-entry
  handoff attached to a shared sale: product description/code and original customer
  identity when different from the sale customer. Do not copy request notes,
  supplier/contact data or order history. Reading that sale handoff does not grant
  pickup/delivery authority, which still requires Sales and Replenishment.
- Fourth review: pickup uses the activated Sales editor's tax snapshot, also used
  for ticket installation and checkout calculation. Standalone service callers
  without an editor load their own snapshot. A concurrent tax-list edit must not
  make persistence and the activated sale disagree. The failure message must
  mention applicable tax configuration as well as catalogue registration/pricing.
- Fifth review: a pickup reclaim must warn about the whole resulting manual
  handoff, including earlier reminders when the new requests all resolve.
  Pickup-only properties stay on shared drafts and are excluded from permanent
  receipt attributes without mutating the live draft on save/failure.
- During failed-pickup recovery, ordinary edits do not replace the retry target.
  Park any separate edited draft before recovering the original. Explicit New,
  Cancel or selecting another sale continues to acknowledge a different flow.
- Install pickup drafts with their transaction's chosen date, preserving ordinary
  activation-time date refresh for other sales.

## Done when

- The received-orders action is available from the customer detail and opens
  Sales with all eligible products, current prices/taxes and the customer.
- Anonymous current sales retain their existing lines; customer-assigned
  sales are preserved separately.
- Delivery and ticket persistence succeed together, and repeated clicks cannot
  add the same received requests again.
- Tests cover state filtering, ticket selection, failure rollback, duplicate
  attempts, and no reopening after later ticket edits.
- Rendered layout checks cover English, Spanish and Catalan, both themes,
  keyboard activation and touch-sized controls.
- Mixed and entirely manual pickups produce a named manual-entry warning after
  a successful transfer; failures produce no success warning and deliver nothing.
- Rendered button checks assert the actual laid-out caption is not ellipsized,
  including after a font change, rather than comparing to a cached width.

## Verification

- `./gradlew spotlessApply` and compilation pass.
- Targeted integration tests pass: `CustomerOrderPickupIT`,
  `CustomersPanelLayoutTest`, `CustomersPanelSelectionTest`, `SharedTicketsIT`
  and `ReplenishmentStatusTest`.
- Original pickup coverage included both shared and simple ticket bags, preserving an
  already assigned customer's sale (including the same customer), recovering
  the exact anonymous parked sale, manual barcode resolution, missing products,
  stale snapshots, failed persistence rollback, concurrent tills and duplicate
  submissions. Later line removal and ticket deletion leave delivery final.
- Automated Swing checks render Summary and Orders at 900, 1024 and 1600 px,
  in English, Spanish and Catalan, in both themes. They assert the action's
  content-derived width, 48 px minimum height, focusability and Space activation.
  Screenshots: `build/screenshots/customer-order-pickup/`. Physical touch,
  scanner and keyboard testing has not been performed.
- Full `./gradlew ciCheck --continue` is not green locally. `check`, `fastTest`
  and `verifyTestLaneCoverage` pass. The Derby lane reports the unchanged
  `ReleaseNotesUiTest.keyboardReachesBothActionsAndHistoryAndEscapeClosesIt`
  keyboard/focus timeout (also reproduced alone), then runs out of heap.
  External tests report four failures in unchanged migration/configuration
  tests: empty-database assertions find 18/30 existing terminals in the shared
  PostgreSQL/MySQL fixtures, and backup-lease assertions return null.
- Follow-up: each new pickup test fixture now drops its own random Derby memory
  database after closing, rather than retaining it for the whole lane. Targeted
  pickup/layout/shared-ticket checks pass again. The pickup timestamp guard also
  preserves JDBC fractional-second precision, covered by a microsecond fixture.
  The full local Derby rerun completes all 137 tests without heap exhaustion;
  its only failure is the existing physical-focus test described above.
- Final implementation verification: GitHub CI is green for `eebb7405`:
  build, formatting, fast tests, `check`, full Derby under Linux/Xvfb, and
  MySQL/PostgreSQL tests all pass. Runs:
  `https://github.com/albertpastrana/retail-pos/actions/runs/51932422426`,
  `https://github.com/albertpastrana/retail-pos/actions/runs/51932428258`.
  PR: `https://github.com/albertpastrana/retail-pos/pull/229`.
  Those CI results apply to the original implementation; the follow-up
  verification is recorded below.
- Manual-review follow-up: `spotlessApply`, the targeted pickup/customer-layout/
  selection/shared-ticket/status suites, `fastTest`, `check` and
  `verifyTestLaneCoverage` pass after both corrections.
  Button screenshots now use a font enlarged after construction and assert
  Swing's actual laid-out caption is unabridged in all three languages/themes
  and widths. Mixed/all-manual and deleted-product tests verify the named warning
  result, final delivery, preserving an existing customer sale, and parking,
  resuming, adding the first line to and cancelling an empty shared sale.
  The sales-screen warning is tested to occur once after success and never
  after a failed transfer. Physical manual re-testing remains unperformed.
- No migration or production database change is involved. Existing local test
  database containers were already running and are not task-owned.
- Rebased onto `origin/main` at `26c1be3a` before the authorised integration.
  Combined the new account navigation/restore code with pickup, reused
  `reclaimParkedTicket`, retained guarded writes for persisted IDs, and made
  pickup visible to `hasCustomerRequest` so an older account snapshot cannot
  override an explicit pickup. Updated the rendered Orders-tab lookup and the
  activation-time request-consumption fixture for the added Account tab.
- Post-rebase `spotlessApply`, targeted pickup/layout/shared-ticket/account
  navigation suites, complete `fastTest`, `check` and lane coverage pass together
  with `-x syncRunJars` to avoid replacing the running desktop's JARs. Added
  regressions for deleted persisted pickup sources and account-restore isolation.
  Native macOS AWT accessibility warnings were emitted, but the run passed.
  Fresh CI and the explicitly requested CodeRabbit review remain merge gates.
- CodeRabbit follow-up verification: formatting, targeted pickup/layout/shared/
  account-navigation suites, `fastTest`, `check` and lane coverage pass together.
  Regressions cover repeated failed-pickup navigation then retry for anonymous
  and assigned sources, customer-specific tax persistence, durable manual names,
  add/remove-last-line then park/resume/cancel, and refusal without writes in
  Simple mode. Rendered controls verify Simple-mode disabling and its localized
  explanation in English, Spanish and Catalan, both themes. Shared resume
  invokes the persisted reminder; physical testing remains unperformed.
  The new commit still requires fresh CI and CodeRabbit before merge.
- Second review corrections pass `spotlessApply`, pickup/shared/account navigation,
  all `Replenishment*` integration tests, rendered customer layout, `fastTest`,
  `check` and lane coverage together (`-x syncRunJars`). Regressions cover empty
  account return and cancellation with/without a line, concurrent claim/delete/edit
  refusal, stale editor writes after pickup, permission denial without writes,
  and per-reminder customer provenance across reassignment and another pickup.
  The existing direct-update status fixture now reloads its version after changing
  status. Physical checks remain unperformed; fresh CI/CodeRabbit are merge gates.
- Third review corrections verified after rebase onto `origin/main` at `a5fb199f`,
  retaining the new `SaleCustomerActions` dialog and both Derby lane entries.
  Formatting, pickup/shared/account navigation, `SaleCustomerActionsTest`, all
  Replenishment integration suites, rendered layout, `fastTest`, `check` and lane
  coverage pass together. New regressions cover pickup before bag activation,
  subsequent navigation/retry, and stale direct updates when the stored timestamp
  is unchanged (whole-second precision). Shared handoff readership and its
  deliberately minimal fields are documented. Fresh remote CI/review still required.
- Fourth review correction passes formatting and the same expanded integration,
  fast/check/coverage suites. The tax regression changes the database rate after
  Sales activation, then verifies pickup storage, editor installation and checkout
  tax calculation use the same activated snapshot and totals. Missing-tax failures
  are checked in EN/ES/CA and leave orders Received with no draft writes.
  This verifies checkout calculation, not physical payment completion.
- Fifth review fixes pass formatting, all previous targeted integration suites,
  plus Derby customer-visit/receipt and on-demand cash suites, fast/check/coverage.
  Regressions verify previous reminders are returned on a fully resolvable pickup,
  permanent receipt loading excludes pickup metadata while shared/live drafts
  retain it, edited replacement drafts are parked without redirecting recovery,
  and real Sales installation preserves the saved pickup date/tax across a
  validity boundary while ordinary activation still refreshes the date.
  Catalan pickup documentation now uses the Orders view's `Entregat` label.

## Shipped

The customer Summary and Orders tabs expose the one-click pickup action.
`CustomerOrderPickup` prepares and validates the whole draft, closes only the
received requests and saves the shared ticket in the same transaction. The
ticket bags preserve/recover the source sale across navigation and publish the
draft only after success. No payment or cancellation hooks reopen requests.
English and Catalan stock/order guides describe the new flow.
The pickup buttons retain content-derived widths after font changes.
Unresolvable products are listed in a post-transfer manual-entry warning instead
of blocking the transfer. Empty all-manual customer sales remain recoverable and
cancellable; no artificial product lines or prices are inserted.
