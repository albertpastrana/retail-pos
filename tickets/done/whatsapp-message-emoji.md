# Preserve emojis in WhatsApp message handoff

Captured: 2026-12-28

Related: `tickets/done/receipt-whatsapp-notifications.md`

## Goal

Opening a customer pickup message in WhatsApp preserves emojis and other Unicode
text without sending anything automatically.

## Context

- The local database stores the reported hugging-face emoji correctly as
  U+1F917 / UTF-8 F0 9F A4 97, and the POS URL encoder preserves it.
- A read-only HTTP reproduction using a fictitious phone number confirms that
  `wa.me` redirects a correctly encoded emoji to U+FFFD in `api.whatsapp.com`.
- The user verified that linking directly to `https://api.whatsapp.com/send`
  preserves the emoji in WhatsApp on their Mac.
- Decision: use the direct endpoint only for nonblank prefilled messages. Keep
  existing phone validation, generic contact links, browser fallback and
  notification state semantics unchanged.
- Fixing emoji glyph rendering in the Swing configuration field is out of scope.
  No database changes, automatic sending or release publication.

## Done when

- Prefilled links target `api.whatsapp.com/send` directly with the normalized
  phone and losslessly encoded message, including the reported emoji.
- Missing/invalid phones and null/blank messages retain their existing behavior.
- Focused link and notification-flow regression checks pass, as do formatting
  and test-lane coverage checks.

## Verification

- PASS: `./gradlew spotlessApply`.
- PASS: focused `fastTest` for phone normalization and direct prefilled links.
  Regression assertions cover the exact U+1F917 encoding, EN/ES/CA text, accented
  characters, newlines, reserved query characters, variation selectors and ZWJ
  emoji sequences; invalid phones and null/blank messages retain their behavior.
- PASS: targeted `derbyTest` for `ReceiptNotificationsUiTest`,
  `ReplenishmentCustomerWhatsAppTest`, `ReceiptNotificationIT.derby` and
  `CustomerWhatsAppTest.browserFailureShowsSelectableLink` (13 tests, no skips
  or failures). The receipt-summary handoff preserves the emoji without marking
  notification state. Generic customer/replenishment contact routes and the
  selectable browser-failure fallback remain covered.
- PASS: `./gradlew spotlessCheck verifyTestLaneCoverage fastTest check`
  (226 fast tests, one existing skipped test, no failures).
- The Mac AWT accessibility layer emitted native null-peer diagnostics during
  the display-lane tests; all assertions completed successfully.
- Inspected shared message call sites in replenishment, stock-receiving review
  and the receipt notification summary; all reuse `CustomerWhatsApp.linkFor`.
- The direct link was manually verified by the user in WhatsApp on their Mac
  before implementation. No real messages were sent by automated tests; a live
  browser handoff from the rebuilt application and Windows were not exercised.
  Full database-service CI was not run locally; no schema or data changes.

## Shipped

- `CustomerWhatsApp.linkFor(phone, message)` bypasses `wa.me` for nonblank
  messages, retaining normalized recipients and UTF-8 URL encoding.
- Added fast regression coverage and its test-lane registration, and extended
  the receipt-summary handoff test with the reported emoji/direct endpoint.
- Generic contact links and the Swing configuration field font are unchanged.
