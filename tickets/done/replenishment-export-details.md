# Optional notes and customer names in replenishment exports

Captured: 2026-12-27

Related: `tickets/done/sort-replenishment-export-by-brand-family.md`

## Goal

Allow administration users to include notes and customer names in replenishment
printouts, text files, and WhatsApp messages.

## Context

- Add independent "Include notes" and "Include customer name" checkboxes to the
  existing sharing dialog, both unchecked each time it opens.
- Apply both options to the editable preview shared by all three channels.
- Display non-empty chosen details on indented, labelled lines under each item.
  Never include customer phone numbers or seller details.
- Preserve filtering, catalogue ordering, selection, and status-change behaviour.
- Use existing entry data; no database changes or new export formats.
- Keep both touch-height checkboxes on one row so the packed dialog still fits
  the 750-pixel baseline height. Derive their width from translated content;
  CheckBox UI does not honour FlatLaf's minimum-height property, so its preferred
  height explicitly enforces the scale-aware 48-pixel touch target.
- Refresh the existing editable preview when options change, just as changing
  channel or scope already does. Do not retain manual preview edits across these
  changes.

## Done when

- Each option independently controls its detail in the preview for all channels.
- Default exports remain unchanged; empty details add no lines.
- English, Spanish, and Catalan labels are translated and fit the dialog.
- Automated formatter and dialog checks pass, including safe defaults, selection,
  channel changes, keyboard focus, and light/dark layouts.

## Shipped

- `ReplenishmentPanel` exposes independent opt-in checkboxes for notes and customer
  names, applied to the editable preview used by printing, UTF-8 text files, and
  WhatsApp. Each newly opened dialog resets both choices.
- `ReplenishmentOrderText` keeps the original safe format as its default and adds
  only selected, non-blank details on indented localized lines. Phone numbers and
  seller information are never generated.
- English, Spanish, and Catalan resources include the new controls and an updated
  reminder to review internal details before sharing.

### Verification

- Passed `./gradlew spotlessApply`.
- Passed `./gradlew check verifyTestLaneCoverage derbyTest --tests '*Replenishment*'`.
- After expanding dialog scale coverage, passed `./gradlew check
  verifyTestLaneCoverage derbyTest --tests
  com.openbravo.pos.inventory.ReplenishmentExportOrderTest --tests
  'com.openbravo.pos.forms.ReplenishmentModesLayoutTest.sharingDetailsStayOptInAcrossChannelsScopesLocalesAndThemes'`.
- Automated Swing coverage checks independent choices, unchanged safe defaults,
  reopening, all/selected scope, all three channels, editable previews, focusable
  controls and Space bindings, label fit, and 48-pixel scaled touch height.
  Layouts are rendered at packed and expanded widths in both themes, all three
  languages, and 100%, 125%, 150%, and 200% scales. Screenshots are under
  `build/reports/replenishment-screenshots/share-*.png`.
- Physical keyboard/touch use, real printing, and external WhatsApp delivery were
  not manually exercised. No real database was touched.
