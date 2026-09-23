# Casting from the mobile player — options, cost, and the IPTV-specific gotchas

Date: 2026-09-22 · Status: proposal, waiting on your pick · Scope: **mobile only** (TV files untouched)

## What the repo has today

- No cast code of any kind: no Cast SDK, no `MediaRouter`, no DLNA/UPnP, no `media3-session`
  (grep over `app/src` + `gradle/libs.versions.toml` comes back empty).
- Playback is Media3 ExoPlayer 1.8.1, driven by the singleton `PlayerManager` (a `main` player plus a
  `preview` player, live-retry handling, playback budgets, per-target headers).
- The mobile player renders that ExoPlayer in a `PlayerView` inside `AndroidView`
  (`ui/mobile/player/MobilePlayerScreen.kt`), with a top bar that already has back / channels / PiP /
  options icons — a cast icon has a natural home there.
- Streams are requested with headers: `StreamHeaders.DEFAULT_UA = "VESPER"`, or the playlist's own
  `userAgent`/`referrer` when the provider sets them. That detail decides which cast route works.

## The thing that makes IPTV casting different

With Chromecast, **the TV fetches the stream itself** — the phone only sends the URL. So:

1. **Custom headers do not survive.** The Default Media Receiver cannot be told to send
   `User-Agent: VESPER` or a `Referer`. Providers that check either will refuse the TV's request.
2. **HLS needs CORS.** The Default Media Receiver plays HLS only if the playlist/segments come back
   with `Access-Control-Allow-Origin`. Most IPTV providers do not send it.
3. **Raw MPEG-TS cannot be cast.** A `/live/user/pass/1234.ts` endpoint has no receiver-side decoder.
   HLS (`.m3u8`), DASH and MP4 are fine. Many Xtream providers answer the same channel as `.m3u8`,
   which is castable.
4. **Provider connection counts.** While casting, the TV holds the connection. If the phone keeps
   streaming the same channel, the account is burning two connections for one viewer.

Every route below is a different answer to 1–3.

## Route A — Chromecast (Google Cast SDK) + a small proxy on the phone  *(recommended)*

- Add `androidx.media3:media3-cast:1.8.1` (matches the current Media3) and
  `com.google.android.gms:play-services-cast-framework`.
- Sender side: `CastContext`, an `OptionsProvider` with the **Default Media Receiver** id
  (`CC1AD845`), `CastPlayer` (a Media3 `Player`, so the existing UI/state keeps working), and a cast
  button in the mobile player top bar.
- **No Cast Developer Console registration is needed** while we use the Default Media Receiver
  (registration and a custom app id are only required for the Styled/Custom receiver).
- The proxy: a tiny foreground HTTP server on the phone (the app already ships foreground services for
  recording) that fetches the provider stream with the playlist's real headers and re-serves it with
  CORS headers. The receiver then plays `http://<phone-lan-ip>:<port>/hls/<token>.m3u8`.
  - Fixes (1) and (2) completely, and works for **local recordings** too (they are files on the phone).
  - Cost: phone and TV must be on the same LAN; the server must stay alive while casting; phone
    should not be allowed to deep-sleep.
- Still cannot fix (3): a raw `.ts` channel must be replaced by its HLS URL (or not cast).

## Route B — Chromecast, no proxy (simplest, narrower)

Same SDK and UI work as A, minus the proxy. Works only when the provider serves HLS/MP4 with CORS and
does not care about the user agent. Cheap to try, and A can grow out of it later — but with typical
IPTV providers I expect "connects, shows the title, spins, fails".

## Route C — Screen mirroring shortcut (no SDK, works today)

A cast button in the player that opens the system cast/mirroring UI
(`Settings.ACTION_CAST_SETTINGS`). Zero dependencies, zero receiver registration, mirrors the whole
phone (portrait), burns battery, and Samsung's own "Smart View" may not expose a matching intent, so
it needs a graceful fallback. Useful as a discoverability shortcut, not as a real cast.

## Route D — DLNA/UPnP push

Hand-rolled SSDP discovery + `AVTransport` SOAP push: no Google dependency, reaches older smart TVs and
some receivers, and the stream URL can carry the provider's own query auth (but, again, not custom
headers). Cost: a few hundred lines, flaky device metadata, no Play-store support surface. Only worth
it if your TVs are not Cast-capable.

## Recommendation

Route **A**, in three steps so each one is device-testable:

1. **Sender plumbing + button** — dependency, DI, `CastContext`, `OptionsProvider`, `CastPlayer` swap in
   `PlayerManager`, cast button in the mobile player top bar, cast state in `PlayerViewModel`
   (including: release the phone's own playback and its provider connection when a session starts).
2. **The LAN proxy** — foreground server that injects headers + CORS, plus the URL it hands to the
   receiver. This is what makes provider-locked streams actually play.
3. **Session polish** — live channel switching while casting (new `MediaInfo` without dropping the
   session), "playing on <device>" state in the player UI, and the mini-EPG/next-episode behaviour.

Sequencing note: step 1 alone is already visible and testable on the phone; step 2 is what decides
whether *your* providers work, so both land in one round if you want it working end-to-end.

## Open questions (asked separately)

1. Which route — A (recommended), B, C, or D?
2. What may be cast — everything (live, movies, series, catch-up, recordings) or live only?
3. Where should the button appear — mobile player only, or also on the Live tab's preview, the detail
   screen and the mini-EPG?
