# Home screen improvement plan — TV + mobile (2026-09-21)

Written against `arena/01a0bfdd-novaiptv` @ `1dcd678`.

**Implementation status (added after the first pass).** P0 (defects, strings, first-run/empty/error)
and P1 (spotlight hero, rails without the pill rows, "See all", EPG-aware live cards) are implemented
in the commit that adds this note; P2 (personalisation rails) is still a plan. Two claims below were
corrected during implementation — they are marked in place rather than deleted, because both were
written from memory of the ViewModel rather than from the code.

Ground rules used while writing it:

- **Mobile first.** Every proposal below is specified for the phone Home (`MobileHomeScreen.kt` +
  `HomeViewModel`), because that is where the screen is unfinished. TV Home is analysed read-only.
- **TV files stay untouched** (`HomeScreen.kt`, `GuideScreen.kt`, `PlayerScreen.kt`, the TV panes in
  `VodScreens.kt`) unless you explicitly approve a TV change. Where a proposal would also help TV,
  it is marked **[TV, needs your OK]** and the TV-specific part is a separate optional step.
- Proposed changes to `HomeViewModel` are **additive and default-safe** (new flows/fields), the same
  contract the detail-screen work used, so the TV screen keeps compiling and behaving as today.
- Everything is grounded in what the code actually has. Two capabilities already exist and are
  unused on Home: `similarVod()` (IDF-weighted genre similarity) and `pagedVod(watchlist = true)`.

---

## Part A — What the two Home screens are today

### A1. TV Home (`ui/home/HomeScreen.kt`, 2 045 lines + `HomeViewModel.kt`, ~700 lines)

A three-pane, chrome-switching browser:

| Region | What it does |
|---|---|
| Left rail (`GroupPane`, L827) | `Live / Movies / Series` categories + the group list (favourites, all, recent, provider groups, pinned order, genre groups for VOD) with reorder hints |
| Content pane | `PagedChannelPane` (L1070) grid/list for Live with per-cell **now/next EPG**, recording dot, catch-up; `PagedVodPane` (L1637) poster grid for Movies/Series with sort + query |
| Right preview pane (`PreviewPane`, L1494) | Live preview for the focused channel, logo/name, now + next, description, progress, Watch / Guide / Record actions |
| Chrome states | `main` (labels visible) → `folders` (icon rail) → `content` (both hidden), focus restorers, return-to-item memory, saved focus index (a D-pad perf fix is already in the file) |
| Special cases | First-run card (L1843), sync progress, artwork-enrichment status, pin dialog for locked channels |

What TV Home already gets right, and should be treated as the reference quality bar:
EPG-aware live cards (now/next + progress), a preview that proves what you are about to watch,
focus restoration when returning from playback, and a first-run path for an empty library.

### A2. Mobile Home (`ui/mobile/home/MobileHomeScreen.kt`, 598 lines)

Vertical `LazyColumn`, top to bottom:

| # | Section | Lines | Source | Notes |
|---|---|---|---|---|
| 0 | `MobileHomeTopBar` (brand + search) | 89–118 | — | one line, correct |
| 1 | `MobileHomeHero` | 119–192, mounted 324–337 | `movies[0]` | first item of the provider-ordered movie page |
| 2 | `MobileContinueWatchingRail` | 194–292, mounted 338–348 | `state.history.filter { it.isContinueCandidate() }` | good position, client-side filter |
| 3 | Category pills (Live TV / Movies / Series) | 349–369 | `state.category` | hardcoded labels |
| 4 | Provider group pills | 370–388 | `state.groups` | single `groupId` filters **all three** rows |
| 5 | "Live Now" row | 389–423 | `homeViewModel.livePaging` | now/next text, no progress |
| 6 | "Trending Movies" row | 424–455 | `homeViewModel.moviesPaging` | provider order |
| 7 | "Trending Series" row | 456–491 | `homeViewModel.seriesPaging` | provider order |

Data comes from the shared `HomeViewModel` (`state`, `livePaging`, `moviesPaging`, `seriesPaging`),
wired in `nav/MobileNavHost.kt:293–331`. Bottom nav is Home / Live / Movies / Series / Settings
(`MobileNavHost.kt:116–122`) — a 5-tab, thumb-reachable structure that matches current guidance.

The mobile rails themselves (card sizing, Coil loading through the tuned `core/perf/CoilConfig.kt`,
paging via `LazyPagingItems`) are fine. The problem is the **content model**: three fixed rails in
provider order, an arbitrary hero, and no state for empty/loading/first-run.

---

## Part B — Defects and gaps found while reading (ranked)

Each item is verifiable in the current tree; line numbers are from `1dcd678`.

### B1. The "now playing" text on the mobile Live row cannot render (data bug)

`MobileHomeScreen.kt:410-412` looks up the EPG by `epgKey`:

```kotlin
val epgKey = channel.epgId.ifEmpty { channel.id }
val nowProgram = state.nowNext[epgKey]?.now
```

but the map is keyed by **channel id** everywhere it is filled: `HomeViewModel.refreshNowNext()`
does `map[it.id] = epg.nowAndNext(it.id, now)` (L419–430) and the TV panes read
`state.nowNext[ch.id]` (`HomeScreen.kt:1201, 1273, 1348, 1386`, `HomeScreen.kt:663`). So for every
channel whose `epgId` differs from its id the lookup misses and the card shows no programme.

Two more reasons the row is thin on data:

- `refreshNowNext()` only snapshots the **first 80 channels** (`snapshotChannelsLimited(…, 80)`), so
  anything past that in provider order has no EPG even after the key is fixed.
- Home never calls `focusChannel()` / `prefetchChannelEpg()` (D-pad/focus-driven on TV), and the phone
  has no focus — the Live tab drives its own EPG (`MobileLiveScreen`), Home does not.

**Fix direction:** look up by `channel.id` (matching the producer), and give Home a small
"EPG for the visible rail" job: `prefetchChannelEpg` (already exists, L487) over the first ~20 items
of the live rail as they page in, debounced, cancelled when the rail scrolls away.

### B2. The hero is arbitrary, category-blind and text-only

`val heroVod = movies[0]` (L326). Consequences:

- It is the first item of the **provider-ordered** movie page — the same title for every user, and
  usually a catalog artefact rather than something worth promoting.
- It disappears entirely while movies are loading (`if (movies.itemCount > 0)`), so the top of Home
  collapses and then jumps.
- It ignores everything the model already carries: `rating`, `year`, `durationMin`, `description`,
  `backdropUrl` fallback, and `WatchHistory` progress for a *resume* CTA. The CTA label is hardcoded
  `"Play"` (L176) and there is no secondary action.
- It never changes with the category pills directly beneath it, which read as "filter the page".

### B3. The two pill rows fight each other and the rows below them

- Category pills sit **below** the hero and the Continue-Watching rail but above the content rows,
  so they visually belong to the rows — yet they also change the hero (by changing `movies[0]`) and
  the Continue-Watching source, and they change row *contents* without changing row *titles*: tapping
  "Series" still shows a row titled "Live Now".
- Provider-group pills drive one shared `groupId` for all three feeds (`HomeViewModel` L151–186), so
  picking a group for Live silently re-filters Movies and Series (and vice versa), with no visible
  indication of which row the filter applies to. On a 100-group provider this is a long horizontal
  strip whose selection state is the only clue.
- Both rows scroll horizontally inside the vertical list, which is the recommended pattern, but two
  pill strips stacked directly above three content rows is a lot of chrome for a 6-inch screen.

### B4. No "See all", no per-row controls, no way to reach the long tail

Every rail is a dead-end corridor: you can scroll right forever, and there is no affordance to open
that rail as a grid, no per-row sort, and no "Newest first" anywhere on Home even though
`CatalogSort.NEWEST` exists and is already used on the Movies/Series/Live tabs.

> **Correction.** An earlier draft of this item claimed Home also ignored the saved sort settings.
> That was wrong: `HomeViewModel.init` already seeds `movieSort`/`seriesSort`/`liveSort` from
> `AppSettings` (L376-L378 in `1dcd678`), so the feeds follow the user's choice. The real gap was
> only the missing way to reach a full grid, which is what "See all" now fixes.

### B5. Hardcoded English UI strings

`"Continue Watching"` (L203), `"Live TV" / "Movies" / "Series"` (L356), `"Live Now"` (L393),
`"Trending Movies"` (L428), `"Trending Series"` (L460), `"Play"` (L176). The rest of the app is
localised through `strings.xml` (57 `mobile_*` keys already exist), so Home is the outlier. Every new
string in this plan lands in `strings.xml` next to the existing `mobile_*` block.

### B6. No first-run, empty, loading or error state on mobile Home

TV Home has `FirstRunCard` (L1843) with Add-playlist and Mobile-setup actions. Mobile Home has none:
with zero playlists the user sees the brand bar and nothing else — no explanation, no CTA — even
though `MobileScreen.AddPlaylist` exists and the splash route already knows how to route there. There
are also no skeletons while the first page loads, and a failed playlist gives three silently empty
rails.

### B7. Continue Watching is a client-side filter and is not episode-aware

`state.history.filter { it.isContinueCandidate() }` over a mixed list, then handed to a rail that
shows poster/title/subtitle/progress. It cannot say "S2E4 · 12 min left", cannot offer *Next up*
after an episode finishes, and cannot remove an item (a long-standing streaming-table-stakes ask).
`PlaylistRepository.continueWatchingHistory(limit)` already exists (L133/819, backed by
`HistoryDao.observeContinueWatching`) and `WatchHistory` already carries `seriesId/season/episode`
(`CatalogModels.kt:7-19`), so this is a query-and-render gap, not a data gap.

### B8. Three rails is well below what the data supports

`HomeUiState` already exposes `groups`, `nowNext`, `history`, `activeRecordingProgramIds`,
`recordingInProgress`; `PlaylistRepository` already exposes `pagedVod(..., watchlist = true)`,
`pagedVod(..., sort = NEWEST)`, `vodGroups()` (genre names + counts), `watchlistCount()` and
`similarVod(item, limit)`, plus `continueWatchingHistory()`. Home uses almost none of it. Whatever the
target row count is (research below suggests 8–15 for a mature streaming home), the *capability* is
already paid for.

### B9. Records, reminders and live activity are invisible on mobile Home

`state.activeRecordingProgramIds` / `recordingInProgress` are computed for the TV recording dots and
never surfaced on the phone, and reminders scheduled from the Live tab have no surfacing point at all
except the player. A viewer with a recording in progress has no evidence of it from the home screen.

---

## Part C — What the research says (and how each point maps here)

Sources are vendor/industry UX guidance plus Google's own TV/Compose docs; I have flagged where a
claim is a vendor's own benchmark rather than an independent measurement.

| Finding | Source | Applied to Nova as |
|---|---|---|
| Continue Watching is the highest-value element on a streaming home screen; put it first and keep it accurate | Fora Soft, *Streaming App UX Best Practices: 7 Pillars* [3](https://www.forasoft.com/blog/article/streaming-app-ux-best-practices); Accedo One, *Best streaming UX practices* [4](https://www.accedo.one/knowledge/user-experience-principles-for-ott-layout-design); Muvi, *OTT UX: 10 best practices* [2](https://www.muvi.com/blogs/ott-user-experience/) | Keep the rail, move it **above** the hero for resumable sessions (B7 spec), make it episode-aware, add removal |
| 8–15 horizontal rows is the working range; Continue Watching → Trending/New → 6–10 personalised → themed | Fora Soft [3](https://www.forasoft.com/blog/article/streaming-app-ux-best-practices) | Target 7–11 rows on mobile Home, ordered by the rule table in Part D.2, not "one row per content type" |
| Row placement dominates engagement; **83 %** of picks come from the first three rows (Netflix figure reported by Accedo) | Accedo One [4](https://www.accedo.one/knowledge/user-experience-principles-for-ott-layout-design) | First three rows must be *personal*: Continue Watching / hero / Live now (or My List). Fixed rows never lead |
| Container variety: hero for the spotlight, carousels for categories, grids to scan; don't use one container type everywhere | Accedo One [4](https://www.accedo.one/knowledge/user-experience-principles-for-ott-layout-design) | Hero + rails + one grid entry ("See all") instead of seven identical rails |
| Use different imagery for rails vs detail; posters for rails, backdrop for the spotlight | Accedo One [4](https://www.accedo.one/knowledge/user-experience-principles-for-ott-layout-design) | Hero uses `backdropUrl` (already fetched); rails keep posters |
| Personalisation must be legible — "Because you watched X" beats an opaque label; generic rows read as filler | Fora Soft [3](https://www.forasoft.com/blog/article/streaming-app-ux-best-practices); Muvi [2](https://www.muvi.com/blogs/ott-user-experience/) | Every generated rail carries its reason in the title; no rail is shown when it has < 6 items |
| Discovery overload and clutter are the top complaints; reduce decision fatigue, keep hierarchy obvious | Muvi [2](https://www.muvi.com/blogs/ott-user-experience/) | Cut the second pill row on Home (move groups to the Live tab), keep one scroll direction per intent |
| Thumb-first mobile layout: key navigation/actions in the bottom 60 % of the screen; browse above | Muvi [2](https://www.muvi.com/blogs/ott-user-experience/) | 5-tab bottom nav stays; hero CTA moves to the lower third of the hero; rail actions stay on-card, never in a top-right menu |
| Time-to-first-frame is the metric that moves retention (~2 s abandonment, ~5.8 % per extra second — Akamai-derived) | Fora Soft [3](https://www.forasoft.com/blog/article/streaming-app-ux-best-practices) | Home must not delay playback: hero/trailer prefetch only on wifi, rails load lazily, no blocking work added to `HomeViewModel` construction |
| TV: focus-driven scrolling; a custom `BringIntoViewSpec` (Compose Foundation 1.7+) lets you position the focused item at a chosen pivot instead of the default edge snap | Android Developers, *Create scrollable layouts for TV* [5](https://developer.android.com/training/tv/playback/compose/lists) | Available in this build (BOM 2025.06.01 / foundation 1.8). **[TV, needs your OK]** — would remove the "focused card hugs the screen edge" feel in the TV rails; a 4-line `CompositionLocalProvider` |
| Nested lazy layouts cost subcomposition; use a plain `Row` when a strip is small and fixed | Android Developers, *Practical performance problem solving in Jetpack Compose* [6](https://developer.android.com/codelabs/jetpack-compose-performance) | Any new *fixed-size* strip (genre chips, reason labels) is a `Row`, not a `LazyRow` |
| Lazy layouts keep stable keys and reuse; prefetch config is moving to a declarative cache window in foundation **1.13** (not available here) | Compose Foundation release notes [7](https://developer.android.com/jetpack/androidx/releases/compose-foundation) | Don't plan around `LazyLayoutCacheWindow`; keep `key`/`contentType` on every rail (already done) and budget rows by deferred data collection instead |

Two claims I could not verify independently and therefore treat as directional only: Accedo's 83 %
"first three rows" figure (it is attributed to Netflix, no primary source) and the Akamai abandonment
numbers in the Fora Soft piece. Neither changes the proposed row order — they only reinforce it.

---

## Part D — The proposed mobile Home

### D.1 Layout, top to bottom

```
1  MobileHomeTopBar            brand · search                (unchanged)
2  ContinueWatchingHero        only when a resumable item exists          [NEW]
3  MobileHomeHero              pager, 3 slides, contextual CTA            [REWRITE]
4  LiveNowRail                 EPG-aware: progress bar + "ends 21:45"     [FIX + UPGRADE]
5  MyListRail                 pagedVod(watchlist = true)                 [NEW]
6  NewOnProviderRail          pagedVod(sort = NEWEST)                    [NEW]
7  BecauseYouWatchedRail      similarVod(seed)                           [NEW]
8  GenreRail                  from vodGroups(), 1–2 rails, rotates       [NEW]
9  MoviesRail / SeriesRail    the existing two, now with "See all"       [UPGRADE]
10 RecordingsRail             only when something is recording/upcoming   [NEW]

   Implemented order deviates in one place: the Up-next card sits directly under Continue Watching
   (it is the follow-on to what was just watched), not at position 10.
12 GenreDiscoveryGrid entry   "Browse <genre>" → Movies/Series tab        [NEW]
```

Category pills and provider-group pills **leave Home**: category switching already exists in the
bottom nav (Live / Movies / Series tabs), and provider groups belong to the Live tab where the
mini-EPG and preview live. This is the single biggest clarity win, and it removes the "pills above
the rows they filter" contradiction (B3).

### D.2 Row order rules (deterministic, no ML)

| Priority | Row | Shown when | Source |
|---|---|---|---|
| 1 | Continue watching (hero variant) | a resumable item exists (`positionMs > 10_000 && fraction < 0.96`, same rule the player uses) and `watchHistory.atMs` is within 30 days | `continueWatchingHistory(limit)` |
| 2 | Spotlight hero | always (falls back to a live channel, then to a poster-only card) | see D.3 |
| 3 | Live now | playlist has channels **and** the user has opened a live item in the last 7 days, else keep the row but below Movies | `snapshotChannelsLimited` + EPG |
| 4 | My List | `watchlistCount > 0` | `pagedVod(watchlist = true)` |
| 5 | New on your provider | the newest `addedMs` in the catalog is within 60 days | `pagedVod(sort = NEWEST)` |
| 6 | Because you watched *X* | ≥ 1 eligible seed with ≥ 6 similar items | `similarVod(seed)` |
| 7 | Genre rail(s) | group count ≥ 12 | `vodGroups()` + `pagedVod(genre = …)` |
| 8 | Movies / Series | always (unless the other rail is empty) | existing paging |
| 9 | Up next | last finished item is a series episode with a following episode | episodes table |
| 10 | Recordings / reminders | `recordingInProgress` or a reminder in the next 24 h | `RecordingRepository.observe()` |

Hard rules: never more than **11** rows total; a rail with fewer than 6 items is not rendered; rows
5–7 are capped at one each per session (rotate, don't stack); every generated row title contains its
reason ("Because you watched *The Bear*", "New on your provider this week").

### D.3 The hero — "best shot" proposal

Replace `movies[0]` with a **contextual 3-slide pager** whose slides are chosen in this order:

1. **Resume slide** — the most recent resumable item. CTA `Resume · 12 min left`, secondary
   `Details`. Progress bar under the title. (This is the "Continue Watching front and centre"
   recommendation, applied where the thumb already is.)
2. **Live spotlight** — the last-watched channel (or the first channel of the top group) with the
   current programme title, `NOW 21:05–21:45`, and CTA `Watch live`. Uses `state.nowNext` once B1 is
   fixed.
3. **Featured title** — a recent, highly-rated item: `addedMs` within 30 days, `rating >= 7`, poster
   or backdrop present, deterministic pick (`ORDER BY addedMs DESC` + stable tiebreak by id, so it
   does not shuffle between visits). CTA `Play`, secondary `+ My List`.

Details: `HorizontalPager` with page dots, `aspectRatio(16f / 10f)` as today (the shape TVs and
streaming homes use for hero containers; on a phone it leaves the next row's title peeking, which is
the "there is more below" cue the hero already provides),
auto-advance every 6 s **paused while the user touches the pager or a CTA**, no auto-advance at all
in low-RAM/battery-saver, `backdropUrl.ifEmpty { posterUrl }`, and a gradient scrim behind the text
for legibility. Add `rating`, `year · durationMin`, and genre chips (a `Row`, not a `LazyRow`). CTA
sits in the lower third (thumb zone). If the image fails to load, the slide degrades to a solid
gradient card with the title text — no empty box.

### D.4 Live Now rail

Fix B1 and then upgrade the card:

- Lookup by `channel.id`; prefetch EPG for the first ~20 rail items (`prefetchChannelEpg`, already
  exists) with cancel-on-scroll-away and a 250 ms debounce; show the card without EPG rather than
  blocking on it.
- Card: channel logo/name + number, current programme title, thin **progress bar** of the current
  programme (`now.start` → `now.end` against wall clock — the pattern already used in the player),
  `ends 21:45`, and a red dot when `state.activeRecordingProgramIds` contains the current programme.
- Sort: user's `liveSort` setting (Home currently ignores it) — default provider order, with a
  "Favourites first" option if you want one.

### D.5 Continue Watching rail

- Switch the source to `continueWatchingHistory` (server-side, already limited) and keep the
  `isContinueCandidate()` guard so behaviour does not change for existing entries.
- Series cards become **episode-aware**: `S2E4 · 12 min left`, next-episode title in the subtitle,
  progress bar; tapping resumes the exact position (the player already accepts `resumeMs`).
- Long-press → "Remove from Continue Watching" (writes progress = 100 % / deletes the row) and
  "Add to My List". Use a long-press menu (`ModalBottomSheet` is already the pattern in the player).
- Empty state: the row is hidden, not rendered with a placeholder.

### D.6 New rails (data already available)

| Rail | Query | Notes |
|---|---|---|
| My List | `pagedVod(kind, watchlist = true)` | needs a VM flow per kind (see E2); hide when `watchlistCount == 0` |
| New on your provider | `pagedVod(kind, sort = CatalogSort.NEWEST)` | `addedMs` is imported already; if `addedMs` is 0 for a whole catalog, hide the row instead of showing provider order relabelled "New" |
| Because you watched X | `similarVod(seed, limit = 12)` | seed = the most recent history item with `metadataGenres`; one rail, one seed, title names it |
| Genre rail | `vodGroups(playlistId, kind)` | pick the top 2 genres by count, skip genres with < 12 items, rotate position between sessions |
| Up next | episodes + history | only after a completed episode; single item rail is acceptable here (it is a CTA, not a browse row) |
| Recordings / reminders | `recordings.observe()`, `ReminderRepository` | show "Recording now · <title>" as a one-line card, tappable to the recording |

### D.7 States that must exist (B6)

- **First run (0 playlists):** a card that mirrors TV's `FirstRunCard` — Add playlist / Use mobile
  setup — plus a two-line explanation. Strings in `strings.xml`.
- **Empty after filter:** "Nothing here yet" with a route to the relevant tab.
- **Loading:** hero skeleton (a static gradient box, no shimmer needed) + 2 skeleton rails; rails
  appear as their page arrives, so the screen is never blank for more than a frame.
- **Playlist error:** the per-source error already carried by `playlistSync`/`ImportProgress` gets one
  dismissible banner at the top of Home ("Provider sign-in failed — Refresh in Settings"), instead of
  three silently empty rails.
- **All strings via `R.string.mobile_home_*`** (B5).

### D.8 Performance budget

- Rows must not be *data-collected* until they are near the viewport: 8–11 live `PagingData` flows at
  once is the main risk of this plan. Options, in order of preference: (a) collect a rail's flow only
  when its row index is within the composed window (the rails are separate `item {}` blocks in one
  `LazyColumn`, so this is a `snapshotFlow { listState.layoutInfo }` gate); (b) put the "secondary"
  rails behind a single combined flow that fills them in one query pass. Do **not** instantiate all
  rails eagerly in `HomeViewModel`'s constructor — today's three are already `cachedIn(viewModelScope)`.
- Hero images: `ImageRequest.size(...)` = actual pixel size of the hero box (avoids decoding a
  2 000 px backdrop into a 1 080 px viewport), `allowHardware` left at the `CoilConfig` default, and no
  crossfade in low-RAM (`CoilConfig` already keys `crossfade` off `LowRam`).
- Nothing blocking on the first frame: hero/trailer prefetch happens after first composition, and
  only on unmetered networks for trailers.
- Keep the existing `key` / `contentType` on every rail; fixed strips use `Row` (codelab guidance).
- Budget the whole screen at 60 fps while flinging with 3 rows of images warm; measure with the
  existing `baselineprofile/` module (`ChannelScrollBenchmark`) or `adb shell dumpsys gfxinfo
  studio.vesper.player` as `MANUAL_QA.md` does, on a mid-range phone, before/after.

---

## Part E — Roadmap

### P0 — Defects, small, no design risk (1 short session)

| # | Change | Files |
|---|---|---|
| 1 | EPG key fix (`channel.id`) + Home EPG prefetch job with debounce/cancel | `MobileHomeScreen.kt:410`, `HomeViewModel.kt` |
| 2 | Strings: move Home's 6 hardcoded labels + "Play" into `strings.xml` | `MobileHomeScreen.kt`, `res/values/strings.xml` |
| 3 | First-run / empty / error banner on mobile Home | `MobileHomeScreen.kt`, `MobileNavHost.kt` |
| 4 | Home honours `liveSort`/`movieSort`/`seriesSort` from settings | `HomeViewModel.kt` |

Acceptance: live cards show a programme title (verify with a provider whose `epgId != id`), no
hardcoded English remains in the file (grep), a fresh install shows the first-run CTA, and a broken
playlist shows the error banner.

### P1 — Hero + structure (the visible jump)

1. Contextual hero pager (D.3) with dots, pause-on-interaction, locked bottom CTA.
2. Remove the two pill rows from Home; keep the group filter on the Live tab.
3. "See all" on Movies/Series/Live rails → navigate to the corresponding tab with that group/sort.
4. Live Now rail upgrade (progress bar, `ends HH:MM`, recording dot) + favourites-first option.

Files: `MobileHomeScreen.kt` (rewrite of the `LazyColumn` body), +`MobileHomeHeroPager` in a new
`ui/mobile/home/MobileHomeRailSpots.kt`, `HomeViewModel.kt` (additive: `heroSlides`, `liveRailSort`).

Acceptance: hero shows a resume slide when history exists and a live slide with the current programme;
no layout jump between loading and loaded; a user can reach a full grid of any rail in one tap.

### P2 — Personalisation rails

1. My List / New / Because-you-watched / genre / up-next / recordings rails with the visibility rules
   in D.2, gated on the row-window collection work in D.8.
2. Continue-watching removal + episode-aware cards.
3. Session rotation so rows 5–7 do not stack.

Files: `HomeViewModel.kt` (new flows + a `HomeRailPlan` data class), `MobileHomeScreen.kt`,
`PlaylistRepository.kt` (only additive helpers if a query is missing).

Acceptance: with a 500-item watchlist and 30+ days of history the Home builds 8–11 rows, first frame
unaffected, and every generated rail's title states its reason.

### P3 — Optional, needs your decision

- **[TV, needs your OK]** Apply the same row philosophy to TV Home (hero spot above the category
  rail; Continue Watching row in the content pane; `BringIntoViewSpec` pivot so focused cards are not
  edge-pinned). This is the only TV change proposed anywhere in this document.
- Trailers from the hero (the detail screen already proves the WebView path in-app) — costs Wi-Fi data,
  **implemented** opt-in, default off: `AppSettings.heroTrailers`, a "Trailer" button on catalog
  spotlight slides, and the detail screen's overlay in the same window (see the implementation notes).

---

## Part F — What I would **not** do

- No server-side/ML recommender, no new backend, no analytics pipeline. `similarVod` + watch history +
  genre counts are enough for the first three iterations, and a home screen that explains itself beats
  one that is opaque (research: transparency outperforms magic).
- No new top-level destinations: the 5-tab bottom nav stays.
- No auto-playing trailers on Home: it burns provider bandwidth and fights the 2-second play-start
  budget for the thing the user actually asked for.
- No hero that changes on every launch just to feel "dynamic" — a rotating, unexplained hero reads as
  advertising; the deterministic order in D.3 keeps resumable/live content on top.
- No changes to `HomeScreen.kt` (TV), `GuideScreen.kt`, `PlayerScreen.kt`, `VodScreens.kt` TV
  composables, or `MobileGuideScreen.kt` in P0–P2.

## Appendix — APIs the plan relies on (all present today)

```kotlin
// PlaylistRepository
fun pagedVod(playlistId, kind, genre: String? = null, continueWatching: Boolean = false,
             watchlist: Boolean = false, query: String = "", sort: CatalogSort = PROVIDER): Flow<PagingData<VodItem>>
fun pagedChannels(playlistId, groupId, query, sort): Flow<PagingData<Channel>>   // "recent" | "favorites" | "g:" | default
fun vodGroups(playlistId, kind): Flow<List<CatalogGroup>>                        // genre + count
fun watchlistCount(playlistId, kind): Flow<Int>
fun history(limit): Flow<List<WatchHistory>>
fun continueWatchingHistory(limit): Flow<List<WatchHistory>>
suspend fun similarVod(item: VodItem, limit: Int = 8): List<VodItem>             // IDF genre similarity
suspend fun snapshotChannelsLimited(playlistId, limit): List<Channel>
fun episodes(seriesId): Flow<List<Episode>>

// HomeViewModel (existing members the plan builds on)
val state: StateFlow<HomeUiState>            // settings, groups, nowNext, history, recordings, previewChannel
val livePaging / moviesPaging / seriesPaging : Flow<PagingData<…>>
fun selectGroup(id) / selectCategory(cat) / prefetchChannelEpg(id) / focusChannel(id?)
```

`HomeUiState` already carries `activeRecordingProgramIds`, `recordingInProgress`, `nowNext`, `history`
and `groups`, so no new state plumbing is required for P0–P1 beyond additive flows.

## How this will be verified on device (when implemented)

1. Fresh install, no playlist → first-run card, no empty rails.
2. Add an Xtream provider with EPG → hero slide 2 shows the live programme; Live Now cards show
   progress bars and `ends HH:MM` (this is the B1 regression test).
3. Watch 3 minutes of a movie, back out → hero slide 1 = Resume with the right remaining time;
   Continue Watching shows the same item at the front.
4. Add 2 items to My List → rail appears; remove them → rail disappears on the next Home visit.
5. Kill the network → skeleton, not a blank screen; restore → rails fill without a scroll jump.
6. `adb shell dumpsys gfxinfo` / Macrobenchmark scroll test with 8+ rows warm: no dropped frames above
   the existing baseline.
7. Scroll Home slowly: each rail fills as its page arrives and no rail is ever blank; scroll back up
   and the rails are still there without a re-fetch (the gates latch).
8. Finish an episode → Up next appears with the following episode; long-press a Continue Watching card
   → confirm → the card and its spotlight slide go away, and playing the title again brings them back.
9. With a capture scheduled → the Recordings rail appears and its card opens that channel; with nothing
   scheduled → the rail is gone.

---

## Implementation notes (2026-09-21)

### P0 — defects

1. **EPG lookup (B1).** The rail now reads `state.nowNext[channel.id]`, matching how
   `HomeViewModel.refreshNowNext` fills the map and how the TV panes read it. Added
   `HomeViewModel.prefetchRailEpg(ids)` — one debounced (250 ms), database-only batch of at most
   `RAIL_EPG_LIMIT` (20) channels, called from a `LaunchedEffect` inside the live rail so it only
   runs while that rail is on screen. No provider EPG calls: a card without a programme renders
   immediately instead of waiting.
2. **Strings (B5).** Every Home label moved to `strings.xml` (`mobile_home_*`), including the hero
   CTA labels, the "ends HH:mm" line and the first-run card. The rail titles that used to claim
   "Trending" now use the neutral `cat_movies` / `cat_series` strings, because the rows are provider
   order.
3. **First run / empty / error (B6).** `MobileHomeFirstRunCard` (add-playlist CTA) when
   `state.firstRun`; rails are hidden rather than rendered as bare headers when their catalog is
   empty once loading finished; `MobileHomeSyncBanner` shows `ImportProgress` failures from the same
   singleton importer the settings screen observes, with a route back to Settings.
4. **Live card.** Progress bar (already present) + "ends HH:mm" + a recording dot when the current
   programme is in `state.activeRecordingProgramIds`; the card takes `clock24h` so the clock follows
   the user's setting.

### P1 — structure

5. **Spotlight hero (B2/D.3).** `MobileHomeHeroPager` replaces the single `movies[0]` card:
   `HorizontalPager` + dots, 6 s auto-advance that pauses while the user is touching the pager and
   is disabled entirely on low-RAM devices, badges per slide kind, progress bar on the resume slide,
   a live slide with the programme window ("21:05 – 21:45"), and a gradient placeholder behind a
   missing image. Slides come from `HomeViewModel.heroSlides` (new, additive
   `HomeHeroSlide`/`HomeHeroKind`): resume → live → newest well-rated title from the new
   `PlaylistRepository.heroVod`. `movies[0]` survives only as the caller-side fallback, so nothing
   regresses when the hero cannot be resolved (offline, brand-new library).
6. **Pill rows removed (B3/D.1).** Home no longer renders the category or provider-group pills:
   categories live in the bottom nav, groups in the Live tab. The provider-group filter still drives
   the same shared `groupId` when used there, which is now the only place it applies.
7. **"See all" (B4).** Each rail header has a See-all action that navigates to the Live / Movies /
   Series tab, restoring that tab's saved state.

### P2 — first two rails

8. **Because you watched *X*** (`state.becauseYouWatched`): built from the most recent VOD history
   entry that still resolves to a catalog row, with `similarVod` (the IDF genre recommender the detail
   screen already uses). The row title names the seed, and the row is not rendered at all below six
   items — the "legible personalisation" rule from Part C. Recomputed only when the playlist or the
   newest history entry changes, not on every progress tick.
9. **New on your provider** (`homeNewMoviePaging`, `CatalogSort.NEWEST`): hidden when the user already
   sorts Movies by newest, so it can never be a copy of the Movies rail, and hidden while empty by the
   same rule the other rails use.

### P2 — My List and Up next

10. **My List** (`homeWatchlistPaging`): one rail across movies *and* series, which needed a new
    cross-kind paging query (`PlaylistRepository.pagedWatchlist`, `VodPageQuery.build(kind = null)`).
    It is gated on the watchlist counts, so an empty list costs two `COUNT`s instead of a catalog
    query, and the rail hides itself. The paging statement moved into a pure, unit-tested builder
    (`VodPageQuery`) shared with `pagedVod`, because raw SQL fails at runtime rather than compile time.
11. **Up next** (`HomeUiState.upNext`): the episode after the last one finished, shown as a single
    actionable card directly beneath Continue Watching — a deviation from the D.1 numbering, where a
    CTA sat at position 10: after finishing an episode it is the only thing the viewer wants, and the
    plan's own rule is that the first rows must be personal. The ordering rule lives in
    `UpNextPolicy` (pure, unit-tested): the episode is located by id, else by the `S2:E4` label the
    player writes into `subtitle`; a mid-episode entry, the last episode of a series, or an
    unresolvable series produces no rail rather than a guess.

**Two defects this work exposed and fixed:**

- Series history stores the **episode** id in `targetId` and leaves `seriesId` empty, so the P2
  "Because you watched" rail could only ever resolve movies. Seed resolution now goes through
  `getEpisode(targetId).seriesId`.
- The rail recompute signature was "row count + newest row id", which never changes when an episode is
  *finished* (the row already exists) — Up next would have stayed empty until something unrelated
  moved. The signature now includes the newest VOD entry's progress in 1% steps.

### P3 — Continue Watching, rail gating and the last rails

12. **Episode-aware Continue Watching** (`7891be0`): `ContinueWatchingPolicy` (pure, 13 tests) keeps
    the rows a viewer can continue and collapses them to the newest row per title — a series history row
    stores the *series* title with an *episode* id, so an evening of episodes used to draw the same
    series three times with three progress bars. The card's second line is now the destination rather
    than raw progress: `S2E5 · 12 min left`, `12 min left`, or nothing when the provider never reported
    a duration. Minutes floor, so the last minute reads `<1 min left`. Removal is
    `PlaylistRepository.removeHistory` + `HomeViewModel.removeFromContinue`, behind a **long press** —
    a horizontal swipe inside a horizontal rail belongs to the rail — with a confirm dialog naming the
    title.
13. **Rail gating** (`b52e04c`): `HomeRail` + `RailVisibilityPolicy` (pure, 8 tests) turn the item keys
    the list can see into the set of rails to open, `HomeViewModel.gatedRail` keeps the upstream pager
    unsubscribed until then, and `HomeUiState.openRails` tells the screen to keep a placeholder strip.
    The strip is load-bearing, not cosmetic: a rail that is not composed never reports itself visible,
    so hiding a not-yet-collected rail would keep its own gate shut for good. Loaded-and-empty still
    hides, exactly as before; so does one that failed.
14. **Genre rotation and the recordings rail** (`3656202`): `GenreRailPolicy` (pure, 7 tests) picks one
    genre per kind per calendar day from the provider's own census, ranked by catalogue size, and the
    two rails page `pagedVod(genre = …)` behind the same gate. `RecordingActivity` now carries the rows
    themselves, so the recordings rail adds no stream: in-progress and scheduled captures, soonest
    first, hidden entirely when there are none. Tapping one opens the channel being recorded — a
    running capture has no file to play yet.

Two places where the plan met reality: the "swipe to remove" line in the roadmap summary was my own,
not the document's — D.5 always said long-press, and that is what shipped. And the recordings rail is
*not* gated, because it is not paged; `HomeRail.RECORDINGS` was removed rather than left behind as a
gate that would open nothing.

### Not done (deliberately)

- **Trailers from the hero** — the last item on the plan's list and the only one that spends provider
  bandwidth, so it landed behind an opt-in setting, default off. The spotlight card shows a "Trailer"
  button only for catalog slides whose item resolved; `HeroTrailerPolicy` decides that (pure,
  unit-tested), and the button is the whole feature — nothing auto-plays.
- Resolution reuses the detail screen's chain (`ArtworkResolver.resolveTrailers`): the first source
  plays in the same window through `MobileTrailerOverlay`, a failure walks the remaining sources, and
  when none is left the YouTube results page appears *inside the app*. The overlay's own "Open in
  YouTube" button remains the only way out to another app. Hero auto-advance pauses while it plays.
- **TV Home changes** (hero spot, Continue Watching row, `BringIntoViewSpec`) — still **[TV, needs your
  OK]**, and untouched.
- **Reminders in the recordings rail**: D.6 lists `ReminderRepository` alongside recordings, but
  scheduled reminders already surface in the Guide's programme sheet. A second surface for the same
  data is not worth a rail until the recordings one has been seen on a device.
- **TV.** `HomeScreen.kt` and the TV panes are untouched, as agreed. The `BringIntoViewSpec` pivot
  and a TV hero/Continue-Watching row remain P3 and need your explicit approval.

### Verification available without a device

- `tools/static_checks.py` over the changed files: 0 hard findings (it caught the missing
  `HomeCategory` import and four unresolved `R.string` references during this work).
- `PlaylistRefreshPolicyTest` still passes its 11 cases; no new unit test covers the hero, because
  `heroVod` needs a Room database and the slide builder needs an Android `Context`.
- The on-device script below is unchanged and is the acceptance path.
