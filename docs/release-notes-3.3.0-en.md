# Retail POS 3.3.0

**Return goods to the customer account. Settle a visit in one place. Open Retail POS as a Mac app.**

Retail POS 3.3.0 connects sales on account, returns and collections, makes cash closing clearer and adds a native macOS application alongside the portable packages. The release notes are available offline in English, Catalan and Spanish.

## Return goods without paying out debt as cash

Choose **Reduce account** when an indebted customer returns goods. It is preselected for a return from a sale that included payment on account. A €150 account return against a €200 debt leaves €50 owed, without taking cash out of the drawer.

An account reduction cannot create a balance in the customer's favour. If the return exceeds the remaining debt, apply the reduction up to zero and refund the excess separately, with voucher selected by default and cash or card available according to permissions. The refund receipt and later reprints retain the account balance at the time of the return.

## Review the account and settle a visit

The customer sheet's **Account** tab shows the balance, debt limit and movements, with running balances and paid or pending credit sales. Collect all or part of the debt, preview the remaining balance and print a collection receipt or account statement. Payments reduce the shared account balance; they are not allocated to individual receipts. A discrepancy between the stored balance and the movement total is reported rather than silently repaired.

From **Settle visit**, review pending items, choose return quantities and collect the full remaining balance, a partial amount or nothing. Items are kept by default. Each sale's linked refund and the optional collection are saved together: a failed operation does not leave part of the visit recorded. Returns restore stock through the normal refund flow, and the screen also handles returns that exceed the debt.

Existing permissions and supervisor approval still apply. The balance and pending items are checked again before saving; if another till has changed them, refresh and review the operation. Card payments and refunds are performed on the separate bank terminal and recorded in the POS, not processed by an integrated banking connection.

## Close the till with clearer figures

The redesigned cash-closing screen separates payment information and drawer cash and gives a clearer unopened-session state. Sales and returns on account do not count as cash received or paid out; actual cash collections and cash refunds do.

Returns, exchanges and receipt corrections also handle original discounts, loyalty values, linked refunds and closed cash sessions more consistently. Category sales bases are counted once when a receipt has compound taxes.

## Choose categories and apply the price you entered

Product-management filters, the sales product finder and the batch category editor now use the hierarchical category picker. Search stays within the current category level. A filter can be cleared to show all categories, and choosing a parent includes its descendants. Batch assignment keeps a separate no-change option and allows choosing a parent.

Manual batch price edits now override brand pricing rules. Fixed prices, percentage changes and absolute adjustments apply to rule-priced products too, including a simultaneous category change. Preview, conflict handling and undo remain available.

## Install a native Mac application

Intel and Apple Silicon Macs now have architecture-specific DMGs containing **Retail POS.app**. Open the disk image, copy the app to Applications and launch it from Finder or the Dock. Java 21 is included; no separate Java installation or terminal command is needed to run it. Portable packages remain available for Windows, Linux and both Mac architectures, also with Java 21 included.

**The macOS app is unsigned and not notarized.** It is not a Developer ID-approved distribution, and Gatekeeper may block a downloaded copy. Native launcher verification does not establish Gatekeeper acceptance.

For native-app updates, use the release notification or download page, quit Retail POS and replace the whole app using the new DMG. The portable archive replacement updater is not offered for this layout. Configuration and databases remain external; native-app logs are under `~/Library/Logs/Retail POS/`.

## Updating from 3.2.0

This release adds migration **V64**, recording the original sale for new linked refunds on Derby, MySQL and PostgreSQL. Historical refunds keep their original-sale link empty; it is not reconstructed automatically.

**Upgrade all terminals together; do not mix old and new writers.** Stop every till and other database writer, take and verify a usable database backup, replace all old application copies and disable old launchers. Prevent older clients from reconnecting, changing their database access if they cannot be removed. Run the migration once, then restart only updated tills after checking that V64 succeeded and no old writer can resume. Do not start linked returns before this cutover is complete.

Keep the previous application and matching pre-update backup. Before the first live V64 transaction only, a failed cutover can restore that backup with all writers stopped and restart the matching previous release. Never run an older application against the live V64 database.

After any live V64 transaction, recovery must preserve the new state. Stop all writers and preserve a consistent copy of the current V64 database, available database recovery logs and external bank-terminal transaction/batch reports. Recover forward on V64 by repairing the deployment or recovering the latest consistent V64 backup with available redo. Reconcile committed POS receipts, cash sessions, customer balances, stock, issued/redeemed vouchers and external terminal outcomes before trading again or retrying a collection/refund. An absent or ambiguous POS receipt is not permission to repeat a bank-terminal operation. Restoring the pre-update snapshot after live use is not a supported state-preserving downgrade: it loses later activity and does not undo external money movements or vouchers. Keep writers stopped until the retained activity is recovered and reconciled.
