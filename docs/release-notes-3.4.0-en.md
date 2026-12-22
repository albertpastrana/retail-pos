# Retail POS 3.4.0

**Open the customer list directly from the sales screen.**

Retail POS 3.4.0 gives Seller and Employee roles access to the existing customer list from the main navigation. Managers and administrators keep their existing access. The customer sheet and its account and visit workflows are unchanged.

## Find customers while serving a sale

Cashiers with the Seller or Employee role can open **Customers** from the left navigation and use the existing customer list and customer sheet. This makes customer lookup available without leaving the normal sales workflow for administration. Role permissions still determine access.

## Updating from 3.3.0

This release adds migration **V65**. On existing databases, it grants the customer-list permission to the installed Employee role while preserving its other customized permissions. The default Seller and Employee role templates also include this permission. The migration is applied automatically at startup; back up the shop database before upgrading.
