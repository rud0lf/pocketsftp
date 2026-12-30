# F006 Computer file browser

| Field | Value |
| --- | --- |
| Release | v1.0 |
| Priority | P0 |
| Status | Implemented (live Ubuntu listing & 1,000-item perf check pending) |
| Depends on | [F001 App foundation and navigation](F001-app-foundation.md), [F003 Connection test and login](F003-connection-and-login.md), [F004 Computer identity verification](F004-server-identity.md) |
| Modules | `:feature:browser` |
| Design screens | S07 |
| PRD reference | BRW-1, BRW-2 |

## Summary

Browse folders on the Ubuntu computer from the Computer tab.

## User story

As a user, I want to see my computer files visually instead of typing paths.

## Scope

**In scope**

- Folder listing, breadcrumbs, back, pull to refresh
- Sorting and hidden files
- Loading, empty and error states

**Out of scope**

- Changing files ([F007 Create, rename, move and delete on the computer](F007-computer-file-management.md)), selection ([F008 Multi-select](F008-multi-select.md)), search ([F025 Search and filter](F025-search.md))

## User flow

1. Open the Computer tab at the home folder or the last folder.
2. Tap a folder to open it; tap a breadcrumb to jump back.

## Requirements

- **F006-R1** Show name, size, modified date and type.
- **F006-R2** Folders come first, then sort by name, size or date. The choice is remembered per computer.
- **F006-R3** Hidden files are off by default.
- **F006-R4** System Back goes up one folder.
- **F006-R5** Keep the parent scroll position. Keep old rows during refresh.
- **F006-R6** Skeleton rows appear only after 300 ms; after 15 s show the unreachable screen.

## Edge cases and errors

- Empty folder: "This folder is empty".
- Permission denied: name the folder.
- 10,000+ items: list lazily.
- Names with spaces, emoji or non-English text display correctly.

## Technical notes

- Uses `FileSystem.list`, `stat` and the SFTP home path.

## Acceptance criteria

- [ ] **F006-A1** A 1,000-item folder lists within 2 s on local Wi-Fi
- [ ] **F006-A2** Sort and hidden-file settings persist
- [ ] **F006-A3** TalkBack reads name, type, size and date for each row
