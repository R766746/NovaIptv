# Play Console — Data Safety draft (Batch 7)

**Not legal advice.** Match this form to the code and to `docs/privacy.html`. Do not claim “we collect no credentials” or “network only to hosts you configure.”

App: **Vesper** · `studio.vesper.player` · no in-app Vesper account · no ads · Google Play subscriptions.

## Collected data

| Type | Collected? | Shared? | Purpose |
|---|---|---|---|
| App activity (watch history, favorites) | On device only | No | App functionality |
| Other user-generated content (playlist URLs, Xtream user) | On device | Sent to **the user’s provider** when they play/import | App functionality |
| Passwords (Xtream / optional OpenSubtitles) | On device (vault when possible) | Sent to **the user’s provider** / OpenSubtitles if they signed in | App functionality |
| Financial information — purchase history | Yes, through Google Play Billing and RevenueCat | No; RevenueCat processes it as our service provider | App functionality and analytics |
| Device or other IDs | Not collected by us | — | — |
| Crash logs | None in v1 | — | — |

For purchase history, answer **Collected: Yes**, **processed ephemerally: No**,
**required for subscribers: Yes**, **encrypted in transit: Yes**, and purposes
**App functionality** plus **Analytics**. Do not mark it shared unless a future
non-service-provider integration receives it. Vesper does not receive payment-card
details. RevenueCat uses an anonymous app user identifier to validate entitlement.

Approximate location is **not** collected. Photos/video are **not** collected. Recordings stay in a folder the user picks.

## Data sharing (third parties)

Optional, only if the user uses artwork / trailers / subtitles:

- TMDB, iTunes Search, Wikipedia, TVMaze, OMDb, OpenSubtitles, YouTube

Those receive titles / TMDB ids / IP. User can leave TMDB key blank (lookups skip TMDB).

## Security

- Encrypted in transit: HTTPS to first-party metadata APIs. User IPTV hosts may be HTTP (disclosed).
- Local data deletion: uninstall Vesper or delete a playlist. Recordings in a user-selected folder remain until the user deletes them.
- RevenueCat record deletion: email `vesper_player@proton.me`; remove the customer record through RevenueCat after locating it with the supplied purchase or anonymous app user identifier.
- Google Play purchase records remain subject to Google's retention obligations. Uninstalling the app does not cancel a subscription.

## PIN

Household lock (salted hash). Do **not** mark as “encrypted identity.”
