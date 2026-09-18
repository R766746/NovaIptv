# Audit — Implementation Review of `a995e96`

Scope: the five implementations claimed in commit `a995e96` ("Fix ExoPlayer hot-swap crashes
and wire Audio/Subtitle Sync UI"). Reviewed against source, not against the change summary.
No application source was modified by this audit.

Verification actually run on `a995e96`:

```
./gradlew :app:assembleDebug testDebugUnitTest lintDebug --no-parallel --stacktrace
```

| Gate | Result |
|---|---|
| `:app:assembleDebug` | passed |
| `:app:testDebugUnitTest` | **308 tests / 72 suites, 0 failures, 0 errors** (sequential rerun) |
| `:app:lintDebug` | **FAILED — 42 errors, 342 warnings** (sequential rerun) |

---

## Verdict

Two confirmed blockers/stop-ship findings (lint and exposed credentials), plus several high-severity
functional gaps. The earlier report overstated the Room main-thread failure and the dummy-SRT
parser risk; those findings are corrected below. Items 1 and 4 remain not delivered as broadly
described; the hot-swap root-cause fix itself is valid.

---

## P0-1 (Blocker) — `lintDebug` fails: 42 errors, all from the new Sync* files

`lintDebug` aborts. All 42 errors are `UnsafeOptInUsageError` (`@UnstableApi` opt-in missing),
and all 42 are in files added by this commit:

| File | Lint errors |
|---|---|
| `SyncMediaPeriod.kt` | 12 |
| `SyncMediaSource.kt` | 19 |
| `SyncSampleStream.kt` | 11 |

First failure:

```
SyncMediaPeriod.kt:9: Error: This declaration is opt-in and its usage should be marked with
@androidx.media3.common.util.UnstableApi or @OptIn(markerClass = ...UnstableApi.class)
    val upstream: MediaPeriod,
```

`StreamCacheManager.kt:10` correctly carries `@UnstableApi`; the three `Sync*` classes do not.

CI runs `lintDebug` (`.github/workflows/android-ci.yml`), so this commit cannot pass CI.
`STATUS.md`'s 2026-09-18 entry claims only `:app:assembleDebug`, so the regression was never
gated. Prior entries assert "lintDebug passed with 0 errors", so this is a new regression.

Fix: annotate the three classes with `@UnstableApi` (or `@OptIn(UnstableApi::class)`).

## P0-2 (Blocker) — Password renders in plaintext; the previous round's fix is undone

`AddPlaylistScreen.kt:884`:

```kotlin
Field(stringResource(R.string.field_password), pass) { pass = it }
```

`Field` declares `secret: Boolean = false` (`:1106`) and applies
`PasswordVisualTransformation` only when true (`:1128`). A search across
`ui/playlist/**` finds `secret` **only** at those two sites — no caller ever passes
`secret = true`, so the masking added in the previous fix round is now dead code, and
`SmartForm` is the default add path (`AddMode.SMART`).

Impact: playlist credentials are displayed in cleartext on a TV screen.

Fix: `Field(stringResource(R.string.field_password), pass, secret = true) { pass = it }`.

## P1-1 — **Retracted after re-verification:** no proven Room main-thread failure

The earlier report incorrectly treated `ContentProvider.query()` as an app-main-thread call.
Provider IPC methods are dispatched through the provider Binder transport, so the source review
alone does not establish a Room main-thread violation. The non-suspending `@RawQuery` is still
synchronous and should be bounded/fast, but the previous claim that Room must throw here is not
supported and is removed.

The SQL columns are correct against `ChannelEntity` (`id`, `name`, `groupName`, `logoUrl`,
`hidden` all exist; `hidden = 0` is valid for the stored `Boolean`). A device/provider test is
still warranted for latency and OEM behavior, but this is not a confirmed blocker.

## P1-2 — Search deep-link is not implemented end-to-end

* `searchable.xml` declares no `android:searchSuggestIntentData`; the provider emits only
  `SUGGEST_COLUMN_INTENT_DATA_ID`.
* `MainActivity` handles only `toReminderLaunch()` and `toWatchNextTarget()`
  (`:56-57`, `:81-85`); nothing consumes `ACTION_SEARCH` / `SearchManager.QUERY` or the
  `ACTION_VIEW` suggestion payload.
* The manifest's `action.SEARCH` filter is present, but it is not enough to implement routing.

The exact launcher behavior is platform/search-provider dependent, so the earlier statement
that a missing `VIEW` filter alone makes the suggestion impossible was too strong. The source
still proves that no query or suggestion ID is converted into a navigation target; the claimed
"deep-link directly into IPTV movies, series, and channels" is not implemented end-to-end.

## P1-3 — Search covers channels only

```sql
SELECT id, name, groupName, logoUrl FROM channels WHERE name LIKE ? AND hidden = 0 LIMIT 20
```

`vod` is never queried, so of the claimed "movies, series, and channels" only channels are
searchable. `SUGGEST_COLUMN_RESULT_CARD_IMAGE` is fed `logoUrl`, which can be an empty string —
not a usable image URI for a TV result card.

## P1-4 — Live timeshift/rewind is not delivered by the cache

`CacheDataSource` caches response bytes; it does not alter the timeline's `SeekMap`. Live
seekability is a property of the manifest/timeline, not of caching. `PlayerManager` mirrors
`player.isCurrentMediaItemSeekable` into `_isLiveSeekable`, and `PlayerViewModel` copies that
into `state.seekable`, which gates the seek UI.

For the common IPTV live case (progressive MPEG-TS with unknown duration)
`isCurrentMediaItemSeekable` remains `false`, so pause/rewind/FF stay unavailable — the
headline result is not achieved by this change. Where HLS live *is* seekable, that was already
true before this commit; the cache is not what enables it.

Cost side: `EngineKind.LIVE` now writes the full live bitrate into a 500 MB LRU under
`context.cacheDir` (`StreamCacheManager.kt:19`), for every live stream, with no user opt-out —
continuous flash writes for the whole session. `context.cacheDir` is a directory the system may
clear at will, and `SimpleCache.release()` is never called.

Recommend: default the cache off (or gate behind a setting), relocate to
`context.filesDir` / `getExternalFilesDir`, release it on shutdown, and drop or re-scope the
seek claim for progressive live.

## P1-5 — `state.seekable` can become permanently stale for live channels

`PlayerViewModel.init` collects `playerManager.isLiveSeekable` — a `StateFlow`, which only
re-emits on value *change* — and writes `state.seekable` only while `state.isLive`. `bind()`
independently resets `seekable = !targetIsLive`.

Sequence: a seekable live channel (`_isLiveSeekable = true`) → VOD → back to a seekable live
channel. `_isLiveSeekable` never changes value, so no emission occurs, and `state.seekable`
keeps the `false` written by `bind()` — the timeshift/seek UI stays disabled even though the
stream is seekable.

Fix: seed `seekable` in `bind()` from `playerManager.isLiveSeekable.value` (or use a
`combine` that is recomputed on target change).

## P1-6 — Sync offset is unbounded, never reset, and rewrites audio PTS

`PlayerScreen.kt:1251-1262` adjusts the delay with bare `-= 100L` / `+= 100L`: no clamp, no
reset-to-zero control, and nothing resets the values when the media item changes
(`PlayerManager.kt:90-91` is process-wide mutable state), so an offset set for one channel
carries into the next.

`SyncSampleStream.readData` applies `buffer.timeUs += offset * 1000L` to **audio** buffers as
well. A large positive offset pushes presentation timestamps arbitrarily into the future (sink
waits/stalls, video appears frozen); a large negative offset marks buffers late (dropped audio).
TV remote D-pad auto-repeat makes large values trivially reachable.

Recommend: clamp (e.g. ±5000 ms), reset on target change, and gate the audio-PTS rewrite —
Media3 exposes no supported audio-offset hook, so it needs bounds.

## P2-1 — New hardcoded user-facing strings

Same class of defect fixed in the previous round, reintroduced here:

* `AddPlaylistScreen.kt:871` `"Detected Format: $detectedType"`, `:872` `"Override"`,
  `:891` `"Advanced Settings"`
* `PlayerScreen.kt:1246` `"AUDIO SYNC OFFSET"` / `"SUBTITLE SYNC OFFSET"`, `:1250` `"-100ms"`,
  `:1255` `" ms"`, `:1260` `"+100ms"`

The same commit correctly added `player_submenu_*` strings, so the convention is inconsistent
within one change.

## P2-2 — SmartForm detection heuristics

`AddPlaylistScreen.kt:848-853`. Pasting a `get.php?...` URL normalises correctly
(`XtreamUrls.portalRoot` strips the query and the `/get.php` suffix), but:

* `lowerUrl.contains("1stream")` is a brittle product-name heuristic; the implementation has
  no protocol-level way to distinguish 1Stream from ordinary Xtream-like URLs.
* `mac.isNotEmpty()` participates in detection, so a retained MAC can keep a form classified as
  STALKER after the URL changes. This is most visible when the user uses the Override flow;
  it is not accurate to describe it as a normal 1Stream URL being hijacked before the MAC field
  is available.
* Stalker detection only matches `endsWith("/c/")` or `"/c"`, missing `portal.php` and
  query-bearing portal URLs.
* `get.php?username=..&password=..` is classified XTREAM and still asks for separate
  credentials, although `XtreamUrls.portalRoot` correctly strips the endpoint/query for the
  portal base.

## P2-3 — `dummy.srt` pre-seed side effects

`PlayerManager.kt:953` attaches a subtitle configuration to **every** `MediaItem`, so all
content — including previews, recordings, and local media — is wrapped in a
`MergingMediaSource` and carries an extra `und`/`"None"` text track.

`app/src/main/assets/dummy.srt` is a timing line with no text body. Media3 1.8.1's
`SubripParser` accepts an empty cue body, so the earlier report's claim of a current parser
failure was too strong. The remaining concern is scope: every item, including previews,
recordings, and local media, receives an extra `und`/`"None"` text track and a merging source.
That is a measurable side effect, but not a confirmed playback failure. Pre-seed only where
hot-swap is offered if the extra source/track is not desired.

---

## Verified as correct

* **The stated root cause is accurate.** In Media3 1.8.1,
  `MediaSource.canUpdateMediaItem`, `updateMediaItem`, `isSingleWindow`, and
  `getInitialTimeline` are Java `default` methods (`MediaSource.java:460,475,435,419` from
  `media3-exoplayer-1.8.1-sources.jar`), and `canUpdateMediaItem` defaults to `false`.
  Without the explicit forward, ExoPlayer would see `false` and re-prepare instead of
  hot-swapping. `MediaSource.Factory` (lines 64-85) does **not** declare these, so the
  anonymous factory omitting them is correct.
* **Hot-swap path is sound.** `SyncMediaSource` explicitly forwards
  `canUpdateMediaItem`/`updateMediaItem`; `replaceMediaItem` therefore updates in place
  rather than tearing down.
* **`SyncMediaPeriod` delegation is correct.** It unwraps `SyncSampleStream` before delegating
  to upstream and retains the existing wrapper when upstream returns the same stream — avoiding
  both the ClassCastException and needless re-wrapping.
* **PlayerScreen 13 → 3 submenus**: `player_submenu_playback` / `_picture` / `_tools`
  implemented at `PlayerScreen.kt:1032-1050`.
* **SettingsScreen 10 → 7 sections**: `SettingsSection { PLAYLISTS, APPEARANCE, GUIDE, PLAYER,
  PARENTAL, RECORDINGS, GENERAL }`.
* **JVM tests**: 308 tests / 72 suites, 0 failures.

## Test-coverage gap

No test in the repository references `SyncMediaSource`, `SyncMediaPeriod`,
`SyncSampleStream`, `StreamCacheManager`, `TvSearchProvider`, or `searchRaw`. The only new test
in this commit is `GenreSimilarityTest.kt` (More-Like-This work, unrelated to items 1-4).
All four features are untested — including the `offset * 1000L` unit conversion, the
resolution-before-playback ordering, and the search/deep-link contract.

## Housekeeping

* `STATUS.md:303-308` is mojibake (`# 2 0 2 6 - 0 9 - 1 7 :`) — a corrupted section.
* `STATUS.md:292` contains a literal unexpanded `$(git rev-parse --short HEAD)`.
* `STATUS.md`'s 2026-09-18 verification line should not be treated as a gate pass: only
  `assembleDebug` was run, and `lintDebug` currently fails.

---

## Recommended fix order

1. `P0-2` password masking (one-line, credential exposure).
2. `P0-1` `@UnstableApi` annotations on the three `Sync*` files (restores CI).
3. `P1-1` / `P1-2` / `P1-3` off-main-thread search, real deep-link contract, VOD coverage —
   or remove the feature from the changelog until it works.
4. `P1-5`, `P1-6` seekable seeding and offset bounds.
5. `P1-4` timeshift: re-scope the claim, gate the cache, relocate the directory.
6. `P2-*` string extraction, detection heuristics, dummy-subtitle scope.