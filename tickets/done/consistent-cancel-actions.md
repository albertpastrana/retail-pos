# Consistent cancel action order and appearance

Captured: 2026-12-27

Related: `tickets/done/standardize-dialog-button-order.md`

## Goal

Keep cancellation on the left with secondary styling, and the intended action on the right, without making Enter accidentally destructive.

## Context

- Fix the reversed actions in customer editing, password entry, gift receipt selection, and existing-ticket editing.
- Shared confirmations currently make Cancel the default button, which FlatLaf paints as primary. Keep the safe keyboard default but give it explicit secondary styling, including default/focus/hover states. Style the intended action as primary or danger using shared tokens.
- Replace application-controlled native input prompts (supervisor, brand rename/conflict, and price-rule brand selection) with explicit shared action order. Cancellation must not be a selectable data value.
- Inspect shared file choosers under both supported themes. Prefer a shared chooser adjustment over replacing file navigation.
- Preserve operation/result mappings, localized labels, and existing keyboard safety. Do not change global default-button colors.
- Other in-progress tickets belong to separate work; implement this concern in its own worktree.

## Done when

- The four reversed action bars put cancellation first without changing their operations.
- Shared confirmations and replacement input prompts render safe/secondary-left and primary-or-danger-right.
- Cancel never receives primary styling, even when it is the default or focused button.
- Automated tests cover rendered order, return mappings, Enter/Escape/closing, translated captions, light/dark themes, and representative sizes/scales.
- Important shared-helper call sites and file choosers have been checked; limitations and verification commands are recorded.
- Formatting and relevant automated checks pass, and a pull request is opened with only this concern's changes.

## Decisions and evidence

- Rendered tests exposed an additional platform dependency: `BasicOptionPaneUI` reverses option arrays on macOS. The shared helper now owns the physical footer layout rather than trusting array order.
- Keep safe Enter defaults for confirmations and native-input acceptance defaults for text/selection prompts. Preserve the gift receipt's Print default while moving its Cancel button left and preserving return mapping.
- Route demo choices, product-batch choices, update prompts, receipt discard, and export overwrite through the shared presentation too. They had the same safe-default styling/native-order issue.
- Brand rule-conflict selection starts unselected, with acceptance disabled until a real rule is chosen. Cancel is no longer a data value.
- File chooser inspection confirmed FlatLaf's stock Open/Save-then-Cancel footer. `JPosFileChooser` adjusts only the supported delegate's two-button footer, retaining standard navigation, filtering, and selection actions; other delegates are left native.
- No new labels or locale keys are needed. Existing English, Spanish, and Catalan actions are reused.
- The new rendered regression suite passes across both themes, three languages, and 100%/150% scaling. It checks physical order, non-ellipsized labels, secondary default/focus/hover/pressed colors and painted backgrounds, Enter/Escape/window-close results, Tab traversal order, text and combo input, gift-print mapping, and real file-chooser selection actions.

## Verification

All commands passed with `JAVA_TOOL_OPTIONS=-Dsun.java2d.metal=false` on macOS:

- `./gradlew spotlessApply check verifyTestLaneCoverage`
- `./gradlew fastTest`: 225 tests across 54 classes, including customer layout, supervisor authorization, administration, configuration, updates, and gift receipt logic.
- `./gradlew derbyTest --tests com.openbravo.data.gui.CancelActionUiTest`: six matrix tests, each exercising English/Spanish/Catalan, light/dark, and 100%/150% UI scaling. Rendered artifacts are under `build/cancel-actions-review/`.
- Targeted `derbyTest` runs for `PendingChangesDialogTest`, `BrandEditingUiTest`, `ProductDuplicationUiTest`, `CustomerFinderUiTest`, `StockReceivingLayoutTest`, `ReplenishmentSupplierFlowTest`, and `CustomerVisitUiTest`.
- Repeated `check`, test-lane coverage, brand editing, and receiving-layout checks after the final warning-icon preservation changes.
- `git diff --check`.

Shared call-site inspection covered administration delete/restore/XML prompts, pending edits and configuration restore, customer archive/recovery/card confirmation, category/product/brand/price/replenishment/receiving actions, image resizing, cash closing, card recovery, and ticket deletion.

Screenshots were generated programmatically and representative confirmation, password, and file-chooser renders inspected. Keyboard checks use Swing bindings and focus traversal, not physical hardware. No additional manual cashier session, Windows/Linux desktop session, or external database lane was run locally. No SQL or migrations changed.

## Shipped

Corrected the four reversed action bars; added explicit shared footer order, secondary-safe-default and token-based danger styling, ordered text/selection prompts, and a standard file-chooser footer. Routed remaining native option confirmations through the shared helper without changing result indexes or safe defaults. Added rendered regression coverage, updated existing caller/layout tests, and documented the shared convention in `design-system/swing-development.md`.
