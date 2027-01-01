# Sell on account, accept returns and collect the balance

**Situation:** A customer takes goods on account, brings some back, or pays all or part of what she owes.

The customer has one account balance, with a separate pending amount for each sale. A sale on account increases it; an account return or collection reduces it. **Collect or return** applies only to the ticket you choose, leaving other tickets unchanged. This balance is separate from gift vouchers and the paper loyalty card.

## Sell goods on account

1. [Select the customer](customer-on-ticket.md), add the goods and check the total.
2. Press **Equals** and choose **Debt**.
3. Check the customer, current debt and debt limit. If the limit prevents the sale, ask a supervisor to review it.
4. Confirm payment to save the sale on account.

**Example:** Four €50 items produce a €200 sale. The customer owes €200 and no cash has been received.

![A €200 sale on account using fictional data](../../assets/credit-account/sale-on-account.png)

## Open the account

Go to **Customers**, select the customer and open **Account**, or press the debt metric. This shows the balance, debt limit, movements and statement-print action.

Printing a statement reloads the account first, including collections or returns saved by another till since you opened it. If that read fails, nothing is printed; reopen the account and retry.

If a sale already has a customer, press the customer button and choose **View customer details**. The **Back to sale** bar retains the sale context; use it to recover the same ticket with its items and customer. If another till has taken the ticket, the POS warns you.

The other action, **Remove customer from sale**, only unlinks the customer from this ticket: it does not delete their record or the items. To change customers, remove the current one and press the customer button again to find another. Closing the dialog or pressing `Esc` leaves the sale unchanged.

If another till changes and parks that sale again, Back to sale refuses the changed version. Open Sales and review it in the parked tickets list before continuing. If the customer cannot be reloaded, the original return context is kept for retry.

While the customer requested from Sales is loading, account actions are unavailable; the previous customer's account cannot be printed or collected. If pending customer edits defer the request, save or cancel them. Explicitly selecting a customer from the list switches away from the request.

After a load error, select the customer again in the list. If a refresh or filter removes the selected customer, the detail clears rather than opening another account automatically; select the next customer explicitly.

In Simple ticket mode, opening Sales normally also restores that draft. Starting a new sale or leaving the operator session asks for confirmation before discarding its items; cancel to keep the draft.

If **Back to sale** fails in Simple mode, **Recover items without customer** offers a separate confirmation. It restores the items without using stale customer data and makes no payment or account change. Current taxes without a customer apply: review the total and select a customer again if needed. Cancelling leaves the original draft available for retry. This recovery does not detach shared parked tickets.

Normal restoration also checks current taxes before taking back a parked sale. A changed tax result leaves the parked sale and original return context untouched for review.

Movements show a `dd/MM/yyyy` date, receipt `#number` or `Rnumber` for returns, amount and balance. **Paid** means that sale's debt is covered; **Pending** shows what remains. Status can be blank for collections and returns.

## Collect all or part of the debt

Illustrations use fictional data. Displayed currency follows the configured locale.

![Integrated cash collection](../../assets/account-screen/en-collection.png)

1. From Account, press **Collect or return**. If several tickets are pending, select one by its number, date and pending amount, then press **Collect or return**. Nothing is selected initially. With only one pending ticket it opens directly. Payment uses the existing screen, not another window.
2. Leave every item on **Keeps** if this is only a collection.
3. Under **Pay now**, leave the full amount or type what the customer pays today. The keypad writes to the field with the dark border; touch a field to activate it.
4. Choose **Cash**, **Card**, **External voucher** or **Voucher**, as permitted by the role. Validate **External voucher** with its issuer before recording it. **Voucher** is a POS-issued gift voucher and requires its code.
5. For cash, leave **Cash received** empty for exact payment, or enter the money received and check **Change to return**. An amount below the collection blocks confirmation and explains why.
6. Review **Left on ticket** and press **Collect [amount]**.

**Example:** With €200 owed, collecting €20 without selecting returns leaves €180. Enter **20** in **Pay now**, not in **Cash received**.

All amounts and items on the payment screen belong to the selected ticket.
For example, with tickets of €40 and €60, choosing and collecting the €60 ticket
leaves the €40 ticket pending. Partial collections are also assigned to the chosen
ticket and retain that assignment after reopening the account. To work on another
ticket, return to Account and open **Collect or return** again.

Historical payments keep the previous linked-return/oldest-first distribution;
the update does not infer which ticket an operator intended to collect in the past.

## Collect only part of the debt

Follow the same collection steps, replacing **Pay now** with what the customer pays today. Review **Left on ticket** before confirming. **Cash received** records the money handed over to calculate change, not the partial collection amount.

For a POS-issued **Voucher**, enter or scan its **Voucher code** and set **Pay now** to the amount to redeem. Confirmation checks its current balance; if it is insufficient, the available balance is shown and nothing is saved. The remaining voucher balance stays available. **External voucher** is a separate tender redeemed with its issuer; it does not consume a POS gift voucher.

**External-voucher reconciliation:** the POS does not contact the issuer, store its redemption reference or reverse it automatically. Before any issuer redemption, retain its reference/receipt outside the POS with the customer, amount, date/time and till. After a successful save, add the POS receipt number. If saving fails, is cancelled or is interrupted, **stop: do not redeem again or blindly reopen and retry**. With a supervisor, compare that reference in the issuer's records with the customer's POS movements and receipts. If the POS receipt exists, do not collect again. Otherwise confirm the issuer's status: reverse only if the issuer supports and confirms it, or use the existing redemption once only after the supervisor establishes it has not already been recorded. If either side is uncertain, leave the operation pending for reconciliation. Reopening does not reconcile the issuer transaction.

![Collection using a POS gift voucher code](../../assets/account-screen/en-paper-voucher.png)

### Combine payment methods in one receipt

1. Choose the first method and enter its share in **Pay now**, including the voucher code or cash received when applicable.
2. Press **Add payment**. This only prepares the part: no voucher balance or account debt is changed and no bank-terminal operation is requested.
3. Choose the next method and amount. Repeat **Add payment** for further parts; **Undo last** puts the latest prepared part back into the editor.
4. Review the prepared totals and current part, then confirm. All parts and any returns save in one transaction. Card authorisation and terminal completion are requested only at final confirmation.

![Prepared mixed payment with a single final confirmation](../../assets/account-screen/en-mixed.png)

![Collection using an external voucher](../../assets/account-screen/en-voucher.png)

![Collection without return permission](../../assets/account-screen/en-no-return-permission.png)

A seller session asks for supervisor authorisation on confirmation. For card payments, complete the transaction on the separate bank terminal when prompted, then confirm completion; the POS has no bank connection. If payment is blocked, the reason appears beside confirmation. Leave administration mode to collect; select a seller in Sales if one is missing.

## Return items and collect the remainder

1. Press **Collect or return** and choose the ticket containing the returned goods if several are pending.
2. Single-unit lines have a **Keeps | Returns** selector. The dark option is selected; **Keeps** is the initial choice. Choose **Returns** only for goods being brought back. This defaults to the whole unit; for a fractional return, edit the quantity that appears below. For multi-unit or fractional lines, use the quantity controls in the next step.
3. For a line with multiple or fractional units, use **− / +** or touch the quantity and enter it with the keypad. Check **Returns n of total**; decimal quantities such as `0.25` are supported.
4. Review **Returned value** and **To pay**. **Pay now** updates to the remaining debt.
5. If debt remains, choose **Pays in full**, **Not paying today**, or enter another amount.
6. Choose the tender and press **Save return** or **Save return and collect [amount]**, as shown.

**Example:** Debt €200, goods returned €150 and collection €50: the account ends at zero and the goods return to stock.

![One item selected for return, with the remaining collection](../../assets/account-screen/en-return.png)

Without return permission, the item list is hidden but authorised collections remain available. To inspect an original receipt or make a return outside this flow, see [refunds and receipt corrections](refund-or-edit.md).

Plain collections require the selected tender's permission and supervisor approval in seller sessions, not full-sale permission. Item returns retain their additional full-sale and receipt-return permissions.

Collecting or returning also requires permission to open Sales or receipt correction. Access to Customers alone still allows viewing the account and printing its statement, but does not grant collection authority.

Receipt-history access alone does not count as correction authority: that route additionally requires permission to edit or refund a receipt.

That task permission is the collection gate in Customers: a receipt-correction-authorised collector does not also need an eligible correction receipt open. Collection still checks the current account and cash session transactionally and retains tender, seller and supervisor controls; it does not correct a receipt.

The account shortcut belongs to ordinary Sales, not receipt correction. Finish or cancel an unfinished correction before opening Customers separately.

## Return more than the remaining debt

If selected returns exceed the **selected ticket's pending amount**, **Pay now** becomes zero and the excess can be refunded by **Voucher** (the initial choice), cash or card, subject to permissions. The excess does not pay down another ticket.

**Example:** Debt €30 and returns worth €50: the account ends at zero and €20 is refunded using the chosen method. Give the customer the receipt; an issued gift voucher's code appears there.

![Excess return with voucher preselected](../../assets/account-screen/en-excess.png)

## After confirmation

The POS returns to Account with updated balance and movements. Before confirming, **‹ Account for [name]** returns without saving. If another till changes the account or returnable goods, reopen the operation and review the amounts.

If printing fails after saving, do not repeat the collection or return. Check the movements and print the account statement as a summary. Sales and refund receipts can be reprinted from history; the statement is not a copy of the original collection receipt.

## Check the cash effect

| Movement | Account debt | Actual cash in the till |
| --- | ---: | ---: |
| Sell €200 on account | €200 | €0 |
| Return €150 to the account | €50 | €0 |
| Collect €50 in cash | €0 | €50 |

An account return or voucher issued for excess is not a cash payout. Cash collections and refunds affect the actual drawer total. See [close and review cash](cash-closing.md).
