# F022 Find computers on the network

| Field | Value |
| --- | --- |
| Release | v1.1 |
| Priority | P1 |
| Status | Draft |
| Depends on | [F002 Computer profile setup](F002-computer-profile.md), [F003 Connection test and login](F003-connection-and-login.md) |
| Modules | `:feature:discovery` |
| Design screens | S25 |
| PRD reference | CON-8 |

## Summary

List computers that advertise SSH so the user need not know the IP address.

## User story

As a user, I want to find my computer without its IP address.

## Scope

**In scope**

- mDNS search that fills the Add computer form

**Out of scope**

- Scanning address ranges

## User flow

1. Tap Find on network, pick a computer, continue setup.

## Requirements

- **F022-R1** Search for up to 10 seconds.
- **F022-R2** Picking a result fills host and port only; identity is still verified.
- **F022-R3** Manual entry is always available.

## Edge cases and errors

- Nothing found: explain that Ubuntu may need Avahi and an SSH service file.
- Permission denied: explain and link to settings.

## Technical notes

- Android NsdManager inside the feature module. Spike: Android 17 local network permission.

## Acceptance criteria

- [ ] **F022-A1** An advertised Ubuntu computer appears
- [ ] **F022-A2** With none, manual entry is one tap away
