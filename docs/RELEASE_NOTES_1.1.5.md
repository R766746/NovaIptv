# Vesper 1.1.5

**Package:** `studio.vesper.player`  
**versionCode:** 151 (TV) / 152 (phone)  
**Date:** 2026-12-04

Fixes from a screenshot review of the TV (1080p) and phone apps.

## What's new

### TV
- **Rate** on a film or series opens a 1–5 star picker (it used to save 4 stars straight away). You can change or clear your rating; it stays on this device.
- Pressing Left from any Movies or Series folder now returns to that section in the side menu, instead of jumping to Live TV or Home.
- Settings stays on the section you were in after you open Support Vesper, Diagnostics or Add playlist and come back.
- The manual recording dialog fits on a 1080p screen: duration, end time and repeat options are no longer cut off.
- The TV Guide shows "Loading" instead of "0 of N channels" while the guide is still loading, and never reports more matched channels than exist.
- Diagnostics shows the last guide import as "4 min 49 s" instead of raw milliseconds, and the multi-view decoder count as a number.
- The Ask Vesper "Kids" suggestion is removed: it was a plain title search and could show titles that are not for children.

### Phone
- The status bar is visible again outside the player (the theme's TV full-screen flag hid it on phones), with icons that suit the light and dark themes.
- Movies and Series grids show the title under each poster.
- Live channels show a red LIVE badge and the current programme instead of a stuck progress bar, and hide rewind/forward when the stream cannot seek.
- Picture-in-picture and sleep timer have their own icons.
- "My List" on Home only appears when you have saved something.
- Add playlist no longer offers "Mobile setup" (it shows a QR code for a phone to scan, so it only makes sense on a TV).

### Text
- Import progress says "Live channels" (was "Live TVs"); "Terms of Service"; consistent capitalisation on the Add playlist cards; clearer wording for the Android TV "Continue watching" row setting; new Settings tagline.

## Play Store "What's new" text (under 500 characters)

Rate films and series with 1–5 stars on TV. Better TV navigation: Left from Movies and Series folders returns to the menu, and Settings remembers where you were. The manual recording dialog now fits on 1080p screens. On phones: the status bar is back, posters show titles, and live channels show a LIVE badge instead of a stuck progress bar. Plus wording and layout fixes.

## Builds

- **Google Play:** `./gradlew :app:bundleTvRelease :app:bundlePhoneRelease` (default `-Pvesper.store=play`). Upload both bundles (151 TV, 152 phone) in one release to the same closed-testing track, with each bundle's R8 mapping file.
- **Website / GitHub:** `./gradlew :app:assembleTvRelease :app:assemblePhoneRelease -Pvesper.store=web`.

Requires local `keystore.properties`; optional API keys stay in `local.properties`.

## Privacy

https://r766746.github.io/vesper-website/privacy.html
