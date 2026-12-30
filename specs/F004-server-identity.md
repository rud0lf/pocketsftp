# F004 Computer identity verification

| Field | Value |
| --- | --- |
| Release | v1.0 |
| Priority | P0 |
| Status | Implemented (SFTP browse/transfer block pending F006/F013) |
| Depends on | [F001 App foundation and navigation](F001-app-foundation.md), [F002 Computer profile setup](F002-computer-profile.md), [F003 Connection test and login](F003-connection-and-login.md) |
| Modules | `:protocol:sftp`, `:data`, `:feature:connect` |
| Design screens | S04, S05 |
| PRD reference | CON-3, CON-4 |

## Summary

Trust the computer on first connection and block it if its identity changes.

## User story

As a user, I want to be sure my files go to my own computer.

## Scope

**In scope**

- First-use trust with SHA256 fingerprint
- Blocking on a changed host key

**Out of scope**

- Certificate or other non-SSH trust models

## User flow

1. First connection: show the fingerprint and the command that prints it on Ubuntu.
2. The user compares and taps "It matches, trust".
3. Later connections compare silently.

## Requirements

- **F004-R1** No login credentials are sent before the user trusts the fingerprint.
- **F004-R2** The trust sheet cannot be dismissed by a stray swipe; Cancel or Back stops.
- **F004-R3** A changed key stops every operation, including queued transfers.
- **F004-R4** Replacing a trusted key needs a second, deliberate confirmation. "Keep blocked" is the primary button.

## Edge cases and errors

- Ubuntu reinstall changes the key: the message says so, and also warns of impersonation.
- Prefer the stored key type when negotiating, to avoid false alarms.

## Technical notes

- `IdentityVerifier` returns Trusted, Unknown or Changed. Table `server_identity`.
- Fingerprint command: `ssh-keygen -lf /etc/ssh/ssh_host_ed25519_key.pub`.

## Acceptance criteria

- [ ] **F004-A1** Server logs show no login attempt before trust
- [ ] **F004-A2** A changed host key blocks browse, upload and download
- [ ] **F004-A3** There is no one-tap way past the warning
