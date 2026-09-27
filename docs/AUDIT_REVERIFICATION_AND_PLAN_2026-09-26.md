# Audit reverification + implementation plan (2026-09-26)

Reverification of `COMPREHENSIVE_ARCHITECTURAL_AUDIT_2026.md` and `FINAL_AUDIT_REPORT.md`
(local read-only multi-agent audit, dated 2026-09-19, goal `a71d3007`) against the current tree
`arena/01a0da8f-novaiptv` @ `eb29797` (v1.0.7 + the Add Playlist / backup-restore fixes).

**Headline: 31 findings reviewed — 6 already fixed, 8 were never bugs in this tree, 17 survive.**
Four of the audit's own suggested fixes would *introduce* regressions. Do not action the reports
blindly; use the table below.

> **Erratum (2026-09-26, found by the agent exam):** two "survivors" were wrong, and their
> Batch A fixes (A1, A2) are **withdrawn**. A local agent sitting `tools/agent_exam` answered both
> correctly, and this document had them wrong.
> - **P0-2 `hasSpace()` fail-open is intentional.** `RECORDING_STORAGE_RESILIENCE_2026-09-09.md:14`:
>   *"Unknown SAF/provider capacity does not block recording; actual write failures remain
>   authoritative."* `RecordingStorage.isCriticallyLow` (`RecordingStorage.kt:25`) treats unknown
>   space the same way. Failing closed would block recordings to USB/SAF trees whose capacity
>   can't be measured. That would be a regression.
> - **P0-1 `engineKind` is not shared across threads.** It is only touched next to `main` (the
>   ExoPlayer, also not `@Volatile`), and ExoPlayer must be used on its application thread. The
>   `@Volatile` siblings are the fields that are read off-thread. A lock would add risk for no gain.
>
> Corrected headline: **6 already fixed, 10 never bugs, 15 survive.** The lesson: the reverifier
> checked the code but not the design docs.

---

## 1. Why so much has moved

The audit predates this tree by six days and several fix rounds (its goal commit `a71d3007` is not
even in this branch's history). Line numbers in both reports are shifted throughout, and several
findings describe code that has since been rewritten. Every verdict below was re-derived by reading
the current source, not by matching line numbers.

---

## 2. Reverification table

`CONFIRMED` = real in this tree. `STALE` = already fixed. `FALSE` = never a bug here / misread.
`REJECT` = real observation, but the proposed fix would cause harm.

### P0

| # | Finding | Verdict | Current evidence |
|---|---|---|---|
| P0-1 | `mainPlayer()` unsynchronized read/write race; `engineKind` not `@Volatile` | ~~CONFIRMED~~ **NOT A BUG — see erratum** | `PlayerManager.kt:54` `private var engineKind: EngineKind? = null` — while its siblings `previewUrl`, `previewHandoff`, `lastHeaders` (56/57/67) **are** `@Volatile`. `mainPlayer(kind)` (95–125) reads/writes `main` + `engineKind` with no lock. |
| P0-2 | `hasSpace()` treats unreadable storage as sufficient | ~~CONFIRMED~~ **INTENTIONAL — see erratum** | `RecordingRepository.kt:776-778` `val free = freeBytes() ?: return true` — fails **open**. Exact line match with the audit. |
| P0-3 | `VodDao.syncVod` loads full entities to compute obsolete ids | **CONFIRMED** | `Daos.kt:797-803`: `byKind(…) + byKind(…)` = `SELECT *` on `vod` twice, just to diff ids. |
| P0-4 | Missing `onDelete = CASCADE` foreign keys | **CONFIRMED (mitigated)** | `channel_group_positions` (247–254) and `episodes` (485–488) have **no** `foreignKeys`; `virtual_group_channels` (283–299) has one to `virtual_groups` but none to `channels`. Mitigation: explicit `DELETE … WHERE playlistId` / `… AND channelId` / `… seriesId IN (…)` queries already exist (Daos 448–454, 506–512, 831–837). |
| P0-5 | `TvTextField` `isRefocusing` focus trap | **CONFIRMED (mechanism misdiagnosed)** | `TvTextField.kt:59-72`: `isRefocusing = true` → `clearFocus(force)` → `requestFocus()` → `isRefocusing = false` **synchronously**, before the async focus lands. The flag *does* cover the synchronous `clearFocus`, so the audit's "interprets focus loss and deactivates editing" is not quite it. The real gap: if `requestFocus()` fails (not yet laid out), nothing retries and the field sits unfocused while `isEditing == true`. |
| P0-6 | `PlayerScreen` overlay focus init swallows failure | **STALE (mitigated)** | `PlayerScreen.kt:537-552` already waits **two frames**, and `controlFocusInitializing` (530/615/884) re-requests `playFocus` on OK and clears on focus-gained. Only missing: a log line when the request fails. Not a P0. |

### P1

| # | Finding | Verdict | Current evidence |
|---|---|---|---|
| P1-1 | `bind()` launches uncancelled playback coroutine | **STALE — fixed** | `PlayerViewModel.kt:274` `bindJob?.cancel()` before `bindJob = viewModelScope.launch` (295). |
| P1-2 | `onCleared()` leaks decoder budget | **REJECT as written** | `PlayerManager` is a `@Singleton`; `releaseMain()` (671) is called by the player screens' `DisposableEffect` (`PlayerScreen.kt:159`, `MobilePlayerScreen.kt:196`) — *corrected: an earlier version of this row said it was never called* — and the **preview** is released by `MainActivity:100` + `NovaApplication:117-126`. Releasing in `onCleared()` would break fast resume and PiP across ViewModel lifecycles. If a leak exists it belongs in `MainActivity.onStop`/`onDestroy`, gated on `!isInPictureInPictureMode`. |
| P1-3 | `PasswordVault` silently writes plaintext on keystore failure | **FALSE** | `PasswordVault.kt:37-40` sets `prefs = null` in fallback; `putSecret` (67) returns **false** instead of writing. The only plaintext write is `preserveLegacyPasswordForMigration` (50-61), explicitly commented as a v6→v7 startup-loop guard and gated on `usingFallback`. |
| P1-4 | M3U import stores plaintext credentials in Room | **CONFIRMED (low)** | `importRemoteM3u` (203–236) persists `parsed.toDomainChannels()` verbatim; provider URLs that embed `user/pass` land in `ChannelEntity.streamUrl`. Residual risk is small: app-private DB, `android:allowBackup="false"`, and `buildBackupPayload` exports **no** channel streamUrls and deliberately nulls playlist passwords (156-158). |
| P1-5 | `BackupManager` accepts unvalidated `File` paths | **REJECT the proposed fix** | `BackupManager.kt:123-146` does take raw `File`s, but restricting to `filesDir`/`cacheDir` would **break the in-app TV backup browser** built this round (Downloads / Documents / USB are the whole point). Read is already bounded by `readUtf8Limited(MAX_BACKUP_BYTES)`. There is no external input surface for a `File` parameter. |
| P1-6 | Stalker portal defaults to `http://` | **CONFIRMED** | `StalkerPortalClient.kt:113-117`. Defaulting to `https://` would break most real portals — fix is a **warning**, not enforcement. |
| P1-7 | Recording concurrent limit not mutex-protected | **STALE / unreachable** | `sessions` is a `ConcurrentHashMap` and insertion uses `putIfAbsent` (141–149); the limit check and the put are adjacent, non-suspending, and `onStartCommand` is main-thread serialized. No TOCTOU window. |
| P1-7b | `onDestroy()` does not await `record()` finally blocks | **CONFIRMED (narrow)** | `RecordingService.kt:188-197` cancels calls then `scope.cancel()` without waiting; `providerCoordinator.release()` in the finally may not complete. |
| P1-7c | `record()` finally can swallow the original failure | **CONFIRMED (real)** | `RecordingService.kt:210-217`: `session.lease?.let { providerCoordinator.release(it) }` is the **first** statement in `finally`. If it throws, `sessions.remove`, `markInactive`, `endRequests.remove` and `refreshForegroundOrStop` are all skipped → a permanently "active" session that blocks future recordings. |
| P1-8 | Missing composite indexes | **CONFIRMED (partial)** | `channels` (117–125) has `["playlistId","streamUrl","name"]`; `programs` (327–334) lacks `["channelId","startMs"]` (the guide query shape); `recordings` (520–522) lacks `["status","startMs"]`; `episodes` has `Index("seriesId")` only. Needs a schema migration. |
| P1-9 | Un-escaped SQL `LIKE` wildcards | **CONFIRMED (partial)** | `Daos.kt:388-389` already has `ESCAPE '\'` (fixed earlier, with an explanatory comment at 375–382). Still unescaped: `Daos.kt:1148` (`xmltv_channels WHERE displayName LIKE '%' \|\| :q \|\| '%'` — user input) and `Daos.kt:978` (`recordings … LIKE :programPrefix \|\| '%'` — internal id, lower risk). |
| P1-10 | Archive mode does not cancel/restart `quickListJob` | **REJECT** | `openChannelArchive` (931) / `closeChannelArchive` (960) deliberately leave the channel collector running — the quick list stays populated **behind** the archive panel. Cancelling on enter and restarting on exit (the audit's fix) would blank the list and add a reload flicker on every close. |
| P1-8b | `persistWatchProgress` unbounded concurrent DB writes | **CONFIRMED (low)** | `PlayerViewModel.kt:1549-1570` launches a fresh coroutine per call with no cancellation of the previous one. Room serialises writes, so this is redundant I/O, not corruption. |
| P1-9b | `castStreamUrl` / `castHeaders` unsynchronized | **CONFIRMED (trivial)** | `PlayerViewModel.kt:1281-1282` plain `var`s. `@Volatile` closes it. |

### P2

| # | Finding | Verdict | Current evidence |
|---|---|---|---|
| P2-1 / P2-13 | `prepareForPictureInPicture()` is a stub | **FALSE** | The ViewModel method only clears overlay state (1241–1250) — correct layering. Real PiP is implemented in `MainActivity.enterPlayerPictureInPicture()` (116) with `PictureInPictureParams.Builder()`, plus `onPictureInPictureModeChanged` (105) and PiP-aware `onActivityStop` (98). |
| P2-2 | Legacy unencrypted prefs retained | **STALE — fixed** | `PasswordVault.migrateLegacySecrets()` (74-87) moves each secret and removes it from `legacyFallback` only after a successful secure write; `deleteSecret` clears both. |
| P2-3 | Backup restore has no transaction | **CONFIRMED** | `BackupManager.applyBackupPayload` (250–403) runs upserts + `importer.refresh()` + favourites/watchlist/hidden/locked reconciliation sequentially with no `withTransaction`. **Caveat the audit missed:** `importer.refresh()` does network I/O, so a naive wrapper would hold the DB lock across the network. Needs a two-phase shape. |
| P2-4 | M3U regex backtracking / no cancellation | **PARTLY FALSE** | `M3uParser.kt:58` `attrRegex` is linear (no nested quantifiers) — no backtracking blowup on `#EXTINF`. The **real** half: the parse loop (69–113) has no `ensureActive()`/`yield()`, so a 50 MB import cannot be cancelled mid-parse. |
| P2-5 | D-pad up/down breaks multi-line editing | **FALSE** | `minLines` (40) is never passed > 1 anywhere in the app — there are no multi-line fields. |
| P2-14 | `setSideloadedSubtitle` swap can fail silently | **CONFIRMED (low)** | Guarded by `runCatching` with no log. |
| P2-16 | `onLeavePlayer()` releases asynchronously only | **REJECT** | `providerCoordinator.release()` is `suspend`; releasing in `viewModelScope.launch` (1506–1510) is the only option. All jobs *are* cancelled synchronously. |
| P2-17 | `startForeground()` never paired with `stopForeground()` | **CONFIRMED** | `RecordingService.kt:894/900` `startForeground`; no `stopForeground` call (see A7: not needed). |
| P2-18 | `deleteOutput()` swallows failures | **CONFIRMED (low)** | Partial files accumulate silently. |
| P2-19 | Recovery notice cancelled in `finally` | **CONFIRMED (debatable)** | `RecordingService.kt:213` — cancelling on session end is defensible when the recording completes; it is wrong when the session is torn down before the user ever saw the notice. |
| P2-20 | `onLost()` does not filter `shouldStop()` | **CONFIRMED (low)** | `RecordingService.kt:75-78` marks recovery for every session. One-line fix. |

### P3 / gaps

| # | Finding | Verdict |
|---|---|---|
| P3-1 | EPG multi-source cancellation / failure tests | **CONFIRMED** — `EpgRepository`'s multi-map (`idMap: HashMap<String, MutableList<String>>`, 117–163) has no dedicated unit test; `app/src/test/.../epg/` only covers parser/time/string helpers. |
| P3-2 | Missing migration tests 1→4, 9→10, 10→11 | **STALE — all present.** `Migration1To4Test`, `Migration9To10Test`, `Migration10To11Test` … `Migration16To17Test` all exist (14 files, DB v17, schemas 1–17 exported). Only a **chained 1→17** test is genuinely missing. |
| P3-3 | `StreamResolver` concurrency / LruCache stress tests | **CONFIRMED** — no test file for it. |
| — | Missing audit coverage (Room, Playlist, Security, MobileNav, UI/a11y, MiniEPG) | **Still open** — the audit's own agents failed/never finished. |

---

## 3. Implementation plan

Ordered by value-per-risk. Every item is verifiable with `python3 tools/static_checks.py` plus the
existing CI `verify` job; nothing here needs a device except the two items flagged.

### Batch A — cheap, no schema change, no behaviour risk (do first)

> **Status 2026-09-26: done.** Each item was re-checked against code and design docs before any
> edit. Result: A4, A5, A8, A9 implemented; A7 replaced by the race it was hiding; A3 and A6
> withdrawn. Details in the table's last column.

| # | Fix | File | Notes |
|---|---|---|---|
| ~~A1~~ | **WITHDRAWN (erratum): ~~`hasSpace()` fails closed~~** | `RecordingRepository.kt:776` | Return `false` when `freeBytes() == null` and surface a distinct `storage_unavailable` failure so the UI can say "storage unavailable" instead of "no space". Keep the `no_space` path for the genuine full-disk case. |
| ~~A2~~ | **WITHDRAWN (erratum): ~~`engineKind` → `@Volatile` + `mainLock`~~** | `PlayerManager.kt:54, 95` | Match the file's own convention for `previewUrl`/`lastHeaders`. Keep the lock scope to the field access; never hold it across `buildPlayer`. |
| ~~A3~~ | **WITHDRAWN: ~~ID-only projection for `syncVod`~~** | `Daos.kt:797` | `syncVod` has **no callers** in app or tests (dead code). The live refresh path (`PlaylistRepository.kt:1291`) needs full rows because it merges them. |
| A4 | **DONE: Escape `LIKE` in `XmltvChannelDao.search`** | `Daos.kt:1156` | User-typed text from the Guide/Home "assign EPG" search. New `SqlLike.contains()` + `ESCAPE '\'`. Tests: `SqlLikeTest` (JVM) and `XmltvChannelSearchDaoTest` (real SQLite, CI emulator). `:978` not changed: its prefix is `recurring:<uuid>:`, never user text. |
| A5 | **DONE: `record()` finally cannot skip cleanup** | `RecordingService.kt:212`, `RecordingCleanup.kt` | Real trigger is **cancellation**, not a throwing release: `release()` takes a `Mutex`, so a cancelled scope (`onDestroy`) plus a contended mutex threw on the first finally line. That leaked the lease in the app-wide coordinator and left `RecordingSessionRegistry` marking the id active. `releaseThenCleanup()` runs release under `NonCancellable`, logs failures, and always runs cleanup. `RecordingCleanupTest` includes a control that reproduces the old skip. |
| ~~A6~~ | **WITHDRAWN: ~~`@Volatile` on cast fields~~** | `PlayerViewModel.kt:1281` `castStreamUrl` | Every read/write (389, 390, 469, 1310, 1314, 1355, 1418) runs in `viewModelScope` on Main; the file has no `withContext`. Main-thread confined, like `engineKind`. |
| A7 | **DONE (re-scoped): `refreshForegroundOrStop()` is `@Synchronized`** | `RecordingService.kt` | `stopForeground` is unnecessary: Android removes a foreground service's notification when it stops. The real leak: two recordings finishing together on IO threads could post "1 active" *after* `stopSelf()`. That notification is no longer tied to the service, so it stays stuck. |
| A8 | **DONE: Log `deleteOutput` failures** | `RecordingService.kt:714` | `Timber.w` on exception, `Timber.d` when nothing was deleted. Logs the scheme only, never the URI. Behaviour unchanged. |
| A9 | **DONE: Log the failed overlay focus request** | `PlayerScreen.kt:545,552` | `Timber.d` on both `requestFocus()` failure paths. Exception path only, so it doesn't depend on the Compose version's return type. |

### Batch B — small behaviour fixes worth a device pass

| # | Fix | Notes |
|---|---|---|
| ~~B1~~ | **WITHDRAWN: ~~`TvTextField` focus retry~~** | The mechanism is wrong. In Compose 1.8 `requestFocus()` changes focus state immediately; only the `onFocusChanged` callbacks run later (after the flag is reset), and they don't fire for Active→Inactive→Active. The only failure is `requestFocus()` failing outright. Today that ends consistent (not editing, unfocused; press OK again). The proposed "keep the flag until focus is observed" would instead leave editing on for an unfocused field until a timeout. No device symptom reported. |
| ~~B2~~ | **WITHDRAWN as a bug → product option** | Plain HTTP for user providers is deliberate (`network_security_config.xml` base-config). No source type warns, and Xtream (username+password in the URL) is riskier than Stalker (MAC). A Stalker-only warning would be inconsistent and nag about what only the provider controls. Option if wanted: an "unencrypted" badge for every `http://` source. |
| B3 | **DONE: `onLost()` skips stopping sessions** | `RecordingService.onLost` posted the alerting "interrupted" notice for recordings already stopping, and cleanup cancelled it moments later. It now matches `retryDelay()`, which already skips them via `stopRequested`. |
| ~~B4~~ | **WITHDRAWN** | Cancelling a notice that was never shown is a no-op. When a session dies mid-recovery (including `onDestroy`), the failure branch runs under `NonCancellable`, calls `failIfActive`, and posts a separate failure/partial-saved notification. Cancelling the transient "reconnecting" notice there is correct; keeping it would contradict the failure notice. |

### Batch C — one migration, several wins (bundle into v17 → v18)

Room schema changes are the only expensive class here, so do them once:

| # | Fix | Notes |
|---|---|---|
| C1 | **DONE (schema 18): `programs(channelId, startMs)` replaces `programs(channelId)`** | Measured first (SQLite 3.40, ~972k programmes, real schema): guide window 121→45 ms (one group) and 140→79 ms (all), `next` 62→11 µs, `overlapping` 79→31 µs (sort step gone), `now` unchanged, file +3 %, ingest not slower. Leftmost prefix still serves channelId-only lookups/deletes, so the old index is dropped rather than kept. `MIGRATION_17_18`; `Migration17To18Test` pins the index and asserts the query plans use it with no `TEMP B-TREE`. `18.json` was written without a local build; its `identityHash` comes from `tools/room_schema_hash.py`, which reproduces Room's algorithm and matches 16 of the 17 committed hashes (`3.json` has a hand-typed hash from the initial import, which is harmless). |
| ~~C2~~ | **WITHDRAWN** | The recordings table holds tens to hundreds of rows and already has separate `status` and `startMs` indexes. No measurable gain to justify the index. |
| C3 | **DONE, without foreign keys** | No new FKs, as recommended. Correction to this row's premise: two FKs already exist. `playlist_library_sources` cascades from both `playlists` and `playlist_libraries`, and `virtual_group_channels` cascades from `virtual_groups` (group only, not channel or playlist). Checking every delete path found a real gap: `deletePlaylist` never cleared `channel_group_positions`, `virtual_group_channels` or `program_reminders`. The effects: virtual groups counted channels from deleted playlists, reminders for deleted channels still fired, and backups exported the dead rows. Library memberships were already covered by the cascade. The DB part of the delete is now `NovaDatabase.deletePlaylistRows()`, one transaction covering every table. `PlaylistDeletionTest` seeds every table from the live schema, with FK-aware values and deferred FK checks, so a future table with a `playlistId`/`channelId` column is checked automatically. (Its first CI run failed on seeding, not on deletion, and that is how the FKs above were found.) `MIGRATION_17_18` also removes rows already orphaned by earlier deletes, but only where the playlist is gone. Refresh deliberately keeps customisations for channels that drop out temporarily, and that is unchanged. |
| C4 | **DONE: `Migration1To17Test`** | v1 data through all 16 steps via `NovaDatabase.migrations()` (now also used by `DatabaseModule`), validated against `17.json`, then opened by Room (identity-hash check). Asserts the 4→5, 6→7, 11→12, 12→13 (FTS rebuild) and 14→15 transforms. Green on the CI emulator. |

### Batch D — larger, schedule separately

| # | Fix | Notes |
|---|---|---|
| D1 | **Backup restore atomicity** | Two-phase: (1) network refresh of playlists outside any transaction, (2) one `db.withTransaction { … }` for all local reconciliation (favourites, watchlist, overrides, states, positions, groups, settings). Keeps the DB lock off the network. |
| D2 | **M3U parse cancellation** | Thread a cancellation check into `M3uParser.parse` (e.g. an `isActive: () -> Boolean` param checked every N lines) so the import cancel button works on huge playlists. Touches `core-import` + its tests. |
| D3 | **`persistWatchProgress` serialisation** | Hold a `Job?` and cancel/replace, or funnel through a `Mutex`. |
| D4 | **Tests for the real gaps** | `EpgRepository` multi-map fan-out + cancellation; `StreamResolver` concurrency under `ProviderConnectionCoordinator`. |
| D5 | **Close the audit's own coverage gaps** | Room, Playlist import, Security/backup, MobileNav, UI/a11y, MiniEPG were never audited (their agents died). Re-run before treating the audit as complete. |

---

## 4. Do **not** do

These come straight from the reports and would regress the app:

1. **Restrict `BackupManager` to `filesDir`/`cacheDir`** (P1-5) — kills the in-app TV backup browser that reads Downloads/Documents/USB.
2. **Cancel `quickListJob` on entering archive mode** (P1-10) — blanks the channel list behind the archive panel and adds a reload flicker on every close.
3. **Release `main`/`preview` in `PlayerViewModel.onCleared()`** (P1-2) — breaks fast resume and PiP; the singleton is released by `MainActivity`/`NovaApplication` lifecycle instead.
4. **Default Stalker to `https://`** (P1-6) — most portals are HTTP-only; warn instead.
5. **Change `TvTextField` D-pad semantics** (P2-5) — there are no multi-line fields to protect.

---

## 5. Verification path

No JDK / Android SDK in this sandbox, so:

* `python3 tools/static_checks.py` — 268 files, currently 148 unused-import warnings / **0 hard findings**.
  It now also scans test sources and catches missing Compose modifier-extension imports and
  `$name` string templates (both bit the last two CI cycles).
* Push `arena/01a0da8f-novaiptv`; the `verify` CI job runs `assembleDebug` + `assembleBenchmark` +
  `assembleRelease` (R8) + `testDebugUnitTest`, and `instrumentation` runs the migration/DAO suite on
  a disposable emulator. Both were green on `a5a34d6`.
* Batch C: `18.json` was written by hand; `python3 tools/room_schema_hash.py` must print no FAIL before committing any schema JSON.
* B1 is the only item that needs the physical TV before it can be called done.
