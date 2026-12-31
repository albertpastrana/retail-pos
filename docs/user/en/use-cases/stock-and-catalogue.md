# Stock and catalogue

**Situation:** Staff need to find products, create one from the catalogue, request replenishment, or receive stock.

## Find and create a product

1. From sales, search by name, reference/model, category, brand, or family.
2. If an EAN is in the shared catalogue, the till can open the create dialog with the product data. See the [fallback flow](product-not-found.md) for variants and opening stock.
3. Check the name, reference, size, colour, price, and category.
4. Save only when the data is correct.

One sellable product row represents one EAN. Sizes and colours are variants of the model, not attributes that require a choice after scanning.

## Unknown EAN

If the EAN exists neither in `PRODUCTS` nor in the fallback catalogue, the sales screen shows a notice below the keypad and does not open a create dialog. Keep the code and give it to the stock person.

The shared `PENDING_BARCODES` queue is not available yet. Do not assume that another till can see this notice.

## Replenishment and customer orders

1. Open **Replenishment and orders** and press **New replenishment request**.
2. Scan or enter the EAN. If the product is not found, use product search or enter a manual description.
3. If the request is for a customer, assign the customer and add a note if needed.
4. Set **Units** and save the request, for either store replenishment or a customer order. The default is 1; type a quantity or use `−` and `+`, and edit it later in the details.
5. In the list, move the entry from **Pending** to **Ordered** when it has been requested from the supplier and to **Received** when it arrives. Reopen it if the order is cancelled or does not arrive.

Creating a customer order does not create a sale or reserve stock. Open store replenishment entries for the same product are reused to avoid duplicates; customer orders remain separate entries.

The list shows each request's units. Supplier sharing totals requests for the exact same catalogue product and variant without combining internal requests. Manual entries stay separate. If you opt into customer names or notes, each request keeps its own line and quantity.

### Add an order to a ticket

1. In **Customers**, select the customer. In **Summary** or **Orders**, press **Add to ticket** when there are orders awaiting pickup.
2. Sales opens with all of that customer's received orders: the requested units per entry, at the current catalogue price. Reminders for products that must be added manually also show quantities greater than 1.
3. If the current ticket had no customer, the products are added to it and this customer is assigned. If it already had any customer, even the same one, it is preserved as a parked ticket and a new sale is created.
4. Continue the sale and take payment normally.

Orders are marked **Delivered** as soon as they are transferred. Removing a product or cancelling the sale **does not reopen them**. Pending orders and orders still with the supplier are not transferred.

If a manual product cannot be identified by its barcode or no longer exists in the catalogue, the other products are still transferred. A warning lists the products you need to add manually; no price is invented. All received orders become **Delivered**, including those you must add manually. If every product is manual, the customer ticket opens ready for you to add them. A failed transfer save does not deliver any orders.

The manual-product reminder is saved with the ticket and shown again when it is resumed or taken over at another till. Check that all products are present before payment; the application does not automatically verify manual entry.

Another pickup on the same ticket also repeats earlier reminders. This temporary handoff is not saved in the permanent receipt attributes.

Operators with access to shared Sales can read this minimum fulfillment handoff: product descriptions/codes and the original customer's name when different from the sale customer. It does not include request notes, supplier/contact details or order history. Starting pickup and marking the requests delivered still require Replenishment access.

This action requires **Standard** ticket mode with shared-ticket saving and recovery, and access to both Sales and Replenishment; it is unavailable in **Simple** mode. Upgrade every till sharing the queue before using it. Before rolling back to an older version, reconcile or explicitly cancel all empty pickup tickets and every nonempty pickup with manual-product reminders using the new version. Older versions do not display those reminders. If a pickup's customer is changed or removed, reminders belonging to another customer show that original customer's name, including after another pickup is appended to the anonymous sale.

## Receiving stock

Record received goods in **Stock → Stock diary**. Marking a replenishment entry as **Received** does not update stock. An order is an intention to buy; a stock-diary entry is the movement that increases stock.

Goods-receiving review shows each customer's requested units so you know what to set aside. Automatic receipt matching only completes requests whose entire quantity fits: customer orders first, then store replenishments using remaining units. Partial receipts are not accumulated across deliveries, and stock is not automatically reserved.

## Imports and prices

TSV files are prepared outside the application. The importer is an initial-loading tool, not a backup. Price rules can propose a selling price, but always review exceptional variants before saving.
