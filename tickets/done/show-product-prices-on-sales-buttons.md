# Show product prices on sales buttons

Captured: 2026-12-08

## Goal

Show each product's sell price on its button in the sales catalog.

## Context

The current sales catalog builds product button labels with `pricevisible` from
`JPanelButtons`, but that property is not configured there. `Ticket.Buttons.xml`
is no longer the runtime source after migration V35 removed the database
resource. Make prices visible by default in the sales catalog. Preserve the
existing tax-inclusion behaviour controlled by `taxesincluded`.

## Done when

- Sales catalog product buttons show the product name and sell price.
- Prices respect the existing `taxesincluded` setting.
- Product detail buttons use the same presentation as category product buttons.

## Verification

`./gradlew spotlessApply` and `./gradlew compileJava test` pass. The test task
reports `NO-SOURCE`; the sales UI has not been opened manually in this run.

## Shipped

Enabled price labels in `JPanelButtons`, which supplies the shared configuration
to the sales catalog and product detail catalog.
