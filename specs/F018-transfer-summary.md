# F018 Completion summary

| Field | Value |
| --- | --- |
| Release | v1.0 |
| Priority | P0 |
| Status | Implemented |
| Depends on | [F013 Transfer queue](F013-transfer-queue.md) |
| Modules | `:feature:transfers` |
| Design screens | S16 |
| PRD reference | TRN-9 |

## Summary

Say what happened after a batch and let failures be retried together.

## User story

As a user, I want to know whether everything arrived.

## Scope

**In scope**

- Counts, failed and skipped lists, retry failed

**Out of scope**

- Long-term transfer history and export

## User flow

1. When a batch ends, show a short message or the summary.

## Requirements

- **F018-R1** All succeeded: a short message only, such as "14 files uploaded".
- **F018-R2** Any skip or failure: show counts of done, skipped and failed, with reasons.
- **F018-R3** "Retry failed" requeues all failed items.
- **F018-R4** The result notification opens the summary.

## Edge cases and errors

- Skipped links are listed with their reason.

## Technical notes

- Job status is derived from its items.

## Acceptance criteria

- [ ] **F018-A1** Counts match the items in the batch
- [ ] **F018-A2** Retry failed does not resend completed files
