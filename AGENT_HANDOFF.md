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
| Branch tip | *(this push)* *fix: live preview after Back, larger pane, Netflix VOD seek* |
| Pushed? | yes, to `origin/arena/01a01aa3-novaiptv` |
| Last user request | After Back from live, next channel OK must start preview not skip to fullscreen. Bigger preview. VOD: L/R seek, hold = Netflix scrub, Up/Down/OK open controls. Remove Multi-view and TV Guide from VOD options. |
| Last known compile | `211e622` preview-handoff + `KindCountRow` were pushed; **user has not confirmed assembleDebug yet.** Icon change is resources-only (PNG + background color). |

Recent commits (newest first):

```
fix: live preview after Back, larger pane, Netflix VOD seek
5f15929 feat: TV seek scrub and live/VOD player profiles
ad56fc3 docs: player plan for live/VOD profiles and TV seek
616a0ac feat: professional TV banner and launcher N-mark
211e622 fix: live preview keeps sound and expands to fullscreen
```

---

## 4. Product (one paragraph)

Android TV IPTV **player** (not a content provider). Compose + `androidx.tv` + Media3 + Hilt + Room + Paging 3. Three-pane Home: categories, folders, content. Live / Movies / Series, Xtream + M3U, EPG, recordings, multi-view, parental PIN, TMDB artwork.

---

## 5. Open items / likely next user reports

1. **Confirm latest build** — last compile failures (`beyondBoundsItemCount`, `distinctUntilChanged`, `KindCountRow`) were fixed. Preview/sound change and new TV icon are untested on device. If the TV home still shows the old crude “NOVA” vector, uninstall/reinstall — launchers cache banners.
2. **Live preview still black / no sound / Back kills preview** — if user still sees this after `211e622`, inspect `PlayerManager` handoff (`beginPreviewHandoff`, `tryPromotePreview`, `returnLiveToPreview`) and `PlayerView` surface attach. Do **not** call `clearVideoSurface()` during promote. Do **not** `stopMain()` on Back for live.
3. **Update now overlay** — restored as a blocking dialog with Live TVs / Movies / Series `x/y`. Xtream gets counts as each API returns and during chunked save. M3U only splits after parse.
4. **Hold-Down crash** on Adaptive poster grid — hardened (`items[idx]` not `peek`, 80ms D-pad throttle, `runCatching`). May still fire if paging get() races during append.
5. **Trailer** needs TMDB key + YouTube on the TV.
6. User is open to follow-up ideas (letter jump, Continue Watching row, resume-from-preview after Back for the *same* channel is now intended behavior).
7. **TV-test seek + profiles** — tap/hold Right on a movie, drag the bar, confirm live does not seek, confirm Settings → Player shows Live vs Movies groups.
8. Phase C leftovers: next-episode Media3 preload, tunneled playback, external player “VOD only”.

Do **not** re-implement already-shipped items unless the user says they are still broken.

---

## 6. Shipped behavior (do not regress)

- **160-poster freeze:** `PagedVodPane` must use `items[idx]` (get), never `peek()`, or paging never appends. `pageSize=160`, `initialLoadSize=320`, `prefetchDistance=160`, `maxSize=UNBOUNDED`. Coil prefetch of upcoming poster URLs.
- **Search Back:** non-blank query keeps the field; hide IME; refocus posters. Clear (X) closes field.
- **Chrome 3-stage:** `chrome` saveable `"main"` \| `"folders"` \| `"content"`. MAIN = full category labels. FOLDERS = 72.dp icon rail + groups. CONTENT = both left panes hidden. Content Back/left-edge → folders. Folders Back → main.
- **Poster-only top bar:** `showBrand=false` when `chrome=="content"`. Headline only on content chrome: `"${folder}  ·  $pos / $total"` for Live **and** Movies/Series. Bold. Clock hidden on content chrome.
- **Folder name must not show** when focus is on category or folder list.
- **Sharp / square focus:** `focusHighlight` default `cornerRadius = 0.dp`. Posters clipped square. Rating badge `BottomStart` above progress bar.
- **Trailers:** TMDB videos → YouTube. Detail Trailer button.
- **Artwork fill:** no 500 cap. `ArtworkEnrichWorker` must **not** `setForeground` (that was the TV top-right spinner). In-app top-bar chip while `artworkStatus.running`. **No duplicate GlassPanel overlay** for artwork.
- **Update now:** blocking Dialog while `ImportProgress.active`; counts Live/Movies/Series; last message also on Playlists pane via `PlaylistImporter.syncProgress`.
- **Exact folders:** `pagedVod` uses `genresCsv = ?` not LIKE. “All” uses `vodCount` not `sumOf` folder counts.
- **Compose BOM:** `LazyVerticalGrid` has **no** `beyondBoundsItemCount` on this project. Do not add it.
- **Import `kotlinx.coroutines.flow.distinctUntilChanged`** if using `snapshotFlow { }.distinctUntilChanged()`.
- **TV icon:** Android TV home row uses **banner** `android:banner="@drawable/tv_banner"` (320×180 dp PNGs in `drawable-*dpi`). Square `android:icon="@mipmap/ic_launcher"` is adaptive XML → `ic_launcher_foreground.png` (N-mark) + `ic_launcher_background.xml` (`#05060B`). **Same resource name cannot be XML and PNG** — do not restore `drawable/tv_banner.xml` or `drawable/ic_launcher_foreground.xml`.
- **Seek:** VOD/catch-up/recordings only. Hold D-pad L/R ≥350ms ramps a ghost thumb; `seekTo` only on key-up. Live stays non-seekable. Do not call `player.seekTo` on every hold tick.
- **Live vs VOD profiles:** one ExoPlayer. `liveBufferSize` / `liveAfr` / `liveTargetOffsetMs` vs `bufferSize` / `afr`. Rebuild main player when kind switches. Preview handoff still live-only.
- **Never call `mainPlayer()` from the position ticker or PlayerView factory** — that recreates a fullscreen decoder after Back and blocks the next live preview. Use `attachablePlayer()`. `returnLiveToPreview()` must `budget.adoptPreviewFromFullscreen()`.
- **VOD keys:** Left/Right always seek (tap = step, hold = Netflix scrub bar). Up/Down/OK open the control overlay. Do not open overlay on seek. VOD options sheet has no Multi-view / TV Guide.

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
| `ui/home/HomeViewModel.kt` | Category/group, paging requests |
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
| `ui/vod/VodScreens.kt` | Detail + Trailer. Paren count may be `-2` vs `(` — pre-existing, strings/comments; braces should match |
| `app/src/test/.../ImportProgressTest.kt` | Kind-count message tests |

User Studio compile errors that already happened (and the fix):

```
FocusKit.kt: No parameter with name 'beyondBoundsItemCount'
HomeScreen.kt: Unresolved reference 'distinctUntilChanged'
SettingsScreen.kt: Unresolved reference 'KindCountRow'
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
