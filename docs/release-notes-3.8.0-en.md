# Retail POS 3.8.0

**Track order quantities, settle a selected account ticket and split card payments.**

Retail POS 3.8.0 improves replenishment, goods receiving, customer accounts and receipt management, with clearer shared icons and dialogs.

## Quantities and customer orders during receiving

Store replenishments and customer orders now have positive whole-unit quantities, defaulting to one for existing requests. Quantities appear in lists, details, receiving and customer pickup tickets. Supplier exports total requests for the exact same catalogue product; manual products and exports with internal details remain separate.

While scanning or selecting received products, customer-order badges and read-only customer, note and quantity details help staff set goods aside before final review. Scanning does not reserve stock, change request status, send messages or mark customers notified.

Receiving matches whole requested quantities, customer orders first (ordered, then pending, oldest first within each status), then ordered store replenishments with remaining units. Requests that do not fit remain open; partial request quantities are not carried between receipts. Stock changes only by actual received units.

Administration users can also change the status of several selected replenishments with one confirmed action. The complete batch updates or rolls back; delivery requires every selected request to be received and linked to a customer. This status action does not move stock or send notifications.

## Collect or return one account ticket

Choose a pending sale before collecting or returning from a customer's account. If only one sale remains, it opens directly. Full, partial and mixed-payment collections and returns affect that sale only; excess returns refund the excess rather than reducing another sale.

Allocations are now persisted per ticket. Migration preserves the legacy linked-return/oldest-first distribution without rewriting receipts or the overall debt balance. Collections identify the selected sale; sales with dependent allocations cannot be edited or deleted until those movements are reversed.

## Split card payments and search receipts inline

- Enter a smaller card amount and complete the sale with cash or another card. The external terminal remains manual: record only payments completed there. Full card refunds keep their existing behaviour.
- Search the full receipt history from one inline field by ticket number, customer, seller, product name, reference or barcode. Optional date, amount and sale/refund filters remain beside the preview. Text search defaults to Sales; select Refunds/All to include refunds, or scan a refund receipt barcode.
- Receipt actions stay disabled while searches are pending or have failed, preventing operations on an old selection. Sales-editing navigation is now labelled Ticket management.

## Corrections and interface improvements

- Adding, editing or removing pickup-sale lines immediately refreshes calculated taxes and totals.
- Duplicating a product starts with an empty primary barcode, without changing the source product.
- Shared theme-aware SVG icons and dimmed modal-dialog backgrounds make actions and active dialogs clearer. Calendar day buttons retain natural label sizing.
- The source cash-closing receipt template now includes expected cash. Existing database-stored printer templates are not updated automatically by this release.

## Upgrading from 3.7.0

**Back up the shop database, stop all tills and upgrade them together before resuming account operations. Do not mix old and new account writers.**

Automatic migrations are **V68** (requested quantities, existing rows become one), **V69** (per-ticket account allocations and legacy backfill) and **V70** (removal of legacy `Button.Print` and `Button.OpenDrawer` resources for the shared icon system).

V69 does not rewrite receipts, stock or the overall customer debt balance. An older application cannot correctly display the new ticket-specific allocations: a binary downgrade is not an accounting rollback. Keep the backup and a tested restore plan.
