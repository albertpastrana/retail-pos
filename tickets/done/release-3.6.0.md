# Prepare Retail POS 3.6.0

Captured: 2026-12-27

Related: `tickets/done/release-3.5.0.md`, `tickets/done/customer-account-in-customers-screen.md`, `tickets/done/customer-order-to-ticket.md`, `tickets/done/receipt-whatsapp-notifications.md`

## Goal

Prepare Retail POS 3.6.0 from all changes merged into origin/main since v3.5.0, with translated release notes and verified bundled history.

## Context

- Start from freshly fetched origin/main at 9308b89b on release/3.6.0.
- New operator-facing account, pickup and notification workflows warrant a minor release.
- Document existing V66/V67 migrations, database backup, coordinated till updates and pickup rollback constraints. Do not modify migrations.
- Preserve published notes, existing in-progress tickets and unrelated untracked files.
- Open a PR and wait for green checks and user approval before rebase merge and publication. A version tag triggers integration checks and platform packaging before GitHub Release publication.

## Done when

- The application defaults to 3.6.0 and complete English, Catalan and Spanish release notes cover the merged changes and upgrade precautions.
- Automated bundled-history tests select 3.6.0 in all three languages and preserve earlier history.
- Relevant local checks pass and PR CI/platform verification status is recorded honestly.
- No tag or public release is created before approval.

## Verification

- Passed `./gradlew spotlessApply`.
- Passed `./gradlew integrationTest --tests com.openbravo.pos.forms.ReleaseNotesTest`, covering translated 3.6.0 notes and all earlier bundled versions.
- Passed `./gradlew check verifyTestLaneCoverage fastTest`, including migration checksums.
- Passed `sh scripts/test-launcher.sh` for simulated Darwin/Linux, bundled/system runtime and paths with spaces.
- `./gradlew derbyTest --tests com.openbravo.pos.forms.ReleaseNotesUiTest`: three tests passed; the keyboard-focus test failed at line 193 on native macOS. Earlier tickets document this same local failure; the Linux display-backed PR lane remains the delivery gate. No test was weakened.
- No migration source changed, no database service was started and no production database was accessed.
- Full branch and PR CI passed for 71f1ed06: spotless, fast-tests, check, derby-tests and external-database-tests (runs 52156246615 and 52156266838). Website build also passed (52156266911). The Linux display-backed Derby lane passed, including release-notes UI coverage.
- Native platform packages, real printer/scanner/touch use, external WhatsApp delivery and updater rollback paths are not verified by this preparation; release packaging runs only after an approved tag.

## Shipped

Prepared 3.6.0 in PR #242: application version, complete EN/CA/ES notes with upgrade precautions, and bundled-history assertions. No release tag or public release created. Rebase merge and publication await user approval. This ticket closes preparation only; final documentation-only commit must also pass PR checks before merge.
