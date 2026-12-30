# F014 Background transfer and notifications

| Field | Value |
| --- | --- |
| Release | v1.0 |
| Priority | P0 |
| Status | Implemented (screen-off multi-OEM & API 31-37 live tests pending) |
| Depends on | [F013 Transfer queue](F013-transfer-queue.md) |
| Modules | `:transfer:android`, `:platform` |
| Design screens | S19 |
| PRD reference | TRN-4 |

## Summary

Keep transfers running with the screen off, and report through notifications.

## User story

As a user, I want to lock my phone and let the transfer finish.

## Scope

**In scope**

- Android background execution
- Progress and result notifications

**Out of scope**

- Scheduled or automatic transfers ([F029 Scheduled backup](F029-scheduled-backup.md))

## User flow

1. Start a transfer while the app is open, then leave.
2. The notification shows progress; the result notification opens the summary.

## Requirements

- **F014-R1** Android 14+: user-initiated data transfer job, scheduled while the app is visible.
- **F014-R2** Android 8 to 13: data sync foreground service.
- **F014-R3** One ongoing notification per batch, with Pause and Cancel.
- **F014-R4** Update the notification at most once a second.
- **F014-R5** Denied notification permission does not block transfers.
- **F014-R6** No wake locks or network use when the queue is empty.

## Edge cases and errors

- Job stopped by the user: do not reschedule.
- Scheduling refused: keep items queued and ask the user to open the app.
- Waiting for network: resume automatically when the computer is reachable.
- Conflict while in background: hold that item and notify.

## Technical notes

- `ExecutionHost` with one job draining the whole queue. Spike: Wi-Fi without internet and maker-specific battery limits.

## Acceptance criteria

- [ ] **F014-A1** A large transfer completes with the screen off on three phone makers
- [ ] **F014-A2** Notification actions work
- [ ] **F014-A3** Behaviour matches on Android 8, 11, 14, 15 and 17
