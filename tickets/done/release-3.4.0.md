# Prepare Retail POS 3.4.0

Captured: 2026-12-22

Related: `tickets/done/customer-list-from-sales.md`, `tickets/done/release-3.3.0.md`

## Goal

Prepare stable Retail POS 3.4.0 with translated release notes and verified
bundled version history, based on changes merged after v3.3.0.

## Context

The changes since v3.3.0 add customer-list access for sales roles, preserve
customized Employee role permissions through migration V65, and improve release
history/menu access. This adds operator-facing capability, so use a minor
version (3.4.0), not a 3.3.x patch. Preserve published release notes and the
original worktree's unrelated local files. Preparing the release does not
authorize publishing a tag or GitHub Release.

## Done when

- The application version is 3.4.0 and complete English, Catalan and Spanish
  release notes describe the verified changes and V65 upgrade.
- Bundled release history and relevant tests select the new version correctly.
- Required automated checks pass and any unverified packaging/platform checks
  are recorded.
- No release tag or public release is created without explicit approval.

## Verification

- `./gradlew spotlessApply` passed.
- `./gradlew integrationTest --tests com.openbravo.pos.forms.ReleaseNotesTest`
  passed.
- Updated the history UI test so a scrollbar is required when the rendered
  notes overflow, while short notes do not need an unnecessary scrollbar.
  `./gradlew derbyTest --tests com.openbravo.pos.forms.ReleaseNotesUiTest`
  passed.
- `docker compose up -d --wait --wait-timeout 120`, `./gradlew ciCheck` and
  `docker compose down -v` passed. This includes migration checksum, Derby,
  MySQL, PostgreSQL and fast lanes. macOS AWT accessibility diagnostics appeared
  during the passing run and did not fail checks.
- Platform release packaging has not been run; it is performed by the release
  workflow after an approved version tag.

## Shipped

Set the application version to 3.4.0, added English/Catalan/Spanish release
notes and updated bundled-history checks. Kept public publication pending
explicit approval. Main paths: `build.gradle.kts`, `docs/release-notes-3.4.0-*`
and the release-note integration tests.
