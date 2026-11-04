# Mobile player: touch controls + gestures, and catalog sort — 2026-09-20

Mobile-only change set. Nothing in the TV path was touched: `NovaNavHost.kt`, `HomeScreen.kt`,
`VodScreens.kt`, `GuideScreen.kt`, `PlayerScreen.kt`, `PlayerManager.kt` and the shared DAOs are
unchanged. The mobile player drives the same `PlayerViewModel` / `PlayerManager` as the TV player,
so recording, start-over, PiP, sleep timer, timeshift probing and the quick-channel list behave
identically — only the input layer is different.

Files: `ui/mobile/player/MobilePlayerScreen.kt` (rewritten), `ui/mobile/home/MobileSortControls.kt`
(new), `ui/mobile/home/MobileHomeScreen.kt`, `MobileMoviesScreen.kt`, `MobileSeriesScreen.kt`,
`MobileLiveScreen.kt`, `ui/mobile/guide/MobileGuideScreen.kt`, `nav/MobileNavHost.kt`,
`res/values/strings.xml`.

## Controls

```
┌───────────────────────────────────────────────────────────────┐
│ ←  Channel / title              [☰ channels] [PiP] [⋮ options]│   ← auto-hides after 4 s
│    Now: programme title                                       │
│    20:15 – 21:05  ·  23m left                                 │
│                                                               │
│                      ( buffering )                            │
│                                                               │
│                        ⤺ +10 s                                │
│                                                               │
│  ┌ 20:14 ────────▓▓▓▓░░░░░░░░░░░░  −42:07 ┐                   │
│  │  ⏮   ⟲10    ( ▶ 64dp )   10⟳   ⏭       │                   │
│  │  ch-   seek back   play   seek fwd  ch+ │                   │
│  └  Next: episode title                   ┘                   │
└───────────────────────────────────────────────────────────────┘
```

- Transport row adapts to the source: **VOD/series** shows previous/next *episode* (disabled when
  the playlist has no neighbour), **live** shows channel down / channel up (`zap(∓1)`).
- Seek bar shows buffered + played tracks and time remaining; drag anywhere on it and the seek is
  committed once, on finger-up. Live streams that are not seekable show a read-only EPG progress
  bar with start/end clocks instead.
- `⋮ options` opens a bottom sheet with sub-pages: **audio tracks**, **subtitles** (device tracks,
  Off, and OpenSubtitles for VOD), **aspect ratio**, **sleep timer** (15/30/60/90 min or end of
  programme), **picture-in-picture**, **record / stop recording** + **start over** for live,
  **retry** and **open external player**.
- `☰ channels` (live only) opens the channel switcher sheet: group chips across the top, channel
  list below, current channel highlighted. Picking a channel zaps and closes. The sheet keeps the
  view model's quick-channel list alive (`bumpQuickListAutoHide` every 10 s) so it cannot vanish
  under the user after the TV-side 20 s auto-hide.

## Gestures

| Gesture | Where | Effect |
|---|---|---|
| Tap | anywhere on video | toggle controls (or close the options sheet) |
| Double tap | left third | −10 s (flash badge) |
| Double tap | right third | +10 s (flash badge) |
| Double tap | centre third | play / pause |
| Vertical swipe | right half | volume (`STREAM_MUSIC`), level badge `n%` |
| Vertical swipe | left half | screen brightness (window attribute), `n%` badge, restored on exit |
| Back | system | leaves the player; decoder is released unless the Live screen adopts it back into the mini preview |

## Recomposition design

`PlayerViewModel.state` is a single `StateFlow<PlayerUiState>` that ticks twice a second while
playing. Reading it at the top of the screen would invalidate the whole player — including the
`PlayerView` — on every tick. Every widget instead reads one field through
`playerField(vm, initial) { it.field }`, which derives a `distinctUntilChanged` flow per field, so
the position tick only recomposes the progress row. The `AndroidView` wrapper is keyed on the
target (`bind` publishes it synchronously) so the `ExoPlayer` instance is attached as soon as it
exists, without re-creating the view.

Live decoder handoff is deliberately unchanged from the Live TV work: `MobilePlayerScreen` releases
the player on dispose only when `currentPreviewPlayer() == null`, which keeps `returnLiveToPreview`
(the Live screen's job) working.

## Catalog sort + header cleanup

- `MobileCatalogHeader(title, subtitle?, sort, onSortSelected, live)` is the shared header for
  Movies, Series and Live: screen title, optional subtitle (live passes the guide-window hint), and
  the `MobileSortChip` menu on the right.
- Sort labels are per-catalog: `PROVIDER → Provider`, `TITLE → A–Z`,
  `NEWEST → Newest` (VOD) / `Channel number` (live).
- The choice persists in `AppSettings.movieSort` / `seriesSort` / `liveSort` through
  `HomeViewModel.updateMovieBrowser/updateSeriesBrowser/updateLiveBrowser(query, sort)`; the query
  argument is `""` so changing sort never clears a search term set elsewhere.
- The top-right gear is gone from `MobileHomeTopBar` (brand + search only). Settings stays
  reachable from the bottom navigation bar / tablet rail, so the icon was duplicated entry points.
- Movies/Series loading, empty and error texts moved into string resources.

## Verification

Static only in the authoring environment (no JDK/Android SDK): imports unused/needed, brace and
paren balance, every `R.string` reference resolves (3 new `mobile_player_*` strings added to the
922-entry table), call sites match declarations, and every `PlayerViewModel` / `PlayerManager` /
`QuickChannelItem` member used exists with the right arity. Remaining gate:

```
./gradlew :app:assembleDebug :app:assembleBenchmark assembleRelease
./gradlew :app:testDebugUnitTest
./gradlew :app:lintDebug
```

Never `connectedDebugAndroidTest` against the configured field TV.

On-device checks worth doing (mid-range phone):

1. Open a movie: tap toggles controls, controls auto-hide after 4 s, and double-tap left/right
   flashes ∓10 s and actually moves playback.
2. Drag the seek bar and release once mid-drag — position must land where the finger lifted, with
   no stutter (one player call per gesture).
3. Swipe up on the right half: volume badge rises and the system volume follows; on the left half
   the screen dims and returns to the original brightness after leaving the player.
4. Live channel: channel up/down buttons zap, the zap card appears top-centre for 2.5 s, and the
   switcher sheet groups match the Live tab's chips.
5. Live channel → start over / record / timeshift-lacking channels show the TV's own messages.
6. PiP button on a device that supports it; on one that does not, the "not available" message.
7. Open the player from the Live tab's fullscreen button, press back: mini preview resumes with no
   re-buffer (handoff path).
8. Movies/Series: change sort, leave and come back — the chip keeps the choice; the gear icon is no
   longer in the header.
