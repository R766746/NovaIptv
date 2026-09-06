# NovaIptv — Project Analysis

_Analyzed 2026-08-19 against commit `2fe4e28` ("project copy"). Static review of all 14.2k LOC of Kotlin, Gradle config, manifest, resources, and docs. No JDK/Android SDK is available in this sandbox, so no compile was attempted; every finding below was verified by reading the code._

---

## 1. What the project is

**NOVA** — a 10-foot IPTV *player* for Android TV (Leanback). Single-activity Jetpack Compose + `androidx.tv` + Media3/ExoPlayer + Hilt + Room + DataStore + WorkManager + Paging 3.

| Fact | Value |
|---|---|
| Package / appId | `studio.vesper.player` (Kotlin namespace remains `com.nova.iptv`) |
| minSdk / target / compile | 26 / 35 / 35 |
| Kotlin / AGP / Gradle | 2.0.21 / 8.7.3 / 8.11.1 |
| Modules | `:app`, `:baselineprofile` |
| Kotlin LOC | ~14,250 (main ~13,400, unit tests ~300) |
| Largest files | `HomeScreen.kt` (1,684), `Components.kt` (751), `PlayerScreen.kt` (712), `MultiViewScreen.kt` (648) |

Feature set is impressively complete: three-pane Home, EPG grid with catch-up/timeshift, M3U + Xtream import, VOD (movies/series/continue-watching), 2/4/9 multi-view with a decoder budget (`PlayerBudget`), parental PIN + locked groups, local PVR recording, reminders, backup/restore, 4 themes, FTS search, baseline-profile module.

**Architecture is clean and consistent**: `ui → domain → data` with DI bindings in `di/Modules.kt`, DAO-layer separation, workers for background sync, a `FakePlaylistRepository` for test doubles. Code quality is well above typical hobby IPTV apps.

---

## 2. Verified strengths

- **Security basics are mostly right.** OkHttp logging is `BASIC` in debug, `NONE` in release (`Modules.kt:60`); the comment even explains why (Xtream creds in URLs). R8 strips all Timber calls in release. Vault prefs, PIN prefs are excluded from Android backup *and* data-extraction rules. Services are `exported="false"`. `RECORD_AUDIO` deliberately not requested.
- **Memory discipline is real, not cosmetic.** `NovaApplication` implements `onTrimMemory`/`onLowMemory`, drops preview + multiview decoders, clears Coil cache. `PlayerBudget` enforces 1 fullscreen + 1 preview *or* N multiview decoders.
- **StrictMode** (thread + VM) enabled in debug builds.
- **Room schema v2 exported** with `app/schemas/` JSON history and an explicit `MIGRATION_1_2`.
- **Good indices** on the hot columns (playlistId, groupName, epgId, start/endMs, FTS entities).
- **Test fixtures + 4 unit test suites** (M3U parser edge cases, XMLTV, EPG matcher/normalizer, catch-up URL builder) and Hilt-backed Compose UI tests.
- **Docs discipline**: README, PERFORMANCE, MANUAL_QA, PLAY_LISTING, plus an honest self-audit (`PROJECT_AUDIT_TODO.md`).

---

## 3. Issues found — verified in code

These are ordered by real-world risk. Items marked **[audit]** confirm the repo's own `PROJECT_AUDIT_TODO.md` claims — I checked each one against the source, and they are accurate.

### P0 — Data integrity

1. **`saveImported()` is not atomic** `data/playlist/PlaylistRepository.kt:318-370` **[audit ✓]**
   Six+ separate DAO calls (playlist upsert → channel replace → VOD replace → per-series episode delete+insert → diagnostics) with no `db.withTransaction { }`. A process kill mid-refresh leaves a mixed old/new library. This is the single highest-value fix in the repo — it's a one-line wrap once you confirm no nested-transaction issues (Room's `withTransaction` handles nesting via the transaction executor).
2. **`deletePlaylist()` leaks orphaned rows** `PlaylistRepository.kt:315-320` **[audit ✓]**
   Deletes channels + VOD + playlist + vault password, but leaves **episodes, EPG programs, XMLTV channel rows, EPG sources, watch history, and reminders** for that playlist in Room forever. DB grows monotonically across playlist churn; stale rows can surface in recordings/reminders.
3. **No recording recovery after process death** `data/recordings/RecordingService.kt` **[audit ✓]**
   No startup scan marks interrupted `RECORDING` rows as COMPLETED/FAILED; an orphaned row stays "recording" forever and `NovaApplication` never reconciles it.
4. **Empty Xtream VOD response preserves stale content** — `saveImported` skips VOD replacement when the list is empty (`if (vod.isNotEmpty())`), so "provider emptied the catalog" and "request half-failed" are indistinguishable. **[audit ✓]**

### P1 — Security & privacy

5. **User-added CAs trusted for all TLS** — `res/xml/network_security_config.xml` includes `<certificates src="user" />` *in addition to* permitting cleartext globally. Trusting user certs means any locally-installed MITM CA defeats TLS for the whole app, including the EncryptedSharedPreferences-protected flows. If user-CA trust is only needed for debug sniffing, scope it to a `<debug-overrides>` block.
6. **Global `usesCleartextTraffic="true"`** in the manifest *and* `cleartextTrafficPermitted="true"` in the network security config. Redundant (the config wins on API 24+), and broader than needed — IPTV streams are usually one or two HTTP hosts; per-playlist exceptions would be safer, as the audit itself suggests.
7. **Silent plaintext fallback in `PasswordVault`** — `data/local/PasswordVault.kt:23-29` falls back to a *plain* `SharedPreferences` file if `EncryptedSharedPreferences` fails, only logging via Timber (stripped in release). At minimum surface this in diagnostics/backup UI; ideally fail closed or retry key creation.
8. **Backup can export Xtream passwords in plaintext** — `BackupManager.kt:58` includes `vault.getPassword()` unless `omitPasswords` is chosen. Fine as an explicit opt-in, but worth a visible warning in the export dialog + docs (Play policy-sensitive if backups land in cloud storage).

### P1 — Performance / correctness

9. **`runBlocking` inside XMLTV parse callbacks** — `data/epg/EpgRepository.kt:98,128`. Every channel/programme batch blocks the calling thread to write Room. On a 50 MB XMLTV on a low-RAM TV this serializes parse+write on one thread and can block whichever dispatcher called it. **[audit ✓]**
10. **Dead state: `HomeViewModel.contentFlow`** (`ui/home/HomeViewModel.kt:205`) is collected but permanently empty — the UI uses separate Paging flows. Confusing duplicate state. **[audit ✓]**
11. **`LIKE '%…%'` genre filter on full VOD table** — `dao/Daos.kt:266` can't use an index; combined with FTS4 (not FTS5) and the audit's own 50k-item benchmark goal, search/genre on large catalogs will be the first thing that stutters. **[audit ✓]**
12. **Genres stored as CSV** — multi-genre items group under the combined string; `genres()` splits for the filter list but the `LIKE` match then over-matches ("Action" matches "Action,Adventure"). **[audit ✓]**

### P2 — Hygiene / dead code

13. **`FakePlaylistRepository` (149 LOC) is referenced by nothing** — no production or test code uses it. Delete or wire it into `androidTest`.
14. **`QA_CHANNEL_COUNT` BuildConfig field is read by nothing** — set to `10000` in the `benchmark` build type, but no source references it, so the "10k-channel benchmark catalog" the docs describe doesn't actually exist in code. Either the macrobenchmark's data source was lost in the copy (repo history is a single "project copy" commit) or it was never wired.
15. **Hardcoded user-facing strings remain** in `SettingsScreen.kt` (diagnostics labels like `"Decoders …preview=…multi=…"`, EPG toasts) despite `strings.xml` having 275 entries. TV banner/logo reuse (`android:logo="@drawable/tv_banner"`) is also unusual, though harmless.
16. **Version-code/`versionName` still `1.0.0` / `1`**, release build has no signing config — expected for local, but a release checklist item.

### Environment / toolchain (informational)

17. **No JDK or Android SDK in this workspace**, so `assembleDebug`/`testDebugUnitTest` could not be run here. The Gradle wrapper jar **is** present, `gradle-wrapper.properties` (Gradle 8.11.1) is consistent with AGP 8.7.3.
18. **Stack is ~a year old as of Aug 2026**: Kotlin 2.0.21, Compose BOM 2024.12.01, targetSdk 35. Play's target-API requirement for app *updates* in 2026 will expect API 36 — plan a bump to compileSdk/targetSdk 36 (AGP 8.9+) before your next store release. Nothing broken today.

---

## 4. Your own `bug-todo.txt` — status check

> "1. remove the demo playlist completely from the app and show only the welcome screen"

**Largely done already.** The startup cleanup in `NovaApplication.kt:63-68` deletes the legacy `"demo"` playlist, resets `lastPlaylistId`/`lastChannelId` and `firstRunDone` so users land back on the welcome/Add-Playlist flow. I found **no remaining showcase-generation code** (no "showcase" strings, no demo catalog builder in `app/src`). Two leftovers to finish the job:

- `FakePlaylistRepository.kt` still exists (unused — see #13).
- The README still advertises "**Browse showcase** installs ~40 demo channels…" (`README.md`, "First run" section) — the feature it describes is gone, so the docs now lie.

---

## 5. Recommended order of attack

1. **Wrap `saveImported()` + `deletePlaylist()` in `db.withTransaction`** and add the missing cascades (episodes, programs, xmltv_channels, sources, history, reminders). ~Half a day, eliminates the two worst data-corruption paths. Add a Room migration test.
2. **Recording recovery scan** at app start (mark orphaned `RECORDING` rows, fix byte sizes).
3. **Security pass**: move user-CA trust to debug-only, drop the redundant manifest `usesCleartextTraffic`, make vault fallback visible, warn on plaintext-password backup export.
4. **Replace `runBlocking`** in the EPG ingest with a `Channel`-based writer coroutine or bounded producer-consumer.
5. Delete `FakePlaylistRepository`, `contentFlow`, and either wire or remove `QA_CHANNEL_COUNT`; fix README's showcase claim.
6. FTS5 migration + indexed genre table when you benchmark at 50k+ items.
7. Before store release: targetSdk 36 bump, signing, `lint` + R8 smoke test on a clean install.

---

## 6. Bottom line

This is a **well-engineered, genuinely shippable TV app** — the architecture, memory handling, and security posture are better than most commercial IPTV players. The repo's self-audit is honest and accurate: everything I verified in `PROJECT_AUDIT_TODO.md` P0/P1 is real. The gap is that nearly all of it is still unchecked. The fastest path to "trustworthy" is the transaction/atomicity work in item 1 — small diff, removes the only ways the app can currently corrupt or permanently leak user data.
