# Post known products from a receipt with unknown items

Captured: 2026-12-30

Related: `tickets/done/batch-stock-receiving.md`

## Goal

Let a stock user post known products from a delivery while keeping unknown
products and their quantities on the same open receipt for later resolution.

## Context

The current receipt rejects posting while any unknown code remains. Posting a
partial receipt must update stock and the stock diary only for known products,
remove only those posted lines, and leave the unknown lines in the open receipt.
The receipt can be posted again after unknown products are added to the
catalogue; no line may create duplicate stock movements. A receipt with no
known products must remain unposted.

## Done when

- Mixed known and unknown receipt lines post the known products without changing
  the unknown products' stock or losing their codes or quantities.
- The open receipt can be resumed, and later posting after resolving unknown
  products posts each remaining line once.
- The review screen says unknown products remain pending and permits posting
  when at least one valid known product is present.
- Automated integration coverage verifies partial posting, persistence, later
  resolution, and no duplicate stock movements.

## Shipped

Known receipt lines now post independently and are removed from the open
session; unknown lines retain their scanned code and quantity until resolved.
The review remains open after partial posting, with localized EN/ES/CA guidance.
Derby integration tests cover partial and later posting, no duplicate movements,
unknown-only rejection, review button availability, and existing notification
flows.
