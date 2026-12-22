# Customer list access from sales

Captured: 2026-12-22

Related: `tickets/done/customer-on-ticket.md`

## Goal

Sales roles can open the existing customer list from the left navigation, as administration roles can.

## Context

The customer panel is already registered in the main menu, but default sales-role templates do not grant its panel permission. The employee role has shipped as role ID `2`; preserve its existing customized permissions while adding customer-list access to installed databases. Keep the existing customer panel and customer sheet; do not create a second customer screen.

## Done when

- The existing Customers menu entry is available to default Seller and Employee roles and is granted to the installed employee role without replacing other permissions.
- The same panel remains available to manager and administrator roles.
- Role permission coverage verifies the customer panel permission in the sales-role templates.

## Shipped

Added customer-list access to the default Seller and Employee templates and to installed employee role ID `2` with migration V65, preserving its other permissions. Updated role-permission and migration integration coverage.
