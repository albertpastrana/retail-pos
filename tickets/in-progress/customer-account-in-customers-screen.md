# Move the customer account into the Customers screen

Captured: 2026-12-24

Related: `tickets/done/customer-account-tab.md`, `tickets/done/customer-account-settle-visit.md`, `tickets/done/credit-return-to-account.md`, `tickets/done/customer-on-ticket.md`

## Goal

The customer account has one home, the Customers screen. A cashier sees the debt, collects money and takes returned items there, without stacked dialogs, and can get there from a sale and back without losing it.

## Context

The account works, but it is hard to find and takes too many dialogs. Today it is only reachable by putting the customer on a ticket, pressing the customer button and opening the second tab of `CustomerSheet`. "Settle visit" then opens `CustomerVisitDialog` on top of that. The Customers screen shows the debt but offers no action on it.

Design: screens 6 to 11 on https://claude.ai/artifact/NT6ehiMSY5tfurrCjCtuVp (6 is a clickable prototype). The prototype shows layout and flow; take fonts, colours and components from the application's own theme.

### Decisions

- **Ledger presentation.** Dates use `dd/MM/yyyy`; receipt references use `#number` or `Rnumber` for returns. Keep movement labels and Balance/Status headings short. Align receipt, amount, balance and status headers and cells right; give movement less width and receipt more width.
- **Settlement redesign (operator feedback; canvas screens 7 and 10).** Replace the whole Customers workspace during collection/return, hiding the list, header, metrics and tabs. Use a small left-aligned account-back button. Item cards and payment use non-resizable columns; omit item cards without return permission. Single-unit cards show both Keeps/Returns options, with a strongly contrasting theme-token selection, Keeps by default. Multi-unit rows show minus, Returns n of total, plus. Collection amount is directly editable; Pays in full/Not paying today appear below it only when items are returned and debt remains. Labels are localized in ca/es/en. Summary labels are left-aligned, amounts right-aligned, To pay emphasized; hide return summary rows unless an item is returned.
- **Compact payment controls.** Use an opt-in fixed 230 × 226 logical-pixel keypad, four rows (7/8/9, 4/5/6, 1/2/3, C/0/decimal), with keys at least 48 px high. This intentional fixed geometry prevents stretching and preserves space for vertically stacked permitted payment methods to its right. It does not change other keypad layouts. Payment has no scroll container at the tested till sizes. Cash received/change appear only for cash. Both amount fields explicitly select the keypad target on touch/focus, indicated only by the theme focus border (no keypad-target caption). Confirmation uses the standard button radius.
- **Final density and hierarchy feedback.** Reserve the primary brand colour for confirmation. Both Keeps and Returns now use exactly the same two appearances: selected uses ink/surface inverse contrast and unselected uses the base surface; do not use a third, beige initial selection. No check or circle indicators. Join both choices into a selector at the right of each item, beside a wrapping, non-editable name and receipt/price. Derive selector width live from its text/font (approximately 190 px minimum), not a frozen preferred width, and keep at least 48 px touch height. Derive row height from Swing's wrapping rules; only the item list scrolls. Tenders and cash received fill the available width beside the fixed keypad. Change and remaining-debt labels are left-aligned and their amounts right-aligned, with change larger. Account-back width follows its complete text up to the available window width; do not retain hidden summary-row space.
- **Cash received.** Blank means exact cash, as before. An entered amount below the collection amount blocks confirmation and shows a specific localized explanation. Invalid precision or negative amounts remain rejected.
- **Selection clarity and stable columns (2026-12-25 feedback, revised after review).** The check/circle indicators were rejected and are removed from every choice. Retain native selected accessibility state and localized selection tooltips. Reuse checkout's cash/card PNG artwork and `PosIcons.ticketCheck()` for the external voucher, with no added state marks; tint monochrome PNGs with the current theme's ink for dark-mode contrast. Tender icons/text are leading-aligned, with equal-width icon slots. Reserve the payment column's content-derived width once when opening the flow, with remaining width assigned to items. Do not feed width-dependent item preferred sizes back into column allocation. Selection, balance changes and tender switches must never resize that column at a fixed window size.
- **Privacy.** Screenshots and UI fixtures must use fictional customers only, never names or phone numbers from the development PostgreSQL backup.
- **One home.** Add an "Account" tab to the customer detail in `CustomersPanel`, after "Summary". The Debt metric also opens it. The tab shows the limit, the balance mismatch warning, the movements with their running balance and sale status, and the statement print action. No second customer list or sheet.
- **One action, "Collect or return".** It replaces "Pay debt" and "Settle visit". Marking no items is a plain collection; marking items is a return, with or without a collection. Every item is "Keeps" by default.
- **No dialog for it.** It opens inside the Customers screen: the pending items replace the customer list, and the payment takes the place of the detail. A back action returns to the account. Saving returns to the account with a confirmation.
- **Payment.** Full remaining balance by default, with "all", "nothing" and a typed amount, using `JNumberKeys` and the keyboard. Cash, card and voucher are visible buttons, not combo boxes. The confirm button says what it will do, for example "Save return and collect €50.00".
- **Excess.** When the return is worth more than the debt, nothing is collected. The screen shows the amount to give back and offers voucher (default), cash or card. The prototype starts on cash; the voucher default from the shipped flow stands.
- **From sales.** With a customer on the ticket, the customer button opens a short menu: "Open account", "Change customer", "Remove from ticket". Without one it opens the finder, as today.
- **Back to the sale.** The Customers screen opened this way has the customer selected on the Account tab and shows a "Back to sale" bar with the number of items and total. It reopens the same ticket.
- **Non-persisted Simple-mode drafts.** Ordinary Sales navigation also restores the retained snapshot. Starting a new sale or closing the operator view requires an explicit discard confirmation while a nonempty snapshot has no parked row. Declining preserves the draft and return action, including from an intermediate task. A vetoed New sale never leaves a customer selection for a later restoration.
- **Remove `CustomerSheet` and `CustomerVisitDialog`** once nothing uses them. Their collect, settle, print and refresh logic moves to one place; it is not copied into `CustomersPanel`.

### Must not regress

- Financial rules stay in `CustomerVisit` and `DataLogicSales`: one transaction, rejection of stale balances or changed items, no overpayment, linked returns.
- Supervisor authorisation in seller sessions, asked once, on confirm.
- The card terminal confirmation before a card operation is saved, and `CardPaymentRecovery`.
- Existing payment and refund permissions. Without return permission the item list is not shown and the cashier can still collect.
- If printing fails, the operation stays saved and the message says so.
- Cash given and change to return, as "Pay debt" shows today. The prototype does not draw this.

### Known gaps to solve

- `CustomerVisit.settle` only accepts cash and card for the collection, while "Pay debt" also accepts vouchers. Add vouchers with the same validation, or merging the two actions loses them.
- Leaving sales parks the ticket (`JTicketsBagShared.deactivate`), but `activate` always creates a new one. "Back to sale" must reclaim the parked ticket by its ID. If another till has taken it, use the existing message. An empty ticket is not parked today, so its customer must also survive the round trip.
- `CustomersPanel` uses the fixed index `3` for the Data tab in its change listener and its Enter action. Adding a tab shifts it.
- The account can now be opened from administration mode too. Check that the receipt's user and active cash session are right there before allowing a collection.
- Opening the account needs the `com.openbravo.pos.customers.CustomersPanel` permission. Default roles have it. For a custom role without it, the menu shows only "Change customer" and "Remove from ticket"; do not change custom roles in a migration.

### Not in this ticket

Changes to the debt model or the database schema, and correcting existing receipts.

## Slices

1. Account tab in the Customers screen, with the shared account logic extracted.
2. "Collect or return" inside the screen, including vouchers and excess.
3. Customer menu in sales, "Back to sale", and removal of the two dialogs.

## Done when

- From the Customers list, a cashier reaches a customer's account in at most two actions and sees balance, limit and movements.
- Debt €200: returning €150 of items and collecting €50 leaves €0, with the items back in stock, without opening a dialog other than supervisor or card confirmation.
- Collecting €20 with no items marked leaves €180. This works in cash, card and voucher.
- Debt €30 and a €50 return leaves €0 and gives back €20 by the chosen method.
- After saving, the balance, movements, customer list and total debt are all up to date.
- From a sale with two items, opening the account, collecting and pressing "Back to sale" shows the same ticket with the same items and customer, and leaves no duplicate parked ticket.
- A stale balance, a cancelled supervisor or card confirmation, and missing return permission are covered by tests and save nothing they should not.
- `CustomerSheet` and `CustomerVisitDialog` are gone, and their tests cover the new screen.
- Rendered checks at 900, 1024 and 1600 px wide in English, Spanish and Catalan, light and dark, show no cut labels. Keyboard, focus and 48 px touch targets are checked.
- The user guides for the customer account describe the new steps in Catalan and English.

## Verification in progress

- Reproduced an erroneous UI prerequisite: collection was disabled whenever no active cash session existed. `DataLogicSales` already creates the first cash session transactionally. Removed that UI prerequisite without changing transactional validation. An automated UI test now saves a collection without return permission and without a pre-opened till and verifies zero remaining debt.
- Remaining UI denial conditions now have translated explanations (collection permission, seller selection, administration mode, tender permission, or no operation). This identifies a confirmed blocking case; it does not establish which condition held in the user's previous session.
- `CustomerVisitUiTest` renders fictional collection-only, return, excess and no-return-permission cases in ca/es/en and light/dark at 900/1024/1600 px. Images are under `build/reports/account-layout/`. Button-text-fit assertions and missing-seller denial checks pass.
- Latest refinement adds the multi-unit scenario and renders at 720 px high. Tests check button text, ancestor clipping (including change), the fixed keypad width, all 12 keys and their order/height, conditional shortcuts, no payment scroll pane or split handle, and explicit keypad routing between amount and cash received. Tests run with `-x syncRunJars` while the existing desktop process is open, avoiding replacement of its running JARs.
- The refinement passed targeted `CustomerVisitUiTest`, `CustomerVisitIT`, `CustomersPanelLayoutTest`, `JPaymentExternalVoucherTest` and `ScannerSpacePaymentTest` with `spotlessApply`. The screenshot matrix now has 90 synthetic renders (five scenarios × three widths × three languages × two themes). After confirming the desktop process had exited, rebuilt the launch JARs normally. Physical touch/keyboard verification and full-task E2E delivery checks remain outstanding.
- Latest density pass adds voucher and 18-item scrolling scenarios to the existing matrix, including 900 px in ca/es/en and both themes. UI tests assert label/button fit, wrapping names, explicit mouse/focus keypad routing and border state, blank/insufficient cash behaviour (including no save when disabled), right-aligned amounts, full-width cash controls, and stationary payment controls while the item list scrolls. Render using normal Swing painting rather than print-mode painting.
- Stability regression now repeatedly selects every item for return, switches back to Keeps, restores the initial state and cycles all permitted tenders at each rendered width. It asserts unchanged payment-column bounds, native selected state, selection tooltips, shared tender artwork in both states and button fit including icon width. Rendered fixtures remain fictional.
- The 2026-12-25 refinement passed `spotlessApply`, `git diff --check` and the targeted `CustomerVisitUiTest`, `CustomerVisitIT`, `CustomersPanelLayoutTest`, `JPaymentExternalVoucherTest` and `ScannerSpacePaymentTest`. Launch JARs were rebuilt after confirming the prior desktop process had exited. Full-task E2E and physical operator checks remain unverified.
- Latest correction removes the rejected state marks and tests identical styles/enabled state for both item options, absence of marker icons, leading tender alignment, equal icon slots and shared artwork in both states. A late selector-font enlargement regression checks labels still fit without changing the reserved payment width. Isolated Swing text measurement keeps long item names fully visible when the selector's natural width changes.
- `./gradlew spotlessApply`, targeted `CustomerVisitUiTest` and `CustomerVisitIT` passed during this iteration. Full application navigation/E2E, focus and scanner coverage, user guides and broader delivery verification remain outstanding. Requested an anonymized screenshot from a return-enabled profile as additional context, not as a delivery gate.

## PR verification

- PR #225 implements the account workspace and same-ticket navigation. `SharedTicketsIT` verifies reclaiming the original parked ID/customer without duplicate rows, and rejects reclaim when another till owns it.
- Saved operations disable repeat confirmation. Completion and print-failure messages survive return to the account. Re-entering Customers discards an unfinished workspace instead of showing the previous customer's operation.
- Restored the existing refund chooser regression across EN/ES/CA and light/dark (account selection, excess voucher, undo and no-debt cases). Updated desktop E2E assertions for item selectors and two-item sale restoration.
- `externalDatabaseTest` passed locally against the existing isolated Compose databases. The containers were already running and were not created or stopped by this task.
- Updated both account guides with the integrated steps and synthetic fictional screenshots. Website build, PDFs, links and browser checks passed locally.
- Full local Derby execution hit a keyboard-focus failure in `ReleaseNotesUiTest` before the command timeout. Desktop E2E crashed in native macOS `libobjc`/AWT on Temurin 21; neither run is reported as passed. The generated JVM crash log is excluded from the PR.
- Physical touch/scanner checks remain unclaimed. Required CI and CodeRabbit review are pending before the authorised rebase merge.
- Initial Linux CI caught an undersized account action button (platform-dependent preferred height). Account collection and statement actions now retain their text-derived width and enforce a scaled 48 px touch height; the rendered regression requires it.
- The latest PR build passed the full Linux Derby suite and the website build. The duplicate push build failed in an unrelated replenishment visibility regression and was rerun unchanged. The second local desktop E2E run timed out waiting for text-field focus before another native macOS crash; it remains unverified.
- Added real modal cancellation checks for both seller supervisor approval and the card-terminal handoff. Each verifies the dialog appeared, cancellation leaves no result or non-sale receipt, and debt remains €200. `spotlessApply` and `CustomerVisitUiTest` passed in an isolated local run. Earlier overlapping local Gradle runs corrupted their shared result files (EOF/missing binary result), so those attempts are not passes.

## CodeRabbit review corrections

- Confirmed the review's navigation defects. Failed parking now vetoes departure and retains the live draft, including a rejected ownership change. Receipt correction panels no longer offer the Sales-only account handoff; correction replacement context never enters ordinary Sales.
- Account/restore handoffs are scoped to the originating operator view and cleared synchronously after navigation (including permission/discard vetoes). Customers keeps its return context across intermediate tasks, clearing it on a completed return, entry to Sales, or operator-view close.
- Restoring shared, snapshot and simple-mode tickets reloads the customer by ID, preserving lines while using the current debt. Explicit account requests resolve archived customers independently of filters; missing customers and new-customer creation clear the account instead of exposing the previous customer.
- Multi-unit and fractional lines retain minus/plus and now provide a decimal quantity field routed to the shared keypad. Quantities pass through `CustomerVisit.returnUnits`. The label remains Returns n of total; only the item list scrolls.
- Settlement failures show their explanation. A confirmed-card failure reconciles once and clears its recovery record before any retry. Return movement text identifies the original sale with `#`, not a refund `R`.
- `CustomerAccountNavigationTest` adds regressions for parking rejection/database failure, refreshed balances in all restore modes, correction gating, operator-scoped/vetoed handoffs, archived/missing/new customers, retained return context, and one-time card reconciliation with visible stale-state errors. The existing render matrix checks fractional keyboard/keypad entry and rejected over-quantities in ca/es/en and both themes.
- `spotlessApply`, `verifyTestLaneCoverage`, `CustomerAccountNavigationTest` and `CustomerVisitUiTest` pass locally after these corrections. Broader checks and re-review are pending. Guides now explain decimal quantity entry and distinguish a printable account statement from an original collection receipt.
- Full local Derby execution after the review corrections passed 132/133 tests; only `ReleaseNotesUiTest` failed waiting for keyboard focus amid native macOS AWT accessibility errors. The full fast lane and `check` pass. The local external-DB rerun found persisted terminal rows (6 PostgreSQL / 10 MySQL) where empty-database tests expect zero, plus an unavailable backup lease in the pre-existing Compose services; no destructive database/container cleanup was performed. Fresh CI databases remain the delivery gate.
- The final targeted account/navigation/settlement/refund/shared-ticket suite and website build (PDFs, links and browser checks) pass. Native crash logs remain the only excluded worktree files.
- Both fresh Linux CI builds of `865b16e2` pass every lane, including all 133 Derby tests and external databases. Re-review was initially rate limited; it was requested again after the cooldown. Thread follow-up identified fractional returns when exactly one unit remains: preserve the Keeps/Returns choices and reveal decimal quantity entry only after Returns is selected, defaulting to one full unit. Keeps hides it and resets the return. The ca/es/en light/dark render matrix covers quarter-unit entry and over-quantity rejection for this case too.
- The single-unit fractional refinement passes `spotlessApply`, `CustomerVisitUiTest`, `CustomerAccountNavigationTest` and the complete website/PDF/link/browser build. Updated only fictional return/excess screenshots in the guides. Final CI and CodeRabbit re-review remain pending.
- Fresh CI for `632f4537` passes all lanes. The second review identified additional failure paths: retain the one-shot customer request separately from the return bar; refresh a parked ticket's customer inside the reclaim transaction before committing ownership; keep Customers current and retain its original snapshot when Sales activation/restoration fails; and never insert a previously persisted shared ID after another till deletes it.
- Corrected those paths. Database-exception parking vetoes resume ownership polling only after the modal closes; explicit ownership rejection keeps the draft visible with guarded writes that cannot recreate a deleted sale. Collections now use `DataLogicSystem.getExternalVoucherName()`, matching ordinary checkout rather than a stale per-till property.
- Added injected-reload-failure coverage for claim rollback, unchanged editor/identity, preserved simple/shared snapshots, and successful retry. An automated `JPrincipalApp.showTask` flow verifies a failed Back to sale stays in Customers with its two-line snapshot, then succeeds on retry. Regressions also cover dirty customer edits during reactivation, rejected-then-deleted shared rows, polling recovery, and a shared voucher campaign name that differs from the till property.
- `spotlessApply`, `verifyTestLaneCoverage`, all six `CustomerAccountNavigationTest` cases and `CustomerVisitUiTest` pass locally after this second review. Broader verification and re-review are pending; no additional database/container or sibling-worktree changes.
- `spotlessCheck check fastTest` and targeted `SharedTicketsIT`, `CustomerVisitIT`, `CustomerAccountNavigationTest` and `CustomerVisitUiTest` also pass together after these changes. CI on the next head and CodeRabbit remain the merge gate.
- The next CI passed the website, fast, formatting, check and external-DB lanes, but both full Derby workers exhausted their 1 GiB heap. The new navigation fixtures had closed JDBC sessions without dropping their uniquely named in-memory Derby engines. Teardown now explicitly drops only those isolated test databases and asserts Derby's successful-drop SQL state; the heap limit is unchanged.
- The third review reported one remaining request race, with no new architecture findings: a second activation could supersede the first load before it consumed the requested customer. Pending IDs now survive stale loads, are not recreated from an already-handled return context, and never overwrite dirty/new customer details. A latch-controlled regression covers stale-first-load routing plus dirty edits and a later successful load.
- `spotlessApply`, `verifyTestLaneCoverage`, all seven navigation tests and the account UI matrix pass after these fixes. A full local fast/Derby rerun is in progress; final fresh CI and re-review are still required.
- Both fresh Linux CI runs for `e8bb9eb9` passed every lane, including all 136 Derby tests at the unchanged 1 GiB limit. Full local fast/check/format passed; local Derby completed 135/136 with only the known macOS release-notes focus failure and native AWT errors.
- The fourth review found deferred-request lifecycle gaps and three navigation concerns. Explicit customer selection now cancels deferred routing; cancelling an edit resumes it; ending the return context clears it. Obsolete-worker regressions await SwingWorker's DONE notification, not just the end of the database call.
- New sale now clears its prepared request even when task deactivation vetoes navigation. A real `JPrincipalApp` regression accepts the first dirty-edit prompt, declines the second, and verifies no abandoned customer survives. Simple-mode snapshots restore on ordinary Sales entry; New sale and operator close require explicit confirmation before discarding non-persisted lines. Failed restoration still retains Customers and the original snapshot for retry.
- Opening an embedded visit invalidates pending customer loads and holds the visible customer until returning. Its back action restores the matching header/account together and starts a fresh load. A controlled late-worker regression checks that neither a hidden detail change nor a mismatched account survives.
- `spotlessApply`, `verifyTestLaneCoverage`, all ten navigation cases and the account UI matrix pass after these fourth-review corrections. Fresh CI and CodeRabbit re-review remain the merge gate; no manual or full-desktop E2E pass is claimed.
- `spotlessCheck check fastTest` and targeted navigation/UI/transaction/shared-ticket tests pass together. The purchase-history keyboard/double-click fixture now consumes its receipt request during task activation, like the real view, and asserts no request remains afterwards. Both guides describe Simple-mode draft restoration and explicit discard confirmation.
- The obsolete-worker regression fails when the stale-completion guard is temporarily disabled, then passes with the guard restored; it waits for DONE and asserts both selection and the absence of a stale load-error label. The complete website build, PDFs, links and browser checks also pass.
