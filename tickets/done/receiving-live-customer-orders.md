# Show customer orders while receiving goods

Captured: 2026-12-31

Related: `tickets/done/receipt-whatsapp-notifications.md`

## Goal

Staff recognise customer-order products as soon as they scan or select them
during goods receiving, so they can set them aside before final review.

## Context

- Start from fetched `origin/main` at d7d7d141 in an isolated task worktree.
- Show an icon and explicit Customer order label on matching receipt lines.
  The selected/scanned product shows every matching customer and request note,
  including requests not covered by the incoming quantity.
- Follow-up decision: use Lucide `bookmark` for the scan-time badge and selected
  product details. Do not imply receipt/confirmation with a checkmark. Keep
  `ticket-check` unchanged for its existing payment/cash/customer-visit usages.
  Sidebar icon alternatives are discussion-only and outside this change.
- Reuse the read-only review matching rules: linked pending/ordered customer
  requests only, exact product identity, ordered first and oldest first.
- No popups, focus stealing, automatic messages, notification draft marks,
  stock changes or request status changes during scanning.
- Keep the existing final review, notification actions and posting validation.
- This intentionally supersedes the older ticket's “No scan-time indicators”
  decision; scan-time popups remain out of scope. No schema migration.
- Lookup failures must be visible, never presented as no customer orders.
- Fetch all receipt matches in one parameterised read per refresh, rather than
  adding a database round trip for every previously scanned product. Preserve
  product grouping and the existing per-product allocation/FIFO rules.
- Integration update (2027-01-01): rebase onto `origin/main` at 66d49c09.
  Preserve the newer per-request QUANTITY and stale-quantity validation; only
  include a request when its entire quantity fits the remaining incoming units.
  Keep the newer shared `PosIcons.SvgIcon` rendering contract for bookmark.
- Use two separate renderer labels so long product names cannot wrap over or
  hide the order badge. Derive row height and minimum product-column width from
  content and display scale; keep the existing seven table columns.

## Done when

- Scanning, repeated scanning, product search, selection, sorting, quantity
  edits and reopening a receipt show current customer-order indicators/details.
- Normal/unknown products do not inherit another line's customer details.
  Multiple customers, notes, insufficient units and failed lookups are covered.
- Scanning keeps keyboard/scanner focus and makes no order/notification/stock
  writes. Review/post behaviour remains covered by regression tests.
- Automated EN/ES/CA light/dark, resize and scale checks render the affected
  screen; formatting and focused regression checks pass.

## Verification

- `spotlessApply`, `spotlessCheck`, `verifyTestLaneCoverage` and `git diff --check`
  pass. Final full fast lane: 226 tests, one skipped, no failures.
- Final affected Derby regression run: 64 tests pass, covering replenishment,
  stock sessions/receiving, receipt notifications, customer pickup and message
  settings. The narrow nine-test receipt/receiving run also passes.
- Database-backed scan ActionEvents, repeated scans, product-search insertion,
  sorting, selection, quantity edits, resume and refreshed request statuses
  update the indicator and selected customers/notes. Scan-time checks never
  stage notifications or post stock. Existing transaction tests cover unchanged
  final review, partial allocation and stale-notification rollback.
- Bulk-query coverage verifies one read for several product identities, separate
  allocation, ordered-first/FIFO behaviour, duplicate product-line quantities,
  notes, empty/unknown-only receipts and exclusion of store/received requests.
- Rendered EN/ES/CA light/dark layouts at 1/1.25/1.5/2 scales, 600/980 logical
  pixels, plus the existing 320/600/850/980/1200 resize scenarios. Renderer
  assertions cover laid-out labels, untruncated badges and wrapped notes.
  The new English badge initially exceeded the 600px table budget; caption-sized
  type and a 16px icon fix this without hiding any of the seven columns.
- Inspected actual Catalan selected-product and narrow dark-screen captures:
  `build/receiving-ca-selected.png` and
  `build/reports/receiving-live-orders/ca-true-1-600.png`.
- Notices/details are non-editable and non-focusable; scanner ActionEvents and
  the existing focus-restoration path are preserved. No physical scanner,
  keyboard/touch test, live WhatsApp sending or real shop database is used.
- MySQL/PostgreSQL are not run locally; the existing cross-engine receipt test
  includes the new fields and multi-product lookup and will run in PR CI.
- Original-worktree untracked key/config files, password-helper scripts and
  unrelated tickets remain untouched and excluded.

## Shipped

Implemented on `feat/receiving-live-customer-orders` from fetched `origin/main`.
`StockReceivingPanel` shows persistent customer-order badges and read-only
selected-product customer/notes details while scanning. `StockSessionRepository`
reuses the review rules in one parameterised bulk read. EN/ES/CA resources and
the three existing receipt/receiving regression classes cover the behaviour.
Submitted in PR #251; awaiting review and CI, not merged.

## Bookmark follow-up

- Replaced the scan-time badge/detail `ticket-check` with the approved Lucide
  `bookmark`, through a new `PosIcons.bookmark()` accessor. Other ticket-check
  callers and both sidebar entries are unchanged.
- Added identical upstream SVGs to the design-system and runtime assets, with
  source attribution. Confirmed the runtime SVG is packaged in `retail-pos.jar`.
- `spotlessApply`, `spotlessCheck`, `verifyTestLaneCoverage`, full `fastTest`
  (226 tests, one skipped), the nine focused Derby receipt/receiving tests and
  `git diff --check` pass. Existing layout coverage renders EN/ES/CA light/dark
  at all four scales; inspected the updated actual Catalan selected-product
  capture at `build/receiving-ca-selected.png`. No physical input/device test.

## Integration review (2027-01-01)

- User approved merging PR #251 after review. Rebased onto `origin/main`
  66d49c09, retaining all newer quantity-aware receiving/posting/stale-draft
  protections and the theme-aware explicit-size `PosIcons.SvgIcon` renderer.
- The bulk preview now consumes each request's entire QUANTITY, matching the
  current posting rules. Additional coverage verifies oversized requests stay
  open, later fitting requests remain eligible, and covered requests consume
  their full quantity independently per product. Live details show requested
  quantities above one beside the customer.
- Kept both newer icon documentation and the bookmark attribution. Updated
  fixture schemas/constructors to carry quantity together with product ID/notes;
  no migration or unrelated application behaviour changed.
- `spotlessApply`, `spotlessCheck`, `verifyTestLaneCoverage` and
  `git diff --check` pass. Full fast lane: 253 tests, one skipped. Affected Derby
  regression subset: 70 tests pass. The focused receipt/receiving tests also pass.
  macOS emitted native AWT accessibility diagnostics; no test failed.
- Re-rendered the receipt screen in EN/ES/CA light/dark at the existing tested
  scales/sizes and inspected `build/receiving-ca-selected.png`. No physical
  scanner/touch/keyboard test or live database change.
- Awaiting fresh CI on the rebased PR before the approved GitHub rebase merge.
