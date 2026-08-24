# Nova IPTV — Google Play pre-release review

**Date:** 2026-08-23 (updated after an independent second-opinion review)  
**Branch:** `arena/01a01aa3-novaiptv`  
**Package:** `com.nova.iptv` · version `1 / 1.0.0` · minSdk 26 · **targetSdk 35** · compileSdk 35  
**This is not legal advice.** IP / DMCA / store policy can change and is enforced case-by-case.

Static review of the current tree. Sandbox cannot assembleRelease. User last assembleDebug failed on a missing `}` in `Models.kt` (fixed in `aa36c4a`).

An independent Play-readiness report was checked against this tree. **Accepted** items are merged below. **Rejected or already-shipped** items are in the appendix so we do not treat a generic IPTV checklist as Nova’s backlog.

---

## Executive verdict

Nova is a **real Android TV player**, not a content service. That is the only viable Play-Store story. Competitors (TiviMate, OTT Navigator, Sparkle) ship as **player-only** with loud disclaimers. You can list, but **Google will reject or later remove the app** if the listing, screenshots, or in-app copy look like you provide channels.

**Do not submit this week** until the P0 items in §2 and the Play Console items in §5 are done. The product is close; the store package is not.

---

## 1. Play Store roadblocks & compliance

### 1.1 Intellectual property / DMCA (highest rejection risk)

Play’s [Intellectual Property](https://support.google.com/googleplay/android-developer/answer/9888072) and [Developer Programme Policy](https://support.google.com/googleplay/android-developer/answer/17190352) ban apps that **encourage or induce** copyright infringement. IPTV players are allowed; **pirate-playlist apps are not**.

| Risk | Why it applies to Nova | Mitigation |
|---|---|---|
| Listing implies you supply TV | Name “Nova IPTV”, feature graphic, screenshots of live sports / studio logos | Never show copyrighted channel logos you do not own. Banner/wordmark only. First screenshot: empty first-run + “Add a playlist you already own.” |
| Screenshots of premium channels | Home grid will show whatever the tester’s playlist has | Use a **private** test playlist of public-domain / self-hosted streams (Big Buck Bunny, Sintel, your own nginx) for store art |
| “Download / record” = local copy | `RecordingService` writes a `.ts` of the live stream | Policy explicitly cites “streaming apps that allow users to download a local copy of copyrighted content without authorisation.” Frame PVR as **time-shift of a stream the user is licensed to receive**, not “download movies.” Consider shipping **v1 without recording** if review is hostile. |
| Trailers / TMDB / OpenSubtitles | In-app YouTube IFrame + iTunes preview + OpenSubtitles sideload | Official APIs only (already). TMDB attribution is in About. Do **not** extract YouTube. Do **not** scrape unofficial subtitle sites. |
| Bundled TMDB key | `app/build.gradle.kts` falls back to `3a2692592d41043b9b4fce3f62aeaaf7` | Visible in the APK. TMDB ToS can revoke it. Use **your** key in `local.properties` and drop the hardcoded default before store. |
| OpenSubtitles consumer key | Baked into `BuildConfig` (correct “one app key” model) | Also extractable. Rotate if leaked. Never put username/password in the APK. |
| Trademark / keyword traps | “IPTV”, “Xtream Codes”, YouTube, TMDB, competitor names | Say “Xtream-compatible portal,” not “official Xtream.” Keep TMDB “not endorsed” line. Do **not** put TiviMate, OTT Navigator, IPTV Smarters, GSE, Sparkle, or studio brands in the title, short description, or tags. |
| Leftover “showcase catalogue” copy | `PLAY_LISTING.md` and `README.md` still advertise a built-in demo | **Code is clean:** `NovaApplication` deletes playlist id `demo`; no showcase generator remains. Listing/README must not claim one exists. Reviewers treat bundled sample streams as content. |

**Required listing language (keep it louder than the rest of the description):**

> Nova IPTV is a media player. It does not provide, host, or contain any playlists, streams, or media content. Users must supply their own authorised content.

Also keep:

- You do **not** endorse unlicensed streams.
- You will **remove** the app / cooperate on valid DMCA notices.
- If review asks “where do users get playlists?” the only safe answer is: **from their own provider**. Never link to playlist shops, Telegram, or “free M3U” sites.

### 1.2 Network security, certificates, cleartext, API keys

Current config (`AndroidManifest` + `res/xml/network_security_config.xml`):

- `android:usesCleartextTraffic="true"`
- `<base-config cleartextTrafficPermitted="true">`
- Trusts **system and user** CAs for **all** hosts

| Issue | Severity | Why it matters for Play |
|---|---|---|
| Global cleartext | P0 for policy narrative | Needed for LAN Xtream/M3U over HTTP. Reviewers accept this if the listing says so. **Do not leave TMDB / OpenSubtitles / iTunes on the same world-writable HTTP policy.** |
| User CAs trusted in release | P0 | Any installed MITM CA defeats TLS for TMDB, OpenSubtitles, and the vaulted portal. Move `<certificates src="user"/>` into `<debug-overrides>` only. Play’s automated security scan flags this. |
| First-party APIs not pinned to HTTPS | P0 (same change) | Add `<domain-config cleartextTrafficPermitted="false">` for `api.themoviedb.org`, `image.tmdb.org`, `api.opensubtitles.com`, `itunes.apple.com`, `en.wikipedia.org`, `api.tvmaze.com`, `www.omdbapi.com`. Keep cleartext only as the fallback for **user-supplied** playlist hosts. |
| Credentials in URLs | P1 | Xtream passwords travel as query params. OkHttp logging is BASIC in debug / NONE in release — good. Never show raw URLs in snackbars. |
| Bundled third-party keys | P1 | TMDB default key + OS key in `BuildConfig`. Disclose in Data safety. Rotate TMDB before ship. |

Play does **not** ban HTTP IPTV. It **does** expect you not to weaken TLS for your own cloud APIs.

### 1.3 Store listing, Data safety, privacy policy

Play requires a **public privacy policy URL** for any app with `INTERNET`. There is **no** privacy-policy file or URL in the repo.

Do **not** publish a policy that says the app “collects no credentials.” That is false. Xtream passwords and the parental PIN live on device (EncryptedSharedPreferences, with a silent plaintext fallback). Third-party APIs receive titles / TMDB ids. Write what actually happens.

Data Nova actually touches (declare all of this):

| Data | Collected by you? | Shared? | Notes |
|---|---|---|---|
| Playlist URL, Xtream user/password | On device only | No | EncryptedSharedPreferences (`nova_vault`); silent plaintext fallback `nova_vault_fallback` |
| Parental PIN | On device | No | Excluded from Android backup |
| Watch history, favorites | On device | No | Room |
| Recordings | On device / user SAF folder | No | Local `.ts` |
| Crash logs | **None today** | — | Add Play pre-launch + optional Crashlytics later |
| Artwork / trailers / subs | Device → TMDB, iTunes, Wikipedia, TVMaze, OMDb (optional), OpenSubtitles, YouTube | Those vendors | Disclose as “app functionality” |

`allowBackup="true"` with vault/PIN excluded is correct. Backup **export** can still write Xtream passwords in JSON unless the user checks omit — Settings currently always calls `onExport(it, true)` (omit = true). Keep that default. PIN is not in the JSON export today.

**Metadata:**

- Category: **Video Players & Editors** (TV). IARC questionnaire: treat as a **media player**, UGC = user-supplied playlists, no user-to-user chat. (IARC is not the Play category; do not file the app as a generic “Utility.”)
- Form factor: **Android TV**. You also declare `LEANBACK_LAUNCHER` **and** phone `LAUNCHER`. That is a **dual form-factor** app. After **31 Aug 2026**, new **phone** apps must target API **36**; **TV-only** new apps may target API **34+**. Your target 35 is fine **if you ship TV-only**. Remove the phone `LAUNCHER` intent unless you are ready for API 36 + a phone UI.

---

## 2. Immediate pre-launch fixes (P0 / P1)

Verified on this branch. Several items from `ANALYSIS.md` / `PROJECT_AUDIT_TODO.md` are **still open**.

### P0 — Do not ship without these

1. **Playlist save is still not one transaction.**  
   `PlaylistRepository.saveImported()` upserts the playlist, replaces channels, then wraps **only VOD** in `db.withTransaction`. Episodes and diagnostics sit outside. A kill mid-refresh still yields a mixed library. Wrap the **entire** replace (playlist + channels + vod + episodes) in one `withTransaction`.

2. **`deletePlaylist()` still leaks.**  
   Deletes channels, VOD, playlist row, vault password. Leaves **episodes, EPG programs, XMLTV mappings, EPG sources, watch history, recordings metadata**. DB grows; stale history/recordings can crash Play. Cascade-delete or document + purge.

3. **No recording crash recovery.**  
   `NovaApplication` never scans `RECORDING` rows. After force-stop / power loss a row stays “recording” forever. On start (and after reboot via WorkManager): mark orphans FAILED or COMPLETED with file size; never resume a dead HTTP copy blindly.

4. **Empty Xtream VOD still skipped.**  
   `if (vod.isNotEmpty())` keeps the old movie/series table. A provider that returns `[]` looks like “refresh worked” and leaves yesterday’s catalog. Distinguish **network/timeout failure** (keep last good catalog) from a **genuine empty** response (replace with empty).

5. **Release TLS must not trust user CAs, and first-party APIs must be HTTPS-only.**  
   See §1.2. One `network_security_config.xml` change: user CAs → `<debug-overrides>`; domain-config HTTPS for TMDB / OpenSubtitles / iTunes / Wikipedia / TVMaze / OMDb.

6. **Close the last compile landmine and cut a clean `assembleRelease`.**  
   `aa36c4a` fixed `Models.kt` missing `}`. Confirm `:app:assembleRelease` + R8 on Windows. Room is now **v4** (`releaseMs` / `airMs`) — first install after pull migrates; test upgrade from a v3 DB.

7. **Store identity vs phone launcher.**  
   Decide **TV-only** (recommended) or dual. TV-only: drop `LAUNCHER`, keep `leanback required=true`, APK banner 320×180. Dual: targetSdk 36 after 31 Aug 2026 and a usable phone layout.

8. **Store copy must not mention a showcase / demo catalogue.**  
   Code already deletes `demo`. `PLAY_LISTING.md` / `README.md` still advertise one. That is a Play-policy foot-gun.

### P1 — Should fix before or in first update

9. **PasswordVault silent plaintext fallback** — surface in Diagnostics; fail closed if possible. An independent review wanted this as P0. Keep P1: Play’s scanner looks at `network_security_config`, not SharedPreferences, and EncryptedSharedPreferences *does* fail on some OEM keystores so a fallback is operationally needed. Never export `nova_vault_fallback.xml`.  
10. **`saveVodDetails` does not preserve `releaseMs`** on merge (copies `addedMs` only). Opening a series can wipe a freshly imported release date. (`saveImported` itself now keeps `releaseMs`.)  
11. **No crash reporter** — Play pre-launch report will be your only crash signal. Firebase Crashlytics or Sentry, opt-in, no PII in breadcrumbs.  
12. **Hardcoded TMDB key** in Gradle — replace before AAB.  
13. **Release signing** — `release` has minify/shrink but **no store keystore**. Debug signing is only on `benchmark`.  
14. **versionCode = 1** — fine for first AAB; never reuse.  
15. **POST_NOTIFICATIONS** — required on API 33+ for recording/playback notifs; add a TV-friendly rationale or you record silently without a visible notif on some devices.  
16. **PiP + leanback** — `supportsPictureInPicture="true"` is fine; test on a Google TV, not only Fire TV.  
17. **ArtworkEnrichWorker on every process start** — can surprise reviewers with unexpected TMDB traffic. Gate behind “Fill posters” or first-run opt-in.  
18. **EPG `runBlocking` in XMLTV callbacks** (`EpgRepository` channel/programme batches). A large guide on a 1.5 GB stick can ANR during ingest. Bounded writer coroutine; keep last-good cache on failure (already).  
19. **Recording quota is only checked at schedule time** (`StatFs` in `RecordingRepository.hasSpace`). No mid-write check — a long PVR can fill the disk and crash the copy. Recheck every N MB.  
20. **Multi-view has no software-decoder fallback.** `PlayerBudget` caps 4 tiles on low-RAM / 9 otherwise, but every tile still asks for a hardware decoder. Fire Stick Lite class devices can still throw `DecoderInitializationException`. Fallback or refuse the 4th/9th tile with a snackbar.  
21. **Play Console graphics are the wrong sizes** — see §5.B. `store/tv_banner.png` is 1376×768 (Console wants **1280×720**). There is **no** 1024×500 feature graphic. `store/app_icon.png` is 1024×1024 (Console high-res icon is **512×512**; `drawable/store_app_icon.png` is already correct).

### Already in good shape (do not regress — and do not re-list as “missing”)

- Services `exported="false"`. No `RECORD_AUDIO`.  
- PlayerBudget / `onTrimMemory` / `onLowMemory`.  
- Preview promote rules (`attachablePlayer`, no `clearVideoSurface` on promote).  
- Official OpenSubtitles + official YouTube IFrame (no stream extraction).  
- First-run copy: player only; demo playlist deleted at startup.  
- OkHttp URL logging off in release.  
- **Audio track picker** in the player overlay (`selectAudio`).  
- **Embedded + sideloaded subtitles** with size setting (Media3 text tracks + SRT/VTT).  
- **Aspect modes** FIT / 16:9 / 4:3 / FILL.  
- **Per-playlist / per-channel User-Agent and Referer** (Add Playlist field + M3U `http-user-agent`).  
- **VOD-only external player** (VLC / MX / Just Player) — live stays in-app.  
- **Manual Retry** on player and multi-view errors.  
- **StatFs space check** before scheduling a recording.  
- Backup export **omits passwords by default**.

---

## 3. Must-have features for a competitive v1

You already match a surprising amount of TiviMate/OTT (three-pane Home, EPG, catch-up, multi-view, parental PIN, continue watching, trailers, online subs, audio/subtitle pickers, aspect, UA, external VOD). Gaps that **hurt review or retention**:

| Gap | Why it matters | v1 recommendation |
|---|---|---|
| Privacy policy + in-app legal screen | Play blocker | Host a one-page policy; link from Settings → About |
| Playlist health | Users blame the app | After import: live/movie/series counts (you have this) + **failed stream sample** |
| Recording | Policy + quality | Ship **off by default** or hide behind Settings; never advertise “download movies” |
| EPG empty | You already parse short-EPG | Honest empty state (already). Do not invent listings |
| Live auto-reconnect | Retention, not a store blocker | Media3 already retries some loads. Add a **bounded** exponential backoff (e.g. 3 tries / 10 s) that **stays on the channel** instead of dumping to the error card. Manual Retry already exists. |
| Crash reporter | TV SoC fragmentation | P1 above |
| Letter jump A–Z | You flagged this | Nice-to-have, not a store blocker |
| Audio delay / AC-3 passthrough | Soundbar / Bluetooth sync | **v1.1** — not a launch gate. Track *selection* already works. |
| Account / cloud sync | TiviMate has it | **Do not add** for v1 — extra Data safety + auth surface |
| Ads / IAP | Play billing if digital goods | Keep **paid up-front or free**. No playlist marketplace |

**Do not add for launch:** playlist search engines, “free M3U”, adult unlock, DRM stripping, YouTube download, smart “because you watched” shelves (looks like you recommend content).

---

## 4. Longer-term roadmap (after a clean listing)

Corrected against what is **already in the tree**. Do not treat shipped work as Phase 1.

- **v1.1 playback:** bounded live auto-reconnect, AC-3/E-AC-3 passthrough, audio delay ±500 ms, HDR metadata passthrough, AV1 where the SoC allows, software-decoder fallback for multi-view, mid-recording disk guard.  
- **Live:** dedicated zap decoder reuse (you already promote preview), optional tunnel default-off (shipped).  
- **Library:** FTS5 (today is FTS4), normalized genres, atomic sync, letter jump.  
- **PVR:** startup reconcile, quota during write, play-before-complete for catch-up.  
- **Android TV platform:** Watch Next / continuation row, Leanback global search, Google Assistant voice search. Only after TV-only listing is live.  
- **Sync:** optional encrypted backup to Drive/WebDAV — only after privacy policy + Data safety update.  
- **UI:** phone layout only if you keep `LAUNCHER`; otherwise stay 10-foot.  
- **Platform:** compile/target 36 when you want a **phone** listing; TV can stay 35 until Google moves TV.  
- **Observability:** Play Vitals + opt-in Crashlytics, no PII in breadcrumbs.

---

## 5. Play Console submission checklist

### A. Product / legal (do these first)

- [ ] Host **Privacy Policy** (HTTPS). Cover: on-device credentials, third-party APIs (TMDB, OpenSubtitles, iTunes, Wikipedia, TVMaze, YouTube), no sale of data, how to delete (uninstall + SAF folder). Do **not** claim “we collect no credentials.”  
- [ ] Host **Terms**: player only; user is responsible for playlist legality.  
- [ ] Developer account: **organization** preferred; D-U-N-S if org.  
- [ ] Content rating (IARC) completed — media player, no pre-packaged content.  
- [ ] News / COVID / COVID-adjacent: N/A.  
- [ ] **Data safety** form filled from §1.3.  
- [ ] **Ads:** No. **In-app purchases:** No (unless you sell the app as paid).  
- [ ] Target audience: 18+ recommended (user playlists can include anything).  
- [ ] Government / ID / financial: No.

### B. Technical package

- [ ] `git pull` latest `arena/01a01aa3-novaiptv`; `:app:assembleRelease` succeeds with R8.  
- [ ] Upload **AAB**, not APK.  
- [ ] Create a **Play App Signing** upload keystore (not the debug key).  
- [ ] TV-only: remove phone `LAUNCHER` **or** bump targetSdk 36 if dual.  
- [ ] APK `android:banner` 320×180 PNG in `drawable-*dpi` (already). Do not restore `tv_banner.xml`.  
- [ ] **Play Console TV banner: exactly 1280×720**, JPEG or 24-bit PNG, no alpha. `store/tv_banner.png` is **1376×768** today — regenerate.  
- [ ] **Feature graphic: exactly 1024×500**, JPEG or 24-bit PNG, **no alpha**. Missing from `store/`. Wordmark + “A player. Not a provider.” No channel logos.  
- [ ] High-res icon **512×512** 32-bit PNG with alpha (`drawable/store_app_icon.png`). Do not upload the 1024×1024 `store/app_icon.png`.  
- [ ] TV poster 1280×720 or 1080×1920 (`store/feature_poster.png` is 1080×1920).  
- [ ] **2–8 TV screenshots**, 16:9, prefer **1920×1080**, **without** copyrighted channel art. First frame = empty Add Playlist.  
- [ ] Short description ≤80 chars from `PLAY_LISTING.md`.  
- [ ] Full description: player-only disclaimer in the first paragraph; no provider / competitor names that look like partners.  
- [ ] Contact email + privacy URL on the listing.  
- [ ] Network security: user CAs debug-only; HTTPS domain-config for first-party APIs.  
- [ ] Replace bundled TMDB key.  
- [ ] Confirm OpenSubtitles key is **your** consumer key, not a leaked one.  
- [ ] `versionCode` / `versionName` set; release notes.  
- [ ] ProGuard mapping uploaded with the AAB (R8).  
- [ ] Test track first (internal → closed). Smoke on **two** boxes: one Google TV / Android 12+, one low-RAM Android 9/10 stick. Fire TV is **not** Play review hardware.

### C. Reviewer hygiene

- [ ] First launch: welcome → Add playlist. No hidden catalog. No “Browse showcase.”  
- [ ] If they require a demo login: give a **legal** Xtream/M3U (your own nginx + Big Buck Bunny), never a grey-market portal.  
- [ ] Settings → About shows version, TMDB attribution, player-only line.  
- [ ] No debug `applicationIdSuffix` on the store variant.  
- [ ] Pre-launch report: zero crashes on the TV form factor.

### D. After you go live

- [ ] Monitor Policy status and Vitals (ANR on `HomeScreen` / player / EPG ingest).  
- [ ] Respond to DMCA: remove nothing you do not host; still take the notice seriously and reply that you do not provide content.  
- [ ] Never add “recommended playlists” in an update — that is how IPTV apps get banned.

---

## Suggested 10-day launch sequence

| Day | Work |
|---|---|
| 1 | Confirm `assembleRelease`. Privacy policy + terms live. Strip showcase sentences from listing/README. |
| 2 | `saveImported` one transaction + `deletePlaylist` cascade + recording reconcile + empty-VOD policy. |
| 3 | Network security (no user CAs in release; HTTPS domain-config). Drop phone LAUNCHER. New TMDB key. |
| 4 | Store art at the **exact** Console sizes (1024×500, 1280×720, 512×512). Data safety draft. |
| 5 | Internal test AAB on a Google TV. |
| 6–7 | Fix whatever pre-launch report and your TV find. |
| 8 | Closed testing track (second device: low-RAM stick). |
| 9 | Policy checklist pass. |
| 10 | Production (or stay on open testing if review is slow). |

**Bottom line:** the player is commercially credible. Play will treat you as a **generic video player that happens to speak M3U/Xtream**. Stay in that box. The blockers are store packaging, TLS config, and a handful of data-integrity holes — not a missing “killer feature.”

---

## Appendix — Independent review cross-check

Checked against the current tree. Used to update this document; not a second backlog.

| Other-review claim | Verdict | Action |
|---|---|---|
| Zero bundled URLs / no sample streams | **Accepted** | Code already deletes `demo`. Listing/README still advertised a showcase — treat as P0 copy. |
| Screenshots must not show HBO/ESPN/Netflix/Sky | Already in §1.1 | Unchanged. |
| Keyword traps / competitor names | **Accepted** | Added to §1.1. |
| User CAs in release = scanner flag | Already P0 | Unchanged. |
| Scope cleartext; force HTTPS for TMDB/OS | **Accepted** | Folded into P0 #5 as domain-config. |
| Hide third-party keys; no OS user/pass in APK | Already §1.1 / P1 | Unchanged. |
| Backup: omit or encrypt passwords | Already default-omit | Keep omit=true. |
| Atomic `saveImported` / cascade delete / recording reconcile / empty catalog | Already P0 | Unchanged. |
| Elevate vault fallback to P0 | **Rejected as P0** | Real issue, kept P1 with rationale (§2 #9). |
| EPG `runBlocking` | **Accepted as P1** | ANR risk, not a policy reject. |
| Hardware decoder budget + software fallback | **Partly already done** | Budget exists; software fallback added as P1. |
| Stream auto-reconnect as launch-required | **Rejected as P0** | Retention feature; Media3 + manual Retry exist. v1.1. |
| Audio track + AC-3 passthrough + audio delay | **Split** | Track picker **shipped**. Passthrough/delay = v1.1. |
| Subtitles / CEA-608 / SRT / sizing | **Mostly shipped** | Embedded + OpenSubtitles + size. Teletext extras later. |
| Crashlytics / Sentry | Already P1 | Unchanged. |
| Storage quota guard | **Partly shipped** | StatFs at schedule; mid-write check added as P1. |
| External player / custom UA / aspect as Phase 1 | **Rejected** | All three **already shipped**. |
| FTS5, Watch Next, voice search, Drive/WebDAV | Roadmap | FTS5 already planned. Watch Next / Assistant added to §4. Cloud sync stays post-v1. |
| Smart recommendations | **Rejected for v1** | Looks like the app recommends content. |
| Phone/tablet layout | Already “TV-only” | Unchanged. |
| Privacy text “collects no credentials” | **Rejected** | Inaccurate. Use §1.3 table. |
| Target SDK “35 or higher” | **Incomplete** | Dual form-factor + 31 Aug 2026 API 36 rule stays. |
| Feature graphic 1024×500, icon 512×512, TV screenshots 1920×1080 | **Accepted** | Other review’s **320×180 TV banner** is the **APK Leanback** size. Play Console TV banner is **1280×720**. |
| IARC = “Utility/Media Player” | **Split** | IARC = media player. Play **category** = Video Players & Editors. |
| Two-device smoke test | **Accepted** | Added to §5.B. |
