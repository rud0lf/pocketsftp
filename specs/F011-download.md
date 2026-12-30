# F011 Download to the phone

| Field | Value |
| --- | --- |
| Release | v1.0 |
| Priority | P0 |
| Status | Implemented (Open/Show folder action & live check pending) |
| Depends on | [F006 Computer file browser](F006-computer-browser.md), [F008 Multi-select](F008-multi-select.md), [F009 Phone file browser and storage access](F009-phone-browser.md), [F013 Transfer queue](F013-transfer-queue.md), [F015 Safe writes, resume and retry](F015-safe-resume.md) |
| Modules | `:feature:browser`, `:storage:media`, `:transfer:engine` |
| Design screens | S08, S18 |
| PRD reference | US3, PRD 6C |

## Summary

Fetch files and folders from the computer to the phone.

## User story

As a user, I want to download files and find them easily.

## Scope

**In scope**

- Destination choice and default folder
- Open or show the result

**Out of scope**

- Opening files inside the app

## User flow

1. Select items on the Computer tab and tap Download.
2. Keep Download/PocketSFTP or choose another permitted folder.
3. When finished, offer Open or Show folder.

## Requirements

- **F011-R1** Default destination is Download/PocketSFTP, changeable in settings ([F019 Settings and privacy](F019-settings.md)).
- **F011-R2** Name clashes on the phone follow [F016 Name conflict handling](F016-name-conflict.md).
- **F011-R3** Unfinished files are not presented as complete files.
- **F011-R4** Names the phone cannot store are adjusted and reported.

## Edge cases and errors

- Names differing only by letter case are treated as a clash where storage ignores case.
- Phone storage full: pause and state the space needed.

## Technical notes

- MediaStore pending entries from Android 10; direct files with the storage permission below that.

## Acceptance criteria

- [ ] **F011-A1** Downloaded files appear in Download/PocketSFTP with matching sizes
- [ ] **F011-A2** A server file name containing path tricks cannot escape the destination
- [ ] **F011-A3** An interrupted download leaves no file that looks complete
