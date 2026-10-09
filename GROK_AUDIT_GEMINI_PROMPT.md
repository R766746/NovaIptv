# PROMPT — implement the verified Grok-audit fixes (Vesper, `studio.vesper.player`)

> Copy everything between the `## PROMPT — copy from here` and `## PROMPT — copy to here`
> markers into your Gemini. It is self-contained.

## PROMPT — copy from here

You are fixing a verified set of bugs in the IPTV app **Vesper** (`studio.vesper.player`).
Repo: `C:\Users\Raja\Documents\GitHub\NovaIptv`, currently on `main` at `8a9a9f4`.
Two devices are connected via adb: a Samsung Galaxy S22 (phone) and an Onn 4K Android TV box.

Two reference docs exist on branch `arena/35b7944d-novaiptv` (full claim-by-claim verification
and the detailed plan). Read them first:
```powershell
git fetch origin arena/35b7944d-novaiptv
git show origin/arena/35b7944d-novaiptv:GROK_AUDIT_VERIFICATION_2026-10-08.md
git show origin/arena/35b7944d-novaiptv:GROK_AUDIT_IMPLEMENTATION_PLAN.md
```
Everything you need is also inlined below with file:line anchors — the docs are for detail.

## Rules

1. Work on a NEW branch `feature/grok-audit-fixes` off `main`. **Never push to `main`** — I merge.
2. **One commit per fix**, message prefixed with the fix ID (e.g. `fix(security): S1 ...`).
3. After every wave: `./gradlew :app:compileDebugKotlin testDebugUnitTest lintDebug` must be green,
   then `./gradlew :app:assembleRelease`. Fix fallout before moving on.
4. Smoke-test on BOTH devices via adb (install debug APK, launch, exercise the fixed path).
5. Update `STATUS.md` at the end of each wave.
6. Do NOT make product decisions alone — the two listed under "Decisions" below are yours to
   implement as written; anything else that smells like a product call, stop and ask me.
7. The app's own test suite, lint (0 errors), and both APK builds must stay green at every commit.

## Wave 1 — Security

**S1 — Pairing code on the LAN setup server** (`app/src/main/java/com/nova/iptv/data/network/mobilesetup/MobileSetupServer.kt`).
Today it binds all interfaces on plain HTTP with `Access-Control-Allow-Origin: *` and no auth —
anyone on the LAN can POST a playlist while the setup page is open. Fix: generate a 6-digit
one-time code when the server starts, expose it to the Add Playlist setup page UI
(`AddPlaylistScreen.kt` shows the URL — show the code next to it), require the code on every
POST (header `X-Setup-Code` or form field), return 403 otherwise. Also auto-stop the server
after ~10 minutes. Keep the change small and local to this file + the setup page.

**S2 — Stop logging upstream URLs in Cast** (`app/src/main/java/com/nova/iptv/data/cast/CastStreamGateway.kt:108`).
`Log.d(TAG, "Shared stream at $lanUrl for $upstreamUrl ...")` writes Xtream credentials to
logcat (R8 does not strip `android.util.Log`; `adb bugreport` can read it). Log kind + LAN url
only. Sweep the rest of `data/cast/` for any other URL/credential logging and fix likewise.

**S3 — Stalker MAC into the keystore vault** (`PlaylistImporter.kt:623` stores the MAC as
`playlist.username` in plain Room; Xtream passwords already use `data/local/PasswordVault.kt`,
see `PlaylistRepository.kt:278,286`). Store the MAC in the vault instead (add a MAC slot, e.g.
key `mac:<playlistId>`), leave `username` blank/placeholder. Add a one-time migration: on app
start (or first playlist load), for every STALKER playlist with a non-blank `username`, move the
value into the vault and clear the column. Verify: a copy of `nova.db` must no longer contain the
MAC.

**S4 — `profileable android:shell="true"` out of release** (`app/src/main/AndroidManifest.xml:80-81`).
Move the `<profileable>` element into `app/src/debug/AndroidManifest.xml` (create the file if
missing). Release builds must not be shell-profileable.

**S5 — Remove the S/G letter shortcuts** (`app/src/main/java/com/nova/iptv/nav/NovaNavHost.kt:213,216`).
The root `onPreviewKeyEvent` (KeyUp) maps `KEYCODE_G` → Guide and `KEYCODE_S` → Search with no
text-field guard, so typing a URL containing those letters navigates away. Delete the two letter
branches; keep `KEYCODE_GUIDE` and `KEYCODE_SEARCH` (dedicated keys are fine).

## Wave 2 — Correctness

**C1 — One parental gate on every play path.** Verified bypasses: search results
(`NovaNavHost.kt:281+` `onPlay → navigate(player)` ungated), channel up/down + number pad
(`PlayerViewModel.zap/digit → bind`, no lock check), long-press Watch
(`HomeScreen.kt:746-755` calls `onWatch(ch)` ungated), programme dialog Watch/Record
(`HomeScreen.kt:795-825` ungated), reminder/search/watch-next intents
(`NovaNavHost.kt:156-170`). Already gated (use as reference): TV home row OK
(`HomeScreen.kt:658,711` → `pinFor` PIN dialog) and phone Live
(`MobileLiveScreen` `isLocked`, `MobileNavHost.kt:171` gate). Implement a single gate
(e.g. `gate(channel) { play() }` built on `asLockSettings()` + `MobileParentalPolicy.isLocked`
+ the existing PIN dialog flow) and route ALL play paths through it — including phone Home and
the mobile search screen. A locked channel must never start playback from any path.

**C2 — Long-press Record is wired to `onDismiss`** (`HomeScreen.kt:1950`:
`add(stringResource(R.string.action_record) to onDismiss)`). Wire it to a real record action —
record the channel's now-playing programme via the existing `onRecordProgram(channel, program)`
path (or remove the row if channel-level record has no sensible target). Verify on device.

**C3 — Catch-up must never tune live TV** (`PlayerViewModel.kt:330-340`:
`url = catchupBuilder.build(...) ?: url`). If the builder returns null, show an error
(toast/dialog: "Archive unavailable for this channel") and do NOT play the live URL.

**C4 — One catch-up window source of truth.** Today: guide treats `catchupDays <= 0` as forever
(`GuidePolicy.kt:19` `Long.MAX_VALUE`), builder/drawer/player treat it as 7 days
(`CatchupUrlBuilder.kt:26`, `MiniEpgDrawer.kt:565`, `PlayerViewModel.kt:946`). Implement this
rule (it is the decision): `catchupDays <= 0` → catch-up NOT offered anywhere (guide greys it
out, player hides it); `catchupDays > 0` → that many days in guide, builder, drawer and player.
One shared constant/helper.

**C5 — Percent-encode catch-up credentials** (`CatchupUrlBuilder.kt:37-38` interpolates
`username`/`password` raw; `XtreamUrls.xmltv()` already percent-encodes via `enc()`). Use
`XtreamUrls.enc()` for user/pass in the timeshift URL and for the M3U template substitutions.
A password containing `/`, `&` or `#` must still replay.

**C6 — Round catch-up duration UP to whole minutes** (`CatchupUrlBuilder.kt:29` floors;
a 45:30 slot becomes 45 and clips the end). Use ceiling.

**C7 — Recordings: survive process death; no fake COMPLETED.**
`RecordingService` returns `START_NOT_STICKY` on every path (`:118-156`) with FGS type
`dataSync` (`AndroidManifest.xml:121`); `RecordingRepository.reconcileOrphans` (`:473-495`)
FINALIZEs stale rows via `completeIfActive` (`:310`), which marks `COMPLETED` whenever the
partial file is non-empty — so a killed recording looks successful. Fix: (a) `START_STICKY`;
(b) FGS type `mediaPlayback`; (c) when finalizing a row whose recording session is dead
(no active session — the orphan path), mark it `FAILED` (or add a `PARTIAL` status) unless the
service itself stopped it cleanly — only a clean stop may mark `COMPLETED`.

**C8 — Enforce the connection limit on preview and multi-view.** The home preview never
acquires a provider lease (`PlayerManager` preview path uses only the decoder budget, no
`coordinator.acquire`). Multi-view ignores the lease result: `MultiViewScreen.kt:386` calls
`acquireTileLease(...)` then starts `playMultiView` even after `Denied`. Fix: preview acquires
and releases a lease; multi-view checks the result — on `Denied`, show an error tile and do not
start playback.

**C9 — dummy.srt must not be a selectable subtitle** (`PlayerManager.kt:968` seeds every VOD
item with `asset:///dummy.srt`; nothing filters it). Filter `asset:///dummy.srt` out of the
subtitle track listing so selecting it can never hide the real text track.

**C10 — EpgDateParser thread safety** (`core-import/.../EpgDateParser.kt:12` shared
`SimpleDateFormat`, `:33-34` mutates its timezone per call; EPG ingest runs parallel
`async(Dispatchers.IO)` writers). Use a per-call formatter (or `DateTimeFormatter`). The guide
and recording start/stop times must not shift under load.

**C11 — zap and number-pad share one job** (`PlayerViewModel.zap` cancels `channelZapJob`,
`digit` cancels `zapJob`). Make them cancel each other so the last key pressed wins
deterministically.

**C12 — M3U `isVod`: drop the group-name guess** (`core-import/.../M3uParser.kt:132-136`:
group containing "movie"/"vod"/"series"/"film" → VOD, so a live "Movie Channel" never zaps or
records as a channel). Keep `duration > 0` and the path heuristics; remove the group-substring
match (or match exact group names only). Sanity-check the import result against one of my real
playlists before/after.

**C13 — MPEG-TS extractor flags + Media3 bump.** No `FLAG_DETECT_ACCESS_UNITS` /
`FLAG_ALLOW_NON_IDR_KEYFRAMES` is set anywhere (a lot of IPTV streams sit in buffering forever
without them — ExoPlayer's own troubleshooting says so). Set them on the
`DefaultExtractorsFactory`. Bump `media3` in `gradle/libs.versions.toml:8` from `1.8.1` to the
latest stable (check google maven; Grok reported 1.11.1 in Sept 2026). **Test playback on both
devices** — decoder behaviour changes.

## Wave 3 — Play policy + UX polish

**P1 — MANAGE_EXTERNAL_STORAGE decision (implement as written).**
`AndroidManifest.xml:28` requests it because Android TV has no document picker. Decision:
move the permission to a TV-only manifest overlay (e.g. `app/src/tv/...` source set or a
manifest merger flavor) so phone builds never request All-files access, and keep the in-app
browser behind the same split. If a flavor split is too invasive, the fallback is: keep the
permission and prepare the Play exception declaration text — but prefer the split.

**P2 — Restore UX: locks + password re-entry** (`BackupManager.kt`). Export nulls passwords
(`:161`), so a restored Xtream source cannot play until the password is re-entered — show a
clear post-restore message listing which sources need their password. And reconcile channel
locks additively (`:312-321` currently force-sets locks to the backup's set): never clear locks
the backup does not mention.

**U1 — Mobile guide reachable + programme tap plays.** `MobileGuideScreen` is hosted
(`MobileNavHost.kt:564`) — first verify whether any UI navigates to `MobileScreen.Guide` and
whether `openProgramResult` plays anything. Add a nav entry if missing; make a programme tap
play (or open the channel player).

**U2 — Phone recordings playback.** There is no `Routes.Recordings` on mobile. Add a mobile
recordings list that plays the finished file (route the player at the file URI).

**U3 — Hardcoded badges → strings** (`SettingsScreen.kt:2237,2405,2432,2458`: "Setup"/"Change",
"Export", "Restore", "Clear" — and any siblings). Move all to `strings.xml`.

**U4 — Phone empty-state copy** (favorites/recent should not say "add a playlist" when the
library is merely empty in that group; a failed VOD page needs a retry; a missing title must
not sit on "Loading" forever). Same pattern as the TV empty-state fixes.

## Wave 4 — Hygiene

- `settings.gradle.kts:29` — delete the duplicate `include(":core-domain")`.
- Delete dead code: `VodPane`/`ChannelPane` (`HomeScreen.kt:1302,1413`, no callers),
  `Media3PlaybackAdapter` (only referenced by `di/Modules.kt`), and the `Routes.Movies` /
  `Routes.Series` composables (`NovaNavHost.kt:331,337`) **only after verifying nothing
  navigates to them**.
- The 4 stale open PRs (#1-#4) target pre-squash history — I will close them; do not rebase them.
- `STATUS.md`: one entry per wave.

## Decisions already made (do not re-open)

- Catch-up window: `catchupDays <= 0` = not offered; `> 0` = that many days (C4).
- Recordings: only a clean service stop marks COMPLETED (C7).
- S/G letter shortcuts are removed, not guarded (S5).
- MANAGE_EXTERNAL_STORAGE: TV-only split preferred (P1).

## When done

Push `feature/grok-audit-fixes`, then report: commit list (one line per fix), test/lint/build
results, on-device smoke results for both devices, anything you could not verify, and any
deviation from this plan with the reason.

## PROMPT — copy to here
