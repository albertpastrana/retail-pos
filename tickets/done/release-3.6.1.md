# Prepare Retail POS 3.6.1

Captured: 2026-12-27

Related: `tickets/done/release-3.6.0.md`, `tickets/done/replenishment-layout-recursion.md`

## Goal

Publish a corrected 3.6.1 release from origin/main after the user tested the replenishment fix locally.

## Context

- Start from freshly fetched origin/main at 6bbc7018. PR #237 fixes native Swing viewport recursion and passed all CI lanes.
- User confirmed local testing and explicitly requested a new release. Publish through a green PR and rebase merge before creating v3.6.1.
- Keep v3.6.0 immutable. Its release failed because no hosted macOS ARM runner acquired the job; no GitHub Release was published. Do not retry that defective version.
- Include the 3.6.0 feature summary and upgrade precautions for users upgrading directly from the latest published 3.5.0. No new migrations beyond V66/V67.
- Preserve unrelated untracked files, existing release notes and other tickets.

## Done when

- Version defaults to 3.6.1 and EN/CA/ES notes describe the fix, included features and upgrade precautions.
- Bundled-history tests verify the new release and preserve previous versions.
- Local release checks pass and PR CI is green before rebase merge/tag.
- Report platform packaging/publication outcome without claiming untested hardware or updater behaviour.

## Verification

- User confirmed testing the correction locally after PR #237 was rebase-merged.
- Passed `./gradlew spotlessApply`.
- Passed `./gradlew integrationTest --tests com.openbravo.pos.forms.ReleaseNotesTest --tests com.openbravo.pos.forms.ReplenishmentStatusViewportTest`.
- Passed `./gradlew check verifyTestLaneCoverage fastTest`, including migration checksums.
- Passed `sh scripts/test-launcher.sh` (Darwin/Linux, bundled/system runtime and paths with spaces) and `git diff --check`.
- No migrations changed or production database accessed. Full PR CI and release integration/package jobs remain mandatory publication gates.
- Real hardware, Windows interactive use and updater rollback paths were not retested. Platform artifacts are not claimed verified until the tag workflow finishes.

## Shipped

Release preparation sets 3.6.1, adds EN/CA/ES notes with the corrected workflow and direct-from-3.5.0 upgrade precautions, and tests bundled history. This closes preparation; authorised rebase merge/tag/publication follows only after green CI, with final results available on the PR and GitHub Release.
