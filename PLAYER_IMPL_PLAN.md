# Nova player — current implementation

**Status:** Phases A (TV seek), B (Live/VOD profiles), and C leftovers (next-episode preload, tunneling, VOD-only external) are **shipped**. Trailers and OpenSubtitles shipped after that.  
**Branch:** `arena/01a01aa3-novaiptv` only.  
**Date:** 2026-08-23.  
**Media3:** 1.5.1. One active ExoPlayer. Preview can promote to fullscreen.

This file is the player map. `AGENT_HANDOFF.md` is session memory. Do not re-plan A/B/C unless the user says they are broken.

---

## What is shipped

| Area | Behavior | Key types / files |
|---|---|---|
| Decoder | One `PlayerManager`. Live preview promotes to fullscreen without a second prepare | `PlayerManager.kt`, `PlayerBudget.kt` |
| Live vs VOD profiles | Rebuild main player when kind switches. Preview stays live-only | `buildPlayer(preview, kind)` |
| Seek | Overlay hidden: tap L/R skips `seekStepSec`; hold ≥350 ms ramps a ghost thumb; seek **on key-up only**. Overlay shown: L/R move focus except on the seek bar / Rewind / Forward | `SeekController.kt`, `PlayerSeekUi.kt`, `PlayerViewModel` |
| Seek bar | Focusable, buffered + played + thumb, pointer drag. Live (not catch-up) bar is EPG-only, not focusable | `PlayerSeekBar` |
| Next episode | `queueNext` / `playQueuedNext`. VOD `pauseAtEndOfMediaItems`. Preload 5 s on the player property | `3fe8d17`, `b624637` |
| Tunneling | `liveTunneling` / `vodTunneling` default **off**. Preview + multi-view never tunnel | `applyTunneling` |
| External | `externalPlayerVodOnly` hands MOVIE/SERIES to VLC/MX and pops the player | `ExternalPlayerPolicy` |
| Trailers | Official YouTube IFrame → extra TMDB keys → iTunes `previewUrl` → official YouTube page. No stream extraction | `TrailerOverlay.kt`, `YoutubeTrailerPage` |
| OpenSubtitles | Official REST only. App key + optional login. SRT cache + sideload | `OpenSubtitles.kt` |

User confirmed: overlay L/R focus, Continue Watching, trailers (can buffer). OpenSubtitles device test still pending (key was put in the example file).

**Declined:** skip intro / skip sponsors. **Not started (catalog, not player):** letter jump in Movies/Series.

---

## One decoder, two profiles

Top apps do **not** run two ExoPlayers at once. Nova:

1. Keeps **one active ExoPlayer**.
2. Rebuilds it when switching **Live ↔ VOD** (`LoadControl` / live offset / AFR are build-time).
3. Never keeps a paused live player under a movie.
4. Leaves preview-handoff **live-only**.

VLC/mpv as a bundled VOD engine is still out of scope. External handoff uses an installed app.

### Profile table (`buildPlayer`)

| | Live | VOD / catch-up / recording | Preview / multi-view |
|---|---|---|---|
| LoadControl | `liveBufferSize` (NONE/SMALL/MEDIUM, default SMALL) | `bufferSize` (SMALL/MEDIUM/LARGE) | tiny preview buffer |
| `liveConfiguration` | `liveTargetOffsetMs` if > 0 | unset | unset |
| AFR | `liveAfr` (default off) | `afr` | off |
| Tunneling | `liveTunneling` (default off) | `vodTunneling` (default off) | **forced off** |
| Preload | no | `PreloadConfiguration(5_000_000L)` | no |

`BufferSize.NONE` is live-only (start ~300–500 ms). VOD cycle never offers NONE.

Settings → Player is split **Live TV** / **Movies & series**.

---

## Preview handoff (fragile)

Used to be two ExoPlayers. Second OK restarted the stream. Promote now **reuses the preview decoder**.

| Symptom the user saw | Cause | Rule |
|---|---|---|
| Preview muted | `volume = 0f` | volume 1, audio focus on |
| Fullscreen: sound, black picture | `clearVideoSurface()` while a PlayerView was attached | **never** clear surface on promote |
| Back kills preview | `stopMain()` + `releaseMain()` on `PlayerRoute` dispose | `returnLiveToPreview()`; skip release if preview exists |

APIs:

- `beginPreviewHandoff()` — Home calls this **before** navigating to player for the already-previewed channel
- `tryPromotePreview()` — `play()` reuses preview as main if URL matches
- `returnLiveToPreview()` — Back from live; **must** `budget.adoptPreviewFromFullscreen()`
- `previewAlive` — PreviewPane sets `view.player = null` when false so only one PlayerView owns the surface
- `attachablePlayer()` — `main ?: preview`, does **not** create a player
- `mainPlayer()` — **creates** a player. Never call from the position ticker or PlayerView factory

Home: first OK on a live row starts/selects preview (list left / 16:9 video right). Second OK on **that same** channel expands. LIST EPG 3-column is disabled while preview is on (`simpleRow`). Do not put a thin banner preview above the list.

`PlaybackService` may call `mainPlayer()` — that is the media session, not the ticker.

---

## Seek (Phase A — shipped)

**When overlay is hidden** (watching the picture):

| Input | VOD / series / catch-up / recording | Live |
|---|---|---|
| Tap Right / Left | Skip `±seekStepSec` | Ignore (zap is Up/Down) |
| Hold Right / Left ≥ 350 ms | Ghost-thumb scrub | Ignore |
| `MEDIA_FAST_FORWARD` / `REWIND` | Same as hold | Ignore |
| `MEDIA_SKIP_FORWARD` / `BACK` | One skip | Ignore |

Hold is Netflix/TiviMate style, **not** `playbackParameters.speed = 4f` (Xtream VOD just rebuffers).

- Ramp: 10s → 30s → 1m → 5m per 200 ms tick (`SeekController.stepForTick`)
- **Do not** `player.seekTo` on every tick. Commit on key-up / drag-end
- **Do not** set `overlay = true` in `beginScrub` — that opened the full HUD mid-hold and crashed (0-width `fillMaxWidth` + focus steal). `65331c2`
- Draw the bar with `BoxWithConstraints` / `width()`, never `fillMaxWidth(0f)`
- Wrap `PlayerManager.seekTo` in `runCatching`

**When overlay is shown:** Left/Right move focus between Play / Rewind / Audio / … (`332dc4d`). Seek bar (if focused) still scrubs. Rewind/Forward tap = skip, hold = scrub. Sheet open → never seek.

Back during scrub cancels the ghost (no seek).

---

## Next episode (Phase C — shipped)

- `PlayerManager.queueNext` appends the following episode without touching the current decoder
- `playQueuedNext` seeks to the already-queued item
- VOD uses `pauseAtEndOfMediaItems`; `PlayerViewModel` runs a 10 s “Next episode” countdown
- Media3 1.5: set preload **after** `build()`:

```
player.preloadConfiguration = ExoPlayer.PreloadConfiguration(5_000_000L)
```

`ExoPlayer.Builder.setPreloadConfiguration` **does not exist** in 1.5.1. User assemble failed on this (`b624637`). The reported line `setTunnelingEnabled` was a red herring.

Sideloading an OpenSubtitles file calls `setMediaItem(..., position)` and **drops the queued next item**. Next-episode preload is re-queued on the following `bind` / `playEpisodeAt`. Do not “fix” this by rebuilding the decoder from scratch.

---

## Tunneling + external VOD (Phase C — shipped)

- `setTunnelingEnabled` lives on `DefaultTrackSelector.Parameters.Builder`, **not** `TrackSelectionParameters.Builder`
- Apply on `play()` / `zap()` / promote. `returnLiveToPreview()` forces off
- Defaults **off**. Preview and multi-view never tunnel
- `externalPlayerVodOnly`: MOVIE/SERIES → `openExternal` → `leaveAfterExternal` pops the player. Live / catch-up / recordings stay in-app. Missing app falls through to ExoPlayer

---

## Trailers (shipped after the original plan)

`ArtworkResolver.resolveTrailers` → up to 3 TMDB YouTube keys, then iTunes `previewUrl`.

1. Official YouTube IFrame in a short-lived WebView (`TrailerEmbed.html`, nocookie host)
2. Error **152-4** = embed blocked in TV WebView (not “missing video”)
3. Try remaining TMDB keys
4. Official iTunes store preview on a **one-off** ExoPlayer (not the live decoder)

**Do not** extract YouTube (Invidious / Piped / yt-dlp). User said trailers work; they can buffer.

Destroy rules (`93b0713`): `AndroidView.onRelease` owns `WebView.destroy` / `ExoPlayer.release`. `DisposableEffect` only nulls refs. Call `releasePreview()` before opening the overlay. `TrailerIds.sanitizeVideoId` / `sanitizeDirectUrl` (http→https).

---

## OpenSubtitles (shipped after the original plan)

Official API only: `https://api.opensubtitles.com/api/v1`

| Call | Notes |
|---|---|
| GET `/subtitles` | Search unlimited. Movie: `tmdb_id`. Series: `parent_tmdb_id` + `season_number` + `episode_number` |
| POST `/download` `{file_id}` | Burns quota. Cache `cacheDir/subs/{fileId}.srt` so repeats do not |
| POST `/login` `{username,password}` | Optional. JWT in memory (~24 h). `Authorization: Bearer` |

Headers: `Api-Key`, `User-Agent: Nova IPTV v1.0.0`, `Accept: application/json`.

**Key policy (OpenSubtitles will ban per-user consumer keys):**

1. One app key in the **real** `C:\Users\raja_\Documents\GitHub\NovaIptv\local.properties`: `openSubtitlesApiKey=...`
2. Gradle bakes it into `BuildConfig.OPENSUBTITLES_API_KEY`
3. Settings `openSubtitlesKey` is an optional override if the build key is empty
4. Optional username/password for quota only — **never** hardcode the developer password
5. Gradle **ignores** `local.properties.example`. Changing `local.properties` needs Clean/Rebuild. Log line: `OpenSubtitles: consumer key configured (N chars)`

Quota: ~5/day/IP without login, ~20/day with free login, more for VIP.

UI: player Options → Subtitles → language cycle, Download online, Search, pick a hit. Settings → Player: language, auto-load, optional key / user / password.

`OpenSubtitleRanker` drops machine-translated and missing `file_id`. `setSideloadedSubtitle` uses `MediaItem.SubtitleConfiguration`, SRT/`APPLICATION_SUBRIP`.

**Do not scrape unofficial subtitle sites.**

---

## Files

| File | Role |
|---|---|
| `data/player/PlayerManager.kt` | Decoder, profiles, handoff, sideload, tunneling, preload |
| `core/perf/PlayerBudget.kt` | 1 fullscreen + 1 preview **or** N multi-view. `adoptPreviewFromFullscreen()` |
| `ui/player/PlayerScreen.kt` | Overlay, sheet, key routing, Back demote |
| `ui/player/PlayerViewModel.kt` | Bind, seek, next-episode, OS, recordings |
| `ui/player/SeekController.kt` | Pure scrub math |
| `ui/player/PlayerSeekUi.kt` | Bar + transport icons |
| `data/player/ExternalPlayerPolicy.kt` | VOD-only handoff |
| `data/player/OpenSubtitles.kt` | Search / download / login / cache |
| `data/remote/OpenSubtitlesApi.kt` | Retrofit |
| `ui/vod/TrailerOverlay.kt` | IFrame + iTunes Exo |
| `ui/vod/TrailerEmbed.kt` | Sanitized IFrame HTML |
| `data/player/TrailerSource.kt` | YOUTUBE / DIRECT + sanitizers |
| `data/player/CatchupUrlBuilder.kt` | Timeshift / start-over URLs |
| `data/player/PlaybackService.kt` | MediaSession; hidden notif on leanback-only |

Tests: `SeekControllerTest`, `ExternalPlayerPolicyTest`, `NextEpisodePreloadTest`, `OpenSubtitleRankerTest`, `TrailerEmbedTest`.

---

## Remaining player work (only if the user asks)

- Confirm OpenSubtitles after the real `local.properties` key + Clean/Rebuild
- Speed-based `2× / 4×` on **local recordings only** (explicitly deferred)
- Bundled VLC/mpv (out of scope)
- Skip intro / sponsors (user declined)
- Trailer buffering — expected on some titles; 152-4 already falls back to iTunes. Tamil titles may lack a store preview

---

## Do not regress

- Preview promote / demote rules above
- Overlay D-pad must not zap or seek while the options sheet is open
- Live stays non-seekable (bar is EPG only)
- `LazyVerticalGrid` still has **no** `beyondBoundsItemCount`
- Do not commit `gradlew` mode-only changes or API keys
- Never call `mainPlayer()` from the position ticker or PlayerView factory
- Never `clearVideoSurface()` on promote
- Never `stopMain()` on live Back
- Do not extract YouTube or scrape unofficial subtitle sites
**no** `beyondBoundsItemCount`
- Do not commit `gradlew` mode-only changes or API keys
- Never call `mainPlayer()` from the position ticker or PlayerView factory
- Never `clearVideoSurface()` on promote
- Never `stopMain()` on live Back
- Do not extract YouTube or scrape unofficial subtitle sites
