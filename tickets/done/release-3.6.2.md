# Prepare Retail POS 3.6.2

Captured: 2026-12-28

Related: `tickets/done/whatsapp-message-emoji.md`, `tickets/done/refund-original-prices.md`

## Goal

Publish patch release 3.6.2 from origin/main with corrected return prices and preserved WhatsApp emojis.

## Context

- Start from freshly fetched origin/main 02a4f9b4. User explicitly requested generation after reviewing the patch scope.
- Returns and exchanges preserve original merchandise line prices and line discounts; standalone discounts and loyalty redemptions are not prorated into merchandise. No historical receipt repair.
- Prefilled WhatsApp links preserve Unicode by bypassing the short-link redirect; no automatic sending or notification marking.
- No new migrations. Preserve published notes and unrelated local files.
- Rebase merge only after green PR CI, then tag v3.6.2 and monitor integration checks, all platform packages and publication.

## Done when

- Version and EN/CA/ES notes identify 3.6.2 and accurately describe both corrections and upgrade precautions.
- Bundled-history and relevant local automated checks pass.
- PR CI is green before rebase merge/tag; platform publication outcome is reported honestly.

## Verification

- Passed `./gradlew spotlessApply`.
- Passed `./gradlew integrationTest --tests com.openbravo.pos.forms.ReleaseNotesTest --tests com.openbravo.pos.forms.CustomerVisitIT.derby`.
- Passed `./gradlew check verifyTestLaneCoverage fastTest`, including WhatsApp link regressions and migration checksums.
- Passed `sh scripts/test-launcher.sh` (Darwin/Linux, system/bundled runtime and paths with spaces) and `git diff --check`.
- No production database accessed, migrations changed or historical receipts modified.
- Full PR CI and release integration/package jobs remain mandatory gates. Real hardware, Windows interactive use, live WhatsApp sending and updater rollback paths were not retested for release preparation.

## Shipped

Prepared 3.6.2 with EN/CA/ES notes and bundled-history coverage. This closes preparation; authorised rebase merge, immutable tag and publication follow only after green CI. Final platform/publication evidence is reported on the PR and GitHub Release.
