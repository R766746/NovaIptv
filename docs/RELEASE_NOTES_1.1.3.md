> **Website publish:** paste this body into a `vesper-website` GitHub Release (`v1.1.3`).
> Do **not** copy `docs/index.html` from this repo onto the website — the marketing
> landing page and `assets/site.js` stay in `R766746/vesper-website` only.

# Vesper 1.1.3

**Package:** `studio.vesper.player`  
**versionCode:** 13  
**Date:** 2026-11-28

## Fixes

- **TV stability:** the remote presses that could close the app are fixed at the source. On TV Home (Down from the top bar after scrolling a row, Right from the side menu after scrolling down), the side menu and Settings, focus now moves to the nearest item instead.
- **Player:** pressing Back while a channel is still loading no longer starts it in the background; opening the phone mini-player back to full screen keeps your place instead of rewinding.
- **Previews and Multi-View:** previews no longer close when the display or language changes, and sending a Multi-View tile to full screen frees its connections at once, so providers with a connection limit no longer refuse it.
- **Parental lock:** recordings of a locked channel now ask for the PIN before playing.
- **Playlists:** Xtream logins with `&`, `#`, `+` or `%` in the username or password import correctly.

## Install

1. Update in place: signed with the same key as v1.1.2, so your playlists and settings are kept.
2. Verify the APK's SHA-256 against the release page.

## Privacy

https://r766746.github.io/vesper-website/privacy.html  
(mirrored in this repo under `docs/privacy.html`)

## Build (maintainers)

```bash
./gradlew :app:assembleTvRelease :app:assemblePhoneRelease
# requires local keystore.properties; optional API keys stay in local.properties
```
