# Reassign ordered replenishments

Captured: 2026-12-30
Started: 2026-12-30

Related: `tickets/done/replenishment-suppliers-and-sharing.md`

## Goal

In Administration → Replenishments, an ordered request can be reassigned when
its supplier cannot deliver it.

## Decisions

- Enable the detail supplier action for pending and ordered requests. Keep
  received/delivered history and bulk pending-only assignment unchanged.
- Show Assign supplier without a supplier and Change supplier with one, in
  English, Spanish and Catalan. This supersedes the earlier always-Assign decision.
- Preserve the request status, customer, note and identity when changing supplier.
- Work in an isolated branch from origin/main; unrelated receipt changes in the
  original worktree are not part of this task.

## Done when

- Automated detail-flow coverage reassigns an ordered request and verifies the
  persisted supplier and preserved fields.
- Assign/Change labels, action availability and layout are checked in EN/ES/CA,
  both themes, and supported widths.
- Relevant formatting and regression checks pass. Record untested manual flows.

## Shipped

- The detail supplier button now allows pending and ordered requests, and switches
  between translated Assign supplier / Change supplier labels based on assignment.
  Received and delivered requests remain disabled; bulk behaviour is unchanged.
- Changed `ReplenishmentPanel.java`, the three `pos_messages` bundles, and
  `ReplenishmentPanelLayoutTest.java`.
- `./gradlew spotlessApply integrationTest --tests
  com.openbravo.pos.forms.ReplenishmentPanelLayoutTest --tests
  com.openbravo.pos.forms.ReplenishmentSupplierTest` passed (2 tests).
- Automated UI/database coverage changes/removes/reassigns suppliers for pending
  and ordered requests, checks labels and focusability, preserves customer,
  note, product, creation date and status, and verifies historical states stay
  disabled. Layout checks cover EN/ES/CA, both themes, and 980/1200/1440px widths.
- Rendered screenshots are in `build/reports/replenishment-screenshots/`;
  inspected ordered-request captures in CA light, ES dark and EN light.
- `spotlessCheck` and `git diff --check` passed. A broader
  `integrationTest --tests '*Replenishment*'` attempt also selects external
  MySQL/PostgreSQL cases; those report connection failures because the database
  containers are not running (34 passed, 3 failed). This change adds no migrations.
- Physical keyboard/touch, real display scaling and live application testing
  were not performed. No production database was accessed.
