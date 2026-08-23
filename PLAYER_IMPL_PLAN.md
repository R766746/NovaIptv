# Nova player plan — live/VOD profiles + TV seek

**Status:** Phase A + B + C leftovers shipped (preload, tunneling, VOD-only external). User TV-test pending.  
**Branch:** `arena/01a01aa3-novaiptv` only.  
**Date:** 2026-08-22.

This is the plan for (1) TiviMate-style **separate Live vs VOD playback settings**
without two running ExoPlayers, and (2) **real TV seek**: D-pad right/left skip,
hold-to-fast-forward, and a draggable seek bar.

---

## What we have today

| Area | Current behavior | Gap |
|---|---|---|
| Decoder | One `PlayerManager`, preview can promote to fullscreen | Keep this |
| Buffer / AFR | One `bufferSize` + one `afr` for everything | Live zap and movies fight each other |
| Seek | `seekable = !LIVE`. Overlay **hidden**: D-pad L/R skips `seekStepSec` (5/10/15/30). Overlay **shown**: D-pad is focus navigation | No hold-to-FF. No hardware FF/RW keys. Repeat-key just spam-skips |
| Seek bar | 4.dp decorative line. Shows position (VOD) or EPG progress (live) | Not focusable, not draggable, no thumb |
| Fast-forward button | Single click = one skip | Hold does nothing extra |
| Live | Left/right still call `seek()` but it no-ops | Fine — live must not seek unless catch-up |

“Right click” on the TV remote = **D-pad Right**. Press-and-hold Right = fast forward.

---

## Decision: one decoder, two *profiles*

Top apps (TiviMate, Smarters, OwnTV) do **not** run two ExoPlayers at once.

- **TiviMate:** one player; AFR split Live / VOD; buffer is a zap-vs-stability tradeoff; external player can be “VOD only”.
- **Smarters / XCIPTV:** pick Exo vs VLC **per kind**, still one playing.
- **OwnTV:** Exo for live (fast HLS + preview promote — Nova already does this), mpv for movies. Same promote trick we shipped.

Nova will:

1. Keep **one active ExoPlayer**.
2. Rebuild it when switching **Live ↔ VOD** so `LoadControl` / live offset / AFR actually change (those are set at build time).
3. **Never** keep a paused live player under a movie (wastes the TV hardware decoder).
4. Leave preview-handoff **live-only** as it is.

VLC/mpv as a VOD fallback is **out of scope** for this batch.

---

## Phase A — Seek that feels like a TV (user-facing first)

### A1. Skip still works; hold becomes fast-forward

**When overlay is hidden** (watching the picture):

| Input | VOD / series / catch-up / recording | Live |
|---|---|---|
| Tap Right / Left | Skip `±seekStepSec` (already exists) | Ignore (keep zap on Up/Down) |
| **Hold** Right / Left ≥ 350 ms | Enter scrub / FF mode | Ignore |
| `MEDIA_FAST_FORWARD` / `MEDIA_REWIND` | Same as hold | Ignore |
| `MEDIA_SKIP_FORWARD` / `BACK` | One skip | Ignore |

**Hold behavior (Netflix / TiviMate style, not chipmunk 8× speed):**

- On hold start: show overlay, freeze a **ghost thumb** on the bar, show a big time chip (`1:12:04` + `»» 30s`).
- While held: jump the ghost forward/back on a ramp — 10s → 30s → 1m → 5m per tick (tick ~200 ms). Clamp 0…duration.
- **Do not** call `player.seekTo` on every tick (that stalls IPTV VOD). Only seek **on key-up**.
- On release: `seekTo(ghostPosition)`, hide the speed chip after ~1s.

Why not `playbackParameters.speed = 4f`: most Xtream VOD is a single TS/HLS file and 4× just rebuffers. Scrub-then-commit is what TiviMate does and it works on weak boxes.

**When overlay is shown:**

- If focus is on Rewind / Forward: tap = one skip; hold = same scrub mode.
- If focus is on the **seek bar**: Left/Right move the ghost thumb; OK (or timeout) commits.
- If focus is on Play / Audio / etc.: Left/Right move focus as today (do not steal).

Detect hold with `KeyDown` + `repeatCount` / elapsed time, and **must** handle `KeyUp`. Today `onKey` ignores `down == false`.

### A2. Seek line you can drag and focus

Replace the 4.dp paint-only bar with a real control (`SeekBar` in `PlayerScreen.kt`):

- Idle height 4.dp; focused / dragging height 10.dp + circular thumb.
- Buffered (grey) + played (accent) + thumb.
- **D-pad:** bar is in the focus row *above* the transport buttons. Left/Right nudge ghost by `seekStepSec`; hold uses the same ramp as A1; OK seeks.
- **Pointer / mouse drag** (emulator, Fire TV mouse, some remotes): `pointerInput` horizontal drag; live preview time while dragging; seek on release.
- Time labels already exist under the bar — drive them from ghost position while scrubbing.
- Live (not catch-up): bar stays EPG-only, **not** focusable, **not** draggable.

### A3. Overlay / key routing (easy to break — be careful)

`PlayerScreen` currently swallows D-pad when `state.overlay || state.sheet` so focus can move. That stays, **except**:

- Rewind / Forward / SeekBar listen for their own hold/repeat and consume those keys.
- Sheet open → never seek (options list owns D-pad).
- Back during scrub cancels the ghost (no seek) and hides overlay.

Files: `PlayerScreen.kt`, `PlayerViewModel.kt` (`seek`, new `beginScrub` / `updateScrub` / `commitScrub` / `cancelScrub`), maybe a small `SeekController.kt`.

`PlayerManager.seekTo(ms)` already almost exists via `seekBy`; add an absolute `seekTo`.

---

## Phase B — Live vs VOD playback profiles

### B1. Model

Add to `AppSettings` (DataStore, existing `SettingsRepository` pattern):

```
bufferSize          → keep as VOD / movies / series / catch-up / recordings
liveBufferSize      → new: NONE, SMALL, MEDIUM   (default SMALL)
afr                 → keep as VOD AFR
liveAfr             → new: default false (AFR on live = slow zap + HDMI handshake)
liveTargetOffsetMs  → new: 0 = auto, else 1500 / 3000 / 5000
```

`BufferSize` gains `NONE` (start after ~300–500 ms, max ~3 s). Map `NONE` only for live; VOD cycle stays Small/Medium/Large.

Settings UI (`SettingsScreen` player section): two groups — **Live TV** and **Movies & series**. Existing Buffer + AFR rows become the VOD rows. Add Live buffer, Live AFR, Live delay.

### B2. Build the right player

`PlayerManager.buildPlayer(preview, kind)`:

| | Live | VOD / catch-up / recording | Preview |
|---|---|---|---|
| LoadControl | `liveBufferSize` (tiny) | `bufferSize` | today’s tiny preview buffer |
| `MediaItem.liveConfiguration` | `targetOffsetMs` if set | unset | unset |
| AFR | `liveAfr` | `afr` | off |
| Audio content type | MOVIE (keep) | MOVIE | MOVIE |
| Seek increments | unused | `seekStepSec` | unused |

When `play()` kind changes Live ↔ VOD, **release and rebuild** the main player (LoadControl cannot be swapped). Same-kind zap (`zap()`) keeps the instance.

Preview handoff unchanged: live only, no `clearVideoSurface()` on promote, no `stopMain()` on live Back.

### B3. Out of this batch

- Second running ExoPlayer
- Bundled VLC / mpv
- Media3 playlist preload of the next episode (nice follow-up)
- Tunneled playback (helps some live, breaks some VOD — TiviMate split this for a reason; do later if needed)

---

## Phase C — Polish after A+B feel right

- Next-episode `addMediaItem` + Media3 `PreloadConfiguration` (5 s) — **shipped** (`3fe8d17`).
- Hardware `MEDIA_FAST_FORWARD` long-press already in A1; add a small `2× / 4×` badge if we later try speed-based FF on local recordings only.
- Optional “external player: VOD only” using the existing `openExternal` path — **shipped**.
- Tunneled playback (Live / VOD toggles, default off; preview/multi-view never tunnel) — **shipped**.

---

## Order of work

1. **A1 + A3** — hold-to-scrub + KeyUp. You will feel this immediately on movies.
2. **A2** — focusable / draggable seek bar.
3. **B1 + B2** — settings + rebuild-on-kind-change.
4. Manual pass: live zap, preview → fullscreen → Back, movie skip/hold/drag, series next-episode, recording play.

No Gradle in this sandbox. After each phase: commit + `git push origin arena/01a01aa3-novaiptv`, then you `git pull` and `:app:assembleDebug`.

---

## Risks / do not regress

- Preview promote (`beginPreviewHandoff` / `tryPromotePreview` / `returnLiveToPreview`).
- Overlay D-pad must not start zapping or seeking while the options sheet is open.
- Live must stay non-seekable (bar is EPG only).
- `LazyVerticalGrid` still has **no** `beyondBoundsItemCount`.
- Do not commit `gradlew` mode-only changes.

---

## Success criteria

- Movie: tap Right skips N seconds; hold Right flies along the bar; release lands there; drag the line with a mouse/finger and it seeks on release.
- Live: Up/Down zap as now; Left/Right do not seek; channel change stays as fast as the live buffer allows.
- Switching Live → a movie uses the larger VOD buffer; movie → Live rebuilds with the small live buffer.
- Preview still has sound and still expands to fullscreen without restarting the stream.
