# Prepare Retail POS 3.8.0

Captured: 2027-01-01

Related: `tickets/done/replenishment-quantities.md`, `tickets/done/customer-account-select-ticket.md`, `tickets/done/partial-card-payment.md`, `tickets/done/inline-ticket-search.md`, `tickets/done/receiving-live-customer-orders.md`, `tickets/done/consistent-sidebar-icons.md`

## Goal

Publish 3.8.0 from origin/main with all changes after v3.7.0 and complete translated release notes and upgrade precautions.

## Context

- Start from freshly fetched origin/main 9c7529d4. User reviewed the summary and explicitly requested this minor release.
- Include requested quantities, live receiving customer-order details, bulk status updates, per-ticket account settlement, partial card payments, inline receipt search, tax/barcode corrections and shared UI improvements.
- Document existing V68/V69/V70 migrations without changing them. Back up the database, stop all tills and upgrade together; mixed old/new account writers and binary-only accounting rollback are unsafe.
- Explain the expected-cash source-template limitation and that historical receipts/CURDEBT are not rewritten.
- Preserve published notes, private/untracked files and other tickets. Rebase merge only after green PR CI, then tag v3.8.0 and monitor all platform packages and publication.

## Done when

- Default version and EN/CA/ES notes identify 3.8.0, accurately cover the changes and migration/deployment precautions.
- Bundled-history and relevant local automated checks pass.
- Full PR CI gates rebase merge/tag; integration and four-platform packaging gate publication.
- Report final assets and remaining platform/hardware/updater verification limits honestly.

## Verification

- Passed `./gradlew spotlessApply` and `./gradlew integrationTest --tests com.openbravo.pos.forms.ReleaseNotesTest`, covering EN/CA/ES 3.8.0 notes, V68/V69/V70 warnings and all prior bundled versions.
- Passed `./gradlew check verifyTestLaneCoverage fastTest integrationTest --tests com.openbravo.pos.forms.CustomerVisitIT.derby --tests com.openbravo.pos.forms.TicketSearchIT.derby --tests com.openbravo.pos.inventory.StockSessionRepositoryTest`.
- Passed `./gradlew derbyTest --tests com.openbravo.pos.forms.ReleaseNotesUiTest`, including translated layouts and keyboard interaction.
- Passed `sh scripts/test-launcher.sh` (Darwin/Linux, system/bundled runtime, paths with spaces) and `git diff --check`.
- Existing migration checksums passed unchanged. No production/remote database accessed and no migration source modified. External-engine checks and full UI/database lanes remain PR/release CI gates.
- Real hardware/scanner/touch, interactive Windows use, remote shop performance, upgrade restore drills and updater rollback paths were not retested for release preparation.

## Shipped

Prepared 3.8.0 version, EN/CA/ES notes with coordinated-till upgrade/backup/rollback precautions, and bundled-history assertions. This closes preparation; user-authorised rebase merge/tag/publication follows green CI. Final platform availability is reported on the PR and GitHub Release.
