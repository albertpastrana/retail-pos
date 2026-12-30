# Clarify stock management and expose goods receiving

Captured: 2026-12-31

Related: `tickets/done/administration-welcome-screen.md`,
`tickets/done/batch-stock-receiving.md`

## Goal

Make the administration welcome screen's product-management workflow easier to
understand and make goods receiving discoverable from the full workflow tree
and search.

## Context

Rename the common workflow currently labelled "Catalogue and prices" to
"Product and stock management" (localized naturally in each supported
language), with a hint that mentions managing products and prices and recording
received goods. Keep its existing destination and common-card position.

Add the existing `StockReceivingPanel` as a separate non-common workflow under
Stock. Include search synonyms for receiving goods in English, Spanish, and
Catalan. Preserve existing permission filtering through the task-action
registry.

## Done when

- The common product-management card uses the agreed localized title and hint.
- Goods receiving appears as a separate entry in the full administration
  workflow tree when the user's role can access it.
- Search terms for receiving goods in English, Spanish, and Catalan find the
  receiving entry.
- Existing navigation and permissions remain intact.
- Relevant automated tests pass.

## Shipped

Updated the product-and-stock common workflow wording and added a searchable
goods-receiving entry under Stock. Added localized labels and hints and extended
`AdministrationWelcomeCatalogueEntryTest` to cover the full tree and search in
English, Spanish, and Catalan.
