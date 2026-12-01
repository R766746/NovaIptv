# Play Console — listing draft

**Application name:** Vesper – IPTV Player
**Package:** `studio.vesper.player`
**Category:** Video Players & Editors
**Form factors:** Android TV / Google TV (TV bundle, `android.software.leanback` required, versionCode `base*10+1`) and phones/tablets (phone bundle, touchscreen required, versionCode `base*10+2`), both in one release

**Release note for whoever submits this copy:** Vesper is free, with every feature for everyone. The only in-app products are optional one-time tips (`vesper_tip_small` "Coffee", `vesper_tip_medium` "Lunch", `vesper_tip_large` "Big thanks"), which unlock nothing. Mark the listing "Contains in-app purchases" and do not describe any feature as paid or Premium.

## Short description (80 characters max)

IPTV player for your own playlists. No channels or VOD included.

## Full description

Vesper is an IPTV *player* for Android TV, Google TV and Android phones.

Vesper does not provide, host, or contain playlists, streams, or media. Users supply their own authorised content (M3U/M3U8 URL, local file, or Xtream-compatible portal).

What Vesper does:

- Live TV in a three-pane Home (categories, groups, channels) built for a D-pad
- XMLTV and Xtream EPG with a full-screen guide
- Movies and series posters, continue watching, and detail pages
- Catch-up playback when your provider supports it
- Optional local recordings of streams you are licensed to receive and record
- 2- or 4-way multi-view, search, household parental PIN, and backup/restore
- TV-first controls and decoder limits designed for lower-memory devices
- A phone app with its own touch interface and Cast to your TV

Every feature is free, with no ads and no account. If Vesper is useful to you, you can leave an optional tip in Settings → Support Vesper; it unlocks nothing.

What Vesper does **not** do:

- Provide IPTV or VOD content
- Circumvent DRM or geo-blocks
- Include adult, pirated, or sample streams
- Recommend, sell, or host playlists

You are responsible for the legality of every URL you add and for having the rights to view or record its content.

## Feature graphic and TV banner

Play Console feature graphic: **1024×500**, no alpha. Play Console TV banner: **1280×720**. APK Leanback banner: **320×180** density PNGs. Store poster (1080×1920) is optional. Do not use channel or studio logos without permission.

## Data safety notes (draft)

- No Vesper account
- Playlist URLs, Xtream usernames, and stream URLs (which may contain provider tokens) stay on the device except when sent to the user's configured provider
- Portal password is stored in the Android Keystore-backed vault when supported
- Parental PIN is a salted hash on device (household lock, not strong cryptography)
- Optional OpenSubtitles login and user-entered API keys are stored on device
- Optional metadata lookups may connect to TMDB, iTunes, Wikipedia, TVMaze, OMDb, OpenSubtitles, and YouTube
- Recordings and backups use a folder selected by the user; in-app backup omits passwords by default
- Android Auto Backup of the library is disabled

Reconcile the final listing and Data Safety form with the app and [privacy policy](https://r766746.github.io/vesper-website/privacy.html) before submission.

## Support and policy line

Vesper is a player only and does not provide IPTV content.
