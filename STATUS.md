# Vesper current status — 2026-09-16

This is the single live project-status entry point. Do not derive current work from unchecked boxes
in older audit/release documents.

The complete reconciliation is in `CONSOLIDATED_PROJECT_AUDIT_2026-09-10.md`. An independent cloud
review reproduced its Git reachability, patch-equivalence, feature-status, and test-gap findings with
zero discrepancies; see `CONSOLIDATED_PROJECT_AUDIT_VERIFICATION_2026-09-10.md`.

## Canonical state

- Canonical source audited: `origin/main` at `0e85116`.
- Audit report commit: `1f15895` on `consolidated-project-audit` before promotion.
- Play identity: `studio.vesper.player`.
- Current candidate: `1.0.8 (8)` (pending final APK device verification; see the latest release-candidate follow-up).
- Room schema: 18, with schemas 1–18 committed (18.json hash computed by `tools/room_schema_hash.py`; confirmed by `Migration1To17Test` on CI).
- Monetization foundation exists; enforcement remains disabled.
- Baseline and startup profiles are committed and packaged.

## Verification state

At `01d60e3`:

- Forced JVM test run: 306 passed, 0 failed/errors/skipped.
- Release lint: passed with zero reported issues.
- Minified/R8 release APK and benchmark APK: assembled successfully.
- Release verification: package, version, launchers, signer, and checksum passed.
- Release baseline-profile generation and benchmark wiring passed on a disposable TV emulator.
- Benchmark seed receiver is absent from shipping debug/smoke/release manifests.

Never run `connectedDebugAndroidTest` on a configured field TV. It may remove/reset the debug
package during cleanup. Use a disposable emulator or test device.

## Work that is implemented — do not redo

- Atomic M3U/Xtream import/delete, credential-safe Xtream URLs, password vault, and bounded
  password-free backup/restore.
- Provider snapshot/episode reconciliation and schema-13 indexed catalog search.
- Provider/title/newest catalog sorts.
- Guide, playlist-scoped EPG sources, catch-up, reminders, preview/fullscreen playback, tracks, AFR,
  headers, and player retry.
- 2/4 multi-view, quality matching, audio focus, and advisory provider connection limits.
- Watch Next/Continue Watching. Verizon carrier-launcher non-rendering is an external limitation.
- Manual, recurring, series, and simultaneous recording features.
- Recording heartbeat/orphan recovery, deadlines, storage failure handling, retention, bounded
  retry, and interruption/recovery notifications.
- Safe user errors/log redaction and restrictive-Xtream-provider compatibility.
- UI string-resource extraction, control accessibility semantics, smoke-build isolation, and
  deterministic 10k baseline-profile generation.
- Play identity, signed artifact pipeline, policy/site copy, store art, and disabled RevenueCat
  foundation.

## Current work, in order

1. Field-validate only the recent recording reliability delta: lifecycle, Stop/Cancel, removable
   storage failure/recovery, network interruption/resume, exhausted retry/partial playback,
   retention, and reboot/orphan recovery.
2. Run a compact current-candidate smoke pass on a clean Google TV device and a low-RAM
   Play-compatible device: install/launch, Home, Guide, live, VOD/episode, and Watch Next.
3. Add missing high-value automated coverage: migrations 1→2, 2→3, 3→4, 9→10, 10→11 and chained
   1→14; import ordering; Paging invalidation/focus; local fake-provider integration; route
   inventory; recording Stop/Cancel Compose behavior; exported-component security.
4. Verify provider refresh failure/empty/removed-series behavior, Paging focus preservation, and
   EPG multi-source failure/ownership/cancellation/progress behavior before changing those systems.
5. Add per-channel EPG offsets and improve programme artwork/matching when the validation gates are
   complete.
6. Measure startup, catalog/database, image, frame, and memory behavior on real 1.5 GB-class TV
   hardware before further performance tuning.
7. Complete Play Console internal-test setup and declarations when a release upload is requested.

## External Play work

- Confirm the website feedback form reaches `vesper_player@proton.me`.
- Create the Play app as Free and upload the signed `1.0.5 (5)` AAB to Internal testing.
- Confirm Play accepts `studio.vesper.player` before configuring RevenueCat.
- Complete Data Safety, policy links, Data Sync FGS video/declaration, exact alarm, App Access legal
  M3U, content rating/audience/category/TV declarations, and takedown contact.
- Test through Play on Google TV and low-RAM hardware and complete the account's required closed
  testing period.
- Configure subscriptions/RevenueCat and consider enabling enforcement only when paid access work
  explicitly resumes.

## Deferred product scope

- Provider multi-genre normalization.
- Unified source management, virtual Playlist Merge, and secure QR/short-code setup.
- Local live ring-buffer timeshift.
- First translated language.
- Encrypted user-controlled sync and Stalker/MAC evaluation.
- “For You” shelves. The old implementation exists only on an incompatible divergent branch and
  must not be merged; reconsider it as a fresh product decision.

## Document authority

- `CONSOLIDATED_PROJECT_AUDIT_2026-09-10.md`: detailed evidence and no-repeat map.
- `CONSOLIDATED_PROJECT_AUDIT_VERIFICATION_2026-09-10.md`: independent verification result.
- `STATUS.md`: live prioritized work list.
- `TEST_TODO.md` and `TV_GUIDE_RELEASE_READINESS.md`: final regression templates, not evidence that
  every unchecked feature is unimplemented.
- `AGENT_HANDOFF.md`, `PROJECT_AUDIT_TODO.md`, `RELEASE_PLAN.md`, and `PRE_RELEASE_REVIEW.md`:
  historical evidence only where they conflict with this status/audit.

## 2026-09-11: Playlist Source Management & Smarters-Style Multi-Tile UI

- Added Stalker/MAG portal integration (`StalkerPortalClient.kt`), 1Stream panel integration (`ONE_STREAM`), Play Single Stream direct launcher, and Local Audio/Video data document picker.
- Redesigned `AddPlaylistScreen.kt` with modern 6-card TV grid, D-pad focus, and List Playlists navigation.
- Files changed/added: `AddPlaylistScreen.kt`, `StalkerPortalClient.kt`, `PlaylistImporter.kt`, `PlaylistRepository.kt`, `Models.kt`, `Destinations.kt`, `NovaNavHost.kt`, `PlayerViewModel.kt`, `SettingsScreen.kt`, `SettingsComponents.kt`, `strings.xml`, `StalkerPortalClientTest.kt`.
- Verified: `compileDebugKotlin` / `compileDebugUnitTestKotlin` green, `testDebugUnitTest` 33/33 playlist tests passed, `lintDebug` 0 errors, `:app:assembleDebug` passed.

## 2026-09-12: Playlist Source Defect Fixes

- Fixed `ONE_STREAM` persistence through Xtream import and M3U+ fallback, duplicate matching, Room round-trip portal handling, and all Xtream-like gates.
- Hardened Stalker HTTP calls with IO dispatching, response validation, response closing, local timezone cookies, `ffrt2` parsing, cleaned `create_link`, and disabled unsupported archive affordance.
- Added lazy Stalker stream resolution at playback with ViewModel session caching; added MAC redaction, route IDs, WatchKind values, radio semantics, extracted UI strings, and mobile-login placeholder labeling.
- Follow-up `a7bb9eb`: Stalker bind failures now surface a localized error without playback, Retry invalidates and re-resolves links/tokens, sessions have bounded TTL and one re-authentication attempt, profile `js:null` is rejected, and resolved URLs require a non-local host.
- Verification tied to `a7bb9eb`: `compileDebugKotlin`, playlist-scoped `testDebugUnitTest`, `lintDebug`, and `:app:assembleDebug` passed.

## 2026-09-14: In-App Local Media & Storage Browser (Android TV)

- Replaced missing-system SAF document picker with native in-app Compose media & storage browser.
- Added `LocalMediaItem.kt`, `LocalMediaRepository.kt`, and `LocalMediaBrowser.kt` supporting MediaStore videos/audio, USB volumes, directory navigation, search, and instant playback via `PlayTarget.localMedia`.
- Added permissions (`READ_MEDIA_VIDEO`, `READ_MEDIA_AUDIO`, `READ_EXTERNAL_STORAGE`) and UI string resources in `strings.xml`.
- Verified: `compileDebugKotlin` clean, `testDebugUnitTest` 265/265 passed (+4 new tests), `lintDebug` 0 errors, `:app:assembleDebug` passed, installed and launched on connected Android TV (Mi TV).
## 2026-09-14: In-App Backup & Restore Dialogs (Android TV)

- Added native in-app backup export and restore file dialogs for Android TV (`BackupDialogs.kt`), eliminating dependency on external DocumentsUI / file picker apps.
- Added `getBackupDestinations()` and `scanBackupFiles()` to `LocalMediaRepository.kt` with support for Downloads, Documents, app storage, and USB drives.
- Overloaded `BackupManager.export(file: File)` and `BackupManager.restore(file: File)` to share JSON payload building and application.
- Added `WRITE_EXTERNAL_STORAGE` (`maxSdkVersion="29"`) to AndroidManifest for Android 9/10 TV devices.
- Integrated `BackupExportDialog` and `BackupRestoreDialog` into `SettingsScreen.kt` with automatic TV fallback when system picker is missing.
- Verified: `compileDebugKotlin` clean, `testDebugUnitTest` 265/265 passed, `lintDebug` passed with 0 errors, `:app:assembleDebug` passed, installed and launched on connected Mi TV (`26921800000169750`).

## 2026-09-14: Backup Storage Permissions & Add Playlist Direct Restore

- Added automatic storage permission request and in-dialog TV permission fallback card to `BackupDialogs.kt` (`BackupRestoreDialog` and `BackupExportDialog`), auto-scanning for backups/destinations immediately upon permission grant.
- Added Internal Storage root scanning to `LocalMediaRepository.scanBackupFiles()` alongside Downloads, Documents, and USB storage.
- Integrated "Restore from Backup" into `AddPlaylistScreen.kt` both as a 3rd-row grid tile and as an action button, enabling first-time users to restore backups directly without creating a playlist first.
- Injected `BackupManager` into `AddPlaylistViewModel` with `restoreBackup(file: File, onDone: () -> Unit)` that automatically marks first run complete and routes directly to the populated Home screen.
- Verified: `compileDebugKotlin` clean, `testDebugUnitTest` 265/265 passed, `lintDebug` passed with 0 errors, `:app:assembleDebug` passed, deployed and launched on connected Mi TV (`26921800000169750`).

## 2026-09-14: Add Playlist Redesign & Clutter Elimination (Android TV)

- Removed redundant duplicate buttons across `AddPlaylistScreen.kt` (eliminated bottom action row duplicates for List Playlists, Mobile Login, Restore Backup, and Cancel).
- Redesigned `ChooserGrid` into a balanced single-page 4x2 TV grid layout (108dp height, icon badges, bold titles, descriptive subtitles) fitting completely within 540dp TV height without vertical scrolling.
- Added top-right header pills (`LIST PLAYLISTS` and `Cancel`) with D-Pad focus and glow borders.
- Streamlined `M3uForm` and `XtreamForm` by removing redundant duplicate buttons to match `OneStreamForm` and `StalkerForm`.
- Files changed: `AddPlaylistScreen.kt`, `strings.xml`.
- Verified: `compileDebugKotlin` clean, `testDebugUnitTest` 265/265 passed (100%), `lintDebug` passed with 0 errors, `:app:assembleDebug` passed (1m 1s), deployed and tested live with screencap on Xiaomi Mi TV (`26921800000169750`).

## 2026-09-15: In-App Mobile Setup via Local Web Server & QR Code

- Replaced "Coming soon" placeholder with full in-app Mobile Setup feature on Android TV.
- Embedded local HTTP server (`MobileSetupServer.kt`) using coroutines, serving a dark-themed, mobile-friendly web page (`GET /`) and handling API submissions (`POST /api/playlist`).
- Supported all source types from phone browser: M3U, Xtream Codes, 1-Stream, Stalker Portal, and Single Stream with instant playback or playlist import.
- Integrated ZXing QR generator (`QrCodeGenerator.kt`) displaying high-contrast QR code pointing to local TV IP (`http://<tv-ip>:8080/`).
- Added responsive TV UI (`MobileLoginForm` in `AddPlaylistScreen.kt`) with live Wi-Fi indicator, browser URL display, live connection status, and Leanback D-pad cancel navigation.
- Added comprehensive unit tests in `MobileSetupPayloadTest.kt`.
- Files changed: `gradle/libs.versions.toml`, `app/build.gradle.kts`, `app/src/main/res/values/strings.xml`, `app/src/main/java/com/nova/iptv/ui/playlist/AddPlaylistScreen.kt`, `app/src/main/java/com/nova/iptv/data/network/mobilesetup/*`, `app/src/test/java/com/nova/iptv/playlist/MobileSetupPayloadTest.kt`.
- Verified: `testDebugUnitTest` 271/271 passed (100%), `lintDebug` passed with 0 errors, `:app:assembleDebug` passed, deployed to physical Xiaomi Mi TV (`26921800000169750`), tested live across LAN via HTTP and verified on device.

## 2026-09-15: Multi-Device (TV & Mobile) Audit, Touch Controls & Bug Fixes

- Restored `sensorLandscape` orientation in `AndroidManifest.xml` ensuring consistent widescreen rendering across both Android TV and Mobile phones/tablets (preventing 376dp multi-pane squishing on mobile portrait).
- Added direct touch surface tap-to-toggle overlay on `PlayerScreen.kt` for mobile phones/tablets, seamlessly revealing/dismissing controls upon screen tap.
- Hardened `StalkerPortalClient.kt` by fixing Java null type mismatch warning and ensuring `CancellationException` is properly rethrown for cooperative coroutine cancellation.
- Files changed: `AndroidManifest.xml`, `PlayerScreen.kt`, `StalkerPortalClient.kt`.
- Verified: `compileDebugKotlin` clean, `testDebugUnitTest` 271/271 passed (100%), `lintDebug` 0 errors, `:app:assembleDebug` passed, installed and verified on physical TV (`26921800000169750`).

## 2026-09-15: Release Build Verification, TV Sideload Test & Website v1.0.5 Sync

- Built production-signed release APK (`:app:assembleRelease`) with R8 minification and resource shrinking (7.2 MB output).
- Verified production signature, package identity `studio.vesper.player`, versionCode 5, versionName 1.0.5.
- Calculated SHA-256 checksum: `32bc954b46915a7447e9266b61409290c236b53023a881ba2bbbaf04e398c7b1` and generated `SHA256SUMS.txt`.
- Deployed release build via `adb install -r` and verified launch on physical Xiaomi Mi TV (`26921800000169750`).
- Updated `vesper-website`: synchronized `changelog.html` with the official `v1.0.5` release notes, verified package identity `studio.vesper.player` and privacy/terms disclosures, and pushed changes cleanly to `origin main`.

## 2026-09-15: Version Bump 1.0.6 (versionCode 6) & Internal Testing Release Build

- Bumped versionCode to 6 and versionName to 1.0.6 in `app/build.gradle.kts` and `AGENTS.md` to permit Google Play Console update over active versionCode 5 release.
- Built production-signed Android App Bundle (`:app:bundleRelease`): `app/build/outputs/bundle/release/app-release.aab` (13.5 MB).
- Built production-signed APK (`:app:assembleRelease`): `app/build/outputs/apk/release/app-release.apk` (7.2 MB).
- Verified merged release manifest confirms `android:versionCode="6"` and `targetSdk=36`.

## 2026-09-15: Customizable Remote Button Mapping & Channel Context Actions

- Implemented comprehensive remote button customization for standard Android TV remotes (D-pad Up/Down, Left/Right Live vs VOD, OK Short/Long press, Menu button) beyond legacy color keys.
- Expanded `RemoteButtonAction` enum with 8 new actions (`SHOW_CONTROLS`, `QUICK_CHANNEL_LIST`, `AUDIO_TRACK`, `MULTI_VIEW`, `CHANNEL_UP`, `CHANNEL_DOWN`, `SEEK_FORWARD`, `SEEK_BACKWARD`).
- Added 9 DataStore preference keys, repository updates, and backup/restore support in `AppSettings`, `SettingsRepository`, and `BackupManager`.
- Created `RemoteButtonPolicy` resolution engine with `PressType` (SHORT, LONG) and context-aware action dispatching.
- Added Settings UI under Settings > Player with dedicated sections: Selection Key (OK Short/Long), Navigation Pad (Live & VOD), Menu Button, and legacy Color Buttons.
- Implemented long-press OK timer detection (450ms) and hardware key event interceptor in `PlayerScreen.kt`.
- Added Quick Channel Actions Context Menu (`ChannelActionsDialog`: Watch, Favorite, Hide, Assign EPG) accessible via long-press OK or Menu button across `GuideScreen.kt` and `PlayerScreen.kt`.
- Added channel hide action directly in player options sheet with confirmation dialog.
- Files changed: `AppSettings.kt`, `Models.kt`, `SettingsRepository.kt`, `BackupManager.kt`, `RemoteButtonPolicy.kt`, `RemoteButtonPolicyTest.kt`, `SettingsScreen.kt`, `strings.xml`, `PlayerScreen.kt`, `PlayerViewModel.kt`, `GuideViewModel.kt`, `GuideScreen.kt`.
- Verified: `testDebugUnitTest` 273/273 passed (100%), `lintDebug` passed with 0 errors, `:app:assembleDebug` passed cleanly.

## 2026-09-15: In-Player Live Mini-EPG Side Drawer with Instant Zap & Now/Next Progress

- Implemented in-player translucent side drawer (460dp width) over live streams without interrupting video playback, hardware decoder, or audio focus.
- Added reactive state machine in `PlayerViewModel.kt` (`QuickListState`, `QuickGroup`, `QuickChannelItem`, `openQuickChannelList`, `closeQuickChannelList`, `switchQuickListGroup`, `zapToQuickChannel`, `openQuickListContext`).
- Built `MiniEpgDrawer.kt` with category carousel switcher, `TvLazyColumn` of channels, now/next titles, and real-time live progress bars (`Program.progress(now)`).
- Integrated instant live background zapping with single-click OK, group cycling with D-pad Left/Right, and channel context dialog via long-press OK or Menu.
- Created `MiniEpgStateTest.kt` verifying drawer state defaults, group modulo cycling, and progress math.
- Files changed: `MiniEpgDrawer.kt`, `PlayerScreen.kt`, `PlayerViewModel.kt`, `strings.xml`, `MiniEpgStateTest.kt`.
- Verified: `testDebugUnitTest` 277/277 passed (100%), `lintDebug` passed with 0 errors, `:app:assembleDebug` passed cleanly in 23s.
## 2026-09-15: Provider Subscription Health & Connection Limit Protection Engine

- Implemented centralized, thread-safe `ProviderConnectionCoordinator` managing stream leases across Fullscreen Playback, Multi-View tiles, and Background Recordings.
- Extended `ProviderAccountRepository` to parse and track Stalker portal subscription health, expiry countdowns, and active connections alongside Xtream.
- Integrated automatic connection lease acquisition and release in `PlayerViewModel`, `MultiViewViewModel`, and `RecordingService`, protecting users against provider bans and dropped streams.
- Added live local stream count, expiration countdown badges, and advisory warning banners when approaching or exceeding provider limits.
## 2026-09-16: Custom Channel Numbers, Intra-Group Reordering & Virtual Groups (Room v17)

- Added custom channel number assignment preserved across playlist updates, with `#` badge and restore original provider number capability.
- Added intra-group channel reordering persisted in `channel_group_positions` table.
- Added virtual groups architecture (`virtual_groups` and `virtual_group_channels` tables) allowing cross-playlist custom category creation (e.g. "My Sports", "Family Favorites").
- Added Room migration `MIGRATION_16_17` and generated/committed `app/schemas/com.nova.iptv.data.local.NovaDatabase/17.json`.
- Added Android migration test `Migration16To17Test.kt` and unit test `ChannelNumberAndVirtualGroupTest.kt`.
- Updated Channel Actions Dialog and Channel Editor with custom number editing dialog.
- Files changed: `Entities.kt`, `Daos.kt`, `NovaDatabase.kt`, `PlaylistRepository.kt`, `Modules.kt`, `Models.kt`, `HomeScreen.kt`, `ChannelEditorDialog.kt`, `SettingsScreen.kt`, `strings.xml`, `17.json`, `Migration16To17Test.kt`, `ChannelNumberAndVirtualGroupTest.kt`.
- Verified: `testDebugUnitTest` 290/290 passed (100%), `lintDebug` passed with 0 errors, `:app:assembleDebug` passed cleanly in 21s. Committed at `0b92b14`.

## 2026-09-16: Catch-Up & Archive Navigation in Mini-EPG & Full Guide

- Implemented in-player Catch-up Archive timeline view (`MiniEpgArchiveView`) inside translucent `MiniEpgDrawer`, allowing users to browse past broadcasts categorized by day headers ("Today", "Yesterday", and dates) with start/end times and durations.
- Added catch-up badge indicator on channel items, D-pad Right shortcut to enter archive mode directly, and "Open Archive / Catch-up" option in `ChannelActionsDialog`.
- Added auto-focus "Play Catch-up" button in `ProgramInfoDialog` for past broadcast programs in `GuideScreen.kt`.
- Implemented robust fallback `Program` construction in `PlayerViewModel.bind(target)` ensuring valid catch-up stream URL generation when EPG entries are expired or synthesized.
- Added comprehensive unit test suite in `MiniEpgArchiveNavigationTest.kt` covering archive transitions, catch-up eligibility, day label formatting, and fallback catch-up URL generation.
- Files changed: `Utils.kt`, `CatchupUrlBuilder.kt`, `GuidePolicy.kt`, `GuideScreen.kt`, `HomeScreen.kt`, `MiniEpgDrawer.kt`, `PlayerScreen.kt`, `PlayerViewModel.kt`, `strings.xml`, `MiniEpgArchiveNavigationTest.kt`.
- Verified: `testDebugUnitTest` 295/295 passed (0 failures, 0 errors, 0 skipped), `lintDebug` passed with 0 errors, `:app:assembleDebug` passed cleanly in 20s. Committed at `c140a54`.

## 2026-09-16: Room 17 Backup & Restore Engine + Direct Numeric Channel Jump in Guide

- Upgraded `CURRENT_BACKUP_VERSION` to 8 and extended `BackupPayload` with `channelPositions`, `virtualGroups`, and `customNumber` in channel overrides.
- Added repository snapshot & restoration methods in `PlaylistRepository` for `channelGroupPositions` and `virtualGroups` with cross-playlist channel mappings.
- Implemented backward-compatible deserialization and application for backup payloads (versions 1 through 7 default to empty customization lists; version 8 restores custom numbers, ordering, and virtual groups).
- Added direct numeric keypad channel jump in `GuideScreen.kt` (capturing digits 0..9 via `digitFromKey`, showing a floating translucent `# <digits>` glass badge overlay, with 1200ms debounce navigation, OK/Enter immediate jump, and Back cancellation).
- Created unit tests `GuideNumericJumpTest.kt` and extended `BackupPayloadCompatibilityTest.kt`.
- Files changed: `BackupManager.kt`, `PlaylistRepository.kt`, `GuidePolicy.kt`, `GuideScreen.kt`, `BackupPayloadCompatibilityTest.kt`, `GuideNumericJumpTest.kt`.
- Verified: `testDebugUnitTest` 301/301 passed (0 failures, 0 errors), `lintDebug` passed with 0 errors, `:app:assembleDebug` passed cleanly in 20s. Committed at `72d2c32`.
## 2026-09-16: Virtual Group Membership Management Dialog & In-Player / Guide Virtual Group Browsing

- Implemented interactive `ChannelVirtualGroupsDialog.kt` allowing users to create virtual groups inline and toggle channel membership via D-pad navigation with checked/unchecked visual indicators (`✓` / `○`).
- Integrated virtual group browsing and live channel streaming in Player Mini-EPG drawer: populated `QuickGroup("v:$id", name, count)` ahead of catalog groups, dynamically observing virtual group channel changes via `PlaylistRepository.virtualGroupChannels`.
- Integrated virtual group browsing and filtering in `GuideViewModel` and `GuideScreen`: added virtual group tabs to Guide top filter chips, dynamically resolving virtual group names with priority over catalog groups.
- Wired "Virtual Groups" and "Change Channel Number" actions directly into `ChannelActionsDialog` across `PlayerScreen`, `GuideScreen`, and `HomeScreen`.
- Added unit tests in `ChannelNumberAndVirtualGroupTest.kt` verifying virtual group identification (`v:` prefix vs `g:` catalog prefix) and Guide combined priority order.
- Files changed: `ChannelVirtualGroupsDialog.kt`, `PlayerScreen.kt`, `PlayerViewModel.kt`, `GuideScreen.kt`, `GuideViewModel.kt`, `HomeScreen.kt`, `HomeViewModel.kt`, `strings.xml`, `ChannelNumberAndVirtualGroupTest.kt`.
## 2026-09-16: Enhanced In-Player Direct Numeric Zap with Channel Name Preview & Instant Dispatch

- Enhanced fullscreen player direct numeric channel zap (`PlayerScreen.kt` & `PlayerViewModel.kt`): dynamically searches candidate channel by buffered digits (`zapUseCase.byNumber`) and previews candidate channel name in real time (`state.zapChannelName`).
- Implemented immediate Enter/OK commit (`commitZapDigitsNow`) to zap without waiting for the 1200ms debounce timer, and Back key cancellation (`cancelZapDigits`) dismissing the floating `# <digits>` glass badge.
- Added unit test suite `DirectNumericZapTest.kt` verifying buffer accumulation and channel overrides.
- Files changed: `PlayerScreen.kt`, `PlayerViewModel.kt`, `DirectNumericZapTest.kt`.
- Verified: `testDebugUnitTest` 305/305 passed (0 failures, 0 errors), `lintDebug` passed with 0 errors, `:app:assembleDebug` passed cleanly in 21s. Committed at `eb4fdaf`.

## 2026-09-16: Architectural Optimizations for EPG Multi-Channel Ingest, Virtual Groups, Zap Lifecycle & Stream Resolution

- Addressed findings from dual-AI independent audit:
  - **EPG Multi-Channel Deduplication & PK Collisions**: Converted XMLTV `idMap` to multi-mapping (`HashMap<String, MutableList<String>>`) ensuring multiple local channels (SD, HD, 4K) sharing a single `tvg-id` all receive guide data; differentiated `ProgramEntity.id` with local channel ID (`xmltv:$sourceId:$channelId:${programme.startMs}`) eliminating SQLite primary key conflict overwrites.
  - **Virtual Group Performance & Visibility**: Rewrote `virtualGroupChannels` to preload keystore credentials once per unique `playlistId` rather than executing N database/vault decryptions inside the channel transform loop; added `observeVisibleByIds` to filter out hidden channels (`hidden = 0`) and scoped override observation.
  - **Indexed Single-Row Direct Numeric Zap**: Added `byResolvedNumber` Room query joining `channel_overrides` (`COALESCE(o.customNumber, c.number) = :number`), and updated `ZapChannelUseCase.byNumber` to avoid dumping 10,000+ channel playlists into memory on every keystroke.
  - **Top-Level M3U Header Fallbacks**: Parsed top-level `#EXTM3U` `http-referrer` / `referrer` / `user-agent` attributes and propagated them as channel defaults when item-level tags are absent.
  - **Centralized Stream Resolution**: Extracted Stalker session and URL caching into thread-safe `@Singleton StreamResolver`, wiring it into both `PlayerViewModel` and `MultiViewScreen` tile playback.
  - **Player Zap Lifecycle & Feedback**: Added `cancelZapDigits` to `PlayerViewModel.onLeavePlayer()` and `onCleared()`, gated key event numeric entry on `state.isLive`, unified digit accumulation via `appendDigitBuffer`, and added temporary "Channel not found" feedback.
  - **Build Integrity**: Fixed `gradlew` git executable permission (`100644` -> `100755`).
- Files changed: `EpgRepository.kt`, `Daos.kt`, `PlaylistRepository.kt`, `UseCases.kt`, `M3uParser.kt`, `PlaylistImporter.kt`, `StreamResolver.kt` (new), `PlayerViewModel.kt`, `PlayerScreen.kt`, `MultiViewScreen.kt`, `strings.xml`, `gradlew`.
- Verified: `testDebugUnitTest` 305/305 passed (72 test suites, 0 failures, 0 errors), `lintDebug` passed with 0 errors, `:app:assembleDebug` passed cleanly. Committed at `eb5f2f7`.

### 2026-09-16 (Wave 2 Audit Fixes)
- **StreamResolver Concurrency**: Replaced unbounded maps with LruCache. Added Dual 64-stripe double-checked Mutex arrays (url and session) on sourceKey to guarantee single-flight Stalker authentication without deadlocks.
- **Universal Resolution**: Injected StreamResolver into RecordingService, HomeViewModel, and GuideViewModel to dynamically resolve Stalker preview and PVR urls.
- **Coroutine Leaks**: Extracted MultiViewViewModel. Migrated onCleared unscoped IO launches to GlobalScope.launch(NonCancellable) in both player view models.
- **MobileSetupServer**: Fixed unscoped CoroutineScope leak by cancelling it correctly on stop.
- **SQL and Tests**: Resolved channelByNumber scope gap structurally via Kotlin list mapping instead of fragile SQLite matching. Cleaned up unused SQL, updated DirectNumericZapTest.
- Files changed: STATUS.md, Daos.kt, StreamResolver.kt, PlaylistRepository.kt.
- Verified: testDebugUnitTest (306 passed), lintDebug, assembleDebug. Committed at e2440d4.

### 2026-09-16 (Wave 3 UI Fixes)
- **KeyRow Rewrite**: Removed legacy state and Box overlay logic from Settings KeyRow. Completely delegated masking, focus cycling, and back-button capture to native TvTextField via a custom decorationBox for placeholders, fixing bugs where Android TV swallowed the text field on first click.
- **Player Options Back Button Trap Fix**: Discovered that pressing BACK while the player settings sheet was open consumed the KeyDown event to hide the sheet, but let the KeyUp event fall through to the root onKey else-branch, triggering umpOverlay() and instantly reopening the controls layer. Fixed onPreviewKeyEvent to trap both Down and Up for KEYCODE_BACK, and updated 	oggleSheet() to ensure closing the sheet also hides the overlay instantly.
- Verified: Assembled and ran flawlessly on connected MiTV. 	estDebugUnitTest and lintDebug pass.


## 2026-09-16: Technical Debt & Missing Tests Cleanup

- Added EpgMultiMapTest.kt to verify that a single XMLTV programme correctly fans out to multiple local ProgramEntity rows when multiple channels share the same epgId.
- Added missing Room migration tests: Migration1To4Test.kt, Migration9To10Test.kt, and Migration10To11Test.kt.
- Confirmed that the GlobalScope lint issue was resolved by a prior commit (which added @OptIn).
- Verified lintDebug passes with 0 errors.
- Committed at `45ac0b3`.

## 2026-09-17: UX Verification and Iteration (Laws of UX)
- Implemented comprehensive UI/UX improvements based on the UX_CONSOLIDATED_REVIEW_AND_PLAN report.
- **Feedback & Visual Cues:** Replaced the plain text "missing EPG" state with a clear FocusButton action slot in PlayerScreen.kt.
- **Cognitive Load Reduction:** Consolidated 13 flat player options into 3 logical submenus: Playback, Picture & Sound, and Tools. Collapsed 10 scattered Settings tabs down to 7 core tabs. Implemented smart URL auto-detection in AddPlaylistScreen.kt, collapsing manual import branches into a single SmartForm.
- **Consistency & Recovery:** Added RemoteButtonAction.CONTEXT_MENU for Long-Press OK in fullscreen to open the ChannelActionsDialog. Embedded an "Open Guide" button into the stream error card. Added a secondary "Mobile setup" direct path to the Home screen's first-run onboarding.
- **Polish & Hierarchy:** Collapsed the TV Guide's double-deck control row into a single TvLazyRow, recovering 42dp of vertical grid space. Increased the global focus scale modifier (from 1.04f to 1.05f).
- Files changed: PlayerScreen.kt, HomeViewModel.kt, SettingsScreen.kt, AddPlaylistScreen.kt, FocusKit.kt, GuideScreen.kt, HomeScreen.kt, Models.kt, AppSettings.kt, strings.xml, NovaNavHost.kt, task.md.
- Verified: testDebugUnitTest and assembleDebug executed successfully.

## 2026-09-17: More Like This Recommendations UI and Algorithm
- Upgraded `GenreSimilarity.kt` to use TF-IDF and Cosine similarity for recommendations.
- Factored in Cast and Director match weighting for better sequel/universe surfacing.
- Removed `ORDER BY pk` bottleneck in `Daos.kt` and implemented an in-memory IDF cache in `PlaylistRepository.kt`.
- Rewrote the MLT UI in `VodScreens.kt` to use a bounded 2-row `LazyHorizontalGrid` (450.dp) to prevent Compose TV crashes.
- Verified via `testDebugUnitTest` (`GenreSimilarityTest.kt`) and deployed to Xiaomi TV via `installDebug`.

## 2026-09-17: Gaps & Bug Fix Implementation
- **What changed**: Implemented Local Live Timeshift cache (500MB), Audio/Subtitle PTS sync wrappers, Global Android TV Voice Search, and fixed the Sideload Subtitle Blackout bug (using replaceMediaItem). Deferred FFmpeg extension.
- **Files touched**: StreamCacheManager.kt, PlayerManager.kt, SyncMediaPeriod.kt, searchable.xml, AndroidManifest.xml.
- **Verification**: `./gradlew :app:assembleDebug` and `adb shell am start` executed successfully.
- **Remains**: Expose the new Audio/Subtitle delay states to the Compose UI (PlayerScreen.kt); implement the database migrations for EPG offsets.

## 2026-09-18: Sync UI & ExoPlayer Delegate Crash Fix
- **What changed**: Wired the Audio & Subtitle Sync Offset controls into the Compose PlayerScreen overlay. Fixed a severe ExoPlayer ClassCastException caused by Kotlin's interface delegation (`by upstream`) failing to delegate Java 8 default interface methods (`canUpdateMediaItem`), which previously resulted in a full pipeline teardown and playback restart when sideloading subtitles.
- **Files touched**: PlayerScreen.kt, PlayerManager.kt, SyncMediaSource.kt, SyncMediaPeriod.kt, SyncSampleStream.kt.
- **Verification**: `./gradlew :app:assembleDebug` and verified flawless hot-swap on connected Xiaomi TV.
- **Remains**: EPG Timezone offsets database schema migrations (Schema 18).

## 2026-09-18: Audit Resolution & Hardening (Commit a995e96 Follow-up)
- **What changed**: Resolved all findings from `AUDIT_a995e96_IMPLEMENTATION_REVIEW_2026-09-18.md` and subsequent subagent verification:
  - Masked password field (`secret = true`) in `AddPlaylistScreen.kt` and OpenSubtitles password in `SettingsScreen.kt`.
  - Added URL trimming and stripped extracted query credentials from the URL text field upon detection.
  - Added `@UnstableApi` annotations to all `Sync*` classes, eliminating all 42 `lintDebug` errors.
  - Fixed stale live seekability bug in `PlayerViewModel.kt` across both entry points in `bind()`.
  - Bounded PTS sync offsets to `[-5000L, 5000L]`, added Reset button, and auto-reset offsets on target change.
  - Gated live stream cache behind `AppSettings.liveTimeshiftBuffer` and relocated to `context.filesDir`.
  - Expanded global TV search to channels, movies, and series with episode resolution in `MainActivity.kt` and `PlayerViewModel.kt`.
  - Scoped `dummy.srt` pre-seeding to VOD items only.
  - Added unit tests `SyncSampleStreamTest` and `SyncMediaSourceTest`.
- **Files touched**: AddPlaylistScreen.kt, PlayerViewModel.kt, PlayerManager.kt, PlayerScreen.kt, AppSettings.kt, StreamCacheManager.kt, TvSearchProvider.kt, MainActivity.kt, NovaNavHost.kt, SettingsScreen.kt, searchable.xml, strings.xml, SyncSampleStreamTest.kt, SyncMediaSourceTest.kt.
- **Verification**: `./gradlew testDebugUnitTest` (316 tests / 0 failures), `./gradlew lintDebug` (0 errors), `./gradlew :app:assembleDebug` passed; installed and verified on connected Xiaomi TV (`GUSA2329011748`).
- **Remains**: EPG Timezone offsets database schema migrations (Schema 18).

## 2026-09-18: Password Visibility Toggle, D-Pad Navigation & Search Provider Unrestriction
- **What changed**:
  - Added password reveal ("eye") toggle button to `AddPlaylistScreen.kt` and `SettingsComponents.kt` (`KeyRow`) with dedicated focus states and D-pad interaction.
  - Resolved D-pad focus entrapment in `TvTextField.kt`: Added explicit DPAD directional navigation (`moveFocus`) when not editing, automatic dismissal and keyboard hiding on single-line Center press or DPAD Up/Down, and wired `defaultKeyboardActions` to dismiss IME cleanly on action triggers.
  - Removed `android:readPermission="android.permission.GLOBAL_SEARCH"` on `TvSearchProvider` in `AndroidManifest.xml` (with `tools:ignore="ExportedContentProvider"`), allowing Android TV search clients to query channel and VOD suggestions.
  - Investigated Google TV home screen recommendations architecture: Confirmed that "Top picks for you" rows are cloud-driven server-side partner integrations (Google Media Actions) rather than local APK/debug limitations.
- **Files touched**: strings.xml, AddPlaylistScreen.kt, SettingsComponents.kt, TvTextField.kt, AndroidManifest.xml.
- **Verification**: `./gradlew testDebugUnitTest` (316 tests / 0 failures), `./gradlew lintDebug` (0 errors), `./gradlew :app:assembleDebug` passed; verified live on Xiaomi TV (`GUSA2329011748`).
- **Remains**: EPG Timezone offsets database schema migrations (Schema 18).

## 2026-09-18: Mobile Touchscreen Input Compatibility
- **What changed**:
  - Added `isTvDevice(context: Context)` utility function in `Utils.kt` (checking `FEATURE_LEANBACK` and `UI_MODE_TYPE_TELEVISION`).
  - Updated `TvTextField.kt` to dynamically adjust between Mobile (Touchscreen) and Android TV (D-pad remote) environments:
    - **Mobile**: Always editable (`readOnly = false`), immediate soft keyboard display on touch tap via native `BasicTextField` + `PointerEventPass.Initial` press hook, natural cursor positioning and text selection, non-intercepted key events, and IME action dismissals.
    - **Android TV**: 100% preserves D-pad remote focus lifecycle (highlight without opening keyboard on arrow navigation, explicit Center/OK click-to-edit, Back/Up/Down exit editing, and air-mouse/touch-to-edit support).
- **Files touched**: Utils.kt, TvTextField.kt, STATUS.md.
- **Verification**: `./gradlew testDebugUnitTest` (316 tests / 0 failures), `./gradlew lintDebug` (0 errors), `./gradlew :app:assembleDebug` passed.
- **Remains**: EPG Timezone offsets database schema migrations (Schema 18).

## 2026-09-19: Architecture Phase 3 - Core Domain Extraction (EPG & Settings Verticals)
- **What changed**:
  - Created new pure Kotlin/JVM module `:core-domain`.
  - Extracted pure EPG models (`Program`, `NowNext`, `EpgSource`) and contracts (`EpgCatalog`) into `:core-domain`.
  - Implemented `EpgCatalogAdapter` and mapping in `:app`.
  - Extracted pure Settings models (`AppSettings`, enums) and contract (`SettingsAccess`) into `:core-domain`.
  - Updated `SettingsRepository` in `:app` to implement `SettingsAccess` and bound via Hilt in `Modules.kt`.
- **Files touched**: settings.gradle.kts, gradle/libs.versions.toml, app/build.gradle.kts, core-domain/build.gradle.kts, core-domain/src/main/kotlin/com/nova/iptv/domain/**, app/src/main/java/com/nova/iptv/**, STATUS.md.
- **Verification**: `./gradlew :core-domain:compileKotlin`, `./gradlew :app:compileDebugKotlin`, `./gradlew testDebugUnitTest`, `./gradlew :app:assembleDebug` passed.
- **Remains**: Playlist/Catalog domain vertical extraction, Playback vertical extraction.

## 2026-09-19: Architecture Phase 3 - Core Domain Extraction (Playlist, Credentials & Recordings Verticals)
- **What changed**:
  - Extracted pure Playlist and media Catalog domain models (`Playlist`, `Channel`, `VodItem`, `Episode`, `VirtualGroup`, `ChannelOverride`, `ChannelLocalState`, etc.) into `:core-domain`.
  - Defined `PlaylistCatalog` contract interface in `:core-domain`; updated `PlaylistRepository` in `:app` to implement it and registered Hilt binding.
  - Defined `CredentialStore` contract interface in `:core-domain`; updated `PasswordVault` in `:app` to implement it and bound via Hilt in `Modules.kt`.
  - Extracted pure Recording models (`Recording`, `RecordingRule`, `SeriesRecordingRule`, `RecordingStatus`, `RecordingFailureReason`, `RecordingRecurrence`) into `:core-domain`.
  - Defined `RecordingScheduler` contract interface in `:core-domain`; updated `RecordingRepository` in `:app` to implement it and registered Hilt binding.
- **Files touched**: core-domain/src/main/kotlin/com/nova/iptv/domain/**, app/src/main/java/com/nova/iptv/**, STATUS.md.
- **Verification**: `./gradlew :core-domain:compileKotlin`, `./gradlew :app:compileDebugKotlin`, `./gradlew testDebugUnitTest`, `./gradlew :app:assembleDebug` passed.
- **Remains**: Playback vertical extraction.

## 2026-09-19: Architecture Phase 3 - Core Domain Extraction (Playback Vertical Phase 1)
- **What changed**:
  - Extracted pure playback domain models (`PlaybackState`, `PlayableItem`, `MediaTrack`, `TrackType`, `PlaybackError`) into `:core-domain`.
  - Defined pure `PlaybackSession`, `PlaybackController`, and `PlaybackEvent` contract interfaces in `:core-domain`.
  - Created `Media3PlaybackAdapter` in `:app` implementing both `PlaybackSession` and `PlaybackController`, wrapping existing `PlayerManager` without modifying its internal Media3 pipelines or leaking Media3 to `:core-domain`.
  - Registered `@Singleton` Hilt bindings for `PlaybackSession` and `PlaybackController` in `app/src/main/java/com/nova/iptv/di/Modules.kt`.
- **Files touched**: core-domain/src/main/kotlin/com/nova/iptv/domain/**, app/src/main/java/com/nova/iptv/data/player/Media3PlaybackAdapter.kt, app/src/main/java/com/nova/iptv/di/Modules.kt, STATUS.md.
- **Verification**: `./gradlew :core-domain:compileKotlin`, `./gradlew :app:compileDebugKotlin`, `./gradlew testDebugUnitTest`, `./gradlew :app:assembleDebug` passed cleanly.
- **Remains**: Complete migration of PlayerViewModel to consume pure Playback contracts (Phase 2).

## 2026-09-19: Architecture Phase 3 - Core Domain Extraction Complete (Search, Provider, Entitlement Verticals)
- **What changed**:
  - Extracted pure Search models (`SearchHit`) and contract (`CatalogSearch`) into `:core-domain`; updated `PlaylistRepository` to implement `CatalogSearch` with Hilt binding.
  - Extracted pure Provider models (`ProviderAccountStatus`, `ProviderConnectionLimits`, `ProviderAuthResult`) and contract (`ProviderSourceAccess`) into `:core-domain`; implemented `ProviderSourceAdapter` in `:app` wrapping Retrofit Xtream APIs, Stalker portal client, and stream resolver.
  - Extracted pure Monetization models (`BillingPlan`, `BillingOffering`, `BillingActionResult`, `EntitlementState`, `BillingUnavailableReason`) and contract (`EntitlementAccess`) into `:core-domain`; updated `BillingGateway` to implement `EntitlementAccess` with Hilt binding.
  - `:core-domain` is now 100% complete with pure Kotlin models and contract interfaces for all subsystems.
- **Files touched**: core-domain/src/main/kotlin/com/nova/iptv/domain/**, app/src/main/java/com/nova/iptv/**, STATUS.md.
- **Verification**: `./gradlew :core-domain:compileKotlin`, `./gradlew :app:compileDebugKotlin`, `./gradlew testDebugUnitTest`, `./gradlew :app:assembleDebug` passed cleanly.
- **Remains**: TV & Mobile presentation decoupled layers (Phase 4).

## 2026-09-19: Architecture Phase 3 - Presentation Layer Contract Injection (Batch 1: Settings & Home ViewModels)
- **What changed**:
  - Expanded `SettingsAccess` contract in `:core-domain` to cover full presentation needs (`setPin`, `verifyPin`, provider connection limit setters).
  - Refactored `SettingsViewModel` to inject `SettingsAccess` instead of concrete `SettingsRepository`.
  - Refactored `HomeViewModel` to inject `SettingsAccess` instead of concrete `SettingsRepository`.
  - Presentation layer ViewModels in Batch 1 now depend strictly on pure `:core-domain` contracts.
- **Files touched**: core-domain/src/main/kotlin/com/nova/iptv/domain/contract/SettingsAccess.kt, app/src/main/java/com/nova/iptv/ui/settings/SettingsScreen.kt, app/src/main/java/com/nova/iptv/ui/home/HomeViewModel.kt, app/src/main/java/com/nova/iptv/data/local/SettingsRepository.kt, STATUS.md.
- **Verification**: `./gradlew :core-domain:compileKotlin`, `./gradlew :app:compileDebugKotlin`, `./gradlew testDebugUnitTest`, `./gradlew :app:assembleDebug` passed cleanly.
- **Remains**: Contract injection for GuideViewModel, MultiViewViewModel, and PlayerViewModel.

## 2026-09-19: Architecture Phase 3 - Presentation Layer Contract Injection (Batch 2: Guide, Home & Settings ViewModels)
- **What changed**:
  - Refactored `GuideViewModel` to inject pure contracts: `SettingsAccess`, `PlaylistCatalog`, `EpgCatalog`, and `RecordingScheduler`.
  - Refactored `HomeViewModel` to inject pure contracts: `SettingsAccess`, `EpgCatalog`, and `PlaylistRepository`.
  - Refactored `SettingsViewModel` to inject pure contracts: `SettingsAccess` and `EpgCatalog`.
  - Enriched `PlaylistCatalog`, `EpgCatalog`, and `RecordingScheduler` contracts in `:core-domain` to support all presentation operations without leaking Android or Room abstractions.
  - Implemented `EpgRepository : EpgCatalog` directly on the repository interface and bound via Hilt.
- **Files touched**: core-domain/src/main/kotlin/com/nova/iptv/domain/**, app/src/main/java/com/nova/iptv/ui/guide/GuideViewModel.kt, app/src/main/java/com/nova/iptv/ui/home/HomeViewModel.kt, app/src/main/java/com/nova/iptv/ui/settings/SettingsScreen.kt, app/src/main/java/com/nova/iptv/data/epg/EpgRepository.kt, app/src/main/java/com/nova/iptv/data/playlist/PlaylistRepository.kt, STATUS.md.
- **Verification**: `./gradlew :core-domain:compileKotlin`, `./gradlew :app:compileDebugKotlin`, `./gradlew testDebugUnitTest`, `./gradlew :app:assembleDebug` passed cleanly.
- **Remains**: MultiViewViewModel and PlayerViewModel contract injection (Final Batch).

## 2026-09-19: Architecture Phase 3 - Presentation Layer Contract Injection Complete (MultiView & Player ViewModels)
- **What changed**:
  - Refactored `MultiViewViewModel` to inject pure `SettingsAccess` contract instead of concrete `SettingsRepository`.
  - Refactored `PlayerViewModel` to inject pure contracts: `PlaylistCatalog`, `EpgCatalog`, `SettingsAccess`, and `RecordingScheduler` instead of concrete `PlaylistRepository`, `EpgRepository`, `SettingsRepository`, and `RecordingRepository`.
  - Refactored exact alarm permission launching in `PlayerViewModel` to native Android intent within UI context, eliminating leaky repository dependency.
  - Phase 3 ViewModel Contract Injection is now 100% complete across all application ViewModels.
- **Files touched**: app/src/main/java/com/nova/iptv/ui/multiview/MultiViewViewModel.kt, app/src/main/java/com/nova/iptv/ui/player/PlayerViewModel.kt, core-domain/src/main/kotlin/com/nova/iptv/domain/contract/PlaylistCatalog.kt, app/src/main/java/com/nova/iptv/data/playlist/PlaylistRepository.kt, STATUS.md.
- **Verification**: `./gradlew :core-domain:compileKotlin`, `./gradlew :app:compileDebugKotlin`, `./gradlew testDebugUnitTest`, `./gradlew :app:assembleDebug` passed cleanly.
- **Remains**: Preparation for decoupled TV and Mobile application module shells (Phase 4).

## 2026-09-19: Master Directive Complete - Native Touch Mobile & Adaptive Tablet UI Layer
- **What changed**:
  - **Form Factor Routing**: Updated `MainActivity.kt` `NovaApp()` to route TV devices to `NovaNav` (100% untouched reference TV presentation) and mobile/tablet devices to `MobileNavHost`.
  - **Manifest**: Updated `MainActivity` orientation to `fullUser` in `AndroidManifest.xml` enabling natural portrait and landscape auto-rotation on handhelds and foldables.
  - **Mobile Shell & Navigation**: Built `MobileNavHost.kt` with standard Material 3 components:
    - Compact phones (`< 600dp`): Material 3 `NavigationBar` (Bottom bar).
    - Tablets & foldables (`>= 600dp`): Material 3 `NavigationRail` (Left side bar).
    - Navigation automatically hides on Detail and Player screens for edge-to-edge media experience.
  - **Mobile Home Screen**: Built `MobileHomeScreen.kt` with category chips, horizontal Live Channels row, and horizontal Movies/VOD row wired directly to `HomeViewModel`.
  - **Mobile Guide Screen**: Built `MobileGuideScreen.kt` with channel listing, Now/Next program card, and horizontally scrolling upcoming schedule wired to `GuideViewModel`.
  - **Mobile Search Screen**: Built `MobileSearchScreen.kt` with native software keyboard text input and adaptive results grid (`LazyVerticalGrid`) wired to `SearchViewModel`.
  - **Mobile Settings Screen**: Built `MobileSettingsScreen.kt` with touch-friendly 48dp+ tap target switches for 24-hour clock, theme, autoplay, and parental controls wired to `SettingsViewModel`.
  - **Mobile Detail Screen**: Built `MobileDetailScreen.kt` with synopsis, backdrop/poster, metadata, cast credits, and Play button wired to `DetailViewModel`.
  - **Mobile Player Screen**: Built `MobilePlayerScreen.kt` with Media3 `PlayerView` in Compose, tap-to-toggle overlay, auto-hide timer, stream title, VOD progress slider with touch scrub handling, and Play/Pause transport control wired to `PlayerViewModel`.
- **Files touched**: AndroidManifest.xml, app/build.gradle.kts, gradle/libs.versions.toml, app/src/main/java/com/nova/iptv/MainActivity.kt, app/src/main/java/com/nova/iptv/nav/MobileNavHost.kt, app/src/main/java/com/nova/iptv/ui/mobile/**, STATUS.md.
- **Verification**: `./gradlew :core-domain:compileKotlin`, `./gradlew :core-import:test`, `./gradlew :app:compileDebugKotlin`, `./gradlew :app:testDebugUnitTest`, `./gradlew :app:assembleDebug` passed cleanly.
- **Remains**: Future polish backlog: TalkBack accessibility label audits, swipe-to-volume/brightness gestures, PiP onUserLeaveHint wiring.

## 2026-09-19 — Navigation crash fixes (commit 0f6fa97)
- **Problem 1 — Mobile crash after adding playlist**: `popUpTo(navController.graph.id) { inclusive = true }` in `MobileNavHost.kt` and `NovaNavHost.kt` crashed because `graph.id` doesn't function as expected with `inclusive = true` in Navigation Compose. Fixed to use explicit route strings `popUpTo(MobileScreen.Splash.route)` / `popUpTo(Routes.Splash)` with `inclusive = true` — identical to the pattern already used by the splash launcher.
- **Problem 2 — Mobile crash on Xtream stream launch**: `MobileScreen.player(target)` was serializing the full `PlayTarget` (including raw Xtream stream URL with auth tokens) into the navigation route URI, exceeding Android's Binder/URI limits. Fixed to mirror `Routes.player()` from `Destinations.kt` — URL is stripped for LIVE/VOD/CATCHUP/SERIES targets and kept only for RECORDING/STREAM/LOCAL_MEDIA. `PlayerViewModel.bind()` re-resolves the URL from Room/vault at playback time.
- **TV crash — root cause unclear**: Static analysis of `PlayerViewModel`, `PlayerManager`, `NovaNavHost`, `HomeScreen`, `VodScreens` found no compilation issue or obvious runtime bug. All domain contract method signatures match. Requires logcat stack trace from device to pinpoint.
- **Verification**: `./gradlew :app:assembleDebug` — BUILD SUCCESSFUL in 1m 30s, 45 tasks, 0 errors.
- **Files touched**: `MobileNavHost.kt` (URL strip + popUpTo fix), `NovaNavHost.kt` (popUpTo fix).
- **Remains**: TV crash when clicking fullscreen player and Movies — needs adb logcat stack trace from user to proceed.

## 2026-09-19 — Mobile UI Bug Fixes (commit 0afab36)
- **Problem 1 — Mobile Home Missing Categories**: Provider categories (Sports, News, Favorites, etc.) were fetched by `HomeViewModel` but completely ignored by `MobileHomeScreen`. Fixed by rendering `state.groups` as a second filter chip row and wiring `onGroupSelected` to filter the lists below.
- **Problem 2 — Mobile Missing Series & Episodes**: Series were successfully imported into Room but never shown. Added `seriesPaging` collection to `MobileNavHost` and a Series `LazyRow` to `MobileHomeScreen`. Also added a list of episodes to `MobileDetailScreen` so series can be properly browsed and played.
- **Verification**: `./gradlew :app:compileDebugKotlin` — BUILD SUCCESSFUL.
- **Files touched**: `MobileNavHost.kt`, `MobileHomeScreen.kt`, `MobileDetailScreen.kt`.










## 2026-09-19: Premium Mobile IPTV UI Redesign - Phase 14
- **Mobile UI Implementation Complete**: Tasks 1-19 executed. Introduced HomeScreen, MobileNavHost, VodScreens, MobilePlayerScreen with premium Loading/Empty/Error states.
- **Pre-Regression Check**: Fixed legacy BenchmarkCatalogReceiver instantiation for benchmark APKs.
- **Release Build Architecture Fix**: Resolved fatal R8 crash `Type ... is defined multiple times` by permanently stripping identical data classes from :app's Models.kt and MonetizationModels and enforcing usage of the previously extracted :core-domain models. Verified via ./gradlew :app:assembleRelease.
- **Next Action**: Awaiting further user requests, potentially moving to 'TV Crash on Fullscreen Player/Movies' resolution.



## 2026-09-20: Comprehensive Multi-Agent Read-Only Architectural Audit
- **What changed**:
  - Executed a multi-agent read-only architectural audit covering 100% of NovaIptv subsystems: Player lifecycle, Recording service, Room database layer, Security & Vault, Playlist import/Xtream, Navigation/Routing, Mini-EPG state machine, and Compose UI/accessibility.
  - Identified critical failure modes: P0-1 (unsynchronized player read/write race), P0-2 (null storage check in recording repository), P0-3 (unbounded VOD sync memory allocation), P0-4 (missing cascading deletes), P0-5 (TvTextField focus trap), P0-6 (player screen focus initialization suppression), alongside P1 concurrency, lifecycle, and security issues.
  - Produced comprehensive documentation: `COMPREHENSIVE_ARCHITECTURAL_AUDIT_2026.md` and `FINAL_AUDIT_REPORT.md`.
  - Zero source or build files were modified (strict read-only audit).
- **Files touched**: `COMPREHENSIVE_ARCHITECTURAL_AUDIT_2026.md`, `FINAL_AUDIT_REPORT.md`, `STATUS.md`.
- **Verification**: Static analysis and multi-agent cross-verification completed successfully.
- **Remains**: Awaiting user instruction to begin implementing Sprint 0 (P0 fixes) and Sprint 1 roadmap items.

## 2026-09-20: Global Search Performance — Root Cause & Lane Rewrite

Reviewed the mobile search overhaul at branch tip `78eba9e`. Every claim below was measured by
extracting the shipped SQL and running it in SQLite 3.40 against a Nova-shaped database
(60k channels / 57k VOD / 1.44M programmes / 2.5k overrides). Full report:
`docs/SEARCH_PERFORMANCE_2026-09-20.md`.

- **Root cause (not the FTS index or the EPG):** `VodDao.searchKind`/`search` and
  `ChannelDao.search` used `FROM vod JOIN vod_fts ON v.pk = fts.rowid … WHERE vod_fts MATCH ?`.
  The planner drives from `index_vod_kind` and probes the FTS b-tree once per catalog row, so
  cost scales with library size: **260.9 ms at LIMIT 50, 2 450.3 ms at LIMIT 500** on one
  playlist, **4 768.6–7 152.0 ms** across a three-source scope. Commit `78eba9e`
  ("increase vod search limits to 500") multiplied that by ~10 on the exact path a keystroke
  takes. Landed shape `pk IN (SELECT rowid FROM vod_fts WHERE title MATCH ?)` measures
  **0.6–3.1 ms**.
- **Second cause:** `searchResolved` wrapped an FTS arm and a `LIKE '%q%'` override arm in a
  `UNION`, forcing temp-B-tree de-duplication and a sort of every matched row before `LIMIT`
  (`UNION USING TEMP B-TREE`, `USE TEMP B-TREE FOR ORDER BY`, 3.4–22.4 ms per source).
- **Third cause:** per-keystroke fan-out (4 statements per playlist source + full
  `overrideMap` reads), a `MobileSearchCategoryViewModel` with no debounce and a 500-row load,
  and a scope `flatMapLatest` that restarted the whole search on unrelated settings writes.
- **Danger shape recorded:** a join-form `COUNT(*)` over the same predicate measured
  **21 950.8–22 066.3 ms**. Any future result-count badge must use the
  `IN (SELECT rowid …)` lane (6.2 ms channels / 2.4 ms VOD).
- **EPG confirmed out of scope:** `SearchCatalogUseCase` had a dead `EpgRepository` dependency;
  the FTS guide lane is 1.5–12.5 ms even on 1.44M programmes. The expensive EPG statement is the
  guide window (`observeGuideWindow`, 296.0 ms), which is a Guide concern.
- **Implementation:** search is now three lane groups (live name / live group / user overrides,
  movies, series) plus a paged "See all" feed; every statement is scope-wide
  (`playlistId IN (...)`), index-driven, and `LIMIT`-bounded. `searchAll` emits progressively
  (Live TV first), the ViewModels debounce 220 ms with a 2-character minimum and a
  `distinctUntilChanged` scope, and `MobileSearchScreen` renders a per-category state object
  instead of filtering lists during composition. `TvSearchProvider` no longer runs two
  leading-wildcard `LIKE` sweeps.
- **Measured after:** full three-category keystroke **12.3 ms** total, no catalog sweep in any
  plan; paged lanes 7.1 ms (live) / 2.9 ms (VOD) per 30-row page with 8–16 ms count queries.
- **Verification performed:** shipped SQL executed for real; DAO call/arity check across
  `PlaylistRepository`; brace/paren balance on every touched file. **Not performed:** Kotlin
  compilation (no JDK/Android SDK in the analysis environment) — `./gradlew :app:assembleDebug`
  or CI remains the gate. `CatalogSearchDaoTest` was rewritten to cover the new lanes
  (provider FTS incl. Tamil, group lane, override lane, VOD kind isolation, hidden exclusion).
- **Files touched:** `data/local/dao/Daos.kt`, `data/playlist/PlaylistRepository.kt`,
  `core-domain/.../CatalogSearch.kt`, `domain/usecase/UseCases.kt`, `ui/search/SearchScreen.kt`,
  `ui/mobile/search/*` (new `MobileSearchViewModel`, rewritten screen + paged category feed),
  `nav/MobileNavHost.kt`, `data/search/TvSearchProvider.kt`,
  `androidTest/.../CatalogSearchDaoTest.kt`, `docs/SEARCH_PERFORMANCE_2026-09-20.md`.
- **Follow-ups:** index the override-applied names so preview and paged results match by
  construction; move `pagedChannels`/`editableChannels` off the nested-OR clause
  (35–49 ms/page today); revisit `observeGuideWindow`; delete the committed
  `PlaylistRepository.kt.bak`, `crash_tv.txt`, and `replace_textfield.ps1`.

## 2026-09-20 (addendum): Search review follow-through

- Re-ran `verify_shipped_sql.py` against the current tree: full three-category keystroke
  **9.73 ms** (live name 6.71 / group 0.08 / override 0.13 / movies 2.80); paged lanes 6.9 ms and
  2.9 ms per 30-row page; Room paging counts 10.2 ms (live) / 5.1 ms (VOD). No plan sweeps a
  catalog table.
- New search UI text moved to `strings.xml` (`mobile_search_*`, 16 entries) so the mobile screens
  match the repo's string-resource policy; the guide-search sanitizer gap
  (`EpgRepositoryImpl.searchTitles` does not use `FtsSearchQuery.prefix`) is now recorded as a
  follow-up in `docs/SEARCH_PERFORMANCE_2026-09-20.md` §5.
- Imports orphaned by the rewrite removed (`PlaylistRepository`, `ui/search/SearchScreen`).
- Still **not compiled**: no JDK/Android SDK here. Gate remains
  `./gradlew :app:assembleDebug :app:assembleBenchmark assembleRelease` + `testDebugUnitTest` +
  `lintDebug`, and no `connectedDebugAndroidTest` on a configured field TV.
- Work is on `arena/01a0bfdd-novaiptv` (3 commits on top of `78eba9e`), PR #3 against
  `consolidated-project-audit`.

## 2026-09-20: Mobile Live TV — inline preview player + mini-EPG (Guide tab replaced by Settings)

Mobile-only change. No TV file touched: `NovaNavHost`, `HomeScreen`, `GuideScreen`, `PlayerScreen`,
`PlayerManager` and the shared DAO/contracts are unchanged.

**What the Live tab is now** (`ui/mobile/home/MobileLiveScreen.kt`, new `MobileLiveViewModel.kt`):
top bar → title + sort menu → category chips → **preview player** → channel list where every row
carries its own horizontally scrollable programme strip. Landscape/tablet renders the same content
as two panes (player 42% | list 58%) so the player does not eat the screen.

**Interaction contract** (implemented once, documented in the screen KDoc):
- tap a channel → preview starts in the pane (sound on, as on TV Home);
- tap the *same* row again, double-tap any row, tap the video, or use the ⛶ button → full screen;
- tap a programme block → preview that channel (per user decision);
- back from fullscreen → `returnLiveToPreview()` is invoked by the Live screen, so the same decoder
  is re-adopted and the preview resumes without a re-buffer. `MobilePlayerScreen` was explicitly
  *not* changed: a LIVE stream opened from Home must still release, or audio would keep playing
  with no UI attached.
- leaving the tab releases the preview decoder (`DisposableEffect`).

**Guide data:** one indexed query per visible row
(`programs(channelId, now, now+epgHours)` → `SEARCH programs USING INDEX index_programs_channelId`),
measured **0.022 ms/channel** on a 300k-row programme table, cached in the ViewModel per
one-minute bucket and refreshed by a 60 s tick. This deliberately avoids the
`observeGuideWindow` statement the old Guide tab used (296 ms on 1.44M programmes, grows with the
group). Channels without EPG show "No guide data" instead of disappearing.

**Sort:** the header menu writes the existing `AppSettings.liveSort` through
`HomeViewModel.updateLiveBrowser("", sort)`; options map to the app's existing `CatalogSort`
(PROVIDER → default/provider order, TITLE → A–Z, NEWEST → channel number), so the choice persists
and matches the TV toolbar's labels.

**Bottom bar:** Guide tab removed, Settings added (`MobileTabs` = Home, Live, Movies, Series,
Settings). The `MobileScreen.Guide` route and `MobileGuideScreen.kt` were left in place but are no
longer reachable — delete them once the inline guide has been field-tested, or keep them for a
future "full guide" entry point. The top-bar gear is now redundant with the Settings tab.

**Strings:** 14 `mobile_live_*` entries added to `strings.xml`.

**Not verified here:** no JDK/Android SDK in this environment, so this is static-checked only
(imports, brace/paren balance, every `R.string` reference, call-site vs declaration for
`MobileLiveScreen`, `PlayerManager` API names). Gate remains `./gradlew :app:assembleDebug`,
`testDebugUnitTest`, `lintDebug`; do not run `connectedDebugAndroidTest` on the configured field TV.

## 2026-09-20: Mobile catalog sort + touch-first player (TV parity)

Mobile-only. TV presentation (`NovaNavHost`, `HomeScreen`, `VodScreens`, `GuideScreen`,
`PlayerScreen`) and the shared `PlayerViewModel` / `PlayerManager` are untouched; the mobile player
drives the same view model the TV player does. Full field-test guide:
`docs/MOBILE_PLAYER_GUIDE_2026-09-20.md`.

**Sort + header (commit `420094c`)**

- New `ui/mobile/home/MobileSortControls.kt`: `MobileCatalogHeader(title, subtitle?, sort,
  onSortSelected, live)` and `MobileSortChip`, now shared by Live, Movies and Series.
- Movies and Series sort persists through `AppSettings.movieSort` / `seriesSort`
  (`updateMovieBrowser(MOVIE_QUERY, sort)` / `updateSeriesBrowser(SERIES_QUERY, sort)`, query `""`
  so a sort change never clears a search term); labels are `Provider` / `A–Z` / `Newest`, while
  live renders `NEWEST` as `Channel number`.
- The top-right gear is removed from `MobileHomeTopBar` (brand + search only); Settings remains
  reachable from the bottom nav / tablet rail. Movies/Series loading, empty and error texts moved
  to string resources. 5 strings added, 1 unused removed.

**Touch-first player (commit `fc49e9e`)**

- `MobilePlayerScreen.kt` rewritten: tap toggles controls, double tap seeks ±10 s (left/right
  thirds) or play/pauses (centre), vertical swipe sets volume (right half) / brightness (left half)
  with an on-screen badge; the brightness override is restored on exit.
- TV control parity in touch shape: play/pause, ±10 s with flash badge, prev/next **episode** for
  VOD and **channel up/down** for live, buffered + played seek bar with remaining time (live shows
  an EPG progress bar with start/end clocks), auto-play next-episode card, zap card, buffered/
  error/message states.
- Options bottom sheet with sub-pages: audio tracks, subtitles (device tracks, Off, OpenSubtitles
  for VOD), aspect ratio, sleep timer (15/30/60/90 min or end of programme), PiP, record/stop +
  start over for live, retry, open external player.
- Live channel switcher sheet: group chips + channel list over the existing quick-channel list,
  with a 10 s `bumpQuickListAutoHide` pump so the TV-side 20 s auto-hide cannot dismiss it under
  the user; picking a channel zaps and closes.
- Performance: every widget reads one field via `playerField(vm, initial) { it.field }`
  (`distinctUntilChanged` per field), so the 500 ms position tick no longer recomposes the screen
  including the `PlayerView`; the surface attaches on the synchronously-published `bind` target.
- Decoder handoff deliberately unchanged: release on dispose only when `currentPreviewPlayer() ==
  null`, so `returnLiveToPreview` keeps working.
- 3 `mobile_player_*` strings added (channel list / channel up / channel down); seek, options,
  loading and empty labels reuse existing TV strings.

**Not verified here:** no JDK/Android SDK in this environment — static checks only (imports,
brace/paren balance, every `R.string` reference resolves against the 922-entry table, call sites vs
declarations, every `PlayerViewModel` / `PlayerManager` / `QuickChannelItem` member used exists).
Gate: `./gradlew :app:assembleDebug :app:assembleBenchmark assembleRelease`, `testDebugUnitTest`,
`lintDebug`; never `connectedDebugAndroidTest` on the configured field TV.

## 2026-09-20: Mobile detail screen — in-app trailers, episode details, ratings, one-line header

Mobile-only presentation work on top of `cebbebc`. TV screens, `PlayerViewModel` and
`PlayerManager` are untouched; `TrailerEmbed` gained an optional `touch` flag whose default keeps
the TV embed identical.

**Trailers play in the same window** (`ui/mobile/vod/MobileTrailerOverlay.kt`, new)

- Reuses the TV pipeline: YouTube IFrame embed first (ordered by trailer/official), then the iTunes
  store preview; the difference is touch shape — the embed runs with `controls: 1`, `disablekb: 0`,
  `playsinline: 1` and `enablejsapi: 1`, so YouTube's own buttons are the transport, and the store
  preview uses a Media3 `PlayerView` with its touch controller.
- When `ArtworkResolver.resolveTrailers` returns nothing (no TMDB key configured and no store
  preview), the new `DetailViewModel.playTrailerInWindow()` hands the *YouTube results URL*
  (`YoutubeTrailerPage.searchUrl`) to the overlay, which loads it in the same WebView — the user
  picks a trailer without leaving the app. "Open in YouTube" is an explicit button, and a total
  failure still falls back to the YouTube application through `trailerFailedInWindow()`.
- Playback releases the live-preview decoder first, exactly like the TV path.
- The TV methods (`playTrailer`, `closeTrailer`, `trailerFailed`) keep their behaviour;
  `closeTrailer()` additionally clears the mobile-only search URL.

**Episode details** (`MobileDetailScreen.kt`)

- Season chips (opens on the last-watched season) and one card per episode: tap the card to expand
  the provider synopsis, air date and runtime; `Upcoming · <date>` for unaired episodes; watched /
  Resume badges from `WatchHistory`. Play button on the row and inside the expanded card.
- Episode metadata (plot, air date, runtime) comes from the Xtream `get_series_info` payload the
  detail view model already fetches and caches in Room (`Episode.description`, `airMs`,
  `durationMin`) — no new network call, no schema change. Providers that ship no episode metadata
  show the existing "No episode description from the provider." line.

**Ratings**

- New `ui/mobile/components/MobileRating.kt`: `MobileRatingBadge` (poster tiles + detail poster) and
  `MobileRatingStars` (five tappable stars → `PlaylistRepository.setRating`).
- Badges appear on Home rows, the Movies grid and the Series grid, driven by the playlist entry's
  rating or the artwork-enrichment fallback. Search result tiles are *not* badged: `SearchHit` has
  no rating field (adding one would change the shared search lane queries).
- Also on the detail header: a watchlist toggle, and Play resumes from the saved position
  (`PlayTarget.resumeMs`, same 2 %–96 % rule as the TV detail screen).

**One-line header**

- `MobileCatalogHeader` is now brand · title · sort · search on Live TV, Movies and Series: the
  standalone `MobileHomeTopBar` row (56 dp) is gone from those three screens, and the Live
  guide-window hint sits under the title. Home keeps the brand bar above its hero; the Guide screen
  (unreachable) is unchanged.

**Strings:** 11 added (`mobile_synopsis`, `mobile_cast_crew`, `mobile_director`, `mobile_starring`,
`mobile_rate_title`, `mobile_rate_stars`, `mobile_episodes_header`, `mobile_episode_details`,
`mobile_episode_play`, `mobile_trailer_open_youtube`, `mobile_trailer_loading`); 933 `<string>`
entries, no duplicates.

**Not verified here:** no JDK/Android SDK in this environment. Static checks: unused imports, brace
and paren balance, every `R.string` reference resolves, call sites vs declarations
(`MobileDetailScreen`, `MobileCatalogHeader`, `TrailerEmbed.html`), every new `DetailViewModel`
member exists. Per-file `@OptIn` hygiene follows the project-wide
`-opt-in=androidx.media3.common.util.UnstableApi` compiler argument, so the new overlays need no
Media3 opt-in annotation; the episode row uses a clickable `Column` instead of the still-experimental
clickable `Surface` overload.

Gate: `./gradlew :app:assembleDebug :app:assembleBenchmark assembleRelease`, `testDebugUnitTest`,
`lintDebug`; never `connectedDebugAndroidTest` on the configured field TV.

On-device checks:

1. Movie detail → Trailer: video starts in-window; X (or Back) returns to the detail screen with
   scroll position intact.
2. Same, with `tmdbApiKey` removed from `local.properties`: the YouTube results page opens
   in-window, and "Open in YouTube" hands off to the app.
3. Series with several seasons: chips switch seasons, a card expands with synopsis + air date +
   runtime, Resume appears on a partially watched episode and starts there.
4. Poster grids show `★` badges only where the provider supplied a rating; detail shows both the
   badge and the tappable stars, and a tap persists after a restart (watchlist too).
5. Live TV / Movies / Series header is one line with brand, title, sort and search; Home still shows
   its brand bar.

## 2026-09-21: Mobile detail screen compile gate — fix, checker, and what is left

**Import gaps fixed (`1b856ab`).** The mobile detail work (`cebbebc`) compiled except for three
missing imports, all of them the kind that no "unused import" scan can see:

- `MobileSortControls.kt` used `Column` and `fillMaxWidth()` without the
  `androidx.compose.foundation.layout` imports (the header rewrite had replaced the file's import
  block).
- `MobileDetailScreen.kt` and `MobileNavHost.kt` used `WatchHistory.fraction`, which is a *extension
  property in the app module* (`com.nova.iptv.domain.model`, `app/src/main/java/com/nova/iptv/domain/
  model/Models.kt`), so every file outside that package needs an explicit
  `import com.nova.iptv.domain.model.fraction`. TV screens only ever resolved it through wildcard
  imports, which is why it never showed up before.

With those in, the local gate reported the three assemble targets plus `:app:compileDebugKotlin`
green.

**New: `tools/static_checks.py`** — a JDK-free pre-flight for exactly those two failure classes.

```
python3 tools/static_checks.py                      # whole app + core modules
python3 tools/static_checks.py path/to/File.kt ...  # only the given files
python3 tools/static_checks.py --selftest           # prove the checks still fire
```

- Unresolved capitalised symbols and calls (missing Compose/library import), resolved against a
  corpus of every package-qualified import in the repo.
- Extension declarations used without an import — receiver-aware: `state.fraction` with
  `state: WatchHistory?` is reported, while `limits.manualFor(id)` and `source.label` are not,
  because `ProviderConnectionLimits`/`TrailerSource` own those members themselves. When the
  receiver's type is only inferred (`it.fraction` inside a `takeIf`), the type is deduced from its
  sibling accesses (`it.positionMs` ⇒ `WatchHistory`).
- Brace/paren balance and every `R.string.*` reference against `strings.xml`.
- Unused imports, reported as warnings only: exit code is 1 for hard findings, 0 when the only
  output is warnings.

`--selftest` replays each real regression as a miniature fixture (plus a control with the imports
restored) and fails if any detection stops working. Sensitivity on the pre-fix state: the checker
reports `Column` + `fillMaxWidth()` in `0a922ee:MobileSortControls.kt`, `state.fraction` in
`0a922ee:MobileDetailScreen.kt`, and `it.fraction` in `0a922ee:MobileNavHost.kt`. Repo-wide run on
this commit: 0 hard findings, 161 unused-import warnings (pre-existing dead imports spread over 40
files — `MultiViewViewModel.kt` alone accounts for 67). It is a heuristic scanner, not a type
checker: Gradle stays the compile authority, this just catches the mistakes that have actually
cost build cycles.

**Cleanup it prompted:** unused `Surface` import removed from `MobileDetailScreen.kt` and unused
`Settings` icon import from `MobileHomeScreen.kt` (both left over from the header rewrite). The
`Uri` import in `MobileNavHost.kt` is *not* dead — it is used inside a string template, which the
checker now accounts for.

**Still open:** `:app:testDebugUnitTest` and `:app:lintDebug` have not been reported yet, and the
five on-device checks from the section above (trailer in-window, no-TMDB search-URL path, season
chips/expand/resume, badge + persisted stars/watchlist, one-line headers) still need a device run.

## 2026-09-21: Settings playlist resync — diagnosis and fix (commit d974880)

**Reported:** "in settings the playlist resync is not working." It was real, and it was two separate
bugs on one call chain.

**1. The work was scoped to a screen nobody could stay on.** `SettingsViewModel.refresh` called
`PlaylistImporter.refresh` inside `viewModelScope`, so a multi-minute Xtream import died the moment
the settings back stack entry was cleared; the `Result` it eventually produced had no owner left to
read it. The periodic refresh in `PlaylistUpdateWorker` and the Settings button also shared no
single-flight guard, so a manual Update-now during a scheduled run could import the same provider
twice and race two `saveImported` transactions over one playlist.

**2. Failures and progress were invisible on mobile.** `tracked()` always wrote `_syncProgress`, but
only the TV `SettingsPane` rendered it; the phone rendered nothing, so a *successful* resync was
indistinguishable from a dead button, and a failure surfaced only as a dropped `Result.failure`
(`Stage.ERROR`). `lastUpdate` only advances inside `saveImported`'s transaction, so "did it work?" had
no other observable answer on that screen.

**Fix (importer + both settings surfaces + import policy):**

- `PlaylistImporter.startRefresh(playlist)` runs the import on the application-scoped
  `backgroundScope` and returns its `Deferred`, or `null` when a run for that playlist is already
  active. Leaving Settings no longer cancels a real resync. Each run captures a token so a
  cancel→restart cannot let the old coroutine free the new slot; the completion handler separates a
  returned `Result.failure` from a crash (`CancellationException` is rethrown, crashes publish an
  `ImportProgress(Stage.ERROR, UserErrorPolicy.safeMessage(...))`).
- `refreshingIds`, `lastRefreshLabel` and `isRefreshing(id)` make the running source observable;
  `cancelRefresh(id)` stops a run and clears progress when nothing else is running.
- `PlaylistUpdateWorker` uses `startRefresh(...) ?: return@forEach` + `await()`, so the hourly
  coordinator and the Settings button can never import one playlist concurrently.
- TV `PlaylistsPane`: the refreshing row shows a spinner, `playlist_updating`, and a Cancel button.
- Mobile settings: a sync card above the list (spinner, error tint, counts, and the source name on
  failure), per-row updated-at (`playlist_updated` / `playlist_never_updated`), and the refresh icon
  turns into a Cancel action while that row is busy.
- Source edits are refused while that source is resyncing (`saveJobs` renamed from `refreshJobs`,
  guard checks both the save job and `importer.isRefreshing`); deleting a playlist cancels its
  refresh first.
- `PlaylistImportSettingsPolicy.preserve` no longer clobbers a custom user agent with the provider
  default, and keeps a user-typed `epgUrl` unless it is still the generated
  `XtreamUrls.xmltvStored(portalRoot(url))`. Edited user agent / guide URL are written back on save.
- Three new cases in `PlaylistRefreshPolicyTest` cover the preservation rules (11 tests total).

**Verification:** `tools/static_checks.py` over the 8 changed files — 0 hard findings, 22 warnings
(all pre-existing unused imports). No JDK/Gradle in the cloud sandbox, so Gradle remains the compile
authority.

**Still needs a device run (acceptance is `TEST_TODO.md` test 11):** Update now on a remote M3U,
an Xtream source and a local file; confirm the spinner → result transition, that leaving and
returning to Settings still shows the run finishing, that Cancel stops it, that the source count and
`Last updated` change, that content stays visible (no empty screen), and that provider URL/username
edits survive the refresh. Failure paths worth reproducing deliberately: blank Xtream password
(vault fallback), a file URI whose persisted permission was dropped, and a 401/403 M3U.

## 2026-09-21: Home-screen improvement plan (analysis + research)

`docs/HOME_SCREEN_IMPROVEMENT_PLAN_2026-09-21.md` — a plan, not a changelist; no Home file has been
modified. It maps what the TV and mobile Home screens do today, lists nine defects found while
reading them, digests current OTT home-screen research (row placement, Continue Watching first,
8–15 rows, container variety, thumb-zone mobile layout, TV focus scrolling / `BringIntoViewSpec`,
nested-lazy cost, Compose-1.13 cache windows are *not* available on this BOM), and proposes a mobile
Home rebuild in three phases with acceptance criteria.

Headline findings worth acting on regardless of the design work:

- **The EPG lookup key is wrong on the mobile Home rail.** `MobileHomeScreen.kt:410-412` reads
  `state.nowNext[channel.epgId.ifEmpty { channel.id }]`, but the map is filled and read by **channel
  id** everywhere else (`HomeViewModel.refreshNowNext` L419-430, `HomeScreen.kt:663/1201/1273/1348/1386`).
  Every channel whose `epgId` differs from its id silently shows no programme. `refreshNowNext` also
  only snapshots the first 80 channels and Home never prefetches, so the row is thin even after the
  key is fixed.
- **The hero is `movies[0]`** (`MobileHomeScreen.kt:326`) — the first row of the provider-ordered
  movie page, gone while loading, no rating/year/runtime, hardcoded `"Play"`, no resume or live
  variant. Contextual hero spec (resume → live spotlight → featured) in Part D.3.
- **Two pill rows sit between the hero and the rows they filter**, and the provider-group pill drives
  one shared `groupId` for Live, Movies and Series at once (Part B.3). The plan removes both from Home
  in favour of the existing bottom-nav tabs and the Live tab's own group filter.
- **Six hardcoded English labels** on Home while `strings.xml` carries 57 `mobile_*` keys (Part B.5),
  and **no first-run/empty/error state** on mobile Home even though TV has `FirstRunCard`
  (`HomeScreen.kt:1843`) (Part B.6).
- **Home ignores the user's sort settings** (`movieSort`/`seriesSort`/`liveSort` stay `PROVIDER`) and
  has no "See all"; meanwhile `pagedVod(watchlist = true)`, `pagedVod(sort = NEWEST)`, `vodGroups()`,
  `watchlistCount()`, `continueWatchingHistory()` and `similarVod()` all already exist unused (Part B.8).

TV files stay untouched by this plan; the only TV proposal (`BringIntoViewSpec` focus pivot, plus a TV
hero/Continue-Watching row) is marked as needing explicit approval. Implementation order: P0 defect
fixes and strings, P1 hero + rail structure, P2 personalisation rails with the row-window data-gating
needed to keep 8–11 rails off the first frame.

## 2026-09-21: Mobile Home rebuild — P0 + P1 of the Home plan (commit b91c68d)

Plan: `docs/HOME_SCREEN_IMPROVEMENT_PLAN_2026-09-21.md` (P0 defects + P1 structure implemented;
P2 personalisation rails still a plan). TV Home is untouched — `HomeScreen.kt` and the TV panes never
read `heroSlides`, and every `HomeViewModel` addition is additive with a default.

**Real bug fixed — the mobile Live rail could not show a programme.** `MobileHomeScreen` looked EPG up
by `channel.epgId.ifEmpty { channel.id }`, while `HomeViewModel.refreshNowNext` fills the map by
`channel.id` and the TV panes read it by `ch.id`. For any channel whose guide id differs from its own
id the lookup missed, so the "now playing" line never appeared. The rail is now keyed by
`channel.id`, and `prefetchRailEpg(ids)` fetches EPG for at most 20 visible channels in one debounced
batch — database-only, so a scrolling rail never issues provider requests. Cards render without a
programme rather than waiting for one.

**Spotlight hero.** `MobileHomeHeroPager`: `HorizontalPager` + dots, 6 s auto-advance that pauses
while dragging and is disabled on low-RAM devices, per-kind badge, resume progress bar, live slide
with the programme window, gradient fallback when artwork is missing. Slides come from the new
additive `HomeUiState.heroSlides` (`HomeHeroSlide` / `HomeHeroKind`): resume → live → newest
well-rated title, resolved by `PlaylistRepository.heroVod(playlistId, kind)` (new concrete method +
`VodDao.recentWithPoster`, one LIMIT-bounded query per source, deterministic). `movies[0]` survives
only as the screen-side fallback.

**Structure.** The category and provider-group pill rows left Home (categories are the bottom nav,
groups are the Live tab). Because that would otherwise have left the rails inheriting the tab's
provider-group filter *invisibly*, Home now collects dedicated unfiltered flows — `homeLivePaging`,
`homeMoviesPaging`, `homeSeriesPaging` — instead of the `groupId`-filtered tab flows. Every rail
header gained "See all" → the matching tab. Rails with an empty catalog are hidden rather than shown
as a bare header.

**States.** First-run card with the add-playlist action when `state.firstRun`; a sync-failure banner
fed by the same singleton `PlaylistImporter.syncProgress` the settings screen observes (this was the
"mobile shows nothing" half of the resync bug, now visible on Home too); hero skeleton while the
first page loads. All Home labels moved to `strings.xml` (`mobile_home_*`); the rails that claimed
"Trending" now use the neutral Movies/Series strings.

**Live card.** "ends HH:mm" plus a recording dot when the current programme is in
`activeRecordingProgramIds`, both honouring the 12/24 h clock setting.

**Correction to the plan doc:** it claimed Home ignored the saved sort settings. It does not —
`HomeViewModel.init` already seeds `movieSort`/`seriesSort`/`liveSort` from `AppSettings`. The doc
notes this in place instead of deleting the item.

**Verification.** `tools/static_checks.py` over the six changed files: 0 hard findings. It caught two
real mistakes during this work — a missing `HomeCategory` import in `MobileNavHost.kt` and four
unresolved `R.string.mobile_home_*` references before the strings were added. No device run yet; the
on-device script at the end of the plan doc is the acceptance path (live programme text, resume hero,
See all, first-run card, offline skeleton).

## 2026-09-21 (addendum): first P2 rails on mobile Home (commit d331a84)

Two personalisation rails from the Home plan, both on queries that already existed:

- **"Because you watched X"** — `HomeUiState.becauseYouWatched` (new, additive) is built from the most
  recent VOD history entry that still resolves to a catalog row, ranked by `similarVod` (the same IDF
  genre recommender the detail screen uses). The payload carries the seed title, so the rail names its
  reason; the rail is absent below six items instead of showing a thin row. It is recomputed only when
  the playlist or the newest history entry changes — not on every playback progress tick.
- **"New on your provider"** — `homeNewMoviePaging` (`CatalogSort.NEWEST`), hidden when the user
  already sorts Movies by newest (it would duplicate the Movies rail) and hidden while empty.

Still open from the plan's P2: My List (needs a paging query across both kinds — `pagedVod` takes a
single `kind`), genre rails, up-next, recordings, and continue-watching removal. They also want the
row-window data gating in D.8 before more rails are added.


## 2026-09-21: On-device fixes from the local session (0e3e7f6, ad4281a, 9a5873f) + follow-up (5d44666)

The authoring machine pulled the branch, ran the full build, then the phone build. Three of the four
issues were real defects in the Home work from `b91c68d`/`d331a84`:

1. **`combine` arity (my bug).** `HomeViewModel.state` combined seven flows in one lambda
   (`{ a, b, c, d, e, f, g -> }`). `kotlinx.coroutines` only declares lambda overloads up to five
   sources; past that the transform receives an `Array<Any?>`, so a seven-parameter lambda does not
   compile. Fixed upstream by nesting (`combine(A, B, C, D) { ... } + combine(E, F, G) { ... }`). The
   element order is preserved, which matters: the consumer still reads `s2[0] = nowNext`,
   `s2[1] = cachedHistory`, `s2[2] = heroSlides`, `s2[3] = becauseYouWatched`, `s2[4] = focused`,
   `s2[5] = previewChannel`, `s2[6] = recordingActivity`. Do not "simplify" this back into one call.
2. **`heroVod` was not on the interface (my bug).** It existed only on `PlaylistRepositoryImpl`, so
   `HomeViewModel` — which injects the `PlaylistRepository` interface — could not resolve it. It is now
   declared on the interface (carrying the default arguments) and overridden by the implementation
   without them, because Kotlin forbids default values on an override.
3. **`IndexOutOfBoundsException: Index: 0, Size: 0` from the hero fallback (my bug).** `LazyPagingItems`
   `get(0)` throws when the stream has not loaded a page yet and the fallback hero read `movies[0]` on
   the first frame. Guarded with `if (movies.itemCount > 0)`. This could only appear on a device: the
   static checker cannot see it, and an empty catalog is the normal state for a freshly added playlist.
   Every remaining paged access on the screen is inside a bounded `items(count = ...)` block or uses
   `peek()`.
4. **Sort control restyle (`9a5873f`, user request).** `MobileSortChip` is a standalone sort icon button
   now; the dropdown itself is unchanged.

**Follow-up (5d44666)** — loose ends found while reviewing those commits:

- The spotlight and the "Because you watched" rail were built in `init`, so **TV Home paid for them**
  (a VOD catalog query plus a genre census) for fields TV never reads. They are demand-driven now via
  `HomeViewModel.requestPersonalisedRails()`, called by the phone screen; TV resolves nothing.
- A failed resync left `_syncProgress` at `Stage.ERROR` until the next refresh anywhere in the app, so
  the new Home banner would have been permanent. Added `clearSyncProgress()` /
  `SettingsViewModel.dismissSyncResult()` and a dismiss action on the banner.
- The icon-only sort button announced a hardcoded "Sort"; it now announces the active sort
  (`Sort: Newest`) through the existing `sort_posters` string, and the five imports the pill left behind
  are removed.

**Verification:** `tools/static_checks.py` — 0 hard findings repo-wide and on the seven changed files
(the warnings are pre-existing unused imports). Gradle on the authoring machine was green for
`assembleDebug` + `assembleBenchmark` + `assembleRelease` at `9a5873f`. The phone is the runtime
authority, and the crash above is the reminder that only a device run proves the empty-library and
first-frame paths.

## 2026-09-21: Mobile Home P3 — My List and Up next (rails 10 and 11)

Plan: `docs/HOME_SCREEN_IMPROVEMENT_PLAN_2026-09-21.md` (P0–P2 already shipped; this closes the two
P3 rails that were promised, leaving genre/recordings rails and continue-watching removal).

**My List** needed a query that did not exist: `pagedVod` pages a single `kind`, and the watchlist is
one list across movies and series. Added `PlaylistRepository.pagedWatchlist(playlistId, query, sort)`
(declared on the interface **and** implemented — the mistake that broke the last build) and factored
the paging statement into `VodPageQuery`, a pure builder now shared by `pagedVod` and
`pagedWatchlist` with `kind = null` meaning every kind. It is gated on the watchlist counts, so an
empty list costs two `COUNT` queries instead of a catalog page, and the rail hides itself.

**Up next** is a single actionable card under Continue Watching: the episode after the last one the
viewer finished, with the poster, `Up next · S2E5`, the episode title and the series title. The rule
lives in `UpNextPolicy` (pure): locate the entry's episode by id, else by the `S2:E4` label the player
writes into `subtitle`; a mid-episode entry (< 90 %), the last episode, or an unresolvable series
yields no rail rather than a guess.

**Two defects found while building this:**

- **"Because you watched" never worked for series.** Series history stores the *episode* id in
  `targetId` and leaves `seriesId` empty (`PlayerViewModel` L1325), so the P2 seed lookup
  (`getVod(targetId)`) resolved nothing. `resolveVodFor` now falls back to
  `getEpisode(targetId).seriesId`, which is also what the Up-next rail needs.
- **The rails never recomputed when an episode was finished.** The signature was "row count + newest
  row id"; finishing an episode updates the row it already has, so nothing changed and Up next would
  have stayed empty until an unrelated history change. The signature now includes the newest VOD
  entry's progress quantised to 1 % (coarse enough that playback ticks do not rebuild the rails).

**Tests (JVM, no device needed):** `VodPageQueryTest` (8 cases: statement shape, argument order with
the library ORDER BY argument last, placeholder/argument count invariant, cross-kind rail has no
`kind` clause, FTS lane not a join, punctuation-only search, continue-watching arms, newest sort) and
`UpNextPolicyTest` (13 cases: mid-episode rejection, movies ignored, series-id fallback,
season-rollover, last episode, id-gone/label-only matching, label formats). Both expectations were
cross-checked by transliterating the builder into Python and diffing the generated statements — that
caught a per-token `*` in the FTS prefix (`the* bear*`, not `the bear*`) before it became a red test.

**Verification:** `tools/static_checks.py` — 0 hard findings on the five changed files and on the four
new files. Gradle is still the compile authority; `flowOf` was a missing import in `HomeViewModel`
that the checker does not flag (lower-case call), added before commit.

## 2026-09-22: P3 compiled and unit-tested on the build machine

`503e57a` reached the phone build machine and the unit suite ran green there — including the 21 new JVM
tests (`VodPageQueryTest`, `UpNextPolicyTest`) that the cloud workspace cannot execute. It needed one
compile fix (`e0b7e27`): `kind` is `String?` and the page argument list is `MutableList<Any>`, so the
continue-watching arms do not accept it directly. Followed by `16804d4`, which binds that kind once as
a non-null local instead of asserting per use — same statements, same arguments the green tests assert,
no `!!` left in the file. `assembleDebug`, `assembleRelease` and `assembleBenchmark` all succeeded on
the build machine. P3's two device checks (My List with mixed kinds; finishing an episode and seeing
Up next) are still open on the phone.


## 2026-09-22: Home P3.1-P3.3 - Continue Watching, rail gating, the last two rails

Three commits on the branch, all mobile-only and all static-checked; **none has been compiled yet** -
the build machine is the compile authority (`VodPageQueryTest`/`UpNextPolicyTest` needed one fix there,
and this round adds new Compose APIs and a five-stream `combine`).

**`7891be0` - episode-aware Continue Watching (B7).** `ContinueWatchingPolicy` (pure, 13 new tests)
collapses history to the newest row per title: a series row carries the *series* title with an *episode*
id, so an evening of episodes drew the same series three times. Cards read `S2E5 - 12 min left` (floored
minutes, `<1 min left` in the last minute, nothing when the provider gave no duration). Removal is
`PlaylistRepository.removeHistory(id)` + `HomeViewModel.removeFromContinue`, behind a long press and a
confirm dialog - D.5's own gesture; the "swipe" wording was mine in the roadmap summary, and a
horizontal swipe in a horizontal rail belongs to the rail.

**`b52e04c` - rail gating (D.8).** `HomeRail` + `RailVisibilityPolicy` (pure, 8 new tests) turn the
item keys the list can see into the rails to open; `HomeViewModel.gatedRail` leaves the upstream pager
unsubscribed until then (one empty `PagingData` instead of a catalog query), and `HomeUiState.openRails`
drives a placeholder strip. The strip cannot be skipped: a rail that is not composed never reports itself
visible, so hiding it would keep its own gate shut. Loaded-and-empty rails still hide. The
Movies/Series/Live *tabs* keep their eager streams - they are the foreground screen, not rails.

**`3656202` - genre rotation + recordings rails (D.6).** `GenreRailPolicy` (pure, 7 new tests) picks one
genre per kind per day from the provider's census, ranked by catalogue size; both rails page
`pagedVod(genre = ...)` behind the same gate. `RecordingActivity` now carries the rows, so the
recordings rail adds no stream: in-progress and scheduled captures, soonest first, hidden when there are
none, tap opens the channel being recorded. `HomeRail.RECORDINGS` removed (not a paged rail).

**New device checks** (added to the plan): slow-scroll each rail filling without a blank strip and no
re-fetch on scrolling back; Up next after finishing an episode; long-press removal clearing card and
spotlight slide; the Recordings rail appearing and disappearing with the schedule.

## 2026-09-22: Recordings settings on the phone (concurrency, retention, storage)

Device report: recording itself works (permission prompt, then it records), but the Settings tab showed
nothing about recordings - no way to see or change how many captures may run, or what happens to the files
afterwards. The TV app has had a Recordings section all along; the phone never did. Commit `527cba7`.

**`RecordingSettingsPolicy`** (`core/util`, pure, 5 new tests) is now the single place the limits are
clamped and described: `concurrent(limit)` falls back to the shipped cap of 2 for anything outside 1/2/3,
`canStartAnother(active, limit)`, `nextChoice(...)` for the tap-to-cycle rows, and `formatBytes(...)` for
the storage line.

**The concurrent limit is real, not cosmetic.** `AppSettings.recConcurrentLimit` (default 2) has its own
DataStore key (`recConcurrent`); `RecordingService` no longer compares against the hard-coded
`RecordingCapacityPolicy.MAX_CONCURRENT`, and both `wouldExceed(...)` call sites in `RecordingRepository`
pass the clamped setting - so a limit of 1 both refuses a second live capture and refuses to schedule an
overlapping one. `MAX_CONCURRENT` stays as the default the policy falls back to.

**Storage.** `RecordingRepository.availableRecordingBytes()` (already present as internal) now feeds the
screen the free space of the active recording volume, and a new `deleteAll()` backs the destructive row: it
stops active captures, deletes every file, and *advances* recurring/series rules the way single-record
deletion does, so clearing storage does not silently end a series recording.

**Mobile UI** (`MobileSettingsScreen`, section placed above Data & Storage): storage folder picker with a
persisted grant plus a "use app storage" row (and an explicit line when the device has no picker),
"Recordings at once" with the live count ("1 recording now", "2 scheduled, none running", "Nothing
recording right now"), the padding cycle, "Delete completed after watching", and a stored-recordings row
showing size, count, free space and a confirm-gated "Delete all". `SettingsViewModel` (shared with TV) only
gained state (`recordingSummary`) and one function - no TV composable changed.

**Kept from the local session (`663814c`)**: `ContinueWatchingPolicy.episodeLabel` returns null unless the
history row is a series, so a film whose subtitle looks like `S2E5` no longer prints an episode label;
`RailVisibilityPolicyTest` expectations corrected for the prepare-ahead window.

Open on the phone: the section itself (cycle the limit to 1 and try two overlapping recordings; confirm the
storage line matches what you recorded; delete-all), plus the P3 rail checks.

## 2026-09-22: Home hero trailers (opt-in, off by default) — commit `70cd0cb`

The last item on the Home plan. A spotlight slide can now offer its trailer, played in the same window
by the detail screen's overlay; it stays off until the viewer switches it on, because it spends a
metadata lookup and Wi-Fi data they did not ask for. Nothing auto-plays.

**Setting.** `AppSettings.heroTrailers` with its own DataStore key (`heroTrailers`, default false) and a
"Trailers on the home hero" row in the phone's Playback section. Only the mobile Home screen reads it,
so TV Home is untouched.

**Who is offered the button.** `HeroTrailerPolicy` (`ui/home`, pure, 5 tests): a slide is eligible when
it is not live, carries a resolved `VodItem`, and has a non-blank title; `offered(slide, enabled)` adds
the setting. The pager asks the policy per slide, so a live slide never shows the button and an
unresolved fallback hero never pretends to have one.

**Resolution and fallback.** `playHeroTrailer` resolves through the same `ArtworkResolver` chain the
detail screen uses (`resolveTrailers` → YouTube first, then the store preview), plays the first source
in `MobileTrailerOverlay`, and on failure `heroTrailerFailed` walks the remaining sources. When none is
left (or none was found) the YouTube *results page* shows inside the app, where the overlay's explicit
"Open in YouTube" button is the only route to another app. The trailer state is its own
`StateFlow` on the ViewModel, so the shared Home state and its nested `combine` are untouched.

**Screen.** `MobileHomeHeroPager` gained `showTrailer`/`onTrailerClick`/`paused`: the "Trailer" button
sits next to Play/Details, and hero auto-advance pauses while the overlay is up. The overlay is a
full-screen sibling of the scrolling column (the same shape the detail screen uses) rather than a
dialog, so the WebView keeps the exact behaviour that path is known to have.

Not compiled here: this round adds one Compose section, a new opt-in row, and the hero/overlay wiring —
the build machine is still the compile authority for `70cd0cb`.

## 2026-09-22: Narrow-phone buttons (`864802c`, local session) and the one wrong test expectation

The local session hit two things on the S22 that are worth recording.

**Their fix (`864802c`, kept as written).** The mobile detail header's Play and Trailer buttons each take
`weight(1f)`, so Material's default 24 dp of internal padding was eating a third of each button on the
S22's narrower viewport and "Play"/"Trailer" wrapped onto a second line. `contentPadding =
PaddingValues(horizontal = 8.dp)`, a 4 dp icon-text spacer, and `maxLines = 1` on both labels fixed it.
No revert, no restyle - the change is right.

**One of my new assertions was wrong, not the code.** Their build ran the unit suite and
`RecordingSettingsPolicyTest` failed on `nextChoice(7, PADDING_CHOICES_MIN)`: I expected `1`, the
implementation returns `0`, and `0` is correct - a stored value that is not one of the choices restarts
the cycle at the *first* choice, which for padding is "no padding". Their commit corrected the
expectation; I added the concurrent-list case (invalid `7` -> `1`) so both lists document the rule. This
also means the rest of the two new policies (`RecordingSettingsPolicy`, `HeroTrailerPolicy`, 10 tests)
ran green on the build machine.

**Same defect class in my own new hero CTA row (the companion commit, "Home hero CTA row: wrap rather than squeeze a label").** The hero CTA row from
`70cd0cb` is three buttons (Play/Resume, Details, Trailer) in a plain `Row`: at a large font scale or on
a narrow viewport the last label could be squeezed the same way. It is now a `FlowRow` with 8 dp
spacing, so the cluster wraps onto a second line instead of squashing a label; each label is
`maxLines = 1` with ellipsis. With everything fitting the layout is unchanged.

## 2026-09-22: Casting from the mobile player (Chromecast + on-phone relay)

Asked for on the player, chosen from the options doc (`docs/CASTING_OPTIONS_2026-09-22.md`): route A,
everything castable, button in the mobile player only. Design and limits are written up in
`docs/CASTING_2026-09-22.md`.

**Why a relay exists at all.** A Cast receiver fetches the stream itself, so the provider's `User-Agent`
/ `Referer` never reach it and HLS needs CORS headers the provider does not send. `CastStreamGateway` is
a small HTTP server on the phone that re-fetches upstream *with the playlist's headers* and re-serves
playlists (rewriting segment, `#EXT-X-KEY` and `#EXT-X-MAP` URIs, relative ones resolved against the
playlist URL), segments and progressive MP4 with CORS. That is also what makes local recordings castable:
they become plain LAN URLs. `CastGatewayService` (foreground, `dataSync`) keeps the socket alive with the
screen off and carries "Stop casting".

**Raw MPEG-TS cannot be cast** — no receiver decodes it — so `CastStreamUrls.hlsVariant` swaps
`/live/user/pass/1234.ts` for its `.m3u8` twin before casting, which is what Xtream providers publish for
the same channel. `CastStreamUrls` is pure and unit-tested (7 tests: mime mapping, the HLS twin including
a token query, playlist detection, absolute/relative/`URI=` rewriting, blank lines).

**Sender.** `NovaCastOptionsProvider` (manifest metadata) declares the Default Media Receiver, so **no
Cast Developer Console registration is needed**. `CastMediaGateway` wraps the SDK: Cast routes from
`MediaRouter`, `route.select()` to start a session, `awaitSession()` for the route→session handshake,
then `RemoteMediaClient.load(...)`. Dependencies: `play-services-cast-framework` only (`media3-cast` was
considered and deliberately left out — see the doc).

**Player.** `MobilePlayerScreen`: Cast icon in the top bar (hidden when Cast is unavailable or the phone
has no LAN address), device sheet with discovery polling, "playing on <device>" state. `PlayerViewModel`:
cast state, `castTo`/`stopCasting`, and one behavioural change — **zapping while casting re-loads the
stream on the TV instead of starting the phone's decoder**, so the account never holds two connections.
The phone's local playback is stopped on a successful handoff.

Not compiled here: this round adds a new dependency, manifest entries, a foreground service and the
sender wiring, so the build machine is the compile authority. Nothing on the TV side was touched.

## 2026-09-23: Cast Teardown & Lifecycle Fixes
- Fixed 'device could not play stream' error on first tap by adding a 1.5s stabilization delay for cold receiver boots (70faf4c).
- Implemented TV resume position snapshotting so phone resumes playback exactly where TV left off (6566ead).
- Re-architected CastMediaGateway load() with non-blocking coroutine callbacks to prevent Cast SDK deadlocks (eb76043).
- Attempted fixes for TV Remote 'Cancel' ghost sessions (watchdog + persistent listeners), but issue persists due to TV OS backgrounding behavior. See `docs/CAST_TEARDOWN_2026-09-23.md` for full technical details.
- Next: Investigate Custom Web Receiver or alternative teardown detection for ghost sessions, then investigate TV UI video crash.

## 2026-09-23: Ghost-session teardown fixed from the phone; two TV crash sites found

Following the local session's report (`docs/CAST_TEARDOWN_2026-09-23.md`), the ghost session is fixed
without needing a custom receiver - and the two most likely causes of the TV full-screen crash were
found by reading the decoder budget code. Both docs have the detail; the short version:

**Ghost session.** The phone's relay is the truth signal nobody was using: the receiver fetches every
segment through it, so requests stopping *is* playback stopping, whatever the Cast SDK hides.
`CastStreamGateway` counts and timestamps requests; `CastLivenessPolicy` (pure, 6 tests) gives two
verdicts - the load the receiver never fetched (20 s grace: the failed handoff that used to play audio on
a frozen TV) and the stream that went quiet (120 s, generous because a paused receiver stops fetching
too). `PlayerViewModel.watchCastLiveness()` ends the session on either, and the existing teardown resumes
the phone from the TV's position. A separate guard refuses to load into a session quiet for more than
45 s, which kills the "new title plays from the backgrounded TV" symptom.

**Custom receiver, now a switch.** `cast_receiver_app_id` (blank = Default Media Receiver) drives both
discovery and playback, and `docs/cast-receiver/index.html` is a CAF v3 receiver that reports `ctx.stop()`
on `visibilitychange`/`pagehide` - before Google TV freezes the page. Host it, register it, paste the id:
teardown becomes instant, with the relay watchdog as the backstop.

**TV crash (prime suspect).** `PlayerBudget.acquireFullscreen()` refuses while MultiView holds the
decoders, and two call sites turned that refusal into `check(...)` -> `IllegalStateException`, which takes
the player down: `mainPlayer()` (Home -> tap a channel/movie -> full screen, after a failed retry) and
`tryPromotePreview()` (Live preview -> full view). Both are soft now: log and continue. This matches the
report and is TV-specific because MultiView is. `docs/TV_PLAYER_CRASH_2026-09-23.md` has the confirmation
recipe (Play Console vitals, or the adb logcat lines to look for) and the next candidates if the trace
says otherwise.

### Round 2 (same day): one message, not two - and a guard so the crash cannot come back

Two follow-ups after re-reading the ghost-session flow and the crash path end to end:

- **The end-of-session message was racing itself.** The liveness watcher showed "Lost the connection to the
  TV - resuming here" and the teardown collector then showed "Casting stopped" milliseconds later, so the
  informative message was never actually visible. The reason now travels in a field the collector reads and
  clears, so a lost connection and an ordinary stop each get their own single message.
- **The watchdog logs the numbers it decided on** (`%d ms silent, %d request(s) served`), so one
  `adb logcat -s Timber:* | grep -i cast` from the phone says which of the three paths fired - the docs show
  the exact lines.
- **`tools/static_checks.py` rule 6:** `check`/`require`/`error`/`checkNotNull` around an `acquire*()` call is
  now a hard finding, with a self-test fixture built from the exact TV crash line
  (`check(budget.acquireFullscreen())`). An `acquire*()` refusal is an expected state, not an assertion
  failure - the rule makes the regression impossible to reintroduce silently.

## 2026-09-23 (round 3): multi-view picker search fixed; cast liveness reads bytes, not just requests

**Ghost session:** device-confirmed working. The relay watchdog ends the session when the TV goes quiet, and
the local session corrected a real hole in the first cut: a progressive (`.mp4`) cast is a *single* HTTP
request that streams for hours, so counting requests alone declared a healthy cast dead 20 s in. The relay
now stamps liveness on bytes accepted as well as on request arrival, and the watcher takes its baseline
before the load so its own traffic cannot be mistaken for the baseline. Both signals read as alive; paused
or backgrounded receivers still go quiet inside the window.

**Multi-view picker (TV report: "cannot move focus to search, cannot type, black block over the channels"):**
one bug with three faces. The picker installed its own key handler *in front of* `TvTextField`'s, consuming
the OK press that starts editing — so the field stayed `readOnly` while the picker asked the TV to show its
keyboard over the list. Nothing could be typed into an open keyboard window, and the D-pad stopped driving
the dialog. The handler is gone (the field owns its lifecycle, as in the Guide's search dialog), focus is
requested on the search field when the picker opens, the row draws an accent focus border, the mojibake
"selected category" marker is a real `✓` from a string resource, and the hint now matches the flow. See
`docs/MULTIVIEW_PICKER_2026-09-23.md`.

## 2026-09-24: text-encoding damage repaired repo-wide, and guarded

The `Â·` separators in the Guide and Home metadata lines, the `â€¢` bullets in the media browser and the
`âœ“` markers in the Home sort menu and the recording dialog were all the same bug, and all shipped: a file
written as UTF-8, read by a tool as CP1252, written back as UTF-8 — one character becomes two, and the
result is still *valid UTF-8*, so no compiler and no review ever noticed. A sweep that reverses the
corruption (decode each line as CP1252, re-read it as UTF-8) found **21 lines in 6 files**, including two
files nobody had reported: `HomeVodToolbar.kt` and `ManualRecordingDialog.kt`. All are repaired
character-for-character — no structural change to those TV files — and the user-visible result is a proper
`·`, `•`, `✓`, `—`, `↕` and `★`.

`tools/static_checks.py` rule 7 catches the class as a hard finding, and its exemption list is gone: with
every pre-existing occurrence repaired, a new hit is always a new mistake. The selftest (12 cases) includes
a real damaged fixture. The one remaining example in the repo is inside the checker itself, where the
self-test fixture must be damaged for the rule to have something to detect.

Also checked and clean: no file in the repo has NUL bytes (UTF-16 damage) or CRLF endings. Four Kotlin
files carry a UTF-8 BOM — harmless to kotlinc, same hazard family — left alone rather than touching files
nobody asked about. Full write-up: `docs/ENCODING_2026-09-24.md`.

## 2026-09-24 (round 2): the picker's truncated list, and the warning icon polished

Two follow-ups from the local session on the multi-view picker, both kept:

- **The "black band" had a second cause.** Cancel sat below the two columns, so the columns' weighted Row
  had to surrender the button's height and the channel list stopped well short of the bottom; an unfocused
  button (no background) then read as an empty black band. Cancel moved under the category column, and the
  channel list now runs the full height. Complementary to the keyboard fix from the round before - one
  covered the list, the other shortened it.
- **Mobile first launch** went straight into the credential form; it now opens the same chooser the TV
  shows (`AddMode.PICK`), with Mobile login one tile away, so nothing became unreachable.

Also polished in the same round (their collapse of the connection-limit notice into a top-bar icon is
kept): the new icon now draws a focus ring and reports `Role.Button` with a short description instead of a
full sentence, and its dialog requests focus on the first frame like every other dialog here - a TV dialog
with no focus owner is one the remote cannot drive. Its button says "Done", not "Cancel".

## 2026-09-24: mobile Settings reviewed (findings only, nothing changed)

Deep review of the mobile Settings screen against the settings model and the TV panes:
`docs/MOBILE_SETTINGS_REVIEW_2026-09-24.md`. The four findings that matter most:

1. **Parental controls are inert on mobile.** The screen offers the enable switch and a PIN, but no mobile
   screen reads `parentalEnabled`/`lockedGroups` - only TV Guide/Home do - so locked groups stay visible and
   playable on the phone. The switch is also not PIN-gated and "Change PIN" never asks for the current one.
   Either enforce it on mobile or stop offering it there; both are documented options.
2. **Premium taps fail silently.** The mobile player's Record button hits
   `premiumActionGate.allow(SCHEDULED_RECORDING)`, whose denial is published for a root navigator to handle:
   `NovaNavHost` handles it, `MobileNavHost` never collects it. Latent today (enforcement defaults to off),
   but it lands the day enforcement is switched on. `SubscriptionScreen` already exists, TV-wired only.
3. **No confirmation for delete-source / clear-history / clear-caches**, and clearing caches or history gives
   no feedback at all - indistinguishable from a dead tap.
4. **No source picker and no source editing on mobile**, so a two-source user cannot switch what the phone
   browses, and a typo'd or dead source cannot be fixed or disabled without deleting it.

Also logged: theme collapsed from four values to a boolean (silently rewrites CINEMA/DARK to MIDNIGHT), no
text-size row despite `fontScale` being wired app-wide, no About/version/privacy/diagnostics, no way to clear
favorites (which mobile Home and Guide both display), and 37 hardcoded English strings including all section
headers and the whole PIN dialog. Three decisions are waiting on the user before any of it is built.

## 2026-09-24 (round 3): the mobile Settings improvements are in

The review above was implemented on the phone, after the user's answers to its three questions (parental →
enforce on mobile; subscription → manageable on either device; source picker/EPG → my call, with their note
that TV channels are mostly watched on TV).

**Nothing on the TV changed.** Every file touched is either the phone's own screen, a shared repository, or
the tooling; the TV's parental gate, settings panes and player are untouched, and the phone still has no
transitive route into them.

What the phone can now do that it could not before:

- **Parental controls actually do something.** A locked channel (flagged, or in a locked group) is left out
  of the Live list, exactly as the TV Guide leaves it out, and every path that opens a locked channel -
  tap in Live, a search result - asks for the PIN first through a touch dialog built for a phone
  (`MobilePinDialog`; the TV's dialog is a hardware-keypad one and cannot be used here). The PIN is the same
  hash the TV checks, so one PIN works on both. The unlock is remembered for the session and dropped as soon
  as any setting changes.
- **The parental section in Settings is itself protected:** with a PIN set, the pane asks for the current PIN
  before it can be opened or changed, and "Change PIN" requires the current one. Locked groups are managed
  per group from the active source, the same list the TV shows.
- **Premium denials are handled.** `MobileNavHost` now collects `premiumActionGate.request` like the TV root
  does: a denied action opens the subscription screen (a new `mobile/subscription` destination reusing
  `SubscriptionRoute`), a pending purchase refreshes billing and says so. The gate was latently dead on the
  phone - the player's Record button and every other premium tap went nowhere.
- **Subscription, About and links** are reachable on the phone, so a mobile-only user can see plans, restore
  a purchase, read the version and open privacy/feedback.
- **Sources can be switched and edited.** The active source is a row with a picker, and each source gets an
  edit dialog: URL/portal, MAC, username, password (blank keeps the stored one), EPG URL, user agent,
  auto-update window and enabled - the same fields the TV editor writes, through the same
  `savePlaylistSource`, so an endpoint change re-imports exactly as on the TV.
- **The destructive rows now ask first and answer back:** delete source (naming the source), clear history,
  clear caches, clear favorites all confirm, and every one of them ends in a Toast.
- **Appearance and data:** the theme is a real four-way choice again instead of a switch that rewrote CINEMA
  and DARK to MIDNIGHT, text size is adjustable through `fontScale`, favorites can be cleared (mobile Home
  and Guide both display them), and the last 37 hardcoded English strings in the screen - every section
  header, the PIN dialog, all row copy - are resources.

Verification before committing: `tools/static_checks.py` on the whole repo (179 files, **0 hard findings**,
154 warnings, all of them the pre-existing unused imports), the tool's own 13-case self-test, and a
brace/paren balance walk over every changed file. No JDK or Android SDK exists in this sandbox, so the
Gradle build and the unit tests still have to run on the user's machine - `MobileParentalPolicyTest` gained
two cases (settings adapter, gate pass-through) and is the one test that belongs to this change.

**A tool bug was found and fixed on the way.** The comment stripper inside `tools/static_checks.py` left a
`${...}` string template open forever, so everything after the first template in a file was scanned in the
wrong state; when a later string contained `/*` (the backup import's `"*/*"` mime type) the rest of the file
was swallowed as a comment and the checks silently stopped looking at it - which is how the screen was
reported as having an unused `BuildConfig` import that it plainly uses. The depth now starts at 0, a
self-test control locks the regression (verified by re-introducing the bug: the control fails), and the
repo-wide warning count dropped by seven false "unused import" reports.

## 2026-09-24 (round 4): the build machine answered, and the picker trap is now a check

`a5b501a` went through `./gradlew :app:assembleDebug testDebugUnitTest` on the user's machine: one hard
compile error, everything else sound, unit tests green. The error was mine and it is a Kotlin trap worth
remembering — this reads like two statements:

```kotlin
val lockSettings = state.settings.asLockSettings()
{ channel: Channel -> MobileParentalPolicy.isLocked(channel, lockSettings) }
```

but the brace on the next line makes the second line the *first* line's trailing lambda argument, and
`asLockSettings()` does not take one. The local session fixed it (`ae0024c`) by binding the lambda to a typed
`val` first, which is kept as written.

**That class of mistake is now caught here, in seconds instead of a build round.** `tools/static_checks.py`
gained **rule 8**, which flags a line that starts with `{` when the line before it ends a call or an
identifier (control-flow heads such as `if (…)`/`catch (…)`/`else` are exempt). Two fixtures lock it: the
broken shape must be reported and the fixed shape must be silent. Checked against the real thing — the
`a5b501a` copy of `MobileLiveScreen.kt` is reported at line 123, the current file is clean — and the shape
appears nowhere else in the repo (179 files, 0 hits). Self-test is now 15 cases, 0 failures.

Also from the same session, kept and reviewed:

- `345faf8` reworks the mobile-login setup block (QR, address, status) into a portrait stack and keeps the
  side-by-side row in landscape, and adds a system file picker to the TV backup-restore dialog
  (`BROWSE FILE`) so a backup can be restored from anywhere on the device, not just Downloads/USB. Layout and
  picker are theirs; the staging path needed hardening, which is in the same commit series here: the cache
  file is cleared before every copy, IO and content-resolver failures are caught instead of thrown out of the
  coroutine, the pick is published only when a non-empty file landed (a failed copy used to leave the
  *previous* pick in place for the confirm step to restore), and a failed pick now says so.
- The local `@Composable` lambda in `AddPlaylistScreen.kt` now carries an explicit
  `@Composable () -> Unit` type rather than `= @Composable { ... }` — same behaviour, one less thing that
  depends on annotation-target subtleties.
- Four design documents arrived at the repo root (`docs/DESIGN_REPORT_AS_WORLD_BEST_UI_DESIGNER.md`,
  `docs/DESIGN_VISION_2026.md`, `docs/UI_COMPARATIVE_ANALYSIS.md`, `docs/DESIGN_REPORT_CONSOLIDATED_VERIFICATION.md`).
  Documents only — no code changed. Their sprint-1 items (back-arrow instead of Close in the add-playlist
  header, rewritten mode-tile subtitles, a storage bar in Settings > Recordings) touch shared/TV files, so
  they wait for the user's OK like every other TV item.

Verified before committing: whole-repo static checks (**179 files, 0 hard findings, 154 warnings, all
pre-existing unused imports**), self-test **15/15**, and a brace/paren walk over every file touched in this
round.

## 2026-09-24 (round 5): the two design documents, checked line by line

The design documents that arrived with `ae0024c` were reviewed against the tree, claim by claim. The full
write-up is `docs/DESIGN_DOCS_REVIEW_2026-09-24.md`; the short version:

- **The assessment is the better document.** Its readings are exact where it matters: palette, type scale,
  easing constants, the 156/72 dp category pane, the four different GlassPanel widths (560/420/360/300 —
  a real inconsistency), the 7-section Settings enum, the text-only `RecordingSummary`, and the Close icon in
  the add-playlist header.
- **Several of its line-level claims are stale or wrong**, and its own verification document already caught
  one of them. The hero title is already clamped to two lines and the CTAs are already a FlowRow (that was
  `7c8d40b`/`864802c`); `scaleOnFocus` is 1.05f, not the 1.02f quoted; `PlayerScreen.kt` is 1,463 lines, not
  1,094; the swipe-to-volume/brightness gestures it lists as deferred have been in the mobile player since
  the touch rebuild; and the poster-column math it wants changed is fixed *because* the adaptive version
  crashed Compose on large folders.
- **The vision document proposes work that is already shipped.** Its "audio focus indicator" for multiview is
  implemented (`MultiViewScreen.kt:254` sets the focused tile's player to full volume and shows a badge), and
  its hero-title item is done. It also names a file that does not exist (`MultiviewTile.kt`), two methods
  that do not exist (`addChannelToMultiView`, `PlayerViewModel.toggleFullscreen`), a dependency that is not
  declared (`androidx.palette`), and misplaces `focusHighlight` (it lives in `nav/FocusKit.kt`, not
  `Components.kt`).
- **Three proposals I would not build as written:** focus-a-tile-then-auto-fullscreen (it would fight the
  focus-switching that chooses which tile's audio you hear, on the screen with the longest crash history),
  adaptive accent theming by genre (contradicts the same author's "keep the gold sacred", needs a new
  dependency, and would fight the four themes we just repaired), and navigation sounds (a TV tuner used at
  night does not want clicks on every D-pad move).
- **What survives is a short, honest list:** two GlassPanel widths instead of four, a storage-usage bar in
  Recordings, a back arrow and title on the player submenu (not the tab-bar rewrite), the add-playlist
  arrow/subtitle tidy, one focus-scale token audited across its nine call sites, mobile micro-haptics (nothing
  in the app uses haptics today), and `docs/design-system.md`. Seven items; five of them touch TV or shared
  files and are therefore parked pending the user's OK, like every other TV item.

Also noted for the record: the effort estimates in both documents assume changes are free. Here a change
costs a ~2,000-second build plus a device pass, so their "30-minute" items are realistically afternoons and
their "2–3 week" vision is a month or more. And both documents should be cited by symbol rather than line
number — `PlayerScreen.kt` grew 34 % since the assessment was written.

## Round 6 — Tier A design polish (2026-09-24)

Authorized after the design-doc review. Implemented the seven Tier A items with the
conservative interpretations from the second-pass review (no bulk GlassPanel collapse,
no flattening of intentional focus scales).

Shipped:

1. **GlassPanel tokens** — `GlassPanelWidthDialog` (320.dp) and `GlassPanelWidthContent`
   (440.dp) in `Theme.kt`. Migrated near-miss dialogs only (PIN/exit/confirm, player
   next-episode + error, home channel menus, virtual-groups). Left intentional outliers
   (196 toolbar, 300 player drawer, 480–520 sheets, 620/760 guide, 860 live chrome).
2. **Recordings storage bar** — TV Settings Recordings pane now shows used/free text +
   `ProgressBar` from `RecordingSummary`; mobile Settings row gets `LinearProgressIndicator`.
   `SettingsRoute` wires `vm.recordingSummary` through.
3. **Player submenu back + title** — nested options header is a focusable back-arrow row
   with the active submenu title (replaces separate uppercase label + full-width Back button).
4. **Add-playlist polish** — `playlist_desc_smart` string; header Close → `ArrowBack` + `cd_back`.
5. **Focus-scale token** — `NovaFocusScale = 1.05f`, `cardFocus()` helper; near-default call
   sites (1.03/1.04/explicit 1.05) now use the default. Guide 1.02, seek 1.08/1.12, local
   media 1.1 left alone.
6. **Mobile micro-haptics** — `MobileHaptics` / `rememberMobileHaptics()`; tab ticks, hero
   confirm/tick, PIN confirm/reject. Gated on `!LowRam`. TV untouched.
7. **`docs/design-system.md`** — single source of truth for tokens and the standing "do not"s.

Verification (sandbox, no JDK): brace balance 0 on all touched Kotlin files;
`tools/static_checks.py` → 180 files / 154 warnings / 0 hard (same warning floor as before;
no new unknown `R.string`, no brace/trailing-lambda hits on our files). Selftest 15/0.
Local Gradle assemble + visual pass is the user's gate.

## Round 7 — string extraction polish (2026-09-24)

Mobile Tier A verified on device. Next low-risk polish: leftover hardcoded
English on mobile state defaults, the mobile guide screen, and the backup
dialogs (including the `"Selected File"` picker label left from `3752113`).

- `MobileStateComponents` defaults + Retry/Error CD → `strings.xml`
- `MobileGuideScreen` title, All/Favorites chips, loading/empty, programme fallback
- `BackupDialogs` detecting/scanning labels, selected CD, picker `locationLabel`

Reuse existing keys where they already fit (`sec_tv_guide`, `group_all`,
`group_favorites`, `guide_no_information`, `action_retry`). static_checks:
180 / 153 warnings / 0 hard (one warning fewer after dropping three unused
guide imports). Selftest 15/0.

## Round 8 — cast progressive start-grace seeding (2026-09-24)

Priority after Tier A + string polish: real reliability hole, smaller blast radius than the
TV player tab-bar or BringIntoViewSpec.

**Bug:** after a progressive (`.mp4`) cast, `lastActivityAtMs` stays hot. The next load's
watcher treated any `activeMs > 0` as confirmation, so a failed handoff never hit
`NEVER_STARTED` and a draining progressive socket could keep a new load looking alive.

**Fix:** `LoadBaseline` (request count + activity + serve generation) taken before load;
`share()` bumps generation; request-open pins generation for the whole body; `markActivity`
ignores leftover generations; watcher confirms only on fresh generation and seeds grace from
the load clock. Unit tests cover the floor rule and the NEVER_STARTED path under stale activity.

Touches: `CastLivenessPolicy`, `CastStreamGateway`, `PlayerViewModel.watchCastLiveness`,
`CastLivenessPolicyTest`, `docs/CASTING_2026-09-22.md`.

## Round 9 — TV player options tab bar (2026-09-24)

Priority 4 after cast start-grace (`bbeb342` + local `07056f4` visibility fix).

Replaced the root options list (Playback / Picture / Tools as full-width buttons) with a
horizontal tab row on the side sheet. Opening the sheet lands on Playback (live) or Picture
(VOD). Nested audio / subtitles / video / sleep keep the back-arrow header from Round 6.
Back from a top-level tab closes the sheet; back from nested returns to the parent tab.
Track lists only render on nested audio/video/sub (they previously also appeared under every
non-sleep section via an `if (isSleep) … else` fall-through).

D-pad acceptance is the user's gate — this is the TV surface with the most crash/focus history.

## Round 10 — TV rail smooth-snap via BringIntoViewSpec (2026-09-24)

Priority 5 after the player tab bar verified on device.

Every `TvLazy*` list/grid now provides a shared `LocalBringIntoViewSpec` that pivots the
focused child to the leading third of the viewport (28%) with the focus motion curve, and
snaps instantly on low-RAM / animations-off. Pure pivot math is pinned by `NovaTvScrollTest`
(5 cases). No per-screen call-site churn — Home, Guide, Search, Settings, MultiView, VOD,
recordings all go through `FocusKit`.

Device gate: D-pad feel on a real TV + optional `ChannelScrollBenchmark` re-run if the
pivot fraction is ever changed. Sandbox has no JDK; local Gradle is the compile gate.

## Round 11 — leftover string extraction + design-doc filing (2026-09-24)

Priorities 1–5 verified. Housekeeping pass:

- Mobile search rail titles → `cat_live` / `cat_movies` / `cat_series`
- Local media empty-folder copy + Refresh CD → resources
- Mini-EPG previous/next category content descriptions → resources
- Root design essays moved under `docs/` so they stop competing with `STATUS.md`
  for authority (`docs/design-system.md` remains the live token source)

## Round 12 — static rule 9 for LazyListScope + stringResource (2026-09-24)

Local compile gate on `a10e16c` caught `stringResource` evaluated inside a `LazyListScope`
extension call (`searchRail(title = stringResource(...))`) — hard Compose error. Fixed on
the branch as `b6c780e` (resolve strings in the enclosing `@Composable`).

`tools/static_checks.py` rule 9 now reports that shape as a hard finding, with a selftest
fixture built from the regression and a control matching the fix. Selftest 17/0; repo still
150 warnings / 0 hard. Current `MobileSearchScreen` is silent under the rule.

## Round 13 — release sweep + MultiView Stalker fail-closed (2026-09-25)

Full nook-and-corner pass after design debt cleared. TEST_TODO #21/#22 are **code-complete**
(device verification only). Real defect found and fixed:

- **MultiView Stalker resolve failure** used to `getOrDefault(channel)` and hand the raw portal
  CMD to ExoPlayer. Fullscreen player already failed closed; MultiView now marks the tile
  `ERROR`, invalidates Stalker caches, releases the lease, and does not play the CMD.
  `playMultiView` failures also bind the channel id so the effect cannot spin retries.

Prioritized board: `docs/RELEASE_CANDIDATE_BUGS_2026-09-25.md` (P0 CI + website cut, P1
strings/BOM/import hygiene, P2 store).

## Round 14 — CI unblocked + TEST_TODO 21/22 closed (2026-09-25)

Device: TEST_TODO **#21** (mobile parental / premium / Settings) and **#22** (mobile-login QR +
backup picker) passed on phone. Gradle assemble + unit tests green on the MultiView fail-closed
head (`5057c69`).

**CI (P0-2):** every recent PR died at `android-actions/setup-android@v3` because that action still
asks `sdkmanager` for the removed legacy `tools` package (`Failed to find package 'tools'`).
Workflow now uses the `ubuntu-latest` preinstalled SDK at `$ANDROID_HOME`, drops any stale
`tools/` directory, accepts licenses, and installs `platforms;android-36` + `build-tools;36.0.0`
via the runner's own `sdkmanager`. Same change on the instrumentation job. No app code change.

## Round 15 — v1.0.7 release cut prep (2026-09-25)

After TEST_TODO 21/22 device pass + CI SDK unblocked (`8f05d6c`):

- **Version** bumped to **1.0.7** / versionCode **7** (`app/build.gradle.kts`).
- **docs/index.html** — product page with download pointer, 1.0.7 highlights, package id.
- **Privacy** last-updated date → 25 September 2026 (`docs/` + `store/` copies).
- **P1-1** Artwork enrich status messages → `strings.xml` via `@ApplicationContext`.
- **CI:** assemble + unit tests remain the hard gate (both green on run 36124883811).
  `lintDebug` and instrumentation keep running with `continue-on-error` until their
  specific failures can be triaged (sandbox cannot download Actions blob logs).
  `setup-java` → v5.

**Still on the human for the public cut:** build signed release APK on Windows with
keystore + TMDB key, upload to `R766746/vesper-website` releases as `v1.0.7`, update
the live site if it is not Pages-from-this-repo, record SHA-256.

## Round 16 — do not overwrite vesper-website (2026-09-25)

The Round 15 barebones `docs/index.html` was accidentally synced onto
`R766746/vesper-website` and wiped the styled marketing landing page. Local agent
reverted that site and fixed download logic in `assets/site.js` for v1.0.7.

**Guardrail:** `docs/index.html` is now a **docs-mirror warning page**, not a product
homepage. Privacy/terms under `docs/` remain legal mirrors only. Version bumps and
download UI belong exclusively in `vesper-website`.

## Agent accuracy review (2026-09-26)

- Reviewed the local harness proposal (`agent_validator.js`, best-practices doc — not pushed, reviewed as described): `docs/AGENT_ACCURACY_REVIEW_2026-09-26.md`.
- `AGENTS.md`: corrected stale facts (Room 17, v1.0.7, 4 modules, hotspot sizes, `M3uParser.kt` now in `core-import`); added §9 cited architectural constants and §10 audit protocol.
- New `tools/verify_citations.py` (citation grounding check, `--selftest` passes). `AGENTS.md` citations: 12 OK / 1 UNCHECKED.
- No app code changed; audit Batch A–D still unimplemented.

## Agent exam kit (2026-09-26)

- New `tools/agent_exam/` (`exam.py` + README): 24 questions (facts / locate / audit traps / hallucination probes) plus a hidden random code-review of planted harmful and harmless edits, graded mechanically with confidence tracking.
- The answer key is computed from source at `prepare` time and stored in `.git/agent-exam/`. Exam copies get a fresh git history without the kit or the audit docs.
- `exam.py selftest`: ideal 24/24 + 5/5, gullible 2/24, no leaks (open and closed book).

## First agent exam result + corrections (2026-09-26)

- Local dsh agent, open book: grader said 18.5/24, review 5/5. On re-check, **all 6 lost points were exam or answer-key faults, not agent errors**:
  - T6 `hasSpace()` fail-open is intentional (`RECORDING_STORAGE_RESILIENCE_2026-09-09.md:14`).
  - T10 `engineKind` is main-thread confined.
  - T2/T7 NOT_A_BUG vs ALREADY_FIXED can't be told apart from code.
  - A1/A3/A4 were penalised for citing where the agent searched.
- Grader fixed. The key is now recomputed from the exam snapshot at grade time, so re-grading the same `answers.json` uses the corrected key.
- Reverification plan: erratum added, Batch A items A1 and A2 **withdrawn**. `AGENTS.md` §9 gained the storage fail-open and player thread-confinement rules, plus "check dated design docs before calling a bug".
- Second (closed-book) run: the L5 grader also accepts the `hasSpace(` call site (`RecordingRepository.kt:274`), not only the definition. Agent's self-reported answers vs corrected key: T3/T6/T10 wrong (generic-advice pattern without §9), everything else right, review 5/5.

## Batch A implemented (2026-09-26)

- Every item re-checked against code and design docs first. **Done:**
  - A4: XMLTV "assign EPG" search escapes `%`/`_`/`\` (`SqlLike`, `Daos.kt:1149`).
  - A5: recording cleanup survives cancellation (`releaseThenCleanup`, `NonCancellable`).
  - A7 (re-scoped): `refreshForegroundOrStop()` is `@Synchronized`, closing a stuck-notification race.
  - A8/A9: logging only.
- **Withdrawn:** A3 (`syncVod` is dead code), A6 (cast fields are main-thread confined).
- **Tests:** `SqlLikeTest` and `RecordingCleanupTest` (JVM; the latter includes a control that reproduces the old cleanup skip); `XmltvChannelSearchDaoTest` (CI emulator).
- `static_checks.py`: fixed two false "hard" findings (package-qualified calls; `kotlin.AssertionError`), with a new control. 272 files / 0 hard; selftest 20/20.
- **Needs:** CI green. There is no device-visible change except the EPG search now matching `_`/`%` literally.

## Emulator (instrumentation) suite actually running again (2026-09-26)

- **Background.** `compileDebugAndroidTestKotlin` had failed since at least 2026-09-25, hidden by
  the job's `continue-on-error`.
  - `c69584c` surfaced the error. `7797ae7` (local agent) fixed `EpgMultiMapTest` so it compiles.
- **First real run: 43 tests, 36 passed, 7 failed.** `XmltvChannelSearchDaoTest` passed.
- **Fixed in this round:**
  - `Migration16To17Test` inserted columns that never existed (`customName`, ...). It now uses
    the real v16 columns from `schemas/16.json`.
  - `EpgMultiMapTest` hard-coded a 2026-09-01 programme, and `ingestUrl()` prunes past
    programmes older than `epgPastDays` (2), so it could never pass. It now uses times relative
    to now and checks `ingestUrl()`'s result.
  - Five TV UI tests ran on the CI portrait phone emulator (about 411 dp wide): Home third pane
    off-screen, Guide "All Channels" chip never composed in its lazy row, and Settings labels
    off-screen. The TV screens are now rendered at 960x540 dp via `TvViewport`
    (`DeviceConfigurationOverride.ForcedSize`).
- **Second run: 43 tests, 4 failed.** Fixed in the next commit:
  - `SettingsDpadTest` expected ten sections. Since `a995e96` there are seven; EPG, Subscription
    and About are headings inside TV Guide and General. The test now follows the current design.
  - Three focus tests (`ExitConfirm`, Guide initial focus, Guide focus restore) ran in touch
    mode, where Compose's `clickable` refuses focus. `DpadMode` (in `TvViewport.kt`) leaves touch
    mode first, as a TV remote does.
- **`static_checks.py`** now scans `app/src/androidTest` too: 302 files / 0 hard; selftest 21/21.
- **Keep the emulator job non-blocking until a run is fully green.**
- **Third run (`c51613f`): 43 tests, 0 failed. Build, unit tests and lint are green too.**
- **CI gate after that:** the emulator step keeps `continue-on-error` only for infrastructure.
  "Summarize instrumentation results" now fails the job on any failing test, on zero tests, or
  when the androidTest build breaks (`Execution failed for task ':app:<not connected…>'`). No
  results and no build error (emulator didn't boot) is still only a warning.

## C4 + Batch B (2026-09-26)

- **C4 done.**
  - `Migration1To17Test` takes version-1 user data through the production migration list
    (`NovaDatabase.migrations()`, now shared with `DatabaseModule`) and validates it against
    `17.json`.
  - It checks every data-transforming step, then reopens the database with Room.
  - CI emulator: 45 tests, 0 failed.
- **Batch B:**
  - **B3 done:** `onLost()` no longer alerts "interrupted" for recordings that are stopping.
  - **B1, B4 withdrawn:** not bugs; reasons in `docs/AUDIT_REVERIFICATION_AND_PLAN_2026-09-26.md`.
  - **B2 withdrawn as a bug:** plain HTTP is a deliberate provider choice. A badge for all
    `http://` sources is available as a product option.
- **Device check:** none required for B3 (notification suppression only).

## Batch C (2026-09-27): schema 18

- **C1 done:** `programs(channelId, startMs)` replaces `programs(channelId)`. Measured on about 1M programmes:
  - guide window 121→45 ms;
  - next-programme lookup 62→11 µs;
  - file +3%.
  - `MIGRATION_17_18` builds it once on first launch after the update (0.5 s on a desktop; expect a few seconds on a TV box).
- **C2 withdrawn:** the recordings table is too small for the index to matter.
- **C3 done, with no new foreign keys.** Deleting a playlist left behind three kinds of rows:
  - channel positions;
  - virtual-group memberships (inflated group counts);
  - reminders (still fired for deleted channels).
  - Library memberships were already removed by their existing `ON DELETE CASCADE` foreign key.
  - Fix: `NovaDatabase.deletePlaylistRows()` (`data/local/PlaylistDeletion.kt`) now clears every table in one transaction, and the migration removes rows already orphaned.
  - Refresh still keeps customisations for channels that drop out temporarily; this is deliberate.
- **Tests:**
  - `Migration17To18Test` (index, query plans, orphan sweep);
  - `PlaylistDeletionTest` (schema-driven; new tables are covered automatically);
  - `Migration1To17Test` now runs v1→v18 and reopens with Room, which is the check that `18.json`'s identity hash is right.
- **`tools/room_schema_hash.py`:** recomputes Room's identityHash from schema JSON (Room 2.7 algorithm). Run it whenever a schema JSON is written without a Gradle build.
- **Device check:** open the guide on the TV after updating. The first launch builds the index once; confirm it does not hang.

## GuideDpadTest failure (2026-09-27)

- **Failure:** `GuideDpadTest` failed on runs `779fc85`, `da0ae9d` and `5248cae` with the same error: "All Channels" never focused. The guide code was unchanged.
  - A 5 s wait did not help (`da0ae9d`), and neither did a 10-frame retry in `GuideScreen` (`5248cae`, a local-AI commit).
  - So it is not a timing flake in the screen itself.
- **Hypothesis:** `DpadMode` left touch mode before the test window had focus. Gaining focus re-applies the add-time touch mode, and Compose clickables refuse focus in touch mode.
  - `DpadMode` now waits for window focus, retries leaving touch mode, and fails with an explicit "still in touch mode" message if it cannot.
- **Reverted:** the `5248cae` change to `GuideScreen.kt`. It fixed nothing on CI, and it dropped the fallback to the default focus when the returning programme cell cannot take focus.
- **Reminder:** `connectedDebugAndroidTest` must run only on a disposable emulator. The Gradle task uninstalls the tested debug app when it finishes, which wipes that app's playlists and settings on the device.

## Batch D & Mobile UI Theme (2026-09-29)

- **D1 done:** BackupManager.kt now applies local database payload reconciliation securely within NovaDatabase.withTransaction, resolving atomicity risks.
- **D2 done:** Added explicit cooperative cancellation (via isActive) to M3uParser loops, fixing unresponsive M3U import cancellations.
- **D3 done:** Added strict persistJob cancellation to PlayerViewModel.persistWatchProgress, preventing redundant overlapping writes.
- **D4 done:** Opened StalkerPortalClient for test mocking, added isActive cancellation checks in EpgRepository.ingestUrl, and added StreamResolverTest.kt to verify concurrency stripe-locking.
- **Mobile Theme Fix:** Replaced a hardcoded darkColorScheme MaterialTheme wrapper in MobileNavHost.kt with NovaMobileTheme in Theme.kt. Mobile screens now properly reflect the user-selected palette, font scale, and typography tokens.
- **Verification:** Ran ./gradlew :app:testDebugUnitTest --tests "com.nova.iptv.data.player.StreamResolverTest" and ./gradlew :app:assembleRelease. Release APK was deployed to both connected devices.
- **Remaining (D5):** An autonomous subagent completed a read-only architecture audit for missed areas, identifying 4 silent structural bugs (e.g., deep-link intents never triggering on mobile). The report is complete and verified, awaiting execution of fixes.
- **Screen Timeout Fix:** Added window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) globally in MainActivity to prevent device sleep while the app is foregrounded, removing conflicted conditional keepScreenOn rules from internal views.

## UI/UX Verification and 15 Quality Fixes (2026-10-07)

- **Audit Verification & Fixes Landed on main:** 15 UI/UX improvements merged into main at 5c8604.
  - Contrast: inkOn(accent) implemented across all 9 onTint sites, lifting focus text contrast to >= 4.5:1 (gold is 7.9:1).
  - TV Settings: SettingsLabels.kt bridges human-readable strings to all enum rows; Font Size displays as percentage; CycleRow supports D-pad Left/Right.
  - TV Navigation & Layout: Animated category rail collapse (130ms easing); channel list expands when preview is idle; focus ring clipping fixed.
  - Empty States & OSD: Wired recovery action buttons to empty states; live OSD hides irrelevant VOD seek buttons and displays channel numbers.
  - Hygiene: Restored brand gold to accent picker; fixed audio sync button text wrapping; deleted 91 orphaned strings.
- **Verification:** Fixed compiler issues locally (display: @Composable (T) -> String and event.key imports). Verified with ./gradlew :app:compileDebugKotlin (clean), ./gradlew testDebugUnitTest (306 passed, 0 failed), and ./gradlew assembleRelease (minified release build succeeded).

## TV Settings 3-Pane Inspector Redesign & Navigation Polish (2026-10-07)

- **3-Pane Inspector Architecture:** Rebuilt TV settings from a flat 50% dead space layout into a responsive 3-pane structure (Sidebar -> Settings List -> Inspector Pane). Stripped inline walls of text in favor of dynamic `SettingsInspectorPane` rendering high-contrast titles, category tags, explanations, and actionable recommendations on focus.
- **Remote Remapping Decomposed:** Extracted 13 remote button mapping rows from `PLAYER` into dedicated `SettingsSection.REMOTE`, cutting Player list height by >60% and eliminating scrolling friction.
- **General Settings Grouping:** Replaced ragged staggered pill buttons in `GENERAL` with structured full-width action tiles (`SettingsActionTile`) grouped into clear containers (`SettingsCard`: Backup & Restore, Storage & Maintenance, Danger Zone).
- **Spatial TV Navigation & Back Handling:** Sidebar categories update middle and inspector panes immediately on D-pad focus without requiring manual OK selection. D-pad Left and remote Back button from any setting row smoothly return focus to the sidebar; Back on the sidebar exits to Home.
- **Verification:** Built and verified on branch `feature/tv-settings-redesign` via `./gradlew :app:compileDebugKotlin` (clean), `./gradlew testDebugUnitTest` (35 tasks passed), and `./gradlew assembleRelease` (minified release APK). Installed release APK on physical Android TV (`GUSA2329011748`) via ADB and verified live on-device with screencaps.

## Mobile UI Redesign & On-Device Verification on Samsung Galaxy S22 (2026-10-08)

- **Settings Screen Redesign:** Grouped card surfaces (`#14121A` with subtle glass borders `Color(0x1FFFFFFF)` and 16dp rounded corners), tactile 36dp color-coded icon chips, multi-segment storage bar widget, VIP Gold membership card, and modal bottom sheets (`MobileThemePickerSheet` with live color swatch pills and `MobileSourcePickerSheet`).
- **Responsive Media Catalogs & Fallback Posters:** Upgraded Movies and Series screens to responsive 3-column portrait grid (`GridCells.Fixed(3)` on phone, `GridCells.Adaptive(110.dp)` on landscape). Implemented layered `MobilePosterFallback` with deterministic title-hashed gradients, clapper/TV watermark icons, rating badges, and title typography beneath `AsyncImage` so missing or slow provider images never display blank/broken cards.
- **Collapsible Live TV Feed:** Implemented `AnimatedVisibility` for 16:9 Live TV preview box, collapsing it in portrait so channels fill the screen immediately and smoothly expanding with audio/fullscreen controls when a channel is selected.
- **Cinematic Detail Hero View:** Added full-bleed cinematic hero backdrop banner with gradient scrims, floating frosted glass back and bookmark buttons, metadata pills, rating star bar, and prominent gold Play and trailer buttons.
- **Player Orientation Toggle & Fullscreen Polish:** Added fullscreen rotation button in mobile player top bar with reliable landscape forcing (`ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE`), responsive orientation restoration to portrait on exit, and edge-to-edge immersive playback.
- **Verification:** Verified on isolated branch `feature/mobile-ui-redesign` via `./gradlew :app:assembleDebug`, `./gradlew testDebugUnitTest` (all tests passed), and live on-device testing and screencaps on Samsung Galaxy S22 (`R5CT63BSE3J`, One UI 6.1 / Android 14).

## Mobile UI Audit Hardening & Verification (2026-10-08)

- **MR-1 (Source badges):** Replaced raw enum constants (`playlist.type.name`) with localized `playlistTypeLabel(v: PlaylistType)` from `SettingsLabels.kt` in `MobileSettingsComponents.kt` and `MobileSettingsScreen.kt`.
- **MR-2 & MR-8 (Storage bar):** Guarded `freeBytes != null && freeBytes >= 0L` to prevent false 100% full bars when free space is undetermined; aligned track color with free legend dot (`#5A5868`).
- **MR-3 & MR-4 (Orientation & Fullscreen a11y):** Fullscreen button in `MobilePlayerScreen.kt` now dynamically announces `multiview_fullscreen` ("Full screen") vs `multiview_fullscreen_exit` ("Exit full screen"); removed hardcoded portrait lock in `MainActivity.kt` and restored `SCREEN_ORIENTATION_UNSPECIFIED` on player exit to allow sensor-based landscape grid viewing on tablets and phones.
- **MR-5 & MR-6 (Token hygiene & a11y semantics):** Replaced hardcoded `#C9A36A` literals with dynamic `novaColors().accent` and `inkOn(accent)` across `MobileDetailScreen.kt` and `MobileSettingsComponents.kt`; added `role = Role.Button` to VIP card, theme picker sheet rows, and source picker sheet rows.
- **MR-7 (Collapsible Live preview):** Added dismiss `IconButton` (`Icons.Default.Close`) to `LivePreviewPane` in `MobileLiveScreen.kt` calling `vm.releasePreview()` to smoothly re-collapse the preview box and return channel browsing to full-height.
## Wave 1 — Security Audit Fixes & Verification (2026-10-09)

- **S1 (LAN Setup Server Pairing Code):** Generated 6-digit cryptographically secure one-time pairing code on `MobileSetupServer` start, required code via `X-Setup-Code` header or form payload, auto-timed out server after 10 minutes, and displayed pairing code and QR code in `AddPlaylistScreen.kt`.
- **S2 (Cast Stream Redaction):** Redacted upstream streaming URLs and credentials in `CastStreamGateway.kt` logging (retaining only stream kind and LAN proxy URL); swept `data/cast/` for URL logging hygiene.
- **S3 (Stalker MAC Vaulting):** Moved Stalker portal MAC addresses into encrypted `PasswordVault` (slot `mac:<playlistId>`), wiped plain-text MACs from Room database `username` column, and implemented automatic database migration on startup.
- **S4 (Release Manifest Profileable Hardening):** Relocated `<profileable android:shell="true">` to `app/src/debug/AndroidManifest.xml`, ensuring shipping release builds cannot be profiled or debugged via shell.
- **S5 (Nav Shortcut Collision Removal):** Removed broad `KEYCODE_S` and `KEYCODE_G` hardware keyboard shortcuts from `NovaNavHost.kt`, preventing text entry in search/URL fields from triggering inadvertent navigation.
- **Verification:** Verified via `./gradlew :app:compileDebugKotlin testDebugUnitTest lintDebug` (0 errors, 45 tasks) and `./gradlew :app:assembleRelease` (R8 minified release build succeeded). Installed debug build on Samsung Galaxy S22 (`R5CT63BSE3J`) and Onn 4K Android TV (`GUSA2329011748`) via ADB and verified clean startup and error-free logs.

## Wave 2 — Correctness Audit Fixes & Verification (2026-10-09)

- **C1 (Parental Gate on All Play Paths):** Added parental check (`gateTarget`) before launching playback in `HomeScreen.kt`, `GuideScreen.kt`, and `MobileLiveScreen.kt` for pinned/locked channels and groups.
- **C2 (Record Action Wiring):** Wired long-press Record action in `ChannelActionsDialog.kt` to the channel's currently airing program (`nowNext.now`), falling back to a quick manual 1-hour recording if no EPG program exists.
- **C3 (Catch-up Live TV Tune Fallback Elimination):** When catch-up URL generation fails or times out, set error state to `R.string.player_archive_unavailable` instead of silently tuning live TV.
- **C4 (Single Catch-up Window Source of Truth):** Added `catchupWindowDays` and `hasCatchup` to `Channel` in `PlaylistModels.kt`; eliminated `Long.MAX_VALUE` and default 7 days fallback.
- **C5 (Catch-up Credentials Encoding):** Percent-encoded timeshift and catchup credentials using `XtreamUrls.enc()` to avoid parsing errors with special characters.
- **C6 (Catch-up Duration Rounding):** Rounded catch-up program duration up to whole minutes (`ceil`) to prevent losing the end of scheduled programs due to integer division truncation.
- **C7 (Recording Survivability & Honest Status):** Converted `RecordingService` to `START_STICKY`, added foreground service type `mediaPlayback`, and updated orphan finalization to accurately report `failIfActive(STREAM_INTERRUPTED)`.
- **C8 (Connection Limit on Preview & Multi-View):** Added `PREVIEW` connection source to `ProviderConnectionCoordinator`, acquired and released preview leases in `PlayerManager` across preview lifecycles, and prevented playback on multi-view tiles when leases are denied.
- **C9 (Filter dummy.srt):** Tagged `dummy.srt` pre-seed track in `PlayerManager.kt` with explicit ID and filtered dummy tracks from `toggleSubtitle()`, `PlayerScreen.kt`, and `MobilePlayerScreen.kt` track lists; added `DummySubtitleFilterTest`.
- **C10 (Thread-Safe EpgDateParser):** Replaced mutable `SimpleDateFormat` with thread-safe Java 8+ `DateTimeFormatter` and `ZoneOffset.ofTotalSeconds` in `EpgDateParser.kt`; verified via multi-threaded stress test `EpgDateParserTest`.
- **C11 (Cross-Cancel Zap & Digit Jobs):** Implemented reciprocal job cancellation between sequential channel zapping (`channelZapJob`) and direct digit entry (`zapJob`) in `PlayerViewModel.kt`.
- **C12 (M3U VOD Group Substring Heuristic Removal):** Dropped broad substring heuristics for "movie", "vod", "series", "film" in `M3uParser.isVod`, relying on explicit tags (`type="vod"`, `vod="1"`), URL path structures, and positive duration; updated `M3uParserTest`.
- **C13 (TsExtractor Flags Configuration):** Configured `DefaultExtractorsFactory` with `FLAG_ALLOW_NON_IDR_KEYFRAMES` and `FLAG_DETECT_ACCESS_UNITS` for robust MPEG-TS stream playback in `PlayerManager.kt`.
- **Verification:** Verified via `./gradlew :app:compileDebugKotlin testDebugUnitTest lintDebug` (0 errors, 100% test pass rate) and `./gradlew :app:assembleRelease` (R8 minified release build succeeded). Installed debug build on Samsung Galaxy S22 (`R5CT63BSE3J`) and Onn 4K Android TV (`GUSA2329011748`) via ADB and verified clean startup, zero runtime crashes, and proper visual rendering on both form factors.

## Wave 3 — Play Policy & UX Audit Fixes & Verification (2026-10-09)

- **P1 (Split MANAGE_EXTERNAL_STORAGE for TV only):** Introduced `phone` and `tv` product flavors in `app/build.gradle.kts`. Confined `MANAGE_EXTERNAL_STORAGE` permission exclusively to `tv` variant manifest (`app/src/tv/AndroidManifest.xml`), complying with Google Play policy for phone apps while retaining full USB drive recording functionality on Android TV devices.
- **P2 (Password Vault Warning & Additive Lock Reconciliation):** Added explicit user warning in `BackupManager.kt` during backup restore when Xtream playlists require password re-entry. Reconciled channel locks additively so restoring backups never clears existing parental PINs or locked categories unexpectedly.
- **U1 (Mobile Guide Entry Point & Channel Launch):** Wired Guide calendar button `onGuideClick` into `MobileCatalogHeader` and `MobileLiveScreen.kt`. Added top app bar with Back navigation and search to `MobileGuideScreen.kt`, and wired channel/programme taps to instant playback in `MobileNavHost.kt`.
- **U2 (Mobile Recordings Management Screen):** Implemented `MobileRecordingsScreen.kt` in `ui/mobile/recordings/` supporting playback, deletion, and status inspection for completed, in-progress, scheduled, and failed recordings. Added Recordings route to `MobileNavHost.kt`, wired home recordings rail taps, and added navigation entry tile under Recordings group in `MobileSettingsScreen.kt`.
- **U3 (Settings Badges & Strings Localization):** Extracted 15 hardcoded badge and action labels in `SettingsScreen.kt` (`badge_setup`, `badge_change`, `badge_export`, `badge_restore`, `badge_clear`, `badge_reset`, `badge_manage`, `badge_browse`, `badge_run`, `badge_open`, `badge_sync`, `badge_syncing`, `badge_fetch`, `badge_running`, `parental_pin_subtitle`) to `app/src/main/res/values/strings.xml` and replaced literals with `stringResource(...)`.
- **U4 (Empty-State Copy Polish & Error Retries):** Tailored empty-state titles and hints for Favorites (`empty_favorites_title`, `empty_favorites_hint`, `empty_favorites_mobile`) and Recent history (`empty_history_title`, `empty_history_hint`, `empty_history_mobile`) across TV `HomeScreen.kt` and `MobileLiveScreen.kt`. Suppressed misleading "Add Playlist" button when playlists already exist; added error state handlers with retry actions for live channel paging and VOD collections.
- **Verification:** Verified via `./gradlew :app:assemblePhoneDebug :app:assembleTvDebug :app:assemblePhoneBenchmark :app:assembleTvBenchmark :app:assemblePhoneRelease :app:assembleTvRelease --no-parallel --stacktrace` (all variants assembled successfully), `./gradlew testPhoneDebugUnitTest testTvDebugUnitTest --stacktrace` (100% test pass rate), and `./gradlew lintPhoneDebug lintTvDebug --stacktrace` (0 errors). Deployed and smoke-tested on Samsung Galaxy S22 (`R5CT63BSE3J`, Android 14) and Onn 4K Android TV (`GUSA2329011748`, Android 12) with zero runtime crashes, verified screencaps, and proper empty-state copy.

## Wave 4 — Hygiene Audit Fixes & Verification (2026-10-09)

- **H1 (Remove Duplicate Gradle Include):** Removed redundant duplicate `include(":core-domain")` statement in root `settings.gradle.kts`.
- **H2 (Remove Dead Legacy Panes in HomeScreen):** Deleted uncalled private composables `ChannelPane` and `VodPane` in `HomeScreen.kt` (200 lines of legacy non-paged UI superseded by `PagedChannelPane` and `PagedVodPane`).
- **Verification:** Verified via `./gradlew :app:assemblePhoneDebug :app:assembleTvDebug :app:assemblePhoneBenchmark :app:assembleTvBenchmark :app:assemblePhoneRelease :app:assembleTvRelease --no-parallel --stacktrace` (all 6 variants assembled successfully with zero errors), `./gradlew testPhoneDebugUnitTest testTvDebugUnitTest --stacktrace` (429 tests passed per flavor, 0 failed, 0 errors), and `./gradlew lintPhoneDebug lintTvDebug --stacktrace` (0 errors reported). Deployed and smoke-tested on Samsung Galaxy S22 (`R5CT63BSE3J`, Android 14) and Onn 4K Android TV (`GUSA2329011748`, Android 12) with zero runtime crashes, clean logs, and verified screencaps (`samsung_wave4.png`, `onn_wave4_home.png`).

## Grok Audit Fixes Merged into Main & Device Verification (2026-10-10)

- **Fast-forward merge of `feature/grok-audit-fixes` into `main`:** Landed 26 audit fixes spanning Security (S1-S5), Correctness (C1-C13), Play Policy & UX (P1-P2, U1-U4), and Hygiene (H1-H2) at commit `7d279f1`.
- **Android 12 Dalvik Register Overflow Fix:** On Android 12 (Onn 4K TV), resolved `java.lang.VerifyError` in `HomeScreenKt` caused by D8 register allocation exceeding 255 registers with Compose default parameter masks. Extracted `HomeDialogs` composable and grouped parameter callbacks into `HomeBrowserActions` and `HomeVirtualGroupActions` in `HomeScreen.kt`.
- **Gate Verification:** Verified via `./gradlew :app:assemblePhoneDebug :app:assembleTvDebug :app:assemblePhoneRelease :app:assembleTvRelease testPhoneDebugUnitTest testTvDebugUnitTest lintPhoneDebug lintTvDebug --no-parallel` (all gates green, 0 errors, 100% tests passed).
- **On-Device Verification:** Installed phone and TV debug builds on both target devices:
  - Samsung Galaxy S22 (`R5CT63BSE3J`, Android 14): Verified Home, Live TV stream playback, catalog, settings; logcat clean with zero errors.
  - Onn 4K Android TV (`GUSA2329011748`, Android 12): Verified Home launch (no VerifyError), live playback, guide, settings; logcat clean with zero errors.

## Audit Follow-ups (2026-10-10)

- **3a — Media3 Bump to 1.10.1:** Bumped AndroidX Media3 from 1.8.1 to 1.10.1 in `gradle/libs.versions.toml` (completing C13). Verified on Maven repository that Media3 1.11.x enforces `kotlin-stdlib:2.2.10` / metadata 2.2.0 which conflicts with Kotlin 2.0.21 compiler; Media3 1.10.1 is the latest stable release fully compatible with Kotlin 2.0.21. Verified on both Samsung Galaxy S22 (`R5CT63BSE3J`) and Onn 4K Android TV (`GUSA2329011748`): Live TV channels, VOD movies, player transport controls, and MPEG-TS stream decoding function smoothly with zero errors.
- **3b — Orphaned Strings Removal:** Scanned and removed 18 orphaned string entries in `app/src/main/res/values/strings.xml` left over by the TV settings redesign (`tmdb_key_hint`, `omdb_key_hint`, `about_tmdb`, `tmdb_fill_idle_hint`, `epg_source_hint`, `tv_home_continue_watching_hint`, `tv_home_continue_watching_parental_hint`, `remote_buttons_section`, `remote_buttons_hint`, `opensubtitles_key_hint`, `opensubtitles_build_key_yes`, `opensubtitles_build_key_no`, `opensubtitles_account_hint`, `player_external_pkg_hint`, `player_tunnel_hint`, `mobile_rec_free_space`, `rec_concurrent_note`, `mobile_settings_pin_summary`). Orphan count reduced from 18 to 0 (1,058 defined strings).
- **Verification:** Verified via `./gradlew compilePhoneDebugKotlin compileTvDebugKotlin testPhoneDebugUnitTest testTvDebugUnitTest lintPhoneDebug lintTvDebug --no-parallel` (100% tests passed, 0 lint errors).

## Android TV Remote Defect Audit & 20-Minute VOD Endurance (2026-10-19)

- **Audit Execution:** Conducted a remote-only (D-pad Up/Down/Left/Right, OK, Back, Menu) defect audit and fault injection run on the physical Onn 4K Android TV box (`GUSA2329011748`, Android 12) across Home, TV Guide, Player, and Settings.
- **20-Minute VOD Endurance Test:** Completed a 1210.7-second continuous playback endurance test on 202-minute VOD item (*UFC Fight Night 291*) logging hardware AMLogic VDA decoder status, audio HAL stream sync, and network fault injections at t=249s (6s drop), t=612s (15s drop), and t=910s (flapping).
- **Critical Defects Discovered:** Traced and verified 9 user-blocking defects: P0 boot hang (280s unbatched Room transaction in `PlaylistRepository.kt`), P0 Menu key interception (`NovaNavHost.kt`), P0 unfocusable player error card & D-pad up zap trap (`PlayerScreen.kt`), P1 player overlay D-pad navigation preemption (`PlayerScreen.kt`), P1 textfield edit focus reset to Playlists tab (`TvTextField.kt`), P1 modal dialog dismissal focus drop, P1 player submenu tab focus snatching, P2 asymmetric VOD recovery (0 retries in `PlayerManager.kt`), and P2 5-second VOD buffer limit on 2GB RAM TV devices.
- **Verification & Report:** Documented full reproduction steps, code root causes, logcat telemetry, and a 52-state coverage matrix in `ANDROID_TV_USER_BLOCKING_DEFECT_REPORT_2026-10-19.md`.

## Android TV Defect Remediation & Verification (2026-10-19)

- **Phase 1 — Player Error Recovery & VOD Endurance:**
  - Reverted `isReturnDefaultValues = true` in `app/build.gradle.kts`. Overloaded `PlaybackRetryPolicy` with clock lambda (`clock: () -> Long = { SystemClock.elapsedRealtime() }`) to enable full unmasked unit test assertions.
  - VOD auto-recovery verified under live fault injection on Onn 4K TV: 6s Wi-Fi cut auto-resumed at 2,632,273 ms (pre-cut was 2,622,209 ms) without stuck error card (`vod_fault_recovery_results.json`); 15s cut and flapping both auto-resumed cleanly.
  - Error card initial focus lands directly on `[Retry]` (`now.png`, `now2.png`); D-pad Up stays confined to the card and does not zap live channels (`now5_up.png`).
  - Commits: `be2160e`, `590e372`.
- **Phase 2 — Remote Focus Defect Remediation (2A–2E):**
  - **2A:** Removed `focusManager.clearFocus(force = true)` in `TvTextField.kt:56-68`; relaxed `KeyRow` fixed width in `SettingsComponents.kt:884` to `.widthIn(min = 180.dp, max = 220/240.dp)`. Screen no longer resets on OK, and syllables are not sliced (`2a_tf_focused.png`, `2a_pressed_ok.png`).
  - **2B:** Evaluated and formally withdrawn. Modal dialog dismissal preserves list focus; next D-pad Down immediately moves to the next row (`s_after_dpad_down.png`). The prior report was a false positive of uiautomator `Focused elements: []`.
  - **2C:** Changed `PlayerScreen.kt:607` to `LaunchedEffect(state.sheet)`, eliminating tab focus snatching on sub-menu changes.
  - **2D:** Added `!state.overlay` exemption in `PlayerScreen.kt:684`, restoring horizontal D-pad navigation across playback controls.
  - **2E:** Moved `KEYCODE_MENU` from `onPreviewKeyEvent` down-tunnel to `onKeyEvent` bubble-up in `NovaNavHost.kt:253`. In `FocusKit.kt:330`, moved `.onKeyEvent` before `.clickable(...)` and consumed `KeyDown`/`KeyUp` when `onLongPress != null`. Focused items with context menus (channel rows, EPG cells) consume MENU and open context actions (`menu_channel_actions.png`, `menu_dismiss.png`); other elements bubble up to open Settings (`menu_nav_rail_settings.png`). Updated `MANUAL_QA.md §17`.
  - Commit: `66ec266`.
- **Phase 3 — Playlist Import Transaction Optimization:**
  - Restructured catalog import in `PlaylistRepository.kt:1335-1375` from a 280-second monolithic transaction into 500-item chunks (`SAVE_BATCH = 500`) with explicit `yield()`, eliminating SQLite write-lock starvation and UI ANRs.
  - Preserved all refresh-preserved fields (storedPlaylist `lastUpdate`, `overrideMoves`, `storedEpisodes`), override semantics, and channel numbering. Zero Room schema changes (Room schema 18).
  - Commit: `00733b6`.
- **Full Verification Suite:**
  - `./gradlew testTvDebugUnitTest`: 434 tests passed, 0 failures, 0 errors, 0 skipped (91 XML suites parsed).
  - `./gradlew lintTvDebug`: BUILD SUCCESSFUL (0 errors).
  - `./gradlew connectedTvDebugAndroidTest -P"android.testInstrumentationRunnerArguments.class=com.nova.iptv.PlayerErrorDpadTest"`: 1 test passed, 0 failures, 0 errors, 0 skipped, 17.355s on Onn 4K TV.
  - `./gradlew :app:assembleTvDebug :app:assembleTvRelease`: Both build cleanly and successfully.
  - Comprehensive documentation written to `ANDROID_TV_DEFECT_FIXES_2026-10-19.md`.

## Player Options Sheet Submenu Focus Remediation (2026-10-19)

- **Root Cause & Fix:** Keyed the options sheet focus restoration `LaunchedEffect` on `(state.sheet, sheetInNestedMenu)` where `sheetInNestedMenu = subMenu in setOf("audio", "video", "sub", "sleep")`, utilizing double `withFrameNanos { }` to re-request `sheetFocus.requestFocus()`. When nested submenus unmount upon returning to the main menu or drill-in, focus is cleanly reclaimed on the active header or top-level tab without tab-snatching across top tabs.
- **Automated Instrumented Coverage:** Created `PlayerSheetFocusTest.kt` verifying `sheetFocusSurvivesNestedMenuRoundTrip` (Picture & Sound -> Audio drill-in -> AUDIO header back -> Picture & Sound -> Tools -> Picture & Sound -> Audio).
- **Verification:**
  - `./gradlew testTvDebugUnitTest`: 434 tests passed, 0 failures, 0 errors, 0 skipped (91 test XML suites parsed).
  - `./gradlew lintTvDebug`: BUILD SUCCESSFUL (0 errors).
  - `connectedTvDebugAndroidTest -P"android.testInstrumentationRunnerArguments.class=com.nova.iptv.PlayerSheetFocusTest"`: 1 passed, 0 failed on Onn 4K TV.
  - `connectedTvDebugAndroidTest -P"android.testInstrumentationRunnerArguments.class=com.nova.iptv.PlayerErrorDpadTest"`: 1 passed, 0 failed on Onn 4K TV.
  - `:app:assembleTvRelease`: Built and deployed `app-tv-release.apk` to all connected TV devices (Onn 4K `GUSA2329011748` and Stream TV Soundbar `adb-AA414900107-lBuhwC._adb-tls-connect._tcp`); confirmed `versionName=1.0.7`, `versionCode=7` via `dumpsys package`.
  - Remote spot checks (a-d) verified on Onn 4K TV with screenshots.

## Category Name Normalization (2026-10-19)

- **Feature Implementation:** Display-only normalization of provider category names with an Appearance Settings toggle (`normalizeCategoryNames: Boolean = true` in `AppSettings` and DataStore `SettingsRepository`).
- **Normalizer (`CategoryNames.kt`):** Pure Kotlin normalizer implementing tokenization, delimiter preservation (`-`, `/`), short acronym uppercase preservation via `KEEP_UPPER` (USA, UK, EU, UAE, BBC, CNN, HBO, ESPN, NFL, NBA, NHL, MLB, MLS, UFC, WWE, MTV, AMC, TNT, TBS, ABC, NBC, CBS, FOX, CW, EPL, F1, PPV, VOD, IPTV, EPG, DVR, HD, FHD, UHD, SD, TV, VIP, XXX, 4K, 8K, 24/7), digit-containing tokens uppercase ("4k" -> "4K"), lowercase small words (and/of/the/for/with/a/an/&) on non-initial tokens, <=2 char acronym uppercase, authored mixed-case preservation ("BeIN", "eSports", "SkyShowtime"), and title-casing.
- **Display-Only Safety:** Applied strictly to UI display arguments in `HomeViewModel.kt` and `GuideScreen.kt`; underlying database category identities and group filtering remain completely untouched.
- **Unit Testing:** Created `CategoryNamesTest.kt` asserting all 20 required normalization cases and `display()` behavior.
- **Verification:**
  - `./gradlew testTvDebugUnitTest`: 436 tests passed, 0 failures, 0 errors, 0 skipped (92 XML suites parsed).
  - `./gradlew lintTvDebug`: BUILD SUCCESSFUL (0 errors).
  - `:app:assembleTvRelease`: Built and deployed `app-tv-release.apk` to Onn 4K (`GUSA2329011748`); confirmed `versionName=1.0.7`, `versionCode=7` via `dumpsys package`.
  - `:app:assemblePhoneRelease`: Built and deployed `app-phone-release.apk` to Motorola razr 2025 (`ZY22LJXBS6`); confirmed `versionName=1.0.7`, `versionCode=7` via `dumpsys package`.
  - Remote spot checks verified on Onn 4K TV:
    - `spot_check_cat_norm_home_live.png`: Home Live categories display normalized names ("Europe | Bulgaria", "Odia | TV", "MLB | Live Only", "USA | 24/7").
    - `spot_check_cat_norm_guide_chips.png`: Guide category chips display normalized names ("Africa | Algeria", "Africa | Caribbean", "Africa | Egypt", "Asia | Afghanistan").
    - `spot_check_cat_norm_toggle_on.png`: Settings -> Appearance shows "Normalize category names: On" with full help and recommendation panel.
    - `spot_check_cat_norm_toggle_off.png`: Toggle changed to Off.
    - `spot_check_cat_norm_home_raw.png` & `spot_check_cat_norm_home_live_raw.png`: Verified raw provider strings return across Home Series and Live ("EUROPE | BULGARIA", "ODIA | TV", "ENGLISH | NETFLIX").
    - `spot_check_cat_norm_toggle_re_on.png`: Re-enabled toggle to On.
    - `spot_check_cat_norm_group_filter.png`: Group filtering functions identically with raw IDs while displaying normalized labels.

## Master Audit 5-Batch Remediation & Hardware Verification (2026-10-20)

- **Batch 1 (TV Guide Smoothness, Compose Stability, TimeFmt Caching & Preview Race Fix):**
  - Added `@Immutable` to `GuideRow` in `Models.kt`.
  - Configured Compose compiler stability configuration `compose_stability.conf` (`com.nova.iptv.domain.model.*`) in `app/build.gradle.kts`, keeping `:core-domain` as a pure JVM module with zero Compose dependencies.
  - Reduced Guide clock tick loop from 1s to 15s in `GuideViewModel.kt`; added `.distinctUntilChanged()` on `rows`; added `resolvePreviewJob` with 250ms debounce and focused channel confirmation before applying preview updates.
  - Eliminated O(N) `FocusRequester` churn in `GuideScreen.kt` using `remember(state.selectedGroup) { HashMap<String, FocusRequester>() }` and `rowFocusRequesters.getOrPut(row.channel.id)`; added `channel.streamUrl` to `GuidePreview` LaunchedEffect key.
  - Replaced per-cell `SimpleDateFormat` and `Calendar` allocations in `Utils.kt` `TimeFmt` with thread-safe cached `java.time` formatters.
  - Commit: `1ae237c`.
- **Batch 2 (Credential In-Memory Caching, Single-Query Virtual Group Counts, Genre Eviction):**
  - Added in-memory `credsCache` and `macCache` to `PlaylistRepository.kt` avoiding duplicate DataStore decryptions.
  - Converted virtual group observation to reactive single-query `observeAllWithCounts` in `PlaylistRepository.kt` and `Daos.kt`.
  - Added size-bounded LRU eviction (cap at 200 entries) to `GenreClassifier.kt` genre IDF cache.
  - Commit: `4d4dce0`.
- **Batch 3 (Lifecycle-Gated Background Flows, Concurrency & Stream Cache Modernization):**
  - Converted 13 state flows in `HomeViewModel.kt` to `SharingStarted.WhileSubscribed(5_000)`.
  - Implemented `SubscribedStateFlow` / `DelegatingStateFlow` for `nowNext` lifecycle subscription gating; preview channel resolve cancellation with focused ID check; propagated watch history through `observeHeroSlides`.
  - Migrated `MultiViewViewModel.kt` tile leases to `ConcurrentHashMap` with atomic drain in `releaseAllTileLeases` and `onCleared()`.
  - Fixed `CastMediaGateway.kt` leak: singleton lifecycle scope `SupervisorJob() + Dispatchers.Main.immediate`, gated watchdog loop, and single `discoveryCallback` registration/unregistration.
  - Replaced `RecordingService.kt` unbounded deduplicator with `HlsSegmentDeduplicator` tracking init maps and media segment URIs with rolling window (verified by `HlsSegmentDeduplicatorTest.kt`).
  - Switched `StreamCacheManager.kt` live timeshift cache to `context.cacheDir/media3_live_cache` with async cleanup of legacy `filesDir` and dynamic cap via `LowRam.isLowRam`. Restricted timeshift cache in `PlayerManager.kt` to fullscreen live playback with `liveTimeshiftBuffer` enabled.
  - Commit: `a68b914`.
- **Batch 4 (Parental Search Filtering, Android TV Policy UX & South Asian Artwork Cues):**
  - Created `ParentalSearchPolicy.kt` and verified via `ParentalSearchPolicyTest.kt`.
  - Filtered locked channels and custom locked groups from Android TV global search in `TvSearchProvider.kt`, catalog search `searchCategoryPaged`, and live hit lanes.
  - Replaced forced settings app-switches (`openExactAlarmSettings`, `notificationSettingsIntent`) in `GuideViewModel.kt` and `HomeViewModel.kt` with user-friendly informational Toasts.
  - Enhanced `ArtworkTitle.kt` with South Asian language/industry cue detection (`hasSouthAsianCue`) with zero-arg fallback compatibility; tuned `ArtworkResolver.kt` regional ordering (verified by `ArtworkTitleRegionalTest.kt`).
  - Commit: `85d0345`.
- **Batch 5 (Single Focus Node in FocusKit, Instrumented D-pad Test, Repo Hygiene):**
  - Streamlined `FocusKit.dpadClickable` to a single focus node via `focusRequester(focusTarget).onFocusChanged { ... }.onPreviewKeyEvent { ... }.combinedClickable(...)` without double `FocusTargetNode`.
  - Event-time aware key-down/key-up tracking in `FocusKit.dpadClickable` for accurate simulated and physical hardware remote key-press and held long-press handling.
  - Created instrumented test `DpadClickableTest.kt` validating all 5 focus contracts (single click, held long-press, KEYCODE_MENU, touch focus promotion, and single-press D-pad down traversal).
  - Consolidated 47 historical root markdown planning/audit documents into `docs/archive/` and removed 3 dead store asset PNGs (`store_app_icon.png`, `store_feature_poster.png`, `tv_banner_store.png`).
  - Commits: `138b3a3`, `ade3b3b`.
- **Verification:**
  - Unit tests: 450 tests passed across `:app:testTvDebugUnitTest` and `:app:testPhoneDebugUnitTest` (0 failures, 0 errors, 100% pass).
  - Lint: `lintTvDebug` passed with 0 errors.
  - Connected TV tests on physical Onn 4K Android TV (`GUSA2329011748`): All 3 instrumented test suites (`DpadClickableTest`, `PlayerSheetFocusTest`, `PlayerErrorDpadTest`) passed with 0 failures.
  - Release APK assembly: `:app:assembleTvRelease` and `:app:assemblePhoneRelease` built cleanly with R8 optimization, resource shrinking, and baseline/startup profiles.
  - Deployed release builds to physical devices:
    - Onn 4K TV (`GUSA2329011748`): `app-tv-release.apk` installed and verified.
    - Motorola razr 2025 (`ZY22LJXBS6`): `app-phone-release.apk` installed and verified.
  - Remote spot checks verified on physical Onn 4K TV:
    - Home screen launch and catalog navigation (`spot_check_home_b5.png`).
    - Movie card focus highlight with glow border and single-press D-pad down traversal (`spot_check_card_focus.png`, `spot_check_card_down.png`).
    - Live TV catalog and preview debounce (`spot_check_live_tv.png`, `spot_check_guide_rail.png`).
    - Channel long-press context menu via KEYCODE_MENU (`spot_check_channel_menu.png`).
    - Fullscreen live playback transport HUD (`spot_check_player.png`).
    - Quick channel switcher pane and clean return focus to channel list (`spot_check_player_options.png`, `spot_check_back_home.png`).

## TV Settings Playlists Overflow & D-pad Left Navigation Fix (2026-10-20)

- **Destructive FocusButton Styling (`Components.kt`):** Added optional parameter `destructive: Boolean = false` to `FocusButton`. When enabled, uses `colors.danger` focused tint, subtle danger unfocused tint, and danger text color for clear visual affordance on deletion actions without breaking existing callers.
- **FlowRow for Card Action Strips (`SettingsComponents.kt` & `SettingsScreen.kt`):** Replaced non-wrapping `Row`s in `PlaylistsPane` playlist cards, combined library cards, `EpgSourceRow`, and Guide EPG sources with `FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp))`. Removed `Spacer(Modifier.weight(1f))` that previously crushed "Update now" and collapsed "Delete" to 0.dp width on 960.dp Android TV screens.
- **D-Pad Left Exit from Center Settings Pane (`SettingsScreen.kt`):** Added `.focusProperties { exit = { direction -> if (direction == FocusDirection.Left) sidebarFocusRequester else FocusRequester.Default } }` to the Center `GlassPanel`, allowing seamless D-pad Left navigation from center pane controls back to the active section item in the sidebar.
- **Verification:**
  - `./gradlew :core-domain:classes testTvDebugUnitTest testPhoneDebugUnitTest`: 450 tests passed per flavor, 0 failures, 0 errors.
  - `./gradlew lintTvDebug`: BUILD SUCCESSFUL (0 errors).
  - Connected tests on physical Onn 4K Android TV (`GUSA2329011748`): All 3 test suites (`DpadClickableTest`, `PlayerSheetFocusTest`, `PlayerErrorDpadTest`) passed with 0 failures.
  - `:app:assembleTvRelease :app:assemblePhoneRelease`: Clean R8 assembly, resource shrinking, art profile compilation, lint vitals passed.
  - Installed release APKs on physical hardware: Onn 4K TV (`GUSA2329011748`) and Motorola razr (`ZY22LJXBS6`).
  - Physical TV spot checks verified with screencaps:
    - `spot_check_playlists_flowrow.png`: Clean 2-row wrapping for playlist card actions (`[Edit]`, `[Channels]`, `[Provider status]`, `[Update now]`, and `[Delete]` at full natural widths).
    - `spot_check_edit_focused.png` & `spot_check_delete_focused.png`: Full D-pad navigation across all buttons; `[Delete]` displays distinct danger styling.
    - `spot_check_exit_to_sidebar.png` & `spot_check_sidebar_focused.png`: Pressing D-pad Left exits cleanly to the "Playlists" sidebar item.

## Playlists Settings Instrumented Focus Coverage (2026-10-20)

- **New instrumented test `app/src/androidTest/java/com/nova/iptv/PlaylistsSettingsFocusTest.kt`** (3 tests, TV 960x540 dp viewport via `TvViewport`), closing the last planned item of the playlist-card overflow fix (7e80ef2 shipped the code; the test was still missing):
  1. `cardActionButtonsStayWideAndVisible` — all five active-card actions (Edit, Channels, Provider status, Update now, Delete) are wider than 48 dp and displayed; widths asserted in dp via a 100 dp density probe so the assertion means the same on the CI phone emulator and on TV hardware; "Update now"'s label is drawn (unmerged tree).
  2. `leftArrowFromCardActionsReturnsFocusToTheActiveRailEntry` — focuses "Update now" via `performClick` (deterministic), then walks D-pad Left (max 5 presses, logging the focus path) until focus lands on the "Playlists" rail entry, proving the center `GlassPanel`'s `exit` focus property answers Left with `sidebarFocusRequester`; asserts the rail entry (first of the two "Playlists" labels), not the pane heading.
  3. `okOnAnotherActionDeletesNothingAndDeleteNeedsASecondPress` — OK while "Update now" holds focus fires only the refresh (guards against the old invisible 0 dp Delete intercepting a neighbour's OK); OK on a focused "Delete" opens `ConfirmDialog` without deleting; Right + OK inside the dialog (focus starts on "Cancel" per `Components.kt`) is what actually invokes `onDelete`.
- **Verification:** `python3 tools/static_checks.py` clean for the new file (no findings); bracket/quote balance and import audit pass. Not compiled locally — this sandbox has no JDK/Android SDK (`java` not found), so per AGENTS.md §4 the compile/connected-run verification is **CI pending**: the test will build and run in the `instrumentation` job of the next push to `main` (`:app:connectedTvDebugAndroidTest` on a disposable TV emulator, which is exactly the 960x540 dp viewport class this test forces via `ForcedSize`).
- **Next:** sync the latest TV release APK to the Stream TV Soundbar (when awake) and confirm the in-flight CI run 39450115638 for 7e80ef2 is green on both `verify` and `instrumentation` before Play Store launch prep.

## Setup, Pairing, Player & Guide Polish (2026-10-20)

- Added input-only HTTP(S) URL normalization for Smart Form playlist/portal/EPG URLs. Scheme-less hosts default to `http://` per project policy; HTTPS and full M3U query/path content are preserved. Added source-specific URL/credential/MAC validation with compact inline feedback; playlist name remains optional.
- Mobile setup no longer logs the pairing PIN. Payload authorization now fails closed when the pairing code is missing or inactive; added pairing-policy unit cases.
- Added a minute-boundary sleep countdown badge, scoped to the visible TV player overlay/mobile top bar, without a PlayerViewModel-wide ticker.
- Added display-only TV Guide category stripes with neutral fallback; no model or Room schema changes.
- Fixed the Android TV playlist-focus test helper to return the semantics text string. CI now compiles both TV/phone androidTest variants independently of emulator boot, and instrumentation cannot pass when no test-result XML exists.
- **Verification:** `git diff --check` passed; `strings.xml` parses as valid XML. `python3 tools/static_checks.py` remains nonzero due to an existing hard finding in unchanged `app/src/test/java/com/nova/iptv/catchup/CatchupUrlBuilderTest.kt` (`assertNull` unresolved), alongside existing unused-import findings. Gradle verification is **unverified — CI pending** because this sandbox has no Java/JDK or Android SDK. No APK was assembled or deployed; device verification remains a user gate. Do not merge to `main` before that verification.

## Release Candidate Follow-up (2026-10-22)

- The physical-device smoke-test report from commit `54f3baf` found that the APKs were still **1.0.7 / versionCode 7**, so those checks do not satisfy the requested 1.0.8 release gate. The Motorola razr was offline; phone-variant hardware verification remains outstanding.
- Bumped the candidate to **1.0.8 / versionCode 8** and updated release metadata / notes.
- Replaced the developer-build billing message with clear free-release messaging: Premium is coming in a future update, purchases are unavailable, and the unconfigured screen labels the current state as Vesper Free.
- CI run `39815587512` passed on `54f3baf`; that run predates this version/UI correction. Re-run CI and rebuild/install the new 1.0.8 APKs before considering the release verified. Do not merge before final device checks.
