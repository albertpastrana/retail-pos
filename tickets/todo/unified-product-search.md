# Unify product text search

Captured: 2026-12-07

Related: `tickets/done/multi-term-product-search.md`, `tickets/done/simplify-product-search.md`

## Goal

Let operators find products with one forgiving text query, consistently across product search screens.

## Context

Replace the separate name, brand and family text fields in the sales product finder with one localized search field. Each whitespace-separated term must match at least one of product name, reference, brand, family, barcode/code, or category name; all terms must match, case-insensitively. The independent category selector remains and combines with the text query. Preserve exact/scanned barcode lookup and the VAT-inclusive PVP display.

Apply the same text-search semantics to the product administration filter and stock welcome quick search, retaining their screen-specific non-text filters and behaviors. Reuse shared term/query logic where practical. Do not change unrelated reports or customer finders.

## Done when

- Sales product search uses one field and each term can match any supported product field, including category; every term must match somewhere.
- The category selector remains independently usable and combines with the text query.
- Product administration and stock welcome search follow the same term and field matching behavior.
- Case-insensitive matching, empty queries, barcode scanning and product selection continue to work.
- Sales finder continues to show VAT-inclusive PVP.
- Automated coverage exercises terms matching different fields, category text, category selector intersection, and the stock welcome query.
- Search remains usable in English, Spanish and Catalan at supported window sizes.

## Verification pending

Automated product-filter, stock-welcome, Derby search, and PVP tests pass. A manual walkthrough of the sales finder, product administration filter, and stock welcome search is still needed for keyboard/focus behavior, translated labels, and supported window sizes.
