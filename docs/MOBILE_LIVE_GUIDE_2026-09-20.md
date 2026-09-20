# Mobile Live TV: preview player + inline mini-EPG — 2026-09-20

Mobile-only feature. Nothing in the TV path was modified: `NovaNavHost.kt`, `HomeScreen.kt`,
`GuideScreen.kt`, `PlayerScreen.kt`, `PlayerManager.kt`, `Daos.kt` and the domain contracts are
unchanged. The feature reuses the existing preview/preview-handoff machinery instead of adding a
second player stack.

## Layout

```
top bar (search · settings)
"Live TV"  +  next-Nh hint            [ sort ▾ ]
[ Favorites ] [ All Channels ] [ Recent ] [ Sports ] [ News ] …     ← category row
┌───────────────────────────────────────────────────────────────┐
│  preview player (16:9, sound on)              🔊        ⛶     │
│  Channel name · group                                         │
│  Now: programme title · 20:15–21:05  ▓▓▓▓▓░░░░░░░             │
└───────────────────────────────────────────────────────────────┘
┌───────────────────────────────────────────────────────────────┐
│ [logo] 101  BBC One  │ NOW 20:15–21:05 (150dp) │ 21:05 │ 21:40 │   ← per-row strip scrolls ↔
│ [logo] 102  BBC Two  │ NOW 20:00–21:00          │ 21:00 │ 21:30 │
│ …  list scrolls ↕
└───────────────────────────────────────────────────────────────┘
```

Landscape and `screenWidthDp >= 600` lay the same content out as two panes (player 42% | list 58%)
so a 16:9 player does not consume a landscape phone entirely.

## Interaction contract

| gesture | result |
|---|---|
| tap a channel row | preview that channel in the pane (sound on) |
| tap the row that is already previewing | full screen |
| double-tap any row (≤ 320 ms) | full screen |
| tap the video surface | full screen |
| tap a programme block | preview that channel (the block belongs to its channel) |
| ⛶ button | full screen |
| 🔊 button | mute / unmute the preview |
| leave the tab | preview decoder released |

A tap is registered as *pending* in the screen and fulfilled when `HomeViewModel` publishes the
**resolved** channel, so a tap always starts/restarts playback even when the selection did not
change (e.g. re-tapping the same channel after the preview was released by a tab switch). The
channel highlight follows the *decoder*, not the selection: a row is only marked as playing while a
player actually exists, which keeps the "tap again = full screen" rule honest.

## Preview decoder state machine

```
        tap channel A
idle ─────────────────► preview(A) ──tap again / double tap──► handoff(A)
 ▲                          ▲   │                                   │
 │                          │   │ switch to B                       │ tryPromotePreview
 │ leave tab / screen       │   └────────► preview(B)               ▼
 │ dispose                  │                                  fullscreen(A)
 └──────────────────────────┴──── returnLiveToPreview ◄──────── back
```

- **Handoff into fullscreen.** The screen calls `PlayerManager.beginPreviewHandoff()` before
  navigating. `releasePreview()` becomes a no-op while the handoff flag is set, so the Live screen
  can leave the composition without tearing the decoder down; the player screen then *promotes* the
  running preview (`tryPromotePreview`) instead of building a second decoder. Promotion matches on
  the stream URL, so it only happens when the tap was for the previewing channel.
- **Adoption on return.** `MobilePlayerScreen` deliberately keeps its original
  release-on-dispose behaviour: a LIVE stream opened from Home must not keep playing with no UI
  attached. Instead the *Live screen* calls `PlayerManager.returnLiveToPreview()` when it comes back
  (`MobileLiveViewModel.bindPreview`), which moves the still-running main decoder into the preview
  slot — same decoder, no re-buffer.
- **No unprompted audio.** Re-entering the Live tab adopts a running decoder, but never starts one:
  `bindPreview` only calls `startPreview` when the selection actually changed, and an explicit tap
  goes through `startPreview` directly.
- When the preview cannot run (preview disabled in Settings, no decoder available), a tap on a row
  goes straight to fullscreen instead of silently doing nothing.

## Guide data

One indexed query per visible row:

```sql
SELECT * FROM programs
WHERE channelId = ? AND startMs < :to AND endMs > :from
ORDER BY startMs
```

`SEARCH programs USING INDEX index_programs_channelId` — measured **0.022 ms per channel** on a
300k-row programme table (30-row screenful: 0.67 ms), so a screenful of strips costs well under a
millisecond of SQLite time. Results are cached in the ViewModel per one-minute bucket and refreshed
by a 60 s tick that also drives the NOW progress bars.

This is a deliberate departure from `observeGuideWindow`, the statement the (now hidden) Guide tab
uses: that one is 296 ms on 1.44M programmes and grows with the size of the group, because it pulls
the whole window for every channel at once. Per-row queries keep cost proportional to what is
actually on screen. Channels with no EPG still appear, with "No guide data" in place of the strip.

## Navigation and settings

- `MobileTabs` = Home, Live, Movies, Series, **Settings** (the Guide tab moved into Live).
- The `MobileScreen.Guide` route and `MobileGuideScreen.kt` remain registered but unreachable.
  Delete them after field-testing, or keep them for a future "full guide" entry point.
- Sort menu writes `AppSettings.liveSort` via `HomeViewModel.updateLiveBrowser("", sort)`, so the
  choice persists and matches the TV toolbar's labels: Provider / A–Z / Channel number.
- The top-bar gear icon is now redundant with the Settings tab.

## Verification

Static only in the authoring environment (no JDK/Android SDK): imports, brace/paren balance, every
`R.string` reference resolves, `MobileLiveScreen` call site matches its declaration, and every
`PlayerManager` member used by the new ViewModel exists. Remaining gate:
`./gradlew :app:assembleDebug :app:assembleBenchmark assembleRelease`, `testDebugUnitTest`,
`lintDebug` — and never `connectedDebugAndroidTest` on a configured field TV.

On-device checks worth doing (mid-range phone, large playlist):

1. Tap channels quickly — the preview must switch without stacking decoders (watch `adb shell
   dumpsys media.codec | grep -c c2.` or the app's own diagnostics).
2. Tap the playing row, back out: the preview should resume with no visible re-buffer.
3. Switch tabs while previewing, come back: the pane must be idle (no audio) until you tap again.
4. Open a live channel from Home, press back: audio must stop (Home shows no preview).
5. Scroll a group with thousands of channels: rows must paint without jank; strips appear per row.
6. Turn "preview" off in Settings: tapping a row should go straight to fullscreen.
