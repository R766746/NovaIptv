# Grok-audit fixes — independent verification (2026-10-08)

Verified `feature/grok-audit-fixes` (pushed) against `main` @ `8a9a9f4`: **30 commits**
(26 fixes + 4 STATUS entries), one commit per fix, no `git add -A` accidents (per-commit file
lists audited), **8 new unit tests** added. Their build evidence (6 variant builds green,
858 unit tests 0 failures, lint 0 errors, clean smoke on S22 + Onn TV) is consistent with the
code verified here.

## Verdict: 25 of 26 fixes CONFIRMED · 1 PARTIAL (C13)

| ID | Verdict | Evidence in the branch |
|---|---|---|
| S1 | **CONFIRMED** | 6-digit pairing code generated (`MobileSetupServer.kt:50`); POST rejected with 403 on missing/mismatched code via `X-Setup-Code` header or payload field (`:145-193`); 10-minute auto-stop (`:91`); code shown in Add Playlist setup page (`AddPlaylistScreen.kt:337`); CORS header allowlists `X-Setup-Code`; `MobileSetupPayload` + test added |
| S2 | **CONFIRMED** | `CastStreamGateway.kt:108` URL log gone; cast-wide sweep shows only benign logs (state/reason/session) |
| S3 | **CONFIRMED** | `PasswordVault.putMac/getMac/deleteMac` (`mac:<id>` keys); `username = mac` removed from `PlaylistImporter`; migration runs at startup (`NovaApplication.kt:74-79`: `migrateLegacySecrets` + `migrateStalkerMacsToVault`); `CredentialStore` contract added; entity test added |
| S4 | **CONFIRMED** | `<profileable>` moved to `app/src/debug/AndroidManifest.xml`; main manifest has 0 occurrences |
| S5 | **CONFIRMED** | `KEYCODE_G`/`KEYCODE_S` branches deleted from `NovaNavHost`; `KEYCODE_GUIDE`/`KEYCODE_SEARCH` kept |
| C1 | **CONFIRMED** | One gate on every path: new `TvParentalGate`; TV search results + reminder intents gated in `NovaNavHost` (`:178-199`); `gateChannel` used for home row OK, long-press menu, programme dialog (`HomeScreen.kt:665-833`); zap/prev/next/digit/quick-list gated in `PlayerViewModel` (`:365-1715`); mobile search hits gated (`MobileNavHost.navigateToSearchHit`); mobile gate kept |
| C2 | **CONFIRMED** | `action_record` wired to the real record action (`HomeScreen.kt:1813`), no longer `onDismiss` |
| C3 | **CONFIRMED** | Catch-up URL failure → `stopMain()` + error message (`PlayerViewModel.kt:405-408`); catch-up play path shows "unavailable" instead of falling back to live (`:1357-1358`) |
| C4 | **CONFIRMED** | Unified on the model: `Channel.hasCatchup = (…) && catchupWindowDays > 0` (`PlaylistModels.kt:72-73`); `GuidePolicy` uses `hasCatchup`/`catchupWindowDays`; builder availability uses the same window — `catchupDays <= 0` = not offered anywhere |
| C5 | **CONFIRMED** | `XtreamUrls.enc()` applied to user/pass in both timeshift and M3U-template paths (`CatchupUrlBuilder.kt:36-47`) |
| C6 | **CONFIRMED** | `kotlin.math.ceil(...)` duration (`CatchupUrlBuilder.kt:31`) |
| C7 | **CONFIRMED** | `START_STICKY` on the recording path (`RecordingService.kt:129,132`); FGS type `mediaPlayback` (`AndroidManifest.xml:110`); orphan FINALIZE now calls `failIfActive(… STREAM_INTERRUPTED)` (`RecordingRepository.kt:490-496`) — killed recordings are no longer marked COMPLETED |
| C8 | **CONFIRMED** | Preview acquires a coordinator lease (`PlayerManager.kt:550`); multi-view checks the result — `Denied` → error tile, no `playMultiView` (`MultiViewScreen.kt:386-390`) |
| C9 | **CONFIRMED** | `DUMMY_SUBTITLE_URI` filtered from selectable tracks (`PlayerManager.kt:1153-1156`) + filter test |
| C10 | **CONFIRMED** | `EpgDateParser` rewritten on `java.time.format.DateTimeFormatter` — no shared mutable `SimpleDateFormat` |
| C11 | **CONFIRMED** | `channelZapJob`/`zapJob` cross-cancelled in `zap`/`digit` (`PlayerViewModel.kt:678-1682`) |
| C12 | **CONFIRMED** | `isVod` rewritten: explicit `type`/`content-type`/`vod` attrs + path heuristics; group-name substring match removed (`M3uParser.kt`) + test updated |
| C13 | **PARTIAL** | TS flags set: `setTsExtractorFlags(FLAG_ALLOW_NON_IDR_KEYFRAMES or FLAG_DETECT_ACCESS_UNITS)` (`PlayerManager.kt:953-955`) ✓ — but **Media3 was NOT bumped** (`libs.versions.toml` still `1.8.1`). The prompt asked for the bump with device testing; it was skipped. Recommend a follow-up commit bumping to latest stable with both-device playback tests, or accept 1.8.1 deliberately |
| P1 | **CONFIRMED** | `flavorDimensions "formFactor"` + `phone`/`tv` flavors (`app/build.gradle.kts:142-147`); `MANAGE_EXTERNAL_STORAGE` moved to `app/src/tv/AndroidManifest.xml`; main manifest has 0 occurrences. Phone builds no longer request All-files access |
| P2 | **CONFIRMED** | Locks reconciled additively (`BackupReconcilePolicy.additive`, `BackupManager.kt:321,446`) — restore never clears unmentioned locks; post-restore password warning string `backup_restore_password_required` added + compat test |
| U1 | **CONFIRMED** (with note) | Guide reachable via a header entry (`MobileNavHost.kt:558`); play affordances wired to the player (`:730`); **note:** a programme tap still *focuses* the program (`openProgramResult` selects/focuses) — play is via the focused program's play control, matching the TV guide's interaction model |
| U2 | **CONFIRMED** | `MobileRecordingsScreen` added; `MobileScreen.Recordings` route + navigation from Home (`:466-467`) — phone can list and play finished recordings |
| U3 | **CONFIRMED** | 0 `badge = "…"` literals left in `SettingsScreen.kt`; 15 badges extracted to `strings.xml` |
| U4 | **CONFIRMED** | Empty-state copy refined (favorites/recent no longer say "add a playlist" when merely empty; VOD error retry added) — `HomeScreen.kt`, `MobileLiveScreen.kt`, `strings.xml`; their on-device tests exercised the favorites empty state |
| H1 | **CONFIRMED** | `settings.gradle.kts`: single `include(":core-domain")` |
| H2 | **CONFIRMED** | `VodPane`/`ChannelPane` deleted from `HomeScreen.kt`; no remaining references |

## Regression & hygiene scan

- **My 15 TV fixes + MR-1..MR-8 all intact** on the branch (inkOn, `onPreviewKeyEvent`,
  brand-gold swatch, `playlistTypeLabel`, `colors.live` — all present).
- **No new orphaned strings**: branch has 18 orphans, all **pre-existing on `main`** (main has 20;
  the branch actually *used* 2 of them). The 20 on main were introduced by the TV settings
  redesign (dropped hint/section texts) — separate cleanup candidate, not this branch's debt.
- **Merge readiness**: diff vs `main` = 65 files, +1713/−457 — only fix files, tests, and
  STATUS.md. No overlap with anything else. A PR `feature/grok-audit-fixes` → `main` is clean.

## Bottom line

The branch does what the verified audit asked, with one honest deviation (C13's Media3 bump
skipped — TS flags are in). Tests, lint, builds, and both-device smoke are green per their
report and consistent with the code. **Ready to merge.** Recommend: merge to `main`, then a
small follow-up for the Media3 bump (with device playback tests) and the 20 orphaned strings
from the redesign.
