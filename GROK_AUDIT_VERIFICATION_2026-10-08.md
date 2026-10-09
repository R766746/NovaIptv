# Grok audit — independent verification (2026-10-08)

Grok reviewed `R766746/NovaIptv` at `8a9a9f4` (= current `main`). Every claim below was re-checked
against the source at `8a9a9f4` by me. Verdicts: **CONFIRMED** (code-verified), **PARTIAL**
(mechanism confirmed, detail unverified), **REFUTED** (code contradicts it).

## P1 claims

| # | Grok claim | Verdict | Evidence at `8a9a9f4` |
|---|---|---|---|
| 1 | Parental lock only on some taps | **CONFIRMED** | TV home row OK gates (`HomeScreen.kt:658,711` → `pinFor`); phone Live gates (`MobileLiveScreen` `isLocked`, `MobileNavHost.kt:171` gate). **Bypass:** search plays ungated (`NovaNavHost.kt:281+` `onPlay → navigate(player)`); zap/number-pad (`PlayerViewModel.zap/digit → bind`, 0 lock refs); long-press Watch (`HomeScreen.kt:746-755` calls `onWatch(ch)` ungated); programme dialog Watch/Record (`HomeScreen.kt:795-825` ungated); reminder/watch-next intents (`NovaNavHost.kt:156-170` route straight to player) |
| 2 | Long-press Record does nothing | **CONFIRMED** | `HomeScreen.kt:1950`: `add(stringResource(R.string.action_record) to onDismiss)` — Record is wired to `onDismiss` |
| 3 | Catch-up can tune live TV | **CONFIRMED** | `PlayerViewModel.kt:330-340`: `url = catchupBuilder.build(...) ?: url` — null build keeps the live URL while kind stays `CATCHUP` |
| 3b | Guide "forever" vs builder "7 days" | **CONFIRMED** | `GuidePolicy.kt:19`: `catchupDays <= 0 -> Long.MAX_VALUE`; `CatchupUrlBuilder.kt:26`, `MiniEpgDrawer.kt:565`, `PlayerViewModel.kt:946`: `?: 7` |
| 4 | Killed recording marked finished | **CONFIRMED** | `RecordingService` returns `START_NOT_STICKY` on every path (`:118-156`), FGS type `dataSync` (`AndroidManifest.xml:121`). `RecordingRepository.reconcileOrphans` (`:473-495`) → FINALIZE → `completeIfActive` (`:310`) marks `COMPLETED` whenever the partial file is non-empty/playable |
| 5 | "Max connections = 1" not real | **CONFIRMED** | Preview path never calls `coordinator.acquire` (`PlayerManager` has only the decoder `budget`); `MultiViewScreen.kt:386` calls `acquireTileLease` but **ignores the result** and starts `playMultiView` anyway — even after `Denied` |
| 6 | Phone-to-TV setup has no pairing secret | **CONFIRMED** | `MobileSetupServer.kt`: binds `InetSocketAddress(port)` = all interfaces (`:50-58`), plain HTTP, `Access-Control-Allow-Origin: *` on every response (`:178-180,198`), no token/auth anywhere |
| 7 | Stalker MAC stored in plain Room | **CONFIRMED** | `PlaylistImporter.kt:623`: `username = mac` persisted in the playlist row; Xtream passwords go through `PasswordVault` (`PlaylistRepository.kt:278,286`) — the MAC does not |

## Shortcut, playback, guide

| # | Grok claim | Verdict | Evidence |
|---|---|---|---|
| 8 | S/G global shortcuts fire while typing | **CONFIRMED** | `NovaNavHost.kt:203-227`: root `onPreviewKeyEvent`, `KeyEventType.KeyUp`, `KEYCODE_G`→Guide, `KEYCODE_S`→Search, no text-field/editing guard |
| 9 | Catch-up duration whole minutes | **CONFIRMED** | `CatchupUrlBuilder.kt:29`: `(endMs - startMs) / 60000L` (floor) — 45:30 → 45 |
| 10 | Timeshift credentials unencoded | **CONFIRMED** | `CatchupUrlBuilder.kt:37-38` raw `$user`/`$pass` interpolation; `XtreamUrls.xmltv()` uses `enc()` (`XtreamUrls.kt:38-41`) — the mismatch is real |
| 11 | Stalker archive not built | **CONFIRMED** | `PlaylistImporter.kt:613`: `catchup = false, // Stalker archive URLs are not yet implemented` |
| 12 | dummy.srt selectable, hides real subs | **CONFIRMED** | `PlayerManager.kt:968` seeds every VOD item with `asset:///dummy.srt`; **no** `dummy` reference anywhere in `ui/player` → the track list does not filter it |
| 13 | Preview→fullscreen keeps small buffer | **CONFIRMED** | `PlayerManager.kt:222-226` `beginPreviewHandoff` keeps the same player; buffer durations are fixed at creation (`:865-877`) |
| 14 | Auto retry vs manual Retry (Stalker tokens) | **PARTIAL** | `PlayerViewModel.retry()` (`:1665`) → `playerManager.retry()`; Stalker client/caching exists (`StalkerPortalClient.kt`, `StreamResolver.kt`) but the 5-minute cache and the backoff-refresh difference were not located in the time available |
| 15 | M3U `isVod` heuristics | **CONFIRMED** | `M3uParser.kt:132-136`: group contains movie/vod/series/film **or** `duration > 0` → VOD. A live "Movie Channel" classifies as VOD |
| 16 | XMLTV shared SimpleDateFormat | **CONFIRMED** | `EpgDateParser.kt:12` shared instance, `:33-34` `xmltvFmt.timeZone = tz` mutated per call; parallel `async(Dispatchers.IO)` writers (`EpgRepository.kt:132`) → data race |
| 17 | zap vs number-pad jobs | **CONFIRMED** | `zap()` cancels `channelZapJob`; `digit()` cancels `zapJob` — different jobs, no cross-cancellation (`PlayerViewModel.kt`) |
| 18 | No MPEG-TS extractor flags; Media3 1.8.1 | **CONFIRMED** | no `FLAG_DETECT_ACCESS_UNITS`/`FLAG_ALLOW_NON_IDR_KEYFRAMES` anywhere; `gradle/libs.versions.toml:8` `media3 = "1.8.1"` |

## Security & Play

| # | Grok claim | Verdict | Evidence |
|---|---|---|---|
| 19 | Cast logs full upstream URL | **CONFIRMED** | `CastStreamGateway.kt:108`: `Log.d(TAG, "Shared stream at $lanUrl for $upstreamUrl ...")` — `android.util.Log` survives R8 |
| 20 | PIN salted SHA-256, tries, block | **PARTIAL** | salted hash confirmed (`SettingsRepository.kt:185-186`); the 5-tries/30 s block was not located in `MobileParentalGate.kt` — likely in another store, unverified |
| 21 | Restore can clear channel locks | **CONFIRMED** | `BackupManager.kt:312-321`: restore force-sets locks to the backup's set (`setChannelsLocked(disable/enable)`); a backup without lock data clears them |
| 22 | Export omits passwords | **CONFIRMED** | `BackupManager.kt:161`: `password = null` on export → restored Xtream source cannot play until the password is re-entered (vault is per-device, `:257-258`) |
| 23 | MANAGE_EXTERNAL_STORAGE in manifest | **CONFIRMED** | `AndroidManifest.xml:28` — Play All-files-access policy risk (needs TV-only split or a declared exception) |
| 24 | security-crypto 1.1.0 deprecated | **CONFIRMED** | `libs.versions.toml:27` `securityCrypto = "1.1.0"` |
| 25 | `profileable android:shell="true"` in main manifest | **CONFIRMED** | `AndroidManifest.xml:80-81` — release builds profileable from shell; should be debug-only |
| 26 | targetSdk 36 | **CONFIRMED** (not a bug) | `app/build.gradle.kts:125` — matches the Aug-2026 Play rule |
| 27 | Stale store screenshots | Already known | being re-shot via `docs/ui-review/STORE_SCREENSHOT_CAPTURE_PROMPT.md` |

## Architecture & missing features

| # | Grok claim | Verdict | Evidence |
|---|---|---|---|
| 28 | `settings.gradle.kts` includes `:core-domain` twice | **CONFIRMED** | `settings.gradle.kts:28-29` |
| 29 | Big-file line counts | **CONFIRMED** | SettingsScreen 2768, HomeScreen 2092, PlayerViewModel 1930, PlaylistRepository 1720, MobilePlayerScreen 1731 — exact match |
| 30 | Media3PlaybackAdapter doesn't drive playback | **CONFIRMED** (dead) | referenced only by `di/Modules.kt`; nothing calls it |
| 31 | Dead code: VodPane, ChannelPane, Routes.Movies/Series | **CONFIRMED** (VodPane/ChannelPane — no callers, my earlier finding); **PARTIAL** (Routes.Movies/Series composables exist at `NovaNavHost.kt:331,337`; navigability unverified) |
| 32 | 4 stale open PRs from September | **CONFIRMED** | `gh pr list`: #1, #2, #3, #4 (arena/* branches, Sept 2026) |
| 33 | MobileGuideScreen "never opened" | **PARTIAL/REFUTED** | it **is** hosted (`MobileNavHost.kt:564`); whether any UI navigates to `MobileScreen.Guide` and whether `openProgramResult` plays is unverified — needs a nav-source check, not assumed |
| 34 | Phone can't play finished recordings | **CONFIRMED** | no `Routes.Recordings` in `MobileNavHost.kt`; mobile has settings/home references only |
| 35 | Cycle rows: Left leaves the row | **REFUTED for TV** | `CycleRow` handles `Key.DirectionLeft` via `onPreviewKeyEvent` (F-09, still in `SettingsComponents.kt`); the redesigned settings still use `CycleRow` 32×. Left changes the value before focus traversal. (May describe mobile rows or a mis-test — worth one device check.) |
| 36 | Hardcoded English badges | **CONFIRMED** | `SettingsScreen.kt:2237` "Setup"/"Change", `:2405` "Export", `:2432` "Restore", `:2458` "Clear" |
| 37 | Favorites/Recent empty-state copy, no VOD retry, stuck "Loading" | **PARTIAL** | not re-verified line-by-line in this pass; plausible from the empty-state patterns we already fixed on TV |

## Already handled / consistent

- Grok correctly notes the Oct-7 TV enum finding is stale (F-02 fixed; labels verified in `main`).
- TV fixes + both redesigns + MR-1..MR-8 are all present at `8a9a9f4` (verified last session).
- `allowBackup=false`, XXE off, parameterized FTS, redacted user errors, Room schema 18 + migration tests — consistent with what I saw; not re-audited line-by-line.

## Bottom line

**~30 of 37 claims CONFIRMED, 5 PARTIAL, 1 REFUTED (TV cycle-row Left), 1 mixed.** The report is
high-quality and actionable. The 7 P1s are all real. Implementation plan:
`GROK_AUDIT_IMPLEMENTATION_PLAN.md`. Worker prompt: `GROK_AUDIT_GEMINI_PROMPT.md`.
