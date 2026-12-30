# F005 Guided SSH key setup

| Field | Value |
| --- | --- |
| Release | v1.0 |
| Priority | P0 |
| Status | Implemented (live OpenSSH test pending) |
| Depends on | [F002 Computer profile setup](F002-computer-profile.md), [F003 Connection test and login](F003-connection-and-login.md), [F004 Computer identity verification](F004-server-identity.md) |
| Modules | `:protocol:sftp`, `:data`, `:feature:connect` |
| Design screens | S06 |
| PRD reference | CON-6 |

## Summary

Create a key on the phone and install it on the computer so no password is needed.

## User story

As a user, I want to stop typing my password.

## Scope

**In scope**

- Ed25519 key generation
- Appending the public key to `authorized_keys`
- Testing key login before removing the password

**Out of scope**

- Importing an existing key ([F021 Import an existing private key](F021-key-import.md))

## User flow

1. After first login, offer "Set up key login" or "Keep using password".
2. Generate, install, test, then remove the saved password.

## Requirements

- **F005-R1** Create `~/.ssh` (mode 0700) and `authorized_keys` (mode 0600) if missing.
- **F005-R2** Append without altering other entries and without duplicates.
- **F005-R3** Remove the saved password only after a successful key login.
- **F005-R4** On any failure, keep the password and show the reason.
- **F005-R5** The private key is encrypted and never leaves the phone.

## Edge cases and errors

- `authorized_keys` without a trailing newline must not be corrupted.
- Server refuses key login: keep password login and explain.

## Technical notes

- `KeySetup` on `RemoteSession`. Do not bind the encryption key to screen unlock, or background transfers fail.

## Acceptance criteria

- [ ] **F005-A1** Existing `authorized_keys` lines are byte-for-byte unchanged
- [ ] **F005-A2** Running setup twice adds one entry
- [ ] **F005-A3** A forced test failure leaves password login working
