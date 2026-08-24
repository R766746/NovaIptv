# Nova IPTV — Safe-release implementation plan

**Branch:** `arena/01a01aa3-novaiptv` only.  
**Source of truth for *why*:** `PRE_RELEASE_REVIEW.md`.  
**This file is the *how*.** Work one batch at a time. After each batch: commit, `git push origin arena/01a01aa3-novaiptv`, user `git pull` and assemble on Windows.

Sandbox has no JDK. You run `:app:testDebugUnitTest` and `:app:assembleRelease`.

Do **not** commit `local.properties`, API keys, or `image-search/`.

---

## Decision gates (answer before Batch 3 / 4)

| # | Question | Default if you do not answer |
|---|---|---|
| D1 | **Recording in v1?** Keep (then Batch 4 is required) or hide from Home + listing? | **Hide** if Batch 4 slips. Safer for Play IP review. |
| D2 | **Store name?** Keep “Nova IPTV” or list as **NOVA** (player) to reduce collision with existing Play apps? | List as **NOVA**. Package stays `com.nova.iptv`. |
| D3 | **TV-only?** Drop phone `LAUNCHER`? | **Yes.** Avoids the 31 Aug 2026 API 36 phone rule. |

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

**Small, high-leverage, low regression.**

| Change | File |
|---|---|
| User CAs → `<debug-overrides>`; HTTPS `domain-config` for TMDB / OS / iTunes / Wikipedia / TVMaze / OMDb | `res/xml/network_security_config.xml` |
| `allowBackup="false"` **or** exclude `database` `nova.db` + DataStore `nova_settings` from backup + data-extraction | `AndroidManifest.xml`, `backup_rules.xml`, `data_extraction_rules.xml` |
| Remove `onUserLeaveHint` → `enterPip()` | `MainActivity.kt` |
| `include_adult` default `false` | `TmdbApi.kt` |
| Drop phone `LAUNCHER` (D3) | `AndroidManifest.xml` |

**Done when:** release TLS does not trust user CAs; first-party APIs cannot go HTTP; leaving the app does not auto-PiP; Android backup cannot upload Room/DataStore.

**Landmine:** do not restore `tv_banner.xml`. Leanback `required=true` stays.

---

## Batch 2 — Playback header isolation

**Bug:** one mutable `OkHttpDataSource.Factory` (`PlayerManager.mainHttpFactory`). `setDefaultRequestProperties` on play races preview / multi-view; those paths often never apply UA/Referer.

- [ ] Per-player factory **or** Media3 per-`MediaItem` request properties. No shared default-header map.
- [ ] Preview, multi-view, `queueNext`, zap, retry, and recording all send that stream’s UA/Referer.
- [ ] Unit test: two concurrent header maps do not leak host A’s Referer to host B.

**Landmines:** never `clearVideoSurface()` on promote; never `stopMain()` on live Back; ticker / PlayerView factory use `attachablePlayer()`; `returnLiveToPreview()` calls `budget.adoptPreviewFromFullscreen()`.

**Done when:** a channel that needs a Referer plays in preview and in a multi-view tile, not only fullscreen.

---

## Batch 3 — Xtream credentials out of Room

**Bug:** `PlaylistImporter` persists `$root/live/$user/$pass/$id.ts` and `xmltv.php?username=&password=`.

Pragmatic v1 (no full schema rewrite):

- [ ] Keep `xtreamStreamId` / `xtreamId` as the durable id.
- [ ] Persist a **credential-free** URL template or path (`$root/live/{id}.ts` or empty `streamUrl` + ids).
- [ ] `resolvedStreamUrl(channel)` / VOD / episode / catch-up / EPG build the live URL **in memory** from vault password + username + portal.
- [ ] Refresh / Update now rewrites old rows (strip embedded user/pass).
- [ ] OpenSubtitles password → vault (key `os_$user`) or session-only; wipe from DataStore.
- [ ] Diagnostics: if vault fell back to plaintext prefs, show a red line. Do not fail-closed on OEM keystore unless we have a recovery path.
- [ ] Snackbars / Timber never print full stream URLs.

**Done when:** a Room dump of `channels.streamUrl` / `vod.streamUrl` / `playlists.epgUrl` has no Xtream password. Playback and catch-up still work after Update now.

**Landmine:** M3U URLs that *already* contain tokens stay as the user pasted them — disclose that. Do not try to parse every M3U token out.

---

## Batch 4 — Import / delete atomicity

- [ ] `saveImported`: one `db.withTransaction` around playlist upsert, channel replace, VOD replace, episodes, diagnostics. Vault write can stay immediately after a successful commit.
- [ ] Empty VOD: if the Xtream call **succeeded** with `[]`, replace. If it **failed**, keep last catalog and surface the error.
- [ ] `deletePlaylist`: same transaction deletes channels, vod, episodes for those series, programs for those channels, xmltv + epg sources for that playlist, watch history for those refs, recording **metadata** (files optional), vault password. Clear `lastPlaylistId` / multi-view ids if they pointed here. Cancel `rec-*` / playlist work.
- [ ] `saveVodDetails` preserves `releaseMs`.
- [ ] No Room foreign-key migration in v1 (too easy to brick upgrades).

**Landmine:** `Models.kt` / `HomeScreen.kt` brace-check after any edit. Room is v4; do not break `MIGRATION_3_4`.

**Done when:** killing the process mid-import cannot leave mixed generations; deleting a playlist does not leave episodes/EPG/history.

---

## Batch 5 — Recording minimum **or** hide

If **D1 = hide:** remove Recordings from Home categories / listing; leave code in place gated off. Skip the rest of this batch.

If **D1 = keep:**

- [ ] On `NovaApplication` start: every `RECORDING` row → COMPLETED if file exists and `bytes > 0`, else FAILED. Cancel stale workers.
- [ ] UI: “only one recording at a time” (matches `cancelAndJoin` in the service).
- [ ] `hasSpace` uses the SAF tree volume when `recTreeUri` is set.
- [ ] Record request uses `headersFor(channel.userAgent, channel.referrer)`.
- [ ] Stop waits for the writer before COMPLETED (or COMPLETED only in the service `finally`).
- [ ] Encrypted HLS: fail with a clear reason, do not write garbage.

**Done when:** force-stop during a recording never leaves a forever-spinner, and a second record does not silently kill the first without a message.

---

## Batch 6 — Tests + title cleaner

- [ ] `ArtworkTitle.withoutLanguage` also strips bare `(19|20)xx` year tokens so `Vikram 2022 Tamil 4K` → `Vikram`.
- [ ] `variants()` must not re-add the raw string if it still contains quality tokens (`1080p`, `HEVC`, …).
- [ ] User runs `:app:testDebugUnitTest` (expect the two ArtworkTitle failures gone; 68+ tests green).
- [ ] User runs `:app:assembleRelease`. Paste any `e:` lines.

**Done when:** unit tests green and a minified release APK/AAB installs on a TV.

---

## Batch 7 — Store package (you + art)

- [ ] Rotate TMDB key; remove Gradle hardcoded fallback (blank → disable artwork, do not ship `3a269259…`).
- [ ] Confirm OpenSubtitles consumer key is yours, in **real** `local.properties`, never committed.
- [ ] Generate: `store/app_icon.png` 512×512; `store/feature.png` 1024×500 no alpha; `store/tv_banner.png` **1280×720**; 4× 1920×1080 screenshots (Add Playlist, empty Home, Settings, player chrome **without** real channels).
- [ ] Host privacy policy + terms. Link in About.
- [ ] Play Console: Data Safety from the report §1.4; FGS demo video; App Access legal M3U; internal track.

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
| 1 | 0 + 1 (copy, TLS, backup, PiP, adult, TV-only) |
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
