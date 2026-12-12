# Show release notes inside the application

Captured: 2026-12-12

Related: `tickets/done/release-3.1.0.md`

## Goal

Shop staff can read what changed in their version without leaving the till or
opening GitHub. After an update, the first person to log in on each terminal sees a
short "What's new" dialog once, and the full notes for every version stay
available from the menu, offline and in the user's language.

## Context

Design canvas: https://claude.ai/artifact/62A1EA7ruBRT4onkxagna5 (screen 1: after
update, screen 2: Menu › What's new).

Observed before implementation:

- Release notes are Markdown files under `docs/`: `release-notes-3.0.0-ca.md`,
  `release-notes-3.0.0-en.md`, `release-notes-3.1.0-en.md`. 3.1.0 has no Catalan or
  Spanish version.
- `.github/workflows/release.yml` uses `docs/release-notes-<version>-en.md` as the
  GitHub release body, and `website.yml` publishes the English notes. The
  application itself never shows them.
- The running version comes from `resources/version.properties`
  (`AppLocal.APP_VERSION`), filled by the Gradle build.
- `UpdateChecker.showUpdate` shows a plain `JOptionPane` with the version numbers
  only; the remote case sends the user to the GitHub release page.

Decisions:

- Show the notes only once the new version is installed and running, not in the
  update notice. Many staff never see the update notice (someone else installs
  the update, or it is installed from a local package), but everyone logs in to
  the new version. `UpdateChecker`'s dialog stays as it is.
- The notes are packaged inside the application as resources, one file per version
  and language. No network access is needed to read them.
- Language follows the application locale. If a version has no file in that
  language, show the English one. English is required for every release.
- Store the last version whose notes were shown in the terminal's configuration
  (for example `whatsnew.lastSeenVersion`). On startup, after login, if the running
  version is newer than that value or the value is missing, show the dialog once
  and then record the running version. A downgrade shows nothing.
- The dialog never opens over the login screen or in the middle of a sale.
- The dialog shows the version, the previous version, the short lead line and the
  section headings with their first sentence. "Got it" closes it; "See all" opens
  the full view. Both are keyboard-reachable and at least 48px high.
- The full view lists the bundled versions, newest first, and shows the selected
  version's complete notes, including any backup warning. It is reachable from the
  main menu by every role, without a new permission.
- The notes stay readable at supported window sizes and display scales; long notes
  scroll inside the view.
- How Markdown becomes something Swing can show (build-time conversion to HTML, or
  a small renderer for the subset the notes use) is an implementation choice.
  Record it here when made. Do not add a runtime dependency only for this.
- Writing the missing Catalan and Spanish notes for 3.1.0 is content work, not
  part of this ticket. The English fallback covers it.

## Implementation decisions

- Bundle the existing `docs/release-notes-<version>-<language>.md` sources and a
  generated index during `processResources`. Validate English notes for the
  running version and every bundled version before packaging.
- Use a small, escaped Markdown-subset renderer (headings, paragraphs, emphasis,
  lists, tables and link text), with no runtime dependency or external content.
- Keep `whatsnew.lastSeenVersion` in the terminal's local bootstrap configuration,
  alongside its terminal identity. This is installation state, independent of
  database and update-check settings; it requires no schema migration.
- Present the modal summary after the authenticated workspace is attached but
  before activating its first task, so a resumed sale cannot be interrupted.
- The design canvas was not readable through the available fetch tool; follow
  the ticket's specified content and shared Swing design tokens.
- Correction to the initial observation: `origin/main` contains only the English
  3.0.0 and 3.1.0 notes. The Catalan 3.0.0 file in the original worktree is an
  untracked editorial draft, not release content. Both bundled versions therefore
  currently fall back to English in Catalan and Spanish. Future committed
  translations are automatically bundled without code changes.

## Done when

- Updating a terminal from 3.0.0 to the new version shows the "What's new" dialog
  once after the first login; restarting the application does not show it again.
- The dialog also appears when the update was installed without the update notice
  (manual install or update check disabled with `update.check=false`).
- A second terminal on the same database shows it once on its own first login.
- Menu › What's new opens the full notes for every bundled version, with no network
  connection.
- With the application in Catalan, Spanish and English, the dialog and the view use
  that language's notes when they exist and the English notes otherwise; all new
  labels are translated.
- The dialog and the view work with keyboard and touch, keep focus visible and
  remain readable when the window is resized.
- A release without an English notes file fails the build instead of shipping
  without notes.

## Shipped

- `ReleaseNotes` loads the bundled history, selects each version's translation or
  English fallback, builds the short summary and renders the documented Markdown
  subset without remote content or a new dependency.
- `ReleaseNotesDialog` runs after authentication and before first-task activation.
  Enter dismisses the default "Got it" action, Tab reaches "See all", and Esc
  closes either dialog. The local seen-version marker survives bootstrap saves
  and does not advance on downgrade.
- `JPanelReleaseNotes` provides the full, scrollable history from Menu > What's
  new for every role and from the summary. Labels use English, Spanish and Catalan
  resources; colours come from the shared light/dark theme tokens.
- `bundleReleaseNotes` validates English content and packages the Markdown files
  and index. `docs/development.md` documents the release-content contract.
- Dialog dimensions are initial reading viewports, capped to the available
  screen; layout managers and internal scroll panes handle resizing. Action
  controls have content-derived widths and at least 48px preferred height.

## Verification

PR #202 review follow-up: resource-backed tests derive the expected language from bundled
translation availability. Fixed English-content assertions run only for English
notes or explicitly English login scenarios; injected multilingual fixtures keep
the per-version fallback checks independent of future content additions.
The ten release-note tests also passed with a temporary bundled Catalan 3.1.0
fixture; the fixture was removed before committing and the clean English-only
bundle was rechecked.

Verified on 2026-12-12:

- `./gradlew spotlessApply` and `./gradlew check fastTest` passed.
- `./gradlew verifyTestLaneCoverage` passed with 342 assigned test methods.
- Six `ReleaseNotesTest` cases cover bundled history, translation selection,
  English fallback, upgrade/repeat/downgrade comparison, independent terminal
  bootstrap state, full content and permission-free access.
- Four `ReleaseNotesUiTest` cases passed in the graphical lane. Real startup and
  login against a disposable Derby shop database show the notes after login,
  before activating sales, with `update.check=false`; restarting the same
  terminal shows nothing, and a second terminal on that database shows its own
  dialog. The existing-terminal fixture includes legacy terminal state.
- Menu navigation was exercised with Seller, Manager, Administrator and custom
  roles in both workspaces. "See all" opens the full history. Native Robot
  keystrokes verified initial focus, Shift+Tab, Space, Enter and Escape.
- Summary and full history were rendered and resized in English, Spanish and
  Catalan, light and dark themes, down to 560px-wide reading views. Assertions
  check translated labels, touch-target height, readable button widths, vertical
  scrolling and absence of horizontal scrolling. Generated screenshots under
  `build/release-notes-ui/` were inspected. Physical touchscreen operation was not
  manually exercised.
- UI checks also passed with FlatLaf scale overrides of 150% and 200%.
- `./gradlew processResources -PappVersion=99.99.99` failed as expected with
  `Missing English release notes for 99.99.99`.
- No production database or hardware was used. Full external-database and
  packaging checks were not run locally; pull-request CI remains the integration
  gate. macOS emitted non-failing AWT accessibility diagnostics while disposing
  test windows.
