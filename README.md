# Retail POS

**Connect what your shop sells, what it needs and what it has promised its customers.**

Retail POS is an open-source desktop point-of-sale application for independent retailers. It brings counter sales, customers, stock, goods receiving and customer orders into one shared workflow, with a clearer view of how the business is doing.

Scan an item, sell it, issue a gift voucher or record a request for a missing size. When a delivery arrives, receive the goods and follow customer orders through to collection. The aim is to keep these everyday jobs connected rather than scattered between the till, a notebook and the team's memory.

Built for touchscreens, keyboards and barcode scanners, with ESC/POS receipt printing and customer-display support. Particularly useful for shops with sizes, colours and brands: each sellable variant has its own barcode and stock balance. Main workflows have English, Spanish and Catalan labels.

[Download a release](https://github.com/albertpastrana/retail-pos/releases) · [What's new in 3.0.0](docs/release-notes-3.0.0-en.md) · [Project website](https://retail-pos-docs.netlify.app/) · [Operator guide](docs/user/en/index.md) · [Guia en català](docs/user/ca/index.md) · [Development guide](docs/development.md)

## What your shop can do

### Serve customers at the counter

- Scan or search for products, check availability and see tax-inclusive retail prices.
- Correct quantities, apply authorised discounts, park a sale and return to it later.
- Take cash, record card payments and split a purchase between payment methods.
- Retrieve completed sales for reprinting, authorised corrections, returns and exchanges.

Card transactions are completed on a separate bank terminal and recorded in the POS; there is no automatic banking connection.

### Give customers reasons to return

- Sell gift vouchers with a tracked balance and accept them in full or in part on later purchases.
- Issue a voucher for a refund and print gift receipts containing only the selected items, without prices.
- Apply product markdowns automatically when an item is sold.
- Support a paper-card loyalty programme with configurable stamp calculations and redemption values.
- Keep customer contact details, notes, purchase activity, orders and outstanding debt together; record sales on account and later payments where permitted.

The paper loyalty card remains the record of accumulated stamps. External campaign vouchers can also be recorded as a separate payment method after staff redeem them with the issuer.

### Build a catalogue that works for your stock

- Manage products by barcode, reference, brand, category and model family, with images and optional characteristics.
- Add a product from a supporting catalogue when it is first needed, choosing the relevant size and colour variants.
- Use cost-based pricing suggestions, brand-specific rules and rounding, while retaining control over exceptions.
- Preview and apply price or category changes to selected products together.

Assisted product creation uses catalogue data loaded for the shop; it does not search the internet or include a universal supplier catalogue. Loading the supporting catalogue does not add stock.

### Receive deliveries and follow up on requests

- Scan a delivery into a receiving session, adjust quantities and review it against the delivery note before updating stock.
- Save unfinished receiving work and resume it later, including after restarting the application.
- Keep shop replenishment requests separate from customer orders, with progress from pending to ordered, received and, for customer orders, delivered.
- Organise requests by supplier and prepare lists for WhatsApp, text files or printing, without including customer details or internal notes.
- See how long received customer orders have been waiting for collection.

Customer orders track a commitment; they do not reserve stock or take payment. Marking a request as received does not itself increase stock—confirming a goods receipt or recording a stock movement does.

### Understand how the business is doing

- Review week, month, year and rolling twelve-month figures with historical comparisons matched to the elapsed period.
- Explore sales, receipt counts, average receipt value, refunds and loyalty redemptions, with figures through the last completed day.
- See top-selling products, category shares and the payment mix, then open the detailed reports.
- Review product sales grouped by category or brand, payment methods, taxes, cash closings, low stock and customer debt.

These are sales and operational views, not accounts or net-profit calculations. General spreadsheet and PDF export of reports is not currently included.

### Coordinate the team and keep the shop running

- Separate everyday selling from administration and supervisor-authorised actions.
- Share live open sales between terminals: prepare a purchase at a scanning point and take it over at checkout without entering the items again.
- Review cash movements and previous cash closings.
- Create compressed backups, enable daily backups and use assisted application updates.
- Practise in demonstration mode with a separate database.

Shared terminals depend on the shop network and database server; they do not continue selling independently if that connection is lost. Checkout is available on terminals configured with a receipt printer. See [Two tills and the shop LAN](docs/user/en/use-cases/two-tills-and-lan.md).

## Get started

- **Run the application:** choose a package for Windows, Linux or macOS from [Releases](https://github.com/albertpastrana/retail-pos/releases), including Apple Silicon macOS. Packages include Java 21, so a separate Java installation is not needed to run them. Native macOS builds provide a DMG: drag **Retail POS.app** to **Applications** and open it there. See the [macOS installation notes](docs/operations/installation-and-maintenance.md#macos-application) for signing status. Portable archives remain available. The release page identifies available versions and release candidates.
- **Prepare the installation:** follow [Installation and maintenance](docs/operations/installation-and-maintenance.md) for database and application setup, and the [receipt-printer guide](escpos-printer.md) for printer connections.
- **Learn the workflows:** the operator guides cover everyday counter situations in [English](docs/user/en/index.md) and [Catalan](docs/user/ca/index.md). The [documentation website](https://retail-pos-docs.netlify.app/docs/) also provides search, printable pages and complete-guide PDFs.
- **Work on the project:** the [development guide](docs/development.md) covers builds, tests, CI, database migrations, website development and release packaging. Planned work and decisions live in [tickets](tickets/README.md).

## From Openbravo POS to Retail POS

Forked from [Openbravo POS](https://sourceforge.net/projects/openbravopos/) 2.30.3, Retail POS builds on its foundations in sales, customers, stock, taxes and receipt printing. The focus is now independent retail: a refreshed counter experience, barcode-based variants, assisted catalogue creation, vouchers, loyalty support, goods receiving, supplier requests and business reporting.

This specialisation also changes compatibility. Restaurant table and reservation workflows, the old ERP/web/PDA modules, integrated card gateways, product-label printing and legacy scale, JavaPOS and serial-device integrations have been removed. Card payments use an external terminal; receipt content remains customisable. Existing installations should review their product model, devices and customisations before upgrading, especially if they used legacy attribute sets.

## Project documentation

- [Development guide](docs/development.md): source setup, builds, test lanes, continuous integration, database migrations, website development and release packaging.
- [Installation and maintenance](docs/operations/installation-and-maintenance.md): application configuration, shop LAN, catalogue imports, database helpers, signed imports and receipt customisation.
- [Application logging](docs/operations/logging.md): diagnostics, event conventions and operational troubleshooting.

## Upstream

Original project: [SourceForge Openbravo POS](https://sourceforge.net/projects/openbravopos/). The historical wiki and forums linked from older READMEs are largely stale; treat this repo as the source of truth.

License: GNU GPL v3 (see `licensing/`).
