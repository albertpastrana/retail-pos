# Publish Retail POS 3.3.0

Captured: 2026-12-20

Related: `tickets/done/release-3.2.0.md`, `tickets/done/macos-app-bundle.md`, `tickets/done/customer-account-settle-visit.md`

## Goal

Publish stable 3.3.0 with equivalent English, Catalan and Spanish release notes,
four portable archives and native macOS DMGs for Apple Silicon and Intel.

## Decisions

- The user requested a new release including the newly merged macOS app work.
  Start from fetched `origin/main` at `89981d91` on `release/3.3.0` in an isolated
  worktree; include only merged changes since v3.2.0.
- Cover account returns, the account ledger and partial collection, atomic visit
  settlement, cash closing, category selection/search, manual batch price overrides
  and discounted returns/report corrections. Keep published historical notes intact.
- V64 links new refunds to their original sale. Existing refunds stay unlinked.
  Follow the settlement ticket's non-rolling cutover: stop all writers, verify
  backup, replace/disable all old clients, migrate once, restart updated tills
  only. Snapshot rollback is allowed only before live V64 writes; afterwards
  recover forward on V64 and reconcile POS/voucher/external-terminal outcomes.
  Do not modify migrations.
- macOS DMGs include Java 21 but are unsigned and not notarized. Document
  Gatekeeper limitations, whole-app replacement updates and external logs/config.
  Keep the existing portable packages available for all four targets.
- Update the bundled version and existing release-note coverage for the four-version
  history, all three translations and a 3.2.0-to-3.3.0 login.
- Use PR review, green automated checks, user review approval and rebase merge
  before pushing the annotated release tag. Manual peripheral testing is not a gate.
- The user reviewed the PR/release summary and explicitly approved "Integra i
  publica": rebase-merge PR #216 once all final checks are green, publish stable
  v3.3.0 with four portable packages and two DMGs, and verify published assets.
- Preserve unrelated original-worktree keys, properties, helper scripts and ticket.

## Done when

- All three release notes describe the same verified scope and upgrade caveats;
  bundled summary/history select 3.3.0 in each language without fallback.
- Local checks, full disposable-database verification and release PR CI pass.
- Native Apple Silicon packaging/probe passes; CI verifies both Mac architectures.
- The approved PR is rebase-merged and v3.3.0 points to the approved main commit.
- Release integration/packaging succeeds; published artifacts and checksums are
  verified, with native/platform/manual limitations recorded honestly.

## Verification

- Initial review: macOS PR #215 final-head application checks and both native
  architecture packaging checks passed. Initial zero-major packaging failure was
  fixed in `89981d91` before integration. No release implementation changes needed.
- `./gradlew spotlessApply` and focused `ReleaseNotesTest` / `ReleaseNotesUiTest`
  passed. The history includes 3.3.0, 3.2.0, 3.1.0 and 3.0.0, with translated
  3.3.0 resources and first-login/restart coverage from last-seen 3.2.0.
- Fresh services: `docker compose -p release330 up -d --wait --wait-timeout 120`,
  then `./gradlew ciCheck visualE2eTest` passed (4m58s), including migration
  checksums, 359-method lane coverage, fast/Derby/MySQL/PostgreSQL and visual E2E.
  `docker compose -p release330 down -v` removed the disposable services.
  No shop database or original-checkout configuration was used.
- The first broad invocation timed out at the shell's 120s limit, with a Robot
  focus failure while the native Finder probe ran concurrently. Repeating the
  complete invocation with a longer limit and no competing launcher passed;
  no application/test workaround was added. macOS AWT accessibility diagnostics
  appeared during the passing run and did not fail checks.
- Inspected actual 3.3.0 rendered notes: Catalan narrow summary, Spanish narrow
  history and English dark summary. Automated coverage exercises all three
  languages, light/dark, resize/scrolling, translated actions and native Robot
  keyboard/focus. Real-app credit/settlement E2E galleries passed, including
  33 settlement captures, seller approval, returns/stock, partial collection,
  voucher excess and drawer cash.
- With Temurin 21.0.9, `MACOS_VERIFY_FINDER=1 bash scripts/package-macos.sh 3.3.0
  arm64` produced `dist/RetailPOS-3.3.0-macos-arm64.dmg` and its SHA256 sidecar.
  The checksum and image integrity passed. Mounted it read-only and reran
  `scripts/verify-macos-app.sh` against the contained app, including the native
  executable and Finder/LaunchServices from a copied path with spaces. Verified
  Java 21, metadata, dependencies, locale resources, external logs and portable
  updater exclusion. Detached the image afterwards.
- Local Intel/Windows/Linux execution, downloaded-app Gatekeeper acceptance,
  signing/notarization, physical peripherals and updater replacement/rollback
  are not claimed. Final CI and published-asset results are recorded below.
- PR #216 review identified missing detail from the settlement ticket's deployment
  and recovery contract. All three notes now explicitly prohibit mixed writers,
  describe the coordinated cutover, limit snapshot rollback to pre-live failures
  and require forward V64 recovery/reconciliation after any live transaction.
- Initial PR application, website and both macOS package checks passed. The push
  workflow's Spotless job failed downloading dependencies with Maven Central HTTP
  429 (not formatting). All final-head workflows passed without dependency changes.
- Both review threads were answered and resolved in `2d978a4c`; focused bundled
  release-note data and three-language UI checks passed after the text corrections.

## Shipped

- PR https://github.com/albertpastrana/retail-pos/pull/216 was rebase-merged after
  explicit user approval, green final-head checks and resolution of both review
  findings. Final head `b6c5063a` passed the push and PR application workflows,
  website validation and both macOS architecture packaging checks:
  https://github.com/albertpastrana/retail-pos/actions/runs/50647997669,
  https://github.com/albertpastrana/retail-pos/actions/runs/50648004280,
  https://github.com/albertpastrana/retail-pos/actions/runs/50648004162 and
  https://github.com/albertpastrana/retail-pos/actions/runs/50648004112.
- Annotated tag v3.3.0 points to approved main commit
  `eefd7a89f0eaae25597bd84b40f642ab8b8358e2`.
- Release integration, all four platform jobs and publication passed:
  https://github.com/albertpastrana/retail-pos/actions/runs/50648533334.
  A Windows Java-cache upload warning did not affect packaging/publication.
- Stable/latest release:
  https://github.com/albertpastrana/retail-pos/releases/tag/v3.3.0.
- Downloaded all twelve published assets: four portable archives, two DMGs and
  six SHA256 files. Every package matches its sidecar and GitHub asset digest.
  Verified archive/ZIP integrity, 3.3.0 manifest/version metadata, Java 21
  bytecode, bundled Java 21.0.13.1 and executable CPU architecture, locale jars,
  database/Flyway/FlatLaf dependencies, V64 resource, licensing, launchers and
  Unix helper permissions. Each application JAR has the complete four-version
  index and exact approved 3.3.0 EN/CA/ES notes (allowing Windows CRLF).
  GitHub's release body matches the approved English source.
- Mounted both published DMGs read-only and inspected their app/version,
  architecture and three final note resources. The published Apple Silicon app
  passed the native executable and Finder/LaunchServices isolated probe with
  its bundled Java 21.0.13.1, external logging, dependencies/translations and
  portable-update exclusion. Both disk images were detached afterwards.
- Windows, Linux and Intel macOS passed native CI builds and artifact inspection;
  no local interactive launch on those targets is claimed. Gatekeeper acceptance,
  signing/notarization, physical peripherals and updater replacement/rollback
  remain unverified. Local automated rendered/real-app UI evidence is described
  above; the packaged-app probe does not run cashier/database flows.
- Key paths: `build.gradle.kts`, `docs/release-notes-3.3.0-{en,ca,es}.md` and the
  two release-note test classes. Original-checkout private/configuration/helper
  files and shop databases were not changed. Disposable services are removed.
