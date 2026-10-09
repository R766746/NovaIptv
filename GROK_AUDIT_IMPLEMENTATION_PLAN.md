# Grok audit — implementation plan (2026-10-08)

Source: Grok's report at `8a9a9f4`, verified in `GROK_AUDIT_VERIFICATION_2026-10-08.md`
(~30 confirmed, 5 partial, 1 refuted). Work lands on a new branch `feature/grok-audit-fixes`
off `main` (`8a9a9f4`). One commit per fix; build + test + lint after every wave.

## Wave 1 — Security (do first, all small)

| ID | Fix | Where | Notes |
|---|---|---|---|
| S1 | One-time pairing code on the LAN setup server | `MobileSetupServer.kt` | Generate a 6-digit code, show it in Add Playlist's setup page, require it on every POST (header or field), reject otherwise. Server already stops when the page closes — also stop it on a timer. Keep CORS `*` only if the code is required (or tighten to same-LAN). |
| S2 | Stop logging upstream URLs in Cast | `CastStreamGateway.kt:108` | Log kind + LAN url only; never `$upstreamUrl`. Sweep `data/cast/` for other URL logging. |
| S3 | Stalker MAC into the vault | `PlaylistImporter.kt:623`, `PlaylistRepository.kt`, `PasswordVault.kt` | Store MAC via `vault.putMac(playlistId, mac)` (extend vault with a MAC slot or reuse the password slot keyed `mac:<id>`); keep `username` empty/placeholder. Migration: on first load after update, move existing `username` values for STALKER playlists into the vault. |
| S4 | `profileable android:shell` → debug only | `app/src/main/AndroidManifest.xml:80-81` | Move to `app/src/debug/AndroidManifest.xml` (create if missing). |
| S5 | Remove letter shortcuts S/G | `NovaNavHost.kt:213,216` | Keep `KEYCODE_GUIDE`/`KEYCODE_SEARCH`; delete `KEYCODE_G` and `KEYCODE_S` branches. (Key-up letter shortcuts in text fields are the bug.) |

## Wave 2 — Correctness (user-visible)

| ID | Fix | Where | Notes |
|---|---|---|---|
| C1 | One parental gate on every play path | nav hosts + `PlayerViewModel` | Centralize: `gate(channel) { play() }` using the existing rule (`asLockSettings` + `MobileParentalPolicy.isLocked` + TV `pinFor` flow). Cover: search results, zap/channel-up/down, number pad, long-press Watch, programme dialog Watch/Record, reminder/search/watch-next intents. Phone Home + phone Live already gate — keep as reference. |
| C2 | Fix long-press Record | `HomeScreen.kt:1950` | Wire `action_record` to the real record action (programme-less channel recording — reuse `onRecordProgram` with the now-playing program, or remove the row if channel-level record has no UX). |
| C3 | Catch-up must not tune live | `PlayerViewModel.kt:330-340` | If `catchupBuilder.build(...)` returns null → surface an error toast/dialog, do **not** keep the live URL. |
| C4 | One catch-up window source of truth | `GuidePolicy.kt:19`, `CatchupUrlBuilder.kt:26`, `MiniEpgDrawer.kt:565`, `PlayerViewModel.kt:946` | Product rule (implement, don't ask): `catchupDays <= 0` → catch-up **not offered** (guide greys it out); `> 0` → that many days everywhere. Delete the `Long.MAX_VALUE` and `?: 7` divergences. |
| C5 | Encode catch-up credentials | `CatchupUrlBuilder.kt:37-38` | Use `XtreamUrls.enc()` (already exists) for user/pass in the timeshift URL; also percent-encode the M3U template substitutions. |
| C6 | Round catch-up duration up | `CatchupUrlBuilder.kt:29` | `ceil` to whole minutes so the programme end is not clipped. |
| C7 | Recordings: survive process death, no fake COMPLETED | `RecordingService.kt`, `RecordingRepository.kt`, manifest | `START_STICKY` + `mediaPlayback` FGS type; `reconcileOrphans` FINALIZE → mark short/stale files `FAILED` (or a new `PARTIAL` status) instead of `COMPLETED` when the session died; only mark COMPLETED when the service itself stopped cleanly. |
| C8 | Enforce connection limit on preview + multi-view | `PlayerManager` preview path, `MultiViewScreen.kt:386` | Preview acquires a lease (release on stop). Multi-view: on `Denied`, show an error tile and do **not** call `playMultiView`. |
| C9 | dummy.srt not selectable | subtitle track listing (`ui/player`, track sheet) | Filter `asset:///dummy.srt` out of the selectable subtitle tracks. |
| C10 | EpgDateParser thread safety | `core-import/.../EpgDateParser.kt` | Per-call `SimpleDateFormat` (or `DateTimeFormatter`); never mutate the shared instance. |
| C11 | zap/digit share one job | `PlayerViewModel.zap/digit` | `digit()` should cancel `channelZapJob` (and vice versa) so the last key wins deterministically. |
| C12 | M3U isVod: drop group-name guess | `core-import/.../M3uParser.kt:132-136` | Keep `duration > 0` and path heuristics; remove the `group contains movie/vod/series/film` substring match (or match exact group names only). Verify against the user's real playlists before/after. |
| C13 | MPEG-TS flags + Media3 bump | extractor factory setup, `libs.versions.toml` | `DefaultExtractorsFactory().setTsExtractorFlags(FLAG_DETECT_ACCESS_UNITS or FLAG_ALLOW_NON_IDR_KEYFRAMES)`; bump media3 1.8.1 → latest stable (verify on google maven; Grok says 1.11.1). **Test on both devices** — decoder behaviour changes. |

## Wave 3 — Play policy + UX polish

| ID | Fix | Where | Notes |
|---|---|---|---|
| P1 | MANAGE_EXTERNAL_STORAGE story | manifest / build config | **Decision needed from the user**: TV-only manifest split (keep in-app browser behind it) or a Play exception declaration. Implement whichever is chosen. |
| P2 | Restore UX: locks + password re-entry | `BackupManager.kt` | Warn on restore that Xtream passwords must be re-entered; reconcile locks additively (never clear locks the backup doesn't mention). |
| P3 | security-crypto migration | `libs.versions.toml`, vault | Plan only this pass: move to Android Keystore + Tink or DataStore. Not blocking. |
| U1 | Mobile guide reachable + programme tap plays | `MobileNavHost.kt`, `MobileGuideScreen` | Verify reachability first (route exists at `:564`); add a nav entry if missing; make `openProgramResult` play or open the channel. |
| U2 | Phone recordings playback | `MobileNavHost.kt` | Add a mobile recordings list that plays the file (reuse the player with a file target). |
| U3 | Hardcoded badges → strings | `SettingsScreen.kt:2237,2405,2432,2458` | Move "Setup"/"Change"/"Export"/"Restore"/"Clear" (+ any siblings) to `strings.xml`. |
| U4 | Empty-state copy on phone (favorites/recent "add a playlist" when merely empty; VOD failed page retry; stuck "Loading") | mobile home/VOD screens | Same pattern as the TV empty-state fixes. |

## Wave 4 — Hygiene (cheap, do last)

- `settings.gradle.kts`: remove the duplicate `include(":core-domain")` (line 29).
- Delete dead code: `VodPane`/`ChannelPane` (`HomeScreen.kt:1302,1413` — no callers), `Media3PlaybackAdapter` (unused), `Routes.Movies`/`Routes.Series` composables if unreachable (verify first).
- Close or rebase the 4 stale open PRs (#1-#4) — they target pre-squash history.
- `STATUS.md` entry per wave.

## Out of scope / blocked

- Stalker catch-up archive URLs — not implemented upstream (`PlaylistImporter.kt:613`); nothing to wire until the portal client supports `create_link` archives.
- Store screenshots — already covered by `docs/ui-review/STORE_SCREENSHOT_CAPTURE_PROMPT.md`.
- Full `:core-domain` test coverage, big-file refactors (SettingsScreen 2768 etc.) — separate, larger effort.
- The 5 PARTIAL claims — verify during implementation (PIN block location, Stalker token cache, short-EPG fan-out, mobile guide reachability, Routes.Movies/Series reachability).

## Definition of done per wave

`./gradlew :app:compileDebugKotlin testDebugUnitTest lintDebug` green; release assemble green;
smoke-installed on the Samsung S22 and the Onn TV via adb; STATUS.md updated; one commit per fix;
branch `feature/grok-audit-fixes` pushed; **main untouched** until the user merges.
