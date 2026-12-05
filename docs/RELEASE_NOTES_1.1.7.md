# Vesper 1.1.7

**Package:** `studio.vesper.player`  
**versionCode:** 171 (TV) / 172 (phone)  
**Date:** 2026-12-04

Fixes from the 2026-12-04 Codex audit, verified against the source and on the Onn. 1.1.6 was not uploaded to Google Play; this release replaces it there and includes all of [1.1.6](RELEASE_NOTES_1.1.6.md).

## What's new

### TV and phone
- Add playlist: choosing M3U for a pasted `get.php` link now sends the whole link (with the username and password from the form) instead of an address without its login.
- Add playlist: the format chosen with Override is always shown, for example "Format: Xtream Codes" (it was hidden on an empty form, and Xtream and 1Stream look the same).
- Light theme: accent-coloured text (labels, badges, "On-device · Private") uses a darker shade of the accent so it is readable on light backgrounds. Fills, borders and dark themes are unchanged.
- Local media: opening a folder and going back quickly no longer shows one folder's files under another folder's name.
- Debug builds no longer write provider server names or addresses to the log when a network request fails. (Release builds keep no log.)

### TV
- Add playlist: Down from the playlist address now moves to Override, and Up from the field under it comes back.
- Removed two unused Movies and Series screens (the Home rail already shows these sections).

## Play Store "What's new" text (under 500 characters)

Covers 1.1.6 and 1.1.7, since 1.1.6 was not uploaded.

Cleaner Home: Tonight no longer repeats your watchlist or the same film in other languages. Easier-to-read titles, buttons and Light theme text, a tidier TV player Options sheet, and the TV Guide's now line no longer covers text. Adding a playlist shows the chosen format and keeps the full M3U link. On phones: full channel names in Live TV, clearer preview buttons, and Back on Search and Support.

## Builds

- **Google Play:** `./gradlew :app:bundleTvRelease :app:bundlePhoneRelease` (default `-Pvesper.store=play`). Upload both bundles (171 TV, 172 phone) in one release to the closed-testing track, with each bundle's R8 mapping file.
- **Website / GitHub:** `./gradlew :app:assembleTvRelease :app:assemblePhoneRelease -Pvesper.store=web`.

Requires local `keystore.properties`; optional API keys stay in `local.properties`.

## Privacy

https://r766746.github.io/vesper-website/privacy.html
