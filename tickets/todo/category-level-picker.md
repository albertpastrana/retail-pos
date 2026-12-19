# Pick categories level by level

Captured: 2026-12-06

## Implementation notes

PR #180 review follow-up corrects explicit reselection notifications, focused
button Enter handling and bounded inline child choices.

Implementation uses the `category-level-picker` branch in a separate worktree
because the original worktree contains unrelated local changes. Another existing
in-progress runtime-validation ticket belongs to that unrelated work.

Related: `tickets/done/fallback-category-validation.md`,
`tickets/done/category-filter-includes-descendants.md`

## Goal

Assigning a category to a product is quick on a touch screen and steers the
user to the most specific category (a leaf), at any depth of the category tree.
The product editor and the fallback import dialog use the same picker.

## Context

### Current behaviour

Two screens assign a category with a plain `JComboBox`:

- `ProductsEditor`: `m_jCategory` on the General tab, with a
  `ComboBoxValModel` keyed by category ID.
- `CatalogImportDialog`: `createImportCategoryCombo` builds `editor.category`,
  a `JComboBox<CategoryInfo>` whose first item is `null`.

Both load `dlSales.getCategoriesList()`. `CategoryPathList` renames each
category to its full path, such as "Samarretes Dona / Màniga curta". The combo
shows every category and subcategory in one long list with 24 px rows. Picking
the parent costs exactly the same as picking the subcategory, so nothing steers
users towards the subcategory. The tree is stored through
`CATEGORIES.PARENTID` and can be any depth.

### Designs

The designs are in `tickets/todo/category-level-picker/`. Each one is a static
`.html` file with a `.png` export. They use the Retail POS tokens. The category
names are examples.

| File | Shows |
| --- | --- |
| `Avui.html` / `.png` | The current combo, for reference |
| `Editor.html` / `.png` | The picker open in `ProductsEditor`, at the "Samarretes › Dona" level |
| `Passos.html` / `.png` | Navigating down three levels, plus the closed field when incomplete and when complete |
| `Cerca.html` / `.png` | Search results showing the full path |

The fallback dialog keeps its current layout. Only its category combo is
replaced by the same picker.

### Behaviour

Build one reusable component, for example `CategoryPicker` in
`com.openbravo.pos.inventory`, and use it on both screens.

**Closed field.** A button-like field that shows the full path:
"Samarretes › Dona › Màniga curta".

- A leaf shows as complete.
- A category that still has children shows "Samarretes › Tria'n una".
  Underneath, show the warning line "Falta subcategoria. Tria'n una:". Follow it
  with one touch-sized button per child. Pressing a child selects it. If that
  child also has children, the popup opens at the child's level.
- No category shows the existing `label.nullcategory`.

**Popup.** An undecorated popup or `JDialog` anchored under the field, from top
to bottom:

1. A search field: "Cerca en aquest nivell". Search only the direct children
   shown at the current level, matching their own names (not their ancestor
   paths). Keep the existing category order; do not rank leaves ahead of parents.
2. A path bar: a 44 px "up one level" button, then crumbs ("Totes › Samarretes
   › Dona"). Every crumb except the current level can be clicked.
3. One `JList` with only the children of the current level, in 52 px rows.
   Rows that have children show "N ›" and open that level. Pressing a leaf
   selects it and closes the popup.
4. Below a level that is not the root and has children, a quiet underlined
   link: "Posar-lo a «{current}» sense subcategoria". It selects the current
   level and closes the popup.
5. At the root only, up to three "Recents" buttons. Keep them in memory for the
   session; do not persist them.
6. A footer with keyboard hints.

When a category is already selected, reopening the popup starts at that
category's parent level, not at the root.

**Keyboard.** ↑ and ↓ move. → or Enter opens a level. Enter selects a leaf.
← goes up a level, and so does Backspace when the search field is empty. Esc
clears the search and then closes the popup. Typing anywhere moves focus to the
search field.

**Search.** Filter only the direct children of the current level by their own
category name, ignoring case and accents ("maniga" finds "Màniga curta" while
inside "Dona"). At the root, search only top-level categories. Do not match on
ancestor paths, include descendants, or search other branches. Keep the current
level's existing order. Navigating to another level clears the search and shows
all of that level's direct children. Reuse the category paths
`CategoryPathList` already builds; do not write new SQL.

### Decisions

- Choosing a parent without a subcategory remains possible but is discouraged:
  it shows the warning, it never blocks saving, and the required-category
  validation does not change.
- No schema or migration changes.
- The component keeps selecting by category ID, as the combos do now.
- `CatalogImportDialog` must keep applying the chosen category to every marked
  variant (`categoryChangeListener`). A fallback category that does not exist
  locally must still leave the field empty (`findImportCategory`).
- `ProductsEditor` must keep marking the form as dirty, and must keep enabling
  and disabling the field in the same states as `m_jCategory` today.
- Use standard Swing layout managers, `pack()` and preferred sizes. Document
  any fixed geometry. Take every colour from `RetailPOSColors`, keeping the
  light and dark themes in sync. Touch targets must be at least 44 px.

### Strings (en / es / ca)

Add these to `locales/pos_messages.properties`, `_es` and `_ca`:

| English | Spanish | Catalan |
| --- | --- | --- |
| Search this level | Buscar en este nivel | Cerca en aquest nivell |
| All | Todas | Totes |
| Up one level | Subir de nivel | Nivell amunt |
| Recent | Recientes | Recents |
| Put it in "{0}" without a subcategory | Ponerlo en «{0}» sin subcategoría | Posar-lo a «{0}» sense subcategoria |
| Choose one | Elige una | Tria'n una |
| Subcategory missing. Choose one: | Falta subcategoría. Elige una: | Falta subcategoria. Tria'n una: |

### Not in scope

- Changing how categories are created or reordered.
- Persisting recent categories between sessions.
- Category filters in reports or product search.

## Done when

- The product editor and the fallback import dialog both use the new picker,
  and the old category combos are gone from both screens.
- Two-level and three-level trees can both be navigated by touch, and by
  keyboard alone.
- Choosing a parent that has children shows the warning and the child
  buttons, and saving still works.
- Search finds only direct children of the current level by their own names,
  ignoring case and accents; it does not match ancestor names, descendants or
  other branches, and it preserves the level's existing order.
- Navigating to another level clears the search and shows all direct children.
- Fallback import still applies the chosen category to every marked variant,
  and still requires a category.
- Tests cover:
  - building the tree from `PARENTID`, including orphans and cycles;
  - accent-insensitive search ordering;
  - the level the popup reopens at;
  - leaf detection.
- Both screens have been checked by hand in English, Spanish and Catalan:
  focus, keyboard, resizing, and labels not truncated. The ticket records
  exactly what was checked.

## Implementation and verification (2026-12-06)

Implemented on branch `category-level-picker`, based on `origin/main` at
`558b77ff`, in a separate worktree.
Returned to `todo/` at handoff because the final hands-on acceptance check is
still outstanding; this is not a completed ticket.

- `CategoryPicker` replaces the category combos in `ProductsEditor` and
  `CatalogImportDialog`. It retains ID-based selection, dirty notifications,
  record-state enabling, required-category validation and marked-variant updates.
- `CategoryPickerModel` uses the existing path-labelled categories and `PARENTID`.
  Orphans and nodes whose parent chain encounters a cycle are promoted to roots,
  making malformed data reachable without changing stored data or adding SQL.
- Search is case/accent insensitive and orders leaves before parents. Popup
  navigation, parent escape link, warning/child buttons and three session-only
  recent selections are implemented. English, Spanish and Catalan strings added.
- Intentional logical geometry: minimum 44px button width, 48px button/search
  height, 52px list rows and a five-row scrolling viewport. Popup width is
  content-derived and bounded by the display. The SVG field chevron uses
  `PosIcons`; explicit colours come from `RetailPOSColors`.

Passed:

```sh
./gradlew spotlessApply
./gradlew fastTest check verifyTestLaneCoverage
JAVA_TOOL_OPTIONS="-Dpos.test.screenshots=true -Dpos.test.robot=true" ./gradlew integrationTest --tests com.openbravo.pos.inventory.CategoryPickerTest --tests com.openbravo.pos.inventory.CategoryPickerDialogTest --tests com.openbravo.pos.inventory.CatalogVariantModelTest
git diff --check
```

The focused run passes all 18 tests without skips. The fast lane reports 193
tests, zero failures and one skipped opt-in Robot test; that Robot test was then
run successfully in the focused desktop run above. Nine new tests cover tree
construction (orphans/cycles), search order, reopening level, leaves, parent
selection/dirty state/enabling, popup actions, physical keyboard input and the
real modal import flow. The import-flow test runs English/Spanish/Catalan with
light/dark themes, rejects an initially missing local category, accepts a parent,
updates both marked variants and leaves the unmarked variant unchanged.

Automated desktop/screenshot checks, not a hands-on cashier acceptance test:

- Robot opens the picker with Enter, descends three levels with Right/Enter,
  moves/selects a leaf, redirects typing from the list to search, deletes search
  text, goes up with empty-search Backspace, clears search with the first Escape
  and closes with the second Escape.
- Rendered `ProductsEditor` General at 1024x768 with a selected parent/warning
  and at 1280x800 with a three-level leaf; rendered its reopened popup at the
  leaf's parent level. Generated all six language/theme combinations.
- Rendered the actual fallback variant import dialog at its packed size with
  a selected parent and child button, plus its popup, in all six combinations.
  An assertion checks that the laid-out child button is at least 44px high.
- Visually inspected generated product-editor captures in Catalan/light,
  Spanish/dark and English/light; fallback captures in Catalan/light,
  Spanish/light and English/dark; and reopened popups in Catalan/light and dark.
  Category paths, translated warning/action labels and child controls are visible
  in those captures. Fixed a BoxLayout maximum-size issue that had reduced child
  buttons below the touch target, and replaced an unsupported font glyph with
  the shared SVG chevron.
- Generated images are under `build/category-picker-screenshots/` (not tracked).

### Remaining acceptance

Check both concrete screens interactively in English, Spanish and Catalan:
touch/mouse navigation of two- and three-level trees, tab/focus behaviour,
keyboard-only use inside each host screen, interactive resizing and supported
display scales. Review the visual result before moving this ticket to `done/`.
Full local `ciCheck` has not been run. On 2026-12-06 the user requested publishing
a pull request, waiting for green CI and CodeRabbit review, then integrating into
`main` with rebase. That publication does not mark the remaining hands-on
acceptance checks as completed.

## Pull-request review follow-up

PR: https://github.com/albertpastrana/retail-pos/pull/180

The initial remote build passed spotless, fast tests, normal checks, Derby tests
and MySQL/PostgreSQL tests. CodeRabbit completed its review of `7acc7dab` and
reported three valid findings, all corrected:

- An explicit user selection now notifies listeners even when its ID is already
  selected. Programmatic reselection remains change-only, and changed user
  selections still emit only one event. The modal import test now checks that
  reselecting the scanned variant's leaf updates marked siblings with different
  initial categories, leaving the unmarked sibling unchanged.
- Every picker button has a focused Enter binding, so the parent link, crumbs,
  up and recent buttons cannot fall through to the list's ancestor Enter action.
  Coverage includes the focused parent action, also exercised with Robot on macOS.
- Inline child buttons use a scrollable viewport bounded to two logical 48px
  rows plus horizontal-scrollbar allowance. Focus scrolls a child into view.
  Tests reach the thirtieth child without changing the parent first, and verify
  that price/stock fields keep their touch height inside the real import dialog
  with more than thirty children, in all three languages and both themes.

After these corrections, `spotlessApply`, `verifyTestLaneCoverage` and the focused
21-test run pass with Robot enabled and no skips. The desktop test now explicitly
requests application foreground focus on supported platforms before sending keys,
and waits for focus transfers. The full hands-on acceptance listed above remains
outstanding; the ticket stays in `todo/` rather than claiming completion.

## Search behaviour follow-up

Following the cashier workflow discussion, picker search is contextual to the
current level. The root search shows matching top-level categories; after
opening one, search filters only its direct children by their own names. It does
not include descendants or categories from other branches. Navigation clears the
query. The search prompt is localized as “Search this level”.
