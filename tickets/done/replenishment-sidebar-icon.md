# Distinguish replenishment from the catalogue in the sidebar

Captured: 2026-12-31

Related: `tickets/done/standardize-icon-assets-and-svg-rendering.md`

## Goal

The sidebar's Replenishment and orders entry uses Lucide `clipboard-list`,
while Catalogue and prices keeps its existing box icon.

## Context

- Start from fetched `origin/main` at 92085414 on a separate task branch.
- Change only the active sidebar action, shared by expanded and compact menus.
  Keep routes, permissions, translated labels, selection, touch sizes and
  keyboard/scanner focus behaviour unchanged.
- Package a local SVG through `PosIcons`; retain the existing catalogue box,
  legacy image consumers and released migration/template assets.
- The receiving-screen bookmark is a separate change in PR #251.

## Done when

- Expanded and compact sidebar entries show the clipboard-list glyph and the
  catalogue still has its original box.
- Automated EN/ES/CA light/dark and scale rendering checks cover the real sidebar
  components, icon loading, labels, sizes and navigation actions.
- Formatting, relevant tests and packaged SVG verification pass.

## Verification

- `spotlessApply`, `spotlessCheck`, `verifyTestLaneCoverage` and
  `git diff --check` pass. Full `fastTest`: 228 tests, one skipped, no failures.
- Focused sidebar/workflow tests pass. EN/ES/CA light/dark checks at
  1/1.25/1.5/2 scales render the real `MenuSidebar`/`MenuSidebarGroup` widgets
  and compact buttons sharing the same `MenuPanelAction`. Assertions cover SVG
  loading, unchanged catalogue image type, translated labels/tooltips, selected
  styling, unchanged non-focusable behaviour, dimensions and both navigation
  actions opening the same replenishment route.
- Inspected generated component previews under
  `build/reports/replenishment-sidebar/`, including Catalan light at 1x and dark
  at 2x. These are isolated component renders, not a live shop session.
- Confirmed `clipboard-list.svg` is present in `build/jar/retail-pos.jar`.
- No physical keyboard/touch/scanner test, real database change or application
  navigation with live data. Original worktrees and unrelated files are untouched.

## Shipped

Implemented on `ui/replenishment-sidebar-icon` from fetched `origin/main`.
`JPrincipalApp` now supplies `PosIcons.clipboardList()` to the active
Replenishment and orders action; both sidebar modes share it. The catalogue
box, legacy home-card images and migration fixtures remain unchanged.
Includes attributed design/runtime SVGs and fast-lane regression coverage.
Not merged.
