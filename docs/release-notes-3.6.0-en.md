# Retail POS 3.6.0

**Manage customer accounts, order pickup and arrival notifications from one workflow.**

Retail POS 3.6.0 brings customer accounts into Customers, transfers received orders to sales and helps staff review and notify customers when stock arrives.

## Collect and return from the customer account

Open the Account tab in Customers to see the balance, credit limit and movements, print an up-to-date statement, and collect money or return items without stacked dialogs. Collections support mixed payment methods, including POS gift vouchers. From Sales, open the assigned customer's account and return to the same sale without losing its contents.

Customer search also carries a phone-number search into new-customer creation. Customer actions and cancellation buttons have clearer, more consistent ordering.

## Transfer received orders to a sale

Use Add to ticket in the customer detail to transfer received orders awaiting pickup into a sale with the customer assigned. An anonymous current sale keeps its lines; a sale already assigned to a customer stays separate. This action requires Standard/shared sales mode and Sales and Replenishment permissions.

Orders become delivered when transferred, not when paid: removing lines or cancelling the sale does not reopen them. Products that cannot be resolved produce a warning and a saved reminder for manual entry rather than an invented price.

## Review arrivals and notify customers

Stock receipt review now shows matching customer orders before confirmation. Open WhatsApp with a shared message editable in Configuration and explicitly mark the covered orders as notified. Confirmation saves stock, received status and selected notification marks together; cancelling saves none of them.

Opening WhatsApp never sends a message automatically or marks an order notified. Notification remains separate from delivery, with operator/time tracking and an awaiting-notification filter. Manually receiving a customer order also offers WhatsApp.

## Keep replenishment and product data clear

- Separate active replenishment work from completed history, and preserve text searches when changing status.
- Optionally include notes and customer names in printed, text-file and WhatsApp replenishment exports. Both options start unchecked; review the preview before sharing.
- Edit product families manually and preserve explicit clears.
- Exclude selected products from product sales statistics, including historical periods, without changing receipts, stock, payments or overall sales totals.
- Keep unknown-barcode feedback below the input and only offer catalogue fallback for matching barcodes.
- Disable Java2D Metal rendering on macOS to avoid rendering problems.

## Upgrading from 3.5.0

Back up the shop database before upgrading. This release applies migrations **V66** (product-statistics exclusion) and **V67** (customer-order notification metadata) automatically.

Update all tills sharing the sales queue before using the new pickup workflow. Before rolling back, reconcile all empty pickup drafts and every pickup carrying manual-entry reminders: older versions cannot display those handoffs. Do not mix versions for this workflow or assume an older application can safely use the upgraded database without a tested restore plan.
