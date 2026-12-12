# Retail POS 3.2.0

**Find products faster. Read clearer figures. Discover what changed without leaving the till.**

Retail POS 3.2.0 brings practical improvements to serving customers and reviewing the business: a more flexible product search, more consistent price information, clearer model-level sales and release notes available inside the application in English, Catalan and Spanish.

## Find the product with the information you have

One search can now combine words from different parts of a product record. Enter part of a name alongside a brand, reference, model, barcode or category: every word must match somewhere, without needing to know which field contains it.

The sales product finder, product administration and stock overview use the same text-search approach. The separate category filter remains available, so staff can narrow the results without losing the flexibility of the search box.

## Keep the selling price in view

Catalogue buttons now show a price alongside the product name, and the shared product finder displays the tax-inclusive retail price wherever it is opened, including replenishment.

When searching from a sale, the finder retains that ticket's date and customer tax context. Catalogue button prices continue to follow the installation's existing tax-display setting.

## Review sales by model, with tax included

The business overview brings sizes and colours of the same stored model together in its best-sellers list, ranked by combined units sold. This makes it easier to recognise which models are moving, rather than reading each variant as a separate success.

Product sales amounts include tax, and the overview's sales totals follow the recorded payment amounts, including sales charged to customer accounts. Tax allocation in product reporting also handles compound taxes and exchanges whose net taxable base is zero more consistently; it does not rewrite saved receipts.

## Choose dates the same way across reports

Product sales, payment sales, tax summary, cash-closing reports and receipt search now share one date-range calendar. Select the first and last day in the same dialog and see the interval highlighted before applying it.

Receipt search includes the whole final day and lets staff clear the dates to search without a date restriction. Cancelling leaves the previous selection in place, and each report keeps its existing loading behaviour.

## Keep catalogue edits predictable

Changing a brand preserves a product's stored model identity, helping its variants stay together instead of being reinterpreted from the new brand name. Catalogue imports and pricing helpers also respect explicitly supplied model identities.

Reopening Products after saving no longer raises a false unsaved-changes prompt. Genuine edits still offer Cancel, Discard and Save, with the confirmation translated into English, Catalan and Spanish.

## Read what's new inside the application

After updating, the first person to enter the workspace on each terminal sees a short summary once, in the application's language. It also works after a manual installation or when update checks are disabled.

Menu > What's new keeps the full bundled release history available offline to every role. The 3.2.0 notes are included in English, Catalan and Spanish; older versions use their available translation or fall back to English. Keyboard-accessible actions and scrolling keep both the summary and full notes usable in smaller windows.

## Check special barcode integrations before updating

Embedded-amount barcode formats are now disabled unless explicitly enabled on each terminal. Ordinary full product codes and aliases take priority; a full code in the supporting catalogue follows the normal product-import flow before any optional amount format is considered.

Installations using the legacy embedded-ticket or variable-price formats should review their local bootstrap configuration. Set `scanner.embedded.ticketPrefix` and/or `scanner.embedded.pricePrefix` to the required distinct three-digit prefixes; the former conventions used `250` and `210` respectively. These formats require a valid EAN-13 code and check digit. This setting is local to each terminal, not a new on-screen configuration option.

## Updating from 3.1.0

Back up the shop database before installing the update. There is no new database migration when moving from 3.1.0 to 3.2.0; installations coming from earlier versions still apply the intervening upgrades.

If an installation needs to be rolled back, keep the previous application and the pre-update database backup together. Restoring that backup removes sales and other transactions recorded after it was taken from the restored database. Stop all terminals and other database writers before preserving a copy of the current database, and keep them stopped until restoration is complete. Use the preserved current copy to reconcile any post-update transactions that must be retained.

Portable packages are available for Windows, Linux, Intel Macs and Apple Silicon Macs, with Java 21 included.
