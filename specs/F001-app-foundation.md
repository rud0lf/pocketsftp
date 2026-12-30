# F001 App foundation and navigation

| Field | Value |
| --- | --- |
| Release | v1.0 |
| Priority | P0 |
| Status | Implemented (skeleton; cold start timing pending real device check) |
| Depends on | None |
| Modules | `:app`, `:core:api`, `:core:ui` |
| Design screens | Shell for all screens |
| PRD reference | PRD 9, 10 |

## Summary

The project skeleton every other feature plugs into: modules, core contracts, theme, navigation and the Phone and Computer tabs.

## User story

As a user, I want a consistent app where I always know which device I am looking at.

## Scope

**In scope**

- Module structure and build flavors `allFiles` and `picker`
- `:core:api` models, errors, interfaces, fakes and contract tests
- Material 3 theme (light and dark), shared components, externalised strings
- Navigation host with one route graph per feature; Phone and Computer tabs

**Out of scope**

- Behaviour of any individual screen

## User flow

1. On launch with no saved computer, show Welcome ([F002 Computer profile setup](F002-computer-profile.md)).
2. Otherwise open the tab used last; the first time, open Phone.

## Requirements

- **F001-R1** The app has two top-level tabs, Phone and Computer. The tab sets the transfer direction.
- **F001-R2** Features never depend on each other or on adapter modules; the build fails if they do.
- **F001-R3** Each feature exports its own navigation graph; only `:app` connects them.
- **F001-R4** Theme tokens come from one place. Dynamic colour is off.
- **F001-R5** All user-facing text is in string resources.
- **F001-R6** Layouts draw edge to edge, respect system insets and predictive Back, and centre content at 600 dp on wide screens.

## Edge cases and errors

- Process restart restores the current tab and folder.
- Text at 200% size does not clip.

## Technical notes

- Split the `Navigation.kt` stub by feature; move `TransferState` and `ConflictChoice` to `:core:api`; add `CANCELLED` and `ConnectionError.TIMEOUT`.
- Reuse `PocketTheme.kt` in `:core:ui`.
- Minimum API 31 (updated from 26 per product decision), target API 37, namespace `com.rud0lf.pocketsftp`.
- All 14 Gradle modules + `build-logic` convention plugins + `checkModuleBoundaries` task are in place.
- `:core:api` uses Kotlin `explicitApi()` and exports `FakeFileSystem` + `FileSystemContractTest` via `java-test-fixtures`.
- `SftpSecurity` in `:protocol:sftp` replaces Android's built-in `BC` provider with BouncyCastle 1.87; verified with SSHJ 0.50.0 + R8 on API 37.

## Acceptance criteria

- [x] **F001-A1** Both flavors build (`:app:assembleAllFilesDebug`, `:app:assemblePickerDebug`); `picker` merged manifest omits `MANAGE_EXTERNAL_STORAGE`
- [x] **F001-A2** A deliberately added feature-to-feature dependency fails `checkModuleBoundaries`
- [x] **F001-A3** Light and dark themes match the design tokens (dynamic colour off)
- [ ] **F001-A4** Cold start is under 2 s on a mid-range phone (spike APK cold-started in 572 ms on API 37 emulator; real mid-range phone check pending)
