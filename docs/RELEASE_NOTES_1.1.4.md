# Vesper 1.1.4

**Package:** `studio.vesper.player`  
**versionCode:** 141 (TV) / 142 (phone)  
**Date:** 2026-12-01

## What's new

- **Everything is free.** Multi-View, recording, catch-up, the playlist and channel editors, backup and restore, themes and extra playlists are now available to everyone. There is no subscription, trial or Premium tier.
- **Support Vesper (optional).** Settings → Support Vesper lets you leave a tip or rate Vesper. Tips unlock nothing.
- **Open source.** Vesper's source code is public under the GPL-3.0 licence.
- **About** in Settings now states that Vesper is a player only and provides no channels or media.
- Includes all fixes from 1.1.3 (TV focus stability, player, Multi-View, parental lock and Xtream login fixes).

## Play Store "What's new" text (under 500 characters)

Everything in Vesper is now free: Multi-View, recording, catch-up, editors, backup and themes, with no subscription. If you like Vesper, you can leave an optional tip or a rating in Settings → Support Vesper. Also includes TV focus, player and playlist import fixes.

## Builds

- **Google Play:** both bundles go in the same release. `./gradlew :app:bundleTvRelease :app:bundlePhoneRelease` (default `-Pvesper.store=play`, includes Play Billing tips). The TV bundle (versionCode 141) requires `android.software.leanback`; the phone bundle (142) requires a touchscreen, so each device gets its own app. Upload each bundle's R8 mapping file.
- **Website / GitHub:** `./gradlew :app:assembleTvRelease :app:assemblePhoneRelease -Pvesper.store=web` (Ko-fi and GitHub Sponsors links, no Play Billing).

Requires local `keystore.properties`; optional API keys stay in `local.properties`.

## Privacy

https://r766746.github.io/vesper-website/privacy.html  
(mirrored in this repo under `docs/privacy.html`)
