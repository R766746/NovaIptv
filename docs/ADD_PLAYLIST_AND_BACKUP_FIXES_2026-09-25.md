# Add Playlist + Backup Restore fixes (2026-09-25)

Field report from the website build (`arena/01a0bfdd-novaiptv` @ `abd2635`): focus problems on the
initial **Add Playlist** screen, hardware BACK asking to exit the app, and the
**"You don't have an app that can do this"** toast still appearing on **Restore backup**.

---

## 1. Focus was invisible on "Advanced settings"

`SmartForm` rendered the M3U advanced toggle as a bare `Text` with
`Modifier.dpadClickable { … }` and no focus modifier at all. D-pad focus moved onto it with zero
visual change, so it read as "focus was lost".

Now it is a real focusable row: `focusHighlight` (accent tint + accent ring + scale) plus an
accent/bold label and an expand/collapse chevron, matching `TabButton` in `LocalMediaBrowser`.
`Field` also turns its label accent when focused, and `SmartForm` requests focus on the first
field on entry so the form never opens dead.

## 2. BACK on Add Playlist asked to exit the app

`NovaNav`'s `BackHandler` fell through to `else -> exit = true` because Add Playlist is the *first*
screen of a fresh install (Splash is popped when we land there), so
`nav.previousBackStackEntry == null`.

The decision is now a pure, unit-tested function:

```kotlin
internal fun backDecision(route: String?, hasPreviousBackStackEntry: Boolean): BackDecision
```

`addPlaylist` (and `addPlaylist?mode=mobile`) → `GO_HOME`: pop if there is something to pop,
otherwise `navigate(Home) { popUpTo(0) { inclusive = true } }`. Home/Splash still ask before
exiting, player still pops. `BackDecisionTest` locks the rule in.

## 3. "You don't have an app that can do this" — root cause

The previous fix wrapped `filePickerLauncher.launch(...)` in `try/catch
(ActivityNotFoundException)`. That can never fire on Android TV:

* TV builds register **stub** activities for `ACTION_OPEN_DOCUMENT` / `ACTION_CREATE_DOCUMENT` in
  `com.google.android.tv.frameworkpackagestubs` (`Stubs$DocumentsStub`). Launching one does not
  throw — it shows the system toast and finishes. (CommonsWare documented this in 2017; still true
  on current TV builds: <https://commonsware.com/blog/2017/12/27/storage-access-framework-missing-action.html>)
* So `resolveActivity()`/`queryIntentActivities()` returning non-null is **not** evidence a picker
  exists, and no exception is raised for a `try/catch` to catch.

### Fix

* New `core/util/DocumentPickerAvailability.kt` probes the platform and **rejects the framework
  stub** (`frameworkpackagestubs`, `stubs`, `.stub`, `Stub` in the class name). The duplicate
  `isRealPicker` logic (and its `FEATURE_LEANBACK` short-circuit) in `SettingsScreen` now calls it.
* `BackupRestoreDialog` only launches the system picker when a real one exists. Otherwise the
  footer button reads **BROWSE STORAGE** and opens an in-app browser over
  `LocalMediaRepository.getBackupBrowserRoots()` / `getBackupFolderContents()` (new — folders plus
  `.json` files; `getFolderContents` only surfaced media/playlist files).
* Both backup dialogs now register a `BackHandler` and move focus to their first row on open, so a
  TV dialog never opens with nothing focused.
* `AddPlaylistScreen` lost two dead `OpenDocument` launchers that were declared but never
  launched — the same toast trap waiting to be wired up.
* `<queries>` gained `CREATE_DOCUMENT` / `OPEN_DOCUMENT_TREE` so the probe is reliable under
  Android 11+ package visibility.

### Scoped storage

`targetSdk = 36`, so direct `File` access to Downloads/Documents is blocked on Android 11+ and
`READ_EXTERNAL_STORAGE` is `maxSdkVersion="32"`. With no SAF picker on TV, backups outside the
app's own folder were unreachable. The dialogs now detect that and offer the system
**All files access** page (`MANAGE_EXTERNAL_STORAGE`, requested only when no real picker exists —
never on phones), then rescan. The in-app browser always lists the app's own external folder,
which needs no permission at all.

## 4. Other fixes in the same pass

* `LocalMediaBrowser` grids use `TvLazyVerticalGrid` so held D-pad is throttled like every other TV
  rail in the app.
* Both backup dialog panes are `verticalScroll` so the grant card plus the file list cannot
  overflow a 720p TV window (540dp).

## Verification

* `python3 tools/static_checks.py` — 181 files, no missing imports / unresolved symbols /
  unbalanced braces / unknown `R.string` (only pre-existing unused-import warnings).
* New unit tests: `BackDecisionTest`, `DocumentPickerAvailabilityTest`.
* Device gate: install on the TV and re-run Add Playlist → Advanced settings (focus ring), BACK
  from Add Playlist (lands on Home), Restore backup → BROWSE STORAGE (browse to the .json, no
  toast).
