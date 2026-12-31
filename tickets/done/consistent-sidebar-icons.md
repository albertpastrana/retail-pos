# Consistent Lucide sidebar icons

Captured: 2026-12-31

Related: `tickets/done/standardize-icon-assets-and-svg-rendering.md`

## Goal

Every main sidebar action, in compact and expanded modes, uses the same Lucide
outline family, 24 logical pixel size, and theme-aware colour.

## Context

- The sidebar currently mixes Lucide SVGs, legacy PNGs and a hand-painted home
  icon. Legacy images have different visual weights and internal padding.
- Replace all top-level sidebar glyphs, including permission-dependent entries,
  configuration, password and exit. Keep submenu content images unchanged.
- Preserve navigation, permissions, translated labels/tooltips, scanner focus,
  selected states and the existing 56px compact touch targets.
- Use local upstream Lucide SVG assets with 24x24 geometry, 2px strokes, rounded
  caps/joins, and the shared `PosIcons` loader. Do not remove legacy resources
  that may still serve other screens or database resources.
- Work in an isolated branch/worktree; existing in-progress tickets and unrelated
  files in the original worktree are outside this task.

## Done when

- All main sidebar actions and both toggle states use consistent Lucide SVGs.
- Automated coverage checks compact/expanded rendering in light/dark themes,
  English/Spanish/Catalan, normal/HiDPI scales, label fit and unchanged actions.
- Rendered screenshots are produced and reviewed; relevant checks pass.
- Document verification and any manual scenarios not exercised.

## Verification

- Passed `./gradlew spotlessApply` and targeted `fastTest` for `SidebarIconsTest`
  and `ReplenishmentSidebarIconTest`.
- Passed `./gradlew spotlessCheck fastTest check`: 230 tests, no failures or
  errors, one pre-existing skip.
- The new test constructs the real `JPrincipalApp` sidebar with all 16 top-level
  actions. It checks SVG loading, equal scaled dimensions, nonblank/theme-coloured
  rendering, compact/expanded action identity, restricted permissions, scanner
  focus policy, toggling and click dispatch.
- Rendering and label-fit checks cover EN/ES/CA, light/dark, 100/125/150/200%
  scaling, LTR/RTL, and 800/1280 logical-pixel workspace widths.
- Reviewed generated compact/expanded light/dark screenshots under
  `build/reports/sidebar-icons/` (100% and 200%); no mixed filled/outline family.
- Verified all 13 new SVGs are in `build/jar/retail-pos.jar` and share the 24x24,
  2px, rounded, `currentColor` source convention.
- Physical keyboard/touch/scanner operation and a live database-backed cashier
  session were not manually exercised. No input bindings, destinations, database
  migrations or touch-target geometry changed.

## Shipped

- Replaced the sidebar's legacy PNG/custom home glyphs with packaged upstream
  Lucide SVGs, all using the shared `PosIcons` sizing and light/dark colour filter.
- Added an SVG submenu-entry overload without removing the legacy string API.
- Added real-sidebar rendering/regression coverage to `fastTest`, updated the
  replenishment/catalogue test, and documented the complete sidebar icon mapping.
