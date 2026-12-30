# F010 Upload to the computer

| Field | Value |
| --- | --- |
| Release | v1.0 |
| Priority | P0 |
| Status | Implemented (live 4 GB streaming & Ubuntu check pending) |
| Depends on | [F008 Multi-select](F008-multi-select.md), [F009 Phone file browser and storage access](F009-phone-browser.md), [F013 Transfer queue](F013-transfer-queue.md), [F015 Safe writes, resume and retry](F015-safe-resume.md) |
| Modules | `:feature:browser`, `:transfer:engine` |
| Design screens | S13, S29, S30 |
| PRD reference | TRN-1 |

## Summary

Send one or many files from the phone to a chosen folder on the computer.

## User story

As a user, I want to choose phone files and a destination, then upload in one tap.

## Scope

**In scope**

- Destination selection and confirmation
- Queuing uploads

**Out of scope**

- Folder structure handling ([F012 Whole folder transfer](F012-folder-transfer.md)), share sheet ([F017 Share from other apps](F017-share-to-computer.md))

## User flow

1. Select items on the Phone tab.
2. Check the destination; "Change destination" opens a folder-only picker.
3. Confirm, then the items join the queue.

## Requirements

- **F010-R1** The destination is visible before the transfer starts; the last used one is preselected.
- **F010-R2** The folder picker lists only folders and allows New folder.
- **F010-R3** The app sets no file size limit and streams files without loading them whole.
- **F010-R4** Ask for notification permission on the first upload (Android 13+).

## Edge cases and errors

- Destination not writable: "You can't write to [folder]. Choose a folder in your home."
- Not enough space: state how much is needed.
- Source file removed before transfer: mark failed.

## Technical notes

- Calls `TransferQueue.enqueue`. Actual writing follows [F015 Safe writes, resume and retry](F015-safe-resume.md).

## Acceptance criteria

- [ ] **F010-A1** A multi-file upload arrives with identical sizes
- [ ] **F010-A2** A file over 4 GB uploads with flat memory use
- [ ] **F010-A3** The destination shown is where the files land
