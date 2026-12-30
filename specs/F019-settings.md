# F019 Settings and privacy

| Field | Value |
| --- | --- |
| Release | v1.0 |
| Priority | P0 |
| Status | Implemented (SharedPreferences currently; DataStore migration optional) |
| Depends on | [F001 App foundation and navigation](F001-app-foundation.md), [F002 Computer profile setup](F002-computer-profile.md) |
| Modules | `:feature:settings`, `:data`, `:platform` |
| Design screens | S23 |
| PRD reference | PRD 10 |

## Summary

App preferences, including opt-in crash reporting.

## User story

As a user, I want to control how the app behaves and what it reports.

## Scope

**In scope**

- Preferences screen
- Opt-in crash reporting

**Out of scope**

- Accounts, analytics, ads

## User flow

1. Open Settings, change a value; it applies at once.

## Requirements

- **F019-R1** Settings shown: download location, show hidden files, what to do if a file exists (default: ask every time), key login, setup help, notifications.
- **F019-R2** Links to app lock ([F028 App lock](F028-app-lock.md)) and folder backup ([F027 One-way folder backup](F027-folder-backup.md)) appear when those are built.
- **F019-R3** No Save button.
- **F019-R4** Crash reporting is off by default and removes hosts, user names, paths and file names.
- **F019-R5** Rows for later releases are hidden until built.

## Edge cases and errors

- A lost or reset setting returns to its default.

## Technical notes

- DataStore. Crash reporter behind an interface in `:platform`.

## Acceptance criteria

- [ ] **F019-A1** With reporting off, no report traffic is sent
- [ ] **F019-A2** A test report contains no host, user or file names

## Open points

- Crash reporting tool is an open decision. Screen S23 has no crash reporting switch yet; the design needs one.
