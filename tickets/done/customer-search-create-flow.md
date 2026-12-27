# Customer search and creation flow

Captured: 2026-12-27

Related: `tickets/done/customer-on-ticket.md`, `tickets/done/standardize-dialog-button-order.md`

## Goal

From sales, searching for an unknown phone and creating a customer should not
require retyping the phone. Keep the dialog actions predictable and customer
wording consistently feminine in Catalan and Spanish.

## Context

- Start from the latest fetched `origin/main`, not the previous task branch.
- Cancel is always the leftmost action. Finder order: Cancel, New customer,
  optional Remove, Select customer.
- Creation order: Cancel, Create customer. Create is the themed primary action;
  initial keyboard focus belongs to Name.
- Prefill phone-like searches (including common phone formatting), not names or
  mixed name/number queries. Preserve normalization on save and duplicate-phone
  selection/creation behaviour.
- This is the shared finder also used by receipts, ticket search and replenishment.
  Keep its selection/removal API unchanged; do not change unrelated dialogs.
- Localize the duplicate-phone prompt as part of this flow. English remains
  gender-neutral; Catalan and Spanish use feminine customer wording.

## Done when

- An unknown-phone search opens creation with that phone filled and Name focused.
- Name and empty searches do not put unrelated text in Phone.
- Cancel is leftmost in both dialogs; Create is primary and on the right.
- Cancel, close, Escape, Tab and Enter behave correctly without creating a
  customer on cancellation; selecting an existing duplicate still works.
- Automated UI checks cover English, Spanish and Catalan, light/dark themes,
  supported scales, translated-label fit and shared selection/removal paths,
  with rendered screenshots.

## Verification

- Branch `feat/customer-search-create-flow` starts at fetched `origin/main`
  (`c478093c`). No previous task commits were carried over.
- `./gradlew spotlessApply check` passes.
- Targeted `integrationTest` passes: 19 tests across `CustomerFinderUiTest`,
  `SaleCustomerActionsTest`, `ReplenishmentPanelLayoutTest`,
  `CustomersPanelLayoutTest` and `CustomersPanelSelectionTest`.
- `./gradlew fastTest` passes: 225 tests, one existing conditional skip.
- Automated modal checks exercise phone/name/empty/mixed searches, formatted
  phone normalization, Cancel/close/Escape, initial focus target and Tab order,
  Enter's actual default-action binding, missing required fields, localized
  search/create failures, and all three duplicate-phone decisions.
- Sales integration opens the actual finder from the customer button, creates
  from an unknown formatted phone, assigns the returned customer, retains the
  sale lines and emits one ticket-change notification.
- 48 rendered screenshots under `build/reports/customer-finder-ui/` cover the
  finder and creation dialog in en/es/ca, light/dark and 100/125/150/200% scales.
  Automated assertions verify action order, label fit and 48px scaled touch
  targets. Representative Catalan light/dark and Spanish screenshots reviewed.
- Shared call sites inspected: sales, `SimpleReceipt`, `JTicketsFinder`, and
  replenishment form/detail selection. Shared selection/removal contract and
  replenishment/customer layouts are tested; the full receipt/ticket-search
  entry flows were not manually exercised.
- Dialogs remain intentionally non-resizable. Creation uses content-based
  packing; the finder's existing 620×430 results-area minimum is now scaled
  and cannot shrink content-sized actions.
- Physical keyboard/scanner/touch testing on the till was not performed.

## Shipped

The shared customer finder carries phone searches into creation, consistently
places cancellation first, and uses a content-sized creation dialog with a
themed primary Create action and initial Name focus. Catalan/Spanish customer
labels and duplicate-phone actions are feminine; English remains neutral.
Changes are in `JCustomerFinder.java`, the three locale bundles, the two UI test
classes and the Derby CI test-lane registration. No database changes.
