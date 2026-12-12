# Sell on account, accept returns and collect the balance

> **Release status:** This workflow is available in development builds from `main` and is intended for the next packaged release. Published version 3.2.0 does not yet include **Reduce account**. The screenshots and examples below come from the verified development version.

**Situation:** A customer takes goods on account, brings some back, or pays all or part of what she owes.

The customer has one account balance. A sale on account increases it; a return to the account or a payment reduces it. Payments reduce the account, rather than being allocated to one receipt. This balance is separate from gift-voucher balances and the paper loyalty card.

The screenshots show the Catalan interface with fictitious test data. The payment methods form one vertical list on the left; the selected method appears on the right.

## Sell goods on account

1. [Select the customer](customer-on-ticket.md) before completing the sale.
2. Scan or add the goods and check the quantities and total.
3. Press **Equals** to open payment.
4. Choose **Debt** in the payment-method list. Check the customer, current debt and debt limit. If the limit prevents the sale, ask a supervisor to review it.
5. Press **Confirm payment** to save the sale on account.

**Example:** Four €50 items produce a €200 sale. The customer owes €200 and no cash has been received.

![A €200 sale recorded on account, with the customer's debt limit and current balance](../../assets/credit-account/sale-on-account.png)

## Return goods to the account

1. Open **Edit sales** and select the original receipt.
2. Press **Refund** and obtain supervisor authorisation when requested.
3. In the lower table, select each returned item and use the refund-one, refund-line or refund-all action. The upper table contains the items being returned; check its quantities and negative total.
4. Press **Equals**. Choose **Reduce account**. It is preselected when the original sale included a payment on account.
5. Check **Account balance after return** and press **Confirm payment**.
6. Give the customer the refund receipt. It prints the balance after the return; a later reprint keeps that same historical balance.

**Example:** Returning €150 of the €200 sale leaves a debt of €50. No cash leaves the till.

![Reduce account preselected for a €150 return, leaving a balance of €50](../../assets/credit-account/reduce-account.png)

![Refund receipt showing the €150 account reduction and the remaining €50 debt](../../assets/credit-account/refund-balance.png)

**Reduce account** is available only when the receipt has a customer with debt greater than zero. Without a customer or remaining debt, use the normal voucher, cash or card refund. For an ordinary sale, voucher remains the default refund method. See [refunds and receipt corrections](refund-or-edit.md).

## Collect the full outstanding balance

1. On the sales screen, select the customer and open her sheet from the customer chip.
2. Check the **Debt** shown and press **Pay debt**.
3. Obtain supervisor authorisation when requested.
4. Select the payment method. For cash, enter the amount received in **Given** and check any change.
5. Press **Confirm payment**, then check the updated debt on the customer sheet.

**Example:** After the €150 return, collecting the remaining €50 brings the debt to zero.

![Customer sheet showing zero debt after collection of the remaining €50](../../assets/credit-account/account-settled.png)

## Collect only part of the debt

The same **Pay debt** action accepts a partial payment; there is no separate partial-debt screen.

1. Open the customer sheet and check that the debt is €50.
2. Press **Pay debt** and complete supervisor authorisation when requested.
3. Select **Cash** and enter **20** in **Given**.
4. Press **Confirm payment** directly, or press Enter from the amount field, to finish this €20 collection.
5. Check that the customer sheet now shows a debt of €30.

![Entering €20 to collect only part of a €50 debt](../../assets/credit-account/partial-payment.png)

![Customer sheet after the partial collection, with €30 still owed](../../assets/credit-account/partial-balance.png)

The add-partial-payment action is for combining payment methods within the same collection. Use it when you intend to add another method before confirming, as described in [mixed payments](split-payment.md). Confirm directly when the customer is paying only €20 today.

## Return more than the remaining debt

The account reduction cannot create a negative balance in the customer's favour. Any excess must be refunded separately.

1. Start the return and choose **Reduce account**.
2. Check the amount that will reduce the debt and the resulting zero balance.
3. Press the action to apply that reduction and refund the rest.
4. The selector returns to the normal refund methods with **Voucher** preselected. Check **Remaining**; select cash or card instead if that is the agreed refund method.
5. Press **Confirm payment**. For a voucher refund, give the customer the receipt containing the new voucher code.

**Example:** The customer owes €30 and returns €50 of goods. Apply €30 to the account and refund the remaining €20 as a voucher. The account ends at zero.

![After applying the €30 account reduction, a €20 voucher refund remains](../../assets/credit-account/voucher-remainder.png)

![Refund receipt containing the €30 account reduction, €20 voucher code and zero debt](../../assets/credit-account/refund-voucher.png)

**Undo last payment** becomes available after applying the first part if the split must be corrected. If another till changes the account before the return is saved, reopen the payment selector and review the current debt and split.

## Check the cash effect

| Movement | Account debt | Actual cash in the till |
| --- | ---: | ---: |
| Sell €200 on account | €200 | €0 |
| Return €150 to the account | €50 | €0 |
| Collect €50 in cash | €0 | €50 |

An account return is not a cash payout. A voucher issued for the excess is not a cash payout either. Cash collections and any agreed cash refund affect the actual drawer total. See [close and review cash](cash-closing.md).
