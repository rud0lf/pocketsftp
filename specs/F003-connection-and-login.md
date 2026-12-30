# F003 Connection test and login

| Field | Value |
| --- | --- |
| Release | v1.0 |
| Priority | P0 |
| Status | Implemented (live Ubuntu 22.04/24.04/26.04 test pending) |
| Depends on | [F001 App foundation and navigation](F001-app-foundation.md), [F002 Computer profile setup](F002-computer-profile.md) |
| Modules | `:protocol:sftp`, `:platform`, `:feature:connect` |
| Design screens | S02, S03, S20, S21 |
| PRD reference | CON-2, CON-5 |

## Summary

Connect to the computer over SSH, log in, and explain failures in plain language.

## User story

As a user, I want to know why a connection failed so that I can fix it.

## Scope

**In scope**

- Connection test before saving
- Password and keyboard-interactive login, and login with a saved key
- Android 17 local network permission
- Connection error screens

**Out of scope**

- Deciding whether the computer is trusted ([F004 Computer identity verification](F004-server-identity.md))
- Creating a key ([F005 Guided SSH key setup](F005-ssh-key-setup.md))

## User flow

1. On Android 17 and later, explain local network access, then request it.
2. Connect, check identity ([F004 Computer identity verification](F004-server-identity.md)), log in, request the `sftp` subsystem.
3. On success, open the home folder. On failure, show the matching error.

## Requirements

- **F003-R1** The connection test times out after 15 seconds.
- **F003-R2** Distinguish: unreachable, refused port, login rejected, SFTP disabled, local network denied, timeout.
- **F003-R3** A saved password is encrypted. If not saved, ask once per app session.
- **F003-R4** Never retry a rejected login automatically.
- **F003-R5** Browsing and transfers use separate connections.

## Edge cases and errors

- Unreachable: "Can't reach your computer. Check it is awake and on the same Wi-Fi."
- Refused: "SSH isn't running on this computer, or the port is wrong".
- SFTP off: "File transfer is turned off on this computer".
- Login rejected: keep the entered values and mark both username and password.
- Permission denied or later revoked: offer "Open settings".

## Technical notes

- Implements `ProtocolProvider` and `RemoteSession` with SSHJ 0.38.0 or later. SSHJ types stay inside `:protocol:sftp`.
- Check the permission before connecting.
- `:platform` supplies sockets bound to Wi-Fi or Ethernet, so a network without internet works.
- Spike: SSHJ on API 26 and 37, and against Ubuntu 26.04.

## Acceptance criteria

- [ ] **F003-A1** Password and keyboard-interactive login work on Ubuntu 22.04, 24.04 and 26.04
- [ ] **F003-A2** Each failure type shows its own message
- [ ] **F003-A3** No login is retried after rejection
- [ ] **F003-A4** Works on Wi-Fi with no internet
