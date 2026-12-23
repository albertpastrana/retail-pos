# Open WhatsApp from customer details

Captured: 2026-12-23

## Goal

Open a customer's WhatsApp conversation from their phone in customer details.

## Context

- Cover both customer details in Customers and the customer sheet opened from sales.
- Use a shared secondary action, with no automatic message, database write, list action or debt reminder.
- Review update: use a compact icon-only WhatsApp button immediately to the right of the phone in both surfaces, not a full-width text action below it. Keep the localized action name as tooltip/accessibility label. A 32-logical-pixel secondary button is intentional to align with the phone field; it is not a primary/touch-payment action.
- Normalize formatting and international `+`/`00` prefixes. Spanish nine-digit mobile numbers starting with 6 or 7 use country code 34; other numbers require an international-format number (8–15 digits, no leading zero).
- Disable missing or malformed numbers. Format validation cannot establish whether the number has a WhatsApp account.
- If browser launch is unavailable or fails, show a localized explanation and a selectable link.
- Existing unrelated in-progress tickets and local untracked files are not part of this task.
- CI follow-up: the real browser-failure dialog test requires a display. Run it in the existing Xvfb-backed Derby lane, keeping the other four WhatsApp tests in headless fastTest. Do not skip the dialog test or weaken its assertions.

## Done when

- Both customer detail surfaces show a keyboard-accessible, compact icon-only WhatsApp action immediately to the right of the phone.
- A click opens only the normalized HTTPS wa.me link; empty and malformed phones disable it.
- English, Spanish and Catalan labels and fallback messages are provided.
- Automated normalization, action and layout checks pass; untested live browser handoff is documented.

## Previous verification (before icon-only review update)

- Shared `src-pos/com/openbravo/pos/customers/CustomerWhatsApp.java` button used in `CustomerSheet.java` and `CustomersPanel.java`.
- In the Customers Data tab, the button sits directly below the phone to preserve the two-column form at compact widths. In the sales sheet, it sits beside the phone. Phone edits immediately refresh the destination without saving customer changes.
- EN/ES/CA strings in `locales/pos_messages{,_es,_ca}.properties`; new tests registered in `build.gradle.kts` (test-lane count updated from 362 to 367).
- Automated verification: `./gradlew spotlessApply`; full `fastTest` (223 tests, zero failures); `derbyTest --tests 'com.openbravo.pos.forms.CreditReturnUiTest'` (one test covering both themes and three languages); `check`; `verifyTestLaneCoverage`; `git diff --check`.
- Tests cover phone formatting, invalid/missing numbers, updated destinations, explicit click handoff with an injected opener, failure dialog with selectable URL, focusability and Space binding. Button text/touch size checked at 100/125/150/200% in both themes and all three languages.
- Customer Data-tab offscreen captures: `build/reports/customer-whatsapp/` at 900/1200/1600px, both themes, EN/ES/CA. Inspected CA light 900px and ES dark 1200px. Customer sheet tests cover valid/invalid/missing phones and existing payment/resize flow.
- Manual live WhatsApp/browser handoff, physical keyboard/touch focus traversal and actual workstation display scaling were not exercised. Full database-service CI was not run locally; no migration or schema changes.
- macOS AWT emitted native null-peer accessibility warnings during the UI run; assertions passed. Existing Gradle/Java deprecation warnings remain.

## Shipped

- Review update supersedes the original below-phone text-button layout above: both surfaces now use the same compact, square, icon-only button to the right of the phone. Phone field keeps the remaining width.
- Added the theme-aware WhatsApp SVG mark from Simple Icons (CC0), loaded through `PosIcons.whatsApp()`. No screen-local brand colour or bitmap scaling.
- Localized Open WhatsApp action retained as tooltip, accessible name and fallback-dialog title. Invalid phones keep the localized explanation. Browser handoff/normalization behaviour unchanged.
- Intentional secondary-control geometry: minimum 32 logical px, square, sized to icon/content and scaled by FlatLaf, rather than the former full-width 48px text action.
- Updated automated tests cover icon presence, no visible text, translated accessibility/tooltip, square compact size and Space binding at 100/125/150/200%, plus same-row right-of-phone geometry at 900/1200/1600px. Customer sheet tests locate the action by accessible name.
- PASS after review update: `./gradlew spotlessApply`; customer fast tests; Derby `CreditReturnUiTest`; full `./gradlew fastTest check verifyTestLaneCoverage` (223 fast tests, zero failures). Offscreen captures regenerated and inspected CA light 900px and ES dark 1200px.
- Live browser/WhatsApp handoff and physical keyboard/touch tests remain untested, as documented above.

### CI display-lane correction

- Reproduced CI failure locally with `JAVA_TOOL_OPTIONS='-Djava.awt.headless=true' ./gradlew fastTest --tests 'com.openbravo.pos.customers.CustomerWhatsAppTest.browserFailureShowsSelectableLink'`: `HeadlessException`.
- Corrected only the method-to-lane assignments in `build.gradle.kts`: four headless-compatible WhatsApp tests remain in `fastTest`; the real fallback-dialog test runs in `derbyTest`, already launched by CI with `xvfb-run`. No production changes, skipped dialog coverage, or reduced assertions.
- PASS: `JAVA_TOOL_OPTIONS='-Djava.awt.headless=true' ./gradlew verifyTestLaneCoverage fastTest` (222 tests, zero failures, five existing skips).
- PASS: `./gradlew derbyTest --tests 'com.openbravo.pos.customers.CustomerWhatsAppTest.browserFailureShowsSelectableLink' check` (dialog test executes, no skip/failure).
- Total test inventory remains 367, with each test assigned to exactly one lane. Remote CI must be green before the authorised rebase merge.
