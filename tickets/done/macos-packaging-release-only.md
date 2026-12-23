# Keep automatic macOS packaging in releases

Captured: 2026-12-24

Related: `tickets/done/customer-whatsapp-link.md`

## Goal

Pull requests run the normal code/database checks without requesting macOS packaging runners.

## Context

- User approved moving automatic macOS packaging to releases after repeated hosted ARM runner acquisition failures.
- `release.yml` already packages Intel and ARM macOS applications for `v*` tags, after integration checks, before publishing.
- Remove the pull-request trigger from `macos-package.yml`; keep its explicit manual diagnostic dispatch. Do not add a duplicate tag-triggered package workflow.
- Leave `build.yml`, release checks, architectures, packaging scripts and publishing behaviour unchanged. Do not create a release or tag as verification.

## Done when

- The standalone macOS packaging workflow has no automatic PR/push trigger; manual dispatch remains possible.
- Tagged releases still build/verify both macOS architectures and gate publication on packaging.
- Workflow syntax and trigger/matrix/dependency assertions pass; normal PR CI validates the new head before the authorised rebase merge.

## Shipped

- Removed only `pull_request` and its path filter from `.github/workflows/macos-package.yml`; explanatory comments point to release packaging. Explicit `workflow_dispatch` remains available; no automatic standalone packaging trigger remains.
- `release.yml` and `build.yml` are byte-for-byte unchanged relative to `origin/main`: `v*` releases still run integration, build both macOS architectures and publish only after packaging succeeds.
- PASS: Ruby/Psych parsed both YAML files and asserted manual-only standalone triggering, `v*` release triggering, both macOS architectures and integration/publish dependencies.
- PASS: `./gradlew verifyTestLaneCoverage spotlessCheck`; `git diff --check`; unchanged-build/release-workflow diff check.
- No tag, release, packaging run or CI bypass was created for verification. Full remote code/database checks must pass on the new PR head before the already-authorised rebase merge.
