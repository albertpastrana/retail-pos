# Simplify the selected customer actions in Sales

Captured: 2026-12-26

Related: `tickets/done/customer-account-in-customers-screen.md`

## Goal

With a customer selected in Sales, offer only viewing that customer's details
and removing them from the current sale.

## Context

- Replace the current Open account / Change / Remove menu with View customer
  details (primary) and Remove customer from sale (secondary).
- Reuse the existing Customers account/detail handoff and Back to sale safeguards.
  Do not introduce another customer sheet or change financial rules.
- Without Customers permission, keep viewing disabled. Receipt correction must
  not gain the ordinary Sales handoff. Enter must never remove by default.
- Closing or Escape changes nothing. Removing clears only the sale reference,
  not the customer record or the sale's items/prices.
- Without a selected customer, preserve the current find/create flow. To change
  customers, remove the current customer and use that flow.
- Use EN/ES/CA labels, content-sized controls, theme tokens and 48 px touch targets.
- Existing unrelated in-progress tickets and untracked local files are excluded.
- Follow-up (2026-12-26): remove obsolete customer-dialog translations and dead
  Sales finder branches, checking dynamic translation keys and shared finder
  callers before deletion. Retain the finder/removal support used elsewhere.

## Done when

- The selected-customer dialog has only those two actions, with safe permission,
  keyboard and cancellation behaviour.
- Automated checks cover selection/removal/navigation and translated light/dark
  layouts; existing same-sale restoration coverage still passes.
- The customer-account guides describe the new action names.
- No obsolete labels from the retired customer sheet/visit dialogs or unreachable
  customer-change/removal branches remain in the Sales customer action.

## Shipped

- Implemented on `feat/sale-customer-actions` from fetched `origin/main`
  (`26c1be3a`). `JPanelTicket` uses `SaleCustomerActions` for exactly two
  content-sized, 48 px actions. Viewing retains the existing selected-customer
  Account tab and same-sale return flow; removal retains existing refresh logic.
- View is the safe default when permitted, disabled otherwise (including receipt
  correction); removal is never the default. Escape and window close cancel.
  EN/ES/CA strings, EN/CA customer and account guides, and the desktop E2E action
  lookup are updated.
- Automated verification passed: `spotlessApply`, `spotlessCheck`,
  `verifyTestLaneCoverage`, `check`, full `fastTest` (223 tests, one skipped), and
  targeted `SaleCustomerActionsTest`, `CustomerAccountNavigationTest`,
  `SharedTicketsIT`, `CustomerVisitUiTest` (26 tests, no failures).
  Local builds used `-x syncRunJars` to avoid replacing live launcher JARs.
- New modal tests exercise the real customer button for removal, cancellation
  and scoped navigation; rendered EN/ES/CA light/dark checks at 100%, 125%, 150%
  and 200% cover both permission states, full captions, touch targets, safe
  default/focus and Escape. Forty-eight fictional renders are saved under
  `build/reports/sale-customer-actions/`. Light/dark Catalan samples inspected.
- Website build, PDFs, links and browser checks passed again after the final
  customer-guide wording.
- No full desktop E2E or physical keyboard/touch/scanner test is claimed.
  Existing local untracked files and other tickets remain untouched.

### Obsolete-flow cleanup

- Removed 20 unused customer-sheet/visit/menu translation keys (57 entries across
  EN/CA/ES). Checked tracked source, resource/configuration references, the
  `customer.visit.` dynamic helper and `customer.account.` dynamic receipt labels
  before deleting; active dynamically constructed keys remain.
- Removed Sales' `openFinder` flag and its unreachable finder-removal branch:
  the finder now appears only in the no-customer `else` branch and starts with
  `search(null)`. Renamed the E2E helper from `openCustomerSheet` to
  `openCustomerDetails`; the retired sheet/visit dialog classes remain absent.
- Kept shared `JCustomerFinder` and its remove support: `SimpleReceipt` still
  passes an assigned customer and consumes `isRemoveRequested`; receipt search
  and replenishment also use the finder.
- Extended the real customer-button regression to cancel the finder after
  removal, search and select a customer again, and preserve the original items.
- After cleanup, `spotlessApply`, `spotlessCheck`, `verifyTestLaneCoverage`,
  `check`, full `fastTest` and the same 26 targeted modal/navigation/shared-sale/
  account UI tests pass. No database or unrelated local-file changes.
