# Present Retail POS through shop workflows and business value

Captured: 2026-12-03

## Goal

Make the English README explain who Retail POS is for, what it helps a shop do and how to get started, using the product narrative developed for the 3.0.0 release draft.

## Context

- Lead with the shop's needs and current capabilities, then provide download, operator-guide and development entry points.
- Keep the presentation concise and evergreen; do not announce a stable 3.0.0 release or link to untracked editorial drafts.
- Preserve the existing build, configuration, database and maintenance information. Following user feedback, move it into linked development and installation/maintenance guides rather than keeping the reference in the README.
- Explain Openbravo POS heritage and material differences without a commit chronology or unsupported business claims.
- Retain the distinctions around paper loyalty, external card terminals, loaded supporting catalogues and shared-server availability.
- Implement in a clean worktree based on freshly fetched `origin/main`; deliver the README update in the user's original workspace too.

## Done when

- A new visitor can understand the shop workflows and value before reaching technical requirements.
- Downloads, English/Catalan operator guides and source-build instructions are easy to find.
- Feature statements match the merged implementation and avoid presenting planned capabilities as available.
- The README's local links and section anchors resolve, its diff is reviewed, and whitespace checks pass.
- The ticket records the edited files, verification and delivery state.
- Development and operational references retain the commands, paths and caveats moved from the README, with working relative links.
- The English release notes have a clearly identified section on implemented technical improvements, including tests, CI and database migrations, with accurate limitations.

## Decisions

- Use a short product introduction followed by workflow-based capability summaries, a getting-started section and an upstream comparison.
- User follow-up: put contributor build/test/CI/migration/website/release instructions in `docs/development.md`, and installation/configuration/catalogue-import/maintenance instructions in `docs/operations/installation-and-maintenance.md`. Link both from the README.
- Add a technical-foundations section to the English 3.0.0 release draft, explaining engineering improvements and their practical value. Do not equate test-lane membership checks with code coverage or automated Swing checks with physical hardware validation. No exact test counts: the old prose inventory lags the build's current inventory.

## Shipped

- Updated `README.md` with the product promise, six workflow-based capability summaries, release and guide entry points, and a concise Openbravo heritage/compatibility explanation. The presentation is evergreen and does not announce a stable 3.0.0 release.
- Kept build, configuration, migration, import, printer and observability instructions. Replaced missing `catalog-variants.md` links, updated the receiving and terminal-preferences summaries, and retained discount-permission setup guidance.
- Checked claims against the prior release research, operator guides, receiving and loyalty tickets, and `TerminalConfiguration.java`. Preserved explicit boundaries for paper loyalty, external card payments, supporting-catalogue data, customer orders and shared-server operation.
- Reviewed the full README and diff. All relative Markdown destinations are tracked files or a tracked directory, verified with `git ls-files --error-unmatch`; both section anchors match their headings. `git diff --check` passes. No application or website build was needed for this README-only change; no live UI or device verification is claimed.
- Prepared in `docs/product-focused-readme` from freshly fetched `origin/main`, and applied the identical README update to the user's original workspace. `git hash-object` confirms both README copies match. Other local files, including the earlier release drafts and untracked shop configuration/import work, were not included in the task worktree.
- Changes remain local and uncommitted; no pull request or publication has been performed.

## Follow-up delivered: technical documentation and release narrative

- Reduced the workspace README from 385 to 95 lines by moving the reference into `docs/development.md` and `docs/operations/installation-and-maintenance.md`. The README links to both guides, and keeps the product presentation, getting-started links, origin and licence information.
- The development guide covers Java/Gradle setup, build commands, JUnit Jupiter/AssertJ, explicit test lanes, CI, migration policy/checksums, source layout, website/PDF generation, portable packaging and diagnostics. The operations guide retains configuration, upgrades, LAN, catalogue formats/helpers, signed imports and receipt-resource procedures.
- Updated the existing English draft in the user's original workspace at `docs/release-notes-3.0.0-en.md`: new section 15, “A stronger technical foundation”, covers tests, CI, Flyway upgrades, build/runtime, maintainability, targeted hardening, diagnostics and release automation. The editorial section is now section 16. The draft remains an untracked editorial output from the earlier writing task rather than a published stable-release announcement.
- Contrasted technical statements with `build.gradle.kts`, `.github/workflows/build.yml`, `release.yml`, `website.yml`, Dependabot configuration, the checksum script, testing-foundation and targeted-hardening tickets, and the logging reference. No exact test counts were copied from the older inventory document.
- A temporary documentation checker confirmed that all 33 distinct command lines/examples from the previous README remain in the new guides, and checked 45 local links/anchors, fenced blocks and consecutive release-note numbering across the four workspace documents. The task-worktree copy passes its own 43-link check. No incoming `README.md#...` links were found in repository Markdown.
- `git diff --check` and whitespace checks for all new/untracked documentation pass. `git hash-object` confirms identical README and guide copies between the task worktree and original workspace. Java, website, database and device checks were not run because only Markdown changed; the described automation was inspected, not newly certified as passing.
- The earlier README change and these guide files are prepared together in the existing task worktree. The English draft is edited in its original workspace location. Other worktree changes and shop data remain outside this task; no commit, push or publication has been performed.

## Publication handoff

The user subsequently requested website alignment, commit, main integration and stable release publication. The reviewed English release notes are now included in the task worktree as the public Markdown source, with editorial-only material removed. Publication and platform verification are tracked in `tickets/in-progress/3.0.0-launch-documentation.md`.
