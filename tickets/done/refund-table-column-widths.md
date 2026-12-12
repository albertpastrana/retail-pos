# Keep refund tables readable at the available window width

Captured: 2026-12-12

Status: implementation verified for main integration after the user's preview review.

Related: `tickets/done/credit-return-to-account.md`

## Goal

Use the available refund-screen width and show numeric values without ellipses
in both the returnable-items table and the active refund ticket above it.

## Context

- The user reproduced both problems in the running credit-return preview.
- `JRefundLines` adds its table/action wrapper to `BorderLayout.WEST`, leaving
  unused space to its right. It should expand in the centre with actions on the
  right and the table taking the remaining width.
- Both tables use `JTicketLines`, whose numeric preferred widths are too small
  for formatted currency, negative totals, units and tax. Derive their widths
  from actual rendered headers/data and give remaining space to the article.
- Preserve selection, refund-one/line/all actions, scrolling, colours and money
  values. Very narrow windows may scroll rather than hide monetary information.
- Continue the existing uncommitted feature preview on
  `feat/credit-return-to-account`. Remote refs were fetched; switching to a new
  branch at current `origin/main` is blocked by existing local credit changes
  overlapping newer release-note changes. Preserve that work rather than stash,
  overwrite or combine it with the layout correction.

## Done when

- The lower refund table fills the space left of its action buttons on resize.
- Price, units, tax and total remain fully readable in both tables, including
  negative amounts and larger formatted values.
- English, Spanish and Catalan headers are readable; verify the shared normal
  sale table as well as refunds and capture the corrected refund screen.
- Refund actions and the credit-return end-to-end flow still pass.
- The user has reviewed the new screenshot before claiming the visual issue fixed.

## Implementation and verification

- `JRefundLines` now stretches its wrapper in `BorderLayout.CENTER`; action
  buttons stay on the right and the table takes the remaining width.
- `JTicketLines` measures actual rendered headers and values for all numeric
  columns. Their complete widths are reserved, including negative amounts,
  currency symbols, fractional quantities and translated headers; the article
  receives the remaining viewport. Widths refresh after row/font changes. Narrow
  viewports scroll horizontally instead of clipping monetary values.
- Shared call sites inspected: `JPanelTicket`, `JRefundLines` and `SimpleReceipt`.
  `RefundTablesLayoutTest` passes in English, Spanish and Catalan, at refund-panel
  widths 1024/1280/1536, shared-table widths 600/800/1200, table-font sizes
  100%/150%/200%, and a narrow scrolling viewport. It also checks the split-receipt
  wrapper. These font-size checks are not a claim of manual OS display-scaling
  verification.
- `./gradlew visualE2eTest verifyTestLaneCoverage spotlessCheck` passes. The real
  normal-sale and both refund tables are now checked for complete numeric values;
  the refund screen is additionally resized to 1024 and back to 1280 during E2E.
- Updated actual-screen capture:
  `build/reports/credit-return-e2e/11.png` (both refund tables), with the normal
  sale at `04.png`. The full gallery and ZIP were refreshed after the layout fix.
- The isolated manual preview has been restarted with the new classes, ready on
  the original €200 credit receipt. No real database was changed.

## Shipped

Included in the clean latest-main credit-return integration after the user's
request to integrate the reviewed feature and layout corrections. Shared normal
sale, active refund, returnable-item and split-receipt tables pass the three-
language renderer-width checks. The full desktop E2E passes and captures both
refund tables with complete numeric values; it also resizes the refund screen
between 1024px and 1280px without hiding amounts.
