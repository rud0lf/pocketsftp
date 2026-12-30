# F030 QR code setup

| Field | Value |
| --- | --- |
| Release | Later |
| Priority | P2 |
| Status | Draft |
| Depends on | [F002 Computer profile setup](F002-computer-profile.md), [F004 Computer identity verification](F004-server-identity.md) |
| Modules | `:feature:connect` |
| Design screens | Not designed |
| PRD reference | PRD 5 |

## Summary

Fill the computer details by scanning a code.

## User story

As a new user, I want to avoid typing an address.

## Scope

**In scope**

- Scan a code that fills the Add computer form

**Out of scope**

- Putting passwords or private keys in the code

## User flow

1. Show a code on the computer, scan it, continue setup.

## Requirements

- **F030-R1** The code never contains secrets.
- **F030-R2** Identity is still shown before trust.

## Edge cases and errors

- Unrecognised code: explain, keep manual entry.

## Technical notes

- A parser in `:feature:connect`.

## Acceptance criteria

- [ ] **F030-A1** A valid code fills the form
- [ ] **F030-A2** A code alone never creates trust

## Open points

- Code format and how the computer generates it are undefined.
