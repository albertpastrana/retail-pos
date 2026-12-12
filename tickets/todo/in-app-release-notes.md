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

