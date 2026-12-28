# Retail POS 3.6.2

**Return merchandise at its original price and preserve emojis in WhatsApp messages.**

Retail POS 3.6.2 corrects merchandise refund amounts and the handoff of prefilled WhatsApp messages.

## Preserve original merchandise prices on returns

Returns from Sales History, exchanges and customer accounts now use the original receipt's merchandise line prices and line-level discounts. Separate basket discounts and loyalty redemptions are no longer prorated into merchandise return prices, including partial and successive returns.

For example, an item sold at €29.95 returns at €29.95 even when the receipt also contains a separate loyalty redemption. Standalone discount lines are not automatically reversed. Quantity limits, links to original receipt lines and payment validation remain in place.

This changes new return calculations only: previously saved sales and returns are not rewritten.

## Preserve WhatsApp emojis

Prefilled pickup messages now open the direct WhatsApp endpoint, avoiding a short-link redirect that could replace valid emojis with replacement characters. Accents, line breaks and other Unicode text are preserved.

Generic contact links are unchanged. Opening WhatsApp does not send automatically or mark an order notified. Emoji glyph rendering in the POS configuration field is unchanged.

## Upgrading from 3.6.1

Back up the shop database before upgrading. There are no new database migrations or automatic corrections to historical receipts in this patch.
