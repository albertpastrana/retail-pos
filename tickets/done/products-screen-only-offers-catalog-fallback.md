# Products screen only offers catalog fallback

Captured: 2026-12-24

## Goal

The products screen opens the fallback import dialog only when the scanned barcode exists in the fallback catalog.

## Context

The stock import dialog can intentionally create products without a catalog match. Keep that behaviour available in its existing flows; gate only the products screen's barcode-triggered offer.

## Done when

- An unknown barcode absent from fallback does not open the import dialog on the products screen.
- A barcode present in fallback still opens the existing import flow.

## Shipped

`ProductsPanel.offerCatalogImport` now checks for a fallback match before opening the stock import dialog. Verified with `./gradlew spotlessApply` and `./gradlew test`; UI behaviour was not manually exercised.
