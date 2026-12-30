# F028 App lock

| Field | Value |
| --- | --- |
| Release | v1.1 |
| Priority | P1 |
| Status | Draft |
| Depends on | [F001 App foundation and navigation](F001-app-foundation.md), [F019 Settings and privacy](F019-settings.md) |
| Modules | `:platform`, `:app` |
| Design screens | Not designed |
| PRD reference | PRD 5 |

## Summary

Require screen unlock to open the app.

## User story

As a user, I want others who hold my phone not to reach my computer.

## Scope

**In scope**

- Optional biometric or device-credential lock

**Out of scope**

- A separate app password

## User flow

1. Turn on in Settings; the app asks on opening.

## Requirements

- **F028-R1** Off by default.
- **F028-R2** Also guards the share screen.
- **F028-R3** Running transfers continue while locked.

## Edge cases and errors

- No device lock set: explain and leave the setting off.

## Technical notes

- A screen gate only; do not tie the secret-encryption key to it.

## Acceptance criteria

- [ ] **F028-A1** The app and share screen require unlock
- [ ] **F028-A2** A background transfer finishes while locked

## Open points

- Needs a design. Re-lock delay is not decided.
