# F008 Multi-select

| Field | Value |
| --- | --- |
| Release | v1.0 |
| Priority | P0 |
| Status | Implemented (transfer action wiring pending F010/F011/F013) |
| Depends on | [F001 App foundation and navigation](F001-app-foundation.md), [F006 Computer file browser](F006-computer-browser.md) |
| Modules | `:core:ui`, `:feature:browser` |
| Design screens | S08, S29 |
| PRD reference | BRW-6 |

## Summary

Select several files and folders for transfer or management.

## User story

As a user, I want to act on many items at once.

## Scope

**In scope**

- Selection mode on both tabs
- Count and size summary, select all

**Out of scope**

- Selection across different folders

## User flow

1. Long-press an item, or tap its icon or a file, to start selecting.
2. Tap other items to toggle. Choose an action.

## Requirements

- **F008-R1** Show the item count and total size of selected files.
- **F008-R2** "Select all" applies to the current folder.
- **F008-R3** Close or Back clears the selection.
- **F008-R4** The action button names the direction: Upload from Phone, Download from Computer.
- **F008-R5** Long-press actions are also accessibility actions.

## Edge cases and errors

- Selections containing folders show file size only until scanned.

## Technical notes

- Selection lives in the browser ViewModel with saved state.

## Acceptance criteria

- [ ] **F008-A1** Selection survives rotation
- [ ] **F008-A2** Back clears selection before leaving the folder
