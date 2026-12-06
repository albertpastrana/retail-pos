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
  Publication, archive checks and a native packaged-runtime smoke test are
  recorded below.
- PR #188 passed all application and website-build checks. CodeRabbit completed
  review and identified one wording correction: the brand confirmation previews
  counts of affected records, not individual records. Verified BrandsPanel's
  confirmation and clarified that sentence without changing the release scope.

## Shipped

- PR https://github.com/albertpastrana/retail-pos/pull/188 was rebase-merged after
  green checks. Annotated tag v3.1.0 points to main commit
  923689f45ec8284557fd83a5f7924c33e43c73aa.
- Final-head PR build passed:
  https://github.com/albertpastrana/retail-pos/actions/runs/47688364369
  The concurrent push build initially failed the previously observed
  ReplenishmentModesLayoutTest selected-row visibility assertion. Its failed
  lane passed on rerun without code changes:
  https://github.com/albertpastrana/retail-pos/actions/runs/47688359842
- CodeRabbit's single wording finding was addressed; the follow-up check was
  neutral because the included hourly review allowance had been consumed.
- Release integration, all four platform packages and publication passed:
  https://github.com/albertpastrana/retail-pos/actions/runs/47689066795
- Published stable release, also confirmed as the latest release:
  https://github.com/albertpastrana/retail-pos/releases/tag/v3.1.0
- Downloaded all four published archives and their SHA256 files. Verified each
  checksum and recorded filename, archive layout, 3.1.0 metadata, Java 21
  bytecode/runtime, database drivers/Flyway/FlatLaf, licensing, EN/ES/CA bundles,
  V63 migration, executable permissions on Unix launchers/updater/java/helper,
  and the intended runtime executable architecture. Windows ZIP CRCs passed.
- Extracted the published macOS arm64 archive into a temporary directory. Its
  bundled Temurin 21.0.13.1 runtime loaded StartPOS, Flyway, the three database
  drivers and FlatLaf, then successfully launched a child Java process using
  ProcessBuilder, exercising the packaged jspawnhelper permissions.
- Linux, Windows and Intel macOS packages were built on their native CI runners
  and inspected, but were not interactively launched on physical target systems.
  No new full-POS keyboard/scanner/printer walkthrough, updater replacement or
  rollback test was performed for this version-only/documentation change. The
  pre-existing manual acceptance gaps in the related feature tickets remain open.
- Key paths: build.gradle.kts and docs/release-notes-3.1.0-en.md. The original
  worktree and all shop databases remain untouched.
