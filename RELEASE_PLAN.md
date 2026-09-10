# Nova IPTV — Safe-release implementation plan

> **Historical implementation plan.** Branch names, branding, and several unchecked website/store
> items below are superseded. Current authority is `STATUS.md` plus
> `CONSOLIDATED_PROJECT_AUDIT_2026-09-10.md`. Retain this file for rationale and Console procedure,
> not as the current work queue.

**Branch:** `arena/01a01aa3-novaiptv` only.  
**Source of truth for *why*:** `PRE_RELEASE_REVIEW.md`.  
**This file is the *how*.** Work one batch at a time. After each batch: commit, `git push origin arena/01a01aa3-novaiptv`, user `git pull` and assemble on Windows.

Sandbox has no JDK. You run `:app:testDebugUnitTest` and `:app:assembleRelease`.

Do **not** commit `local.properties`, API keys, or `image-search/`.

---

## Decision gates (answer before Batch 3 / 4)

| # | Decision | Locked |
|---|---|---|
| D1 | Recording in v1? | **Keep.** Batch 5 is required (do not hide). |
| D2 | Store identity? | **Vesper** by **Vesper Digital Studio**. Play application ID `studio.vesper.player`. |
| D3 | Form factors? | **TV-first and phone-launchable.** Keep both `LEANBACK_LAUNCHER` and `LAUNCHER`; TV banner remains required. |

---

## Frozen v1 scope

**In:** M3U + Xtream player, three-pane Home, EPG, catch-up, 2/4 multi-view, PIN, continue watching, trailers (official IFrame + iTunes), OpenSubtitles, VOD-only external player, local backup export **without** passwords.

**Out of listing and UI claims:** 9-view, live ring-buffer timeshift, showcase catalogue, “all credentials encrypted”, cloud sync, sleep timer, Stalker, playlist marketplace.

**Do not start:** letter jump, FTS5, Watch Next, Crashlytics, AC-3 passthrough, QR pairing — until P0 batches are green.

---

## Batch 0 — Copy freeze (no behavior change)

**Goal:** listing matches the app *today*.

- [ ] `PLAY_LISTING.md`: 2/4 multi-view only; “catch-up” not “timeshift”; honest Data Safety (provider URLs may contain tokens; third-party metadata APIs; backup omits passwords).
- [ ] Confirm README / About strings do not mention showcase or 9-view.
- [ ] Settings → About already has player-only + TMDB line — keep it.

**Done when:** a reviewer reading the listing cannot accuse us of 9-view, a built-in catalogue, or “traffic only to hosts you pick.”

---

## Batch 1 — TLS, PiP, adult artwork, backup surface

**Status: implemented** (`allowBackup=false`, user CAs debug-only, HTTPS domain-config, no auto-PiP, `include_adult=false`, both TV and phone launcher filters retained).

**Done when:** user Clean/Rebuild + assembleDebug on both a **TV** emulator/stick and a landscape phone/tablet. App appears through the matching launcher filter and HTTP user-provided playlists still play.

**Landmine:** do not restore `tv_banner.xml`. Leanback stays optional so the same package remains phone-compatible; the TV banner and `LEANBACK_LAUNCHER` filter must remain present.

---

## Batch 2 — Playback header isolation

**Status: implemented.** Each ExoPlayer owns an `OkHttpDataSource.Factory`. Preview, multi-view, zap, queue-next, retry, and recording apply a copied UA/Referer map. `StreamHeadersTest` covers isolation.

**Done when:** user assembleDebug — a channel that needs a Referer plays in preview **and** in a multi-view tile, not only fullscreen.

**Landmines:** never `clearVideoSurface()` on promote; never `stopMain()` on live Back; ticker / PlayerView factory use `attachablePlayer()`; `returnLiveToPreview()` calls `budget.adoptPreviewFromFullscreen()`.

---

## Batch 3 — Xtream credentials out of Room

**Status: implemented.** Room stores `$root/live/$id.ts` / `xmltv.php` (no user/pass). Play/EPG inject from the vault. Update now redacts legacy rows. OpenSubtitles password lives in the vault, not DataStore. Diagnostics shows vault fallback.

**Done when:** user Update now, then play a live channel + a movie. Room `streamUrl` / `epgUrl` must not contain the portal password.

**Landmine:** M3U URLs that already contain tokens stay as pasted. Catch-up still builds Xtream timeshift URLs in memory only.

---

## Batch 4 — Import / delete atomicity

**Status: implemented.**

- [x] `saveImported`: one `db.withTransaction` around playlist upsert, channel replace, VOD replace, episodes, diagnostics. Vault write is after a successful commit.
- [x] Empty VOD: if the Xtream call **succeeded** with `[]`, replace. If it **failed**, keep last catalog and surface the error.
- [x] `deletePlaylist`: same transaction deletes channels, vod, episodes, programs, xmltv + epg sources, watch history, recording metadata, vault password. Clears `lastPlaylistId` / multi-view ids. Cancels `rec-*` work.
- [x] `saveVodDetails` preserves `releaseMs`.
- [x] No Room foreign-key migration in v1.

**Landmine:** `Models.kt` / `HomeScreen.kt` brace-check after any edit. Room is v4; do not break `MIGRATION_3_4`.

**Done when:** killing the process mid-import cannot leave mixed generations; deleting a playlist does not leave episodes/EPG/history.

---

## Batch 5 — Recording minimum **or** hide

If **D1 = hide:** remove Recordings from Home categories / listing; leave code in place gated off. Skip the rest of this batch.

**Status: implemented.** D1 = keep.

- [x] On `NovaApplication` start: every `RECORDING` row → COMPLETED if file exists and `bytes > 0`, else FAILED. Cancel stale workers.
- [x] UI: “only one recording at a time” — overlapping schedule returns `busy` (player toast / Home Toast). Service no longer silently `cancelAndJoin` a second live record.
- [x] `hasSpace` uses the SAF tree volume when `recTreeUri` is set (`StatFs` on that volume).
- [x] Record request uses `headersFor` (channel UA/Referer, else playlist).
- [x] Stop only signals the service; COMPLETED is written after the writer flushes.
- [x] Encrypted HLS (`#EXT-X-KEY`): fail, delete the empty file, do not write garbage.

**Landmine:** do not add a Room column for the fail reason (no v5 migration). `RecordingStorage` is the unit-tested rule set. Stop must not `job.cancel()` the writer (that cancels the COMPLETED write). Do not `cancelAndJoin` a second live record.

**Done when:** force-stop during a recording never leaves a forever-spinner, and a second record does not silently kill the first without a message.

---

## Batch 6 — Tests + title cleaner

**Status: done on the user’s machine** (`.\gradlew :app:testDebugUnitTest` + `.\gradlew :app:assembleRelease` both green after `39b74f6`).

- [x] `ArtworkTitle.withoutLanguage` also strips bare `(19|20)xx` year tokens so `Vikram 2022 Tamil 4K` → `Vikram`.
- [x] `variants()` must not re-add the raw string if it still contains quality tokens (`1080p`, `HEVC`, …).
- [x] User ran `:app:testDebugUnitTest` (88 tests, 0 failed after `39b74f6`).
- [x] User ran `:app:assembleRelease` — success.

**Done when:** unit tests green and a minified release APK/AAB installs on a TV. Gradle half is green; install the release APK on a stick when you can.

---

## Batch 7 — Store package (you + art)

**Status: repo work implemented.** User still hosts the policy URL, keeps keys in `local.properties`, and finishes Console.

- [x] Gradle hardcoded TMDB fallback **removed**. Blank `tmdbApiKey` → TMDB artwork off (do not ship `3a269259…`).
- [x] OpenSubtitles still one app consumer key from **real** `local.properties` (never committed).
- [x] Store art at Console sizes in `store/`: icon 512×512, `feature.png` 1024×500 RGB, `tv_banner.png` 1280×720 RGB, four 1920×1080 screenshots (no real channels).
- [x] `docs/privacy.html` + `docs/terms.html`. About opens `privacy_url` / `terms_url`.
- [ ] **User:** enable GitHub Pages (`/docs`) or host those HTML files so the URLs load. Put `tmdbApiKey=` in real `local.properties` for the store AAB.
- [ ] **User:** Play Console — Data Safety (`store/DATA_SAFETY.md`); FGS demo video; App Access legal M3U; internal track (`store/CONSOLE.md`).

**Done when:** Console accepts the graphics and the privacy URL loads without a geo-block.

---

## Batch 8 — P1 if time (same week, not a second product)

Only after Batches 1–6:

1. DataStore `update` from the atomic `edit { }` snapshot.  
2. `PlaylistUpdateWorker` returns `Result.retry()` on failure; honor `updateIntervalHours` or document the 12 h global.  
3. TV `POST_NOTIFICATIONS` rationale before first reminder/record.  
4. Artwork enrich **not** on every cold start.  
5. M3U item cap + backup JSON size cap with a “source too large” error.  
6. PIN copy: “household lock”; optional 1-2-5 s backoff after failures.

---

## Suggested calendar (after you say “start”)

| Day | Batch |
|---|---|
| 1 | 0 + 1 (copy, TLS, backup, PiP, adult, TV-first dual launcher) |
| 2 | 2 (headers) |
| 3 | 3 (Xtream URLs) |
| 4 | 4 (transactions) |
| 5 | 5 (record or hide) + 6 (tests) |
| 6 | You assembleRelease; we fix `e:` lines |
| 7–8 | Store art, privacy URL, internal AAB |
| 9+ | Closed test on Google TV + low-RAM stick |

---

## How we will work

1. You pick **D1 / D2 / D3** (or accept the defaults).  
2. Say **start Batch N**.  
3. I implement only that batch, push this branch, tell you the pull command.  
4. You assemble / test and paste failures. I jump to the `e:` Kotlin lines.  
5. We do not open the next batch until the current one is green on your machine.

Pull:

```
git checkout arena/01a01aa3-novaiptv
git pull origin arena/01a01aa3-novaiptv
```
