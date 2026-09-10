# Nova IPTV — Final pre-release report

> **Historical review.** This predates the Vesper Play identity and later security, recording,
> accessibility, string-resource, and baseline-profile work. Do not count its unchecked boxes as
> current tasks. See `STATUS.md` and `CONSOLIDATED_PROJECT_AUDIT_2026-09-10.md`.

**Date:** 2026-08-24  
**Branch:** `arena/01a01aa3-novaiptv`  
**Package:** `studio.vesper.player` · minSdk 26 · **targetSdk 36** · compileSdk 36
**This is not legal advice.** IP / DMCA / store policy is enforced case-by-case.

Historical review retained for context. The current Windows toolchain runs Gradle; `ArtworkTitleTest` and the full unit suite are green. See `AGENT_HANDOFF.md` for current release state.

The **how** lives in `RELEASE_PLAN.md`. This file is the **why**.

---

## Executive verdict

**No-go for Play until the P0s in §2 are closed.**

Nova is a real Android TV **player**, not a content service. That is the only viable store story. The architecture (Media3, Room migrations, PlayerBudget, D-pad Home, official TMDB / OpenSubtitles / YouTube IFrame) is commercially credible.

The launch risk is not a missing TiviMate feature. It is:

1. **Listing and Data Safety that do not match the code** (9-view, “timeshift”, “encrypted on device”, “only hosts you configure”).
2. **Secrets that leave the vault** (Xtream user/password baked into Room URLs; OpenSubtitles password in plain DataStore; Room/DataStore included in Android Auto Backup).
3. **Process-death data corruption** (non-atomic import, leaky delete, hung recordings).
4. **Playback isolation bugs** (one mutable OkHttp header map for every decoder).
5. **TV-quality and security config** (auto PiP, user CAs in release, global cleartext for first-party APIs).

Ship a **smaller, honest v1**. Do not add cloud sync, 9-view, live ring-buffer timeshift, or playlist shops.

---

## 1. Play Store roadblocks

### 1.1 Intellectual property

Play allows players and TV DVR. It bans apps that **encourage or induce** infringement. A disclaimer is required and is **not** a legal shield.

| Risk | Nova today | Ship rule |
|---|---|---|
| Looks like you supply TV | Name “Nova IPTV”; Home will show whatever the tester’s playlist has | First screenshot = empty Add Playlist. Store art = wordmark only. Reviewer playlist = your nginx + Big Buck Bunny / Sintel. |
| Recording = local copy | `RecordingService` writes `.ts` | Frame as **optional time-shift of a stream the user is licensed to receive and to record**. Viewing rights ≠ recording rights. **Decision gate:** hide PVR in v1 if review looks hostile. |
| Bundled content | Code deletes playlist id `demo` | Do not mention a showcase catalogue. |
| Trailers / artwork / subs | Official TMDB, iTunes, YouTube IFrame, OpenSubtitles | Do not extract YouTube. Do not scrape unofficial subtitle sites. TMDB `include_adult` is currently **true** — flip to **false** before launch. |
| Keyword / trademark traps | “IPTV”, “Xtream”, competitor names | “Xtream-compatible portal.” No TiviMate / Smarters / studio brands. |
| Name collision | Play already has “IPTV Nova” / “Nova IPTV” players | Listing title is **Vesper**. The pre-release package identity is `studio.vesper.player`; Play Console must confirm availability on first upload. |

Required listing sentence:

> Nova IPTV is a media player. It does not provide, host, sell, curate, or endorse television channels, playlists, or media services. Users must supply their own authorised sources and are responsible for the rights to access **and** to record content.

If review asks where playlists come from: **from the user’s own provider**. Never link playlist shops, Telegram, or “free M3U.”

### 1.2 Network security

`network_security_config.xml` + manifest:

- Global `cleartextTrafficPermitted="true"`
- Trusts **system and user** CAs for every host
- `usesCleartextTraffic="true"`

Play’s scanner flags user CAs in release. HTTP IPTV is acceptable if disclosed; **TMDB / OpenSubtitles / iTunes must not ride the same world-writable HTTP policy.**

Ship config:

- User CAs → `<debug-overrides>` only.
- `<domain-config cleartextTrafficPermitted="false">` for `api.themoviedb.org`, `image.tmdb.org`, `api.opensubtitles.com`, `itunes.apple.com`, `en.wikipedia.org`, `api.tvmaze.com`, `www.omdbapi.com`.
- Keep HTTP only for **user-supplied** playlist hosts. Optional follow-up: explicit “Allow insecure HTTP” toggle per playlist.

### 1.3 Secrets vs what the listing says

| Secret | Where it actually lives | Listing today |
|---|---|---|
| Xtream portal password | Vault (`nova_vault`) **and** baked into every `streamUrl` / `epgUrl` in Room (`…/live/{user}/{pass}/{id}.ts`) | “encrypted on device” |
| M3U stream URLs | Room as the user pasted them (may contain tokens) | implied encrypted |
| OpenSubtitles user/password, optional TMDB/OMDb keys | **Plain** Preferences DataStore `nova_settings` | not disclosed |
| Parental PIN | Salted SHA-256 in DataStore (not Keystore, no lockout) | “PIN encrypted” |
| Android Auto Backup | Excludes only three SharedPreferences files. **Room `nova.db` and DataStore are backed up.** | contradicts “stays on device” |

This is the most serious finding from the third audit. Vault-only thinking is incomplete.

**v1 bar (not a full identity rewrite):**

1. `allowBackup="false"` **or** exclude `nova.db`, DataStore `nova_settings`, recordings, and diagnostics from backup/transfer.
2. Stop writing Xtream user/password into persisted URLs. `xtreamStreamId` already exists — build `$root/live/$user/$pass/$id.ts` **in memory** at play / record / EPG time from the vault.
3. Move OpenSubtitles password (and optional API keys) into the vault, or drop the in-app password field and keep login session-only.
4. Never claim “all credentials are encrypted.”
5. Fail closed (or a loud Diagnostics banner) if EncryptedSharedPreferences cannot be created.

### 1.4 Privacy policy and Data Safety

There is **no** public policy URL. Play requires one for any `INTERNET` app.

Do **not** write “we collect no credentials” or “network only to hosts you configure.”

Declare:

| Data | You collect? | Shared? |
|---|---|---|
| Playlist URL, Xtream user/password | On device | Sent to **the user’s provider** |
| PIN | On device (hash) | No |
| Watch history, favorites | On device | No |
| Recordings | On device / SAF | No |
| Artwork / trailers / subs | Titles, TMDB ids, IP | TMDB, iTunes, Wikipedia, TVMaze, OMDb, OpenSubtitles, YouTube |
| Crash logs | None today | — |

Policy must: identify the app + developer; list each third-party and why; explain local storage, backup, recordings, deletion; say artwork/subs/trailers can be turned off; **match the Data Safety form exactly**.

### 1.5 Metadata that does not match the app

| Claim | Code |
|---|---|
| 2 / 4 / **9** multi-view | UI and settings clamp to **2 or 4**. Budget *can* grant 9 on non-low-RAM. Listing must say **2 / 4**. |
| Timeshift | Provider **catch-up / archive** URLs, not a live ring buffer. Say **catch-up**. |
| Showcase catalogue | Deleted at startup. Already stripped from README; keep it out. |
| Passwords encrypted | See §1.3. |
| Traffic only to user hosts | Automatic TMDB / iTunes / OS / YouTube. |

Misleading claims are a [Deceptive Behavior](https://support.google.com/googleplay/android-developer/answer/17006354) / [Metadata](https://support.google.com/googleplay/android-developer/answer/9898842) issue.

### 1.6 Target API and TV quality

- `LEANBACK_LAUNCHER` **and** phone `LAUNCHER` + `leanback required=true` = dual form-factor.
- After **31 Aug 2026**, new **phone** apps need API **36**. TV-only new apps may target API **34+**. The app deliberately supports both and now targets API 36.
- Keep both phone `LAUNCHER` and TV `LEANBACK_LAUNCHER` unless product support changes.
- Auto PiP on `onUserLeaveHint` (`MainActivity`) violates current TV quality: PiP must be an **explicit in-app action**. Remove auto-enter.
- FGS types `mediaPlayback` + `dataSync` need Play Console declarations **and a demo video**.
- Pre-launch report does **not** test Android TV. Manual TV devices are mandatory.
- New personal Play accounts (after 13 Nov 2023) need **12 testers opted in for 14 days** before production.

---

## 2. P0 — do not upload an AAB until these are done

Verified in this tree.

### P0-A — Store identity (copy + package)

1. Freeze v1 claims: player only, **2 / 4** multi-view, **catch-up** (not timeshift), no showcase, honest encryption language.  
2. Dual form-factor: keep both launcher categories and target API 36.
3. Privacy policy + terms live on HTTPS; link in About.  
4. Store art at **exact** Console sizes: icon 512×512, feature graphic 1024×500 (missing), TV banner **1280×720** (`store/tv_banner.png` is 1376×768). 2–8 TV screenshots 1920×1080, no channel logos.  
5. TMDB `include_adult` default **false**.  
6. Replace hardcoded TMDB fallback key before the store AAB.

### P0-B — TLS

7. User CAs debug-only. HTTPS domain-config for first-party APIs (§1.2).

### P0-C — Secrets and backup

8. Disable Android backup of Room + DataStore (or `allowBackup="false"`).  
9. Stop persisting Xtream passwords inside `streamUrl` / `epgUrl`; reconstruct at request time.  
10. OpenSubtitles password out of plain DataStore (vault or session-only).  
11. Vault: surface fallback in Diagnostics; do not silently look encrypted.

### P0-D — Database integrity

12. Wrap **entire** `saveImported` (playlist + channels + vod + episodes + diagnostics) in one `db.withTransaction`.  
13. `deletePlaylist` cascade: episodes, programs, xmltv, epg sources, history, reminders, WorkManager tags, settings pointers. Foreign keys are a later schema change — repository cascade is enough for v1.  
14. Empty Xtream VOD: distinguish **timeout/failure** (keep last catalog) from **genuine `[]`** (replace).  
15. `saveVodDetails` must keep `releaseMs`.

### P0-E — Recording (or hide it)

16. Startup reconcile: `RECORDING` rows → FAILED or COMPLETED from file size. Never resume a dead HTTP copy.  
17. One-at-a-time overlap policy (service already cancels the previous job — make that explicit in UI).  
18. Space check on the **SAF volume**, not only `getExternalFilesDir`.  
19. Attach channel User-Agent / Referer on the record HTTP request.  
20. If 16–19 slip: **hide Recordings** from Home and the listing for v1.

### P0-F — Playback isolation and TV quality

21. Isolated per-player / per-item HTTP request properties. Do not share one mutable `OkHttpDataSource.Factory` default-header map across main, preview, and multi-view. Apply UA/Referer on preview, multi-view, queue-next, and record.  
22. Remove automatic PiP on `onUserLeaveHint`. Optional explicit “Play in PiP” later.

### P0-G — Release gate

23. [done] `ArtworkTitleTest` passes; year/quality cleanup was fixed.
24. User confirms `:app:testDebugUnitTest` green and `:app:assembleRelease` + R8 on Windows. Room v4 migration from a v3 DB.  
25. No store signingConfig in Gradle — document the upload-key process. Keep mapping files.

---

## 3. P1 — first update or same week if cheap

| # | Item | Why |
|---|---|---|
| 1 | DataStore `update` reads `settings.value` then writes — concurrent lost updates | Serialize or edit from the Preferences snapshot |
| 2 | `PlaylistUpdateWorker` `runCatching { refresh }` always `Result.success()`; ignores `updateIntervalHours` | False “updated”; retry/backoff |
| 3 | `POST_NOTIFICATIONS` never requested | Recording/reminder drawer empty on API 33+ |
| 4 | PIN = salted SHA-256, no lockout | Call it a household lock, not security. Optional backoff. |
| 5 | EPG `runBlocking` in XMLTV callbacks | ANR on large guides |
| 6 | M3U / backup JSON have no size cap (XMLTV already 512 MB / 2M) | OOM on a 1.5 GB stick |
| 7 | HLS record is a naive segment copy (no keys / byte-range / fMP4) | Fail clearly on encrypted HLS |
| 8 | ArtworkEnrichWorker on every process start | Unexpected TMDB traffic in review |
| 9 | Mid-write disk check; `.partial` then rename | Safer PVR |
| 10 | Software-decoder fallback / refuse extra multi-view tiles | `DecoderInitializationException` on Fire Stick |
| 11 | Crash reporter (opt-in Crashlytics/Sentry) | TV SoC fragmentation |
| 12 | `saveImported` episodes for removed series can linger | Stale detail pages |

**Already shipped — do not re-list as missing:** audio track picker, embedded + OpenSubtitles + size, aspect modes, per-playlist UA/Referer fields, VOD-only external player, manual Retry, StatFs at schedule (wrong volume — P0-E), PlayerBudget, demo playlist deleted, OkHttp logs off in release, password-omit backup export.

---

## 4. Competitive v1 vs later

v1 is credible if Home, EPG, catch-up, 2/4 multi-view, PIN, continue watching, trailers, online subs, and honest errors work on a D-pad.

**Do not promise:** 9-view, live ring-buffer timeshift, series recording, Stalker, cloud sync, sleep timer (not implemented), Watch Next.

**Do not add for launch:** playlist search engines, free M3U, adult unlock, DRM stripping, YouTube download, “because you watched.”

After a clean listing: auto-reconnect, AC-3 passthrough, audio delay, FTS5, letter jump, Watch Next, software-decoder fallback, Drive/WebDAV (only with a new Data Safety).

---

## 5. Play Console checklist

### Legal / product

- [ ] Name clearance or list as **NOVA** (player).  
- [ ] Privacy policy + terms HTTPS, linked in-app and in Console.  
- [ ] Data Safety matches §1.4.  
- [ ] IARC = media player, no pre-packaged content. Category = **Video Players & Editors**.  
- [ ] Ads: No. IAP: No unless paid app. Audience 18+.  
- [ ] Copyright / takedown email.  
- [ ] App Access: legal reviewer M3U (your server).  
- [ ] FGS `mediaPlayback` + `dataSync` declared + demo video.  
- [ ] If personal account after 2023-11-13: 12 testers × 14 days.

### Package

- [x] Dual phone/TV launcher; API 36. User CAs debug-only. HTTPS domain-config.
- [ ] Backup excludes Room/DataStore.  
- [ ] Signed AAB, R8, mapping uploaded.  
- [ ] Icon 512×512, feature 1024×500, TV banner 1280×720, 1920×1080 screenshots.  
- [ ] 32/64-bit + 16 KB page size on native deps (no first-party `.so` today).  
- [ ] Internal → closed on a Google TV **and** a low-RAM stick. Fire TV ≠ Play review hardware.

---

## Bottom line

Keep Nova in the box: **a generic video player that speaks M3U/Xtream**. The third audit was right that credentials-in-Room and Auto Backup are worse than a missing feature. It over-ranked PIN hashing and a full foreign-key rewrite as ship blockers. `RELEASE_PLAN.md` is the sequenced work.

---

## Appendix — Third-audit cross-check

| Claim | Verdict |
|---|---|
| Xtream passwords in Room `streamUrl` / `epgUrl` | **Accepted as P0-C.** `PlaylistImporter` builds `$root/live/$user/$pass/$id.ts`. |
| DataStore holds OS password + API keys | **Accepted as P0-C.** |
| Android backup includes Room/DataStore | **Accepted as P0-C.** Only three prefs excluded. |
| Vault fail-open | Keep **P1** to surface; backup + URL rewrite are the real P0. |
| Non-atomic import / leaky delete | Already P0-D. |
| DataStore lost concurrent writes | **P1.** Real, not a store reject. |
| Recording lifecycle (START_NOT_STICKY, overlap, wrong StatFs, no headers, no `.partial`) | **Accepted.** P0-E or hide PVR. |
| Shared mutable HTTP headers | **Accepted as P0-F.** One `mainHttpFactory`; preview/multi-view often never set UA. |
| Unbounded M3U / backup JSON | **P1.** XMLTV already capped. |
| Auto PiP | **Accepted as P0-F.** |
| Update worker swallows failures | **P1.** |
| No `POST_NOTIFICATIONS` request | **P1.** |
| PIN SHA-256 = P0 | **Rejected as P0.** Household lock. Honest copy. |
| 9-view / timeshift / showcase / encryption claims | **Accepted.** Copy freeze. |
| `include_adult=true` | **Accepted as P0-A.** |
| `ArtworkTitleTest` red | **Resolved.** Unit tests now pass; year and quality tokens are stripped. |
| Name collision | **Accepted** as legal note, not a code P0. |
| Full Room foreign keys before ship | **Rejected as P0.** Repository cascade first. |
| QR pairing / sleep timer as launch-required | **Rejected.** Nice-to-have. |
| 16 KB / FGS video / 12×14 testers | **Accepted** as Console process. |
