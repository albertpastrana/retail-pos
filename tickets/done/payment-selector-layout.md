# Keep payment methods in one aligned vertical column

Captured: 2026-12-12

Status: implementation verified for main integration after the user's preview review.

Related: `tickets/done/credit-return-to-account.md`

## Goal

The payment/refund dialog shows one stable vertical list of payment methods on
the left, the selected method on the right, and clear totals and footer actions.

## Context

- The user's running-preview screenshot shows the four refund methods wrapping
  into two columns, shifting the account-return panel to the right.
- The shared `JPaymentSelect` uses a left `JTabbedPane` with the default wrapping
  policy. A short refund panel does not reserve enough height for all methods.
- Use a single-column tab policy and content-derived preferred height, including
  enough room for every payment method and touch-sized rows.
- Verify all shared selectors: normal sale, customer collection and refund,
  including original credit-sale preselection and partial-refund continuation.
- Continue on the existing uncommitted `feat/credit-return-to-account` preview;
  preserve other local work. Remote refs were fetched. Newer release-note changes
  overlap the local credit files, so do not overwrite/stash them for a branch move.

## Done when

- All methods have the same left edge and form one non-overlapping vertical list.
- Every refund method is visible without wrapping or unnecessary scrolling.
- The account panel, total/remaining amounts and footer remain visible in English,
  Spanish and Catalan and in light/dark themes.
- Sale, collection and refund flows pass, with screenshots from the actual dialog.
- The user has reviewed the new screenshot/running preview.

## Implementation and verification

- `JPaymentSelect` uses `SCROLL_TAB_LAYOUT` for a single method column.
  Its preferred height reserves all tab rows, measuring the font and icons with
  scale-aware 48px touch minimums and explicit tab padding. The content remains
  to the right of that column.
- Undo remains visible but disabled until a payment has been added. This reserves
  its header space at `pack()` time: applying an account reduction no longer
  expands the header and clips the bottom method after switching to voucher.
- `CreditReturnUiTest` now runs with the application's actual FlatLaf themes,
  both light and dark, in English, Spanish and Catalan. It checks matching tab
  left edges, vertical order, visible touch-sized rows, non-overlapping content,
  account preselection, split/undo and customer-sheet partial collection.
- The pre-fix test reproduced the wrapping: Card started at x=181 while the
  earlier methods started at x=5. The corrected test and full E2E pass.
- `CreditReturnEndToEndTest` applies the same layout assertions to real sale,
  refund and collection dialogs, including the voucher remainder after a split.
  Its keyboard driver now retains the requested target while redispatching Swing
  events, rather than losing keystrokes to transient macOS focus changes.
- `./gradlew visualE2eTest verifyTestLaneCoverage spotlessCheck` passes. Updated
  images include `build/reports/credit-return-e2e/12.png` and `30.png`; the isolated
  manual preview has been relaunched with the current classes.

## Shipped

Carried into the clean latest-main integration branch with the credit-return
feature, following the user's request to integrate it after reviewing the preview
and screenshots. The shared UI test passes in all three languages and both themes;
the 32-step E2E passes with the same method-column assertions at every payment
capture, including the voucher remainder after applying an account reduction.
