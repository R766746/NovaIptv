# Play Console — Data Safety draft (Batch 7)

**Not legal advice.** Match this form to the code and to `docs/privacy.html`. Do not claim “we collect no credentials” or “network only to hosts you configure.”

App: **Vesper** · `studio.vesper.player` · no in-app Vesper account · no ads · Google Play subscriptions.

## Collected data

| Type | Collected? | Shared? | Purpose |
|---|---|---|---|
| App activity (watch history, favorites) | On device only | No | App functionality |
| Other user-generated content (playlist URLs, Xtream user) | On device | Sent to **the user’s provider** when they play/import | App functionality |
| Passwords (Xtream / optional OpenSubtitles) | On device (vault when possible) | Sent to **the user’s provider** / OpenSubtitles if they signed in | App functionality |
| Device or other IDs | Not collected by us | — | — |
| Crash logs | None in v1 | — | — |

Approximate location is **not** collected. Photos/video are **not** collected. Recordings stay in a folder the user picks.

## Data sharing (third parties)

Optional, only if the user uses artwork / trailers / subtitles:

- TMDB, iTunes Search, Wikipedia, TVMaze, OMDb, OpenSubtitles, YouTube

Those receive titles / TMDB ids / IP. User can leave TMDB key blank (lookups skip TMDB).

## Security

- Encrypted in transit: HTTPS to first-party metadata APIs. User IPTV hosts may be HTTP (disclosed).
- Users can request deletion: uninstall / delete playlist. We do not hold a server copy.

## PIN

Household lock (salted hash). Do **not** mark as “encrypted identity.”
