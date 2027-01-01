# Partial card payment

Captured: 2027-01-01

## Goal

Let a cashier pay part of a sale by card and complete the same receipt with cash
or another card.

## Context

- Reuse the existing payment selector, prepared parts, undo and persistence.
- Add an editable card amount and the shared numeric keypad. Default to the
  remaining amount, with an explicit action to add a smaller part.
- Reject zero, negative, malformed and above-remaining sale amounts. Support
  decimal comma and dot. Keep full card refunds unchanged.
- The external terminal remains manual. Adding a part records a payment the
  operator has completed there; it does not integrate with the terminal.
- No schema changes and no deferred/unpaid sale balances.

## Done when

- A 50 EUR sale accepts 20 EUR by card then 30 EUR cash, or two card parts.
- Remaining balance and undo are correct; cancelling does not accept a receipt.
- Full card payments and full card refunds retain their existing behaviour.
- Invalid amounts cannot be executed, including calls bypassing disabled buttons.
- Automated checks cover English, Spanish and Catalan labels, keypad input,
  keyboard editing, layout and payment totals; relevant regression checks pass.
- Receipt/payment persistence and cash/card reporting are checked automatically.

## Shipped

- `PaymentPanelBasic` now offers the remaining card amount as selected, editable
  text with the shared touch keypad and an explicit add-card-payment action.
  Dot/comma decimals are accepted; invalid, zero, negative, excessive and
  overprecision sale amounts cannot execute. Refunds remain full and read-only.
- `JPaymentMagcard` handles invalid amounts without recording a payment.
- Added English, Spanish and Catalan amount/action/instruction/validation strings.
- Added `PartialCardPaymentTest` to `fastTest` and
  `PartialCardPaymentUiTest` to `derbyTest`.

### Verification

- `./gradlew spotlessApply fastTest derbyTest --tests
  'com.openbravo.pos.forms.PartialCardPaymentUiTest' --tests
  'com.openbravo.pos.forms.CreditReturnUiTest' --tests
  'com.openbravo.pos.forms.DataLogicSalesPaymentValidationTest' --tests
  'com.openbravo.pos.reports.CashClosingTest' --tests
  'com.openbravo.pos.forms.CustomerVisitUiTest'` passed. The full fast lane ran;
  the Derby lane was restricted to the listed regression classes.
- `./gradlew spotlessApply check derbyTest --tests
  com.openbravo.pos.forms.PartialCardPaymentUiTest` passed after adding real
  selector regression checks for card refunds and customer-account collections.
- Automated Swing coverage: card-first cash/card splits, remaining amount,
  undo, cancellation, invalid input, selection/replacement and touch keypad,
  full card refunds, partial account collections, both themes, all three
  languages, packed layouts and doubled component fonts.
- Derby persistence reloads both tender parts. Both receipt templates render
  and parse. Twelve accepted sales total 600: 180 cash and 420 card in both
  closing and payment-method reports; cancelled dialogs add no sale.
- Rendered payment-dialog captures: `build/reports/partial-card/`. Catalan
  light/dark captures inspected. Physical keyboard/touch, real printer and
  external terminal were not tested. Native focus ownership is asserted only
  when the desktop grants Java focus; selection and focus eligibility are
  always asserted.
- No schema changes and no real/remote database changes.
