# Consistent application icons

Captured: 2026-12-31

Related: `tickets/done/standardize-icon-assets-and-svg-rendering.md`

## Goal

The application uses a single documented SVG loading/rendering convention for
built-in UI glyphs. The same action uses the same symbol everywhere, with
consistent optical weight, contextual sizes and light/dark colours. Preserve
the user's latest selected sidebar and action symbols.

## CodeRabbit corrections and integration authorization

- Final integration rebase found upstream changes through `9c98cfb4`,
  including canonical V69 customer-account allocations. The icon cleanup is
  therefore published as **V70**, with identical SQL and deletion scope; retain
  upstream V68/V69 files and checksums unchanged. V68/V69 icon-cleanup references
  below describe earlier unmerged versions only. Resolve payment-layout and
  receipt-history conflicts by keeping upstream partial-card-payment and inline
  search behaviour, applying only the appropriate shared glyphs.
- After that rebase, Spotless, `check`, test-lane coverage and all **253 fast
  tests (one skipped)** pass with no failures/errors. Full `ciCheck` is running
  against disposable Compose test databases; remote CI must pass on the final
  pushed head before the authorized rebase merge.

- User approved all three verified review fixes and authorized pushing, waiting
  for green GitHub CI, then merging PR #263 into main with GitHub rebase merge.
  This supersedes the earlier publication-only/no-merge instructions below.
- `ReleaseNotesUiTest` now uses a local foreground helper at both activation
  points. It checks Desktop availability before obtaining the desktop, then
  checks optional foreground-action support; keyboard assertions remain intact.
- Welcome foreground checks now inspect SVG-bearing JButton and JLabel controls,
  count actual WorkflowCard glyph labels, and require a positive visit count.
  A negative regression proves light-only ink on a card label is rejected.
- `SvgIcon.paintIcon` now cancels the exact UIScale factor instead of dividing
  by rounded delegate dimensions. New pixel regressions cover 17/18px ellipsis,
  100/125/150/200% user scale, both themes, normal/disabled icons and 1x/2x device
  rendering. The regression failed before the renderer fix and passes afterwards.
- Passed local Spotless, `check`, test-lane coverage, all **251 fast tests
  (one skipped)** and **four ReleaseNotesUiTest tests**, with no failures/errors.
  Log:
  `/private/var/folders/bw/yjgfqxgj4bjg1y92lzts77_m0000gp/T/opencode/icons-review-fixes-verification.log`.
- Changes in this revision are limited to PosIcons, two UI test files and this
  ticket. No migration or database changes; existing V69 deletion stays as agreed.
  Keep one squashed task commit and publish the correction to PR #263.

## Context

- Latest authorization: fix all three verified CodeRabbit findings, push, wait
  for green GitHub CI, then integrate PR #263 into main using rebase merge.
  Keep the V69 deletion decision unchanged and retain one squashed task commit.
- Review scope: guard optional Desktop foreground support in the keyboard test;
  include workflow-card JLabel glyphs in dark-theme foreground assertions and
  prove they are visited; cancel exact user scaling in the shared SVG renderer
  and regress fractional rounding at 18px/125% (and other supported scales).

- Publication requested: squash all task commits into one, push the task branch,
  reopen PR #257, wait for green CI and explicitly request CodeRabbit. Do not merge.
- Fetched origin/main before publication. Its V68 is now the released/committed
  replenishment-quantities migration; renamed this branch's still-uncommitted
  button-resource cleanup to V69, without changing its deletion scope. Update
  the isolated upgrade test baseline to V68. Preserve new upstream navigation
  wording and quantity behaviour when rebasing the squashed task onto main.
- The prior preview database ran the provisional cleanup as V68. Its history
  now conflicts with upstream's canonical V68; do not relaunch or modify that
  development database as part of publication. A future launch requires an
  explicitly scoped, backed-up history reconciliation. Earlier V68 references
  below describe the historical local preview, not the migration to publish.

- Latest visual-review decision: Open drawer uses `eject`; Edit sales uses
  `receipt-text`; Replenishment and orders takes the previous Edit sales glyph,
  `file-pen-line`; Cash movements uses `cash-drawer`. In payment method selection,
  cash uses `coins` and vouchers use `receipt-text`. Apply these consistently to
  equivalent entry points, without changing geometry, behaviour or migrations.
- User requested no new screenshots for this revision; run non-screenshot checks
  and launch with `/Users/albert/pworkspace/openbravopos/dev-pg.properties`.

- Decision on 2027-01-01: remove customization of the two standard till action
  images. Print and Open drawer always use packaged SVGs, including installations
  with customized old button art. Add exactly one new migration, V68, deleting
  only `Button.Print` and `Button.OpenDrawer` from `RESOURCES`. No migration was
  previously added by this branch; preserve committed V16/V17 and the PNG
  templates those historical migrations require.
- Remove the runtime default/custom-image comparison and its obsolete tests.
  Branding, receipt logos, product/user images and all other resources remain.
- Migration verification targets only temporary Derby databases and newly
  created test schemas/databases in disposable Compose services on ports 13306
  and 15432. The services were initially stopped. No real shop/dev database is
  a test target. Rollback for a deployed database requires restoring a pre-upgrade
  backup; the deleted button customizations are deliberately not retained.

- The sidebar currently mixes Lucide SVGs, legacy PNGs and a hand-painted home
  icon. Legacy images have different visual weights and internal padding.
- Replace all top-level sidebar glyphs, including permission-dependent entries,
  configuration, password and exit.
- Preserve navigation, permissions, translated labels/tooltips, scanner focus,
  selected states and the existing 56px compact touch targets.
- Use local upstream Lucide SVG assets with 24x24 geometry, 2px strokes, rounded
  caps/joins, and the shared `PosIcons` loader. Do not remove legacy resources
  that may still serve other screens or database resources.
- Work in an isolated branch/worktree; existing in-progress tickets and unrelated
  files in the original worktree are outside this task.
- User review correction: do not redesign the symbols. Restore the original
  person-in-circle, line chart, password asterisks, cash register, keyed safe and
  closing-report document rather than a group, bars, dots, receipt, combination
  vault or archive. Use the closest matching upstream Lucide asset; where no
  exact glyph exists, use a documented POS-specific 24x24/2px outline exception
  instead of changing the metaphor.
- The sidebar's 56px/48px geometry is intentionally fixed in Swing coordinates.
  Its icons must stay 24px with a 2px stroke in those same coordinates, regardless
  of FlatLaf user scale. Java2D's device transform still supplies crisp physical
  HiDPI rendering. Do not change global `PosIcons` sizing for other screens.
- PR #257 was closed at the user's request. Do not open/reopen a PR or push
  this correction until the user asks.
- User selection on 2027-01-01: use A2 (`file-pen-line`) for Edit sales and keep
  B1 (`clipboard-list`) for Replenishment and orders. This explicitly replaces
  the similar receipt silhouette with a document-and-pen symbol. Preserve the
  existing fixed 24px/2px sidebar sizing. Launch with the original worktree's
  `dev-pg.properties` after rebuilding.
- Scope expanded on 2027-01-01: audit and migrate UI glyphs throughout the app,
  including welcome/workflow cards, submenu entries, till actions, payments,
  list renderers, shared beans/dialogs and hand-painted glyphs. Propagate the
  selected action symbols to all their other uses. Do not silently substitute
  a different metaphor. Record confusing/reused meanings and proposed improvements.
- Product/category/user photographs, avatar initials/count badges, branding/window
  logos, currency denomination artwork, receipt images and user-supplied/database
  images are not action glyphs: keep raster/data rendering for those uses.
- Historical committed migrations are immutable. Resolve historical built-in
  image keys at runtime where needed; never rewrite user-supplied image blobs.
- Initial inventory: 95 distinct built-in raster keys and 179 literal references
  outside migrations, plus dynamic payment/menu keys, custom glyph painters,
  and database-provided toolbar images. No `.form` files remain in this checkout.

## Done when

- All main sidebar actions and both toggle states preserve their familiar symbols
  with consistent Lucide-outline SVGs and documented exceptions.
- Automated coverage checks compact/expanded rendering in light/dark themes,
  English/Spanish/Catalan, normal/HiDPI scales, label fit and unchanged actions.
- Rendered screenshots are produced and reviewed; relevant checks pass.
- Document verification and any manual scenarios not exercised.
- Assert fixed 24px bounds, visual occupancy and stroke weight inside unchanged
  sidebar buttons across user scales, including actual 1x/2x device transforms.
- Inventory all UI glyph loading paths and document intentional non-glyph/raster
  exceptions. No built-in action glyph silently falls back to raster or blank.
- Shared action mappings and sizes match across sidebar, workflow/menu screens,
  till and checkout. Centralized loading checks packaged resources.
- Review ambiguous icons and document applied fixes versus proposals requiring
  a user choice. Add regression/rendered evidence for all shared loading paths.

## Sidebar-stage verification

- After the A2/B1 selection, passed `./gradlew spotlessApply fastTest --tests
  '*SidebarIconsTest' --tests '*ReplenishmentSidebarIconTest'` (4 tests).
  Reviewed the regenerated expanded-menu screenshot with the pen/document and
  clipboard side by side. Rebuilt runnable jars and launched using
  `/Users/albert/pworkspace/openbravopos/dev-pg.properties`; live visual review
  remains with the user.
- Passed `./gradlew spotlessApply` and targeted `fastTest` for `SidebarIconsTest`
  and `ReplenishmentSidebarIconTest`.
- Passed `./gradlew spotlessCheck fastTest check`: 231 tests, no failures or
  errors, one skipped test.
- The real `JPrincipalApp` sidebar test covers all 16 actions plus toggles, the
  corrected asset mapping, restricted permissions, scanner focus policy,
  compact/expanded action identity, toggling and click dispatch.
- Rendering and label-fit checks cover EN/ES/CA, light/dark, user scales
  100/125/150/200%, LTR/RTL, and 800/1280 logical-pixel workspace widths.
- Icons must remain 24px in fixed 56px buttons (16px side margins). Pixel-for-pixel
  comparisons across user scales check unchanged occupancy AND stroke weight,
  separately at 1x and 2x Java2D device transforms. Other screens still retain
  their normal FlatLaf user scaling.
- Reviewed corrected compact/expanded light/dark screenshots under
  `build/reports/sidebar-icons/`, including `*-retina.png` for physical 2x
  rendering. Reports use the line chart, customers use a person in a circle,
  and password uses cursor/asterisks again.
- Verified all 18 sidebar SVG resources (16 actions plus open/close) are in
  `build/jar/retail-pos.jar`; source tests require the 24x24, 2px, rounded,
  `currentColor` convention, including the three documented exceptions.
- Physical keyboard/touch/scanner operation and a live database-backed cashier
  session were not manually exercised. No input bindings, destinations, database
  migrations or touch-target geometry changed.

## Completed sidebar stage

- Replaced the sidebar's PNG/custom Java2D glyphs with SVGs following Lucide's
  outline convention and the shared theme filter. Familiar original symbols are
  retained; `cash-register`, `safe-key`, and `password` are documented local
  POS-specific exceptions rather than different metaphors.
- Added `PosIcons.sidebar(...)` at the main-menu action boundary and for toggles
  to cancel extra icon-only user scaling without altering device scaling or
  the rest of the application.
- Added an SVG submenu-entry overload without removing the legacy string API.
- Added corrected real-sidebar rendering/regression coverage to `fastTest` and
  updated the design-system mapping and scaling documentation.
- Applied the user's A2/B1 selection: `PosIcons.editSales()` now loads upstream
  Lucide `file-pen-line`; replenishment remains `clipboard-list`. Updated the
  asset mapping and rendered-symbol regression expectations.
- Initial PR #257 remains closed. The correction stays local for user review;
  no PR was opened/reopened or updated.

## Application-wide implementation

- `PosIcons.SvgIcon` now provides one rendering contract for named actions,
  explicit glyphs and historical resource keys: fixed logical size, one device
  transform, control/theme foreground, shared destructive colour policy and
  FlatLaf disabled rendering. No icon-only user scaling remains in this API.
- `UiIconResources` maps 81 compatibility keys to 52 glyphs. All 64 runtime SVGs
  are validated and exercised by the icon tests, including named-only artwork.
- Migrated welcome/submenus, till, payment selectors/account collection, shared
  dialogs/navigation/savers/image editing, list renderers and empty-image
  placeholders. Default database toolbar artwork becomes SVG without writes;
  genuine custom images remain raster.
- Root, stock welcome, stock receiving, close-cash and replenishment painters now
  delegate glyph geometry to SVG. Checkboxes still paint their widget boxes,
  while their check/minus marks use shared SVGs. Status dots, initials/counts,
  photographs, branding, currency/receipt artwork and native widget chrome remain
  documented non-glyph exceptions.
- Preserved A2/B1 at all equivalent entry points. Repaired light-only welcome/card
  colours to avoid invisible inherited glyphs in dark mode.
- `design-system/icon-audit.md` records all loading paths, source/image exceptions
  and ambiguous-symbol proposals. No unapproved redesign of generic catalogue
  or report symbols was applied. No PR was opened or reopened.

## Application-wide verification

- Passed a broad checkpoint with `./gradlew spotlessCheck fastTest derbyTest check
  verifyTestLaneCoverage` before the final theme/anonymous-painter adjustments.
- Forced a fresh compilation with `./gradlew --no-watch-fs spotlessApply compileJava
  --rerun-tasks`, then passed the targeted icon/sidebar/workflow tests.
- Final `./gradlew --no-watch-fs spotlessCheck fastTest derbyTest --tests
  '*CustomerVisitUiTest' --tests '*ReplenishmentPanelScaleTest' --tests
  '*StockReceivingLayoutTest' --tests '*ReplenishmentStatusViewportTest' --tests
  '*ReplenishmentModesLayoutTest' check verifyTestLaneCoverage` passed:
  **237 fast tests (one skipped), 11 targeted Derby UI tests, no failures/errors**.
- Tests cover the icon catalogue, real welcome/sidebar and shared components,
  account tender choices, replenishment modes/status/scale and stock receiving.
  EN/ES/CA, light/dark, user scale 100/125/150/200% and offscreen 1x/2x rendering
  transforms are checked. Also checked missing resources, A2/B1 reuse,
  selected/primary/disabled contrast, and preservation of custom database art.
- Reviewed rendered catalogue light/dark, welcome light/dark and shared-control
  screenshots under `build/reports/ui-icons/`. Existing initial-screen,
  account-layout and replenishment tests also produced rendered evidence.
- Confirmed every one of the 64 SVG files is present byte-for-byte in
  `build/jar/retail-pos.jar`. The source guard rejects direct classpath PNG UI
  glyph loading; migration checksum and test-lane coverage checks pass.
- macOS emitted native AWT accessibility warnings during desktop tests; the
  verification commands exited successfully. No real/remote database changes,
  MySQL/PostgreSQL test services, physical keyboard/touch/scanner testing or
  manual live cashier session were used for this application-wide stage.

## Shipped

- Unified built-in application glyphs on the shared SVG catalogue and renderer,
  propagated A2/B1 and other shared actions, and documented data/brand/custom-image
  exceptions rather than forcing those through an action-glyph loader.
- Completed the application-wide visual/semantic audit, rendered evidence and
  regression checks. Additional metaphor changes remain explicit proposals in
  `design-system/icon-audit.md`, not unapproved implementation changes.
- Work is on the isolated task branch only. PR #257 remains closed; no push,
  PR update or merge was performed for this application-wide stage.

## Standard button resource removal

- Added only `V68__remove_button_icon_resources.sql`, deleting the two exact
  `RESOURCES.NAME` values. Historical committed V16/V17 and their required PNG
  template files remain unchanged; this branch had no earlier icon migration
  to remove.
- Print and Open drawer now receive packaged `PosIcons` directly, without
  reading database images. Removed `PosIcons.configured(...)`, default/custom
  bitmap comparison and the old preservation test.
- Added three-engine upgrade coverage for customized old button art, intact
  logos/unrelated custom-image content, repeated migration/deletion; extended
  fresh-install and idempotence checks on all three engines.
- Passed targeted Derby migration/icon tests and targeted MySQL/PostgreSQL
  migration tests.
- The first full run exposed two stock tests whose hand-built baseline schemas
  omitted `RESOURCES`. Added the missing table to those fixtures (no production
  migration workaround); both targeted stock tests now pass.
- Final `ciCheck` attempt: 207 Derby tests, with only
  `ReleaseNotesUiTest.keyboardReachesBothActionsAndHistoryAndEscapeClosesIt`
  failing on a keyboard/focus timeout. Reproduced the timeout with
  `derbyTest --tests '*ReleaseNotesUiTest'`; did not modify the unrelated
  release-notes UI or weaken its test. Full CI is therefore **not green**.
- Separately passed `spotlessCheck check verifyTestLaneCoverage fastTest
  externalDatabaseTest`: 238 fast tests (one skipped), 27 external-database
  tests, no failures/errors. This includes fresh installs and the new upgrade
  tests on MySQL/PostgreSQL; the full Derby run passed all migration tests.
- Ran `docker compose down -v`; disposable test services have been removed.
  No real shop/dev database was migrated, and no push or PR reopening occurred.
  Ticket remains in progress pending resolution of the full-CI focus failure.

## Keyboard/focus verification follow-up

- User requested fixing the remaining failure before launching the icon preview.
  Diagnostics exposed missing native activation and an initial-focus race in the
  release-notes modal dialog; a `windowOpened` focus request was not sufficient.
- The summary now declares its default focus component through Swing's traversal
  policy and requests initial button focus on the first successful window-focus
  event, removing the listener afterwards to avoid stealing returning focus.
- The Robot test activates its owner and modal window (including a native
  title-bar click, never a button click) before asserting initial focus, reverse
  Tab traversal, Space, Escape and Enter. Failure messages now report focus/window
  state rather than a context-free timeout. No keyboard assertions were removed.
- Three consecutive full `ReleaseNotesUiTest` runs passed. Full CI is rerunning;
  earlier full attempts still failed during native activation/keyboard input.
- Preview target: local PostgreSQL on `127.0.0.1:5432`, database
  `pos_backup_20260923_092830`, from the user-selected `dev-pg.properties`.
  Read-only inspection found successful history through V67. Before launch,
  created a full custom-format dump at
  `/private/var/folders/bw/yjgfqxgj4bjg1y92lzts77_m0000gp/T/opencode/before-icon-preview-20270101.dump`
  (15,150,788 bytes, owner-only permissions); `pg_restore --list` verified the
  archive is readable (202 entries). Restore this pre-upgrade backup if rollback
  is needed. Application startup will apply only the new V68 migration.

## Final verification and preview

- Follow-up requested: produce a navigable screenshot gallery of the real
  application screens and icon-bearing dialogs for visual review. Use isolated
  seeded Derby data only, Catalan labels, light/dark themes, and state actual
  coverage in the gallery. No real database changes or PR reopening.

- Full `./gradlew --no-watch-fs ciCheck` passed: 238 fast tests (one skipped),
  207 Derby tests and 27 MySQL/PostgreSQL tests, no failures or errors.
  The keyboard test retains real Robot Shift-Tab/Space/Escape/Enter actions.
  Rendered release-notes coverage includes EN/ES/CA and light/dark themes.
- Final verification log:
  `/private/var/folders/bw/yjgfqxgj4bjg1y92lzts77_m0000gp/T/opencode/icons-title-activation-ci.log`.
- Ran `docker compose down -v` after verification; test containers were removed.
- Launched `RETAIL_POS_CONFIG=/Users/albert/pworkspace/openbravopos/dev-pg.properties
  sh ./start.sh` for the requested icon review. The log confirms V68 applied
  successfully, repeated migration checks found the schema up to date, and
  `event=application_ready` was emitted. The application is left running.
- Launch log:
  `/private/var/folders/bw/yjgfqxgj4bjg1y92lzts77_m0000gp/T/opencode/icons-preview-launch.log`.
- No push, pull-request reopening or merge. Physical keyboard/touch/scanner
  operation remains untested beyond the automated Robot keyboard flow.

## Screenshot review gallery

- Delivered `build/reports/icon-review-20270101/index.html`: **216 PNGs in
  126 review views/states**, with stable P001–P126 identifiers, search, section
  filters, light/dark comparison, full-resolution links and a contact sheet.
  Portable archive: `build/reports/icon-review-20270101.zip` (11,729,009 bytes).
- Captured all 31 active menu destinations with the real application, plus
  visible product/customer tabs, configuration scrolling, payment/refund/account
  methods, customer/product/receipt finders, dates/calendar/password and shared
  message/confirmation dialogs. Each general screen is captured in both themes.
- Provenance: 142 new general-navigation screenshots, 36 new populated-flow
  screenshots, and 38 supplemental screenshots from current successful UI tests
  (replenishment states, expanded sidebar, administrator selection and icons).
- Passed `visualE2eTest --tests
  '*CreditReturnEndToEndTest.cashierSellsReturnsCollectsAndRefundsExcessWithScreenshots'`:
  the screenshot set includes actual sale, return, account collection, supervisor
  authorization, voucher and cash-closing flows.
- All gallery generation used isolated, fictitious Derby data. No development
  or shop database was read or modified for this screenshot request.
- `manifest.tsv`, `gallery.json`, `coverage.md` and the archived generators in
  `support/` document provenance and limits. Capture/navigation failure list is
  empty. Verified 216 readable PNG files, unique review identifiers, no missing
  referenced images, valid ZIP contents, and gallery search/theme/section logic.
  Reviewed the overview and representative real-screen/dialog captures.
- The gallery is a review snapshot, not an assertion that every possible
  permission/state/locale/hardware flow was exercised. Hardware, backup, Demo and
  external integrations were not triggered solely for screenshots. Their menu
  icons are included. No production code was changed for this gallery.
- Opened the local gallery in the default browser. No push or PR reopening.

## Latest selected-symbol revision

- Applied the user's post-gallery choices consistently through named factories
  and compatibility bindings: Open drawer → `eject`; Edit sales → `receipt-text`;
  Replenishment/orders → `file-pen-line`; Cash movements → `cash-drawer`;
  cash payment → `coins`; voucher payment → `receipt-text`. Cash/voucher aliases
  also keep refund/account selectors and shared voucher controls consistent.
- Added upstream Lucide `coins.svg` and `eject.svg`, preserving the existing
  24×24 / 2px outline rules and all current logical sizes. No new or edited
  migrations, behaviour changes, or screenshot generation in this revision.
- Updated the sidebar expected symbols, shared-action/till tests, and executable
  latest-selection checks. Passed Spotless, `check`, test-lane coverage and
  eight targeted fast tests with zero failures/errors/skips. Actual sidebar
  mappings are exercised in EN/ES/CA and both themes without saving images.
  Verified both new assets are packaged in the launched `retail-pos.jar`.
- Launched with the requested `dev-pg.properties`; startup log confirms
  `event=application_ready` and no database migration required. Log:
  `/private/var/folders/bw/yjgfqxgj4bjg1y92lzts77_m0000gp/T/opencode/icons-final-selection-launch.log`.
- The prior screenshot gallery is a historical review snapshot and was not
  regenerated, as requested. Full CI was not rerun for this symbol-only revision.
  No push or PR reopening.

## Squashed publication verification

- At the user's request, consolidated all icon-task commits and pending source
  changes into one commit, then rebased that commit onto fetched origin/main.
  Preserved upstream's new ticket-management wording and replenishment quantity
  implementation/tests. Backup ref before rewriting:
  `backup/consistent-sidebar-icons-before-squash-20270101`.
- Published migration is **V69__remove_button_icon_resources.sql**, not the
  provisional V68 described in earlier local-preview notes. Upstream's committed
  V68 replenishment migration and checksum are retained unchanged.
- Passed full `./gradlew --no-watch-fs ciCheck` after integration:
  **243 fast tests (one skipped), 211 Derby tests, 29 external-database tests**,
  no failures/errors. Ran `docker compose down -v` afterwards.
- Verification log:
  `/private/var/folders/bw/yjgfqxgj4bjg1y92lzts77_m0000gp/T/opencode/icons-publication-ci.log`.
- Delivery scope: 117 source/resource/test/documentation/build-configuration
  files; no unrelated worktree changes or generated screenshot/build artifacts
  included. The task branch will be force-pushed with an explicit lease to
  preserve other contributors' remote changes. PR #257 is the publication
  target; wait for its GitHub checks, request CodeRabbit, and do not merge.
- GitHub rejected reopening #257 because its head branch was force-rewritten
  by the requested squash (`state cannot be changed ... branch was force-pushed
  or recreated`). Created replacement PR **#263**:
  https://github.com/albertpastrana/retail-pos/pull/263. #257 stays closed.
  Published source remains a single task commit; remote CI and the subsequent
  CodeRabbit request belong to #263. No merge is authorized.
