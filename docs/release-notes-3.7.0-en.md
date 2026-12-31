# Retail POS 3.7.0

**Post received products now and leave unknown codes pending on the same receipt.**

Retail POS 3.7.0 adds partial goods receiving, easier supplier reassignment and accent-insensitive customer search.

## Post a receipt in parts

When a delivery contains known products and unknown codes, confirm the known lines without waiting for every product to be registered. Only those lines update stock and the stock diary, and they are removed from the open receipt after posting.

Unknown codes and their quantities remain on the same open receipt. Add the products to the catalogue, resolve the pending lines and post the remainder later, without posting the earlier lines again. A receipt containing only unknown products cannot be posted.

The review screen explains what remains pending and stays open after partial posting. Existing customer-order and explicit notification handling still applies to the products actually received.

## Change the supplier of an ordered request

In Administration → Replenishment, use Change supplier on an ordered request when the original supplier cannot deliver. Without an assigned supplier, the action says Assign supplier. Changing supplier preserves the request's status, customer, note and identity.

Received and delivered history remains protected. Bulk supplier assignment still applies only to pending requests.

## Find goods receiving and customers more easily

- The administration welcome screen now calls the common catalogue workflow Product and stock management, with guidance covering products, prices and received goods.
- Goods receiving appears as a separate searchable workflow under Stock for users with the existing access permissions.
- Replenishment and orders has a clipboard-list sidebar icon, distinct from the catalogue's box, in both expanded and compact menus.
- Customer name searches ignore accents and case in both Customers and the shared finder. Accented or unaccented queries find the same names without changing stored names, phone matching, active/debt filters or result ordering.

## Upgrading from 3.6.2

Back up the shop database before upgrading. This release adds no database migrations.

After partially posting a receipt, continue from its remaining pending lines rather than rescanning the already posted products. Physical stock has already been updated for those posted lines.
