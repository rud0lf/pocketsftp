# F013 Transfer queue

| Field | Value |
| --- | --- |
| Release | v1.0 |
| Priority | P0 |
| Status | Implemented (upload/download wiring & startup recovery hook land in Phase 5/6) |
| Depends on | [F001 App foundation and navigation](F001-app-foundation.md) |
| Modules | `:transfer:engine`, `:data`, `:feature:transfers` |
| Design screens | S14 |
| PRD reference | TRN-3 |

## Summary

A persistent queue showing every transfer, with control over each.

## User story

As a user, I want to see progress and pause, cancel or retry.

## Scope

**In scope**

- Queue persistence and state machine
- Transfers screen with progress and controls

**Out of scope**

- Background execution ([F014 Background transfer and notifications](F014-background-transfer.md)), resume mechanics ([F015 Safe writes, resume and retry](F015-safe-resume.md))

## User flow

1. Open Transfers to see active, queued and finished items.
2. Pause, resume, cancel or retry one item or all.

## Requirements

- **F013-R1** States: queued, active, paused, waiting for network, conflict, done, skipped, failed, cancelled.
- **F013-R2** Show per-item and total progress, speed and time left.
- **F013-R3** Two files transfer at once by default.
- **F013-R4** Every state change is saved.
- **F013-R5** Cancel removes only that item and its `.part` file.
- **F013-R6** Leaving the screen never stops transfers. Empty queue: "No transfers yet".

## Edge cases and errors

- App killed or phone restarted: offer to resume on next launch.
- Progress updates at most twice a second.

## Technical notes

- Tables `transfer_job`, `transfer_item`. A pure `reduce(state, event)` function. Only the engine writes queue state.

## Acceptance criteria

- [ ] **F013-A1** Every state transition has a unit test
- [ ] **F013-A2** The queue is intact after the app is killed
- [ ] **F013-A3** Cancel stops network traffic for that item
