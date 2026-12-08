# Share the date-range picker across reports and receipt search

Captured: 2026-10-01

Related: `tickets/in-progress/rebuild-management-reports.md`

## Goal

Allow a cashier or manager to select report and receipt-search dates from one
calendar dialog, with the complete selected interval visibly highlighted.

## Context

Decision (2026-12-08): reuse `ReportDateRangeDialog`, introduced by cash closing,
in product sales, payment sales, tax summary and `JTicketsFinder` (Edit sales →
Search). Cash closing retains the same dialog. Receipt search selects whole
days, including both endpoints via local midnight and an exclusive next-day
boundary. Its dates initially remain unrestricted; provide a clear action.
Apply both bounds together and restart the debounced search once. Cancel must
leave the filters unchanged. Preserve report presets, reset defaults and each
report's automatic/manual loading behavior. The welcome screen's planned custom
range is separate work.

Before this change, product sales, payment sales and tax summary used two
independent `JCalendarDialog` controls. Receipt search used two date/time fields.
Reuse the cash-closing calendar without a third-party dependency.

The new interaction should be:

- The first day click sets the start date.
- The second day click sets the end date.
- All days from start through end are highlighted, including both endpoints.
- The dialog exposes the selected start and end dates and confirms the range
  with an explicit action.
- Cancelling leaves the previously applied range unchanged.
- Selecting the dates in reverse order produces a normalized ascending range.

Keep the existing date-only semantics, localization, touch-sized controls, and
light/dark theme behaviour. The report query must continue treating the end
date as inclusive for the operator and as the next day boundary internally.

Cash closing was the first consumer. The component must now be shared by all
current date-range entry points listed above.

Do not add a date/time range picker, replace the project's calendar with an
external library, or change report query semantics as part of this ticket.

## Done when

- Payment sales, tax summary and receipt search use the same range dialog as
  product sales and cash closing, without paired single-date pickers.
- Receipt search starts unrestricted, can clear its range, includes the entire
  final day and excludes the next day's midnight.

- Product sales report presents one date-range control instead of separate
  start and end calendar controls.
- A user can select an interval in one dialog and sees every selected day
  highlighted across the visible calendar month.
- Start and end dates are clearly identifiable, including for a one-day range.
- Cancel, window close, and incomplete selection do not apply a partial range.
- Reverse-order selection results in the earlier date as start and the later
  date as end.
- Reset retains each report's existing default-period behavior.
- The control is usable with mouse, keyboard focus, and touch-sized controls.
- English, Spanish, and Catalan labels remain visible at supported window sizes.
- Light and dark themes use the shared design-system tokens for the range
  highlight and selected-day states.
- Unit or component tests cover one-day, multi-day, reverse-order, cancel, and
  incomplete selections.
- The report's inclusive end-date filtering remains covered by the relevant
  report tests.

## Implementation status (2026-12-08)

Implemented locally on `shared-date-range-picker`, started from freshly fetched
`origin/main`. ReportPeriodSelector now uses one range button; receipt search
uses the same dialog plus Clear dates. Cash closing keeps its existing usage.
Product sales retains immediate loading, while payment/tax reports retain Load.
New strings are present in English, Spanish and Catalan.

Passed:

- `./gradlew spotlessApply`
- Focused ProductSalesTest, SharedDateRangeTest and CashClosingTest runs.
- `./gradlew check verifyTestLaneCoverage fastTest derbyTest`
- Final focused rerun and `git diff --check` after import/height refinements.
- New modal Swing tests ran with zero skips: applying both dates, reverse order,
  incomplete/window-close and Escape cancellation, retained Load behavior,
  unrestricted/cleared receipt filters, and Europe/Madrid DST days (23/25 hours).
- Component layout checks for product/payment/tax reports at 1000px and receipt
  search at 800px, in English/Spanish/Catalan and FlatLaf light/dark.
- Existing cash-closing tests cover calendar highlighting and cross-month ranges.

The development POS was launched with `dev-pg.properties` for the operator's
manual review; startup reached application_ready and required no migration.
The operator authorized a pull request and integration after green CI and
CodeRabbit review on 2026-12-08.

Pending before closing the ticket: a recorded full walkthrough of Product
sales → Custom, Payment sales, Tax summary and Edit sales → Search, including
mouse/keyboard focus, resizing/display scales and all translated labels.
No comprehensive manual walkthrough is claimed. The ticket stays in todo for
that remaining verification. Existing unrelated untracked worktree files are
excluded from this change.
