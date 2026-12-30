# F023 Multiple computers

| Field | Value |
| --- | --- |
| Release | v1.1 |
| Priority | P1 |
| Status | Draft |
| Depends on | [F002 Computer profile setup](F002-computer-profile.md), [F004 Computer identity verification](F004-server-identity.md) |
| Modules | `:feature:connect`, `:feature:browser` |
| Design screens | S22 |
| PRD reference | CON-9 |

## Summary

Save and switch between several computers.

## User story

As a user with two computers, I want to switch quickly.

## Scope

**In scope**

- Computer list and switcher; last folder per computer

**Out of scope**

- Copying directly between computers

## User flow

1. Open Computers, tap another one.

## Requirements

- **F023-R1** Switch in two taps.
- **F023-R2** Each computer keeps its own last folder, identity and secrets.
- **F023-R3** Each transfer stays tied to its computer.

## Edge cases and errors

- Removing one leaves the others and their transfers untouched.

## Technical notes

- The v1.0 schema already allows several profiles, so this is screen work.

## Acceptance criteria

- [ ] **F023-A1** Switching never sends one computer's secrets to another
- [ ] **F023-A2** Queued transfers go to their original computer
