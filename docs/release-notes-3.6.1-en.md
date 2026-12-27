# Retail POS 3.6.1

**Open Replenishment without freezes and keep the selected filter visible.**

Retail POS 3.6.1 fixes a recursive Swing layout error that could freeze Replenishment / Customer orders with a StackOverflowError. Selected status filters remain visible when opening or resizing the screen.

## Includes the 3.6.0 improvements

The 3.6.0 release was not published. Upgrading from 3.5.0 also brings:

- Customer accounts inside Customers: balances, movements, current statements, collections and returns, mixed payments including POS gift vouchers, and return to the same sale.
- Add to ticket for received customer orders in Standard/shared sales mode, requiring Sales and Replenishment permissions.
- Matching customer orders during stock receipt review, a configurable shared WhatsApp message and explicit notification tracking separate from delivery. Opening WhatsApp never sends automatically or marks an order notified.
- Active replenishment separated from history, preserved text searches, and optional notes/customer names in exports, both unchecked by default.
- Easier customer search and creation, clearer customer/cancel actions, manual product-family editing, product-statistics exclusions and barcode-feedback fixes.
- Java2D Metal rendering disabled on macOS to avoid rendering problems.

The bundled 3.6.0 history entry describes these workflows in more detail.

## Upgrade precautions

Back up the shop database before upgrading. An upgrade from 3.5.0 automatically applies **V66** (product-statistics exclusion) and **V67** (customer-order notification metadata). There are no additional database migrations compared with 3.6.0.

Update all tills sharing the sales queue before using order pickup. Orders become delivered when transferred to a ticket, not when paid; removing lines or cancelling the sale does not reopen them. Unresolved products require manual entry and carry saved reminders.

Before rolling back, reconcile all empty pickup drafts and every pickup carrying manual-entry reminders: older versions cannot display those handoffs. Do not mix versions for this workflow or use an older application against the upgraded database without a tested restore plan.
