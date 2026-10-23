> **Website publish:** paste this body into a `vesper-website` GitHub Release (`v1.0.8`).
> Do **not** copy `docs/index.html` from this repo onto the website — the marketing
> landing page and `assets/site.js` stay in `R766746/vesper-website` only.

# Vesper 1.0.8

**Package:** `studio.vesper.player`  
**versionCode:** 8  
**Date:** 2026-10-22

## Highlights

- TV playlist cards keep D-pad actions visible and navigable, with a deliberate confirmation before deletion.
- Playlist, portal, and EPG URL entry normalizes scheme-less HTTP(S) addresses and gives source-specific inline validation.
- Mobile setup pairing fails closed when a PIN is missing or inactive; pairing PINs are not written to logs.
- TV and mobile player overlays show a sleep-timer countdown that updates at minute boundaries.
- TV Guide program cells add subtle category accents with a neutral fallback.
- Free release: Premium is presented as coming soon; purchases and monetization enforcement remain disabled.

## Install

1. Prefer uninstall only if switching signing keys; otherwise update in place.
2. Verify APK SHA-256 against the release page.
3. First launch may rebuild the library index after an upgrade.

## Privacy

https://r766746.github.io/vesper-website/privacy.html  
(mirrored in this repo under `docs/privacy.html`)

## Build (maintainers)

```bash
./gradlew :app:assembleTvRelease :app:assemblePhoneRelease
# requires local keystore.properties; optional API keys stay in local.properties
```
