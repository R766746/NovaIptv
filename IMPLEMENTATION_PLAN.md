# Master Implementation Plan: Vesper / Nova IPTV (`v1.0.8` -> `v1.0.9`)

**Repository:** `R766746/NovaIptv` (`studio.vesper.player`)  
**Working Branch:** `arena/c75e8cc5-novaiptv`  
**Baseline Commit:** `6eb9768828fff6f1949c9b4c95dc31b176d9d07d` (`v1.0.8`, `compileSdk = 36`, `targetSdk = 36`, `minSdk = 26`)  
**Synthesized Inputs:**
- **Audit A (Arena Deep-Dive Audit):** `F-01` through `F-16` + 8 Roadmap Initiatives
- **Audit B (Antigravity Codebase Audit):** `NET-01`, `SEC-01`..`SEC-03`, `DATA-01`, `CONC-01`, `SVC-01`, `UX-PHONE-01`..`UX-PHONE-03`, `UX-TV-01`, `PARSE-01` + 8 Roadmap Initiatives

---

## 0. Batch Execution & Progress Tracker (Cross-Session State)

> **Workflow Rule:** Execute sequentially in 6 batches (Batch 1..6 = Phase 1..6). After each batch, run `python3 tools/static_checks.py`, commit & push to `arena/c75e8cc5-novaiptv`, hand off an Antigravity pull-and-test prompt for local Android TV + Phone verification, and wait for user sign-off before starting the next batch.

| Batch | Phase & Workstreams | Status | Notes / Verification State |
| :--- | :--- | :---: | :--- |
| **Batch 1** | **Phase 1 (P0 Security, Settings Atomicity & Parental Integrity):** `IMP-01`, `IMP-02`, `IMP-03`, `IMP-04` | **PASSED (`32da117`)** | Verified across Gradle unit tests, lint, debug builds, Onn 4K Android TV (`GUSA2329011748`), and Samsung Galaxy S22 (`R5CT63BSE3J`). All 19 functional/security checks passed; physical TV testing on a ~100k-item Xtream lineup surfaced a Compose main-thread ANR in `SettingsSection.PARENTAL` (`groups.forEach` in non-lazy `Column`), resolved in Batch 2 (`IMP-02b`). |
| **Batch 2** | **Phase 2 (P0 Provider Safety, Sync Resilience & Backup Fidelity) + `IMP-02b` TV/Phone Parental ANR Fix:** `IMP-02b`, `IMP-05`, `IMP-06`, `IMP-07`, `IMP-08` | **PASSED (`633a7f9`)** | Verified 100% PASS across Gradle unit tests (`:core-domain`, `:core-import`, `testTvDebugUnitTest`, `testPhoneDebugUnitTest`), `lintTvDebug`, `lintPhoneDebug`, Onn 4K Android TV (`GUSA2329011748`), and Galaxy S22 (`R5CT63BSE3J`): 0ms Parental UI freeze on ~99k lineup, authenticated `/xmltv.php`, clean sync cancel with zero M3U fallback, FTS punctuation resilience, and lossless backup/restore with deferred favorites/hidden/VOD `My List` restoration. |
| **Batch 3** | **Phase 3 (P1 Android 14–16 FGS, Cast & Decoder Budget) + TV Sync Modal Cancel:** `IMP-09`, `IMP-10` | **PASSED (`4d30b57`)** | Verified 100% PASS across Gradle unit tests (`PlayerBudgetTest`, `CastTokenRegistryTest`, `CastStreamUrlsTest`, `CastLivenessPolicyTest`, `ForegroundWorkTest`), `lintTvDebug`, `lintPhoneDebug`, Onn 4K Android TV (`activeDecoders == 1` preview -> Multi-View transition + D-pad `Cancel` in sync modal), and Galaxy S22 (`CastGatewayService` `mediaPlayback` `0x2` live cast + background `EpgRefreshWorker` resilience); Batch 3 compile fixups (`RecordingService.onTimeout` dedup + `SettingsScreen` `onCancelRefresh`) merged into Batch 4 commit. |
| **Batch 4** | **Phase 4 (P1 Mobile Touch UX, Windowing, PiP & Cellular Guard):** `IMP-11`, `IMP-12`, `IMP-13`, `IMP-14`, `IMP-15` | **PASSED (`e8a1f7b`)** | Verified 100% PASS across Gradle unit tests (`PipPolicyTest`, `PlayerTouchGestureMathTest`, `CellularStreamingPolicyTest`, `MobileGuideTapPolicyTest`), `lintTvDebug`, `lintPhoneDebug`, Galaxy S22 (`R5CT63BSE3J`), and Onn 4K Android TV (`GUSA2329011748`); Batch 4 `PlayTarget.catchup` `url` default merged into Batch 5 commit. |
| **Batch 5** | **Phase 5 (P1 Android TV 10-Foot UX, MultiView & Guide Scale):** `IMP-16`, `IMP-17`, `IMP-18` | **PASSED (`86f2814`)** | Verified 100% PASS with zero hotfixes across Gradle unit tests (`MultiViewInitialTilesPolicyTest`, `GuideScaleAndAssemblerTest`, `AddPlaylistBackPolicyTest`), `lintTvDebug`, `lintPhoneDebug`, Onn 4K Android TV (`GUSA2329011748` — empty-favorites MultiView init + retry, flat TV Guide heap `44.7 MB -> 30.8 MB`, instant Search auto-focus, `AddPlaylist` sub-back + `MobileSetupServer` teardown), and Galaxy S22 (`R5CT63BSE3J`). |
| **Batch 6** | **Phase 6 (P2 Competitive Differentiation & Polish):** `IMP-19`, `IMP-20`, `IMP-21`, `IMP-22` | **PASSED (`96db6d4` + compile fixup)** | Verified 100% PASS across `tools/static_checks.py` (353 files, 0 hard findings), Gradle unit tests (`NumericAndQuickZapPolicyTest`, `MiniPlayerVisibilityPolicyTest`, `DirectNumericZapTest`, `GuideNumericJumpTest`), `lintTvDebug`, `lintPhoneDebug`, `compileTvDebugAndroidTestKotlin`, `compilePhoneDebugAndroidTestKotlin`, Onn 4K Android TV (`GUSA2329011748` — numeric OSD pill + `BACK` cancel, Channel Surfer group cycling + Browse-Before-Tuning mode, 3-tier `HomeScreen` `BackHandler`), and Galaxy S22 (`R5CT63BSE3J` — docked 64dp `MobileMiniPlayerBar` across all 5 tabs + zero-reset re-expansion + Android 14 Predictive Back). |

---

## 1. Executive Synthesis & Audit Reconciliation

### 1.1 Reconciled Health Scorecard

| Dimension | Audit A (Arena) | Audit B (Antigravity) | Reconciled Baseline | Key Synthesis Rationale |
| :--- | :---: | :---: | :---: | :--- |
| **Mobile (Phone) Touch UX** | 6.0 / 10 | 7.5 / 10 | **6.5 / 10** | Strong adaptive navigation and haptics, pulled down by global `FLAG_KEEP_SCREEN_ON`/hidden system bars (`F-08`), disabled auto-PiP + unhidden PiP chrome + missing `MediaSession` (`F-09`, `UX-PHONE-01`), double-tap/drag pointer conflict (`UX-PHONE-03`), missing cellular guard (`UX-PHONE-02`), and missing cutout insets. |
| **Android TV (10-Foot) D-Pad UX** | 7.5 / 10 | 8.5 / 10 | **7.5 / 10** | Solid Leanback focus styling, tempered by `MultiViewViewModel` hanging forever when favorites are empty (`UX-TV-01`), MultiView retry bypassing `StreamResolver` (`F-10`), unpaged main-thread `GuideRow` rebuilds (`F-07`), and `AddPlaylistRoute` sub-mode `BACK` exits (`F-13`). |
| **Core Architecture & Concurrency** | 6.5 / 10 | 8.0 / 10 | **6.5 / 10** | Clean `:core-domain` JVM boundary and `PlaylistOperationGate`, offset by `SettingsViewModel` stale-snapshot DataStore clobbers (`F-02`), swallowed `CancellationException` triggering 50–200 MB M3U fallbacks (`CONC-01`), Android 12–16 FGS crashes + 6-hour `dataSync` Cast timeout (`F-05`, `SVC-01`), and `PlayerBudget` preview drift (`F-11`). |
| **Data Integrity & Provider Safety** | 5.0 / 10 | 6.5 / 10 | **5.0 / 10** | Both audits flagged the Xtream per-channel EPG storm (`NET-01`) and backup restore data loss (`DATA-01`). Audit A additionally uncovered *why* XMLTV always fails on Xtream (`persist()` passes redacted `/xmltv.php` without credentials, guaranteeing the storm — `F-01`) and `sourceId` hash mismatches orphaning `xmltv_channels`. |
| **Security & Credential Protection** | 5.5 / 10 | 6.5 / 10 | **5.5 / 10** | Both audits flagged `MobileSetupServer` (`SEC-01`, `F-06`) and `TvSearchProvider`/parental gaps (`SEC-02`, `SEC-03`, `F-03`). Audit A additionally found unprotected TV `Reset All Settings` wiping PINs (`F-02`), exported `TvSearchProvider` with no `readPermission` (`F-03`), and raw credentialed URLs shown in Phone Settings (`F-14`). |

---

### 1.2 Critical Cross-Audit Synergies & Corrections

Combining the two audits resolved three partial diagnoses where implementing either audit in isolation would have left a bug behind:

1. **Xtream EPG Storm (`F-01` + `NET-01` + `CONC-01`):**
   - *Antigravity (`NET-01`)* proposed capping `ingestXtreamEpg` to `channels.take(100)`. While necessary as a circuit breaker, it would still leave primary XMLTV broken 100% of the time because `PlaylistImporter.persist()` (`PlaylistImporter.kt:767`) passes the **redacted** `playlist.epgUrl` (`http://host/xmltv.php`) instead of `XtreamUrls.playableEpgUrl(...)` (*Arena `F-01`*).
   - Conversely, fixing only `playableEpgUrl` would still allow a misconfigured provider with a broken `/xmltv.php` to trigger the 30,000-call `simpleEpg`/`shortEpg` storm (*Antigravity `NET-01`*) and swallow `CancellationException` (*Antigravity `CONC-01`*).
   - **Combined Plan (`IMP-05`):** Fix authenticated XMLTV ingestion + unify `sourceId` hashing on redacted `playlist.epgUrl` + add per-playlist background EPG job cancellation + cap `ingestXtreamEpg` fallback to prioritized channels (favorites first, max 100) with chunked DB inserts and `CancellationException` propagation.

2. **Backup Restore Data Loss (`F-04` + `DATA-01`):**
   - *Antigravity (`DATA-01`)* rightly noted `ChannelOverrideEntity` has no foreign key and can be upserted directly into Room without checking `getChannel(id) != null`.
   - However, *Arena (`F-04`)* identified that **favorites, hidden flags, channel locks, and VOD watchlists** are columns on `channels` and `vod` rows — which do not exist until the user re-enters credentials for `XTREAM`, `ONE_STREAM`, or `STALKER` sources (and `BackupManager.kt:274` forgot `ONE_STREAM` and `STALKER` in its missing-credentials check).
   - **Combined Plan (`IMP-07`):** Upsert `channel_overrides` / `virtual_groups` / `channel_group_positions` directly into Room immediately **and** persist a lightweight `PendingRestoreState` (favorites, hidden, locked, watchlist IDs per `playlistId`) that `PlaylistImporter.persist()` automatically applies and clears on the first authenticated sync.

3. **Cast & Background Foreground Services (`F-05` + `SVC-01`):**
   - *Arena (`F-05`)* identified missing `onTimeout` handling for `dataSync` on SDK 35/36 and unguarded `setForeground` calls in periodic WorkManager workers (`EpgRefreshWorker`, `PlaylistUpdateWorker`).
   - *Antigravity (`SVC-01`)* identified that `CastGatewayService` using `foregroundServiceType="dataSync"` hits Android 14+'s hard 6-hour OS timeout during long sports broadcasts or continuous TV casting, whereas `FOREGROUND_SERVICE_MEDIA_PLAYBACK` is already declared in `AndroidManifest.xml:9`.
   - **Combined Plan (`IMP-09`):** Migrate `CastGatewayService` to `mediaPlayback` (passing `ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK` on API 29+), implement `onTimeout` defensively across services, and wrap WorkManager `setForeground` in a `setForegroundSafe` helper catching `ForegroundServiceStartNotAllowedException`.

---

## 2. Non-Negotiable Architecture Guardrails (`AGENTS.md` & `STATUS.md`)

Every task in this plan must adhere to the repository's standing contracts:

1. **`:core-domain` Purity:** `:core-domain` must remain pure Kotlin/JVM — zero `android.*` or `androidx.compose.*` imports. Shared policies (`ParentalSearchPolicy`, `EpgMatcher`, `LockSettings`) placed in `:core-domain` or `:core-import` must remain platform-free.
2. **Decoder Lifecycle & `PlayerBudget`:** Never release the shared main ExoPlayer decoder from `PlayerViewModel.onCleared()`, and never wrap `PlayerBudget.acquire*()` in `check(...)` / `require(...)` (refusal is an expected runtime state; `tools/static_checks.py` enforces this).
3. **Room Schema Contract:** Database is currently at **schema v18** (`NovaDatabase.kt`). Prefer zero-schema-change solutions where existing tables/DataStore suffice; if any Room entity/index changes, add an explicit `MIGRATION_18_19`, test it, and commit the exported `19.json` schema file.
4. **Privacy & Logging:** Never log stream URLs, Xtream/1-Stream/Stalker credentials, tokens, or `MobileSetupServer` pairing PINs.
5. **Cleartext HTTP Support:** Preserve cleartext HTTP support for IPTV provider streams/portals; do not force HTTPS upgrades.
6. **Monetization Copy:** Keep 1.0.x product copy accurate ("Premium coming soon" where gated; do not imply active Play Billing subscriptions are live unless explicitly enabled).
7. **Static & Flavor-Explicit Verification:** Run `python3 tools/static_checks.py` after every change (watching specifically for missing imports, trailing-lambda line breaks, mangled UTF-8 middle-dots, and `stringResource` inside `LazyListScope`), followed by both `tv` and `phone` Gradle unit/lint/compile tasks.

---

## 3. Master Cross-Reference Matrix (All 22 Work Items)

| Plan ID | Phase | Priority | Form Factor | Audit A (Arena) | Audit B (Antigravity) | Unified Work Item Title | Effort |
| :--- | :---: | :---: | :---: | :---: | :---: | :--- | :---: |
| **IMP-01** | 1 | **P0 Critical** | `Shared` | `F-02` | — | Atomic DataStore Settings Transactions & TV Reset PIN Guard | S |
| **IMP-02** | 1 | **P0 Critical** | `Shared` | `F-03` | `SEC-02`, `SEC-03` | End-to-End Parental Lock Enforcement (Channels, VOD, System Search, MultiView, Guide) | M |
| **IMP-03** | 1 | **P0 High** | `TV/Shared` | `F-06` | `SEC-01` | `MobileSetupServer` UTF-8 Byte Framing, `SecureRandom` PIN, Lockout & Same-Origin | S |
| **IMP-04** | 1 | **P1 Medium** | `Shared` | `F-14` | — | Phone Settings URL Redaction & `PasswordVault` Plaintext Fallback Surfacing | S |
| **IMP-05** | 2 | **P0 Critical** | `Shared` | `F-01` | `NET-01`, Rdmp | Authenticated Xtream XMLTV Ingest, Canonical `sourceId` & EPG Scraping Circuit Breaker | M |
| **IMP-06** | 2 | **P0 High** | `Shared` | `F-16` (part) | `CONC-01` | Coroutine `CancellationException` Propagation in Importers & `PlaylistOperationGate` Cleanup | S |
| **IMP-07** | 2 | **P0 High** | `Shared` | `F-04` | `DATA-01`, Rdmp | Lossless Backup Restore: Direct Override Upserts & Deferred Credential-Sync State | M |
| **IMP-08** | 2 | **P1 Medium** | `Shared` | `F-12` | `PARSE-01` | Sanitized FTS4 `MATCH` in `EpgRepository` & Exact-Before-Normalized `EpgMatcher` | S |
| **IMP-09** | 3 | **P1 High** | `Shared` | `F-05` | `SVC-01` | `CastGatewayService` `mediaPlayback` FGS Migration, API 35/36 `onTimeout` & Safe Worker FGS | S |
| **IMP-10** | 3 | **P1 Medium** | `Shared` | `F-11` | — | `PlayerBudget` Preview State Tracking & `CastStreamGateway` Token TTL + Cached NIC IP | S |
| **IMP-11** | 4 | **P1 High** | `Phone` | `F-08` | — | Scoped Phone `FLAG_KEEP_SCREEN_ON` / System Bars & Display Cutout / Bar Insets | S |
| **IMP-12** | 4 | **P1 High** | `Phone` | `F-09`, Rdmp | `UX-PHONE-01`, Rdmp | Auto-PiP, PiP Chrome Suppression, `RemoteAction` Controls & `MediaSession` Integration | M |
| **IMP-13** | 4 | **P1 Medium** | `Phone` | `F-16` (part) | `UX-PHONE-03`, Rdmp | Unified Touch Player Gesture Loop (Horizontal Scrubbing, Zero-Lag Drag, Dynamic Seek, Haptics) | M |
| **IMP-14** | 4 | **P1 Medium** | `Phone` | — | `UX-PHONE-02` | Cellular / Metered Network Streaming Warning & Optional Mobile Bitrate Cap | M |
| **IMP-15** | 4 | **P2 Medium** | `Phone` | `F-15`, `F-16` | — | `MobileGuideScreen` Timestamps, Future-Show Action Sheet & 48dp Touch Targets | S |
| **IMP-16** | 5 | **P1 High** | `TV` | `F-10` | `UX-TV-01`, Rdmp | `MultiViewViewModel` Empty-Favorites Fallback & `StreamResolver`-Backed Tile Retry | S |
| **IMP-17** | 5 | **P1 High** | `TV` | `F-07`, Rdmp | TV Rdmp #3 | `GuideViewModel` Background Assembly, Viewport EPG Virtualization & Initial Stalker Preview | L |
| **IMP-18** | 5 | **P2 Medium** | `TV` | `F-13` | — | `AddPlaylistRoute` Sub-Mode `BACK` Stack Handling & Initial D-Pad Focus Requesters | S |
| **IMP-19** | 6 | **P2 Feature** | `TV` | TV Rdmp | TV Rdmp #2 | Remote Numeric Keypad (`0–9`) Direct Channel Zapping Overlay in Player & Guide | M |
| **IMP-20** | 6 | **P2 Feature** | `Shared` | — | Phone Rdmp #3 | Android 14–16 Predictive Back (`enableOnBackInvokedCallback`) Across Phone & TV | S |
| **IMP-21** | 6 | **P2 Feature** | `Phone` | Phone Rdmp | — | Persistent Docked Phone Mini-Player Bar Across Bottom-Nav Browsing Tabs | M |
| **IMP-22** | 6 | **P2 Feature** | `TV` | TV Rdmp | — | TV Player Quick-Zap Channel Strip & Mini-EPG Scrubbing Overlay | M |

*(Effort scale: **S** = 0.5–1 day, **M** = 1.5–3 days, **L** = 3–5 days)*

---

## 4. Detailed Phased Implementation Specifications

---

### Phase 1: Security, Parental Integrity & Settings Concurrency (P0 Blocker)

**Goal:** Eliminate credential/PIN races, close all parental control bypasses across TV and Phone, and harden LAN pairing and credential storage.

---

#### IMP-01 — Atomic DataStore Settings Transactions & TV Reset PIN Guard
- **Source Audits:** Arena `F-02` (**Critical**)
- **Target Files:**
  - `app/src/main/java/com/nova/iptv/data/local/SettingsRepository.kt` (`#77-180`)
  - `app/src/main/java/com/nova/iptv/ui/settings/SettingsScreen.kt` (`#358-377`, `#991`, `#2248-2262`)
  - `app/src/main/java/com/nova/iptv/ui/mobile/settings/MobileSettingsScreen.kt` (`#265-268`)
- **Root Cause:**
  1. `SettingsViewModel.update(mut: (AppSettings) -> AppSettings)` evaluates `val next = mut(settings.value)` outside DataStore and calls `repo.update { next }`, overwriting concurrent mutations. On Phone, `onSetPin` runs PBKDF2 hashing asynchronously while `onUpdate { s.copy(parentalEnabled = true) }` immediately writes a stale snapshot with `parentalPinHash = ""`, silently erasing the PIN just created.
  2. TV `SettingsScreen` (`General -> Reset All Settings` at `#991`) invokes `vm.resetAll()` with zero PIN verification even when `s.parentalEnabled` is active.
- **Implementation Steps:**
  1. Ensure `SettingsRepository.update(transform: (AppSettings) -> AppSettings)` applies `transform` directly inside `dataStore.edit { prefs -> ... }` against the live `Preferences` state rather than a pre-computed `AppSettings` value.
  2. Change `SettingsViewModel.update(mut: (AppSettings) -> AppSettings)` to pass `mut` straight through to `repo.update(mut)`.
  3. Add a dedicated `suspend fun setPinAndEnableParental(pin: String)` on `SettingsRepository` / `SettingsViewModel` that computes the PBKDF2 hash first and atomically writes `parentalPinHash`, `parentalPinSalt`, and `parentalEnabled = true` in a single `dataStore.edit` block. Wire both `MobileSettingsScreen` and `SettingsScreen` first-time PIN setup flows to this method.
  4. In TV `SettingsScreen.kt` (`GeneralPane`, around `#991`), check `if (s.parentalEnabled && s.parentalPinHash.isNotBlank())` before calling `vm.resetAll()`; open `PinDialog` and execute `vm.resetAll()` only after `vm.verifyPin(pin)` returns `true` (matching Phone's guarded reset).
- **Verification & Tests:**
  - Add unit test in `ParentalSettingsPolicyTest.kt` (or `SettingsRepositoryTest.kt`) simulating concurrent `setPinAndEnableParental("1234")` + `update { it.copy(clock24h = true) }` and asserting both `verifyPin("1234") == true` and `parentalEnabled == true` survive.

---

#### IMP-02 — End-to-End Parental Lock Enforcement (Channels, VOD, System Search, MultiView, Guide)
- **Source Audits:** Arena `F-03` (**Critical**) + Antigravity `SEC-02` (**Low**) + Antigravity `SEC-03` (**Low**)
- **Target Files:**
  - `app/src/main/AndroidManifest.xml` (`#102-107`) & `app/src/tv/AndroidManifest.xml`
  - `app/src/main/java/com/nova/iptv/core/util/ParentalSearchPolicy.kt` (`#1-50`)
  - `app/src/main/java/com/nova/iptv/data/search/TvSearchProvider.kt` (`#69-95`)
  - `app/src/main/java/com/nova/iptv/data/playlist/PlaylistRepository.kt` (`#1055-1070`, `#1118-1133`)
  - `app/src/main/java/com/nova/iptv/data/playlist/VodPageQuery.kt` (`#29-88`)
  - `app/src/main/java/com/nova/iptv/ui/mobile/parental/MobileParentalPolicy.kt` & `MobileParentalGate.kt`
  - `app/src/main/java/com/nova/iptv/nav/MobileNavHost.kt` (`#90-103`, `#184-191`) & `NovaNavHost.kt`
  - `app/src/main/java/com/nova/iptv/ui/multiview/MultiViewViewModel.kt` (`#62-97`)
  - `app/src/main/java/com/nova/iptv/ui/player/PlayerViewModel.kt` (`#855-952`)
  - `app/src/main/java/com/nova/iptv/ui/guide/GuideViewModel.kt` (`#137-139`, `#444-462`)
- **Root Cause:**
  Parental controls currently leak across six distinct surfaces:
  1. `TvSearchProvider` is `android:exported="true"` with no `readPermission` on **both** `phone` and `tv` builds (`AndroidManifest.xml:102-107`), allowing any installed app on a phone/TV to query titles/posters via `content://studio.vesper.player.search/...`, and its `UNION ALL` SQL omits parental filtering on `vod` (`SEC-02`).
  2. In-app VOD search (`PlaylistRepository.vodHitLane`, `searchCategoryPaged`) omits `lockedGroups` filtering (`F-03`).
  3. Tapping a movie or series on Phone search (`MobileNavHost.kt:96-97`, `SEC-03`) or VOD browse grids navigates directly to `MobileDetailScreen` without checking `MobileParentalGate` when its category/genre is in `lockedGroups`.
  4. `MultiViewViewModel` loads `favorites`, `channels`, and saved tile IDs without filtering locked channels/groups (`F-03`).
  5. `PlayerViewModel.quickChannels` and `GuideViewModel` group chips / program search expose locked channels/groups (`F-03`).
- **Implementation Steps:**
  1. **Manifest Isolation:** Move `<provider android:name="com.nova.iptv.data.search.TvSearchProvider" ... />` (or override with `android:enabled="false" android:exported="false"` in `src/phone/AndroidManifest.xml`) so `TvSearchProvider` is **not exported on `phone`**. On `tv`, add `android:readPermission="android.permission.GLOBAL_SEARCH"` (standard Android TV Leanback search permission held by system search).
  2. **VOD Parental Policy (`ParentalSearchPolicy.kt` & `MobileParentalPolicy.kt`):**
     - Add `ParentalSearchPolicy.isVodAllowed(parentalEnabled: Boolean, genres: List<String>, lockedGroups: Set<String>): Boolean` (returns `false` when `parentalEnabled` and any trimmed genre/category is in `lockedGroups`).
     - Add `ParentalSearchPolicy.vodWhereClause(parentalEnabled: Boolean, lockedGroups: Set<String>, tableAlias: String = "")` so SQL queries on `vod` (`TvSearchProvider.kt`, `PlaylistRepository.vodHitLane`, `searchCategoryPaged`) exclude rows whose `TRIM(genresCsv)` (and comma-separated genres) match `lockedGroups`.
  3. **Navigation Gate for VOD (`MobileNavHost.kt` & `NovaNavHost.kt`):**
     - Extend `MobileParentalGate` and `TvParentalGate` with `openVod(vodId: String, action: () -> Unit)` (or unified `guard(targetKey: String, checkLocked: suspend () -> Boolean, action: () -> Unit)`).
     - Route `"movie"` and `"series"` taps in `MobileNavHost.navigateToSearchHit` (`#96-97`), `MobileHomeScreen`, `MobileMoviesScreen`, and TV `NovaNavHost` VOD detail launches through the gate so browsing rails that show locked categories prompt for PIN on tap, while search suggestions hide locked hits outright.
  4. **MultiView, Quick List & Guide Filtering:**
     - In `MultiViewViewModel.kt`, combine `settings.settings` into `favorites` and `channels` flows to exclude channels where `MobileParentalPolicy.isLocked(ch, s.asLockSettings())`, and scrub locked channels when restoring `savedIds` (`#78-88`).
     - In `PlayerViewModel.kt`, filter `quickChannels` (or require PIN unlock before switching to a locked channel via channel up/down or quick list).
     - In `GuideViewModel.kt`, filter `lockedGroups` out of `groups` chips when `parentalEnabled` is true and filter locked channels out of `GuideViewModel` program search results (`#444-462`).
- **Verification & Tests:**
  - Extend `ParentalSearchPolicyTest.kt` and `MobileParentalPolicyTest.kt` to cover `vodWhereClause`, `isVodAllowed`, `TvSearchProvider` SQL parameter ordering, and `MultiViewViewModel` locked-channel exclusion.

---

#### IMP-03 — `MobileSetupServer` UTF-8 Byte Framing, `SecureRandom` PIN, Lockout & Same-Origin
- **Source Audits:** Arena `F-06` (**High**) + Antigravity `SEC-01` (**High**)
- **Target Files:**
  - `app/src/main/java/com/nova/iptv/data/network/mobilesetup/MobileSetupServer.kt` (`#49-50`, `#96`, `#129`, `#167-191`, `#206-240`)
  - `app/src/main/java/com/nova/iptv/data/network/mobilesetup/MobileSetupPayload.kt`
- **Root Cause:**
  1. **UTF-8 Hang (`F-06`):** HTTP `Content-Length` is a *byte* count, but `MobileSetupServer` wraps `socket.getInputStream()` in a `BufferedReader` and reads `contentLength` *UTF-16 chars* (`CharArray(contentLength)`). Any non-ASCII UTF-8 character (`é`, `ü`, Arabic, Cyrillic, CJK, emoji) in playlist name, URL, username, or password produces fewer chars than bytes, causing `reader.read` to block until the 10-second socket timeout and fail pairing.
  2. **LAN Brute-Force & CSRF (`SEC-01`, `F-06`):** Uses `kotlin.random.Random` instead of `SecureRandom`, sends `Access-Control-Allow-Origin: *` on all responses, spawns unbounded socket coroutines, and allows unlimited 6-digit PIN guesses with zero lockout.
- **Implementation Steps:**
  1. **Byte-Exact HTTP Parser:** Parse headers directly from a buffered `InputStream` scanning for `\r\n\r\n` in `ISO_8859_1`, validate `0 <= contentLength <= MAX_BODY_BYTES` (64 KB), read exactly `contentLength` raw bytes into a `ByteArray` loop, and decode via `bodyBytes.decodeToString()` (`Charsets.UTF_8`).
  2. **`SecureRandom` & Constant-Time Lockout:**
     - Generate the 6-digit PIN via `java.security.SecureRandom().nextInt(1_000_000)`.
     - Compare submitted PIN bytes with `MessageDigest.isEqual(...)` inside `MobileSetupPairingPolicy.isAuthorized`.
     - Track failed attempts via `AtomicInteger(0)`. After `MAX_FAILED_ATTEMPTS = 5` wrong PINs, immediately stop/rotate the pairing session and expose a `LockedOut` / regenerated-PIN state to the TV UI.
  3. **Remove Wildcard CORS & Enforce Same-Origin:**
     - Delete `Access-Control-Allow-Origin: *` headers and wildcard `OPTIONS` handlers. The pairing HTML form is served directly by `GET /` on the same `http://<tv-ip>:<port>` origin; validate that `POST /api/playlist` either omits `Origin` (non-CORS same-origin) or matches `Host` (`http://$hostHeader`).
  4. **Bounded Concurrency:** Guard client socket handling with `Semaphore(8)` (rejecting excess simultaneous sockets immediately).
- **Verification & Tests:**
  - Add unit tests with multi-byte UTF-8 payloads (`"Café Münchner 📺"`, non-ASCII passwords), oversized `Content-Length` rejection, cross-origin `Origin: https://evil.example` `403` rejection, and 5-attempt brute-force lockout.

---

#### IMP-04 — Phone Settings URL Redaction & `PasswordVault` Plaintext Fallback Surfacing
- **Source Audits:** Arena `F-14` (**Medium**)
- **Target Files:**
  - `app/src/main/java/com/nova/iptv/ui/mobile/settings/MobileSettingsScreen.kt` (`#522-531`)
  - `app/src/main/java/com/nova/iptv/data/local/PasswordVault.kt` (`#56-70`)
  - `app/src/main/java/com/nova/iptv/ui/settings/SettingsScreen.kt` (`DiagnosticsRoute`, `#905-938`)
- **Root Cause:**
  1. `MobileSettingsScreen` renders raw `playlist.url` in source cards, exposing inline `?username=...&password=...` M3U query strings on screen (whereas TV `SettingsComponents.kt:259` properly calls `XtreamUrls.safeSourceLabel(pl.url)`).
  2. When Android Keystore `EncryptedSharedPreferences` fails on broken OEM ROMs, `PasswordVault` silently falls back to unencrypted `SharedPreferences("nova_vault_fallback")` and sets `vaultFallback = true` in DataStore, but `DiagnosticsRoute` never displays `s.vaultFallback` and no warning banner informs the user.
- **Implementation Steps:**
  1. Replace `playlist.url` display in `MobileSettingsScreen.kt:522-531` (and check `MobileSourceEditor.kt` preview labels) with `XtreamUrls.safeSourceLabel(playlist.url)`.
  2. Add a visible warning row in TV `DiagnosticsRoute` (`SettingsScreen.kt:905-938`) and Phone Settings Security/Diagnostics section when `s.vaultFallback == true` explaining that hardware credential encryption was unavailable on this device.
  3. In `PasswordVault`, attempt one Keystore recovery (`deleteSharedPreferences` of corrupted encrypted file before falling back) when `GeneralSecurityException` / `AEADBadTagException` occurs on fresh/empty installs so transient Keystore corruption does not permanently downgrade encryption.
- **Verification & Tests:**
  - Unit-test `XtreamUrls.safeSourceLabel` coverage on M3U URLs with embedded credentials and verify `MobileSettingsScreen` contains zero raw `playlist.url` text nodes.

---

### Phase 2: Provider Protocol Safety, Importer Concurrency & Data Integrity (P0)

**Goal:** Stop provider IP bans from per-channel EPG storms, prevent cancelled syncs from downloading 200 MB M3U files, make backup restores 100% lossless on authenticated sources, and harden FTS/EPG matching.

---

#### IMP-05 — Authenticated Xtream XMLTV Ingest, Canonical `sourceId` & EPG Scraping Circuit Breaker
- **Source Audits:** Arena `F-01` (**Critical**) + Antigravity `NET-01` (**High**) + Both Roadmaps
- **Target Files:**
  - `app/src/main/java/com/nova/iptv/data/playlist/PlaylistImporter.kt` (`#522`, `#577`, `#764-835`)
  - `app/src/main/java/com/nova/iptv/data/epg/EpgRepository.kt` (`#118`, `#352`)
  - `app/src/main/java/com/nova/iptv/data/local/PlaylistDeletion.kt` (`#42-44`)
  - `app/src/main/java/com/nova/iptv/data/epg/EpgRefreshWorker.kt`
- **Root Cause:**
  1. `PlaylistImporter` persists `playlist.epgUrl = "$root/xmltv.php"` (redacted for DB safety), then at `persist()` (`#767`) calls `epg.ingestUrl(playlist.id, playlist.epgUrl, shiftHours)` **without** attaching `username` and `password`! Every Xtream/1-Stream XMLTV download therefore fails with HTTP 401/403/empty.
  2. That guaranteed failure triggers `ingestXtreamEpg` (`#804-830`), which launches `channels.size` coroutines (`10,000–30,000+`) across `Semaphore(8)` calling `simpleEpg` + fallback `shortEpg` (`20,000–60,000` HTTP calls), getting users IP-banned by providers and spiking heap via `.awaitAll().flatten()`.
  3. `EpgRefreshWorker` passes the *credentialed* URL to `epg.ingestUrl`, which computes `sourceId = sha1(url)` on the credentialed string, whereas `PlaylistDeletion.kt:42-44` computes `sha1(playlist.epgUrl)` on the *redacted* string — leaving orphaned `xmltv_channels` rows after playlist deletion and password rotation.
  4. `backgroundScope.launch` in `persist()` is untracked per playlist, allowing overlapping background EPG ingests on rapid refreshes or after playlist deletion.
- **Implementation Steps:**
  1. **Canonical `sourceId`:** Add an optional `sourceKey: String = url` parameter to `EpgRepository.ingestUrl(playlistId: String, fetchUrl: String, shiftHours: Int, sourceKey: String = XtreamUrls.redactUrl(fetchUrl))`. Compute `sourceId = sha1(sourceKey)` so `PlaylistImporter`, `EpgRefreshWorker`, and `PlaylistDeletion` **all** hash the identical redacted URL!
  2. **Authenticated XMLTV Fetch:** In `PlaylistImporter.persist()`, resolve `val fetchEpgUrl = XtreamUrls.playableEpgUrl(playlist, PlaylistCredentials(playlist.username, password))` and pass `fetchUrl = fetchEpgUrl, sourceKey = playlist.epgUrl` to `epg.ingestUrl(...)`.
  3. **Per-Playlist Background EPG Job Registry:** Track in-flight background EPG jobs in `ConcurrentHashMap<String, Job>` on `PlaylistImporter`: cancel any prior EPG job for `playlist.id` before launching a new one, and expose `cancelEpgSync(playlistId: String)` to call during playlist deletion.
  4. **Circuit-Break `ingestXtreamEpg`:**
     - Prioritize channels: `channels.sortedByDescending { it.favorite }.take(MAX_XTREAM_FALLBACK_CHANNELS)` where `MAX_XTREAM_FALLBACK_CHANNELS = 100`.
     - Lower concurrency to `Semaphore(4)` and add an early-abort circuit breaker: if the first 8 consecutive requests fail with HTTP `401`/`403`/`429`/`5xx`, abort the loop immediately instead of making 92 more failing calls.
     - Process in chunks of 25 channels (`chunked(25)`), calling `epg.ingestPrograms(batch)` per chunk rather than holding all programs in memory via `.awaitAll().flatten()`.
- **Verification & Tests:**
  - Unit-test that `PlaylistImporter` calls `epg.ingestUrl` with the credentialed `xmltv.php?username=...&password=...` URL while `sourceKey` equals the redacted `playlist.epgUrl` matching `PlaylistDeletion`.
  - Unit-test `ingestXtreamEpg` with 5,000 synthetic channels and verify <= 100 HTTP calls are made, favorites come first, and HTTP 429 trips the circuit breaker.

---

#### IMP-06 — Coroutine `CancellationException` Propagation in Importers & `PlaylistOperationGate` Cleanup
- **Source Audits:** Antigravity `CONC-01` (**Medium**) + Arena `F-16` (`PlaylistOperationGate`)
- **Target Files:**
  - `app/src/main/java/com/nova/iptv/data/playlist/PlaylistImporter.kt` (`#360-425`, `#770-830`)
  - `app/src/main/java/com/nova/iptv/data/epg/EpgRepository.kt`
  - `app/src/main/java/com/nova/iptv/data/playlist/PlaylistOperationGate.kt` (`#36`)
- **Root Cause:**
  1. Kotlin's `runCatching` catches `Throwable`, including `kotlinx.coroutines.CancellationException`. In `PlaylistImporter.importXtream` (`#372-417`), cancelling an in-flight Xtream import causes `live = async { runCatching { xtreamApi.liveStreams(...) } }` to return `Result.failure(CancellationException)`. Line `414` (`streamResults.first.getOrElse { ... return@runCatching importM3uPlus(...) }`) mistakes cancellation for an API error and launches a full **50–200 MB M3U download**!
  2. The same bug appears in `ingestXtreamEpg` (`#812-816`), where cancelling `simpleEpg` falls into `getOrElse` and fires a second `shortEpg` network call per channel.
  3. `PlaylistOperationGate` (`#36`) retains per-playlist `Mutex` entries in an unbounded `ConcurrentHashMap` even after playlists are deleted.
- **Implementation Steps:**
  1. Introduce an inline helper `suspend inline fun <T> suspendRunCatching(block: () -> T): Result<T>` (in `core/util/Coroutines.kt` or `PlaylistImporter.kt`) that explicitly rethrows `CancellationException`:
     ```kotlin
     inline fun <T> cancellableRunCatching(block: () -> T): Result<T> = try {
         Result.success(block())
     } catch (ce: CancellationException) {
         throw ce
     } catch (t: Throwable) {
         Result.failure(t)
     }
     ```
  2. Replace all `runCatching` wrappers around `suspend` calls in `PlaylistImporter.kt` (`liveCats`, `vodCats`, `seriesCats`, `live`, `vod`, `series`, `ingestXtreamEpg`, `importUrl`, `importStalker`) and `EpgRepository.kt` with `cancellableRunCatching`, and guard `.getOrElse { if (it is CancellationException) throw it ... }` defensively.
  3. Add `remove(playlistId: String)` (or reference-counted cleanup after `withExclusive` deletion) to `PlaylistOperationGate` so deleted playlist IDs do not accumulate stale `Mutex` instances.
- **Verification & Tests:**
  - Add a coroutine cancellation unit test on `PlaylistImporter.importXtream` that cancels the parent `Job` mid-`liveStreams()` and asserts `importM3uPlus` (`OkHttp` M3U call) is **never** invoked and `CancellationException` propagates cleanly.

---

#### IMP-07 — Lossless Backup Restore: Direct Override Upserts & Deferred Credential-Sync State
- **Source Audits:** Arena `F-04` (**High**) + Antigravity `DATA-01` (**High**) + Both Roadmaps
- **Target Files:**
  - `app/src/main/java/com/nova/iptv/data/backup/BackupManager.kt` (`#159-165`, `#267-356`)
  - `app/src/main/java/com/nova/iptv/data/local/SettingsRepository.kt` (or a small JSON preference key for pending restore state — **no Room schema bump required!**)
  - `app/src/main/java/com/nova/iptv/data/playlist/PlaylistImporter.kt` (`persist()`)
- **Root Cause:**
  By security design, exported backups omit passwords/tokens (`BackupManager.kt:161`). On restore to a new device:
  1. Line `274` checks only `pl.type == PlaylistType.XTREAM` for missing credentials — missing `PlaylistType.ONE_STREAM` (`isXtreamLike`) and `PlaylistType.STALKER`.
  2. Line `281` calls `importer.refresh(pl)` even when credentials are missing, wasting network calls and leaving `channels` and `vod` empty.
  3. Lines `295-330` guard `channelOverrides` with `if (playlists.getChannel(override.channelId) != null)` and issue `UPDATE channels SET favorite=1 / hidden=1 / locked=1` and `UPDATE vod SET watchlist=1` against 0 rows — permanently discarding **all** custom channel numbers, renames, group moves, favorites, hidden channels, channel locks, and VOD watchlists!
- **Implementation Steps:**
  1. **Direct Room Upserts for Overrides (`DATA-01`):** `ChannelOverrideEntity` (`Entities.kt:190`) intentionally has **no** foreign key to `channels`. In `BackupManager.importBackup`, upsert `ChannelOverrideEntity` directly via `db.channelOverrides().upsert(...)` (and likewise restore `channel_group_positions` and `virtual_groups` / `virtual_group_channels`) unconditionally — whether or not `channels` rows have synced yet!
  2. **Smart Credential Pre-Check (`F-04`):** Check credential readiness across **all** authenticated source types:
     - `pl.type.isXtreamLike`: requires non-blank password in `PasswordVault` (or inline credentials).
     - `pl.type == PlaylistType.STALKER`: requires MAC/token credentials in `PasswordVault` / playlist config.
     - Skip `importer.refresh(pl)` when required credentials are missing and record the playlist in `RestoreResult.playlistsNeedingCredentials`.
  3. **Deferred Restore State for Row Flags (`F-04`):**
     - Store a compact JSON map `pendingRestoreFlags: Map<String, PendingPlaylistFlags>` in DataStore (`favoriteChannelIds`, `hiddenChannelIds`, `lockedChannelIds`, `watchlistVodIds` partitioned by `playlistId` prefix) for any IDs whose `channels`/`vod` rows did not yet exist during `importBackup`.
     - At the end of `PlaylistImporter.persist()`, check if `pendingRestoreFlags[playlist.id]` exists; if so, apply those `favorite`, `hidden`, `locked`, and `watchlist` flags to the newly imported rows in the same DB transaction and clear `pendingRestoreFlags[playlist.id]`.
- **Verification & Tests:**
  - Add an end-to-end unit/Robolectric test: export backup with an Xtream + Stalker playlist containing custom channel numbers, renames, favorites, hidden channels, locked channels, and VOD watchlist -> wipe DB & `PasswordVault` -> `importBackup` -> verify overrides already exist in `channel_overrides` and `playlistsNeedingCredentials` lists both sources -> supply password and run `importXtream` -> verify all favorites, hidden, locked, and watchlist items are 100% restored.

---

#### IMP-08 — Sanitized FTS4 `MATCH` in `EpgRepository` & Exact-Before-Normalized `EpgMatcher`
- **Source Audits:** Arena `F-12` (**Medium**) + Antigravity `PARSE-01` (**Low**)
- **Target Files:**
  - `app/src/main/java/com/nova/iptv/data/epg/EpgRepository.kt` (`#105-108`)
  - `app/src/main/java/com/nova/iptv/data/local/dao/Daos.kt` (`#599-604`)
  - `core-import/src/main/kotlin/com/nova/iptv/core/imports/EpgMatcher.kt` (`#19-61`)
- **Root Cause:**
  1. `EpgRepository.searchTitles(query)` passes raw user input (`"${query.trim()}*"`) directly into SQLite FTS4 `MATCH` without `FtsSearchQuery.prefix(query)`. Characters like `"`, `-`, `(`, `)`, `:`, or `*` (`"M*A*S*H"`, `"Spider-Man"`, `"CSI: Miami"`) throw `SQLiteException: malformed MATCH expression`. The query also omits `playlistId` scoping, `c.hidden = 0`, and parental filtering.
  2. In `EpgMatcher.kt:25-33`, `byName` stores both `normalize(n)` and `n.lowercase()` in the **same** map, and looks up `byName[norm] ?: byName[ch.name.lowercase()]` (`#41`) — prioritizing the quality-stripped normalized key *over* an exact display-name match! Thus `"Sky Sports 4K"` and `"Sky Sports HD"` both normalize to `"SKY SPORTS"`, and `"Sky Sports 4K"` gets matched to `"Sky Sports HD"`'s EPG even when XMLTV has a dedicated `"Sky Sports 4K"` display name.
- **Implementation Steps:**
  1. **Safe EPG FTS Search (`F-12`):**
     - Sanitize `val match = FtsSearchQuery.prefix(query); if (match.isBlank()) return emptyList()`.
     - Update `ProgramDao.searchTitles` (`Daos.kt:599-604`) to accept `scopePlaylistIds: List<String>`, join `INNER JOIN channels c ON c.id = p.channelId`, enforce `c.playlistId IN (:scopePlaylistIds) AND c.hidden = 0`, and filter through `ParentalSearchPolicy.isChannelAllowed(...)`.
  2. **Two-Tier `EpgMatcher` Lookup (`PARSE-01`):**
     - Separate `byExactName: HashMap<String, ParsedXmltvChannel>` (keyed by `n.trim().lowercase(Locale.ROOT)`) from `byNormalizedName: HashMap<String, ParsedXmltvChannel>` (keyed by `normalize(n, extraTokens)`).
     - Also track ambiguous normalized collisions (`ambiguousNormalized: HashSet<String>`) or prefer exact match strictly first:
       1. Exact `epgId` match (`EXACT_ID`)
       2. Exact case-insensitive `ch.name` match in `byExactName` (`NORMALIZED_NAME`)
       3. Bracket-stripped *quality-preserving* match (keeps `4K`/`UHD`/`HD`/`FHD` distinct when XMLTV distinguishes them)
       4. Full token-stripped `byNormalizedName[norm]` fallback when no quality-specific XMLTV entry exists.
- **Verification & Tests:**
  - Add unit tests in `core-import/src/test/kotlin/.../EpgMatcherTest.kt` verifying `"Channel 4K"` and `"Channel HD"` match their respective XMLTV entries without collision while `"BBC One FHD"` still falls back to `"BBC One"` when XMLTV only has `"BBC One"`.
  - Add unit test for `FtsSearchQuery.prefix("M*A*S*H: (1972) - \"Pilot\"")` in `EpgRepository.searchTitles`.

---

### Phase 3: Android 12–16 Foreground Services, Decoder Budget & Cast Gateway (P1)

**Goal:** Prevent Android 12–16 background FGS crashes, eliminate the 6-hour Android 14+ Cast cutoff, fix `PlayerBudget` preview count drift, and plug `CastStreamGateway` memory leaks.

---

#### IMP-09 — `CastGatewayService` `mediaPlayback` FGS Migration, API 35/36 `onTimeout` & Safe Worker FGS
- **Source Audits:** Arena `F-05` (**High**) + Antigravity `SVC-01` (**Medium**)
- **Target Files:**
  - `app/src/main/AndroidManifest.xml` (`#115-119`)
  - `app/src/main/java/com/nova/iptv/data/cast/CastGatewayService.kt` (`#23-41`)
  - `app/src/main/java/com/nova/iptv/data/epg/EpgRefreshWorker.kt` (`#50-65`)
  - `app/src/main/java/com/nova/iptv/data/playlist/PlaylistUpdateWorker.kt` (`#50-65`)
  - `app/src/main/java/com/nova/iptv/data/recordings/RecordingService.kt`
- **Root Cause:**
  1. `CastGatewayService` declares `android:foregroundServiceType="dataSync"` (`AndroidManifest.xml:118`), which Android 14/15/16 (`targetSdk = 36`) terminates after a cumulative 6 hours in 24 hours — killing long sports/live TV Cast sessions — and omits `onTimeout(startId, fgsType)` (crashing with `RemoteServiceException` on SDK 35/36 if timed out). Note that `FOREGROUND_SERVICE_MEDIA_PLAYBACK` is **already** declared in `AndroidManifest.xml:9`.
  2. `EpgRefreshWorker` (`#53`) and `PlaylistUpdateWorker` (`#54`) call `setForeground(foregroundInfo(...))` unconditionally in background periodic runs without passing `ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC` on API 29+ and without catching `ForegroundServiceStartNotAllowedException` (API 31+), crashing background syncs when Android denies FGS promotion.
- **Implementation Steps:**
  1. **Migrate `CastGatewayService` to `mediaPlayback`:**
     - Update `AndroidManifest.xml:118` to `android:foregroundServiceType="mediaPlayback"`.
     - In `CastGatewayService.onStartCommand`, call `ServiceCompat.startForeground(this, NOTIFICATION_ID, notification(title), if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0)`.
     - Override both `onTimeout(startId: Int)` and `onTimeout(startId: Int, fgsType: Int)` on `CastGatewayService` and `RecordingService` to cleanly stop streams and call `stopSelf(startId)` rather than crashing.
  2. **Safe Worker Foreground Promotion:**
     - In `EpgRefreshWorker` and `PlaylistUpdateWorker`, construct `ForegroundInfo(id, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)` when `Build.VERSION.SDK_INT >= 29`.
     - Wrap `setForeground(...)` in `runCatching { setForeground(...) }` (rethrow `CancellationException`, log & continue regular background work on `ForegroundServiceStartNotAllowedException` / `IllegalStateException`). WorkManager already supports running periodic workers without FGS when within standard execution quotas.
- **Verification & Tests:**
  - Verify `./gradlew :app:lintTvDebug :app:lintPhoneDebug` passes ForegroundServiceType lint rules cleanly on `targetSdk = 36`.

---

#### IMP-10 — `PlayerBudget` Preview State Tracking & `CastStreamGateway` Token TTL + Cached NIC IP
- **Source Audits:** Arena `F-11` (**Medium**)
- **Target Files:**
  - `app/src/main/java/com/nova/iptv/core/perf/PlayerBudget.kt` (`#45-65`)
  - `app/src/main/java/com/nova/iptv/data/cast/CastStreamGateway.kt` (`#51`, `#143`, `#239`)
- **Root Cause:**
  1. `PlayerBudget` tracks `Mode.IDLE`, `Mode.FULLSCREEN`, and `Mode.MULTIVIEW`, but `acquirePreview()` / `releasePreview()` directly increment/decrement `activeDecoders` without tracking whether a preview slot is actually held. Duplicate `releasePreview()` or interleaved `acquireFullscreen()` transitions corrupt `activeDecoders` and permanently starve subsequent MultiView tiles or previews on low-RAM TV boxes (`maxDecoders = 2`).
  2. `CastStreamGateway.entries` (`ConcurrentHashMap<String, Entry>`) registers a fresh random token for **every HLS segment URL** inside rewritten `.m3u8` playlists and never evicts expired entries — growing unboundedly over hours of live HLS casting. It also calls `NetworkInterface.getNetworkInterfaces()` on **every single line** of every rewritten `.m3u8` manifest (`#143`, `#239`).
- **Implementation Steps:**
  1. **Idempotent Preview Slot in `PlayerBudget`:**
     - Add `private var previewHeld: Boolean = false` inside `PlayerBudget`'s `@Synchronized` lock.
     - `acquirePreview()`: if `previewHeld` is already `true`, return `true` without incrementing `activeDecoders`; if `mode == Mode.MULTIVIEW` or `activeDecoders >= maxDecoders`, return `false` (remember `AGENTS.md`: callers must handle `false` gracefully, never `check(...)`); otherwise set `previewHeld = true` and increment `activeDecoders`.
     - `releasePreview()`: only decrement `activeDecoders` when `previewHeld == true`, then set `previewHeld = false`. Ensure `releaseAll()` resets `previewHeld = false`.
  2. **Bounded TTL Cache & Cached LAN Host in `CastStreamGateway`:**
     - Add `createdAtMs: Long` to `CastStreamGateway.Entry` and cap `entries` at e.g. `2,048` entries with sliding TTL eviction (`15 minutes` for segment tokens; keep root manifest token pinned while active). Deduplicate segment URL -> token mapping (`urlToToken`) so repeated playlist refreshes reuse tokens for identical segment URLs!
     - Resolve `lanAddress()` **once** per `.m3u8` rewrite (and cache for 30 seconds invalidated on network callback) instead of calling `NetworkInterface.getNetworkInterfaces()` per manifest line.
- **Verification & Tests:**
  - Add unit tests for `PlayerBudget` covering double `acquirePreview()`, double `releasePreview()`, `Preview -> Fullscreen -> Release`, and `Preview refused during MultiView` on `maxDecoders = 2`.
  - Add unit test for `CastStreamGateway` rewriting a 500-segment HLS manifest multiple times verifying bounded map size and reuse of segment tokens.

---

### Phase 4: Phone System UX, PiP, MediaSession & Touch Player Overhaul (P1)

**Goal:** Deliver a first-class modern Android phone media player experience: normal battery/system bars outside playback, seamless auto-PiP with clean chrome and `MediaSession` controls, conflict-free horizontal/vertical touch gestures, cellular data protection, and accessible touch targets.

---

#### IMP-11 — Scoped Phone `FLAG_KEEP_SCREEN_ON` / System Bars & Display Cutout / Bar Insets
- **Source Audits:** Arena `F-08` (**High**)
- **Target Files:**
  - `app/src/main/java/com/nova/iptv/MainActivity.kt` (`#61-65`, `#134-143`)
  - `app/src/main/java/com/nova/iptv/ui/mobile/player/MobilePlayerScreen.kt` (`#548-555`, top/bottom chrome)
  - `app/src/main/java/com/nova/iptv/ui/mobile/vod/MobileDetailScreen.kt` (`#189-215`)
- **Root Cause:**
  1. `MainActivity.onCreate` unconditionally sets `window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)` and `hideSystemBars()` for **both** TV and Phone flavors! On phones, browsing `MobileHomeScreen`, `MobileLiveScreen`, or `MobileSettingsScreen` hides the status bar (clock, battery, signal) and prevents the display from ever sleeping, draining battery and risking OLED burn-in.
  2. `MobilePlayerScreen` top controls and `MobileDetailScreen` hero back/watchlist buttons lack `windowInsetsPadding(WindowInsets.safeDrawing)` / `displayCutoutPadding()`, colliding with camera punch-holes in landscape and status bars in portrait.
- **Implementation Steps:**
  1. In `MainActivity.kt`, apply global `FLAG_KEEP_SCREEN_ON` and `hideSystemBars()` **only** when `isTvDevice()` is `true`. On phones, call `WindowCompat.setDecorFitsSystemWindows(window, false)` with visible edge-to-edge status/navigation bars by default.
  2. In `MobilePlayerScreen.kt`, use a `DisposableEffect(playing)` that sets `activity.window.addFlags(FLAG_KEEP_SCREEN_ON)` while active/playing and clears `FLAG_KEEP_SCREEN_ON` on dispose, and toggles immersive `WindowInsetsControllerCompat` (`BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE`) only while inside `MobilePlayerScreen` (restoring system bars on exit!).
  3. Apply `Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top))` to `MobilePlayerScreen` top overlay and `MobileDetailScreen` hero top action bar, and bottom navigation/cutout padding to bottom player controls.
- **Verification & Tests:**
  - Verify on Phone debug build / Robolectric window flags test that `MobileHomeScreen` has system bars visible and `FLAG_KEEP_SCREEN_ON` cleared, while `MobilePlayerScreen` enables immersive mode and `FLAG_KEEP_SCREEN_ON` during playback and restores both on back navigation.

---

#### IMP-12 — Auto-PiP, PiP Chrome Suppression, `RemoteAction` Controls & `MediaSession` Integration
- **Source Audits:** Arena `F-09` (**High**) + Antigravity `UX-PHONE-01` (**Medium**) + Both Roadmaps
- **Target Files:**
  - `app/build.gradle.kts` (`#113-116`, add `androidx.media3:media3-session` matching existing Media3 version)
  - `app/src/main/java/com/nova/iptv/MainActivity.kt` (`#49`, `#120-132`)
  - `app/src/main/java/com/nova/iptv/data/player/PlayerManager.kt`
  - `app/src/main/java/com/nova/iptv/ui/mobile/player/MobilePlayerScreen.kt` (`#175-235`, `#319-340`)
- **Root Cause:**
  1. `MainActivity.kt:128` hardcodes `setAutoEnterEnabled(false)` and never overrides `onUserLeaveHint()` for Android 8–11 (`UX-PHONE-01`). Swiping Home kills/backgrounds video instead of entering PiP.
  2. When manually entering PiP, `MobilePlayerScreen` does not observe `Activity.isInPictureInPictureMode`, so full-screen top/bottom control bars, badges, and touch interceptors render cramped inside the tiny 200dp PiP window (`F-09`).
  3. PiP `PictureInPictureParams` defines zero `RemoteAction`s (no Play/Pause button in PiP window), and the app has no `MediaSession`, so Bluetooth earpieces, Android lockscreen/shade media controls, and Wear OS controls cannot pause/resume playback (`F-09`).
- **Implementation Steps:**
  1. **Add `media3-session`:** Add `implementation("androidx.media3:media3-session:<media3Version>")` in `app/build.gradle.kts` (using the exact version already pinned in `gradle/libs.versions.toml` / `app/build.gradle.kts` — offline/cached or Maven Central/Google check; *note*: verify Gradle dependency cache first in sandbox before changing `build.gradle.kts`, and if AndroidX Google Maven repo is unreachable in sandbox, implement `android.media.session.MediaSession` from platform SDK 26+ with zero external dependency!).
     - *Sandbox-Safe Note:* Platform `android.media.session.MediaSession` (built into Android SDK since API 21) + `BroadcastReceiver` `RemoteAction`s for PiP require **zero** external Maven downloads while providing full Bluetooth/headset/PiP transport control if `dl.google.com` is blocked in restricted CI environments! Prefer `media3-session` if cached in `.gradle`, otherwise bridge cleanly via platform `MediaSession`.
  2. **Dynamic `PictureInPictureParams` & `onUserLeaveHint` (`MainActivity.kt`):**
     - Add `updatePlayerPiPState(active: Boolean, playing: Boolean, videoRatio: Rational?)` on `MainActivity`.
     - On API 31+, set `setAutoEnterEnabled(active && playing)`, `setSeamlessResizeEnabled(true)`, clamped `setAspectRatio(...)` (`0.42f..2.38f`), `setSourceRectHint(...)`, and `setActions(listOf(playPauseRemoteAction))`.
     - On API 26–30, override `onUserLeaveHint()` to call `enterPlayerPictureInPicture(...)` when `playerPiPActive && playerPiPPlaying`.
     - Register a `BroadcastReceiver` (`RECEIVER_NOT_EXPORTED`) for `ACTION_PIP_TOGGLE_PLAY` that toggles `playerManager` play/pause and refreshes `PictureInPictureParams`.
  3. **Hide Chrome in PiP (`MobilePlayerScreen.kt`):**
     - Observe `OnPictureInPictureModeChangedProvider` via `DisposableEffect(activity)` into `var isInPipMode by remember { mutableStateOf(activity?.isInPictureInPictureMode == true) }`.
     - When `isInPipMode == true`, render **only** `PlayerSurface` (and minimal buffering spinner if stalled) — suppressing all top/bottom bars, gesture overlays, aspect badges, and bottom sheets, and ensuring `DisposableEffect` does **not** pause playback when transitioning into PiP (`lifecycle ON_PAUSE` happens when entering PiP on Android — pause only in `ON_STOP` when `!activity.isInPictureInPictureMode`!).
- **Verification & Tests:**
  - Verify `ON_PAUSE` vs `ON_STOP` lifecycle behavior during PiP entry so audio/video continues uninterrupted in PiP and stops cleanly when the PiP window is dismissed.

---

#### IMP-13 — Unified Touch Player Gesture Loop (Horizontal Scrubbing, Zero-Lag Drag, Dynamic Seek, Haptics)
- **Source Audits:** Antigravity `UX-PHONE-03` (**Medium**) + Arena `F-16` (Player seek & haptics) + Both Roadmaps
- **Target Files:**
  - `app/src/main/java/com/nova/iptv/ui/mobile/player/MobilePlayerScreen.kt` (`#118`, `#246-288`, `#858`)
- **Root Cause:**
  1. `MobilePlayerScreen.kt:246-288` chains two separate `Modifier.pointerInput(Unit)` blocks (`detectTapGestures` with `onDoubleTap` followed by `detectVerticalDragGestures`), introducing pointer contention/slop lag on volume/brightness swipes and providing **no horizontal touch scrubbing** for VOD/catchup streams.
  2. `SEEK_STEP_MS` is hardcoded to `10_000L` (`#118`), ignoring the user's configured `settings.seekStepSec` (`5s / 10s / 15s / 30s / 60s`), and double-tap seek / play toggles do not fire `MobileHaptics`.
- **Implementation Steps:**
  1. Wire `val seekStepMs = settings.seekStepSec.coerceIn(5, 120) * 1_000L` from `SettingsRepository` into `MobilePlayerScreen` (replacing hardcoded `SEEK_STEP_MS`).
  2. Replace the two chained `pointerInput` blocks with a single unified gesture modifier (or clean directional drag recognizer + tap recognizer on non-dragged pointers):
     - **Single Tap:** Toggle `controlsVisible` (or close `optionsOpen`).
     - **Double Tap:** Left 35% -> `-seekStepMs` + `mobileHaptics.tick()`; Right 35% -> `+seekStepMs` + `mobileHaptics.tick()`; Center 30% -> `vm.togglePlayback()` + `mobileHaptics.click()`.
     - **Axis-Locked Drag (locked immediately once `touchSlop` is exceeded):**
       - If `abs(dx) > abs(dy)` and stream is seekable (`VOD` / `EPISODE` / catchup): enter **Horizontal Scrub Mode** showing a live target timestamp preview badge (`+01:24 / 01:42:10`) and commit `vm.seekTo(previewPositionMs)` on finger lift (`onDragEnd`) with `mobileHaptics.tick()`.
       - If `abs(dy) >= abs(dx)`: enter **Vertical Adjust Mode** — left half adjusts window brightness, right half adjusts stream volume — immediately without waiting for the 300ms double-tap timeout!
- **Verification & Tests:**
  - Extract pure gesture math (`computeHorizontalScrubTargetMs`, `classifyDragAxis`, `doubleTapZone`) into unit-testable functions and add unit tests covering live (unseekable) vs VOD streams and configured `seekStepSec` values.

---

#### IMP-14 — Cellular / Metered Network Streaming Warning & Optional Mobile Bitrate Cap
- **Source Audits:** Antigravity `UX-PHONE-02` (**Medium**)
- **Target Files:**
  - `core-domain/src/main/kotlin/com/nova/iptv/domain/model/Models.kt` (`AppSettings`)
  - `app/src/main/java/com/nova/iptv/data/local/SettingsRepository.kt`
  - `app/src/main/java/com/nova/iptv/data/player/PlayerManager.kt` (`#1150-1190`)
  - `app/src/main/java/com/nova/iptv/ui/mobile/player/MobilePlayerScreen.kt`
  - `app/src/main/java/com/nova/iptv/ui/mobile/settings/MobileSettingsScreen.kt`
- **Root Cause:**
  Uncompressed FHD/4K MPEG-TS and HLS IPTV streams consume 3–7 GB/hour. On phones, `PlayerManager` starts streams on metered cellular connections with no warning and no mobile bitrate cap.
- **Implementation Steps:**
  1. Add two fields to `AppSettings` (with backward-compatible defaults in `SettingsRepository`):
     - `warnOnCellular: Boolean = true` (enforced on `phone` flavor / metered cellular networks; note: keep off on TV Ethernet/Wi-Fi or check `NET_CAPABILITY_TEMPORARILY_NOT_METERED` + `TRANSPORT_CELLULAR` explicitly so mobile hotspots on TV don't unexpectedly nag unless desired!).
     - `cellularMaxBitrateKbps: Int = 0` (`0` = unlimited, `2500` = ~720p Data Saver, `5000` = ~1080p).
  2. Create a lightweight `NetworkMeterMonitor` (`ConnectivityManager` + `NetworkCapabilities.hasTransport(TRANSPORT_CELLULAR)`):
     - In `MobilePlayerScreen`, if `onCellular && settings.warnOnCellular && !sessionCellularApproved`, pause/hold initial playback and display a compact bottom confirmation sheet/dialog: *"Streaming on mobile data"* with **"Play once"**, **"Play with Data Saver (720p)"**, and **"Always allow on mobile data"**.
     - In `PlayerManager`, when `onCellular && settings.cellularMaxBitrateKbps > 0`, apply `trackSelectionParameters.buildUpon().setMaxVideoBitrate(cellularMaxBitrateKbps * 1000).build()` to ExoPlayer (and clear the cap automatically when returning to Wi-Fi).
  3. Expose **Warn on Mobile Data** toggle and **Mobile Data Quality** selector in `MobileSettingsScreen` -> Playback.
- **Verification & Tests:**
  - Unit-test cellular detection policy (Wi-Fi vs Cellular vs Ethernet, session approval memory, and `TrackSelectionParameters` bitrate cap calculation).

---

#### IMP-15 — `MobileGuideScreen` Timestamps, Future-Show Action Sheet & 48dp Touch Targets
- **Source Audits:** Arena `F-15` (**Medium**) + Arena `F-16` (**Low**)
- **Target Files:**
  - `app/src/main/java/com/nova/iptv/ui/mobile/guide/MobileGuideScreen.kt` (`#193-267`)
  - `app/src/main/java/com/nova/iptv/nav/MobileNavHost.kt` (`#608-625`)
  - `app/src/main/java/com/nova/iptv/ui/mobile/vod/MobileDetailScreen.kt` (`#193`, `#213`)
  - `app/src/main/java/com/nova/iptv/ui/mobile/home/MobileHomeScreen.kt` (`#120-131`)
  - `app/src/main/java/com/nova/iptv/ui/mobile/player/MobilePlayerScreen.kt` (`#858`)
- **Root Cause:**
  1. `MobileGuideScreen` omits formatted `startMs–endMs` timestamps on program cards, and tapping a **future** program immediately tunes the channel's current live stream instead of offering program info, reminder, or scheduled recording (`F-15`).
  2. Several mobile icon buttons (`MobileDetailScreen` 40dp back/action circles, `MobileHomeScreen` 36dp header buttons, `MobilePlayerScreen` 40dp top/bottom buttons) fall below Android's 48dp x 48dp minimum touch target accessibility requirement (`F-16`).
- **Implementation Steps:**
  1. Render formatted start–end times (`TimeFmt.range(program.startMs, program.endMs, clock24h)`) on every `MobileGuideScreen` program card.
  2. Differentiate taps in `MobileGuideScreen` / `MobileNavHost`:
     - **Currently airing (`now in startMs..endMs`):** Tune live channel (gated by `parentalGate.play`).
     - **Past catchup-capable (`endMs <= now && channel.catchup`):** Play catchup archive (`PlayTarget.catchup(...)`).
     - **Future (`startMs > now`):** Open a `ModalBottomSheet` displaying full program synopsis, air time, **"Set Reminder"**, **"Schedule Recording"**, and secondary **"Watch Channel Live Now"** button.
  3. Enforce `Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)` (using visual 40dp background inside a 48dp touch hit-box where compact styling is desired) across `MobileDetailScreen`, `MobileHomeScreen`, and `MobilePlayerScreen` controls.
- **Verification & Tests:**
  - Unit-test program tap routing decision (`LIVE` vs `CATCHUP` vs `FUTURE_SHEET`) and run `:app:lintPhoneDebug` checking touch-target / accessibility warnings.

---

### Phase 5: Android TV 10-Foot Scale, MultiView & D-Pad Navigation Polish (P1)

**Goal:** Fix MultiView blank-screen hangs and Stalker retry failures, keep the TV EPG Guide smooth at 20,000+ channels on 1.5 GB RAM boxes, and eliminate D-pad focus traps.

---

#### IMP-16 — `MultiViewViewModel` Empty-Favorites Fallback & `StreamResolver`-Backed Tile Retry
- **Source Audits:** Antigravity `UX-TV-01` (**Medium**) + Arena `F-10` (**Medium**) + Both Roadmaps
- **Target Files:**
  - `app/src/main/java/com/nova/iptv/ui/multiview/MultiViewViewModel.kt` (`#85-95`, `#220-255`)
  - `app/src/main/java/com/nova/iptv/ui/multiview/MultiViewScreen.kt` (`#547-553`)
- **Root Cause:**
  1. `MultiViewViewModel.kt:90` initializes default tiles with `favorites.filter { it.isNotEmpty() }.first().take(4)`. If a user has zero starred channels, `favorites` emits `emptyList()`, `.filter { it.isNotEmpty() }` drops it, and `.first()` suspends **forever** — leaving all 4 MultiView tiles black!
  2. When a MultiView tile encounters a playback error and the user presses `"Retry"` (`MultiViewScreen.kt:547-553`), the screen calls `playerManager.playMultiView(slot, ch.streamUrl, ...)` with the raw `Channel.streamUrl` instead of calling `vm.resolvePlaybackChannel(ch)` — failing 100% of the time on Stalker portal `cmd` tokens (`ffrt http://...`) and bypassing lower-bitrate sibling selection (`resolveMultiViewChannel`).
- **Implementation Steps:**
  1. In `MultiViewViewModel.init`:
     ```kotlin
     val favs = favorites.first()
     val initial = if (favs.isNotEmpty()) {
         favs.take(4)
     } else {
         channels.first().take(4)
     }
     ```
     (Note: both `favorites` and `channels` already exclude parental-locked channels per **IMP-02**.)
  2. In `MultiViewScreen.kt:547-553`, route the `"Retry"` button through a ViewModel/coroutine helper that calls `vm.invalidateStalkerCaches(ch)` followed by `val playable = vm.resolvePlaybackChannel(ch)` before passing `playable.streamUrl` to `playerManager.playMultiView(...)` — matching initial tile playback and failing closed if Stalker link creation throws.
- **Verification & Tests:**
  - Add unit test on `MultiViewViewModel` with 0 favorites and 10 regular channels asserting `_tileChannels` populates the first 4 unlocked channels immediately without hanging.
  - Add unit test verifying tile retry on a `PlaylistType.STALKER` channel invokes `streamResolver.resolveUrl`.

---

#### IMP-17 — `GuideViewModel` Background Assembly, Viewport EPG Virtualization & Initial Stalker Preview
- **Source Audits:** Arena `F-07` (**High**) + Antigravity TV Roadmap #3
- **Target Files:**
  - `app/src/main/java/com/nova/iptv/ui/guide/GuideViewModel.kt` (`#141-185`, `#263-285`)
  - `app/src/main/java/com/nova/iptv/ui/guide/GuideScreen.kt` (`#239`, `#451`, `#566-579`)
  - `app/src/main/java/com/nova/iptv/data/local/dao/Daos.kt` (`ProgramDao` / `ChannelDao`)
- **Root Cause:**
  1. Selecting `GUIDE_GROUP_ALL` on a 15,000-channel playlist loads **all** channels unpaged, queries EPG programs across the catalog, and rebuilds `List<GuideRow>` on `Dispatchers.Main` every 15 seconds — causing D-pad scroll jank and OOM pressure on 1.5 GB RAM Android TV boxes (e.g., Onn 4K / budget sticks).
  2. `GuideScreen` stores per-cell/per-row `FocusRequester` instances in an unpruned `remember { mutableMapOf(...) }`, leaking entries as the user scrolls thousands of rows.
  3. Initial `focusedCh` initialization in `GuideScreen` (`#566-579`) skips `vm.resolvePreviewUrl(ch)`, so if the first channel belongs to a Stalker portal, the live PiP preview box fails with a malformed URL error until the user moves D-pad focus away and back.
- **Implementation Steps:**
  1. **Off-Main-Thread Row Assembly & Stable Diffing:** Move `GuideRow` construction and time-slot bucketing onto `.flowOn(Dispatchers.Default)` and change the 15-second "now line" ticker so updating `nowMs: StateFlow<Long>` redraws only the timeline needle canvas — **not** rebuilding the entire `List<GuideRow>` until a program boundary actually crosses `nowMs` (or the 4-hour time window shifts).
  2. **Viewport-Windowed EPG Loading:** Cap channel/EPG hydration in `GUIDE_GROUP_ALL` to windowed/paged slices (or fetch `programs` strictly for the currently visible channel ID window `± 40` rows within `[windowStartMs, windowEndMs]`), keeping heap usage flat on 1.5 GB RAM TV devices regardless of total playlist size.
  3. **Prune `FocusRequester`s:** Scope `FocusRequester` creation inside each visible `LazyColumn` item (`val rowRequester = remember { FocusRequester() }`) rather than accumulating a screen-wide `MutableMap<String, FocusRequester>` that never evicts off-screen rows.
  4. **Initial Preview URL Resolution:** Route initial `focusedCh` preview playback through the exact same `LaunchedEffect(focusedCh?.id)` + `delay(previewDebounceMs)` + `vm.resolvePreviewUrl(ch)` pipeline used for subsequent D-pad focus changes.
- **Verification & Tests:**
  - Benchmark/unit-test `GuideViewModel` with 15,000 mock channels verifying `nowMs` ticks do not allocate new `GuideRow` lists when no program boundary expires and initial Stalker channel preview calls `StreamResolver`.

---

#### IMP-18 — `AddPlaylistRoute` Sub-Mode `BACK` Stack Handling & Initial D-Pad Focus Requesters
- **Source Audits:** Arena `F-13` (**Medium**)
- **Target Files:**
  - `app/src/main/java/com/nova/iptv/ui/playlist/AddPlaylistScreen.kt` (`#449-535`, `#587-684`)
  - `app/src/main/java/com/nova/iptv/nav/NovaNavHost.kt` (`#85-92`)
  - `app/src/main/java/com/nova/iptv/ui/search/SearchScreen.kt` (`#129`, `#162`)
- **Root Cause:**
  1. In `AddPlaylistRoute`, `mode` (`CHOOSER`, `SMART`, `MOBILE_SETUP`, `FILE`, `STALKER`, etc.) is local composable state, while `NovaNavHost`'s outer `BackHandler` intercepts `BACK` on `Routes.AddPlaylist` and immediately navigates `GO_HOME` (`NovaNavHost.kt:88`). Pressing remote `BACK` inside `SmartForm` or `MobileLoginForm` abandons setup completely instead of returning to `ChooserGrid`!
  2. Neither `ChooserGrid` (`AddPlaylistScreen.kt:587`) nor `SearchRoute` (`SearchScreen.kt:129,162`) attaches and triggers an initial `FocusRequester` on launch, requiring an extra blind D-pad press before any focus ring appears.
- **Implementation Steps:**
  1. Add an inner `BackHandler(enabled = mode != AddMode.CHOOSER && initialMode == AddMode.CHOOSER && !busy)` inside `AddPlaylistRoute` that resets `mode = AddMode.CHOOSER` (stopping `MobileSetupServer` if leaving `MOBILE_SETUP`). Compose dispatches the innermost enabled `BackHandler` first, so `BACK` on `ChooserGrid` still cleanly triggers `NovaNavHost`'s `BackDecision.GO_HOME` / `POP_BACK_STACK`!
  2. Attach a `firstTileRequester = remember { FocusRequester() }` to the first card in `ChooserGrid` and `queryFieldRequester` to the search input in `SearchRoute`, requesting focus inside `LaunchedEffect(Unit)` (`runCatching { requester.requestFocus() }`).
- **Verification & Tests:**
  - Unit/UI test verifying `BACK` from `AddMode.SMART` returns to `AddMode.CHOOSER`, and a second `BACK` invokes `onBack()`.

---

### Phase 6: High-ROI Product Enhancements (Combined Roadmap — P2)

**Goal:** Ship the highest-leverage UX upgrades surfaced across both audits once P0/P1 stability, security, and compliance items are complete.

---

#### IMP-19 — Remote Numeric Keypad (`0–9`) Direct Channel Zapping Overlay in Player & Guide
- **Source Audits:** Antigravity TV Roadmap #2 + Arena TV Roadmap
- **Target Files:**
  - `app/src/main/java/com/nova/iptv/ui/player/PlayerScreen.kt` & `PlayerViewModel.kt`
  - `app/src/main/java/com/nova/iptv/ui/guide/GuideScreen.kt` & `GuideViewModel.kt`
- **Implementation Steps:**
  1. Create a reusable `NumericChannelJumpState` composable/controller that intercepts `KeyEvent.KEYCODE_0`..`KEYCODE_9` and `KEYCODE_NUMPAD_0`..`KEYCODE_NUMPAD_9` on `KeyEventType.KeyDown`.
  2. Display a crisp top-right OSD pill (`"Ch 104 — BBC One HD"` live preview match from `Channel.number` / `ChannelOverride.customNumber`) with a 1,500ms auto-commit timer (or instant commit on `DPAD_CENTER` / `ENTER`, cancel on `BACK`).
  3. Gate the target channel through `TvParentalGate` before tuning (`PlayerScreen`) or scrolling/focusing (`GuideScreen`).

---

#### IMP-20 — Android 14–16 Predictive Back (`enableOnBackInvokedCallback`) Across Phone & TV
- **Source Audits:** Antigravity Phone Roadmap #3
- **Target Files:**
  - `app/src/main/AndroidManifest.xml` (`<application android:enableOnBackInvokedCallback="true">`)
  - `app/src/main/java/com/nova/iptv/nav/NovaNavHost.kt`
  - `app/src/main/java/com/nova/iptv/nav/MobileNavHost.kt`
- **Implementation Steps:**
  1. Audit every raw `onKeyEvent` handler across TV screens (`PlayerScreen`, `GuideScreen`, `SettingsScreen`, `MultiViewScreen`) to confirm none intercept `Key.Back` exclusively via `onKeyEvent` (under `enableOnBackInvokedCallback="true"` on Android 14+, system back bypasses `KEYCODE_BACK` key events unless registered via `OnBackPressedDispatcher` / Compose `BackHandler`).
  2. Convert any remaining `Key.Back` `onKeyEvent` listeners to Compose `BackHandler(enabled = ...)` so both Android 14–16 predictive back swipe gestures on Phone and remote `BACK` presses on Android 14 TV boxes work deterministically.
  3. Enable `android:enableOnBackInvokedCallback="true"` on `<application>` in `AndroidManifest.xml`.

---

#### IMP-21 — Persistent Docked Phone Mini-Player Bar Across Bottom-Nav Browsing Tabs
- **Source Audits:** Arena Phone Roadmap #2
- **Target Files:**
  - `app/src/main/java/com/nova/iptv/nav/MobileNavHost.kt`
  - `app/src/main/java/com/nova/iptv/ui/mobile/player/MobileMiniPlayerBar.kt` *(new)*
- **Implementation Steps:**
  1. Leverage the already-shared `PlayerManager` singleton: when the user taps a minimize chevron (or swipes down) in `MobilePlayerScreen`, pop back to the browsing tab while keeping `PlayerManager` playing and recording `activeMiniTarget: PlayTarget?` in `RootViewModel`.
  2. Render a 64dp docked `MobileMiniPlayerBar` directly above the bottom `NavigationBar` (or beside `NavigationRail` on tablets) showing live video thumbnail/surface, channel/movie title, Play/Pause button (48dp), and Close (`X`, 48dp -> `playerManager.stopMain()`). Tapping the bar re-expands `MobilePlayerScreen`.

---

#### IMP-22 — TV Player Quick-Zap Channel Strip & Mini-EPG Scrubbing Overlay
- **Source Audits:** Arena TV Roadmap #1
- **Target Files:**
  - `app/src/main/java/com/nova/iptv/ui/player/PlayerScreen.kt`
  - `app/src/main/java/com/nova/iptv/ui/player/PlayerViewModel.kt`
- **Implementation Steps:**
  1. Enhance `PlayerScreen`'s live D-pad Up/Down interaction: pressing `DPAD_UP` / `DPAD_DOWN` (configurable between immediate zap vs browse-then-tune) opens a translucent bottom/left channel-surfer overlay with group switcher (`DPAD_LEFT`/`RIGHT`), current + next EPG program progress bar, and instant `DPAD_CENTER` tune without leaving full-screen video.

---

## 5. Recommended PR Execution Sequence & Dependency Graph

To keep diffs small, reviewable, and bisect-friendly per `AGENTS.md`, execute the plan in **8 focused PRs**:

```text
PR-1 (Settings & Parental Security) : IMP-01 + IMP-02 + IMP-04
  └──> Unblocks parental-aware queries & views in PR-2, PR-5, PR-6, PR-7
PR-2 (Mobile Setup LAN Hardening)   : IMP-03
PR-3 (Importer, EPG & FTS Safety)   : IMP-05 + IMP-06 + IMP-08
  └──> Unblocks deferred backup restore hooks in PR-4
PR-4 (Lossless Backup Restore)      : IMP-07
PR-5 (FGS, Cast & Decoder Budget)   : IMP-09 + IMP-10
PR-6 (Phone Player, PiP & System)   : IMP-11 + IMP-12 + IMP-13 + IMP-14 + IMP-15
PR-7 (TV MultiView, Guide & Focus)  : IMP-16 + IMP-17 + IMP-18
PR-8 (Roadmap Polish & Features)    : IMP-19 + IMP-20 + IMP-21 + IMP-22
```

| PR # | Scope | Touches Room Schema? | Touches `:core-domain`? | Est. Diff Size |
| :---: | :--- | :---: | :---: | :---: |
| **PR-1** | `IMP-01`, `IMP-02`, `IMP-04` — Settings race, Parental locks, Vault/URL redaction | No | Optional (pure policy only) | ~350–450 LOC |
| **PR-2** | `IMP-03` — `MobileSetupServer` UTF-8 byte reader, `SecureRandom`, lockout, CORS removal | No | No | ~180–250 LOC |
| **PR-3** | `IMP-05`, `IMP-06`, `IMP-08` — Xtream XMLTV auth + `sourceId` + circuit breaker + cancellation + EPG FTS/Matcher | No | No (`:core-import` + `:app`) | ~350–450 LOC |
| **PR-4** | `IMP-07` — Lossless `BackupManager` direct override upserts + deferred restore flags | No (DataStore JSON) | No | ~220–300 LOC |
| **PR-5** | `IMP-09`, `IMP-10` — `CastGatewayService` `mediaPlayback` + `onTimeout` + Worker FGS + `PlayerBudget` + Cast TTL | No | No | ~200–280 LOC |
| **PR-6** | `IMP-11`..`IMP-15` — Phone WakeLock/insets, Auto-PiP + `MediaSession`, gestures, cellular guard, Guide sheet | No | `AppSettings` fields (pure) | ~550–700 LOC |
| **PR-7** | `IMP-16`..`IMP-18` — TV MultiView init/retry, Guide viewport virtualization/preview, AddPlaylist `BACK`/focus | No | No | ~400–550 LOC |
| **PR-8** | `IMP-19`..`IMP-22` — Numeric keypad zap, Predictive Back, Phone Mini-Player, TV Quick-Zap | No | No | Modular (1 PR per feature) |

*(Notice: Every single P0 and P1 fix is engineered to work cleanly against **Room Schema v18** with **zero destructive migrations**.)*

### 5.1 Roadmap Note (v1.1.0): `security-crypto:1.1.0` Replacement Plan
- **Goal:** Replace `androidx.security:security-crypto:1.1.0` (`EncryptedSharedPreferences` / `MasterKey`) with `AndroidKeyStore` (`KeyGenerator`) + `androidx.datastore:datastore-tink`.
- **Strategy:** Retain the `PasswordVault` interface and `CredentialStore` contract. On first run under v1.1.0, read existing entries from `nova_vault` (`EncryptedSharedPreferences`), import them into the Tink-backed DataStore, verify durability, and delete the legacy `nova_vault` prefs file.
- **Rollback Safety:** No new plaintext fallbacks (`nova_vault_fallback` writes are removed in v1.0.9 / BUG-05). Encrypted storage failure during migration rolls back cleanly without dropping columns or writing plaintext credentials.
- **Status (2026-11-19, v1.1.0 Track 2):** implemented with AndroidKeyStore AES-256-GCM + DataStore 1.1.1 (`OkioStorage`) instead of `datastore-tink` (1.3.0 needs Kotlin 2.2) or Tink `AndroidKeysetManager` (falls back to a cleartext keyset when the Keystore fails). `security-crypto` remains only in `LegacyVault.kt` for the upgrade import; remove in v1.2.0. See `STATUS.md`.

---

## 6. Risk Register & Regression Prevention

| Risk | Affected Items | Mitigation |
| :--- | :---: | :--- |
| **Pausing playback on PiP entry** (`Activity.onPause` fires when entering PiP on Android) | `IMP-12` | Drive lifecycle pause/resume from `Lifecycle.Event.ON_STOP` / `ON_START` (checking `!activity.isInPictureInPictureMode`) instead of `ON_PAUSE`. |
| **Breaking TV remote `BACK` when enabling `enableOnBackInvokedCallback="true"`** | `IMP-18`, `IMP-20` | Migrate any `onKeyEvent` `Key.Back` handlers to `androidx.activity.compose.BackHandler` *before* flipping the manifest flag, and test on Android 14 TV (Onn 4K). |
| **Vod `genresCsv` multi-genre matching in SQL** | `IMP-02` | Because `VodEntity.genresCsv` can hold comma-separated genres (e.g. `"Action, Adult"`), normalize/check `',' \|\| REPLACE(v.genresCsv, ', ', ',') \|\| ','` in SQL **and** verify via `ParentalSearchPolicy.isVodAllowed` in Kotlin mapping so multi-genre VOD items cannot slip past `TRIM(v.genresCsv) NOT IN (...)`. |
| **Existing `xmltv_channels` rows hashed under credentialed URLs** | `IMP-05` | In `PlaylistDeletion`, delete **both** `sha1(playlist.epgUrl)` (new canonical redacted key) and `sha1(playableEpgUrl)` (if credentials exist in vault during deletion) for one release cycle so pre-existing v1.0.8 rows are also cleaned up. |
| **Static check failures on Compose imports / trailing lambdas** | All PRs | Always run `python3 tools/static_checks.py` before committing; never start a line with `{` immediately after a call line unless intended as its trailing lambda, and never call `stringResource(...)` directly inside `LazyListScope`. |

---

## 7. Verification Runbook

Run the following checklist for every PR in order:

```bash
# 1. Fast static pre-filter (catches missing imports, PlayerBudget check() misuse, UTF-8 mangling, LazyListScope @Composable errors)
python3 tools/static_checks.py

# 2. Enforce :core-domain pure Kotlin/JVM contract
./gradlew :core-domain:classes
./gradlew :core-import:test

# 3. Flavor-explicit unit test suites (both TV and Phone)
./gradlew :app:testTvDebugUnitTest :app:testPhoneDebugUnitTest

# 4. Android Lint (verifies ForegroundServiceType, ExportedContentProvider, touch targets, API 36 rules)
./gradlew :app:lintTvDebug :app:lintPhoneDebug

# 5. Instrumentation test compilation check
./gradlew :app:compileTvDebugAndroidTestKotlin :app:compilePhoneDebugAndroidTestKotlin

# 6. Release packaging smoke check (when cutting v1.0.9 RC)
./gradlew :app:assembleTvRelease :app:assemblePhoneRelease
```
