# Rename ticket management navigation

Captured: 2027-01-01

## Goal

Name the existing sales editing screen for its full ticket-management purpose.

## Context

The user chose the exact Catalan label “Gestió de tickets”. Apply it to the
sidebar and welcome shortcut, with equivalent English and Spanish wording.
Update the shortcut hint to cover consultation, editing, returns and printing.
Keep routes, permissions and screen behaviour unchanged.
Work in an isolated worktree; existing in-progress tickets and unrelated files
in the original worktree belong to other work and are not part of this task.
The user authorised opening a PR and rebase-merging after green checks.

## Done when

- Both navigation labels agree in Catalan, Spanish and English.
- Each hint describes more than editing.
- Automated resource and relevant UI checks pass.

## Shipped

- Updated the three `locales/pos_messages*.properties` bundles: sidebar,
  welcome shortcut and shortcut hint. Existing routes and permissions remain.
- Added three-language navigation-label regression coverage to
  `WorkflowCatalogueTest`.
- Passed `spotlessApply`, targeted `fastTest` for `WorkflowCatalogueTest`,
  `InitialScreenLayoutTest` and `RolePermissionsTest`, plus `spotlessCheck`,
  `verifyTestLaneCoverage`, `check` and `git diff --check`.
- Automated checks cover exact translated labels and the unchanged destination.
  Existing initial-screen rendering checks pass in both themes and all three
  languages; these do not constitute a visual check of the renamed sidebar or
  welcome shortcut. Manual keyboard, focus, scaling and resize checks of those
  controls were not performed; no interaction or layout code changed.
