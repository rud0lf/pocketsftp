# PocketSFTP feature specs

32 features. Start with this list, then read [CROSS-CUTTING.md](CROSS-CUTTING.md), which applies to all of them.

## Naming convention

- File name: `F<three-digit number>-<short-name>.md`, lowercase words joined by hyphens.
- Feature ID: `F001`. Requirement: `F001-R1`. Acceptance check: `F001-A1`.
- Numbers are permanent. A new feature takes the next free number (`F033`); never renumber or reuse one.
- The release is recorded inside the file, not in its name, so moving a feature does not rename it.
- Within a file, add new requirements at the end. If one is dropped, mark it "Removed" and keep its number.
- Start new specs from [TEMPLATE.md](TEMPLATE.md).

## v1.0 (launch)

| ID | Feature | Priority | Depends on |
| --- | --- | --- | --- |
| F001 | [App foundation and navigation](F001-app-foundation.md) | P0 | - |
| F002 | [Computer profile setup](F002-computer-profile.md) | P0 | F001 |
| F003 | [Connection test and login](F003-connection-and-login.md) | P0 | F001, F002 |
| F004 | [Computer identity verification](F004-server-identity.md) | P0 | F001, F002, F003 |
| F005 | [Guided SSH key setup](F005-ssh-key-setup.md) | P0 | F002, F003, F004 |
| F006 | [Computer file browser](F006-computer-browser.md) | P0 | F001, F003, F004 |
| F007 | [Create, rename, move and delete on the computer](F007-computer-file-management.md) | P0 | F006, F008 |
| F008 | [Multi-select](F008-multi-select.md) | P0 | F001, F006 |
| F009 | [Phone file browser and storage access](F009-phone-browser.md) | P0 | F001, F008 |
| F010 | [Upload to the computer](F010-upload.md) | P0 | F008, F009, F013, F015 |
| F011 | [Download to the phone](F011-download.md) | P0 | F006, F008, F009, F013, F015 |
| F012 | [Whole folder transfer](F012-folder-transfer.md) | P0 | F010, F011 |
| F013 | [Transfer queue](F013-transfer-queue.md) | P0 | F001 |
| F014 | [Background transfer and notifications](F014-background-transfer.md) | P0 | F013 |
| F015 | [Safe writes, resume and retry](F015-safe-resume.md) | P0 | F003, F013 |
| F016 | [Name conflict handling](F016-name-conflict.md) | P0 | F013, F015 |
| F017 | [Share from other apps](F017-share-to-computer.md) | P0 | F002, F010 |
| F018 | [Completion summary](F018-transfer-summary.md) | P0 | F013 |
| F019 | [Settings and privacy](F019-settings.md) | P0 | F001, F002 |
| F020 | [Setup help](F020-setup-help.md) | P0 | F001 |

## v1.1

| ID | Feature | Priority | Depends on |
| --- | --- | --- | --- |
| F021 | [Import an existing private key](F021-key-import.md) | P1 | F003, F005 |
| F022 | [Find computers on the network](F022-network-discovery.md) | P1 | F002, F003 |
| F023 | [Multiple computers](F023-multiple-computers.md) | P1 | F002, F004 |
| F024 | [Pinned folders](F024-pinned-folders.md) | P1 | F006 |
| F025 | [Search and filter](F025-search.md) | P1 | F006 |
| F026 | [Thumbnails](F026-thumbnails.md) | P1 | F006, F009 |
| F027 | [One-way folder backup](F027-folder-backup.md) | P1 | F012, F013, F016 |
| F028 | [App lock](F028-app-lock.md) | P1 | F001, F019 |

## Later

| ID | Feature | Priority | Depends on |
| --- | --- | --- | --- |
| F029 | [Scheduled backup](F029-scheduled-backup.md) | P2 | F027 |
| F030 | [QR code setup](F030-qr-setup.md) | P2 | F002, F004 |
| F031 | [Checksum verification](F031-checksum-verification.md) | P2 | F015 |
| F032 | [Tablet two-pane layout](F032-tablet-two-pane.md) | P2 | F006, F009 |

## Suggested build order (v1.0)

1. F001
2. F002, F003, F004, F005, F020
3. F006, F008, F007, F009
4. F013, F015, F016
5. F010, F011, F012
6. F014, F017, F018, F019

## PRD requirement map

| PRD ID | Spec |
| --- | --- |
| CON-1 | [F002 Computer profile setup](F002-computer-profile.md) |
| CON-2 | [F003 Connection test and login](F003-connection-and-login.md) |
| CON-3 | [F004 Computer identity verification](F004-server-identity.md) |
| CON-4 | [F004 Computer identity verification](F004-server-identity.md) |
| CON-5 | [F003 Connection test and login](F003-connection-and-login.md) |
| CON-6 | [F005 Guided SSH key setup](F005-ssh-key-setup.md) |
| CON-7 | [F021 Import an existing private key](F021-key-import.md) |
| CON-8 | [F022 Find computers on the network](F022-network-discovery.md) |
| CON-9 | [F023 Multiple computers](F023-multiple-computers.md) |
| BRW-1 | [F006 Computer file browser](F006-computer-browser.md) |
| BRW-2 | [F006 Computer file browser](F006-computer-browser.md) |
| BRW-3 | [F007 Create, rename, move and delete on the computer](F007-computer-file-management.md) |
| BRW-4 | [F007 Create, rename, move and delete on the computer](F007-computer-file-management.md) |
| BRW-5 | [F007 Create, rename, move and delete on the computer](F007-computer-file-management.md) |
| BRW-6 | [F008 Multi-select](F008-multi-select.md) |
| BRW-7 | [F024 Pinned folders](F024-pinned-folders.md), [F025 Search and filter](F025-search.md), [F026 Thumbnails](F026-thumbnails.md) |
| TRN-1 | [F010 Upload to the computer](F010-upload.md) |
| TRN-2 | [F012 Whole folder transfer](F012-folder-transfer.md) |
| TRN-3 | [F013 Transfer queue](F013-transfer-queue.md) |
| TRN-4 | [F014 Background transfer and notifications](F014-background-transfer.md) |
| TRN-5 | [F015 Safe writes, resume and retry](F015-safe-resume.md) |
| TRN-6 | [F015 Safe writes, resume and retry](F015-safe-resume.md) |
| TRN-7 | [F016 Name conflict handling](F016-name-conflict.md) |
| TRN-8 | [F017 Share from other apps](F017-share-to-computer.md) |
| TRN-9 | [F018 Completion summary](F018-transfer-summary.md) |
| TRN-10 | [F027 One-way folder backup](F027-folder-backup.md) |
| TRN-11 | [F031 Checksum verification](F031-checksum-verification.md) |

## How firm these specs are

Requirements come from the PRD, the design and the architecture. For features whose design screens say "Not designed", the detail beyond the PRD line is a proposal. Nothing has been built or tested yet.

## Decisions resolved (30 Dec 2026)

- **`minSdk`:** 31 (Android 12+).
- **Namespace / package prefix:** `com.rud0lf.pocketsftp`.
- **All files access** (F009): keep `MANAGE_EXTERNAL_STORAGE` in `:storage:allfiles` (`allFiles` flavor) and keep `picker` flavor clean without it.
- **Notification permission** (F010, F014): ask `POST_NOTIFICATIONS` on Android 13+ on first upload; non-blocking if denied.
- **Modified times** (F015, F027): preserve original file modified times during transfers.
- **Crash reporting** (F019): `CrashReporter` interface in `:platform` backed by an opt-in no-op implementation for v1.0 (no third-party tracking SDK).

Items marked "proposal" under Open points are additions not found in the PRD, design or architecture. Confirm them before building.
