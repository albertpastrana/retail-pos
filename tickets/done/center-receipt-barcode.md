# Center ESC/POS receipt barcodes

Captured: 2027-01-02

Related: `tickets/in-progress/receipt-id-barcode.md`

## Goal

Center receipt barcodes on Epson ESC/POS printers, including the file transport,
without changing the alignment of the following receipt text.

## Context

The user reports off-center paper output on an Epson ESC/POS printer configured
in file mode. The shared ESC/POS barcode writer does not set justification.
Send ESC a 1 after the opening newline and ESC a 0 after the closing newline
for CODE128 and EAN13. Preserve payloads, height, human-readable text settings,
templates, and transport handling. Star already uses its own centering commands
and must remain unchanged.

## Done when

- Automated byte-stream checks verify centering before CODE128 and EAN13,
  unchanged payload and human-readable text settings, and left alignment after.
- Unsupported barcode types emit no commands; Star retains its own protocol.
- Formatting and the focused regression checks pass.
- Physical Epson paper verification is recorded as untested, not a delivery gate.

## Shipped

- `src-pos/com/openbravo/pos/printer/escpos/Codes.java` now brackets CODE128
  and EAN13 output with center/left justification, leaving transport and
  template handling unchanged.
- `BarcodeAlignmentTest` checks complete byte streams for sale/refund CODE128,
  both human-readable text positions, EAN13, unsupported types, inherited
  Ithaca/SurePOS/TMU220 profiles and unchanged Star commands. Registered in
  the fast test lane through `build.gradle.kts`.
- Passed `./gradlew spotlessApply`, focused barcode tests, and
  `./gradlew check verifyTestLaneCoverage fastTest`.
- Physical Epson/file-mode paper output has not been tested; no connected
  printer was available. No labels, translations, or Swing layouts changed.
