# F015 Safe writes, resume and retry

| Field | Value |
| --- | --- |
| Release | v1.0 |
| Priority | P0 |
| Status | Implemented (live Wi-Fi drop & kill-at-commit verification pending) |
| Depends on | [F003 Connection test and login](F003-connection-and-login.md), [F013 Transfer queue](F013-transfer-queue.md) |
| Modules | `:transfer:engine`, `:protocol:sftp`, `:storage:media`, `:storage:allfiles` |
| Design screens | S14, S20 |
| PRD reference | TRN-5, TRN-6 |

## Summary

Never leave a damaged file, and continue interrupted transfers.

## User story

As a user, I want a dropped Wi-Fi connection not to cost me the whole file.

## Scope

**In scope**

- Temporary files, size check, rename
- Automatic retry and resume

**Out of scope**

- Content checksum ([F031 Checksum verification](F031-checksum-verification.md))

## User flow

1. Check the target name.
2. Write to `.name.id.part` in the destination folder.
3. Check the size, then rename to the real name.

## Requirements

- **F015-R1** Write to a temporary `.part` file, check its size, then rename it to the real name.
- **F015-R2** Retry temporary errors 3 times with increasing delays.
- **F015-R3** Resume only if source size and modified time are unchanged; otherwise restart.
- **F015-R4** Resume from the lower of the saved checkpoint and the partial size, rewound about 1 MiB.
- **F015-R5** A failed replace leaves the original intact. Never delete the old file first.
- **F015-R6** Use `posix-rename@openssh.com` for replace when offered; otherwise back up, rename, remove the backup.

## Edge cases and errors

- App killed between rename and database update: recovery reports it as done.
- Source that cannot seek restarts from zero.
- Expired MediaStore pending entry: restart.

## Technical notes

- `beginWrite`, `WriteTransaction`, `recoverWrite` with a saved `ResumeToken`.
- SFTP order: STAT folder, LSTAT target, OPEN part, WRITE, fsync if offered, CLOSE, STAT size, RENAME.
- Spike: safe resume offsets with several writes in flight.

## Acceptance criteria

- [ ] **F015-A1** Cutting Wi-Fi mid-file and restoring it completes the file correctly
- [ ] **F015-A2** Killing the app at each commit step leaves no damaged file
- [ ] **F015-A3** Changing the source forces a restart

## Open points

- Keeping the original modified time is suggested in the architecture but not decided.
