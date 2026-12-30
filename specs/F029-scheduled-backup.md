# F029 Scheduled backup

| Field | Value |
| --- | --- |
| Release | Later |
| Priority | P2 |
| Status | Draft |
| Depends on | [F027 One-way folder backup](F027-folder-backup.md) |
| Modules | `:backup` |
| Design screens | Not designed |
| PRD reference | PRD 5 |

## Summary

Run a folder backup automatically.

## User story

As a user, I want backups without remembering them.

## Scope

**In scope**

- Schedules with conditions such as home network or charging

**Out of scope**

- Real-time sync

## User flow

1. Pick a schedule for a saved backup.

## Requirements

- **F029-R1** Opt-in per backup.
- **F029-R2** Run only when the trusted computer is reachable.
- **F029-R3** Report failures without nagging.

## Edge cases and errors

- Computer asleep: try at the next opportunity.

## Technical notes

- Needs its own background host; the user-initiated job cannot be started this way. Spike required.

## Acceptance criteria

- [ ] **F029-A1** A scheduled run completes without opening the app
- [ ] **F029-A2** No run happens against a changed host key

## Open points

- Not specified in detail yet.
