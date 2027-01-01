# Dialog emphasis preview

Status: implementation verified; production integration authorised by the user.

Captured: 2027-01-01

## Goal

Make modal dialogs visibly distinct by automatically dimming their visible Swing
owners, preserving existing dialog behavior and native decorations.

## Context

- Experimental work explicitly requested alongside existing in-progress work.
- Keep existing Swing dialogs, native window decorations, actions, and modality.
- Theme-only configuration cannot dim a modal dialog's owner. Try one shared
  lifecycle hook rather than modifying individual dialog call sites.
- Keep existing glass panes intact. Handle reused and nested dialogs.
- Expose the scrim through shared light/dark design tokens.
- Provide a standalone, database-free interactive preview and rendered evidence.
- The user first requested an uncommitted visual experiment, then authorised
  committing, opening a pull request, waiting for green checks, and rebase-merging
  to `main`.
- All pull-request checks must be green before integration.

## Done when

- A local preview compares dimming on/off, light/dark, and nested dialogs.
- Automated checks cover modal/nonmodal windows, hide/reopen/dispose, nesting,
  owner resize, and preservation of existing glass panes and keyboard defaults.
- Focused automated verification demonstrates the expected behavior.
- Verification, known limitations, and the delivery gate are recorded.

## Implementation

Branch: `experiment/dialog-emphasis`, based on `origin/main` at `5f1cb025`.
The original worktree and its unrelated files remain untouched.

- `ModalDialogEmphasis` observes modal-window visibility centrally. It dims
  visible Swing owners through their layered panes, leaving their glass panes,
  focus handling, input bindings, and native decorations intact.
- `RetailPOSTheme.registerDefaultsSource()` installs the shared hook.
- Replenishment's share/export and supplier forms previously painted a local
  glass-pane scrim. Their shared opening helper now relies on global dimming,
  avoiding duplicate overlays and preserving existing glass panes.
- Shared `modal-scrim` token: approximately 32% warm ink in light mode and 45%
  black in dark mode. No custom shadow or blur was added.
- `./gradlew previewDialogs --args='ca'` opens a database-free sample sale
  with real confirmation, password, file chooser, and nested-dialog examples.
  Close the initial confirmation to change dimming or theme. Use `en`/`es`
  instead of `ca` for other preview languages; optional second argument `dark`.
- Rendered before/after evidence: `build/dialog-emphasis-preview/`. These are
  live Swing root-pane renders composited without capturing the desktop;
  native title bars and OS shadows are deliberately not represented.

## Shipped

Implemented shared modal-owner dimming, light/dark tokens, a database-free
comparison preview, five focused regression tests, and CI screenshot artifacts.
Replenishment no longer applies its own duplicate scrim. Integration uses a
pull request and rebase merge only after green GitHub checks; delivery status
and CI results are recorded on the pull request.

## Verification

- `./gradlew spotlessApply fastTest --tests 'com.openbravo.pos.theme.ModalDialogEmphasisTest' verifyTestLaneCoverage`
  passed: four tests including both themes, EN/ES/CA, 100%/150% scale,
  translated confirmation actions, safe Enter default, Escape cleanup,
  nested and reused modals, modeless windows, owner resizing, and preservation
  of existing glass panes.
- `./gradlew derbyTest --tests 'com.openbravo.data.gui.CancelActionUiTest' --tests 'com.openbravo.pos.inventory.CategoryPickerDialogTest' --tests 'com.openbravo.data.user.PendingChangesDialogTest' verifyTestLaneCoverage spotlessCheck`
  passed: eight existing regression tests, including action order, keyboard
  defaults, focus traversal, translated labels, and resizing.
- `git diff --check` passed.
- Standalone launch initially exposed a missing locale-directory classpath
  entry (not visible in integration tests); corrected the preview task to
  include `locales`.
- `./gradlew spotlessApply derbyTest --tests 'com.openbravo.pos.theme.ModalDialogEmphasisTest' --tests 'com.openbravo.pos.forms.ReleaseNotesUiTest'`
  passed after the replenishment adjustment: five new tests and four existing
  release-notes UI tests.
- `sh scripts/test-launcher.sh` passed for Darwin/Linux, bundled/system runtimes,
  and paths containing spaces.
- The first broad `ciCheck` run failed the existing release-notes Robot test
  waiting for Shift+Tab focus. The complete release-notes class passed on the
  immediate focused rerun without changing that test or its production code.
  macOS AWT also emitted native accessibility peer warnings. A final full run
  and GitHub's Linux/Xvfb checks are required before merging.
- No real database, cashier hardware, Windows/Linux desktop, or physical
  keyboard/touch verification was performed locally.

## Limitations

- The shared hook dims visible Swing owners, not unrelated application windows
  also blocked by application-wide modality.
- Native OS dialogs, native title bars, and visible custom glass-pane content
  are outside the scrim. Native OS shadow appearance remains platform-dependent.
- The approved opacity matches the preview; broader window-dimming scope is
  outside this change.
