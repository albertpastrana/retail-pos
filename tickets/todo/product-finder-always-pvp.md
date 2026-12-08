# Always show PVP in the product finder

Captured: 2026-12-08

## Goal

Show the tax-inclusive sale price (PVP) in the shared product finder from every screen, including replenishment.

## Context

The product finder currently has two call patterns: sales passes tax context and shows PVP, while replenishment and other screens omit it and show the untaxed base price. Simplify the finder so PVP is its only price behaviour, and remove redundant API variants where possible. Preserve the active ticket date and customer tax calculation when opened from sales; use the standard current tax calculation for callers without a ticket context.

## Done when

- The product finder always displays the localized PVP column and tax-inclusive sale price.
- Sales continues calculating PVP for the current ticket date and customer.
- Replenishment and other finder callers display PVP using the standard tax calculation.
- There is no finder mode that displays an untaxed base price.

## Verification pending

`./gradlew spotlessApply` and `./gradlew compileJava integrationTest --tests com.openbravo.pos.panels.JProductFinderPriceTest` pass. Manually open the replenishment product finder and confirm the PVP column and tax-inclusive amount; also confirm the sales finder still uses the active ticket date and customer.
