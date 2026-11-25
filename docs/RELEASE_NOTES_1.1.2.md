> **Website publish:** paste this body into a `vesper-website` GitHub Release (`v1.1.2`).
> Do **not** copy `docs/index.html` from this repo onto the website — the marketing
> landing page and `assets/site.js` stay in `R766746/vesper-website` only.

# Vesper 1.1.2

**Package:** `studio.vesper.player`  
**versionCode:** 12  
**Date:** 2026-11-25

## Fixes

- **TV search:** after you open a movie or show from search and press Back, focus returns to the poster you opened instead of jumping to another one, and the results no longer rebuild row by row.
- **TV stability:** a remote button press that could close the app on some screens (seen on Stream TV Soundbars) is now ignored safely; focus stays where it was.
- **TV Guide:** opening the Guide fresh keeps focus on All Channels; it returns to a channel row only after you have watched a channel from it.

## Install

1. Update in place: signed with the same key as v1.1.1, so your playlists and settings are kept.
2. Verify the APK's SHA-256 against the release page.

## Privacy

https://r766746.github.io/vesper-website/privacy.html  
(mirrored in this repo under `docs/privacy.html`)

## Build (maintainers)

```bash
./gradlew :app:assembleTvRelease :app:assemblePhoneRelease
# requires local keystore.properties; optional API keys stay in local.properties
```
