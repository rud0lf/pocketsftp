# F009 Phone file browser and storage access

| Field | Value |
| --- | --- |
| Release | v1.0 |
| Priority | P0 |
| Status | Implemented (picker upload wiring pending F010) |
| Depends on | [F001 App foundation and navigation](F001-app-foundation.md), [F008 Multi-select](F008-multi-select.md) |
| Modules | `:feature:browser`, `:storage:allfiles`, `:storage:media`, `:platform` |
| Design screens | S27, S28 |
| PRD reference | New in design (not in PRD v1.0) |

## Summary

Browse phone files inside the app, with the Android picker as fallback.

## User story

As a user, I want to find and select the files on my phone without leaving the app.

## Scope

**In scope**

- Phone tab and access request
- Direct browsing with All files access
- Android system picker fallback

**Out of scope**

- Renaming or deleting phone files

## User flow

1. After first setup, explain access and offer "Allow access" or "Use Android file picker instead".
2. Allow opens Android settings; return to the Phone tab.
3. Declined: the Phone tab offers picking files or a folder.

## Requirements

- **F009-R1** Ask once; the user can change it later.
- **F009-R2** Without access, upload must still work through the picker.
- **F009-R3** Tap a folder to open it; tap a file, its icon or long-press to select.
- **F009-R4** The `picker` flavor contains no All files access permission.

## Edge cases and errors

- Access revoked later: fall back to the picker.
- Android 8 to 10 use the older storage permission.
- On Android 11+, the picker cannot grant the storage root or the Download folder.

## Technical notes

- Each method implements `PhoneAccess` and `FileSystem` and passes the contract tests.

## Acceptance criteria

- [ ] **F009-A1** Upload works with access granted and declined
- [ ] **F009-A2** The `picker` build requests no All files access
- [ ] **F009-A3** Removing `:storage:allfiles` needs no change to the transfer engine

## Open points

- **Open decision:** the PRD rules out All files access; the design uses it. Google Play approval is required and may be refused.
