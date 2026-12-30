# F025 Search and filter

| Field | Value |
| --- | --- |
| Release | v1.1 |
| Priority | P1 |
| Status | Draft |
| Depends on | [F006 Computer file browser](F006-computer-browser.md) |
| Modules | `:feature:browser` |
| Design screens | Not designed |
| PRD reference | BRW-7 |

## Summary

Find files by name in the current folder tree.

## User story

As a user, I want to find a file without opening every folder.

## Scope

**In scope**

- Name search and filters in the current computer folder tree

**Out of scope**

- Searching file contents, indexing

## User flow

1. Tap search, type, open or select a result.

## Requirements

- **F025-R1** Limited to the current folder tree.
- **F025-R2** Results appear as found; the search can be cancelled.
- **F025-R3** Links are not followed.

## Edge cases and errors

- Unreadable folders are skipped and counted.

## Technical notes

- Walk with `FileSystem.list`; no server commands.

## Acceptance criteria

- [ ] **F025-A1** Cancel stops network activity
- [ ] **F025-A2** Results show their folder path

## Open points

- Needs a screen design. Which filters to offer is not yet decided.
