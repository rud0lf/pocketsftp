# F007 Create, rename, move and delete on the computer

| Field | Value |
| --- | --- |
| Release | v1.0 |
| Priority | P0 |
| Status | Implemented (move picker UI pending S30 in Phase 4) |
| Depends on | [F006 Computer file browser](F006-computer-browser.md), [F008 Multi-select](F008-multi-select.md) |
| Modules | `:feature:browser`, `:protocol:sftp` |
| Design screens | S09, S10, S11, S12 |
| PRD reference | BRW-3, BRW-4, BRW-5 |

## Summary

Manage files on the computer without a separate SSH session.

## User story

As a user, I want to create a folder while I am sending files.

## Scope

**In scope**

- New folder, rename, move, delete

**Out of scope**

- Editing file contents, permissions, copy on the server
- Managing files on the phone

## User flow

1. New folder: "New" button, enter a name, Create.
2. Rename or move: change the name or pick a folder.
3. Delete: select, review the names, confirm.

## Requirements

- **F007-R1** New folder is available in the browser and the destination picker.
- **F007-R2** Reject empty names and names containing "/".
- **F007-R3** Rename and move never overwrite an existing item.
- **F007-R4** Delete confirmation states the count and that it is permanent. There is no swipe-to-delete.
- **F007-R5** Deleting a link removes only the link; recursive delete never follows links.

## Edge cases and errors

- Duplicate folder: "A folder with this name exists".
- Partial delete failure: report which items remain.

## Technical notes

- `createDirectory`, `rename`, `move`, `delete` on `FileSystem`.

## Acceptance criteria

- [ ] **F007-A1** Invalid and duplicate names are rejected inline
- [ ] **F007-A2** Rename onto an existing name leaves both files unchanged
- [ ] **F007-A3** Deleting a folder that contains a link leaves the link target intact
