# Nova IPTV — Full Project Audit TODO

> **Historical checklist:** this file is no longer a binary statement of current work. Several
> unchecked items were implemented or partially verified on later commits. Use `STATUS.md` and
> `CONSOLIDATED_PROJECT_AUDIT_2026-09-10.md` for current decisions. Keep this file as the detailed
> issue catalogue until its remaining entries are migrated deliberately.

> Status refreshed 2026-09-07. See `AUDIT_RESPONSE_2026-09-07.md` for the
> current-tree comparison and verification evidence. Checked items below are
> implemented; unchecked items still require implementation or field validation.

This is a fresh audit based on a repository-wide review of navigation, data ownership,
playback, recordings, EPG, UI/focus, performance, security, and release configuration.
Items are ordered by risk, not by visual prominence.

## P0 — Correctness and data safety

- [x] Make playlist refresh/save atomic. `PlaylistRepository.saveImported()` now replaces the imported library inside one Room transaction.
- [x] Make playlist deletion complete. `deletePlaylist()` removes playlist-owned catalog, EPG, overrides, history, episodes, and recording rows inside one transaction.
- [x] Handle empty provider responses safely. Successful Xtream Movies/Series responses are authoritative even when empty; a failed endpoint retains the last-known-good VOD catalog. A wholly empty import is rejected as unusable rather than destroying the entire local library.
- [x] Reconcile stale episodes during refresh. Removed series lose their episode rows, and a successful series-detail response now replaces its episode snapshot exactly (including empty) while preserving local playback progress.
- [x] Add recording recovery on process/device restart. `RecordingReconcileWorker` runs at startup and after reboot/package replacement; a process-local owner registry plus persisted schema-v14 heartbeat prevents it from finalizing a live writer.
- [x] Protect Stop/Cancel races. Active-only progress and terminal SQL transitions prevent late callbacks from reviving or recreating rows; Cancel wins and discards output, while Stop flushes and validates the partial file before completion. Only unowned recordings with a stale heartbeat are finalized by startup reconciliation.
- [x] Validate completed recordings before Play. Missing, inaccessible, and zero-byte outputs are quarantined instead of opening the player; removable storage can be reconnected and checked again, or the entry can be deleted.

## P1 — Search, catalog, and EPG architecture

- [x] Retain Room 2 FTS4 deliberately and optimize it. Room-managed FTS5 requires the breaking Room 3/SQLiteDriver migration; schema v13 instead adds Unicode tokenization, 2/3/4-character prefix indexes, a safe query builder, a full index rebuild, and migration coverage.
- [x] Replace the hot provider-catalog `LIKE '%query%'` paging filters with indexed FTS prefix lookups for Live TV and VOD. Locally overridden channel names/groups retain substring matching against the much smaller overrides table. Low-RAM field benchmarking remains tracked under Performance and resilience.
- [x] Remove or repurpose `HomeViewModel.contentFlow`, which was permanently empty while the UI used separate Paging flows. Paging is now the sole catalog source.
- [ ] Verify Paging invalidation after playlist sync, delete, favorite/hide, watchlist, and sort changes. Ensure visible focus is retained when a page is invalidated.
- [ ] Fix catalog ordering rules to preserve provider/category order by default, with explicit alphabetical/year/provider options. Add tests for M3U order and Xtream category order.
- [ ] Normalize genre/category data. `genresCsv` is grouped as a whole string, so multi-genre items can become one combined folder; split normalized genre rows or document the intended behavior.
- [ ] Make EPG source ownership explicit per playlist. Test deleting/replacing a playlist, two sources with overlapping channels, source failure, stale future-program pruning, and manual channel mapping.
- [x] Remove `runBlocking` from EPG parser callbacks. No production `runBlocking` call remains.
- [ ] Add EPG sync cancellation and progress phases for download, parse, match, write, and completion, including a visible error that preserves the last good cache.

## P1 — Navigation, focus, and feature links

- [ ] Build a route inventory test. Confirm every `Routes` destination has a reachable entry point and a valid Back path; remove or wire dead standalone Movies/Series routes if Home is now the sole browser.
- [ ] Verify startup modes HOME, FAVORITES, GUIDE, and LAST_CHANNEL after returning from Player, Detail, Recordings, Settings, Multi-view, and Add Playlist. Startup mode must not overwrite the last browsed group/focus.
- [ ] Verify Back hierarchy for search, sort popup, dialogs, detail, player controls, EPG assignment, PIN, recording confirmation, and exit confirmation. Each overlay must consume Back before navigation does.
- [ ] Verify focus restoration after Paging invalidation and after returning from movie, series episode, live channel, recording, Multi-view, and settings. Restore the exact item ID where possible, not only an index.
- [ ] Test long-press and held D-pad input at multiple repeat rates. Confirm no skipped focus, duplicate activation, crash, or content-loading work on the key-repeat path.
- [ ] Verify LEFT/RIGHT boundary behavior in all three browsers and in top search/sort controls. No hidden panel or toolbar control should become unreachable.
- [ ] Verify global GUIDE/SEARCH/MENU key shortcuts do not steal keys from text fields, player controls, dialogs, or Multi-view.
- [ ] Verify player-to-preview handoff: returning from fullscreen live playback restores the same preview/channel and does not create a blank preview or restart unexpectedly.
- [ ] Verify series detail always chooses the first playable episode when Play is pressed, while preserving selected-season/episode focus on Back.

## P1 — Playback and recording UX

- [ ] Test local recording playback for file URI, content URI, partial TS, completed TS, inaccessible file, and deletion while not playing.
- [ ] Test Player controls at slow and fast OK presses, hold OK, transport seek, Back, Up/Down channel zap, subtitles, audio, video quality, next episode, and error recovery.
- [ ] Ensure player control focus remains on the chosen action after one activation; prevent accidental reset-to-start or double Back behavior.
- [x] Add explicit stream retry/backoff and a user-visible retry action for transient provider errors. Initial, direct-stream, HLS-playlist, segment, empty, and stalled-window failures now share a six-step 1/2/4/8/15/30-second backoff. Permanent HTTP, storage, cancellation, and lifecycle failures never retry; the existing Retry action remains available while the programme window is open.
  Active recordings also publish one interruption notification on default-network loss or retry entry, replace it with a short resumed notice only after bytes flow again, and clear it on Stop/Cancel/completion.
- [ ] Verify SurfaceView/fullscreen/PiP lifecycle and release of preview/multiview decoders across rotation, Back, app background, and process recreation.
- [ ] Verify simultaneous recording from EPG and Player shows one shared state, prevents duplicates, and keeps recording when navigating away.
- [x] Add storage quota handling during recording and a clear notification when disk space, permission, or provider read failure ends a recording. Scheduling and runtime writes preserve a 128 MiB reserve where capacity is measurable; stable failure codes drive a separate Recording alert, and readable non-empty partial output can be played.
- [x] Decide and test retention policy for partial recordings, watched recordings, failed recordings, and recordings whose source file was externally removed. Nothing is age-pruned or silently deleted. The opt-in playback rule deletes only a valid completed recording after natural end in Vesper; partial, failed, and missing/disconnected entries require explicit deletion.

## P1 — Security and privacy

- [x] Disable or redact OkHttp request logging. The request logging interceptor was removed from production code in all variants.
- [x] Audit all error/snackbar strings so URLs, usernames, passwords, tokens, and raw provider responses are never shown to users or diagnostics. Import, provider-status, artwork, and playback failures now use a fixed safe vocabulary; source lists show host-only labels; provider account text is allow-listed; and the debug Timber tree redacts URLs and credential-like fields before Logcat output.
- [ ] Verify password vault migration/fallback behavior and backup export: credentials must never be exported in plaintext unless explicitly chosen by the user.
- [ ] Review cleartext traffic policy and per-playlist exceptions; allow HTTP IPTV streams only where required and show the security tradeoff.
- [ ] Test exported activities/services, notification intents, file URIs, and provider headers for unintended exposure to other apps.

## P2 — UI quality and accessibility

- [ ] Replace remaining hardcoded user-facing strings with resources, including diagnostics, player labels, preview labels, fallback descriptions, and sort labels.
- [ ] Audit all icons and controls for meaningful content descriptions, minimum TV focus target size, visible focused state, and contrast in every accent theme.
- [ ] Verify poster/channel image placeholders, failed-image fallback, aspect ratio, target-size downsampling, and memory release while scrolling 10k items.
- [ ] Verify mobile Add Playlist layout without auto-opening the keyboard, with scroll-to-focused-field and preserved invalid input after every failure path.
- [ ] Verify landscape TV, phone-sized layout, large font scale, RTL text, long provider names, Unicode/emoji titles, and malformed metadata.
- [ ] Review top toolbar alignment across Live, Movies, Series, Search, and Multi-view; controls must share one focus row and consistent Back behavior.
- [ ] Add empty/loading/error states for every browser, EPG, search, recordings, favorites, watchlist, and Multi-view path.

## P2 — Playlist onboarding and source management

- [ ] Design a Vesper-native "Add source" hub that can route to M3U file/URL, Xtream Codes,
  single-stream URL, and local-media import. Evaluate Stalker/MAG Portal and 1-Stream Panel only
  after compatibility, security, maintenance cost, and provider terms are researched.
- [ ] Improve multi-playlist management: clearly list every source, show its type and last-update
  state, and support enable/disable, refresh, edit, reorder, replace, and delete with TV-safe focus.
- [ ] Add **Playlist Merge** as a virtual combined library. Let the user select two or more source
  playlists, browse their Live/Movies/Series together, filter by source, and keep the underlying
  playlists independent so refresh or deletion remains safe.
- [ ] Define merge identity and conflict rules before implementation: duplicate channels/VOD,
  same-name groups, channel numbering, EPG ownership, favorites/history, parental locks, recording
  source selection, provider credentials, and deterministic ordering must never be guessed silently.
- [ ] Let M3U setup explicitly choose local file or URL, name the source, validate it before save,
  and preserve entered values when import fails.
- [ ] Design mobile-assisted TV setup using a QR code or short pairing code. Prefer local-network
  transfer with an expiring one-time token, explicit confirmation on the TV, encrypted transport,
  rate limiting, and no credential retention by a Vesper cloud service.
- [ ] Add threat-model and usability tests for pairing expiry, replay, wrong-device confirmation,
  hostile LAN clients, interrupted transfer, screen-reader labels, and remote-only fallback.
- [ ] Create an original Vesper layout and wording; the supplied IPTV Smarters screenshots are
  functional references only and must not be copied visually or use their branding/assets.

## P2 — Performance and resilience

- [ ] Benchmark cold start, first library render, group changes, poster focus changes, search typing, EPG refresh, and player launch on a 1.5 GB Android TV device.
- [ ] Capture Compose recompositions and frame timing while holding D-pad keys; verify stable keys, content types, immutable UI models, and no per-item expensive metadata work.
- [ ] Confirm Coil requests use target-size decoding, bounded disk/memory caches, cancellation on disposal, and no full-resolution decode for small channel logos.
- [ ] Add OkHttp connection-pool/DNS/response-size limits where safe; verify long recordings do not exhaust sockets or memory.
- [ ] Test database size and query plans at 10k/50k/100k channels and VOD items; add missing composite indexes based on measured plans.
- [ ] Verify background playlist/EPG workers obey network constraints, backoff, cancellation, and do not run duplicate syncs after reboot.
- [ ] Run macrobenchmark/baseline-profile generation on the release variant and compare against a clean install, not only an incremental build.

## P2 — Build, release, and test completeness

- [ ] Add unit tests for import error mapping, duplicate playlist detection, order preservation, empty responses, credential retention, recording state transitions, URI deletion, and route/player target serialization.
- [ ] Add integration tests with a local fake M3U, Xtream, HLS, MPEG-TS, XMLTV, and failing-provider server; avoid relying only on live providers.
- [ ] Add Room migration tests for every exported schema version, including FTS rebuild and deletion cleanup.
- [ ] Add Compose/UI tests for Back/focus overlay behavior and recording Stop/Cancel actions.
- [ ] Run release `lint`, `test`, `assembleRelease`, R8, baseline profile, and install/launch smoke tests on a clean device.
- [ ] Review dependency versions, licenses, privacy text, notification channels, app icon/banner adaptive assets, version code, and crash reporting policy before release.
- [ ] Update `TEST_TODO.md` with device/build IDs, pass/fail evidence, and known limitations; do not mark a feature complete without a reproducible test result.

## Suggested execution order

1. Data cleanup/atomic sync and recording recovery.
2. Security logging audit.
3. Navigation/focus and player regression suite.
4. Search-index/query performance work.
5. EPG and catalog edge cases.
6. UI/accessibility polish.
7. Release verification and final manual QA.
