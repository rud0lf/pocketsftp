# F021 Import an existing private key

| Field | Value |
| --- | --- |
| Release | v1.1 |
| Priority | P1 |
| Status | Draft |
| Depends on | [F003 Connection test and login](F003-connection-and-login.md), [F005 Guided SSH key setup](F005-ssh-key-setup.md) |
| Modules | `:feature:connect`, `:data` |
| Design screens | Not designed |
| PRD reference | CON-7 |

## Summary

Use a key the user already has.

## User story

As an experienced user, I want to reuse my SSH key.

## Scope

**In scope**

- Import OpenSSH private keys, with or without passphrase

**Out of scope**

- PuTTY key format, key agents

## User flow

1. In the computer profile, choose Import key, pick the file, enter the passphrase.

## Requirements

- **F021-R1** Support passphrase-protected OpenSSH keys.
- **F021-R2** Store the key encrypted; never log it or the passphrase.
- **F021-R3** Test the login before switching away from the current method.

## Edge cases and errors

- Wrong passphrase, unsupported format: clear message, nothing changed.

## Technical notes

- New `AuthMethod` source; stored through `CredentialStore`.

## Acceptance criteria

- [ ] **F021-A1** Encrypted and unencrypted Ed25519 keys import and log in
- [ ] **F021-A2** A bad file leaves the profile unchanged

## Open points

- Needs a screen design.
