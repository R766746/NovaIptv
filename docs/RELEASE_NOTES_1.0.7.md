> **Website publish:** paste this body into a `vesper-website` GitHub Release (`v1.0.7`).
> Do **not** copy `docs/index.html` from this repo onto the website — the marketing
> landing page and `assets/site.js` stay in `R766746/vesper-website` only.

# Vesper 1.0.7

**Package:** `studio.vesper.player`  
**versionCode:** 7  
**Date:** 2026-09-25

## Highlights

- Mobile parental controls, PIN gates, and Settings destructive-action confirms (device-tested).
- Mobile-login QR (portrait/landscape) and backup restore file picker (device-tested).
- Cast progressive streams: start-grace seeded from the new load, not leftover socket activity.
- TV player options sheet: horizontal Playback / Picture / Tools tabs.
- TV rails: shared smooth-snap BringIntoViewSpec (28% pivot) on every TvLazy list.
- MultiView: Stalker URL resolve failures fail closed (no raw portal CMD to ExoPlayer).
- CI: GitHub Actions uses the runner Android SDK (legacy `tools` package removed upstream).

## Install

1. Prefer uninstall only if switching signing keys; otherwise update in place.
2. Verify APK SHA-256 against the release page.
3. First launch may rebuild the library index after an upgrade.

## Privacy

https://r766746.github.io/vesper-website/privacy.html  
(mirrored in this repo under `docs/privacy.html`)

## Build (maintainers)

```bash
./gradlew :app:assembleRelease
# requires keystore.properties + optional tmdbApiKey in local.properties
```
