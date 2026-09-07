# Play Console — remaining Batch 7 (you)

**Not legal advice.** Package `studio.vesper.player`. Listing title **Vesper – IPTV Player**. Developer **Vesper Digital Studio**. Public developer/support email **vesper_player@proton.me**.

## Graphics

Upload from this folder: icon, `feature.png`, `tv_banner.png`, four screenshots. First screenshot = Add Playlist.

## Data Safety

Copy answers from `DATA_SAFETY.md`. Must match `docs/privacy.html`.

## Privacy / terms URLs

Same URLs as in `strings.xml` (`privacy_url`, `terms_url`). Host them first (see README).

## App Access

Give reviewers a **legal** M3U on a server you control (for example nginx + Big Buck Bunny / Sintel). Never a pirate playlist, Telegram, or “free M3U” shop.

## Foreground services

Declare **Data Sync** only. It covers the manifest's `dataSync` foreground services used for recording and long-running WorkManager refreshes. Do not declare `mediaPlayback`; Vesper does not currently ship a media-playback foreground service. Record a short demo video that schedules or starts one legal recording and shows its foreground notification.

## Alarm and reminder permission

Declare `SCHEDULE_EXACT_ALARM` for user-scheduled EPG program reminders and recordings that must start at a chosen broadcast time. Explain that Vesper falls back to WorkManager when exact-alarm access is unavailable.

## Other

- Category: Video Players & Editors. Ads: No. IARC: media player, no pre-packaged content. Audience 18+ if you prefer.
- Copyright / takedown email on the listing.
- Signed AAB + R8 mapping. Internal track first, then a Google TV **and** a low-RAM stick. Fire TV is not Play review hardware.
- Personal Play accounts created after 13 Nov 2023: 12 testers opted in for 14 days before production.
- Keep `tmdbApiKey=` and `openSubtitlesApiKey=` in **real** `local.properties` for the store AAB. Never commit them. There is no TMDB key in source.
