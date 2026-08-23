# AGENT_HANDOFF — NovaIptv

**Read this first in a new chat.** It is the live memory for Arena AI agents.
Update it at the end of every session (or after a batch of user-facing fixes)
and commit + push with the code. Chat history and tokens do **not** survive.

Today’s date in the original session: **2026-08-20**. Identity: helpful agent on Arena.ai.

---

## 1. How to start a new session

Paste this as the first user message (or tell the agent to read this file):

> Read `AGENT_HANDOFF.md` at the repo root. Continue from the Current tip and
> Open items. Work only on branch `arena/01a01aa3-novaiptv`. Do not switch
> branches. After code changes, commit and `git push origin arena/01a01aa3-novaiptv`.
> Then update this file.

Also tell the user:

```
git checkout arena/01a01aa3-novaiptv
git pull origin arena/01a01aa3-novaiptv
```

Studio path: `C:\Users\raja_\Documents\GitHub\NovaIptv`

---

## 2. Repo / session rules (do not violate)

| Item | Value |
|---|---|
| GitHub | `R766746/NovaIptv` |
| Package | `com.nova.iptv` |
| **Session branch** | `arena/01a01aa3-novaiptv` — **never** switch, create, or push any other branch |
| `main` | still `2fe4e28` “project copy” — user must **not** checkout `main` for these fixes |
| Sandbox | `/home/user/NovaIptv` — **no JDK / Android SDK**. Static review + git push only. Cannot run Gradle here. |
| Compile | happens on the user’s Windows Android Studio |
| Push | `git push origin arena/01a01aa3-novaiptv` after every user-facing fix |
| Do not commit | `gradlew` mode-only changes |
| Sandbox git gotcha | working tree can silently reset to `30f33bf`. Recover with `git fetch origin arena/01a01aa3-novaiptv && git reset --hard FETCH_HEAD` then implement only the new delta |

---

## 3. Current tip (update this every push)

| Field | Value |
|---|---|
| Branch tip | *(this push)* *fix: read OpenSubtitles key from real local.properties* |
| Pushed? | yes, to `origin/arena/01a01aa3-novaiptv` |
| Last user request | “OpenSubtitles is not configured” after they pasted a key. They edited `local.properties.example`. |
| Last known compile | Sandbox cannot run Gradle. Static review after this fix. |

Recent commits (newest first):

```
*(this push)* fix: read OpenSubtitles key from real local.properties
9a273de docs: refresh agent handoff
8cfe4f2 fix: clarify missing OpenSubtitles key message
e835985 fix: one OpenSubtitles app key, optional user login
```

---

## 4. Product (one paragraph)

Android TV IPTV **player** (not a content provider). Compose + `androidx.tv` + Media3 + Hilt + Room + Paging 3. Three-pane Home: categories, folders, content. Live / Movies / Series, Xtream + M3U, EPG, recordings, multi-view, parental PIN, TMDB artwork.

---

## 5. Open items / likely next user reports

1. **OpenSubtitles key** — Gradle reads project-root `local.properties`, **not** `local.properties.example`. User must APPEND `openSubtitlesApiKey=...` to the real file (keep existing `sdk.dir`), then **Clean + Rebuild**. Settings → Player can paste an override if the build has no key. Never commit the key.
2. **Letter jump** in Movies/Series — next catalog win.
3. **EPG still empty on some channels** — only if the provider has no listings. Do not re-do short-EPG unless it regressed after `a7756da`.
4. **Hold-Down crash** on Adaptive poster grid — hardened, not reproduced here.

Do **not** re-implement already-shipped items unless the user says they are still broken.

---

## 6. Shipped behavior (do not regress)

- **160-poster freeze:** `PagedVodPane` must use `items[idx]` (get), never `peek()`, or paging never appends. `pageSize=160`, `initialLoadSize=320`, `prefetchDistance=160`, `maxSize=UNBOUNDED`. Coil prefetch of upcoming poster URLs.
- **Search Back:** non-blank query keeps the field; hide IME; refocus posters. Clear (X) closes field.
- **Chrome 3-stage:** `chrome` saveable `"main"` \| `"folders"` \| `"content"`. MAIN = full category labels. FOLDERS = 72.dp icon rail + groups. CONTENT = both left panes hidden. Content Back/left-edge → folders. Folders Back → main.
- **Poster-only top bar:** `showBrand=false` when `chrome=="content"`. Headline only on content chrome: `"${folder}  ·  $pos / $total"` for Live **and** Movies/Series. Bold. Clock hidden on content chrome.
- **Folder name must not show** when focus is on category or folder list.
- **Sharp / square focus:** `focusHighlight` default `cornerRadius = 0.dp`. Posters clipped square. Rating badge `BottomStart` above progress bar.
- **Trailers:** TMDB YouTube keys (up to 3) in a short-lived IFrame WebView. Error **152-4** = embed blocked; do **not** extract YouTube streams. Fall through to official iTunes `previewUrl` on a one-off ExoPlayer. Destroy WebView/player on close. `releasePreview()` first.
- **Online subtitles:** Official OpenSubtitles.com REST API only. **One app consumer key** in `local.properties` `openSubtitlesApiKey=` (like TMDB). End users do **not** each add a key. Optional OpenSubtitles username/password raises the daily download cap. Cache SRT under `cacheDir/subs`.
- **Artwork fill:** no 500 cap. `ArtworkEnrichWorker` must **not** `setForeground` (that was the TV top-right spinner). In-app top-bar chip while `artworkStatus.running`. **No duplicate GlassPanel overlay** for artwork.
- **Update now:** blocking Dialog while `ImportProgress.active`; counts Live/Movies/Series; last message also on Playlists pane via `PlaylistImporter.syncProgress`.
- **Exact folders:** `pagedVod` uses `genresCsv = ?` not LIKE. “All” uses `vodCount` not `sumOf` folder counts.
- **Compose BOM:** `LazyVerticalGrid` has **no** `beyondBoundsItemCount` on this project. Do not add it.
- **Import `kotlinx.coroutines.flow.distinctUntilChanged`** if using `snapshotFlow { }.distinctUntilChanged()`.
- **TV icon:** Android TV home row uses **banner** `android:banner="@drawable/tv_banner"` (320×180 dp PNGs in `drawable-*dpi`). Square `android:icon="@mipmap/ic_launcher"` is adaptive XML → `ic_launcher_foreground.png` (N-mark) + `ic_launcher_background.xml` (`#05060B`). **Same resource name cannot be XML and PNG** — do not restore `drawable/tv_banner.xml` or `drawable/ic_launcher_foreground.xml`.
- **Seek:** VOD/catch-up/recordings only. Hold D-pad L/R ≥350ms ramps a ghost thumb; `seekTo` only on key-up. Live stays non-seekable. Do not call `player.seekTo` on every hold tick. **Do not set `overlay = true` in `beginScrub`** — that opened the full overlay mid-hold and crashed (0-width `fillMaxWidth` + focus steal). Draw the bar with `BoxWithConstraints` / `width()`, never `fillMaxWidth(0f)`. Wrap `PlayerManager.seekTo` in `runCatching`. Never call `mainPlayer()` from the position ticker or PlayerView factory.
- **Live vs VOD profiles:** one ExoPlayer. `liveBufferSize` / `liveAfr` / `liveTargetOffsetMs` vs `bufferSize` / `afr`. Rebuild main player when kind switches. Preview handoff still live-only.
- **Tunneling:** `liveTunneling` / `vodTunneling` default **off**. Apply on `play()` / `zap()` / promote via `DefaultTrackSelector.Parameters.Builder.setTunnelingEnabled` (not `TrackSelectionParameters.Builder`). Preview and multi-view never tunnel; `returnLiveToPreview()` forces tunneling off.
- **External VOD only:** `externalPlayerVodOnly` hands MOVIE/SERIES to `openExternal` and pops the player (`leaveAfterExternal`). Live / catch-up / recordings stay in-app. If the external app is missing, bind falls through to ExoPlayer.
- **Live preview layout:** TiviMate-style **list left / 16:9 video right**. Do not put a thin banner preview above the list. `PreviewPane` is edge-to-edge 16:9 with overlay title. LIST EPG 3-column is disabled while preview is on (`simpleRow`).
- **VOD keys:** Overlay **hidden**: Left/Right seek (tap = step, hold = Netflix scrub). Overlay **shown**: Left/Right move focus between controls; seek bar (if focused) still scrubs. Up/Down/OK open the overlay. Do not open overlay on seek. VOD options sheet has no Multi-view / TV Guide.
- **Continue Watching:** `recordWatch` must merge and keep position when the new row has `positionMs == 0`. Do not write a zero-progress VOD row from `PlayerViewModel.bind()`. Series continue folder joins `episodes.seriesId`. Moshi must include `XtreamFlexibleStringAdapter` so numeric short-EPG timestamps parse.

---

## 7. Live preview / player (fragile — read before touching)

Preview and fullscreen used to be **two ExoPlayers**. Second OK restarted the stream (slow). Promote now **reuses the preview decoder**.

| Symptom user saw | Cause | Intended fix in `211e622` |
|---|---|---|
| Preview muted | `volume = 0f` on preview player | volume 1, audio focus on |
| Fullscreen: sound, black video | `clearVideoSurface()` during promote while a PlayerView was attached | never clear surface on promote; let PlayerView detach/attach |
| Back kills preview | `stopMain()` + `releaseMain()` on PlayerRoute dispose | `returnLiveToPreview()` demotes main → preview; skip release if preview exists |

Key APIs in `PlayerManager`:

- `beginPreviewHandoff()` — Home calls this **before** navigating to player for the already-previewed channel
- `tryPromotePreview()` — `play()` reuses preview as main if URL matches
- `returnLiveToPreview()` — Back from live; keeps decoder running
- `previewAlive` StateFlow — PreviewPane sets `view.player = null` when false so only one PlayerView owns the surface
- `attachablePlayer()` — `main ?: preview`, does **not** create a player

Home: first OK on a live row starts/selects preview; second OK on **that same** channel expands.

---

## 8. Map of files that matter

| File | Why |
|---|---|
| `ui/home/HomeScreen.kt` | Chrome stages, poster grid, live list, PreviewPane, top bar, search Back. Largest file. After edits, check `{`/`}` counts. AssignEpgDialog has historically grown trailing junk — truncate at first complete `FocusButton(...cancelFocus)` ending. |
| `ui/home/HomeViewModel.kt` | Category/group, paging, short-EPG prefetch, continue-watching resolve |
| `data/epg/XtreamEpgTime.kt` | Epoch seconds/ms + XMLTV/ISO short-EPG timestamps |
| `ui/components/Components.kt` | NovaTopBar (`showBrand`, headline Bold), PosterCard square + rating, FocusButton square, spinner `sizeIn` |
| `nav/FocusKit.kt` | `focusHighlight` default radius 0. `TvLazyVerticalGrid` has **no** beyondBounds param |
| `data/player/PlayerManager.kt` | Preview handoff / promote / demote |
| `ui/player/PlayerScreen.kt` | Fullscreen; Back must demote live, not `stopMain()` |
| `ui/settings/SettingsScreen.kt` | Update now overlay + `KindCountRow` (must exist). Playlists pane counts |
| `data/playlist/PlaylistImporter.kt` | Xtream parallel fetch + kind counts; persist reports Live/Movies/Series |
| `data/playlist/PlaylistRepository.kt` | `pagedVod` paging config; `saveImported(..., onKindProgress)` chunked vod insert |
| `domain/model/Models.kt` | `ImportProgress` kind counts + `userMessage()` / `countsLine()` |
| `data/remote/ArtworkEnrichment.kt` | Fill missing posters; status chip copy |
| `data/remote/ArtworkEnrichWorker.kt` | **no** `setForeground` |
| `core/util/CatalogFolder.kt` | Exact folder match |
| `ui/vod/VodScreens.kt` | Detail + Trailer button. Paren count may be `-2` vs `(` — pre-existing, strings/comments; braces should match |
| `ui/vod/TrailerOverlay.kt` | In-app YouTube IFrame WebView. Destroy on close. |
| `ui/vod/TrailerEmbed.kt` | Sanitized video id + IFrame HTML |
| `app/src/test/.../ImportProgressTest.kt` | Kind-count message tests |

User Studio compile errors that already happened (and the fix):

```
FocusKit.kt: No parameter with name 'beyondBoundsItemCount'
HomeScreen.kt: Unresolved reference 'distinctUntilChanged'
SettingsScreen.kt: Unresolved reference 'KindCountRow'
PlayerManager.kt: Unresolved reference 'setPreloadConfiguration'
  → Media3 1.5: player.preloadConfiguration = ExoPlayer.PreloadConfiguration(5_000_000L)
    (not ExoPlayer.Builder.setPreloadConfiguration)
```

---

## 9. User environment

- Windows, Android Studio, path above
- They build `:app:assembleDebug` locally
- They often paste the full Gradle failure — jump to the `e:` Kotlin lines
- They say “ask me if you have any question”
- They want git updated after every fix (`git pull origin arena/01a01aa3-novaiptv`)

---

## 10. How to keep this file useful (next agent)

After **each** batch of work, before you stop:

1. Set **Current tip** to the new hash + subject.
2. Move finished work into **Shipped**; leave only real unknowns in **Open items**.
3. If you learned a compile/API landmine (missing param, missing import), add it to section 6 or 8.
4. Commit the markdown **with** the code (or immediately after):

```
git add AGENT_HANDOFF.md
git commit -m "docs: refresh agent handoff"
git push origin arena/01a01aa3-novaiptv
```

Keep this file under ~400 lines. Do not dump full stack traces here. Do not duplicate ANALYSIS.md / PERFORMANCE.md.

**What this file is not:** a second product spec. Older plans (`ANALYSIS.md`, `PROJECT_IMPLEMENTATION_PLAN.md`, etc.) describe `main` at `2fe4e28`. Trust **this file + git log on this branch** over those.

---

## 11. Optional: start every Arena chat with a stub

If tokens are tight, the user can send only:

```
Read AGENT_HANDOFF.md. Fix: <one sentence>.
Pull/push branch arena/01a01aa3-novaiptv only.
```

That is enough for a new agent to recover context.
