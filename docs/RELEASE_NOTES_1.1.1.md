> **Website publish:** paste this body into a `vesper-website` GitHub Release (`v1.1.1`).
> Do **not** copy `docs/index.html` from this repo onto the website — the marketing
> landing page and `assets/site.js` stay in `R766746/vesper-website` only.

# Vesper 1.1.1

**Package:** `studio.vesper.player`  
**versionCode:** 11  
**Date:** 2026-11-20

## Highlights

- **Faster poster screens on TV:** posters fill in about five times faster when you open a movie or series category, and smaller TV boxes download several posters at once. Pressing Back from a movie or series page shows the grid straight away, with focus on the title you opened, instead of an empty grid and a spinner.
- **Quicker category switching on TV:** changing a Movies category no longer reloads Series and Live TV as well, and the brief "No series in this collection" message no longer appears while a list loads.
- **TV Guide:** pressing Back after watching a channel full screen returns focus to that channel's row instead of jumping to Search.
- **Phone favourites:** in Live TV, long-press a channel or tap the star under the preview to add it to Favorites or remove it. Favourite channels show a star in the list, and the full-screen player has a star next to the channel name.
- **Phone player:** in portrait, the channel name now has its own line under the player buttons, so it is no longer squeezed out.

## Install

1. Update in place: signed with the same key as v1.1.0, so your playlists and settings are kept.
2. Verify the APK's SHA-256 against the release page.

## Privacy

https://r766746.github.io/vesper-website/privacy.html  
(mirrored in this repo under `docs/privacy.html`)

## Build (maintainers)

```bash
./gradlew :app:assembleTvRelease :app:assemblePhoneRelease
# requires local keystore.properties; optional API keys stay in local.properties
```
