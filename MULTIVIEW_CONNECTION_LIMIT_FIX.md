# Multi-view: provider connection limit made advisory

**Symptom:** with an Xtream provider that reports `max_connections = 1`, Vesper showed "provider
allows only one view" and played a single tile. The same credentials in another IPTV player ran
four tiles — buffering at times, but working.

**Cause:** the connection limit was treated as a hard gate rather than a hint.

**Fixed in this change.** The reported number is now advisory; only an explicit user override can
reduce the tile count.

---

## What the code did before

`1714ae1` introduced provider awareness and wired the reported `max_connections` straight into
enforcement:

```kotlin
// MultiViewViewModel — cap derived from the provider's own number
val providerConnectionLimit = combine(...) { id, limits -> limits.effectiveFor(id) }

// init { } — forcibly downgrade the layout as soon as the limit arrives
providerConnectionLimit.collect { limit ->
    if (limit != null && limit < 4 && _layout.value == 4) setLayout(2)
}

// setLayout — refuse a 4-up request
_layout.value = if (requested == 4 && (providerConnectionLimit.value ?: 4) < 4) 2 else requested

// MultiViewRoute — blank the tiles beyond the limit
val maxActiveTiles = (providerConnectionLimit ?: layout).coerceIn(1, layout)
```

With `effectiveFor = manualFor ?: reportedFor`, a provider reporting `1` produced exactly one
playable tile and a 2-up grid. The accompanying string said so outright: *"Vesper will keep extra
multiview tiles saved but will not play them at the same time."*

The user's field evidence showed that being wrong in practice.

---

## What the research says

Four independent findings, all pointing the same way.

**1. The setting is frequently not enforced at all.** A long-standing XtreamUI defect is documented
on the WorldOfIPTV forum: *"Users max_connections is set to 1 but users can open unlimited
streams."* The same thread reports the real-world behaviour precisely — *"when i put 1 connection the
system allows multiple connections … it buffers very little thats it doesnt kick them out or prevent
from signing in"* and *"it does not prevent additional connections to signing in but all connected
devices will freeze."*
<https://www.worldofiptv.com/threads/bug-xtreamui-ignores-max-connections-settings.2126/>

That is exactly the reported symptom: **degradation, not refusal.**

**2. Mature players do not block on it.** From the TiviMate community: *"I had 4 channels on
multi-screen with a provider that only allowed 1 connection, it worked fine."* And: *"you can play
the 4 channels but they all take turns at buffering every 30 seconds."*
<https://www.reddit.com/r/TiviMate/comments/1fll7lh/multiview_on_onn_4k_devices_fixed/>
<https://www.reddit.com/r/TiviMate/comments/mrmlj1/is_it_possible_to_stream_iptv_on_multiview/>

**3. Where it is enforced, the symptom is buffering.** The consistent account across troubleshooting
guides is that the server accepts the extra connection and then starves it, rather than rejecting it
outright — which is recoverable by the player, and is what Vesper's existing quality caps and
stall-fallback are designed to absorb.

**4. The reported value itself is unreliable.** Stale `active_cons` counters and "ghost" sessions
from crashed or power-cut devices are a documented, common cause of a wrong number
(<https://nviewx.com/iptv-connection-limit-reached/>). "Unlimited connections" plans are described as
*"usually means the provider doesn't enforce limits at the server level"*
(<https://haproniq.com/iptv-multiple-connections-guide/>). A gate built on a number that can be wrong
in either direction is worse than no gate.

The closest analogue in the ecosystem is X-Streamity, which handles this correctly: it shows a
**status indicator** — 🟢 within limits, 🟡 *"max allowed connections reached, streams will not play
smoothly"* — and **plays regardless**
(<https://www.linuxsat-support.com/thread/147664-x-streamity-xtream-codes-iptv-player/>).

---

## What changed

Four files, `+74 / −15`.

**`domain/model/Models.kt`** — new accessor, `effectiveFor` left untouched so display code is
unaffected:

```kotlin
/**
 * The only value allowed to cap simultaneous streams.
 * A provider's self-reported `max_connections` is treated as advisory …
 */
fun enforcedFor(playlistId: String): Int? = manualFor(playlistId)
```

**`ui/multiview/MultiViewScreen.kt`**

- `providerConnectionLimit` split into `providerReportedLimit` (advisory, for the notice) and
  `providerEnforcedLimit` (manual override only, for capping).
- The `init { }` collector that forcibly downgraded the layout to 2-up is **deleted**.
- `setLayout` clamps only on `providerEnforcedLimit`, so a 4-up request is honoured by default.
- `maxActiveTiles` derives from `providerEnforcedLimit`, so every tile the layout shows plays.
- The notice now fires only while more tiles are *actually playing* than the provider claims, and
  reads as advice rather than a verdict.
- The now-unused `kotlinx.coroutines.flow.collect` import is removed.

**`res/values/strings.xml`**

- `provider_limit_notice` → *"Provider reports %1$d connection(s); %2$d tiles are playing. Streams
  may buffer — set a manual limit under Settings → Playlists → Provider status if your provider
  disconnects you."*
- `provider_limit_automatic` → *"Automatic — play all tiles"*, so the default is self-describing.

**`test/.../ProviderConnectionLimitsTest.kt`** — three new tests:

- `reportedLimitIsAdvisoryAndNeverCapsMultiview` — a reported `1` yields `enforcedFor == null`.
- `onlyAnExplicitManualLimitCapsMultiview`.
- `multiviewOpensEveryTileTheLayoutAllowsWithoutAnOverride` — mirrors the
  `(enforced ?: layout).coerceIn(1, layout)` expression used in `MultiViewRoute`.

---

## Why four tiles should now actually work

The degradation machinery from the earlier multi-view fix is what makes this safe, and it was
already in place:

- Tiles are capped at **960×540 and 3.5 Mbps** at ≥3 players
  (`MultiViewPlaybackPolicy.adaptiveVideoSize` / `adaptiveMaxBitrate`, applied at
  `PlayerManager.kt:580-581`). Four tiles ≈ **14 Mbps**, not the ~100 Mbps of four 4K feeds.
- `MultiViewQualityMatcher` prefers a provider-supplied non-4K sibling of the selected channel.
- Buffers are sized for concurrency: 6 s min / 14 s max / 2 s to play at ≥3 tiles.
- `shouldFallbackToTwo` drops to 2-up if three or more of four tiles are stuck buffering
  (`MultiViewScreen.kt:501`, `:508`).

So a provider that starves extra connections produces a visibly struggling 4-up that recovers into a
2-up, instead of a hard refusal. That matches the behaviour the user saw in the other player, with a
recovery path the other player does not have.

## What was deliberately not changed

- **Recording is unaffected.** Concurrent recording against a genuinely one-connection account is a
  separate accounting problem, and interrupting an active recording on a value that may be wrong is
  the wrong default. Left as the follow-up the gap analysis already recorded.
- **`effectiveFor` is unchanged**, so the Settings playlist row still displays the reported or manual
  limit with the right label.
- **The manual override still works**, and still caps. Anyone whose provider genuinely enforces a
  limit can set it to 1–10; `0` (Automatic) means no cap.

---

## Testing note — not verified here

This sandbox has no JDK, Gradle or Android SDK (`gradlew` is present but `gradle/wrapper/` contains
only `README.txt`), so **nothing was compiled or executed**. The change is small and mechanical, and
the invariant is covered by unit tests, but the build has not been run.

Suggested field check, in order:

1. With the same provider that reported one connection: open multi-view, switch to 4-up, confirm all
   four tiles play. The advisory notice should appear and playback should continue.
2. Let it run. If three or more tiles stall, it should drop to 2-up automatically.
3. Set a manual limit of 2 in Settings → Playlists → Provider status, return to multi-view, and
   confirm the grid is 2-up and only two streams open.
4. Set it back to *Automatic — play all tiles* and confirm 4-up returns.
5. Run `testDebugUnitTest` and `lintDebug`; confirm `ProviderConnectionLimitsTest` passes at five
   tests.
