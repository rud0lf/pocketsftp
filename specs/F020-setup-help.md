# F020 Setup help

| Field | Value |
| --- | --- |
| Release | v1.0 |
| Priority | P0 |
| Status | Implemented |
| Depends on | [F001 App foundation and navigation](F001-app-foundation.md) |
| Modules | `:feature:settings` |
| Design screens | S01, S24 |
| PRD reference | PRD 12 |

## Summary

Show the user how to prepare the Ubuntu computer.

## User story

As a beginner, I want copyable steps to enable SSH.

## Scope

**In scope**

- Offline help with commands

**Out of scope**

- Running commands on the computer

## User flow

1. Open from Welcome, Settings or an error screen; copy the commands.

## Requirements

- **F020-R1** Works offline; commands are selectable and "Copy all" confirms.
- **F020-R2** Include: install and enable `openssh-server`, allow it in `ufw`, find the IP address, print the fingerprint.
- **F020-R3** Include the lid-close tip for laptops.

## Edge cases and errors

- Help opened during setup returns to the same step with values kept.

## Technical notes

- Static content, no connection needed.

## Acceptance criteria

- [ ] **F020-A1** Commands work on a fresh Ubuntu 26.04
- [ ] **F020-A2** Help opens in airplane mode
