# F027 One-way folder backup

| Field | Value |
| --- | --- |
| Release | v1.1 |
| Priority | P1 |
| Status | Draft |
| Depends on | [F012 Whole folder transfer](F012-folder-transfer.md), [F013 Transfer queue](F013-transfer-queue.md), [F016 Name conflict handling](F016-name-conflict.md) |
| Modules | `:backup`, `:feature:backup`, `:data` |
| Design screens | S26 |
| PRD reference | TRN-10 |

## Summary

Send new or changed files from a chosen phone folder.

## User story

As a user, I want to back up my camera folder without resending everything.

## Scope

**In scope**

- Manual "Back up now" from phone to computer

**Out of scope**

- Two-way sync, automatic schedule ([F029 Scheduled backup](F029-scheduled-backup.md))

## User flow

1. Choose a phone folder and computer folder, then tap Back up now.

## Requirements

- **F027-R1** Send files that are new, or differ in size or modified time.
- **F027-R2** Never delete anything on the computer.
- **F027-R3** Progress appears in the transfer queue.

## Edge cases and errors

- Folder access removed: ask again.
- Requires reliable modified times on the computer copy (see [F015 Safe writes, resume and retry](F015-safe-resume.md)).

## Technical notes

- Builds a `TransferRequest` with `origin = BACKUP`; table `backup_rule`.

## Acceptance criteria

- [ ] **F027-A1** A second run with no changes sends nothing
- [ ] **F027-A2** Deleting on the phone deletes nothing on the computer

## Open points

- Changed files replace the earlier copy in this flow; confirm this against the "never overwrite by default" rule.
