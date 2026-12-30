# F031 Checksum verification

| Field | Value |
| --- | --- |
| Release | Later |
| Priority | P2 |
| Status | Draft |
| Depends on | [F015 Safe writes, resume and retry](F015-safe-resume.md) |
| Modules | `:transfer:engine`, `:protocol:sftp` |
| Design screens | Not designed |
| PRD reference | TRN-11 |

## Summary

Optionally confirm that file contents match.

## User story

As a careful user, I want proof the copy is exact.

## Scope

**In scope**

- Optional SHA-256 comparison

**Out of scope**

- Always-on verification

## User flow

1. Turn on the option; each file is checked before its rename.

## Requirements

- **F031-R1** Degrade cleanly if the computer disallows commands.
- **F031-R2** A mismatch never replaces the existing file.

## Edge cases and errors

- SFTP-only accounts cannot run `sha256sum`; reading the file back is slower.

## Technical notes

- A `Hashing` capability and an engine verification step.

## Acceptance criteria

- [ ] **F031-A1** A corrupted partial file is rejected
- [ ] **F031-A2** Without command access, the user is told how the check was done or skipped

## Open points

- Method (server command or read-back) is not decided.
