# Open WhatsApp from customer details

Captured: 2026-12-23

## Goal

Open a customer's WhatsApp conversation from their phone in customer details.

## Context

- Cover both customer details in Customers and the customer sheet opened from sales.
- Use a shared secondary action, with no automatic message, database write, list action or debt reminder.
- Normalize formatting and international `+`/`00` prefixes. Spanish nine-digit mobile numbers starting with 6 or 7 use country code 34; other numbers require an international-format number (8–15 digits, no leading zero).
- Disable missing or malformed numbers. Format validation cannot establish whether the number has a WhatsApp account.
- If browser launch is unavailable or fails, show a localized explanation and a selectable link.
- Existing unrelated in-progress tickets and local untracked files are not part of this task.

## Done when

- Both customer detail surfaces show a keyboard-accessible, touch-sized Open WhatsApp action near the phone.
- A click opens only the normalized HTTPS wa.me link; empty and malformed phones disable it.
- English, Spanish and Catalan labels and fallback messages are provided.
- Automated normalization, action and layout checks pass; untested live browser handoff is documented.

## Shipped

- Shared `src-pos/com/openbravo/pos/customers/CustomerWhatsApp.java` button used in `CustomerSheet.java` and `CustomersPanel.java`.
- In the Customers Data tab, the button sits directly below the phone to preserve the two-column form at compact widths. In the sales sheet, it sits beside the phone. Phone edits immediately refresh the destination without saving customer changes.
- EN/ES/CA strings in `locales/pos_messages{,_es,_ca}.properties`; new tests registered in `build.gradle.kts` (test-lane count updated from 362 to 367).
- Automated verification: `./gradlew spotlessApply`; full `fastTest` (223 tests, zero failures); `derbyTest --tests 'com.openbravo.pos.forms.CreditReturnUiTest'` (one test covering both themes and three languages); `check`; `verifyTestLaneCoverage`; `git diff --check`.
- Tests cover phone formatting, invalid/missing numbers, updated destinations, explicit click handoff with an injected opener, failure dialog with selectable URL, focusability and Space binding. Button text/touch size checked at 100/125/150/200% in both themes and all three languages.
- Customer Data-tab offscreen captures: `build/reports/customer-whatsapp/` at 900/1200/1600px, both themes, EN/ES/CA. Inspected CA light 900px and ES dark 1200px. Customer sheet tests cover valid/invalid/missing phones and existing payment/resize flow.
- Manual live WhatsApp/browser handoff, physical keyboard/touch focus traversal and actual workstation display scaling were not exercised. Full database-service CI was not run locally; no migration or schema changes.
- macOS AWT emitted native null-peer accessibility warnings during the UI run; assertions passed. Existing Gradle/Java deprecation warnings remain.
