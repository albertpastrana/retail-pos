# Keep selected replenishment row visible

Captured: 2026-11-15

## Goal

Keep the replenishment or customer-order row selected and visible when opening
the detail panel changes the table to a narrower responsive layout.

## Context

Selecting a row near the bottom of a scrolled list opens the right-hand detail
panel. The reduced list width can increase row heights, moving the selected row
below the viewport. The list should make only the minimum scroll adjustment
needed after the responsive layout settles.

## Done when

- Selecting a row near the bottom of a scrolled list leaves that row visible
  after the detail panel opens and rows are resized.
- Existing selection, filtering, responsive layout, and multi-selection
  behaviour remains unchanged.
- Focused replenishment layout tests pass.

## Shipped

After opening the detail dock, the selected row is brought back into the table
viewport after responsive layout settles. An integration regression test covers
selection of the last row in a scrolled list of sixteen requests. The focused
replenishment layout tests pass after `spotlessApply`.

Live pointer, keyboard, resize, and display-scale verification remains a
manual follow-up on the supported POS screens.
