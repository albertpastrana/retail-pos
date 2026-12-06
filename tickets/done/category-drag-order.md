# Global category order by drag and drop

Captured: 2026-12-06

Related: `tickets/done/redesign-categories-screen.md`

## Goal

Reorder sales categories directly in the existing category-management tree and
save the global order automatically when a category is dropped.

## Context

- Direct drag and drop, without a reorder mode, dialog, or Save action.
- Reorder siblings, including roots; never change parentage by dragging.
- Disable reordering while searching, so hidden siblings cannot make a drop ambiguous.
- Persist order transactionally in the shared database, independently of editor
  fields. On failure retain the previous tree and explain that order was not saved.
- Sales reloads the shared order on activation, including on other terminals.
- Preserve alphabetical order until a sibling group is reordered; new categories
  follow explicitly ordered siblings. Keep editor saves from overwriting order.
- Provide Alt+Up/Down on the tree as a keyboard equivalent.
- Use a new compatible Flyway migration; tests use disposable databases only.
  Existing shop databases are not modified during development. Deployment backup
  and restoration remain the normal upgrade rollback path.

## Done when

- Root and nested categories can be dragged between siblings and survive reopening.
- Sales displays the saved order from the shared database.
- Cancelled, same-position, cross-parent, filtered and external drops make no writes.
- Failed writes leave the previous order intact; editing fields is not auto-saved.
- Keyboard ordering, selection, expanded branches, resizing and EN/ES/CA labels
  are checked in category management and sales.
- Formatting, relevant automated coverage and migration CI pass for Derby,
  MySQL and PostgreSQL.

## Verification

- `./gradlew spotlessApply` and `./gradlew compileJava` passed.
- Targeted `derbyTest --tests '*CategoryOrder*'` and
  `externalDatabaseTest --tests '*CategoryOrderIT*'` passed.
- `docker compose up -d --wait`, `./gradlew ciCheck`, and
  `docker compose down -v` completed successfully. After rebasing onto the latest
  main, CI covers 312 test methods;
  the existing opt-in CategoryPicker Robot test is skipped by default.
  The external database fixtures require clean containers between full runs.
- Database coverage checks alphabetical fallback, both move directions, global
  visibility from another session, rejecting cross-parent/missing targets,
  editor saves preserving order, rollback after a partially executed reorder,
  and migration of populated categories and repeated migration.
- Real native mouse/keyboard walkthrough on disposable Derby: opened the actual
  `CategoriesPanel` and `JCatalog`, dragged roots and children in EN/ES/CA,
  checked the persisted order, reopened management and loaded the sales catalog.
  Checked light and dark themes at 1024x768, requested 150% FlatLaf scaling,
  and resized to 900x650. New guidance stays visible. Existing editor controls
  retain their previous layout.
- The native walkthrough also rejected cross-parent and filtered drops,
  cancelled a drag with Escape, forced a database failure and dismissed its
  translated error dialog, verified the unchanged order, and reordered with
  physical Alt+Up while retaining focus. Automated UI coverage additionally
  verifies pending editor changes and expanded selection survive reordering.
- Native testing caught a stale Swing drop-line path when replacing the tree
  model inside `importData`; refresh now waits until drop cleanup finishes.
- `git diff --check` passed. No shop database was modified. Test containers were
  removed. The task worktree contains no unrelated changes; the original
  worktree's local files and documentation remain outside this branch.

## Shipped

- `CategoryTreeNavigator` supports direct sibling drag-and-drop with native
  insertion feedback, automatic saving, and Alt+Up/Down; search explains why
  ordering is temporarily unavailable.
- `DataLogicSales` saves sibling positions transactionally and supplies the same
  order to management and the catalog. Existing sales activation reloads it.
- `V63__category_sort_order` adds nullable global positions without changing
  existing editor records or replacing the alphabetical default.
- EN/ES/CA guidance and failure messages, database and UI regression coverage,
  the checksum manifest, and test-lane registration are included.
- Started from fetched `origin/main` at `819c2066`; compatibility was rechecked
  after the brand workflow and product-search changes reached main (`8728ea19`).
  User approved integration after the interactive preview. The final integration
  branch is `feature/category-drag-order-main`, preserving both sets of test-lane
  registrations and the combined count of 312 methods. Local `ciCheck` passed
  again on that base; database containers were removed afterwards.
