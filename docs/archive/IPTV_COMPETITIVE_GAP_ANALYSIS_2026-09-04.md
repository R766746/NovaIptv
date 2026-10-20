# Vesper IPTV Competitive Gap Analysis — 2026-09-04

## READ FIRST — purpose and requested second opinion

This report compares Vesper with leading IPTV players using the Vesper source tree and current
official product pages/store listings available on 2026-09-04.

Repository baseline for the comparison:

- Branch: `main`
- Commit: `8c04aee48a6090e5e2869472488470beede8f096`
- Product: Vesper, an Android TV-first IPTV player that supplies no content

The next reviewing agent should:

1. Verify every claimed Vesper capability against the current source, not only `README.md`.
2. Challenge the priority and effort estimate for every proposed gap.
3. Identify features that can reuse existing models, repositories, player controls, and Compose UI.
4. Flag features that introduce substantial security, privacy, Play-policy, storage, or lifecycle risk.
5. Recommend the smallest high-value release plan rather than copying every competitor feature.
6. Preserve Vesper's TV-first, privacy-first, low-cost-device positioning.

Do not treat competitor marketing claims as proof of quality. They establish feature availability;
Vesper should implement only features it can make reliable.

## Executive conclusion

Vesper is no longer missing the baseline IPTV feature set. It implements approximately 75–80% of
the capabilities users expect from a serious TV-first IPTV player: live TV, M3U and Xtream import,
EPG, provider catch-up, movies and series, search, scheduled recording, reminders, parental
controls, external-player handoff, auto frame rate, subtitle controls, backup, and stable
four-screen multiview.

The principal competitive gap is not basic playback. It is depth in:

- channel and group management;
- local timeshift and advanced DVR;
- provider account/connection awareness;
- TV platform conveniences such as PiP, remote mapping, and home-screen integration;
- optional multi-device synchronization;
- provider formats beyond M3U and Xtream.

The recommended strategy is to compete on reliable playback, privacy, low-memory hardware, and a
clean TV interface. Vesper should not attempt to duplicate every integration offered by mature
players in one release.

## Current verification state

At the baseline commit:

- Debug compilation, unit tests, debug APK assembly, lint, and release APK assembly passed.
- Room migrations 6→7 and 7→8 passed as focused instrumentation tests on an Android 14 TV.
- Durable reminder persistence passed on the Android 14 TV.
- A physical-TV macrobenchmark using an isolated 10,000-channel catalogue passed five iterations.
- Median CPU frame duration was 16.7 ms; P90 was 21.7 ms; P99 was 25.2 ms.
- The benchmark package is isolated as `com.nova.iptv.benchmark`, so it cannot overwrite normal
  Vesper data.
- The user is currently field-testing whether a reminder appears and a scheduled recording starts
  after normally exiting the app.
- A real-provider install-over test from database v6 remains manual because it requires test
  provider credentials and an old APK on an isolated device/emulator.

## Competitive reference set

The comparison focuses on products with meaningful Android TV usage or feature overlap:

- TiviMate — 5M+ Play downloads; TV-first; advertises M3U, Xtream, Stalker, EPG, catch-up,
  recording, parental controls, search, and multiview.
- Televizo — 5M+ Play downloads; advertises multiple playlists, EPG, catch-up, Chromecast,
  parental control, and track/subtitle selection.
- Smarters Pro — 5M+ Play downloads; advertises multi-playlist, multi-user/multi-screen, PiP,
  Chromecast, parental controls, and cross-platform clients.
- iMPlayer — 500K+ TV downloads; advertises cloud management, device synchronization, local
  timeshift, downloads, Trakt, reminders, multiview, and extensive organization tools.
- Sparkle TV — a smaller but directly relevant Android TV DVR/PVR competitor; advertises local
  timeshift, scheduled program/series recording, multiview, home-screen integration, remote
  customization, sleep timer, and numerous tuner/backend sources.
- OTT Navigator — relevant for advanced provider controls, cloud-linked backups, PiP, and Studio
  multiview.
- MYTVOnline3 — hardware-bound but useful as a reference for integrated schedules, PiP, timeshift,
  and watch-one/record-another workflows.

Official sources are listed at the end of this report.

## Capability matrix

| Area | Vesper at baseline | Leading-product capability | Gap |
|---|---|---|---|
| Provider input | M3U URL, M3U local file, Xtream Codes | TiviMate adds Stalker; Sparkle adds Stalker and many PVR/tuner backends | High for Stalker; low for niche backends |
| Live playback | Media3, separate live/VOD buffers, AFR, tunneling, retries, track selection, external player | Mature players offer similar controls; Smarters also promotes VLC fallback | Near parity, with device-compatibility maturity still to prove |
| EPG | Provider/custom URL/local XML/XML.GZ, multiple sources, manual assignment, global shift, search | Richer per-channel/source offsets, artwork, and editing in some competitors | Medium |
| Catch-up | Xtream and M3U template-based provider catch-up/start-over | Common in all major products | Near parity; broaden interoperability testing |
| Local timeshift | No durable rolling local live buffer | Sparkle and iMPlayer explicitly support local timeshift | High |
| Multiview | Persistent 2/4 layouts, decoder budget, automatic 4K feed optimization/downshift | TiviMate/Sparkle multiview; OTT Navigator supports larger Studio layouts | Strong for realistic hardware; missing provider connection awareness |
| Recording | Scheduled/current program recording, padding, SAF/app storage, partial-file preservation, list/progress | Series/recurring recording, conflicts, concurrent recordings, NAS/SMB, richer retention | High |
| Reminders | Durable Room storage, exact-alarm path, fallback worker, list/removal, notification actions | Common scheduling feature | Competitive if field test passes |
| VOD | Movies/series, seasons, resume, autoplay-next, watchlist, ratings, trailers, metadata/poster enrichment, recommendations | iMPlayer adds Trakt and download workflows | Strong; sync/download gaps remain |
| Organization | Favorites, one-way channel hiding, sorting, folder reorder, group locks | Rename, restore hidden items, custom groups, bulk editor, pin groups, merged favorites | High |
| Search | Channels, programmes, movies, and series | MYTVOnline3 also searches recordings/schedules/radio; some products search deeper metadata | Medium |
| Parental control | Salted PIN, persisted lockout, group/settings locks | Comparable controls, sometimes profile-specific | Good baseline |
| Backup | Local JSON backup/restore with optional password omission | iMPlayer/OTT Navigator offer cloud-linked device sync/management | Medium/high strategic gap |
| TV integration | TV launcher, D-pad focus, keep-screen-on during playback | PiP, Android TV home recommendations, Play Next, recent channels, recordings | High polish gap |
| Convenience | Themes, font/poster/logo sizes, startup modes, buffers, AFR | Sleep timer, remote-button mapping, multiple UI languages | Medium/high |
| Privacy/security | Local credential vault, no content service, backups can omit passwords | Cloud competitors add convenience but increase account/data exposure | Vesper advantage |

## Priority gaps

### P1 — complete channel and group editor

This is likely the highest-value daily-use gap.

Vesper can hide a channel but does not provide a complete management surface for:

- viewing and restoring hidden channels;
- renaming channels and groups;
- creating custom groups;
- moving/copying channels between custom groups;
- pinning groups;
- bulk hide, lock, favorite, or unhide;
- custom channel numbering/order;
- combined favorites across multiple playlists.

Recommended first implementation:

1. Add `Playlist editor` under Settings.
2. Add visible/hidden filters and an immediate Unhide action.
3. Add bulk selection and group-level hide/lock/favorite operations.
4. Add local aliases for channel/group names without mutating provider data.
5. Preserve all local edits across playlist refresh by stable IDs/matching.
6. Add pinned groups and custom groups only after refresh persistence is tested.

Risk: provider refresh can silently erase local modifications if override data is stored directly in
provider rows. Prefer a separate overrides table or clearly preserved fields.

### P2 — provider status and connection limits

Xtream authentication already exposes some account metadata, including expiry, but the app does
not present a useful provider-health screen or enforce provider connection limits.

Add per playlist:

- account status and expiry;
- maximum connections;
- active connections where available;
- allowed formats;
- server timezone;
- last playlist/EPG update status and error;
- measured portal latency;
- a manual maximum-connections override;
- a `Test provider` workflow for auth, playlist, EPG, and one stream.

Use the effective connection limit in multiview and concurrent recording decisions. This directly
addresses cases where four decoders and sufficient bandwidth exist but the provider permits only
one or two connections.

### P3 — TV convenience pack

Implement these as separate, testable features:

1. Manual PiP action from fullscreen playback.
2. Sleep timer with 15/30/60/90-minute and end-of-program choices.
3. Remote-button mapping for channel up/down, guide, previous channel, captions, aspect, and
   record.
4. Android TV home-screen integration for Continue Watching, recent channels, and recordings.
5. Persisted previous-channel history for a reliable Last Channel shortcut.

Avoid automatic PiP on every Home/Back press. Manual PiP is more predictable on television
devices.

### P4 — DVR 2.0

After the present background-recording field test succeeds across several devices, add:

- recurring/series recording;
- manual date/time recording;
- a unified schedule containing reminders and recordings;
- conflict detection before scheduling;
- a conflict-resolution UI;
- more than one simultaneous recording only when device and provider limits allow it;
- record-one/watch-another accounting;
- failure reasons and retry actions;
- recording grouping/search;
- retention rules and storage quotas;
- first-class SMB/NAS support only if Android storage and credential handling are designed safely.

Do not increase concurrent recording count before provider connection limits and device/network
budgets are modeled.

### P5 — real local timeshift

Provider catch-up/start-over is not equivalent to a rolling local timeshift buffer.

A reliable implementation requires:

- continuous bounded writes to selected storage;
- MPEG-TS and HLS-specific handling;
- a ring-buffer/segment-retention policy;
- low-storage and device-removal handling;
- pause/rewind/go-live state behavior;
- cleanup after crashes or power loss;
- wear-aware defaults for low-cost flash storage;
- compatibility with recording and multiview budgets.

Treat this as a dedicated subsystem, not a small extension of the current catch-up URL builder.

### P6 — Stalker/MAC Portal support

Add this only after confirming user demand. It would close the largest provider-format gap against
TiviMate and several competitors.

Do not immediately add every Sparkle backend. Jellyfin, Plex, Tvheadend, Enigma2, HDHomeRun, and
similar sources substantially expand testing and support obligations and can dilute Vesper's IPTV
focus.

### P7 — optional synchronization

Potential synchronized data:

- favorites and watchlists;
- watch progress and ratings;
- custom groups and aliases;
- EPG assignments;
- settings;
- multiview layouts.

Architecture choices, in increasing operational cost:

1. Encrypted export/import via system document providers.
2. User-controlled WebDAV storage.
3. Google Drive application storage.
4. Vesper accounts and hosted synchronization service.

Recommendation: start with encrypted user-controlled sync. Do not operate a cloud account service
until monetization, privacy, deletion, breach response, and recurring hosting costs are defined.

### P8 — localization and broader platform support

Vesper is currently effectively English-only. Add locale-ready resources and test long/RTL strings
before international marketing.

Chromecast sender support is not a high priority while Vesper is TV-first. A reliable Cast feature
needs a mobile-controller UX and receiver compatibility; it should not be represented as a simple
button addition.

## Areas where Vesper is already competitive

Preserve and market these differentiators:

- realistic four-screen multiview with saved assignments;
- automatic optimized-feed selection and resolution/bitrate caps for 4K sources;
- hard decoder budgeting and low-RAM behavior;
- automatic live-stream reconnect;
- separate live and VOD playback tuning;
- AFR, tunneled playback, external-player handoff, and manual video/audio/subtitle selection;
- multiple EPG sources and manual EPG mapping;
- strong movie/series metadata enrichment from several sources;
- trailers, OpenSubtitles integration, watchlist, local ratings, and genre recommendations;
- credentials stored locally with encrypted-vault handling;
- a physical-TV 10,000-channel performance benchmark;
- no bundled playlists or supplied content.

## Recommended release plan

### Before the next public release

1. Complete the live reminder/background-recording field test on multiple Android versions.
2. Verify failed-recording and denied-permission messages are understandable without developer
   knowledge.
3. Add provider status and maximum-connection controls.
4. Add a minimal channel editor with Restore Hidden Channels.
5. Add manual PiP and a sleep timer.
6. Run the existing unit, lint, release, migration, D-pad, and physical-TV benchmark suites.
7. Correct public documentation: the actual multiview implementation is 2/4, while `README.md`
   still says 2/4/9. The README also contains stale SDK values; Gradle currently uses SDK 36.

### Immediately after release stability

1. Remote-button customization.
2. Rich channel/group editor and local aliases.
3. Recurring recording and conflict management.
4. Android TV home-screen integration.
5. Per-channel/source EPG offsets and EPG artwork improvements.

### Larger follow-on projects

1. Local timeshift.
2. Stalker/MAC support.
3. Encrypted multi-device sync or Trakt integration.
4. Concurrent DVR after connection/device budget enforcement.
5. Additional languages and, only if strategically desired, mobile/Cast experiences.

## Features not recommended now

- More than four simultaneous video tiles on low-cost TV hardware.
- A proprietary cloud account system before release stability and monetization are established.
- Every tuner/media-server backend supported by Sparkle.
- Automatic PiP that overrides expected Back/Home behavior.
- Concurrent recordings without provider connection accounting.
- Silent local timeshift enabled by default on limited flash storage.

## Suggested review questions for the next agent

1. Which P1–P3 items can be implemented without another Room schema change?
2. Should local channel/group overrides be normalized into dedicated tables?
3. Is the Xtream account response already sufficient for reliable connection-limit reporting?
4. Can manual PiP be added without restoring unwanted auto-PiP behavior?
5. Which Android TV home recommendations APIs remain appropriate at target SDK 36?
6. What storage architecture makes local timeshift safe on Chromecast/Fire TV-class hardware?
7. Which features need provider-specific fixtures or device-lab coverage before release?
8. Which public claims in README/store drafts do not match the current implementation?

## Official sources

- TiviMate Google Play listing:
  <https://play.google.com/store/apps/details?id=ar.tvplayer.tv>
- Sparkle TV Google Play listing:
  <https://play.google.com/store/apps/details?id=se.hedekonsult.sparkle>
- Televizo Google Play listing:
  <https://play.google.com/store/apps/details?id=com.ottplay.ottplay>
- Smarters Pro official features:
  <https://smarterspro.com/features/>
- iMPlayer official site:
  <https://implayer.tv/>
- iMPlayer TV Google Play listing:
  <https://play.google.com/store/apps/details?id=com.myiptvonline.implayer>
- OTT Navigator official FAQ:
  <https://ottnav.github.io/faq.html>
- OTT Navigator official changelog:
  <https://ottnav.github.io/changelog.html>
- Formuler MYTVOnline3 official product page:
  <https://www.formuler.tv/mytvonline3>
- MYTVOnline3 feature documentation:
  <https://www.formuler-support.tv/article/30-mytvonline3-what-s-new/>

