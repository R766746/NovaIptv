# Android TV Storage, Backup & Add Playlist Redesign (2026-09-14)

## Overview
This document provides full architectural and implementation context for upcoming AI agents and human developers regarding the Android TV storage subsystem, backup/restore dialogs, runtime permissions, and the Add Playlist UI redesign.

---

## 1. Native In-App Local Media & Storage Browser
- **Problem**: Android TV OS (especially Android 9/10/11 on devices such as Xiaomi Mi TV, Chromecast with Google TV, etc.) frequently lacks the system SAF `DocumentsUI` (`com.google.android.documentsui`) package. Launching `ACTION_OPEN_DOCUMENT` or `ACTION_CREATE_DOCUMENT` causes an `ActivityNotFoundException` ("No app found to handle this intent").
- **Solution Architecture**:
  - `LocalMediaRepository.kt` (`data/local/media`):
    - Queries Android `MediaStore.Video.Media` and `MediaStore.Audio.Media` for indexed files.
    - Scans mounted storage directories: root internal storage (`/storage/emulated/0`), Downloads, Documents, app external files directory (`context.getExternalFilesDir(null)`), and external USB volumes (`/storage/XXXX-XXXX` or `/mnt/media_rw`).
    - Exposes directory tree traversal (`StorageNodeItem`) with navigation into subdirectories and `..` (parent) navigation.
  - `LocalMediaBrowser.kt` (`ui/playlist`):
    - Full Leanback TV Compose interface with D-Pad focus navigation.
    - Segmented tabs: Videos, Music & Audio, Folders & USB.
    - Instant preview/playback using `PlayTarget.localMedia(uri, title)` routed to ExoPlayer (`PlayerScreen`).
    - One-click M3U/M3U8 import for local playlist files.

---

## 2. In-App Backup & Restore Dialogs (Zero SAF Dependency)
- **Problem**: Previously, Backup & Restore relied on `ACTION_CREATE_DOCUMENT` and `ACTION_OPEN_DOCUMENT`.
- **Solution Architecture**:
  - `BackupManager.kt` (`data/backup`):
    - Overloaded `export(file: File)` and `restore(file: File)` to work directly with standard file handles while preserving JSON payload versioning (v1), checksum validation, and schema security.
  - `BackupDialogs.kt` (`ui/settings`):
    - `BackupExportDialog`: Lists eligible destination directories (Downloads, Documents, USB storage), prompts for backup name, and writes `vesper-backup-YYYY-MM-DD.json`.
    - `BackupRestoreDialog`: Scans internal storage and USB storage for `.json` backups, displays file metadata (path, size, date), and confirms restore.
  - **Automatic Permission Request**:
    - Both dialogs automatically check runtime storage permissions (`READ_EXTERNAL_STORAGE` on API <= 32 and `WRITE_EXTERNAL_STORAGE` on API <= 29).
    - Triggers the TV system permission prompt if missing.
    - If denied, displays an in-dialog focusable Leanback card with an explicit "Grant Permission" button.
    - Immediately upon permission grant, rescans storage destinations/files without requiring dialog dismissal or reload.

---

## 3. Direct Backup Restore on First Launch
- **Problem**: First-time users or users who cleared app data on a new device could not restore their saved backup without first setting up a dummy playlist to navigate past the initial setup screen into Settings.
- **Solution Architecture**:
  - Injected `BackupManager` into `AddPlaylistViewModel.kt`.
  - Added `restoreBackup(file: File, onDone: () -> Unit)` in `AddPlaylistViewModel`:
    - Reads and applies the backup JSON payload (playlists, favorites, channel overrides, user settings).
    - Marks `firstRunDone` as true in `SettingsRepository`.
    - Invokes `onDone()`, routing directly to the populated Home screen.
  - Added **"RESTORE BACKUP"** as a first-class tile in `AddPlaylistScreen.kt`.

---

## 4. Add Playlist Screen Redesign & Clutter Elimination
- **Problem**: The screen suffered from button duplication:
  - *"List Playlists"* was in both the top-right header and the bottom action bar.
  - *"Login through mobile"* was in the grid, the bottom action bar, and inside the M3U/Xtream forms.
  - *"Restore from backup"* was in the grid and the bottom action bar.
  - The redundant bottom action row consumed scarce vertical space, forcing vertical scrolling on TV displays (540dp Compose window height).
- **Solution Architecture**:
  - Eliminated the redundant bottom action bar completely.
  - Transferred auxiliary actions to the top-right header pills:
    - `LIST PLAYLISTS ->` (visible when playlists exist).
    - `✕ Cancel` (returns to previous screen).
  - Redesigned `ChooserGrid` into a symmetrical, single-page **4 columns × 2 rows** TV grid:
    - **Row 1**: `M3U PLAYLIST`, `XTREAM CODES`, `1 STREAM PANEL`, `STALKER PORTAL`
    - **Row 2**: `LOCAL MEDIA`, `SINGLE STREAM`, `RESTORE BACKUP`, `MOBILE SETUP`
  - Tile styling (`ModeTile`):
    - 108dp height (total content height ~340dp, leaving ~200dp margin; 100% single-page visibility on all TV screens).
    - 36dp rounded accent badge containing the icon.
    - Bold uppercase 13sp title (no clipping).
    - 10sp muted descriptive subtitle.
    - D-Pad focus: scale 1.04x, neon accent glow border, title highlight.
  - Cleaned `M3uForm` and `XtreamForm` by removing redundant duplicate buttons to match `OneStreamForm` and `StalkerForm` (`[ Add Playlist ]` and `[ Cancel ]`).

---

## 5. Verification & Testing Commands
```bash
./gradlew compileDebugKotlin --stacktrace
./gradlew testDebugUnitTest --stacktrace  # 265 / 265 passed
./gradlew lintDebug --stacktrace          # 0 errors
./gradlew :app:assembleDebug --stacktrace
```

Physical TV Deployment:
```bash
adb -s <device-id> install -r app/build/outputs/apk/debug/app-debug.apk
adb -s <device-id> shell am start -n studio.vesper.player.debug/com.nova.iptv.MainActivity
```
