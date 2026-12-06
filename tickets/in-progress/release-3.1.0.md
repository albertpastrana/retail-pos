# Publish Retail POS 3.1.0

Captured: 2026-12-06

## Goal

Publish a stable 3.1.0 release with English notes explaining the value of the
changes since 3.0.0 for shop teams, rather than listing commits.

## Decisions

- The user approved the proposed 3.1.0 scope, notes and publication process.
- Start from fetched origin/main at f6154e43 in an isolated worktree; the
  original worktree contains unrelated documentation, configuration, catalogue
  data, keys and tickets, none of which belong to this release change.
- Update the default build version and add docs/release-notes-3.1.0-en.md.
- Publish through a PR, green checks and rebase merge before pushing v3.1.0.
- The tag workflow verifies integration and packages Windows x86_64, Linux
  x86_64, macOS x86_64 and macOS arm64 with Java 21 and SHA256 checksums.
- Existing manual acceptance gaps for the category picker, on-demand cash
  sessions and seller spacing remain recorded in their own tickets. Automated
  checks and package inspection do not establish hands-on verification of those
  flows, physical printing or every target platform. Do not mark those tickets
  complete as part of publication.
- The included V63 category-order migration is already committed and must stay
  unchanged. Only disposable test databases are used for release verification.
  Shop upgrades require a pre-upgrade backup; restoring that backup with the
  previous application is the rollback path.

## Done when

- Release notes match the approved English, outcome-oriented narrative.
- Local ciCheck and remote PR checks pass.
- The release PR is rebase-merged and v3.1.0 points to the approved main commit.
- Release integration and all platform packaging jobs pass.
- The published release contains the approved notes, four archives and their
  checksums, and archive integrity/version/runtime contents are verified.
- Verification results and platform/manual limitations are recorded.

## Verification

- `docker compose up -d --wait` and `./gradlew ciCheck` passed on the release
  worktree, including formatting, migration checksums, test-lane assignment,
  fast tests, Derby and MySQL/PostgreSQL integration tests.
- `docker compose down -v` completed; no test containers remain running.
- `git diff --check` passed. Only the default build version, release notes and
  this ticket are included. No Java, migrations or packaging code was changed.
- Historical manual acceptance limitations listed above remain applicable.
  Publication, archive checks and a native packaged-runtime smoke test follow
  after the PR and tag workflow.
- PR #188 passed all application and website-build checks. CodeRabbit completed
  review and identified one wording correction: the brand confirmation previews
  counts of affected records, not individual records. Verified BrandsPanel's
  confirmation and clarified that sentence without changing the release scope.
