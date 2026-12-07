# Make embedded-amount barcode formats explicit

Captured: 2026-12-07

## Goal

Scanning a product must not silently become an external ticket or variable-price
sale merely because its code begins with a fixed prefix.

## Context

Implements step 2 of the local hard-coded-business-rules audit, independently of
the family/model PR. The old Enter handler interprets 13-character `250` and
`210` codes before looking up products.

Decisions:

- Registered full codes and aliases keep normal product price/quantity semantics.
- A complete code found in the fallback catalogue uses the normal import flow,
  including cancellation; do not sell a fallback row without importing it.
- Only otherwise may an explicitly configured embedded-amount format apply.
- Both formats are disabled by default. Local terminal bootstrap properties
  `scanner.embedded.ticketPrefix` and `scanner.embedded.pricePrefix` optionally
  specify distinct three-digit prefixes. This deliberately does not add schema or
  configuration UI: these device-integration settings remain local and survive
  configuration-file saves.
- Supported layout is EAN-13: 3 prefix digits, 4 item/ticket digits, 5 amount
  digits in cents, 1 valid check digit. Invalid input is ordinary product lookup,
  never a number-parsing exception or synthetic sale. Malformed/conflicting
  prefix configuration disables the affected formats with generic logging.
- Existing explicit receipt barcodes and scanner-space/payment behaviour remain.

## Done when

- Tests cover full product/alias precedence, fallback precedence, disabled and
  enabled formats, custom prefixes, checksum/non-digit/length rejection and
  conflicting configuration.
- An actual sales-panel Enter event with a `250`/`210` product code adds the
  registered product with its stored price rather than the encoded amount.
- Local configuration persists both optional keys and documentation explains
  enabling legacy formats and the default behaviour change.
- Formatting, relevant scanner/configuration tests and broader checks pass;
  manual physical-scanner acceptance is recorded separately.

## Verification

- `EmbeddedBarcode` resolves complete registered codes/aliases before optional
  device formats and defers known full fallback codes to normal import.
  `JPanelTicket` uses it from its existing Enter handler. `AppConfig` persists
  the two local opt-in keys. Operations documentation records the default
  behaviour change and how to enable legacy/custom prefixes.
- `./gradlew spotlessApply` and targeted format/configuration/scanner-space tests
  pass. Actual Swing Enter events exercise registered `250`/`210` products and
  barcode aliases at their stored prices in English, Spanish and Catalan, both
  with disabled and enabled formats. Additional Enter checks exercise unknown
  enabled ticket and variable-price formats, disabled formats and malformed input.
- Database-backed resolution verifies full fallback precedence. Unit coverage
  checks custom prefixes, checksum/length/non-digit rejection, configuration
  conflicts, zero/maximum encoded amounts and propagating lookup failures.
- Full `./gradlew ciCheck` passes with 321 registered methods, including all
  Derby/MySQL/PostgreSQL lanes. Fresh services belonged to `audit-barcodes`;
  containers and their volumes were removed afterwards.
- No labels or layout geometry changed. Physical scanner/device acceptance and
  an interactive complete fallback-import cancellation check remain pending;
  keep this ticket in todo until accepted.
- After PR #193 reached main with green checks and a clean final CodeRabbit
  review, GitHub could not automatically rebase #194 because of the test registry
  conflict. This change is republished from `origin/main` on
  `explicit-barcode-formats-main` as a replacement PR; #194 is superseded.
  Both lane entries are retained and `verifyTestLaneCoverage` now expects 323
  methods (317 model-branch methods plus six barcode methods).
- The combined checkout passes `spotlessApply`, targeted barcode/configuration
  tests, test-lane verification and full `ciCheck` with fresh disposable
  Derby/MySQL/PostgreSQL services. The `audit-barcodes` containers and volumes
  were removed afterwards. Final-head remote CI and CodeRabbit review are required
  before the user-authorized rebase merge.
