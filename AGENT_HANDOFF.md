# AGENT_HANDOFF — NovaIptv

**Read this first in a new chat.** It is the live memory for Arena AI agents.
Update it at the end of every session (or after a batch of user-facing fixes)
and commit + push with the code. Chat history and tokens do **not** survive.

Today’s date: **2026-08-30**. Identity: helpful agent on Arena.ai.

---

## 1. How to start a new session

Paste this as the first user message (or tell the agent to read this file):

> Read `AGENT_HANDOFF.md` at the repo root. Continue from the Current tip and
> Open items. Work only on branch `arena/01a043a2-novaiptv`. Do not switch
> branches. After code changes, commit and `git push origin arena/01a043a2-novaiptv`.
> Then update this file.

Also tell the user:

```
git checkout arena/01a043a2-novaiptv
git pull origin arena/01a043a2-novaiptv
```

Studio path: `C:\Users\Raja\Documents\GitHub\NovaIptv`

Player architecture (do not re-plan): `PLAYER_IMPL_PLAN.md`.

---

## 2. Repo / session rules (do not violate)

| Item | Value |
|---|---|
| GitHub | `R766746/NovaIptv` |
| Package | `com.nova.iptv` |
| **Session branch** | `arena/01a043a2-novaiptv` — **never** switch, create, or push any other branch |
| `main` | still `2fe4e28` “project copy” — user must **not** checkout `main` for these fixes |
| Sandbox | `/home/user/NovaIptv` — **no JDK / Android SDK**. Static review + git push only. Cannot run Gradle here. |
| Compile | happens on the user’s Windows Android Studio |
| Push | `git push origin arena/01a043a2-novaiptv` after every user-facing fix |
| Do not commit | `gradlew` mode-only changes, `local.properties`, API keys, `image-search/` |
| Sandbox git gotcha | working tree can silently reset to `30f33bf`. Recover with `git fetch origin arena/01a043a2-novaiptv && git reset --hard FETCH_HEAD` then implement only the new delta |

Stack: Compose + `androidx.tv` + Media3 **1.5.1** + Hilt + Room + Paging 3. Compose BOM `2024.12.01`. AGP 9.3.2 / Kotlin 2.4.10 / KSP 2.3.11 / JDK 21 (Windows validation required).

---

## 3. Current tip (update this every push)

| Field | Value |
|---|---|
| Branch tip | `5685846` *Show provider fallback before online catalog completes* |
| Pushed? | yes, to `origin/arena/01a043a2-novaiptv` |
| Last user request | Redesign For You as Movies/Series-only TMDB-inclusive browsing with ten generic category tabs and visible provider availability dots. |
| Last known compile | **Not verified:** Arena has no JDK/Android SDK. `./gradlew` is not executable here; `bash ./gradlew :app:testDebugUnitTest --no-daemon` stops with `JAVA_HOME is not set and no 'java' command could be found`. Windows validation is still required from `C:\Users\Raja\Documents\GitHub\NovaIptv`. |

Recent commits (newest first):

```
5685846 Show provider fallback before online catalog completes
b8740ea Tighten TMDB provider title matching
b775d82 docs: record For You catalog redesign
22ec711 Redesign For You with TMDB catalog categories
720279e docs: require JDK 21 for the current Gradle build
ed49371 docs: record For You assembly bottleneck
820fd62 Speed up For You recommendation assembly
5d5af3e Keep For You refresh from being cancelled
4be4799 Avoid cancelling active For You refreshes
733ac98 Stabilize For You refresh lifecycle
ce6d827 Fix For You shelves stuck loading
3d469f0 docs: correct Windows checkout path
3b36e39 Harden For You error rendering
34a21f0 docs: record For You validation status
df8856a Build playlist-scoped For You recommendations
5a00750 Fix catalog sort persistence
476dfaf docs: record fast-forward ANR fix
fcc9a80 Fix fast-forward playback ANR
0f411a6 docs: record movie seek crash fix
3cc49b3 fix: ignore seek input while movie loads
0cc421f docs: update live playback handoff
8af166f fix: recover stalled live streams
df02bd9 fix: protect pending Home focus restore
d938685 docs: update focus fix handoff
eeb368c fix: retain Home category and return focus
ac87f0e fix: keep Search reachable with Up after content is focused
2fe4e28 project copy
```

This branch is ahead of `main` `2fe4e28`.

---

## 4. Product (one paragraph)

**Vesper** (listing/launcher). Package still `com.nova.iptv`. Android TV IPTV **player** (not a content provider). Three-pane Home: categories, folders, content. Live / Movies / Series, Xtream + M3U, EPG, recordings, multi-view, parental PIN, TMDB artwork, in-app trailers, OpenSubtitles for VOD. Dusk theme + champagne gold `#C9A36A`.

---

## 5. Open items / likely next user reports

1. **For You Windows validation:** pull `5685846`, then run `gradlew.bat :app:testDebugUnitTest` and `:app:assembleDebug` from `C:\Users\Raja\Documents\GitHub\NovaIptv`. The Arena sandbox has no JDK/Android SDK, so Kotlin, Room/KSP, TV focus, and D-pad behavior remain unverified here. Windows validation must use the branch tip.
2. **For You device QA:** verify active-playlist switching, ten category tabs for Movies and Series, TMDB-only cards, green/red poster dots, external-title inspection, left-edge focus restoration, parental behavior, and that red-dot cards never enter provider detail/playback. With no TMDB key or when the network is unavailable, the ten shelves should use the local provider fallback. Debug builds log phases under `RecommendationsVM`. A quick provider snapshot is published before the complete VOD availability index and TMDB calls finish, so a slow catalog keeps showing usable shelves instead of the timeout error. The complete snapshot still corrects availability for titles beyond the first page; watch the 20-second timeout on very large playlists.
3. **Batch 7:** Listing/launcher is **Vesper** (package still `com.nova.iptv`). Gold dusk theme. User **must** have `tmdbApiKey=` in real `local.properties`. Host `docs/privacy.html` (GitHub Pages `/docs`). Upload `store/` graphics. Console leftovers: Data Safety, FGS video, legal M3U. Existing installs keep old blue accent until they pick gold in Appearance or Reset settings. Never commit keys.
4. **Letter jump** in Movies/Series — next catalog win. Not started.
5. **EPG empty on some channels** — only if the provider has no listings. Do not re-do short-EPG unless it regressed after `a7756da`.
6. **Hold-Down ANR** — posters got `00715b5`. User then ANR'd **scrolling Live**. Cause: live `onFocus` wrote `returnChannelId` via `var by` every D-pad move, recomposing HomeScreen + PreviewPane SurfaceView, restarting restore LaunchedEffect, and decoding logos/EPG. New fix: `onLiveFocus` only writes `focusedContentIndex.intValue`, logos/EPG gated like posters, live list `dpadRepeatMs=120`. Retest hold-Down on All Channels (preview on and off). If it still ANRs, paste ActivityManager ANR + traces.
7. **Skip intro / skip sponsors** — user said leave it.
8. **For You layout:** Live TV recommendations and filters are removed. Movies and Series remain the content filters, Continue Watching remains a provider-only utility filter, and each media filter has ten generic online/local-fallback category tabs.

Do **not** re-implement already-shipped items unless the user says they are still broken.

User confirmed working: overlay Left/Right focus (`332dc4d`), Continue Watching + live EPG (`a7756da`), trailers (“it works good. someyime it buffer but it works”).

---

## 6. Shipped behavior (do not regress)

- **160-poster freeze:** `PagedVodPane` must use `items[idx]` (get), never `peek()`. `pageSize=160`, `initialLoadSize=320`, `prefetchDistance=160`, `maxSize=UNBOUNDED`.
- **Search Back:** non-blank query keeps the field; hide IME; refocus posters. Clear (X) closes field.
- **Chrome 3-stage:** `chrome` saveable `"main"` | `"folders"` | `"content"`. MAIN = full category labels. FOLDERS = 72.dp icon rail + groups. CONTENT = both left panes hidden.
- **Poster-only top bar:** `showBrand=false` when `chrome=="content"`. Headline `"${folder}  ·  $pos / $total"` lives in `FolderPosHeadline` via `NovaTopBar.headlineContent` so D-pad does not recompose HomeScreen. Clock hidden on content chrome (`showClock = chrome != "content"`). Folder name hidden when focus is on category/folder list.
- **Live hold-Down ANR:** do **not** write `returnChannelId` / `returnChannelIndex` in live `onFocus`. Only on OK (`onWatch`). Use remembered `onLiveFocus` → `focusedContentIndex.intValue` + `focusChannel`. `PagedChannelPane` keys are `"ch-$idx"` only. Gate logos/EPG with the same AtomicBoolean as posters. `TvLazyColumn` now has `dpadRepeatMs` (live list 120L; category/group keep 48L).
- **Poster hold-Down ANR:** do **not** write the folder position with `var focusedContentIndex by rememberSaveable`. Use `val focusedContentIndex = rememberSaveable { mutableIntStateOf(-1) }` and `focusedContentIndex.intValue = …`. Live `onFocus` must assign `.intValue` or it will not compile. Do **not** restore Coil prefetch-on-hold. Do **not** restore `GridCells.Adaptive` on the paged poster grid (`Fixed` 7/6/5, keys `"vod-$idx"` only, `dpadRepeatMs = 120L`). Do **not** pause Coil with snapshot `loadImages` / `repeatCount > 0` — Fire TV hold is often `repeatCount=0`, and unmounting AsyncImage ANRs worse. Use an `AtomicBoolean` gate closed in `onPreviewKeyEvent` on every directional KeyDown; `PosterCard` latches `showImage` so already-decoded posters stay mounted. Resume after ~250ms idle via `resumeImagesTick`. `FocusKit.limitDpadRepeatRate` must throttle **all** directional KeyDowns, not only `repeatCount != 0`.
- **Sharp / square focus:** `focusHighlight` default `cornerRadius = 0.dp`.
- **Trailers:** TMDB YouTube keys (up to 3) in a short-lived IFrame WebView. Error **152-4** = embed blocked; **do not extract YouTube** (no Invidious/Piped/yt-dlp). Fall through to official iTunes `previewUrl`, then the official YouTube watch page (or a `{title} official trailer` search if there is no video id). `AndroidView.onRelease` owns destroy; DisposableEffect only drops refs (`93b0713`). `releasePreview()` before opening.
- **Online subtitles:** Official `https://api.opensubtitles.com/api/v1` only. Player sheet lists **all** ranked hits (up to 6) and scrolls so every row is focusable — do not `take(4)` again. **Do not scrape unofficial sites.** One app consumer key from real `local.properties` `openSubtitlesApiKey=` → `BuildConfig.OPENSUBTITLES_API_KEY`. Settings `openSubtitlesKey` is an optional override. Optional username/password raises download quota (~5/day anonymous, ~20/day free login). Cache SRT under `cacheDir/subs/{fileId}.srt`. Search movies by `tmdb_id`; series by `parent_tmdb_id` + season/episode. Sideload via `PlayerManager.setSideloadedSubtitle`. User-Agent `Vesper v1.0.0`.
- **Artwork fill:** no 500 cap. `ArtworkEnrichWorker` must **not** `setForeground`. In-app top-bar chip only.
- **Update now:** blocking Dialog while `ImportProgress.active`; `KindCountRow` must exist in `SettingsScreen.kt`.
- **Exact folders:** `pagedVod` uses `genresCsv = ?` not LIKE.
- **Compose BOM:** `LazyVerticalGrid` has **no** `beyondBoundsItemCount`. Import `kotlinx.coroutines.flow.distinctUntilChanged` if using `snapshotFlow { }.distinctUntilChanged()`.
- **TV icon:** banner `android:banner="@drawable/tv_banner"` (PNG). **Same resource name cannot be XML and PNG** — do not restore `drawable/tv_banner.xml` or `drawable/ic_launcher_foreground.xml`.
- **Stream HTTP headers:** each ExoPlayer has its own `OkHttpDataSource.Factory`. Never share `setDefaultRequestProperties` across preview / multi-view / main. Retry uses last headers, not `emptyMap()`. Recording copies UA/Referer onto every request.
- **Xtream URLs:** Room stores credential-free paths (`/live/$id.ts`, `xmltv.php`). Inject user/pass from the vault at play/EPG time via `XtreamUrls`. `creds(type, user, pass, portal="")` — portal is required by `PlaylistRepository.loadCreds`. `playable()` injects into the stored host first; rebuilds from portal only when the stored URL is relative/blank. OpenSubtitles password is vault-only, not DataStore. Do not persist `$root/live/$user/$pass/...` again. `saveVodDetails` must write **storedEpisodes**, not the original list.
- **Seek / live-VOD profiles / next-episode / tunneling / external VOD:** see `PLAYER_IMPL_PLAN.md`. Summary landmines: do **not** `clearVideoSurface()` on promote; do **not** `stopMain()` on live Back; never call `mainPlayer()` from the position ticker or PlayerView factory — use `attachablePlayer()`. `returnLiveToPreview()` must `budget.adoptPreviewFromFullscreen()`. Media3 1.5: `player.preloadConfiguration = ExoPlayer.PreloadConfiguration(5_000_000L)` after `build()`, **not** `Builder.setPreloadConfiguration`. `setTunnelingEnabled` is on `DefaultTrackSelector.Parameters.Builder`, **not** `TrackSelectionParameters.Builder`. Do **not** set `overlay = true` in `setScrubFraction` / `beginScrub` (0-width seek bar crash). `seekTo`/`seekBy` must ignore `STATE_IDLE` and use `runCatching`.
- **Continue Watching:** folder in Movies/Series groups stays. Do **not** put a Continue Watching row on top of All. `recordWatch` must merge and keep position when the new row has `positionMs == 0`. Do not write a zero-progress VOD row from `PlayerViewModel.bind()`. Moshi must include `XtreamFlexibleStringAdapter`.
- **For You recommendations:** the Home rail keeps the For You category; its middle pane contains All, Movies, Series, and Continue Watching filters—no Live TV shelf or filter. Movies and Series expose ten generic top tabs: Trending, Top 10, Popular, New & Airing, Action, Comedy, Drama, Thriller, Sci-Fi, and Horror. TMDB popular/top-rated/trending/now-airing/discover endpoints can create cards even when a title is absent from the active provider. Every poster carries a green or red provider-availability dot; red-dot cards open an online detail/info dialog and never enter the provider route. A full active-playlist VOD snapshot backs exact TMDB-id/title matching, while local provider shelves fill offline/API-failure cases. History remains playlist-scoped and series episode history resolves to the parent series; preserve focus restoration, PIN flow, and the refresh timeout/error handling.
- **ArtworkTitle (Batch 6):** `withoutLanguage` strips bare `(19|20)xx` after `clean()`. `variants()` must not re-add `raw` when `quality` still matches (`1080p`, `HEVC`, …).
- **Catalog dates:** Settings playlists show `lastUpdate`. Movie/series posters show `ReleaseDates.label(releaseMs, year)` as a badge + caption (`Upcoming · d MMM yyyy` when the date is in the future). Series detail shows the next future `airMs` and per-episode dates. Room **v4**: `vod.releaseMs`, `episodes.airMs`. Keep `MIGRATION_3_4`.
- **Recording (Batch 5):** `reconcileOrphans()` on app start. Overlapping schedule returns `busy`. Service must **not** `cancelAndJoin` a second live record and must **not** `job.cancel()` on Stop — only cancel the HTTP call so the writer can flush and write COMPLETED (`updateIfPresent` uses `NonCancellable`). Encrypted HLS (`#EXT-X-KEY`) fails and deletes the empty file. `hasSpace` uses the SAF volume when `recTreeUri` is set. No Room v5.
- **Live/poster restore:** `restoreHere = pendingFocusIndex == idx` only — never `|| id == restoreFocusId`. Do not set `returnChannelId` on preview-only OK (only second OK / fullscreen). Restore LaunchedEffect keys are `restoreFocusId, restoreFocusIndex, screenResumeTick` — **not** paging `itemCount`. Pass restore IDs only when `return*ListKey` matches `"${category}:${groupId}"`. `remember(listKey)` for pending index, lastFocused, grid/list state. PagedChannelPane logo gate local is `resumeTick`; the Home resume parameter is `screenResumeTick` (name clash). Preview `PlayerView` must be `FOCUS_BLOCK_DESCENDANTS`. Toolbar Search `canFocus` only when content has focus (or search/sort is open). **Never** wrap `PagedChannelPane` in a local `@Composable` lambda — a new lambda identity remounts the list on every Home recompose (preview/EPG) and snaps hold-Down back to the start. Use `HomeLiveChannels` + `key(listKey)`. Register `outfit_variable` **once** in `NovaFontFamily` (duplicate Normal+Medium crashed splash on some TVs).
- **Home category/return focus:** CategoryPane attaches the shared category requester to the selected row and reclaims the clicked row before changing category state; GroupPane and the shared `dpadClickable` also promote pointer clicks to focus. Do not clear a live/VOD return ID from the outgoing focus callback; consume it only after Home resumes so Detail/Player navigation cannot lose the target. Locked-channel PIN playback carries the original Paging index.
- **Live stream recovery:** PlayerManager uses a per-player OkHttp factory, Medium live buffering by default, and bounded reconnect backoff for live playback errors or `STATE_ENDED` (including Home preview). Cancel retries when changing/releasing players; do not retry VOD/decoder errors forever.
- **Catalog sort persistence:** Movie, Series, and Live have independent `CatalogSort` values in `AppSettings`/DataStore. Home must initialize each toolbar from `state.settings` and `HomeViewModel` must restore from `loadedSettings.filterNotNull().first()`, not the temporary default emitted by `settings`. Keep `rememberSaveable` keyed by the corresponding saved sort so the real DataStore value replaces the startup placeholder. Changing a sort persists it through `updateMovieBrowser`, `updateSeriesBrowser`, or `updateLiveBrowser`. Fix `5a00750` compiled, passed debug unit tests, and was installed on the Stream TV.
- **Fast-forward playback ANR (confirmed fixed):** The exit was an input-dispatch ANR, not a seek exception. Five captured ANR traces had the main thread materializing the full Xtream VOD catalog in `PlaylistRepositoryImpl.vod` (`XtreamUrls.playable/fileExt`) while playback was open. `DetailViewModel.load` must use the bounded `similarVod` Room query; never restore `repo.vod(...).first()` for related titles. Keep `.flowOn(Dispatchers.Default)` on the full VOD transformation. Also keep the seek-on-load guard: PlayerScreen consumes seek keys until duration is known, controls stay disabled during preparation, and PlayerViewModel resets duration/cancels scrub on bind. Fix `fcc9a80` compiled, passed all debug unit tests, was installed on the affected Stream TV, and the user confirmed hold-Right now works.
- **TV PIN:** `PinDialog` is a D-pad number pad (focus digit 1, not Cancel). Do not restore the 1.dp hidden `BasicTextField`. `setPin` hashes with UUID salt and sets `parentalEnabled = true`. Enable PIN with blank hash opens Set PIN.
- **HomeScreen.kt** after edits: check `{`/`}` counts. AssignEpgDialog historically grows trailing junk — truncate at first complete `FocusButton(...cancelFocus)` ending. PlayerViewModel same risk — truncate at first complete class end. `key { }` is **not** ColumnScope — never `Modifier.weight` inside `key`. Use `fillMaxSize()` or wrap `key` in a `Box(Modifier.weight(1f))`.

---

## 7. Live preview / player (fragile — read `PLAYER_IMPL_PLAN.md` before touching)

Preview and fullscreen used to be **two ExoPlayers**. Promote now **reuses the preview decoder**.

| Symptom | Cause | Fix |
|---|---|---|
| Preview muted | `volume = 0f` | volume 1, audio focus on |
| Fullscreen: sound, black video | `clearVideoSurface()` during promote | never clear surface on promote |
| Back kills preview | `stopMain()` + `releaseMain()` on dispose | `returnLiveToPreview()`; skip release if preview exists |

Home: first OK on a live row starts preview; second OK on **that same** channel expands.

---

## 8. Map of files that matter

| File | Why |
|---|---|
| `ui/home/HomeScreen.kt` | Chrome, poster grid, live list, PreviewPane. ~1973 lines. Brace-check after edits. |
| `ui/home/HomeViewModel.kt` | Category/group, paging, short-EPG, continue-watching, and persisted per-catalog sort |
| `ui/home/RecommendationsViewModel.kt` | Active-playlist history, complete provider availability index, ten TMDB category feeds per kind, external cards, and local fallback shelves |
| `data/local/dao/Daos.kt` / `data/playlist/PlaylistRepository.kt` | Playlist-scoped recommendation history query and fake repository fixture support |
| `data/local/SettingsRepository.kt` / `domain/model/AppSettings.kt` | Durable app preferences, including independent Movie/Series/Live sort choices |
| `data/player/PlayerManager.kt` | Preview handoff, profiles, sideload, tunneling, preload. Per-player OkHttp factory — no shared header map. |
| `data/player/StreamHeaders.kt` | Immutable UA/Referer snapshots |
| `ui/player/PlayerScreen.kt` | Fullscreen; Back must demote live |
| `ui/player/PlayerViewModel.kt` | Bind, seek, next-episode, OpenSubtitles |
| `ui/player/SeekController.kt` / `PlayerSeekUi.kt` | Hold-to-scrub math + bar |
| `data/player/OpenSubtitles.kt` + `data/remote/OpenSubtitlesApi.kt` | Official OS search/download/login |
| `ui/vod/TrailerOverlay.kt` / `TrailerEmbed.kt` / `data/player/TrailerSource.kt` | In-app trailers |
| `ui/settings/SettingsScrayer/TrailerSource.kt` | In-app trailers |
| `ui/settings/SettingsScreen.kt` | `KindCountRow` must exist. Player + OS rows |
| `app/build.gradle.kts` | `tmdbApiKey` / `openSubtitlesApiKey` from **real** `local.properties` |
| `local.properties.example` | Template only. Gradle ignores it. Do not replace `local.properties` with it. |
| `data/playlist/PlaylistImporter.kt` / `PlaylistRepository.kt` | Import counts + paging. Xtream URLs redacted in Room. Full VOD mapping stays off-main; related titles use bounded `similarVod`. |
| `data/local/dao/Daos.kt` | `VodDao.similar` is the bounded related-title query used by Detail; do not replace it with a full catalog flow. |
| `data/playlist/XtreamUrls.kt` | Persist `/live/$id.ts`; inject vault password at play/EPG |
| `PRE_RELEASE_REVIEW.md` / `RELEASE_PLAN.md` | Final Play report + sequenced batches |
| `STORE_NAMES.md` | Play title collision check |
| `data/remote/ArtworkEnrichWorker.kt` | **no** `setForeground` |
| `nav/FocusKit.kt` | `focusHighlight` radius 0. No `beyondBoundsItemCount` |
| `PLAYER_IMPL_PLAN.md` | Player architecture + remaining player work |

User Studio compile errors that already happened (and the fix):

```
FocusKit.kt: No parameter with name 'beyondBoundsItemCount'
HomeScreen.kt: Unresolved reference 'distinctUntilChanged'
HomeScreen.kt: live onFocus must use focusedContentIndex.intValue = index
  (val MutableIntState — assignment without .intValue does not compile)
Components.kt: LiveGuideChannelRow must take canLoadImage if ChannelRow passes it
SettingsScreen.kt: Unresolved reference 'KindCountRow'
PlayerManager.kt: Unresolved reference 'setPreloadConfiguration'
  → player.preloadConfiguration = ExoPlayer.PreloadConfiguration(5_000_000L)
Pull abort: local changes to local.properties.example
  → git checkout -- local.properties.example && git pull
```

---

## 9. User environment

- Windows, Android Studio, path above
- They build `:app:assembleDebug` locally
- They often paste the full Gradle failure — jump to the `e:` Kotlin lines
- They say “ask me if you have any question”
- They want git updated after every fix
- If they paste a consumer key, **never commit it**

---

## 10. How to keep this file useful (next agent)

After **each** batch of work, before you stop:

1. Set **Current tip** to the new hash + subject.
2. Move finished work into **Shipped**; leave only real unknowns in **Open items**.
3. If you learned a compile/API landmine, add it to section 6 or 8. Player landmines also go in `PLAYER_IMPL_PLAN.md`.
4. Commit the markdown **with** the code (or immediately after) and push.

Keep this file under ~400 lines. Do not dump stack traces. Do not duplicate `ANALYSIS.md` / `PERFORMANCE.md`. Older plans describe `main` at `2fe4e28`. Trust **this file + `PLAYER_IMPL_PLAN.md` + git log on this branch**.

---

## 11. Optional: start every Arena chat with a stub

```
Read AGENT_HANDOFF.md. Fix: <one sentence>.
Pull/push branch arena/01a043a2-novaiptv only.
```
