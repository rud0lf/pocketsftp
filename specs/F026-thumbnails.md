# F026 Thumbnails

| Field | Value |
| --- | --- |
| Release | v1.1 |
| Priority | P1 |
| Status | Draft |
| Depends on | [F006 Computer file browser](F006-computer-browser.md), [F009 Phone file browser and storage access](F009-phone-browser.md) |
| Modules | `:core:ui`, `:feature:browser` |
| Design screens | Not designed |
| PRD reference | BRW-7 |

## Summary

Show image previews in file lists.

## User story

As a user, I want to recognise photos before transferring.

## Scope

**In scope**

- Image thumbnails on both tabs, with a cache

**Out of scope**

- Full-screen viewer

## User flow

1. Previews load as rows scroll into view.

## Requirements

- **F026-R1** Never delay the file list.
- **F026-R2** Cache with a size limit; no thumbnails written to the computer.
- **F026-R3** Allow turning previews off.

## Edge cases and errors

- Very large or broken images fall back to an icon.
- SFTP has no thumbnail service, so previewing a computer file downloads data.

## Technical notes

- Reads through `FileSystem.openRead`.

## Acceptance criteria

- [ ] **F026-A1** Scrolling stays smooth
- [ ] **F026-A2** Turning previews off stops the downloads

## Open points

- Needs a design and a size limit for remote previews.
