# Publish Retail POS 3.2.0 in three languages

Captured: 2026-12-12

Related: `tickets/done/in-app-release-notes.md`, `tickets/done/release-3.1.0.md`

## Goal

Publish a stable 3.2.0 release with useful, equivalent English, Catalan and Spanish
notes that staff can read in their application language after updating and from
the offline release history.

## Decisions

- Start from fetched `origin/main` at 8801b4dd in an isolated worktree. Only
  merged changes since v3.1.0 belong in this release; original-worktree credit
  changes, catalogue data, configuration, keys and draft notes are excluded.
- Use 3.2.0 for the new operator-facing capabilities. Cover unified product
  search, visible prices/PVP, stable model identity, model-level and tax-inclusive
  sales reporting, shared date selection, genuine pending-change prompts and
  offline localized release notes.
- Highlight the intentional scanner integration change: embedded-amount formats
  are opt-in per terminal, with registered full product/alias and fallback codes
  taking precedence. Include the two documented configuration keys.
- Add three parallel Markdown sources for 3.2.0 and preserve published historical
  notes. The existing build bundles all three automatically. Keep GitHub's release
  body in English, with all three languages embedded in every portable package.
- No schema migration is added since 3.1.0. Recommend a pre-update shop backup;
  restoring it with the previous application is the rollback path when required.
  Restoration removes transactions recorded since the backup from the restored
  database. Stop all terminals and other database writers before preserving the
  current database, and keep them stopped through restoration. Reconcile
  post-update transactions from that preserved copy when needed.
- Follow the PR, green CI, review, rebase merge and annotated-tag release flow.
  Verify all four published archives and checksums, and smoke-test the native
  Apple Silicon package. Record target-platform/manual limitations explicitly.
- Existing feature tickets with outstanding physical-device or manual acceptance
  remain in their current status; publication does not close them.
- The user explicitly approved stable 3.2.0 publication, three-language notes,
  PR/review/green-check/rebase integration and all four platform packages.

## Done when

- The three notes explain the same verified release scope in natural language,
  including scanner configuration and update guidance.
- The application displays 3.2.0 notes and summary in English, Catalan and Spanish
  without fallback, while historical notes retain per-version fallback.
- Local checks and final-head PR CI pass, including the localized graphical flow.
- The approved PR is rebase-merged; v3.2.0 points to the approved main commit.
- Release integration and four platform packaging jobs pass; the stable release
  contains four archives and SHA256 files with correct version, runtime and all
  three 3.2.0 note resources.
- Verification evidence and remaining manual/platform limitations are recorded.

## Verification

- `./gradlew spotlessApply` and the ten targeted `ReleaseNotes*` tests pass.
  Tests require all three actual 3.2.0 resources and their translated lead lines,
  retain historical fallback, select the running version by default, and exercise
  a 3.1.0-to-3.2.0 first login without repeating the dialog on restart.
- `docker compose -p release320 up -d --wait --wait-timeout 120` followed by
  `./gradlew ciCheck` passed: formatting, migration checksums, 342-method lane
  assignment and the full fast/Derby/MySQL/PostgreSQL suite. The services were
  fresh and disposable; `docker compose -p release320 down -v` removed them.
- Inspected generated 3.2.0 summary/history screenshots in English, Catalan and
  Spanish, light/dark themes and narrow viewports. Native Robot input verifies
  keyboard/focus; touch-target and scrolling assertions pass. No physical scanner,
  printer or touchscreen certification is claimed by this release-content change.
- The release-preparation PR changed no production Java, database migration or
  packaging implementation.
- CodeRabbit follow-up: describe overview totals as recorded payments, including
  customer account sales, and make the rollback caveat explicit in all three
  languages. A further clarification requires stopping all terminals and other
  database writers during preservation/restoration. The payment aggregate was
  checked against SalesSummaryRepository; all three review threads are resolved.
- Final-head PR build and website validation passed. Maven Central HTTP 429
  responses caused dependency-download failures in initial external-database
  jobs; their reruns passed without application changes. Final build runs:
  https://github.com/albertpastrana/retail-pos/actions/runs/49000214620 and
  https://github.com/albertpastrana/retail-pos/actions/runs/49000209748.
- Downloaded all four published archives and their SHA256 files. Checksums match
  both the companion files and GitHub asset digests. Verified archive integrity
  (including Windows ZIP CRCs), filenames/layout, 3.2.0 version/manifest metadata,
  Java 21 bytecode, bundled Java 21.0.13.1, runtime executable architectures,
  database/Flyway/FlatLaf dependencies, licensing and Unix launcher/helper modes.
- Every published application JAR contains the 3.2.0 English, Catalan and Spanish
  Markdown files and the complete three-version index. Note text matches the
  approved source, allowing Windows CRLF line endings. The published GitHub body
  matches the English source; 3.2.0 is stable and is the latest release.
- Extracted the published Apple Silicon package and used its own Java runtime to
  open the actual summary and history in each language. Verified translated
  content/actions, default 3.2.0 selection, persisted last-seen version, no repeat
  on the next entry, historical English fallback and returning to translated
  3.2.0 notes. Inspected screenshots of the packaged UI. StartPOS, all three JDBC
  drivers, Flyway and FlatLaf load; a child Java process starts successfully,
  exercising the packaged jspawnhelper permissions. Only isolated local test
  configuration was written; this smoke test does not connect to a shop database.
- Linux, Windows and Intel macOS packages passed native CI builds and archive
  inspection but were not interactively launched on physical target systems.
  Physical peripherals, updater replacement/rollback and outstanding feature
  acceptance gaps were not re-certified by this release-content work.

## Shipped

- Release PR https://github.com/albertpastrana/retail-pos/pull/203 was
  rebase-merged after green checks and resolved CodeRabbit findings.
- Annotated tag v3.2.0 points to approved main commit
  670d5047e13ac84ab79b8e94181a6e19033fec3d.
- Release integration, all four platform packages and publication passed:
  https://github.com/albertpastrana/retail-pos/actions/runs/49000924048.
- Stable release: https://github.com/albertpastrana/retail-pos/releases/tag/v3.2.0.
- All four archives contain the three-language 3.2.0 notes. They are selected by
  the application locale in the first-entry summary and Menu > What's new.
- Key paths: build.gradle.kts, docs/release-notes-3.2.0-{en,ca,es}.md and the two
  release-note test classes. Original-worktree changes and shop databases remain
  untouched; disposable local verification containers have been removed.
