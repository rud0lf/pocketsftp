# F012 Whole folder transfer

| Field | Value |
| --- | --- |
| Release | v1.0 |
| Priority | P0 |
| Status | Implemented (incremental scan cancel & 5,000-file stress test pending) |
| Depends on | [F010 Upload to the computer](F010-upload.md), [F011 Download to the phone](F011-download.md) |
| Modules | `:transfer:engine` |
| Design screens | S14, S29 |
| PRD reference | TRN-2 |

## Summary

Copy entire folders in either direction, keeping their structure.

## User story

As a user, I want to send a folder as easily as a file.

## Scope

**In scope**

- Recursive scan, structure and empty folders

**Out of scope**

- Synchronisation or deleting extra files at the destination

## User flow

1. Select a folder and upload or download.
2. The app scans it and adds its contents to the queue.

## Requirements

- **F012-R1** Keep nested structure and empty folders.
- **F012-R2** Skip symbolic links and report them.
- **F012-R3** Show scan progress; scanning can be cancelled.
- **F012-R4** An interrupted scan restarts without duplicate items.

## Edge cases and errors

- 10,000+ items scan incrementally.
- An existing folder of the same name is merged; file clashes follow [F016 Name conflict handling](F016-name-conflict.md).
- Unreadable subfolder: report it and continue.

## Technical notes

- `transfer_job.scanState` and `transfer_item.relativePath`.

## Acceptance criteria

- [ ] **F012-A1** A nested tree with empty folders matches after transfer
- [ ] **F012-A2** 5,000 small files complete
- [ ] **F012-A3** Links are listed in the summary as skipped

## Open points

- Merging same-named folders is a proposal; the PRD does not say.
