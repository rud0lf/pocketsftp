# F032 Tablet two-pane layout

| Field | Value |
| --- | --- |
| Release | Later |
| Priority | P2 |
| Status | Draft |
| Depends on | [F006 Computer file browser](F006-computer-browser.md), [F009 Phone file browser and storage access](F009-phone-browser.md) |
| Modules | `:feature:browser` |
| Design screens | Not designed |
| PRD reference | PRD 5 |

## Summary

Show phone and computer side by side on wide screens.

## User story

As a tablet user, I want both sides visible.

## Scope

**In scope**

- Two panes on wide screens

**Out of scope**

- Drag and drop between apps

## User flow

1. Select in one pane and transfer to the folder open in the other.

## Requirements

- **F032-R1** Below the width breakpoint, keep the tabs.
- **F032-R2** The direction stays clearly labelled.

## Edge cases and errors

- Rotation or window resize keeps folders and selection.

## Technical notes

- Two instances of the pane state in `:feature:browser`.

## Acceptance criteria

- [ ] **F032-A1** Both panes work independently
- [ ] **F032-A2** Phone layout is unchanged

## Open points

- Needs a design.
