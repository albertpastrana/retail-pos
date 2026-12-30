# Change status from the replenishment multi-selection card

Captured: 2026-12-30
Started: 2026-12-30

Related: `tickets/done/replenishment-bulk-status-actions.md`

## Goal

Administration users can change the status of several selected replenishments
without opening each request separately.

## Decisions

- Replace the selection card's pending-only Mark ordered shortcut with a
  keyboard-accessible Change status menu: Pending, Ordered, Received, Delivered.
- Confirm the selected request count and destination state; cancelling changes
  nothing. Disable a destination when every selected request already has it.
- Delivery is available only when every selected request is Received and has a
  customer. Explain the disabled action; never silently skip selected requests.
- Use the existing atomic `updateStatuses` service, preserving customer,
  supplier and notes. A missing/ineligible request or SQL failure rolls back the
  complete batch. Keep unsaved-detail protection.
- Retain the active list/supplier filters and refresh rows/counts after success.
- No stock movements, notifications, migrations or changes to sales mode,
  single-request actions, bulk supplier assignment or deletion.
- This is a separate branch/PR from supplier reassignment PR #248.

## Done when

- Automated UI tests cover multiple selection, available/disabled destinations,
  confirmation and cancellation, atomic persistence and preserved fields.
- EN/ES/CA labels and both themes fit supported widths; keyboard/focus behaviour
  is covered where practical. Rendered screenshots are retained.
- Formatting and focused regression checks pass; untested manual flows are
  recorded honestly.

## Shipped

- The Administration multi-selection card now offers Change status instead of
  the pending-only Mark ordered shortcut. It retains supplier and delete tools.
- The menu exposes Pending, Ordered, Received and Delivered, disables a shared
  current state, and explains why delivery is unavailable for an ineligible batch.
- The confirmation names the count and destination; Cancel is the default Enter
  action and Escape dismisses it. Nothing changes before confirmation.
- The existing atomic status service updates every selected request or rolls
  back the batch. Unsaved detail edits block the operation; filters stay active
  and rows/counts refresh. No stock or customer notification side effects.
- Changed `ReplenishmentPanel.java`, EN/ES/CA `pos_messages` bundles,
  `ReplenishmentStatusTest.java`, and `ReplenishmentPanelLayoutTest.java`.

## Verification

- `./gradlew spotlessApply integrationTest --tests
  com.openbravo.pos.forms.ReplenishmentStatusTest --tests
  com.openbravo.pos.forms.ReplenishmentPanelLayoutTest` passed (10 tests).
- `./gradlew check verifyTestLaneCoverage integrationTest --tests
  'com.openbravo.pos.forms.Replenishment*Test' --tests
  'com.openbravo.pos.inventory.Replenishment*Test'` passed (33 tests).
- `git diff --check` passed.
- Automated UI/database checks cover cancellation, safe keyboard defaults,
  confirmations, pending/ordered/received and delivery eligibility, mixed
  statuses, preserved notes/customer/supplier/EAN, unchanged filters, unsaved
  edits and sales-mode restrictions. Existing service tests verify full rollback
  on invalid delivery or missing rows.
- EN/ES/CA, both themes, and 980/1200/1440px selection-card layouts were rendered
  and asserted. Inspected CA light and ES dark captures at 980px, and the ES
  dark menu. Screenshots: `build/reports/replenishment-screenshots/`.
- The broad run emitted non-fatal macOS AWT accessibility warnings; all selected
  tests passed. No external database containers or production database were used.
- Physical keyboard/touch, real display scaling and live application testing
  of the new bulk menu were not performed; these are not delivery blockers.
