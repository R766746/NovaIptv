# Multi-view 4K: all four tiles load and stall — root cause

**Reported symptom:** with four 4K channels in multi-view, every tile keeps loading and stops.
**Analysed against:** `main` @ `8ca2aba`. All line numbers below were read from that tree.

**The symptom in code terms:** all four tiles cycle through `Player.STATE_BUFFERING`, which the UI
renders as "Loading…" (`MultiViewScreen.kt:202`), and never hold `STATE_READY`. So this is a
*starvation* failure, not an error failure — which matters, because the recovery path that exists
only handles errors.

---

## Primary cause — the tiles are built with the *preview* buffer profile

`createMultiView` builds every tile as a preview player:

```kotlin
// PlayerManager.kt:544
multi += buildPlayer(preview = true, handleAudioFocus = false)
```

`preview = true` picks `BufferSize.SMALL` (`PlayerManager.kt:758`), but the decisive effect is that
`loadControlFor` short-circuits before any of the live-aware logic runs:

```kotlin
// PlayerManager.kt:898-899
private fun loadControlFor(size: BufferSize, preview: Boolean, live: Boolean): Quad {
    if (preview) return Quad(2_000, 5_000, 500, 1_000)
```

Mapped onto `setBufferDurationsMs(min, max, play, rebuffer)` (`PlayerManager.kt:764`), **every tile
gets:**

| Parameter | Tile value | Meaning |
|---|---|---|
| `minBufferMs` | 2 000 | 2 s minimum buffer |
| `maxBufferMs` | **5 000** | never holds more than 5 s |
| `bufferForPlaybackMs` | **500** | starts playing after half a second |
| `bufferForPlaybackAfterRebufferMs` | **1 000** | resumes a stalled stream after 1 s |

Media3's stock `DefaultLoadControl` defaults are an order of magnitude larger — tens of seconds of
buffer and ~2.5 s before playback is allowed to start. *(Library defaults, stated from the Media3
docs; not verifiable in this repo.)* The tile profile runs at roughly **1/10th the buffer and 1/5th
the playback threshold**.

For a 4K feed at ~25 Mbps, 500 ms is about **1.5 MB**. The player reaches `STATE_READY`, drains it in
half a second, falls back to `STATE_BUFFERING`, gets 1 s, drains that, and repeats. That loop *is*
the reported symptom.

**The code documents its own rule and then violates it.** Two lines below the short-circuit:

```kotlin
// PlayerManager.kt:901-902
// Keep VOD conservative on small boxes, but do not give live TV
// only a 2–5 second cushion: one short Wi-Fi dip would stop it.
```

Multi-view **is** live TV — `playMultiView` builds its item with `live = true`
(`PlayerManager.kt:557`). But the `preview` return at line 899 executes first, so the live-aware
branch at lines 903–909 is unreachable for every tile. The author's stated intent is correct; the
routing bypasses it.

---

## Secondary cause — four players compete for bandwidth with no arbitration

`PriorityTaskManager` appears **nowhere** in the codebase (repo-wide grep: zero hits). Nor is there
an explicit `BandwidthMeter`.

Media3 provides `PriorityTaskManager` for exactly this situation. When several players load
concurrently, only the top-priority one loads at `PRIORITY_PLAYBACK`; the others load at
`PRIORITY_PLAYBACK - 1` so the stream you are actually watching is fed first.

Without it, all four tiles load at equal priority and each gets roughly a quarter of the link.
Combined with a 500 ms playback threshold, none of them can hold a buffer. This is the mechanism
that turns "tight but survivable" into "all four stall at once."

---

## Tertiary cause — the fallback only catches hard decoder failures

The decoder fallback **is** wired correctly end to end, which is worth stating because it is easy to
assume it is dead code:

- `MultiViewTilePlayer.onPlayerError` checks for decoder error codes (`MultiViewScreen.kt:171-172`)
  and calls `onDecoderFailure()` (`:174`)
- `MultiViewTile` forwards it (`:241`)
- the screen reduces the layout (`:487-491`):

```kotlin
onDecoderFailure = {
    if (layout == 4) {
        decoderFallback = true
        vm.setLayout(2)
    }
},
```

The problem is the **trigger condition**. It fires only on `ERROR_CODE_DECODER_INIT_FAILED` or
`ERROR_CODE_DECODING_FAILED`. A device that successfully *allocates* four 4K decoders but cannot feed
them throws nothing — it just buffers. So the most likely real-world failure mode has no recovery
path at all, which matches what you are seeing.

Worth knowing: most TV SoCs expose only 1–2 hardware HEVC decoder instances, and 4K sessions are
usually limited to one. Four simultaneous 4K HEVC decodes is beyond almost all of them — so on some
hardware you *should* get `DECODER_INIT_FAILED` and a clean drop to 2 tiles. If that is not
happening, the failure is starvation rather than allocation, pointing back at the two causes above.

---

## Contributing issues

**1. The low-RAM tile cap is inverted.**

```kotlin
// PlayerBudget.kt:73
val cap = if (LowRam.isLowRam) 4 else 9
```

A low-RAM device is permitted **exactly four tiles** — the configuration that is failing. A 1.5–2 GB
box is the worst possible candidate for four 4K decoders. The cap constrains tile count; it says
nothing about decode capability or available memory.

**2. Tiles have no retry.**

`scheduleLiveRetry` is wired for the main player (`PlayerManager.kt:268, 302, 318`) and the preview
player (`:334, 341`), but `playMultiView` (`:549-560`) installs no listener whatsoever. A tile that
hits a transient error stays in `ERROR` permanently until the layout changes.

**3. Tiles are typed VOD while playing live items.**

`buildPlayer` defaults `kind = EngineKind.VOD` (`:753`) and `createMultiView` never passes `kind`.
Mostly inert today, because `preview` short-circuits everything that reads `kind` — but it means
that even if the `preview` short-circuit were removed, tiles would fall into the **VOD** buffer
table rather than the live one. Both must be fixed together.

---

## Fixes, in priority order

**1. Give multi-view its own load control (this alone should stop the stall cycle).**
Stop routing tiles through `preview`. Add a distinct multi-view branch to `loadControlFor` sized for
concurrent live decode — as a starting point, min 8 s / max 20 s / play 2 500 ms / rebuffer 5 000 ms —
and scale it by tile count (2 tiles can afford more buffer than 4). Also pass `kind = EngineKind.LIVE`
from `createMultiView` so the live branch is actually reachable.

**2. Add a shared `PriorityTaskManager` across tile players**, and raise the priority of the focused
tile — the focused tile already gets audio (`MultiViewScreen.kt:233-235`), so the signal is available.
Then the tile being watched is fed first and the others degrade instead of all collapsing together.

**3. Make the fallback trigger on stalls, not just decoder errors.** Track per-tile buffering state;
if a majority of tiles are simultaneously `BUFFERING` past a threshold (say 10 s), drop to two tiles.
This covers the common case where decoders allocate fine but the device cannot sustain them — the
case you are hitting.

**4. Cap by decode capability rather than RAM.** Enumerate `MediaCodecList` for HEVC/AVC decoders
whose `videoCapabilities.isSizeSupported(3840, 2160)` is true, and cap multi-view at that count,
defaulting to 2. Separately fix `PlayerBudget.kt:73` so low-RAM devices do not receive the *highest*
allowance.

**5. Wire tile retry** through the existing `scheduleLiveRetry`, or at minimum add a per-tile retry
action so a transient drop is recoverable.

**6. Consider a lower-resolution stream for unfocused tiles** if the provider offers one. Four 4K
streams is roughly 100 Mbps, which exceeds most residential links regardless of how the player is
configured — this may be a hard ceiling that no buffer tuning can lift.

---

## How to confirm which cause you have

This analysis is source reading; **nothing was built or run** (no JDK, Gradle or Android SDK in the
audit sandbox). Logcat settles it in one run:

| Logcat shows | Cause |
|---|---|
| `STATE_BUFFERING` cycling, no `PlaybackException` | Starvation — fixes 1 and 2 |
| `DecoderInitializationException` / `ERROR_CODE_DECODER_INIT_FAILED` | Decoder ceiling — fixes 3 and 4 |
| `BehindLiveWindowException` | Tiles fell too far behind the live edge — fix 1 |
| OkHttp request queueing / timeouts | Provider or link saturating — fix 6 |

Useful extras to capture while you are there: `dumpsys media.player`, and the device's decoder
inventory via `MediaCodecList` — that tells you how many 4K HEVC sessions the hardware can actually
hold, which is the number the multi-view cap should be based on.
