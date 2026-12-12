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
- No production Java, database migration or packaging implementation changed.
  Native published-package checks and remote review/CI are still pending.
- CodeRabbit follow-up: describe overview totals as recorded payments, including
  customer account sales, and make the rollback caveat explicit in all three
  languages. The payment aggregate was checked against SalesSummaryRepository.
