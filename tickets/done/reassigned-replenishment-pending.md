# Reset reassigned replenishments to pending

Captured: 2027-01-01
Started: 2027-01-01

Related: `tickets/done/reassign-ordered-replenishment.md`

## Goal

Changing the supplier of an ordered replenishment returns it to pending so it
can be ordered from the replacement supplier.

## Decisions

- Supersedes the previous ticket's decision to preserve ordered status.
- Changing or removing a supplier on an ordered request resets it to pending.
  Selecting the same supplier is a no-op; pending requests stay pending.
- Preserve quantity, customer, notes, product and identity. Use the existing
  atomic detail update and optimistic concurrency checks.
- Do not change bulk pending-only assignment or historical action availability.
- Work in an isolated branch; existing unrelated in-progress tickets are untouched.

## Done when

- Automated detail-flow tests verify supplier replacement/removal resets ordered
  requests, selecting the same supplier preserves status, and fields survive.
- Existing translated-label, focusability, theme and supported-width checks pass.
- Formatting and affected replenishment regressions pass; record manual gaps.

## Verification

- The new regression failed before the production fix: expected `PENDING`, got
  `ORDERED` after changing supplier.
- `./gradlew spotlessApply derbyTest --tests
  com.openbravo.pos.forms.ReplenishmentPanelLayoutTest` passes after the fix.
  The detail flow checks replacement, removal, same-supplier no-op, persisted
  fields, historical action availability, translated labels and focusability in
  EN/ES/CA, both themes, and 980/1200/1440px widths.
- Inspected rendered reassignment captures in Catalan light and Spanish dark:
  the detail status is pending and the next action is Mark ordered.
- Physical keyboard/touch, real display scaling and live-installation testing
  were not performed. No production database was accessed.
- `./gradlew spotlessCheck derbyTest --tests '*Replenishment*'` passes:
  37 tests across 14 suites, no failures or skips.

## Shipped

- `ReplenishmentPanel.setDetailSupplier` now changes ordered requests to pending
  through the existing atomic detail update. Same-supplier selection remains a
  no-op; pending requests and historical action availability are unchanged.
- Updated `ReplenishmentPanelLayoutTest` to assert the corrected transition,
  supplier removal, no-op timestamps and preservation of request fields.
- Implemented on `fix/reassigned-replenishment-pending` from fetched `origin/main`.
  No migrations, translated strings or geometry changes.
