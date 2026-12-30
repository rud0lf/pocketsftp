# F002 Computer profile setup

| Field | Value |
| --- | --- |
| Release | v1.0 |
| Priority | P0 |
| Status | Implemented (device persistence & transfer-cancel warning pending F013) |
| Depends on | [F001 App foundation and navigation](F001-app-foundation.md) |
| Modules | `:feature:connect`, `:data` |
| Design screens | S01, S02, S22 |
| PRD reference | CON-1 |

## Summary

Add, edit and remove the saved Ubuntu computer.

## User story

As a user, I want to enter my computer details once and reconnect with one tap.

## Scope

**In scope**

- Welcome screen
- Add, edit and remove one computer profile
- Secure storage of the profile and its secrets

**Out of scope**

- Testing the connection and logging in ([F003 Connection test and login](F003-connection-and-login.md))
- More than one computer ([F023 Multiple computers](F023-multiple-computers.md))

## User flow

1. Welcome, then Add your computer.
2. Enter name, host or IP address, port, username and password.
3. Test connection ([F003 Connection test and login](F003-connection-and-login.md)), verify identity ([F004 Computer identity verification](F004-server-identity.md)), then offer key setup ([F005 Guided SSH key setup](F005-ssh-key-setup.md)).

## Requirements

- **F002-R1** Fields: name, host, port (default 22), username, password, "Remember password".
- **F002-R2** Port must be 1 to 65535.
- **F002-R3** The test button is enabled once host, username and password are filled.
- **F002-R4** Removing a computer asks for confirmation and deletes its stored secrets and trusted identity.
- **F002-R5** The database schema allows several profiles, although v1.0 shows one.

## Edge cases and errors

- Empty required field: "Enter the [field name]".
- Port out of range: "Use a number from 1 to 65535".
- Removing a computer with unfinished transfers: warn and cancel them.

## Technical notes

- Tables `server_profile` and `secret`.
- `CredentialStore` encrypts secrets with a Keystore key; secrets are excluded from backup.

## Acceptance criteria

- [ ] **F002-A1** A saved profile survives an app restart
- [ ] **F002-A2** Removing it leaves no secret in storage
- [ ] **F002-A3** No password or key appears in logs
- [ ] **F002-A4** Invalid port and empty fields show the messages above

## Open points

- Warning about unfinished transfers on removal is a proposal; the PRD does not cover it.
