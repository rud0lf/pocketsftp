# F017 Share from other apps

| Field | Value |
| --- | --- |
| Release | v1.0 |
| Priority | P0 |
| Status | Implemented (cache-copy cleanup for expiring Gallery URIs pending hardening) |
| Depends on | [F002 Computer profile setup](F002-computer-profile.md), [F010 Upload to the computer](F010-upload.md) |
| Modules | `:app`, `:feature:browser` |
| Design screens | S17 |
| PRD reference | TRN-8 |

## Summary

Send files from any app using the Android share menu.

## User story

As a user, I want to share a photo straight to my computer.

## Scope

**In scope**

- Single and multiple shared items of any type

**Out of scope**

- Sharing plain text as a new file

## User flow

1. Share, choose PocketSFTP, check computer and folder, tap Upload.

## Requirements

- **F017-R1** Preselect the last computer and folder.
- **F017-R2** At most 3 taps from the share menu to upload started, with no typing.
- **F017-R3** With no saved computer, run setup and return with the files.

## Edge cases and errors

- Temporary access to shared files can expire: copy them into app storage when queued, then delete after transfer.
- Not enough space for the copy: say so before queuing.

## Technical notes

- Share activity in `:app`; persist access instead of copying where the source allows.

## Acceptance criteria

- [ ] **F017-A1** Sharing 20 photos from Gallery uploads all of them
- [ ] **F017-A2** The transfer survives closing the source app
- [ ] **F017-A3** No temporary copies remain afterwards
