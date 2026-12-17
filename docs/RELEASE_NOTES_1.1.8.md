# Vesper 1.1.8

**Package:** `studio.vesper.player`  
**versionCode:** 181 (TV) / 182 (phone)  
**Date:** 2026-12-17

Fixes and improvements verified across Onn 4K TV, Verizon Stream TV Soundbar, and Samsung Galaxy S22. 1.1.6 and 1.1.7 were not uploaded to Google Play, so this release updates the closed-testing track directly from 1.1.5 (151/152) and includes all of [1.1.6](RELEASE_NOTES_1.1.6.md) and [1.1.7](RELEASE_NOTES_1.1.7.md).

## What's new

### Playback & Subtitles (TV and phone)
- **Continuous VOD buffering & faster stall recovery** (`VodBufferPolicy`): keeps provider connections active in small top-ups with a 60 s default buffer (capped at 64 MB on 2 GB devices / 128 MB otherwise), and cuts silent stream HTTP read timeout from 60 s to 15 s for faster automatic recovery.
- **Online subtitle attach fix** (`SubtitleAttach`, `PlayerManager`): serialises sideloaded subtitle attachment, suppresses spurious retry loops while loading tracks, requires `STATE_READY` confirmation with a 15 s timeout, and restores previous tracks cleanly on timeout/error.
- **No black screen on subtitle reload**: enabled `keepContentOnPlayerReset` on TV, mobile, and mini-player `PlayerView` instances so the last video frame stays visible instead of flashing black while attaching a downloaded subtitle.
- **VOD autoplay countdown**: ensures `emitCompleted()` triggers once per item cleanly at end of playback when a next episode is queued.
- **OSD & toast layout**: moved track confirmation badges (`Subtitles: English`) to top-center, elevated live captions cleanly when player OSD controls are shown, and fixed the mobile Subtitles `"Off"` checkmark indicator.

### Search & UI
- **TV Search performance & focus**: added 450 ms typing debounce and 250 ms lane settle debounce, memoised row grouping (`remember(hits)`), kept the top category header unclipped when results appear, routed `DPAD_DOWN` from the search box directly to the first result card, and padded poster marquee captions inside the focus border.
- **Phone / S22 UI**: kept the horizontal `NavigationBar` on landscape phones (`smallestScreenWidthDp >= 600` for `NavigationRail`, with vertical scroll safeguard) so labels no longer overlap, and kept `"See all"` single-line next to long mobile Home rail titles.

## Play Store "What's new" text (under 500 characters)

Covers 1.1.6, 1.1.7, and 1.1.8 (for updating closed testing from 1.1.5):

Smoother TV search, steady film buffering with 15s stall recovery, reliable online subtitle downloads with no black flash, and reliable next-episode autoplay. Also includes cleaner Home rails without duplicates, readable Light theme text, tidier player options and OSD layout, full Live TV names and Back buttons on phones, fixed landscape phone navigation bar, and playlist form fixes.

## Builds

- **Google Play:** `./gradlew :app:bundleTvRelease :app:bundlePhoneRelease` (default `-Pvesper.store=play`). Upload both bundles (181 TV, 182 phone) in one closed-testing release, with each bundle's R8 `mapping.txt`.
- **Website / GitHub:** `./gradlew :app:assembleTvRelease :app:assemblePhoneRelease -Pvesper.store=web`.

Requires local `keystore.properties`; optional API keys stay in `local.properties`.

## Privacy

https://r766746.github.io/vesper-website/privacy.html
