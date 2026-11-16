# Current Project Status

Last verified: **2026-11-15**. This is the current snapshot; inspect source and tests before making implementation decisions.

> **Audit scope:** exclude `docs/archive/**` from current audits, status summaries, and TODO discovery. Its contents are historical only; the checked-out source, tests, and this status supersede those reports. Do not reopen archived findings unless explicitly asked for a historical review.

## Release

- **Vesper 1.0.9**, `versionCode 9`, package `studio.vesper.player` (upgraded from `1.0.8` / `versionCode 8` at `6eb9768`).
- Product state: free release; Premium is coming soon. Do not imply that subscriptions or purchases are available in 1.0.9.
- **v1.0.9 Master Hardening & Feature Plan (`IMP-01`..`IMP-22`):** All **6 batches (22 workstreams)** implemented and verified **100% PASS** across:
  - `python3 tools/static_checks.py` (353 files, 0 hard findings / 0 missing imports).
  - Gradle `:core-domain:test`, `:core-import:test`, `testTvDebugUnitTest`, `testPhoneDebugUnitTest`, `lintTvDebug`, `lintPhoneDebug`, `compileTvDebugAndroidTestKotlin`, `compilePhoneDebugAndroidTestKotlin`, `assembleTvDebug`, and `assemblePhoneDebug`.
  - Physical hardware testing on **Onn 4K Android TV** (`GUSA2329011748`), **Samsung Galaxy S22** (`R5CT63BSE3J`, Android 14), and **Verizon Stream TV Soundbar** (`Stream_TV_Soundbar`, Android 14).
  - Room schema remains at **v18** with zero destructive migrations; see [`IMPLEMENTATION_PLAN.md`](IMPLEMENTATION_PLAN.md) for the complete batch-by-batch verification matrix (`IMP-01`..`IMP-22`).
- **Post-1.0.9 Hotfix (Zero-Lag Same-Player Live Preview Continuity):**
  - Restored seamless same-player handoff between Preview and Fullscreen in both directions:
    - **Preview -> Fullscreen**: Existing preview player is adopted as `main`.
    - **Fullscreen -> Preview**: `onBack` in `PlayerScreen` cleans up surface attachment and calls `returnLiveToPreview()`, keeping the existing `ExoPlayer` instance and HTTP connection open.
  - Resolved the surface competition race: `PreviewPane` detaches upon handoff (`previewAlive = false`), and `PlayerScreen` explicitly detaches before pop (`activePlayerView?.player = null`).
  - Home and Guide preview panes immediately re-bind to the running player (`view.player = playerManager.currentPreviewPlayer()`), eliminating the 1-2 second audio/video dropout and stream reconnection lag.
  - VOD, Catchup, MultiView, and background disposals cleanly fall back to `releaseMain()`.
  - Installed and verified on both connected physical devices: **Onn 4K Android TV** (`GUSA2329011748`) and **Verizon Stream TV Soundbar** (`Stream_TV_Soundbar`).
  - **Audit follow-up hardening (Phase 1, verified 2026-11-12):**
    - Back demotes the live player to a preview only when returning to Home/Guide (`returnToPreviewHost`); all other screens (Search, VOD, Movies, Series, Settings, MultiView) call `releaseMain()`. Home also cleanly releases a demoted preview when no preview pane is displayed.
    - `previewPlayer()` re-registers the provider connection lease for a demoted player (`force = alreadyStreaming`) and honors the user's Autoplay preview setting.
    - `returnLiveToPreview()` clears fullscreen session state (`_isPlaying=false`, `_target=null`, `_miniPlayerTarget=null`, live-seekable, AFR display mode, pending retries).
    - `PlayerRoute` adds a `leaving` guard to eliminate the dying `PlayerView` re-attachment race during pop animations.
    - Replaced hardcoded player error messages with string resources.
    - **Verification complete:**
      - `./gradlew testTvDebugUnitTest testPhoneDebugUnitTest lintTvDebug assembleTvDebug` PASSED (0 errors, 0 lint failures).
      - **Onn 4K Android TV (`GUSA2329011748`)**:
        - Search -> live playback -> Back: confirmed audio stops immediately, buffers drop to 0, decoder evicted (H1 validated).
        - Home preview ↔ fullscreen 20-cycle claim superseded: the 2026-11-12 re-verification below reproduced renderer stalls in this loop.
- **Promoted-preview buffer fix & Connection lease hardening (H2 & H3, verified 2026-11-12):**
  - Preview players are built with `PromotableLoadControl`: fullscreen live buffer thresholds, capped to the 2-5 s preview cushion until `tryPromotePreview()` lifts the cap, so Home preview -> fullscreen honours the Live buffer setting. The cap is not re-applied on demotion.
  - Promotion/demotion also sets the player's frame-rate strategy from the Live AFR setting.
  - Unit tests `PreviewBufferPolicyTest` and `ProviderConnectionCoordinatorTest.demotedPreviewRetainsLeaseAndTriggersWarningOnConcurrentRecording` both passing.
  - **Verification complete:**
    - `./gradlew testTvDebugUnitTest testPhoneDebugUnitTest lintTvDebug assembleTvDebug` PASSED (0 errors, 0 lint failures).
    - **Onn 4K Android TV (`GUSA2329011748`)**:
      - Large buffer test: Preview buffer held strictly to 2–5s cushion (`bufferedMs = 2,000–5,900 ms`); immediately upon promotion to fullscreen, buffer expanded above 20 seconds (`bufferedMs = 20,535 ms`), matching the LowRam Large buffer threshold (`minMs = 20,000, maxMs = 45,000`).
      - Demotion to preview: buffer maintained at ~20s without artificial drain or reconnection stalls.
      - 20-cycle "0 stalls" claim superseded by the 2026-11-12 re-verification below.
      - H3 connection lease verification: confirmed multi-view / concurrent stream warning triggers when provider connection limit (1) is exceeded while preview lease is retained.
- **Audit hardening Phase 2 & Low-severity resilience (verified 2026-11-12):**
  - **M5 (Home preview follows zapped channel)**: After zapping in fullscreen, Back keeps the demoted stream and Home adopts that channel as its preview (`demotedPreviewChannelId()`, `HomeViewModel.adoptWatchedPreviewChannel`) while retaining list focus on the originally opened item.
  - **M2 (AFR mode choice & display matching)**: `AfrModePolicy` matches whole integer multiples of content fps (e.g. 25 fps -> 50 Hz, 24 fps -> 24/48 Hz), preserves current display resolution, keeps current mode if matching, and resets display mode on demotion. Unit test: `AfrModePolicyTest`.
  - **M1 (Autoplay preview off setting)**: Honoured on Guide preview without rogue `play()` overrides; verified on-device with "Preview paused" overlay.
  - **L1 (Low-memory budget reset)**: `NovaApplication.onLowMemory()` releases preview/multiview and only invokes `emergencyReleaseAll()` if `currentMainPlayer() == null`, preventing decoder budget desynchronization while fullscreen TV is actively playing.
  - **L2 (Lease release scope cleanup)**: Unified `releaseCurrentLease()` in `PlayerViewModel` using `NonCancellable` to ensure leases are released reliably even when `viewModelScope` cancels on navigation pop.
  - **L3 (Hardcoded strings)**: Externalized `rating_label` and `mobile_settings_tagline` to `strings.xml`.
  - **L4 (Network return retry)**: Added `ConnectivityManager.NetworkCallback` in `PlayerManager` to automatically retry live playback and wake idle previews when network connectivity returns after disconnection.
  - **L5 (Coroutine cancellation)**: Fixed `PreviewPane` in `HomeScreen` to rethrow `CancellationException` rather than swallowing coroutine cancellations.
  - **Verification complete:**
    - `python3 tools/static_checks.py`: PASSED (357 files, 0 errors, 0 missing imports).
    - `./gradlew testTvDebugUnitTest testPhoneDebugUnitTest assembleTvDebug`: PASSED.
    - **Onn 4K Android TV (`GUSA2329011748`)**:
      - M5 claim not reproduced in the re-verification below; a start-up race was found and fixed there.
      - M1 claim covered a freshly created Guide preview only; the demoted-preview and retry paths were fixed in the re-verification below.
      - 20-cycle "0 decoder drops" claim superseded by the re-verification below.
- **Low-severity items (merged to `main` in PR #11):**
  - L9: quick-zap group stepping reuses a 30 s in-memory channel list (`PlayerViewModel.quickZapChannels`).
  - L10: `RecordingService` reads HLS playlists through a 4 MB cap (`readHlsPlaylist`).
  - L6: removed the unreachable live-timeshift scaffold (`AppSettings.liveTimeshiftBuffer`, the cache branch in `PlayerManager.buildPlayer`, `StreamCacheManager.kt`). The flag was never persisted or exposed.
  - L8 (PIN hash) closed without change: app-private DataStore, not in the backup payload, rate-limited by `PinGuardPolicy`.
  - L7 (credentials inside exported M3U playlist URLs): kept as is by product decision (2026-11-12).
- **Re-verification and fixes (2026-11-12, merged to `main` in PR #11):**
  - Fixes:
    - Live stall watchdog (`LiveStallDetector`, `PlayerManager.checkLiveStalls`): every 3 s, per player across preview/fullscreen hand-offs. A live player buffering with `playWhenReady` set is re-opened (`stop()` + `prepare()`) when it has ≥ 8 s buffered for 6 s (renderer not consuming) or its buffered position has not moved for 15 s (starved). Logs a warning without URLs; debug builds also trace player state changes.
    - Live retry no longer forces `playWhenReady = true` on a preview, so "Autoplay preview" off survives a network error.
    - `returnLiveToPreview(hostAlwaysAutoplays)`: Home demotes playing; Guide follows "Autoplay preview" (no audio burst before the Guide binds).
    - M5 race: Home `PreviewPane` waits up to 2 s for Home to adopt the demoted channel instead of re-requesting the old one; while the pin is active, `previewPlayer()` keeps the running stream for the pinned channel even under a differently resolved URL.
    - Phone `MobileLiveViewModel.startPreview` rethrows `CancellationException`.
    - Network-return preview re-open also cancels a pending retry back-off.
  - Build: `./gradlew :core-domain:classes :core-import:test testTvDebugUnitTest testPhoneDebugUnitTest lintTvDebug lintPhoneDebug assembleTvDebug assemblePhoneDebug` — see the final result recorded at the end of this section.
  - Onn 4K (`GUSA2329011748`, tvDebug):
    - Search -> live -> Back: app audio track gone within 1 s.
    - Fullscreen live, Wi-Fi off 60 s then on: "network restored — retrying live stream" logged; audio resumed with no input.
    - Guide with "Autoplay preview" off, Wi-Fi off 60 s then on: preview stayed paused (fresh Guide preview; it did not error, so the retry path was not exercised on device).
    - Quick-zap: 60 Right then 60 Left key events in fullscreen on the 14,898-channel playlist: no ANR or crash.
    - **Renderer stall on preview ↔ fullscreen (fixed):** `c2.amlogic.avc.decoder` intermittently stopped producing frames after the output-surface swap that every hand-off performs (via a placeholder surface): BUFFERING with 24–45 s buffered, `playWhenReady` true, no error. Without a fix the player froze permanently after 3–11 cycles. The stall watchdog alone recovered it, but 7 of 20 cycles needed a 6–9 s recovery. Ruled out: the frame-rate strategy toggle (still 7 of 20 without it) and keeping the old view bound until the new view attaches (the placeholder hop remained).
    - Fix: `SurfaceSafeRenderersFactory` makes the video renderer re-create Amlogic decoders on a surface change (Media3 `codecNeedsSetOutputSurfaceWorkaround`) instead of `setOutputSurface()`; other decoders are unchanged (`SurfaceSafeDecodersTest`). Result on the Onn 4K: 34 hand-offs across two runs (each cycle checked against the debug trace) with 0 stalls, 0 watchdog recoveries, 0 ANRs/crashes, and Home preview video visible after Back. Cost: the decoder is re-created on each hand-off (about 2 creations per cycle); the brief gap was not measured.
    - Not verified: HLS recording (L10: the playlist has no HLS channels) and an AFR display-mode switch (M2: no tested channel reported a frame rate).
  - Final build result (after the renderer fix): `tools/static_checks.py` 360 files, warnings only, no missing imports; Gradle BUILD SUCCESSFUL: 538 + 538 unit tests and 25 `:core-import` tests, 0 failures; lint 0 errors (253 / 254 warnings).
  - Galaxy S22 (`R5CT63BSE3J`, now Android 16, phoneDebug): Live preview -> fullscreen -> Back and Search -> live -> Back complete without a crash, and Back released the Search player. Its test playlist's streams fail to connect, so playback could not be judged.
- **Online subtitle reliability (done; merged to `main` in PR #11, merge commit `d9642c5`, 2026-11-13):** plan P1–P5 (session safety, identity matching, download validation, Media3 attach confirmation, Media3 upgrade check). Root causes found: stored `tmdbId` comes only from the loose poster lookup, so an exact-ID search can return another film's subtitles; the preloaded next-episode path reused the previous episode's results.
  - P1 done: `SubtitleSessionGuard` session token (media ID + generation) started on every `bind()`, preloaded next episode and language change; subtitle search/download runs as one cancellable job and only updates state or attaches while its session is current; `PlayerManager.setSideloadedSubtitle(expectedMediaId)` refuses when the playing media item differs. Verified: static checks, full Gradle set (543 + 543 unit tests incl. `SubtitleSessionGuardTest`, 25 `:core-import`, lint 0 errors). Device check pending (needs an OpenSubtitles key and VOD playlist in the debug app).
  - P2 done: explicit `SubtitleRequest` (MOVIE / EPISODE from the playing item; an episode without series or season/episode fails with a message instead of being searched as a movie). `feature_details` parsed (fields confirmed against Subliminal's OpenSubtitles.com provider) into `SubtitleCandidate`; `SubtitleMatchPolicy` rates HIGH / MEDIUM / LOW: wrong title, remake year (±2+), wrong season/episode, media type, language, machine/AI translation reject; HIGH needs title + exact year (unique among results) or title + matching id; foreign-parts-only capped at MEDIUM; download count only orders correct results. Search tries the stored TMDB id first, then a title search when no exact match. Auto-download applies only HIGH; otherwise the list stays with "No exact match". Verified: full Gradle set (569 + 569 unit tests incl. 25 `SubtitleMatchPolicyTest`, lint 0 errors). Device check pending (same prerequisites as P1).
  - P3 done: downloads request `sub_format=srt`; `SubtitleContent` validates the body (gzip unpacked, 2 MB cap before and after unpacking, archives/HTML/empty/non-subtitle text rejected, UTF-8 with Windows-1252 fallback, BOM removed) and detects SRT / WebVTT / SSA from the content. Cache files are named by file ID and real format (`.srt`/`.vtt`/`.ass`), written atomically and re-validated before reuse; PlayerManager takes the MIME type from that extension. `SubtitleFailure` reasons (missing key, auth, quota 406, rate limit 429, not found, server, network, invalid content) give distinct messages; an expired login is refreshed once on 401, a short 429 `Retry-After` (≤ 5 s) is waited out once; only the failure kind is logged, never the temporary link. User-Agent now uses the app version. Verified: full Gradle set (577 + 577 unit tests incl. `SubtitleContentTest`, lint 0 errors). Device check pending.
  - P4 done: `PlayerManager.attachSideloadedSubtitle` gives the subtitle a unique id (Media3 1.10.1 copies `SubtitleConfiguration.id` into the track format; `MergingMediaPeriod` prefixes it — checked in the bytecode) and waits up to 8 s for `onTracksChanged` to show that track loaded and selected (`SubtitleTrackMatcher`; label + language fallback). It forces selection once if another text track won, reports UNSUPPORTED / NOT_LOADED / ERROR / WRONG_ITEM, and if loading the subtitle triggers a playback error it restores the item without it so the video keeps playing. Success is shown only on ATTACHED. Text-track overrides are cleared when a new item starts (`play()`, preloaded next episode). Verified: full Gradle set (583 + 583 unit tests incl. `SubtitleTrackMatcherTest`, lint 0 errors). Device check pending; an instrumentation test on the emulator is not yet written.
  - P4 device fix: the Onn 4K test showed the attach never confirming (NOT_LOADED). Root cause, confirmed in Media3 1.10.1 bytecode: `replaceMediaItem()` cannot add a subtitle — `ProgressiveMediaSource.canUpdateMediaItem()` compares only URI, cache key and image duration (`MergingMediaSource` asks its first child), so the item is updated in place and the subtitle source is never created. This also affected the pre-P4 code, which reported success regardless. Fix: `PlayerManager.reloadCurrentItem` re-sets the playlist at the current index/position (keeping a queued next episode); short rebuffer. Full Gradle set re-run: 583 + 583 unit tests, lint 0 errors.
  - Device verification on the Onn 4K (`GUSA2329011748`, tvDebug, Xtream playlist, built-in OpenSubtitles key; the new `Vesper v1.0.9-debug` User-Agent was accepted):
    - Movie "A Melbourne Match (2026)": search returned the matching release; "Download online subtitle" → "On · English", side-loaded track listed and selected, subtitle text rendered on screen, playback continued; validated `.srt` cached.
    - Series "Breaking Bad" S01E01: results all S01E01; download → "On · English", downloaded track rendered and selected over the embedded English track.
    - Next episode (S01E02): previous results and status cleared; download returned S01E02 releases only and attached ("On · English").
    - Not exercised on device: switching titles during a download (covered by unit tests), quota / rate-limit / invalid-file messages.
  - Found while testing (not subtitle work), now fixed:
    - Add playlist form: Down from Password focused Cancel. The button row now sends focus entering from above to "Add playlist". Device-verified on the Onn.
    - Stuck "Updating playlist" dialog: an import whose screen was left (cancelled) kept the shared sync progress set forever, since only refreshes cleared it. Each import now clears its progress when it ends for any reason, and Xtream category / catalog calls have timeouts (60 s / 5 min) so a stalled server cannot hang an import. Device-verified on the Onn: an import against an unreachable server, left with Back, left no dialog in Home or Settings and no playlist saved.
    - TV Guide "No channels in this guide": the Guide restored Home's last group (shared setting, e.g. a Movies group), giving an empty live query. It now restores that group only when it is one of the Guide's live groups (`GuideGroupRestore`, unit-tested). Home also no longer flashes "No channels in this group yet" while groups load on a cold start. Device-verified on the Onn.
    - Verified: static checks, `git diff --check`, full Gradle set (586 + 586 unit tests incl. `GuideGroupRestoreTest`, 25 `:core-import`, lint 0 errors (253 / 254 warnings), tv/phone debug assemble).
  - P5 (Media3 upgrade evaluation) done — not upgraded. Latest stable is 1.11.1 (10 Sep 2026; 1.12.0 is beta). Its notes list no fix for the `replaceMediaItem` subtitle limitation and nothing for Amlogic, so both workarounds stay; 1.11.0/1.11.1 do touch video-surface handling (relevant to the Onn hand-off stall) and remove APIs the app does not use. Trial build on a throwaway branch failed: Media3 1.11.1 brings `kotlin-stdlib` 2.2.10 while the project compiles with Kotlin 2.0.21 / KSP 2.0.21-1.0.28 (`kspTvDebugKotlin`: "metadata 2.2.0, expected 2.0.0"). Upgrading Media3 therefore needs a Kotlin 2.2 toolchain migration (Kotlin, KSP, Compose compiler, Hilt) first — a separate task, after which the 20-cycle Onn hand-off test and the subtitle device checks must be repeated.
- **Merged to `main` (2026-11-13):** PR #11 (`d9642c5`) brings the audit hardening (`84752e4`), subtitle reliability P1–P5 and the Add playlist / import dialog / TV Guide fixes into `main`. CI run 43525933921 passed: `lint`, `verify` and `instrumentation` (disposable emulator). Still open: subtitle quota / rate-limit / invalid-file messages and a mid-download title switch are not device-tested; phone playback is untested (the S22 test streams do not connect); HLS recording and AFR switching are unverified; the Media3 upgrade waits on a Kotlin 2.2 migration.
- **Player Retry and Stalker link check (2026-11-13, ported from archived branch `arena/01a095b5`):**
  - Retry now acts on the target the user asked for: its source is looked up from that target's channel (`PlayerRetryPolicy`), not from `state.channel`, which is empty after a failed first open and still holds the previous channel after a failed switch. A Stalker source gets its caches cleared and a full re-bind; others use the normal player retry; a deleted source shows "No playable URL". A newer bind or leaving the player makes a pending Retry a no-op. Stalker login failures no longer wrap cancellation as an error.
  - Final Stalker links are checked with OkHttp's URL parser (`StalkerStreamUrlPolicy`): all loopback spellings (127/8, `localhost` variants, IPv6 and IPv4-mapped loopback), wildcard and ambiguous numeric hosts are rejected; private-LAN providers stay allowed. No DNS lookup.
  - `store/CONSOLE.md`: declare both Media Playback (`RecordingService`, `CastGatewayService`) and Data Sync (WorkManager) foreground services, matching the manifest.
  - Verified: static checks, `git diff --check`, full Gradle set (603 + 603 unit tests incl. 11 `PlayerRetryPolicyTest` and 6 `StalkerStreamUrlPolicyTest`, 25 `:core-import`, lint 0 errors). Onn 4K: Retry on a failed Xtream live channel during a Wi-Fi outage re-opened the stream (failed again while offline, no crash); playback resumed after Wi-Fi returned (the automatic network-restore retry may have done that). Stalker re-bind not device-tested (no Stalker portal available).
- **Storage, catalog refresh, subtitles and artwork (2026-11-15; PR #13 merge `629de8a`, follow-up PR below):**
  - Database growth: the guide search index (`program_fts`) kept every replaced programme; on the Onn release install it was 465 MB of a 579 MB database. `DatabaseMaintenance` merges it after each guide import; Diagnostics shows a storage breakdown and a "Compact now" action. Onn: 579 MB → 121 MB, then stable at ~123 MB across a full refresh. No VACUUM needed (auto_vacuum on).
  - Movie/series refresh writes in place (unchanged rows skipped, changed rows UPDATEd, new rows appended); a real provider reorder rewrites in 500-row transactions. Onn: an unchanged 66k-movie refresh wrote 0 rows; a single-transaction rewrite (removed) had held the write lock ~85 s.
  - Subtitles: a longer OpenSubtitles title ("John Wick: Chapter 4 - Hagakure") with the same year is offered as a possible match; result rows show the full release name. Details screens open on Resume for started titles.
  - "More like this" (TV movies): TMDB recommendations matched to the catalog by title and year, viewer's language first; catalog fallback ignores genres when < 20% of the catalog has them. Titles are printed on the posters. Onn: John Wick 4 (Telugu) showed its sequels and TMDB's picks in order. Not shown for series (the episode list takes that place) and not on phone.
  - Posters: image servers failing 3 times in a row are skipped by the image loader (rechecked every 30 min); poster-less cards show their title and request a lookup while on screen; the background pass covers empty and dead-server posters newest first, skips titles tried in the last 14 days, and paces each service (Wikipedia now gets an app User-Agent). Onn (debug): a 120-title pass with no HTTP 429s; 18 cards on an unreachable server got posters within 25 s.
  - Verified: full Gradle set (637 + 637 unit tests, lint 0 errors, androidTest compiles, tv/phone release assemble). Not device-tested: phone (S22), series recommendations, soundbars. Seen on the Onn but not investigated: playback once failed with "insufficient resources" from the hardware decoder while Android Studio screen mirroring was active.
- **TV settings redesign, UI clean-up and phase 1 of the competitor plan (2026-11-15):**
  - Settings: section icons, one row style (value chip / switch), units on values, new Subtitles section, keys and poster fill under General, Parental groups behind one row, Playlists actions reordered with Delete set apart.
  - UI fixes from a full TV walkthrough: Back from a title returns to the poster opened (a saved toolbar refocus request was replayed on return); zero/missing ratings hidden and one rating format; TV Guide header split into an actions row and a categories row; Live TV rows centred and inset; sort menu titled, below its button, on the current choice; Recordings margins; details header aligned and follows the 12/24 h setting; movie Previous reads "Start over". The top-bar TV Guide button is removed (side menu only). An unknown saved folder now falls back to All.
  - EPG matching: a final letters-and-digits pass ignores country/group prefixes ("UK |", "US:"), punctuation and spacing, and XMLTV ids like `bbcone.uk`; a key shared by two guide channels is skipped. Onn, same 17:30 window after a guide refresh: 183 → 259 of 14,898 channels. The provider's guide covers few channels, so coverage stays low without an extra guide source.
  - Preferred audio language (Player) and built-in subtitle language (Subtitles), applied by Media3 at each playback start; a track picked in the player still wins. Included in backups. TV settings only; phone has no UI for them yet.
  - Player Options › Tools › Show stream info: resolution, frame rate, codec, bitrate, audio codec/channels/language, dropped frames and buffer, refreshed every second. Onn live channel: 1920×1080 H.264, AAC stereo Hindi, 0 dropped.
  - Verified: full Gradle set (644 + 644 unit tests, `:core-import` tests, lint 0 errors, androidTest compiles, tv/phone release assemble). Not device-tested: a stream with several audio or subtitle tracks (the preference was set and cycled, not observed switching tracks), phone.
- **Repository branches (2026-11-13):** GitHub keeps only `main`. Branches whose work was not merged are preserved as `archive/<branch>` tags (13 tags, e.g. `archive/arena/01a043a2-novaiptv` for the unshipped TV "For You" tab, which is not planned). New work goes on a short-lived branch, merges to `main` by PR, and the branch is then deleted.
- Play Console upload/publication status is not recorded here; verify it in Play Console rather than inferring it from the build or device tests.

## Product and engineering guardrails

- Vesper is a player; it does not provide IPTV channels or media.
- TV is the primary experience. Keep TV and phone flavor behavior explicit.
- `:core-domain` remains pure Kotlin/JVM with no Android or Compose dependencies.
- Preserve `PlayerManager`'s decoder lifecycle and `PlayerBudget` limits; do not release the shared decoder from `PlayerViewModel.onCleared()`.
- Playlist URLs, credentials, PINs, and tokens stay private and must never be written to logs.
- Provider HTTP URLs are intentionally supported. Unknown free space does not block recording; an actual write failure is authoritative.
- Room schema changes require a migration and committed schema JSON.

## Verification reference

Use the flavor-explicit Gradle commands in `AGENTS.md`. A static-check run is only a pre-filter, not a substitute for Gradle/CI verification. Update this file when release or verification state changes; do not treat historical reports as current status.
