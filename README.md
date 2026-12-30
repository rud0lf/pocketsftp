# PocketSFTP

**PocketSFTP** is a native Android app (Kotlin, Jetpack Compose, Material 3) for fast, safe, zero-friction file and folder transfers between an Android phone and an Ubuntu computer over standard SFTP — with **no custom server daemon, no cloud relay, no account, no ads, and no tracking**.

---

## Why PocketSFTP?

Most file-transfer and SFTP apps on Android fall into one of two traps:
- **Power-user SSH clients** expose dense terminal-era menus, raw flags, MD5 fingerprints, silent host-key prompts, and cluttered multi-protocol chrome when all you want is to move photos, documents, or folders to your laptop.
- **Consumer transfer apps** rely on proprietary desktop agents, cloud relays, accounts, ads, subscriptions, or telemetry.

**PocketSFTP focuses on doing one job exceptionally well:**

| Area | PocketSFTP | Typical alternatives |
| --- | --- | --- |
| **Server requirements** | Standard OpenSSH (`openssh-server`) only — nothing extra to install | Custom desktop app, relay daemon, or web UI |
| **Privacy & business model** | Zero accounts, zero ads, zero trackers, zero cloud; crash reporting off by default with `CrashLogSanitizer` | Cloud relays, analytics SDKs, ads, or paywalls |
| **Modern OpenSSH support** | Supports **Ubuntu 22.04 / 24.04 / 26.04**, including OpenSSH 10.2 `mlkem768x25519-sha256` (SSHJ `0.50.0` + BouncyCastle `1.87`) | Older bundled SSH stacks that fail on newer Ubuntu releases |
| **Host identity security** | Strict TOFU — blocks authentication until the user approves the OpenSSH `SHA256:` fingerprint, pins algorithm & key, and stops hard on identity changes | MD5 fingerprints, auto-accepting unknown keys, or buried warnings |
| **Key login setup** | One-tap Ed25519 key generation, byte-preserving idempotent `~/.ssh/authorized_keys` merge (`0700`/`0600`), separate verification login before removing the saved password | Manual `ssh-copy-id` commands or risky overwrites |
| **fail2ban safety** | Never auto-retries rejected credentials (`LOGIN_REJECTED`) | Silent auth retry loops that trigger SSH lockouts |
| **Data integrity** | Transactional `.part` writes, `fsync@openssh.com`, size check, atomic `posix-rename@openssh.com` (with backup/restore fallback), never silently overwrites, preserves original modified times (`mtime`) | Direct overwrites, corrupted partial files, lost timestamps |
| **Resilience** | 30 s SSH keep-alive, liveness checks, transparent reconnect (up to 2 retries on transient transport drops) + reconnect dialog that preserves selected files, ~1 MiB rewind/resume, background transfers via UIDT (API 34+) / foreground service (API 31–33) | Aborted transfers on idle timeouts or screen-off; forcing users to re-select files |
| **Android 17 & storage hygiene** | `minSdk 31`, `targetSdk 37`; handles `ACCESS_LOCAL_NETWORK` cleanly; isolates `MANAGE_EXTERNAL_STORAGE` strictly inside the `allFiles` flavor (`picker` flavor omits it completely) | Broad permissions baked into every build |
| **UX & design** | Modern Material 3 with plain language (*"computer"*, *"folder"*), smooth `HorizontalPager` Phone/Computer tabs, full-screen destination picker starting at `/`, edge-to-edge layout | Fragmented, dated multi-pane menus |

---

## How the App Works

### 1. Setup & Authentication Flow (`:feature:connect`, `:protocol:sftp`, `:data`)
1. **Welcome & Add Computer (S01–S02):** Enter a friendly name, host/IP, port (default `22`), username, and password (optionally remembered, encrypted at rest using Android Keystore **AES-256-GCM**).
2. **Local Network Permission (S03):** On Android 17 (API 37+), requests `ACCESS_LOCAL_NETWORK` with a clear rationale before attempting LAN/CGNAT/`.local` connections.
3. **Verify Identity / Changed Identity (S04–S05):** Connects via `SftpProtocolProvider` and computes the OpenSSH `SHA256:` fingerprint (not SSHJ's legacy MD5 output). Authentication is completely blocked until the user explicitly approves a new key. If a previously pinned key changes, the connection stops immediately with a dual-confirmation security warning.
4. **Optional Key Login Setup (S06):** Generates an Ed25519 key pair on-device, safely appends the public key to `~/.ssh/authorized_keys` (`0700` dir / `0600` file) without altering existing bytes, and verifies login on a **separate** connection. Only after verification succeeds does it remove the saved password and switch the profile to `AuthKind.PUBLIC_KEY`.
5. **Setup Help (S24):** Includes copyable Ubuntu setup commands (`openssh-server`, `ufw`, `hostname -I`, `ssh-keygen -lf`).

### 2. Browsing & File Management (`:feature:browser`)
- **Single-route `HorizontalPager`** hosts both **Phone** and **Computer** tabs under one persistent `TopAppBar` and animated `PillSegmentedTabs` for flicker-free switching.
- **Computer tab** browses the remote server starting from **`/`** (respecting normal Linux permissions). New uploads still default to the server's home directory (`canonicalHome()`).
- **Phone tab** adapts to the build flavor:
  - `allFiles` flavor: prompts for All files access (S27) and browses local storage via `:storage:allfiles`, falling back to the system picker if declined.
  - `picker` flavor: excludes `MANAGE_EXTERNAL_STORAGE` completely and uses Android's document picker (`OpenMultipleDocuments`) + `MediaStore` (`Download/PocketSFTP`).
- Supports natural sorting (folders first; by name, size, or date), hidden files toggle, pull-to-refresh, delayed loading skeletons (300 ms), multi-select, create folder, rename, delete (symlink-safe recursive delete), and **Share to PocketSFTP** (`ShareTargetActivity`, `ACTION_SEND` / `ACTION_SEND_MULTIPLE`).
- **Full-screen destination picker (S30):** Tapping **Change destination** opens a full-screen picker starting at the current upload destination with clickable breadcrumbs all the way up to `/` and an inline **New folder** button.

### 3. Seamless Auto-Reconnect & Recovery
- `SftpProtocolProvider` sends SSH keep-alive packets every **30 seconds** and exposes `RemoteSession.isAlive` (`client.isConnected && client.isAuthenticated`).
- `ActiveBrowseSessionHolder` uses thread-safe, identity-checked invalidation so a stale coroutine never closes a freshly opened session.
- `SavedSessionConnector.withRemoteSession { ... }` (mutex-guarded) checks liveness before every remote operation and transparently reconnects + replays up to **2 retries** on transient transport/socket drops (`SshErrorMapper.isTransportDrop`).
- Non-retryable failures (`LOGIN_REJECTED`, `HOST_KEY_CHANGED`, `LOCAL_NETWORK_DENIED`, `NO_SAVED_CREDENTIALS`) stop immediately without retrying and trigger a **Connection ended** dialog (Option 1a) with a **Reconnect** button — keeping the user's selected files and destination intact.
- Pre-flight connection checks inside `enqueueUpload` and `enqueueDownload` prevent doomed jobs from entering the transfer queue when disconnected without saved credentials.

### 4. Transfer Engine & Background Execution (`:transfer:engine`, `:transfer:android`)
- Pure Kotlin/JVM `TransferEngine` backed by Room (`transfer_job` & `transfer_item`, schema v2 with explicit `MIGRATION_1_2` and no destructive fallback).
- Runs up to **2 concurrent transfers** with 500 ms throttled progress updates, 3 s checkpoints, and ~1 MiB rewind on resume.
- Recursive folder expansion preserves empty folders and skips symlinks as `SKIPPED`.
- **Conflict resolution (S15):** Pauses on name conflicts with **Keep both** (default), **Replace**, or **Skip** plus **Apply to all conflicts**.
- **Retries:** Exponential backoff (up to 3 attempts) strictly for retryable errors (`UNREACHABLE`, `TIMEOUT`, `TEMPORARY_IO`). Never retries `LOGIN_REJECTED`.
- **Background host:** Uses User-Initiated Data Transfer (UIDT) `JobService` on API 34+ (`TRANSPORT_WIFI`, works on LANs without internet) and a `dataSync` foreground service on API 31–33.
- **Queue & summary (S14 & S16):** Pause/resume all or per item, inline cancel, retry failed, live speed/progress, and a **Clear** button (`DeleteSweep`) that removes finished/skipped/failed/cancelled items without touching active work.

---

## Module Architecture

PocketSFTP is organized into **14 Gradle modules** with strict dependency rules enforced by the `checkModuleBoundaries` Gradle task:

```
:app                Hilt wiring, MainActivity, ShareTargetActivity, R8 rules, flavors (allFiles / picker)
:core:api           Pure Kotlin/JVM contracts (explicitApi()), errors, models, test fixtures
:core:ui            Material 3 theme (dynamic color off), reusable components, string resources
:data               Room v2 database, Keystore AES-256-GCM CredentialStore, repositories
:protocol:sftp      SSHJ 0.50.0 + BouncyCastle 1.87 SFTP provider, file system, error mapper
:storage:allfiles   Optional MANAGE_EXTERNAL_STORAGE adapter (allFiles flavor only)
:storage:media      MediaStore (Download/PocketSFTP) & SAF content:// streaming adapter
:transfer:engine    Pure Kotlin/JVM transfer state machine, queue, reducer, retries
:transfer:android   UIDT JobService (API 34+), ForegroundService (API 31–33), notifications
:platform           Permission gateway, local network socket factory, CrashReporter & sanitizer
:feature:connect    S01–S06 onboarding, edit computer, trust/changed-key dialogs, key setup
:feature:browser    S07–S13, S18, S27–S30 dual-tab file browser, full-screen destination picker
:feature:transfers  S14–S16 transfer queue, conflict dialog, completion summary
:feature:settings   S23–S24 settings and Ubuntu setup help
```

> **Boundary rules:** Feature modules never depend on each other or on concrete adapter modules (`:data`, `:protocol:*`, `:storage:*`). `:core:api` and `:transfer:engine` remain pure Kotlin/JVM with no Android framework dependencies.

---

## Tech Stack

- **Language & UI:** Kotlin `2.2.10`, Jetpack Compose, Material 3, Navigation Compose `2.10.2`
- **DI & Persistence:** Hilt `2.61`, KSP `2.2.10-2.0.2`, Room `2.8.5`
- **Networking / SSH:** SSHJ `0.50.0`, BouncyCastle `1.87` (`bcprov-jdk18on`, `bcpkix-jdk18on`), SLF4J `2.0.17`
- **Build:** AGP `9.5.3`, Gradle convention plugins (`build-logic`), `minSdk = 31`, `compileSdk = 37`, `targetSdk = 37`

---

## Building & Testing

### Prerequisites
- Android Studio (latest supporting AGP `9.5.3` and SDK 37)
- JDK 17+

### Flavors
- **`allFiles`**: Includes `:storage:allfiles` (`MANAGE_EXTERNAL_STORAGE`) for direct browsing of phone storage.
- **`picker`**: Omits `MANAGE_EXTERNAL_STORAGE` completely; uses Android's system picker and `MediaStore`.

### Useful Gradle Commands
```bash
# Run boundary check, unit tests, and build both debug APKs
./gradlew checkModuleBoundaries \
  :core:api:test \
  :transfer:engine:test \
  :platform:testDebugUnitTest \
  :protocol:sftp:testDebugUnitTest \
  :storage:allfiles:testDebugUnitTest \
  :feature:connect:testDebugUnitTest \
  :feature:browser:testDebugUnitTest \
  :app:assembleAllFilesDebug \
  :app:assemblePickerDebug

# Build R8-minified release APK
./gradlew :app:assembleAllFilesRelease
./gradlew :app:assemblePickerRelease
```

---

## Security & Privacy Highlights

- **Encrypted secrets:** Saved passwords and Ed25519 private keys are encrypted via Android Keystore **AES-256-GCM** and excluded from Android Auto Backup / device-to-device transfer (`backup_rules.xml`, `data_extraction_rules.xml`).
- **No secret logging:** `Secret` and `GeneratedKeyMaterial` redact `toString()`, and `CrashLogSanitizer` strips hosts, usernames, paths, and file names.
- **No destructive DB migrations:** Room schema migrations are explicit (`MIGRATION_1_2`).
- **Strict manifest isolation:** `MANAGE_EXTERNAL_STORAGE` is declared only in `:storage:allfiles/src/main/AndroidManifest.xml`, so the `picker` flavor never requests it.

---

## Documentation & Specs

- Product, architecture, and design docs live in [`docs/`](docs/).
- Feature specifications (`F001`–`F020`) and cross-cutting rules live in [`specs/`](specs/README.md).
