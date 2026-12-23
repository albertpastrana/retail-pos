# Prepare Retail POS 3.5.0

Captured: 2026-12-23

Related: `tickets/done/release-3.4.0.md`, `tickets/done/customer-whatsapp-link.md`, `tickets/done/duplicate-product.md`

## Goal

Prepare stable Retail POS 3.5.0 with translated release notes and verified bundled version history, based on changes merged after v3.4.0.

## Context

Changes since v3.4.0 add WhatsApp contact links from customer details and replenishment requests, and editable product duplication with barcode/reference decoupling and safer attribute handling. These are operator-facing improvements, so use minor version 3.5.0. Preserve published release notes and unrelated local files. Preparing this release does not authorize publishing a tag or GitHub Release.

## Done when

- The application version is 3.5.0 and complete English, Catalan and Spanish release notes describe the verified changes.
- Bundled release history and relevant tests select the new version correctly.
- Relevant automated checks pass and any unverified packaging/platform checks are recorded.
- No release tag or public release is created without explicit approval.

## Verification

- `./gradlew spotlessApply` passed.
- `./gradlew integrationTest --tests com.openbravo.pos.forms.ReleaseNotesTest` passed.
- Release notes bundle generation selected 3.5.0. Full PR checks remain the delivery gate; platform packages are deferred until an approved version tag.

## Shipped

Set the application version to 3.5.0, added English/Catalan/Spanish release notes and updated bundled-history assertions. No release tag or public release was created. Main paths: `build.gradle.kts`, `docs/release-notes-3.5.0-*` and `ReleaseNotesTest`.
