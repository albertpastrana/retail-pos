# Prepare Retail POS 3.7.0

Captured: 2026-12-31

Related: `tickets/done/partial-stock-receipt-unknown-products.md`, `tickets/done/reassign-ordered-replenishment.md`, `tickets/done/stock-management-and-receiving-workflow.md`, `tickets/done/customer-search-accents.md`, `tickets/done/replenishment-sidebar-icon.md`

## Goal

Publish 3.7.0 with partial goods receiving and all changes merged after v3.6.2, and notify the user when every platform package is available.

## Context

- Start from freshly fetched origin/main 0b623646. Partial receipt posting is a new operator capability, warranting a minor release.
- Include ordered-request supplier changes, discoverable goods receiving, accent-insensitive customer search and the replenishment sidebar icon.
- No new migrations. Preserve earlier notes, unrelated tickets and private/untracked files.
- User explicitly authorised generating the release and requested completion notification.
- Rebase merge only after green PR CI; tag v3.7.0 and monitor release integration checks and Linux/Windows/macOS Intel/ARM packaging before announcing availability.

## Done when

- Version defaults to 3.7.0 and EN/CA/ES notes describe the merged changes and upgrade precautions.
- Bundled-history tests verify the new version without losing previous notes.
- Relevant local checks pass; PR CI and release workflow gate merge/publication.
- Exact platform/publication outcome and remaining manual verification limits are reported.

## Verification

- Passed `./gradlew spotlessApply`.
- Passed `./gradlew integrationTest --tests com.openbravo.pos.forms.ReleaseNotesTest --tests com.openbravo.pos.inventory.StockSessionRepositoryTest --tests com.openbravo.pos.forms.CustomerSearchIT.derby`, covering bundled translations, receipt persistence/partial posting and accent-insensitive search.
- Passed `./gradlew check verifyTestLaneCoverage fastTest`, including sidebar/workflow coverage and migration checksums.
- Passed `sh scripts/test-launcher.sh` (Darwin/Linux, system/bundled runtime and paths with spaces) and `git diff --check`.
- No production database accessed or migration changed. Full PR CI remains mandatory before merge/tag; platform package jobs and release integration checks remain publication gates.
- Real hardware/scanner/touch, interactive Windows use, remote shop search performance and updater rollback paths were not retested for release preparation.

## Shipped

Prepared 3.7.0 with EN/CA/ES notes and complete bundled-history coverage. This closes preparation; authorised rebase merge/tag/publication follows green CI. Report final package availability to the user and retain the platform/publication evidence on the PR and GitHub Release.
