# Keep calendar day numbers visible

Captured: 2027-01-01

## Goal

Show every day number without ellipses in the shared date-range calendar.

## Context

Remove the forced 48 × 48 preferred size from day buttons. Let their natural
preferred sizes, the existing GridLayout and pack() determine the calendar size.
Retain the scale-aware touch-height minimum through RetailPOSTheme.touchHeight;
do not calculate text widths or change selection behaviour.

Consumers include report period selectors, cash closing, receipt search and
the sales ticket search panel. Preserve keyboard navigation and range highlights.

The user requested a local application launch for review before any commit,
push or pull request.

Decision (2027-01-01): after the standalone calendar preview, the user authorized
committing, opening a pull request and rebasing it into main once CI is green.
The unrelated development database mismatch is outside this fix.

## Done when

- All 42 visible day buttons retain their complete labels, including two-digit
  days, before and after changing the selection.
- Automated checks cover English, Spanish and Catalan, light/dark themes and
  enlarged fonts, retaining touch height and natural preferred sizing.
- Existing date-range and cash-closing tests pass.
- The updated calendar is launched for review before committing, independently
  of the database if the full development application cannot start.

## Verification

- `./gradlew spotlessApply` passed.
- Focused `SharedDateRangeTest` and `CashClosingTest`: 17 tests passed, zero
  failures or skips. The new calendar check covers three locales, both themes,
  15/19/23pt fonts, and initial/incomplete/complete selection states.
- `git diff --check` passed.
- Full POS launch with `dev-pg.properties` was attempted. Flyway validation
  blocks startup because this development database has migration 68 applied,
  absent from origin/main. No migration repair or database changes were made.
- A database-free preview of the actual modified ReportDateRangeDialog is
  provided for visual review. Full application startup remains blocked above.
- The standalone preview was launched and closed normally before the user
  authorized the commit and integration. Full POS startup was not verified.

## Shipped

- `ReportDateRangeDialog` uses natural preferred widths and the shared
  scale-aware touch-height minimum; GridLayout and pack() size the calendar.
- `SharedDateRangeTest` covers all 42 day labels without clipping in the locale,
  theme, font-size and selection-state combinations above.
