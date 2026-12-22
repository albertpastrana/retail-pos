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
original worktree's unrelated local files. Preparation alone did not authorize
publication; on 2026-12-22 the user explicitly approved public release after PR
checks, then tag and release publication completed.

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
- After explicit approval, pushed annotated tag `v3.4.0` to commit
  `f0a20393c2cd670c3eb31f225015856a7d9fe953`. Release workflow run
  https://github.com/albertpastrana/retail-pos/actions/runs/51025889692 passed
  integration and all Linux, Windows, Intel macOS and Apple Silicon macOS
  packaging jobs, then published the release.
- Downloaded all six packages and six SHA256 sidecars. Every checksum passed;
  Linux/macOS portable archives, the Windows ZIP and both DMG images passed
  integrity checks. No interactive Windows/Linux package launch is claimed.

## Shipped

Published stable 3.4.0 with customer-list access for sales roles and V65
permission migration. PR https://github.com/albertpastrana/retail-pos/pull/219
was rebase-merged; the annotated tag and downloadable packages are at
https://github.com/albertpastrana/retail-pos/releases/tag/v3.4.0. Main paths:
`build.gradle.kts`, `docs/release-notes-3.4.0-*` and the release-note tests.
